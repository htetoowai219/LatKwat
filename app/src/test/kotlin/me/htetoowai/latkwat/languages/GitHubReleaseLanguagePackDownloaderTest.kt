package me.htetoowai.latkwat.languages

import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.GZIPOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import me.htetoowai.latkwat.core.EditorContext
import me.htetoowai.latkwat.core.EngineKeyEvent
import me.htetoowai.latkwat.core.InputAction
import me.htetoowai.latkwat.core.InputBufferContext
import me.htetoowai.latkwat.core.KeyCodes
import me.htetoowai.latkwat.core.KeyboardState
import me.htetoowai.latkwat.engine.ja.JapaneseEngine
import me.htetoowai.latkwat.engine.ja.KanjiDictionaryEntry
import me.htetoowai.latkwat.engine.ja.MozcKanaCandidateProvider
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GitHubReleaseLanguagePackDownloaderTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `downloads gzipped payload across redirect with progress, sha256, and SQLite header validation`() = runBlocking {
        val rawPayload = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII) + ByteArray(8192) { (it % 97).toByte() }
        val gzipPayload = gzipBytes(rawPayload)
        val expectedSha = sha256Hex(rawPayload)
        val progressEvents = mutableListOf<Int?>()

        LocalHttpTestServer(
            routes = mapOf(
                "/release/ja_kanji_v1.db.gz" to {
                    TestHttpResponse(
                        statusCode = 302,
                        statusText = "Found",
                        headers = mapOf("Location" to "/cdn/ja_kanji_v1.db.gz"),
                    )
                },
                "/cdn/ja_kanji_v1.db.gz" to {
                    TestHttpResponse(
                        statusCode = 200,
                        statusText = "OK",
                        body = gzipPayload,
                    )
                },
            ),
        ).use { server ->
            val targetFile = File(tempFolder.newFolder("dl"), "ja_kanji.db")
            val downloader = GitHubReleaseLanguagePackDownloader(
                connectivityChecker = { true },
                sqliteValidator = { file ->
                    if (SqliteIntegrityVerifier.hasSqliteHeader(file)) Result.success(Unit)
                    else Result.failure(IOException("Bad SQLite"))
                },
                ioDispatcher = Dispatchers.IO,
                allowInsecureLocalhostForTest = true,
            )

            val manifest = testJaManifest(
                downloadUrl = "http://127.0.0.1:${server.port}/release/ja_kanji_v1.db.gz",
                sha256 = expectedSha,
                isGzipped = true,
            )

            val result = downloader.downloadToFile(manifest, targetFile) { progressEvents.add(it) }
            assertTrue("Expected success but got: ${result.exceptionOrNull()}", result.isSuccess)
            assertArrayEquals(rawPayload, targetFile.readBytes())
            assertTrue(progressEvents.contains(100))
        }
    }

    @Test
    fun `streams direct 200 OK proxy gzipped payload and uses 30s connect and 60s read timeouts`() = runBlocking {
        assertEquals(30_000, GitHubReleaseLanguagePackDownloader.DEFAULT_CONNECT_TIMEOUT_MS)
        assertEquals(60_000, GitHubReleaseLanguagePackDownloader.DEFAULT_READ_TIMEOUT_MS)

        val rawPayload = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII) + ByteArray(4096) { (it % 73).toByte() }
        val gzipPayload = gzipBytes(rawPayload)
        val expectedSha = sha256Hex(rawPayload)
        val hits = AtomicInteger(0)

        LocalHttpTestServer(
            routes = mapOf(
                "/download/dict-ja-v1/ja_kanji_v1.db.gz" to {
                    hits.incrementAndGet()
                    TestHttpResponse(
                        statusCode = 200,
                        statusText = "OK",
                        body = gzipPayload,
                    )
                },
            ),
        ).use { server ->
            val targetFile = File(tempFolder.newFolder("proxy-dl"), "ja_kanji.db")
            val downloader = GitHubReleaseLanguagePackDownloader(
                connectivityChecker = { true },
                sqliteValidator = { file ->
                    if (SqliteIntegrityVerifier.hasSqliteHeader(file)) Result.success(Unit)
                    else Result.failure(IOException("Bad SQLite"))
                },
                ioDispatcher = Dispatchers.IO,
                allowInsecureLocalhostForTest = true,
            )

            val manifest = testJaManifest(
                downloadUrl = "http://127.0.0.1:${server.port}/download/dict-ja-v1/ja_kanji_v1.db.gz",
                sha256 = expectedSha,
                isGzipped = true,
            )

            val result = downloader.downloadToFile(manifest, targetFile) { }
            assertTrue("Expected success but got: ${result.exceptionOrNull()}", result.isSuccess)
            assertEquals(1, hits.get())
            assertArrayEquals(rawPayload, targetFile.readBytes())
        }
    }

    @Test
    fun `fails immediately when offline without issuing HTTP request`() = runBlocking {
        val hits = AtomicInteger(0)
        LocalHttpTestServer(
            routes = mapOf(
                "/pack.db.gz" to {
                    hits.incrementAndGet()
                    TestHttpResponse(200, "OK", body = byteArrayOf(1, 2))
                },
            ),
        ).use { server ->
            val downloader = GitHubReleaseLanguagePackDownloader(
                connectivityChecker = { false },
                ioDispatcher = Dispatchers.IO,
                allowInsecureLocalhostForTest = true,
            )
            val result = downloader.downloadToFile(
                manifest = testJaManifest("http://127.0.0.1:${server.port}/pack.db.gz"),
                targetFile = File(tempFolder.newFolder("offline"), "ja_kanji.db"),
                onProgress = {},
            )

            assertTrue(result.isFailure)
            assertEquals(0, hits.get())
            assertTrue(result.exceptionOrNull()?.message?.contains("No internet", ignoreCase = true) == true)
        }
    }

    @Test
    fun `rejects non-HTTPS download URL unless localhost test override enabled`() = runBlocking {
        val downloader = GitHubReleaseLanguagePackDownloader(
            connectivityChecker = { true },
            ioDispatcher = Dispatchers.IO,
            allowInsecureLocalhostForTest = false,
        )
        val result = downloader.downloadToFile(
            manifest = testJaManifest("http://example.com/ja_kanji_v1.db.gz"),
            targetFile = File(tempFolder.newFolder("scheme"), "ja_kanji.db"),
            onProgress = {},
        )
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("scheme", ignoreCase = true) == true)
    }

    @Test
    fun `surfaces HTTP 404 and read timeouts cleanly`() = runBlocking {
        LocalHttpTestServer(
            routes = mapOf(
                "/missing" to {
                    TestHttpResponse(statusCode = 404, statusText = "Not Found")
                },
                "/slow" to {
                    Thread.sleep(450)
                    TestHttpResponse(statusCode = 200, statusText = "OK", body = byteArrayOf(1, 2))
                },
            ),
        ).use { server ->
            val downloader = GitHubReleaseLanguagePackDownloader(
                connectivityChecker = { true },
                ioDispatcher = Dispatchers.IO,
                connectTimeoutMs = 1000,
                readTimeoutMs = 120,
                allowInsecureLocalhostForTest = true,
            )

            val notFound = downloader.downloadToFile(
                manifest = testJaManifest("http://127.0.0.1:${server.port}/missing"),
                targetFile = File(tempFolder.newFolder("http404"), "ja_kanji.db"),
                onProgress = {},
            )
            assertTrue(notFound.isFailure)
            assertTrue(notFound.exceptionOrNull()?.message?.contains("HTTP 404") == true)

            val timedOut = downloader.downloadToFile(
                manifest = testJaManifest("http://127.0.0.1:${server.port}/slow"),
                targetFile = File(tempFolder.newFolder("timeout"), "ja_kanji.db"),
                onProgress = {},
            )
            assertTrue(timedOut.isFailure)
            assertTrue(timedOut.exceptionOrNull()?.message?.contains("timed out", ignoreCase = true) == true)
        }
    }

    @Test
    fun `rejects SHA-256 mismatch, corrupt gzip, and non-SQLite payloads cleanly`() = runBlocking {
        val validSql = "SQLite format 3\u0000valid".toByteArray(Charsets.US_ASCII)
        val validGzip = gzipBytes(validSql)
        val nonSqliteGzip = gzipBytes("not an sqlite file at all".toByteArray(Charsets.UTF_8))
        val garbageBytes = byteArrayOf(0x01, 0x02, 0x03, 0x04)

        LocalHttpTestServer(
            routes = mapOf(
                "/good.gz" to { TestHttpResponse(200, "OK", body = validGzip) },
                "/non-sqlite.gz" to { TestHttpResponse(200, "OK", body = nonSqliteGzip) },
                "/corrupt-gz" to { TestHttpResponse(200, "OK", body = garbageBytes) },
            ),
        ).use { server ->
            val downloader = GitHubReleaseLanguagePackDownloader(
                connectivityChecker = { true },
                ioDispatcher = Dispatchers.IO,
                allowInsecureLocalhostForTest = true,
            )

            val badSha = downloader.downloadToFile(
                manifest = testJaManifest(
                    downloadUrl = "http://127.0.0.1:${server.port}/good.gz",
                    sha256 = "0".repeat(64),
                ),
                targetFile = File(tempFolder.newFolder("badsha"), "ja_kanji.db"),
                onProgress = {},
            )
            assertTrue(badSha.isFailure)
            assertTrue(badSha.exceptionOrNull()?.message?.contains("Checksum", ignoreCase = true) == true)

            val badSqlite = downloader.downloadToFile(
                manifest = testJaManifest("http://127.0.0.1:${server.port}/non-sqlite.gz"),
                targetFile = File(tempFolder.newFolder("badsqlite"), "ja_kanji.db"),
                onProgress = {},
            )
            assertTrue(badSqlite.isFailure)
            assertTrue(badSqlite.exceptionOrNull()?.message?.contains("SQLite", ignoreCase = true) == true)

            val badGzip = downloader.downloadToFile(
                manifest = testJaManifest("http://127.0.0.1:${server.port}/corrupt-gz"),
                targetFile = File(tempFolder.newFolder("badgz"), "ja_kanji.db"),
                onProgress = {},
            )
            assertTrue(badGzip.isFailure)
            assertTrue(badGzip.exceptionOrNull()?.message?.contains("gzip", ignoreCase = true) == true)
        }
    }

    @Test
    fun `SqliteKanjiDictionaryStore handles missing or corrupt files safely without throwing`() {
        val dir = tempFolder.newFolder("corrupt_store")
        val missingStore = SqliteKanjiDictionaryStore(dbFileProvider = { null })
        assertFalse(missingStore.isAvailable())
        assertEquals(emptyList<KanjiDictionaryEntry>(), missingStore.lookupExact("にほんご", 10))
        assertEquals(emptyList<KanjiDictionaryEntry>(), missingStore.lookupPrefix("にほん", 6))

        val corruptFile = File(dir, "ja_kanji.db").apply { writeText("corrupt bytes") }
        val corruptStore = SqliteKanjiDictionaryStore(dbFileProvider = { corruptFile })
        assertFalse(corruptStore.isAvailable())
        assertEquals(emptyList<KanjiDictionaryEntry>(), corruptStore.lookupExact("にほんご", 10))
        corruptStore.close()
    }

    @Test
    fun `integration - JapaneseEngine switches live from Hiragana fallback to Kanji conversion on ja install and back on delete`() = runBlocking {
        val scriptFile = findBuildMozcScript()
        val workspace = tempFolder.newFolder("e2e")
        val tsvDir = File(workspace, "tsv").apply { mkdirs() }
        val builtDir = File(workspace, "built").apply { mkdirs() }
        File(tsvDir, "dictionary00.txt").writeText(
            """
            にほんご	1	1	2800	日本語
            にほんごがく	1	1	4100	日本語学
            にほん	1	1	2500	日本
            きょう	1	1	2100	今日
            """.trimIndent() + "\n",
            Charsets.UTF_8,
        )

        val buildProcess = ProcessBuilder(
            "python3",
            scriptFile.absolutePath,
            "--input-dir",
            tsvDir.absolutePath,
            "--output-dir",
            builtDir.absolutePath,
            "--keep-db",
        ).redirectErrorStream(true).start()
        val buildOut = buildProcess.inputStream.bufferedReader().readText()
        assertEquals("build_mozc_dict.py failed: $buildOut", 0, buildProcess.waitFor())

        val gzFile = File(builtDir, "ja_kanji_v1.db.gz")
        val rawDbBytes = File(builtDir, "ja_kanji.db").readBytes()
        val gzBytes = gzFile.readBytes()
        val expectedSha = sha256Hex(rawDbBytes)

        LocalHttpTestServer(
            routes = mapOf(
                "/ja_kanji_v1.db.gz" to { TestHttpResponse(200, "OK", body = gzBytes) },
            ),
        ).use { server ->
            val storage = LanguagePackStorage(File(workspace, "packs"))
            val jaEntry = testJaManifest(
                downloadUrl = "http://127.0.0.1:${server.port}/ja_kanji_v1.db.gz",
                sha256 = expectedSha,
                isGzipped = true,
            )

            val downloader = GitHubReleaseLanguagePackDownloader(
                connectivityChecker = { true },
                sqliteValidator = { file -> SqliteIntegrityVerifier.verify(file) },
                ioDispatcher = Dispatchers.IO,
                allowInsecureLocalhostForTest = true,
            )
            val manager = DefaultLanguagePackManager(
                storage = storage,
                catalog = listOf(jaEntry),
                downloader = downloader,
                ioDispatcher = Dispatchers.IO,
            )

            var providerCalls = 0
            // Backed by real Python sqlite3 executing SqliteKanjiDictionaryStore's exact SQL queries.
            val jaStore = SqliteKanjiDictionaryStore(
                dbFileProvider = {
                    providerCalls += 1
                    storage.packPayloadFile("ja")
                },
                connectionOpener = { dbFile -> PythonSqliteBridgeConnection(dbFile) },
            )
            val engine = JapaneseEngine(MozcKanaCandidateProvider(jaStore))

            // 1. Before install -> graceful Hiragana / Katakana fallback
            val beforeType = typeRomaji(engine, "nihongo")
            assertEquals(listOf("にほんご", "ニホンゴ"), beforeType.second)
            assertEquals(listOf(InputAction.CommitText("にほんご")), beforeType.third)

            // 2. Download & install -> reload store -> Kanji conversion + prefix completion + segmentation
            manager.downloadPack("ja")
            val statusAfterDownload = manager.items.value.first { it.manifest.id == "ja" }.status
            assertTrue("Expected Installed, got $statusAfterDownload", statusAfterDownload is LanguagePackStatus.Installed)
            assertNotNull(storage.packPayloadFile("ja"))
            jaStore.reload()

            val callsAfterReload = providerCalls
            val afterType = typeRomaji(engine, "nihongo")
            assertEquals(listOf("日本語", "にほんご", "ニホンゴ", "日本語学"), afterType.second)
            assertEquals(listOf(InputAction.CommitText("日本語")), afterType.third)

            val segmented = typeRomaji(engine, "nihongokyou")
            assertEquals("日本語今日", segmented.second.first())
            // Cached open DB file avoids repeated manifest.json reads on steady-state lookups.
            assertEquals(callsAfterReload, providerCalls)

            // 3. Delete pack -> close store -> back to Hiragana fallback cleanly
            assertTrue(manager.deletePack("ja"))
            jaStore.close()
            assertNull(storage.packPayloadFile("ja"))
            val afterDelete = typeRomaji(engine, "nihongo")
            assertEquals(listOf("にほんご", "ニホンゴ"), afterDelete.second)
            assertEquals(listOf(InputAction.CommitText("にほんご")), afterDelete.third)
        }
    }

    private fun typeRomaji(
        engine: JapaneseEngine,
        romaji: String,
    ): Triple<String, List<String>, List<InputAction>> {
        val state = KeyboardState(activeEngineId = "ja")
        val editor = EditorContext()
        var composing = ""
        var candidates: List<String> = emptyList()
        for (ch in romaji) {
            val res = engine.onKey(
                EngineKeyEvent(ch.code),
                state,
                editor,
                InputBufferContext(composingText = composing),
            )
            candidates = res.candidates
            for (action in res.actions) {
                if (action is InputAction.SetComposingText) composing = action.text
            }
        }
        val spaceRes = engine.onKey(
            EngineKeyEvent(KeyCodes.SPACE),
            state,
            editor,
            InputBufferContext(composingText = composing),
        )
        return Triple(composing, candidates, spaceRes.actions)
    }

    private fun testJaManifest(
        downloadUrl: String,
        sha256: String? = null,
        isGzipped: Boolean = true,
    ) = LanguagePackManifestEntry(
        id = "ja",
        displayName = "Japanese",
        nativeName = "日本語",
        localeTag = "ja_JP",
        version = 1,
        estimatedSizeMb = 12,
        source = LanguagePackSource.DOWNLOADABLE,
        payloadFileName = "ja_kanji.db",
        isComingSoon = false,
        downloadUrl = downloadUrl,
        sha256 = sha256,
        isGzipped = isGzipped,
    )

    private fun gzipBytes(raw: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(raw) }
        return out.toByteArray()
    }

    private fun sha256Hex(raw: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(raw)
            .joinToString("") { "%02x".format(it) }

    private fun findBuildMozcScript(): File =
        listOf(File("scripts/build_mozc_dict.py"), File("../scripts/build_mozc_dict.py"))
            .firstOrNull { it.isFile }
            ?: error("Could not locate scripts/build_mozc_dict.py from ${File(".").absolutePath}")

    private class TestHttpResponse(
        val statusCode: Int,
        val statusText: String,
        val headers: Map<String, String> = emptyMap(),
        val body: ByteArray = ByteArray(0),
    )

    /** Minimal localhost TCP HTTP/1.1 test server built solely on stdlib `ServerSocket`. */
    private class LocalHttpTestServer(
        private val routes: Map<String, () -> TestHttpResponse>,
    ) : Closeable {
        private val serverSocket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        private val closed = AtomicBoolean(false)
        val port: Int = serverSocket.localPort

        private val acceptThread = Thread {
            while (!closed.get()) {
                val client = try {
                    serverSocket.accept()
                } catch (_: IOException) {
                    break
                }
                Thread { handleClient(client) }.apply { isDaemon = true }.start()
            }
        }.apply {
            isDaemon = true
            start()
        }

        private fun handleClient(socket: Socket) {
            socket.use { client ->
                val reader = BufferedReader(InputStreamReader(client.getInputStream(), Charsets.US_ASCII))
                val requestLine = reader.readLine() ?: return
                while (true) {
                    val headerLine = reader.readLine() ?: break
                    if (headerLine.isEmpty()) break
                }
                val path = requestLine.split(' ').getOrNull(1)?.substringBefore('?') ?: "/"
                val response = routes[path]?.invoke()
                    ?: TestHttpResponse(404, "Not Found")

                val headerBlock = buildString {
                    append("HTTP/1.1 ").append(response.statusCode).append(' ').append(response.statusText).append("\r\n")
                    append("Content-Length: ").append(response.body.size).append("\r\n")
                    append("Connection: close\r\n")
                    response.headers.forEach { (k, v) ->
                        append(k).append(": ").append(v).append("\r\n")
                    }
                    append("\r\n")
                }.toByteArray(Charsets.US_ASCII)

                try {
                    val out = client.getOutputStream()
                    out.write(headerBlock)
                    if (response.body.isNotEmpty()) {
                        out.write(response.body)
                    }
                    out.flush()
                } catch (_: IOException) {
                    // Client may close early on read timeout tests.
                }
            }
        }

        override fun close() {
            if (closed.compareAndSet(false, true)) {
                runCatching { serverSocket.close() }
                runCatching { acceptThread.join(500) }
            }
        }
    }

    /**
     * JVM test connection delegating SQL execution to Python's real `sqlite3` engine so
     * `SqliteKanjiDictionaryStore`'s exact SQL queries run against `WITHOUT ROWID` SQLite files.
     */
    private class PythonSqliteBridgeConnection(
        private val dbFile: File,
    ) : ReadOnlySqliteConnection {

        private var open = dbFile.isFile

        override val isOpen: Boolean
            get() = open && dbFile.isFile

        override fun queryEntries(
            sql: String,
            selectionArgs: Array<String>,
        ): List<KanjiDictionaryEntry> {
            if (!isOpen) throw IOException("SQLite connection closed")
            val pyScript =
                """
                import sqlite3, sys
                conn = sqlite3.connect(f"file:{sys.argv[1]}?mode=ro", uri=True)
                try:
                    cur = conn.execute(sys.argv[2], sys.argv[3:])
                    for reading, surface, cost in cur.fetchall():
                        print(f"{reading}\t{surface}\t{cost}")
                finally:
                    conn.close()
                """.trimIndent()

            val cmd = mutableListOf("python3", "-c", pyScript, dbFile.absolutePath, sql)
            cmd.addAll(selectionArgs)
            val process = ProcessBuilder(cmd).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader(Charsets.UTF_8).readText()
            val exitCode = process.waitFor()
            if (exitCode != 0) throw IOException("SQLite query failed: $output")
            return output.lineSequence()
                .filter { it.isNotEmpty() }
                .map { line ->
                    val parts = line.split('\t')
                    KanjiDictionaryEntry(
                        reading = parts[0],
                        surface = parts[1],
                        cost = parts[2].toInt(),
                    )
                }
                .toList()
        }

        override fun close() {
            open = false
        }
    }
}
