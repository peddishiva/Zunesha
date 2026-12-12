package com.example.appblock.ui

import java.util.Locale
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.appblock.model.InstalledApp
import com.example.appblock.model.SessionMode
import com.example.ui.theme.LocalZuneshaColors

@Composable
fun AppBlockApp(
    viewModel: BlockViewModel,
    modifier: Modifier = Modifier,
    onRequestNotificationPermission: (() -> Unit)? = null
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val capabilities = rememberLiquidGlassCapabilities()
    val ext = LocalZuneshaColors.current
    var showProtectionControlsDialog by remember { mutableStateOf(false) }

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

    BackHandler(
        enabled = uiState.currentScreen in setOf(
            AppScreen.SESSION_SETUP,
            AppScreen.HISTORY,
            AppScreen.SCREEN_TIME,
            AppScreen.SCHEDULES
        )
    ) {
        viewModel.navigateTo(AppScreen.SELECT_APPS)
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
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            // Whisper-quiet, borderless top utility row
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding(),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier
                        .widthIn(max = ZuneshaTokens.ContentMaxWidth)
                        .fillMaxWidth()
                        .padding(
                            start = ZuneshaTokens.ScreenHorizontalPadding,
                            end = 8.dp,
                            top = 4.dp,
                            bottom = 2.dp
                        ),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (uiState.currentScreen != AppScreen.SETUP) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_zunesha_glass_z_1796890721667),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .testTag("zunesha_app_logo")
                            )
                            Text(
                                text = "Zunesha",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val isLive = uiState.currentScreen == AppScreen.ACTIVE_SESSION
                            val statusDotColor = when {
                                uiState.isBlockingPaused -> ext.warningAccent
                                isLive -> MaterialTheme.colorScheme.primary
                                uiState.isSetupReady -> ext.successAccent
                                else -> ext.warningAccent
                            }
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(statusDotColor)
                            )
                            if (uiState.isBlockingPaused) {
                                Text(
                                    text = "Paused",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ext.warningAccent,
                                    modifier = Modifier.testTag("blocking_paused_badge")
                                )
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (uiState.currentScreen != AppScreen.SETUP) {
                            IconButton(
                                onClick = { showProtectionControlsDialog = true },
                                modifier = Modifier.testTag("protection_controls_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Security,
                                    contentDescription = "Blocking and permission controls",
                                    tint = if (uiState.isBlockingPaused) ext.warningAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = { viewModel.refreshState() },
                            modifier = Modifier.testTag("refresh_status_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Refresh status",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        },
        bottomBar = {
            if (showBottomBar) {
                ZuneshaGlassBottomBar(
                    currentScreen = uiState.currentScreen,
                    onNavigate = { viewModel.navigateTo(it) },
                    backdrop = null
                )
            }
        }
    ) { innerPadding ->
        val bottomNavClearance = innerPadding.calculateBottomPadding()
        val context = LocalContext.current
        if (showProtectionControlsDialog) {
            AlertDialog(
                onDismissRequest = { showProtectionControlsDialog = false },
                containerColor = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(ZuneshaTokens.RadiusHero),
                icon = {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                title = { Text("Blocking & Permissions", fontWeight = FontWeight.SemiBold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = "Pause Zunesha Blocking",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Temporarily suspends standard focus blocking and daily app limits.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            AppleSwitch(
                                checked = uiState.isBlockingPaused,
                                onCheckedChange = { viewModel.toggleBlockingPaused(it) },
                                checkedTrackColor = ext.warningAccent,
                                modifier = Modifier.testTag("pause_blocking_switch")
                            )
                        }
                        Text(
                            text = "UPI, banking, 2FA, and Android Settings are never blocked. If a banking app still warns about active Accessibility services, disable Zunesha directly in Android Accessibility Settings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = {
                                showProtectionControlsDialog = false
                                try {
                                    context.startActivity(viewModel.getAccessibilitySettingsIntent())
                                } catch (_: Exception) {
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("open_accessibility_settings_dialog_button"),
                            shape = RoundedCornerShape(ZuneshaTokens.RadiusButton),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                        ) {
                            Text("Open Android Accessibility Settings")
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TextButton(
                                onClick = {
                                    showProtectionControlsDialog = false
                                    try {
                                        context.startActivity(viewModel.getOverlayPermissionIntent())
                                    } catch (_: Exception) {
                                    }
                                }
                            ) {
                                Text("Overlay (Optional)")
                            }
                            TextButton(
                                onClick = {
                                    showProtectionControlsDialog = false
                                    viewModel.navigateTo(AppScreen.SETUP)
                                }
                            ) {
                                Text("Setup & Disclosures")
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showProtectionControlsDialog = false }) {
                        Text("Done")
                    }
                }
            )
        }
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
                AnimatedContent(
                    targetState = uiState.currentScreen,
                    transitionSpec = {
                        val duration = if (capabilities.isReducedMotion) 0 else 160
                        fadeIn(animationSpec = tween(duration)) togetherWith fadeOut(animationSpec = tween(duration))
                    },
                    label = "screenTransition"
                ) { screen ->
                    when (screen) {
                        AppScreen.SETUP -> CompleteSetupScreen(
                            uiState = uiState,
                            onCompleteSetup = { viewModel.completeInitialSetup() },
                            onOpenAccessibility = {
                                try {
                                    context.startActivity(viewModel.getAccessibilitySettingsIntent())
                                } catch (_: Exception) {
                                }
                            },
                            onOpenOverlay = {
                                try {
                                    context.startActivity(viewModel.getOverlayPermissionIntent())
                                } catch (_: Exception) {
                                }
                            },
                            onConfigureBattery = {
                                viewModel.onConfigureBatteryProtection()
                                try {
                                    context.startActivity(viewModel.getBatteryOptimizationSettingsIntent())
                                } catch (_: Exception) {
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
                                } catch (_: Exception) {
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
                                } catch (_: Exception) {
                                }
                            },
                            modifier = Modifier.padding(bottom = bottomNavClearance)
                        )
                        AppScreen.SESSION_COMPLETE -> SessionCompleteSummaryScreen(
                            uiState = uiState,
                            onStartAnother = { viewModel.acknowledgeCompletion() },
                            onUpdateNotesAndTags = { id, note, tags ->
                                viewModel.updateCompletedSessionNotesAndTags(id, note, tags)
                            },
                            onViewHistory = { viewModel.navigateTo(AppScreen.HISTORY) },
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
                                    }
                                }
                            },
                            onSaveLimit = { pkg, limitMin, remPct, emergMin, emergUses ->
                                viewModel.saveAppDailyLimit(pkg, limitMin, remPct, emergMin, emergUses)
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
                                    }
                                }
                            },
                            onOpenExactAlarmSettings = {
                                viewModel.getExactAlarmSettingsIntent()?.let { intent ->
                                    try {
                                        context.startActivity(intent)
                                    } catch (_: Exception) {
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
                }

                // Clean, flat top notice banner (never overlaps bottom controls or keyboard)
                androidx.compose.animation.AnimatedVisibility(
                    visible = uiState.errorMessage != null,
                    enter = if (capabilities.isReducedMotion) fadeIn(tween(0)) else fadeIn(tween(160)) + slideInVertically(tween(180)) { -it / 2 },
                    exit = if (capabilities.isReducedMotion) fadeOut(tween(0)) else fadeOut(tween(120)) + slideOutVertically(tween(140)) { -it / 2 },
                    modifier = Modifier
                        .widthIn(max = ZuneshaTokens.ContentMaxWidth)
                        .fillMaxWidth()
                        .padding(horizontal = ZuneshaTokens.ScreenHorizontalPadding, vertical = ZuneshaTokens.SpaceXS)
                        .align(Alignment.TopCenter)
                ) {
                    uiState.errorMessage?.let { error ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("error_banner"),
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(ZuneshaTokens.RadiusButton)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Warning,
                                    contentDescription = "Error",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = error,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                TextButton(
                                    onClick = { viewModel.dismissError() },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "Dismiss",
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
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
// SCREEN 2: Serene Minimal Focus Dashboard & Clean Native App Selection
// ====================================================================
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
    var showSelectedOnly by remember { mutableStateOf(false) }
    LaunchedEffect(uiState.selectedPackages.isEmpty()) {
        if (uiState.selectedPackages.isEmpty()) showSelectedOnly = false
    }
    val duplicateAppNames = remember(uiState.installedApps) {
        uiState.installedApps.groupingBy { it.appName }.eachCount().filterValues { it > 1 }.keys
    }
    val eligibleFilteredApps = remember(uiState.filteredApps, uiState.selectedPackages, showSelectedOnly) {
        uiState.filteredApps.filter { app ->
            app.isEligible && (!showSelectedOnly || uiState.selectedPackages.contains(app.packageName))
        }
    }
    val protectedFilteredApps = remember(uiState.filteredApps, showSelectedOnly) {
        if (showSelectedOnly) emptyList() else uiState.filteredApps.filter { !it.isEligible }
    }
    val showQuickControls = onModeSelect != null || onDurationSelect != null || onToggleStrictMode != null

    val isStopwatch = uiState.selectedSessionMode == SessionMode.STOPWATCH
    val dialDisplayTime = remember(uiState.selectedSessionMode, uiState.selectedDurationSeconds) {
        if (uiState.selectedSessionMode == SessionMode.STOPWATCH) {
            "00:00"
        } else {
            val mins = (uiState.selectedDurationSeconds / 60L).coerceAtLeast(1L)
            String.format(Locale.US, "%02d:00", mins)
        }
    }
    val dialPreviewFraction = remember(uiState.selectedSessionMode, uiState.selectedDurationSeconds) {
        if (uiState.selectedSessionMode == SessionMode.STOPWATCH) {
            0.25f
        } else {
            (uiState.selectedDurationSeconds / 3600f).coerceIn(0.08f, 1f)
        }
    }
    val sessionSummaryMeta = remember(
        uiState.selectedSessionMode,
        uiState.selectedBreakSeconds,
        uiState.selectedCycles,
        uiState.selectedPackages.size
    ) {
        buildString {
            append(if (uiState.selectedSessionMode == SessionMode.STOPWATCH) "Open count-up" else "Countdown")
            if (uiState.selectedSessionMode == SessionMode.COUNTDOWN && uiState.selectedCycles > 1) {
                append(" · ${uiState.selectedCycles} rounds")
            }
            if (uiState.selectedBreakSeconds > 0L) {
                append(" · ${uiState.selectedBreakSeconds / 60L}m break")
            }
            if (uiState.selectedPackages.isNotEmpty()) {
                append(" · ${uiState.selectedPackages.size} ${if (uiState.selectedPackages.size == 1) "app" else "apps"}")
            }
        }
    }

    val goal = uiState.dailyGoalProgress
    val goalFraction = (goal.completedMinutes.toFloat() / goal.targetMinutes.coerceAtLeast(1)).coerceIn(0f, 1f)
    val dialRingColor = if (uiState.strictMode && !isStopwatch) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.primary
    }

    // Container-adaptive non-overlapping layout: scrollable content takes weight(1f), docked action bar sits cleanly beneath.
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(bottom = bottomContentPadding)
    ) {
        val isUltraCompactHeight = maxHeight < 500.dp
        val isCompactHeight = maxHeight < 580.dp
        val dialDiameter = when {
            isUltraCompactHeight -> 92.dp
            isCompactHeight -> 128.dp
            else -> 164.dp
        }
        val dialFontSize = when {
            isUltraCompactHeight -> 21.sp
            isCompactHeight -> 28.sp
            else -> 36.sp
        }

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = ZuneshaTokens.ContentMaxWidth)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = ZuneshaTokens.ScreenHorizontalPadding,
                    end = ZuneshaTokens.ScreenHorizontalPadding,
                    top = if (isCompactHeight) 2.dp else 6.dp,
                    bottom = 20.dp
                ),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                // 1. Clean Editorial Title + Lightweight Borderless Daily Goal Indicator
                item(key = "focus_editorial_header") {
                    AppleEditorialHeader(
                        title = "Focus",
                        trailing = {
                            Row(
                                modifier = Modifier.testTag("focus_home_goal_pill"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AppleProgressRing(
                                    progress = goalFraction,
                                    ringColor = if (goal.isGoalMet) ext.successAccent else MaterialTheme.colorScheme.primary,
                                    size = 16.dp,
                                    strokeWidth = 2.4.dp
                                )
                                Text(
                                    text = "${goal.completedMinutes}/${goal.targetMinutes}m",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontSize = 13.5.sp,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (goal.isGoalMet) ext.successAccent else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    )
                    Spacer(
                        modifier = Modifier.height(
                            when {
                                isUltraCompactHeight -> 4.dp
                                isCompactHeight -> 10.dp
                                else -> 16.dp
                            }
                        )
                    )
                }

                // 2. Open-Canvas Minimalist Focus Timer Stage (NO Card Box, NO Borders!)
                item(key = "focus_home_overview") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("focus_home_summary_card"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        ApplePrecisionDial(
                            primaryText = dialDisplayTime,
                            secondaryText = if (isUltraCompactHeight) "" else if (isStopwatch) "STOPWATCH" else "MINUTES",
                            progress = dialPreviewFraction,
                            ringColor = dialRingColor,
                            isIndeterminateSweep = isStopwatch,
                            modifier = Modifier.fillMaxWidth(),
                            maxDiameter = dialDiameter,
                            minDiameter = if (isUltraCompactHeight) 84.dp else 120.dp,
                            strokeWidth = when {
                                isUltraCompactHeight -> 3.5.dp
                                isCompactHeight -> 4.5.dp
                                else -> 5.dp
                            },
                            primaryTextStyle = MaterialTheme.typography.displayMedium.copy(
                                fontSize = dialFontSize,
                                lineHeight = dialFontSize * 1.12f,
                                letterSpacing = (-0.9).sp
                            ),
                            showTicks = !isUltraCompactHeight,
                            showGlassBezel = false
                        )

                        Spacer(
                            modifier = Modifier.height(
                                when {
                                    isUltraCompactHeight -> 4.dp
                                    isCompactHeight -> 8.dp
                                    else -> 10.dp
                                }
                            )
                        )

                        // Unified quiet status row + inline Strict Mode toggle
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = sessionSummaryMeta,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (onToggleStrictMode != null) {
                                val strictEnabled = !isStopwatch
                                val strictActive = uiState.strictMode && strictEnabled
                                Surface(
                                    onClick = { onToggleStrictMode(!uiState.strictMode) },
                                    enabled = strictEnabled,
                                    shape = RoundedCornerShape(50),
                                    color = when {
                                        !strictEnabled -> ext.softFill.copy(alpha = 0.55f)
                                        strictActive -> MaterialTheme.colorScheme.errorContainer
                                        else -> ext.groupedInsetSurface
                                    },
                                    modifier = Modifier.testTag("home_strict_chip")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Lock,
                                            contentDescription = null,
                                            tint = when {
                                                !strictEnabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                                strictActive -> MaterialTheme.colorScheme.error
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = if (strictActive) "Strict On" else "Strict",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = when {
                                                !strictEnabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                                strictActive -> MaterialTheme.colorScheme.onErrorContainer
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            } else if (uiState.strictMode && !isStopwatch) {
                                AppleStatusPill(
                                    text = "Strict",
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                    icon = Icons.Default.Lock
                                )
                            }
                        }

                        // Simplified, calm inline timer controls (no nested cards or borders)
                        if (showQuickControls) {
                            Spacer(
                                modifier = Modifier.height(
                                    when {
                                        isUltraCompactHeight -> 6.dp
                                        isCompactHeight -> 10.dp
                                        else -> 14.dp
                                    }
                                )
                            )

                            Column(
                                modifier = Modifier
                                    .widthIn(max = 380.dp)
                                    .fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(
                                    when {
                                        isUltraCompactHeight -> 4.dp
                                        isCompactHeight -> 6.dp
                                        else -> 8.dp
                                    }
                                )
                            ) {
                                if (onModeSelect != null) {
                                    AppleSegmentedControl(
                                        options = listOf(
                                            SegmentedOption(SessionMode.COUNTDOWN, "Timer", testTag = "home_mode_countdown_chip"),
                                            SegmentedOption(SessionMode.STOPWATCH, "Stopwatch", testTag = "home_mode_stopwatch_chip")
                                        ),
                                        selectedValue = uiState.selectedSessionMode,
                                        onSelect = onModeSelect
                                    )
                                }

                                // Clean borderless 5-stop duration selector
                                if (onDurationSelect != null && !isStopwatch) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        durationPresets.forEach { (sec, label) ->
                                            val isSelected = uiState.selectedDurationSeconds == sec
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(
                                                        min = when {
                                                            isUltraCompactHeight -> 30.dp
                                                            isCompactHeight -> 34.dp
                                                            else -> 38.dp
                                                        }
                                                    )
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(
                                                        if (isSelected) MaterialTheme.colorScheme.primary
                                                        else Color.Transparent
                                                    )
                                                    .clickable { onDurationSelect(sec) }
                                                    .semantics { selected = isSelected }
                                                    .testTag("home_duration_chip_$sec"),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelLarge.copy(
                                                        fontSize = 13.5.sp,
                                                        fontFeatureSettings = "tnum"
                                                    ),
                                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                                    color = if (isSelected) {
                                                        MaterialTheme.colorScheme.onPrimary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(
                        modifier = Modifier.height(
                            when {
                                isUltraCompactHeight -> 6.dp
                                isCompactHeight -> 12.dp
                                else -> 18.dp
                            }
                        )
                    )
                    AppleHairlineDivider()
                    Spacer(
                        modifier = Modifier.height(
                            when {
                                isUltraCompactHeight -> 6.dp
                                isCompactHeight -> 12.dp
                                else -> 16.dp
                            }
                        )
                    )
                }

            // 3. Apps Section Header + Borderless Spotlight Search + Minimal Selected-App Strip
            item(key = "focus_app_search") {
                Column(verticalArrangement = Arrangement.spacedBy(if (isUltraCompactHeight) 6.dp else 10.dp)) {
                    AppleSettingsSectionLabel(
                        text = if (uiState.selectedPackages.isEmpty()) {
                            "Block Apps"
                        } else {
                            "Apps (${uiState.selectedPackages.size})"
                        },
                        trailing = if (uiState.selectedPackages.isNotEmpty()) {
                            {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        onClick = { showSelectedOnly = !showSelectedOnly },
                                        shape = RoundedCornerShape(50),
                                        color = if (showSelectedOnly) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            ext.groupedInsetSurface
                                        },
                                        modifier = Modifier.testTag("filter_selected_apps_chip")
                                    ) {
                                        Text(
                                            text = if (showSelectedOnly) "Selected Only" else "Selected",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (showSelectedOnly) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                    TextButton(
                                        onClick = onClearSelection,
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                        modifier = Modifier.heightIn(min = 32.dp)
                                    ) {
                                        Text(
                                            text = "Clear",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.error,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        } else {
                            null
                        }
                    )

                    AppleSoftSearchField(
                        value = uiState.searchQuery,
                        onValueChange = onSearchChange,
                        placeholderText = "Search apps",
                        modifier = Modifier.testTag("app_search_field")
                    )

                    if (selectedAppsByPkg.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            selectedAppsByPkg.forEach { selectedApp ->
                                Surface(
                                    onClick = { onTogglePackage(selectedApp.packageName) },
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 6.dp, end = 9.dp, top = 5.dp, bottom = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        ZuneshaAppIcon(
                                            packageName = selectedApp.packageName,
                                            appName = selectedApp.appName,
                                            icon = selectedApp.icon,
                                            size = 18.dp,
                                            cornerRadius = 5.dp
                                        )
                                        Text(
                                            text = selectedApp.appName,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Remove ${selectedApp.appName}",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            // 4. Open, Borderless Native App Selection List (Zero stacked cards!)
            if (uiState.isLoadingApps) {
                item(key = "apps_loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 2.5.dp
                        )
                    }
                }
            } else if (eligibleFilteredApps.isEmpty() && protectedFilteredApps.isEmpty()) {
                item(key = "apps_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.SearchOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (showSelectedOnly) "No matching selected apps" else "No apps found",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (showSelectedOnly) {
                                "Clear your filter or search to browse all installed apps."
                            } else {
                                "Try a different search term to find your apps."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (uiState.searchQuery.isNotBlank() || showSelectedOnly) {
                            Spacer(modifier = Modifier.height(10.dp))
                            TextButton(
                                onClick = {
                                    if (uiState.searchQuery.isNotBlank()) onSearchChange("")
                                    showSelectedOnly = false
                                }
                            ) {
                                Text("Reset filters", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            } else {
                itemsIndexed(
                    items = eligibleFilteredApps,
                    key = { _, app -> app.packageName }
                ) { index, app ->
                    OpenAppSelectionRow(
                        app = app,
                        isSelected = uiState.selectedPackages.contains(app.packageName),
                        showPackageName = app.appName in duplicateAppNames,
                        showDivider = index < eligibleFilteredApps.lastIndex,
                        onToggle = { onTogglePackage(app.packageName) }
                    )
                }

                if (protectedFilteredApps.isNotEmpty()) {
                    item(key = "protected_apps_header") {
                        Spacer(modifier = Modifier.height(22.dp))
                        AppleSettingsSectionLabel(text = "Protected System Apps")
                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    itemsIndexed(
                        items = protectedFilteredApps,
                        key = { _, app -> "sys_${app.packageName}" }
                    ) { index, app ->
                        OpenAppSelectionRow(
                            app = app,
                            isSelected = uiState.selectedPackages.contains(app.packageName),
                            showPackageName = app.appName in duplicateAppNames,
                            showDivider = index < protectedFilteredApps.lastIndex,
                            onToggle = { onTogglePackage(app.packageName) }
                        )
                    }
                }
            }
        }

        // Dedicated non-overlapping docked Start Focus footer bar (never covers a single app row)
        ZuneshaFocusActionDock(
            selectedCount = uiState.selectedPackages.size,
            sessionSummaryText = sessionSummaryMeta,
            backdrop = null,
            onConfigureSession = onConfigureSession,
            onStartSession = onStartSession
        )
        }
    }
}

/**
 * Clean, open-canvas native application selection row.
 * Zero outer card boxes or glass borders — just crisp icon, clean typography,
 * refined selection circle, and whisper-thin inset hairline divider.
 */
@Composable
private fun OpenAppSelectionRow(
    app: InstalledApp,
    isSelected: Boolean,
    showPackageName: Boolean,
    showDivider: Boolean,
    onToggle: () -> Unit
) {
    val capabilities = rememberLiquidGlassCapabilities()
    val canToggle = app.isEligible || isSelected
    val checkFillColor by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
        animationSpec = if (capabilities.isReducedMotion) tween(0) else tween(ZuneshaTokens.MotionFast),
        label = "appCheckFill"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("app_row_${app.packageName}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = ZuneshaTokens.RowMinHeight)
                .clickable(enabled = canToggle) { onToggle() }
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ZuneshaAppIcon(
                packageName = app.packageName,
                appName = app.appName,
                icon = app.icon,
                size = ZuneshaTokens.AppIconSize,
                cornerRadius = ZuneshaTokens.RadiusSmall,
                isEligible = app.isEligible
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.appName,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = if (canToggle) {
                        MaterialTheme.colorScheme.onBackground
                    } else {
                        MaterialTheme.colorScheme.onBackground.copy(alpha = 0.45f)
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!app.isEligible) {
                    val isFinancialOrAuth = com.example.appblock.data.ProtectedAppsPolicy
                        .isProtectedFinancialOrAuthPackage(app.packageName)
                    val protectedLabel = when {
                        isFinancialOrAuth && isSelected -> "Protected payment / banking app — tap to remove"
                        isFinancialOrAuth -> "Protected payment / banking app (not blockable)"
                        isSelected -> "Protected system app — tap to remove"
                        else -> "Protected system app (not blockable)"
                    }
                    Text(
                        text = protectedLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else if (showPackageName) {
                    Text(
                        text = app.packageName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Surface(
                onClick = { if (canToggle) onToggle() },
                enabled = canToggle,
                shape = CircleShape,
                color = checkFillColor,
                border = if (isSelected) {
                    null
                } else {
                    BorderStroke(
                        width = 1.4.dp,
                        color = if (canToggle) {
                            MaterialTheme.colorScheme.outline
                        } else {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.32f)
                        }
                    )
                },
                modifier = Modifier
                    .size(23.dp)
                    .semantics {
                        contentDescription = if (isSelected) "Deselect ${app.appName}" else "Select ${app.appName}"
                        role = Role.Checkbox
                        toggleableState = ToggleableState(isSelected)
                    }
                    .testTag("app_checkbox_${app.packageName}")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = isSelected,
                        enter = if (capabilities.isReducedMotion) fadeIn(tween(0)) else scaleIn(tween(140)) + fadeIn(tween(140)),
                        exit = if (capabilities.isReducedMotion) fadeOut(tween(0)) else scaleOut(tween(110)) + fadeOut(tween(110))
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }

        if (showDivider) {
            AppleHairlineDivider(startIndent = 52.dp)
        }
    }
}

// ====================================================================
// SCREEN 3: Minimalist Apple Focus Mode Configuration Screen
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
    val isStopwatch = uiState.selectedSessionMode == SessionMode.STOPWATCH
    val durationPresets = listOf(
        Pair(60L, "1 min"),
        Pair(300L, "5 min"),
        Pair(900L, "15 min"),
        Pair(1500L, "25 min"),
        Pair(3600L, "60 min")
    )
    val breakPresets = listOf(
        Pair(0L, "None"),
        Pair(60L, "1m"),
        Pair(300L, "5m"),
        Pair(600L, "10m")
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(bottom = bottomContentPadding),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = ZuneshaTokens.ContentMaxWidth)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = ZuneshaTokens.ScreenHorizontalPadding,
                    end = ZuneshaTokens.ScreenHorizontalPadding,
                    top = 2.dp,
                    bottom = 20.dp
                ),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Top Back Navigation + Editorial Header
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onBackToApps() }
                        .padding(end = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to app selection",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${uiState.selectedPackages.size} ${if (uiState.selectedPackages.size == 1) "app" else "apps"} selected",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                AppleEditorialHeader(
                    title = "Configure",
                    subtitle = "Tailor timer rhythm, strict protection, and session notes."
                )
            }

            // Visual Rhythm Timeline Preview (Countdown mode)
            if (!isStopwatch) {
                val focusMin = (uiState.selectedDurationSeconds / 60L).coerceAtLeast(1L)
                val breakMin = uiState.selectedBreakSeconds / 60L
                val totalMin = focusMin * uiState.selectedCycles + breakMin * uiState.selectedCycles
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${focusMin}m focus" +
                                (if (breakMin > 0L) " · ${breakMin}m break" else "") +
                                (if (uiState.selectedCycles > 1) " × ${uiState.selectedCycles}" else ""),
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "$totalMin min total",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(ext.softFill),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        repeat(uiState.selectedCycles.coerceIn(1, 4)) {
                            Box(
                                modifier = Modifier
                                    .weight(focusMin.toFloat().coerceAtLeast(1f))
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .background(
                                        if (uiState.strictMode) MaterialTheme.colorScheme.error
                                        else MaterialTheme.colorScheme.primary
                                    )
                            )
                            if (breakMin > 0L) {
                                Box(
                                    modifier = Modifier
                                        .weight(breakMin.toFloat().coerceAtLeast(0.5f))
                                        .fillMaxHeight()
                                        .clip(CircleShape)
                                        .background(ext.successAccent)
                                )
                            }
                        }
                    }
                }
            }

            // Mode Segmented Control
            AppleSegmentedControl(
                options = listOf(
                    SegmentedOption(SessionMode.COUNTDOWN, "Countdown", testTag = "mode_countdown_chip"),
                    SegmentedOption(SessionMode.STOPWATCH, "Stopwatch", testTag = "mode_stopwatch_chip")
                ),
                selectedValue = uiState.selectedSessionMode,
                onSelect = onModeSelect
            )

            // Section 1: Timing & Rhythm (Open Canvas + Clean Hairlines — No Nested Cards!)
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                AppleSettingsSectionLabel(text = "Timing & Rhythm")

                if (!isStopwatch) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Focus Duration",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            durationPresets.forEach { (seconds, _) ->
                                val compactLabel = "${seconds / 60}m"
                                val isSelected = uiState.selectedDurationSeconds == seconds
                                Surface(
                                    onClick = { onDurationSelect(seconds) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        ext.groupedInsetSurface
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 42.dp)
                                        .semantics { selected = isSelected }
                                        .testTag("duration_button_$seconds")
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 9.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = compactLabel,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontSize = 14.sp,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Stopwatch counts focus time upward until you finish. Selected apps stay blocked while running and unlock during pauses or breaks.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                AppleHairlineDivider()

                // Break interval
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Break After Round",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        breakPresets.forEach { (sec, label) ->
                            val isSelected = uiState.selectedBreakSeconds == sec
                            Surface(
                                onClick = { onBreakSelect(sec) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    ext.groupedInsetSurface
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 42.dp)
                                    .semantics { selected = isSelected }
                                    .testTag("break_chip_$sec")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 9.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.5.sp),
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }

                if (!isStopwatch) {
                    AppleHairlineDivider()

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Focus Rounds",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        AppleSegmentedControl(
                            options = listOf(1, 2, 3, 4).map { count ->
                                SegmentedOption(count, "${count}x", testTag = "cycles_chip_$count")
                            },
                            selectedValue = uiState.selectedCycles,
                            onSelect = onCyclesSelect,
                            trackColor = ext.groupedInsetSurface
                        )
                    }
                }
            }

            AppleHairlineDivider()

            // Section 2: Commitment & Protection (Clean Inset Tonal Group)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AppleSettingsSectionLabel(text = "Commitment & Protection")
                AppleInsetListContainer {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(
                                        (if (uiState.strictMode) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                                            .copy(alpha = 0.12f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = if (uiState.strictMode) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Strict Mode",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (isStopwatch) "Countdown only" else "Lock until session finishes",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        AppleSwitch(
                            checked = uiState.strictMode,
                            enabled = !isStopwatch,
                            onCheckedChange = onToggleStrictMode,
                            checkedTrackColor = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .semantics { contentDescription = "Strict Mode" }
                                .testTag("strict_mode_switch")
                        )
                    }

                    if (uiState.strictMode) {
                        AppleHairlineDivider(startIndent = 62.dp)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(
                                        (if (uiState.isOverlayPermissionGranted) ext.successAccent else ext.warningAccent)
                                            .copy(alpha = 0.12f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Layers,
                                    contentDescription = null,
                                    tint = if (uiState.isOverlayPermissionGranted) ext.successAccent else ext.warningAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (uiState.isOverlayPermissionGranted) {
                                        "Window overlay active"
                                    } else {
                                        "Optional window overlay"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (uiState.isOverlayPermissionGranted) {
                                        "Covers split-screen and floating windows"
                                    } else {
                                        "Optional: enables split-screen and floating-window blocking"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!uiState.isOverlayPermissionGranted) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Button(
                                    onClick = onGrantOverlayPermission,
                                    shape = RoundedCornerShape(50),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ext.softFill,
                                        contentColor = MaterialTheme.colorScheme.onSurface
                                    ),
                                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                                ) {
                                    Text("Enable", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                }
                            } else {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Ready",
                                    tint = ext.successAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        AppleHairlineDivider(startIndent = 62.dp)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(ext.successAccent.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Security,
                                    contentDescription = null,
                                    tint = ext.successAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "In-app Strict Mode lock",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Locks in-app pause & cancel; Android Settings remain accessible",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Ready",
                                tint = ext.successAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Text(
                    text = if (isStopwatch) {
                        "Strict Mode is unavailable in Stopwatch mode because it requires a fixed end time."
                    } else {
                        "When Strict Mode is enabled, in-app pausing, editing blocked apps, and early cancellation stay locked until all rounds finish. Android Settings always remain accessible."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            // Section 3: Session Details (Optional)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AppleSettingsSectionLabel(text = "Session Details (Optional)")
                AppleInsetListContainer {
                    TextField(
                        value = uiState.sessionNameDraft,
                        onValueChange = onSessionNameChange,
                        placeholder = { Text("Session name (e.g. Deep Work)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        )
                    )
                    AppleHairlineDivider(startIndent = 16.dp)
                    TextField(
                        value = uiState.sessionNoteDraft,
                        onValueChange = onNoteChange,
                        placeholder = { Text("Goal or note for this session") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        )
                    )
                    AppleHairlineDivider(startIndent = 16.dp)
                    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        TagSelectorRow(
                            selectedTags = uiState.sessionTagsDraft,
                            onToggleTag = onToggleTag
                        )
                    }
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !uiState.canScheduleExactAlarms) {
                Text(
                    text = "Without exact alarms permission, background timer completion may be slightly delayed.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }

        if (uiState.showOverlayPermissionPrompt) {
            AlertDialog(
                onDismissRequest = onDismissOverlayPrompt,
                containerColor = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(ZuneshaTokens.RadiusHero),
                icon = { Icon(Icons.Default.Layers, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                title = { Text("Display Over Other Apps Required", fontWeight = FontWeight.SemiBold) },
                text = {
                    Text(
                        "Strict Mode requires Display Over Other Apps permission to cover blocked apps in split-screen and floating windows."
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onDismissOverlayPrompt()
                            onGrantOverlayPermission()
                        },
                        shape = RoundedCornerShape(ZuneshaTokens.RadiusButton),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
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

        // Clean docked non-overlapping Start Session CTA footer
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AppleHairlineDivider()
            Box(
                modifier = Modifier
                    .widthIn(max = ZuneshaTokens.ContentMaxWidth)
                    .fillMaxWidth()
                    .padding(horizontal = ZuneshaTokens.ScreenHorizontalPadding, vertical = 12.dp)
            ) {
                val startSetupInteraction = remember { MutableInteractionSource() }
                Button(
                    onClick = onStartSession,
                    interactionSource = startSetupInteraction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .glassPressScale(startSetupInteraction)
                        .testTag("start_block_button"),
                    shape = RoundedCornerShape(ZuneshaTokens.RadiusButton),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Start Focus Session",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp
                    )
                }
            }
        }
    }
}
