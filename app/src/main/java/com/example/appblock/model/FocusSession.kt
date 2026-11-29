package com.example.appblock.model

enum class SessionStatus {
    IDLE,
    ACTIVE,
    COMPLETED
}

enum class SessionMode {
    COUNTDOWN,
    STOPWATCH
}

enum class SessionPhase {
    FOCUS,
    BREAK
}

enum class SessionOutcome {
    COMPLETED,
    CANCELLED,
    INTERRUPTED
}

/**
 * Immutable domain representation of a focus session.
 * For countdown/break phases, [endTimeMillis] and [pausedRemainingMillis] are authoritative.
 * Elapsed focus, pause, and break durations are accumulated across phase and pause boundaries
 * so summaries and history stay consistent across restarts, reboots, and delayed alarms.
 */
data class FocusSession(
    val sessionId: String = "",
    val status: SessionStatus = SessionStatus.IDLE,
    val blockedPackages: Set<String> = emptySet(),
    val primaryPackage: String? = null,
    val primaryAppLabel: String? = null,
    val startTimeMillis: Long = 0L,
    val endTimeMillis: Long = 0L,
    val totalDurationSeconds: Long = 0L,
    val strictMode: Boolean = false,
    val sessionName: String = "Focus Session",
    val pausedRemainingMillis: Long? = null,
    val mode: SessionMode = SessionMode.COUNTDOWN,
    val phase: SessionPhase = SessionPhase.FOCUS,
    val breakDurationSeconds: Long = 0L,
    val totalCycles: Int = 1,
    val currentCycle: Int = 1,
    val phaseStartTimeMillis: Long = startTimeMillis,
    val activeSegmentStartMillis: Long = 0L,
    val accumulatedFocusMillis: Long = 0L,
    val accumulatedBreakMillis: Long = 0L,
    val pauseStartedAtMillis: Long? = null,
    val accumulatedPausedMillis: Long = 0L,
    val note: String = "",
    val tags: Set<String> = emptySet(),
    val scheduleId: String? = null,
    // Non-null during a manual break; zero denotes an open-ended stopwatch.
    val interruptedFocusRemainingMillis: Long? = null
) {
    val isPaused: Boolean
        get() = status == SessionStatus.ACTIVE && (pausedRemainingMillis != null || pauseStartedAtMillis != null)

    val isOnBreak: Boolean
        get() = status == SessionStatus.ACTIVE && phase == SessionPhase.BREAK

    val isStopwatch: Boolean
        get() = mode == SessionMode.STOPWATCH

    val isActive: Boolean
        get() = isActiveAt(System.currentTimeMillis())

    val isExpired: Boolean
        get() = isExpiredAt(System.currentTimeMillis())

    val remainingMillis: Long
        get() = remainingMillisAt(System.currentTimeMillis())

    val remainingSeconds: Long
        get() = remainingMillis / 1000L

    val elapsedFocusMillis: Long
        get() = computeFocusMillis(System.currentTimeMillis())

    val elapsedBreakMillis: Long
        get() = computeBreakMillis(System.currentTimeMillis())

    val elapsedPausedMillis: Long
        get() = computePausedMillis(System.currentTimeMillis())

    val progress: Float
        get() {
            if (mode == SessionMode.STOPWATCH) return 0f
            val targetSeconds = if (phase == SessionPhase.BREAK && breakDurationSeconds > 0L) {
                breakDurationSeconds
            } else {
                totalDurationSeconds
            }
            if (targetSeconds <= 0L) return 0f
            val elapsed = targetSeconds - remainingSeconds
            return (elapsed.toFloat() / targetSeconds.toFloat()).coerceIn(0f, 1f)
        }

    fun isActiveAt(nowMs: Long): Boolean {
        if (status != SessionStatus.ACTIVE || isPaused) return false
        if (mode == SessionMode.STOPWATCH && phase == SessionPhase.FOCUS) return true
        return nowMs < endTimeMillis
    }

    fun isExpiredAt(nowMs: Long): Boolean {
        if (status != SessionStatus.ACTIVE || isPaused) return false
        if (mode == SessionMode.STOPWATCH && phase == SessionPhase.FOCUS) return false
        return nowMs >= endTimeMillis
    }

    fun remainingMillisAt(nowMs: Long): Long {
        if (status != SessionStatus.ACTIVE) return 0L
        if (mode == SessionMode.STOPWATCH && phase == SessionPhase.FOCUS) return 0L
        pausedRemainingMillis?.let { return maxOf(0L, it) }
        return maxOf(0L, endTimeMillis - nowMs)
    }

    /**
     * Only active unpaused FOCUS windows block selected distraction apps.
     * During PAUSE and BREAK phases, selected apps are available cleanly (except never pausable in Strict Mode).
     */
    fun isBlockingActiveAt(nowMs: Long = System.currentTimeMillis()): Boolean {
        return phase == SessionPhase.FOCUS && isActiveAt(nowMs)
    }

    fun isPackageBlocked(packageName: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!isBlockingActiveAt(nowMs)) return false
        return blockedPackages.contains(packageName)
    }

    fun currentSegmentElapsedMillis(nowMs: Long): Long {
        if (status != SessionStatus.ACTIVE || isPaused || activeSegmentStartMillis <= 0L) return 0L
        val effectiveNow = if (mode == SessionMode.STOPWATCH && phase == SessionPhase.FOCUS) {
            nowMs
        } else if (endTimeMillis > 0L) {
            minOf(nowMs, endTimeMillis)
        } else {
            nowMs
        }
        return (effectiveNow - activeSegmentStartMillis).coerceAtLeast(0L)
    }

    fun computeFocusMillis(nowMs: Long = System.currentTimeMillis()): Long {
        val currentFocus = if (phase == SessionPhase.FOCUS) currentSegmentElapsedMillis(nowMs) else 0L
        return accumulatedFocusMillis + currentFocus
    }

    fun computeBreakMillis(nowMs: Long = System.currentTimeMillis()): Long {
        val currentBreak = if (phase == SessionPhase.BREAK) currentSegmentElapsedMillis(nowMs) else 0L
        return accumulatedBreakMillis + currentBreak
    }

    fun computePausedMillis(nowMs: Long = System.currentTimeMillis()): Long {
        val pauseStart = pauseStartedAtMillis
        val currentPause = if (status == SessionStatus.ACTIVE && isPaused && pauseStart != null) {
            (nowMs - pauseStart).coerceAtLeast(0L)
        } else {
            0L
        }
        return accumulatedPausedMillis + currentPause
    }

    fun isPackageBlocked(packageName: String): Boolean {
        return isPackageBlocked(packageName, System.currentTimeMillis())
    }
}
