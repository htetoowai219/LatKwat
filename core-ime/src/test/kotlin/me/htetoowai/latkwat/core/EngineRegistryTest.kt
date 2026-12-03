package me.htetoowai.latkwat.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EngineRegistryTest {

    private class FakeEngine(
        override val id: String,
        override val displayName: String,
        override val localeTag: String = "${id}_XX",
    ) : InputEngine {
        override val numberBarDigits: List<KeySpec> = emptyList()
        override fun getLayout(state: KeyboardState, editor: EditorContext): KeyboardLayout =
            KeyboardLayout(emptyList(), emptyList(), displayName, "#12")

        override fun onKey(
            event: EngineKeyEvent,
            state: KeyboardState,
            editor: EditorContext,
            buffer: InputBufferContext,
        ): EngineResult = EngineResult(emptyList(), state)

        override fun onBackspace(
            isMultiTapReplace: Boolean,
            state: KeyboardState,
            editor: EditorContext,
            buffer: InputBufferContext,
        ): EngineResult = EngineResult(emptyList(), state)

        override fun onReset(state: KeyboardState, editor: EditorContext): KeyboardState = state
    }

    @Test(expected = IllegalArgumentException::class)
    fun `empty engine list throws`() {
        EngineRegistry(emptyList())
    }

    @Test(expected = IllegalArgumentException::class)
    fun `duplicate engine ids throw`() {
        EngineRegistry(listOf(FakeEngine("en", "English"), FakeEngine("en", "Dup")))
    }

    @Test
    fun `activeEngine falls back to first engine when id unknown`() {
        val en = FakeEngine("en", "English")
        val my = FakeEngine("my", "Unicode")
        val registry = EngineRegistry(listOf(en, my))

        assertEquals("my", registry.activeEngine("my").id)
        assertEquals("en", registry.activeEngine("unknown").id)
        assertNull(registry.get("unknown"))
        assertEquals(listOf(en, my), registry.all())
    }

    @Test
    fun `nextEngineId cycles in registration order and wraps around`() {
        val en = FakeEngine("en", "English")
        val my = FakeEngine("my", "Unicode")
        val registry = EngineRegistry(listOf(en, my))

        assertEquals("my", registry.nextEngineId("en"))
        assertEquals("en", registry.nextEngineId("my"))
        assertEquals("en", registry.nextEngineId("missing"))
    }

    @Test
    fun `engineForLocale matches exact normalized tag and language prefix`() {
        val en = FakeEngine("en", "English", localeTag = "en_US")
        val my = FakeEngine("my", "Unicode", localeTag = "my_MM")
        val registry = EngineRegistry(listOf(en, my))

        assertEquals(my, registry.engineForLocale("my_MM"))
        assertEquals(my, registry.engineForLocale("my-MM"))
        assertEquals(my, registry.engineForLocale("my"))
        assertEquals(en, registry.engineForLocale("en_GB"))
        assertNull(registry.engineForLocale(""))
        assertNull(registry.engineForLocale("ja_JP"))
    }
}
