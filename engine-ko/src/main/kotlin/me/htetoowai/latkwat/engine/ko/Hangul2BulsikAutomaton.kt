package me.htetoowai.latkwat.engine.ko

/**
 * Pure-Kotlin 2-Bulsik Hangul syllable automaton supporting full Unicode composition,
 * compound vowels and finals, non-final `ㄸ/ㅃ/ㅉ` splitting, Goblin Fire (`도깨비불`),
 * and decomposing preedit Backspace.
 */
class Hangul2BulsikAutomaton {

    data class InputOutcome(
        val committedText: String,
        val composingText: String,
    )

    data class BackspaceOutcome(
        val handledInPreedit: Boolean,
        val composingText: String,
    )

    private var choseongIndex: Int? = null
    private var jungseongIndex: Int? = null
    private var jongseongIndex: Int = 0

    fun isComposing(): Boolean = choseongIndex != null || jungseongIndex != null

    fun currentComposing(): String {
        val cho = choseongIndex
        val jung = jungseongIndex
        return when {
            cho != null && jung != null -> HangulJamoTables.composeSyllable(cho, jung, jongseongIndex).toString()
            cho != null -> HangulJamoTables.choseongChar(cho).toString()
            jung != null -> HangulJamoTables.jungseongChar(jung).toString()
            else -> ""
        }
    }

    /** Processes a Compatibility Jamo consonant or vowel character. */
    fun processJamo(jamo: Char): InputOutcome {
        return when {
            HangulJamoTables.isConsonant(jamo) -> processConsonant(jamo)
            HangulJamoTables.isVowel(jamo) -> processVowel(jamo)
            else -> {
                val flushed = flush()
                InputOutcome(committedText = flushed + jamo, composingText = "")
            }
        }
    }

    private fun processConsonant(consonant: Char): InputOutcome {
        val incomingCho = HangulJamoTables.choseongIndex(consonant)
            ?: return InputOutcome(committedText = flush() + consonant, composingText = "")

        val cho = choseongIndex
        val jung = jungseongIndex

        // Empty or bare Choseong: either start Choseong or commit previous bare Choseong.
        if (jung == null) {
            val committed = if (cho != null) HangulJamoTables.choseongChar(cho).toString() else ""
            choseongIndex = incomingCho
            jongseongIndex = 0
            return InputOutcome(committedText = committed, composingText = currentComposing())
        }

        // Bare vowel without Choseong: commit vowel and start new Choseong.
        if (cho == null) {
            val committed = HangulJamoTables.jungseongChar(jung).toString()
            choseongIndex = incomingCho
            jungseongIndex = null
            jongseongIndex = 0
            return InputOutcome(committedText = committed, composingText = currentComposing())
        }

        // CV state (no final yet): attach valid final, or split if `ㄸ/ㅃ/ㅉ`.
        if (jongseongIndex == 0) {
            val validJong = HangulJamoTables.jongseongIndex(consonant)
            if (validJong != null) {
                jongseongIndex = validJong
                return InputOutcome(committedText = "", composingText = currentComposing())
            }
            val committed = HangulJamoTables.composeSyllable(cho, jung, 0).toString()
            choseongIndex = incomingCho
            jungseongIndex = null
            jongseongIndex = 0
            return InputOutcome(committedText = committed, composingText = currentComposing())
        }

        // CVF state: merge into compound final if allowed; otherwise commit syllable and start new Choseong.
        val mergedJong = HangulJamoTables.mergeCompoundFinal(jongseongIndex, consonant)
        if (mergedJong != null) {
            jongseongIndex = mergedJong
            return InputOutcome(committedText = "", composingText = currentComposing())
        }

        val committed = HangulJamoTables.composeSyllable(cho, jung, jongseongIndex).toString()
        choseongIndex = incomingCho
        jungseongIndex = null
        jongseongIndex = 0
        return InputOutcome(committedText = committed, composingText = currentComposing())
    }

    private fun processVowel(vowel: Char): InputOutcome {
        val incomingJung = HangulJamoTables.jungseongIndex(vowel)
            ?: return InputOutcome(committedText = flush() + vowel, composingText = "")

        val cho = choseongIndex
        val jung = jungseongIndex

        // Empty or Choseong-only: attach vowel.
        if (jung == null) {
            jungseongIndex = incomingJung
            return InputOutcome(committedText = "", composingText = currentComposing())
        }

        // Bare vowel or CV without final: try compound vowel merge, otherwise commit and start new bare vowel.
        if (cho == null || jongseongIndex == 0) {
            val mergedJung = HangulJamoTables.mergeCompoundVowel(jung, incomingJung)
            if (mergedJung != null) {
                jungseongIndex = mergedJung
                return InputOutcome(committedText = "", composingText = currentComposing())
            }
            val committed = currentComposing()
            choseongIndex = null
            jungseongIndex = incomingJung
            jongseongIndex = 0
            return InputOutcome(committedText = committed, composingText = currentComposing())
        }

        // CVF state + vowel -> Goblin Fire (도깨비불): split final into next syllable's Choseong.
        val splitCompound = HangulJamoTables.splitCompoundFinal(jongseongIndex)
        return if (splitCompound != null) {
            val (firstJong, secondCho) = splitCompound
            val committed = HangulJamoTables.composeSyllable(cho, jung, firstJong).toString()
            choseongIndex = secondCho
            jungseongIndex = incomingJung
            jongseongIndex = 0
            InputOutcome(committedText = committed, composingText = currentComposing())
        } else {
            val nextCho = HangulJamoTables.jongseongToChoseongIndex(jongseongIndex)
            val committed = HangulJamoTables.composeSyllable(cho, jung, 0).toString()
            choseongIndex = nextCho
            jungseongIndex = incomingJung
            jongseongIndex = 0
            InputOutcome(committedText = committed, composingText = currentComposing())
        }
    }

    /**
     * Decomposes the active composing syllable by one Jamo step.
     * Returns `handledInPreedit = false` when no Hangul syllable is currently composing.
     */
    fun backspace(): BackspaceOutcome {
        if (!isComposing()) {
            return BackspaceOutcome(handledInPreedit = false, composingText = "")
        }

        if (jongseongIndex != 0) {
            val splitCompound = HangulJamoTables.splitCompoundFinal(jongseongIndex)
            jongseongIndex = splitCompound?.first ?: 0
            return BackspaceOutcome(handledInPreedit = true, composingText = currentComposing())
        }

        val jung = jungseongIndex
        if (jung != null) {
            val splitVowel = HangulJamoTables.splitCompoundVowel(jung)
            jungseongIndex = splitVowel?.first
            return BackspaceOutcome(handledInPreedit = true, composingText = currentComposing())
        }

        choseongIndex = null
        return BackspaceOutcome(handledInPreedit = true, composingText = "")
    }

    /** Commits and clears any active composing syllable, returning its text (or `""`). */
    fun flush(): String {
        val text = currentComposing()
        reset()
        return text
    }

    /** Clears active state without returning committed text. */
    fun reset() {
        choseongIndex = null
        jungseongIndex = null
        jongseongIndex = 0
    }
}
