package me.htetoowai.latkwat.prefs

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import me.htetoowai.latkwat.ui.KeyboardTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CustomThemeRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `HexColorCodec parses valid 6-digit hex and rejects malformed inputs`() {
        assertEquals(0xFF5E81AC.toInt(), HexColorCodec.parse("#5E81AC"))
        assertEquals(0xFF5E81AC.toInt(), HexColorCodec.parse("5e81ac"))
        assertEquals(0xFF00FF80.toInt(), HexColorCodec.parse("  #00ff80  "))
        assertEquals("#5E81AC", HexColorCodec.format(0xFF5E81AC.toInt()))
        assertEquals("#5E81AC", HexColorCodec.format(0x005E81AC))

        assertNull(HexColorCodec.parse(""))
        assertNull(HexColorCodec.parse("#12345"))
        assertNull(HexColorCodec.parse("#1234567"))
        assertNull(HexColorCodec.parse("#GGGGGG"))
        assertNull(HexColorCodec.parse("blue"))
    }

    @Test
    fun `DataStoreCustomThemeRepository persists updates across restarts and resets cleanly`() = runBlocking {
        val prefsFile = tempFolder.newFile("custom_theme.preferences_pb").apply { delete() }

        val job1 = SupervisorJob()
        val dataStore1 = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + job1),
            produceFile = { prefsFile },
        )
        val repo1 = DataStoreCustomThemeRepository(dataStore1)
        assertEquals(CustomThemeColors.Default, repo1.customColorsFlow.first())

        repo1.updateColor(CustomThemeColorSlot.BACKGROUND, 0xFF102030.toInt())
        repo1.updateColor(CustomThemeColorSlot.ACCENT_COLOR, 0xFFE53935.toInt())
        val updated = repo1.customColorsFlow.first()
        assertEquals(0xFF102030.toInt(), updated.background)
        assertEquals(0xFFE53935.toInt(), updated.accentColor)
        assertEquals(CustomThemeColors.DEFAULT_KEY_COLOR, updated.keyColor)

        job1.cancelAndJoin()

        val job2 = SupervisorJob()
        val dataStore2 = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + job2),
            produceFile = { prefsFile },
        )
        val repo2 = DataStoreCustomThemeRepository(dataStore2)
        val reloaded = repo2.customColorsFlow.first()
        assertEquals(0xFF102030.toInt(), reloaded.background)
        assertEquals(0xFFE53935.toInt(), reloaded.accentColor)

        repo2.resetToDefault()
        assertEquals(CustomThemeColors.Default, repo2.customColorsFlow.first())
        job2.cancelAndJoin()
    }

    @Test
    fun `KeyboardTheme fromCustom maps all tokens and computes background luminance`() {
        val custom = CustomThemeColors(
            background = 0xFFF5F7FA.toInt(),
            keyColor = 0xFFFFFFFF.toInt(),
            modifierKeyColor = 0xFFE2E6EE.toInt(),
            keyText = 0xFF1E232A.toInt(),
            hintText = 0xFF6B7280.toInt(),
            accentColor = 0xFF2563EB.toInt(),
        )
        val theme = KeyboardTheme.fromCustom(custom)

        assertEquals(custom.background, theme.background)
        assertEquals(custom.keyColor, theme.keyFill)
        assertEquals(custom.accentColor, theme.keyPressedFill)
        assertEquals(custom.modifierKeyColor, theme.modifierKeyFill)
        assertEquals(custom.accentColor, theme.enterKeyFill)
        assertEquals(custom.keyText, theme.keyText)
        assertEquals(custom.hintText, theme.hintText)
        assertEquals(custom.keyText, theme.numberBarText)
        assertEquals(custom.modifierKeyColor, theme.stripDivider)
        assertEquals(custom.modifierKeyColor, theme.candidateChipFill)
        assertEquals(custom.keyText, theme.candidatePrimaryText)
        assertEquals(custom.hintText, theme.wordmarkText)
        assertEquals(custom.modifierKeyColor, theme.popupBackground)
        assertEquals(custom.accentColor, theme.popupHighlight)
        assertEquals(custom.accentColor, theme.popupBorder)

        assertTrue(theme.isLightBackground())
        assertTrue(KeyboardTheme.Light.isLightBackground())
        assertFalse(KeyboardTheme.Dark.isLightBackground())
        assertFalse(KeyboardTheme.fromCustom(CustomThemeColors.Default).isLightBackground())
    }

    @Test
    fun `KeyboardHeightPreset migrates legacy BAGAN stored value to NORMAL`() {
        assertEquals(KeyboardHeightPreset.COMPACT, KeyboardHeightPreset.fromStored("COMPACT"))
        assertEquals(KeyboardHeightPreset.NORMAL, KeyboardHeightPreset.fromStored("NORMAL"))
        assertEquals(KeyboardHeightPreset.TALL, KeyboardHeightPreset.fromStored("TALL"))
        assertEquals(KeyboardHeightPreset.NORMAL, KeyboardHeightPreset.fromStored("BAGAN"))
        assertEquals(KeyboardHeightPreset.NORMAL, KeyboardHeightPreset.fromStored(null))
        assertEquals(KeyboardHeightPreset.NORMAL, KeyboardHeightPreset.fromStored("UNKNOWN_VALUE"))
    }

    @Test
    fun `DataStoreCustomThemeRepository persists key font size percent and migrates legacy presets`() = runBlocking {
        val prefsFile = tempFolder.newFile("font_scale.preferences_pb").apply { delete() }

        val job1 = SupervisorJob()
        val ds1 = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + job1),
            produceFile = { prefsFile },
        )
        val repo1 = DataStoreCustomThemeRepository(ds1)
        assertEquals(KeyFontSize.DEFAULT_PERCENT, repo1.keyFontSizePercentFlow.first())

        repo1.updateKeyFontSizePercent(120)
        assertEquals(120, repo1.keyFontSizePercentFlow.first())
        // Custom theme color reset must leave font size preference intact.
        repo1.resetToDefault()
        assertEquals(120, repo1.keyFontSizePercentFlow.first())
        job1.cancelAndJoin()

        val job2 = SupervisorJob()
        val ds2 = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + job2),
            produceFile = { prefsFile },
        )
        val repo2 = DataStoreCustomThemeRepository(ds2)
        assertEquals(120, repo2.keyFontSizePercentFlow.first())
        repo2.updateKeyFontSizePercent(85)
        assertEquals(90, repo2.keyFontSizePercentFlow.first())
        repo2.updateKeyFontSizePercent(115)
        assertEquals(120, repo2.keyFontSizePercentFlow.first())
        repo2.updateKeyFontSizePercent(40)
        assertEquals(80, repo2.keyFontSizePercentFlow.first())
        repo2.updateKeyFontSizePercent(180)
        assertEquals(130, repo2.keyFontSizePercentFlow.first())
        job2.cancelAndJoin()

        // Verify legacy DataStore preset migration (SMALL -> 90, LARGE -> 120, NORMAL -> 100)
        val legacyFile = tempFolder.newFile("font_scale_legacy.preferences_pb").apply { delete() }
        val legacyJob = SupervisorJob()
        val legacyDs = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + legacyJob),
            produceFile = { legacyFile },
        )
        legacyDs.edit { prefs ->
            prefs[DataStoreCustomThemeRepository.KEY_FONT_SIZE_PRESET] = "SMALL"
        }
        val legacyRepo = DataStoreCustomThemeRepository(legacyDs)
        assertEquals(90, legacyRepo.keyFontSizePercentFlow.first())
        legacyDs.edit { prefs ->
            prefs[DataStoreCustomThemeRepository.KEY_FONT_SIZE_PRESET] = "LARGE"
        }
        assertEquals(120, legacyRepo.keyFontSizePercentFlow.first())
        legacyJob.cancelAndJoin()

        assertEquals(0.80f, KeyFontSize.toScale(80), 0.001f)
        assertEquals(0.90f, KeyFontSize.toScale(85), 0.001f)
        assertEquals(1.00f, KeyFontSize.toScale(100), 0.001f)
        assertEquals(1.20f, KeyFontSize.toScale(115), 0.001f)
        assertEquals(1.30f, KeyFontSize.toScale(130), 0.001f)
        assertEquals(100, KeyFontSize.migrateAndClampPercent(null, "BAD"))
        assertEquals(listOf(80, 90, 100, 110, 120, 130), KeyFontSize.STEPS)
    }

    @Test
    fun `DataStoreCustomThemeRepository persists showKeyBorders across restarts`() = runBlocking {
        val prefsFile = tempFolder.newFile("key_borders.preferences_pb").apply { delete() }

        val job1 = SupervisorJob()
        val ds1 = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + job1),
            produceFile = { prefsFile },
        )
        val repo1 = DataStoreCustomThemeRepository(ds1)
        assertTrue(repo1.showKeyBordersFlow.first())

        repo1.updateShowKeyBorders(false)
        assertFalse(repo1.showKeyBordersFlow.first())
        repo1.resetToDefault()
        assertFalse(repo1.showKeyBordersFlow.first())
        job1.cancelAndJoin()

        val job2 = SupervisorJob()
        val ds2 = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + job2),
            produceFile = { prefsFile },
        )
        val repo2 = DataStoreCustomThemeRepository(ds2)
        assertFalse(repo2.showKeyBordersFlow.first())
        repo2.updateShowKeyBorders(true)
        assertTrue(repo2.showKeyBordersFlow.first())
        job2.cancelAndJoin()
    }

    @Test
    fun `DataStoreCustomThemeRepository persists KEY_BORDER backdrop image blur dim opacity and button size`() = runBlocking {
        val prefsFile = tempFolder.newFile("custom_backdrop.preferences_pb").apply { delete() }

        val job1 = SupervisorJob()
        val ds1 = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + job1),
            produceFile = { prefsFile },
        )
        val repo1 = DataStoreCustomThemeRepository(ds1)
        assertEquals(CustomThemeColors.DEFAULT_KEY_BORDER, repo1.customColorsFlow.first().keyBorder)
        assertEquals(CustomThemeBackdropConfig.Default, repo1.customBackdropConfigFlow.first())
        assertEquals(KeyButtonSizePreset.NORMAL, repo1.keyButtonSizePresetFlow.first())

        repo1.updateColor(CustomThemeColorSlot.KEY_BORDER, 0xFF336699.toInt())
        repo1.updateBackdropImagePath("/tmp/themes/custom_bg_1.jpg")
        repo1.updateCustomBlurEnabled(true)
        repo1.updateCustomImageDimPercent(60)
        repo1.updateCustomBlurOpacityPercent(80)
        repo1.updateKeyButtonSizePreset(KeyButtonSizePreset.SMALL)
        job1.cancelAndJoin()

        val job2 = SupervisorJob()
        val ds2 = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + job2),
            produceFile = { prefsFile },
        )
        val repo2 = DataStoreCustomThemeRepository(ds2)
        assertEquals(0xFF336699.toInt(), repo2.customColorsFlow.first().keyBorder)
        assertEquals(
            CustomThemeBackdropConfig(
                imagePath = "/tmp/themes/custom_bg_1.jpg",
                blurEnabled = true,
                imageDimPercent = 60,
                blurOpacityPercent = 80,
            ),
            repo2.customBackdropConfigFlow.first(),
        )
        assertEquals(KeyButtonSizePreset.SMALL, repo2.keyButtonSizePresetFlow.first())

        repo2.resetToDefault()
        assertEquals(CustomThemeColors.Default, repo2.customColorsFlow.first())
        assertEquals(CustomThemeBackdropConfig.Default, repo2.customBackdropConfigFlow.first())
        // Key button size lives in Layout & Sizing so custom palette reset preserves it.
        assertEquals(KeyButtonSizePreset.SMALL, repo2.keyButtonSizePresetFlow.first())
        job2.cancelAndJoin()
    }
}
