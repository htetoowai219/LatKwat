package me.htetoowai.latkwat.core

/**
 * Shared Smart Punctuation Spacing rules across keyboard and handwriting candidate commits.
 * When a candidate insertion leaves a pending trailing space, typing a sentence/clause
 * punctuation mark removes that space before committing the punctuation.
 */
object SmartPunctuation {

    val PUNCTUATION_CHARS: Set<Char> = setOf('.', ',', '!', '?', ':', ';')

    fun isSmartPunctuationChar(ch: Char): Boolean = ch in PUNCTUATION_CHARS

    fun isSmartPunctuationText(text: String?): Boolean =
        text != null && text.length == 1 && text[0] in PUNCTUATION_CHARS

    fun isSmartPunctuationEvent(event: EngineKeyEvent): Boolean {
        val explicit = event.outputText
        if (explicit != null) {
            return isSmartPunctuationText(explicit)
        }
        return event.code > 0 && isSmartPunctuationChar(event.code.toChar())
    }

    /** Key codes that only switch shift/layer/UI state and preserve pending trailing-space state. */
    fun preservesTrailingSpace(code: Int, currentLayer: KeyboardLayer = KeyboardLayer.ALPHABET): Boolean = when (code) {
        KeyCodes.SHIFT,
        KeyCodes.SHIFT_LOCK,
        KeyCodes.SYMBOLS,
        KeyCodes.ALT_SYMBOLS,
        KeyCodes.NUM_BAR_EN,
        KeyCodes.NUM_BAR_MY,
        KeyCodes.NUM_BAR_JA,
        KeyCodes.NUM_BAR_LOCK,
        KeyCodes.CANCEL,
        KeyCodes.SETTINGS,
        -> true

        else -> false
    }

    fun shouldStripTrailingSpace(
        trailingSpacePending: Boolean,
        buffer: InputBufferContext,
    ): Boolean = trailingSpacePending &&
        buffer.composingText.isEmpty() &&
        !buffer.hasSelection &&
        buffer.textBeforeCursor.endsWith(" ")

    fun prependTrailingSpaceDeleteIfNeeded(
        trailingSpacePending: Boolean,
        event: EngineKeyEvent,
        buffer: InputBufferContext,
        actions: List<InputAction>,
    ): List<InputAction> {
        if (!isSmartPunctuationEvent(event)) return actions
        if (!shouldStripTrailingSpace(trailingSpacePending, buffer)) return actions
        if (actions.firstOrNull() is InputAction.DeleteSurroundingText) return actions
        return listOf(InputAction.DeleteSurroundingText(beforeLength = 1, afterLength = 0)) + actions
    }
}
