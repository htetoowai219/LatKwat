package me.htetoowai.latkwat.clipboard

import android.content.Context
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Thread-safe local-only offline store for clipboard clips backed by atomic JSON file writes.
 *
 * Initial disk load and subsequent atomic writes run asynchronously on a dedicated single-thread
 * I/O executor so callers on the main thread never block on disk I/O.
 * Recent unpinned clips are deduplicated to top, capped at [ClipboardHistoryBounds.MAX_RECENT_CLIPS],
 * and automatically expire after [ClipboardHistoryBounds.RECENT_TTL_MS] (1 hour). Pinned clips
 * persist indefinitely until explicitly unpinned or deleted.
 */
class ClipboardHistoryStore(
    private val storageFile: File,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
) {
    private val lock = Any()
    private val ioExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "latkwat-clipboard-io").apply { isDaemon = true }
    }
    private val loadLatch = CountDownLatch(1)

    @Volatile
    private var initialLoadComplete = false

    private val _snapshot = MutableStateFlow(ClipboardSnapshot())
    val snapshot: StateFlow<ClipboardSnapshot> = _snapshot.asStateFlow()

    init {
        ioExecutor.execute {
            try {
                val (loaded, prunedExpiredOnLoad) = loadFromDisk()
                synchronized(lock) {
                    _snapshot.value = loaded
                    initialLoadComplete = true
                }
                if (prunedExpiredOnLoad) {
                    persistToDisk(loaded)
                }
            } finally {
                loadLatch.countDown()
            }
        }
    }

    private fun ensureLoaded() {
        if (!initialLoadComplete) {
            loadLatch.await()
        }
    }

    /** Blocks until initial disk load and any queued persistence writes finish (for tests). */
    internal fun awaitPendingWrites() {
        loadLatch.await()
        ioExecutor.submit {}.get()
    }

    /** Returns the active snapshot after pruning expired unpinned Recent clips. */
    fun currentSnapshot(): ClipboardSnapshot {
        ensureLoaded()
        synchronized(lock) {
            val now = clockMs()
            val current = _snapshot.value
            val prunedRecent = pruneExpired(current.recent, now)
            if (prunedRecent.size != current.recent.size) {
                val updated = current.copy(recent = prunedRecent)
                _snapshot.value = updated
                enqueuePersistLocked(updated)
                return updated
            }
            return current
        }
    }

    /**
     * Captures a non-sensitive copied text clip when [historyEnabled] is true.
     *
     * Returns the matched/inserted [ClipboardClip], or `null` when capture was skipped due to
     * disabled history, sensitivity flag, blank text, or oversized payload.
     */
    fun captureClip(
        rawText: CharSequence?,
        isSensitive: Boolean = false,
        historyEnabled: Boolean = true,
    ): ClipboardClip? {
        if (!historyEnabled) return null
        val text = ClipboardSensitivityFilter.sanitizeCapturableText(rawText, isSensitive) ?: return null

        ensureLoaded()
        synchronized(lock) {
            val now = clockMs()
            val current = _snapshot.value
            val liveRecent = pruneExpired(current.recent, now)

            // Copying text already in Pinned never duplicates it into Recent.
            val existingPinned = current.pinned.firstOrNull { it.text == text }
            if (existingPinned != null) {
                if (liveRecent.size != current.recent.size) {
                    val prunedSnapshot = current.copy(recent = liveRecent)
                    _snapshot.value = prunedSnapshot
                    enqueuePersistLocked(prunedSnapshot)
                }
                return existingPinned
            }

            val inserted = ClipboardClip(
                id = idGenerator(),
                text = text,
                createdAtEpochMs = now,
                pinned = false,
            )
            val updatedRecent = buildList {
                add(inserted)
                for (item in liveRecent) {
                    if (item.text != text && size < ClipboardHistoryBounds.MAX_RECENT_CLIPS) {
                        add(item)
                    }
                }
            }
            val updated = current.copy(recent = updatedRecent)
            _snapshot.value = updated
            enqueuePersistLocked(updated)
            return inserted
        }
    }

    /** Returns true if [text] is currently present in Pinned or non-expired Recent storage. */
    fun containsText(text: String): Boolean {
        val snap = currentSnapshot()
        return snap.pinned.any { it.text == text } || snap.recent.any { it.text == text }
    }

    /** Moves an unpinned Recent clip into persistent Pinned storage. */
    fun pinClip(clipId: String): Boolean {
        ensureLoaded()
        synchronized(lock) {
            val now = clockMs()
            val current = _snapshot.value
            val liveRecent = pruneExpired(current.recent, now)
            val target = liveRecent.firstOrNull { it.id == clipId }
            if (target == null) {
                if (liveRecent.size != current.recent.size) {
                    val pruned = current.copy(recent = liveRecent)
                    _snapshot.value = pruned
                    enqueuePersistLocked(pruned)
                }
                return false
            }

            val pinnedClip = target.copy(pinned = true)
            val updatedRecent = liveRecent.filterNot { it.id == clipId || it.text == target.text }
            val updatedPinned = listOf(pinnedClip) +
                current.pinned.filterNot { it.id == clipId || it.text == target.text }
            val updated = ClipboardSnapshot(recent = updatedRecent, pinned = updatedPinned)
            _snapshot.value = updated
            enqueuePersistLocked(updated)
            return true
        }
    }

    /** Moves a Pinned clip back into Recent with a refreshed timestamp. */
    fun unpinClip(clipId: String): Boolean {
        ensureLoaded()
        synchronized(lock) {
            val now = clockMs()
            val current = _snapshot.value
            val target = current.pinned.firstOrNull { it.id == clipId } ?: return false
            val liveRecent = pruneExpired(current.recent, now)

            val restoredClip = target.copy(createdAtEpochMs = now, pinned = false)
            val updatedPinned = current.pinned.filterNot { it.id == clipId }
            val updatedRecent = buildList {
                add(restoredClip)
                for (item in liveRecent) {
                    if (item.id != clipId &&
                        item.text != target.text &&
                        size < ClipboardHistoryBounds.MAX_RECENT_CLIPS
                    ) {
                        add(item)
                    }
                }
            }
            val updated = ClipboardSnapshot(recent = updatedRecent, pinned = updatedPinned)
            _snapshot.value = updated
            enqueuePersistLocked(updated)
            return true
        }
    }

    /** Deletes a single clip by [clipId] from either Pinned or Recent and returns it if removed. */
    fun deleteClip(clipId: String): ClipboardClip? {
        ensureLoaded()
        synchronized(lock) {
            val now = clockMs()
            val current = _snapshot.value
            val liveRecent = pruneExpired(current.recent, now)
            val deleted = current.pinned.firstOrNull { it.id == clipId }
                ?: liveRecent.firstOrNull { it.id == clipId }
            if (deleted == null) {
                if (liveRecent.size != current.recent.size) {
                    val pruned = current.copy(recent = liveRecent)
                    _snapshot.value = pruned
                    enqueuePersistLocked(pruned)
                }
                return null
            }

            val updated = ClipboardSnapshot(
                recent = liveRecent.filterNot { it.id == clipId },
                pinned = current.pinned.filterNot { it.id == clipId },
            )
            _snapshot.value = updated
            enqueuePersistLocked(updated)
            return deleted
        }
    }

    /** Clears all unpinned Recent clips while preserving Pinned clips untouched. */
    fun clearUnpinned() {
        ensureLoaded()
        synchronized(lock) {
            val current = _snapshot.value
            if (current.recent.isEmpty()) return
            val updated = current.copy(recent = emptyList())
            _snapshot.value = updated
            enqueuePersistLocked(updated)
        }
    }

    /**
     * Updates runtime history capture state: disabling history clears unpinned Recent clips while
     * preserving Pinned clips safely on disk.
     */
    fun setHistoryEnabled(enabled: Boolean) {
        if (!enabled) {
            clearUnpinned()
        } else {
            currentSnapshot()
        }
    }

    private fun pruneExpired(clips: List<ClipboardClip>, nowMs: Long): List<ClipboardClip> {
        if (clips.isEmpty()) return emptyList()
        return clips.filter { clip ->
            val age = nowMs - clip.createdAtEpochMs
            age < ClipboardHistoryBounds.RECENT_TTL_MS
        }.take(ClipboardHistoryBounds.MAX_RECENT_CLIPS)
    }

    private fun loadFromDisk(): Pair<ClipboardSnapshot, Boolean> {
        if (!storageFile.exists() || storageFile.length() > ClipboardHistoryBounds.MAX_JSON_FILE_BYTES) {
            return ClipboardSnapshot() to false
        }
        val raw = runCatching {
            storageFile.readText(StandardCharsets.UTF_8)
        }.getOrNull() ?: return ClipboardSnapshot() to false

        val decoded = ClipboardHistoryCodec.decodeJson(raw) ?: return ClipboardSnapshot() to false
        val now = clockMs()
        val liveRecent = pruneExpired(decoded.recent, now)
        val prunedExpired = liveRecent.size != decoded.recent.size
        return decoded.copy(recent = liveRecent) to prunedExpired
    }

    private fun enqueuePersistLocked(snapshot: ClipboardSnapshot) {
        ioExecutor.execute {
            persistToDisk(snapshot)
        }
    }

    private fun persistToDisk(snapshot: ClipboardSnapshot) {
        runCatching {
            val parent = storageFile.parentFile
            if (parent != null && !parent.exists()) {
                parent.mkdirs()
            }
            val tmpFile = File(parent ?: File("."), "${storageFile.name}.tmp")
            val json = ClipboardHistoryCodec.encodeJson(snapshot)
            tmpFile.writeText(json, StandardCharsets.UTF_8)
            try {
                Files.move(
                    tmpFile.toPath(),
                    storageFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (_: Exception) {
                try {
                    Files.move(
                        tmpFile.toPath(),
                        storageFile.toPath(),
                        StandardCopyOption.REPLACE_EXISTING,
                    )
                } catch (_: Exception) {
                    if (storageFile.exists()) {
                        storageFile.delete()
                    }
                    tmpFile.renameTo(storageFile)
                }
            }
        }
    }
}

/** Process-wide singleton registry for [ClipboardHistoryStore]. */
object ClipboardHistoryRegistry {
    private const val FILE_NAME = "clipboard_history.json"

    @Volatile
    private var instance: ClipboardHistoryStore? = null

    fun get(context: Context): ClipboardHistoryStore {
        return instance ?: synchronized(this) {
            instance ?: ClipboardHistoryStore(
                storageFile = File(context.applicationContext.filesDir, FILE_NAME),
            ).also { created ->
                instance = created
            }
        }
    }
}
