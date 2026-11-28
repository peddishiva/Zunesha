package com.example.appblock.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.appblock.data.BlockPreferences
import com.example.appblock.timer.TimerManager
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * BroadcastReceiver invoked by AlarmManager when a focus timer expires.
 * Marks the session as completed, allowing normal application access.
 */
class BlockExpirationReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "AppBlock"

        // In-memory event stream to notify active ViewModel / UI when timer completes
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

        val completedSession = prefs.completeSessionIfMatching(
            expectedSessionId = expectedSessionId,
            expectedEndTimeMs = expectedEndTimeMs,
            nowMs = System.currentTimeMillis()
        ) ?: return

        val targetPackage = intent.getStringExtra(TimerManager.EXTRA_PACKAGE_NAME)
            ?.takeIf { it.isNotBlank() }
            ?: completedSession.blockedPackages.firstOrNull() ?: ""

        val targetAppName = intent.getStringExtra(TimerManager.EXTRA_APP_NAME)
            ?.takeIf { it.isNotBlank() }
            ?: completedSession.primaryAppLabel ?: targetPackage

        Log.i(
            TAG,
            "Focus timer reached zero for session '${completedSession.sessionId}', package '$targetPackage' ($targetAppName). Session completed."
        )
        _expirationEvents.tryEmit(targetPackage)
    }
}

