# Zunesha

A consumer-focused, 100% on-device Android distraction blocker built with Kotlin and Jetpack Compose to restrict access to distracting applications during timed focus sessions.

---

## 1. Overview

**Zunesha** helps users reduce digital distractions during work, study, or focus blocks without requiring root access, Device Administrator/Device Owner provisioning, or VPN network tunneling. It pairs an Android `AccessibilityService` with `SYSTEM_ALERT_WINDOW` overlays and wall-clock session persistence (`endTimeMillis`) to block selected apps cleanly.

> **Current Package Identity:** `com.example.appblock` (namespace `com.example`). Production package/branding migration is deferred to a separate release decision.

---

## 2. Key Features

- **Unified Safe App Selection**: Select launchable user applications and updated user-facing system apps (e.g., Chrome, YouTube, Maps) while automatically safeguarding Zunesha itself, the active default launcher, critical system components (Settings, System UI, Phone, Emergency, Package Installer), and non-blockable system apps across both the UI and `FocusSessionManager`.
- **Flexible Focus Presets**: Configurable countdown durations: **1 min (Test)**, **5 min**, **15 min**, **25 min (Pomodoro)**, and **60 min (Deep Work)**.
- **Strict Mode Enforcement**: Rejects early session cancellation, blocked-app edits, duration edits, and replacement sessions while active (`StrictModeController`).
- **Foreground & Multi-Window Interception**: `AppBlockAccessibilityService` launches `BlockScreenActivity` (debounced at 500 ms, with back-button routing to Home) for fullscreen launches and places touch-consuming `TYPE_APPLICATION_OVERLAY` overlays (`BlockOverlayController`) over split-screen or floating windows.
- **Strict Mode Uninstall Guard**: `UninstallGuardController` intercepts system package-installer/launcher uninstall dialogs and recognized Settings "App info" screens targeting Zunesha during Strict Mode using an opaque protective overlay with a pinned **Return to Home Screen** action. *(See [Limitations](#8-privacy-security--known-limitations) — this uses public Accessibility/overlay APIs rather than Device Administrator policies.)*
- **Resilient Wall-Clock Timing**: Uses `FocusSession.endTimeMillis` and a unique `sessionId` in private `SharedPreferences` (`app_block_prefs`) as the authoritative source of truth, backed by Android 12+ `AlarmManager` (`setExactAndAllowWhileIdle` with `setAndAllowWhileIdle` fallback) and `BOOT_COMPLETED` reconciliation.

---

## 3. Technology Stack & Architecture

- **Language & UI**: Kotlin `2.2.10`, Jetpack Compose (BOM `2024.09.00`), Material 3 (M3), Coroutines/StateFlow.
- **Build System**: Gradle `9.3.1` (wrapper included), AGP `9.1.1`, `compileSdk = 36` (minor API 1), `targetSdk = 36`, `minSdk = 24`.
- **Architecture**: Single-module (`:app`) layered structure:
  - `MainActivity` + `AppBlockApp` (5 screens: `SETUP`, `SELECT_APPS`, `SESSION_SETUP`, `ACTIVE_SESSION`, `SESSION_COMPLETE`) + `BlockViewModel`
  - `BlockScreenActivity` (`singleTask`, observable `BlockedAppDetails`, auto-updates on completion)
  - `FocusSessionManager` + `StrictModeController`
  - `AppRepository` + `BlockPreferences` (`SharedPreferences.MODE_PRIVATE`)
  - `AppBlockAccessibilityService` + `BlockOverlayController` + `UninstallGuardController`
  - `TimerManager` + `BlockExpirationReceiver` + `BootReceiver`

---

## 4. Required Permissions & Setup Model

Initial setup requires **2 mandatory permissions** (`2 of 2`):

| Permission | Protection Level | Purpose |
|---|---|---|
| `BIND_ACCESSIBILITY_SERVICE` | Signature / System | Required to detect active app windows, uninstall dialogs, and Zunesha's App Info screen. |
| `SYSTEM_ALERT_WINDOW` | Special App Access | Required to display blocking overlays over split-screen/floating windows and the Strict Mode Uninstall Guard. |

Additional manifest permissions:

| Permission | Protection Level | Purpose |
|---|---|---|
| `QUERY_ALL_PACKAGES` | Broad / Normal | Discovers installed launchable apps for selection and safety validation. |
| `SCHEDULE_EXACT_ALARM` | Special App Access (API 31+) | Optional high-precision timer wakeup; gracefully falls back to inexact alarms when denied. |
| `RECEIVE_BOOT_COMPLETED` | Normal | Reconciles expired sessions or reschedules active timers after device reboot. |

**Background Protection (Recommended / Separate from Required Readiness):** The setup checklist includes an optional recommendation card for battery-optimization exemption, displaying the OS exemption state separately from whether the user opened Settings.

---

## 5. Project Structure

```text
app/src/main/java/com/example/
├── MainActivity.kt                                  # Launcher Activity hosting Compose UI
├── ui/theme/                                        # Material 3 color, typography, theme
└── appblock/
    ├── data/
    │   ├── AppRepository.kt                         # Launchable app discovery & unified eligibility policy
    │   └── BlockPreferences.kt                      # Synchronized SharedPreferences persistence
    ├── domain/
    │   ├── FocusSessionManager.kt                   # Session lifecycle, validation & clock reconciliation
    │   └── StrictModeController.kt                  # Strict Mode invariant checks
    ├── guard/
    │   └── UninstallGuardController.kt              # Strict Mode uninstall & bounded App Info guard
    ├── model/
    │   ├── FocusSession.kt                          # Authoritative session model (sessionId, endTimeMillis)
    │   ├── InstalledApp.kt                          # App list item model
    │   └── LockState.kt                             # Legacy compatibility model
    ├── overlay/
    │   └── BlockOverlayController.kt                # Multi-window/split-screen touch-blocking overlay
    ├── receiver/
    │   ├── BlockExpirationReceiver.kt               # Session-verified AlarmManager expiration handler
    │   └── BootReceiver.kt                          # BOOT_COMPLETED reconciliation & rescheduling
    ├── service/
    │   ├── AccessibilityServiceHelper.kt            # Accessibility status & settings intent helper
    │   └── AppBlockAccessibilityService.kt          # Foreground/multi-window detection & debounce
    ├── timer/
    │   └── TimerManager.kt                          # Exact/inexact AlarmManager scheduler
    └── ui/
        ├── AppBlockApp.kt                           # Compose navigation & 5 screen composables
        ├── BlockScreenActivity.kt                   # Fullscreen blocking Activity
        └── BlockViewModel.kt                        # StateFlow UI state & lifecycle refresh
```

---

## 6. Building, Signing & Testing

### Prerequisites
- Android Studio (with bundled JetBrains Runtime / **JDK 25** for the Gradle daemon toolchain; Java 11 bytecode compatibility target).
- Android SDK 36 (minor API 1) and Build Tools (`local.properties` pointing to your SDK).
- **Windows Android CLI note**: Windows Application Control may block `zip.dll` in the `android` CLI's embedded JRE; set `JAVA_HOME` to Android Studio's JBR (`C:\Program Files\Android\Android Studio\jbr`) when running Gradle or `android sdk` commands.

### Build & Test Commands (via Gradle Wrapper)
```bash
# Compile debug APK
./gradlew :app:assembleDebug

# Run all unit, Robolectric, Compose UI, and Roborazzi screenshot tests
./gradlew :app:testDebugUnitTest
```
On Windows PowerShell:
```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest
```

### Signing Prerequisites
- **Debug**: Configured to use `${rootDir}/debug.keystore` (excluded from Git; generate locally with `keytool` if absent).
- **Release**: Configured via environment variables (`KEYSTORE_PATH` defaulting to `${rootDir}/my-upload-key.jks`, `STORE_PASSWORD`, `KEY_PASSWORD`, alias `upload`). Never commit `.jks`, `.keystore`, or `.env` files.

---

## 7. Privacy, Security & Known Limitations

- **Zero Network Access**: `INTERNET` permission is not declared or merged in the final APK. All blocking, storage, and timers run 100% locally on-device.
- **Bounded Accessibility Scope**: `AppBlockAccessibilityService` reads `window.root.packageName` and `window.title`. During Strict Mode only, if a `KNOWN_SETTINGS_PACKAGES` window displays a recognized App Info title (never `"All apps"` or general Settings), `UninstallGuardController` checks `entity_header_title` or at most the top 3 non-editable header labels via bounded pre-order traversal (<= 32 nodes) to determine whether the App Info page belongs to Zunesha. Passwords, `EditText` fields, messages, and notifications are never inspected.
- **Backup Exclusion**: `backup_rules.xml` and `data_extraction_rules.xml` exclude `app_block_prefs.xml` from legacy backup, Android 12+ cloud backup, and device-to-device transfer so active focus locks are not restored onto other devices.
- **Known Limitations**:
  - **No Device Administrator / Device Owner**: Uninstall protection uses an overlay over detected uninstall dialogs and recognized App Info screens. On Android versions or OEM locales whose Settings "App info" window title is unrecognized and lacks `entity_header_title`, or if scrolled past the top header on Compose Settings, **Force stop** access on App Info may not be guarded until the system uninstall dialog opens.
  - **OEM Battery Restrictions**: Aggressive OEM power managers (e.g., Vivo, Xiaomi, Oppo) can kill background services or delay alarms unless battery optimization is disabled by the user; wall-clock `endTimeMillis` still reconciles whenever the app or AccessibilityService runs.

---

## 8. License

License not yet selected; no license file is currently included in this repository.
