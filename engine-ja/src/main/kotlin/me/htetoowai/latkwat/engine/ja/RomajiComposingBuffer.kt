package me.htetoowai.latkwat.engine.ja

/**
 * Stateful, input-surface-agnostic Hiragana composing buffer.
 *
 * Designed so both QWERTY Romaji input ([appendChar]) and direct kana sources such as `ー` or a
 * future 12-Key Flick layout ([appendDirectKana]) share the exact same composing, Backspace, and
 * reading resolution lifecycle.
 */
class RomajiComposingBuffer {

    private val hiraganaPrefix = StringBuilder()
    private val pendingRomaji = StringBuilder()

    fun isEmpty(): Boolean = hiraganaPrefix.isEmpty() && pendingRomaji.isEmpty()

    /** Returns the full underlined composing text shown in the editor (`hiraganaPrefix + pendingRomaji`). */
    fun displayText(): String = StringBuilder(hiraganaPrefix.length + pendingRomaji.length)
        .append(hiraganaPrefix)
        .append(pendingRomaji)
        .toString()

    /**
     * Resolves the reading for committing. When [finalizeTrailingN] is true, a trailing ambiguous
     * `"n"` resolves to `"ん"`. Any other incomplete consonant stub remains literal.
     */
    fun resolveReading(finalizeTrailingN: Boolean): String =
        if (finalizeTrailingN && pendingRomaji.toString() == "n") {
            StringBuilder(hiraganaPrefix.length + 1).append(hiraganaPrefix).append('ん').toString()
        } else {
            displayText()
        }

    /**
     * Returns Hiragana reading suitable for candidate lookup (converting trailing `"n"` to `"ん"`),
     * or `""` when no Hiragana/chōonpu has been formed yet (e.g. a lone `"k"` consonant stub).
     */
    fun resolveHiraganaForCandidates(): String {
        val hasTrailingN = pendingRomaji.toString() == "n"
        val candidate = if (hasTrailingN) {
            StringBuilder(hiraganaPrefix.length + 1).append(hiraganaPrefix).append('ん').toString()
        } else {
            hiraganaPrefix.toString()
        }
        return if (candidate.any(::isKanaOrChoonpu)) candidate else ""
    }

    /** Appends one lowercase or uppercase Romaji character and incrementally updates Hiragana. */
    fun appendChar(rawChar: Char) {
        val ch = rawChar.lowercaseChar()

        if (pendingRomaji.toString() == "n") {
            when {
                ch == 'n' || ch == '\'' -> {
                    hiraganaPrefix.append('ん')
                    pendingRomaji.clear()
                    return
                }

                ch in 'a'..'z' && ch !in VOWELS_OR_Y -> {
                    hiraganaPrefix.append('ん')
                    pendingRomaji.clear()
                    // Continue below to start the next Romaji token with `ch`.
                }

                ch !in 'a'..'z' -> {
                    hiraganaPrefix.append('ん')
                    pendingRomaji.clear()
                    hiraganaPrefix.append(ch)
                    return
                }
            }
        }

        if (pendingRomaji.length == 1) {
            val prev = pendingRomaji[0]
            if (prev == ch && ch in RomajiTable.SOKUON_CONSONANTS) {
                hiraganaPrefix.append('っ')
                return
            }
            if (prev == 't' && ch == 'c') {
                hiraganaPrefix.append('っ')
                pendingRomaji.setCharAt(0, 'c')
                return
            }
        }

        pendingRomaji.append(ch)
        while (pendingRomaji.isNotEmpty()) {
            val current = pendingRomaji.toString()
            val matched = RomajiTable.matchExact(current)
            if (matched != null) {
                hiraganaPrefix.append(matched)
                pendingRomaji.clear()
                return
            }
            if (RomajiTable.hasPrefix(current)) {
                return
            }
            // Flush invalid cluster prefix to preserve user keystrokes without deadlocking.
            hiraganaPrefix.append(pendingRomaji[0])
            pendingRomaji.deleteCharAt(0)
        }
    }

    /**
     * Appends direct kana (such as `ー` or kana from a future 12-Key Flick layout).
     * Finalizes any pending single `"n"` to `"ん"` before appending.
     */
    fun appendDirectKana(kana: String) {
        if (kana.isEmpty()) return
        if (pendingRomaji.toString() == "n") {
            hiraganaPrefix.append('ん')
            pendingRomaji.clear()
        } else if (pendingRomaji.isNotEmpty()) {
            hiraganaPrefix.append(pendingRomaji)
            pendingRomaji.clear()
        }
        hiraganaPrefix.append(kana)
    }

    /** Deletes one character from [pendingRomaji] first, then from [hiraganaPrefix]. */
    fun backspace(): Boolean {
        if (pendingRomaji.isNotEmpty()) {
            pendingRomaji.deleteCharAt(pendingRomaji.length - 1)
            return true
        }
        if (hiraganaPrefix.isNotEmpty()) {
            val len = hiraganaPrefix.length
            val cp = Character.codePointBefore(hiraganaPrefix, len)
            hiraganaPrefix.delete(len - Character.charCount(cp), len)
            return true
        }
        return false
    }

    fun clear() {
        hiraganaPrefix.clear()
        pendingRomaji.clear()
    }

    private companion object {
        val VOWELS_OR_Y: Set<Char> = setOf('a', 'e', 'i', 'o', 'u', 'y')

        fun isKanaOrChoonpu(ch: Char): Boolean =
            ch in '\u3041'..'\u3096' || ch in '\u30A1'..'\u30F6' || ch == 'ー'
    }
}
