package com.example.appblock

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ResolveInfo
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Button
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.appblock.data.AppRepository
import com.example.appblock.data.BlockPreferences
import com.example.appblock.domain.FocusSessionManager
import com.example.appblock.domain.SessionActionResult
import com.example.appblock.guard.UninstallDetectionEngine
import com.example.appblock.guard.UninstallGuardController
import com.example.appblock.model.FocusSession
import com.example.appblock.model.InstalledApp
import com.example.appblock.model.SessionStatus
import com.example.appblock.receiver.BlockExpirationReceiver
import com.example.appblock.receiver.BootReceiver
import com.example.appblock.timer.TimerManager
import com.example.appblock.ui.BlockScreenContent
import com.example.appblock.ui.BlockUiState
import com.example.appblock.ui.BlockViewModel
import com.example.appblock.ui.CompleteSetupScreen
import com.example.appblock.ui.SelectAppsScreen
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h915dp", sdk = [34])
class SessionIntegrityAndUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var preferences: BlockPreferences
    private lateinit var sessionManager: FocusSessionManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        preferences = BlockPreferences(context)
        preferences.clearLock()
        preferences.saveSelectedPackages(emptySet())
        sessionManager = FocusSessionManager(context, preferences)

        installTestPackage("com.instagram.android", "Instagram", flags = 0)
        installTestPackage("com.google.android.youtube", "YouTube", flags = ApplicationInfo.FLAG_SYSTEM)
        installTestPackage("com.zeta.reader", "Alpha Reader", flags = 0)
        installTestPackage("com.alpha.notes", "Zeta Notes", flags = 0)
        installTestPackage("com.android.camera2", "Camera", flags = ApplicationInfo.FLAG_SYSTEM)
        installTestPackage("com.example.launcher", "Custom Launcher", flags = 0, isLauncher = true)
    }

    private fun installTestPackage(
        pkg: String,
        label: String,
        flags: Int,
        isLauncher: Boolean = false
    ) {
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

        if (isLauncher) {
            val activityInfo = ActivityInfo().apply {
                packageName = pkg
                name = "$pkg.HomeActivity"
                applicationInfo = appInfo
            }
            val resolveInfo = ResolveInfo().apply {
                this.activityInfo = activityInfo
            }
            val homeFilter = IntentFilter(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                addCategory(Intent.CATEGORY_DEFAULT)
            }
            shadowPm.addActivityIfNotPresent(android.content.ComponentName(pkg, activityInfo.name))
            shadowPm.addIntentFilterForActivity(android.content.ComponentName(pkg, activityInfo.name), homeFilter)
            @Suppress("DEPRECATION")
            shadowPm.addResolveInfoForIntent(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                resolveInfo
            )
        }
    }

    @Test
    fun expirationReceiver_matchingActiveExpiredAlarm_completesAndEmitsEvent() = runBlocking {
        val now = System.currentTimeMillis()
        val session = FocusSession(
            sessionId = "session-1",
            status = SessionStatus.ACTIVE,
            blockedPackages = setOf("com.instagram.android"),
            primaryAppLabel = "Instagram",
            startTimeMillis = now - 60_000L,
            endTimeMillis = now - 1_000L,
            totalDurationSeconds = 60L,
            strictMode = true
        )
        preferences.saveSession(session)

        val eventDeferred = async {
            withTimeoutOrNull(1_000L) {
                BlockExpirationReceiver.expirationEvents.first()
            }
        }
        // Let collector subscribe before broadcasting
        kotlinx.coroutines.yield()

        val intent = Intent(context, BlockExpirationReceiver::class.java).apply {
            action = TimerManager.ACTION_EXPIRE_BLOCK
            putExtra(TimerManager.EXTRA_PACKAGE_NAME, "com.instagram.android")
            putExtra(TimerManager.EXTRA_APP_NAME, "Instagram")
            putExtra(TimerManager.EXTRA_EXPIRATION_TIME_MS, session.endTimeMillis)
            putExtra(TimerManager.EXTRA_SESSION_ID, session.sessionId)
        }
        BlockExpirationReceiver().onReceive(context, intent)

        assertEquals(SessionStatus.COMPLETED, preferences.loadSession().status)
        assertEquals("com.instagram.android", eventDeferred.await())
    }

    @Test
    fun expirationReceiver_staleAlarmFromReplacedSession_doesNotCompleteNewSession() = runBlocking {
        val now = System.currentTimeMillis()
        val oldEnd = now - 1_000L
        val res1 = sessionManager.startSession(setOf("com.instagram.android"), 60L, strictMode = false, primaryAppName = "Instagram")
        assertTrue(res1 is SessionActionResult.Success)
        val session1 = sessionManager.getCurrentSession()

        // Replace non-strict session with a new session
        val res2 = sessionManager.startSession(setOf("com.google.android.youtube"), 300L, strictMode = true, primaryAppName = "YouTube")
        assertTrue(res2 is SessionActionResult.Success)
        val session2 = sessionManager.getCurrentSession()
        assertNotEquals(session1.sessionId, session2.sessionId)

        val eventDeferred = async {
            withTimeoutOrNull(250L) {
                BlockExpirationReceiver.expirationEvents.first()
            }
        }
        kotlinx.coroutines.yield()

        // Stale alarm from session 1 fires late
        val staleIntent = Intent(context, BlockExpirationReceiver::class.java).apply {
            action = TimerManager.ACTION_EXPIRE_BLOCK
            putExtra(TimerManager.EXTRA_PACKAGE_NAME, "com.instagram.android")
            putExtra(TimerManager.EXTRA_EXPIRATION_TIME_MS, session1.endTimeMillis)
            putExtra(TimerManager.EXTRA_SESSION_ID, session1.sessionId)
        }
        BlockExpirationReceiver().onReceive(context, staleIntent)

        val loaded = preferences.loadSession()
        assertEquals(SessionStatus.ACTIVE, loaded.status)
        assertEquals(session2.sessionId, loaded.sessionId)
        assertNull(eventDeferred.await())
    }

    @Test
    fun expirationReceiver_earlyAlarmBeforeEndTime_doesNotComplete() = runBlocking {
        val now = System.currentTimeMillis()
        val session = FocusSession(
            sessionId = "session-early",
            status = SessionStatus.ACTIVE,
            blockedPackages = setOf("com.instagram.android"),
            startTimeMillis = now,
            endTimeMillis = now + 60_000L,
            totalDurationSeconds = 60L
        )
        preferences.saveSession(session)

        val earlyIntent = Intent(context, BlockExpirationReceiver::class.java).apply {
            action = TimerManager.ACTION_EXPIRE_BLOCK
            putExtra(TimerManager.EXTRA_EXPIRATION_TIME_MS, session.endTimeMillis)
            putExtra(TimerManager.EXTRA_SESSION_ID, session.sessionId)
        }
        BlockExpirationReceiver().onReceive(context, earlyIntent)

        assertEquals(SessionStatus.ACTIVE, preferences.loadSession().status)
    }

    @Test
    fun expirationReceiver_duplicateAlarmAfterCompletion_doesNotEmitAgain() = runBlocking {
        val now = System.currentTimeMillis()
        val session = FocusSession(
            sessionId = "session-dup",
            status = SessionStatus.COMPLETED,
            blockedPackages = setOf("com.instagram.android"),
            startTimeMillis = now - 60_000L,
            endTimeMillis = now - 1_000L,
            totalDurationSeconds = 60L
        )
        preferences.saveSession(session)

        val eventDeferred = async {
            withTimeoutOrNull(250L) {
                BlockExpirationReceiver.expirationEvents.first()
            }
        }
        kotlinx.coroutines.yield()

        val intent = Intent(context, BlockExpirationReceiver::class.java).apply {
            action = TimerManager.ACTION_EXPIRE_BLOCK
            putExtra(TimerManager.EXTRA_EXPIRATION_TIME_MS, session.endTimeMillis)
            putExtra(TimerManager.EXTRA_SESSION_ID, session.sessionId)
        }
        BlockExpirationReceiver().onReceive(context, intent)

        assertEquals(SessionStatus.COMPLETED, preferences.loadSession().status)
        assertNull(eventDeferred.await())
    }

    @Test
    fun expirationReceiver_cancelledSessionAlarm_ignored() {
        sessionManager.startSession(setOf("com.instagram.android"), 60L, strictMode = false)
        val started = sessionManager.getCurrentSession()
        sessionManager.cancelSession()

        val intent = Intent(context, BlockExpirationReceiver::class.java).apply {
            action = TimerManager.ACTION_EXPIRE_BLOCK
            putExtra(TimerManager.EXTRA_EXPIRATION_TIME_MS, started.endTimeMillis)
            putExtra(TimerManager.EXTRA_SESSION_ID, started.sessionId)
        }
        BlockExpirationReceiver().onReceive(context, intent)

        assertEquals(SessionStatus.IDLE, preferences.loadSession().status)
    }

    @Test
    fun expirationReceiver_missingIdentityOrWrongAction_ignored() {
        val now = System.currentTimeMillis()
        val session = FocusSession(
            sessionId = "session-id-present",
            status = SessionStatus.ACTIVE,
            blockedPackages = setOf("com.instagram.android"),
            startTimeMillis = now - 60_000L,
            endTimeMillis = now - 1_000L,
            totalDurationSeconds = 60L
        )
        preferences.saveSession(session)

        // Wrong action
        val wrongAction = Intent(context, BlockExpirationReceiver::class.java).apply {
            action = "com.example.WRONG_ACTION"
            putExtra(TimerManager.EXTRA_EXPIRATION_TIME_MS, session.endTimeMillis)
            putExtra(TimerManager.EXTRA_SESSION_ID, session.sessionId)
        }
        BlockExpirationReceiver().onReceive(context, wrongAction)
        assertEquals(SessionStatus.ACTIVE, preferences.loadSession().status)

        // Missing sessionId (e.g. legacy/unidentified intent against a session with sessionId)
        val missingSessionId = Intent(context, BlockExpirationReceiver::class.java).apply {
            action = TimerManager.ACTION_EXPIRE_BLOCK
            putExtra(TimerManager.EXTRA_EXPIRATION_TIME_MS, session.endTimeMillis)
        }
        BlockExpirationReceiver().onReceive(context, missingSessionId)
        assertEquals(SessionStatus.ACTIVE, preferences.loadSession().status)

        // Missing expiration time
        val missingEndTime = Intent(context, BlockExpirationReceiver::class.java).apply {
            action = TimerManager.ACTION_EXPIRE_BLOCK
            putExtra(TimerManager.EXTRA_SESSION_ID, session.sessionId)
        }
        BlockExpirationReceiver().onReceive(context, missingEndTime)
        assertEquals(SessionStatus.ACTIVE, preferences.loadSession().status)
    }

    @Test
    fun expirationReceiver_legacyPreSessionIdMigration_requiresExactEndTimeMatch() {
        val now = System.currentTimeMillis()
        val legacySession = FocusSession(
            sessionId = "",
            status = SessionStatus.ACTIVE,
            blockedPackages = setOf("com.instagram.android"),
            startTimeMillis = now - 60_000L,
            endTimeMillis = now - 1_000L,
            totalDurationSeconds = 60L
        )
        preferences.saveSession(legacySession)

        // Intent missing expiration time must NOT complete even a legacy session
        val emptyIntent = Intent(context, BlockExpirationReceiver::class.java).apply {
            action = TimerManager.ACTION_EXPIRE_BLOCK
        }
        BlockExpirationReceiver().onReceive(context, emptyIntent)
        assertEquals(SessionStatus.ACTIVE, preferences.loadSession().status)

        // Legacy alarm with matching endTimeMillis and no sessionId completes safely
        val matchingLegacyIntent = Intent(context, BlockExpirationReceiver::class.java).apply {
            action = TimerManager.ACTION_EXPIRE_BLOCK
            putExtra(TimerManager.EXTRA_EXPIRATION_TIME_MS, legacySession.endTimeMillis)
        }
        BlockExpirationReceiver().onReceive(context, matchingLegacyIntent)
        assertEquals(SessionStatus.COMPLETED, preferences.loadSession().status)
    }

    @Test
    fun bootReceiver_reschedulesActiveSessionWithSessionIdAndClockReconcilesDelayedAlarm() {
        val now = System.currentTimeMillis()
        val activeSession = FocusSession(
            sessionId = "boot-session-1",
            status = SessionStatus.ACTIVE,
            blockedPackages = setOf("com.instagram.android"),
            primaryAppLabel = "Instagram",
            startTimeMillis = now,
            endTimeMillis = now + 120_000L,
            totalDurationSeconds = 120L
        )
        preferences.saveSession(activeSession)

        BootReceiver().onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))
        val am = context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
        val scheduled = shadowOf(am).nextScheduledAlarm
        val pendingIntent = scheduled?.operation
        val shadowPi = shadowOf(pendingIntent)
        assertEquals("boot-session-1", shadowPi.savedIntent.getStringExtra(TimerManager.EXTRA_SESSION_ID))
        assertEquals(activeSession.endTimeMillis, shadowPi.savedIntent.getLongExtra(TimerManager.EXTRA_EXPIRATION_TIME_MS, 0L))

        // Simulate delayed alarm where endTime has passed without receiver firing
        val delayedSession = activeSession.copy(endTimeMillis = now - 500L)
        preferences.saveSession(delayedSession)
        val reconciled = sessionManager.reconcileSessionState()
        assertEquals(SessionStatus.COMPLETED, reconciled.status)
    }

    @Test
    fun blockScreenContent_transitionsToSessionCompleteOnAlarmAndReconciliation() {
        val now = System.currentTimeMillis()
        val activeSession = FocusSession(
            sessionId = "ui-session-1",
            status = SessionStatus.ACTIVE,
            blockedPackages = setOf("com.instagram.android"),
            primaryAppLabel = "Instagram",
            startTimeMillis = now - 59_000L,
            endTimeMillis = now + 5_000L,
            totalDurationSeconds = 60L,
            strictMode = true
        )
        preferences.saveSession(activeSession)

        composeTestRule.setContent {
            MyApplicationTheme {
                BlockScreenContent(
                    blockedAppName = "Instagram",
                    blockedPackage = "com.instagram.android",
                    blockedAppIcon = null,
                    sessionManager = sessionManager,
                    onGoHome = {}
                )
            }
        }

        composeTestRule.onNodeWithText("App Blocked").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("FOCUS TIME REMAINING").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Strict Mode: Locked until timer ends").performScrollTo().assertIsDisplayed()

        // Simulate session completion via alarm receiver while screen is open
        val exactEnd = System.currentTimeMillis() - 100L
        preferences.saveSession(activeSession.copy(endTimeMillis = exactEnd))
        val expireIntent = Intent(context, BlockExpirationReceiver::class.java).apply {
            action = TimerManager.ACTION_EXPIRE_BLOCK
            putExtra(TimerManager.EXTRA_PACKAGE_NAME, "com.instagram.android")
            putExtra(TimerManager.EXTRA_EXPIRATION_TIME_MS, exactEnd)
            putExtra(TimerManager.EXTRA_SESSION_ID, activeSession.sessionId)
        }
        BlockExpirationReceiver().onReceive(context, expireIntent)

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Session Complete").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("SESSION COMPLETE").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("00:00").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Unlocked — Ready to use").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun blockScreenContent_transitionsToSessionCompleteViaClockReconciliationWithoutAlarm() {
        val now = System.currentTimeMillis()
        val activeSession = FocusSession(
            sessionId = "ui-clock-session",
            status = SessionStatus.ACTIVE,
            blockedPackages = setOf("com.instagram.android"),
            primaryAppLabel = "Instagram",
            startTimeMillis = now - 59_000L,
            endTimeMillis = now + 5_000L,
            totalDurationSeconds = 60L,
            strictMode = true
        )
        preferences.saveSession(activeSession)

        composeTestRule.setContent {
            MyApplicationTheme {
                BlockScreenContent(
                    blockedAppName = "Instagram",
                    blockedPackage = "com.instagram.android",
                    blockedAppIcon = null,
                    sessionManager = sessionManager,
                    onGoHome = {}
                )
            }
        }

        composeTestRule.onNodeWithText("App Blocked").performScrollTo().assertIsDisplayed()

        // Simulate wall-clock endTime passing without alarm receiver firing
        preferences.saveSession(activeSession.copy(endTimeMillis = System.currentTimeMillis() - 100L))
        composeTestRule.mainClock.advanceTimeBy(1_100L)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Session Complete").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("SESSION COMPLETE").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("00:00").performScrollTo().assertIsDisplayed()
    }

    // -------------------------------------------------------------
    // Phase 3: Unified App Eligibility & Primary App Consistency
    // -------------------------------------------------------------

    @Test
    fun startSession_rejectsSelfLauncherCriticalIneligibleMissingAndMixedPackages() {
        // Self
        val selfRes = sessionManager.startSession(setOf(context.packageName), 60L, false)
        assertTrue(selfRes is SessionActionResult.Rejected)

        // Default launcher
        val launcherRes = sessionManager.startSession(setOf("com.example.launcher"), 60L, false)
        assertTrue(launcherRes is SessionActionResult.Rejected)

        // Critical system package
        val criticalRes = sessionManager.startSession(setOf("com.android.settings"), 60L, false)
        assertTrue(criticalRes is SessionActionResult.Rejected)

        // Ineligible non-updated non-common system package
        val ineligibleRes = sessionManager.startSession(setOf("com.android.camera2"), 60L, false)
        assertTrue(ineligibleRes is SessionActionResult.Rejected)

        // Missing/uninstalled package
        val missingRes = sessionManager.startSession(setOf("com.missing.deleted.app"), 60L, false)
        assertTrue(missingRes is SessionActionResult.Rejected)

        // Mixed valid + invalid must reject cleanly (never silently start partial session)
        val mixedRes = sessionManager.startSession(
            setOf("com.instagram.android", "com.android.camera2"),
            60L,
            false
        )
        assertTrue(mixedRes is SessionActionResult.Rejected)
        assertEquals(SessionStatus.IDLE, preferences.loadSession().status)

        // Valid packages succeed
        val validRes = sessionManager.startSession(setOf("com.instagram.android"), 60L, false)
        assertTrue(validRes is SessionActionResult.Success)
    }

    @Test
    fun viewModel_revalidatesSavedDraftsOnLauncherChangeAndRejectsIneligibleSelection() {
        // Pretend "com.example.launcher" and "com.missing.app" and "com.instagram.android" were in draft
        preferences.saveSelectedPackages(
            setOf("com.instagram.android", "com.example.launcher", "com.missing.app", "com.android.camera2")
        )
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val repo = AppRepository(app, preferences)
        val vm = BlockViewModel(app, sessionManager, repo, preferences)

        // Invalid packages were pruned with explicit explanation
        assertEquals(setOf("com.instagram.android"), vm.uiState.value.selectedPackages)
        assertNotNull(vm.uiState.value.errorMessage)
        assertTrue(vm.uiState.value.errorMessage!!.contains("Removed"))

        // Toggling an ineligible package ON is rejected with clear reason
        vm.togglePackageSelection("com.android.camera2")
        assertFalse(vm.uiState.value.selectedPackages.contains("com.android.camera2"))
        assertTrue(vm.uiState.value.errorMessage!!.contains("Protected system app"))

        // Toggling a missing package ON is rejected
        vm.togglePackageSelection("com.not.installed")
        assertFalse(vm.uiState.value.selectedPackages.contains("com.not.installed"))

        // Removing a valid package succeeds
        vm.togglePackageSelection("com.instagram.android")
        assertFalse(vm.uiState.value.selectedPackages.contains("com.instagram.android"))
    }

    @Test
    fun selectAppsScreen_disablesIneligibleAppsAndAllowsRemovingSavedInvalidSelection() {
        val eligibleApp = InstalledApp("com.instagram.android", "Instagram", isEligible = true)
        val ineligibleApp = InstalledApp("com.android.camera2", "Camera", isEligible = false)
        var toggledPkg: String? = null

        composeTestRule.setContent {
            MyApplicationTheme {
                SelectAppsScreen(
                    uiState = BlockUiState(
                        installedApps = listOf(eligibleApp, ineligibleApp),
                        filteredApps = listOf(eligibleApp, ineligibleApp),
                        selectedPackages = emptySet()
                    ),
                    onSearchChange = {},
                    onTogglePackage = { toggledPkg = it },
                    onClearSelection = {},
                    onConfigureSession = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Protected system app (not blockable)").assertIsDisplayed()
        composeTestRule.onNodeWithTag("app_checkbox_com.android.camera2").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("app_checkbox_com.instagram.android").performClick()
        assertEquals("com.instagram.android", toggledPkg)
    }

    @Test
    fun primaryPackageAndLabel_consistentAcrossPersistenceAlarmAndLegacyMismatch() {
        // "com.zeta.reader" has label "Alpha Reader" (alphabetically first by label)
        // "com.alpha.notes" has label "Zeta Notes"
        val res = sessionManager.startSession(
            packages = setOf("com.alpha.notes", "com.zeta.reader"),
            durationSeconds = 120L,
            strictMode = false
        )
        assertTrue(res is SessionActionResult.Success)

        val session = preferences.loadSession()
        assertEquals("com.zeta.reader", session.primaryPackage)
        assertEquals("Alpha Reader", session.primaryAppLabel)

        val lockState = preferences.getLockState()
        assertEquals("com.zeta.reader", lockState.targetPackage)
        assertEquals("Alpha Reader", lockState.targetAppName)

        // Verify alarm extras match exact same primary package & label
        val am = context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
        val alarmIntent = shadowOf(shadowOf(am).nextScheduledAlarm!!.operation).savedIntent
        assertEquals("com.zeta.reader", alarmIntent.getStringExtra(TimerManager.EXTRA_PACKAGE_NAME))
        assertEquals("Alpha Reader", alarmIntent.getStringExtra(TimerManager.EXTRA_APP_NAME))

        // Corrupt legacy target_package so it isn't in blocked_packages_set ->
        // loadSession must NOT pair the stale label with a different package
        context.getSharedPreferences("app_block_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString("target_package", "com.old.removed.pkg")
            .putString("target_app_name", "Old Mismatched Label")
            .commit()

        val recovered = preferences.loadSession()
        assertNotEquals("Old Mismatched Label", recovered.primaryAppLabel)
        assertTrue(recovered.blockedPackages.contains(recovered.primaryPackage))
        assertEquals(recovered.primaryPackage, recovered.primaryAppLabel)
    }

    // -------------------------------------------------------------
    // Phase 4: Uninstall Guard Layout
    // -------------------------------------------------------------

    @Test
    fun uninstallGuardOverlay_opaqueAndFooterButtonVisibleInDialogAndLargeFont() {
        val guard = UninstallGuardController(context).apply {
            permissionChecker = { true }
        }
        val session = FocusSession(
            sessionId = "guard-layout-session",
            status = SessionStatus.ACTIVE,
            blockedPackages = setOf("com.instagram.android"),
            strictMode = true,
            endTimeMillis = System.currentTimeMillis() + 180_000L
        )

        // 1. PackageInstaller dialog bounds (~513px tall) at normal and large font scale
        val dialogBounds = Rect(28, 943, 1052, 1456)
        val overlayView = guard.buildProtectionOverlayView(session, dialogBounds)

        val bg = overlayView.background as? ColorDrawable
        assertNotNull("Overlay background must be opaque ColorDrawable", bg)
        assertEquals("Background alpha must be 255 (fully opaque)", 255, bg!!.alpha)

        val widthSpec = View.MeasureSpec.makeMeasureSpec(dialogBounds.width(), View.MeasureSpec.EXACTLY)
        val heightSpec = View.MeasureSpec.makeMeasureSpec(dialogBounds.height(), View.MeasureSpec.EXACTLY)
        overlayView.measure(widthSpec, heightSpec)
        overlayView.layout(0, 0, dialogBounds.width(), dialogBounds.height())

        val button = overlayView.findViewWithTag<Button>("uninstall_guard_return_home_button")
        assertNotNull("Return to Home Screen button must exist", button)
        assertEquals(View.VISIBLE, button.visibility)
        assertTrue("Button must have positive laid-out height", button.height > 0)

        // Verify button bottom relative to overlay root is strictly within dialog height
        val footer = button.parent as View
        assertTrue(
            "Pinned footer bottom (${footer.bottom}) must fit within dialog height (${dialogBounds.height()})",
            footer.bottom <= dialogBounds.height()
        )

        // 2. Ultra-compact dialog (~360px tall)
        val compactBounds = Rect(40, 1000, 1040, 1360)
        val compactView = guard.buildProtectionOverlayView(session, compactBounds)
        compactView.measure(
            View.MeasureSpec.makeMeasureSpec(compactBounds.width(), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(compactBounds.height(), View.MeasureSpec.EXACTLY)
        )
        compactView.layout(0, 0, compactBounds.width(), compactBounds.height())
        val compactButton = compactView.findViewWithTag<Button>("uninstall_guard_return_home_button")
        val compactFooter = compactButton.parent as View
        assertTrue(compactButton.height > 0)
        assertTrue(compactFooter.bottom <= compactBounds.height())

        // 3. Fullscreen and split-screen bounds preservation
        val fullBounds = Rect(0, 0, 1080, 2400)
        assertTrue(guard.showProtectionOverlay(101, fullBounds, session))
        assertEquals(fullBounds, guard.currentProtectedBounds)

        val splitBounds = Rect(0, 1200, 1080, 2400)
        assertTrue(guard.showProtectionOverlay(102, splitBounds, session))
        assertEquals(splitBounds, guard.currentProtectedBounds)
        guard.hideProtectionOverlay()
    }

    // -------------------------------------------------------------
    // Phase 5: Bounded App Info Detection & Non-Interference
    // -------------------------------------------------------------

    @Test
    fun appInfoDetection_api36ComposeHeaderAndEntityId_matchesZuneshaOnly() {
        val engine = UninstallDetectionEngine("com.example.appblock", "Zunesha")

        // 1. API 36 Compose Settings "App info" with "Zunesha" header TextView
        val zuneshaAppInfo = buildSettingsWindow(
            title = "App info",
            children = listOf(
                node(text = "Zunesha"),
                node(text = "Archive"),
                node(text = "Uninstall"),
                node(text = "Force stop")
            )
        )
        assertTrue(engine.evaluateWindow(zuneshaAppInfo).isZuneshaUninstallFlow)

        // 2. API 36 Settings "App info" for Chrome -> must NOT trigger
        val chromeAppInfo = buildSettingsWindow(
            title = "App info",
            children = listOf(
                node(text = "Chrome"),
                node(text = "Archive"),
                node(text = "Disable"),
                node(text = "Force stop")
            )
        )
        assertFalse(engine.evaluateWindow(chromeAppInfo).isZuneshaUninstallFlow)

        // 3. Legacy entity_header_title viewId match for Zunesha vs unrelated app
        val legacyZunesha = buildSettingsWindow(
            title = "App info",
            children = listOf(
                node(text = "App info"),
                node(text = "Zunesha", viewId = "com.android.settings:id/entity_header_title")
            )
        )
        assertTrue(engine.evaluateWindow(legacyZunesha).isZuneshaUninstallFlow)

        val legacyOther = buildSettingsWindow(
            title = "App info",
            children = listOf(
                node(text = "Zunesha"), // even if other text says Zunesha, explicit entity_header_title belongs to YouTube
                node(text = "YouTube", viewId = "com.android.settings:id/entity_header_title")
            )
        )
        assertFalse(engine.evaluateWindow(legacyOther).isZuneshaUninstallFlow)

        // 4. "All apps" list containing Zunesha must NOT trigger
        val allAppsList = buildSettingsWindow(
            title = "All apps",
            children = listOf(
                node(text = "Zunesha"),
                node(text = "22.61 MB")
            )
        )
        assertFalse(engine.evaluateWindow(allAppsList).isZuneshaUninstallFlow)

        // 5. General Settings ("Network & internet") must NOT trigger
        val wifiSettings = buildSettingsWindow(
            title = "Network & internet",
            children = listOf(node(text = "Zunesha"))
        )
        assertFalse(engine.evaluateWindow(wifiSettings).isZuneshaUninstallFlow)

        // 6. Localized French App Info title ("Infos sur l'appli")
        val frenchAppInfo = buildSettingsWindow(
            title = "Infos sur l'appli",
            children = listOf(node(text = "Zunesha"), node(text = "Désinstaller"))
        )
        assertTrue(engine.evaluateWindow(frenchAppInfo).isZuneshaUninstallFlow)

        // 7. Password or EditText node inside App info must NEVER be matched
        val passwordNodeWindow = buildSettingsWindow(
            title = "App info",
            children = listOf(
                node(text = "Zunesha", isPassword = true),
                node(text = "Zunesha", isEditable = true, className = "android.widget.EditText")
            )
        )
        assertFalse(engine.evaluateWindow(passwordNodeWindow).isZuneshaUninstallFlow)

        // 8. Real API 36 SpaActivity Compose nesting: ScrollView with 11 rows pushes header past BFS-20
        val nestedApi36Zunesha = buildNestedSpaAppInfoWindow("Zunesha")
        assertTrue(engine.evaluateWindow(nestedApi36Zunesha).isZuneshaUninstallFlow)

        val nestedApi36Chrome = buildNestedSpaAppInfoWindow("Chrome")
        assertFalse(engine.evaluateWindow(nestedApi36Chrome).isZuneshaUninstallFlow)
    }

    @Test
    fun uninstallGuard_ignoresOwnAccessibilityOverlayWithBlankPackageDuringTransition() {
        val engine = UninstallDetectionEngine("com.example.appblock", "Zunesha")

        // Regression test: when Zunesha's own TYPE_ACCESSIBILITY_OVERLAY transitions/tears down,
        // root.packageName can transiently become null while title remains "Zunesha_UninstallGuard_Overlay".
        assertFalse(engine.isUninstallAttemptForTarget("", UninstallGuardController.OVERLAY_WINDOW_TITLE))
        assertFalse(engine.isUninstallAttemptForTarget("", "${UninstallGuardController.BLOCK_OVERLAY_TITLE_PREFIX}com.android.chrome"))

        @Suppress("DEPRECATION")
        val rootNullPkg = AccessibilityNodeInfo.obtain().apply {
            packageName = null
            className = "android.widget.LinearLayout"
        }
        @Suppress("DEPRECATION")
        val ownOverlayWindow = AccessibilityWindowInfo.obtain()
        shadowOf(ownOverlayWindow).apply {
            setType(AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY)
            setTitle(UninstallGuardController.OVERLAY_WINDOW_TITLE)
            setBoundsInScreen(Rect(28, 976, 1052, 1489))
            setRoot(rootNullPkg)
        }
        assertFalse(engine.evaluateWindow(ownOverlayWindow).isZuneshaUninstallFlow)

        // End-to-end controller check: transition from UninstallerActivity to Home with overlay tearing down
        val guard = UninstallGuardController(context).apply {
            permissionChecker = { true }
        }
        val activeStrict = FocusSession(
            sessionId = "s-guard-loop",
            status = SessionStatus.ACTIVE,
            blockedPackages = setOf("com.android.chrome"),
            strictMode = true,
            endTimeMillis = System.currentTimeMillis() + 60_000L
        )
        assertTrue(guard.showProtectionOverlay(147, Rect(28, 976, 1052, 1489), activeStrict))
        assertTrue(guard.isGuardOverlayShowing)

        // Only own overlay (with null pkg) + Launcher remain visible after ACTION_HOME -> must hide, not loop!
        @Suppress("DEPRECATION")
        val homeRoot = AccessibilityNodeInfo.obtain().apply {
            packageName = "com.google.android.apps.nexuslauncher"
            className = "android.widget.FrameLayout"
        }
        @Suppress("DEPRECATION")
        val homeWindow = AccessibilityWindowInfo.obtain()
        shadowOf(homeWindow).apply {
            setType(AccessibilityWindowInfo.TYPE_APPLICATION)
            setTitle("Home")
            setBoundsInScreen(Rect(0, 0, 1080, 2400))
            setRoot(homeRoot)
        }

        val intercepted = guard.reconcileWindows(listOf(ownOverlayWindow, homeWindow), activeStrict)
        assertFalse(intercepted)
        assertFalse(guard.isGuardOverlayShowing)
    }

    private fun buildNestedSpaAppInfoWindow(appLabel: String): AccessibilityWindowInfo {
        fun wrap(className: String, vararg children: AccessibilityNodeInfo): AccessibilityNodeInfo {
            @Suppress("DEPRECATION")
            return AccessibilityNodeInfo.obtain().apply {
                packageName = "com.android.settings"
                this.className = className
                val sh = shadowOf(this)
                children.forEach { sh.addChild(it) }
            }
        }

        val headerCard = wrap("android.view.View", node(text = appLabel))
        val siblingRows = listOf("Archive", "Uninstall", "Force stop", "Notifications", "Permissions", "Storage", "Data", "Screen time", "Battery", "Defaults")
            .map { label -> wrap("android.view.View", node(text = label)) }
        val scrollView = wrap("android.widget.ScrollView", *(listOf(headerCard) + siblingRows).toTypedArray())
        val topBar = wrap(
            "android.view.View",
            wrap("android.view.View"),
            wrap("android.view.View"),
            wrap("android.view.View"),
            node(text = "App info")
        )
        val root = wrap(
            "android.widget.LinearLayout",
            wrap(
                "android.widget.FrameLayout",
                wrap(
                    "androidx.compose.ui.platform.ComposeView",
                    wrap("android.view.View", wrap("android.view.View", scrollView, topBar))
                )
            )
        )

        @Suppress("DEPRECATION")
        val window = AccessibilityWindowInfo.obtain()
        shadowOf(window).apply {
            setType(AccessibilityWindowInfo.TYPE_APPLICATION)
            setTitle("App info")
            setBoundsInScreen(Rect(0, 0, 1080, 2400))
            setRoot(root)
        }
        return window
    }

    private fun node(
        text: String? = null,
        viewId: String? = null,
        isPassword: Boolean = false,
        isEditable: Boolean = false,
        className: String = "android.widget.TextView"
    ): AccessibilityNodeInfo {
        @Suppress("DEPRECATION")
        return AccessibilityNodeInfo.obtain().apply {
            packageName = "com.android.settings"
            this.className = className
            this.text = text
            this.viewIdResourceName = viewId
            this.isPassword = isPassword
            this.isEditable = isEditable
        }
    }

    private fun buildSettingsWindow(
        title: String,
        children: List<AccessibilityNodeInfo>
    ): AccessibilityWindowInfo {
        @Suppress("DEPRECATION")
        val root = AccessibilityNodeInfo.obtain().apply {
            packageName = "com.android.settings"
            className = "android.widget.FrameLayout"
        }
        val shadowRoot = shadowOf(root)
        children.forEach { child -> shadowRoot.addChild(child) }

        @Suppress("DEPRECATION")
        val window = AccessibilityWindowInfo.obtain()
        val shadowWin = shadowOf(window)
        shadowWin.setType(AccessibilityWindowInfo.TYPE_APPLICATION)
        shadowWin.setTitle(title)
        shadowWin.setBoundsInScreen(Rect(0, 0, 1080, 2400))
        shadowWin.setRoot(root)
        return window
    }

    // -------------------------------------------------------------
    // Phase 6: Setup Readiness Combinations & Backup Exclusion XML
    // -------------------------------------------------------------

    @Test
    fun setupReadiness_allPermissionCombinationsAndBatterySeparation() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val repo = AppRepository(app, preferences)
        preferences.setInitialSetupCompleted(false)
        preferences.setBatteryProtectionReviewed(true)

        val vm = BlockViewModel(app, sessionManager, repo, preferences)

        // Helper to evaluate every combination of (accessibility, overlay, batteryExempt)
        val cases = listOf(
            Triple(false, false, 0) to false,
            Triple(true, false, 1) to false,
            Triple(false, true, 1) to false,
            Triple(true, true, 2) to true
        )

        for ((inputs, expectedReady) in cases) {
            val (access, overlay, expectedCount) = inputs
            vm.accessibilityChecker = { access }
            vm.overlayChecker = { overlay }
            vm.batteryExemptionChecker = { false }
            vm.refreshState()

            val state = vm.uiState.value
            assertEquals(2, state.totalRequiredProtections)
            assertEquals("Count mismatch for access=$access overlay=$overlay", expectedCount, state.requiredProtectionsCompleted)
            assertEquals("Readiness mismatch for access=$access overlay=$overlay", expectedReady, state.isSetupReady)
            assertTrue("Reviewed flag must remain tracked separately", state.isBatterySettingsReviewed)
            assertFalse("Actual OS battery exemption must remain false", state.isBatteryOptimizationIgnored)
        }

        // Actual battery exemption flips to true independently on resume without changing required count
        vm.accessibilityChecker = { false }
        vm.overlayChecker = { true }
        vm.batteryExemptionChecker = { true }
        vm.refreshState()
        assertEquals(1, vm.uiState.value.requiredProtectionsCompleted)
        assertFalse(vm.uiState.value.isSetupReady)
        assertTrue(vm.uiState.value.isBatteryOptimizationIgnored)
    }

    @Test
    fun completeSetupScreen_displaysAccurateCountsAndBatteryStates() {
        composeTestRule.setContent {
            MyApplicationTheme {
                CompleteSetupScreen(
                    uiState = BlockUiState(
                        isAccessibilityEnabled = false,
                        isOverlayPermissionGranted = true,
                        isBatteryOptimizationIgnored = false,
                        isBatterySettingsReviewed = true,
                        requiredProtectionsCompleted = 1,
                        totalRequiredProtections = 2,
                        isSetupReady = false
                    ),
                    onCompleteSetup = {},
                    onOpenAccessibility = {},
                    onOpenOverlay = {},
                    onConfigureBattery = {}
                )
            }
        }

        composeTestRule.onNodeWithText("1 of 2 required protections enabled").assertIsDisplayed()
        composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("Settings opened — exemption not active"))
        composeTestRule.onNodeWithText("Settings opened — exemption not active").assertIsDisplayed()
        composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText("Complete Setup (1/2 Enabled)"))
        composeTestRule.onNodeWithText("Complete Setup (1/2 Enabled)").assertIsDisplayed()
    }

    @Test
    fun backupAndDataExtractionRules_excludeAppBlockPrefs() {
        val backupParser = context.resources.getXml(com.example.R.xml.backup_rules)
        val backupExcludes = mutableListOf<String>()
        var event = backupParser.eventType
        while (event != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
            if (event == org.xmlpull.v1.XmlPullParser.START_TAG && backupParser.name == "exclude") {
                val domain = backupParser.getAttributeValue(null, "domain")
                val path = backupParser.getAttributeValue(null, "path")
                if (domain == "sharedpref" && path != null) backupExcludes.add(path)
            }
            event = backupParser.next()
        }
        assertTrue("backup_rules.xml must exclude app_block_prefs.xml", backupExcludes.contains("app_block_prefs.xml"))

        val extractParser = context.resources.getXml(com.example.R.xml.data_extraction_rules)
        var cloudExcluded = false
        var transferExcluded = false
        var currentSection: String? = null
        event = extractParser.eventType
        while (event != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
            if (event == org.xmlpull.v1.XmlPullParser.START_TAG) {
                when (extractParser.name) {
                    "cloud-backup", "device-transfer" -> currentSection = extractParser.name
                    "exclude" -> {
                        val domain = extractParser.getAttributeValue(null, "domain")
                        val path = extractParser.getAttributeValue(null, "path")
                        if (domain == "sharedpref" && path == "app_block_prefs.xml") {
                            if (currentSection == "cloud-backup") cloudExcluded = true
                            if (currentSection == "device-transfer") transferExcluded = true
                        }
                    }
                }
            } else if (event == org.xmlpull.v1.XmlPullParser.END_TAG &&
                (extractParser.name == "cloud-backup" || extractParser.name == "device-transfer")
            ) {
                currentSection = null
            }
            event = extractParser.next()
        }
        assertTrue("data_extraction_rules.xml must exclude app_block_prefs.xml from cloud-backup", cloudExcluded)
        assertTrue("data_extraction_rules.xml must exclude app_block_prefs.xml from device-transfer", transferExcluded)
    }

    @Test
    fun wakeLockPermission_declaredAndBlockOverlayControllerUsesAccessibilityOverlayWithoutFlickerLoop() {
        @Suppress("DEPRECATION")
        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            android.content.pm.PackageManager.GET_PERMISSIONS
        )
        val requested = pkgInfo.requestedPermissions?.toSet() ?: emptySet()
        assertTrue(
            "WAKE_LOCK permission must be declared to prevent SecurityException on OEM HOME intents",
            requested.contains(android.Manifest.permission.WAKE_LOCK)
        )

        val service = com.example.appblock.service.AppBlockAccessibilityService()
        val overlayController = com.example.appblock.overlay.BlockOverlayController(
            context = context,
            permissionChecker = { true },
            accessibilityService = service
        )
        val now = System.currentTimeMillis()
        val session = FocusSession(
            sessionId = "freeform-overlay-test",
            status = SessionStatus.ACTIVE,
            blockedPackages = setOf("com.instagram.android"),
            primaryPackage = "com.instagram.android",
            primaryAppLabel = "Instagram",
            startTimeMillis = now,
            endTimeMillis = now + 60_000L,
            totalDurationSeconds = 60L,
            strictMode = true
        )
        preferences.saveSession(session)

        val freeformBounds = Rect(136, 525, 945, 1875)
        assertTrue(overlayController.showOrUpdateOverlay("com.instagram.android", freeformBounds, session))
        assertTrue(overlayController.isShowing)
        assertEquals(
            android.view.WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            overlayController.currentOverlayType
        )

        var launchedCount = 0
        service.initForTesting(sessionManager, overlayController)
        service.customPackageName = "com.example.appblock"
        service.launchBlockActivityAction = { launchedCount++ }

        val blockedWin = mockWindow(AccessibilityWindowInfo.TYPE_APPLICATION, "com.instagram.android", freeformBounds)
        val companionWin = mockWindow(AccessibilityWindowInfo.TYPE_APPLICATION, "com.android.calculator2", Rect(0, 0, 1080, 2400))
        service.windowListProvider = { listOf(blockedWin, companionWin) }

        val detected = service.reconcileBlockedWindows()
        assertTrue(detected)
        assertTrue(overlayController.isShowing)
        assertEquals(
            "Multi-window/floating overlay alongside companion app must not repeatedly steal focus with BlockScreenActivity",
            0,
            launchedCount
        )

        var expiredCallbackFired = false
        overlayController.isSessionStillActive = { false }
        overlayController.onSessionExpired = { expiredCallbackFired = true }
        shadowOf(android.os.Looper.getMainLooper()).idleFor(
            1_100L,
            java.util.concurrent.TimeUnit.MILLISECONDS
        )
        assertFalse("Overlay must automatically hide once session becomes inactive", overlayController.isShowing)
        assertTrue("Expired callback should trigger reconciliation", expiredCallbackFired)
    }

    @Test
    @Config(qualifiers = "w436dp-h482dp", sdk = [34])
    fun blockScreenContent_pinnedGoHomeButtonVisibleInCompactSplitScreenHeight() {
        val now = System.currentTimeMillis()
        preferences.saveSession(
            FocusSession(
                sessionId = "split-compact-test",
                status = SessionStatus.ACTIVE,
                blockedPackages = setOf("com.instagram.android"),
                primaryPackage = "com.instagram.android",
                primaryAppLabel = "Instagram",
                startTimeMillis = now,
                endTimeMillis = now + 60_000L,
                totalDurationSeconds = 60L,
                strictMode = true
            )
        )

        composeTestRule.setContent {
            MyApplicationTheme {
                BlockScreenContent(
                    blockedAppName = "Instagram",
                    blockedPackage = "com.instagram.android",
                    blockedAppIcon = null,
                    sessionManager = sessionManager,
                    onGoHome = {}
                )
            }
        }

        // Verify button is immediately displayed without requiring scroll in 482dp split height
        composeTestRule.onNodeWithText("Go to Home Screen").assertIsDisplayed()
    }

    private fun mockWindow(type: Int, packageName: String, bounds: Rect): AccessibilityWindowInfo {
        @Suppress("DEPRECATION")
        val root = AccessibilityNodeInfo.obtain().apply {
            this.packageName = packageName
            className = "android.widget.FrameLayout"
        }
        @Suppress("DEPRECATION")
        val window = AccessibilityWindowInfo.obtain()
        shadowOf(window).apply {
            setType(type)
            setRoot(root)
            setBoundsInScreen(bounds)
        }
        return window
    }
}
