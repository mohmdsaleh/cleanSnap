package com.cleansnap.app.data.mediastore

import android.app.PendingIntent
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MediaStoreRepository(private val context: Context) {

    private val contentResolver: ContentResolver = context.contentResolver

    /**
     * Queries all non-trashed photos and videos from Android MediaStore.
     */
    suspend fun loadAllMedia(bucketIdFilter: Long? = null): List<MediaItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<MediaItem>()
        items.addAll(queryMediaCollection(isVideo = false, trashedOnly = false, bucketIdFilter = bucketIdFilter))
        items.addAll(queryMediaCollection(isVideo = true, trashedOnly = false, bucketIdFilter = bucketIdFilter))
        items.sortedByDescending { it.dateAddedSeconds }
    }

    /**
     * Queries all items currently sitting in Android's System Trash (API 30+).
     */
    suspend fun loadSystemTrashedMedia(): List<MediaItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<MediaItem>()
        items.addAll(queryMediaCollection(isVideo = false, trashedOnly = true, bucketIdFilter = null))
        items.addAll(queryMediaCollection(isVideo = true, trashedOnly = true, bucketIdFilter = null))
        items.sortedByDescending { it.dateModifiedSeconds }
    }

    /**
     * Builds folder/album summaries from the current media list.
     */
    fun buildAlbums(media: List<MediaItem>): List<MediaAlbum> {
        return media
            .groupBy { it.bucketId }
            .map { (bucketId, bucketItems) ->
                val sorted = bucketItems.sortedByDescending { it.dateAddedSeconds }
                MediaAlbum(
                    bucketId = bucketId,
                    name = sorted.firstOrNull()?.bucketName?.ifBlank { "Internal Storage" } ?: "Unknown",
                    itemCount = sorted.size,
                    totalSizeBytes = sorted.sumOf { it.sizeBytes },
                    coverUri = sorted.firstOrNull()?.uri
                )
            }
            .sortedByDescending { it.totalSizeBytes }
    }

    /**
     * Creates a system PendingIntent to move items to or restore items from Android System Trash (API 30+).
     */
    fun createTrashRequest(uris: List<Uri>, moveToTrash: Boolean): PendingIntent {
        return MediaStore.createTrashRequest(contentResolver, uris, moveToTrash)
    }

    /**
     * Creates a system PendingIntent to permanently delete items from the device (API 30+).
     */
    fun createPermanentDeleteRequest(uris: List<Uri>): PendingIntent {
        return MediaStore.createDeleteRequest(contentResolver, uris)
    }

    private fun queryMediaCollection(
        isVideo: Boolean,
        trashedOnly: Boolean,
        bucketIdFilter: Long?
    ): List<MediaItem> {
        val collectionUri = if (isVideo) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        }

        val projection = mutableListOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.BUCKET_ID,
            MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.WIDTH,
            MediaStore.MediaColumns.HEIGHT,
            MediaStore.MediaColumns.IS_TRASHED,
            MediaStore.MediaColumns.DATE_EXPIRES
        ).apply {
            if (isVideo) {
                add(MediaStore.Video.VideoColumns.DURATION)
            }
        }.toTypedArray()

        val queryArgs = Bundle().apply {
            putInt(
                MediaStore.QUERY_ARG_MATCH_TRASHED,
                if (trashedOnly) MediaStore.MATCH_ONLY else MediaStore.MATCH_EXCLUDE
            )
            if (bucketIdFilter != null) {
                putString(
                    ContentResolver.QUERY_ARG_SQL_SELECTION,
                    "${MediaStore.MediaColumns.BUCKET_ID} = ?"
                )
                putStringArray(
                    ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS,
                    arrayOf(bucketIdFilter.toString())
                )
            }
            putString(
                ContentResolver.QUERY_ARG_SQL_SORT_ORDER,
                "${MediaStore.MediaColumns.DATE_ADDED} DESC"
            )
        }

        val results = mutableListOf<MediaItem>()

        runCatching {
            contentResolver.query(collectionUri, projection, queryArgs, null)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val bucketIdCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.BUCKET_ID)
                val bucketNameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
                val dateModCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
                val widthCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.WIDTH)
                val heightCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.HEIGHT)
                val trashedCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.IS_TRASHED)
                val expiresCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_EXPIRES)
                val durationCol = if (isVideo) cursor.getColumnIndex(MediaStore.Video.VideoColumns.DURATION) else -1

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val isTrashed = cursor.getInt(trashedCol) == 1
                    if (trashedOnly && !isTrashed) continue
                    if (!trashedOnly && isTrashed) continue

                    val sizeBytes = cursor.getLong(sizeCol)
                    if (sizeBytes <= 0L) continue

                    val uri = ContentUris.withAppendedId(collectionUri, id)
                    results.add(
                        MediaItem(
                            id = id,
                            uri = uri,
                            displayName = cursor.getString(nameCol) ?: "Unknown",
                            bucketId = cursor.getLong(bucketIdCol),
                            bucketName = cursor.getString(bucketNameCol) ?: "Other",
                            sizeBytes = sizeBytes,
                            dateAddedSeconds = cursor.getLong(dateAddedCol),
                            dateModifiedSeconds = cursor.getLong(dateModCol),
                            mimeType = cursor.getString(mimeCol) ?: if (isVideo) "video/*" else "image/*",
                            mediaType = if (isVideo) MediaType.VIDEO else MediaType.PHOTO,
                            durationMs = if (durationCol >= 0) cursor.getLong(durationCol) else 0L,
                            width = cursor.getInt(widthCol),
                            height = cursor.getInt(heightCol),
                            isTrashed = isTrashed,
                            dateExpiresSeconds = cursor.getLong(expiresCol)
                        )
                    )
                }
            }
        }

        return results
    }
}
