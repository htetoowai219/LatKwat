package me.htetoowai.latkwat.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PopupGridCalculatorTest {

    @Test
    fun `12-item period popup lays out 2x6 right-to-left with item 0 directly above keyCenterX`() {
        val density = 3f
        val anchorWidth = (360f * density).toInt() // 1080px
        val edgePad = 4f * density
        val horizontalPad = 6f * density
        val verticalPad = 5f * density
        val preferredCellWidth = 42f * density
        val cellHeight = 46f * density
        val keyCenterX = anchorWidth * 0.80f // right-half key

        val grid = PopupGridCalculator.compute(
            itemCount = 12,
            anchorWidth = anchorWidth,
            keyCenterX = keyCenterX,
            keyTopY = 500f,
            preferredCellWidth = preferredCellWidth,
            cellHeight = cellHeight,
            horizontalPad = horizontalPad,
            verticalPad = verticalPad,
            verticalGapFromKey = 6f * density,
            edgePad = edgePad,
        )

        assertEquals(6, grid.colCount)
        assertEquals(2, grid.rowCount)
        assertEquals(0, grid.defaultSelectedIndex)
        assertEquals(12, grid.cells.size)

        // Item 0 sits in bottom row (rowFromBottom == 0), rightmost col (5), centered over keyCenterX
        val cell0 = grid.cells[0]
        assertEquals(0, cell0.rowFromBottom)
        assertEquals(5, cell0.col)
        val cell0CenterViewX = grid.left + (cell0.left + cell0.right) * 0.5f
        assertEquals(keyCenterX, cell0CenterViewX, 2f)

        // Item 5 sits at bottom-leftmost col (0); item 6 wraps directly above item 0 (col 5, rowFromBottom 1)
        assertEquals(0, grid.cells[5].rowFromBottom)
        assertEquals(0, grid.cells[5].col)
        assertEquals(1, grid.cells[6].rowFromBottom)
        assertEquals(5, grid.cells[6].col)
        assertEquals(1, grid.cells[11].rowFromBottom)
        assertEquals(0, grid.cells[11].col)

        assertTrue(grid.left >= edgePad)
        assertTrue(grid.left + grid.width <= anchorWidth - edgePad + 0.01f)
    }

    @Test
    fun `10-item a popup lays out 6 bottom plus 4 top left-to-right and clamps partial upper row hits`() {
        val density = 3f
        val anchorWidth = (360f * density).toInt()
        val edgePad = 4f * density
        val horizontalPad = 6f * density
        val verticalPad = 5f * density
        val preferredCellWidth = 42f * density
        val cellHeight = 46f * density
        val keyCenterX = anchorWidth * 0.15f // left-half key (clamped slightly or near left)

        val grid = PopupGridCalculator.compute(
            itemCount = 10,
            anchorWidth = anchorWidth,
            keyCenterX = keyCenterX,
            keyTopY = 400f,
            preferredCellWidth = preferredCellWidth,
            cellHeight = cellHeight,
            horizontalPad = horizontalPad,
            verticalPad = verticalPad,
            verticalGapFromKey = 6f * density,
            edgePad = edgePad,
        )

        assertEquals(6, grid.colCount)
        assertEquals(2, grid.rowCount)
        assertEquals(0, grid.defaultSelectedIndex)

        // Left-to-right bottom-to-top: item 0 at col 0 bottom row; items 6..9 at cols 0..3 top row
        assertEquals(0, grid.cells[0].rowFromBottom)
        assertEquals(0, grid.cells[0].col)
        assertEquals(0, grid.cells[5].rowFromBottom)
        assertEquals(5, grid.cells[5].col)
        assertEquals(1, grid.cells[6].rowFromBottom)
        assertEquals(0, grid.cells[6].col)
        assertEquals(1, grid.cells[9].rowFromBottom)
        assertEquals(3, grid.cells[9].col)

        // Hit-test directly inside item 0 -> returns 0
        val item0 = grid.cells[0]
        assertEquals(
            0,
            grid.hitTest(
                grid.left + (item0.left + item0.right) * 0.5f,
                grid.top + (item0.top + item0.bottom) * 0.5f,
            ),
        )

        // Hit-test directly inside item 7 (upper row col 1) -> returns 7
        val item7 = grid.cells[7]
        assertEquals(
            7,
            grid.hitTest(
                grid.left + (item7.left + item7.right) * 0.5f,
                grid.top + (item7.top + item7.bottom) * 0.5f,
            ),
        )

        // Hit-test in empty upper-row slot col 5 (above item 5) -> clamps to nearest populated cell on upper row (item 9 at col 3)
        val item5 = grid.cells[5]
        val emptyUpperX = grid.left + (item5.left + item5.right) * 0.5f
        val upperY = grid.top + (item7.top + item7.bottom) * 0.5f
        assertEquals(9, grid.hitTest(emptyUpperX, upperY))
    }

    @Test
    fun `short strips and cutout padding clamp cleanly without changing default index 0`() {
        val density = 3f
        val anchorWidth = 1080
        val paddingLeft = 96
        val paddingRight = 144
        val edgePad = 4f * density

        val shortGrid = PopupGridCalculator.compute(
            itemCount = 2,
            anchorWidth = anchorWidth,
            keyCenterX = anchorWidth - paddingRight - 30f,
            keyTopY = 300f,
            preferredCellWidth = 42f * density,
            cellHeight = 46f * density,
            horizontalPad = 6f * density,
            verticalPad = 5f * density,
            verticalGapFromKey = 6f * density,
            edgePad = edgePad,
            paddingLeft = paddingLeft,
            paddingRight = paddingRight,
        )

        assertEquals(2, shortGrid.colCount)
        assertEquals(1, shortGrid.rowCount)
        assertEquals(0, shortGrid.defaultSelectedIndex)
        assertEquals(1, shortGrid.cells[0].col)
        assertEquals(0, shortGrid.cells[1].col)
        assertTrue(shortGrid.left >= paddingLeft + edgePad)
        assertTrue(shortGrid.left + shortGrid.width <= anchorWidth - paddingRight - edgePad + 0.01f)
    }

    @Test
    fun `left-edge globe popup extends rightward from item 0 at col 0`() {
        val density = 3f
        val anchorWidth = (360f * density).toInt()
        val edgePad = 4f * density
        val globeCenterX = anchorWidth * 0.075f // Globe key centered inside left 15% slot

        val grid = PopupGridCalculator.compute(
            itemCount = 3,
            anchorWidth = anchorWidth,
            keyCenterX = globeCenterX,
            keyTopY = 500f,
            preferredCellWidth = 56f * density,
            cellHeight = 46f * density,
            horizontalPad = 6f * density,
            verticalPad = 5f * density,
            verticalGapFromKey = 6f * density,
            edgePad = edgePad,
        )

        assertEquals(3, grid.colCount)
        assertEquals(1, grid.rowCount)
        assertEquals(0, grid.defaultSelectedIndex)
        assertEquals(0, grid.cells[0].col)
        assertEquals(1, grid.cells[1].col)
        assertEquals(2, grid.cells[2].col)
        assertTrue(grid.cells[0].left < grid.cells[1].left)
        assertTrue(grid.cells[1].left < grid.cells[2].left)
        assertTrue(grid.left >= edgePad)
    }
}
