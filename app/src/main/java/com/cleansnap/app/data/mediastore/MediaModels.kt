package com.cleansnap.app.data.mediastore

import android.net.Uri

enum class MediaType {
    PHOTO,
    VIDEO
}

enum class SortOption(val label: String) {
    SIZE_DESC("Largest First"),
    SIZE_ASC("Smallest First"),
    DATE_DESC("Newest First"),
    DATE_ASC("Oldest First")
}

enum class MinSizeFilter(val label: String, val minBytes: Long) {
    ALL("All Sizes", 0L),
    OVER_5MB("> 5 MB", 5L * 1024L * 1024L),
    OVER_10MB("> 10 MB", 10L * 1024L * 1024L),
    OVER_50MB("> 50 MB", 50L * 1024L * 1024L),
    OVER_100MB("> 100 MB", 100L * 1024L * 1024L)
}

enum class MediaTypeFilter(val label: String) {
    ALL("All"),
    PHOTOS("Photos"),
    VIDEOS("Videos")
}

enum class SmartCategory(val displayName: String, val description: String) {
    PEOPLE("People & Faces", "Portraits, selfies, and group photos"),
    DOCUMENTS("Documents & Text", "Receipts, screenshots, notes, and text"),
    BUILDINGS("Buildings & Architecture", "Cityscapes, houses, landmarks, interiors"),
    NATURE("Nature & Outdoors", "Landscapes, plants, sky, beach, mountains"),
    FOOD("Food & Drink", "Meals, coffee, restaurants, desserts"),
    VEHICLES("Vehicles & Transport", "Cars, bikes, planes, trains"),
    OTHER("Other", "Uncategorized or general photos")
}

data class MediaItem(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val bucketId: Long,
    val bucketName: String,
    val sizeBytes: Long,
    val dateAddedSeconds: Long,
    val dateModifiedSeconds: Long,
    val mimeType: String,
    val mediaType: MediaType,
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val isTrashed: Boolean = false,
    val dateExpiresSeconds: Long = 0L
)

data class MediaAlbum(
    val bucketId: Long,
    val name: String,
    val itemCount: Int,
    val totalSizeBytes: Long,
    val coverUri: Uri?
)
