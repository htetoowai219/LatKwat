# 04. Key Height, Popup Ergonomics, Row 0 Actions & Candidate Bar

- **Date:** 2026-12-03
- **Phase:** 04 — Key Height, Popup Ergonomics, Row 0 Actions & Candidate Bar
- **Project Mode:** Prototype / MVP
- **Build Approach:** Tracer Bullet
- **Status:** Verified
- **Stack & Libraries:** Kotlin `2.0.21`, AGP `8.5.2`, Gradle `8.7`, Android `minSdk 26` / `targetSdk 35` / `compileSdk 35`, 4-module split (`:core-ime`, `:engine-en`, `:engine-my`, `:app`), `InputMethodService`, custom Canvas `KeyboardView` & `PopupWindow`, `SharedPreferences` (`ImePreferences`), Jetpack Compose Material 3 (BOM `2024.10.01`), JUnit 4 (`junit:junit:4.13.2`) *(zero new Gradle dependencies)*

## Summary
Phase 04 upgrades LatKwat's portrait keyboard ergonomics and daily typing workflow across four pillars before Phase 05 introduces opt-in handwriting:
1. **Bagan-Proportioned Key Height & Presets:** Increases portrait row height to match Bagan proportions (`56dp` default row height with `4.5dp` total vertical gap between keycaps) and adds a persisted `Compact` / `Bagan (Default)` / `Tall` Keyboard Height preset in Compose Settings.
2. **2D Anchored Long-Press Popups:** Replaces the single-row popup strip with a 2D grid (`maxCols = 6`, wrapping to an upper row above when `items.size > 6`) that anchors `items[0]` directly above the pressed key, fills outward from key direction, clamps cleanly within screen/cutout edges without shifting default selection away from `items[0]`, and performs 2D `(x, y)` drag hit-testing beyond an `8dp` slop.
3. **Row 0 Cols 0–3 Quick Actions:** Populates the blank `40%` Row 0 left space in both English and Burmese keyboards with the `LatKwat` wordmark (opening `SettingsActivity`), Handwriting Toggle slot (showing a transient Candidate Bar hint until Phase 05), and one-tap Paste (`performContextMenuAction(android.R.id.paste)` with `ClipboardManager` plain-text fallback).
4. **42dp Top Strip + Candidates & Composing:** Moves the Number Bar into a fixed `42dp` flat-themed top strip inside a new `ImeContainerView`, swapping in-place Bagan-style with a horizontally scrollable `CandidateBarView` wired to `InputConnection.setComposingText`/`finishComposingText` and a pluggable `SuggestionProvider` backed by offline EN/MY prefix-trie starter dictionaries.

## Rationale & Trade-Offs
- **Chosen direction:** Keep synchronous `SharedPreferencesImePreferences` (zero-flicker cold IME startup and existing bidirectional Settings sync); place pure-Kotlin `PopupGridCalculator`/`PopupGridLayout`, `SuggestionProvider`, and `PrefixTrieSuggestionProvider` in `:core-ime` (zero `android.*` imports); host a vertical `ImeContainerView` (`42dp` top strip + swappable content slot) in `:app` so the same Candidate Bar seamlessly carries Phase 04 prefix suggestions and Phase 05 ML Kit handwriting candidates.
- **Runner-up considered:** Keeping the Number Bar rendered inside `KeyboardView` (causes vertical height jumps when `#` toggles and couples top-strip state to `KeyboardView` instead of sharing the bar with future `HandwritingPadView`); adding Jetpack DataStore (unnecessary async complexity for simple enum/boolean primitives already handled cleanly by `SharedPreferencesImePreferences`).
- **Trade-off accepted:** Starter EN (~250–350 words) and MY (~150–250 words) in-memory prefix tries ship offline auto-complete without statistical autocorrect or next-word prediction; Row 0 Col 2 Handwriting Toggle surfaces a transient `"Handwriting coming soon"` hint in the Candidate Bar during Phase 04 until Phase 05 wires ML Kit Digital Ink; when toggled ON via `#`, the Number Bar remains visible in the `42dp` strip until explicitly toggled OFF.

## Requirements & Acceptance Criteria
- **AC-1 (Portrait Key Height & Live Settings Preset):** Portrait row height defaults to `Bagan` (`56dp` row height, `2.25dp` per-edge / `4.5dp` total vertical gap between adjacent keycaps → `51.5dp` rendered cap); landscape scales row height by `0.78×` (min `40dp`). Settings **Appearance** section exposes a 3-way segmented **Keyboard Height** selector (`Compact` = `48dp`, `Bagan` = `56dp`, `Tall` = `62dp`) persisted under `pref_keyboard_height` in `ImePreferences`. Changing preset resizes the live keyboard immediately without resetting active composing text.
- **AC-2 (2D Anchored Long-Press Popup Grid & 2D Drag Hit-Testing):** Long-press popups lay out into a 2D grid (`maxCols = 6`, wrapping into an upper row above when `items.size > 6`, e.g., 12-item `.` wraps `2×6`, 10-item `a` wraps `6` bottom + `4` top). Right-half keys (`keyCenterX >= contentCenterX`) fill right-to-left bottom-to-top; left-half keys fill left-to-right bottom-to-top. `items[0]` anchors directly above `keyCenterX` and stays pre-selected on open (e.g., holding `.` and releasing commits `,`). Horizontal popup bounds clamp cleanly inside `[paddingLeft + edgePad, anchorWidth - paddingRight - edgePad]` without shifting default selection away from `items[0]`. Dragging past an `8dp` slop performs 2D `(viewX, viewY)` cell hit-testing, clamping empty upper-row slots to the nearest populated cell in that row.
- **AC-3 (Row 0 Cols 0–3 Actions in EN & MY):** Both English and Burmese alphabet Row 0 replace the `40%` left gap with: Cols 0–1 (`20%`) minimal `LatKwat` wordmark (`KeyCodes.OPEN_SETTINGS = -101` → finishes composing and opens `SettingsActivity` with `FLAG_ACTIVITY_NEW_TASK | FLAG_ACTIVITY_SINGLE_TOP | FLAG_ACTIVITY_CLEAR_TOP`), Col 2 (`10%`) stylus icon (`KeyCodes.HANDWRITING_TOGGLE = -102` → finishes composing and displays a 2 s transient `"Handwriting coming soon"` hint in `CandidateBarView`), and Col 3 (`10%`) clipboard icon (`KeyCodes.PASTE = -103` → finishes composing, invokes `ic.performContextMenuAction(android.R.id.paste)`, and falls back to `ClipboardManager` `primaryClip[0].coerceToText(context)` → `ic.commitText(text, 1)` when context menu returns `false` or throws). Existing Spacebar/Enter long-press `KeyCodes.SETTINGS = -100` (`ShowImePicker`) remains intact.
- **AC-4 (Shared 42dp Top Strip with Zero-Jump In-Place Swap):** `ImeContainerView` renders a fixed `42dp` flat-themed strip above `KeyboardView` (matching `KeyboardTheme.Dark` / `Light` and owning navigation-bar/cutout insets). When `numberBarVisible == false`, `CandidateBarView` displays horizontally scrollable flat candidate chips (blank when idle or when no status hint is active). When `numberBarVisible == true`, `NumberBarView` replaces it in-place with `1–0` (EN) or `၁–၀` (MY) with zero keyboard height jump; the Number Bar remains visible while typing until `#` is toggled off.
- **AC-5 (Composing Text, `SuggestionProvider` & Candidate Commit):** Both `EnglishEngine` and `BurmeseEngine` accept a pluggable `SuggestionProvider` (defaulting to `PrefixTrieSuggestionProvider` populated from offline `EnglishStarterWords` / `BurmeseStarterWords`) and emit `EngineResult.candidates`. Typing updates composing text and live candidates; Backspace updates composing text and candidates live (including Burmese Smart Backspace); Space, Enter, and punctuation commit composing text cleanly and clear candidates. Tapping a candidate replaces the active composing word atomically via `InputAction.CommitText`: English appends a trailing space (`"$candidate "`); Burmese commits exact text (`candidate`, no trailing space). Suggestions are strictly suppressed (`emptyList()`) when `!editor.supportsComposing` (e.g., password/raw/URL/email fields).
- **AC-6 (Burmese Reordering & ZWSP Safety):** `BurmeseEngine` strips temporary `\u200B` ZWSP carriers before querying its prefix trie (returning `emptyList()` when the stripped prefix is empty, such as bare `\u200Bေ`), resets `multiTapTracker` on candidate selection and paste, and keeps all **36** existing `bagan-spec.md` reordering and Smart Backspace JUnit tests passing untouched.
- **AC-7 (Unit Tests & Clean Build):** Pure-Kotlin JUnit 4 tests verify `PopupGridCalculator` (1-row/2-row wrapping, L→R and R→L outward fill, anchor alignment, screen-edge/cutout clamping, 2D `(x, y)` hit-testing including partial upper rows), `PrefixTrieSuggestionProvider` (EN case preservation, MY Unicode/ZWSP stripping, limit & ranking), EN/MY composing + candidate-commit + Backspace live-update flows, updated Row 0 keymaps, and `KeyboardHeightPreset` in `SettingsStateController` & `PreferenceSyncPolicy`; `./gradlew test assembleDebug` passes cleanly.

## Technical Design

### Files & Module Layout
- **`:core-ime` (`core-ime/src/main/kotlin/me/htetoowai/latkwat/core/` & `src/test/`):**
  - `KeyCodes.kt` *(modified)* — Add `OPEN_SETTINGS = -101`, `HANDWRITING_TOGGLE = -102`, `PASTE = -103` (keeping `SETTINGS = -100` for IME picker).
  - `InputAction.kt` *(modified)* — Add `data object OpenSettings`, `data object ToggleHandwriting`, `data object PasteClipboard`.
  - `InputEngine.kt` *(modified)* — Add `fun onCandidateSelected(candidate: String, state: KeyboardState, editor: EditorContext, buffer: InputBufferContext): EngineResult` with default commit fallback and explicit overrides in EN/MY engines.
  - `SymbolKeymaps.kt` *(modified)* — Add `row0LeftActionKeys(): List<KeySpec>` returning `OPEN_SETTINGS` (`widthWeight = 20f`), `HANDWRITING_TOGGLE` (`widthWeight = 10f`), and `PASTE` (`widthWeight = 10f`).
  - `PopupGridLayout.kt` *(new)* — Pure-Kotlin `PopupCell`, `PopupGridLayout` (with `hitTest(viewX: Float, viewY: Float): Int`), and `PopupGridCalculator.compute(...)`.
  - `SuggestionProvider.kt` *(new)* — `interface SuggestionProvider { fun suggest(prefix: String, limit: Int = 8): List<String> }` and `NoOpSuggestionProvider`.
  - `PrefixTrieSuggestionProvider.kt` *(new)* — Pure-Kotlin frequency-ordered prefix trie supporting ASCII case-preserving matching (`ignoreCase = true`) and ZWSP `\u200B` stripping (`stripZwsp = true`).
  - `PopupGridCalculatorTest.kt` *(new)* — Unit tests for 1-row/2-row wrapping, L→R and R→L outward fill, `items[0]` anchor alignment, edge/cutout clamping, and 2D `(x, y)` hit-testing.
  - `PrefixTrieSuggestionProviderTest.kt` *(new)* — Unit tests for prefix ranking, EN casing preservation, MY Unicode/ZWSP stripping, empty/no-match queries, and limits.
- **`:engine-en` (`engine-en/src/main/kotlin/me/htetoowai/latkwat/engine/en/` & `src/test/`):**
  - `EnglishStarterWords.kt` *(new)* — Frequency-ordered offline English starter word list (~250–350 common everyday words).
  - `EnglishKeymaps.kt` *(modified)* — Replace `alphabetRow0`'s `40f` left gap with `SymbolKeymaps.row0LeftActionKeys()` + `NUM_BAR_EN` (`leftGapWeight = 0f`).
  - `EnglishEngine.kt` *(modified)* — Inject `SuggestionProvider` (defaulting to `PrefixTrieSuggestionProvider(EnglishStarterWords.words, ignoreCase = true)`), handle `OPEN_SETTINGS`/`HANDWRITING_TOGGLE`/`PASTE` (finishing composing first), compute `EngineResult.candidates` on composing/backspace/UI-only toggles, implement `onCandidateSelected` committing `"$candidate "`.
  - `EnglishKeymapsTest.kt` *(modified)* — Update Row 0 assertions for 9 keys summing to `100f`.
  - `EnglishEngineTest.kt` *(modified)* — Add tests for live candidates while composing, Backspace updates, Space/Enter/punctuation commits, candidate-tap trailing space replacement, password suppression, and Row 0 actions.
- **`:engine-my` (`engine-my/src/main/kotlin/me/htetoowai/latkwat/engine/my/` & `src/test/`):**
  - `BurmeseStarterWords.kt` *(new)* — Frequency-ordered offline canonical NFC Burmese Unicode starter word/phrase list (~150–250 common everyday words).
  - `BurmeseKeymaps.kt` *(modified)* — Replace `alphabetRow0`'s `40f` left gap with `SymbolKeymaps.row0LeftActionKeys()` + `NUM_BAR_MY` (`leftGapWeight = 0f`).
  - `BurmeseEngine.kt` *(modified)* — Inject `SuggestionProvider` (defaulting to `PrefixTrieSuggestionProvider(BurmeseStarterWords.words, ignoreCase = false, stripZwsp = true)`), handle `OPEN_SETTINGS`/`HANDWRITING_TOGGLE`/`PASTE` (resetting `multiTapTracker` and finishing composing), compute `EngineResult.candidates`, implement `onCandidateSelected` (resetting `multiTapTracker` and committing exact `candidate`).
  - `BurmeseKeymapsTest.kt` *(modified)* — Update Row 0 assertions for 9 keys summing to `100f`.
  - `BurmeseEngineTest.kt` *(modified)* — Add tests for ZWSP-safe candidate lookup, Smart Backspace live candidate updates, candidate-tap exact commit, and Row 0 actions (all 36 existing `BurmeseReorderingEngineTest` cases remain untouched).
- **`:app` (`app/src/main/` & `app/src/test/`):**
  - `prefs/ImePreferences.kt` *(modified)* — Add `KeyboardHeightPreset` (`COMPACT(48f)`, `BAGAN(56f)`, `TALL(62f)`), `var keyboardHeightPreset: KeyboardHeightPreset`, and `KEY_KEYBOARD_HEIGHT = "pref_keyboard_height"`.
  - `ui/KeyboardTheme.kt` *(modified)* — Update `rowHeightDp = 56f`, rename/set `topStripHeightDp = 42f`, and add flat candidate/divider color tokens (`stripDivider`, `candidateChipFill`, `candidatePrimaryText`, `wordmarkText`).
  - `ui/KeyIconPainter.kt` *(modified)* — Add `drawHandwriting(...)` (stylus/pen nib) and `drawPaste(...)` (clipboard icon).
  - `ui/PopupOverlayController.kt` *(modified)* — Replace single-row strip layout with `PopupGridCalculator`/`PopupGridLayout` 2D grid rendering and `selectedIndexForViewPoint(viewX, viewY)`.
  - `ui/CandidateBarView.kt` *(new)* — `42dp` horizontally scrollable flat candidate chip strip (`HorizontalScrollView` + `LinearLayout` or custom Canvas/View strip) with click callbacks, theme updates, and transient `showStatusHint(message, durationMs)`.
  - `ui/NumberBarView.kt` *(new)* — `42dp` 10-column equal-width digit strip (`1–0` / `၁–၀`) matching `KeyboardTheme` with press highlight, haptics/sound, and key tap dispatch.
  - `ui/ImeContainerView.kt` *(new)* — Vertical root view owning `WindowInsetsCompat.Type.navigationBars() or displayCutout()` padding, hosting the fixed `42dp` top strip (`CandidateBarView` ↔ `NumberBarView` in-place swap) above a swappable `contentSlot` (`KeyboardView` in Phase 04; Phase 05 can swap `HandwritingPadView` cleanly).
  - `ui/KeyboardView.kt` *(modified)* — Remove embedded Number Bar rendering and window-insets listener (delegated to `ImeContainerView`); apply `KeyboardHeightPreset` row height with `2.25dp` per-edge (`4.5dp` total) vertical gap and `0.78×` landscape scaling (min `40dp`); render `LatKwat` wordmark, Handwriting stylus icon, and Paste icon; track `(popupOpenX, popupOpenY)` + `8dp` slop for 2D popup drag hit-testing.
  - `ime/ImeActionExecutor.kt` *(modified)* — Extend `ServiceActionCallbacks` with `onOpenSettings()`, `onToggleHandwriting()`, `onPasteClipboard()`, and dispatch the matching `InputAction` variants.
  - `ime/LatKwatImeService.kt` *(modified)* — Host `ImeContainerView` as input view; track and render `currentCandidates` on `CandidateBarView`; wire candidate tap → `engine.onCandidateSelected(...)`; implement `onOpenSettings`, `onToggleHandwriting` (2 s transient Candidate Bar hint), and `onPasteClipboard` (`performContextMenuAction(android.R.id.paste)` + `ClipboardManager` plain-text fallback + `SelectionSyncTracker.reset()` + `engine.onCursorMoved()`); sync `keyboardHeightPreset` live in `applyPreferenceFlags()` and keep `PreferenceSyncPolicy.shouldResetComposing` false for height changes.
  - `settings/SettingsStateController.kt`, `settings/SettingsScreen.kt`, `settings/SettingsActivity.kt`, `res/values/strings.xml` *(modified)* — Add `keyboardHeightPreset` state/setter, 3-way segmented **Keyboard Height** control (`Compact` / `Bagan` / `Tall`) in `AppearanceSection`, and string resources.
  - `ui/PopupOverlayControllerTest.kt`, `ime/LatKwatMultiScriptTest.kt`, `settings/SettingsStateControllerTest.kt` *(modified)* — Update/extend tests for 2D grid behavior, `keyboardHeightPreset` sync/controller, and `ImePreferences` fakes.

### Data Model / State Shape
- **`KeyboardHeightPreset`** (`app/.../prefs/ImePreferences.kt`):
  - `COMPACT(portraitRowHeightDp = 48f)`
  - `BAGAN(portraitRowHeightDp = 56f)` *(default)*
  - `TALL(portraitRowHeightDp = 62f)`
  - Persisted as enum `name` under `pref_keyboard_height` in `SharedPreferencesImePreferences`.
- **`PopupGridLayout` & `PopupCell`** (`core-ime/.../PopupGridLayout.kt`):
  - `PopupCell(itemIndex: Int, col: Int, rowFromBottom: Int, left: Float, top: Float, right: Float, bottom: Float)`
  - `PopupGridLayout(cells: List<PopupCell>, left: Float, top: Float, width: Int, height: Int, cellWidth: Float, cellHeight: Float, colCount: Int, rowCount: Int, defaultSelectedIndex: Int = 0)`
  - Grid origin `rowFromBottom = 0` is the bottom row directly above the pressed key; `rowFromBottom = 1` is the wrapped upper row when `items.size > 6`.
- **`SettingsUiState`** (`app/.../settings/SettingsStateController.kt`):
  - Gains `val keyboardHeightPreset: KeyboardHeightPreset = KeyboardHeightPreset.BAGAN`.

### Interface Surface
- **`:core-ime` `SuggestionProvider`:**
  - `suggest(prefix: String, limit: Int = 8): List<String>`
- **`:core-ime` `InputEngine`:**
  - Adds `onCandidateSelected(candidate: String, state: KeyboardState, editor: EditorContext, buffer: InputBufferContext): EngineResult`
- **`:app` `ImeActionExecutor.ServiceActionCallbacks`:**
  - Adds `onOpenSettings()`, `onToggleHandwriting()`, `onPasteClipboard()`
- **`:app` Settings Screen (`AppearanceSection`):**
  - Adds 3-way `SingleChoiceSegmentedButtonRow` for **Keyboard Height**: `Compact` | `Bagan` | `Tall` directly under `Theme`.

### Value Sourcing & Key Invariants
- **Row Height & Vertical Gaps:** `portraitRowHeightDp` sourced from `preferences.keyboardHeightPreset` (`BAGAN = 56f` default); `effectiveRowHeightDp = if (isLandscape) max(40f, portraitRowHeightDp * 0.78f) else portraitRowHeightDp`. `KEY_VERTICAL_GAP_DP = 2.25f` per edge (`4.5dp` total between adjacent keycaps, yielding `51.5dp` cap on `56dp` row). Top-strip height fixed at `42dp` inside `ImeContainerView`; `KeyboardView` uses `topBottomPadDp = 4f` and shrinks proportionally only if window constraints force `heightScale < 1f`.
- **2D Popup Geometry:** `maxCols = 6`, `rowCount = if (items.size > 6) 2 else 1`, `colCount = min(6, items.size)`. Anchor column determined by `(keyCenterX >= contentCenterX)` → right-aligned anchor (`anchorCol = colCount - 1`, filling right-to-left then bottom-to-top) vs left-aligned anchor (`anchorCol = 0`, filling left-to-right then bottom-to-top), placing `items[0]` horizontally centered over `keyCenterX` before `[paddingLeft + edgePad, anchorWidth - paddingRight - edgePad]` clamping. `defaultSelectedIndex` is always `0` on open.
- **2D Drag Slop:** Record `(popupOpenX, popupOpenY)` when the popup opens. Keep `selectedPopupIndex = 0` while `hypot(dx, dy) < 8dp * density`; once exceeded, delegate `(viewX, viewY)` to `PopupGridLayout.hitTest(viewX, viewY)` (which selects the matching cell or clamps horizontally to the nearest populated cell on that row).
- **Candidate Bar Visibility & Actions:** Candidate Bar owns the `42dp` top strip whenever `!state.numberBarVisible`; Number Bar owns it whenever `state.numberBarVisible`. Tapping a candidate when `numberBarVisible == false` emits `[CommitText(candidateWithOptionalSpace)]` replacing the active composing span atomically (`EngineResult.candidates = emptyList()`). English appends `" "`; Burmese commits `candidate` verbatim.
- **ZWSP Normalization:** Before querying `BurmeseStarterWords` trie, strip `\u200B`; if stripped query is empty, return `emptyList()`. Returned candidates are stored/committed in clean canonical Myanmar Unicode without `\u200B`.
- **Password / Non-Composing Suppression:** Whenever `!editor.supportsComposing`, both engines emit `candidates = emptyList()` and never invoke `SetComposingText`.
- **Window Insets Ownership:** Only `ImeContainerView` consumes `WindowInsetsCompat.Type.navigationBars() or displayCutout()` bottom/side padding so `KeyboardView` does not double-pad.

### Security, Validation & Edge Cases
- **Clipboard Paste Safety:** `onPasteClipboard()` first finishes composing text so pasted content appends cleanly rather than wiping an active composing word, attempts `ic.performContextMenuAction(android.R.id.paste)` catching any Binder `RuntimeException`, and falls back to reading `ClipboardManager.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()`. If clipboard text is empty/null, it no-ops safely. After a paste, reset `SelectionSyncTracker` and call `activeEngine.onCursorMoved()` so stale cursor predictions or Burmese multi-tap windows do not misfire.
- **Settings Launch from IME Context:** `onOpenSettings()` launches `SettingsActivity` with `Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP` wrapped cleanly; no crash if launched while input view transitions.
- **UI-Only Actions Preserve Composing & Candidates:** Toggling Shift, Shift Lock, or Number Bar returns existing candidates (or re-evaluates `candidates` from `buffer.composingText` if `!supportsComposing` is false) rather than dropping active composing state or suggestions. Changing height preset in Settings never triggers composing reset (`PreferenceSyncPolicy.shouldResetComposing` remains limited to Burmese style and double-tap toggles).

## Build Plan
- [x] 1. Extend `:core-ime` contracts (`KeyCodes`, `InputAction`, `InputEngine.onCandidateSelected`, `SymbolKeymaps.row0LeftActionKeys`), add `PopupGridCalculator`/`PopupGridLayout`, and add `SuggestionProvider` + `PrefixTrieSuggestionProvider` *(satisfies AC-2, AC-3, AC-5)*.
- [x] 2. Build `ImeContainerView`, flat scrollable `CandidateBarView`, and `NumberBarView` (`42dp` in-place swap) in `:app`, migrating WindowInsets ownership and removing embedded Number Bar drawing from `KeyboardView` *(satisfies AC-4)*.
- [x] 3. Add `KeyboardHeightPreset` (`Compact` / `Bagan` / `Tall`) across `ImePreferences`, `PreferenceSyncPolicy`, `KeyboardTheme`, `KeyboardView` (`56dp` default, `4.5dp` total v-gap, landscape scaling), `SettingsStateController`, and Compose `SettingsScreen` *(satisfies AC-1)*.
- [x] 4. Upgrade `PopupOverlayController` and `KeyboardView` touch handling to render `PopupGridLayout` and perform `8dp`-slop 2D `(x, y)` drag hit-testing *(satisfies AC-2)*.
- [x] 5. Populate Row 0 Cols 0–3 in `:engine-en` and `:engine-my` keymaps, add `LatKwat` wordmark + Handwriting stylus + Paste Canvas painters, and wire `OpenSettings`, `ToggleHandwriting` (2 s Candidate Bar hint), and `PasteClipboard` (`performContextMenuAction` + `ClipboardManager` fallback) *(satisfies AC-3)*.
- [x] 6. Add offline `EnglishStarterWords` & `BurmeseStarterWords`, wire `SuggestionProvider` (with ZWSP stripping and `!supportsComposing` suppression) and `onCandidateSelected` across `EnglishEngine`, `BurmeseEngine`, and `LatKwatImeService` *(satisfies AC-5, AC-6)*.
- [x] 7. Add and update unit tests across `:core-ime`, `:engine-en`, `:engine-my`, and `:app`, and verify `./gradlew test assembleDebug` passes with all 36 Burmese tests intact *(satisfies AC-6, AC-7)*.

## Implementation Notes
- Used standard `interface SuggestionProvider` (rather than `fun interface`) so `suggest(prefix: String, limit: Int = DEFAULT_LIMIT)` compiles cleanly under Kotlin 2.0.
- Dispatched `ServiceActionCallbacks.onPasteClipboard()` immediately after `ic.endBatchEdit()` in `ImeActionExecutor` so `ic.performContextMenuAction(android.R.id.paste)` executes outside any active batch edit.

## Verification Checklist
### Build & Static Checks
- [x] `./gradlew test` passes cleanly across `:core-ime`, `:engine-en`, `:engine-my`, and `:app` (including all 36 `BurmeseReorderingEngineTest` cases untouched).
- [x] `./gradlew assembleDebug` builds `app/build/outputs/apk/debug/app-debug.apk` with zero errors.
- [x] `:core-ime`, `:engine-en`, and `:engine-my` remain pure Kotlin with zero `android.*` imports.

### System Integration & Wiring
- [x] `LatKwatImeService` attaches `ImeContainerView` (`42dp` top strip + `KeyboardView`) with single-owner navigation-bar/cutout insets and bidirectional `CandidateBarView` / `NumberBarView` / `KeyboardHeightPreset` wiring.
- [x] Candidate tap calls `InputEngine.onCandidateSelected(...)` and replaces the composing word cleanly via `ImeActionExecutor` + `SelectionSyncTracker`.
- [x] `SettingsScreen` height segmented control reads and persists `KeyboardHeightPreset` via `SettingsStateController` and resizes open `KeyboardView` live.

### Functional & Acceptance Checks
- [x] **AC-1:** Default portrait row height is `56dp` (`4.5dp` total v-gap), landscape scales `0.78×` (min `40dp`), and switching `Compact`/`Bagan`/`Tall` in Settings resizes the live IME without breaking composing text.
- [x] **AC-2:** `PopupGridCalculator` and `PopupOverlayController` lay out `.` (12 items → 2×6) and `a` (10 items → 6 bottom + 4 top), pre-select `items[0]` above the pressed key, clamp within screen/cutout edges, and hit-test 2D `(x, y)` coordinates past `8dp` slop.
- [x] **AC-3:** Row 0 Cols 0–3 across EN and MY render `LatKwat` (opens `SettingsActivity`), Handwriting Toggle (shows 2 s `"Handwriting coming soon"` hint), and Paste (context menu paste with `ClipboardManager` plain-text fallback).
- [x] **AC-4:** Toggling `#` swaps the `42dp` top strip cleanly between `CandidateBarView` and `NumberBarView` with zero keyboard height change and keeps the Number Bar visible until `#` is toggled off.
- [x] **AC-5:** Typing English or Burmese populates prefix-trie candidates live, Backspace updates candidates live, Space/Enter/punctuation commits composing text, tapping EN candidate commits `"$word "`, tapping MY candidate commits exact `"$word"`, and `!supportsComposing` fields emit `emptyList()` candidates.
- [x] **AC-6:** Burmese `\u200B` ZWSP carriers do not leak into trie lookups or committed candidates, and all 36 `bagan-spec.md` tests pass.
- [x] **AC-7:** New unit tests for `PopupGridCalculator`, `PrefixTrieSuggestionProvider`, EN/MY composing & candidate flows, Row 0 keymaps, and `KeyboardHeightPreset` pass under `./gradlew test`.
