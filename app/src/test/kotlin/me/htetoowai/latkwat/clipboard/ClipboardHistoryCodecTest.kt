package me.htetoowai.latkwat.clipboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardHistoryCodecTest {

    @Test
    fun `round-trips recent and pinned clips including multiline escapes and Unicode`() {
        val original = ClipboardSnapshot(
            recent = listOf(
                ClipboardClip(
                    id = "r1",
                    text = "Line 1\nLine 2\t\"quoted\" \\ slash",
                    createdAtEpochMs = 1_700_000_005_000L,
                    pinned = false,
                ),
                ClipboardClip(
                    id = "r2",
                    text = "မင်္ဂလာပါ · 日本語",
                    createdAtEpochMs = 1_700_000_001_000L,
                    pinned = false,
                ),
            ),
            pinned = listOf(
                ClipboardClip(
                    id = "p1",
                    text = "https://latkwat.example/test?q=1&v=2",
                    createdAtEpochMs = 1_699_990_000_000L,
                    pinned = true,
                ),
            ),
        )

        val encoded = ClipboardHistoryCodec.encodeJson(original)
        val decoded = ClipboardHistoryCodec.decodeJson(encoded)

        assertNotNull(decoded)
        assertEquals(original, decoded)
    }

    @Test
    fun `rejects invalid JSON unsupported schemaVersion and skips malformed entries safely`() {
        assertNull(ClipboardHistoryCodec.decodeJson(""))
        assertNull(ClipboardHistoryCodec.decodeJson("{not-json"))
        assertNull(ClipboardHistoryCodec.decodeJson("{\"schemaVersion\":99,\"recent\":[],\"pinned\":[]}"))

        val oversized = "x".repeat(ClipboardHistoryBounds.MAX_JSON_FILE_BYTES + 1)
        assertNull(ClipboardHistoryCodec.decodeJson(oversized))

        val partiallyValid = """
            {
              "schemaVersion": 1,
              "recent": [
                {"id": "", "text": "missing id", "createdAtEpochMs": 1000},
                {"id": "ok1", "text": "   ", "createdAtEpochMs": 1000},
                {"id": "ok2", "text": "valid clip", "createdAtEpochMs": 2000}
              ],
              "pinned": [
                {"id": "p1", "text": "pinned clip", "createdAtEpochMs": 1500}
              ]
            }
        """.trimIndent()
        val decoded = ClipboardHistoryCodec.decodeJson(partiallyValid)
        assertNotNull(decoded)
        assertEquals(listOf("valid clip"), decoded!!.recent.map { it.text })
        assertTrue(decoded.pinned.single().pinned)
    }
}
