package me.htetoowai.latkwat.engine.ko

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
import me.htetoowai.latkwat.core.ShiftState

/**
 * Pure-Kotlin Korean `2-Bulsik` [InputEngine] driving [Hangul2BulsikAutomaton] with
 * single-shot Shift (`OFF <-> SHIFTED`), composing & non-composing editor pipelines,
 * Goblin Fire splitting, decomposing preedit Backspace, and [NumberBarPolicy] integration.
 */
class KoreanEngine : InputEngine {
    override val id: String = "ko"
    override val displayName: String = "Korean"
    override val localeTag: String = "ko_KR"
    override val supportsAutoCaps: Boolean = false
    override val numberBarDigits: List<KeySpec> = KoreanKeymaps.numberBarDigits

    private val automaton = Hangul2BulsikAutomaton()
    private var lastNonComposingLength: Int = 0

    override fun supportedLayouts(): List<KeyboardLayoutVariant> = LAYOUTS

    override fun getLayout(state: KeyboardState, editor: EditorContext): KeyboardLayout =
        when (state.layer) {
            KeyboardLayer.ALPHABET -> KoreanKeymaps.alphabetLayout(editor)
            KeyboardLayer.SYMBOLS_MAIN -> KoreanKeymaps.symbolsMainLayout(editor)
            KeyboardLayer.SYMBOLS_ALT -> KoreanKeymaps.symbolsAltLayout(editor)
            KeyboardLayer.SYMBOLS_NUMPAD -> KoreanKeymaps.symbolsNumpadLayout()
        }

    override fun onReset(state: KeyboardState, editor: EditorContext): KeyboardState {
        automaton.reset()
        lastNonComposingLength = 0
        val targetLayer = if (editor.fieldType == FieldType.NUMBER) {
            KeyboardLayer.SYMBOLS_NUMPAD
        } else {
            KeyboardLayer.ALPHABET
        }
        return state.copy(
            activeEngineId = id,
            layer = targetLayer,
            shiftState = ShiftState.OFF,
            isComposing = false,
        )
    }

    override fun onCursorMoved() {
        automaton.reset()
        lastNonComposingLength = 0
    }

    override fun onKey(
        event: EngineKeyEvent,
        state: KeyboardState,
        editor: EditorContext,
        buffer: InputBufferContext,
    ): EngineResult {
        val rawResult = when (event.code) {
            KeyCodes.SHIFT,
            KeyCodes.SHIFT_LOCK,
            -> {
                val nextShift = if (state.shiftState == ShiftState.OFF) {
                    ShiftState.SHIFTED
                } else {
                    ShiftState.OFF
                }
                EngineResult(
                    actions = emptyList(),
                    nextState = state.copy(shiftState = nextShift).withComposingState(),
                )
            }

            KeyCodes.SYMBOLS -> toggleMainSymbols(state, editor)
            KeyCodes.ALT_SYMBOLS -> toggleAltSymbols(state, editor)

            KeyCodes.NUM_BAR_KO -> NumberBarPolicy.applyToggleResult(
                state = state,
                lock = false,
                candidates = emptyList(),
            )

            KeyCodes.NUM_BAR_LOCK -> NumberBarPolicy.applyToggleResult(
                state = state,
                lock = true,
                candidates = emptyList(),
            )

            KeyCodes.GLOBE -> EngineResult(
                actions = flushComposingActions(editor) + InputAction.SwitchEngine(targetEngineId = null),
                nextState = state.withComposingState(),
            )

            KeyCodes.SWITCH_ENGINE -> {
                val targetId = event.outputText
                if (targetId == id) {
                    EngineResult(
                        actions = listOf(InputAction.NoOp),
                        nextState = state.withComposingState(),
                    )
                } else {
                    EngineResult(
                        actions = flushComposingActions(editor) + InputAction.SwitchEngine(targetEngineId = targetId),
                        nextState = state.withComposingState(),
                    )
                }
            }

            KeyCodes.CANCEL -> EngineResult(
                actions = listOf(InputAction.HideKeyboard),
                nextState = state.withComposingState(),
            )

            KeyCodes.SETTINGS -> EngineResult(
                actions = listOf(InputAction.ShowChangeKeyboardDialog),
                nextState = state.withComposingState(),
            )

            KeyCodes.SWITCH_LAYOUT -> EngineResult(
                actions = listOf(InputAction.NoOp),
                nextState = state.withComposingState(),
            )

            KeyCodes.OPEN_SETTINGS -> EngineResult(
                actions = flushComposingActions(editor) + InputAction.OpenSettings,
                nextState = state.withComposingState(),
            )

            KeyCodes.HANDWRITING_TOGGLE -> EngineResult(
                actions = flushComposingActions(editor) + InputAction.ToggleHandwriting,
                nextState = state.withComposingState(),
            )

            KeyCodes.CLIPBOARD -> EngineResult(
                actions = flushComposingActions(editor) + InputAction.ToggleClipboardDrawer,
                nextState = state.withComposingState(),
            )

            KeyCodes.PASTE -> EngineResult(
                actions = flushComposingActions(editor) + InputAction.PasteClipboard,
                nextState = state.withComposingState(),
            )

            KeyCodes.DELETE -> onBackspace(
                isMultiTapReplace = false,
                state = state,
                editor = editor,
                buffer = buffer,
            )

            KeyCodes.DELETE_WORD -> handleDeleteWord(state, editor, buffer)
            KeyCodes.ESC -> sendNavigationKey(LogicalKeyCode.ESCAPE, state, editor)
            KeyCodes.TAB -> sendNavigationKey(LogicalKeyCode.TAB, state, editor)
            KeyCodes.ARROW_LEFT -> sendNavigationKey(LogicalKeyCode.DPAD_LEFT, state, editor)
            KeyCodes.ARROW_RIGHT -> sendNavigationKey(LogicalKeyCode.DPAD_RIGHT, state, editor)
            KeyCodes.ARROW_UP -> sendNavigationKey(LogicalKeyCode.DPAD_UP, state, editor)
            KeyCodes.ARROW_DOWN -> sendNavigationKey(LogicalKeyCode.DPAD_DOWN, state, editor)
            KeyCodes.SPACE -> handleSpace(state, editor)
            KeyCodes.ENTER -> handleEnter(state, editor)
            KeyCodes.DOMAIN -> EngineResult(
                actions = flushComposingActions(editor) +
                    InputAction.CommitText(event.outputText ?: ".com"),
                nextState = resetOneShotShift(state).withComposingState(),
            )

            else -> handleCharacterKey(event, state, editor)
        }
        return NumberBarPolicy.applyAfterKey(rawResult, event)
    }

    override fun onCandidateSelected(
        candidate: String,
        state: KeyboardState,
        editor: EditorContext,
        buffer: InputBufferContext,
    ): EngineResult {
        val actions = flushComposingActions(editor) + if (candidate.isNotEmpty()) {
            listOf(InputAction.CommitText(candidate))
        } else {
            emptyList()
        }
        return EngineResult(
            actions = actions,
            nextState = resetOneShotShift(state).withComposingState(),
        )
    }

    override fun onBackspace(
        isMultiTapReplace: Boolean,
        state: KeyboardState,
        editor: EditorContext,
        buffer: InputBufferContext,
    ): EngineResult {
        val rawResult = if (buffer.hasSelection) {
            automaton.reset()
            lastNonComposingLength = 0
            EngineResult(
                actions = listOf(InputAction.SendKeyEvent(LogicalKeyCode.DEL)),
                nextState = resetOneShotShift(state).withComposingState(),
            )
        } else if (automaton.isComposing()) {
            val prevRawLen = lastNonComposingLength
            val outcome = automaton.backspace()
            val actions = if (editor.supportsComposing) {
                if (outcome.composingText.isNotEmpty()) {
                    listOf(InputAction.SetComposingText(outcome.composingText, cursorPosition = 1))
                } else {
                    listOf(
                        InputAction.SetComposingText("", cursorPosition = 1),
                        InputAction.FinishComposingText,
                    )
                }
            } else {
                buildList {
                    if (prevRawLen > 0) {
                        add(InputAction.DeleteSurroundingText(beforeLength = prevRawLen, afterLength = 0))
                    }
                    if (outcome.composingText.isNotEmpty()) {
                        add(InputAction.CommitText(outcome.composingText))
                    }
                }
            }
            lastNonComposingLength = if (editor.supportsComposing) 0 else outcome.composingText.length
            EngineResult(
                actions = actions,
                nextState = resetOneShotShift(state).withComposingState(),
            )
        } else {
            lastNonComposingLength = 0
            EngineResult(
                actions = listOf(InputAction.SendKeyEvent(LogicalKeyCode.DEL)),
                nextState = resetOneShotShift(state).withComposingState(),
            )
        }
        return NumberBarPolicy.applyAfterKey(rawResult, EngineKeyEvent(code = KeyCodes.DELETE))
    }

    private fun toggleMainSymbols(
        state: KeyboardState,
        editor: EditorContext,
    ): EngineResult {
        val nextLayer = when (state.layer) {
            KeyboardLayer.ALPHABET -> KeyboardLayer.SYMBOLS_MAIN
            KeyboardLayer.SYMBOLS_MAIN -> KeyboardLayer.SYMBOLS_ALT
            KeyboardLayer.SYMBOLS_ALT -> KeyboardLayer.SYMBOLS_NUMPAD
            KeyboardLayer.SYMBOLS_NUMPAD -> KeyboardLayer.SYMBOLS_MAIN
        }
        return EngineResult(
            actions = flushComposingActions(editor),
            nextState = state.copy(layer = nextLayer, shiftState = ShiftState.OFF).withComposingState(),
        )
    }

    private fun toggleAltSymbols(
        state: KeyboardState,
        editor: EditorContext,
    ): EngineResult {
        val nextLayer = when (state.layer) {
            KeyboardLayer.SYMBOLS_MAIN -> KeyboardLayer.SYMBOLS_ALT
            KeyboardLayer.SYMBOLS_ALT -> KeyboardLayer.SYMBOLS_MAIN
            KeyboardLayer.SYMBOLS_NUMPAD -> KeyboardLayer.SYMBOLS_MAIN
            KeyboardLayer.ALPHABET -> KeyboardLayer.SYMBOLS_ALT
        }
        return EngineResult(
            actions = flushComposingActions(editor),
            nextState = state.copy(layer = nextLayer, shiftState = ShiftState.OFF).withComposingState(),
        )
    }

    private fun handleDeleteWord(
        state: KeyboardState,
        editor: EditorContext,
        buffer: InputBufferContext,
    ): EngineResult {
        val actions = if (buffer.hasSelection) {
            automaton.reset()
            lastNonComposingLength = 0
            listOf(InputAction.SendKeyEvent(LogicalKeyCode.DEL))
        } else if (automaton.isComposing()) {
            val prevRawLen = lastNonComposingLength
            automaton.reset()
            lastNonComposingLength = 0
            if (editor.supportsComposing) {
                listOf(
                    InputAction.SetComposingText("", cursorPosition = 1),
                    InputAction.FinishComposingText,
                )
            } else if (prevRawLen > 0) {
                listOf(InputAction.DeleteSurroundingText(beforeLength = prevRawLen, afterLength = 0))
            } else {
                listOf(InputAction.SendKeyEvent(LogicalKeyCode.DEL))
            }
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
            nextState = resetOneShotShift(state).withComposingState(),
        )
    }

    private fun sendNavigationKey(
        logicalKey: LogicalKeyCode,
        state: KeyboardState,
        editor: EditorContext,
    ): EngineResult = EngineResult(
        actions = flushComposingActions(editor) + InputAction.SendKeyEvent(logicalKey),
        nextState = resetOneShotShift(state).withComposingState(),
    )

    private fun handleSpace(
        state: KeyboardState,
        editor: EditorContext,
    ): EngineResult {
        val flushActions = flushComposingActions(editor)
        val nextLayer = if (state.layer != KeyboardLayer.ALPHABET) {
            KeyboardLayer.ALPHABET
        } else {
            state.layer
        }
        return EngineResult(
            actions = flushActions + InputAction.CommitText(" "),
            nextState = resetOneShotShift(state.copy(layer = nextLayer)).withComposingState(),
        )
    }

    private fun handleEnter(
        state: KeyboardState,
        editor: EditorContext,
    ): EngineResult {
        val flushActions = flushComposingActions(editor)
        val enterAction = when (editor.imeAction) {
            ImeAction.ENTER,
            ImeAction.NONE,
            -> InputAction.SendKeyEvent(LogicalKeyCode.ENTER)

            else -> InputAction.PerformEditorAction(editor.imeAction)
        }
        val nextLayer = if (state.layer != KeyboardLayer.ALPHABET) {
            KeyboardLayer.ALPHABET
        } else {
            state.layer
        }
        return EngineResult(
            actions = flushActions + enterAction,
            nextState = resetOneShotShift(state.copy(layer = nextLayer)).withComposingState(),
        )
    }

    private fun handleCharacterKey(
        event: EngineKeyEvent,
        state: KeyboardState,
        editor: EditorContext,
    ): EngineResult {
        val explicitText = event.outputText
        if (explicitText != null && explicitText.length > 1) {
            return EngineResult(
                actions = flushComposingActions(editor) + InputAction.CommitText(explicitText),
                nextState = resetOneShotShift(state).withComposingState(),
            )
        }
        if (explicitText == null && event.code <= 0) {
            return EngineResult(actions = listOf(InputAction.NoOp), nextState = state.withComposingState())
        }

        val effectiveShifted = if (event.isLongPressSelection) {
            event.isShifted
        } else {
            event.isShifted || state.shiftState != ShiftState.OFF
        }
        val rawChar = explicitText?.getOrNull(0) ?: event.code.toChar()
        val resolvedChar = if (effectiveShifted && !event.isLongPressSelection) {
            KoreanKeymaps.shiftedJamo(rawChar) ?: rawChar
        } else {
            rawChar
        }

        val isHangulJamo =
            HangulJamoTables.isConsonant(resolvedChar) || HangulJamoTables.isVowel(resolvedChar)

        if (!isHangulJamo) {
            return EngineResult(
                actions = flushComposingActions(editor) + InputAction.CommitText(resolvedChar.toString()),
                nextState = resetOneShotShift(state).withComposingState(),
            )
        }

        val prevRawLen = lastNonComposingLength
        val outcome = automaton.processJamo(resolvedChar)
        val actions = if (editor.supportsComposing) {
            buildList {
                if (outcome.committedText.isNotEmpty()) {
                    add(InputAction.CommitText(outcome.committedText))
                }
                if (outcome.composingText.isNotEmpty()) {
                    add(InputAction.SetComposingText(outcome.composingText, cursorPosition = 1))
                }
            }
        } else {
            val combined = outcome.committedText + outcome.composingText
            buildList {
                if (prevRawLen > 0) {
                    add(InputAction.DeleteSurroundingText(beforeLength = prevRawLen, afterLength = 0))
                }
                if (combined.isNotEmpty()) {
                    add(InputAction.CommitText(combined))
                }
            }
        }
        lastNonComposingLength = if (editor.supportsComposing) 0 else outcome.composingText.length
        return EngineResult(
            actions = actions,
            nextState = resetOneShotShift(state).withComposingState(),
            candidates = emptyList(),
        )
    }

    private fun flushComposingActions(editor: EditorContext): List<InputAction> {
        val flushed = automaton.flush()
        lastNonComposingLength = 0
        return if (editor.supportsComposing && flushed.isNotEmpty()) {
            listOf(InputAction.CommitText(flushed))
        } else {
            emptyList()
        }
    }

    private fun resetOneShotShift(state: KeyboardState): KeyboardState =
        if (state.shiftState != ShiftState.OFF) {
            state.copy(shiftState = ShiftState.OFF)
        } else {
            state
        }

    private fun KeyboardState.withComposingState(): KeyboardState =
        copy(isComposing = automaton.isComposing())

    private fun previousWordLength(textBeforeCursor: String): Int {
        if (textBeforeCursor.isEmpty()) return 0
        var idx = textBeforeCursor.length
        while (idx > 0 && textBeforeCursor[idx - 1].isWhitespace()) {
            idx--
        }
        while (idx > 0 && !textBeforeCursor[idx - 1].isWhitespace()) {
            idx--
        }
        return textBeforeCursor.length - idx
    }

    companion object {
        private val LAYOUTS: List<KeyboardLayoutVariant> = listOf(
            KeyboardLayoutVariant(
                id = "2bulsik",
                badgeLabel = "2벌",
            ),
        )
    }
}
