package com.example.appblock.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.Build
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import com.example.BuildConfig
import com.example.appblock.domain.FocusSessionManager
import com.example.appblock.guard.UninstallGuardController
import com.example.appblock.overlay.BlockOverlayController
import com.example.appblock.ui.BlockScreenActivity

/**
 * Data class representing a blocked application window identified in multi-window mode.
 */
data class BlockedWindowTarget(
    val packageName: String,
    val bounds: Rect,
    val windowId: Int,
    val windowType: Int
)

/**
 * Android AccessibilityService responsible for foreground and multi-window application detection,
 * as well as Strict Mode Uninstall Guard enforcement.
 *
 * Multi-Window & Privacy Architecture:
 * - Uses getWindows() and AccessibilityWindowInfo to enumerate interactive windows in split-screen
 *   and floating/pop-up window configurations.
 * - Window-level enforcement: When a blocked application is detected in split-screen or floating mode,
 *   coordinates with [BlockOverlayController] using TYPE_APPLICATION_OVERLAY to cover the exact
 *   window bounds and intercept all touch events.
 * - Uninstall Guard: Coordinates with [UninstallGuardController] during Strict Mode to intercept
 *   uninstall dialogs/app-info targeting Zunesha without touching unrelated settings or other apps.
 * - STRICT PRIVACY GUARANTEE: Does NOT read user messages, passwords, typed text, or notifications,
 *   and does not perform general hierarchy traversal across apps.
 * - Reads window.root.packageName and public window.title metadata, plus a bounded header-only check
 *   on Settings "App info" windows during Strict Mode solely to identify whether App Info is for Zunesha.
 * - Debounces rapid consecutive duplicate window/state events to maintain a stable blocking UI.
 */
class AppBlockAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "AppBlockAccessService"
        const val EVENT_DEBOUNCE_MS = 500L
    }

    private lateinit var sessionManager: FocusSessionManager
    private lateinit var internalOverlayController: BlockOverlayController
    private lateinit var internalUninstallGuardController: UninstallGuardController

    private var lastBlockedPackage: String? = null
    private var lastBlockTriggerTime: Long = 0L

    // Test instrumentation hooks (internal for Robolectric unit tests)
    internal var blockLaunchCount: Int = 0
        private set
    internal var lastEnforcedPackage: String? = null
        private set
    internal var windowListProvider: (() -> List<AccessibilityWindowInfo>?)? = null
    internal var customPackageName: String? = null
    internal var launchBlockActivityAction: ((String) -> Unit)? = null
    internal var testOverlayController: BlockOverlayController? = null
    internal var testUninstallGuardController: UninstallGuardController? = null

    val overlayController: BlockOverlayController?
        get() = testOverlayController ?: if (::internalOverlayController.isInitialized) internalOverlayController else null

    val uninstallGuardController: UninstallGuardController?
        get() = testUninstallGuardController ?: if (::internalUninstallGuardController.isInitialized) internalUninstallGuardController else null

    private val ownPackage: String
        get() = customPackageName ?: try { applicationContext.packageName } catch (e: Exception) { "com.example.appblock" }

    override fun onCreate() {
        super.onCreate()
        sessionManager = FocusSessionManager(applicationContext)
        internalOverlayController = BlockOverlayController(
            context = this,
            accessibilityService = this
        ).apply {
            isSessionStillActive = { sessionManager.isSessionActive() }
            onSessionExpired = { reconcileBlockedWindows() }
        }
        internalUninstallGuardController = UninstallGuardController(this, this)
        Log.i(TAG, "AppBlockAccessibilityService created and initialized.")
    }

    /**
     * Visible for testing: inject custom session manager, overlay controller, and uninstall guard
     */
    internal fun initForTesting(
        manager: FocusSessionManager,
        overlayCtrl: BlockOverlayController? = null,
        guardCtrl: UninstallGuardController? = null
    ) {
        this.sessionManager = manager
        if (overlayCtrl != null) {
            this.testOverlayController = overlayCtrl
        }
        if (guardCtrl != null) {
            this.testUninstallGuardController = guardCtrl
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

        // 1. Session must be actively running
        if (!sessionManager.isSessionActive()) {
            overlayController?.hideOverlay()
            uninstallGuardController?.hideProtectionOverlay()
            return
        }

        if (BuildConfig.DEBUG) {
            val currentSession = sessionManager.getCurrentSession()
            if (currentSession.strictMode) {
                Log.d(
                    TAG,
                    "DEBUG_FLOW: onAccessibilityEvent type=$eventType, eventPkg=${event.packageName}, eventClass=${event.className}, eventWindowId=${event.windowId}"
                )
            }
        }

        // 2. Multi-window, floating-window, and Uninstall Guard reconciliation first
        val handledByWindows = reconcileBlockedWindows()

        // 3. Fallback direct event detection when window enumeration had no matching window
        val ownPkg = ownPackage
        val eventPackage = event.packageName?.toString()
        if (!handledByWindows &&
            eventPackage != null &&
            eventPackage != ownPkg &&
            sessionManager.isPackageBlocked(eventPackage)
        ) {
            enforceBlockActivity(eventPackage)
        }
    }

    /**
     * Enumerates interactive windows via public AccessibilityService API.
     * Reconciles window overlays with blocked windows visible in split-screen/floating windows,
     * and evaluates Uninstall Guard during Strict Mode sessions.
     *
     * Privacy: Only inspects window.root.packageName and window.title. Never traverses
     * or inspects node text, inputs, or content.
     */
    fun reconcileBlockedWindows(): Boolean {
        if (!sessionManager.isSessionActive()) {
            overlayController?.hideOverlay()
            uninstallGuardController?.hideProtectionOverlay()
            return false
        }

        val currentSession = sessionManager.getCurrentSession()
        if (!currentSession.isActive) {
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

        // Strict Mode Uninstall Guard reconciliation
        if (currentSession.strictMode) {
            uninstallGuardController?.reconcileWindows(currentWindows, currentSession)
        } else {
            uninstallGuardController?.hideProtectionOverlay()
        }

        val ownPkg = ownPackage
        var blockedTarget: BlockedWindowTarget? = null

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

        if (blockedTarget != null) {
            Log.i(
                TAG,
                "Blocked window detected in interactive windows: ${blockedTarget.packageName} at bounds ${blockedTarget.bounds}"
            )
            // 1. Window-level enforcement: Display touch-intercepting overlay over blocked bounds
            var overlayShown = false
            overlayController?.let { ctrl ->
                if (ctrl.canDrawOverlays()) {
                    overlayShown = ctrl.showOrUpdateOverlay(
                        packageName = blockedTarget.packageName,
                        bounds = blockedTarget.bounds,
                        session = currentSession
                    )
                }
            }

            // 2. Activity-level enforcement: avoid covering companion apps or stealing focus
            //    behind floating windows when the window-level overlay already covers the pane.
            val preferOverlayOnly = overlayShown &&
                hasMultiWindowCompanion(blockedTarget, currentWindows, ownPkg)
            if (!preferOverlayOnly) {
                enforceBlockActivity(blockedTarget.packageName)
            }
            return true
        } else {
            // No blocked window currently visible on screen -> hide overlay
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
            } catch (e: Exception) {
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
        } catch (e: Exception) {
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
        } catch (e: Exception) {
            null
        }
        val screenWidth = dm?.widthPixels ?: 1080
        val screenHeight = dm?.heightPixels ?: 2400
        if (screenWidth <= 0 || screenHeight <= 0) return false
        return bounds.width() < (screenWidth * 0.90f).toInt() ||
            bounds.height() < (screenHeight * 0.85f).toInt()
    }

    /**
     * Backward-compatible alias for unit test suite.
     */
    fun detectBlockedVisibleWindows(): Boolean {
        return reconcileBlockedWindows()
    }

    /**
     * Evaluates a single AccessibilityWindowInfo for a blocked package.
     * Returns BlockedWindowTarget with exact screen bounds if blocked, or null if allowed/ignored.
     */
    fun inspectWindowForBlockedPackage(
        window: AccessibilityWindowInfo,
        activeBlockedPackages: Set<String>,
        ownPackageName: String
    ): BlockedWindowTarget? {
        val rootNode = try {
            window.root
        } catch (e: Exception) {
            null
        } ?: return null

        // Strictly read only the package name metadata
        val packageName = try {
            rootNode.packageName?.toString()
        } catch (e: Exception) {
            null
        } ?: return null

        // Ignore App Block's own application window
        if (packageName == ownPackageName) {
            return null
        }

        if (activeBlockedPackages.contains(packageName)) {
            val bounds = Rect()
            try {
                window.getBoundsInScreen(bounds)
            } catch (e: Exception) {
                // ignore
            }
            if (bounds.width() <= 0 || bounds.height() <= 0) {
                bounds.set(0, 0, 1080, 2400)
            }
            Log.d(
                TAG,
                "Blocked window candidate: pkg=$packageName, id=${window.id}, type=${window.type}, bounds=$bounds, active=${window.isActive}, focused=${window.isFocused}"
            )
            return BlockedWindowTarget(
                packageName = packageName,
                bounds = bounds,
                windowId = window.id,
                windowType = window.type
            )
        }
        return null
    }

    /**
     * Enforces the blocking screen activity for the detected blocked package.
     * Deduplicates and debounces rapid successive events to prevent activity stack recreation.
     */
    fun enforceBlockActivity(packageName: String): Boolean {
        val now = System.currentTimeMillis()
        if (packageName == lastBlockedPackage && (now - lastBlockTriggerTime) < EVENT_DEBOUNCE_MS) {
            Log.d(TAG, "Debounced duplicate activity block request for $packageName")
            return false
        }

        lastBlockedPackage = packageName
        lastBlockTriggerTime = now
        blockLaunchCount++
        lastEnforcedPackage = packageName

        Log.i(TAG, "Launching BlockScreenActivity for package: $packageName")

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
                }
                startActivity(blockIntent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to launch BlockScreenActivity for package $packageName", e)
            }
        }
        return true
    }

    /**
     * Backward-compatible alias for unit test suite.
     */
    fun enforceBlock(packageName: String): Boolean {
        return enforceBlockActivity(packageName)
    }

    private fun getAllInteractiveWindows(): List<AccessibilityWindowInfo> {
        val custom = windowListProvider?.invoke()
        if (custom != null) return custom

        val defaultWindows = try {
            windows
        } catch (e: Exception) {
            null
        }

        if (!defaultWindows.isNullOrEmpty()) {
            return defaultWindows
        }

        // Fallback for multi-display environments (Android 11 / API 30+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val allDisplays = windowsOnAllDisplays
                val combined = mutableListOf<AccessibilityWindowInfo>()
                for (i in 0 until allDisplays.size()) {
                    val list = allDisplays.valueAt(i)
                    if (list != null) {
                        combined.addAll(list)
                    }
                }
                if (combined.isNotEmpty()) return combined
            } catch (e: Exception) {
                Log.w(TAG, "Unable to query windowsOnAllDisplays: ${e.message}")
            }
        }

        return defaultWindows ?: emptyList()
    }

    override fun onInterrupt() {
        Log.w(TAG, "AppBlockAccessibilityService interrupted.")
        overlayController?.hideOverlay()
        uninstallGuardController?.hideProtectionOverlay()
    }

    override fun onDestroy() {
        super.onDestroy()
        overlayController?.hideOverlay()
        uninstallGuardController?.hideProtectionOverlay()
        Log.i(TAG, "AppBlockAccessibilityService destroyed.")
    }
}
