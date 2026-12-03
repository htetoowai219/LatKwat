# Code Review: 02. Burmese Unicode Engine & Multi-Script Switching (`2026-12-03`)

- **Project Mode:** Prototype / MVP
- **Scope:** 27 files (uncommitted changes on `main`: 16 modified tracked files + 11 untracked source/plan files)
- **Reviewer:** Fresh read-only Staff Code Reviewer subagent (`research`)
- **Verdict:** Approve (all findings resolved & re-verified)

## Summary
Phase 02 cleanly introduces the pure-JVM `:engine-my` Burmese Unicode module, shared `:core-ime` `SymbolKeymaps`, and multi-script switching across `:app` with zero `android.*` leakage in engine modules, zero sensitive keystroke logging, and strong `bagan-spec.md` §4 test coverage. However, the review uncovered **1 confirmed Blocker** (typing `ဗ` after any `...ေ` syllable silently deletes the preceding syllable's `ေ` vowel, corrupting everyday words like `ရေဗူး` → `ရဗူး`) and **2 Major** Android IME lifecycle races in `LatKwatImeService` (`onUpdateSelection` and async `suppressSubtypeSync`) that should be fixed before merge.

## Blockers
### 🔴 `ဗ` (`U+1017`) Deletes the Preceding Syllable's `ေ` Vowel — `engine-my/src/main/kotlin/me/htetoowai/latkwat/engine/my/BurmeseReorderingEngine.kt:145-147`
- **Problem:** `if (style.swapThaway && ch == BA && c1 == THAWAY && c2 != ZWSP)` returns `BufferEdit(deleteBefore = 1, insertText = "ဗ")`. Because `c2 != ZWSP` matches *any* preceding consonant or medial (`ရ`, `လ`, `န`, `က`, etc.), typing `ဗ` (via double-tap `ေ[DT]`, Shift+`ေ`, or long-press popup) after any `...ေ` syllable deletes the previous syllable's `ေ`.
- **Impact:** Confirmed real-world Burmese data corruption in both composing and non-composing modes under Bagan and Thin Bone Gyi styles: `ရေဗူး` → `ရဗူး`, `လေဗွေ` → `လဗွေ`, `နေဗီ` → `နဗီ`, `ကေဗယ်` → `ကဗယ်`. The `bagan-spec.md` §3.3 Rule C-1 / §3.9 Note 2 guard was only needed in the reference APK for an unattached leading bare `ေ` left by its length-2 backspace quirk, which LatKwat already fixed by emitting `\u200Bေ`.
- **Suggested Fix:** Restrict line 145 to genuinely unattached bare `ေ` (`c2 == null`, or `!isConsonant(c2)` and not a Burmese medial `ျ/ြ/ွ/ှ`), and add regression tests for `ရေဗူး` and `လေဗွေ` (covering `ေ[DT]`, shifted/popup `ဗ`, composing, and non-composing).

## Major
### 🟠 `onUpdateSelection` Misses Multi-Tap Resets and Races Async `(-1, -1)` Callbacks — `app/src/main/kotlin/me/htetoowai/latkwat/ime/LatKwatImeService.kt:229-248`
- **Problem:**
  1. When `composingActive && candidatesStart == -1 && candidatesEnd == -1` (`:229-230`), the branch resets `actionExecutor` and exits the `if/else` chain without calling `activeEngine.onCursorMoved()` or `keyboardView?.cancelTransientInteractions()`, leaving `MultiTapTracker` armed across external cursor jumps or selections.
  2. During fast typing (e.g., Space finishing composing followed immediately by `ေ` starting a new `\u200Bေ` composing span), a delayed Binder `onUpdateSelection(..., -1, -1)` from Space can hit `:229` and clear `actionExecutor.composingText` while the editor still holds `\u200Bေ`, causing the next consonant to overwrite `\u200Bေ` and silently drop `ေ`.
  3. The fixed `120 ms` `EXTERNAL_CURSOR_MOVE_THRESHOLD_MS` (`:245`, `:424`) can fire prematurely on slower editors (WebView/Chromium/Compose), cancelling the `700 ms` double-tap window in non-composing fields.
- **Impact:** Can cause unintended double-tap deletion of unrelated text after tapping elsewhere in an editor, dropped `ေ`/`ြ` vowels under fast typing, or flaky `700 ms` double-tap in non-composing WebView/Compose fields.
- **Suggested Fix:** Always call `activeEngine.onCursorMoved()` on genuine cursor jumps/selections (including when composing clears externally), guard stale `(-1, -1)` resets against just-started local `SetComposingText` spans (e.g., track expected composing/selection transition or stamp `lastComposingStartUptimeMs`), and avoid relying solely on a tight `120 ms` wall-clock window for non-composing edits.

### 🟠 Async `suppressSubtypeSync` Guard Fails on Rapid Double-Switch — `app/src/main/kotlin/me/htetoowai/latkwat/ime/LatKwatImeService.kt:395-408`
- **Problem:** `syncSystemSubtype` sets `suppressSubtypeSync = true`, invokes async Binder IPC (`switchInputMethod` / `setInputMethodAndSubtype`), and immediately resets `suppressSubtypeSync = false` in `finally` before `onCurrentInputMethodSubtypeChanged` (`:268-276`) is delivered.
- **Impact:** On a rapid double-switch (`en → my → en` via Globe or Spacebar swipe) when both subtypes are enabled, the delayed first `my_MM` callback arrives while `activeEngineId == "en"`, passes both `suppressSubtypeSync` and `target.id == keyboardState.activeEngineId`, and snaps the keyboard and persisted `preferences.activeEngineId` back to `"my"` while cancelling active touch interactions.
- **Suggested Fix:** Replace the synchronous boolean with a `pendingSubtypeEngineId: String?` (or monotonic token/expiry) cleared once the matching subtype callback arrives.

## Minor & Nits
- 🟡 `engine-my/src/main/kotlin/me/htetoowai/latkwat/engine/my/BurmeseReorderingEngine.kt:128-134` — In `THIN_BONE_GYI`, typing `ေ` → `ြ` → `က` turns `\u200Bေ` into `\u200Bြေ` at `:129`, which `:148` (`if (style.swapYayit && ...)`) refuses to absorb on `က`, leaving stranded `\u200Bြေက`. Guard `:129` with `c1 == THAWAY && c2 != ZWSP` to match `bagan-spec.md` §3.3 B.
- 🟡 `engine-my/src/main/kotlin/me/htetoowai/latkwat/engine/my/BurmeseEngine.kt:257-265` — In composing mode when `buffer.composingText` is empty (e.g., cursor moved after an already-committed Burmese syllable), `computeInsertEdit` runs against `""` instead of `buffer.textBeforeCursor`, so typing `ာ` after committed `ခ` produces `ခာ` instead of `ခါ` and `ိ` after `ကု` produces `ကုိ` instead of `ကို`.
- 🟡 `app/src/main/kotlin/me/htetoowai/latkwat/ime/LatKwatImeService.kt:59-83` — `onSwitchEngine` omits `keyboardView?.cancelTransientInteractions()`, unlike `onCurrentInputMethodSubtypeChanged` (`:282`) and `onHideKeyboard` (`:86`), allowing held non-character pointers (e.g., Shift/Backspace repeat) to remain armed across an engine switch.
- 🟡 `engine-my/src/main/kotlin/me/htetoowai/latkwat/engine/my/BurmeseEngine.kt:115-123` & `:179-215` — `KeyCodes.NUM_BAR_EN` / `NUM_BAR_MY` does not call `multiTapTracker.reset()` (so `[DT key] → Number Bar toggle → [same DT key]` within 700 ms triggers double-tap replacement), and `onBackspace(isMultiTapReplace = true, ...)` ignores `isMultiTapReplace` in non-composing mode instead of emitting Smart Backspace.
- ⚪ `core-ime/src/main/kotlin/me/htetoowai/latkwat/core/EngineRegistry.kt:41` & `app/src/main/kotlin/me/htetoowai/latkwat/ime/LatKwatImeService.kt:387,391` — Use `.lowercase(Locale.ROOT)` instead of default-locale `.lowercase()` for locale tag normalization (consistent with `KeyboardView.kt:620`).
- ⚪ `engine-my/src/main/kotlin/me/htetoowai/latkwat/engine/my/BurmeseEngine.kt:251` — Gate `multiTapTracker.recordTap(...)` on `state.doubleTapEnabled` so the tracker stays cleared while double-tap is disabled.
- ⚪ `engine-my/src/test/kotlin/me/htetoowai/latkwat/engine/my/BurmeseReorderingEngineTest.kt:370` — Test name says `for cases 1 to 28` while testing 6 representative cases; rename or expand to the full Cases 1–28 matrix.

## Strengths
- **Clean pure-JVM architecture & decoupling:** `:engine-my` has zero Android imports and zero coupling to `:engine-en`; hoisting `SymbolKeymaps` to `:core-ime` and injecting timestamps via `EngineKeyEvent.eventTimeMs` keeps reordering and `700 ms` double-tap logic deterministic and fast to test.
- **Faithful keymap & Canvas polish:** `BurmeseKeymaps` matches `bagan-spec.md` §2.2 down to the `12% + 8×9.5% + 12%` Row 3 split and all 22 `[DT]` keys/popups; `KeyIconPainter.drawVirama` is allocation-free and crisp, and `KeyboardView` text auto-fitting + duplicate-hint suppression handle stacked Burmese Shift macros (`ဋ္ဌ`, `ဏ္ဍ`, `၎င်း`) cleanly.
- **Strong spec & security baseline:** `BurmeseReorderingEngineTest` asserts all 36 `bagan-spec.md` §4 cases by exact UTF-16 codepoints with zero sensitive keystroke/buffer logging anywhere in the codebase.

## Resolution (2026-12-03)
All 1 Blocker, 2 Majors, 4 Minors, and 3 Nits have been resolved and re-verified:
- **Blocker fixed (`BurmeseReorderingEngine.kt`):** Restricted the bare-`ေ` + `ဗ` rule so `ဗ` after a valid `...ေ` syllable preserves the preceding `ေ`; added regression tests for `ရေဗူး`, `လေဗွေ`, `နေဗီ`, and `ကြေဗ` across composing/non-composing and Bagan/Thin Bone Gyi modes, plus live `adb` typing verification of `ရေဗူး` on device `3309e25a`.
- **Majors fixed (`LatKwatImeService.kt`):** Added `SelectionSyncTracker` (reconciling expected local cursor positions across async `onUpdateSelection` and stale `(-1, -1)` callbacks) and `SubtypeSyncGuard` (preventing stale Binder `onCurrentInputMethodSubtypeChanged` callbacks on rapid `en ↔ my` switches), with dedicated unit tests in `LatKwatMultiScriptTest`.
- **Minors & Nits fixed:** Fixed Thin Bone Gyi `ေ → ြ → က` (`c2 != ZWSP`), composing mode `textBeforeCursor` fallback when `composingText` is empty, `cancelTransientInteractions()` on `onSwitchEngine`, `NUM_BAR_*` multi-tap reset, non-composing `onBackspace(isMultiTapReplace = true)`, `Locale.ROOT` normalization (`EngineRegistry`, `LatKwatImeService`), `doubleTapEnabled` gating on `recordTap`, and test naming.
- **Re-verification:** `./gradlew :core-ime:test :engine-en:test :engine-my:test :app:testDebugUnitTest :app:assembleDebug --rerun-tasks --console=plain` exited `0` (`47` tests total: `:core-ime` `5`, `:engine-en` `12`, `:engine-my` `18`, `:app` `12`; `0` failures/skipped), `grep -rn "import android\." core-ime/src engine-en/src engine-my/src` returned `ZERO_MATCHES`, and live `adb` test on `3309e25a` confirmed `ရေဗူး` with original Gboard IME restored.
