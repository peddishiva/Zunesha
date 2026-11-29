package com.example.appblock.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.appblock.data.AppRepository
import com.example.appblock.data.BlockPreferences
import com.example.appblock.data.PackageIneligibilityReason
import com.example.appblock.data.UsageStatsRepository
import com.example.appblock.domain.AppLimitsManager
import com.example.appblock.domain.DailyGoalProgress
import com.example.appblock.domain.FocusSessionManager
import com.example.appblock.domain.ScheduleManager
import com.example.appblock.domain.SessionActionResult
import com.example.appblock.model.AppDailyLimit
import com.example.appblock.model.FocusSchedule
import com.example.appblock.model.FocusSession
import com.example.appblock.model.InstalledApp
import com.example.appblock.model.PendingSchedulePrompt
import com.example.appblock.model.ScreenTimeDashboardState
import com.example.appblock.model.SessionHistoryEntry
import com.example.appblock.model.SessionMode
import com.example.appblock.model.SessionPhase
import com.example.appblock.model.SessionStatus
import com.example.appblock.receiver.BlockExpirationReceiver
import com.example.appblock.service.AccessibilityServiceHelper
import com.example.appblock.timer.TimerManager
import com.example.appblock.timer.ZuneshaNotificationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppScreen {
    SETUP,
    SELECT_APPS,
    SESSION_SETUP,
    ACTIVE_SESSION,
    SESSION_COMPLETE,
    HISTORY,
    SCREEN_TIME,
    SCHEDULES;

    companion object {
        val ACCESSIBILITY_SETUP = SETUP
    }
}

enum class ProtectionStatus {
    ACTIVE,
    REQUIRED,
    DISABLED
}

data class BlockUiState(
    val currentScreen: AppScreen = AppScreen.SETUP,
    val isAccessibilityEnabled: Boolean = false,
    val isUninstallGuardActive: Boolean = false,
    val isOverlayPermissionGranted: Boolean = false,
    val isBatteryOptimizationIgnored: Boolean = false,
    val isBatterySettingsReviewed: Boolean = false,
    val isBatteryProtectionConfigured: Boolean = false,
    val isInitialSetupCompleted: Boolean = false,
    val requiredProtectionsCompleted: Int = 0,
    val totalRequiredProtections: Int = 2,
    val isSetupReady: Boolean = false,
    val isProtectionRevokedWarning: Boolean = false,
    val protectionStatus: ProtectionStatus = ProtectionStatus.DISABLED,
    val showAdminActivationPrompt: Boolean = false,
    val showOverlayPermissionPrompt: Boolean = false,
    val installedApps: List<InstalledApp> = emptyList(),
    val filteredApps: List<InstalledApp> = emptyList(),
    val searchQuery: String = "",
    val selectedPackages: Set<String> = emptySet(),
    val selectedApp: InstalledApp? = null,
    val selectedDurationMinutes: Int = 1,
    val selectedDurationSeconds: Long = 60L,
    val selectedSessionMode: SessionMode = SessionMode.COUNTDOWN,
    val selectedBreakSeconds: Long = 0L,
    val selectedCycles: Int = 1,
    val sessionNameDraft: String = "Focus Session",
    val sessionNoteDraft: String = "",
    val sessionTagsDraft: Set<String> = emptySet(),
    val strictMode: Boolean = false,
    val remainingSeconds: Long = 0L,
    val elapsedFocusSeconds: Long = 0L,
    val elapsedPausedSeconds: Long = 0L,
    val elapsedBreakSeconds: Long = 0L,
    val targetPackageName: String = "",
    val targetAppName: String = "",
    val session: FocusSession = FocusSession(),
    val errorMessage: String? = null,
    val isLoadingApps: Boolean = false,
    val canScheduleExactAlarms: Boolean = true,

    // Group 2: Focus Experience
    val sessionHistory: List<SessionHistoryEntry> = emptyList(),
    val latestSummary: SessionHistoryEntry? = null,
    val dailyGoalProgress: DailyGoalProgress = DailyGoalProgress("", 60, 0L, 0L),

    // Group 3: Screen Time, Limits & Schedules
    val screenTimeDashboard: ScreenTimeDashboardState = ScreenTimeDashboardState(),
    val appDailyLimits: List<AppDailyLimit> = emptyList(),
    val focusSchedules: List<FocusSchedule> = emptyList(),
    val pendingSchedulePrompt: PendingSchedulePrompt? = null,
    val hasNotificationPermission: Boolean = true,

    // Backward compatibility fields
    val isDeviceOwner: Boolean = false,
    val isTargetSuspended: Boolean = false,
    val adbCommand: String = "",
    val adbCommandShort: String = "",
    val adbRemoveCommand: String = ""
)

class BlockViewModel @JvmOverloads constructor(
    application: Application,
    private val sessionManager: FocusSessionManager = FocusSessionManager(application),
    private val appRepository: AppRepository = AppRepository(application),
    private val preferences: BlockPreferences = BlockPreferences(application),
    private val timerManager: TimerManager = TimerManager(application),
    private val usageStatsRepository: UsageStatsRepository = UsageStatsRepository(application, appRepository),
    private val appLimitsManager: AppLimitsManager = AppLimitsManager(application, preferences, usageStatsRepository, appRepository),
    private val scheduleManager: ScheduleManager = ScheduleManager(application, preferences, sessionManager, appRepository, timerManager),
    private val notificationHelper: ZuneshaNotificationHelper = ZuneshaNotificationHelper(application)
) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "AppBlock"
        val AVAILABLE_TAGS = listOf("Deep Work", "Study", "Coding", "Reading", "Writing", "Admin")
    }

    private val _uiState = MutableStateFlow(BlockUiState())
    val uiState: StateFlow<BlockUiState> = _uiState.asStateFlow()

    private var countdownJob: Job? = null

    internal var accessibilityChecker: ((Context) -> Boolean)? = null
    internal var overlayChecker: ((Context) -> Boolean)? = null
    internal var batteryExemptionChecker: ((Context) -> Boolean)? = null
    internal var usageAccessChecker: ((Context) -> Boolean)? = null
    internal var notificationPermissionChecker: ((Context) -> Boolean)? = null

    init {
        Log.i(TAG, "BlockViewModel initialized")
        val initialValidation = revalidateDraftPackagesInternal()
        _uiState.update {
            it.copy(
                selectedPackages = initialValidation.first,
                errorMessage = initialValidation.second
            )
        }

        refreshState()
        loadInstalledApps()
        observeExpirationEvents()
    }

    private fun revalidateDraftPackagesInternal(): Pair<Set<String>, String?> {
        val saved = preferences.getSelectedPackages()
        if (saved.isEmpty()) return emptySet<String>() to null
        val validation = appRepository.validatePackages(saved)
        if (validation.rejectedPackages.isEmpty()) {
            return validation.validPackages to null
        }
        preferences.saveSelectedPackages(validation.validPackages)
        val removedSummary = validation.rejectedPackages.entries.joinToString(", ") { (pkg, reason) ->
            "$pkg (${appRepository.formatIneligibilityReason(reason)})"
        }
        val notice = "Removed unavailable or protected app(s) from saved selection: $removedSummary"
        Log.w(TAG, notice)
        return validation.validPackages to notice
    }

    fun refreshState() {
        val context = getApplication<Application>()
        val isAccessEnabled = accessibilityChecker?.invoke(context)
            ?: AccessibilityServiceHelper.isAccessibilityServiceEnabled(context)
        val isOverlayGranted = overlayChecker?.invoke(context)
            ?: Settings.canDrawOverlays(context)
        usageAccessChecker?.let { checker ->
            usageStatsRepository.usageAccessChecker = checker
        }
        notificationPermissionChecker?.let { checker ->
            notificationHelper.permissionChecker = checker
        }

        val canScheduleExact = timerManager.canScheduleExactAlarms()
        val hasNotifyPerm = notificationHelper.hasNotificationPermission()
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val isIgnoringBattery = batteryExemptionChecker?.invoke(context)
            ?: (powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true)
        val isBatteryReviewed = preferences.isBatteryProtectionReviewed()

        var completedCount = 0
        if (isAccessEnabled) completedCount++
        if (isOverlayGranted) completedCount++

        val totalRequired = 2
        val isSetupReady = isAccessEnabled && isOverlayGranted
        val isInitialSetupDone = preferences.isInitialSetupCompleted()
        val hasRevokedProtection = isInitialSetupDone && (!isAccessEnabled || !isOverlayGranted)

        val session = sessionManager.reconcileSessionState()
        val primaryPackage = session.primaryPackage ?: session.blockedPackages.sorted().firstOrNull() ?: ""
        val primaryAppLabel = session.primaryAppLabel ?: primaryPackage
        val isUninstallGuard = session.status == SessionStatus.ACTIVE && session.strictMode

        val (revalidatedSelection, draftRemovalNotice) = if (
            session.status == SessionStatus.ACTIVE && session.strictMode && !session.isExpired
        ) {
            _uiState.value.selectedPackages to null
        } else {
            revalidateDraftPackagesInternal()
        }

        val history = sessionManager.getSessionHistory()
        val latestSummary = sessionManager.getLatestHistoryEntry()
        val goalProgress = sessionManager.getDailyGoalProgress()
        val limits = appLimitsManager.getAllLimits()
        val schedules = scheduleManager.getSchedules()
        val pendingPrompt = scheduleManager.getPendingPrompt()
        val dashboard = usageStatsRepository.getTodayDashboard()

        _uiState.update { current ->
            val nextScreen = when {
                session.status == SessionStatus.ACTIVE && !session.isExpired -> AppScreen.ACTIVE_SESSION
                session.status == SessionStatus.COMPLETED || (session.status == SessionStatus.ACTIVE && session.isExpired) -> AppScreen.SESSION_COMPLETE
                !isInitialSetupDone -> AppScreen.SETUP
                hasRevokedProtection -> AppScreen.SETUP
                current.currentScreen == AppScreen.SETUP && isInitialSetupDone && isSetupReady -> AppScreen.SELECT_APPS
                else -> current.currentScreen
            }

            val protectionStatus = when {
                isOverlayGranted -> ProtectionStatus.ACTIVE
                session.status == SessionStatus.ACTIVE && session.strictMode && !isOverlayGranted -> ProtectionStatus.DISABLED
                current.strictMode && !isOverlayGranted -> ProtectionStatus.REQUIRED
                else -> ProtectionStatus.DISABLED
            }

            val clearedPreviousWarning = current.errorMessage?.takeUnless {
                it.startsWith("Protection Warning:") ||
                    it.startsWith("Protection Compromised:") ||
                    it.startsWith("Enable Accessibility Service") ||
                    it.startsWith("Enable Display over other apps") ||
                    (isAccessEnabled && it.startsWith("Accessibility Service is required")) ||
                    (isOverlayGranted && it.startsWith("Display over other apps permission is required"))
            }
            val warningMsg = if (hasRevokedProtection) {
                if (!isAccessEnabled && !isOverlayGranted) {
                    "Protection Warning: Accessibility Service and Display over other apps permissions were revoked. Please restore them to continue."
                } else if (!isAccessEnabled) {
                    "Protection Warning: Accessibility Service was revoked. Please re-enable it to identify active apps and windows."
                } else {
                    "Protection Warning: Display over other apps permission was revoked. Please re-enable it to block split-screen and floating windows."
                }
            } else if (session.status == SessionStatus.ACTIVE && session.strictMode && !isOverlayGranted) {
                "Protection Compromised: Display over other apps permission was revoked. Re-enable to prevent window bypasses."
            } else {
                draftRemovalNotice ?: clearedPreviousWarning
            }

            val updatedApps = current.installedApps.map {
                it.copy(isSelected = revalidatedSelection.contains(it.packageName))
            }
            val updatedFiltered = current.filteredApps.map {
                it.copy(isSelected = revalidatedSelection.contains(it.packageName))
            }

            current.copy(
                isAccessibilityEnabled = isAccessEnabled,
                isUninstallGuardActive = isUninstallGuard,
                isOverlayPermissionGranted = isOverlayGranted,
                isBatteryOptimizationIgnored = isIgnoringBattery,
                isBatterySettingsReviewed = isBatteryReviewed,
                isBatteryProtectionConfigured = isIgnoringBattery,
                isInitialSetupCompleted = isInitialSetupDone,
                requiredProtectionsCompleted = completedCount,
                totalRequiredProtections = totalRequired,
                isSetupReady = isSetupReady,
                isProtectionRevokedWarning = hasRevokedProtection,
                protectionStatus = protectionStatus,
                canScheduleExactAlarms = canScheduleExact,
                hasNotificationPermission = hasNotifyPerm,
                selectedPackages = revalidatedSelection,
                installedApps = updatedApps,
                filteredApps = updatedFiltered,
                session = session,
                targetPackageName = primaryPackage,
                targetAppName = primaryAppLabel,
                remainingSeconds = session.remainingSeconds,
                elapsedFocusSeconds = session.elapsedFocusMillis / 1000L,
                elapsedPausedSeconds = session.elapsedPausedMillis / 1000L,
                elapsedBreakSeconds = session.elapsedBreakMillis / 1000L,
                currentScreen = nextScreen,
                errorMessage = warningMsg,
                sessionHistory = history,
                latestSummary = latestSummary,
                dailyGoalProgress = goalProgress,
                screenTimeDashboard = dashboard,
                appDailyLimits = limits,
                focusSchedules = schedules,
                pendingSchedulePrompt = pendingPrompt
            )
        }

        if (session.status == SessionStatus.ACTIVE && !session.isExpired) {
            startCountdownLoop()
        } else {
            countdownJob?.cancel()
        }
    }

    fun loadInstalledApps() {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isLoadingApps = true) }
            val apps = appRepository.getLaunchableApps()
            val currentSelected = _uiState.value.selectedPackages

            val updatedApps = apps.map { app ->
                app.copy(isSelected = currentSelected.contains(app.packageName))
            }

            _uiState.update { current ->
                val query = current.searchQuery
                val filtered = if (query.isBlank()) {
                    updatedApps
                } else {
                    updatedApps.filter {
                        it.appName.contains(query, ignoreCase = true) ||
                            it.packageName.contains(query, ignoreCase = true)
                    }
                }
                current.copy(
                    installedApps = updatedApps,
                    filteredApps = filtered,
                    isLoadingApps = false
                )
            }
        }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { current ->
            val filtered = if (query.isBlank()) {
                current.installedApps
            } else {
                current.installedApps.filter {
                    it.appName.contains(query, ignoreCase = true) ||
                        it.packageName.contains(query, ignoreCase = true)
                }
            }
            current.copy(searchQuery = query, filteredApps = filtered)
        }
    }

    fun togglePackageSelection(packageName: String) {
        val currentSession = sessionManager.getCurrentSession()
        if (currentSession.status == SessionStatus.ACTIVE && currentSession.strictMode) {
            _uiState.update { it.copy(errorMessage = "Strict Mode is active: Blocked apps cannot be modified.") }
            return
        }

        val currentlySelected = _uiState.value.selectedPackages.contains(packageName)
        if (!currentlySelected) {
            val eligibility = appRepository.evaluatePackage(packageName)
            if (!eligibility.isEligible) {
                val reasonText = appRepository.formatIneligibilityReason(
                    eligibility.reason ?: PackageIneligibilityReason.INELIGIBLE_SYSTEM_APP
                )
                _uiState.update {
                    it.copy(errorMessage = "Cannot select $packageName: $reasonText")
                }
                return
            }
        }

        _uiState.update { current ->
            val updatedSelection = current.selectedPackages.toMutableSet()
            if (updatedSelection.contains(packageName)) {
                updatedSelection.remove(packageName)
            } else {
                updatedSelection.add(packageName)
            }

            preferences.saveSelectedPackages(updatedSelection)

            val updatedApps = current.installedApps.map {
                if (it.packageName == packageName) it.copy(isSelected = updatedSelection.contains(packageName)) else it
            }
            val updatedFiltered = current.filteredApps.map {
                if (it.packageName == packageName) it.copy(isSelected = updatedSelection.contains(packageName)) else it
            }

            val (primaryPkg, _) = appRepository.resolvePrimaryApp(updatedSelection)
            val firstSelected = updatedApps.firstOrNull { it.packageName == primaryPkg }

            current.copy(
                selectedPackages = updatedSelection,
                selectedApp = firstSelected,
                installedApps = updatedApps,
                filteredApps = updatedFiltered,
                errorMessage = null
            )
        }
    }

    fun selectApp(app: InstalledApp) {
        togglePackageSelection(app.packageName)
        _uiState.update { it.copy(selectedApp = app) }
    }

    fun clearSelection() {
        val currentSession = sessionManager.getCurrentSession()
        if (currentSession.status == SessionStatus.ACTIVE && currentSession.strictMode) {
            _uiState.update { it.copy(errorMessage = "Strict Mode is active: Blocked apps cannot be modified.") }
            return
        }

        preferences.saveSelectedPackages(emptySet())
        _uiState.update { current ->
            val updatedApps = current.installedApps.map { it.copy(isSelected = false) }
            val updatedFiltered = current.filteredApps.map { it.copy(isSelected = false) }
            current.copy(
                selectedPackages = emptySet(),
                selectedApp = null,
                installedApps = updatedApps,
                filteredApps = updatedFiltered
            )
        }
    }

    fun setDurationSeconds(seconds: Long) {
        val currentSession = sessionManager.getCurrentSession()
        if (currentSession.status == SessionStatus.ACTIVE && currentSession.strictMode) {
            _uiState.update { it.copy(errorMessage = "Strict Mode is active: Duration cannot be changed.") }
            return
        }
        _uiState.update {
            it.copy(
                selectedDurationSeconds = seconds,
                selectedDurationMinutes = (seconds / 60).toInt().coerceAtLeast(1)
            )
        }
    }

    fun setSessionMode(mode: SessionMode) {
        _uiState.update { current ->
            val updatedStrict = if (mode == SessionMode.STOPWATCH) false else current.strictMode
            current.copy(
                selectedSessionMode = mode,
                strictMode = updatedStrict
            )
        }
    }

    fun setBreakSeconds(seconds: Long) {
        _uiState.update { it.copy(selectedBreakSeconds = seconds.coerceAtLeast(0L)) }
    }

    fun setCycles(cycles: Int) {
        _uiState.update { it.copy(selectedCycles = cycles.coerceIn(1, 8)) }
    }

    fun setSessionNameDraft(name: String) {
        _uiState.update { it.copy(sessionNameDraft = name) }
    }

    fun setSessionNoteDraft(note: String) {
        _uiState.update { it.copy(sessionNoteDraft = note) }
    }

    fun toggleSessionTagDraft(tag: String) {
        _uiState.update { current ->
            val updated = current.sessionTagsDraft.toMutableSet()
            if (updated.contains(tag)) updated.remove(tag) else updated.add(tag)
            current.copy(sessionTagsDraft = updated)
        }
    }

    fun toggleStrictMode(enabled: Boolean) {
        val currentSession = sessionManager.getCurrentSession()
        if (currentSession.status == SessionStatus.ACTIVE && currentSession.strictMode) {
            _uiState.update { it.copy(errorMessage = "Strict Mode is active and cannot be modified.") }
            return
        }
        if (enabled && _uiState.value.selectedSessionMode == SessionMode.STOPWATCH) {
            _uiState.update {
                it.copy(errorMessage = "Stopwatch sessions run open-ended and support Standard Mode only.")
            }
            return
        }

        val isOverlay = Settings.canDrawOverlays(getApplication())
        _uiState.update {
            it.copy(
                strictMode = enabled,
                showOverlayPermissionPrompt = enabled && !isOverlay,
                protectionStatus = if (enabled && !isOverlay) ProtectionStatus.REQUIRED else if (isOverlay) ProtectionStatus.ACTIVE else ProtectionStatus.DISABLED
            )
        }
    }

    fun getOverlayPermissionIntent(): Intent {
        return Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${getApplication<Application>().packageName}")
        )
    }

    fun dismissOverlayPermissionPrompt() {
        _uiState.update { it.copy(showOverlayPermissionPrompt = false) }
    }

    fun startFocusSession() {
        val snapshot = _uiState.value
        val selected = snapshot.selectedPackages
        if (selected.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Please select at least one application to block.") }
            return
        }

        val mode = snapshot.selectedSessionMode
        val duration = snapshot.selectedDurationSeconds
        val strict = snapshot.strictMode

        val context = getApplication<Application>()
        val isAccess = accessibilityChecker?.invoke(context)
            ?: AccessibilityServiceHelper.isAccessibilityServiceEnabled(context)
        val isOverlay = overlayChecker?.invoke(context)
            ?: Settings.canDrawOverlays(context)

        if (!isAccess || (strict && !isOverlay)) {
            _uiState.update {
                it.copy(
                    currentScreen = AppScreen.SETUP,
                    isProtectionRevokedWarning = true,
                    errorMessage = if (!isAccess) {
                        "Accessibility Service is required to enforce focus blocks. Please enable it in Settings."
                    } else {
                        "Display over other apps permission is required for Strict Mode to block split-screen and floating windows. Please enable it in Settings."
                    }
                )
            }
            return
        }

        val result = sessionManager.startSession(
            packages = selected,
            durationSeconds = duration,
            strictMode = strict,
            mode = mode,
            breakDurationSeconds = snapshot.selectedBreakSeconds,
            totalCycles = snapshot.selectedCycles,
            sessionName = snapshot.sessionNameDraft.ifBlank { "Focus Session" },
            note = snapshot.sessionNoteDraft,
            tags = snapshot.sessionTagsDraft
        )

        when (result) {
            is SessionActionResult.Success -> {
                val session = sessionManager.getCurrentSession()
                _uiState.update {
                    it.copy(
                        session = session,
                        targetPackageName = session.primaryPackage ?: session.blockedPackages.sorted().firstOrNull() ?: "",
                        targetAppName = session.primaryAppLabel ?: "",
                        remainingSeconds = session.remainingSeconds,
                        elapsedFocusSeconds = session.elapsedFocusMillis / 1000L,
                        elapsedPausedSeconds = session.elapsedPausedMillis / 1000L,
                        elapsedBreakSeconds = session.elapsedBreakMillis / 1000L,
                        currentScreen = AppScreen.ACTIVE_SESSION,
                        showAdminActivationPrompt = false,
                        errorMessage = null
                    )
                }
                startCountdownLoop()
            }
            is SessionActionResult.Rejected -> {
                _uiState.update { it.copy(errorMessage = result.reason) }
            }
        }
    }

    fun cancelFocusSession() {
        val result = sessionManager.cancelSession()
        when (result) {
            is SessionActionResult.Success -> {
                countdownJob?.cancel()
                _uiState.update {
                    it.copy(
                        session = FocusSession(status = SessionStatus.IDLE),
                        currentScreen = AppScreen.SELECT_APPS,
                        errorMessage = null
                    )
                }
                refreshState()
            }
            is SessionActionResult.Rejected -> {
                _uiState.update { it.copy(errorMessage = result.reason) }
            }
        }
    }

    fun togglePauseSession() {
        val result = if (sessionManager.getCurrentSession().isPaused) sessionManager.resumeSession() else sessionManager.pauseSession()
        when (result) {
            is SessionActionResult.Success -> refreshState()
            is SessionActionResult.Rejected -> _uiState.update { it.copy(errorMessage = result.reason) }
        }
    }

    fun takeBreakNow() {
        val result = sessionManager.takeBreakNow()
        when (result) {
            is SessionActionResult.Success -> refreshState()
            is SessionActionResult.Rejected -> _uiState.update { it.copy(errorMessage = result.reason) }
        }
    }

    fun skipBreak() {
        val result = sessionManager.skipBreak()
        when (result) {
            is SessionActionResult.Success -> refreshState()
            is SessionActionResult.Rejected -> _uiState.update { it.copy(errorMessage = result.reason) }
        }
    }

    fun finishStopwatchSession() {
        val result = sessionManager.finishStopwatchSession()
        when (result) {
            is SessionActionResult.Success -> refreshState()
            is SessionActionResult.Rejected -> _uiState.update { it.copy(errorMessage = result.reason) }
        }
    }

    fun updateCompletedSessionNotesAndTags(entryId: String, note: String, tags: Set<String>) {
        sessionManager.updateSessionNotesAndTags(entryId, note, tags)
        refreshState()
    }

    fun saveDailyGoalMinutes(minutes: Int) {
        sessionManager.saveDailyGoalMinutes(minutes)
        refreshState()
    }

    fun clearSessionHistory() {
        sessionManager.clearSessionHistory()
        refreshState()
    }

    // --- Group 3 Actions: Usage Access, Limits & Schedules ---

    fun getUsageAccessIntent(): Intent = usageStatsRepository.getUsageAccessSettingsIntent()

    fun getUsageAccessFallbackIntent(): Intent = usageStatsRepository.getUsageAccessFallbackSettingsIntent()

    fun getNotificationSettingsIntent(): Intent = timerManager.getNotificationSettingsIntent()

    fun saveAppDailyLimit(
        packageName: String,
        dailyLimitMinutes: Int,
        reminderPercent: Int,
        emergencyUnlockMinutes: Int,
        emergencyUsesPerDay: Int
    ) {
        val res = appLimitsManager.saveLimit(
            packageName = packageName,
            dailyLimitMinutes = dailyLimitMinutes,
            reminderPercent = reminderPercent,
            emergencyUnlockMinutes = emergencyUnlockMinutes,
            emergencyUsesPerDay = emergencyUsesPerDay
        )
        when (res) {
            is SessionActionResult.Success -> refreshState()
            is SessionActionResult.Rejected -> _uiState.update { it.copy(errorMessage = res.reason) }
        }
    }

    fun removeAppDailyLimit(packageName: String) {
        appLimitsManager.removeLimit(packageName)
        refreshState()
    }

    fun grantEmergencyAccess(packageName: String) {
        val res = appLimitsManager.grantEmergencyAccess(packageName)
        when (res) {
            is SessionActionResult.Success -> refreshState()
            is SessionActionResult.Rejected -> _uiState.update { it.copy(errorMessage = res.reason) }
        }
    }

    fun saveSchedule(
        id: String? = null,
        name: String,
        daysOfWeek: Set<Int>,
        startHour: Int,
        startMinute: Int,
        durationMinutes: Int,
        breakMinutes: Int,
        cycles: Int,
        strictMode: Boolean,
        packages: Set<String>
    ) {
        val res = scheduleManager.saveSchedule(
            id = id,
            name = name,
            daysOfWeek = daysOfWeek,
            startHour = startHour,
            startMinute = startMinute,
            durationMinutes = durationMinutes,
            breakMinutes = breakMinutes,
            cycles = cycles,
            strictMode = strictMode,
            packages = packages
        )
        when (res) {
            is SessionActionResult.Success -> refreshState()
            is SessionActionResult.Rejected -> _uiState.update { it.copy(errorMessage = res.reason) }
        }
    }

    fun toggleScheduleEnabled(scheduleId: String, enabled: Boolean) {
        scheduleManager.setScheduleEnabled(scheduleId, enabled)
        refreshState()
    }

    fun deleteSchedule(scheduleId: String) {
        scheduleManager.deleteSchedule(scheduleId)
        refreshState()
    }

    fun startPendingSchedule(scheduleId: String) {
        val pending = scheduleManager.getPendingPrompt()?.takeIf { it.scheduleId == scheduleId }
        val context = getApplication<Application>()
        val isAccess = accessibilityChecker?.invoke(context)
            ?: AccessibilityServiceHelper.isAccessibilityServiceEnabled(context)
        val isOverlay = overlayChecker?.invoke(context)
            ?: Settings.canDrawOverlays(context)
        if (!isAccess || (pending?.strictMode == true && !isOverlay)) {
            _uiState.update {
                it.copy(
                    currentScreen = AppScreen.SETUP,
                    isProtectionRevokedWarning = true,
                    errorMessage = if (!isAccess) {
                        "Enable Accessibility Service before starting scheduled focus sessions."
                    } else {
                        "Enable Display over other apps before starting a Strict Mode schedule."
                    }
                )
            }
            return
        }
        val res = scheduleManager.startPendingSchedule(scheduleId)
        when (res) {
            is SessionActionResult.Success -> refreshState()
            is SessionActionResult.Rejected -> _uiState.update { it.copy(errorMessage = res.reason) }
        }
    }

    fun skipPendingSchedule(scheduleId: String) {
        scheduleManager.skipPendingSchedule(scheduleId)
        refreshState()
    }

    fun handleNotificationActionIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.getStringExtra(ZuneshaNotificationHelper.EXTRA_SCHEDULE_ACTION) ?: return
        val scheduleId = intent.getStringExtra(ZuneshaNotificationHelper.EXTRA_SCHEDULE_ID) ?: return
        if (action == ZuneshaNotificationHelper.ACTION_START_FROM_NOTIFICATION) {
            startPendingSchedule(scheduleId)
        } else if (action == ZuneshaNotificationHelper.ACTION_PROMPT_FROM_NOTIFICATION) {
            navigateTo(AppScreen.SCHEDULES)
        }
    }

    fun acknowledgeCompletion() {
        sessionManager.acknowledgeCompletion()
        _uiState.update {
            it.copy(
                session = FocusSession(status = SessionStatus.IDLE),
                currentScreen = AppScreen.SELECT_APPS,
                sessionNoteDraft = "",
                sessionTagsDraft = emptySet()
            )
        }
        refreshState()
    }

    fun navigateTo(screen: AppScreen) {
        _uiState.update { it.copy(currentScreen = screen) }
    }

    fun completeInitialSetup() {
        preferences.setInitialSetupCompleted(true)
        _uiState.update {
            it.copy(
                isInitialSetupCompleted = true,
                currentScreen = AppScreen.SELECT_APPS,
                isProtectionRevokedWarning = false,
                errorMessage = null
            )
        }
    }

    fun onConfigureBatteryProtection() {
        preferences.setBatteryProtectionReviewed(true)
        refreshState()
    }

    fun getAccessibilitySettingsIntent(): Intent = AccessibilityServiceHelper.getAccessibilitySettingsIntent()

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    // Legacy compatibility helpers
    fun checkInitialState() = refreshState()
    fun refreshDeviceOwnerStatus() = refreshState()
    fun selectDuration(seconds: Long) = setDurationSeconds(seconds)
    fun onSearchQueryChange(query: String) = setSearchQuery(query)
    fun startBlock() = startFocusSession()
    fun backToSelectApp() = navigateTo(AppScreen.SELECT_APPS)
    fun resetToSelectApp() = acknowledgeCompletion()
    fun proceedFromSetup() = navigateTo(AppScreen.SELECT_APPS)
    fun confirmAppSelection() = navigateTo(AppScreen.SESSION_SETUP)

    fun startLock(packageName: String, appName: String, durationSeconds: Long) {
        val result = sessionManager.startSession(
            packages = setOf(packageName),
            durationSeconds = durationSeconds,
            strictMode = _uiState.value.strictMode,
            primaryAppName = appName
        )
        when (result) {
            is SessionActionResult.Success -> refreshState()
            is SessionActionResult.Rejected -> _uiState.update { it.copy(errorMessage = result.reason) }
        }
    }

    fun resetLockState() = cancelFocusSession()
    fun getExactAlarmSettingsIntent(): Intent? = timerManager.getExactAlarmSettingsIntent()

    fun getBatteryOptimizationSettingsIntent(): Intent {
        val packageName = getApplication<Application>().packageName
        return Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:$packageName")
        )
    }

    private fun startCountdownLoop() {
        countdownJob?.cancel()
        countdownJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                val session = sessionManager.reconcileSessionState()
                val rem = session.remainingSeconds
                _uiState.update {
                    it.copy(
                        session = session,
                        remainingSeconds = rem,
                        elapsedFocusSeconds = session.elapsedFocusMillis / 1000L,
                        elapsedPausedSeconds = session.elapsedPausedMillis / 1000L,
                        elapsedBreakSeconds = session.elapsedBreakMillis / 1000L,
                        dailyGoalProgress = sessionManager.getDailyGoalProgress()
                    )
                }
                if (session.status != SessionStatus.ACTIVE || session.isExpired) {
                    refreshState()
                    break
                }
            }
        }
    }

    private fun observeExpirationEvents() {
        viewModelScope.launch {
            BlockExpirationReceiver.expirationEvents.collect {
                refreshState()
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        countdownJob?.cancel()
    }
}
