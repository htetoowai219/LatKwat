package me.htetoowai.latkwat.handwriting

import org.junit.Assert.assertEquals
import org.junit.Test

class HandwritingLanguageTest {

    @Test
    fun `fromEngineId resolves ko to KOREAN with ko bcp47 tag and Hangul shortLabel`() {
        val resolved = HandwritingLanguage.fromEngineId("ko")
        assertEquals(HandwritingLanguage.KOREAN, resolved)
        assertEquals("ko", resolved.engineId)
        assertEquals("ko", resolved.bcp47Tag)
        assertEquals("한국어", resolved.shortLabel)
    }

    @Test
    fun `Korean auto-commit omits trailing space for continuous Hangul composition`() {
        assertEquals(
            "한",
            HandwritingSessionController.formatAutoCommitText(HandwritingLanguage.KOREAN, "한"),
        )
        assertEquals(
            "hello ",
            HandwritingSessionController.formatAutoCommitText(HandwritingLanguage.ENGLISH, "hello"),
        )
    }
}
