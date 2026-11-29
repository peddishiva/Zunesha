package com.example.appblock.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import com.example.BuildConfig
import com.example.appblock.data.BlockPreferences
import com.example.appblock.domain.AppLimitsManager
import com.example.appblock.domain.FocusSessionManager
import com.example.appblock.domain.SessionActionResult
import com.example.appblock.guard.UninstallGuardController
import com.example.appblock.model.BlockReason
import com.example.appblock.model.DailyLimitEvaluation
import com.example.appblock.model.FocusSession
import com.example.appblock.overlay.BlockOverlayController
import com.example.appblock.ui.BlockScreenActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
 * Android AccessibilityService responsible for foreground and multi-window application detection,
 * Daily Limit window enforcement, and Strict Mode Uninstall Guard enforcement.
 *
 * Strictly privacy-bounded: reads window.root.packageName and window.title metadata (plus bounded
 * Strict Mode header check on recognized Settings App Info screens). Never inspects user messages,
 * passwords, typed text, or notifications.
 */
class AppBlockAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "AppBlockAccessService"
        const val EVENT_DEBOUNCE_MS = 500L
        internal const val LIMIT_RECHECK_INTERVAL_MS = 15_000L
    }

    private lateinit var sessionManager: FocusSessionManager
    private lateinit var internalOverlayController: BlockOverlayController
    private lateinit var internalUninstallGuardController: UninstallGuardController
    private var appLimitsManager: AppLimitsManager? = null

    private var lastBlockedPackage: String? = null
    private var lastBlockTriggerTime: Long = 0L

    internal var blockLaunchCount: Int = 0
        private set
    internal var lastEnforcedPackage: String? = null
        private set
    internal var windowListProvider: (() -> List<AccessibilityWindowInfo>?)? = null
    internal var customPackageName: String? = null
    internal var launchBlockActivityAction: ((String) -> Unit)? = null
    internal var launchLimitBlockActivityAction: ((DailyLimitEvaluation) -> Unit)? = null
    internal var testOverlayController: BlockOverlayController? = null
    internal var testUninstallGuardController: UninstallGuardController? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowReconcileRunnable = Runnable { reconcileBlockedWindows() }
    private var limitMonitorScope: CoroutineScope? = null

    val overlayController: BlockOverlayController?
        get() = testOverlayController ?: if (::internalOverlayController.isInitialized) internalOverlayController else null

    val uninstallGuardController: UninstallGuardController?
        get() = testUninstallGuardController ?: if (::internalUninstallGuardController.isInitialized) internalUninstallGuardController else null

    private val ownPackage: String
        get() = customPackageName ?: try { applicationContext.packageName } catch (_: Exception) { "com.example.appblock" }

    override fun onCreate() {
        super.onCreate()
        val prefs = BlockPreferences(applicationContext)
        sessionManager = FocusSessionManager(applicationContext, prefs)
        appLimitsManager = AppLimitsManager(applicationContext, prefs)
        internalOverlayController = BlockOverlayController(
            context = this,
            accessibilityService = this
        ).apply {
            isSessionStillActive = { sessionManager.isBlockingActive() }
            onSessionExpired = { reconcileBlockedWindows() }
            onEmergencyAccessRequested = { pkg ->
                val res = appLimitsManager?.grantEmergencyAccess(pkg)
                if (res is SessionActionResult.Success) {
                    hideOverlay()
                }
            }
        }
        internalUninstallGuardController = UninstallGuardController(this, this)
        Log.i(TAG, "AppBlockAccessibilityService created and initialized.")
    }

    internal fun initForTesting(
        manager: FocusSessionManager,
        overlayCtrl: BlockOverlayController? = null,
        guardCtrl: UninstallGuardController? = null,
        limitsMgr: AppLimitsManager? = null
    ) {
        this.sessionManager = manager
        if (overlayCtrl != null) {
            this.testOverlayController = overlayCtrl
        }
        if (guardCtrl != null) {
            this.testUninstallGuardController = guardCtrl
        }
        if (limitsMgr != null) {
            this.appLimitsManager = limitsMgr
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val eventType = event.eventType
        if (eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            eventType != AccessibilityEvent.TYPE_WINDOWS_CHANGED
        ) {
            return
        }

        val sessionActive = sessionManager.isSessionActive()
        val hasLimitsConfigured = try {
            appLimitsManager?.getAllLimits()?.isNotEmpty() == true
        } catch (_: Exception) {
            false
        }

        if (!sessionActive) {
            uninstallGuardController?.hideProtectionOverlay()
            if (!hasLimitsConfigured) {
                overlayController?.hideOverlay()
                return
            }
        }

        if (BuildConfig.DEBUG && sessionActive) {
            val currentSession = sessionManager.getCurrentSession()
            if (currentSession.strictMode) {
                Log.d(
                    TAG,
                    "DEBUG_FLOW: onAccessibilityEvent type=$eventType, eventPkg=${event.packageName}, eventClass=${event.className}, eventWindowId=${event.windowId}"
                )
            }
        }

        val handledByWindows = reconcileBlockedWindows()

        val ownPkg = ownPackage
        val eventPackage = event.packageName?.toString()
        if (!handledByWindows && eventPackage != null && eventPackage != ownPkg) {
            if (sessionManager.isPackageBlocked(eventPackage)) {
                enforceBlockActivity(eventPackage)
            } else {
                val limitEval = appLimitsManager?.evaluatePackage(eventPackage)
                if (limitEval != null) {
                    appLimitsManager?.checkAndNotifyReminder(limitEval)
                    if (limitEval.shouldBlockNow) {
                        enforceLimitBlockActivity(limitEval)
                    }
                }
            }
        }
    }

    fun reconcileBlockedWindows(precomputedLimits: Map<String, DailyLimitEvaluation> = emptyMap()): Boolean {
        val currentSession = sessionManager.reconcileSessionState()
        val sessionBlockingActive = currentSession.isBlockingActiveAt()
        val configuredLimits = try {
            appLimitsManager?.getAllLimits().orEmpty()
        } catch (_: Exception) {
            emptyList()
        }

        if (!sessionBlockingActive && configuredLimits.isEmpty()) {
            overlayController?.hideOverlay()
            uninstallGuardController?.hideProtectionOverlay()
            return false
        }

        val currentWindows = getAllInteractiveWindows()
        if (currentWindows.isEmpty()) {
            overlayController?.hideOverlay()
            uninstallGuardController?.hideProtectionOverlay()
            return false
        }

        if (currentSession.strictMode && !currentSession.isExpiredAt(System.currentTimeMillis())) {
            uninstallGuardController?.reconcileWindows(currentWindows, currentSession)
        } else {
            uninstallGuardController?.hideProtectionOverlay()
        }

        val ownPkg = ownPackage
        var blockedTarget: BlockedWindowTarget? = null
        var limitEvalForTarget: DailyLimitEvaluation? = null

        // 1. Focus Session blocks take highest precedence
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

        // 2. If not blocked by Focus Session, check Daily App Limits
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
            Log.i(
                TAG,
                "Blocked window detected (${if (limitEvalForTarget != null) "DAILY_LIMIT" else "FOCUS_SESSION"}): ${blockedTarget.packageName} at bounds ${blockedTarget.bounds}"
            )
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

    private fun isSubScreenBounds(bounds: Rect): Boolean {
        val dm = try {
            resources?.displayMetrics
        } catch (_: Exception) {
            null
        }
        val screenWidth = dm?.widthPixels ?: 1080
        val screenHeight = dm?.heightPixels ?: 2400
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

        if (activeBlockedPackages.contains(packageName)) {
            val bounds = Rect()
            try {
                window.getBoundsInScreen(bounds)
            } catch (_: Exception) {
                // ignore
            }
            if (bounds.width() <= 0 || bounds.height() <= 0) {
                bounds.set(0, 0, 1080, 2400)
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

    private fun getAllInteractiveWindows(): List<AccessibilityWindowInfo> {
        val custom = windowListProvider?.invoke()
        if (custom != null) return custom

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
                for (i in 0 until allDisplays.size()) {
                    allDisplays.valueAt(i)?.let { combined.addAll(it) }
                }
                if (combined.isNotEmpty()) return combined
            } catch (e: Exception) {
                Log.w(TAG, "Unable to query windowsOnAllDisplays: ${e.message}")
            }
        }
        return defaultWindows ?: emptyList()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        limitMonitorScope?.cancel()
        limitMonitorScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).also { scope ->
            scope.launch {
                while (isActive) {
                    delay(LIMIT_RECHECK_INTERVAL_MS)
                    try {
                        recheckVisibleLimits()
                    } catch (e: Exception) {
                        if (!isActive) throw e
                        Log.w(TAG, "Unable to recheck daily limits", e)
                    }
                }
            }
        }
        FocusSessionManager.registerWindowReconcileListener {
            mainHandler.removeCallbacks(windowReconcileRunnable)
            mainHandler.post(windowReconcileRunnable)
        }
        Log.i(TAG, "AppBlockAccessibilityService connected.")
    }

    /** Window events alone do not fire when a user remains in the same app. */
    private suspend fun recheckVisibleLimits() {
        val manager = appLimitsManager ?: return
        val limits = withContext(Dispatchers.IO) { manager.getAllLimits() }
        if (limits.isEmpty()) return
        val targets = limits.map { it.packageName }.toSet()
        val visiblePackages = getAllInteractiveWindows().mapNotNull { window ->
            inspectWindowForBlockedPackage(window, targets, ownPackage)?.packageName
        }.distinct()
        if (visiblePackages.isEmpty()) return
        val evaluations = withContext(Dispatchers.IO) {
            visiblePackages.mapNotNull { manager.evaluatePackage(it) }.associateBy { it.packageName }
        }
        // The user may have changed the limit or permission while the query was running.
        val current = withContext(Dispatchers.IO) { manager.getAllLimits().associateBy { it.packageName } }
        val valid = evaluations.filter { (pkg, evaluation) -> current[pkg] == evaluation.limit }
        if (valid.isNotEmpty() && manager.hasUsageAccess()) reconcileBlockedWindows(valid)
    }

    override fun onInterrupt() {
        Log.w(TAG, "AppBlockAccessibilityService interrupted.")
        overlayController?.hideOverlay()
        uninstallGuardController?.hideProtectionOverlay()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        limitMonitorScope?.cancel()
        limitMonitorScope = null
        mainHandler.removeCallbacks(windowReconcileRunnable)
        FocusSessionManager.registerWindowReconcileListener(null)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        super.onDestroy()
        limitMonitorScope?.cancel()
        limitMonitorScope = null
        mainHandler.removeCallbacks(windowReconcileRunnable)
        FocusSessionManager.registerWindowReconcileListener(null)
        overlayController?.hideOverlay()
        uninstallGuardController?.hideProtectionOverlay()
        Log.i(TAG, "AppBlockAccessibilityService destroyed.")
    }
}
