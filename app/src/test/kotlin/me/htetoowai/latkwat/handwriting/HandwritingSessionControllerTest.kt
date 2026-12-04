package me.htetoowai.latkwat.handwriting

import me.htetoowai.latkwat.prefs.HandwritingAutoShiftDelay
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
    fun `recognition runs at 450 ms without shifting strokes and cancels both timers on stroke start`() {
        val scheduler = FakeDebounceScheduler()
        val recognizer = FakeRecognizerClient()
        val commits = mutableListOf<AutoCommitEvent>()
        var shiftCount = 0
        val controller = HandwritingSessionController(
            recognizer = recognizer,
            scheduler = scheduler,
            onShiftStrokesToGhost = { shiftCount++ },
            onAutoCommit = { commits.add(it) },
        )

        controller.addStroke(sampleStroke(10f, 50f), padWidthPx = 1000f)
        scheduler.advanceBy(449L)
        assertEquals(0, recognizer.calls.size)

        // Starting a second stroke cancels the recognition & auto-shift timers mid-character.
        controller.onStrokeStarted()
        scheduler.advanceBy(2_000L)
        assertEquals(0, recognizer.calls.size)
        assertEquals(0, shiftCount)

        // Completing second stroke arms fresh 450 ms recognition + 1800 ms auto-shift timers.
        controller.addStroke(sampleStroke(60f, 100f), padWidthPx = 1000f)
        scheduler.advanceBy(450L)
        assertEquals(1, recognizer.calls.size)
        assertEquals(2, recognizer.calls[0].strokes.size)
        // Candidate bar updates immediately while strokes remain active (no shift/commit yet).
        recognizer.calls[0].onSuccess(listOf("ကွာ", "ကွ"))
        assertEquals(listOf("ကွာ", "ကွ"), controller.state.candidates)
        assertEquals(2, controller.state.strokes.size)
        assertEquals(0, shiftCount)
        assertTrue(commits.isEmpty())

        // Re-opening ACTION_DOWN at 1500 ms cancels remaining auto-shift timer cleanly.
        scheduler.advanceBy(1_050L) // elapsed = 1500 ms from stroke 2
        assertEquals(0, shiftCount)
        controller.onStrokeStarted()
        scheduler.advanceBy(1_000L)
        assertEquals(0, shiftCount)
        assertTrue(commits.isEmpty())
    }

    @Test
    fun `uniform auto-shift delay honors Fast Normal Slow presets across whole pad width`() {
        val presets = listOf(
            HandwritingAutoShiftDelay.FAST to 1_000L,
            HandwritingAutoShiftDelay.NORMAL to 1_800L,
            HandwritingAutoShiftDelay.SLOW to 2_500L,
        )

        for ((preset, expectedDelay) in presets) {
            val scheduler = FakeDebounceScheduler()
            val recognizer = FakeRecognizerClient()
            val commits = mutableListOf<AutoCommitEvent>()
            var shiftCount = 0
            val controller = HandwritingSessionController(
                recognizer = recognizer,
                scheduler = scheduler,
                initialAutoShiftDelayMs = preset.delayMs,
                initialLanguage = HandwritingLanguage.ENGLISH,
                onShiftStrokesToGhost = { shiftCount++ },
                onAutoCommit = { commits.add(it) },
            )

            // Wide stroke past old 65% threshold and past 78% still waits uniformly for preset delay.
            controller.addStroke(sampleStroke(100f, 920f), padWidthPx = 1000f)
            assertEquals(0, recognizer.calls.size)
            assertEquals(0, shiftCount)

            scheduler.advanceBy(450L)
            assertEquals(1, recognizer.calls.size)
            recognizer.calls[0].onSuccess(listOf("wide"))
            assertEquals("wide", controller.topCandidate())
            assertEquals(0, shiftCount)
            assertTrue(commits.isEmpty())

            scheduler.advanceBy(expectedDelay - 450L - 1L)
            assertEquals("Expected no shift before $expectedDelay ms", 0, shiftCount)
            assertTrue(commits.isEmpty())

            scheduler.advanceBy(1L)
            assertEquals("Expected shift at $expectedDelay ms", 1, shiftCount)
            assertTrue(controller.state.strokes.isEmpty())
            assertEquals(listOf("wide "), commits.map { it.commitText })
        }
    }

    @Test
    fun `off manual preset recognizes at 450 ms and never auto-shifts or auto-commits`() {
        val scheduler = FakeDebounceScheduler()
        val recognizer = FakeRecognizerClient()
        val commits = mutableListOf<AutoCommitEvent>()
        var shiftCount = 0
        val controller = HandwritingSessionController(
            recognizer = recognizer,
            scheduler = scheduler,
            initialAutoShiftDelayMs = HandwritingAutoShiftDelay.OFF.delayMs,
            initialLanguage = HandwritingLanguage.BURMESE,
            onShiftStrokesToGhost = { shiftCount++ },
            onAutoCommit = { commits.add(it) },
        )

        controller.addStroke(sampleStroke(100f, 950f), padWidthPx = 1000f)
        scheduler.advanceBy(450L)
        assertEquals(1, recognizer.calls.size)
        recognizer.calls[0].onSuccess(listOf("မြန်မာ"))

        scheduler.advanceBy(10_000L)
        assertEquals(0, shiftCount)
        assertTrue(commits.isEmpty())
        assertEquals(1, controller.state.strokes.size)
        assertEquals("မြန်မာ", controller.topCandidate())
        // Manual commit helper returns uncommitted top candidate once and clears strokes.
        assertEquals("မြန်မာ", controller.takeUncommittedTopCandidate())
        assertTrue(controller.state.strokes.isEmpty())
        assertNull(controller.takeUncommittedTopCandidate())
    }

    @Test
    fun `slow recognition promoted on auto-shift still delivers FIFO commits across ghost batches`() {
        val scheduler = FakeDebounceScheduler()
        val recognizer = FakeRecognizerClient()
        val commits = mutableListOf<AutoCommitEvent>()
        var shiftCount = 0
        val controller = HandwritingSessionController(
            recognizer = recognizer,
            scheduler = scheduler,
            initialAutoShiftDelayMs = 1_000L,
            initialLanguage = HandwritingLanguage.BURMESE,
            onShiftStrokesToGhost = { shiftCount++ },
            onAutoCommit = { commits.add(it) },
        )

        // Chunk 1: recognized at 450 ms, stays pending until 1000 ms shift while slow ML Kit is still in flight.
        controller.addStroke(sampleStroke(50f, 150f), padWidthPx = 1000f)
        scheduler.advanceBy(450L)
        assertEquals(1, recognizer.calls.size)
        assertTrue(controller.state.isRecognizing)

        scheduler.advanceBy(550L) // reaches 1000 ms -> shifts batch 1 to ghost while call 0 is still in flight.
        assertEquals(1, shiftCount)
        assertTrue(controller.state.strokes.isEmpty())
        assertTrue(controller.state.isRecognizing)

        // Chunk 2 drawn & shifted cleanly while chunk 1 call is still pending.
        controller.addStroke(sampleStroke(50f, 150f), padWidthPx = 1000f)
        scheduler.advanceBy(450L)
        assertEquals(2, recognizer.calls.size)
        scheduler.advanceBy(550L)
        assertEquals(2, shiftCount)

        // Chunk 2 resolves first; FIFO waits for chunk 1.
        recognizer.calls[1].onSuccess(listOf("ဂလာ"))
        assertTrue(commits.isEmpty())
        assertTrue(controller.state.isRecognizing)

        recognizer.calls[0].onSuccess(listOf("မင်"))
        assertFalse(controller.state.isRecognizing)
        assertEquals(listOf("မင်", "ဂလာ"), commits.map { it.commitText })
        assertEquals("ဂလာ", controller.state.lastCommittedText)
    }

    @Test
    fun `clear setLanguage and superseded stroke responses discard stale recognition results`() {
        val scheduler = FakeDebounceScheduler()
        val recognizer = FakeRecognizerClient()
        val commits = mutableListOf<AutoCommitEvent>()
        val controller = HandwritingSessionController(
            recognizer = recognizer,
            scheduler = scheduler,
            onAutoCommit = { commits.add(it) },
        )

        controller.addStroke(sampleStroke(10f, 50f), padWidthPx = 1000f)
        scheduler.advanceBy(450L)
        assertEquals(1, recognizer.calls.size)

        // User starts another stroke before slow ML Kit call returns -> call 0 response must be ignored.
        controller.onStrokeStarted()
        recognizer.calls[0].onSuccess(listOf("staleStroke"))
        assertTrue(controller.state.candidates.isEmpty())
        assertFalse(controller.state.isRecognizing)

        // Clear discards queued/in-flight work.
        controller.addStroke(sampleStroke(10f, 50f), padWidthPx = 1000f)
        scheduler.advanceBy(450L)
        assertEquals(2, recognizer.calls.size)
        controller.clear()
        recognizer.calls[1].onSuccess(listOf("staleClear"))
        assertTrue(commits.isEmpty())
        assertTrue(controller.state.candidates.isEmpty())

        // Language switch discards in-flight work.
        controller.addStroke(sampleStroke(10f, 50f), padWidthPx = 1000f)
        scheduler.advanceBy(450L)
        assertEquals(3, recognizer.calls.size)
        controller.setLanguage(HandwritingLanguage.BURMESE)
        recognizer.calls[2].onSuccess(listOf("staleLang"))
        assertTrue(commits.isEmpty())
        assertEquals(HandwritingLanguage.BURMESE, controller.state.language)
    }

    @Test
    fun `candidates are deduplicated non-blank and capped at 6`() {
        val scheduler = FakeDebounceScheduler()
        val recognizer = FakeRecognizerClient()
        val controller = HandwritingSessionController(recognizer, scheduler)

        controller.addStroke(sampleStroke())
        scheduler.advanceBy(450L)
        recognizer.calls[0].onSuccess(listOf("  one ", "", "two", "one", "three", "four", "five", "six", "seven"))

        assertEquals(listOf("one", "two", "three", "four", "five", "six"), controller.state.candidates)
        assertEquals("one", controller.topCandidate())
    }

    @Test
    fun `replaceLastCommit replaces auto-committed chunk and Space does not re-commit afterwards`() {
        val scheduler = FakeDebounceScheduler()
        val recognizer = FakeRecognizerClient()
        val commits = mutableListOf<AutoCommitEvent>()
        val controller = HandwritingSessionController(
            recognizer = recognizer,
            scheduler = scheduler,
            initialAutoShiftDelayMs = HandwritingAutoShiftDelay.NORMAL.delayMs,
            initialLanguage = HandwritingLanguage.ENGLISH,
            onAutoCommit = { commits.add(it) },
        )

        controller.addStroke(sampleStroke(10f, 100f), padWidthPx = 1000f)
        scheduler.advanceBy(450L)
        recognizer.calls[0].onSuccess(listOf("hello", "hallo", "hollow"))

        // Before auto-shift fires, replaceLastCommit is null and takeUncommittedTopCandidate consumes "hello".
        assertNull(controller.replaceLastCommit("hallo"))

        // Advance to auto-shift (1800 ms total).
        scheduler.advanceBy(1_350L)
        assertEquals(listOf("hello "), commits.map { it.commitText })
        // After auto-commit, takeUncommittedTopCandidate returns null (never double-commits on Space/Enter).
        // First test replaceLastCommit while lastCommittedText is intact.
        val firstReplace = controller.replaceLastCommit("hallo")
        assertNotNull(firstReplace)
        assertEquals(6, firstReplace!!.deleteBeforeCursor)
        assertEquals("hallo ", firstReplace.commitText)

        val secondReplace = controller.replaceLastCommit("hollow")
        assertEquals(6, secondReplace!!.deleteBeforeCursor)
        assertEquals("hollow ", secondReplace.commitText)

        controller.invalidateLastCommit()
        assertNull(controller.replaceLastCommit("hello"))
        assertNull(controller.takeUncommittedTopCandidate())
    }

    @Test
    fun `new stroke clears prior auto-committed candidates so Space before 450ms never double-commits`() {
        val scheduler = FakeDebounceScheduler()
        val recognizer = FakeRecognizerClient()
        val commits = mutableListOf<AutoCommitEvent>()
        val controller = HandwritingSessionController(
            recognizer = recognizer,
            scheduler = scheduler,
            initialAutoShiftDelayMs = HandwritingAutoShiftDelay.NORMAL.delayMs,
            initialLanguage = HandwritingLanguage.ENGLISH,
            onAutoCommit = { commits.add(it) },
        )

        // Chunk 1 auto-commits "hello " while keeping replacement candidates visible.
        controller.addStroke(sampleStroke(10f, 100f), padWidthPx = 1000f)
        scheduler.advanceBy(450L)
        recognizer.calls[0].onSuccess(listOf("hello", "hallo"))
        scheduler.advanceBy(1_350L)
        assertEquals(listOf("hello "), commits.map { it.commitText })
        assertEquals(listOf("hello", "hallo"), controller.state.candidates)

        // User writes stroke for the next word: stale chips clear immediately.
        controller.onStrokeStarted()
        controller.addStroke(sampleStroke(120f, 200f), padWidthPx = 1000f)
        assertTrue(controller.state.candidates.isEmpty())
        assertNull(controller.replaceLastCommit("hallo"))

        // Tapping Space before the 450ms timer completes must not re-commit "hello".
        assertNull(controller.takeUncommittedTopCandidate())
        assertTrue(controller.state.strokes.isEmpty())
    }

    @Test
    fun `stale live recognition callback after clearActiveStrokes preserves newer request isRecognizing state`() {
        val scheduler = FakeDebounceScheduler()
        val recognizer = FakeRecognizerClient()
        val controller = HandwritingSessionController(recognizer, scheduler)

        controller.addStroke(sampleStroke(10f, 50f))
        scheduler.advanceBy(450L)
        assertEquals(1, recognizer.calls.size)
        assertTrue(controller.state.isRecognizing)

        // Pad Backspace clears stroke 1 while call 0 is still in flight; user immediately writes stroke 2.
        controller.clearActiveStrokes()
        assertFalse(controller.state.isRecognizing)
        controller.addStroke(sampleStroke(60f, 120f))
        scheduler.advanceBy(450L)
        assertEquals(2, recognizer.calls.size)
        assertTrue(controller.state.isRecognizing)

        // Stale call 0 failure/success must not clear isRecognizing for active call 1.
        recognizer.calls[0].onFailure(RuntimeException("stale network timeout"))
        assertTrue(controller.state.isRecognizing)
        assertTrue(controller.state.candidates.isEmpty())

        recognizer.calls[1].onSuccess(listOf("world"))
        assertFalse(controller.state.isRecognizing)
        assertEquals(listOf("world"), controller.state.candidates)
    }

    @Test
    fun `formatAutoCommitText adds space for English and omits for Burmese and Japanese`() {
        assertEquals(
            "hello ",
            HandwritingSessionController.formatAutoCommitText(
                HandwritingLanguage.ENGLISH,
                "hello",
                CommitTrigger.PAUSE,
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
            "日本語",
            HandwritingSessionController.formatAutoCommitText(
                HandwritingLanguage.JAPANESE,
                "日本語",
                CommitTrigger.PAUSE,
            ),
        )
        assertEquals(
            "にほんご",
            HandwritingSessionController.formatCommitText(
                HandwritingLanguage.JAPANESE,
                "にほんご",
            ),
        )
    }

    @Test
    fun `HandwritingLanguage resolves ja engine id to Japanese`() {
        val resolved = HandwritingLanguage.fromEngineId("ja")
        assertEquals(HandwritingLanguage.JAPANESE, resolved)
        assertEquals("ja", resolved.bcp47Tag)
        assertEquals("日本語", resolved.shortLabel)
    }
}
