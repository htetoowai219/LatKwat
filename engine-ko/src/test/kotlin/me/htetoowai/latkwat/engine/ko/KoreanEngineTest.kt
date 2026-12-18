package me.htetoowai.latkwat.engine.ko

import me.htetoowai.latkwat.core.EditorContext
import me.htetoowai.latkwat.core.EngineKeyEvent
import me.htetoowai.latkwat.core.FieldType
import me.htetoowai.latkwat.core.ImeAction
import me.htetoowai.latkwat.core.InputAction
import me.htetoowai.latkwat.core.InputBufferContext
import me.htetoowai.latkwat.core.KeyCodes
import me.htetoowai.latkwat.core.KeyboardLayer
import me.htetoowai.latkwat.core.KeyboardState
import me.htetoowai.latkwat.core.LogicalKeyCode
import me.htetoowai.latkwat.core.NumberBarMode
import me.htetoowai.latkwat.core.ShiftState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KoreanEngineTest {

    private class FakeEditorBuffer {
        val committed = StringBuilder()
        var composing = ""

        fun apply(actions: List<InputAction>) {
            for (action in actions) {
                when (action) {
                    is InputAction.CommitText -> {
                        composing = ""
                        committed.append(action.text)
                    }

                    is InputAction.SetComposingText -> {
                        composing = action.text
                    }

                    InputAction.FinishComposingText -> {
                        committed.append(composing)
                        composing = ""
                    }

                    is InputAction.DeleteSurroundingText -> {
                        if (action.beforeLength > 0 && committed.isNotEmpty()) {
                            val start = (committed.length - action.beforeLength).coerceAtLeast(0)
                            committed.delete(start, committed.length)
                        }
                    }

                    is InputAction.SendKeyEvent -> {
                        if (action.logicalKey == LogicalKeyCode.DEL && committed.isNotEmpty()) {
                            committed.deleteCharAt(committed.length - 1)
                        }
                    }

                    else -> Unit
                }
            }
        }

        fun fullText(): String = committed.toString() + composing
        fun context(): InputBufferContext = InputBufferContext(
            composingText = composing,
            textBeforeCursor = committed.toString(),
        )
    }

    @Test
    fun `row 0 renders disabled 2beol badge, enabled Draw, and NUM_BAR_KO`() {
        val engine = KoreanEngine()
        val layout = engine.getLayout(KeyboardState(activeEngineId = "ko"), EditorContext())
        val row0 = layout.rows[0].keys

        assertEquals(KeyCodes.OPEN_SETTINGS, row0[0].code)
        assertTrue(row0[0].enabled)

        assertEquals(KeyCodes.SWITCH_LAYOUT, row0[1].code)
        assertEquals("2벌", row0[1].label)
        assertFalse(row0[1].enabled)

        assertEquals(KeyCodes.HANDWRITING_TOGGLE, row0[2].code)
        assertTrue(row0[2].enabled)

        assertEquals(KeyCodes.CLIPBOARD, row0[3].code)
        assertEquals(KeyCodes.PASTE, row0[3].longPressCode)

        assertEquals(KeyCodes.NUM_BAR_KO, row0[4].code)
        assertEquals(listOf(",", "?", "!", "\"", "~"), row0.drop(5).map { it.label })
    }

    @Test
    fun `2-bulsik keymap matches gboard qwerty and shift layout`() {
        val engine = KoreanEngine()
        val layout = engine.getLayout(KeyboardState(activeEngineId = "ko"), EditorContext())

        assertEquals(
            listOf("ㅂ", "ㅈ", "ㄷ", "ㄱ", "ㅅ", "ㅛ", "ㅕ", "ㅑ", "ㅐ", "ㅔ"),
            layout.rows[1].keys.map { it.label },
        )
        assertEquals(
            listOf("ㅃ", "ㅉ", "ㄸ", "ㄲ", "ㅆ", null, null, null, "ㅒ", "ㅖ"),
            layout.rows[1].keys.map { it.shiftedLabel },
        )
        assertEquals(5f, layout.rows[2].keys.first().leftGapWeight, 0.01f)
        assertEquals(5f, layout.rows[2].trailingGapWeight, 0.01f)
        assertEquals(
            listOf("ㅁ", "ㄴ", "ㅇ", "ㄹ", "ㅎ", "ㅗ", "ㅓ", "ㅏ", "ㅣ"),
            layout.rows[2].keys.map { it.label },
        )
        assertEquals(
            listOf("ㅋ", "ㅌ", "ㅊ", "ㅍ", "ㅠ", "ㅜ", "ㅡ"),
            layout.rows[3].keys.slice(1..7).map { it.label },
        )
        assertEquals(15f, layout.rows[3].keys.first().widthWeight, 0.01f)
        assertEquals(15f, layout.rows[3].keys.last().widthWeight, 0.01f)
    }

    @Test
    fun `shift is strictly single-shot OFF to SHIFTED and auto-unshifts after char`() {
        val engine = KoreanEngine()
        val editor = EditorContext(supportsComposing = true)
        val buf = FakeEditorBuffer()

        var state = engine.onReset(KeyboardState(), editor)
        assertEquals(ShiftState.OFF, state.shiftState)

        // Even SHIFT_LOCK toggles OFF <-> SHIFTED (no CAPS_LOCK).
        state = engine.onKey(EngineKeyEvent(KeyCodes.SHIFT_LOCK), state, editor, buf.context()).nextState
        assertEquals(ShiftState.SHIFTED, state.shiftState)

        val res = engine.onKey(EngineKeyEvent('ㄱ'.code), state, editor, buf.context())
        buf.apply(res.actions)
        assertEquals(ShiftState.OFF, res.nextState.shiftState)
        assertEquals("ㄲ", buf.fullText())

        // Tapping Shift twice toggles back to OFF.
        state = engine.onKey(EngineKeyEvent(KeyCodes.SHIFT), res.nextState, editor, buf.context()).nextState
        assertEquals(ShiftState.SHIFTED, state.shiftState)
        state = engine.onKey(EngineKeyEvent(KeyCodes.SHIFT), state, editor, buf.context()).nextState
        assertEquals(ShiftState.OFF, state.shiftState)
    }

    @Test
    fun `composing and non-composing fields produce identical hangul output including goblin fire and backspace`() {
        val inputs = listOf(
            EngineKeyEvent('ㄷ'.code),
            EngineKeyEvent('ㅏ'.code),
            EngineKeyEvent('ㄹ'.code),
            EngineKeyEvent('ㄱ'.code),
            EngineKeyEvent('ㅏ'.code), // 닭+ㅏ -> 달가 (Goblin Fire)
            EngineKeyEvent(KeyCodes.DELETE), // 달가 -> 달ㄱ
            EngineKeyEvent(KeyCodes.DELETE), // 달ㄱ -> 달 (Wait: Backspace on 가 -> ㄱ -> "")
        )
        // Wait: trace composing step carefully:
        // After ㄷㅏㄹㄱ -> committed "달", composing "가".
        // Del 1 -> composing "ㄱ".
        // Del 2 -> composing "".
        // Del 3 -> committed becomes "달" minus last char "달" -> "" (DEL event).

        fun runTrace(editor: EditorContext): String {
            val engine = KoreanEngine()
            val buf = FakeEditorBuffer()
            var state = engine.onReset(KeyboardState(), editor)
            for (ev in inputs) {
                val res = engine.onKey(ev, state, editor, buf.context())
                buf.apply(res.actions)
                state = res.nextState
            }
            // Type 한 after space
            val spaceRes = engine.onKey(EngineKeyEvent(KeyCodes.SPACE), state, editor, buf.context())
            buf.apply(spaceRes.actions)
            state = spaceRes.nextState
            for (ch in "ㅎㅏㄴ") {
                val res = engine.onKey(EngineKeyEvent(ch.code), state, editor, buf.context())
                buf.apply(res.actions)
                state = res.nextState
            }
            val enterRes = engine.onKey(EngineKeyEvent(KeyCodes.ENTER), state, editor, buf.context())
            buf.apply(enterRes.actions)
            return buf.fullText()
        }

        val composingResult = runTrace(EditorContext(supportsComposing = true))
        val nonComposingResult = runTrace(EditorContext(supportsComposing = false, fieldType = FieldType.PASSWORD_OR_RAW))
        assertEquals("달 한", composingResult)
        assertEquals(composingResult, nonComposingResult)
    }

    @Test
    fun `backspace after committed syllable deletes whole syllable via DEL`() {
        val engine = KoreanEngine()
        val editor = EditorContext(supportsComposing = true)
        val buf = FakeEditorBuffer()
        var state = engine.onReset(KeyboardState(), editor)

        for (ch in "ㅎㅏㄴ") {
            val res = engine.onKey(EngineKeyEvent(ch.code), state, editor, buf.context())
            buf.apply(res.actions)
            state = res.nextState
        }
        val spaceRes = engine.onKey(EngineKeyEvent(KeyCodes.SPACE), state, editor, buf.context())
        buf.apply(spaceRes.actions)
        state = spaceRes.nextState
        assertEquals("한 ", buf.fullText())

        // Delete trailing space, then delete entire committed syllable '한' cleanly.
        val delSpace = engine.onKey(EngineKeyEvent(KeyCodes.DELETE), state, editor, buf.context())
        buf.apply(delSpace.actions)
        state = delSpace.nextState
        val delSyllable = engine.onKey(EngineKeyEvent(KeyCodes.DELETE), state, editor, buf.context())
        buf.apply(delSyllable.actions)
        assertEquals(listOf(InputAction.SendKeyEvent(LogicalKeyCode.DEL)), delSyllable.actions)
        assertEquals("", buf.fullText())
    }

    @Test
    fun `num bar KO toggles OFF-SINGLE-LOCKED cleanly and handwriting flushes preedit before toggling`() {
        val engine = KoreanEngine()
        val editor = EditorContext(supportsComposing = true)
        var state = engine.onReset(KeyboardState(), editor)

        val singleRes = engine.onKey(EngineKeyEvent(KeyCodes.NUM_BAR_KO), state, editor, InputBufferContext())
        assertEquals(NumberBarMode.SINGLE, singleRes.nextState.numberBarMode)
        assertEquals(listOf(InputAction.ToggleNumberBar(true)), singleRes.actions)

        val charRes = engine.onKey(EngineKeyEvent('ㄱ'.code), singleRes.nextState, editor, InputBufferContext())
        assertEquals(NumberBarMode.OFF, charRes.nextState.numberBarMode)

        val lockRes = engine.onKey(EngineKeyEvent(KeyCodes.NUM_BAR_LOCK), charRes.nextState, editor, InputBufferContext())
        assertEquals(NumberBarMode.LOCKED, lockRes.nextState.numberBarMode)

        val drawRes = engine.onKey(EngineKeyEvent(KeyCodes.HANDWRITING_TOGGLE), lockRes.nextState, editor, InputBufferContext())
        assertEquals(
            listOf(
                InputAction.CommitText("ㄱ"),
                InputAction.ToggleHandwriting,
            ),
            drawRes.actions,
        )
        assertFalse(drawRes.nextState.isComposing)
    }

    @Test
    fun `long-press tense jamo popups compose through Hangul automaton`() {
        val engine = KoreanEngine()
        val editor = EditorContext(supportsComposing = true)
        val buf = FakeEditorBuffer()
        var state = engine.onReset(KeyboardState(), editor)

        // Long-pressing ㅂ -> ㅃ then tapping ㅏ produces "빠" (not standalone "ㅃ아").
        val r1 = engine.onKey(
            EngineKeyEvent(code = 'ㅃ'.code, isLongPressSelection = true),
            state,
            editor,
            buf.context(),
        )
        buf.apply(r1.actions)
        state = r1.nextState

        val r2 = engine.onKey(EngineKeyEvent(code = 'ㅏ'.code), state, editor, buf.context())
        buf.apply(r2.actions)
        state = r2.nextState
        assertEquals("빠", buf.fullText())

        // Long-pressing ㄱ -> ㄲ as Jongseong then vowel splits cleanly via Goblin Fire ("빠까").
        val r3 = engine.onKey(
            EngineKeyEvent(code = 'ㄲ'.code, isLongPressSelection = true),
            state,
            editor,
            buf.context(),
        )
        buf.apply(r3.actions)
        state = r3.nextState
        assertEquals("빢", buf.fullText())

        val r4 = engine.onKey(EngineKeyEvent(code = 'ㅏ'.code), state, editor, buf.context())
        buf.apply(r4.actions)
        assertEquals("빠까", buf.fullText())
    }

    @Test
    fun `symbols cycling and URL-Email bottom rows reuse SymbolKeymaps cleanly`() {
        val engine = KoreanEngine()
        val state0 = engine.onReset(KeyboardState(), EditorContext())
        val symMain = engine.onKey(EngineKeyEvent(KeyCodes.SYMBOLS), state0, EditorContext(), InputBufferContext()).nextState
        assertEquals(KeyboardLayer.SYMBOLS_MAIN, symMain.layer)
        val symAlt = engine.onKey(EngineKeyEvent(KeyCodes.SYMBOLS), symMain, EditorContext(), InputBufferContext()).nextState
        assertEquals(KeyboardLayer.SYMBOLS_ALT, symAlt.layer)
        val symNumpad = engine.onKey(EngineKeyEvent(KeyCodes.SYMBOLS), symAlt, EditorContext(), InputBufferContext()).nextState
        assertEquals(KeyboardLayer.SYMBOLS_NUMPAD, symNumpad.layer)
        val backToMain = engine.onKey(EngineKeyEvent(KeyCodes.SYMBOLS), symNumpad, EditorContext(), InputBufferContext()).nextState
        assertEquals(KeyboardLayer.SYMBOLS_MAIN, backToMain.layer)
        val altToggle = engine.onKey(EngineKeyEvent(KeyCodes.ALT_SYMBOLS), backToMain, EditorContext(), InputBufferContext()).nextState
        assertEquals(KeyboardLayer.SYMBOLS_ALT, altToggle.layer)

        val urlLayout = engine.getLayout(state0, EditorContext(fieldType = FieldType.URL))
        assertTrue(urlLayout.rows.last().keys.any { it.code == KeyCodes.DOMAIN })
        assertEquals("Lat Kwat", urlLayout.spaceLabel)
    }
}
