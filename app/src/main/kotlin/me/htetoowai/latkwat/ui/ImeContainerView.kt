package me.htetoowai.latkwat.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import me.htetoowai.latkwat.clipboard.ClipboardSnapshot
import me.htetoowai.latkwat.core.EditorContext
import me.htetoowai.latkwat.core.KeySpec
import me.htetoowai.latkwat.core.KeyboardLayout
import me.htetoowai.latkwat.core.KeyboardState
import me.htetoowai.latkwat.handwriting.HandwritingLanguage
import me.htetoowai.latkwat.handwriting.HandwritingModelStatus
import me.htetoowai.latkwat.prefs.CustomThemeBackdropConfig
import me.htetoowai.latkwat.prefs.ImePreferences
import me.htetoowai.latkwat.prefs.KeyFontSize
import me.htetoowai.latkwat.prefs.KeySpacingPreset
import me.htetoowai.latkwat.prefs.KeyboardHeightPreset
import kotlin.math.max
import kotlin.math.roundToInt

/** Active panel rendered inside [ImeContainerView]'s content slot below the top strip. */
enum class ImeSurfaceMode {
    KEYBOARD,
    HANDWRITING_PROMPT,
    HANDWRITING_PAD,
    CLIPBOARD_DRAWER,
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
    val clipboardDrawerView = ClipboardDrawerView(context)

    private val topStripSlot = FrameLayout(context)
    private val contentSlot = FrameLayout(context)

    private var surfaceMode: ImeSurfaceMode = ImeSurfaceMode.KEYBOARD
    private var numberBarVisible: Boolean = false
    private var transientHintShowing: Boolean = false
    private var currentTheme: KeyboardTheme = KeyboardTheme.Dark
    private var backdropConfig: CustomThemeBackdropConfig = CustomThemeBackdropConfig.Default
    private var backgroundBitmap: Bitmap? = null
    private val bitmapMatrix = Matrix()
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val scrimPaint = Paint()
    private var systemLeftInsetPx: Int = 0
    private var systemRightInsetPx: Int = 0
    private var systemBottomInsetPx: Int = 0
    private var userBottomPaddingDp: Int = 0

    init {
        orientation = VERTICAL
        setWillNotDraw(false)
        setBackgroundColor(Color.TRANSPARENT)

        val stripHeightPx = (currentTheme.topStripHeightDp * density).roundToInt()

        topStripSlot.addView(
            candidateBarView,
            FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )
        topStripSlot.addView(
            numberBarView.apply { visibility = GONE },
            FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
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
        contentSlot.addView(
            clipboardDrawerView.apply { visibility = GONE },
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

    var onQuickPasteSelected: ((String) -> Unit)?
        get() = candidateBarView.onQuickPasteClicked
        set(value) {
            candidateBarView.onQuickPasteClicked = value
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
        clipboardDrawerView.visibility = if (mode == ImeSurfaceMode.CLIPBOARD_DRAWER) VISIBLE else GONE
        if (mode == ImeSurfaceMode.CLIPBOARD_DRAWER) {
            clipboardDrawerView.scrollToTop()
        }
        syncTopStripVisibility()
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(currentTheme.background)
        val bmp = backgroundBitmap
        if (bmp != null && !bmp.isRecycled && width > 0 && height > 0) {
            val scale = max(width.toFloat() / bmp.width.toFloat(), height.toFloat() / bmp.height.toFloat())
            val dx = (width - bmp.width * scale) * 0.5f
            val dy = (height - bmp.height * scale) * 0.5f
            bitmapMatrix.reset()
            bitmapMatrix.setScale(scale, scale)
            bitmapMatrix.postTranslate(dx, dy)
            canvas.drawBitmap(bmp, bitmapMatrix, bitmapPaint)
            scrimPaint.color = KeyboardTheme.dimOverlayColor(
                backgroundArgb = currentTheme.background,
                dimPercent = backdropConfig.imageDimPercent,
            )
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), scrimPaint)
        }
        super.onDraw(canvas)
    }

    fun updateState(
        layout: KeyboardLayout,
        state: KeyboardState,
        editorContext: EditorContext,
        theme: KeyboardTheme,
        heightPreset: KeyboardHeightPreset,
        keyFontSizePercent: Int = KeyFontSize.DEFAULT_PERCENT,
        keySpacingPreset: KeySpacingPreset = KeySpacingPreset.NORMAL,
        showKeyBorders: Boolean = true,
        keyDepthEnabled: Boolean = false,
        bottomPaddingDp: Int = 0,
        backdropConfig: CustomThemeBackdropConfig = CustomThemeBackdropConfig.Default,
        backgroundBitmap: Bitmap? = null,
        customSpacebarText: String = "",
        handwritingLanguage: HandwritingLanguage = HandwritingLanguage.fromEngineId(state.activeEngineId),
        handwritingModelStatus: HandwritingModelStatus = HandwritingModelStatus.Unknown,
    ) {
        val containerVisualChanged = currentTheme != theme ||
            this.backdropConfig != backdropConfig ||
            this.backgroundBitmap !== backgroundBitmap
        currentTheme = theme
        this.backdropConfig = backdropConfig
        this.backgroundBitmap = backgroundBitmap
        numberBarVisible = state.numberBarVisible
        userBottomPaddingDp = ImePreferences.clampBottomPaddingDp(bottomPaddingDp)
        applyContainerPadding()

        if (containerVisualChanged) {
            invalidate()
        }
        val targetStripHeight = (theme.topStripHeightDp * density).roundToInt()
        if (topStripSlot.layoutParams?.height != targetStripHeight) {
            topStripSlot.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, targetStripHeight)
        }
        topStripSlot.setBackgroundColor(theme.candidateStripBackground)

        candidateBarView.updateTheme(theme)
        numberBarView.updateState(layout.numberBarDigits, theme, keySpacingPreset = keySpacingPreset)
        syncTopStripVisibility()

        val preferredHeightPx = keyboardView.computePreferredHeightPx(layout, heightPreset)
        keyboardView.updateState(
            layout = layout,
            state = state,
            editorContext = editorContext,
            theme = theme,
            heightPreset = heightPreset,
            keyFontSizePercent = keyFontSizePercent,
            keySpacingPreset = keySpacingPreset,
            showKeyBorders = showKeyBorders,
            keyDepthEnabled = keyDepthEnabled,
            customSpacebarText = customSpacebarText,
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
        clipboardDrawerView.setPreferredHeightPx(preferredHeightPx)
        clipboardDrawerView.updateTheme(theme)
    }

    fun updateClipboardState(
        snapshot: ClipboardSnapshot,
        historyEnabled: Boolean,
        theme: KeyboardTheme = currentTheme,
        forceRefresh: Boolean = false,
    ) {
        clipboardDrawerView.updateState(
            snapshot = snapshot,
            historyEnabled = historyEnabled,
            theme = theme,
            forceRefresh = forceRefresh,
        )
    }

    fun setQuickPasteClip(text: String?) {
        candidateBarView.setQuickPasteClip(text)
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
