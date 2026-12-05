package me.htetoowai.latkwat.engine.en

import me.htetoowai.latkwat.core.EditorContext
import me.htetoowai.latkwat.core.FieldType

/** Pure-Kotlin sentence-start Auto-Capitalize policy combining platform caps mode and text fallback. */
object EnglishAutoCapsPolicy {

    private val SENTENCE_TERMINATORS = charArrayOf('.', '!', '?')

    fun shouldAutoCapitalize(
        enabled: Boolean,
        editor: EditorContext,
        textBeforeCursor: String?,
    ): Boolean {
        if (!enabled || editor.fieldType != FieldType.STANDARD) return false
        if (editor.autoCapsMode) return true
        if (textBeforeCursor == null) return false
        if (textBeforeCursor.isEmpty()) return true

        var index = textBeforeCursor.length - 1
        var sawTrailingWhitespace = false
        while (index >= 0 && textBeforeCursor[index].isWhitespace()) {
            val ch = textBeforeCursor[index]
            if (ch == '\n' || ch == '\r') {
                return true
            }
            sawTrailingWhitespace = true
            index--
        }
        if (!sawTrailingWhitespace) return false
        return index >= 0 && textBeforeCursor[index] in SENTENCE_TERMINATORS
    }
}
