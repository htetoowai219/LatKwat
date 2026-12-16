package me.htetoowai.latkwat.core

/**
 * Pure-Kotlin state transitions for the Shift-style top-strip `#` number bar toggle.
 * - Single tap toggles `OFF <-> SINGLE` and cancels `LOCKED -> OFF`.
 * - Double tap (`NUM_BAR_LOCK`) sets `LOCKED`.
 * - Non-number input keys auto-cancel `SINGLE -> OFF` except passive case/layer modifiers.
 */
object NumberBarPolicy {

    fun isToggleKey(code: Int): Boolean =
        code == KeyCodes.NUM_BAR_EN ||
            code == KeyCodes.NUM_BAR_MY ||
            code == KeyCodes.NUM_BAR_JA ||
            code == KeyCodes.NUM_BAR_KO

    fun onSingleToggle(current: NumberBarMode): NumberBarMode = when (current) {
        NumberBarMode.OFF -> NumberBarMode.SINGLE
        NumberBarMode.SINGLE,
        NumberBarMode.LOCKED,
        -> NumberBarMode.OFF
    }

    fun onLockToggle(): NumberBarMode = NumberBarMode.LOCKED

    fun isDigitEvent(event: EngineKeyEvent): Boolean {
        val explicit = event.outputText
        if (!explicit.isNullOrEmpty()) {
            return explicit.all(::isNumberChar)
        }
        return event.code > 0 && isNumberChar(event.code.toChar())
    }

    fun isPassiveModifier(code: Int): Boolean = when (code) {
        KeyCodes.SHIFT,
        KeyCodes.SHIFT_LOCK,
        KeyCodes.SYMBOLS,
        KeyCodes.ALT_SYMBOLS,
        KeyCodes.NUM_BAR_EN,
        KeyCodes.NUM_BAR_MY,
        KeyCodes.NUM_BAR_JA,
        KeyCodes.NUM_BAR_KO,
        KeyCodes.NUM_BAR_LOCK,
        -> true

        else -> false
    }

    fun resolveAfterKey(
        current: NumberBarMode,
        event: EngineKeyEvent,
    ): NumberBarMode {
        if (current != NumberBarMode.SINGLE) return current
        if (isDigitEvent(event) || isPassiveModifier(event.code)) return current
        return NumberBarMode.OFF
    }

    fun applyAfterKey(
        result: EngineResult,
        event: EngineKeyEvent,
    ): EngineResult {
        val resolved = resolveAfterKey(result.nextState.numberBarMode, event)
        if (resolved == result.nextState.numberBarMode) return result
        return result.copy(
            actions = result.actions + InputAction.ToggleNumberBar(visible = false),
            nextState = result.nextState.copy(numberBarMode = resolved),
        )
    }

    fun applyToggleResult(
        state: KeyboardState,
        lock: Boolean,
        candidates: List<String>,
    ): EngineResult {
        val nextMode = if (lock) onLockToggle() else onSingleToggle(state.numberBarMode)
        return EngineResult(
            actions = listOf(InputAction.ToggleNumberBar(nextMode != NumberBarMode.OFF)),
            nextState = state.copy(numberBarMode = nextMode),
            candidates = candidates,
        )
    }

    private fun isNumberChar(ch: Char): Boolean =
        ch in '0'..'9' || ch in '\u1040'..'\u1049'
}
