package com.localpdf.png2pdf.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import com.localpdf.png2pdf.logging.AppLogger
import com.localpdf.png2pdf.logging.LogTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

data class PdfThumbMeta(
    val thumbnailPath: String?,
    val pageCount: Int,
)

class PdfThumbnailCache(private val context: Context) {

    private val thumbDir = File(context.cacheDir, "pdf_thumbs").apply { mkdirs() }
    private val memoryCache = ConcurrentHashMap<String, PdfThumbMeta>()
    private val renderMutex = Mutex()

    suspend fun getOrGenerate(uriString: String, sizeBytes: Long): PdfThumbMeta {
        val cacheKey = sha256("$uriString|$sizeBytes")
        memoryCache[cacheKey]?.let { cached ->
            if (cached.thumbnailPath == null || File(cached.thumbnailPath).exists()) {
                return cached
            }
        }

        return withContext(Dispatchers.IO) {
            renderMutex.withLock {
                memoryCache[cacheKey]?.let { cached ->
                    if (cached.thumbnailPath == null || File(cached.thumbnailPath).exists()) {
                        return@withLock cached
                    }
                }

                val outFile = File(thumbDir, "$cacheKey.jpg")
                var pageCount = 0
                var thumbPath: String? = null

                runCatching {
                    val uri = Uri.parse(uriString)
                    val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                        ?: return@runCatching
                    pfd.use { fd ->
                        PdfRenderer(fd).use { renderer ->
                            pageCount = renderer.pageCount
                            if (pageCount > 0) {
                                if (!outFile.exists() || outFile.length() == 0L) {
                                    renderer.openPage(0).use { page ->
                                        val targetW = 360
                                        val ratio = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
                                        val targetH = (targetW * ratio).toInt().coerceIn(120, 640)
                                        val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                                        try {
                                            Canvas(bmp).drawColor(Color.WHITE)
                                            page.render(
                                                bmp,
                                                null,
                                                null,
                                                PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY,
                                            )
                                            FileOutputStream(outFile).use { fos ->
                                                bmp.compress(Bitmap.CompressFormat.JPEG, 82, fos)
                                            }
                                        } finally {
                                            bmp.recycle()
                                        }
                                    }
                                }
                                if (outFile.exists() && outFile.length() > 0L) {
                                    thumbPath = outFile.absolutePath
                                }
                            }
                        }
                    }
                }.onFailure { err ->
                    AppLogger.debug(LogTag.STORAGE, "Thumbnail skipped for $uriString: ${err.message}")
                }

                val result = PdfThumbMeta(thumbnailPath = thumbPath, pageCount = pageCount)
                if (pageCount > 0) {
                    memoryCache[cacheKey] = result
                }
                result
            }
        }
    }

    fun clearCache() {
        memoryCache.clear()
        runCatching { thumbDir.listFiles()?.forEach { it.delete() } }
    }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }
}
