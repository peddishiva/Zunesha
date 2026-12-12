# Zunesha

A privacy-first, 100% on-device Android focus and digital-wellbeing application built with Kotlin and Jetpack Compose to restrict access to selected distracting apps during timed focus sessions and daily app limits.

---

## 1. Overview

**Zunesha** helps users reduce digital distractions during work, study, or focus blocks without requiring root access, Device Administrator/Device Owner provisioning, VPN tunneling, user accounts, or internet connectivity. It uses a minimized Android `AccessibilityService` (`typeWindowStateChanged` only, `canRetrieveWindowContent="false"`) together with wall-clock session persistence (`endTimeMillis`) and an optional window overlay (`SYSTEM_ALERT_WINDOW`) to block selected distracting apps cleanly.

> **Current Package Identity:** `com.example.appblock` (namespace `com.example`). Production package ID migration and release signing/R8 configuration are tracked separately before Google Play publication.

---

## 2. Key Features

- **Unified Safe App Selection & UPI/Banking Protection**: Select launchable user applications and updated user-facing system apps (e.g., Chrome, YouTube, Maps) while automatically excluding Zunesha itself, the active default launcher, critical system components (Settings, System UI, Phone, Dialer, Contacts, SMS/OTP Messaging, Emergency, Package Installer), and protected UPI, banking, payment, wallet, 2FA authenticator, password manager, and government ID packages across the UI, `FocusSessionManager`, `AppLimitsManager`, `ScheduleManager`, and `AppBlockAccessibilityService`.
- **Flexible Focus Modes, Pause/Resume & Breaks**:
  - **Countdown & Stopwatch Modes**: Run timed focus blocks (presets **1 min**, **5 min**, **15 min**, **25 min**, **60 min**) or open-ended **Stopwatch** focus sessions.
  - **Pause/Resume & Configurable Breaks**: Standard Mode sessions support pausing and taking configurable or manual breaks; selected apps are **unblocked during pauses and breaks** while focus, paused, and break durations are tracked separately.
- **In-App Strict Mode Lock**: Rejects early in-app cancellation, pausing, manual break skipping/overrides, blocked-app edits, duration edits, and replacement sessions while active (`StrictModeController`). Android Settings, Accessibility Settings, App Info, and uninstall dialogs are **never intercepted**, preserving full user device control.
- **Quick Blocking Pause & Permission Controls**: Top-bar security shortcut opens **Blocking & Permissions** with a one-tap **Pause Zunesha Blocking** switch (for standard sessions and daily limits) and a direct shortcut to **Android Accessibility Settings**.
- **Task-Isolated Foreground & Optional Multi-Window Blocking**: `AppBlockAccessibilityService` launches `BlockScreenActivity` (`singleTask`, isolated `taskAffinity=""`, 500 ms debounce) for fullscreen launches and optionally places `BlockOverlayController` overlays (API 24+ safe: `TYPE_APPLICATION_OVERLAY` on API 26+, `TYPE_PHONE` fallback on API 24–25) over split-screen or floating windows when the user opts into Display over other apps.
- **Focus History, Summaries, Notes/Tags & Daily Goals**: Persist finished, cancelled, and interrupted sessions (`SessionHistoryEntry`), edit optional session notes and tags, inspect focus vs. paused vs. break breakdowns, and track a local daily focus target (`DailyGoalConfig`).
- **On-Device Screen Time, Per-App Daily Limits & Local Focus Schedules**:
  - **Screen Time & Daily Limits**: Opt-in Usage Access powering today's on-device `UsageStatsManager` view (`UsageStatsRepository` with short-TTL caching), per-app daily limits (`AppLimitsManager`), reminder notifications using a dedicated monochrome status-bar icon (`ic_stat_zunesha`), and configurable daily Emergency Access unlocks.
  - **Local Schedules**: Recurring weekday/time focus schedules (`ScheduleManager`, `ScheduleReceiver`) with Android 10+ background-activity-launch-safe Start/Skip notifications (`ZuneshaNotificationHelper`).
- **Resilient Wall-Clock Timing**: Uses `FocusSession.endTimeMillis` (or elapsed stopwatch segments) and a unique `sessionId` in private `SharedPreferences` (`app_block_prefs`) backed by Android `AlarmManager` (`setExactAndAllowWhileIdle` with `setAndAllowWhileIdle` fallback) and `BOOT_COMPLETED` / time / timezone / package-replace reconciliation (`BootReceiver`).

---

## 3. Technology Stack & Architecture

- **Language & UI**: Kotlin `2.3.10`, Jetpack Compose (BOM `2026.02.01`), Material 3 (M3), Coroutines/StateFlow.
- **Build System**: Gradle `9.3.1` (wrapper included), AGP `9.1.1`, `compileSdk = 36` (minor API 1), `targetSdk = 36`, `minSdk = 24`.
- **Architecture**: Single-module (`:app`) MVVM / layered structure:
  - `MainActivity` + `AppBlockApp` + `SetupOnboardingUi` + `ActiveSessionUi` + `FocusHistoryGoalsUi` + `LimitsAndSchedulesUi` + `BlockViewModel`
  - `BlockScreenActivity` (`singleTask`, isolated `taskAffinity=""`)
  - `FocusSessionManager` + `StrictModeController` + `AppLimitsManager` + `ScheduleManager`
  - `AppRepository` + `UsageStatsRepository` + `FocusJsonCodec` + `BlockPreferences` (`SharedPreferences.MODE_PRIVATE`)
  - `AppBlockAccessibilityService` + `BlockOverlayController` + `UninstallGuardController` (retired non-intercepting stub)
  - `TimerManager` + `ZuneshaNotificationHelper` + `BlockExpirationReceiver` + `ScheduleReceiver` + `BootReceiver`

---

## 4. Permissions & Setup Model

Initial setup requires **1 mandatory permission** (`1 of 1`):

| Permission | Protection Level | Purpose |
|---|---|---|
| `BIND_ACCESSIBILITY_SERVICE` | Signature / System | Required to detect the active foreground app package name during focus sessions and daily app limits (`typeWindowStateChanged` only, `canRetrieveWindowContent="false"`). |

Additional optional / feature-gated manifest permissions:

| Permission | Protection Level | Purpose |
|---|---|---|
| `SYSTEM_ALERT_WINDOW` | Special App Access | Optional; covers blocked apps in split-screen or floating windows. Core fullscreen blocking and Strict Mode work without it. |
| `PACKAGE_USAGE_STATS` | Special App Access | Optional; enables on-device `UsageStatsManager` screen-time reporting and per-app daily limits. |
| `POST_NOTIFICATIONS` | Runtime (API 33+) | Optional; delivers local focus-schedule Start/Skip prompts and daily app-limit reminders. |
| `QUERY_ALL_PACKAGES` | Broad / Normal | Discovers installed launchable apps for selection and safety validation. |
| `SCHEDULE_EXACT_ALARM` | Special App Access (API 31+) | Optional high-precision timer/schedule wakeup; gracefully falls back to inexact alarms when denied. |
| `RECEIVE_BOOT_COMPLETED` | Normal | Reconciles active/expired sessions, daily limits, and schedules after device reboot. |

**Background Protection (Optional):** The setup screen includes an optional card for battery-optimization exemption so aggressive OEM power managers do not interrupt focus timers.

---

## 5. Building, Signing & Testing

### Build & Test Commands (via Gradle Wrapper)
```bash
# Compile debug APK
./gradlew :app:assembleDebug

# Run all JVM / Robolectric / Compose UI tests
./gradlew :app:testDebugUnitTest --rerun-tasks

# Run Android Lint
./gradlew :app:lint
```

### Signing Notes for Fresh Clones
- **Debug**: `app/build.gradle.kts` currently configures `debugConfig` pointing to `${rootDir}/debug.keystore` (excluded from Git via `.gitignore`). On a fresh local clone outside AI Studio, either generate a local debug keystore with `keytool` or switch `buildTypes.debug` to Android's default debug keystore (or fall back when `debug.keystore` is absent).
- **Release**: Configured via environment variables (`KEYSTORE_PATH` defaulting to `${rootDir}/my-upload-key.jks`, `STORE_PASSWORD`, `KEY_PASSWORD`, alias `upload`). Never commit `.jks`, `.keystore`, or `.env` files.

---

## 6. Privacy, Security, UPI/Banking Safety & Known Limitations

- **Zero Network Access**: `INTERNET` permission is not declared or merged in the final APK. All blocking, usage aggregation, schedules, history storage, and timers run 100% locally on-device.
- **Minimal Accessibility Scope**: `accessibility_service_config.xml` sets `accessibilityEventTypes="typeWindowStateChanged"`, `canRetrieveWindowContent="false"`, and `accessibilityFlags="flagDefault"`. Zunesha cannot read screen text, passwords, OTPs, messages, or notifications.
- **No Settings or Uninstall Interception**: Android Settings, Accessibility Settings, App Info, and system uninstall confirmation flows are never intercepted or overlaid.
- **UPI / Banking Compatibility & Honest OS-Level Caveat**: Zunesha excludes major UPI, banking, payment, wallet, 2FA, and SMS/OTP apps from selection and runtime blocking. However, some Indian banking and UPI apps run OS-level RASP/anti-fraud checks that warn or restrict operation whenever **any** third-party Accessibility Service is enabled on the device — even if that service never reads window content or targets the banking app. Users can pause blocking in-app or disable Zunesha's Accessibility Service directly via Android Accessibility Settings at any time. Real-device testing on target Indian banking/UPI apps is still required before Play Store release.
- **Battery Efficiency**: Daily-limit periodic rechecks run only when at least one daily limit is configured, blocking is not paused, and the device screen is interactive (`ACTION_SCREEN_OFF` cancels polling immediately).
- **Backup Exclusion**: `backup_rules.xml` and `data_extraction_rules.xml` exclude `app_block_prefs.xml` from cloud backup and device transfer.

---

## 7. License

Zunesha is licensed under the [MIT License](LICENSE). See [LICENSE](LICENSE) for the full license text.
