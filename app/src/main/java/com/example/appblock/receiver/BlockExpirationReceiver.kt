package com.example.appblock.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.appblock.data.BlockPreferences
import com.example.appblock.model.SessionMode
import com.example.appblock.model.SessionPhase
import com.example.appblock.model.SessionStatus
import com.example.appblock.timer.TimerManager
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * BroadcastReceiver invoked by AlarmManager when a focus timer or break phase expires.
 * Advances multi-cycle sessions to breaks/next focus rounds or marks completion cleanly.
 */
class BlockExpirationReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "AppBlock"

        private val _expirationEvents = MutableSharedFlow<String>(extraBufferCapacity = 1)
        val expirationEvents: SharedFlow<String> = _expirationEvents.asSharedFlow()
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action
        Log.i(TAG, "BlockExpirationReceiver triggered with action: $action")

        if (action != TimerManager.ACTION_EXPIRE_BLOCK) {
            Log.w(TAG, "Ignoring unexpected expiration broadcast action: $action")
            return
        }

        val prefs = BlockPreferences(context)
        val expectedSessionId = intent.getStringExtra(TimerManager.EXTRA_SESSION_ID) ?: ""
        val expectedEndTimeMs = intent.getLongExtra(TimerManager.EXTRA_EXPIRATION_TIME_MS, 0L)

        val updatedSession = prefs.completeSessionIfMatching(
            expectedSessionId = expectedSessionId,
            expectedEndTimeMs = expectedEndTimeMs,
            nowMs = System.currentTimeMillis()
        ) ?: return

        val targetPackage = intent.getStringExtra(TimerManager.EXTRA_PACKAGE_NAME)
            ?.takeIf { it.isNotBlank() }
            ?: updatedSession.primaryPackage
            ?: updatedSession.blockedPackages.firstOrNull() ?: ""

        val targetAppName = intent.getStringExtra(TimerManager.EXTRA_APP_NAME)
            ?.takeIf { it.isNotBlank() }
            ?: updatedSession.primaryAppLabel ?: targetPackage

        if (updatedSession.status == SessionStatus.ACTIVE &&
            !updatedSession.isPaused &&
            !(updatedSession.mode == SessionMode.STOPWATCH && updatedSession.phase == SessionPhase.FOCUS)
        ) {
            TimerManager(context).scheduleExpiration(
                triggerAtMillis = updatedSession.endTimeMillis,
                targetPackage = updatedSession.primaryPackage ?: targetPackage,
                appName = updatedSession.primaryAppLabel ?: targetAppName,
                sessionId = updatedSession.sessionId
            )
            Log.i(
                TAG,
                "Focus phase transitioned for session '${updatedSession.sessionId}': phase=${updatedSession.phase}, cycle=${updatedSession.currentCycle}/${updatedSession.totalCycles}"
            )
        } else {
            Log.i(
                TAG,
                "Focus timer reached zero for session '${updatedSession.sessionId}', package '$targetPackage' ($targetAppName). Session completed."
            )
        }

        _expirationEvents.tryEmit(targetPackage)
    }
}
