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
import android.view.MotionEvent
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
import java.util.Locale

/**
 * Result of evaluating whether an interactive window represents a protected flow.
 * System settings, Accessibility settings, and app uninstall flows are NOT intercepted at runtime
 * to preserve user device control, UPI/banking safety, and Google Play policy compliance.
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
 * Legacy-compatible detection helper retained with strict non-interference guarantees:
 * - Zero AccessibilityNodeInfo hierarchy traversal.
 * - Does NOT intercept Android Settings, Accessibility settings, App Info, or system uninstall flows.
 */
class UninstallDetectionEngine(
    private val targetPackageName: String,
    private val targetAppName: String,
    private val defaultLauncherPackage: String? = null
) {
    companion object {
        val KNOWN_APP_INFO_TITLES = setOf(
            "app info",
            "application info",
            "app details",
            "app-info"
        )
    }

    /**
     * Evaluates an [AccessibilityWindowInfo]. Always returns [UninstallDetectionResult.isZuneshaUninstallFlow] = false
     * so Android System Settings, Accessibility settings, App Info, and uninstall dialogs are never blocked.
     */
    fun evaluateWindow(window: AccessibilityWindowInfo): UninstallDetectionResult {
        val windowId = window.id
        val bounds = Rect()
        try {
            window.getBoundsInScreen(bounds)
        } catch (_: Exception) {
            // ignore
        }
        val windowTitle = try {
            window.title?.toString()
        } catch (_: Exception) {
            null
        }
        return UninstallDetectionResult(
            isZuneshaUninstallFlow = false,
            windowId = windowId,
            packageName = "",
            windowTitle = windowTitle,
            bounds = bounds,
            matchedReason = null
        )
    }

    internal fun isAppInfoWindowTitle(windowTitle: String?): Boolean {
        val normalized = windowTitle?.trim()?.lowercase(Locale.US) ?: return false
        return KNOWN_APP_INFO_TITLES.contains(normalized)
    }

    /**
     * Always returns false: Zunesha does not intercept Android Settings, Accessibility settings,
     * or app uninstall confirmation flows.
     */
    @Suppress("UNUSED_PARAMETER")
    fun isUninstallAttemptForTarget(packageName: String, windowTitle: String?): Boolean = false
}

/**
 * Retired system-interception overlay controller.
 *
 * System Settings, Accessibility Settings, App Info, and uninstall flow interception has been
 * disabled to preserve user control, avoid Accessibility/UPI security conflicts, and align with
 * Google Play policy. [reconcileWindows] always ensures any stale overlay is dismissed and returns false.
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

    private var overlayView: View? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var attachedWindowId: Int = -1

    var isGuardOverlayShowing: Boolean = false
        private set
    var currentProtectedBounds: Rect = Rect()
        private set
    var currentOverlayType: Int = 0
        private set

    internal var onOverlayShown: ((Rect) -> Unit)? = null
    internal var onOverlayHidden: (() -> Unit)? = null

    fun canDrawOverlays(): Boolean {
        return permissionChecker?.invoke() ?: Settings.canDrawOverlays(context)
    }

    /**
     * Always hides any overlay and returns false. Zunesha never intercepts Android Settings,
     * Accessibility Settings, App Info, or system uninstall flows.
     */
    @Suppress("UNUSED_PARAMETER")
    fun reconcileWindows(
        windows: List<AccessibilityWindowInfo>,
        session: FocusSession
    ): Boolean {
        if (isGuardOverlayShowing) {
            hideProtectionOverlay()
        }
        return false
    }

    /**
     * Displays the protection overlay (API 24+ safe) when explicitly invoked in unit tests.
     * Not invoked automatically by [AppBlockAccessibilityService] or [reconcileWindows].
     */
    fun showProtectionOverlay(
        targetWindowId: Int,
        bounds: Rect,
        session: FocusSession
    ): Boolean {
        if (!canDrawOverlays()) {
            if (BuildConfig.DEBUG) Log.w(TAG, "Cannot show overlay: overlay permission not granted")
            return false
        }

        val resolvedBounds = if (bounds.width() > 0 && bounds.height() > 0) {
            Rect(bounds)
        } else {
            resolveDefaultDisplayBounds()
        }

        val existingView = overlayView
        val existingParams = layoutParams
        if (existingView != null && isGuardOverlayShowing) {
            if (currentProtectedBounds == resolvedBounds && attachedWindowId == targetWindowId) {
                return true
            }
            val compactThreshold = dpToPx(640)
            val wasCompact = currentProtectedBounds.height() in 1 until compactThreshold
            val isCompactNow = resolvedBounds.height() in 1 until compactThreshold
            if (existingParams != null && wasCompact == isCompactNow) {
                currentProtectedBounds = Rect(resolvedBounds)
                existingParams.x = resolvedBounds.left
                existingParams.y = resolvedBounds.top
                existingParams.width = resolvedBounds.width()
                existingParams.height = resolvedBounds.height()
                try {
                    windowManager.updateViewLayout(existingView, existingParams)
                    return true
                } catch (e: Exception) {
                    if (BuildConfig.DEBUG) Log.w(TAG, "Failed to update existing overlay layout: ${e.message}")
                }
            }
        }

        hideProtectionOverlay()

        val view = buildProtectionOverlayView(session, resolvedBounds)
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
            val params = WindowManager.LayoutParams(
                resolvedBounds.width(),
                resolvedBounds.height(),
                windowType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = resolvedBounds.left
                y = resolvedBounds.top
                title = OVERLAY_WINDOW_TITLE
            }

            try {
                windowManager.addView(view, params)
                overlayView = view
                layoutParams = params
                attachedWindowId = targetWindowId
                currentProtectedBounds = Rect(resolvedBounds)
                currentOverlayType = windowType
                isGuardOverlayShowing = true
                onOverlayShown?.invoke(resolvedBounds)
                if (BuildConfig.DEBUG) Log.d(TAG, "Attached overlay via WindowManager with type $windowType")
                return true
            } catch (e: Exception) {
                if (BuildConfig.DEBUG) Log.w(TAG, "Failed to add overlay with type $windowType: ${e.message}")
            }
        }

        overlayView = null
        layoutParams = null
        attachedWindowId = -1
        currentOverlayType = 0
        isGuardOverlayShowing = false
        return false
    }

    fun hideProtectionOverlay() {
        val view = overlayView ?: return
        try {
            windowManager.removeView(view)
            if (BuildConfig.DEBUG) Log.d(TAG, "Removed protection overlay")
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) Log.w(TAG, "Error removing protection overlay: ${e.message}")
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

    internal fun buildProtectionOverlayView(
        session: FocusSession,
        bounds: Rect = resolveDefaultDisplayBounds()
    ): View {
        val isCompact = bounds.height() in 1 until dpToPx(640)
        val isUltraCompact = bounds.height() in 1 until dpToPx(440)
        val outerPadH = dpToPx(if (isCompact) 16 else 24)
        val outerPadV = dpToPx(if (isCompact) 12 else 24)

        val root = object : LinearLayout(context) {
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
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.rgb(15, 23, 42))
            isClickable = true
            isFocusable = true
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

        if (!isUltraCompact) {
            val iconContainer = FrameLayout(context).apply {
                val size = dpToPx(if (isCompact) 44 else 72)
                layoutParams = LinearLayout.LayoutParams(size, size).apply {
                    bottomMargin = dpToPx(if (isCompact) 8 else 16)
                }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.argb(40, 239, 68, 68))
                }
            }

            val iconView = ImageView(context).apply {
                val iconSize = dpToPx(if (isCompact) 24 else 40)
                layoutParams = FrameLayout.LayoutParams(iconSize, iconSize).apply {
                    gravity = Gravity.CENTER
                }
                try {
                    setImageDrawable(ContextCompat.getDrawable(context, android.R.drawable.ic_lock_lock))
                } catch (_: Exception) {
                    // fallback
                }
                setColorFilter(Color.rgb(239, 68, 68))
            }
            iconContainer.addView(iconView)
            content.addView(iconContainer)
        }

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

        val subtitleView = TextView(context).apply {
            text = context.getString(R.string.uninstall_guard_subtitle)
            setTextColor(Color.rgb(203, 213, 225))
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
            setTextColor(Color.rgb(248, 113, 113))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isCompact) 13f else 14f)
            gravity = Gravity.CENTER
        }
        messageCard.addView(messageText)

        val remainingSecs = session.remainingSeconds
        if (remainingSecs > 0) {
            val mins = remainingSecs / 60
            val secs = remainingSecs % 60
            val timerText = TextView(context).apply {
                text = String.format(Locale.US, "Remaining time: %02d:%02d", mins, secs)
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

        val footer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(outerPadH, dpToPx(if (isCompact) 8 else 12), outerPadH, outerPadV)
            setBackgroundColor(Color.rgb(15, 23, 42))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val returnHomeButton = Button(context).apply {
            tag = "uninstall_guard_return_home_button"
            text = context.getString(R.string.overlay_return_home_screen)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isCompact) 14f else 15f)
            isAllCaps = false
            minimumHeight = dpToPx(48)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpToPx(10).toFloat()
                setColor(Color.rgb(37, 99, 235))
            }
            setOnClickListener {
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
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(homeIntent)
                    } catch (e: Exception) {
                        if (BuildConfig.DEBUG) Log.e(TAG, "Failed to start HOME intent: ${e.message}")
                    }
                }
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

    private fun resolveDefaultDisplayBounds(): Rect {
        val dm = try {
            context.resources?.displayMetrics
        } catch (_: Exception) {
            null
        }
        val width = dm?.widthPixels?.takeIf { it > 0 } ?: 1080
        val height = dm?.heightPixels?.takeIf { it > 0 } ?: 2400
        return Rect(0, 0, width, height)
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * context.resources.displayMetrics.density).toInt()
    }
}
