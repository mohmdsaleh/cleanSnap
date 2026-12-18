package com.cleansnap.app.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.util.Size
import com.cleansnap.app.data.local.MediaCategoryDao
import com.cleansnap.app.data.local.MediaCategoryEntity
import com.cleansnap.app.data.mediastore.MediaItem
import com.cleansnap.app.data.mediastore.MediaType
import com.cleansnap.app.data.mediastore.SmartCategory
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger

data class AiScanProgress(
    val processed: Int,
    val total: Int,
    val isRunning: Boolean
)

/**
 * On-demand on-device AI categorizer powered by Google ML Kit.
 *
 * Uses downscaled 320x320 thumbnails and bounded parallel coroutines (4 workers)
 * so scanning 1,000 photos typically finishes in ~25-60 seconds on modern phones,
 * with results cached in Room DB for instant repeat access.
 */
class OnDemandAiCategorizer(
    private val context: Context,
    private val categoryDao: MediaCategoryDao
) {
    private val faceDetector by lazy {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setMinFaceSize(0.12f)
            .build()
        FaceDetection.getClient(options)
    }

    private val imageLabeler by lazy {
        val options = ImageLabelerOptions.Builder()
            .setConfidenceThreshold(0.55f)
            .build()
        ImageLabeling.getClient(options)
    }

    private val textRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun categorizeOnDemand(
        items: List<MediaItem>,
        onProgress: (AiScanProgress) -> Unit
    ): Map<Long, SmartCategory> = withContext(Dispatchers.Default) {
        val photos = items.filter { it.mediaType == MediaType.PHOTO }
        if (photos.isEmpty()) {
            onProgress(AiScanProgress(0, 0, isRunning = false))
            return@withContext emptyMap()
        }

        // Load cached results first to avoid re-scanning unchanged photos
        val cached = mutableMapOf<Long, MediaCategoryEntity>()
        photos.chunked(500).forEach { chunk ->
            categoryDao.getByIds(chunk.map { it.id }).forEach { entity ->
                cached[entity.mediaId] = entity
            }
        }

        val toAnalyze = photos.filter { item ->
            val existing = cached[item.id]
            existing == null || existing.dateModifiedSeconds != item.dateModifiedSeconds
        }

        val total = photos.size
        val completedCount = AtomicInteger(total - toAnalyze.size)
        onProgress(AiScanProgress(completedCount.get(), total, isRunning = true))

        val results = mutableMapOf<Long, SmartCategory>()
        cached.forEach { (id, entity) ->
            runCatching { SmartCategory.valueOf(entity.categoryName) }
                .getOrNull()
                ?.let { results[id] = it }
        }

        val semaphore = Semaphore(permits = 4)
        val batchBuffer = mutableListOf<MediaCategoryEntity>()
        val bufferLock = Any()

        coroutineScope {
            toAnalyze.map { item ->
                async {
                    semaphore.withPermit {
                        val (category, confidence) = classifySinglePhoto(item)
                        val entity = MediaCategoryEntity(
                            mediaId = item.id,
                            categoryName = category.name,
                            confidence = confidence,
                            dateModifiedSeconds = item.dateModifiedSeconds
                        )
                        synchronized(bufferLock) {
                            results[item.id] = category
                            batchBuffer.add(entity)
                        }

                        // Flush to Room periodically in batches of 25
                        val toFlush = synchronized(bufferLock) {
                            if (batchBuffer.size >= 25) {
                                batchBuffer.toList().also { batchBuffer.clear() }
                            } else {
                                emptyList()
                            }
                        }
                        if (toFlush.isNotEmpty()) {
                            categoryDao.upsertAll(toFlush)
                        }

                        val done = completedCount.incrementAndGet()
                        onProgress(AiScanProgress(done, total, isRunning = true))
                    }
                }
            }.awaitAll()
        }

        // Flush remaining items
        if (batchBuffer.isNotEmpty()) {
            categoryDao.upsertAll(batchBuffer)
        }

        onProgress(AiScanProgress(total, total, isRunning = false))
        results
    }

    private suspend fun classifySinglePhoto(item: MediaItem): Pair<SmartCategory, Float> {
        val bitmap: Bitmap = runCatching {
            context.contentResolver.loadThumbnail(item.uri, Size(320, 320), null)
        }.getOrNull() ?: return SmartCategory.OTHER to 0f

        return try {
            val inputImage = InputImage.fromBitmap(bitmap, 0)

            // 1. Check for faces first (high accuracy for People & Faces)
            val faces = runCatching { faceDetector.process(inputImage).await() }.getOrDefault(emptyList())
            if (faces.isNotEmpty()) {
                return SmartCategory.PEOPLE to 0.95f
            }

            // 2. Run general Image Labeling
            val labels = runCatching { imageLabeler.process(inputImage).await() }.getOrDefault(emptyList())
            val labelNames = labels.map { it.text.lowercase() to it.confidence }

            // Check explicit document/text labels or run OCR when text-like
            val hasDocumentLabel = labelNames.any { (name, _) ->
                name in DOCUMENT_KEYWORDS
            }
            if (hasDocumentLabel) {
                return SmartCategory.DOCUMENTS to 0.90f
            }

            // Quick OCR check for receipts, notes, screenshots, printed pages
            val recognizedText = runCatching { textRecognizer.process(inputImage).await() }.getOrNull()
            val textLength = recognizedText?.text?.replace("\\s+".toRegex(), "")?.length ?: 0
            if (textLength >= 25) {
                return SmartCategory.DOCUMENTS to 0.88f
            }

            // 3. Map ML Kit labels to SmartCategory
            for ((name, conf) in labelNames) {
                when {
                    name in PEOPLE_KEYWORDS -> return SmartCategory.PEOPLE to conf
                    name in BUILDING_KEYWORDS -> return SmartCategory.BUILDINGS to conf
                    name in FOOD_KEYWORDS -> return SmartCategory.FOOD to conf
                    name in VEHICLE_KEYWORDS -> return SmartCategory.VEHICLES to conf
                    name in NATURE_KEYWORDS -> return SmartCategory.NATURE to conf
                }
            }

            SmartCategory.OTHER to (labels.firstOrNull()?.confidence ?: 0.5f)
        } finally {
            bitmap.recycle()
        }
    }

    companion object {
        private val PEOPLE_KEYWORDS = setOf(
            "person", "people", "smile", "selfie", "portrait", "crowd", "team",
            "child", "baby", "bride", "groom", "hair", "hand", "human", "eyelash"
        )
        private val DOCUMENT_KEYWORDS = setOf(
            "paper", "document", "text", "screenshot", "poster", "newspaper",
            "receipt", "book", "handwriting", "whiteboard", "font", "signage", "menu"
        )
        private val BUILDING_KEYWORDS = setOf(
            "building", "architecture", "house", "skyscraper", "tower", "city",
            "bridge", "room", "interior", "apartment", "office", "mosque", "church",
            "castle", "palace", "facade", "downtown", "roof", "wall", "window", "home"
        )
        private val NATURE_KEYWORDS = setOf(
            "sky", "tree", "plant", "flower", "mountain", "beach", "sea", "ocean",
            "forest", "park", "river", "lake", "sunset", "sunrise", "cloud", "desert",
            "grass", "garden", "landscape", "nature", "rock", "waterfall", "animal", "pet", "cat", "dog", "bird"
        )
        private val FOOD_KEYWORDS = setOf(
            "food", "meal", "dish", "cuisine", "coffee", "drink", "dessert", "cake",
            "pizza", "burger", "fruit", "vegetable", "bread", "restaurant", "baking", "fast food"
        )
        private val VEHICLE_KEYWORDS = setOf(
            "car", "vehicle", "truck", "motorcycle", "bicycle", "bus", "train",
            "airplane", "boat", "ship", "wheel", "tire", "road", "traffic"
        )
    }
}
