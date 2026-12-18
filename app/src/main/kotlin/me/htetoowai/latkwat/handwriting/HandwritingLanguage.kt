package me.htetoowai.latkwat.handwriting

import androidx.annotation.StringRes
import me.htetoowai.latkwat.R

/** Supported offline handwriting languages aligned with IME engine IDs and ML Kit BCP-47 tags. */
enum class HandwritingLanguage(
    val engineId: String,
    val bcp47Tag: String,
    @StringRes val displayNameRes: Int,
    val shortLabel: String,
) {
    ENGLISH(
        engineId = "en",
        bcp47Tag = "en",
        displayNameRes = R.string.handwriting_lang_english,
        shortLabel = "EN",
    ),
    BURMESE(
        engineId = "my",
        bcp47Tag = "my",
        displayNameRes = R.string.handwriting_lang_burmese,
        shortLabel = "မြန်မာ",
    ),
    JAPANESE(
        engineId = "ja",
        bcp47Tag = "ja",
        displayNameRes = R.string.handwriting_lang_japanese,
        shortLabel = "日本語",
    ),
    KOREAN(
        engineId = "ko",
        bcp47Tag = "ko",
        displayNameRes = R.string.handwriting_lang_korean,
        shortLabel = "한국어",
    ),
    ;

    companion object {
        fun fromEngineId(engineId: String): HandwritingLanguage =
            entries.firstOrNull { it.engineId == engineId } ?: ENGLISH
    }
}
