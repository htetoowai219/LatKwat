package me.htetoowai.latkwat.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PopupOverlayControllerTest {

    @Test
    fun `wide 12-item period strip shrinks and clamps within 360dp anchor bounds`() {
        val density = 3f
        val anchorWidth = (360f * density).toInt() // 1080px
        val edgePad = 4f * density
        val horizontalPad = 6f * density
        val preferredItemWidth = 42f * density

        val layout = PopupOverlayController.computeStripLayout(
            anchorWidth = anchorWidth,
            keyCenterX = anchorWidth * 0.80f,
            preferredItemWidth = preferredItemWidth,
            horizontalPad = horizontalPad,
            edgePad = edgePad,
            itemCount = 12,
        )

        assertTrue(layout.left >= edgePad)
        assertTrue(layout.left + layout.totalWidth <= anchorWidth - edgePad)
        assertTrue(layout.itemWidth > 0f)
        assertTrue(layout.itemWidth < preferredItemWidth)
    }

    @Test
    fun `10-item 'a' strip near left edge clamps cleanly inside anchor bounds`() {
        val density = 3f
        val anchorWidth = (360f * density).toInt()
        val edgePad = 4f * density
        val horizontalPad = 6f * density
        val preferredItemWidth = 42f * density

        val layout = PopupOverlayController.computeStripLayout(
            anchorWidth = anchorWidth,
            keyCenterX = anchorWidth * 0.10f,
            preferredItemWidth = preferredItemWidth,
            horizontalPad = horizontalPad,
            edgePad = edgePad,
            itemCount = 10,
        )

        assertTrue(layout.left >= edgePad)
        assertTrue(layout.left + layout.totalWidth <= anchorWidth - edgePad)
        assertTrue(layout.itemWidth > 0f)
    }

    @Test
    fun `short 2-item strips preserve preferred item width and clamp right edge`() {
        val density = 3f
        val anchorWidth = (360f * density).toInt()
        val edgePad = 4f * density
        val horizontalPad = 6f * density
        val preferredItemWidth = 42f * density

        val rightEdgeLayout = PopupOverlayController.computeStripLayout(
            anchorWidth = anchorWidth,
            keyCenterX = anchorWidth * 0.95f,
            preferredItemWidth = preferredItemWidth,
            horizontalPad = horizontalPad,
            edgePad = edgePad,
            itemCount = 2,
        )
        assertEquals(preferredItemWidth, rightEdgeLayout.itemWidth, 0.01f)
        assertTrue(rightEdgeLayout.left + rightEdgeLayout.totalWidth <= anchorWidth - edgePad + 0.01f)

        val middleLayout = PopupOverlayController.computeStripLayout(
            anchorWidth = anchorWidth,
            keyCenterX = anchorWidth * 0.25f,
            preferredItemWidth = preferredItemWidth,
            horizontalPad = horizontalPad,
            edgePad = edgePad,
            itemCount = 2,
        )
        assertEquals(preferredItemWidth, middleLayout.itemWidth, 0.01f)
        assertEquals(anchorWidth * 0.25f - middleLayout.totalWidth * 0.5f, middleLayout.left, 0.01f)
    }

    @Test
    fun `strip sizing and clamping respect left and right cutout or nav bar padding`() {
        val density = 3f
        val anchorWidth = 1080
        val paddingLeft = 96
        val paddingRight = 144
        val edgePad = 4f * density
        val horizontalPad = 6f * density
        val preferredItemWidth = 42f * density

        val layout = PopupOverlayController.computeStripLayout(
            anchorWidth = anchorWidth,
            keyCenterX = anchorWidth - paddingRight - 40f,
            preferredItemWidth = preferredItemWidth,
            horizontalPad = horizontalPad,
            edgePad = edgePad,
            itemCount = 12,
            paddingLeft = paddingLeft,
            paddingRight = paddingRight,
        )

        assertTrue(layout.left >= paddingLeft + edgePad)
        assertTrue(layout.left + layout.totalWidth <= anchorWidth - paddingRight - edgePad)
        assertTrue(layout.itemWidth > 0f)
    }
}
