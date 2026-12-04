package me.htetoowai.latkwat.prefs

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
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
    fun `DataStoreCustomThemeRepository persists KeyFontSizePreset independently across restarts`() = runBlocking {
        val prefsFile = tempFolder.newFile("font_scale.preferences_pb").apply { delete() }

        val job1 = SupervisorJob()
        val ds1 = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + job1),
            produceFile = { prefsFile },
        )
        val repo1 = DataStoreCustomThemeRepository(ds1)
        assertEquals(KeyFontSizePreset.NORMAL, repo1.keyFontSizeFlow.first())

        repo1.updateKeyFontSize(KeyFontSizePreset.LARGE)
        assertEquals(KeyFontSizePreset.LARGE, repo1.keyFontSizeFlow.first())
        // Custom theme color reset must leave font size preference intact.
        repo1.resetToDefault()
        assertEquals(KeyFontSizePreset.LARGE, repo1.keyFontSizeFlow.first())
        job1.cancelAndJoin()

        val job2 = SupervisorJob()
        val ds2 = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + job2),
            produceFile = { prefsFile },
        )
        val repo2 = DataStoreCustomThemeRepository(ds2)
        assertEquals(KeyFontSizePreset.LARGE, repo2.keyFontSizeFlow.first())
        repo2.updateKeyFontSize(KeyFontSizePreset.SMALL)
        assertEquals(KeyFontSizePreset.SMALL, repo2.keyFontSizeFlow.first())
        job2.cancelAndJoin()

        assertEquals(0.85f, KeyFontSizePreset.SMALL.scale, 0.001f)
        assertEquals(1.00f, KeyFontSizePreset.NORMAL.scale, 0.001f)
        assertEquals(1.15f, KeyFontSizePreset.LARGE.scale, 0.001f)
        assertEquals(KeyFontSizePreset.NORMAL, KeyFontSizePreset.fromStored("BAD"))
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
}
