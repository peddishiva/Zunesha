package com.example.appblock.data

import com.example.appblock.model.AppDailyLimit
import com.example.appblock.model.FocusSchedule
import com.example.appblock.model.PendingSchedulePrompt
import com.example.appblock.model.SessionHistoryEntry
import com.example.appblock.model.SessionMode
import com.example.appblock.model.SessionOutcome
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal object FocusJsonCodec {

    fun localDateKey(timeMs: Long = System.currentTimeMillis(), timeZone: TimeZone = TimeZone.getDefault()): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            this.timeZone = timeZone
        }
        return formatter.format(Date(timeMs))
    }

    fun startOfDayMillis(timeMs: Long = System.currentTimeMillis(), timeZone: TimeZone = TimeZone.getDefault()): Long {
        val cal = Calendar.getInstance(timeZone, Locale.US).apply {
            timeInMillis = timeMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    /** Returns ISO day of week: 1 = Monday .. 7 = Sunday. */
    fun isoDayOfWeek(timeMs: Long = System.currentTimeMillis(), timeZone: TimeZone = TimeZone.getDefault()): Int {
        val cal = Calendar.getInstance(timeZone, Locale.US).apply {
            timeInMillis = timeMs
        }
        return when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            Calendar.SATURDAY -> 6
            Calendar.SUNDAY -> 7
            else -> 1
        }
    }

    fun encodeStringSet(items: Set<String>): String {
        val arr = JSONArray()
        items.sorted().forEach { arr.put(it) }
        return arr.toString()
    }

    fun decodeStringSet(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return emptySet()
        return try {
            val arr = JSONArray(raw)
            val result = linkedSetOf<String>()
            for (i in 0 until arr.length()) {
                val value = arr.optString(i, "").trim()
                if (value.isNotEmpty()) result.add(value)
            }
            result
        } catch (_: Exception) {
            emptySet()
        }
    }

    fun encodeHistoryList(entries: List<SessionHistoryEntry>): String {
        val arr = JSONArray()
        entries.forEach { entry ->
            arr.put(JSONObject().apply {
                put("id", entry.id)
                put("sessionId", entry.sessionId)
                put("mode", entry.mode.name)
                put("outcome", entry.outcome.name)
                put("sessionName", entry.sessionName)
                put("blockedPackages", JSONArray(entry.blockedPackages.sorted()))
                put("primaryPackage", entry.primaryPackage ?: "")
                put("primaryAppLabel", entry.primaryAppLabel ?: "")
                put("strictMode", entry.strictMode)
                put("startedAtMillis", entry.startedAtMillis)
                put("endedAtMillis", entry.endedAtMillis)
                put("plannedDurationSeconds", entry.plannedDurationSeconds)
                put("breakDurationSeconds", entry.breakDurationSeconds)
                put("totalCycles", entry.totalCycles)
                put("completedCycles", entry.completedCycles)
                put("focusMillis", entry.focusMillis)
                put("pausedMillis", entry.pausedMillis)
                put("breakMillis", entry.breakMillis)
                put("note", entry.note)
                put("tags", JSONArray(entry.tags.sorted()))
                put("scheduleId", entry.scheduleId ?: "")
                put("dateKey", entry.dateKey)
            })
        }
        return arr.toString()
    }

    fun decodeHistoryList(raw: String?): List<SessionHistoryEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            val out = mutableListOf<SessionHistoryEntry>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val mode = parseEnum(o.optString("mode"), SessionMode.COUNTDOWN)
                val outcome = parseEnum(o.optString("outcome"), SessionOutcome.COMPLETED)
                out.add(
                    SessionHistoryEntry(
                        id = o.optString("id"),
                        sessionId = o.optString("sessionId"),
                        mode = mode,
                        outcome = outcome,
                        sessionName = o.optString("sessionName", "Focus Session"),
                        blockedPackages = jsonArrayToSet(o.optJSONArray("blockedPackages")),
                        primaryPackage = o.optString("primaryPackage").takeIf { it.isNotBlank() },
                        primaryAppLabel = o.optString("primaryAppLabel").takeIf { it.isNotBlank() },
                        strictMode = o.optBoolean("strictMode", false),
                        startedAtMillis = o.optLong("startedAtMillis", 0L),
                        endedAtMillis = o.optLong("endedAtMillis", 0L),
                        plannedDurationSeconds = o.optLong("plannedDurationSeconds", 0L),
                        breakDurationSeconds = o.optLong("breakDurationSeconds", 0L),
                        totalCycles = o.optInt("totalCycles", 1).coerceAtLeast(1),
                        completedCycles = o.optInt("completedCycles", 1).coerceAtLeast(0),
                        focusMillis = o.optLong("focusMillis", 0L).coerceAtLeast(0L),
                        pausedMillis = o.optLong("pausedMillis", 0L).coerceAtLeast(0L),
                        breakMillis = o.optLong("breakMillis", 0L).coerceAtLeast(0L),
                        note = o.optString("note", ""),
                        tags = jsonArrayToSet(o.optJSONArray("tags")),
                        scheduleId = o.optString("scheduleId").takeIf { it.isNotBlank() },
                        dateKey = o.optString("dateKey", "")
                    )
                )
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun encodeLimits(limits: List<AppDailyLimit>): String {
        val arr = JSONArray()
        limits.forEach { limit ->
            arr.put(JSONObject().apply {
                put("packageName", limit.packageName)
                put("appName", limit.appName)
                put("dailyLimitMinutes", limit.dailyLimitMinutes)
                put("reminderPercent", limit.reminderPercent)
                put("emergencyUnlockMinutes", limit.emergencyUnlockMinutes)
                put("emergencyUsesPerDay", limit.emergencyUsesPerDay)
                put("emergencyUsedToday", limit.emergencyUsedToday)
                put("emergencyUnlockedUntilMillis", limit.emergencyUnlockedUntilMillis)
                put("lastResetDateKey", limit.lastResetDateKey)
                put("reminderSentDateKey", limit.reminderSentDateKey ?: "")
            })
        }
        return arr.toString()
    }

    fun decodeLimits(raw: String?): List<AppDailyLimit> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            val out = mutableListOf<AppDailyLimit>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val pkg = o.optString("packageName", "").trim()
                if (pkg.isBlank()) continue
                out.add(
                    AppDailyLimit(
                        packageName = pkg,
                        appName = o.optString("appName", pkg).ifBlank { pkg },
                        dailyLimitMinutes = o.optInt("dailyLimitMinutes", 30).coerceAtLeast(1),
                        reminderPercent = o.optInt("reminderPercent", 80).coerceIn(1, 100),
                        emergencyUnlockMinutes = o.optInt("emergencyUnlockMinutes", 5).coerceAtLeast(1),
                        emergencyUsesPerDay = o.optInt("emergencyUsesPerDay", 1).coerceAtLeast(0),
                        emergencyUsedToday = o.optInt("emergencyUsedToday", 0).coerceAtLeast(0),
                        emergencyUnlockedUntilMillis = o.optLong("emergencyUnlockedUntilMillis", 0L),
                        lastResetDateKey = o.optString("lastResetDateKey", ""),
                        reminderSentDateKey = o.optString("reminderSentDateKey").takeIf { it.isNotBlank() }
                    )
                )
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun encodeSchedules(schedules: List<FocusSchedule>): String {
        val arr = JSONArray()
        schedules.forEach { s ->
            arr.put(JSONObject().apply {
                put("id", s.id)
                put("name", s.name)
                put("daysOfWeek", JSONArray(s.daysOfWeek.sorted()))
                put("startHour", s.startHour)
                put("startMinute", s.startMinute)
                put("durationMinutes", s.durationMinutes)
                put("breakMinutes", s.breakMinutes)
                put("cycles", s.cycles)
                put("strictMode", s.strictMode)
                put("packages", JSONArray(s.packages.sorted()))
                put("enabled", s.enabled)
                put("lastTriggeredDateKey", s.lastTriggeredDateKey ?: "")
                put("skippedDateKey", s.skippedDateKey ?: "")
            })
        }
        return arr.toString()
    }

    fun decodeSchedules(raw: String?): List<FocusSchedule> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            val out = mutableListOf<FocusSchedule>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id", "").trim()
                if (id.isBlank()) continue
                val daysArr = o.optJSONArray("daysOfWeek")
                val days = linkedSetOf<Int>()
                if (daysArr != null) {
                    for (j in 0 until daysArr.length()) {
                        val d = daysArr.optInt(j, -1)
                        if (d in 1..7) days.add(d)
                    }
                }
                out.add(
                    FocusSchedule(
                        id = id,
                        name = o.optString("name", "Scheduled Focus").ifBlank { "Scheduled Focus" },
                        daysOfWeek = days.ifEmpty { setOf(1, 2, 3, 4, 5) },
                        startHour = o.optInt("startHour", 9).coerceIn(0, 23),
                        startMinute = o.optInt("startMinute", 0).coerceIn(0, 59),
                        durationMinutes = o.optInt("durationMinutes", 25).coerceAtLeast(1),
                        breakMinutes = o.optInt("breakMinutes", 0).coerceAtLeast(0),
                        cycles = o.optInt("cycles", 1).coerceIn(1, 8),
                        strictMode = o.optBoolean("strictMode", false),
                        packages = jsonArrayToSet(o.optJSONArray("packages")),
                        enabled = o.optBoolean("enabled", true),
                        lastTriggeredDateKey = o.optString("lastTriggeredDateKey").takeIf { it.isNotBlank() },
                        skippedDateKey = o.optString("skippedDateKey").takeIf { it.isNotBlank() }
                    )
                )
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun encodePendingSchedulePrompt(prompt: PendingSchedulePrompt?): String {
        if (prompt == null) return ""
        return JSONObject().apply {
            put("scheduleId", prompt.scheduleId)
            put("scheduleName", prompt.scheduleName)
            put("scheduledTimeMillis", prompt.scheduledTimeMillis)
            put("dateKey", prompt.dateKey)
            put("packages", JSONArray(prompt.packages.sorted()))
            put("durationMinutes", prompt.durationMinutes)
            put("breakMinutes", prompt.breakMinutes)
            put("cycles", prompt.cycles)
            put("strictMode", prompt.strictMode)
        }.toString()
    }

    fun decodePendingSchedulePrompt(raw: String?): PendingSchedulePrompt? {
        if (raw.isNullOrBlank()) return null
        return try {
            val o = JSONObject(raw)
            val id = o.optString("scheduleId", "").trim()
            if (id.isBlank()) return null
            PendingSchedulePrompt(
                scheduleId = id,
                scheduleName = o.optString("scheduleName", "Scheduled Focus"),
                scheduledTimeMillis = o.optLong("scheduledTimeMillis", 0L),
                dateKey = o.optString("dateKey", ""),
                packages = jsonArrayToSet(o.optJSONArray("packages")),
                durationMinutes = o.optInt("durationMinutes", 25).coerceAtLeast(1),
                breakMinutes = o.optInt("breakMinutes", 0).coerceAtLeast(0),
                cycles = o.optInt("cycles", 1).coerceIn(1, 8),
                strictMode = o.optBoolean("strictMode", false)
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun jsonArrayToSet(arr: JSONArray?): Set<String> {
        if (arr == null) return emptySet()
        val set = linkedSetOf<String>()
        for (i in 0 until arr.length()) {
            val s = arr.optString(i, "").trim()
            if (s.isNotEmpty()) set.add(s)
        }
        return set
    }

    private inline fun <reified T : Enum<T>> parseEnum(raw: String?, default: T): T {
        if (raw.isNullOrBlank()) return default
        return try {
            enumValueOf<T>(raw)
        } catch (_: Exception) {
            default
        }
    }
}
