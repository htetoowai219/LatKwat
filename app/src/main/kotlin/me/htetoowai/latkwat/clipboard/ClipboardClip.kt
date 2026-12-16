package me.htetoowai.latkwat.clipboard

/** Single captured clipboard text item stored locally by LatKwat. */
data class ClipboardClip(
    val id: String,
    val text: String,
    val createdAtEpochMs: Long,
    val pinned: Boolean,
)

/** Immutable snapshot of offline clipboard history split into recent and pinned lists. */
data class ClipboardSnapshot(
    val recent: List<ClipboardClip> = emptyList(),
    val pinned: List<ClipboardClip> = emptyList(),
)

/** Domain bounds and display formatting helpers for offline clipboard history. */
object ClipboardHistoryBounds {
    const val MAX_RECENT_CLIPS: Int = 20
    const val RECENT_TTL_MS: Long = 3_600_000L
    const val QUICK_PASTE_WINDOW_MS: Long = 60_000L
    const val MAX_CLIP_TEXT_CHARS: Int = 32_768
    const val MAX_JSON_FILE_BYTES: Int = 4 * 1024 * 1024

    /** Formats drawer metadata ("Pinned", "Just now", or "<N>m ago"). */
    fun formatClipMeta(clip: ClipboardClip, nowEpochMs: Long): String {
        if (clip.pinned) return "Pinned"
        val elapsedMs = (nowEpochMs - clip.createdAtEpochMs).coerceAtLeast(0L)
        if (elapsedMs < 60_000L) return "Just now"
        val minutes = (elapsedMs / 60_000L).coerceAtMost(59L)
        return "${minutes}m ago"
    }
}
