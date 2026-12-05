package me.htetoowai.latkwat.core

/** Read-only snapshot of the current composing buffer and text preceding the cursor. */
data class InputBufferContext(
    val composingText: String = "",
    val textBeforeCursor: String = "",
    val hasSelection: Boolean = false,
)

/** Normalized key input event passed to an [InputEngine]. */
data class EngineKeyEvent(
    val code: Int,
    val outputText: String? = null,
    val isShifted: Boolean = false,
    val isLongPressSelection: Boolean = false,
    val doubleTapCode: Int? = null,
    val eventTimeMs: Long = 0L,
    val isFlickSelection: Boolean = false,
)

/** Pure result returned by [InputEngine] key/backspace handlers. */
data class EngineResult(
    val actions: List<InputAction>,
    val nextState: KeyboardState,
    val candidates: List<String> = emptyList(),
)

/** Pluggable pure-Kotlin script/language engine contract. */
interface InputEngine {
    val id: String
    val displayName: String
    val localeTag: String
    val supportsAutoCaps: Boolean get() = false
    val numberBarDigits: List<KeySpec>

    /** Supported layout variants for this language (empty or single-element disables switcher). */
    fun supportedLayouts(): List<KeyboardLayoutVariant> = emptyList()

    fun getLayout(state: KeyboardState, editor: EditorContext): KeyboardLayout

    fun onKey(
        event: EngineKeyEvent,
        state: KeyboardState,
        editor: EditorContext,
        buffer: InputBufferContext,
    ): EngineResult

    fun onBackspace(
        isMultiTapReplace: Boolean,
        state: KeyboardState,
        editor: EditorContext,
        buffer: InputBufferContext,
    ): EngineResult

    fun onReset(state: KeyboardState, editor: EditorContext): KeyboardState

    /** Commits or replaces active composing text when a candidate chip is tapped. */
    fun onCandidateSelected(
        candidate: String,
        state: KeyboardState,
        editor: EditorContext,
        buffer: InputBufferContext,
    ): EngineResult = EngineResult(
        actions = if (candidate.isNotEmpty()) listOf(InputAction.CommitText(candidate)) else emptyList(),
        nextState = state,
        candidates = emptyList(),
    )

    /** Notifies the engine of a cursor jump or selection change to clear transient state. */
    fun onCursorMoved() {}
}
