package com.example.appblock

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.appblock.data.BlockPreferences
import com.example.appblock.domain.DailyGoalProgress
import com.example.appblock.domain.FocusSessionManager
import com.example.appblock.model.AppDailyLimit
import com.example.appblock.model.AppUsageSummary
import com.example.appblock.model.BlockReason
import com.example.appblock.model.FocusSchedule
import com.example.appblock.model.FocusSession
import com.example.appblock.model.InstalledApp
import com.example.appblock.model.ScreenTimeDashboardState
import com.example.appblock.model.SessionHistoryEntry
import com.example.appblock.model.SessionMode
import com.example.appblock.model.SessionOutcome
import com.example.appblock.model.SessionPhase
import com.example.appblock.model.SessionStatus
import com.example.appblock.ui.AccessibilitySetupScreen
import com.example.appblock.ui.ActiveSessionScreen
import com.example.appblock.ui.AppScreen
import com.example.appblock.ui.BlockScreenContent
import com.example.appblock.ui.BlockUiState
import com.example.appblock.ui.FocusAmbientBackdropLayer
import com.example.appblock.ui.FocusSchedulesScreen
import com.example.appblock.ui.HistoryAndGoalsScreen
import com.example.appblock.ui.LiquidGlassTier
import com.example.appblock.ui.LocalLiquidGlassOverride
import com.example.appblock.ui.ScreenTimeAndLimitsScreen
import com.example.appblock.ui.SelectAppsScreen
import com.example.appblock.ui.SessionSetupScreen
import com.example.appblock.ui.ZuneshaGlassBottomBar
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [34])
class UiPolishVisualAuditTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun coloredDrawable(hex: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 24f
            setColor(hex)
            setSize(96, 96)
        }
    }

    private fun sampleApps(): List<InstalledApp> = listOf(
        InstalledApp("com.google.android.youtube", "YouTube", coloredDrawable(Color.parseColor("#FF0000")), isEligible = true),
        InstalledApp("com.instagram.android", "Instagram", coloredDrawable(Color.parseColor("#E1306C")), isEligible = true),
        InstalledApp("com.reddit.frontpage", "Reddit", coloredDrawable(Color.parseColor("#FF4500")), isEligible = true),
        InstalledApp("com.zhiliaoapp.musically", "TikTok", coloredDrawable(Color.parseColor("#111111")), isEligible = true),
        InstalledApp("com.spotify.music", "Spotify", coloredDrawable(Color.parseColor("#1DB954")), isEligible = true),
        InstalledApp("com.android.settings", "Settings", coloredDrawable(Color.parseColor("#6B7280")), isEligible = false)
    )

    private fun sampleUiState(): BlockUiState {
        val apps = sampleApps()
        val now = 1_730_000_000_000L
        return BlockUiState(
            currentScreen = AppScreen.SELECT_APPS,
            installedApps = apps,
            filteredApps = apps,
            selectedPackages = setOf("com.google.android.youtube", "com.instagram.android"),
            selectedDurationSeconds = 1500L,
            selectedSessionMode = SessionMode.COUNTDOWN,
            strictMode = false,
            isAccessibilityEnabled = true,
            isOverlayPermissionGranted = true,
            hasNotificationPermission = true,
            canScheduleExactAlarms = true,
            dailyGoalProgress = DailyGoalProgress(
                dateKey = "2026-12-10",
                targetMinutes = 60,
                completedFocusMillis = 35 * 60_000L
            ),
            sessionHistory = listOf(
                SessionHistoryEntry(
                    id = "hist-1",
                    sessionId = "sess-1",
                    sessionName = "Deep Work",
                    mode = SessionMode.COUNTDOWN,
                    outcome = SessionOutcome.COMPLETED,
                    startedAtMillis = now - 3_600_000L,
                    endedAtMillis = now - 2_100_000L,
                    plannedDurationSeconds = 1500L,
                    breakDurationSeconds = 300L,
                    totalCycles = 1,
                    completedCycles = 1,
                    focusMillis = 25 * 60_000L,
                    pausedMillis = 0L,
                    breakMillis = 0L,
                    strictMode = true,
                    blockedPackages = setOf("com.google.android.youtube", "com.instagram.android"),
                    primaryPackage = "com.google.android.youtube",
                    primaryAppLabel = "YouTube",
                    note = "Finished architecture review without distractions",
                    tags = setOf("Work", "Deep Focus")
                ),
                SessionHistoryEntry(
                    id = "hist-2",
                    sessionId = "sess-2",
                    sessionName = "Morning Reading",
                    mode = SessionMode.STOPWATCH,
                    outcome = SessionOutcome.CANCELLED,
                    startedAtMillis = now - 10_800_000L,
                    endedAtMillis = now - 10_200_000L,
                    plannedDurationSeconds = 0L,
                    breakDurationSeconds = 0L,
                    totalCycles = 1,
                    completedCycles = 0,
                    focusMillis = 10 * 60_000L,
                    pausedMillis = 90_000L,
                    breakMillis = 0L,
                    strictMode = false,
                    blockedPackages = setOf("com.reddit.frontpage"),
                    primaryPackage = "com.reddit.frontpage",
                    primaryAppLabel = "Reddit",
                    note = "",
                    tags = setOf("Reading")
                )
            ),
            screenTimeDashboard = ScreenTimeDashboardState(
                hasUsageAccess = true,
                totalScreenTimeMillis = 152 * 60_000L,
                appUsages = listOf(
                    AppUsageSummary("com.google.android.youtube", "YouTube", 54 * 60_000L),
                    AppUsageSummary("com.instagram.android", "Instagram", 38 * 60_000L),
                    AppUsageSummary("com.reddit.frontpage", "Reddit", 24 * 60_000L),
                    AppUsageSummary("com.spotify.music", "Spotify", 16 * 60_000L),
                    AppUsageSummary("com.zhiliaoapp.musically", "TikTok", 20 * 60_000L)
                )
            ),
            appDailyLimits = listOf(
                AppDailyLimit(
                    packageName = "com.google.android.youtube",
                    appName = "YouTube",
                    dailyLimitMinutes = 60,
                    reminderPercent = 80,
                    emergencyUnlockMinutes = 5,
                    emergencyUsesPerDay = 2
                ),
                AppDailyLimit(
                    packageName = "com.instagram.android",
                    appName = "Instagram",
                    dailyLimitMinutes = 30,
                    reminderPercent = 80,
                    emergencyUnlockMinutes = 5,
                    emergencyUsesPerDay = 1
                )
            ),
            focusSchedules = listOf(
                FocusSchedule(
                    id = "sched-1",
                    name = "Morning Deep Work",
                    daysOfWeek = setOf(1, 2, 3, 4, 5),
                    startHour = 9,
                    startMinute = 0,
                    durationMinutes = 45,
                    breakMinutes = 5,
                    cycles = 2,
                    strictMode = true,
                    packages = setOf("com.google.android.youtube", "com.instagram.android", "com.reddit.frontpage"),
                    enabled = true
                ),
                FocusSchedule(
                    id = "sched-2",
                    name = "Evening Wind-Down",
                    daysOfWeek = setOf(1, 2, 3, 4, 5, 6, 7),
                    startHour = 21,
                    startMinute = 30,
                    durationMinutes = 30,
                    breakMinutes = 0,
                    cycles = 1,
                    strictMode = false,
                    packages = setOf("com.zhiliaoapp.musically", "com.instagram.android"),
                    enabled = false
                )
            )
        )
    }

    @Test
    fun audit_focus_dashboard_light() {
        val state = sampleUiState()
        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = false, dynamicColor = false) {
                CompositionLocalProvider(LocalLiquidGlassOverride provides LiquidGlassTier.TONAL_FALLBACK) {
                    FocusAmbientBackdropLayer(modifier = Modifier.fillMaxSize()) {
                        SelectAppsScreen(
                            uiState = state,
                            onSearchChange = {},
                            onTogglePackage = {},
                            onClearSelection = {},
                            onConfigureSession = {},
                            onStartSession = {},
                            onDurationSelect = {},
                            onModeSelect = {},
                            onToggleStrictMode = {},
                            bottomContentPadding = 57.dp
                        )
                        Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                            ZuneshaGlassBottomBar(
                                currentScreen = AppScreen.SELECT_APPS,
                                onNavigate = {},
                                backdrop = null
                            )
                        }
                    }
                }
            }
        }
        composeTestRule.onNodeWithTag("focus_home_summary_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("filter_selected_apps_chip").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage("build/outputs/roborazzi/audit_01_dashboard_light.png")
    }

    @Test
    fun audit_focus_dashboard_dark() {
        val state = sampleUiState().copy(strictMode = true)
        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = true, dynamicColor = false) {
                CompositionLocalProvider(LocalLiquidGlassOverride provides LiquidGlassTier.TONAL_FALLBACK) {
                    FocusAmbientBackdropLayer(modifier = Modifier.fillMaxSize()) {
                        SelectAppsScreen(
                            uiState = state,
                            onSearchChange = {},
                            onTogglePackage = {},
                            onClearSelection = {},
                            onConfigureSession = {},
                            onStartSession = {},
                            onDurationSelect = {},
                            onModeSelect = {},
                            onToggleStrictMode = {},
                            bottomContentPadding = 57.dp
                        )
                        Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                            ZuneshaGlassBottomBar(
                                currentScreen = AppScreen.SELECT_APPS,
                                onNavigate = {},
                                backdrop = null
                            )
                        }
                    }
                }
            }
        }
        composeTestRule.onRoot().captureRoboImage("build/outputs/roborazzi/audit_02_dashboard_dark.png")
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi", sdk = [34])
    fun audit_focus_dashboard_compact_large_font() {
        val state = sampleUiState()
        composeTestRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(baseDensity.density, fontScale = 1.3f),
                LocalLiquidGlassOverride provides LiquidGlassTier.TONAL_FALLBACK
            ) {
                MyApplicationTheme(darkTheme = false, dynamicColor = false) {
                    FocusAmbientBackdropLayer(modifier = Modifier.fillMaxSize()) {
                        SelectAppsScreen(
                            uiState = state,
                            onSearchChange = {},
                            onTogglePackage = {},
                            onClearSelection = {},
                            onConfigureSession = {},
                            onStartSession = {},
                            onDurationSelect = {},
                            onModeSelect = {},
                            onToggleStrictMode = {},
                            bottomContentPadding = 57.dp
                        )
                        Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                            ZuneshaGlassBottomBar(
                                currentScreen = AppScreen.SELECT_APPS,
                                onNavigate = {},
                                backdrop = null
                            )
                        }
                    }
                }
            }
        }
        composeTestRule.onNodeWithTag("app_search_field").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage("build/outputs/roborazzi/audit_03_dashboard_compact_320dp.png")
    }

    @Test
    fun audit_active_session_light() {
        val baseState = sampleUiState().copy(
            currentScreen = AppScreen.ACTIVE_SESSION,
            session = FocusSession(
                sessionId = "active-1",
                status = SessionStatus.ACTIVE,
                mode = SessionMode.COUNTDOWN,
                phase = SessionPhase.FOCUS,
                sessionName = "Deep Work",
                blockedPackages = setOf("com.google.android.youtube", "com.instagram.android", "com.reddit.frontpage"),
                startTimeMillis = System.currentTimeMillis() - 600_000L,
                endTimeMillis = System.currentTimeMillis() + 900_000L,
                totalDurationSeconds = 1500L,
                currentCycle = 1,
                totalCycles = 3,
                strictMode = false
            ),
            remainingSeconds = 900L,
            elapsedFocusSeconds = 600L,
            elapsedPausedSeconds = 0L,
            elapsedBreakSeconds = 0L
        )
        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = false, dynamicColor = false) {
                FocusAmbientBackdropLayer(
                    modifier = Modifier.fillMaxSize(),
                    accentTint = MaterialTheme.colorScheme.primary
                ) {
                    ActiveSessionScreen(
                        uiState = baseState,
                        onCancelSession = {}
                    )
                }
            }
        }
        composeTestRule.onNodeWithTag("countdown_timer_text").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage("build/outputs/roborazzi/audit_04_active_session_light.png")
    }

    @Test
    fun audit_active_session_dark() {
        val baseState = sampleUiState().copy(
            currentScreen = AppScreen.ACTIVE_SESSION,
            session = FocusSession(
                sessionId = "active-2",
                status = SessionStatus.ACTIVE,
                mode = SessionMode.COUNTDOWN,
                phase = SessionPhase.FOCUS,
                sessionName = "Deep Work",
                blockedPackages = setOf("com.google.android.youtube", "com.instagram.android", "com.reddit.frontpage"),
                startTimeMillis = System.currentTimeMillis() - 600_000L,
                endTimeMillis = System.currentTimeMillis() + 900_000L,
                totalDurationSeconds = 1500L,
                currentCycle = 1,
                totalCycles = 3,
                strictMode = true
            ),
            remainingSeconds = 900L,
            elapsedFocusSeconds = 600L,
            elapsedPausedSeconds = 0L,
            elapsedBreakSeconds = 0L
        )
        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = true, dynamicColor = false) {
                FocusAmbientBackdropLayer(
                    modifier = Modifier.fillMaxSize(),
                    accentTint = MaterialTheme.colorScheme.error
                ) {
                    ActiveSessionScreen(
                        uiState = baseState,
                        onCancelSession = {}
                    )
                }
            }
        }
        composeTestRule.onNodeWithTag("countdown_timer_text").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage("build/outputs/roborazzi/audit_04b_active_session_dark.png")
    }

    @Test
    fun audit_session_setup_light() {
        val state = sampleUiState()
        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = false, dynamicColor = false) {
                FocusAmbientBackdropLayer(modifier = Modifier.fillMaxSize()) {
                    SessionSetupScreen(
                        uiState = state,
                        onDurationSelect = {},
                        onToggleStrictMode = {},
                        onStartSession = {},
                        onBackToApps = {}
                    )
                }
            }
        }
        composeTestRule.onNodeWithTag("start_block_button").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage("build/outputs/roborazzi/audit_05_session_setup_light.png")
    }

    @Test
    fun audit_block_shield_light() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val now = System.currentTimeMillis()
        val prefs = BlockPreferences(context)
        prefs.saveSession(
            FocusSession(
                sessionId = "shield-1",
                status = SessionStatus.ACTIVE,
                mode = SessionMode.COUNTDOWN,
                phase = SessionPhase.FOCUS,
                sessionName = "Deep Work",
                blockedPackages = setOf("com.google.android.youtube"),
                startTimeMillis = now - 600_000L,
                endTimeMillis = now + 900_000L,
                totalDurationSeconds = 1500L,
                strictMode = true
            )
        )
        val manager = FocusSessionManager(context, preferences = prefs)
        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = false, dynamicColor = false) {
                BlockScreenContent(
                    blockedAppName = "YouTube",
                    blockedPackage = "com.google.android.youtube",
                    blockedAppIcon = coloredDrawable(Color.parseColor("#FF0000")),
                    sessionManager = manager,
                    blockReason = BlockReason.FOCUS_SESSION,
                    onGoHome = {}
                )
            }
        }
        composeTestRule.onNodeWithText("App Blocked").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage("build/outputs/roborazzi/audit_06_block_shield_light.png")
    }

    @Test
    fun audit_screen_time_light() {
        val state = sampleUiState()
        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = false, dynamicColor = false) {
                CompositionLocalProvider(LocalLiquidGlassOverride provides LiquidGlassTier.TONAL_FALLBACK) {
                    FocusAmbientBackdropLayer(modifier = Modifier.fillMaxSize()) {
                        ScreenTimeAndLimitsScreen(
                            uiState = state,
                            onRequestUsageAccess = {},
                            onSaveLimit = { _, _, _, _, _ -> },
                            onRemoveLimit = {},
                            onUseEmergencyAccess = {},
                            bottomContentPadding = 57.dp
                        )
                        Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                            ZuneshaGlassBottomBar(
                                currentScreen = AppScreen.SCREEN_TIME,
                                onNavigate = {},
                                backdrop = null
                            )
                        }
                    }
                }
            }
        }
        composeTestRule.onNodeWithText("Screen Time").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage("build/outputs/roborazzi/audit_07_screen_time_light.png")
    }

    @Test
    fun audit_history_light() {
        val state = sampleUiState()
        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = false, dynamicColor = false) {
                CompositionLocalProvider(LocalLiquidGlassOverride provides LiquidGlassTier.TONAL_FALLBACK) {
                    FocusAmbientBackdropLayer(modifier = Modifier.fillMaxSize()) {
                        HistoryAndGoalsScreen(
                            uiState = state,
                            onSaveDailyGoalMinutes = {},
                            onUpdateNotesAndTags = { _, _, _ -> },
                            onClearHistory = {},
                            bottomContentPadding = 57.dp
                        )
                        Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                            ZuneshaGlassBottomBar(
                                currentScreen = AppScreen.HISTORY,
                                onNavigate = {},
                                backdrop = null
                            )
                        }
                    }
                }
            }
        }
        composeTestRule.onNodeWithTag("daily_goal_card").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage("build/outputs/roborazzi/audit_08_history_light.png")
    }

    @Test
    fun audit_routines_and_editor_sheet() {
        val state = sampleUiState()
        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = false, dynamicColor = false) {
                CompositionLocalProvider(LocalLiquidGlassOverride provides LiquidGlassTier.TONAL_FALLBACK) {
                    FocusAmbientBackdropLayer(modifier = Modifier.fillMaxSize()) {
                        FocusSchedulesScreen(
                            uiState = state,
                            onRequestNotificationPermission = {},
                            onOpenExactAlarmSettings = {},
                            onSaveSchedule = { _, _, _, _, _, _, _, _, _, _ -> },
                            onToggleSchedule = { _, _ -> },
                            onDeleteSchedule = {},
                            onStartPendingSchedule = {},
                            onSkipPendingSchedule = {},
                            bottomContentPadding = 57.dp
                        )
                        Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                            ZuneshaGlassBottomBar(
                                currentScreen = AppScreen.SCHEDULES,
                                onNavigate = {},
                                backdrop = null
                            )
                        }
                    }
                }
            }
        }
        composeTestRule.onNodeWithText("Morning Deep Work").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage("build/outputs/roborazzi/audit_09_routines_light.png")

        // Open Routine Editor Sheet and verify sticky Save button + presets
        composeTestRule.onNodeWithTag("add_schedule_button").performClick()
        composeTestRule.onNodeWithText("New Routine").assertIsDisplayed()
        composeTestRule.onNodeWithText("Save Routine").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage("build/outputs/roborazzi/audit_10_routine_editor_sheet.png")
    }

    @Test
    fun audit_setup_onboarding_light() {
        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = false, dynamicColor = false) {
                FocusAmbientBackdropLayer(modifier = Modifier.fillMaxSize()) {
                    AccessibilitySetupScreen(
                        uiState = BlockUiState(
                            isAccessibilityEnabled = true,
                            isOverlayPermissionGranted = false
                        ),
                        onRefresh = {},
                        onContinue = {}
                    )
                }
            }
        }
        composeTestRule.onNodeWithText("Set up your focus space").assertIsDisplayed()
        composeTestRule.onRoot().captureRoboImage("build/outputs/roborazzi/audit_11_onboarding_setup.png")
    }
}
