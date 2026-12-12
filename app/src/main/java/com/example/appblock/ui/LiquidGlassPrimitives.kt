package com.example.appblock.ui

import android.content.Context
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalZuneshaColors
import com.kyant.backdrop.backdrops.LayerBackdrop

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

enum class GlassProminence {
    SUBTLE,
    STANDARD,
    ELEVATED,
    HERO
}

/** Optional test/preview override for deterministic capability rendering. */
val LocalLiquidGlassOverride = staticCompositionLocalOf<LiquidGlassTier?> { null }

internal fun isSystemReducedMotion(context: Context): Boolean {
    return try {
        val resolver = context.contentResolver
        val animatorScale = Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        val transitionScale = Settings.Global.getFloat(resolver, Settings.Global.TRANSITION_ANIMATION_SCALE, 1f)
        animatorScale == 0f || transitionScale == 0f
    } catch (_: Exception) {
        false
    }
}

fun resolveLiquidGlassCapabilities(
    apiLevel: Int = Build.VERSION.SDK_INT,
    isReducedMotion: Boolean = false,
    overrideTier: LiquidGlassTier? = null
): LiquidGlassCapabilities {
    if (overrideTier != null) {
        return LiquidGlassCapabilities(tier = overrideTier, isReducedMotion = isReducedMotion)
    }
    if (isReducedMotion) {
        return LiquidGlassCapabilities(tier = LiquidGlassTier.TONAL_FALLBACK, isReducedMotion = true)
    }
    val tier = when {
        apiLevel >= Build.VERSION_CODES.TIRAMISU -> LiquidGlassTier.FULL_LIQUID
        apiLevel >= Build.VERSION_CODES.S -> LiquidGlassTier.FROSTED_BLUR
        else -> LiquidGlassTier.TONAL_FALLBACK
    }
    return LiquidGlassCapabilities(tier = tier, isReducedMotion = false)
}

@Composable
fun rememberLiquidGlassCapabilities(): LiquidGlassCapabilities {
    val context = LocalContext.current
    val overrideTier = LocalLiquidGlassOverride.current
    var reducedMotion by remember(context) { mutableStateOf(isSystemReducedMotion(context)) }
    DisposableEffect(context) {
        val resolver = context.contentResolver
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
            resolver.registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.TRANSITION_ANIMATION_SCALE),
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
 * Clean, quiet architectural canvas behind every screen.
 * Eliminates distracting radial washes in favor of calm solid alabaster (Light)
 * and true OLED obsidian (Dark) surfaces.
 */
@Composable
fun FocusAmbientBackdropLayer(
    modifier: Modifier = Modifier,
    accentTint: Color? = null,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        content()
    }
}

/**
 * Minimal clean surface modifier retained for compatibility without glossy borders or blur clutter.
 */
@Composable
fun Modifier.selectiveLiquidGlass(
    backdrop: LayerBackdrop?,
    shape: Shape,
    capabilities: LiquidGlassCapabilities = rememberLiquidGlassCapabilities(),
    blurRadius: Dp = 0.dp,
    refractionHeight: Dp = 0.dp,
    refractionAmount: Dp = 0.dp,
    enableLens: Boolean = false,
    surfaceAlphaOverride: Float? = null,
    tintColor: Color? = null
): Modifier {
    val ext = LocalZuneshaColors.current
    return this
        .clip(shape)
        .background(ext.elevatedCardSurface)
}

/**
 * Subtle tonal surface modifier — clean flat luminance elevation without borders or heavy shadows.
 */
@Composable
fun Modifier.liquidGlassSurface(
    shape: Shape,
    prominence: GlassProminence = GlassProminence.STANDARD,
    tintColor: Color? = null,
    borderWidth: Dp = 0.dp
): Modifier {
    val ext = LocalZuneshaColors.current
    val fill = when (prominence) {
        GlassProminence.SUBTLE -> ext.groupedInsetSurface
        GlassProminence.STANDARD -> if (ext.isDark) ext.elevatedCardSurface else ext.groupedInsetSurface
        GlassProminence.ELEVATED -> ext.elevatedCardSurface
        GlassProminence.HERO -> if (ext.isDark) ext.elevatedCardSurface else ext.groupedInsetSurface
    }
    return this
        .clip(shape)
        .background(fill)
}

/**
 * Subtle tactile press micro-scale for primary buttons (respects reduced motion).
 */
fun Modifier.glassPressScale(
    interactionSource: InteractionSource,
    enabled: Boolean = true,
    pressedScale: Float = 0.975f
): Modifier = composed {
    val capabilities = rememberLiquidGlassCapabilities()
    val pressed by interactionSource.collectIsPressedAsState()
    val target = if (enabled && pressed && !capabilities.isReducedMotion) pressedScale else 1f
    val scale by animateFloatAsState(
        targetValue = target,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "tactilePressScale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Minimal tonal container used selectively when content genuinely benefits from subtle grouping.
 * Zero borders, zero drop shadows, zero translucent glass stacking.
 */
@Composable
fun ZuneshaGlassCard(
    modifier: Modifier = Modifier,
    prominence: GlassProminence = GlassProminence.STANDARD,
    tintColor: Color? = null,
    shape: Shape = RoundedCornerShape(20.dp),
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val ext = LocalZuneshaColors.current
    val surfaceColor = when (prominence) {
        GlassProminence.SUBTLE -> ext.groupedInsetSurface
        GlassProminence.STANDARD -> if (ext.isDark) ext.elevatedCardSurface else ext.groupedInsetSurface
        GlassProminence.ELEVATED -> ext.elevatedCardSurface
        GlassProminence.HERO -> if (ext.isDark) ext.elevatedCardSurface else ext.groupedInsetSurface
    }
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .clip(shape)
                .background(surfaceColor)
                .padding(contentPadding),
            content = content
        )
    }
}

/**
 * Quiet inline pill without glossy rims or drop shadows.
 */
@Composable
fun ZuneshaGlassPill(
    modifier: Modifier = Modifier,
    tintColor: Color? = null,
    prominence: GlassProminence = GlassProminence.SUBTLE,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
    content: @Composable RowScope.() -> Unit
) {
    val ext = LocalZuneshaColors.current
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Row(
            modifier = modifier
                .clip(RoundedCornerShape(50))
                .background(ext.groupedInsetSurface)
                .padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            content = content
        )
    }
}

/**
 * Minimal native drag handle for ModalBottomSheets.
 */
@Composable
fun ZuneshaGlassSheetDragHandle(modifier: Modifier = Modifier) {
    val ext = LocalZuneshaColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(36.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(
                    if (ext.isDark) Color.White.copy(alpha = 0.22f)
                    else Color.Black.copy(alpha = 0.16f)
                )
        )
    }
}

/**
 * Clean, solid native ModalBottomSheet surface (zero translucency, zero ghosting).
 */
@Composable
fun ZuneshaGlassSheetBody(
    modifier: Modifier = Modifier,
    tintColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val sheetShape = RoundedCornerShape(
        topStart = ZuneshaTokens.RadiusSheet,
        topEnd = ZuneshaTokens.RadiusSheet
    )
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .clip(sheetShape)
                .background(MaterialTheme.colorScheme.surface)
        ) {
            ZuneshaGlassSheetDragHandle()
            content()
        }
    }
}
