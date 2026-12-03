# 01. Core IME Shell, Canvas KeyboardView & English Engine

- **Date:** 2026-12-03
- **Phase:** 01 — Core IME Shell, Canvas KeyboardView & English Engine
- **Project Mode:** Prototype / MVP
- **Build Approach:** Tracer Bullet
- **Status:** Verified
- **Stack & Libraries:** Kotlin `2.0.21`, AGP `8.5.2`, Gradle `8.7` (version catalog `gradle/libs.versions.toml`), Android `minSdk 26` / `targetSdk 35` / `compileSdk 35`, package `me.htetoowai.latkwat`, 3-module split (`:app`, `:core-ime`, `:engine-en`), `androidx.core:core-ktx`, `SharedPreferences` behind `ImePreferences`, JUnit 4 (`junit:junit:4.13.2`) *(no Jetpack Compose in Phase 01; Settings UI lands in Phase 03)*

## Summary
Phase 01 scaffolds the 3-module Gradle Android project and proves LatKwat's pluggable IME pipeline end-to-end as a Tracer Bullet. It defines the pure-Kotlin, zero-Android-dependency `InputEngine` contract and layout/state models in `:core-ime` (ready for Phase 02 `:engine-my` and future scripts/JSON packs), implements the complete English QWERTY and symbol engines in `:engine-en` per [docs/bagan-spec.md](../../bagan-spec.md), and wires them to `LatKwatImeService` and a single-surface Canvas `KeyboardView` supporting multi-touch rollover, preview/long-press popups, Shift/Caps Lock, repeatable Backspace, collapsible `1–0` Number Bar, and flat dark/light theming.

## Rationale & Trade-Offs
- **Chosen direction:** 3-module split (`:app`, `:core-ime`, `:engine-en`), immutable JSON-ready Kotlin layout data classes, single-surface Canvas `KeyboardView` with integrated collapsible top Number Bar, and `SharedPreferences` behind `ImePreferences` for zero-flicker synchronous IME startup.
- **Runner-up considered:** Single `:app` module with packages (rejected because it does not compiler-enforce zero Android imports in engines); 4-module split with `:keyboard-ui` (unnecessary Gradle overhead for MVP); Jetpack DataStore (adds async startup complexity and extra dependencies before the Settings UI exists).
- **Trade-off accepted:** No launcher/Settings Activity in Phase 01 (APK installs and activates via Android System Settings → Languages & Input; Compose Settings app arrives in Phase 03); Row 0 Cols 0–3 remain empty space to preserve exact Bagan right-half muscle memory (`Cols 5–9`) for both English and Phase 02 Burmese.

## Requirements & Acceptance Criteria
- **AC-1 (Pluggable Pure-Kotlin Core):** `:core-ime` and `:engine-en` compile as pure JVM Kotlin modules with zero `android.*` imports; `InputEngine` supports layouts, key/backspace events, composing vs non-composing buffer context, double-tap codes, and optional candidates.
- **AC-2 (English QWERTY & Clean MVP Row 0):** QWERTY layout matches [docs/bagan-spec.md](../../bagan-spec.md) §2.1 (Row 0 = `40%` left blank gap + `10%` Number Bar toggle `-82` + Cols 5–9 `? / !`, `@ / &`, `' / "`, `( / #`, `) / %`; Row 2 `5%` stagger; Row 3 `15%` Shift + `7×10%` + `15%` Backspace; Non-ASR Row 4 with `50%` Spacebar) with all long-press popup arrays and keycap hints.
- **AC-3 (Shift & Symbol Layer State Machines):** Shift cycles `OFF → SHIFTED` (one-shot auto-reset on character input) and double-tap (`400 ms`) or long-press (`-14`) toggles `CAPS_LOCK`; Shift+Backspace (`-7`) deletes the previous word; `#12` (`-2`) cycles `#12 → {}_ → 123 → #12`; `...` (`-6`) toggles `#12 ↔ {}_` (and `123 → #12`); Globe (`-99`), Space (`32`), and Enter (`10`) in symbol layers return to Alphabet.
- **AC-4 (Editor-Mode Variants & Non-Composing Fallback):** `EditorContextMapper` maps Android `EditorInfo` to `STANDARD`, `URL`, `EMAIL`, `NUMBER`, and `PASSWORD_OR_RAW`; URL and Email bottom rows render the exact `bagan-spec.md` §1.4 non-ASR keys (`.com` with `.net/.org/.gov/.edu` popup); Enter key icon/action reflects `imeOptions`; non-composing fields (password, URI, email, `TYPE_TEXT_FLAG_NO_SUGGESTIONS`) commit directly with zero composing spans.
- **AC-5 (Canvas `KeyboardView` Interactions):** Multi-touch rollover commits the first character key on second pointer down; character taps show a floating preview popup; `400 ms` hold opens a clamped horizontal slide-to-select popup strip; `400 ms` hold on Backspace or `{}_` arrow keys repeats every `50 ms`; Globe long-press (`-3`) hides the keyboard; Enter long-press (`-100`) opens the Android IME picker.
- **AC-6 (Toggleable Top Number Bar):** Tapping Row 0 Col 4 (`-82`) toggles a collapsible `0dp ↔ 36dp` top strip showing `1 2 3 4 5 6 7 8 9 0` (`10 × 10%`), defaulting to `OFF` and persisted via `ImePreferences`.
- **AC-7 (Flat Dark/Light Theme & Feedback Hooks):** `KeyboardView` renders crisp vector Canvas icons and flat dark/light palettes following Android system `uiMode`, reading theme/haptics/sound flags from `ImePreferences` (`SharedPreferences`).

## Technical Design

### Files & Module Layout
- **Root build & wrapper:**
  - `settings.gradle.kts` — Configures pluginManagement/dependencyResolutionManagement and includes `:app`, `:core-ime`, `:engine-en`.
  - `build.gradle.kts` — Top-level plugin declarations (`android.application`, `kotlin.android`, `kotlin.jvm` applied false).
  - `gradle.properties` — AndroidX, non-transitive R classes, Kotlin code style, JVM args.
  - `gradle/libs.versions.toml` — Centralizes Kotlin `2.0.21`, AGP `8.5.2`, `androidx.core:core-ktx`, and `junit:junit:4.13.2`.
  - `gradle/wrapper/gradle-wrapper.properties`, `gradlew`, `gradlew.bat` — Pins Gradle `8.7` using local wrapper distribution.
- **`:core-ime` (`core-ime/build.gradle.kts`, package `me.htetoowai.latkwat.core`, pure JVM Kotlin):**
  - `KeyCodes.kt` — Canonical keycode constants matching `docs/bagan-spec.md` (`SHIFT=-1`, `SYMBOLS=-2`, `CANCEL=-3`, `DELETE=-5`, `ALT_SYMBOLS=-6`, `DELETE_WORD=-7`, `DOMAIN=-9`, `ENTER=10`, `SHIFT_LOCK=-14`, `ARROW_LEFT=-20`, `ARROW_RIGHT=-21`, `ARROW_UP=-22`, `ARROW_DOWN=-23`, `SPACE=32`, `NUM_BAR_EN=-82`, `NUM_BAR_MY=-83`, `GLOBE=-99`, `SETTINGS=-100`, `TAB=9`, `ESC=27`).
  - `LayoutModels.kt` — `KeyType`, `PopupItem`, `KeySpec`, `KeyRow`, `KeyboardLayout` immutable layout models.
  - `KeyboardState.kt` — `ShiftState`, `KeyboardLayer`, `KeyboardState`.
  - `EditorContext.kt` — `FieldType`, `ImeAction`, `EditorContext`.
  - `InputAction.kt` — `LogicalKeyCode` and sealed `InputAction` (`CommitText`, `SetComposingText`, `FinishComposingText`, `DeleteSurroundingText`, `SendKeyEvent`, `PerformEditorAction`, `SwitchEngine`, `HideKeyboard`, `ShowImePicker`, `ToggleNumberBar`, `NoOp`).
  - `InputEngine.kt` — `InputBufferContext`, `EngineKeyEvent`, `EngineResult`, and `InputEngine` interface.
  - `EngineRegistry.kt` — Ordered engine lookup (`activeEngine(id)`, `get(id)`, `nextEngineId(currentId)`, `all()`).
  - `core-ime/src/test/kotlin/me/htetoowai/latkwat/core/EngineRegistryTest.kt` — Unit tests for registry lookup, fallback, and cycling.
- **`:engine-en` (`engine-en/build.gradle.kts`, package `me.htetoowai.latkwat.engine.en`, pure JVM Kotlin):**
  - `EnglishKeymaps.kt` — Immutable definitions for QWERTY Rows 0–3, non-ASR Standard/URL/Email bottom rows, `1–0` number bar digits, `#12` Main Symbols, `{}_` Alt Symbols, and `123` Numpad Symbols per `docs/bagan-spec.md` §2.1 & §2.3.
  - `EnglishEngine.kt` — `InputEngine` implementation handling Shift/Caps Lock, Shift+Backspace word delete, `#12 → {}_ → 123` cycling, `...` toggle, auto-return on Space/Enter/Globe, character/popup text emission, and non-composing direct commits.
  - `engine-en/src/test/kotlin/me/htetoowai/latkwat/engine/en/EnglishKeymapsTest.kt` — Validates row width/gap sums, keycodes, popup arrays, and URL/Email variants.
  - `engine-en/src/test/kotlin/me/htetoowai/latkwat/engine/en/EnglishEngineTest.kt` — Unit tests for Shift transitions, Caps Lock, word delete, symbol cycling, auto-return, and composing/non-composing paths.
- **`:app` (`app/build.gradle.kts`, package `me.htetoowai.latkwat`, Android app):**
  - `app/src/main/AndroidManifest.xml` — Declares `LatKwatImeService` with `android.permission.BIND_INPUT_METHOD`, `android.view.InputMethod` intent filter, and `@xml/method` metadata.
  - `app/src/main/res/xml/method.xml` — `<input-method>` with `en_US` subtype (`settingsActivity` omitted until Phase 03).
  - `app/src/main/res/values/strings.xml` — App & IME display name `LatKwat`, subtype label `English (LatKwat)`.
  - `ime/EditorContextMapper.kt` — Pure mapping helper `EditorInfo → EditorContext` plus `getCursorCapsMode` auto-caps evaluation.
  - `ime/ImeActionExecutor.kt` — Executes `List<InputAction>` on `InputConnection` inside `beginBatchEdit()/endBatchEdit()`, tracks composing buffer mirror, handles `PerformEditorAction`, `SendKeyEvent` mapping, and word-delete boundary.
  - `ime/LatKwatImeService.kt` — `InputMethodService` lifecycle (`onCreateInputView`, `onStartInputView`, `onUpdateSelection`, `onFinishInputView`, `onConfigurationChanged`), engine dispatch, and `ImePreferences` synchronization.
  - `prefs/ImePreferences.kt` — `ThemeMode` (`SYSTEM`, `DARK`, `LIGHT`), `ImePreferences` interface, and `SharedPreferencesImePreferences` implementation with listener registration for Phase 03.
  - `ui/KeyboardTheme.kt` — Flat Dark and Flat Light color/dimension tokens grounded in reference screenshots + `fromConfiguration(Configuration, ThemeMode)`.
  - `ui/KeyIconPainter.kt` — Vector Canvas path/shape drawing for Globe, 3-state Shift, Backspace, Enter/Search/Go/Send/Done/Next, and 3×4 Number Bar grid icon.
  - `ui/PopupOverlayController.kt` — Non-focusable `PopupWindow` for enlarged character preview and clamped horizontal slide-to-select long-press popup strip.
  - `ui/KeyboardView.kt` — Single-surface Canvas `View` handling measurement (collapsible `0dp/36dp` Number Bar + `48dp` rows), keycap/label/hint/icon drawing, multi-touch rollover pointer map, `400 ms` long-press timer, `400 ms / 50 ms` repeat timer, `400 ms` Shift double-tap detector, and haptic/sound triggers.
  - `app/src/test/kotlin/me/htetoowai/latkwat/ime/EditorContextMapperTest.kt` — Unit tests for Standard, URL, Email, Password, No-Suggestions, and IME action mappings.

### Data Model / State Shape
- **`PopupItem`** (`:core-ime`): `code: Int` (0 when text-only), `label: String`, `outputText: String? = null` (e.g., `.net`, `.org`, `.gov`, `.edu`).
- **`KeySpec`** (`:core-ime`):
  - `code: Int` (`0` for non-interactive/macro-only or `KeyCodes.*` / Unicode codepoint)
  - `doubleTapCode: Int? = null` *(used by Phase 02 `engine-my`)*
  - `shiftedCode: Int? = null`
  - `label: String = ""`
  - `shiftedLabel: String? = null`
  - `hintLabel: String? = null`
  - `outputText: String? = null` *(multi-char commit such as `.com`)*
  - `popupItems: List<PopupItem> = emptyList()`
  - `longPressCode: Int? = null` *(e.g., Globe `-3`, Enter `-100`, Shift `-14`)*
  - `widthWeight: Float = 10f`
  - `leftGapWeight: Float = 0f` *(e.g., Row 2 `5f` inset; Row 0 `40f` blank left gap)*
  - `keyType: KeyType = KeyType.CHARACTER` (`CHARACTER`, `MODIFIER`, `SPACE`, `ENTER`, `BACKSPACE`, `ACTION`)
  - `repeatable: Boolean = false`
  - `sticky: Boolean = false`
- **`KeyRow` & `KeyboardLayout`** (`:core-ime`): `KeyRow(keys: List<KeySpec>, trailingGapWeight: Float = 0f)` and `KeyboardLayout(rows: List<KeyRow>, numberBarDigits: List<KeySpec>, spaceLabel: String, symbolsToggleLabel: String)`.
- **`KeyboardState`** (`:core-ime`):
  - `activeEngineId: String` (`"en"` in Phase 01)
  - `layer: KeyboardLayer` (`ALPHABET`, `SYMBOLS_MAIN`, `SYMBOLS_ALT`, `SYMBOLS_NUMPAD`)
  - `shiftState: ShiftState` (`OFF`, `SHIFTED`, `CAPS_LOCK`)
  - `numberBarVisible: Boolean = false`
- **`EditorContext`** (`:core-ime`):
  - `fieldType: FieldType` (`STANDARD`, `URL`, `EMAIL`, `NUMBER`, `PASSWORD_OR_RAW`)
  - `supportsComposing: Boolean`
  - `imeAction: ImeAction` (`ENTER`, `DONE`, `GO`, `SEARCH`, `SEND`, `NEXT`, `PREVIOUS`, `NONE`)
  - `autoCapsMode: Boolean`
- **`InputBufferContext`, `EngineKeyEvent`, `EngineResult`** (`:core-ime`):
  - `InputBufferContext(composingText: String, textBeforeCursor: String)`
  - `EngineKeyEvent(code: Int, outputText: String? = null, isShifted: Boolean = false, isLongPressSelection: Boolean = false)`
  - `EngineResult(actions: List<InputAction>, nextState: KeyboardState, candidates: List<String> = emptyList())`
- **`InputAction`** (`:core-ime`, sealed interface):
  - `CommitText(val text: String)`
  - `SetComposingText(val text: String, val cursorPosition: Int = 1)`
  - `FinishComposingText`
  - `DeleteSurroundingText(val beforeLength: Int, val afterLength: Int = 0)`
  - `SendKeyEvent(val logicalKey: LogicalKeyCode)` (`DEL`, `ENTER`, `TAB`, `ESCAPE`, `DPAD_LEFT`, `DPAD_RIGHT`, `DPAD_UP`, `DPAD_DOWN`)
  - `PerformEditorAction(val action: ImeAction)`
  - `SwitchEngine(val targetEngineId: String? = null)`
  - `HideKeyboard`
  - `ShowImePicker`
  - `ToggleNumberBar(val visible: Boolean)`
  - `NoOp`
- **`ImePreferences`** (`:app`, backed by `SharedPreferences` file `"latkwat_prefs"`):
  - `pref_theme_mode`: `String` (`"SYSTEM"` default, `"DARK"`, `"LIGHT"`)
  - `pref_number_bar_visible`: `Boolean` (`false` default)
  - `pref_haptic_enabled`: `Boolean` (`true` default)
  - `pref_sound_enabled`: `Boolean` (`false` default)
  - `pref_active_engine_id`: `String` (`"en"` default)

### Interface Surface (IME Service, Engine Contract & Canvas UI)

#### `InputEngine` Contract (`:core-ime`)
| Member | Signature / Contract | Notes |
|---|---|---|
| `id` / `displayName` | `val id: String`, `val displayName: String` | `"en"` / `"English"` |
| `numberBarDigits` | `val numberBarDigits: List<KeySpec>` | `1..9, 0` (`10%` each) |
| `getLayout` | `fun getLayout(state: KeyboardState, editor: EditorContext): KeyboardLayout` | Resolves Alphabet vs `#12`/`{}_`/`123` and Standard/URL/Email bottom row |
| `onKey` | `fun onKey(event: EngineKeyEvent, state: KeyboardState, editor: EditorContext, buffer: InputBufferContext): EngineResult` | Pure state + action emission; no side effects |
| `onBackspace` | `fun onBackspace(isMultiTapReplace: Boolean, state: KeyboardState, editor: EditorContext, buffer: InputBufferContext): EngineResult` | Handles normal BS and Shift+BS word delete (`-7`) |
| `onReset` | `fun onReset(state: KeyboardState, editor: EditorContext): KeyboardState` | Applies `editor.autoCapsMode` and resets transient composing state |

#### `KeyboardView` Callbacks & Touch States (`:app`)
- **Callbacks to `LatKwatImeService`:** `onKeyTap(key: KeySpec, fromPopup: PopupItem? = null)`, `onLongPressAction(code: Int)`, `onShiftDoubleTap()`, `onBackspaceRepeat(isShifted: Boolean)`.
- **Touch Interaction States:**
  1. `IDLE` — No active pointers; preview and popup strip hidden.
  2. `PRESSED_PREVIEW` — Pointer down on key; draws pressed highlight + shows non-focusable `PopupWindow` preview above key (suppressed for Space, Shift, Backspace, Enter, Globe).
  3. `MULTI_TOUCH_ROLLOVER` — Second pointer `ACTION_POINTER_DOWN` while first pointer is on a character key immediately commits the first pointer's key, clears its preview, and begins tracking the new pointer independently.
  4. `LONG_PRESS_POPUP_DRAG` — After `400 ms` hold on a key with `popupItems`, replaces preview with horizontal popup strip; `ACTION_MOVE` highlights hovered item; `ACTION_UP` commits highlighted `PopupItem`.
  5. `REPEATABLE_HOLD` — After `400 ms` hold on `repeatable == true` key (`Backspace`, `{}_` arrow keys), fires repeat callback every `50 ms` until `ACTION_UP`/`ACTION_CANCEL`.

#### Flat Theme Palettes (`KeyboardTheme`, grounded in reference screenshots)
| Token | Flat Dark (`ThemeMode.DARK`) | Flat Light (`ThemeMode.LIGHT`) |
|---|---|---|
| `background` | `#1C1F24` | `#ECEFF4` |
| `keyFill` | `#2E333B` | `#FFFFFF` |
| `keyPressedFill` | `#454C57` | `#D8DEE9` |
| `modifierKeyFill` | `#24282F` | `#DCE1E9` |
| `enterKeyFill` | `#3A404A` | `#C8D0DC` |
| `keyText` | `#F5F7FA` | `#1E232A` |
| `hintText` | `#9AA2AE` | `#6B7280` |
| `numberBarText` | `#E5E9F0` | `#2E3440` |
| `popupBackground` | `#363C46` | `#FFFFFF` |
| `popupHighlight` | `#4E5664` | `#D8DEE9` |
| `keyCornerRadiusDp` / `rowHeightDp` / `numberBarHeightDp` | `6dp` / `48dp` / `36dp` | `6dp` / `48dp` / `36dp` |

### Value Sourcing & Key Invariants
- **Row key geometry (`x, y, w, h`):** Sourced from `KeySpec.leftGapWeight` and `KeySpec.widthWeight` scaled against `KeyboardView.width`; invariant: standard rows sum to `100f` (`123` Row 1 sums to `80f` with `trailingGapWeight = 20f`).
- **Top Number Bar height:** Sourced from `KeyboardState.numberBarVisible` (persisted via `ImePreferences`, default `false`) → `36dp` when `true`, `0dp` when `false`; toggling triggers `requestLayout()`.
- **Active key label & output code:** Sourced from `KeySpec` + `KeyboardState.shiftState` (`shiftedCode`/`shiftedLabel` if non-null, else `Char.uppercaseChar()` for Latin letters when `SHIFTED` or `CAPS_LOCK`).
- **Spacebar label:** Sourced from `KeyboardLayout.spaceLabel` (`"English"` in `ALPHABET`, `"#12"` in `SYMBOLS_MAIN`, `"{}_"` in `SYMBOLS_ALT`).
- **`#12` Col 1 key label:** `"#12"` in `ALPHABET`, `"{}_"` in `SYMBOLS_MAIN`, `"123"` in `SYMBOLS_ALT`.
- **Enter key icon & action:** Sourced from `EditorContext.imeAction` (derived from `EditorInfo.imeOptions and EditorInfo.IME_MASK_ACTION` when `IME_FLAG_NO_ENTER_ACTION` is unset; otherwise `ImeAction.ENTER`).
- **Non-composing mode flag:** `EditorContext.supportsComposing = false` when `inputType and TYPE_MASK_CLASS` is `TYPE_NULL`, `TYPE_CLASS_NUMBER`, `TYPE_CLASS_PHONE`, or `TYPE_CLASS_DATETIME`; when `TYPE_TEXT_FLAG_NO_SUGGESTIONS` is set; or when text variation is `PASSWORD`, `VISIBLE_PASSWORD`, `WEB_PASSWORD`, `URI`, `EMAIL_ADDRESS`, or `WEB_EMAIL_ADDRESS`.
- **Shift auto-caps on focus:** `EditorContext.autoCapsMode` sourced from `InputConnection.getCursorCapsMode(editorInfo.inputType) != 0` only when `fieldType == FieldType.STANDARD` and `supportsComposing` is not disabled for password/URI/email.
- **Globe key tap in Phase 01:** When `layer != ALPHABET`, returns to `ALPHABET`; when `layer == ALPHABET` and `EngineRegistry.all().size == 1`, invokes `InputMethodService.switchToNextInputMethod(false)` (if another IME exists, otherwise no-op).
- **Theme resolution:** Sourced from `KeyboardTheme.fromConfiguration(resources.configuration, prefs.themeMode)` (Phase 01 defaults `themeMode = ThemeMode.SYSTEM`).

### Security, Validation & Edge Cases
- **Null `InputConnection` guard:** Every action in `ImeActionExecutor` safely no-ops if `currentInputConnection == null` (e.g., editor detaches mid-repeat or mid-popup).
- **External cursor jump (`onUpdateSelection`):** Resets composing mirror and cancels active repeat/long-press timers when selection moves outside expected IME edits.
- **Timer & `PopupWindow` lifecycle:** Cancel repeat/long-press runnables and dismiss `PopupOverlayController` on `ACTION_CANCEL`, `onFinishInputView`, and `onDetachedFromWindow` to prevent stuck Backspace loops or `WindowLeaked` crashes.
- **Popup strip clamping:** Clamp popup X inside `[viewPadding, viewWidth - popupWidth - viewPadding]` so edge keys (`q`, `p`, `.`) never clip off-screen.
- **No sensitive logging:** Never log keystrokes, composing buffers, or committed text (especially in password fields).

## Build Plan
- [x] 1. Scaffold 3-module Gradle project (`:core-ime`, `:engine-en`, `:app`), version catalog (`gradle/libs.versions.toml`), Gradle `8.7` wrapper, `AndroidManifest.xml`, `method.xml`, and `strings.xml` *(satisfies AC-1)*
- [x] 2. Implement `:core-ime` contracts (`InputEngine`, `EngineRegistry`, `KeyCodes`, `LayoutModels`, `KeyboardState`, `EditorContext`, `InputAction`) *(satisfies AC-1)*
- [x] 3. Wire minimal Tracer Bullet IME pipeline (basic `EnglishEngine` alphabet, `EditorContextMapper`, `ImeActionExecutor`, `LatKwatImeService`, basic Canvas `KeyboardView` single-tap commit) *(satisfies AC-1, AC-4)*
- [x] 4. Complete `:engine-en` keymaps and state machines (clean MVP Row 0, full QWERTY popups/hints, URL/Email non-ASR bottom rows, `#12 → {}_ → 123` cycling, `...` toggle, Shift/Caps Lock, Shift+BS word delete, non-composing handling) *(satisfies AC-2, AC-3, AC-4)*
- [x] 5. Build rich `KeyboardView` interactions (multi-touch rollover, `PopupOverlayController`, `400 ms / 50 ms` Backspace/arrow repeat, collapsible `1–0` Number Bar, `KeyIconPainter`, flat dark/light `KeyboardTheme`, `ImePreferences`) *(satisfies AC-5, AC-6, AC-7)*
- [x] 6. Add JUnit 4 unit tests across `:core-ime`, `:engine-en`, and `:app` and verify clean Gradle test + debug APK build *(satisfies AC-1..AC-7)*

## Implementation Notes
- Pinned `androidx.core:core-ktx` to `1.13.1` in `gradle/libs.versions.toml` for compatibility with AGP `8.5.2`.
- Added standard Gradle/Android build ignores (`.gradle/`, `build/`, `local.properties`, `.idea/`, `*.iml`) to `.gitignore`.
- Applied Backspace `shiftedCode = DELETE_WORD` only during `ShiftState.SHIFTED` (keeping single-char delete in `CAPS_LOCK`), and added an API 26–27 `InputMethodManager.switchToNextInputMethod` fallback alongside API 28+ `InputMethodService.switchToNextInputMethod` in `LatKwatImeService`.
- Deduplicated `¢` in the `#12` `$` key popup strip (`£€¥¢₹`) for cleaner selection.

## Verification Checklist

### Build & Static Checks
- [x] `./gradlew :core-ime:test :engine-en:test :app:testDebugUnitTest :app:assembleDebug` exits 0 with zero errors or test failures.
- [x] `grep -rn "import android\." core-ime/src engine-en/src` produces zero matches (pure-Kotlin engine modules).

### System Integration & Wiring
- [x] `LatKwatImeService` is declared in `app/src/main/AndroidManifest.xml` with `BIND_INPUT_METHOD` and `@xml/method`, binds `EngineRegistry(listOf(EnglishEngine()))`, and wires `EditorContextMapper`, `ImeActionExecutor`, `ImePreferences`, and `KeyboardView` with zero orphaned files or dead handlers.

### Functional & Acceptance Checks
- [x] **AC-1:** `EngineRegistryTest` passes; `:core-ime` and `:engine-en` pass pure JVM unit tests with zero Android framework dependencies.
- [x] **AC-2:** `EnglishKeymapsTest` verifies all row weight sums (`100%`, `123` Row 1 `80%`), Row 0 clean MVP layout (`40%` gap + `-82` + Cols 5–9), Row 2 `5%` stagger, non-ASR `50%` Spacebar, and all QWERTY popup arrays/hints.
- [x] **AC-3:** `EnglishEngineTest` verifies `OFF → SHIFTED → OFF`, `CAPS_LOCK` persistence, Shift+BS word-delete (`-7`), `#12 → {}_ → 123 → #12` cycling, `...` toggle, and return to Alphabet on Space/Enter/Globe.
- [x] **AC-4:** `EditorContextMapperTest` and `EnglishEngineTest` verify Standard, URL, Email, Password, and No-Suggestions mappings, URL/Email bottom rows (`.com` + popup), IME Enter actions, and zero composing spans in non-composing fields.
- [x] **AC-5:** On emulator/device, multi-touch rollover commits fast alternating taps, key preview appears on tap, long-press popup strip clamps within screen bounds and commits slid-to characters, Backspace/arrow repeat fires continuously on hold, Globe long-press hides IME, and Enter long-press opens IME picker.
- [x] **AC-6:** Tapping Row 0 Col 4 (`-82`) expands/collapses the `1–0` Number Bar (`0dp ↔ 36dp`), emits digits `1–0`, and persists state across keyboard reopen.
- [x] **AC-7:** Switching system dark/light theme updates `KeyboardView` palette cleanly and vector Canvas icons render crisply in both modes.
