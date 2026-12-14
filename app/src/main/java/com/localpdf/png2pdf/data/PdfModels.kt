package com.localpdf.png2pdf.data

import kotlinx.serialization.Serializable

enum class ConversionMode {
    MERGE_SINGLE,
    SEPARATE_FILES,
}

enum class PageSizePreset(val rustName: String) {
    FIT_IMAGE("FIT_IMAGE"),
    A4("A4"),
    LETTER("LETTER"),
}

enum class PageOrientation(val rustName: String) {
    AUTO("AUTO"),
    PORTRAIT("PORTRAIT"),
    LANDSCAPE("LANDSCAPE"),
}

enum class PageMargin(val rustName: String) {
    NONE("NONE"),
    SMALL("SMALL"),
    NORMAL("NORMAL"),
}

enum class QualityPreset(val rustName: String) {
    ORIGINAL("ORIGINAL"),
    BALANCED("BALANCED"),
    COMPACT("COMPACT"),
}

enum class ThemeMode {
    AUTO,
    LIGHT,
    DARK,
}

data class AppSettings(
    val conversionMode: ConversionMode = ConversionMode.MERGE_SINGLE,
    val pageSize: PageSizePreset = PageSizePreset.FIT_IMAGE,
    val orientation: PageOrientation = PageOrientation.AUTO,
    val margin: PageMargin = PageMargin.NONE,
    val quality: QualityPreset = QualityPreset.BALANCED,
    val themeMode: ThemeMode = ThemeMode.AUTO,
    val dynamicColor: Boolean = false,
    val autoCheckUpdates: Boolean = true,
)

data class PageItem(
    val id: String,
    val sourceUriString: String,
    val localCachePath: String,
    val displayName: String,
    val sizeBytes: Long,
    val widthPx: Int,
    val heightPx: Int,
    val rotationDegrees: Int = 0,
)

@Serializable
data class PdfHistoryItem(
    val id: String,
    val fileName: String,
    val uriString: String,
    val displayLocation: String,
    val pageCount: Int,
    val sizeBytes: Long,
    val createdAtMs: Long,
    val isImported: Boolean = false,
)

enum class LibrarySortOrder {
    DATE_DESC,
    DATE_ASC,
    NAME_ASC,
    SIZE_DESC,
}

enum class LibraryViewMode {
    LIST,
    GRID,
}

object PdfLibraryHelpers {
    fun filterAndSort(
        items: List<PdfHistoryItem>,
        query: String,
        sortOrder: LibrarySortOrder,
    ): List<PdfHistoryItem> {
        val trimmed = query.trim()
        val filtered = if (trimmed.isEmpty()) {
            items
        } else {
            items.filter { item ->
                item.fileName.contains(trimmed, ignoreCase = true) ||
                    item.displayLocation.contains(trimmed, ignoreCase = true)
            }
        }
        return when (sortOrder) {
            LibrarySortOrder.DATE_DESC -> filtered.sortedByDescending { it.createdAtMs }
            LibrarySortOrder.DATE_ASC -> filtered.sortedBy { it.createdAtMs }
            LibrarySortOrder.NAME_ASC -> filtered.sortedWith { a, b ->
                NaturalNameComparator.compare(a.fileName, b.fileName)
            }
            LibrarySortOrder.SIZE_DESC -> filtered.sortedByDescending { it.sizeBytes }
        }
    }

    fun mergeLibraryItems(
        scanned: List<PdfHistoryItem>,
        stored: List<PdfHistoryItem>,
    ): List<PdfHistoryItem> {
        val byUri = LinkedHashMap<String, PdfHistoryItem>()
        for (item in stored) {
            byUri[item.uriString] = item
        }
        for (diskItem in scanned) {
            val existing = byUri[diskItem.uriString]
            if (existing == null) {
                byUri[diskItem.uriString] = diskItem
            } else {
                byUri[diskItem.uriString] = existing.copy(
                    fileName = diskItem.fileName,
                    sizeBytes = if (diskItem.sizeBytes > 0L) diskItem.sizeBytes else existing.sizeBytes,
                    pageCount = if (existing.pageCount > 0) existing.pageCount else diskItem.pageCount,
                    displayLocation = diskItem.displayLocation,
                )
            }
        }
        return byUri.values.sortedByDescending { it.createdAtMs }
    }
}

data class ConversionProgress(
    val currentPage: Int,
    val totalPages: Int,
    val currentFileName: String,
    val currentBatchIndex: Int = 1,
    val totalBatchCount: Int = 1,
)

data class ConversionResultSummary(
    val createdItems: List<PdfHistoryItem>,
    val totalSourceBytes: Long,
    val elapsedMs: Long,
)
