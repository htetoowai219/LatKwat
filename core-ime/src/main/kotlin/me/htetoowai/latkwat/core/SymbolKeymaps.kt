package me.htetoowai.latkwat.core

/**
 * Shared declarative symbol keymaps (`#12`, `{}_`, `123`) and reusable bottom-row
 * primitives so script engines remain decoupled from one another.
 */
object SymbolKeymaps {

    val periodPopups: List<PopupItem> = listOf(
        ',', ':', ';', '-', '_', '"', ')', '(', '·', '…', '”', '„',
    ).map { PopupItem(code = it.code, label = it.toString()) }

    val domainPopups: List<PopupItem> = listOf(".net", ".org", ".gov", ".edu").map {
        PopupItem(code = KeyCodes.DOMAIN, label = it, outputText = it)
    }

    private fun charKey(
        ch: Char,
        popups: String = "",
        hint: String? = null,
        widthWeight: Float = 10f,
        leftGapWeight: Float = 0f,
    ): KeySpec = KeySpec(
        code = ch.code,
        label = ch.toString(),
        hintLabel = hint,
        popupItems = popups.map { PopupItem(code = it.code, label = it.toString()) },
        widthWeight = widthWeight,
        leftGapWeight = leftGapWeight,
        keyType = KeyType.CHARACTER,
    )

    val symbolsMainRow0 = KeyRow(
        keys = listOf(
            charKey('1'),
            charKey('2', popups = "½²", hint = "½²"),
            charKey('3', popups = "⅓⅔³π"),
            charKey('4', popups = "¼¾", hint = "¼¾"),
            charKey('5'),
            charKey('6'),
            charKey('7'),
            charKey('8', popups = "⅛⅜⅞", hint = "⅛⅜⅞"),
            charKey('9'),
            charKey('0', popups = "°", hint = "°"),
        ),
    )

    val symbolsMainRow1 = KeyRow(
        keys = listOf(
            charKey('!'),
            charKey('@'),
            charKey('#'),
            charKey('$', popups = "£€¥¢₹"),
            charKey('%', popups = "‰", hint = "‰"),
            charKey('^'),
            charKey('&'),
            charKey('*'),
            charKey('('),
            charKey(')'),
        ),
    )

    val symbolsMainRow2 = KeyRow(
        keys = listOf(
            KeySpec(
                code = KeyCodes.ALT_SYMBOLS,
                label = "...",
                widthWeight = 10f,
                keyType = KeyType.MODIFIER,
            ),
            charKey('"', popups = "'„”", hint = "'„”"),
            charKey('.', popups = ",", hint = ","),
            charKey(':', popups = ";", hint = ";"),
            charKey('?'),
            charKey('/'),
            charKey('-', popups = "–—", hint = "–—"),
            charKey('='),
            charKey('+'),
            KeySpec(
                code = KeyCodes.DELETE,
                label = "Del",
                widthWeight = 10f,
                keyType = KeyType.BACKSPACE,
                repeatable = true,
            ),
        ),
    )

    val symbolsAltRow0 = KeyRow(
        keys = listOf(
            KeySpec(
                code = KeyCodes.ESC,
                label = "ESC",
                widthWeight = 10f,
                keyType = KeyType.ACTION,
            ),
            charKey('~'),
            charKey('±'),
            charKey('×'),
            charKey('÷', popups = "√", hint = "√"),
            charKey('['),
            charKey(']'),
            charKey('{'),
            charKey('}'),
            charKey('|'),
        ),
    )

    val symbolsAltRow1 = KeyRow(
        keys = listOf(
            KeySpec(
                code = KeyCodes.TAB,
                label = "Tab",
                widthWeight = 10f,
                keyType = KeyType.ACTION,
            ),
            charKey('¡'),
            charKey('¿'),
            charKey('♥', popups = "♦♣♠★"),
            charKey('©'),
            charKey('®', popups = "™", hint = "™"),
            KeySpec(
                code = KeyCodes.ARROW_LEFT,
                label = "←",
                widthWeight = 10f,
                keyType = KeyType.ACTION,
                repeatable = true,
            ),
            KeySpec(
                code = KeyCodes.ARROW_UP,
                label = "↑",
                widthWeight = 10f,
                keyType = KeyType.ACTION,
                repeatable = true,
            ),
            KeySpec(
                code = KeyCodes.ARROW_DOWN,
                label = "↓",
                widthWeight = 10f,
                keyType = KeyType.ACTION,
                repeatable = true,
            ),
            KeySpec(
                code = KeyCodes.ARROW_RIGHT,
                label = "→",
                widthWeight = 10f,
                keyType = KeyType.ACTION,
                repeatable = true,
            ),
        ),
    )

    val symbolsAltRow2 = KeyRow(
        keys = listOf(
            KeySpec(
                code = KeyCodes.ALT_SYMBOLS,
                label = "...",
                widthWeight = 15f,
                keyType = KeyType.MODIFIER,
            ),
            charKey('`', popups = "´"),
            charKey('°'),
            charKey('•'),
            charKey('\\'),
            charKey('_'),
            charKey('<'),
            charKey('>'),
            KeySpec(
                code = KeyCodes.DELETE,
                label = "Del",
                widthWeight = 15f,
                keyType = KeyType.BACKSPACE,
                repeatable = true,
            ),
        ),
    )

    val numpadRows: List<KeyRow> = listOf(
        KeyRow(
            keys = listOf(
                charKey('(', popups = "{["),
                charKey(')', popups = "}]"),
                charKey('1', widthWeight = 20f),
                charKey('2', widthWeight = 20f),
                charKey('3', widthWeight = 20f),
                KeySpec(
                    code = KeyCodes.SPACE,
                    label = SPACEBAR_BRAND_LABEL,
                    longPressCode = KeyCodes.SETTINGS,
                    widthWeight = 20f,
                    keyType = KeyType.SPACE,
                ),
            ),
        ),
        KeyRow(
            keys = listOf(
                charKey('+'),
                charKey('-'),
                charKey('4', widthWeight = 20f),
                charKey('5', widthWeight = 20f),
                charKey('6', widthWeight = 20f),
            ),
            trailingGapWeight = 20f,
        ),
        KeyRow(
            keys = listOf(
                charKey('/', popups = "\\"),
                charKey('%'),
                charKey('7', widthWeight = 20f),
                charKey('8', widthWeight = 20f),
                charKey('9', widthWeight = 20f),
                KeySpec(
                    code = KeyCodes.DELETE,
                    label = "Del",
                    widthWeight = 20f,
                    keyType = KeyType.BACKSPACE,
                    repeatable = true,
                ),
            ),
        ),
        KeyRow(
            keys = listOf(
                KeySpec(
                    code = KeyCodes.ALT_SYMBOLS,
                    label = "...",
                    widthWeight = 15f,
                    keyType = KeyType.MODIFIER,
                ),
                charKey('*', widthWeight = 20f, leftGapWeight = 5f),
                charKey('0', widthWeight = 20f),
                charKey('.', popups = ",", widthWeight = 20f),
                KeySpec(
                    code = KeyCodes.ENTER,
                    label = "Enter",
                    longPressCode = KeyCodes.SETTINGS,
                    widthWeight = 20f,
                    keyType = KeyType.ENTER,
                ),
            ),
        ),
    )

    const val SPACEBAR_BRAND_LABEL: String = "Lat Kwat"

    fun globeKey(): KeySpec = KeySpec(
        code = KeyCodes.GLOBE,
        label = "Globe",
        widthWeight = 15f,
        keyType = KeyType.MODIFIER,
    )

    /** Row 0 left-slot action keys (Cols 0-3): Settings (10%), Layout (10%), Draw (10%), Clipboard/Paste (10%). */
    fun row0LeftActionKeys(
        layoutBadge: String = "",
        hasMultipleLayouts: Boolean = false,
        handwritingEnabled: Boolean = true,
    ): List<KeySpec> = listOf(
        KeySpec(
            code = KeyCodes.OPEN_SETTINGS,
            label = "Settings",
            widthWeight = 10f,
            keyType = KeyType.ACTION,
        ),
        KeySpec(
            code = KeyCodes.SWITCH_LAYOUT,
            label = layoutBadge,
            widthWeight = 10f,
            keyType = KeyType.ACTION,
            enabled = hasMultipleLayouts,
        ),
        KeySpec(
            code = KeyCodes.HANDWRITING_TOGGLE,
            label = "Draw",
            widthWeight = 10f,
            keyType = KeyType.ACTION,
            enabled = handwritingEnabled,
        ),
        KeySpec(
            code = KeyCodes.CLIPBOARD,
            label = "Clipboard",
            longPressCode = KeyCodes.PASTE,
            widthWeight = 10f,
            keyType = KeyType.ACTION,
        ),
    )

    fun periodKey(): KeySpec = KeySpec(
        code = '.'.code,
        label = ".",
        popupItems = periodPopups,
        widthWeight = 10f,
        keyType = KeyType.CHARACTER,
    )

    fun enterKey(): KeySpec = KeySpec(
        code = KeyCodes.ENTER,
        label = "Enter",
        longPressCode = KeyCodes.SETTINGS,
        widthWeight = 15f,
        keyType = KeyType.ENTER,
    )

    fun domainKey(): KeySpec = KeySpec(
        code = KeyCodes.DOMAIN,
        label = ".com",
        outputText = ".com",
        popupItems = domainPopups,
        widthWeight = 10f,
        keyType = KeyType.CHARACTER,
    )

    fun symbolsKey(label: String): KeySpec = KeySpec(
        code = KeyCodes.SYMBOLS,
        label = label,
        widthWeight = 10f,
        keyType = KeyType.MODIFIER,
    )

    fun spaceKey(label: String, widthWeight: Float): KeySpec = KeySpec(
        code = KeyCodes.SPACE,
        label = label,
        longPressCode = KeyCodes.SETTINGS,
        widthWeight = widthWeight,
        keyType = KeyType.SPACE,
    )

    fun symbolsMainLayout(
        numberBarDigits: List<KeySpec>,
        bottomRow: KeyRow,
    ): KeyboardLayout = KeyboardLayout(
        rows = listOf(
            symbolsMainRow0,
            symbolsMainRow1,
            symbolsMainRow2,
            bottomRow,
        ),
        numberBarDigits = numberBarDigits,
        spaceLabel = SPACEBAR_BRAND_LABEL,
        symbolsToggleLabel = "{}_",
    )

    fun symbolsAltLayout(
        numberBarDigits: List<KeySpec>,
        bottomRow: KeyRow,
    ): KeyboardLayout = KeyboardLayout(
        rows = listOf(
            symbolsAltRow0,
            symbolsAltRow1,
            symbolsAltRow2,
            bottomRow,
        ),
        numberBarDigits = numberBarDigits,
        spaceLabel = SPACEBAR_BRAND_LABEL,
        symbolsToggleLabel = "123",
    )

    fun symbolsNumpadLayout(numberBarDigits: List<KeySpec>): KeyboardLayout = KeyboardLayout(
        rows = numpadRows,
        numberBarDigits = numberBarDigits,
        spaceLabel = SPACEBAR_BRAND_LABEL,
        symbolsToggleLabel = "...",
    )

    fun standardSymbolsBottomRow(
        editor: EditorContext,
        symbolsToggleLabel: String,
        spaceLabel: String,
        isBurmeseUrl: Boolean = false,
    ): KeyRow = when (editor.fieldType) {
        FieldType.URL -> if (isBurmeseUrl) {
            KeyRow(
                keys = listOf(
                    globeKey(),
                    symbolsKey(symbolsToggleLabel),
                    domainKey(),
                    spaceKey(spaceLabel, widthWeight = 40f),
                    periodKey(),
                    enterKey(),
                ),
            )
        } else {
            KeyRow(
                keys = listOf(
                    globeKey(),
                    charKey(':', popups = "?,;-"),
                    charKey('/', popups = "~_+=\$%&@"),
                    spaceKey(spaceLabel, widthWeight = 30f),
                    domainKey(),
                    periodKey(),
                    enterKey(),
                ),
            )
        }

        FieldType.EMAIL -> KeyRow(
            keys = listOf(
                globeKey(),
                symbolsKey(symbolsToggleLabel),
                charKey('@', popups = "~_+=\$%&"),
                spaceKey(spaceLabel, widthWeight = 30f),
                domainKey(),
                periodKey(),
                enterKey(),
            ),
        )

        FieldType.STANDARD,
        FieldType.NUMBER,
        FieldType.PASSWORD_OR_RAW,
        -> KeyRow(
            keys = listOf(
                globeKey(),
                symbolsKey(symbolsToggleLabel),
                spaceKey(spaceLabel, widthWeight = 50f),
                periodKey(),
                enterKey(),
            ),
        )
    }
}
