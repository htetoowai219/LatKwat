package me.htetoowai.latkwat.ime

import android.content.Context
import android.content.res.Configuration
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.view.inputmethod.InputMethodSubtype
import androidx.core.view.WindowCompat
import java.util.Locale
import me.htetoowai.latkwat.core.EditorContext
import me.htetoowai.latkwat.core.EngineKeyEvent
import me.htetoowai.latkwat.core.EngineRegistry
import me.htetoowai.latkwat.core.EngineResult
import me.htetoowai.latkwat.core.FieldType
import me.htetoowai.latkwat.core.InputAction
import me.htetoowai.latkwat.core.InputBufferContext
import me.htetoowai.latkwat.core.KeyCodes
import me.htetoowai.latkwat.core.KeySpec
import me.htetoowai.latkwat.core.KeyboardLayer
import me.htetoowai.latkwat.core.KeyboardState
import me.htetoowai.latkwat.core.PopupItem
import me.htetoowai.latkwat.core.ShiftState
import me.htetoowai.latkwat.engine.en.EnglishEngine
import me.htetoowai.latkwat.engine.my.BurmeseEngine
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
    private val subtypeSyncGuard = SubtypeSyncGuard()
    private val selectionSyncTracker = SelectionSyncTracker()

    private val preferenceListener: (String) -> Unit = { key ->
        if (!suppressPrefRender) {
            if (PreferenceSyncPolicy.shouldResetComposing(key)) {
                if (actionExecutor.composingText.isNotEmpty()) {
                    currentInputConnection?.finishComposingText()
                }
                actionExecutor.resetComposingMirror()
                if (::registry.isInitialized) {
                    registry.activeEngine(keyboardState.activeEngineId).onCursorMoved()
                }
                keyboardView?.cancelTransientInteractions()
            }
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
            keyboardView?.cancelTransientInteractions()
            val nextEngine = registry.activeEngine(nextId)
            keyboardState = nextEngine.onReset(
                state = keyboardState.copy(
                    activeEngineId = nextEngine.id,
                    burmeseTypingStyle = preferences.burmeseTypingStyle,
                    doubleTapEnabled = preferences.doubleTapEnabled,
                ),
                editor = editorContext,
            )
            actionExecutor.resetComposingMirror()
            selectionSyncTracker.reset()
            syncSystemSubtype(nextEngine.id, nextEngine.localeTag)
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
        override fun onKeyTap(key: KeySpec, fromPopup: PopupItem?, eventTimeMs: Long) {
            val engine = registry.activeEngine(keyboardState.activeEngineId)
            val event = resolveEngineKeyEvent(key, fromPopup, keyboardState.shiftState, eventTimeMs)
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
                event = EngineKeyEvent(code = code, eventTimeMs = SystemClock.uptimeMillis()),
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

        override fun onSpaceSwipeSwitch() {
            val engine = registry.activeEngine(keyboardState.activeEngineId)
            val result = engine.onKey(
                event = EngineKeyEvent(code = KeyCodes.SWITCH_ENGINE),
                state = keyboardState,
                editor = editorContext,
                buffer = readBufferContext(),
            )
            applyEngineResult(result)
        }
    }

    override fun onCreate() {
        super.onCreate()
        preferences = SharedPreferencesImePreferences(this)
        preferences.registerListener(preferenceListener)
        registry = EngineRegistry(listOf(EnglishEngine(), BurmeseEngine()))
        keyboardState = KeyboardState(
            activeEngineId = registry.activeEngine(preferences.activeEngineId).id,
            numberBarVisible = preferences.numberBarVisible,
            burmeseTypingStyle = preferences.burmeseTypingStyle,
            doubleTapEnabled = preferences.doubleTapEnabled,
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
        subtypeSyncGuard.clear()
        val initialCursor = if (info != null && info.initialSelStart == info.initialSelEnd && info.initialSelEnd >= 0) {
            info.initialSelEnd
        } else {
            -1
        }
        selectionSyncTracker.reset(initialCursor)
        hasSelection = false

        editorContext = EditorContextMapper.map(info, currentInputConnection)
        val engine = registry.activeEngine(preferences.activeEngineId)
        keyboardState = engine.onReset(
            state = keyboardState.copy(
                activeEngineId = engine.id,
                numberBarVisible = preferences.numberBarVisible,
                burmeseTypingStyle = preferences.burmeseTypingStyle,
                doubleTapEnabled = preferences.doubleTapEnabled,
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

        val activeEngine = registry.activeEngine(keyboardState.activeEngineId)
        val composingActive = actionExecutor.composingText.isNotEmpty()
        when (
            selectionSyncTracker.onUpdateSelection(
                oldSelStart = oldSelStart,
                oldSelEnd = oldSelEnd,
                newSelStart = newSelStart,
                newSelEnd = newSelEnd,
                candidatesStart = candidatesStart,
                candidatesEnd = candidatesEnd,
                composingActive = composingActive,
            )
        ) {
            SelectionSyncTracker.UpdateEffect.NONE -> Unit

            SelectionSyncTracker.UpdateEffect.CLEAR_COMPOSING_AND_CURSOR_MOVED -> {
                actionExecutor.resetComposingMirror()
                activeEngine.onCursorMoved()
                keyboardView?.cancelTransientInteractions()
            }

            SelectionSyncTracker.UpdateEffect.FINISH_COMPOSING_AND_CURSOR_MOVED -> {
                currentInputConnection?.finishComposingText()
                actionExecutor.resetComposingMirror()
                activeEngine.onCursorMoved()
                keyboardView?.cancelTransientInteractions()
            }

            SelectionSyncTracker.UpdateEffect.CURSOR_MOVED -> {
                activeEngine.onCursorMoved()
            }
        }

        val info = currentInputEditorInfo
        if (info != null &&
            activeEngine.supportsAutoCaps &&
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

    override fun onCurrentInputMethodSubtypeChanged(newSubtype: InputMethodSubtype?) {
        super.onCurrentInputMethodSubtypeChanged(newSubtype)
        if (!::registry.isInitialized) return
        val locale = newSubtype?.let {
            @Suppress("DEPRECATION")
            it.languageTag.ifEmpty { it.locale }
        } ?: return
        val target = registry.engineForLocale(locale) ?: return
        if (!subtypeSyncGuard.shouldApplyCallback(target.id, keyboardState.activeEngineId, SystemClock.uptimeMillis())) {
            return
        }

        if (actionExecutor.composingText.isNotEmpty()) {
            currentInputConnection?.finishComposingText()
        }
        actionExecutor.resetComposingMirror()
        selectionSyncTracker.reset()
        keyboardView?.cancelTransientInteractions()

        suppressPrefRender = true
        try {
            preferences.activeEngineId = target.id
        } finally {
            suppressPrefRender = false
        }
        keyboardState = target.onReset(
            state = keyboardState.copy(
                activeEngineId = target.id,
                numberBarVisible = preferences.numberBarVisible,
                burmeseTypingStyle = preferences.burmeseTypingStyle,
                doubleTapEnabled = preferences.doubleTapEnabled,
            ),
            editor = editorContext,
        )
        renderKeyboard()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        keyboardView?.cancelTransientInteractions()
        actionExecutor.resetComposingMirror()
        selectionSyncTracker.reset()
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
        val composingBefore = actionExecutor.composingText
        val hadSelection = hasSelection
        keyboardState = result.nextState
        selectionSyncTracker.recordLocalActions(
            actions = result.actions,
            composingBefore = composingBefore,
            hasSelectionBefore = hadSelection,
        )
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
        keyboardState = PreferenceSyncPolicy.applyPreferences(keyboardState, preferences)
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

    private fun syncSystemSubtype(targetEngineId: String, localeTag: String) {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager ?: return
        val imi = imm.enabledInputMethodList.firstOrNull { it.packageName == packageName } ?: return
        val normalizedTarget = localeTag.replace('-', '_').lowercase(Locale.ROOT)
        val subtypes = imm.getEnabledInputMethodSubtypeList(imi, true)
        val matched = subtypes.firstOrNull { subtype ->
            @Suppress("DEPRECATION")
            val subLocale = subtype.languageTag.ifEmpty { subtype.locale }.replace('-', '_').lowercase(Locale.ROOT)
            subLocale == normalizedTarget
        } ?: return

        subtypeSyncGuard.expectSwitch(targetEngineId, SystemClock.uptimeMillis())
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                switchInputMethod(imi.id, matched)
            } else {
                val token = window?.window?.attributes?.token ?: run {
                    subtypeSyncGuard.clear()
                    return
                }
                @Suppress("DEPRECATION")
                imm.setInputMethodAndSubtype(token, imi.id, matched)
            }
        } catch (_: Exception) {
            // Best-effort subtype sync; ignore if window token is not yet attached.
            subtypeSyncGuard.clear()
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

    companion object {
        internal fun resolveEngineKeyEvent(
            key: KeySpec,
            fromPopup: PopupItem?,
            shiftState: ShiftState,
            eventTimeMs: Long = 0L,
        ): EngineKeyEvent {
            if (fromPopup != null) {
                return EngineKeyEvent(
                    code = fromPopup.code,
                    outputText = fromPopup.outputText,
                    isShifted = false,
                    isLongPressSelection = true,
                    doubleTapCode = null,
                    eventTimeMs = eventTimeMs,
                )
            }
            if (key.code == KeyCodes.DELETE) {
                val useWordDelete = shiftState == ShiftState.SHIFTED && key.shiftedCode != null
                return EngineKeyEvent(
                    code = if (useWordDelete) key.shiftedCode!! else key.code,
                    isShifted = shiftState == ShiftState.SHIFTED,
                    isLongPressSelection = false,
                    doubleTapCode = null,
                    eventTimeMs = eventTimeMs,
                )
            }
            val isShifted = shiftState != ShiftState.OFF
            if (isShifted && key.shiftedCode != null) {
                return EngineKeyEvent(
                    code = key.shiftedCode!!,
                    outputText = null,
                    isShifted = true,
                    isLongPressSelection = false,
                    doubleTapCode = null,
                    eventTimeMs = eventTimeMs,
                )
            }
            return EngineKeyEvent(
                code = key.code,
                outputText = key.outputText,
                isShifted = isShifted,
                isLongPressSelection = false,
                doubleTapCode = if (!isShifted) key.doubleTapCode else null,
                eventTimeMs = eventTimeMs,
            )
        }
    }
}

/**
 * Tracks in-flight programmatic subtype switches so delayed Binder callbacks from rapid
 * `en <-> my` toggles cannot flip the keyboard back to an earlier intermediate engine.
 */
internal class SubtypeSyncGuard(
    private val timeoutMs: Long = DEFAULT_TIMEOUT_MS,
) {
    private var pendingEngineId: String? = null
    private var pendingSinceMs: Long = 0L

    fun expectSwitch(targetEngineId: String, nowMs: Long) {
        pendingEngineId = targetEngineId
        pendingSinceMs = nowMs
    }

    fun clear() {
        pendingEngineId = null
        pendingSinceMs = 0L
    }

    fun shouldApplyCallback(
        callbackEngineId: String,
        activeEngineId: String,
        nowMs: Long,
    ): Boolean {
        val pending = pendingEngineId
        if (pending != null) {
            if (nowMs - pendingSinceMs <= timeoutMs) {
                if (callbackEngineId == pending) {
                    pendingEngineId = null
                }
                return false
            }
            pendingEngineId = null
        }
        return callbackEngineId != activeEngineId
    }

    companion object {
        const val DEFAULT_TIMEOUT_MS = 1_000L
    }
}

/**
 * Reconciles async `onUpdateSelection` callbacks against expected cursor positions from
 * local IME edits so slow Binder updates do not reset double-tap state or wipe composing spans.
 */
internal class SelectionSyncTracker {

    enum class UpdateEffect {
        NONE,
        CLEAR_COMPOSING_AND_CURSOR_MOVED,
        FINISH_COMPOSING_AND_CURSOR_MOVED,
        CURSOR_MOVED,
    }

    private var lastObservedSelEnd: Int = -1
    private val pendingExpectedCursors = ArrayDeque<Int>()

    fun reset(initialCursor: Int = -1) {
        lastObservedSelEnd = initialCursor
        pendingExpectedCursors.clear()
    }

    fun recordLocalActions(
        actions: List<InputAction>,
        composingBefore: String,
        hasSelectionBefore: Boolean,
    ) {
        if (hasSelectionBefore) {
            pendingExpectedCursors.clear()
            return
        }
        val base = pendingExpectedCursors.lastOrNull() ?: lastObservedSelEnd
        if (base < 0) return

        var cur = base
        var composingLen = composingBefore.length
        var mutated = false

        for (action in actions) {
            when (action) {
                is InputAction.SetComposingText -> {
                    cur = (cur - composingLen + action.text.length).coerceAtLeast(0)
                    composingLen = action.text.length
                    mutated = true
                }

                InputAction.FinishComposingText -> {
                    composingLen = 0
                }

                is InputAction.DeleteSurroundingText -> {
                    cur = (cur - action.beforeLength).coerceAtLeast(0)
                    mutated = true
                }

                is InputAction.CommitText -> {
                    cur = (cur - composingLen + action.text.length).coerceAtLeast(0)
                    composingLen = 0
                    mutated = true
                }

                is InputAction.SendKeyEvent -> when (action.logicalKey) {
                    me.htetoowai.latkwat.core.LogicalKeyCode.DEL -> {
                        cur = (cur - 1).coerceAtLeast(0)
                        mutated = true
                    }

                    me.htetoowai.latkwat.core.LogicalKeyCode.ENTER -> {
                        cur += 1
                        mutated = true
                    }

                    else -> Unit
                }

                else -> Unit
            }
        }

        if (mutated) {
            pendingExpectedCursors.addLast(cur)
            while (pendingExpectedCursors.size > MAX_PENDING_CURSORS) {
                pendingExpectedCursors.removeFirst()
            }
        }
    }

    fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int,
        composingActive: Boolean,
    ): UpdateEffect {
        val wasUninitialized = lastObservedSelEnd == -1
        lastObservedSelEnd = newSelEnd

        var matchedLocal = false
        var hasNewerLocalEdits = false
        if (newSelStart == newSelEnd) {
            val matchIndex = pendingExpectedCursors.indexOf(newSelStart)
            if (matchIndex >= 0) {
                matchedLocal = true
                hasNewerLocalEdits = matchIndex < pendingExpectedCursors.lastIndex
                repeat(matchIndex + 1) {
                    pendingExpectedCursors.removeFirst()
                }
            }
        }

        if (composingActive && candidatesStart == -1 && candidatesEnd == -1) {
            if (newSelStart == newSelEnd && hasNewerLocalEdits) {
                return UpdateEffect.NONE
            }
            pendingExpectedCursors.clear()
            return UpdateEffect.CLEAR_COMPOSING_AND_CURSOR_MOVED
        }

        if (composingActive &&
            (newSelStart != newSelEnd ||
                newSelStart < candidatesStart ||
                newSelStart > candidatesEnd ||
                (candidatesEnd >= 0 && newSelStart != candidatesEnd))
        ) {
            pendingExpectedCursors.clear()
            return UpdateEffect.FINISH_COMPOSING_AND_CURSOR_MOVED
        }

        if (newSelStart != newSelEnd) {
            pendingExpectedCursors.clear()
            return UpdateEffect.CURSOR_MOVED
        }

        if (!matchedLocal && !wasUninitialized && (oldSelStart != newSelStart || oldSelEnd != newSelEnd)) {
            pendingExpectedCursors.clear()
            return UpdateEffect.CURSOR_MOVED
        }

        return UpdateEffect.NONE
    }

    private companion object {
        const val MAX_PENDING_CURSORS = 16
    }
}

/** Pure policy rules governing live preference synchronization into [LatKwatImeService]. */
internal object PreferenceSyncPolicy {

    fun shouldResetComposing(key: String): Boolean =
        key == SharedPreferencesImePreferences.KEY_BURMESE_TYPING_STYLE ||
            key == SharedPreferencesImePreferences.KEY_DOUBLE_TAP_ENABLED

    fun applyPreferences(
        state: KeyboardState,
        preferences: ImePreferences,
    ): KeyboardState = state.copy(
        numberBarVisible = preferences.numberBarVisible,
        burmeseTypingStyle = preferences.burmeseTypingStyle,
        doubleTapEnabled = preferences.doubleTapEnabled,
    )
}
