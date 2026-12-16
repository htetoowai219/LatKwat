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
import me.htetoowai.latkwat.core.KeyboardLayoutVariant
import me.htetoowai.latkwat.core.KeyboardState
import me.htetoowai.latkwat.core.LogicalKeyCode
import me.htetoowai.latkwat.core.NumberBarPolicy
import me.htetoowai.latkwat.core.PrefixTrieSuggestionProvider
import me.htetoowai.latkwat.core.ShiftState
import me.htetoowai.latkwat.core.SmartPunctuation
import me.htetoowai.latkwat.core.SuggestionProvider

/**
 * Pure-Kotlin English QWERTY and symbol engine implementing Shift/Caps Lock,
 * `#12 -> {}_ -> 123` cycling, word-delete, composing prefix suggestions, double-space period,
 * smart punctuation spacing, and non-composing output.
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

    override fun supportedLayouts(): List<KeyboardLayoutVariant> = LAYOUTS

    private var lastSpaceTapTimeMs: Long? = null
    private var candidateTrailingSpacePending: Boolean = false

    override fun getLayout(state: KeyboardState, editor: EditorContext): KeyboardLayout =
        when (state.layer) {
            KeyboardLayer.ALPHABET -> EnglishKeymaps.alphabetLayout(editor)
            KeyboardLayer.SYMBOLS_MAIN -> EnglishKeymaps.symbolsMainLayout(editor)
            KeyboardLayer.SYMBOLS_ALT -> EnglishKeymaps.symbolsAltLayout(editor)
            KeyboardLayer.SYMBOLS_NUMPAD -> EnglishKeymaps.symbolsNumpadLayout()
        }

    override fun onReset(state: KeyboardState, editor: EditorContext): KeyboardState {
        lastSpaceTapTimeMs = null
        candidateTrailingSpacePending = false
        val targetLayer = if (editor.fieldType == FieldType.NUMBER) {
            KeyboardLayer.SYMBOLS_NUMPAD
        } else {
            KeyboardLayer.ALPHABET
        }
        val targetShift = if (
            EnglishAutoCapsPolicy.shouldAutoCapitalize(
                enabled = state.autoCapitalizeEnabled,
                editor = editor,
                textBeforeCursor = null,
            )
        ) {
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

    override fun onCursorMoved() {
        lastSpaceTapTimeMs = null
        candidateTrailingSpacePending = false
    }

    override fun onKey(
        event: EngineKeyEvent,
        state: KeyboardState,
        editor: EditorContext,
        buffer: InputBufferContext,
    ): EngineResult {
        if (event.code != KeyCodes.SPACE) {
            lastSpaceTapTimeMs = null
        }
        if (!SmartPunctuation.preservesTrailingSpace(event.code, state.layer) &&
            event.code <= 0 &&
            event.outputText == null
        ) {
            candidateTrailingSpacePending = false
        }
        val rawResult = when (event.code) {
            KeyCodes.SHIFT -> handleShift(state, editor, buffer)
            KeyCodes.SHIFT_LOCK -> handleShiftLock(state, editor, buffer)
            KeyCodes.SYMBOLS -> handleSymbolsCycle(state, buffer)
            KeyCodes.ALT_SYMBOLS -> handleAltSymbolsToggle(state, buffer)
            KeyCodes.NUM_BAR_EN,
            KeyCodes.NUM_BAR_MY,
            KeyCodes.NUM_BAR_JA,
            -> NumberBarPolicy.applyToggleResult(
                state = state,
                lock = false,
                candidates = suggestFor(buffer.composingText, editor),
            )

            KeyCodes.NUM_BAR_LOCK -> NumberBarPolicy.applyToggleResult(
                state = state,
                lock = true,
                candidates = suggestFor(buffer.composingText, editor),
            )

            KeyCodes.GLOBE -> handleGlobe(buffer, state)
            KeyCodes.SWITCH_ENGINE -> {
                candidateTrailingSpacePending = false
                EngineResult(
                    actions = finishComposingIfActive(buffer) +
                        InputAction.SwitchEngine(targetEngineId = event.outputText),
                    nextState = state,
                )
            }
            KeyCodes.CANCEL -> EngineResult(
                actions = listOf(InputAction.HideKeyboard),
                nextState = state,
                candidates = suggestFor(buffer.composingText, editor),
            )

            KeyCodes.SETTINGS -> EngineResult(
                actions = listOf(InputAction.ShowChangeKeyboardDialog),
                nextState = state,
                candidates = suggestFor(buffer.composingText, editor),
            )

            KeyCodes.SWITCH_LAYOUT -> EngineResult(
                actions = listOf(InputAction.SwitchLayout),
                nextState = state,
                candidates = suggestFor(buffer.composingText, editor),
            )

            KeyCodes.OPEN_SETTINGS -> {
                candidateTrailingSpacePending = false
                EngineResult(
                    actions = finishComposingIfActive(buffer) + InputAction.OpenSettings,
                    nextState = state,
                )
            }

            KeyCodes.HANDWRITING_TOGGLE -> {
                candidateTrailingSpacePending = false
                EngineResult(
                    actions = finishComposingIfActive(buffer) + InputAction.ToggleHandwriting,
                    nextState = state,
                )
            }

            KeyCodes.CLIPBOARD -> {
                candidateTrailingSpacePending = false
                EngineResult(
                    actions = finishComposingIfActive(buffer) + InputAction.ToggleClipboardDrawer,
                    nextState = state,
                )
            }

            KeyCodes.PASTE -> {
                candidateTrailingSpacePending = false
                EngineResult(
                    actions = finishComposingIfActive(buffer) + InputAction.PasteClipboard,
                    nextState = state,
                )
            }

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
            KeyCodes.SPACE -> handleSpace(event, state, editor, buffer)
            KeyCodes.ENTER -> handleEnter(state, editor, buffer)
            KeyCodes.DOMAIN -> {
                candidateTrailingSpacePending = false
                handleDomainOrMultiChar(event.outputText ?: ".com", state, buffer)
            }
            else -> handleCharacterKey(event, state, editor, buffer)
        }
        return NumberBarPolicy.applyAfterKey(rawResult, event)
    }

    override fun onCandidateSelected(
        candidate: String,
        state: KeyboardState,
        editor: EditorContext,
        buffer: InputBufferContext,
    ): EngineResult {
        lastSpaceTapTimeMs = null
        if (candidate.isEmpty()) {
            candidateTrailingSpacePending = false
            return EngineResult(actions = emptyList(), nextState = state, candidates = emptyList())
        }
        candidateTrailingSpacePending = true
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
        lastSpaceTapTimeMs = null
        candidateTrailingSpacePending = false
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
        return NumberBarPolicy.applyAfterKey(
            EngineResult(
                actions = actions,
                nextState = state,
                candidates = nextCandidates,
            ),
            EngineKeyEvent(code = KeyCodes.DELETE),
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
        buffer: InputBufferContext,
        state: KeyboardState,
    ): EngineResult {
        candidateTrailingSpacePending = false
        return EngineResult(
            actions = finishComposingIfActive(buffer) + InputAction.SwitchEngine(targetEngineId = null),
            nextState = state,
        )
    }

    private fun handleDeleteWord(
        state: KeyboardState,
        buffer: InputBufferContext,
    ): EngineResult {
        candidateTrailingSpacePending = false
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
    ): EngineResult {
        candidateTrailingSpacePending = false
        return EngineResult(
            actions = finishComposingIfActive(buffer) + InputAction.SendKeyEvent(logicalKey),
            nextState = state,
        )
    }

    private fun handleSpace(
        event: EngineKeyEvent,
        state: KeyboardState,
        editor: EditorContext,
        buffer: InputBufferContext,
    ): EngineResult {
        candidateTrailingSpacePending = false
        val previousSpaceTime = lastSpaceTapTimeMs
        val withinWindow = previousSpaceTime != null &&
            (event.eventTimeMs - previousSpaceTime) in 0L..DOUBLE_SPACE_PERIOD_TIMEOUT_MS
        val textBefore = buffer.textBeforeCursor
        val canInsertPeriod = state.doubleSpacePeriodEnabled &&
            state.layer == KeyboardLayer.ALPHABET &&
            editor.fieldType == FieldType.STANDARD &&
            buffer.composingText.isEmpty() &&
            !buffer.hasSelection &&
            withinWindow &&
            textBefore.length >= 2 &&
            textBefore[textBefore.length - 1] == ' ' &&
            textBefore[textBefore.length - 2].isLetterOrDigit()

        if (canInsertPeriod) {
            lastSpaceTapTimeMs = null
            val nextShift = if (
                state.shiftState != ShiftState.CAPS_LOCK &&
                EnglishAutoCapsPolicy.shouldAutoCapitalize(
                    enabled = state.autoCapitalizeEnabled,
                    editor = editor.copy(autoCapsMode = false),
                    textBeforeCursor = ". ",
                )
            ) {
                ShiftState.SHIFTED
            } else {
                state.shiftState
            }
            return EngineResult(
                actions = listOf(
                    InputAction.DeleteSurroundingText(beforeLength = 1, afterLength = 0),
                    InputAction.CommitText(". "),
                ),
                nextState = state.copy(shiftState = nextShift),
            )
        }

        lastSpaceTapTimeMs = event.eventTimeMs
        val simulatedTextAfterSpace = buildString {
            append(buffer.textBeforeCursor)
            append(buffer.composingText)
            append(' ')
        }
        val shouldCapAfterSpace = state.shiftState != ShiftState.CAPS_LOCK &&
            EnglishAutoCapsPolicy.shouldAutoCapitalize(
                enabled = state.autoCapitalizeEnabled,
                editor = editor.copy(autoCapsMode = false),
                textBeforeCursor = simulatedTextAfterSpace,
            )
        val nextShift = when {
            state.shiftState == ShiftState.CAPS_LOCK -> ShiftState.CAPS_LOCK
            shouldCapAfterSpace -> ShiftState.SHIFTED
            else -> state.shiftState
        }
        val nextState = if (state.layer != KeyboardLayer.ALPHABET || state.shiftState != nextShift) {
            state.copy(
                layer = KeyboardLayer.ALPHABET,
                shiftState = nextShift,
            )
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
        candidateTrailingSpacePending = false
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
        val hadPendingCandidateSpace = candidateTrailingSpacePending
        candidateTrailingSpacePending = false

        val explicitText = event.outputText
        if (explicitText != null && explicitText.length > 1) {
            return handleDomainOrMultiChar(explicitText, state, buffer)
        }
        if (explicitText == null && event.code <= 0) {
            return EngineResult(actions = listOf(InputAction.NoOp), nextState = state)
        }

        val effectiveShifted = if (event.isLongPressSelection) {
            event.isShifted
        } else {
            event.isShifted || state.shiftState != ShiftState.OFF
        }
        val rawChar = explicitText?.get(0) ?: event.code.toChar()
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
            val stripAction = if (
                SmartPunctuation.isSmartPunctuationText(textToEmit) &&
                SmartPunctuation.shouldStripTrailingSpace(hadPendingCandidateSpace, buffer)
            ) {
                listOf(InputAction.DeleteSurroundingText(beforeLength = 1, afterLength = 0))
            } else {
                emptyList()
            }
            finishComposingIfActive(buffer) + stripAction + InputAction.CommitText(textToEmit)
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

    companion object {
        const val DOUBLE_SPACE_PERIOD_TIMEOUT_MS: Long = 450L
        private val LAYOUTS = listOf(KeyboardLayoutVariant(id = "qwerty", badgeLabel = "ABC"))
    }
}
