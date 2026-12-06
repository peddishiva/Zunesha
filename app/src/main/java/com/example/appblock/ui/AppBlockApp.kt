package com.example.appblock.ui

import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import com.example.ui.theme.LocalZuneshaColors
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop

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
    val navBackdrop = rememberLayerBackdrop { drawContent() }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Shield,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = when (uiState.currentScreen) {
                                AppScreen.SETUP -> "Zunesha Setup"
                                AppScreen.SESSION_SETUP -> "Session Setup"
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
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh status")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                )
            )
        },
        bottomBar = {
            if (showBottomBar) {
                ZuneshaGlassBottomBar(
                    currentScreen = uiState.currentScreen,
                    onNavigate = { viewModel.navigateTo(it) },
                    backdrop = navBackdrop
                )
            }
        }
    ) { innerPadding ->
        val bottomNavClearance = innerPadding.calculateBottomPadding()
        val context = LocalContext.current
        FocusAmbientBackdropLayer(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(navBackdrop)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
                    .consumeWindowInsets(PaddingValues(bottom = bottomNavClearance))
                    .imePadding()
            ) {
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
                            },
                            modifier = Modifier.padding(bottom = bottomNavClearance)
                        )
                        AppScreen.SELECT_APPS -> SelectAppsScreen(
                            uiState = uiState,
                            onSearchChange = { viewModel.setSearchQuery(it) },
                            onTogglePackage = { viewModel.togglePackageSelection(it) },
                            onClearSelection = { viewModel.clearSelection() },
                            onConfigureSession = { viewModel.navigateTo(AppScreen.SESSION_SETUP) },
                            onDurationSelect = { viewModel.setDurationSeconds(it) },
                            onModeSelect = { viewModel.setSessionMode(it) },
                            onToggleStrictMode = { viewModel.toggleStrictMode(it) },
                            onStartSession = { viewModel.startFocusSession() },
                            bottomContentPadding = bottomNavClearance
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
                            onToggleTag = { viewModel.toggleSessionTagDraft(it) },
                            bottomContentPadding = bottomNavClearance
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
                            },
                            modifier = Modifier.padding(bottom = bottomNavClearance)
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
                            },
                            modifier = Modifier.padding(bottom = bottomNavClearance)
                        )
                        AppScreen.HISTORY -> HistoryAndGoalsScreen(
                            uiState = uiState,
                            onSaveDailyGoalMinutes = { viewModel.saveDailyGoalMinutes(it) },
                            onUpdateNotesAndTags = { id, note, tags ->
                                viewModel.updateCompletedSessionNotesAndTags(id, note, tags)
                            },
                            onClearHistory = { viewModel.clearSessionHistory() },
                            bottomContentPadding = bottomNavClearance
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
                            onUseEmergencyAccess = { viewModel.grantEmergencyAccess(it) },
                            bottomContentPadding = bottomNavClearance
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
                            onSkipPendingSchedule = { viewModel.skipPendingSchedule(it) },
                            bottomContentPadding = bottomNavClearance
                        )
                    }

                    // Error notification banner
                    uiState.errorMessage?.let { error ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = bottomNavClearance + 12.dp)
                                .align(Alignment.BottomCenter),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer
                            ),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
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
                    text = "Set up your focus space",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Turn on the two required permissions to block your chosen apps during focus sessions.",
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
            val ext = LocalZuneshaColors.current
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
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (uiState.isSetupReady) ext.successAccent else MaterialTheme.colorScheme.primary
                        )
                        if (uiState.isSetupReady) {
                            Row(modifier = Modifier.padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = ext.successAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Ready",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = ext.successAccent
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
                        color = if (uiState.isSetupReady) ext.successAccent else MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }
        }

        // 4. Protection Card 1: Accessibility Service (Required)
        item {
            val ext = LocalZuneshaColors.current
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (uiState.isAccessibilityEnabled) {
                        if (ext.isDark) ext.successContainer else Color(0xFFF1F8E9)
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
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
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Default.AccessibilityNew,
                                contentDescription = null,
                                tint = if (uiState.isAccessibilityEnabled) ext.successAccent else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Accessibility Service",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "Required",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Zunesha checks which app windows are open so it can block the apps you choose during a focus session.",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (uiState.isAccessibilityEnabled && ext.isDark) ext.onSuccessContainer.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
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
                                    tint = ext.successAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Accessibility enabled",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (ext.isDark) ext.onSuccessContainer else Color(0xFF1B5E20)
                                )
                            }
                        } else {
                            Text(
                                text = "Not enabled",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.error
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
            val ext = LocalZuneshaColors.current
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (uiState.isOverlayPermissionGranted) {
                        if (ext.isDark) ext.successContainer else Color(0xFFF1F8E9)
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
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
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Default.Layers,
                                contentDescription = null,
                                tint = if (uiState.isOverlayPermissionGranted) ext.successAccent else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Display over other apps",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "Required",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Zunesha uses this permission to place a blocking layer over selected apps, including split-screen and floating-window modes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (uiState.isOverlayPermissionGranted && ext.isDark) ext.onSuccessContainer.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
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
                                    tint = ext.successAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Display over other apps enabled",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (ext.isDark) ext.onSuccessContainer else Color(0xFF1B5E20)
                                )
                            }
                        } else {
                            Text(
                                text = "Not enabled",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.error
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
            val ext = LocalZuneshaColors.current
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (uiState.isBatteryOptimizationIgnored) {
                        if (ext.isDark) ext.successContainer else Color(0xFFF1F8E9)
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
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
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Default.Bolt,
                                contentDescription = null,
                                tint = if (uiState.isBatteryOptimizationIgnored) ext.successAccent else MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Background protection",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Text(
                                text = "Recommended",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                maxLines = 1,
                                softWrap = false,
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
                                        tint = ext.successAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "✓ Battery exemption active",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (ext.isDark) ext.onSuccessContainer else Color(0xFF1B5E20)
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
            val ext = LocalZuneshaColors.current
            val isGuardReady = uiState.isAccessibilityEnabled && uiState.isOverlayPermissionGranted
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isGuardReady) {
                        if (ext.isDark) ext.successContainer else Color(0xFFF1F8E9)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    }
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
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = null,
                                tint = if (isGuardReady) ext.successAccent else MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Uninstall Guard",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                        ) {
                            Text(
                                text = "Automatic",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Uninstall Guard detects and covers uninstall dialogs targeting Zunesha during Strict Mode. Unlike device-owner policies, public Android APIs cannot completely disable the system uninstall feature, but Zunesha blocks the uninstallation screen to protect your focus.",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isGuardReady && ext.isDark) ext.onSuccessContainer.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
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
                                    tint = ext.successAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Column {
                                    Text(
                                        text = "✓ Ready for Strict Mode",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (ext.isDark) ext.onSuccessContainer else Color(0xFF1B5E20)
                                    )
                                    Text(
                                        text = "No Device Administrator required",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (ext.isDark) ext.onSuccessContainer.copy(alpha = 0.9f) else Color(0xFF2E7D32)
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
            val ext = LocalZuneshaColors.current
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
                            tint = if (ext.isDark) ext.successAccent else Color(0xFF2E7D32),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "✓ Zunesha is ready",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (ext.isDark) ext.successAccent else Color(0xFF1B5E20)
                        )
                    }
                    Button(
                        onClick = onCompleteSetup,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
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
                            .heightIn(min = 52.dp)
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
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SelectAppsScreen(
    uiState: BlockUiState,
    onSearchChange: (String) -> Unit,
    onTogglePackage: (String) -> Unit,
    onClearSelection: () -> Unit,
    onConfigureSession: () -> Unit,
    modifier: Modifier = Modifier,
    onDurationSelect: ((Long) -> Unit)? = null,
    onModeSelect: ((SessionMode) -> Unit)? = null,
    onToggleStrictMode: ((Boolean) -> Unit)? = null,
    onStartSession: (() -> Unit)? = null,
    bottomContentPadding: Dp = 0.dp
) {
    val ext = LocalZuneshaColors.current
    val backgroundFallback = MaterialTheme.colorScheme.background
    val dockBackdrop = rememberLayerBackdrop {
        drawRect(backgroundFallback)
        drawContent()
    }
    val durationPresets = remember {
        listOf(
            60L to "1m",
            300L to "5m",
            900L to "15m",
            1500L to "25m",
            3600L to "60m"
        )
    }
    val selectedAppsByPkg = remember(uiState.installedApps, uiState.selectedPackages) {
        uiState.installedApps.filter { uiState.selectedPackages.contains(it.packageName) }
    }
    val duplicateAppNames = remember(uiState.installedApps) {
        uiState.installedApps.groupingBy { it.appName }.eachCount().filterValues { it > 1 }.keys
    }
    val showQuickControls = onModeSelect != null || onDurationSelect != null || onToggleStrictMode != null

    val sessionSummaryTitle = remember(
        uiState.selectedSessionMode,
        uiState.selectedDurationSeconds
    ) {
        if (uiState.selectedSessionMode == SessionMode.STOPWATCH) {
            "Stopwatch Focus"
        } else {
            val mins = (uiState.selectedDurationSeconds / 60L).coerceAtLeast(1L)
            "$mins min Focus"
        }
    }
    val sessionSummaryMeta = remember(
        uiState.selectedSessionMode,
        uiState.selectedBreakSeconds,
        uiState.selectedCycles,
        uiState.strictMode
    ) {
        buildString {
            append(if (uiState.selectedSessionMode == SessionMode.STOPWATCH) "Count-up timer" else "Countdown")
            if (uiState.selectedSessionMode == SessionMode.COUNTDOWN && uiState.selectedCycles > 1) {
                append(" · ${uiState.selectedCycles} rounds")
            }
            if (uiState.selectedBreakSeconds > 0L) {
                append(" · ${uiState.selectedBreakSeconds / 60L}m break")
            }
            append(
                if (uiState.strictMode && uiState.selectedSessionMode == SessionMode.COUNTDOWN) {
                    " · Strict"
                } else {
                    " · Standard"
                }
            )
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(dockBackdrop)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 10.dp,
                    bottom = bottomContentPadding + 90.dp
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 1. Calm Focus Overview & Inline Session Setup Card
                item(key = "focus_home_overview") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("focus_home_summary_card"),
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = sessionSummaryTitle,
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = sessionSummaryMeta,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                val goal = uiState.dailyGoalProgress
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (goal.isGoalMet) ext.successContainer else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                    modifier = Modifier.testTag("focus_home_goal_pill")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (goal.isGoalMet) Icons.Default.CheckCircle else Icons.Default.TrackChanges,
                                            contentDescription = null,
                                            tint = if (goal.isGoalMet) ext.successAccent else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = "Today ",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (goal.isGoalMet) ext.onSuccessContainer else MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        Text(
                                            text = "${goal.completedMinutes}/${goal.targetMinutes}m",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (goal.isGoalMet) ext.onSuccessContainer else MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            }

                            LinearProgressIndicator(
                                progress = {
                                    (uiState.dailyGoalProgress.completedMinutes.toFloat() /
                                        uiState.dailyGoalProgress.targetMinutes.coerceAtLeast(1)).coerceIn(0f, 1f)
                                },
                                modifier = Modifier.fillMaxWidth().height(3.dp),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                            )

                            if (showQuickControls) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (onModeSelect != null) {
                                            val isStopwatch = uiState.selectedSessionMode == SessionMode.STOPWATCH
                                            FilterChip(
                                                selected = !isStopwatch,
                                                onClick = { onModeSelect(SessionMode.COUNTDOWN) },
                                                label = { Text("Timer", maxLines = 1, softWrap = false) },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Default.Timer,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                },
                                                modifier = Modifier.testTag("home_mode_countdown_chip")
                                            )
                                            FilterChip(
                                                selected = isStopwatch,
                                                onClick = { onModeSelect(SessionMode.STOPWATCH) },
                                                label = { Text("Stopwatch", maxLines = 1, softWrap = false) },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Default.Schedule,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                },
                                                modifier = Modifier.testTag("home_mode_stopwatch_chip")
                                            )
                                        }

                                        if (onToggleStrictMode != null) {
                                            FilterChip(
                                                selected = uiState.strictMode,
                                                enabled = uiState.selectedSessionMode == SessionMode.COUNTDOWN,
                                                onClick = { onToggleStrictMode(!uiState.strictMode) },
                                                label = { Text("Strict", maxLines = 1, softWrap = false) },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Default.Lock,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                },
                                                modifier = Modifier.testTag("home_strict_chip")
                                            )
                                        }
                                    }

                                    if (onDurationSelect != null && uiState.selectedSessionMode == SessionMode.COUNTDOWN) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            durationPresets.forEach { (sec, label) ->
                                                FilterChip(
                                                    selected = uiState.selectedDurationSeconds == sec,
                                                    onClick = { onDurationSelect(sec) },
                                                    label = { Text(label, maxLines = 1, softWrap = false) },
                                                    modifier = Modifier.testTag("home_duration_chip_$sec")
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. App Selection Search & Summary
                item(key = "focus_app_search") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = uiState.searchQuery,
                            onValueChange = onSearchChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("app_search_field"),
                            placeholder = { Text("Search apps to block") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
                            trailingIcon = {
                                if (uiState.searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { onSearchChange("") }) {
                                        Icon(Icons.Default.Clear, contentDescription = "Clear search")
                                    }
                                }
                            },
                            shape = RoundedCornerShape(18.dp),
                            singleLine = true
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (uiState.selectedPackages.isEmpty()) {
                                        "Choose distracting apps"
                                    } else {
                                        "${uiState.selectedPackages.size} ${if (uiState.selectedPackages.size == 1) "app" else "apps"} selected"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (uiState.selectedPackages.isNotEmpty()) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }

                            if (uiState.selectedPackages.isNotEmpty()) {
                                TextButton(
                                    onClick = onClearSelection,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Clear all", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }

                        if (selectedAppsByPkg.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                selectedAppsByPkg.forEach { selectedApp ->
                                    InputChip(
                                        selected = true,
                                        onClick = { onTogglePackage(selectedApp.packageName) },
                                        label = {
                                            Text(
                                                text = selectedApp.appName,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        trailingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Remove ${selectedApp.appName}",
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Apps List (solid elevated tonal cards for crisp legibility & smooth scroll)
                if (uiState.isLoadingApps) {
                    item(key = "apps_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator()
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                text = "Loading your apps…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else if (uiState.filteredApps.isEmpty()) {
                    item(key = "apps_empty") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = ext.elevatedCardSurface,
                            border = BorderStroke(1.dp, ext.subtleCardBorder)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SearchOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(32.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "No apps found. Try a different search.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    items(uiState.filteredApps, key = { it.packageName }) { app ->
                        val isSelected = uiState.selectedPackages.contains(app.packageName)
                        AppItemRow(
                            app = app,
                            isSelected = isSelected,
                            onToggle = { onTogglePackage(app.packageName) },
                            showPackageName = app.appName in duplicateAppNames
                        )
                    }
                }
            }
        }

        // 4. Floating Selective Liquid Glass Action Dock
        ZuneshaFocusActionDock(
            selectedCount = uiState.selectedPackages.size,
            sessionSummaryText = sessionSummaryTitle,
            backdrop = dockBackdrop,
            onConfigureSession = onConfigureSession,
            onStartSession = onStartSession,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    bottom = bottomContentPadding + 6.dp
                )
        )
    }
}

@Composable
fun AppItemRow(
    app: InstalledApp,
    isSelected: Boolean,
    onToggle: () -> Unit,
    showPackageName: Boolean = false
) {
    val canToggle = app.isEligible || isSelected
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = canToggle) { onToggle() }
            .testTag("app_row_${app.packageName}"),
        shape = RoundedCornerShape(16.dp),
        color = when {
            isSelected -> MaterialTheme.colorScheme.primaryContainer
            !app.isEligible -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            else -> MaterialTheme.colorScheme.surfaceVariant
        },
        border = when {
            isSelected -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
            else -> null
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (app.icon != null) {
                val appIconBitmap = remember(app.packageName, app.icon) {
                    app.icon.toBitmap(96, 96).asImageBitmap()
                }
                Image(
                    bitmap = appIconBitmap,
                    contentDescription = null,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(11.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(
                            if (app.isEligible) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = app.appName.take(1).uppercase(),
                        fontWeight = FontWeight.Bold,
                        color = if (app.isEligible) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.appName,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else if (canToggle) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!app.isEligible) {
                    Text(
                        text = if (isSelected) "Protected system app — tap to remove" else "Protected system app (not blockable)",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else if (showPackageName) {
                    Text(
                        text = app.packageName,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Checkbox(
                checked = isSelected,
                enabled = canToggle,
                onCheckedChange = { if (canToggle) onToggle() },
                modifier = Modifier
                    .semantics {
                        contentDescription = if (isSelected) "Deselect ${app.appName}" else "Select ${app.appName}"
                    }
                    .testTag("app_checkbox_${app.packageName}")
            )
        }
    }
}

// ====================================================================
// SCREEN 3: Session Duration & Strict Mode Configuration
// ====================================================================
@OptIn(ExperimentalLayoutApi::class)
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
    modifier: Modifier = Modifier,
    bottomContentPadding: Dp = 0.dp
) {
    val ext = LocalZuneshaColors.current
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
            .padding(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = bottomContentPadding + 12.dp
            )
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Back navigation with 48dp accessible touch target
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onBackToApps() }
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to app selection")
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "${uiState.selectedPackages.size} ${if (uiState.selectedPackages.size == 1) "app" else "apps"} selected · Edit",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Plan your focus",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Selected apps stay blocked while focus runs and unlock automatically during pauses or breaks.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Timer Mode & Duration Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = ext.elevatedCardSurface,
                border = BorderStroke(1.dp, ext.subtleCardBorder)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "How would you like to focus?",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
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

                    if (uiState.selectedSessionMode == SessionMode.COUNTDOWN) {
                        Text(
                            text = "Focus duration",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            durationPresets.forEach { (seconds, label) ->
                                val isSelected = uiState.selectedDurationSeconds == seconds
                                OutlinedButton(
                                    onClick = { onDurationSelect(seconds) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("duration_button_$seconds"),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) MaterialTheme.colorScheme.primary else ext.subtleCardBorder
                                    ),
                                    colors = if (isSelected) {
                                        ButtonDefaults.outlinedButtonColors(
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    } else {
                                        ButtonDefaults.outlinedButtonColors()
                                    }
                                ) {
                                    Text(
                                        text = label,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            }
                        }
                    } else {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                        ) {
                            Text(
                                text = "Stopwatch counts focus time upward until you finish (Standard Mode only). Selected apps stay blocked while running and unlock if paused or on break.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    Text(
                        text = "Break after each round",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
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
                        Text(
                            text = "Focus rounds",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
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
                }
            }

            // Strict Mode Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = if (uiState.strictMode) {
                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                } else {
                    ext.elevatedCardSurface
                },
                border = BorderStroke(
                    1.dp,
                    if (uiState.strictMode) MaterialTheme.colorScheme.error.copy(alpha = 0.45f) else ext.subtleCardBorder
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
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
                            modifier = Modifier
                                .semantics { contentDescription = "Strict Mode" }
                                .testTag("strict_mode_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = if (uiState.selectedSessionMode == SessionMode.STOPWATCH) {
                            "Unavailable in Stopwatch mode (requires a fixed end time)."
                        } else {
                            "Locks focus until scheduled rounds end — pausing, editing blocked apps, and early cancellation stay disabled."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Protection Status Feedback (Theme-safe semantic banners)
            if (uiState.strictMode) {
                if (uiState.isOverlayPermissionGranted) {
                    ZuneshaStatusBanner(
                        icon = Icons.Default.Layers,
                        title = "Window protection ready",
                        subtitle = "Zunesha can cover selected apps in split-screen and floating windows during focus.",
                        isWarning = false
                    )
                } else {
                    ZuneshaStatusBanner(
                        icon = Icons.Default.Layers,
                        title = "Overlay Permission: Required",
                        subtitle = "Strict Mode requires Display Over Other Apps permission to prevent split-screen and floating-window bypasses.",
                        isWarning = true,
                        action = {
                            Button(
                                onClick = onGrantOverlayPermission,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ext.warningAccent)
                            ) {
                                Text("Grant Overlay Permission", fontWeight = FontWeight.Bold)
                            }
                        }
                    )
                }

                ZuneshaStatusBanner(
                    icon = Icons.Default.Security,
                    title = "Uninstall guard ready",
                    subtitle = "During Strict Mode, Zunesha attempts to cover uninstall screens for this app.",
                    isWarning = false
                )
            }

            // Name, Tags & Notes
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = ext.elevatedCardSurface,
                border = BorderStroke(1.dp, ext.subtleCardBorder)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Make it yours (optional)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    OutlinedTextField(
                        value = uiState.sessionNameDraft,
                        onValueChange = onSessionNameChange,
                        label = { Text("Session name") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    TagSelectorRow(
                        selectedTags = uiState.sessionTagsDraft,
                        onToggleTag = onToggleTag
                    )
                    OutlinedTextField(
                        value = uiState.sessionNoteDraft,
                        onValueChange = onNoteChange,
                        label = { Text("Goal or session note") },
                        maxLines = 2,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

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
                    .padding(bottom = 8.dp),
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
                    text = "The session uses your device clock. Without exact alarms, updates may be delayed while the app is in the background.",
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
                .heightIn(min = 52.dp)
                .testTag("start_block_button"),
            shape = RoundedCornerShape(16.dp),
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
    val ext = LocalZuneshaColors.current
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
                    colors = CardDefaults.cardColors(containerColor = ext.warningContainer)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = ext.warningAccent)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Protection Compromised",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = ext.onWarningContainer
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Display over other apps permission was revoked. Re-enable to prevent window bypasses.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.onWarningContainer
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = onRestoreOverlayPermission,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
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
                            session.isOnBreak -> ext.successContainer
                            session.isPaused -> ext.warningContainer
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
                        session.isOnBreak -> ext.successAccent
                        session.isPaused -> ext.warningAccent
                        else -> MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(46.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = when {
                    session.isPaused -> "Focus paused"
                    session.isOnBreak -> "Break time"
                    session.mode == SessionMode.STOPWATCH -> "Focus in progress"
                    else -> "Focus in progress"
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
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
                style = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("countdown_timer_text")
            )

            Text(
                text = if (session.mode == SessionMode.STOPWATCH && session.phase == SessionPhase.FOCUS) "Elapsed focus time" else "Time remaining",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (session.mode == SessionMode.COUNTDOWN && session.phase == SessionPhase.FOCUS && session.totalDurationSeconds > 0L) {
                Spacer(modifier = Modifier.height(16.dp))
                LinearProgressIndicator(
                    progress = { (1f - uiState.remainingSeconds.toFloat() / session.totalDurationSeconds).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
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
                color = if (session.strictMode) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (session.strictMode) Icons.Default.Lock else Icons.Default.Info,
                        contentDescription = null,
                        tint = if (session.strictMode) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (session.strictMode) "Strict mode · locked until the end" else "Standard mode",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (session.strictMode) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (session.isPaused) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Selected apps are available while paused.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
            } else if (session.isOnBreak) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "On break — selected apps are temporarily available until focus resumes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            FocusSessionAppsCard(
                session.blockedPackages,
                uiState.installedApps,
                uiState.isLoadingApps,
                session.isBlockingActiveAt()
            )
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
                            .heightIn(min = 48.dp)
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
                            .heightIn(min = 48.dp)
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
                                .heightIn(min = 48.dp)
                                .testTag("pause_resume_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(if (session.isPaused) "Resume focus" else "Pause focus", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onTakeBreak,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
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
                        .heightIn(min = 48.dp)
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
        val ext = LocalZuneshaColors.current
        Box(
            modifier = Modifier
                .size(96.dp)
                .clip(CircleShape)
                .background(if (ext.isDark) ext.successContainer else Color(0xFFE8F5E9)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = if (ext.isDark) ext.successAccent else Color(0xFF2E7D32),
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
