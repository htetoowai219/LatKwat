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

/** Immutable UI/engine state snapshot for the active keyboard session. */
data class KeyboardState(
    val activeEngineId: String = "en",
    val layer: KeyboardLayer = KeyboardLayer.ALPHABET,
    val shiftState: ShiftState = ShiftState.OFF,
    val numberBarVisible: Boolean = false,
)
