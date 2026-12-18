package com.cleansnap.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "media_categories")
data class MediaCategoryEntity(
    @PrimaryKey val mediaId: Long,
    val categoryName: String,
    val confidence: Float,
    val dateModifiedSeconds: Long,
    val bucketId: Long = -1L,
    val analyzedAtMillis: Long = System.currentTimeMillis()
)
