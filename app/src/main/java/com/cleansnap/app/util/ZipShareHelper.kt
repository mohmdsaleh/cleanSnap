package com.cleansnap.app.util

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.cleansnap.app.data.mediastore.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object ZipShareHelper {

    /**
     * Compresses the selected MediaItems into a single .zip file inside cacheDir/shared_zips/
     * and returns a FileProvider-backed share Intent.
     */
    suspend fun createZipAndShareIntent(
        context: Context,
        items: List<MediaItem>,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): Result<Intent> = withContext(Dispatchers.IO) {
        runCatching {
            require(items.isNotEmpty()) { "No media selected to zip." }

            val zipDir = File(context.cacheDir, "shared_zips").apply {
                if (!exists()) mkdirs()
                // Clean up older temporary exports to avoid filling cache
                listFiles()?.forEach { oldFile ->
                    if (System.currentTimeMillis() - oldFile.lastModified() > 3600_000L) {
                        oldFile.delete()
                    }
                }
            }

            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val zipFile = File(zipDir, "CleanSnap_Export_$timestamp.zip")

            val usedNames = mutableSetOf<String>()
            val buffer = ByteArray(16 * 1024)

            ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zos ->
                items.forEachIndexed { index, item ->
                    val uniqueName = makeUniqueFileName(item.displayName, usedNames)
                    usedNames.add(uniqueName)

                    context.contentResolver.openInputStream(item.uri)?.use { input ->
                        zos.putNextEntry(ZipEntry(uniqueName))
                        var bytesRead: Int
                        while (input.read(buffer).also { bytesRead = it } != -1) {
                            zos.write(buffer, 0, bytesRead)
                        }
                        zos.closeEntry()
                    }
                    onProgress(index + 1, items.size)
                }
            }

            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                zipFile
            )

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/zip"
                putExtra(Intent.EXTRA_STREAM, contentUri)
                putExtra(Intent.EXTRA_SUBJECT, "CleanSnap Media Archive (${items.size} items)")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            Intent.createChooser(shareIntent, "Share ZIP Archive")
        }
    }

    private fun makeUniqueFileName(original: String, used: Set<String>): String {
        if (original !in used) return original
        val dotIndex = original.lastIndexOf('.')
        val base = if (dotIndex > 0) original.substring(0, dotIndex) else original
        val ext = if (dotIndex > 0) original.substring(dotIndex) else ""
        var counter = 1
        var candidate = "${base}_$counter$ext"
        while (candidate in used) {
            counter++
            candidate = "${base}_$counter$ext"
        }
        return candidate
    }
}
