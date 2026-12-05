package me.htetoowai.latkwat.engine.ja

/**
 * Stateful, Romaji-first Japanese composing buffer.
 *
 * Keeps the user's raw keystrokes ([rawBuffer]) visible in the editor via [displayText] while
 * running `RomajiTable` conversion on demand for live background candidate generation
 * ([resolveHiraganaForCandidates]) and final Hiragana commits ([resolveReading]). Direct kana
 * inputs such as `ー` or a future 12-Key Flick layout share the exact same buffer via
 * [appendDirectKana].
 */
class RomajiComposingBuffer {

    private val rawBuffer = StringBuilder()
    private var cursorIndex: Int = 0

    fun isEmpty(): Boolean = rawBuffer.isEmpty()

    /** Current caret offset within [displayText], in UTF-16 code units `[0, displayText.length]`. */
    fun cursorIndex(): Int = cursorIndex

    /** Returns the raw underlined composing text shown in the editor (e.g. `"machi"`, `"raーmen"`). */
    fun displayText(): String = rawBuffer.toString()

    /**
     * Converts [rawBuffer] to Hiragana for committing. When [finalizeTrailingN] is true, a
     * trailing ambiguous `"n"` resolves to `"ん"`. Any other incomplete consonant stub remains
     * literal.
     */
    fun resolveReading(finalizeTrailingN: Boolean = true): String =
        convertRaw(finalizeTrailingN = finalizeTrailingN, includePendingStub = true)

    /**
     * Converts formed Romaji syllables to Hiragana for candidate lookup (converting trailing `"n"`
     * to `"ん"` while omitting incomplete trailing consonant stubs such as `"ch"` in `"mach"`).
     * Returns `""` when no Hiragana/Katakana/chōonpu has been formed yet (e.g., a lone `"k"`).
     */
    fun resolveHiraganaForCandidates(): String {
        val converted = convertRaw(finalizeTrailingN = true, includePendingStub = false)
        return if (converted.any(::isKanaOrChoonpu)) converted else ""
    }

    /** Inserts one lowercase or uppercase Romaji character at [cursorIndex]. */
    fun appendChar(rawChar: Char) {
        rawBuffer.insert(cursorIndex, rawChar.lowercaseChar())
        cursorIndex += 1
    }

    /** Inserts direct kana (such as `ー` or kana from the 12-Key Flick layout) at [cursorIndex]. */
    fun appendDirectKana(kana: String) {
        if (kana.isEmpty()) return
        rawBuffer.insert(cursorIndex, kana)
        cursorIndex += kana.length
    }

    /** Deletes the code point immediately before [cursorIndex]; returns `false` when at index 0. */
    fun backspace(): Boolean {
        if (cursorIndex <= 0 || rawBuffer.isEmpty()) return false
        val cp = Character.codePointBefore(rawBuffer, cursorIndex)
        val count = Character.charCount(cp)
        rawBuffer.delete(cursorIndex - count, cursorIndex)
        cursorIndex -= count
        return true
    }

    /** Moves [cursorIndex] left by one code point within the composing buffer. */
    fun moveCursorLeft(): Boolean {
        if (cursorIndex <= 0) return false
        val cp = Character.codePointBefore(rawBuffer, cursorIndex)
        cursorIndex -= Character.charCount(cp)
        return true
    }

    /** Moves [cursorIndex] right by one code point within the composing buffer. */
    fun moveCursorRight(): Boolean {
        if (cursorIndex >= rawBuffer.length) return false
        val cp = Character.codePointAt(rawBuffer, cursorIndex)
        cursorIndex += Character.charCount(cp)
        return true
    }

    /** Cycles the character immediately before [cursorIndex] through [KanaModifierRings]. */
    fun applyKanaModifierBeforeCursor(): Boolean {
        if (cursorIndex <= 0) return false
        val prev = rawBuffer[cursorIndex - 1]
        val next = KanaModifierRings.cycle(prev) ?: return false
        rawBuffer.setCharAt(cursorIndex - 1, next)
        return true
    }

    /** Restores buffer content and cursor position from an Undo snapshot. */
    fun restore(text: String, cursor: Int = text.length) {
        rawBuffer.clear()
        rawBuffer.append(text)
        cursorIndex = cursor.coerceIn(0, rawBuffer.length)
    }

    fun clear() {
        rawBuffer.clear()
        cursorIndex = 0
    }

    private fun convertRaw(finalizeTrailingN: Boolean, includePendingStub: Boolean): String {
        if (rawBuffer.isEmpty()) return ""
        val out = StringBuilder(rawBuffer.length)
        val pending = StringBuilder()

        for (index in 0 until rawBuffer.length) {
            val ch = rawBuffer[index]
            if (pending.toString() == "n") {
                when {
                    ch == 'n' || ch == '\'' -> {
                        out.append('ん')
                        pending.clear()
                        continue
                    }

                    ch in 'a'..'z' && ch !in VOWELS_OR_Y -> {
                        out.append('ん')
                        pending.clear()
                        // Continue below to start the next Romaji token with `ch`.
                    }

                    ch !in 'a'..'z' -> {
                        out.append('ん')
                        pending.clear()
                        out.append(ch)
                        continue
                    }
                }
            }

            if (pending.length == 1) {
                val prev = pending[0]
                if (prev == ch && ch in RomajiTable.SOKUON_CONSONANTS) {
                    out.append('っ')
                    continue
                }
                if (prev == 't' && ch == 'c') {
                    out.append('っ')
                    pending.setCharAt(0, 'c')
                    continue
                }
            }

            pending.append(ch)
            while (pending.isNotEmpty()) {
                val current = pending.toString()
                val matched = RomajiTable.matchExact(current)
                if (matched != null) {
                    out.append(matched)
                    pending.clear()
                    break
                }
                if (RomajiTable.hasPrefix(current)) {
                    break
                }
                // Flush invalid cluster prefix to preserve user keystrokes without deadlocking.
                out.append(pending[0])
                pending.deleteCharAt(0)
            }
        }

        if (pending.toString() == "n") {
            if (finalizeTrailingN) {
                out.append('ん')
            } else if (includePendingStub) {
                out.append('n')
            }
        } else if (includePendingStub && pending.isNotEmpty()) {
            out.append(pending)
        }

        return out.toString()
    }

    private companion object {
        val VOWELS_OR_Y: Set<Char> = setOf('a', 'e', 'i', 'o', 'u', 'y')

        fun isKanaOrChoonpu(ch: Char): Boolean =
            ch in '\u3041'..'\u3096' || ch in '\u30A1'..'\u30F6' || ch == 'ー'
    }
}
