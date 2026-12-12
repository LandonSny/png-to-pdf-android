package com.localpdf.png2pdf.rust

import com.localpdf.png2pdf.logging.AppLogger
import com.localpdf.png2pdf.logging.LogLevel
import com.localpdf.png2pdf.logging.LogTag
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class RustPageInput(
    val path: String,
    val rotationDegrees: Int,
    val displayName: String,
)

@Serializable
data class RustPdfRequest(
    val pages: List<RustPageInput>,
    val outputPath: String,
    val pageSize: String,
    val orientation: String,
    val margin: String,
    val quality: String,
)

@Serializable
data class RustLogEntry(
    val level: String,
    val message: String,
)

@Serializable
data class RustPdfResult(
    val outputPath: String,
    val pageCount: Int,
    val outputBytes: Long,
    val elapsedMs: Long,
    val logs: List<RustLogEntry> = emptyList(),
)

@Serializable
data class RustNativeResponse(
    val ok: Boolean,
    val result: RustPdfResult? = null,
    val error: String? = null,
)

object RustPdfBridge {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Volatile
    private var loaded: Boolean = false

    @Volatile
    private var loadError: String? = null

    init {
        try {
            System.loadLibrary("pdf_engine")
            loaded = true
        } catch (t: Throwable) {
            loadError = t.message ?: t.javaClass.simpleName
            AppLogger.error(LogTag.RUST_PDF, "Failed to load native library pdf_engine", t)
        }
    }

    fun engineVersion(): String {
        if (!loaded) return "unavailable ($loadError)"
        return runCatching { nativeEngineVersion() }
            .getOrElse { "error (${it.message})" }
    }

    fun generatePdf(
        request: RustPdfRequest,
        onProgress: (current: Int, total: Int, fileName: String) -> Unit,
        isCancelled: () -> Boolean,
    ): RustPdfResult {
        if (!loaded) {
            throw IllegalStateException("Rust PDF engine not loaded: $loadError")
        }

        val reqJson = json.encodeToString(request)
        val callback = object : RustProgressCallback {
            override fun onProgress(current: Int, total: Int, fileName: String) {
                onProgress(current, total, fileName)
            }

            override fun onLog(level: String, message: String) {
                val mapped = when (level.uppercase()) {
                    "ERROR" -> LogLevel.ERROR
                    "WARN" -> LogLevel.WARN
                    "DEBUG" -> LogLevel.DEBUG
                    else -> LogLevel.INFO
                }
                AppLogger.log(mapped, LogTag.RUST_PDF, message)
            }

            override fun isCancelled(): Boolean = isCancelled()
        }

        val rawResponse = nativeGeneratePdf(reqJson, callback)
        val decoded = json.decodeFromString<RustNativeResponse>(rawResponse)
        if (!decoded.ok || decoded.result == null) {
            throw IllegalStateException(decoded.error ?: "Unknown Rust PDF engine error")
        }
        return decoded.result
    }

    @JvmStatic
    private external fun nativeEngineVersion(): String

    @JvmStatic
    private external fun nativeGeneratePdf(
        requestJson: String,
        callback: RustProgressCallback,
    ): String
}
