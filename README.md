<div align="center">
  <h1>LatKwat</h1>
  <p>An Android keyboard for typing English and Burmese Unicode without fighting the layout.</p>
  <p>
    <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square" alt="Android 8.0+" />
    <img src="https://img.shields.io/badge/version-0.3.0-blue?style=flat-square" alt="Version 0.3.0" />
    <img src="https://img.shields.io/badge/network-opt--in%20only-lightgrey?style=flat-square" alt="Opt-in network only" />
  </p>
</div>

LatKwat is an offline-first keyboard (IME) for Android. It offers English QWERTY, Burmese Unicode that reorders vowels and medials naturally, optional offline handwriting, and custom themes. No account, no ads, and nothing downloads unless you tap Download yourself.

## Install

1. Download the latest APK from [GitHub Releases](https://github.com/htetoowai219/LatKwat/releases) on your phone.
2. Open the file and allow installs from your browser or file manager if Android asks.
3. Open **LatKwat** and follow the two steps in the **Keyboard** tab: enable the keyboard in Android settings, then select it as the active input method.
4. Type in the test box at the bottom of the **Keyboard** tab to make sure the keyboard appears.

To switch between English and Burmese while typing, tap the globe key or swipe on the spacebar.

## What it does

- **English QWERTY** with Shift, Caps Lock, 2D long-press symbol grids, and `#12` / `{}_` / `123` layers.
- **Burmese Unicode** with three typing styles:
  - **Bagan Style** (default): type `ေ` and `ြ` before the consonant.
  - **Thin Bone Gyi**: type `ေ` before the consonant and `ြ` after.
  - **Standard Unicode**: type strictly in phonetic Unicode order.
- **Smart Backspace** removes a whole Burmese syllable instead of one code point.
- **Double-tap shortcuts**: tap a Burmese key twice within 700 ms for its alternate character. Long-press still works.
- **Word suggestions and number bar**: an offline suggestion strip sits above the keys and swaps to `1–0` or `၁–၀` when you tap `#`.
- **Quick top-row actions**: open Settings from the `LatKwat` button, switch to handwriting, or paste from your clipboard in one tap.
- **Opt-in offline handwriting**: write English or Burmese continuously with auto-shifting ink. Handwriting packs (~20 MB each) never download automatically—download or delete them anytime in the **Languages** tab.
- **Keyboard height and custom themes**: choose `Compact`, `Normal`, or `Tall` key height, pick `System`, `Dark`, `Light`, or `Custom` theme, and edit all 6 keyboard colors with a live preview.
- **Haptics, key sounds, and smart rows**: toggle touch feedback in **Keyboard** settings; URL and email fields add `.com`, `/`, and `@` within thumb reach.
- **3-tab Settings app**: adjust typing and appearance in **Keyboard**, manage languages and handwriting packs in **Languages**, and check version info, licenses, or send feedback in **About**.

## Not included yet

Full autocorrect, next-word prediction, emoji, GIFs, voice input, and Zawgyi are out of scope for now. Japanese input and downloadable language packs are planned for v0.4.0.

## For developers

LatKwat is a Kotlin Android project with four Gradle modules:

| Module | Role |
|---|---|
| `app` | IME service, Canvas keyboard & handwriting views, Compose 3-tab settings, DataStore custom themes, ML Kit Digital Ink (opt-in), language pack storage |
| `core-ime` | Engine contract, key models, shared symbol maps, popup grid math, offline prefix-trie suggestions |
| `engine-en` | English layouts, composing state, and key handling |
| `engine-my` | Burmese reordering, typing styles, Smart Backspace, and double-tap logic |

`core-ime` and both engine modules are plain Kotlin/JVM code with no `android.*` imports, so core keyboard logic runs in JVM unit tests without an emulator.

Requirements: JDK 17 and Android SDK 35. The Gradle wrapper is included.

```bash
./gradlew test          # 102 unit tests across all modules
./gradlew assembleDebug # writes app/build/outputs/apk/debug/app-debug.apk
./gradlew installDebug  # install on a connected device
```

Release builds read signing details from `keystore.properties` or the `LATKWAT_STORE_FILE`, `LATKWAT_STORE_PASSWORD`, `LATKWAT_KEY_ALIAS`, and `LATKWAT_KEY_PASSWORD` environment variables. Without them, the release build is unsigned.
