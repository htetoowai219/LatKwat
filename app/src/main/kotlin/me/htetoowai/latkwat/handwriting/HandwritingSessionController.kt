package me.htetoowai.latkwat.handwriting

import android.os.Handler
import android.os.Looper

/** Handle to cancel a scheduled debounce callback. */
fun interface Cancellable {
    fun cancel()
}

/** Timer abstraction so handwriting debounces and download telemetry are deterministically unit-testable. */
interface DebounceScheduler {
    fun schedule(delayMs: Long, action: () -> Unit): Cancellable
}

/** Main-thread [Handler] implementation of [DebounceScheduler]. */
class HandlerDebounceScheduler(
    private val handler: Handler = Handler(Looper.getMainLooper()),
) : DebounceScheduler {
    override fun schedule(delayMs: Long, action: () -> Unit): Cancellable {
        val runnable = Runnable(action)
        handler.postDelayed(runnable, delayMs)
        return Cancellable { handler.removeCallbacks(runnable) }
    }
}

/** What caused a continuous handwriting chunk to finalize and auto-commit. */
enum class CommitTrigger {
    PAUSE,
    WIDTH_SHIFT,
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
 * Coordinates continuous auto-shifting handwriting:
 * - cancels pending pause recognition when a new stroke begins ([onStrokeStarted]),
 * - immediately chunks and shifts left when a stroke reaches [SHIFT_TRIGGER_X_FRACTION] width, or
 *   after [debounceMs] pause,
 * - snapshots active strokes non-destructively so users can keep writing while async ML Kit runs,
 * - tracks [HandwritingSessionState.lastCommittedText] for Candidate Bar alternative replacement.
 */
class HandwritingSessionController(
    private val recognizer: HandwritingRecognizerClient,
    private val scheduler: DebounceScheduler,
    private val debounceMs: Long = DEFAULT_DEBOUNCE_MS,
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

    private var pendingTimer: Cancellable? = null
    private var inFlightCount: Int = 0
    private var nextChunkId: Long = 0L
    private var nextCommitChunkId: Long = 0L
    private val completedChunks = mutableMapOf<Long, CompletedChunkResult>()

    fun setLanguage(language: HandwritingLanguage) {
        if (state.language == language &&
            state.strokes.isEmpty() &&
            state.candidates.isEmpty() &&
            !state.isRecognizing &&
            state.lastCommittedText == null
        ) {
            return
        }
        cancelTimer()
        inFlightCount = 0
        completedChunks.clear()
        nextCommitChunkId = nextChunkId
        state = HandwritingSessionState(
            language = language,
            strokes = emptyList(),
            candidates = emptyList(),
            isRecognizing = false,
            lastCommittedText = null,
            lastCommitTrigger = null,
            clearGeneration = state.clearGeneration + 1L,
        )
        onStateChanged(state)
    }

    /** Cancels any armed pause timer as soon as a new stroke touches down so recognition never fires mid-stroke. */
    fun onStrokeStarted() {
        cancelTimer()
    }

    fun addStroke(stroke: InkStroke, padWidthPx: Float = 0f) {
        if (stroke.points.isEmpty()) return
        cancelTimer()
        val nextStrokes = state.strokes + stroke
        val maxX = stroke.points.maxOf { it.x }
        state = state.copy(strokes = nextStrokes)

        if (padWidthPx > 0f && maxX >= padWidthPx * SHIFT_TRIGGER_X_FRACTION) {
            triggerChunkRecognition(CommitTrigger.WIDTH_SHIFT)
        } else {
            onStateChanged(state)
            pendingTimer = scheduler.schedule(debounceMs) {
                pendingTimer = null
                triggerChunkRecognition(CommitTrigger.PAUSE)
            }
        }
    }

    fun replaceLastCommit(candidate: String): ReplaceCommitResult? {
        val previousCommit = state.lastCommittedText ?: return null
        val trigger = state.lastCommitTrigger ?: CommitTrigger.PAUSE
        val newCommit = formatAutoCommitText(state.language, candidate, trigger)
        state = state.copy(
            lastCommittedText = newCommit,
            lastCommitTrigger = trigger,
        )
        onStateChanged(state)
        return ReplaceCommitResult(
            deleteBeforeCursor = previousCommit.length,
            commitText = newCommit,
        )
    }

    fun invalidateLastCommit() {
        if (state.lastCommittedText == null && state.lastCommitTrigger == null) {
            return
        }
        state = state.copy(
            lastCommittedText = null,
            lastCommitTrigger = null,
        )
        onStateChanged(state)
    }

    fun clearActiveStrokes() {
        cancelTimer()
        if (state.strokes.isEmpty()) return
        state = state.copy(strokes = emptyList())
        onStateChanged(state)
    }

    fun clear() {
        cancelTimer()
        val nothingToReset = state.strokes.isEmpty() &&
            state.candidates.isEmpty() &&
            !state.isRecognizing &&
            state.lastCommittedText == null &&
            inFlightCount == 0
        if (nothingToReset) return
        inFlightCount = 0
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
        cancelTimer()
        inFlightCount = 0
        completedChunks.clear()
        nextCommitChunkId = nextChunkId
        state = state.copy(
            isRecognizing = false,
            clearGeneration = state.clearGeneration + 1L,
        )
    }

    fun hasActiveStrokes(): Boolean = state.strokes.isNotEmpty()

    fun topCandidate(): String? = state.candidates.firstOrNull()

    private fun triggerChunkRecognition(trigger: CommitTrigger) {
        val chunkStrokes = state.strokes
        if (chunkStrokes.isEmpty()) return

        val expectedClearGen = state.clearGeneration
        val targetLanguage = state.language
        val chunkId = nextChunkId++
        inFlightCount++
        state = state.copy(
            strokes = emptyList(),
            isRecognizing = true,
        )
        onStateChanged(state)
        onShiftStrokesToGhost()

        recognizer.recognize(
            language = targetLanguage,
            strokes = chunkStrokes,
            onSuccess = { rawCandidates ->
                if (state.clearGeneration != expectedClearGen) {
                    return@recognize
                }
                val filtered = rawCandidates
                    .asSequence()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .take(maxCandidates)
                    .toList()
                completedChunks[chunkId] = if (filtered.isEmpty()) {
                    CompletedChunkResult.EmptyOrFailed
                } else {
                    CompletedChunkResult.Success(
                        candidates = filtered,
                        trigger = trigger,
                        language = targetLanguage,
                    )
                }
                flushReadyChunks()
            },
            onFailure = {
                if (state.clearGeneration != expectedClearGen) {
                    return@recognize
                }
                completedChunks[chunkId] = CompletedChunkResult.EmptyOrFailed
                flushReadyChunks()
            },
        )
    }

    private fun flushReadyChunks() {
        while (true) {
            val ready = completedChunks.remove(nextCommitChunkId) ?: break
            nextCommitChunkId++
            inFlightCount = (inFlightCount - 1).coerceAtLeast(0)
            val genBefore = state.clearGeneration
            when (ready) {
                CompletedChunkResult.EmptyOrFailed -> {
                    state = state.copy(isRecognizing = inFlightCount > 0)
                    onStateChanged(state)
                }
                is CompletedChunkResult.Success -> {
                    val commitText = formatAutoCommitText(
                        ready.language,
                        ready.candidates.first(),
                        ready.trigger,
                    )
                    state = state.copy(
                        candidates = ready.candidates,
                        isRecognizing = inFlightCount > 0,
                        lastCommittedText = commitText,
                        lastCommitTrigger = ready.trigger,
                    )
                    onStateChanged(state)
                    onAutoCommit(
                        AutoCommitEvent(
                            commitText = commitText,
                            candidates = ready.candidates,
                            trigger = ready.trigger,
                            language = ready.language,
                        ),
                    )
                }
            }
            if (state.clearGeneration != genBefore) break
        }
    }

    private fun cancelTimer() {
        pendingTimer?.cancel()
        pendingTimer = null
    }

    companion object {
        const val DEFAULT_DEBOUNCE_MS = 850L
        const val SHIFT_TRIGGER_X_FRACTION = 0.65f
        const val DEFAULT_MAX_CANDIDATES = 6

        fun formatAutoCommitText(
            language: HandwritingLanguage,
            candidate: String,
            trigger: CommitTrigger,
        ): String =
            if (language == HandwritingLanguage.ENGLISH && trigger == CommitTrigger.PAUSE) {
                "$candidate "
            } else {
                candidate
            }

        fun formatCommitText(language: HandwritingLanguage, candidate: String): String =
            formatAutoCommitText(language, candidate, CommitTrigger.PAUSE)
    }
}
