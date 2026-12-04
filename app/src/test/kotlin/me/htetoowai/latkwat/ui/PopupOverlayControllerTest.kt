package me.htetoowai.latkwat.ui

import me.htetoowai.latkwat.prefs.KeyFontSizePreset
import me.htetoowai.latkwat.prefs.KeyboardHeightPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PopupOverlayControllerTest {

    @Test
    fun `wide 12-item period grid wraps 2x6 anchors item 0 above keyCenterX and clamps within bounds`() {
        val density = 3f
        val anchorWidth = (360f * density).toInt() // 1080px
        val edgePad = 4f * density
        val horizontalPad = 6f * density
        val verticalPad = 5f * density
        val preferredCellWidth = 42f * density
        val cellHeight = 46f * density
        val keyCenterX = anchorWidth * 0.80f

        val layout = PopupOverlayController.computePopupGrid(
            anchorWidth = anchorWidth,
            keyCenterX = keyCenterX,
            keyTopY = 500f,
            preferredCellWidth = preferredCellWidth,
            cellHeight = cellHeight,
            horizontalPad = horizontalPad,
            verticalPad = verticalPad,
            verticalGapFromKey = 6f * density,
            edgePad = edgePad,
            itemCount = 12,
        )

        assertEquals(6, layout.colCount)
        assertEquals(2, layout.rowCount)
        assertEquals(0, layout.defaultSelectedIndex)
        assertTrue(layout.left >= edgePad)
        assertTrue(layout.left + layout.width <= anchorWidth - edgePad + 0.01f)
        assertEquals(preferredCellWidth, layout.cellWidth, 0.01f)
    }

    @Test
    fun `10-item a grid near left edge wraps 6 bottom plus 4 top and clamps cleanly inside bounds`() {
        val density = 3f
        val anchorWidth = (360f * density).toInt()
        val edgePad = 4f * density
        val horizontalPad = 6f * density
        val verticalPad = 5f * density
        val preferredCellWidth = 42f * density
        val cellHeight = 46f * density

        val layout = PopupOverlayController.computePopupGrid(
            anchorWidth = anchorWidth,
            keyCenterX = anchorWidth * 0.05f,
            keyTopY = 450f,
            preferredCellWidth = preferredCellWidth,
            cellHeight = cellHeight,
            horizontalPad = horizontalPad,
            verticalPad = verticalPad,
            verticalGapFromKey = 6f * density,
            edgePad = edgePad,
            itemCount = 10,
        )

        assertEquals(6, layout.colCount)
        assertEquals(2, layout.rowCount)
        assertEquals(0, layout.defaultSelectedIndex)
        assertTrue(layout.left >= edgePad)
        assertTrue(layout.left + layout.width <= anchorWidth - edgePad + 0.01f)

        val upperTarget = layout.cells[8]
        val hitIndex = layout.hitTest(
            layout.left + (upperTarget.left + upperTarget.right) * 0.5f,
            layout.top + (upperTarget.top + upperTarget.bottom) * 0.5f,
        )
        assertEquals(8, hitIndex)
    }

    @Test
    fun `short 2-item popups preserve preferred cell width and respect nav bar or cutout padding`() {
        val density = 3f
        val anchorWidth = 1080
        val paddingLeft = 96
        val paddingRight = 144
        val edgePad = 4f * density
        val horizontalPad = 6f * density
        val verticalPad = 5f * density
        val preferredCellWidth = 42f * density
        val cellHeight = 46f * density

        val layout = PopupOverlayController.computePopupGrid(
            anchorWidth = anchorWidth,
            keyCenterX = anchorWidth - paddingRight - 40f,
            keyTopY = 360f,
            preferredCellWidth = preferredCellWidth,
            cellHeight = cellHeight,
            horizontalPad = horizontalPad,
            verticalPad = verticalPad,
            verticalGapFromKey = 6f * density,
            edgePad = edgePad,
            itemCount = 2,
            paddingLeft = paddingLeft,
            paddingRight = paddingRight,
        )

        assertEquals(2, layout.colCount)
        assertEquals(1, layout.rowCount)
        assertEquals(preferredCellWidth, layout.cellWidth, 0.01f)
        assertTrue(layout.left >= paddingLeft + edgePad)
        assertTrue(layout.left + layout.width <= anchorWidth - paddingRight - edgePad + 0.01f)
    }

    @Test
    fun `keyboard height presets scale portrait and landscape with 40dp landscape floor`() {
        assertEquals(48f, KeyboardView.resolveEffectiveRowHeightDp(KeyboardHeightPreset.COMPACT, isLandscape = false), 0.01f)
        assertEquals(56f, KeyboardView.resolveEffectiveRowHeightDp(KeyboardHeightPreset.NORMAL, isLandscape = false), 0.01f)
        assertEquals(62f, KeyboardView.resolveEffectiveRowHeightDp(KeyboardHeightPreset.TALL, isLandscape = false), 0.01f)

        assertEquals(40f, KeyboardView.resolveEffectiveRowHeightDp(KeyboardHeightPreset.COMPACT, isLandscape = true), 0.01f)
        assertEquals(43.68f, KeyboardView.resolveEffectiveRowHeightDp(KeyboardHeightPreset.NORMAL, isLandscape = true), 0.01f)
        assertEquals(48.36f, KeyboardView.resolveEffectiveRowHeightDp(KeyboardHeightPreset.TALL, isLandscape = true), 0.01f)
    }

    @Test
    fun `clampTextSizeForBounds scales by KeyFontSizePreset and prevents tall Burmese glyph clipping in Compact height`() {
        val density = 3f
        val compactRowHeightPx = KeyboardView.resolveEffectiveRowHeightDp(KeyboardHeightPreset.COMPACT, isLandscape = false) * density
        val keyDrawHeightPx = compactRowHeightPx - 2f * KeyboardView.KEY_VERTICAL_GAP_DP * density
        val maxHeight = keyDrawHeightPx - 6f * density // Compact available vertical box
        val maxWidth = 90f

        // Normal glyph fits without clamping across Small / Normal / Large.
        val largeTarget = 20f * density * KeyFontSizePreset.LARGE.scale // 69px
        val unclampedLarge = KeyboardView.clampTextSizeForBounds(
            targetSize = largeTarget,
            measuredWidth = 60f,
            maxWidth = maxWidth,
            measuredLineHeight = 82f, // < maxHeight (~112.5px)
            maxHeight = maxHeight,
            minSize = 11f * density,
        )
        assertEquals(largeTarget, unclampedLarge, 0.01f)

        // Tall stacked Burmese cluster (e.g., ဋ္ဌ / ဏ္ဍ with 1.85x line height at Large) clamps cleanly to maxHeight.
        val tallLineHeight = largeTarget * 1.85f // 127.65px > 112.5px
        val clampedTall = KeyboardView.clampTextSizeForBounds(
            targetSize = largeTarget,
            measuredWidth = 70f,
            maxWidth = maxWidth,
            measuredLineHeight = tallLineHeight,
            maxHeight = maxHeight,
            minSize = 11f * density,
        )
        assertTrue("Expected tall Burmese cluster to clamp below Large target", clampedTall < largeTarget)
        val clampedLineHeight = tallLineHeight * (clampedTall / largeTarget)
        assertTrue("Expected clamped glyph height ($clampedLineHeight) <= $maxHeight", clampedLineHeight <= maxHeight + 0.01f)
    }
}
