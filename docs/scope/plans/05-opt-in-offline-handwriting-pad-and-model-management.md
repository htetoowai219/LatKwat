# 05. Opt-In Offline Handwriting Pad & Model Management

- **Date:** 2026-12-03
- **Phase:** 05 — Opt-In Offline Handwriting Pad & Model Management
- **Project Mode:** Prototype / MVP
- **Build Approach:** Tracer Bullet
- **Status:** Verified
- **Stack & Libraries:** Kotlin 2.0.21, AGP 8.5.2, Gradle 8.7 (`minSdk 26`, `targetSdk 35`), ML Kit Digital Ink Recognition (`com.google.mlkit:digital-ink-recognition:19.0.0`, `:app` only), custom Android Canvas Views (`HandwritingPadView`, `HandwritingDownloadPromptView`), Jetpack Compose Material 3 (BOM `2024.10.01`), JUnit 4

## Summary
Adds strictly opt-in offline English (`"en"`) and Burmese (`"my"`) handwriting recognition to `:app` powered by ML Kit Digital Ink Recognition `19.0.0`, reusing Phase 04's `ImeContainerView.contentSlot` and shared `CandidateBarView`. Includes an inline IME download prompt when the active language pack is missing, a Canvas handwriting pad with a slim 4-button bottom bar and ~600 ms post-stroke auto-recognition, a Compose Settings **Handwriting Models** section, and a `v0.2.0` (`versionCode = 2`) version bump.

**Hard Invariant:** Zero automatic model downloads on install, Settings open, keyboard open, or language switch; `RemoteModelManager.download(...)` is triggered solely by explicit user clicks.

## Rationale & Trade-Offs
- **Chosen direction:** Keep ML Kit entirely in `:app` behind two narrow testable interfaces (`HandwritingModelManager`, `HandwritingRecognizerClient`) and a pure-logic `HandwritingSessionController` (`600 ms` debounce + stale-generation guard) so `:core-ime`, `:engine-en`, and `:engine-my` stay pure Kotlin with zero `android.*` imports and handwriting state transitions are JUnit-testable without Play Services.
- **Runner-up considered:** Auto-committing the top candidate immediately after 600 ms (or adding a 5th language button to the pad bottom bar). Skipped in favor of explicit tap-to-commit (plus Space/Enter auto-committing the top candidate and Backspace clearing ink first) and a 4-control bottom bar with Space horizontal swipe EN↔MY switching to keep editing predictable across raw/non-composing fields and keep pad chrome minimal.
- **Trade-off accepted:** No gesture recognition (`*-x-gesture`), no multi-line ink scrolling, and no Wi-Fi-only toggle in Settings; downloads use default `DownloadConditions.Builder().build()` (Wi-Fi or mobile data) because they are strictly user-initiated.

## Requirements & Acceptance Criteria
- **AC-1 (Zero Automatic Downloads):** Installing LatKwat, opening Settings, opening the keyboard, or switching between English and Burmese never invokes `RemoteModelManager.download(...)`.
- **AC-2 (Missing Model Inline Prompt):** Tapping Row 0 Col 2 Handwriting Toggle checks `isModelDownloaded` for the active language (`"en"` or `"my"`). If not downloaded, `ImeContainerView.contentSlot` shows `HandwritingDownloadPromptView` (`"Download [Language] handwriting pack (~20 MB)?"`) with **Download** and **Back to Keyboard** buttons, an indeterminate progress indicator while downloading, and an inline retry error state if download fails. On successful download, transitions directly into `HandwritingPadView`.
- **AC-3 (Canvas Ink & 600 ms Auto-Recognition):** When the active language model is downloaded, `HandwritingPadView` renders a flat-themed Canvas ink surface (matching `KeyboardView` height) with a subtle writing guide line. Drawing strokes schedules recognition after a `600 ms` post-stroke pause (reset on each new stroke), ignores stale async results via a monotonic generation counter, and populates up to 6 unique ranked candidates in the shared `42dp` `CandidateBarView` (suppressing `NumberBarView` while handwriting is active without mutating `preferences.numberBarVisible`).
- **AC-4 (Candidate Commit & Slim 4-Button Bottom Bar):**
  - Tapping a candidate chip commits `"$candidate "` in English or `"$candidate"` in Burmese and clears the canvas & candidates.
  - Slim `48dp` bottom bar contains 4 controls: **Keyboard Toggle** (returns to `KeyboardView`, clears ink/candidates), **Space** (commits top candidate if pending + space, or inserts space; horizontal swipe switches EN↔MY and re-checks download status without auto-downloading), **Backspace** (clears ink & candidates if strokes exist; otherwise deletes editor text via engine/IC), **Enter** (commits top candidate if pending + triggers Enter/IME action).
- **AC-5 (Compose Settings Model Management):** Settings includes a **Handwriting Models** section listing `English` and `Burmese` with live status (`Not installed (~20 MB)`, `Downloading…`, `Installed`, or `Download failed`) and **Download** / **Delete** (`deleteDownloadedModel`) actions, refreshing status on `onResume`.
- **AC-6 (Lifecycle Safety & Version Bump):** `onFinishInputView` / `onStartInputView` clear pending ink/candidates and return cleanly to keyboard mode; `onDestroy` cancels timers and closes the ML Kit recognizer. `app/build.gradle.kts` bumps `versionCode = 2` and `versionName = "0.2.0"`.
- **AC-7 (Tests & Module Hygiene):** `./gradlew test assembleDebug` passes with all 36 `bagan-spec.md` Burmese tests plus new unit tests for `HandwritingSessionController` and `HandwritingModelManager`; `:core-ime`, `:engine-en`, and `:engine-my` retain zero `android.*` imports.

## Technical Design

### Files & Module Layout
- `gradle/libs.versions.toml` — Add `mlkitDigitalInkRecognition = "19.0.0"` library entry. *(modified)*
- `app/build.gradle.kts` — Add `implementation(libs.mlkit.digital.ink.recognition)` and bump `versionCode = 2`, `versionName = "0.2.0"`. *(modified)*
- `app/src/main/kotlin/me/htetoowai/latkwat/handwriting/HandwritingLanguage.kt` — Maps engine IDs (`"en"`, `"my"`) to BCP-47 tags (`"en"`, `"my"`) and display name string resources. *(new)*
- `app/src/main/kotlin/me/htetoowai/latkwat/handwriting/HandwritingModelManager.kt` — `HandwritingModelStatus`, `HandwritingModelManager` interface, `HandwritingModelRegistry`, and `MlKitHandwritingModelManager` wrapping `RemoteModelManager`. *(new)*
- `app/src/main/kotlin/me/htetoowai/latkwat/handwriting/HandwritingRecognizerClient.kt` — `InkPoint`, `InkStroke`, `HandwritingRecognizerClient` interface, and `MlKitHandwritingRecognizerClient` wrapping `DigitalInkRecognizer` with `close()`. *(new)*
- `app/src/main/kotlin/me/htetoowai/latkwat/handwriting/HandwritingSessionController.kt` — Debounced recognition controller (`600 ms`), stroke buffer, monotonic `recognitionGeneration` guard, and candidate cap (top 6). *(new)*
- `app/src/main/kotlin/me/htetoowai/latkwat/ui/HandwritingPadView.kt` — Flat-themed Canvas ink drawing view + subtle guide line + slim `48dp` bottom bar (Keyboard Toggle, Space with swipe switch, Backspace, Enter). *(new)*
- `app/src/main/kotlin/me/htetoowai/latkwat/ui/HandwritingDownloadPromptView.kt` — Inline opt-in prompt inside `ImeContainerView.contentSlot` with Download / Back to Keyboard / progress / retry state. *(new)*
- `app/src/main/kotlin/me/htetoowai/latkwat/ui/ImeContainerView.kt` — Add `ImeSurfaceMode` (`KEYBOARD`, `HANDWRITING_PROMPT`, `HANDWRITING_PAD`) swapping `contentSlot` at matched height and forcing `CandidateBarView` visible during handwriting. *(modified)*
- `app/src/main/kotlin/me/htetoowai/latkwat/ime/LatKwatImeService.kt` — Replace handwriting placeholder hint with `isDownloaded` check, prompt/pad transitions, candidate commit, bottom-bar actions, and lifecycle cleanup. *(modified)*
- `app/src/main/kotlin/me/htetoowai/latkwat/settings/SettingsScreen.kt` — Add **Handwriting Models** section (`English`, `Burmese` status + Download / Delete actions). *(modified)*
- `app/src/main/kotlin/me/htetoowai/latkwat/settings/SettingsActivity.kt` — Wire `HandwritingModelManager` state/listener synchronization, refresh on `onResume`, and Download/Delete handlers. *(modified)*
- `app/src/main/res/values/strings.xml` — Strings for inline prompt, pad accessibility/labels, and Settings Handwriting Models section. *(modified)*
- `app/src/test/kotlin/me/htetoowai/latkwat/handwriting/HandwritingSessionControllerTest.kt` — JUnit 4 tests for 600 ms debounce, stale-generation drop, candidate cap, clear/backspace reset, and EN/MY commit formatting. *(new)*
- `app/src/test/kotlin/me/htetoowai/latkwat/handwriting/HandwritingModelManagerTest.kt` — JUnit 4 tests for zero auto-downloads, status transitions, concurrent download deduplication, error retry, and delete behavior. *(new)*

### Data Model / State Shape
- `HandwritingLanguage`: enum `ENGLISH(engineId = "en", bcp47Tag = "en", displayNameRes)`, `BURMESE(engineId = "my", bcp47Tag = "my", displayNameRes)`, plus `companion object { fun fromEngineId(id: String): HandwritingLanguage }`.
- `HandwritingModelStatus`: sealed interface / enum+error representing `UNKNOWN`, `NOT_INSTALLED`, `DOWNLOADING`, `INSTALLED`, and `ERROR(message: String?)`.
- `ImeSurfaceMode`: enum `KEYBOARD`, `HANDWRITING_PROMPT`, `HANDWRITING_PAD`.
- `InkPoint(x: Float, y: Float, timestampMs: Long)` and `InkStroke(points: List<InkPoint>)` — lightweight pure-Kotlin value types in `handwriting/` avoiding direct ML Kit coupling inside `HandwritingSessionController` and `HandwritingPadView`.
- `HandwritingSessionState(strokes: List<InkStroke>, candidates: List<String>, isRecognizing: Boolean, generation: Long)` managed by `HandwritingSessionController(debounceMs = 600L, maxCandidates = 6, scheduler, recognizer)`.

### Interface Surface
- `HandwritingModelManager`:
  - `checkStatus(language: HandwritingLanguage, onResult: (HandwritingModelStatus) -> Unit = {})`
  - `download(language: HandwritingLanguage, onStateChange: (HandwritingModelStatus) -> Unit = {})`
  - `delete(language: HandwritingLanguage, onComplete: (HandwritingModelStatus) -> Unit = {})`
  - `getCachedStatus(language: HandwritingLanguage): HandwritingModelStatus`
  - `addListener(listener: (HandwritingLanguage, HandwritingModelStatus) -> Unit)` / `removeListener(listener)`
  - Singleton `HandwritingModelRegistry.instance` shared between `LatKwatImeService` and `SettingsActivity` so downloads started in Settings reflect immediately in IME and vice versa.
- `HandwritingRecognizerClient`:
  - `recognize(language: HandwritingLanguage, strokes: List<InkStroke>, onSuccess: (List<String>) -> Unit, onFailure: (Throwable) -> Unit)`
  - `close()`
- `HandwritingPadView.Callbacks`:
  - `onStrokeCompleted(stroke: InkStroke)`
  - `onKeyboardToggle()`
  - `onSpaceTap()`
  - `onSpaceSwipeSwitch()`
  - `onBackspaceTap()`
  - `onEnterTap()`
- `HandwritingDownloadPromptView.Callbacks`:
  - `onDownloadClick()`
  - `onBackToKeyboardClick()`
- `SettingsScreen` additions:
  - `handwritingModels: Map<HandwritingLanguage, HandwritingModelStatus>`
  - `onDownloadHandwritingModel: (HandwritingLanguage) -> Unit`
  - `onDeleteHandwritingModel: (HandwritingLanguage) -> Unit`

### Value Sourcing & Key Invariants
- **Active handwriting language:** sourced from `keyboardState.activeEngineId` via `HandwritingLanguage.fromEngineId(...)`.
- **Installed status:** sourced from `RemoteModelManager.getInstance().isModelDownloaded(model)` on demand (Row 0 toggle tap, Space swipe in pad, Settings `onResume`).
- **Pad & prompt height:** sourced from `KeyboardView.computePreferredHeightPx(layout, heightPreset)` (or `keyboardView.measuredHeight` fallback) so swapping `ImeContainerView.contentSlot` produces zero height jump.
- **Candidate commit formatting:** EN commits `"$candidate "` (with trailing space); MY commits `"$candidate"` (exact), matching Phase 04 `EnglishEngine`/`BurmeseEngine` candidate commit behavior.
- **Zero auto-download invariant:** `RemoteModelManager.download(...)` may only be invoked inside `HandwritingModelManager.download(...)`, whose sole call sites are `HandwritingDownloadPromptView` Download click and `SettingsScreen` Download click.

### Security, Validation & Edge Cases
- **Model identifier resolution:** Guard `DigitalInkRecognitionModelIdentifier.fromLanguageTag(tag) == null` by surfacing an `ERROR` status cleanly rather than throwing.
- **Offline / Play Services failures:** Catch download failures in `addOnFailureListener`, transition to `ERROR`, and keep **Download** / **Retry** enabled.
- **Stale async recognition guard:** Monotonic `recognitionGeneration` incremented on new stroke, canvas clear, language switch, or session reset drops out-of-order recognizer callbacks.
- **Download deduplication:** Concurrent taps on Download for the same language are ignored while status is `DOWNLOADING`.
- **Multi-touch & swipe ergonomics on `HandwritingPadView`:** Track the active primary pointer for ink strokes (ignore secondary pointers so palm touches don't corrupt strokes); Space horizontal swipe (`>= 48dp`) matches `KeyboardView` Spacebar swipe behavior.

## Build Plan
- [x] 1. Add ML Kit Digital Ink 19.0.0 dependency (`gradle/libs.versions.toml`, `app/build.gradle.kts`) and bump app version to `v0.2.0` (`versionCode = 2`, `versionName = "0.2.0"`) *(satisfies AC-6)*
- [x] 2. Implement handwriting domain & ML Kit adapters (`HandwritingLanguage`, `HandwritingModelManager` + `MlKitHandwritingModelManager`, `HandwritingRecognizerClient` + `MlKitHandwritingRecognizerClient`, and pure-logic `HandwritingSessionController` with 600 ms debounce and stale-generation guard) *(satisfies AC-1, AC-3)*
- [x] 3. Build `HandwritingDownloadPromptView` and `HandwritingPadView` (Canvas ink + 4-button bottom bar with Space swipe), add `ImeSurfaceMode` to `ImeContainerView`, and wire `LatKwatImeService` (Row 0 toggle check, prompt/pad transitions, candidate commit, Space/Backspace/Enter handling, lifecycle cleanup) *(satisfies AC-1, AC-2, AC-3, AC-4, AC-6)*
- [x] 4. Add the **Handwriting Models** section to `SettingsScreen` and wire `HandwritingModelManager` status refresh, Download, and Delete actions in `SettingsActivity` + `strings.xml` *(satisfies AC-1, AC-5)*
- [x] 5. Add JUnit 4 tests (`HandwritingSessionControllerTest`, `HandwritingModelManagerTest`) and verify `./gradlew test assembleDebug` passes with all 36 `bagan-spec.md` Burmese tests and zero Android imports in pure-Kotlin modules *(satisfies AC-1, AC-3, AC-4, AC-7)*

## Implementation Notes
- ML Kit `com.google.mlkit:digital-ink-recognition:19.0.0` exposes its classes under `com.google.mlkit.vision.digitalink.recognition.*` (rather than the older `com.google.mlkit.vision.digitalink.*` package); imports in `HandwritingModelManager.kt` and `HandwritingRecognizerClient.kt` were aligned accordingly.
- Extracted `RemoteModelGateway` + `DefaultHandwritingModelManager` alongside `MlKitRemoteModelGateway` in `HandwritingModelManager.kt` so download gating, concurrency deduplication, and deletion state transitions are unit-tested without Play Services.
- Added `KeyIconPainter.drawKeyboard(...)` for the slim `48dp` handwriting bottom bar's Keyboard Toggle button.

## Verification Checklist
### Build & Static Checks
- [x] `./gradlew test assembleDebug` passes with 0 failures (all 36 `bagan-spec.md` Burmese tests + new handwriting unit tests pass; `app-debug.apk` builds cleanly with `versionCode = 2`, `versionName = "0.2.0"`).
- [x] `grep -rn "import android\." core-ime/src/ engine-en/src/ engine-my/src/` returns zero matches.

### System Integration & Wiring
- [x] `RemoteModelManager.download(...)` is reachable ONLY from `HandwritingDownloadPromptView` Download click and `SettingsScreen` Download click (zero calls in `onCreate`, `onStartInputView`, `onResume`, or engine switch).
- [x] `ImeContainerView` swaps `KeyboardView`, `HandwritingDownloadPromptView`, and `HandwritingPadView` cleanly in `contentSlot` at matched height and forces `CandidateBarView` visible while handwriting is active without mutating `preferences.numberBarVisible`.
- [x] `LatKwatImeService` closes the ML Kit recognizer in `onDestroy()` and clears ink/timers on `onFinishInputView`/`onStartInputView`.

### Functional & Acceptance Checks
- [x] **AC-1:** Fresh install, Settings launch, keyboard open, and EN↔MY switch trigger zero model downloads.
- [x] **AC-2:** Tapping Row 0 Handwriting Toggle with missing model displays `"Download [Language] handwriting pack (~20 MB)?"` with Download, Back to Keyboard, progress indicator, and error retry; successful download opens `HandwritingPadView`.
- [x] **AC-3:** Drawing on `HandwritingPadView` with downloaded EN or MY model triggers recognition after ~600 ms pause and populates ranked candidates in `CandidateBarView`; stale async results are dropped after new strokes or clear.
- [x] **AC-4:** Tapping a candidate commits `"$candidate "` (EN) or `"$candidate"` (MY) and clears canvas; Space/Enter commits top candidate + action; Backspace clears ink first then deletes text; Keyboard Toggle returns to keyboard; Space swipe switches EN↔MY and re-checks download state.
- [x] **AC-5:** Settings **Handwriting Models** section lists `English` and `Burmese` with accurate status (`Not installed` / `Downloading…` / `Installed`) and working **Download** and **Delete** (`deleteDownloadedModel`) actions.
