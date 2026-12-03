package me.htetoowai.latkwat.engine.en

import me.htetoowai.latkwat.core.EditorContext
import me.htetoowai.latkwat.core.FieldType
import me.htetoowai.latkwat.core.KeyCodes
import me.htetoowai.latkwat.core.KeyRow
import me.htetoowai.latkwat.core.KeySpec
import me.htetoowai.latkwat.core.KeyType
import me.htetoowai.latkwat.core.KeyboardLayout
import me.htetoowai.latkwat.core.PopupItem

/**
 * Declarative English QWERTY, Number Bar, and Symbol (`#12`, `{}_`, `123`) keymaps
 * grounded in `docs/bagan-spec.md` §2.1 & §2.3 with non-ASR 50% Spacebar bottom rows.
 */
object EnglishKeymaps {

    private fun charKey(
        ch: Char,
        popups: String = "",
        hint: String? = null,
        shifted: Char? = null,
        widthWeight: Float = 10f,
        leftGapWeight: Float = 0f,
    ): KeySpec = KeySpec(
        code = ch.code,
        shiftedCode = shifted?.code,
        label = ch.toString(),
        shiftedLabel = shifted?.toString(),
        hintLabel = hint,
        popupItems = popups.map { PopupItem(code = it.code, label = it.toString()) },
        widthWeight = widthWeight,
        leftGapWeight = leftGapWeight,
        keyType = KeyType.CHARACTER,
    )

    private val periodPopups: List<PopupItem> = listOf(
        ',', ':', ';', '-', '_', '"', ')', '(', '·', '…', '”', '„',
    ).map { PopupItem(code = it.code, label = it.toString()) }

    private val domainPopups: List<PopupItem> = listOf(".net", ".org", ".gov", ".edu").map {
        PopupItem(code = KeyCodes.DOMAIN, label = it, outputText = it)
    }

    val numberBarDigits: List<KeySpec> = listOf('1', '2', '3', '4', '5', '6', '7', '8', '9', '0').map {
        charKey(it)
    }

    private val alphabetRow0 = KeyRow(
        keys = listOf(
            KeySpec(
                code = KeyCodes.NUM_BAR_EN,
                label = "123",
                widthWeight = 10f,
                leftGapWeight = 40f,
                keyType = KeyType.ACTION,
            ),
            charKey('?', popups = "½²¼¾^!", hint = "!", shifted = '!'),
            charKey('@', popups = "&¼¾⅓⅔³", hint = "&", shifted = '&'),
            charKey('\'', popups = "*⅛⅜⅞", hint = "\"", shifted = '"'),
            charKey('(', popups = "#¼¾", hint = "#", shifted = '#'),
            charKey(')', popups = "%°", hint = "%", shifted = '%'),
        ),
    )

    private val alphabetRow1 = KeyRow(
        keys = listOf(
            charKey('q'),
            charKey('w'),
            charKey('e', popups = "èéêëęē€", hint = "è"),
            charKey('r', popups = "ř"),
            charKey('t', popups = "ț"),
            charKey('y', popups = "ýÿ"),
            charKey('u', popups = "ùúûüŭűū", hint = "ū"),
            charKey('i', popups = "ìíîïłī", hint = "ì"),
            charKey('o', popups = "òóôõöøőœō", hint = "ö"),
            charKey('p', popups = "%π"),
        ),
    )

    private val alphabetRow2 = KeyRow(
        keys = listOf(
            charKey('a', popups = "@àáâãäåæąă", hint = "@", leftGapWeight = 5f),
            charKey('s', popups = "\$ßśŝšș", hint = "$"),
            charKey('d', popups = "đ"),
            charKey('f', popups = "^&", hint = "^ &"),
            charKey('g', popups = "`°ĝ", hint = "` °"),
            charKey('h', popups = "_~ĥ", hint = "_ ~"),
            charKey('j', popups = "\\|ĵ", hint = "\\ |"),
            charKey('k', popups = "[{", hint = "["),
            charKey('l', popups = "£}]", hint = "]"),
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
            charKey('z', popups = "/÷żžź", hint = "/"),
            charKey('x', popups = "*·×", hint = "*"),
            charKey('c', popups = "-çćĉč", hint = "−"),
            charKey('v', popups = "+±", hint = "+"),
            charKey('b', popups = "="),
            charKey('n', popups = "<ñń", hint = "<"),
            charKey('m', popups = ">µ", hint = ">"),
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

    private val symbolsMainRow0 = KeyRow(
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

    private val symbolsMainRow1 = KeyRow(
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

    private val symbolsMainRow2 = KeyRow(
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

    private val symbolsAltRow0 = KeyRow(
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

    private val symbolsAltRow1 = KeyRow(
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

    private val symbolsAltRow2 = KeyRow(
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

    private val numpadRows: List<KeyRow> = listOf(
        KeyRow(
            keys = listOf(
                charKey('(', popups = "{["),
                charKey(')', popups = "}]"),
                charKey('1', widthWeight = 20f),
                charKey('2', widthWeight = 20f),
                charKey('3', widthWeight = 20f),
                KeySpec(
                    code = KeyCodes.SPACE,
                    label = "Space",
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

    fun alphabetLayout(editor: EditorContext): KeyboardLayout = KeyboardLayout(
        rows = listOf(
            alphabetRow0,
            alphabetRow1,
            alphabetRow2,
            alphabetRow3,
            bottomRow(editor = editor, symbolsToggleLabel = "#12", spaceLabel = "English"),
        ),
        numberBarDigits = numberBarDigits,
        spaceLabel = "English",
        symbolsToggleLabel = "#12",
    )

    fun symbolsMainLayout(editor: EditorContext): KeyboardLayout = KeyboardLayout(
        rows = listOf(
            symbolsMainRow0,
            symbolsMainRow1,
            symbolsMainRow2,
            bottomRow(editor = editor, symbolsToggleLabel = "{}_", spaceLabel = "#12"),
        ),
        numberBarDigits = numberBarDigits,
        spaceLabel = "#12",
        symbolsToggleLabel = "{}_",
    )

    fun symbolsAltLayout(editor: EditorContext): KeyboardLayout = KeyboardLayout(
        rows = listOf(
            symbolsAltRow0,
            symbolsAltRow1,
            symbolsAltRow2,
            bottomRow(editor = editor, symbolsToggleLabel = "123", spaceLabel = "{}_"),
        ),
        numberBarDigits = numberBarDigits,
        spaceLabel = "{}_",
        symbolsToggleLabel = "123",
    )

    fun symbolsNumpadLayout(): KeyboardLayout = KeyboardLayout(
        rows = numpadRows,
        numberBarDigits = numberBarDigits,
        spaceLabel = "Space",
        symbolsToggleLabel = "...",
    )

    private fun bottomRow(
        editor: EditorContext,
        symbolsToggleLabel: String,
        spaceLabel: String,
    ): KeyRow {
        val globeKey = KeySpec(
            code = KeyCodes.GLOBE,
            label = "Globe",
            longPressCode = KeyCodes.CANCEL,
            widthWeight = 15f,
            keyType = KeyType.MODIFIER,
        )
        val periodKey = KeySpec(
            code = '.'.code,
            label = ".",
            popupItems = periodPopups,
            widthWeight = 10f,
            keyType = KeyType.CHARACTER,
        )
        val enterKey = KeySpec(
            code = KeyCodes.ENTER,
            label = "Enter",
            longPressCode = KeyCodes.SETTINGS,
            widthWeight = 15f,
            keyType = KeyType.ENTER,
        )
        val domainKey = KeySpec(
            code = KeyCodes.DOMAIN,
            label = ".com",
            outputText = ".com",
            popupItems = domainPopups,
            widthWeight = 10f,
            keyType = KeyType.CHARACTER,
        )
        val symbolsKey = KeySpec(
            code = KeyCodes.SYMBOLS,
            label = symbolsToggleLabel,
            widthWeight = 10f,
            keyType = KeyType.MODIFIER,
        )

        return when (editor.fieldType) {
            FieldType.URL -> KeyRow(
                keys = listOf(
                    globeKey,
                    charKey(':', popups = "?,;-"),
                    charKey('/', popups = "~_+=\$%&@"),
                    KeySpec(
                        code = KeyCodes.SPACE,
                        label = spaceLabel,
                        widthWeight = 30f,
                        keyType = KeyType.SPACE,
                    ),
                    domainKey,
                    periodKey,
                    enterKey,
                ),
            )

            FieldType.EMAIL -> KeyRow(
                keys = listOf(
                    globeKey,
                    symbolsKey,
                    charKey('@', popups = "~_+=\$%&"),
                    KeySpec(
                        code = KeyCodes.SPACE,
                        label = spaceLabel,
                        widthWeight = 30f,
                        keyType = KeyType.SPACE,
                    ),
                    domainKey,
                    periodKey,
                    enterKey,
                ),
            )

            FieldType.STANDARD,
            FieldType.NUMBER,
            FieldType.PASSWORD_OR_RAW,
            -> KeyRow(
                keys = listOf(
                    globeKey,
                    symbolsKey,
                    KeySpec(
                        code = KeyCodes.SPACE,
                        label = spaceLabel,
                        widthWeight = 50f,
                        keyType = KeyType.SPACE,
                    ),
                    periodKey,
                    enterKey,
                ),
            )
        }
    }
}
