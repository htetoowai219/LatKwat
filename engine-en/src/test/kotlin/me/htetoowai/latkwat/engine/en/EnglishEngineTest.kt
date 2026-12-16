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
import me.htetoowai.latkwat.core.NumberBarMode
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

        // Globe emits SwitchEngine(null) across symbol and alphabet layers
        val globeFromSym = engine.onKey(
            EngineKeyEvent(KeyCodes.GLOBE),
            KeyboardState(layer = KeyboardLayer.SYMBOLS_MAIN),
            standard,
            InputBufferContext(),
        )
        assertEquals(listOf(InputAction.SwitchEngine(null)), globeFromSym.actions)

        // Globe in ALPHABET emits SwitchEngine
        val globeFromAlpha = engine.onKey(
            EngineKeyEvent(KeyCodes.GLOBE),
            KeyboardState(layer = KeyboardLayer.ALPHABET),
            standard,
            InputBufferContext(),
        )
        assertEquals(listOf(InputAction.SwitchEngine(null)), globeFromAlpha.actions)

        // SETTINGS (long-press Spacebar) emits ShowChangeKeyboardDialog
        val dialog = engine.onKey(
            EngineKeyEvent(KeyCodes.SETTINGS),
            KeyboardState(layer = KeyboardLayer.ALPHABET),
            standard,
            InputBufferContext(),
        )
        assertEquals(listOf(InputAction.ShowChangeKeyboardDialog), dialog.actions)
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
            KeyboardState(numberBarMode = NumberBarMode.OFF),
            EditorContext(),
            InputBufferContext(),
        )
        assertEquals(NumberBarMode.SINGLE, toggleRes.nextState.numberBarMode)
        assertTrue(toggleRes.nextState.numberBarVisible)
        assertEquals(listOf(InputAction.ToggleNumberBar(true)), toggleRes.actions)

        val digitTap = engine.onKey(
            EngineKeyEvent('7'.code, outputText = "7"),
            toggleRes.nextState,
            EditorContext(),
            InputBufferContext(),
        )
        assertEquals(NumberBarMode.SINGLE, digitTap.nextState.numberBarMode)

        val letterTap = engine.onKey(
            EngineKeyEvent('a'.code),
            digitTap.nextState,
            EditorContext(),
            InputBufferContext(),
        )
        assertEquals(NumberBarMode.OFF, letterTap.nextState.numberBarMode)
        assertFalse(letterTap.nextState.numberBarVisible)
        assertTrue(InputAction.ToggleNumberBar(false) in letterTap.actions)

        val lockRes = engine.onKey(
            EngineKeyEvent(KeyCodes.NUM_BAR_LOCK),
            KeyboardState(numberBarMode = NumberBarMode.SINGLE),
            EditorContext(),
            InputBufferContext(),
        )
        assertEquals(NumberBarMode.LOCKED, lockRes.nextState.numberBarMode)

        val letterWhileLocked = engine.onKey(
            EngineKeyEvent('b'.code),
            lockRes.nextState,
            EditorContext(),
            InputBufferContext(),
        )
        assertEquals(NumberBarMode.LOCKED, letterWhileLocked.nextState.numberBarMode)

        val lockOff = engine.onKey(
            EngineKeyEvent(KeyCodes.NUM_BAR_EN),
            letterWhileLocked.nextState,
            EditorContext(),
            InputBufferContext(),
        )
        assertEquals(NumberBarMode.OFF, lockOff.nextState.numberBarMode)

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

        val clipboard = engine.onKey(
            EngineKeyEvent(KeyCodes.CLIPBOARD),
            KeyboardState(),
            standard,
            InputBufferContext(composingText = "th"),
        )
        assertEquals(listOf(InputAction.FinishComposingText, InputAction.ToggleClipboardDrawer), clipboard.actions)

        val paste = engine.onKey(
            EngineKeyEvent(KeyCodes.PASTE),
            KeyboardState(),
            standard,
            InputBufferContext(composingText = "th"),
        )
        assertEquals(listOf(InputAction.FinishComposingText, InputAction.PasteClipboard), paste.actions)
    }

    @Test
    fun `double space period replaces rapid trailing space after word char and respects toggle and timing`() {
        val standard = EditorContext(fieldType = FieldType.STANDARD, supportsComposing = true, autoCapsMode = true)
        val enabledState = KeyboardState(doubleSpacePeriodEnabled = true)

        // First space records timestamp.
        val sp1 = engine.onKey(
            EngineKeyEvent(KeyCodes.SPACE, eventTimeMs = 1_000L),
            enabledState,
            standard,
            InputBufferContext(textBeforeCursor = "hello"),
        )
        assertEquals(listOf(InputAction.CommitText(" ")), sp1.actions)

        // Second space within 450ms replaces " " with ". " and activates auto-cap SHIFTED.
        val sp2 = engine.onKey(
            EngineKeyEvent(KeyCodes.SPACE, eventTimeMs = 1_350L),
            sp1.nextState,
            standard,
            InputBufferContext(textBeforeCursor = "hello "),
        )
        assertEquals(
            listOf(
                InputAction.DeleteSurroundingText(beforeLength = 1, afterLength = 0),
                InputAction.CommitText(". "),
            ),
            sp2.actions,
        )
        assertEquals(ShiftState.SHIFTED, sp2.nextState.shiftState)

        // Immediate 3rd space only emits normal space (window cleared + prefix not word char).
        val sp3 = engine.onKey(
            EngineKeyEvent(KeyCodes.SPACE, eventTimeMs = 1_500L),
            sp2.nextState,
            standard,
            InputBufferContext(textBeforeCursor = "hello. "),
        )
        assertEquals(listOf(InputAction.CommitText(" ")), sp3.actions)

        // Works after digits too ("v3" -> "v3. ").
        val d1 = engine.onKey(
            EngineKeyEvent(KeyCodes.SPACE, eventTimeMs = 2_000L),
            enabledState,
            standard,
            InputBufferContext(textBeforeCursor = "v3"),
        )
        assertEquals(listOf(InputAction.CommitText(" ")), d1.actions)
        val d2 = engine.onKey(
            EngineKeyEvent(KeyCodes.SPACE, eventTimeMs = 2_450L),
            d1.nextState,
            standard,
            InputBufferContext(textBeforeCursor = "v3 "),
        )
        assertEquals(
            listOf(
                InputAction.DeleteSurroundingText(beforeLength = 1, afterLength = 0),
                InputAction.CommitText(". "),
            ),
            d2.actions,
        )

        // Slow tap (> 450ms) does NOT trigger period.
        val slow1 = engine.onKey(
            EngineKeyEvent(KeyCodes.SPACE, eventTimeMs = 3_000L),
            enabledState,
            standard,
            InputBufferContext(textBeforeCursor = "word"),
        )
        assertEquals(listOf(InputAction.CommitText(" ")), slow1.actions)
        val slow2 = engine.onKey(
            EngineKeyEvent(KeyCodes.SPACE, eventTimeMs = 3_451L),
            slow1.nextState,
            standard,
            InputBufferContext(textBeforeCursor = "word "),
        )
        assertEquals(listOf(InputAction.CommitText(" ")), slow2.actions)

        // Disabled toggle does NOT trigger period even within 450ms.
        val disabledState = KeyboardState(doubleSpacePeriodEnabled = false)
        val off1 = engine.onKey(
            EngineKeyEvent(KeyCodes.SPACE, eventTimeMs = 4_000L),
            disabledState,
            standard,
            InputBufferContext(textBeforeCursor = "word"),
        )
        assertEquals(listOf(InputAction.CommitText(" ")), off1.actions)
        val off2 = engine.onKey(
            EngineKeyEvent(KeyCodes.SPACE, eventTimeMs = 4_200L),
            off1.nextState,
            standard,
            InputBufferContext(textBeforeCursor = "word "),
        )
        assertEquals(listOf(InputAction.CommitText(" ")), off2.actions)
    }

    @Test
    fun `smart punctuation spacing strips candidate trailing space across all 6 marks and clears on other actions`() {
        val standard = EditorContext(fieldType = FieldType.STANDARD, supportsComposing = true)
        val punctuationMarks = listOf('.', ',', '!', '?', ':', ';')

        for (mark in punctuationMarks) {
            val freshEngine = EnglishEngine()
            val cand = freshEngine.onCandidateSelected(
                candidate = "hello",
                state = KeyboardState(),
                editor = standard,
                buffer = InputBufferContext(composingText = "he"),
            )
            assertEquals(listOf(InputAction.CommitText("hello ")), cand.actions)

            // Switching to symbol layer or toggling Shift keeps pending trailing space alive.
            val sym = freshEngine.onKey(
                EngineKeyEvent(KeyCodes.SYMBOLS),
                cand.nextState,
                standard,
                InputBufferContext(textBeforeCursor = "hello "),
            )
            val punctRes = freshEngine.onKey(
                EngineKeyEvent(mark.code),
                sym.nextState,
                standard,
                InputBufferContext(textBeforeCursor = "hello "),
            )
            assertEquals(
                "Expected space removal for '$mark'",
                listOf(
                    InputAction.DeleteSurroundingText(beforeLength = 1, afterLength = 0),
                    InputAction.CommitText(mark.toString()),
                ),
                punctRes.actions,
            )

            // Second punctuation tap does NOT delete again.
            val secondPunct = freshEngine.onKey(
                EngineKeyEvent(mark.code),
                punctRes.nextState,
                standard,
                InputBufferContext(textBeforeCursor = "hello$mark "),
            )
            assertEquals(listOf(InputAction.CommitText(mark.toString())), secondPunct.actions)
        }

        // Manual space (no candidate tap) is never stripped.
        val manualEngine = EnglishEngine()
        manualEngine.onKey(EngineKeyEvent(KeyCodes.SPACE, eventTimeMs = 1_000L), KeyboardState(), standard, InputBufferContext(textBeforeCursor = "hi"))
        val manualPeriod = manualEngine.onKey(EngineKeyEvent('.'.code), KeyboardState(), standard, InputBufferContext(textBeforeCursor = "hi "))
        assertEquals(listOf(InputAction.CommitText(".")), manualPeriod.actions)

        // Cursor move clears pending trailing space.
        val movedEngine = EnglishEngine()
        movedEngine.onCandidateSelected("world", KeyboardState(), standard, InputBufferContext(composingText = "wo"))
        movedEngine.onCursorMoved()
        val periodAfterMove = movedEngine.onKey(EngineKeyEvent('.'.code), KeyboardState(), standard, InputBufferContext(textBeforeCursor = "world "))
        assertEquals(listOf(InputAction.CommitText(".")), periodAfterMove.actions)
    }

    @Test
    fun `autoCapitalizeEnabled controls sentence-start caps on reset, punctuation+space, and non-standard fields`() {
        val standardNoPlatformCaps = EditorContext(
            fieldType = FieldType.STANDARD,
            supportsComposing = true,
            autoCapsMode = false,
        )
        val standardWithPlatformCaps = EditorContext(
            fieldType = FieldType.STANDARD,
            supportsComposing = true,
            autoCapsMode = true,
        )

        // Policy fallback: empty buffer or sentence terminator + whitespace -> true only when enabled in standard field.
        assertTrue(EnglishAutoCapsPolicy.shouldAutoCapitalize(true, standardNoPlatformCaps, ""))
        assertTrue(EnglishAutoCapsPolicy.shouldAutoCapitalize(true, standardNoPlatformCaps, "Hello. "))
        assertTrue(EnglishAutoCapsPolicy.shouldAutoCapitalize(true, standardNoPlatformCaps, "Why? "))
        assertTrue(EnglishAutoCapsPolicy.shouldAutoCapitalize(true, standardNoPlatformCaps, "Wow!\n"))
        assertFalse(EnglishAutoCapsPolicy.shouldAutoCapitalize(true, standardNoPlatformCaps, "hello "))
        assertFalse(EnglishAutoCapsPolicy.shouldAutoCapitalize(true, standardNoPlatformCaps, "Hello."))
        assertFalse(EnglishAutoCapsPolicy.shouldAutoCapitalize(false, standardWithPlatformCaps, ""))
        assertFalse(EnglishAutoCapsPolicy.shouldAutoCapitalize(false, standardNoPlatformCaps, "Hello. "))
        assertFalse(
            EnglishAutoCapsPolicy.shouldAutoCapitalize(
                true,
                EditorContext(fieldType = FieldType.URL, supportsComposing = false, autoCapsMode = true),
                "https://a. ",
            ),
        )
        assertFalse(
            EnglishAutoCapsPolicy.shouldAutoCapitalize(
                true,
                EditorContext(fieldType = FieldType.EMAIL, supportsComposing = false, autoCapsMode = true),
                "",
            ),
        )
        assertFalse(
            EnglishAutoCapsPolicy.shouldAutoCapitalize(
                true,
                EditorContext(fieldType = FieldType.PASSWORD_OR_RAW, supportsComposing = false, autoCapsMode = true),
                "",
            ),
        )

        // Engine onReset honors autoCapitalizeEnabled = false even when EditorContext.autoCapsMode = true.
        val engine = EnglishEngine()
        val disabledReset = engine.onReset(
            state = KeyboardState(autoCapitalizeEnabled = false),
            editor = standardWithPlatformCaps,
        )
        assertEquals(ShiftState.OFF, disabledReset.shiftState)

        // Single Space after ".", "!", "?" promotes OFF -> SHIFTED only when autoCapitalizeEnabled = true.
        for (ending in listOf("Hello.", "Why?", "Done!")) {
            val resOn = engine.onKey(
                event = EngineKeyEvent(KeyCodes.SPACE, eventTimeMs = 1_000L),
                state = KeyboardState(autoCapitalizeEnabled = true, shiftState = ShiftState.OFF),
                editor = standardNoPlatformCaps,
                buffer = InputBufferContext(textBeforeCursor = ending),
            )
            assertEquals(ShiftState.SHIFTED, resOn.nextState.shiftState)

            val resOff = engine.onKey(
                event = EngineKeyEvent(KeyCodes.SPACE, eventTimeMs = 2_000L),
                state = KeyboardState(autoCapitalizeEnabled = false, shiftState = ShiftState.OFF),
                editor = standardWithPlatformCaps,
                buffer = InputBufferContext(textBeforeCursor = ending),
            )
            assertEquals(ShiftState.OFF, resOff.nextState.shiftState)
        }

        // Double-space period suppresses auto-cap when autoCapitalizeEnabled = false.
        val dspOff = EnglishEngine()
        val sp1 = dspOff.onKey(
            event = EngineKeyEvent(KeyCodes.SPACE, eventTimeMs = 1_000L),
            state = KeyboardState(doubleSpacePeriodEnabled = true, autoCapitalizeEnabled = false),
            editor = standardWithPlatformCaps,
            buffer = InputBufferContext(textBeforeCursor = "hi"),
        )
        val sp2 = dspOff.onKey(
            event = EngineKeyEvent(KeyCodes.SPACE, eventTimeMs = 1_200L),
            state = sp1.nextState,
            editor = standardWithPlatformCaps,
            buffer = InputBufferContext(textBeforeCursor = "hi "),
        )
        assertEquals(
            listOf(
                InputAction.DeleteSurroundingText(beforeLength = 1, afterLength = 0),
                InputAction.CommitText(". "),
            ),
            sp2.actions,
        )
        assertEquals(ShiftState.OFF, sp2.nextState.shiftState)

        // CAPS_LOCK stays locked after punctuation + space.
        val capsRes = engine.onKey(
            event = EngineKeyEvent(KeyCodes.SPACE, eventTimeMs = 3_000L),
            state = KeyboardState(autoCapitalizeEnabled = true, shiftState = ShiftState.CAPS_LOCK),
            editor = standardNoPlatformCaps,
            buffer = InputBufferContext(textBeforeCursor = "LOUD."),
        )
        assertEquals(ShiftState.CAPS_LOCK, capsRes.nextState.shiftState)
    }
}
