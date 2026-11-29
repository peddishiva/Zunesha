package com.example.appblock.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.util.Log
import com.example.appblock.model.AppUsageSummary
import com.example.appblock.model.ScreenTimeDashboardState
import java.util.TimeZone

data class RawUsageEvent(
    val packageName: String,
    val eventType: Int,
    val timestampMillis: Long
)

interface UsageEventsReader {
    fun readEvents(startTimeMillis: Long, endTimeMillis: Long): List<RawUsageEvent>
}

class AndroidUsageEventsReader(private val context: Context) : UsageEventsReader {
    override fun readEvents(startTimeMillis: Long, endTimeMillis: Long): List<RawUsageEvent> {
        val usm = context.applicationContext.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return emptyList()
        val usageEvents = try {
            usm.queryEvents(startTimeMillis, endTimeMillis)
        } catch (e: Exception) {
            Log.w("UsageStatsRepository", "Failed querying UsageStatsManager events: ${e.message}")
            return emptyList()
        } ?: return emptyList()

        val result = mutableListOf<RawUsageEvent>()
        val event = UsageEvents.Event()
        while (usageEvents.hasNextEvent()) {
            if (!usageEvents.getNextEvent(event)) break
            val pkg = event.packageName ?: continue
            result.add(
                RawUsageEvent(
                    packageName = pkg,
                    eventType = event.eventType,
                    timestampMillis = event.timeStamp
                )
            )
        }
        return result
    }
}

/**
 * Computes approximate local daily foreground screen time using [UsageStatsManager.queryEvents].
 * Accurately handles denied/revoked Usage Access permissions, empty data, multi-window overlaps,
 * shutdown events, and timezone/day boundaries without asserting exact Digital Wellbeing parity.
 */
class UsageStatsRepository(
    private val context: Context,
    private val appRepository: AppRepository = AppRepository(context),
    private val usageEventsReader: UsageEventsReader = AndroidUsageEventsReader(context),
    internal var usageAccessChecker: ((Context) -> Boolean)? = null,
    internal var timeZoneProvider: () -> TimeZone = { TimeZone.getDefault() },
    internal var clockProvider: () -> Long = { System.currentTimeMillis() }
) {
    companion object {
        private const val TAG = "UsageStatsRepository"
        const val EVENT_MOVE_TO_FOREGROUND = 1 // UsageEvents.Event.MOVE_TO_FOREGROUND / ACTIVITY_RESUMED
        const val EVENT_MOVE_TO_BACKGROUND = 2 // UsageEvents.Event.MOVE_TO_BACKGROUND / ACTIVITY_PAUSED
        const val EVENT_ACTIVITY_STOPPED = 23  // UsageEvents.Event.ACTIVITY_STOPPED (API 29+)
        const val EVENT_DEVICE_SHUTDOWN = 26   // UsageEvents.Event.DEVICE_SHUTDOWN (API 29+)
        const val EVENT_DEVICE_STARTUP = 27    // UsageEvents.Event.DEVICE_STARTUP (API 29+)
        private const val MAX_UNCLOSED_FOREGROUND_SPAN_MS = 12 * 60 * 60 * 1000L
    }

    fun hasUsageAccess(): Boolean {
        usageAccessChecker?.let { return it(context) }
        return hasSystemUsageAccess(context)
    }

    fun getUsageAccessSettingsIntent(): Intent {
        return Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun getUsageAccessFallbackSettingsIntent(): Intent {
        return Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /**
     * Builds the screen-time dashboard for "today" in the device's current local timezone.
     */
    fun getTodayDashboard(
        nowMillis: Long = clockProvider(),
        excludeOwnApp: Boolean = false
    ): ScreenTimeDashboardState {
        val tz = timeZoneProvider()
        val dateKey = FocusJsonCodec.localDateKey(nowMillis, tz)
        if (!hasUsageAccess()) {
            return ScreenTimeDashboardState(
                hasUsageAccess = false,
                totalScreenTimeMillis = 0L,
                appUsages = emptyList(),
                dateKey = dateKey,
                lastUpdatedMillis = nowMillis,
                missingDataReason = "Usage Access is required to view per-app screen time and enforce daily limits."
            )
        }

        val dayStartMillis = FocusJsonCodec.startOfDayMillis(nowMillis, tz)
        val rawEvents = try {
            usageEventsReader.readEvents(dayStartMillis, nowMillis)
        } catch (e: Exception) {
            Log.w(TAG, "Error loading usage events: ${e.message}", e)
            return ScreenTimeDashboardState(
                hasUsageAccess = true,
                totalScreenTimeMillis = 0L,
                appUsages = emptyList(),
                dateKey = dateKey,
                lastUpdatedMillis = nowMillis,
                missingDataReason = "Android usage statistics are temporarily unavailable."
            )
        }

        val perAppDurations = aggregateForegroundDurations(
            events = rawEvents,
            windowStartMillis = dayStartMillis,
            windowEndMillis = nowMillis
        )

        val lastUsedByPkg = mutableMapOf<String, Long>()
        for (ev in rawEvents) {
            if (ev.eventType == EVENT_MOVE_TO_FOREGROUND || ev.eventType == EVENT_MOVE_TO_BACKGROUND) {
                val prev = lastUsedByPkg[ev.packageName] ?: 0L
                if (ev.timestampMillis > prev) {
                    lastUsedByPkg[ev.packageName] = ev.timestampMillis
                }
            }
        }

        val ownPkg = context.packageName
        val summaries = perAppDurations.entries
            .filter { (pkg, ms) -> ms > 0L && (!excludeOwnApp || pkg != ownPkg) }
            .map { (pkg, ms) ->
                AppUsageSummary(
                    packageName = pkg,
                    appName = appRepository.getAppLabel(pkg),
                    totalForegroundMillis = ms,
                    lastTimeUsedMillis = lastUsedByPkg[pkg] ?: 0L
                )
            }
            .sortedWith(
                compareByDescending<AppUsageSummary> { it.totalForegroundMillis }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.appName }
            )

        val totalMillis = summaries.sumOf { it.totalForegroundMillis }
        val missingReason = if (summaries.isEmpty()) {
            "No app usage events reported by Android for today yet."
        } else {
            null
        }

        return ScreenTimeDashboardState(
            hasUsageAccess = true,
            totalScreenTimeMillis = totalMillis,
            appUsages = summaries,
            dateKey = dateKey,
            lastUpdatedMillis = nowMillis,
            missingDataReason = missingReason
        )
    }

    /**
     * Returns approximate milliseconds spent today in [packageName], or 0L if permission denied or empty.
     */
    fun getTodayUsageForPackage(
        packageName: String,
        nowMillis: Long = clockProvider()
    ): Long {
        if (packageName.isBlank() || !hasUsageAccess()) return 0L
        val tz = timeZoneProvider()
        val dayStartMillis = FocusJsonCodec.startOfDayMillis(nowMillis, tz)
        val rawEvents = try {
            usageEventsReader.readEvents(dayStartMillis, nowMillis)
        } catch (_: Exception) {
            return 0L
        }
        return aggregateForegroundDurations(
            events = rawEvents,
            windowStartMillis = dayStartMillis,
            windowEndMillis = nowMillis
        )[packageName] ?: 0L
    }

    internal fun aggregateForegroundDurations(
        events: List<RawUsageEvent>,
        windowStartMillis: Long,
        windowEndMillis: Long
    ): Map<String, Long> {
        if (windowEndMillis <= windowStartMillis || events.isEmpty()) return emptyMap()

        val sortedEvents = events
            .filter { it.timestampMillis in windowStartMillis..windowEndMillis }
            .sortedBy { it.timestampMillis }

        val totals = mutableMapOf<String, Long>()
        val openStarts = mutableMapOf<String, Long>()

        for (ev in sortedEvents) {
            when (ev.eventType) {
                EVENT_MOVE_TO_FOREGROUND -> {
                    if (!openStarts.containsKey(ev.packageName)) {
                        openStarts[ev.packageName] = ev.timestampMillis
                    }
                }
                EVENT_MOVE_TO_BACKGROUND, EVENT_ACTIVITY_STOPPED -> {
                    val start = openStarts.remove(ev.packageName)
                    if (start != null && ev.timestampMillis >= start) {
                        totals[ev.packageName] = (totals[ev.packageName] ?: 0L) + (ev.timestampMillis - start)
                    }
                }
                EVENT_DEVICE_SHUTDOWN -> {
                    openStarts.forEach { (pkg, start) ->
                        if (ev.timestampMillis >= start) {
                            totals[pkg] = (totals[pkg] ?: 0L) + (ev.timestampMillis - start)
                        }
                    }
                    openStarts.clear()
                }
                EVENT_DEVICE_STARTUP -> {
                    // Discard any unclosed pre-crash foreground marker rather than crediting powered-off hours.
                    openStarts.clear()
                }
            }
        }

        // Close currently foregrounded app at windowEndMillis (bounded to prevent anomalous multi-hour spikes).
        openStarts.forEach { (pkg, start) ->
            val span = (windowEndMillis - start).coerceIn(0L, MAX_UNCLOSED_FOREGROUND_SPAN_MS)
            totals[pkg] = (totals[pkg] ?: 0L) + span
        }

        val maxPossible = (windowEndMillis - windowStartMillis).coerceAtLeast(0L)
        return totals.mapValues { (_, ms) -> ms.coerceIn(0L, maxPossible) }
    }

    private fun hasSystemUsageAccess(context: Context): Boolean {
        return try {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                @Suppress("DEPRECATION")
                appOps.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName
                )
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName
                )
            }
            mode == AppOpsManager.MODE_ALLOWED
        } catch (e: Exception) {
            Log.w(TAG, "Error checking Usage Access permission: ${e.message}")
            false
        }
    }
}
