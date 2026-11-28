package com.example.appblock.guard

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.R
import com.example.appblock.model.FocusSession

/**
 * Result of an evaluation whether an interactive window represents an uninstall attempt for Zunesha.
 */
data class UninstallDetectionResult(
    val isZuneshaUninstallFlow: Boolean,
    val windowId: Int,
    val packageName: String,
    val windowTitle: String?,
    val bounds: Rect,
    val matchedReason: String?
)

/**
 * Pure evaluation engine for uninstall flow detection.
 *
 * PRIVACY RULES (STRICTLY ENFORCED):
 * - NO general AccessibilityNodeInfo hierarchy traversal across user apps, messages, or Settings menus.
 * - ZERO reading of typed text, passwords, editable fields, notifications, or messages.
 * - Primary signal: public window-level metadata (`AccessibilityWindowInfo.title`, `window.root.packageName`, bounds).
 * - Narrow App Info fallback (Strict Mode only): ONLY when a `KNOWN_SETTINGS_PACKAGES` window has a
 *   recognized "App info" window title (never "All apps", "Settings", "Wi-Fi", etc.), inspects at most
 *   `entity_header_title` or the top 3 non-editable header TextView labels (bounded to <= 32 nodes)
 *   solely to check whether the App Info page belongs to Zunesha.
 *
 * NON-INTERFERENCE GUARANTEE:
 * - Does NOT block normal Settings (Wi-Fi, Bluetooth, Apps list, etc.).
 * - Does NOT block App Info or uninstalls of unrelated applications.
 * - Only triggers when window metadata or bounded App Info header specifically identifies Zunesha.
 */
class UninstallDetectionEngine(
    private val targetPackageName: String,
    private val targetAppName: String,
    private val defaultLauncherPackage: String? = null
) {
    companion object {
        private const val TAG = "UninstallDetection"
        private const val MAX_APP_INFO_SCAN_NODES = 32
        private const val MAX_APP_INFO_HEADER_LABELS = 3

        val KNOWN_APP_INFO_TITLES = setOf(
            "app info",
            "application info",
            "app details",
            "app-info",
            "infos sur l'appli",
            "info. de la app",
            "información de la app",
            "información de la aplicación",
            "informações do app",
            "info app",
            "приложение",
            "о приложении",
            "информация о приложении",
            "інформація про додаток",
            "アプリ情報",
            "应用信息",
            "애플리케이션 정보",
            "ऐप की जानकारी"
        )

        val KNOWN_PACKAGE_INSTALLERS = setOf(
            "com.google.android.packageinstaller",
            "com.android.packageinstaller",
            "com.google.android.permissioncontroller",
            "com.android.permissioncontroller",
            "com.android.vending",
            "android",
            "com.samsung.android.packageinstaller",
            "com.miui.securitycenter",
            "com.vivo.permissionmanager",
            "com.iqoo.secure",
            "com.coloros.safecenter",
            "com.oppo.launcher"
        )

        val KNOWN_SETTINGS_PACKAGES = setOf(
            "com.android.settings",
            "com.google.android.settings",
            "com.miui.securitycenter",
            "com.vivo.permissionmanager",
            "com.iqoo.secure",
            "com.coloros.safecenter"
        )

        val KNOWN_LAUNCHER_PACKAGES = setOf(
            "com.bbk.launcher2",               // Vivo / iQOO Funtouch OS & OriginOS launcher
            "com.vivo.launcher",               // Vivo launcher variants
            "com.vivo.upslide",                // Vivo gesture/dock UI
            "com.iqoo.launcher",               // iQOO dedicated launcher
            "com.sec.android.app.launcher",    // Samsung One UI Home
            "com.miui.home",                   // Xiaomi / Poco / Redmi MIUI & HyperOS
            "com.oppo.launcher",               // Oppo ColorOS launcher
            "com.oneplus.launcher",            // OnePlus OxygenOS launcher
            "com.google.android.apps.nexuslauncher", // Google Pixel Launcher
            "com.android.launcher3"            // AOSP Launcher3
        )
    }

    /**
     * Evaluates whether a given [AccessibilityWindowInfo] represents an active uninstall
     * or app-info flow targeted at Zunesha.
     */
    fun evaluateWindow(window: AccessibilityWindowInfo): UninstallDetectionResult {
        val windowId = window.id
        val bounds = Rect()
        try {
            window.getBoundsInScreen(bounds)
        } catch (e: Exception) {
            // ignore
        }
        if (bounds.width() <= 0 || bounds.height() <= 0) {
            bounds.set(0, 0, 1080, 2400)
        }

        val rootNode = try {
            window.root
        } catch (e: Exception) {
            null
        }

        val packageName = try {
            rootNode?.packageName?.toString() ?: ""
        } catch (e: Exception) {
            ""
        }

        // Window title from public API (available API 21+)
        val windowTitle = try {
            window.title?.toString()
        } catch (e: Exception) {
            null
        }

        // Ignore Zunesha's own accessibility/blocking overlays even if root packageName is
        // transiently null/blank during teardown or transition (prevents self-matching loops).
        if (window.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY ||
            isOwnOverlayWindowTitle(windowTitle)
        ) {
            return UninstallDetectionResult(
                isZuneshaUninstallFlow = false,
                windowId = windowId,
                packageName = packageName,
                windowTitle = windowTitle,
                bounds = bounds,
                matchedReason = null
            )
        }

        // Case A: Package Installer, Launcher confirmation dialog, or Settings App Info title metadata
        if (isUninstallAttemptForTarget(packageName, windowTitle)) {
            val isInstaller = KNOWN_PACKAGE_INSTALLERS.contains(packageName) ||
                packageName.contains("packageinstaller", ignoreCase = true) ||
                packageName.contains("permissioncontroller", ignoreCase = true)

            val isLauncher = KNOWN_LAUNCHER_PACKAGES.contains(packageName) ||
                packageName.contains("launcher", ignoreCase = true) ||
                (!defaultLauncherPackage.isNullOrBlank() && packageName == defaultLauncherPackage)

            val isSettings = KNOWN_SETTINGS_PACKAGES.contains(packageName) ||
                packageName.contains("settings", ignoreCase = true)

            val reason = when {
                isLauncher -> "Launcher uninstall confirmation for Zunesha (package='$packageName', title='$windowTitle')"
                isInstaller -> "PackageInstaller targeted at Zunesha (package='$packageName', title='$windowTitle')"
                isSettings -> "Settings App-Info page for Zunesha (package='$packageName', title='$windowTitle')"
                else -> "System confirmation dialog for Zunesha (package='$packageName', title='$windowTitle')"
            }
            Log.i(TAG, "Uninstall flow detected for Zunesha: $reason")
            return UninstallDetectionResult(
                isZuneshaUninstallFlow = true,
                windowId = windowId,
                packageName = packageName,
                windowTitle = windowTitle,
                bounds = bounds,
                matchedReason = reason
            )
        }

        // Case B: Android 14-16 Settings App Info window has generic title "App info" without app name.
        // Narrowly inspect only recognized App Info windows using entity_header_title or bounded top header labels.
        val isSettings = KNOWN_SETTINGS_PACKAGES.contains(packageName) ||
            packageName.contains("settings", ignoreCase = true)
        if (isSettings && rootNode != null && isAppInfoWindowTitle(windowTitle)) {
            val headerMatchReason = inspectBoundedSettingsAppInfoHeader(rootNode, packageName)
            if (headerMatchReason != null) {
                val reason = "$headerMatchReason (package='$packageName', title='$windowTitle')"
                Log.i(TAG, "App Info flow detected for Zunesha: $reason")
                return UninstallDetectionResult(
                    isZuneshaUninstallFlow = true,
                    windowId = windowId,
                    packageName = packageName,
                    windowTitle = windowTitle,
                    bounds = bounds,
                    matchedReason = reason
                )
            }
        }

        // Unrelated app uninstall or normal settings usage -> do NOT block
        return UninstallDetectionResult(
            isZuneshaUninstallFlow = false,
            windowId = windowId,
            packageName = packageName,
            windowTitle = windowTitle,
            bounds = bounds,
            matchedReason = null
        )
    }

    internal fun isAppInfoWindowTitle(windowTitle: String?): Boolean {
        val normalized = windowTitle?.trim()?.lowercase() ?: return false
        return KNOWN_APP_INFO_TITLES.contains(normalized)
    }

    /**
     * Narrowly checks whether a Settings "App info" root node displays Zunesha as the target app header.
     * 1. Checks `entity_header_title` view ID (legacy/OEM Settings).
     * 2. Falls back to bounded pre-order DFS (<= 32 nodes) reading at most the first 3 non-editable TextView
     *    labels (Compose/Spa Settings on Android 14-16 where entity_header_title is absent and ScrollView
     *    lists many sibling rows after the header card).
     */
    private fun inspectBoundedSettingsAppInfoHeader(
        rootNode: android.view.accessibility.AccessibilityNodeInfo,
        settingsPackage: String
    ): String? {
        // 1. Check standard AOSP/OEM entity_header_title view ID
        val candidateIds = listOf(
            "$settingsPackage:id/entity_header_title",
            "com.android.settings:id/entity_header_title"
        ).distinct()
        for (viewId in candidateIds) {
            try {
                val matches = rootNode.findAccessibilityNodeInfosByViewId(viewId)
                if (!matches.isNullOrEmpty()) {
                    for (node in matches) {
                        if (node.isPassword || node.isEditable) continue
                        val txt = node.text?.toString()?.trim()
                        if (matchesExactTargetIdentity(txt)) {
                            return "Settings App-Info entity_header_title match for Zunesha"
                        }
                    }
                    // Header ID exists on this OS, so if it didn't match Zunesha it belongs to another app
                    return null
                }
            } catch (e: Exception) {
                // Ignore and continue to bounded header inspection
            }
        }

        // 2. Bounded pre-order DFS for Jetpack Compose / Spa Settings (API 34-36) and viewId fallback
        val stack = ArrayDeque<android.view.accessibility.AccessibilityNodeInfo>()
        stack.addLast(rootNode)
        var visited = 0
        val topLabels = mutableListOf<String>()
        var explicitHeaderSeen = false
        var explicitHeaderMatches = false

        while (stack.isNotEmpty() && visited < MAX_APP_INFO_SCAN_NODES) {
            val node = stack.removeLast()
            visited++

            if (node.isPassword || node.isEditable) continue
            val cls = node.className?.toString() ?: ""
            if (cls.contains("EditText", ignoreCase = true)) continue

            val viewId = try {
                node.viewIdResourceName
            } catch (e: Exception) {
                null
            }
            val text = node.text?.toString()?.trim()

            if (!viewId.isNullOrBlank() && viewId.endsWith(":id/entity_header_title")) {
                explicitHeaderSeen = true
                if (matchesExactTargetIdentity(text)) {
                    explicitHeaderMatches = true
                    break
                }
            } else if (!text.isNullOrBlank() && topLabels.size < MAX_APP_INFO_HEADER_LABELS) {
                topLabels.add(text)
            }

            val childCount = try {
                node.childCount
            } catch (e: Exception) {
                0
            }
            for (i in (childCount - 1) downTo 0) {
                val child = try {
                    node.getChild(i)
                } catch (e: Exception) {
                    null
                }
                if (child != null) {
                    stack.addLast(child)
                }
            }
        }

        if (explicitHeaderMatches) {
            return "Settings App-Info entity_header_title match for Zunesha"
        }
        if (explicitHeaderSeen) {
            return null
        }
        if (topLabels.any { matchesExactTargetIdentity(it) }) {
            return "Settings App-Info header label match for Zunesha"
        }
        return null
    }

    private fun matchesExactTargetIdentity(label: String?): Boolean {
        if (label.isNullOrBlank()) return false
        val clean = label.trim()
        return clean.equals(targetAppName, ignoreCase = true) ||
            clean.equals(targetPackageName, ignoreCase = true)
    }

    /**
     * Determines whether the given package name and window title correspond to an uninstall attempt
     * targeting Zunesha.
     */
    fun isUninstallAttemptForTarget(packageName: String, windowTitle: String?): Boolean {
        // App's own UI and own overlay windows must never trigger uninstall guard
        if (packageName == targetPackageName || isOwnOverlayWindowTitle(windowTitle)) return false

        val isInstaller = KNOWN_PACKAGE_INSTALLERS.contains(packageName) ||
            packageName.contains("packageinstaller", ignoreCase = true) ||
            packageName.contains("permissioncontroller", ignoreCase = true)

        val isSettings = KNOWN_SETTINGS_PACKAGES.contains(packageName) ||
            packageName.contains("settings", ignoreCase = true)

        val isLauncher = KNOWN_LAUNCHER_PACKAGES.contains(packageName) ||
            packageName.contains("launcher", ignoreCase = true) ||
            (!defaultLauncherPackage.isNullOrBlank() && packageName == defaultLauncherPackage)

        val isSystemHost = isInstaller || isSettings || isLauncher ||
            packageName == "android" ||
            packageName == "com.android.systemui" ||
            packageName == "com.vivo.permissionmanager" ||
            packageName == "com.iqoo.secure"

        if (isSystemHost) {
            if (matchesTargetIdentity(windowTitle)) {
                return true
            }
        }

        // Resilient fallback: If package name is blank during early window transition,
        // but window title explicitly states an uninstall/deletion action targeting Zunesha
        if (packageName.isBlank()) {
            if (matchesTargetIdentity(windowTitle) && isUninstallKeywordInTitle(windowTitle)) {
                return true
            }
        }

        return false
    }

    private fun isUninstallKeywordInTitle(title: String?): Boolean {
        if (title.isNullOrBlank()) return false
        val lower = title.lowercase()
        return lower.contains("uninstall") ||
            lower.contains("delete") ||
            lower.contains("remove") ||
            lower.contains("desinstalar") ||
            lower.contains("deinstallieren") ||
            lower.contains("désinstaller") ||
            lower.contains("disinstalla") ||
            lower.contains("アンインストール") ||
            lower.contains("卸载") ||
            lower.contains("삭제")
    }

    private fun isOwnOverlayWindowTitle(title: String?): Boolean {
        if (title.isNullOrBlank()) return false
        val cleanTitle = title.trim()
        return cleanTitle == UninstallGuardController.OVERLAY_WINDOW_TITLE ||
            cleanTitle.startsWith(UninstallGuardController.BLOCK_OVERLAY_TITLE_PREFIX)
    }

    /**
     * Checks if the window title references Zunesha or its package name.
     */
    private fun matchesTargetIdentity(title: String?): Boolean {
        if (title.isNullOrBlank()) return false
        val cleanTitle = title.trim()

        // Match against localized app name ("Zunesha")
        if (cleanTitle.contains(targetAppName, ignoreCase = true)) {
            return true
        }

        // Fallback match against package name
        if (cleanTitle.contains(targetPackageName, ignoreCase = true)) {
            return true
        }

        return false
    }
}

/**
 * Controller responsible for orchestrating detection and enforcement of the
 * Accessibility + overlay-based Uninstall Guard during Strict Mode sessions.
 */
class UninstallGuardController(
    private val context: Context,
    private val accessibilityService: AccessibilityService? = null,
    private val windowManager: WindowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager,
    internal var permissionChecker: (() -> Boolean)? = null
) {
    companion object {
        private const val TAG = "UninstallGuard"
        const val OVERLAY_WINDOW_TITLE = "Zunesha_UninstallGuard_Overlay"
        const val BLOCK_OVERLAY_TITLE_PREFIX = "AppBlock_WindowOverlay_"
    }

    private val targetPackageName: String = context.packageName
    private val targetAppName: String = try {
        context.getString(R.string.app_name)
    } catch (e: Exception) {
        "Zunesha"
    }

    private val defaultLauncherPackage: String? = try {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        context.packageManager.resolveActivity(intent, 0)?.activityInfo?.packageName
    } catch (e: Exception) {
        null
    }

    private val detectionEngine = UninstallDetectionEngine(
        targetPackageName = targetPackageName,
        targetAppName = targetAppName,
        defaultLauncherPackage = defaultLauncherPackage
    )

    private var overlayView: View? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var attachedWindowId: Int = -1

    var isGuardOverlayShowing: Boolean = false
        private set
    var currentProtectedBounds: Rect = Rect()
        private set
    var currentOverlayType: Int = 0
        private set

    // Hooks for testing
    internal var onOverlayShown: ((Rect) -> Unit)? = null
    internal var onOverlayHidden: (() -> Unit)? = null

    fun canDrawOverlays(): Boolean {
        return permissionChecker?.invoke() ?: Settings.canDrawOverlays(context)
    }

    /**
     * Reconciles all currently visible interactive windows against the Uninstall Guard rules.
     * Must be called during an active Strict Mode session.
     *
     * Returns true if an uninstall flow for Zunesha was detected and intercepted.
     */
    fun reconcileWindows(
        windows: List<AccessibilityWindowInfo>,
        session: FocusSession
    ): Boolean {
        if (!session.isActive || !session.strictMode) {
            hideProtectionOverlay()
            return false
        }

        if (windows.isEmpty()) {
            hideProtectionOverlay()
            return false
        }

        // Diagnostic DEBUG-only logging for physical flow investigation
        if (BuildConfig.DEBUG) {
            for (window in windows) {
                val winBounds = Rect()
                try {
                    window.getBoundsInScreen(winBounds)
                } catch (e: Exception) {
                    // ignore
                }
                val winPkg = try {
                    window.root?.packageName?.toString()
                } catch (e: Exception) {
                    null
                }
                val winTitle = try {
                    window.title?.toString()
                } catch (e: Exception) {
                    null
                }
                val displayId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    try {
                        window.displayId
                    } catch (e: Exception) {
                        -1
                    }
                } else {
                    -1
                }
                Log.d(
                    TAG,
                    "DEBUG_FLOW: window id=${window.id}, type=${window.type}, pkg=$winPkg, title='$winTitle', active=${window.isActive}, focused=${window.isFocused}, displayId=$displayId, bounds=$winBounds"
                )
            }
        }

        var detectedResult: UninstallDetectionResult? = null
        for (window in windows) {
            val result = detectionEngine.evaluateWindow(window)
            if (result.isZuneshaUninstallFlow) {
                detectedResult = result
                break
            }
        }

        if (detectedResult != null) {
            Log.i(
                TAG,
                "Zunesha uninstall flow intercepted! Reason: ${detectedResult.matchedReason}, bounds=${detectedResult.bounds}"
            )
            showProtectionOverlay(
                targetWindowId = detectedResult.windowId,
                bounds = detectedResult.bounds,
                session = session
            )
            return true
        } else {
            // No uninstall attempt currently detected on screen
            if (isGuardOverlayShowing) {
                hideProtectionOverlay()
            }
            return false
        }
    }

    /**
     * Displays the protection overlay above the detected uninstall confirmation UI.
     * Intercepts all touches to prevent uninstall controls from receiving interactions.
     *
     * Tries Android 14+ [AccessibilityService.attachAccessibilityOverlayToWindow] when possible,
     * falling back to [WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY].
     */
    fun showProtectionOverlay(
        targetWindowId: Int,
        bounds: Rect,
        session: FocusSession
    ): Boolean {
        if (!canDrawOverlays()) {
            Log.w(TAG, "Cannot show Uninstall Guard overlay: overlay permission not granted")
            return false
        }

        if (bounds.width() <= 0 || bounds.height() <= 0) {
            bounds.set(0, 0, 1080, 2400)
        }

        // If overlay is already showing for the same window and bounds, keep it unless compact mode changed
        val existingView = overlayView
        val existingParams = layoutParams
        if (existingView != null && isGuardOverlayShowing) {
            if (currentProtectedBounds == bounds && attachedWindowId == targetWindowId) {
                return true
            }
            val compactThreshold = dpToPx(640)
            val wasCompact = currentProtectedBounds.height() in 1 until compactThreshold
            val isCompactNow = bounds.height() in 1 until compactThreshold
            if (existingParams != null && wasCompact == isCompactNow) {
                currentProtectedBounds = Rect(bounds)
                existingParams.x = bounds.left
                existingParams.y = bounds.top
                existingParams.width = bounds.width()
                existingParams.height = bounds.height()
                try {
                    windowManager.updateViewLayout(existingView, existingParams)
                    return true
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to update existing overlay layout: ${e.message}")
                }
            }
        }

        hideProtectionOverlay()

        val view = buildProtectionOverlayView(session, bounds)

        val candidateTypes = if (accessibilityService != null) {
            listOf(
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            )
        } else {
            listOf(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
        }

        for (windowType in candidateTypes) {
            val params = WindowManager.LayoutParams(
                bounds.width(),
                bounds.height(),
                windowType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = bounds.left
                y = bounds.top
                title = OVERLAY_WINDOW_TITLE
            }

            try {
                windowManager.addView(view, params)
                overlayView = view
                layoutParams = params
                attachedWindowId = targetWindowId
                currentProtectedBounds = Rect(bounds)
                currentOverlayType = windowType
                isGuardOverlayShowing = true
                onOverlayShown?.invoke(bounds)
                Log.i(TAG, "Attached Uninstall Guard overlay via WindowManager with type $windowType at $bounds")
                return true
            } catch (e: Exception) {
                Log.w(TAG, "Failed to add Uninstall Guard overlay with type $windowType: ${e.message}")
            }
        }

        overlayView = null
        layoutParams = null
        attachedWindowId = -1
        currentOverlayType = 0
        isGuardOverlayShowing = false
        return false
    }

    /**
     * Removes the Uninstall Guard overlay from the screen.
     */
    fun hideProtectionOverlay() {
        val view = overlayView ?: return
        try {
            windowManager.removeView(view)
            Log.i(TAG, "Removed Uninstall Guard overlay")
        } catch (e: Exception) {
            Log.w(TAG, "Error removing Uninstall Guard overlay: ${e.message}")
        } finally {
            overlayView = null
            layoutParams = null
            attachedWindowId = -1
            currentProtectedBounds = Rect()
            currentOverlayType = 0
            isGuardOverlayShowing = false
            onOverlayHidden?.invoke()
        }
    }

    /**
     * Builds the protection overlay view.
     * - Fully opaque background so underlying buttons/dialogs are never visible through the guard.
     * - Consumes all touch events so underlying controls cannot be clicked.
     * - Pins "Return to Home Screen" in a bottom footer outside the ScrollView so it remains visible
     *   and clickable even in short dialog bounds or large font scales.
     * - Adapts padding and header icon sizes for compact dialog windows.
     */
    internal fun buildProtectionOverlayView(
        session: FocusSession,
        bounds: Rect = Rect(0, 0, 1080, 2400)
    ): View {
        val isCompact = bounds.height() in 1 until dpToPx(640)
        val isUltraCompact = bounds.height() in 1 until dpToPx(440)
        val outerPadH = dpToPx(if (isCompact) 16 else 24)
        val outerPadV = dpToPx(if (isCompact) 12 else 24)

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            // Fully opaque deep slate protective canvas (no underlying buttons visible)
            setBackgroundColor(Color.rgb(15, 23, 42))
            isClickable = true
            isFocusable = true
            // Intercept all background touch events
            setOnTouchListener { _, _ -> true }
        }

        val scrollView = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            isFillViewport = true
        }

        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(outerPadH, outerPadV, outerPadH, dpToPx(if (isCompact) 8 else 16))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.CENTER
            }
        }

        // Shield / Security Icon Container (hidden only in ultra-compact bounds to preserve text room)
        if (!isUltraCompact) {
            val iconContainer = FrameLayout(context).apply {
                val size = dpToPx(if (isCompact) 44 else 72)
                layoutParams = LinearLayout.LayoutParams(size, size).apply {
                    bottomMargin = dpToPx(if (isCompact) 8 else 16)
                }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.argb(40, 239, 68, 68)) // Subtle red shield halo
                }
            }

            val iconView = ImageView(context).apply {
                val iconSize = dpToPx(if (isCompact) 24 else 40)
                layoutParams = FrameLayout.LayoutParams(iconSize, iconSize).apply {
                    gravity = Gravity.CENTER
                }
                try {
                    setImageDrawable(ContextCompat.getDrawable(context, android.R.drawable.ic_lock_lock))
                } catch (e: Exception) {
                    // fallback
                }
                setColorFilter(Color.rgb(239, 68, 68))
            }
            iconContainer.addView(iconView)
            content.addView(iconContainer)
        }

        // Title: "Zunesha is protected"
        val titleView = TextView(context).apply {
            text = context.getString(R.string.uninstall_guard_title)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isCompact) 18f else 22f)
            paint.isFakeBoldText = true
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dpToPx(if (isCompact) 4 else 8)
            }
        }
        content.addView(titleView)

        // Subtitle: "Uninstall protection is active while Strict Mode is running."
        val subtitleView = TextView(context).apply {
            text = context.getString(R.string.uninstall_guard_subtitle)
            setTextColor(Color.rgb(203, 213, 225)) // Slate 300
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isCompact) 13f else 15f)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dpToPx(if (isCompact) 8 else 12)
            }
        }
        content.addView(subtitleView)

        // Detail Message Card
        val messageCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val padInner = dpToPx(if (isCompact) 10 else 14)
            setPadding(padInner, padInner, padInner, padInner)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpToPx(12).toFloat()
                setColor(Color.rgb(30, 41, 59))
                setStroke(dpToPx(1), Color.rgb(71, 85, 105))
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val messageText = TextView(context).apply {
            text = context.getString(R.string.uninstall_guard_message)
            setTextColor(Color.rgb(248, 113, 113)) // Red-400 accent
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isCompact) 13f else 14f)
            gravity = Gravity.CENTER
        }
        messageCard.addView(messageText)

        val remainingSecs = session.remainingSeconds
        if (remainingSecs > 0) {
            val mins = remainingSecs / 60
            val secs = remainingSecs % 60
            val timerText = TextView(context).apply {
                text = String.format("Remaining time: %02d:%02d", mins, secs)
                setTextColor(Color.rgb(148, 163, 184))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isCompact) 12f else 13f)
                gravity = Gravity.CENTER
                setPadding(0, dpToPx(4), 0, 0)
            }
            messageCard.addView(timerText)
        }

        content.addView(messageCard)
        scrollView.addView(content)
        root.addView(scrollView)

        // Pinned Footer outside ScrollView so "Return to Home Screen" is never clipped
        val footer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(outerPadH, dpToPx(if (isCompact) 8 else 12), outerPadH, outerPadV)
            setBackgroundColor(Color.rgb(15, 23, 42))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        // Safe Navigation Action: "Return to Home Screen"
        val returnHomeButton = Button(context).apply {
            tag = "uninstall_guard_return_home_button"
            text = "Return to Home Screen"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isCompact) 14f else 15f)
            isAllCaps = false
            minimumHeight = dpToPx(48)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpToPx(10).toFloat()
                setColor(Color.rgb(37, 99, 235)) // Blue primary
            }
            setOnClickListener {
                // 1. Trigger Home via accessibility global action if available
                var homeTriggered = false
                if (accessibilityService != null) {
                    try {
                        homeTriggered = accessibilityService.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed performGlobalAction HOME: ${e.message}")
                    }
                }
                // 2. Fallback to Home Intent
                if (!homeTriggered) {
                    try {
                        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                            addCategory(Intent.CATEGORY_HOME)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(homeIntent)
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to start HOME intent: ${e.message}")
                    }
                }
                // 3. Keep overlay visible during transition so underlying uninstall buttons are NEVER exposed.
                // ReconcileWindows will naturally hide the overlay once the launcher window appears.
                // Post a delayed dismissal as fallback.
                postDelayed({
                    if (isGuardOverlayShowing) {
                        hideProtectionOverlay()
                    }
                }, 800L)
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        footer.addView(returnHomeButton)
        root.addView(footer)
        return root
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * context.resources.displayMetrics.density).toInt()
    }
}
