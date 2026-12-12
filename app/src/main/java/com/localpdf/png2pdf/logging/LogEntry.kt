package com.localpdf.png2pdf.logging

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class LogLevel {
    DEBUG,
    INFO,
    WARN,
    ERROR,
}

enum class LogTag {
    UI,
    IMPORT,
    RUST_PDF,
    STORAGE,
    UPDATER,
    CRASH,
}

data class LogEntry(
    val id: Long,
    val timestampMs: Long,
    val level: LogLevel,
    val tag: LogTag,
    val message: String,
    val details: String? = null,
) {
    fun formatLine(): String {
        val fmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
        val timeStr = fmt.format(Date(timestampMs))
        val base = "[$timeStr] [${level.name}] [${tag.name}] $message"
        return if (details.isNullOrBlank()) base else "$base\n$details"
    }
}
