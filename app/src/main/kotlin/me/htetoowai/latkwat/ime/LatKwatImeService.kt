package me.htetoowai.latkwat.ime

import android.content.Context
import android.content.res.Configuration
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.core.view.WindowCompat
import me.htetoowai.latkwat.core.EditorContext
import me.htetoowai.latkwat.core.EngineKeyEvent
import me.htetoowai.latkwat.core.EngineRegistry
import me.htetoowai.latkwat.core.EngineResult
import me.htetoowai.latkwat.core.FieldType
import me.htetoowai.latkwat.core.InputBufferContext
import me.htetoowai.latkwat.core.KeyCodes
import me.htetoowai.latkwat.core.KeySpec
import me.htetoowai.latkwat.core.KeyboardLayer
import me.htetoowai.latkwat.core.KeyboardState
import me.htetoowai.latkwat.core.PopupItem
import me.htetoowai.latkwat.core.ShiftState
import me.htetoowai.latkwat.engine.en.EnglishEngine
import me.htetoowai.latkwat.prefs.ImePreferences
import me.htetoowai.latkwat.prefs.SharedPreferencesImePreferences
import me.htetoowai.latkwat.ui.KeyboardTheme
import me.htetoowai.latkwat.ui.KeyboardView

/**
 * Thin Android [InputMethodService] shell bridging [KeyboardView],
 * [EngineRegistry], [ImeActionExecutor], and [ImePreferences].
 */
class LatKwatImeService : InputMethodService() {

    private lateinit var preferences: ImePreferences
    private lateinit var registry: EngineRegistry
    private val actionExecutor = ImeActionExecutor()

    private var keyboardView: KeyboardView? = null
    private var keyboardState: KeyboardState = KeyboardState()
    private var editorContext: EditorContext = EditorContext()
    private var hasSelection: Boolean = false
    private var suppressPrefRender: Boolean = false

    private val preferenceListener: (String) -> Unit = {
        if (!suppressPrefRender) {
            applyPreferenceFlags()
            renderKeyboard()
        }
    }

    private val serviceCallbacks = object : ImeActionExecutor.ServiceActionCallbacks {
        override fun onSwitchEngine(targetEngineId: String?) {
            val available = registry.all()
            if (available.size == 1) {
                switchToSystemNextIme()
                return
            }
            val nextId = targetEngineId ?: registry.nextEngineId(keyboardState.activeEngineId)
            suppressPrefRender = true
            try {
                preferences.activeEngineId = nextId
            } finally {
                suppressPrefRender = false
            }
            val nextEngine = registry.activeEngine(nextId)
            keyboardState = nextEngine.onReset(
                state = keyboardState.copy(activeEngineId = nextEngine.id),
                editor = editorContext,
            )
            actionExecutor.resetComposingMirror()
        }

        override fun onHideKeyboard() {
            keyboardView?.cancelTransientInteractions()
            requestHideSelf(0)
        }

        override fun onShowImePicker() {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showInputMethodPicker()
        }

        override fun onToggleNumberBar(visible: Boolean) {
            suppressPrefRender = true
            try {
                preferences.numberBarVisible = visible
            } finally {
                suppressPrefRender = false
            }
        }
    }

    private val viewCallbacks = object : KeyboardView.Callbacks {
        override fun onKeyTap(key: KeySpec, fromPopup: PopupItem?) {
            val engine = registry.activeEngine(keyboardState.activeEngineId)
            val event = resolveEngineKeyEvent(key, fromPopup)
            val result = engine.onKey(
                event = event,
                state = keyboardState,
                editor = editorContext,
                buffer = readBufferContext(),
            )
            applyEngineResult(result)
        }

        override fun onLongPressAction(code: Int) {
            val engine = registry.activeEngine(keyboardState.activeEngineId)
            val result = engine.onKey(
                event = EngineKeyEvent(code = code),
                state = keyboardState,
                editor = editorContext,
                buffer = readBufferContext(),
            )
            applyEngineResult(result)
        }

        override fun onShiftDoubleTap() {
            val engine = registry.activeEngine(keyboardState.activeEngineId)
            val result = engine.onKey(
                event = EngineKeyEvent(code = KeyCodes.SHIFT_LOCK),
                state = keyboardState,
                editor = editorContext,
                buffer = readBufferContext(),
            )
            applyEngineResult(result)
        }

        override fun onBackspaceRepeat(isShifted: Boolean) {
            val engine = registry.activeEngine(keyboardState.activeEngineId)
            val result = if (isShifted) {
                engine.onKey(
                    event = EngineKeyEvent(code = KeyCodes.DELETE_WORD, isShifted = true),
                    state = keyboardState,
                    editor = editorContext,
                    buffer = readBufferContext(),
                )
            } else {
                engine.onBackspace(
                    isMultiTapReplace = false,
                    state = keyboardState,
                    editor = editorContext,
                    buffer = readBufferContext(),
                )
            }
            applyEngineResult(result)
        }
    }

    override fun onCreate() {
        super.onCreate()
        preferences = SharedPreferencesImePreferences(this)
        preferences.registerListener(preferenceListener)
        registry = EngineRegistry(listOf(EnglishEngine()))
        keyboardState = KeyboardState(
            activeEngineId = registry.activeEngine(preferences.activeEngineId).id,
            numberBarVisible = preferences.numberBarVisible,
        )
    }

    override fun onCreateInputView(): View {
        val view = KeyboardView(this).apply {
            callbacks = viewCallbacks
        }
        keyboardView = view
        applyPreferenceFlags()
        renderKeyboard()
        return view
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        keyboardView?.cancelTransientInteractions()
        actionExecutor.resetComposingMirror()
        hasSelection = false

        editorContext = EditorContextMapper.map(info, currentInputConnection)
        val engine = registry.activeEngine(preferences.activeEngineId)
        keyboardState = engine.onReset(
            state = keyboardState.copy(
                activeEngineId = engine.id,
                numberBarVisible = preferences.numberBarVisible,
            ),
            editor = editorContext,
        )
        applyPreferenceFlags()
        renderKeyboard()
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        hasSelection = newSelStart != newSelEnd

        val composingActive = actionExecutor.composingText.isNotEmpty()
        if (composingActive && candidatesStart == -1 && candidatesEnd == -1) {
            actionExecutor.resetComposingMirror()
        } else if (composingActive &&
            (newSelStart != newSelEnd ||
                newSelStart < candidatesStart ||
                newSelStart > candidatesEnd ||
                (candidatesEnd >= 0 && newSelStart != candidatesEnd))
        ) {
            currentInputConnection?.finishComposingText()
            actionExecutor.resetComposingMirror()
            keyboardView?.cancelTransientInteractions()
        }

        val info = currentInputEditorInfo
        if (info != null &&
            actionExecutor.composingText.isEmpty() &&
            editorContext.fieldType == FieldType.STANDARD &&
            keyboardState.layer == KeyboardLayer.ALPHABET &&
            keyboardState.shiftState != ShiftState.CAPS_LOCK &&
            (oldSelStart != newSelStart || oldSelEnd != newSelEnd)
        ) {
            val shouldCap = (currentInputConnection?.getCursorCapsMode(info.inputType) ?: 0) != 0
            val targetShift = if (shouldCap) ShiftState.SHIFTED else ShiftState.OFF
            if (keyboardState.shiftState != targetShift) {
                keyboardState = keyboardState.copy(shiftState = targetShift)
                renderKeyboard()
            }
        }
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        keyboardView?.cancelTransientInteractions()
        actionExecutor.resetComposingMirror()
        hasSelection = false
        super.onFinishInputView(finishingInput)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        keyboardView?.cancelTransientInteractions()
        renderKeyboard()
    }

    override fun onDestroy() {
        keyboardView?.cancelTransientInteractions()
        if (::preferences.isInitialized) {
            preferences.unregisterListener(preferenceListener)
        }
        super.onDestroy()
    }

    private fun resolveEngineKeyEvent(key: KeySpec, fromPopup: PopupItem?): EngineKeyEvent {
        if (fromPopup != null) {
            return EngineKeyEvent(
                code = fromPopup.code,
                outputText = fromPopup.outputText,
                isShifted = false,
                isLongPressSelection = true,
            )
        }
        if (key.code == KeyCodes.DELETE) {
            val useWordDelete = keyboardState.shiftState == ShiftState.SHIFTED && key.shiftedCode != null
            return EngineKeyEvent(
                code = if (useWordDelete) key.shiftedCode!! else key.code,
                isShifted = keyboardState.shiftState == ShiftState.SHIFTED,
                isLongPressSelection = false,
            )
        }
        val isShifted = keyboardState.shiftState != ShiftState.OFF
        if (isShifted && key.shiftedCode != null) {
            return EngineKeyEvent(
                code = key.shiftedCode!!,
                outputText = key.shiftedLabel,
                isShifted = true,
                isLongPressSelection = false,
            )
        }
        return EngineKeyEvent(
            code = key.code,
            outputText = key.outputText,
            isShifted = isShifted,
            isLongPressSelection = false,
        )
    }

    private fun readBufferContext(): InputBufferContext {
        val ic = currentInputConnection
        val textBefore = ic?.getTextBeforeCursor(64, 0)?.toString().orEmpty()
        val selectedNow = hasSelection || !ic?.getSelectedText(0).isNullOrEmpty()
        return InputBufferContext(
            composingText = actionExecutor.composingText,
            textBeforeCursor = textBefore,
            hasSelection = selectedNow,
        )
    }

    private fun applyEngineResult(result: EngineResult) {
        val previousState = keyboardState
        keyboardState = result.nextState
        actionExecutor.execute(
            actions = result.actions,
            inputConnection = currentInputConnection,
            callbacks = serviceCallbacks,
        )
        if (keyboardState != previousState) {
            renderKeyboard()
        }
    }

    private fun applyPreferenceFlags() {
        keyboardView?.let { view ->
            view.hapticEnabled = preferences.hapticEnabled
            view.soundEnabled = preferences.soundEnabled
        }
    }

    private fun renderKeyboard() {
        val view = keyboardView ?: return
        val engine = registry.activeEngine(keyboardState.activeEngineId)
        val layout = engine.getLayout(keyboardState, editorContext)
        val theme = KeyboardTheme.fromConfiguration(resources.configuration, preferences.themeMode)
        view.updateState(
            layout = layout,
            state = keyboardState,
            editorContext = editorContext,
            theme = theme,
        )
        window?.window?.let { imeWindow ->
            WindowCompat.getInsetsController(imeWindow, view).isAppearanceLightNavigationBars =
                (theme == KeyboardTheme.Light)
        }
    }

    private fun switchToSystemNextIme() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            switchToNextInputMethod(false)
        } else {
            val token = window?.window?.attributes?.token ?: return
            @Suppress("DEPRECATION")
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            @Suppress("DEPRECATION")
            imm?.switchToNextInputMethod(token, false)
        }
    }
}
