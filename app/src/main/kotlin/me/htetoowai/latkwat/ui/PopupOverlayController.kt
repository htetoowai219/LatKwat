package me.htetoowai.latkwat.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.PopupWindow
import me.htetoowai.latkwat.core.FlickCrossPopupCalculator
import me.htetoowai.latkwat.core.FlickCrossPopupLayout
import me.htetoowai.latkwat.core.FlickDirection
import me.htetoowai.latkwat.core.FlickSpec
import me.htetoowai.latkwat.core.PopupGridCalculator
import me.htetoowai.latkwat.core.PopupGridLayout
import me.htetoowai.latkwat.core.PopupItem
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Non-focusable [PopupWindow] rendering either an enlarged single-key preview
 * or a clamped 2D anchored long-press popup grid (`maxCols = 6`, bottom-to-top outward fill).
 */
class PopupOverlayController(private val context: Context) {

    private val density: Float = context.resources.displayMetrics.density
    private val overlayView = OverlayCanvasView(context)
    private val popupWindow = PopupWindow(overlayView).apply {
        isFocusable = false
        isTouchable = false
        isOutsideTouchable = false
        isClippingEnabled = false
        setBackgroundDrawable(null)
    }

    private var activeGridLayout: PopupGridLayout? = null
    private var stripItemCount: Int = 0
    private var flickCrossActive: Boolean = false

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
        activeGridLayout = null
        stripItemCount = 0
        flickCrossActive = false

        val desiredLeft = keyRect.centerX() - width * 0.5f
        showPreviewAtClampedPosition(anchor, keyRect, desiredLeft, width, height)
    }

    fun showPopupGrid(
        anchor: View,
        keyRect: RectF,
        items: List<PopupItem>,
        selectedIndex: Int,
        theme: KeyboardTheme,
    ) {
        if (items.isEmpty() || !isAnchorReady(anchor)) return

        val baseCellWidth = (PREFERRED_CELL_WIDTH_DP * density).coerceAtLeast(keyRect.width() * 0.9f)
        val hasWideLabel = items.any { it.label.length > 2 }
        val preferredCellWidth = if (hasWideLabel) {
            maxOf(baseCellWidth, WIDE_CELL_WIDTH_DP * density)
        } else {
            baseCellWidth
        }
        val gridLayout = computePopupGrid(
            anchorWidth = anchor.width,
            keyCenterX = keyRect.centerX(),
            keyTopY = keyRect.top,
            preferredCellWidth = preferredCellWidth,
            cellHeight = CELL_HEIGHT_DP * density,
            horizontalPad = HORIZONTAL_PAD_DP * density,
            verticalPad = VERTICAL_PAD_DP * density,
            verticalGapFromKey = VERTICAL_GAP_FROM_KEY_DP * density,
            edgePad = EDGE_PAD_DP * density,
            itemCount = items.size,
            paddingLeft = anchor.paddingLeft,
            paddingRight = anchor.paddingRight,
        )

        activeGridLayout = gridLayout
        stripItemCount = items.size
        flickCrossActive = false

        val safeSelected = selectedIndex.coerceIn(0, items.lastIndex)
        overlayView.configureGrid(
            items = items,
            gridLayout = gridLayout,
            selectedIndex = safeSelected,
            theme = theme,
            density = density,
        )

        showPopupWindowAtAnchorOffset(
            anchor = anchor,
            leftInAnchor = gridLayout.left,
            topInAnchor = gridLayout.top,
            popupWidth = gridLayout.width,
            popupHeight = gridLayout.height,
        )
    }

    fun showFlickCross(
        anchor: View,
        keyRect: RectF,
        flickSpec: FlickSpec,
        selectedDirection: FlickDirection,
        theme: KeyboardTheme,
    ) {
        if (!isAnchorReady(anchor)) return

        val edgePad = EDGE_PAD_DP * density
        val cellWidth = (keyRect.width() * 0.72f).coerceAtLeast(PREFERRED_CELL_WIDTH_DP * density)
        val cellHeight = (keyRect.height() * 0.88f).coerceIn(40f * density, 52f * density)
        val gapPx = FLICK_GAP_DP * density
        val outerPad = FLICK_OUTER_PAD_DP * density
        val topAllowance = (anchor.top + ((anchor.parent as? View)?.top ?: 0)).toFloat().coerceAtLeast(0f)

        val crossLayout = FlickCrossPopupCalculator.compute(
            keyCenterX = keyRect.centerX(),
            keyCenterY = keyRect.centerY(),
            cellWidth = cellWidth,
            cellHeight = cellHeight,
            gapPx = gapPx,
            outerPadPx = outerPad,
            minLeft = anchor.paddingLeft + edgePad,
            maxRight = (anchor.width - anchor.paddingRight - edgePad).toFloat(),
            minTop = -topAllowance + edgePad,
            maxBottom = (anchor.height - anchor.paddingBottom - edgePad).toFloat(),
        )

        activeGridLayout = null
        stripItemCount = 0
        flickCrossActive = true

        overlayView.configureFlickCross(
            spec = flickSpec,
            crossLayout = crossLayout,
            selectedDirection = selectedDirection,
            theme = theme,
            density = density,
        )

        showPopupWindowAtAnchorOffset(
            anchor = anchor,
            leftInAnchor = crossLayout.left,
            topInAnchor = crossLayout.top,
            popupWidth = ceil(crossLayout.width).toInt(),
            popupHeight = ceil(crossLayout.height).toInt(),
        )
    }

    fun updateFlickDirection(direction: FlickDirection) {
        if (!flickCrossActive) return
        overlayView.updateFlickDirection(direction)
    }

    fun updateSelection(index: Int) {
        if (stripItemCount <= 0) return
        val clamped = index.coerceIn(0, stripItemCount - 1)
        overlayView.updateSelectedIndex(clamped)
    }

    fun selectedIndexForViewPoint(viewX: Float, viewY: Float): Int =
        activeGridLayout?.hitTest(viewX, viewY) ?: 0

    fun dismiss() {
        activeGridLayout = null
        stripItemCount = 0
        flickCrossActive = false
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

    private fun showPreviewAtClampedPosition(
        anchor: View,
        keyRect: RectF,
        desiredLeftInAnchor: Float,
        popupWidth: Int,
        popupHeight: Int,
    ) {
        val edgePad = EDGE_PAD_DP * density
        val minLeft = anchor.paddingLeft + edgePad
        val maxLeft = (anchor.width - anchor.paddingRight - popupWidth - edgePad).coerceAtLeast(minLeft)
        val clampedLeft = desiredLeftInAnchor.coerceIn(minLeft, maxLeft)
        val topInAnchor = keyRect.top - popupHeight - VERTICAL_GAP_FROM_KEY_DP * density
        showPopupWindowAtAnchorOffset(anchor, clampedLeft, topInAnchor, popupWidth, popupHeight)
    }

    private fun showPopupWindowAtAnchorOffset(
        anchor: View,
        leftInAnchor: Float,
        topInAnchor: Float,
        popupWidth: Int,
        popupHeight: Int,
    ) {
        val windowLocation = IntArray(2)
        anchor.getLocationInWindow(windowLocation)

        val screenX = (windowLocation[0] + leftInAnchor).roundToInt()
        val screenY = (windowLocation[1] + topInAnchor).roundToInt()

        if (popupWindow.isShowing) {
            popupWindow.update(screenX, screenY, popupWidth, popupHeight)
        } else {
            popupWindow.width = popupWidth
            popupWindow.height = popupHeight
            popupWindow.showAtLocation(anchor, Gravity.NO_GRAVITY, screenX, screenY)
        }
    }

    private class OverlayCanvasView(context: Context) : View(context) {
        private enum class Mode {
            PREVIEW,
            GRID,
            FLICK_CROSS,
        }

        private var mode: Mode = Mode.PREVIEW
        private var previewLabel: String = ""
        private var gridItems: List<PopupItem> = emptyList()
        private var gridLayout: PopupGridLayout? = null
        private var selectedIndex: Int = 0
        private var flickSpec: FlickSpec? = null
        private var flickCrossLayout: FlickCrossPopupLayout? = null
        private var selectedFlickDirection: FlickDirection = FlickDirection.CENTER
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
            this.mode = Mode.PREVIEW
            this.previewLabel = label
            this.gridLayout = null
            this.flickCrossLayout = null
            this.theme = theme
            this.density = density
            invalidate()
        }

        fun configureGrid(
            items: List<PopupItem>,
            gridLayout: PopupGridLayout,
            selectedIndex: Int,
            theme: KeyboardTheme,
            density: Float,
        ) {
            this.mode = Mode.GRID
            this.gridItems = items
            this.gridLayout = gridLayout
            this.selectedIndex = selectedIndex
            this.flickCrossLayout = null
            this.theme = theme
            this.density = density
            invalidate()
        }

        fun configureFlickCross(
            spec: FlickSpec,
            crossLayout: FlickCrossPopupLayout,
            selectedDirection: FlickDirection,
            theme: KeyboardTheme,
            density: Float,
        ) {
            this.mode = Mode.FLICK_CROSS
            this.flickSpec = spec
            this.flickCrossLayout = crossLayout
            this.selectedFlickDirection = selectedDirection
            this.gridLayout = null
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

        fun updateFlickDirection(direction: FlickDirection) {
            if (selectedFlickDirection != direction) {
                selectedFlickDirection = direction
                invalidate()
            }
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            if (mode == Mode.FLICK_CROSS) {
                drawFlickCross(canvas)
                return
            }

            val corner = 8f * density
            val strokeW = 1f * density
            boundsRect.set(strokeW, strokeW, w - strokeW, h - strokeW)

            bgPaint.color = theme.popupBackground
            borderPaint.color = theme.popupBorder
            borderPaint.strokeWidth = strokeW
            canvas.drawRoundRect(boundsRect, corner, corner, bgPaint)
            canvas.drawRoundRect(boundsRect, corner, corner, borderPaint)

            textPaint.color = theme.keyText
            if (mode == Mode.PREVIEW) {
                textPaint.textSize = if (previewLabel.length > 2) 18f * density else 26f * density
                val baseline = h * 0.5f - (textPaint.descent() + textPaint.ascent()) * 0.5f
                canvas.drawText(previewLabel, w * 0.5f, baseline, textPaint)
            } else {
                val activeGrid = gridLayout ?: return
                val cellInset = 2f * density
                for (cell in activeGrid.cells) {
                    val item = gridItems.getOrNull(cell.itemIndex) ?: continue
                    if (cell.itemIndex == selectedIndex) {
                        highlightPaint.color = theme.popupHighlight
                        itemRect.set(
                            cell.left + cellInset,
                            cell.top + cellInset,
                            cell.right - cellInset,
                            cell.bottom - cellInset,
                        )
                        canvas.drawRoundRect(itemRect, 6f * density, 6f * density, highlightPaint)
                    }
                    val cx = (cell.left + cell.right) * 0.5f
                    val cy = (cell.top + cell.bottom) * 0.5f
                    val baseTextSize = if (item.label.length > 2) 14f * density else 19f * density
                    var resolvedSize = min(baseTextSize, activeGrid.cellWidth * 0.62f).coerceAtLeast(9.5f * density)
                    textPaint.textSize = resolvedSize
                    val maxItemWidth = (cell.right - cell.left - cellInset * 2f - 4f * density).coerceAtLeast(1f)
                    val measured = textPaint.measureText(item.label)
                    if (measured > maxItemWidth) {
                        resolvedSize = (resolvedSize * (maxItemWidth / measured)).coerceAtLeast(8.5f * density)
                        textPaint.textSize = resolvedSize
                    }
                    val itemBaseline = cy - (textPaint.descent() + textPaint.ascent()) * 0.5f
                    canvas.drawText(item.label, cx, itemBaseline, textPaint)
                }
            }
        }

        private fun drawFlickCross(canvas: Canvas) {
            val spec = flickSpec ?: return
            val layout = flickCrossLayout ?: return
            val corner = theme.keyCornerRadiusDp * density
            val strokeW = 1f * density
            borderPaint.color = theme.popupBorder
            borderPaint.strokeWidth = strokeW
            textPaint.color = theme.keyText

            for ((dir, cell) in layout.cells) {
                val isSelected = dir == selectedFlickDirection
                itemRect.set(cell.left, cell.top, cell.right, cell.bottom)
                bgPaint.color = if (isSelected) theme.popupHighlight else theme.popupBackground
                canvas.drawRoundRect(itemRect, corner, corner, bgPaint)
                canvas.drawRoundRect(itemRect, corner, corner, borderPaint)

                val ch = spec.textFor(dir)
                val cx = (cell.left + cell.right) * 0.5f
                val cy = (cell.top + cell.bottom) * 0.5f
                val maxSize = min(cell.right - cell.left, cell.bottom - cell.top) * 0.52f
                textPaint.textSize = (20f * density).coerceAtMost(maxSize).coerceAtLeast(11f * density)
                val baseline = cy - (textPaint.descent() + textPaint.ascent()) * 0.5f
                canvas.drawText(ch, cx, baseline, textPaint)
            }
        }
    }

    internal companion object {
        private const val EDGE_PAD_DP = 4f
        private const val HORIZONTAL_PAD_DP = 6f
        private const val VERTICAL_PAD_DP = 5f
        private const val PREFERRED_CELL_WIDTH_DP = 42f
        private const val WIDE_CELL_WIDTH_DP = 64f
        private const val CELL_HEIGHT_DP = 46f
        private const val VERTICAL_GAP_FROM_KEY_DP = 6f
        private const val FLICK_GAP_DP = 3f
        private const val FLICK_OUTER_PAD_DP = 2f

        /** Delegates popup geometry computation to pure-Kotlin [PopupGridCalculator]. */
        internal fun computePopupGrid(
            anchorWidth: Int,
            keyCenterX: Float,
            keyTopY: Float,
            preferredCellWidth: Float,
            cellHeight: Float,
            horizontalPad: Float,
            verticalPad: Float,
            verticalGapFromKey: Float,
            edgePad: Float,
            itemCount: Int,
            paddingLeft: Int = 0,
            paddingRight: Int = 0,
        ): PopupGridLayout = PopupGridCalculator.compute(
            itemCount = itemCount,
            anchorWidth = anchorWidth,
            keyCenterX = keyCenterX,
            keyTopY = keyTopY,
            preferredCellWidth = preferredCellWidth,
            cellHeight = cellHeight,
            horizontalPad = horizontalPad,
            verticalPad = verticalPad,
            verticalGapFromKey = verticalGapFromKey,
            edgePad = edgePad,
            paddingLeft = paddingLeft,
            paddingRight = paddingRight,
        )
    }
}
