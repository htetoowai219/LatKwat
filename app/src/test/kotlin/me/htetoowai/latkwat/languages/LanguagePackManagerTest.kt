package me.htetoowai.latkwat.languages

import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import me.htetoowai.latkwat.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class LanguagePackManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `default catalog exposes bundled English and Burmese plus Japanese downloadable`() {
        val manager = DefaultLanguagePackManager(storage = LanguagePackStorage(tempFolder.newFolder("packs")))
        val items = manager.items.value

        val en = items.first { it.manifest.id == "en" }
        val my = items.first { it.manifest.id == "my" }
        val ja = items.first { it.manifest.id == "ja" }

        assertEquals(LanguagePackStatus.Bundled, en.status)
        assertEquals(LanguagePackStatus.Bundled, my.status)
        assertEquals("မြန်မာ", my.manifest.nativeName)
        assertEquals(LanguagePackStatus.Available, ja.status)
        assertEquals("日本語", ja.manifest.nativeName)
        assertEquals(DefaultLanguagePackManager.JA_DICT_PAYLOAD_FILE_NAME, ja.manifest.payloadFileName)
        assertEquals(DefaultLanguagePackManager.JA_DICT_DOWNLOAD_URL, ja.manifest.downloadUrl)
        assertEquals(
            "${BuildConfig.PROXY_BASE_URL.trimEnd('/')}/download/dict-ja-v1/ja_kanji_v1.db.gz",
            ja.manifest.downloadUrl,
        )
        assertFalse(ja.manifest.downloadUrl!!.contains("github.com"))
        assertTrue(ja.manifest.isGzipped)
    }

    @Test
    fun `buildProxyDownloadUrl trims trailing slashes cleanly`() {
        assertEquals(
            "https://dl.htetoowai.me/download/dict-ja-v1/ja_kanji_v1.db.gz",
            DefaultLanguagePackManager.buildProxyDownloadUrl(
                baseUrl = "https://dl.htetoowai.me///",
                tag = "dict-ja-v1",
                assetFileName = "ja_kanji_v1.db.gz",
            ),
        )
    }

    @Test
    fun `manifest codec round-trips UTF-8 metadata and legacy manifests cleanly`() {
        val entry = LanguagePackManifestEntry(
            id = "ja",
            displayName = "Japanese",
            nativeName = "日本語",
            localeTag = "ja_JP",
            version = 2,
            estimatedSizeMb = 12,
            source = LanguagePackSource.DOWNLOADABLE,
            payloadFileName = "ja_kanji.db",
            isComingSoon = false,
            downloadUrl = "https://github.com/htetoowai219/LatKwat/releases/download/dict-ja-v1/ja_kanji_v1.db.gz",
            sha256 = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
            isGzipped = true,
        )

        val encoded = LanguagePackManifestCodec.encode(entry)
        val decoded = LanguagePackManifestCodec.decode(encoded)

        assertNotNull(decoded)
        assertEquals(entry, decoded)

        // Legacy manifest JSON without downloadUrl / sha256 / isGzipped defaults cleanly.
        val legacyJson = """{"id":"ja","displayName":"Japanese","nativeName":"日本語","localeTag":"ja_JP","version":1,"estimatedSizeMb":12,"source":"DOWNLOADABLE","payloadFileName":"ja_pack.bin","isComingSoon":false}"""
        val legacyDecoded = LanguagePackManifestCodec.decode(legacyJson)
        assertNotNull(legacyDecoded)
        assertEquals(null, legacyDecoded!!.downloadUrl)
        assertEquals(null, legacyDecoded.sha256)
        assertFalse(legacyDecoded.isGzipped)
    }

    @Test
    fun `storage rejects path-traversal pack ids and supports atomic save, sizing, and delete`() {
        val root = tempFolder.newFolder("packs")
        val storage = LanguagePackStorage(root)

        val traversalIds = listOf("../escape", "", "sub/dir", "upperCase", "dot.id")
        for (badId in traversalIds) {
            var threw = false
            try {
                storage.packDir(badId)
            } catch (_: IllegalArgumentException) {
                threw = true
            }
            assertTrue("Expected packId '$badId' to throw IllegalArgumentException", threw)
        }

        val entry = LanguagePackManifestEntry(
            id = "th",
            displayName = "Thai",
            nativeName = "ไทย",
            localeTag = "th_TH",
            version = 1,
            estimatedSizeMb = 5,
            source = LanguagePackSource.DOWNLOADABLE,
            payloadFileName = "th_pack.bin",
        )
        val payload = ByteArray(2048) { 0x42 }
        val totalBytes = storage.savePack(entry, payload)

        assertTrue(totalBytes > payload.size)
        assertTrue(storage.isPackInstalled("th"))
        assertEquals(listOf(entry), storage.readInstalledManifests())
        assertTrue(storage.deletePack("th"))
        assertFalse(storage.isPackInstalled("th"))
        assertFalse(File(root, "th").exists())
    }

    @Test
    fun `manager downloads, reloads, deletes downloadable pack and refuses deleting bundled packs`() = runTest {
        val root = tempFolder.newFolder("packs")
        val thEntry = LanguagePackManifestEntry(
            id = "th",
            displayName = "Thai",
            nativeName = "ไทย",
            localeTag = "th_TH",
            version = 1,
            estimatedSizeMb = 5,
            source = LanguagePackSource.DOWNLOADABLE,
            payloadFileName = "th_pack.bin",
        )
        val catalog = DefaultLanguagePackManager.DefaultCatalog + thEntry

        val downloader = LanguagePackDownloader { _, onProgress ->
            onProgress(50)
            onProgress(100)
            Result.success(ByteArray(1024) { 1 })
        }

        val testDispatcher = UnconfinedTestDispatcher(testScheduler)
        val manager1 = DefaultLanguagePackManager(
            storage = LanguagePackStorage(root),
            catalog = catalog,
            downloader = downloader,
            ioDispatcher = testDispatcher,
        )
        manager1.refresh()
        assertEquals(LanguagePackStatus.Available, manager1.items.value.first { it.manifest.id == "th" }.status)

        manager1.downloadPack("th")
        val installedStatus = manager1.items.value.first { it.manifest.id == "th" }.status
        assertTrue(installedStatus is LanguagePackStatus.Installed)

        // New manager instance backed by the same directory restores Installed state on refresh().
        val manager2 = DefaultLanguagePackManager(
            storage = LanguagePackStorage(root),
            catalog = catalog,
            downloader = downloader,
            ioDispatcher = testDispatcher,
        )
        manager2.refresh()
        assertTrue(manager2.items.value.first { it.manifest.id == "th" }.status is LanguagePackStatus.Installed)

        // Bundled packs cannot be deleted.
        assertFalse(manager2.deletePack("en"))
        assertEquals(LanguagePackStatus.Bundled, manager2.items.value.first { it.manifest.id == "en" }.status)

        // Downloadable pack deletion transitions back to Available.
        assertTrue(manager2.deletePack("th"))
        assertEquals(LanguagePackStatus.Available, manager2.items.value.first { it.manifest.id == "th" }.status)
    }

    @Test
    fun `failed download transitions item to Error status cleanly`() = runTest {
        val root = tempFolder.newFolder("packs")
        val thEntry = LanguagePackManifestEntry(
            id = "th",
            displayName = "Thai",
            nativeName = "ไทย",
            localeTag = "th_TH",
            version = 1,
            estimatedSizeMb = 5,
            source = LanguagePackSource.DOWNLOADABLE,
        )
        val manager = DefaultLanguagePackManager(
            storage = LanguagePackStorage(root),
            catalog = listOf(thEntry),
            downloader = LanguagePackDownloader { _, _ ->
                Result.failure(IllegalStateException("Network timeout"))
            },
            ioDispatcher = UnconfinedTestDispatcher(testScheduler),
        )

        manager.downloadPack("th")
        val status = manager.items.value.first { it.manifest.id == "th" }.status
        assertEquals(LanguagePackStatus.Error("Network timeout"), status)
    }

    @Test
    fun `corrupt or mismatched manifests on disk are ignored and extra packs can be deleted`() = runTest {
        val root = tempFolder.newFolder("packs")
        val storage = LanguagePackStorage(root)

        // Mismatched id != dir.name
        val badIdDir = File(root, "corrupt").apply { mkdirs() }
        File(badIdDir, "pack.bin").writeBytes(ByteArray(32))
        File(badIdDir, "manifest.json").writeText(
            LanguagePackManifestCodec.encode(
                LanguagePackManifestEntry(
                    id = "../escape",
                    displayName = "Bad",
                    nativeName = "Bad",
                    localeTag = "xx",
                    version = 1,
                    estimatedSizeMb = 1,
                    source = LanguagePackSource.DOWNLOADABLE,
                ),
            ),
        )

        // Valid extra non-catalog pack ("vi")
        val viEntry = LanguagePackManifestEntry(
            id = "vi",
            displayName = "Vietnamese",
            nativeName = "Tiếng Việt",
            localeTag = "vi_VN",
            version = 1,
            estimatedSizeMb = 4,
            source = LanguagePackSource.DOWNLOADABLE,
            payloadFileName = "vi.bin",
        )
        storage.savePack(viEntry, ByteArray(128))

        val manager = DefaultLanguagePackManager(
            storage = storage,
            catalog = DefaultLanguagePackManager.DefaultCatalog,
            ioDispatcher = UnconfinedTestDispatcher(testScheduler),
        )
        manager.refresh()

        assertFalse(manager.items.value.any { it.manifest.id == "corrupt" || it.manifest.id == "../escape" })
        val viItem = manager.items.value.firstOrNull { it.manifest.id == "vi" }
        assertNotNull(viItem)
        assertTrue(viItem!!.status is LanguagePackStatus.Installed)

        // Extra on-disk pack is deletable.
        assertTrue(manager.deletePack("vi"))
        assertFalse(manager.items.value.any { it.manifest.id == "vi" })
    }

    @Test
    fun `storage write failure transitions download to Error and refresh preserves active download`() = runTest {
        val root = tempFolder.newFolder("packs")
        val thEntry = LanguagePackManifestEntry(
            id = "th",
            displayName = "Thai",
            nativeName = "ไทย",
            localeTag = "th_TH",
            version = 1,
            estimatedSizeMb = 5,
            source = LanguagePackSource.DOWNLOADABLE,
            payloadFileName = "../illegal.bin",
        )
        val managerWithBadSave = DefaultLanguagePackManager(
            storage = LanguagePackStorage(root),
            catalog = listOf(thEntry),
            downloader = LanguagePackDownloader { _, _ -> Result.success(ByteArray(16)) },
            ioDispatcher = UnconfinedTestDispatcher(testScheduler),
        )

        managerWithBadSave.downloadPack("th")
        val saveFailedStatus = managerWithBadSave.items.value.first { it.manifest.id == "th" }.status
        assertTrue(saveFailedStatus is LanguagePackStatus.Error)

        val validEntry = thEntry.copy(payloadFileName = "th.bin")
        val gate = CompletableDeferred<Unit>()
        val testDispatcher = UnconfinedTestDispatcher(testScheduler)
        val manager = DefaultLanguagePackManager(
            storage = LanguagePackStorage(root),
            catalog = listOf(validEntry),
            downloader = LanguagePackDownloader { _, onProgress ->
                onProgress(25)
                gate.await()
                Result.success(ByteArray(64))
            },
            ioDispatcher = testDispatcher,
        )

        val job = launch(testDispatcher) { manager.downloadPack("th") }
        assertEquals(
            LanguagePackStatus.Downloading(progressPercent = 25),
            manager.items.value.first { it.manifest.id == "th" }.status,
        )
        manager.refresh()
        assertEquals(
            LanguagePackStatus.Downloading(progressPercent = 25),
            manager.items.value.first { it.manifest.id == "th" }.status,
        )

        // Cancellation cleans Downloading state and propagates CancellationException cleanly.
        job.cancel(CancellationException("user cancelled"))
        job.join()
        assertEquals(
            LanguagePackStatus.Available,
            manager.items.value.first { it.manifest.id == "th" }.status,
        )
    }

    @Test
    fun `japanese catalog pack installs ja_kanji db, persists across refresh, and deletes cleanly`() = runTest {
        val root = tempFolder.newFolder("packs_ja")
        val storage = LanguagePackStorage(root)
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val downloader = LanguagePackDownloader { _, _ ->
            Result.success("SQLite format 3\u0000fixture".toByteArray(Charsets.US_ASCII))
        }

        val manager1 = DefaultLanguagePackManager(
            storage = storage,
            catalog = DefaultLanguagePackManager.DefaultCatalog,
            downloader = downloader,
            ioDispatcher = dispatcher,
        )
        manager1.refresh()
        assertEquals(LanguagePackStatus.Available, manager1.items.value.first { it.manifest.id == "ja" }.status)
        assertEquals(null, storage.packPayloadFile("ja"))

        manager1.downloadPack("ja")
        val installed = manager1.items.value.first { it.manifest.id == "ja" }.status
        assertTrue(installed is LanguagePackStatus.Installed)
        val payloadFile = storage.packPayloadFile("ja")
        assertNotNull(payloadFile)
        assertEquals(DefaultLanguagePackManager.JA_DICT_PAYLOAD_FILE_NAME, payloadFile!!.name)

        // Fresh manager restores Installed status from disk.
        val manager2 = DefaultLanguagePackManager(
            storage = storage,
            catalog = DefaultLanguagePackManager.DefaultCatalog,
            downloader = downloader,
            ioDispatcher = dispatcher,
        )
        manager2.refresh()
        assertTrue(manager2.items.value.first { it.manifest.id == "ja" }.status is LanguagePackStatus.Installed)

        // Deleting removes ja_kanji.db and returns status to Available.
        assertTrue(manager2.deletePack("ja"))
        assertEquals(LanguagePackStatus.Available, manager2.items.value.first { it.manifest.id == "ja" }.status)
        assertEquals(null, storage.packPayloadFile("ja"))
    }

    @Test
    fun `rejects dot payloadFileName and preserves Installed across concurrent refresh`() = runTest {
        val root = tempFolder.newFolder("packs_race")
        val storage = LanguagePackStorage(root)
        val dotEntry = DefaultLanguagePackManager.DefaultCatalog.first { it.id == "ja" }
            .copy(payloadFileName = ".")
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val failManager = DefaultLanguagePackManager(
            storage = storage,
            catalog = listOf(dotEntry),
            downloader = LanguagePackDownloader { _, _ -> Result.success(ByteArray(8)) },
            ioDispatcher = dispatcher,
        )
        failManager.downloadPack("ja")
        assertTrue(failManager.items.value.first { it.manifest.id == "ja" }.status is LanguagePackStatus.Error)

        val saveGate = CompletableDeferred<Unit>()
        val manager = DefaultLanguagePackManager(
            storage = storage,
            catalog = DefaultLanguagePackManager.DefaultCatalog,
            downloader = LanguagePackDownloader { _, _ ->
                saveGate.await()
                Result.success("SQLite format 3\u0000fixture".toByteArray(Charsets.US_ASCII))
            },
            ioDispatcher = dispatcher,
        )

        val downloadJob = launch(dispatcher) { manager.downloadPack("ja") }
        val refreshJob = launch(dispatcher) { manager.refresh() }
        saveGate.complete(Unit)
        downloadJob.join()
        refreshJob.join()

        val status = manager.items.value.first { it.manifest.id == "ja" }.status
        assertTrue("Expected Installed, got $status", status is LanguagePackStatus.Installed)
    }

    @Test
    fun `DefaultCatalog marks Korean bundled active and keeps Chinese as Coming Soon`() = runTest {
        val root = tempFolder.newFolder("packs_teasers")
        val manager = DefaultLanguagePackManager(
            storage = LanguagePackStorage(root),
            ioDispatcher = UnconfinedTestDispatcher(testScheduler),
        )
        val items = manager.items.value.associateBy { it.manifest.id }
        val ko = items["ko"]
        val zh = items["zh"]
        assertFalse(ko?.manifest?.isComingSoon == true)
        assertEquals(LanguagePackSource.BUNDLED, ko?.manifest?.source)
        assertEquals(LanguagePackStatus.Bundled, ko?.status)
        assertTrue(zh?.manifest?.isComingSoon == true)
        assertEquals(LanguagePackStatus.ComingSoon, zh?.status)
    }
}
