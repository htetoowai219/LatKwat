package me.htetoowai.latkwat.engine.ja

import me.htetoowai.latkwat.core.EditorContext
import me.htetoowai.latkwat.core.FieldType
import me.htetoowai.latkwat.core.FlickSpec
import me.htetoowai.latkwat.core.KeyCodes
import me.htetoowai.latkwat.core.KeyRow
import me.htetoowai.latkwat.core.KeySpec
import me.htetoowai.latkwat.core.KeyType
import me.htetoowai.latkwat.core.KeyboardLayout
import me.htetoowai.latkwat.core.KeyboardState
import me.htetoowai.latkwat.core.PopupItem
import me.htetoowai.latkwat.core.SymbolKeymaps

/**
 * Declarative Japanese keymaps for Romaji QWERTY (`"romaji_qwerty"`) and 12-Key Flick
 * (`"flick_12"`), Row 0 quick symbols, and shared [SymbolKeymaps] layers.
 */
object JapaneseKeymaps {

    const val LAYOUT_ROMAJI_QWERTY: String = "romaji_qwerty"
    const val LAYOUT_FLICK_12: String = "flick_12"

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

    private fun flickKey(
        center: String,
        left: String,
        up: String,
        right: String,
        down: String,
    ): KeySpec = KeySpec(
        code = center[0].code,
        label = center,
        outputText = center,
        widthWeight = 20f,
        keyType = KeyType.CHARACTER,
        flickSpec = FlickSpec(
            center = center,
            left = left,
            up = up,
            right = right,
            down = down,
        ),
    )

    val numberBarDigits: List<KeySpec> = listOf('1', '2', '3', '4', '5', '6', '7', '8', '9', '0').map {
        symbolKey(it)
    }

    private fun alphabetRow0(layoutBadge: String): KeyRow = KeyRow(
        keys = SymbolKeymaps.row0LeftActionKeys(
            layoutBadge = layoutBadge,
            hasMultipleLayouts = true,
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

    private val romajiRow0: KeyRow = alphabetRow0(layoutBadge = "ローマ")
    private val flickRow0: KeyRow = alphabetRow0(layoutBadge = "フリック")

    private val flickRow1: KeyRow = KeyRow(
        keys = listOf(
            KeySpec(
                code = KeyCodes.UNDO,
                label = "↶",
                widthWeight = 20f,
                keyType = KeyType.ACTION,
            ),
            flickKey(center = "あ", left = "い", up = "う", right = "え", down = "お"),
            flickKey(center = "か", left = "き", up = "く", right = "け", down = "こ"),
            flickKey(center = "さ", left = "し", up = "す", right = "せ", down = "そ"),
            KeySpec(
                code = KeyCodes.DELETE,
                shiftedCode = KeyCodes.DELETE_WORD,
                label = "Del",
                widthWeight = 20f,
                keyType = KeyType.BACKSPACE,
                repeatable = true,
            ),
        ),
    )

    private val flickRow2: KeyRow = KeyRow(
        keys = listOf(
            KeySpec(
                code = KeyCodes.ARROW_LEFT,
                label = "←",
                widthWeight = 20f,
                keyType = KeyType.ACTION,
                repeatable = true,
            ),
            flickKey(center = "た", left = "ち", up = "つ", right = "て", down = "と"),
            flickKey(center = "な", left = "に", up = "ぬ", right = "ね", down = "の"),
            flickKey(center = "は", left = "ひ", up = "ふ", right = "へ", down = "ほ"),
            KeySpec(
                code = KeyCodes.ARROW_RIGHT,
                label = "→",
                widthWeight = 20f,
                keyType = KeyType.ACTION,
                repeatable = true,
            ),
        ),
    )

    private fun flickRow3(isComposing: Boolean): KeyRow = KeyRow(
        keys = listOf(
            KeySpec(
                code = KeyCodes.SYMBOLS,
                label = "あ/A/1",
                widthWeight = 20f,
                keyType = KeyType.MODIFIER,
            ),
            flickKey(center = "ま", left = "み", up = "む", right = "め", down = "も"),
            flickKey(center = "や", left = "「", up = "ゆ", right = "」", down = "よ"),
            flickKey(center = "ら", left = "り", up = "る", right = "れ", down = "ろ"),
            KeySpec(
                code = KeyCodes.SPACE,
                label = if (isComposing) "変換" else "空白",
                widthWeight = 20f,
                keyType = KeyType.SPACE,
            ),
        ),
    )

    private fun flickRow4(isComposing: Boolean): KeyRow = KeyRow(
        keys = listOf(
            SymbolKeymaps.globeKey().copy(widthWeight = 20f),
            KeySpec(
                code = KeyCodes.KANA_MODIFIER,
                label = "小ﾞﾟ",
                widthWeight = 20f,
                keyType = KeyType.ACTION,
            ),
            flickKey(center = "わ", left = "を", up = "ん", right = "ー", down = "～"),
            flickKey(center = "、", left = "。", up = "？", right = "！", down = "…"),
            SymbolKeymaps.enterKey().copy(
                widthWeight = 20f,
                label = if (isComposing) "確定" else "",
            ),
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

    fun alphabetLayout(
        editor: EditorContext,
        state: KeyboardState = KeyboardState(),
    ): KeyboardLayout = if (state.activeLayoutIds["ja"] == LAYOUT_FLICK_12) {
        val spaceText = if (state.isComposing) "変換" else "空白"
        KeyboardLayout(
            rows = listOf(
                flickRow0,
                flickRow1,
                flickRow2,
                flickRow3(state.isComposing),
                flickRow4(state.isComposing),
            ),
            numberBarDigits = numberBarDigits,
            spaceLabel = spaceText,
            symbolsToggleLabel = "あ/A/1",
        )
    } else {
        KeyboardLayout(
            rows = listOf(
                romajiRow0,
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
    }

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
