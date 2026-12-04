package me.htetoowai.latkwat.engine.ja

/**
 * Pure Unicode block conversion between Hiragana (`U+3041..U+3096`) and Katakana
 * (`U+30A1..U+30F6`), preserving shared symbols such as chōonpu (`ー`).
 */
object KanaConverter {

    private const val KANA_OFFSET: Int = 0x60

    fun hiraganaToKatakana(text: String): String {
        if (text.isEmpty()) return ""
        val out = StringBuilder(text.length)
        for (ch in text) {
            out.append(
                when (ch) {
                    in '\u3041'..'\u3096' -> (ch.code + KANA_OFFSET).toChar()
                    '\u309D' -> '\u30FD'
                    '\u309E' -> '\u30FE'
                    else -> ch
                },
            )
        }
        return out.toString()
    }

    fun katakanaToHiragana(text: String): String {
        if (text.isEmpty()) return ""
        val out = StringBuilder(text.length)
        for (ch in text) {
            out.append(
                when (ch) {
                    in '\u30A1'..'\u30F6' -> (ch.code - KANA_OFFSET).toChar()
                    '\u30FD' -> '\u309D'
                    '\u30FE' -> '\u309E'
                    else -> ch
                },
            )
        }
        return out.toString()
    }
}
