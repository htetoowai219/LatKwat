package me.htetoowai.latkwat.handwriting

import android.os.Handler
import android.os.Looper

/** Handle to cancel a scheduled debounce callback. */
fun interface Cancellable {
    fun cancel()
}

/** Timer abstraction so the 600 ms handwriting pause can be deterministically unit-tested. */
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

/** Snapshot of active handwriting strokes, recognized candidates, and monotonic generation. */
data class HandwritingSessionState(
    val language: HandwritingLanguage,
    val strokes: List<InkStroke> = emptyList(),
    val candidates: List<String> = emptyList(),
    val isRecognizing: Boolean = false,
    val generation: Long = 0L,
)

/**
 * Coordinates stroke buffering, the 600 ms post-stroke recognition debounce, and monotonic
 * generation filtering so stale async ML Kit responses never overwrite newer strokes or cleared state.
 */
class HandwritingSessionController(
    private val recognizer: HandwritingRecognizerClient,
    private val scheduler: DebounceScheduler,
    private val debounceMs: Long = DEFAULT_DEBOUNCE_MS,
    private val maxCandidates: Int = DEFAULT_MAX_CANDIDATES,
    initialLanguage: HandwritingLanguage = HandwritingLanguage.ENGLISH,
    private val onStateChanged: (HandwritingSessionState) -> Unit = {},
) {

    var state: HandwritingSessionState = HandwritingSessionState(language = initialLanguage)
        private set

    private var pendingTimer: Cancellable? = null

    fun setLanguage(language: HandwritingLanguage) {
        if (state.language == language && state.strokes.isEmpty() && state.candidates.isEmpty() && !state.isRecognizing) {
            return
        }
        cancelTimer()
        state = HandwritingSessionState(
            language = language,
            strokes = emptyList(),
            candidates = emptyList(),
            isRecognizing = false,
            generation = state.generation + 1L,
        )
        onStateChanged(state)
    }

    fun addStroke(stroke: InkStroke) {
        if (stroke.points.isEmpty()) return
        cancelTimer()
        val nextGeneration = state.generation + 1L
        val nextStrokes = state.strokes + stroke
        val targetLanguage = state.language
        state = state.copy(
            strokes = nextStrokes,
            isRecognizing = false,
            generation = nextGeneration,
        )
        onStateChanged(state)

        pendingTimer = scheduler.schedule(debounceMs) {
            pendingTimer = null
            runRecognition(
                expectedGeneration = nextGeneration,
                language = targetLanguage,
                strokes = nextStrokes,
            )
        }
    }

    fun clear() {
        cancelTimer()
        if (state.strokes.isEmpty() && state.candidates.isEmpty() && !state.isRecognizing) {
            return
        }
        state = state.copy(
            strokes = emptyList(),
            candidates = emptyList(),
            isRecognizing = false,
            generation = state.generation + 1L,
        )
        onStateChanged(state)
    }

    fun cancelPending() {
        cancelTimer()
        state = state.copy(
            isRecognizing = false,
            generation = state.generation + 1L,
        )
    }

    fun hasPendingInput(): Boolean = state.strokes.isNotEmpty() || state.candidates.isNotEmpty()

    fun topCandidate(): String? = state.candidates.firstOrNull()

    private fun runRecognition(
        expectedGeneration: Long,
        language: HandwritingLanguage,
        strokes: List<InkStroke>,
    ) {
        if (state.generation != expectedGeneration || strokes.isEmpty()) {
            return
        }
        state = state.copy(isRecognizing = true)
        onStateChanged(state)

        recognizer.recognize(
            language = language,
            strokes = strokes,
            onSuccess = { rawCandidates ->
                if (state.generation != expectedGeneration) {
                    return@recognize
                }
                val filtered = rawCandidates
                    .asSequence()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .take(maxCandidates)
                    .toList()
                state = state.copy(
                    candidates = filtered,
                    isRecognizing = false,
                )
                onStateChanged(state)
            },
            onFailure = {
                if (state.generation != expectedGeneration) {
                    return@recognize
                }
                state = state.copy(isRecognizing = false)
                onStateChanged(state)
            },
        )
    }

    private fun cancelTimer() {
        pendingTimer?.cancel()
        pendingTimer = null
    }

    companion object {
        const val DEFAULT_DEBOUNCE_MS = 600L
        const val DEFAULT_MAX_CANDIDATES = 6

        fun formatCommitText(language: HandwritingLanguage, candidate: String): String =
            when (language) {
                HandwritingLanguage.ENGLISH -> "$candidate "
                HandwritingLanguage.BURMESE -> candidate
            }
    }
}
