package me.htetoowai.latkwat.ime

import android.app.Dialog
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.Window
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.view.inputmethod.InputMethodSubtype
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import java.io.File
import java.util.Locale
import java.util.function.Consumer
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.htetoowai.latkwat.R
import me.htetoowai.latkwat.clipboard.ClipboardClip
import me.htetoowai.latkwat.clipboard.ClipboardHistoryBounds
import me.htetoowai.latkwat.clipboard.ClipboardHistoryRegistry
import me.htetoowai.latkwat.clipboard.ClipboardHistoryStore
import me.htetoowai.latkwat.clipboard.ClipboardSensitivityFilter
import me.htetoowai.latkwat.core.EditorContext
import me.htetoowai.latkwat.core.EngineKeyEvent
import me.htetoowai.latkwat.core.EngineRegistry
import me.htetoowai.latkwat.core.EngineResult
import me.htetoowai.latkwat.core.FieldType
import me.htetoowai.latkwat.core.FlickDirection
import me.htetoowai.latkwat.core.InputAction
import me.htetoowai.latkwat.core.InputBufferContext
import me.htetoowai.latkwat.core.InputEngine
import me.htetoowai.latkwat.core.KeyCodes
import me.htetoowai.latkwat.core.KeySpec
import me.htetoowai.latkwat.core.KeyboardLayer
import me.htetoowai.latkwat.core.KeyboardLayout
import me.htetoowai.latkwat.core.KeyboardState
import me.htetoowai.latkwat.core.NumberBarMode
import me.htetoowai.latkwat.core.PopupItem
import me.htetoowai.latkwat.core.QuickSwitchPair
import me.htetoowai.latkwat.core.QuickSwitchPolicy
import me.htetoowai.latkwat.core.ShiftState
import me.htetoowai.latkwat.core.SmartPunctuation
import me.htetoowai.latkwat.core.SwitchableLanguageOption
import me.htetoowai.latkwat.engine.en.EnglishAutoCapsPolicy
import me.htetoowai.latkwat.engine.en.EnglishEngine
import me.htetoowai.latkwat.engine.ja.JapaneseEngine
import me.htetoowai.latkwat.engine.ja.MozcKanaCandidateProvider
import me.htetoowai.latkwat.engine.ko.KoreanEngine
import me.htetoowai.latkwat.engine.my.BurmeseEngine
import me.htetoowai.latkwat.handwriting.HandlerDebounceScheduler
import me.htetoowai.latkwat.handwriting.HandwritingLanguage
import me.htetoowai.latkwat.handwriting.HandwritingModelManager
import me.htetoowai.latkwat.handwriting.HandwritingModelRegistry
import me.htetoowai.latkwat.handwriting.HandwritingModelStatus
import me.htetoowai.latkwat.handwriting.HandwritingRecognizerClient
import me.htetoowai.latkwat.handwriting.HandwritingSessionController
import me.htetoowai.latkwat.handwriting.InkStroke
import me.htetoowai.latkwat.handwriting.MlKitHandwritingRecognizerClient
import me.htetoowai.latkwat.languages.LanguagePackManager
import me.htetoowai.latkwat.languages.LanguagePackRegistry
import me.htetoowai.latkwat.languages.LanguagePackStatus
import me.htetoowai.latkwat.languages.LanguagePackStorage
import me.htetoowai.latkwat.languages.SqliteKanjiDictionaryStore
import me.htetoowai.latkwat.prefs.CustomThemeBackdropConfig
import me.htetoowai.latkwat.prefs.CustomThemeColors
import me.htetoowai.latkwat.prefs.CustomThemeRegistry
import me.htetoowai.latkwat.prefs.ImePreferences
import me.htetoowai.latkwat.prefs.KeyCornerRadius
import me.htetoowai.latkwat.prefs.KeyFontSize
import me.htetoowai.latkwat.prefs.KeySpacingPreset
import me.htetoowai.latkwat.prefs.SharedPreferencesImePreferences
import me.htetoowai.latkwat.prefs.ThemeMode
import me.htetoowai.latkwat.settings.SettingsActivity
import me.htetoowai.latkwat.ui.ChangeKeyboardDialog
import me.htetoowai.latkwat.ui.ChangeKeyboardModeItem
import me.htetoowai.latkwat.ui.ClipboardDrawerView
import me.htetoowai.latkwat.ui.CrossWindowBlurCompat
import me.htetoowai.latkwat.ui.CustomBackgroundImageStore
import me.htetoowai.latkwat.ui.ExternalImeFilter
import me.htetoowai.latkwat.ui.HandwritingDownloadPromptView
import me.htetoowai.latkwat.ui.HandwritingPadView
import me.htetoowai.latkwat.ui.ImeContainerView
import me.htetoowai.latkwat.ui.ImeSurfaceMode
import me.htetoowai.latkwat.ui.KeyboardTheme
import me.htetoowai.latkwat.ui.KeyboardView

/**
 * Thin Android [InputMethodService] shell bridging [ImeContainerView] / [KeyboardView],
 * [EngineRegistry], [ImeActionExecutor], and [ImePreferences].
 */
class LatKwatImeService : InputMethodService() {

    private lateinit var preferences: ImePreferences
    private lateinit var registry: EngineRegistry
    private val actionExecutor = ImeActionExecutor()

    private var imeContainerView: ImeContainerView? = null
    private var currentCandidates: List<String> = emptyList()
    private var keyboardState: KeyboardState = KeyboardState()
    private var editorContext: EditorContext = EditorContext()
    private var hasSelection: Boolean = false
    private var suppressPrefRender: Boolean = false
    private var handwritingTrailingSpacePending: Boolean = false
    private val subtypeSyncGuard = SubtypeSyncGuard()
    private val selectionSyncTracker = SelectionSyncTracker()

    private lateinit var handwritingModelManager: HandwritingModelManager
    private lateinit var languagePackManager: LanguagePackManager
    private var kanjiDictionaryStore: SqliteKanjiDictionaryStore? = null
    private var handwritingRecognizer: HandwritingRecognizerClient? = null
    private lateinit var handwritingSession: HandwritingSessionController
    private var surfaceMode: ImeSurfaceMode = ImeSurfaceMode.KEYBOARD
    private var handwritingCheckToken: Long = 0L
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var cachedCustomColors: CustomThemeColors = CustomThemeColors.Default
    private var cachedBackdropConfig: CustomThemeBackdropConfig = CustomThemeBackdropConfig.Default
    private var cachedCustomSpacebarText: String = ""
    private var cachedKeyFontSizePercent: Int = KeyFontSize.DEFAULT_PERCENT
    private var cachedKeySpacingPreset: KeySpacingPreset = KeySpacingPreset.NORMAL
    private var cachedKeyCornerRadiusDp: Int = KeyCornerRadius.DEFAULT_DP
    private var cachedKeyDepthEnabled: Boolean = false
    private var cachedShowKeyBorders: Boolean = true
    private var cachedQuickSwitchPair: QuickSwitchPair = QuickSwitchPair()
    private var cachedBackgroundBitmap: Bitmap? = null
    private var cachedBackgroundBitmapKey: String? = null
    private var backgroundLoadJob: Job? = null
    private var changeKeyboardDialog: Dialog? = null
    private var isCrossWindowBlurEnabled: Boolean = true
    private var crossWindowBlurListener: Consumer<Boolean>? = null
    private var lastDecorFitsSystemWindows: Boolean? = null

    private data class QuickPasteOffer(
        val text: String,
        val expiresAtUptimeMs: Long,
    )

    private var clipboardManager: ClipboardManager? = null
    private lateinit var clipboardHistoryStore: ClipboardHistoryStore
    private var lastObservedSystemClipText: String? = null
    private var quickPasteOffer: QuickPasteOffer? = null
    private val clipboardHandler = Handler(Looper.getMainLooper())
    private val expireQuickPasteRunnable = Runnable { clearQuickPasteOffer() }
    private val primaryClipChangedListener = ClipboardManager.OnPrimaryClipChangedListener {
        observeSystemClipboard(fromStartupSync = false)
    }

    private val handwritingModelListener: (HandwritingLanguage, HandwritingModelStatus) -> Unit =
        { language, status ->
            if (status == HandwritingModelStatus.NotInstalled) {
                handwritingRecognizer?.invalidate(language)
            }
            if (language == activeHandwritingLanguage()) {
                when (surfaceMode) {
                    ImeSurfaceMode.HANDWRITING_PROMPT -> {
                        if (status is HandwritingModelStatus.Installed) {
                            enterHandwritingPad()
                        } else {
                            renderKeyboard()
                        }
                    }

                    ImeSurfaceMode.HANDWRITING_PAD -> {
                        if (status == HandwritingModelStatus.NotInstalled) {
                            clearHandwritingInkAndCandidates()
                            setSurfaceMode(ImeSurfaceMode.HANDWRITING_PROMPT)
                        }
                    }

                    ImeSurfaceMode.CLIPBOARD_DRAWER,
                    ImeSurfaceMode.KEYBOARD,
                    -> Unit
                }
            }
        }

    private val preferenceListener: (String) -> Unit = { key ->
        if (!suppressPrefRender) {
            val disabledActiveEngine = ::registry.isInitialized && when (key) {
                SharedPreferencesImePreferences.KEY_JAPANESE_ENABLED ->
                    !preferences.japaneseEnabled && keyboardState.activeEngineId == "ja"
                SharedPreferencesImePreferences.KEY_KOREAN_ENABLED ->
                    !preferences.koreanEnabled && keyboardState.activeEngineId == "ko"
                else -> false
            }
            if (disabledActiveEngine) {
                val wasHandwriting = surfaceMode != ImeSurfaceMode.KEYBOARD
                clearComposingMirrorAndCandidates(outgoingEngineId = keyboardState.activeEngineId)
                handwritingTrailingSpacePending = false
                selectionSyncTracker.reset()
                dismissChangeKeyboardDialog()
                val fallback = resolveActiveEnabledEngine("en")
                suppressPrefRender = true
                try {
                    preferences.activeEngineId = fallback.id
                } finally {
                    suppressPrefRender = false
                }
                refreshEditorContext()
                keyboardState = fallback.onReset(
                    state = keyboardState.copy(
                        activeEngineId = fallback.id,
                        autoCapitalizeEnabled = preferences.autoCapitalizeEnabled,
                    ),
                    editor = editorContext,
                )
                syncSystemSubtype(fallback.id, fallback.localeTag)
                if (::handwritingSession.isInitialized) {
                    handwritingSession.setLanguage(activeHandwritingLanguage())
                }
                if (wasHandwriting) {
                    exitHandwritingToKeyboard()
                }
            } else if (key == SharedPreferencesImePreferences.KEY_CLIPBOARD_HISTORY_ENABLED) {
                val enabled = preferences.clipboardHistoryEnabled
                if (::clipboardHistoryStore.isInitialized) {
                    clipboardHistoryStore.setHistoryEnabled(enabled)
                    updateDrawerSnapshot(forceRefresh = true)
                }
                if (!enabled) {
                    clearQuickPasteOffer()
                } else {
                    syncQuickPasteBar()
                }
            } else if (PreferenceSyncPolicy.shouldResetComposing(key)) {
                clearComposingMirrorAndCandidates(
                    outgoingEngineId = keyboardState.activeEngineId.takeIf { ::registry.isInitialized },
                )
                imeContainerView?.cancelTransientInteractions()
            }
            applyPreferenceFlags()
            reloadCustomBackgroundBitmapIfNeeded(cachedBackdropConfig)
            renderKeyboard()
        }
    }

    private fun refreshEditorContext() {
        editorContext = EditorContextMapper.map(
            editorInfo = currentInputEditorInfo,
            inputConnection = currentInputConnection,
            autoCapitalizeEnabled = preferences.autoCapitalizeEnabled,
        )
    }

    private fun clearComposingMirrorAndCandidates(outgoingEngineId: String?) {
        if (actionExecutor.composingText.isNotEmpty()) {
            currentInputConnection?.finishComposingText()
        }
        actionExecutor.resetComposingMirror()
        if (::registry.isInitialized) {
            keyboardState = keyboardState.copy(isComposing = false)
        }
        updateCandidates(emptyList())
        if (outgoingEngineId != null && ::registry.isInitialized) {
            registry.get(outgoingEngineId)?.onCursorMoved()
        }
    }

    private val serviceCallbacks = object : ImeActionExecutor.ServiceActionCallbacks {
        override fun onSwitchEngine(targetEngineId: String?) {
            val available = enabledEngines()
            if (available.size == 1 && (targetEngineId == null || targetEngineId == keyboardState.activeEngineId)) {
                switchToSystemNextIme()
                return
            }
            val enabledIds = available.map { it.id }
            val nextId = targetEngineId?.takeIf { registry.get(it) != null && it in enabledIds }
                ?: QuickSwitchPolicy.nextOnQuickTap(
                    currentEngineId = keyboardState.activeEngineId,
                    enabledEngineIds = enabledIds,
                    configuredPair = cachedQuickSwitchPair,
                )
            suppressPrefRender = true
            try {
                preferences.activeEngineId = nextId
            } finally {
                suppressPrefRender = false
            }
            imeContainerView?.cancelTransientInteractions()
            imeContainerView?.clearStatusHint()
            val outgoingEngineId = keyboardState.activeEngineId
            clearComposingMirrorAndCandidates(outgoingEngineId = outgoingEngineId)
            refreshEditorContext()
            val nextEngine = registry.activeEngine(nextId)
            keyboardState = nextEngine.onReset(
                state = keyboardState.copy(
                    activeEngineId = nextEngine.id,
                    burmeseTypingStyle = preferences.burmeseTypingStyle,
                    doubleTapEnabled = preferences.doubleTapEnabled,
                    doubleSpacePeriodEnabled = preferences.doubleSpacePeriodEnabled,
                    autoCapitalizeEnabled = preferences.autoCapitalizeEnabled,
                    activeLayoutIds = keyboardState.activeLayoutIds +
                        ("ja" to preferences.japaneseLayoutId),
                ),
                editor = editorContext,
            )
            handwritingTrailingSpacePending = false
            selectionSyncTracker.reset()
            syncSystemSubtype(nextEngine.id, nextEngine.localeTag)
        }

        override fun onSwitchLayout() {
            val engine = registry.activeEngine(keyboardState.activeEngineId)
            val nextLayoutId = QuickSwitchPolicy.nextLayoutId(engine, keyboardState) ?: return
            if (engine.id == "ja") {
                suppressPrefRender = true
                try {
                    preferences.japaneseLayoutId = nextLayoutId
                } finally {
                    suppressPrefRender = false
                }
            }
            imeContainerView?.cancelTransientInteractions()
            keyboardState = keyboardState.copy(
                activeLayoutIds = keyboardState.activeLayoutIds + (engine.id to nextLayoutId),
            )
        }

        override fun onHideKeyboard() {
            imeContainerView?.cancelTransientInteractions()
            requestHideSelf(0)
        }

        override fun onShowImePicker() {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showInputMethodPicker()
        }

        override fun onShowChangeKeyboardDialog() {
            imeContainerView?.cancelTransientInteractions()
            val token = imeContainerView?.windowToken
                ?: window?.window?.decorView?.windowToken
                ?: window?.window?.attributes?.token
            if (token == null) {
                onShowImePicker()
                return
            }
            dismissChangeKeyboardDialog()
            val engineModes = enabledEngines().map { engine ->
                ChangeKeyboardModeItem.LatKwatEngineMode(
                    engineId = engine.id,
                    title = ExternalImeFilter.dialogTitleForEngine(engine.id, engine.displayName),
                )
            }
            val otherKeyboards = ExternalImeFilter.loadOtherKeyboards(this@LatKwatImeService)
            refreshCrossWindowBlurState()
            val internalModes = if (keyboardState.activeEngineId == "ko") {
                engineModes
            } else {
                engineModes + ChangeKeyboardModeItem.HandwritingMode
            }
            changeKeyboardDialog = ChangeKeyboardDialog.show(
                context = this@LatKwatImeService,
                imeWindowToken = token,
                themeMode = preferences.themeMode,
                internalModes = internalModes,
                activeEngineId = keyboardState.activeEngineId,
                isHandwritingActive = surfaceMode != ImeSurfaceMode.KEYBOARD,
                otherKeyboards = otherKeyboards,
                onSelectEngine = { engineId ->
                    if (surfaceMode != ImeSurfaceMode.KEYBOARD) {
                        exitHandwritingToKeyboard()
                        onSwitchEngine(engineId)
                        renderKeyboard()
                    } else {
                        dispatchEngineKeyEvent(
                            EngineKeyEvent(code = KeyCodes.SWITCH_ENGINE, outputText = engineId),
                        )
                    }
                },
                onSelectHandwriting = {
                    if (surfaceMode == ImeSurfaceMode.KEYBOARD) {
                        openHandwritingSurface()
                    }
                },
                onSelectExternalIme = { imeId ->
                    switchToExternalIme(imeId)
                },
                onDismissed = {
                    changeKeyboardDialog = null
                },
                isCrossWindowBlurEnabled = isCrossWindowBlurEnabled,
            )
        }

        override fun onToggleNumberBar(visible: Boolean) {
            if (visible) imeContainerView?.clearStatusHint()
        }

        override fun onOpenSettings() {
            val intent = Intent(this@LatKwatImeService, SettingsActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP,
                )
            }
            try {
                startActivity(intent)
            } catch (_: RuntimeException) {
                // Ignore if system blocks background activity launch during teardown.
            }
        }

        override fun onToggleHandwriting() {
            if (surfaceMode == ImeSurfaceMode.HANDWRITING_PROMPT ||
                surfaceMode == ImeSurfaceMode.HANDWRITING_PAD
            ) {
                exitHandwritingToKeyboard()
            } else if (keyboardState.activeEngineId != "ko") {
                openHandwritingSurface()
            }
        }

        override fun onToggleClipboardDrawer() {
            if (surfaceMode == ImeSurfaceMode.CLIPBOARD_DRAWER) {
                setSurfaceMode(ImeSurfaceMode.KEYBOARD)
            } else {
                openClipboardDrawer()
            }
        }

        override fun onPasteClipboard() {
            val ic = currentInputConnection
            var pasted = false
            if (ic != null) {
                pasted = try {
                    ic.performContextMenuAction(android.R.id.paste)
                } catch (_: RuntimeException) {
                    false
                }
                if (!pasted) {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    val clipText = try {
                        cm?.primaryClip
                            ?.takeIf { it.itemCount > 0 }
                            ?.getItemAt(0)
                            ?.coerceToText(this@LatKwatImeService)
                            ?.toString()
                    } catch (_: RuntimeException) {
                        null
                    }
                    if (!clipText.isNullOrEmpty()) {
                        ic.commitText(clipText, 1)
                    }
                }
            }
            handwritingTrailingSpacePending = false
            actionExecutor.resetComposingMirror()
            if (keyboardState.isComposing) {
                keyboardState = keyboardState.copy(isComposing = false)
            }
            selectionSyncTracker.reset()
            if (::registry.isInitialized) {
                registry.activeEngine(keyboardState.activeEngineId).onCursorMoved()
            }
            updateCandidates(emptyList())
            clearQuickPasteOffer()
        }
    }

    private val clipboardDrawerCallbacks = object : ClipboardDrawerView.Callbacks {
        override fun onPasteClip(clip: ClipboardClip) {
            commitPastedText(clip.text)
            if (quickPasteOffer?.text == clip.text) {
                clearQuickPasteOffer()
            }
        }

        override fun onTogglePin(clip: ClipboardClip) {
            if (!::clipboardHistoryStore.isInitialized) return
            if (clip.pinned) {
                clipboardHistoryStore.unpinClip(clip.id)
            } else {
                clipboardHistoryStore.pinClip(clip.id)
            }
        }

        override fun onDeleteClip(clip: ClipboardClip) {
            if (!::clipboardHistoryStore.isInitialized) return
            val deleted = clipboardHistoryStore.deleteClip(clip.id)
            if (deleted != null && quickPasteOffer?.text == deleted.text) {
                clearQuickPasteOffer()
            }
        }

        override fun onClearUnpinned() {
            if (!::clipboardHistoryStore.isInitialized) return
            clipboardHistoryStore.clearUnpinned()
            val offered = quickPasteOffer?.text
            if (offered != null && !clipboardHistoryStore.containsText(offered)) {
                clearQuickPasteOffer()
            }
        }

        override fun onCloseClick() {
            setSurfaceMode(ImeSurfaceMode.KEYBOARD)
        }
    }

    private fun dispatchEngineKeyEvent(event: EngineKeyEvent) {
        val engine = registry.activeEngine(keyboardState.activeEngineId)
        val pendingSpace = handwritingTrailingSpacePending
        if (!SmartPunctuation.preservesTrailingSpace(event.code, keyboardState.layer)) {
            handwritingTrailingSpacePending = false
        }
        val buffer = readBufferContext()
        val rawResult = engine.onKey(
            event = event,
            state = keyboardState,
            editor = editorContext,
            buffer = buffer,
        )
        val adjustedActions = SmartPunctuation.prependTrailingSpaceDeleteIfNeeded(
            trailingSpacePending = pendingSpace,
            event = event,
            buffer = buffer,
            actions = rawResult.actions,
        )
        if (adjustedActions !== rawResult.actions) {
            handwritingTrailingSpacePending = false
        }
        applyEngineResult(
            if (adjustedActions === rawResult.actions) rawResult else rawResult.copy(actions = adjustedActions),
        )
    }

    private val viewCallbacks = object : KeyboardView.Callbacks {
        override fun onKeyTap(key: KeySpec, fromPopup: PopupItem?, eventTimeMs: Long) {
            val event = resolveEngineKeyEvent(key, fromPopup, keyboardState.shiftState, eventTimeMs)
            dispatchEngineKeyEvent(event)
        }

        override fun onFlickKey(key: KeySpec, direction: FlickDirection, eventTimeMs: Long) {
            val text = key.flickSpec?.textFor(direction) ?: key.outputText ?: key.label
            if (text.isEmpty()) return
            dispatchEngineKeyEvent(
                EngineKeyEvent(
                    code = text[0].code,
                    outputText = text,
                    isShifted = false,
                    isLongPressSelection = false,
                    eventTimeMs = eventTimeMs,
                    isFlickSelection = true,
                ),
            )
        }

        override fun onLongPressAction(code: Int) {
            dispatchEngineKeyEvent(
                EngineKeyEvent(code = code, eventTimeMs = SystemClock.uptimeMillis()),
            )
        }

        override fun onShiftDoubleTap() {
            dispatchEngineKeyEvent(EngineKeyEvent(code = KeyCodes.SHIFT_LOCK))
        }

        override fun onNumberBarDoubleTap() {
            dispatchEngineKeyEvent(EngineKeyEvent(code = KeyCodes.NUM_BAR_LOCK))
        }

        override fun onBackspaceRepeat(isShifted: Boolean) {
            handwritingTrailingSpacePending = false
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
            handwritingTrailingSpacePending = false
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

    private val handwritingPromptCallbacks = object : HandwritingDownloadPromptView.Callbacks {
        override fun onDownloadClick() {
            handwritingModelManager.download(activeHandwritingLanguage())
        }

        override fun onBackToKeyboardClick() {
            exitHandwritingToKeyboard()
        }
    }

    private val handwritingPadCallbacks = object : HandwritingPadView.Callbacks {
        override fun onStrokeStarted() {
            handwritingSession.onStrokeStarted()
        }

        override fun onStrokeCompleted(stroke: InkStroke, padWidthPx: Float) {
            handwritingSession.addStroke(stroke, padWidthPx)
        }

        override fun onKeyboardToggle() {
            exitHandwritingToKeyboard()
        }

        override fun onSpaceTap() {
            val uncommittedCandidate = handwritingSession.takeUncommittedTopCandidate()
            clearHandwritingInkAndCandidates()
            val textToCommit = if (uncommittedCandidate != null) "$uncommittedCandidate " else " "
            commitHandwritingText(textToCommit, isCandidateCommit = false)
        }

        override fun onSpaceSwipeSwitch() {
            handwritingTrailingSpacePending = false
            clearHandwritingInkAndCandidates()
            serviceCallbacks.onSwitchEngine(null)
            if (keyboardState.activeEngineId == "ko") {
                exitHandwritingToKeyboard()
                renderKeyboard()
            } else {
                handwritingSession.setLanguage(activeHandwritingLanguage())
                renderKeyboard()
                openHandwritingSurface()
            }
        }

        override fun onBackspaceTap() {
            if (handwritingSession.hasActiveStrokes()) {
                handwritingSession.clearActiveStrokes()
                imeContainerView?.handwritingPadView?.clearActiveInk()
            } else {
                handwritingTrailingSpacePending = false
                clearHandwritingInkAndCandidates()
                viewCallbacks.onBackspaceRepeat(isShifted = false)
            }
        }

        override fun onEnterTap() {
            val uncommittedCandidate = handwritingSession.takeUncommittedTopCandidate()
            clearHandwritingInkAndCandidates()
            if (uncommittedCandidate != null) {
                commitHandwritingText(uncommittedCandidate, isCandidateCommit = false)
            }
            dispatchEngineKeyEvent(
                EngineKeyEvent(code = KeyCodes.ENTER, eventTimeMs = SystemClock.uptimeMillis()),
            )
        }
    }

    override fun onCreate() {
        super.onCreate()
        preferences = SharedPreferencesImePreferences(this)
        preferences.registerListener(preferenceListener)
        initCrossWindowBlurTracking()
        val customThemeRepository = CustomThemeRegistry.get(this)
        serviceScope.launch {
            customThemeRepository.customColorsFlow.collect { customColors ->
                cachedCustomColors = customColors
                if (preferences.themeMode == ThemeMode.CUSTOM) {
                    renderKeyboard()
                }
            }
        }
        serviceScope.launch {
            customThemeRepository.customBackdropConfigFlow.collect { backdrop ->
                cachedBackdropConfig = backdrop
                reloadCustomBackgroundBitmapIfNeeded(backdrop)
                if (preferences.themeMode == ThemeMode.CUSTOM) {
                    renderKeyboard()
                }
            }
        }
        serviceScope.launch {
            customThemeRepository.customSpacebarTextFlow.collect { spacebarText ->
                cachedCustomSpacebarText = spacebarText
                if (preferences.themeMode == ThemeMode.CUSTOM) {
                    renderKeyboard()
                }
            }
        }
        serviceScope.launch {
            customThemeRepository.keyFontSizePercentFlow.collect { fontSizePercent ->
                cachedKeyFontSizePercent = fontSizePercent
                renderKeyboard()
            }
        }
        serviceScope.launch {
            customThemeRepository.keySpacingPresetFlow.collect { preset ->
                cachedKeySpacingPreset = preset
                renderKeyboard()
            }
        }
        serviceScope.launch {
            customThemeRepository.keyCornerRadiusDpFlow.collect { radiusDp ->
                cachedKeyCornerRadiusDp = radiusDp
                renderKeyboard()
            }
        }
        serviceScope.launch {
            customThemeRepository.keyDepthEnabledFlow.collect { depthEnabled ->
                cachedKeyDepthEnabled = depthEnabled
                renderKeyboard()
            }
        }
        serviceScope.launch {
            customThemeRepository.showKeyBordersFlow.collect { showBorders ->
                cachedShowKeyBorders = showBorders
                renderKeyboard()
            }
        }
        serviceScope.launch {
            customThemeRepository.quickSwitchPairFlow.collect { pair ->
                cachedQuickSwitchPair = pair
            }
        }
        handwritingModelManager = HandwritingModelRegistry.get(this)
        languagePackManager = LanguagePackRegistry.get(this)
        val packStorage = LanguagePackStorage(File(filesDir, LanguagePackStorage.ROOT_DIR_NAME))
        val jaStore = SqliteKanjiDictionaryStore(packStorage).also { kanjiDictionaryStore = it }
        serviceScope.launch {
            languagePackManager.refresh()
        }
        serviceScope.launch {
            var previousInstalled: Boolean? = null
            languagePackManager.items.collect { items ->
                val jaStatus = items.firstOrNull {
                    it.manifest.id == SqliteKanjiDictionaryStore.DEFAULT_PACK_ID
                }?.status
                val isInstalled = jaStatus is LanguagePackStatus.Installed
                if (isInstalled != previousInstalled) {
                    previousInstalled = isInstalled
                    withContext(Dispatchers.IO) {
                        if (isInstalled) {
                            jaStore.reload()
                        } else {
                            jaStore.close()
                        }
                    }
                }
            }
        }
        registry = EngineRegistry(
            listOf(
                EnglishEngine(),
                BurmeseEngine(),
                JapaneseEngine(MozcKanaCandidateProvider(jaStore)),
                KoreanEngine(),
            ),
        )
        keyboardState = KeyboardState(
            activeEngineId = resolveActiveEnabledEngine(preferences.activeEngineId).id,
            numberBarMode = NumberBarMode.OFF,
            burmeseTypingStyle = preferences.burmeseTypingStyle,
            doubleTapEnabled = preferences.doubleTapEnabled,
            doubleSpacePeriodEnabled = preferences.doubleSpacePeriodEnabled,
            autoCapitalizeEnabled = preferences.autoCapitalizeEnabled,
        )
        val recognizer = MlKitHandwritingRecognizerClient().also { handwritingRecognizer = it }
        handwritingSession = HandwritingSessionController(
            recognizer = recognizer,
            scheduler = HandlerDebounceScheduler(),
            initialAutoShiftDelayMs = preferences.handwritingAutoShiftDelay.delayMs,
            initialLanguage = activeHandwritingLanguage(),
            onStateChanged = { sessionState ->
                if (surfaceMode == ImeSurfaceMode.HANDWRITING_PAD) {
                    updateCandidates(sessionState.candidates)
                }
            },
            onShiftStrokesToGhost = {
                if (surfaceMode == ImeSurfaceMode.HANDWRITING_PAD) {
                    imeContainerView?.handwritingPadView?.slideActiveStrokesToGhost()
                }
            },
            onAutoCommit = { event ->
                if (surfaceMode == ImeSurfaceMode.HANDWRITING_PAD) {
                    commitHandwritingText(event.commitText, isCandidateCommit = true)
                }
            },
        )
        handwritingModelManager.addListener(handwritingModelListener)
        clipboardHistoryStore = ClipboardHistoryRegistry.get(this)
        clipboardHistoryStore.setHistoryEnabled(preferences.clipboardHistoryEnabled)
        serviceScope.launch {
            clipboardHistoryStore.snapshot.collect { snap ->
                imeContainerView?.updateClipboardState(
                    snapshot = snap,
                    historyEnabled = preferences.clipboardHistoryEnabled,
                    forceRefresh = surfaceMode == ImeSurfaceMode.CLIPBOARD_DRAWER,
                )
            }
        }
        clipboardManager = (getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)?.also { cm ->
            cm.addPrimaryClipChangedListener(primaryClipChangedListener)
        }
    }

    override fun onCreateInputView(): View {
        val container = ImeContainerView(this).apply {
            keyboardView.callbacks = viewCallbacks
            handwritingPromptView.callbacks = handwritingPromptCallbacks
            handwritingPadView.callbacks = handwritingPadCallbacks
            clipboardDrawerView.callbacks = clipboardDrawerCallbacks
            onCandidateSelected = ::handleCandidateSelected
            onQuickPasteSelected = ::handleQuickPasteSelected
            onNumberBarDigitTap = { digit ->
                keyboardView.resetNumberBarTapState()
                viewCallbacks.onKeyTap(digit, null, SystemClock.uptimeMillis())
            }
        }
        imeContainerView = container
        lastDecorFitsSystemWindows = null
        container.setSurfaceMode(surfaceMode)
        applyPreferenceFlags()
        renderKeyboard()
        updateDrawerSnapshot(forceRefresh = true)
        container.setCandidates(currentCandidates)
        syncQuickPasteBar()
        return container
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        exitHandwritingToKeyboard()
        imeContainerView?.cancelTransientInteractions()
        imeContainerView?.clearStatusHint()
        actionExecutor.resetComposingMirror()
        updateCandidates(emptyList())
        subtypeSyncGuard.clear()
        val initialCursor = if (info != null && info.initialSelStart == info.initialSelEnd && info.initialSelEnd >= 0) {
            info.initialSelEnd
        } else {
            -1
        }
        selectionSyncTracker.reset(initialCursor)
        hasSelection = false
        handwritingTrailingSpacePending = false

        editorContext = EditorContextMapper.map(
            editorInfo = info,
            inputConnection = currentInputConnection,
            autoCapitalizeEnabled = preferences.autoCapitalizeEnabled,
        )
        val engine = resolveActiveEnabledEngine(preferences.activeEngineId)
        keyboardState = engine.onReset(
            state = keyboardState.copy(
                activeEngineId = engine.id,
                numberBarMode = NumberBarMode.OFF,
                burmeseTypingStyle = preferences.burmeseTypingStyle,
                doubleTapEnabled = preferences.doubleTapEnabled,
                doubleSpacePeriodEnabled = preferences.doubleSpacePeriodEnabled,
                autoCapitalizeEnabled = preferences.autoCapitalizeEnabled,
            ),
            editor = editorContext,
        )
        applyPreferenceFlags()
        observeSystemClipboard(fromStartupSync = true)
        renderKeyboard()
        syncQuickPasteBar()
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
        var needsRender = false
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
                handwritingTrailingSpacePending = false
                actionExecutor.resetComposingMirror()
                updateCandidates(emptyList())
                activeEngine.onCursorMoved()
                if (keyboardState.isComposing) {
                    keyboardState = keyboardState.copy(isComposing = false)
                    needsRender = true
                }
                if (::handwritingSession.isInitialized) {
                    handwritingSession.invalidateLastCommit()
                }
                imeContainerView?.cancelTransientInteractions()
            }

            SelectionSyncTracker.UpdateEffect.FINISH_COMPOSING_AND_CURSOR_MOVED -> {
                handwritingTrailingSpacePending = false
                currentInputConnection?.finishComposingText()
                actionExecutor.resetComposingMirror()
                updateCandidates(emptyList())
                activeEngine.onCursorMoved()
                if (keyboardState.isComposing) {
                    keyboardState = keyboardState.copy(isComposing = false)
                    needsRender = true
                }
                if (::handwritingSession.isInitialized) {
                    handwritingSession.invalidateLastCommit()
                }
                imeContainerView?.cancelTransientInteractions()
            }

            SelectionSyncTracker.UpdateEffect.CURSOR_MOVED -> {
                handwritingTrailingSpacePending = false
                activeEngine.onCursorMoved()
                if (keyboardState.isComposing) {
                    keyboardState = keyboardState.copy(isComposing = false)
                    needsRender = true
                }
                if (::handwritingSession.isInitialized) {
                    handwritingSession.invalidateLastCommit()
                }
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
            val shouldCap = if (!preferences.autoCapitalizeEnabled) {
                false
            } else {
                val platformCaps = (currentInputConnection?.getCursorCapsMode(info.inputType) ?: 0) != 0
                val beforeCursor = currentInputConnection?.getTextBeforeCursor(64, 0)?.toString()
                EnglishAutoCapsPolicy.shouldAutoCapitalize(
                    enabled = true,
                    editor = editorContext.copy(autoCapsMode = platformCaps),
                    textBeforeCursor = beforeCursor,
                )
            }
            val targetShift = if (shouldCap) ShiftState.SHIFTED else ShiftState.OFF
            if (keyboardState.shiftState != targetShift) {
                keyboardState = keyboardState.copy(shiftState = targetShift)
                needsRender = true
            }
        }
        if (needsRender) {
            renderKeyboard()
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
        if (target.id == "ja" && !preferences.japaneseEnabled) return
        if (target.id == "ko" && !preferences.koreanEnabled) return
        if (!subtypeSyncGuard.shouldApplyCallback(target.id, keyboardState.activeEngineId, SystemClock.uptimeMillis())) {
            return
        }

        clearComposingMirrorAndCandidates(outgoingEngineId = keyboardState.activeEngineId)
        selectionSyncTracker.reset()
        imeContainerView?.clearStatusHint()
        imeContainerView?.cancelTransientInteractions()

        suppressPrefRender = true
        try {
            preferences.activeEngineId = target.id
        } finally {
            suppressPrefRender = false
        }
        refreshEditorContext()
        keyboardState = target.onReset(
            state = keyboardState.copy(
                activeEngineId = target.id,
                numberBarMode = if (keyboardState.numberBarMode == NumberBarMode.LOCKED) {
                    NumberBarMode.LOCKED
                } else {
                    NumberBarMode.OFF
                },
                burmeseTypingStyle = preferences.burmeseTypingStyle,
                doubleTapEnabled = preferences.doubleTapEnabled,
                doubleSpacePeriodEnabled = preferences.doubleSpacePeriodEnabled,
                autoCapitalizeEnabled = preferences.autoCapitalizeEnabled,
            ),
            editor = editorContext,
        )
        applyPreferenceFlags()
        handwritingTrailingSpacePending = false
        if (surfaceMode == ImeSurfaceMode.HANDWRITING_PAD || surfaceMode == ImeSurfaceMode.HANDWRITING_PROMPT) {
            clearHandwritingInkAndCandidates()
            if (keyboardState.activeEngineId == "ko") {
                exitHandwritingToKeyboard()
                renderKeyboard()
            } else {
                handwritingSession.setLanguage(activeHandwritingLanguage())
                renderKeyboard()
                openHandwritingSurface()
            }
        } else {
            renderKeyboard()
        }
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        dismissChangeKeyboardDialog()
        handwritingTrailingSpacePending = false
        exitHandwritingToKeyboard()
        imeContainerView?.cancelTransientInteractions()
        imeContainerView?.clearStatusHint()
        actionExecutor.resetComposingMirror()
        selectionSyncTracker.reset()
        keyboardState = keyboardState.copy(numberBarMode = NumberBarMode.OFF)
        updateCandidates(emptyList())
        hasSelection = false
        super.onFinishInputView(finishingInput)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        imeContainerView?.cancelTransientInteractions()
        renderKeyboard()
    }

    override fun onConfigureWindow(
        win: Window,
        isFullscreen: Boolean,
        isCandidatesOnly: Boolean,
    ) {
        super.onConfigureWindow(win, isFullscreen, isCandidatesOnly)
        if (!::preferences.isInitialized) return
        val (effectiveThemeMode, theme) = resolveCurrentTheme()
        applyImeWindowStyle(
            imeWindow = win,
            anchorView = imeContainerView ?: win.decorView,
            effectiveThemeMode = effectiveThemeMode,
            theme = theme,
            isFullscreen = isFullscreen,
        )
    }

    override fun onDestroy() {
        dismissChangeKeyboardDialog()
        clipboardHandler.removeCallbacks(expireQuickPasteRunnable)
        clipboardManager?.removePrimaryClipChangedListener(primaryClipChangedListener)
        clipboardManager = null
        serviceScope.cancel()
        backgroundLoadJob = null
        cachedBackgroundBitmap = null
        cachedBackgroundBitmapKey = null
        if (::handwritingModelManager.isInitialized) {
            handwritingModelManager.removeListener(handwritingModelListener)
        }
        if (::handwritingSession.isInitialized) {
            handwritingSession.cancelPending()
        }
        handwritingRecognizer?.close()
        handwritingRecognizer = null
        kanjiDictionaryStore?.close()
        kanjiDictionaryStore = null
        imeContainerView?.cancelTransientInteractions()
        imeContainerView = null
        lastDecorFitsSystemWindows = null
        unregisterCrossWindowBlurTracking()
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

    private fun handleCandidateSelected(candidate: String) {
        if (surfaceMode == ImeSurfaceMode.HANDWRITING_PAD) {
            val replacement = handwritingSession.replaceLastCommit(candidate)
            if (replacement != null) {
                replaceHandwritingCommittedText(
                    deleteBeforeCursor = replacement.deleteBeforeCursor,
                    replacementText = replacement.commitText,
                )
            } else {
                val commit = HandwritingSessionController.formatCommitText(activeHandwritingLanguage(), candidate)
                clearHandwritingInkAndCandidates()
                commitHandwritingText(commit, isCandidateCommit = true)
            }
            return
        }
        handwritingTrailingSpacePending = false
        val engine = registry.activeEngine(keyboardState.activeEngineId)
        val result = engine.onCandidateSelected(
            candidate = candidate,
            state = keyboardState,
            editor = editorContext,
            buffer = readBufferContext(),
        )
        applyEngineResult(result)
    }

    private fun activeHandwritingLanguage(): HandwritingLanguage =
        HandwritingLanguage.fromEngineId(keyboardState.activeEngineId)

    private fun openHandwritingSurface() {
        if (actionExecutor.composingText.isNotEmpty()) {
            currentInputConnection?.finishComposingText()
        }
        actionExecutor.resetComposingMirror()
        selectionSyncTracker.reset()
        registry.activeEngine(keyboardState.activeEngineId).onCursorMoved()
        keyboardState = keyboardState.copy(isComposing = false)
        imeContainerView?.clearStatusHint()
        updateCandidates(emptyList())

        val lang = activeHandwritingLanguage()
        handwritingSession.setLanguage(lang)
        imeContainerView?.handwritingPadView?.clearAllInk()

        val cached = handwritingModelManager.getCachedStatus(lang)
        if (cached is HandwritingModelStatus.Installed) {
            enterHandwritingPad()
        } else if (cached != HandwritingModelStatus.Unknown) {
            setSurfaceMode(ImeSurfaceMode.HANDWRITING_PROMPT)
        }

        val token = ++handwritingCheckToken
        handwritingModelManager.checkStatus(lang) { status ->
            if (token != handwritingCheckToken || lang != activeHandwritingLanguage()) {
                return@checkStatus
            }
            if (status is HandwritingModelStatus.Installed) {
                enterHandwritingPad()
            } else {
                setSurfaceMode(ImeSurfaceMode.HANDWRITING_PROMPT)
            }
        }
    }

    private fun enterHandwritingPad() {
        clearHandwritingInkAndCandidates()
        setSurfaceMode(ImeSurfaceMode.HANDWRITING_PAD)
    }

    private fun exitHandwritingToKeyboard() {
        handwritingCheckToken++
        clearHandwritingInkAndCandidates()
        imeContainerView?.clearStatusHint()
        setSurfaceMode(ImeSurfaceMode.KEYBOARD)
    }

    private fun setSurfaceMode(mode: ImeSurfaceMode) {
        surfaceMode = mode
        imeContainerView?.setSurfaceMode(mode)
        syncQuickPasteBar()
        renderKeyboard()
    }

    private fun openClipboardDrawer() {
        handwritingCheckToken++
        clearHandwritingInkAndCandidates()
        finishComposingBeforePaste()
        imeContainerView?.clearStatusHint()
        updateDrawerSnapshot(forceRefresh = true)
        setSurfaceMode(ImeSurfaceMode.CLIPBOARD_DRAWER)
    }

    private fun updateDrawerSnapshot(forceRefresh: Boolean) {
        if (!::clipboardHistoryStore.isInitialized || !::preferences.isInitialized) return
        imeContainerView?.updateClipboardState(
            snapshot = clipboardHistoryStore.currentSnapshot(),
            historyEnabled = preferences.clipboardHistoryEnabled,
            forceRefresh = forceRefresh,
        )
    }

    private fun handleQuickPasteSelected(text: String) {
        commitPastedText(text)
        clearQuickPasteOffer()
    }

    private fun observeSystemClipboard(fromStartupSync: Boolean) {
        if (!::clipboardHistoryStore.isInitialized || !::preferences.isInitialized) return
        if (!preferences.clipboardHistoryEnabled) {
            clearQuickPasteOffer()
            return
        }
        val cm = clipboardManager ?: (getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
        val clip = try {
            cm?.primaryClip
        } catch (_: RuntimeException) {
            return
        }
        if (ClipboardSensitivityFilter.isClipSensitive(clip)) {
            clearQuickPasteOffer()
            return
        }
        val clipText = ClipboardSensitivityFilter.extractNonSensitiveClipText(this, clip) ?: return
        if (fromStartupSync) {
            if (clipText == lastObservedSystemClipText) return
            val baselineKnownInStore = lastObservedSystemClipText == null &&
                clipboardHistoryStore.containsText(clipText)
            lastObservedSystemClipText = clipText
            if (baselineKnownInStore) return
        } else {
            lastObservedSystemClipText = clipText
        }

        val captured = clipboardHistoryStore.captureClip(
            rawText = clipText,
            isSensitive = false,
            historyEnabled = true,
        ) ?: return
        showQuickPasteOffer(captured.text)
    }

    private fun showQuickPasteOffer(text: String) {
        clipboardHandler.removeCallbacks(expireQuickPasteRunnable)
        quickPasteOffer = QuickPasteOffer(
            text = text,
            expiresAtUptimeMs = SystemClock.uptimeMillis() + ClipboardHistoryBounds.QUICK_PASTE_WINDOW_MS,
        )
        clipboardHandler.postDelayed(expireQuickPasteRunnable, ClipboardHistoryBounds.QUICK_PASTE_WINDOW_MS)
        syncQuickPasteBar()
    }

    private fun clearQuickPasteOffer() {
        clipboardHandler.removeCallbacks(expireQuickPasteRunnable)
        if (quickPasteOffer != null) {
            quickPasteOffer = null
            syncQuickPasteBar()
        } else {
            imeContainerView?.setQuickPasteClip(null)
        }
    }

    private fun syncQuickPasteBar() {
        val offer = quickPasteOffer
        val nowUptime = SystemClock.uptimeMillis()
        if (offer != null && nowUptime >= offer.expiresAtUptimeMs) {
            clipboardHandler.removeCallbacks(expireQuickPasteRunnable)
            quickPasteOffer = null
        }
        val activeOffer = quickPasteOffer
        val visibleText = if (
            activeOffer != null &&
            nowUptime < activeOffer.expiresAtUptimeMs &&
            ::preferences.isInitialized &&
            preferences.clipboardHistoryEnabled &&
            surfaceMode == ImeSurfaceMode.KEYBOARD &&
            !keyboardState.numberBarVisible
        ) {
            activeOffer.text
        } else {
            null
        }
        imeContainerView?.setQuickPasteClip(visibleText)
    }

    private fun finishComposingBeforePaste() {
        if (actionExecutor.composingText.isNotEmpty()) {
            currentInputConnection?.finishComposingText()
        }
        actionExecutor.resetComposingMirror()
        selectionSyncTracker.reset()
        if (::registry.isInitialized) {
            registry.activeEngine(keyboardState.activeEngineId).onCursorMoved()
        }
        if (keyboardState.isComposing) {
            keyboardState = keyboardState.copy(isComposing = false)
        }
        updateCandidates(emptyList())
    }

    private fun commitPastedText(text: String) {
        if (text.isEmpty()) return
        handwritingTrailingSpacePending = false
        val hadComposing = actionExecutor.composingText.isNotEmpty()
        val actions = buildList {
            if (hadComposing) add(InputAction.FinishComposingText)
            add(InputAction.CommitText(text))
        }
        selectionSyncTracker.recordLocalActions(
            actions = actions,
            composingBefore = actionExecutor.composingText,
            hasSelectionBefore = hasSelection,
        )
        val ic = currentInputConnection
        if (ic != null) {
            ic.beginBatchEdit()
            try {
                if (hadComposing) {
                    ic.finishComposingText()
                }
                ic.commitText(text, 1)
            } finally {
                ic.endBatchEdit()
            }
        }
        actionExecutor.resetComposingMirror()
        val wasComposing = keyboardState.isComposing
        if (wasComposing) {
            keyboardState = keyboardState.copy(isComposing = false)
        }
        if (::registry.isInitialized) {
            registry.activeEngine(keyboardState.activeEngineId).onCursorMoved()
        }
        updateCandidates(emptyList())
        if (wasComposing) {
            renderKeyboard()
        }
    }

    private fun clearHandwritingInkAndCandidates() {
        if (::handwritingSession.isInitialized) {
            handwritingSession.clear()
        }
        imeContainerView?.handwritingPadView?.clearAllInk()
        updateCandidates(emptyList())
    }

    private fun commitHandwritingText(
        text: String,
        isCandidateCommit: Boolean = false,
    ) {
        handwritingTrailingSpacePending = isCandidateCommit && text.endsWith(" ")
        selectionSyncTracker.recordLocalActions(
            actions = listOf(InputAction.CommitText(text)),
            composingBefore = "",
            hasSelectionBefore = hasSelection,
        )
        currentInputConnection?.commitText(text, 1)
        registry.activeEngine(keyboardState.activeEngineId).onCursorMoved()
    }

    private fun replaceHandwritingCommittedText(
        deleteBeforeCursor: Int,
        replacementText: String,
    ) {
        handwritingTrailingSpacePending = replacementText.endsWith(" ")
        selectionSyncTracker.recordLocalActions(
            actions = listOf(
                InputAction.DeleteSurroundingText(beforeLength = deleteBeforeCursor, afterLength = 0),
                InputAction.CommitText(replacementText),
            ),
            composingBefore = "",
            hasSelectionBefore = hasSelection,
        )
        val ic = currentInputConnection
        if (ic != null) {
            ic.beginBatchEdit()
            try {
                if (deleteBeforeCursor > 0) {
                    ic.deleteSurroundingText(deleteBeforeCursor, 0)
                }
                ic.commitText(replacementText, 1)
            } finally {
                ic.endBatchEdit()
            }
        }
        registry.activeEngine(keyboardState.activeEngineId).onCursorMoved()
    }

    private fun updateCandidates(candidates: List<String>) {
        currentCandidates = candidates
        imeContainerView?.setCandidates(candidates)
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
        updateCandidates(result.candidates)
        actionExecutor.execute(
            actions = result.actions,
            inputConnection = currentInputConnection,
            callbacks = serviceCallbacks,
        )
        if (keyboardState != previousState) {
            syncQuickPasteBar()
            renderKeyboard()
        }
    }

    private fun applyPreferenceFlags() {
        keyboardState = PreferenceSyncPolicy.applyPreferences(keyboardState, preferences)
        if (::handwritingSession.isInitialized) {
            handwritingSession.setAutoShiftDelayMs(preferences.handwritingAutoShiftDelay.delayMs)
        }
        imeContainerView?.applyFeedbackPreferences(
            hapticEnabled = preferences.hapticEnabled,
            soundEnabled = preferences.soundEnabled,
        )
    }

    private fun resolveCurrentTheme(): Pair<ThemeMode, KeyboardTheme> {
        refreshCrossWindowBlurState()
        val effectiveThemeMode = preferences.themeMode.resolveForApi()
        val theme = KeyboardTheme.fromConfiguration(
            configuration = resources.configuration,
            themeMode = effectiveThemeMode,
            customColors = cachedCustomColors,
            isCrossWindowBlurEnabled = isCrossWindowBlurEnabled,
            frostedOpacityPercent = preferences.frostedOpacityPercent,
            customBackdropConfig = cachedBackdropConfig,
            keyCornerRadiusDp = cachedKeyCornerRadiusDp,
        )
        return effectiveThemeMode to theme
    }

    private fun applyImeWindowStyle(
        imeWindow: Window,
        anchorView: View,
        effectiveThemeMode: ThemeMode,
        theme: KeyboardTheme,
        isFullscreen: Boolean,
    ) {
        if (lastDecorFitsSystemWindows != isFullscreen) {
            lastDecorFitsSystemWindows = isFullscreen
            WindowCompat.setDecorFitsSystemWindows(imeWindow, isFullscreen)
            imeContainerView?.let(ViewCompat::requestApplyInsets)
        }
        @Suppress("DEPRECATION")
        imeWindow.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            imeWindow.isNavigationBarContrastEnforced = false
        }
        WindowCompat.getInsetsController(imeWindow, anchorView).isAppearanceLightNavigationBars =
            theme.isLightBackground()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val customBlurActive = effectiveThemeMode == ThemeMode.CUSTOM &&
                !cachedBackdropConfig.hasImage &&
                cachedBackdropConfig.blurEnabled &&
                isCrossWindowBlurEnabled
            val blurActive = (effectiveThemeMode.isFrosted && isCrossWindowBlurEnabled) || customBlurActive
            val blurRadiusPx =
                (KeyboardTheme.FROSTED_BLUR_RADIUS_DP * resources.displayMetrics.density).roundToInt()
            CrossWindowBlurCompat.applyImeWindowBlur(
                window = imeWindow,
                blurEnabled = blurActive,
                blurRadiusPx = blurRadiusPx,
            )
        }
    }

    private fun reloadCustomBackgroundBitmapIfNeeded(backdrop: CustomThemeBackdropConfig) {
        val customThemeActive = preferences.themeMode == ThemeMode.CUSTOM
        val path = if (customThemeActive) backdrop.imagePath?.takeIf { it.isNotBlank() } else null
        if (path == null) {
            backgroundLoadJob?.cancel()
            cachedBackgroundBitmapKey = null
            cachedBackgroundBitmap = null
            return
        }
        val key = "$path:${backdrop.blurEnabled}"
        if (cachedBackgroundBitmapKey == key &&
            (cachedBackgroundBitmap != null || backgroundLoadJob?.isActive == true)
        ) {
            return
        }
        cachedBackgroundBitmapKey = key
        cachedBackgroundBitmap = null
        backgroundLoadJob?.cancel()
        backgroundLoadJob = serviceScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                CustomBackgroundImageStore.loadBitmap(
                    imagePath = path,
                    blur = backdrop.blurEnabled,
                )
            }
            if (cachedBackgroundBitmapKey == key) {
                cachedBackgroundBitmap = loaded
                if (preferences.themeMode == ThemeMode.CUSTOM) {
                    renderKeyboard()
                }
            }
        }
    }

    private fun renderKeyboard() {
        val container = imeContainerView ?: return
        val (effectiveThemeMode, theme) = resolveCurrentTheme()
        val engine = registry.activeEngine(keyboardState.activeEngineId)
        val layout = injectHoldGlobePopups(engine.getLayout(keyboardState, editorContext))
        val hwLang = activeHandwritingLanguage()
        val activeBitmap = if (effectiveThemeMode == ThemeMode.CUSTOM && cachedBackdropConfig.hasImage) {
            cachedBackgroundBitmap
        } else {
            null
        }
        container.updateState(
            layout = layout,
            state = keyboardState,
            editorContext = editorContext,
            theme = theme,
            heightPreset = preferences.keyboardHeightPreset,
            keyFontSizePercent = cachedKeyFontSizePercent,
            keySpacingPreset = cachedKeySpacingPreset,
            showKeyBorders = cachedShowKeyBorders,
            keyDepthEnabled = cachedKeyDepthEnabled,
            bottomPaddingDp = preferences.keyboardBottomPaddingDp,
            backdropConfig = cachedBackdropConfig,
            backgroundBitmap = activeBitmap,
            customSpacebarText = if (effectiveThemeMode == ThemeMode.CUSTOM) cachedCustomSpacebarText else "",
            handwritingLanguage = hwLang,
            handwritingModelStatus = handwritingModelManager.getCachedStatus(hwLang),
        )
        window?.window?.let { imeWindow ->
            applyImeWindowStyle(
                imeWindow = imeWindow,
                anchorView = container,
                effectiveThemeMode = effectiveThemeMode,
                theme = theme,
                isFullscreen = isFullscreenMode,
            )
        }
    }

    private fun initCrossWindowBlurTracking() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        refreshCrossWindowBlurState()
        val listener = Consumer<Boolean> { enabled ->
            if (crossWindowBlurListener == null) return@Consumer
            if (isCrossWindowBlurEnabled != enabled) {
                isCrossWindowBlurEnabled = enabled
                renderKeyboard()
            }
        }
        crossWindowBlurListener = CrossWindowBlurCompat.registerListener(this, listener)
    }

    private fun refreshCrossWindowBlurState() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            isCrossWindowBlurEnabled = CrossWindowBlurCompat.isBlurEnabled(this)
        }
    }

    private fun unregisterCrossWindowBlurTracking() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        CrossWindowBlurCompat.unregisterListener(this, crossWindowBlurListener)
        crossWindowBlurListener = null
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

    private fun enabledEngines(): List<InputEngine> =
        registry.all().filter { engine ->
            when (engine.id) {
                "ja" -> preferences.japaneseEnabled
                "ko" -> preferences.koreanEnabled
                else -> true
            }
        }

    private fun resolveActiveEnabledEngine(requestedId: String): InputEngine {
        val enabled = enabledEngines()
        return enabled.firstOrNull { it.id == requestedId }
            ?: enabled.firstOrNull()
            ?: registry.activeEngine(requestedId)
    }

    private fun buildEnabledLanguageOptions(): List<SwitchableLanguageOption> =
        enabledEngines().map { engine ->
            SwitchableLanguageOption(
                engineId = engine.id,
                displayName = ExternalImeFilter.dialogTitleForEngine(engine.id, engine.displayName),
                shortLabel = QuickSwitchPolicy.shortLabelForEngine(engine.id, engine.displayName),
            )
        }

    private fun injectHoldGlobePopups(layout: KeyboardLayout): KeyboardLayout {
        val options = buildEnabledLanguageOptions()
        if (options.isEmpty()) return layout
        val globePopups = options.map { option ->
            PopupItem(
                code = KeyCodes.SWITCH_ENGINE,
                label = option.shortLabel,
                outputText = option.engineId,
            )
        }
        val updatedRows = layout.rows.map { row ->
            var modified = false
            val updatedKeys = row.keys.map { key ->
                if (key.code == KeyCodes.GLOBE) {
                    modified = true
                    key.copy(
                        popupItems = globePopups,
                        longPressCode = null,
                    )
                } else {
                    key
                }
            }
            if (modified) row.copy(keys = updatedKeys) else row
        }
        return layout.copy(rows = updatedRows)
    }

    private fun dismissChangeKeyboardDialog() {
        val dialog = changeKeyboardDialog ?: return
        changeKeyboardDialog = null
        try {
            if (dialog.isShowing) {
                dialog.dismiss()
            }
        } catch (_: IllegalArgumentException) {
            // Ignore if window was already detached.
        }
    }

    private fun switchToExternalIme(imeId: String) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                switchInputMethod(imeId)
            } else {
                val token = window?.window?.attributes?.token ?: return
                @Suppress("DEPRECATION")
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                @Suppress("DEPRECATION")
                imm?.setInputMethod(token, imeId)
            }
        } catch (_: RuntimeException) {
            // Ignore if system rejects switching during teardown.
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
    private var lastComposingCursorOffset: Int = -1
    private val pendingExpectedCursors = ArrayDeque<Int>()

    fun reset(initialCursor: Int = -1) {
        lastObservedSelEnd = initialCursor
        lastComposingCursorOffset = -1
        pendingExpectedCursors.clear()
    }

    fun recordLocalActions(
        actions: List<InputAction>,
        composingBefore: String,
        hasSelectionBefore: Boolean,
    ) {
        if (hasSelectionBefore) {
            pendingExpectedCursors.clear()
            lastComposingCursorOffset = -1
            return
        }
        val base = pendingExpectedCursors.lastOrNull() ?: lastObservedSelEnd
        if (base < 0) return

        var cur = base
        var composingLen = composingBefore.length
        var curComposingOffset = if (composingLen == 0) {
            0
        } else if (lastComposingCursorOffset in 0..composingLen) {
            lastComposingCursorOffset
        } else {
            composingLen
        }
        var mutated = false

        for (action in actions) {
            when (action) {
                is InputAction.SetComposingText -> {
                    val spanStart = (cur - curComposingOffset).coerceAtLeast(0)
                    val nextOffset = if (action.composingCursorIndex in 0..action.text.length) {
                        action.composingCursorIndex
                    } else {
                        action.text.length
                    }
                    cur = spanStart + nextOffset
                    composingLen = action.text.length
                    curComposingOffset = nextOffset
                    mutated = true
                }

                InputAction.FinishComposingText -> {
                    composingLen = 0
                    curComposingOffset = 0
                }

                is InputAction.DeleteSurroundingText -> {
                    cur = (cur - action.beforeLength).coerceAtLeast(0)
                    mutated = true
                }

                is InputAction.CommitText -> {
                    val spanStart = (cur - curComposingOffset).coerceAtLeast(0)
                    cur = spanStart + action.text.length
                    composingLen = 0
                    curComposingOffset = 0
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
            lastComposingCursorOffset = if (composingLen == 0) -1 else curComposingOffset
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
            lastComposingCursorOffset = -1
            return UpdateEffect.CLEAR_COMPOSING_AND_CURSOR_MOVED
        }

        if (composingActive &&
            (newSelStart != newSelEnd ||
                newSelStart < candidatesStart ||
                newSelStart > candidatesEnd ||
                (candidatesEnd >= 0 && newSelStart != candidatesEnd && !matchedLocal))
        ) {
            pendingExpectedCursors.clear()
            lastComposingCursorOffset = -1
            return UpdateEffect.FINISH_COMPOSING_AND_CURSOR_MOVED
        }

        if (newSelStart != newSelEnd) {
            pendingExpectedCursors.clear()
            lastComposingCursorOffset = -1
            return UpdateEffect.CURSOR_MOVED
        }

        if (!matchedLocal && !wasUninitialized && (oldSelStart != newSelStart || oldSelEnd != newSelEnd)) {
            pendingExpectedCursors.clear()
            lastComposingCursorOffset = -1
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
            key == SharedPreferencesImePreferences.KEY_DOUBLE_TAP_ENABLED ||
            key == SharedPreferencesImePreferences.KEY_JAPANESE_LAYOUT_ID

    fun applyPreferences(
        state: KeyboardState,
        preferences: ImePreferences,
    ): KeyboardState = state.copy(
        burmeseTypingStyle = preferences.burmeseTypingStyle,
        doubleTapEnabled = preferences.doubleTapEnabled,
        doubleSpacePeriodEnabled = preferences.doubleSpacePeriodEnabled,
        autoCapitalizeEnabled = preferences.autoCapitalizeEnabled,
        activeLayoutIds = state.activeLayoutIds +
            ("ja" to ImePreferences.normalizeJapaneseLayoutId(preferences.japaneseLayoutId)),
    )
}
