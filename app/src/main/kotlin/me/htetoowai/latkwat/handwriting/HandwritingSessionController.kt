package me.htetoowai.latkwat.handwriting

import android.os.Handler
import android.os.Looper
import kotlin.math.min

/** Handle returned by [DebounceScheduler.schedule] to cancel a pending timer. */
fun interface Cancellable {
    fun cancel()
}

/** Abstraction over delayed timer scheduling so unit tests can control timing deterministically. */
fun interface DebounceScheduler {
    fun schedule(delayMs: Long, action: () -> Unit): Cancellable
}

/** Main-looper [Handler]-backed [DebounceScheduler] used by [LatKwatImeService]. */
class HandlerDebounceScheduler(
    private val handler: Handler = Handler(Looper.getMainLooper()),
) : DebounceScheduler {
    override fun schedule(delayMs: Long, action: () -> Unit): Cancellable {
        val runnable = Runnable { action() }
        handler.postDelayed(runnable, delayMs)
        return Cancellable { handler.removeCallbacks(runnable) }
    }
}

/** Reason why a handwriting chunk auto-committed. */
enum class CommitTrigger {
    PAUSE,
}

/** Auto-committed chunk payload plus alternative candidates for Candidate Bar replacement. */
data class AutoCommitEvent(
    val commitText: String,
    val candidates: List<String>,
    val trigger: CommitTrigger,
    val language: HandwritingLanguage,
)

/** Cursor-relative edit required to swap the last auto-committed chunk with an alternative candidate. */
data class ReplaceCommitResult(
    val deleteBeforeCursor: Int,
    val commitText: String,
)

/** Snapshot of active strokes, recognized candidates, and last auto-committed chunk metadata. */
data class HandwritingSessionState(
    val language: HandwritingLanguage,
    val strokes: List<InkStroke> = emptyList(),
    val candidates: List<String> = emptyList(),
    val isRecognizing: Boolean = false,
    val lastCommittedText: String? = null,
    val lastCommitTrigger: CommitTrigger? = null,
    val clearGeneration: Long = 0L,
)

/**
 * Coordinates decoupled handwriting recognition and configurable auto-shift pacing:
 * - runs ML Kit recognition ~450 ms after the last stroke lift (`ACTION_UP`) to populate the
 *   Candidate Bar immediately without moving or clearing strokes,
 * - runs auto-commit + ghost shift after [autoShiftDelayMs] (`null` = Off/Manual) across the
 *   entire canvas,
 * - cancels both timers immediately on `ACTION_DOWN` ([onStrokeStarted]) and ignores stale
 *   in-flight responses from superseded strokes or cleared sessions.
 */
class HandwritingSessionController(
    private val recognizer: HandwritingRecognizerClient,
    private val scheduler: DebounceScheduler,
    private val recognitionDelayMs: Long = DEFAULT_RECOGNITION_DEBOUNCE_MS,
    initialAutoShiftDelayMs: Long? = DEFAULT_AUTO_SHIFT_DELAY_MS,
    private val maxCandidates: Int = DEFAULT_MAX_CANDIDATES,
    initialLanguage: HandwritingLanguage = HandwritingLanguage.ENGLISH,
    private val onStateChanged: (HandwritingSessionState) -> Unit = {},
    private val onShiftStrokesToGhost: () -> Unit = {},
    private val onAutoCommit: (AutoCommitEvent) -> Unit = {},
) {

    private sealed interface CompletedChunkResult {
        data class Success(
            val candidates: List<String>,
            val trigger: CommitTrigger,
            val language: HandwritingLanguage,
        ) : CompletedChunkResult

        data object EmptyOrFailed : CompletedChunkResult
    }

    var state: HandwritingSessionState = HandwritingSessionState(language = initialLanguage)
        private set

    private var autoShiftDelayMs: Long? = initialAutoShiftDelayMs
    private var pendingRecognitionTimer: Cancellable? = null
    private var pendingAutoShiftTimer: Cancellable? = null

    private var strokeRevision: Long = 0L
    private var recognizedRevision: Long = -1L
    private var recognizedCandidates: List<String> = emptyList()

    private var activeRecognitionKey: Pair<Long, Long>? = null
    private val inFlightLiveKeys = mutableSetOf<Pair<Long, Long>>()
    private val inFlightShiftedChunkIds = mutableSetOf<Long>()
    private var nextChunkId: Long = 0L
    private var nextCommitChunkId: Long = 0L
    private val shiftedChunksByKey = mutableMapOf<Pair<Long, Long>, Long>()
    private val completedChunks = mutableMapOf<Long, CompletedChunkResult>()

    private fun isCurrentlyRecognizing(): Boolean =
        inFlightLiveKeys.isNotEmpty() || inFlightShiftedChunkIds.isNotEmpty()

    fun setLanguage(language: HandwritingLanguage) {
        if (state.language == language &&
            state.strokes.isEmpty() &&
            state.candidates.isEmpty() &&
            !state.isRecognizing
        ) {
            return
        }
        cancelTimers()
        strokeRevision++
        recognizedRevision = -1L
        recognizedCandidates = emptyList()
        activeRecognitionKey = null
        inFlightLiveKeys.clear()
        inFlightShiftedChunkIds.clear()
        shiftedChunksByKey.clear()
        completedChunks.clear()
        nextCommitChunkId = nextChunkId
        state = HandwritingSessionState(
            language = language,
            clearGeneration = state.clearGeneration + 1L,
        )
        onStateChanged(state)
    }

    fun setAutoShiftDelayMs(delayMs: Long?) {
        if (autoShiftDelayMs == delayMs) return
        autoShiftDelayMs = delayMs
        pendingAutoShiftTimer?.cancel()
        pendingAutoShiftTimer = null
        if (delayMs != null && state.strokes.isNotEmpty()) {
            pendingAutoShiftTimer = scheduler.schedule(delayMs) {
                triggerAutoShiftCommit()
            }
        }
    }

    /** Called immediately on `ACTION_DOWN` so multi-stroke syllables never split mid-character. */
    fun onStrokeStarted() {
        cancelTimers()
        strokeRevision++
        recognizedRevision = -1L
        recognizedCandidates = emptyList()
        activeRecognitionKey = null
    }

    fun addStroke(stroke: InkStroke, @Suppress("UNUSED_PARAMETER") padWidthPx: Float = 0f) {
        if (stroke.points.isEmpty()) return
        cancelTimers()
        strokeRevision++
        recognizedRevision = -1L
        recognizedCandidates = emptyList()
        activeRecognitionKey = null
        val updatedStrokes = state.strokes + stroke
        state = state.copy(
            strokes = updatedStrokes,
            candidates = emptyList(),
            lastCommittedText = null,
            lastCommitTrigger = null,
        )
        onStateChanged(state)

        val currentRevision = strokeRevision
        val currentClearGen = state.clearGeneration
        pendingRecognitionTimer = scheduler.schedule(recognitionDelayMs) {
            triggerLiveRecognition(expectedClearGen = currentClearGen, expectedRevision = currentRevision)
        }
        autoShiftDelayMs?.let { delayMs ->
            pendingAutoShiftTimer = scheduler.schedule(delayMs) {
                triggerAutoShiftCommit()
            }
        }
    }

    /**
     * Builds the delete + commit edit needed when the user taps an alternate candidate chip
     * right after an auto-committed chunk, returning null once invalidated or before auto-commit.
     */
    fun replaceLastCommit(candidate: String): ReplaceCommitResult? {
        val lastText = state.lastCommittedText ?: return null
        val trigger = state.lastCommitTrigger ?: CommitTrigger.PAUSE
        val newCommit = formatAutoCommitText(state.language, candidate, trigger)
        state = state.copy(
            lastCommittedText = newCommit,
            lastCommitTrigger = trigger,
        )
        return ReplaceCommitResult(
            deleteBeforeCursor = lastText.length,
            commitText = newCommit,
        )
    }

    fun invalidateLastCommit() {
        if (state.lastCommittedText == null && state.lastCommitTrigger == null) return
        state = state.copy(
            lastCommittedText = null,
            lastCommitTrigger = null,
        )
    }

    fun clearActiveStrokes() {
        cancelTimers()
        strokeRevision++
        recognizedRevision = -1L
        recognizedCandidates = emptyList()
        activeRecognitionKey = null
        inFlightLiveKeys.clear()
        if (state.strokes.isEmpty() && state.candidates.isEmpty() && inFlightShiftedChunkIds.isEmpty()) {
            return
        }
        state = state.copy(
            strokes = emptyList(),
            candidates = emptyList(),
            isRecognizing = inFlightShiftedChunkIds.isNotEmpty(),
        )
        onStateChanged(state)
    }

    fun clear() {
        cancelTimers()
        val nothingToReset = state.strokes.isEmpty() &&
            state.candidates.isEmpty() &&
            !state.isRecognizing &&
            state.lastCommittedText == null &&
            !isCurrentlyRecognizing()
        if (nothingToReset) return
        strokeRevision++
        recognizedRevision = -1L
        recognizedCandidates = emptyList()
        activeRecognitionKey = null
        inFlightLiveKeys.clear()
        inFlightShiftedChunkIds.clear()
        shiftedChunksByKey.clear()
        completedChunks.clear()
        nextCommitChunkId = nextChunkId
        state = state.copy(
            strokes = emptyList(),
            candidates = emptyList(),
            isRecognizing = false,
            lastCommittedText = null,
            lastCommitTrigger = null,
            clearGeneration = state.clearGeneration + 1L,
        )
        onStateChanged(state)
    }

    fun cancelPending() {
        cancelTimers()
    }

    fun hasActiveStrokes(): Boolean = state.strokes.isNotEmpty()

    fun topCandidate(): String? = state.candidates.firstOrNull()

    /**
     * Returns [topCandidate] only when uncommitted active strokes match the latest recognized
     * stroke revision (for Space/Enter commit-before-action), clears session state, and returns
     * null if already auto-committed or while a new stroke revision is still unrecognized.
     */
    fun takeUncommittedTopCandidate(): String? {
        val candidate = if (state.strokes.isNotEmpty() && recognizedRevision == strokeRevision) {
            state.candidates.firstOrNull()
        } else {
            null
        }
        clear()
        return candidate
    }

    private fun triggerLiveRecognition(
        expectedClearGen: Long,
        expectedRevision: Long,
    ) {
        pendingRecognitionTimer = null
        if (expectedClearGen != state.clearGeneration || expectedRevision != strokeRevision) return
        val strokesToRecognize = state.strokes
        if (strokesToRecognize.isEmpty()) return

        val key = Pair(expectedClearGen, expectedRevision)
        val language = state.language
        activeRecognitionKey = key
        inFlightLiveKeys.add(key)
        state = state.copy(isRecognizing = isCurrentlyRecognizing())
        onStateChanged(state)

        recognizer.recognize(
            language = language,
            strokes = strokesToRecognize,
            onSuccess = { rawCandidates ->
                if (activeRecognitionKey == key) {
                    activeRecognitionKey = null
                }
                val cleaned = cleanCandidates(rawCandidates)
                val shiftedChunkId = shiftedChunksByKey.remove(key)
                if (shiftedChunkId != null) {
                    inFlightShiftedChunkIds.remove(shiftedChunkId)
                    if (expectedClearGen == state.clearGeneration) {
                        completedChunks[shiftedChunkId] = if (cleaned.isEmpty()) {
                            CompletedChunkResult.EmptyOrFailed
                        } else {
                            CompletedChunkResult.Success(
                                candidates = cleaned,
                                trigger = CommitTrigger.PAUSE,
                                language = language,
                            )
                        }
                        flushReadyChunks()
                    }
                    return@recognize
                }

                inFlightLiveKeys.remove(key)
                if (expectedClearGen != state.clearGeneration || expectedRevision != strokeRevision) {
                    if (state.isRecognizing != isCurrentlyRecognizing()) {
                        state = state.copy(isRecognizing = isCurrentlyRecognizing())
                        onStateChanged(state)
                    }
                    return@recognize
                }

                recognizedRevision = expectedRevision
                recognizedCandidates = cleaned
                state = state.copy(
                    candidates = cleaned,
                    isRecognizing = isCurrentlyRecognizing(),
                )
                onStateChanged(state)
            },
            onFailure = {
                if (activeRecognitionKey == key) {
                    activeRecognitionKey = null
                }
                val shiftedChunkId = shiftedChunksByKey.remove(key)
                if (shiftedChunkId != null) {
                    inFlightShiftedChunkIds.remove(shiftedChunkId)
                    if (expectedClearGen == state.clearGeneration) {
                        completedChunks[shiftedChunkId] = CompletedChunkResult.EmptyOrFailed
                        flushReadyChunks()
                    }
                    return@recognize
                }

                inFlightLiveKeys.remove(key)
                if (expectedClearGen == state.clearGeneration && expectedRevision == strokeRevision) {
                    recognizedRevision = -1L
                    recognizedCandidates = emptyList()
                    state = state.copy(
                        candidates = emptyList(),
                        isRecognizing = isCurrentlyRecognizing(),
                    )
                    onStateChanged(state)
                } else if (state.isRecognizing != isCurrentlyRecognizing()) {
                    state = state.copy(isRecognizing = isCurrentlyRecognizing())
                    onStateChanged(state)
                }
            },
        )
    }

    private fun triggerAutoShiftCommit() {
        pendingAutoShiftTimer = null
        if (autoShiftDelayMs == null) return
        val strokesToShift = state.strokes
        if (strokesToShift.isEmpty()) return

        val clearGen = state.clearGeneration
        val currentRevision = strokeRevision
        val language = state.language
        val key = Pair(clearGen, currentRevision)

        // Already recognized at 450 ms: shift visuals + auto-commit immediately.
        if (recognizedRevision == currentRevision) {
            val cleaned = recognizedCandidates
            recognizedRevision = -1L
            recognizedCandidates = emptyList()
            onShiftStrokesToGhost()
            if (cleaned.isEmpty()) {
                state = state.copy(
                    strokes = emptyList(),
                    isRecognizing = isCurrentlyRecognizing(),
                )
                onStateChanged(state)
                return
            }
            val chunkId = nextChunkId++
            state = state.copy(
                strokes = emptyList(),
                candidates = cleaned,
                isRecognizing = isCurrentlyRecognizing(),
            )
            onStateChanged(state)
            completedChunks[chunkId] = CompletedChunkResult.Success(
                candidates = cleaned,
                trigger = CommitTrigger.PAUSE,
                language = language,
            )
            flushReadyChunks()
            return
        }

        // Recognition is still in-flight for this stroke revision: promote it to ghost FIFO queue.
        if (activeRecognitionKey == key) {
            inFlightLiveKeys.remove(key)
            val chunkId = nextChunkId++
            shiftedChunksByKey[key] = chunkId
            inFlightShiftedChunkIds.add(chunkId)
            activeRecognitionKey = null
            strokeRevision++
            onShiftStrokesToGhost()
            state = state.copy(
                strokes = emptyList(),
                isRecognizing = isCurrentlyRecognizing(),
            )
            onStateChanged(state)
            return
        }

        // Fallback if auto-shift fired before recognition started (e.g., short custom test timer).
        pendingRecognitionTimer?.cancel()
        pendingRecognitionTimer = null
        val chunkId = nextChunkId++
        inFlightShiftedChunkIds.add(chunkId)
        strokeRevision++
        onShiftStrokesToGhost()
        state = state.copy(
            strokes = emptyList(),
            isRecognizing = isCurrentlyRecognizing(),
        )
        onStateChanged(state)

        recognizer.recognize(
            language = language,
            strokes = strokesToShift,
            onSuccess = { rawCandidates ->
                inFlightShiftedChunkIds.remove(chunkId)
                if (clearGen != state.clearGeneration) return@recognize
                val cleaned = cleanCandidates(rawCandidates)
                completedChunks[chunkId] = if (cleaned.isEmpty()) {
                    CompletedChunkResult.EmptyOrFailed
                } else {
                    CompletedChunkResult.Success(
                        candidates = cleaned,
                        trigger = CommitTrigger.PAUSE,
                        language = language,
                    )
                }
                flushReadyChunks()
            },
            onFailure = {
                inFlightShiftedChunkIds.remove(chunkId)
                if (clearGen != state.clearGeneration) return@recognize
                completedChunks[chunkId] = CompletedChunkResult.EmptyOrFailed
                flushReadyChunks()
            },
        )
    }

    private fun cleanCandidates(rawCandidates: List<String>): List<String> = rawCandidates
        .asSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
        .take(min(maxCandidates, rawCandidates.size.coerceAtLeast(1)))
        .toList()

    private fun flushReadyChunks() {
        val pendingCommits = mutableListOf<AutoCommitEvent>()
        while (true) {
            val ready = completedChunks.remove(nextCommitChunkId) ?: break
            nextCommitChunkId++
            if (ready is CompletedChunkResult.Success) {
                val top = ready.candidates.firstOrNull()
                if (top != null) {
                    val commitText = formatAutoCommitText(
                        language = ready.language,
                        candidate = top,
                        trigger = ready.trigger,
                    )
                    state = state.copy(
                        candidates = ready.candidates,
                        lastCommittedText = commitText,
                        lastCommitTrigger = ready.trigger,
                    )
                    pendingCommits.add(
                        AutoCommitEvent(
                            commitText = commitText,
                            candidates = ready.candidates,
                            trigger = ready.trigger,
                            language = ready.language,
                        ),
                    )
                }
            }
        }
        val stillRecognizing = isCurrentlyRecognizing()
        if (state.isRecognizing != stillRecognizing || pendingCommits.isNotEmpty()) {
            state = state.copy(isRecognizing = stillRecognizing)
            onStateChanged(state)
        }
        pendingCommits.forEach(onAutoCommit)
    }

    private fun cancelTimers() {
        pendingRecognitionTimer?.cancel()
        pendingRecognitionTimer = null
        pendingAutoShiftTimer?.cancel()
        pendingAutoShiftTimer = null
    }

    companion object {
        const val DEFAULT_RECOGNITION_DEBOUNCE_MS = 450L
        const val DEFAULT_AUTO_SHIFT_DELAY_MS = 1_800L
        const val DEFAULT_MAX_CANDIDATES = 6

        fun formatAutoCommitText(
            language: HandwritingLanguage,
            candidate: String,
            @Suppress("UNUSED_PARAMETER") trigger: CommitTrigger = CommitTrigger.PAUSE,
        ): String =
            if (language == HandwritingLanguage.ENGLISH) {
                "$candidate "
            } else {
                candidate
            }

        fun formatCommitText(language: HandwritingLanguage, candidate: String): String =
            formatAutoCommitText(language, candidate, CommitTrigger.PAUSE)
    }
}
