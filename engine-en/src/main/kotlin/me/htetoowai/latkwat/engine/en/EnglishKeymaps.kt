package me.htetoowai.latkwat.engine.en

import me.htetoowai.latkwat.core.EditorContext
import me.htetoowai.latkwat.core.KeyCodes
import me.htetoowai.latkwat.core.KeyRow
import me.htetoowai.latkwat.core.KeySpec
import me.htetoowai.latkwat.core.KeyType
import me.htetoowai.latkwat.core.KeyboardLayout
import me.htetoowai.latkwat.core.PopupItem
import me.htetoowai.latkwat.core.SymbolKeymaps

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

    val numberBarDigits: List<KeySpec> = listOf('1', '2', '3', '4', '5', '6', '7', '8', '9', '0').map {
        charKey(it)
    }

    private val alphabetRow0 = KeyRow(
        keys = SymbolKeymaps.row0LeftActionKeys(
            layoutBadge = "ABC",
            hasMultipleLayouts = false,
        ) + listOf(
            KeySpec(
                code = KeyCodes.NUM_BAR_EN,
                label = "123",
                widthWeight = 10f,
                leftGapWeight = 0f,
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

    private fun bottomRow(
        editor: EditorContext,
        symbolsToggleLabel: String,
        spaceLabel: String,
    ): KeyRow = SymbolKeymaps.standardSymbolsBottomRow(
        editor = editor,
        symbolsToggleLabel = symbolsToggleLabel,
        spaceLabel = spaceLabel,
        isBurmeseUrl = false,
    )
}
