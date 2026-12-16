package me.htetoowai.latkwat.ui

import android.content.SharedPreferences
import android.content.res.Configuration
import me.htetoowai.latkwat.core.KeyCodes
import me.htetoowai.latkwat.core.KeySpec
import me.htetoowai.latkwat.core.KeyType
import me.htetoowai.latkwat.prefs.CustomThemeBackdropConfig
import me.htetoowai.latkwat.prefs.CustomThemeColors
import me.htetoowai.latkwat.prefs.ImePreferences
import me.htetoowai.latkwat.prefs.KeyCornerRadius
import me.htetoowai.latkwat.prefs.KeySpacingPreset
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
        assertEquals(0xB30F172A.toInt(), frostedDark.background)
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
            frostedOpacityPercent = 40,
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
        assertEquals(0xB3F1F5F9.toInt(), frostedLight.background)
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
    fun `custom theme keyBorder cross-window blur dim overlay button sizes and single-layout alpha work as specified`() {
        val customColors = CustomThemeColors(
            background = 0xFF20242A.toInt(),
            keyBorder = 0xFF778899.toInt(),
        )
        val noImageBlur = CustomThemeBackdropConfig(
            imagePath = null,
            blurEnabled = true,
            blurOpacityPercent = 75,
        )
        val blurredTheme = KeyboardTheme.fromCustom(
            custom = customColors,
            backdropConfig = noImageBlur,
            sdkInt = 31,
            isCrossWindowBlurEnabled = true,
        )
        assertEquals(0xFF778899.toInt(), blurredTheme.keyBorder)
        assertEquals(0xBF20242A.toInt(), blurredTheme.background)

        val fallbackPre31 = KeyboardTheme.fromCustom(
            custom = customColors,
            backdropConfig = noImageBlur,
            sdkInt = 30,
            isCrossWindowBlurEnabled = true,
        )
        assertEquals(0xFF20242A.toInt(), fallbackPre31.background)

        val fallbackBlurOff = KeyboardTheme.fromCustom(
            custom = customColors,
            backdropConfig = noImageBlur,
            sdkInt = 31,
            isCrossWindowBlurEnabled = false,
        )
        assertEquals(0xFF20242A.toInt(), fallbackBlurOff.background)

        // When image is set with default background, neutral black avoids color tints and buttons drop alpha so the image shows through
        val defaultBgImageColors = CustomThemeColors(
            actionKeyAccent = 0xFFEF2222.toInt(),
            keyPressHighlight = 0xFFEF2222.toInt(),
        )
        val imageConfig = CustomThemeBackdropConfig(
            imagePath = "/files/themes/custom_bg.jpg",
            blurEnabled = true,
            imageDimPercent = 50,
        )
        val imageTheme = KeyboardTheme.fromCustom(
            custom = defaultBgImageColors,
            backdropConfig = imageConfig,
            sdkInt = 34,
            isCrossWindowBlurEnabled = true,
        )
        assertEquals(0xFF000000.toInt(), imageTheme.background)
        assertEquals(0x00000000, imageTheme.candidateStripBackground)
        assertEquals(
            0x80000000.toInt(),
            KeyboardTheme.dimOverlayColor(imageTheme.background, dimPercent = 50),
        )
        assertTrue(((imageTheme.keyFill ushr 24) and 0xFF) < 0x40)
        assertTrue(((imageTheme.modifierKeyFill ushr 24) and 0xFF) < 0x50)
        assertTrue(((imageTheme.enterKeyFill ushr 24) and 0xFF) < 0x70)
        assertTrue(((imageTheme.keyBorder ushr 24) and 0xFF) < 0x50)
        assertEquals(0xEF2222, imageTheme.enterKeyFill and 0x00FFFFFF)
        assertEquals(0xFF, (imageTheme.popupBackground ushr 24) and 0xFF)
        assertEquals(
            10,
            CustomThemeBackdropConfig.DEFAULT_IMAGE_DIM_PERCENT,
        )

        // KeySpacingPreset TIGHT < NORMAL < SPACIOUS gaps, plus legacy SMALL migration
        assertTrue(KeySpacingPreset.TIGHT.horizontalGapDp < KeySpacingPreset.NORMAL.horizontalGapDp)
        assertTrue(KeySpacingPreset.NORMAL.horizontalGapDp < KeySpacingPreset.SPACIOUS.horizontalGapDp)
        assertTrue(KeySpacingPreset.TIGHT.verticalGapDp < KeySpacingPreset.NORMAL.verticalGapDp)
        assertTrue(KeySpacingPreset.NORMAL.verticalGapDp < KeySpacingPreset.SPACIOUS.verticalGapDp)
        assertEquals(KeySpacingPreset.SPACIOUS, KeySpacingPreset.fromStored(null, legacySizePreset = "SMALL"))
        assertEquals(KeySpacingPreset.NORMAL, KeySpacingPreset.fromStored(null, legacySizePreset = "NORMAL"))

        // Derive bevel ledge color for opaque, near-black, and translucent Frosted keys
        assertEquals(0x470F172A, KeyboardTheme.deriveKeyBevelColor(0x24FFFFFF))
        assertEquals(0xFF1E2228.toInt(), KeyboardTheme.deriveKeyBevelColor(0xFF000000.toInt()))
        assertEquals(0xFF1E2228.toInt(), KeyboardTheme.deriveKeyBevelColor(0xFF101214.toInt()))
        val darkenedGray = KeyboardTheme.deriveKeyBevelColor(0xFF646464.toInt())
        assertEquals(0xFF3E3E3E.toInt(), darkenedGray)

        // Candidate strip stays transparent on seamless backdrop/blur when uncustomized, but shows custom override
        val seamlessBlurCustom = KeyboardTheme.fromCustom(
            custom = CustomThemeColors(
                background = 0xFF20242A.toInt(),
                candidateStripBackground = 0xFF20242A.toInt(),
            ),
            backdropConfig = noImageBlur,
            sdkInt = 31,
            isCrossWindowBlurEnabled = true,
            keyCornerRadiusDp = 11,
        )
        assertEquals(0x00000000, seamlessBlurCustom.candidateStripBackground)
        assertEquals(11f, seamlessBlurCustom.keyCornerRadiusDp, 0.001f)

        val distinctStripCustom = KeyboardTheme.fromCustom(
            custom = CustomThemeColors(
                background = 0xFF20242A.toInt(),
                candidateStripBackground = 0xFF334155.toInt(),
            ),
            backdropConfig = noImageBlur,
            sdkInt = 31,
            isCrossWindowBlurEnabled = true,
            keyCornerRadiusDp = 2, // clamps to 4dp
        )
        assertEquals(0xFF334155.toInt(), distinctStripCustom.candidateStripBackground)
        assertEquals(KeyCornerRadius.MIN_DP.toFloat(), distinctStripCustom.keyCornerRadiusDp, 0.001f)

        // Single-layout disabled SWITCH_LAYOUT renders full alpha while other disabled keys dim
        val singleLayoutBtn = KeySpec(
            code = KeyCodes.SWITCH_LAYOUT,
            label = "EN",
            keyType = KeyType.ACTION,
            enabled = false,
        )
        val otherDisabledBtn = KeySpec(
            code = KeyCodes.PASTE,
            label = "Paste",
            keyType = KeyType.ACTION,
            enabled = false,
        )
        assertEquals(1.0f, KeyboardView.effectiveVisualAlpha(singleLayoutBtn), 0.0001f)
        assertEquals(KeyboardView.DISABLED_KEY_ALPHA, KeyboardView.effectiveVisualAlpha(otherDisabledBtn), 0.0001f)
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

    @Test
    fun `frosted opacity clamping and dynamic alpha tokens enforce 40 to 90 percent in 5 percent steps`() {
        assertEquals(40, ImePreferences.clampFrostedOpacityPercent(10))
        assertEquals(40, ImePreferences.clampFrostedOpacityPercent(42))
        assertEquals(45, ImePreferences.clampFrostedOpacityPercent(43))
        assertEquals(70, ImePreferences.clampFrostedOpacityPercent(70))
        assertEquals(90, ImePreferences.clampFrostedOpacityPercent(120))

        val dark40 = KeyboardTheme.frostedDark(40)
        val dark90 = KeyboardTheme.frostedDark(90)
        assertEquals(102, (dark40.background ushr 24) and 0xFF)
        assertEquals(0x0F172A, dark40.background and 0x00FFFFFF)
        assertEquals(230, (dark90.background ushr 24) and 0xFF)
        assertEquals(0x0F172A, dark90.background and 0x00FFFFFF)

        val light55 = KeyboardTheme.frostedLight(55)
        assertEquals(140, (light55.background ushr 24) and 0xFF)
        assertEquals(0xF1F5F9, light55.background and 0x00FFFFFF)

        val backingPrefs = InMemorySharedPreferences()
        val prefs = SharedPreferencesImePreferences(backingPrefs, sdkInt = 34)
        assertEquals(70, prefs.frostedOpacityPercent)
        prefs.frostedOpacityPercent = 25
        assertEquals(40, prefs.frostedOpacityPercent)
        prefs.frostedOpacityPercent = 88
        assertEquals(90, prefs.frostedOpacityPercent)
    }

    @Test
    fun `SharedPreferencesImePreferences tracks lastSeenVersion without marking prior user prefs and persists autoCapitalizeEnabled`() {
        val backingPrefs = InMemorySharedPreferences()
        val prefs = SharedPreferencesImePreferences(backingPrefs, sdkInt = 34)

        assertFalse(prefs.hasPriorUserPrefs())
        assertEquals(null, prefs.lastSeenVersion)
        assertTrue(prefs.autoCapitalizeEnabled)

        prefs.recordVersionSeenIfUnset("0.5.0")
        assertEquals("0.5.0", prefs.lastSeenVersion)
        assertFalse(prefs.hasPriorUserPrefs())

        prefs.recordVersionSeenIfUnset("0.6.0")
        assertEquals("0.5.0", prefs.lastSeenVersion)

        val changedKeys = mutableListOf<String>()
        val listener: (String) -> Unit = { key -> changedKeys.add(key) }
        prefs.registerListener(listener)

        prefs.autoCapitalizeEnabled = false
        assertFalse(prefs.autoCapitalizeEnabled)
        assertTrue(SharedPreferencesImePreferences.KEY_AUTO_CAPITALIZE_ENABLED in changedKeys)
        assertTrue(prefs.hasPriorUserPrefs())

        assertTrue(prefs.clipboardHistoryEnabled)
        prefs.clipboardHistoryEnabled = false
        assertFalse(prefs.clipboardHistoryEnabled)
        assertTrue(SharedPreferencesImePreferences.KEY_CLIPBOARD_HISTORY_ENABLED in changedKeys)

        prefs.unregisterListener(listener)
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
