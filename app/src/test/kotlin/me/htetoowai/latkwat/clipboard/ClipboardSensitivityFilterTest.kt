package me.htetoowai.latkwat.clipboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardSensitivityFilterTest {

    @Test
    fun `rejects sensitive flag on API 33 plus while allowing normal pre-33 fallback check`() {
        assertTrue(ClipboardSensitivityFilter.isSensitiveFlagActive(extraIsSensitive = true, sdkInt = 33))
        assertTrue(ClipboardSensitivityFilter.isSensitiveFlagActive(extraIsSensitive = true, sdkInt = 35))
        assertFalse(ClipboardSensitivityFilter.isSensitiveFlagActive(extraIsSensitive = false, sdkInt = 35))
        assertFalse(ClipboardSensitivityFilter.isSensitiveFlagActive(extraIsSensitive = true, sdkInt = 32))
    }

    @Test
    fun `rejects blank null sensitive and oversized text`() {
        assertNull(ClipboardSensitivityFilter.sanitizeCapturableText(null, isSensitive = false))
        assertNull(ClipboardSensitivityFilter.sanitizeCapturableText("", isSensitive = false))
        assertNull(ClipboardSensitivityFilter.sanitizeCapturableText("   \n\t  ", isSensitive = false))
        assertNull(ClipboardSensitivityFilter.sanitizeCapturableText("s3cr3t!", isSensitive = true))

        val tooLong = "a".repeat(ClipboardHistoryBounds.MAX_CLIP_TEXT_CHARS + 1)
        assertNull(ClipboardSensitivityFilter.sanitizeCapturableText(tooLong, isSensitive = false))

        val maxAllowed = "a".repeat(ClipboardHistoryBounds.MAX_CLIP_TEXT_CHARS)
        assertEquals(
            maxAllowed,
            ClipboardSensitivityFilter.sanitizeCapturableText(maxAllowed, isSensitive = false),
        )
        assertEquals(
            "Hello မင်္ဂလာပါ こんにちは",
            ClipboardSensitivityFilter.sanitizeCapturableText("Hello မင်္ဂလာပါ こんにちは", isSensitive = false),
        )
    }
}
