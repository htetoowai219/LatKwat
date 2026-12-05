package me.htetoowai.latkwat.ui

import android.content.SharedPreferences
import android.content.res.Configuration
import me.htetoowai.latkwat.prefs.ImePreferences
import me.htetoowai.latkwat.prefs.SharedPreferencesImePreferences
import me.htetoowai.latkwat.prefs.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardThemeAndPaddingTest {

    @Test
    fun `ThemeMode frosted resolution falls back to Dark and Light below API 31`() {
        assertTrue(ThemeMode.FROSTED_DARK.isFrosted)
        assertTrue(ThemeMode.FROSTED_LIGHT.isFrosted)
        assertFalse(ThemeMode.DARK.isFrosted)
        assertFalse(ThemeMode.LIGHT.isFrosted)

        assertEquals(ThemeMode.DARK, ThemeMode.FROSTED_DARK.resolveForApi(sdkInt = 30))
        assertEquals(ThemeMode.LIGHT, ThemeMode.FROSTED_LIGHT.resolveForApi(sdkInt = 30))
        assertEquals(ThemeMode.DARK, ThemeMode.FROSTED_DARK.resolveForApi(sdkInt = 26))

        assertEquals(ThemeMode.FROSTED_DARK, ThemeMode.FROSTED_DARK.resolveForApi(sdkInt = 31))
        assertEquals(ThemeMode.FROSTED_LIGHT, ThemeMode.FROSTED_LIGHT.resolveForApi(sdkInt = 34))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.SYSTEM.resolveForApi(sdkInt = 30))
    }

    @Test
    fun `frosted themes use translucent blur tokens when enabled and 100pct opaque Slate or Cool-White when blur disabled`() {
        val config = Configuration()

        val frostedDark = KeyboardTheme.fromConfiguration(
            configuration = config,
            themeMode = ThemeMode.FROSTED_DARK,
            sdkInt = 31,
            isCrossWindowBlurEnabled = true,
        )
        assertEquals(KeyboardTheme.FrostedDark, frostedDark)
        assertEquals(0xAD0F172A.toInt(), frostedDark.background)
        assertEquals(0x24FFFFFF.toInt(), frostedDark.keyFill)
        assertEquals(0x38FFFFFF.toInt(), frostedDark.modifierKeyFill)
        assertEquals(0x1FFFFFFF.toInt(), frostedDark.keyBorder)
        assertEquals(0xFFF8FAFC.toInt(), frostedDark.keyText)
        assertEquals(0xEB0F172A.toInt(), frostedDark.popupBackground)
        assertFalse(frostedDark.isLightBackground())

        val frostedDarkFallback = KeyboardTheme.fromConfiguration(
            configuration = config,
            themeMode = ThemeMode.FROSTED_DARK,
            sdkInt = 31,
            isCrossWindowBlurEnabled = false,
        )
        assertEquals(KeyboardTheme.FrostedDarkOpaque, frostedDarkFallback)
        assertEquals(0xFF0F172A.toInt(), frostedDarkFallback.background)
        assertFalse(frostedDarkFallback.isLightBackground())

        val frostedLight = KeyboardTheme.fromConfiguration(
            configuration = config,
            themeMode = ThemeMode.FROSTED_LIGHT,
            sdkInt = 31,
            isCrossWindowBlurEnabled = true,
        )
        assertEquals(KeyboardTheme.FrostedLight, frostedLight)
        assertEquals(0xBDF1F5F9.toInt(), frostedLight.background)
        assertEquals(0x9EFFFFFF.toInt(), frostedLight.keyFill)
        assertEquals(0xCCFFFFFF.toInt(), frostedLight.modifierKeyFill)
        assertEquals(0x1A0F172A.toInt(), frostedLight.keyBorder)
        assertEquals(0xFF0F172A.toInt(), frostedLight.keyText)
        assertEquals(0xF0FFFFFF.toInt(), frostedLight.popupBackground)
        assertTrue(frostedLight.isLightBackground())

        val frostedLightFallback = KeyboardTheme.fromConfiguration(
            configuration = config,
            themeMode = ThemeMode.FROSTED_LIGHT,
            sdkInt = 31,
            isCrossWindowBlurEnabled = false,
        )
        assertEquals(KeyboardTheme.FrostedLightOpaque, frostedLightFallback)
        assertEquals(0xFFF1F5F9.toInt(), frostedLightFallback.background)
        assertTrue(frostedLightFallback.isLightBackground())

        assertEquals(
            KeyboardTheme.Dark,
            KeyboardTheme.fromConfiguration(
                configuration = config,
                themeMode = ThemeMode.FROSTED_DARK,
                sdkInt = 30,
                isCrossWindowBlurEnabled = true,
            ),
        )
        assertEquals(
            KeyboardTheme.Light,
            KeyboardTheme.fromConfiguration(
                configuration = config,
                themeMode = ThemeMode.FROSTED_LIGHT,
                sdkInt = 30,
                isCrossWindowBlurEnabled = true,
            ),
        )
    }

    @Test
    fun `bottom padding clamps to 0-48dp in 4dp steps and stacks cleanly on system nav bar insets`() {
        assertEquals(0, ImePreferences.clampBottomPaddingDp(-12))
        assertEquals(0, ImePreferences.clampBottomPaddingDp(0))
        assertEquals(0, ImePreferences.clampBottomPaddingDp(1))
        assertEquals(4, ImePreferences.clampBottomPaddingDp(2))
        assertEquals(4, ImePreferences.clampBottomPaddingDp(5))
        assertEquals(16, ImePreferences.clampBottomPaddingDp(16))
        assertEquals(48, ImePreferences.clampBottomPaddingDp(48))
        assertEquals(48, ImePreferences.clampBottomPaddingDp(99))

        assertEquals(
            48 + 32,
            ImeContainerView.computeAdditiveBottomPaddingPx(
                systemBottomInsetPx = 48,
                userBottomPaddingDp = 16,
                density = 2f,
            ),
        )
        assertEquals(
            60,
            ImeContainerView.computeAdditiveBottomPaddingPx(
                systemBottomInsetPx = 60,
                userBottomPaddingDp = 0,
                density = 2.5f,
            ),
        )
        assertEquals(
            10 + 144,
            ImeContainerView.computeAdditiveBottomPaddingPx(
                systemBottomInsetPx = 10,
                userBottomPaddingDp = 64,
                density = 3f,
            ),
        )
    }

    @Test
    fun `SharedPreferencesImePreferences resolves frosted modes by API and clamps bottom padding`() {
        val backingPrefs = InMemorySharedPreferences()
        val prefs31 = SharedPreferencesImePreferences(backingPrefs, sdkInt = 31)
        val prefs30 = SharedPreferencesImePreferences(backingPrefs, sdkInt = 30)

        prefs31.themeMode = ThemeMode.FROSTED_DARK
        assertEquals(ThemeMode.FROSTED_DARK, prefs31.themeMode)
        assertEquals(ThemeMode.DARK, prefs30.themeMode)

        backingPrefs.edit()
            .putString(SharedPreferencesImePreferences.KEY_THEME_MODE, ThemeMode.FROSTED_LIGHT.name)
            .apply()
        assertEquals(ThemeMode.FROSTED_LIGHT, prefs31.themeMode)
        assertEquals(ThemeMode.LIGHT, prefs30.themeMode)

        val changedKeys = mutableListOf<String>()
        val listener: (String) -> Unit = { key -> changedKeys.add(key) }
        prefs31.registerListener(listener)

        prefs31.keyboardBottomPaddingDp = 18
        assertEquals(20, prefs31.keyboardBottomPaddingDp)
        prefs31.keyboardBottomPaddingDp = 100
        assertEquals(48, prefs31.keyboardBottomPaddingDp)
        prefs31.keyboardBottomPaddingDp = -8
        assertEquals(0, prefs31.keyboardBottomPaddingDp)

        assertTrue(SharedPreferencesImePreferences.KEY_KEYBOARD_BOTTOM_PADDING_DP in changedKeys)
        prefs31.unregisterListener(listener)
    }

    private class InMemorySharedPreferences : SharedPreferences {
        private val data = linkedMapOf<String, Any?>()
        private val listeners = linkedSetOf<SharedPreferences.OnSharedPreferenceChangeListener>()

        override fun getAll(): MutableMap<String, *> = data.toMutableMap()
        override fun getString(key: String?, defValue: String?): String? =
            (data[key] as? String) ?: defValue

        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            (data[key] as? Set<String>)?.toMutableSet() ?: defValues

        override fun getInt(key: String?, defValue: Int): Int =
            (data[key] as? Int) ?: defValue

        override fun getLong(key: String?, defValue: Long): Long =
            (data[key] as? Long) ?: defValue

        override fun getFloat(key: String?, defValue: Float): Float =
            (data[key] as? Float) ?: defValue

        override fun getBoolean(key: String?, defValue: Boolean): Boolean =
            (data[key] as? Boolean) ?: defValue

        override fun contains(key: String?): Boolean = key != null && data.containsKey(key)

        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val pending = linkedMapOf<String, Any?>()
            private var clearAll = false

            override fun putString(key: String?, value: String?) = apply {
                if (key != null) pending[key] = value
            }

            override fun putStringSet(key: String?, values: MutableSet<String>?) = apply {
                if (key != null) pending[key] = values?.toSet()
            }

            override fun putInt(key: String?, value: Int) = apply {
                if (key != null) pending[key] = value
            }

            override fun putLong(key: String?, value: Long) = apply {
                if (key != null) pending[key] = value
            }

            override fun putFloat(key: String?, value: Float) = apply {
                if (key != null) pending[key] = value
            }

            override fun putBoolean(key: String?, value: Boolean) = apply {
                if (key != null) pending[key] = value
            }

            override fun remove(key: String?) = apply {
                if (key != null) pending[key] = null
            }

            override fun clear() = apply {
                clearAll = true
            }

            override fun commit(): Boolean {
                apply()
                return true
            }

            override fun apply() {
                if (clearAll) {
                    data.clear()
                }
                val modified = mutableListOf<String>()
                for ((k, v) in pending) {
                    if (v == null) {
                        if (data.remove(k) != null) modified.add(k)
                    } else {
                        data[k] = v
                        modified.add(k)
                    }
                }
                for (key in modified) {
                    listeners.toList().forEach { it.onSharedPreferenceChanged(this@InMemorySharedPreferences, key) }
                }
            }
        }

        override fun registerOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?,
        ) {
            if (listener != null) listeners.add(listener)
        }

        override fun unregisterOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?,
        ) {
            if (listener != null) listeners.remove(listener)
        }
    }
}
