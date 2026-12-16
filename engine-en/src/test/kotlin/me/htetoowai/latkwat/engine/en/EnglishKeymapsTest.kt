package me.htetoowai.latkwat.engine.en

import me.htetoowai.latkwat.core.EditorContext
import me.htetoowai.latkwat.core.FieldType
import me.htetoowai.latkwat.core.KeyCodes
import me.htetoowai.latkwat.core.KeyRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EnglishKeymapsTest {

    private fun rowTotalWeight(row: KeyRow): Float =
        row.keys.sumOf { (it.leftGapWeight + it.widthWeight).toDouble() }.toFloat() + row.trailingGapWeight

    @Test
    fun `number bar has 10 digits totaling 100 percent`() {
        val digits = EnglishKeymaps.numberBarDigits
        assertEquals(listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"), digits.map { it.label })
        assertEquals(100f, digits.sumOf { it.widthWeight.toDouble() }.toFloat(), 0.01f)
    }

    @Test
    fun `alphabet layout matches clean MVP row 0, row 2 stagger, row 3, and non-ASR 50 percent spacebar`() {
        val layout = EnglishKeymaps.alphabetLayout(EditorContext())
        assertEquals(5, layout.rows.size)
        layout.rows.forEach { row ->
            assertEquals(100f, rowTotalWeight(row), 0.01f)
        }

        // Row 0: OPEN_SETTINGS (10%) + SWITCH_LAYOUT (10%) + HANDWRITING_TOGGLE (10%) + PASTE (10%) + NUM_BAR_EN (-82) + 5 punctuation keys
        val row0 = layout.rows[0]
        assertEquals(10, row0.keys.size)
        assertEquals(KeyCodes.OPEN_SETTINGS, row0.keys[0].code)
        assertEquals(10f, row0.keys[0].widthWeight, 0.01f)
        assertEquals("Settings", row0.keys[0].label)
        assertEquals(KeyCodes.SWITCH_LAYOUT, row0.keys[1].code)
        assertEquals(10f, row0.keys[1].widthWeight, 0.01f)
        assertEquals("ABC", row0.keys[1].label)
        assertTrue(!row0.keys[1].enabled)
        assertEquals(KeyCodes.HANDWRITING_TOGGLE, row0.keys[2].code)
        assertEquals(10f, row0.keys[2].widthWeight, 0.01f)
        assertEquals(KeyCodes.CLIPBOARD, row0.keys[3].code)
        assertEquals(KeyCodes.PASTE, row0.keys[3].longPressCode)
        assertEquals(10f, row0.keys[3].widthWeight, 0.01f)
        assertEquals(KeyCodes.NUM_BAR_EN, row0.keys[4].code)
        assertEquals(0f, row0.keys[4].leftGapWeight, 0.01f)
        assertEquals(listOf("?", "@", "'", "(", ")"), row0.keys.drop(5).map { it.label })
        assertEquals(listOf("!", "&", "\"", "#", "%"), row0.keys.drop(5).map { it.shiftedLabel })

        // Row 2: 5% left gap on 'a' + 5% trailing gap
        val row2 = layout.rows[2]
        assertEquals(9, row2.keys.size)
        assertEquals(5f, row2.keys[0].leftGapWeight, 0.01f)
        assertEquals(5f, row2.trailingGapWeight, 0.01f)

        // Row 3: 15% Shift + 7x10% + 15% Backspace
        val row3 = layout.rows[3]
        assertEquals(9, row3.keys.size)
        assertEquals(KeyCodes.SHIFT, row3.keys.first().code)
        assertEquals(KeyCodes.SHIFT_LOCK, row3.keys.first().longPressCode)
        assertEquals(15f, row3.keys.first().widthWeight, 0.01f)
        assertEquals(KeyCodes.DELETE, row3.keys.last().code)
        assertEquals(KeyCodes.DELETE_WORD, row3.keys.last().shiftedCode)
        assertEquals(15f, row3.keys.last().widthWeight, 0.01f)

        // Row 4: Non-ASR 5 keys with 50% spacebar
        val row4 = layout.rows[4]
        assertEquals(5, row4.keys.size)
        assertEquals(50f, row4.keys[2].widthWeight, 0.01f)
        assertEquals("Lat Kwat", layout.spaceLabel)
    }

    @Test
    fun `qwerty popups and hints match spec`() {
        val layout = EnglishKeymaps.alphabetLayout(EditorContext())
        val allKeys = layout.rows.flatMap { it.keys }

        val eKey = allKeys.first { it.label == "e" }
        assertEquals("è", eKey.hintLabel)
        assertEquals(listOf("è", "é", "ê", "ë", "ę", "ē", "€"), eKey.popupItems.map { it.label })

        val aKey = allKeys.first { it.label == "a" }
        assertEquals("@", aKey.hintLabel)
        assertEquals(listOf("@", "à", "á", "â", "ã", "ä", "å", "æ", "ą", "ă"), aKey.popupItems.map { it.label })

        val periodKey = allKeys.first { it.label == "." }
        assertEquals(12, periodKey.popupItems.size)
    }

    @Test
    fun `url and email bottom rows expose domain key with popups and sum to 100`() {
        val urlLayout = EnglishKeymaps.alphabetLayout(EditorContext(fieldType = FieldType.URL))
        val urlBottom = urlLayout.rows.last()
        assertEquals(100f, rowTotalWeight(urlBottom), 0.01f)
        assertEquals(listOf("Globe", ":", "/", "Lat Kwat", ".com", ".", "Enter"), urlBottom.keys.map { it.label })
        val urlDomain = urlBottom.keys.firstOrNull { it.code == KeyCodes.DOMAIN }
        assertNotNull(urlDomain)
        assertEquals(listOf(".net", ".org", ".gov", ".edu"), urlDomain!!.popupItems.map { it.outputText })

        val emailLayout = EnglishKeymaps.alphabetLayout(EditorContext(fieldType = FieldType.EMAIL))
        val emailBottom = emailLayout.rows.last()
        assertEquals(100f, rowTotalWeight(emailBottom), 0.01f)
        assertEquals(listOf("Globe", "#12", "@", "Lat Kwat", ".com", ".", "Enter"), emailBottom.keys.map { it.label })
    }

    @Test
    fun `symbol layers weights and labels match spec`() {
        val main = EnglishKeymaps.symbolsMainLayout(EditorContext())
        assertEquals(4, main.rows.size)
        assertEquals("Lat Kwat", main.spaceLabel)
        assertEquals("{}_", main.symbolsToggleLabel)
        main.rows.forEach { assertEquals(100f, rowTotalWeight(it), 0.01f) }

        val alt = EnglishKeymaps.symbolsAltLayout(EditorContext())
        assertEquals(4, alt.rows.size)
        assertEquals("Lat Kwat", alt.spaceLabel)
        assertEquals("123", alt.symbolsToggleLabel)
        alt.rows.forEach { assertEquals(100f, rowTotalWeight(it), 0.01f) }
        val arrowKeys = alt.rows[1].keys.filter { it.code in listOf(KeyCodes.ARROW_LEFT, KeyCodes.ARROW_UP, KeyCodes.ARROW_DOWN, KeyCodes.ARROW_RIGHT) }
        assertEquals(4, arrowKeys.size)
        assertTrue(arrowKeys.all { it.repeatable })

        val numpad = EnglishKeymaps.symbolsNumpadLayout()
        assertEquals(4, numpad.rows.size)
        assertEquals(80f, numpad.rows[1].keys.sumOf { it.widthWeight.toDouble() }.toFloat(), 0.01f)
        numpad.rows.forEach { assertEquals(100f, rowTotalWeight(it), 0.01f) }
    }

    @Test
    fun `row 2 dead-space left right edge and internal gap taps resolve to a and l while keeping stagger`() {
        val layout = EnglishKeymaps.alphabetLayout(EditorContext())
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

        val aBox = boxes.first { it.rowIndex == 2 && it.spec.code == 'a'.code }
        val sBox = boxes.first { it.rowIndex == 2 && it.spec.code == 's'.code }
        val lBox = boxes.first { it.rowIndex == 2 && it.spec.code == 'l'.code }
        val row2MidY = aBox.drawBounds.centerY

        // Visual rects remain staggered (5% inset on left & right).
        assertTrue(aBox.drawBounds.left > 50f)
        assertTrue(lBox.drawBounds.right < viewWidth - 50f)

        // Outer left and right dead-space taps resolve to 'a' and 'l'.
        assertEquals('a'.code, me.htetoowai.latkwat.core.KeyboardGeometryCalculator.findKeyAt(boxes, 1f, row2MidY)?.spec?.code)
        assertEquals('l'.code, me.htetoowai.latkwat.core.KeyboardGeometryCalculator.findKeyAt(boxes, viewWidth - 1f, row2MidY)?.spec?.code)

        // Internal gap between 'a' and 's' splits cleanly at the midpoint.
        val gapMidX = (aBox.drawBounds.right + sBox.drawBounds.left) * 0.5f
        assertEquals('a'.code, me.htetoowai.latkwat.core.KeyboardGeometryCalculator.findKeyAt(boxes, gapMidX - 1f, row2MidY)?.spec?.code)
        assertEquals('s'.code, me.htetoowai.latkwat.core.KeyboardGeometryCalculator.findKeyAt(boxes, gapMidX + 1f, row2MidY)?.spec?.code)
    }
}
