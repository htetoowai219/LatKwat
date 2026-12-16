package me.htetoowai.latkwat.engine.my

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
import me.htetoowai.latkwat.core.SuggestionProvider

/**
 * Pure-Kotlin Burmese Unicode [InputEngine] implementing Bagan Style, Thin Bone Gyi,
 * and Standard Unicode ordering, toggleable 700 ms double-tap shortcuts, Smart Backspace,
 * symbol cycling, composing prefix suggestions, and non-composing pipelines.
 */
class BurmeseEngine(
    private val multiTapTracker: MultiTapTracker = MultiTapTracker(),
    private val suggestionProvider: SuggestionProvider = PrefixTrieSuggestionProvider(
        words = BurmeseStarterWords.words,
        ignoreCase = false,
        stripZwsp = true,
    ),
) : InputEngine {

    override val id: String = "my"
    override val displayName: String = "Unicode"
    override val localeTag: String = "my_MM"
    override val supportsAutoCaps: Boolean = false
    override val numberBarDigits: List<KeySpec> = BurmeseKeymaps.numberBarDigits

    override fun supportedLayouts(): List<KeyboardLayoutVariant> = LAYOUTS

    override fun getLayout(state: KeyboardState, editor: EditorContext): KeyboardLayout =
        when (state.layer) {
            KeyboardLayer.ALPHABET -> BurmeseKeymaps.alphabetLayout(editor)
            KeyboardLayer.SYMBOLS_MAIN -> BurmeseKeymaps.symbolsMainLayout(editor)
            KeyboardLayer.SYMBOLS_ALT -> BurmeseKeymaps.symbolsAltLayout(editor)
            KeyboardLayer.SYMBOLS_NUMPAD -> BurmeseKeymaps.symbolsNumpadLayout()
        }

    override fun onReset(state: KeyboardState, editor: EditorContext): KeyboardState {
        multiTapTracker.reset()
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
        multiTapTracker.reset()
    }

    override fun onKey(
        event: EngineKeyEvent,
        state: KeyboardState,
        editor: EditorContext,
        buffer: InputBufferContext,
    ): EngineResult {
        val rawResult = when (event.code) {
        KeyCodes.SHIFT -> {
            multiTapTracker.reset()
            val nextShift = when (state.shiftState) {
                ShiftState.OFF -> ShiftState.SHIFTED
                ShiftState.SHIFTED,
                ShiftState.CAPS_LOCK,
                -> ShiftState.OFF
            }
            EngineResult(
                actions = emptyList(),
                nextState = state.copy(shiftState = nextShift),
                candidates = suggestFor(buffer.composingText, editor),
            )
        }

        KeyCodes.SHIFT_LOCK -> {
            multiTapTracker.reset()
            val nextShift = if (state.shiftState == ShiftState.CAPS_LOCK) {
                ShiftState.OFF
            } else {
                ShiftState.CAPS_LOCK
            }
            EngineResult(
                actions = emptyList(),
                nextState = state.copy(shiftState = nextShift),
                candidates = suggestFor(buffer.composingText, editor),
            )
        }

        KeyCodes.SYMBOLS -> {
            multiTapTracker.reset()
            val nextLayer = when (state.layer) {
                KeyboardLayer.ALPHABET -> KeyboardLayer.SYMBOLS_MAIN
                KeyboardLayer.SYMBOLS_MAIN -> KeyboardLayer.SYMBOLS_ALT
                KeyboardLayer.SYMBOLS_ALT -> KeyboardLayer.SYMBOLS_NUMPAD
                KeyboardLayer.SYMBOLS_NUMPAD -> KeyboardLayer.SYMBOLS_MAIN
            }
            EngineResult(
                actions = finishComposingIfActive(buffer),
                nextState = state.copy(layer = nextLayer),
            )
        }

        KeyCodes.ALT_SYMBOLS -> {
            multiTapTracker.reset()
            val nextLayer = when (state.layer) {
                KeyboardLayer.SYMBOLS_MAIN -> KeyboardLayer.SYMBOLS_ALT
                KeyboardLayer.SYMBOLS_ALT -> KeyboardLayer.SYMBOLS_MAIN
                KeyboardLayer.SYMBOLS_NUMPAD -> KeyboardLayer.SYMBOLS_MAIN
                KeyboardLayer.ALPHABET -> KeyboardLayer.SYMBOLS_ALT
            }
            EngineResult(
                actions = finishComposingIfActive(buffer),
                nextState = state.copy(layer = nextLayer),
            )
        }

        KeyCodes.NUM_BAR_EN,
        KeyCodes.NUM_BAR_MY,
        KeyCodes.NUM_BAR_JA,
        -> {
            multiTapTracker.reset()
            NumberBarPolicy.applyToggleResult(
                state = state,
                lock = false,
                candidates = suggestFor(buffer.composingText, editor),
            )
        }

        KeyCodes.NUM_BAR_LOCK -> {
            multiTapTracker.reset()
            NumberBarPolicy.applyToggleResult(
                state = state,
                lock = true,
                candidates = suggestFor(buffer.composingText, editor),
            )
        }

        KeyCodes.GLOBE -> {
            multiTapTracker.reset()
            EngineResult(
                actions = finishComposingIfActive(buffer) + InputAction.SwitchEngine(targetEngineId = null),
                nextState = state,
            )
        }

        KeyCodes.SWITCH_ENGINE -> {
            multiTapTracker.reset()
            EngineResult(
                actions = finishComposingIfActive(buffer) +
                    InputAction.SwitchEngine(targetEngineId = event.outputText),
                nextState = state,
            )
        }

        KeyCodes.CANCEL -> {
            multiTapTracker.reset()
            EngineResult(
                actions = listOf(InputAction.HideKeyboard),
                nextState = state,
                candidates = suggestFor(buffer.composingText, editor),
            )
        }

        KeyCodes.SETTINGS -> {
            multiTapTracker.reset()
            EngineResult(
                actions = listOf(InputAction.ShowChangeKeyboardDialog),
                nextState = state,
                candidates = suggestFor(buffer.composingText, editor),
            )
        }

        KeyCodes.SWITCH_LAYOUT -> EngineResult(
            actions = listOf(InputAction.SwitchLayout),
            nextState = state,
            candidates = suggestFor(buffer.composingText, editor),
        )

        KeyCodes.OPEN_SETTINGS -> {
            multiTapTracker.reset()
            EngineResult(
                actions = finishComposingIfActive(buffer) + InputAction.OpenSettings,
                nextState = state,
            )
        }

        KeyCodes.HANDWRITING_TOGGLE -> {
            multiTapTracker.reset()
            EngineResult(
                actions = finishComposingIfActive(buffer) + InputAction.ToggleHandwriting,
                nextState = state,
            )
        }

        KeyCodes.CLIPBOARD -> {
            multiTapTracker.reset()
            EngineResult(
                actions = finishComposingIfActive(buffer) + InputAction.ToggleClipboardDrawer,
                nextState = state,
            )
        }

        KeyCodes.PASTE -> {
            multiTapTracker.reset()
            EngineResult(
                actions = finishComposingIfActive(buffer) + InputAction.PasteClipboard,
                nextState = state,
            )
        }

        KeyCodes.DELETE,
        KeyCodes.DELETE_WORD,
        -> onBackspace(
            isMultiTapReplace = false,
            state = state,
            editor = editor,
            buffer = buffer,
        )

        KeyCodes.ESC -> sendNavigationKey(LogicalKeyCode.ESCAPE, state, buffer)
        KeyCodes.TAB -> sendNavigationKey(LogicalKeyCode.TAB, state, buffer)
        KeyCodes.ARROW_LEFT -> sendNavigationKey(LogicalKeyCode.DPAD_LEFT, state, buffer)
        KeyCodes.ARROW_RIGHT -> sendNavigationKey(LogicalKeyCode.DPAD_RIGHT, state, buffer)
        KeyCodes.ARROW_UP -> sendNavigationKey(LogicalKeyCode.DPAD_UP, state, buffer)
        KeyCodes.ARROW_DOWN -> sendNavigationKey(LogicalKeyCode.DPAD_DOWN, state, buffer)
        KeyCodes.SPACE -> handleSpace(state, buffer)
        KeyCodes.ENTER -> handleEnter(state, editor, buffer)
        KeyCodes.DOMAIN -> handleMultiCharCommit(event.outputText ?: ".com", state, buffer)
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
        multiTapTracker.reset()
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
        multiTapTracker.reset()
        if (buffer.hasSelection) {
            return NumberBarPolicy.applyAfterKey(
                EngineResult(
                    actions = listOf(InputAction.SendKeyEvent(LogicalKeyCode.DEL)),
                    nextState = state,
                ),
                EngineKeyEvent(code = KeyCodes.DELETE),
            )
        }

        var nextCandidates = emptyList<String>()
        val actions = if (editor.supportsComposing && buffer.composingText.isNotEmpty()) {
            val edit = if (state.burmeseTypingStyle.swapThaway) {
                BurmeseReorderingEngine.computeSmartBackspaceEdit(
                    tail = buffer.composingText,
                    style = state.burmeseTypingStyle,
                )
            } else {
                BufferEdit(deleteBefore = 1, insertText = "")
            }
            val remaining = BurmeseReorderingEngine.applyEdit(buffer.composingText, edit)
            if (remaining.isNotEmpty()) {
                nextCandidates = suggestFor(remaining, editor)
                listOf(InputAction.SetComposingText(remaining, cursorPosition = 1))
            } else {
                listOf(
                    InputAction.SetComposingText("", cursorPosition = 1),
                    InputAction.FinishComposingText,
                )
            }
        } else if (!editor.supportsComposing &&
            isMultiTapReplace &&
            state.burmeseTypingStyle.swapThaway &&
            buffer.textBeforeCursor.isNotEmpty()
        ) {
            val edit = BurmeseReorderingEngine.computeSmartBackspaceEdit(
                tail = buffer.textBeforeCursor,
                style = state.burmeseTypingStyle,
            )
            editToNonComposingActions(edit).ifEmpty {
                listOf(InputAction.SendKeyEvent(LogicalKeyCode.DEL))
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

    private fun handleCharacterKey(
        event: EngineKeyEvent,
        state: KeyboardState,
        editor: EditorContext,
        buffer: InputBufferContext,
    ): EngineResult {
        val explicitText = event.outputText
        if (explicitText != null && (explicitText.length > 1 || event.code <= 0)) {
            return handleMultiCharCommit(explicitText, state, buffer)
        }
        if (event.code <= 0) {
            multiTapTracker.reset()
            return EngineResult(actions = listOf(InputAction.NoOp), nextState = state)
        }

        val style = state.burmeseTypingStyle
        val inAlphabet = state.layer == KeyboardLayer.ALPHABET
        val dtCode = event.doubleTapCode
        val canCheckDoubleTap = state.doubleTapEnabled &&
            inAlphabet &&
            !event.isShifted &&
            !event.isLongPressSelection &&
            dtCode != null

        if (canCheckDoubleTap && multiTapTracker.isDoubleTap(event.code, event.eventTimeMs)) {
            multiTapTracker.reset()
            return handleDoubleTapReplace(
                doubleTapCode = dtCode!!,
                state = state,
                editor = editor,
                buffer = buffer,
            )
        }

        if (state.doubleTapEnabled && inAlphabet && !event.isShifted && !event.isLongPressSelection && dtCode != null) {
            multiTapTracker.recordTap(event.code, event.eventTimeMs)
        } else {
            multiTapTracker.reset()
        }

        var nextCandidates = emptyList<String>()
        val actions = if (inAlphabet && isComposingBurmeseCode(event.code)) {
            if (editor.supportsComposing) {
                if (buffer.composingText.isNotEmpty()) {
                    val edit = BurmeseReorderingEngine.computeInsertEdit(buffer.composingText, event.code, style)
                    val updated = BurmeseReorderingEngine.applyEdit(buffer.composingText, edit)
                    nextCandidates = suggestFor(updated, editor)
                    listOf(InputAction.SetComposingText(updated, cursorPosition = 1))
                } else {
                    val edit = BurmeseReorderingEngine.computeInsertEdit(buffer.textBeforeCursor, event.code, style)
                    nextCandidates = suggestFor(edit.insertText, editor)
                    buildList<InputAction> {
                        if (edit.deleteBefore > 0) {
                            add(InputAction.DeleteSurroundingText(beforeLength = edit.deleteBefore, afterLength = 0))
                        }
                        add(InputAction.SetComposingText(edit.insertText, cursorPosition = 1))
                    }
                }
            } else {
                val edit = BurmeseReorderingEngine.computeInsertEdit(buffer.textBeforeCursor, event.code, style)
                editToNonComposingActions(edit)
            }
        } else {
            val textToCommit = if (event.outputText != null && !isComposingBurmeseCode(event.code)) {
                event.outputText!!
            } else {
                event.code.toChar().toString()
            }
            finishComposingIfActive(buffer) + InputAction.CommitText(textToCommit)
        }

        return EngineResult(
            actions = actions,
            nextState = resetOneShotShift(state),
            candidates = nextCandidates,
        )
    }

    private fun handleDoubleTapReplace(
        doubleTapCode: Int,
        state: KeyboardState,
        editor: EditorContext,
        buffer: InputBufferContext,
    ): EngineResult {
        val style = state.burmeseTypingStyle
        var nextCandidates = emptyList<String>()
        val actions = if (editor.supportsComposing && buffer.composingText.isNotEmpty()) {
            val bsEdit = BurmeseReorderingEngine.computeSmartBackspaceEdit(buffer.composingText, style)
            val afterBs = BurmeseReorderingEngine.applyEdit(buffer.composingText, bsEdit)
            if (isComposingBurmeseCode(doubleTapCode)) {
                val insertEdit = BurmeseReorderingEngine.computeInsertEdit(afterBs, doubleTapCode, style)
                val finalComposing = BurmeseReorderingEngine.applyEdit(afterBs, insertEdit)
                nextCandidates = suggestFor(finalComposing, editor)
                listOf(InputAction.SetComposingText(finalComposing, cursorPosition = 1))
            } else {
                buildList<InputAction> {
                    if (afterBs.isNotEmpty()) {
                        add(InputAction.SetComposingText(afterBs, cursorPosition = 1))
                        add(InputAction.FinishComposingText)
                    } else {
                        add(InputAction.SetComposingText("", cursorPosition = 1))
                        add(InputAction.FinishComposingText)
                    }
                    add(InputAction.CommitText(doubleTapCode.toChar().toString()))
                }
            }
        } else {
            val edit = BurmeseReorderingEngine.computeAtomicDoubleTapEdit(
                tail = buffer.textBeforeCursor,
                doubleTapCode = doubleTapCode,
                style = style,
            )
            editToNonComposingActions(edit)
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

    private fun editToNonComposingActions(edit: BufferEdit): List<InputAction> = buildList {
        if (edit.deleteBefore > 0) {
            add(InputAction.DeleteSurroundingText(beforeLength = edit.deleteBefore, afterLength = 0))
        }
        if (edit.insertText.isNotEmpty()) {
            add(InputAction.CommitText(edit.insertText))
        }
    }

    private fun sendNavigationKey(
        logicalKey: LogicalKeyCode,
        state: KeyboardState,
        buffer: InputBufferContext,
    ): EngineResult {
        multiTapTracker.reset()
        return EngineResult(
            actions = finishComposingIfActive(buffer) + InputAction.SendKeyEvent(logicalKey),
            nextState = state,
        )
    }

    private fun handleSpace(
        state: KeyboardState,
        buffer: InputBufferContext,
    ): EngineResult {
        multiTapTracker.reset()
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
        multiTapTracker.reset()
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

    private fun handleMultiCharCommit(
        text: String,
        state: KeyboardState,
        buffer: InputBufferContext,
    ): EngineResult {
        multiTapTracker.reset()
        return EngineResult(
            actions = finishComposingIfActive(buffer) + InputAction.CommitText(text),
            nextState = resetOneShotShift(state),
        )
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

    private fun isComposingBurmeseCode(code: Int): Boolean =
        code in 0x1000..0x103F ||
            code in 0x104C..0x104F ||
            code == KeyCodes.MACRO_TTA_TTHA ||
            code == KeyCodes.MACRO_NNA_DDA ||
            code == KeyCodes.MACRO_LAKAUNG

    private companion object {
        val LAYOUTS = listOf(KeyboardLayoutVariant(id = "unicode", badgeLabel = "မြန်"))
    }
}
