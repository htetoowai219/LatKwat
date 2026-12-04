package me.htetoowai.latkwat.engine.ja

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RomajiComposingBufferTest {

    private fun convert(input: String, finalizeTrailingN: Boolean = true): String {
        val buf = RomajiComposingBuffer()
        input.forEach { buf.appendChar(it) }
        return buf.resolveReading(finalizeTrailingN = finalizeTrailingN)
    }

    @Test
    fun `basic gojuon vowels and dakuten rows convert accurately`() {
        assertEquals("あいうえお", convert("aiueo"))
        assertEquals("かきくけこ", convert("kakikukeko"))
        assertEquals("がぎぐげご", convert("gagigugego"))
        assertEquals("ぱぴぷぺぽ", convert("papipupepo"))
        assertEquals("わをん", convert("wawonn"))
    }

    @Test
    fun `hepburn and kunrei-shiki variants map to expected hiragana`() {
        assertEquals("し", convert("shi"))
        assertEquals("し", convert("si"))
        assertEquals("ち", convert("chi"))
        assertEquals("ち", convert("ti"))
        assertEquals("つ", convert("tsu"))
        assertEquals("つ", convert("tu"))
        assertEquals("ふ", convert("fu"))
        assertEquals("ふ", convert("hu"))
        assertEquals("じ", convert("ji"))
        assertEquals("じ", convert("zi"))
    }

    @Test
    fun `palatalized sequences across hepburn kunrei and wapuro convert cleanly`() {
        assertEquals("しゃしゅしょ", convert("shashusho"))
        assertEquals("しゃしゅしょ", convert("syasyusyo"))
        assertEquals("ちゃちゅちょ", convert("chachucho"))
        assertEquals("ちゃちゅちょ", convert("tyatyutyo"))
        assertEquals("じゃじゅじょ", convert("jajujo"))
        assertEquals("じゃじゅじょ", convert("zyazyuzyo"))
        assertEquals("ふぁふぃふぇふぉ", convert("fafifefo"))
        assertEquals("てぃでぃ", convert("thidhi"))
    }

    @Test
    fun `n disambiguation handles nn apostrophe vowel and consonant boundaries`() {
        assertEquals("かんじ", convert("kanji"))
        assertEquals("しんかんせん", convert("shinkansen"))
        assertEquals("てんき", convert("tenki"))
        assertEquals("こんい", convert("kon'i"))
        assertEquals("こな", convert("kona"))
        assertEquals("こんな", convert("kon'na"))
        assertEquals("かんあ", convert("kanna"))
        assertEquals("にほん", convert("nihon", finalizeTrailingN = true))

        val pending = RomajiComposingBuffer()
        "nihon".forEach { pending.appendChar(it) }
        assertEquals("にほn", pending.displayText())
        assertEquals("にほん", pending.resolveHiraganaForCandidates())
    }

    @Test
    fun `double consonant sokuon and hepburn tch trigger small tsu`() {
        val kitt = RomajiComposingBuffer()
        "kk".forEach { kitt.appendChar(it) }
        assertEquals("っk", kitt.displayText())
        kitt.appendChar('a')
        assertEquals("っか", kitt.displayText())

        assertEquals("きって", convert("kitte"))
        assertEquals("きっぷ", convert("kippu"))
        assertEquals("ざっし", convert("zasshi"))
        assertEquals("まっち", convert("matchi"))
        assertEquals("むっちゃ", convert("mutcha"))
    }

    @Test
    fun `small kana x and l prefixes plus choonpu compose cleanly`() {
        assertEquals("ぁぃぅぇぉ", convert("xaxixuxexo"))
        assertEquals("ぁぃぅぇぉ", convert("lalilulelo"))
        assertEquals("ゃゅょ", convert("xyaxyuxyo"))
        assertEquals("ゃゅょ", convert("lyalyulyo"))
        assertEquals("っ", convert("xtsu"))
        assertEquals("っ", convert("ltsu"))
        assertEquals("ゎヵヶ", convert("lwalkalke"))

        val ramen = RomajiComposingBuffer()
        "ra".forEach { ramen.appendChar(it) }
        ramen.appendDirectKana("ー")
        "men".forEach { ramen.appendChar(it) }
        assertEquals("らーめn", ramen.displayText())
        assertEquals("らーめん", ramen.resolveHiraganaForCandidates())
        assertEquals("ラーメン", KanaConverter.hiraganaToKatakana("らーめん"))
    }

    @Test
    fun `invalid consonant clusters flush cleanly without deadlocking and backspace edits pending before kana`() {
        val buf = RomajiComposingBuffer()
        buf.appendChar('b')
        buf.appendChar('k')
        assertEquals("bk", buf.displayText())
        assertEquals("", buf.resolveHiraganaForCandidates())

        buf.appendChar('a')
        assertEquals("bか", buf.displayText())
        assertEquals("bか", buf.resolveHiraganaForCandidates())

        val ka = RomajiComposingBuffer()
        "kak".forEach { ka.appendChar(it) }
        assertEquals("かk", ka.displayText())
        assertTrue(ka.backspace())
        assertEquals("か", ka.displayText())
        assertTrue(ka.backspace())
        assertTrue(ka.isEmpty())
        assertFalse(ka.backspace())
    }
}
