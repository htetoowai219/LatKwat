package me.htetoowai.latkwat.ime

import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import me.htetoowai.latkwat.core.ImeAction
import me.htetoowai.latkwat.core.InputAction
import me.htetoowai.latkwat.core.LogicalKeyCode

/** Executes pure [InputAction] commands against an Android [InputConnection] and IME host. */
class ImeActionExecutor {

    interface ServiceActionCallbacks {
        fun onSwitchEngine(targetEngineId: String?)
        fun onSwitchLayout()
        fun onHideKeyboard()
        fun onShowImePicker()
        fun onShowChangeKeyboardDialog()
        fun onToggleNumberBar(visible: Boolean)
        fun onOpenSettings()
        fun onToggleHandwriting()
        fun onToggleClipboardDrawer()
        fun onPasteClipboard()
    }

    var composingText: String = ""
        private set

    fun resetComposingMirror() {
        composingText = ""
    }

    fun execute(
        actions: List<InputAction>,
        inputConnection: InputConnection?,
        callbacks: ServiceActionCallbacks,
    ) {
        if (actions.isEmpty()) return

        val ic = inputConnection
        var pendingPaste = false
        if (ic != null) {
            ic.beginBatchEdit()
            try {
                for (action in actions) {
                    if (action === InputAction.PasteClipboard) {
                        pendingPaste = true
                    } else {
                        applyAction(action, ic, callbacks)
                    }
                }
            } finally {
                ic.endBatchEdit()
            }
            if (pendingPaste) {
                callbacks.onPasteClipboard()
            }
        } else {
            for (action in actions) {
                applyServiceOnlyAction(action, callbacks)
            }
        }
    }

    private fun applyAction(
        action: InputAction,
        ic: InputConnection,
        callbacks: ServiceActionCallbacks,
    ) {
        when (action) {
            is InputAction.CommitText -> {
                ic.commitText(action.text, 1)
                composingText = ""
            }

            is InputAction.SetComposingText -> {
                ic.setComposingText(action.text, action.cursorPosition)
                if (action.composingCursorIndex in 0 until action.text.length) {
                    val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
                    if (extracted != null && extracted.selectionEnd >= 0) {
                        val absoluteEnd = extracted.startOffset.coerceAtLeast(0) + extracted.selectionEnd
                        val composingStart = absoluteEnd - action.text.length
                        if (composingStart >= 0) {
                            val targetCursor = composingStart + action.composingCursorIndex
                            ic.setSelection(targetCursor, targetCursor)
                        }
                    }
                }
                composingText = action.text
            }

            InputAction.FinishComposingText -> {
                ic.finishComposingText()
                composingText = ""
            }

            is InputAction.DeleteSurroundingText -> {
                ic.deleteSurroundingText(action.beforeLength, action.afterLength)
            }

            is InputAction.SendKeyEvent -> {
                val keyCode = toAndroidKeyCode(action.logicalKey)
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
            }

            is InputAction.PerformEditorAction -> {
                val editorAction = toAndroidImeAction(action.action)
                if (editorAction != EditorInfo.IME_ACTION_UNSPECIFIED) {
                    ic.performEditorAction(editorAction)
                }
            }

            is InputAction.SwitchEngine -> callbacks.onSwitchEngine(action.targetEngineId)
            InputAction.SwitchLayout -> callbacks.onSwitchLayout()
            InputAction.HideKeyboard -> callbacks.onHideKeyboard()
            InputAction.ShowImePicker -> callbacks.onShowImePicker()
            InputAction.ShowChangeKeyboardDialog -> callbacks.onShowChangeKeyboardDialog()
            InputAction.OpenSettings -> callbacks.onOpenSettings()
            InputAction.ToggleHandwriting -> callbacks.onToggleHandwriting()
            InputAction.ToggleClipboardDrawer -> callbacks.onToggleClipboardDrawer()
            InputAction.PasteClipboard -> callbacks.onPasteClipboard()
            is InputAction.ToggleNumberBar -> callbacks.onToggleNumberBar(action.visible)
            InputAction.NoOp -> Unit
        }
    }

    private fun applyServiceOnlyAction(
        action: InputAction,
        callbacks: ServiceActionCallbacks,
    ) {
        when (action) {
            is InputAction.SwitchEngine -> callbacks.onSwitchEngine(action.targetEngineId)
            InputAction.SwitchLayout -> callbacks.onSwitchLayout()
            InputAction.HideKeyboard -> callbacks.onHideKeyboard()
            InputAction.ShowImePicker -> callbacks.onShowImePicker()
            InputAction.ShowChangeKeyboardDialog -> callbacks.onShowChangeKeyboardDialog()
            InputAction.OpenSettings -> callbacks.onOpenSettings()
            InputAction.ToggleHandwriting -> callbacks.onToggleHandwriting()
            InputAction.ToggleClipboardDrawer -> callbacks.onToggleClipboardDrawer()
            InputAction.PasteClipboard -> callbacks.onPasteClipboard()
            is InputAction.ToggleNumberBar -> callbacks.onToggleNumberBar(action.visible)
            else -> Unit
        }
    }

    private fun toAndroidKeyCode(logicalKey: LogicalKeyCode): Int = when (logicalKey) {
        LogicalKeyCode.DEL -> KeyEvent.KEYCODE_DEL
        LogicalKeyCode.ENTER -> KeyEvent.KEYCODE_ENTER
        LogicalKeyCode.TAB -> KeyEvent.KEYCODE_TAB
        LogicalKeyCode.ESCAPE -> KeyEvent.KEYCODE_ESCAPE
        LogicalKeyCode.DPAD_LEFT -> KeyEvent.KEYCODE_DPAD_LEFT
        LogicalKeyCode.DPAD_RIGHT -> KeyEvent.KEYCODE_DPAD_RIGHT
        LogicalKeyCode.DPAD_UP -> KeyEvent.KEYCODE_DPAD_UP
        LogicalKeyCode.DPAD_DOWN -> KeyEvent.KEYCODE_DPAD_DOWN
    }

    private fun toAndroidImeAction(action: ImeAction): Int = when (action) {
        ImeAction.DONE -> EditorInfo.IME_ACTION_DONE
        ImeAction.GO -> EditorInfo.IME_ACTION_GO
        ImeAction.SEARCH -> EditorInfo.IME_ACTION_SEARCH
        ImeAction.SEND -> EditorInfo.IME_ACTION_SEND
        ImeAction.NEXT -> EditorInfo.IME_ACTION_NEXT
        ImeAction.PREVIOUS -> EditorInfo.IME_ACTION_PREVIOUS
        ImeAction.ENTER,
        ImeAction.NONE,
        -> EditorInfo.IME_ACTION_UNSPECIFIED
    }
}
