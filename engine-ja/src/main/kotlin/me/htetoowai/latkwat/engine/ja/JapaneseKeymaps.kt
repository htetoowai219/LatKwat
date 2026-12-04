package me.htetoowai.latkwat.engine.ja

import me.htetoowai.latkwat.core.EditorContext
import me.htetoowai.latkwat.core.FieldType
import me.htetoowai.latkwat.core.KeyCodes
import me.htetoowai.latkwat.core.KeyRow
import me.htetoowai.latkwat.core.KeySpec
import me.htetoowai.latkwat.core.KeyType
import me.htetoowai.latkwat.core.KeyboardLayout
import me.htetoowai.latkwat.core.PopupItem
import me.htetoowai.latkwat.core.SymbolKeymaps

/**
 * Declarative Japanese Romaji QWERTY keymap, Row 0 Japanese quick symbols (`ー`, `、`, `？`, `！`, `〜`),
 * bottom row (`。` with `、`, `.`, `,`, `…`, `・`, `〜` popups), and shared [SymbolKeymaps] layers.
 */
object JapaneseKeymaps {

    private fun romajiKey(
        ch: Char,
        popups: String = "",
        hint: String? = null,
        widthWeight: Float = 10f,
        leftGapWeight: Float = 0f,
    ): KeySpec = KeySpec(
        code = ch.code,
        shiftedCode = ch.uppercaseChar().code,
        label = ch.toString(),
        shiftedLabel = ch.uppercaseChar().toString(),
        hintLabel = hint,
        popupItems = popups.map { PopupItem(code = it.code, label = it.toString()) },
        widthWeight = widthWeight,
        leftGapWeight = leftGapWeight,
        keyType = KeyType.CHARACTER,
    )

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
            layoutBadge = "ローマ",
            hasMultipleLayouts = false,
        ) + listOf(
            KeySpec(
                code = KeyCodes.NUM_BAR_JA,
                label = "123",
                widthWeight = 10f,
                leftGapWeight = 0f,
                keyType = KeyType.ACTION,
            ),
            symbolKey('ー', popups = "−–—"),
            symbolKey('、', popups = ",「」"),
            symbolKey('？', popups = "?"),
            symbolKey('！', popups = "!"),
            symbolKey('〜', popups = "~・…"),
        ),
    )

    private val alphabetRow1 = KeyRow(
        keys = listOf(
            romajiKey('q'),
            romajiKey('w'),
            romajiKey('e'),
            romajiKey('r'),
            romajiKey('t'),
            romajiKey('y'),
            romajiKey('u'),
            romajiKey('i'),
            romajiKey('o'),
            romajiKey('p'),
        ),
    )

    private val alphabetRow2 = KeyRow(
        keys = listOf(
            romajiKey('a', leftGapWeight = 5f),
            romajiKey('s'),
            romajiKey('d'),
            romajiKey('f'),
            romajiKey('g'),
            romajiKey('h'),
            romajiKey('j'),
            romajiKey('k'),
            romajiKey('l'),
        ),
        trailingGapWeight = 5f,
    )

    private val alphabetRow3 = KeyRow(
        keys = listOf(
            KeySpec(
                code = KeyCodes.SHIFT,
                label = "Shift",
                longPressCode = KeyCodes.SHIFT_LOCK,
                widthWeight = 15f,
                keyType = KeyType.MODIFIER,
                sticky = true,
            ),
            romajiKey('z'),
            romajiKey('x'),
            romajiKey('c'),
            romajiKey('v'),
            romajiKey('b'),
            romajiKey('n'),
            romajiKey('m'),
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
            bottomRow(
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
        bottomRow = bottomRow(
            editor = editor,
            symbolsToggleLabel = "{}_",
            spaceLabel = SymbolKeymaps.SPACEBAR_BRAND_LABEL,
        ),
    )

    fun symbolsAltLayout(editor: EditorContext): KeyboardLayout = SymbolKeymaps.symbolsAltLayout(
        numberBarDigits = numberBarDigits,
        bottomRow = bottomRow(
            editor = editor,
            symbolsToggleLabel = "123",
            spaceLabel = SymbolKeymaps.SPACEBAR_BRAND_LABEL,
        ),
    )

    fun symbolsNumpadLayout(): KeyboardLayout = SymbolKeymaps.symbolsNumpadLayout(
        numberBarDigits = numberBarDigits,
    )

    private fun japanesePeriodKey(): KeySpec = symbolKey(
        ch = '。',
        popups = "、.,…・〜",
        hint = "、",
    )

    private fun bottomRow(
        editor: EditorContext,
        symbolsToggleLabel: String,
        spaceLabel: String,
    ): KeyRow = when (editor.fieldType) {
        FieldType.URL,
        FieldType.EMAIL,
        -> SymbolKeymaps.standardSymbolsBottomRow(
            editor = editor,
            symbolsToggleLabel = symbolsToggleLabel,
            spaceLabel = spaceLabel,
            isBurmeseUrl = false,
        )

        FieldType.STANDARD,
        FieldType.NUMBER,
        FieldType.PASSWORD_OR_RAW,
        -> KeyRow(
            keys = listOf(
                SymbolKeymaps.globeKey(),
                SymbolKeymaps.symbolsKey(symbolsToggleLabel),
                SymbolKeymaps.spaceKey(spaceLabel, widthWeight = 50f),
                japanesePeriodKey(),
                SymbolKeymaps.enterKey(),
            ),
        )
    }
}
