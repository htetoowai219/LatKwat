package me.htetoowai.latkwat.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NumberBarPolicyTest {

    @Test
    fun `single toggle cycles OFF to SINGLE and cancels LOCKED to OFF`() {
        assertEquals(NumberBarMode.SINGLE, NumberBarPolicy.onSingleToggle(NumberBarMode.OFF))
        assertEquals(NumberBarMode.OFF, NumberBarPolicy.onSingleToggle(NumberBarMode.SINGLE))
        assertEquals(NumberBarMode.OFF, NumberBarPolicy.onSingleToggle(NumberBarMode.LOCKED))
        assertEquals(NumberBarMode.LOCKED, NumberBarPolicy.onLockToggle())
    }

    @Test
    fun `SINGLE preserves digits and passive modifiers but cancels on letters and actions`() {
        assertEquals(
            NumberBarMode.SINGLE,
            NumberBarPolicy.resolveAfterKey(NumberBarMode.SINGLE, EngineKeyEvent(code = '5'.code)),
        )
        assertEquals(
            NumberBarMode.SINGLE,
            NumberBarPolicy.resolveAfterKey(NumberBarMode.SINGLE, EngineKeyEvent(code = '၁'.code, outputText = "၁")),
        )
        assertEquals(
            NumberBarMode.SINGLE,
            NumberBarPolicy.resolveAfterKey(NumberBarMode.SINGLE, EngineKeyEvent(code = KeyCodes.SHIFT)),
        )
        assertEquals(
            NumberBarMode.SINGLE,
            NumberBarPolicy.resolveAfterKey(NumberBarMode.SINGLE, EngineKeyEvent(code = KeyCodes.SYMBOLS)),
        )
        assertEquals(
            NumberBarMode.OFF,
            NumberBarPolicy.resolveAfterKey(NumberBarMode.SINGLE, EngineKeyEvent(code = 'a'.code)),
        )
        assertEquals(
            NumberBarMode.OFF,
            NumberBarPolicy.resolveAfterKey(NumberBarMode.SINGLE, EngineKeyEvent(code = KeyCodes.SPACE)),
        )
        assertEquals(
            NumberBarMode.OFF,
            NumberBarPolicy.resolveAfterKey(NumberBarMode.SINGLE, EngineKeyEvent(code = KeyCodes.DELETE)),
        )
    }

    @Test
    fun `LOCKED stays active across letters and SmartPunctuation preserves NUM_BAR_LOCK`() {
        assertEquals(
            NumberBarMode.LOCKED,
            NumberBarPolicy.resolveAfterKey(NumberBarMode.LOCKED, EngineKeyEvent(code = 'a'.code)),
        )
        assertTrue(SmartPunctuation.preservesTrailingSpace(KeyCodes.NUM_BAR_LOCK))
        assertFalse(KeyboardState(numberBarMode = NumberBarMode.OFF).numberBarVisible)
        assertTrue(KeyboardState(numberBarMode = NumberBarMode.SINGLE).numberBarVisible)
        assertTrue(KeyboardState(numberBarMode = NumberBarMode.LOCKED).numberBarVisible)
    }
}
