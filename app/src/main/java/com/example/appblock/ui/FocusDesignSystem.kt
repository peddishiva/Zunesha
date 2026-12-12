package com.example.appblock.ui

import android.graphics.drawable.Drawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.QueryStats
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.example.ui.theme.LocalZuneshaColors
import com.kyant.backdrop.backdrops.LayerBackdrop
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Centralized Apple HIG-inspired minimalist design tokens.
 */
@Immutable
object ZuneshaTokens {
    // 8dp rhythm spacing scale
    val SpaceXXS = 4.dp
    val SpaceXS = 8.dp
    val SpaceSM = 12.dp
    val SpaceMD = 16.dp
    val SpaceLG = 20.dp
    val SpaceXL = 24.dp
    val SpaceXXL = 32.dp

    // Screen horizontal gutters & adaptive max-width framing
    val ScreenHorizontalPadding = 20.dp
    val ContentMaxWidth = 600.dp
    val NavBarMaxWidth = 540.dp

    // Standardized corner radii
    val RadiusSmall = 10.dp
    val RadiusMedium = 12.dp
    val RadiusButton = 14.dp
    val RadiusGroup = 16.dp
    val RadiusHero = 20.dp
    val RadiusSheet = 24.dp

    // Component dimensions & touch targets
    val MinTouchTarget = 48.dp
    val PrimaryButtonHeight = 52.dp
    val RowMinHeight = 58.dp
    val AppIconSize = 38.dp
    val AppIconCompact = 34.dp

    // Purposeful motion durations (ms)
    const val MotionFast = 150
    const val MotionStandard = 200
    const val MotionTimerArc = 240
}

/**
 * Clean, crisp rounded-square app icon with memoized bitmap conversion.
 */
@Composable
fun ZuneshaAppIcon(
    packageName: String,
    appName: String,
    icon: Drawable?,
    modifier: Modifier = Modifier,
    size: Dp = ZuneshaTokens.AppIconSize,
    cornerRadius: Dp = ZuneshaTokens.RadiusSmall,
    isEligible: Boolean = true
) {
    val ext = LocalZuneshaColors.current
    val shape = RoundedCornerShape(cornerRadius)
    val bitmap = remember(packageName, icon) {
        icon?.toBitmap(96, 96)?.asImageBitmap()
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            modifier = modifier
                .size(size)
                .clip(shape)
        )
    } else {
        Box(
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(
                    if (isEligible) MaterialTheme.colorScheme.primaryContainer
                    else ext.softFill
                ),
            contentAlignment = Alignment.Center
        ) {
            if (appName.isNotBlank()) {
                Text(
                    text = appName.take(1).uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isEligible) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Apps,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(size * 0.5f)
                )
            }
        }
    }
}

/**
 * Clean Apple editorial header with generous breathing room and confident typography.
 */
@Composable
fun AppleEditorialHeader(
    title: String,
    modifier: Modifier = Modifier,
    kicker: String? = null,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (!kicker.isNullOrBlank()) {
            Text(
                text = kicker.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.0.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontSize = 32.sp,
                    lineHeight = 36.sp,
                    letterSpacing = (-0.8).sp
                ),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (trailing != null) {
                Spacer(modifier = Modifier.width(12.dp))
                trailing()
            }
        }
        if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Quiet uppercase section label placed directly above grouped or open list sections.
 */
@Composable
fun AppleSettingsSectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        }
    }
}

/**
 * Clean, quiet tonal inset container for structured settings/permissions rows.
 * Zero borders, zero drop shadows, zero translucent clutter.
 */
@Composable
fun AppleInsetListContainer(
    modifier: Modifier = Modifier,
    containerColor: Color = Color.Unspecified,
    shape: Shape = RoundedCornerShape(ZuneshaTokens.RadiusGroup),
    content: @Composable ColumnScope.() -> Unit
) {
    val ext = LocalZuneshaColors.current
    val resolvedColor = if (containerColor == Color.Unspecified) {
        if (ext.isDark) ext.elevatedCardSurface else ext.groupedInsetSurface
    } else {
        containerColor
    }
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .clip(shape)
                .background(resolvedColor),
            content = content
        )
    }
}

/**
 * Clean minimal surface container used selectively where grouping improves scannability.
 */
@Composable
fun AppleGroupedCard(
    modifier: Modifier = Modifier,
    containerColor: Color = Color.Unspecified,
    borderColor: Color = Color.Transparent,
    shape: Shape = RoundedCornerShape(ZuneshaTokens.RadiusGroup),
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val ext = LocalZuneshaColors.current
    val resolvedColor = if (containerColor == Color.Unspecified) {
        if (ext.isDark) ext.elevatedCardSurface else ext.groupedInsetSurface
    } else {
        containerColor
    }
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .clip(shape)
                .background(resolvedColor)
                .padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun AppleHairlineDivider(
    modifier: Modifier = Modifier,
    startIndent: Dp = 0.dp
) {
    HorizontalDivider(
        modifier = modifier.padding(start = startIndent),
        thickness = 0.5.dp,
        color = LocalZuneshaColors.current.hairlineDivider
    )
}

@Composable
fun AppleSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        }
    }
}

/**
 * Clean native iOS-style Segmented Control (recessed borderless track + crisp thumb).
 */
data class SegmentedOption<T>(
    val value: T,
    val label: String,
    val testTag: String? = null,
    val enabled: Boolean = true
)

@Composable
fun <T> AppleSegmentedControl(
    options: List<SegmentedOption<T>>,
    selectedValue: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    trackColor: Color = LocalZuneshaColors.current.softFill
) {
    val ext = LocalZuneshaColors.current
    val capabilities = rememberLiquidGlassCapabilities()
    val thumbBg = ext.segmentThumb
    val trackShape = RoundedCornerShape(10.dp)
    val thumbShape = RoundedCornerShape(8.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(trackShape)
            .background(trackColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            options.forEach { option ->
                val isSelected = option.value == selectedValue
                val bgColor = if (capabilities.isReducedMotion) {
                    if (isSelected) thumbBg else Color.Transparent
                } else {
                    animateColorAsState(
                        targetValue = if (isSelected) thumbBg else Color.Transparent,
                        animationSpec = tween(ZuneshaTokens.MotionFast),
                        label = "segmentThumb"
                    ).value
                }
                val textColor = when {
                    !option.enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                    isSelected -> MaterialTheme.colorScheme.onSurface
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                val itemModifier = Modifier
                    .weight(1f)
                    .heightIn(min = 36.dp)
                    .then(
                        if (isSelected && !ext.isDark) {
                            Modifier
                                .shadow(
                                    elevation = 1.5.dp,
                                    shape = thumbShape,
                                    ambientColor = Color.Black.copy(alpha = 0.08f),
                                    spotColor = Color.Black.copy(alpha = 0.08f)
                                )
                                .clip(thumbShape)
                                .background(bgColor)
                        } else {
                            Modifier
                                .clip(thumbShape)
                                .background(bgColor)
                        }
                    )
                    .clickable(enabled = option.enabled, role = Role.Tab) { onSelect(option.value) }
                    .semantics { selected = isSelected }
                    .then(if (option.testTag != null) Modifier.testTag(option.testTag) else Modifier)
                    .padding(horizontal = 8.dp, vertical = 7.dp)

                Box(
                    modifier = itemModifier,
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = option.label,
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.5.sp),
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = textColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * 7-day circular visual indicator strip with TalkBack summary.
 */
@Composable
fun AppleDayDotStrip(
    selectedDays: Set<Int>,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val ext = LocalZuneshaColors.current
    val daySpecs = remember {
        listOf(
            Triple(1, "M", "Mon"),
            Triple(2, "T", "Tue"),
            Triple(3, "W", "Wed"),
            Triple(4, "T", "Thu"),
            Triple(5, "F", "Fri"),
            Triple(6, "S", "Sat"),
            Triple(7, "S", "Sun")
        )
    }
    val accessibilitySummary = remember(selectedDays) {
        when {
            selectedDays.size == 7 -> "Repeats every day"
            selectedDays == setOf(1, 2, 3, 4, 5) -> "Repeats weekdays"
            selectedDays == setOf(6, 7) -> "Repeats weekends"
            selectedDays.isEmpty() -> "No repeat days selected"
            else -> "Repeats " + daySpecs.filter { selectedDays.contains(it.first) }.joinToString(", ") { it.third }
        }
    }
    Row(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = accessibilitySummary
        },
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        daySpecs.forEach { (isoDay, letter, _) ->
            val active = selectedDays.contains(isoDay)
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            active && enabled -> MaterialTheme.colorScheme.primary
                            active -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.24f)
                            else -> ext.softFill
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = letter,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    color = when {
                        active && enabled -> MaterialTheme.colorScheme.onPrimary
                        active -> MaterialTheme.colorScheme.onSurface
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}

/**
 * Slim segmented step bar for onboarding and multi-round focus sessions.
 */
@Composable
fun AppleStepProgressBar(
    completedSteps: Int,
    totalSteps: Int,
    activeColor: Color,
    modifier: Modifier = Modifier
) {
    val ext = LocalZuneshaColors.current
    val safeTotal = totalSteps.coerceAtLeast(1)
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        for (i in 1..safeTotal) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(if (i <= completedSteps) activeColor else ext.softFill)
            )
        }
    }
}

/**
 * Clean borderless tonal status badge.
 */
@Composable
fun AppleStatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(containerColor)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(13.dp)
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun AppleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    checkedTrackColor: Color = LocalZuneshaColors.current.successAccent
) {
    val ext = LocalZuneshaColors.current
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        modifier = modifier,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = checkedTrackColor,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = Color.White,
            uncheckedTrackColor = ext.switchTrackOff,
            uncheckedBorderColor = Color.Transparent,
            disabledCheckedTrackColor = checkedTrackColor.copy(alpha = 0.4f),
            disabledUncheckedTrackColor = ext.switchTrackOff.copy(alpha = 0.5f)
        )
    )
}

/**
 * Native iOS Spotlight-inspired borderless search field — soft recessed fill, zero borders, zero shadow.
 */
@Composable
fun AppleSoftSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholderText: String,
    modifier: Modifier = Modifier
) {
    val ext = LocalZuneshaColors.current
    val textColor = MaterialTheme.colorScheme.onSurface
    val placeholderColor = MaterialTheme.colorScheme.onSurfaceVariant

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(
            fontSize = 15.sp,
            color = textColor
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(ext.groupedInsetSurface),
        decorationBox = { innerTextField ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 13.dp, end = if (value.isNotEmpty()) 4.dp else 13.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Search",
                    tint = placeholderColor,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholderText,
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                            color = placeholderColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    innerTextField()
                }
                if (value.isNotEmpty()) {
                    IconButton(
                        onClick = { onValueChange("") },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Clear,
                            contentDescription = "Clear search",
                            tint = placeholderColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    )
}

/**
 * Zunesha's Signature Minimalist Precision Focus Timer Dial.
 * Architectural Braun/Apple timepiece geometry: hair-fine circular track, crisp progress arc,
 * 12 quiet cardinal ticks, zero bulky glass bezel, and clean centered tabular typography.
 */
@Composable
fun ApplePrecisionDial(
    primaryText: String,
    secondaryText: String,
    progress: Float,
    ringColor: Color,
    isIndeterminateSweep: Boolean,
    modifier: Modifier = Modifier,
    maxDiameter: Dp = 264.dp,
    minDiameter: Dp = 128.dp,
    strokeWidth: Dp = 6.dp,
    primaryTextStyle: TextStyle = MaterialTheme.typography.displayLarge,
    showTicks: Boolean = true,
    showGlassBezel: Boolean = false,
    timeTestTag: String? = null
) {
    val capabilities = rememberLiquidGlassCapabilities()
    val ext = LocalZuneshaColors.current
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = if (capabilities.isReducedMotion) {
            tween(0)
        } else {
            tween(durationMillis = ZuneshaTokens.MotionTimerArc, easing = FastOutSlowInEasing)
        },
        label = "precisionDialProgress"
    )
    val animatedRingColor by animateColorAsState(
        targetValue = ringColor,
        animationSpec = if (capabilities.isReducedMotion) tween(0) else tween(ZuneshaTokens.MotionStandard),
        label = "precisionDialColor"
    )
    val trackColor = ext.dialTrack
    val tickColor = ext.dialTick

    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        val diameter = minOf(maxWidth, maxDiameter).coerceAtLeast(minDiameter)
        val isCompactDial = diameter < 170.dp

        Box(
            modifier = Modifier.size(diameter),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokePx = strokeWidth.toPx()
                val outerPad = strokePx / 2f + 2.dp.toPx()
                val arcSize = Size(size.width - outerPad * 2f, size.height - outerPad * 2f)
                val topLeft = Offset(outerPad, outerPad)
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = arcSize.width / 2f

                // Whisper-quiet 12 cardinal ticks (clean timepiece elegance without clutter)
                if (showTicks) {
                    val tickOuterR = radius - strokePx * 1.45f
                    val totalTicks = 12
                    val stepDegrees = 360f / totalTicks
                    for (i in 0 until totalTicks) {
                        val isMajor = i % 3 == 0
                        val tickLen = when {
                            isCompactDial && isMajor -> 4.5.dp.toPx()
                            isCompactDial -> 2.5.dp.toPx()
                            isMajor -> 7.dp.toPx()
                            else -> 3.5.dp.toPx()
                        }
                        val angleRad = ((i * stepDegrees) - 90f) * (PI / 180.0)
                        val start = Offset(
                            x = center.x + (tickOuterR - tickLen) * cos(angleRad).toFloat(),
                            y = center.y + (tickOuterR - tickLen) * sin(angleRad).toFloat()
                        )
                        val end = Offset(
                            x = center.x + tickOuterR * cos(angleRad).toFloat(),
                            y = center.y + tickOuterR * sin(angleRad).toFloat()
                        )
                        drawLine(
                            color = if (isMajor) tickColor else tickColor.copy(alpha = 0.55f),
                            start = start,
                            end = end,
                            strokeWidth = if (isMajor) 1.4.dp.toPx() else 1.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }

                // Hair-fine circular track
                drawArc(
                    color = trackColor,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )

                val sweep = if (isIndeterminateSweep) {
                    (animatedProgress * 360f).coerceAtLeast(24f)
                } else {
                    (animatedProgress * 360f).coerceAtLeast(if (animatedProgress > 0f) 6f else 0f)
                }
                if (sweep > 0f) {
                    drawArc(
                        color = animatedRingColor,
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = if (isCompactDial) 14.dp else 26.dp)
            ) {
                Text(
                    text = primaryText,
                    style = primaryTextStyle.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    softWrap = false,
                    modifier = if (timeTestTag != null) Modifier.testTag(timeTestTag) else Modifier
                )
                if (secondaryText.isNotBlank()) {
                    Spacer(modifier = Modifier.height(if (isCompactDial) 2.dp else 4.dp))
                    Text(
                        text = secondaryText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            letterSpacing = 0.8.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Active Focus Session hero ring timer alias.
 */
@Composable
fun AppleFocusRingTimer(
    formattedTime: String,
    subtitle: String,
    progress: Float,
    ringColor: Color,
    isIndeterminateSweep: Boolean,
    modifier: Modifier = Modifier,
    timeTestTag: String? = "countdown_timer_text"
) {
    ApplePrecisionDial(
        primaryText = formattedTime,
        secondaryText = subtitle,
        progress = progress,
        ringColor = ringColor,
        isIndeterminateSweep = isIndeterminateSweep,
        modifier = modifier.fillMaxWidth(),
        maxDiameter = 268.dp,
        minDiameter = 204.dp,
        strokeWidth = 6.5.dp,
        primaryTextStyle = MaterialTheme.typography.displayLarge,
        showTicks = true,
        showGlassBezel = false,
        timeTestTag = timeTestTag
    )
}

@Composable
fun AppleProgressRing(
    progress: Float,
    ringColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    strokeWidth: Dp = 5.dp,
    centerContent: (@Composable () -> Unit)? = null
) {
    val ext = LocalZuneshaColors.current
    val capabilities = rememberLiquidGlassCapabilities()
    val trackColor = ext.dialTrack
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = if (capabilities.isReducedMotion) {
            tween(0)
        } else {
            tween(durationMillis = ZuneshaTokens.MotionStandard, easing = FastOutSlowInEasing)
        },
        label = "progressRing"
    )

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            val topLeft = Offset(inset, inset)
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            if (animatedProgress > 0f) {
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = (animatedProgress * 360f).coerceAtLeast(8f),
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }
        if (centerContent != null) {
            centerContent()
        }
    }
}

/**
 * Pure borderless typographic telemetry strip separated only by whisper-thin vertical hairlines.
 */
@Composable
fun AppleMetricStrip(
    items: List<Pair<String, String>>,
    modifier: Modifier = Modifier
) {
    val ext = LocalZuneshaColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { index, (label, value) ->
            if (index > 0) {
                Box(
                    modifier = Modifier
                        .width(0.5.dp)
                        .height(26.dp)
                        .background(ext.hairlineDivider)
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = label.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    letterSpacing = 0.6.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

data class ZuneshaNavTab(
    val label: String,
    val icon: ImageVector,
    val unselectedIcon: ImageVector = icon,
    val screen: AppScreen,
    val isSelected: (AppScreen) -> Boolean
)

/**
 * Lightweight, edge-to-edge native bottom tab bar.
 * Sits cleanly at the bottom edge with a single 0.5dp hairline divider, crisp icons + labels,
 * zero floating capsule overlap, and zero bulky active bubbles.
 */
@Composable
fun ZuneshaGlassBottomBar(
    currentScreen: AppScreen,
    onNavigate: (AppScreen) -> Unit,
    backdrop: LayerBackdrop?,
    modifier: Modifier = Modifier
) {
    val capabilities = rememberLiquidGlassCapabilities()
    val ext = LocalZuneshaColors.current
    val tabs = remember {
        listOf(
            ZuneshaNavTab(
                label = "Focus",
                icon = Icons.Filled.Shield,
                unselectedIcon = Icons.Outlined.Shield,
                screen = AppScreen.SELECT_APPS
            ) { it == AppScreen.SELECT_APPS || it == AppScreen.SESSION_SETUP },
            ZuneshaNavTab(
                label = "History",
                icon = Icons.Filled.History,
                unselectedIcon = Icons.Outlined.History,
                screen = AppScreen.HISTORY
            ) { it == AppScreen.HISTORY },
            ZuneshaNavTab(
                label = "Limits",
                icon = Icons.Filled.QueryStats,
                unselectedIcon = Icons.Outlined.QueryStats,
                screen = AppScreen.SCREEN_TIME
            ) { it == AppScreen.SCREEN_TIME },
            ZuneshaNavTab(
                label = "Schedules",
                icon = Icons.Filled.Alarm,
                unselectedIcon = Icons.Outlined.Alarm,
                screen = AppScreen.SCHEDULES
            ) { it == AppScreen.SCHEDULES }
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(if (ext.isDark) Color(0xFF0A0A0C) else MaterialTheme.colorScheme.surface)
            .navigationBarsPadding()
    ) {
        AppleHairlineDivider()
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier
                    .widthIn(max = ZuneshaTokens.NavBarMaxWidth)
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .selectableGroup()
                    .testTag("zunesha_bottom_nav"),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEach { tab ->
                    val isSelected = tab.isSelected(currentScreen)
                    val contentColor = if (capabilities.isReducedMotion) {
                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        animateColorAsState(
                            targetValue = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            animationSpec = tween(durationMillis = ZuneshaTokens.MotionFast),
                            label = "navContentColor"
                        ).value
                    }
                    val interactionSource = remember { MutableInteractionSource() }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = ZuneshaTokens.MinTouchTarget)
                            .clip(RoundedCornerShape(12.dp))
                            .selectable(
                                selected = isSelected,
                                interactionSource = interactionSource,
                                indication = ripple(bounded = true),
                                role = Role.Tab,
                                onClick = { onNavigate(tab.screen) }
                            )
                            .padding(horizontal = 4.dp, vertical = 6.dp)
                            .testTag("nav_tab_${tab.label.lowercase()}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (isSelected) tab.icon else tab.unselectedIcon,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                letterSpacing = (-0.1).sp
                            ),
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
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
}

/**
 * Clean, non-overlapping docked bottom action bar for Start Focus + Options.
 * Sits in dedicated footer space separated by a 0.5dp hairline divider so it never covers app rows.
 */
@Composable
fun ZuneshaFocusActionDock(
    selectedCount: Int,
    sessionSummaryText: String?,
    backdrop: LayerBackdrop?,
    onConfigureSession: () -> Unit,
    onStartSession: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val ext = LocalZuneshaColors.current
    val hasSelection = selectedCount > 0

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
    ) {
        AppleHairlineDivider()
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ZuneshaTokens.ScreenHorizontalPadding, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            val compactDock = maxWidth < 330.dp
            val rowModifier = Modifier
                .widthIn(max = ZuneshaTokens.ContentMaxWidth)
                .fillMaxWidth()

            if (onStartSession != null) {
                val startInteraction = remember { MutableInteractionSource() }
                val optionsInteraction = remember { MutableInteractionSource() }
                Row(
                    modifier = rowModifier,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val primaryShape = RoundedCornerShape(ZuneshaTokens.RadiusButton)
                    Button(
                        onClick = onStartSession,
                        enabled = hasSelection,
                        interactionSource = startInteraction,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .glassPressScale(startInteraction, enabled = hasSelection)
                            .testTag("start_block_button"),
                        shape = primaryShape,
                        contentPadding = PaddingValues(horizontal = if (compactDock) 12.dp else 18.dp, vertical = 12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            disabledContainerColor = ext.softFill,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        ),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (hasSelection) "Start Focus" else "Select Apps",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    val secondaryShape = RoundedCornerShape(ZuneshaTokens.RadiusButton)
                    FilledTonalButton(
                        onClick = onConfigureSession,
                        enabled = hasSelection,
                        interactionSource = optionsInteraction,
                        modifier = Modifier
                            .heightIn(min = 50.dp)
                            .glassPressScale(optionsInteraction, enabled = hasSelection)
                            .testTag("confirm_selection_button"),
                        shape = secondaryShape,
                        contentPadding = PaddingValues(horizontal = if (compactDock) 14.dp else 16.dp, vertical = 12.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = ext.groupedInsetSurface,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            disabledContainerColor = ext.softFill.copy(alpha = 0.6f),
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = if (compactDock) "Options" else null,
                            modifier = Modifier.size(18.dp)
                        )
                        if (!compactDock) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (hasSelection) "Options" else "Setup",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            } else {
                val configureInteraction = remember { MutableInteractionSource() }
                Button(
                    onClick = onConfigureSession,
                    enabled = hasSelection,
                    interactionSource = configureInteraction,
                    modifier = rowModifier
                        .heightIn(min = 50.dp)
                        .glassPressScale(configureInteraction, enabled = hasSelection)
                        .testTag("confirm_selection_button"),
                    shape = RoundedCornerShape(ZuneshaTokens.RadiusButton),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp)
                ) {
                    Text(
                        text = if (!hasSelection) "Select Apps to Block" else "Configure Session ($selectedCount)",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

/**
 * Clean flat semantic status banner (zero drop shadows, zero glossy borders).
 */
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
        shape = RoundedCornerShape(ZuneshaTokens.RadiusGroup),
        color = container
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(iconColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = titleColor
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = titleColor.copy(alpha = 0.88f)
                    )
                }
            }
            if (action != null) {
                Spacer(modifier = Modifier.height(10.dp))
                action()
            }
        }
    }
}
