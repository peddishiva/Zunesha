package com.example.appblock.domain

import android.content.Context
import android.util.Log
import com.example.appblock.data.AppRepository
import com.example.appblock.data.BlockPreferences
import com.example.appblock.data.FocusJsonCodec
import com.example.appblock.data.SelectionValidationResult
import com.example.appblock.model.DailyGoalConfig
import com.example.appblock.model.FocusSession
import com.example.appblock.model.SessionHistoryEntry
import com.example.appblock.model.SessionMode
import com.example.appblock.model.SessionOutcome
import com.example.appblock.model.SessionPhase
import com.example.appblock.model.SessionStatus
import com.example.appblock.timer.TimerManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

data class DailyGoalProgress(
    val dateKey: String,
    val targetMinutes: Int,
    val completedFocusMillis: Long,
    val activeFocusMillis: Long = 0L
) {
    val totalFocusMillis: Long get() = completedFocusMillis + activeFocusMillis
    val completedMinutes: Long get() = totalFocusMillis / 60_000L
    val progressFraction: Float
        get() = if (targetMinutes <= 0) 0f else (totalFocusMillis.toFloat() / (targetMinutes * 60_000f)).coerceIn(0f, 1f)
    val isGoalMet: Boolean get() = totalFocusMillis >= targetMinutes.coerceAtLeast(1) * 60_000L
}

/**
 * Single domain source of truth for focus session lifecycle, pause/resume, stopwatch mode,
 * configurable breaks/cycles, strict mode enforcement, daily goals, and persistent session history.
 */
class FocusSessionManager(
    private val context: Context,
    private val preferences: BlockPreferences = BlockPreferences(context),
    private val timerManager: TimerManager = TimerManager(context),
    private val strictModeController: StrictModeController = StrictModeController(),
    private val appRepository: AppRepository = AppRepository(context, preferences),
    internal var clockProvider: () -> Long = { System.currentTimeMillis() }
) {

    companion object {
        private const val TAG = "AppBlock"
        const val DEFAULT_MANUAL_BREAK_SECONDS = 300L

        @Volatile
        internal var windowReconcileListener: (() -> Unit)? = null

        fun registerWindowReconcileListener(listener: (() -> Unit)?) {
            windowReconcileListener = listener
        }

        fun notifyWindowReconcile() {
            windowReconcileListener?.invoke()
        }
    }

    private val _sessionState = MutableStateFlow(preferences.loadSession())
    val sessionState: StateFlow<FocusSession> = _sessionState.asStateFlow()

    init {
        reconcileSessionState()
    }

    fun getCurrentSession(): FocusSession = reconcileSessionState()

    fun isPackageBlocked(packageName: String): Boolean {
        val now = clockProvider()
        val current = reconcileSessionState(now)
        return current.isPackageBlocked(packageName, now)
    }

    fun isSessionActive(): Boolean {
        val now = clockProvider()
        return reconcileSessionState(now).isActiveAt(now)
    }

    /** Returns true only when app blocking is actively enforced (FOCUS phase, running, unexpired). */
    fun isBlockingActive(): Boolean {
        val now = clockProvider()
        return reconcileSessionState(now).isBlockingActiveAt(now)
    }

    private fun publishSession(session: FocusSession, notifyWindowChange: Boolean = true) {
        _sessionState.value = session
        if (notifyWindowChange) {
            windowReconcileListener?.invoke()
        }
    }

    /**
     * Pauses a Standard Mode session (Countdown or Stopwatch), accumulating elapsed segment time
     * accurately and releasing app blocks until resumed. Rejected in Strict Mode.
     */
    fun pauseSession(): SessionActionResult = preferences.withSessionLock {
        val now = clockProvider()
        val current = preferences.reconcileIfExpired(now)
        if (current.status != SessionStatus.ACTIVE || current.isPaused) {
            return@withSessionLock SessionActionResult.Rejected("No running session to pause.")
        }
        val strictCheck = strictModeController.canPauseSession(current, now)
        if (strictCheck is SessionActionResult.Rejected) {
            return@withSessionLock strictCheck
        }

        val segElapsed = current.currentSegmentElapsedMillis(now)
        val focusMs = current.accumulatedFocusMillis + if (current.phase == SessionPhase.FOCUS) segElapsed else 0L
        val breakMs = current.accumulatedBreakMillis + if (current.phase == SessionPhase.BREAK) segElapsed else 0L
        val remainingMs = if (current.mode == SessionMode.COUNTDOWN || current.phase == SessionPhase.BREAK) {
            current.remainingMillisAt(now)
        } else {
            null
        }

        val paused = current.copy(
            pausedRemainingMillis = remainingMs,
            pauseStartedAtMillis = now,
            activeSegmentStartMillis = 0L,
            accumulatedFocusMillis = focusMs,
            accumulatedBreakMillis = breakMs
        )
        timerManager.cancelExpiration()
        preferences.saveSession(paused)
        publishSession(paused)
        SessionActionResult.Success
    }

    /**
     * Resumes a paused session, recording pause duration and restoring blocking / expiration alarm.
     */
    fun resumeSession(): SessionActionResult = preferences.withSessionLock {
        val now = clockProvider()
        val current = preferences.loadSession()
        if (current.status != SessionStatus.ACTIVE || !current.isPaused) {
            return@withSessionLock SessionActionResult.Rejected("No paused session to resume.")
        }

        val pauseDelta = current.pauseStartedAtMillis?.let { (now - it).coerceAtLeast(0L) } ?: 0L
        val totalPaused = current.accumulatedPausedMillis + pauseDelta

        if (current.mode == SessionMode.STOPWATCH && current.phase == SessionPhase.FOCUS) {
            val resumed = current.copy(
                pausedRemainingMillis = null,
                pauseStartedAtMillis = null,
                activeSegmentStartMillis = now,
                accumulatedPausedMillis = totalPaused
            )
            preferences.saveSession(resumed)
            publishSession(resumed)
            return@withSessionLock SessionActionResult.Success
        }

        val remaining = current.pausedRemainingMillis
            ?: return@withSessionLock SessionActionResult.Rejected("No paused session to resume.")
        val resumedEnd = now + remaining
        val resumed = current.copy(
            endTimeMillis = resumedEnd,
            pausedRemainingMillis = null,
            pauseStartedAtMillis = null,
            activeSegmentStartMillis = now,
            accumulatedPausedMillis = totalPaused
        )

        if (remaining <= 0L) {
            preferences.saveSession(resumed)
            val reconciled = preferences.reconcileIfExpired(now)
            publishSession(reconciled)
            if (reconciled.status == SessionStatus.ACTIVE && !reconciled.isPaused) {
                scheduleTimerForSession(reconciled)
            }
            return@withSessionLock SessionActionResult.Success
        }

        preferences.saveSession(resumed)
        scheduleTimerForSession(resumed)
        publishSession(resumed)
        SessionActionResult.Success
    }

    /**
     * Starts a configured or manual break during a Standard Mode FOCUS phase.
     * During BREAK, selected apps become available; Strict Mode strictly rejects manual breaks.
     */
    fun takeBreakNow(breakSecondsOverride: Long? = null): SessionActionResult = preferences.withSessionLock {
        val now = clockProvider()
        val current = preferences.reconcileIfExpired(now)
        if (current.status != SessionStatus.ACTIVE || current.phase != SessionPhase.FOCUS) {
            return@withSessionLock SessionActionResult.Rejected("Breaks can only be started during an active focus phase.")
        }
        val strictCheck = strictModeController.canTakeManualBreak(current, now)
        if (strictCheck is SessionActionResult.Rejected) {
            return@withSessionLock strictCheck
        }

        val breakSec = (breakSecondsOverride ?: current.breakDurationSeconds)
            .takeIf { it > 0L } ?: DEFAULT_MANUAL_BREAK_SECONDS
        val segElapsed = current.currentSegmentElapsedMillis(now)
        val pauseDelta = current.pauseStartedAtMillis?.let { (now - it).coerceAtLeast(0L) } ?: 0L
        val focusMs = current.accumulatedFocusMillis + segElapsed
        val pausedMs = current.accumulatedPausedMillis + pauseDelta
        val breakEnd = now + breakSec * 1000L

        val onBreak = current.copy(
            phase = SessionPhase.BREAK,
            interruptedFocusRemainingMillis = if (current.mode == SessionMode.STOPWATCH) 0L else current.remainingMillisAt(now),
            phaseStartTimeMillis = now,
            activeSegmentStartMillis = now,
            endTimeMillis = breakEnd,
            pausedRemainingMillis = null,
            pauseStartedAtMillis = null,
            accumulatedFocusMillis = focusMs,
            accumulatedPausedMillis = pausedMs
        )
        timerManager.cancelExpiration()
        preferences.saveSession(onBreak)
        scheduleTimerForSession(onBreak)
        publishSession(onBreak)
        SessionActionResult.Success
    }

    /**
     * Ends a Standard Mode BREAK phase early (starts the next Focus round if cycles remain,
     * otherwise completes and records the session). Rejected during Strict Mode.
     */
    fun skipBreak(): SessionActionResult = preferences.withSessionLock {
        val now = clockProvider()
        val current = preferences.reconcileIfExpired(now)
        if (current.status != SessionStatus.ACTIVE || current.phase != SessionPhase.BREAK) {
            return@withSessionLock SessionActionResult.Rejected("No active break to finish.")
        }
        val strictCheck = strictModeController.canSkipBreak(current, now)
        if (strictCheck is SessionActionResult.Rejected) {
            return@withSessionLock strictCheck
        }

        val segElapsed = current.currentSegmentElapsedMillis(now)
        val pauseDelta = current.pauseStartedAtMillis?.let { (now - it).coerceAtLeast(0L) } ?: 0L
        val breakMs = current.accumulatedBreakMillis + segElapsed
        val pausedMs = current.accumulatedPausedMillis + pauseDelta
        timerManager.cancelExpiration()

        current.interruptedFocusRemainingMillis?.let { remaining ->
            val resumed = current.copy(
                phase = SessionPhase.FOCUS,
                phaseStartTimeMillis = now,
                activeSegmentStartMillis = now,
                endTimeMillis = if (current.mode == SessionMode.STOPWATCH) 0L else now + remaining,
                pausedRemainingMillis = null,
                pauseStartedAtMillis = null,
                interruptedFocusRemainingMillis = null,
                accumulatedBreakMillis = breakMs,
                accumulatedPausedMillis = pausedMs
            )
            preferences.saveSession(resumed)
            if (resumed.mode == SessionMode.COUNTDOWN) scheduleTimerForSession(resumed)
            publishSession(resumed)
            return@withSessionLock SessionActionResult.Success
        }

        if (current.mode == SessionMode.COUNTDOWN &&
            current.currentCycle < current.totalCycles &&
            current.totalDurationSeconds > 0L
        ) {
            val nextEnd = now + current.totalDurationSeconds * 1000L
            val nextFocus = current.copy(
                phase = SessionPhase.FOCUS,
                currentCycle = current.currentCycle + 1,
                phaseStartTimeMillis = now,
                activeSegmentStartMillis = now,
                endTimeMillis = nextEnd,
                pausedRemainingMillis = null,
                pauseStartedAtMillis = null,
                accumulatedBreakMillis = breakMs,
                accumulatedPausedMillis = pausedMs
            )
            preferences.saveSession(nextFocus)
            scheduleTimerForSession(nextFocus)
            publishSession(nextFocus)
            return@withSessionLock SessionActionResult.Success
        } else if (current.mode == SessionMode.STOPWATCH && current.currentCycle < current.totalCycles) {
            val nextStopwatch = current.copy(
                phase = SessionPhase.FOCUS,
                currentCycle = current.currentCycle + 1,
                phaseStartTimeMillis = now,
                activeSegmentStartMillis = now,
                endTimeMillis = 0L,
                pausedRemainingMillis = null,
                pauseStartedAtMillis = null,
                accumulatedBreakMillis = breakMs,
                accumulatedPausedMillis = pausedMs
            )
            preferences.saveSession(nextStopwatch)
            publishSession(nextStopwatch)
            return@withSessionLock SessionActionResult.Success
        }

        val completed = preferences.finalizeAsCompletedUnlocked(
            current.copy(accumulatedBreakMillis = breakMs, accumulatedPausedMillis = pausedMs, activeSegmentStartMillis = 0L),
            now
        )
        preferences.saveSession(completed)
        publishSession(completed)
        SessionActionResult.Success
    }

    /**
     * Completes an active Stopwatch session cleanly and saves it to persistent session history.
     */
    fun finishStopwatchSession(): SessionActionResult = preferences.withSessionLock {
        val now = clockProvider()
        val current = preferences.reconcileIfExpired(now)
        if (current.status != SessionStatus.ACTIVE || current.mode != SessionMode.STOPWATCH) {
            return@withSessionLock SessionActionResult.Rejected("No active stopwatch session to finish.")
        }
        timerManager.cancelExpiration()
        val completed = preferences.finalizeAsCompletedUnlocked(current, now)
        preferences.saveSession(completed)
        publishSession(completed)
        SessionActionResult.Success
    }

    /**
     * Starts a new focus session for the specified packages.
     */
    fun startSession(
        packages: Set<String>,
        durationSeconds: Long,
        strictMode: Boolean,
        primaryAppName: String? = null,
        mode: SessionMode = SessionMode.COUNTDOWN,
        breakDurationSeconds: Long = 0L,
        totalCycles: Int = 1,
        sessionName: String = "Focus Session",
        note: String = "",
        tags: Set<String> = emptySet(),
        scheduleId: String? = null
    ): SessionActionResult {
        if (packages.isEmpty()) {
            return SessionActionResult.Rejected("Please select at least one application to block.")
        }

        if (mode == SessionMode.COUNTDOWN && durationSeconds <= 0L) {
            return SessionActionResult.Rejected("Duration must be greater than zero.")
        }

        if (mode == SessionMode.STOPWATCH && strictMode) {
            return SessionActionResult.Rejected(
                "Stopwatch sessions cannot use Strict Mode because they have no fixed end time."
            )
        }

        val sanitizedCycles = totalCycles.coerceIn(1, 8)
        val sanitizedBreak = breakDurationSeconds.coerceAtLeast(0L)
        val effectiveDuration = if (mode == SessionMode.STOPWATCH) 0L else durationSeconds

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
            val now = clockProvider()
            val current = preferences.reconcileIfExpired(now)

            val canStart = strictModeController.canStartSession(current, now)
            if (canStart is SessionActionResult.Rejected) {
                Log.w(TAG, "Cannot start session: ${canStart.reason}")
                _sessionState.value = current
                return canStart
            }

            // Record previous interrupted Standard session before replacing it
            if (current.status == SessionStatus.ACTIVE && current.startTimeMillis > 0L) {
                recordInterruptedOrCancelledUnlocked(current, now, SessionOutcome.INTERRUPTED)
                timerManager.cancelExpiration()
            }

            val endTime = if (mode == SessionMode.COUNTDOWN) now + (effectiveDuration * 1000L) else 0L
            val sessionId = UUID.randomUUID().toString()

            val session = FocusSession(
                sessionId = sessionId,
                status = SessionStatus.ACTIVE,
                blockedPackages = validPackages,
                primaryPackage = resolvedPrimaryPkg,
                primaryAppLabel = finalPrimaryLabel,
                startTimeMillis = now,
                endTimeMillis = endTime,
                totalDurationSeconds = effectiveDuration,
                strictMode = strictMode,
                sessionName = sessionName.ifBlank { "Focus Session" },
                mode = mode,
                phase = SessionPhase.FOCUS,
                breakDurationSeconds = sanitizedBreak,
                totalCycles = sanitizedCycles,
                currentCycle = 1,
                phaseStartTimeMillis = now,
                activeSegmentStartMillis = now,
                accumulatedFocusMillis = 0L,
                accumulatedBreakMillis = 0L,
                pauseStartedAtMillis = null,
                accumulatedPausedMillis = 0L,
                note = note.trim(),
                tags = tags,
                scheduleId = scheduleId
            )

            preferences.saveSession(session)
            publishSession(session)
            session
        }

        if (newSession.mode == SessionMode.COUNTDOWN) {
            preferences.withSessionLock {
                val stored = preferences.loadSession()
                if (stored.sessionId == newSession.sessionId &&
                    stored.isActiveAt(clockProvider()) &&
                    stored.endTimeMillis == newSession.endTimeMillis
                ) {
                    scheduleTimerForSession(stored)
                }
            }
        }

        Log.i(
            TAG,
            "Focus session started: id=${newSession.sessionId}, mode=${newSession.mode}, ${newSession.blockedPackages.size} packages, cycles=$sanitizedCycles, break=${sanitizedBreak}s, strict=$strictMode"
        )
        return SessionActionResult.Success
    }

    /**
     * Attempts to cancel/end the active focus session (rejected in Strict Mode).
     * Records accurate partial Focus / Pause / Break durations in session history.
     */
    fun cancelSession(outcome: SessionOutcome = SessionOutcome.CANCELLED): SessionActionResult {
        preferences.withSessionLock {
            val now = clockProvider()
            val current = preferences.reconcileIfExpired(now)

            val validation = strictModeController.canCancelSession(current, now)
            if (validation is SessionActionResult.Rejected) {
                Log.w(TAG, "Cannot cancel session: ${validation.reason}")
                _sessionState.value = current
                return validation
            }

            timerManager.cancelExpiration()

            if (current.status == SessionStatus.ACTIVE && current.startTimeMillis > 0L) {
                recordInterruptedOrCancelledUnlocked(current, now, outcome)
            }

            preferences.clearLock()
            val idleSession = FocusSession(status = SessionStatus.IDLE)
            publishSession(idleSession)
        }

        Log.i(TAG, "Focus session ended ($outcome) cleanly.")
        return SessionActionResult.Success
    }

    private fun recordInterruptedOrCancelledUnlocked(
        session: FocusSession,
        endedAtMs: Long,
        outcome: SessionOutcome
    ) {
        val segElapsed = session.currentSegmentElapsedMillis(endedAtMs)
        val pauseDelta = session.pauseStartedAtMillis?.let { (endedAtMs - it).coerceAtLeast(0L) } ?: 0L
        val focusMs = session.accumulatedFocusMillis + if (session.phase == SessionPhase.FOCUS) segElapsed else 0L
        val breakMs = session.accumulatedBreakMillis + if (session.phase == SessionPhase.BREAK) segElapsed else 0L
        val pausedMs = session.accumulatedPausedMillis + pauseDelta
        val completedCycles = if (session.phase == SessionPhase.BREAK) session.currentCycle else (session.currentCycle - 1).coerceAtLeast(0)

        val historyId = UUID.randomUUID().toString()
        preferences.recordHistoryEntry(
            SessionHistoryEntry(
                id = historyId,
                sessionId = session.sessionId.ifBlank { historyId },
                mode = session.mode,
                outcome = outcome,
                sessionName = session.sessionName,
                blockedPackages = session.blockedPackages,
                primaryPackage = session.primaryPackage,
                primaryAppLabel = session.primaryAppLabel,
                strictMode = session.strictMode,
                startedAtMillis = session.startTimeMillis,
                endedAtMillis = maxOf(session.startTimeMillis, endedAtMs),
                plannedDurationSeconds = session.totalDurationSeconds,
                breakDurationSeconds = session.breakDurationSeconds,
                totalCycles = session.totalCycles,
                completedCycles = completedCycles,
                focusMillis = focusMs.coerceAtLeast(0L),
                pausedMillis = pausedMs.coerceAtLeast(0L),
                breakMillis = breakMs.coerceAtLeast(0L),
                note = session.note,
                tags = session.tags,
                scheduleId = session.scheduleId,
                dateKey = FocusJsonCodec.localDateKey(maxOf(session.startTimeMillis, endedAtMs))
            )
        )
    }

    /**
     * Validates and reconciles the current session state against [nowMs].
     * Advances through breaks/cycles or marks COMPLETED, rescheduling alarm if phase advanced.
     */
    fun reconcileSessionState(nowMs: Long = clockProvider()): FocusSession {
        return preferences.withSessionLock {
            val before = preferences.loadSession()
            val after = preferences.reconcileIfExpired(nowMs)
            val transitionOccurred = before.status != after.status ||
                before.phase != after.phase ||
                before.isPaused != after.isPaused ||
                before.currentCycle != after.currentCycle
            if (after.status == SessionStatus.ACTIVE &&
                !after.isPaused &&
                (before.phase != after.phase || before.currentCycle != after.currentCycle) &&
                !(after.mode == SessionMode.STOPWATCH && after.phase == SessionPhase.FOCUS)
            ) {
                scheduleTimerForSession(after)
            }
            publishSession(after, notifyWindowChange = transitionOccurred)
            after
        }
    }

    private fun scheduleTimerForSession(session: FocusSession) {
        val primaryPackage = session.primaryPackage ?: ""
        timerManager.scheduleExpiration(
            triggerAtMillis = session.endTimeMillis,
            targetPackage = primaryPackage,
            appName = session.primaryAppLabel ?: primaryPackage,
            sessionId = session.sessionId
        )
    }

    fun acknowledgeCompletion() {
        preferences.withSessionLock {
            preferences.clearLock()
            publishSession(FocusSession(status = SessionStatus.IDLE))
        }
    }

    fun updateSessionNotesAndTags(entryOrSessionId: String, note: String, tags: Set<String>) {
        preferences.updateHistoryNotesAndTags(entryOrSessionId, note.trim(), tags)
        _sessionState.value = preferences.loadSession()
    }

    fun getSessionHistory(): List<SessionHistoryEntry> = preferences.getSessionHistory()

    fun getLatestHistoryEntry(): SessionHistoryEntry? = preferences.getLatestHistoryEntry()

    fun clearSessionHistory() = preferences.clearSessionHistory()

    fun getDailyGoalConfig(): DailyGoalConfig = preferences.getDailyGoalConfig()

    fun saveDailyGoalMinutes(minutes: Int) = preferences.saveDailyGoalMinutes(minutes)

    fun getDailyGoalProgress(nowMs: Long = clockProvider()): DailyGoalProgress {
        val todayKey = FocusJsonCodec.localDateKey(nowMs)
        val goal = preferences.getDailyGoalConfig()
        val history = preferences.getSessionHistory()
        val todayCompletedFocus = history
            .filter { it.dateKey == todayKey }
            .sumOf { it.focusMillis }

        val current = reconcileSessionState(nowMs)
        val activeFocus = if (current.status == SessionStatus.ACTIVE &&
            FocusJsonCodec.localDateKey(nowMs) == todayKey &&
            history.none { it.sessionId == current.sessionId }
        ) {
            current.computeFocusMillis(nowMs)
        } else {
            0L
        }

        return DailyGoalProgress(
            dateKey = todayKey,
            targetMinutes = goal.dailyTargetMinutes,
            completedFocusMillis = todayCompletedFocus,
            activeFocusMillis = activeFocus
        )
    }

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

    fun getDraftSelectedPackages(): Set<String> = preferences.getSelectedPackages()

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
