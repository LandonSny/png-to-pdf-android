package com.localpdf.png2pdf.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import com.localpdf.png2pdf.logging.AppLogger
import com.localpdf.png2pdf.logging.LogTag
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID

sealed class SaveTarget {
    data object DefaultDownloads : SaveTarget()
    data class SingleDocumentUri(val uri: Uri, val displayName: String) : SaveTarget()
    data class DirectoryTreeUri(val treeUri: Uri, val displayName: String) : SaveTarget()
}

data class SavedPdfDescriptor(
    val uri: Uri,
    val fileName: String,
    val displayLocation: String,
    val sizeBytes: Long,
)

class PdfStorageManager(private val context: Context) {

    fun savePdfFile(
        sourceFile: File,
        desiredFileName: String,
        target: SaveTarget,
    ): SavedPdfDescriptor {
        val safeName = NaturalNameComparator.ensurePdfExtension(desiredFileName)
        return when (target) {
            is SaveTarget.DefaultDownloads -> saveToDownloads(sourceFile, safeName)
            is SaveTarget.SingleDocumentUri -> saveToSpecificUri(sourceFile, target.uri, target.displayName)
            is SaveTarget.DirectoryTreeUri -> saveToTreeUri(sourceFile, target.treeUri, target.displayName, safeName)
        }
    }

    private fun saveToDownloads(sourceFile: File, fileName: String): SavedPdfDescriptor {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/PNG2PDF")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val uri = resolver.insert(collection, values)
                ?: throw IllegalStateException("MediaStore failed to allocate file in Downloads/PNG2PDF")

            try {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out, bufferSize = 64 * 1024)
                    }
                } ?: throw IllegalStateException("Unable to open output stream for $uri")

                val doneValues = ContentValues().apply {
                    put(MediaStore.Downloads.IS_PENDING, 0)
                }
                resolver.update(uri, doneValues, null, null)
                AppLogger.info(LogTag.STORAGE, "Saved PDF to Downloads/PNG2PDF/$fileName")
                return SavedPdfDescriptor(
                    uri = uri,
                    fileName = fileName,
                    displayLocation = "Downloads / PNG2PDF",
                    sizeBytes = sourceFile.length(),
                )
            } catch (t: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw t
            }
        } else {
            @Suppress("DEPRECATION")
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val appDir = File(downloadsDir, "PNG2PDF").apply { mkdirs() }
            var dest = File(appDir, fileName)
            if (dest.exists()) {
                val base = fileName.removeSuffix(".pdf")
                var idx = 1
                while (dest.exists()) {
                    dest = File(appDir, "$base ($idx).pdf")
                    idx++
                }
            }
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(dest).use { out ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                }
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", dest)
            AppLogger.info(LogTag.STORAGE, "Saved PDF to legacy file: ${dest.absolutePath}")
            return SavedPdfDescriptor(
                uri = uri,
                fileName = dest.name,
                displayLocation = "Downloads / PNG2PDF",
                sizeBytes = dest.length(),
            )
        }
    }

    private fun saveToSpecificUri(
        sourceFile: File,
        uri: Uri,
        displayName: String,
    ): SavedPdfDescriptor {
        context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
            FileInputStream(sourceFile).use { input ->
                input.copyTo(out, bufferSize = 64 * 1024)
            }
        } ?: throw IllegalStateException("Unable to write to chosen document URI")

        AppLogger.info(LogTag.STORAGE, "Saved PDF to custom file URI: $displayName")
        return SavedPdfDescriptor(
            uri = uri,
            fileName = displayName,
            displayLocation = displayName,
            sizeBytes = sourceFile.length(),
        )
    }

    private fun saveToTreeUri(
        sourceFile: File,
        treeUri: Uri,
        folderLabel: String,
        fileName: String,
    ): SavedPdfDescriptor {
        val tree = DocumentFile.fromTreeUri(context, treeUri)
            ?: throw IllegalStateException("Selected folder is no longer accessible")

        val base = fileName.removeSuffix(".pdf")
        var finalName = fileName
        var idx = 1
        while (tree.findFile(finalName) != null) {
            finalName = "$base ($idx).pdf"
            idx++
        }

        val doc = tree.createFile("application/pdf", finalName)
            ?: throw IllegalStateException("Could not create '$finalName' in $folderLabel")

        try {
            context.contentResolver.openOutputStream(doc.uri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                }
            } ?: throw IllegalStateException("Could not open stream for ${doc.uri}")
        } catch (t: Throwable) {
            runCatching { doc.delete() }
            throw t
        }

        AppLogger.info(LogTag.STORAGE, "Saved PDF to custom folder '$folderLabel/$finalName'")
        return SavedPdfDescriptor(
            uri = doc.uri,
            fileName = finalName,
            displayLocation = folderLabel,
            sizeBytes = sourceFile.length(),
        )
    }

    fun isUriReadable(uriString: String): Boolean {
        return runCatching {
            val uri = Uri.parse(uriString)
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
        }.getOrDefault(false)
    }

    fun createOpenPdfIntent(uriString: String): Intent {
        val uri = Uri.parse(uriString)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun createSharePdfIntent(uriString: String, title: String): Intent {
        val uri = Uri.parse(uriString)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun queryPdfMeta(uri: Uri): Pair<String, Long> {
        var name: String? = null
        var size = 0L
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
        val fallback = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null } ?: "document.pdf"
        return NaturalNameComparator.ensurePdfExtension(name ?: fallback) to size
    }

    fun scanDownloadsPdfs(): List<PdfHistoryItem> {
        val results = mutableListOf<PdfHistoryItem>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val projection = arrayOf(
                MediaStore.Downloads._ID,
                MediaStore.Downloads.DISPLAY_NAME,
                MediaStore.Downloads.SIZE,
                MediaStore.Downloads.DATE_MODIFIED,
                MediaStore.Downloads.RELATIVE_PATH,
            )
            val selection = "${MediaStore.Downloads.MIME_TYPE} = ? AND ${MediaStore.Downloads.RELATIVE_PATH} LIKE ?"
            val args = arrayOf("application/pdf", "%PNG2PDF%")
            val sort = "${MediaStore.Downloads.DATE_MODIFIED} DESC"

            runCatching {
                context.contentResolver.query(collection, projection, selection, args, sort)?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads._ID)
                    val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads.DISPLAY_NAME)
                    val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads.SIZE)
                    val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads.DATE_MODIFIED)

                    while (cursor.moveToNext()) {
                        val mediaId = cursor.getLong(idCol)
                        val name = cursor.getString(nameCol) ?: continue
                        val size = cursor.getLong(sizeCol)
                        val modifiedMs = cursor.getLong(dateCol) * 1000L
                        val itemUri = Uri.withAppendedPath(collection, mediaId.toString())
                        results.add(
                            PdfHistoryItem(
                                id = "ms_$mediaId",
                                fileName = name,
                                uriString = itemUri.toString(),
                                displayLocation = "Downloads / PNG2PDF",
                                pageCount = 0,
                                sizeBytes = size,
                                createdAtMs = if (modifiedMs > 0L) modifiedMs else System.currentTimeMillis(),
                            )
                        )
                    }
                }
            }.onFailure { err ->
                AppLogger.warn(LogTag.STORAGE, "MediaStore PDF scan failed: ${err.message}")
            }
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "PNG2PDF",
            )
            if (dir.isDirectory) {
                dir.listFiles { f -> f.isFile && f.extension.equals("pdf", ignoreCase = true) }
                    ?.sortedByDescending { it.lastModified() }
                    ?.forEach { file ->
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                        results.add(
                            PdfHistoryItem(
                                id = UUID.nameUUIDFromBytes(file.absolutePath.toByteArray()).toString(),
                                fileName = file.name,
                                uriString = uri.toString(),
                                displayLocation = "Downloads / PNG2PDF",
                                pageCount = 0,
                                sizeBytes = file.length(),
                                createdAtMs = file.lastModified(),
                            )
                        )
                    }
            }
        }
        return results
    }

    fun renamePdf(uriString: String, newFileName: String): Result<String> = runCatching {
        val safeName = NaturalNameComparator.ensurePdfExtension(newFileName)
        val uri = Uri.parse(uriString)
        if (uri.authority == MediaStore.AUTHORITY && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, safeName)
            }
            val updated = context.contentResolver.update(uri, values, null, null)
            if (updated <= 0) {
                throw IllegalStateException("MediaStore could not rename '$safeName'")
            }
            AppLogger.info(LogTag.STORAGE, "Renamed PDF to '$safeName'")
            safeName
        } else {
            val doc = DocumentFile.fromSingleUri(context, uri)
            if (doc != null && doc.renameTo(safeName)) {
                AppLogger.info(LogTag.STORAGE, "Renamed document PDF to '$safeName'")
                safeName
            } else {
                throw IllegalStateException("This file provider does not allow renaming")
            }
        }
    }

    fun deletePdfFromDevice(uriString: String): Boolean {
        return runCatching {
            val uri = Uri.parse(uriString)
            val deletedRows = if (uri.authority == MediaStore.AUTHORITY) {
                context.contentResolver.delete(uri, null, null)
            } else {
                0
            }
            if (deletedRows > 0) {
                AppLogger.info(LogTag.STORAGE, "Deleted PDF from MediaStore: $uriString")
                true
            } else {
                val docDeleted = DocumentFile.fromSingleUri(context, uri)?.delete() == true
                if (docDeleted) {
                    AppLogger.info(LogTag.STORAGE, "Deleted PDF via DocumentFile: $uriString")
                }
                docDeleted
            }
        }.onFailure { err ->
            AppLogger.warn(LogTag.STORAGE, "Delete PDF failed: ${err.message}")
        }.getOrDefault(false)
    }
}
