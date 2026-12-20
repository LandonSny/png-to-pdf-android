package com.localpdf.png2pdf.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.localpdf.png2pdf.BuildConfig
import com.localpdf.png2pdf.data.AppSettings
import com.localpdf.png2pdf.data.ConversionMode
import com.localpdf.png2pdf.data.ConversionProgress
import com.localpdf.png2pdf.data.ConversionResultSummary
import com.localpdf.png2pdf.data.ImportedImageResolver
import com.localpdf.png2pdf.data.LibrarySortOrder
import com.localpdf.png2pdf.data.LibraryViewMode
import com.localpdf.png2pdf.data.NaturalNameComparator
import com.localpdf.png2pdf.data.PageItem
import com.localpdf.png2pdf.data.PageMargin
import com.localpdf.png2pdf.data.PageOrientation
import com.localpdf.png2pdf.data.PageSizePreset
import com.localpdf.png2pdf.data.PdfConversionOrchestrator
import com.localpdf.png2pdf.data.PdfHistoryItem
import com.localpdf.png2pdf.data.PdfLibraryHelpers
import com.localpdf.png2pdf.data.PdfLibraryRepository
import com.localpdf.png2pdf.data.PdfStorageManager
import com.localpdf.png2pdf.data.PdfThumbMeta
import com.localpdf.png2pdf.data.PdfThumbnailCache
import com.localpdf.png2pdf.data.QualityPreset
import com.localpdf.png2pdf.data.SaveTarget
import com.localpdf.png2pdf.data.SettingsRepository
import com.localpdf.png2pdf.data.ThemeMode
import com.localpdf.png2pdf.logging.AppLogger
import com.localpdf.png2pdf.logging.LogEntry
import com.localpdf.png2pdf.logging.LogTag
import com.localpdf.png2pdf.rust.RustPdfBridge
import com.localpdf.png2pdf.updater.GitHubUpdateManager
import com.localpdf.png2pdf.updater.UpdateInfo
import com.localpdf.png2pdf.updater.UpdateStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class MainTab {
    CONVERTER,
    LIBRARY,
}

data class RemovedPageBackup(
    val item: PageItem,
    val index: Int,
)

class ConverterViewModel(application: Application) : AndroidViewModel(application) {

    private val imageResolver = ImportedImageResolver(application)
    val storageManager = PdfStorageManager(application)
    private val thumbnailCache = PdfThumbnailCache(application)
    private val settingsRepo = SettingsRepository(application)
    private val libraryRepo = PdfLibraryRepository(application, storageManager, thumbnailCache)
    private val orchestrator = PdfConversionOrchestrator(application, storageManager)
    val updateManager = GitHubUpdateManager(application)

    val settings: StateFlow<AppSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    private val _librarySearchQuery = MutableStateFlow("")
    val librarySearchQuery: StateFlow<String> = _librarySearchQuery.asStateFlow()

    private val _librarySortOrder = MutableStateFlow(LibrarySortOrder.DATE_DESC)
    val librarySortOrder: StateFlow<LibrarySortOrder> = _librarySortOrder.asStateFlow()

    private val _libraryViewMode = MutableStateFlow(LibraryViewMode.GRID)
    val libraryViewMode: StateFlow<LibraryViewMode> = _libraryViewMode.asStateFlow()

    private val _isRefreshingLibrary = MutableStateFlow(false)
    val isRefreshingLibrary: StateFlow<Boolean> = _isRefreshingLibrary.asStateFlow()

    private val _thumbnails = MutableStateFlow<Map<String, PdfThumbMeta>>(emptyMap())
    val thumbnails: StateFlow<Map<String, PdfThumbMeta>> = _thumbnails.asStateFlow()

    private val _previewingPdf = MutableStateFlow<PdfHistoryItem?>(null)
    val previewingPdf: StateFlow<PdfHistoryItem?> = _previewingPdf.asStateFlow()

    private val _showLogsScreen = MutableStateFlow(false)
    val showLogsScreen: StateFlow<Boolean> = _showLogsScreen.asStateFlow()

    private var lastUpdateInfo: UpdateInfo? = null

    val libraryItems: StateFlow<List<PdfHistoryItem>> = combine(
        libraryRepo.items,
        _librarySearchQuery,
        _librarySortOrder,
    ) { items, query, sort ->
        PdfLibraryHelpers.filterAndSort(items, query, sort)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val logEntries: StateFlow<List<LogEntry>> = AppLogger.entries

    private val _selectedTab = MutableStateFlow(MainTab.CONVERTER)
    val selectedTab: StateFlow<MainTab> = _selectedTab.asStateFlow()

    private val _pages = MutableStateFlow<List<PageItem>>(emptyList())
    val pages: StateFlow<List<PageItem>> = _pages.asStateFlow()

    private val _outputFileName = MutableStateFlow(defaultOutputFileName())
    val outputFileName: StateFlow<String> = _outputFileName.asStateFlow()

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    private val _conversionProgress = MutableStateFlow<ConversionProgress?>(null)
    val conversionProgress: StateFlow<ConversionProgress?> = _conversionProgress.asStateFlow()

    private val _conversionResult = MutableStateFlow<ConversionResultSummary?>(null)
    val conversionResult: StateFlow<ConversionResultSummary?> = _conversionResult.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _updateStatus = MutableStateFlow<UpdateStatus>(UpdateStatus.Idle)
    val updateStatus: StateFlow<UpdateStatus> = _updateStatus.asStateFlow()

    private val _removedBackup = MutableStateFlow<RemovedPageBackup?>(null)
    val removedBackup: StateFlow<RemovedPageBackup?> = _removedBackup.asStateFlow()

    private var conversionJob: Job? = null
    private var hasSuggestedNameFromFiles = false

    val rustEngineVersion: String by lazy { RustPdfBridge.engineVersion() }

    init {
        viewModelScope.launch {
            settingsRepo.migrateDefaultsIfNeeded()
        }
        refreshLibrary()
        viewModelScope.launch {
            settingsRepo.settingsFlow.collect { current ->
                if (current.autoCheckUpdates && _updateStatus.value is UpdateStatus.Idle) {
                    checkForUpdates(silent = true)
                }
            }
        }
    }

    fun selectTab(tab: MainTab) {
        _selectedTab.value = tab
        if (tab == MainTab.LIBRARY) {
            refreshLibrary()
        }
    }

    fun importImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isImporting.value = true
            try {
                val imported = imageResolver.resolve(uris)
                if (imported.isEmpty()) {
                    _lastError.value = "Could not decode selected image files."
                    return@launch
                }
                val wasEmpty = _pages.value.isEmpty()
                _pages.value = _pages.value + imported
                if (wasEmpty && !hasSuggestedNameFromFiles) {
                    val firstBase = imported.first().displayName.substringBeforeLast('.')
                    if (firstBase.isNotBlank()) {
                        _outputFileName.value = NaturalNameComparator.ensurePdfExtension(firstBase)
                        hasSuggestedNameFromFiles = true
                    }
                }
            } finally {
                _isImporting.value = false
            }
        }
    }

    fun updateOutputFileName(name: String) {
        _outputFileName.value = name
        hasSuggestedNameFromFiles = true
    }

    fun movePage(fromIndex: Int, toIndex: Int) {
        val list = _pages.value.toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return
        val moved = list.removeAt(fromIndex)
        list.add(toIndex, moved)
        _pages.value = list
    }

    fun rotatePage(pageId: String) {
        _pages.value = _pages.value.map { page ->
            if (page.id == pageId) {
                page.copy(rotationDegrees = (page.rotationDegrees + 90) % 360)
            } else {
                page
            }
        }
    }

    fun removePage(pageId: String) {
        val current = _pages.value
        val index = current.indexOfFirst { it.id == pageId }
        if (index < 0) return
        val target = current[index]
        _removedBackup.value = RemovedPageBackup(target, index)
        _pages.value = current.filterNot { it.id == pageId }
        AppLogger.info(LogTag.UI, "Removed page '${target.displayName}'")
    }

    fun undoLastRemove() {
        val backup = _removedBackup.value ?: return
        val current = _pages.value.toMutableList()
        val insertAt = backup.index.coerceIn(0, current.size)
        current.add(insertAt, backup.item)
        _pages.value = current
        _removedBackup.value = null
    }

    fun dismissUndoBackup() {
        val backup = _removedBackup.value ?: return
        imageResolver.deleteCachedFile(backup.item.localCachePath)
        _removedBackup.value = null
    }

    fun sortByName(ascending: Boolean) {
        _pages.value = if (ascending) {
            _pages.value.sortedWith { a, b -> NaturalNameComparator.compare(a.displayName, b.displayName) }
        } else {
            _pages.value.sortedWith { a, b -> NaturalNameComparator.compare(b.displayName, a.displayName) }
        }
        AppLogger.info(LogTag.UI, "Sorted pages by name (${if (ascending) "asc" else "desc"})")
    }

    fun reverseOrder() {
        _pages.value = _pages.value.reversed()
        AppLogger.info(LogTag.UI, "Reversed page order")
    }

    fun clearAllPages() {
        _removedBackup.value = null
        _pages.value = emptyList()
        imageResolver.clearAllCached()
        _outputFileName.value = defaultOutputFileName()
        hasSuggestedNameFromFiles = false
        AppLogger.info(LogTag.UI, "Cleared all pages")
    }

    fun setConversionMode(mode: ConversionMode) = updateSettings { it.copy(conversionMode = mode) }
    fun setPageSize(size: PageSizePreset) = updateSettings { it.copy(pageSize = size) }
    fun setOrientation(orientation: PageOrientation) = updateSettings { it.copy(orientation = orientation) }
    fun setMargin(margin: PageMargin) = updateSettings { it.copy(margin = margin) }
    fun setQuality(quality: QualityPreset) = updateSettings { it.copy(quality = quality) }
    fun setThemeMode(theme: ThemeMode) = updateSettings { it.copy(themeMode = theme) }
    fun setDynamicColor(enabled: Boolean) = updateSettings { it.copy(dynamicColor = enabled) }
    fun setAutoCheckUpdates(enabled: Boolean) = updateSettings { it.copy(autoCheckUpdates = enabled) }

    private fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            settingsRepo.update(transform)
        }
    }

    fun startConversion(saveTarget: SaveTarget = SaveTarget.DefaultDownloads) {
        val currentPages = _pages.value
        if (currentPages.isEmpty()) return
        if (conversionJob?.isActive == true) return

        val currentSettings = settings.value
        val desiredName = _outputFileName.value.ifBlank { defaultOutputFileName() }

        conversionJob = viewModelScope.launch {
            _conversionProgress.value = ConversionProgress(
                currentPage = 1,
                totalPages = currentPages.size,
                currentFileName = currentPages.first().displayName,
            )
            try {
                val summary = orchestrator.convert(
                    pages = currentPages,
                    settings = currentSettings,
                    desiredOutputBaseName = desiredName,
                    saveTarget = saveTarget,
                    onProgress = { prog -> _conversionProgress.value = prog },
                )
                libraryRepo.addAll(summary.createdItems)
                _conversionResult.value = summary
            } catch (_: CancellationException) {
                // Cancelled cleanly
            } catch (t: Throwable) {
                _lastError.value = t.message ?: "PDF generation failed"
            } finally {
                _conversionProgress.value = null
            }
        }
    }

    fun cancelConversion() {
        conversionJob?.cancel()
        conversionJob = null
        _conversionProgress.value = null
    }

    fun dismissConversionResult(clearPagesAfter: Boolean = false) {
        _conversionResult.value = null
        if (clearPagesAfter) {
            clearAllPages()
        }
    }

    fun dismissError() {
        _lastError.value = null
    }

    fun refreshLibrary() {
        if (_isRefreshingLibrary.value) return
        viewModelScope.launch {
            _isRefreshingLibrary.value = true
            try {
                libraryRepo.loadAndRefresh()
            } finally {
                _isRefreshingLibrary.value = false
            }
        }
    }

    fun importExternalPdfs(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isRefreshingLibrary.value = true
            try {
                val count = libraryRepo.importExternalPdfs(uris)
                if (count == 0) {
                    _lastError.value = "Could not import selected PDF file(s)."
                }
            } finally {
                _isRefreshingLibrary.value = false
            }
        }
    }

    fun ensureThumbnail(item: PdfHistoryItem) {
        if (_thumbnails.value.containsKey(item.uriString)) return
        viewModelScope.launch {
            val meta = thumbnailCache.getOrGenerate(item.uriString, item.sizeBytes)
            _thumbnails.value = _thumbnails.value + (item.uriString to meta)
            if (item.pageCount <= 0 && meta.pageCount > 0) {
                libraryRepo.updatePageCount(item.id, meta.pageCount)
            }
        }
    }

    fun setLibrarySearch(query: String) {
        _librarySearchQuery.value = query
    }

    fun setLibrarySort(order: LibrarySortOrder) {
        _librarySortOrder.value = order
    }

    fun toggleLibraryViewMode() {
        _libraryViewMode.value = if (_libraryViewMode.value == LibraryViewMode.GRID) {
            LibraryViewMode.LIST
        } else {
            LibraryViewMode.GRID
        }
    }

    fun renameLibraryItem(id: String, newName: String) {
        viewModelScope.launch {
            libraryRepo.renameItem(id, newName).onFailure { err ->
                _lastError.value = err.message ?: "Rename failed"
            }
        }
    }

    fun deleteLibraryItem(id: String, deleteFromDevice: Boolean) {
        viewModelScope.launch {
            libraryRepo.deleteItem(id, deleteFromDevice)
        }
    }

    fun clearLibraryList() {
        viewModelScope.launch {
            libraryRepo.clearListOnly()
        }
    }

    fun openInAppPreview(item: PdfHistoryItem) {
        _previewingPdf.value = item
    }

    fun closeInAppPreview() {
        _previewingPdf.value = null
    }

    fun openLogs() {
        _showLogsScreen.value = true
    }

    fun closeLogs() {
        _showLogsScreen.value = false
    }

    fun checkForUpdates(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) {
                _updateStatus.value = UpdateStatus.Checking
            }
            val result = updateManager.checkLatestRelease()
            result.fold(
                onSuccess = { info ->
                    _updateStatus.value = if (info != null) {
                        UpdateStatus.Available(info)
                    } else if (silent) {
                        UpdateStatus.Idle
                    } else {
                        UpdateStatus.UpToDate(BuildConfig.VERSION_NAME)
                    }
                },
                onFailure = { err ->
                    _updateStatus.value = if (silent) {
                        UpdateStatus.Idle
                    } else {
                        UpdateStatus.Error(err.message ?: "Failed to check updates")
                    }
                }
            )
        }
    }

    fun downloadUpdate(info: UpdateInfo) {
        lastUpdateInfo = info
        viewModelScope.launch {
            _updateStatus.value = UpdateStatus.Downloading(0, 0L, info.apkSizeBytes)
            val result = updateManager.downloadAndVerifyApk(info) { pct, dl, total ->
                _updateStatus.value = UpdateStatus.Downloading(pct, dl, total)
            }
            result.fold(
                onSuccess = { file ->
                    _updateStatus.value = UpdateStatus.ReadyToInstall(file)
                },
                onFailure = { err ->
                    _updateStatus.value = UpdateStatus.Error(err.message ?: "Download failed")
                }
            )
        }
    }

    fun retryUpdateAction() {
        val pending = lastUpdateInfo
        if (pending != null) {
            downloadUpdate(pending)
        } else {
            checkForUpdates(silent = false)
        }
    }

    fun dismissUpdateState() {
        _updateStatus.value = UpdateStatus.Idle
    }

    fun buildFullLogText(): String = AppLogger.formatFullReport(rustEngineVersion)

    fun buildDiagnosticsHeader(): String = AppLogger.buildDiagnosticsHeader(rustEngineVersion)

    fun exportLogFile(): File = AppLogger.exportReportFile(getApplication(), rustEngineVersion)

    fun clearLogs() {
        AppLogger.clear()
    }

    private fun defaultOutputFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return "document_$stamp.pdf"
    }
}
