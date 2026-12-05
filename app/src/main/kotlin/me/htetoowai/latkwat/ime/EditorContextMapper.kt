package me.htetoowai.latkwat.ime

import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import me.htetoowai.latkwat.core.EditorContext
import me.htetoowai.latkwat.core.FieldType
import me.htetoowai.latkwat.core.ImeAction
import me.htetoowai.latkwat.engine.en.EnglishAutoCapsPolicy

/** Maps Android [EditorInfo] and cursor caps state into a pure [EditorContext]. */
object EditorContextMapper {

    fun map(
        editorInfo: EditorInfo?,
        inputConnection: InputConnection?,
        autoCapitalizeEnabled: Boolean = true,
    ): EditorContext {
        if (editorInfo == null) {
            return EditorContext()
        }
        val preliminary = map(
            inputType = editorInfo.inputType,
            imeOptions = editorInfo.imeOptions,
            autoCapsMode = false,
        )
        val platformCaps = preliminary.fieldType == FieldType.STANDARD &&
            autoCapitalizeEnabled &&
            inputConnection != null &&
            inputConnection.getCursorCapsMode(editorInfo.inputType) != 0
        val beforeCursor = if (preliminary.fieldType == FieldType.STANDARD && autoCapitalizeEnabled) {
            inputConnection?.getTextBeforeCursor(AUTO_CAP_LOOKBEHIND_CHARS, 0)?.toString()
        } else {
            null
        }
        val shouldAutoCap = EnglishAutoCapsPolicy.shouldAutoCapitalize(
            enabled = autoCapitalizeEnabled,
            editor = preliminary.copy(autoCapsMode = platformCaps),
            textBeforeCursor = beforeCursor,
        )

        return preliminary.copy(autoCapsMode = shouldAutoCap)
    }

    private const val AUTO_CAP_LOOKBEHIND_CHARS = 64

    fun map(
        inputType: Int,
        imeOptions: Int,
        autoCapsMode: Boolean = false,
    ): EditorContext {
        val typeClass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION

        val (fieldType, supportsComposing) = when (typeClass) {
            InputType.TYPE_NULL -> FieldType.PASSWORD_OR_RAW to false

            InputType.TYPE_CLASS_NUMBER,
            InputType.TYPE_CLASS_PHONE,
            InputType.TYPE_CLASS_DATETIME,
            -> FieldType.NUMBER to false

            InputType.TYPE_CLASS_TEXT -> when (variation) {
                InputType.TYPE_TEXT_VARIATION_URI -> FieldType.URL to false

                InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
                -> FieldType.EMAIL to false

                InputType.TYPE_TEXT_VARIATION_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
                -> FieldType.PASSWORD_OR_RAW to false

                else -> {
                    val noSuggestions = (inputType and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) != 0
                    FieldType.STANDARD to !noSuggestions
                }
            }

            else -> FieldType.STANDARD to true
        }

        val imeAction = mapImeAction(imeOptions)
        val normalizedAutoCaps = autoCapsMode && fieldType == FieldType.STANDARD

        return EditorContext(
            fieldType = fieldType,
            supportsComposing = supportsComposing,
            imeAction = imeAction,
            autoCapsMode = normalizedAutoCaps,
        )
    }

    private fun mapImeAction(imeOptions: Int): ImeAction {
        if ((imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0) {
            return ImeAction.ENTER
        }
        return when (imeOptions and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_DONE -> ImeAction.DONE
            EditorInfo.IME_ACTION_GO -> ImeAction.GO
            EditorInfo.IME_ACTION_SEARCH -> ImeAction.SEARCH
            EditorInfo.IME_ACTION_SEND -> ImeAction.SEND
            EditorInfo.IME_ACTION_NEXT -> ImeAction.NEXT
            EditorInfo.IME_ACTION_PREVIOUS -> ImeAction.PREVIOUS
            EditorInfo.IME_ACTION_NONE -> ImeAction.NONE
            else -> ImeAction.ENTER
        }
    }
}
