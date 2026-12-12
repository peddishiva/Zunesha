package com.example.appblock

import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.graphics.Rect
import android.os.Looper
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.test.core.app.ApplicationProvider
import com.example.appblock.data.AppRepository
import com.example.appblock.data.BlockPreferences
import com.example.appblock.data.PackageIneligibilityReason
import com.example.appblock.data.ProtectedAppCategory
import com.example.appblock.data.ProtectedAppsPolicy
import com.example.appblock.domain.AppLimitsManager
import com.example.appblock.domain.FocusSessionManager
import com.example.appblock.domain.ScheduleManager
import com.example.appblock.domain.SessionActionResult
import com.example.appblock.model.AppDailyLimit
import com.example.appblock.model.DailyLimitEvaluation
import com.example.appblock.model.FocusSession
import com.example.appblock.model.SessionMode
import com.example.appblock.model.SessionStatus
import com.example.appblock.overlay.BlockOverlayController
import com.example.appblock.service.AppBlockAccessibilityService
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
import java.util.concurrent.TimeUnit

/**
 * Regression suite verifying UPI/banking protection, minimized AccessibilityService window
 * inspection, safe overlay suppression/auto-dismissal, and preservation of all core features.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpiCompatibilityOptimizationTest {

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
        installApp("com.google.android.youtube", "YouTube")
        installApp("com.android.calculator2", "Calculator")
        installApp("com.google.android.apps.nbu.paisa.user", "Google Pay")
        installApp("com.phonepe.app", "PhonePe")
        installApp("net.one97.paytm", "Paytm")
        installApp("in.org.npci.upiapp", "BHIM")
        installApp("in.amazon.mShop.android.shopping", "Amazon Pay")
        installApp("com.dreamplug.androidapp", "CRED")
        installApp("com.snapwork.hdfc", "HDFC Bank")
        installApp("com.sbi.lotusintouch", "YONO SBI")
        installApp("com.csam.icici.bank.imobile", "iMobile Pay")
        installApp("com.axis.mobile", "Axis Mobile")
    }

    @After
    fun tearDown() {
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

    private fun mockWindow(packageName: String, bounds: Rect = Rect(0, 0, 1080, 2400)): AccessibilityWindowInfo {
        @Suppress("DEPRECATION")
        val root = AccessibilityNodeInfo.obtain().apply {
            this.packageName = packageName
            className = "android.widget.FrameLayout"
        }
        @Suppress("DEPRECATION")
        val window = AccessibilityWindowInfo.obtain()
        shadowOf(window).apply {
            setType(AccessibilityWindowInfo.TYPE_APPLICATION)
            setRoot(root)
            setBoundsInScreen(bounds)
        }
        return window
    }

    @Test
    fun protectedUpiAndBankingApps_cannotBeSelectedOrTargetedByStrictModeLimitsOrSchedules() {
        val upiApps = listOf(
            "com.google.android.apps.nbu.paisa.user", // Google Pay
            "com.phonepe.app",                        // PhonePe
            "net.one97.paytm",                        // Paytm
            "in.org.npci.upiapp",                     // BHIM
            "in.amazon.mShop.android.shopping",       // Amazon Pay
            "com.dreamplug.androidapp"                // CRED
        )
        val bankingApps = listOf(
            "com.snapwork.hdfc",
            "com.sbi.lotusintouch",
            "com.csam.icici.bank.imobile",
            "com.axis.mobile"
        )

        val vm = BlockViewModel(app, sessionManager, appRepository, preferences)
        val limitsManager = AppLimitsManager(context, preferences, appRepository = appRepository)
        val scheduleManager = ScheduleManager(context, preferences, sessionManager, appRepository)

        for (pkg in upiApps) {
            assertEquals(ProtectedAppCategory.UPI_PAYMENT, ProtectedAppsPolicy.classifyPackage(pkg))
        }
        for (pkg in bankingApps) {
            assertEquals(ProtectedAppCategory.BANKING_WALLET, ProtectedAppsPolicy.classifyPackage(pkg))
        }

        for (pkg in upiApps + bankingApps) {
            val eval = appRepository.evaluatePackage(pkg)
            assertFalse("$pkg must be ineligible", eval.isEligible)
            assertEquals(PackageIneligibilityReason.PROTECTED_FINANCIAL_OR_AUTH, eval.reason)

            vm.togglePackageSelection(pkg)
            assertFalse("$pkg must not enter selectedPackages", vm.uiState.value.selectedPackages.contains(pkg))

            assertTrue(
                "Strict Mode session must reject $pkg",
                sessionManager.startSession(setOf(pkg), 600L, strictMode = true) is SessionActionResult.Rejected
            )
            assertTrue(
                "Daily limit must reject $pkg",
                limitsManager.saveLimit(pkg, dailyLimitMinutes = 30) is SessionActionResult.Rejected
            )
            assertTrue(
                "Schedule must reject $pkg",
                scheduleManager.saveSchedule(
                    name = "Work",
                    daysOfWeek = setOf(2),
                    startHour = 10,
                    startMinute = 0,
                    durationMinutes = 45,
                    strictMode = true,
                    packages = setOf(pkg)
                ) is SessionActionResult.Rejected
            )
        }
    }

    @Test
    fun blockOverlayController_neverShowsForProtectedAppsAutoHidesOnPaymentForegroundAndAvoidsNoLimitsFlag() {
        var paymentForeground = false
        val controller = BlockOverlayController(context).apply {
            permissionChecker = { true }
            isProtectedAppInForeground = { paymentForeground }
        }
        val now = System.currentTimeMillis()
        val activeSession = FocusSession(
            sessionId = "overlay-safety-test",
            status = SessionStatus.ACTIVE,
            blockedPackages = setOf("com.instagram.android"),
            startTimeMillis = now,
            endTimeMillis = now + 300_000L,
            totalDurationSeconds = 300L,
            strictMode = true
        )
        val bounds = Rect(0, 0, 1080, 2400)

        // 1. Direct refusal for protected UPI/banking packages
        assertFalse(controller.showOrUpdateOverlay("com.google.android.apps.nbu.paisa.user", bounds, activeSession))
        assertFalse(controller.showOrUpdateOverlay("com.phonepe.app", bounds, activeSession))
        assertFalse(controller.showOrUpdateOverlay("in.amazon.mShop.android.shopping", bounds, activeSession))
        assertFalse(controller.isShowing)

        // 2. Layout params must NOT set FLAG_LAYOUT_NO_LIMITS
        val params = controller.buildLayoutParams(
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            "com.instagram.android",
            bounds
        )
        assertEquals(0, params.flags and WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)

        // 3. Ordinary blocked app shows overlay normally, then auto-dismisses when payment app enters foreground
        assertTrue(controller.showOrUpdateOverlay("com.instagram.android", bounds, activeSession))
        assertTrue(controller.isShowing)

        paymentForeground = true
        shadowOf(Looper.getMainLooper()).idleFor(1_100L, TimeUnit.MILLISECONDS)
        assertFalse("Stale overlay must auto-dismiss once a payment app enters foreground", controller.isShowing)

        // 4. Daily limit overlay also refuses to show while a payment app is foreground and auto-hides on transition
        val limit = AppDailyLimit(
            packageName = "com.instagram.android",
            appName = "Instagram",
            dailyLimitMinutes = 15
        )
        val limitEval = DailyLimitEvaluation(
            packageName = "com.instagram.android",
            appName = "Instagram",
            limit = limit,
            usedMillisToday = 16 * 60_000L,
            isLimitReached = true,
            isReminderDue = false,
            isEmergencyActive = false,
            blockedByFocusSession = false,
            shouldBlockNow = true
        )
        assertFalse(controller.showOrUpdateOverlay("com.instagram.android", bounds, activeSession, limitEval))

        paymentForeground = false
        assertTrue(controller.showOrUpdateOverlay("com.instagram.android", bounds, activeSession, limitEval))
        assertTrue(controller.isShowing)

        paymentForeground = true
        shadowOf(Looper.getMainLooper()).idleFor(1_100L, TimeUnit.MILLISECONDS)
        assertFalse("Daily limit overlay must auto-dismiss when payment app enters foreground", controller.isShowing)
    }

    @Test
    fun accessibilityService_skipsWindowInspectionForProtectedAndUnrelatedAppsAndDismissesOverlayOnSplitScreenPayment() {
        val startRes = sessionManager.startSession(setOf("com.instagram.android"), 300L, strictMode = true)
        assertTrue(startRes is SessionActionResult.Success)

        val overlayController = BlockOverlayController(context).apply {
            permissionChecker = { true }
        }
        val service = AppBlockAccessibilityService()
        service.initForTesting(manager = sessionManager, overlayCtrl = overlayController, prefs = preferences)
        service.customPackageName = context.packageName

        var windowQueries = 0
        var windowsToReturn: List<AccessibilityWindowInfo> = emptyList()
        service.windowListProvider = {
            windowQueries++
            windowsToReturn
        }
        val launchedBlocks = mutableListOf<String>()
        service.launchBlockActivityAction = { pkg -> launchedBlocks.add(pkg) }

        // 1. Unrelated allowed app (Calculator) with no overlay showing -> zero window queries, zero blocks
        @Suppress("DEPRECATION")
        val calcEvent = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED).apply {
            packageName = "com.android.calculator2"
        }
        service.onAccessibilityEvent(calcEvent)
        assertEquals("Unrelated allowed app must not trigger interactive window queries", 0, windowQueries)
        assertTrue(launchedBlocks.isEmpty())

        // 2. Protected UPI app (Google Pay) -> zero window queries, zero blocks
        @Suppress("DEPRECATION")
        val gpayEvent = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED).apply {
            packageName = "com.google.android.apps.nbu.paisa.user"
        }
        service.onAccessibilityEvent(gpayEvent)
        assertEquals("Protected UPI app must not trigger interactive window queries", 0, windowQueries)
        assertTrue(launchedBlocks.isEmpty())

        // 3. Blocked app (Instagram) -> triggers blocking overlay & activity cleanly
        val instaWindow = mockWindow("com.instagram.android", Rect(0, 0, 1080, 1200))
        windowsToReturn = listOf(instaWindow)
        @Suppress("DEPRECATION")
        val instaEvent = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED).apply {
            packageName = "com.instagram.android"
        }
        service.onAccessibilityEvent(instaEvent)
        assertTrue("Blocked app overlay must show when overlay permission is granted", overlayController.isShowing)
        assertEquals(listOf("com.instagram.android"), launchedBlocks)

        // 4. Split-screen with PhonePe visible alongside Instagram -> overlay MUST dismiss immediately
        val phonePeWindow = mockWindow("com.phonepe.app", Rect(0, 1200, 1080, 2400))
        windowsToReturn = listOf(instaWindow, phonePeWindow)
        val reconciled = service.reconcileBlockedWindows()
        assertFalse("Overlay must not remain active while PhonePe is visible in split-screen", reconciled)
        assertFalse("Existing overlay must be dismissed immediately when a payment app is visible", overlayController.isShowing)
    }

    @Test
    fun coreFeaturesAndExistingPreferences_preservedAlongsideUpiProtection() {
        // Persist existing user draft containing both valid ordinary apps and a legacy protected entry
        preferences.saveSelectedPackages(setOf("com.instagram.android", "com.google.android.youtube", "com.phonepe.app"))
        preferences.saveDailyGoalMinutes(90)

        val vm = BlockViewModel(app, sessionManager, appRepository, preferences)
        vm.accessibilityChecker = { true }
        vm.overlayChecker = { true }
        vm.refreshState()

        // Valid preferences stay intact while protected UPI app is safely pruned
        assertEquals(setOf("com.instagram.android", "com.google.android.youtube"), vm.uiState.value.selectedPackages)
        assertEquals(90, preferences.getDailyGoalConfig().dailyTargetMinutes)

        // Pomodoro session (countdown + break + cycles) + pause/resume in Standard Mode
        val pomoStart = sessionManager.startSession(
            packages = setOf("com.instagram.android"),
            durationSeconds = 1500L,
            strictMode = false,
            mode = SessionMode.COUNTDOWN,
            breakDurationSeconds = 300L,
            totalCycles = 2
        )
        assertTrue(pomoStart is SessionActionResult.Success)
        assertTrue(sessionManager.pauseSession() is SessionActionResult.Success)
        assertTrue(sessionManager.getCurrentSession().isPaused)
        assertTrue(sessionManager.resumeSession() is SessionActionResult.Success)
        assertFalse(sessionManager.getCurrentSession().isPaused)
        assertTrue(sessionManager.cancelSession() is SessionActionResult.Success)

        // Strict Mode still locks cancellation for ordinary apps
        val strictStart = sessionManager.startSession(
            packages = setOf("com.instagram.android"),
            durationSeconds = 600L,
            strictMode = true
        )
        assertTrue(strictStart is SessionActionResult.Success)
        assertTrue(sessionManager.cancelSession() is SessionActionResult.Rejected)

        // Daily Limits and Schedules remain fully operational for ordinary apps
        val limitsManager = AppLimitsManager(context, preferences, appRepository = appRepository)
        val scheduleManager = ScheduleManager(context, preferences, sessionManager, appRepository)
        assertTrue(limitsManager.saveLimit("com.google.android.youtube", dailyLimitMinutes = 45) is SessionActionResult.Success)
        assertEquals(1, limitsManager.getAllLimits().size)
        assertTrue(
            scheduleManager.saveSchedule(
                name = "Evening Focus",
                daysOfWeek = setOf(2, 3, 4),
                startHour = 19,
                startMinute = 0,
                durationMinutes = 60,
                packages = setOf("com.instagram.android")
            ) is SessionActionResult.Success
        )
        assertEquals(1, scheduleManager.getSchedules().size)
    }
}
