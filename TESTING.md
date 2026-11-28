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
| [`AppBlockLogicTest.kt`](app/src/test/java/com/example/appblock/AppBlockLogicTest.kt) | Robolectric (SDK 34) | Session timing math, multi-package blocking, Strict Mode guards, persistence across restart, critical component protection, uninstall/launcher detection & non-interference, overlay lifecycle, `TimerManager` fallback, `BootReceiver`, multi-window detection & debounce, setup routing/revocation. |
| [`SessionIntegrityAndUiTest.kt`](app/src/test/java/com/example/appblock/SessionIntegrityAndUiTest.kt) | Robolectric + Compose UI (SDK 34) | `sessionId`/timestamp validation in `BlockExpirationReceiver` (matching, stale, early, duplicate, cancelled, missing-identity, legacy migration), `BootReceiver` rescheduling, `BlockScreenContent` alarm & clock transition, unified `AppRepository`/`FocusSessionManager` eligibility policy, deterministic primary app/label pairing, opaque/pinned Uninstall Guard dialog layout, bounded API 36 App Info detection, all setup readiness combinations, and backup XML exclusions. |
| [`BlockScreenActivityTest.kt`](app/src/test/java/com/example/appblock/BlockScreenActivityTest.kt) | Robolectric + Compose UI (SDK 34) | `BlockScreenActivity` `singleTask` reuse via `onNewIntent()`, updating app name/package and clearing stale details when a missing package is supplied. |
| [`ExampleRobolectricTest.kt`](app/src/test/java/com/example/ExampleRobolectricTest.kt) | Robolectric (SDK 36) | Verifies `R.string.app_name` resolves to `"Zunesha"`. |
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
   - Confirm readiness counts **2 of 2 required protections** (Accessibility Service + Display over other apps).
   - Confirm **Background protection** appears separately as **Recommended** and reflects actual OS exemption separately from opening Settings.
   - Complete setup to enter `SelectAppsScreen`.
2. **App Selection (`SelectAppsScreen`)**:
   - Confirm protected system apps are marked non-blockable (`Protected system app (not blockable)`) and cannot be checked.
   - Select one or more eligible distraction apps (e.g., Chrome, Maps, YouTube) and tap **Configure Session**.
3. **Session Configuration & Start (`SessionSetupScreen`)**:
   - Select **1 min (Test)** (available presets: `1 min`, `5 min`, `15 min`, `25 min`, `60 min`).
   - Toggle **Strict Mode** ON and tap **Start Focus Session**.
4. **Blocking & Multi-App Switching**:
   - Launch a blocked app from the Home screen; confirm `BlockScreenActivity` intercepts it with countdown and no early-exit option.
   - If multiple apps are blocked, switch to a second blocked app and verify `BlockScreenActivity` refreshes to show the second app's name, package, and icon.
   - In split-screen/floating mode, verify `BlockOverlayController` covers only the blocked app pane.
5. **Strict Mode Uninstall Guard & App Info**:
   - Open Android **Settings → Apps → Zunesha** (`App info`) during an active Strict Mode session and verify `UninstallGuard` covers it with an opaque overlay and visible, clickable **Return to Home Screen** footer button.
   - Verify general Settings (Wi-Fi, All apps) and other apps' App Info pages are **not** blocked.
6. **Expiration & Reboot**:
   - Let the 1-minute countdown finish while `BlockScreenActivity` is open; verify it updates to **Session Complete** / `00:00` / **Unlocked — Ready to use**.
   - Test a Standard Mode session (`StrictMode = false`) and verify **End Session Early** cancels cleanly.
   - Test reboot reconciliation across an active session (`adb reboot` on emulator/device) and verify `BootReceiver` marks expired sessions complete or reschedules active timers.
