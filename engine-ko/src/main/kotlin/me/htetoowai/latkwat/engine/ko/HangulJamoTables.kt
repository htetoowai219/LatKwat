package me.htetoowai.latkwat.engine.ko

/**
 * Canonical Unicode Hangul syllable tables and 2-Bulsik Jamo combination/splitting rules.
 */
object HangulJamoTables {
    const val HANGUL_SYLLABLE_BASE: Int = 0xAC00
    const val JUNGSEONG_COUNT: Int = 21
    const val JONGSEONG_COUNT: Int = 28

    /** 19 standard Choseong in Unicode syllable order (U+1100..U+1112 equivalent). */
    val CHOSEONG: List<Char> = listOf(
        'ㄱ', 'ㄲ', 'ㄴ', 'ㄷ', 'ㄸ', 'ㄹ', 'ㅁ', 'ㅂ', 'ㅃ',
        'ㅅ', 'ㅆ', 'ㅇ', 'ㅈ', 'ㅉ', 'ㅊ', 'ㅋ', 'ㅌ', 'ㅍ', 'ㅎ',
    )

    /** 21 standard Jungseong in Unicode syllable order (U+1161..U+1175 equivalent). */
    val JUNGSEONG: List<Char> = listOf(
        'ㅏ', 'ㅐ', 'ㅑ', 'ㅒ', 'ㅓ', 'ㅔ', 'ㅕ', 'ㅖ', 'ㅗ', 'ㅘ', 'ㅙ',
        'ㅚ', 'ㅛ', 'ㅜ', 'ㅝ', 'ㅞ', 'ㅟ', 'ㅠ', 'ㅡ', 'ㅢ', 'ㅣ',
    )

    /**
     * 28 Jongseong slots (index 0 = none; indices 1..27 = standard Unicode finals).
     * Notice `ㄸ`, `ㅃ`, and `ㅉ` are intentionally absent and cannot close a syllable.
     */
    val JONGSEONG: List<Char?> = listOf(
        null,
        'ㄱ', 'ㄲ', 'ㄳ', 'ㄴ', 'ㄵ', 'ㄶ', 'ㄷ', 'ㄹ', 'ㄺ', 'ㄻ', 'ㄼ', 'ㄽ', 'ㄾ',
        'ㄿ', 'ㅀ', 'ㅁ', 'ㅂ', 'ㅄ', 'ㅅ', 'ㅆ', 'ㅇ', 'ㅈ', 'ㅊ', 'ㅋ', 'ㅌ', 'ㅍ', 'ㅎ',
    )

    private val choseongIndexByChar: Map<Char, Int> = CHOSEONG.withIndex().associate { it.value to it.index }
    private val jungseongIndexByChar: Map<Char, Int> = JUNGSEONG.withIndex().associate { it.value to it.index }
    private val jongseongIndexByChar: Map<Char, Int> = JONGSEONG.withIndex()
        .mapNotNull { (index, ch) -> ch?.let { it to index } }
        .toMap()

    private val compoundVowelMerge: Map<Pair<Int, Int>, Int> = mapOf(
        (8 to 0) to 9,   // ㅗ + ㅏ -> ㅘ
        (8 to 1) to 10,  // ㅗ + ㅐ -> ㅙ
        (8 to 20) to 11, // ㅗ + ㅣ -> ㅚ
        (13 to 4) to 14, // ㅜ + ㅓ -> ㅝ
        (13 to 5) to 15, // ㅜ + ㅔ -> ㅞ
        (13 to 20) to 16,// ㅜ + ㅣ -> ㅟ
        (18 to 20) to 19,// ㅡ + ㅣ -> ㅢ
    )

    private val compoundVowelSplit: Map<Int, Pair<Int, Int>> =
        compoundVowelMerge.entries.associate { (pair, merged) -> merged to pair }

    /** Maps `(firstJongIndex, incomingConsonant)` -> `compoundJongIndex` (11 standard 2-Bulsik pairs). */
    private val compoundFinalMerge: Map<Pair<Int, Char>, Int> = mapOf(
        (1 to 'ㅅ') to 3,   // ㄱ + ㅅ -> ㄳ
        (4 to 'ㅈ') to 5,   // ㄴ + ㅈ -> ㄵ
        (4 to 'ㅎ') to 6,   // ㄴ + ㅎ -> ㄶ
        (8 to 'ㄱ') to 9,   // ㄹ + ㄱ -> ㄺ
        (8 to 'ㅁ') to 10,  // ㄹ + ㅁ -> ㄻ
        (8 to 'ㅂ') to 11,  // ㄹ + ㅂ -> ㄼ
        (8 to 'ㅅ') to 12,  // ㄹ + ㅅ -> ㄽ
        (8 to 'ㅌ') to 13,  // ㄹ + ㅌ -> ㄾ
        (8 to 'ㅍ') to 14,  // ㄹ + ㅍ -> ㄿ
        (8 to 'ㅎ') to 15,  // ㄹ + ㅎ -> ㅀ
        (17 to 'ㅅ') to 18, // ㅂ + ㅅ -> ㅄ
    )

    /** Maps `compoundJongIndex` -> `(firstJongIndex, secondChoseongIndex)` for Goblin Fire & Backspace. */
    private val compoundFinalSplit: Map<Int, Pair<Int, Int>> = compoundFinalMerge.entries.associate { (key, merged) ->
        val (firstJong, secondChar) = key
        val secondCho = choseongIndexByChar.getValue(secondChar)
        merged to (firstJong to secondCho)
    }

    fun isConsonant(ch: Char): Boolean = ch in choseongIndexByChar

    fun isVowel(ch: Char): Boolean = ch in jungseongIndexByChar

    fun choseongIndex(ch: Char): Int? = choseongIndexByChar[ch]

    fun jungseongIndex(ch: Char): Int? = jungseongIndexByChar[ch]

    fun jongseongIndex(ch: Char): Int? = jongseongIndexByChar[ch]

    fun choseongChar(index: Int): Char = CHOSEONG[index]

    fun jungseongChar(index: Int): Char = JUNGSEONG[index]

    /** Maps any single Jongseong index (1..27, non-compound) to its Choseong index for Goblin Fire. */
    fun jongseongToChoseongIndex(jongIndex: Int): Int? {
        val ch = JONGSEONG.getOrNull(jongIndex) ?: return null
        return choseongIndexByChar[ch]
    }

    fun mergeCompoundVowel(baseJungIndex: Int, nextJungIndex: Int): Int? =
        compoundVowelMerge[baseJungIndex to nextJungIndex]

    fun splitCompoundVowel(jungIndex: Int): Pair<Int, Int>? =
        compoundVowelSplit[jungIndex]

    fun mergeCompoundFinal(baseJongIndex: Int, nextConsonant: Char): Int? =
        compoundFinalMerge[baseJongIndex to nextConsonant]

    fun splitCompoundFinal(jongIndex: Int): Pair<Int, Int>? =
        compoundFinalSplit[jongIndex]

    fun composeSyllable(choIndex: Int, jungIndex: Int, jongIndex: Int = 0): Char {
        require(choIndex in CHOSEONG.indices) { "Invalid choseong index: $choIndex" }
        require(jungIndex in JUNGSEONG.indices) { "Invalid jungseong index: $jungIndex" }
        require(jongIndex in JONGSEONG.indices) { "Invalid jongseong index: $jongIndex" }
        val codePoint = HANGUL_SYLLABLE_BASE +
            (choIndex * JUNGSEONG_COUNT + jungIndex) * JONGSEONG_COUNT +
            jongIndex
        return codePoint.toChar()
    }
}
