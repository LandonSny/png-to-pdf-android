package com.localpdf.png2pdf.data

import android.content.Context
import com.localpdf.png2pdf.logging.AppLogger
import com.localpdf.png2pdf.logging.LogTag
import com.localpdf.png2pdf.rust.RustPageInput
import com.localpdf.png2pdf.rust.RustPdfBridge
import com.localpdf.png2pdf.rust.RustPdfRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class PdfConversionOrchestrator(
    private val context: Context,
    private val storageManager: PdfStorageManager,
) {

    suspend fun convert(
        pages: List<PageItem>,
        settings: AppSettings,
        desiredOutputBaseName: String,
        saveTarget: SaveTarget,
        onProgress: (ConversionProgress) -> Unit,
    ): ConversionResultSummary = withContext(Dispatchers.IO) {
        require(pages.isNotEmpty()) { "No images selected" }
        val coroutineCtx = currentCoroutineContext()
        val tempDir = File(context.cacheDir, "pdf_work").apply { mkdirs() }
        val startedMs = System.currentTimeMillis()
        val totalSourceBytes = pages.sumOf { it.sizeBytes }

        try {
            val created = when (settings.conversionMode) {
                ConversionMode.MERGE_SINGLE -> {
                    val tempOut = File(tempDir, "${UUID.randomUUID()}.pdf")
                    val req = RustPdfRequest(
                        pages = pages.map {
                            RustPageInput(
                                path = it.localCachePath,
                                rotationDegrees = it.rotationDegrees,
                                displayName = it.displayName,
                            )
                        },
                        outputPath = tempOut.absolutePath,
                        pageSize = settings.pageSize.rustName,
                        orientation = settings.orientation.rustName,
                        margin = settings.margin.rustName,
                        quality = settings.quality.rustName,
                    )

                    val rustResult = RustPdfBridge.generatePdf(
                        request = req,
                        onProgress = { cur, total, name ->
                            onProgress(ConversionProgress(cur, total, name, 1, 1))
                        },
                        isCancelled = { !coroutineCtx.isActive },
                    )
                    coroutineCtx.ensureActive()

                    val finalName = NaturalNameComparator.ensurePdfExtension(desiredOutputBaseName)
                    val saved = storageManager.savePdfFile(tempOut, finalName, saveTarget)
                    listOf(
                        PdfHistoryItem(
                            id = UUID.randomUUID().toString(),
                            fileName = saved.fileName,
                            uriString = saved.uri.toString(),
                            displayLocation = saved.displayLocation,
                            pageCount = rustResult.pageCount,
                            sizeBytes = saved.sizeBytes,
                            createdAtMs = System.currentTimeMillis(),
                        )
                    )
                }

                ConversionMode.SEPARATE_FILES -> {
                    val usedNames = mutableSetOf<String>()
                    val results = mutableListOf<PdfHistoryItem>()
                    val totalFiles = pages.size

                    for ((idx, page) in pages.withIndex()) {
                        coroutineCtx.ensureActive()
                        val tempOut = File(tempDir, "${UUID.randomUUID()}.pdf")
                        val rawBase = page.displayName.substringBeforeLast('.')
                        val uniqueName = NaturalNameComparator.deduplicateFileName(rawBase, usedNames)

                        val req = RustPdfRequest(
                            pages = listOf(
                                RustPageInput(
                                    path = page.localCachePath,
                                    rotationDegrees = page.rotationDegrees,
                                    displayName = page.displayName,
                                )
                            ),
                            outputPath = tempOut.absolutePath,
                            pageSize = settings.pageSize.rustName,
                            orientation = settings.orientation.rustName,
                            margin = settings.margin.rustName,
                            quality = settings.quality.rustName,
                        )

                        RustPdfBridge.generatePdf(
                            request = req,
                            onProgress = { _, _, name ->
                                onProgress(
                                    ConversionProgress(
                                        currentPage = idx + 1,
                                        totalPages = totalFiles,
                                        currentFileName = name,
                                        currentBatchIndex = idx + 1,
                                        totalBatchCount = totalFiles,
                                    )
                                )
                            },
                            isCancelled = { !coroutineCtx.isActive },
                        )
                        coroutineCtx.ensureActive()

                        val effectiveTarget = if (saveTarget is SaveTarget.SingleDocumentUri) {
                            SaveTarget.DefaultDownloads
                        } else {
                            saveTarget
                        }

                        val saved = storageManager.savePdfFile(tempOut, uniqueName, effectiveTarget)
                        runCatching { tempOut.delete() }

                        results.add(
                            PdfHistoryItem(
                                id = UUID.randomUUID().toString(),
                                fileName = saved.fileName,
                                uriString = saved.uri.toString(),
                                displayLocation = saved.displayLocation,
                                pageCount = 1,
                                sizeBytes = saved.sizeBytes,
                                createdAtMs = System.currentTimeMillis(),
                            )
                        )
                    }
                    results
                }
            }

            val elapsed = System.currentTimeMillis() - startedMs
            AppLogger.info(
                LogTag.RUST_PDF,
                "Conversion finished: ${created.size} file(s), total ${created.sumOf { it.sizeBytes }} bytes in ${elapsed} ms"
            )
            ConversionResultSummary(
                createdItems = created,
                totalSourceBytes = totalSourceBytes,
                elapsedMs = elapsed,
            )
        } catch (ce: CancellationException) {
            AppLogger.warn(LogTag.RUST_PDF, "Conversion cancelled")
            throw ce
        } catch (t: Throwable) {
            AppLogger.error(LogTag.RUST_PDF, "Conversion failed: ${t.message}", t)
            throw t
        } finally {
            runCatching {
                tempDir.listFiles()?.forEach { it.delete() }
            }
        }
    }
}
