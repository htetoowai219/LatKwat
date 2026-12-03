<div align="center">
  <h1>LatKwat</h1>
  <p>An Android keyboard for typing English and Burmese Unicode without fighting the layout.</p>
  <p>
    <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square" alt="Android 8.0+" />
    <img src="https://img.shields.io/badge/version-0.1.0-blue?style=flat-square" alt="Version 0.1.0" />
    <img src="https://img.shields.io/badge/network-none-lightgrey?style=flat-square" alt="No network permission" />
  </p>
</div>

LatKwat is a small offline keyboard (IME) for Android. It has a plain English QWERTY layout and a Burmese Unicode layout that reorders vowels and medials the way Burmese is actually written. No account, no ads, and the app does not request internet access.

## Install

1. Download [LatKwat-v0.1.0.apk](https://github.com/htetoowai219/LatKwat/releases/download/v0.1.0/LatKwat-v0.1.0.apk) on your phone.
2. Open the file and allow installs from your browser or file manager if Android asks.
3. Open **LatKwat** and follow the two steps: enable the keyboard in Android settings, then select it as the active input method.
4. Type in the test box on the same screen to check that the keyboard appears.

To switch between English and Burmese while typing, tap the globe key or swipe on the spacebar.

## What it does

- **English QWERTY** with Shift, Caps Lock, long-press symbols, and `#12` / `{}_` / `123` layers.
- **Burmese Unicode** with three typing styles:
  - **Bagan Style** (default): type `ေ` and `ြ` before the consonant.
  - **Thin Bone Gyi**: type `ေ` before the consonant and `ြ` after.
  - **Standard Unicode**: type strictly in phonetic Unicode order.
- **Smart Backspace** removes a whole Burmese syllable instead of one code point.
- **Double-tap shortcuts**: tap a Burmese key twice within 700 ms for its alternate character. Long-press still works.
- **Number bar** above the keys for `1–0` or `၁–၀`.
- **Haptics, key sounds, and light/dark/system theme**, changeable in the app.
- **URL and email bottom rows** with `.com`, `/`, and `@` within thumb reach.

## Not included yet

Word prediction, autocorrect, emoji, GIFs, voice input, and Zawgyi are out of scope for this version. LatKwat focuses on clean English and Burmese Unicode typing.

## For developers

LatKwat is a Kotlin Android project with four Gradle modules:

| Module | Role |
|---|---|
| `app` | IME service, Canvas keyboard view, Compose settings app |
| `core-ime` | Engine contract, key models, shared symbol maps |
| `engine-en` | English layouts and key handling |
| `engine-my` | Burmese reordering, typing styles, double-tap logic |

`core-ime` and both engine modules are plain Kotlin/JVM code with no `android.*` imports, so keyboard logic runs in unit tests without an emulator.

Requirements: JDK 17 and Android SDK 35. The Gradle wrapper is included.

```bash
./gradlew test          # 56 unit tests across all modules
./gradlew assembleDebug # writes app/build/outputs/apk/debug/app-debug.apk
./gradlew installDebug  # install on a connected device
```

The behavioral spec and test cases are in [`docs/bagan-spec.md`](docs/bagan-spec.md). The build roadmap is in [`docs/scope/SCOPE.md`](docs/scope/SCOPE.md).

Release builds read signing details from `keystore.properties` or the `LATKWAT_STORE_FILE`, `LATKWAT_STORE_PASSWORD`, `LATKWAT_KEY_ALIAS`, and `LATKWAT_KEY_PASSWORD` environment variables. Without them, the release build is unsigned.
