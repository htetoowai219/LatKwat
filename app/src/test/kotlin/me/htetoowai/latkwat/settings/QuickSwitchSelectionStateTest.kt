package me.htetoowai.latkwat.settings

import me.htetoowai.latkwat.core.QuickSwitchPair
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickSwitchSelectionStateTest {

    @Test
    fun `fromPair initializes two active languages without blocked hint`() {
        val state = QuickSwitchSelectionState.fromPair(QuickSwitchPair("en", "my"))
        assertEquals(listOf("en", "my"), state.selectedIds)
        assertTrue(state.isSelected("en"))
        assertTrue(state.isSelected("my"))
        assertFalse(state.isSelected("ja"))
        assertFalse(state.blockedThirdAttempt)
    }

    @Test
    fun `tapping active language deselects without committing`() {
        val initial = QuickSwitchSelectionState.fromPair(QuickSwitchPair("en", "my"))
        val result = initial.toggle("my")

        assertEquals(listOf("en"), result.state.selectedIds)
        assertFalse(result.state.blockedThirdAttempt)
        assertNull(result.committedPair)
    }

    @Test
    fun `tapping inactive language when one active commits new pair immediately`() {
        val draft = QuickSwitchSelectionState(selectedIds = listOf("en"))
        val result = draft.toggle("ja")

        assertEquals(listOf("en", "ja"), result.state.selectedIds)
        assertFalse(result.state.blockedThirdAttempt)
        assertEquals(QuickSwitchPair("en", "ja"), result.committedPair)
    }

    @Test
    fun `tapping third inactive language when two active is blocked and sets hint`() {
        val initial = QuickSwitchSelectionState.fromPair(QuickSwitchPair("en", "my"))
        val result = initial.toggle("ko")

        assertEquals(listOf("en", "my"), result.state.selectedIds)
        assertTrue(result.state.blockedThirdAttempt)
        assertNull(result.committedPair)
    }

    @Test
    fun `deselecting after blocked attempt clears hint and allows selecting third language`() {
        val blocked = QuickSwitchSelectionState.fromPair(QuickSwitchPair("en", "my"))
            .toggle("ko")
            .state
        assertTrue(blocked.blockedThirdAttempt)

        val deselected = blocked.toggle("my")
        assertFalse(deselected.state.blockedThirdAttempt)
        assertNull(deselected.committedPair)

        val committed = deselected.state.toggle("ko")
        assertFalse(committed.state.blockedThirdAttempt)
        assertEquals(QuickSwitchPair("en", "ko"), committed.committedPair)
    }

    @Test
    fun `resetTo reverts incomplete draft back to persisted pair`() {
        val persisted = QuickSwitchPair("en", "my")
        val draft = QuickSwitchSelectionState.fromPair(persisted).toggle("en").state
        assertEquals(listOf("my"), draft.selectedIds)

        val reverted = draft.resetTo(persisted)
        assertEquals(listOf("en", "my"), reverted.selectedIds)
        assertFalse(reverted.blockedThirdAttempt)
    }
}
