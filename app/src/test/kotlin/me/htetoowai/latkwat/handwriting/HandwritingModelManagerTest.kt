package me.htetoowai.latkwat.handwriting

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HandwritingModelManagerTest {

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
    fun `explicit download transitions NotInstalled to Downloading to Installed and notifies listeners`() {
        val gateway = FakeRemoteModelGateway().apply { deferDownloadCompletion = true }
        val manager = DefaultHandwritingModelManager(gateway)
        val events = mutableListOf<Pair<HandwritingLanguage, HandwritingModelStatus>>()
        manager.addListener { lang, status -> events.add(lang to status) }

        manager.checkStatus(HandwritingLanguage.BURMESE)
        manager.download(HandwritingLanguage.BURMESE)
        // Duplicate download tap while already downloading is deduplicated.
        manager.download(HandwritingLanguage.BURMESE)

        assertEquals(1, gateway.downloadCount)
        assertEquals(HandwritingModelStatus.Downloading, manager.getCachedStatus(HandwritingLanguage.BURMESE))

        gateway.pendingDownloadSuccess!!.invoke()
        assertEquals(HandwritingModelStatus.Installed, manager.getCachedStatus(HandwritingLanguage.BURMESE))
        assertEquals(
            listOf(
                HandwritingLanguage.BURMESE to HandwritingModelStatus.NotInstalled,
                HandwritingLanguage.BURMESE to HandwritingModelStatus.Downloading,
                HandwritingLanguage.BURMESE to HandwritingModelStatus.Installed,
            ),
            events,
        )
    }

    @Test
    fun `download failure transitions to Error and allows explicit retry`() {
        val gateway = FakeRemoteModelGateway().apply { deferDownloadCompletion = true }
        val manager = DefaultHandwritingModelManager(gateway)

        manager.download(HandwritingLanguage.ENGLISH)
        gateway.pendingDownloadFailure!!.invoke(RuntimeException("Offline"))
        assertTrue(manager.getCachedStatus(HandwritingLanguage.ENGLISH) is HandwritingModelStatus.Error)

        gateway.deferDownloadCompletion = false
        manager.download(HandwritingLanguage.ENGLISH)
        assertEquals(2, gateway.downloadCount)
        assertEquals(HandwritingModelStatus.Installed, manager.getCachedStatus(HandwritingLanguage.ENGLISH))
    }

    @Test
    fun `delete transitions Installed back to NotInstalled`() {
        val gateway = FakeRemoteModelGateway().apply {
            downloaded.add(HandwritingLanguage.ENGLISH)
        }
        val manager = DefaultHandwritingModelManager(gateway)

        manager.checkStatus(HandwritingLanguage.ENGLISH)
        assertEquals(HandwritingModelStatus.Installed, manager.getCachedStatus(HandwritingLanguage.ENGLISH))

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
}
