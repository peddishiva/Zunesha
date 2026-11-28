package com.example.appblock

import android.content.ComponentName
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.appblock.data.AppRepository
import com.example.appblock.data.BlockPreferences
import com.example.appblock.domain.FocusSessionManager
import com.example.appblock.domain.SessionActionResult
import com.example.appblock.domain.StrictModeController
import com.example.appblock.guard.UninstallDetectionEngine
import com.example.appblock.guard.UninstallGuardController
import com.example.appblock.model.FocusSession
import com.example.appblock.model.SessionStatus
import android.graphics.Rect
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.example.appblock.overlay.BlockOverlayController
import com.example.appblock.service.AppBlockAccessibilityService
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppBlockLogicTest {

    private lateinit var context: Context
    private lateinit var preferences: BlockPreferences
    private lateinit var strictModeController: StrictModeController
    private lateinit var sessionManager: FocusSessionManager
    private lateinit var appRepository: AppRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        preferences = BlockPreferences(context)
        preferences.clearLock()
        strictModeController = StrictModeController()
        sessionManager = FocusSessionManager(context, preferences)
        appRepository = AppRepository(context, preferences)

        // Register representative user apps in Robolectric's PackageManager
        val shadowPm = shadowOf(context.packageManager)
        listOf(
            "com.instagram.android" to "Instagram",
            "com.google.android.youtube" to "YouTube"
        ).forEach { (pkg, label) ->
            val appInfo = android.content.pm.ApplicationInfo().apply {
                packageName = pkg
                name = label
                nonLocalizedLabel = label
                flags = 0
            }
            val pkgInfo = android.content.pm.PackageInfo().apply {
                packageName = pkg
                applicationInfo = appInfo
            }
            shadowPm.installPackage(pkgInfo)
        }
    }

    // -------------------------------------------------------------
    // 1. Session Timing & Expiration Math
    // -------------------------------------------------------------
    @Test
    fun testFocusSession_timingCalculations() {
        val now = System.currentTimeMillis()
        val durationSeconds = 60L
        val endTime = now + (durationSeconds * 1000L)

        val session = FocusSession(
            status = SessionStatus.ACTIVE,
            blockedPackages = setOf("com.instagram.android"),
            startTimeMillis = now,
            endTimeMillis = endTime,
            totalDurationSeconds = durationSeconds,
            strictMode = true
        )

        assertTrue("Session should be active", session.isActive)
        assertFalse("Session should not be expired yet", session.isExpired)
        assertTrue("Remaining seconds should be around 60", session.remainingSeconds in 58L..60L)
    }

    @Test
    fun testFocusSession_expirationDetection() {
        val pastTime = System.currentTimeMillis() - 10000L
        val expiredSession = FocusSession(
            status = SessionStatus.ACTIVE,
            blockedPackages = setOf("com.instagram.android"),
            startTimeMillis = pastTime - 60000L,
            endTimeMillis = pastTime,
            totalDurationSeconds = 60L
        )

        assertFalse("Expired session should not be active", expiredSession.isActive)
        assertTrue("Expired session should report isExpired = true", expiredSession.isExpired)
        assertEquals("Remaining seconds should be 0", 0L, expiredSession.remainingSeconds)
    }

    // -------------------------------------------------------------
    // 2. Multi-Package Matching (Block vs. Allow)
    // -------------------------------------------------------------
    @Test
    fun testMultiPackageMatching_blockVsAllow() {
        val now = System.currentTimeMillis()
        val session = FocusSession(
            status = SessionStatus.ACTIVE,
            blockedPackages = setOf("com.instagram.android", "com.google.android.youtube"),
            startTimeMillis = now,
            endTimeMillis = now + 60000L,
            totalDurationSeconds = 60L
        )

        // Instagram -> BLOCK
        assertTrue("Instagram should be blocked", session.isPackageBlocked("com.instagram.android"))
        // YouTube -> BLOCK
        assertTrue("YouTube should be blocked", session.isPackageBlocked("com.google.android.youtube"))
        // WhatsApp -> ALLOW
        assertFalse("WhatsApp should be allowed", session.isPackageBlocked("com.whatsapp"))
    }

    @Test
    fun testPackageMatching_unblockedWhenSessionExpires() {
        val past = System.currentTimeMillis() - 1000L
        val expiredSession = FocusSession(
            status = SessionStatus.ACTIVE,
            blockedPackages = setOf("com.instagram.android"),
            startTimeMillis = past - 60000L,
            endTimeMillis = past,
            totalDurationSeconds = 60L
        )

        // Once expired, package is NOT blocked
        assertFalse("Expired session must NOT block packages", expiredSession.isPackageBlocked("com.instagram.android"))
    }

    // -------------------------------------------------------------
    // 3. Strict Mode Domain Enforcement
    // -------------------------------------------------------------
    @Test
    fun testStrictMode_rejectsCancellationWhileActive() {
        val now = System.currentTimeMillis()
        val strictSession = FocusSession(
            status = SessionStatus.ACTIVE,
            blockedPackages = setOf("com.instagram.android"),
            startTimeMillis = now,
            endTimeMillis = now + 60000L,
            totalDurationSeconds = 60L,
            strictMode = true
        )

        val result = strictModeController.canCancelSession(strictSession)
        assertTrue("Strict session cancel should be rejected", result is SessionActionResult.Rejected)
        val rejected = result as SessionActionResult.Rejected
        assertTrue("Rejection reason should mention Strict Mode", rejected.reason.contains("Strict Mode"))
    }

    @Test
    fun testNonStrictMode_allowsCancellation() {
        val now = System.currentTimeMillis()
        val normalSession = FocusSession(
            status = SessionStatus.ACTIVE,
            blockedPackages = setOf("com.instagram.android"),
            startTimeMillis = now,
            endTimeMillis = now + 60000L,
            totalDurationSeconds = 60L,
            strictMode = false
        )

        val result = strictModeController.canCancelSession(normalSession)
        assertTrue("Normal session can be cancelled", result is SessionActionResult.Success)
    }

    @Test
    fun testStrictMode_rejectsModifyingBlockedApps() {
        val now = System.currentTimeMillis()
        val strictSession = FocusSession(
            status = SessionStatus.ACTIVE,
            blockedPackages = setOf("com.instagram.android"),
            startTimeMillis = now,
            endTimeMillis = now + 60000L,
            strictMode = true
        )

        val modifyResult = strictModeController.canModifyBlockedApps(strictSession)
        assertTrue("Modifying apps during strict mode must be rejected", modifyResult is SessionActionResult.Rejected)
    }

    @Test
    fun testStrictMode_rejectsChangingDuration() {
        val now = System.currentTimeMillis()
        val strictSession = FocusSession(
            status = SessionStatus.ACTIVE,
            blockedPackages = setOf("com.instagram.android"),
            startTimeMillis = now,
            endTimeMillis = now + 60000L,
            strictMode = true
        )

        val durationResult = strictModeController.canChangeDuration(strictSession)
        assertTrue("Changing duration during strict mode must be rejected", durationResult is SessionActionResult.Rejected)
    }

    // -------------------------------------------------------------
    // 4. Persistence & Process Death Recovery
    // -------------------------------------------------------------
    @Test
    fun testSessionPersistence_acrossProcessRestart() {
        val now = System.currentTimeMillis()
        val endTime = now + 300000L // 5 minutes

        val originalSession = FocusSession(
            status = SessionStatus.ACTIVE,
            blockedPackages = setOf("com.instagram.android", "com.google.android.youtube"),
            primaryAppLabel = "Instagram",
            startTimeMillis = now,
            endTimeMillis = endTime,
            totalDurationSeconds = 300L,
            strictMode = true
        )

        // Save session in first instance
        preferences.saveSession(originalSession)

        // Instantiate completely fresh preferences & session manager simulating new process
        val newPreferences = BlockPreferences(context)
        val restored = newPreferences.loadSession()

        assertEquals(SessionStatus.ACTIVE, restored.status)
        assertEquals(2, restored.blockedPackages.size)
        assertTrue(restored.blockedPackages.contains("com.instagram.android"))
        assertTrue(restored.blockedPackages.contains("com.google.android.youtube"))
        assertEquals(endTime, restored.endTimeMillis)
        assertTrue(restored.strictMode)
        assertTrue("Restored session should be active", restored.isActive)
    }

    // -------------------------------------------------------------
    // 5. App Selection Safety (Never Block Self or Critical System)
    // -------------------------------------------------------------
    @Test
    fun testAppRepository_protectsCriticalComponents() {
        assertFalse("Cannot block App Block itself", appRepository.isSafeToBlock(context.packageName))
        assertFalse("Cannot block system settings", appRepository.isSafeToBlock("com.android.settings"))
        assertFalse("Cannot block system UI", appRepository.isSafeToBlock("com.android.systemui"))
        assertFalse("Cannot block package installer", appRepository.isSafeToBlock("com.android.packageinstaller"))
        assertFalse("Cannot block emergency dialer", appRepository.isSafeToBlock("com.android.emergency"))

        assertTrue("Instagram is safe to block", appRepository.isSafeToBlock("com.instagram.android"))
        assertTrue("YouTube is safe to block", appRepository.isSafeToBlock("com.google.android.youtube"))
    }

    // -------------------------------------------------------------
    // 6. Uninstall Guard & Detection Engine (Strict Mode)
    // -------------------------------------------------------------
    @Test
    fun testUninstallDetection_targetZunesha_triggersDetection() {
        val engine = UninstallDetectionEngine(
            targetPackageName = "com.example.appblock",
            targetAppName = "Zunesha"
        )

        // Case 1: Package installer asking to uninstall Zunesha by app label
        assertTrue(
            "Package installer dialog for Zunesha must trigger detection",
            engine.isUninstallAttemptForTarget(
                packageName = "com.google.android.packageinstaller",
                windowTitle = "Do you want to uninstall Zunesha?"
            )
        )

        // Case 2: Package installer targeting Zunesha by package name
        assertTrue(
            "Package installer dialog containing package name must trigger detection",
            engine.isUninstallAttemptForTarget(
                packageName = "com.android.packageinstaller",
                windowTitle = "com.example.appblock"
            )
        )

        // Case 3: Settings App Info page for Zunesha
        assertTrue(
            "Settings App Info screen for Zunesha must trigger detection",
            engine.isUninstallAttemptForTarget(
                packageName = "com.android.settings",
                windowTitle = "App info - Zunesha"
            )
        )
    }

    @Test
    fun testUninstallDetection_unrelatedApp_doesNotTriggerDetection() {
        val engine = UninstallDetectionEngine(
            targetPackageName = "com.example.appblock",
            targetAppName = "Zunesha"
        )

        // Case 1: Uninstall dialog for another app (e.g. Instagram)
        assertFalse(
            "Package installer for an unrelated app must NOT trigger detection",
            engine.isUninstallAttemptForTarget(
                packageName = "com.google.android.packageinstaller",
                windowTitle = "Do you want to uninstall Instagram?"
            )
        )

        // Case 2: Settings App Info page for another app
        assertFalse(
            "Settings App Info for an unrelated app must NOT trigger detection",
            engine.isUninstallAttemptForTarget(
                packageName = "com.android.settings",
                windowTitle = "App info - YouTube"
            )
        )

        // Case 3: General system settings screens (Wi-Fi, Bluetooth, Apps list)
        assertFalse(
            "General Wi-Fi settings must NOT trigger detection",
            engine.isUninstallAttemptForTarget(
                packageName = "com.android.settings",
                windowTitle = "Network & internet"
            )
        )

        assertFalse(
            "All apps list must NOT trigger detection",
            engine.isUninstallAttemptForTarget(
                packageName = "com.android.settings",
                windowTitle = "All apps"
            )
        )
    }

    @Test
    fun testUninstallGuard_inactiveSession_doesNotTriggerGuard() {
        // When there is no active session, uninstall guard should not activate
        val inactiveSession = FocusSession(
            status = SessionStatus.IDLE,
            strictMode = false
        )

        val guard = UninstallGuardController(context)
        guard.permissionChecker = { true }

        // Reconcile with empty/inactive session
        guard.reconcileWindows(emptyList(), inactiveSession)

        assertFalse("Guard overlay must NOT show when session is inactive", guard.isGuardOverlayShowing)
    }

    @Test
    fun testUninstallGuard_standardSession_doesNotTriggerGuard() {
        // When session is active but NOT in Strict Mode, uninstall guard does not activate
        val standardSession = FocusSession(
            status = SessionStatus.ACTIVE,
            blockedPackages = setOf("com.instagram.android"),
            startTimeMillis = System.currentTimeMillis(),
            endTimeMillis = System.currentTimeMillis() + 60_000L,
            totalDurationSeconds = 60L,
            strictMode = false
        )

        val guard = UninstallGuardController(context)
        guard.permissionChecker = { true }

        guard.reconcileWindows(emptyList(), standardSession)

        assertFalse("Guard overlay must NOT show for non-strict session", guard.isGuardOverlayShowing)
    }

    @Test
    fun testUninstallDetection_privacyGuarantee_usesOnlyPublicMetadata() {
        // Verify that UninstallDetectionEngine works purely on package name & title strings,
        // without inspecting any accessibility node hierarchy, typed text, or passwords.
        val engine = UninstallDetectionEngine(
            targetPackageName = "com.example.appblock",
            targetAppName = "Zunesha"
        )

        // Valid metadata detection
        val detected = engine.isUninstallAttemptForTarget(
            packageName = "com.google.android.packageinstaller",
            windowTitle = "Uninstall Zunesha?"
        )
        assertTrue(detected)

        // Blank or null title does not match (privacy preservation: no node traversal attempted)
        assertFalse(engine.isUninstallAttemptForTarget("com.google.android.packageinstaller", null))
        assertFalse(engine.isUninstallAttemptForTarget("com.google.android.packageinstaller", ""))
        assertFalse(engine.isUninstallAttemptForTarget("com.android.settings", null))
    }

    @Test
    fun testUninstallDetection_localizedTitles_matchesProperAppName() {
        val engine = UninstallDetectionEngine(
            targetPackageName = "com.example.appblock",
            targetAppName = "Zunesha"
        )

        // Localized strings in different languages that mention "Zunesha"
        assertTrue(engine.isUninstallAttemptForTarget("com.google.android.packageinstaller", "¿Desea desinstalar Zunesha?"))
        assertTrue(engine.isUninstallAttemptForTarget("com.google.android.packageinstaller", "Zunesha をアンインストールしますか？"))
        assertTrue(engine.isUninstallAttemptForTarget("com.android.settings", "Paramètres des applications - Zunesha"))
        assertTrue(engine.isUninstallAttemptForTarget("com.android.settings", "App-Details: Zunesha"))

        // Unrelated app names in other languages must not match
        assertFalse(engine.isUninstallAttemptForTarget("com.google.android.packageinstaller", "¿Desea desinstalar YouTube?"))
        assertFalse(engine.isUninstallAttemptForTarget("com.android.settings", "Paramètres des applications - Chrome"))
    }

    @Test
    fun testUninstallGuard_overlayType_usesApplicationOverlayInUnitTestContext() {
        val guard = UninstallGuardController(context).apply {
            permissionChecker = { true }
        }
        val session = FocusSession(
            status = SessionStatus.ACTIVE,
            blockedPackages = setOf("com.instagram.android"),
            strictMode = true,
            endTimeMillis = System.currentTimeMillis() + 60_000L
        )

        val shown = guard.showProtectionOverlay(
            targetWindowId = 42,
            bounds = Rect(0, 0, 1080, 2400),
            session = session
        )

        assertTrue(shown)
        assertTrue(guard.isGuardOverlayShowing)
        // In unit test context without an active AccessibilityService instance, fallback is TYPE_APPLICATION_OVERLAY
        assertEquals(
            android.view.WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            guard.currentOverlayType
        )

        guard.hideProtectionOverlay()
        assertFalse(guard.isGuardOverlayShowing)
        assertEquals(0, guard.currentOverlayType)
    }

    // -------------------------------------------------------------
    // Launcher Uninstall Guard Verification & Non-Interference Tests
    // -------------------------------------------------------------
    @Test
    fun testLauncherUninstallConfirmation_targetingZunesha_activatesGuard() {
        val guard = UninstallGuardController(context).apply {
            permissionChecker = { true }
        }
        val session = FocusSession(
            status = SessionStatus.ACTIVE,
            blockedPackages = setOf("com.instagram.android"),
            strictMode = true,
            endTimeMillis = System.currentTimeMillis() + 60_000L
        )

        // Mock Launcher uninstall confirmation dialog for Zunesha (e.g. Funtouch OS / OriginOS com.bbk.launcher2)
        val dialogBounds = Rect(72, 850, 1008, 1550)
        val launcherDialogWindow = createMockWindow(
            windowType = AccessibilityWindowInfo.TYPE_APPLICATION,
            packageName = "com.bbk.launcher2",
            bounds = dialogBounds,
            title = "Uninstall \"Zunesha\"?"
        )

        val intercepted = guard.reconcileWindows(listOf(launcherDialogWindow), session)

        assertTrue("Launcher-initiated uninstall confirmation for Zunesha must activate the guard", intercepted)
        assertTrue("Protection overlay must be showing", guard.isGuardOverlayShowing)
        assertEquals("Overlay must cover the exact dialog bounds to block the red Uninstall button",
            dialogBounds, guard.currentProtectedBounds)
    }

    @Test
    fun testLauncherUninstallConfirmation_targetingUnrelatedApp_doesNotActivateGuard() {
        val guard = UninstallGuardController(context).apply {
            permissionChecker = { true }
        }
        val session = FocusSession(
            status = SessionStatus.ACTIVE,
            blockedPackages = setOf("com.instagram.android"),
            strictMode = true,
            endTimeMillis = System.currentTimeMillis() + 60_000L
        )

        // Case A: Launcher uninstall confirmation for Instagram
        val instagramDialogWindow = createMockWindow(
            windowType = AccessibilityWindowInfo.TYPE_APPLICATION,
            packageName = "com.bbk.launcher2",
            bounds = Rect(72, 850, 1008, 1550),
            title = "Uninstall \"Instagram\"?"
        )
        val instagramIntercepted = guard.reconcileWindows(listOf(instagramDialogWindow), session)
        assertFalse("Launcher uninstall confirmation for Instagram must NOT be intercepted", instagramIntercepted)
        assertFalse("Guard overlay must NOT show for unrelated app", guard.isGuardOverlayShowing)

        // Case B: Launcher uninstall confirmation for Snapchat
        val snapchatDialogWindow = createMockWindow(
            windowType = AccessibilityWindowInfo.TYPE_APPLICATION,
            packageName = "com.bbk.launcher2",
            bounds = Rect(72, 850, 1008, 1550),
            title = "Uninstall \"Snapchat\"?"
        )
        val snapchatIntercepted = guard.reconcileWindows(listOf(snapchatDialogWindow), session)
        assertFalse("Launcher uninstall confirmation for Snapchat must NOT be intercepted", snapchatIntercepted)
        assertFalse("Guard overlay must NOT show for Snapchat", guard.isGuardOverlayShowing)

        // Case C: Launcher uninstall confirmation for Flipboard
        val flipboardDialogWindow = createMockWindow(
            windowType = AccessibilityWindowInfo.TYPE_APPLICATION,
            packageName = "com.bbk.launcher2",
            bounds = Rect(72, 850, 1008, 1550),
            title = "Uninstall \"Flipboard\"?"
        )
        val flipboardIntercepted = guard.reconcileWindows(listOf(flipboardDialogWindow), session)
        assertFalse("Launcher uninstall confirmation for Flipboard must NOT be intercepted", flipboardIntercepted)
        assertFalse("Guard overlay must NOT show for Flipboard", guard.isGuardOverlayShowing)
    }

    @Test
    fun testSettingsUninstall_targetingZunesha_stillWorks() {
        val guard = UninstallGuardController(context).apply {
            permissionChecker = { true }
        }
        val session = FocusSession(
            status = SessionStatus.ACTIVE,
            blockedPackages = setOf("com.instagram.android"),
            strictMode = true,
            endTimeMillis = System.currentTimeMillis() + 60_000L
        )

        // Settings App Info page for Zunesha
        val settingsWindow = createMockWindow(
            windowType = AccessibilityWindowInfo.TYPE_APPLICATION,
            packageName = "com.android.settings",
            bounds = Rect(0, 0, 1080, 2400),
            title = "App info - Zunesha"
        )

        val intercepted = guard.reconcileWindows(listOf(settingsWindow), session)
        assertTrue("Settings App Info page for Zunesha must remain protected", intercepted)
        assertTrue("Guard overlay must be showing", guard.isGuardOverlayShowing)
    }

    @Test
    fun testNormalSettings_notBlocked() {
        val guard = UninstallGuardController(context).apply {
            permissionChecker = { true }
        }
        val session = FocusSession(
            status = SessionStatus.ACTIVE,
            blockedPackages = setOf("com.instagram.android"),
            strictMode = true,
            endTimeMillis = System.currentTimeMillis() + 60_000L
        )

        val normalScreens = listOf("Wi-Fi", "Bluetooth", "Display", "Apps", "Sound & vibration")
        for (screenTitle in normalScreens) {
            val window = createMockWindow(
                windowType = AccessibilityWindowInfo.TYPE_APPLICATION,
                packageName = "com.android.settings",
                bounds = Rect(0, 0, 1080, 2400),
                title = screenTitle
            )
            val intercepted = guard.reconcileWindows(listOf(window), session)
            assertFalse("Settings screen '$screenTitle' must NOT be blocked", intercepted)
            assertFalse("Overlay must NOT show on normal settings", guard.isGuardOverlayShowing)
        }
    }

    @Test
    fun testOverlayDismissed_guardStateRemainsActive() {
        val guard = UninstallGuardController(context).apply {
            permissionChecker = { true }
        }
        val session = FocusSession(
            status = SessionStatus.ACTIVE,
            blockedPackages = setOf("com.instagram.android"),
            strictMode = true,
            endTimeMillis = System.currentTimeMillis() + 60_000L
        )

        val launcherDialogWindow = createMockWindow(
            windowType = AccessibilityWindowInfo.TYPE_APPLICATION,
            packageName = "com.bbk.launcher2",
            bounds = Rect(72, 850, 1008, 1550),
            title = "Uninstall \"Zunesha\"?"
        )

        // 1. Initial activation
        guard.reconcileWindows(listOf(launcherDialogWindow), session)
        assertTrue("Guard must be showing initially", guard.isGuardOverlayShowing)

        // 2. User returns home or overlay is dismissed
        guard.hideProtectionOverlay()
        assertFalse("Guard overlay must be hidden after dismissal", guard.isGuardOverlayShowing)

        // 3. User repeats flow: long press Zunesha -> Uninstall
        val reIntercepted = guard.reconcileWindows(listOf(launcherDialogWindow), session)
        assertTrue("Guard must activate again after dismissal when flow is repeated", reIntercepted)
        assertTrue("Protection overlay must be showing again", guard.isGuardOverlayShowing)
    }

    @Test
    fun testSessionExpiration_guardRemoved() {
        val guard = UninstallGuardController(context).apply {
            permissionChecker = { true }
        }
        val activeSession = FocusSession(
            status = SessionStatus.ACTIVE,
            blockedPackages = setOf("com.instagram.android"),
            strictMode = true,
            endTimeMillis = System.currentTimeMillis() + 60_000L
        )

        val launcherDialogWindow = createMockWindow(
            windowType = AccessibilityWindowInfo.TYPE_APPLICATION,
            packageName = "com.bbk.launcher2",
            bounds = Rect(72, 850, 1008, 1550),
            title = "Uninstall \"Zunesha\"?"
        )

        // Active session -> guard is showing
        guard.reconcileWindows(listOf(launcherDialogWindow), activeSession)
        assertTrue(guard.isGuardOverlayShowing)

        // Session expires (endTimeMillis in the past)
        val pastTime = System.currentTimeMillis() - 5000L
        val expiredSession = FocusSession(
            status = SessionStatus.ACTIVE,
            blockedPackages = setOf("com.instagram.android"),
            strictMode = true,
            startTimeMillis = pastTime - 60_000L,
            endTimeMillis = pastTime,
            totalDurationSeconds = 60L
        )

        val interceptedAfterExpiry = guard.reconcileWindows(listOf(launcherDialogWindow), expiredSession)
        assertFalse("After session expiration, guard must NOT intercept uninstall", interceptedAfterExpiry)
        assertFalse("Overlay must be removed upon session expiration", guard.isGuardOverlayShowing)
    }

    @Test
    fun testDuplicateEvents_noDuplicateOverlays() {
        val guard = UninstallGuardController(context).apply {
            permissionChecker = { true }
        }
        val session = FocusSession(
            status = SessionStatus.ACTIVE,
            blockedPackages = setOf("com.instagram.android"),
            strictMode = true,
            endTimeMillis = System.currentTimeMillis() + 60_000L
        )

        val launcherDialogWindow = createMockWindow(
            windowType = AccessibilityWindowInfo.TYPE_APPLICATION,
            packageName = "com.bbk.launcher2",
            bounds = Rect(72, 850, 1008, 1550),
            title = "Uninstall \"Zunesha\"?"
        )

        // Simulate 5 duplicate rapid window events
        for (i in 1..5) {
            val intercepted = guard.reconcileWindows(listOf(launcherDialogWindow), session)
            assertTrue("Reconcile should return true on event $i", intercepted)
            assertTrue("Overlay must remain showing on event $i", guard.isGuardOverlayShowing)
        }
    }

    // -------------------------------------------------------------
    // 7. Android 12+ AlarmManager Exact Alarm & Fallback
    // -------------------------------------------------------------
    @Test
    fun testTimerManager_handlesExactAlarmPermissionAndFallback() {
        val timerManager = com.example.appblock.timer.TimerManager(context)

        // Verify canScheduleExactAlarms does not crash and returns a boolean
        val canSchedule = timerManager.canScheduleExactAlarms()
        assertNotNull("canScheduleExactAlarms must return a valid boolean", canSchedule)

        // Verify scheduling with future time does not throw an unhandled exception
        val futureTime = System.currentTimeMillis() + 60_000L
        timerManager.scheduleExpiration(
            triggerAtMillis = futureTime,
            targetPackage = "com.instagram.android",
            appName = "Instagram"
        )

        // Verify canceling does not throw
        timerManager.cancelExpiration()

        // Verify getExactAlarmSettingsIntent returns an Intent on API 31+
        val settingsIntent = timerManager.getExactAlarmSettingsIntent()
        assertNotNull("Settings intent should be provided on Android 12+", settingsIntent)
        assertTrue("Intent should have ACTION_REQUEST_SCHEDULE_EXACT_ALARM",
            settingsIntent?.action == android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
    }

    // -------------------------------------------------------------
    // 8. Authoritative endTimeMillis Reconciles Even If Alarm Is Delayed Or Absent
    // -------------------------------------------------------------
    @Test
    fun testAuthoritativeEndTime_reconcilesWithoutAlarmTrigger() {
        val pastTime = System.currentTimeMillis() - 5000L
        val session = FocusSession(
            status = SessionStatus.ACTIVE,
            blockedPackages = setOf("com.instagram.android"),
            startTimeMillis = pastTime - 60000L,
            endTimeMillis = pastTime,
            totalDurationSeconds = 60L
        )

        preferences.saveSession(session)

        // Verify that isPackageBlocked automatically reconciles and unblocks
        val isBlocked = sessionManager.isPackageBlocked("com.instagram.android")
        assertFalse("Package should be automatically unblocked because endTimeMillis is in the past", isBlocked)

        val currentSession = sessionManager.getCurrentSession()
        assertEquals("Session should be reconciled to COMPLETED", SessionStatus.COMPLETED, currentSession.status)
    }

    // -------------------------------------------------------------
    // 9. BootReceiver Reconciles Session Without Crashing
    // -------------------------------------------------------------
    @Test
    fun testBootReceiver_handlesRebootReconciliationSafely() {
        val receiver = com.example.appblock.receiver.BootReceiver()

        // Case A: Expired session across reboot
        val pastTime = System.currentTimeMillis() - 1000L
        preferences.saveSession(
            FocusSession(
                status = SessionStatus.ACTIVE,
                blockedPackages = setOf("com.instagram.android"),
                startTimeMillis = pastTime - 60000L,
                endTimeMillis = pastTime,
                totalDurationSeconds = 60L
            )
        )

        val bootIntent = android.content.Intent(android.content.Intent.ACTION_BOOT_COMPLETED)
        receiver.onReceive(context, bootIntent)

        val sessionAfterBoot = preferences.loadSession()
        assertEquals("Expired session should be marked COMPLETED by BootReceiver",
            SessionStatus.COMPLETED, sessionAfterBoot.status)

        // Case B: Active session across reboot
        val futureTime = System.currentTimeMillis() + 120_000L
        preferences.saveSession(
            FocusSession(
                status = SessionStatus.ACTIVE,
                blockedPackages = setOf("com.instagram.android"),
                startTimeMillis = System.currentTimeMillis(),
                endTimeMillis = futureTime,
                totalDurationSeconds = 120L
            )
        )

        receiver.onReceive(context, bootIntent)
        val activeSessionAfterBoot = preferences.loadSession()
        assertTrue("Active session should remain active after BootReceiver", activeSessionAfterBoot.isActive)
    }

    // -------------------------------------------------------------
    // 10. Multi-Window and Accessibility Detection Tests
    // -------------------------------------------------------------
    private fun createMockWindow(
        windowType: Int,
        packageName: String?,
        bounds: Rect = Rect(0, 0, 1080, 2400),
        title: String? = null
    ): AccessibilityWindowInfo {
        val window = AccessibilityWindowInfo.obtain()
        val shadow = shadowOf(window)
        shadow.setType(windowType)
        shadow.setBoundsInScreen(bounds)
        if (title != null) {
            shadow.setTitle(title)
        }
        if (packageName != null) {
            val rootNode = AccessibilityNodeInfo.obtain()
            rootNode.packageName = packageName
            shadow.setRoot(rootNode)
        }
        return window
    }

    private fun startTestSession(blockedPackages: Set<String> = setOf("com.instagram.android")): FocusSession {
        val futureTime = System.currentTimeMillis() + 300_000L
        val session = FocusSession(
            status = SessionStatus.ACTIVE,
            blockedPackages = blockedPackages,
            startTimeMillis = System.currentTimeMillis(),
            endTimeMillis = futureTime,
            totalDurationSeconds = 300L,
            strictMode = true
        )
        preferences.saveSession(session)
        return session
    }

    @Test
    fun testForegroundDetection_blockedPackage_triggersEnforcement() {
        startTestSession(setOf("com.instagram.android"))
        val service = AppBlockAccessibilityService()
        service.initForTesting(sessionManager)
        service.customPackageName = "com.example.appblock"
        var launchedPackage: String? = null
        service.launchBlockActivityAction = { pkg -> launchedPackage = pkg }

        val event = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)
        event.packageName = "com.instagram.android"

        service.onAccessibilityEvent(event)

        assertEquals("BlockScreenActivity should be launched for blocked foreground package",
            "com.instagram.android", launchedPackage)
        assertEquals(1, service.blockLaunchCount)
    }

    @Test
    fun testForegroundDetection_allowedPackage_doesNotTrigger() {
        startTestSession(setOf("com.instagram.android"))
        val service = AppBlockAccessibilityService()
        service.initForTesting(sessionManager)
        service.customPackageName = "com.example.appblock"
        var launchedPackage: String? = null
        service.launchBlockActivityAction = { pkg -> launchedPackage = pkg }

        val event = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)
        event.packageName = "com.google.android.calculator"

        service.onAccessibilityEvent(event)

        assertNull("Allowed package should never trigger blocking", launchedPackage)
        assertEquals(0, service.blockLaunchCount)
    }

    @Test
    fun testMultiWindowDetection_blockedPackageWindow_triggersEnforcement() {
        startTestSession(setOf("com.instagram.android"))
        val service = AppBlockAccessibilityService()
        service.initForTesting(sessionManager)
        service.customPackageName = "com.example.appblock"
        var launchedPackage: String? = null
        service.launchBlockActivityAction = { pkg -> launchedPackage = pkg }

        val blockedWindow = createMockWindow(AccessibilityWindowInfo.TYPE_APPLICATION, "com.instagram.android")
        service.windowListProvider = { listOf(blockedWindow) }

        // Trigger via TYPE_WINDOWS_CHANGED (where event.packageName is null or system)
        val event = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOWS_CHANGED)
        event.packageName = null

        service.onAccessibilityEvent(event)

        assertEquals("Multi-window inspection must detect blocked package in interactive window",
            "com.instagram.android", launchedPackage)
        assertEquals(1, service.blockLaunchCount)
    }

    @Test
    fun testMultiWindowDetection_allowedPackageWindow_doesNotTrigger() {
        startTestSession(setOf("com.instagram.android"))
        val service = AppBlockAccessibilityService()
        service.initForTesting(sessionManager)
        service.customPackageName = "com.example.appblock"
        var launchedPackage: String? = null
        service.launchBlockActivityAction = { pkg -> launchedPackage = pkg }

        val allowedWindow = createMockWindow(AccessibilityWindowInfo.TYPE_APPLICATION, "com.android.calculator2")
        service.windowListProvider = { listOf(allowedWindow) }

        val event = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOWS_CHANGED)
        service.onAccessibilityEvent(event)

        assertNull("Allowed application in multi-window should not trigger block", launchedPackage)
        assertEquals(0, service.blockLaunchCount)
    }

    @Test
    fun testMultiWindowDetection_multipleSimultaneousWindows_detectsBlockedPane() {
        startTestSession(setOf("com.instagram.android"))
        val service = AppBlockAccessibilityService()
        service.initForTesting(sessionManager)
        service.customPackageName = "com.example.appblock"
        var launchedPackage: String? = null
        service.launchBlockActivityAction = { pkg -> launchedPackage = pkg }

        // Split screen: App Block pane, Split-screen divider, Instagram pane
        val appBlockWindow = createMockWindow(AccessibilityWindowInfo.TYPE_APPLICATION, "com.example.appblock")
        val dividerWindow = createMockWindow(AccessibilityWindowInfo.TYPE_SPLIT_SCREEN_DIVIDER, "com.android.systemui")
        val instagramWindow = createMockWindow(AccessibilityWindowInfo.TYPE_APPLICATION, "com.instagram.android")

        service.windowListProvider = { listOf(appBlockWindow, dividerWindow, instagramWindow) }

        val detected = service.detectBlockedVisibleWindows()

        assertTrue("Should detect blocked package among multiple simultaneous windows", detected)
        assertEquals("com.instagram.android", launchedPackage)
        assertEquals(1, service.blockLaunchCount)
    }

    @Test
    fun testMultiWindowDetection_ownPackageIgnored() {
        startTestSession(setOf("com.instagram.android"))
        val service = AppBlockAccessibilityService()
        service.initForTesting(sessionManager)
        service.customPackageName = "com.example.appblock"
        var launchedPackage: String? = null
        service.launchBlockActivityAction = { pkg -> launchedPackage = pkg }

        val ownWindow = createMockWindow(AccessibilityWindowInfo.TYPE_APPLICATION, "com.example.appblock")
        service.windowListProvider = { listOf(ownWindow) }

        val detected = service.detectBlockedVisibleWindows()

        assertFalse("App Block's own window must never be flagged as blocked", detected)
        assertNull(launchedPackage)
        assertEquals(0, service.blockLaunchCount)
    }

    @Test
    fun testEventDeduplication_duplicateWindowsChangedEvents_debounced() {
        startTestSession(setOf("com.instagram.android"))
        val service = AppBlockAccessibilityService()
        service.initForTesting(sessionManager)
        service.customPackageName = "com.example.appblock"
        var launchCount = 0
        service.launchBlockActivityAction = { launchCount++ }

        val instagramWindow = createMockWindow(AccessibilityWindowInfo.TYPE_APPLICATION, "com.instagram.android")
        service.windowListProvider = { listOf(instagramWindow) }

        // Simulate rapid burst of 5 TYPE_WINDOWS_CHANGED events (e.g. during split-screen resize)
        for (i in 1..5) {
            val event = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOWS_CHANGED)
            service.onAccessibilityEvent(event)
        }

        assertEquals("Rapid duplicate window events within debounce window must only launch block activity once",
            1, launchCount)
    }

    @Test
    fun testEventDeduplication_duplicateWindowStateChangedEvents_debounced() {
        startTestSession(setOf("com.instagram.android"))
        val service = AppBlockAccessibilityService()
        service.initForTesting(sessionManager)
        service.customPackageName = "com.example.appblock"
        var launchCount = 0
        service.launchBlockActivityAction = { launchCount++ }

        // Simulate rapid burst of 5 TYPE_WINDOW_STATE_CHANGED events
        for (i in 1..5) {
            val event = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)
            event.packageName = "com.instagram.android"
            service.onAccessibilityEvent(event)
        }

        assertEquals("Rapid duplicate state events within debounce window must only launch block activity once",
            1, launchCount)
    }

    @Test
    fun testMultiWindowDetection_expiredSession_noBlocking() {
        val pastTime = System.currentTimeMillis() - 10_000L
        val expiredSession = FocusSession(
            status = SessionStatus.ACTIVE,
            blockedPackages = setOf("com.instagram.android"),
            startTimeMillis = pastTime - 60_000L,
            endTimeMillis = pastTime,
            totalDurationSeconds = 60L
        )
        preferences.saveSession(expiredSession)

        val service = AppBlockAccessibilityService()
        service.initForTesting(sessionManager)
        service.customPackageName = "com.example.appblock"
        var launchedPackage: String? = null
        service.launchBlockActivityAction = { pkg -> launchedPackage = pkg }

        val instagramWindow = createMockWindow(AccessibilityWindowInfo.TYPE_APPLICATION, "com.instagram.android")
        service.windowListProvider = { listOf(instagramWindow) }

        val event = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOWS_CHANGED)
        service.onAccessibilityEvent(event)

        assertNull("Expired session must not enforce blocking in multi-window", launchedPackage)
        assertEquals(0, service.blockLaunchCount)
        assertFalse(sessionManager.isSessionActive())
    }

    // -------------------------------------------------------------
    // 11. Window-Level Overlay Enforcement Tests
    // -------------------------------------------------------------
    @Test
    fun testBlockOverlayController_showAndHideLifecycle() {
        val overlayController = BlockOverlayController(context).apply {
            permissionChecker = { true }
        }
        val session = startTestSession(setOf("com.instagram.android"))
        val splitBounds = Rect(0, 1200, 1080, 2400)

        assertFalse(overlayController.isShowing)

        val shown = overlayController.showOrUpdateOverlay(
            packageName = "com.instagram.android",
            bounds = splitBounds,
            session = session
        )

        assertTrue("Overlay should be displayed when permission is granted", shown)
        assertTrue(overlayController.isShowing)
        assertEquals("com.instagram.android", overlayController.currentBlockedPackage)
        assertEquals(splitBounds, overlayController.currentBounds)

        overlayController.hideOverlay()
        assertFalse("Overlay should be hidden after hideOverlay()", overlayController.isShowing)
    }

    @Test
    fun testMultiWindowDetection_triggersOverlayWhenPermissionGranted() {
        val session = startTestSession(setOf("com.instagram.android"))
        val service = AppBlockAccessibilityService()
        val overlayController = BlockOverlayController(context).apply {
            permissionChecker = { true }
        }
        service.initForTesting(sessionManager, overlayController)
        service.customPackageName = "com.example.appblock"
        var launchedPackage: String? = null
        service.launchBlockActivityAction = { pkg -> launchedPackage = pkg }

        val splitBounds = Rect(0, 1200, 1080, 2400)
        val instagramWindow = createMockWindow(
            AccessibilityWindowInfo.TYPE_APPLICATION,
            "com.instagram.android",
            splitBounds
        )
        service.windowListProvider = { listOf(instagramWindow) }

        val detected = service.reconcileBlockedWindows()

        assertTrue("reconcileBlockedWindows must detect blocked window", detected)
        assertEquals("com.instagram.android", launchedPackage)
        assertTrue("Overlay controller must be showing", overlayController.isShowing)
        assertEquals("com.instagram.android", overlayController.currentBlockedPackage)
        assertEquals(splitBounds, overlayController.currentBounds)
    }

    @Test
    fun testMultiWindowDetection_hidesOverlayWhenBlockedWindowCloses() {
        startTestSession(setOf("com.instagram.android"))
        val service = AppBlockAccessibilityService()
        val overlayController = BlockOverlayController(context).apply {
            permissionChecker = { true }
        }
        service.initForTesting(sessionManager, overlayController)
        service.customPackageName = "com.example.appblock"

        val splitBounds = Rect(0, 1200, 1080, 2400)
        val instagramWindow = createMockWindow(
            AccessibilityWindowInfo.TYPE_APPLICATION,
            "com.instagram.android",
            splitBounds
        )
        service.windowListProvider = { listOf(instagramWindow) }
        service.reconcileBlockedWindows()
        assertTrue("Overlay must be showing initially", overlayController.isShowing)

        // Blocked window is closed / removed from interactive windows
        service.windowListProvider = { emptyList() }
        val detected = service.reconcileBlockedWindows()

        assertFalse("No blocked window detected", detected)
        assertFalse("Overlay must be hidden when blocked window closes", overlayController.isShowing)
    }

    @Test
    fun testMultiWindowDetection_withoutOverlayPermission_stillEnforcesActivity() {
        startTestSession(setOf("com.instagram.android"))
        val service = AppBlockAccessibilityService()
        val overlayController = BlockOverlayController(context).apply {
            permissionChecker = { false }
        }
        service.initForTesting(sessionManager, overlayController)
        service.customPackageName = "com.example.appblock"
        var launchedPackage: String? = null
        service.launchBlockActivityAction = { pkg -> launchedPackage = pkg }

        val splitBounds = Rect(0, 1200, 1080, 2400)
        val instagramWindow = createMockWindow(
            AccessibilityWindowInfo.TYPE_APPLICATION,
            "com.instagram.android",
            splitBounds
        )
        service.windowListProvider = { listOf(instagramWindow) }

        val detected = service.reconcileBlockedWindows()

        assertTrue("Service should still report detected", detected)
        assertEquals("com.instagram.android", launchedPackage)
        assertFalse("Overlay must not show without permission", overlayController.isShowing)
    }

    // -------------------------------------------------------------
    // 12. Complete Zunesha Setup & First-Launch Protection Flow
    // -------------------------------------------------------------
    @Test
    fun testFirstLaunch_defaultsToSetupScreen() {
        preferences.setInitialSetupCompleted(false)
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val viewModel = com.example.appblock.ui.BlockViewModel(
            application = app,
            sessionManager = sessionManager,
            appRepository = appRepository,
            preferences = preferences
        )

        assertEquals(
            "First launch must route to SETUP screen, not main dashboard",
            com.example.appblock.ui.AppScreen.SETUP,
            viewModel.uiState.value.currentScreen
        )
        assertFalse("Initial setup must not be marked completed", viewModel.uiState.value.isInitialSetupCompleted)
    }

    @Test
    fun testSetupScreen_progressCalculationAndReadiness() {
        preferences.setInitialSetupCompleted(false)
        preferences.setBatteryProtectionReviewed(true)
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val viewModel = com.example.appblock.ui.BlockViewModel(
            application = app,
            sessionManager = sessionManager,
            appRepository = appRepository,
            preferences = preferences
        )

        // Battery protection review is optional and must NOT count toward required readiness (2 required: Accessibility + Overlay)
        assertEquals(2, viewModel.uiState.value.totalRequiredProtections)
        assertTrue(viewModel.uiState.value.isBatterySettingsReviewed)
        assertFalse(viewModel.uiState.value.isBatteryOptimizationIgnored)

        // If neither Accessibility nor Overlay is enabled in Robolectric, count must be 0 and setup not ready
        if (!viewModel.uiState.value.isAccessibilityEnabled && !viewModel.uiState.value.isOverlayPermissionGranted) {
            assertEquals(0, viewModel.uiState.value.requiredProtectionsCompleted)
            assertFalse("Setup must not be ready if required protections are missing", viewModel.uiState.value.isSetupReady)
        }
    }

    @Test
    fun testSetupScreen_completeSetupTransitionsToSelectApps() {
        preferences.setInitialSetupCompleted(false)
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val viewModel = com.example.appblock.ui.BlockViewModel(
            application = app,
            sessionManager = sessionManager,
            appRepository = appRepository,
            preferences = preferences
        )

        viewModel.completeInitialSetup()

        assertTrue("Initial setup must be flagged completed", preferences.isInitialSetupCompleted())
        assertEquals(
            "Screen must navigate to SELECT_APPS after completing setup",
            com.example.appblock.ui.AppScreen.SELECT_APPS,
            viewModel.uiState.value.currentScreen
        )
    }

    @Test
    fun testProtectionRevocation_forcesSetupScreenWithWarning() {
        preferences.setInitialSetupCompleted(true)
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val viewModel = com.example.appblock.ui.BlockViewModel(
            application = app,
            sessionManager = sessionManager,
            appRepository = appRepository,
            preferences = preferences
        )

        // Simulate being on the main dashboard
        viewModel.navigateTo(com.example.appblock.ui.AppScreen.SELECT_APPS)

        // Reconcile state where real system permissions (accessibility/overlay) are missing in Robolectric
        viewModel.refreshState()

        // When required protections are missing after initial setup, system must force SETUP screen with warning
        if (!viewModel.uiState.value.isAccessibilityEnabled || !viewModel.uiState.value.isOverlayPermissionGranted) {
            assertEquals(
                "Revoked protections must redirect to SETUP screen",
                com.example.appblock.ui.AppScreen.SETUP,
                viewModel.uiState.value.currentScreen
            )
            assertTrue(
                "Revocation warning flag must be set",
                viewModel.uiState.value.isProtectionRevokedWarning
            )
            assertNotNull("Warning message must be populated", viewModel.uiState.value.errorMessage)
        }
    }
}

