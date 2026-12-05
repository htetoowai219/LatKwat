package me.htetoowai.latkwat.engine.ja

import me.htetoowai.latkwat.core.EditorContext
import me.htetoowai.latkwat.core.EngineKeyEvent
import me.htetoowai.latkwat.core.FieldType
import me.htetoowai.latkwat.core.FlickDirection
import me.htetoowai.latkwat.core.FlickSpec
import me.htetoowai.latkwat.core.ImeAction
import me.htetoowai.latkwat.core.InputAction
import me.htetoowai.latkwat.core.InputBufferContext
import me.htetoowai.latkwat.core.KeyCodes
import me.htetoowai.latkwat.core.KeyboardLayer
import me.htetoowai.latkwat.core.KeyboardState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JapaneseFlickTest {

    private val standard = EditorContext(fieldType = FieldType.STANDARD, imeAction = ImeAction.SEARCH)
    private val flickState = KeyboardState(
        activeEngineId = "ja",
        layer = KeyboardLayer.ALPHABET,
        activeLayoutIds = mapOf("ja" to JapaneseKeymaps.LAYOUT_FLICK_12),
    )

    private fun flickChar(
        engine: JapaneseEngine,
        ch: String,
        state: KeyboardState = flickState,
        buffer: InputBufferContext = InputBufferContext(),
    ) = engine.onKey(
        event = EngineKeyEvent(
            code = ch[0].code,
            outputText = ch,
            isFlickSelection = true,
        ),
        state = state,
        editor = standard,
        buffer = buffer,
    )

    @Test
    fun `all 11 flick keys across 5 directions match Japanese 12-key grid specification`() {
        val layout = JapaneseKeymaps.alphabetLayout(standard, flickState)
        assertEquals(5, layout.rows.size)

        val row0 = layout.rows[0].keys
        assertEquals("フリック", row0[1].label)
        assertTrue(row0[1].enabled)

        // Verify utility column structure and weights across rows 1..4
        val row1 = layout.rows[1].keys
        val row2 = layout.rows[2].keys
        val row3 = layout.rows[3].keys
        val row4 = layout.rows[4].keys

        assertEquals(listOf(KeyCodes.UNDO, 'あ'.code, 'か'.code, 'さ'.code, KeyCodes.DELETE), row1.map { it.code })
        assertEquals(listOf(KeyCodes.ARROW_LEFT, 'た'.code, 'な'.code, 'は'.code, KeyCodes.ARROW_RIGHT), row2.map { it.code })
        assertEquals(listOf(KeyCodes.SYMBOLS, 'ま'.code, 'や'.code, 'ら'.code, KeyCodes.SPACE), row3.map { it.code })
        assertEquals(listOf(KeyCodes.GLOBE, KeyCodes.KANA_MODIFIER, 'わ'.code, '、'.code, KeyCodes.ENTER), row4.map { it.code })
        assertEquals("あ/A/1", row3[0].label)
        assertEquals("小ﾞﾟ", row4[1].label)
        assertEquals("空白", row3[4].label)
        assertEquals("", row4[4].label)

        val expectedSpecs = mapOf(
            "あ" to FlickSpec("あ", "い", "う", "え", "お"),
            "か" to FlickSpec("か", "き", "く", "け", "こ"),
            "さ" to FlickSpec("さ", "し", "す", "せ", "そ"),
            "た" to FlickSpec("た", "ち", "つ", "て", "と"),
            "な" to FlickSpec("な", "に", "ぬ", "ね", "の"),
            "は" to FlickSpec("は", "ひ", "ふ", "へ", "ほ"),
            "ま" to FlickSpec("ま", "み", "む", "め", "も"),
            "や" to FlickSpec("や", "「", "ゆ", "」", "よ"),
            "ら" to FlickSpec("ら", "り", "る", "れ", "ろ"),
            "わ" to FlickSpec("わ", "を", "ん", "ー", "～"),
            "、" to FlickSpec("、", "。", "？", "！", "…"),
        )

        val actualSpecs = (row1 + row2 + row3 + row4)
            .mapNotNull { it.flickSpec }
            .associateBy { it.center }

        assertEquals(expectedSpecs.size, actualSpecs.size)
        for ((key, expected) in expectedSpecs) {
            val actual = actualSpecs[key]
            assertEquals(expected, actual)
            for (dir in FlickDirection.entries) {
                assertEquals(expected.textFor(dir), actual!!.textFor(dir))
            }
        }
    }

    @Test
    fun `dynamic labels update to henkan and kakutei when composing`() {
        val idleLayout = JapaneseKeymaps.alphabetLayout(standard, flickState.copy(isComposing = false))
        assertEquals("空白", idleLayout.rows[3].keys[4].label)
        assertEquals("", idleLayout.rows[4].keys[4].label)

        val composingLayout = JapaneseKeymaps.alphabetLayout(standard, flickState.copy(isComposing = true))
        assertEquals("変換", composingLayout.rows[3].keys[4].label)
        assertEquals("確定", composingLayout.rows[4].keys[4].label)
    }

    @Test
    fun `every kana modifier ring cycles and wraps cleanly while non-modifiable chars no-op`() {
        val expectedRings = listOf(
            listOf('あ', 'ぁ'),
            listOf('い', 'ぃ'),
            listOf('う', 'ぅ', 'ゔ'),
            listOf('え', 'ぇ'),
            listOf('お', 'ぉ'),
            listOf('か', 'が'),
            listOf('き', 'ぎ'),
            listOf('く', 'ぐ'),
            listOf('け', 'げ'),
            listOf('こ', 'ご'),
            listOf('さ', 'ざ'),
            listOf('し', 'じ'),
            listOf('す', 'ず'),
            listOf('せ', 'ぜ'),
            listOf('そ', 'ぞ'),
            listOf('た', 'だ'),
            listOf('ち', 'ぢ'),
            listOf('つ', 'っ', 'づ'),
            listOf('て', 'で'),
            listOf('と', 'ど'),
            listOf('は', 'ば', 'ぱ'),
            listOf('ひ', 'び', 'ぴ'),
            listOf('ふ', 'ぶ', 'ぷ'),
            listOf('へ', 'べ', 'ぺ'),
            listOf('ほ', 'ぼ', 'ぽ'),
            listOf('や', 'ゃ'),
            listOf('ゆ', 'ゅ'),
            listOf('よ', 'ょ'),
            listOf('わ', 'ゎ'),
        )

        for (ring in expectedRings) {
            var current = ring.first()
            for (step in 1..ring.size) {
                val next = KanaModifierRings.cycle(current)
                assertEquals(ring[step % ring.size], next)
                current = next!!
            }
            assertEquals(ring.first(), current)
        }

        val nonModifiable = listOf('ん', 'ら', 'ま', 'な', 'を', 'ー', '、', 'a')
        for (ch in nonModifiable) {
            assertNull("Expected null for $ch", KanaModifierRings.cycle(ch))
        }
    }

    @Test
    fun `flick input is flick-only, feeds Mozc candidates directly, and mutates last kana in place`() {
        val engine = JapaneseEngine(
            candidateProvider = KanaCandidateProvider { reading ->
                when (reading) {
                    "はし" -> listOf("橋", "箸", "はし")
                    "ばし" -> listOf("バシ", "ばし")
                    "ぱし" -> listOf("パシ", "ぱし")
                    else -> listOf(reading)
                }
            },
        )

        // Repeated center taps emit ああ rather than toggling to い
        val tap1 = flickChar(engine, "あ")
        assertTrue(tap1.nextState.isComposing)
        val tap2 = flickChar(engine, "あ", state = tap1.nextState)
        assertEquals(listOf(InputAction.SetComposingText("ああ", cursorPosition = 1)), tap2.actions)

        // Clear via backspace twice
        val bs1 = engine.onKey(EngineKeyEvent(KeyCodes.DELETE), tap2.nextState, standard, InputBufferContext())
        val bs2 = engine.onKey(EngineKeyEvent(KeyCodes.DELETE), bs1.nextState, standard, InputBufferContext())
        assertFalse(bs2.nextState.isComposing)

        // Type は -> し, then cycle modifier on し (し -> じ), wait let's test prefix modifier with cursor left!
        val ha = flickChar(engine, "は", state = bs2.nextState)
        val shi = flickChar(engine, "し", state = ha.nextState)
        assertEquals(listOf("橋", "箸", "はし"), shi.candidates)

        // Move cursor left inside composing so cursor sits after は (index 1 of "はし")
        val left = engine.onKey(EngineKeyEvent(KeyCodes.ARROW_LEFT), shi.nextState, standard, InputBufferContext())
        assertEquals(
            listOf(InputAction.SetComposingText("はし", cursorPosition = 1, composingCursorIndex = 1)),
            left.actions,
        )

        // Apply 小ﾞﾟ on は -> ば -> ぱ, refreshing candidates immediately
        val mod1 = engine.onKey(EngineKeyEvent(KeyCodes.KANA_MODIFIER), left.nextState, standard, InputBufferContext())
        assertEquals(
            listOf(InputAction.SetComposingText("ばし", cursorPosition = 1, composingCursorIndex = 1)),
            mod1.actions,
        )
        assertEquals(listOf("バシ", "ばし"), mod1.candidates)

        val mod2 = engine.onKey(EngineKeyEvent(KeyCodes.KANA_MODIFIER), mod1.nextState, standard, InputBufferContext())
        assertEquals(
            listOf(InputAction.SetComposingText("ぱし", cursorPosition = 1, composingCursorIndex = 1)),
            mod2.actions,
        )
        assertEquals(listOf("パシ", "ぱし"), mod2.candidates)

        // Move cursor right back to end -> composingCursorIndex reverts to -1
        val right = engine.onKey(EngineKeyEvent(KeyCodes.ARROW_RIGHT), mod2.nextState, standard, InputBufferContext())
        assertEquals(
            listOf(InputAction.SetComposingText("ぱし", cursorPosition = 1, composingCursorIndex = -1)),
            right.actions,
        )
    }

    @Test
    fun `kakutei commits composing only while undo restores committed text into composing`() {
        val engine = JapaneseEngine(
            candidateProvider = KanaCandidateProvider { reading ->
                if (reading == "あか") listOf("赤", "あか") else listOf(reading)
            },
        )

        val s1 = flickChar(engine, "あ")
        val s2 = flickChar(engine, "か", state = s1.nextState)

        // Confirm via 確定 (Enter key in flick layout while composing) commits Hiragana without IME search
        val confirm = engine.onKey(EngineKeyEvent(KeyCodes.ENTER), s2.nextState, standard, InputBufferContext())
        assertEquals(listOf(InputAction.CommitText("あか")), confirm.actions)
        assertFalse(confirm.nextState.isComposing)

        // Undo while buffer matches committed text deletes it and restores composing + candidates
        val undo = engine.onKey(
            EngineKeyEvent(KeyCodes.UNDO),
            confirm.nextState,
            standard,
            InputBufferContext(textBeforeCursor = "赤あか"),
        )
        assertEquals(
            listOf(
                InputAction.DeleteSurroundingText(beforeLength = 2, afterLength = 0),
                InputAction.SetComposingText("あか", cursorPosition = 1, composingCursorIndex = -1),
            ),
            undo.actions,
        )
        assertTrue(undo.nextState.isComposing)
        assertEquals(listOf("赤", "あか"), undo.candidates)

        // Second consecutive Undo is a no-op since single-level snapshot was consumed
        val secondUndo = engine.onKey(
            EngineKeyEvent(KeyCodes.UNDO),
            undo.nextState,
            standard,
            InputBufferContext(textBeforeCursor = "赤あか"),
        )
        assertEquals(listOf(InputAction.NoOp), secondUndo.actions)

        // Space/変換 converts via top candidate, then Undo restores preedit
        val henkan = engine.onKey(EngineKeyEvent(KeyCodes.SPACE), undo.nextState, standard, InputBufferContext())
        assertEquals(listOf(InputAction.CommitText("赤")), henkan.actions)

        // If out-of-band text does not end with "赤", Undo safely no-ops
        val staleUndo = engine.onKey(
            EngineKeyEvent(KeyCodes.UNDO),
            henkan.nextState,
            standard,
            InputBufferContext(textBeforeCursor = "別の文字"),
        )
        assertEquals(listOf(InputAction.NoOp), staleUndo.actions)
    }

    @Test
    fun `idle arrows navigate host editor and switch layout commits composing cleanly`() {
        val engine = JapaneseEngine()

        // Idle left/right/modifier/undo behaviors
        assertEquals(
            listOf(InputAction.NoOp),
            engine.onKey(EngineKeyEvent(KeyCodes.KANA_MODIFIER), flickState, standard, InputBufferContext()).actions,
        )
        assertEquals(
            listOf(InputAction.SendKeyEvent(me.htetoowai.latkwat.core.LogicalKeyCode.DPAD_LEFT)),
            engine.onKey(EngineKeyEvent(KeyCodes.ARROW_LEFT), flickState, standard, InputBufferContext()).actions,
        )
        assertEquals(
            listOf(InputAction.SendKeyEvent(me.htetoowai.latkwat.core.LogicalKeyCode.DPAD_RIGHT)),
            engine.onKey(EngineKeyEvent(KeyCodes.ARROW_RIGHT), flickState, standard, InputBufferContext()).actions,
        )

        // Start composing "か" then press SWITCH_LAYOUT -> commits composing and clears state
        val composing = flickChar(engine, "か")
        val switched = engine.onKey(EngineKeyEvent(KeyCodes.SWITCH_LAYOUT), composing.nextState, standard, InputBufferContext())
        assertEquals(
            listOf(InputAction.CommitText("か"), InputAction.SwitchLayout),
            switched.actions,
        )
        assertFalse(switched.nextState.isComposing)
        assertTrue(switched.candidates.isEmpty())

        // Tapping Symbols (あ/A/1) or Globe while composing commits cleanly and clears isComposing
        val composingBeforeSym = flickChar(engine, "あ")
        val symResult = engine.onKey(EngineKeyEvent(KeyCodes.SYMBOLS), composingBeforeSym.nextState, standard, InputBufferContext())
        assertEquals(listOf(InputAction.CommitText("あ")), symResult.actions)
        assertFalse(symResult.nextState.isComposing)

        val composingBeforeGlobe = flickChar(engine, "さ")
        val globeResult = engine.onKey(EngineKeyEvent(KeyCodes.GLOBE), composingBeforeGlobe.nextState, standard, InputBufferContext())
        assertEquals(
            listOf(InputAction.CommitText("さ"), InputAction.SwitchEngine(targetEngineId = null)),
            globeResult.actions,
        )
        assertFalse(globeResult.nextState.isComposing)
    }
}
