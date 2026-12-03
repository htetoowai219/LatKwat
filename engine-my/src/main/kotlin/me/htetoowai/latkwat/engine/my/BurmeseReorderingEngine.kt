package me.htetoowai.latkwat.engine.my

import me.htetoowai.latkwat.core.BurmeseTypingStyle
import me.htetoowai.latkwat.core.KeyCodes

/** Minimal atomic text delta returned by [BurmeseReorderingEngine]. */
data class BufferEdit(
    val deleteBefore: Int,
    val insertText: String,
)

/**
 * Pure stateless Burmese Unicode reordering, auto tall-`ါ`, Patsint/Kinzi carryover,
 * Shift macro, and Smart Backspace engine grounded in `docs/bagan-spec.md` §3.
 */
object BurmeseReorderingEngine {

    const val ZWSP: Char = '\u200B'
    private const val AA: Char = '\u102C'
    private const val TALL_AA: Char = '\u102B'
    private const val LONE_GYI_TIN: Char = '\u102D'
    private const val LONE_GYI_TIN_SAN_KHAT: Char = '\u102E'
    private const val TACHIT_NGIN: Char = '\u102F'
    private const val HNAT_CHIT_NGIN: Char = '\u1030'
    private const val THAWAY: Char = '\u1031'
    private const val AEYI: Char = '\u1032'
    private const val THEE_THEE_TIN: Char = '\u1036'
    private const val AUK_MYIT: Char = '\u1037'
    private const val VIRAMA: Char = '\u1039'
    private const val ASAT: Char = '\u103A'
    private const val YAPIN: Char = '\u103B'
    private const val YAYIT: Char = '\u103C'
    private const val WASWAY: Char = '\u103D'
    private const val HATOH: Char = '\u103E'
    private const val NGA: Char = '\u1004'
    private const val BA: Char = '\u1017'

    private const val MACRO_TTA_TTHA_TEXT = "\u100B\u1039\u100C"
    private const val MACRO_NNA_DDA_TEXT = "\u100F\u1039\u100D"
    private const val MACRO_LAKAUNG_TEXT = "\u104E\u1004\u103A\u1038"

    private val TALL_AA_CONSONANTS = setOf('ခ', 'ဂ', 'င', 'ဒ', 'ပ', 'ဝ', '၀')

    private val COMMON_MEDIAL_SWAP_SET = setOf(
        WASWAY,
        HATOH,
        LONE_GYI_TIN,
        AEYI,
        LONE_GYI_TIN_SAN_KHAT,
        THEE_THEE_TIN,
        TACHIT_NGIN,
        HNAT_CHIT_NGIN,
        AUK_MYIT,
    )

    private val WASWAY_SWAP_SET = setOf(
        HATOH,
        LONE_GYI_TIN,
        LONE_GYI_TIN_SAN_KHAT,
        AUK_MYIT,
        AEYI,
    )

    private val HATOH_SWAP_SET = setOf(
        TACHIT_NGIN,
        HNAT_CHIT_NGIN,
        AUK_MYIT,
        LONE_GYI_TIN,
        LONE_GYI_TIN_SAN_KHAT,
        THEE_THEE_TIN,
        AEYI,
    )

    private val LONE_GYI_TIN_SWAP_SET = setOf(
        TACHIT_NGIN,
        HNAT_CHIT_NGIN,
        THEE_THEE_TIN,
        AEYI,
    )

    /** Clean-room predicate excluding `U+1038` visarga to prevent spurious `ေ` swaps. */
    fun isConsonant(c: Char): Boolean = c in '\u1000'..'\u1021'

    /** Consonants taking tall `ါ` (`U+102B`) instead of `ာ` (`U+102C`). */
    fun isTallAaConsonant(c: Char): Boolean = c in TALL_AA_CONSONANTS

    fun computeInsertEdit(
        tail: String,
        code: Int,
        style: BurmeseTypingStyle,
    ): BufferEdit {
        when (code) {
            KeyCodes.MACRO_TTA_TTHA -> {
                if (style.swapThaway && tail.endsWith("$ZWSP$THAWAY")) {
                    return BufferEdit(deleteBefore = 2, insertText = "$MACRO_TTA_TTHA_TEXT$THAWAY")
                }
                return BufferEdit(deleteBefore = 0, insertText = MACRO_TTA_TTHA_TEXT)
            }

            KeyCodes.MACRO_NNA_DDA -> return BufferEdit(deleteBefore = 0, insertText = MACRO_NNA_DDA_TEXT)
            KeyCodes.MACRO_LAKAUNG -> return BufferEdit(deleteBefore = 0, insertText = MACRO_LAKAUNG_TEXT)
        }

        val ch = code.toChar()
        val c1 = tail.lastOrNull()
        val c2 = tail.getOrNull(tail.length - 2)
        val c3 = tail.getOrNull(tail.length - 3)
        val c4 = tail.getOrNull(tail.length - 4)

        if (ch == THAWAY) {
            return if (style.swapThaway) {
                BufferEdit(deleteBefore = 0, insertText = "$ZWSP$THAWAY")
            } else {
                BufferEdit(deleteBefore = 0, insertText = "$THAWAY")
            }
        }

        if (ch == YAYIT) {
            return when {
                style.swapYayit -> {
                    if (tail.endsWith("$ZWSP$THAWAY")) {
                        BufferEdit(deleteBefore = 2, insertText = "$ZWSP$YAYIT$THAWAY")
                    } else {
                        BufferEdit(deleteBefore = 0, insertText = "$ZWSP$YAYIT")
                    }
                }

                style.swapThaway -> {
                    if (c1 == THAWAY && c2 != ZWSP) {
                        BufferEdit(deleteBefore = 1, insertText = "$YAYIT$THAWAY")
                    } else {
                        BufferEdit(deleteBefore = 0, insertText = "$YAYIT")
                    }
                }

                c1 != null && c1 in COMMON_MEDIAL_SWAP_SET -> {
                    BufferEdit(deleteBefore = 1, insertText = "$YAYIT$c1")
                }

                else -> BufferEdit(deleteBefore = 0, insertText = "$YAYIT")
            }
        }

        if (isConsonant(ch)) {
            if (style.swapThaway &&
                ch == BA &&
                c1 == THAWAY &&
                (c2 == null || (!isConsonant(c2) && c2 != ZWSP && c2 != YAPIN && c2 != YAYIT && c2 != WASWAY && c2 != HATOH))
            ) {
                return BufferEdit(deleteBefore = 1, insertText = "$ch")
            }
            if (style.swapYayit && tail.endsWith("$ZWSP$YAYIT$THAWAY")) {
                return BufferEdit(deleteBefore = 3, insertText = "$ch$YAYIT$THAWAY")
            }
            if (style.swapYayit && tail.endsWith("$ZWSP$YAYIT")) {
                return BufferEdit(deleteBefore = 2, insertText = "$ch$YAYIT")
            }
            if (style.swapThaway && tail.endsWith("$ZWSP$THAWAY")) {
                return BufferEdit(deleteBefore = 2, insertText = "$ch$THAWAY")
            }
            if (tail.length >= 4 && isConsonant(c4!!) && c3 == YAYIT && c2 == THAWAY && c1 == VIRAMA) {
                return BufferEdit(deleteBefore = 3, insertText = "$VIRAMA$ch$YAYIT$THAWAY")
            }
            if (tail.length >= 3 && isConsonant(c3!!) && c2 == THAWAY && c1 == VIRAMA) {
                return BufferEdit(deleteBefore = 2, insertText = "$VIRAMA$ch$THAWAY")
            }
            if (tail.length >= 3 && isConsonant(c3!!) && c2 == YAYIT && c1 == VIRAMA) {
                return BufferEdit(deleteBefore = 2, insertText = "$VIRAMA$ch$YAYIT")
            }
            return BufferEdit(deleteBefore = 0, insertText = "$ch")
        }

        return when (ch) {
            YAPIN -> {
                val swapTarget = c1 != null && (
                    (style.swapThaway && c1 == THAWAY) || c1 in COMMON_MEDIAL_SWAP_SET
                    )
                if (swapTarget) BufferEdit(1, "$YAPIN$c1") else BufferEdit(0, "$YAPIN")
            }

            WASWAY -> when {
                c2 == HATOH && c1 == THAWAY -> BufferEdit(2, "$WASWAY$HATOH$THAWAY")
                style.swapThaway && c1 == THAWAY -> BufferEdit(1, "$WASWAY$THAWAY")
                c1 != null && c1 in WASWAY_SWAP_SET -> BufferEdit(1, "$WASWAY$c1")
                else -> BufferEdit(0, "$WASWAY")
            }

            HATOH -> when {
                style.swapThaway && c2 == WASWAY && c1 == THAWAY -> BufferEdit(2, "$WASWAY$HATOH$THAWAY")
                style.swapThaway && c1 == THAWAY -> BufferEdit(1, "$HATOH$THAWAY")
                c1 != null && c1 in HATOH_SWAP_SET -> BufferEdit(1, "$HATOH$c1")
                else -> BufferEdit(0, "$HATOH")
            }

            LONE_GYI_TIN -> {
                if (c1 != null && c1 in LONE_GYI_TIN_SWAP_SET) {
                    BufferEdit(1, "$LONE_GYI_TIN$c1")
                } else {
                    BufferEdit(0, "$LONE_GYI_TIN")
                }
            }

            TACHIT_NGIN,
            HNAT_CHIT_NGIN,
            -> {
                if (c1 == THEE_THEE_TIN || c1 == AEYI) {
                    BufferEdit(1, "$ch$c1")
                } else {
                    BufferEdit(0, "$ch")
                }
            }

            AEYI -> {
                if (c1 == ZWSP) BufferEdit(1, "$AEYI") else BufferEdit(0, "$AEYI")
            }

            AA -> BufferEdit(0, resolveAaChar(tail).toString())
            else -> BufferEdit(0, "$ch")
        }
    }

    fun computeSmartBackspaceEdit(
        tail: String,
        style: BurmeseTypingStyle,
    ): BufferEdit {
        if (tail.isEmpty()) return BufferEdit(0, "")
        if (!style.swapThaway || tail.length == 1) return BufferEdit(1, "")

        val c1 = tail[tail.length - 1]
        val c2 = tail[tail.length - 2]
        val c3 = tail.getOrNull(tail.length - 3)

        return when (c1) {
            THAWAY -> when {
                c2 == ZWSP -> BufferEdit(2, "")
                c2 == YAYIT && (c3 == ZWSP || c3 == null) -> {
                    BufferEdit(if (c3 == ZWSP) 3 else 2, "$ZWSP$THAWAY")
                }

                c2 == YAYIT -> {
                    if (style.swapYayit) BufferEdit(3, "$ZWSP$YAYIT$THAWAY") else BufferEdit(2, "$THAWAY")
                }

                c2 == YAPIN || c2 == WASWAY || c2 == HATOH -> {
                    if (c3 != ZWSP) BufferEdit(2, "$THAWAY") else BufferEdit(3, "$ZWSP$THAWAY")
                }

                else -> BufferEdit(2, "$ZWSP$THAWAY")
            }

            YAYIT -> {
                if (!style.swapYayit) {
                    BufferEdit(1, "")
                } else {
                    when {
                        c2 == ZWSP -> BufferEdit(2, "")
                        isConsonant(c2) -> BufferEdit(1, "")
                        else -> BufferEdit(2, "$ZWSP$YAYIT")
                    }
                }
            }

            WASWAY -> when {
                isConsonant(c2) || c2 == YAYIT || c2 == YAPIN -> BufferEdit(1, "")
                c2 == THAWAY || c2 == WASWAY -> BufferEdit(2, "")
                else -> BufferEdit(2, "$WASWAY")
            }

            AEYI -> when {
                isConsonant(c2) || c2 == YAYIT || c2 == YAPIN -> BufferEdit(1, "")
                else -> BufferEdit(2, "$AEYI")
            }

            else -> BufferEdit(1, "")
        }
    }

    fun computeAtomicDoubleTapEdit(
        tail: String,
        doubleTapCode: Int,
        style: BurmeseTypingStyle,
    ): BufferEdit {
        val window = tail.takeLast(12)
        val bsEdit = computeSmartBackspaceEdit(window, style)
        val afterBs = applyEdit(window, bsEdit)
        val insertEdit = computeInsertEdit(afterBs, doubleTapCode, style)
        val afterInsert = applyEdit(afterBs, insertEdit)
        return minimalDiff(original = window, updated = afterInsert)
    }

    fun applyEdit(text: String, edit: BufferEdit): String {
        val deleteCount = edit.deleteBefore.coerceIn(0, text.length)
        return text.dropLast(deleteCount) + edit.insertText
    }

    private fun resolveAaChar(tail: String): Char {
        val stem = if (tail.endsWith(THAWAY)) tail.dropLast(1) else tail
        val s1 = stem.lastOrNull() ?: return AA
        if (s1 == YAYIT) return AA

        val s2 = stem.getOrNull(stem.length - 2)
        val s3 = stem.getOrNull(stem.length - 3)
        val s4 = stem.getOrNull(stem.length - 4)

        // Kinzi exception & host consonant tall-ါ rule: `င + ် + ္ + C2` checks `C2 ∈ T`.
        if (s4 == NGA && s3 == ASAT && s2 == VIRAMA && isConsonant(s1)) {
            return if (isTallAaConsonant(s1)) TALL_AA else AA
        }

        // Non-Kinzi Patsint stack (`C1 + ္ + C2`) checks stacked base consonant `C1 ∈ T`.
        if (s3 != null && isConsonant(s3) && s2 == VIRAMA && isConsonant(s1)) {
            return if (isTallAaConsonant(s3)) TALL_AA else AA
        }

        return if (isTallAaConsonant(s1)) TALL_AA else AA
    }

    private fun minimalDiff(original: String, updated: String): BufferEdit {
        val maxPrefix = minOf(original.length, updated.length)
        var common = 0
        while (common < maxPrefix && original[common] == updated[common]) {
            common++
        }
        return BufferEdit(
            deleteBefore = original.length - common,
            insertText = updated.substring(common),
        )
    }
}
