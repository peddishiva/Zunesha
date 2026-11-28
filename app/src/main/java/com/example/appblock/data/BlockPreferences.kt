package com.example.appblock.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.example.appblock.model.FocusSession
import com.example.appblock.model.LockState
import com.example.appblock.model.LockStatus
import com.example.appblock.model.SessionStatus

/**
 * Local persistent store for App Block timer and focus session state using SharedPreferences.
 * Synchronous and accessible from UI, AccessibilityService, and background BroadcastReceivers.
 */
class BlockPreferences(context: Context) {

    companion object {
        private const val TAG = "AppBlock"
        private const val PREFS_NAME = "app_block_prefs"
        internal val SESSION_LOCK = Any()

        private const val KEY_SESSION_ID = "session_id"
        private const val KEY_STATUS = "lock_status"
        private const val KEY_TARGET_PACKAGE = "target_package"
        private const val KEY_TARGET_APP_NAME = "target_app_name"
        private const val KEY_START_TIME_MS = "start_time_ms"
        private const val KEY_EXPIRATION_TIME_MS = "expiration_time_ms"
        private const val KEY_DURATION_SECONDS = "duration_seconds"
        private const val KEY_BLOCKED_PACKAGES = "blocked_packages_set"
        private const val KEY_SELECTED_PACKAGES = "selected_packages_draft"
        private const val KEY_STRICT_MODE = "strict_mode"
        private const val KEY_INITIAL_SETUP_COMPLETED = "initial_setup_completed"
        private const val KEY_BATTERY_PROTECTION_REVIEWED = "battery_protection_reviewed"
    }

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    internal inline fun <T> withSessionLock(block: () -> T): T = synchronized(SESSION_LOCK) { block() }

    /**
     * Saves a newly activated focus session.
     */
    fun saveSession(session: FocusSession) {
        synchronized(SESSION_LOCK) {
            val orderedPackages = session.blockedPackages.sorted()
            val primaryPackage = session.primaryPackage
                ?.takeIf { it.isNotBlank() && session.blockedPackages.contains(it) }
                ?: orderedPackages.firstOrNull()
                ?: ""
            val primaryLabel = if (primaryPackage.isNotBlank()) {
                session.primaryAppLabel?.takeIf { it.isNotBlank() } ?: primaryPackage
            } else {
                ""
            }
            Log.i(
                TAG,
                "Persisting FocusSession: id=${session.sessionId}, primary=$primaryPackage ($primaryLabel), packages=${session.blockedPackages.size}, strict=${session.strictMode}, expiresAt=${session.endTimeMillis}"
            )
            prefs.edit()
                .putString(KEY_SESSION_ID, session.sessionId)
                .putString(KEY_STATUS, session.status.name)
                .putStringSet(KEY_BLOCKED_PACKAGES, session.blockedPackages)
                .putString(KEY_TARGET_PACKAGE, primaryPackage)
                .putString(KEY_TARGET_APP_NAME, primaryLabel)
                .putLong(KEY_START_TIME_MS, session.startTimeMillis)
                .putLong(KEY_EXPIRATION_TIME_MS, session.endTimeMillis)
                .putLong(KEY_DURATION_SECONDS, session.totalDurationSeconds)
                .putBoolean(KEY_STRICT_MODE, session.strictMode)
                .commit()
        }
    }

    /**
     * Retrieves the current persisted FocusSession.
     * Computes active/expired dynamically based on System.currentTimeMillis() and endTimeMillis.
     */
    fun loadSession(): FocusSession {
        return synchronized(SESSION_LOCK) {
            loadSessionUnlocked()
        }
    }

    private fun loadSessionUnlocked(): FocusSession {
        val sessionId = prefs.getString(KEY_SESSION_ID, "") ?: ""
        val statusString = prefs.getString(KEY_STATUS, SessionStatus.IDLE.name)
        val status = try {
            SessionStatus.valueOf(statusString ?: SessionStatus.IDLE.name)
        } catch (e: Exception) {
            SessionStatus.IDLE
        }

        val blockedPackages = prefs.getStringSet(KEY_BLOCKED_PACKAGES, emptySet()) ?: emptySet()
        val storedPrimaryPackage = prefs.getString(KEY_TARGET_PACKAGE, "") ?: ""
        val storedAppLabel = prefs.getString(KEY_TARGET_APP_NAME, "") ?: ""
        val startTimeMs = prefs.getLong(KEY_START_TIME_MS, 0L)
        val endTimeMs = prefs.getLong(KEY_EXPIRATION_TIME_MS, 0L)
        val durationSeconds = prefs.getLong(KEY_DURATION_SECONDS, 0L)
        val strictMode = prefs.getBoolean(KEY_STRICT_MODE, false)

        val packages = if (blockedPackages.isNotEmpty()) {
            blockedPackages
        } else if (storedPrimaryPackage.isNotEmpty()) {
            setOf(storedPrimaryPackage)
        } else {
            emptySet()
        }

        // Only keep storedAppLabel if storedPrimaryPackage actually belongs to the active package set;
        // otherwise avoid associating a stale/mismatched label with an unrelated package.
        val (resolvedPrimaryPkg, resolvedPrimaryLabel) = when {
            packages.isEmpty() -> null to null
            storedPrimaryPackage.isNotBlank() && packages.contains(storedPrimaryPackage) -> {
                storedPrimaryPackage to (storedAppLabel.ifBlank { storedPrimaryPackage })
            }
            else -> {
                val deterministicPkg = packages.sorted().first()
                deterministicPkg to deterministicPkg
            }
        }

        return FocusSession(
            sessionId = sessionId,
            status = status,
            blockedPackages = packages,
            primaryPackage = resolvedPrimaryPkg,
            primaryAppLabel = resolvedPrimaryLabel,
            startTimeMillis = startTimeMs,
            endTimeMillis = endTimeMs,
            totalDurationSeconds = durationSeconds,
            strictMode = strictMode
        )
    }

    /**
     * Saves user's currently selected packages draft (for app selector checklist).
     */
    fun saveSelectedPackages(packages: Set<String>) {
        prefs.edit()
            .putStringSet(KEY_SELECTED_PACKAGES, packages)
            .apply()
    }

    /**
     * Retrieves user's saved draft selection of packages.
     */
    fun getSelectedPackages(): Set<String> {
        return prefs.getStringSet(KEY_SELECTED_PACKAGES, emptySet()) ?: emptySet()
    }

    /**
     * Fast check if a package is currently blocked according to the persisted active session.
     */
    fun isPackageBlocked(packageName: String): Boolean {
        val session = loadSession()
        return session.isPackageBlocked(packageName)
    }

    /**
     * Saves a newly activated block session (legacy compatibility).
     */
    fun saveActiveLock(
        packageName: String,
        appName: String,
        durationSeconds: Long,
        startTimeMs: Long = System.currentTimeMillis(),
        expirationTimeMs: Long = startTimeMs + (durationSeconds * 1000L),
        strictMode: Boolean = false
    ) {
        val session = FocusSession(
            status = SessionStatus.ACTIVE,
            blockedPackages = setOf(packageName),
            primaryAppLabel = appName,
            startTimeMillis = startTimeMs,
            endTimeMillis = expirationTimeMs,
            totalDurationSeconds = durationSeconds,
            strictMode = strictMode
        )
        saveSession(session)
    }

    /**
     * Marks the active session as completed.
     */
    fun markCompleted() {
        synchronized(SESSION_LOCK) {
            Log.i(TAG, "Marking session state as COMPLETED in preferences")
            prefs.edit()
                .putString(KEY_STATUS, SessionStatus.COMPLETED.name)
                .commit()
        }
    }

    /**
     * Atomically completes the currently persisted session only if:
     * - stored status is ACTIVE
     * - the alarm identifies the current session (matching sessionId & expirationTimeMs,
     *   or for legacy pre-sessionId sessions, matching non-zero expirationTimeMs with blank sessionId)
     * - nowMs >= stored.endTimeMillis
     */
    fun completeSessionIfMatching(
        expectedSessionId: String,
        expectedEndTimeMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): FocusSession? {
        return synchronized(SESSION_LOCK) {
            val stored = loadSessionUnlocked()
            if (stored.status != SessionStatus.ACTIVE) {
                Log.d(TAG, "Ignoring expiration alarm: stored session status is ${stored.status}")
                return@synchronized null
            }

            val identityMatches = if (stored.sessionId.isNotBlank()) {
                expectedSessionId.isNotBlank() &&
                    expectedSessionId == stored.sessionId &&
                    expectedEndTimeMs > 0L &&
                    expectedEndTimeMs == stored.endTimeMillis
            } else {
                // Safe migration path for pre-sessionId persisted sessions:
                // require matching non-zero expiration timestamp and no conflicting sessionId.
                expectedSessionId.isBlank() &&
                    expectedEndTimeMs > 0L &&
                    expectedEndTimeMs == stored.endTimeMillis
            }

            if (!identityMatches) {
                Log.w(
                    TAG,
                    "Ignoring stale or unidentified expiration alarm: expected(id='$expectedSessionId', end=$expectedEndTimeMs) != stored(id='${stored.sessionId}', end=${stored.endTimeMillis})"
                )
                return@synchronized null
            }

            if (nowMs < stored.endTimeMillis) {
                Log.w(
                    TAG,
                    "Ignoring early expiration alarm: now=$nowMs < stored.endTimeMillis=${stored.endTimeMillis}"
                )
                return@synchronized null
            }

            prefs.edit()
                .putString(KEY_STATUS, SessionStatus.COMPLETED.name)
                .commit()
            stored.copy(status = SessionStatus.COMPLETED)
        }
    }

    /**
     * Atomically checks if the persisted active session has reached its end time and marks it COMPLETED.
     */
    fun reconcileIfExpired(nowMs: Long = System.currentTimeMillis()): FocusSession {
        return synchronized(SESSION_LOCK) {
            val stored = loadSessionUnlocked()
            if (stored.status == SessionStatus.ACTIVE && nowMs >= stored.endTimeMillis) {
                Log.i(TAG, "Session expired (now=$nowMs >= end=${stored.endTimeMillis}). Reconciling to COMPLETED.")
                prefs.edit()
                    .putString(KEY_STATUS, SessionStatus.COMPLETED.name)
                    .commit()
                stored.copy(status = SessionStatus.COMPLETED)
            } else {
                stored
            }
        }
    }

    /**
     * Clears persistent session state back to IDLE.
     */
    fun clearLock() {
        synchronized(SESSION_LOCK) {
            Log.i(TAG, "Clearing session preferences to IDLE")
            prefs.edit()
                .putString(KEY_STATUS, SessionStatus.IDLE.name)
                .remove(KEY_SESSION_ID)
                .remove(KEY_TARGET_PACKAGE)
                .remove(KEY_TARGET_APP_NAME)
                .remove(KEY_START_TIME_MS)
                .remove(KEY_EXPIRATION_TIME_MS)
                .remove(KEY_DURATION_SECONDS)
                .remove(KEY_BLOCKED_PACKAGES)
                .remove(KEY_STRICT_MODE)
                .commit()
        }
    }

    /**
     * Checks if initial first-launch protection setup has been completed.
     */
    fun isInitialSetupCompleted(): Boolean {
        return prefs.getBoolean(KEY_INITIAL_SETUP_COMPLETED, false)
    }

    /**
     * Persists whether the user has completed the initial first-launch setup wizard.
     */
    fun setInitialSetupCompleted(completed: Boolean) {
        prefs.edit().putBoolean(KEY_INITIAL_SETUP_COMPLETED, completed).apply()
    }

    /**
     * Checks if the user has reviewed/configured background battery protection.
     */
    fun isBatteryProtectionReviewed(): Boolean {
        return prefs.getBoolean(KEY_BATTERY_PROTECTION_REVIEWED, false)
    }

    /**
     * Persists whether the user has reviewed/configured background battery protection.
     */
    fun setBatteryProtectionReviewed(reviewed: Boolean) {
        prefs.edit().putBoolean(KEY_BATTERY_PROTECTION_REVIEWED, reviewed).apply()
    }

    /**
     * Retrieves the current persisted LockState (for backward compatibility).
     */
    fun getLockState(): LockState {
        val session = loadSession()
        val lockStatus = when (session.status) {
            SessionStatus.ACTIVE -> if (session.isExpired) LockStatus.COMPLETED else LockStatus.ACTIVE
            SessionStatus.COMPLETED -> LockStatus.COMPLETED
            SessionStatus.IDLE -> LockStatus.IDLE
        }
        return LockState(
            status = lockStatus,
            targetPackage = session.primaryPackage ?: session.blockedPackages.sorted().firstOrNull() ?: "",
            targetAppName = session.primaryAppLabel ?: "",
            startTimeMs = session.startTimeMillis,
            expirationTimeMs = session.endTimeMillis,
            durationSeconds = session.totalDurationSeconds
        )
    }
}

