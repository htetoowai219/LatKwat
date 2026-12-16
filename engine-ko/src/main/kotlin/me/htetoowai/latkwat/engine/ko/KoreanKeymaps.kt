package me.htetoowai.latkwat.engine.ko

import me.htetoowai.latkwat.core.EditorContext
import me.htetoowai.latkwat.core.KeyCodes
import me.htetoowai.latkwat.core.KeyRow
import me.htetoowai.latkwat.core.KeySpec
import me.htetoowai.latkwat.core.KeyType
import me.htetoowai.latkwat.core.KeyboardLayout
import me.htetoowai.latkwat.core.PopupItem
import me.htetoowai.latkwat.core.SymbolKeymaps

/**
 * Declarative Gboard-standard Korean `2-Bulsik` (`두벌식`) QWERTY + Shift layout,
 * Row 0 quick symbols with disabled `"2벌"` layout badge and disabled `Draw` key,
 * plus shared [SymbolKeymaps] `#12` / `{}_` / `123` layers.
 */
object KoreanKeymaps {

    private val shiftedJamoMap: Map<Char, Char> = mapOf(
        'ㅂ' to 'ㅃ',
        'ㅈ' to 'ㅉ',
        'ㄷ' to 'ㄸ',
        'ㄱ' to 'ㄲ',
        'ㅅ' to 'ㅆ',
        'ㅐ' to 'ㅒ',
        'ㅔ' to 'ㅖ',
    )

    fun shiftedJamo(ch: Char): Char? = shiftedJamoMap[ch]

    private fun jamoKey(
        ch: Char,
        leftGapWeight: Float = 0f,
    ): KeySpec {
        val shifted = shiftedJamoMap[ch]
        val popups = if (shifted != null) {
            listOf(PopupItem(code = shifted.code, label = shifted.toString()))
        } else {
            emptyList()
        }
        return KeySpec(
            code = ch.code,
            shiftedCode = shifted?.code,
            label = ch.toString(),
            shiftedLabel = shifted?.toString(),
            hintLabel = shifted?.toString(),
            popupItems = popups,
            widthWeight = 10f,
            leftGapWeight = leftGapWeight,
            keyType = KeyType.CHARACTER,
        )
    }

    private fun symbolKey(
        ch: Char,
        popups: String = "",
        hint: String? = null,
        widthWeight: Float = 10f,
    ): KeySpec = KeySpec(
        code = ch.code,
        label = ch.toString(),
        hintLabel = hint,
        popupItems = popups.map { PopupItem(code = it.code, label = it.toString()) },
        widthWeight = widthWeight,
        keyType = KeyType.CHARACTER,
    )

    val numberBarDigits: List<KeySpec> = listOf('1', '2', '3', '4', '5', '6', '7', '8', '9', '0').map {
        symbolKey(it)
    }

    private val alphabetRow0 = KeyRow(
        keys = SymbolKeymaps.row0LeftActionKeys(
            layoutBadge = "2벌",
            hasMultipleLayouts = false,
            handwritingEnabled = false,
        ) + listOf(
            KeySpec(
                code = KeyCodes.NUM_BAR_KO,
                label = "123",
                widthWeight = 10f,
                leftGapWeight = 0f,
                keyType = KeyType.ACTION,
            ),
            symbolKey(',', popups = ";:"),
            symbolKey('?', popups = "¿"),
            symbolKey('!', popups = "¡"),
            symbolKey('"', popups = "'"),
            symbolKey('~', popups = "-_"),
        ),
    )

    private val alphabetRow1 = KeyRow(
        keys = listOf(
            jamoKey('ㅂ'),
            jamoKey('ㅈ'),
            jamoKey('ㄷ'),
            jamoKey('ㄱ'),
            jamoKey('ㅅ'),
            jamoKey('ㅛ'),
            jamoKey('ㅕ'),
            jamoKey('ㅑ'),
            jamoKey('ㅐ'),
            jamoKey('ㅔ'),
        ),
    )

    private val alphabetRow2 = KeyRow(
        keys = listOf(
            jamoKey('ㅁ', leftGapWeight = 5f),
            jamoKey('ㄴ'),
            jamoKey('ㅇ'),
            jamoKey('ㄹ'),
            jamoKey('ㅎ'),
            jamoKey('ㅗ'),
            jamoKey('ㅓ'),
            jamoKey('ㅏ'),
            jamoKey('ㅣ'),
        ),
        trailingGapWeight = 5f,
    )

    private val alphabetRow3 = KeyRow(
        keys = listOf(
            KeySpec(
                code = KeyCodes.SHIFT,
                label = "Shift",
                widthWeight = 15f,
                keyType = KeyType.MODIFIER,
            ),
            jamoKey('ㅋ'),
            jamoKey('ㅌ'),
            jamoKey('ㅊ'),
            jamoKey('ㅍ'),
            jamoKey('ㅠ'),
            jamoKey('ㅜ'),
            jamoKey('ㅡ'),
            KeySpec(
                code = KeyCodes.DELETE,
                shiftedCode = KeyCodes.DELETE_WORD,
                label = "Del",
                widthWeight = 15f,
                keyType = KeyType.BACKSPACE,
                repeatable = true,
            ),
        ),
    )

    fun alphabetLayout(editor: EditorContext): KeyboardLayout = KeyboardLayout(
        rows = listOf(
            alphabetRow0,
            alphabetRow1,
            alphabetRow2,
            alphabetRow3,
            SymbolKeymaps.standardSymbolsBottomRow(
                editor = editor,
                symbolsToggleLabel = "#12",
                spaceLabel = SymbolKeymaps.SPACEBAR_BRAND_LABEL,
            ),
        ),
        numberBarDigits = numberBarDigits,
        spaceLabel = SymbolKeymaps.SPACEBAR_BRAND_LABEL,
        symbolsToggleLabel = "#12",
    )

    fun symbolsMainLayout(editor: EditorContext): KeyboardLayout = SymbolKeymaps.symbolsMainLayout(
        numberBarDigits = numberBarDigits,
        bottomRow = SymbolKeymaps.standardSymbolsBottomRow(
            editor = editor,
            symbolsToggleLabel = "{}_",
            spaceLabel = SymbolKeymaps.SPACEBAR_BRAND_LABEL,
        ),
    )

    fun symbolsAltLayout(editor: EditorContext): KeyboardLayout = SymbolKeymaps.symbolsAltLayout(
        numberBarDigits = numberBarDigits,
        bottomRow = SymbolKeymaps.standardSymbolsBottomRow(
            editor = editor,
            symbolsToggleLabel = "123",
            spaceLabel = SymbolKeymaps.SPACEBAR_BRAND_LABEL,
        ),
    )

    fun symbolsNumpadLayout(): KeyboardLayout = SymbolKeymaps.symbolsNumpadLayout(
        numberBarDigits = numberBarDigits,
    )
}
