package me.htetoowai.latkwat.engine.my

import me.htetoowai.latkwat.core.EditorContext
import me.htetoowai.latkwat.core.FieldType
import me.htetoowai.latkwat.core.KeyCodes
import me.htetoowai.latkwat.core.KeyRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BurmeseKeymapsTest {

    private fun rowTotalWeight(row: KeyRow): Float =
        row.keys.sumOf { (it.leftGapWeight + it.widthWeight).toDouble() }.toFloat() + row.trailingGapWeight

    @Test
    fun `number bar has 10 Myanmar digits totaling 100 percent`() {
        val digits = BurmeseKeymaps.numberBarDigits
        assertEquals(listOf("၁", "၂", "၃", "၄", "၅", "၆", "၇", "၈", "၉", "၀"), digits.map { it.label })
        assertEquals(100f, digits.sumOf { it.widthWeight.toDouble() }.toFloat(), 0.01f)
    }

    @Test
    fun `alphabet layout matches row 0 gap, row 2 stagger, 12-8x9_5-12 row 3, and 22 DT keys`() {
        val layout = BurmeseKeymaps.alphabetLayout(EditorContext())
        assertEquals(5, layout.rows.size)
        layout.rows.forEach { row ->
            assertEquals(100f, rowTotalWeight(row), 0.01f)
        }

        // Row 0: OPEN_SETTINGS (10%) + SWITCH_LAYOUT (10%) + HANDWRITING_TOGGLE (10%) + PASTE (10%) + NUM_BAR_MY (-83) + 5 consonants
        val row0 = layout.rows[0]
        assertEquals(10, row0.keys.size)
        assertEquals(KeyCodes.OPEN_SETTINGS, row0.keys[0].code)
        assertEquals(10f, row0.keys[0].widthWeight, 0.01f)
        assertEquals("Settings", row0.keys[0].label)
        assertEquals(KeyCodes.SWITCH_LAYOUT, row0.keys[1].code)
        assertEquals(10f, row0.keys[1].widthWeight, 0.01f)
        assertEquals("မြန်", row0.keys[1].label)
        assertFalse(row0.keys[1].enabled)
        assertEquals(KeyCodes.HANDWRITING_TOGGLE, row0.keys[2].code)
        assertEquals(10f, row0.keys[2].widthWeight, 0.01f)
        assertEquals(KeyCodes.CLIPBOARD, row0.keys[3].code)
        assertEquals(KeyCodes.PASTE, row0.keys[3].longPressCode)
        assertEquals(10f, row0.keys[3].widthWeight, 0.01f)
        assertEquals(KeyCodes.NUM_BAR_MY, row0.keys[4].code)
        assertEquals(0f, row0.keys[4].leftGapWeight, 0.01f)
        assertEquals(listOf("ဏ", "ရ", "ဂ", "ဝ", "ဟ"), row0.keys.drop(5).map { it.label })
        assertEquals("ဋ္ဌ", row0.keys[6].shiftedLabel)
        assertEquals(KeyCodes.MACRO_TTA_TTHA, row0.keys[6].shiftedCode)
        assertEquals("ဏ္ဍ", row0.keys[7].shiftedLabel)
        assertEquals(KeyCodes.MACRO_NNA_DDA, row0.keys[7].shiftedCode)

        // Row 1: Shift+မ macro 4502
        val mKey = layout.rows[1].keys[3]
        assertEquals("မ", mKey.label)
        assertEquals("၎င်း", mKey.shiftedLabel)
        assertEquals(KeyCodes.MACRO_LAKAUNG, mKey.shiftedCode)

        // Row 2: 5% left gap + 9x10% + 5% trailing gap
        val row2 = layout.rows[2]
        assertEquals(9, row2.keys.size)
        assertEquals(5f, row2.keys[0].leftGapWeight, 0.01f)
        assertEquals(5f, row2.trailingGapWeight, 0.01f)
        assertTrue(row2.keys[0].label.startsWith("\u25CC"))

        // Row 3: 12% Shift + 8x9.5% + 12% Backspace
        val row3 = layout.rows[3]
        assertEquals(10, row3.keys.size)
        assertEquals(KeyCodes.SHIFT, row3.keys.first().code)
        assertEquals(12f, row3.keys.first().widthWeight, 0.01f)
        assertTrue(row3.keys.subList(1, 9).all { it.widthWeight == 9.5f })
        assertEquals(KeyCodes.DELETE, row3.keys.last().code)
        assertNull(row3.keys.last().shiftedCode)
        assertEquals(12f, row3.keys.last().widthWeight, 0.01f)

        // Verify all 22 [DT] keys have 1-item popups and zero U+25CC in emitted codes
        val allAlphaKeys = layout.rows.flatMap { it.keys }
        val dtKeys = allAlphaKeys.filter { it.doubleTapCode != null }
        assertEquals(22, dtKeys.size)
        assertTrue(dtKeys.all { it.popupItems.size == 1 && it.popupItems.first().code == it.doubleTapCode })
        for (k in allAlphaKeys) {
            assertFalse(k.code == 0x25CC)
            assertFalse(k.doubleTapCode == 0x25CC)
            assertFalse(k.shiftedCode == 0x25CC)
            assertTrue(k.popupItems.none { it.code == 0x25CC })
        }

        // Row 4 Standard: Globe(15), Virama(10 with longPress SYMBOLS), Space(50), Period(10), Enter(15)
        val row4 = layout.rows[4]
        assertEquals(5, row4.keys.size)
        assertEquals(KeyCodes.VIRAMA, row4.keys[1].code)
        assertEquals(KeyCodes.VIRAMA, row4.keys[1].shiftedCode)
        assertEquals(KeyCodes.SYMBOLS, row4.keys[1].longPressCode)
        assertEquals("Lat Kwat", row4.keys[2].label)
        assertEquals(KeyCodes.SETTINGS, row4.keys[2].longPressCode)
        assertEquals(50f, row4.keys[2].widthWeight, 0.01f)
    }

    @Test
    fun `url email and symbol bottom rows match spec weights and virama-or-symbols placement`() {
        val urlBottom = BurmeseKeymaps.alphabetLayout(EditorContext(fieldType = FieldType.URL)).rows.last()
        assertEquals(100f, rowTotalWeight(urlBottom), 0.01f)
        assertEquals(listOf(KeyCodes.GLOBE, KeyCodes.VIRAMA, KeyCodes.DOMAIN, KeyCodes.SPACE, '.'.code, KeyCodes.ENTER), urlBottom.keys.map { it.code })
        assertEquals(KeyCodes.SYMBOLS, urlBottom.keys[1].longPressCode)
        assertEquals(40f, urlBottom.keys[3].widthWeight, 0.01f)

        val emailBottom = BurmeseKeymaps.alphabetLayout(EditorContext(fieldType = FieldType.EMAIL)).rows.last()
        assertEquals(100f, rowTotalWeight(emailBottom), 0.01f)
        assertEquals(listOf(KeyCodes.GLOBE, KeyCodes.SYMBOLS, '@'.code, KeyCodes.SPACE, KeyCodes.DOMAIN, '.'.code, KeyCodes.ENTER), emailBottom.keys.map { it.code })
        assertEquals("#12", emailBottom.keys[1].label)

        val symMain = BurmeseKeymaps.symbolsMainLayout(EditorContext())
        assertEquals(4, symMain.rows.size)
        assertNotNull(symMain.rows.last().keys.firstOrNull { it.code == KeyCodes.SYMBOLS })
        symMain.rows.forEach { assertEquals(100f, rowTotalWeight(it), 0.01f) }

        val symAlt = BurmeseKeymaps.symbolsAltLayout(EditorContext())
        assertEquals(4, symAlt.rows.size)
        symAlt.rows.forEach { assertEquals(100f, rowTotalWeight(it), 0.01f) }

        val numpad = BurmeseKeymaps.symbolsNumpadLayout()
        assertEquals(4, numpad.rows.size)
        numpad.rows.forEach { assertEquals(100f, rowTotalWeight(it), 0.01f) }
    }

    @Test
    fun `row 2 dead-space left right edge and internal gap taps resolve to E and visarga while keeping stagger`() {
        val layout = BurmeseKeymaps.alphabetLayout(EditorContext())
        val viewWidth = 1080
        val rowHeightPx = 168f
        val topBottomPadPx = 12f
        val viewHeight = (topBottomPadPx * 2f + layout.rows.size * rowHeightPx).toInt()
        val boxes = me.htetoowai.latkwat.core.KeyboardGeometryCalculator.compute(
            layout = layout,
            viewWidth = viewWidth,
            viewHeight = viewHeight,
            rowHeightPx = rowHeightPx,
            topBottomPadPx = topBottomPadPx,
            outerHorizontalPadPx = 7.5f,
            keyGapHPx = 7.5f,
            keyGapVPx = 6.75f,
        )

        // Row 2 starts with U+1031 ('ေ') and ends with U+1038 ('း').
        val row2First = boxes.first { it.rowIndex == 2 && it.colIndex == 0 }
        val row2Second = boxes.first { it.rowIndex == 2 && it.colIndex == 1 }
        val row2Last = boxes.last { it.rowIndex == 2 }
        assertEquals(0x1031, row2First.spec.code)
        assertEquals(0x1038, row2Last.spec.code)

        val row2MidY = row2First.drawBounds.centerY
        assertTrue(row2First.drawBounds.left > 50f)
        assertTrue(row2Last.drawBounds.right < viewWidth - 50f)

        assertEquals(0x1031, me.htetoowai.latkwat.core.KeyboardGeometryCalculator.findKeyAt(boxes, 1f, row2MidY)?.spec?.code)
        assertEquals(0x1038, me.htetoowai.latkwat.core.KeyboardGeometryCalculator.findKeyAt(boxes, viewWidth - 1f, row2MidY)?.spec?.code)

        val gapMidX = (row2First.drawBounds.right + row2Second.drawBounds.left) * 0.5f
        assertEquals(0x1031, me.htetoowai.latkwat.core.KeyboardGeometryCalculator.findKeyAt(boxes, gapMidX - 1f, row2MidY)?.spec?.code)
        assertEquals(row2Second.spec.code, me.htetoowai.latkwat.core.KeyboardGeometryCalculator.findKeyAt(boxes, gapMidX + 1f, row2MidY)?.spec?.code)
    }
}
