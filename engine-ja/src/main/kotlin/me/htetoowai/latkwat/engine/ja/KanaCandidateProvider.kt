package me.htetoowai.latkwat.engine.ja

/**
 * Pluggable candidate lookup seam for Japanese Kana readings. Phase 10 uses
 * [DefaultKanaCandidateProvider] (Hiragana + Katakana); Phase 11 injects offline Mozc Kanji lookup.
 */
fun interface KanaCandidateProvider {
    fun candidatesFor(hiraganaReading: String): List<String>
}

/**
 * Default Phase 10 offline candidate provider offering the Hiragana reading first and its
 * Katakana conversion second, deduplicated when identical (e.g. `ー`).
 */
class DefaultKanaCandidateProvider : KanaCandidateProvider {
    override fun candidatesFor(hiraganaReading: String): List<String> {
        if (hiraganaReading.isEmpty()) return emptyList()
        val katakana = KanaConverter.hiraganaToKatakana(hiraganaReading)
        return if (katakana == hiraganaReading) {
            listOf(hiraganaReading)
        } else {
            listOf(hiraganaReading, katakana)
        }
    }
}
