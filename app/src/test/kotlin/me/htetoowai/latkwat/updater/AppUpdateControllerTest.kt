package me.htetoowai.latkwat.updater

import android.content.Intent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import me.htetoowai.latkwat.handwriting.NetworkConnectivityChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class AppUpdateControllerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `launch cleans stale cache once, checks within 24h throttle, and skips silent offline without burning throttle`() = runTest {
        val cacheUpdatesDir = tempFolder.newFolder("updates")
        val stalePart = File(cacheUpdatesDir, "latkwat-update.apk.part").apply { writeText("stale") }
        val staleApk = File(cacheUpdatesDir, "latkwat-update.apk").apply { writeText("old-apk") }

        val fakeThrottle = InMemoryThrottleStore()
        var connected = false
        val fetchCount = AtomicInteger(0)
        val release = sampleAvailableRelease()

        val client = object : ReleaseCheckClient {
            override suspend fun fetchLatest(currentVersionName: String): LatestReleaseCheckResult {
                fetchCount.incrementAndGet()
                return if (!connected) {
                    LatestReleaseCheckResult.Offline
                } else {
                    LatestReleaseCheckResult.UpdateAvailable(release)
                }
            }
        }
        val installer = FakeApkInstallLauncher(cacheUpdatesDir)
        val controller = AppUpdateController(
            currentVersionName = "0.4.0",
            releaseCheckClient = client,
            throttleStore = fakeThrottle,
            apkDownloader = NoOpApkDownloader(),
            apkInstaller = installer,
            ioDispatcher = UnconfinedTestDispatcher(testScheduler),
            controllerScope = backgroundScope,
        )

        controller.cleanStaleApksOnce()
        assertFalse(stalePart.exists())
        assertFalse(staleApk.exists())

        // Offline launch check fails silently and leaves throttle unset.
        controller.checkForUpdatesIfDue()
        assertEquals(1, fetchCount.get())
        assertEquals(0L, fakeThrottle.lastCheckedMs)
        assertNull(controller.uiState.value.availableRelease)

        // Back online: launch check runs, surfaces banner, and records throttle timestamp.
        connected = true
        controller.checkForUpdatesIfDue()
        assertEquals(2, fetchCount.get())
        assertTrue(fakeThrottle.lastCheckedMs > 0L)
        assertEquals("v0.4.1", controller.uiState.value.availableRelease?.tagName)
        assertTrue(controller.uiState.value.showBanner)

        // Next due check within 24h is throttled.
        controller.checkForUpdatesIfDue()
        assertEquals(2, fetchCount.get())

        // Banner dismiss hides for session while retaining availableRelease.
        controller.dismissBannerForSession()
        assertFalse(controller.uiState.value.showBanner)
        assertNotNull(controller.uiState.value.availableRelease)
    }

    @Test
    fun `manual check bypasses 24h throttle and opens dialog when release exists`() = runTest {
        val cacheDir = tempFolder.newFolder("manual_updates")
        val fakeThrottle = InMemoryThrottleStore(lastCheckedMs = 1_000_000L, checkDue = false)
        val release = sampleAvailableRelease()
        var resultToReturn: LatestReleaseCheckResult = LatestReleaseCheckResult.Offline

        val controller = AppUpdateController(
            currentVersionName = "0.4.0",
            releaseCheckClient = object : ReleaseCheckClient {
                override suspend fun fetchLatest(currentVersionName: String) = resultToReturn
            },
            throttleStore = fakeThrottle,
            apkDownloader = NoOpApkDownloader(),
            apkInstaller = FakeApkInstallLauncher(cacheDir),
            ioDispatcher = UnconfinedTestDispatcher(testScheduler),
            controllerScope = backgroundScope,
        )

        controller.runManualCheck()
        val offlineStatus = controller.uiState.value.manualCheckStatus
        assertTrue(offlineStatus is ManualCheckStatus.Error)
        assertEquals(UpdateErrorKind.OFFLINE, (offlineStatus as ManualCheckStatus.Error).kind)

        resultToReturn = LatestReleaseCheckResult.UpdateAvailable(release)
        controller.runManualCheck()
        assertEquals(ManualCheckStatus.UpdateFound("v0.4.1"), controller.uiState.value.manualCheckStatus)
        assertTrue(controller.uiState.value.showDialog)
        assertTrue(controller.uiState.value.showBanner)
    }

    @Test
    fun `streams real HTTP download from proxy, validates ZIP header, pauses for install permission, and resumes installer`() = runBlocking {
        val updatesDir = tempFolder.newFolder("http_updates")
        val fakeApkBytes = byteArrayOf(0x50, 0x4B, 0x03, 0x04) + ByteArray(90_000) { (it % 71).toByte() }
        val latestJson = """
            {
              "tag_name": "v0.4.1",
              "name": "LatKwat v0.4.1",
              "draft": false,
              "prerelease": false,
              "body": "Installer test release",
              "assets": [
                {
                  "name": "LatKwat-0.4.1-release.apk",
                  "size": ${fakeApkBytes.size}
                }
              ]
            }
        """.trimIndent()

        LoopbackHttpServer(
            routes = mapOf(
                "/latest" to { HttpStubResponse(200, "application/json", latestJson.toByteArray(Charsets.UTF_8)) },
                "/download/v0.4.1/LatKwat-0.4.1-release.apk" to {
                    HttpStubResponse(200, "application/vnd.android.package-archive", fakeApkBytes)
                },
            ),
        ).use { server ->
            val connectivity = NetworkConnectivityChecker { true }
            val verifier = object : ApkPackageVerifier {
                override fun verify(apkFile: File): Boolean =
                    AndroidApkPackageVerifier.isValidZipSizedFile(apkFile)
            }
            val checkClient = ProxyReleaseCheckClient(
                proxyBaseUrl = server.baseUrl,
                connectivityChecker = connectivity,
                ioDispatcher = Dispatchers.IO,
                allowInsecureLocalhostForTest = true,
            )
            val downloader = ProxyApkUpdateDownloader(
                connectivityChecker = connectivity,
                verifier = verifier,
                ioDispatcher = Dispatchers.IO,
                allowInsecureLocalhostForTest = true,
            )
            val installer = FakeApkInstallLauncher(updatesDir).apply {
                allowUnknownSources = false
            }
            val controller = AppUpdateController(
                currentVersionName = "0.4.0",
                releaseCheckClient = checkClient,
                throttleStore = InMemoryThrottleStore(),
                apkDownloader = downloader,
                apkInstaller = installer,
                ioDispatcher = Dispatchers.IO,
            )

            controller.runManualCheck()
            val available = controller.uiState.value.availableRelease
            assertNotNull(available)

            controller.runDownloadAndInstall(available!!)
            assertTrue(installer.targetApkFile().isFile)
            assertEquals(fakeApkBytes.size.toLong(), installer.targetApkFile().length())

            // Without permission, pauses in NeedsInstallPermission and opens Unknown Sources settings.
            assertTrue(controller.uiState.value.installPhase is UpdateInstallPhase.NeedsInstallPermission)
            assertTrue(installer.unknownSourcesOpened)
            assertFalse(installer.apkInstallLaunched)

            // User grants permission and returns to SettingsActivity -> resumes FileProvider installer automatically.
            installer.allowUnknownSources = true
            controller.onReturnFromInstallPermission()
            assertTrue(controller.uiState.value.installPhase is UpdateInstallPhase.ReadyToInstall)
            assertTrue(installer.apkInstallLaunched)
            assertEquals(installer.targetApkFile(), installer.launchedApkFile)
        }
    }

    @Test
    fun `rejects non-ZIP corrupt payload and removes part file`() = runBlocking {
        val updatesDir = tempFolder.newFolder("corrupt_updates")
        val corruptBytes = "<html>404 not an apk</html>".toByteArray(Charsets.UTF_8)

        LoopbackHttpServer(
            routes = mapOf(
                "/download/v0.4.1/bad.apk" to {
                    HttpStubResponse(200, "application/octet-stream", corruptBytes)
                },
            ),
        ).use { server ->
            val connectivity = NetworkConnectivityChecker { true }
            val verifier = object : ApkPackageVerifier {
                override fun verify(apkFile: File): Boolean =
                    AndroidApkPackageVerifier.isValidZipSizedFile(apkFile)
            }
            val downloader = ProxyApkUpdateDownloader(
                connectivityChecker = connectivity,
                verifier = verifier,
                ioDispatcher = Dispatchers.IO,
                allowInsecureLocalhostForTest = true,
            )
            val installer = FakeApkInstallLauncher(updatesDir)
            val controller = AppUpdateController(
                currentVersionName = "0.4.0",
                releaseCheckClient = object : ReleaseCheckClient {
                    override suspend fun fetchLatest(currentVersionName: String) = LatestReleaseCheckResult.UpToDate
                },
                throttleStore = InMemoryThrottleStore(),
                apkDownloader = downloader,
                apkInstaller = installer,
                ioDispatcher = Dispatchers.IO,
            )

            val release = sampleAvailableRelease(downloadUrl = "${server.baseUrl}/download/v0.4.1/bad.apk")
            controller.runDownloadAndInstall(release)

            val phase = controller.uiState.value.installPhase
            assertTrue(phase is UpdateInstallPhase.Error)
            assertEquals(UpdateErrorKind.INVALID_APK, (phase as UpdateInstallPhase.Error).kind)
            assertFalse(installer.targetApkFile().exists())
            assertFalse(File(updatesDir, "${installer.targetApkFile().name}.part").exists())
        }
    }

    @Test
    fun `runManualCheck resets ReadyToInstall phase when a newer release tag is found`() = runTest {
        val cacheDir = tempFolder.newFolder("manual_reset_updates")
        val oldRelease = sampleAvailableRelease() // v0.4.1
        val newerRelease = AvailableRelease(
            tagName = "v0.4.2",
            version = ReleaseVersion(0, 4, 2),
            title = "LatKwat v0.4.2",
            releaseNotes = "Newer",
            apkAssetName = "LatKwat-0.4.2-release.apk",
            apkSizeBytes = 10_000_000L,
            downloadUrl = "https://latkwat-proxy.latkwat-proxy.workers.dev/download/v0.4.2/LatKwat-0.4.2-release.apk",
        )
        var nextResult: LatestReleaseCheckResult = LatestReleaseCheckResult.UpdateAvailable(oldRelease)

        val installer = FakeApkInstallLauncher(cacheDir)
        val cachedApk = installer.targetApkFile().apply { writeText("old-apk") }
        val downloader = object : ApkUpdateDownloader {
            override suspend fun downloadApk(
                release: AvailableRelease,
                destinationFile: File,
                onProgress: (bytesRead: Long, totalBytes: Long?, percent: Int?) -> Unit,
            ): ApkDownloadResult = ApkDownloadResult.Success(cachedApk)
        }
        val controller = AppUpdateController(
            currentVersionName = "0.4.0",
            releaseCheckClient = object : ReleaseCheckClient {
                override suspend fun fetchLatest(currentVersionName: String) = nextResult
            },
            throttleStore = InMemoryThrottleStore(checkDue = false),
            apkDownloader = downloader,
            apkInstaller = installer,
            ioDispatcher = UnconfinedTestDispatcher(testScheduler),
            controllerScope = backgroundScope,
        )

        controller.runManualCheck()
        controller.runDownloadAndInstall(oldRelease)
        assertTrue(controller.uiState.value.installPhase is UpdateInstallPhase.ReadyToInstall)

        nextResult = LatestReleaseCheckResult.UpdateAvailable(newerRelease)
        controller.runManualCheck()
        assertEquals("v0.4.2", controller.uiState.value.availableRelease?.tagName)
        assertEquals(UpdateInstallPhase.Idle, controller.uiState.value.installPhase)
    }

    @Test
    fun `cancelDownload cleans stale files inside downloadMutex before retry starts`() = runTest {
        val cacheDir = tempFolder.newFolder("cancel_retry_updates")
        val events = mutableListOf<String>()
        val firstDownloadStarted = CompletableDeferred<Unit>()
        val firstDownloadGate = CompletableDeferred<Unit>()
        val secondApk = File(cacheDir, "latkwat-update.apk")

        val installer = object : FakeApkInstallLauncher(cacheDir) {
            override fun cleanStaleUpdateApks() {
                events.add("clean")
                super.cleanStaleUpdateApks()
            }
        }
        var callIndex = 0
        val downloader = object : ApkUpdateDownloader {
            override suspend fun downloadApk(
                release: AvailableRelease,
                destinationFile: File,
                onProgress: (bytesRead: Long, totalBytes: Long?, percent: Int?) -> Unit,
            ): ApkDownloadResult {
                val idx = ++callIndex
                events.add("start-$idx")
                if (idx == 1) {
                    firstDownloadStarted.complete(Unit)
                    try {
                        firstDownloadGate.await()
                    } catch (ce: CancellationException) {
                        throw ce
                    }
                }
                destinationFile.writeText("apk-payload")
                events.add("finish-$idx")
                return ApkDownloadResult.Success(destinationFile)
            }
        }
        val controller = AppUpdateController(
            currentVersionName = "0.4.0",
            releaseCheckClient = object : ReleaseCheckClient {
                override suspend fun fetchLatest(currentVersionName: String) =
                    LatestReleaseCheckResult.UpdateAvailable(sampleAvailableRelease())
            },
            throttleStore = InMemoryThrottleStore(checkDue = false),
            apkDownloader = downloader,
            apkInstaller = installer,
            ioDispatcher = UnconfinedTestDispatcher(testScheduler),
            controllerScope = backgroundScope,
        )

        controller.runManualCheck()
        controller.startDownloadAndInstall()
        firstDownloadStarted.await()

        controller.cancelDownload()
        controller.startDownloadAndInstall()
        runCurrent()

        assertEquals(listOf("start-1", "clean", "start-2", "finish-2"), events)
        assertTrue(secondApk.isFile)
    }

    private fun sampleAvailableRelease(
        downloadUrl: String = "https://latkwat-proxy.latkwat-proxy.workers.dev/download/v0.4.1/LatKwat-0.4.1-release.apk",
    ) = AvailableRelease(
        tagName = "v0.4.1",
        version = ReleaseVersion(0, 4, 1),
        title = "LatKwat v0.4.1",
        releaseNotes = "Tester fixes",
        apkAssetName = "LatKwat-0.4.1-release.apk",
        apkSizeBytes = 10_000_000L,
        downloadUrl = downloadUrl,
    )

    private class InMemoryThrottleStore(
        var lastCheckedMs: Long = 0L,
        var checkDue: Boolean = true,
    ) : UpdateThrottleStore {
        override suspend fun isCheckDue(): Boolean = checkDue
        override suspend fun recordCheckCompleted() {
            lastCheckedMs = 1_700_000_000_000L
            checkDue = false
        }
        override suspend fun getLastCheckedEpochMs(): Long = lastCheckedMs
    }

    private class NoOpApkDownloader : ApkUpdateDownloader {
        override suspend fun downloadApk(
            release: AvailableRelease,
            destinationFile: File,
            onProgress: (bytesRead: Long, totalBytes: Long?, percent: Int?) -> Unit,
        ): ApkDownloadResult = ApkDownloadResult.Failed("Unused")
    }

    private open class FakeApkInstallLauncher(
        private val updatesDir: File,
    ) : ApkInstallLauncher {
        var allowUnknownSources: Boolean = true
        var unknownSourcesOpened: Boolean = false
        var apkInstallLaunched: Boolean = false
        var launchedApkFile: File? = null

        override fun canRequestPackageInstalls(): Boolean = allowUnknownSources
        override fun buildUnknownSourcesSettingsIntent(): Intent = Intent("TEST_UNKNOWN_SOURCES")
        override fun launchUnknownSourcesSettings(): Boolean {
            unknownSourcesOpened = true
            return true
        }
        override fun launchApkInstaller(apkFile: File): Boolean {
            apkInstallLaunched = true
            launchedApkFile = apkFile
            return true
        }
        override fun targetApkFile(): File = File(updatesDir, "latkwat-update.apk")
        override open fun cleanStaleUpdateApks() {
            updatesDir.listFiles()?.forEach { it.deleteRecursively() }
        }
    }

    private data class HttpStubResponse(
        val statusCode: Int,
        val contentType: String,
        val body: ByteArray,
    )

    private class LoopbackHttpServer(
        private val routes: Map<String, () -> HttpStubResponse>,
    ) : Closeable {
        private val serverSocket = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))
        private val running = AtomicBoolean(true)
        private val thread = Thread {
            while (running.get()) {
                val socket = runCatching { serverSocket.accept() }.getOrNull() ?: break
                handleSocket(socket)
            }
        }.apply {
            isDaemon = true
            start()
        }

        val baseUrl: String = "http://127.0.0.1:${serverSocket.localPort}"

        private fun handleSocket(socket: Socket) {
            socket.use { client ->
                val reader = client.getInputStream().bufferedReader(Charsets.US_ASCII)
                val requestLine = reader.readLine() ?: return
                val path = requestLine.split(' ').getOrNull(1).orEmpty()
                while (true) {
                    val headerLine = reader.readLine() ?: break
                    if (headerLine.isEmpty()) break
                }
                val response = routes[path]?.invoke()
                    ?: HttpStubResponse(404, "text/plain", ByteArray(0))
                val out = ByteArrayOutputStream()
                val statusText = if (response.statusCode == 200) "OK" else "Not Found"
                val header = buildString {
                    append("HTTP/1.1 ${response.statusCode} $statusText\r\n")
                    append("Content-Type: ${response.contentType}\r\n")
                    append("Content-Length: ${response.body.size}\r\n")
                    append("Connection: close\r\n\r\n")
                }.toByteArray(Charsets.US_ASCII)
                out.write(header)
                out.write(response.body)
                client.getOutputStream().write(out.toByteArray())
                client.getOutputStream().flush()
            }
        }

        override fun close() {
            running.set(false)
            runCatching { serverSocket.close() }
            runCatching { thread.join(500) }
        }
    }
}
