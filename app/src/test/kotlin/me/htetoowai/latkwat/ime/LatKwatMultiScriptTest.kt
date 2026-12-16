package me.htetoowai.latkwat.ime

import me.htetoowai.latkwat.core.BurmeseTypingStyle
import me.htetoowai.latkwat.core.EngineRegistry
import me.htetoowai.latkwat.core.InputAction
import me.htetoowai.latkwat.core.KeyCodes
import me.htetoowai.latkwat.core.KeySpec
import me.htetoowai.latkwat.core.KeyboardState
import me.htetoowai.latkwat.core.NumberBarMode
import me.htetoowai.latkwat.core.PopupItem
import me.htetoowai.latkwat.core.ShiftState
import me.htetoowai.latkwat.core.QuickSwitchPolicy
import me.htetoowai.latkwat.engine.en.EnglishEngine
import me.htetoowai.latkwat.engine.ko.KoreanEngine
import me.htetoowai.latkwat.engine.my.BurmeseEngine
import me.htetoowai.latkwat.core.EngineKeyEvent
import me.htetoowai.latkwat.core.InputBufferContext
import me.htetoowai.latkwat.core.SmartPunctuation
import me.htetoowai.latkwat.prefs.HandwritingAutoShiftDelay
import me.htetoowai.latkwat.prefs.ImePreferences
import me.htetoowai.latkwat.prefs.KeyboardHeightPreset
import me.htetoowai.latkwat.prefs.SharedPreferencesImePreferences
import me.htetoowai.latkwat.prefs.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LatKwatMultiScriptTest {

    @Test
    fun `registry cycles en and my cleanly and resolves android subtype locales`() {
        val registry = EngineRegistry(listOf(EnglishEngine(), BurmeseEngine()))

        assertEquals("my", registry.nextEngineId("en"))
        assertEquals("en", registry.nextEngineId("my"))

        assertEquals("en", registry.engineForLocale("en_US")?.id)
        assertEquals("my", registry.engineForLocale("my_MM")?.id)
        assertEquals("my", registry.engineForLocale("my-MM")?.id)
        assertEquals("my", registry.engineForLocale("my")?.id)

        assertTrue(registry.activeEngine("en").supportsAutoCaps)
        assertFalse(registry.activeEngine("my").supportsAutoCaps)
    }

    @Test
    fun `resolveEngineKeyEvent never leaks shifted display labels and forwards doubleTap metadata`() {
        val combiningKey = KeySpec(
            code = 0x103B, // ျ
            doubleTapCode = 0x103E, // ှ
            shiftedCode = 0x103E,
            label = "\u25CC\u103B",
            shiftedLabel = "\u25CC\u103E",
            popupItems = listOf(PopupItem(code = 0x103E, label = "\u25CC\u103E")),
        )

        val unshiftedEvent = LatKwatImeService.resolveEngineKeyEvent(
            key = combiningKey,
            fromPopup = null,
            shiftState = ShiftState.OFF,
            eventTimeMs = 1234L,
        )
        assertEquals(0x103B, unshiftedEvent.code)
        assertEquals(0x103E, unshiftedEvent.doubleTapCode)
        assertEquals(1234L, unshiftedEvent.eventTimeMs)
        assertNull(unshiftedEvent.outputText)

        val shiftedEvent = LatKwatImeService.resolveEngineKeyEvent(
            key = combiningKey,
            fromPopup = null,
            shiftState = ShiftState.SHIFTED,
            eventTimeMs = 1500L,
        )
        assertEquals(0x103E, shiftedEvent.code)
        assertNull(shiftedEvent.outputText)
        assertNull(shiftedEvent.doubleTapCode)
        assertTrue(shiftedEvent.isShifted)

        val macroKey = KeySpec(
            code = 'ရ'.code,
            shiftedCode = KeyCodes.MACRO_TTA_TTHA,
            label = "ရ",
            shiftedLabel = "ဋ္ဌ",
        )
        val shiftedMacroEvent = LatKwatImeService.resolveEngineKeyEvent(
            key = macroKey,
            fromPopup = null,
            shiftState = ShiftState.SHIFTED,
            eventTimeMs = 2000L,
        )
        assertEquals(KeyCodes.MACRO_TTA_TTHA, shiftedMacroEvent.code)
        assertNull(shiftedMacroEvent.outputText)

        val popupEvent = LatKwatImeService.resolveEngineKeyEvent(
            key = combiningKey,
            fromPopup = combiningKey.popupItems.first(),
            shiftState = ShiftState.SHIFTED,
            eventTimeMs = 2500L,
        )
        assertEquals(0x103E, popupEvent.code)
        assertNull(popupEvent.outputText)
        assertNull(popupEvent.doubleTapCode)
        assertTrue(popupEvent.isLongPressSelection)
    }

    @Test
    fun `selectionSyncTracker reconciles slow local edits and stale (-1,-1) composing resets`() {
        val tracker = SelectionSyncTracker()
        tracker.reset(initialCursor = 0)

        // Slow non-composing CommitText callback arriving > 120ms later matches expected cursor -> NONE
        tracker.recordLocalActions(
            actions = listOf(InputAction.CommitText("ခ")),
            composingBefore = "",
            hasSelectionBefore = false,
        )
        assertEquals(
            SelectionSyncTracker.UpdateEffect.NONE,
            tracker.onUpdateSelection(0, 0, 1, 1, -1, -1, composingActive = false),
        )

        // External cursor jump to unexpected position -> CURSOR_MOVED
        assertEquals(
            SelectionSyncTracker.UpdateEffect.CURSOR_MOVED,
            tracker.onUpdateSelection(1, 1, 0, 0, -1, -1, composingActive = false),
        )

        // Fast Space (Finish+Commit) followed by ေ (SetComposing "\u200Bေ") before Space's (-1, -1) callback arrives
        tracker.recordLocalActions(
            actions = listOf(InputAction.FinishComposingText, InputAction.CommitText(" ")),
            composingBefore = "က",
            hasSelectionBefore = false,
        )
        tracker.recordLocalActions(
            actions = listOf(InputAction.SetComposingText("\u200Bေ", 1)),
            composingBefore = "",
            hasSelectionBefore = false,
        )
        assertEquals(
            SelectionSyncTracker.UpdateEffect.NONE,
            tracker.onUpdateSelection(0, 0, 1, 1, -1, -1, composingActive = true),
        )

        // Consuming the final local composing update matches pending cursor -> NONE
        assertEquals(
            SelectionSyncTracker.UpdateEffect.NONE,
            tracker.onUpdateSelection(1, 1, 3, 3, 1, 3, composingActive = true),
        )

        // External (-1, -1) with no newer local edits clears composing and notifies cursor moved
        assertEquals(
            SelectionSyncTracker.UpdateEffect.CLEAR_COMPOSING_AND_CURSOR_MOVED,
            tracker.onUpdateSelection(3, 3, 3, 3, -1, -1, composingActive = true),
        )
    }

    @Test
    fun `subtypeSyncGuard suppresses stale rapid double-switch callbacks`() {
        val guard = SubtypeSyncGuard(timeoutMs = 1_000L)

        // Rapid double-switch en -> my -> en
        guard.expectSwitch(targetEngineId = "my", nowMs = 100L)
        guard.expectSwitch(targetEngineId = "en", nowMs = 150L)

        // Delayed my callback arrives while activeEngineId == "en" -> ignored without clearing "en" expectation
        assertFalse(guard.shouldApplyCallback(callbackEngineId = "my", activeEngineId = "en", nowMs = 200L))
        // Matching en callback consumes the pending switch
        assertFalse(guard.shouldApplyCallback(callbackEngineId = "en", activeEngineId = "en", nowMs = 250L))
        // Genuine later user pick of my from IME picker -> accepted
        assertTrue(guard.shouldApplyCallback(callbackEngineId = "my", activeEngineId = "en", nowMs = 300L))
    }

    @Test
    fun `preferenceSyncPolicy updates numberBar and triggers composing reset only for Burmese behavior keys`() {
        assertTrue(
            PreferenceSyncPolicy.shouldResetComposing(
                SharedPreferencesImePreferences.KEY_BURMESE_TYPING_STYLE,
            ),
        )
        assertTrue(
            PreferenceSyncPolicy.shouldResetComposing(
                SharedPreferencesImePreferences.KEY_DOUBLE_TAP_ENABLED,
            ),
        )
        assertTrue(
            PreferenceSyncPolicy.shouldResetComposing(
                SharedPreferencesImePreferences.KEY_JAPANESE_LAYOUT_ID,
            ),
        )
        assertFalse(
            PreferenceSyncPolicy.shouldResetComposing(
                SharedPreferencesImePreferences.KEY_NUMBER_BAR_VISIBLE,
            ),
        )
        assertFalse(
            PreferenceSyncPolicy.shouldResetComposing(
                SharedPreferencesImePreferences.KEY_THEME_MODE,
            ),
        )
        assertFalse(
            PreferenceSyncPolicy.shouldResetComposing(
                SharedPreferencesImePreferences.KEY_HAPTIC_ENABLED,
            ),
        )
        assertFalse(
            PreferenceSyncPolicy.shouldResetComposing(
                SharedPreferencesImePreferences.KEY_SOUND_ENABLED,
            ),
        )
        assertFalse(
            PreferenceSyncPolicy.shouldResetComposing(
                SharedPreferencesImePreferences.KEY_KEYBOARD_HEIGHT,
            ),
        )
        assertFalse(
            PreferenceSyncPolicy.shouldResetComposing(
                SharedPreferencesImePreferences.KEY_DOUBLE_SPACE_PERIOD,
            ),
        )
        assertFalse(
            PreferenceSyncPolicy.shouldResetComposing(
                SharedPreferencesImePreferences.KEY_HANDWRITING_AUTO_SHIFT_DELAY,
            ),
        )

        val stubPrefs = object : ImePreferences {
            override var themeMode: ThemeMode = ThemeMode.DARK
            override var keyboardHeightPreset: KeyboardHeightPreset = KeyboardHeightPreset.TALL
            override var keyboardBottomPaddingDp: Int = 0
            override var numberBarVisible: Boolean = true
            override var hapticEnabled: Boolean = false
            override var soundEnabled: Boolean = true
            override var activeEngineId: String = "my"
            override var burmeseTypingStyle: BurmeseTypingStyle = BurmeseTypingStyle.THIN_BONE_GYI
            override var doubleTapEnabled: Boolean = false
            override var doubleSpacePeriodEnabled: Boolean = false
            override var autoCapitalizeEnabled: Boolean = false
            override var handwritingAutoShiftDelay: HandwritingAutoShiftDelay = HandwritingAutoShiftDelay.SLOW
            override var frostedOpacityPercent: Int = 55
            override var japaneseEnabled: Boolean = true
            override var japaneseLayoutId: String = ImePreferences.FLICK_JAPANESE_LAYOUT_ID
            override var koreanEnabled: Boolean = false
            override var clipboardHistoryEnabled: Boolean = true
            override var lastSeenVersion: String? = null
            override fun hasPriorUserPrefs(): Boolean = true
            override fun recordVersionSeenIfUnset(version: String) {
                if (lastSeenVersion == null) lastSeenVersion = version
            }
            override fun registerListener(listener: (key: String) -> Unit) = Unit
            override fun unregisterListener(listener: (key: String) -> Unit) = Unit
        }

        val updated = PreferenceSyncPolicy.applyPreferences(
            state = KeyboardState(
                activeEngineId = "my",
                numberBarMode = NumberBarMode.OFF,
                burmeseTypingStyle = BurmeseTypingStyle.BAGAN,
                doubleTapEnabled = true,
                doubleSpacePeriodEnabled = true,
                autoCapitalizeEnabled = true,
            ),
            preferences = stubPrefs,
        )

        // PreferenceSyncPolicy preserves session numberBarMode (does not persist numberBarVisible across fields)
        assertEquals(NumberBarMode.OFF, updated.numberBarMode)
        assertFalse(updated.numberBarVisible)
        assertEquals(BurmeseTypingStyle.THIN_BONE_GYI, updated.burmeseTypingStyle)
        assertFalse(updated.doubleTapEnabled)
        assertFalse(updated.doubleSpacePeriodEnabled)
        assertFalse(updated.autoCapitalizeEnabled)
        assertEquals(ImePreferences.FLICK_JAPANESE_LAYOUT_ID, updated.activeLayoutIds["ja"])

        // Intra-composing cursor movements via engine SetComposingText keep composing active
        val intraTracker = SelectionSyncTracker()
        intraTracker.reset(initialCursor = 10)
        intraTracker.recordLocalActions(
            actions = listOf(InputAction.SetComposingText("はし", cursorPosition = 1)),
            composingBefore = "",
            hasSelectionBefore = false,
        )
        assertEquals(
            SelectionSyncTracker.UpdateEffect.NONE,
            intraTracker.onUpdateSelection(10, 10, 12, 12, 10, 12, composingActive = true),
        )
        // Move cursor left inside composing ("は|し" -> index 11 in span [10, 12])
        intraTracker.recordLocalActions(
            actions = listOf(InputAction.SetComposingText("はし", cursorPosition = 1, composingCursorIndex = 1)),
            composingBefore = "はし",
            hasSelectionBefore = false,
        )
        assertEquals(
            SelectionSyncTracker.UpdateEffect.NONE,
            intraTracker.onUpdateSelection(12, 12, 11, 11, 10, 12, composingActive = true),
        )
        // Unmatched user tap at index 10 finishes composing cleanly
        assertEquals(
            SelectionSyncTracker.UpdateEffect.FINISH_COMPOSING_AND_CURSOR_MOVED,
            intraTracker.onUpdateSelection(11, 11, 10, 10, 10, 12, composingActive = true),
        )

        // Handwriting candidate trailing space triggers Smart Punctuation Spacing via shared helper.
        val punctActions = SmartPunctuation.prependTrailingSpaceDeleteIfNeeded(
            trailingSpacePending = true,
            event = EngineKeyEvent(','.code),
            buffer = InputBufferContext(textBeforeCursor = "hello "),
            actions = listOf(InputAction.CommitText(",")),
        )
        assertEquals(
            listOf(
                InputAction.DeleteSurroundingText(beforeLength = 1, afterLength = 0),
                InputAction.CommitText(","),
            ),
            punctActions,
        )
    }

    @Test
    fun `registry supports KoreanEngine ko_KR locale and short badge without auto-caps`() {
        val registry = EngineRegistry(listOf(EnglishEngine(), BurmeseEngine(), KoreanEngine()))
        val ko = registry.engineForLocale("ko_KR")
        assertEquals("ko", ko?.id)
        assertEquals("ko", registry.engineForLocale("ko")?.id)
        assertFalse(registry.activeEngine("ko").supportsAutoCaps)
        assertEquals("한국어", QuickSwitchPolicy.shortLabelForEngine("ko"))
    }
}
