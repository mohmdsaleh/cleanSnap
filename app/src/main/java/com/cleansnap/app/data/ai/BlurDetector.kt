package com.cleansnap.app.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.util.Size
import com.cleansnap.app.data.mediastore.MediaItem
import com.cleansnap.app.data.mediastore.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class BlurResult(
    val item: MediaItem,
    val sharpnessScore: Double,
    val isBlurry: Boolean
)

/**
 * Pure-Kotlin Laplacian variance sharpness detector (no OpenCV binary bloat).
 */
class BlurDetector(private val context: Context) {

    suspend fun findBlurryPhotos(
        items: List<MediaItem>,
        sharpnessThreshold: Double = 110.0,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): List<BlurResult> = withContext(Dispatchers.Default) {
        val photos = items.filter { it.mediaType == MediaType.PHOTO }
        val results = mutableListOf<BlurResult>()
        photos.forEachIndexed { index, item ->
            val score = computeSharpness(item)
            if (score != null && score < sharpnessThreshold) {
                results.add(BlurResult(item = item, sharpnessScore = score, isBlurry = true))
            }
            onProgress(index + 1, photos.size)
        }
        results.sortedBy { it.sharpnessScore }
    }

    fun computeSharpness(item: MediaItem): Double? {
        val bitmap: Bitmap = runCatching {
            context.contentResolver.loadThumbnail(item.uri, Size(256, 256), null)
        }.getOrNull() ?: return null

        return try {
            laplacianVariance(bitmap)
        } finally {
            bitmap.recycle()
        }
    }

    private fun laplacianVariance(bitmap: Bitmap): Double {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 3 || h < 3) return 0.0

        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        val gray = DoubleArray(w * h)
        for (i in pixels.indices) {
            val p = pixels[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            gray[i] = 0.299 * r + 0.587 * g + 0.114 * b
        }

        var sum = 0.0
        var sumSq = 0.0
        var count = 0

        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val center = gray[row + x]
                val lap = gray[row - w + x] + gray[row + w + x] +
                    gray[row + x - 1] + gray[row + x + 1] - 4.0 * center
                sum += lap
                sumSq += lap * lap
                count++
            }
        }

        if (count == 0) return 0.0
        val mean = sum / count
        return (sumSq / count) - (mean * mean)
    }
}
