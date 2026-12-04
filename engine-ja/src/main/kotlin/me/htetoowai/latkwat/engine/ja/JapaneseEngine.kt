package me.htetoowai.latkwat.engine.ja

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
import me.htetoowai.latkwat.core.ShiftState

/**
 * Pure-Kotlin Desh-style Romaji-first Japanese engine keeping raw underlined Romaji in the editor
 * composing buffer while converting Romaji → Hiragana → Kanji in the background via
 * [KanaCandidateProvider], supporting Space/chip commits without trailing spaces, Hiragana commits
 * on Enter/punctuation/mode switch, Shift uppercase ASCII bypass, and char-by-char Backspace.
 */
class JapaneseEngine(
    private val candidateProvider: KanaCandidateProvider = DefaultKanaCandidateProvider(),
) : InputEngine {
    override val id: String = "ja"
    override val displayName: String = "Japanese"
    override val localeTag: String = "ja_JP"
    override val supportsAutoCaps: Boolean = false
    override val numberBarDigits: List<KeySpec> = JapaneseKeymaps.numberBarDigits

    private val composingBuffer = RomajiComposingBuffer()

    override fun supportedLayouts(): List<KeyboardLayoutVariant> = LAYOUTS

    override fun getLayout(state: KeyboardState, editor: EditorContext): KeyboardLayout =
        when (state.layer) {
            KeyboardLayer.ALPHABET -> JapaneseKeymaps.alphabetLayout(editor)
            KeyboardLayer.SYMBOLS_MAIN -> JapaneseKeymaps.symbolsMainLayout(editor)
            KeyboardLayer.SYMBOLS_ALT -> JapaneseKeymaps.symbolsAltLayout(editor)
            KeyboardLayer.SYMBOLS_NUMPAD -> JapaneseKeymaps.symbolsNumpadLayout()
        }

    override fun onReset(state: KeyboardState, editor: EditorContext): KeyboardState {
        composingBuffer.clear()
        val targetLayer = if (editor.fieldType == FieldType.NUMBER) {
            KeyboardLayer.SYMBOLS_NUMPAD
        } else {
            KeyboardLayer.ALPHABET
        }
        return state.copy(
            activeEngineId = id,
            layer = targetLayer,
            shiftState = ShiftState.OFF,
        )
    }

    override fun onCursorMoved() {
        composingBuffer.clear()
    }

    override fun onKey(
        event: EngineKeyEvent,
        state: KeyboardState,
        editor: EditorContext,
        buffer: InputBufferContext,
    ): EngineResult = when (event.code) {
        KeyCodes.SHIFT -> {
            val commitActions = commitComposingIfActive(buffer)
            val nextShift = when (state.shiftState) {
                ShiftState.OFF -> ShiftState.SHIFTED
                ShiftState.SHIFTED,
                ShiftState.CAPS_LOCK,
                -> ShiftState.OFF
            }
            EngineResult(
                actions = commitActions,
                nextState = state.copy(shiftState = nextShift),
            )
        }

        KeyCodes.SHIFT_LOCK -> {
            val commitActions = commitComposingIfActive(buffer)
            val nextShift = if (state.shiftState == ShiftState.CAPS_LOCK) {
                ShiftState.OFF
            } else {
                ShiftState.CAPS_LOCK
            }
            EngineResult(
                actions = commitActions,
                nextState = state.copy(shiftState = nextShift),
            )
        }

        KeyCodes.SYMBOLS -> {
            val nextLayer = when (state.layer) {
                KeyboardLayer.ALPHABET -> KeyboardLayer.SYMBOLS_MAIN
                KeyboardLayer.SYMBOLS_MAIN -> KeyboardLayer.SYMBOLS_ALT
                KeyboardLayer.SYMBOLS_ALT -> KeyboardLayer.SYMBOLS_NUMPAD
                KeyboardLayer.SYMBOLS_NUMPAD -> KeyboardLayer.SYMBOLS_MAIN
            }
            EngineResult(
                actions = commitComposingIfActive(buffer),
                nextState = state.copy(layer = nextLayer),
            )
        }

        KeyCodes.ALT_SYMBOLS -> {
            val nextLayer = when (state.layer) {
                KeyboardLayer.SYMBOLS_MAIN -> KeyboardLayer.SYMBOLS_ALT
                KeyboardLayer.SYMBOLS_ALT -> KeyboardLayer.SYMBOLS_MAIN
                KeyboardLayer.SYMBOLS_NUMPAD -> KeyboardLayer.SYMBOLS_MAIN
                KeyboardLayer.ALPHABET -> KeyboardLayer.SYMBOLS_ALT
            }
            EngineResult(
                actions = commitComposingIfActive(buffer),
                nextState = state.copy(layer = nextLayer),
            )
        }

        KeyCodes.NUM_BAR_EN,
        KeyCodes.NUM_BAR_MY,
        KeyCodes.NUM_BAR_JA,
        -> {
            val nextVisible = !state.numberBarVisible
            EngineResult(
                actions = listOf(InputAction.ToggleNumberBar(nextVisible)),
                nextState = state.copy(numberBarVisible = nextVisible),
                candidates = currentCandidates(editor),
            )
        }

        KeyCodes.GLOBE -> EngineResult(
            actions = commitComposingIfActive(buffer) + InputAction.SwitchEngine(targetEngineId = null),
            nextState = state,
        )

        KeyCodes.SWITCH_ENGINE -> EngineResult(
            actions = commitComposingIfActive(buffer) +
                InputAction.SwitchEngine(targetEngineId = event.outputText),
            nextState = state,
        )

        KeyCodes.CANCEL -> EngineResult(
            actions = listOf(InputAction.HideKeyboard),
            nextState = state,
            candidates = currentCandidates(editor),
        )

        KeyCodes.SETTINGS -> EngineResult(
            actions = listOf(InputAction.ShowChangeKeyboardDialog),
            nextState = state,
            candidates = currentCandidates(editor),
        )

        KeyCodes.SWITCH_LAYOUT -> EngineResult(
            actions = listOf(InputAction.SwitchLayout),
            nextState = state,
            candidates = currentCandidates(editor),
        )

        KeyCodes.OPEN_SETTINGS -> EngineResult(
            actions = commitComposingIfActive(buffer) + InputAction.OpenSettings,
            nextState = state,
        )

        KeyCodes.HANDWRITING_TOGGLE -> EngineResult(
            actions = commitComposingIfActive(buffer) + InputAction.ToggleHandwriting,
            nextState = state,
        )

        KeyCodes.PASTE -> EngineResult(
            actions = commitComposingIfActive(buffer) + InputAction.PasteClipboard,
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
        KeyCodes.SPACE -> handleSpace(state, editor)
        KeyCodes.ENTER -> handleEnter(state, editor, buffer)
        KeyCodes.DOMAIN -> EngineResult(
            actions = commitComposingIfActive(buffer) +
                InputAction.CommitText(event.outputText ?: ".com"),
            nextState = resetOneShotShift(state),
        )

        else -> handleCharacterKey(event, state, editor, buffer)
    }

    override fun onCandidateSelected(
        candidate: String,
        state: KeyboardState,
        editor: EditorContext,
        buffer: InputBufferContext,
    ): EngineResult {
        composingBuffer.clear()
        if (candidate.isEmpty()) {
            return EngineResult(actions = emptyList(), nextState = state, candidates = emptyList())
        }
        return EngineResult(
            actions = listOf(InputAction.CommitText(candidate)),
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
        if (!composingBuffer.isEmpty()) {
            composingBuffer.backspace()
            return if (!composingBuffer.isEmpty()) {
                EngineResult(
                    actions = listOf(
                        InputAction.SetComposingText(composingBuffer.displayText(), cursorPosition = 1),
                    ),
                    nextState = state,
                    candidates = currentCandidates(editor),
                )
            } else {
                EngineResult(
                    actions = listOf(
                        InputAction.SetComposingText("", cursorPosition = 1),
                        InputAction.FinishComposingText,
                    ),
                    nextState = state,
                    candidates = emptyList(),
                )
            }
        }
        return EngineResult(
            actions = listOf(InputAction.SendKeyEvent(LogicalKeyCode.DEL)),
            nextState = state,
            candidates = emptyList(),
        )
    }

    private fun handleSpace(
        state: KeyboardState,
        editor: EditorContext,
    ): EngineResult {
        if (!composingBuffer.isEmpty()) {
            val candidates = currentCandidates(editor)
            val commitText = candidates.firstOrNull()
                ?: composingBuffer.resolveReading(finalizeTrailingN = true)
            composingBuffer.clear()
            return EngineResult(
                actions = listOf(InputAction.CommitText(commitText)),
                nextState = resetOneShotShift(state),
                candidates = emptyList(),
            )
        }
        val nextState = if (state.layer != KeyboardLayer.ALPHABET) {
            state.copy(layer = KeyboardLayer.ALPHABET)
        } else {
            state
        }
        return EngineResult(
            actions = listOf(InputAction.CommitText(" ")),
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
            actions = commitComposingIfActive(buffer) + enterAction,
            nextState = nextState,
        )
    }

    private fun handleDeleteWord(
        state: KeyboardState,
        buffer: InputBufferContext,
    ): EngineResult {
        val hadInternalComposing = !composingBuffer.isEmpty()
        composingBuffer.clear()
        val actions = if (buffer.hasSelection) {
            listOf(InputAction.SendKeyEvent(LogicalKeyCode.DEL))
        } else if (hadInternalComposing || buffer.composingText.isNotEmpty()) {
            listOf(
                InputAction.SetComposingText("", cursorPosition = 1),
                InputAction.FinishComposingText,
            )
        } else {
            listOf(InputAction.SendKeyEvent(LogicalKeyCode.DEL))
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
        actions = commitComposingIfActive(buffer) + InputAction.SendKeyEvent(logicalKey),
        nextState = state,
    )

    private fun handleCharacterKey(
        event: EngineKeyEvent,
        state: KeyboardState,
        editor: EditorContext,
        buffer: InputBufferContext,
    ): EngineResult {
        val explicitText = event.outputText
        if (explicitText != null && explicitText.length > 1) {
            return EngineResult(
                actions = commitComposingIfActive(buffer) + InputAction.CommitText(explicitText),
                nextState = resetOneShotShift(state),
            )
        }
        if (explicitText.isNullOrEmpty() && event.code <= 0) {
            return EngineResult(actions = listOf(InputAction.NoOp), nextState = state)
        }

        val rawChar = if (!explicitText.isNullOrEmpty()) explicitText[0] else event.code.toChar()
        val effectiveShifted = if (event.isLongPressSelection) {
            event.isShifted
        } else {
            event.isShifted || state.shiftState != ShiftState.OFF
        }
        val isAsciiBypass = (effectiveShifted && rawChar in 'a'..'z') || rawChar in 'A'..'Z'
        if (isAsciiBypass) {
            val upper = rawChar.uppercaseChar().toString()
            return EngineResult(
                actions = commitComposingIfActive(buffer) + InputAction.CommitText(upper),
                nextState = resetOneShotShift(state),
                candidates = emptyList(),
            )
        }

        val canCompose = editor.supportsComposing &&
            editor.fieldType == FieldType.STANDARD &&
            state.layer == KeyboardLayer.ALPHABET &&
            !event.isLongPressSelection
        if (canCompose) {
            val isRomajiChar = rawChar in 'a'..'z' || (rawChar == '\'' && !composingBuffer.isEmpty())
            if (isRomajiChar) {
                composingBuffer.appendChar(rawChar)
                return EngineResult(
                    actions = listOf(
                        InputAction.SetComposingText(composingBuffer.displayText(), cursorPosition = 1),
                    ),
                    nextState = resetOneShotShift(state),
                    candidates = currentCandidates(editor),
                )
            }
            if (rawChar == 'ー') {
                composingBuffer.appendDirectKana("ー")
                return EngineResult(
                    actions = listOf(
                        InputAction.SetComposingText(composingBuffer.displayText(), cursorPosition = 1),
                    ),
                    nextState = resetOneShotShift(state),
                    candidates = currentCandidates(editor),
                )
            }
        }

        // Non-composing fields, punctuation, digits, or symbol-layer characters.
        return EngineResult(
            actions = commitComposingIfActive(buffer) + InputAction.CommitText(rawChar.toString()),
            nextState = resetOneShotShift(state),
            candidates = emptyList(),
        )
    }

    private fun currentCandidates(editor: EditorContext): List<String> {
        if (!editor.supportsComposing || composingBuffer.isEmpty()) return emptyList()
        val reading = composingBuffer.resolveHiraganaForCandidates()
        if (reading.isEmpty()) return emptyList()
        return candidateProvider.candidatesFor(reading)
    }

    private fun commitComposingIfActive(buffer: InputBufferContext): List<InputAction> {
        if (!composingBuffer.isEmpty()) {
            val committed = composingBuffer.resolveReading(finalizeTrailingN = true)
            composingBuffer.clear()
            return listOf(InputAction.CommitText(committed))
        }
        return if (buffer.composingText.isNotEmpty()) {
            listOf(InputAction.FinishComposingText)
        } else {
            emptyList()
        }
    }

    private fun resetOneShotShift(state: KeyboardState): KeyboardState =
        if (state.shiftState == ShiftState.SHIFTED) {
            state.copy(shiftState = ShiftState.OFF)
        } else {
            state
        }

    companion object {
        private val LAYOUTS = listOf(KeyboardLayoutVariant(id = "romaji_qwerty", badgeLabel = "ローマ"))
    }
}
