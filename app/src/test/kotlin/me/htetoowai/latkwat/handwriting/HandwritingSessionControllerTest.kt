package me.htetoowai.latkwat.handwriting

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    private fun sampleStroke(offset: Float = 0f): InkStroke = InkStroke(
        points = listOf(
            InkPoint(10f + offset, 10f, 100L),
            InkPoint(50f + offset, 50f, 120L),
        ),
    )

    @Test
    fun `debounce waits 600 ms and resets on new stroke`() {
        val scheduler = FakeDebounceScheduler()
        val recognizer = FakeRecognizerClient()
        val controller = HandwritingSessionController(recognizer, scheduler)

        controller.addStroke(sampleStroke(0f))
        scheduler.advanceBy(400L)
        assertEquals(0, recognizer.calls.size)

        // Second stroke resets the 600 ms debounce timer.
        controller.addStroke(sampleStroke(20f))
        scheduler.advanceBy(599L)
        assertEquals(0, recognizer.calls.size)

        scheduler.advanceBy(1L)
        assertEquals(1, recognizer.calls.size)
        assertEquals(2, recognizer.calls[0].strokes.size)
    }

    @Test
    fun `stale async result from earlier generation is ignored after new stroke or clear`() {
        val scheduler = FakeDebounceScheduler()
        val recognizer = FakeRecognizerClient()
        val controller = HandwritingSessionController(recognizer, scheduler)

        controller.addStroke(sampleStroke(0f))
        scheduler.advanceBy(600L)
        assertEquals(1, recognizer.calls.size)

        // User draws a second stroke before first async ML Kit call returns.
        controller.addStroke(sampleStroke(30f))
        recognizer.calls[0].onSuccess(listOf("stale"))
        assertTrue(controller.state.candidates.isEmpty())

        // Second stroke recognizes cleanly.
        scheduler.advanceBy(600L)
        assertEquals(2, recognizer.calls.size)
        recognizer.calls[1].onSuccess(listOf("fresh"))
        assertEquals(listOf("fresh"), controller.state.candidates)

        // Stale response after clear() is also dropped.
        controller.addStroke(sampleStroke(60f))
        scheduler.advanceBy(600L)
        controller.clear()
        recognizer.calls[2].onSuccess(listOf("after_clear"))
        assertTrue(controller.state.candidates.isEmpty())
        assertTrue(controller.state.strokes.isEmpty())
        assertFalse(controller.hasPendingInput())
    }

    @Test
    fun `candidates are deduplicated non-blank and capped at 6`() {
        val scheduler = FakeDebounceScheduler()
        val recognizer = FakeRecognizerClient()
        val controller = HandwritingSessionController(recognizer, scheduler)

        controller.addStroke(sampleStroke())
        scheduler.advanceBy(600L)
        recognizer.calls[0].onSuccess(listOf("  one ", "", "two", "one", "three", "four", "five", "six", "seven"))

        assertEquals(listOf("one", "two", "three", "four", "five", "six"), controller.state.candidates)
        assertEquals("one", controller.topCandidate())
    }

    @Test
    fun `clear and language switch cancel pending timer and reset session`() {
        val scheduler = FakeDebounceScheduler()
        val recognizer = FakeRecognizerClient()
        val controller = HandwritingSessionController(recognizer, scheduler)

        controller.addStroke(sampleStroke())
        controller.setLanguage(HandwritingLanguage.BURMESE)
        scheduler.advanceBy(600L)

        assertEquals(0, recognizer.calls.size)
        assertEquals(HandwritingLanguage.BURMESE, controller.state.language)
        assertNull(controller.topCandidate())
        assertFalse(controller.hasPendingInput())
    }

    @Test
    fun `formatCommitText appends space only in English`() {
        assertEquals(
            "hello ",
            HandwritingSessionController.formatCommitText(HandwritingLanguage.ENGLISH, "hello"),
        )
        assertEquals(
            "မြန်မာ",
            HandwritingSessionController.formatCommitText(HandwritingLanguage.BURMESE, "မြန်မာ"),
        )
    }
}
