# Zunesha — Testing & Verification Guide

This document outlines the automated test suites and physical/emulator verification procedures for **Zunesha**.

---

## 1. Automated Test Suite (Local JVM, Robolectric & Compose UI)

All automated tests run via the Gradle wrapper without requiring a physical device:

```bash
# macOS / Linux
./gradlew :app:testDebugUnitTest

# Windows PowerShell
.\gradlew.bat :app:testDebugUnitTest
```

### Test Files & Coverage

| Test File | Environment | Summary of Coverage |
|---|---|---|
| [`AppBlockLogicTest.kt`](app/src/test/java/com/example/appblock/AppBlockLogicTest.kt) | Robolectric (SDK 34) | Session timing math, multi-package blocking, Strict Mode guards, persistence across restart, critical component protection, retired `UninstallGuardController` non-interference, overlay lifecycle, `TimerManager` fallback, `BootReceiver`, multi-window detection & debounce, setup routing/revocation. |
| [`SessionIntegrityAndUiTest.kt`](app/src/test/java/com/example/appblock/SessionIntegrityAndUiTest.kt) | Robolectric + Compose UI (SDK 34) | `sessionId`/timestamp validation in `BlockExpirationReceiver` (matching, stale, early, duplicate, cancelled, missing-identity, legacy migration), `BootReceiver` rescheduling, `BlockScreenContent` alarm & clock transition, unified `AppRepository`/`FocusSessionManager` eligibility policy, deterministic primary app/label pairing, legacy `UninstallGuardController` non-interference & view checks, all setup readiness combinations (`1 of 1` mandatory Accessibility permission), and backup XML exclusions. |
| [`AuditRemediationTest.kt`](app/src/test/java/com/example/appblock/AuditRemediationTest.kt) | Robolectric (SDK 34) | Retired `UninstallGuardController` non-interference, UPI/banking exclusion, minimal `accessibility_service_config.xml` verification, global blocking pause toggle, and screen-off daily-limit polling cancellation. |
| [`UpiCompatibilityOptimizationTest.kt`](app/src/test/java/com/example/appblock/UpiCompatibilityOptimizationTest.kt) | Robolectric (SDK 34) | `ProtectedAppsPolicy` UPI/banking protection across sessions, Strict Mode, Daily Limits, and Schedules; `BlockOverlayController` refusal/auto-dismissal and absence of `FLAG_LAYOUT_NO_LIMITS`; skipped window queries for protected/unrelated apps and split-screen payment overlay dismissal; core feature preservation. |
| [`FocusHomeRedesignTest.kt`](app/src/test/java/com/example/appblock/FocusHomeRedesignTest.kt) | Robolectric + Compose UI (SDK 34) | Focus Home dashboard layout, duration selector, and app-picker interactions. |
| [`UiPolishVisualAuditTest.kt`](app/src/test/java/com/example/appblock/UiPolishVisualAuditTest.kt) | Robolectric + Compose UI (SDK 34) | UI layout polish, typography, navigation, and accessibility semantics checks across primary screens. |
| [`BlockScreenActivityTest.kt`](app/src/test/java/com/example/appblock/BlockScreenActivityTest.kt) | Robolectric + Compose UI (SDK 34) | `BlockScreenActivity` `singleTask` reuse via `onNewIntent()`, updating app name/package and clearing stale details when a missing package is supplied. |
| [`PausedSessionTest.kt`](app/src/test/java/com/example/appblock/PausedSessionTest.kt) | Robolectric (SDK 34) | Standard-mode session pause/resume unblocking and active segment timing persistence. |
| [`Group1To3FeatureTest.kt`](app/src/test/java/com/example/appblock/Group1To3FeatureTest.kt) | Robolectric + Compose UI (SDK 34) | Stopwatch mode, pause/resume/break timing & history outcomes, Strict Mode rejection of pause/breaks, daily focus goals & notes/tags, Usage Access denied/revoked handling, per-app daily limits & emergency unlock vs. Focus override, local schedules & delayed alarms, `BootReceiver` date/timezone rollover, and `BlockScreenContent` `launchGeneration` refresh across reused `singleTask` sessions. |
| [`ExampleRobolectricTest.kt`](app/src/test/java/com/example/ExampleRobolectricTest.kt) | Robolectric (SDK 34) | Verifies `R.string.app_name` resolves to `"Zunesha"`. |
| [`GreetingScreenshotTest.kt`](app/src/test/java/com/example/GreetingScreenshotTest.kt) | Roborazzi + Compose (SDK 34) | Captures/checks Pixel 8 screenshot of `AccessibilitySetupScreen`. |
| [`ExampleUnitTest.kt`](app/src/test/java/com/example/ExampleUnitTest.kt) | Local JVM | Template unit test check. |
| [`ExampleInstrumentedTest.kt`](app/src/androidTest/java/com/example/ExampleInstrumentedTest.kt) | Android Device / Emulator | Asserts `targetContext.packageName == BuildConfig.APPLICATION_ID`. |

---

## 2. Device & Emulator Verification Procedure

### Setup & Installation
1. Connect an Android device (API 24+) with **USB Debugging** enabled, or start an Android emulator (`adb devices -l`).
2. Build and install the debug APK:
   ```bash
   ./gradlew :app:assembleDebug
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   adb shell am start -n com.example.appblock/com.example.MainActivity
   ```

### Verification Checklist
1. **Setup & Permissions (`CompleteSetupScreen`)**:
   - Confirm readiness counts **1 of 1 required protection** (**Accessibility Service** only).
   - Confirm **Display over other apps (Optional)** and **Background protection** appear separately under **Optional Enhancements & Safety**, with battery protection reflecting actual OS exemption separately from opening Settings.
   - Complete setup to enter `SelectAppsScreen`.
2. **App Selection (`SelectAppsScreen`)**:
   - Confirm protected system apps are marked `Protected system app (not blockable)` and protected UPI, banking, wallet, and authentication apps are marked `Protected payment / banking app (not blockable)` and cannot be checked.
   - Select one or more eligible distraction apps (e.g., Chrome, Maps, YouTube) and tap **Configure Session**.
3. **Session Configuration, Pause/Resume, Breaks & Stopwatch (`SessionSetupScreen` / `ActiveSessionScreen`)**:
   - Test both **Countdown** (`1 min`, `5 min`, `15 min`, `25 min`, `60 min`, plus optional break/cycle settings) and **Stopwatch** modes.
   - In Standard Mode (`StrictMode = false`), verify **Pause**, **Resume**, and **Take Break** unblock selected apps while paused/on break and re-block on resume, and **End Session Early** records an interrupted history entry.
   - Toggle **Strict Mode** ON and confirm Pause/Take Break/End Session Early and blocked-app edits are locked while running.
4. **Blocking, Task Isolation & Multi-App Switching**:
   - Launch a blocked app from the Home screen; confirm `BlockScreenActivity` intercepts it with countdown/elapsed time, and confirm Zunesha `MainActivity` still opens normally in its own task (`taskAffinity=""`).
   - Switch between blocked apps or start a subsequent Countdown/Stopwatch session after an earlier session ended, verifying `BlockScreenActivity` refreshes cleanly (`launchGeneration`).
   - In split-screen/floating mode, verify `BlockOverlayController` covers only the blocked app pane.
5. **Focus History, Summaries & Daily Focus Goal (`History & Goals`)**:
   - Verify completed/ended sessions persist with accurate Focus, Paused, and Break time, editable notes/tags, and daily goal progress.
6. **Screen Time, Per-App Daily Limits & Emergency Access (`Screen Time & Limits`)**:
   - Verify denied/revoked **Usage Access** state shows clear explanation and setup prompt, and granting Usage Access populates today's foreground usage stats.
   - Configure a per-app daily limit, verify reminder notification and limit block with **Emergency Access**, and verify an active **Focus Session** overrides Emergency Access until Focus ends.
7. **Local Focus Schedules (`Focus Schedules`)**:
   - Create a schedule (days, time, selected apps) and confirm notification (`Start Now` / `Skip Today`) behavior across exact/inexact alarm permissions and background-launch restrictions.
8. **Strict Mode Non-Interference & UPI/Banking Safety**:
   - During an active Strict Mode session, open Android **Settings → Accessibility → Zunesha** and **Settings → Apps → Zunesha** (`App info`) and confirm Zunesha **never intercepts or overlays** Android Settings, Accessibility Settings, App Info, or system uninstall flows (`UninstallGuardController` is retired).
   - On a physical device with Accessibility Service and optional Overlay permission enabled, test switching from a blocked app (and in split-screen) into **Google Pay**, **PhonePe**, **Paytm**, and target **banking apps** to verify Zunesha immediately dismisses any blocking overlay and never obscures payment screens (note: some banking apps may still run OS-level RASP checks against any enabled Accessibility Service).
9. **Expiration & Reboot (`BootReceiver`)**:
   - Let a 1-minute countdown finish while `BlockScreenActivity` is open; verify it updates to **Session Complete** / `00:00` / **Unlocked — Ready to use**.
   - Test reboot reconciliation across an active session (`adb reboot` on emulator/device) and verify `BootReceiver` marks expired sessions complete, preserves stopwatch elapsed state, and reschedules active timers and schedules.
