package com.example.appblock.ui

import android.content.Context
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalZuneshaColors
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.shadow.Shadow

enum class LiquidGlassTier {
    FULL_LIQUID,
    FROSTED_BLUR,
    TONAL_FALLBACK
}

@Immutable
data class LiquidGlassCapabilities(
    val tier: LiquidGlassTier,
    val isReducedMotion: Boolean
) {
    val usesBackdropRenderer: Boolean
        get() = tier != LiquidGlassTier.TONAL_FALLBACK
}

/**
 * Optional composition override allowing automated tests or accessibility previews to force
 * either live glass rendering or the tonal fallback path regardless of host OS SDK.
 */
val LocalLiquidGlassOverride = staticCompositionLocalOf<LiquidGlassTier?> { null }

internal fun isSystemReducedMotion(context: Context): Boolean {
    return try {
        val scale = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
        scale <= 0f
    } catch (_: Exception) {
        false
    }
}

internal fun resolveLiquidGlassCapabilities(
    apiLevel: Int,
    isReducedMotion: Boolean,
    overrideTier: LiquidGlassTier? = null
): LiquidGlassCapabilities {
    if (overrideTier != null) {
        return LiquidGlassCapabilities(tier = overrideTier, isReducedMotion = isReducedMotion)
    }
    val tier = when {
        isReducedMotion -> LiquidGlassTier.TONAL_FALLBACK
        apiLevel >= Build.VERSION_CODES.TIRAMISU -> LiquidGlassTier.FULL_LIQUID
        apiLevel >= Build.VERSION_CODES.S -> LiquidGlassTier.FROSTED_BLUR
        else -> LiquidGlassTier.TONAL_FALLBACK
    }
    return LiquidGlassCapabilities(tier = tier, isReducedMotion = isReducedMotion)
}

@Composable
fun rememberLiquidGlassCapabilities(): LiquidGlassCapabilities {
    val context = LocalContext.current
    val overrideTier = LocalLiquidGlassOverride.current
    var reducedMotion by remember(context) {
        mutableStateOf(isSystemReducedMotion(context))
    }
    DisposableEffect(context) {
        val resolver = context.applicationContext.contentResolver
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reducedMotion = isSystemReducedMotion(context)
            }
        }
        try {
            resolver.registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
                false,
                observer
            )
        } catch (_: Exception) {
        }
        onDispose {
            try {
                resolver.unregisterContentObserver(observer)
            } catch (_: Exception) {
            }
        }
    }
    return remember(overrideTier, reducedMotion) {
        resolveLiquidGlassCapabilities(
            apiLevel = Build.VERSION.SDK_INT,
            isReducedMotion = reducedMotion,
            overrideTier = overrideTier
        )
    }
}

/**
 * Applies selective Android Liquid Glass on supported hardware (Android 12+ blur, Android 13+
 * lens refraction + vibrancy) and automatically drops back to a crisp high-contrast elevated tonal
 * container on Android 7-11 or when animations are disabled.
 */
@Composable
fun Modifier.selectiveLiquidGlass(
    backdrop: LayerBackdrop?,
    shape: Shape,
    capabilities: LiquidGlassCapabilities = rememberLiquidGlassCapabilities(),
    blurRadius: Dp = 18.dp,
    refractionHeight: Dp = 10.dp,
    refractionAmount: Dp = 18.dp,
    enableLens: Boolean = true,
    surfaceAlphaOverride: Float? = null
): Modifier {
    val ext = LocalZuneshaColors.current
    val glassSurface = if (surfaceAlphaOverride != null) {
        ext.glassFrostSurface.copy(alpha = surfaceAlphaOverride)
    } else {
        ext.glassFrostSurface
    }
    val fallbackSurface = ext.glassFallbackSurface

    return if (backdrop != null && capabilities.usesBackdropRenderer) {
        val tier = capabilities.tier
        this
            .drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    if (size.width > 2f && size.height > 2f) {
                        if (tier == LiquidGlassTier.FULL_LIQUID) {
                            vibrancy()
                        }
                        blur(blurRadius.toPx())
                        if (tier == LiquidGlassTier.FULL_LIQUID && enableLens) {
                            val clampedHeight = minOf(refractionHeight.toPx(), size.minDimension * 0.35f)
                            val clampedAmount = minOf(refractionAmount.toPx(), size.minDimension * 0.55f)
                            if (clampedHeight > 0.5f && clampedAmount > 0.5f) {
                                lens(
                                    refractionHeight = clampedHeight,
                                    refractionAmount = clampedAmount,
                                    depthEffect = true,
                                    chromaticAberration = false
                                )
                            }
                        }
                    }
                },
                highlight = {
                    Highlight(
                        width = 0.75.dp,
                        blurRadius = 0.5.dp,
                        alpha = if (tier == LiquidGlassTier.FULL_LIQUID) 0.55f else 0.35f,
                        style = if (tier == LiquidGlassTier.FULL_LIQUID) {
                            HighlightStyle.Ambient
                        } else {
                            HighlightStyle.Plain
                        }
                    )
                },
                shadow = {
                    Shadow(
                        radius = 16.dp,
                        color = Color.Black.copy(alpha = if (ext.isDark) 0.32f else 0.10f)
                    )
                },
                onDrawSurface = {
                    drawRect(glassSurface)
                }
            )
            .border(width = 0.8.dp, color = ext.glassBorder, shape = shape)
    } else {
        this
            .shadow(
                elevation = 6.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.12f),
                spotColor = Color.Black.copy(alpha = 0.12f),
                clip = false
            )
            .clip(shape)
            .background(fallbackSurface)
            .border(width = 1.dp, color = ext.subtleCardBorder, shape = shape)
    }
}

@Composable
fun FocusAmbientBackdropLayer(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val ext = LocalZuneshaColors.current
    val baseSurface = MaterialTheme.colorScheme.background
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        ext.ambientGlowTop.copy(alpha = if (ext.isDark) 0.42f else 0.48f),
                        baseSurface,
                        ext.ambientGlowBottom.copy(alpha = if (ext.isDark) 0.38f else 0.42f)
                    )
                )
            )
    ) {
        content()
    }
}

data class ZuneshaNavTab(
    val label: String,
    val icon: ImageVector,
    val screen: AppScreen,
    val isSelected: (AppScreen) -> Boolean
)

@Composable
fun ZuneshaGlassBottomBar(
    currentScreen: AppScreen,
    onNavigate: (AppScreen) -> Unit,
    backdrop: LayerBackdrop?,
    modifier: Modifier = Modifier
) {
    val capabilities = rememberLiquidGlassCapabilities()
    val extendedColors = LocalZuneshaColors.current
    val tabs = remember {
        listOf(
            ZuneshaNavTab("Focus", Icons.Default.Shield, AppScreen.SELECT_APPS) {
                it == AppScreen.SELECT_APPS || it == AppScreen.SESSION_SETUP
            },
            ZuneshaNavTab("History", Icons.Default.History, AppScreen.HISTORY) {
                it == AppScreen.HISTORY
            },
            ZuneshaNavTab("Limits", Icons.Default.QueryStats, AppScreen.SCREEN_TIME) {
                it == AppScreen.SCREEN_TIME
            },
            ZuneshaNavTab("Schedules", Icons.Default.Alarm, AppScreen.SCHEDULES) {
                it == AppScreen.SCHEDULES
            }
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    0.45f to MaterialTheme.colorScheme.background.copy(alpha = 0.55f),
                    1.0f to MaterialTheme.colorScheme.background.copy(alpha = 0.94f)
                )
            )
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        val barShape = RoundedCornerShape(30.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .selectiveLiquidGlass(
                    backdrop = backdrop,
                    shape = barShape,
                    capabilities = capabilities,
                    blurRadius = 26.dp,
                    refractionHeight = 10.dp,
                    refractionAmount = 16.dp,
                    enableLens = true
                )
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .selectableGroup()
                .testTag("zunesha_bottom_nav"),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { tab ->
                val isSelected = tab.isSelected(currentScreen)
                val selectedPill = if (extendedColors.isDark) {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                }
                val pillColor = if (capabilities.isReducedMotion) {
                    if (isSelected) selectedPill
                    else Color.Transparent
                } else {
                    animateColorAsState(
                        targetValue = if (isSelected) {
                            selectedPill
                        } else {
                            Color.Transparent
                        },
                        animationSpec = tween(durationMillis = 180),
                        label = "navPillBg"
                    ).value
                }
                val contentColor = if (isSelected) {
                    if (extendedColors.isDark) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
                val interactionSource = remember { MutableInteractionSource() }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(pillColor)
                        .selectable(
                            selected = isSelected,
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Tab,
                            onClick = { onNavigate(tab.screen) }
                        )
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                        .testTag("nav_tab_${tab.label.lowercase()}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.size(2.dp))
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = contentColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun ZuneshaFocusActionDock(
    selectedCount: Int,
    sessionSummaryText: String?,
    backdrop: LayerBackdrop?,
    onConfigureSession: () -> Unit,
    onStartSession: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val capabilities = rememberLiquidGlassCapabilities()
    val dockShape = RoundedCornerShape(24.dp)
    val hasSelection = selectedCount > 0

    Box(
        modifier = modifier
            .fillMaxWidth()
            .selectiveLiquidGlass(
                backdrop = backdrop,
                shape = dockShape,
                capabilities = capabilities,
                blurRadius = 16.dp,
                refractionHeight = 8.dp,
                refractionAmount = 14.dp,
                enableLens = true,
                surfaceAlphaOverride = if (LocalZuneshaColors.current.isDark) 0.78f else 0.84f
            )
            .padding(7.dp)
    ) {
        if (onStartSession != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onStartSession,
                    enabled = hasSelection,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("start_block_button"),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (hasSelection) {
                            "Start Focus"
                        } else {
                            "Select Apps First"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = onConfigureSession,
                    enabled = hasSelection,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_selection_button"),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (hasSelection) "Setup ($selectedCount)" else "Setup",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else {
            // Standalone fallback (preserves 5-arg SelectAppsScreen unit test semantics)
            Button(
                onClick = onConfigureSession,
                enabled = hasSelection,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("confirm_selection_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(
                    text = if (!hasSelection) "Select Apps to Block" else "Configure Session ($selectedCount)",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
            }
        }
    }
}

@Composable
fun ZuneshaStatusBanner(
    icon: ImageVector,
    title: String,
    subtitle: String,
    isWarning: Boolean,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    val ext = LocalZuneshaColors.current
    val container = if (isWarning) ext.warningContainer else ext.successContainer
    val titleColor = if (isWarning) ext.onWarningContainer else ext.onSuccessContainer
    val iconColor = if (isWarning) ext.warningAccent else ext.successAccent

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = container
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = titleColor
                    )
                    Spacer(modifier = Modifier.size(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = titleColor.copy(alpha = 0.9f)
                    )
                }
            }
            if (action != null) {
                Spacer(modifier = Modifier.size(10.dp))
                action()
            }
        }
    }
}
