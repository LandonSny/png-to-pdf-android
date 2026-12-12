package com.localpdf.png2pdf.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.localpdf.png2pdf.data.ThemeMode

val TerracottaPrimary = Color(0xFFC63D2F)
val TerracottaContainerLight = Color(0xFFFCE8E6)
val SlateSecondary = Color(0xFF2F5D62)
val SlateContainerLight = Color(0xFFE3EFF0)

val WarmPaperBackground = Color(0xFFFAF9F6)
val PureCardSurface = Color(0xFFFFFFFF)
val WarmBorder = Color(0xFFE7E5E0)

val ObsidianBackground = Color(0xFF121214)
val ObsidianSurface = Color(0xFF1C1C20)
val ObsidianSurfaceHigh = Color(0xFF26262C)
val SoftCoralPrimary = Color(0xFFF28B82)
val SoftCoralContainer = Color(0xFF5C221C)
val SoftSlateSecondary = Color(0xFF81B2B8)

private val LightColors = lightColorScheme(
    primary = TerracottaPrimary,
    onPrimary = Color.White,
    primaryContainer = TerracottaContainerLight,
    onPrimaryContainer = Color(0xFF691810),
    secondary = SlateSecondary,
    onSecondary = Color.White,
    secondaryContainer = SlateContainerLight,
    onSecondaryContainer = Color(0xFF133336),
    background = WarmPaperBackground,
    onBackground = Color(0xFF1B1B1E),
    surface = WarmPaperBackground,
    onSurface = Color(0xFF1B1B1E),
    surfaceVariant = Color(0xFFF1EFEA),
    onSurfaceVariant = Color(0xFF5C5B57),
    surfaceContainerLowest = PureCardSurface,
    surfaceContainerLow = PureCardSurface,
    surfaceContainer = Color(0xFFF5F3EE),
    surfaceContainerHigh = Color(0xFFECE9E2),
    outline = Color(0xFFC8C4BC),
    outlineVariant = WarmBorder,
    error = Color(0xFFB3261E),
)

private val DarkColors = darkColorScheme(
    primary = SoftCoralPrimary,
    onPrimary = Color(0xFF3E0A06),
    primaryContainer = SoftCoralContainer,
    onPrimaryContainer = Color(0xFFFFDAD6),
    secondary = SoftSlateSecondary,
    onSecondary = Color(0xFF0A2B2F),
    secondaryContainer = Color(0xFF1F4247),
    onSecondaryContainer = Color(0xFFCDE9EC),
    background = ObsidianBackground,
    onBackground = Color(0xFFECECE9),
    surface = ObsidianBackground,
    onSurface = Color(0xFFECECE9),
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = Color(0xFFA6A5A0),
    surfaceContainerLowest = ObsidianSurface,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurface,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    outline = Color(0xFF47474E),
    outlineVariant = Color(0xFF2C2C33),
    error = Color(0xFFF2B8B5),
)

private val AppTypography = Typography(
    titleLarge = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
    ),
)

@Composable
fun PngToPdfTheme(
    themeMode: ThemeMode,
    dynamicColor: Boolean,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.AUTO -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val context = LocalContext.current
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        if (darkTheme) DarkColors else LightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        content = content,
    )
}
