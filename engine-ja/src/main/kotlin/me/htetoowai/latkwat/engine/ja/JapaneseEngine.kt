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
import me.htetoowai.latkwat.core.NumberBarPolicy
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
    private var pendingUndo: UndoSnapshot? = null

    override fun supportedLayouts(): List<KeyboardLayoutVariant> = LAYOUTS

    override fun getLayout(state: KeyboardState, editor: EditorContext): KeyboardLayout =
        when (state.layer) {
            KeyboardLayer.ALPHABET -> JapaneseKeymaps.alphabetLayout(editor, state)
            KeyboardLayer.SYMBOLS_MAIN -> JapaneseKeymaps.symbolsMainLayout(editor)
            KeyboardLayer.SYMBOLS_ALT -> JapaneseKeymaps.symbolsAltLayout(editor)
            KeyboardLayer.SYMBOLS_NUMPAD -> JapaneseKeymaps.symbolsNumpadLayout()
        }

    override fun onReset(state: KeyboardState, editor: EditorContext): KeyboardState {
        composingBuffer.clear()
        pendingUndo = null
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
        composingBuffer.clear()
        pendingUndo = null
    }

    override fun onKey(
        event: EngineKeyEvent,
        state: KeyboardState,
        editor: EditorContext,
        buffer: InputBufferContext,
    ): EngineResult {
        val rawResult = when (event.code) {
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
                nextState = state.copy(shiftState = nextShift).withComposingState(),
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
                nextState = state.copy(shiftState = nextShift).withComposingState(),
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
                nextState = state.copy(layer = nextLayer).withComposingState(),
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
                nextState = state.copy(layer = nextLayer).withComposingState(),
            )
        }

        KeyCodes.NUM_BAR_EN,
        KeyCodes.NUM_BAR_MY,
        KeyCodes.NUM_BAR_JA,
        -> NumberBarPolicy.applyToggleResult(
            state = state,
            lock = false,
            candidates = currentCandidates(editor),
        )

        KeyCodes.NUM_BAR_LOCK -> NumberBarPolicy.applyToggleResult(
            state = state,
            lock = true,
            candidates = currentCandidates(editor),
        )

        KeyCodes.GLOBE -> EngineResult(
            actions = commitComposingIfActive(buffer) + InputAction.SwitchEngine(targetEngineId = null),
            nextState = state.withComposingState(),
        )

        KeyCodes.SWITCH_ENGINE -> EngineResult(
            actions = commitComposingIfActive(buffer) +
                InputAction.SwitchEngine(targetEngineId = event.outputText),
            nextState = state.withComposingState(),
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

        KeyCodes.SWITCH_LAYOUT -> {
            pendingUndo = null
            EngineResult(
                actions = commitComposingIfActive(buffer) + InputAction.SwitchLayout,
                nextState = state.withComposingState(),
                candidates = emptyList(),
            )
        }

        KeyCodes.UNDO -> handleUndo(state, editor, buffer)
        KeyCodes.KANA_MODIFIER -> handleKanaModifier(state, editor)

        KeyCodes.OPEN_SETTINGS -> EngineResult(
            actions = commitComposingIfActive(buffer) + InputAction.OpenSettings,
            nextState = state.withComposingState(),
        )

        KeyCodes.HANDWRITING_TOGGLE -> EngineResult(
            actions = commitComposingIfActive(buffer) + InputAction.ToggleHandwriting,
            nextState = state.withComposingState(),
        )

        KeyCodes.CLIPBOARD -> EngineResult(
            actions = commitComposingIfActive(buffer) + InputAction.ToggleClipboardDrawer,
            nextState = state.withComposingState(),
        )

        KeyCodes.PASTE -> EngineResult(
            actions = commitComposingIfActive(buffer) + InputAction.PasteClipboard,
            nextState = state.withComposingState(),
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
        KeyCodes.ARROW_LEFT -> handleCursorArrow(isLeft = true, state = state, editor = editor, buffer = buffer)
        KeyCodes.ARROW_RIGHT -> handleCursorArrow(isLeft = false, state = state, editor = editor, buffer = buffer)
        KeyCodes.ARROW_UP -> sendNavigationKey(LogicalKeyCode.DPAD_UP, state, buffer)
        KeyCodes.ARROW_DOWN -> sendNavigationKey(LogicalKeyCode.DPAD_DOWN, state, buffer)
        KeyCodes.SPACE -> handleSpace(state, editor)
        KeyCodes.ENTER -> handleEnter(state, editor, buffer)
        KeyCodes.DOMAIN -> {
            pendingUndo = null
            EngineResult(
                actions = commitComposingIfActive(buffer) +
                    InputAction.CommitText(event.outputText ?: ".com"),
                nextState = resetOneShotShift(state).withComposingState(),
            )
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
        pendingUndo = if (candidate.isNotEmpty() && !composingBuffer.isEmpty()) {
            UndoSnapshot(
                preeditText = composingBuffer.displayText(),
                cursorIndex = composingBuffer.cursorIndex(),
                committedText = candidate,
            )
        } else {
            null
        }
        composingBuffer.clear()
        if (candidate.isEmpty()) {
            return EngineResult(
                actions = emptyList(),
                nextState = state.withComposingState(),
                candidates = emptyList(),
            )
        }
        return EngineResult(
            actions = listOf(InputAction.CommitText(candidate)),
            nextState = resetOneShotShift(state).withComposingState(),
            candidates = emptyList(),
        )
    }

    override fun onBackspace(
        isMultiTapReplace: Boolean,
        state: KeyboardState,
        editor: EditorContext,
        buffer: InputBufferContext,
    ): EngineResult {
        val rawResult = if (!composingBuffer.isEmpty()) {
            pendingUndo = null
            if (!composingBuffer.backspace()) {
                EngineResult(
                    actions = listOf(InputAction.NoOp),
                    nextState = state.withComposingState(),
                    candidates = currentCandidates(editor),
                )
            } else if (!composingBuffer.isEmpty()) {
                composingEngineResult(state, editor)
            } else {
                EngineResult(
                    actions = listOf(
                        InputAction.SetComposingText("", cursorPosition = 1),
                        InputAction.FinishComposingText,
                    ),
                    nextState = state.withComposingState(),
                    candidates = emptyList(),
                )
            }
        } else {
            pendingUndo = null
            EngineResult(
                actions = listOf(InputAction.SendKeyEvent(LogicalKeyCode.DEL)),
                nextState = state.withComposingState(),
                candidates = emptyList(),
            )
        }
        return NumberBarPolicy.applyAfterKey(rawResult, EngineKeyEvent(code = KeyCodes.DELETE))
    }

    private fun handleSpace(
        state: KeyboardState,
        editor: EditorContext,
    ): EngineResult {
        if (!composingBuffer.isEmpty()) {
            val candidates = currentCandidates(editor)
            val commitText = candidates.firstOrNull()
                ?: composingBuffer.resolveReading(finalizeTrailingN = true)
            pendingUndo = UndoSnapshot(
                preeditText = composingBuffer.displayText(),
                cursorIndex = composingBuffer.cursorIndex(),
                committedText = commitText,
            )
            composingBuffer.clear()
            return EngineResult(
                actions = listOf(InputAction.CommitText(commitText)),
                nextState = resetOneShotShift(state).withComposingState(),
                candidates = emptyList(),
            )
        }
        pendingUndo = null
        val nextState = if (state.layer != KeyboardLayer.ALPHABET) {
            state.copy(layer = KeyboardLayer.ALPHABET)
        } else {
            state
        }
        return EngineResult(
            actions = listOf(InputAction.CommitText(" ")),
            nextState = nextState.withComposingState(),
        )
    }

    private fun handleEnter(
        state: KeyboardState,
        editor: EditorContext,
        buffer: InputBufferContext,
    ): EngineResult {
        if (activeLayoutId(state) == JapaneseKeymaps.LAYOUT_FLICK_12 && !composingBuffer.isEmpty()) {
            val preedit = composingBuffer.displayText()
            val cursor = composingBuffer.cursorIndex()
            val committed = composingBuffer.resolveReading(finalizeTrailingN = true)
            pendingUndo = UndoSnapshot(
                preeditText = preedit,
                cursorIndex = cursor,
                committedText = committed,
            )
            composingBuffer.clear()
            return EngineResult(
                actions = listOf(InputAction.CommitText(committed)),
                nextState = resetOneShotShift(state).withComposingState(),
                candidates = emptyList(),
            )
        }
        pendingUndo = null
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
            nextState = nextState.withComposingState(),
        )
    }

    private fun handleDeleteWord(
        state: KeyboardState,
        buffer: InputBufferContext,
    ): EngineResult {
        val hadInternalComposing = !composingBuffer.isEmpty()
        pendingUndo = if (hadInternalComposing && !buffer.hasSelection) {
            UndoSnapshot(
                preeditText = composingBuffer.displayText(),
                cursorIndex = composingBuffer.cursorIndex(),
                committedText = "",
            )
        } else {
            null
        }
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
            nextState = resetOneShotShift(state).withComposingState(),
        )
    }

    private fun handleCursorArrow(
        isLeft: Boolean,
        state: KeyboardState,
        editor: EditorContext,
        buffer: InputBufferContext,
    ): EngineResult {
        if (!composingBuffer.isEmpty()) {
            pendingUndo = null
            val moved = if (isLeft) composingBuffer.moveCursorLeft() else composingBuffer.moveCursorRight()
            return if (moved) {
                composingEngineResult(state, editor)
            } else {
                EngineResult(
                    actions = listOf(InputAction.NoOp),
                    nextState = state.withComposingState(),
                    candidates = currentCandidates(editor),
                )
            }
        }
        val logicalKey = if (isLeft) LogicalKeyCode.DPAD_LEFT else LogicalKeyCode.DPAD_RIGHT
        return sendNavigationKey(logicalKey, state, buffer)
    }

    private fun handleKanaModifier(
        state: KeyboardState,
        editor: EditorContext,
    ): EngineResult {
        if (composingBuffer.isEmpty()) {
            return EngineResult(
                actions = listOf(InputAction.NoOp),
                nextState = state.withComposingState(),
                candidates = emptyList(),
            )
        }
        val mutated = composingBuffer.applyKanaModifierBeforeCursor()
        return if (mutated) {
            pendingUndo = null
            composingEngineResult(state, editor)
        } else {
            EngineResult(
                actions = listOf(InputAction.NoOp),
                nextState = state.withComposingState(),
                candidates = currentCandidates(editor),
            )
        }
    }

    private fun handleUndo(
        state: KeyboardState,
        editor: EditorContext,
        buffer: InputBufferContext,
    ): EngineResult {
        val snapshot = pendingUndo
        pendingUndo = null
        if (snapshot == null || !composingBuffer.isEmpty() || !editor.supportsComposing) {
            return EngineResult(
                actions = listOf(InputAction.NoOp),
                nextState = state.withComposingState(),
                candidates = currentCandidates(editor),
            )
        }
        if (snapshot.committedText.isNotEmpty() && !buffer.textBeforeCursor.endsWith(snapshot.committedText)) {
            return EngineResult(
                actions = listOf(InputAction.NoOp),
                nextState = state.withComposingState(),
                candidates = emptyList(),
            )
        }
        composingBuffer.restore(snapshot.preeditText, snapshot.cursorIndex)
        val actions = buildList {
            if (snapshot.committedText.isNotEmpty()) {
                add(InputAction.DeleteSurroundingText(beforeLength = snapshot.committedText.length, afterLength = 0))
            }
            add(composingAction())
        }
        return EngineResult(
            actions = actions,
            nextState = resetOneShotShift(state).withComposingState(),
            candidates = currentCandidates(editor),
        )
    }

    private fun sendNavigationKey(
        logicalKey: LogicalKeyCode,
        state: KeyboardState,
        buffer: InputBufferContext,
    ): EngineResult {
        pendingUndo = null
        return EngineResult(
            actions = commitComposingIfActive(buffer) + InputAction.SendKeyEvent(logicalKey),
            nextState = state.withComposingState(),
        )
    }

    private fun handleCharacterKey(
        event: EngineKeyEvent,
        state: KeyboardState,
        editor: EditorContext,
        buffer: InputBufferContext,
    ): EngineResult {
        val explicitText = event.outputText
        if (explicitText != null && explicitText.length > 1) {
            pendingUndo = null
            return EngineResult(
                actions = commitComposingIfActive(buffer) + InputAction.CommitText(explicitText),
                nextState = resetOneShotShift(state).withComposingState(),
            )
        }
        if (explicitText.isNullOrEmpty() && event.code <= 0) {
            return EngineResult(
                actions = listOf(InputAction.NoOp),
                nextState = state.withComposingState(),
            )
        }

        val rawChar = if (!explicitText.isNullOrEmpty()) explicitText[0] else event.code.toChar()
        val effectiveShifted = if (event.isLongPressSelection) {
            event.isShifted
        } else {
            event.isShifted || state.shiftState != ShiftState.OFF
        }
        val isAsciiBypass = (effectiveShifted && rawChar in 'a'..'z') || rawChar in 'A'..'Z'
        if (isAsciiBypass) {
            pendingUndo = null
            val upper = rawChar.uppercaseChar().toString()
            return EngineResult(
                actions = commitComposingIfActive(buffer) + InputAction.CommitText(upper),
                nextState = resetOneShotShift(state).withComposingState(),
                candidates = emptyList(),
            )
        }

        val canCompose = editor.supportsComposing &&
            editor.fieldType == FieldType.STANDARD &&
            state.layer == KeyboardLayer.ALPHABET &&
            (!event.isLongPressSelection || event.isFlickSelection)
        if (canCompose) {
            val isRomajiChar = rawChar in 'a'..'z' || (rawChar == '\'' && !composingBuffer.isEmpty())
            if (isRomajiChar) {
                pendingUndo = null
                composingBuffer.appendChar(rawChar)
                return composingEngineResult(resetOneShotShift(state), editor)
            }
            if (isDirectComposingKana(rawChar)) {
                pendingUndo = null
                composingBuffer.appendDirectKana(rawChar.toString())
                return composingEngineResult(resetOneShotShift(state), editor)
            }
        }

        // Non-composing fields, punctuation, digits, or symbol-layer characters.
        pendingUndo = null
        return EngineResult(
            actions = commitComposingIfActive(buffer) + InputAction.CommitText(rawChar.toString()),
            nextState = resetOneShotShift(state).withComposingState(),
            candidates = emptyList(),
        )
    }

    private fun composingAction(): InputAction.SetComposingText {
        val text = composingBuffer.displayText()
        val cursor = composingBuffer.cursorIndex()
        return InputAction.SetComposingText(
            text = text,
            cursorPosition = 1,
            composingCursorIndex = if (cursor == text.length) -1 else cursor,
        )
    }

    private fun composingEngineResult(
        state: KeyboardState,
        editor: EditorContext,
    ): EngineResult = EngineResult(
        actions = listOf(composingAction()),
        nextState = state.withComposingState(),
        candidates = currentCandidates(editor),
    )

    private fun activeLayoutId(state: KeyboardState): String =
        if (state.activeLayoutIds[id] == JapaneseKeymaps.LAYOUT_FLICK_12) {
            JapaneseKeymaps.LAYOUT_FLICK_12
        } else {
            JapaneseKeymaps.LAYOUT_ROMAJI_QWERTY
        }

    private fun KeyboardState.withComposingState(): KeyboardState =
        copy(isComposing = !composingBuffer.isEmpty())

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

    private data class UndoSnapshot(
        val preeditText: String,
        val cursorIndex: Int,
        val committedText: String,
    )

    companion object {
        private val LAYOUTS = listOf(
            KeyboardLayoutVariant(id = JapaneseKeymaps.LAYOUT_ROMAJI_QWERTY, badgeLabel = "ローマ"),
            KeyboardLayoutVariant(id = JapaneseKeymaps.LAYOUT_FLICK_12, badgeLabel = "フリック"),
        )

        private fun isDirectComposingKana(ch: Char): Boolean =
            ch in '\u3041'..'\u3096' || ch == 'ー'
    }
}
