package com.localpdf.png2pdf.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "png2pdf_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val CONVERSION_MODE = stringPreferencesKey("conversion_mode")
        val PAGE_SIZE = stringPreferencesKey("page_size")
        val ORIENTATION = stringPreferencesKey("orientation")
        val MARGIN = stringPreferencesKey("margin")
        val QUALITY = stringPreferencesKey("quality")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            conversionMode = enumOrDefault(prefs[Keys.CONVERSION_MODE], ConversionMode.MERGE_SINGLE),
            pageSize = enumOrDefault(prefs[Keys.PAGE_SIZE], PageSizePreset.A4),
            orientation = enumOrDefault(prefs[Keys.ORIENTATION], PageOrientation.AUTO),
            margin = enumOrDefault(prefs[Keys.MARGIN], PageMargin.SMALL),
            quality = enumOrDefault(prefs[Keys.QUALITY], QualityPreset.BALANCED),
            themeMode = enumOrDefault(prefs[Keys.THEME_MODE], ThemeMode.AUTO),
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
            autoCheckUpdates = prefs[Keys.AUTO_CHECK_UPDATES] ?: true,
        )
    }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.settingsDataStore.edit { prefs ->
            val current = AppSettings(
                conversionMode = enumOrDefault(prefs[Keys.CONVERSION_MODE], ConversionMode.MERGE_SINGLE),
                pageSize = enumOrDefault(prefs[Keys.PAGE_SIZE], PageSizePreset.A4),
                orientation = enumOrDefault(prefs[Keys.ORIENTATION], PageOrientation.AUTO),
                margin = enumOrDefault(prefs[Keys.MARGIN], PageMargin.SMALL),
                quality = enumOrDefault(prefs[Keys.QUALITY], QualityPreset.BALANCED),
                themeMode = enumOrDefault(prefs[Keys.THEME_MODE], ThemeMode.AUTO),
                dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
                autoCheckUpdates = prefs[Keys.AUTO_CHECK_UPDATES] ?: true,
            )
            val next = transform(current)
            prefs[Keys.CONVERSION_MODE] = next.conversionMode.name
            prefs[Keys.PAGE_SIZE] = next.pageSize.name
            prefs[Keys.ORIENTATION] = next.orientation.name
            prefs[Keys.MARGIN] = next.margin.name
            prefs[Keys.QUALITY] = next.quality.name
            prefs[Keys.THEME_MODE] = next.themeMode.name
            prefs[Keys.DYNAMIC_COLOR] = next.dynamicColor
            prefs[Keys.AUTO_CHECK_UPDATES] = next.autoCheckUpdates
        }
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, defaultValue: T): T {
        if (raw.isNullOrBlank()) return defaultValue
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(defaultValue)
    }
}
