package me.htetoowai.latkwat.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardGeometryCalculatorTest {

    @Test
    fun `outer hit bounds flush to view edges while visual draw bounds remain inset and staggered`() {
        val row0 = KeyRow(
            listOf(
                KeySpec(code = 'q'.code, label = "q", widthWeight = 50f),
                KeySpec(code = 'w'.code, label = "w", widthWeight = 50f),
            ),
        )
        val row1 = KeyRow(
            listOf(
                KeySpec(code = 'a'.code, label = "a", widthWeight = 45f, leftGapWeight = 5f),
                KeySpec(code = 'l'.code, label = "l", widthWeight = 45f),
            ),
            trailingGapWeight = 5f,
        )
        val layout = KeyboardLayout(
            rows = listOf(row0, row1),
            numberBarDigits = emptyList(),
            spaceLabel = "English",
            symbolsToggleLabel = "#12",
        )

        val boxes = KeyboardGeometryCalculator.compute(
            layout = layout,
            viewWidth = 1000,
            viewHeight = 400,
            rowHeightPx = 180f,
            topBottomPadPx = 20f,
            outerHorizontalPadPx = 10f,
            keyGapHPx = 5f,
            keyGapVPx = 4f,
        )

        assertEquals(4, boxes.size)
        val qBox = boxes[0]
        val wBox = boxes[1]
        val aBox = boxes[2]
        val lBox = boxes[3]

        // Outer edges extend flush to 0..viewWidth and 0..viewHeight.
        assertEquals(0f, qBox.hitBounds.left, 0.001f)
        assertEquals(0f, qBox.hitBounds.top, 0.001f)
        assertEquals(1000f, wBox.hitBounds.right, 0.001f)
        assertEquals(0f, aBox.hitBounds.left, 0.001f)
        assertEquals(1000f, lBox.hitBounds.right, 0.001f)
        assertEquals(400f, aBox.hitBounds.bottom, 0.001f)
        assertEquals(400f, lBox.hitBounds.bottom, 0.001f)

        // Internal horizontal and vertical boundaries split seamlessly with zero gap/overlap.
        assertEquals(qBox.hitBounds.right, wBox.hitBounds.left, 0.001f)
        assertEquals(aBox.hitBounds.right, lBox.hitBounds.left, 0.001f)
        assertEquals(qBox.hitBounds.bottom, aBox.hitBounds.top, 0.001f)
        assertEquals((qBox.drawBounds.bottom + aBox.drawBounds.top) * 0.5f, aBox.hitBounds.top, 0.001f)
        assertEquals((aBox.drawBounds.right + lBox.drawBounds.left) * 0.5f, aBox.hitBounds.right, 0.001f)

        // Staggered visual draw bounds stay inset from view edges.
        assertTrue(aBox.drawBounds.left > qBox.drawBounds.left + 40f)
        assertTrue(lBox.drawBounds.right < wBox.drawBounds.right - 40f)

        // Boundary and dead-space hits succeed, out-of-bounds return null.
        assertEquals(aBox.spec.code, KeyboardGeometryCalculator.findKeyAt(boxes, 0f, aBox.drawBounds.centerY)?.spec?.code)
        assertEquals(lBox.spec.code, KeyboardGeometryCalculator.findKeyAt(boxes, 1000f, lBox.drawBounds.centerY)?.spec?.code)
        assertEquals(qBox.spec.code, KeyboardGeometryCalculator.findKeyAt(boxes, 2f, 2f)?.spec?.code)
        assertEquals(lBox.spec.code, KeyboardGeometryCalculator.findKeyAt(boxes, 999f, 399f)?.spec?.code)
        assertNull(KeyboardGeometryCalculator.findKeyAt(boxes, -1f, 200f))
        assertNull(KeyboardGeometryCalculator.findKeyAt(boxes, 500f, -1f))
        assertNull(KeyboardGeometryCalculator.findKeyAt(boxes, 1001f, 200f))
        assertNull(KeyboardGeometryCalculator.findKeyAt(boxes, 500f, 401f))
    }

    @Test
    fun `dense coordinate sweep leaves zero uncovered interior dead space`() {
        val layout = KeyboardLayout(
            rows = listOf(
                KeyRow(
                    listOf(
                        KeySpec(code = 1, label = "1", widthWeight = 30f),
                        KeySpec(code = 2, label = "2", widthWeight = 40f, leftGapWeight = 10f),
                        KeySpec(code = 3, label = "3", widthWeight = 20f),
                    ),
                ),
                KeyRow(
                    listOf(
                        KeySpec(code = 4, label = "4", widthWeight = 45f, leftGapWeight = 5f),
                        KeySpec(code = 5, label = "5", widthWeight = 45f),
                    ),
                    trailingGapWeight = 5f,
                ),
            ),
            numberBarDigits = emptyList(),
            spaceLabel = "Test",
            symbolsToggleLabel = "#12",
        )
        val boxes = KeyboardGeometryCalculator.compute(
            layout = layout,
            viewWidth = 1080,
            viewHeight = 360,
            rowHeightPx = 170f,
            topBottomPadPx = 10f,
            outerHorizontalPadPx = 7.5f,
            keyGapHPx = 7.5f,
            keyGapVPx = 6.75f,
        )

        for (x in 0..1080 step 9) {
            for (y in 0..360 step 9) {
                assertNotNull("Expected key hit at ($x, $y)", KeyboardGeometryCalculator.findKeyAt(boxes, x.toFloat(), y.toFloat()))
            }
        }
    }
}
