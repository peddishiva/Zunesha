package com.example.appblock.domain

import com.example.appblock.model.FocusSession
import com.example.appblock.model.SessionStatus

sealed class SessionActionResult {
    object Success : SessionActionResult()
    data class Rejected(val reason: String) : SessionActionResult()
}

/**
 * Enforces Strict Mode at the application/domain state layer.
 * While Strict Mode is active:
 * - Reject cancelSession()
 * - Reject pauseSession() / taking manual unscheduled breaks / skipping breaks early
 * - Reject modifyBlockedApps()
 * - Reject changeDuration()
 * - Reject changing Strict Mode
 * - Reject starting a replacement session
 */
class StrictModeController {

    private fun isStrictLocked(session: FocusSession, nowMs: Long = System.currentTimeMillis()): Boolean {
        return session.status == SessionStatus.ACTIVE && session.strictMode && !session.isExpiredAt(nowMs)
    }

    fun canCancelSession(session: FocusSession, nowMs: Long = System.currentTimeMillis()): SessionActionResult {
        if (isStrictLocked(session, nowMs)) {
            return SessionActionResult.Rejected(
                "Strict Mode is active. Session cannot be cancelled until the timer expires."
            )
        }
        return SessionActionResult.Success
    }

    fun canPauseSession(session: FocusSession, nowMs: Long = System.currentTimeMillis()): SessionActionResult {
        if (session.status == SessionStatus.ACTIVE && session.strictMode && !session.isExpiredAt(nowMs)) {
            return SessionActionResult.Rejected(
                "Strict Mode sessions cannot be paused."
            )
        }
        return SessionActionResult.Success
    }

    fun canTakeManualBreak(session: FocusSession, nowMs: Long = System.currentTimeMillis()): SessionActionResult {
        if (session.status == SessionStatus.ACTIVE && session.strictMode && !session.isExpiredAt(nowMs)) {
            return SessionActionResult.Rejected(
                "Strict Mode sessions cannot start an early break until the focus round ends."
            )
        }
        return SessionActionResult.Success
    }

    fun canSkipBreak(session: FocusSession, nowMs: Long = System.currentTimeMillis()): SessionActionResult {
        if (session.status == SessionStatus.ACTIVE && session.strictMode && !session.isExpiredAt(nowMs)) {
            return SessionActionResult.Rejected(
                "Strict Mode break timers run automatically until the full session finishes."
            )
        }
        return SessionActionResult.Success
    }

    fun canModifyBlockedApps(session: FocusSession, nowMs: Long = System.currentTimeMillis()): SessionActionResult {
        if (isStrictLocked(session, nowMs)) {
            return SessionActionResult.Rejected(
                "Strict Mode is active. Blocked apps cannot be modified during an active session."
            )
        }
        return SessionActionResult.Success
    }

    fun canChangeDuration(session: FocusSession, nowMs: Long = System.currentTimeMillis()): SessionActionResult {
        if (isStrictLocked(session, nowMs)) {
            return SessionActionResult.Rejected(
                "Strict Mode is active. Duration cannot be changed during an active session."
            )
        }
        return SessionActionResult.Success
    }

    fun canChangeStrictMode(session: FocusSession, nowMs: Long = System.currentTimeMillis()): SessionActionResult {
        if (isStrictLocked(session, nowMs)) {
            return SessionActionResult.Rejected(
                "Strict Mode is active and cannot be toggled off while a session is running."
            )
        }
        return SessionActionResult.Success
    }

    fun canStartSession(currentSession: FocusSession, nowMs: Long = System.currentTimeMillis()): SessionActionResult {
        if (isStrictLocked(currentSession, nowMs)) {
            return SessionActionResult.Rejected(
                "A strict focus session is currently in progress."
            )
        }
        return SessionActionResult.Success
    }
}
