# 02. Burmese Unicode Engine & Multi-Script Switching

- **Date:** 2026-12-03
- **Phase:** 02 — Burmese Unicode Engine & Multi-Script Switching
- **Project Mode:** Prototype / MVP
- **Build Approach:** Tracer Bullet
- **Status:** Verified
- **Stack & Libraries:** Kotlin `2.0.21`, AGP `8.5.2`, Gradle `8.7`, Android `minSdk 26` / `targetSdk 35` / `compileSdk 35`, 4-module split (`:app`, `:core-ime`, `:engine-en`, `:engine-my`), pure-JVM `:engine-my` (zero `android.*` imports), `SharedPreferences` (`ImePreferences`), Android `InputMethodSubtype` (`en_US` + `my_MM`), JUnit 4 (`junit:junit:4.13.2`)

## Summary
Phase 02 adds LatKwat's pure-Kotlin Burmese Unicode engine (`:engine-my`) and seamless English ↔ Burmese Unicode multi-script switching grounded in [docs/bagan-spec.md](../../bagan-spec.md). It implements all three typing styles (**Bagan Style** default, **Thin Bone Gyi**, **Standard Unicode**), the ZWSP placeholder and medial/vowel/Patsint/Kinzi reordering state machine, auto tall-`ါ`, Shift macros, Smart Backspace, toggleable `700 ms` double-tap shortcuts alongside long-press popups, and full composing + non-composing pipelines. On the shell side, it extracts shared symbol keymaps into `:core-ime`, adds horizontal Spacebar swipe switching and Spacebar long-press IME picker, registers `my_MM` alongside `en_US` in `method.xml`, and protects Burmese from Latin auto-caps.

## Rationale & Trade-Offs
- **Chosen direction:** Dedicated pure-JVM `:engine-my` module depending only on `:core-ime`; shared `#12` / `{}_` / `123` symbol rows hoisted to `:core-ime` (`SymbolKeymaps`); pure preference fields (`burmeseTypingStyle`, `doubleTapEnabled`) carried on `KeyboardState` and timestamp-driven `MultiTapTracker` inside `:engine-my` so all 36 `bagan-spec.md` tests run deterministically in JUnit without Android mocks.
- **Runner-up considered:** Keeping symbol rows inside `:engine-en` and having `:engine-my` depend on `:engine-en` (rejected—creates unnecessary cross-engine coupling that hurts future scripts like `:engine-ja`); putting `700 ms` double-tap timing in `KeyboardView` via `SystemClock` (rejected—prevents deterministic pure-JVM unit testing of Cases 11–16, 27, 34).
- **Trade-off accepted:** Settings UI controls for `burmeseTypingStyle` and `doubleTapEnabled` remain deferred to Phase 03, while the preference keys and live IME sync land now so Phase 03 only wires Compose controls; clean-room fixes documented in `bagan-spec.md` (`U+1038` excluded from `isConsonant`, host-consonant Kinzi tall-`ါ`, `Cှေ` and length-2 `Cေ` Smart Backspace) are adopted over APK quirks.

## Requirements & Acceptance Criteria
- **AC-1 (Pure-Kotlin `:engine-my` Module & Decoupled Core):** `:engine-my` compiles as a pure JVM Kotlin module with zero `android.*` imports and zero dependency on `:engine-en`; shared `#12`/`{}_`/`123` symbol rows live in `:core-ime` and are reused by both `:engine-en` and `:engine-my`.
- **AC-2 (Burmese Reordering Engine — All 3 Styles & 36 Spec Cases):** `BurmeseReorderingEngine` + `BurmeseEngine` pass all 36 test cases in [docs/bagan-spec.md](../../bagan-spec.md) §4 (Cases 1–28 input/reordering/tall-`ါ`/Patsint/Kinzi/double-tap/Shift macros + Cases 29–36 Smart Backspace), plus Thin Bone Gyi, Standard Unicode, and the clean-room fixes (`U+1038` non-consonant, `သင်္ဂါ` → `ါ` / `ဟင်္သာ` → `ာ` / `သင်္ကာ` → `ာ`, `Cှေ + BS → Cေ`, length-2 `ကေ + BS → \u200bေ`).
- **AC-3 (Composing & Non-Composing Pipelines):** In composing fields (`supportsComposing = true`), Burmese mutates the active composing buffer via `SetComposingText` (finishing composing on punctuation, digits, Space, Enter, or engine switch). In non-composing fields (`NO_SUGGESTIONS`, `URL`, `EMAIL`, `PASSWORD_OR_RAW`), Burmese rewrites via atomic `DeleteSurroundingText` + `CommitText` against `textBeforeCursor` with zero composing spans.
- **AC-4 (Toggleable `700 ms` Double-Tap Shortcuts & Long-Press Popups):** All 22 shared Burmese keys support both long-press popup selection (hold `400 ms`, e.g., `ခ` → `ဃ`) and `700 ms` double-tap replacement (`ခ` × 2 → `ဃ`) using Smart Backspace inside one batch edit. When `doubleTapEnabled == false` (persisted via `ImePreferences`, default `true`), rapid taps emit `ခခ` while long-press popup selection still emits `ဃ`.
- **AC-5 (Burmese Keymaps, Geometry & Canvas Rendering):** `BurmeseKeymaps` matches `docs/bagan-spec.md` §2.2: Row 0 (`40%` gap + `-83` Number Bar toggle + 5 consonants), Row 1 (`10×10%`), Row 2 (`5%` inset + `9×10%` + `5%`), Row 3 (`12%` Shift + `8×9.5%` + `12%` Backspace), non-ASR Row 4 (`15%` Globe + `10%` `္` with long-press `#12` + `50%` Space `"Unicode"` + `10%` `.` + `15%` Enter), URL/Email bottom rows, and `၁–၀` Number Bar (`10×10%`). Combining marks render with `◌` (`U+25CC`) on keycaps/hints/previews without emitting `U+25CC`; `္` renders via a crisp vector icon; stacked Shift macros (`ဋ္ဌ`, `ဏ္ဍ`, `၎င်း`) auto-fit legibly.
- **AC-6 (Multi-Script Switching & Android Subtypes):** Tapping Globe (`-99`) on Alphabet or swiping horizontally (`≥ 28dp`) on Spacebar cycles `en ↔ my` cleanly (finishing composing, persisting `activeEngineId`, resetting transient Shift/multi-tap state); Spacebar long-press opens the Android IME picker; `res/xml/method.xml` registers both `en_US` and `my_MM` subtypes and `LatKwatImeService` syncs `onCurrentInputMethodSubtypeChanged`.
- **AC-7 (Auto-Caps Guard & Live Preference Hooks):** `InputEngine.supportsAutoCaps` (`true` for `en`, `false` for `my`) prevents `CAP_SENTENCES` fields from auto-shifting the Burmese keyboard on focus or cursor movement; `ImePreferences` persists `burmeseTypingStyle` (`BAGAN` default) and `doubleTapEnabled` (`true` default) and syncs them live into `KeyboardState`.

## Technical Design

### Files & Module Layout
- **Root build:**
  - `settings.gradle.kts` — Include `:engine-my` (`include(":app", ":core-ime", ":engine-en", ":engine-my")`).
- **`:core-ime` (`me.htetoowai.latkwat.core`, pure JVM Kotlin):**
  - `KeyCodes.kt` *(modified)* — Add `VIRAMA = 0x1039`, `MACRO_TTA_TTHA = 4500`, `MACRO_NNA_DDA = 4501`, `MACRO_LAKAUNG = 4502`, `SWITCH_ENGINE = -451`.
  - `KeyboardState.kt` *(modified)* — Add `BurmeseTypingStyle` (`BAGAN`, `THIN_BONE_GYI`, `UNICODE` with `swapThaway`, `swapYayit`, `fromStored`) and add `burmeseTypingStyle: BurmeseTypingStyle = BurmeseTypingStyle.BAGAN`, `doubleTapEnabled: Boolean = true` to `KeyboardState`.
  - `InputEngine.kt` *(modified)* — Add `doubleTapCode: Int? = null` and `eventTimeMs: Long = 0L` to `EngineKeyEvent`; add `val localeTag: String`, `val supportsAutoCaps: Boolean get() = false`, and `fun onCursorMoved() {}` to `InputEngine`.
  - `EngineRegistry.kt` *(modified)* — Add `engineForLocale(locale: String): InputEngine?` matching exact or language-prefix locale tags (e.g., `"my_MM"` / `"my"` → `"my"`).
  - `SymbolKeymaps.kt` *(new)* — Shared `#12` Main Symbols, `{}_` Alt Symbols, `123` Numpad rows, period popups, domain popups, and reusable bottom-row builders for Standard/URL/Email.
  - `core-ime/src/test/kotlin/me/htetoowai/latkwat/core/EngineRegistryTest.kt` *(modified)* — Add tests for multi-engine cycling and `engineForLocale`.
- **`:engine-en` (`me.htetoowai.latkwat.engine.en`, pure JVM Kotlin):**
  - `EnglishKeymaps.kt` *(modified)* — Delegate shared `#12`/`{}_`/`123` rows and Spacebar long-press (`KeyCodes.SETTINGS`) to `SymbolKeymaps`.
  - `EnglishEngine.kt` *(modified)* — Override `localeTag = "en_US"`, `supportsAutoCaps = true`, and handle `KeyCodes.SWITCH_ENGINE` (finish composing + emit `SwitchEngine(null)`).
- **`:engine-my` (`engine-my/build.gradle.kts`, package `me.htetoowai.latkwat.engine.my`, pure JVM Kotlin — new module):**
  - `engine-my/build.gradle.kts` — Pure Kotlin JVM 17 module depending only on `project(":core-ime")` and `libs.junit`.
  - `BurmeseKeymaps.kt` — Declarative Burmese Unicode Rows 0–3, non-ASR Standard/URL/Email bottom rows (`္` at Col 1 with `longPressCode = KeyCodes.SYMBOLS` in Standard/URL; `#12` in Email; Spacebar `longPressCode = KeyCodes.SETTINGS`), `၁–၀` Number Bar digits, all 22 `[DT]` keys + 1-item popups + `◌`-prefixed combining-mark display labels/hints, and shared symbol layouts via `SymbolKeymaps`.
  - `BurmeseReorderingEngine.kt` — Pure stateless Burmese reordering, macro expansion, auto tall-`ါ`, Patsint/Kinzi carryover, and Smart Backspace engine producing atomic `BufferEdit(deleteBefore, insertText)` deltas for non-composing mode and transformed strings for composing mode.
  - `MultiTapTracker.kt` — Pure `700 ms` timestamp-based multi-tap detector tracking `(lastPrimaryCode, lastTapTimeMs)` with `reset()`.
  - `BurmeseEngine.kt` — `InputEngine` implementation (`id = "my"`, `displayName = "Unicode"`, `localeTag = "my_MM"`, `supportsAutoCaps = false`) orchestrating `BurmeseKeymaps`, `BurmeseReorderingEngine`, `MultiTapTracker`, Shift (`OFF → SHIFTED → CAPS_LOCK`), symbol layer cycling, and composing/non-composing action emission.
  - `engine-my/src/test/kotlin/me/htetoowai/latkwat/engine/my/BurmeseReorderingEngineTest.kt` — Exhaustive tests for all 36 `bagan-spec.md` cases (both composing and non-composing where applicable), all 3 typing styles, Shift macros, clean-room fixes, and `doubleTapEnabled = false` behavior.
  - `engine-my/src/test/kotlin/me/htetoowai/latkwat/engine/my/BurmeseKeymapsTest.kt` — Verifies row weight sums (`100%`, Row 3 `12 + 8×9.5 + 12`), Row 0 clean MVP gap + `-83` + 5 consonants, 22 `[DT]` keys & popups, `၁–၀` Number Bar, and Standard/URL/Email bottom rows.
  - `engine-my/src/test/kotlin/me/htetoowai/latkwat/engine/my/BurmeseEngineTest.kt` — End-to-end `InputEngine` contract tests (Shift one-shot/lock, `္` long-press → `#12` → `{}_` → `123` cycling, Space/Enter/Globe return, `SWITCH_ENGINE`, `doubleTapEnabled` on/off, cursor move reset, non-composing fallback).
- **`:app` (`me.htetoowai.latkwat`, Android IME app):**
  - `app/build.gradle.kts` *(modified)* — Add `implementation(project(":engine-my"))`.
  - `app/src/main/res/xml/method.xml` *(modified)* — Add `my_MM` keyboard subtype (`@string/subtype_my_mm`, `isAsciiCapable="false"`).
  - `app/src/main/res/values/strings.xml` *(modified)* — Add `subtype_my_mm` (`Burmese Unicode (LatKwat)`).
  - `prefs/ImePreferences.kt` *(modified)* — Add `burmeseTypingStyle: BurmeseTypingStyle` (`pref_burmese_typing_style`, default `BAGAN`) and `doubleTapEnabled: Boolean` (`pref_double_tap_enabled`, default `true`).
  - `ime/LatKwatImeService.kt` *(modified)* — Register `EnglishEngine()` and `BurmeseEngine()`, sync `burmeseTypingStyle` & `doubleTapEnabled` into `KeyboardState`, guard `onUpdateSelection` auto-caps with `activeEngine.supportsAutoCaps`, call `activeEngine.onCursorMoved()` on cursor jumps, fix `resolveEngineKeyEvent` (pass `doubleTapCode` & `eventTimeMs`, never leak display `shiftedLabel` into `outputText`), handle `onSpaceSwipeSwitch()`, and sync `en_US` / `my_MM` via `onCurrentInputMethodSubtypeChanged`.
  - `ui/KeyboardView.kt` *(modified)* — Add `28dp` horizontal Spacebar swipe detection (`Callbacks.onSpaceSwipeSwitch()`), pass `eventTimeMs` on key tap, measure text width to auto-fit Burmese macros (`ဋ္ဌ`, `ဏ္ဍ`, `၎င်း`) cleanly, and delegate `KeyCodes.VIRAMA` drawing to `KeyIconPainter.drawVirama(...)`.
  - `ui/KeyIconPainter.kt` *(modified)* — Add `drawVirama(...)` rendering a crisp dotted circle (`◌`) with a small `+` centered underneath (matching `docs/bagan-spec.md` visual reference across all OEM Myanmar fonts).
  - `app/src/test/kotlin/me/htetoowai/latkwat/ime/LatKwatMultiScriptTest.kt` *(new)* — Unit tests for locale-to-engine resolution and `resolveEngineKeyEvent` display-label isolation.

### Data Model / State Shape
- **`BurmeseTypingStyle`** (`:core-ime`):
  - `BAGAN(swapThaway = true, swapYayit = true)` *(default)*
  - `THIN_BONE_GYI(swapThaway = true, swapYayit = false)`
  - `UNICODE(swapThaway = false, swapYayit = false)`
- **`KeyboardState`** (`:core-ime`, extended):
  - Existing: `activeEngineId`, `layer`, `shiftState`, `numberBarVisible`
  - Added: `burmeseTypingStyle: BurmeseTypingStyle = BurmeseTypingStyle.BAGAN`, `doubleTapEnabled: Boolean = true`
- **`EngineKeyEvent`** (`:core-ime`, extended):
  - Existing: `code`, `outputText`, `isShifted`, `isLongPressSelection`
  - Added: `doubleTapCode: Int? = null`, `eventTimeMs: Long = 0L`
- **`BufferEdit`** (`:engine-my`, internal data class):
  - `deleteBefore: Int`, `insertText: String` — unified minimal edit delta computed from `(bufferTail, incomingCode, style)` for non-composing mode.
- **`ImePreferences`** (`:app`, extended):
  - `pref_burmese_typing_style`: `String` (`"BAGAN"` default, `"THIN_BONE_GYI"`, `"UNICODE"`)
  - `pref_double_tap_enabled`: `Boolean` (`true` default)

### Interface Surface (Engine Rules, Touch Gestures & Subtype Sync)

#### Burmese Reordering & Smart Backspace Summary (`BurmeseReorderingEngine`)
- **Predicates:**
  - `isConsonant(c)`: `c in '\u1000'..'\u1021'` *(clean-room fix: excludes `U+1038` `း`)*
  - `isTallAaConsonant(c)`: `c in {'ခ', 'ဂ', 'င', 'ဒ', 'ပ', 'ဝ', '၀'}`
  - `ZWSP = '\u200B'`
- **Preposed `ေ` (`U+1031`) & `ြ` (`U+103C`):**
  - **Bagan (`swapThaway=true, swapYayit=true`):** `ေ → \u200bေ`; `ြ` after `\u200bေ` → `\u200bြေ`, else `\u200bြ`; consonant `C` absorbs `\u200bြေ → Cြေ`, `\u200bြ → Cြ`, `\u200bေ → Cေ`; `ဗ` after bare `ေ` (without `\u200b`) → `ဗ`.
  - **Thin Bone Gyi (`swapThaway=true, swapYayit=false`):** `ေ → \u200bေ`; `ြ` after `ေ` swaps to `ြေ`, else appends `ြ`; consonant `C` absorbs `\u200bေ`.
  - **Standard Unicode (`swapThaway=false, swapYayit=false`):** Neither `ေ` nor `ြ` emits `\u200b`; post-consonant medials/vowels reorder locally.
- **Medial/Vowel Local Swaps & 3-Char `ွှေ`:** Exact table in `docs/bagan-spec.md` §3.4 (`ျ`, `ြ`, `ွ`, `ှ`, `ိ`, `ု`, `ူ`, `ဲ` + `\u200b` strip before `ဲ`; 3-char `ှ+ေ+ွ → ွ+ှ+ေ` and `ွ+ေ+ှ → ွ+ှ+ေ` active in both composing and non-composing pipelines).
- **Auto Tall-`ါ` (`ာ` `U+102C` → `ါ` `U+102B`):**
  1. Exclude `T + ြ` (and `T + ြ + ေ`) → keep `U+102C` (`ခြာ`, `ခြော`).
  2. Kinzi (`င + ် + ္ + C2` or `+ ေ`) → `U+102B` iff `isTallAaConsonant(C2)` (`သင်္ကာ`/`ဟင်္သာ` → `ာ`, `သင်္ဂါ` → `ါ`).
  3. Patsint stack (`C1 + ္ + C2` or `+ ေ`) → `U+102B` iff `isTallAaConsonant(C1)` (`ပုပ္ပါး` → `ါ`).
  4. Plain (`T` or `T + ေ`) → `U+102B` (`ခါ`, `ဝါ`, `ခေါ်`).
- **Patsint (`္` `U+1039`) Carryover:** On consonant `C2`, rewrite `C1 + ြ + ေ + ္ + C2 → C1 + ္ + C2 + ြ + ေ`, `C1 + ေ + ္ + C2 → C1 + ္ + C2 + ေ`, `C1 + ြ + ္ + C2 → C1 + ္ + C2 + ြ`.
- **Shift Macros:** `4500` (`ဋ္ဌ`) absorbs preceding `\u200bေ` → `ဋ္ဌေ`; `4501` → `ဏ္ဍ`; `4502` → `၎င်း`.
- **Smart Backspace (`onBackspace`):**
  - Unicode style or non-composing normal BS: single `SendKeyEvent(LogicalKeyCode.DEL)` (preserves selections and surrogate pairs).
  - Bagan / TBG composing mode (and `isMultiTapReplace = true` in both composing & non-composing): exact `bagan-spec.md` §3.9 rules plus clean-room fixes (`Cှေ → Cေ`, and length-2 `Cေ → \u200bေ`).
- **Atomic Double-Tap (`700 ms`):** When `state.doubleTapEnabled && !event.isShifted && !event.isLongPressSelection && event.doubleTapCode != null` and `MultiTapTracker` detects a repeat of the same primary key within `700 ms`, clear tracker (so a 3rd tap starts fresh), execute virtual Smart Backspace (`isMultiTapReplace = true`), then insert `doubleTapCode` onto the resulting buffer—emitting a single `SetComposingText` (composing) or single `DeleteSurroundingText` + `CommitText` pair (non-composing).

#### Multi-Script & Spacebar Interaction Surface (`KeyboardView` / `LatKwatImeService`)
| Gesture / Control | Layer | Behavior |
|---|---|---|
| Globe tap (`-99`) | `ALPHABET` | Finish composing, cycle `en ↔ my`, persist `activeEngineId`, sync subtype |
| Globe tap (`-99`) | `SYMBOLS_*` | Finish composing, return to `ALPHABET` of active engine |
| Globe long-press (`-3`) | Any | Hide keyboard |
| Spacebar horizontal swipe (`≥ 28dp`) | Any | Cancel space tap & long-press, emit `SWITCH_ENGINE` (`en ↔ my`) |
| Spacebar long-press (`-100`) | Any | Open Android IME picker (`ShowImePicker`) |
| Burmese Col 1 `္` tap (`0x1039`) | `ALPHABET` (Standard/URL) | Emit Virama `္` |
| Burmese Col 1 `္` long-press (`-2`) | `ALPHABET` (Standard/URL) | Enter `#12` Main Symbols (`SYMBOLS_MAIN`) |
| System subtype change | Any | `onCurrentInputMethodSubtypeChanged` maps `my_MM`/`en_US` via `EngineRegistry.engineForLocale` |

### Value Sourcing & Key Invariants
- **Active Burmese typing style:** Sourced from `ImePreferences.burmeseTypingStyle` (`pref_burmese_typing_style`, default `BAGAN`) mirrored into `KeyboardState.burmeseTypingStyle`.
- **Double-tap enablement:** Sourced from `ImePreferences.doubleTapEnabled` (`pref_double_tap_enabled`, default `true`) mirrored into `KeyboardState.doubleTapEnabled`; timeout invariant = `700L ms`.
- **Double-tap timestamp:** Sourced from `SystemClock.uptimeMillis()` in `KeyboardView` passed through `EngineKeyEvent.eventTimeMs` (and injected directly in JUnit tests).
- **Combining mark keycap display vs emitted code:** Display `label`/`shiftedLabel`/`hintLabel` in `BurmeseKeymaps` uses `◌` (`U+25CC`) prefix for combining marks; `KeySpec.code`/`shiftedCode`/`doubleTapCode`/`PopupItem.code` holds the pure Myanmar Unicode codepoint. Invariant: `LatKwatImeService.resolveEngineKeyEvent` NEVER copies `shiftedLabel` into `EngineKeyEvent.outputText`, so `U+25CC` is never emitted into user text.
- **Auto-caps eligibility:** Sourced from `activeEngine.supportsAutoCaps` (`true` for `"en"`, `false` for `"my"`); `onUpdateSelection` and `onReset` never shift `"my"` from `getCursorCapsMode`.
- **Burmese Row 3 geometry:** `12f` (Shift) + `8 × 9.5f` + `12f` (Backspace) = `100f`.
- **Burmese URL/Email/Standard Row 4 geometry:** Standard `15 + 10 + 50 + 10 + 15 = 100f`; URL `15 + 10 + 10 + 40 + 10 + 15 = 100f`; Email `15 + 10 + 10 + 30 + 10 + 10 + 15 = 100f`.
- **Spacebar swipe threshold:** `28f * density` horizontal delta on a `KeyType.SPACE` pointer session; cancels pending Spacebar long-press and suppresses Spacebar release commit.

### Security, Validation & Edge Cases
- **Multi-tap window invalidation:** Reset `MultiTapTracker` on `onReset()`, `onCursorMoved()`, Backspace, Space, Enter, Shift tap, popup selection, engine switch, or any different key so stale taps never trigger accidental replacements.
- **Non-composing password/raw fields:** If `getTextBeforeCursor` returns empty (masked password field), reordering gracefully commits the character without crashing or issuing negative `DeleteSurroundingText` lengths (`beforeLength` always clamped `>= 0` and omitted when `0`).
- **Selection-safe Backspace:** When `buffer.hasSelection` is true, `BurmeseEngine.onBackspace` emits `SendKeyEvent(LogicalKeyCode.DEL)` rather than Smart Backspace so highlighted text deletes cleanly.
- **Subtype re-entrancy guard:** Switching engines internally sets a guard flag before calling Android subtype sync so `onCurrentInputMethodSubtypeChanged` never triggers duplicate resets or infinite render loops; subtype sync catches/ignores null window tokens cleanly on API 26–35.
- **No sensitive logging:** Never log typed Burmese text, composing buffers, or `textBeforeCursor`.

## Build Plan
- [x] 1. Extend `:core-ime` contracts (`BurmeseTypingStyle`, Burmese `KeyCodes`, `supportsAutoCaps`/`localeTag`/`onCursorMoved`, `doubleTapCode`/`eventTimeMs`, `EngineRegistry.engineForLocale`), extract shared `SymbolKeymaps` into `:core-ime`, update `:engine-en`, and register `:engine-my` in `settings.gradle.kts` *(satisfies AC-1, AC-6, AC-7)*
- [x] 2. Scaffold `:engine-my` Tracer Bullet and wire multi-script switching in `:app` (`LatKwatImeService`, `ImePreferences` for `burmeseTypingStyle` & `doubleTapEnabled`, `method.xml` `my_MM` subtype sync, auto-caps guard, `resolveEngineKeyEvent` fix, `KeyboardView` Spacebar swipe + auto-fit text + vector Virama `KeyIconPainter`) *(satisfies AC-1, AC-5, AC-6, AC-7)*
- [x] 3. Implement full `BurmeseReorderingEngine` & `MultiTapTracker` (Bagan, Thin Bone Gyi, Standard Unicode; ZWSP `ေ`/`ြ` state machine; medial/vowel swaps + 3-char `ွှေ`; auto tall-`ါ` + Kinzi/Patsint rules; Shift macros `4500–4502`; toggleable `700 ms` atomic double-tap; Smart Backspace; composing + non-composing pipelines) *(satisfies AC-2, AC-3, AC-4)*
- [x] 4. Complete `BurmeseKeymaps` & `BurmeseEngine` (exact Rows 0–3 + `12% + 8×9.5% + 12%` Row 3, 22 `[DT]` keys + 1-item popups + `◌`-prefixed combining-mark labels/hints, `၁–၀` Number Bar, Standard/URL/Email bottom rows, long-press `္` → `#12`, symbol cycling & return to Alphabet) *(satisfies AC-4, AC-5)*
- [x] 5. Add comprehensive JUnit 4 unit tests across `:core-ime`, `:engine-my`, and `:app` (all 36 `bagan-spec.md` cases, non-composing parity, Thin Bone Gyi & Standard Unicode, clean-room fixes, `doubleTapEnabled` on/off, keymap geometry, locale/event mapping) and verify clean Gradle test + debug APK build *(satisfies AC-1..AC-7)*

## Implementation Notes
- Used `FieldType.PASSWORD_OR_RAW` with `supportsComposing = false` in `BurmeseReorderingEngineTest` non-composing simulation because `EditorContext.kt` models raw/no-suggestions inputs via `supportsComposing = false` rather than a separate `NO_SUGGESTIONS` enum entry.
- Extracted `LatKwatImeService.Companion.resolveEngineKeyEvent` as an `internal` pure helper so `:app` unit tests verify `U+25CC` display-label isolation and `doubleTapCode`/`eventTimeMs` forwarding directly.
- Added a `120 ms` `lastLocalEditUptimeMs` grace window around `activeEngine.onCursorMoved()` in `LatKwatImeService.onUpdateSelection` so self-emitted non-composing edits do not clear `MultiTapTracker` before the 2nd tap of a `700 ms` double-tap.

## Verification Checklist

### Build & Static Checks
- [x] `./gradlew :core-ime:test :engine-en:test :engine-my:test :app:testDebugUnitTest :app:assembleDebug` exits 0 with zero errors or test failures.
- [x] `grep -rn "import android\." core-ime/src engine-en/src engine-my/src` produces zero matches (all engine modules remain pure JVM Kotlin).

### System Integration & Wiring
- [x] `LatKwatImeService` registers `EngineRegistry(listOf(EnglishEngine(), BurmeseEngine()))`, syncs `burmeseTypingStyle` and `doubleTapEnabled` from `ImePreferences`, guards `onUpdateSelection` with `supportsAutoCaps`, and syncs `en_US` + `my_MM` subtypes declared in `app/src/main/res/xml/method.xml` with zero orphaned files or dead handlers.

### Functional & Acceptance Checks
- [x] **AC-1:** `:engine-my` builds with only `:core-ime` dependency; `:engine-en` and `:engine-my` both use `:core-ime` `SymbolKeymaps` and pass pure JVM tests.
- [x] **AC-2:** `BurmeseReorderingEngineTest` explicitly asserts all 36 cases from `docs/bagan-spec.md` §4 (Cases 1–36) by exact UTF-16 codepoints, plus Thin Bone Gyi, Standard Unicode, Shift macros (`ဋ္ဌ`, `ဏ္ဍ`, `၎င်း`), and clean-room fixes (`သင်္ဂါ`, `ဟင်္သာ`, `Cှေ + BS`, length-2 `ကေ + BS`).
- [x] **AC-3:** `BurmeseEngineTest` verifies composing mode emits `SetComposingText` and non-composing mode (`NO_SUGGESTIONS`, `URL`, `EMAIL`, `PASSWORD_OR_RAW`) emits atomic `DeleteSurroundingText` + `CommitText` with zero composing spans.
- [x] **AC-4:** `BurmeseEngineTest` verifies all 22 `[DT]` keys replace within `700 ms`, do not replace after `> 700 ms`, respect `doubleTapEnabled = false` (rapid `ခ` × 2 → `ခခ`), and still commit `ဃ` via long-press popup selection.
- [x] **AC-5:** `BurmeseKeymapsTest` verifies all row weight sums (`100%`, Row 3 `12 + 8×9.5 + 12`), Row 0 clean MVP gap + `-83` + 5 consonants, `၁–၀` Number Bar, URL/Email bottom rows, and zero `U+25CC` leakage into emitted text; visual/emulator check confirms crisp `◌` combining marks, vector Virama `္`, and legible `ဋ္ဌ`/`ဏ္ဍ`/`၎င်း` Shift labels.
- [x] **AC-6:** On emulator/device and unit tests, Globe tap and `≥ 28dp` horizontal Spacebar swipe switch `en ↔ my` cleanly, Spacebar long-press opens Android IME picker, long-press `္` opens `#12` symbols, and system `en_US`/`my_MM` subtype changes sync the active engine.
- [x] **AC-7:** Focusing a `TYPE_TEXT_FLAG_CAP_SENTENCES` field with Burmese active leaves Shift `OFF` (never auto-shifts to Burmese Shift layer), while English still auto-capitalizes normally.
