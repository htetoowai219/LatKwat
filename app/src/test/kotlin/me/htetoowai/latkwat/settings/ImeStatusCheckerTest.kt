package me.htetoowai.latkwat.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImeStatusCheckerTest {

    private val pkg = "me.htetoowai.latkwat"
    private val serviceClass = "me.htetoowai.latkwat.ime.LatKwatImeService"

    @Test
    fun `parseComponentName normalizes short and full flattened component names`() {
        assertEquals(
            pkg to serviceClass,
            ImeStatusChecker.parseComponentName("$pkg/.ime.LatKwatImeService"),
        )
        assertEquals(
            pkg to serviceClass,
            ImeStatusChecker.parseComponentName("$pkg/$serviceClass"),
        )
        assertNull(ImeStatusChecker.parseComponentName(null))
        assertNull(ImeStatusChecker.parseComponentName(""))
        assertNull(ImeStatusChecker.parseComponentName("   "))
        assertNull(ImeStatusChecker.parseComponentName("invalid"))
        assertNull(ImeStatusChecker.parseComponentName("$pkg/"))
        assertNull(ImeStatusChecker.parseComponentName("/.Service"))
        assertNull(ImeStatusChecker.parseComponentName("$pkg/a/b"))
    }

    @Test
    fun `isServiceEnabled matches full and short service names for target package only`() {
        assertTrue(
            ImeStatusChecker.isServiceEnabled(
                enabledServices = listOf("com.other.ime" to "com.other.Service", pkg to serviceClass),
                targetPackage = pkg,
                targetServiceClass = serviceClass,
            ),
        )
        assertTrue(
            ImeStatusChecker.isServiceEnabled(
                enabledServices = listOf(pkg to ".ime.LatKwatImeService"),
                targetPackage = pkg,
                targetServiceClass = serviceClass,
            ),
        )
        assertFalse(
            ImeStatusChecker.isServiceEnabled(
                enabledServices = listOf("com.other.ime" to serviceClass),
                targetPackage = pkg,
                targetServiceClass = serviceClass,
            ),
        )
        assertFalse(
            ImeStatusChecker.isServiceEnabled(
                enabledServices = listOf(pkg to "me.htetoowai.latkwat.ime.OtherService"),
                targetPackage = pkg,
                targetServiceClass = serviceClass,
            ),
        )
        assertFalse(
            ImeStatusChecker.isServiceEnabled(
                enabledServices = emptyList(),
                targetPackage = pkg,
                targetServiceClass = serviceClass,
            ),
        )
    }

    @Test
    fun `isServiceSelected matches flattened component names safely`() {
        assertTrue(
            ImeStatusChecker.isServiceSelected(
                defaultInputMethod = "$pkg/.ime.LatKwatImeService",
                targetPackage = pkg,
                targetServiceClass = serviceClass,
            ),
        )
        assertTrue(
            ImeStatusChecker.isServiceSelected(
                defaultInputMethod = "$pkg/$serviceClass",
                targetPackage = pkg,
                targetServiceClass = serviceClass,
            ),
        )
        assertFalse(
            ImeStatusChecker.isServiceSelected(
                defaultInputMethod = "com.google.android.inputmethod.latin/com.android.inputmethod.latin.LatinIME",
                targetPackage = pkg,
                targetServiceClass = serviceClass,
            ),
        )
        assertFalse(ImeStatusChecker.isServiceSelected(null, pkg, serviceClass))
        assertFalse(ImeStatusChecker.isServiceSelected("", pkg, serviceClass))
    }

    @Test
    fun `imeStatus isReady requires both enabled and selected`() {
        assertFalse(ImeStatus(isEnabled = false, isSelected = false).isReady)
        assertFalse(ImeStatus(isEnabled = true, isSelected = false).isReady)
        assertFalse(ImeStatus(isEnabled = false, isSelected = true).isReady)
        assertTrue(ImeStatus(isEnabled = true, isSelected = true).isReady)
    }
}
