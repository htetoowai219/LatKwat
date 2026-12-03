package me.htetoowai.latkwat.engine.my

import me.htetoowai.latkwat.core.BurmeseTypingStyle
import me.htetoowai.latkwat.core.EditorContext
import me.htetoowai.latkwat.core.EngineKeyEvent
import me.htetoowai.latkwat.core.FieldType
import me.htetoowai.latkwat.core.InputAction
import me.htetoowai.latkwat.core.InputBufferContext
import me.htetoowai.latkwat.core.KeyCodes
import me.htetoowai.latkwat.core.KeyboardLayer
import me.htetoowai.latkwat.core.KeyboardState
import me.htetoowai.latkwat.core.ShiftState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class BurmeseReorderingEngineTest {

    private sealed interface Step {
        data class Key(val ch: Char, val dt: Char? = null, val shifted: Boolean = false) : Step
        data class Macro(val code: Int) : Step
        data object Pause : Step
        data object Backspace : Step
    }

    private fun key(ch: Char): Step = Step.Key(ch)
    private fun dt(primary: Char, secondary: Char): List<Step> =
        listOf(Step.Key(primary, dt = secondary), Step.Key(primary, dt = secondary))

    private fun simulate(
        steps: List<Step>,
        style: BurmeseTypingStyle = BurmeseTypingStyle.BAGAN,
        supportsComposing: Boolean = true,
        doubleTapEnabled: Boolean = true,
    ): String {
        val engine = BurmeseEngine()
        val editor = EditorContext(
            fieldType = if (supportsComposing) FieldType.STANDARD else FieldType.PASSWORD_OR_RAW,
            supportsComposing = supportsComposing,
        )
        var state = KeyboardState(
            activeEngineId = "my",
            layer = KeyboardLayer.ALPHABET,
            burmeseTypingStyle = style,
            doubleTapEnabled = doubleTapEnabled,
        )
        val committed = StringBuilder()
        var composing = ""
        var timeMs = 1_000L

        for (step in steps) {
            val buffer = InputBufferContext(
                composingText = composing,
                textBeforeCursor = committed.toString() + composing,
            )
            val result = when (step) {
                is Step.Pause -> {
                    timeMs += 800L
                    continue
                }

                is Step.Backspace -> {
                    timeMs += 50L
                    engine.onBackspace(isMultiTapReplace = false, state = state, editor = editor, buffer = buffer)
                }

                is Step.Macro -> {
                    timeMs += 50L
                    engine.onKey(
                        event = EngineKeyEvent(code = step.code, isShifted = true, eventTimeMs = timeMs),
                        state = state.copy(shiftState = ShiftState.SHIFTED),
                        editor = editor,
                        buffer = buffer,
                    )
                }

                is Step.Key -> {
                    timeMs += 50L
                    engine.onKey(
                        event = EngineKeyEvent(
                            code = step.ch.code,
                            isShifted = step.shifted,
                            doubleTapCode = step.dt?.code,
                            eventTimeMs = timeMs,
                        ),
                        state = if (step.shifted) state.copy(shiftState = ShiftState.SHIFTED) else state,
                        editor = editor,
                        buffer = buffer,
                    )
                }
            }

            state = result.nextState
            for (action in result.actions) {
                when (action) {
                    is InputAction.SetComposingText -> composing = action.text
                    InputAction.FinishComposingText -> {
                        committed.append(composing)
                        composing = ""
                    }

                    is InputAction.DeleteSurroundingText -> {
                        val del = action.beforeLength.coerceAtMost(committed.length)
                        committed.delete(committed.length - del, committed.length)
                    }

                    is InputAction.CommitText -> {
                        committed.append(composing)
                        composing = ""
                        committed.append(action.text)
                    }

                    is InputAction.SendKeyEvent -> {
                        if (composing.isNotEmpty()) {
                            composing = composing.dropLast(1)
                        } else if (committed.isNotEmpty()) {
                            committed.deleteCharAt(committed.length - 1)
                        }
                    }

                    else -> Unit
                }
            }
            if (!supportsComposing) {
                assertFalse(result.actions.any { it is InputAction.SetComposingText })
            }
        }
        return committed.toString() + composing
    }

    private fun assertCodepoints(expected: IntArray, actual: String) {
        val actualInts = actual.map { it.code }.toIntArray()
        assertEquals(
            expected.joinToString(" ") { "U+%04X".format(it) },
            actualInts.joinToString(" ") { "U+%04X".format(it) },
        )
    }

    @Test
    fun `spec cases 01 to 08 preposed thaway and yayit`() {
        // Case 1: ေ -> U+200B U+1031
        assertCodepoints(intArrayOf(0x200B, 0x1031), simulate(listOf(key('ေ'))))
        // Case 2: ေ -> က -> ကေ
        assertCodepoints(intArrayOf(0x1000, 0x1031), simulate(listOf(key('ေ'), key('က'))))
        // Case 3: ေ -> မ -> ေ -> မ -> မေမေ
        assertCodepoints(
            intArrayOf(0x1019, 0x1031, 0x1019, 0x1031),
            simulate(listOf(key('ေ'), key('မ'), key('ေ'), key('မ'))),
        )
        // Case 4: ြ -> U+200B U+103C
        assertCodepoints(intArrayOf(0x200B, 0x103C), simulate(listOf(key('ြ'))))
        // Case 5: ြ -> က -> ကြ
        assertCodepoints(intArrayOf(0x1000, 0x103C), simulate(listOf(key('ြ'), key('က'))))
        // Case 6: ေ -> ြ -> က -> ကြေ
        assertCodepoints(intArrayOf(0x1000, 0x103C, 0x1031), simulate(listOf(key('ေ'), key('ြ'), key('က'))))
        // Case 7: ေ -> ြ -> ပ -> ပြေ
        assertCodepoints(intArrayOf(0x1015, 0x103C, 0x1031), simulate(listOf(key('ေ'), key('ြ'), key('ပ'))))
        // Case 8: ြ -> ေ -> က -> U+200B U+103C U+1000 U+1031
        assertCodepoints(
            intArrayOf(0x200B, 0x103C, 0x1000, 0x1031),
            simulate(listOf(key('ြ'), key('ေ'), key('က'))),
        )
    }

    @Test
    fun `spec cases 09 to 16 TBG medial and vowel canonical reordering`() {
        // Case 9: TBG ေ -> က -> ြ -> ကြေ
        assertCodepoints(
            intArrayOf(0x1000, 0x103C, 0x1031),
            simulate(listOf(key('ေ'), key('က'), key('ြ')), style = BurmeseTypingStyle.THIN_BONE_GYI),
        )
        // Case 10: ေ -> က -> ျ -> ကျေ
        assertCodepoints(intArrayOf(0x1000, 0x103B, 0x1031), simulate(listOf(key('ေ'), key('က'), key('ျ'))))
        // Case 11: ေ -> က -> ်[DT](ွ) -> ကွေ
        assertCodepoints(
            intArrayOf(0x1000, 0x103D, 0x1031),
            simulate(listOf(key('ေ'), key('က')) + dt('်', 'ွ')),
        )
        // Case 12: ေ -> ရ -> ျ[DT](ှ) -> ်[DT](ွ) -> ရွှေ
        assertCodepoints(
            intArrayOf(0x101B, 0x103D, 0x103E, 0x1031),
            simulate(listOf(key('ေ'), key('ရ')) + dt('ျ', 'ှ') + dt('်', 'ွ')),
        )
        // Case 13: ေ -> ရ -> ်[DT](ွ) -> ျ[DT](ှ) -> ရွှေ
        assertCodepoints(
            intArrayOf(0x101B, 0x103D, 0x103E, 0x1031),
            simulate(listOf(key('ေ'), key('ရ')) + dt('်', 'ွ') + dt('ျ', 'ှ')),
        )
        // Case 14: က -> ု -> ိ -> ကို
        assertCodepoints(intArrayOf(0x1000, 0x102D, 0x102F), simulate(listOf(key('က'), key('ု'), key('ိ'))))
        // Case 15: က -> ့[DT](ံ) -> ု -> ကုံ
        assertCodepoints(
            intArrayOf(0x1000, 0x102F, 0x1036),
            simulate(listOf(key('က')) + dt('့', 'ံ') + key('ု')),
        )
        // Case 16: က -> ြ[DT](ဲ) -> ိ -> ကိဲ
        assertCodepoints(
            intArrayOf(0x1000, 0x102D, 0x1032),
            simulate(listOf(key('က')) + dt('ြ', 'ဲ') + key('ိ')),
        )
    }

    @Test
    fun `spec cases 17 to 28 tall aa patsint kinzi double-tap ba and shift macro`() {
        // Case 17: ခ -> ာ -> ခါ
        assertCodepoints(intArrayOf(0x1001, 0x102B), simulate(listOf(key('ခ'), key('ာ'))))
        // Case 18: ဝ -> ာ -> ဝါ
        assertCodepoints(intArrayOf(0x101D, 0x102B), simulate(listOf(key('ဝ'), key('ာ'))))
        // Case 19: ေ -> ခ -> ာ -> ် -> ခေါ်
        assertCodepoints(
            intArrayOf(0x1001, 0x1031, 0x102B, 0x103A),
            simulate(listOf(key('ေ'), key('ခ'), key('ာ'), key('်'))),
        )
        // Case 20: ြ -> ခ -> ာ -> ခြာ (U+102C kept)
        assertCodepoints(intArrayOf(0x1001, 0x103C, 0x102C), simulate(listOf(key('ြ'), key('ခ'), key('ာ'))))
        // Case 21: မ -> န -> ္ -> တ -> ေ -> လ -> း -> မန္တလေး
        assertCodepoints(
            intArrayOf(0x1019, 0x1014, 0x1039, 0x1010, 0x101C, 0x1031, 0x1038),
            simulate(listOf(key('မ'), key('န'), key('္'), key('တ'), key('ေ'), key('လ'), key('း'))),
        )
        // Case 22: ေ -> က -> ္ -> ခ -> က္ခေ
        assertCodepoints(
            intArrayOf(0x1000, 0x1039, 0x1001, 0x1031),
            simulate(listOf(key('ေ'), key('က'), key('္'), key('ခ'))),
        )
        // Case 23: ေ -> ြ -> က -> ္ -> ခ -> က္ခြေ
        assertCodepoints(
            intArrayOf(0x1000, 0x1039, 0x1001, 0x103C, 0x1031),
            simulate(listOf(key('ေ'), key('ြ'), key('က'), key('္'), key('ခ'))),
        )
        // Case 24: ပ -> ု -> ပ -> ္ -> ပ -> ာ -> း -> ပုပ္ပါး
        assertCodepoints(
            intArrayOf(0x1015, 0x102F, 0x1015, 0x1039, 0x1015, 0x102B, 0x1038),
            simulate(listOf(key('ပ'), key('ု'), key('ပ'), key('္'), key('ပ'), key('ာ'), key('း'))),
        )
        // Case 25: သ -> င -> ် -> ္ -> ေ -> ဘ -> ာ -> သင်္ဘော
        assertCodepoints(
            intArrayOf(0x101E, 0x1004, 0x103A, 0x1039, 0x1018, 0x1031, 0x102C),
            simulate(listOf(key('သ'), key('င'), key('်'), key('္'), key('ေ'), key('ဘ'), key('ာ'))),
        )
        // Case 26: သ -> င -> ် -> ္ -> က -> ာ -> သင်္ကာ
        assertCodepoints(
            intArrayOf(0x101E, 0x1004, 0x103A, 0x1039, 0x1000, 0x102C),
            simulate(listOf(key('သ'), key('င'), key('်'), key('္'), key('က'), key('ာ'))),
        )
        // Case 27: ေ -> Pause -> ေ[DT](ဗ) -> ဗေ
        assertCodepoints(
            intArrayOf(0x1017, 0x1031),
            simulate(listOf(key('ေ'), Step.Pause) + dt('ေ', 'ဗ')),
        )
        // Case 28: ေ -> [Shift+ရ](4500) -> ဋ္ဌေ
        assertCodepoints(
            intArrayOf(0x100B, 0x1039, 0x100C, 0x1031),
            simulate(listOf(key('ေ'), Step.Macro(KeyCodes.MACRO_TTA_TTHA))),
        )
    }

    @Test
    fun `spec cases 29 to 36 smart backspace`() {
        // Case 29: မ -> ေ -> က -> [BS] -> မ\u200Bေ (+ ခ -> မခေ)
        assertCodepoints(
            intArrayOf(0x1019, 0x200B, 0x1031),
            simulate(listOf(key('မ'), key('ေ'), key('က'), Step.Backspace)),
        )
        assertCodepoints(
            intArrayOf(0x1019, 0x1001, 0x1031),
            simulate(listOf(key('မ'), key('ေ'), key('က'), Step.Backspace, key('ခ'))),
        )
        // Case 30: မ -> ေ -> [BS] -> မ
        assertCodepoints(
            intArrayOf(0x1019),
            simulate(listOf(key('မ'), key('ေ'), Step.Backspace)),
        )
        // Case 31: မ -> ေ -> ြ -> က -> [BS] -> မ\u200Bြေ
        assertCodepoints(
            intArrayOf(0x1019, 0x200B, 0x103C, 0x1031),
            simulate(listOf(key('မ'), key('ေ'), key('ြ'), key('က'), Step.Backspace)),
        )
        // Case 32: TBG မ -> ေ -> က -> ြ -> [BS] -> မကေ
        assertCodepoints(
            intArrayOf(0x1019, 0x1000, 0x1031),
            simulate(listOf(key('မ'), key('ေ'), key('က'), key('ြ'), Step.Backspace), style = BurmeseTypingStyle.THIN_BONE_GYI),
        )
        // Case 33: မ -> ေ -> က -> ျ -> [BS] -> မကေ
        assertCodepoints(
            intArrayOf(0x1019, 0x1000, 0x1031),
            simulate(listOf(key('မ'), key('ေ'), key('က'), key('ျ'), Step.Backspace)),
        )
        // Case 34: မ -> ေ -> က -> ်[DT](ွ) -> [BS] -> မကေ
        assertCodepoints(
            intArrayOf(0x1019, 0x1000, 0x1031),
            simulate(listOf(key('မ'), key('ေ'), key('က')) + dt('်', 'ွ') + Step.Backspace),
        )
        // Case 35: မ -> ြ -> က -> [BS] -> မက
        assertCodepoints(
            intArrayOf(0x1019, 0x1000),
            simulate(listOf(key('မ'), key('ြ'), key('က'), Step.Backspace)),
        )
        // Case 36: မ -> ြ -> [BS] -> မ
        assertCodepoints(
            intArrayOf(0x1019),
            simulate(listOf(key('မ'), key('ြ'), Step.Backspace)),
        )
    }

    @Test
    fun `additional shift macros double taps standard unicode and clean-room fixes`() {
        // Shift macros 4501 (ဏ္ဍ) and 4502 (၎င်း)
        assertCodepoints(intArrayOf(0x100F, 0x1039, 0x100D), simulate(listOf(Step.Macro(KeyCodes.MACRO_NNA_DDA))))
        assertCodepoints(intArrayOf(0x104E, 0x1004, 0x103A, 0x1038), simulate(listOf(Step.Macro(KeyCodes.MACRO_LAKAUNG))))

        // Additional DT checks: ြ[DT] -> ဲ after က, က[DT] -> ဿ, ဘ[DT] -> ၊, ယ[DT] -> ။
        assertCodepoints(intArrayOf(0x1000, 0x1032), simulate(listOf(key('က')) + dt('ြ', 'ဲ')))
        assertCodepoints(intArrayOf(0x103F), simulate(dt('က', 'ဿ')))
        assertCodepoints(intArrayOf(0x1000, 0x104A), simulate(listOf(key('က')) + dt('ဘ', '၊')))
        assertCodepoints(intArrayOf(0x1000, 0x104B), simulate(listOf(key('က')) + dt('ယ', '။')))

        // Standard Unicode style (no ZWSP preposing; local medial/vowel swaps only; `ေ` not swapped)
        assertCodepoints(
            intArrayOf(0x1000, 0x103C, 0x1031),
            simulate(listOf(key('က'), key('ြ'), key('ေ')), style = BurmeseTypingStyle.UNICODE),
        )
        assertCodepoints(
            intArrayOf(0x1000, 0x103C, 0x103D),
            simulate(listOf(key('က'), key('ွ'), key('ြ')), style = BurmeseTypingStyle.UNICODE),
        )
        assertCodepoints(
            intArrayOf(0x1000, 0x1031, 0x103C),
            simulate(listOf(key('က'), key('ေ'), key('ြ')), style = BurmeseTypingStyle.UNICODE),
        )
        assertCodepoints(
            intArrayOf(0x1000, 0x102D, 0x102F),
            simulate(listOf(key('က'), key('ု'), key('ိ')), style = BurmeseTypingStyle.UNICODE),
        )

        // Clean-room fix 1: U+1038 visarga excluded from isConsonant (does not absorb ZWSP+ေ)
        assertCodepoints(
            intArrayOf(0x200B, 0x1031, 0x1038),
            simulate(listOf(key('ေ'), key('း'))),
        )

        // Clean-room fix 2: Kinzi tall-ါ uses host consonant C2 ∈ T (သင်္ဂါ -> ါ, ဟင်္သာ -> ာ)
        assertCodepoints(
            intArrayOf(0x101E, 0x1004, 0x103A, 0x1039, 0x1002, 0x102B),
            simulate(listOf(key('သ'), key('င'), key('်'), key('္'), key('ဂ'), key('ာ'))),
        )
        assertCodepoints(
            intArrayOf(0x101F, 0x1004, 0x103A, 0x1039, 0x101E, 0x102C),
            simulate(listOf(key('ဟ'), key('င'), key('်'), key('္'), key('သ'), key('ာ'))),
        )

        // Clean-room fix 3: Cှေ + BS -> Cေ
        assertCodepoints(
            intArrayOf(0x1019, 0x1000, 0x1031),
            simulate(listOf(key('မ'), key('ေ'), key('က')) + dt('ျ', 'ှ') + Step.Backspace),
        )

        // Clean-room fix 4: length-2 Cေ + BS -> \u200Bေ (+ ခ -> ခေ)
        assertCodepoints(
            intArrayOf(0x200B, 0x1031),
            simulate(listOf(key('ေ'), key('က'), Step.Backspace)),
        )
        assertCodepoints(
            intArrayOf(0x1001, 0x1031),
            simulate(listOf(key('ေ'), key('က'), Step.Backspace, key('ခ'))),
        )
    }

    @Test
    fun `non-composing mode achieves parity on representative cases 1 to 28`() {
        assertCodepoints(
            intArrayOf(0x1000, 0x103C, 0x1031),
            simulate(listOf(key('ေ'), key('ြ'), key('က')), supportsComposing = false),
        )
        assertCodepoints(
            intArrayOf(0x101B, 0x103D, 0x103E, 0x1031),
            simulate(listOf(key('ေ'), key('ရ')) + dt('ျ', 'ှ') + dt('်', 'ွ'), supportsComposing = false),
        )
        assertCodepoints(
            intArrayOf(0x101B, 0x103D, 0x103E, 0x1031),
            simulate(listOf(key('ေ'), key('ရ')) + dt('်', 'ွ') + dt('ျ', 'ှ'), supportsComposing = false),
        )
        assertCodepoints(
            intArrayOf(0x1015, 0x102F, 0x1015, 0x1039, 0x1015, 0x102B, 0x1038),
            simulate(
                listOf(key('ပ'), key('ု'), key('ပ'), key('္'), key('ပ'), key('ာ'), key('း')),
                supportsComposing = false,
            ),
        )
        assertCodepoints(
            intArrayOf(0x1017, 0x1031),
            simulate(listOf(key('ေ'), Step.Pause) + dt('ေ', 'ဗ'), supportsComposing = false),
        )
        assertCodepoints(
            intArrayOf(0x100B, 0x1039, 0x100C, 0x1031),
            simulate(listOf(key('ေ'), Step.Macro(KeyCodes.MACRO_TTA_TTHA)), supportsComposing = false),
        )
        assertCodepoints(
            intArrayOf(0x101B, 0x1031, 0x1017, 0x1030, 0x1038),
            simulate(
                listOf(key('ေ'), key('ရ')) + dt('ေ', 'ဗ') + listOf(key('ူ'), key('း')),
                supportsComposing = false,
            ),
        )
    }

    @Test
    fun `ba after preceding syllable thaway preserves previous vowel and tbg skips zwsp+thaway`() {
        val baganAndTbg = listOf(BurmeseTypingStyle.BAGAN, BurmeseTypingStyle.THIN_BONE_GYI)
        val composingModes = listOf(true, false)
        for (style in baganAndTbg) {
            for (composing in composingModes) {
                // ရေဗူး (ေ[DT] -> ဗ)
                assertEquals(
                    "ရေဗူး",
                    simulate(
                        listOf(key('ေ'), key('ရ')) + dt('ေ', 'ဗ') + listOf(key('ူ'), key('း')),
                        style = style,
                        supportsComposing = composing,
                    ),
                )
                // ရေဗူး (Shifted ဗ)
                assertEquals(
                    "ရေဗူး",
                    simulate(
                        listOf(key('ေ'), key('ရ'), Step.Key('ဗ', shifted = true), key('ူ'), key('း')),
                        style = style,
                        supportsComposing = composing,
                    ),
                )
                // လေဗွေ (ေ + ြ/်[DT] + ေ)
                assertEquals(
                    "လေဗွေ",
                    simulate(
                        listOf(key('ေ'), key('လ'), key('ေ')) + dt('ေ', 'ဗ') + dt('်', 'ွ'),
                        style = style,
                        supportsComposing = composing,
                    ),
                )
                // နေဗီ and ကြေဗ
                assertEquals(
                    "နေဗီ",
                    simulate(
                        listOf(key('ေ'), key('န'), Step.Key('ဗ', shifted = true), key('ီ')),
                        style = style,
                        supportsComposing = composing,
                    ),
                )
                assertEquals(
                    "ကြေဗ",
                    simulate(
                        listOf(key('ြ'), key('ေ'), key('က'), Step.Key('ဗ', shifted = true)).let {
                            if (style == BurmeseTypingStyle.BAGAN) {
                                listOf(key('ေ'), key('ြ'), key('က'), Step.Key('ဗ', shifted = true))
                            } else {
                                listOf(key('ေ'), key('က'), key('ြ'), Step.Key('ဗ', shifted = true))
                            }
                        },
                        style = style,
                        supportsComposing = composing,
                    ),
                )
            }
        }

        // Bare unattached leading 'ေ' + 'ဗ' still simplifies to 'ဗ'
        assertEquals(
            BufferEdit(deleteBefore = 1, insertText = "ဗ"),
            BurmeseReorderingEngine.computeInsertEdit(
                tail = "\u1031",
                code = 'ဗ'.code,
                style = BurmeseTypingStyle.BAGAN,
            ),
        )

        // TBG: ေ -> ြ -> က does not merge ZWSP+ေ into an unabsorbable ZWSP+ြေ
        assertCodepoints(
            intArrayOf(0x200B, 0x1031, 0x103C, 0x1000),
            simulate(listOf(key('ေ'), key('ြ'), key('က')), style = BurmeseTypingStyle.THIN_BONE_GYI),
        )
    }
}
