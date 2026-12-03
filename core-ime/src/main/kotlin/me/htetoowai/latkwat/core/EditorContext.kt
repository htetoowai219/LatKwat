package me.htetoowai.latkwat.core

/** Normalized target input field category derived from Android EditorInfo. */
enum class FieldType {
    STANDARD,
    URL,
    EMAIL,
    NUMBER,
    PASSWORD_OR_RAW,
}

/** Normalized Enter/action button semantics derived from EditorInfo.imeOptions. */
enum class ImeAction {
    ENTER,
    DONE,
    GO,
    SEARCH,
    SEND,
    NEXT,
    PREVIOUS,
    NONE,
}

/** Pure-Kotlin description of the connected host editor. */
data class EditorContext(
    val fieldType: FieldType = FieldType.STANDARD,
    val supportsComposing: Boolean = true,
    val imeAction: ImeAction = ImeAction.ENTER,
    val autoCapsMode: Boolean = false,
)
