package com.localpdf.png2pdf.data

import android.content.Context
import android.net.Uri
import com.localpdf.png2pdf.logging.AppLogger
import com.localpdf.png2pdf.logging.LogTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

class PdfLibraryRepository(
    private val context: Context,
    private val storageManager: PdfStorageManager,
    private val thumbnailCache: PdfThumbnailCache,
) {
    companion object {
        private const val MAX_ITEMS = 300
    }

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
    }
    private val historyFile = File(context.filesDir, "history.json")
    private val _items = MutableStateFlow<List<PdfHistoryItem>>(emptyList())
    val items: StateFlow<List<PdfHistoryItem>> = _items.asStateFlow()

    suspend fun loadAndRefresh() = withContext(Dispatchers.IO) {
        val stored = readStored()
        val scanned = storageManager.scanDownloadsPdfs()
        val merged = PdfLibraryHelpers.mergeLibraryItems(scanned, stored).take(MAX_ITEMS)
        _items.value = merged
        persist(merged)
        AppLogger.debug(
            LogTag.STORAGE,
            "Library refreshed: ${merged.size} PDF(s) (${scanned.size} in Downloads/PNG2PDF)"
        )
    }

    suspend fun addAll(newItems: List<PdfHistoryItem>) = withContext(Dispatchers.IO) {
        if (newItems.isEmpty()) return@withContext
        val updated = PdfLibraryHelpers.mergeLibraryItems(newItems, _items.value).take(MAX_ITEMS)
        _items.value = updated
        persist(updated)
    }

    suspend fun importExternalPdfs(uris: List<Uri>): Int = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext 0
        val imported = mutableListOf<PdfHistoryItem>()
        for (uri in uris) {
            val uriStr = uri.toString()
            val (name, size) = storageManager.queryPdfMeta(uri)
            val meta = thumbnailCache.getOrGenerate(uriStr, size)
            if (meta.pageCount <= 0 && !storageManager.isUriReadable(uriStr)) {
                AppLogger.warn(LogTag.IMPORT, "Skipped unreadable PDF: $uriStr")
                continue
            }
            imported.add(
                PdfHistoryItem(
                    id = UUID.randomUUID().toString(),
                    fileName = name,
                    uriString = uriStr,
                    displayLocation = "Imported",
                    pageCount = meta.pageCount.coerceAtLeast(1),
                    sizeBytes = size,
                    createdAtMs = System.currentTimeMillis(),
                    isImported = true,
                )
            )
        }
        if (imported.isNotEmpty()) {
            val updated = PdfLibraryHelpers.mergeLibraryItems(imported, _items.value).take(MAX_ITEMS)
            _items.value = updated
            persist(updated)
            AppLogger.info(LogTag.IMPORT, "Imported ${imported.size} external PDF(s) into library")
        }
        imported.size
    }

    suspend fun updatePageCount(id: String, pageCount: Int) = withContext(Dispatchers.IO) {
        if (pageCount <= 0) return@withContext
        var changed = false
        val updated = _items.value.map { item ->
            if (item.id == id && item.pageCount != pageCount) {
                changed = true
                item.copy(pageCount = pageCount)
            } else {
                item
            }
        }
        if (changed) {
            _items.value = updated
            persist(updated)
        }
    }

    suspend fun renameItem(id: String, newName: String): Result<String> = withContext(Dispatchers.IO) {
        val target = _items.value.firstOrNull { it.id == id }
            ?: return@withContext Result.failure(IllegalArgumentException("PDF item not found"))

        val renameRes = storageManager.renamePdf(target.uriString, newName)
        renameRes.onSuccess { finalName ->
            val updated = _items.value.map { item ->
                if (item.id == id) item.copy(fileName = finalName) else item
            }
            _items.value = updated
            persist(updated)
        }
        renameRes
    }

    suspend fun deleteItem(id: String, deleteFromDevice: Boolean): Boolean = withContext(Dispatchers.IO) {
        val target = _items.value.firstOrNull { it.id == id } ?: return@withContext false
        val deviceDeleted = if (deleteFromDevice) {
            storageManager.deletePdfFromDevice(target.uriString)
        } else {
            false
        }
        val updated = _items.value.filterNot { it.id == id }
        _items.value = updated
        persist(updated)
        deviceDeleted
    }

    suspend fun clearListOnly() = withContext(Dispatchers.IO) {
        _items.value = emptyList()
        runCatching { historyFile.delete() }
    }

    private fun readStored(): List<PdfHistoryItem> {
        if (!historyFile.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<PdfHistoryItem>>(historyFile.readText())
        }.onFailure {
            AppLogger.warn(LogTag.STORAGE, "Failed to read history.json: ${it.message}")
        }.getOrDefault(emptyList())
    }

    private fun persist(list: List<PdfHistoryItem>) {
        runCatching {
            val tmp = File(context.filesDir, "history.json.tmp")
            tmp.writeText(json.encodeToString(list))
            if (!tmp.renameTo(historyFile)) {
                historyFile.writeText(json.encodeToString(list))
                tmp.delete()
            }
        }.onFailure {
            AppLogger.error(LogTag.STORAGE, "Failed to persist history.json", it)
        }
    }
}
