package me.htetoowai.latkwat.engine.my

import me.htetoowai.latkwat.core.EditorContext
import me.htetoowai.latkwat.core.EngineKeyEvent
import me.htetoowai.latkwat.core.FieldType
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

class BurmeseEngineTest {

    @Test
    fun `engine identity and auto-caps suppression work as specified`() {
        val engine = BurmeseEngine()
        assertEquals("my", engine.id)
        assertEquals("Unicode", engine.displayName)
        assertEquals("my_MM", engine.localeTag)
        assertFalse(engine.supportsAutoCaps)

        val resetState = engine.onReset(
            state = KeyboardState(activeEngineId = "en", layer = KeyboardLayer.SYMBOLS_MAIN, shiftState = ShiftState.SHIFTED),
            editor = EditorContext(fieldType = FieldType.STANDARD, autoCapsMode = true),
        )
        assertEquals("my", resetState.activeEngineId)
        assertEquals(KeyboardLayer.ALPHABET, resetState.layer)
        assertEquals(ShiftState.OFF, resetState.shiftState)
    }

    @Test
    fun `double tap respects 700ms timeout third tap restart and doubleTapEnabled toggle`() {
        val engine = BurmeseEngine()
        val standard = EditorContext()
        val enabledState = KeyboardState(activeEngineId = "my", doubleTapEnabled = true)

        // Tap 1 at 1000 ms -> ခ
        val r1 = engine.onKey(
            EngineKeyEvent(code = 'ခ'.code, doubleTapCode = 'ဃ'.code, eventTimeMs = 1_000L),
            enabledState,
            standard,
            InputBufferContext(),
        )
        assertEquals(listOf(InputAction.SetComposingText("ခ", 1)), r1.actions)

        // Tap 2 at 1700 ms (exactly 700 ms) -> replaces ခ with ဃ
        val r2 = engine.onKey(
            EngineKeyEvent(code = 'ခ'.code, doubleTapCode = 'ဃ'.code, eventTimeMs = 1_700L),
            r1.nextState,
            standard,
            InputBufferContext(composingText = "ခ", textBeforeCursor = "ခ"),
        )
        assertEquals(listOf(InputAction.SetComposingText("ဃ", 1)), r2.actions)

        // Tap 3 at 1900 ms (200 ms later) starts fresh -> ဃခ (not ဃဃ!)
        val r3 = engine.onKey(
            EngineKeyEvent(code = 'ခ'.code, doubleTapCode = 'ဃ'.code, eventTimeMs = 1_900L),
            r2.nextState,
            standard,
            InputBufferContext(composingText = "ဃ", textBeforeCursor = "ဃ"),
        )
        assertEquals(listOf(InputAction.SetComposingText("ဃခ", 1)), r3.actions)

        // > 700 ms timeout expires -> appends ခ instead of replacing
        val r4 = engine.onKey(
            EngineKeyEvent(code = 'ခ'.code, doubleTapCode = 'ဃ'.code, eventTimeMs = 2_700L),
            r3.nextState,
            standard,
            InputBufferContext(composingText = "ဃခ", textBeforeCursor = "ဃခ"),
        )
        assertEquals(listOf(InputAction.SetComposingText("ဃခခ", 1)), r4.actions)

        // doubleTapEnabled = false -> rapid taps emit ခခ, while long-press popup emits ဃ
        val disabledState = KeyboardState(activeEngineId = "my", doubleTapEnabled = false)
        val d1 = engine.onKey(
            EngineKeyEvent(code = 'ခ'.code, doubleTapCode = 'ဃ'.code, eventTimeMs = 5_000L),
            disabledState,
            standard,
            InputBufferContext(),
        )
        val d2 = engine.onKey(
            EngineKeyEvent(code = 'ခ'.code, doubleTapCode = 'ဃ'.code, eventTimeMs = 5_100L),
            d1.nextState,
            standard,
            InputBufferContext(composingText = "ခ", textBeforeCursor = "ခ"),
        )
        assertEquals(listOf(InputAction.SetComposingText("ခခ", 1)), d2.actions)

        val popupRes = engine.onKey(
            EngineKeyEvent(code = 'ဃ'.code, isLongPressSelection = true, eventTimeMs = 5_600L),
            d2.nextState,
            standard,
            InputBufferContext(composingText = "ခခ", textBeforeCursor = "ခခ"),
        )
        assertEquals(listOf(InputAction.SetComposingText("ခခဃ", 1)), popupRes.actions)
    }

    @Test
    fun `cursor move clears pending multi-tap window`() {
        val engine = BurmeseEngine()
        val standard = EditorContext()
        val state = KeyboardState(activeEngineId = "my", doubleTapEnabled = true)

        engine.onKey(
            EngineKeyEvent(code = 'ခ'.code, doubleTapCode = 'ဃ'.code, eventTimeMs = 1_000L),
            state,
            standard,
            InputBufferContext(),
        )
        engine.onCursorMoved()

        val afterJump = engine.onKey(
            EngineKeyEvent(code = 'ခ'.code, doubleTapCode = 'ဃ'.code, eventTimeMs = 1_100L),
            state,
            standard,
            InputBufferContext(),
        )
        assertEquals(listOf(InputAction.SetComposingText("ခ", 1)), afterJump.actions)
    }

    @Test
    fun `symbol cycling engine switching selection backspace and masked password fallback work cleanly`() {
        val engine = BurmeseEngine()
        val standard = EditorContext()
        var state = KeyboardState(activeEngineId = "my", layer = KeyboardLayer.ALPHABET)

        // Long-press ္ (KeyCodes.SYMBOLS) -> SYMBOLS_MAIN -> SYMBOLS_ALT -> SYMBOLS_NUMPAD -> SYMBOLS_MAIN
        state = engine.onKey(EngineKeyEvent(KeyCodes.SYMBOLS), state, standard, InputBufferContext(composingText = "က")).nextState
        assertEquals(KeyboardLayer.SYMBOLS_MAIN, state.layer)
        state = engine.onKey(EngineKeyEvent(KeyCodes.SYMBOLS), state, standard, InputBufferContext()).nextState
        assertEquals(KeyboardLayer.SYMBOLS_ALT, state.layer)
        state = engine.onKey(EngineKeyEvent(KeyCodes.SYMBOLS), state, standard, InputBufferContext()).nextState
        assertEquals(KeyboardLayer.SYMBOLS_NUMPAD, state.layer)
        state = engine.onKey(EngineKeyEvent(KeyCodes.SYMBOLS), state, standard, InputBufferContext()).nextState
        assertEquals(KeyboardLayer.SYMBOLS_MAIN, state.layer)

        // Space in symbol layer commits space and returns to ALPHABET
        val spaceRes = engine.onKey(EngineKeyEvent(KeyCodes.SPACE), state, standard, InputBufferContext())
        assertEquals(listOf(InputAction.CommitText(" ")), spaceRes.actions)
        assertEquals(KeyboardLayer.ALPHABET, spaceRes.nextState.layer)

        // SWITCH_ENGINE (Spacebar swipe) finishes composing and switches engine
        val swipeSwitch = engine.onKey(
            EngineKeyEvent(KeyCodes.SWITCH_ENGINE),
            KeyboardState(activeEngineId = "my"),
            standard,
            InputBufferContext(composingText = "မ"),
        )
        assertEquals(
            listOf(InputAction.FinishComposingText, InputAction.SwitchEngine(null)),
            swipeSwitch.actions,
        )

        // Backspace with active selection emits DEL rather than Smart Backspace
        val selBs = engine.onBackspace(
            isMultiTapReplace = false,
            state = KeyboardState(activeEngineId = "my"),
            editor = standard,
            buffer = InputBufferContext(composingText = "ကေ", hasSelection = true),
        )
        assertEquals(listOf(InputAction.SendKeyEvent(LogicalKeyCode.DEL)), selBs.actions)

        // Masked password / raw field with empty getTextBeforeCursor never emits negative delete counts or composing spans
        val pwEditor = EditorContext(fieldType = FieldType.PASSWORD_OR_RAW, supportsComposing = false)
        val pw1 = engine.onKey(EngineKeyEvent('ခ'.code, doubleTapCode = 'ဃ'.code, eventTimeMs = 100L), KeyboardState(activeEngineId = "my"), pwEditor, InputBufferContext())
        assertEquals(listOf(InputAction.CommitText("ခ")), pw1.actions)
        assertTrue(pw1.actions.none { it is InputAction.SetComposingText })

        // Even if password field returns empty textBeforeCursor before double-tap, deleteBefore is safely absent (>= 0)
        val pw2 = engine.onKey(EngineKeyEvent('ခ'.code, doubleTapCode = 'ဃ'.code, eventTimeMs = 200L), KeyboardState(activeEngineId = "my"), pwEditor, InputBufferContext(textBeforeCursor = ""))
        assertEquals(listOf(InputAction.CommitText("ဃ")), pw2.actions)
    }

    @Test
    fun `composing finishes on punctuation digits space enter and non-composing fields emit atomic deltas`() {
        val engine = BurmeseEngine()
        val composingEditor = EditorContext(fieldType = FieldType.STANDARD, supportsComposing = true)
        val state = KeyboardState(activeEngineId = "my", layer = KeyboardLayer.ALPHABET)

        val r1 = engine.onKey(EngineKeyEvent(code = 'ေ'.code), state, composingEditor, InputBufferContext())
        assertEquals(listOf(InputAction.SetComposingText("\u200Bေ", 1)), r1.actions)

        val r2 = engine.onKey(
            EngineKeyEvent(code = 'က'.code),
            r1.nextState,
            composingEditor,
            InputBufferContext(composingText = "\u200Bေ", textBeforeCursor = "\u200Bေ"),
        )
        assertEquals(listOf(InputAction.SetComposingText("ကေ", 1)), r2.actions)

        val punct = engine.onKey(
            EngineKeyEvent(code = '.'.code),
            r2.nextState,
            composingEditor,
            InputBufferContext(composingText = "ကေ", textBeforeCursor = "ကေ"),
        )
        assertEquals(listOf(InputAction.FinishComposingText, InputAction.CommitText(".")), punct.actions)

        val digit = engine.onKey(
            EngineKeyEvent(code = '၁'.code),
            r2.nextState,
            composingEditor,
            InputBufferContext(composingText = "ကေ", textBeforeCursor = "ကေ"),
        )
        assertEquals(listOf(InputAction.FinishComposingText, InputAction.CommitText("၁")), digit.actions)

        val space = engine.onKey(
            EngineKeyEvent(code = KeyCodes.SPACE),
            r2.nextState,
            composingEditor,
            InputBufferContext(composingText = "ကေ", textBeforeCursor = "ကေ"),
        )
        assertEquals(listOf(InputAction.FinishComposingText, InputAction.CommitText(" ")), space.actions)

        val enter = engine.onKey(
            EngineKeyEvent(code = KeyCodes.ENTER),
            r2.nextState,
            composingEditor,
            InputBufferContext(composingText = "ကေ", textBeforeCursor = "ကေ"),
        )
        assertEquals(
            listOf(InputAction.FinishComposingText, InputAction.SendKeyEvent(LogicalKeyCode.ENTER)),
            enter.actions,
        )

        val nonComposingEditors = listOf(
            EditorContext(fieldType = FieldType.STANDARD, supportsComposing = false),
            EditorContext(fieldType = FieldType.URL, supportsComposing = false),
            EditorContext(fieldType = FieldType.EMAIL, supportsComposing = false),
            EditorContext(fieldType = FieldType.PASSWORD_OR_RAW, supportsComposing = false),
        )
        for (editor in nonComposingEditors) {
            val freshEngine = BurmeseEngine()
            val nc1 = freshEngine.onKey(EngineKeyEvent(code = 'ေ'.code), state, editor, InputBufferContext())
            assertEquals(listOf(InputAction.CommitText("\u200Bေ")), nc1.actions)
            assertTrue(nc1.actions.none { it is InputAction.SetComposingText })

            val nc2 = freshEngine.onKey(
                EngineKeyEvent(code = 'က'.code),
                nc1.nextState,
                editor,
                InputBufferContext(textBeforeCursor = "\u200Bေ"),
            )
            assertEquals(
                listOf(
                    InputAction.DeleteSurroundingText(beforeLength = 2, afterLength = 0),
                    InputAction.CommitText("ကေ"),
                ),
                nc2.actions,
            )
            assertTrue(nc2.actions.none { it is InputAction.SetComposingText })
        }
    }

    @Test
    fun `all 22 double-tap keys replace primary within 700ms`() {
        val dtKeys = BurmeseKeymaps.alphabetLayout(EditorContext())
            .rows
            .flatMap { it.keys }
            .filter { it.doubleTapCode != null }
        assertEquals(22, dtKeys.size)

        val standard = EditorContext()
        val state = KeyboardState(activeEngineId = "my", doubleTapEnabled = true)

        for (key in dtKeys) {
            val engine = BurmeseEngine()
            val tap1 = engine.onKey(
                EngineKeyEvent(code = key.code, doubleTapCode = key.doubleTapCode, eventTimeMs = 1_000L),
                state,
                standard,
                InputBufferContext(),
            )
            val composing = (tap1.actions.single() as InputAction.SetComposingText).text

            val tap2 = engine.onKey(
                EngineKeyEvent(code = key.code, doubleTapCode = key.doubleTapCode, eventTimeMs = 1_500L),
                tap1.nextState,
                standard,
                InputBufferContext(composingText = composing, textBeforeCursor = composing),
            )
            val expected = key.doubleTapCode!!.toChar().toString()
            if (expected == "၊" || expected == "။") {
                assertEquals(
                    listOf(
                        InputAction.SetComposingText("", 1),
                        InputAction.FinishComposingText,
                        InputAction.CommitText(expected),
                    ),
                    tap2.actions,
                )
            } else {
                assertEquals(listOf(InputAction.SetComposingText(expected, 1)), tap2.actions)
            }
        }
    }

    @Test
    fun `globe settings picker and delete word behave cleanly`() {
        val engine = BurmeseEngine()
        val standard = EditorContext()

        val globeAlpha = engine.onKey(
            EngineKeyEvent(code = KeyCodes.GLOBE),
            KeyboardState(activeEngineId = "my", layer = KeyboardLayer.ALPHABET),
            standard,
            InputBufferContext(composingText = "မ", textBeforeCursor = "မ"),
        )
        assertEquals(
            listOf(InputAction.FinishComposingText, InputAction.SwitchEngine(null)),
            globeAlpha.actions,
        )

        val globeSym = engine.onKey(
            EngineKeyEvent(code = KeyCodes.GLOBE),
            KeyboardState(activeEngineId = "my", layer = KeyboardLayer.SYMBOLS_MAIN),
            standard,
            InputBufferContext(),
        )
        assertEquals(listOf(InputAction.SwitchEngine(null)), globeSym.actions)

        val picker = engine.onKey(
            EngineKeyEvent(code = KeyCodes.SETTINGS),
            KeyboardState(activeEngineId = "my"),
            standard,
            InputBufferContext(),
        )
        assertEquals(listOf(InputAction.ShowChangeKeyboardDialog), picker.actions)

        val deleteWord = engine.onKey(
            EngineKeyEvent(code = KeyCodes.DELETE_WORD),
            KeyboardState(activeEngineId = "my"),
            standard,
            InputBufferContext(composingText = "မကေ", textBeforeCursor = "မကေ"),
        )
        assertEquals(listOf(InputAction.SetComposingText("မ\u200Bေ", 1)), deleteWord.actions)
    }

    @Test
    fun `composing empty buffer falls back to textBeforeCursor numBar resets multiTap and nonComposing honors isMultiTapReplace`() {
        val engine = BurmeseEngine()
        val standard = EditorContext(fieldType = FieldType.STANDARD, supportsComposing = true)
        val state = KeyboardState(activeEngineId = "my", doubleTapEnabled = true)

        // Composing mode with empty composingText inspects textBeforeCursor for tall-ါ and vowel swaps
        val tallAa = engine.onKey(
            EngineKeyEvent(code = 'ာ'.code),
            state,
            standard,
            InputBufferContext(composingText = "", textBeforeCursor = "ခ"),
        )
        assertEquals(listOf(InputAction.SetComposingText("ါ", 1)), tallAa.actions)

        val vowelReorder = engine.onKey(
            EngineKeyEvent(code = 'ိ'.code),
            state,
            standard,
            InputBufferContext(composingText = "", textBeforeCursor = "ကု"),
        )
        assertEquals(
            listOf(
                InputAction.DeleteSurroundingText(beforeLength = 1, afterLength = 0),
                InputAction.SetComposingText("\u102D\u102F", 1),
            ),
            vowelReorder.actions,
        )

        // Toggling Number Bar resets pending double-tap window
        val t1 = engine.onKey(
            EngineKeyEvent(code = 'ခ'.code, doubleTapCode = 'ဃ'.code, eventTimeMs = 1_000L),
            state,
            standard,
            InputBufferContext(),
        )
        val barToggle = engine.onKey(
            EngineKeyEvent(code = KeyCodes.NUM_BAR_MY, eventTimeMs = 1_100L),
            t1.nextState,
            standard,
            InputBufferContext(composingText = "ခ", textBeforeCursor = "ခ"),
        )
        val t2AfterBar = engine.onKey(
            EngineKeyEvent(code = 'ခ'.code, doubleTapCode = 'ဃ'.code, eventTimeMs = 1_200L),
            barToggle.nextState,
            standard,
            InputBufferContext(composingText = "ခ", textBeforeCursor = "ခ"),
        )
        assertEquals(
            listOf(
                InputAction.SetComposingText("ခခ", 1),
                InputAction.ToggleNumberBar(visible = false),
            ),
            t2AfterBar.actions,
        )
        assertEquals(NumberBarMode.OFF, t2AfterBar.nextState.numberBarMode)

        // Non-composing onBackspace(isMultiTapReplace = true) performs Smart Backspace
        val nonComposing = EditorContext(fieldType = FieldType.PASSWORD_OR_RAW, supportsComposing = false)
        val smartBs = engine.onBackspace(
            isMultiTapReplace = true,
            state = state,
            editor = nonComposing,
            buffer = InputBufferContext(composingText = "", textBeforeCursor = "မကေ"),
        )
        assertEquals(
            listOf(
                InputAction.DeleteSurroundingText(beforeLength = 2, afterLength = 0),
                InputAction.CommitText("\u200Bေ"),
            ),
            smartBs.actions,
        )
    }

    @Test
    fun `burmese composing emits zwsp-safe candidates updates on smart backspace and commits exact candidate`() {
        assertTrue(BurmeseStarterWords.words.none { it.contains("\u200B") })

        val engine = BurmeseEngine()
        val standard = EditorContext(fieldType = FieldType.STANDARD, supportsComposing = true)
        val state = KeyboardState(activeEngineId = "my", doubleTapEnabled = true)

        // Preposed 'ေ' -> "\u200Bေ" emits empty candidates (no ZWSP leak or match)
        val r1 = engine.onKey(EngineKeyEvent(code = 'ေ'.code), state, standard, InputBufferContext())
        assertEquals(listOf(InputAction.SetComposingText("\u200Bေ", 1)), r1.actions)
        assertTrue(r1.candidates.isEmpty())

        // Adding 'န' reorders to "နေ" and yields canonical Unicode suggestions starting with "နေ"
        val r2 = engine.onKey(
            EngineKeyEvent(code = 'န'.code),
            r1.nextState,
            standard,
            InputBufferContext(composingText = "\u200Bေ", textBeforeCursor = "\u200Bေ"),
        )
        assertEquals(listOf(InputAction.SetComposingText("နေ", 1)), r2.actions)
        assertTrue(r2.candidates.contains("နေကောင်းလား"))
        assertTrue(r2.candidates.none { it.contains("\u200B") })

        // Smart Backspace strips 'န' back to "\u200Bေ" and clears candidates
        val bs = engine.onBackspace(
            isMultiTapReplace = false,
            state = r2.nextState,
            editor = standard,
            buffer = InputBufferContext(composingText = "နေ", textBeforeCursor = "နေ"),
        )
        assertEquals(listOf(InputAction.SetComposingText("\u200Bေ", 1)), bs.actions)
        assertTrue(bs.candidates.isEmpty())

        // Candidate selection commits exact Burmese word (no trailing space) and resets multi-tap window
        engine.onKey(
            EngineKeyEvent(code = 'ခ'.code, doubleTapCode = 'ဃ'.code, eventTimeMs = 1_000L),
            state,
            standard,
            InputBufferContext(),
        )
        val selected = engine.onCandidateSelected(
            candidate = "နေကောင်းလား",
            state = state,
            editor = standard,
            buffer = InputBufferContext(composingText = "နေ"),
        )
        assertEquals(listOf(InputAction.CommitText("နေကောင်းလား")), selected.actions)
        assertTrue(selected.candidates.isEmpty())

        val nextTap = engine.onKey(
            EngineKeyEvent(code = 'ခ'.code, doubleTapCode = 'ဃ'.code, eventTimeMs = 1_100L),
            selected.nextState,
            standard,
            InputBufferContext(),
        )
        assertEquals(listOf(InputAction.SetComposingText("ခ", 1)), nextTap.actions)

        // Password field suppresses candidates and Row 0 actions finish composing
        val pw = engine.onKey(
            EngineKeyEvent(code = 'မ'.code),
            state,
            EditorContext(fieldType = FieldType.PASSWORD_OR_RAW, supportsComposing = false),
            InputBufferContext(),
        )
        assertTrue(pw.candidates.isEmpty())

        val clipboard = engine.onKey(
            EngineKeyEvent(code = KeyCodes.CLIPBOARD),
            state,
            standard,
            InputBufferContext(composingText = "နေ"),
        )
        assertEquals(listOf(InputAction.FinishComposingText, InputAction.ToggleClipboardDrawer), clipboard.actions)

        val paste = engine.onKey(
            EngineKeyEvent(code = KeyCodes.PASTE),
            state,
            standard,
            InputBufferContext(composingText = "နေ"),
        )
        assertEquals(listOf(InputAction.FinishComposingText, InputAction.PasteClipboard), paste.actions)
    }

    @Test
    fun `number bar SINGLE cancels on Burmese letter while digits and LOCKED persist`() {
        val engine = BurmeseEngine()
        val standard = EditorContext()

        val openSingle = engine.onKey(
            EngineKeyEvent(code = KeyCodes.NUM_BAR_MY),
            KeyboardState(activeEngineId = "my"),
            standard,
            InputBufferContext(),
        )
        assertEquals(NumberBarMode.SINGLE, openSingle.nextState.numberBarMode)

        val myanmarDigit = engine.onKey(
            EngineKeyEvent(code = '၃'.code, outputText = "၃"),
            openSingle.nextState,
            standard,
            InputBufferContext(),
        )
        assertEquals(NumberBarMode.SINGLE, myanmarDigit.nextState.numberBarMode)

        val consonantTap = engine.onKey(
            EngineKeyEvent(code = 'က'.code),
            myanmarDigit.nextState,
            standard,
            InputBufferContext(),
        )
        assertEquals(NumberBarMode.OFF, consonantTap.nextState.numberBarMode)

        val locked = engine.onKey(
            EngineKeyEvent(code = KeyCodes.NUM_BAR_LOCK),
            KeyboardState(activeEngineId = "my", numberBarMode = NumberBarMode.SINGLE),
            standard,
            InputBufferContext(),
        )
        assertEquals(NumberBarMode.LOCKED, locked.nextState.numberBarMode)

        val consonantWhileLocked = engine.onKey(
            EngineKeyEvent(code = 'ခ'.code),
            locked.nextState,
            standard,
            InputBufferContext(),
        )
        assertEquals(NumberBarMode.LOCKED, consonantWhileLocked.nextState.numberBarMode)
    }
}
