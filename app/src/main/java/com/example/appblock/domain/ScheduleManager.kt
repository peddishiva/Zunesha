package com.example.appblock.domain

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.example.appblock.data.AppRepository
import com.example.appblock.data.BlockPreferences
import com.example.appblock.data.FocusJsonCodec
import com.example.appblock.model.FocusSchedule
import com.example.appblock.model.PendingSchedulePrompt
import com.example.appblock.model.SessionMode
import com.example.appblock.model.SessionStatus
import com.example.appblock.timer.TimerManager
import com.example.appblock.timer.ZuneshaNotificationHelper
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/**
 * Manages local scheduled focus reminders with days, times, selected apps, notifications,
 * and background-restriction-safe start/skip prompts across reboots, timezones, and delayed alarms.
 */
class ScheduleManager(
    private val context: Context,
    private val preferences: BlockPreferences = BlockPreferences(context),
    private val sessionManager: FocusSessionManager = FocusSessionManager(context, preferences),
    private val appRepository: AppRepository = AppRepository(context, preferences),
    private val timerManager: TimerManager = TimerManager(context),
    private val notificationHelper: ZuneshaNotificationHelper = ZuneshaNotificationHelper(context),
    internal var clockProvider: () -> Long = { System.currentTimeMillis() },
    internal var timeZoneProvider: () -> TimeZone = { TimeZone.getDefault() }
) {
    companion object {
        private const val TAG = "ScheduleManager"
    }

    fun getSchedules(): List<FocusSchedule> = preferences.getFocusSchedules()

    fun getPendingPrompt(): PendingSchedulePrompt? = preferences.getPendingSchedulePrompt()

    fun saveSchedule(
        id: String? = null,
        name: String,
        daysOfWeek: Set<Int>,
        startHour: Int,
        startMinute: Int,
        durationMinutes: Int,
        breakMinutes: Int = 0,
        cycles: Int = 1,
        strictMode: Boolean = false,
        packages: Set<String>,
        enabled: Boolean = true
    ): SessionActionResult {
        if (packages.isEmpty()) {
            return SessionActionResult.Rejected("Select at least one app for the focus schedule.")
        }
        val validDays = daysOfWeek.filter { it in 1..7 }.toSet()
        if (validDays.isEmpty()) {
            return SessionActionResult.Rejected("Select at least one day of the week.")
        }
        if (durationMinutes <= 0) {
            return SessionActionResult.Rejected("Schedule duration must be greater than zero.")
        }

        val pkgValidation = appRepository.validatePackages(packages)
        if (pkgValidation.rejectedPackages.isNotEmpty()) {
            val details = pkgValidation.rejectedPackages.entries.joinToString("; ") { (pkg, reason) ->
                "$pkg (${appRepository.formatIneligibilityReason(reason)})"
            }
            return SessionActionResult.Rejected("Schedule contains protected or unavailable app(s): $details")
        }

        val scheduleId = id?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        val list = preferences.getFocusSchedules().toMutableList()
        val existing = list.firstOrNull { it.id == scheduleId }
        val clampedHour = startHour.coerceIn(0, 23)
        val clampedMinute = startMinute.coerceIn(0, 59)
        val timingChangedOrReenabled = existing != null && (
            existing.daysOfWeek != validDays ||
                existing.startHour != clampedHour ||
                existing.startMinute != clampedMinute ||
                (!existing.enabled && enabled)
            )

        val updated = FocusSchedule(
            id = scheduleId,
            name = name.trim().ifBlank { "Scheduled Focus" },
            daysOfWeek = validDays,
            startHour = clampedHour,
            startMinute = clampedMinute,
            durationMinutes = durationMinutes.coerceIn(1, 360),
            breakMinutes = breakMinutes.coerceIn(0, 60),
            cycles = cycles.coerceIn(1, 8),
            strictMode = strictMode,
            packages = pkgValidation.validPackages,
            enabled = enabled,
            lastTriggeredDateKey = if (timingChangedOrReenabled) null else existing?.lastTriggeredDateKey,
            skippedDateKey = if (timingChangedOrReenabled) null else existing?.skippedDateKey
        )
        list.removeAll { it.id == scheduleId }
        list.add(updated)
        preferences.saveFocusSchedules(list.sortedWith(compareBy<FocusSchedule> { it.startHour }.thenBy { it.startMinute }))
        rescheduleNextAlarm()
        return SessionActionResult.Success
    }

    fun setScheduleEnabled(scheduleId: String, enabled: Boolean) {
        val list = preferences.getFocusSchedules().map {
            if (it.id == scheduleId) it.copy(enabled = enabled) else it
        }
        preferences.saveFocusSchedules(list)
        if (!enabled && preferences.getPendingSchedulePrompt()?.scheduleId == scheduleId) {
            preferences.savePendingSchedulePrompt(null)
            notificationHelper.cancelScheduleNotification()
        }
        rescheduleNextAlarm()
    }

    fun deleteSchedule(scheduleId: String) {
        val list = preferences.getFocusSchedules().filterNot { it.id == scheduleId }
        preferences.saveFocusSchedules(list)
        if (preferences.getPendingSchedulePrompt()?.scheduleId == scheduleId) {
            preferences.savePendingSchedulePrompt(null)
            notificationHelper.cancelScheduleNotification()
        }
        rescheduleNextAlarm()
    }

    /**
     * Computes the earliest future trigger timestamp (>= nowMs + 1s or next un-triggered occurrence)
     * in the active local [TimeZone].
     */
    fun computeNextTriggerMillis(
        schedule: FocusSchedule,
        nowMs: Long = clockProvider(),
        timeZone: TimeZone = timeZoneProvider()
    ): Long? {
        if (!schedule.enabled || schedule.daysOfWeek.isEmpty()) return null

        val cal = Calendar.getInstance(timeZone, Locale.US)
        for (offsetDays in 0..7) {
            cal.timeInMillis = nowMs
            cal.add(Calendar.DAY_OF_YEAR, offsetDays)
            cal.set(Calendar.HOUR_OF_DAY, schedule.startHour)
            cal.set(Calendar.MINUTE, schedule.startMinute)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)

            val candidateMs = cal.timeInMillis
            val isoDay = FocusJsonCodec.isoDayOfWeek(candidateMs, timeZone)
            val dateKey = FocusJsonCodec.localDateKey(candidateMs, timeZone)

            if (!schedule.daysOfWeek.contains(isoDay)) continue
            if (candidateMs <= nowMs) continue
            if (dateKey == schedule.lastTriggeredDateKey || dateKey == schedule.skippedDateKey) continue
            return candidateMs
        }
        return null
    }

    /**
     * Schedules the nearest upcoming enabled schedule with AlarmManager (or cancels if none enabled).
     */
    fun rescheduleNextAlarm(nowMs: Long = clockProvider()): Pair<String, Long>? {
        val tz = timeZoneProvider()
        val next = preferences.getFocusSchedules()
            .filter { it.enabled }
            .mapNotNull { schedule ->
                computeNextTriggerMillis(schedule, nowMs, tz)?.let { triggerMs ->
                    schedule.id to triggerMs
                }
            }
            .minByOrNull { it.second }

        if (next == null) {
            timerManager.cancelFocusScheduleAlarm()
            return null
        }

        timerManager.scheduleFocusScheduleAlarm(next.second, next.first)
        return next
    }

    /**
     * Handles a scheduled alarm callback. Respects Android background activity start limits by
     * persisting a prompt + posting a local notification rather than calling startActivity() directly.
     * Drops stale/expired schedules if AlarmManager delivered the broadcast after the window closed.
     */
    fun handleScheduleAlarm(
        scheduleId: String,
        scheduledTimeMs: Long,
        nowMs: Long = clockProvider()
    ): Boolean {
        val tz = timeZoneProvider()
        val schedules = preferences.getFocusSchedules()
        val schedule = schedules.firstOrNull { it.id == scheduleId } ?: run {
            rescheduleNextAlarm(nowMs)
            return false
        }
        if (!schedule.enabled) {
            rescheduleNextAlarm(nowMs)
            return false
        }

        val todayKey = FocusJsonCodec.localDateKey(nowMs, tz)
        val todayIso = FocusJsonCodec.isoDayOfWeek(nowMs, tz)
        if (!schedule.daysOfWeek.contains(todayIso)) {
            if (BuildConfig.DEBUG) Log.i(TAG, "Ignoring schedule '$scheduleId': weekday $todayIso not in ${schedule.daysOfWeek}")
            rescheduleNextAlarm(nowMs)
            return false
        }

        if (todayKey == schedule.lastTriggeredDateKey || todayKey == schedule.skippedDateKey) {
            if (BuildConfig.DEBUG) Log.i(TAG, "Ignoring duplicate schedule trigger '$scheduleId' for $todayKey")
            rescheduleNextAlarm(nowMs)
            return false
        }

        val effectiveScheduledMs = if (scheduledTimeMs > 0L) scheduledTimeMs else nowMs
        val maxWindowMs = (schedule.durationMinutes.toLong() * 60_000L).coerceAtLeast(15 * 60_000L)
        if (nowMs - effectiveScheduledMs > maxWindowMs) {
            if (BuildConfig.DEBUG) Log.w(TAG, "Schedule '$scheduleId' alarm delayed past scheduled window (${(nowMs - effectiveScheduledMs) / 1000L}s late). Skipping to next occurrence.")
            val updated = schedules.map {
                if (it.id == scheduleId) it.copy(lastTriggeredDateKey = todayKey) else it
            }
            preferences.saveFocusSchedules(updated)
            rescheduleNextAlarm(nowMs)
            return false
        }

        val currentSession = sessionManager.reconcileSessionState(nowMs)
        if (currentSession.status == SessionStatus.ACTIVE && currentSession.strictMode) {
            if (BuildConfig.DEBUG) Log.i(TAG, "Strict Mode session currently running; holding schedule '$scheduleId' without interruption.")
            val updated = schedules.map {
                if (it.id == scheduleId) it.copy(lastTriggeredDateKey = todayKey) else it
            }
            preferences.saveFocusSchedules(updated)
            rescheduleNextAlarm(nowMs)
            return false
        }

        val validation = appRepository.validatePackages(schedule.packages)
        if (validation.validPackages.isEmpty()) {
            if (BuildConfig.DEBUG) Log.w(TAG, "Schedule '$scheduleId' has no valid eligible packages left.")
            rescheduleNextAlarm(nowMs)
            return false
        }

        val prompt = PendingSchedulePrompt(
            scheduleId = schedule.id,
            scheduleName = schedule.name,
            scheduledTimeMillis = effectiveScheduledMs,
            dateKey = todayKey,
            packages = validation.validPackages,
            durationMinutes = schedule.durationMinutes,
            breakMinutes = schedule.breakMinutes,
            cycles = schedule.cycles,
            strictMode = schedule.strictMode
        )

        val updated = schedules.map {
            if (it.id == scheduleId) it.copy(lastTriggeredDateKey = todayKey, packages = validation.validPackages) else it
        }
        preferences.saveFocusSchedules(updated)
        preferences.savePendingSchedulePrompt(prompt)
        notificationHelper.showSchedulePromptNotification(prompt)
        rescheduleNextAlarm(nowMs)
        return true
    }

    /**
     * Explicitly starts a scheduled session when the user taps "Start Focus" in the notification or in-app prompt.
     */
    fun startPendingSchedule(scheduleId: String): SessionActionResult {
        val pending = preferences.getPendingSchedulePrompt()
            ?.takeIf { it.scheduleId == scheduleId }
            ?: return SessionActionResult.Rejected("No pending schedule prompt found for $scheduleId.")

        val result = sessionManager.startSession(
            packages = pending.packages,
            durationSeconds = pending.durationMinutes * 60L,
            strictMode = pending.strictMode,
            mode = SessionMode.COUNTDOWN,
            breakDurationSeconds = pending.breakMinutes * 60L,
            totalCycles = pending.cycles,
            sessionName = pending.scheduleName,
            tags = setOf("Scheduled"),
            scheduleId = pending.scheduleId
        )

        if (result is SessionActionResult.Success) {
            preferences.savePendingSchedulePrompt(null)
            notificationHelper.cancelScheduleNotification()
        }
        return result
    }

    fun skipPendingSchedule(scheduleId: String, nowMs: Long = clockProvider()) {
        val pending = preferences.getPendingSchedulePrompt()
        if (pending == null || pending.scheduleId == scheduleId) {
            preferences.savePendingSchedulePrompt(null)
        }
        notificationHelper.cancelScheduleNotification()
        val todayKey = FocusJsonCodec.localDateKey(nowMs, timeZoneProvider())
        val updated = preferences.getFocusSchedules().map {
            if (it.id == scheduleId) it.copy(skippedDateKey = todayKey) else it
        }
        preferences.saveFocusSchedules(updated)
        rescheduleNextAlarm(nowMs)
    }
}
