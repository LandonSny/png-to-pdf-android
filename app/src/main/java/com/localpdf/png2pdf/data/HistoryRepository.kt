package com.localpdf.png2pdf.data

import android.content.Context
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

class HistoryRepository(private val context: Context) {

    companion object {
        private const val MAX_ITEMS = 200
    }

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
    }
    private val historyFile = File(context.filesDir, "history.json")
    private val _items = MutableStateFlow<List<PdfHistoryItem>>(emptyList())
    val items: StateFlow<List<PdfHistoryItem>> = _items.asStateFlow()

    suspend fun load() = withContext(Dispatchers.IO) {
        if (!historyFile.exists()) {
            _items.value = emptyList()
            return@withContext
        }
        val parsed = runCatching {
            json.decodeFromString<List<PdfHistoryItem>>(historyFile.readText())
        }.onFailure {
            AppLogger.warn(LogTag.STORAGE, "Failed to read history.json: ${it.message}")
        }.getOrDefault(emptyList())
        _items.value = parsed.sortedByDescending { it.createdAtMs }.take(MAX_ITEMS)
    }

    suspend fun addAll(newItems: List<PdfHistoryItem>) = withContext(Dispatchers.IO) {
        if (newItems.isEmpty()) return@withContext
        val updated = (newItems.reversed() + _items.value).take(MAX_ITEMS)
        _items.value = updated
        persist(updated)
    }

    suspend fun remove(id: String) = withContext(Dispatchers.IO) {
        val updated = _items.value.filterNot { it.id == id }
        _items.value = updated
        persist(updated)
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        _items.value = emptyList()
        runCatching { historyFile.delete() }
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
