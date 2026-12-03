package me.htetoowai.latkwat.ime

import android.text.InputType
import android.view.inputmethod.EditorInfo
import me.htetoowai.latkwat.core.FieldType
import me.htetoowai.latkwat.core.ImeAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorContextMapperTest {

    @Test
    fun `standard text field enables composing and maps ime actions`() {
        val ctx = EditorContextMapper.map(
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES,
            imeOptions = EditorInfo.IME_ACTION_SEARCH,
            autoCapsMode = true,
        )
        assertEquals(FieldType.STANDARD, ctx.fieldType)
        assertTrue(ctx.supportsComposing)
        assertEquals(ImeAction.SEARCH, ctx.imeAction)
        assertTrue(ctx.autoCapsMode)
    }

    @Test
    fun `no enter action flag forces ENTER`() {
        val ctx = EditorContextMapper.map(
            inputType = InputType.TYPE_CLASS_TEXT,
            imeOptions = EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_ENTER_ACTION,
            autoCapsMode = false,
        )
        assertEquals(ImeAction.ENTER, ctx.imeAction)
    }

    @Test
    fun `url and email fields disable composing and suppress autoCaps`() {
        val url = EditorContextMapper.map(
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI,
            imeOptions = EditorInfo.IME_ACTION_GO,
            autoCapsMode = true,
        )
        assertEquals(FieldType.URL, url.fieldType)
        assertFalse(url.supportsComposing)
        assertEquals(ImeAction.GO, url.imeAction)
        assertFalse(url.autoCapsMode)

        val email = EditorContextMapper.map(
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            imeOptions = EditorInfo.IME_ACTION_NEXT,
            autoCapsMode = true,
        )
        assertEquals(FieldType.EMAIL, email.fieldType)
        assertFalse(email.supportsComposing)
        assertEquals(ImeAction.NEXT, email.imeAction)
        assertFalse(email.autoCapsMode)

        val webEmail = EditorContextMapper.map(
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
            imeOptions = EditorInfo.IME_ACTION_DONE,
        )
        assertEquals(FieldType.EMAIL, webEmail.fieldType)
        assertFalse(webEmail.supportsComposing)
    }

    @Test
    fun `password, null, number, and no-suggestions fields disable composing`() {
        val password = EditorContextMapper.map(
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD,
            imeOptions = EditorInfo.IME_ACTION_DONE,
            autoCapsMode = true,
        )
        assertEquals(FieldType.PASSWORD_OR_RAW, password.fieldType)
        assertFalse(password.supportsComposing)
        assertFalse(password.autoCapsMode)

        val visiblePassword = EditorContextMapper.map(
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            imeOptions = EditorInfo.IME_ACTION_NONE,
        )
        assertEquals(FieldType.PASSWORD_OR_RAW, visiblePassword.fieldType)
        assertFalse(visiblePassword.supportsComposing)
        assertEquals(ImeAction.NONE, visiblePassword.imeAction)

        val nullType = EditorContextMapper.map(
            inputType = InputType.TYPE_NULL,
            imeOptions = 0,
        )
        assertEquals(FieldType.PASSWORD_OR_RAW, nullType.fieldType)
        assertFalse(nullType.supportsComposing)

        val noSuggestions = EditorContextMapper.map(
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,
            imeOptions = EditorInfo.IME_ACTION_DONE,
        )
        assertEquals(FieldType.STANDARD, noSuggestions.fieldType)
        assertFalse(noSuggestions.supportsComposing)

        val number = EditorContextMapper.map(
            inputType = InputType.TYPE_CLASS_NUMBER,
            imeOptions = EditorInfo.IME_ACTION_DONE,
        )
        assertEquals(FieldType.NUMBER, number.fieldType)
        assertFalse(number.supportsComposing)
    }
}
