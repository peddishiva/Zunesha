package com.example.appblock.overlay

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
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
import android.view.MotionEvent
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
import com.example.BuildConfig
import com.example.R
import com.example.appblock.data.AppRepository
import com.example.appblock.model.BlockReason
import com.example.appblock.model.DailyLimitEvaluation
import com.example.appblock.model.FocusSession
import com.example.appblock.model.SessionMode
import java.util.Locale

/**
 * Manages the optional window-level blocking overlay using accessibility/application overlays.
 * Covers blocked application windows when optional overlay permission is granted.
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

        @android.annotation.SuppressLint("InlinedApi")
        internal fun resolveFallbackOverlayWindowType(sdkInt: Int = Build.VERSION.SDK_INT): Int {
            return if (sdkInt >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var overlayView: View? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var currentStrictMode: Boolean = false
    private var currentEndTimeMs: Long = 0L
    private var currentMode: SessionMode = SessionMode.COUNTDOWN
    private var currentSegmentStartMs: Long = 0L
    private var currentAccumulatedFocusMs: Long = 0L
    private var currentBlockReason: BlockReason = BlockReason.FOCUS_SESSION

    var currentBlockedPackage: String? = null
        private set
    var currentBounds: Rect = Rect()
        private set
    var currentOverlayType: Int = 0
        private set
    var isShowing: Boolean = false
        private set

    internal var onOverlayShown: ((String, Rect) -> Unit)? = null
    internal var onOverlayUpdated: ((String, Rect) -> Unit)? = null
    internal var onOverlayHidden: (() -> Unit)? = null
    internal var isSessionStillActive: (() -> Boolean)? = null
    internal var isProtectedAppInForeground: (() -> Boolean)? = null
    internal var onSessionExpired: (() -> Unit)? = null
    internal var onEmergencyAccessRequested: ((String) -> Unit)? = null

    private val expiryTickRunnable = object : Runnable {
        override fun run() {
            if (!isShowing) return
            if (isProtectedAppInForeground?.invoke() == true) {
                hideOverlay()
                return
            }
            if (currentBlockReason == BlockReason.FOCUS_SESSION) {
                val active = isSessionStillActive?.invoke()
                    ?: (currentMode == SessionMode.STOPWATCH || currentEndTimeMs <= 0L || System.currentTimeMillis() < currentEndTimeMs)
                if (!active) {
                    if (BuildConfig.DEBUG) Log.d(TAG, "Focus block ended while overlay visible; hiding blocking overlay")
                    hideOverlay()
                    onSessionExpired?.invoke()
                    return
                }
                overlayView?.let { updateTimerText(it) }
            }
            mainHandler.postDelayed(this, 1000L)
        }
    }

    fun canDrawOverlays(): Boolean {
        return permissionChecker?.invoke() ?: Settings.canDrawOverlays(context)
    }

    fun showOrUpdateOverlay(
        packageName: String,
        bounds: Rect,
        session: FocusSession,
        dailyLimitEvaluation: DailyLimitEvaluation? = null
    ): Boolean {
        if (AppRepository.isNeverBlockablePackage(packageName, context.packageName) ||
            isProtectedAppInForeground?.invoke() == true
        ) {
            hideOverlay()
            return false
        }

        if (!canDrawOverlays()) {
            if (BuildConfig.DEBUG) Log.w(TAG, "Cannot show overlay: overlay permission not granted")
            return false
        }

        if (bounds.width() <= 0 || bounds.height() <= 0) {
            if (BuildConfig.DEBUG) Log.w(TAG, "Invalid window bounds for overlay: $bounds")
            return false
        }

        val targetReason = if (dailyLimitEvaluation != null && !dailyLimitEvaluation.blockedByFocusSession) {
            BlockReason.DAILY_LIMIT
        } else {
            BlockReason.FOCUS_SESSION
        }

        val existingView = overlayView
        val existingParams = layoutParams

        if (existingView != null && existingParams != null && isShowing) {
            val boundsChanged = currentBounds != bounds
            val packageChanged = currentBlockedPackage != packageName
            val strictModeChanged = currentStrictMode != session.strictMode
            val reasonChanged = currentBlockReason != targetReason
            val modeChanged = currentMode != session.mode

            currentEndTimeMs = session.endTimeMillis
            currentSegmentStartMs = session.activeSegmentStartMillis
            currentAccumulatedFocusMs = session.accumulatedFocusMillis

            if (strictModeChanged || reasonChanged || modeChanged) {
                return createAndAttachOverlay(packageName, bounds, session, targetReason, dailyLimitEvaluation)
            }

            if (!boundsChanged && !packageChanged) {
                if (targetReason == BlockReason.FOCUS_SESSION) {
                    updateTimerText(existingView)
                }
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
                updateOverlayContent(existingView, packageName, targetReason, dailyLimitEvaluation)
                onOverlayUpdated?.invoke(packageName, bounds)
                if (BuildConfig.DEBUG) Log.d(TAG, "Updated overlay layout for $packageName at $bounds")
                return true
            } catch (e: Exception) {
                if (BuildConfig.DEBUG) Log.e(TAG, "Failed to update overlay view layout: ${e.message}", e)
                hideOverlay()
            }
        }

        return createAndAttachOverlay(packageName, bounds, session, targetReason, dailyLimitEvaluation)
    }

    internal fun buildLayoutParams(windowType: Int, packageName: String, bounds: Rect): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            bounds.width(),
            bounds.height(),
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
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
        session: FocusSession,
        reason: BlockReason,
        dailyLimitEvaluation: DailyLimitEvaluation?
    ): Boolean {
        hideOverlay()

        val view = buildOverlayView(packageName, session, reason, dailyLimitEvaluation)
        val fallbackType = resolveFallbackOverlayWindowType()
        val candidateTypes = if (accessibilityService != null) {
            listOf(
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                fallbackType
            )
        } else {
            listOf(fallbackType)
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
                currentMode = session.mode
                currentBlockReason = reason
                currentEndTimeMs = session.endTimeMillis
                currentSegmentStartMs = session.activeSegmentStartMillis
                currentAccumulatedFocusMs = session.accumulatedFocusMillis
                isShowing = true
                if (reason == BlockReason.FOCUS_SESSION) {
                    updateTimerText(view)
                }
                mainHandler.removeCallbacks(expiryTickRunnable)
                mainHandler.postDelayed(expiryTickRunnable, 1000L)
                onOverlayShown?.invoke(packageName, bounds)
                if (BuildConfig.DEBUG) {
                    Log.d(TAG, "Attached blocking overlay ($reason) for $packageName with type $windowType at $bounds")
                }
                return true
            } catch (e: Exception) {
                if (BuildConfig.DEBUG) Log.w(TAG, "Failed to attach overlay window with type $windowType: ${e.message}")
            }
        }

        resetState()
        return false
    }

    fun hideOverlay() {
        mainHandler.removeCallbacks(expiryTickRunnable)
        val view = overlayView ?: run {
            resetState()
            return
        }
        try {
            windowManager.removeView(view)
            if (BuildConfig.DEBUG) Log.d(TAG, "Removed blocking overlay")
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) Log.w(TAG, "Error removing overlay view: ${e.message}")
        } finally {
            resetState()
            onOverlayHidden?.invoke()
        }
    }

    private fun resetState() {
        overlayView = null
        layoutParams = null
        currentBlockedPackage = null
        currentBounds = Rect()
        currentOverlayType = 0
        currentStrictMode = false
        currentEndTimeMs = 0L
        currentSegmentStartMs = 0L
        currentAccumulatedFocusMs = 0L
        currentMode = SessionMode.COUNTDOWN
        currentBlockReason = BlockReason.FOCUS_SESSION
        isShowing = false
    }

    private fun buildOverlayView(
        packageName: String,
        session: FocusSession,
        reason: BlockReason,
        dailyLimitEvaluation: DailyLimitEvaluation?
    ): View {
        val root = object : FrameLayout(context) {
            override fun onTouchEvent(event: MotionEvent?): Boolean {
                if (event?.action == MotionEvent.ACTION_UP) {
                    performClick()
                }
                return true
            }

            override fun performClick(): Boolean {
                super.performClick()
                return true
            }
        }.apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.rgb(18, 18, 22))
            isClickable = true
            isFocusable = true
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
            } catch (_: Exception) {
                setImageDrawable(ContextCompat.getDrawable(context, android.R.drawable.ic_secure))
            }
        }
        contentLayout.addView(iconView)

        val titleView = TextView(context).apply {
            text = if (reason == BlockReason.DAILY_LIMIT) "Daily Limit Reached" else "App Blocked"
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

        val subtitleView = TextView(context).apply {
            tag = "overlay_app_label"
            val appLabel = resolveAppLabel(packageName)
            text = if (reason == BlockReason.DAILY_LIMIT && dailyLimitEvaluation != null) {
                val usedMin = (dailyLimitEvaluation.usedMillisToday / 60_000L).toInt()
                "$appLabel reached its ${dailyLimitEvaluation.limit.dailyLimitMinutes} min daily limit (~${usedMin} min used today)"
            } else {
                "$appLabel is blocked during this focus session"
            }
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
            text = if (reason == BlockReason.DAILY_LIMIT) {
                "Resets at midnight (local time)"
            } else {
                formatFocusTimerText(session.mode, session.endTimeMillis, session.activeSegmentStartMillis, session.accumulatedFocusMillis)
            }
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

        if (reason == BlockReason.FOCUS_SESSION && session.strictMode) {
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
                text = context.getString(R.string.overlay_strict_mode_notice)
                setTextColor(Color.rgb(255, 180, 180))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                gravity = Gravity.CENTER
            }
            strictCard.addView(strictText)
            contentLayout.addView(strictCard)
        }

        val homeButton = Button(context).apply {
            tag = "overlay_return_home_button"
            text = context.getString(R.string.overlay_return_home)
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
            ).apply {
                bottomMargin = dpToPx(8)
            }
            setOnClickListener {
                triggerHomeNavigation()
            }
        }
        contentLayout.addView(homeButton)

        if (reason == BlockReason.DAILY_LIMIT &&
            dailyLimitEvaluation != null &&
            !dailyLimitEvaluation.blockedByFocusSession &&
            dailyLimitEvaluation.limit.remainingEmergencyUses() > 0
        ) {
            val emergencyButton = Button(context).apply {
                tag = "overlay_emergency_access_button"
                val mins = dailyLimitEvaluation.limit.emergencyUnlockMinutes
                val left = dailyLimitEvaluation.limit.remainingEmergencyUses()
                text = context.getString(R.string.overlay_emergency_access, mins, left)
                setTextColor(Color.rgb(255, 213, 128))
                background = GradientDrawable().apply {
                    cornerRadius = dpToPx(24).toFloat()
                    setColor(Color.argb(40, 255, 193, 7))
                    setStroke(dpToPx(1), Color.argb(140, 255, 193, 7))
                }
                val btnPadH = dpToPx(16)
                val btnPadV = dpToPx(8)
                setPadding(btnPadH, btnPadV, btnPadH, btnPadV)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                setOnClickListener {
                    onEmergencyAccessRequested?.invoke(packageName)
                }
            }
            contentLayout.addView(emergencyButton)
        }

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
                if (BuildConfig.DEBUG) Log.w(TAG, "Failed performGlobalAction HOME: ${e.message}")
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
                if (BuildConfig.DEBUG) Log.w(TAG, "Failed to start HOME intent from overlay: ${e.message}", e)
            }
        }
    }

    private fun updateOverlayContent(
        view: View,
        packageName: String,
        reason: BlockReason,
        dailyLimitEvaluation: DailyLimitEvaluation?
    ) {
        val labelView = view.findViewWithTag<TextView>("overlay_app_label")
        if (labelView != null) {
            val appLabel = resolveAppLabel(packageName)
            labelView.text = if (reason == BlockReason.DAILY_LIMIT && dailyLimitEvaluation != null) {
                val usedMin = (dailyLimitEvaluation.usedMillisToday / 60_000L).toInt()
                "$appLabel reached its ${dailyLimitEvaluation.limit.dailyLimitMinutes} min daily limit (~${usedMin} min used today)"
            } else {
                "$appLabel is blocked during this focus session"
            }
        }
        if (reason == BlockReason.FOCUS_SESSION) {
            updateTimerText(view)
        }
    }

    private fun updateTimerText(view: View) {
        val timerView = view.findViewWithTag<TextView>("overlay_timer_text") ?: return
        timerView.text = formatFocusTimerText(currentMode, currentEndTimeMs, currentSegmentStartMs, currentAccumulatedFocusMs)
    }

    private fun formatFocusTimerText(
        mode: SessionMode,
        endTimeMs: Long,
        segmentStartMs: Long,
        accumulatedMs: Long
    ): String {
        val now = System.currentTimeMillis()
        if (mode == SessionMode.STOPWATCH) {
            val elapsed = accumulatedMs + if (segmentStartMs > 0L) (now - segmentStartMs).coerceAtLeast(0L) else 0L
            val sec = elapsed / 1000L
            return String.format(Locale.US, "Focus elapsed: %02d:%02d", sec / 60L, sec % 60L)
        }
        val remainingSec = if (endTimeMs > 0L) {
            ((endTimeMs - now).coerceAtLeast(0L) + 999L) / 1000L
        } else {
            0L
        }
        return String.format(Locale.US, "Remaining time: %02d:%02d", remainingSec / 60L, remainingSec % 60L)
    }

    private fun resolveAppLabel(packageName: String): String {
        return try {
            val pm = context.packageManager
            val info = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(info).toString()
        } catch (_: Exception) {
            packageName
        }
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * context.resources.displayMetrics.density).toInt()
    }
}
