package me.htetoowai.latkwat.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.media.AudioManager
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import me.htetoowai.latkwat.core.KeySpec
import me.htetoowai.latkwat.prefs.KeySpacingPreset

/**
 * Flat `42dp` 10-column digit strip (`1–0` or `၁–၀`) sharing the top strip slot
 * with [CandidateBarView] for zero-jump in-place `#` toggling.
 */
class NumberBarView(context: Context) : View(context) {

    private data class DigitBox(
        val spec: KeySpec,
        val hitRect: RectF,
        val drawRect: RectF,
    )

    var onDigitTap: ((KeySpec) -> Unit)? = null
    var hapticEnabled: Boolean = true
    var soundEnabled: Boolean = false

    private val density: Float = resources.displayMetrics.density
    private val audioManager: AudioManager? =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private var digits: List<KeySpec> = emptyList()
    private var theme: KeyboardTheme = KeyboardTheme.Dark
    private var keySpacingPreset: KeySpacingPreset = KeySpacingPreset.NORMAL
    private val digitBoxes = mutableListOf<DigitBox>()
    private var pressedPointerId: Int = MotionEvent.INVALID_POINTER_ID
    private var pressedIndex: Int = -1

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT
    }

    fun updateState(
        digits: List<KeySpec>,
        theme: KeyboardTheme,
        keySpacingPreset: KeySpacingPreset = KeySpacingPreset.NORMAL,
    ) {
        val digitsChanged = this.digits != digits
        val themeChanged = this.theme != theme
        val spacingChanged = this.keySpacingPreset != keySpacingPreset
        this.digits = digits
        this.theme = theme
        this.keySpacingPreset = keySpacingPreset
        if (digitsChanged || spacingChanged || digitBoxes.isEmpty()) {
            recomputeBoxes(width, height)
        }
        if (digitsChanged || themeChanged || spacingChanged) {
            invalidate()
        }
    }

    fun cancelTransientInteractions() {
        if (pressedPointerId != MotionEvent.INVALID_POINTER_ID || pressedIndex != -1) {
            pressedPointerId = MotionEvent.INVALID_POINTER_ID
            pressedIndex = -1
            invalidate()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        recomputeBoxes(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val corner = theme.keyCornerRadiusDp * density
        textPaint.color = theme.numberBarText
        textPaint.textSize = 18f * density

        digitBoxes.forEachIndexed { index, box ->
            if (index == pressedIndex) {
                fillPaint.color = theme.keyPressedFill
                canvas.drawRoundRect(box.drawRect, corner, corner, fillPaint)
            }
            val baseline = box.drawRect.centerY() - (textPaint.descent() + textPaint.ascent()) * 0.5f
            canvas.drawText(box.spec.label, box.drawRect.centerX(), baseline, textPaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val index = findDigitIndexAt(event.x, event.y)
                if (index >= 0) {
                    pressedPointerId = event.getPointerId(0)
                    pressedIndex = index
                    performFeedback()
                    invalidate()
                }
            }

            MotionEvent.ACTION_MOVE -> {
                val pIndex = event.findPointerIndex(pressedPointerId)
                if (pIndex >= 0) {
                    val hovered = findDigitIndexAt(event.getX(pIndex), event.getY(pIndex))
                    if (hovered != pressedIndex) {
                        pressedIndex = hovered
                        invalidate()
                    }
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val pIndex = event.actionIndex
                val pId = event.getPointerId(pIndex)
                if (pId == pressedPointerId) {
                    val releasedIndex = findDigitIndexAt(event.getX(pIndex), event.getY(pIndex))
                    val targetBox = digitBoxes.getOrNull(if (releasedIndex >= 0) releasedIndex else pressedIndex)
                    pressedPointerId = MotionEvent.INVALID_POINTER_ID
                    pressedIndex = -1
                    invalidate()
                    targetBox?.let { onDigitTap?.invoke(it.spec) }
                }
            }

            MotionEvent.ACTION_CANCEL -> cancelTransientInteractions()
        }
        return true
    }

    private fun findDigitIndexAt(x: Float, y: Float): Int =
        digitBoxes.indexOfFirst { it.hitRect.contains(x, y) }

    private fun performFeedback() {
        if (hapticEnabled) {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
        if (soundEnabled) {
            audioManager?.playSoundEffect(AudioManager.FX_KEY_CLICK, -1f)
        }
    }

    private fun recomputeBoxes(viewWidth: Int, viewHeight: Int) {
        digitBoxes.clear()
        if (digits.isEmpty() || viewWidth <= 0 || viewHeight <= 0) return

        val outerHPad = 2.5f * density
        val gapH = keySpacingPreset.horizontalGapDp * density
        val gapV = 2.5f * density
        val leftEdge = outerHPad
        val contentWidth = (viewWidth - outerHPad * 2f).coerceAtLeast(1f)
        val totalWeight = digits.sumOf { it.widthWeight.toDouble() }.toFloat().coerceAtLeast(1f)

        var currentX = leftEdge
        val h = viewHeight.toFloat()
        for (spec in digits) {
            val slotWidth = contentWidth * (spec.widthWeight / totalWeight)
            val hitRect = RectF(currentX, 0f, currentX + slotWidth, h)
            val drawRect = RectF(
                hitRect.left + gapH,
                gapV,
                hitRect.right - gapH,
                (h - gapV).coerceAtLeast(gapV + 1f),
            )
            digitBoxes.add(DigitBox(spec = spec, hitRect = hitRect, drawRect = drawRect))
            currentX += slotWidth
        }
    }
}
