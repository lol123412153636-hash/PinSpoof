# PinSpoof

**App-scoped Xposed (LSPosed / LSPatch) module and rootless Morphe Patch Bundle for Android 7.0 – Android 16 (API 24–36).**

PinSpoof keeps system navigation, Recents, screenshots, and multitasking accessible inside scoped apps without modifying `system_server` (`android`).

---

## Which Mode Should You Use?

| Feature | Option 1: Morphe Patch (`.mpp`) | Option 2: LSPosed / LSPatch (`.apk`) |
| :--- | :--- | :--- |
| **Root / Xposed Required?** | No (works on stock devices) | Yes (LSPosed, LSPatch, etc.) |
| **How It Works** | Patches & re-signs the target APK directly | Hooks at runtime inside the app's ART process |
| **Signature / Integrity Checks** | May require DER cert & integrity toggles | Preserves original APK signature natively |
| **Configuration** | Set at patch time via Patching Options | Live per-app toggles, presets & event logs in UI |
| **`system_server` Scoping** | Not needed | **Never** scope `android` (app-scoped only) |

---

## Practical Usage

PinSpoof lets you stay in control of multitasking, screenshots, and system navigation without breaking apps that lock the screen or reset their state during brief interruptions:

- **Keep Android Navigation & Recents Unlocked**: Prevent apps from locking your device into Screen Pinning so the Back button, 3-button/gesture Recents overview, Quick Settings, and notifications remain accessible at all times without disrupting the app's internal layout or navigation state.
- **Multitask Without State Resets, Clipboard Wipes, or Media Pauses**: Open Recents, pull down the notification shade, check a reference note, reply to a message, or use floating/split-screen windows without triggering unwanted WebView playback/timer pauses, audio focus drops, clipboard clears, or full activity teardowns.
- **Take Screenshots & Cast Freely**: Strip restrictive `FLAG_SECURE` flags and secondary-display warnings so you can take personal screenshots, record your screen, or mirror displays without apps blanking out or complaining.
- **Zero `system_server` Footprint**: Operates strictly inside the scoped target app's own process (or inside a Morphe-patched APK), avoiding system-wide framework hooks.

---

## Capabilities Breakdown

| Module Area | What It Does | Hooked APIs & Scope |
| :--- | :--- | :--- |
| **System App Pinning** | Prevents Android from entering Screen Pinning while reporting active lock-task status back to the app. | Intercepts `Activity.startLockTask()`, `Activity.stopLockTask()`, `ActivityClient`, and Binder `Stub$Proxy` locally in ART. Reports `ActivityManager.getLockTaskModeState()` -> `LOCK_TASK_MODE_PINNED` (`2`), `isInLockTaskMode()` -> `true`, plus optional `Settings.System` (`lock_to_app_enabled`) and `DevicePolicyManager.isLockTaskPermitted()`. |
| **Foreground, Focus & Recents** | Keeps the app convinced it holds top window focus and foreground priority when switching apps or opening Recents. | Filters `BroadcastReceiver.onReceive()` for `Intent.ACTION_CLOSE_SYSTEM_DIALOGS` (`recentapps` / `homekey`) via dynamic `registerReceiver` (LSPosed) & bytecode patching (Morphe). Suppresses `onWindowFocusChanged(false)` (`Activity`, subclasses, `DecorView`, `Dialog`, `Window.Callback`), API 29+ `onTopResumedActivityChanged(false)`, and `onUserLeaveHint()`. Keeps `hasWindowFocus() -> true` and `IMPORTANCE_FOREGROUND` on `getMyMemoryState()` & `getRunningAppProcesses()`. |
| **WebView & Lifecycle Continuity** | Prevents pages, media players, and UI fragments from pausing or resetting on brief focus changes. | Injects DOM continuity across `onPageStarted`, `onPageFinished`, `onAttachedToWindow`, `setWebViewClient()`, and `loadUrl()`—suppressing `focusout`, `pagehide`, `freeze`, `blur`, `visibilitychange`, and `webkitvisibilitychange` while preserving `document.hidden = false`, `document.visibilityState = "visible"`, and `document.hasFocus() = true`. Maintains `getWindowVisibility() -> View.VISIBLE`, `dispatchWindowVisibilityChanged`, and `onVisibilityAggregated(false) -> true`. Preserves `onPause()` / `onStop()` on `androidx.fragment.app.Fragment`, `android.app.Fragment`, `Application.ActivityLifecycleCallbacks`, and `LifecycleRegistry` (`ON_PAUSE` / `ON_STOP`). |
| **Display, Media & Clipboard** | Enables screenshots/recording, prevents clipboard wipes, and preserves audio playback across interruptions. | Strips `FLAG_SECURE` on `Window` & `SurfaceView`, simulates zeroed pinned `WindowInsets`, exposes `Display.DEFAULT_DISPLAY` in `DisplayManager` (filtering secondary display callbacks), retains `AudioManager` focus, and blocks `ClipboardManager.clearPrimaryClip()` or blank `setPrimaryClip()` calls. |
| **Motion Sensor Stabilization** | Provides steady resting readings for apps that interrupt UI sessions when the device is moved. | Clamps accelerometer, gravity, gyroscope, and linear-acceleration events to resting readings and suppresses `TYPE_SIGNIFICANT_MOTION` triggers. |
| **Environment & Signature Compatibility** | Maintains compatibility with strict environment, package, and signature checks (including Morphe-repackaged APKs). | Reports `com.android.vending` as installer, filters framework/module packages from `PackageManager` queries, keeps `Thread.getStackTrace()` / `Throwable.getStackTrace()` clean of hook frames, filters `AccessibilityManager` & overlay state checks, and supports optional original signing certificate DER hex preservation (`PackageInfo.signatures` / `SigningInfo`) plus graceful `Task.getException()` handling. |

---

## Companion UI & Diagnostics

The Material 3 Expressive companion app gives you full control over how hooks behave per app:

| Feature | Description |
| :--- | :--- |
| **Preset Profiles** | Apply one-tap **Light** (pinning-only, ideal for games/`SurfaceView` apps), **Balanced** (recommended default), or **Aggressive** presets globally or per app. |
| **Timing Modes** | Choose **Reactive** (emulates pinned state only after `startLockTask()` is called) or **Always Pinned (from launch)**. |
| **Live Hook Counters** | Real-time counters for **Pinning**, **Focus**, **WebView**, and **Lifecycle** events with throttled live `XSharedPreferences` reloading. |
| **Live Hook Event Log** | Tap any counter tile to open a fullscreen-expandable method-level hit log and see exactly which hooks an app triggers. |
| **Profiles & Morphe Sync** | Import/export global and per-app rules as JSON, or open the **Morphe Patch Options** checklist to mirror your working LSPosed setup into Morphe Manager. |

---

## Setup Guides

### Option 1: Morphe Patching (No Root / No Xposed)

> **Note:** Morphe re-signs the patched APK. For apps that verify signing certificates or client integrity APIs, enable the optional signing certificate DER hex and integrity compatibility toggles in Patching Options, or use **Option 2 (LSPosed)**.

1. Download `PinSpoof-v1.5.0.mpp` from [Releases](https://github.com/redcatxus/PinSpoof/releases) *(or build locally in `morphe-patches/` via `gradle :patches:buildAndroid :patches:generatePatchesList`)*.
2. Import `PinSpoof-v1.5.0.mpp` into **Morphe Manager** (Expert Mode) or **Morphe Desktop CLI**.
3. Select your target APK and open **Patching Options** on the **PinSpoof** patch to choose a preset or customize individual toggles (pinning, Recents broadcasts, window focus, WebView JS/visibility, lifecycle preservation, multi-window/PiP, display/screenshot/audio/clipboard controls, sensor stabilization, and environment/signature compatibility).
4. Patch and install the resulting APK.

### Option 2: LSPosed Setup

1. Install **`PinSpoof-v1.5.0.apk`** (`versionCode: 8`) from [Releases](https://github.com/redcatxus/PinSpoof/releases).
2. Open **LSPosed Manager** -> **Modules** -> **PinSpoof**.
3. Enable the module and select **only the target apps** you want to affect (**keep System Framework (`android`) UNCHECKED**).
4. Open the **PinSpoof** companion app to select a preset (**Light**, **Balanced**, **Aggressive**) or customize granular toggles globally or per app *(use the **Morphe Patch Options** checklist if mirroring settings to Morphe Manager)*.
5. Force-stop and relaunch your target app.

| Module Metadata | Value |
| :--- | :--- |
| **Package ID** | `us.redcatx.pinspoof` |
| **Entry Class** | `us.redcatx.pinspoof.PinSpoofModule` |
| **Supported Android** | Android 7.0 – Android 16 (API 24–36) |

---

## Disclaimer & Support

This project was created with the assistance of Artificial Intelligence and is licensed under **GPL-3.0**. This software is provided **"as-is"**, without warranty of any kind, express or implied, including but not limited to the warranties of merchantability, fitness for a particular purpose, and non-infringement.

**No user support is provided.** Do not expect assistance with troubleshooting, app compatibility, or custom configurations—fork the repository and implement your own changes if needed. Use responsibly and solely on devices and software where you are authorized to do so.
