package com.localpdf.png2pdf

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import com.localpdf.png2pdf.data.ConversionMode
import com.localpdf.png2pdf.data.NaturalNameComparator
import com.localpdf.png2pdf.data.SaveTarget
import com.localpdf.png2pdf.logging.AppLogger
import com.localpdf.png2pdf.logging.LogTag
import com.localpdf.png2pdf.ui.ConverterViewModel
import com.localpdf.png2pdf.ui.MainTab
import com.localpdf.png2pdf.ui.components.ConversionProgressDialog
import com.localpdf.png2pdf.ui.components.ConversionResultSheet
import com.localpdf.png2pdf.ui.components.PdfPreviewDialog
import com.localpdf.png2pdf.ui.components.SettingsBottomSheet
import com.localpdf.png2pdf.ui.screens.ConverterScreen
import com.localpdf.png2pdf.ui.screens.LogsScreen
import com.localpdf.png2pdf.ui.screens.PdfLibraryScreen
import com.localpdf.png2pdf.ui.theme.PngToPdfTheme
import com.localpdf.png2pdf.updater.UpdateStatus
import java.io.File

class MainActivity : ComponentActivity() {

    private val viewModel: ConverterViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsState()
            val selectedTab by viewModel.selectedTab.collectAsState()
            val pages by viewModel.pages.collectAsState()
            val outputFileName by viewModel.outputFileName.collectAsState()
            val isImporting by viewModel.isImporting.collectAsState()
            val progress by viewModel.conversionProgress.collectAsState()
            val resultSummary by viewModel.conversionResult.collectAsState()
            val lastError by viewModel.lastError.collectAsState()
            val libraryItems by viewModel.libraryItems.collectAsState()
            val librarySearchQuery by viewModel.librarySearchQuery.collectAsState()
            val librarySortOrder by viewModel.librarySortOrder.collectAsState()
            val libraryViewMode by viewModel.libraryViewMode.collectAsState()
            val isRefreshingLibrary by viewModel.isRefreshingLibrary.collectAsState()
            val thumbnails by viewModel.thumbnails.collectAsState()
            val previewingPdf by viewModel.previewingPdf.collectAsState()
            val showLogsScreen by viewModel.showLogsScreen.collectAsState()
            val logEntries by viewModel.logEntries.collectAsState()
            val updateStatus by viewModel.updateStatus.collectAsState()
            val removedBackup by viewModel.removedBackup.collectAsState()

            var showSettingsSheet by remember { mutableStateOf(false) }
            var pendingInstallApk by remember { mutableStateOf<File?>(null) }
            var lastAutoLaunchedApkPath by remember { mutableStateOf<String?>(null) }
            val snackbarHostState = remember { SnackbarHostState() }

            val unknownSourcesLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult(),
            ) {
                val apk = pendingInstallApk
                if (apk != null && packageManager.canRequestPackageInstalls()) {
                    pendingInstallApk = null
                    runCatching {
                        startActivity(viewModel.updateManager.createInstallApkIntent(apk))
                    }.onFailure {
                        AppLogger.error(LogTag.UPDATER, "Failed to launch APK installer", it)
                    }
                }
            }

            val triggerApkInstall: (File) -> Unit = { apkFile ->
                if (!packageManager.canRequestPackageInstalls()) {
                    pendingInstallApk = apkFile
                    Toast.makeText(
                        this@MainActivity,
                        getString(R.string.allow_install_prompt),
                        Toast.LENGTH_LONG,
                    ).show()
                    val permIntent = Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:$packageName"),
                    )
                    unknownSourcesLauncher.launch(permIntent)
                } else {
                    runCatching {
                        startActivity(viewModel.updateManager.createInstallApkIntent(apkFile))
                    }.onFailure {
                        AppLogger.error(LogTag.UPDATER, "Failed to launch APK installer", it)
                        Toast.makeText(this@MainActivity, "Installer error: ${it.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }

            LaunchedEffect(updateStatus) {
                when (val st = updateStatus) {
                    is UpdateStatus.ReadyToInstall -> {
                        val path = st.apkFile.absolutePath
                        if (lastAutoLaunchedApkPath != path) {
                            lastAutoLaunchedApkPath = path
                            triggerApkInstall(st.apkFile)
                        }
                    }

                    is UpdateStatus.UpToDate -> {
                        if (!showLogsScreen) {
                            Toast.makeText(
                                this@MainActivity,
                                getString(R.string.up_to_date, st.currentVersion),
                                Toast.LENGTH_SHORT,
                            ).show()
                            viewModel.dismissUpdateState()
                        }
                    }

                    else -> Unit
                }
            }

            val photoPickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.PickMultipleVisualMedia(),
            ) { uris ->
                viewModel.importImages(uris)
            }

            val filePickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenMultipleDocuments(),
            ) { uris ->
                viewModel.importImages(uris)
            }

            val importPdfLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenMultipleDocuments(),
            ) { uris ->
                uris.forEach { uri ->
                    runCatching {
                        contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION,
                        )
                    }
                }
                viewModel.importExternalPdfs(uris)
            }

            val createPdfLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/pdf"),
            ) { uri ->
                if (uri != null) {
                    val label = DocumentFile.fromSingleUri(this, uri)?.name ?: outputFileName
                    viewModel.startConversion(SaveTarget.SingleDocumentUri(uri, label))
                }
            }

            val openTreeLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocumentTree(),
            ) { treeUri ->
                if (treeUri != null) {
                    val label = DocumentFile.fromTreeUri(this, treeUri)?.name ?: "Custom Folder"
                    viewModel.startConversion(SaveTarget.DirectoryTreeUri(treeUri, label))
                }
            }

            var pendingDefaultConversion by remember { mutableStateOf(false) }
            val legacyStoragePermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission(),
            ) { granted ->
                if (granted && pendingDefaultConversion) {
                    pendingDefaultConversion = false
                    viewModel.startConversion(SaveTarget.DefaultDownloads)
                } else if (!granted) {
                    pendingDefaultConversion = false
                    Toast.makeText(
                        this,
                        "Storage permission is required on Android 8–9, or pick a folder manually.",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }

            val launchDefaultSave = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    viewModel.startConversion(SaveTarget.DefaultDownloads)
                } else {
                    val perm = Manifest.permission.WRITE_EXTERNAL_STORAGE
                    if (ContextCompat.checkSelfPermission(this, perm) == PackageManager.PERMISSION_GRANTED) {
                        viewModel.startConversion(SaveTarget.DefaultDownloads)
                    } else {
                        pendingDefaultConversion = true
                        legacyStoragePermissionLauncher.launch(perm)
                    }
                }
            }

            val removedMessage = removedBackup?.let {
                stringResource(R.string.page_removed, it.item.displayName)
            }
            val undoLabel = stringResource(R.string.undo)

            LaunchedEffect(removedBackup?.item?.id) {
                if (removedBackup != null && removedMessage != null) {
                    val res = snackbarHostState.showSnackbar(
                        message = removedMessage,
                        actionLabel = undoLabel,
                        duration = SnackbarDuration.Short,
                    )
                    if (res == SnackbarResult.ActionPerformed) {
                        viewModel.undoLastRemove()
                    } else {
                        viewModel.dismissUndoBackup()
                    }
                }
            }

            PngToPdfTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.dynamicColor,
            ) {
                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        NavigationBar {
                            NavigationBarItem(
                                selected = selectedTab == MainTab.CONVERTER,
                                onClick = { viewModel.selectTab(MainTab.CONVERTER) },
                                icon = { Icon(Icons.Rounded.SwapHoriz, contentDescription = null) },
                                label = { Text(stringResource(R.string.tab_converter)) },
                            )
                            NavigationBarItem(
                                selected = selectedTab == MainTab.LIBRARY,
                                onClick = { viewModel.selectTab(MainTab.LIBRARY) },
                                icon = { Icon(Icons.AutoMirrored.Rounded.LibraryBooks, contentDescription = null) },
                                label = { Text(stringResource(R.string.tab_library)) },
                            )
                        }
                    },
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    ) {
                        when (selectedTab) {
                            MainTab.CONVERTER -> ConverterScreen(
                                pages = pages,
                                settings = settings,
                                outputFileName = outputFileName,
                                isImporting = isImporting,
                                updateStatus = updateStatus,
                                onModeChange = viewModel::setConversionMode,
                                onOutputFileNameChange = viewModel::updateOutputFileName,
                                onPickGallery = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onPickFiles = {
                                    filePickerLauncher.launch(arrayOf("image/png", "image/jpeg", "image/webp", "image/*"))
                                },
                                onMovePage = viewModel::movePage,
                                onRotatePage = viewModel::rotatePage,
                                onRemovePage = viewModel::removePage,
                                onSortAsc = { viewModel.sortByName(ascending = true) },
                                onSortDesc = { viewModel.sortByName(ascending = false) },
                                onReverse = viewModel::reverseOrder,
                                onClearAll = viewModel::clearAllPages,
                                onOpenSettings = { showSettingsSheet = true },
                                onCreatePdfDefault = launchDefaultSave,
                                onCreatePdfCustomLocation = {
                                    if (settings.conversionMode == ConversionMode.MERGE_SINGLE) {
                                        val suggested = NaturalNameComparator.ensurePdfExtension(outputFileName)
                                        createPdfLauncher.launch(suggested)
                                    } else {
                                        openTreeLauncher.launch(null)
                                    }
                                },
                                onDownloadUpdate = viewModel::downloadUpdate,
                                onInstallUpdate = triggerApkInstall,
                                onRetryUpdate = viewModel::retryUpdateAction,
                                onDismissUpdate = viewModel::dismissUpdateState,
                                onCheckUpdates = { viewModel.checkForUpdates(silent = false) },
                                onOpenLogs = viewModel::openLogs,
                            )

                            MainTab.LIBRARY -> PdfLibraryScreen(
                                items = libraryItems,
                                searchQuery = librarySearchQuery,
                                sortOrder = librarySortOrder,
                                viewMode = libraryViewMode,
                                isRefreshing = isRefreshingLibrary,
                                thumbnails = thumbnails,
                                updateStatus = updateStatus,
                                isItemAvailable = { item -> viewModel.storageManager.isUriReadable(item.uriString) },
                                onEnsureThumbnail = viewModel::ensureThumbnail,
                                onSearchChange = viewModel::setLibrarySearch,
                                onSortChange = viewModel::setLibrarySort,
                                onToggleViewMode = viewModel::toggleLibraryViewMode,
                                onRefresh = viewModel::refreshLibrary,
                                onImportPdfs = {
                                    importPdfLauncher.launch(arrayOf("application/pdf"))
                                },
                                onPreviewItem = viewModel::openInAppPreview,
                                onOpenExternal = { item ->
                                    runCatching {
                                        startActivity(viewModel.storageManager.createOpenPdfIntent(item.uriString))
                                    }.onFailure {
                                        AppLogger.error(LogTag.UI, "No PDF viewer available", it)
                                        Toast.makeText(this@MainActivity, "No PDF viewer found", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onShareItem = { item ->
                                    runCatching {
                                        startActivity(viewModel.storageManager.createSharePdfIntent(item.uriString, item.fileName))
                                    }.onFailure {
                                        AppLogger.error(LogTag.UI, "Failed to share PDF", it)
                                    }
                                },
                                onRenameItem = viewModel::renameLibraryItem,
                                onDeleteItem = viewModel::deleteLibraryItem,
                                onDownloadUpdate = viewModel::downloadUpdate,
                                onInstallUpdate = triggerApkInstall,
                                onRetryUpdate = viewModel::retryUpdateAction,
                                onDismissUpdate = viewModel::dismissUpdateState,
                                onCheckUpdates = { viewModel.checkForUpdates(silent = false) },
                                onOpenLogs = viewModel::openLogs,
                            )
                        }
                    }
                }

                if (showLogsScreen) {
                    Dialog(
                        onDismissRequest = viewModel::closeLogs,
                        properties = DialogProperties(usePlatformDefaultWidth = false),
                    ) {
                        LogsScreen(
                            entries = logEntries,
                            diagnosticsHeader = viewModel.buildDiagnosticsHeader(),
                            updateStatus = updateStatus,
                            onCheckUpdates = { viewModel.checkForUpdates(silent = false) },
                            onCopyAll = {
                                copyToClipboard("PNG2PDF Logs", viewModel.buildFullLogText())
                                Toast.makeText(this@MainActivity, getString(R.string.logs_copied), Toast.LENGTH_SHORT).show()
                            },
                            onCopySingle = { entry ->
                                copyToClipboard("PNG2PDF Log", entry.formatLine())
                                Toast.makeText(this@MainActivity, getString(R.string.logs_copied), Toast.LENGTH_SHORT).show()
                            },
                            onShareLogsFile = {
                                runCatching {
                                    val file = viewModel.exportLogFile()
                                    val uri = FileProvider.getUriForFile(
                                        this@MainActivity,
                                        "${packageName}.fileprovider",
                                        file,
                                    )
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    startActivity(Intent.createChooser(share, getString(R.string.share_logs)))
                                }.onFailure {
                                    AppLogger.error(LogTag.UI, "Failed to export logs", it)
                                }
                            },
                            onOpenGitHubIssue = {
                                val repo = BuildConfig.GITHUB_REPO
                                if (repo.isBlank() || repo.startsWith("local-user/")) {
                                    Toast.makeText(this@MainActivity, "GitHub repo not configured yet", Toast.LENGTH_SHORT).show()
                                } else {
                                    copyToClipboard("PNG2PDF Logs", viewModel.buildFullLogText())
                                    val url = "https://github.com/$repo/issues/new"
                                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                }
                            },
                            onClearLogs = viewModel::clearLogs,
                            onBack = viewModel::closeLogs,
                        )
                    }
                }

                if (showSettingsSheet) {
                    SettingsBottomSheet(
                        settings = settings,
                        onPageSizeChange = viewModel::setPageSize,
                        onOrientationChange = viewModel::setOrientation,
                        onMarginChange = viewModel::setMargin,
                        onQualityChange = viewModel::setQuality,
                        onThemeModeChange = viewModel::setThemeMode,
                        onDynamicColorChange = viewModel::setDynamicColor,
                        onAutoUpdateChange = viewModel::setAutoCheckUpdates,
                        onDismiss = { showSettingsSheet = false },
                    )
                }

                progress?.let { currentProgress ->
                    ConversionProgressDialog(
                        progress = currentProgress,
                        onCancel = viewModel::cancelConversion,
                    )
                }

                resultSummary?.let { summary ->
                    ConversionResultSheet(
                        summary = summary,
                        onOpenPdf = { item ->
                            runCatching {
                                startActivity(viewModel.storageManager.createOpenPdfIntent(item.uriString))
                            }.onFailure {
                                Toast.makeText(this@MainActivity, "No PDF viewer found", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onSharePdf = { item ->
                            runCatching {
                                startActivity(viewModel.storageManager.createSharePdfIntent(item.uriString, item.fileName))
                            }
                        },
                        onDone = { clearList ->
                            viewModel.dismissConversionResult(clearPagesAfter = clearList)
                        },
                    )
                }

                previewingPdf?.let { item ->
                    PdfPreviewDialog(
                        item = item,
                        onShare = {
                            runCatching {
                                startActivity(viewModel.storageManager.createSharePdfIntent(item.uriString, item.fileName))
                            }
                        },
                        onOpenExternal = {
                            runCatching {
                                startActivity(viewModel.storageManager.createOpenPdfIntent(item.uriString))
                            }.onFailure {
                                Toast.makeText(this@MainActivity, "No PDF viewer found", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onDismiss = viewModel::closeInAppPreview,
                    )
                }

                lastError?.let { errorMsg ->
                    AlertDialog(
                        onDismissRequest = viewModel::dismissError,
                        title = { Text("Error") },
                        text = { Text(errorMsg) },
                        confirmButton = {
                            TextButton(onClick = viewModel::dismissError) {
                                Text("OK")
                            }
                        },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val uris = mutableListOf<Uri>()
        when (intent.action) {
            Intent.ACTION_SEND -> {
                @Suppress("DEPRECATION")
                val single: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (single != null) uris.add(single)
            }

            Intent.ACTION_SEND_MULTIPLE -> {
                @Suppress("DEPRECATION")
                val list: ArrayList<Uri>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
                if (!list.isNullOrEmpty()) uris.addAll(list)
            }
        }
        if (uris.isNotEmpty()) {
            AppLogger.info(LogTag.IMPORT, "Received ${uris.size} image(s) via Share intent")
            viewModel.importImages(uris)
            viewModel.selectTab(MainTab.CONVERTER)
        }
    }

    private fun copyToClipboard(label: String, text: String) {
        val cb = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        cb.setPrimaryClip(ClipData.newPlainText(label, text))
    }
}
