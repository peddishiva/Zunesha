package com.example.appblock.domain

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.example.appblock.data.AppRepository
import com.example.appblock.data.BlockPreferences
import com.example.appblock.data.FocusJsonCodec
import com.example.appblock.data.UsageStatsRepository
import com.example.appblock.model.AppDailyLimit
import com.example.appblock.model.DailyLimitEvaluation
import com.example.appblock.timer.ZuneshaNotificationHelper
import java.util.Locale
import java.util.TimeZone

/**
 * Manages per-app daily screen-time limits, usage reminders, configurable emergency access,
 * daily midnight/timezone resets, and strict precedence with active Focus Sessions.
 */
class AppLimitsManager(
    private val context: Context,
    private val preferences: BlockPreferences = BlockPreferences(context),
    private val usageStatsRepository: UsageStatsRepository = UsageStatsRepository(context),
    private val appRepository: AppRepository = AppRepository(context, preferences),
    private val notificationHelper: ZuneshaNotificationHelper = ZuneshaNotificationHelper(context),
    internal var clockProvider: () -> Long = { System.currentTimeMillis() },
    internal var timeZoneProvider: () -> TimeZone = { TimeZone.getDefault() }
) {
    companion object {
        private const val TAG = "AppLimitsManager"

        @Volatile
        private var limitsChangedListener: (() -> Unit)? = null

        fun registerLimitsChangedListener(listener: (() -> Unit)?) {
            limitsChangedListener = listener
        }

        internal fun notifyLimitsChanged() {
            limitsChangedListener?.invoke()
        }
    }

    fun hasUsageAccess(): Boolean = usageStatsRepository.hasUsageAccess()

    /**
     * Reconciles stored limits against today's local date key (resets daily emergency
     * counters and reminders whenever midnight passes or timezone changes).
     */
    fun getAllLimits(nowMs: Long = clockProvider()): List<AppDailyLimit> {
        val todayKey = FocusJsonCodec.localDateKey(nowMs, timeZoneProvider())
        val stored = preferences.getAppDailyLimits()
        var changed = false
        val reconciled = stored.map { limit ->
            if (limit.lastResetDateKey != todayKey) {
                changed = true
                limit.copy(
                    emergencyUsedToday = 0,
                    emergencyUnlockedUntilMillis = 0L,
                    lastResetDateKey = todayKey,
                    reminderSentDateKey = null
                )
            } else {
                limit
            }
        }
        if (changed) {
            preferences.saveAppDailyLimits(reconciled)
        }
        return reconciled
    }

    fun getLimitForPackage(packageName: String, nowMs: Long = clockProvider()): AppDailyLimit? {
        return getAllLimits(nowMs).firstOrNull { it.packageName == packageName }
    }

    fun saveLimit(
        packageName: String,
        dailyLimitMinutes: Int,
        reminderPercent: Int = 80,
        emergencyUnlockMinutes: Int = 5,
        emergencyUsesPerDay: Int = 1,
        nowMs: Long = clockProvider()
    ): SessionActionResult {
        val eligibility = appRepository.evaluatePackage(packageName)
        if (!eligibility.isEligible) {
            val reason = appRepository.formatIneligibilityReason(
                eligibility.reason ?: com.example.appblock.data.PackageIneligibilityReason.INELIGIBLE_SYSTEM_APP
            )
            return SessionActionResult.Rejected("Cannot set daily limit for $packageName: $reason")
        }
        if (dailyLimitMinutes <= 0) {
            return SessionActionResult.Rejected("Daily limit must be at least 1 minute.")
        }

        val todayKey = FocusJsonCodec.localDateKey(nowMs, timeZoneProvider())
        val current = getAllLimits(nowMs).toMutableList()
        val existing = current.firstOrNull { it.packageName == packageName }
        val appName = eligibility.label ?: appRepository.getAppLabel(packageName)
        val updated = AppDailyLimit(
            packageName = packageName,
            appName = appName,
            dailyLimitMinutes = dailyLimitMinutes.coerceIn(1, 1440),
            reminderPercent = reminderPercent.coerceIn(50, 99),
            emergencyUnlockMinutes = emergencyUnlockMinutes.coerceIn(1, 60),
            emergencyUsesPerDay = emergencyUsesPerDay.coerceIn(0, 10),
            emergencyUsedToday = existing?.emergencyUsedToday ?: 0,
            emergencyUnlockedUntilMillis = existing?.emergencyUnlockedUntilMillis ?: 0L,
            lastResetDateKey = todayKey,
            reminderSentDateKey = existing?.reminderSentDateKey
        )
        current.removeAll { it.packageName == packageName }
        current.add(updated)
        preferences.saveAppDailyLimits(current.sortedBy { it.appName.lowercase(Locale.US) })
        notifyLimitsChanged()
        return SessionActionResult.Success
    }

    fun removeLimit(packageName: String, nowMs: Long = clockProvider()) {
        val current = getAllLimits(nowMs).filterNot { it.packageName == packageName }
        preferences.saveAppDailyLimits(current)
        notifyLimitsChanged()
    }

    /**
     * Evaluates a package against its configured daily limit and active focus session state.
     * An active Focus Session block ALWAYS overrides daily limits and emergency access.
     */
    fun evaluatePackage(
        packageName: String,
        nowMs: Long = clockProvider(),
        usedMillisOverride: Long? = null
    ): DailyLimitEvaluation? {
        val limit = getLimitForPackage(packageName, nowMs) ?: return null
        val session = preferences.reconcileIfExpired(nowMs)
        val blockedBySession = session.isPackageBlocked(packageName, nowMs)

        if (!usageStatsRepository.hasUsageAccess()) {
            return DailyLimitEvaluation(
                packageName = packageName,
                appName = limit.appName,
                limit = limit,
                usedMillisToday = 0L,
                isLimitReached = false,
                isReminderDue = false,
                isEmergencyActive = false,
                blockedByFocusSession = blockedBySession,
                shouldBlockNow = false
            )
        }

        val usedMillis = (usedMillisOverride ?: usageStatsRepository.getTodayUsageForPackage(packageName, nowMs))
            .coerceAtLeast(0L)
        val limitMillis = limit.limitMillis
        val reminderMillis = (limitMillis * limit.reminderPercent) / 100L
        val todayKey = FocusJsonCodec.localDateKey(nowMs, timeZoneProvider())

        val limitReached = usedMillis >= limitMillis
        val emergencyActive = limit.isEmergencyActive(nowMs)
        val reminderDue = !blockedBySession &&
            !limitReached &&
            usedMillis >= reminderMillis &&
            limit.reminderSentDateKey != todayKey

        val shouldBlock = !blockedBySession && limitReached && !emergencyActive

        return DailyLimitEvaluation(
            packageName = packageName,
            appName = limit.appName,
            limit = limit,
            usedMillisToday = usedMillis,
            isLimitReached = limitReached,
            isReminderDue = reminderDue,
            isEmergencyActive = emergencyActive,
            blockedByFocusSession = blockedBySession,
            shouldBlockNow = shouldBlock
        )
    }

    fun checkAndNotifyReminder(evaluation: DailyLimitEvaluation, nowMs: Long = clockProvider()) {
        if (!evaluation.isReminderDue) return
        val todayKey = FocusJsonCodec.localDateKey(nowMs, timeZoneProvider())
        val limits = getAllLimits(nowMs).map { limit ->
            if (limit.packageName == evaluation.packageName) {
                limit.copy(reminderSentDateKey = todayKey)
            } else {
                limit
            }
        }
        preferences.saveAppDailyLimits(limits)
        val usedMin = (evaluation.usedMillisToday / 60_000L).toInt().coerceAtLeast(1)
        notificationHelper.showLimitReminderNotification(
            packageName = evaluation.packageName,
            appName = evaluation.appName,
            usedMinutes = usedMin,
            limitMinutes = evaluation.limit.dailyLimitMinutes,
            isReached = false
        )
    }

    /**
     * Grants temporary emergency access if permitted, uses remain today, and no active
     * Focus Session currently blocks [packageName].
     */
    fun grantEmergencyAccess(
        packageName: String,
        nowMs: Long = clockProvider()
    ): SessionActionResult {
        val session = preferences.reconcileIfExpired(nowMs)
        if (session.isPackageBlocked(packageName, nowMs)) {
            return SessionActionResult.Rejected(
                "Emergency access is disabled while a Focus Session is blocking ${packageName}."
            )
        }

        val limits = getAllLimits(nowMs).toMutableList()
        val index = limits.indexOfFirst { it.packageName == packageName }
        if (index < 0) {
            return SessionActionResult.Rejected("No daily limit configured for $packageName.")
        }

        val limit = limits[index]
        if (limit.remainingEmergencyUses() <= 0) {
            return SessionActionResult.Rejected(
                "No emergency passes remaining today for ${limit.appName}."
            )
        }

        val unlockedUntil = nowMs + limit.emergencyUnlockMinutes * 60_000L
        limits[index] = limit.copy(
            emergencyUsedToday = limit.emergencyUsedToday + 1,
            emergencyUnlockedUntilMillis = unlockedUntil
        )
        preferences.saveAppDailyLimits(limits)
        if (BuildConfig.DEBUG) {
            Log.i(TAG, "Granted ${limit.emergencyUnlockMinutes}m emergency access for $packageName until $unlockedUntil")
        }
        return SessionActionResult.Success
    }
}
