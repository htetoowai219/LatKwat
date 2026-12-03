# Bagan Keyboard Clean-Room Behavioral Specification (English & Burmese Unicode)

**Status:** Clean-room static behavioral specification  
**Scope:** English (`qwerty`) and Burmese Unicode (`qwerty_uni`), including `#12` / `{}_` / `123` symbol layers, top strip / quick-action row, bottom row, reordering engine, double-tap shortcuts, and smart backspace.  
**Out of Scope:** Japanese (deferred to a later phase), Zawgyi, Shan, Mon, Karen, Thai, predictive dictionaries/language models, themes, stickers, ads, and voice recognition internals.

---

## 0. Provenance & Clean-Room Boundary

This specification was produced by clean-room static analysis without `adb` or runtime execution:

- **Target Artifact:** `com.bit.androsmart.kbinapp` v14.65 (SHA-256 `44c864d009459bd5756fa7a54e04238d33bd431588c91c0fe7fc465cbd233fc4`), inspected statically via REA + JADX (`jadx-headless-mcp` `0.8.0`).
- **Visual Reference Screenshots (`591 × 1280` px portrait, dark theme, Bagan Voice/ASR bottom row enabled):**
  1. `photo_2026-12-03_11-20-59.jpg` — Burmese Unicode **Shift** + Myanmar top number bar (`၁–၀`)
  2. `photo_2026-12-03_11-21-01.jpg` — Burmese Unicode **Normal** + empty/dark top strip
  3. `photo_2026-12-03_11-21-04.jpg` — Alt Symbols **`{}_`**
  4. `photo_2026-12-03_11-21-06.jpg` — Main Symbols **`#12`**
  5. `photo_2026-12-03_11-21-09.jpg` — English **Shift** + Latin top number bar (`1–0`)
  6. `photo_2026-12-03_11-21-11.jpg` — Burmese Unicode **Normal** + top quick-action/toolbar strip
- **Key REA Evidence IDs (Static Observations):**
  - Package & manifest: `ev_4d3951e40f0db2197e1f559e245fe80d9f805b1a3ba7f3e0310bfafb00166a33`
  - `com.bkb.BaganKeyboard` class & methods: `ev_34dd164597c44701ff8bb6d372da8817b5dd3f2aec7f70ad1b1fcd02bcf514db`
    - `I` (composing Myanmar insertion/reordering): `ev_a5214ab0fa30d57f4383781e94f94c091de0c47cf9329068e204dea6f22bd0e0`
    - `k` (`onKey` dispatch): `ev_9df0047ef8ee48f6c67caad03618be5516b0f9d2dd61b357cf245ce74d53c493`
    - `W` (special/negative keycodes): `ev_e40b9cf103895e1093de4eb58f24eb0becdd9c24040ae423641f7ddd2c7f8fde`
    - `D` (Myanmar smart backspace): `ev_855c1e0ca40908e280b6424acbf3fc797ca3ad8ad61401f17df591d1d138a2ee`
    - `C0` (non-composing Unicode Style): `ev_a3e033bdcf9be1710a7d7e9fd7a5e6e8003319b5aa29f7cd6ebd5d68c1f4f3b3`
    - `D0` (non-composing Bagan Style): `ev_1a445a9932a1485c94b290c44382f91d81864f12872cf5125fbdcbbf379b597e`
    - `E0` (non-composing Thin Bone Gyi Style): `ev_b6ebc8f7d2d6bc2dcec441c9220e9db5f3a7d5311f816079240abc61fc8e4684`
    - `L` (consonant predicate), `y0`/`z0` (swap helpers), `T` (preference defaults), `H` (shift state), `n`/`j` (multi-tap lifecycle)
  - `e4.w` (`KeyboardSwitcher` layer cycling): `ev_0328e05b1bf77bc30da9a6e1938fd7e2599d639a1d6e3635f246dbe447ee6a67`
  - `g4.p` & `e4.a` (pointer multi-tap / `shiftedCodes`): `ev_256dc709f4da721514a9184061f1d1df5e7db4536766f8e51d29f47da658eeb5`, `ev_c2aeb69ffa2481c55249ff2242076ca9aae6c602ff5a754e75343d948add207f`
- **Limitations:** Static analysis does not observe runtime execution; no proprietary source code, dictionary blobs, or binary assets are reproduced here.

---

## 1. Keyboard Geometry & Layer Navigation

### 1.1 Vertical Proportions & Grid Dimensions

Measured on `591 × 1280` px portrait screenshots (`default_key_height = 48dp`, `candidate_strip_height = 36dp`, `default_key_horizontal_gap = 1dp`, `default_key_vertical_gap = 2dp`; theme key gaps ~`1–3dp`):

| Keyboard Mode | Total Height (`591×1280`) | % of Screen Height | Top Strip Height | Key Rows | Rendered Row Pitch | Rendered Keycap Height / Gap |
|---|---:|---:|---:|---:|---:|---|
| **English QWERTY** | `470 px` | `36.7%` | `62 px` (`13.2%` of kbd) | 5 (Rows 0–4) | `~80 px` | `~70–72 px` cap / `~8–10 px` v-gap |
| **Burmese Unicode** | `470 px` | `36.7%` | `62 px` (`13.2%` of kbd) | 5 (Rows 0–4) | `~80 px` | `~70–72 px` cap / `~8–10 px` v-gap |
| **Main Symbols (`#12`)** | `390 px` | `30.5%` | `62 px` (`15.9%` of kbd) | 4 (Rows 0–3) | `~80 px` | `~70–71 px` cap / `~10 px` v-gap |
| **Alt Symbols (`{}_`)** | `390 px` | `30.5%` | `62 px` (`15.9%` of kbd) | 4 (Rows 0–3) | `~80 px` | `~70–71 px` cap / `~10 px` v-gap |

- **Horizontal Spacing:** Each `10%` nominal key slot occupies `~59.1 px` on a `591 px` viewport, rendered as an `~8.5%` (`~50 px`) rounded keycap centered inside its `10%` hit box (`~1.5%` visual horizontal spacing between adjacent keycaps, `~0.5%` outer edge padding).
- **Row 2 Stagger:** Both English and Burmese Unicode Row 2 (`a..l` / `ေ..း`) use a **`5%` left horizontal inset** (`android:horizontalGap="5%p"`), placing 9 × `10%` keys across `[5%..95%]` with a symmetrical `5%` right margin.
- **Row 3 Width Difference (English vs. Burmese Unicode):**
  - **English** has 7 letters (`z..m`), so Row 3 uses **`15%` Shift + 7 × `10%` + `15%` Backspace = `100%`** (9 keys).
  - **Burmese Unicode** has **8** keys (`ဖ..ယ`), so Row 3 narrows Shift/Backspace and letter keys to **`12%` Shift + 8 × `9.5%` + `12%` Backspace = `100%`** (10 keys).

### 1.2 Row Count & Key Width Weights (`%` of Keyboard Width)

Every row's nominal width weights sum to **`100%`**:

| Layout | Row | Role | Key Count | Width Weights (`%` of Width) | Total |
|---|---|---|---:|---|---:|
| **English (`qwerty`)** | Row 0 | Quick-Actions (5) + Punctuation (5) | 10 | `10, 10, 10, 10, 10, 10, 10, 10, 10, 10` | `100%` |
| | Row 1 | `q w e r t y u i o p` | 10 | `10 × 10` | `100%` |
| | Row 2 | `a s d f g h j k l` | 9 | `[5% gap] + 9 × 10 + [5% margin]` | `100%` |
| | Row 3 | `Shift` + `z x c v b n m` + `Backspace` | 9 | `15, 10, 10, 10, 10, 10, 10, 10, 15` | `100%` |
| | Row 4 | Bottom Row (ASR default / Non-ASR) | 6 / 5 | `15, 10, 10, 40, 10, 15` / `15, 10, 50, 10, 15` | `100%` |
| **Burmese Unicode (`qwerty_uni`)** | Row 0 | Quick-Actions (5) + Consonants (5) | 10 | `10, 10, 10, 10, 10, 10, 10, 10, 10, 10` | `100%` |
| | Row 1 | `ဆ တ န မ အ ပ က င သ စ` | 10 | `10 × 10` | `100%` |
| | Row 2 | `ေ ျ ိ ် ့ ြ ု ူ း` | 9 | `[5% gap] + 9 × 10 + [5% margin]` | `100%` |
| | Row 3 | `Shift` + `ဖ ထ ခ လ ဘ ည ာ ယ` + `Backspace` | 10 | `12, 9.5, 9.5, 9.5, 9.5, 9.5, 9.5, 9.5, 9.5, 12` | `100%` |
| | Row 4 | Bottom Row (ASR default / Non-ASR) | 6 / 5 | `15, 10, 10, 40, 10, 15` / `15, 10, 50, 10, 15` | `100%` |
| **Main Symbols (`#12`)** | Row 0 | Digits `1..0` | 10 | `10 × 10` | `100%` |
| | Row 1 | `! @ # $ % ^ & * ( )` | 10 | `10 × 10` | `100%` |
| | Row 2 | `...` + `" . : ? / - = +` + `Backspace` | 10 | `10 × 10` | `100%` |
| | Row 3 | Bottom Row (uses active language's bottom row) | 6 / 5 | `15, 10, 10, 40, 10, 15` / `15, 10, 50, 10, 15` | `100%` |
| **Alt Symbols (`{}_`)** | Row 0 | `ESC ~ ± × ÷ [ ] { } \|` | 10 | `10 × 10` | `100%` |
| | Row 1 | `Tab ¡ ¿ ♥ © ® ← ↑ ↓ →` | 10 | `10 × 10` | `100%` |
| | Row 2 | `...` + `` ` ° • \ _ < > `` + `Backspace` | 9 | `15, 10, 10, 10, 10, 10, 10, 10, 15` | `100%` |
| | Row 3 | Bottom Row (uses active language's bottom row) | 6 / 5 | `15, 10, 10, 40, 10, 15` / `15, 10, 50, 10, 15` | `100%` |

### 1.3 Top Strip & Row 0 Quick-Action / Symbol Row

#### A. Top Strip (`36dp` / `62 px` above the key grid)
The top strip has three mutually exclusive display states:
1. **Idle / Toolbar Mode** (shown in `11-21-11.jpg`): Displays left brand/menu icon, quick-feature/game icon, optional status/dictionary pill, optional clipboard-paste pill (`2.11` weight), and right promo/action slot (`0.3` weight).
2. **Candidate / Suggestion Mode**: When typing a composing word, displays word candidates horizontally (`CandidateView`).
3. **Number Bar Mode** (shown in `11-20-59.jpg` and `11-21-09.jpg`): Toggled by **Row 0 Col 4** (`-82` in English, `-83` in Burmese Unicode) when `show_num_bar_key = true` (default) and suggestions are enabled:
   - Displays **10 equal-width (`10%` each) numeral buttons** across the strip:
     - **English:** `1` `2` `3` `4` `5` `6` `7` `8` `9` `0` (`U+0031..U+0039, U+0030`)
     - **Burmese Unicode:** `၁` `၂` `၃` `၄` `၅` `၆` `၇` `၈` `၉` `၀` (`U+1041..U+1049, U+1040`)
   - Note: In `11-20-59.jpg`, the strip renders the 10 Myanmar digits evenly across `100%` width (`~8.6%` visible touch boxes).
   - **Fallback Popup Numpad:** If `show_num_bar_key = false` or suggestions are disabled, tapping Row 0 Col 4 opens a floating 4-row numeric keypad popup (`simple_numbers_pad` for English, `simple_numbers_mu` for Burmese Unicode).

#### B. Row 0 Quick-Action Keys (Cols 0–4, `10%` each, identical in EN & Burmese Unicode except Col 4)

| Col | Width | Keycode | Visual Icon | Tap Action | Long-Press |
|---:|---:|---:|---|---|---|
| 0 | `10%` | `8` (`key_code_converter`) | Circular arrows (`↻`) | Convert selected/buffer text between Zawgyi and Unicode | — |
| 1 | `10%` | `-917` | Sticker / peeled note | Toggle Sticker / GIF panel | — |
| 2 | `10%` | `-120` (`key_code_utility_keyboard`) | `+` inside cursor crossbars | Toggle Utility overlay (Copy, Cut, Paste, Select All, Cursor Arrows, Home/End, Split/Compact/Theme) | — |
| 3 | `10%` | `-187` (`key_code_quick_text_alt`) | Smiley face | Open Emoji keyboard | `-102` (Quick-Text popup) |
| 4 | `10%` | `-82` (EN) / `-83` (MU) | 3×4 keypad grid | Toggle Number Bar (`1–0` / `၁–၀`) or Numpad popup | — |

#### C. Row 0 Right Half (Cols 5–9, `10%` each)
- **English:** `?` `/` `!`, `@` `/` `&`, `'` `/` `"`, `(` `/` `#`, `)` `/` `%` (with numeric/fraction popups; see Section 2.1).
- **Burmese Unicode:** `ဏ` / `ဩ` (popup `ဪ`), `ရ` / `ဋ္ဌ`, `ဂ` / `ဏ္ဍ`, `ဝ` / `ဋ`, `ဟ` / `ဍ` (see Section 2.2).

### 1.4 Bottom-Row Layout & Editor-Mode Variants

Default configuration enables Bagan Voice (`_asr` layouts, 6 keys in Normal/IM/WithoutSearch, verified in all 6 screenshots). Non-ASR variants omit the Voice key and widen Space from `40%` to `50%`.

#### Normal / IM / Without-Search Modes (Standard)

| Col | Width | English (`_en_asr` / `_en`) | Burmese Unicode (`_mu_asr` / `_mu`) | Long-Press Action |
|---:|---:|---|---|---|
| 0 | `15%` | Globe / Language Switch (`-99`) | Globe / Language Switch (`-99`) | `-3` (Hide / Cancel keyboard) |
| 1 | `10%` | `#12` Symbols (`-2`) | **Virama / Patsint `္` (`U+1039` / `4153`)** (Shifted: `4153`) | — |
| 2 *(ASR only)* | `10%` | Voice Input (`-8`, mic icon) | Voice Input (`-8`, mic icon) | — |
| 3 *(or 2)* | `40%` *(50% non-ASR)* | Space (`32`), label `◄  English  ►` (or `{}_` in Symbols) | Space (`32`), label `◄  Unicode  ►` | `-451` (Spacebar swipe/long-press menu) |
| 4 *(or 3)* | `10%` | Period `.` (`46`) | Period `.` (`46`) | Popup: `, : ; - _ " ) ( · … ” „` |
| 5 *(or 4)* | `15%` | Enter / Action (`10`) | Enter / Action (`10`) | `-100` (Settings / Theme / IME picker) |

> **Critical Layout Note:** On Burmese Unicode, the bottom-row key at Col 1 (`10%`) is **Virama `္` (`U+1039`)**, NOT `#12` Symbols. When switching to `#12` Symbols from English, the bottom row remains English's (`15% Globe, 10% #12, 10% Mic, 40% Space, 10% ., 15% Enter`, shown in `11-21-04.jpg` and `11-21-06.jpg`). In `11-21-06.jpg`, the Spacebar label updates to `#12` while on the Main Symbols layer, and in `11-21-04.jpg` it updates to `{}_` while on Alt Symbols.

#### URL & Email Editor-Mode Variants (`_asr` / non-ASR)
- **URL Mode (English):** `15% Globe` | `10% :` (popup `?,;-`) | `10% /` (popup `~_+=$%&@`) | `30% Space` | `10% Domain (-9)` | `10% .` (popup `,:;-_"·…”„`) | `15% Enter`.
- **URL Mode (Burmese Unicode):** `15% Globe` | `10% ္ (U+1039)` | `10% Domain (-9)` | `40% Space` | `10% .` | `15% Enter` (Voice key omitted in URL mode to fit Domain key).
- **Email Mode (Both EN & Burmese Unicode):** `15% Globe` | `10% #12 (-2)` | `10% @` (popup `~_+=$%&`) | `30% Space` | `10% Domain (-9)` | `10% .` | `15% Enter`.
  - Default Domain (`-9`) outputs `.com`; popup provides `.net`, `.org`, `.gov`, `.edu`.

### 1.5 Shift & Symbol (`#12` / `{}_` / `123`) Layer State Machine

#### Shift State Machine (`-1` Shift, `-14` Shift Lock)
- **States:** `OFF` → `SHIFTED` (one-shot) → `CAPS_LOCK` (sticky).
- **Transitions:**
  - Tap Shift (`-1`) in `OFF`: enters `SHIFTED`. Typing any primary character automatically resets `SHIFTED → OFF` (unless `CAPS_LOCK`).
  - Double-tap Shift (or long-press / `-14`): toggles `CAPS_LOCK` (`f7087b = 2`).
  - Tap Shift in `SHIFTED` or `CAPS_LOCK`: returns to `OFF`.
- **Key Resolution under Shift:**
  - If `shiftedCodes` is defined on a key, `SHIFTED` / `CAPS_LOCK` emits `shiftedCodes[0]`; otherwise it falls back to `Character.toUpperCase(primaryCode)` (uppercase Latin `A–Z`).
  - On **English** Row 3, Shift + Backspace has `shiftedCodes = -7` (`key_code_delete_word`, routed to backspace handler `D`/`E`).
  - On **Burmese Unicode**, Shift activates the secondary consonant/vowel/macro layer (`ဩ, ဋ္ဌ, ဏ္ဍ, ဋ, ဍ, ဈ, ဎ, ဣ, ၎င်း, ဤ, ၌, ဿ, ၍, ဥ, ဧ, ဗ, ှ, ီ, ွ, ံ, ဲ, ဒ, ဓ, ၏, ဇ, ဌ, ဃ, ဠ, ၊, ဉ, ါ, ။`).

#### Symbol Layer State Machine (`-2` Symbols, `-6` Alt)
- **Alphabet → `#12` Main Symbols:** Tap `#12` (`-2`) enters Symbol Layer `0` (`symbols.xml`, label `#12`).
- **Cycling within Symbols Mode:**
  - Tapping `#12` (`-2`) while already in Symbols mode advances `index = (index + 1) mod 3` (`cycle_all_symbols = true` default):
    - `0` (`#12` Main Symbols, `symbols.xml`) → `1` (`{}_` Alt Symbols, `symbols_alt.xml`) → `2` (`123` Numpad/Punctuation, `simple_alt_numbers.xml`) → `0` (`#12`).
  - Tapping `...` (`-6`, Row 2 Col 0 on `#12` and `{}_`) toggles directly between `0 (#12) ↔ 1 ({}_)` (and from `2 (123)` returns to `0 (#12)`).
- **Returning to Alphabet:**
  - Tap Globe (`-99`) → returns to active Alphabet keyboard.
  - Tap Space (`32`) or Enter (`10`) while in Symbols mode → emits Space/Enter and automatically switches back to Alphabet (`switch_keyboard_on_space = true` default).

---

## 2. Complete English & Burmese Unicode Keymaps

> **Notation:** `[DT]` = Double-tap secondary code (`codes[1]`, triggered within `700 ms` multi-tap timeout). `Shift` = `shiftedCodes` (if omitted on a Latin letter, uppercase `A–Z` is used). `Popup` = exact ordered `popupCharacters` array shown on long-press.

### 2.1 English QWERTY (`qwerty.xml` + `ext_kbd_bottom_row_en_asr.xml`)

#### Row 0 (Quick-Action & Punctuation — `10%` each)

| Col | Width | Primary | Shift | Long-Press / Popup Array (Ordered) | Hint |
|---:|---:|---|---|---|---|
| 0 | `10%` | `Converter` (`8`) | — | — | ` ` |
| 1 | `10%` | `Stickers` (`-917`) | — | — | — |
| 2 | `10%` | `Utility` (`-120`) | — | — | — |
| 3 | `10%` | `Emoji` (`-187`) | — | Long-press code: `-102` (Quick-Text) | — |
| 4 | `10%` | `Number Bar / Pad` (`-82`) | — | — | — |
| 5 | `10%` | `?` (`U+003F`) | `!` (`U+0021`) | `½` (`U+00BD`), `²` (`U+00B2`), `¼` (`U+00BC`), `¾` (`U+00BE`), `^` (`U+005E`), `!` (`U+0021`) | `!` |
| 6 | `10%` | `@` (`U+0040`) | `&` (`U+0026`) | `&` (`U+0026`), `¼` (`U+00BC`), `¾` (`U+00BE`), `⅓` (`U+2153`), `⅔` (`U+2154`), `³` (`U+00B3`) | `&` |
| 7 | `10%` | `'` (`U+0027`) | `"` (`U+0022`) | `*` (`U+002A`), `⅛` (`U+215B`), `⅜` (`U+215C`), `⅞` (`U+215E`) | `"` |
| 8 | `10%` | `(` (`U+0028`) | `#` (`U+0023`) | `#` (`U+0023`), `¼` (`U+00BC`), `¾` (`U+00BE`) | `#` |
| 9 | `10%` | `)` (`U+0029`) | `%` (`U+0025`) | `%` (`U+0025`), `°` (`U+00B0`) | `%` |

#### Row 1 (`10%` each)

| Col | Width | Primary | Shift | Long-Press Popup Array (Ordered) | Hint |
|---:|---:|---|---|---|---|
| 0 | `10%` | `q` (`U+0071`) | `Q` (`U+0051`) | — | — |
| 1 | `10%` | `w` (`U+0077`) | `W` (`U+0057`) | — | — |
| 2 | `10%` | `e` (`U+0065`) | `E` (`U+0045`) | `è` (`U+00E8`), `é` (`U+00E9`), `ê` (`U+00EA`), `ë` (`U+00EB`), `ę` (`U+0119`), `ē` (`U+0113`), `€` (`U+20AC`) | `è` |
| 3 | `10%` | `r` (`U+0072`) | `R` (`U+0052`) | `ř` (`U+0159`) | — |
| 4 | `10%` | `t` (`U+0074`) | `T` (`U+0054`) | `ț` (`U+021B`) | — |
| 5 | `10%` | `y` (`U+0079`) | `Y` (`U+0059`) | `ý` (`U+00FD`), `ÿ` (`U+00FF`) | — |
| 6 | `10%` | `u` (`U+0075`) | `U` (`U+0055`) | `ù` (`U+00F9`), `ú` (`U+00FA`), `û` (`U+00FB`), `ü` (`U+00FC`), `ŭ` (`U+016D`), `ű` (`U+0171`), `ū` (`U+016B`) | `ū` |
| 7 | `10%` | `i` (`U+0069`) | `I` (`U+0049`) | `ì` (`U+00EC`), `í` (`U+00ED`), `î` (`U+00EE`), `ï` (`U+00EF`), `ł` (`U+0142`), `ī` (`U+012B`) | `ì` |
| 8 | `10%` | `o` (`U+006F`) | `O` (`U+004F`) | `ò` (`U+00F2`), `ó` (`U+00F3`), `ô` (`U+00F4`), `õ` (`U+00F5`), `ö` (`U+00F6`), `ø` (`U+00F8`), `ő` (`U+0151`), `œ` (`U+0153`), `ō` (`U+014D`) | `ö` |
| 9 | `10%` | `p` (`U+0070`) | `P` (`U+0050`) | `%` (`U+0025`), `π` (`U+03C0`) | — |

#### Row 2 (`5%` left inset + 9 × `10%` + `5%` right margin)

| Col | Width | Primary | Shift | Long-Press Popup Array (Ordered) | Hint |
|---:|---:|---|---|---|---|
| 0 | `10%` *(+5% gap)* | `a` (`U+0061`) | `A` (`U+0041`) | `@` (`U+0040`), `à` (`U+00E0`), `á` (`U+00E1`), `â` (`U+00E2`), `ã` (`U+00E3`), `ä` (`U+00E4`), `å` (`U+00E5`), `æ` (`U+00E6`), `ą` (`U+0105`), `ă` (`U+0103`) | `@` |
| 1 | `10%` | `s` (`U+0073`) | `S` (`U+0053`) | `$` (`U+0024`), `ß` (`U+00DF`), `ś` (`U+015B`), `ŝ` (`U+015D`), `š` (`U+0161`), `ș` (`U+0219`) | `$` |
| 2 | `10%` | `d` (`U+0064`) | `D` (`U+0044`) | `đ` (`U+0111`) | — |
| 3 | `10%` | `f` (`U+0066`) | `F` (`U+0046`) | `^` (`U+005E`), `&` (`U+0026`) | `^ &` |
| 4 | `10%` | `g` (`U+0067`) | `G` (`U+0047`) | `` ` `` (`U+0060`), `°` (`U+00B0`), `ĝ` (`U+011D`) | `` ` ° `` |
| 5 | `10%` | `h` (`U+0068`) | `H` (`U+0048`) | `_` (`U+005F`), `~` (`U+007E`), `ĥ` (`U+0125`) | `_ ~` |
| 6 | `10%` | `j` (`U+006A`) | `J` (`U+004A`) | `\` (`U+005C`), `\|` (`U+007C`), `ĵ` (`U+0135`) *(XML `\\\|ĵ`; note `\\` represents escaped literal `\` in Android XML)* | `\ \|` |
| 7 | `10%` | `k` (`U+006B`) | `K` (`U+004B`) | `[` (`U+005B`), `{` (`U+007B`) | `[` |
| 8 | `10%` | `l` (`U+006C`) | `L` (`U+004C`) | `£` (`U+00A3`), `}` (`U+007D`), `]` (`U+005D`) | `]` |

#### Row 3 (`15%`, 7 × `10%`, `15%`)

| Col | Width | Primary | Shift | Long-Press Popup Array (Ordered) | Hint |
|---:|---:|---|---|---|---|
| 0 | `15%` | `Shift` (`-1`, sticky) | `Caps Lock` (`-14`) | — | — |
| 1 | `10%` | `z` (`U+007A`) | `Z` (`U+005A`) | `/` (`U+002F`), `÷` (`U+00F7`), `ż` (`U+017C`), `ž` (`U+017E`), `ź` (`U+017A`) | `/` |
| 2 | `10%` | `x` (`U+0078`) | `X` (`U+0058`) | `*` (`U+002A`), `·` (`U+00B7`), `×` (`U+00D7`) | `*` |
| 3 | `10%` | `c` (`U+0063`) | `C` (`U+0043`) | `-` (`U+002D`), `ç` (`U+00E7`), `ć` (`U+0107`), `ĉ` (`U+0109`), `č` (`U+010D`) | `−` |
| 4 | `10%` | `v` (`U+0076`) | `V` (`U+0056`) | `+` (`U+002B`), `±` (`U+00B1`) | `+` |
| 5 | `10%` | `b` (`U+0062`) | `B` (`U+0042`) | `=` (`U+003D`) | — |
| 6 | `10%` | `n` (`U+006E`) | `N` (`U+004E`) | `<` (`U+003C`), `ñ` (`U+00F1`), `ń` (`U+0144`) | `<` |
| 7 | `10%` | `m` (`U+006D`) | `M` (`U+004D`) | `>` (`U+003E`), `µ` (`U+00B5`) | `>` |
| 8 | `15%` | `Backspace` (`-5`, repeatable) | `-7` (`key_code_delete_word`) | — | — |

#### Row 4 (Bottom Row — ASR Default 6 Keys / Non-ASR 5 Keys)

| Col | Width | Key | Code | Long-Press / Popup |
|---:|---:|---|---|---|
| 0 | `15%` | `Language / Globe` | `-99` | Long-press `-3` (Cancel/Hide) |
| 1 | `10%` | `#12` (Symbols) | `-2` | — |
| 2 | `10%` | `Voice` *(omitted if non-ASR)* | `-8` | — |
| 3 | `40%` *(50% non-ASR)* | `Space` (`◄  English  ►`) | `32` (`U+0020`) | Long-press `-451` |
| 4 | `10%` | `.` | `46` (`U+002E`) | Popup: `,` (`U+002C`), `:` (`U+003A`), `;` (`U+003B`), `-` (`U+002D`), `_` (`U+005F`), `"` (`U+0022`), `)` (`U+0029`), `(` (`U+0028`), `·` (`U+00B7`), `…` (`U+2026`), `”` (`U+201D`), `„` (`U+201E`) |
| 5 | `15%` | `Enter` | `10` (`U+000A`) | Long-press `-100` (Settings) |

---

### 2.2 Burmese Unicode (`qwerty_uni.xml` + `ext_kbd_bottom_row_mu_asr.xml`)

> **Important:** Every key with a `[DT]` code has `codes="[primary],[secondary]"` in XML. Double-tapping the key within `700 ms` deletes the primary character and emits the secondary character. On Burmese Unicode, `popupCharacters` holds **1** character on every `[DT]` key (matching the Shift/Hint character).

#### Row 0 (Quick-Action & Consonants — `10%` each)

| Col | Width | Primary | Double-Tap `[DT]` | Shift | Long-Press Popup | Hint |
|---:|---:|---|---|---|---|---|
| 0 | `10%` | `Converter` (`8`) | — | — | — | ` ` |
| 1 | `10%` | `Stickers` (`-917`) | — | — | — | — |
| 2 | `10%` | `Utility` (`-120`) | — | — | — | — |
| 3 | `10%` | `Emoji` (`-187`) | — | — | Long-press `-102` (Quick-Text) | — |
| 4 | `10%` | `Number Bar / Pad` (`-83`) | — | — | — | — |
| 5 | `10%` | `ဏ` (`U+100F`) | `ဪ` (`U+102A`) | `ဩ` (`U+1029`) | `ဪ` (`U+102A`) | `ဪ` |
| 6 | `10%` | `ရ` (`U+101B`) | — | `ဋ္ဌ` *(macro `4500` → `U+100B U+1039 U+100C`)* | — | ` ` |
| 7 | `10%` | `ဂ` (`U+1002`) | — | `ဏ္ဍ` *(macro `4501` → `U+100F U+1039 U+100D`)* | — | ` ` |
| 8 | `10%` | `ဝ` (`U+101D`) | `ဋ` (`U+100B`) | `ဋ` (`U+100B`) | `ဋ` (`U+100B`) | `ဋ` |
| 9 | `10%` | `ဟ` (`U+101F`) | `ဍ` (`U+100D`) | `ဍ` (`U+100D`) | `ဍ` (`U+100D`) | `ဍ` |

#### Row 1 (`10%` each)

| Col | Width | Primary | Double-Tap `[DT]` | Shift | Long-Press Popup | Hint |
|---:|---:|---|---|---|---|---|
| 0 | `10%` | `ဆ` (`U+1006`) | `ဈ` (`U+1008`) | `ဈ` (`U+1008`) | `ဈ` (`U+1008`) | `ဈ` |
| 1 | `10%` | `တ` (`U+1010`) | — | `ဎ` (`U+100E`) | — | ` ` |
| 2 | `10%` | `န` (`U+1014`) | — | `ဣ` (`U+1023`) | — | ` ` |
| 3 | `10%` | `မ` (`U+1019`) | — | `၎င်း` *(macro `4502` → `U+104E U+1004 U+103A U+1038`)* | — | ` ` |
| 4 | `10%` | `အ` (`U+1021`) | — | `ဤ` (`U+1024`) | — | ` ` |
| 5 | `10%` | `ပ` (`U+1015`) | — | `၌` (`U+104C`) | — | ` ` |
| 6 | `10%` | `က` (`U+1000`) | `ဿ` (`U+103F`) | `ဿ` (`U+103F`) | `ဿ` (`U+103F`) | `ဿ` |
| 7 | `10%` | `င` (`U+1004`) | — | `၍` (`U+104D`) | — | ` ` |
| 8 | `10%` | `သ` (`U+101E`) | `ဥ` (`U+1025`) | `ဥ` (`U+1025`) | `ဥ` (`U+1025`) | `ဥ` |
| 9 | `10%` | `စ` (`U+1005`) | — | `ဧ` (`U+1027`) | — | `၏ၖ` *(in XML; not shown on cap)* |

#### Row 2 (`5%` left inset + 9 × `10%` + `5%` right margin)

| Col | Width | Primary | Double-Tap `[DT]` | Shift | Long-Press Popup | Hint |
|---:|---:|---|---|---|---|---|
| 0 | `10%` *(+5% gap)* | `ေ` (`U+1031`) | `ဗ` (`U+1017`) | `ဗ` (`U+1017`) | `ဗ` (`U+1017`) | `ဗ` |
| 1 | `10%` | `ျ` (`U+103B`) | `ှ` (`U+103E`) | `ှ` (`U+103E`) | `ှ` (`U+103E`) | `ှ` |
| 2 | `10%` | `ိ` (`U+102D`) | `ီ` (`U+102E`) | `ီ` (`U+102E`) | `ီ` (`U+102E`) | `ီ` |
| 3 | `10%` | `်` (`U+103A`) | `ွ` (`U+103D`) | `ွ` (`U+103D`) | `ွ` (`U+103D`) | `ွ` |
| 4 | `10%` | `့` (`U+1037`) | `ံ` (`U+1036`) | `ံ` (`U+1036`) | `ံ` (`U+1036`) | `ံ` |
| 5 | `10%` | `ြ` (`U+103C`) | `ဲ` (`U+1032`) | `ဲ` (`U+1032`) | `ဲ` (`U+1032`) | `ဲ` |
| 6 | `10%` | `ု` (`U+102F`) | `ဒ` (`U+1012`) | `ဒ` (`U+1012`) | `ဒ` (`U+1012`) | `ဒ` |
| 7 | `10%` | `ူ` (`U+1030`) | `ဓ` (`U+1013`) | `ဓ` (`U+1013`) | `ဓ` (`U+1013`) | `ဓ` |
| 8 | `10%` | `း` (`U+1038`) | — | `၏` (`U+104F`) | — | `""` |

#### Row 3 (`12%` + 8 × `9.5%` + `12%`)

| Col | Width | Primary | Double-Tap `[DT]` | Shift | Long-Press Popup | Hint |
|---:|---:|---|---|---|---|---|
| 0 | `12%` | `Shift` (`-1`, sticky) | — | `Shift Lock` (`-14`) | — | — |
| 1 | `9.5%` | `ဖ` (`U+1016`) | `ဇ` (`U+1007`) | `ဇ` (`U+1007`) | `ဇ` (`U+1007`) | `ဇ` |
| 2 | `9.5%` | `ထ` (`U+1011`) | `ဌ` (`U+100C`) | `ဌ` (`U+100C`) | `ဌ` (`U+100C`) | `ဌ` |
| 3 | `9.5%` | `ခ` (`U+1001`) | `ဃ` (`U+1003`) | `ဃ` (`U+1003`) | `ဃ` (`U+1003`) | `ဃ` |
| 4 | `9.5%` | `လ` (`U+101C`) | `ဠ` (`U+1020`) | `ဠ` (`U+1020`) | `ဠ` (`U+1020`) | `ဠ` |
| 5 | `9.5%` | `ဘ` (`U+1018`) | `၊` (`U+104A`) | `၊` (`U+104A`) | `၊` (`U+104A`) | `၊` |
| 6 | `9.5%` | `ည` (`U+100A`) | `ဉ` (`U+1009`) | `ဉ` (`U+1009`) | `ဉ` (`U+1009`) | `ဉ` |
| 7 | `9.5%` | `ာ` (`U+102C`) | `ါ` (`U+102B`) | `ါ` (`U+102B`) | `ါ` (`U+102B`) | `ါ` |
| 8 | `9.5%` | `ယ` (`U+101A`) | `။` (`U+104B`) | `။` (`U+104B`) | `။` (`U+104B`) | `။` |
| 9 | `12%` | `Backspace` (`-5`, repeatable) | — | — | — | — |

#### Row 4 (Bottom Row — ASR Default 6 Keys / Non-ASR 5 Keys)

| Col | Width | Key | Code | Shift | Long-Press / Popup |
|---:|---:|---|---|---|---|
| 0 | `15%` | `Language / Globe` | `-99` | — | Long-press `-3` (Cancel/Hide) |
| 1 | `10%` | `္` *(Virama / Patsint)* | `U+1039` (`4153`) | `U+1039` (`4153`) | — |
| 2 | `10%` | `Voice` *(omitted if non-ASR)* | `-8` | — | — |
| 3 | `40%` *(50% non-ASR)* | `Space` (`◄  Unicode  ►`) | `32` (`U+0020`) | — | Long-press `-451` |
| 4 | `10%` | `.` | `46` (`U+002E`) | — | Popup: `,` (`U+002C`), `:` (`U+003A`), `;` (`U+003B`), `-` (`U+002D`), `_` (`U+005F`), `"` (`U+0022`), `)` (`U+0029`), `(` (`U+0028`), `·` (`U+00B7`), `…` (`U+2026`), `”` (`U+201D`), `„` (`U+201E`) |
| 5 | `15%` | `Enter` | `10` (`U+000A`) | — | Long-press `-100` (Settings) |

#### Burmese Number Bar & Numpad Popup (`simple_numbers_mu.xml`)
- **Top Number Bar (`-83` when `show_num_bar_key = true`):** `၁` (`U+1041`), `၂` (`U+1042`), `၃` (`U+1043`), `၄` (`U+1044`), `၅` (`U+1045`), `၆` (`U+1046`), `၇` (`U+1047`), `၈` (`U+1048`), `၉` (`U+1049`), `၀` (`U+1040`).
- **Floating Numpad Popup (`simple_numbers_mu.xml`, 4 rows × 5 keys, used when `show_num_bar_key = false`):**
  - Row 0: `နာရီ`, `၁` (`U+1041`), `၂` (`U+1042`), `၃` (`U+1043`), `သိန်း`
  - Row 1: `မိနစ်`, `၄` (`U+1044`), `၅` (`U+1045`), `၆` (`U+1046`), `သောင်း`
  - Row 2: `ရက်`, `၇` (`U+1047`), `၈` (`U+1048`), `၉` (`U+1049`), `Backspace` (`-5`)
  - Row 3: `ခွဲ`, `ထောင်`, `၀` (`U+1040`), `ရာ`, `Cancel` (`-3`)

---

### 2.3 Symbol Layers (`#12` Main Symbols & `{}_` Alt Symbols)

#### `#12` Main Symbols (`symbols.xml`) — 3 Symbol Rows × 10 Keys (`10%` each) + Bottom Row

| Row | Col 0 | Col 1 | Col 2 | Col 3 | Col 4 | Col 5 | Col 6 | Col 7 | Col 8 | Col 9 |
|---|---|---|---|---|---|---|---|---|---|---|
| **0** | `1` (`U+0031`) | `2` (`U+0032`) <br>Popup: `½²` (`U+00BD U+00B2`) | `3` (`U+0033`) <br>Popup: `⅓⅔³π` (`U+2153 U+2154 U+00B3 U+03C0`) | `4` (`U+0034`) <br>Popup: `¼¾` (`U+00BC U+00BE`) | `5` (`U+0035`) | `6` (`U+0036`) | `7` (`U+0037`) | `8` (`U+0038`) <br>Popup: `⅛⅜⅞` (`U+215B U+215C U+215E`) | `9` (`U+0039`) | `0` (`U+0030`) <br>Popup: `°` (`U+00B0`) |
| **1** | `!` (`U+0021`) | `@` (`U+0040`) | `#` (`U+0023`) | `$` (`U+0024`) <br>Popup: `£€¥¢₹¢` (`U+00A3 U+20AC U+00A5 U+00A2 U+20B9 U+00A2`) | `%` (`U+0025`) <br>Popup: `‰` (`U+2030`) | `^` (`U+005E`) | `&` (`U+0026`) | `*` (`U+002A`) | `(` (`U+0028`) | `)` (`U+0029`) |
| **2** | `...` (`-6`, switch to `{}_`) | `"` (`U+0022`) <br>Popup: `'„”` (`U+0027 U+201E U+201D`) | `.` (`U+002E`) <br>Popup: `,` (`U+002C`) | `:` (`U+003A`) <br>Popup: `;` (`U+003B`) | `?` (`U+003F`) | `/` (`U+002F`) | `-` (`U+002D`) <br>Popup: `–—` (`U+2013 U+2014`) | `=` (`U+003D`) | `+` (`U+002B`) | `Backspace` (`-5`) |

#### `{}_` Alt Symbols (`symbols_alt.xml`) — 3 Symbol Rows + Bottom Row

| Row | Col 0 | Col 1 | Col 2 | Col 3 | Col 4 | Col 5 | Col 6 | Col 7 | Col 8 | Col 9 |
|---|---|---|---|---|---|---|---|---|---|---|
| **0** (`10%` ea) | `ESC` (`27`) | `~` (`U+007E`) | `±` (`U+00B1`) | `×` (`U+00D7`) | `÷` (`U+00F7`) <br>Popup: `√` (`U+221A`) | `[` (`U+005B`) | `]` (`U+005D`) | `{` (`U+007B`) | `}` (`U+007D`) | `\|` (`U+007C`) |
| **1** (`10%` ea) | `Tab` (`9`) | `¡` (`U+00A1`) | `¿` (`U+00BF`) | `♥` (`U+2665`) <br>Popup: `♦♣♠★` (`U+2666 U+2663 U+2660 U+2605`) | `©` (`U+00A9`) | `®` (`U+00AE`) <br>Popup: `™` (`U+2122`) | `←` (`-20`) | `↑` (`-22`) | `↓` (`-23`) | `→` (`-21`) |
| **2** (`15%, 7×10%, 15%`) | `...` (`-6`, `15%`) | `` ` `` (`U+0060`) <br>Popup: `´` (`U+00B4`) | `°` (`U+00B0`) | `•` (`U+2022`) | `\` (`U+005C`) | `_` (`U+005F`) | `<` (`U+003C`) | `>` (`U+003E`) | `Backspace` (`-5`, `15%`) | — |

#### `123` 3rd Symbol Layer (`simple_alt_numbers.xml`, reachable by tapping `#12` twice)
- **Row 0:** `(` (`10%`, popup `{[`), `)` (`10%`, popup `}]`), `1` (`20%`), `2` (`20%`), `3` (`20%`), `Space` (`20%`)
- **Row 1:** `+` (`10%`), `-` (`10%`), `4` (`20%`), `5` (`20%`), `6` (`20%`) *(totals `80%`, right-padded)*
- **Row 2:** `/` (`10%`, popup `\`), `%` (`10%`), `7` (`20%`), `8` (`20%`), `9` (`20%`), `Backspace` (`20%`)
- **Row 3:** `...` (`-6`, `15%`), `5%` gap, `*` (`20%`), `0` (`20%`), `.` (`20%`, popup `,`), `Enter` (`20%`)

---

## 3. Burmese Visual-Order-to-Unicode Reordering Engine Specification

### 3.1 Typing Styles & Operating Modes

Bagan Keyboard exposes three Myanmar Unicode typing styles controlled by two boolean flags (`swap_thaway_key` and `swap_yayit_key`):

| Style Name | Preference Key | `swap_thaway` (`ေ` preposed) | `swap_yayit` (`ြ` preposed) | Default? |
|---|---|---|---|---|
| **Bagan Style** | `ZAWGYI_STYLE_TYPING` | `true` | `true` | **Yes** (default `aaa` falls through to `true`/`true` in `T()`) |
| **Thin Bone Gyi Style** | `THIN_BONE_GYI_STYLE_TYPING` | `true` | `false` | No |
| **Unicode Style** | `UNICODE_STYLE_TYPING` | `false` | `false` | No |

Additionally, the IME runs in one of two buffer pipelines:
1. **Composing Mode** (`prediction / composing` active, method `I`): edits an in-progress composing buffer (`WordComposer`) and calls `setComposingText(buf, 1)`. Handles **all 3 styles** dynamically.
2. **Non-Composing Mode** (suggestions disabled / password / raw field, methods `D0`, `E0`, `C0`): reads up to 4 UTF-16 code units before cursor via `getTextBeforeCursor(1..4, 0)` and rewrites via `deleteSurroundingText` + `commitText`.

> **Key Behavioral Difference:** Notice that in **Composing Mode** (`I`), `getTextBeforeCursor` is queried for word-tail context *before* updating the composing text (split on ASCII punctuation/digits/spaces `[ \n0-9.(),:-_"'<>”·…„;$&+=?@#|^*%!-]+`), whereas **Non-Composing Mode** (`D0`/`E0`/`C0`) inspects the cursor context immediately before committing the new character. Both pipelines share the same core rules, with specific edge differences noted below.

### 3.2 Character Classes & Shift Macros

#### Character Predicates
- **`isConsonant(c)`:**
  $$\text{U+1000 (က)} \le c \le \text{U+1021 (အ)} \quad \lor \quad c = \text{U+1038 (း)}$$
  *(Implementation note: the APK's predicate `L(int)` includes `U+1038` visarga `း`; in clean-room implementations, excluding `U+1038` prevents spurious swapping of `ေ` across `း`, while keeping `U+1000..U+1021` identical.)*
- **`isTallAaConsonant(c)`** (`lf.f.h`, consonants taking tall `ါ` `U+102B` instead of `ာ` `U+102C`):
  $$\{ \text{ခ (U+1001)},\ \text{ဂ (U+1002)},\ \text{င (U+1004)},\ \text{ဒ (U+1012)},\ \text{ပ (U+1015)},\ \text{ဝ (U+101D)},\ \text{၀ (U+1040)} \}$$
- **ZWSP Placeholder:** `ZWSP = U+200B` (`8203`). Used **only** as a temporary visual carrier for preposed `ေ` (`U+1031`) and/or `ြ` (`U+103C`) before the host consonant is typed.

#### Multi-Codepoint Shift Macros (on `qwerty_uni`)
When Shift emits one of the synthetic macro keycodes (`4500–4502`), the engine replaces the single dummy char with the full Unicode sequence:

| Key | Macro Code | Output Sequence | Codepoints | Preposed `ေ` Interaction |
|---|---|---|---|---|
| `Shift+ရ` | `4500` | `ဋ္ဌ` | `U+100B U+1039 U+100C` | If preceded by `U+200B U+1031`, deletes `U+200B U+1031` + macro and emits `U+100B U+1039 U+100C U+1031` (`ဋ္ဌေ`). |
| `Shift+ဂ` | `4501` | `ဏ္ဍ` | `U+100F U+1039 U+100D` | Emitted as-is (no `ZWSP+ေ` rewrite in APK). |
| `Shift+မ` | `4502` | `၎င်း` | `U+104E U+1004 U+103A U+1038` | Emitted as-is. |

*(Note: Macro codes `5500–5504` exist in code for Shan/Mon/Karen shortcuts `ၢ်, ၣ်, ာ်, ဒ်, မ်` and are out of scope for Burmese Unicode.)*

---

### 3.3 Preposed Vowel `ေ` (`U+1031`) & Medial `ြ` (`U+103C`) Rules (ZWSP State Machine)

Let the current suffix before the newly typed key be `buf`.

#### A. Bagan Style (`swap_thaway = true`, `swap_yayit = true`)
1. **Typing `ေ` (`U+1031`):**
   - Always emits **`U+200B U+1031`** (`\u200bေ`), placing a ZWSP carrier before `ေ` so `ေ` renders visibly in isolation until a consonant arrives.
2. **Typing `ြ` (`U+103C`):**
   - If `buf` ends with `U+200B U+1031` (`\u200bေ`): replace suffix `U+200B U+1031` with **`U+200B U+103C U+1031`** (`\u200bြေ`).
   - Otherwise: emit **`U+200B U+103C`** (`\u200bြ`).
3. **Typing a Consonant `C` (`isConsonant(C)`):**
   - **Rule C-1 (Swap `ေ` + `ဗ` shortcut protection):** If `C == ဗ (U+1017)` and `buf` ends with bare `U+1031` (without a preceding `U+200B`, e.g., after a length-2 backspace), deletes `U+1031` and emits bare `ဗ` (`U+1017`). Otherwise `ဗ` follows the normal rules below (for instance, `U+200B U+1031` + `ဗ` yields `ဗေ`).
   - **Rule C-2 (Combined `ြေ` placeholder):** If `buf` ends with **`U+200B U+103C U+1031`**, replace those 3 chars with **`C + U+103C + U+1031`** (`Cြေ`).
   - **Rule C-3 (Single `ြ` placeholder):** Else if `buf` ends with **`U+200B U+103C`**, replace those 2 chars with **`C + U+103C`** (`Cြ`).
   - **Rule C-4 (Single `ေ` placeholder):** Else if `buf` ends with **`U+200B U+1031`**, replace those 2 chars with **`C + U+1031`** (`Cေ`).
   - **Rule C-5 (Virama-stacking carryover):** See Section 3.6.
   - **Edge Case (`ြ` typed BEFORE `ေ`):** Typing `ြ` gives `U+200B U+103C`; then typing `ေ` appends `U+200B U+1031`, yielding `U+200B U+103C U+200B U+1031`. Because `ZWSP` separates them, the subsequent consonant `C` only absorbs the trailing `U+200B U+1031` (`U+200B U+103C C U+1031`) — i.e., **`ေ` must be typed before `ြ` (`ေ + ြ + C`)** to form `Cြေ`.

#### B. Thin Bone Gyi Style (`swap_thaway = true`, `swap_yayit = false`)
1. **Typing `ေ` (`U+1031`):** Same as Bagan Style — emits **`U+200B U+1031`**.
2. **Typing `ြ` (`U+103C`):**
   - Does **not** insert `U+200B`.
   - If `buf` ends with `U+1031` (`ေ`) — after the consonant `C` has already been typed (`Cေ`) — swaps `ေ` and `ြ`: `C + ေ + ြ → C + ြ + ေ` (`U+103C U+1031`).
   - Otherwise appends `U+103C` directly (`C + ြ`).
3. **Typing a Consonant `C`:**
   - Absorbs `U+200B U+1031` if present (`U+200B U+1031 + C → C + U+1031`).
   - Handles Virama-stacking carryover for `ေ` and/or `ြ` (Section 3.6).

#### C. Unicode Style (`swap_thaway = false`)
- Neither `ေ` nor `ြ` inserts `U+200B`. Both are typed in logical Unicode order after the consonant `C`.
- `ေ` (`U+1031`) is **not** in the swap lists for `ျ/ြ/ွ/ှ` in Unicode Style; only post-consonant medials and vowels reorder among themselves (see Section 3.4).

---

### 3.4 Medial & Vowel Canonical Reordering Rules

Canonical Burmese Unicode storage order after a base consonant `C` (and optional `္ + C2`) is:
$$\text{Consonant} \;\to\; \text{Medials } (\text{ျ/ြ},\ \text{ွ},\ \text{ှ}) \;\to\; \text{Preposed Vowel } (\text{ေ}) \;\to\; \text{Upper/Lower Vowels } (\text{ိ/ီ},\ \text{ု/ူ}) \;\to\; \text{Anusvara } (\text{ံ}) \;\to\; \text{Lower Dot } (\text{့}) \;\to\; \text{Aa } (\text{ာ/ါ}) \;\to\; \text{Visarga } (\text{း})$$

When a medial or vowel key `curr` is pressed and the character immediately preceding `curr` (in `buf`) is `prev`, the engine performs the following **single-step local rewrites** (exact rules from `BK_I`, `BK_C0`, `BK_D0`, `BK_E0`):

| Newly Typed `curr` | Preceding Context (`prev` or `prev2 + prev1`) | Styles Active | Rewritten Output |
|---|---|---|---|
| `ျ` (`U+103B`) | `ေ` (`U+1031`) | Bagan, TBG | `ျ + ေ` (`U+103B U+1031`) |
| | `ွ` (`U+103D`), `ှ` (`U+103E`), `ိ` (`U+102D`), `ဲ` (`U+1032`), `ီ` (`U+102E`), `ံ` (`U+1036`), `ု` (`U+102F`), `ူ` (`U+1030`), `့` (`U+1037`) | **All 3** | `ျ + prev` |
| `ြ` (`U+103C`) | `ေ` (`U+1031`) | TBG *(Composing & Non-Composing)*; Bagan *(Composing only when `swap_yayit=false`)* | `ြ + ေ` (`U+103C U+1031`) |
| | `ွ` (`U+103D`), `ှ` (`U+103E`), `ိ` (`U+102D`), `ဲ` (`U+1032`), `ီ` (`U+102E`), `ံ` (`U+1036`), `ု` (`U+102F`), `ူ` (`U+1030`), `့` (`U+1037`) | Unicode Style | `ြ + prev` |
| `ွ` (`U+103D`) | **3-char:** `ှ + ေ` (`U+103E U+1031`) | **All 3** | `ွ + ှ + ေ` (`U+103D U+103E U+1031`) |
| | `ေ` (`U+1031`) | Bagan, TBG | `ွ + ေ` (`U+103D U+1031`) |
| | `ှ` (`U+103E`), `ိ` (`U+102D`), `ီ` (`U+102E`), `့` (`U+1037`), `ဲ` (`U+1032`) | **All 3** | `ွ + prev` |
| `ှ` (`U+103E`) | **3-char:** `ွ + ေ` (`U+103D U+1031`) | Bagan, TBG *(Composing mode `I`)* | `ွ + ှ + ေ` (`U+103D U+103E U+1031`) |
| | `ေ` (`U+1031`) | Bagan, TBG | `ှ + ေ` (`U+103E U+1031`) |
| | `ု` (`U+102F`), `ူ` (`U+1030`), `့` (`U+1037`), `ိ` (`U+102D`), `ီ` (`U+102E`), `ံ` (`U+1036`), `ဲ` (`U+1032`) | **All 3** | `ှ + prev` |
| `ိ` (`U+102D`) | `ု` (`U+102F`), `ူ` (`U+1030`), `ံ` (`U+1036`), `ဲ` (`U+1032`) | **All 3** | `ိ + prev` |
| `ု` (`U+102F`) | `ံ` (`U+1036`), `ဲ` (`U+1032`) | **All 3** | `ု + prev` |
| `ူ` (`U+1030`) | `ံ` (`U+1036`), `ဲ` (`U+1032`) | **All 3** | `ူ + prev` |
| `ဲ` (`U+1032`) | `U+200B` (`ZWSP`) | **All 3** | `ဲ` (`U+200B` deleted; arises when double-tapping `ြ` → `ဲ`) |

> **Important Nuance on `ွ` / `ှ` / `ိ` Chaining:** Because each keypress performs a single adjacent swap (or 3-char swap for `ှ+ေ+ွ` / `ွ+ေ+ှ`), typing multiple out-of-order marks works one pair at a time:
> - `ရ + ေ + ှ + ွ` → after `ှ`: `ရ + ှ + ေ`; after `ွ`: 3-char rule yields `ရ + ွ + ှ + ေ` (`ရွှေ`).
> - `ရ + ေ + ွ + ှ` (Composing Mode) → after `ွ`: `ရ + ွ + ေ`; after `ှ`: 3-char rule yields `ရ + ွ + ှ + ေ` (`ရွှေ`).
> - `က + ု + ိ` → after `ိ`: swaps `ု, ိ` → `က + ိ + ု` (`ကို`).

---

### 3.5 Auto Tall-`ါ` (`U+102C → U+102B`) Rules

When the user taps `ာ` (`U+102C`), the engine automatically converts it to tall `ါ` (`U+102B`) under the following conditions (where $T \in \{\text{ခ, ဂ, င, ဒ, ပ, ဝ, ၀}\}$):

| Context Immediately Before `ာ` (`U+102C`) | Result | Notes |
|---|---|---|
| `T` (e.g., `ခ`, `ဂ`, `င`, `ဒ`, `ပ`, `ဝ`, `၀`) | `T + ါ` (`U+102B`) | Active in all 3 styles (`ခါ`, `ပါ`, `ဝါ`). |
| `T + ေ` (e.g., `ခေ`, `ပေ`, `ဝေ`) | `T + ေ + ါ` (`U+102B`) | Active in all 3 styles (`ခေါ်`, `ပေါ`, `ဝေါ`). |
| `T + ြ` (e.g., `ခြ`, `ဂြ`, `ပြ`) | `T + ြ + ာ` (**stays `U+102C`**) | Explicit exclusion in all 3 styles (`ခြာ`, `ဂြာ`, `ပြာ`). |
| `C1 + ္ + C2` where `C1 ∈ T` (e.g., `သဒ္ဒ`, `ပုပ္ပ`) | `C1 + ္ + C2 + ါ` (`U+102B`) | Composing Mode (`BK_I` lines 975–997): checks `C1 ∈ T` when `္` is at `-2` (or `-3` before `ေ`, etc.). |
| `င + ် + ္ + က` (`Kinzi + က`) | `... + က + ာ` (**stays `U+102C`**) | Explicit exception in Composing Mode (`BK_I` lines 981–984): `သင်္ကာ` stays `U+102C`. |
| `င + ် + ္ + C2` where `C2 ≠ က` | **Quirk in APK Composing Mode vs Non-Composing Mode:** | In `BK_I` (lines 985–988), `cCharAt4` is `င` (`∈ T`), so Composing Mode converts `ဟင်္သ + ာ` to `ဟင်္သါ`; in Non-Composing Mode (`BK_D0`/`E0`/`C0`), `cCharAt == 'သ' ∉ T`, so `ဟင်္သာ` stays `ာ` (`U+102C`). **Clean-room recommendation:** check the host consonant `C2` (`C2 ∈ T`) rather than `င`, so `သင်္ဂါ` gets `ါ` and `ဟင်္သာ` gets `ာ`. |

---

### 3.6 Virama / Patsint Stacking (`္` `U+1039`) Rules

Virama `္` (`U+1039`) is on **Row 4 Col 1** of the Burmese Unicode keyboard.

1. **Plain Stacking:** `C1` + `္` + `C2` → `C1 + U+1039 + C2` (e.g. `က + ္ + ခ → က္ခ`).
2. **Preposed `ေ` Carryover (`C1 + ေ + ္ + C2`):**
   - If the user typed `ေ` before `C1` (`ေ + C1` → `C1 + ေ`), then typed `္`, then typed `C2`:
   - `C1 + ေ + ္ + C2` rewrites to **`C1 + ္ + C2 + ေ`** (`U+1039 + C2 + U+1031`), e.g. `ေ + က + ္ + ခ → က္ခေ`.
3. **Preposed `ြ` Carryover (`C1 + ြ + ္ + C2`):**
   - `C1 + ြ + ္ + C2` rewrites to **`C1 + ္ + C2 + ြ`** (`U+1039 + C2 + U+103C`), e.g. `ြ + က + ္ + ခ → က္ခြ`.
4. **Combined `ြေ` Carryover (`C1 + ြ + ေ + ္ + C2`):**
   - `C1 + ြ + ေ + ္ + C2` rewrites to **`C1 + ္ + C2 + ြ + ေ`** (`U+1039 + C2 + U+103C + U+1031`), e.g. `ေ + ြ + က + ္ + ခ → က္ခြေ`.
5. **Post-Stack Vowel Order:** If `ေ` is typed *after* `C1 + ္ + C2` (e.g., `မ န ္ တ လ ေ း`), `ေ` stays attached to `လ` (`မန္တလေး`). If `ေ` is typed before `C1` in words like `သေတ္တာ` (`ေ + သ + တ + ္ + တ + ာ`), `ေ` attaches to `သ`, and `တ + ္ + တ` has no `ေ` immediately before `္`, so it stays `သေတ္တာ`.

---

### 3.7 Kinzi (`င်္` = `U+1004 U+103A U+1039`) Rules

- **Input Sequence:** Bagan Keyboard has **no** standalone Kinzi key. Kinzi is typed linearly as **`င` (`U+1004`) + `်` (`U+103A`) + `္` (`U+1039`)** immediately before the host consonant `C` (and before any preposed `ေ`/`ြ` of `C`).
  - Example: `မင်္ဂလာ` = `မ + င + ် + ္ + ဂ + လ + ာ` → `U+1019 U+1004 U+103A U+1039 U+1002 U+101C U+102C`.
- **Kinzi + Preposed `ေ` / `ြ`:**
  - Because `ေ` (`\u200bေ`) and `ြ` (`\u200bြ`) only swap across the *immediately following* consonant `C`, type Kinzi *first*, then `ေ`/`ြ`, then `C`:
  - `သ + င + ် + ္ + ေ + ဘ + ာ` → `သင်္ဘော` (`U+101E U+1004 U+103A U+1039 U+1018 U+1031 U+102C`).
  - Typing `ေ` *before* `င` would attach `ေ` to `င` (`ငေ်္...`), which is invalid.

---

### 3.8 Double-Tap Shortcuts (Multi-Tap Engine)

- **Timeout:** `700 ms` (`settings_default_multitap_timeout = 700`).
- **Mechanism (`g4.p.a` → `n()` → `k()` → `j()`):**
  1. First tap emits `codes[0]` and starts the `700 ms` multi-tap window.
  2. Second tap on the **same key** within `700 ms` triggers `onMultiTapStarted()` (`BK_n`), which executes **Myanmar Smart Backspace** (`D(true)`) to delete `codes[0]`, then emits `codes[1]` through the normal `onKey` (`k`) pipeline, then ends the batch edit (`BK_j`).
- **Complete 22 Burmese Double-Tap Keys:**

| Key (Primary) | Double-Tap Secondary | Key (Primary) | Double-Tap Secondary |
|---|---|---|---|
| `ဏ` (`U+100F`) | `ဪ` (`U+102A`) | `ု` (`U+102F`) | `ဒ` (`U+1012`) |
| `ဝ` (`U+101D`) | `ဋ` (`U+100B`) | `ူ` (`U+1030`) | `ဓ` (`U+1013`) |
| `ဟ` (`U+101F`) | `ဍ` (`U+100D`) | `ဖ` (`U+1016`) | `ဇ` (`U+1007`) |
| `ဆ` (`U+1006`) | `ဈ` (`U+1008`) | `ထ` (`U+1011`) | `ဌ` (`U+100C`) |
| `က` (`U+1000`) | `ဿ` (`U+103F`) | `ခ` (`U+1001`) | `ဃ` (`U+1003`) |
| `သ` (`U+101E`) | `ဥ` (`U+1025`) | `လ` (`U+101C`) | `ဠ` (`U+1020`) |
| `ေ` (`U+1031`) | `ဗ` (`U+1017`) | `ဘ` (`U+1018`) | `၊` (`U+104A`) |
| `ျ` (`U+103B`) | `ှ` (`U+103E`) | `ည` (`U+100A`) | `ဉ` (`U+1009`) |
| `ိ` (`U+102D`) | `ီ` (`U+102E`) | `ာ` (`U+102C`) | `ါ` (`U+102B`) |
| `်` (`U+103A`) | `ွ` (`U+103D`) | `ယ` (`U+101A`) | `။` (`U+104B`) |
| `့` (`U+1037`) | `ံ` (`U+1036`) | | |
| `ြ` (`U+103C`) | `ဲ` (`U+1032`) | | |

- **Special `ZWSP` Interactions on Double-Tap:**
  1. **`ေ [DT]` → `ဗ` (`U+1017`):**
     - First tap emits `U+200B U+1031`. Second tap invokes `D(true)`, which deletes **both** `U+200B` and `U+1031`, then emits `ဗ` (`U+1017`).
     - **Typing `ဗေ`:** Tap `ေ` → wait `> 700 ms` (or let timeout expire) → double-tap `ေ [DT]`:
       - After first `ေ`: `U+200B U+1031`.
       - Tap 1 of `[DT]`: appends `U+200B U+1031` (`U+200B U+1031 U+200B U+1031`).
       - Tap 2 of `[DT]`: `D(true)` removes trailing `U+200B U+1031`, emits `ဗ` (`U+1017`), which then absorbs the remaining `U+200B U+1031` → **`ဗေ` (`U+1017 U+1031`)**.
  2. **`ြ [DT]` → `ဲ` (`U+1032`):**
     - In Bagan Style, first tap emits `U+200B U+103C`. Second tap invokes `D(true)`, deleting both `U+200B` and `U+103C` (if at start/non-consonant) or just `U+103C` (if after consonant `C`), then emits `ဲ` (`U+1032`).
     - If `U+200B` remains immediately before `ဲ` (e.g., non-composing fallback), the `ဲ` insertion rule deletes `U+200B` and leaves bare `ဲ`.

---

### 3.9 Smart Backspace Behavior (`D(boolean)` in Composing Mode)

In **Unicode Style** (`swap_thaway = false`) or **Non-Composing Mode**, Backspace deletes **1 UTF-16 code unit** (`cVar.b()` / `KeyEvent.KEYCODE_DEL`).

In **Bagan Style** (`swap_thaway = true, swap_yayit = true`) and **Thin Bone Gyi Style** (`swap_thaway = true, swap_yayit = false`) while in **Composing Mode** (`len >= 2`), Smart Backspace inspects the trailing 1–3 characters `(c[-3], c[-2], c[-1])` of the current composing buffer:

| Trailing Char `c[-1]` | Preceding Context (`c[-3]`, `c[-2]`) | Style | Action | Resulting Tail |
|---|---|---|---|---|
| **`ေ` (`U+1031`)** | `c[-2] == U+200B` | Both | Delete 2 (`U+200B`, `ေ`) | *(empty / prefix before `\u200bေ`)* |
| | `c[-2] == ြ` (`U+103C`) & `c[-3] == U+200B` (or `c[-3]` null) | Both | Delete 3 (`U+200B, ြ, ေ`), push `U+200B, ေ` | `U+200B ေ` *(un-stacks `ြ` from `\u200bြေ`)* |
| | `c[-2] == ြ` (`U+103C`) & `c[-3] = C` (not `U+200B`) | **Bagan** | Delete 3 (`C, ြ, ေ`), push `U+200B, ြ, ေ` | `U+200B ြ ေ` *(deletes host `C`, keeps `\u200bြေ`)* |
| | `c[-2] == ြ` (`U+103C`) & `c[-3] = C` (not `U+200B`) | **TBG** | Delete 2 (`ြ, ေ`), push `ေ` | `C ေ` *(deletes `ြ`, keeps `C ေ`)* |
| | `c[-2] == ျ` (`U+103B`) & `c[-3] = C` (not `U+200B`) | Both | Delete 3 (`C, ျ, ေ`), push `C, ေ` | `C ေ` *(deletes medial `ျ`, keeps `C ေ`)* |
| | `c[-2] == ွ` (`U+103D`) & `c[-3] = C` (not `U+200B`) | Both | Delete 3 (`C, ွ, ေ`), push `C, ေ` | `C ေ` *(deletes medial `ွ`, keeps `C ေ`)* |
| | `c[-2] == ှ` (`U+103E`) & `c[-3] = C` (not `U+200B`) | Clean-room *(Note 1)* | Delete 3 (`C, ှ, ေ`), push `C, ေ` | `C ေ` *(deletes medial `ှ`, keeps `C ေ`)* |
| | `c[-2] = C` (any other char, e.g., consonant) & `len > 2` | Both | Delete 2 (`C, ေ`), push `U+200B, ေ` | `U+200B ေ` *(deletes `C`, restores `\u200bေ`)* |
| | `c[-2] = C` & `len == 2` *(buffer is just `C ေ`)* | APK Quirk *(Note 2)* | APK deletes `C, ေ`, pushes bare `ေ` (no `U+200B`). **Clean-room:** emit `U+200B ေ` so re-typing a consonant still works! | `U+200B ေ` (clean-room) |
| **`ြ` (`U+103C`)** | `c[-2] == U+200B` | **Bagan** | Delete 2 (`U+200B, ြ`) | *(empty / prefix before `\u200bြ`)* |
| | `isConsonant(c[-2])` | **Bagan** | Delete 1 (`ြ`) | `C` |
| | `c[-2]` is non-consonant, non-`U+200B` | **Bagan** | Delete 2 (`c[-2], ြ`), push `U+200B, ြ` | `U+200B ြ` |
| | *(any)* | **TBG** | Delete 1 (`ြ`) | `c[:-1]` |
| **`ွ` (`U+103D`)** | `isConsonant(c[-2])` or `c[-2] ∈ {ြ, ျ}` | Both | Delete 1 (`ွ`) | `c[:-1]` |
| | `c[-2] ∈ {ေ, ွ}` | Both | Delete 2 (`c[-2], ွ`) | `c[:-2]` |
| | `c[-2]` is another mark (e.g., `ိ`) | Both | Delete 2 (`c[-2], ွ`), push `ွ` | `...ွ` *(deletes preceding mark, keeps `ွ`)* |
| **`ဲ` (`U+1032`)** | `isConsonant(c[-2])` or `c[-2] ∈ {ြ, ျ}` | Both | Delete 1 (`ဲ`) | `c[:-1]` |
| | `c[-2]` is another mark | Both | Delete 2 (`c[-2], ဲ`), push `ဲ` | `...ဲ` *(deletes preceding mark, keeps `ဲ`)* |
| **All other chars** | *(any)* | All | Delete 1 UTF-16 code unit | `c[:-1]` |

> **APK Bugs / Quirks Documented for Clean-Room Implementers:**
> 1. **Line 71 / 163 typo (`BK_D.java`):** The APK writes `if (i16 != 4157 && i15 != 4158)` instead of `i16 != 4158` (`i15` is `c[-1] == 4145`, which is always `!= 4158`), making the `c[-2] == ှ` branch unreachable so `Cှေ + BS` deletes `ှ` or restores `\u200bေ` unintentionally. A clean-room engine should check `c[-2] == 4158` (`ှ`) identically to `ျ` and `ွ`.
> 2. **Length-2 buffer quirk (`BK_D.java` lines 39–42):** When the entire composing word is just 2 chars `Cေ` (e.g., `ကေ`) and Backspace is pressed, `iArrV2` is `null` (because `BK_D` only sets `iArrV2` when `sb3.length() > 2`), causing it to omit `U+200B` and leave bare `ေ`. Emitting `U+200B ေ` uniformly ensures `ကေ + [BS] + ခ` yields `ခေ` consistently at any word position.

---

## 4. Verification Test Suite (36 Concrete Burmese Test Cases)

### 4.1 Input & Reordering Cases (Cases 1–28)

> **Conventions:** Keys are shown by primary label; `[Shift+X]` denotes tapping Shift then `X`; `[DT]` denotes double-tapping the preceding key within `700 ms`; `Pause` denotes waiting `> 700 ms` (or multi-tap expiry). Unless marked `TBG` (Thin Bone Gyi) or `Unicode` (Unicode Style), cases use the default **Bagan Style** (`swap_thaway=true, swap_yayit=true`).

| # | Category | Style | Keystroke Sequence | Expected Output | Expected Codepoints | Rule Exercised |
|---:|---|---|---|---|---|---|
| 1 | Preposed `ေ` | Bagan | `ေ` | `​ေ` | `U+200B U+1031` | `ေ` emits `ZWSP` placeholder |
| 2 | Preposed `ေ` | Bagan | `ေ` → `က` | `ကေ` | `U+1000 U+1031` | Consonant absorbs `ZWSP+ေ` |
| 3 | Preposed `ေ` | Bagan | `ေ` → `မ` → `ေ` → `မ` | `မေမေ` | `U+1019 U+1031 U+1019 U+1031` | Multi-syllable `ေ` preposing (`ေ` before each consonant) |
| 4 | Preposed `ြ` | Bagan | `ြ` | `​ြ` | `U+200B U+103C` | `ြ` emits `ZWSP` placeholder |
| 5 | Preposed `ြ` | Bagan | `ြ` → `က` | `ကြ` | `U+1000 U+103C` | Consonant absorbs `ZWSP+ြ` |
| 6 | Combined `ေ`+`ြ` | Bagan | `ေ` → `ြ` → `က` | `ကြေ` | `U+1000 U+103C U+1031` | `ေ` then `ြ` coalesces to `\u200bြေ` then `Cြေ` |
| 7 | Combined `ေ`+`ြ` | Bagan | `ေ` → `ြ` → `ပ` | `ပြေ` | `U+1015 U+103C U+1031` | Combined `ေ+ြ` on `ပ` |
| 8 | Order edge (`ြ`+`ေ`) | Bagan | `ြ` → `ေ` → `က` | `​ြကေ` | `U+200B U+103C U+1000 U+1031` | Non-coalescing when `ြ` typed before `ေ` |
| 9 | TBG `ြ` after `C` | TBG | `ေ` → `က` → `ြ` | `ကြေ` | `U+1000 U+103C U+1031` | `C+ေ` then `ြ` swaps to `C+ြ+ေ` |
| 10 | Medial `ျ` + `ေ` | Bagan | `ေ` → `က` → `ျ` | `ကျေ` | `U+1000 U+103B U+1031` | `ျ` swaps left of `ေ` |
| 11 | Medial `ွ` + `ေ` | Bagan | `ေ` → `က` → `ွ` *(via `်[DT]`)* | `ကွေ` | `U+1000 U+103D U+1031` | `ွ` swaps left of `ေ` |
| 12 | 3-char `ွှေ` (`ှ` then `ွ`) | Bagan | `ေ` → `ရ` → `ှ` *(via `ျ[DT]`)* → `ွ` *(via `်[DT]`)* | `ရွှေ` | `U+101B U+103D U+103E U+1031` | `ှ+ေ` + `ွ` → `ွ+ှ+ေ` |
| 13 | 3-char `ွှေ` (`ွ` then `ှ`) | Bagan *(Composing)* | `ေ` → `ရ` → `ွ` *(via `်[DT]`)* → `ှ` *(via `ျ[DT]`)* | `ရွှေ` | `U+101B U+103D U+103E U+1031` | `ွ+ေ` + `ှ` → `ွ+ှ+ေ` |
| 14 | Vowel order (`ု`+`ိ`) | Bagan | `က` → `ု` → `ိ` | `ကို` | `U+1000 U+102D U+102F` | `ိ` swaps left of `ု` |
| 15 | Vowel order (`ံ`+`ု`) | Bagan | `က` → `ံ` *(via `့[DT]`)* → `ု` | `ကုံ` | `U+1000 U+102F U+1036` | `ု` swaps left of `ံ` |
| 16 | Vowel order (`ဲ`+`ိ`) | Bagan | `က` → `ဲ` *(via `ြ[DT]`)* → `ိ` | `ကိဲ` | `U+1000 U+102D U+1032` | `ိ` swaps left of `ဲ` |
| 17 | Tall-`ါ` (`ခ`) | Bagan | `ခ` → `ာ` | `ခါ` | `U+1001 U+102B` | Tall consonant `ခ` converts `ာ` → `ါ` |
| 18 | Tall-`ါ` (`ဝ`) | Bagan | `ဝ` → `ာ` | `ဝါ` | `U+101D U+102B` | Tall consonant `ဝ` converts `ာ` → `ါ` |
| 19 | Tall-`ါ` with `ေ` (`ခေါ်`) | Bagan | `ေ` → `ခ` → `ာ` → `်` | `ခေါ်` | `U+1001 U+1031 U+102B U+103A` | `T+ေ` + `ာ` converts `ာ` → `ါ` |
| 20 | Tall-`ါ` exclusion (`ခြာ`) | Bagan | `ြ` → `ခ` → `ာ` | `ခြာ` | `U+1001 U+103C U+102C` | `T+ြ+ာ` suppresses tall-`ါ` (`ာ` stays `U+102C`) |
| 21 | Plain Patsint (`မန္တလေး`) | Bagan | `မ` → `န` → `္` → `တ` → `ေ` → `လ` → `း` | `မန္တလေး` | `U+1019 U+1014 U+1039 U+1010 U+101C U+1031 U+1038` | Virama stacking `န္တ` + `လေး` |
| 22 | Patsint + `ေ` (`က္ခေ`) | Bagan | `ေ` → `က` → `္` → `ခ` | `က္ခေ` | `U+1000 U+1039 U+1001 U+1031` | `C1+ေ+္+C2` carries `ေ` over stack |
| 23 | Patsint + `ြေ` (`က္ခြေ`) | Bagan | `ေ` → `ြ` → `က` → `္` → `ခ` | `က္ခြေ` | `U+1000 U+1039 U+1001 U+103C U+1031` | `C1+ြ+ေ+္+C2` carries `ြေ` over stack |
| 24 | Patsint + Tall-`ါ` (`ပုပ္ပါး`) | Bagan *(Composing)* | `ပ` → `ု` → `ပ` → `္` → `ပ` → `ာ` → `း` | `ပုပ္ပါး` | `U+1015 U+102F U+1015 U+1039 U+1015 U+102B U+1038` | `C1(ပ)∈T` + `္` + `C2(ပ)` + `ာ` → `ါ` |
| 25 | Kinzi + `ေ` (`သင်္ဘော`) | Bagan | `သ` → `င` → `်` → `္` → `ေ` → `ဘ` → `ာ` | `သင်္ဘော` | `U+101E U+1004 U+103A U+1039 U+1018 U+1031 U+102C` | Kinzi `င်္` before `ေ+ဘ+ာ` |
| 26 | Kinzi + `က` exception | Bagan | `သ` → `င` → `်` → `္` → `က` → `ာ` | `သင်္ကာ` | `U+101E U+1004 U+103A U+1039 U+1000 U+102C` | `င+်+္+က+ာ` stays `U+102C` |
| 27 | Double-tap `ေ[DT]` → `ဗေ` | Bagan | `ေ` → *Pause* → `ေ[DT]` | `ဗေ` | `U+1017 U+1031` | `ေ` (`\u200bေ`) + `ေ[DT]` (`ဗ`) → `ဗေ` |
| 28 | Shift macro + `ေ` (`ဋ္ဌေ`) | Bagan | `ေ` → `[Shift+ရ]` | `ဋ္ဌေ` | `U+100B U+1039 U+100C U+1031` | Macro `4500` absorbs preceding `\u200bေ` |

*(Additional Shift macro checks implied by Section 3.2: `[Shift+ဂ]` → `ဏ္ဍ` `U+100F U+1039 U+100D`; `[Shift+မ]` → `၎င်း` `U+104E U+1004 U+103A U+1038`; `ြ[DT]` after `က` → `ကဲ` `U+1000 U+1032`; `က[DT]` → `ဿ` `U+103F`.)*

---

### 4.2 Smart Backspace Cases (Cases 29–36, Composing Mode)

| # | Category | Style | Initial Input Sequence + Backspace | Expected Output | Expected Codepoints | Rule Exercised |
|---:|---|---|---|---|---|---|
| 29 | Backspace `Cေ` | Bagan | `မ` → `ေ` → `က` → `[BS]` | `မ​ေ` | `U+1019 U+200B U+1031` | Deletes `က`, restores `ZWSP+ေ` (then `+ ခ` → `မခေ`) |
| 30 | Backspace `ZWSP+ေ` | Bagan | `မ` → `ေ` → `[BS]` | `မ` | `U+1019` | `U+200B U+1031` deleted together in 1 backspace |
| 31 | Backspace `Cြေ` | Bagan | `မ` → `ေ` → `ြ` → `က` → `[BS]` | `မ​ြေ` | `U+1019 U+200B U+103C U+1031` | Bagan Style deletes `က`, restores `ZWSP+ြ+ေ` |
| 32 | Backspace `Cြေ` | TBG | `မ` → `ေ` → `က` → `ြ` → `[BS]` | `မကေ` | `U+1019 U+1000 U+1031` | TBG deletes `ြ`, preserves `မကေ` |
| 33 | Backspace `Cျေ` | Bagan | `မ` → `ေ` → `က` → `ျ` → `[BS]` | `မကေ` | `U+1019 U+1000 U+1031` | Deletes medial `ျ`, preserves `မကေ` |
| 34 | Backspace `Cွေ` | Bagan | `မ` → `ေ` → `က` → `ွ` *(via `်[DT]`)* → `[BS]` | `မကေ` | `U+1019 U+1000 U+1031` | Deletes medial `ွ`, preserves `မကေ` |
| 35 | Backspace `Cြ` | Bagan | `မ` → `ြ` → `က` → `[BS]` | `မက` | `U+1019 U+1000` | Ends in `ြ` after consonant: deletes `ြ`, keeps `မက` |
| 36 | Backspace `ZWSP+ြ` | Bagan | `မ` → `ြ` → `[BS]` | `မ` | `U+1019` | Ends in `ZWSP+ြ`: deletes both in 1 backspace |
