package com.example.appblock.ui

import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.appblock.model.InstalledApp
import com.example.appblock.model.SessionMode
import com.example.appblock.model.SessionPhase
import com.example.appblock.service.AccessibilityServiceHelper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppBlockApp(
    viewModel: BlockViewModel,
    modifier: Modifier = Modifier,
    onRequestNotificationPermission: (() -> Unit)? = null
) {
    val uiState by viewModel.uiState.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    // Automatically refresh protection statuses whenever returning from Android Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val showBottomBar = uiState.isInitialSetupCompleted &&
        uiState.isSetupReady &&
        uiState.currentScreen in setOf(
            AppScreen.SELECT_APPS,
            AppScreen.SESSION_SETUP,
            AppScreen.HISTORY,
            AppScreen.SCREEN_TIME,
            AppScreen.SCHEDULES
        )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when (uiState.currentScreen) {
                                AppScreen.SETUP -> "Zunesha Setup"
                                AppScreen.HISTORY -> "History & Goals"
                                AppScreen.SCREEN_TIME -> "Screen Time & Limits"
                                AppScreen.SCHEDULES -> "Focus Schedules"
                                else -> "Zunesha"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.refreshState() },
                        modifier = Modifier.testTag("refresh_status_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh State")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    NavigationBarItem(
                        selected = uiState.currentScreen == AppScreen.SELECT_APPS || uiState.currentScreen == AppScreen.SESSION_SETUP,
                        onClick = { viewModel.navigateTo(AppScreen.SELECT_APPS) },
                        icon = { Icon(Icons.Default.Shield, contentDescription = null) },
                        label = { Text("Focus", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                    NavigationBarItem(
                        selected = uiState.currentScreen == AppScreen.HISTORY,
                        onClick = { viewModel.navigateTo(AppScreen.HISTORY) },
                        icon = { Icon(Icons.Default.History, contentDescription = null) },
                        label = { Text("History", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                    NavigationBarItem(
                        selected = uiState.currentScreen == AppScreen.SCREEN_TIME,
                        onClick = { viewModel.navigateTo(AppScreen.SCREEN_TIME) },
                        icon = { Icon(Icons.Default.QueryStats, contentDescription = null) },
                        label = { Text("Limits", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                    NavigationBarItem(
                        selected = uiState.currentScreen == AppScreen.SCHEDULES,
                        onClick = { viewModel.navigateTo(AppScreen.SCHEDULES) },
                        icon = { Icon(Icons.Default.Alarm, contentDescription = null) },
                        label = { Text("Schedules", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val context = LocalContext.current
            val prompt = uiState.pendingSchedulePrompt
            if (prompt != null &&
                uiState.currentScreen !in setOf(AppScreen.SETUP, AppScreen.ACTIVE_SESSION, AppScreen.SESSION_COMPLETE)
            ) {
                PendingSchedulePromptBanner(
                    prompt = prompt,
                    onStartNow = { viewModel.startPendingSchedule(prompt.scheduleId) },
                    onSkip = { viewModel.skipPendingSchedule(prompt.scheduleId) }
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (uiState.currentScreen) {
                    AppScreen.SETUP -> CompleteSetupScreen(
                        uiState = uiState,
                        onCompleteSetup = { viewModel.completeInitialSetup() },
                        onOpenAccessibility = {
                            try {
                                context.startActivity(viewModel.getAccessibilitySettingsIntent())
                            } catch (e: Exception) {
                                // Fallback
                            }
                        },
                        onOpenOverlay = {
                            try {
                                context.startActivity(viewModel.getOverlayPermissionIntent())
                            } catch (e: Exception) {
                                // Fallback
                            }
                        },
                        onConfigureBattery = {
                            viewModel.onConfigureBatteryProtection()
                            try {
                                context.startActivity(viewModel.getBatteryOptimizationSettingsIntent())
                            } catch (e: Exception) {
                                // Fallback
                            }
                        }
                    )
                    AppScreen.SELECT_APPS -> SelectAppsScreen(
                        uiState = uiState,
                        onSearchChange = { viewModel.setSearchQuery(it) },
                        onTogglePackage = { viewModel.togglePackageSelection(it) },
                        onClearSelection = { viewModel.clearSelection() },
                        onConfigureSession = { viewModel.navigateTo(AppScreen.SESSION_SETUP) }
                    )
                    AppScreen.SESSION_SETUP -> SessionSetupScreen(
                        uiState = uiState,
                        onDurationSelect = { viewModel.setDurationSeconds(it) },
                        onToggleStrictMode = { viewModel.toggleStrictMode(it) },
                        onStartSession = { viewModel.startFocusSession() },
                        onBackToApps = { viewModel.navigateTo(AppScreen.SELECT_APPS) },
                        onGrantOverlayPermission = {
                            try {
                                context.startActivity(viewModel.getOverlayPermissionIntent())
                            } catch (e: Exception) {
                                // ignore
                            }
                        },
                        onDismissOverlayPrompt = { viewModel.dismissOverlayPermissionPrompt() },
                        onModeSelect = { viewModel.setSessionMode(it) },
                        onBreakSelect = { viewModel.setBreakSeconds(it) },
                        onCyclesSelect = { viewModel.setCycles(it) },
                        onSessionNameChange = { viewModel.setSessionNameDraft(it) },
                        onNoteChange = { viewModel.setSessionNoteDraft(it) },
                        onToggleTag = { viewModel.toggleSessionTagDraft(it) }
                    )
                    AppScreen.ACTIVE_SESSION -> ActiveSessionScreen(
                        uiState = uiState,
                        onCancelSession = { viewModel.cancelFocusSession() },
                        onTogglePause = { viewModel.togglePauseSession() },
                        onTakeBreak = { viewModel.takeBreakNow() },
                        onSkipBreak = { viewModel.skipBreak() },
                        onFinishStopwatch = { viewModel.finishStopwatchSession() },
                        onRestoreOverlayPermission = {
                            try {
                                context.startActivity(viewModel.getOverlayPermissionIntent())
                            } catch (e: Exception) {
                                // ignore
                            }
                        }
                    )
                    AppScreen.SESSION_COMPLETE -> SessionCompleteSummaryScreen(
                        uiState = uiState,
                        onStartAnother = { viewModel.acknowledgeCompletion() },
                        onUpdateNotesAndTags = { entryId, note, tags ->
                            viewModel.updateCompletedSessionNotesAndTags(entryId, note, tags)
                        },
                        onViewHistory = {
                            viewModel.acknowledgeCompletion()
                            viewModel.navigateTo(AppScreen.HISTORY)
                        }
                    )
                    AppScreen.HISTORY -> HistoryAndGoalsScreen(
                        uiState = uiState,
                        onSaveDailyGoalMinutes = { viewModel.saveDailyGoalMinutes(it) },
                        onUpdateNotesAndTags = { id, note, tags ->
                            viewModel.updateCompletedSessionNotesAndTags(id, note, tags)
                        },
                        onClearHistory = { viewModel.clearSessionHistory() }
                    )
                    AppScreen.SCREEN_TIME -> ScreenTimeAndLimitsScreen(
                        uiState = uiState,
                        onRequestUsageAccess = {
                            try {
                                context.startActivity(viewModel.getUsageAccessIntent())
                            } catch (_: Exception) {
                                try {
                                    context.startActivity(viewModel.getUsageAccessFallbackIntent())
                                } catch (_: Exception) {
                                    // ignore
                                }
                            }
                        },
                        onSaveLimit = { pkg, min, remPct, emergMin, emergUses ->
                            viewModel.saveAppDailyLimit(pkg, min, remPct, emergMin, emergUses)
                        },
                        onRemoveLimit = { viewModel.removeAppDailyLimit(it) },
                        onUseEmergencyAccess = { viewModel.grantEmergencyAccess(it) }
                    )
                    AppScreen.SCHEDULES -> FocusSchedulesScreen(
                        uiState = uiState,
                        onRequestNotificationPermission = {
                            if (onRequestNotificationPermission != null) {
                                onRequestNotificationPermission()
                            } else {
                                try {
                                    context.startActivity(viewModel.getNotificationSettingsIntent())
                                } catch (_: Exception) {
                                    // ignore
                                }
                            }
                        },
                        onOpenExactAlarmSettings = {
                            viewModel.getExactAlarmSettingsIntent()?.let { intent ->
                                try {
                                    context.startActivity(intent)
                                } catch (_: Exception) {
                                    // ignore
                                }
                            }
                        },
                        onSaveSchedule = { id, name, days, hr, min, dur, brk, cyc, strict, pkgs ->
                            viewModel.saveSchedule(id, name, days, hr, min, dur, brk, cyc, strict, pkgs)
                        },
                        onToggleSchedule = { id, enabled -> viewModel.toggleScheduleEnabled(id, enabled) },
                        onDeleteSchedule = { viewModel.deleteSchedule(it) },
                        onStartPendingSchedule = { viewModel.startPendingSchedule(it) },
                        onSkipPendingSchedule = { viewModel.skipPendingSchedule(it) }
                    )
                }

                // Error notification banner
                uiState.errorMessage?.let { error ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                            .align(Alignment.BottomCenter),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Warning,
                                contentDescription = "Error",
                                tint = MaterialTheme.colorScheme.error
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = error,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            TextButton(
                                onClick = { viewModel.dismissError() }
                            ) {
                                Text("Dismiss", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ====================================================================
// SCREEN 1: Complete Zunesha Setup (First-Launch & Protection Checklist)
// ====================================================================
@Composable
fun CompleteSetupScreen(
    uiState: BlockUiState,
    onCompleteSetup: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onOpenOverlay: () -> Unit,
    onConfigureBattery: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Header Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
            ) {
                Text(
                    text = "Complete Zunesha Setup",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Complete these protection steps to make Zunesha work reliably.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 2. Protection Revocation Warning (if applicable)
        if (uiState.isProtectionRevokedWarning) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                    ),
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Warning",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Action Required: Protection Revoked",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = uiState.errorMessage
                                    ?: "A required protection was revoked in system settings. Re-enable it to restore application blocking.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        }

        // 3. Setup Progress Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${uiState.requiredProtectionsCompleted} of ${uiState.totalRequiredProtections} required protections enabled",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (uiState.isSetupReady) Color(0xFF2E7D32) else MaterialTheme.colorScheme.primary
                        )
                        if (uiState.isSetupReady) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = Color(0xFF2E7D32),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Ready",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF2E7D32)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { uiState.requiredProtectionsCompleted / uiState.totalRequiredProtections.toFloat() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = if (uiState.isSetupReady) Color(0xFF2E7D32) else MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }
        }

        // 4. Protection Card 1: Accessibility Service (Required)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (uiState.isAccessibilityEnabled) Color(0xFFF1F8E9) else MaterialTheme.colorScheme.surface
                ),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.AccessibilityNew,
                                contentDescription = null,
                                tint = if (uiState.isAccessibilityEnabled) Color(0xFF2E7D32) else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Accessibility Service",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "Required",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Identify active apps and windows in real time to enforce focus blocks accurately.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (uiState.isAccessibilityEnabled) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Enabled",
                                    tint = Color(0xFF2E7D32),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "✓ Accessibility enabled",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1B5E20)
                                )
                            }
                        } else {
                            Text(
                                text = "Not enabled",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFC62828)
                            )
                            Button(
                                onClick = onOpenAccessibility,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.testTag("enable_accessibility_button")
                            ) {
                                Text("Enable")
                            }
                        }
                    }
                }
            }
        }

        // 5. Protection Card 2: Display Over Other Apps (Required)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (uiState.isOverlayPermissionGranted) Color(0xFFF1F8E9) else MaterialTheme.colorScheme.surface
                ),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Layers,
                                contentDescription = null,
                                tint = if (uiState.isOverlayPermissionGranted) Color(0xFF2E7D32) else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Display over other apps",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "Required",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Zunesha uses this permission to place a blocking layer over selected apps, including split-screen and floating-window modes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (uiState.isOverlayPermissionGranted) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Enabled",
                                    tint = Color(0xFF2E7D32),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "✓ Display over other apps enabled",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1B5E20)
                                )
                            }
                        } else {
                            Text(
                                text = "Not enabled",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFC62828)
                            )
                            Button(
                                onClick = onOpenOverlay,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.testTag("enable_overlay_button")
                            ) {
                                Text("Enable")
                            }
                        }
                    }
                }
            }
        }

        // 6. Protection Card 3: Background Protection (Recommended, separate from required readiness)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (uiState.isBatteryOptimizationIgnored) Color(0xFFF1F8E9) else MaterialTheme.colorScheme.surface
                ),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Bolt,
                                contentDescription = null,
                                tint = if (uiState.isBatteryOptimizationIgnored) Color(0xFF2E7D32) else MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Background protection",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Text(
                                text = "Recommended",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Some Android manufacturers may restrict background activity. Allow Zunesha to run without battery restrictions so focus sessions and blocking remain reliable.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        when {
                            uiState.isBatteryOptimizationIgnored -> {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Unrestricted",
                                        tint = Color(0xFF2E7D32),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "✓ Battery exemption active",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF1B5E20)
                                    )
                                }
                                OutlinedButton(
                                    onClick = onConfigureBattery,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.testTag("configure_battery_button")
                                ) {
                                    Text("Manage")
                                }
                            }
                            uiState.isBatterySettingsReviewed -> {
                                Text(
                                    text = "Settings opened — exemption not active",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                OutlinedButton(
                                    onClick = onConfigureBattery,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.testTag("configure_battery_button")
                                ) {
                                    Text("Reconfigure")
                                }
                            }
                            else -> {
                                Text(
                                    text = "Optional (optimization active)",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                OutlinedButton(
                                    onClick = onConfigureBattery,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.testTag("configure_battery_button")
                                ) {
                                    Text("Configure")
                                }
                            }
                        }
                    }
                }
            }
        }

        // 7. Protection Card 4: Uninstall Guard (Automatic during Strict Mode)
        item {
            val isGuardReady = uiState.isAccessibilityEnabled && uiState.isOverlayPermissionGranted
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isGuardReady) Color(0xFFF1F8E9) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                ),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = null,
                                tint = if (isGuardReady) Color(0xFF2E7D32) else MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Uninstall Guard",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                        ) {
                            Text(
                                text = "Automatic",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Uninstall Guard detects and covers uninstall dialogs targeting Zunesha during Strict Mode. Unlike device-owner policies, public Android APIs cannot completely disable the system uninstall feature, but Zunesha blocks the uninstallation screen to protect your focus.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isGuardReady) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Ready",
                                    tint = Color(0xFF2E7D32),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Column {
                                    Text(
                                        text = "✓ Ready for Strict Mode",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF1B5E20)
                                    )
                                    Text(
                                        text = "No Device Administrator required",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF2E7D32)
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "Requires Accessibility & Display over other apps",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // 8. Privacy & Accessibility Disclosure
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Privacy & Local Execution Guarantee",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "• Local execution: All package comparisons occur 100% on-device.\n• Privacy guarantee: Does not inspect screen content, keystrokes, messages, or passwords.\n• No external data transfers: No usage telemetry is transmitted to external servers.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 9. Completion CTA Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (uiState.isSetupReady) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = Color(0xFF2E7D32),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "✓ Zunesha is ready",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1B5E20)
                        )
                    }
                    Button(
                        onClick = onCompleteSetup,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("complete_setup_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Text(
                            text = if (uiState.isProtectionRevokedWarning) "Continue" else "Complete Setup",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                    }
                } else {
                    Button(
                        onClick = {},
                        enabled = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("complete_setup_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = "Complete Setup (${uiState.requiredProtectionsCompleted}/${uiState.totalRequiredProtections} Enabled)",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    }
                }
            }
        }
    }
}

/**
 * Backward compatibility wrapper for AccessibilitySetupScreen.
 */
@Composable
fun AccessibilitySetupScreen(
    uiState: BlockUiState,
    onRefresh: () -> Unit,
    onContinue: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit = {},
    onOpenBatterySettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    CompleteSetupScreen(
        uiState = uiState,
        onCompleteSetup = onContinue,
        onOpenAccessibility = {
            try {
                context.startActivity(AccessibilityServiceHelper.getAccessibilitySettingsIntent())
            } catch (e: Exception) {
                // ignore
            }
        },
        onOpenOverlay = {
            try {
                val intent = Intent(
                    android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    android.net.Uri.parse("package:${context.packageName}")
                )
                context.startActivity(intent)
            } catch (e: Exception) {
                // ignore
            }
        },
        onConfigureBattery = onOpenBatterySettings,
        modifier = modifier
    )
}

// ====================================================================
// SCREEN 2: Multi-App Selection Screen
// ====================================================================
@Composable
fun SelectAppsScreen(
    uiState: BlockUiState,
    onSearchChange: (String) -> Unit,
    onTogglePackage: (String) -> Unit,
    onClearSelection: () -> Unit,
    onConfigureSession: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Search bar
        OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = onSearchChange,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("app_search_field"),
            placeholder = { Text("Search installed apps...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
            trailingIcon = {
                if (uiState.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear search")
                    }
                }
            },
            shape = RoundedCornerShape(12.dp),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Selected count and actions row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${uiState.selectedPackages.size} apps selected",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )

            if (uiState.selectedPackages.isNotEmpty()) {
                TextButton(onClick = onClearSelection) {
                    Text("Clear Selection", color = MaterialTheme.colorScheme.error)
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Apps list
        if (uiState.isLoadingApps) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else if (uiState.filteredApps.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No matching launchable apps found.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(uiState.filteredApps, key = { it.packageName }) { app ->
                    val isSelected = uiState.selectedPackages.contains(app.packageName)
                    AppItemRow(
                        app = app,
                        isSelected = isSelected,
                        onToggle = { onTogglePackage(app.packageName) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Confirm button
        Button(
            onClick = onConfigureSession,
            enabled = uiState.selectedPackages.isNotEmpty(),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("confirm_selection_button"),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(
                text = if (uiState.selectedPackages.isEmpty()) "Select Apps to Block" else "Configure Session (${uiState.selectedPackages.size})",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
            Spacer(modifier = Modifier.width(8.dp))
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
        }
    }
}

@Composable
fun AppItemRow(
    app: InstalledApp,
    isSelected: Boolean,
    onToggle: () -> Unit
) {
    val canToggle = app.isEligible || isSelected
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = canToggle) { onToggle() }
            .testTag("app_row_${app.packageName}"),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                !app.isEligible -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                else -> MaterialTheme.colorScheme.surface
            }
        ),
        border = if (isSelected) {
            CardDefaults.outlinedCardBorder()
        } else {
            null
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (app.icon != null) {
                Image(
                    bitmap = app.icon.toBitmap(96, 96).asImageBitmap(),
                    contentDescription = app.appName,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = app.appName.take(1).uppercase(),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.appName,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (canToggle) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = app.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (canToggle) 1f else 0.6f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!app.isEligible) {
                    Text(
                        text = if (isSelected) "Protected system app — tap to remove" else "Protected system app (not blockable)",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Checkbox(
                checked = isSelected,
                enabled = canToggle,
                onCheckedChange = { if (canToggle) onToggle() },
                modifier = Modifier.testTag("app_checkbox_${app.packageName}")
            )
        }
    }
}

// ====================================================================
// SCREEN 3: Session Duration & Strict Mode Configuration
// ====================================================================
@Composable
fun SessionSetupScreen(
    uiState: BlockUiState,
    onDurationSelect: (Long) -> Unit,
    onToggleStrictMode: (Boolean) -> Unit,
    onStartSession: () -> Unit,
    onBackToApps: () -> Unit,
    onGrantOverlayPermission: () -> Unit = {},
    onDismissOverlayPrompt: () -> Unit = {},
    onModeSelect: (SessionMode) -> Unit = {},
    onBreakSelect: (Long) -> Unit = {},
    onCyclesSelect: (Int) -> Unit = {},
    onSessionNameChange: (String) -> Unit = {},
    onNoteChange: (String) -> Unit = {},
    onToggleTag: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val durationPresets = listOf(
        Pair(60L, "1 min (Test)"),
        Pair(300L, "5 min"),
        Pair(900L, "15 min"),
        Pair(1500L, "25 min (Pomodoro)"),
        Pair(3600L, "60 min (Deep Work)")
    )
    val breakPresets = listOf(
        Pair(0L, "None"),
        Pair(60L, "1 min"),
        Pair(300L, "5 min"),
        Pair(600L, "10 min")
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            // Back navigation
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clickable { onBackToApps() }
                    .padding(vertical = 4.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                Spacer(modifier = Modifier.width(4.dp))
                Text("Change Selected Apps (${uiState.selectedPackages.size})", style = MaterialTheme.typography.bodyMedium)
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Session Configuration",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Mode selector (Countdown vs Stopwatch)
            Text(
                text = "Timer Mode",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = uiState.selectedSessionMode == SessionMode.COUNTDOWN,
                    onClick = { onModeSelect(SessionMode.COUNTDOWN) },
                    label = { Text("Countdown") },
                    modifier = Modifier.testTag("mode_countdown_chip")
                )
                FilterChip(
                    selected = uiState.selectedSessionMode == SessionMode.STOPWATCH,
                    onClick = { onModeSelect(SessionMode.STOPWATCH) },
                    label = { Text("Stopwatch") },
                    modifier = Modifier.testTag("mode_stopwatch_chip")
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (uiState.selectedSessionMode == SessionMode.COUNTDOWN) {
                Text(
                    text = "Select Focus Duration",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    durationPresets.forEach { (seconds, label) ->
                        val isSelected = uiState.selectedDurationSeconds == seconds
                        OutlinedButton(
                            onClick = { onDurationSelect(seconds) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("duration_button_$seconds"),
                            shape = RoundedCornerShape(10.dp),
                            colors = if (isSelected) {
                                ButtonDefaults.outlinedButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            } else {
                                ButtonDefaults.outlinedButtonColors()
                            }
                        ) {
                            Text(text = label, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
            } else {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = "Stopwatch Mode counts focus time up continuously until you finish (Standard Mode only). Selected apps stay blocked while running and become available if paused or on a break.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Breaks & Rounds
            Text(
                text = "Break After Focus Round",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                breakPresets.forEach { (sec, label) ->
                    FilterChip(
                        selected = uiState.selectedBreakSeconds == sec,
                        onClick = { onBreakSelect(sec) },
                        label = { Text(label) },
                        modifier = Modifier.testTag("break_chip_$sec")
                    )
                }
            }

            if (uiState.selectedSessionMode == SessionMode.COUNTDOWN) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Focus Rounds (Cycles)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1, 2, 3, 4).forEach { count ->
                        FilterChip(
                            selected = uiState.selectedCycles == count,
                            onClick = { onCyclesSelect(count) },
                            label = { Text("${count}x") },
                            modifier = Modifier.testTag("cycles_chip_$count")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Pause & Break Rule: Selected apps are unlocked and available during Pause and Break phases. Strict Mode locks focus until scheduled rounds expire and disables pausing or skipping.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Strict Mode Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (uiState.strictMode) {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    }
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = if (uiState.strictMode) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Strict Mode",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Switch(
                            checked = uiState.strictMode,
                            enabled = uiState.selectedSessionMode == SessionMode.COUNTDOWN,
                            onCheckedChange = onToggleStrictMode,
                            modifier = Modifier.testTag("strict_mode_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = if (uiState.selectedSessionMode == SessionMode.STOPWATCH) {
                            "Unavailable in Stopwatch mode (requires a fixed end time)."
                        } else {
                            "When active, focus sessions cannot be paused or cancelled early and blocked app lists cannot be altered until scheduled rounds finish."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Name, Tags & Notes
            Text(
                text = "Session Label, Tags & Note (Optional)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = uiState.sessionNameDraft,
                onValueChange = onSessionNameChange,
                label = { Text("Session name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(6.dp))
            TagSelectorRow(
                selectedTags = uiState.sessionTagsDraft,
                onToggleTag = onToggleTag
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = uiState.sessionNoteDraft,
                onValueChange = onNoteChange,
                label = { Text("Goal or session note") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

        // Protection Status Feedback
        if (uiState.strictMode) {
            Spacer(modifier = Modifier.height(12.dp))

            // Multi-Window Overlay Protection Status (Mandatory for Strict Mode)
            if (uiState.isOverlayPermissionGranted) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFFE8F5E9)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Layers,
                            contentDescription = null,
                            tint = Color(0xFF2E7D32),
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Strict Overlay Protection: Active",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1B5E20)
                            )
                            Text(
                                text = "Display over other apps is enabled to block split-screen & floating windows.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF2E7D32)
                            )
                        }
                    }
                }
            } else {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFFFFF3E0)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Layers,
                                contentDescription = null,
                                tint = Color(0xFFE65100),
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Overlay Permission: Required",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFE65100)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Strict Mode requires Display Over Other Apps permission to prevent split-screen and floating-window bypasses.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFBF360C)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = onGrantOverlayPermission,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE65100)),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Grant Overlay Permission", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Uninstall Guard Status for Strict Mode
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Color(0xFFE8F5E9)
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Security,
                        contentDescription = null,
                        tint = Color(0xFF2E7D32),
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Uninstall Guard: Active",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1B5E20)
                        )
                        Text(
                            text = "Interception overlay protects against uninstallation attempts during Strict Mode.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF2E7D32)
                        )
                    }
                }
            }
        }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (uiState.showOverlayPermissionPrompt) {
            AlertDialog(
                onDismissRequest = onDismissOverlayPrompt,
                icon = { Icon(Icons.Default.Layers, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                title = { Text("Display Over Other Apps Required") },
                text = {
                    Text(
                        "Strict Mode requires Display Over Other Apps permission to prevent split-screen and floating-window bypasses.\n\n" +
                        "This allows Zunesha to cover blocked applications even when opened in split-screen or floating/pop-up windows."
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onDismissOverlayPrompt()
                            onGrantOverlayPermission()
                        }
                    ) {
                        Text("Grant Overlay Permission")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismissOverlayPrompt) {
                        Text("Cancel")
                    }
                }
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !uiState.canScheduleExactAlarms) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Timing is tied to your system clock (endTimeMillis). Expiration will be evaluated upon next app activity.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Start session button
        Button(
            onClick = onStartSession,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("start_block_button"),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
        ) {
            Icon(Icons.Default.PlayArrow, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Start Focus Session",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
        }
    }
}

// ====================================================================
// SCREEN 4: Active Session Live Countdown View
// ====================================================================
@Composable
fun ActiveSessionScreen(
    uiState: BlockUiState,
    onCancelSession: () -> Unit,
    onTogglePause: () -> Unit = {},
    onTakeBreak: () -> Unit = {},
    onSkipBreak: () -> Unit = {},
    onFinishStopwatch: () -> Unit = {},
    onRestoreOverlayPermission: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showCancelDialog by remember { mutableStateOf(false) }

    val session = uiState.session
    val displaySeconds = if (session.mode == SessionMode.STOPWATCH && session.phase == SessionPhase.FOCUS) {
        uiState.elapsedFocusSeconds
    } else {
        uiState.remainingSeconds
    }
    val minutes = displaySeconds / 60
    val seconds = displaySeconds % 60
    val formattedTime = String.format("%02d:%02d", minutes, seconds)

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Warning banner if overlay permission revoked during Strict Mode
            if (session.strictMode && !uiState.isOverlayPermissionGranted) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF3E0))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFE65100))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Protection Compromised",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFE65100)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Display over other apps permission was revoked. Re-enable to prevent window bypasses.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFBF360C)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = onRestoreOverlayPermission,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE65100)),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Restore Permission")
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            session.isOnBreak -> Color(0xFFE8F5E9)
                            session.isPaused -> Color(0xFFFFF3E0)
                            else -> MaterialTheme.colorScheme.primaryContainer
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when {
                        session.isOnBreak -> Icons.Default.FreeBreakfast
                        session.isPaused -> Icons.Default.PauseCircle
                        else -> Icons.Default.Shield
                    },
                    contentDescription = null,
                    tint = when {
                        session.isOnBreak -> Color(0xFF2E7D32)
                        session.isPaused -> Color(0xFFE65100)
                        else -> MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(46.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = when {
                    session.isPaused -> "SESSION PAUSED"
                    session.isOnBreak -> "BREAK TIME — APPS AVAILABLE"
                    session.mode == SessionMode.STOPWATCH -> "STOPWATCH FOCUS ACTIVE"
                    else -> "FOCUS SESSION ACTIVE"
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 1.2.sp,
                textAlign = TextAlign.Center
            )

            if (session.totalCycles > 1 || session.breakDurationSeconds > 0L) {
                Text(
                    text = "${session.sessionName} • Round ${session.currentCycle} of ${session.totalCycles}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = formattedTime,
                style = MaterialTheme.typography.displayLarge.copy(fontFamily = FontFamily.Monospace),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("countdown_timer_text")
            )

            if (session.mode == SessionMode.STOPWATCH && session.phase == SessionPhase.FOCUS) {
                Text(
                    text = "Elapsed focus time",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Live Focus / Paused / Break summary row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatMetricChip("Focus", formatDurationShort(uiState.elapsedFocusSeconds * 1000L), Modifier.weight(1f))
                StatMetricChip("Paused", formatDurationShort(uiState.elapsedPausedSeconds * 1000L), Modifier.weight(1f))
                StatMetricChip("Break", formatDurationShort(uiState.elapsedBreakSeconds * 1000L), Modifier.weight(1f))
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Strict / Standard Mode badge
            Surface(
                shape = CircleShape,
                color = if (session.strictMode) Color(0xFFFFEBEE) else MaterialTheme.colorScheme.surfaceVariant
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (session.strictMode) Icons.Default.Lock else Icons.Default.Info,
                        contentDescription = null,
                        tint = if (session.strictMode) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (session.strictMode) "Strict Mode: Locked until expiration" else "Standard Mode",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (session.strictMode) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (session.isPaused) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Selected apps are available while paused.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFE65100),
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
            } else if (session.isOnBreak) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "On break — selected apps are temporarily available until focus resumes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF2E7D32),
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Blocked apps overview
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "${if (session.isBlockingActiveAt()) "Blocked" else "Paused/Break Unlocked"} Applications (${session.blockedPackages.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = session.blockedPackages.sorted().joinToString(separator = "\n"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Pinned Footer Controls
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!session.strictMode) {
                if (session.mode == SessionMode.STOPWATCH && session.phase == SessionPhase.FOCUS) {
                    Button(
                        onClick = onFinishStopwatch,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("finish_stopwatch_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Finish & Save Stopwatch")
                    }
                }

                if (session.isOnBreak) {
                    Button(
                        onClick = onSkipBreak,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("skip_break_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("End Break Early")
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onTogglePause,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("pause_resume_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(if (session.isPaused) "Resume focus" else "Pause focus", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onTakeBreak,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("take_break_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Take Break", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                OutlinedButton(
                    onClick = { showCancelDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("cancel_session_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("End Session Early", color = MaterialTheme.colorScheme.error)
                }
            } else {
                Text(
                    text = "Strict Mode is active: cannot pause, take early breaks, or end early.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (showCancelDialog) {
        AlertDialog(
            onDismissRequest = { showCancelDialog = false },
            title = { Text("Cancel Focus Session?") },
            text = { Text("Are you sure you want to end this focus session early? Progress so far will be saved to history.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCancelDialog = false
                        onCancelSession()
                    }
                ) {
                    Text("End Session", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancelDialog = false }) {
                    Text("Stay Focused")
                }
            }
        )
    }
}

// ====================================================================
// SCREEN 5: Session Completed
// ====================================================================
@Composable
fun SessionCompleteScreen(
    uiState: BlockUiState,
    onStartAnother: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(96.dp)
                .clip(CircleShape)
                .background(Color(0xFFE8F5E9)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = Color(0xFF2E7D32),
                modifier = Modifier.size(56.dp)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "Focus Session Complete!",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "All distraction applications have been unblocked. Great work staying focused!",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        Spacer(modifier = Modifier.height(32.dp))

        Button(
            onClick = onStartAnother,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("block_another_button"),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
        ) {
            Text(
                text = "Plan Another Focus Session",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
        }
    }
}
