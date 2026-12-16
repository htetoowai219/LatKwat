package me.htetoowai.latkwat.engine.ko

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Hangul2BulsikAutomatonTest {

    private fun typeSequence(sequence: String): String {
        val automaton = Hangul2BulsikAutomaton()
        val out = StringBuilder()
        for (ch in sequence) {
            val outcome = automaton.processJamo(ch)
            out.append(outcome.committedText)
        }
        out.append(automaton.flush())
        return out.toString()
    }

    @Test
    fun `composes standard hangul words cleanly`() {
        assertEquals("한글", typeSequence("ㅎㅏㄴㄱㅡㄹ"))
        assertEquals("안녕하세요", typeSequence("ㅇㅏㄴㄴㅕㅇㅎㅏㅅㅔㅇㅛ"))
        assertEquals("대한민국", typeSequence("ㄷㅐㅎㅏㄴㅁㅣㄴㄱㅜㄱ"))
    }

    @Test
    fun `supports all 7 compound vowels`() {
        assertEquals("과", typeSequence("ㄱㅗㅏ"))
        assertEquals("괘", typeSequence("ㄱㅗㅐ"))
        assertEquals("괴", typeSequence("ㄱㅗㅣ"))
        assertEquals("궈", typeSequence("ㄱㅜㅓ"))
        assertEquals("궤", typeSequence("ㄱㅜㅔ"))
        assertEquals("귀", typeSequence("ㄱㅜㅣ"))
        assertEquals("의", typeSequence("ㅇㅡㅣ"))
    }

    @Test
    fun `supports all 11 compound finals`() {
        assertEquals("넋", typeSequence("ㄴㅓㄱㅅ"))
        assertEquals("앉", typeSequence("ㅇㅏㄴㅈ"))
        assertEquals("않", typeSequence("ㅇㅏㄴㅎ"))
        assertEquals("닭", typeSequence("ㄷㅏㄹㄱ"))
        assertEquals("삶", typeSequence("ㅅㅏㄹㅁ"))
        assertEquals("여덟", typeSequence("ㅇㅕㄷㅓㄹㅂ"))
        assertEquals("곬", typeSequence("ㄱㅗㄹㅅ"))
        assertEquals("핥", typeSequence("ㅎㅏㄹㅌ"))
        assertEquals("읊", typeSequence("ㅇㅡㄹㅍ"))
        assertEquals("싫", typeSequence("ㅅㅣㄹㅎ"))
        assertEquals("값", typeSequence("ㄱㅏㅂㅅ"))
    }

    @Test
    fun `does not treat consecutive single consonants as tense final`() {
        assertEquals("악ㄱ", typeSequence("ㅇㅏㄱㄱ"))
        assertEquals("앗ㅅ", typeSequence("ㅇㅏㅅㅅ"))
        // Direct shifted tense consonants attach as single valid finals `ㄲ` / `ㅆ`
        assertEquals("앆", typeSequence("ㅇㅏㄲ"))
        assertEquals("았", typeSequence("ㅇㅏㅆ"))
    }

    @Test
    fun `blocks tta ppa jja from attaching as final`() {
        assertEquals("아따", typeSequence("ㅇㅏㄸㅏ"))
        assertEquals("아빠", typeSequence("ㅇㅏㅃㅏ"))
        assertEquals("아짜", typeSequence("ㅇㅏㅉㅏ"))
    }

    @Test
    fun `goblin fire splits single and tense finals cleanly`() {
        assertEquals("아가", typeSequence("ㅇㅏㄱㅏ"))
        assertEquals("아까", typeSequence("ㅇㅏㄲㅏ"))
        assertEquals("이써", typeSequence("ㅇㅣㅆㅓ"))
        assertEquals("있어", typeSequence("ㅇㅣㅆㅇㅓ"))
    }

    @Test
    fun `goblin fire splits compound finals cleanly`() {
        assertEquals("달가", typeSequence("ㄷㅏㄹㄱㅏ"))
        assertEquals("안자", typeSequence("ㅇㅏㄴㅈㅏ"))
        assertEquals("갑시", typeSequence("ㄱㅏㅂㅅㅣ"))
    }

    @Test
    fun `decomposing backspace steps back through compound final and vowel to empty`() {
        val automaton = Hangul2BulsikAutomaton()
        "ㄷㅏㄹㄱ".forEach { automaton.processJamo(it) }
        assertEquals("닭", automaton.currentComposing())

        assertEquals(Hangul2BulsikAutomaton.BackspaceOutcome(true, "달"), automaton.backspace())
        assertEquals(Hangul2BulsikAutomaton.BackspaceOutcome(true, "다"), automaton.backspace())
        assertEquals(Hangul2BulsikAutomaton.BackspaceOutcome(true, "ㄷ"), automaton.backspace())
        assertEquals(Hangul2BulsikAutomaton.BackspaceOutcome(true, ""), automaton.backspace())
        assertFalse(automaton.backspace().handledInPreedit)

        "ㅇㅗㅏ".forEach { automaton.processJamo(it) }
        assertEquals("와", automaton.currentComposing())
        assertEquals(Hangul2BulsikAutomaton.BackspaceOutcome(true, "오"), automaton.backspace())
        assertEquals(Hangul2BulsikAutomaton.BackspaceOutcome(true, "ㅇ"), automaton.backspace())
        assertEquals(Hangul2BulsikAutomaton.BackspaceOutcome(true, ""), automaton.backspace())
    }

    @Test
    fun `flush commits active syllable and resets state`() {
        val automaton = Hangul2BulsikAutomaton()
        "ㅎㅏㄴ".forEach { automaton.processJamo(it) }
        assertTrue(automaton.isComposing())
        assertEquals("한", automaton.flush())
        assertFalse(automaton.isComposing())
        assertEquals("", automaton.currentComposing())
    }
}
