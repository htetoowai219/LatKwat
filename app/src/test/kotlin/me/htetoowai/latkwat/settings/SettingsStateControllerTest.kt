package me.htetoowai.latkwat.settings

import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import me.htetoowai.latkwat.core.BurmeseTypingStyle
import me.htetoowai.latkwat.core.QuickSwitchPair
import me.htetoowai.latkwat.prefs.CustomThemeBackdropConfig
import me.htetoowai.latkwat.prefs.CustomThemeColorSlot
import me.htetoowai.latkwat.prefs.CustomThemeColors
import me.htetoowai.latkwat.prefs.CustomThemeRepository
import me.htetoowai.latkwat.prefs.CustomThemeSlot
import me.htetoowai.latkwat.prefs.CustomThemeSlotsState
import me.htetoowai.latkwat.prefs.HandwritingAutoShiftDelay
import me.htetoowai.latkwat.prefs.ImePreferences
import me.htetoowai.latkwat.prefs.KeyCornerRadius
import me.htetoowai.latkwat.prefs.KeyFontSize
import me.htetoowai.latkwat.prefs.KeySpacingPreset
import me.htetoowai.latkwat.prefs.KeyboardHeightPreset
import me.htetoowai.latkwat.prefs.SharedPreferencesImePreferences
import me.htetoowai.latkwat.prefs.SharedThemePayload
import me.htetoowai.latkwat.prefs.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsStateControllerTest {

    @Test
    fun `initial load reflects stored preferences and setters write through cleanly`() {
        val prefs = FakeImePreferences(
            burmeseTypingStyle = BurmeseTypingStyle.THIN_BONE_GYI,
            doubleTapEnabled = false,
            numberBarVisible = true,
            doubleSpacePeriodEnabled = false,
            hapticEnabled = false,
            soundEnabled = true,
            handwritingAutoShiftDelay = HandwritingAutoShiftDelay.SLOW,
            themeMode = ThemeMode.DARK,
            keyboardHeightPreset = KeyboardHeightPreset.TALL,
        )
        val controller = SettingsStateController(prefs)

        assertEquals(
            SettingsUiState(
                burmeseTypingStyle = BurmeseTypingStyle.THIN_BONE_GYI,
                doubleTapEnabled = false,
                numberBarVisible = true,
                doubleSpacePeriodEnabled = false,
                hapticEnabled = false,
                soundEnabled = true,
                handwritingAutoShiftDelay = HandwritingAutoShiftDelay.SLOW,
                themeMode = ThemeMode.DARK,
                keyboardHeightPreset = KeyboardHeightPreset.TALL,
            ),
            controller.currentState(),
        )

        controller.setBurmeseTypingStyle(BurmeseTypingStyle.UNICODE)
        controller.setDoubleTapEnabled(true)
        controller.setNumberBarVisible(false)
        controller.setDoubleSpacePeriodEnabled(true)
        controller.setHapticEnabled(true)
        controller.setSoundEnabled(false)
        controller.setHandwritingAutoShiftDelay(HandwritingAutoShiftDelay.OFF)
        controller.setThemeMode(ThemeMode.LIGHT)
        controller.setKeyboardHeightPreset(KeyboardHeightPreset.COMPACT)

        assertEquals(BurmeseTypingStyle.UNICODE, prefs.burmeseTypingStyle)
        assertTrue(prefs.doubleTapEnabled)
        assertFalse(prefs.numberBarVisible)
        assertTrue(prefs.doubleSpacePeriodEnabled)
        assertTrue(prefs.hapticEnabled)
        assertFalse(prefs.soundEnabled)
        assertEquals(HandwritingAutoShiftDelay.OFF, prefs.handwritingAutoShiftDelay)
        assertEquals(ThemeMode.LIGHT, prefs.themeMode)
        assertEquals(KeyboardHeightPreset.COMPACT, prefs.keyboardHeightPreset)

        assertEquals(
            SettingsUiState(
                burmeseTypingStyle = BurmeseTypingStyle.UNICODE,
                doubleTapEnabled = true,
                numberBarVisible = false,
                doubleSpacePeriodEnabled = true,
                hapticEnabled = true,
                soundEnabled = false,
                handwritingAutoShiftDelay = HandwritingAutoShiftDelay.OFF,
                themeMode = ThemeMode.LIGHT,
                keyboardHeightPreset = KeyboardHeightPreset.COMPACT,
            ),
            controller.uiState,
        )
        controller.dispose()
    }

    @Test
    fun `external preference mutations sync bidirectionally until dispose`() {
        val prefs = FakeImePreferences()
        val controller = SettingsStateController(prefs)

        assertFalse(controller.uiState.numberBarVisible)
        assertEquals(KeyboardHeightPreset.NORMAL, controller.uiState.keyboardHeightPreset)
        // Simulate Row 0 Col 4 number bar toggle originating from LatKwatImeService.
        prefs.numberBarVisible = true
        assertTrue(controller.uiState.numberBarVisible)

        prefs.keyboardHeightPreset = KeyboardHeightPreset.TALL
        assertEquals(KeyboardHeightPreset.TALL, controller.uiState.keyboardHeightPreset)

        controller.dispose()
        assertEquals(0, prefs.listenerCount)

        prefs.numberBarVisible = false
        assertTrue(controller.uiState.numberBarVisible)
    }

    @Test
    fun `ignores activeEngineId changes without re-reading settings snapshot`() {
        val prefs = FakeImePreferences()
        val controller = SettingsStateController(prefs)
        val initialReads = prefs.snapshotReadCount

        prefs.activeEngineId = "my"

        assertEquals(initialReads, prefs.snapshotReadCount)
        controller.dispose()
    }

    @Test
    fun `resolveDarkTheme honors system dark mode, frosted variants, custom chrome fallback, and explicit overrides`() {
        assertFalse(resolveDarkTheme(ThemeMode.SYSTEM, isSystemDark = false))
        assertTrue(resolveDarkTheme(ThemeMode.SYSTEM, isSystemDark = true))
        assertFalse(resolveDarkTheme(ThemeMode.CUSTOM, isSystemDark = false))
        assertTrue(resolveDarkTheme(ThemeMode.CUSTOM, isSystemDark = true))
        assertTrue(resolveDarkTheme(ThemeMode.DARK, isSystemDark = false))
        assertFalse(resolveDarkTheme(ThemeMode.LIGHT, isSystemDark = true))
        assertTrue(resolveDarkTheme(ThemeMode.FROSTED_DARK, isSystemDark = false))
        assertFalse(resolveDarkTheme(ThemeMode.FROSTED_LIGHT, isSystemDark = true))
    }

    @Test
    fun `frosted themes gate cleanly below API 31 and track blur plus bottom padding on API 31+`() {
        val prefs30Dark = FakeImePreferences(themeMode = ThemeMode.FROSTED_DARK)
        val controller30 = SettingsStateController(prefs30Dark, sdkInt = 30, blurEnabledProvider = { false })
        assertFalse(controller30.uiState.frostedSupported)
        assertEquals(ThemeMode.DARK, controller30.uiState.themeMode)
        controller30.setThemeMode(ThemeMode.FROSTED_LIGHT)
        assertEquals(ThemeMode.LIGHT, controller30.uiState.themeMode)
        controller30.dispose()

        val prefs31 = FakeImePreferences(themeMode = ThemeMode.SYSTEM)
        val controller31 = SettingsStateController(prefs31, sdkInt = 31, blurEnabledProvider = { true })
        assertTrue(controller31.uiState.frostedSupported)
        assertTrue(controller31.uiState.isCrossWindowBlurEnabled)
        controller31.setThemeMode(ThemeMode.FROSTED_DARK)
        assertEquals(ThemeMode.FROSTED_DARK, controller31.uiState.themeMode)

        controller31.setCrossWindowBlurEnabled(false)
        assertFalse(controller31.uiState.isCrossWindowBlurEnabled)

        controller31.setKeyboardBottomPaddingDp(18)
        assertEquals(20, controller31.uiState.keyboardBottomPaddingDp)
        assertEquals(20, prefs31.keyboardBottomPaddingDp)
        controller31.setKeyboardBottomPaddingDp(72)
        assertEquals(48, controller31.uiState.keyboardBottomPaddingDp)
        controller31.setKeyboardBottomPaddingDp(-4)
        assertEquals(0, controller31.uiState.keyboardBottomPaddingDp)
        controller31.dispose()
    }

    @Test
    fun `custom theme colors sync with repository updates and reset`() {
        val prefs = FakeImePreferences(themeMode = ThemeMode.CUSTOM)
        val repo = FakeCustomThemeRepository()
        val controller = SettingsStateController(
            preferences = prefs,
            customThemeRepository = repo,
            coroutineScope = CoroutineScope(UnconfinedTestDispatcher()),
        )

        assertEquals(CustomThemeColors.Default, controller.uiState.customThemeColors)

        controller.updateCustomColor(CustomThemeColorSlot.ACTION_KEY_ACCENT, 0xFF10B981.toInt())
        assertEquals(0xFF10B981.toInt(), controller.uiState.customThemeColors.actionKeyAccent)
        assertEquals(0xFF10B981.toInt(), repo.current().actionKeyAccent)

        controller.resetCustomTheme()
        assertEquals(CustomThemeColors.Default, controller.uiState.customThemeColors)
        assertEquals(CustomThemeColors.Default, repo.current())

        controller.setKeyFontSizePercent(120)
        assertEquals(120, controller.uiState.keyFontSizePercent)
        assertEquals(120, repo.currentFontSizePercent())
        controller.setKeyFontSizePercent(90)
        assertEquals(90, controller.uiState.keyFontSizePercent)
        assertTrue(controller.uiState.showKeyBorders)
        controller.setShowKeyBorders(false)
        assertFalse(controller.uiState.showKeyBorders)
        assertFalse(repo.currentShowKeyBorders())
        // Updating an unrelated preference preserves keyFontSizePercent, showKeyBorders, and CustomThemeColors.
        controller.setNumberBarVisible(true)
        assertEquals(90, controller.uiState.keyFontSizePercent)
        assertFalse(controller.uiState.showKeyBorders)
        assertEquals(
            listOf(SettingsTab.LANGUAGES, SettingsTab.THEMES, SettingsTab.SETTINGS),
            SettingsTab.entries,
        )
        controller.dispose()
    }

    @Test
    fun `resetLayoutAndSizing restores sizing defaults and frosted opacity while preserving key borders and theme`() = runBlocking {
        val prefs = FakeImePreferences(
            themeMode = ThemeMode.FROSTED_DARK,
            keyboardHeightPreset = KeyboardHeightPreset.TALL,
            keyboardBottomPaddingDp = 24,
            frostedOpacityPercent = 50,
        )
        val repo = FakeCustomThemeRepository()
        val controller = SettingsStateController(
            preferences = prefs,
            customThemeRepository = repo,
            coroutineScope = CoroutineScope(UnconfinedTestDispatcher()),
            sdkInt = 34,
        )
        controller.setKeyFontSizePercent(130)
        controller.setShowKeyBorders(false)
        controller.setAutoCapitalizeEnabled(false)

        assertEquals(KeyboardHeightPreset.TALL, controller.uiState.keyboardHeightPreset)
        assertEquals(130, controller.uiState.keyFontSizePercent)
        assertEquals(24, controller.uiState.keyboardBottomPaddingDp)
        assertEquals(50, controller.uiState.frostedOpacityPercent)
        assertFalse(controller.uiState.autoCapitalizeEnabled)

        controller.resetLayoutAndSizing()

        assertEquals(KeyboardHeightPreset.NORMAL, controller.uiState.keyboardHeightPreset)
        assertEquals(100, controller.uiState.keyFontSizePercent)
        assertEquals(100, repo.currentFontSizePercent())
        assertEquals(0, controller.uiState.keyboardBottomPaddingDp)
        assertEquals(70, controller.uiState.frostedOpacityPercent)
        assertFalse(controller.uiState.showKeyBorders)
        assertEquals(ThemeMode.FROSTED_DARK, controller.uiState.themeMode)
        controller.dispose()
    }

    @Test
    fun `custom theme IOException does not crash and in-flight write completes across dispose`() = runBlocking {
        val prefs = FakeImePreferences(themeMode = ThemeMode.CUSTOM)
        val failingRepo = FakeCustomThemeRepository().apply {
            throwOnWrite = true
        }
        val failingController = SettingsStateController(
            preferences = prefs,
            customThemeRepository = failingRepo,
            coroutineScope = CoroutineScope(UnconfinedTestDispatcher()),
        )
        // Must swallow IOException gracefully while preserving in-memory UI state.
        failingController.updateCustomColor(CustomThemeColorSlot.BACKGROUND, 0xFF112233.toInt())
        assertEquals(0xFF112233.toInt(), failingController.uiState.customThemeColors.background)
        failingController.resetCustomTheme()
        assertEquals(CustomThemeColors.Default, failingController.uiState.customThemeColors)
        failingController.dispose()

        val writeStarted = CompletableDeferred<Unit>()
        val allowWriteFinish = CompletableDeferred<Unit>()
        val suspendedRepo = FakeCustomThemeRepository().apply {
            onWriteSuspend = {
                writeStarted.complete(Unit)
                allowWriteFinish.await()
            }
        }
        val cancellingScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val cancellingController = SettingsStateController(
            preferences = prefs,
            customThemeRepository = suspendedRepo,
            coroutineScope = cancellingScope,
        )
        cancellingController.updateCustomColor(CustomThemeColorSlot.KEY_COLOR, 0xFF223344.toInt())
        writeStarted.await()
        // Cancelling the Activity/controller scope mid-write must not cancel the DataStore commit.
        cancellingScope.cancel()
        cancellingController.dispose()
        allowWriteFinish.complete(Unit)

        assertEquals(0xFF223344.toInt(), suspendedRepo.awaitLastWritten().keyColor)
    }

    @Test
    fun `japaneseEnabled defaults to false and setJapaneseEnabled syncs enabledLanguages and quickSwitchPair`() {
        val prefs = FakeImePreferences()
        val controller = SettingsStateController(prefs)

        assertFalse(controller.currentState().japaneseEnabled)
        assertEquals(listOf("en", "my"), controller.currentState().enabledLanguages.map { it.engineId })

        controller.setJapaneseEnabled(true)
        assertTrue(prefs.japaneseEnabled)
        assertTrue(controller.currentState().japaneseEnabled)
        assertEquals(listOf("en", "my", "ja"), controller.currentState().enabledLanguages.map { it.engineId })
        assertEquals("日本語", controller.currentState().enabledLanguages.last().shortLabel)

        controller.setQuickSwitchPair("en", "ja")
        assertEquals(QuickSwitchPair("en", "ja"), controller.currentState().quickSwitchPair)

        controller.setJapaneseEnabled(false)
        assertFalse(prefs.japaneseEnabled)
        assertFalse(controller.currentState().japaneseEnabled)
        assertEquals(listOf("en", "my"), controller.currentState().enabledLanguages.map { it.engineId })
        assertEquals(QuickSwitchPair("en", "my"), controller.currentState().quickSwitchPair)

        prefs.japaneseEnabled = true
        assertEquals(listOf("en", "my", "ja"), controller.currentState().enabledLanguages.map { it.engineId })
        controller.dispose()
    }

    @Test
    fun `disabling then re-enabling Japanese restores persisted en-ja quick-switch pair`() {
        val prefs = FakeImePreferences(japaneseEnabled = true)
        val repo = FakeCustomThemeRepository()
        val controller = SettingsStateController(
            preferences = prefs,
            customThemeRepository = repo,
            coroutineScope = CoroutineScope(UnconfinedTestDispatcher()),
        )

        controller.setQuickSwitchPair("en", "ja")
        assertEquals(QuickSwitchPair("en", "ja"), controller.currentState().quickSwitchPair)
        assertEquals(QuickSwitchPair("en", "ja"), repo.currentQuickSwitchPair())

        controller.setJapaneseEnabled(false)
        assertEquals(QuickSwitchPair("en", "my"), controller.currentState().quickSwitchPair)
        assertEquals(QuickSwitchPair("en", "ja"), repo.currentQuickSwitchPair())

        controller.setJapaneseEnabled(true)
        assertEquals(QuickSwitchPair("en", "ja"), controller.currentState().quickSwitchPair)
        controller.dispose()
    }

    @Test
    fun `japaneseLayoutId defaults to romaji_qwerty and syncs bidirectionally with preferences`() {
        val prefs = FakeImePreferences(japaneseEnabled = true)
        val controller = SettingsStateController(preferences = prefs)

        assertEquals(ImePreferences.DEFAULT_JAPANESE_LAYOUT_ID, controller.currentState().japaneseLayoutId)

        controller.setJapaneseLayoutId(ImePreferences.FLICK_JAPANESE_LAYOUT_ID)
        assertEquals(ImePreferences.FLICK_JAPANESE_LAYOUT_ID, prefs.japaneseLayoutId)
        assertEquals(ImePreferences.FLICK_JAPANESE_LAYOUT_ID, controller.currentState().japaneseLayoutId)

        // Unknown values safely normalize back to default romaji_qwerty
        controller.setJapaneseLayoutId("invalid_layout")
        assertEquals(ImePreferences.DEFAULT_JAPANESE_LAYOUT_ID, prefs.japaneseLayoutId)
        assertEquals(ImePreferences.DEFAULT_JAPANESE_LAYOUT_ID, controller.currentState().japaneseLayoutId)

        // Simulated Row 0 SWITCH_LAYOUT updating prefs externally updates UI state immediately
        prefs.japaneseLayoutId = ImePreferences.FLICK_JAPANESE_LAYOUT_ID
        assertEquals(ImePreferences.FLICK_JAPANESE_LAYOUT_ID, controller.currentState().japaneseLayoutId)
        controller.dispose()
    }

    @Test
    fun `clipboardHistoryEnabled defaults to true and invokes callback when toggled`() {
        val prefs = FakeImePreferences()
        val callbacks = mutableListOf<Boolean>()
        val controller = SettingsStateController(
            preferences = prefs,
            onClipboardHistoryChanged = { callbacks += it },
        )

        assertTrue(controller.currentState().clipboardHistoryEnabled)
        controller.setClipboardHistoryEnabled(false)
        assertFalse(prefs.clipboardHistoryEnabled)
        assertFalse(controller.currentState().clipboardHistoryEnabled)
        assertEquals(listOf(false), callbacks)

        controller.setClipboardHistoryEnabled(true)
        assertTrue(prefs.clipboardHistoryEnabled)
        assertTrue(controller.currentState().clipboardHistoryEnabled)
        assertEquals(listOf(false, true), callbacks)
        controller.dispose()
    }

    @Test
    fun `SettingsStateController updates backdrop, key border, corner radius, key depth, spacing, and imports theme cleanly`() {
        val prefs = FakeImePreferences()
        val repo = FakeCustomThemeRepository()
        val controllerScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher())
        val controller = SettingsStateController(
            preferences = prefs,
            customThemeRepository = repo,
            coroutineScope = controllerScope,
        )

        controller.updateCustomColor(CustomThemeColorSlot.KEY_BORDER, 0xFF22AA88.toInt())
        assertEquals(0xFF22AA88.toInt(), controller.uiState.customThemeColors.keyBorder)
        assertEquals(0xFF22AA88.toInt(), repo.current().keyBorder)

        controller.setKeySpacingPreset(KeySpacingPreset.SPACIOUS)
        assertEquals(KeySpacingPreset.SPACIOUS, controller.uiState.keySpacingPreset)
        assertEquals(KeySpacingPreset.SPACIOUS, repo.currentKeySpacingPreset())

        controller.setKeyCornerRadiusDp(11)
        assertEquals(11, controller.uiState.keyCornerRadiusDp)
        assertEquals(11, repo.currentCornerRadiusDp())

        controller.setKeyDepthEnabled(true)
        assertTrue(controller.uiState.keyDepthEnabled)
        assertTrue(repo.currentKeyDepthEnabled())

        controller.setCustomBackdropImagePath("/data/user/0/app/files/themes/custom_bg_1.jpg")
        controller.setCustomBlurEnabled(true)
        controller.setCustomImageDimPercent(55)
        assertTrue(controller.uiState.customBackdropConfig.hasImage)
        assertTrue(controller.uiState.customBackdropConfig.blurEnabled)
        assertEquals(55, controller.uiState.customBackdropConfig.imageDimPercent)

        controller.resetLayoutAndSizing()
        assertEquals(KeySpacingPreset.NORMAL, controller.uiState.keySpacingPreset)
        assertEquals(KeySpacingPreset.NORMAL, repo.currentKeySpacingPreset())
        assertEquals(KeyCornerRadius.DEFAULT_DP, controller.uiState.keyCornerRadiusDp)
        assertEquals(KeyCornerRadius.DEFAULT_DP, repo.currentCornerRadiusDp())

        val importedPayload = SharedThemePayload(
            colors = CustomThemeColors(
                background = 0xFF0B1120.toInt(),
                candidateStripBackground = 0xFF172554.toInt(),
                actionKeyAccent = 0xFF38BDF8.toInt(),
                keyPressHighlight = 0xFF0EA5E9.toInt(),
            ),
            keyCornerRadiusDp = 9,
            keySpacing = KeySpacingPreset.TIGHT,
            keyDepthEnabled = true,
            showKeyBorders = false,
            blurEnabled = false,
            imageDimPercent = 20,
            blurOpacityPercent = 70,
        )
        controller.importSharedTheme(importedPayload)
        assertEquals(ThemeMode.CUSTOM, controller.uiState.themeMode)
        assertEquals(ThemeMode.CUSTOM, prefs.themeMode)
        assertEquals(importedPayload.colors, controller.uiState.customThemeColors)
        assertEquals(9, controller.uiState.keyCornerRadiusDp)
        assertEquals(KeySpacingPreset.TIGHT, controller.uiState.keySpacingPreset)
        assertFalse(controller.uiState.showKeyBorders)
        assertEquals(
            importedPayload.copy(name = CustomThemeSlotsState.DEFAULT_SLOT_NAME),
            controller.exportSharedThemePayload(),
        )

        controller.resetCustomTheme()
        assertEquals(CustomThemeColors.Default, controller.uiState.customThemeColors)
        assertEquals(CustomThemeBackdropConfig.Default, controller.uiState.customBackdropConfig)

        controller.dispose()
        controllerScope.cancel()
    }

    @Test
    fun `importCustomBackgroundImage persists before cleanup, survives scope cancel, and rolls back on write error`() = runBlocking {
        val prefs = FakeImePreferences(themeMode = ThemeMode.CUSTOM)
        val events = mutableListOf<String>()
        val importStarted = CompletableDeferred<Unit>()
        val allowImportFinish = CompletableDeferred<Unit>()
        val repo = FakeCustomThemeRepository().apply {
            onWriteSuspend = { events += "persist_write" }
        }
        val testScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher())
        val controller = SettingsStateController(
            preferences = prefs,
            customThemeRepository = repo,
            coroutineScope = testScope,
        )
        // Customize background, key color, and high dim before importing an image.
        controller.updateCustomColor(CustomThemeColorSlot.BACKGROUND, 0xFFEF4444.toInt())
        controller.updateCustomColor(CustomThemeColorSlot.KEY_COLOR, 0xFF38BDF8.toInt())
        controller.updateCustomColor(CustomThemeColorSlot.ACTION_KEY_ACCENT, 0xFF10B981.toInt())
        controller.setCustomImageDimPercent(65)
        events.clear()

        var failedCount = 0
        var succeededCount = 0
        controller.importCustomBackgroundImage(
            importTask = {
                importStarted.complete(Unit)
                runBlocking { allowImportFinish.await() }
                events += "import"
                "/files/themes/custom_bg_2.jpg"
            },
            cleanupOtherImages = { keepPaths ->
                events += "cleanup:${keepPaths.sorted().joinToString(",")}"
            },
            deleteImageFile = { path ->
                events += "delete_orphan:$path"
            },
            ioDispatcher = Dispatchers.IO,
            onSucceeded = { succeededCount++ },
            onFailed = { failedCount++ },
        )
        importStarted.await()
        // Cancelling composition/controller scope mid-import must not prevent persistence + cleanup.
        testScope.cancel()
        controller.dispose()
        allowImportFinish.complete(Unit)

        // Wait briefly for IO transaction completion inside NonCancellable.
        val deadline = System.currentTimeMillis() + 3_000L
        while (!events.contains("cleanup:/files/themes/custom_bg_2.jpg") && System.currentTimeMillis() < deadline) {
            kotlinx.coroutines.delay(10)
        }
        assertEquals(0, failedCount)
        assertEquals(1, succeededCount)
        assertEquals(
            listOf("import", "persist_write", "cleanup:/files/themes/custom_bg_2.jpg"),
            events,
        )
        assertEquals("/files/themes/custom_bg_2.jpg", repo.currentBackdropConfig().imagePath)
        assertEquals(
            CustomThemeBackdropConfig.DEFAULT_IMAGE_DIM_PERCENT,
            repo.currentBackdropConfig().imageDimPercent,
        )
        assertEquals(CustomThemeColors.DEFAULT_BACKGROUND, repo.current().background)
        assertEquals(CustomThemeColors.DEFAULT_KEY_COLOR, repo.current().keyColor)
        assertEquals(0xFF10B981.toInt(), repo.current().actionKeyAccent)

        // Failure on import or DataStore write must never wipe existing files and must clean up new orphan.
        val failingEvents = mutableListOf<String>()
        val failingRepo = FakeCustomThemeRepository().apply { throwOnWrite = true }
        val failController = SettingsStateController(
            preferences = prefs,
            customThemeRepository = failingRepo,
            coroutineScope = CoroutineScope(UnconfinedTestDispatcher()),
        )
        failController.setCustomBackdropImagePath("/files/themes/custom_bg_keep.jpg")
        var writeFailed = false
        failController.importCustomBackgroundImage(
            importTask = { "/files/themes/custom_bg_bad_write.jpg" },
            cleanupOtherImages = { failingEvents += "cleanup:$it" },
            deleteImageFile = { failingEvents += "delete_orphan:$it" },
            ioDispatcher = UnconfinedTestDispatcher(),
            onFailed = { writeFailed = true },
        )
        assertTrue(writeFailed)
        assertEquals(listOf("delete_orphan:/files/themes/custom_bg_bad_write.jpg"), failingEvents)

        var exceptionFailed = false
        failController.importCustomBackgroundImage(
            importTask = { error("provider permission revoked") },
            cleanupOtherImages = { failingEvents += "unexpected_cleanup" },
            deleteImageFile = { failingEvents += "unexpected_delete" },
            ioDispatcher = UnconfinedTestDispatcher(),
            onFailed = { exceptionFailed = true },
        )
        assertTrue(exceptionFailed)
        assertEquals(listOf("delete_orphan:/files/themes/custom_bg_bad_write.jpg"), failingEvents)
        failController.dispose()
    }

    @Test
    fun `clearCustomBackgroundImage and resetCustomTheme delete files only after persistence succeeds`() {
        val prefs = FakeImePreferences(themeMode = ThemeMode.CUSTOM)
        val events = mutableListOf<String>()
        val repo = FakeCustomThemeRepository().apply {
            onWriteSuspend = { events += "repo_write" }
        }
        val controller = SettingsStateController(
            preferences = prefs,
            customThemeRepository = repo,
            coroutineScope = CoroutineScope(UnconfinedTestDispatcher()),
        )

        controller.setCustomBackdropImagePath("/files/themes/custom_bg_old.jpg")
        events.clear()

        controller.clearCustomBackgroundImage(
            deleteImageFile = { path -> events += "delete:$path" },
            ioDispatcher = UnconfinedTestDispatcher(),
        )
        assertEquals(listOf("repo_write", "delete:/files/themes/custom_bg_old.jpg"), events)
        assertEquals(null, repo.currentBackdropConfig().imagePath)

        events.clear()
        controller.setCustomBackdropImagePath("/files/themes/custom_bg_reset.jpg")
        events.clear()
        controller.resetCustomTheme(
            deleteImageFile = { path -> events += "delete:$path" },
            ioDispatcher = UnconfinedTestDispatcher(),
        )
        assertEquals(listOf("repo_write", "delete:/files/themes/custom_bg_reset.jpg"), events)

        // When persistence fails, disk files must not be deleted and DataStore keeps the previous path.
        controller.setCustomBackdropImagePath("/files/themes/custom_bg_keep.jpg")
        events.clear()
        repo.throwOnWrite = true
        controller.clearCustomBackgroundImage(
            deleteImageFile = { path -> events += "delete:$path" },
            ioDispatcher = UnconfinedTestDispatcher(),
        )
        controller.resetCustomTheme(
            deleteImageFile = { path -> events += "delete:$path" },
            ioDispatcher = UnconfinedTestDispatcher(),
        )
        assertEquals(listOf("repo_write", "repo_write"), events)
        assertEquals("/files/themes/custom_bg_keep.jpg", repo.currentBackdropConfig().imagePath)
        controller.dispose()
    }

    @Test
    fun `multi-slot CRUD, spacebar text, active-slot import, and multi-slot image cleanup isolate slots`() {
        val prefs = FakeImePreferences(themeMode = ThemeMode.CUSTOM)
        val repo = FakeCustomThemeRepository()
        val controller = SettingsStateController(
            preferences = prefs,
            customThemeRepository = repo,
            coroutineScope = CoroutineScope(UnconfinedTestDispatcher()),
        )

        // Slot 1 setup with image and spacebar text.
        controller.renameCustomThemeSlot("slot-1", "Ocean")
        controller.setCustomSpacebarText("Ocean Keys")
        controller.setCustomBackdropImagePath("/files/themes/custom_bg_slot1.jpg")

        // Create Slot 2 and import a separate image; Slot 1's image must be preserved in keepPaths.
        controller.createCustomThemeSlot()
        assertEquals(2, controller.uiState.customThemeSlots.slots.size)
        assertEquals("slot-2", controller.uiState.customThemeSlots.activeSlotId)
        assertEquals("", controller.uiState.customSpacebarText)

        var lastKeepPaths: Set<String> = emptySet()
        controller.importCustomBackgroundImage(
            importTask = { "/files/themes/custom_bg_slot2.jpg" },
            cleanupOtherImages = { keepPaths -> lastKeepPaths = keepPaths },
            deleteImageFile = {},
            ioDispatcher = UnconfinedTestDispatcher(),
        )
        assertEquals(
            setOf("/files/themes/custom_bg_slot1.jpg", "/files/themes/custom_bg_slot2.jpg"),
            lastKeepPaths,
        )

        // Import shared theme overwrites only active Slot 2, leaving Slot 1 intact.
        val imported = SharedThemePayload(
            colors = CustomThemeColors.Default.withColor(
                CustomThemeColorSlot.ACTION_KEY_ACCENT,
                0xFF22C55E.toInt(),
            ),
            name = "Emerald",
            spacebarText = "Emerald Bar",
        )
        controller.importSharedTheme(imported)
        assertEquals("Emerald", controller.uiState.customThemeSlots.activeSlot.name)
        assertEquals("Emerald Bar", controller.uiState.customSpacebarText)
        val exported = controller.exportSharedThemePayload()
        assertEquals("Emerald", exported.name)
        assertEquals("Emerald Bar", exported.spacebarText)

        // Delete Slot 2 -> switches back to Slot 1 and deletes only Slot 2's image.
        val deletedPaths = mutableListOf<String?>()
        controller.deleteCustomThemeSlot(
            slotId = "slot-2",
            deleteImageFile = { deletedPaths += it },
            ioDispatcher = UnconfinedTestDispatcher(),
        )
        assertEquals(listOf("/files/themes/custom_bg_slot2.jpg"), deletedPaths)
        assertEquals(1, controller.uiState.customThemeSlots.slots.size)
        assertEquals("Ocean", controller.uiState.customThemeSlots.activeSlot.name)
        assertEquals("Ocean Keys", controller.uiState.customSpacebarText)
        assertEquals("/files/themes/custom_bg_slot1.jpg", controller.uiState.customBackdropConfig.imagePath)

        controller.dispose()
    }

    @Test
    fun `clearCustomBackgroundImage and resetCustomTheme target captured slot even if user switches slots immediately`() = runBlocking {
        val prefs = FakeImePreferences(themeMode = ThemeMode.CUSTOM)
        val repo = FakeCustomThemeRepository()
        val controller = SettingsStateController(
            preferences = prefs,
            customThemeRepository = repo,
            coroutineScope = CoroutineScope(UnconfinedTestDispatcher()),
        )

        controller.setCustomBackdropImagePath("/files/themes/slot1.jpg")
        controller.setCustomSpacebarText("Slot One")
        controller.createCustomThemeSlot()
        val slot2Id = controller.uiState.customThemeSlots.activeSlotId
        controller.setCustomBackdropImagePath("/files/themes/slot2.jpg")
        controller.setCustomSpacebarText("Slot Two")

        // Switch back to Slot 1 and pause repo writes so selectCustomThemeSlot(slot2Id) can race ahead.
        val slot1Id = controller.uiState.customThemeSlots.slots.first().id
        controller.selectCustomThemeSlot(slot1Id)

        val clearGate = CompletableDeferred<Unit>()
        var blockNextWrite = true
        repo.onWriteSuspend = {
            if (blockNextWrite) {
                blockNextWrite = false
                clearGate.await()
            }
        }

        val deletedPaths = mutableListOf<String?>()
        controller.clearCustomBackgroundImage(
            deleteImageFile = { deletedPaths += it },
            ioDispatcher = UnconfinedTestDispatcher(),
        )
        // Immediately switch to Slot 2 before Slot 1's clear finishes persisting.
        controller.selectCustomThemeSlot(slot2Id)
        clearGate.complete(Unit)

        val slotsAfterClear = repo.currentSlots()
        assertEquals(slot2Id, slotsAfterClear.activeSlotId)
        assertEquals(null, slotsAfterClear.slots.first { it.id == slot1Id }.backdrop.imagePath)
        assertEquals("/files/themes/slot2.jpg", slotsAfterClear.slots.first { it.id == slot2Id }.backdrop.imagePath)
        assertEquals(listOf("/files/themes/slot1.jpg"), deletedPaths)

        // Repeat the same race for resetCustomTheme on Slot 1 while switching to Slot 2.
        controller.selectCustomThemeSlot(slot1Id)
        val resetGate = CompletableDeferred<Unit>()
        blockNextWrite = true
        repo.onWriteSuspend = {
            if (blockNextWrite) {
                blockNextWrite = false
                resetGate.await()
            }
        }
        controller.resetCustomTheme(ioDispatcher = UnconfinedTestDispatcher())
        controller.selectCustomThemeSlot(slot2Id)
        resetGate.complete(Unit)

        val slotsAfterReset = repo.currentSlots()
        assertEquals("", slotsAfterReset.slots.first { it.id == slot1Id }.spacebarText)
        assertEquals("Slot Two", slotsAfterReset.slots.first { it.id == slot2Id }.spacebarText)
        assertEquals("/files/themes/slot2.jpg", slotsAfterReset.slots.first { it.id == slot2Id }.backdrop.imagePath)

        controller.dispose()
    }

    @Test
    fun `koreanEnabled defaults to false and toggling updates enabledLanguages and quickSwitchPair`() {
        val prefs = FakeImePreferences()
        val controller = SettingsStateController(prefs)

        assertFalse(controller.uiState.koreanEnabled)
        assertEquals(listOf("en", "my"), controller.uiState.enabledLanguages.map { it.engineId })

        controller.setKoreanEnabled(true)
        assertTrue(prefs.koreanEnabled)
        assertTrue(controller.uiState.koreanEnabled)
        assertEquals(listOf("en", "my", "ko"), controller.uiState.enabledLanguages.map { it.engineId })

        controller.setQuickSwitchPair("en", "ko")
        assertEquals(QuickSwitchPair("en", "ko"), controller.uiState.quickSwitchPair)

        controller.setKoreanEnabled(false)
        assertFalse(controller.uiState.koreanEnabled)
        assertEquals(listOf("en", "my"), controller.uiState.enabledLanguages.map { it.engineId })
        assertEquals(QuickSwitchPair("en", "my"), controller.uiState.quickSwitchPair)
        controller.dispose()
    }

    private class FakeCustomThemeRepository : CustomThemeRepository {
        private val slotsFlow = MutableStateFlow(CustomThemeSlotsState.Default)
        private val fontSizeFlow = MutableStateFlow(KeyFontSize.DEFAULT_PERCENT)
        private val spacingFlow = MutableStateFlow(KeySpacingPreset.NORMAL)
        private val cornerRadiusFlow = MutableStateFlow(KeyCornerRadius.DEFAULT_DP)
        private val depthFlow = MutableStateFlow(false)
        private val keyBordersFlow = MutableStateFlow(true)
        private val switchPairFlow = MutableStateFlow(QuickSwitchPair())
        private var writeComplete = CompletableDeferred<CustomThemeColors>()
        var throwOnWrite: Boolean = false
        var onWriteSuspend: (suspend () -> Unit)? = null
        override val customThemeSlotsFlow: Flow<CustomThemeSlotsState> = slotsFlow
        override val customColorsFlow: Flow<CustomThemeColors> = slotsFlow.map { it.activeSlot.colors }
        override val customBackdropConfigFlow: Flow<CustomThemeBackdropConfig> =
            slotsFlow.map { it.activeSlot.backdrop }
        override val customSpacebarTextFlow: Flow<String> = slotsFlow.map { it.activeSlot.spacebarText }
        override val keyFontSizePercentFlow: Flow<Int> = fontSizeFlow
        override val keySpacingPresetFlow: Flow<KeySpacingPreset> = spacingFlow
        override val keyCornerRadiusDpFlow: Flow<Int> = cornerRadiusFlow
        override val keyDepthEnabledFlow: Flow<Boolean> = depthFlow
        override val showKeyBordersFlow: Flow<Boolean> = keyBordersFlow
        override val quickSwitchPairFlow: Flow<QuickSwitchPair> = switchPairFlow

        fun current(): CustomThemeColors = slotsFlow.value.activeSlot.colors

        fun currentSlots(): CustomThemeSlotsState = slotsFlow.value

        fun currentBackdropConfig(): CustomThemeBackdropConfig = slotsFlow.value.activeSlot.backdrop

        fun currentKeySpacingPreset(): KeySpacingPreset = spacingFlow.value

        fun currentCornerRadiusDp(): Int = cornerRadiusFlow.value

        fun currentKeyDepthEnabled(): Boolean = depthFlow.value

        fun currentFontSizePercent(): Int = fontSizeFlow.value

        fun currentShowKeyBorders(): Boolean = keyBordersFlow.value

        fun currentQuickSwitchPair(): QuickSwitchPair = switchPairFlow.value

        suspend fun awaitLastWritten(): CustomThemeColors = writeComplete.await()

        private fun mutateActiveSlot(transform: (CustomThemeSlot) -> CustomThemeSlot) {
            mutateSlot(slotId = null, transform = transform)
        }

        private fun mutateSlot(slotId: String?, transform: (CustomThemeSlot) -> CustomThemeSlot) {
            val state = slotsFlow.value
            val targetId = slotId ?: state.activeSlot.id
            if (state.slots.none { it.id == targetId }) return
            val updated = state.slots.map { if (it.id == targetId) transform(it) else it }
            slotsFlow.value = state.copy(slots = updated)
        }

        override suspend fun selectSlot(slotId: String) {
            onWriteSuspend?.invoke()
            if (throwOnWrite) throw IOException("Disk full")
            val state = slotsFlow.value
            if (state.slots.any { it.id == slotId }) {
                slotsFlow.value = state.copy(activeSlotId = slotId)
            }
        }

        override suspend fun createSlot() {
            onWriteSuspend?.invoke()
            if (throwOnWrite) throw IOException("Disk full")
            val state = slotsFlow.value
            if (!state.canAddSlot) return
            val slot = CustomThemeSlot(
                id = CustomThemeSlotsState.nextSlotId(state.slots),
                name = CustomThemeSlotsState.nextDefaultSlotName(state.slots),
            )
            slotsFlow.value = CustomThemeSlotsState(
                slots = state.slots + slot,
                activeSlotId = slot.id,
            )
        }

        override suspend fun renameSlot(slotId: String, name: String) {
            onWriteSuspend?.invoke()
            if (throwOnWrite) throw IOException("Disk full")
            val state = slotsFlow.value
            val index = state.slots.indexOfFirst { it.id == slotId }
            if (index < 0) return
            val sanitized = CustomThemeSlotsState.sanitizeSlotName(name, fallback = "Custom ${index + 1}")
            val updated = state.slots.toMutableList().apply {
                this[index] = this[index].copy(name = sanitized)
            }
            slotsFlow.value = state.copy(slots = updated)
        }

        override suspend fun deleteSlot(slotId: String) {
            onWriteSuspend?.invoke()
            if (throwOnWrite) throw IOException("Disk full")
            val state = slotsFlow.value
            if (!state.canDeleteSlot) return
            val index = state.slots.indexOfFirst { it.id == slotId }
            if (index < 0) return
            val remaining = state.slots.filterNot { it.id == slotId }
            val nextActive = if (state.activeSlotId == slotId) {
                remaining[index.coerceAtMost(remaining.lastIndex)].id
            } else {
                state.activeSlotId
            }
            slotsFlow.value = CustomThemeSlotsState(slots = remaining, activeSlotId = nextActive)
        }

        override suspend fun updateSpacebarText(text: String) {
            onWriteSuspend?.invoke()
            if (throwOnWrite) throw IOException("Disk full")
            val sanitized = CustomThemeSlotsState.sanitizeSpacebarText(text)
            mutateActiveSlot { it.copy(spacebarText = sanitized) }
        }

        override suspend fun updateColor(slot: CustomThemeColorSlot, argb: Int) {
            onWriteSuspend?.invoke()
            if (throwOnWrite) throw IOException("Disk full")
            mutateActiveSlot { it.copy(colors = it.colors.withColor(slot, argb)) }
            writeComplete.complete(slotsFlow.value.activeSlot.colors)
        }

        override suspend fun resetToDefault(slotId: String?) {
            onWriteSuspend?.invoke()
            if (throwOnWrite) throw IOException("Disk full")
            mutateSlot(slotId) {
                it.copy(
                    colors = CustomThemeColors.Default,
                    backdrop = CustomThemeBackdropConfig.Default,
                    spacebarText = "",
                )
            }
        }

        override suspend fun updateBackdropImagePath(imagePath: String?, slotId: String?) {
            onWriteSuspend?.invoke()
            if (throwOnWrite) throw IOException("Disk full")
            val normalized = imagePath?.trim()?.ifEmpty { null }
            mutateSlot(slotId) { it.copy(backdrop = it.backdrop.copy(imagePath = normalized)) }
        }

        override suspend fun applyBackgroundImage(imagePath: String) {
            onWriteSuspend?.invoke()
            if (throwOnWrite) throw IOException("Disk full")
            mutateActiveSlot {
                it.copy(
                    colors = it.colors.withImageBackdropDefaults(),
                    backdrop = it.backdrop.copy(
                        imagePath = imagePath.trim(),
                        imageDimPercent = CustomThemeBackdropConfig.DEFAULT_IMAGE_DIM_PERCENT,
                    ),
                )
            }
        }

        override suspend fun updateCustomBlurEnabled(enabled: Boolean) {
            onWriteSuspend?.invoke()
            if (throwOnWrite) throw IOException("Disk full")
            mutateActiveSlot { it.copy(backdrop = it.backdrop.copy(blurEnabled = enabled)) }
        }

        override suspend fun updateCustomImageDimPercent(percent: Int) {
            onWriteSuspend?.invoke()
            if (throwOnWrite) throw IOException("Disk full")
            val clamped = CustomThemeBackdropConfig.clampImageDimPercent(percent)
            mutateActiveSlot { it.copy(backdrop = it.backdrop.copy(imageDimPercent = clamped)) }
        }

        override suspend fun updateCustomBlurOpacityPercent(percent: Int) {
            onWriteSuspend?.invoke()
            if (throwOnWrite) throw IOException("Disk full")
            val clamped = CustomThemeBackdropConfig.clampBlurOpacityPercent(percent)
            mutateActiveSlot { it.copy(backdrop = it.backdrop.copy(blurOpacityPercent = clamped)) }
        }

        override suspend fun updateKeyFontSizePercent(percent: Int) {
            onWriteSuspend?.invoke()
            if (throwOnWrite) throw IOException("Disk full")
            fontSizeFlow.value = KeyFontSize.migrateAndClampPercent(percent)
        }

        override suspend fun updateKeySpacingPreset(preset: KeySpacingPreset) {
            onWriteSuspend?.invoke()
            if (throwOnWrite) throw IOException("Disk full")
            spacingFlow.value = preset
        }

        override suspend fun updateKeyCornerRadiusDp(dp: Int) {
            onWriteSuspend?.invoke()
            if (throwOnWrite) throw IOException("Disk full")
            cornerRadiusFlow.value = KeyCornerRadius.clampDp(dp)
        }

        override suspend fun updateKeyDepthEnabled(enabled: Boolean) {
            onWriteSuspend?.invoke()
            if (throwOnWrite) throw IOException("Disk full")
            depthFlow.value = enabled
        }

        override suspend fun updateShowKeyBorders(enabled: Boolean) {
            onWriteSuspend?.invoke()
            if (throwOnWrite) throw IOException("Disk full")
            keyBordersFlow.value = enabled
        }

        override suspend fun updateQuickSwitchPair(firstEngineId: String, secondEngineId: String) {
            onWriteSuspend?.invoke()
            if (throwOnWrite) throw IOException("Disk full")
            switchPairFlow.value = QuickSwitchPair(firstEngineId, secondEngineId)
        }

        override suspend fun applyImportedTheme(payload: SharedThemePayload) {
            onWriteSuspend?.invoke()
            if (throwOnWrite) throw IOException("Disk full")
            val importedName = CustomThemeSlotsState.sanitizeOptionalSlotName(payload.name)
            val importedSpacebarText = CustomThemeSlotsState.sanitizeSpacebarText(payload.spacebarText)
            mutateActiveSlot { active ->
                active.copy(
                    name = importedName ?: active.name,
                    colors = payload.colors,
                    backdrop = active.backdrop.copy(
                        blurEnabled = payload.blurEnabled,
                        imageDimPercent = CustomThemeBackdropConfig.clampImageDimPercent(payload.imageDimPercent),
                        blurOpacityPercent = CustomThemeBackdropConfig.clampBlurOpacityPercent(payload.blurOpacityPercent),
                    ),
                    spacebarText = importedSpacebarText,
                )
            }
            cornerRadiusFlow.value = KeyCornerRadius.clampDp(payload.keyCornerRadiusDp)
            spacingFlow.value = payload.keySpacing
            depthFlow.value = payload.keyDepthEnabled
            keyBordersFlow.value = payload.showKeyBorders
        }
    }

    private class FakeImePreferences(
        themeMode: ThemeMode = ThemeMode.SYSTEM,
        keyboardHeightPreset: KeyboardHeightPreset = KeyboardHeightPreset.NORMAL,
        keyboardBottomPaddingDp: Int = 0,
        frostedOpacityPercent: Int = ImePreferences.DEFAULT_FROSTED_OPACITY_PERCENT,
        numberBarVisible: Boolean = false,
        doubleSpacePeriodEnabled: Boolean = true,
        autoCapitalizeEnabled: Boolean = true,
        hapticEnabled: Boolean = true,
        soundEnabled: Boolean = false,
        handwritingAutoShiftDelay: HandwritingAutoShiftDelay = HandwritingAutoShiftDelay.NORMAL,
        activeEngineId: String = "en",
        burmeseTypingStyle: BurmeseTypingStyle = BurmeseTypingStyle.BAGAN,
        doubleTapEnabled: Boolean = true,
        japaneseEnabled: Boolean = false,
        japaneseLayoutId: String = ImePreferences.DEFAULT_JAPANESE_LAYOUT_ID,
        koreanEnabled: Boolean = false,
        clipboardHistoryEnabled: Boolean = true,
        lastSeenVersion: String? = null,
    ) : ImePreferences {
        private val listeners = linkedSetOf<(String) -> Unit>()

        val listenerCount: Int
            get() = listeners.size

        var snapshotReadCount: Int = 0
            private set

        override var themeMode: ThemeMode = themeMode
            set(value) {
                field = value
                notify(SharedPreferencesImePreferences.KEY_THEME_MODE)
            }

        override var keyboardHeightPreset: KeyboardHeightPreset = keyboardHeightPreset
            set(value) {
                field = value
                notify(SharedPreferencesImePreferences.KEY_KEYBOARD_HEIGHT)
            }

        override var keyboardBottomPaddingDp: Int = keyboardBottomPaddingDp
            set(value) {
                field = value
                notify(SharedPreferencesImePreferences.KEY_KEYBOARD_BOTTOM_PADDING_DP)
            }

        private var storedNumberBarVisible: Boolean = numberBarVisible
        override var numberBarVisible: Boolean
            get() {
                snapshotReadCount += 1
                return storedNumberBarVisible
            }
            set(value) {
                storedNumberBarVisible = value
                notify(SharedPreferencesImePreferences.KEY_NUMBER_BAR_VISIBLE)
            }

        override var hapticEnabled: Boolean = hapticEnabled
            set(value) {
                field = value
                notify(SharedPreferencesImePreferences.KEY_HAPTIC_ENABLED)
            }

        override var soundEnabled: Boolean = soundEnabled
            set(value) {
                field = value
                notify(SharedPreferencesImePreferences.KEY_SOUND_ENABLED)
            }

        override var activeEngineId: String = activeEngineId
            set(value) {
                field = value
                notify(SharedPreferencesImePreferences.KEY_ACTIVE_ENGINE_ID)
            }

        override var burmeseTypingStyle: BurmeseTypingStyle = burmeseTypingStyle
            set(value) {
                field = value
                notify(SharedPreferencesImePreferences.KEY_BURMESE_TYPING_STYLE)
            }

        override var doubleTapEnabled: Boolean = doubleTapEnabled
            set(value) {
                field = value
                notify(SharedPreferencesImePreferences.KEY_DOUBLE_TAP_ENABLED)
            }

        override var doubleSpacePeriodEnabled: Boolean = doubleSpacePeriodEnabled
            set(value) {
                field = value
                notify(SharedPreferencesImePreferences.KEY_DOUBLE_SPACE_PERIOD)
            }

        override var autoCapitalizeEnabled: Boolean = autoCapitalizeEnabled
            set(value) {
                field = value
                notify(SharedPreferencesImePreferences.KEY_AUTO_CAPITALIZE_ENABLED)
            }

        override var frostedOpacityPercent: Int = frostedOpacityPercent
            set(value) {
                field = ImePreferences.clampFrostedOpacityPercent(value)
                notify(SharedPreferencesImePreferences.KEY_FROSTED_OPACITY_PERCENT)
            }

        override var lastSeenVersion: String? = lastSeenVersion
            set(value) {
                field = value
                notify(SharedPreferencesImePreferences.KEY_LAST_SEEN_VERSION)
            }

        override fun hasPriorUserPrefs(): Boolean = false

        override fun recordVersionSeenIfUnset(version: String) {
            if (lastSeenVersion == null) {
                lastSeenVersion = version
            }
        }

        override var handwritingAutoShiftDelay: HandwritingAutoShiftDelay = handwritingAutoShiftDelay
            set(value) {
                field = value
                notify(SharedPreferencesImePreferences.KEY_HANDWRITING_AUTO_SHIFT_DELAY)
            }

        override var japaneseEnabled: Boolean = japaneseEnabled
            set(value) {
                field = value
                notify(SharedPreferencesImePreferences.KEY_JAPANESE_ENABLED)
            }

        override var japaneseLayoutId: String = japaneseLayoutId
            set(value) {
                field = ImePreferences.normalizeJapaneseLayoutId(value)
                notify(SharedPreferencesImePreferences.KEY_JAPANESE_LAYOUT_ID)
            }

        override var koreanEnabled: Boolean = koreanEnabled
            set(value) {
                field = value
                notify(SharedPreferencesImePreferences.KEY_KOREAN_ENABLED)
            }

        override var clipboardHistoryEnabled: Boolean = clipboardHistoryEnabled
            set(value) {
                field = value
                notify(SharedPreferencesImePreferences.KEY_CLIPBOARD_HISTORY_ENABLED)
            }

        override fun registerListener(listener: (key: String) -> Unit) {
            listeners.add(listener)
        }

        override fun unregisterListener(listener: (key: String) -> Unit) {
            listeners.remove(listener)
        }

        private fun notify(key: String) {
            listeners.toList().forEach { it.invoke(key) }
        }
    }
}
