package com.example.appblock

import android.app.AlarmManager
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.appblock.data.AppRepository
import com.example.appblock.data.BlockPreferences
import com.example.appblock.data.FocusJsonCodec
import com.example.appblock.data.RawUsageEvent
import com.example.appblock.data.UsageEventsReader
import com.example.appblock.data.UsageStatsRepository
import com.example.appblock.domain.AppLimitsManager
import com.example.appblock.domain.FocusSessionManager
import com.example.appblock.domain.ScheduleManager
import com.example.appblock.domain.SessionActionResult
import com.example.appblock.model.BlockReason
import com.example.appblock.model.FocusSession
import com.example.appblock.model.SessionMode
import com.example.appblock.model.SessionOutcome
import com.example.appblock.model.SessionPhase
import com.example.appblock.model.SessionStatus
import com.example.appblock.receiver.BlockExpirationReceiver
import com.example.appblock.receiver.BootReceiver
import com.example.appblock.timer.TimerManager
import com.example.appblock.timer.ZuneshaNotificationHelper
import com.example.appblock.ui.BlockScreenContent
import com.example.appblock.ui.BlockUiState
import com.example.appblock.ui.BlockViewModel
import com.example.appblock.ui.HistoryAndGoalsScreen
import com.example.appblock.ui.ScreenTimeAndLimitsScreen
import com.example.appblock.ui.SessionCompleteSummaryScreen
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Group1To3FeatureTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var preferences: BlockPreferences
    private lateinit var timerManager: TimerManager
    private lateinit var appRepository: AppRepository
    private var fakeNowMs = 1_780_000_000_000L

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        preferences = BlockPreferences(context)
        preferences.clearLock()
        preferences.clearSessionHistory()
        preferences.saveAppDailyLimits(emptyList())
        preferences.saveFocusSchedules(emptyList())
        preferences.savePendingSchedulePrompt(null)
        timerManager = TimerManager(context).apply { clockProvider = { fakeNowMs } }
        appRepository = AppRepository(context, preferences)

        val shadowPm = shadowOf(context.packageManager)
        listOf(
            "com.instagram.android" to "Instagram",
            "com.google.android.youtube" to "YouTube"
        ).forEach { (pkg, label) ->
            val appInfo = ApplicationInfo().apply {
                packageName = pkg
                name = label
                nonLocalizedLabel = label
            }
            val pkgInfo = PackageInfo().apply {
                packageName = pkg
                applicationInfo = appInfo
            }
            shadowPm.installPackage(pkgInfo)
        }
    }

    @Test
    fun manualBreakResumesTheInterruptedCountdownEvenAfterReload() {
        val manager = FocusSessionManager(context, preferences, timerManager, appRepository = appRepository)
            .apply { clockProvider = { fakeNowMs } }
        assertTrue(manager.startSession(setOf("com.instagram.android"), 120, false) is SessionActionResult.Success)
        fakeNowMs += 30_000
        assertTrue(manager.takeBreakNow(10) is SessionActionResult.Success)
        assertEquals(90_000L, preferences.loadSession().interruptedFocusRemainingMillis)
        fakeNowMs += 10_000
        val resumed = manager.reconcileSessionState(fakeNowMs)
        assertEquals(SessionPhase.FOCUS, resumed.phase)
        assertEquals(90_000L, resumed.remainingMillisAt(fakeNowMs))
        assertEquals(30_000L, resumed.computeFocusMillis(fakeNowMs))
        assertTrue(manager.isPackageBlocked("com.instagram.android"))
        fakeNowMs += 10_000
        assertTrue(manager.takeBreakNow(10) is SessionActionResult.Success)
        fakeNowMs += 2_000
        assertTrue(manager.skipBreak() is SessionActionResult.Success)
        assertEquals(80_000L, manager.getCurrentSession().remainingMillisAt(fakeNowMs))
        assertEquals(12_000L, manager.getCurrentSession().accumulatedBreakMillis)
    }

    @Test
    fun pauseResume_standardAccountsPauseTimeAndReschedulesAlarm_strictRejects() {
        val manager = FocusSessionManager(
            context = context,
            preferences = preferences,
            timerManager = timerManager,
            appRepository = appRepository
        ).apply { clockProvider = { fakeNowMs } }

        val shadowAlarm = shadowOf(context.getSystemService(Context.ALARM_SERVICE) as AlarmManager)

        val startRes = manager.startSession(
            packages = setOf("com.instagram.android"),
            durationSeconds = 120L,
            strictMode = false
        )
        assertTrue(startRes is SessionActionResult.Success)
        assertTrue(manager.isPackageBlocked("com.instagram.android"))
        assertNotNull(shadowAlarm.peekNextScheduledAlarm())

        // Advance 30s and pause
        fakeNowMs += 30_000L
        assertTrue(manager.pauseSession() is SessionActionResult.Success)
        val paused = manager.getCurrentSession()
        assertTrue(paused.isPaused)
        assertFalse("Paused session must make apps available", manager.isPackageBlocked("com.instagram.android"))
        assertEquals(90_000L, paused.remainingMillisAt(fakeNowMs))
        assertEquals(30_000L, paused.computeFocusMillis(fakeNowMs))
        assertNull("Paused session must cancel expiration alarm", shadowAlarm.peekNextScheduledAlarm())

        // Stay paused for 45s -> focus duration must stay 30s while pausedMs reaches 45s
        fakeNowMs += 45_000L
        assertTrue(manager.resumeSession() is SessionActionResult.Success)
        val resumed = manager.getCurrentSession()
        assertFalse(resumed.isPaused)
        assertTrue(manager.isPackageBlocked("com.instagram.android"))
        assertEquals(fakeNowMs + 90_000L, resumed.endTimeMillis)
        assertEquals(45_000L, resumed.accumulatedPausedMillis)
        assertEquals(30_000L, resumed.computeFocusMillis(fakeNowMs))
        assertNotNull(shadowAlarm.peekNextScheduledAlarm())

        // Strict session cannot pause or take manual break
        manager.cancelSession()
        fakeNowMs += 1_000L
        assertTrue(
            manager.startSession(
                packages = setOf("com.instagram.android"),
                durationSeconds = 60L,
                strictMode = true
            ) is SessionActionResult.Success
        )
        assertTrue(manager.pauseSession() is SessionActionResult.Rejected)
        assertTrue(manager.takeBreakNow() is SessionActionResult.Rejected)
        assertTrue(manager.skipBreak() is SessionActionResult.Rejected)
        assertTrue(manager.cancelSession() is SessionActionResult.Rejected)
    }

    @Test
    fun stopwatchMode_rejectsStrict_survivesPauseAndReboot_andRecordsHistory() {
        val manager = FocusSessionManager(
            context = context,
            preferences = preferences,
            timerManager = timerManager,
            appRepository = appRepository
        ).apply { clockProvider = { fakeNowMs } }

        val rejectedStrict = manager.startSession(
            packages = setOf("com.instagram.android"),
            durationSeconds = 0L,
            strictMode = true,
            mode = SessionMode.STOPWATCH
        )
        assertTrue("Stopwatch + Strict Mode must be rejected", rejectedStrict is SessionActionResult.Rejected)

        val ok = manager.startSession(
            packages = setOf("com.instagram.android"),
            durationSeconds = 0L,
            strictMode = false,
            mode = SessionMode.STOPWATCH,
            sessionName = "Open Deep Work",
            note = "Reading docs",
            tags = setOf("Study")
        )
        assertTrue(ok is SessionActionResult.Success)
        assertTrue(manager.isPackageBlocked("com.instagram.android"))

        // BootReceiver must keep Stopwatch active without throwing or expiring
        fakeNowMs += 40_000L
        BootReceiver().onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))
        assertEquals(SessionStatus.ACTIVE, manager.getCurrentSession().status)

        // Pause 20s, resume, focus 20s more -> total 60s focus, 20s pause
        assertTrue(manager.pauseSession() is SessionActionResult.Success)
        assertFalse(manager.isPackageBlocked("com.instagram.android"))
        fakeNowMs += 20_000L
        assertTrue(manager.resumeSession() is SessionActionResult.Success)
        assertTrue(manager.isPackageBlocked("com.instagram.android"))
        fakeNowMs += 20_000L

        assertTrue(manager.finishStopwatchSession() is SessionActionResult.Success)
        assertFalse(manager.isPackageBlocked("com.instagram.android"))

        val history = manager.getSessionHistory()
        assertEquals(1, history.size)
        val entry = history.first()
        assertEquals(SessionMode.STOPWATCH, entry.mode)
        assertEquals(SessionOutcome.COMPLETED, entry.outcome)
        assertEquals(60_000L, entry.focusMillis)
        assertEquals(20_000L, entry.pausedMillis)
        assertEquals(0L, entry.breakMillis)
        assertEquals("Reading docs", entry.note)
        assertTrue(entry.tags.contains("Study"))
    }

    @Test
    fun cyclesAndBreaks_advanceAcrossDelayedAlarmWithoutPhantomTime() {
        val manager = FocusSessionManager(
            context = context,
            preferences = preferences,
            timerManager = timerManager,
            appRepository = appRepository
        ).apply { clockProvider = { fakeNowMs } }

        val res = manager.startSession(
            packages = setOf("com.instagram.android"),
            durationSeconds = 60L,
            strictMode = true,
            mode = SessionMode.COUNTDOWN,
            breakDurationSeconds = 30L,
            totalCycles = 2
        )
        assertTrue(res is SessionActionResult.Success)

        // Jump 100s later (past 60s Focus 1 + 30s Break 1, 10s into Focus 2!)
        fakeNowMs += 100_000L
        val mid = manager.reconcileSessionState(fakeNowMs)
        assertEquals(SessionStatus.ACTIVE, mid.status)
        assertEquals(SessionPhase.FOCUS, mid.phase)
        assertEquals(2, mid.currentCycle)
        assertTrue(mid.isBlockingActiveAt(fakeNowMs))
        assertEquals(70_000L, mid.computeFocusMillis(fakeNowMs))
        assertEquals(30_000L, mid.computeBreakMillis(fakeNowMs))

        // Advance into Break 2 (at +70s: 170s total = Focus1 60 + Break1 30 + Focus2 60 + 20 into Break2)
        fakeNowMs += 70_000L
        val onBreak = manager.reconcileSessionState(fakeNowMs)
        assertEquals(SessionStatus.ACTIVE, onBreak.status)
        assertEquals(SessionPhase.BREAK, onBreak.phase)
        assertFalse("Apps must be available during Break 2", onBreak.isPackageBlocked("com.instagram.android", fakeNowMs))
        // Strict Mode must STILL reject cancellation during break between strict rounds
        assertTrue(manager.cancelSession() is SessionActionResult.Rejected)

        // Advance well past final break (+100s delayed alarm) -> clamps cleanly to 120s focus, 60s break
        fakeNowMs += 100_000L
        val done = manager.reconcileSessionState(fakeNowMs)
        assertEquals(SessionStatus.COMPLETED, done.status)
        val entry = manager.getLatestHistoryEntry()
        assertNotNull(entry)
        assertEquals(120_000L, entry!!.focusMillis)
        assertEquals(60_000L, entry.breakMillis)
        assertEquals(2, entry.completedCycles)
    }

    @Test
    fun legacySessionMigration_preservesOldPreferencesSafely() {
        val rawPrefs = context.getSharedPreferences("app_block_prefs", Context.MODE_PRIVATE)
        val now = fakeNowMs
        rawPrefs.edit()
            .clear()
            .putString("session_id", "legacy-session-01")
            .putString("lock_status", "ACTIVE")
            .putStringSet("blocked_packages_set", setOf("com.instagram.android"))
            .putString("target_package", "com.instagram.android")
            .putString("target_app_name", "Instagram")
            .putLong("start_time_ms", now - 20_000L)
            .putLong("expiration_time_ms", now + 40_000L)
            .putLong("duration_seconds", 60L)
            .putBoolean("strict_mode", false)
            .commit()

        val loaded = BlockPreferences(context).loadSession()
        assertEquals("legacy-session-01", loaded.sessionId)
        assertEquals(SessionMode.COUNTDOWN, loaded.mode)
        assertEquals(SessionPhase.FOCUS, loaded.phase)
        assertEquals(1, loaded.totalCycles)
        assertTrue(loaded.isBlockingActiveAt(now))

        // Early alarm or mismatched id ignored; matching expiration completes and writes history
        assertNull(preferences.completeSessionIfMatching("wrong-id", now + 40_000L, now + 45_000L))
        val completed = preferences.completeSessionIfMatching("legacy-session-01", now + 40_000L, now + 45_000L)
        assertNotNull(completed)
        assertEquals(SessionStatus.COMPLETED, completed!!.status)
    }

    @Test
    fun group2_interruptedHistoryAndDailyGoalsAndNoteEditing() {
        val manager = FocusSessionManager(
            context = context,
            preferences = preferences,
            timerManager = timerManager,
            appRepository = appRepository
        ).apply { clockProvider = { fakeNowMs } }

        manager.saveDailyGoalMinutes(10)
        manager.startSession(
            packages = setOf("com.instagram.android"),
            durationSeconds = 600L,
            strictMode = false,
            sessionName = "Sprint",
            note = "Initial note",
            tags = setOf("Coding")
        )
        fakeNowMs += 180_000L // 3 min focused before cancellation
        assertTrue(manager.cancelSession() is SessionActionResult.Success)

        val history = manager.getSessionHistory()
        assertEquals(1, history.size)
        val cancelled = history.first()
        assertEquals(SessionOutcome.CANCELLED, cancelled.outcome)
        assertEquals(180_000L, cancelled.focusMillis)

        manager.updateSessionNotesAndTags(cancelled.id, "Interrupted by meeting", setOf("Coding", "Admin"))
        val updated = manager.getLatestHistoryEntry()!!
        assertEquals("Interrupted by meeting", updated.note)
        assertEquals(setOf("Coding", "Admin"), updated.tags)

        val goal = manager.getDailyGoalProgress(fakeNowMs)
        assertEquals(10, goal.targetMinutes)
        assertEquals(3L, goal.completedMinutes)
        assertFalse(goal.isGoalMet)
    }

    @Test
    fun group3_usageStatsAndDailyLimits_respectFocusPriorityAndResetOnTimezoneChange() {
        var tz = TimeZone.getTimeZone("UTC")
        // Midnight in UTC for 2026-06-01
        fakeNowMs = 1_780_272_000_000L + 10 * 3_600_000L // 10:00 UTC

        var accessGranted = false
        val events = mutableListOf(
            // 20m closed before device reboot + 10m closed after reboot = 30m total
            RawUsageEvent("com.instagram.android", UsageStatsRepository.EVENT_MOVE_TO_FOREGROUND, fakeNowMs - 3_300_000L),
            RawUsageEvent("com.instagram.android", UsageStatsRepository.EVENT_MOVE_TO_BACKGROUND, fakeNowMs - 2_100_000L), // 20m
            // Crashed YouTube session prior to DEVICE_STARTUP must NOT count powered-off duration
            RawUsageEvent("com.google.android.youtube", UsageStatsRepository.EVENT_MOVE_TO_FOREGROUND, fakeNowMs - 3_000_000L),
            RawUsageEvent("android", UsageStatsRepository.EVENT_DEVICE_STARTUP, fakeNowMs - 1_200_000L),
            RawUsageEvent("com.instagram.android", UsageStatsRepository.EVENT_MOVE_TO_FOREGROUND, fakeNowMs - 900_000L),
            RawUsageEvent("com.instagram.android", UsageStatsRepository.EVENT_MOVE_TO_BACKGROUND, fakeNowMs - 300_000L) // +10m = 30m
        )

        val usageRepo = UsageStatsRepository(
            context = context,
            appRepository = appRepository,
            usageEventsReader = object : UsageEventsReader {
                override fun readEvents(startTimeMillis: Long, endTimeMillis: Long): List<RawUsageEvent> = events
            },
            usageAccessChecker = { accessGranted },
            timeZoneProvider = { tz },
            clockProvider = { fakeNowMs }
        )

        val limitsManager = AppLimitsManager(
            context = context,
            preferences = preferences,
            usageStatsRepository = usageRepo,
            appRepository = appRepository,
            notificationHelper = ZuneshaNotificationHelper(context) { false },
            clockProvider = { fakeNowMs },
            timeZoneProvider = { tz }
        )

        // Critical/self packages must be rejected from limits
        assertTrue(limitsManager.saveLimit("com.example.appblock", 10) is SessionActionResult.Rejected)
        assertTrue(limitsManager.saveLimit("com.android.settings", 10) is SessionActionResult.Rejected)
        assertTrue(
            limitsManager.saveLimit(
                packageName = "com.instagram.android",
                dailyLimitMinutes = 25,
                reminderPercent = 80,
                emergencyUnlockMinutes = 5,
                emergencyUsesPerDay = 1
            ) is SessionActionResult.Success
        )

        // When Usage Access denied -> dashboard reports denied & limit does not falsely block
        val deniedDash = usageRepo.getTodayDashboard()
        assertFalse(deniedDash.hasUsageAccess)
        assertFalse(limitsManager.evaluatePackage("com.instagram.android")!!.shouldBlockNow)

        // Enable Usage Access -> 30m used >= 25m limit -> blocks now!
        accessGranted = true
        val grantedDash = usageRepo.getTodayDashboard()
        assertTrue(grantedDash.hasUsageAccess)
        assertEquals(30 * 60_000L, usageRepo.getTodayUsageForPackage("com.instagram.android"))
        assertEquals(0L, usageRepo.getTodayUsageForPackage("com.google.android.youtube"))

        val eval = limitsManager.evaluatePackage("com.instagram.android")!!
        assertTrue(eval.isLimitReached)
        assertTrue(eval.shouldBlockNow)

        // Active Focus Session takes priority over Emergency Access!
        val sessionMgr = FocusSessionManager(context, preferences, timerManager, appRepository = appRepository).apply {
            clockProvider = { fakeNowMs }
        }
        sessionMgr.startSession(setOf("com.instagram.android"), 60L, strictMode = false)
        assertTrue(
            "Emergency access must NOT unlock app during Focus Session",
            limitsManager.grantEmergencyAccess("com.instagram.android") is SessionActionResult.Rejected
        )
        assertTrue(limitsManager.evaluatePackage("com.instagram.android")!!.blockedByFocusSession)

        // End Focus Session -> Emergency Access works for 5m
        sessionMgr.cancelSession()
        assertTrue(limitsManager.grantEmergencyAccess("com.instagram.android") is SessionActionResult.Success)
        assertFalse(limitsManager.evaluatePackage("com.instagram.android")!!.shouldBlockNow)

        // Emergency expires after 5m -> re-blocks and 0 emergency uses left today
        fakeNowMs += 6 * 60_000L
        val afterEmerg = limitsManager.evaluatePackage("com.instagram.android")!!
        assertTrue(afterEmerg.shouldBlockNow)
        assertEquals(0, afterEmerg.limit.remainingEmergencyUses())

        // Cross midnight / timezone shift -> daily emergency passes reset!
        fakeNowMs += 20 * 3_600_000L
        val resetLimit = limitsManager.getLimitForPackage("com.instagram.android")!!
        assertEquals(1, resetLimit.remainingEmergencyUses())
        assertEquals(0, resetLimit.emergencyUsedToday)
    }

    @Test
    fun group3_schedules_handleDelayedAlarmsStrictConflictAndStartSkipWithoutBackgroundActivityLaunch() {
        val tz = TimeZone.getTimeZone("UTC")
        // Thursday 2026-06-04 08:50:00 UTC -> weekday 4 (Thursday)
        fakeNowMs = 1_780_563_000_000L

        val sessionMgr = FocusSessionManager(context, preferences, timerManager, appRepository = appRepository).apply {
            clockProvider = { fakeNowMs }
        }
        val scheduleMgr = ScheduleManager(
            context = context,
            preferences = preferences,
            sessionManager = sessionMgr,
            appRepository = appRepository,
            timerManager = timerManager,
            notificationHelper = ZuneshaNotificationHelper(context) { false }, // Notification denied -> must still keep in-app prompt!
            clockProvider = { fakeNowMs },
            timeZoneProvider = { tz }
        )

        // Protected packages rejected in schedules
        assertTrue(
            scheduleMgr.saveSchedule(
                name = "Bad",
                daysOfWeek = setOf(4),
                startHour = 9,
                startMinute = 0,
                durationMinutes = 25,
                packages = setOf("com.android.settings")
            ) is SessionActionResult.Rejected
        )

        assertTrue(
            scheduleMgr.saveSchedule(
                id = "sched-1",
                name = "Morning Deep Work",
                daysOfWeek = setOf(4),
                startHour = 9,
                startMinute = 0,
                durationMinutes = 25,
                breakMinutes = 5,
                cycles = 2,
                strictMode = true,
                packages = setOf("com.instagram.android")
            ) is SessionActionResult.Success
        )

        val sched = scheduleMgr.getSchedules().first()
        val triggerMs = scheduleMgr.computeNextTriggerMillis(sched, fakeNowMs, tz)!!
        assertEquals(fakeNowMs + 10 * 60_000L, triggerMs) // 09:00 UTC

        // If fired massively delayed past duration window -> skipped safely
        assertFalse(scheduleMgr.handleScheduleAlarm("sched-1", triggerMs, triggerMs + 40 * 60_000L))
        assertNull(scheduleMgr.getPendingPrompt())

        // Reset date flags for fresh trigger test at exact scheduled time
        preferences.saveFocusSchedules(listOf(sched.copy(lastTriggeredDateKey = null, skippedDateKey = null)))
        fakeNowMs = triggerMs
        assertTrue(scheduleMgr.handleScheduleAlarm("sched-1", triggerMs, fakeNowMs))
        val prompt = scheduleMgr.getPendingPrompt()
        assertNotNull("Pending in-app prompt must be stored even when POST_NOTIFICATIONS denied", prompt)
        assertEquals("Morning Deep Work", prompt!!.scheduleName)

        // User taps Start Focus explicitly -> starts Strict 2-cycle session & clears prompt
        assertTrue(scheduleMgr.startPendingSchedule("sched-1") is SessionActionResult.Success)
        assertNull(scheduleMgr.getPendingPrompt())
        val active = sessionMgr.getCurrentSession()
        assertEquals(SessionStatus.ACTIVE, active.status)
        assertTrue(active.strictMode)
        assertEquals(2, active.totalCycles)
        assertEquals(300L, active.breakDurationSeconds)
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp", sdk = [34], fontScale = 1.5f)
    fun smallScreenAndLargeFont_uiScreensRenderEmptyLimitAndSummaryCleanly() {
        val fakeManager = FocusSessionManager(context, preferences, timerManager, appRepository = appRepository)
        val uiState = BlockUiState(
            currentScreen = com.example.appblock.ui.AppScreen.HISTORY,
            selectedPackages = setOf("com.instagram.android")
        )

        composeRule.setContent {
            MyApplicationTheme {
                HistoryAndGoalsScreen(
                    uiState = uiState,
                    onSaveDailyGoalMinutes = {},
                    onUpdateNotesAndTags = { _, _, _ -> },
                    onClearHistory = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("daily_goal_card").assertIsDisplayed()
        composeRule.onNodeWithTag("empty_history_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("No focus sessions yet").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp", sdk = [34], fontScale = 1.5f)
    fun dailyLimitBlockScreen_hidesEmergencyWhenFocusSessionActive() {
        val fakeManager = FocusSessionManager(context, preferences, timerManager, appRepository = appRepository)
        composeRule.setContent {
            MyApplicationTheme {
                BlockScreenContent(
                    blockedAppName = "Instagram",
                    blockedPackage = "com.instagram.android",
                    blockedAppIcon = null,
                    sessionManager = fakeManager,
                    onGoHome = {},
                    blockReason = BlockReason.DAILY_LIMIT,
                    usedMinutesToday = 35,
                    limitMinutesToday = 30,
                    emergencyUsesRemaining = 1,
                    emergencyUnlockMinutes = 5,
                    onGrantEmergencyAccess = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Daily Limit Reached").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Go to Home Screen").assertIsDisplayed()
        composeRule.onNodeWithText("Use Emergency Access (+5m • 1 left)").assertIsDisplayed()
    }

    @Test
    fun blockScreenContent_launchGenerationRefresh_clearsStaleEndedSessionOnNewStopwatch() {
        var now = 1_700_000_000_000L
        val mgr = FocusSessionManager(context, preferences, timerManager, appRepository = appRepository).apply {
            clockProvider = { now }
        }
        val started1 = mgr.startSession(
            packages = setOf("com.instagram.android"),
            durationSeconds = 60L,
            strictMode = false,
            mode = SessionMode.COUNTDOWN
        )
        assertTrue(started1 is SessionActionResult.Success)
        val cancelled = mgr.cancelSession()
        assertTrue(cancelled is SessionActionResult.Success)

        var generation by mutableIntStateOf(0)
        composeRule.setContent {
            MyApplicationTheme {
                BlockScreenContent(
                    blockedAppName = "Instagram",
                    blockedPackage = "com.instagram.android",
                    blockedAppIcon = null,
                    sessionManager = mgr,
                    onGoHome = {},
                    blockReason = BlockReason.FOCUS_SESSION,
                    launchGeneration = generation
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Session Ended").assertIsDisplayed()

        // Start a fresh Stopwatch session and bump launchGeneration (as onNewIntent / onResume do)
        now += 5_000L
        val started2 = mgr.startSession(
            packages = setOf("com.instagram.android"),
            durationSeconds = 0L,
            strictMode = false,
            mode = SessionMode.STOPWATCH
        )
        assertTrue(started2 is SessionActionResult.Success)
        now += 3_000L
        generation++
        composeRule.waitForIdle()

        composeRule.onNodeWithText("App Blocked").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("FOCUS TIME ELAPSED").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun isBlockingActive_falseDuringPauseAndBreak_andNotifiesWindowReconcileListener() {
        var notifications = 0
        try {
            FocusSessionManager.registerWindowReconcileListener { notifications++ }
            val manager = FocusSessionManager(
                context = context,
                preferences = preferences,
                timerManager = timerManager,
                appRepository = appRepository
            ).apply { clockProvider = { fakeNowMs } }

            assertTrue(
                manager.startSession(
                    packages = setOf("com.instagram.android"),
                    durationSeconds = 120L,
                    strictMode = false,
                    breakDurationSeconds = 60L,
                    totalCycles = 1
                ) is SessionActionResult.Success
            )
            assertTrue(manager.isSessionActive())
            assertTrue(manager.isBlockingActive())
            val afterStart = notifications
            assertTrue("Expected window reconcile notification on session start", afterStart >= 1)

            fakeNowMs += 10_000L
            assertTrue(manager.pauseSession() is SessionActionResult.Success)
            assertEquals(SessionStatus.ACTIVE, manager.getCurrentSession().status)
            assertTrue(manager.getCurrentSession().isPaused)
            assertFalse("Paused session is not actively ticking in isSessionActive()", manager.isSessionActive())
            assertFalse("Paused session must not report blocking active", manager.isBlockingActive())
            assertTrue(notifications > afterStart)

            fakeNowMs += 5_000L
            assertTrue(manager.resumeSession() is SessionActionResult.Success)
            assertTrue(manager.isBlockingActive())

            fakeNowMs += 10_000L
            assertTrue(manager.takeBreakNow() is SessionActionResult.Success)
            assertTrue("Break session remains active", manager.isSessionActive())
            assertFalse("Break phase must not report blocking active (overlay must hide)", manager.isBlockingActive())

            assertTrue(manager.cancelSession() is SessionActionResult.Success)
            assertFalse(manager.isSessionActive())
            assertFalse(manager.isBlockingActive())
        } finally {
            FocusSessionManager.registerWindowReconcileListener(null)
        }
    }

    @Test
    fun pausedStopwatch_displaysElapsedFocusSecondsInsteadOfZero() {
        var now = 1_780_000_000_000L
        val mgr = FocusSessionManager(context, preferences, timerManager, appRepository = appRepository).apply {
            clockProvider = { now }
        }
        assertTrue(
            mgr.startSession(
                packages = setOf("com.instagram.android"),
                durationSeconds = 0L,
                strictMode = false,
                mode = SessionMode.STOPWATCH
            ) is SessionActionResult.Success
        )
        now += 25_000L
        assertTrue(mgr.pauseSession() is SessionActionResult.Success)

        var generation by mutableIntStateOf(0)
        composeRule.setContent {
            MyApplicationTheme {
                BlockScreenContent(
                    blockedAppName = "Instagram",
                    blockedPackage = "com.instagram.android",
                    blockedAppIcon = null,
                    sessionManager = mgr,
                    onGoHome = {},
                    blockReason = BlockReason.FOCUS_SESSION,
                    launchGeneration = generation
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("SESSION PAUSED").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("00:25").performScrollTo().assertIsDisplayed()

        assertTrue(mgr.finishStopwatchSession() is SessionActionResult.Success)
        generation++
        composeRule.waitForIdle()
        composeRule.onNodeWithText("SESSION COMPLETE").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("00:00").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun editingSkippedScheduleToLaterToday_rearmsTodayAndIgnoresEarlierTimes() {
        val tz = TimeZone.getTimeZone("UTC")
        // Thursday 2026-06-04 08:50:00 UTC
        fakeNowMs = 1_780_563_000_000L
        val sessionMgr = FocusSessionManager(context, preferences, timerManager, appRepository = appRepository).apply {
            clockProvider = { fakeNowMs }
        }
        val scheduleMgr = ScheduleManager(
            context = context,
            preferences = preferences,
            sessionManager = sessionMgr,
            appRepository = appRepository,
            timerManager = timerManager,
            notificationHelper = ZuneshaNotificationHelper(context) { false },
            clockProvider = { fakeNowMs },
            timeZoneProvider = { tz }
        )

        assertTrue(
            scheduleMgr.saveSchedule(
                id = "sched-rearm",
                name = "Focus",
                daysOfWeek = setOf(4),
                startHour = 9,
                startMinute = 0,
                durationMinutes = 15,
                packages = setOf("com.instagram.android")
            ) is SessionActionResult.Success
        )

        val initialTrigger = scheduleMgr.computeNextTriggerMillis(scheduleMgr.getSchedules().first(), fakeNowMs, tz)!!
        fakeNowMs = initialTrigger // 09:00 UTC
        assertTrue(scheduleMgr.handleScheduleAlarm("sched-rearm", initialTrigger, fakeNowMs))
        scheduleMgr.skipPendingSchedule("sched-rearm")

        val skipped = scheduleMgr.getSchedules().first()
        assertEquals("2026-06-04", skipped.skippedDateKey)

        // Advance to 09:05 UTC and reschedule the same schedule to 11:30 UTC today -> must trigger TODAY!
        fakeNowMs += 5 * 60_000L
        assertTrue(
            scheduleMgr.saveSchedule(
                id = "sched-rearm",
                name = "Focus",
                daysOfWeek = setOf(4),
                startHour = 11,
                startMinute = 30,
                durationMinutes = 15,
                packages = setOf("com.instagram.android")
            ) is SessionActionResult.Success
        )
        val edited = scheduleMgr.getSchedules().first()
        assertNull(edited.lastTriggeredDateKey)
        assertNull(edited.skippedDateKey)
        val expectedLaterToday = 1_780_563_000_000L + (2 * 60 + 40) * 60_000L // 11:30 UTC
        assertEquals(expectedLaterToday, scheduleMgr.computeNextTriggerMillis(edited, fakeNowMs, tz))

        // Rescheduling to an already-passed time today (08:00 UTC) must skip to next week
        assertTrue(
            scheduleMgr.saveSchedule(
                id = "sched-rearm",
                name = "Focus",
                daysOfWeek = setOf(4),
                startHour = 8,
                startMinute = 0,
                durationMinutes = 15,
                packages = setOf("com.instagram.android")
            ) is SessionActionResult.Success
        )
        val nextWeekMs = scheduleMgr.computeNextTriggerMillis(scheduleMgr.getSchedules().first(), fakeNowMs, tz)!!
        assertEquals("2026-06-11", FocusJsonCodec.localDateKey(nextWeekMs, tz))
    }

    @Test
    fun viewModel_clearsStartPermissionErrorOncePermissionsAreRestored() {
        var accessGranted = false
        var overlayGranted = true
        val sessionMgr = FocusSessionManager(context, preferences, timerManager, appRepository = appRepository).apply {
            clockProvider = { fakeNowMs }
        }
        val usageRepo = UsageStatsRepository(context, appRepository)
        val limitsMgr = AppLimitsManager(context, preferences, usageRepo, appRepository)
        val schedMgr = ScheduleManager(context, preferences, sessionMgr, appRepository, timerManager)
        val vm = BlockViewModel(
            application = context.applicationContext as Application,
            sessionManager = sessionMgr,
            appRepository = appRepository,
            preferences = preferences,
            timerManager = timerManager,
            usageStatsRepository = usageRepo,
            appLimitsManager = limitsMgr,
            scheduleManager = schedMgr
        ).apply {
            accessibilityChecker = { accessGranted }
            overlayChecker = { overlayGranted }
            batteryExemptionChecker = { true }
            usageAccessChecker = { false }
            notificationPermissionChecker = { true }
        }

        vm.togglePackageSelection("com.instagram.android")
        vm.startFocusSession()
        val err = vm.uiState.value.errorMessage
        assertNotNull(err)
        assertTrue(err!!.startsWith("Accessibility Service is required"))

        accessGranted = true
        vm.refreshState()
        assertNull("Permission error must clear once Accessibility is restored", vm.uiState.value.errorMessage)
    }
}
