# 03. Minimal Settings App & Live Preferences

- **Date:** 2026-12-03
- **Phase:** 03 — Minimal Settings App & Live Preferences
- **Project Mode:** Prototype / MVP
- **Build Approach:** Tracer Bullet
- **Status:** Verified
- **Stack & Libraries:** Kotlin `2.0.21` + Kotlin Compose Compiler plugin (`org.jetbrains.kotlin.plugin.compose`), AGP `8.5.2`, Gradle `8.7`, Android `minSdk 26` / `targetSdk 35` / `compileSdk 35`, Jetpack Compose BOM `2024.10.01` (`ui`, `ui-tooling-preview`, `material3`, debug `ui-tooling`), `androidx.activity:activity-compose:1.9.3`, `SharedPreferences` (`ImePreferences`), JUnit 4 (`junit:junit:4.13.2`) *(`:app` only; `:core-ime`, `:engine-en`, and `:engine-my` remain untouched)*

## Summary
Phase 03 delivers LatKwat's minimal, single-screen Jetpack Compose Settings app (`SettingsActivity`) in `:app` and hardens live, bidirectional preference synchronization with `LatKwatImeService`. It guides first-time users through enabling and selecting LatKwat via a live-refreshing 2-step setup banner, exposes Burmese typing style (`Bagan Style` / `Thin Bone Gyi` / `Standard Unicode`), Burmese double-tap shortcuts, Number Bar visibility, haptic feedback, key-press sound, and flat `System / Dark / Light` theme selection matching `KeyboardTheme`, and pins an always-visible Test Input Box above the keyboard so every toggle can be felt and verified live without dismissing the IME.

## Rationale & Trade-Offs
- **Chosen direction:** Single-screen Jetpack Compose Material 3 `SettingsActivity` with a plain Kotlin `SettingsStateController` over `ImePreferences` (no Navigation, ViewModel, Hilt, AppCompat, or `material-icons-extended`), flat color tokens derived from `KeyboardTheme.Dark` / `KeyboardTheme.Light`, sticky bottom Test Input Box with `imePadding()`, and `:app`-only scope so Phase 01/02 modules and tests stay intact.
- **Runner-up considered:** Adding `lifecycle-viewmodel-compose` + `StateFlow` (unnecessary boilerplate for 6 local boolean/enum preferences); Material You dynamic color (diverges from the keyboard's deliberate flat slate aesthetic); routing Enter long-press (`-100`) to `SettingsActivity` (would require changing `:core-ime` / `:engine-en` / `:engine-my` contracts and Phase 01/02 tests, whereas launcher icon + `method.xml` `settingsActivity` cover Android entry points cleanly).
- **Trade-off accepted:** No multi-screen navigation, keyboard height slider, or custom theme editor in MVP; Spacebar and Enter long-press retain their existing IME picker behavior while Settings is opened via the app launcher or Android System Keyboard Settings.

## Requirements & Acceptance Criteria
- **AC-1 (App Launcher & Android System Settings Integration):** Installing the APK displays a LatKwat adaptive launcher icon that opens `SettingsActivity`, and `app/src/main/res/xml/method.xml` declares `android:settingsActivity="me.htetoowai.latkwat.settings.SettingsActivity"` so Android System Keyboard Settings launches it directly.
- **AC-2 (Live 2-Step IME Setup Card):** `SettingsScreen` shows a smart setup banner at the top reflecting live `(isEnabled, isSelected)` status: Step 1 ("Enable LatKwat") opens `Settings.ACTION_INPUT_METHOD_SETTINGS`; Step 2 ("Select LatKwat", enabled once Step 1 passes) invokes `InputMethodManager.showInputMethodPicker()`. Status refreshes automatically on `onResume`, `onWindowFocusChanged(true)` (when the IME picker dialog closes), and `Settings.Secure.DEFAULT_INPUT_METHOD` `ContentObserver` updates. When both are satisfied, the card collapses into a compact "LatKwat is active" status row (with a quick "Switch" button to reopen the IME picker).
- **AC-3 (Complete Live Settings Controls):** `SettingsScreen` exposes:
  1. **Burmese Typing Style** (`pref_burmese_typing_style`): single-choice selector for **Bagan Style** (`BAGAN`, default — preposed `ေ` and `ြ`), **Thin Bone Gyi** (`THIN_BONE_GYI` — preposed `ေ`, post-consonant `ြ`), and **Standard Unicode** (`UNICODE` — phonetic logical order).
  2. **Double-Tap Shortcuts** (`pref_double_tap_enabled`, default `true`): toggle for `700 ms` Burmese double-tap secondary characters (long-press popups always remain active).
  3. **Show Number Bar** (`pref_number_bar_visible`, default `false`): toggle synchronized bidirectionally with Row 0 Col 4 (`-82`/`-83`) on the keyboard.
  4. **Haptic Feedback** (`pref_haptic_enabled`, default `true`) and **Key-Press Sound** (`pref_sound_enabled`, default `false`).
  5. **Theme** (`pref_theme_mode`, default `SYSTEM`): 3-way selector for **System**, **Dark**, and **Light**.
- **AC-4 (Flat Palette Matching `KeyboardTheme` & Live App/IME Theming):** `LatKwatSettingsTheme` derives its dark and light Material 3 color schemes directly from `KeyboardTheme.Dark` (`#1C1F24` background, `#2E333B` surface, `#F5F7FA` on-surface, `#9AA2AE` secondary text) and `KeyboardTheme.Light` (`#ECEFF4` background, `#FFFFFF` surface, `#1E232A` on-surface, `#6B7280` secondary text). Switching Theme updates both `SettingsActivity` (including status/navigation bar icon contrast via `enableEdgeToEdge`) and the live `KeyboardView` immediately.
- **AC-5 (Sticky Bottom Test Input Box & Live IME Hardening):** A persistent bottom bar (`imePadding()`) holds a multi-line `OutlinedTextField` ("Try LatKwat here…") with a quick Clear action so users can type while toggling any setting above without dismissing the keyboard. Changing any preference updates the open `LatKwatImeService` immediately and persists across process restarts; changing `burmeseTypingStyle` or `doubleTapEnabled` mid-word finishes active composing and resets `multiTapTracker` (`onCursorMoved()`); changing `numberBarVisible` resizes the open `KeyboardView` immediately.
- **AC-6 (Pure Unit Tests & Clean Module Boundaries):** `:core-ime`, `:engine-en`, and `:engine-my` remain untouched with zero `android.*` imports; JUnit 4 tests in `:app` verify `ImeStatusChecker` parsing, `SettingsStateController` read/write/bidirectional listener behavior, and `LatKwatImeService` live preference sync rules; `./gradlew test assembleDebug` passes cleanly.

## Technical Design

### Files & Module Layout
- **Build, Manifest & Resources (`:app` and root):**
  - `gradle/libs.versions.toml` *(modified)* — Add `kotlin-compose` plugin (`2.0.21`), `composeBom` (`2024.10.01`), `activityCompose` (`1.9.3`), and Compose Material 3 / UI / tooling library entries.
  - `build.gradle.kts` *(modified)* — Declare `alias(libs.plugins.kotlin.compose) apply false`.
  - `app/build.gradle.kts` *(modified)* — Apply `libs.plugins.kotlin.compose`, set `buildFeatures { compose = true }`, and add Compose BOM, `ui`, `ui-tooling-preview`, `material3`, `activity-compose`, and `debugImplementation` `ui-tooling`.
  - `app/src/main/AndroidManifest.xml` *(modified)* — Configure `@mipmap/ic_launcher`, `@mipmap/ic_launcher_round`, `@style/Theme.LatKwat`, and register `.settings.SettingsActivity` (`exported="true"`, `MAIN`/`LAUNCHER`, `android:windowSoftInputMode="adjustResize"`).
  - `app/src/main/res/xml/method.xml` *(modified)* — Add `android:settingsActivity="me.htetoowai.latkwat.settings.SettingsActivity"` on `<input-method>`.
  - `app/src/main/res/values/strings.xml` *(modified)* — Add Settings title, subtitle (`"English & Burmese Unicode"`), setup guide labels/CTA copy, section titles, typing style titles/subtitles, switch titles/subtitles, theme option labels, and test box hint/clear content descriptions.
  - `app/src/main/res/values/themes.xml` *(new)* & `app/src/main/res/values-night/themes.xml` *(new)* — Minimal platform `Theme.LatKwat` (parent `android:Theme.Material.Light.NoActionBar` / `android:Theme.Material.NoActionBar`) with matching window background (`#ECEFF4` / `#1C1F24`) for zero-flash cold launch without AppCompat.
  - `app/src/main/res/drawable/ic_launcher_background.xml` *(new)*, `app/src/main/res/drawable/ic_launcher_foreground.xml` *(new)*, `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` *(new)*, `app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml` *(new)* — Clean vector adaptive launcher icon (flat slate `#1C1F24` background with minimalist stylized keycap / Myanmar `က` or keyboard grid foreground).
- **Settings Package (`app/src/main/kotlin/me/htetoowai/latkwat/settings/`):**
  - `ImeStatusChecker.kt` *(new)* — `ImeStatus(val isEnabled: Boolean, val isSelected: Boolean)` and `ImeStatusChecker` with Android query entry (`check(context)`) plus pure internal helpers (`isServiceEnabled(...)`, `isServiceSelected(...)`) for deterministic JUnit testing.
  - `SettingsStateController.kt` *(new)* — `SettingsUiState` snapshot data class and `SettingsStateController(preferences: ImePreferences)` exposing Compose-observable state / snapshot reads, typed setters for all 6 user-facing preferences, bidirectional `ImePreferences.registerListener` sync, and `dispose()` cleanup.
  - `LatKwatSettingsTheme.kt` *(new)* — Maps `KeyboardTheme.Dark` and `KeyboardTheme.Light` into flat Material 3 `ColorScheme`s, resolves `ThemeMode` against `isSystemInDarkTheme()`, and exposes `resolveDarkTheme(themeMode, isSystemDark)`.
  - `SettingsScreen.kt` *(new)* — Stateless Compose screen (`SettingsScreen(uiState, imeStatus, callbacks...)`) with `TopAppBar`, scrollable preference sections (`SetupStatusCard`, `BurmeseSection`, `KeyboardFeedbackSection`, `AppearanceSection`), and sticky bottom `TestInputBar` with `imePadding()`.
  - `SettingsActivity.kt` *(new)* — `ComponentActivity` hosting `LatKwatSettingsTheme` + `SettingsScreen`, wiring `enableEdgeToEdge` (updated on theme change), `ImeStatusChecker` refreshes (`onResume`, `onWindowFocusChanged(true)`, and `DEFAULT_INPUT_METHOD` `ContentObserver` in `onStart`/`onStop`), `ACTION_INPUT_METHOD_SETTINGS` intent (with `ActivityNotFoundException` guard), `showInputMethodPicker()`, and `SettingsStateController.dispose()` in `onDestroy()`.
- **Live IME Hardening (`app/src/main/kotlin/me/htetoowai/latkwat/ime/`):**
  - `LatKwatImeService.kt` *(modified)* — Update preference sync so `applyPreferenceFlags()` also syncs `numberBarVisible = preferences.numberBarVisible`, and `preferenceListener(key)` finishes active composing text + calls `activeEngine.onCursorMoved()` whenever `KEY_BURMESE_TYPING_STYLE` or `KEY_DOUBLE_TAP_ENABLED` changes (via a small testable helper / `PreferenceSyncPolicy`).
- **Unit Tests (`app/src/test/kotlin/me/htetoowai/latkwat/`):**
  - `settings/ImeStatusCheckerTest.kt` *(new)* — Tests short vs full component name flattening, enabled-list matching, null/empty/other IMEs.
  - `settings/SettingsStateControllerTest.kt` *(new)* — Tests initial load, every setter write, bidirectional external preference updates (e.g., Row 0 Number Bar toggle), and `dispose()` unregistration using a `FakeImePreferences`.
  - `ime/LatKwatMultiScriptTest.kt` *(modified)* — Add tests for live preference sync state reduction (including `numberBarVisible` sync and `shouldResetComposingOnPrefChange(key)` for typing style & double-tap keys).

### Data Model / State Shape
- **`ImeStatus`** (`settings/ImeStatusChecker.kt`):
  - `isEnabled: Boolean`
  - `isSelected: Boolean`
  - Derived `val isReady: Boolean get() = isEnabled && isSelected`
- **`SettingsUiState`** (`settings/SettingsStateController.kt`):
  - `burmeseTypingStyle: BurmeseTypingStyle = BurmeseTypingStyle.BAGAN`
  - `doubleTapEnabled: Boolean = true`
  - `numberBarVisible: Boolean = false`
  - `hapticEnabled: Boolean = true`
  - `soundEnabled: Boolean = false`
  - `themeMode: ThemeMode = ThemeMode.SYSTEM`
- **`ImePreferences`** (`SharedPreferences` file `"latkwat_prefs"`, unchanged schema — all 7 keys already present):

| Key | Type | Default | Reader / Writer | Notes |
|---|---|---|---|---|
| `pref_burmese_typing_style` | `String` (`BurmeseTypingStyle.name`) | `"BAGAN"` | `SettingsStateController` + `LatKwatImeService` | `BAGAN`, `THIN_BONE_GYI`, `UNICODE` |
| `pref_double_tap_enabled` | `Boolean` | `true` | `SettingsStateController` + `LatKwatImeService` | Controls `700 ms` double-tap shortcuts |
| `pref_number_bar_visible` | `Boolean` | `false` | `SettingsStateController` ↔ `LatKwatImeService` | Bidirectional sync with Row 0 Col 4 |
| `pref_haptic_enabled` | `Boolean` | `true` | `SettingsStateController` + `LatKwatImeService` | Key-press haptic feedback |
| `pref_sound_enabled` | `Boolean` | `false` | `SettingsStateController` + `LatKwatImeService` | Key-press click sound |
| `pref_theme_mode` | `String` (`ThemeMode.name`) | `"SYSTEM"` | `SettingsStateController` + `LatKwatImeService` | `SYSTEM`, `DARK`, `LIGHT` |
| `pref_active_engine_id` | `String` | `"en"` | `LatKwatImeService` only | Internal active engine (`"en"` / `"my"`) |

- **`SettingsStateController` Contract:**
  - Constructor: `SettingsStateController(private val preferences: ImePreferences)`
  - State access: exposes `uiState: SettingsUiState` (backed by Compose `mutableStateOf` / snapshot state) and `currentState(): SettingsUiState`
  - Typed setters: `setBurmeseTypingStyle(style)`, `setDoubleTapEnabled(enabled)`, `setNumberBarVisible(visible)`, `setHapticEnabled(enabled)`, `setSoundEnabled(enabled)`, `setThemeMode(mode)`
  - Lifecycle: registers an `ImePreferences` listener on init to re-read `SettingsUiState` on external writes and removes it in `dispose()`

### Interface Surface (Settings UI, Live Sync & Entry Points)
- **Entry Points:** App Launcher (`MAIN`/`LAUNCHER` → `SettingsActivity`) and Android System Input Method Settings (`method.xml` `android:settingsActivity="me.htetoowai.latkwat.settings.SettingsActivity"`).
- **Screen Layout (`Scaffold` with `contentWindowInsets = WindowInsets.safeDrawing`):**
  - **TopBar:** `"LatKwat"` title + `@string/settings_subtitle` (`"English & Burmese Unicode"`).
  - **1. `SetupStatusCard`:**
    - *State A (`!isEnabled`):* Expanded card highlighting Step 1 (`Enable LatKwat` primary button → `Settings.ACTION_INPUT_METHOD_SETTINGS`) and Step 2 (`Select LatKwat` disabled/muted until enabled).
    - *State B (`isEnabled && !isSelected`):* Expanded card showing Step 1 checked (`Enabled`) and Step 2 highlighted (`Select LatKwat` primary button → `InputMethodManager.showInputMethodPicker()`).
    - *State C (`isEnabled && isSelected`):* Compact single-row status card (`"LatKwat is active"` with checkmark + subtle `Switch` text button calling `showInputMethodPicker()`).
  - **2. `BurmeseSection`:**
    - **Typing Style** radio list (3 full-row clickable items):
      - `Bagan Style` — `"Type ေ and ြ before the consonant (default)"`
      - `Thin Bone Gyi` — `"Type ေ before the consonant; ြ after"`
      - `Standard Unicode` — `"Type strictly in phonetic Unicode order"`
    - **Double-Tap Shortcuts** switch row — `"Tap a Burmese key twice within 700 ms for its alternate character. Long-press popups stay enabled."`
  - **3. `KeyboardFeedbackSection`:**
    - **Show Number Bar** switch row — `"Display 1–0 / ၁–၀ strip above the top row (also toggleable on the keyboard)"`
    - **Haptic Feedback** switch row — `"Vibrate lightly on key press"`
    - **Key-Press Sound** switch row — `"Play system click sound on key press"`
  - **4. `AppearanceSection`:**
    - **Theme** 3-way `SingleChoiceSegmentedButtonRow` (`System` | `Dark` | `Light`).
  - **Sticky Bottom Bar (`TestInputBar`):**
    - Pinned at `Scaffold.bottomBar` with `Modifier.imePadding().navigationBarsPadding()`, top hairline divider (`outlineVariant`), flat surface fill matching `KeyboardTheme` (`#24282F` dark / `#DCE1E9` light), containing a 1–3 line `OutlinedTextField` (placeholder `"Try typing English or မြန်မာ here…"`), and a trailing Clear (`×`) button visible when text is non-empty.
- **Flat Color Mapping (`LatKwatSettingsTheme`):**
  - **Dark (`KeyboardTheme.Dark`):** `background = #1C1F24`, `surface = #1C1F24`, `surfaceContainer = #24282F`, `surfaceVariant = #2E333B`, `primary = #5E81AC`, `onPrimary = #F5F7FA`, `onBackground/onSurface = #F5F7FA`, `onSurfaceVariant = #9AA2AE`, `outline = #454C57`, `outlineVariant = #363C46`.
  - **Light (`KeyboardTheme.Light`):** `background = #ECEFF4`, `surface = #ECEFF4`, `surfaceContainer = #FFFFFF`, `surfaceVariant = #DCE1E9`, `primary = #3B5B84`, `onPrimary = #FFFFFF`, `onBackground/onSurface = #1E232A`, `onSurfaceVariant = #6B7280`, `outline = #C8D0DC`, `outlineVariant = #D8DEE9`.

### Value Sourcing & Key Invariants
- **`ImeStatus.isEnabled`:** Sourced from `InputMethodManager.enabledInputMethodList` matching `packageName == context.packageName && serviceName == LatKwatImeService::class.java.name` (API 26+ safe).
- **`ImeStatus.isSelected`:** Sourced on API 34+ from `InputMethodManager.currentInputMethodInfo` (falling back to `Settings.Secure.DEFAULT_INPUT_METHOD` if null), and on API 26–33 from `Settings.Secure.DEFAULT_INPUT_METHOD` compared via `ComponentName.unflattenFromString(...)` against `ComponentName(context, LatKwatImeService::class.java)`.
- **Preference value sourcing & bidirectional sync:** Every displayed setting value is sourced exclusively from `ImePreferences` (`latkwat_prefs`) via `SettingsStateController`; external writes (e.g., Row 0 Number Bar toggle in `LatKwatImeService`) immediately propagate to `SettingsScreen` via `registerListener`.
- **Live IME sync invariant:** `SettingsActivity` and `LatKwatImeService` share the default app process and `applicationContext.getSharedPreferences("latkwat_prefs", MODE_PRIVATE)`, so every `apply()` in `SettingsActivity` synchronously dispatches `preferenceListener` in `LatKwatImeService` on the main thread; `applyPreferenceFlags()` updates `numberBarVisible`, `burmeseTypingStyle`, `doubleTapEnabled`, `hapticEnabled`, and `soundEnabled`; `renderKeyboard()` recomputes `KeyboardTheme.fromConfiguration(resources.configuration, preferences.themeMode)` and calls `KeyboardView.updateState(...)` (triggering `requestLayout()` on `numberBarVisible` changes and `invalidate()` on theme changes).
- **Mid-word style/double-tap invariant:** When `KEY_BURMESE_TYPING_STYLE` or `KEY_DOUBLE_TAP_ENABLED` fires in `LatKwatImeService.preferenceListener`, finish active composing (`currentInputConnection?.finishComposingText()`, `actionExecutor.resetComposingMirror()`) and call `registry.activeEngine(keyboardState.activeEngineId).onCursorMoved()` before updating `keyboardState`.
- **Focus preservation invariant:** Interactive settings controls (Switches, Radio rows, SegmentedButtons) do not request text focus or dismiss the IME, keeping the sticky bottom `TestInputBar` and open keyboard active while toggling settings.
- **Header subtitle invariant:** Sourced statically from `@string/settings_subtitle` (`"English & Burmese Unicode"`), avoiding unnecessary `BuildConfig` generation.

### Security, Validation & Edge Cases
- **No extra permissions:** `enabledInputMethodList`, `DEFAULT_INPUT_METHOD`, `showInputMethodPicker()`, and `ACTION_INPUT_METHOD_SETTINGS` require zero runtime or manifest permissions on API 26–35.
- **Intent safety:** Guard `startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))` against `ActivityNotFoundException` (falling back to `Settings.ACTION_SETTINGS` or safe no-op without crash).
- **Lifecycle & memory hygiene:** Register `DEFAULT_INPUT_METHOD` `ContentObserver` in `onStart()` and unregister in `onStop()`; unregister `SettingsStateController`'s `ImePreferences` listener in `onDestroy()`.
- **IME Picker dialog refresh:** Because `showInputMethodPicker()` shows a system dialog rather than launching an Activity, `SettingsActivity` refreshes `ImeStatus` in `onWindowFocusChanged(hasFocus = true)` in addition to `onResume()` and the `ContentObserver`.
- **Invalid/corrupted preference strings:** `ThemeMode.fromStored` and `BurmeseTypingStyle.fromStored` safely fall back to `SYSTEM` and `BAGAN`.
- **System bar legibility:** `SettingsActivity` updates `enableEdgeToEdge(statusBarStyle, navigationBarStyle)` whenever the resolved dark/light theme changes so status and navigation icons remain legible under forced Dark or forced Light modes.

## Build Plan
- [x] 1. Enable Jetpack Compose Material 3 in Gradle (`gradle/libs.versions.toml`, `build.gradle.kts`, `app/build.gradle.kts`), add adaptive launcher icon + platform no-action-bar themes (`values/themes.xml`, `values-night/themes.xml`), declare `SettingsActivity` in `AndroidManifest.xml`, and wire `android:settingsActivity` in `method.xml` *(satisfies AC-1)*
- [x] 2. Implement `ImeStatusChecker` (API 26–35 enable/select checks + pure helpers), `SettingsStateController` (bidirectional `ImePreferences` state bridge), and harden `LatKwatImeService` live preference sync (`numberBarVisible` in `applyPreferenceFlags()` + composing/multi-tap reset on Burmese style/double-tap changes) *(satisfies AC-2, AC-3, AC-5)*
- [x] 3. Build the Tracer Bullet `SettingsActivity` + `LatKwatSettingsTheme` (flat `KeyboardTheme`-matched Material 3 palettes + edge-to-edge bar contrast) rendering the sticky bottom `TestInputBar` (`imePadding()`) and live Theme selector end-to-end *(satisfies AC-4, AC-5)*
- [x] 4. Complete `SettingsScreen` with the auto-refreshing 2-step `SetupStatusCard` (`onResume`, `onWindowFocusChanged`, `ContentObserver`), Burmese Typing Style selector, Double-Tap Shortcuts switch, Show Number Bar switch, Haptic Feedback switch, Key-Press Sound switch, and `strings.xml` copy *(satisfies AC-2, AC-3, AC-5)*
- [x] 5. Add JUnit 4 unit tests (`ImeStatusCheckerTest`, `SettingsStateControllerTest`, and live preference sync tests in `LatKwatMultiScriptTest`) and run `./gradlew test assembleDebug` *(satisfies AC-6)*

## Implementation Notes
- `ImeStatusChecker.parseComponentName` uses pure-Kotlin string parsing instead of `ComponentName.unflattenFromString` so JVM JUnit 4 unit tests under `unitTests.isReturnDefaultValues = true` behave identically to runtime Android.

## Verification Checklist

### Build & Static Checks
- [x] `./gradlew test assembleDebug` exits 0 with zero errors or test failures.
- [x] `grep -rn "import android\." core-ime/src engine-en/src engine-my/src` produces zero matches and `:core-ime`, `:engine-en`, `:engine-my` remain untouched.

### System Integration & Wiring
- [x] `SettingsActivity` is registered as `MAIN`/`LAUNCHER` in `AndroidManifest.xml` and linked via `android:settingsActivity="me.htetoowai.latkwat.settings.SettingsActivity"` in `app/src/main/res/xml/method.xml`.
- [x] Adaptive launcher icon and platform `Theme.LatKwat` light/night themes resolve cleanly without AppCompat dependencies.
- [x] `SettingsStateController` registers/disposes its `ImePreferences` listener cleanly, `DEFAULT_INPUT_METHOD` `ContentObserver` registers in `onStart()` and unregisters in `onStop()`, and `onWindowFocusChanged(true)` refreshes `ImeStatus` with zero orphaned files or dead handlers.

### Functional & Acceptance Checks
- [x] **AC-1:** Installing the debug APK shows the LatKwat adaptive launcher icon, tapping it opens `SettingsActivity`, and tapping LatKwat's settings action inside Android System Keyboard Settings opens `SettingsActivity`.
- [x] **AC-2:** On a fresh install, `SetupStatusCard` guides through Step 1 (Enable LatKwat → Android Input Method Settings) and Step 2 (Select LatKwat → IME picker), refreshes automatically upon returning or dismissing the picker dialog, and collapses to the compact active status row once both succeed.
- [x] **AC-3:** Selecting Bagan Style / Thin Bone Gyi / Standard Unicode and toggling Double-Tap Shortcuts, Show Number Bar, Haptic Feedback, Key-Press Sound, and Theme updates `ImePreferences` immediately and reflects external Row 0 Number Bar toggles in real time.
- [x] **AC-4:** Switching Theme (`System` / `Dark` / `Light`) updates both `SettingsActivity` (matching `KeyboardTheme` flat palette + edge-to-edge system bar icon contrast) and the open `KeyboardView` immediately.
- [x] **AC-5:** Typing in the sticky bottom `TestInputBar` while toggling Typing Style, Double-Tap, Number Bar, Haptics, Sound, and Theme applies every change live to the open keyboard (including mid-word composing finish/multi-tap reset and Number Bar height resize) without dismissing the IME, and all settings persist across app/IME restarts.
- [x] **AC-6:** `ImeStatusCheckerTest`, `SettingsStateControllerTest`, and `LatKwatMultiScriptTest` pass in JUnit 4 covering component matching, bidirectional preference sync, and live IME preference reset rules.
