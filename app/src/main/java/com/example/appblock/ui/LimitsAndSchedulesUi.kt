package com.example.appblock.ui

import java.util.Locale
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.example.appblock.model.AppDailyLimit
import com.example.appblock.model.FocusSchedule
import com.example.appblock.model.InstalledApp
import com.example.appblock.model.PendingSchedulePrompt
import com.example.ui.theme.LocalZuneshaColors

/**
 * Compact Live Activity-inspired Scheduled Focus Prompt Banner.
 */
@Composable
fun PendingSchedulePromptBanner(
    prompt: PendingSchedulePrompt,
    onStartNow: () -> Unit,
    onSkip: () -> Unit
) {
    val ext = LocalZuneshaColors.current
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        val bannerShape = RoundedCornerShape(18.dp)
        Surface(
            modifier = Modifier
                .widthIn(max = ZuneshaTokens.ContentMaxWidth)
                .fillMaxWidth()
                .padding(horizontal = ZuneshaTokens.ScreenHorizontalPadding, vertical = 6.dp)
                .testTag("pending_schedule_banner"),
            shape = bannerShape,
            color = ext.liveBannerSurface
        ) {
            Column(modifier = Modifier.padding(ZuneshaTokens.SpaceMD)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Alarm,
                            contentDescription = null,
                            tint = ext.liveBannerAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(ZuneshaTokens.SpaceSM))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = prompt.scheduleName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${prompt.durationMinutes} min · ${prompt.packages.size} app(s) · ${if (prompt.strictMode) "Strict" else "Standard"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(ZuneshaTokens.SpaceSM))
                Row(horizontalArrangement = Arrangement.spacedBy(ZuneshaTokens.SpaceXS)) {
                    Button(
                        onClick = onStartNow,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp),
                        shape = RoundedCornerShape(ZuneshaTokens.RadiusMedium),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                    ) {
                        Text("Start Focus", fontWeight = FontWeight.SemiBold)
                    }
                    FilledTonalButton(
                        onClick = onSkip,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp),
                        shape = RoundedCornerShape(ZuneshaTokens.RadiusMedium),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color.White.copy(alpha = 0.14f),
                            contentColor = Color.White
                        )
                    ) {
                        Text("Skip", fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

/**
 * Apple Screen Time-inspired Dashboard & Daily App Limits Screen.
 * Features a mathematically accurate stacked usage breakdown bar (with "Other" neutral slice),
 * crisp app icons across Limits / Most Used / Picker rows, and a keyboard-safe ModalBottomSheet editor.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenTimeAndLimitsScreen(
    uiState: BlockUiState,
    onRequestUsageAccess: () -> Unit,
    onSaveLimit: (pkg: String, limitMin: Int, reminderPct: Int, emergencyMin: Int, emergencyUses: Int) -> Unit,
    onRemoveLimit: (pkg: String) -> Unit,
    onUseEmergencyAccess: (pkg: String) -> Unit,
    modifier: Modifier = Modifier,
    bottomContentPadding: Dp = 0.dp
) {
    val ext = LocalZuneshaColors.current
    val dashboard = uiState.screenTimeDashboard
    var editingLimitForApp by remember { mutableStateOf<Pair<String, String>?>(null) }
    var editingExistingLimit by remember { mutableStateOf<AppDailyLimit?>(null) }
    var appSearch by remember { mutableStateOf("") }

    val appsByPkg = remember(uiState.installedApps) {
        uiState.installedApps.associateBy { it.packageName }
    }
    val eligibleApps = remember(uiState.installedApps) {
        uiState.installedApps.filter { it.isEligible }
    }
    val eligiblePkgSet = remember(eligibleApps) {
        eligibleApps.mapTo(HashSet()) { it.packageName }
    }
    val duplicateAppNames = remember(eligibleApps) {
        eligibleApps.groupingBy { it.appName }.eachCount().filterValues { it > 1 }.keys
    }
    val visibleApps = remember(eligibleApps, appSearch) {
        eligibleApps.filter { it.appName.contains(appSearch.trim(), ignoreCase = true) }
    }
    val limitsByPkg = remember(uiState.appDailyLimits) {
        uiState.appDailyLimits.associateBy { it.packageName }
    }
    val usageByPkg = remember(dashboard.appUsages) {
        dashboard.appUsages.associateBy { it.packageName }
    }
    val maxAppUsageMs = remember(dashboard.appUsages) {
        dashboard.appUsages.maxOfOrNull { it.totalForegroundMillis }?.coerceAtLeast(1L) ?: 1L
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = ZuneshaTokens.ContentMaxWidth)
                .fillMaxSize(),
            contentPadding = PaddingValues(
                start = ZuneshaTokens.ScreenHorizontalPadding,
                end = ZuneshaTokens.ScreenHorizontalPadding,
                top = ZuneshaTokens.SpaceXXS,
                bottom = ZuneshaTokens.SpaceXL + bottomContentPadding
            ),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            // 1. Editorial Header
            item(key = "screen_time_header") {
                AppleEditorialHeader(
                    title = "Screen Time",
                    kicker = "Digital Wellbeing",
                    trailing = {
                        Surface(
                            onClick = onRequestUsageAccess,
                            shape = RoundedCornerShape(50),
                            color = if (dashboard.hasUsageAccess) ext.successContainer else MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.testTag("grant_usage_access_button")
                        ) {
                            Text(
                                text = if (dashboard.hasUsageAccess) "Access On" else "Enable Access",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (dashboard.hasUsageAccess) ext.onSuccessContainer else MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                )
                Spacer(modifier = Modifier.height(ZuneshaTokens.SpaceMD))
            }

            // 2. Hero Zone: Usage Access Onboarding OR Open-Canvas Screen Time Breakdown
            if (!dashboard.hasUsageAccess) {
                item(key = "usage_access_prompt") {
                    AppleGroupedCard(
                        modifier = Modifier.testTag("usage_access_card"),
                        contentPadding = PaddingValues(ZuneshaTokens.SpaceLG)
                    ) {
                        Text(
                            text = "Turn on Usage Access",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Zunesha reads foreground app timing locally to calculate your screen time and enforce daily app limits. Data never leaves this device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(ZuneshaTokens.SpaceMD))
                        Button(
                            onClick = onRequestUsageAccess,
                            shape = RoundedCornerShape(ZuneshaTokens.RadiusButton),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = ZuneshaTokens.MinTouchTarget),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                        ) {
                            Text("Enable usage access", fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Spacer(modifier = Modifier.height(22.dp))
                }
            } else {
                item(key = "screen_time_hero") {
                    val barColors = listOf(
                        MaterialTheme.colorScheme.primary,
                        ext.chartIndigo,
                        ext.successAccent,
                        ext.warningAccent
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .testTag("usage_access_card")
                    ) {
                        Text(
                            text = "TODAY",
                            style = MaterialTheme.typography.labelSmall,
                            letterSpacing = 1.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = formatDurationShort(dashboard.totalScreenTimeMillis),
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontSize = 38.sp,
                                lineHeight = 42.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )

                        if (dashboard.appUsages.isNotEmpty() && dashboard.totalScreenTimeMillis > 0L) {
                            val topFour = dashboard.appUsages.take(4)
                            val topFourTotal = topFour.sumOf { it.totalForegroundMillis }
                            val otherMillis = (dashboard.totalScreenTimeMillis - topFourTotal).coerceAtLeast(0L)

                            Spacer(modifier = Modifier.height(14.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(CircleShape)
                                    .background(ext.softFill),
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                topFour.forEachIndexed { idx, usage ->
                                    val weight = (usage.totalForegroundMillis.toFloat() / dashboard.totalScreenTimeMillis.toFloat())
                                        .coerceAtLeast(0.04f)
                                    Box(
                                        modifier = Modifier
                                            .weight(weight)
                                            .fillMaxHeight()
                                            .background(barColors[idx % barColors.size])
                                    )
                                }
                                if (otherMillis > 0L) {
                                    val otherWeight = (otherMillis.toFloat() / dashboard.totalScreenTimeMillis.toFloat())
                                        .coerceAtLeast(0.04f)
                                    Box(
                                        modifier = Modifier
                                            .weight(otherWeight)
                                            .fillMaxHeight()
                                            .background(ext.chartNeutral)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))
                            val legendItems = buildList {
                                topFour.forEachIndexed { idx, usage ->
                                    add(Triple(usage.appName, usage.totalForegroundMillis, barColors[idx % barColors.size]))
                                }
                                if (otherMillis >= 60_000L) {
                                    add(Triple("Other", otherMillis, ext.chartNeutral))
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                legendItems.chunked(2).forEach { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(ZuneshaTokens.SpaceSM)
                                    ) {
                                        pair.forEach { (label, millis, color) ->
                                            Row(
                                                modifier = Modifier.weight(1f),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .clip(CircleShape)
                                                        .background(color)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onBackground,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Spacer(modifier = Modifier.width(ZuneshaTokens.SpaceXXS))
                                                Text(
                                                    text = formatDurationShort(millis),
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        if (pair.size == 1) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Approximate on-device totals — may differ slightly from system Digital Wellbeing.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(18.dp))
                    AppleHairlineDivider()
                    Spacer(modifier = Modifier.height(20.dp))
                }
            }

            // 3. Configured App Limits (Open-Canvas Native Rows)
            item(key = "limits_section_header") {
                AppleSettingsSectionLabel(text = "App Limits (${uiState.appDailyLimits.size})")
                Spacer(modifier = Modifier.height(6.dp))
            }

            if (uiState.appDailyLimits.isEmpty()) {
                item(key = "limits_empty") {
                    Text(
                        text = "No daily limits set yet. Pick an app below to add one.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    AppleHairlineDivider()
                    Spacer(modifier = Modifier.height(20.dp))
                }
            } else {
                itemsIndexed(
                    items = uiState.appDailyLimits,
                    key = { _, limit -> "limit_${limit.packageName}" }
                ) { index, limit ->
                    val installed = appsByPkg[limit.packageName]
                    val usedMs = usageByPkg[limit.packageName]?.totalForegroundMillis ?: 0L
                    val usedMin = (usedMs / 60_000L).toInt()
                    val remainingMin = (limit.dailyLimitMinutes - usedMin).coerceAtLeast(0)
                    val blockedBySession = uiState.session.isPackageBlocked(limit.packageName)
                    val fraction = (usedMs.toFloat() / limit.limitMillis.toFloat()).coerceIn(0f, 1f)
                    val isOver = usedMs >= limit.limitMillis
                    val isLast = index == uiState.appDailyLimits.lastIndex

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(vertical = 13.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ZuneshaAppIcon(
                                    packageName = limit.packageName,
                                    appName = limit.appName,
                                    icon = installed?.icon,
                                    size = 36.dp,
                                    cornerRadius = 9.dp
                                )
                                Spacer(modifier = Modifier.width(ZuneshaTokens.SpaceSM))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = limit.appName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "$usedMin / ${limit.dailyLimitMinutes} min · " +
                                            if (isOver) "Limit reached" else "${remainingMin}m left",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = if (isOver) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row {
                                    IconButton(onClick = {
                                        editingExistingLimit = limit
                                        editingLimitForApp = limit.packageName to limit.appName
                                    }) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = "Edit limit for ${limit.appName}",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                    IconButton(onClick = { onRemoveLimit(limit.packageName) }) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "Remove limit for ${limit.appName}",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(ZuneshaTokens.SpaceXS))
                            LinearProgressIndicator(
                                progress = { fraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.5.dp)
                                    .clip(CircleShape),
                                color = if (isOver) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                trackColor = ext.dialTrack,
                                gapSize = 0.dp,
                                drawStopIndicator = {}
                            )

                            if (blockedBySession) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Shielded by active Focus Session — emergency access disabled.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            } else if (!dashboard.hasUsageAccess) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Paused while Usage Access permission is disabled.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            } else if (isOver && limit.remainingEmergencyUses() > 0) {
                                Spacer(modifier = Modifier.height(ZuneshaTokens.SpaceXS))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${limit.remainingEmergencyUses()}/${limit.emergencyUsesPerDay} emergency passes left",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = { onUseEmergencyAccess(limit.packageName) }) {
                                        Text("Use +${limit.emergencyUnlockMinutes}m", fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }

                        if (!isLast) {
                            AppleHairlineDivider(startIndent = 48.dp)
                        }
                    }
                }

                item(key = "limits_after_spacer") {
                    Spacer(modifier = Modifier.height(14.dp))
                    AppleHairlineDivider()
                    Spacer(modifier = Modifier.height(20.dp))
                }
            }

            // 4. Most Used Today (Open-Canvas Native Rows)
            if (dashboard.hasUsageAccess && dashboard.appUsages.isNotEmpty()) {
                item(key = "most_used_header") {
                    AppleSettingsSectionLabel(text = "Most Used Today")
                    Spacer(modifier = Modifier.height(6.dp))
                }

                itemsIndexed(
                    items = dashboard.appUsages,
                    key = { _, usage -> "usage_${usage.packageName}" }
                ) { index, usage ->
                    val installed = appsByPkg[usage.packageName]
                    val existingLimit = limitsByPkg[usage.packageName]
                    val isEligible = usage.packageName in eligiblePkgSet
                    val barFraction = (usage.totalForegroundMillis.toFloat() / maxAppUsageMs.toFloat()).coerceIn(0.05f, 1f)
                    val isLast = index == dashboard.appUsages.lastIndex

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = ZuneshaTokens.RowMinHeight)
                                .padding(vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ZuneshaAppIcon(
                                packageName = usage.packageName,
                                appName = usage.appName,
                                icon = installed?.icon,
                                size = 36.dp,
                                cornerRadius = 9.dp
                            )
                            Spacer(modifier = Modifier.width(ZuneshaTokens.SpaceSM))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = usage.appName,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(ZuneshaTokens.SpaceXS))
                                    Text(
                                        text = formatDurationShort(usage.totalForegroundMillis),
                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.height(5.dp))
                                LinearProgressIndicator(
                                    progress = { barFraction },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(CircleShape),
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = ext.dialTrack,
                                    gapSize = 0.dp,
                                    drawStopIndicator = {}
                                )
                            }

                            if (isEligible) {
                                Spacer(modifier = Modifier.width(ZuneshaTokens.SpaceSM))
                                Surface(
                                    onClick = {
                                        editingExistingLimit = existingLimit
                                        editingLimitForApp = usage.packageName to usage.appName
                                    },
                                    shape = RoundedCornerShape(50),
                                    color = if (existingLimit != null) MaterialTheme.colorScheme.primaryContainer else ext.groupedInsetSurface
                                ) {
                                    Text(
                                        text = if (existingLimit != null) "${existingLimit.dailyLimitMinutes}m" else "Limit",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (existingLimit != null) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }

                        if (!isLast) {
                            AppleHairlineDivider(startIndent = 48.dp)
                        }
                    }
                }

                item(key = "most_used_spacer") {
                    Spacer(modifier = Modifier.height(14.dp))
                    AppleHairlineDivider()
                    Spacer(modifier = Modifier.height(20.dp))
                }
            }

            // 5. Add Limit Picker (Spotlight Search + Open-Canvas App Rows)
            if (eligibleApps.isNotEmpty()) {
                item(key = "add_limit_header") {
                    AppleSettingsSectionLabel(text = "Set a Limit")
                    Spacer(modifier = Modifier.height(10.dp))
                    AppleSoftSearchField(
                        value = appSearch,
                        onValueChange = { appSearch = it },
                        placeholderText = "Search apps"
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                if (visibleApps.isEmpty()) {
                    item(key = "add_limit_empty") {
                        Text(
                            text = "No apps found. Try another search.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    }
                } else {
                    itemsIndexed(
                        items = visibleApps,
                        key = { _, app -> "quick_limit_${app.packageName}" }
                    ) { index, app ->
                        val existing = limitsByPkg[app.packageName]
                        val isLast = index == visibleApps.lastIndex

                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = ZuneshaTokens.RowMinHeight)
                                    .clickable {
                                        editingExistingLimit = existing
                                        editingLimitForApp = app.packageName to app.appName
                                    }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ZuneshaAppIcon(
                                    packageName = app.packageName,
                                    appName = app.appName,
                                    icon = app.icon,
                                    size = 36.dp,
                                    cornerRadius = 9.dp
                                )
                                Spacer(modifier = Modifier.width(ZuneshaTokens.SpaceSM))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = app.appName,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (app.appName in duplicateAppNames) {
                                        Text(
                                            text = app.packageName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Text(
                                    text = if (existing != null) "${existing.dailyLimitMinutes}m" else "Add",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            if (!isLast) {
                                AppleHairlineDivider(startIndent = 48.dp)
                            }
                        }
                    }
                }
            }
        }
    }

    // Contextual ModalBottomSheet: Edit / Add App Daily Limit
    editingLimitForApp?.let { (pkg, label) ->
        AppLimitEditorSheet(
            appName = label,
            existing = editingExistingLimit,
            onDismiss = {
                editingLimitForApp = null
                editingExistingLimit = null
            },
            onSave = { limitMin, remPct, emergMin, emergUses ->
                onSaveLimit(pkg, limitMin, remPct, emergMin, emergUses)
                editingLimitForApp = null
                editingExistingLimit = null
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AppLimitEditorSheet(
    appName: String,
    existing: AppDailyLimit?,
    onDismiss: () -> Unit,
    onSave: (limitMin: Int, reminderPct: Int, emergencyMin: Int, emergencyUses: Int) -> Unit
) {
    val ext = LocalZuneshaColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var limitInput by remember { mutableStateOf((existing?.dailyLimitMinutes ?: 30).toString()) }
    var reminderPct by remember { mutableIntStateOf(existing?.reminderPercent ?: 80) }
    var emergencyMin by remember { mutableStateOf((existing?.emergencyUnlockMinutes ?: 5).toString()) }
    var emergencyUses by remember { mutableStateOf((existing?.emergencyUsesPerDay ?: 1).toString()) }

    val validLimit = limitInput.toIntOrNull()?.takeIf { it in 1..1440 }
    val presets = listOf(15, 30, 45, 60, 90)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.Transparent,
        scrimColor = ext.sheetScrim,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = ZuneshaTokens.RadiusSheet, topEnd = ZuneshaTokens.RadiusSheet)
    ) {
        ZuneshaGlassSheetBody(tintColor = MaterialTheme.colorScheme.primary) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = ZuneshaTokens.SpaceXL)
                    .padding(top = 6.dp, bottom = ZuneshaTokens.SpaceXL),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
            Text(
                text = "Daily Limit · $appName",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // Quick duration presets
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(ZuneshaTokens.SpaceXS),
                verticalArrangement = Arrangement.spacedBy(ZuneshaTokens.SpaceXS)
            ) {
                presets.forEach { preset ->
                    val selected = limitInput == preset.toString()
                    Surface(
                        onClick = { limitInput = preset.toString() },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary else ext.groupedInsetSurface
                    ) {
                        Text(
                            text = "${preset}m",
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = limitInput,
                onValueChange = { s -> limitInput = s.filter { it.isDigit() } },
                label = { Text("Daily limit (minutes, 1–1440)") },
                isError = limitInput.isNotEmpty() && validLimit == null,
                supportingText = {
                    if (limitInput.isNotEmpty() && validLimit == null) {
                        Text("Enter a value between 1 and 1440 minutes")
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(ZuneshaTokens.RadiusMedium),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Reminder alert at $reminderPct%",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AppleSegmentedControl(
                    options = listOf(75, 80, 90).map { SegmentedOption(it, "$it%") },
                    selectedValue = reminderPct,
                    onSelect = { reminderPct = it }
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = emergencyMin,
                    onValueChange = { s -> emergencyMin = s.filter { it.isDigit() } },
                    label = { Text("Emergency (m)") },
                    singleLine = true,
                    shape = RoundedCornerShape(ZuneshaTokens.RadiusMedium),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = emergencyUses,
                    onValueChange = { s -> emergencyUses = s.filter { it.isDigit() } },
                    label = { Text("Passes / day") },
                    singleLine = true,
                    shape = RoundedCornerShape(ZuneshaTokens.RadiusMedium),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = "Emergency passes are automatically disabled whenever $appName is shielded by an active Focus Session.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Button(
                enabled = validLimit != null,
                onClick = {
                    onSave(
                        (validLimit ?: 30).coerceIn(1, 1440),
                        reminderPct,
                        (emergencyMin.toIntOrNull() ?: 5).coerceIn(1, 60),
                        (emergencyUses.toIntOrNull() ?: 1).coerceIn(0, 10)
                    )
                },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = ZuneshaTokens.PrimaryButtonHeight),
                    shape = RoundedCornerShape(ZuneshaTokens.RadiusButton),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                ) {
                    Text("Save Limit", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                }
            }
        }
    }
}

/**
 * Apple Clock / Sleep Routines-inspired Focus Schedules Screen.
 * Features huge tabular start times, 7-day visual dot strips, miniature guarded app previews,
 * status pills, and a 2-part ModalBottomSheet editor with sticky Save footer & preset controls.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FocusSchedulesScreen(
    uiState: BlockUiState,
    onRequestNotificationPermission: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onSaveSchedule: (
        id: String?,
        name: String,
        days: Set<Int>,
        hour: Int,
        minute: Int,
        durationMin: Int,
        breakMin: Int,
        cycles: Int,
        strictMode: Boolean,
        packages: Set<String>
    ) -> Unit,
    onToggleSchedule: (String, Boolean) -> Unit,
    onDeleteSchedule: (String) -> Unit,
    onStartPendingSchedule: (String) -> Unit,
    onSkipPendingSchedule: (String) -> Unit,
    modifier: Modifier = Modifier,
    bottomContentPadding: Dp = 0.dp
) {
    val ext = LocalZuneshaColors.current
    var showCreateSheet by remember { mutableStateOf(false) }
    var editingSchedule by remember { mutableStateOf<FocusSchedule?>(null) }
    val eligibleApps = remember(uiState.installedApps) { uiState.installedApps.filter { it.isEligible } }
    val appsByPkg = remember(uiState.installedApps) { uiState.installedApps.associateBy { it.packageName } }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = ZuneshaTokens.ContentMaxWidth)
                .fillMaxSize(),
            contentPadding = PaddingValues(
                start = ZuneshaTokens.ScreenHorizontalPadding,
                end = ZuneshaTokens.ScreenHorizontalPadding,
                top = ZuneshaTokens.SpaceXXS,
                bottom = ZuneshaTokens.SpaceXL + bottomContentPadding
            ),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            // 1. Editorial Header + Compact New Routine Pill
            item(key = "schedules_header") {
                AppleEditorialHeader(
                    title = "Routines",
                    kicker = "Focus Schedules",
                    trailing = {
                        Button(
                            onClick = {
                                editingSchedule = null
                                showCreateSheet = true
                            },
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                            modifier = Modifier
                                .heightIn(min = 42.dp)
                                .testTag("add_schedule_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(ZuneshaTokens.SpaceXXS))
                            Text("New", fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                )
                Spacer(modifier = Modifier.height(14.dp))
                AppleHairlineDivider()
            }

            // 2. Contextual Permission Notice (only visible if permissions are missing)
            if (!uiState.hasNotificationPermission || !uiState.canScheduleExactAlarms) {
                item(key = "schedules_permissions") {
                    Spacer(modifier = Modifier.height(14.dp))
                    AppleInsetListContainer {
                        Column(modifier = Modifier.padding(ZuneshaTokens.SpaceMD), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsActive,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(ZuneshaTokens.SpaceXS))
                                Text(
                                    text = "Reminder permissions recommended",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = "Allow notifications so Zunesha can prompt you when a scheduled routine begins.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(ZuneshaTokens.SpaceXS)) {
                                if (!uiState.hasNotificationPermission) {
                                    FilledTonalButton(
                                        onClick = onRequestNotificationPermission,
                                        shape = RoundedCornerShape(50),
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    ) {
                                        Text("Enable Notifications", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                if (!uiState.canScheduleExactAlarms) {
                                    FilledTonalButton(
                                        onClick = onOpenExactAlarmSettings,
                                        shape = RoundedCornerShape(50),
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = ext.softFill,
                                            contentColor = MaterialTheme.colorScheme.onSurface
                                        )
                                    ) {
                                        Text("Exact Alarms", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            // 3. Open-Canvas Hairline-Divided Routines List OR Minimalist Empty State
            if (uiState.focusSchedules.isEmpty()) {
                item(key = "schedules_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = ZuneshaTokens.SpaceLG, vertical = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Alarm,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(25.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "No focus routines yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(ZuneshaTokens.SpaceXXS))
                        Text(
                            text = "Schedule recurring focus blocks and get a gentle prompt when it's time to start.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(ZuneshaTokens.SpaceMD))
                        FilledTonalButton(
                            onClick = {
                                editingSchedule = null
                                showCreateSheet = true
                            },
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Create First Routine", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else {
                itemsIndexed(
                    items = uiState.focusSchedules,
                    key = { _, schedule -> schedule.id }
                ) { index, schedule ->
                    AppleClockScheduleCard(
                        schedule = schedule,
                        appsByPkg = appsByPkg,
                        isPending = uiState.pendingSchedulePrompt?.scheduleId == schedule.id,
                        isLast = index == uiState.focusSchedules.lastIndex,
                        onToggle = { enabled -> onToggleSchedule(schedule.id, enabled) },
                        onEdit = {
                            editingSchedule = schedule
                            showCreateSheet = true
                        },
                        onDelete = { onDeleteSchedule(schedule.id) },
                        onStartPending = { onStartPendingSchedule(schedule.id) },
                        onSkipPending = { onSkipPendingSchedule(schedule.id) }
                    )
                }
            }
        }
    }

    if (showCreateSheet) {
        ScheduleEditorSheet(
            existing = editingSchedule,
            eligibleApps = eligibleApps,
            defaultSelectedPackages = uiState.selectedPackages,
            onDismiss = { showCreateSheet = false },
            onSave = { name, days, hour, min, durMin, breakMin, cycles, strict, pkgs ->
                onSaveSchedule(editingSchedule?.id, name, days, hour, min, durMin, breakMin, cycles, strict, pkgs)
                showCreateSheet = false
            }
        )
    }
}

@Composable
private fun AppleClockScheduleCard(
    schedule: FocusSchedule,
    appsByPkg: Map<String, InstalledApp>,
    isPending: Boolean,
    isLast: Boolean,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onStartPending: () -> Unit,
    onSkipPending: () -> Unit
) {
    val ext = LocalZuneshaColors.current
    val timeText = String.format(Locale.US, "%02d:%02d", schedule.startHour, schedule.startMinute)
    val previewApps = remember(schedule.packages, appsByPkg) {
        schedule.packages.mapNotNull { appsByPkg[it] }.take(3)
    }
    val avatarBorderColor = if (isPending) ext.groupedInsetSurface else MaterialTheme.colorScheme.background

    Column(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (isPending) {
                        Modifier
                            .padding(vertical = 8.dp)
                            .clip(RoundedCornerShape(ZuneshaTokens.RadiusGroup))
                            .background(if (ext.isDark) ext.elevatedCardSurface else ext.groupedInsetSurface)
                            .padding(16.dp)
                    } else {
                        Modifier.padding(top = 18.dp, bottom = 10.dp)
                    }
                )
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .alpha(if (schedule.enabled || isPending) 1f else 0.65f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(ZuneshaTokens.SpaceXS)
                    ) {
                        Text(
                            text = timeText,
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontSize = 36.sp,
                                lineHeight = 40.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            fontWeight = FontWeight.SemiBold,
                            color = if (schedule.enabled) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        AppleStatusPill(
                            text = when {
                                isPending -> "Due now"
                                schedule.enabled -> "Active"
                                else -> "Paused"
                            },
                            containerColor = when {
                                isPending -> MaterialTheme.colorScheme.primaryContainer
                                schedule.enabled -> ext.successContainer
                                else -> ext.softFill
                            },
                            contentColor = when {
                                isPending -> MaterialTheme.colorScheme.onPrimaryContainer
                                schedule.enabled -> ext.onSuccessContainer
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(ZuneshaTokens.SpaceXXS))
                    Text(
                        text = schedule.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(ZuneshaTokens.SpaceXS))
                    AppleDayDotStrip(
                        selectedDays = schedule.daysOfWeek,
                        enabled = schedule.enabled || isPending
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(ZuneshaTokens.SpaceXS)
                    ) {
                        if (previewApps.isNotEmpty()) {
                            Box(
                                modifier = Modifier.width((22 + (previewApps.size - 1) * 13).dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                previewApps.forEachIndexed { idx, app ->
                                    val bmp = remember(app.packageName, app.icon) {
                                        app.icon?.toBitmap(64, 64)?.asImageBitmap()
                                    }
                                    Box(
                                        modifier = Modifier
                                            .offset(x = (idx * 13).dp)
                                            .size(22.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(ext.softFill)
                                            .border(1.2.dp, avatarBorderColor, RoundedCornerShape(6.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (bmp != null) {
                                            Image(
                                                bitmap = bmp,
                                                contentDescription = null,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        } else {
                                            Text(
                                                text = app.appName.take(1).uppercase(),
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Text(
                            text = "${schedule.durationMinutes}m focus" +
                                (if (schedule.breakMinutes > 0) " · ${schedule.breakMinutes}m break" else "") +
                                " · ${schedule.cycles}× · ${schedule.packages.size} ${if (schedule.packages.size == 1) "app" else "apps"}" +
                                (if (schedule.strictMode) " · Strict" else ""),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(ZuneshaTokens.SpaceSM))
                AppleSwitch(
                    checked = schedule.enabled,
                    onCheckedChange = onToggle,
                    modifier = Modifier.semantics { contentDescription = "Enable ${schedule.name}" }
                )
            }

            if (isPending) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(ZuneshaTokens.SpaceXS)) {
                    Button(
                        onClick = onStartPending,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(ZuneshaTokens.RadiusMedium),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                    ) {
                        Text("Start Now", fontWeight = FontWeight.SemiBold)
                    }
                    FilledTonalButton(
                        onClick = onSkipPending,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(ZuneshaTokens.RadiusMedium),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = ext.softFill,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Text("Skip Today", fontWeight = FontWeight.Medium)
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onEdit) {
                        Text("Edit", fontWeight = FontWeight.Medium)
                    }
                    TextButton(onClick = onDelete) {
                        Text("Delete", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }

        if (!isLast && !isPending) {
            AppleHairlineDivider()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ScheduleEditorSheet(
    existing: FocusSchedule?,
    eligibleApps: List<InstalledApp>,
    defaultSelectedPackages: Set<String>,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        days: Set<Int>,
        hour: Int,
        minute: Int,
        durationMin: Int,
        breakMin: Int,
        cycles: Int,
        strictMode: Boolean,
        packages: Set<String>
    ) -> Unit
) {
    val ext = LocalZuneshaColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(existing?.name ?: "Morning Focus") }
    var days by remember { mutableStateOf(existing?.daysOfWeek ?: setOf(1, 2, 3, 4, 5)) }
    var hourInput by remember { mutableStateOf((existing?.startHour ?: 9).toString()) }
    var minuteInput by remember { mutableStateOf((existing?.startMinute ?: 0).toString()) }
    var durationInput by remember { mutableStateOf((existing?.durationMinutes ?: 25).toString()) }
    var breakInput by remember { mutableStateOf((existing?.breakMinutes ?: 5).toString()) }
    var cyclesInput by remember { mutableStateOf((existing?.cycles ?: 1).toString()) }
    var strict by remember { mutableStateOf(existing?.strictMode ?: false) }
    var packages by remember { mutableStateOf(existing?.packages ?: defaultSelectedPackages) }
    var appSearch by remember { mutableStateOf("") }

    val visibleApps = remember(eligibleApps, appSearch) {
        eligibleApps.filter { it.appName.contains(appSearch.trim(), ignoreCase = true) }
    }
    val duplicateNames = remember(eligibleApps) {
        eligibleApps.groupingBy { it.appName }.eachCount().filterValues { it > 1 }.keys
    }
    val daySpecs = remember {
        listOf(
            Triple(1, "M", "Monday"),
            Triple(2, "T", "Tuesday"),
            Triple(3, "W", "Wednesday"),
            Triple(4, "T", "Thursday"),
            Triple(5, "F", "Friday"),
            Triple(6, "S", "Saturday"),
            Triple(7, "S", "Sunday")
        )
    }

    val parsedHour = hourInput.toIntOrNull()?.takeIf { it in 0..23 }
    val parsedMinute = minuteInput.toIntOrNull()?.takeIf { it in 0..59 }
    val previewTime = String.format(Locale.US, "%02d:%02d", parsedHour ?: 9, parsedMinute ?: 0)
    val canSave = packages.isNotEmpty() && days.isNotEmpty() && parsedHour != null && parsedMinute != null
    val validationHint = when {
        days.isEmpty() -> "Pick at least 1 repeat day"
        parsedHour == null || parsedMinute == null -> "Enter a valid start time (0–23h, 0–59m)"
        packages.isEmpty() -> "Select at least 1 app to block"
        else -> null
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.Transparent,
        scrimColor = ext.sheetScrim,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = ZuneshaTokens.RadiusSheet, topEnd = ZuneshaTokens.RadiusSheet)
    ) {
        ZuneshaGlassSheetBody(tintColor = MaterialTheme.colorScheme.primary) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPadding()
            ) {
            // Scrollable routine configuration form
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = ZuneshaTokens.SpaceXL),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (existing == null) "New Routine" else "Edit Routine",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = previewTime,
                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Routine name") },
                    singleLine = true,
                    shape = RoundedCornerShape(ZuneshaTokens.RadiusMedium),
                    modifier = Modifier.fillMaxWidth()
                )

                // Interactive circular 7-day selector with Weekdays / Every day shortcuts
                Column(verticalArrangement = Arrangement.spacedBy(ZuneshaTokens.SpaceXS)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "REPEAT DAYS",
                            style = MaterialTheme.typography.labelSmall,
                            letterSpacing = 0.8.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val isWeekdays = days == setOf(1, 2, 3, 4, 5)
                            val isEveryday = days.size == 7
                            Surface(
                                onClick = { days = setOf(1, 2, 3, 4, 5) },
                                shape = RoundedCornerShape(50),
                                color = if (isWeekdays) MaterialTheme.colorScheme.primaryContainer else ext.groupedInsetSurface
                            ) {
                                Text(
                                    text = "Weekdays",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isWeekdays) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                            Surface(
                                onClick = { days = setOf(1, 2, 3, 4, 5, 6, 7) },
                                shape = RoundedCornerShape(50),
                                color = if (isEveryday) MaterialTheme.colorScheme.primaryContainer else ext.groupedInsetSurface
                            ) {
                                Text(
                                    text = "Every day",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isEveryday) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = ZuneshaTokens.MinTouchTarget),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        daySpecs.forEach { (isoDay, letter, fullName) ->
                            val active = days.contains(isoDay)
                            Surface(
                                onClick = {
                                    days = if (active) days - isoDay else days + isoDay
                                },
                                shape = CircleShape,
                                color = if (active) MaterialTheme.colorScheme.primary else ext.groupedInsetSurface,
                                modifier = Modifier
                                    .size(40.dp)
                                    .semantics {
                                        contentDescription = if (active) "$fullName, selected" else "$fullName, not selected"
                                        selected = active
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = letter,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                // Start Time Presets + Editable Hour/Min fields
                Column(verticalArrangement = Arrangement.spacedBy(ZuneshaTokens.SpaceXS)) {
                    Text(
                        text = "START TIME",
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 0.8.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(ZuneshaTokens.SpaceXS),
                        verticalArrangement = Arrangement.spacedBy(ZuneshaTokens.SpaceXS)
                    ) {
                        listOf(
                            Triple(7, 30, "07:30"),
                            Triple(9, 0, "09:00"),
                            Triple(13, 0, "13:00"),
                            Triple(19, 0, "19:00"),
                            Triple(21, 0, "21:00")
                        ).forEach { (h, m, label) ->
                            val isSelected = parsedHour == h && parsedMinute == m
                            Surface(
                                onClick = {
                                    hourInput = h.toString()
                                    minuteInput = m.toString()
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.primary else ext.groupedInsetSurface
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = hourInput,
                            onValueChange = { s -> hourInput = s.filter { it.isDigit() }.take(2) },
                            label = { Text("Hour (0–23)") },
                            isError = hourInput.isNotEmpty() && parsedHour == null,
                            singleLine = true,
                            shape = RoundedCornerShape(ZuneshaTokens.RadiusMedium),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = minuteInput,
                            onValueChange = { s -> minuteInput = s.filter { it.isDigit() }.take(2) },
                            label = { Text("Min (0–59)") },
                            isError = minuteInput.isNotEmpty() && parsedMinute == null,
                            singleLine = true,
                            shape = RoundedCornerShape(ZuneshaTokens.RadiusMedium),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Focus duration presets + editable Focus / Break / Rounds
                Column(verticalArrangement = Arrangement.spacedBy(ZuneshaTokens.SpaceXS)) {
                    Text(
                        text = "SESSION LENGTH",
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 0.8.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(ZuneshaTokens.SpaceXS),
                        verticalArrangement = Arrangement.spacedBy(ZuneshaTokens.SpaceXS)
                    ) {
                        listOf(15, 25, 45, 60, 90).forEach { mins ->
                            val isSelected = durationInput == mins.toString()
                            Surface(
                                onClick = { durationInput = mins.toString() },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.primary else ext.groupedInsetSurface
                            ) {
                                Text(
                                    text = "${mins}m",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(ZuneshaTokens.SpaceXS)) {
                        OutlinedTextField(
                            value = durationInput,
                            onValueChange = { s -> durationInput = s.filter { it.isDigit() }.take(3) },
                            label = { Text("Focus (m)") },
                            singleLine = true,
                            shape = RoundedCornerShape(ZuneshaTokens.RadiusMedium),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = breakInput,
                            onValueChange = { s -> breakInput = s.filter { it.isDigit() }.take(2) },
                            label = { Text("Break (m)") },
                            singleLine = true,
                            shape = RoundedCornerShape(ZuneshaTokens.RadiusMedium),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = cyclesInput,
                            onValueChange = { s -> cyclesInput = s.filter { it.isDigit() }.take(1) },
                            label = { Text("Rounds") },
                            singleLine = true,
                            shape = RoundedCornerShape(ZuneshaTokens.RadiusMedium),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Strict Mode", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "Prevent early cancellation while active",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    AppleSwitch(
                        checked = strict,
                        onCheckedChange = { strict = it },
                        checkedTrackColor = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { contentDescription = "Strict Mode" }
                    )
                }

                AppleHairlineDivider()

                Text(
                    text = "APPS TO BLOCK (${packages.size} SELECTED)",
                    style = MaterialTheme.typography.labelSmall,
                    letterSpacing = 0.8.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                AppleSoftSearchField(
                    value = appSearch,
                    onValueChange = { appSearch = it },
                    placeholderText = "Search apps"
                )

                if (visibleApps.isEmpty()) {
                    Text(
                        text = "No apps found. Try another search.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(ext.groupedInsetSurface)
                    ) {
                        visibleApps.forEachIndexed { idx, app ->
                            val isChecked = packages.contains(app.packageName)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .clickable(role = Role.Checkbox) {
                                        packages = if (isChecked) packages - app.packageName else packages + app.packageName
                                    }
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ZuneshaAppIcon(
                                    packageName = app.packageName,
                                    appName = app.appName,
                                    icon = app.icon,
                                    size = 32.dp,
                                    cornerRadius = 8.dp
                                )
                                Spacer(modifier = Modifier.width(ZuneshaTokens.SpaceSM))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = app.appName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (app.appName in duplicateNames) {
                                        Text(
                                            text = app.packageName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(ZuneshaTokens.SpaceXS))
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(if (isChecked) MaterialTheme.colorScheme.primary else ext.softFill)
                                        .semantics { contentDescription = "Block ${app.appName}" },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isChecked) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                            if (idx < visibleApps.lastIndex) {
                                AppleHairlineDivider(startIndent = 58.dp)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(ZuneshaTokens.SpaceXS))
            }

            // Sticky pinned bottom Save footer (always visible above keyboard & system bar)
            AppleHairlineDivider()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Transparent)
                    .padding(horizontal = ZuneshaTokens.SpaceXL, vertical = ZuneshaTokens.SpaceMD),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (validationHint != null) {
                    Text(
                        text = validationHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Button(
                    enabled = canSave,
                    onClick = {
                        onSave(
                            name,
                            days,
                            (parsedHour ?: 9).coerceIn(0, 23),
                            (parsedMinute ?: 0).coerceIn(0, 59),
                            (durationInput.toIntOrNull() ?: 25).coerceIn(1, 360),
                            (breakInput.toIntOrNull() ?: 0).coerceIn(0, 60),
                            (cyclesInput.toIntOrNull() ?: 1).coerceIn(1, 8),
                            strict,
                            packages
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = ZuneshaTokens.PrimaryButtonHeight),
                    shape = RoundedCornerShape(ZuneshaTokens.RadiusButton),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                ) {
                    Text("Save Routine", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                }
            }
            }
        }
    }
}
