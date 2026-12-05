package me.htetoowai.latkwat.core

/** Shift lock progression for alphabet layers. */
enum class ShiftState {
    OFF,
    SHIFTED,
    CAPS_LOCK,
}

/** Active keyboard keymap layer. */
enum class KeyboardLayer {
    ALPHABET,
    SYMBOLS_MAIN,
    SYMBOLS_ALT,
    SYMBOLS_NUMPAD,
}

/** Burmese visual-to-Unicode input ordering styles grounded in `docs/bagan-spec.md`. */
enum class BurmeseTypingStyle(
    val swapThaway: Boolean,
    val swapYayit: Boolean,
) {
    BAGAN(swapThaway = true, swapYayit = true),
    THIN_BONE_GYI(swapThaway = true, swapYayit = false),
    UNICODE(swapThaway = false, swapYayit = false),
    ;

    companion object {
        fun fromStored(value: String?): BurmeseTypingStyle =
            entries.firstOrNull { it.name == value } ?: BAGAN
    }
}

/** Immutable UI/engine state snapshot for the active keyboard session. */
data class KeyboardState(
    val activeEngineId: String = "en",
    val layer: KeyboardLayer = KeyboardLayer.ALPHABET,
    val shiftState: ShiftState = ShiftState.OFF,
    val numberBarVisible: Boolean = false,
    val burmeseTypingStyle: BurmeseTypingStyle = BurmeseTypingStyle.BAGAN,
    val doubleTapEnabled: Boolean = true,
    val doubleSpacePeriodEnabled: Boolean = true,
    val autoCapitalizeEnabled: Boolean = true,
    val activeLayoutIds: Map<String, String> = emptyMap(),
    val isComposing: Boolean = false,
)
