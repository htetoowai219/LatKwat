package me.htetoowai.latkwat.prefs

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import me.htetoowai.latkwat.core.KeyCodes
import me.htetoowai.latkwat.core.KeySpec
import me.htetoowai.latkwat.core.KeyType
import me.htetoowai.latkwat.core.SymbolKeymaps
import me.htetoowai.latkwat.ui.CustomBackgroundImageStore
import me.htetoowai.latkwat.ui.KeyboardView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CustomThemeSlotsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `CustomThemeSlotsCodec round-trips escaped strings, Unicode, colors, and backdrop and recovers from corrupt JSON`() {
        val slots = listOf(
            CustomThemeSlot(
                id = "slot-1",
                name = "Slate \"Pro\" \\ 1",
                colors = CustomThemeColors.Default.withColor(
                    CustomThemeColorSlot.ACTION_KEY_ACCENT,
                    0xFF22C55E.toInt(),
                ),
                backdrop = CustomThemeBackdropConfig(
                    imagePath = "/data/user/0/themes/custom_bg_1.jpg",
                    blurEnabled = true,
                    imageDimPercent = 40,
                    blurOpacityPercent = 70,
                ),
                spacebarText = "လက်ကွက် \"v0.6.1\"",
            ),
            CustomThemeSlot(
                id = "slot-2",
                name = "日本語 테마",
                spacebarText = "My Space",
            ),
        )

        val json = CustomThemeSlotsCodec.encode(slots)
        val decoded = CustomThemeSlotsCodec.decode(json)
        assertNotNull(decoded)
        assertEquals(slots, decoded)

        assertNull(CustomThemeSlotsCodec.decode(null))
        assertNull(CustomThemeSlotsCodec.decode(""))
        assertNull(CustomThemeSlotsCodec.decode("{bad json"))
        assertNull(CustomThemeSlotsCodec.decode("{\"slots\":[]}"))
    }

    @Test
    fun `DataStoreCustomThemeRepository migrates v060 single-slot keys into Slot 1 without data loss`() = runBlocking {
        val prefsFile = tempFolder.newFile("legacy_v060.preferences_pb").apply { delete() }
        val job = SupervisorJob()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + job),
            produceFile = { prefsFile },
        )

        dataStore.edit { prefs ->
            prefs[DataStoreCustomThemeRepository.KEY_BACKGROUND] = 0xFF101820.toInt()
            prefs[DataStoreCustomThemeRepository.KEY_ACCENT_COLOR] = 0xFFE11D48.toInt()
            prefs[DataStoreCustomThemeRepository.KEY_BG_IMAGE_PATH] = "/files/themes/custom_bg_legacy.jpg"
            prefs[DataStoreCustomThemeRepository.KEY_CUSTOM_BLUR_ENABLED] = true
            prefs[DataStoreCustomThemeRepository.KEY_BG_DIM_PERCENT] = 45
            prefs[DataStoreCustomThemeRepository.KEY_BLUR_OPACITY_PERCENT] = 65
        }

        val repo = DataStoreCustomThemeRepository(dataStore)
        val state = repo.customThemeSlotsFlow.first()
        assertEquals(1, state.slots.size)
        assertEquals(CustomThemeSlotsState.DEFAULT_SLOT_ID, state.activeSlotId)
        assertEquals(CustomThemeSlotsState.DEFAULT_SLOT_NAME, state.activeSlot.name)
        assertEquals(0xFF101820.toInt(), state.activeSlot.colors.background)
        assertEquals(0xFFE11D48.toInt(), state.activeSlot.colors.actionKeyAccent)
        assertEquals(0xFFE11D48.toInt(), state.activeSlot.colors.keyPressHighlight)
        assertEquals("/files/themes/custom_bg_legacy.jpg", state.activeSlot.backdrop.imagePath)
        assertTrue(state.activeSlot.backdrop.blurEnabled)
        assertEquals(45, state.activeSlot.backdrop.imageDimPercent)
        assertEquals(65, state.activeSlot.backdrop.blurOpacityPercent)
        assertEquals("", state.activeSlot.spacebarText)

        // First edit persists multi-slot JSON cleanly while preserving migrated fields.
        repo.updateSpacebarText("Legacy Upgraded")
        val afterEdit = repo.customThemeSlotsFlow.first()
        assertEquals("Legacy Upgraded", afterEdit.activeSlot.spacebarText)
        assertEquals(0xFF101820.toInt(), afterEdit.activeSlot.colors.background)
        assertEquals("/files/themes/custom_bg_legacy.jpg", afterEdit.activeSlot.backdrop.imagePath)
        assertNotNull(dataStore.data.first()[DataStoreCustomThemeRepository.KEY_CUSTOM_SLOTS_JSON])

        job.cancelAndJoin()
    }

    @Test
    fun `DataStoreCustomThemeRepository enforces 1 to 3 slot bounds, isolation, rename, reset, and delete`() = runBlocking {
        val prefsFile = tempFolder.newFile("multi_slot.preferences_pb").apply { delete() }
        val job = SupervisorJob()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + job),
            produceFile = { prefsFile },
        )
        val repo = DataStoreCustomThemeRepository(dataStore)

        // Cannot delete the sole slot.
        repo.deleteSlot(CustomThemeSlotsState.DEFAULT_SLOT_ID)
        assertEquals(1, repo.customThemeSlotsFlow.first().slots.size)

        // Customize Slot 1.
        repo.renameSlot("slot-1", "  Midnight\nSlate  ")
        repo.updateColor(CustomThemeColorSlot.BACKGROUND, 0xFF0F172A.toInt())
        repo.updateSpacebarText("Night Mode")

        // Create Slot 2 and Slot 3; 4th create is a no-op.
        repo.createSlot()
        repo.updateColor(CustomThemeColorSlot.BACKGROUND, 0xFF1E293B.toInt())
        repo.updateSpacebarText("Work Space")
        repo.createSlot()
        repo.updateSpacebarText("Third Slot")
        repo.createSlot() // 4th should be ignored

        val threeSlots = repo.customThemeSlotsFlow.first()
        assertEquals(3, threeSlots.slots.size)
        assertFalse(threeSlots.canAddSlot)
        assertTrue(threeSlots.canDeleteSlot)
        assertEquals("Midnight Slate", threeSlots.slots[0].name)
        assertEquals("Night Mode", threeSlots.slots[0].spacebarText)
        assertEquals("Work Space", threeSlots.slots[1].spacebarText)
        assertEquals("Third Slot", threeSlots.slots[2].spacebarText)

        // Blank rename falls back cleanly, and >24 chars clamps cleanly.
        repo.renameSlot("slot-2", "   ")
        assertEquals("Custom 2", repo.customThemeSlotsFlow.first().slots[1].name)
        repo.renameSlot("slot-2", "123456789012345678901234567890")
        assertEquals(24, repo.customThemeSlotsFlow.first().slots[1].name.length)

        // Resetting active slot (slot-3) preserves its name and leaves slot-1 & slot-2 intact.
        repo.renameSlot("slot-3", "Keep My Name")
        repo.updateColor(CustomThemeColorSlot.ACTION_KEY_ACCENT, 0xFFEF4444.toInt())
        repo.resetToDefault()
        val afterReset = repo.customThemeSlotsFlow.first()
        assertEquals("Keep My Name", afterReset.activeSlot.name)
        assertEquals(CustomThemeColors.Default, afterReset.activeSlot.colors)
        assertEquals("", afterReset.activeSlot.spacebarText)
        assertEquals(0xFF0F172A.toInt(), afterReset.slots[0].colors.background)
        assertEquals("Night Mode", afterReset.slots[0].spacebarText)

        // Deleting active slot-3 selects adjacent remaining slot-2.
        repo.deleteSlot("slot-3")
        val afterDelete = repo.customThemeSlotsFlow.first()
        assertEquals(2, afterDelete.slots.size)
        assertEquals("slot-2", afterDelete.activeSlotId)
        assertEquals("Work Space", repo.customSpacebarTextFlow.first())

        job.cancelAndJoin()
    }

    @Test
    fun `CustomBackgroundImageStore deleteOtherBackgroundFiles preserves all active slot images`() {
        val dir = tempFolder.newFolder("themes")
        val slot1Img = File(dir, "custom_bg_1001.jpg").apply { writeText("slot1") }
        val slot2Img = File(dir, "custom_bg_1002.jpg").apply { writeText("slot2") }
        val staleImg = File(dir, "custom_bg_0999.jpg").apply { writeText("stale") }
        val unrelated = File(dir, "notes.txt").apply { writeText("keep") }

        CustomBackgroundImageStore.deleteOtherBackgroundFiles(
            dir = dir,
            keepAbsolutePaths = setOf(slot1Img.absolutePath, slot2Img.absolutePath),
        )

        assertTrue(slot1Img.exists())
        assertTrue(slot2Img.exists())
        assertFalse(staleImg.exists())
        assertTrue(unrelated.exists())
    }

    @Test
    fun `KeyboardView resolveSpacebarDisplayLabel overrides brand spacebar and preserves Japanese 12-key flick`() {
        val brandSpace = KeySpec(
            code = KeyCodes.SPACE,
            label = SymbolKeymaps.SPACEBAR_BRAND_LABEL,
            keyType = KeyType.SPACE,
        )
        val flickBlank = KeySpec(
            code = KeyCodes.SPACE,
            label = "空白",
            keyType = KeyType.SPACE,
        )
        val flickConvert = KeySpec(
            code = KeyCodes.SPACE,
            label = "変換",
            keyType = KeyType.SPACE,
        )

        assertEquals("My Keyboard", KeyboardView.resolveSpacebarDisplayLabel(brandSpace, "My Keyboard"))
        assertEquals(
            SymbolKeymaps.SPACEBAR_BRAND_LABEL,
            KeyboardView.resolveSpacebarDisplayLabel(brandSpace, ""),
        )
        assertEquals(
            SymbolKeymaps.SPACEBAR_BRAND_LABEL,
            KeyboardView.resolveSpacebarDisplayLabel(brandSpace, "   "),
        )
        assertEquals("空白", KeyboardView.resolveSpacebarDisplayLabel(flickBlank, "My Keyboard"))
        assertEquals("変換", KeyboardView.resolveSpacebarDisplayLabel(flickConvert, "My Keyboard"))
    }

    @Test
    fun `truncation drops trailing lone high surrogate at 24-char boundary`() {
        val inputWithSurrogateAtBoundary = "a".repeat(23) + "\uD83D\uDE00"
        val sanitizedSpacebar = CustomThemeSlotsState.sanitizeSpacebarText(inputWithSurrogateAtBoundary)
        val sanitizedName = CustomThemeSlotsState.sanitizeSlotName(inputWithSurrogateAtBoundary)

        assertEquals("a".repeat(23), sanitizedSpacebar)
        assertEquals("a".repeat(23), sanitizedName)
        assertFalse(sanitizedSpacebar.last().isHighSurrogate())
    }
}
