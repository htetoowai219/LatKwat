package me.htetoowai.latkwat.core

/** Axis-aligned rectangle in view pixel coordinates (`Float`). */
data class KeyBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float
        get() = (right - left).coerceAtLeast(0f)

    val height: Float
        get() = (bottom - top).coerceAtLeast(0f)

    val centerX: Float
        get() = (left + right) * 0.5f

    val centerY: Float
        get() = (top + bottom) * 0.5f

    fun contains(
        x: Float,
        y: Float,
        inclusiveRight: Boolean = false,
        inclusiveBottom: Boolean = false,
    ): Boolean {
        val inX = x >= left && if (inclusiveRight) x <= right else x < right
        val inY = y >= top && if (inclusiveBottom) y <= bottom else y < bottom
        return inX && inY
    }
}

/** Pair of touch hit-rect ([hitBounds]) and rendered visual key-rect ([drawBounds]). */
data class KeyGeometryBox(
    val spec: KeySpec,
    val rowIndex: Int,
    val colIndex: Int,
    val hitBounds: KeyBounds,
    val drawBounds: KeyBounds,
)

/**
 * Pure-Kotlin keybox layout calculator separating staggered visual key bounds from dead-space-free
 * touch hit rects across every row.
 */
object KeyboardGeometryCalculator {

    fun compute(
        layout: KeyboardLayout,
        viewWidth: Int,
        viewHeight: Int,
        rowHeightPx: Float,
        topBottomPadPx: Float,
        outerHorizontalPadPx: Float,
        keyGapHPx: Float,
        keyGapVPx: Float,
        paddingLeft: Int = 0,
        paddingTop: Int = 0,
        paddingRight: Int = 0,
    ): List<KeyGeometryBox> {
        if (viewWidth <= 0 || viewHeight <= 0 || layout.rows.isEmpty()) {
            return emptyList()
        }

        val totalWidth = viewWidth.toFloat()
        val totalHeight = viewHeight.toFloat()
        val usableWidth = (viewWidth - paddingLeft - paddingRight).coerceAtLeast(0).toFloat()
        val contentWidth = (usableWidth - 2f * outerHorizontalPadPx).coerceAtLeast(0f)
        val contentStartX = paddingLeft.toFloat() + outerHorizontalPadPx
        val contentStartY = paddingTop.toFloat() + topBottomPadPx

        // Precompute visual draw bounds per row so adjacent rows/keys can split internal gaps cleanly.
        data class RawKeyCell(
            val spec: KeySpec,
            val drawBounds: KeyBounds,
        )

        val rowCount = layout.rows.size
        val rowCells = ArrayList<List<RawKeyCell>>(rowCount)

        for (rowIndex in 0 until rowCount) {
            val row = layout.rows[rowIndex]
            val slotTop = contentStartY + rowIndex * rowHeightPx
            val slotBottom = slotTop + rowHeightPx
            val drawTop = (slotTop + keyGapVPx).coerceAtMost(slotBottom)
            val drawBottom = (slotBottom - keyGapVPx).coerceAtLeast(drawTop)

            var currentX = contentStartX
            val cells = ArrayList<RawKeyCell>(row.keys.size)
            for (spec in row.keys) {
                currentX += contentWidth * (spec.leftGapWeight / 100f)
                val slotWidth = contentWidth * (spec.widthWeight / 100f)
                val drawLeft = (currentX + keyGapHPx).coerceAtMost(currentX + slotWidth)
                val drawRight = (currentX + slotWidth - keyGapHPx).coerceAtLeast(drawLeft)
                cells.add(
                    RawKeyCell(
                        spec = spec,
                        drawBounds = KeyBounds(drawLeft, drawTop, drawRight, drawBottom),
                    ),
                )
                currentX += slotWidth
            }
            rowCells.add(cells)
        }

        val result = ArrayList<KeyGeometryBox>(layout.rows.sumOf { it.keys.size })
        val lastRowIndex = rowCount - 1

        for (rowIndex in 0 until rowCount) {
            val cells = rowCells[rowIndex]
            if (cells.isEmpty()) continue

            val rowDrawTop = cells[0].drawBounds.top
            val rowDrawBottom = cells[0].drawBounds.bottom
            val hitTop = if (rowIndex == 0) {
                0f
            } else {
                val prevRow = rowCells.subList(0, rowIndex).lastOrNull { it.isNotEmpty() }
                if (prevRow == null) 0f else (prevRow[0].drawBounds.bottom + rowDrawTop) * 0.5f
            }
            val hitBottom = if (rowIndex == lastRowIndex) {
                totalHeight
            } else {
                val nextRow = rowCells.subList(rowIndex + 1, rowCount).firstOrNull { it.isNotEmpty() }
                if (nextRow == null) totalHeight else (rowDrawBottom + nextRow[0].drawBounds.top) * 0.5f
            }

            val lastColIndex = cells.lastIndex
            for (colIndex in 0 until cells.size) {
                val cell = cells[colIndex]
                val hitLeft = if (colIndex == 0) {
                    0f
                } else {
                    (cells[colIndex - 1].drawBounds.right + cell.drawBounds.left) * 0.5f
                }
                val hitRight = if (colIndex == lastColIndex) {
                    totalWidth
                } else {
                    (cell.drawBounds.right + cells[colIndex + 1].drawBounds.left) * 0.5f
                }
                result.add(
                    KeyGeometryBox(
                        spec = cell.spec,
                        rowIndex = rowIndex,
                        colIndex = colIndex,
                        hitBounds = KeyBounds(hitLeft, hitTop, hitRight, hitBottom),
                        drawBounds = cell.drawBounds,
                    ),
                )
            }
        }
        return result
    }

    /** Resolves a touch coordinate `(x, y)` to a [KeyGeometryBox], returning null outside bounds. */
    fun findKeyAt(
        boxes: List<KeyGeometryBox>,
        x: Float,
        y: Float,
    ): KeyGeometryBox? {
        if (boxes.isEmpty()) return null
        val maxRight = boxes.maxOf { it.hitBounds.right }
        val maxBottom = boxes.maxOf { it.hitBounds.bottom }
        for (box in boxes) {
            val inclusiveRight = box.hitBounds.right >= maxRight
            val inclusiveBottom = box.hitBounds.bottom >= maxBottom
            if (box.hitBounds.contains(x, y, inclusiveRight = inclusiveRight, inclusiveBottom = inclusiveBottom)) {
                return box
            }
        }
        return null
    }
}
