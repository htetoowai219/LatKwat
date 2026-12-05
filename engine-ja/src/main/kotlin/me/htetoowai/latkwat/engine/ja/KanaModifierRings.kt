package me.htetoowai.latkwat.engine.ja

/**
 * Pure-Kotlin lookup table for Japanese 12-key `小ﾞﾟ` modifier cycling rings
 * (small kana, dakuten voiced, and handakuten semi-voiced transformations).
 */
object KanaModifierRings {

    private val RINGS: List<List<Char>> = listOf(
        // Vowels
        listOf('あ', 'ぁ'),
        listOf('い', 'ぃ'),
        listOf('う', 'ぅ', 'ゔ'),
        listOf('え', 'ぇ'),
        listOf('お', 'ぉ'),
        // Ka-row
        listOf('か', 'が'),
        listOf('き', 'ぎ'),
        listOf('く', 'ぐ'),
        listOf('け', 'げ'),
        listOf('こ', 'ご'),
        // Sa-row
        listOf('さ', 'ざ'),
        listOf('し', 'じ'),
        listOf('す', 'ず'),
        listOf('せ', 'ぜ'),
        listOf('そ', 'ぞ'),
        // Ta-row
        listOf('た', 'だ'),
        listOf('ち', 'ぢ'),
        listOf('つ', 'っ', 'づ'),
        listOf('て', 'で'),
        listOf('と', 'ど'),
        // Ha-row
        listOf('は', 'ば', 'ぱ'),
        listOf('ひ', 'び', 'ぴ'),
        listOf('ふ', 'ぶ', 'ぷ'),
        listOf('へ', 'べ', 'ぺ'),
        listOf('ほ', 'ぼ', 'ぽ'),
        // Ya / Wa
        listOf('や', 'ゃ'),
        listOf('ゆ', 'ゅ'),
        listOf('よ', 'ょ'),
        listOf('わ', 'ゎ'),
    )

    private val NEXT_CHAR: Map<Char, Char> = buildMap {
        for (ring in RINGS) {
            for (i in ring.indices) {
                put(ring[i], ring[(i + 1) % ring.size])
            }
        }
    }

    /** Returns the next character in [ch]'s cycling ring, or `null` if [ch] is not modifiable. */
    fun cycle(ch: Char): Char? = NEXT_CHAR[ch]
}
