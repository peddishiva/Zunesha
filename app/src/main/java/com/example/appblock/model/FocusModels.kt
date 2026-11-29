package com.example.appblock.model

/**
 * Persistent audit entry for finished, cancelled, or interrupted focus sessions.
 */
data class SessionHistoryEntry(
    val id: String,
    val sessionId: String,
    val mode: SessionMode,
    val outcome: SessionOutcome,
    val sessionName: String,
    val blockedPackages: Set<String>,
    val primaryPackage: String?,
    val primaryAppLabel: String?,
    val strictMode: Boolean,
    val startedAtMillis: Long,
    val endedAtMillis: Long,
    val plannedDurationSeconds: Long,
    val breakDurationSeconds: Long,
    val totalCycles: Int,
    val completedCycles: Int,
    val focusMillis: Long,
    val pausedMillis: Long,
    val breakMillis: Long,
    val note: String = "",
    val tags: Set<String> = emptySet(),
    val scheduleId: String? = null,
    val dateKey: String = ""
)

data class DailyGoalConfig(
    val dailyTargetMinutes: Int = 60
)

data class AppUsageSummary(
    val packageName: String,
    val appName: String,
    val totalForegroundMillis: Long,
    val lastTimeUsedMillis: Long = 0L
)

data class ScreenTimeDashboardState(
    val hasUsageAccess: Boolean = false,
    val totalScreenTimeMillis: Long = 0L,
    val appUsages: List<AppUsageSummary> = emptyList(),
    val dateKey: String = "",
    val lastUpdatedMillis: Long = 0L,
    val missingDataReason: String? = null
)

data class AppDailyLimit(
    val packageName: String,
    val appName: String,
    val dailyLimitMinutes: Int,
    val reminderPercent: Int = 80,
    val emergencyUnlockMinutes: Int = 5,
    val emergencyUsesPerDay: Int = 1,
    val emergencyUsedToday: Int = 0,
    val emergencyUnlockedUntilMillis: Long = 0L,
    val lastResetDateKey: String = "",
    val reminderSentDateKey: String? = null
) {
    val limitMillis: Long
        get() = dailyLimitMinutes.coerceAtLeast(1) * 60_000L

    fun remainingEmergencyUses(): Int = (emergencyUsesPerDay - emergencyUsedToday).coerceAtLeast(0)

    fun isEmergencyActive(nowMs: Long): Boolean = emergencyUnlockedUntilMillis > nowMs
}

data class DailyLimitEvaluation(
    val packageName: String,
    val appName: String,
    val limit: AppDailyLimit,
    val usedMillisToday: Long,
    val isLimitReached: Boolean,
    val isReminderDue: Boolean,
    val isEmergencyActive: Boolean,
    val blockedByFocusSession: Boolean,
    val shouldBlockNow: Boolean
)

/**
 * Local scheduled focus rule.
 * [daysOfWeek] uses ISO day numbers: 1 = Monday .. 7 = Sunday.
 */
data class FocusSchedule(
    val id: String,
    val name: String,
    val daysOfWeek: Set<Int>,
    val startHour: Int,
    val startMinute: Int,
    val durationMinutes: Int,
    val breakMinutes: Int = 0,
    val cycles: Int = 1,
    val strictMode: Boolean = false,
    val packages: Set<String> = emptySet(),
    val enabled: Boolean = true,
    val lastTriggeredDateKey: String? = null,
    val skippedDateKey: String? = null
)

data class PendingSchedulePrompt(
    val scheduleId: String,
    val scheduleName: String,
    val scheduledTimeMillis: Long,
    val dateKey: String,
    val packages: Set<String>,
    val durationMinutes: Int,
    val breakMinutes: Int,
    val cycles: Int,
    val strictMode: Boolean
)

data class BlockTargetDetails(
    val packageName: String = "",
    val blockReason: BlockReason = BlockReason.FOCUS_SESSION,
    val usedMillisToday: Long = 0L,
    val limitMillisToday: Long = 0L,
    val remainingEmergencyUses: Int = 0,
    val emergencyUnlockMinutes: Int = 5,
    val blockedByFocusSession: Boolean = true
)

enum class BlockReason {
    FOCUS_SESSION,
    DAILY_LIMIT
}
