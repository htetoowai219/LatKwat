package me.htetoowai.latkwat.core

import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

/** Single cell inside a 2D long-press popup grid using popup-local pixel coordinates. */
data class PopupCell(
    val itemIndex: Int,
    val col: Int,
    val rowFromBottom: Int,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

/** Computed 2D popup grid geometry positioned in anchor-view coordinates with 2D drag hit-testing. */
data class PopupGridLayout(
    val cells: List<PopupCell>,
    val left: Float,
    val top: Float,
    val width: Int,
    val height: Int,
    val cellWidth: Float,
    val cellHeight: Float,
    val colCount: Int,
    val rowCount: Int,
    val defaultSelectedIndex: Int = 0,
) {
    /**
     * Resolves an anchor-view touch point `(viewX, viewY)` to the matching popup item index,
     * clamping partial upper rows and out-of-bounds drags to the nearest populated cell on that row.
     */
    fun hitTest(viewX: Float, viewY: Float): Int {
        if (cells.isEmpty() || rowCount <= 0 || cellHeight <= 0f) return defaultSelectedIndex
        val localX = viewX - left
        val localY = viewY - top
        val verticalPadOffset = cells.minOf { it.top }
        val visualRowFromTop = floor((localY - verticalPadOffset) / cellHeight)
            .toInt()
            .coerceIn(0, rowCount - 1)
        val targetRowFromBottom = (rowCount - 1 - visualRowFromTop).coerceIn(0, rowCount - 1)

        var bestCell = cells.first()
        var bestDist = Float.MAX_VALUE
        for (cell in cells) {
            if (cell.rowFromBottom != targetRowFromBottom) continue
            val horizontalDist = when {
                localX < cell.left -> cell.left - localX
                localX > cell.right -> localX - cell.right
                else -> 0f
            }
            if (horizontalDist < bestDist) {
                bestDist = horizontalDist
                bestCell = cell
            }
        }
        return bestCell.itemIndex
    }
}

/** Pure-Kotlin 2D anchored popup grid calculator (`maxCols = 6`, bottom-to-top outward fill). */
object PopupGridCalculator {

    const val MAX_COLS: Int = 6

    fun compute(
        itemCount: Int,
        anchorWidth: Int,
        keyCenterX: Float,
        keyTopY: Float,
        preferredCellWidth: Float,
        cellHeight: Float,
        horizontalPad: Float,
        verticalPad: Float,
        verticalGapFromKey: Float,
        edgePad: Float,
        paddingLeft: Int = 0,
        paddingRight: Int = 0,
        maxCols: Int = MAX_COLS,
    ): PopupGridLayout {
        if (itemCount <= 0) {
            return PopupGridLayout(
                cells = emptyList(),
                left = (paddingLeft + edgePad),
                top = keyTopY - verticalGapFromKey,
                width = 1,
                height = 1,
                cellWidth = preferredCellWidth.coerceAtLeast(1f),
                cellHeight = cellHeight.coerceAtLeast(1f),
                colCount = 0,
                rowCount = 0,
                defaultSelectedIndex = 0,
            )
        }

        val resolvedMaxCols = maxCols.coerceAtLeast(1)
        val colCount = min(itemCount, resolvedMaxCols)
        val rowCount = (itemCount + resolvedMaxCols - 1) / resolvedMaxCols

        val minLeft = paddingLeft + edgePad
        val maxPopupWidth = (anchorWidth - paddingLeft - paddingRight - edgePad * 2f).coerceAtLeast(1f)
        val rawWidth = colCount * preferredCellWidth + horizontalPad * 2f
        val totalWidth: Int
        val cellWidth: Float
        if (rawWidth <= maxPopupWidth) {
            totalWidth = rawWidth.roundToInt().coerceAtLeast(1)
            cellWidth = preferredCellWidth.coerceAtLeast(1f)
        } else {
            totalWidth = maxPopupWidth.toInt().coerceAtLeast(1)
            cellWidth = ((totalWidth - horizontalPad * 2f) / colCount).coerceAtLeast(1f)
        }

        val totalHeight = (rowCount * cellHeight + verticalPad * 2f).roundToInt().coerceAtLeast(1)

        val contentCenterX = paddingLeft + (anchorWidth - paddingLeft - paddingRight) * 0.5f
        val fillRightToLeft = keyCenterX >= contentCenterX
        val anchorCol = if (fillRightToLeft) colCount - 1 else 0
        val anchorCellCenterLocalX = horizontalPad + (anchorCol + 0.5f) * cellWidth

        val desiredLeft = keyCenterX - anchorCellCenterLocalX
        val maxLeft = (anchorWidth - paddingRight - totalWidth - edgePad).coerceAtLeast(minLeft)
        val clampedLeft = desiredLeft.coerceIn(minLeft, maxLeft)
        val popupTop = keyTopY - totalHeight - verticalGapFromKey

        val cells = ArrayList<PopupCell>(itemCount)
        for (index in 0 until itemCount) {
            val rowFromBottom = index / colCount
            val offsetInRow = index % colCount
            val col = if (fillRightToLeft) colCount - 1 - offsetInRow else offsetInRow
            val visualRowFromTop = rowCount - 1 - rowFromBottom
            val cellLeft = horizontalPad + col * cellWidth
            val cellTop = verticalPad + visualRowFromTop * cellHeight
            cells.add(
                PopupCell(
                    itemIndex = index,
                    col = col,
                    rowFromBottom = rowFromBottom,
                    left = cellLeft,
                    top = cellTop,
                    right = cellLeft + cellWidth,
                    bottom = cellTop + cellHeight,
                ),
            )
        }

        return PopupGridLayout(
            cells = cells,
            left = clampedLeft,
            top = popupTop,
            width = totalWidth,
            height = totalHeight,
            cellWidth = cellWidth,
            cellHeight = cellHeight,
            colCount = colCount,
            rowCount = rowCount,
            defaultSelectedIndex = 0,
        )
    }
}
