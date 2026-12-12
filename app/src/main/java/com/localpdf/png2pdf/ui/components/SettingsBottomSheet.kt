package com.localpdf.png2pdf.ui.components

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.localpdf.png2pdf.R
import com.localpdf.png2pdf.data.AppSettings
import com.localpdf.png2pdf.data.PageMargin
import com.localpdf.png2pdf.data.PageOrientation
import com.localpdf.png2pdf.data.PageSizePreset
import com.localpdf.png2pdf.data.QualityPreset
import com.localpdf.png2pdf.data.ThemeMode

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsBottomSheet(
    settings: AppSettings,
    onPageSizeChange: (PageSizePreset) -> Unit,
    onOrientationChange: (PageOrientation) -> Unit,
    onMarginChange: (PageMargin) -> Unit,
    onQualityChange: (QualityPreset) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onAutoUpdateChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.titleLarge,
            )

            SettingSection(title = stringResource(R.string.page_size_label)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChipOption(
                        label = stringResource(R.string.size_fit),
                        selected = settings.pageSize == PageSizePreset.FIT_IMAGE,
                        onClick = { onPageSizeChange(PageSizePreset.FIT_IMAGE) },
                    )
                    ChipOption(
                        label = stringResource(R.string.size_a4),
                        selected = settings.pageSize == PageSizePreset.A4,
                        onClick = { onPageSizeChange(PageSizePreset.A4) },
                    )
                    ChipOption(
                        label = stringResource(R.string.size_letter),
                        selected = settings.pageSize == PageSizePreset.LETTER,
                        onClick = { onPageSizeChange(PageSizePreset.LETTER) },
                    )
                }
            }

            if (settings.pageSize != PageSizePreset.FIT_IMAGE) {
                SettingSection(title = stringResource(R.string.orientation_label)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChipOption(
                            label = stringResource(R.string.orient_auto),
                            selected = settings.orientation == PageOrientation.AUTO,
                            onClick = { onOrientationChange(PageOrientation.AUTO) },
                        )
                        ChipOption(
                            label = stringResource(R.string.orient_portrait),
                            selected = settings.orientation == PageOrientation.PORTRAIT,
                            onClick = { onOrientationChange(PageOrientation.PORTRAIT) },
                        )
                        ChipOption(
                            label = stringResource(R.string.orient_landscape),
                            selected = settings.orientation == PageOrientation.LANDSCAPE,
                            onClick = { onOrientationChange(PageOrientation.LANDSCAPE) },
                        )
                    }
                }

                SettingSection(title = stringResource(R.string.margins_label)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChipOption(
                            label = stringResource(R.string.margin_none),
                            selected = settings.margin == PageMargin.NONE,
                            onClick = { onMarginChange(PageMargin.NONE) },
                        )
                        ChipOption(
                            label = stringResource(R.string.margin_small),
                            selected = settings.margin == PageMargin.SMALL,
                            onClick = { onMarginChange(PageMargin.SMALL) },
                        )
                        ChipOption(
                            label = stringResource(R.string.margin_normal),
                            selected = settings.margin == PageMargin.NORMAL,
                            onClick = { onMarginChange(PageMargin.NORMAL) },
                        )
                    }
                }
            }

            SettingSection(title = stringResource(R.string.quality_label)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChipOption(
                        label = stringResource(R.string.quality_original),
                        selected = settings.quality == QualityPreset.ORIGINAL,
                        onClick = { onQualityChange(QualityPreset.ORIGINAL) },
                    )
                    ChipOption(
                        label = stringResource(R.string.quality_balanced),
                        selected = settings.quality == QualityPreset.BALANCED,
                        onClick = { onQualityChange(QualityPreset.BALANCED) },
                    )
                    ChipOption(
                        label = stringResource(R.string.quality_compact),
                        selected = settings.quality == QualityPreset.COMPACT,
                        onClick = { onQualityChange(QualityPreset.COMPACT) },
                    )
                }
            }

            SettingSection(title = stringResource(R.string.theme_label)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChipOption(
                        label = stringResource(R.string.theme_auto),
                        selected = settings.themeMode == ThemeMode.AUTO,
                        onClick = { onThemeModeChange(ThemeMode.AUTO) },
                    )
                    ChipOption(
                        label = stringResource(R.string.theme_light),
                        selected = settings.themeMode == ThemeMode.LIGHT,
                        onClick = { onThemeModeChange(ThemeMode.LIGHT) },
                    )
                    ChipOption(
                        label = stringResource(R.string.theme_dark),
                        selected = settings.themeMode == ThemeMode.DARK,
                        onClick = { onThemeModeChange(ThemeMode.DARK) },
                    )
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.dynamic_color_label),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = settings.dynamicColor,
                        onCheckedChange = onDynamicColorChange,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.auto_update_label),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = settings.autoCheckUpdates,
                    onCheckedChange = onAutoUpdateChange,
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = stringResource(R.string.local_badge),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        content()
    }
}

@Composable
private fun ChipOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = if (selected) {
            {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            }
        } else {
            null
        },
    )
}
