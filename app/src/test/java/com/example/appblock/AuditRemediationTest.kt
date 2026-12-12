package com.example.appblock

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.os.Build
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.test.core.app.ApplicationProvider
import com.example.R
import com.example.appblock.data.AppRepository
import com.example.appblock.data.BlockPreferences
import com.example.appblock.data.PackageIneligibilityReason
import com.example.appblock.data.RawUsageEvent
import com.example.appblock.data.UsageEventsReader
import com.example.appblock.data.UsageStatsRepository
import com.example.appblock.domain.AppLimitsManager
import com.example.appblock.domain.FocusSessionManager
import com.example.appblock.domain.ScheduleManager
import com.example.appblock.domain.SessionActionResult
import com.example.appblock.guard.UninstallGuardController
import com.example.appblock.model.FocusSession
import com.example.appblock.model.PendingSchedulePrompt
import com.example.appblock.model.SessionStatus
import com.example.appblock.overlay.BlockOverlayController
import com.example.appblock.service.AppBlockAccessibilityService
import com.example.appblock.timer.ZuneshaNotificationHelper
import com.example.appblock.ui.BlockViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.xmlpull.v1.XmlPullParser
import java.util.TimeZone

/**
 * Targeted regression suite verifying every remediation applied from the
 * Zunesha security, UPI/banking safety, compatibility, and quality audit.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AuditRemediationTest {

    private lateinit var app: Application
    private lateinit var context: Context
    private lateinit var preferences: BlockPreferences
    private lateinit var appRepository: AppRepository
    private lateinit var sessionManager: FocusSessionManager

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        context = app
        preferences = BlockPreferences(context)
        preferences.clearLock()
        preferences.saveSelectedPackages(emptySet())
        preferences.saveAppDailyLimits(emptyList())
        preferences.saveFocusSchedules(emptyList())
        preferences.setBlockingPaused(false)
        appRepository = AppRepository(context, preferences)
        sessionManager = FocusSessionManager(context, preferences, appRepository = appRepository)

        installApp("com.instagram.android", "Instagram")
        installApp("com.google.android.apps.nbu.paisa.user", "Google Pay")
        installApp("com.phonepe.app", "PhonePe")
        installApp("net.one97.paytm", "Paytm")
        installApp("in.org.npci.upiapp", "BHIM")
        installApp("com.sbi.lotusintouch", "YONO SBI")
        installApp("com.snapwork.hdfc", "HDFC Bank")
        installApp("com.google.android.apps.authenticator2", "Authenticator")
        installApp("com.google.android.apps.messaging", "Messages")
    }

    @After
    fun tearDown() {
        AppLimitsManager.registerLimitsChangedListener(null)
        preferences.setBlockingPaused(false)
        preferences.clearLock()
    }

    private fun installApp(pkg: String, label: String, flags: Int = 0) {
        val shadowPm = shadowOf(context.packageManager)
        val appInfo = ApplicationInfo().apply {
            packageName = pkg
            name = label
            nonLocalizedLabel = label
            this.flags = flags
        }
        val pkgInfo = PackageInfo().apply {
            packageName = pkg
            applicationInfo = appInfo
        }
        shadowPm.installPackage(pkgInfo)
    }

    @Test
    fun protectedUpiBankingAuthAndSmsApps_rejectedAcrossAllFlowsAndAccessibilityService() {
        val protectedFinancial = listOf(
            "com.google.android.apps.nbu.paisa.user",
            "com.phonepe.app",
            "net.one97.paytm",
            "in.org.npci.upiapp",
            "com.sbi.lotusintouch",
            "com.snapwork.hdfc",
            "com.google.android.apps.authenticator2"
        )

        val limitsManager = AppLimitsManager(context, preferences, appRepository = appRepository)
        val scheduleManager = ScheduleManager(context, preferences, sessionManager, appRepository)

        for (pkg in protectedFinancial) {
            val eval = appRepository.evaluatePackage(pkg)
            assertFalse("Protected financial/auth package $pkg must not be eligible", eval.isEligible)
            assertEquals(
                "Expected PROTECTED_FINANCIAL_OR_AUTH for $pkg",
                PackageIneligibilityReason.PROTECTED_FINANCIAL_OR_AUTH,
                eval.reason
            )
            assertTrue(AppRepository.isNeverBlockablePackage(pkg, context.packageName))

            assertTrue(
                "FocusSessionManager must reject $pkg",
                sessionManager.startSession(setOf(pkg), 300L, strictMode = false) is SessionActionResult.Rejected
            )
            assertTrue(
                "AppLimitsManager must reject $pkg",
                limitsManager.saveLimit(pkg, dailyLimitMinutes = 30) is SessionActionResult.Rejected
            )
            assertTrue(
                "ScheduleManager must reject $pkg",
                scheduleManager.saveSchedule(
                    name = "Test",
                    daysOfWeek = setOf(1),
                    startHour = 9,
                    startMinute = 0,
                    durationMinutes = 30,
                    packages = setOf(pkg)
                ) is SessionActionResult.Rejected
            )
        }

        // SMS/OTP messaging app is also protected as critical system/communication package
        val smsEval = appRepository.evaluatePackage("com.google.android.apps.messaging")
        assertFalse(smsEval.isEligible)
        assertTrue(AppRepository.isNeverBlockablePackage("com.google.android.apps.messaging", context.packageName))

        // Defense-in-depth: even if a tampered preference persists a UPI package in blockedPackages,
        // AppBlockAccessibilityService MUST skip enforcement completely.
        val now = System.currentTimeMillis()
        preferences.saveSession(
            FocusSession(
                sessionId = "tampered-session",
                status = SessionStatus.ACTIVE,
                blockedPackages = setOf("com.phonepe.app", "com.instagram.android"),
                startTimeMillis = now,
                endTimeMillis = now + 120_000L,
                totalDurationSeconds = 120L,
                strictMode = true
            )
        )

        val service = AppBlockAccessibilityService()
        service.initForTesting(manager = sessionManager, prefs = preferences)
        service.customPackageName = context.packageName
        val launched = mutableListOf<String>()
        service.launchBlockActivityAction = { pkg -> launched.add(pkg) }

        val phonePeEvent = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED).apply {
            packageName = "com.phonepe.app"
        }
        service.onAccessibilityEvent(phonePeEvent)
        assertTrue("PhonePe must NEVER be blocked even if present in persisted session", launched.isEmpty())

        val instaEvent = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED).apply {
            packageName = "com.instagram.android"
        }
        service.onAccessibilityEvent(instaEvent)
        assertEquals(listOf("com.instagram.android"), launched)
    }

    @Test
    fun overlayFallbackWindowType_usesTypePhoneOnApi24To25AndApplicationOverlayOnApi26Plus() {
        @Suppress("DEPRECATION")
        val typePhone = WindowManager.LayoutParams.TYPE_PHONE
        val typeAppOverlay = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY

        assertEquals(typePhone, BlockOverlayController.resolveFallbackOverlayWindowType(Build.VERSION_CODES.N))
        assertEquals(typePhone, BlockOverlayController.resolveFallbackOverlayWindowType(Build.VERSION_CODES.N_MR1))
        assertEquals(typeAppOverlay, BlockOverlayController.resolveFallbackOverlayWindowType(Build.VERSION_CODES.O))
        assertEquals(typeAppOverlay, BlockOverlayController.resolveFallbackOverlayWindowType(34))

        assertEquals(typePhone, UninstallGuardController.resolveFallbackOverlayWindowType(Build.VERSION_CODES.N))
        assertEquals(typePhone, UninstallGuardController.resolveFallbackOverlayWindowType(Build.VERSION_CODES.N_MR1))
        assertEquals(typeAppOverlay, UninstallGuardController.resolveFallbackOverlayWindowType(Build.VERSION_CODES.O))
        assertEquals(typeAppOverlay, UninstallGuardController.resolveFallbackOverlayWindowType(34))
    }

    @Test
    fun strictModeAndBlockingPause_workWithoutOverlayAndRespectPauseControl() {
        preferences.setInitialSetupCompleted(true)
        val vm = BlockViewModel(app, sessionManager, appRepository, preferences)
        vm.accessibilityChecker = { true }
        vm.overlayChecker = { false }
        vm.refreshState()

        assertEquals(1, vm.uiState.value.totalRequiredProtections)
        assertTrue(vm.uiState.value.isSetupReady)
        assertFalse(vm.uiState.value.isUninstallGuardActive)

        // Enabling Strict Mode must succeed without overlay permission and without prompting mandatory overlay dialog
        vm.toggleStrictMode(true)
        assertTrue(vm.uiState.value.strictMode)
        assertFalse(vm.uiState.value.showOverlayPermissionPrompt)

        // Start a Standard Mode session without overlay permission
        vm.toggleStrictMode(false)
        vm.togglePackageSelection("com.instagram.android")
        vm.startFocusSession()
        assertTrue(sessionManager.isSessionActive())

        // Global Pause Zunesha Blocking pauses enforcement in service & ViewModel
        vm.toggleBlockingPaused(true)
        assertTrue(preferences.isBlockingPaused())
        assertTrue(vm.uiState.value.isBlockingPaused)

        val service = AppBlockAccessibilityService()
        service.initForTesting(manager = sessionManager, prefs = preferences)
        service.customPackageName = context.packageName
        var launchedCount = 0
        service.launchBlockActivityAction = { launchedCount++ }

        val instaEvent = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED).apply {
            packageName = "com.instagram.android"
        }
        service.onAccessibilityEvent(instaEvent)
        assertEquals("Paused blocking must skip enforcement for Standard Mode", 0, launchedCount)

        // Cancel Standard session, start Strict Mode session, and confirm in-app pause is locked while Settings remains accessible
        vm.toggleBlockingPaused(false)
        vm.cancelFocusSession()
        vm.toggleStrictMode(true)
        vm.startFocusSession()
        assertTrue(sessionManager.getCurrentSession().strictMode)

        vm.toggleBlockingPaused(true)
        assertFalse("In-app pause must remain locked during active Strict Mode", preferences.isBlockingPaused())
        assertTrue(vm.uiState.value.errorMessage?.contains("Accessibility Service") == true)
        assertTrue(vm.uiState.value.errorMessage?.contains("Android Settings") == true)
    }

    @Test
    fun accessibilityServiceLimitPolling_runsOnlyWhenLimitsExistScreenInteractiveAndNotPaused() {
        val limitsManager = AppLimitsManager(context, preferences, appRepository = appRepository)
        val service = AppBlockAccessibilityService()
        val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        try {
            service.initForTesting(
                manager = sessionManager,
                limitsMgr = limitsManager,
                prefs = preferences,
                scope = testScope
            )
            service.interactiveStateProvider = { true }

            // 1. No daily limits configured -> polling stays off
            service.updateLimitPollingState()
            assertFalse("Polling must stay inactive when no limits are configured", service.isLimitPollingActive)

            // 2. Add a daily limit while screen is interactive -> polling activates
            val saveRes = limitsManager.saveLimit("com.instagram.android", dailyLimitMinutes = 30)
            assertTrue(saveRes is SessionActionResult.Success)
            service.updateLimitPollingState()
            assertTrue("Polling should activate when limits exist and screen is interactive", service.isLimitPollingActive)

            // 3. Screen turns off / non-interactive -> polling stops
            service.interactiveStateProvider = { false }
            service.updateLimitPollingState()
            assertFalse("Polling must stop when screen is off", service.isLimitPollingActive)

            // 4. Screen turns back on but blocking is paused -> polling stays off
            service.interactiveStateProvider = { true }
            preferences.setBlockingPaused(true)
            service.updateLimitPollingState()
            assertFalse("Polling must stay off while blocking is paused", service.isLimitPollingActive)

            // 5. Unpause -> polling resumes; remove limit -> polling stops cleanly
            preferences.setBlockingPaused(false)
            service.updateLimitPollingState()
            assertTrue(service.isLimitPollingActive)

            limitsManager.removeLimit("com.instagram.android")
            service.updateLimitPollingState()
            assertFalse("Polling must stop once all limits are removed", service.isLimitPollingActive)
        } finally {
            testScope.cancel()
        }
    }

    @Test
    fun usageStatsRepository_cachesSnapshotWithinTtlAndRefreshesAfterExpiryOrInvalidation() {
        var nowMs = 1_700_000_000_000L
        var readerCalls = 0
        val fakeReader = object : UsageEventsReader {
            override fun readEvents(startTimeMillis: Long, endTimeMillis: Long): List<RawUsageEvent> {
                readerCalls++
                return listOf(
                    RawUsageEvent("com.instagram.android", UsageStatsRepository.EVENT_MOVE_TO_FOREGROUND, nowMs - 60_000L),
                    RawUsageEvent("com.instagram.android", UsageStatsRepository.EVENT_MOVE_TO_BACKGROUND, nowMs - 10_000L)
                )
            }
        }

        val repo = UsageStatsRepository(
            context = context,
            appRepository = appRepository,
            usageEventsReader = fakeReader,
            usageAccessChecker = { true },
            timeZoneProvider = { TimeZone.getTimeZone("UTC") },
            clockProvider = { nowMs }
        ).apply {
            cacheTtlMs = 5_000L
        }

        val first = repo.getTodayUsageForPackage("com.instagram.android", nowMs)
        assertEquals(50_000L, first)
        assertEquals(1, readerCalls)

        // Within 5s TTL -> cached snapshot reused, zero extra binder reads
        nowMs += 2_000L
        val second = repo.getTodayUsageForPackage("com.instagram.android", nowMs)
        assertEquals(50_000L, second)
        assertEquals(1, readerCalls)

        // After TTL expires -> re-queries reader
        nowMs += 4_000L
        repo.getTodayUsageForPackage("com.instagram.android", nowMs)
        assertEquals(2, readerCalls)

        // Explicit invalidation forces fresh read even within TTL
        repo.invalidateCache()
        nowMs += 500L
        repo.getTodayUsageForPackage("com.instagram.android", nowMs)
        assertEquals(3, readerCalls)
    }

    @Test
    fun notifications_useMonochromeStatusBarIconAndAccessibilityConfigIsMinimal() {
        val helper = ZuneshaNotificationHelper(context, permissionChecker = { true })
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNm = shadowOf(nm)

        val prompt = PendingSchedulePrompt(
            scheduleId = "sched-1",
            scheduleName = "Morning Focus",
            scheduledTimeMillis = System.currentTimeMillis(),
            durationMinutes = 30,
            breakMinutes = 0,
            cycles = 1,
            strictMode = false,
            packages = setOf("com.instagram.android"),
            dateKey = "2026-12-11"
        )
        assertTrue(helper.showSchedulePromptNotification(prompt))
        assertTrue(
            helper.showLimitReminderNotification(
                packageName = "com.instagram.android",
                appName = "Instagram",
                usedMinutes = 25,
                limitMinutes = 30,
                isReached = false
            )
        )

        val posted = shadowNm.allNotifications
        assertEquals(2, posted.size)
        for (notification in posted) {
            assertEquals(
                "Notifications must use monochrome ic_stat_zunesha small icon",
                R.drawable.ic_stat_zunesha,
                notification.smallIcon.resId
            )
        }

        // Verify minimal accessibility_service_config.xml attributes
        val parser = context.resources.getXml(R.xml.accessibility_service_config)
        var foundRoot = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "accessibility-service") {
                foundRoot = true
                val ns = "http://schemas.android.com/apk/res/android"
                val canRetrieve = parser.getAttributeBooleanValue(ns, "canRetrieveWindowContent", true)
                val eventTypes = parser.getAttributeIntValue(ns, "accessibilityEventTypes", 0)
                assertFalse("canRetrieveWindowContent must be false", canRetrieve)
                assertEquals(
                    "accessibilityEventTypes must be strictly TYPE_WINDOW_STATE_CHANGED",
                    AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
                    eventTypes
                )
            }
            event = parser.next()
        }
        assertTrue("accessibility_service_config.xml must declare <accessibility-service>", foundRoot)
    }
}
