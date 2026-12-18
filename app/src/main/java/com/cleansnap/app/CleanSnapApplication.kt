package com.cleansnap.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.cleansnap.app.data.ai.BlurDetector
import com.cleansnap.app.data.ai.OnDemandAiCategorizer
import com.cleansnap.app.data.ai.SimilarPhotoDetector
import com.cleansnap.app.data.local.CleanSnapDatabase
import com.cleansnap.app.data.local.ThemePreferences
import com.cleansnap.app.data.mediastore.MediaStoreRepository

class CleanSnapApplication : Application(), ImageLoaderFactory {

    val database by lazy { CleanSnapDatabase.getInstance(this) }
    val mediaRepository by lazy { MediaStoreRepository(this) }
    val themePreferences by lazy { ThemePreferences(this) }
    val aiCategorizer by lazy { OnDemandAiCategorizer(this, database.mediaCategoryDao()) }
    val blurDetector by lazy { BlurDetector(this) }
    val similarPhotoDetector by lazy { SimilarPhotoDetector(this, blurDetector) }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                add(VideoFrameDecoder.Factory())
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("coil_media_cache"))
                    .maxSizePercent(0.05)
                    .build()
            }
            .crossfade(true)
            .build()
    }
}
