package me.htetoowai.latkwat.engine.ja

/**
 * Pure-Kotlin Hepburn, Kunrei-shiki, and Wāpuro Romaji-to-Hiragana lookup table and
 * prefix index, completely decoupled from UI keymaps.
 */
internal object RomajiTable {

    /**
     * Lowercase ASCII consonants that double to sokuon (`っ`) when repeated
     * (all ASCII consonants except `n`, where `nn` produces `ん`).
     */
    val SOKUON_CONSONANTS: Set<Char> = setOf(
        'b', 'c', 'd', 'f', 'g', 'h', 'j', 'k', 'l', 'm',
        'p', 'q', 'r', 's', 't', 'v', 'w', 'x', 'y', 'z',
    )

    private val MAP: Map<String, String> = mapOf(
        // Vowels
        "a" to "あ",
        "i" to "い",
        "u" to "う",
        "e" to "え",
        "o" to "お",

        // K-row + palatalized
        "ka" to "か", "ki" to "き", "ku" to "く", "ke" to "け", "ko" to "こ",
        "kya" to "きゃ", "kyi" to "きぃ", "kyu" to "きゅ", "kye" to "きぇ", "kyo" to "きょ",
        "kwa" to "くぁ",

        // G-row + palatalized
        "ga" to "が", "gi" to "ぎ", "gu" to "ぐ", "ge" to "げ", "go" to "ご",
        "gya" to "ぎゃ", "gyi" to "ぎぃ", "gyu" to "ぎゅ", "gye" to "ぎぇ", "gyo" to "ぎょ",
        "gwa" to "ぐぁ",

        // S-row + SH/SY palatalized (Hepburn & Kunrei-shiki)
        "sa" to "さ", "si" to "し", "su" to "す", "se" to "せ", "so" to "そ",
        "sha" to "しゃ", "shi" to "し", "shu" to "しゅ", "she" to "しぇ", "sho" to "しょ",
        "sya" to "しゃ", "syi" to "しぃ", "syu" to "しゅ", "sye" to "しぇ", "syo" to "しょ",
        "swa" to "すぁ", "swi" to "すぃ", "swu" to "すぅ", "swe" to "すぇ", "swo" to "すぉ",

        // Z-row + J / ZY / JY (Hepburn & Kunrei-shiki)
        "za" to "ざ", "zi" to "じ", "zu" to "ず", "ze" to "ぜ", "zo" to "ぞ",
        "zya" to "じゃ", "zyi" to "じぃ", "zyu" to "じゅ", "zye" to "じぇ", "zyo" to "じょ",
        "ja" to "じゃ", "ji" to "じ", "ju" to "じゅ", "je" to "じぇ", "jo" to "じょ",
        "jya" to "じゃ", "jyi" to "じぃ", "jyu" to "じゅ", "jye" to "じぇ", "jyo" to "じょ",

        // T-row + CH / CY / TY / TS / TH (Hepburn & Kunrei-shiki)
        "ta" to "た", "ti" to "ち", "tu" to "つ", "te" to "て", "to" to "と",
        "tya" to "ちゃ", "tyi" to "ちぃ", "tyu" to "ちゅ", "tye" to "ちぇ", "tyo" to "ちょ",
        "cha" to "ちゃ", "chi" to "ち", "chu" to "ちゅ", "che" to "ちぇ", "cho" to "ちょ",
        "cya" to "ちゃ", "cyi" to "ちぃ", "cyu" to "ちゅ", "cye" to "ちぇ", "cyo" to "ちょ",
        "tha" to "てゃ", "thi" to "てぃ", "thu" to "てゅ", "the" to "てぇ", "tho" to "てょ",
        "tsa" to "つぁ", "tsi" to "つぃ", "tsu" to "つ", "tse" to "つぇ", "tso" to "つぉ",
        "twa" to "とぁ", "twi" to "とぃ", "twu" to "とぅ", "twe" to "とぇ", "two" to "とぉ",

        // D-row + DY / DH / DW
        "da" to "だ", "di" to "ぢ", "du" to "づ", "de" to "で", "do" to "ど",
        "dya" to "ぢゃ", "dyi" to "ぢぃ", "dyu" to "ぢゅ", "dye" to "ぢぇ", "dyo" to "ぢょ",
        "dha" to "でゃ", "dhi" to "でぃ", "dhu" to "でゅ", "dhe" to "でぇ", "dho" to "でょ",
        "dwa" to "どぁ", "dwi" to "どぃ", "dwu" to "どぅ", "dwe" to "どぇ", "dwo" to "どぉ",

        // N-row + NY + explicit hatsuon (`nn`/`n'` handled in buffer; `xn` here)
        "na" to "な", "ni" to "に", "nu" to "ぬ", "ne" to "ね", "no" to "の",
        "nya" to "にゃ", "nyi" to "にぃ", "nyu" to "にゅ", "nye" to "にぇ", "nyo" to "にょ",
        "xn" to "ん",

        // H-row + HY
        "ha" to "は", "hi" to "ひ", "hu" to "ふ", "he" to "へ", "ho" to "ほ",
        "hya" to "ひゃ", "hyi" to "ひぃ", "hyu" to "ひゅ", "hye" to "ひぇ", "hyo" to "ひょ",

        // F-row + FY / FW
        "fa" to "ふぁ", "fi" to "ふぃ", "fu" to "ふ", "fe" to "ふぇ", "fo" to "ふぉ",
        "fya" to "ふゃ", "fyu" to "ふゅ", "fyo" to "ふょ",
        "fwa" to "ふぁ", "fwi" to "ふぃ", "fwu" to "ふぅ", "fwe" to "ふぇ", "fwo" to "ふぉ",

        // B-row + BY
        "ba" to "ば", "bi" to "び", "bu" to "ぶ", "be" to "べ", "bo" to "ぼ",
        "bya" to "びゃ", "byi" to "びぃ", "byu" to "びゅ", "bye" to "びぇ", "byo" to "びょ",

        // P-row + PY
        "pa" to "ぱ", "pi" to "ぴ", "pu" to "ぷ", "pe" to "ぺ", "po" to "ぽ",
        "pya" to "ぴゃ", "pyi" to "ぴぃ", "pyu" to "ぴゅ", "pye" to "ぴぇ", "pyo" to "ぴょ",

        // M-row + MY
        "ma" to "ま", "mi" to "み", "mu" to "む", "me" to "め", "mo" to "も",
        "mya" to "みゃ", "myi" to "みぃ", "myu" to "みゅ", "mye" to "みぇ", "myo" to "みょ",

        // Y-row
        "ya" to "や", "yi" to "い", "yu" to "ゆ", "ye" to "いぇ", "yo" to "よ",

        // R-row + RY
        "ra" to "ら", "ri" to "り", "ru" to "る", "re" to "れ", "ro" to "ろ",
        "rya" to "りゃ", "ryi" to "りぃ", "ryu" to "りゅ", "rye" to "りぇ", "ryo" to "りょ",

        // W-row + WH + historical wi/we
        "wa" to "わ", "wi" to "うぃ", "wu" to "う", "we" to "うぇ", "wo" to "を",
        "wha" to "うぁ", "whi" to "うぃ", "whu" to "う", "whe" to "うぇ", "who" to "うぉ",
        "wyi" to "ゐ", "wye" to "ゑ",

        // V-row (`ゔ`)
        "va" to "ゔぁ", "vi" to "ゔぃ", "vu" to "ゔ", "ve" to "ゔぇ", "vo" to "ゔぉ",
        "vya" to "ゔゃ", "vyi" to "ゔぃ", "vyu" to "ゔゅ", "vye" to "ゔぇ", "vyo" to "ゔょ",

        // Small kana (`x*` and `l*` Wāpuro prefixes)
        "xa" to "ぁ", "xi" to "ぃ", "xu" to "ぅ", "xe" to "ぇ", "xo" to "ぉ",
        "la" to "ぁ", "li" to "ぃ", "lu" to "ぅ", "le" to "ぇ", "lo" to "ぉ",
        "xya" to "ゃ", "xyu" to "ゅ", "xyo" to "ょ",
        "lya" to "ゃ", "lyu" to "ゅ", "lyo" to "ょ",
        "xtu" to "っ", "ltu" to "っ", "xtsu" to "っ", "ltsu" to "っ",
        "xwa" to "ゎ", "lwa" to "ゎ",
        "xka" to "ヵ", "lka" to "ヵ",
        "xke" to "ヶ", "lke" to "ヶ",
    )

    private val STRICT_PREFIXES: Set<String> = buildSet {
        for (romaji in MAP.keys) {
            for (endExclusive in 1 until romaji.length) {
                add(romaji.substring(0, endExclusive))
            }
        }
        // Single 'n' must always wait for a following vowel/y/n/apostrophe/consonant.
        add("n")
    }

    fun matchExact(romaji: String): String? = MAP[romaji]

    fun hasPrefix(romaji: String): Boolean = romaji in STRICT_PREFIXES
}
