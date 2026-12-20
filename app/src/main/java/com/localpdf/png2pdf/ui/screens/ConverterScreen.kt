package com.localpdf.png2pdf.ui.screens

import android.text.format.Formatter
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.localpdf.png2pdf.R
import com.localpdf.png2pdf.data.AppSettings
import com.localpdf.png2pdf.data.ConversionMode
import com.localpdf.png2pdf.data.PageItem
import com.localpdf.png2pdf.data.PageOrientation
import com.localpdf.png2pdf.data.PageSizePreset
import com.localpdf.png2pdf.data.QualityPreset
import com.localpdf.png2pdf.ui.components.UpdateBanner
import com.localpdf.png2pdf.updater.UpdateInfo
import com.localpdf.png2pdf.updater.UpdateStatus
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConverterScreen(
    pages: List<PageItem>,
    settings: AppSettings,
    outputFileName: String,
    isImporting: Boolean,
    updateStatus: UpdateStatus,
    onModeChange: (ConversionMode) -> Unit,
    onOutputFileNameChange: (String) -> Unit,
    onPickGallery: () -> Unit,
    onPickFiles: () -> Unit,
    onMovePage: (Int, Int) -> Unit,
    onRotatePage: (String) -> Unit,
    onRemovePage: (String) -> Unit,
    onSortAsc: () -> Unit,
    onSortDesc: () -> Unit,
    onReverse: () -> Unit,
    onClearAll: () -> Unit,
    onOpenSettings: () -> Unit,
    onCreatePdfDefault: () -> Unit,
    onCreatePdfCustomLocation: () -> Unit,
    onDownloadUpdate: (UpdateInfo) -> Unit,
    onInstallUpdate: (File) -> Unit,
    onRetryUpdate: () -> Unit,
    onDismissUpdate: () -> Unit,
    onCheckUpdates: () -> Unit,
    onOpenLogs: () -> Unit,
) {
    var showSortMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        TopAppBar(
            title = {
                Text(
                    text = stringResource(R.string.app_name),
                    fontWeight = FontWeight.SemiBold,
                )
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
            ),
            actions = {
                if (pages.isNotEmpty()) {
                    Box {
                        IconButton(onClick = { showSortMenu = true }) {
                            Icon(
                                imageVector = Icons.Rounded.SortByAlpha,
                                contentDescription = stringResource(R.string.sort_menu_desc),
                            )
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.sort_name_asc)) },
                                onClick = {
                                    showSortMenu = false
                                    onSortAsc()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.sort_name_desc)) },
                                onClick = {
                                    showSortMenu = false
                                    onSortDesc()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.sort_reverse)) },
                                onClick = {
                                    showSortMenu = false
                                    onReverse()
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.clear_all),
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                },
                                onClick = {
                                    showSortMenu = false
                                    onClearAll()
                                },
                            )
                        }
                    }
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = stringResource(R.string.settings_desc),
                    )
                }
                Box {
                    IconButton(onClick = { showMoreMenu = true }) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = null,
                        )
                    }
                    DropdownMenu(
                        expanded = showMoreMenu,
                        onDismissRequest = { showMoreMenu = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.menu_check_updates)) },
                            leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                            onClick = {
                                showMoreMenu = false
                                onCheckUpdates()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.menu_logs)) },
                            leadingIcon = { Icon(Icons.Rounded.BugReport, contentDescription = null) },
                            onClick = {
                                showMoreMenu = false
                                onOpenLogs()
                            },
                        )
                    }
                }
            },
        )

        UpdateBanner(
            status = updateStatus,
            onDownload = onDownloadUpdate,
            onInstall = onInstallUpdate,
            onRetry = onRetryUpdate,
            onDismiss = onDismissUpdate,
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = settings.conversionMode == ConversionMode.MERGE_SINGLE,
                    onClick = { onModeChange(ConversionMode.MERGE_SINGLE) },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                ) {
                    Text(stringResource(R.string.mode_merge_single))
                }
                SegmentedButton(
                    selected = settings.conversionMode == ConversionMode.SEPARATE_FILES,
                    onClick = { onModeChange(ConversionMode.SEPARATE_FILES) },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                ) {
                    Text(stringResource(R.string.mode_separate))
                }
            }

            AssistChip(
                onClick = onOpenSettings,
                label = {
                    val sizeText = when (settings.pageSize) {
                        PageSizePreset.FIT_IMAGE -> stringResource(R.string.size_fit)
                        PageSizePreset.A4 -> stringResource(R.string.size_a4)
                        PageSizePreset.LETTER -> stringResource(R.string.size_letter)
                    }
                    val orientText = when (settings.orientation) {
                        PageOrientation.AUTO -> stringResource(R.string.orient_auto)
                        PageOrientation.PORTRAIT -> stringResource(R.string.orient_portrait)
                        PageOrientation.LANDSCAPE -> stringResource(R.string.orient_landscape)
                    }
                    val qualityText = when (settings.quality) {
                        QualityPreset.ORIGINAL -> stringResource(R.string.quality_original)
                        QualityPreset.BALANCED -> stringResource(R.string.quality_balanced)
                        QualityPreset.COMPACT -> stringResource(R.string.quality_compact)
                    }
                    val summary = if (settings.pageSize == PageSizePreset.FIT_IMAGE) {
                        "$sizeText · $qualityText"
                    } else {
                        "$sizeText · $orientText · $qualityText"
                    }
                    Text(summary)
                },
            )
        }

        if (pages.isEmpty()) {
            EmptyConverterState(
                isImporting = isImporting,
                onPickGallery = onPickGallery,
                onPickFiles = onPickFiles,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )
        } else {
            val lazyGridState = rememberLazyGridState()
            val reorderableState = rememberReorderableLazyGridState(lazyGridState) { from, to ->
                onMovePage(from.index, to.index)
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                state = lazyGridState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(pages, key = { _, item -> item.id }) { index, item ->
                    ReorderableItem(reorderableState, key = item.id) { isDragging ->
                        val elevation by animateDpAsState(
                            targetValue = if (isDragging) 8.dp else 0.dp,
                            label = "dragElevation",
                        )
                        PageThumbnailCard(
                            pageNumber = index + 1,
                            item = item,
                            elevation = elevation,
                            modifier = Modifier.longPressDraggableHandle(),
                            onRotate = { onRotatePage(item.id) },
                            onRemove = { onRemovePage(item.id) },
                        )
                    }
                }
            }

            ConverterBottomBar(
                pageCount = pages.size,
                mode = settings.conversionMode,
                outputFileName = outputFileName,
                onOutputFileNameChange = onOutputFileNameChange,
                onAddGallery = onPickGallery,
                onAddFiles = onPickFiles,
                onCreateDefault = onCreatePdfDefault,
                onCreateCustom = onCreatePdfCustomLocation,
            )
        }
    }
}

@Composable
private fun EmptyConverterState(
    isImporting: Boolean,
    onPickGallery: () -> Unit,
    onPickFiles: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(72.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.PictureAsPdf,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(36.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = stringResource(R.string.empty_title),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(24.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Button(
                onClick = onPickGallery,
                enabled = !isImporting,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(24.dp),
            ) {
                Icon(Icons.Rounded.Collections, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.btn_from_gallery), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            OutlinedButton(
                onClick = onPickFiles,
                enabled = !isImporting,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(24.dp),
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.btn_from_files), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun PageThumbnailCard(
    pageNumber: Int,
    item: PageItem,
    elevation: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    onRotate: () -> Unit,
    onRemove: () -> Unit,
) {
    val context = LocalContext.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = elevation,
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.9f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                AsyncImage(
                    model = File(item.localCachePath),
                    contentDescription = item.displayName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            rotationZ = item.rotationDegrees.toFloat()
                        },
                )

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(6.dp)
                        .size(24.dp)
                        .align(Alignment.TopStart),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = pageNumber.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = item.displayName,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${item.widthPx}×${item.heightPx} · ${Formatter.formatShortFileSize(context, item.sizeBytes)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                IconButton(onClick = onRotate, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.RotateRight,
                        contentDescription = stringResource(R.string.rotate_90),
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(onClick = onRemove, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.remove_page),
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun ConverterBottomBar(
    pageCount: Int,
    mode: ConversionMode,
    outputFileName: String,
    onOutputFileNameChange: (String) -> Unit,
    onAddGallery: () -> Unit,
    onAddFiles: () -> Unit,
    onCreateDefault: () -> Unit,
    onCreateCustom: () -> Unit,
) {
    var showAddMenu by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (mode == ConversionMode.MERGE_SINGLE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = outputFileName,
                        onValueChange = onOutputFileNameChange,
                        singleLine = true,
                        leadingIcon = {
                            Icon(Icons.Rounded.Description, contentDescription = null)
                        },
                        label = { Text(stringResource(R.string.output_name_label)) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    )
                    FilledTonalButton(
                        onClick = onCreateCustom,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.height(54.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = stringResource(R.string.choose_folder_desc),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box {
                    OutlinedButton(
                        onClick = { showAddMenu = true },
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.height(48.dp),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.btn_add_more))
                    }
                    DropdownMenu(
                        expanded = showAddMenu,
                        onDismissRequest = { showAddMenu = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.btn_from_gallery)) },
                            leadingIcon = { Icon(Icons.Rounded.Collections, contentDescription = null) },
                            onClick = {
                                showAddMenu = false
                                onAddGallery()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.btn_from_files)) },
                            leadingIcon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null) },
                            onClick = {
                                showAddMenu = false
                                onAddFiles()
                            },
                        )
                    }
                }

                if (mode == ConversionMode.SEPARATE_FILES) {
                    FilledTonalButton(
                        onClick = onCreateCustom,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.height(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = stringResource(R.string.choose_folder_desc),
                        )
                    }
                }

                Button(
                    onClick = onCreateDefault,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    Text(
                        text = if (mode == ConversionMode.MERGE_SINGLE) {
                            stringResource(R.string.btn_create_pdf)
                        } else {
                            stringResource(R.string.btn_create_pdfs, pageCount)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
