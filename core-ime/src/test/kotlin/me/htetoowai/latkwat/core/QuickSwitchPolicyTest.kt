package me.htetoowai.latkwat.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuickSwitchPolicyTest {

    @Test
    fun `quick tap toggles strictly between default en and my even when ja is enabled`() {
        val enabled = listOf("en", "my", "ja")
        val pair = QuickSwitchPair(firstEngineId = "en", secondEngineId = "my")

        assertEquals("my", QuickSwitchPolicy.nextOnQuickTap("en", enabled, pair))
        assertEquals("en", QuickSwitchPolicy.nextOnQuickTap("my", enabled, pair))
    }

    @Test
    fun `quick tap from 3rd language jumps to configured pair first engine`() {
        val enabled = listOf("en", "my", "ja")
        val pair = QuickSwitchPair(firstEngineId = "my", secondEngineId = "ja")

        assertEquals("my", QuickSwitchPolicy.nextOnQuickTap("en", enabled, pair))
        assertEquals("ja", QuickSwitchPolicy.nextOnQuickTap("my", enabled, pair))
        assertEquals("my", QuickSwitchPolicy.nextOnQuickTap("ja", enabled, pair))
    }

    @Test
    fun `normalize repairs disabled or duplicate engines deterministically`() {
        val enabled = listOf("en", "my")
        val disabledPair = QuickSwitchPair(firstEngineId = "ja", secondEngineId = "ja")

        val normalized = QuickSwitchPolicy.normalize(disabledPair, enabled)
        assertEquals(QuickSwitchPair(firstEngineId = "en", secondEngineId = "my"), normalized)
    }

    @Test
    fun `single enabled language collapses quick switch to that language`() {
        val enabled = listOf("en")
        val pair = QuickSwitchPair(firstEngineId = "en", secondEngineId = "my")

        assertEquals("en", QuickSwitchPolicy.nextOnQuickTap("en", enabled, pair))
        assertEquals("en", QuickSwitchPolicy.nextOnQuickTap("my", enabled, pair))
    }

    @Test
    fun `nextLayoutId cycles only when engine exposes multiple layouts`() {
        val singleLayoutEngine = object : InputEngine {
            override val id = "en"
            override val displayName = "English"
            override val localeTag = "en_US"
            override val numberBarDigits = emptyList<KeySpec>()
            override fun supportedLayouts() = listOf(KeyboardLayoutVariant("qwerty", "ABC"))
            override fun getLayout(state: KeyboardState, editor: EditorContext) =
                KeyboardLayout(emptyList(), emptyList(), "Lat Kwat", "#12")
            override fun onKey(event: EngineKeyEvent, state: KeyboardState, editor: EditorContext, buffer: InputBufferContext) =
                EngineResult(emptyList(), state)
            override fun onBackspace(isMultiTapReplace: Boolean, state: KeyboardState, editor: EditorContext, buffer: InputBufferContext) =
                EngineResult(emptyList(), state)
            override fun onReset(state: KeyboardState, editor: EditorContext) = state
        }

        assertNull(QuickSwitchPolicy.nextLayoutId(singleLayoutEngine, KeyboardState()))

        val multiLayoutEngine = object : InputEngine by singleLayoutEngine {
            override fun supportedLayouts() = listOf(
                KeyboardLayoutVariant("romaji", "あ"),
                KeyboardLayoutVariant("flick", "12鍵"),
            )
        }

        assertEquals("flick", QuickSwitchPolicy.nextLayoutId(multiLayoutEngine, KeyboardState()))
        assertEquals(
            "romaji",
            QuickSwitchPolicy.nextLayoutId(
                multiLayoutEngine,
                KeyboardState(activeLayoutIds = mapOf("en" to "flick")),
            ),
        )
    }
}
