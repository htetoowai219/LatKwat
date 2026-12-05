package me.htetoowai.latkwat.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FlickModelsTest {

    @Test
    fun `deadzone boundary returns center at and inside 26dp`() {
        val density = 3f
        val deadzonePx = FlickGestureDetector.DEADZONE_DP * density // 78f

        assertEquals(FlickDirection.CENTER, FlickGestureDetector.resolveDirection(0f, 0f, density))
        assertEquals(FlickDirection.CENTER, FlickGestureDetector.resolveDirection(deadzonePx, 0f, density))
        assertEquals(FlickDirection.CENTER, FlickGestureDetector.resolveDirection(-deadzonePx, 0f, density))
        assertEquals(FlickDirection.CENTER, FlickGestureDetector.resolveDirection(0f, deadzonePx, density))
        assertEquals(FlickDirection.CENTER, FlickGestureDetector.resolveDirection(0f, -deadzonePx, density))
        // Diagonal inside circle (55^2 + 55^2 = 6050 <= 78^2 = 6084)
        assertEquals(FlickDirection.CENTER, FlickGestureDetector.resolveDirection(55f, 55f, density))
        // Diagonal outside circle (56^2 + 56^2 = 6272 > 6084) -> bottom-right (45 deg -> DOWN)
        assertEquals(FlickDirection.DOWN, FlickGestureDetector.resolveDirection(56f, 56f, density))
    }

    @Test
    fun `45 degree quadrant boundaries select right down left up cleanly`() {
        val density = 2f
        val dist = 100f // well outside 52px deadzone

        // Cardinal axes
        assertEquals(FlickDirection.RIGHT, FlickGestureDetector.resolveDirection(dist, 0f, density))
        assertEquals(FlickDirection.DOWN, FlickGestureDetector.resolveDirection(0f, dist, density))
        assertEquals(FlickDirection.LEFT, FlickGestureDetector.resolveDirection(-dist, 0f, density))
        assertEquals(FlickDirection.UP, FlickGestureDetector.resolveDirection(0f, -dist, density))

        // Exact 45 degree boundaries: [-45, 45) -> RIGHT, [45, 135) -> DOWN, [-135, -45) -> UP, else LEFT
        assertEquals(FlickDirection.RIGHT, FlickGestureDetector.resolveDirection(100f, -99f, density))
        assertEquals(FlickDirection.DOWN, FlickGestureDetector.resolveDirection(100f, 100f, density))
        assertEquals(FlickDirection.DOWN, FlickGestureDetector.resolveDirection(-99f, 100f, density))
        assertEquals(FlickDirection.LEFT, FlickGestureDetector.resolveDirection(-100f, 100f, density))
        assertEquals(FlickDirection.LEFT, FlickGestureDetector.resolveDirection(-101f, -100f, density))
        assertEquals(FlickDirection.UP, FlickGestureDetector.resolveDirection(-100f, -100f, density))
        assertEquals(FlickDirection.RIGHT, FlickGestureDetector.resolveDirection(100f, -100f, density))
        assertEquals(FlickDirection.UP, FlickGestureDetector.resolveDirection(99f, -100f, density))
        assertEquals(FlickDirection.UP, FlickGestureDetector.resolveDirection(-99f, -100f, density))
    }

    @Test
    fun `drag out and return inside deadzone resolves back to center`() {
        val density = 3f
        assertEquals(FlickDirection.UP, FlickGestureDetector.resolveDirection(0f, -120f, density))
        assertEquals(FlickDirection.CENTER, FlickGestureDetector.resolveDirection(10f, -20f, density))
    }

    @Test
    fun `cross popup clamps horizontally and vertically near all edges`() {
        val density = 3f
        val cellW = 54f * density
        val cellH = 48f * density
        val gap = 4f * density
        val outerPad = 4f * density
        val anchorW = 360f * density
        val anchorH = 260f * density
        val topAllowance = 42f * density
        val edgePad = 4f * density

        // Row 1 Col 1 key near top-left edge
        val topLeftCross = FlickCrossPopupCalculator.compute(
            keyCenterX = anchorW * 0.25f,
            keyCenterY = 30f * density,
            cellWidth = cellW,
            cellHeight = cellH,
            gapPx = gap,
            outerPadPx = outerPad,
            minLeft = edgePad,
            maxRight = anchorW - edgePad,
            minTop = -topAllowance + edgePad,
            maxBottom = anchorH - edgePad,
        )
        assertTrue(topLeftCross.left >= edgePad)
        assertTrue(topLeftCross.top >= -topAllowance + edgePad)
        assertTrue(topLeftCross.left + topLeftCross.width <= anchorW - edgePad)

        // Key pushed flush to left edge clamps without clipping
        val farLeftCross = FlickCrossPopupCalculator.compute(
            keyCenterX = 20f * density,
            keyCenterY = 120f * density,
            cellWidth = cellW,
            cellHeight = cellH,
            gapPx = gap,
            outerPadPx = outerPad,
            minLeft = edgePad,
            maxRight = anchorW - edgePad,
            minTop = -topAllowance + edgePad,
            maxBottom = anchorH - edgePad,
        )
        assertEquals(edgePad, farLeftCross.left, 0.01f)

        // Key pushed flush to right/bottom edge clamps cleanly inside bounds
        val bottomRightCross = FlickCrossPopupCalculator.compute(
            keyCenterX = anchorW - 20f * density,
            keyCenterY = anchorH - 20f * density,
            cellWidth = cellW,
            cellHeight = cellH,
            gapPx = gap,
            outerPadPx = outerPad,
            minLeft = edgePad,
            maxRight = anchorW - edgePad,
            minTop = -topAllowance + edgePad,
            maxBottom = anchorH - edgePad,
        )
        assertEquals(anchorW - edgePad, bottomRightCross.left + bottomRightCross.width, 0.01f)
        assertEquals(anchorH - edgePad, bottomRightCross.top + bottomRightCross.height, 0.01f)
        assertEquals(5, bottomRightCross.cells.size)
    }
}
