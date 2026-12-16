package me.htetoowai.latkwat.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalImeFilterTest {

    @Test
    fun `filterAndSort removes LatKwat entries deduplicates and sorts third-party IMEs`() {
        val input = listOf(
            ExternalImeDescriptor(
                imeId = "me.htetoowai.latkwat/.ime.LatKwatImeService",
                packageName = "me.htetoowai.latkwat",
                label = "LatKwat",
            ),
            ExternalImeDescriptor(
                imeId = "com.google.android.inputmethod.latin/com.android.inputmethod.latin.LatinIME",
                packageName = "com.google.android.inputmethod.latin",
                label = "Gboard",
            ),
            ExternalImeDescriptor(
                imeId = "com.bagan.keyboard/.BaganIme",
                packageName = "com.bagan.keyboard",
                label = "Bagan Keyboard",
            ),
            ExternalImeDescriptor(
                imeId = "com.google.android.inputmethod.latin/com.android.inputmethod.latin.LatinIME",
                packageName = "com.google.android.inputmethod.latin",
                label = "Gboard",
            ),
            ExternalImeDescriptor(
                imeId = "   ",
                packageName = "com.invalid.empty",
                label = "Empty",
            ),
        )

        val result = ExternalImeFilter.filterAndSort(
            enabledImes = input,
            ownPackageName = "me.htetoowai.latkwat",
        )

        assertEquals(
            listOf(
                ExternalImeItem(imeId = "com.bagan.keyboard/.BaganIme", label = "Bagan Keyboard"),
                ExternalImeItem(
                    imeId = "com.google.android.inputmethod.latin/com.android.inputmethod.latin.LatinIME",
                    label = "Gboard",
                ),
            ),
            result,
        )
    }

    @Test
    fun `filterAndSort falls back to imeId when label is blank and returns empty when only LatKwat enabled`() {
        val onlyOwn = listOf(
            ExternalImeDescriptor(
                imeId = "me.htetoowai.latkwat/.ime.LatKwatImeService",
                packageName = "me.htetoowai.latkwat",
                label = "LatKwat",
            ),
        )
        assertTrue(ExternalImeFilter.filterAndSort(onlyOwn, "me.htetoowai.latkwat").isEmpty())

        val blankLabel = listOf(
            ExternalImeDescriptor(
                imeId = "org.example.ime/.Service",
                packageName = "org.example.ime",
                label = "   ",
            ),
        )
        assertEquals(
            listOf(ExternalImeItem(imeId = "org.example.ime/.Service", label = "org.example.ime/.Service")),
            ExternalImeFilter.filterAndSort(blankLabel, "me.htetoowai.latkwat"),
        )
    }

    @Test
    fun `dialogTitleForEngine formats internal languages including Korean`() {
        assertEquals("English", ExternalImeFilter.dialogTitleForEngine("en", "English"))
        assertEquals("မြန်မာ (Burmese)", ExternalImeFilter.dialogTitleForEngine("my", "Unicode"))
        assertEquals("abc → 日本語", ExternalImeFilter.dialogTitleForEngine("ja", "Japanese"))
        assertEquals("한국어 (2-Bulsik)", ExternalImeFilter.dialogTitleForEngine("ko", "Korean"))
    }
}
