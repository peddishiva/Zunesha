package com.example.appblock.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import androidx.core.util.size
import com.example.BuildConfig
import com.example.appblock.data.AppRepository
import com.example.appblock.data.BlockPreferences
import com.example.appblock.data.ProtectedAppsPolicy
import com.example.appblock.domain.AppLimitsManager
import com.example.appblock.domain.FocusSessionManager
import com.example.appblock.domain.SessionActionResult
import com.example.appblock.guard.UninstallGuardController
import com.example.appblock.model.BlockReason
import com.example.appblock.model.DailyLimitEvaluation
import com.example.appblock.overlay.BlockOverlayController
import com.example.appblock.ui.BlockScreenActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class BlockedWindowTarget(
    val packageName: String,
    val bounds: Rect,
    val windowId: Int,
    val windowType: Int
)

/**
 * Android AccessibilityService responsible for foreground application detection
 * during user-configured Focus Sessions and Daily App Limits.
 *
 * Strictly privacy-bounded and minimal:
 * - Only subscribes to `TYPE_WINDOW_STATE_CHANGED` with `canRetrieveWindowContent="false"`.
 * - Never inspects window view hierarchies, text, passwords, messages, or notifications.
 * - Never intercepts Android Settings, Accessibility Settings, App Info, uninstall dialogs,
 *   or protected UPI/banking/payment/authentication/system packages.
 */
class AppBlockAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "AppBlockAccessService"
        const val EVENT_DEBOUNCE_MS = 500L
        internal const val LIMIT_RECHECK_INTERVAL_MS = 15_000L
    }

    private lateinit var sessionManager: FocusSessionManager
    private lateinit var internalOverlayController: BlockOverlayController
    private var preferences: BlockPreferences? = null
    private var appLimitsManager: AppLimitsManager? = null

    private var lastBlockedPackage: String? = null
    private var lastBlockTriggerTime: Long = 0L
    @Volatile
    private var lastForegroundPackage: String? = null

    internal var blockLaunchCount: Int = 0
        private set
    internal var lastEnforcedPackage: String? = null
        private set
    internal var windowListProvider: (() -> List<AccessibilityWindowInfo>?)? = null
    internal var customPackageName: String? = null
    internal var launchBlockActivityAction: ((String) -> Unit)? = null
    internal var launchLimitBlockActivityAction: ((DailyLimitEvaluation) -> Unit)? = null
    internal var testOverlayController: BlockOverlayController? = null
    internal var interactiveStateProvider: (() -> Boolean)? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowReconcileRunnable = Runnable {
        reconcileBlockedWindows()
        updateLimitPollingState()
    }
    private var serviceScope: CoroutineScope? = null
    private var limitPollingJob: Job? = null
    private var screenStateReceiverRegistered: Boolean = false

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> stopLimitPolling()
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> updateLimitPollingState()
            }
        }
    }

    val overlayController: BlockOverlayController?
        get() = testOverlayController ?: if (::internalOverlayController.isInitialized) internalOverlayController else null

    internal val isLimitPollingActive: Boolean
        get() = limitPollingJob?.isActive == true

    private val ownPackage: String
        get() = customPackageName ?: try { applicationContext.packageName } catch (_: Exception) { "com.example.appblock" }

    override fun onCreate() {
        super.onCreate()
        val prefs = BlockPreferences(applicationContext)
        preferences = prefs
        sessionManager = FocusSessionManager(applicationContext, prefs)
        appLimitsManager = AppLimitsManager(applicationContext, prefs)
        internalOverlayController = BlockOverlayController(
            context = this,
            accessibilityService = this
        ).apply {
            isSessionStillActive = { sessionManager.isBlockingActive() && !isBlockingPausedForNonStrict() }
            isProtectedAppInForeground = { isProtectedFinancialAppInForeground() }
            onSessionExpired = { reconcileBlockedWindows() }
            onEmergencyAccessRequested = { pkg ->
                val res = appLimitsManager?.grantEmergencyAccess(pkg)
                if (res is SessionActionResult.Success) {
                    hideOverlay()
                }
            }
        }
        if (BuildConfig.DEBUG) {
            Log.i(TAG, "AppBlockAccessibilityService created and initialized.")
        }
    }

    internal fun initForTesting(
        manager: FocusSessionManager,
        overlayCtrl: BlockOverlayController? = null,
        @Suppress("UNUSED_PARAMETER") guardCtrl: UninstallGuardController? = null,
        limitsMgr: AppLimitsManager? = null,
        prefs: BlockPreferences? = null,
        scope: CoroutineScope? = null
    ) {
        this.sessionManager = manager
        if (overlayCtrl != null) {
            this.testOverlayController = overlayCtrl
        }
        if (limitsMgr != null) {
            this.appLimitsManager = limitsMgr
        }
        if (prefs != null) {
            this.preferences = prefs
        }
        if (scope != null) {
            this.serviceScope = scope
        }
    }

    private fun isBlockingPaused(): Boolean {
        return try {
            preferences?.isBlockingPaused() == true
        } catch (_: Exception) {
            false
        }
    }

    private fun isBlockingPausedForNonStrict(): Boolean {
        val paused = isBlockingPaused()
        if (!paused) return false
        val session = sessionManager.getCurrentSession()
        return !(session.isBlockingActiveAt() && session.strictMode)
    }

    private fun isProtectedFinancialAppInForeground(): Boolean {
        val fg = lastForegroundPackage ?: return false
        return ProtectedAppsPolicy.isProtectedFinancialOrAuthPackage(fg)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val eventType = event.eventType
        if (eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            eventType != AccessibilityEvent.TYPE_WINDOWS_CHANGED
        ) {
            return
        }

        val eventPackage = event.packageName?.toString()?.takeIf { it.isNotBlank() }
        if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && eventPackage != null) {
            lastForegroundPackage = eventPackage
        }

        val ownPkg = ownPackage
        if (eventPackage != null && AppRepository.isNeverBlockablePackage(eventPackage, ownPkg)) {
            overlayController?.hideOverlay()
            return
        }

        val currentSession = sessionManager.reconcileSessionState()
        val strictSessionActive = currentSession.isBlockingActiveAt() && currentSession.strictMode
        val blockingPaused = isBlockingPaused() && !strictSessionActive
        if (blockingPaused) {
            overlayController?.hideOverlay()
            return
        }

        val sessionActive = currentSession.isActive
        val configuredLimits = try {
            appLimitsManager?.getAllLimits().orEmpty()
        } catch (_: Exception) {
            emptyList()
        }
        val hasLimitsConfigured = configuredLimits.isNotEmpty()

        if (!sessionActive && !hasLimitsConfigured) {
            overlayController?.hideOverlay()
            return
        }

        val isEventTargetRelevant = eventPackage != null && (
            currentSession.isPackageBlocked(eventPackage) ||
                configuredLimits.any { it.packageName == eventPackage }
            )
        val overlayCurrentlyShowing = overlayController?.isShowing == true

        // Skip interactive window inspection completely for unrelated foreground apps
        // when no blocking overlay is currently showing.
        if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            eventPackage != null &&
            !isEventTargetRelevant &&
            !overlayCurrentlyShowing
        ) {
            return
        }

        if (BuildConfig.DEBUG && sessionActive && currentSession.strictMode && isEventTargetRelevant) {
            Log.d(
                TAG,
                "DEBUG_FLOW: onAccessibilityEvent type=$eventType, eventPkg=$eventPackage, eventWindowId=${event.windowId}"
            )
        }

        val handledByWindows = reconcileBlockedWindows()

        if (!handledByWindows && eventPackage != null && eventPackage != ownPkg) {
            if (currentSession.isPackageBlocked(eventPackage)) {
                enforceBlockActivity(eventPackage)
            } else if (hasLimitsConfigured && configuredLimits.any { it.packageName == eventPackage }) {
                evaluateAndEnforceDailyLimitForEvent(eventPackage)
            }
        }
    }

    private fun evaluateAndEnforceDailyLimitForEvent(eventPackage: String) {
        val manager = appLimitsManager ?: return
        val scope = serviceScope
        if (scope != null) {
            scope.launch {
                val limitEval = withContext(Dispatchers.IO) {
                    manager.evaluatePackage(eventPackage)
                } ?: return@launch
                withContext(Dispatchers.IO) {
                    manager.checkAndNotifyReminder(limitEval)
                }
                if (limitEval.shouldBlockNow &&
                    lastForegroundPackage == eventPackage &&
                    !isBlockingPausedForNonStrict() &&
                    !AppRepository.isNeverBlockablePackage(eventPackage, ownPackage)
                ) {
                    enforceLimitBlockActivity(limitEval)
                }
            }
        } else {
            val limitEval = manager.evaluatePackage(eventPackage)
            if (limitEval != null) {
                manager.checkAndNotifyReminder(limitEval)
                if (limitEval.shouldBlockNow) {
                    enforceLimitBlockActivity(limitEval)
                }
            }
        }
    }

    fun reconcileBlockedWindows(precomputedLimits: Map<String, DailyLimitEvaluation> = emptyMap()): Boolean {
        if (isProtectedFinancialAppInForeground()) {
            overlayController?.hideOverlay()
            return false
        }

        val currentSession = sessionManager.reconcileSessionState()
        val strictSessionActive = currentSession.isBlockingActiveAt() && currentSession.strictMode
        if (isBlockingPaused() && !strictSessionActive) {
            overlayController?.hideOverlay()
            return false
        }

        val sessionBlockingActive = currentSession.isBlockingActiveAt()
        val configuredLimits = try {
            appLimitsManager?.getAllLimits().orEmpty()
        } catch (_: Exception) {
            emptyList()
        }

        if (!sessionBlockingActive && configuredLimits.isEmpty()) {
            overlayController?.hideOverlay()
            return false
        }

        val currentWindows = getAllInteractiveWindows()
        if (currentWindows.isEmpty()) {
            overlayController?.hideOverlay()
            return false
        }

        // If any visible window belongs to a protected UPI/banking/auth app (e.g. split-screen),
        // dismiss overlays immediately so payment screens are never obscured.
        if (containsProtectedFinancialWindow(currentWindows)) {
            overlayController?.hideOverlay()
            return false
        }

        val ownPkg = ownPackage
        var blockedTarget: BlockedWindowTarget? = null
        var limitEvalForTarget: DailyLimitEvaluation? = null

        if (sessionBlockingActive) {
            for (window in currentWindows) {
                val target = inspectWindowForBlockedPackage(
                    window = window,
                    activeBlockedPackages = currentSession.blockedPackages,
                    ownPackageName = ownPkg
                )
                if (target != null) {
                    blockedTarget = target
                    break
                }
            }
        }

        if (blockedTarget == null && configuredLimits.isNotEmpty()) {
            val limitedPackages = configuredLimits.map { it.packageName }.toSet()
            for (window in currentWindows) {
                val candidate = inspectWindowForBlockedPackage(
                    window = window,
                    activeBlockedPackages = limitedPackages,
                    ownPackageName = ownPkg
                ) ?: continue
                val eval = precomputedLimits[candidate.packageName]
                    ?: appLimitsManager?.evaluatePackage(candidate.packageName) ?: continue
                appLimitsManager?.checkAndNotifyReminder(eval)
                if (eval.shouldBlockNow) {
                    blockedTarget = candidate
                    limitEvalForTarget = eval
                    break
                }
            }
        }

        if (blockedTarget != null) {
            if (AppRepository.isNeverBlockablePackage(blockedTarget.packageName, ownPkg)) {
                overlayController?.hideOverlay()
                return false
            }
            if (BuildConfig.DEBUG) {
                Log.i(
                    TAG,
                    "Blocked window detected (${if (limitEvalForTarget != null) "DAILY_LIMIT" else "FOCUS_SESSION"}): ${blockedTarget.packageName} at bounds ${blockedTarget.bounds}"
                )
            }
            var overlayShown = false
            overlayController?.let { ctrl ->
                if (ctrl.canDrawOverlays()) {
                    overlayShown = ctrl.showOrUpdateOverlay(
                        packageName = blockedTarget.packageName,
                        bounds = blockedTarget.bounds,
                        session = currentSession,
                        dailyLimitEvaluation = limitEvalForTarget
                    )
                }
            }

            val preferOverlayOnly = overlayShown &&
                hasMultiWindowCompanion(blockedTarget, currentWindows, ownPkg)
            if (!preferOverlayOnly) {
                if (limitEvalForTarget != null) {
                    enforceLimitBlockActivity(limitEvalForTarget)
                } else {
                    enforceBlockActivity(blockedTarget.packageName)
                }
            }
            return true
        } else {
            if (overlayController?.isShowing == true) {
                overlayController?.hideOverlay()
            }
            return false
        }
    }

    internal fun hasMultiWindowCompanion(
        blockedTarget: BlockedWindowTarget,
        windows: List<AccessibilityWindowInfo>,
        ownPkg: String
    ): Boolean {
        val launcherPkg = resolveDefaultHomePackage()
        val isSubScreenTarget = isSubScreenBounds(blockedTarget.bounds)
        for (window in windows) {
            if (window.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
            val pkg = try {
                window.root?.packageName?.toString()
            } catch (_: Exception) {
                null
            } ?: continue
            if (pkg == ownPkg || pkg == blockedTarget.packageName) continue
            val isLauncher = isLauncherPackage(pkg, launcherPkg)
            if (!isLauncher || isSubScreenTarget) {
                return true
            }
        }
        return false
    }

    private fun resolveDefaultHomePackage(): String? {
        return try {
            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            packageManager?.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
                ?.activityInfo?.packageName
        } catch (_: Exception) {
            null
        }
    }

    private fun isLauncherPackage(packageName: String, resolvedHomePkg: String?): Boolean {
        if (resolvedHomePkg != null && packageName == resolvedHomePkg) return true
        return packageName == "com.android.launcher3" ||
            packageName == "com.bbk.launcher2" ||
            packageName == "com.google.android.apps.nexuslauncher"
    }

    private fun resolveDisplayBounds(): Rect {
        val dm = try {
            resources?.displayMetrics
        } catch (_: Exception) {
            null
        }
        val width = dm?.widthPixels?.takeIf { it > 0 } ?: 1080
        val height = dm?.heightPixels?.takeIf { it > 0 } ?: 2400
        return Rect(0, 0, width, height)
    }

    private fun isSubScreenBounds(bounds: Rect): Boolean {
        val display = resolveDisplayBounds()
        val screenWidth = display.width()
        val screenHeight = display.height()
        if (screenWidth <= 0 || screenHeight <= 0) return false
        return bounds.width() < (screenWidth * 0.90f).toInt() ||
            bounds.height() < (screenHeight * 0.85f).toInt()
    }

    fun detectBlockedVisibleWindows(): Boolean = reconcileBlockedWindows()

    fun inspectWindowForBlockedPackage(
        window: AccessibilityWindowInfo,
        activeBlockedPackages: Set<String>,
        ownPackageName: String
    ): BlockedWindowTarget? {
        val rootNode = try {
            window.root
        } catch (_: Exception) {
            null
        } ?: return null

        val packageName = try {
            rootNode.packageName?.toString()
        } catch (_: Exception) {
            null
        } ?: return null

        if (packageName == ownPackageName) return null
        if (AppRepository.isNeverBlockablePackage(packageName, ownPackageName)) return null

        if (activeBlockedPackages.contains(packageName)) {
            val bounds = Rect()
            try {
                window.getBoundsInScreen(bounds)
            } catch (_: Exception) {
                // ignore
            }
            if (bounds.width() <= 0 || bounds.height() <= 0) {
                bounds.set(resolveDisplayBounds())
            }
            return BlockedWindowTarget(
                packageName = packageName,
                bounds = bounds,
                windowId = window.id,
                windowType = window.type
            )
        }
        return null
    }

    fun enforceBlockActivity(packageName: String): Boolean {
        if (AppRepository.isNeverBlockablePackage(packageName, ownPackage)) {
            return false
        }
        val now = System.currentTimeMillis()
        if (packageName == lastBlockedPackage && (now - lastBlockTriggerTime) < EVENT_DEBOUNCE_MS) {
            return false
        }

        lastBlockedPackage = packageName
        lastBlockTriggerTime = now
        blockLaunchCount++
        lastEnforcedPackage = packageName

        val customAction = launchBlockActivityAction
        if (customAction != null) {
            customAction(packageName)
        } else {
            try {
                val blockIntent = Intent(this, BlockScreenActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                    )
                    putExtra(BlockScreenActivity.EXTRA_BLOCKED_PACKAGE, packageName)
                    putExtra(BlockScreenActivity.EXTRA_BLOCK_REASON, BlockReason.FOCUS_SESSION.name)
                }
                startActivity(blockIntent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to launch BlockScreenActivity for $packageName", e)
            }
        }
        return true
    }

    internal fun enforceLimitBlockActivity(evaluation: DailyLimitEvaluation): Boolean {
        if (AppRepository.isNeverBlockablePackage(evaluation.packageName, ownPackage)) {
            return false
        }
        val now = System.currentTimeMillis()
        if (evaluation.packageName == lastBlockedPackage && (now - lastBlockTriggerTime) < EVENT_DEBOUNCE_MS) {
            return false
        }

        lastBlockedPackage = evaluation.packageName
        lastBlockTriggerTime = now
        blockLaunchCount++
        lastEnforcedPackage = evaluation.packageName

        val customLimitAction = launchLimitBlockActivityAction
        if (customLimitAction != null) {
            customLimitAction(evaluation)
        } else {
            try {
                val blockIntent = Intent(this, BlockScreenActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                    )
                    putExtra(BlockScreenActivity.EXTRA_BLOCKED_PACKAGE, evaluation.packageName)
                    putExtra(BlockScreenActivity.EXTRA_BLOCK_REASON, BlockReason.DAILY_LIMIT.name)
                    putExtra(BlockScreenActivity.EXTRA_LIMIT_USED_MINUTES, (evaluation.usedMillisToday / 60_000L).toInt())
                    putExtra(BlockScreenActivity.EXTRA_LIMIT_MINUTES, evaluation.limit.dailyLimitMinutes)
                    putExtra(BlockScreenActivity.EXTRA_EMERGENCY_REMAINING, evaluation.limit.remainingEmergencyUses())
                    putExtra(BlockScreenActivity.EXTRA_EMERGENCY_MINUTES, evaluation.limit.emergencyUnlockMinutes)
                }
                startActivity(blockIntent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to launch limit BlockScreenActivity for ${evaluation.packageName}", e)
            }
        }
        return true
    }

    fun enforceBlock(packageName: String): Boolean = enforceBlockActivity(packageName)

    private fun containsProtectedFinancialWindow(windows: List<AccessibilityWindowInfo>): Boolean {
        for (window in windows) {
            if (window.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
            val pkg = try {
                window.root?.packageName?.toString()
            } catch (_: Exception) {
                null
            } ?: continue
            if (ProtectedAppsPolicy.isProtectedFinancialOrAuthPackage(pkg)) {
                return true
            }
        }
        return false
    }

    private fun canRetrieveInteractiveWindows(): Boolean {
        val info = try {
            serviceInfo
        } catch (_: Exception) {
            null
        } ?: return false
        return (info.flags and AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS) != 0
    }

    private fun getAllInteractiveWindows(): List<AccessibilityWindowInfo> {
        val custom = windowListProvider?.invoke()
        if (custom != null) return custom

        // Avoid querying interactive windows when flagRetrieveInteractiveWindows is not configured.
        if (!canRetrieveInteractiveWindows()) return emptyList()

        val defaultWindows = try {
            windows
        } catch (_: Exception) {
            null
        }
        if (!defaultWindows.isNullOrEmpty()) return defaultWindows

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val allDisplays = windowsOnAllDisplays
                val combined = mutableListOf<AccessibilityWindowInfo>()
                for (i in 0 until allDisplays.size) {
                    allDisplays.valueAt(i)?.let { combined.addAll(it) }
                }
                if (combined.isNotEmpty()) return combined
            } catch (e: Exception) {
                if (BuildConfig.DEBUG) {
                    Log.w(TAG, "Unable to query windowsOnAllDisplays: ${e.message}")
                }
            }
        }
        return defaultWindows ?: emptyList()
    }

    private fun isDeviceInteractive(): Boolean {
        interactiveStateProvider?.let { return it() }
        return try {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.isInteractive != false
        } catch (_: Exception) {
            true
        }
    }

    internal fun updateLimitPollingState() {
        val scope = serviceScope ?: return
        val hasLimits = try {
            appLimitsManager?.getAllLimits()?.isNotEmpty() == true
        } catch (_: Exception) {
            false
        }
        val shouldPoll = hasLimits && isDeviceInteractive() && !isBlockingPaused()
        if (!shouldPoll) {
            stopLimitPolling()
            return
        }
        if (limitPollingJob?.isActive == true) return
        limitPollingJob = scope.launch {
            while (isActive) {
                delay(LIMIT_RECHECK_INTERVAL_MS)
                if (!isDeviceInteractive() || isBlockingPaused()) {
                    break
                }
                try {
                    recheckVisibleLimits()
                } catch (e: Exception) {
                    if (!isActive) throw e
                    if (BuildConfig.DEBUG) {
                        Log.w(TAG, "Unable to recheck daily limits", e)
                    }
                }
            }
        }
    }

    private fun stopLimitPolling() {
        limitPollingJob?.cancel()
        limitPollingJob = null
    }

    private fun registerScreenStateReceiverIfNeeded() {
        if (screenStateReceiverRegistered) return
        try {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(screenStateReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(screenStateReceiver, filter)
            }
            screenStateReceiverRegistered = true
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.w(TAG, "Unable to register screen state receiver: ${e.message}")
            }
        }
    }

    private fun unregisterScreenStateReceiverIfNeeded() {
        if (!screenStateReceiverRegistered) return
        try {
            unregisterReceiver(screenStateReceiver)
        } catch (_: Exception) {
            // ignore
        } finally {
            screenStateReceiverRegistered = false
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        serviceScope?.cancel()
        serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        registerScreenStateReceiverIfNeeded()
        updateLimitPollingState()
        FocusSessionManager.registerWindowReconcileListener {
            mainHandler.removeCallbacks(windowReconcileRunnable)
            mainHandler.post(windowReconcileRunnable)
        }
        AppLimitsManager.registerLimitsChangedListener {
            mainHandler.post { updateLimitPollingState() }
        }
        if (BuildConfig.DEBUG) {
            Log.i(TAG, "AppBlockAccessibilityService connected.")
        }
    }

    private suspend fun recheckVisibleLimits() {
        if (isProtectedFinancialAppInForeground()) {
            overlayController?.hideOverlay()
            return
        }
        val manager = appLimitsManager ?: return
        val limits = withContext(Dispatchers.IO) { manager.getAllLimits() }
        if (limits.isEmpty()) {
            stopLimitPolling()
            return
        }
        val targets = limits.map { it.packageName }.toSet()
        val windowPackages = getAllInteractiveWindows().mapNotNull { window ->
            inspectWindowForBlockedPackage(window, targets, ownPackage)?.packageName
        }
        val foregroundPkg = lastForegroundPackage?.takeIf {
            targets.contains(it) && !AppRepository.isNeverBlockablePackage(it, ownPackage)
        }
        val visiblePackages = (windowPackages + listOfNotNull(foregroundPkg)).distinct()
        if (visiblePackages.isEmpty()) return

        val evaluations = withContext(Dispatchers.IO) {
            visiblePackages.mapNotNull { manager.evaluatePackage(it) }.associateBy { it.packageName }
        }
        val current = withContext(Dispatchers.IO) { manager.getAllLimits().associateBy { it.packageName } }
        val valid = evaluations.filter { (pkg, evaluation) -> current[pkg] == evaluation.limit }
        if (valid.isEmpty() || !manager.hasUsageAccess()) return

        val handledByWindows = reconcileBlockedWindows(valid)
        if (!handledByWindows && foregroundPkg != null) {
            val fgEval = valid[foregroundPkg]
            if (fgEval != null) {
                withContext(Dispatchers.IO) { manager.checkAndNotifyReminder(fgEval) }
                if (fgEval.shouldBlockNow) {
                    enforceLimitBlockActivity(fgEval)
                }
            }
        }
    }

    override fun onInterrupt() {
        if (BuildConfig.DEBUG) {
            Log.w(TAG, "AppBlockAccessibilityService interrupted.")
        }
        overlayController?.hideOverlay()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        stopLimitPolling()
        serviceScope?.cancel()
        serviceScope = null
        unregisterScreenStateReceiverIfNeeded()
        mainHandler.removeCallbacks(windowReconcileRunnable)
        FocusSessionManager.registerWindowReconcileListener(null)
        AppLimitsManager.registerLimitsChangedListener(null)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        super.onDestroy()
        stopLimitPolling()
        serviceScope?.cancel()
        serviceScope = null
        unregisterScreenStateReceiverIfNeeded()
        mainHandler.removeCallbacks(windowReconcileRunnable)
        FocusSessionManager.registerWindowReconcileListener(null)
        AppLimitsManager.registerLimitsChangedListener(null)
        overlayController?.hideOverlay()
        if (BuildConfig.DEBUG) {
            Log.i(TAG, "AppBlockAccessibilityService destroyed.")
        }
    }
}
