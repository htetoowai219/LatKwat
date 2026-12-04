package me.htetoowai.latkwat.engine.my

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
 * Declarative Burmese Unicode QWERTY (`qwerty_uni`), `၁–၀` Number Bar, and Symbol (`#12`, `{}_`, `123`)
 * keymaps grounded in `docs/bagan-spec.md` §2.2 & §2.3 with non-ASR bottom rows.
 */
object BurmeseKeymaps {

    private const val DOTTED_CIRCLE: Char = '\u25CC'

    private fun isCombiningMark(c: Char): Boolean =
        c in '\u102B'..'\u1032' || c in '\u1036'..'\u103E'

    internal fun displayGlyph(c: Char): String =
        if (isCombiningMark(c)) "$DOTTED_CIRCLE$c" else c.toString()

    private fun myKey(
        primary: Char,
        shifted: Char? = null,
        doubleTap: Char? = null,
        shiftedCodeOverride: Int? = null,
        shiftedLabelOverride: String? = null,
        widthWeight: Float = 10f,
        leftGapWeight: Float = 0f,
    ): KeySpec {
        val resolvedShiftedCode = shiftedCodeOverride ?: (shifted ?: doubleTap)?.code
        val resolvedShiftedLabel = shiftedLabelOverride
            ?: (shifted ?: doubleTap)?.let(::displayGlyph)
        val hint = doubleTap?.let(::displayGlyph)
        val popups = if (doubleTap != null) {
            listOf(PopupItem(code = doubleTap.code, label = displayGlyph(doubleTap)))
        } else {
            emptyList()
        }
        return KeySpec(
            code = primary.code,
            doubleTapCode = doubleTap?.code,
            shiftedCode = resolvedShiftedCode,
            label = displayGlyph(primary),
            shiftedLabel = resolvedShiftedLabel,
            hintLabel = hint,
            popupItems = popups,
            widthWeight = widthWeight,
            leftGapWeight = leftGapWeight,
            keyType = KeyType.CHARACTER,
        )
    }

    val numberBarDigits: List<KeySpec> = listOf(
        '၁', '၂', '၃', '၄', '၅', '၆', '၇', '၈', '၉', '၀',
    ).map { digit ->
        KeySpec(
            code = digit.code,
            label = digit.toString(),
            widthWeight = 10f,
            keyType = KeyType.CHARACTER,
        )
    }

    private val alphabetRow0 = KeyRow(
        keys = SymbolKeymaps.row0LeftActionKeys(
            layoutBadge = "မြန်",
            hasMultipleLayouts = false,
        ) + listOf(
            KeySpec(
                code = KeyCodes.NUM_BAR_MY,
                label = "၁၂၃",
                widthWeight = 10f,
                leftGapWeight = 0f,
                keyType = KeyType.ACTION,
            ),
            myKey(primary = 'ဏ', shifted = 'ဩ', doubleTap = 'ဪ'),
            myKey(
                primary = 'ရ',
                shiftedCodeOverride = KeyCodes.MACRO_TTA_TTHA,
                shiftedLabelOverride = "ဋ္ဌ",
            ),
            myKey(
                primary = 'ဂ',
                shiftedCodeOverride = KeyCodes.MACRO_NNA_DDA,
                shiftedLabelOverride = "ဏ္ဍ",
            ),
            myKey(primary = 'ဝ', shifted = 'ဋ', doubleTap = 'ဋ'),
            myKey(primary = 'ဟ', shifted = 'ဍ', doubleTap = 'ဍ'),
        ),
    )

    private val alphabetRow1 = KeyRow(
        keys = listOf(
            myKey(primary = 'ဆ', doubleTap = 'ဈ'),
            myKey(primary = 'တ', shifted = 'ဎ'),
            myKey(primary = 'န', shifted = 'ဣ'),
            myKey(
                primary = 'မ',
                shiftedCodeOverride = KeyCodes.MACRO_LAKAUNG,
                shiftedLabelOverride = "၎င်း",
            ),
            myKey(primary = 'အ', shifted = 'ဤ'),
            myKey(primary = 'ပ', shifted = '၌'),
            myKey(primary = 'က', doubleTap = 'ဿ'),
            myKey(primary = 'င', shifted = '၍'),
            myKey(primary = 'သ', doubleTap = 'ဥ'),
            myKey(primary = 'စ', shifted = 'ဧ'),
        ),
    )

    private val alphabetRow2 = KeyRow(
        keys = listOf(
            myKey(primary = 'ေ', doubleTap = 'ဗ', leftGapWeight = 5f),
            myKey(primary = 'ျ', doubleTap = 'ှ'),
            myKey(primary = 'ိ', doubleTap = 'ီ'),
            myKey(primary = '်', doubleTap = 'ွ'),
            myKey(primary = '့', doubleTap = 'ံ'),
            myKey(primary = 'ြ', doubleTap = 'ဲ'),
            myKey(primary = 'ု', doubleTap = 'ဒ'),
            myKey(primary = 'ူ', doubleTap = 'ဓ'),
            myKey(primary = 'း', shifted = '၏'),
        ),
        trailingGapWeight = 5f,
    )

    private val alphabetRow3 = KeyRow(
        keys = listOf(
            KeySpec(
                code = KeyCodes.SHIFT,
                label = "Shift",
                longPressCode = KeyCodes.SHIFT_LOCK,
                widthWeight = 12f,
                keyType = KeyType.MODIFIER,
                sticky = true,
            ),
            myKey(primary = 'ဖ', doubleTap = 'ဇ', widthWeight = 9.5f),
            myKey(primary = 'ထ', doubleTap = 'ဌ', widthWeight = 9.5f),
            myKey(primary = 'ခ', doubleTap = 'ဃ', widthWeight = 9.5f),
            myKey(primary = 'လ', doubleTap = 'ဠ', widthWeight = 9.5f),
            myKey(primary = 'ဘ', doubleTap = '၊', widthWeight = 9.5f),
            myKey(primary = 'ည', doubleTap = 'ဉ', widthWeight = 9.5f),
            myKey(primary = 'ာ', doubleTap = 'ါ', widthWeight = 9.5f),
            myKey(primary = 'ယ', doubleTap = '။', widthWeight = 9.5f),
            KeySpec(
                code = KeyCodes.DELETE,
                label = "Del",
                widthWeight = 12f,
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
            alphabetBottomRow(editor),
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
            isBurmeseUrl = true,
        ),
    )

    fun symbolsAltLayout(editor: EditorContext): KeyboardLayout = SymbolKeymaps.symbolsAltLayout(
        numberBarDigits = numberBarDigits,
        bottomRow = SymbolKeymaps.standardSymbolsBottomRow(
            editor = editor,
            symbolsToggleLabel = "123",
            spaceLabel = SymbolKeymaps.SPACEBAR_BRAND_LABEL,
            isBurmeseUrl = true,
        ),
    )

    fun symbolsNumpadLayout(): KeyboardLayout = SymbolKeymaps.symbolsNumpadLayout(
        numberBarDigits = numberBarDigits,
    )

    private fun alphabetBottomRow(editor: EditorContext): KeyRow {
        val viramaKey = KeySpec(
            code = KeyCodes.VIRAMA,
            shiftedCode = KeyCodes.VIRAMA,
            label = "${DOTTED_CIRCLE}\u1039",
            longPressCode = KeyCodes.SYMBOLS,
            widthWeight = 10f,
            keyType = KeyType.MODIFIER,
        )

        return when (editor.fieldType) {
            FieldType.URL -> KeyRow(
                keys = listOf(
                    SymbolKeymaps.globeKey(),
                    viramaKey,
                    SymbolKeymaps.domainKey(),
                    SymbolKeymaps.spaceKey(
                        label = SymbolKeymaps.SPACEBAR_BRAND_LABEL,
                        widthWeight = 40f,
                    ),
                    SymbolKeymaps.periodKey(),
                    SymbolKeymaps.enterKey(),
                ),
            )

            FieldType.EMAIL -> SymbolKeymaps.standardSymbolsBottomRow(
                editor = editor,
                symbolsToggleLabel = "#12",
                spaceLabel = SymbolKeymaps.SPACEBAR_BRAND_LABEL,
                isBurmeseUrl = true,
            )

            FieldType.STANDARD,
            FieldType.NUMBER,
            FieldType.PASSWORD_OR_RAW,
            -> KeyRow(
                keys = listOf(
                    SymbolKeymaps.globeKey(),
                    viramaKey,
                    SymbolKeymaps.spaceKey(
                        label = SymbolKeymaps.SPACEBAR_BRAND_LABEL,
                        widthWeight = 50f,
                    ),
                    SymbolKeymaps.periodKey(),
                    SymbolKeymaps.enterKey(),
                ),
            )
        }
    }
}
