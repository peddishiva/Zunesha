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
import com.example.BuildConfig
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
            if (BuildConfig.DEBUG) {
                Log.w("UsageStatsRepository", "Failed querying UsageStatsManager events: ${e.message}")
            }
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
 * Uses a short-TTL in-memory snapshot cache to avoid redundant binder queries during frequent checks.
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
        const val EVENT_MOVE_TO_FOREGROUND = 1
        const val EVENT_MOVE_TO_BACKGROUND = 2
        const val EVENT_ACTIVITY_STOPPED = 23
        const val EVENT_DEVICE_SHUTDOWN = 26
        const val EVENT_DEVICE_STARTUP = 27
        private const val MAX_UNCLOSED_FOREGROUND_SPAN_MS = 12 * 60 * 60 * 1000L
        internal const val DEFAULT_CACHE_TTL_MS = 5_000L
    }

    private data class CachedUsageSnapshot(
        val dayStartMillis: Long,
        val queriedAtMillis: Long,
        val rawEvents: List<RawUsageEvent>,
        val durations: Map<String, Long>
    )

    private val cacheLock = Any()
    private var cachedSnapshot: CachedUsageSnapshot? = null
    internal var cacheTtlMs: Long = if (usageEventsReader is AndroidUsageEventsReader) DEFAULT_CACHE_TTL_MS else 0L

    fun invalidateCache() {
        synchronized(cacheLock) {
            cachedSnapshot = null
        }
    }

    private fun readOrGetCachedSnapshot(dayStartMillis: Long, nowMillis: Long): CachedUsageSnapshot? {
        val ttl = cacheTtlMs
        if (ttl > 0L) {
            synchronized(cacheLock) {
                val existing = cachedSnapshot
                if (existing != null &&
                    existing.dayStartMillis == dayStartMillis &&
                    nowMillis >= existing.queriedAtMillis &&
                    (nowMillis - existing.queriedAtMillis) < ttl
                ) {
                    return existing
                }
            }
        }
        val rawEvents = usageEventsReader.readEvents(dayStartMillis, nowMillis)
        val durations = aggregateForegroundDurations(
            events = rawEvents,
            windowStartMillis = dayStartMillis,
            windowEndMillis = nowMillis
        )
        val snapshot = CachedUsageSnapshot(
            dayStartMillis = dayStartMillis,
            queriedAtMillis = nowMillis,
            rawEvents = rawEvents,
            durations = durations
        )
        if (ttl > 0L) {
            synchronized(cacheLock) {
                cachedSnapshot = snapshot
            }
        }
        return snapshot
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
        val snapshot = try {
            readOrGetCachedSnapshot(dayStartMillis, nowMillis)
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.w(TAG, "Error loading usage events: ${e.message}", e)
            }
            return ScreenTimeDashboardState(
                hasUsageAccess = true,
                totalScreenTimeMillis = 0L,
                appUsages = emptyList(),
                dateKey = dateKey,
                lastUpdatedMillis = nowMillis,
                missingDataReason = "Android usage statistics are temporarily unavailable."
            )
        } ?: return ScreenTimeDashboardState(
            hasUsageAccess = true,
            totalScreenTimeMillis = 0L,
            appUsages = emptyList(),
            dateKey = dateKey,
            lastUpdatedMillis = nowMillis,
            missingDataReason = "Android usage statistics are temporarily unavailable."
        )

        val rawEvents = snapshot.rawEvents
        val perAppDurations = snapshot.durations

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

    fun getTodayUsageForPackage(
        packageName: String,
        nowMillis: Long = clockProvider()
    ): Long {
        if (packageName.isBlank() || !hasUsageAccess()) return 0L
        val tz = timeZoneProvider()
        val dayStartMillis = FocusJsonCodec.startOfDayMillis(nowMillis, tz)
        val snapshot = try {
            readOrGetCachedSnapshot(dayStartMillis, nowMillis)
        } catch (_: Exception) {
            return 0L
        } ?: return 0L
        return snapshot.durations[packageName] ?: 0L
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
                    openStarts.clear()
                }
            }
        }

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
            if (BuildConfig.DEBUG) {
                Log.w(TAG, "Error checking Usage Access permission: ${e.message}")
            }
            false
        }
    }
}
