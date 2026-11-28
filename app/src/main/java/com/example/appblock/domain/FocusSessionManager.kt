package com.example.appblock.domain

import android.content.Context
import android.util.Log
import com.example.appblock.data.AppRepository
import com.example.appblock.data.BlockPreferences
import com.example.appblock.data.SelectionValidationResult
import com.example.appblock.model.FocusSession
import com.example.appblock.model.SessionStatus
import com.example.appblock.timer.TimerManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * FocusSessionManager is the single domain source of truth for focus session lifecycle.
 * Manages start, cancellation, countdown calculations, persistence, and expiration.
 *
 * Source of truth for timing is [FocusSession.endTimeMillis].
 */
class FocusSessionManager(
    private val context: Context,
    private val preferences: BlockPreferences = BlockPreferences(context),
    private val timerManager: TimerManager = TimerManager(context),
    private val strictModeController: StrictModeController = StrictModeController(),
    private val appRepository: AppRepository = AppRepository(context, preferences)
) {

    companion object {
        private const val TAG = "AppBlock"
    }

    private val _sessionState = MutableStateFlow(preferences.loadSession())
    val sessionState: StateFlow<FocusSession> = _sessionState.asStateFlow()

    init {
        reconcileSessionState()
    }

    /**
     * Returns the current session state, reconciling expired sessions if time has passed.
     */
    fun getCurrentSession(): FocusSession {
        return reconcileSessionState()
    }

    /**
     * Checks if a given package is currently blocked.
     * Consults persisted state and checks whether the session is active and not expired.
     */
    fun isPackageBlocked(packageName: String): Boolean {
        val current = reconcileSessionState()
        return current.isPackageBlocked(packageName)
    }

    /**
     * Checks whether an active focus session is currently running.
     */
    fun isSessionActive(): Boolean {
        return reconcileSessionState().isActive
    }

    /**
     * Starts a new focus session for the specified packages.
     */
    fun startSession(
        packages: Set<String>,
        durationSeconds: Long,
        strictMode: Boolean,
        primaryAppName: String? = null
    ): SessionActionResult {
        if (packages.isEmpty()) {
            return SessionActionResult.Rejected("Please select at least one application to block.")
        }

        if (durationSeconds <= 0L) {
            return SessionActionResult.Rejected("Duration must be greater than zero.")
        }

        val packageValidation = appRepository.validatePackages(packages)
        if (packageValidation.rejectedPackages.isNotEmpty()) {
            val details = packageValidation.rejectedPackages.entries.joinToString("; ") { (pkg, reason) ->
                "$pkg (${appRepository.formatIneligibilityReason(reason)})"
            }
            Log.w(TAG, "Cannot start session due to ineligible packages: $details")
            return SessionActionResult.Rejected("Cannot start session: ineligible or unavailable app(s): $details")
        }

        val validPackages = packageValidation.validPackages
        val (resolvedPrimaryPkg, resolvedLabel) = appRepository.resolvePrimaryApp(validPackages)
        val finalPrimaryLabel = if (
            validPackages.size == 1 &&
            !primaryAppName.isNullOrBlank() &&
            resolvedLabel == resolvedPrimaryPkg
        ) {
            primaryAppName
        } else {
            resolvedLabel
        }

        val newSession = preferences.withSessionLock {
            val current = preferences.reconcileIfExpired()

            val canStart = strictModeController.canStartSession(current)
            if (canStart is SessionActionResult.Rejected) {
                Log.w(TAG, "Cannot start session: ${canStart.reason}")
                _sessionState.value = current
                return canStart
            }

            val now = System.currentTimeMillis()
            val endTime = now + (durationSeconds * 1000L)
            val sessionId = UUID.randomUUID().toString()

            val session = FocusSession(
                sessionId = sessionId,
                status = SessionStatus.ACTIVE,
                blockedPackages = validPackages,
                primaryPackage = resolvedPrimaryPkg,
                primaryAppLabel = finalPrimaryLabel,
                startTimeMillis = now,
                endTimeMillis = endTime,
                totalDurationSeconds = durationSeconds,
                strictMode = strictMode
            )

            // Persist session synchronously inside lock before scheduling alarm
            preferences.saveSession(session)
            _sessionState.value = session
            session
        }

        // Schedule OS alarm to wake device and mark completion
        val primaryPackage = newSession.primaryPackage ?: ""
        timerManager.scheduleExpiration(
            triggerAtMillis = newSession.endTimeMillis,
            targetPackage = primaryPackage,
            appName = newSession.primaryAppLabel ?: primaryPackage,
            sessionId = newSession.sessionId
        )

        Log.i(
            TAG,
            "Focus session started: id=${newSession.sessionId}, ${newSession.blockedPackages.size} packages blocked for ${durationSeconds}s. StrictMode=$strictMode"
        )
        return SessionActionResult.Success
    }

    /**
     * Attempts to cancel/end the active focus session.
     * Strictly rejected if Strict Mode is active and the session has not expired.
     */
    fun cancelSession(): SessionActionResult {
        preferences.withSessionLock {
            val current = preferences.reconcileIfExpired()

            val validation = strictModeController.canCancelSession(current)
            if (validation is SessionActionResult.Rejected) {
                Log.w(TAG, "Cannot cancel session: ${validation.reason}")
                _sessionState.value = current
                return validation
            }

            // Cancel scheduled alarm
            timerManager.cancelExpiration()

            // Clear or mark idle in preferences
            preferences.clearLock()
            val idleSession = FocusSession(status = SessionStatus.IDLE)
            _sessionState.value = idleSession
        }

        Log.i(TAG, "Focus session cancelled successfully.")
        return SessionActionResult.Success
    }

    /**
     * Validates and reconciles the current session state against the clock.
     * If the session reached its endTimeMillis, marks it COMPLETED.
     */
    fun reconcileSessionState(): FocusSession {
        val reconciled = preferences.reconcileIfExpired()
        _sessionState.value = reconciled
        return reconciled
    }

    /**
     * Reset completed session back to IDLE so the user can configure a new session.
     */
    fun acknowledgeCompletion() {
        preferences.withSessionLock {
            preferences.clearLock()
            _sessionState.value = FocusSession(status = SessionStatus.IDLE)
        }
    }

    /**
     * Saves user's draft package selection after validating against eligibility policy.
     */
    fun saveDraftSelectedPackages(packages: Set<String>): SessionActionResult {
        val current = reconcileSessionState()
        val validation = strictModeController.canModifyBlockedApps(current)
        if (validation is SessionActionResult.Rejected) {
            return validation
        }
        val pkgValidation = appRepository.validatePackages(packages)
        if (pkgValidation.rejectedPackages.isNotEmpty()) {
            val details = pkgValidation.rejectedPackages.entries.joinToString("; ") { (pkg, reason) ->
                "$pkg (${appRepository.formatIneligibilityReason(reason)})"
            }
            return SessionActionResult.Rejected("Cannot select protected or unavailable app(s): $details")
        }
        preferences.saveSelectedPackages(pkgValidation.validPackages)
        return SessionActionResult.Success
    }

    /**
     * Gets user's draft package selection.
     */
    fun getDraftSelectedPackages(): Set<String> {
        return preferences.getSelectedPackages()
    }

    /**
     * Revalidates saved draft packages against the current device state (launcher, installs, critical apps)
     * and persists the cleaned selection if any invalid packages were removed.
     */
    fun revalidateDraftSelectedPackages(): SelectionValidationResult {
        val saved = preferences.getSelectedPackages()
        if (saved.isEmpty()) {
            return SelectionValidationResult(emptySet(), emptyMap())
        }
        val validation = appRepository.validatePackages(saved)
        if (validation.rejectedPackages.isNotEmpty()) {
            preferences.saveSelectedPackages(validation.validPackages)
        }
        return validation
    }
}
