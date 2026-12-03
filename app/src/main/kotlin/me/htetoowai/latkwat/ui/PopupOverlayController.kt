package me.htetoowai.latkwat.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.PopupWindow
import me.htetoowai.latkwat.core.PopupItem
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Non-focusable [PopupWindow] rendering either an enlarged single-key preview
 * or a clamped horizontal slide-to-select long-press popup strip.
 */
class PopupOverlayController(private val context: Context) {

    internal data class StripLayout(
        val left: Float,
        val totalWidth: Int,
        val itemWidth: Float,
    )

    private val density: Float = context.resources.displayMetrics.density
    private val overlayView = OverlayCanvasView(context)
    private val popupWindow = PopupWindow(overlayView).apply {
        isFocusable = false
        isTouchable = false
        isOutsideTouchable = false
        isClippingEnabled = false
        setBackgroundDrawable(null)
    }

    private var stripLeftInAnchorPx: Float = 0f
    private var stripItemWidthPx: Float = 0f
    private var stripItemCount: Int = 0

    fun showPreview(
        anchor: View,
        keyRect: RectF,
        label: String,
        theme: KeyboardTheme,
    ) {
        if (label.isEmpty() || !isAnchorReady(anchor)) return

        val width = (keyRect.width() * 1.35f).coerceAtLeast(46f * density).roundToInt()
        val height = (keyRect.height() * 1.25f).coerceAtLeast(52f * density).roundToInt()

        overlayView.configurePreview(label = label, theme = theme, density = density)
        stripItemCount = 0

        val desiredLeft = keyRect.centerX() - width * 0.5f
        showAtClampedPosition(anchor, keyRect, desiredLeft, width, height)
    }

    fun showPopupStrip(
        anchor: View,
        keyRect: RectF,
        items: List<PopupItem>,
        selectedIndex: Int,
        theme: KeyboardTheme,
    ) {
        if (items.isEmpty() || !isAnchorReady(anchor)) return

        val preferredItemWidth = (42f * density).coerceAtLeast(keyRect.width() * 0.9f)
        val horizontalPad = HORIZONTAL_PAD_DP * density
        val stripLayout = computeStripLayout(
            anchorWidth = anchor.width,
            keyCenterX = keyRect.centerX(),
            preferredItemWidth = preferredItemWidth,
            horizontalPad = horizontalPad,
            edgePad = EDGE_PAD_DP * density,
            itemCount = items.size,
            paddingLeft = anchor.paddingLeft,
            paddingRight = anchor.paddingRight,
        )
        val totalHeight = (50f * density).roundToInt()

        stripItemWidthPx = stripLayout.itemWidth
        stripItemCount = items.size

        overlayView.configureStrip(
            items = items,
            selectedIndex = selectedIndex.coerceIn(0, items.lastIndex),
            itemWidth = stripLayout.itemWidth,
            horizontalPad = horizontalPad,
            theme = theme,
            density = density,
        )

        stripLeftInAnchorPx = showAtClampedPosition(
            anchor = anchor,
            keyRect = keyRect,
            desiredLeftInAnchor = stripLayout.left,
            popupWidth = stripLayout.totalWidth,
            popupHeight = totalHeight,
        )
    }

    fun updateSelection(index: Int) {
        if (stripItemCount <= 0) return
        val clamped = index.coerceIn(0, stripItemCount - 1)
        overlayView.updateSelectedIndex(clamped)
    }

    fun selectedIndexForViewX(viewX: Float): Int {
        if (stripItemCount <= 0 || stripItemWidthPx <= 0f) return 0
        val pad = HORIZONTAL_PAD_DP * density
        val relative = viewX - stripLeftInAnchorPx - pad
        val index = (relative / stripItemWidthPx).toInt()
        return index.coerceIn(0, stripItemCount - 1)
    }

    fun dismiss() {
        stripItemCount = 0
        try {
            if (popupWindow.isShowing) {
                popupWindow.dismiss()
            }
        } catch (_: IllegalArgumentException) {
            // Anchor window may already be detached during IME teardown.
        }
    }

    private fun isAnchorReady(anchor: View): Boolean =
        anchor.windowToken != null && anchor.isAttachedToWindow && anchor.width > 0

    private fun showAtClampedPosition(
        anchor: View,
        keyRect: RectF,
        desiredLeftInAnchor: Float,
        popupWidth: Int,
        popupHeight: Int,
    ): Float {
        val edgePad = EDGE_PAD_DP * density
        val minLeft = anchor.paddingLeft + edgePad
        val maxLeft = (anchor.width - anchor.paddingRight - popupWidth - edgePad).coerceAtLeast(minLeft)
        val clampedLeft = desiredLeftInAnchor.coerceIn(minLeft, maxLeft)

        val windowLocation = IntArray(2)
        anchor.getLocationInWindow(windowLocation)

        val verticalGap = 6f * density
        val screenX = (windowLocation[0] + clampedLeft).roundToInt()
        val screenY = (windowLocation[1] + keyRect.top - popupHeight - verticalGap).roundToInt()

        if (popupWindow.isShowing) {
            popupWindow.update(screenX, screenY, popupWidth, popupHeight)
        } else {
            popupWindow.width = popupWidth
            popupWindow.height = popupHeight
            popupWindow.showAtLocation(anchor, Gravity.NO_GRAVITY, screenX, screenY)
        }
        return clampedLeft
    }

    private class OverlayCanvasView(context: Context) : View(context) {
        private var modePreview: Boolean = true
        private var previewLabel: String = ""
        private var stripItems: List<PopupItem> = emptyList()
        private var selectedIndex: Int = 0
        private var itemWidth: Float = 0f
        private var horizontalPad: Float = 0f
        private var theme: KeyboardTheme = KeyboardTheme.Dark
        private var density: Float = 1f

        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT
        }
        private val boundsRect = RectF()
        private val itemRect = RectF()

        fun configurePreview(label: String, theme: KeyboardTheme, density: Float) {
            this.modePreview = true
            this.previewLabel = label
            this.theme = theme
            this.density = density
            invalidate()
        }

        fun configureStrip(
            items: List<PopupItem>,
            selectedIndex: Int,
            itemWidth: Float,
            horizontalPad: Float,
            theme: KeyboardTheme,
            density: Float,
        ) {
            this.modePreview = false
            this.stripItems = items
            this.selectedIndex = selectedIndex
            this.itemWidth = itemWidth
            this.horizontalPad = horizontalPad
            this.theme = theme
            this.density = density
            invalidate()
        }

        fun updateSelectedIndex(index: Int) {
            if (selectedIndex != index) {
                selectedIndex = index
                invalidate()
            }
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            val corner = 8f * density
            val strokeW = 1f * density
            boundsRect.set(strokeW, strokeW, w - strokeW, h - strokeW)

            bgPaint.color = theme.popupBackground
            borderPaint.color = theme.popupBorder
            borderPaint.strokeWidth = strokeW
            canvas.drawRoundRect(boundsRect, corner, corner, bgPaint)
            canvas.drawRoundRect(boundsRect, corner, corner, borderPaint)

            textPaint.color = theme.keyText
            if (modePreview) {
                textPaint.textSize = if (previewLabel.length > 2) 18f * density else 26f * density
                val baseline = h * 0.5f - (textPaint.descent() + textPaint.ascent()) * 0.5f
                canvas.drawText(previewLabel, w * 0.5f, baseline, textPaint)
            } else {
                val padY = 5f * density
                stripItems.forEachIndexed { index, item ->
                    val left = horizontalPad + index * itemWidth
                    val right = left + itemWidth
                    if (index == selectedIndex) {
                        highlightPaint.color = theme.popupHighlight
                        itemRect.set(left + 2f * density, padY, right - 2f * density, h - padY)
                        canvas.drawRoundRect(itemRect, 6f * density, 6f * density, highlightPaint)
                    }
                    val cx = (left + right) * 0.5f
                    val baseTextSize = if (item.label.length > 2) 14f * density else 19f * density
                    textPaint.textSize = min(baseTextSize, itemWidth * 0.62f).coerceAtLeast(10f * density)
                    val itemBaseline = h * 0.5f - (textPaint.descent() + textPaint.ascent()) * 0.5f
                    canvas.drawText(item.label, cx, itemBaseline, textPaint)
                }
            }
        }
    }

    internal companion object {
        private const val EDGE_PAD_DP = 4f
        private const val HORIZONTAL_PAD_DP = 6f

        /** Computes clamped popup strip width, per-item width, and left offset within the anchor bounds. */
        internal fun computeStripLayout(
            anchorWidth: Int,
            keyCenterX: Float,
            preferredItemWidth: Float,
            horizontalPad: Float,
            edgePad: Float,
            itemCount: Int,
            paddingLeft: Int = 0,
            paddingRight: Int = 0,
        ): StripLayout {
            val minLeft = paddingLeft + edgePad
            val maxStripWidth = (anchorWidth - paddingLeft - paddingRight - edgePad * 2f).coerceAtLeast(1f)
            val rawWidth = itemCount * preferredItemWidth + horizontalPad * 2f
            val totalWidth: Int
            val itemWidth: Float
            if (rawWidth <= maxStripWidth) {
                totalWidth = rawWidth.roundToInt().coerceAtLeast(1)
                itemWidth = preferredItemWidth
            } else {
                totalWidth = maxStripWidth.toInt().coerceAtLeast(1)
                itemWidth = ((totalWidth - horizontalPad * 2f) / itemCount).coerceAtLeast(1f)
            }
            val desiredLeft = keyCenterX - totalWidth * 0.5f
            val maxLeft = (anchorWidth - paddingRight - totalWidth - edgePad).coerceAtLeast(minLeft)
            val clampedLeft = desiredLeft.coerceIn(minLeft, maxLeft)
            return StripLayout(left = clampedLeft, totalWidth = totalWidth, itemWidth = itemWidth)
        }
    }
}
