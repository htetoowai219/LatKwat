# Scope: LatKwat

Modular, multi-script Android keyboard (IME) (`me.htetoowai.latkwat`) delivering clean English and Burmese Unicode (Bagan Style, Thin Bone Gyi, Standard Unicode) typing grounded in `docs/bagan-spec.md`, with pluggable engine interfaces ready for future scripts.

- **Project Mode:** Prototype / MVP — Fast working v1; solid pluggable IME core, English + Burmese Unicode, and minimal settings without Play Store ceremony (Cap: 2–4 phases)
- **Build Approach:** Tracer Bullet (Prove the full pluggable IME pipe end-to-end first, then plug in Burmese Unicode and the Settings app)
- **Reference Spec:** `docs/bagan-spec.md`
- **Tech Stack:** Kotlin 2.0.21 / AGP 8.5.2 / Gradle 8.7 Android (`minSdk 26`, `targetSdk 35`), 4-module split (`:app`, `:core-ime`, `:engine-en`, `:engine-my`), `InputMethodService`, custom Canvas `KeyboardView`, `SharedPreferences` (`ImePreferences`), JUnit 4, Jetpack Compose Material 3 (BOM 2024.10.01, Kotlin 2.0.21 Compose plugin, `activity-compose`)

## Non-Goals & Deferred
Out of scope for the current roadmap so phases stay focused (keep engine interfaces ready where noted):
- **Japanese Engine (`engine-ja`):** 12-key Flick, QWERTY Romaji, and KKC candidate bar — deferred to a later phase; `InputEngine` contract designed to support it cleanly.
- **Downloadable Language Packs:** JSON-defined keymaps/engines — deferred; engine/layout contracts designed to accept them later.
- **Word Prediction & Autocorrect:** Offline dictionaries and candidate suggestion bar — deferred out of MVP.
- **Voice Input (ASR):** Bottom-row mic key omitted in MVP so Spacebar stays at 50% width.
- **Emoji, Stickers/GIF, Zawgyi Converter, Clipboard & Utility Overlay:** Omitted from Row 0 and top strip to keep the MVP layout clean (retaining toggleable Number Bar `1–0` / `၁–၀` and Row 0 right-half punctuation/consonants).
- **Bloat & Monetization:** No ads, theme stores, or dictionary-update banners.

## At a Glance

| # | Phase | Status | Plan |
|---|---|---|---|
| 01 | Core IME Shell, Canvas KeyboardView & English Engine | Verified | [01-core-ime-shell-and-english-engine.md](plans/01-core-ime-shell-and-english-engine.md) |
| 02 | Burmese Unicode Engine & Multi-Script Switching | Verified | [02-burmese-unicode-engine-and-multi-script-switching.md](plans/02-burmese-unicode-engine-and-multi-script-switching.md) |
| 03 | Minimal Settings App & Live Preferences | Verified | [03-minimal-settings-app-and-live-preferences.md](plans/03-minimal-settings-app-and-live-preferences.md) |

---

## Phases

### 01. Core IME Shell, Canvas KeyboardView & English Engine · Verified
Scaffold the Android project and prove the full pluggable IME pipeline end-to-end: `InputEngine` contract, thin `InputMethodService` shell, custom Canvas `KeyboardView` (multi-touch rollover, key popups, long-press popup arrays, Shift `OFF → SHIFTED → CAPS_LOCK`, long-press Backspace repeat, flat dark/light theme), and `engine-en` (QWERTY, `#12 → {}_ → 123` symbol layers, clean MVP Row 0 with toggleable `1–0` Number Bar, URL/Email bottom rows, and non-composing fallback).
**Done when:** You can install LatKwat on Android, enable it, and type smoothly in English across standard, URL, email, and password/raw fields with working Shift/Caps Lock, symbol cycling, long-press popups, Backspace repeat, and the toggleable number bar.
- [x] Architect plan: `/architect Core IME Shell, Canvas KeyboardView & English Engine`
- [x] Build phase: `/develop Core IME Shell, Canvas KeyboardView & English Engine`
  - [x] Scaffold 3-module Gradle project (`:core-ime`, `:engine-en`, `:app`) and `:core-ime` contracts
  - [x] Wire Tracer Bullet IME shell (`LatKwatImeService`, `EditorContextMapper`, `ImeActionExecutor`, basic Canvas `KeyboardView`)
  - [x] Implement full `:engine-en` layouts (clean Row 0, QWERTY popups, URL/Email rows, `#12 → {}_ → 123`, Shift/Caps Lock)
  - [x] Add multi-touch rollover, preview & long-press popups, repeatable Backspace, collapsible `1–0` Number Bar, and flat dark/light theme
  - [x] Pass JUnit 4 tests and debug APK build
- [x] Verify phase: `/check verify Core IME Shell, Canvas KeyboardView & English Engine`
Plan: [01-core-ime-shell-and-english-engine.md](plans/01-core-ime-shell-and-english-engine.md) · Code: core-ime/, engine-en/, app/

### 02. Burmese Unicode Engine & Multi-Script Switching · Verified
Build the pure-Kotlin, zero-Android-dependency `engine-my` reordering state machine (Bagan Style default, Thin Bone Gyi, and Standard Unicode; ZWSP placeholder for `ေ`/`ြ`, medial/vowel reordering, auto tall-`ါ`, Patsint `္`, Kinzi `င်္`, toggleable 700 ms double-tap shortcuts, Smart Backspace, composing + non-composing pipelines) and wire it into the shell with Burmese Unicode keymaps (including `12% + 8 × 9.5% + 12%` Row 3 geometry, clean MVP Row 0 with toggleable `၁–၀` Number Bar, and URL/Email variants) plus Globe/Spacebar language switching.
**Done when:** All 36 Burmese reordering and Smart Backspace test cases in `docs/bagan-spec.md` pass in JUnit, and you can switch cleanly between English and Burmese Unicode via Globe or Spacebar across both composing and raw/password fields with toggleable double-tap shortcuts.
- [x] Architect plan: `/architect Burmese Unicode Engine & Multi-Script Switching`
- [x] Build phase: `/develop Burmese Unicode Engine & Multi-Script Switching`
  - [x] Extend `:core-ime` contracts, extract shared `SymbolKeymaps`, and register `:engine-my`
  - [x] Wire `:engine-my` Tracer Bullet, Spacebar swipe, `my_MM` subtype sync, auto-caps guard, and Burmese keycap rendering in `:app`
  - [x] Implement `BurmeseReorderingEngine` (Bagan, Thin Bone Gyi, Standard Unicode, Smart Backspace, composing + non-composing) and toggleable `700 ms` `MultiTapTracker`
  - [x] Complete `BurmeseKeymaps` (`12% + 8×9.5% + 12%` Row 3, 22 `[DT]` keys/popups, `၁–၀` Number Bar, URL/Email rows, `္` long-press `#12`)
  - [x] Pass all 36 `bagan-spec.md` JUnit tests + debug APK build
- [x] Verify phase: `/check verify Burmese Unicode Engine & Multi-Script Switching`
Plan: [02-burmese-unicode-engine-and-multi-script-switching.md](plans/02-burmese-unicode-engine-and-multi-script-switching.md) · Code: core-ime/, engine-en/, engine-my/, app/

### 03. Minimal Settings App & Live Preferences · Verified
Build the minimal Jetpack Compose Settings app and connect persisted preferences to the live IME: enable/switch IME setup guide, Burmese typing style toggle (Bagan Style / Thin Bone Gyi / Standard Unicode), Burmese double-tap shortcuts toggle (`pref_double_tap_enabled`), haptics and key-press sound toggles, flat light/dark/system theme selection, and an in-app test input box.
**Done when:** A fresh install guides you through enabling and selecting LatKwat, and changing typing style, double-tap shortcuts, haptics, sound, or theme takes effect immediately in the active keyboard and persists across restarts.
- [x] Architect plan: `/architect Minimal Settings App & Live Preferences`
- [x] Build phase: `/develop Minimal Settings App & Live Preferences`
  - [x] Enable Compose Material 3 in `:app`, add adaptive launcher icon & themes, and register `SettingsActivity` + `method.xml` `settingsActivity`
  - [x] Implement `ImeStatusChecker`, bidirectional `SettingsStateController`, and harden `LatKwatImeService` live preference sync
  - [x] Build Tracer Bullet `SettingsActivity`, flat `LatKwatSettingsTheme`, sticky bottom `TestInputBar`, and live Theme selector
  - [x] Complete `SettingsScreen` with auto-refreshing 2-step Setup Card and Burmese/Feedback/Number Bar controls
  - [x] Add JUnit 4 tests for status/state/sync and pass `./gradlew test assembleDebug`
- [x] Verify phase: `/check verify Minimal Settings App & Live Preferences`
Plan: [03-minimal-settings-app-and-live-preferences.md](plans/03-minimal-settings-app-and-live-preferences.md) · Code: app/, build.gradle.kts, gradle/libs.versions.toml
