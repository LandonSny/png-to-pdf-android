package com.localpdf.png2pdf.data

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import com.localpdf.png2pdf.logging.AppLogger
import com.localpdf.png2pdf.logging.LogTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class ImportedImageResolver(private val context: Context) {

    private val cacheRoot = File(context.cacheDir, "imports").apply { mkdirs() }

    suspend fun resolve(uris: List<Uri>): List<PageItem> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val imported = mutableListOf<PageItem>()

        for (uri in uris) {
            try {
                val meta = queryMeta(uri)
                val ext = guessExtension(meta.displayName, resolver.getType(uri))
                val id = UUID.randomUUID().toString()
                val cachedFile = File(cacheRoot, "$id.$ext")

                val inputStream = resolver.openInputStream(uri)
                if (inputStream == null) {
                    AppLogger.warn(LogTag.IMPORT, "Could not open stream for URI: $uri")
                    continue
                }
                inputStream.use { input ->
                    FileOutputStream(cachedFile).use { output ->
                        input.copyTo(output, bufferSize = 32 * 1024)
                    }
                }

                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(cachedFile.absolutePath, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                    cachedFile.delete()
                    AppLogger.warn(LogTag.IMPORT, "Skipped non-image or unreadable file: ${meta.displayName}")
                    continue
                }

                val exifRotation = readExifRotation(cachedFile)
                val (w, h) = if (exifRotation == 90 || exifRotation == 270) {
                    bounds.outHeight to bounds.outWidth
                } else {
                    bounds.outWidth to bounds.outHeight
                }

                val sizeBytes = if (meta.sizeBytes > 0L) meta.sizeBytes else cachedFile.length()

                imported.add(
                    PageItem(
                        id = id,
                        sourceUriString = uri.toString(),
                        localCachePath = cachedFile.absolutePath,
                        displayName = meta.displayName,
                        sizeBytes = sizeBytes,
                        widthPx = w,
                        heightPx = h,
                        rotationDegrees = exifRotation,
                    )
                )
                AppLogger.info(
                    LogTag.IMPORT,
                    "Imported '${meta.displayName}' (${w}x${h}, ${sizeBytes} B, exif=${exifRotation}°)"
                )
            } catch (t: Throwable) {
                AppLogger.error(LogTag.IMPORT, "Failed to import URI: $uri", t)
            }
        }
        imported
    }

    fun deleteCachedFile(localCachePath: String) {
        runCatching { File(localCachePath).delete() }
    }

    fun clearAllCached() {
        runCatching {
            cacheRoot.listFiles()?.forEach { it.delete() }
        }
    }

    private data class UriMeta(val displayName: String, val sizeBytes: Long)

    private fun queryMeta(uri: Uri): UriMeta {
        var name: String? = null
        var size = -1L
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) name = cursor.getString(nameIdx)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                }
            }
        }
        val fallbackName = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null } ?: "image.png"
        return UriMeta(name?.ifBlank { null } ?: fallbackName, size)
    }

    private fun guessExtension(displayName: String, mimeType: String?): String {
        val fromName = displayName.substringAfterLast('.', "").lowercase()
        if (fromName in setOf("png", "jpg", "jpeg", "webp")) return fromName
        return when (mimeType?.lowercase()) {
            "image/jpeg" -> "jpg"
            "image/webp" -> "webp"
            else -> "png"
        }
    }

    private fun readExifRotation(file: File): Int {
        return runCatching {
            val exif = ExifInterface(file)
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        }.getOrDefault(0)
    }
}
