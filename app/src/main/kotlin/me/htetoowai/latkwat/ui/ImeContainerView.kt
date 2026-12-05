package me.htetoowai.latkwat.ui

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import me.htetoowai.latkwat.core.EditorContext
import me.htetoowai.latkwat.core.KeySpec
import me.htetoowai.latkwat.core.KeyboardLayout
import me.htetoowai.latkwat.core.KeyboardState
import me.htetoowai.latkwat.handwriting.HandwritingLanguage
import me.htetoowai.latkwat.handwriting.HandwritingModelStatus
import me.htetoowai.latkwat.prefs.ImePreferences
import me.htetoowai.latkwat.prefs.KeyFontSizePreset
import me.htetoowai.latkwat.prefs.KeyboardHeightPreset
import kotlin.math.max
import kotlin.math.roundToInt

/** Active panel rendered inside [ImeContainerView]'s content slot below the top strip. */
enum class ImeSurfaceMode {
    KEYBOARD,
    HANDWRITING_PROMPT,
    HANDWRITING_PAD,
}

/**
 * Root IME input container owning bottom/side WindowInsets, the fixed `42dp` top strip
 * (swapping in-place between [CandidateBarView] and [NumberBarView]), and a swappable
 * content slot hosting [KeyboardView], [HandwritingDownloadPromptView], and [HandwritingPadView].
 */
class ImeContainerView(context: Context) : LinearLayout(context) {

    private val density: Float = resources.displayMetrics.density

    val candidateBarView = CandidateBarView(context)
    val numberBarView = NumberBarView(context)
    val keyboardView = KeyboardView(context)
    val handwritingPromptView = HandwritingDownloadPromptView(context)
    val handwritingPadView = HandwritingPadView(context)

    private val stripDividerView = View(context)
    private val topStripSlot = FrameLayout(context)
    private val contentSlot = FrameLayout(context)

    private var surfaceMode: ImeSurfaceMode = ImeSurfaceMode.KEYBOARD
    private var numberBarVisible: Boolean = false
    private var transientHintShowing: Boolean = false
    private var currentTheme: KeyboardTheme = KeyboardTheme.Dark
    private var systemLeftInsetPx: Int = 0
    private var systemRightInsetPx: Int = 0
    private var systemBottomInsetPx: Int = 0
    private var userBottomPaddingDp: Int = 0

    init {
        orientation = VERTICAL
        setBackgroundColor(currentTheme.background)

        val stripHeightPx = (currentTheme.topStripHeightDp * density).roundToInt()
        val dividerHeightPx = max(1, (1f * density).roundToInt())

        topStripSlot.addView(
            candidateBarView,
            FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )
        topStripSlot.addView(
            numberBarView.apply { visibility = GONE },
            FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )
        topStripSlot.addView(
            stripDividerView.apply { setBackgroundColor(currentTheme.stripDivider) },
            FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, dividerHeightPx, Gravity.BOTTOM),
        )
        addView(topStripSlot, LayoutParams(LayoutParams.MATCH_PARENT, stripHeightPx))

        contentSlot.addView(
            keyboardView,
            FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT),
        )
        contentSlot.addView(
            handwritingPromptView.apply { visibility = GONE },
            FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT),
        )
        contentSlot.addView(
            handwritingPadView.apply { visibility = GONE },
            FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT),
        )
        addView(contentSlot, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        ViewCompat.setOnApplyWindowInsetsListener(this) { _, windowInsets ->
            val insets = windowInsets.getInsets(
                WindowInsetsCompat.Type.navigationBars() or WindowInsetsCompat.Type.displayCutout(),
            )
            systemLeftInsetPx = insets.left
            systemRightInsetPx = insets.right
            systemBottomInsetPx = insets.bottom
            applyContainerPadding()
            windowInsets
        }
    }

    var onCandidateSelected: ((String) -> Unit)?
        get() = candidateBarView.onCandidateClicked
        set(value) {
            candidateBarView.onCandidateClicked = value
        }

    var onNumberBarDigitTap: ((KeySpec) -> Unit)?
        get() = numberBarView.onDigitTap
        set(value) {
            numberBarView.onDigitTap = value
        }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        applyContainerPadding()
        ViewCompat.requestApplyInsets(this)
    }

    private fun applyContainerPadding() {
        val targetBottomPx = computeAdditiveBottomPaddingPx(
            systemBottomInsetPx = systemBottomInsetPx,
            userBottomPaddingDp = userBottomPaddingDp,
            density = density,
        )
        if (paddingLeft != systemLeftInsetPx ||
            paddingRight != systemRightInsetPx ||
            paddingBottom != targetBottomPx
        ) {
            setPadding(systemLeftInsetPx, 0, systemRightInsetPx, targetBottomPx)
            cancelTransientInteractions()
        }
    }

    companion object {
        /** Adds clamped user bottom padding cleanly on top of system navigation/cutout insets. */
        fun computeAdditiveBottomPaddingPx(
            systemBottomInsetPx: Int,
            userBottomPaddingDp: Int,
            density: Float,
        ): Int {
            val safeSystemInsetPx = systemBottomInsetPx.coerceAtLeast(0)
            val safeUserDp = ImePreferences.clampBottomPaddingDp(userBottomPaddingDp)
            return safeSystemInsetPx + (safeUserDp * density).roundToInt()
        }
    }

    fun applyFeedbackPreferences(hapticEnabled: Boolean, soundEnabled: Boolean) {
        keyboardView.hapticEnabled = hapticEnabled
        keyboardView.soundEnabled = soundEnabled
        numberBarView.hapticEnabled = hapticEnabled
        numberBarView.soundEnabled = soundEnabled
        handwritingPadView.hapticEnabled = hapticEnabled
        handwritingPadView.soundEnabled = soundEnabled
    }

    fun setSurfaceMode(mode: ImeSurfaceMode) {
        if (surfaceMode == mode) return
        surfaceMode = mode
        if (mode != ImeSurfaceMode.KEYBOARD) {
            keyboardView.cancelTransientInteractions()
            numberBarView.cancelTransientInteractions()
        }
        if (mode != ImeSurfaceMode.HANDWRITING_PAD) {
            handwritingPadView.cancelTransientInteractions()
        }
        keyboardView.visibility = if (mode == ImeSurfaceMode.KEYBOARD) VISIBLE else GONE
        handwritingPromptView.visibility = if (mode == ImeSurfaceMode.HANDWRITING_PROMPT) VISIBLE else GONE
        handwritingPadView.visibility = if (mode == ImeSurfaceMode.HANDWRITING_PAD) VISIBLE else GONE
        syncTopStripVisibility()
    }

    fun updateState(
        layout: KeyboardLayout,
        state: KeyboardState,
        editorContext: EditorContext,
        theme: KeyboardTheme,
        heightPreset: KeyboardHeightPreset,
        keyFontSizePreset: KeyFontSizePreset = KeyFontSizePreset.NORMAL,
        showKeyBorders: Boolean = true,
        bottomPaddingDp: Int = 0,
        handwritingLanguage: HandwritingLanguage = HandwritingLanguage.fromEngineId(state.activeEngineId),
        handwritingModelStatus: HandwritingModelStatus = HandwritingModelStatus.Unknown,
    ) {
        currentTheme = theme
        numberBarVisible = state.numberBarVisible
        userBottomPaddingDp = ImePreferences.clampBottomPaddingDp(bottomPaddingDp)
        applyContainerPadding()

        setBackgroundColor(theme.background)
        stripDividerView.setBackgroundColor(theme.stripDivider)
        val targetStripHeight = (theme.topStripHeightDp * density).roundToInt()
        if (topStripSlot.layoutParams?.height != targetStripHeight) {
            topStripSlot.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, targetStripHeight)
        }

        candidateBarView.updateTheme(theme)
        numberBarView.updateState(layout.numberBarDigits, theme)
        syncTopStripVisibility()

        val preferredHeightPx = keyboardView.computePreferredHeightPx(layout, heightPreset)
        keyboardView.updateState(
            layout = layout,
            state = state,
            editorContext = editorContext,
            theme = theme,
            heightPreset = heightPreset,
            keyFontSizePreset = keyFontSizePreset,
            showKeyBorders = showKeyBorders,
        )
        handwritingPromptView.setPreferredHeightPx(preferredHeightPx)
        handwritingPromptView.updateState(
            language = handwritingLanguage,
            status = handwritingModelStatus,
            theme = theme,
        )
        handwritingPadView.updateState(
            language = handwritingLanguage,
            editorContext = editorContext,
            theme = theme,
            preferredHeightPx = preferredHeightPx,
        )
    }

    fun setCandidates(candidates: List<String>) {
        if (candidates.isNotEmpty() && transientHintShowing) {
            transientHintShowing = false
        }
        candidateBarView.setCandidates(candidates)
        syncTopStripVisibility()
    }

    fun showStatusHint(message: String, durationMs: Long = 2_000L) {
        transientHintShowing = true
        candidateBarView.showStatusHint(message, durationMs) {
            transientHintShowing = false
            syncTopStripVisibility()
        }
        syncTopStripVisibility()
    }

    fun clearStatusHint() {
        transientHintShowing = false
        candidateBarView.clearStatusHint()
        syncTopStripVisibility()
    }

    fun cancelTransientInteractions() {
        keyboardView.cancelTransientInteractions()
        numberBarView.cancelTransientInteractions()
        handwritingPadView.cancelTransientInteractions()
    }

    private fun syncTopStripVisibility() {
        val showNumbers = numberBarVisible &&
            !transientHintShowing &&
            surfaceMode == ImeSurfaceMode.KEYBOARD
        numberBarView.visibility = if (showNumbers) VISIBLE else GONE
        candidateBarView.visibility = if (showNumbers) GONE else VISIBLE
    }
}
