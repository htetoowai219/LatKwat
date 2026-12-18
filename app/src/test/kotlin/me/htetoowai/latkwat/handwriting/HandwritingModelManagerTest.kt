package me.htetoowai.latkwat.handwriting

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HandwritingModelManagerTest {

    private class FakeDebounceScheduler : DebounceScheduler {
        private var currentTimeMs = 0L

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

        fun advanceBySeconds(seconds: Int) {
            repeat(seconds) {
                currentTimeMs += 1000L
                while (true) {
                    val next = tasks
                        .filter { !it.cancelled && it.runAtMs <= currentTimeMs }
                        .minByOrNull { it.runAtMs } ?: break
                    tasks.remove(next)
                    next.action()
                }
            }
        }
    }

    private class FakeRemoteModelGateway : RemoteModelGateway {
        val downloaded = mutableSetOf<HandwritingLanguage>()
        var checkCount = 0
        var downloadCount = 0
        var deleteCount = 0

        var pendingDownloadSuccess: (() -> Unit)? = null
        var pendingDownloadFailure: ((Throwable) -> Unit)? = null
        var pendingCheckSuccess: ((Boolean) -> Unit)? = null
        var deferDownloadCompletion = false
        var deferCheckCompletion = false
        var failNextDelete: Throwable? = null

        override fun isModelDownloaded(
            language: HandwritingLanguage,
            onSuccess: (Boolean) -> Unit,
            onFailure: (Throwable) -> Unit,
        ) {
            checkCount++
            if (deferCheckCompletion) {
                pendingCheckSuccess = onSuccess
            } else {
                onSuccess(language in downloaded)
            }
        }

        override fun downloadModel(
            language: HandwritingLanguage,
            onSuccess: () -> Unit,
            onFailure: (Throwable) -> Unit,
        ) {
            downloadCount++
            if (deferDownloadCompletion) {
                pendingDownloadSuccess = {
                    downloaded.add(language)
                    onSuccess()
                }
                pendingDownloadFailure = onFailure
            } else {
                downloaded.add(language)
                onSuccess()
            }
        }

        override fun deleteModel(
            language: HandwritingLanguage,
            onSuccess: () -> Unit,
            onFailure: (Throwable) -> Unit,
        ) {
            deleteCount++
            val err = failNextDelete
            if (err != null) {
                failNextDelete = null
                onFailure(err)
                return
            }
            downloaded.remove(language)
            onSuccess()
        }
    }

    @Test
    fun `constructing and checking status never triggers any download`() {
        val gateway = FakeRemoteModelGateway()
        val manager = DefaultHandwritingModelManager(gateway)

        val statuses = mutableListOf<HandwritingModelStatus>()
        manager.checkStatus(HandwritingLanguage.ENGLISH) { statuses.add(it) }
        manager.checkStatus(HandwritingLanguage.BURMESE) { statuses.add(it) }

        assertEquals(2, gateway.checkCount)
        assertEquals(0, gateway.downloadCount)
        assertEquals(
            listOf(HandwritingModelStatus.NotInstalled, HandwritingModelStatus.NotInstalled),
            statuses,
        )
    }

    @Test
    fun `offline pre-flight check fails download immediately with OFFLINE error`() {
        val gateway = FakeRemoteModelGateway()
        var online = false
        val manager = DefaultHandwritingModelManager(
            gateway = gateway,
            connectivityChecker = { online },
        )

        manager.download(HandwritingLanguage.BURMESE)

        assertEquals(0, gateway.downloadCount)
        val status = manager.getCachedStatus(HandwritingLanguage.BURMESE)
        assertTrue(status is HandwritingModelStatus.Error)
        assertEquals(HandwritingModelErrorKind.OFFLINE, (status as HandwritingModelStatus.Error).kind)

        // Retry once back online succeeds.
        online = true
        manager.download(HandwritingLanguage.BURMESE)
        assertEquals(1, gateway.downloadCount)
        assertTrue(manager.getCachedStatus(HandwritingLanguage.BURMESE) is HandwritingModelStatus.Installed)
    }

    @Test
    fun `stale async checkStatus result does not overwrite OFFLINE error`() {
        val gateway = FakeRemoteModelGateway().apply {
            deferCheckCompletion = true
        }
        val manager = DefaultHandwritingModelManager(
            gateway = gateway,
            connectivityChecker = { false },
        )

        manager.checkStatus(HandwritingLanguage.BURMESE)
        manager.download(HandwritingLanguage.BURMESE)

        val offline = manager.getCachedStatus(HandwritingLanguage.BURMESE)
        assertTrue(offline is HandwritingModelStatus.Error)
        assertEquals(HandwritingModelErrorKind.OFFLINE, (offline as HandwritingModelStatus.Error).kind)

        // Late checkStatus completion from before the offline attempt must be discarded.
        gateway.pendingCheckSuccess!!.invoke(false)
        val afterStaleCheck = manager.getCachedStatus(HandwritingLanguage.BURMESE)
        assertTrue(afterStaleCheck is HandwritingModelStatus.Error)
        assertEquals(HandwritingModelErrorKind.OFFLINE, (afterStaleCheck as HandwritingModelStatus.Error).kind)
    }

    @Test
    fun `explicit download emits 1s elapsed ticks, marks slow at 15s, and attaches disk size`() {
        val gateway = FakeRemoteModelGateway().apply { deferDownloadCompletion = true }
        val scheduler = FakeDebounceScheduler()
        val manager = DefaultHandwritingModelManager(
            gateway = gateway,
            diskSizeCalculator = { lang -> if (lang == HandwritingLanguage.BURMESE) 19_293_798L else null },
            scheduler = scheduler,
        )
        val events = mutableListOf<HandwritingModelStatus>()
        manager.addListener { _, status -> events.add(status) }

        manager.checkStatus(HandwritingLanguage.BURMESE)
        manager.download(HandwritingLanguage.BURMESE)
        // Duplicate download tap while already downloading is deduplicated.
        manager.download(HandwritingLanguage.BURMESE)

        assertEquals(1, gateway.downloadCount)
        assertEquals(
            HandwritingModelStatus.Downloading(elapsedSeconds = 0, isSlowConnection = false),
            manager.getCachedStatus(HandwritingLanguage.BURMESE),
        )

        scheduler.advanceBySeconds(14)
        val at14s = manager.getCachedStatus(HandwritingLanguage.BURMESE) as HandwritingModelStatus.Downloading
        assertEquals(14, at14s.elapsedSeconds)
        assertFalse(at14s.isSlowConnection)

        scheduler.advanceBySeconds(1)
        val at15s = manager.getCachedStatus(HandwritingLanguage.BURMESE) as HandwritingModelStatus.Downloading
        assertEquals(15, at15s.elapsedSeconds)
        assertTrue(at15s.isSlowConnection)

        gateway.pendingDownloadSuccess!!.invoke()
        val installed = manager.getCachedStatus(HandwritingLanguage.BURMESE)
        assertEquals(HandwritingModelStatus.Installed(sizeBytes = 19_293_798L), installed)
    }

    @Test
    fun `download times out at 120s with TIMEOUT error, ignores late ML Kit callback, and supports retry`() {
        val gateway = FakeRemoteModelGateway().apply { deferDownloadCompletion = true }
        val scheduler = FakeDebounceScheduler()
        val manager = DefaultHandwritingModelManager(
            gateway = gateway,
            scheduler = scheduler,
        )

        manager.download(HandwritingLanguage.ENGLISH)
        val firstCallback = gateway.pendingDownloadSuccess!!

        scheduler.advanceBySeconds(120)
        val timedOut = manager.getCachedStatus(HandwritingLanguage.ENGLISH)
        assertTrue(timedOut is HandwritingModelStatus.Error)
        assertEquals(HandwritingModelErrorKind.TIMEOUT, (timedOut as HandwritingModelStatus.Error).kind)

        // Late ML Kit completion from timed-out attempt must be ignored.
        firstCallback.invoke()
        assertTrue(manager.getCachedStatus(HandwritingLanguage.ENGLISH) is HandwritingModelStatus.Error)

        // Explicit retry starts a new attempt cleanly.
        gateway.deferDownloadCompletion = false
        manager.download(HandwritingLanguage.ENGLISH)
        assertEquals(2, gateway.downloadCount)
        assertEquals(HandwritingModelStatus.Installed(sizeBytes = null), manager.getCachedStatus(HandwritingLanguage.ENGLISH))
    }

    @Test
    fun `download failure transitions to Error and allows explicit retry`() {
        val gateway = FakeRemoteModelGateway().apply { deferDownloadCompletion = true }
        val scheduler = FakeDebounceScheduler()
        val manager = DefaultHandwritingModelManager(gateway, scheduler = scheduler)

        manager.download(HandwritingLanguage.ENGLISH)
        gateway.pendingDownloadFailure!!.invoke(RuntimeException("Network error"))
        val failed = manager.getCachedStatus(HandwritingLanguage.ENGLISH)
        assertTrue(failed is HandwritingModelStatus.Error)
        assertEquals(HandwritingModelErrorKind.DOWNLOAD, (failed as HandwritingModelStatus.Error).kind)

        gateway.deferDownloadCompletion = false
        manager.download(HandwritingLanguage.ENGLISH)
        assertEquals(2, gateway.downloadCount)
        assertEquals(HandwritingModelStatus.Installed(sizeBytes = null), manager.getCachedStatus(HandwritingLanguage.ENGLISH))
    }

    @Test
    fun `checkStatus reports calculated disk size or null fallback`() {
        val gateway = FakeRemoteModelGateway().apply {
            downloaded.add(HandwritingLanguage.ENGLISH)
            downloaded.add(HandwritingLanguage.BURMESE)
            downloaded.add(HandwritingLanguage.JAPANESE)
            downloaded.add(HandwritingLanguage.KOREAN)
        }
        val manager = DefaultHandwritingModelManager(
            gateway = gateway,
            diskSizeCalculator = { lang ->
                when (lang) {
                    HandwritingLanguage.ENGLISH -> 22_000_000L
                    HandwritingLanguage.BURMESE -> null
                    HandwritingLanguage.JAPANESE -> 18_500_000L
                    HandwritingLanguage.KOREAN -> 19_200_000L
                }
            },
        )

        manager.checkStatus(HandwritingLanguage.ENGLISH)
        manager.checkStatus(HandwritingLanguage.BURMESE)
        manager.checkStatus(HandwritingLanguage.JAPANESE)
        manager.checkStatus(HandwritingLanguage.KOREAN)

        assertEquals(
            HandwritingModelStatus.Installed(sizeBytes = 22_000_000L),
            manager.getCachedStatus(HandwritingLanguage.ENGLISH),
        )
        assertEquals(
            HandwritingModelStatus.Installed(sizeBytes = null),
            manager.getCachedStatus(HandwritingLanguage.BURMESE),
        )
        assertEquals(
            HandwritingModelStatus.Installed(sizeBytes = 18_500_000L),
            manager.getCachedStatus(HandwritingLanguage.JAPANESE),
        )
        assertEquals(
            HandwritingModelStatus.Installed(sizeBytes = 19_200_000L),
            manager.getCachedStatus(HandwritingLanguage.KOREAN),
        )
    }

    @Test
    fun `delete transitions Installed back to NotInstalled`() {
        val gateway = FakeRemoteModelGateway().apply {
            downloaded.add(HandwritingLanguage.ENGLISH)
        }
        val manager = DefaultHandwritingModelManager(gateway)

        manager.checkStatus(HandwritingLanguage.ENGLISH)
        assertTrue(manager.getCachedStatus(HandwritingLanguage.ENGLISH) is HandwritingModelStatus.Installed)

        manager.delete(HandwritingLanguage.ENGLISH)
        assertEquals(1, gateway.deleteCount)
        assertEquals(HandwritingModelStatus.NotInstalled, manager.getCachedStatus(HandwritingLanguage.ENGLISH))
    }

    @Test
    fun `stale async checkStatus result after delete does not overwrite NotInstalled`() {
        val gateway = FakeRemoteModelGateway().apply {
            downloaded.add(HandwritingLanguage.ENGLISH)
            deferCheckCompletion = true
        }
        val manager = DefaultHandwritingModelManager(gateway)

        manager.checkStatus(HandwritingLanguage.ENGLISH)
        manager.delete(HandwritingLanguage.ENGLISH)
        assertEquals(HandwritingModelStatus.NotInstalled, manager.getCachedStatus(HandwritingLanguage.ENGLISH))

        // Late completion from pre-delete check must be ignored.
        gateway.pendingCheckSuccess!!.invoke(true)
        assertEquals(HandwritingModelStatus.NotInstalled, manager.getCachedStatus(HandwritingLanguage.ENGLISH))
    }

    @Test
    fun `delete failure maps to Error with DELETE kind`() {
        val gateway = FakeRemoteModelGateway().apply {
            downloaded.add(HandwritingLanguage.BURMESE)
            failNextDelete = RuntimeException("Delete failed")
        }
        val manager = DefaultHandwritingModelManager(gateway)

        manager.delete(HandwritingLanguage.BURMESE)
        val status = manager.getCachedStatus(HandwritingLanguage.BURMESE)
        assertTrue(status is HandwritingModelStatus.Error)
        assertEquals(HandwritingModelErrorKind.DELETE, (status as HandwritingModelStatus.Error).kind)
    }

    @Test
    fun `Japanese handwriting model downloads and deletes cleanly`() {
        val gateway = FakeRemoteModelGateway()
        val manager = DefaultHandwritingModelManager(
            gateway = gateway,
            diskSizeCalculator = { 20_480_000L },
        )

        manager.checkStatus(HandwritingLanguage.JAPANESE)
        assertEquals(HandwritingModelStatus.NotInstalled, manager.getCachedStatus(HandwritingLanguage.JAPANESE))

        manager.download(HandwritingLanguage.JAPANESE)
        assertEquals(
            HandwritingModelStatus.Installed(sizeBytes = 20_480_000L),
            manager.getCachedStatus(HandwritingLanguage.JAPANESE),
        )

        manager.delete(HandwritingLanguage.JAPANESE)
        assertEquals(HandwritingModelStatus.NotInstalled, manager.getCachedStatus(HandwritingLanguage.JAPANESE))
    }
}
