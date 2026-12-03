package me.htetoowai.latkwat.handwriting

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HandwritingSessionControllerTest {

    private class FakeDebounceScheduler : DebounceScheduler {
        var currentTimeMs: Long = 0L
            private set

        private data class ScheduledTask(
            val runAtMs: Long,
            val action: () -> Unit,
            var cancelled: Boolean = false,
        )

        private val tasks = mutableListOf<ScheduledTask>()

        override fun schedule(delayMs: Long, action: () -> Unit): Cancellable {
            val task = ScheduledTask(runAtMs = currentTimeMs + delayMs, action = action)
            tasks.add(task)
            return Cancellable { task.cancelled = true }
        }

        fun advanceBy(ms: Long) {
            currentTimeMs += ms
            while (true) {
                val next = tasks
                    .filter { !it.cancelled && it.runAtMs <= currentTimeMs }
                    .minByOrNull { it.runAtMs } ?: break
                tasks.remove(next)
                next.action()
            }
        }
    }

    private class FakeRecognizerClient : HandwritingRecognizerClient {
        data class Call(
            val language: HandwritingLanguage,
            val strokes: List<InkStroke>,
            val onSuccess: (List<String>) -> Unit,
            val onFailure: (Throwable) -> Unit,
        )

        val calls = mutableListOf<Call>()
        var closed: Boolean = false

        override fun recognize(
            language: HandwritingLanguage,
            strokes: List<InkStroke>,
            onSuccess: (List<String>) -> Unit,
            onFailure: (Throwable) -> Unit,
        ) {
            calls.add(Call(language, strokes, onSuccess, onFailure))
        }

        override fun invalidate(language: HandwritingLanguage) = Unit

        override fun close() {
            closed = true
        }
    }

    private fun sampleStroke(startX: Float = 10f, endX: Float = 50f): InkStroke = InkStroke(
        points = listOf(
            InkPoint(startX, 10f, 100L),
            InkPoint(endX, 50f, 120L),
        ),
    )

    @Test
    fun `default debounce waits 850 ms, resets on new stroke, and cancels on onStrokeStarted`() {
        val scheduler = FakeDebounceScheduler()
        val recognizer = FakeRecognizerClient()
        var shiftCount = 0
        val controller = HandwritingSessionController(
            recognizer = recognizer,
            scheduler = scheduler,
            onShiftStrokesToGhost = { shiftCount++ },
        )

        controller.addStroke(sampleStroke(10f, 50f), padWidthPx = 1000f)
        scheduler.advanceBy(500L)
        assertEquals(0, recognizer.calls.size)

        // Starting a new stroke cancels pending pause timer so recognition doesn't fire while drawing.
        controller.onStrokeStarted()
        scheduler.advanceBy(850L)
        assertEquals(0, recognizer.calls.size)

        // Second stroke arms a fresh 850 ms timer.
        controller.addStroke(sampleStroke(60f, 100f), padWidthPx = 1000f)
        scheduler.advanceBy(849L)
        assertEquals(0, recognizer.calls.size)

        scheduler.advanceBy(1L)
        assertEquals(1, recognizer.calls.size)
        assertEquals(1, shiftCount)
        assertEquals(2, recognizer.calls[0].strokes.size)
        assertTrue(controller.state.strokes.isEmpty())
    }

    @Test
    fun `stroke past 65 percent pad width triggers immediate WIDTH_SHIFT commit without pause`() {
        val scheduler = FakeDebounceScheduler()
        val recognizer = FakeRecognizerClient()
        val commits = mutableListOf<AutoCommitEvent>()
        var shiftCount = 0
        val controller = HandwritingSessionController(
            recognizer = recognizer,
            scheduler = scheduler,
            initialLanguage = HandwritingLanguage.ENGLISH,
            onShiftStrokesToGhost = { shiftCount++ },
            onAutoCommit = { commits.add(it) },
        )

        controller.addStroke(sampleStroke(100f, 200f), padWidthPx = 1000f)
        controller.addStroke(sampleStroke(500f, 650f), padWidthPx = 1000f)

        // Recognized immediately with zero timer advance.
        assertEquals(1, recognizer.calls.size)
        assertEquals(1, shiftCount)
        assertEquals(2, recognizer.calls[0].strokes.size)
        assertTrue(controller.state.strokes.isEmpty())

        recognizer.calls[0].onSuccess(listOf("inter", "intra"))
        assertEquals(1, commits.size)
        assertEquals(CommitTrigger.WIDTH_SHIFT, commits[0].trigger)
        // Width-shift in English does not inject a space so long words stay unbroken.
        assertEquals("inter", commits[0].commitText)
        assertEquals("inter", controller.state.lastCommittedText)
    }

    @Test
    fun `continuous chunks keep previous async recognition alive while accepting new strokes`() {
        val scheduler = FakeDebounceScheduler()
        val recognizer = FakeRecognizerClient()
        val commits = mutableListOf<AutoCommitEvent>()
        val controller = HandwritingSessionController(
            recognizer = recognizer,
            scheduler = scheduler,
            initialLanguage = HandwritingLanguage.BURMESE,
            onAutoCommit = { commits.add(it) },
        )

        // First chunk completes via width trigger.
        controller.addStroke(sampleStroke(100f, 700f), padWidthPx = 1000f)
        assertEquals(1, recognizer.calls.size)
        assertTrue(controller.state.isRecognizing)

        // User immediately draws next chunk while first ML Kit call is still running.
        controller.addStroke(sampleStroke(120f, 220f), padWidthPx = 1000f)
        scheduler.advanceBy(HandwritingSessionController.DEFAULT_DEBOUNCE_MS)
        assertEquals(2, recognizer.calls.size)

        // Both async responses arrive without clobbering each other.
        recognizer.calls[0].onSuccess(listOf("မင်"))
        assertTrue(controller.state.isRecognizing)
        recognizer.calls[1].onSuccess(listOf("ဂလာ"))
        assertFalse(controller.state.isRecognizing)

        assertEquals(listOf("မင်", "ဂလာ"), commits.map { it.commitText })
        assertEquals("ဂလာ", controller.state.lastCommittedText)
    }

    @Test
    fun `out-of-order concurrent chunk responses still commit in FIFO submission order`() {
        val scheduler = FakeDebounceScheduler()
        val recognizer = FakeRecognizerClient()
        val commits = mutableListOf<AutoCommitEvent>()
        val controller = HandwritingSessionController(
            recognizer = recognizer,
            scheduler = scheduler,
            initialLanguage = HandwritingLanguage.BURMESE,
            onAutoCommit = { commits.add(it) },
        )

        controller.addStroke(sampleStroke(100f, 700f), padWidthPx = 1000f)
        controller.addStroke(sampleStroke(120f, 720f), padWidthPx = 1000f)
        assertEquals(2, recognizer.calls.size)

        // Chunk 2 resolves before chunk 1.
        recognizer.calls[1].onSuccess(listOf("ဂလာ"))
        assertTrue(commits.isEmpty())
        assertTrue(controller.state.isRecognizing)

        // Once chunk 1 finishes, both flush in submission order [chunk1, chunk2].
        recognizer.calls[0].onSuccess(listOf("မင်"))
        assertFalse(controller.state.isRecognizing)
        assertEquals(listOf("မင်", "ဂလာ"), commits.map { it.commitText })
        assertEquals("ဂလာ", controller.state.lastCommittedText)
        assertEquals(listOf("ဂလာ"), controller.state.candidates)
    }

    @Test
    fun `clear and setLanguage discard stale in-flight recognition results`() {
        val scheduler = FakeDebounceScheduler()
        val recognizer = FakeRecognizerClient()
        val commits = mutableListOf<AutoCommitEvent>()
        val controller = HandwritingSessionController(
            recognizer = recognizer,
            scheduler = scheduler,
            onAutoCommit = { commits.add(it) },
        )

        controller.addStroke(sampleStroke(10f, 50f), padWidthPx = 1000f)
        scheduler.advanceBy(HandwritingSessionController.DEFAULT_DEBOUNCE_MS)
        assertEquals(1, recognizer.calls.size)

        controller.clear()
        recognizer.calls[0].onSuccess(listOf("stale"))
        assertTrue(commits.isEmpty())
        assertTrue(controller.state.candidates.isEmpty())
        assertFalse(controller.state.isRecognizing)

        controller.addStroke(sampleStroke(10f, 700f), padWidthPx = 1000f)
        assertEquals(2, recognizer.calls.size)
        controller.setLanguage(HandwritingLanguage.BURMESE)
        recognizer.calls[1].onSuccess(listOf("alsoStale"))
        assertTrue(commits.isEmpty())
        assertEquals(HandwritingLanguage.BURMESE, controller.state.language)
    }

    @Test
    fun `candidates are deduplicated non-blank and capped at 6`() {
        val scheduler = FakeDebounceScheduler()
        val recognizer = FakeRecognizerClient()
        val controller = HandwritingSessionController(recognizer, scheduler)

        controller.addStroke(sampleStroke())
        scheduler.advanceBy(HandwritingSessionController.DEFAULT_DEBOUNCE_MS)
        recognizer.calls[0].onSuccess(listOf("  one ", "", "two", "one", "three", "four", "five", "six", "seven"))

        assertEquals(listOf("one", "two", "three", "four", "five", "six"), controller.state.candidates)
        assertEquals("one", controller.topCandidate())
    }

    @Test
    fun `replaceLastCommit replaces committed chunk with trigger spacing and respects invalidation`() {
        val scheduler = FakeDebounceScheduler()
        val recognizer = FakeRecognizerClient()
        val controller = HandwritingSessionController(
            recognizer = recognizer,
            scheduler = scheduler,
            initialLanguage = HandwritingLanguage.ENGLISH,
        )

        // Pause trigger adds trailing space in English ("hello ").
        controller.addStroke(sampleStroke(10f, 100f), padWidthPx = 1000f)
        scheduler.advanceBy(HandwritingSessionController.DEFAULT_DEBOUNCE_MS)
        recognizer.calls[0].onSuccess(listOf("hello", "hallo", "hollow"))

        val firstReplace = controller.replaceLastCommit("hallo")
        assertNotNull(firstReplace)
        assertEquals(6, firstReplace!!.deleteBeforeCursor) // "hello ".length
        assertEquals("hallo ", firstReplace.commitText)

        // Second tap uses updated lastCommittedText length.
        val secondReplace = controller.replaceLastCommit("hollow")
        assertEquals(6, secondReplace!!.deleteBeforeCursor)
        assertEquals("hollow ", secondReplace.commitText)

        // External cursor move invalidates replacement.
        controller.invalidateLastCommit()
        assertNull(controller.replaceLastCommit("hello"))
    }

    @Test
    fun `formatAutoCommitText adds space only for English PAUSE commits`() {
        assertEquals(
            "hello ",
            HandwritingSessionController.formatAutoCommitText(
                HandwritingLanguage.ENGLISH,
                "hello",
                CommitTrigger.PAUSE,
            ),
        )
        assertEquals(
            "hello",
            HandwritingSessionController.formatAutoCommitText(
                HandwritingLanguage.ENGLISH,
                "hello",
                CommitTrigger.WIDTH_SHIFT,
            ),
        )
        assertEquals(
            "မြန်မာ",
            HandwritingSessionController.formatAutoCommitText(
                HandwritingLanguage.BURMESE,
                "မြန်မာ",
                CommitTrigger.PAUSE,
            ),
        )
        assertEquals(
            "မြန်မာ",
            HandwritingSessionController.formatAutoCommitText(
                HandwritingLanguage.BURMESE,
                "မြန်မာ",
                CommitTrigger.WIDTH_SHIFT,
            ),
        )
    }
}
