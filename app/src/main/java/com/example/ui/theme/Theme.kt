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
    val ambientGlowBottom: Color,
    val groupedInsetSurface: Color = elevatedCardSurface,
    val hairlineDivider: Color = subtleCardBorder,
    val softFill: Color = subtleCardBorder,
    val segmentThumb: Color = elevatedCardSurface,
    val switchTrackOff: Color = subtleCardBorder,
    val dialTrack: Color = subtleCardBorder,
    val dialTick: Color = subtleCardBorder,
    val chartIndigo: Color = Color(0xFF5856D6),
    val chartNeutral: Color = Color(0xFFAEAEB2),
    val liveBannerSurface: Color = Color(0xFF1C1C1E),
    val liveBannerAccent: Color = Color(0xFF64B5F6),
    // Clean minimal surface & scrim tokens (kept backward-compatible in name)
    val ambientCanvasBase: Color = ambientGlowTop,
    val ambientGlowMid: Color = ambientGlowBottom,
    val glassSurfaceTop: Color = glassFrostSurface,
    val glassSurfaceBottom: Color = glassFallbackSurface,
    val glassElevatedTop: Color = glassFallbackSurface,
    val glassElevatedBottom: Color = glassFrostSurface,
    val glassSpecularStart: Color = glassHighlight,
    val glassSpecularMid: Color = glassBorder,
    val glassSpecularEnd: Color = glassBorder,
    val glassInnerSheen: Color = glassHighlight,
    val glassShadow: Color = Color.Black.copy(alpha = 0.06f),
    val sheetScrim: Color = Color.Black.copy(alpha = 0.30f)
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
    subtleCardBorder = Color(0xFFEAEAEF),
    glassFrostSurface = Color(0xFFFAFAFB),
    glassFallbackSurface = Color(0xFFFFFFFF),
    glassBorder = Color(0xFFE5E5EA),
    glassHighlight = Color(0xFFFFFFFF),
    ambientCanvasBase = Color(0xFFFAFAFB),
    ambientGlowTop = Color(0xFFFAFAFB),
    ambientGlowMid = Color(0xFFFAFAFB),
    ambientGlowBottom = Color(0xFFFAFAFB),
    groupedInsetSurface = Color(0xFFF2F2F7),
    hairlineDivider = Color(0xFFE6E6EB),
    softFill = Color(0xFFEEEEF3),
    segmentThumb = Color(0xFFFFFFFF),
    switchTrackOff = Color(0xFFD1D1D6),
    dialTrack = Color(0xFFEBEBF0),
    dialTick = Color(0xFFC7C7CC),
    chartIndigo = Color(0xFF5856D6),
    chartNeutral = Color(0xFFC7C7CC),
    liveBannerSurface = Color(0xFF1C1C1E),
    liveBannerAccent = Color(0xFF64B5F6),
    glassSurfaceTop = Color(0xFFFFFFFF),
    glassSurfaceBottom = Color(0xFFFFFFFF),
    glassElevatedTop = Color(0xFFFFFFFF),
    glassElevatedBottom = Color(0xFFFFFFFF),
    glassSpecularStart = Color(0xFFEAEAEF),
    glassSpecularMid = Color(0xFFEAEAEF),
    glassSpecularEnd = Color(0xFFEAEAEF),
    glassInnerSheen = Color.Transparent,
    glassShadow = Color(0xFF000000).copy(alpha = 0.05f),
    sheetScrim = Color(0xFF000000).copy(alpha = 0.28f)
)

private val DarkExtendedColors = ZuneshaExtendedColors(
    isDark = true,
    successContainer = ZuneshaSuccessContainerDark,
    onSuccessContainer = ZuneshaOnSuccessContainerDark,
    successAccent = ZuneshaSuccessAccentDark,
    warningContainer = ZuneshaWarningContainerDark,
    onWarningContainer = ZuneshaOnWarningContainerDark,
    warningAccent = ZuneshaWarningAccentDark,
    elevatedCardSurface = Color(0xFF141416),
    subtleCardBorder = Color(0xFF262629),
    glassFrostSurface = Color(0xFF0B0B0D),
    glassFallbackSurface = Color(0xFF141416),
    glassBorder = Color(0xFF262629),
    glassHighlight = Color(0xFF2C2C2E),
    ambientCanvasBase = Color(0xFF000000),
    ambientGlowTop = Color(0xFF000000),
    ambientGlowMid = Color(0xFF000000),
    ambientGlowBottom = Color(0xFF000000),
    groupedInsetSurface = Color(0xFF1C1C1E),
    hairlineDivider = Color(0xFF242427),
    softFill = Color(0xFF1F1F23),
    segmentThumb = Color(0xFF2C2C30),
    switchTrackOff = Color(0xFF3A3A3C),
    dialTrack = Color(0xFF1E1E22),
    dialTick = Color(0xFF48484A),
    chartIndigo = Color(0xFF7D7AFF),
    chartNeutral = Color(0xFF565B69),
    liveBannerSurface = Color(0xFF1C1C1E),
    liveBannerAccent = Color(0xFF64B5F6),
    glassSurfaceTop = Color(0xFF141416),
    glassSurfaceBottom = Color(0xFF141416),
    glassElevatedTop = Color(0xFF18181B),
    glassElevatedBottom = Color(0xFF18181B),
    glassSpecularStart = Color(0xFF262629),
    glassSpecularMid = Color(0xFF262629),
    glassSpecularEnd = Color(0xFF262629),
    glassInnerSheen = Color.Transparent,
    glassShadow = Color(0xFF000000).copy(alpha = 0.30f),
    sheetScrim = Color(0xFF000000).copy(alpha = 0.56f)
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
    outlineVariant = ZuneshaOutlineVariantDark,
    error = ZuneshaErrorDark,
    onError = ZuneshaOnErrorDark,
    errorContainer = ZuneshaErrorContainerDark,
    onErrorContainer = ZuneshaOnErrorContainerDark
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
    outlineVariant = ZuneshaOutlineVariantLight,
    error = ZuneshaErrorLight,
    onError = ZuneshaOnErrorLight,
    errorContainer = ZuneshaErrorContainerLight,
    onErrorContainer = ZuneshaOnErrorContainerLight
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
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
