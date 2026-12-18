package me.htetoowai.latkwat.settings

import me.htetoowai.latkwat.core.BurmeseTypingStyle
import me.htetoowai.latkwat.prefs.HandwritingAutoShiftDelay
import me.htetoowai.latkwat.prefs.ImePreferences
import me.htetoowai.latkwat.prefs.KeyboardHeightPreset
import me.htetoowai.latkwat.prefs.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LaunchModalPolicyTest {

    @Test
    fun `fresh install triggers onboarding and records version silently so whats new never fires next`() {
        val prefs = TrackingFakePrefs(hasPriorPrefs = false)

        val firstLaunch = LaunchModalPolicy.evaluateAndPersistOnLaunch(
            preferences = prefs,
            currentVersion = "0.5.0",
            imeReady = false,
        )
        assertEquals(LaunchModal.ONBOARDING, firstLaunch)
        assertEquals("0.5.0", prefs.lastSeenVersion)

        // User dismisses with Later and relaunches without enabling IME yet -> neither Onboarding nor What's New fires again.
        val stillNotReadyRelaunch = LaunchModalPolicy.evaluateAndPersistOnLaunch(
            preferences = prefs,
            currentVersion = "0.5.0",
            imeReady = false,
        )
        assertEquals(LaunchModal.NONE, stillNotReadyRelaunch)

        // User completes onboarding -> future launches of 0.5.0 remain NONE.
        val readyRelaunch = LaunchModalPolicy.evaluateAndPersistOnLaunch(
            preferences = prefs,
            currentVersion = "0.5.0",
            imeReady = true,
        )
        assertEquals(LaunchModal.NONE, readyRelaunch)
    }

    @Test
    fun `upgrade from prior version with or without stored version triggers whats new once`() {
        // Case 1: Upgrading from v0.4.2 which had stored preferences but no lastSeenVersion key
        val v042WithPrefs = TrackingFakePrefs(hasPriorPrefs = true, lastSeenVersion = null)
        val upgradeModal1 = LaunchModalPolicy.evaluateAndPersistOnLaunch(
            preferences = v042WithPrefs,
            currentVersion = "0.5.0",
            imeReady = false,
        )
        assertEquals(LaunchModal.WHATS_NEW, upgradeModal1)

        LaunchModalPolicy.markVersionSeen(v042WithPrefs, "0.5.0")
        assertEquals(
            LaunchModal.NONE,
            LaunchModalPolicy.evaluateAndPersistOnLaunch(
                preferences = v042WithPrefs,
                currentVersion = "0.5.0",
                imeReady = false,
            ),
        )

        // Case 2: Upgrading from v0.4.2 where IME was already enabled/selected without custom pref keys
        val v042ImeReady = TrackingFakePrefs(hasPriorPrefs = false, lastSeenVersion = null)
        assertEquals(
            LaunchModal.WHATS_NEW,
            LaunchModalPolicy.evaluateAndPersistOnLaunch(
                preferences = v042ImeReady,
                currentVersion = "0.5.0",
                imeReady = true,
            ),
        )

        // Case 3: Upgrading from an explicit older lastSeenVersion (e.g., 0.4.2 -> 0.5.0)
        val explicitUpgrade = TrackingFakePrefs(hasPriorPrefs = true, lastSeenVersion = "0.4.2")
        assertEquals(
            LaunchModal.WHATS_NEW,
            LaunchModalPolicy.evaluateAndPersistOnLaunch(
                preferences = explicitUpgrade,
                currentVersion = "0.5.0",
                imeReady = true,
            ),
        )
    }

    @Test
    fun `already seen same version or missing release notes never opens a modal`() {
        val note061 = ReleaseNotes.forVersion("0.6.1")
        assertNotNull(note061)
        assertTrue(note061!!.highlights.isNotEmpty())
        assertEquals("0.6.1", note061.version)

        val seen = TrackingFakePrefs(hasPriorPrefs = true, lastSeenVersion = "v0.5.0")
        assertEquals(
            LaunchModal.NONE,
            LaunchModalPolicy.evaluateAndPersistOnLaunch(
                preferences = seen,
                currentVersion = "0.5.0",
                imeReady = true,
            ),
        )

        val unknownFutureVersion = TrackingFakePrefs(hasPriorPrefs = true, lastSeenVersion = "0.5.0")
        assertEquals(
            LaunchModal.NONE,
            LaunchModalPolicy.evaluateAndPersistOnLaunch(
                preferences = unknownFutureVersion,
                currentVersion = "0.99.0",
                imeReady = true,
            ),
        )
        assertEquals("0.99.0", unknownFutureVersion.lastSeenVersion)
    }

    @Test
    fun `release notes 0_5_0 are end-user facing only and free of backend or emoji copy`() {
        val note = ReleaseNotes.forVersion("v0.5.0")
        assertNotNull(note)
        val combinedText = note!!.highlights.joinToString("\n") { "${it.title}\n${it.detail}" }
        val lower = combinedText.lowercase()
        assertFalse(lower.contains("cloudflare"))
        assertFalse(lower.contains("worker"))
        assertFalse(lower.contains("proxy"))
        assertFalse(lower.contains("wrangler"))
        assertTrue(note.highlights.size >= 3)
        // Confirm no astral emoji surrogate pairs
        assertFalse(combinedText.any { Character.isSurrogate(it) })

        val v051 = ReleaseNotes.forVersion("0.5.1")
        assertNotNull(v051)
        val v051Text = v051!!.highlights.joinToString("\n") { "${it.title}\n${it.detail}" }
        assertTrue(v051.highlights.size >= 3)
        assertFalse(v051Text.any { Character.isSurrogate(it) })
        assertEquals(
            LaunchModal.WHATS_NEW,
            LaunchModalPolicy.evaluateAndPersistOnLaunch(
                preferences = TrackingFakePrefs(hasPriorPrefs = true, lastSeenVersion = "0.5.0"),
                currentVersion = "0.5.1",
                imeReady = true,
            ),
        )

        val v060 = ReleaseNotes.forVersion("0.6.0")
        assertNotNull(v060)
        val v060Text = v060!!.highlights.joinToString("\n") { "${it.title}\n${it.detail}" }
        assertTrue(v060.highlights.size >= 3)
        assertFalse(v060Text.any { Character.isSurrogate(it) })
        assertEquals(
            LaunchModal.WHATS_NEW,
            LaunchModalPolicy.evaluateAndPersistOnLaunch(
                preferences = TrackingFakePrefs(hasPriorPrefs = true, lastSeenVersion = "0.5.1"),
                currentVersion = "0.6.0",
                imeReady = true,
            ),
        )
    }

    private class TrackingFakePrefs(
        private val hasPriorPrefs: Boolean,
        override var lastSeenVersion: String? = null,
    ) : ImePreferences {
        override var themeMode: ThemeMode = ThemeMode.SYSTEM
        override var keyboardHeightPreset: KeyboardHeightPreset = KeyboardHeightPreset.NORMAL
        override var keyboardBottomPaddingDp: Int = 0
        override var numberBarVisible: Boolean = false
        override var hapticEnabled: Boolean = true
        override var soundEnabled: Boolean = false
        override var activeEngineId: String = "en"
        override var burmeseTypingStyle: BurmeseTypingStyle = BurmeseTypingStyle.BAGAN
        override var doubleTapEnabled: Boolean = true
        override var doubleSpacePeriodEnabled: Boolean = true
        override var autoCapitalizeEnabled: Boolean = true
        override var handwritingAutoShiftDelay: HandwritingAutoShiftDelay = HandwritingAutoShiftDelay.NORMAL
        override var frostedOpacityPercent: Int = ImePreferences.DEFAULT_FROSTED_OPACITY_PERCENT
        override var japaneseEnabled: Boolean = false
        override var japaneseLayoutId: String = ImePreferences.DEFAULT_JAPANESE_LAYOUT_ID
        override var koreanEnabled: Boolean = false
        override var clipboardHistoryEnabled: Boolean = true

        override fun hasPriorUserPrefs(): Boolean = hasPriorPrefs

        override fun recordVersionSeenIfUnset(version: String) {
            if (lastSeenVersion == null) {
                lastSeenVersion = version
            }
        }

        override fun registerListener(listener: (key: String) -> Unit) = Unit
        override fun unregisterListener(listener: (key: String) -> Unit) = Unit
    }
}
