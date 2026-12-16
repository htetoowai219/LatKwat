package me.htetoowai.latkwat.core

/** Platform-independent hardware/logical key codes emitted via [InputAction.SendKeyEvent]. */
enum class LogicalKeyCode {
    DEL,
    ENTER,
    TAB,
    ESCAPE,
    DPAD_LEFT,
    DPAD_RIGHT,
    DPAD_UP,
    DPAD_DOWN,
}

/** Side-effect-free commands emitted by an [InputEngine] and executed by the IME shell. */
sealed interface InputAction {
    data class CommitText(val text: String) : InputAction

    data class SetComposingText(
        val text: String,
        val cursorPosition: Int = 1,
        val composingCursorIndex: Int = -1,
    ) : InputAction

    data object FinishComposingText : InputAction

    data class DeleteSurroundingText(
        val beforeLength: Int,
        val afterLength: Int = 0,
    ) : InputAction

    data class SendKeyEvent(val logicalKey: LogicalKeyCode) : InputAction

    data class PerformEditorAction(val action: ImeAction) : InputAction

    data class SwitchEngine(val targetEngineId: String? = null) : InputAction

    data object HideKeyboard : InputAction

    data object ShowImePicker : InputAction

    data object ShowChangeKeyboardDialog : InputAction

    data object SwitchLayout : InputAction

    data object OpenSettings : InputAction

    data object ToggleHandwriting : InputAction

    data object ToggleClipboardDrawer : InputAction

    data object PasteClipboard : InputAction

    data class ToggleNumberBar(val visible: Boolean) : InputAction

    data object NoOp : InputAction
}
