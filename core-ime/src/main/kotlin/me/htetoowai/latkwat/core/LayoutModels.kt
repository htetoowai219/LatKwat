package me.htetoowai.latkwat.core

/** Visual and behavioral role of a key within [KeyboardLayout]. */
enum class KeyType {
    CHARACTER,
    MODIFIER,
    SPACE,
    ENTER,
    BACKSPACE,
    ACTION,
}

/** Single selectable option shown inside a key's long-press popup strip. */
data class PopupItem(
    val code: Int,
    val label: String,
    val outputText: String? = null,
)

/** Immutable specification for a single key slot in a keyboard row. */
data class KeySpec(
    val code: Int,
    val doubleTapCode: Int? = null,
    val shiftedCode: Int? = null,
    val label: String = "",
    val shiftedLabel: String? = null,
    val hintLabel: String? = null,
    val outputText: String? = null,
    val popupItems: List<PopupItem> = emptyList(),
    val longPressCode: Int? = null,
    val widthWeight: Float = 10f,
    val leftGapWeight: Float = 0f,
    val keyType: KeyType = KeyType.CHARACTER,
    val repeatable: Boolean = false,
    val sticky: Boolean = false,
    val enabled: Boolean = true,
    val flickSpec: FlickSpec? = null,
)

/** Per-language keyboard layout variant selectable via the Row 0 Layout Switcher. */
data class KeyboardLayoutVariant(
    val id: String,
    val badgeLabel: String,
)

/** Horizontal row of keys whose gaps and key weights sum to 100f (or trailing-padded). */
data class KeyRow(
    val keys: List<KeySpec>,
    val trailingGapWeight: Float = 0f,
)

/** Complete declarative keyboard layout produced by an [InputEngine] for a given state. */
data class KeyboardLayout(
    val rows: List<KeyRow>,
    val numberBarDigits: List<KeySpec>,
    val spaceLabel: String,
    val symbolsToggleLabel: String,
)
