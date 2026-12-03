package me.htetoowai.latkwat.engine.my

/**
 * Pure timestamp-based multi-tap detector for the Burmese 700 ms double-tap shortcut window.
 */
class MultiTapTracker(
    private val timeoutMs: Long = DEFAULT_TIMEOUT_MS,
) {
    private var lastPrimaryCode: Int? = null
    private var lastTapTimeMs: Long = 0L

    /** Returns true when [primaryCode] repeats within [timeoutMs] of the previous tap. */
    fun isDoubleTap(primaryCode: Int, eventTimeMs: Long): Boolean {
        val previousCode = lastPrimaryCode ?: return false
        if (previousCode != primaryCode) return false
        val elapsed = eventTimeMs - lastTapTimeMs
        return elapsed in 0L..timeoutMs
    }

    /** Records a primary tap for future double-tap matching. */
    fun recordTap(primaryCode: Int, eventTimeMs: Long) {
        lastPrimaryCode = primaryCode
        lastTapTimeMs = eventTimeMs
    }

    /** Clears any pending double-tap window. */
    fun reset() {
        lastPrimaryCode = null
        lastTapTimeMs = 0L
    }

    companion object {
        const val DEFAULT_TIMEOUT_MS: Long = 700L
    }
}
