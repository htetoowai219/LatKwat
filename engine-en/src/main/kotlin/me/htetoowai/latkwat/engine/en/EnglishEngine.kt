package me.htetoowai.latkwat.engine.en

import me.htetoowai.latkwat.core.EditorContext
import me.htetoowai.latkwat.core.EngineKeyEvent
import me.htetoowai.latkwat.core.EngineResult
import me.htetoowai.latkwat.core.FieldType
import me.htetoowai.latkwat.core.ImeAction
import me.htetoowai.latkwat.core.InputAction
import me.htetoowai.latkwat.core.InputBufferContext
import me.htetoowai.latkwat.core.InputEngine
import me.htetoowai.latkwat.core.KeyCodes
import me.htetoowai.latkwat.core.KeySpec
import me.htetoowai.latkwat.core.KeyboardLayer
import me.htetoowai.latkwat.core.KeyboardLayout
import me.htetoowai.latkwat.core.KeyboardState
import me.htetoowai.latkwat.core.LogicalKeyCode
import me.htetoowai.latkwat.core.PrefixTrieSuggestionProvider
import me.htetoowai.latkwat.core.ShiftState
import me.htetoowai.latkwat.core.SuggestionProvider

/**
 * Pure-Kotlin English QWERTY and symbol engine implementing Shift/Caps Lock,
 * `#12 -> {}_ -> 123` cycling, word-delete, composing prefix suggestions, and non-composing output.
 */
class EnglishEngine(
    private val suggestionProvider: SuggestionProvider = PrefixTrieSuggestionProvider(
        words = EnglishStarterWords.words,
        ignoreCase = true,
        stripZwsp = false,
    ),
) : InputEngine {
    override val id: String = "en"
    override val displayName: String = "English"
    override val localeTag: String = "en_US"
    override val supportsAutoCaps: Boolean = true
    override val numberBarDigits: List<KeySpec> = EnglishKeymaps.numberBarDigits

    override fun getLayout(state: KeyboardState, editor: EditorContext): KeyboardLayout =
        when (state.layer) {
            KeyboardLayer.ALPHABET -> EnglishKeymaps.alphabetLayout(editor)
            KeyboardLayer.SYMBOLS_MAIN -> EnglishKeymaps.symbolsMainLayout(editor)
            KeyboardLayer.SYMBOLS_ALT -> EnglishKeymaps.symbolsAltLayout(editor)
            KeyboardLayer.SYMBOLS_NUMPAD -> EnglishKeymaps.symbolsNumpadLayout()
        }

    override fun onReset(state: KeyboardState, editor: EditorContext): KeyboardState {
        val targetLayer = if (editor.fieldType == FieldType.NUMBER) {
            KeyboardLayer.SYMBOLS_NUMPAD
        } else {
            KeyboardLayer.ALPHABET
        }
        val targetShift = if (editor.fieldType == FieldType.STANDARD && editor.autoCapsMode) {
            ShiftState.SHIFTED
        } else {
            ShiftState.OFF
        }
        return state.copy(
            activeEngineId = id,
            layer = targetLayer,
            shiftState = targetShift,
        )
    }

    override fun onKey(
        event: EngineKeyEvent,
        state: KeyboardState,
        editor: EditorContext,
        buffer: InputBufferContext,
    ): EngineResult = when (event.code) {
        KeyCodes.SHIFT -> handleShift(state, editor, buffer)
        KeyCodes.SHIFT_LOCK -> handleShiftLock(state, editor, buffer)
        KeyCodes.SYMBOLS -> handleSymbolsCycle(state, buffer)
        KeyCodes.ALT_SYMBOLS -> handleAltSymbolsToggle(state, buffer)
        KeyCodes.NUM_BAR_EN,
        KeyCodes.NUM_BAR_MY,
        -> {
            val nextVisible = !state.numberBarVisible
            EngineResult(
                actions = listOf(InputAction.ToggleNumberBar(nextVisible)),
                nextState = state.copy(numberBarVisible = nextVisible),
                candidates = suggestFor(buffer.composingText, editor),
            )
        }

        KeyCodes.GLOBE -> handleGlobe(state, buffer)
        KeyCodes.SWITCH_ENGINE -> EngineResult(
            actions = finishComposingIfActive(buffer) + InputAction.SwitchEngine(targetEngineId = null),
            nextState = state,
        )
        KeyCodes.CANCEL -> EngineResult(
            actions = listOf(InputAction.HideKeyboard),
            nextState = state,
            candidates = suggestFor(buffer.composingText, editor),
        )

        KeyCodes.SETTINGS -> EngineResult(
            actions = listOf(InputAction.ShowImePicker),
            nextState = state,
            candidates = suggestFor(buffer.composingText, editor),
        )

        KeyCodes.OPEN_SETTINGS -> EngineResult(
            actions = finishComposingIfActive(buffer) + InputAction.OpenSettings,
            nextState = state,
        )

        KeyCodes.HANDWRITING_TOGGLE -> EngineResult(
            actions = finishComposingIfActive(buffer) + InputAction.ToggleHandwriting,
            nextState = state,
        )

        KeyCodes.PASTE -> EngineResult(
            actions = finishComposingIfActive(buffer) + InputAction.PasteClipboard,
            nextState = state,
        )

        KeyCodes.DELETE -> onBackspace(
            isMultiTapReplace = false,
            state = state,
            editor = editor,
            buffer = buffer,
        )

        KeyCodes.DELETE_WORD -> handleDeleteWord(state, buffer)
        KeyCodes.ESC -> sendNavigationKey(LogicalKeyCode.ESCAPE, state, buffer)
        KeyCodes.TAB -> sendNavigationKey(LogicalKeyCode.TAB, state, buffer)
        KeyCodes.ARROW_LEFT -> sendNavigationKey(LogicalKeyCode.DPAD_LEFT, state, buffer)
        KeyCodes.ARROW_RIGHT -> sendNavigationKey(LogicalKeyCode.DPAD_RIGHT, state, buffer)
        KeyCodes.ARROW_UP -> sendNavigationKey(LogicalKeyCode.DPAD_UP, state, buffer)
        KeyCodes.ARROW_DOWN -> sendNavigationKey(LogicalKeyCode.DPAD_DOWN, state, buffer)
        KeyCodes.SPACE -> handleSpace(state, buffer)
        KeyCodes.ENTER -> handleEnter(state, editor, buffer)
        KeyCodes.DOMAIN -> handleDomainOrMultiChar(event.outputText ?: ".com", state, buffer)
        else -> handleCharacterKey(event, state, editor, buffer)
    }

    override fun onCandidateSelected(
        candidate: String,
        state: KeyboardState,
        editor: EditorContext,
        buffer: InputBufferContext,
    ): EngineResult {
        if (candidate.isEmpty()) {
            return EngineResult(actions = emptyList(), nextState = state, candidates = emptyList())
        }
        return EngineResult(
            actions = listOf(InputAction.CommitText("$candidate ")),
            nextState = resetOneShotShift(state),
            candidates = emptyList(),
        )
    }

    override fun onBackspace(
        isMultiTapReplace: Boolean,
        state: KeyboardState,
        editor: EditorContext,
        buffer: InputBufferContext,
    ): EngineResult {
        var nextCandidates = emptyList<String>()
        val actions = if (buffer.composingText.isNotEmpty()) {
            val remaining = buffer.composingText.dropLast(1)
            if (remaining.isNotEmpty()) {
                nextCandidates = suggestFor(remaining, editor)
                listOf(InputAction.SetComposingText(remaining, cursorPosition = 1))
            } else {
                listOf(
                    InputAction.SetComposingText("", cursorPosition = 1),
                    InputAction.FinishComposingText,
                )
            }
        } else {
            listOf(InputAction.SendKeyEvent(LogicalKeyCode.DEL))
        }
        return EngineResult(
            actions = actions,
            nextState = state,
            candidates = nextCandidates,
        )
    }

    private fun handleShift(
        state: KeyboardState,
        editor: EditorContext,
        buffer: InputBufferContext,
    ): EngineResult {
        val nextShift = when (state.shiftState) {
            ShiftState.OFF -> ShiftState.SHIFTED
            ShiftState.SHIFTED,
            ShiftState.CAPS_LOCK,
            -> ShiftState.OFF
        }
        return EngineResult(
            actions = emptyList(),
            nextState = state.copy(shiftState = nextShift),
            candidates = suggestFor(buffer.composingText, editor),
        )
    }

    private fun handleShiftLock(
        state: KeyboardState,
        editor: EditorContext,
        buffer: InputBufferContext,
    ): EngineResult {
        val nextShift = if (state.shiftState == ShiftState.CAPS_LOCK) {
            ShiftState.OFF
        } else {
            ShiftState.CAPS_LOCK
        }
        return EngineResult(
            actions = emptyList(),
            nextState = state.copy(shiftState = nextShift),
            candidates = suggestFor(buffer.composingText, editor),
        )
    }

    private fun handleSymbolsCycle(
        state: KeyboardState,
        buffer: InputBufferContext,
    ): EngineResult {
        val nextLayer = when (state.layer) {
            KeyboardLayer.ALPHABET -> KeyboardLayer.SYMBOLS_MAIN
            KeyboardLayer.SYMBOLS_MAIN -> KeyboardLayer.SYMBOLS_ALT
            KeyboardLayer.SYMBOLS_ALT -> KeyboardLayer.SYMBOLS_NUMPAD
            KeyboardLayer.SYMBOLS_NUMPAD -> KeyboardLayer.SYMBOLS_MAIN
        }
        return EngineResult(
            actions = finishComposingIfActive(buffer),
            nextState = state.copy(layer = nextLayer),
        )
    }

    private fun handleAltSymbolsToggle(
        state: KeyboardState,
        buffer: InputBufferContext,
    ): EngineResult {
        val nextLayer = when (state.layer) {
            KeyboardLayer.SYMBOLS_MAIN -> KeyboardLayer.SYMBOLS_ALT
            KeyboardLayer.SYMBOLS_ALT -> KeyboardLayer.SYMBOLS_MAIN
            KeyboardLayer.SYMBOLS_NUMPAD -> KeyboardLayer.SYMBOLS_MAIN
            KeyboardLayer.ALPHABET -> KeyboardLayer.SYMBOLS_ALT
        }
        return EngineResult(
            actions = finishComposingIfActive(buffer),
            nextState = state.copy(layer = nextLayer),
        )
    }

    private fun handleGlobe(
        state: KeyboardState,
        buffer: InputBufferContext,
    ): EngineResult {
        if (state.layer != KeyboardLayer.ALPHABET) {
            return EngineResult(
                actions = finishComposingIfActive(buffer),
                nextState = state.copy(layer = KeyboardLayer.ALPHABET),
            )
        }
        return EngineResult(
            actions = finishComposingIfActive(buffer) + InputAction.SwitchEngine(targetEngineId = null),
            nextState = state,
        )
    }

    private fun handleDeleteWord(
        state: KeyboardState,
        buffer: InputBufferContext,
    ): EngineResult {
        val actions = if (buffer.hasSelection) {
            listOf(InputAction.SendKeyEvent(LogicalKeyCode.DEL))
        } else if (buffer.composingText.isNotEmpty()) {
            listOf(
                InputAction.SetComposingText("", cursorPosition = 1),
                InputAction.FinishComposingText,
            )
        } else {
            val deleteCount = previousWordLength(buffer.textBeforeCursor)
            if (deleteCount > 0) {
                listOf(InputAction.DeleteSurroundingText(beforeLength = deleteCount, afterLength = 0))
            } else {
                listOf(InputAction.SendKeyEvent(LogicalKeyCode.DEL))
            }
        }
        return EngineResult(
            actions = actions,
            nextState = resetOneShotShift(state),
        )
    }

    private fun sendNavigationKey(
        logicalKey: LogicalKeyCode,
        state: KeyboardState,
        buffer: InputBufferContext,
    ): EngineResult = EngineResult(
        actions = finishComposingIfActive(buffer) + InputAction.SendKeyEvent(logicalKey),
        nextState = state,
    )

    private fun handleSpace(
        state: KeyboardState,
        buffer: InputBufferContext,
    ): EngineResult {
        val nextState = if (state.layer != KeyboardLayer.ALPHABET) {
            state.copy(layer = KeyboardLayer.ALPHABET)
        } else {
            state
        }
        return EngineResult(
            actions = finishComposingIfActive(buffer) + InputAction.CommitText(" "),
            nextState = nextState,
        )
    }

    private fun handleEnter(
        state: KeyboardState,
        editor: EditorContext,
        buffer: InputBufferContext,
    ): EngineResult {
        val enterAction = when (editor.imeAction) {
            ImeAction.ENTER,
            ImeAction.NONE,
            -> InputAction.SendKeyEvent(LogicalKeyCode.ENTER)

            else -> InputAction.PerformEditorAction(editor.imeAction)
        }
        val nextState = if (state.layer != KeyboardLayer.ALPHABET) {
            state.copy(layer = KeyboardLayer.ALPHABET)
        } else {
            state
        }
        return EngineResult(
            actions = finishComposingIfActive(buffer) + enterAction,
            nextState = nextState,
        )
    }

    private fun handleDomainOrMultiChar(
        text: String,
        state: KeyboardState,
        buffer: InputBufferContext,
    ): EngineResult = EngineResult(
        actions = finishComposingIfActive(buffer) + InputAction.CommitText(text),
        nextState = resetOneShotShift(state),
    )

    private fun handleCharacterKey(
        event: EngineKeyEvent,
        state: KeyboardState,
        editor: EditorContext,
        buffer: InputBufferContext,
    ): EngineResult {
        val explicitText = event.outputText
        if (explicitText != null && (explicitText.length > 1 || event.code <= 0)) {
            return handleDomainOrMultiChar(explicitText, state, buffer)
        }
        if (event.code <= 0) {
            return EngineResult(actions = listOf(InputAction.NoOp), nextState = state)
        }

        val effectiveShifted = if (event.isLongPressSelection) {
            event.isShifted
        } else {
            event.isShifted || state.shiftState != ShiftState.OFF
        }
        val rawChar = event.code.toChar()
        val resolvedChar = if (effectiveShifted && rawChar.isLetter()) {
            rawChar.uppercaseChar()
        } else {
            rawChar
        }
        val textToEmit = resolvedChar.toString()

        val shouldCompose = editor.supportsComposing &&
            state.layer == KeyboardLayer.ALPHABET &&
            resolvedChar.isLetter() &&
            !event.isLongPressSelection

        var nextCandidates = emptyList<String>()
        val actions = if (shouldCompose) {
            val nextComposing = buffer.composingText + textToEmit
            nextCandidates = suggestFor(nextComposing, editor)
            listOf(InputAction.SetComposingText(nextComposing, cursorPosition = 1))
        } else {
            finishComposingIfActive(buffer) + InputAction.CommitText(textToEmit)
        }

        return EngineResult(
            actions = actions,
            nextState = resetOneShotShift(state),
            candidates = nextCandidates,
        )
    }

    private fun suggestFor(composing: String, editor: EditorContext): List<String> =
        if (editor.supportsComposing && composing.isNotEmpty()) {
            suggestionProvider.suggest(composing)
        } else {
            emptyList()
        }

    private fun finishComposingIfActive(buffer: InputBufferContext): List<InputAction> =
        if (buffer.composingText.isNotEmpty()) {
            listOf(InputAction.FinishComposingText)
        } else {
            emptyList()
        }

    private fun resetOneShotShift(state: KeyboardState): KeyboardState =
        if (state.shiftState == ShiftState.SHIFTED) {
            state.copy(shiftState = ShiftState.OFF)
        } else {
            state
        }

    private fun previousWordLength(textBeforeCursor: String): Int {
        if (textBeforeCursor.isEmpty()) return 0
        var index = textBeforeCursor.length
        while (index > 0 && textBeforeCursor[index - 1].isWhitespace()) {
            index--
        }
        while (index > 0 && !textBeforeCursor[index - 1].isWhitespace()) {
            index--
        }
        return textBeforeCursor.length - index
    }
}
