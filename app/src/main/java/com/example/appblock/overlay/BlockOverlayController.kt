package com.example.appblock.overlay

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.appblock.model.FocusSession

/**
 * Manages the window-level blocking overlay using accessibility/application overlays.
 *
 * Responsibilities:
 * - Covers blocked application windows in split-screen, floating, and pop-up modes.
 * - Sized and positioned to the exact screen bounds of the blocked window.
 * - Prefers [WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY] when attached from an
 *   [AccessibilityService] so the overlay does not occlude the underlying target in
 *   `getWindows()` and trigger a show/hide flicker loop, falling back to
 *   [WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY] when needed.
 * - Intercepts and consumes all touch inputs to prevent interaction with the underlying app.
 * - Synchronizes with window movements, divider adjustments, resizing, and natural expiry.
 */
class BlockOverlayController(
    private val context: Context,
    private val windowManager: WindowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager,
    internal var permissionChecker: (() -> Boolean)? = null,
    private val accessibilityService: AccessibilityService? = null
) {

    companion object {
        private const val TAG = "BlockOverlayController"
        const val OVERLAY_TITLE_PREFIX = "AppBlock_WindowOverlay_"
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var overlayView: View? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var currentStrictMode: Boolean = false
    private var currentEndTimeMs: Long = 0L

    var currentBlockedPackage: String? = null
        private set
    var currentBounds: Rect = Rect()
        private set
    var currentOverlayType: Int = 0
        private set
    var isShowing: Boolean = false
        private set

    // Internal hooks for test assertions and expiry reconciliation
    internal var onOverlayShown: ((String, Rect) -> Unit)? = null
    internal var onOverlayUpdated: ((String, Rect) -> Unit)? = null
    internal var onOverlayHidden: (() -> Unit)? = null
    internal var isSessionStillActive: (() -> Boolean)? = null
    internal var onSessionExpired: (() -> Unit)? = null

    private val expiryTickRunnable = object : Runnable {
        override fun run() {
            if (!isShowing) return
            val active = isSessionStillActive?.invoke() ?: (currentEndTimeMs <= 0L || System.currentTimeMillis() < currentEndTimeMs)
            if (!active) {
                Log.i(TAG, "Focus session expired while overlay visible; hiding blocking overlay for $currentBlockedPackage")
                hideOverlay()
                onSessionExpired?.invoke()
                return
            }
            overlayView?.let { updateTimerText(it) }
            mainHandler.postDelayed(this, 1000L)
        }
    }

    /**
     * Checks if the application currently has permission to draw system overlays.
     */
    fun canDrawOverlays(): Boolean {
        return permissionChecker?.invoke() ?: Settings.canDrawOverlays(context)
    }

    /**
     * Displays or updates the blocking overlay over the specified window bounds.
     */
    fun showOrUpdateOverlay(
        packageName: String,
        bounds: Rect,
        session: FocusSession
    ): Boolean {
        if (!canDrawOverlays()) {
            Log.w(TAG, "Cannot show overlay: SYSTEM_ALERT_WINDOW permission not granted")
            return false
        }

        // Validate bounds: Must have positive dimensions
        if (bounds.width() <= 0 || bounds.height() <= 0) {
            Log.w(TAG, "Invalid window bounds for overlay: $bounds")
            return false
        }

        val existingView = overlayView
        val existingParams = layoutParams

        if (existingView != null && existingParams != null && isShowing) {
            val boundsChanged = currentBounds != bounds
            val packageChanged = currentBlockedPackage != packageName
            val strictModeChanged = currentStrictMode != session.strictMode

            currentEndTimeMs = session.endTimeMillis

            if (strictModeChanged) {
                return createAndAttachOverlay(packageName, bounds, session)
            }

            if (!boundsChanged && !packageChanged) {
                updateTimerText(existingView)
                return true
            }

            currentBounds = Rect(bounds)
            currentBlockedPackage = packageName

            existingParams.x = bounds.left
            existingParams.y = bounds.top
            existingParams.width = bounds.width()
            existingParams.height = bounds.height()
            existingParams.title = "$OVERLAY_TITLE_PREFIX$packageName"

            try {
                windowManager.updateViewLayout(existingView, existingParams)
                updateOverlayContent(existingView, packageName, session)
                onOverlayUpdated?.invoke(packageName, bounds)
                Log.d(TAG, "Updated overlay layout for $packageName at $bounds (boundsChanged=$boundsChanged, packageChanged=$packageChanged)")
                return true
            } catch (e: Exception) {
                Log.e(TAG, "Failed to update overlay view layout: ${e.message}", e)
                hideOverlay()
            }
        }

        // Create a new overlay
        return createAndAttachOverlay(packageName, bounds, session)
    }

    private fun buildLayoutParams(windowType: Int, packageName: String, bounds: Rect): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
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
            title = "$OVERLAY_TITLE_PREFIX$packageName"
        }
    }

    private fun createAndAttachOverlay(
        packageName: String,
        bounds: Rect,
        session: FocusSession
    ): Boolean {
        hideOverlay()

        val view = buildOverlayView(packageName, session)
        val candidateTypes = if (accessibilityService != null) {
            listOf(
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            )
        } else {
            listOf(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
        }

        for (windowType in candidateTypes) {
            val params = buildLayoutParams(windowType, packageName, bounds)
            try {
                windowManager.addView(view, params)
                overlayView = view
                layoutParams = params
                currentBlockedPackage = packageName
                currentBounds = Rect(bounds)
                currentOverlayType = windowType
                currentStrictMode = session.strictMode
                currentEndTimeMs = session.endTimeMillis
                isShowing = true
                updateTimerText(view)
                mainHandler.removeCallbacks(expiryTickRunnable)
                mainHandler.postDelayed(expiryTickRunnable, 1000L)
                onOverlayShown?.invoke(packageName, bounds)
                Log.i(TAG, "Attached blocking overlay for $packageName with type $windowType at $bounds")
                return true
            } catch (e: Exception) {
                Log.w(TAG, "Failed to attach overlay window with type $windowType: ${e.message}")
            }
        }

        overlayView = null
        layoutParams = null
        currentBlockedPackage = null
        currentBounds = Rect()
        currentOverlayType = 0
        currentStrictMode = false
        currentEndTimeMs = 0L
        isShowing = false
        return false
    }

    /**
     * Removes the blocking overlay if currently attached.
     */
    fun hideOverlay() {
        mainHandler.removeCallbacks(expiryTickRunnable)
        val view = overlayView ?: run {
            currentBlockedPackage = null
            currentBounds = Rect()
            currentOverlayType = 0
            currentStrictMode = false
            currentEndTimeMs = 0L
            isShowing = false
            return
        }
        try {
            windowManager.removeView(view)
            Log.i(TAG, "Removed blocking overlay for $currentBlockedPackage")
        } catch (e: Exception) {
            Log.w(TAG, "Error removing overlay view: ${e.message}")
        } finally {
            overlayView = null
            layoutParams = null
            currentBlockedPackage = null
            currentBounds = Rect()
            currentOverlayType = 0
            currentStrictMode = false
            currentEndTimeMs = 0L
            isShowing = false
            onOverlayHidden?.invoke()
        }
    }

    /**
     * Constructs the overlay view hierarchy. Intercepts all touches.
     */
    private fun buildOverlayView(packageName: String, session: FocusSession): View {
        val root = FrameLayout(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            // Solid fully opaque background to ensure the app underneath is completely obscured
            setBackgroundColor(Color.rgb(18, 18, 22))
            isClickable = true
            isFocusable = true
            // Intercept all touch events so touches do NOT reach Instagram / blocked app underneath
            setOnTouchListener { _, _ -> true }
        }

        val scrollView = ScrollView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            isFillViewport = true
        }

        val contentLayout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            val pad = dpToPx(16)
            setPadding(pad, pad, pad, pad)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.CENTER
            }
        }

        // App Icon container
        val iconView = ImageView(context).apply {
            id = View.generateViewId()
            val size = dpToPx(56)
            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                bottomMargin = dpToPx(12)
            }
            try {
                val pm = context.packageManager
                val appInfo = pm.getApplicationInfo(packageName, 0)
                setImageDrawable(pm.getApplicationIcon(appInfo))
            } catch (e: Exception) {
                // Default fallback icon
                setImageDrawable(ContextCompat.getDrawable(context, android.R.drawable.ic_secure))
            }
        }
        contentLayout.addView(iconView)

        // "App Blocked" Title
        val titleView = TextView(context).apply {
            text = "App Blocked"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            paint.isFakeBoldText = true
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dpToPx(6)
            }
        }
        contentLayout.addView(titleView)

        // Subtitle / App Name
        val subtitleView = TextView(context).apply {
            tag = "overlay_app_label"
            val appLabel = resolveAppLabel(packageName)
            text = "$appLabel is blocked during this focus session"
            setTextColor(Color.argb(220, 200, 200, 210))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dpToPx(8)
            }
        }
        contentLayout.addView(subtitleView)

        val timerView = TextView(context).apply {
            tag = "overlay_timer_text"
            text = formatRemainingText(session.endTimeMillis)
            setTextColor(Color.rgb(148, 163, 184))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dpToPx(12)
            }
        }
        contentLayout.addView(timerView)

        // Strict Mode Card
        if (session.strictMode) {
            val strictCard = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                val cardPadH = dpToPx(12)
                val cardPadV = dpToPx(8)
                setPadding(cardPadH, cardPadV, cardPadH, cardPadV)
                background = GradientDrawable().apply {
                    cornerRadius = dpToPx(8).toFloat()
                    setColor(Color.argb(50, 220, 50, 50))
                    setStroke(dpToPx(1), Color.argb(120, 240, 80, 80))
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dpToPx(16)
                }
            }

            val strictText = TextView(context).apply {
                text = "Strict Mode Active\nNo early exit permitted"
                setTextColor(Color.rgb(255, 180, 180))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                gravity = Gravity.CENTER
            }
            strictCard.addView(strictText)
            contentLayout.addView(strictCard)
        }

        // Return Home Action Button
        val homeButton = Button(context).apply {
            tag = "overlay_return_home_button"
            text = "Return to Home"
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                cornerRadius = dpToPx(24).toFloat()
                setColor(Color.rgb(58, 100, 220))
            }
            val btnPadH = dpToPx(20)
            val btnPadV = dpToPx(10)
            setPadding(btnPadH, btnPadV, btnPadH, btnPadV)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                triggerHomeNavigation()
            }
        }
        contentLayout.addView(homeButton)

        scrollView.addView(contentLayout)
        root.addView(scrollView)
        return root
    }

    private fun triggerHomeNavigation() {
        var homeTriggered = false
        if (accessibilityService != null) {
            try {
                homeTriggered = accessibilityService.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
            } catch (e: Exception) {
                Log.w(TAG, "Failed performGlobalAction HOME: ${e.message}")
            }
        }
        if (!homeTriggered) {
            try {
                val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_HOME)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(homeIntent)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to start HOME intent from overlay: ${e.message}", e)
            }
        }
    }

    private fun updateOverlayContent(view: View, packageName: String, session: FocusSession) {
        val labelView = view.findViewWithTag<TextView>("overlay_app_label")
        if (labelView != null) {
            val appLabel = resolveAppLabel(packageName)
            labelView.text = "$appLabel is blocked during this focus session"
        }
        updateTimerText(view)
    }

    private fun updateTimerText(view: View) {
        val timerView = view.findViewWithTag<TextView>("overlay_timer_text") ?: return
        timerView.text = formatRemainingText(currentEndTimeMs)
    }

    private fun formatRemainingText(endTimeMs: Long): String {
        val remainingSec = if (endTimeMs > 0L) {
            ((endTimeMs - System.currentTimeMillis()).coerceAtLeast(0L) + 999L) / 1000L
        } else {
            0L
        }
        return String.format("Remaining time: %02d:%02d", remainingSec / 60L, remainingSec % 60L)
    }

    private fun resolveAppLabel(packageName: String): String {
        return try {
            val pm = context.packageManager
            val info = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(info).toString()
        } catch (e: Exception) {
            packageName
        }
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * context.resources.displayMetrics.density).toInt()
    }
}
