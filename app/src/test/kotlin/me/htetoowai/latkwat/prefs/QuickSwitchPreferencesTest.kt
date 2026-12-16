package me.htetoowai.latkwat.prefs

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import me.htetoowai.latkwat.core.BurmeseTypingStyle
import me.htetoowai.latkwat.core.QuickSwitchPair
import me.htetoowai.latkwat.settings.SettingsStateController
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class QuickSwitchPreferencesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `DataStoreCustomThemeRepository persists quickSwitchPair across restarts`() = runBlocking {
        val prefsFile = tempFolder.newFile("quick_switch.preferences_pb").apply { delete() }

        val job1 = SupervisorJob()
        val ds1 = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + job1),
            produceFile = { prefsFile },
        )
        val repo1 = DataStoreCustomThemeRepository(ds1)
        assertEquals(QuickSwitchPair("en", "my"), repo1.quickSwitchPairFlow.first())

        repo1.updateQuickSwitchPair("my", "en")
        assertEquals(QuickSwitchPair("my", "en"), repo1.quickSwitchPairFlow.first())
        job1.cancelAndJoin()

        val job2 = SupervisorJob()
        val ds2 = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + job2),
            produceFile = { prefsFile },
        )
        val repo2 = DataStoreCustomThemeRepository(ds2)
        assertEquals(QuickSwitchPair("my", "en"), repo2.quickSwitchPairFlow.first())
        job2.cancelAndJoin()
    }

    @Test
    fun `SettingsStateController propagates quickSwitchPair to UI state and DataStore without losing it on pref edits`() = runBlocking {
        val prefsFile = tempFolder.newFile("quick_switch_controller.preferences_pb").apply { delete() }
        val job = SupervisorJob()
        val scope = CoroutineScope(Dispatchers.IO + job)
        val dataStore = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { prefsFile },
        )
        val repo = DataStoreCustomThemeRepository(dataStore)
        val fakePrefs = MinimalFakeImePreferences()
        val controller = SettingsStateController(
            preferences = fakePrefs,
            customThemeRepository = repo,
            coroutineScope = this,
        )

        controller.setQuickSwitchPair("my", "en")
        assertEquals(QuickSwitchPair("my", "en"), controller.currentState().quickSwitchPair)

        // Mutating a separate SharedPreferences flag must preserve DataStore-backed quickSwitchPair.
        controller.setHapticEnabled(false)
        assertEquals(QuickSwitchPair("my", "en"), controller.currentState().quickSwitchPair)

        kotlinx.coroutines.delay(50)
        assertEquals(QuickSwitchPair("my", "en"), repo.quickSwitchPairFlow.first())

        controller.dispose()
        job.cancelAndJoin()
    }

    private class MinimalFakeImePreferences : ImePreferences {
        private val listeners = linkedSetOf<(String) -> Unit>()
        override var themeMode: ThemeMode = ThemeMode.SYSTEM
        override var keyboardHeightPreset: KeyboardHeightPreset = KeyboardHeightPreset.NORMAL
        override var keyboardBottomPaddingDp: Int = 0
        override var numberBarVisible: Boolean = false
        override var doubleSpacePeriodEnabled: Boolean = true
        override var autoCapitalizeEnabled: Boolean = true
        override var frostedOpacityPercent: Int = ImePreferences.DEFAULT_FROSTED_OPACITY_PERCENT
        override var hapticEnabled: Boolean = true
            set(value) {
                field = value
                listeners.forEach { it(SharedPreferencesImePreferences.KEY_HAPTIC_ENABLED) }
            }
        override var soundEnabled: Boolean = false
        override var handwritingAutoShiftDelay: HandwritingAutoShiftDelay = HandwritingAutoShiftDelay.NORMAL
        override var japaneseEnabled: Boolean = true
        override var japaneseLayoutId: String = ImePreferences.DEFAULT_JAPANESE_LAYOUT_ID
        override var koreanEnabled: Boolean = false
        override var clipboardHistoryEnabled: Boolean = true
        override var activeEngineId: String = "en"
        override var burmeseTypingStyle: BurmeseTypingStyle = BurmeseTypingStyle.BAGAN
        override var doubleTapEnabled: Boolean = true
        override var lastSeenVersion: String? = null

        override fun hasPriorUserPrefs(): Boolean = false

        override fun recordVersionSeenIfUnset(version: String) {
            if (lastSeenVersion == null) {
                lastSeenVersion = version
            }
        }

        override fun registerListener(listener: (String) -> Unit) {
            listeners += listener
        }

        override fun unregisterListener(listener: (String) -> Unit) {
            listeners -= listener
        }
    }
}
