package com.example.appblock.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.example.appblock.data.BlockPreferences
import com.example.appblock.domain.AppLimitsManager
import com.example.appblock.domain.ScheduleManager
import com.example.appblock.model.SessionMode
import com.example.appblock.model.SessionPhase
import com.example.appblock.model.SessionStatus
import com.example.appblock.timer.TimerManager

/**
 * Handles device boot, time/timezone changes, and app upgrades to keep session timers,
 * daily app limits, and local focus schedules consistent.
 */
class BootReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "AppBlock"
        private val SUPPORTED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED
        )
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action !in SUPPORTED_ACTIONS) return

        if (BuildConfig.DEBUG) Log.i(TAG, "BootReceiver received $action. Reconciling sessions, daily limits, and schedules...")

        // Reconcile daily limit resets (handles midnight, date, and timezone shifts)
        try {
            AppLimitsManager(context).getAllLimits()
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) Log.w(TAG, "Failed reconciling daily limits on $action: ${e.message}")
        }

        // Reschedule local focus schedules for new clock/timezone/boot
        try {
            ScheduleManager(context).rescheduleNextAlarm()
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) Log.w(TAG, "Failed rescheduling focus schedules on $action: ${e.message}")
        }

        val prefs = BlockPreferences(context)
        val session = prefs.loadSession()

        if (session.status != SessionStatus.ACTIVE || session.isPaused) {
            if (BuildConfig.DEBUG) Log.d(TAG, "No active unpaused session on $action.")
            return
        }

        if (session.mode == SessionMode.STOPWATCH && session.phase == SessionPhase.FOCUS) {
            if (BuildConfig.DEBUG) Log.d(TAG, "Active stopwatch session preserved across $action (elapsed ${session.elapsedFocusMillis / 1000L}s).")
            return
        }

        val now = System.currentTimeMillis()
        val reconciled = prefs.reconcileIfExpired(now)

        if (reconciled.status != SessionStatus.ACTIVE) {
            if (BuildConfig.DEBUG) Log.i(TAG, "Session expired while device was powered off / before $action. Marked completed.")
            return
        }

        val remainingSeconds = ((reconciled.endTimeMillis - now) / 1000L).coerceAtLeast(0L)
        if (BuildConfig.DEBUG) Log.i(TAG, "Session is still active (phase=${reconciled.phase}, expires in ${remainingSeconds}s). Rescheduling alarm...")
        val primaryPackage = reconciled.primaryPackage
            ?: reconciled.blockedPackages.sorted().firstOrNull()
            ?: ""
        try {
            val timerManager = TimerManager(context)
            val exactAlarmAvailable = timerManager.canScheduleExactAlarms()
            if (BuildConfig.DEBUG) Log.i(TAG, "BootReceiver exact alarm available: $exactAlarmAvailable")
            timerManager.scheduleExpiration(
                triggerAtMillis = reconciled.endTimeMillis,
                targetPackage = primaryPackage,
                appName = reconciled.primaryAppLabel ?: primaryPackage,
                sessionId = reconciled.sessionId
            )
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.w(
                    TAG,
                    "Failed to reschedule alarm (non-fatal; endTimeMillis remains authoritative): ${e.message}",
                    e
                )
            }
        }
    }
}
