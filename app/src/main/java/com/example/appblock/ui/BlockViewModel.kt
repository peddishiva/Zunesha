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
import com.example.appblock.domain.FocusSessionManager
import com.example.appblock.domain.SessionActionResult
import com.example.appblock.model.FocusSession
import com.example.appblock.model.InstalledApp
import com.example.appblock.model.LockState
import com.example.appblock.model.LockStatus
import com.example.appblock.model.SessionStatus
import com.example.appblock.receiver.BlockExpirationReceiver
import com.example.appblock.service.AccessibilityServiceHelper
import com.example.appblock.timer.TimerManager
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
    SESSION_COMPLETE;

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
    val strictMode: Boolean = false,
    val remainingSeconds: Long = 0L,
    val targetPackageName: String = "",
    val targetAppName: String = "",
    val session: FocusSession = FocusSession(),
    val errorMessage: String? = null,
    val isLoadingApps: Boolean = false,
    val canScheduleExactAlarms: Boolean = true,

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
    private val timerManager: TimerManager = TimerManager(application)
) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "AppBlock"
    }

    private val _uiState = MutableStateFlow(BlockUiState())
    val uiState: StateFlow<BlockUiState> = _uiState.asStateFlow()

    private var countdownJob: Job? = null

    // Test hooks for deterministic verification of permission combinations
    internal var accessibilityChecker: ((Context) -> Boolean)? = null
    internal var overlayChecker: ((Context) -> Boolean)? = null
    internal var batteryExemptionChecker: ((Context) -> Boolean)? = null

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

    /**
     * Refreshes accessibility status, overlay capability, exact alarm capability, and reconciles session timing.
     */
    fun refreshState() {
        val context = getApplication<Application>()
        val isAccessEnabled = accessibilityChecker?.invoke(context)
            ?: AccessibilityServiceHelper.isAccessibilityServiceEnabled(context)
        val isOverlayGranted = overlayChecker?.invoke(context)
            ?: Settings.canDrawOverlays(context)
        val canScheduleExact = timerManager.canScheduleExactAlarms()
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
                draftRemovalNotice ?: current.errorMessage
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
                selectedPackages = revalidatedSelection,
                installedApps = updatedApps,
                filteredApps = updatedFiltered,
                session = session,
                targetPackageName = primaryPackage,
                targetAppName = primaryAppLabel,
                remainingSeconds = session.remainingSeconds,
                currentScreen = nextScreen,
                errorMessage = warningMsg
            )
        }

        if (session.status == SessionStatus.ACTIVE && !session.isExpired) {
            startCountdownLoop()
        } else {
            countdownJob?.cancel()
        }
    }

    /**
     * Loads launchable apps excluding self, launchers, and critical system apps.
     */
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

    /**
     * Updates the app search query and filters the list.
     */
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

    /**
     * Toggles selection state for a given package, enforcing the unified eligibility policy.
     * Removing an existing selection is always permitted (unless Strict Mode is active) so users
     * can clear stale or newly-protected items.
     */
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

    /**
     * Selects a single app (for backward compatibility with single-app selector).
     */
    fun selectApp(app: InstalledApp) {
        togglePackageSelection(app.packageName)
        _uiState.update { it.copy(selectedApp = app) }
    }

    /**
     * Clears all selected apps.
     */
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

    /**
     * Sets duration in seconds (supporting presets like 60s, 300s, 900s, 1500s, 3600s).
     */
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

    /**
     * Toggles Strict Mode on/off in the configuration screen.
     */
    fun toggleStrictMode(enabled: Boolean) {
        val currentSession = sessionManager.getCurrentSession()
        if (currentSession.status == SessionStatus.ACTIVE && currentSession.strictMode) {
            _uiState.update { it.copy(errorMessage = "Strict Mode is active and cannot be modified.") }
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

    /**
     * Retrieves the Display Over Other Apps (Overlay) permission settings intent.
     */
    fun getOverlayPermissionIntent(): Intent {
        return Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${getApplication<Application>().packageName}")
        )
    }

    fun dismissOverlayPermissionPrompt() {
        _uiState.update { it.copy(showOverlayPermissionPrompt = false) }
    }

    /**
     * Starts the focus session using the domain FocusSessionManager.
     * Core Strict Mode requires Accessibility and Overlay permission.
     * Uninstall Guard operates via Accessibility and Overlay in Strict Mode.
     */
    fun startFocusSession() {
        val selected = _uiState.value.selectedPackages
        if (selected.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Please select at least one application to block.") }
            return
        }

        val duration = _uiState.value.selectedDurationSeconds
        val strict = _uiState.value.strictMode

        // Strict Mode verifies real current protection states before starting.
        // If required capabilities are missing/revoked, route to setup with clear explanation.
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
            strictMode = strict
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

    /**
     * Cancels the active session (rejected if Strict Mode is active).
     */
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
            }
            is SessionActionResult.Rejected -> {
                _uiState.update { it.copy(errorMessage = result.reason) }
            }
        }
    }

    /**
     * Resets completed session back to IDLE so user can plan the next session.
     */
    fun acknowledgeCompletion() {
        sessionManager.acknowledgeCompletion()
        _uiState.update {
            it.copy(
                session = FocusSession(status = SessionStatus.IDLE),
                currentScreen = AppScreen.SELECT_APPS
            )
        }
    }

    fun navigateTo(screen: AppScreen) {
        _uiState.update { it.copy(currentScreen = screen) }
    }

    /**
     * Marks first-launch initial setup as completed and transitions to main app selection.
     */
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

    /**
     * Records that the user has reviewed/configured background battery protection.
     */
    fun onConfigureBatteryProtection() {
        preferences.setBatteryProtectionReviewed(true)
        refreshState()
    }

    /**
     * Intent to open system Accessibility settings.
     */
    fun getAccessibilitySettingsIntent(): Intent {
        return AccessibilityServiceHelper.getAccessibilitySettingsIntent()
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    // --- Legacy compatibility methods for existing UI/tests ---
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

    fun resetLockState() {
        cancelFocusSession()
    }

    /**
     * Intent to launch the system Settings page for exact alarms (Android 12+).
     */
    fun getExactAlarmSettingsIntent(): Intent? {
        return timerManager.getExactAlarmSettingsIntent()
    }

    /**
     * Intent to launch application details / battery optimization settings
     * to help users on aggressive OEM devices (Vivo, iQOO, Xiaomi, etc.) configure background execution.
     */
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
                        remainingSeconds = rem
                    )
                }
                if (session.status != SessionStatus.ACTIVE || session.isExpired) {
                    _uiState.update { it.copy(currentScreen = AppScreen.SESSION_COMPLETE) }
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
