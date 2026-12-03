package me.htetoowai.latkwat.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.media.AudioManager
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import me.htetoowai.latkwat.R
import me.htetoowai.latkwat.core.EditorContext
import me.htetoowai.latkwat.handwriting.HandwritingLanguage
import me.htetoowai.latkwat.handwriting.InkPoint
import me.htetoowai.latkwat.handwriting.InkStroke
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Flat-themed Canvas handwriting surface (matching [KeyboardView] height) with a subtle
 * writing guide line, primary-pointer stroke capture, and a slim `48dp` 4-button bottom bar.
 */
class HandwritingPadView(context: Context) : View(context) {

    interface Callbacks {
        fun onStrokeStarted()
        fun onStrokeCompleted(stroke: InkStroke, padWidthPx: Float)
        fun onKeyboardToggle()
        fun onSpaceTap()
        fun onSpaceSwipeSwitch()
        fun onBackspaceTap()
        fun onEnterTap()
    }

    private enum class BottomControl(val weight: Float) {
        KEYBOARD(18f),
        SPACE(46f),
        BACKSPACE(18f),
        ENTER(18f),
    }

    private data class ControlBox(
        val control: BottomControl,
        val rect: RectF,
    )

    var callbacks: Callbacks? = null
    var hapticEnabled: Boolean = true
    var soundEnabled: Boolean = false

    private val density: Float = resources.displayMetrics.density
    private val audioManager: AudioManager? =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private var preferredHeightPx: Int = 0
    private var language: HandwritingLanguage = HandwritingLanguage.ENGLISH
    private var cachedPadHint: String = formatPadHint(HandwritingLanguage.ENGLISH)
    private var cachedSpaceLabel: String = formatSpaceLabel(HandwritingLanguage.ENGLISH)
    private var editorContext: EditorContext = EditorContext()
    private var theme: KeyboardTheme = KeyboardTheme.Dark

    private val completedPaths = mutableListOf<Path>()
    private val ghostPaths = mutableListOf<Path>()
    private val ghostBounds = RectF()
    private var ghostOffsetX: Float = 0f
    private var ghostTargetOffsetX: Float = 0f
    private var ghostAlpha: Int = GHOST_TARGET_ALPHA
    private var ghostAnimator: ValueAnimator? = null
    private var activeInkPointerId: Int? = null
    private var activePath: Path? = null
    private var activePoints: MutableList<InkPoint>? = null
    private var lastInkX: Float = 0f
    private var lastInkY: Float = 0f

    private val controlBoxes = mutableListOf<ControlBox>()
    private var barPointerId: Int? = null
    private var pressedControl: BottomControl? = null
    private var barDownX: Float = 0f
    private var spaceSwipeTriggered: Boolean = false

    private val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = INK_STROKE_WIDTH_DP * density
    }
    private val ghostPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = INK_STROKE_WIDTH_DP * density
    }
    private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = max(1f, 1f * density)
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 15f * density
        typeface = Typeface.DEFAULT
    }
    private val spaceLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 14f * density
        typeface = Typeface.DEFAULT
    }

    fun setPreferredHeightPx(heightPx: Int) {
        if (heightPx > 0 && preferredHeightPx != heightPx) {
            preferredHeightPx = heightPx
            requestLayout()
        }
    }

    fun updateState(
        language: HandwritingLanguage,
        editorContext: EditorContext,
        theme: KeyboardTheme,
        preferredHeightPx: Int = this.preferredHeightPx,
    ) {
        val languageChanged = this.language != language
        val heightChanged = preferredHeightPx > 0 && this.preferredHeightPx != preferredHeightPx
        if (!languageChanged && this.editorContext == editorContext && this.theme == theme && !heightChanged) {
            return
        }
        this.language = language
        if (languageChanged) {
            cachedPadHint = formatPadHint(language)
            cachedSpaceLabel = formatSpaceLabel(language)
        }
        this.editorContext = editorContext
        this.theme = theme
        setPreferredHeightPx(preferredHeightPx)
        invalidate()
    }

    /** Slides current completed strokes left into a faint trailing-edge ghost reference. */
    fun slideActiveStrokesToGhost() {
        ghostAnimator?.cancel()
        ghostAnimator = null
        if (completedPaths.isEmpty()) return

        ghostPaths.clear()
        ghostPaths.addAll(completedPaths)
        completedPaths.clear()

        var maxRightX = 0f
        for (path in ghostPaths) {
            @Suppress("DEPRECATION")
            path.computeBounds(ghostBounds, true)
            if (ghostBounds.right > maxRightX) {
                maxRightX = ghostBounds.right
            }
        }
        val targetShiftX = min(0f, width.toFloat() * GHOST_TRAILING_EDGE_FRACTION - maxRightX)
        ghostTargetOffsetX = targetShiftX
        ghostOffsetX = 0f
        ghostAlpha = 255

        if (width <= 0) {
            ghostOffsetX = targetShiftX
            ghostAlpha = GHOST_TARGET_ALPHA
            invalidate()
            return
        }

        ghostAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = GHOST_SLIDE_DURATION_MS
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                val frac = anim.animatedValue as Float
                ghostOffsetX = targetShiftX * frac
                ghostAlpha = (255f + (GHOST_TARGET_ALPHA - 255f) * frac).roundToInt().coerceIn(0, 255)
                invalidate()
            }
            start()
        }
    }

    /** Clears active uncommitted strokes while preserving any faint left-edge ghost. */
    fun clearActiveInk() {
        completedPaths.clear()
        activeInkPointerId = null
        activePath = null
        activePoints = null
        invalidate()
    }

    /** Clears both active strokes and the left-edge ghost reference. */
    fun clearAllInk() {
        ghostAnimator?.cancel()
        ghostAnimator = null
        ghostPaths.clear()
        ghostOffsetX = 0f
        ghostTargetOffsetX = 0f
        ghostAlpha = GHOST_TARGET_ALPHA
        clearActiveInk()
    }

    fun cancelTransientInteractions() {
        if (ghostAnimator != null) {
            ghostAnimator?.cancel()
            ghostAnimator = null
            if (ghostPaths.isNotEmpty()) {
                ghostOffsetX = ghostTargetOffsetX
                ghostAlpha = GHOST_TARGET_ALPHA
            }
        }
        activeInkPointerId = null
        activePath = null
        activePoints = null
        barPointerId = null
        pressedControl = null
        spaceSwipeTriggered = false
        invalidate()
    }

    override fun onDetachedFromWindow() {
        ghostAnimator?.cancel()
        ghostAnimator = null
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val fallbackHeight = (DEFAULT_HEIGHT_DP * density).roundToInt()
        val desired = if (preferredHeightPx > 0) preferredHeightPx else fallbackHeight
        setMeasuredDimension(width, resolveSize(desired, heightMeasureSpec))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        recomputeControlBoxes(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(theme.background)

        val w = width.toFloat()
        val h = height.toFloat()
        val barTop = max(0f, h - BOTTOM_BAR_HEIGHT_DP * density)

        // Subtle writing guide line + baseline hint inside ink region
        val guideY = barTop * GUIDE_LINE_Y_FRACTION
        guidePaint.color = theme.stripDivider
        val guideMargin = 16f * density
        canvas.drawLine(guideMargin, guideY, max(guideMargin, w - guideMargin), guideY, guidePaint)

        if (completedPaths.isEmpty() && activePath == null && ghostPaths.isEmpty()) {
            hintPaint.color = theme.hintText
            val textY = barTop * 0.44f - (hintPaint.descent() + hintPaint.ascent()) * 0.5f
            canvas.drawText(cachedPadHint, w * 0.5f, textY, hintPaint)
        }

        // Ink & ghost strokes clipped above the bottom bar
        val inkSave = canvas.save()
        canvas.clipRect(0f, 0f, w, barTop)

        if (ghostPaths.isNotEmpty()) {
            ghostPaint.color = theme.keyText
            ghostPaint.alpha = ghostAlpha
            canvas.save()
            canvas.translate(ghostOffsetX, 0f)
            for (ghostPath in ghostPaths) {
                canvas.drawPath(ghostPath, ghostPaint)
            }
            canvas.restore()
        }

        inkPaint.color = theme.keyText
        for (strokePath in completedPaths) {
            canvas.drawPath(strokePath, inkPaint)
        }
        activePath?.let { canvas.drawPath(it, inkPaint) }
        canvas.restoreToCount(inkSave)

        // Bottom bar top divider + 4 flat rounded controls
        canvas.drawLine(0f, barTop, w, barTop, guidePaint)
        val corner = theme.keyCornerRadiusDp * density
        for (box in controlBoxes) {
            val isPressed = box.control == pressedControl
            fillPaint.color = resolveControlFill(box.control, isPressed)
            canvas.drawRoundRect(box.rect, corner, corner, fillPaint)
            drawControlContent(canvas, box)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val barTop = max(0f, height.toFloat() - BOTTOM_BAR_HEIGHT_DP * density)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN,
            MotionEvent.ACTION_POINTER_DOWN,
            -> {
                val idx = event.actionIndex
                val pointerId = event.getPointerId(idx)
                val x = event.getX(idx)
                val y = event.getY(idx)

                if (y >= barTop && barPointerId == null && activeInkPointerId == null) {
                    val hit = findControlAt(x, y) ?: return true
                    barPointerId = pointerId
                    pressedControl = hit.control
                    barDownX = x
                    spaceSwipeTriggered = false
                    performButtonFeedback()
                    invalidate()
                } else if (y < barTop && activeInkPointerId == null && barPointerId == null) {
                    startInkStroke(pointerId, x, y, event.eventTime)
                    invalidate()
                }
            }

            MotionEvent.ACTION_MOVE -> {
                val inkId = activeInkPointerId
                if (inkId != null) {
                    val idx = event.findPointerIndex(inkId)
                    if (idx >= 0) {
                        val maxInkY = max(0f, barTop - 1f)
                        for (h in 0 until event.historySize) {
                            appendInkPoint(
                                event.getHistoricalX(idx, h),
                                min(event.getHistoricalY(idx, h), maxInkY),
                                event.getHistoricalEventTime(h),
                            )
                        }
                        appendInkPoint(
                            event.getX(idx),
                            min(event.getY(idx), maxInkY),
                            event.eventTime,
                        )
                        invalidate()
                    }
                }

                val bId = barPointerId
                if (bId != null && pressedControl == BottomControl.SPACE && !spaceSwipeTriggered) {
                    val idx = event.findPointerIndex(bId)
                    if (idx >= 0) {
                        val dx = abs(event.getX(idx) - barDownX)
                        if (dx >= SPACE_SWIPE_THRESHOLD_DP * density) {
                            spaceSwipeTriggered = true
                            performButtonFeedback()
                            callbacks?.onSpaceSwipeSwitch()
                            invalidate()
                        }
                    }
                }
            }

            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_POINTER_UP,
            -> {
                val idx = event.actionIndex
                val pointerId = event.getPointerId(idx)
                if (pointerId == activeInkPointerId) {
                    finishInkStroke()
                    invalidate()
                } else if (pointerId == barPointerId) {
                    val control = pressedControl
                    val swiped = spaceSwipeTriggered
                    val x = event.getX(idx)
                    val y = event.getY(idx)
                    barPointerId = null
                    pressedControl = null
                    spaceSwipeTriggered = false
                    invalidate()

                    if (control != null && !(control == BottomControl.SPACE && swiped)) {
                        val releaseHit = findControlAt(x, y)?.control
                        if (releaseHit == control) {
                            dispatchControlTap(control)
                        }
                    }
                }
            }

            MotionEvent.ACTION_CANCEL -> cancelTransientInteractions()
        }
        return true
    }

    private fun startInkStroke(pointerId: Int, x: Float, y: Float, timestampMs: Long) {
        callbacks?.onStrokeStarted()
        val path = Path().apply { moveTo(x, y) }
        activeInkPointerId = pointerId
        activePath = path
        activePoints = mutableListOf(InkPoint(x, y, timestampMs))
        lastInkX = x
        lastInkY = y
    }

    private fun appendInkPoint(x: Float, y: Float, timestampMs: Long) {
        val path = activePath ?: return
        val points = activePoints ?: return
        val midX = (lastInkX + x) * 0.5f
        val midY = (lastInkY + y) * 0.5f
        path.quadTo(lastInkX, lastInkY, midX, midY)
        lastInkX = x
        lastInkY = y
        points.add(InkPoint(x, y, timestampMs))
    }

    private fun finishInkStroke() {
        val path = activePath
        val points = activePoints
        activeInkPointerId = null
        activePath = null
        activePoints = null
        if (path != null && points != null && points.isNotEmpty()) {
            path.lineTo(lastInkX, lastInkY)
            completedPaths.add(path)
            callbacks?.onStrokeCompleted(InkStroke(points.toList()), width.toFloat())
        }
    }

    private fun dispatchControlTap(control: BottomControl) {
        when (control) {
            BottomControl.KEYBOARD -> callbacks?.onKeyboardToggle()
            BottomControl.SPACE -> callbacks?.onSpaceTap()
            BottomControl.BACKSPACE -> callbacks?.onBackspaceTap()
            BottomControl.ENTER -> callbacks?.onEnterTap()
        }
    }

    private fun findControlAt(x: Float, y: Float): ControlBox? =
        controlBoxes.firstOrNull { it.rect.contains(x, y) }

    private fun recomputeControlBoxes(viewWidth: Int, viewHeight: Int) {
        controlBoxes.clear()
        if (viewWidth <= 0 || viewHeight <= 0) return

        val barTop = max(0f, viewHeight.toFloat() - BOTTOM_BAR_HEIGHT_DP * density)
        val outerPadH = 4f * density
        val padV = 4f * density
        val gapH = 4f * density
        val totalWeight = BottomControl.entries.sumOf { it.weight.toDouble() }.toFloat()
        val usableWidth = max(1f, viewWidth.toFloat() - outerPadH * 2f)

        var x = outerPadH
        BottomControl.entries.forEachIndexed { index, control ->
            val slotWidth = usableWidth * (control.weight / totalWeight)
            val left = x + if (index == 0) 0f else gapH * 0.5f
            val right = (x + slotWidth) - if (index == BottomControl.entries.lastIndex) 0f else gapH * 0.5f
            controlBoxes.add(
                ControlBox(
                    control = control,
                    rect = RectF(left, barTop + padV, max(left + 1f, right), viewHeight.toFloat() - padV),
                ),
            )
            x += slotWidth
        }
    }

    private fun resolveControlFill(control: BottomControl, isPressed: Boolean): Int {
        if (isPressed) return theme.keyPressedFill
        return when (control) {
            BottomControl.SPACE -> theme.keyFill
            BottomControl.ENTER -> theme.enterKeyFill
            BottomControl.KEYBOARD,
            BottomControl.BACKSPACE,
            -> theme.modifierKeyFill
        }
    }

    private fun drawControlContent(canvas: Canvas, box: ControlBox) {
        val cx = box.rect.centerX()
        val cy = box.rect.centerY()
        val iconSize = min(box.rect.width(), box.rect.height()) * 0.56f
        when (box.control) {
            BottomControl.KEYBOARD ->
                KeyIconPainter.drawKeyboard(canvas, cx, cy, iconSize, theme.keyText)

            BottomControl.SPACE -> {
                spaceLabelPaint.color = theme.keyText
                val baseline = cy - (spaceLabelPaint.descent() + spaceLabelPaint.ascent()) * 0.5f
                canvas.drawText(cachedSpaceLabel, cx, baseline, spaceLabelPaint)
            }

            BottomControl.BACKSPACE ->
                KeyIconPainter.drawBackspace(canvas, cx, cy, iconSize, theme.keyText)

            BottomControl.ENTER ->
                KeyIconPainter.drawEnter(canvas, cx, cy, iconSize, editorContext.imeAction, theme.keyText)
        }
    }

    private fun performButtonFeedback() {
        if (hapticEnabled) {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
        if (soundEnabled) {
            audioManager?.playSoundEffect(AudioManager.FX_KEY_CLICK, -1f)
        }
    }

    private fun formatPadHint(targetLanguage: HandwritingLanguage): String =
        context.getString(R.string.handwriting_pad_hint, context.getString(targetLanguage.displayNameRes))

    private fun formatSpaceLabel(targetLanguage: HandwritingLanguage): String =
        "◄  ${targetLanguage.shortLabel}  ►"

    private companion object {
        const val DEFAULT_HEIGHT_DP = 260f
        const val BOTTOM_BAR_HEIGHT_DP = 48f
        const val INK_STROKE_WIDTH_DP = 3.5f
        const val GUIDE_LINE_Y_FRACTION = 0.70f
        const val SPACE_SWIPE_THRESHOLD_DP = 48f
        const val GHOST_TRAILING_EDGE_FRACTION = 0.22f
        const val GHOST_SLIDE_DURATION_MS = 240L
        const val GHOST_TARGET_ALPHA = 72
    }
}
