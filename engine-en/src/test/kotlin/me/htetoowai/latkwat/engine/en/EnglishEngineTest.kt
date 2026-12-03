package me.htetoowai.latkwat.engine.en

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
import me.htetoowai.latkwat.core.ShiftState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnglishEngineTest {

    private val engine = EnglishEngine()

    @Test
    fun `shift transitions OFF to SHIFTED auto-resets after character and CAPS_LOCK persists`() {
        val standard = EditorContext(fieldType = FieldType.STANDARD, supportsComposing = true)
        var state = KeyboardState()

        // Tap Shift -> SHIFTED
        state = engine.onKey(EngineKeyEvent(KeyCodes.SHIFT), state, standard, InputBufferContext()).nextState
        assertEquals(ShiftState.SHIFTED, state.shiftState)

        // Type 'a' -> emits 'A' composing and resets Shift to OFF
        val res1 = engine.onKey(EngineKeyEvent('a'.code), state, standard, InputBufferContext())
        assertEquals(listOf(InputAction.SetComposingText("A", 1)), res1.actions)
        assertEquals(ShiftState.OFF, res1.nextState.shiftState)

        // Long-press / double-tap Shift Lock -> CAPS_LOCK
        state = engine.onKey(EngineKeyEvent(KeyCodes.SHIFT_LOCK), res1.nextState, standard, InputBufferContext()).nextState
        assertEquals(ShiftState.CAPS_LOCK, state.shiftState)

        // Multiple characters stay uppercase and CAPS_LOCK persists
        val res2 = engine.onKey(EngineKeyEvent('b'.code), state, standard, InputBufferContext(composingText = "A"))
        assertEquals(listOf(InputAction.SetComposingText("AB", 1)), res2.actions)
        assertEquals(ShiftState.CAPS_LOCK, res2.nextState.shiftState)

        // Tap Shift in CAPS_LOCK -> OFF
        val res3 = engine.onKey(EngineKeyEvent(KeyCodes.SHIFT), res2.nextState, standard, InputBufferContext())
        assertEquals(ShiftState.OFF, res3.nextState.shiftState)
    }

    @Test
    fun `symbol layer cycling and alt toggle and auto return on space enter globe`() {
        val standard = EditorContext()
        var state = KeyboardState(layer = KeyboardLayer.ALPHABET)

        // #12 cycles ALPHABET -> SYMBOLS_MAIN -> SYMBOLS_ALT -> SYMBOLS_NUMPAD -> SYMBOLS_MAIN
        state = engine.onKey(EngineKeyEvent(KeyCodes.SYMBOLS), state, standard, InputBufferContext()).nextState
        assertEquals(KeyboardLayer.SYMBOLS_MAIN, state.layer)

        state = engine.onKey(EngineKeyEvent(KeyCodes.SYMBOLS), state, standard, InputBufferContext()).nextState
        assertEquals(KeyboardLayer.SYMBOLS_ALT, state.layer)

        state = engine.onKey(EngineKeyEvent(KeyCodes.SYMBOLS), state, standard, InputBufferContext()).nextState
        assertEquals(KeyboardLayer.SYMBOLS_NUMPAD, state.layer)

        state = engine.onKey(EngineKeyEvent(KeyCodes.SYMBOLS), state, standard, InputBufferContext()).nextState
        assertEquals(KeyboardLayer.SYMBOLS_MAIN, state.layer)

        // '...' (-6) toggles SYMBOLS_MAIN <-> SYMBOLS_ALT
        state = engine.onKey(EngineKeyEvent(KeyCodes.ALT_SYMBOLS), state, standard, InputBufferContext()).nextState
        assertEquals(KeyboardLayer.SYMBOLS_ALT, state.layer)

        state = engine.onKey(EngineKeyEvent(KeyCodes.ALT_SYMBOLS), state, standard, InputBufferContext()).nextState
        assertEquals(KeyboardLayer.SYMBOLS_MAIN, state.layer)

        // Space in symbol layer commits space and returns to ALPHABET
        val spaceRes = engine.onKey(EngineKeyEvent(KeyCodes.SPACE), state, standard, InputBufferContext())
        assertEquals(listOf(InputAction.CommitText(" ")), spaceRes.actions)
        assertEquals(KeyboardLayer.ALPHABET, spaceRes.nextState.layer)

        // Enter in symbol layer performs action and returns to ALPHABET
        val searchEditor = EditorContext(imeAction = ImeAction.SEARCH)
        val enterRes = engine.onKey(
            EngineKeyEvent(KeyCodes.ENTER),
            KeyboardState(layer = KeyboardLayer.SYMBOLS_ALT),
            searchEditor,
            InputBufferContext(),
        )
        assertEquals(listOf(InputAction.PerformEditorAction(ImeAction.SEARCH)), enterRes.actions)
        assertEquals(KeyboardLayer.ALPHABET, enterRes.nextState.layer)

        // Globe in symbol layer returns to ALPHABET without SwitchEngine
        val globeFromSym = engine.onKey(
            EngineKeyEvent(KeyCodes.GLOBE),
            KeyboardState(layer = KeyboardLayer.SYMBOLS_MAIN),
            standard,
            InputBufferContext(),
        )
        assertTrue(globeFromSym.actions.isEmpty())
        assertEquals(KeyboardLayer.ALPHABET, globeFromSym.nextState.layer)

        // Globe in ALPHABET emits SwitchEngine
        val globeFromAlpha = engine.onKey(
            EngineKeyEvent(KeyCodes.GLOBE),
            KeyboardState(layer = KeyboardLayer.ALPHABET),
            standard,
            InputBufferContext(),
        )
        assertEquals(listOf(InputAction.SwitchEngine(null)), globeFromAlpha.actions)
    }

    @Test
    fun `shift backspace deletes composing word or surrounding word`() {
        val standard = EditorContext()
        val composingRes = engine.onKey(
            EngineKeyEvent(KeyCodes.DELETE_WORD, isShifted = true),
            KeyboardState(shiftState = ShiftState.SHIFTED),
            standard,
            InputBufferContext(composingText = "hello", textBeforeCursor = "hello"),
        )
        assertEquals(
            listOf(InputAction.SetComposingText("", 1), InputAction.FinishComposingText),
            composingRes.actions,
        )
        assertEquals(ShiftState.OFF, composingRes.nextState.shiftState)

        val surroundingRes = engine.onKey(
            EngineKeyEvent(KeyCodes.DELETE_WORD, isShifted = true),
            KeyboardState(shiftState = ShiftState.SHIFTED),
            standard,
            InputBufferContext(composingText = "", textBeforeCursor = "foo bar  "),
        )
        assertEquals(listOf(InputAction.DeleteSurroundingText(beforeLength = 5, afterLength = 0)), surroundingRes.actions)

        val selectedWordDel = engine.onKey(
            EngineKeyEvent(KeyCodes.DELETE_WORD, isShifted = true),
            KeyboardState(shiftState = ShiftState.SHIFTED),
            standard,
            InputBufferContext(composingText = "", textBeforeCursor = "foo ", hasSelection = true),
        )
        assertEquals(listOf(InputAction.SendKeyEvent(LogicalKeyCode.DEL)), selectedWordDel.actions)
        assertEquals(ShiftState.OFF, selectedWordDel.nextState.shiftState)
    }

    @Test
    fun `non-composing password and url fields commit directly with zero composing actions`() {
        val passwordEditor = EditorContext(
            fieldType = FieldType.PASSWORD_OR_RAW,
            supportsComposing = false,
            autoCapsMode = false,
        )
        val res = engine.onKey(
            EngineKeyEvent('p'.code),
            KeyboardState(),
            passwordEditor,
            InputBufferContext(),
        )
        assertEquals(listOf(InputAction.CommitText("p")), res.actions)
        assertFalse(res.actions.any { it is InputAction.SetComposingText })

        val urlEditor = EditorContext(fieldType = FieldType.URL, supportsComposing = false)
        val domainRes = engine.onKey(
            EngineKeyEvent(KeyCodes.DOMAIN, outputText = ".org"),
            KeyboardState(),
            urlEditor,
            InputBufferContext(),
        )
        assertEquals(listOf(InputAction.CommitText(".org")), domainRes.actions)
    }

    @Test
    fun `number bar toggle flips visibility and onReset applies autoCaps only for standard`() {
        val toggleRes = engine.onKey(
            EngineKeyEvent(KeyCodes.NUM_BAR_EN),
            KeyboardState(numberBarVisible = false),
            EditorContext(),
            InputBufferContext(),
        )
        assertTrue(toggleRes.nextState.numberBarVisible)
        assertEquals(listOf(InputAction.ToggleNumberBar(true)), toggleRes.actions)

        val autoCapReset = engine.onReset(
            KeyboardState(layer = KeyboardLayer.SYMBOLS_MAIN, shiftState = ShiftState.OFF),
            EditorContext(fieldType = FieldType.STANDARD, autoCapsMode = true),
        )
        assertEquals(KeyboardLayer.ALPHABET, autoCapReset.layer)
        assertEquals(ShiftState.SHIFTED, autoCapReset.shiftState)

        val numberReset = engine.onReset(
            KeyboardState(),
            EditorContext(fieldType = FieldType.NUMBER, supportsComposing = false, autoCapsMode = true),
        )
        assertEquals(KeyboardLayer.SYMBOLS_NUMPAD, numberReset.layer)
        assertEquals(ShiftState.OFF, numberReset.shiftState)
    }

    @Test
    fun `row 0 punctuation shifted code and normal backspace work cleanly`() {
        val standard = EditorContext()
        val shiftedQuestion = engine.onKey(
            EngineKeyEvent('!'.code, outputText = "!", isShifted = true),
            KeyboardState(shiftState = ShiftState.SHIFTED),
            standard,
            InputBufferContext(composingText = "hi"),
        )
        assertEquals(
            listOf(InputAction.FinishComposingText, InputAction.CommitText("!")),
            shiftedQuestion.actions,
        )
        assertEquals(ShiftState.OFF, shiftedQuestion.nextState.shiftState)

        val bsComposing = engine.onBackspace(
            isMultiTapReplace = false,
            state = KeyboardState(),
            editor = standard,
            buffer = InputBufferContext(composingText = "hi"),
        )
        assertEquals(listOf(InputAction.SetComposingText("h", 1)), bsComposing.actions)

        val bsEmpty = engine.onBackspace(
            isMultiTapReplace = false,
            state = KeyboardState(),
            editor = standard,
            buffer = InputBufferContext(),
        )
        assertEquals(listOf(InputAction.SendKeyEvent(LogicalKeyCode.DEL)), bsEmpty.actions)

        val bsNonComposing = engine.onBackspace(
            isMultiTapReplace = false,
            state = KeyboardState(),
            editor = standard,
            buffer = InputBufferContext(composingText = "", textBeforeCursor = "😀", hasSelection = true),
        )
        assertEquals(listOf(InputAction.SendKeyEvent(LogicalKeyCode.DEL)), bsNonComposing.actions)
    }

    @Test
    fun `long press popup selection preserves lowercase under shift and resets one-shot shift`() {
        val standard = EditorContext()
        val res = engine.onKey(
            EngineKeyEvent('é'.code, isShifted = false, isLongPressSelection = true),
            KeyboardState(shiftState = ShiftState.SHIFTED),
            standard,
            InputBufferContext(composingText = "c"),
        )
        assertEquals(
            listOf(InputAction.FinishComposingText, InputAction.CommitText("é")),
            res.actions,
        )
        assertEquals(ShiftState.OFF, res.nextState.shiftState)
    }

    @Test
    fun `composing populates live candidates updates on backspace and commits with trailing space on selection`() {
        val standard = EditorContext(fieldType = FieldType.STANDARD, supportsComposing = true)

        // Typing 't' then 'h' returns prefix candidates
        val r1 = engine.onKey(EngineKeyEvent('t'.code), KeyboardState(), standard, InputBufferContext())
        assertTrue(r1.candidates.isNotEmpty())
        assertTrue(r1.candidates.all { it.startsWith("t", ignoreCase = true) })

        val r2 = engine.onKey(
            EngineKeyEvent('h'.code),
            r1.nextState,
            standard,
            InputBufferContext(composingText = "t"),
        )
        assertTrue(r2.candidates.contains("the"))

        // Tapping Shift or Number Bar preserves active candidates
        val shiftToggle = engine.onKey(
            EngineKeyEvent(KeyCodes.SHIFT),
            r2.nextState,
            standard,
            InputBufferContext(composingText = "th"),
        )
        assertEquals(r2.candidates, shiftToggle.candidates)

        val numBarToggle = engine.onKey(
            EngineKeyEvent(KeyCodes.NUM_BAR_EN),
            r2.nextState,
            standard,
            InputBufferContext(composingText = "th"),
        )
        assertEquals(r2.candidates, numBarToggle.candidates)

        // Backspace from "th" to "t" updates candidates live
        val bs = engine.onBackspace(
            isMultiTapReplace = false,
            state = r2.nextState,
            editor = standard,
            buffer = InputBufferContext(composingText = "th"),
        )
        assertEquals(listOf(InputAction.SetComposingText("t", 1)), bs.actions)
        assertEquals(r1.candidates, bs.candidates)

        // Backspace to empty clears candidates
        val bsEmpty = engine.onBackspace(
            isMultiTapReplace = false,
            state = bs.nextState,
            editor = standard,
            buffer = InputBufferContext(composingText = "t"),
        )
        assertTrue(bsEmpty.candidates.isEmpty())

        // Candidate selection commits "$candidate ", resets one-shot shift, and clears candidates
        val selected = engine.onCandidateSelected(
            candidate = "there",
            state = KeyboardState(shiftState = ShiftState.SHIFTED),
            editor = standard,
            buffer = InputBufferContext(composingText = "th"),
        )
        assertEquals(listOf(InputAction.CommitText("there ")), selected.actions)
        assertEquals(ShiftState.OFF, selected.nextState.shiftState)
        assertTrue(selected.candidates.isEmpty())

        // Space clears candidates
        val space = engine.onKey(
            EngineKeyEvent(KeyCodes.SPACE),
            r2.nextState,
            standard,
            InputBufferContext(composingText = "th"),
        )
        assertTrue(space.candidates.isEmpty())
    }

    @Test
    fun `password fields suppress candidates and row 0 actions finish composing`() {
        val password = EditorContext(fieldType = FieldType.PASSWORD_OR_RAW, supportsComposing = false)
        val pw = engine.onKey(EngineKeyEvent('t'.code), KeyboardState(), password, InputBufferContext())
        assertTrue(pw.candidates.isEmpty())

        val standard = EditorContext()
        val settings = engine.onKey(
            EngineKeyEvent(KeyCodes.OPEN_SETTINGS),
            KeyboardState(),
            standard,
            InputBufferContext(composingText = "th"),
        )
        assertEquals(listOf(InputAction.FinishComposingText, InputAction.OpenSettings), settings.actions)
        assertTrue(settings.candidates.isEmpty())

        val handwriting = engine.onKey(
            EngineKeyEvent(KeyCodes.HANDWRITING_TOGGLE),
            KeyboardState(),
            standard,
            InputBufferContext(composingText = "th"),
        )
        assertEquals(listOf(InputAction.FinishComposingText, InputAction.ToggleHandwriting), handwriting.actions)

        val paste = engine.onKey(
            EngineKeyEvent(KeyCodes.PASTE),
            KeyboardState(),
            standard,
            InputBufferContext(composingText = "th"),
        )
        assertEquals(listOf(InputAction.FinishComposingText, InputAction.PasteClipboard), paste.actions)
    }
}
