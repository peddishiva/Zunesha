package com.example.appblock.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.example.appblock.model.AppDailyLimit
import com.example.appblock.model.FocusSchedule
import com.example.appblock.model.InstalledApp
import com.example.appblock.model.PendingSchedulePrompt

@Composable
fun PendingSchedulePromptBanner(
    prompt: PendingSchedulePrompt,
    onStartNow: () -> Unit,
    onSkip: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("pending_schedule_banner"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Alarm, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Scheduled Focus Ready: ${prompt.scheduleName}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${prompt.durationMinutes} min • ${prompt.packages.size} app(s) • ${if (prompt.strictMode) "Strict Mode" else "Standard Mode"}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onStartNow, modifier = Modifier.weight(1f)) {
                    Text("Start Focus")
                }
                OutlinedButton(onClick = onSkip, modifier = Modifier.weight(1f)) {
                    Text("Skip")
                }
            }
        }
    }
}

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
    val dashboard = uiState.screenTimeDashboard
    var editingLimitForApp by remember { mutableStateOf<Pair<String, String>?>(null) }
    var editingExistingLimit by remember { mutableStateOf<AppDailyLimit?>(null) }
    var appSearch by remember { mutableStateOf("") }

    val eligibleApps = remember(uiState.installedApps) {
        uiState.installedApps.filter { it.isEligible }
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

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 16.dp,
            bottom = 16.dp + bottomContentPadding
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Make time for what matters", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(
                    "See your screen time and set limits that work for you.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        // Explicit Usage Access Explanation & Status Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("usage_access_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "See your screen time",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (dashboard.hasUsageAccess) "Enabled" else "Not enabled",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (dashboard.hasUsageAccess) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                        )
                    }
                    Text(
                        text = "Zunesha reads when apps enter and leave the foreground to show screen time and enforce daily limits. Usage data stays on this device and is not uploaded.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = onRequestUsageAccess,
                        modifier = Modifier.testTag("grant_usage_access_button")
                    ) {
                        Text(if (dashboard.hasUsageAccess) "Manage access" else "Enable usage access")
                    }
                }
            }
        }

        // Dashboard Total + Accuracy Note
        if (dashboard.hasUsageAccess) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = "Today's screen time",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = formatDurationShort(dashboard.totalScreenTimeMillis),
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Screen time is approximate and may differ from your device's Digital Wellbeing totals, especially with multiple windows or background restrictions.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Configured Per-App Daily Limits
        item {
            Text(
                text = "Your app limits (${uiState.appDailyLimits.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (uiState.appDailyLimits.isEmpty()) {
            item {
                Text(
                    text = "No limits yet. Choose an app below to set a daily limit.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(uiState.appDailyLimits, key = { "limit_${it.packageName}" }) { limit ->
                val usedMs = usageByPkg[limit.packageName]?.totalForegroundMillis ?: 0L
                val usedMin = (usedMs / 60_000L).toInt()
                val blockedBySession = uiState.session.isPackageBlocked(limit.packageName)
                val fraction = (usedMs.toFloat() / limit.limitMillis.toFloat()).coerceIn(0f, 1f)

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(limit.appName, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "$usedMin / ${limit.dailyLimitMinutes} min used • Reminder at ${limit.reminderPercent}%",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row {
                                IconButton(onClick = {
                                    editingExistingLimit = limit
                                    editingLimitForApp = limit.packageName to limit.appName
                                }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit limit")
                                }
                                IconButton(onClick = { onRemoveLimit(limit.packageName) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Remove limit")
                                }
                            }
                        }

                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = if (usedMs >= limit.limitMillis) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )

                        if (blockedBySession) {
                            Text(
                                text = "Active Focus Session takes priority — Emergency access is unavailable until Focus ends.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        } else if (!dashboard.hasUsageAccess) {
                            Text(
                                text = "Paused while Usage Access permission is disabled.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        } else if (usedMs >= limit.limitMillis && limit.remainingEmergencyUses() > 0) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Emergency passes left today: ${limit.remainingEmergencyUses()}/${limit.emergencyUsesPerDay} (+${limit.emergencyUnlockMinutes}m)",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { onUseEmergencyAccess(limit.packageName) }) {
                                    Text("Use +${limit.emergencyUnlockMinutes}m")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Per-App Usage Breakdown + Eligible Apps to Limit
        item {
            Text(
                text = "Time spent today",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (!dashboard.hasUsageAccess || dashboard.missingDataReason != null) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = dashboard.missingDataReason ?: "No usage data available yet.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(dashboard.appUsages, key = { "usage_${it.packageName}" }) { usage ->
                val existingLimit = limitsByPkg[usage.packageName]
                val isEligible = eligibleApps.any { it.packageName == usage.packageName }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(usage.appName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = formatDurationShort(usage.totalForegroundMillis),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (isEligible) {
                            OutlinedButton(onClick = {
                                editingExistingLimit = existingLimit
                                editingLimitForApp = usage.packageName to usage.appName
                            }) {
                                Text(if (existingLimit != null) "Limit (${existingLimit.dailyLimitMinutes}m)" else "Set Limit")
                            }
                        }
                    }
                }
            }
        }

        if (eligibleApps.isNotEmpty()) {
            item {
                Text(
                    text = "Choose an app to limit",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            item {
                OutlinedTextField(
                    value = appSearch,
                    onValueChange = { appSearch = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Search apps") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (appSearch.isNotEmpty()) IconButton(onClick = { appSearch = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear search")
                        }
                    }
                )
            }
            if (visibleApps.isEmpty()) {
                item {
                    Text("No apps found. Try another search.", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(visibleApps, key = { "quick_limit_${it.packageName}" }) { app ->
                val existing = limitsByPkg[app.packageName]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val icon = remember(app.icon) { app.icon?.toBitmap(96, 96)?.asImageBitmap() }
                    if (icon != null) {
                        Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)))
                    } else {
                        Icon(Icons.Default.Apps, contentDescription = null, modifier = Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(app.appName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (app.appName in duplicateAppNames) {
                            Text(app.packageName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    TextButton(onClick = {
                        editingExistingLimit = existing
                        editingLimitForApp = app.packageName to app.appName
                    }) {
                        Text(if (existing != null) "Edit (${existing.dailyLimitMinutes}m)" else "Add Limit")
                    }
                }
            }
        }
    }

    editingLimitForApp?.let { (pkg, label) ->
        AppLimitEditorDialog(
            packageName = pkg,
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

@Composable
private fun AppLimitEditorDialog(
    packageName: String,
    appName: String,
    existing: AppDailyLimit?,
    onDismiss: () -> Unit,
    onSave: (limitMin: Int, reminderPct: Int, emergencyMin: Int, emergencyUses: Int) -> Unit
) {
    var limitInput by remember { mutableStateOf((existing?.dailyLimitMinutes ?: 30).toString()) }
    var reminderPct by remember { mutableStateOf(existing?.reminderPercent ?: 80) }
    var emergencyMin by remember { mutableStateOf((existing?.emergencyUnlockMinutes ?: 5).toString()) }
    var emergencyUses by remember { mutableStateOf((existing?.emergencyUsesPerDay ?: 1).toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Daily Limit: $appName") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = limitInput,
                    onValueChange = { s -> limitInput = s.filter { it.isDigit() } },
                    label = { Text("Daily limit (minutes)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Reminder threshold: $reminderPct%", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(75, 80, 90).forEach { pct ->
                        FilterChip(
                            selected = reminderPct == pct,
                            onClick = { reminderPct = pct },
                            label = { Text("$pct%") }
                        )
                    }
                }
                OutlinedTextField(
                    value = emergencyMin,
                    onValueChange = { s -> emergencyMin = s.filter { it.isDigit() } },
                    label = { Text("Emergency pass length (min)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = emergencyUses,
                    onValueChange = { s -> emergencyUses = s.filter { it.isDigit() } },
                    label = { Text("Emergency passes per day (0 = none)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Emergency access is automatically disabled if $appName is blocked by an active Focus Session.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    (limitInput.toIntOrNull() ?: 30).coerceIn(1, 1440),
                    reminderPct,
                    (emergencyMin.toIntOrNull() ?: 5).coerceIn(1, 60),
                    (emergencyUses.toIntOrNull() ?: 1).coerceIn(0, 10)
                )
            }) {
                Text("Save Limit")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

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
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingSchedule by remember { mutableStateOf<FocusSchedule?>(null) }
    val eligibleApps = remember(uiState.installedApps) { uiState.installedApps.filter { it.isEligible } }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 16.dp,
            bottom = 16.dp + bottomContentPadding
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Make room for focus", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Set a routine and get a reminder when it is time to begin.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Plan your focus time",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "When it's time to focus, Zunesha sends a notification so you can start or skip the session. An active Strict Mode session won't be interrupted.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!uiState.hasNotificationPermission) {
                        OutlinedButton(onClick = onRequestNotificationPermission) {
                            Text("Enable Notification Prompts")
                        }
                    }
                    if (!uiState.canScheduleExactAlarms) {
                        OutlinedButton(onClick = onOpenExactAlarmSettings) {
                            Text("Allow Exact Alarms (Optional)")
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Your schedules (${uiState.focusSchedules.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        editingSchedule = null
                        showCreateDialog = true
                    },
                    modifier = Modifier.testTag("add_schedule_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("New schedule", maxLines = 1)
                }
            }
        }

        if (uiState.focusSchedules.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                ) {
                    Text(
                        text = "No schedules yet. Choose days and a time to get a focus reminder.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(uiState.focusSchedules, key = { it.id }) { schedule ->
                ScheduleCard(
                    schedule = schedule,
                    isPending = uiState.pendingSchedulePrompt?.scheduleId == schedule.id,
                    onToggle = { enabled -> onToggleSchedule(schedule.id, enabled) },
                    onEdit = {
                        editingSchedule = schedule
                        showCreateDialog = true
                    },
                    onDelete = { onDeleteSchedule(schedule.id) },
                    onStartPending = { onStartPendingSchedule(schedule.id) },
                    onSkipPending = { onSkipPendingSchedule(schedule.id) }
                )
            }
        }
    }

    if (showCreateDialog) {
        ScheduleEditorDialog(
            existing = editingSchedule,
            eligibleApps = eligibleApps,
            defaultSelectedPackages = uiState.selectedPackages,
            onDismiss = { showCreateDialog = false },
            onSave = { name, days, hour, min, durMin, breakMin, cycles, strict, pkgs ->
                onSaveSchedule(editingSchedule?.id, name, days, hour, min, durMin, breakMin, cycles, strict, pkgs)
                showCreateDialog = false
            }
        )
    }
}

@Composable
private fun ScheduleCard(
    schedule: FocusSchedule,
    isPending: Boolean,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onStartPending: () -> Unit,
    onSkipPending: () -> Unit
) {
    val dayNames = mapOf(1 to "Mon", 2 to "Tue", 3 to "Wed", 4 to "Thu", 5 to "Fri", 6 to "Sat", 7 to "Sun")
    val daysSummary = schedule.daysOfWeek.sorted().mapNotNull { dayNames[it] }.joinToString(", ")
    val timeText = String.format("%02d:%02d", schedule.startHour, schedule.startMinute)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(schedule.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = "$timeText • $daysSummary",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${schedule.durationMinutes} min focus${if (schedule.breakMinutes > 0) " · ${schedule.breakMinutes} min break" else ""} · ${schedule.cycles} ${if (schedule.cycles == 1) "round" else "rounds"} · ${schedule.packages.size} ${if (schedule.packages.size == 1) "app" else "apps"}${if (schedule.strictMode) " · Strict" else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = schedule.enabled,
                    onCheckedChange = onToggle,
                    modifier = Modifier.semantics { contentDescription = "Enable ${schedule.name}" }
                )
            }

            if (isPending) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onStartPending, modifier = Modifier.weight(1f)) {
                        Text("Start Now")
                    }
                    OutlinedButton(onClick = onSkipPending, modifier = Modifier.weight(1f)) {
                        Text("Skip Today")
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = onEdit) { Text("Edit") }
                    TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScheduleEditorDialog(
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

    val dayLabels = listOf(1 to "Mon", 2 to "Tue", 3 to "Wed", 4 to "Thu", 5 to "Fri", 6 to "Sat", 7 to "Sun")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "New Focus Schedule" else "Edit Schedule") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Schedule name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Days", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    dayLabels.forEach { (isoDay, shortLabel) ->
                        FilterChip(
                            selected = days.contains(isoDay),
                            onClick = {
                                days = if (days.contains(isoDay)) days - isoDay else days + isoDay
                            },
                            label = { Text(shortLabel) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = hourInput,
                        onValueChange = { s -> hourInput = s.filter { it.isDigit() } },
                        label = { Text("Hour (0-23)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minuteInput,
                        onValueChange = { s -> minuteInput = s.filter { it.isDigit() } },
                        label = { Text("Min (0-59)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = durationInput,
                        onValueChange = { s -> durationInput = s.filter { it.isDigit() } },
                        label = { Text("Focus (m)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = breakInput,
                        onValueChange = { s -> breakInput = s.filter { it.isDigit() } },
                        label = { Text("Break (m)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = cyclesInput,
                        onValueChange = { s -> cyclesInput = s.filter { it.isDigit() } },
                        label = { Text("Cycles") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Strict Mode")
                    Switch(
                        checked = strict,
                        onCheckedChange = { strict = it },
                        modifier = Modifier.semantics { contentDescription = "Strict Mode" }
                    )
                }
                Text("Apps to block (${packages.size} selected)", style = MaterialTheme.typography.labelMedium)
                OutlinedTextField(
                    value = appSearch,
                    onValueChange = { appSearch = it },
                    label = { Text("Search apps") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (visibleApps.isEmpty()) {
                    Text("No apps found. Try another search.", style = MaterialTheme.typography.bodySmall)
                }
                visibleApps.forEach { app ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(app.appName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (app.appName in duplicateNames) {
                                Text(app.packageName, style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Checkbox(
                            checked = packages.contains(app.packageName),
                            modifier = Modifier.semantics { contentDescription = "Block ${app.appName}" },
                            onCheckedChange = { checked ->
                                packages = if (checked) packages + app.packageName else packages - app.packageName
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = packages.isNotEmpty() && days.isNotEmpty(),
                onClick = {
                    onSave(
                        name,
                        days,
                        (hourInput.toIntOrNull() ?: 9).coerceIn(0, 23),
                        (minuteInput.toIntOrNull() ?: 0).coerceIn(0, 59),
                        (durationInput.toIntOrNull() ?: 25).coerceIn(1, 360),
                        (breakInput.toIntOrNull() ?: 0).coerceIn(0, 60),
                        (cyclesInput.toIntOrNull() ?: 1).coerceIn(1, 8),
                        strict,
                        packages
                    )
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
