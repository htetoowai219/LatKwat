package me.htetoowai.latkwat.settings

import me.htetoowai.latkwat.core.QuickSwitchPair

/** Result of toggling a language chip in the Quick-Switch 2-active selector. */
data class QuickSwitchToggleResult(
    val state: QuickSwitchSelectionState,
    val committedPair: QuickSwitchPair?,
)

/**
 * Pure-Kotlin state machine for the Quick-Switch Languages 2-column selector:
 * - Tapping an active language deselects it (entering draft mode with < 2 active).
 * - Tapping an inactive language when < 2 are active selects it; when count reaches 2,
 *   a [QuickSwitchPair] is emitted for immediate persistence.
 * - Tapping a 3rd inactive language while 2 are already active is blocked and flags
 *   [blockedThirdAttempt] so the UI can prompt the user to deselect one first.
 */
data class QuickSwitchSelectionState(
    val selectedIds: List<String>,
    val blockedThirdAttempt: Boolean = false,
) {
    fun isSelected(engineId: String): Boolean = engineId in selectedIds

    fun toggle(engineId: String): QuickSwitchToggleResult {
        if (engineId in selectedIds) {
            val next = selectedIds.filterNot { it == engineId }
            return QuickSwitchToggleResult(
                state = QuickSwitchSelectionState(
                    selectedIds = next,
                    blockedThirdAttempt = false,
                ),
                committedPair = null,
            )
        }

        if (selectedIds.size >= 2) {
            return QuickSwitchToggleResult(
                state = copy(blockedThirdAttempt = true),
                committedPair = null,
            )
        }

        val next = selectedIds + engineId
        val committed = if (next.size == 2) {
            QuickSwitchPair(firstEngineId = next[0], secondEngineId = next[1])
        } else {
            null
        }
        return QuickSwitchToggleResult(
            state = QuickSwitchSelectionState(
                selectedIds = next,
                blockedThirdAttempt = false,
            ),
            committedPair = committed,
        )
    }

    fun resetTo(pair: QuickSwitchPair): QuickSwitchSelectionState = fromPair(pair)

    companion object {
        fun fromPair(pair: QuickSwitchPair): QuickSwitchSelectionState =
            QuickSwitchSelectionState(
                selectedIds = listOf(pair.firstEngineId, pair.secondEngineId).distinct(),
                blockedThirdAttempt = false,
            )
    }
}
