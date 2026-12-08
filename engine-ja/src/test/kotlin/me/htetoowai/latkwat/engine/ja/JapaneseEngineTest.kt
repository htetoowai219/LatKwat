package me.htetoowai.latkwat.engine.ja

import me.htetoowai.latkwat.core.EditorContext
import me.htetoowai.latkwat.core.EngineKeyEvent
import me.htetoowai.latkwat.core.EngineResult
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
import me.htetoowai.latkwat.core.SymbolKeymaps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JapaneseEngineTest {

    private fun typeSequence(
        engine: JapaneseEngine,
        chars: String,
        initialState: KeyboardState = KeyboardState(activeEngineId = "ja"),
        editor: EditorContext = EditorContext(fieldType = FieldType.STANDARD),
    ): Pair<KeyboardState, EngineResult> {
        var state = initialState
        var composing = ""
        var lastResult = EngineResult(actions = emptyList(), nextState = state)
        for (ch in chars) {
            lastResult = engine.onKey(
                event = EngineKeyEvent(ch.code),
                state = state,
                editor = editor,
                buffer = InputBufferContext(composingText = composing),
            )
            state = lastResult.nextState
            for (action in lastResult.actions) {
                composing = when (action) {
                    is InputAction.SetComposingText -> action.text
                    is InputAction.CommitText,
                    InputAction.FinishComposingText,
                    -> ""
                    else -> composing
                }
            }
        }
        return state to lastResult
    }

    @Test
    fun `keymap renders enabled roma badge Row 0 punctuation Japanese period and Lat Kwat spacebar`() {
        val engine = JapaneseEngine()
        assertEquals("ja", engine.id)
        assertEquals("ja_JP", engine.localeTag)
        assertEquals(2, engine.supportedLayouts().size)
        assertEquals(listOf("romaji_qwerty", "flick_12"), engine.supportedLayouts().map { it.id })
        assertEquals("ローマ", engine.supportedLayouts().first().badgeLabel)

        val layout = engine.getLayout(
            state = KeyboardState(activeEngineId = "ja"),
            editor = EditorContext(fieldType = FieldType.STANDARD),
        )
        assertEquals(5, layout.rows.size)
        val row0 = layout.rows[0].keys
        assertEquals(KeyCodes.OPEN_SETTINGS, row0[0].code)
        assertEquals(KeyCodes.SWITCH_LAYOUT, row0[1].code)
        assertEquals("ローマ", row0[1].label)
        assertTrue(row0[1].enabled)
        assertEquals(KeyCodes.NUM_BAR_JA, row0[4].code)
        assertEquals(listOf("ー", "、", "？", "！", "〜"), row0.drop(5).map { it.label })

        val bottomRow = layout.rows[4].keys
        assertEquals(SymbolKeymaps.SPACEBAR_BRAND_LABEL, bottomRow[2].label)
        assertEquals(50f, bottomRow[2].widthWeight, 0.001f)
        assertEquals('。'.code, bottomRow[3].code)
        assertTrue(bottomRow[3].popupItems.any { it.label == "、" })
    }

    @Test
    fun `romaji typing keeps raw underlined romaji while candidates convert in background including stubs`() {
        val engine = JapaneseEngine()
        val (_, kResult) = typeSequence(engine, "k")
        assertEquals(
            listOf(InputAction.SetComposingText("k", cursorPosition = 1)),
            kResult.actions,
        )
        assertTrue(kResult.candidates.isEmpty())

        val engine2 = JapaneseEngine()
        val (_, sakuraResult) = typeSequence(engine2, "sakura")
        assertEquals(
            listOf(InputAction.SetComposingText("sakura", cursorPosition = 1)),
            sakuraResult.actions,
        )
        assertEquals(listOf("さくら", "サクラ"), sakuraResult.candidates)

        val (_, choonpuResult) = typeSequence(engine2, "ー")
        assertEquals(
            listOf(InputAction.SetComposingText("sakuraー", cursorPosition = 1)),
            choonpuResult.actions,
        )
        assertEquals(listOf("さくらー", "サクラー"), choonpuResult.candidates)

        val engine3 = JapaneseEngine()
        val (_, machResult) = typeSequence(engine3, "mach")
        assertEquals(
            listOf(InputAction.SetComposingText("mach", cursorPosition = 1)),
            machResult.actions,
        )
        assertEquals(listOf("ま", "マ"), machResult.candidates)

        val (_, machiResult) = typeSequence(engine3, "i")
        assertEquals(
            listOf(InputAction.SetComposingText("machi", cursorPosition = 1)),
            machiResult.actions,
        )
        assertEquals(listOf("まち", "マチ"), machiResult.candidates)
    }

    @Test
    fun `space commits top candidate without trailing space or commits single space when empty`() {
        val engine = JapaneseEngine()
        val (state, typed) = typeSequence(engine, "nihon")
        assertEquals(listOf(InputAction.SetComposingText("nihon", cursorPosition = 1)), typed.actions)
        assertEquals(listOf("にほん", "ニホン"), typed.candidates)

        val spaceCommit = engine.onKey(
            event = EngineKeyEvent(KeyCodes.SPACE),
            state = state,
            editor = EditorContext(),
            buffer = InputBufferContext(composingText = "nihon"),
        )
        assertEquals(listOf(InputAction.CommitText("にほん")), spaceCommit.actions)
        assertTrue(spaceCommit.candidates.isEmpty())

        val kanjiEngine = JapaneseEngine(
            candidateProvider = KanaCandidateProvider { reading ->
                if (reading == "まち") listOf("町", "街", "まち", "マチ") else listOf(reading)
            },
        )
        val (machiState, machiTyped) = typeSequence(kanjiEngine, "machi")
        assertEquals(listOf("町", "街", "まち", "マチ"), machiTyped.candidates)
        val kanjiSpaceCommit = kanjiEngine.onKey(
            event = EngineKeyEvent(KeyCodes.SPACE),
            state = machiState,
            editor = EditorContext(),
            buffer = InputBufferContext(composingText = "machi"),
        )
        assertEquals(listOf(InputAction.CommitText("町")), kanjiSpaceCommit.actions)

        val emptySpace = engine.onKey(
            event = EngineKeyEvent(KeyCodes.SPACE),
            state = spaceCommit.nextState,
            editor = EditorContext(),
            buffer = InputBufferContext(),
        )
        assertEquals(listOf(InputAction.CommitText(" ")), emptySpace.actions)
    }

    @Test
    fun `candidate selection commits without trailing space and shift commits hiragana then uppercase ASCII`() {
        val engine = JapaneseEngine()
        val (state, typed) = typeSequence(engine, "ramenn")
        assertEquals(listOf("らめん", "ラメン"), typed.candidates)

        val chipCommit = engine.onCandidateSelected(
            candidate = "ラメン",
            state = state,
            editor = EditorContext(),
            buffer = InputBufferContext(composingText = "ramenn"),
        )
        assertEquals(listOf(InputAction.CommitText("ラメン")), chipCommit.actions)
        assertTrue(chipCommit.candidates.isEmpty())

        val (composingState, _) = typeSequence(engine, "ka", chipCommit.nextState)
        val shifted = engine.onKey(
            event = EngineKeyEvent(KeyCodes.SHIFT),
            state = composingState,
            editor = EditorContext(),
            buffer = InputBufferContext(composingText = "ka"),
        )
        assertEquals(listOf(InputAction.CommitText("か")), shifted.actions)
        assertEquals(ShiftState.SHIFTED, shifted.nextState.shiftState)

        val asciiUpper = engine.onKey(
            event = EngineKeyEvent('a'.code),
            state = shifted.nextState,
            editor = EditorContext(),
            buffer = InputBufferContext(),
        )
        assertEquals(listOf(InputAction.CommitText("A")), asciiUpper.actions)
        assertEquals(ShiftState.OFF, asciiUpper.nextState.shiftState)
        assertTrue(asciiUpper.candidates.isEmpty())
    }

    @Test
    fun `punctuation enter and engine switch commit converted hiragana reading including trailing n`() {
        val engine = JapaneseEngine()
        val (state, _) = typeSequence(engine, "machi")
        val periodResult = engine.onKey(
            event = EngineKeyEvent('。'.code),
            state = state,
            editor = EditorContext(),
            buffer = InputBufferContext(composingText = "machi"),
        )
        assertEquals(
            listOf(InputAction.CommitText("まち"), InputAction.CommitText("。")),
            periodResult.actions,
        )

        val (state2, _) = typeSequence(engine, "kan", periodResult.nextState)
        val enterResult = engine.onKey(
            event = EngineKeyEvent(KeyCodes.ENTER),
            state = state2,
            editor = EditorContext(imeAction = ImeAction.SEARCH),
            buffer = InputBufferContext(composingText = "kan"),
        )
        assertEquals(
            listOf(InputAction.CommitText("かん"), InputAction.PerformEditorAction(ImeAction.SEARCH)),
            enterResult.actions,
        )

        val (state3, _) = typeSequence(engine, "nihon", enterResult.nextState)
        val switchResult = engine.onKey(
            event = EngineKeyEvent(KeyCodes.SWITCH_ENGINE, outputText = "en"),
            state = state3,
            editor = EditorContext(),
            buffer = InputBufferContext(composingText = "nihon"),
        )
        assertEquals(
            listOf(InputAction.CommitText("にほん"), InputAction.SwitchEngine(targetEngineId = "en")),
            switchResult.actions,
        )
    }

    @Test
    fun `backspace edits raw romaji char by char updating stub candidates until FinishComposingText and DEL`() {
        val engine = JapaneseEngine()
        val (state, _) = typeSequence(engine, "kak")

        val step1 = engine.onBackspace(
            isMultiTapReplace = false,
            state = state,
            editor = EditorContext(),
            buffer = InputBufferContext(composingText = "kak"),
        )
        assertEquals(listOf(InputAction.SetComposingText("ka", cursorPosition = 1)), step1.actions)
        assertEquals(listOf("か", "カ"), step1.candidates)

        val step2 = engine.onBackspace(
            isMultiTapReplace = false,
            state = step1.nextState,
            editor = EditorContext(),
            buffer = InputBufferContext(composingText = "ka"),
        )
        assertEquals(listOf(InputAction.SetComposingText("k", cursorPosition = 1)), step2.actions)
        assertTrue(step2.candidates.isEmpty())

        val step3 = engine.onBackspace(
            isMultiTapReplace = false,
            state = step2.nextState,
            editor = EditorContext(),
            buffer = InputBufferContext(composingText = "k"),
        )
        assertEquals(
            listOf(InputAction.SetComposingText("", cursorPosition = 1), InputAction.FinishComposingText),
            step3.actions,
        )
        assertTrue(step3.candidates.isEmpty())

        val step4 = engine.onBackspace(
            isMultiTapReplace = false,
            state = step3.nextState,
            editor = EditorContext(),
            buffer = InputBufferContext(),
        )
        assertEquals(listOf(InputAction.SendKeyEvent(LogicalKeyCode.DEL)), step4.actions)
    }

    @Test
    fun `non composing fields password url email and number bypass hiragana conversion`() {
        val engine = JapaneseEngine()
        for (editor in listOf(
            EditorContext(fieldType = FieldType.PASSWORD_OR_RAW, supportsComposing = false),
            EditorContext(fieldType = FieldType.PASSWORD_OR_RAW),
            EditorContext(fieldType = FieldType.URL, supportsComposing = false),
            EditorContext(fieldType = FieldType.EMAIL, supportsComposing = false),
            EditorContext(fieldType = FieldType.STANDARD, supportsComposing = false),
        )) {
            val (_, result) = typeSequence(engine, "ka", editor = editor)
            assertEquals(listOf(InputAction.CommitText("a")), result.actions)
            assertTrue(result.candidates.isEmpty())
        }

        val numberState = engine.onReset(
            KeyboardState(activeEngineId = "ja"),
            EditorContext(fieldType = FieldType.NUMBER, supportsComposing = false),
        )
        assertEquals(KeyboardLayer.SYMBOLS_NUMPAD, numberState.layer)
    }

    @Test
    fun `empty outputText with non-positive code returns NoOp safely`() {
        val engine = JapaneseEngine()
        val result = engine.onKey(
            EngineKeyEvent(code = 0, outputText = ""),
            KeyboardState(activeEngineId = "ja"),
            EditorContext(),
            InputBufferContext(),
        )
        assertEquals(listOf(InputAction.NoOp), result.actions)
    }

    @Test
    fun `number bar SINGLE cancels on romaji letter while digits and LOCKED persist`() {
        val engine = JapaneseEngine()
        val standard = EditorContext()

        val singleRes = engine.onKey(
            EngineKeyEvent(code = KeyCodes.NUM_BAR_JA),
            KeyboardState(activeEngineId = "ja"),
            standard,
            InputBufferContext(),
        )
        assertEquals(NumberBarMode.SINGLE, singleRes.nextState.numberBarMode)

        val digitRes = engine.onKey(
            EngineKeyEvent(code = '9'.code, outputText = "9"),
            singleRes.nextState,
            standard,
            InputBufferContext(),
        )
        assertEquals(NumberBarMode.SINGLE, digitRes.nextState.numberBarMode)

        val romajiRes = engine.onKey(
            EngineKeyEvent(code = 'k'.code),
            digitRes.nextState,
            standard,
            InputBufferContext(),
        )
        assertEquals(NumberBarMode.OFF, romajiRes.nextState.numberBarMode)

        val lockRes = engine.onKey(
            EngineKeyEvent(code = KeyCodes.NUM_BAR_LOCK),
            KeyboardState(activeEngineId = "ja", numberBarMode = NumberBarMode.SINGLE),
            standard,
            InputBufferContext(),
        )
        assertEquals(NumberBarMode.LOCKED, lockRes.nextState.numberBarMode)

        val romajiWhileLocked = engine.onKey(
            EngineKeyEvent(code = 'a'.code),
            lockRes.nextState,
            standard,
            InputBufferContext(),
        )
        assertEquals(NumberBarMode.LOCKED, romajiWhileLocked.nextState.numberBarMode)
    }
}
