package com.localpdf.png2pdf.logging

import android.content.Context
import android.os.Build
import com.localpdf.png2pdf.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

object AppLogger {
    const val MAX_MEMORY_ENTRIES = 2000
    private const val MAX_LOG_FILE_BYTES = 512 * 1024L

    private val lock = Any()
    private val nextId = AtomicLong(1L)
    private val buffer = ArrayDeque<LogEntry>(MAX_MEMORY_ENTRIES)
    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()

    @Volatile
    private var logFile: File? = null

    @Volatile
    private var lastCrashFile: File? = null

    fun init(context: Context) {
        val logsDir = File(context.filesDir, "logs").apply { mkdirs() }
        val mainLog = File(logsDir, "app.log")
        val crashLog = File(logsDir, "last_crash.log")
        logFile = mainLog
        lastCrashFile = crashLog

        if (crashLog.exists() && crashLog.length() > 0L) {
            val crashText = runCatching { crashLog.readText() }.getOrNull()
            if (!crashText.isNullOrBlank()) {
                log(
                    level = LogLevel.ERROR,
                    tag = LogTag.CRASH,
                    message = "Previous session terminated with an uncaught exception",
                    details = crashText.take(4000),
                )
            }
        }

        info(LogTag.UI, "Logger initialized (app v${BuildConfig.VERSION_NAME}, SDK ${Build.VERSION.SDK_INT})")
    }

    fun debug(tag: LogTag, message: String, details: String? = null) =
        log(LogLevel.DEBUG, tag, message, details)

    fun info(tag: LogTag, message: String, details: String? = null) =
        log(LogLevel.INFO, tag, message, details)

    fun warn(tag: LogTag, message: String, details: String? = null) =
        log(LogLevel.WARN, tag, message, details)

    fun error(tag: LogTag, message: String, throwable: Throwable? = null, details: String? = null) {
        val combined = buildString {
            if (!details.isNullOrBlank()) {
                append(details)
            }
            if (throwable != null) {
                if (isNotEmpty()) append('\n')
                append(throwable.stackTraceToString())
            }
        }.ifBlank { null }
        log(LogLevel.ERROR, tag, message, combined)
    }

    fun log(level: LogLevel, tag: LogTag, message: String, details: String? = null) {
        val entry = LogEntry(
            id = nextId.getAndIncrement(),
            timestampMs = System.currentTimeMillis(),
            level = level,
            tag = tag,
            message = message,
            details = details,
        )

        synchronized(lock) {
            if (buffer.size >= MAX_MEMORY_ENTRIES) {
                buffer.removeFirst()
            }
            buffer.addLast(entry)
            _entries.value = buffer.toList()
            appendToDiskLocked(entry)
        }
    }

    private fun appendToDiskLocked(entry: LogEntry) {
        val target = logFile ?: return
        runCatching {
            if (target.exists() && target.length() > MAX_LOG_FILE_BYTES) {
                val backup = File(target.parentFile, "app.log.1")
                if (backup.exists()) backup.delete()
                target.renameTo(backup)
            }
            val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
            val line = "[${fmt.format(Date(entry.timestampMs))}] [${entry.level.name}] [${entry.tag.name}] ${entry.message}" +
                (entry.details?.let { "\n$it" } ?: "") + "\n"
            target.appendText(line)
        }
    }

    fun clear() {
        synchronized(lock) {
            buffer.clear()
            _entries.value = emptyList()
            runCatching { logFile?.writeText("") }
            runCatching { lastCrashFile?.delete() }
        }
    }

    fun buildDiagnosticsHeader(rustVersion: String): String {
        val abis = Build.SUPPORTED_ABIS.joinToString(", ")
        return buildString {
            appendLine("=== PNG to PDF Diagnostics ===")
            appendLine("App Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("GitHub Repo: ${BuildConfig.GITHUB_REPO}")
            appendLine("Rust Engine: $rustVersion")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("ABIs: $abis")
            appendLine("==============================")
        }
    }

    fun formatFullReport(rustVersion: String, entriesSubset: List<LogEntry> = entries.value): String {
        return buildString {
            append(buildDiagnosticsHeader(rustVersion))
            appendLine()
            if (entriesSubset.isEmpty()) {
                appendLine("(no log entries)")
            } else {
                entriesSubset.forEach { appendLine(it.formatLine()) }
            }
        }
    }

    fun exportReportFile(context: Context, rustVersion: String): File {
        val exportDir = File(context.cacheDir, "logs").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val out = File(exportDir, "png2pdf_logs_$stamp.txt")
        out.writeText(formatFullReport(rustVersion))
        return out
    }

    fun writeCrashSync(context: Context, threadName: String, throwable: Throwable) {
        val logsDir = File(context.filesDir, "logs").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
        val payload = buildString {
            appendLine("Crash at $stamp on thread '$threadName'")
            appendLine(throwable.stackTraceToString())
        }
        runCatching { File(logsDir, "last_crash.log").writeText(payload) }
        runCatching { File(logsDir, "app.log").appendText("[CRASH] $payload\n") }
    }
}
