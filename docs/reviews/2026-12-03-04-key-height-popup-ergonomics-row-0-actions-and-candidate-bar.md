# Code Review: Phase 04 — Key Height, Popup Ergonomics, Row 0 Actions & Candidate Bar (`2026-12-03`)

- **Project Mode:** Prototype / MVP
- **Scope:** 37 files (uncommitted Phase 04 working-tree diff on `main`, excluding unrelated `skills-lock.json` and `.agents/skills/readme-writer/`)
- **Reviewer:** Fresh-eyes read-only Staff Code Reviewer subagent (`research`)
- **Verdict:** Approve with nits

## Summary
Phase 04 cleanly delivers all seven acceptance criteria across `:core-ime`, `:engine-en`, `:engine-my`, and `:app` while preserving the pure-Kotlin module boundary (zero `android.*` imports in `:core-ime`, `:engine-en`, `:engine-my`) and existing Burmese reordering and Smart Backspace behavior. No blockers or major defects were found; the items below are small edge-case polish and cleanup notes.

## Minor & Nits
- 🟡 `app/src/main/kotlin/me/htetoowai/latkwat/ui/NumberBarView.kt:115-125` — `onTouchEvent` handles `ACTION_UP` but not `ACTION_POINTER_UP`. If a second finger touches down while the first finger is held on a digit and the first finger lifts first, `pressedPointerId`/`pressedIndex` stay stuck highlighted and the digit tap is dropped until the next touch or `cancelTransientInteractions()`. Handle `ACTION_POINTER_UP` alongside `ACTION_UP` using `event.getX(event.actionIndex)` / `event.getY(event.actionIndex)`.
- 🟡 `app/src/main/kotlin/me/htetoowai/latkwat/ui/CandidateBarView.kt:102-107` — `onDetachedFromWindow()` clears `hintActive` and `hintDismissCallback` without resetting `statusHintView.visibility = GONE` and `scrollView.visibility = VISIBLE`. Calling `clearStatusHintInternal(notifyDismissed = false)` ensures the view cannot remain stuck on the hint state if detached without an explicit `clearStatusHint()`.
- 🟡 `app/src/main/kotlin/me/htetoowai/latkwat/ime/LatKwatImeService.kt:119-126` (with `app/src/main/kotlin/me/htetoowai/latkwat/ui/ImeContainerView.kt:163-167`) — If the user taps `#` to open the Number Bar during the 2 s `"Handwriting coming soon"` hint window, `syncTopStripVisibility()` keeps `NumberBarView` hidden until the timer expires (`showNumbers = numberBarVisible && !transientHintShowing`). Calling `imeContainerView?.clearStatusHint()` in `onToggleNumberBar` when `visible == true` makes `#` respond immediately.
- ⚪ `app/src/main/kotlin/me/htetoowai/latkwat/ime/LatKwatImeService.kt:50-51` — `private val keyboardView: KeyboardView?` is unused dead code (`onCreateInputView` accesses `ImeContainerView.keyboardView` directly inside `apply {}`).
- ⚪ `app/src/main/kotlin/me/htetoowai/latkwat/ui/KeyboardTheme.kt:24` — `rowHeightDp` is no longer read anywhere after `KeyboardHeightPreset.portraitRowHeightDp` took over row-height sizing.
- ⚪ `engine-my/src/main/kotlin/me/htetoowai/latkwat/engine/my/BurmeseStarterWords.kt:36,52` — `"နှစ်"` appears twice (harmless since `PrefixTrieSuggestionProvider` keeps the lower rank index, but worth deduplicating).
- ⚪ `app/src/main/kotlin/me/htetoowai/latkwat/ui/KeyIconPainter.kt:367,373` — `drawPaste` allocates two `RectF` instances during `onDraw` (matching existing `drawGlobe:121`); reusing a private `RectF` avoids per-frame allocations.

## Strengths
- **Clean pure-Kotlin geometry & trie design:** `PopupGridCalculator`/`PopupGridLayout` (`core-ime/.../PopupGridLayout.kt`) and `PrefixTrieSuggestionProvider` (`core-ime/.../PrefixTrieSuggestionProvider.kt`) are cleanly decoupled from Android, well-tested, and handle tricky cases like partial upper-row hit clamping, cutout padding, ASCII case preservation, and Myanmar `\u200B` ZWSP stripping.
- **Solid IME & InputConnection hygiene:** `ImeActionExecutor` defers `PasteClipboard` until immediately after `ic.endBatchEdit()` so `performContextMenuAction(android.R.id.paste)` runs outside any batch edit; `LatKwatImeService.onPasteClipboard()` safely wraps `ClipboardManager` fallback and resets `SelectionSyncTracker` + `onCursorMoved()` afterward; and `PreferenceSyncPolicy` preserves active composing text during live `KeyboardHeightPreset` changes.
- **Clean Phase 05 readiness:** `ImeContainerView` owns `WindowInsetsCompat` once (preventing double-padding in `KeyboardView`) and cleanly separates the `42dp` top strip (`CandidateBarView` ↔ `NumberBarView`) from the swappable `contentSlot`.
