<div align="center">
  <img src="assets/latkwat-monogram-512px.png" width="84" alt="LatKwat Burmese monogram" />
  <h1>LatKwat</h1>
  <p>An offline-first Android keyboard for English, Burmese Unicode, and Japanese without fighting the layout.</p>
  <p>
    <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square" alt="Android 8.0+" />
    <img src="https://img.shields.io/badge/version-0.5.0-blue?style=flat-square" alt="Version 0.5.0" />
    <img src="https://img.shields.io/badge/network-opt--in%20only-lightgrey?style=flat-square" alt="Opt-in network only" />
  </p>
</div>

LatKwat is an offline-first Android keyboard (IME) with English QWERTY, natural-order Burmese Unicode, Japanese Romaji QWERTY and 12-Key Flick input, optional offline handwriting, and Frosted Glass or custom themes. No account, no telemetry, and nothing downloads unless you tap Download or Check for Updates yourself.

## Install

1. Download the latest APK (`LatKwat-v0.5.0.apk`) from [GitHub Releases](https://github.com/htetoowai219/LatKwat/releases) on your phone.
2. Open the APK and allow installs from your browser or file manager if Android prompts you.
3. Open **LatKwat**. On first launch, the two-step setup prompt walks you through enabling LatKwat in Android Input Method settings and selecting it as your active keyboard.
4. Tap **Test Keyboard** in the top bar to try typing right away.

While typing, tap the globe key, swipe on the spacebar, or use your configured quick-switch language pair to switch scripts. On Japanese, tap the top-row layout badge (`ローマ` / `フリック`) to toggle between Romaji QWERTY and 12-Key Flick.

## What it does

- **English QWERTY** (`Settings -> Languages -> English`): Shift, Caps Lock, 2D long-press symbol grids, `#12` / `{}_` / `123` symbol layers, **Double-Space Period**, and **Auto-Capitalize** (enabled by default for sentences and automatically disabled in URL, email, and password fields).
- **Burmese Unicode** (`Settings -> Languages -> Burmese`): three typing styles:
  - **Bagan Style** (default): type `ေ` and `ြ` before the consonant.
  - **Thin Bone Gyi**: type `ေ` before the consonant and `ြ` after.
  - **Standard Unicode**: type strictly in phonetic Unicode order.
  - Includes **Smart Backspace** (removes a full Burmese syllable instead of one code point), 700 ms double-tap shortcuts for alternate characters, and offline prefix-trie suggestions.
- **Japanese (Romaji QWERTY & 12-Key Flick)** (`Settings -> Languages -> Japanese`):
  - **QWERTY (Romaji):** direct romaji-to-kana composition with live candidate conversion.
  - **12-Key Flick (`フリック入力`):** 5-way directional kana flick popups, `小ﾞﾟ` dakuten/handakuten/small-kana cycling rings, intra-preedit cursor arrows (`←` / `→`), dynamic `変換` / `確定` keys, and single-step `Undo`.
  - **Mozc Kanji Pack (opt-in):** download the offline Kana-to-Kanji dictionary pack (`dict-ja-v1`) inside Japanese settings.
- **Opt-in offline handwriting**: continuous-stroke English, Burmese, and Japanese ink recognition powered by ML Kit Digital Ink with configurable auto-shift delay (`Fast`, `Normal`, `Slow`, `Off`). Recognition packs (~20 MB each) only download when you confirm in the **Languages** tab.
- **Themes, Frosted Glass & sizing** (`Themes` tab):
  - **Themes:** `System`, `Dark`, `Light`, `Frosted Dark`, `Frosted Light` (28 dp cross-window blur on Android 12+ / API 31+ with a `40%`–`90%` **Backdrop Opacity** slider and automatic opaque fallback), plus a `Custom` 6-color editor.
  - **Live Keyboard Preview:** pinned above settings with a **Light / Dark Backdrop** toggle when Frosted themes are active.
  - **Layout & Sizing:** discrete sliders for Keyboard Height (`Compact` / `Normal` / `Tall`), Key Font Size (`80%`–`130%`), and Bottom Padding (`0dp`–`48dp`), plus Show Key Borders and header `Reset`.
- **Typing helpers & updates** (`Settings` tab): toggle the `1–0` / `၁–၀` number bar, haptics, key sounds, and quick-switch language pair; open Settings or paste from the top utility bar; view offline **What's New** from the `v0.5.0` badge; or manually check for APK updates via `dl.htetoowai.me`.

## Not included yet

Full autocorrect, next-word prediction, emoji, GIFs, voice input, and Zawgyi remain out of scope for now.

## For developers

LatKwat is a Kotlin Android project with five Gradle modules:

| Module / Directory | Role |
|---|---|
| `app` | IME service, Canvas keyboard, flick popup & handwriting views, Compose 3-tab settings, DataStore custom themes, ML Kit Digital Ink, in-app APK updater, and dictionary pack downloader |
| `core-ime` | Engine contract, key & 5-way flick geometry models, shared symbol maps, popup grid math, and offline prefix-trie suggestions |
| `engine-en` | English QWERTY layouts, composing state, double-space period, and Auto-Capitalize policy |
| `engine-my` | Burmese vowel/medial reordering, typing styles, Smart Backspace, and double-tap logic |
| `engine-ja` | Japanese Romaji QWERTY & 12-Key Flick keymaps, kana modifier rings, composing buffer, and offline Mozc Kanji lookup |
| `scripts` | Python builder and tests (`build_mozc_dict.py`) for the `dict-ja-v1` Mozc Kanji dictionary pack |
| `worker` | Cloudflare Worker (`dl.htetoowai.me`) proxying GitHub Releases metadata and APK/dictionary downloads |

`core-ime`, `engine-en`, `engine-my`, and `engine-ja` are plain Kotlin/JVM modules with no `android.*` imports, so keyboard engines run in fast JVM unit tests without an emulator.

Requirements: JDK 17 and Android SDK 35 (`minSdk 26`). The Gradle wrapper is included.

```bash
./gradlew test              # 207 unique unit tests (318 total runs across debug & release)
./gradlew assembleDebug     # writes app/build/outputs/apk/debug/app-debug.apk
./gradlew installDebug      # install debug build on a connected device
```

Release builds read signing details from `keystore.properties` or the `LATKWAT_STORE_FILE`, `LATKWAT_STORE_PASSWORD`, `LATKWAT_KEY_ALIAS`, and `LATKWAT_KEY_PASSWORD` environment variables. Without them, `assembleRelease` produces an unsigned APK.
