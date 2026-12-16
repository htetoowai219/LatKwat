package me.htetoowai.latkwat.clipboard

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ClipboardHistoryStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `enforces 20-item recent cap deduplication and 1-hour expiry across reloads`() {
        var now = 1_000_000L
        var seq = 0
        val file = File(tempFolder.root, "clipboard_history.json")
        val store = ClipboardHistoryStore(
            storageFile = file,
            clockMs = { now },
            idGenerator = { "id-${++seq}" },
        )

        repeat(25) { index ->
            now += 1_000L
            store.captureClip("clip-$index")
        }

        val capped = store.currentSnapshot()
        assertEquals(ClipboardHistoryBounds.MAX_RECENT_CLIPS, capped.recent.size)
        assertEquals("clip-24", capped.recent.first().text)
        assertEquals("clip-5", capped.recent.last().text)

        // Copying an existing recent item promotes it to top without duplicating.
        now += 1_000L
        store.captureClip("clip-10")
        val promoted = store.currentSnapshot()
        assertEquals(ClipboardHistoryBounds.MAX_RECENT_CLIPS, promoted.recent.size)
        assertEquals("clip-10", promoted.recent.first().text)
        assertEquals(1, promoted.recent.count { it.text == "clip-10" })

        // Pin clip-10 so it survives expiry and store reload.
        val pinnedTarget = promoted.recent.first()
        assertTrue(store.pinClip(pinnedTarget.id))

        // Re-copying a pinned clip never duplicates it into recent.
        store.captureClip("clip-10")
        assertFalse(store.currentSnapshot().recent.any { it.text == "clip-10" })
        assertEquals(listOf("clip-10"), store.currentSnapshot().pinned.map { it.text })

        // Advance time past 1-hour TTL for all remaining recent clips.
        store.awaitPendingWrites()
        now += ClipboardHistoryBounds.RECENT_TTL_MS + 100L
        val reloaded = ClipboardHistoryStore(
            storageFile = file,
            clockMs = { now },
            idGenerator = { "id-${++seq}" },
        )
        val afterExpiry = reloaded.currentSnapshot()
        assertTrue(afterExpiry.recent.isEmpty())
        assertEquals(listOf("clip-10"), afterExpiry.pinned.map { it.text })
    }

    @Test
    fun `persists and reloads multiple large multi-byte clips without exceeding file ceiling`() {
        var now = 2_000_000L
        var seq = 0
        val file = File(tempFolder.root, "large_clipboard_history.json")
        val store = ClipboardHistoryStore(
            storageFile = file,
            clockMs = { now },
            idGenerator = { "id-${++seq}" },
        )

        repeat(5) { idx ->
            now += 1_000L
            val largeBurmese = "မ".repeat(30_000) + idx
            val clip = store.captureClip(largeBurmese)!!
            if (idx == 0) {
                assertTrue(store.pinClip(clip.id))
            }
        }
        store.awaitPendingWrites()

        val reloaded = ClipboardHistoryStore(
            storageFile = file,
            clockMs = { now },
            idGenerator = { "id-${++seq}" },
        )
        val snap = reloaded.currentSnapshot()
        assertEquals(1, snap.pinned.size)
        assertEquals(4, snap.recent.size)
    }

    @Test
    fun `supports unpin delete clearUnpinned sensitivity filtering and history toggle off`() {
        var now = 5_000_000L
        var seq = 0
        val file = File(tempFolder.root, "clipboard_history.json")
        val store = ClipboardHistoryStore(
            storageFile = file,
            clockMs = { now },
            idGenerator = { "id-${++seq}" },
        )

        // Sensitive, blank, and disabled-history captures are ignored.
        assertNull(store.captureClip("otp-1234", isSensitive = true))
        assertNull(store.captureClip("   ", isSensitive = false))
        assertNull(store.captureClip("should-skip", isSensitive = false, historyEnabled = false))

        val c1 = store.captureClip("first")!!
        now += 1_000L
        val c2 = store.captureClip("second")!!
        now += 1_000L
        val c3 = store.captureClip("third")!!

        assertTrue(store.pinClip(c1.id))
        // Delete one recent item.
        val removed = store.deleteClip(c2.id)
        assertNotNull(removed)
        assertEquals("second", removed!!.text)
        assertEquals(listOf("third"), store.currentSnapshot().recent.map { it.text })

        // Disabling history clears recent while preserving pinned across reload.
        store.setHistoryEnabled(false)
        assertTrue(store.currentSnapshot().recent.isEmpty())
        assertEquals(listOf("first"), store.currentSnapshot().pinned.map { it.text })

        // Re-enable history, unpin 'first' (refreshes timestamp to Recent), then clearUnpinned.
        store.setHistoryEnabled(true)
        now += 20_000L
        assertTrue(store.unpinClip(c1.id))
        assertTrue(store.currentSnapshot().pinned.isEmpty())
        assertEquals(listOf("first"), store.currentSnapshot().recent.map { it.text })
        assertEquals(now, store.currentSnapshot().recent.single().createdAtEpochMs)

        store.captureClip(c3.text)
        assertTrue(store.pinClip(store.currentSnapshot().recent.first().id))
        store.clearUnpinned()
        assertTrue(store.currentSnapshot().recent.isEmpty())
        assertEquals(listOf(c3.text), store.currentSnapshot().pinned.map { it.text })
    }

    @Test
    fun `formatClipMeta outputs Pinned Just now and minute labels`() {
        val now = 10_000_000L
        assertEquals(
            "Pinned",
            ClipboardHistoryBounds.formatClipMeta(
                ClipboardClip("1", "a", now - 9_000_000L, pinned = true),
                now,
            ),
        )
        assertEquals(
            "Just now",
            ClipboardHistoryBounds.formatClipMeta(
                ClipboardClip("2", "b", now - 30_000L, pinned = false),
                now,
            ),
        )
        assertEquals(
            "12m ago",
            ClipboardHistoryBounds.formatClipMeta(
                ClipboardClip("3", "c", now - 12 * 60_000L, pinned = false),
                now,
            ),
        )
    }
}
