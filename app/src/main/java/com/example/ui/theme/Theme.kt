package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

@Immutable
data class ZuneshaExtendedColors(
    val isDark: Boolean,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val successAccent: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val warningAccent: Color,
    val elevatedCardSurface: Color,
    val subtleCardBorder: Color,
    val glassFrostSurface: Color,
    val glassFallbackSurface: Color,
    val glassBorder: Color,
    val glassHighlight: Color,
    val ambientGlowTop: Color,
    val ambientGlowBottom: Color
)

private val LightExtendedColors = ZuneshaExtendedColors(
    isDark = false,
    successContainer = ZuneshaSuccessContainerLight,
    onSuccessContainer = ZuneshaOnSuccessContainerLight,
    successAccent = ZuneshaSuccessAccentLight,
    warningContainer = ZuneshaWarningContainerLight,
    onWarningContainer = ZuneshaOnWarningContainerLight,
    warningAccent = ZuneshaWarningAccentLight,
    elevatedCardSurface = Color(0xFFFFFFFF),
    subtleCardBorder = Color(0xFFE2D4CF),
    glassFrostSurface = Color(0xFFFFFBF9).copy(alpha = 0.87f),
    glassFallbackSurface = Color(0xFFF9F4F1),
    glassBorder = Color(0xFFFFFFFF).copy(alpha = 0.86f),
    glassHighlight = Color(0xFFFFFFFF).copy(alpha = 0.60f),
    ambientGlowTop = Color(0xFFFFE4DC),
    ambientGlowBottom = Color(0xFFF5E9E4)
)

private val DarkExtendedColors = ZuneshaExtendedColors(
    isDark = true,
    successContainer = ZuneshaSuccessContainerDark,
    onSuccessContainer = ZuneshaOnSuccessContainerDark,
    successAccent = ZuneshaSuccessAccentDark,
    warningContainer = ZuneshaWarningContainerDark,
    onWarningContainer = ZuneshaOnWarningContainerDark,
    warningAccent = ZuneshaWarningAccentDark,
    elevatedCardSurface = Color(0xFF231F1E),
    subtleCardBorder = Color(0xFF4A3E3A),
    glassFrostSurface = Color(0xFF211C1A).copy(alpha = 0.88f),
    glassFallbackSurface = Color(0xFF24201E),
    glassBorder = Color(0xFFEAC1B4).copy(alpha = 0.25f),
    glassHighlight = Color(0xFFFFE7DF).copy(alpha = 0.24f),
    ambientGlowTop = Color(0xFF61291D),
    ambientGlowBottom = Color(0xFF261714)
)

val LocalZuneshaColors = staticCompositionLocalOf { LightExtendedColors }

private val DarkColorScheme = darkColorScheme(
    primary = ZuneshaPrimaryDark,
    onPrimary = ZuneshaOnPrimaryDark,
    primaryContainer = ZuneshaPrimaryContainerDark,
    onPrimaryContainer = ZuneshaOnPrimaryContainerDark,
    secondary = ZuneshaSecondaryDark,
    onSecondary = ZuneshaOnSecondaryDark,
    secondaryContainer = ZuneshaSecondaryContainerDark,
    onSecondaryContainer = ZuneshaOnSecondaryContainerDark,
    tertiary = ZuneshaTertiaryDark,
    onTertiary = ZuneshaOnTertiaryDark,
    tertiaryContainer = ZuneshaTertiaryContainerDark,
    onTertiaryContainer = ZuneshaOnTertiaryContainerDark,
    background = ZuneshaBackgroundDark,
    onBackground = ZuneshaOnBackgroundDark,
    surface = ZuneshaSurfaceDark,
    onSurface = ZuneshaOnSurfaceDark,
    surfaceVariant = ZuneshaSurfaceVariantDark,
    onSurfaceVariant = ZuneshaOnSurfaceVariantDark,
    outline = ZuneshaOutlineDark,
    outlineVariant = ZuneshaOutlineVariantDark
)

private val LightColorScheme = lightColorScheme(
    primary = ZuneshaPrimaryLight,
    onPrimary = ZuneshaOnPrimaryLight,
    primaryContainer = ZuneshaPrimaryContainerLight,
    onPrimaryContainer = ZuneshaOnPrimaryContainerLight,
    secondary = ZuneshaSecondaryLight,
    onSecondary = ZuneshaOnSecondaryLight,
    secondaryContainer = ZuneshaSecondaryContainerLight,
    onSecondaryContainer = ZuneshaOnSecondaryContainerLight,
    tertiary = ZuneshaTertiaryLight,
    onTertiary = ZuneshaOnTertiaryLight,
    tertiaryContainer = ZuneshaTertiaryContainerLight,
    onTertiaryContainer = ZuneshaOnTertiaryContainerLight,
    background = ZuneshaBackgroundLight,
    onBackground = ZuneshaOnBackgroundLight,
    surface = ZuneshaSurfaceLight,
    onSurface = ZuneshaOnSurfaceLight,
    surfaceVariant = ZuneshaSurfaceVariantLight,
    onSurfaceVariant = ZuneshaOnSurfaceVariantLight,
    outline = ZuneshaOutlineLight,
    outlineVariant = ZuneshaOutlineVariantLight
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Keep the reference-inspired palette by default; callers can still opt into Material You.
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme =
        when {
            dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                val context = LocalContext.current
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }

            darkTheme -> DarkColorScheme
            else -> LightColorScheme
        }

    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalZuneshaColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
