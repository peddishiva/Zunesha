# Zunesha

A consumer-focused, 100% on-device Android distraction blocker built with Kotlin and Jetpack Compose to restrict access to distracting applications during timed focus sessions.

---

## 1. Overview

**Zunesha** helps users reduce digital distractions during work, study, or focus blocks without requiring root access, Device Administrator/Device Owner provisioning, or VPN network tunneling. It pairs an Android `AccessibilityService` with `SYSTEM_ALERT_WINDOW` overlays and wall-clock session persistence (`endTimeMillis`) to block selected apps cleanly.

> **Current Package Identity:** `com.example.appblock` (namespace `com.example`). Production package/branding migration is deferred to a separate release decision.

---

## 2. Key Features

- **Unified Safe App Selection**: Select launchable user applications and updated user-facing system apps (e.g., Chrome, YouTube, Maps) while automatically safeguarding Zunesha itself, the active default launcher, critical system components (Settings, System UI, Phone, Emergency, Package Installer), and non-blockable system apps across the UI, `FocusSessionManager`, `AppLimitsManager`, and `ScheduleManager`.
- **Flexible Focus Modes, Pause/Resume & Breaks**:
  - **Countdown & Stopwatch Modes**: Run timed focus blocks (presets **1 min (Test)**, **5 min**, **15 min**, **25 min (Pomodoro)**, **60 min (Deep Work)**) or open-ended **Stopwatch** focus sessions.
  - **Pause/Resume & Configurable Breaks**: Standard Mode sessions support pausing and taking configurable or manual breaks; selected apps are **unblocked during pauses and breaks** while focus, paused, and break durations are tracked separately in saved session state.
- **Strict Mode Enforcement**: Rejects early session cancellation, pausing, manual break skipping/overrides, blocked-app edits, duration edits, and replacement sessions while active (`StrictModeController`).
- **Task-Isolated Foreground & Multi-Window Interception**: `AppBlockAccessibilityService` launches `BlockScreenActivity` (`singleTask` with isolated `taskAffinity=""`, debounced at 500 ms, and synchronized across reused launches via `launchGeneration`) for fullscreen launches and places touch-consuming `TYPE_APPLICATION_OVERLAY` overlays (`BlockOverlayController`) over split-screen or floating windows. Active Focus Sessions take strict precedence over daily-limit emergency unlocks.
- **Strict Mode Uninstall Guard**: `UninstallGuardController` intercepts system package-installer/launcher uninstall dialogs and recognized Settings "App info" screens targeting Zunesha during Strict Mode using an opaque protective overlay with a pinned **Return to Home Screen** action. *(See [Limitations](#7-privacy-security--known-limitations) — this uses public Accessibility/overlay APIs rather than Device Administrator policies.)*
- **Focus History, Summaries, Notes/Tags & Daily Goals**: Persist finished, cancelled, and interrupted sessions (`SessionHistoryEntry`), edit optional session notes and tags, inspect breakdowns of focus vs. paused vs. break time, and configure a local daily focus target (`DailyGoalConfig`).
- **On-Device Screen Time, Per-App Daily Limits & Local Focus Schedules**:
  - **Screen Time & Daily Limits**: Explicit Usage Access permission opt-in and local disclosure powering today's on-device `UsageStatsManager` screen-time view (`UsageStatsRepository`), per-app daily time limits (`AppLimitsManager`), reminder notifications, and configurable daily Emergency Access unlocks (automatically reset at local midnight / timezone changes).
  - **Local Schedules**: Recurring weekday/time focus schedules (`ScheduleManager`, `ScheduleReceiver`) with Android 10+ background-activity-launch-safe Start/Skip notifications (`ZuneshaNotificationHelper`).
- **Resilient Wall-Clock Timing**: Uses `FocusSession.endTimeMillis` (or elapsed stopwatch segments) and a unique `sessionId` in private `SharedPreferences` (`app_block_prefs`) as the authoritative source of truth, backed by Android 12+ `AlarmManager` (`setExactAndAllowWhileIdle` with `setAndAllowWhileIdle` fallback) and `BOOT_COMPLETED` / time / timezone / package-replace reconciliation (`BootReceiver`).

---

## 3. Technology Stack & Architecture

- **Language & UI**: Kotlin `2.2.10`, Jetpack Compose (BOM `2024.09.00`), Material 3 (M3), Coroutines/StateFlow.
- **Build System**: Gradle `9.3.1` (wrapper included), AGP `9.1.1`, `compileSdk = 36` (minor API 1), `targetSdk = 36`, `minSdk = 24`.
- **Architecture**: Single-module (`:app`) layered structure:
  - `MainActivity` + `AppBlockApp` (screens: `SETUP`, `SELECT_APPS`, `SESSION_SETUP`, `ACTIVE_SESSION`, `SESSION_COMPLETE`, `HISTORY`, `SCREEN_TIME`, `SCHEDULES`, with a 4-tab bottom bar) + `FocusHistoryGoalsUi` + `LimitsAndSchedulesUi` + `BlockViewModel`
  - `BlockScreenActivity` (`singleTask`, isolated `taskAffinity=""`, observable `BlockedAppDetails`, auto-updates on completion and subsequent sessions via `launchGeneration`)
  - `FocusSessionManager` + `StrictModeController` + `AppLimitsManager` + `ScheduleManager`
  - `AppRepository` + `UsageStatsRepository` + `FocusJsonCodec` + `BlockPreferences` (`SharedPreferences.MODE_PRIVATE`)
  - `AppBlockAccessibilityService` + `BlockOverlayController` + `UninstallGuardController`
  - `TimerManager` + `ZuneshaNotificationHelper` + `BlockExpirationReceiver` + `ScheduleReceiver` + `BootReceiver`

---

## 4. Required Permissions & Setup Model

Initial setup requires **2 mandatory permissions** (`2 of 2`):

| Permission | Protection Level | Purpose |
|---|---|---|
| `BIND_ACCESSIBILITY_SERVICE` | Signature / System | Required to detect active app windows, uninstall dialogs, and Zunesha's App Info screen. |
| `SYSTEM_ALERT_WINDOW` | Special App Access | Required to display blocking overlays over split-screen/floating windows and the Strict Mode Uninstall Guard. |

Additional optional / feature-gated manifest permissions:

| Permission | Protection Level | Purpose |
|---|---|---|
| `PACKAGE_USAGE_STATS` | Special App Access | Optional; enables on-device `UsageStatsManager` screen-time reporting and per-app daily limits (`Screen Time & Limits`). |
| `POST_NOTIFICATIONS` | Runtime (API 33+) | Optional; delivers local focus-schedule Start/Skip prompts and daily app-limit reminders. |
| `QUERY_ALL_PACKAGES` | Broad / Normal | Discovers installed launchable apps for selection and safety validation. |
| `SCHEDULE_EXACT_ALARM` | Special App Access (API 31+) | Optional high-precision timer/schedule wakeup; gracefully falls back to inexact alarms when denied or restricted by default on API 33+. |
| `RECEIVE_BOOT_COMPLETED` | Normal | Reconciles active/expired sessions, daily limits, and schedules after device reboot. |

**Background Protection (Recommended / Separate from Required Readiness):** The setup checklist includes an optional recommendation card for battery-optimization exemption, displaying the OS exemption state separately from whether the user opened Settings.

---

## 5. Project Structure

```text
app/src/main/java/com/example/
├── MainActivity.kt                                  # Launcher Activity, notification prompt & action routing
├── ui/theme/                                        # Material 3 color, typography, theme
└── appblock/
    ├── data/
    │   ├── AppRepository.kt                         # Launchable app discovery & unified eligibility policy
    │   ├── BlockPreferences.kt                      # Synchronized SharedPreferences & JSON persistence
    │   ├── FocusJsonCodec.kt                        # History, goals, limits & schedule serialization + date keys
    │   └── UsageStatsRepository.kt                  # On-device UsageStatsManager event aggregation
    ├── domain/
    │   ├── AppLimitsManager.kt                      # Daily limits, reminders, emergency access & midnight reset
    │   ├── FocusSessionManager.kt                   # Session lifecycle, pause/stopwatch/breaks, history & goals
    │   ├── ScheduleManager.kt                       # Local recurring focus schedules & start/skip handling
    │   └── StrictModeController.kt                  # Strict Mode invariant checks
    ├── guard/
    │   └── UninstallGuardController.kt              # Strict Mode uninstall & bounded App Info guard
    ├── model/
    │   ├── FocusModels.kt                           # History, daily goals, usage summaries, limits & schedules
    │   ├── FocusSession.kt                          # Authoritative session model (sessionId, mode, phase, endTimeMillis)
    │   ├── InstalledApp.kt                          # App list item model
    │   └── LockState.kt                             # Legacy compatibility model
    ├── overlay/
    │   └── BlockOverlayController.kt                # Multi-window/split-screen touch-blocking overlay
    ├── receiver/
    │   ├── BlockExpirationReceiver.kt               # Session-verified AlarmManager expiration handler
    │   ├── BootReceiver.kt                          # Boot, time/timezone, date & package-replace reconciliation
    │   └── ScheduleReceiver.kt                      # Scheduled reminder triggers & notification skip actions
    ├── service/
    │   ├── AccessibilityServiceHelper.kt            # Accessibility status & settings intent helper
    │   └── AppBlockAccessibilityService.kt          # Foreground/multi-window detection & Focus > Limit precedence
    ├── timer/
    │   ├── TimerManager.kt                          # Exact/inexact AlarmManager scheduler for sessions & schedules
    │   └── ZuneshaNotificationHelper.kt             # Local notification channels & BAL-safe intents
    └── ui/
        ├── AppBlockApp.kt                           # Compose navigation, bottom tabs & core session UI
        ├── BlockScreenActivity.kt                   # Task-isolated fullscreen blocking Activity
        ├── BlockViewModel.kt                        # StateFlow UI state, refresh & limit/schedule actions
        ├── FocusHistoryGoalsUi.kt                   # History list, session summaries & daily goal UI
        └── LimitsAndSchedulesUi.kt                  # Screen Time dashboard, app limit editor & Schedules UI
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

- **Zero Network Access**: `INTERNET` permission is not declared or merged in the final APK. All blocking, usage aggregation, schedules, history storage, and timers run 100% locally on-device.
- **Bounded Accessibility Scope**: `AppBlockAccessibilityService` reads `window.root.packageName` and `window.title`. During Strict Mode only, if a `KNOWN_SETTINGS_PACKAGES` window displays a recognized App Info title (never `"All apps"` or general Settings), `UninstallGuardController` checks `entity_header_title` or at most the top 3 non-editable header labels via bounded pre-order traversal (<= 32 nodes) to determine whether the App Info page belongs to Zunesha. Passwords, `EditText` fields, messages, and notifications are never inspected. `isAccessibilityTool` is not declared (`false` by default).
- **On-Device Usage Stats Limitations**: Screen-time totals and daily app limits rely on Android's `UsageStatsManager` (`queryEvents`), which reflects OS-reported foreground event accounting and may differ slightly from OEM Digital Wellbeing totals across multi-window states, split-second transitions, or clock adjustments.
- **Background Launch & Alarm Restrictions**: Because Android 10+ restricts background activity starts and Android 13+/14+ restricts `SCHEDULE_EXACT_ALARM` by default for non-exempt apps, scheduled focus rules post local **Start Now / Skip Today** notifications (`ZuneshaNotificationHelper`) and gracefully fall back to inexact alarms when exact alarms are denied.
- **Backup Exclusion**: `backup_rules.xml` and `data_extraction_rules.xml` exclude `app_block_prefs.xml` from legacy backup, Android 12+ cloud backup, and device-to-device transfer so active focus locks are not restored onto other devices.
- **Known Limitations**:
  - **No Device Administrator / Device Owner**: Uninstall protection uses an overlay over detected uninstall dialogs and recognized App Info screens. On Android versions or OEM locales whose Settings "App info" window title is unrecognized and lacks `entity_header_title`, or if scrolled past the top header on Compose Settings, **Force stop** access on App Info may not be guarded until the system uninstall dialog opens.
  - **OEM Battery Restrictions**: Aggressive OEM power managers (e.g., Vivo, Xiaomi, Oppo) can kill background services or delay alarms unless battery optimization is disabled by the user; wall-clock timing still reconciles whenever the app, receiver, or AccessibilityService runs.

---

## 8. License

Zunesha is licensed under the [MIT License](LICENSE). See [LICENSE](LICENSE) for the full license text.
