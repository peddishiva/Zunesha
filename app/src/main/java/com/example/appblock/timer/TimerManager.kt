package com.example.appblock.timer

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import com.example.BuildConfig
import com.example.appblock.receiver.BlockExpirationReceiver
import com.example.appblock.receiver.ScheduleReceiver

/**
 * Manages OS-level alarm scheduling for timer/phase expiration and local focus schedules
 * using AlarmManager with graceful fallback when SCHEDULE_EXACT_ALARM is denied.
 */
class TimerManager(
    private val context: Context,
    private val alarmManager: AlarmManager? = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager,
    internal var clockProvider: () -> Long = { System.currentTimeMillis() }
) {

    companion object {
        private const val TAG = "AppBlock"
        const val ACTION_EXPIRE_BLOCK = "com.example.appblock.ACTION_EXPIRE_BLOCK"
        const val EXTRA_PACKAGE_NAME = "extra_package_name"
        const val EXTRA_APP_NAME = "extra_app_name"
        const val EXTRA_EXPIRATION_TIME_MS = "extra_expiration_time_ms"
        const val EXTRA_SESSION_ID = "extra_session_id"
        private const val REQUEST_CODE = 9001

        const val EXTRA_SCHEDULE_ID = "extra_schedule_id"
        const val EXTRA_SCHEDULED_TIME_MS = "extra_scheduled_time_ms"
        private const val REQUEST_CODE_SCHEDULE = 9101
    }

    fun canScheduleExactAlarms(): Boolean {
        val am = alarmManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                am.canScheduleExactAlarms()
            } catch (e: Exception) {
                Log.w(TAG, "Error checking canScheduleExactAlarms: ${e.message}")
                false
            }
        } else {
            true
        }
    }

    fun getExactAlarmSettingsIntent(): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            null
        }
    }

    fun getNotificationSettingsIntent(): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    fun scheduleExpiration(
        triggerAtMillis: Long,
        targetPackage: String,
        appName: String,
        sessionId: String = ""
    ) {
        if (alarmManager == null) {
            Log.e(TAG, "AlarmManager service is unavailable. Cannot schedule expiration alarm.")
            return
        }

        val now = clockProvider()
        if (triggerAtMillis <= now) {
            Log.w(TAG, "Expiration trigger time is in the past ($triggerAtMillis <= $now). Triggering immediate expiration.")
            triggerImmediateExpiration(targetPackage, appName, triggerAtMillis, sessionId)
            return
        }

        val intent = Intent(context, BlockExpirationReceiver::class.java).apply {
            action = ACTION_EXPIRE_BLOCK
            putExtra(EXTRA_PACKAGE_NAME, targetPackage)
            putExtra(EXTRA_APP_NAME, appName)
            putExtra(EXTRA_EXPIRATION_TIME_MS, triggerAtMillis)
            putExtra(EXTRA_SESSION_ID, sessionId)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val secondsUntilExpire = (triggerAtMillis - now) / 1000L
        if (BuildConfig.DEBUG) {
            Log.i(
                TAG,
                "Scheduling OS alarm for package '$targetPackage' at $triggerAtMillis (in ${secondsUntilExpire}s)"
            )
        }

        scheduleSingleAlarm(triggerAtMillis, pendingIntent, "expiration")
    }

    fun scheduleFocusScheduleAlarm(
        triggerAtMillis: Long,
        scheduleId: String
    ) {
        if (alarmManager == null || scheduleId.isBlank()) return
        val intent = Intent(context, ScheduleReceiver::class.java).apply {
            action = ScheduleReceiver.ACTION_TRIGGER_SCHEDULE
            putExtra(EXTRA_SCHEDULE_ID, scheduleId)
            putExtra(EXTRA_SCHEDULED_TIME_MS, triggerAtMillis)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_SCHEDULE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleSingleAlarm(triggerAtMillis, pendingIntent, "schedule($scheduleId)")
    }

    fun cancelFocusScheduleAlarm() {
        val am = alarmManager ?: return
        val intent = Intent(context, ScheduleReceiver::class.java).apply {
            action = ScheduleReceiver.ACTION_TRIGGER_SCHEDULE
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_SCHEDULE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        try {
            am.cancel(pendingIntent)
            pendingIntent.cancel()
        } catch (e: Exception) {
            Log.w(TAG, "Error canceling schedule alarm: ${e.message}")
        }
    }

    private fun scheduleSingleAlarm(triggerAtMillis: Long, pendingIntent: PendingIntent, label: String) {
        val am = alarmManager ?: return
        val exactPermitted = canScheduleExactAlarms()
        try {
            if (exactPermitted) {
                am.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
                if (BuildConfig.DEBUG) {
                    Log.i(TAG, "AlarmManager exact alarm scheduled successfully for $label (setExactAndAllowWhileIdle)")
                }
            } else {
                if (BuildConfig.DEBUG) {
                    Log.w(TAG, "Exact alarm permission not granted. Falling back to setAndAllowWhileIdle for $label.")
                }
                am.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
                if (BuildConfig.DEBUG) {
                    Log.i(TAG, "AlarmManager inexact alarm scheduled successfully for $label (fallback)")
                }
            }
        } catch (se: SecurityException) {
            Log.w(TAG, "SecurityException scheduling exact alarm for $label. Falling back to setAndAllowWhileIdle.", se)
            try {
                am.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            } catch (fallbackEx: Exception) {
                Log.e(TAG, "Failed to schedule fallback alarm for $label.", fallbackEx)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error scheduling alarm for $label.", e)
        }
    }

    private fun triggerImmediateExpiration(
        targetPackage: String,
        appName: String,
        expirationTimeMs: Long,
        sessionId: String = ""
    ) {
        try {
            val intent = Intent(context, BlockExpirationReceiver::class.java).apply {
                action = ACTION_EXPIRE_BLOCK
                putExtra(EXTRA_PACKAGE_NAME, targetPackage)
                putExtra(EXTRA_APP_NAME, appName)
                putExtra(EXTRA_EXPIRATION_TIME_MS, expirationTimeMs)
                putExtra(EXTRA_SESSION_ID, sessionId)
            }
            context.sendBroadcast(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send immediate expiration broadcast", e)
        }
    }

    fun cancelExpiration() {
        if (alarmManager == null) return

        val intent = Intent(context, BlockExpirationReceiver::class.java).apply {
            action = ACTION_EXPIRE_BLOCK
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )

        if (pendingIntent != null) {
            if (BuildConfig.DEBUG) {
                Log.i(TAG, "Canceling scheduled expiration alarm")
            }
            try {
                alarmManager.cancel(pendingIntent)
                pendingIntent.cancel()
            } catch (e: Exception) {
                Log.w(TAG, "Error canceling alarm: ${e.message}")
            }
        }
    }
}
