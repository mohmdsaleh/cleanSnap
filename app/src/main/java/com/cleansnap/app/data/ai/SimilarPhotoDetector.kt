package com.cleansnap.app.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.util.Size
import com.cleansnap.app.data.mediastore.MediaItem
import com.cleansnap.app.data.mediastore.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class SimilarGroup(
    val groupId: Int,
    val bestItem: MediaItem,
    val duplicates: List<MediaItem>
) {
    val allItems: List<MediaItem> get() = listOf(bestItem) + duplicates
}

/**
 * Detects similar & burst photos using 64-bit Perceptual Difference Hash (dHash)
 * and picks the sharpest shot in each group as the recommended "Best Shot".
 */
class SimilarPhotoDetector(
    private val context: Context,
    private val blurDetector: BlurDetector
) {
    suspend fun findSimilarGroups(
        items: List<MediaItem>,
        maxHammingDistance: Int = 8,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): List<SimilarGroup> = withContext(Dispatchers.Default) {
        val photos = items.filter { it.mediaType == MediaType.PHOTO }
        val hashed = mutableListOf<Pair<MediaItem, Long>>()

        photos.forEachIndexed { index, item ->
            computeDHash(item)?.let { hash ->
                hashed.add(item to hash)
            }
            onProgress(index + 1, photos.size)
        }

        val visited = BooleanArray(hashed.size)
        val groups = mutableListOf<SimilarGroup>()
        var nextGroupId = 1

        for (i in hashed.indices) {
            if (visited[i]) continue
            visited[i] = true
            val cluster = mutableListOf(hashed[i].first)
            val baseHash = hashed[i].second

            for (j in i + 1 until hashed.size) {
                if (visited[j]) continue
                val dist = java.lang.Long.bitCount(baseHash xor hashed[j].second)
                if (dist <= maxHammingDistance) {
                    visited[j] = true
                    cluster.add(hashed[j].first)
                }
            }

            if (cluster.size >= 2) {
                val scored = cluster.map { item ->
                    item to (blurDetector.computeSharpness(item) ?: 0.0)
                }.sortedByDescending { it.second }

                groups.add(
                    SimilarGroup(
                        groupId = nextGroupId++,
                        bestItem = scored.first().first,
                        duplicates = scored.drop(1).map { it.first }
                    )
                )
            }
        }

        groups
    }

    private fun computeDHash(item: MediaItem): Long? {
        val thumb: Bitmap = runCatching {
            context.contentResolver.loadThumbnail(item.uri, Size(64, 64), null)
        }.getOrNull() ?: return null

        val scaled = Bitmap.createScaledBitmap(thumb, 9, 8, true)
        thumb.recycle()

        return try {
            var hash = 0L
            var bit = 0
            for (y in 0 until 8) {
                for (x in 0 until 8) {
                    val left = grayBrightness(scaled.getPixel(x, y))
                    val right = grayBrightness(scaled.getPixel(x + 1, y))
                    if (left > right) {
                        hash = hash or (1L shl bit)
                    }
                    bit++
                }
            }
            hash
        } finally {
            scaled.recycle()
        }
    }

    private fun grayBrightness(pixel: Int): Int {
        val r = (pixel shr 16) and 0xFF
        val g = (pixel shr 8) and 0xFF
        val b = pixel and 0xFF
        return (r * 299 + g * 587 + b * 114) / 1000
    }
}
