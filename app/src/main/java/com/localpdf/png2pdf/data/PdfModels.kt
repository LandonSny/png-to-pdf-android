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
    val pageSize: PageSizePreset = PageSizePreset.A4,
    val orientation: PageOrientation = PageOrientation.AUTO,
    val margin: PageMargin = PageMargin.SMALL,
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
)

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
