package com.example.appblock.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.example.BuildConfig
import com.example.appblock.model.AppDailyLimit
import com.example.appblock.model.DailyGoalConfig
import com.example.appblock.model.FocusSchedule
import com.example.appblock.model.FocusSession
import com.example.appblock.model.LockState
import com.example.appblock.model.LockStatus
import com.example.appblock.model.PendingSchedulePrompt
import com.example.appblock.model.SessionHistoryEntry
import com.example.appblock.model.SessionMode
import com.example.appblock.model.SessionOutcome
import com.example.appblock.model.SessionPhase
import com.example.appblock.model.SessionStatus
import java.util.UUID

/**
 * Local persistent store for App Block timer, focus sessions, history, goals,
 * per-app daily limits, and local focus schedules using SharedPreferences.
 * Synchronous and accessible from UI, AccessibilityService, and BroadcastReceivers.
 */
class BlockPreferences(context: Context) {

    companion object {
        private const val TAG = "AppBlock"
        private const val PREFS_NAME = "app_block_prefs"
        internal val SESSION_LOCK = Any()

        private const val KEY_SESSION_ID = "session_id"
        private const val KEY_PAUSED_REMAINING = "paused_remaining_ms"
        private const val KEY_STATUS = "lock_status"
        private const val KEY_TARGET_PACKAGE = "target_package"
        private const val KEY_TARGET_APP_NAME = "target_app_name"
        private const val KEY_START_TIME_MS = "start_time_ms"
        private const val KEY_EXPIRATION_TIME_MS = "expiration_time_ms"
        private const val KEY_DURATION_SECONDS = "duration_seconds"
        private const val KEY_BLOCKED_PACKAGES = "blocked_packages_set"
        private const val KEY_SELECTED_PACKAGES = "selected_packages_draft"
        private const val KEY_STRICT_MODE = "strict_mode"
        private const val KEY_INITIAL_SETUP_COMPLETED = "initial_setup_completed"
        private const val KEY_BATTERY_PROTECTION_REVIEWED = "battery_protection_reviewed"
        private const val KEY_BLOCKING_PAUSED = "blocking_paused"

        // Extended session lifecycle fields
        private const val KEY_SESSION_NAME = "session_name"
        private const val KEY_SESSION_MODE = "session_mode"
        private const val KEY_SESSION_PHASE = "session_phase"
        private const val KEY_BREAK_DURATION_SECONDS = "break_duration_seconds"
        private const val KEY_TOTAL_CYCLES = "total_cycles"
        private const val KEY_CURRENT_CYCLE = "current_cycle"
        private const val KEY_PHASE_START_TIME_MS = "phase_start_time_ms"
        private const val KEY_ACTIVE_SEGMENT_START_MS = "active_segment_start_ms"
        private const val KEY_ACCUMULATED_FOCUS_MS = "accumulated_focus_ms"
        private const val KEY_ACCUMULATED_BREAK_MS = "accumulated_break_ms"
        private const val KEY_PAUSE_STARTED_AT_MS = "pause_started_at_ms"
        private const val KEY_ACCUMULATED_PAUSED_MS = "accumulated_paused_ms"
        private const val KEY_SESSION_NOTE = "session_note"
        private const val KEY_SESSION_TAGS_JSON = "session_tags_json"
        private const val KEY_SESSION_SCHEDULE_ID = "session_schedule_id"
        private const val KEY_INTERRUPTED_FOCUS_REMAINING = "interrupted_focus_remaining_ms"

        // History, goals, limits & schedules
        private const val KEY_SESSION_HISTORY_JSON = "session_history_json"
        private const val KEY_DAILY_GOAL_MINUTES = "daily_goal_minutes"
        private const val KEY_LAST_COMPLETED_HISTORY_ID = "last_completed_history_id"
        private const val KEY_APP_DAILY_LIMITS_JSON = "app_daily_limits_json"
        private const val KEY_FOCUS_SCHEDULES_JSON = "focus_schedules_json"
        private const val KEY_PENDING_SCHEDULE_PROMPT_JSON = "pending_schedule_prompt_json"

        private const val MAX_HISTORY_ENTRIES = 200
        private const val MAX_PHASE_STEPS = 32
    }

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    internal inline fun <T> withSessionLock(block: () -> T): T = synchronized(SESSION_LOCK) { block() }

    /**
     * Saves a focus session synchronously under [SESSION_LOCK].
     */
    fun saveSession(session: FocusSession) {
        synchronized(SESSION_LOCK) {
            saveSessionUnlocked(session)
        }
    }

    private fun saveSessionUnlocked(session: FocusSession) {
        val orderedPackages = session.blockedPackages.sorted()
        val primaryPackage = session.primaryPackage
            ?.takeIf { it.isNotBlank() && session.blockedPackages.contains(it) }
            ?: orderedPackages.firstOrNull()
            ?: ""
        val primaryLabel = if (primaryPackage.isNotBlank()) {
            session.primaryAppLabel?.takeIf { it.isNotBlank() } ?: primaryPackage
        } else {
            ""
        }
        if (BuildConfig.DEBUG) {
            Log.i(
                TAG,
                "Persisting FocusSession: id=${session.sessionId}, mode=${session.mode}, phase=${session.phase}, status=${session.status}, cycle=${session.currentCycle}/${session.totalCycles}, primary=$primaryPackage ($primaryLabel), strict=${session.strictMode}, expiresAt=${session.endTimeMillis}"
            )
        }
        prefs.edit()
            .putString(KEY_SESSION_ID, session.sessionId)
            .putString(KEY_STATUS, session.status.name)
            .putStringSet(KEY_BLOCKED_PACKAGES, session.blockedPackages)
            .putString(KEY_TARGET_PACKAGE, primaryPackage)
            .putString(KEY_TARGET_APP_NAME, primaryLabel)
            .putLong(KEY_START_TIME_MS, session.startTimeMillis)
            .putLong(KEY_EXPIRATION_TIME_MS, session.endTimeMillis)
            .putLong(KEY_DURATION_SECONDS, session.totalDurationSeconds)
            .putLong(KEY_PAUSED_REMAINING, session.pausedRemainingMillis ?: -1L)
            .putBoolean(KEY_STRICT_MODE, session.strictMode)
            .putString(KEY_SESSION_NAME, session.sessionName)
            .putString(KEY_SESSION_MODE, session.mode.name)
            .putString(KEY_SESSION_PHASE, session.phase.name)
            .putLong(KEY_BREAK_DURATION_SECONDS, session.breakDurationSeconds)
            .putInt(KEY_TOTAL_CYCLES, session.totalCycles.coerceAtLeast(1))
            .putInt(KEY_CURRENT_CYCLE, session.currentCycle.coerceAtLeast(1))
            .putLong(KEY_PHASE_START_TIME_MS, session.phaseStartTimeMillis)
            .putLong(KEY_ACTIVE_SEGMENT_START_MS, session.activeSegmentStartMillis)
            .putLong(KEY_ACCUMULATED_FOCUS_MS, session.accumulatedFocusMillis)
            .putLong(KEY_ACCUMULATED_BREAK_MS, session.accumulatedBreakMillis)
            .putLong(KEY_PAUSE_STARTED_AT_MS, session.pauseStartedAtMillis ?: -1L)
            .putLong(KEY_ACCUMULATED_PAUSED_MS, session.accumulatedPausedMillis)
            .putString(KEY_SESSION_NOTE, session.note)
            .putString(KEY_SESSION_TAGS_JSON, FocusJsonCodec.encodeStringSet(session.tags))
            .putString(KEY_SESSION_SCHEDULE_ID, session.scheduleId ?: "")
            .putLong(KEY_INTERRUPTED_FOCUS_REMAINING, session.interruptedFocusRemainingMillis ?: -1L)
            .commit()
    }

    /**
     * Retrieves the current persisted FocusSession.
     */
    fun loadSession(): FocusSession {
        return synchronized(SESSION_LOCK) {
            loadSessionUnlocked()
        }
    }

    private fun loadSessionUnlocked(): FocusSession {
        val sessionId = prefs.getString(KEY_SESSION_ID, "") ?: ""
        val statusString = prefs.getString(KEY_STATUS, SessionStatus.IDLE.name)
        val status = try {
            SessionStatus.valueOf(statusString ?: SessionStatus.IDLE.name)
        } catch (_: Exception) {
            SessionStatus.IDLE
        }

        val blockedPackages = prefs.getStringSet(KEY_BLOCKED_PACKAGES, emptySet()) ?: emptySet()
        val storedPrimaryPackage = prefs.getString(KEY_TARGET_PACKAGE, "") ?: ""
        val storedAppLabel = prefs.getString(KEY_TARGET_APP_NAME, "") ?: ""
        val startTimeMs = prefs.getLong(KEY_START_TIME_MS, 0L)
        val endTimeMs = prefs.getLong(KEY_EXPIRATION_TIME_MS, 0L)
        val durationSeconds = prefs.getLong(KEY_DURATION_SECONDS, 0L)
        val strictMode = prefs.getBoolean(KEY_STRICT_MODE, false)
        val pausedRemaining = prefs.getLong(KEY_PAUSED_REMAINING, -1L).takeIf { it >= 0L }

        val mode = try {
            SessionMode.valueOf(prefs.getString(KEY_SESSION_MODE, SessionMode.COUNTDOWN.name) ?: SessionMode.COUNTDOWN.name)
        } catch (_: Exception) {
            SessionMode.COUNTDOWN
        }
        val phase = try {
            SessionPhase.valueOf(prefs.getString(KEY_SESSION_PHASE, SessionPhase.FOCUS.name) ?: SessionPhase.FOCUS.name)
        } catch (_: Exception) {
            SessionPhase.FOCUS
        }
        val breakDurationSeconds = prefs.getLong(KEY_BREAK_DURATION_SECONDS, 0L).coerceAtLeast(0L)
        val totalCycles = prefs.getInt(KEY_TOTAL_CYCLES, 1).coerceAtLeast(1)
        val currentCycle = prefs.getInt(KEY_CURRENT_CYCLE, 1).coerceAtLeast(1)
        val phaseStartMs = prefs.getLong(KEY_PHASE_START_TIME_MS, startTimeMs)

        val pauseStartedAt = prefs.getLong(KEY_PAUSE_STARTED_AT_MS, -1L).takeIf { it >= 0L }
        val isPaused = status == SessionStatus.ACTIVE && (pausedRemaining != null || pauseStartedAt != null)

        val storedActiveSegStart = prefs.getLong(KEY_ACTIVE_SEGMENT_START_MS, -1L)
        val resolvedActiveSegStart = when {
            storedActiveSegStart >= 0L -> storedActiveSegStart
            status == SessionStatus.ACTIVE && !isPaused -> {
                if (mode == SessionMode.COUNTDOWN && endTimeMs > 0L && durationSeconds > 0L) {
                    maxOf(startTimeMs, endTimeMs - durationSeconds * 1000L)
                } else {
                    startTimeMs
                }
            }
            else -> 0L
        }

        val packages = if (blockedPackages.isNotEmpty()) {
            blockedPackages
        } else if (storedPrimaryPackage.isNotEmpty()) {
            setOf(storedPrimaryPackage)
        } else {
            emptySet()
        }

        val (resolvedPrimaryPkg, resolvedPrimaryLabel) = when {
            packages.isEmpty() -> null to null
            storedPrimaryPackage.isNotBlank() && packages.contains(storedPrimaryPackage) -> {
                storedPrimaryPackage to (storedAppLabel.ifBlank { storedPrimaryPackage })
            }
            else -> {
                val deterministicPkg = packages.sorted().first()
                deterministicPkg to deterministicPkg
            }
        }

        return FocusSession(
            sessionId = sessionId,
            status = status,
            blockedPackages = packages,
            primaryPackage = resolvedPrimaryPkg,
            primaryAppLabel = resolvedPrimaryLabel,
            startTimeMillis = startTimeMs,
            endTimeMillis = endTimeMs,
            totalDurationSeconds = durationSeconds,
            strictMode = strictMode,
            sessionName = prefs.getString(KEY_SESSION_NAME, "Focus Session") ?: "Focus Session",
            pausedRemainingMillis = pausedRemaining,
            mode = mode,
            phase = phase,
            breakDurationSeconds = breakDurationSeconds,
            totalCycles = totalCycles,
            currentCycle = currentCycle,
            phaseStartTimeMillis = phaseStartMs,
            activeSegmentStartMillis = resolvedActiveSegStart,
            accumulatedFocusMillis = prefs.getLong(KEY_ACCUMULATED_FOCUS_MS, 0L).coerceAtLeast(0L),
            accumulatedBreakMillis = prefs.getLong(KEY_ACCUMULATED_BREAK_MS, 0L).coerceAtLeast(0L),
            pauseStartedAtMillis = pauseStartedAt,
            accumulatedPausedMillis = prefs.getLong(KEY_ACCUMULATED_PAUSED_MS, 0L).coerceAtLeast(0L),
            note = prefs.getString(KEY_SESSION_NOTE, "") ?: "",
            tags = FocusJsonCodec.decodeStringSet(prefs.getString(KEY_SESSION_TAGS_JSON, null)),
            scheduleId = prefs.getString(KEY_SESSION_SCHEDULE_ID, "")?.takeIf { it.isNotBlank() },
            interruptedFocusRemainingMillis = prefs.getLong(KEY_INTERRUPTED_FOCUS_REMAINING, -1L).takeIf { it >= 0L }
        )
    }

    fun saveSelectedPackages(packages: Set<String>) {
        prefs.edit()
            .putStringSet(KEY_SELECTED_PACKAGES, packages)
            .apply()
    }

    fun getSelectedPackages(): Set<String> {
        return prefs.getStringSet(KEY_SELECTED_PACKAGES, emptySet()) ?: emptySet()
    }

    fun isPackageBlocked(packageName: String): Boolean {
        val session = loadSession()
        return session.isPackageBlocked(packageName)
    }

    /**
     * Legacy compatibility method.
     */
    fun saveActiveLock(
        packageName: String,
        appName: String,
        durationSeconds: Long,
        startTimeMs: Long = System.currentTimeMillis(),
        expirationTimeMs: Long = startTimeMs + (durationSeconds * 1000L),
        strictMode: Boolean = false
    ) {
        val session = FocusSession(
            status = SessionStatus.ACTIVE,
            blockedPackages = setOf(packageName),
            primaryPackage = packageName,
            primaryAppLabel = appName,
            startTimeMillis = startTimeMs,
            endTimeMillis = expirationTimeMs,
            totalDurationSeconds = durationSeconds,
            strictMode = strictMode,
            phaseStartTimeMillis = startTimeMs,
            activeSegmentStartMillis = startTimeMs
        )
        saveSession(session)
    }

    fun markCompleted(nowMs: Long = System.currentTimeMillis()) {
        synchronized(SESSION_LOCK) {
            val stored = loadSessionUnlocked()
            if (stored.status == SessionStatus.ACTIVE) {
                val settled = finalizeAsCompletedUnlocked(stored, nowMs)
                saveSessionUnlocked(settled)
            } else {
                Log.i(TAG, "Marking session state as COMPLETED in preferences")
                prefs.edit().putString(KEY_STATUS, SessionStatus.COMPLETED.name).commit()
            }
        }
    }

    /**
     * Atomically advances or completes the persisted session when [expectedSessionId] and
     * [expectedEndTimeMs] identify the stored session and [nowMs] >= stored.endTimeMillis.
     */
    fun completeSessionIfMatching(
        expectedSessionId: String,
        expectedEndTimeMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): FocusSession? {
        return synchronized(SESSION_LOCK) {
            val stored = loadSessionUnlocked()
            if (stored.status != SessionStatus.ACTIVE || stored.isPaused) {
                Log.d(TAG, "Ignoring expiration alarm: stored session status is ${stored.status}, paused=${stored.isPaused}")
                return@synchronized null
            }
            if (stored.mode == SessionMode.STOPWATCH && stored.phase == SessionPhase.FOCUS) {
                Log.d(TAG, "Ignoring expiration alarm during open-ended stopwatch focus phase")
                return@synchronized null
            }

            val identityMatches = if (stored.sessionId.isNotBlank()) {
                expectedSessionId.isNotBlank() &&
                    expectedSessionId == stored.sessionId &&
                    expectedEndTimeMs > 0L &&
                    expectedEndTimeMs == stored.endTimeMillis
            } else {
                expectedSessionId.isBlank() &&
                    expectedEndTimeMs > 0L &&
                    expectedEndTimeMs == stored.endTimeMillis
            }

            if (!identityMatches) {
                Log.w(
                    TAG,
                    "Ignoring stale or unidentified expiration alarm: expected(id='$expectedSessionId', end=$expectedEndTimeMs) != stored(id='${stored.sessionId}', end=${stored.endTimeMillis})"
                )
                return@synchronized null
            }

            if (nowMs < stored.endTimeMillis) {
                Log.w(
                    TAG,
                    "Ignoring early expiration alarm: now=$nowMs < stored.endTimeMillis=${stored.endTimeMillis}"
                )
                return@synchronized null
            }

            advanceTimedSessionUnlocked(stored, nowMs)
        }
    }

    /**
     * Atomically checks if the persisted active session has passed its current phase end time,
     * advancing through breaks/cycles or completing cleanly based on wall-clock time.
     */
    fun reconcileIfExpired(nowMs: Long = System.currentTimeMillis()): FocusSession {
        return synchronized(SESSION_LOCK) {
            val stored = loadSessionUnlocked()
            if (stored.status == SessionStatus.ACTIVE &&
                !stored.isPaused &&
                !(stored.mode == SessionMode.STOPWATCH && stored.phase == SessionPhase.FOCUS) &&
                nowMs >= stored.endTimeMillis
            ) {
                Log.i(TAG, "Session phase boundary reached (now=$nowMs >= end=${stored.endTimeMillis}). Advancing...")
                advanceTimedSessionUnlocked(stored, nowMs)
            } else {
                stored
            }
        }
    }

    internal fun advanceTimedSessionUnlocked(initial: FocusSession, nowMs: Long): FocusSession {
        var current = initial
        var steps = 0

        while (steps < MAX_PHASE_STEPS &&
            current.status == SessionStatus.ACTIVE &&
            !current.isPaused &&
            !(current.mode == SessionMode.STOPWATCH && current.phase == SessionPhase.FOCUS) &&
            nowMs >= current.endTimeMillis
        ) {
            steps++
            val phaseEnd = current.endTimeMillis
            val closedSeg = current.currentSegmentElapsedMillis(phaseEnd)
            val updatedFocus = current.accumulatedFocusMillis + if (current.phase == SessionPhase.FOCUS) closedSeg else 0L
            val updatedBreak = current.accumulatedBreakMillis + if (current.phase == SessionPhase.BREAK) closedSeg else 0L

            if (current.phase == SessionPhase.FOCUS) {
                if (current.breakDurationSeconds > 0L) {
                    val breakEnd = phaseEnd + (current.breakDurationSeconds * 1000L)
                    current = current.copy(
                        phase = SessionPhase.BREAK,
                        phaseStartTimeMillis = phaseEnd,
                        activeSegmentStartMillis = phaseEnd,
                        endTimeMillis = breakEnd,
                        pausedRemainingMillis = null,
                        pauseStartedAtMillis = null,
                        accumulatedFocusMillis = updatedFocus,
                        accumulatedBreakMillis = updatedBreak
                    )
                    if (nowMs < breakEnd) {
                        saveSessionUnlocked(current)
                        return current
                    }
                } else if (current.currentCycle < current.totalCycles && current.totalDurationSeconds > 0L) {
                    val nextFocusEnd = phaseEnd + (current.totalDurationSeconds * 1000L)
                    current = current.copy(
                        phase = SessionPhase.FOCUS,
                        currentCycle = current.currentCycle + 1,
                        phaseStartTimeMillis = phaseEnd,
                        activeSegmentStartMillis = phaseEnd,
                        endTimeMillis = nextFocusEnd,
                        pausedRemainingMillis = null,
                        pauseStartedAtMillis = null,
                        accumulatedFocusMillis = updatedFocus,
                        accumulatedBreakMillis = updatedBreak
                    )
                    if (nowMs < nextFocusEnd) {
                        saveSessionUnlocked(current)
                        return current
                    }
                } else {
                    val completed = current.copy(
                        status = SessionStatus.COMPLETED,
                        activeSegmentStartMillis = 0L,
                        pausedRemainingMillis = null,
                        pauseStartedAtMillis = null,
                        accumulatedFocusMillis = updatedFocus,
                        accumulatedBreakMillis = updatedBreak
                    )
                    recordCompletedIfNeededUnlocked(completed, phaseEnd, SessionOutcome.COMPLETED)
                    saveSessionUnlocked(completed)
                    return completed
                }
            } else {
                // Finished a BREAK phase
                val interruptedRemaining = current.interruptedFocusRemainingMillis
                if (interruptedRemaining != null) {
                    val resumedEnd = if (current.mode == SessionMode.STOPWATCH) 0L else phaseEnd + interruptedRemaining
                    current = current.copy(
                        phase = SessionPhase.FOCUS,
                        phaseStartTimeMillis = phaseEnd,
                        activeSegmentStartMillis = phaseEnd,
                        endTimeMillis = resumedEnd,
                        pausedRemainingMillis = null,
                        pauseStartedAtMillis = null,
                        interruptedFocusRemainingMillis = null,
                        accumulatedFocusMillis = updatedFocus,
                        accumulatedBreakMillis = updatedBreak
                    )
                    if (current.mode == SessionMode.STOPWATCH || nowMs < resumedEnd) {
                        saveSessionUnlocked(current)
                        return current
                    }
                } else if (current.mode == SessionMode.STOPWATCH) {
                    val resumedStopwatch = current.copy(
                        phase = SessionPhase.FOCUS,
                        phaseStartTimeMillis = phaseEnd,
                        activeSegmentStartMillis = phaseEnd,
                        endTimeMillis = 0L,
                        pausedRemainingMillis = null,
                        pauseStartedAtMillis = null,
                        accumulatedFocusMillis = updatedFocus,
                        accumulatedBreakMillis = updatedBreak
                    )
                    saveSessionUnlocked(resumedStopwatch)
                    return resumedStopwatch
                } else if (current.mode == SessionMode.COUNTDOWN &&
                    current.currentCycle < current.totalCycles &&
                    current.totalDurationSeconds > 0L
                ) {
                    val nextFocusEnd = phaseEnd + (current.totalDurationSeconds * 1000L)
                    current = current.copy(
                        phase = SessionPhase.FOCUS,
                        currentCycle = current.currentCycle + 1,
                        phaseStartTimeMillis = phaseEnd,
                        activeSegmentStartMillis = phaseEnd,
                        endTimeMillis = nextFocusEnd,
                        pausedRemainingMillis = null,
                        pauseStartedAtMillis = null,
                        accumulatedFocusMillis = updatedFocus,
                        accumulatedBreakMillis = updatedBreak
                    )
                    if (nowMs < nextFocusEnd) {
                        saveSessionUnlocked(current)
                        return current
                    }
                } else {
                    val completed = current.copy(
                        status = SessionStatus.COMPLETED,
                        activeSegmentStartMillis = 0L,
                        pausedRemainingMillis = null,
                        pauseStartedAtMillis = null,
                        accumulatedFocusMillis = updatedFocus,
                        accumulatedBreakMillis = updatedBreak
                    )
                    recordCompletedIfNeededUnlocked(completed, phaseEnd, SessionOutcome.COMPLETED)
                    saveSessionUnlocked(completed)
                    return completed
                }
            }
        }

        // Guard termination on corrupt/oversized loops
        val forced = current.copy(
            status = SessionStatus.COMPLETED,
            activeSegmentStartMillis = 0L,
            pausedRemainingMillis = null,
            pauseStartedAtMillis = null
        )
        recordCompletedIfNeededUnlocked(forced, nowMs, SessionOutcome.COMPLETED)
        saveSessionUnlocked(forced)
        return forced
    }

    internal fun finalizeAsCompletedUnlocked(session: FocusSession, endedAtMs: Long): FocusSession {
        val segElapsed = session.currentSegmentElapsedMillis(endedAtMs)
        val focusMs = session.accumulatedFocusMillis + if (session.phase == SessionPhase.FOCUS) segElapsed else 0L
        val breakMs = session.accumulatedBreakMillis + if (session.phase == SessionPhase.BREAK) segElapsed else 0L
        val pausedMs = session.computePausedMillis(endedAtMs)
        val completed = session.copy(
            status = SessionStatus.COMPLETED,
            activeSegmentStartMillis = 0L,
            pausedRemainingMillis = null,
            pauseStartedAtMillis = null,
            accumulatedFocusMillis = focusMs,
            accumulatedBreakMillis = breakMs,
            accumulatedPausedMillis = pausedMs
        )
        recordCompletedIfNeededUnlocked(completed, endedAtMs, SessionOutcome.COMPLETED)
        return completed
    }

    fun recordHistoryEntry(entry: SessionHistoryEntry) {
        synchronized(SESSION_LOCK) {
            recordHistoryEntryUnlocked(entry)
        }
    }

    private fun recordCompletedIfNeededUnlocked(
        session: FocusSession,
        endedAtMs: Long,
        outcome: SessionOutcome
    ) {
        if (session.startTimeMillis <= 0L) return
        val existing = getSessionHistoryUnlocked()
        if (session.sessionId.isNotBlank() && existing.any { it.sessionId == session.sessionId }) {
            return
        }
        val completedCycles = when {
            outcome == SessionOutcome.COMPLETED -> session.totalCycles
            session.phase == SessionPhase.BREAK -> session.currentCycle
            else -> (session.currentCycle - 1).coerceAtLeast(0)
        }
        val id = UUID.randomUUID().toString()
        val entry = SessionHistoryEntry(
            id = id,
            sessionId = session.sessionId.ifBlank { id },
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
            focusMillis = session.accumulatedFocusMillis.coerceAtLeast(0L),
            pausedMillis = session.accumulatedPausedMillis.coerceAtLeast(0L),
            breakMillis = session.accumulatedBreakMillis.coerceAtLeast(0L),
            note = session.note,
            tags = session.tags,
            scheduleId = session.scheduleId,
            dateKey = FocusJsonCodec.localDateKey(maxOf(session.startTimeMillis, endedAtMs))
        )
        recordHistoryEntryUnlocked(entry)
    }

    private fun recordHistoryEntryUnlocked(entry: SessionHistoryEntry) {
        val current = getSessionHistoryUnlocked().toMutableList()
        if (entry.sessionId.isNotBlank()) {
            current.removeAll { it.sessionId == entry.sessionId }
        }
        current.add(0, entry)
        val trimmed = if (current.size > MAX_HISTORY_ENTRIES) current.take(MAX_HISTORY_ENTRIES) else current
        prefs.edit()
            .putString(KEY_SESSION_HISTORY_JSON, FocusJsonCodec.encodeHistoryList(trimmed))
            .putString(KEY_LAST_COMPLETED_HISTORY_ID, entry.id)
            .commit()
    }

    fun getSessionHistory(): List<SessionHistoryEntry> {
        return synchronized(SESSION_LOCK) {
            getSessionHistoryUnlocked()
        }
    }

    private fun getSessionHistoryUnlocked(): List<SessionHistoryEntry> {
        return FocusJsonCodec.decodeHistoryList(prefs.getString(KEY_SESSION_HISTORY_JSON, null))
    }

    fun getLatestHistoryEntry(): SessionHistoryEntry? {
        return synchronized(SESSION_LOCK) {
            val history = getSessionHistoryUnlocked()
            val lastId = prefs.getString(KEY_LAST_COMPLETED_HISTORY_ID, "") ?: ""
            if (lastId.isNotBlank()) {
                history.firstOrNull { it.id == lastId } ?: history.firstOrNull()
            } else {
                history.firstOrNull()
            }
        }
    }

    fun updateHistoryNotesAndTags(entryId: String, note: String, tags: Set<String>) {
        synchronized(SESSION_LOCK) {
            val current = getSessionHistoryUnlocked()
            val updated = current.map { entry ->
                if (entry.id == entryId || entry.sessionId == entryId) {
                    entry.copy(note = note, tags = tags)
                } else {
                    entry
                }
            }
            prefs.edit()
                .putString(KEY_SESSION_HISTORY_JSON, FocusJsonCodec.encodeHistoryList(updated))
                .commit()

            val active = loadSessionUnlocked()
            if (active.sessionId == entryId && active.status != SessionStatus.IDLE) {
                saveSessionUnlocked(active.copy(note = note, tags = tags))
            }
        }
    }

    fun clearSessionHistory() {
        synchronized(SESSION_LOCK) {
            prefs.edit()
                .remove(KEY_SESSION_HISTORY_JSON)
                .remove(KEY_LAST_COMPLETED_HISTORY_ID)
                .commit()
        }
    }

    fun getDailyGoalConfig(): DailyGoalConfig {
        val minutes = prefs.getInt(KEY_DAILY_GOAL_MINUTES, 60).coerceIn(5, 720)
        return DailyGoalConfig(dailyTargetMinutes = minutes)
    }

    fun saveDailyGoalMinutes(minutes: Int) {
        prefs.edit().putInt(KEY_DAILY_GOAL_MINUTES, minutes.coerceIn(5, 720)).commit()
    }

    fun getAppDailyLimits(): List<AppDailyLimit> {
        return synchronized(SESSION_LOCK) {
            FocusJsonCodec.decodeLimits(prefs.getString(KEY_APP_DAILY_LIMITS_JSON, null))
        }
    }

    fun saveAppDailyLimits(limits: List<AppDailyLimit>) {
        synchronized(SESSION_LOCK) {
            prefs.edit().putString(KEY_APP_DAILY_LIMITS_JSON, FocusJsonCodec.encodeLimits(limits)).commit()
        }
    }

    fun getFocusSchedules(): List<FocusSchedule> {
        return synchronized(SESSION_LOCK) {
            FocusJsonCodec.decodeSchedules(prefs.getString(KEY_FOCUS_SCHEDULES_JSON, null))
        }
    }

    fun saveFocusSchedules(schedules: List<FocusSchedule>) {
        synchronized(SESSION_LOCK) {
            prefs.edit().putString(KEY_FOCUS_SCHEDULES_JSON, FocusJsonCodec.encodeSchedules(schedules)).commit()
        }
    }

    fun getPendingSchedulePrompt(): PendingSchedulePrompt? {
        return synchronized(SESSION_LOCK) {
            FocusJsonCodec.decodePendingSchedulePrompt(prefs.getString(KEY_PENDING_SCHEDULE_PROMPT_JSON, null))
        }
    }

    fun savePendingSchedulePrompt(prompt: PendingSchedulePrompt?) {
        synchronized(SESSION_LOCK) {
            if (prompt == null) {
                prefs.edit().remove(KEY_PENDING_SCHEDULE_PROMPT_JSON).commit()
            } else {
                prefs.edit().putString(
                    KEY_PENDING_SCHEDULE_PROMPT_JSON,
                    FocusJsonCodec.encodePendingSchedulePrompt(prompt)
                ).commit()
            }
        }
    }

    /**
     * Clears persistent session state back to IDLE.
     */
    fun clearLock() {
        synchronized(SESSION_LOCK) {
            if (BuildConfig.DEBUG) Log.i(TAG, "Clearing session preferences to IDLE")
            prefs.edit()
                .putString(KEY_STATUS, SessionStatus.IDLE.name)
                .remove(KEY_SESSION_ID)
                .remove(KEY_TARGET_PACKAGE)
                .remove(KEY_TARGET_APP_NAME)
                .remove(KEY_START_TIME_MS)
                .remove(KEY_EXPIRATION_TIME_MS)
                .remove(KEY_DURATION_SECONDS)
                .remove(KEY_PAUSED_REMAINING)
                .remove(KEY_BLOCKED_PACKAGES)
                .remove(KEY_STRICT_MODE)
                .remove(KEY_SESSION_NAME)
                .remove(KEY_SESSION_MODE)
                .remove(KEY_SESSION_PHASE)
                .remove(KEY_BREAK_DURATION_SECONDS)
                .remove(KEY_TOTAL_CYCLES)
                .remove(KEY_CURRENT_CYCLE)
                .remove(KEY_PHASE_START_TIME_MS)
                .remove(KEY_ACTIVE_SEGMENT_START_MS)
                .remove(KEY_ACCUMULATED_FOCUS_MS)
                .remove(KEY_ACCUMULATED_BREAK_MS)
                .remove(KEY_PAUSE_STARTED_AT_MS)
                .remove(KEY_ACCUMULATED_PAUSED_MS)
                .remove(KEY_SESSION_NOTE)
                .remove(KEY_SESSION_TAGS_JSON)
                .remove(KEY_SESSION_SCHEDULE_ID)
                .remove(KEY_INTERRUPTED_FOCUS_REMAINING)
                .commit()
        }
    }

    fun isInitialSetupCompleted(): Boolean {
        return prefs.getBoolean(KEY_INITIAL_SETUP_COMPLETED, false)
    }

    fun setInitialSetupCompleted(completed: Boolean) {
        prefs.edit().putBoolean(KEY_INITIAL_SETUP_COMPLETED, completed).apply()
    }

    fun isBatteryProtectionReviewed(): Boolean {
        return prefs.getBoolean(KEY_BATTERY_PROTECTION_REVIEWED, false)
    }

    fun setBatteryProtectionReviewed(reviewed: Boolean) {
        prefs.edit().putBoolean(KEY_BATTERY_PROTECTION_REVIEWED, reviewed).apply()
    }

    fun isBlockingPaused(): Boolean {
        return prefs.getBoolean(KEY_BLOCKING_PAUSED, false)
    }

    fun setBlockingPaused(paused: Boolean) {
        prefs.edit().putBoolean(KEY_BLOCKING_PAUSED, paused).commit()
    }

    /**
     * Retrieves the current persisted LockState (for backward compatibility).
     */
    fun getLockState(): LockState {
        val session = loadSession()
        val lockStatus = when (session.status) {
            SessionStatus.ACTIVE -> if (session.isExpired) LockStatus.COMPLETED else LockStatus.ACTIVE
            SessionStatus.COMPLETED -> LockStatus.COMPLETED
            SessionStatus.IDLE -> LockStatus.IDLE
        }
        return LockState(
            status = lockStatus,
            targetPackage = session.primaryPackage ?: session.blockedPackages.sorted().firstOrNull() ?: "",
            targetAppName = session.primaryAppLabel ?: "",
            startTimeMs = session.startTimeMillis,
            expirationTimeMs = session.endTimeMillis,
            durationSeconds = session.totalDurationSeconds
        )
    }
}
