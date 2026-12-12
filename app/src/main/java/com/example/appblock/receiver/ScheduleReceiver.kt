package com.example.appblock.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.example.appblock.domain.ScheduleManager
import com.example.appblock.timer.TimerManager
import com.example.appblock.timer.ZuneshaNotificationHelper

/**
 * Handles local focus schedule alarms and explicit notification Skip actions.
 * Does not launch Activities directly from background alarms in compliance with Android 10-16 BAL rules.
 */
class ScheduleReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "ScheduleReceiver"
        const val ACTION_TRIGGER_SCHEDULE = "com.example.appblock.ACTION_TRIGGER_SCHEDULE"
        const val ACTION_SKIP_SCHEDULE = "com.example.appblock.ACTION_SKIP_SCHEDULE"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val manager = ScheduleManager(context)
        when (action) {
            ACTION_TRIGGER_SCHEDULE -> {
                val scheduleId = intent.getStringExtra(TimerManager.EXTRA_SCHEDULE_ID) ?: return
                val scheduledTimeMs = intent.getLongExtra(TimerManager.EXTRA_SCHEDULED_TIME_MS, 0L)
                if (BuildConfig.DEBUG) Log.i(TAG, "Schedule alarm fired for scheduleId=$scheduleId at $scheduledTimeMs")
                manager.handleScheduleAlarm(scheduleId, scheduledTimeMs)
            }
            ACTION_SKIP_SCHEDULE -> {
                val scheduleId = intent.getStringExtra(ZuneshaNotificationHelper.EXTRA_SCHEDULE_ID)
                    ?: intent.getStringExtra(TimerManager.EXTRA_SCHEDULE_ID)
                    ?: return
                if (BuildConfig.DEBUG) Log.i(TAG, "User skipped pending schedule '$scheduleId' from notification action")
                manager.skipPendingSchedule(scheduleId)
            }
        }
    }
}
