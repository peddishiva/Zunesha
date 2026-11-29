package com.example.appblock.timer

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.appblock.model.PendingSchedulePrompt
import com.example.appblock.receiver.ScheduleReceiver

class ZuneshaNotificationHelper(
    private val context: Context,
    internal var permissionChecker: ((Context) -> Boolean)? = null
) {
    companion object {
        private const val TAG = "ZuneshaNotify"
        const val CHANNEL_SCHEDULES = "zunesha_focus_schedules"
        const val CHANNEL_LIMITS = "zunesha_app_limits"
        const val SCHEDULE_NOTIFICATION_ID = 4101
        private const val LIMIT_NOTIFICATION_BASE_ID = 4200

        const val EXTRA_SCHEDULE_ACTION = "extra_schedule_action"
        const val EXTRA_SCHEDULE_ID = "extra_schedule_id"
        const val ACTION_START_FROM_NOTIFICATION = "start_from_notification"
        const val ACTION_PROMPT_FROM_NOTIFICATION = "prompt_from_notification"
    }

    private val notificationManager: NotificationManager?
        get() = context.applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

    fun hasNotificationPermission(): Boolean {
        permissionChecker?.let { return it(context) }
        val nm = notificationManager ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            nm.areNotificationsEnabled()
        } else {
            true
        }
    }

    fun ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = notificationManager ?: return

        val scheduleChannel = NotificationChannel(
            CHANNEL_SCHEDULES,
            "Focus Schedules",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Prompts when a scheduled focus session is ready to start or skip"
        }

        val limitChannel = NotificationChannel(
            CHANNEL_LIMITS,
            "Daily App Limit Reminders",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Reminders when you approach or reach a daily app limit"
        }

        nm.createNotificationChannel(scheduleChannel)
        nm.createNotificationChannel(limitChannel)
    }

    /**
     * Posts a local notification prompting the user to start or skip a scheduled session.
     * Complies with Android 10-16 background activity restrictions by avoiding background Activity starts
     * and full-screen intents; clicking either notification action carries user interaction privilege.
     */
    fun showSchedulePromptNotification(prompt: PendingSchedulePrompt): Boolean {
        if (!hasNotificationPermission()) {
            Log.i(TAG, "POST_NOTIFICATIONS denied or disabled; keeping pending schedule prompt in-app only.")
            return false
        }
        val nm = notificationManager ?: return false
        ensureChannels()

        val openPromptIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_SCHEDULE_ID, prompt.scheduleId)
            putExtra(EXTRA_SCHEDULE_ACTION, ACTION_PROMPT_FROM_NOTIFICATION)
        }
        val contentPending = PendingIntent.getActivity(
            context,
            41010,
            openPromptIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val startIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_SCHEDULE_ID, prompt.scheduleId)
            putExtra(EXTRA_SCHEDULE_ACTION, ACTION_START_FROM_NOTIFICATION)
        }
        val startPending = PendingIntent.getActivity(
            context,
            41011,
            startIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val skipIntent = Intent(context, ScheduleReceiver::class.java).apply {
            action = ScheduleReceiver.ACTION_SKIP_SCHEDULE
            putExtra(EXTRA_SCHEDULE_ID, prompt.scheduleId)
        }
        val skipPending = PendingIntent.getBroadcast(
            context,
            41012,
            skipIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val modeLabel = if (prompt.strictMode) "Strict Mode" else "Standard Mode"
        val bodyText = "${prompt.durationMinutes} min • ${prompt.packages.size} app(s) • $modeLabel"

        val notification = NotificationCompat.Builder(context, CHANNEL_SCHEDULES)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Focus Schedule: ${prompt.scheduleName}")
            .setContentText(bodyText)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPending)
            .addAction(0, "Start Focus", startPending)
            .addAction(0, "Skip", skipPending)
            .build()

        return try {
            nm.notify(SCHEDULE_NOTIFICATION_ID, notification)
            true
        } catch (se: SecurityException) {
            Log.w(TAG, "SecurityException posting schedule notification: ${se.message}")
            false
        }
    }

    fun cancelScheduleNotification() {
        try {
            notificationManager?.cancel(SCHEDULE_NOTIFICATION_ID)
        } catch (_: Exception) {
            // ignore
        }
    }

    fun showLimitReminderNotification(
        packageName: String,
        appName: String,
        usedMinutes: Int,
        limitMinutes: Int,
        isReached: Boolean = false
    ): Boolean {
        if (!hasNotificationPermission()) return false
        val nm = notificationManager ?: return false
        ensureChannels()

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPending = PendingIntent.getActivity(
            context,
            42000 + (packageName.hashCode() and 0x0FFF),
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (isReached) {
            "$appName daily limit reached"
        } else {
            "$appName daily limit reminder"
        }
        val message = "Used ~${usedMinutes} min of ${limitMinutes} min daily limit today."

        val notification = NotificationCompat.Builder(context, CHANNEL_LIMITS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(contentPending)
            .build()

        return try {
            nm.notify(LIMIT_NOTIFICATION_BASE_ID + (packageName.hashCode() and 0x0FFF), notification)
            true
        } catch (se: SecurityException) {
            Log.w(TAG, "SecurityException posting limit notification: ${se.message}")
            false
        }
    }
}
