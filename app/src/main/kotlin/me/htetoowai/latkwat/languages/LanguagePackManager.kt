package me.htetoowai.latkwat.languages

import android.content.Context
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.ZipException
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import me.htetoowai.latkwat.BuildConfig
import me.htetoowai.latkwat.handwriting.AndroidNetworkConnectivityChecker
import me.htetoowai.latkwat.handwriting.NetworkConnectivityChecker

/** Pluggable download transport seam for downloadable language packs. */
fun interface LanguagePackDownloader {
    suspend fun download(
        manifest: LanguagePackManifestEntry,
        onProgress: (Int?) -> Unit,
    ): Result<ByteArray>

    /**
     * Streams a language pack payload into [targetFile] without buffering the entire archive
     * or decompressed database in heap memory. Defaults to delegating to [download].
     */
    suspend fun downloadToFile(
        manifest: LanguagePackManifestEntry,
        targetFile: File,
        onProgress: (Int?) -> Unit,
    ): Result<Unit> = download(manifest, onProgress).mapCatching { bytes ->
        targetFile.parentFile?.mkdirs()
        targetFile.writeBytes(bytes)
    }
}

/** Fallback stub used when no network downloader is supplied. */
class DeferredLanguagePackDownloader : LanguagePackDownloader {
    override suspend fun download(
        manifest: LanguagePackManifestEntry,
        onProgress: (Int?) -> Unit,
    ): Result<ByteArray> = Result.failure(
        UnsupportedOperationException("Downloadable language packs are unavailable"),
    )
}

/**
 * Streams downloadable packs from HTTPS (e.g. GitHub Releases CDN), follows redirects,
 * decompresses gzip payloads, verifies optional SHA-256 and SQLite integrity, and fails
 * cleanly with user-facing messages when offline or corrupt.
 */
internal class GitHubReleaseLanguagePackDownloader(
    private val connectivityChecker: NetworkConnectivityChecker,
    private val sqliteValidator: (File) -> Result<Unit> = { file -> SqliteIntegrityVerifier.verify(file) },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS,
    private val readTimeoutMs: Int = DEFAULT_READ_TIMEOUT_MS,
    private val allowInsecureLocalhostForTest: Boolean = false,
    private val maxCompressedBytes: Long = MAX_COMPRESSED_BYTES,
    private val maxUncompressedBytes: Long = MAX_UNCOMPRESSED_BYTES,
) : LanguagePackDownloader {

    override suspend fun download(
        manifest: LanguagePackManifestEntry,
        onProgress: (Int?) -> Unit,
    ): Result<ByteArray> = withContext(ioDispatcher) {
        val tempFile = File.createTempFile("latkwat-pack-mem-", ".tmp")
        try {
            val result = downloadToFile(manifest, tempFile, onProgress)
            if (result.isFailure) {
                Result.failure(result.exceptionOrNull()!!)
            } else {
                Result.success(tempFile.readBytes())
            }
        } finally {
            tempFile.delete()
        }
    }

    override suspend fun downloadToFile(
        manifest: LanguagePackManifestEntry,
        targetFile: File,
        onProgress: (Int?) -> Unit,
    ): Result<Unit> = withContext(ioDispatcher) {
        if (!connectivityChecker.isOnline()) {
            return@withContext Result.failure(IOException("No internet connection"))
        }

        val initialUrl = manifest.downloadUrl?.takeIf { it.isNotBlank() }
            ?: return@withContext Result.failure(
                IllegalArgumentException("No download URL configured for ${manifest.displayName}"),
            )

        var rawDownloadFile: File? = null
        var extractedDbFile: File? = null

        try {
            rawDownloadFile = File.createTempFile("latkwat-dl-${manifest.id}-", ".part")
            fetchWithRedirects(initialUrl, rawDownloadFile, onProgress)

            if (rawDownloadFile.length() <= 0L) {
                return@withContext Result.failure(IOException("Downloaded file was empty"))
            }

            val candidateDb: File = if (manifest.isGzipped) {
                extractedDbFile = File.createTempFile("latkwat-db-${manifest.id}-", ".db")
                decompressGzipBounded(rawDownloadFile, extractedDbFile)
                extractedDbFile
            } else {
                rawDownloadFile
            }

            if (candidateDb.length() <= 0L) {
                return@withContext Result.failure(IOException("Extracted dictionary database was empty"))
            }

            val expectedSha = manifest.sha256?.trim()?.takeIf { it.isNotEmpty() }
            if (expectedSha != null) {
                val actualSha = sha256Hex(candidateDb)
                if (!actualSha.equals(expectedSha, ignoreCase = true)) {
                    return@withContext Result.failure(IOException("Checksum verification failed"))
                }
            }

            val validation = sqliteValidator(candidateDb)
            if (validation.isFailure) {
                val msg = validation.exceptionOrNull()?.message ?: "Corrupt dictionary database"
                return@withContext Result.failure(IOException(msg, validation.exceptionOrNull()))
            }

            targetFile.parentFile?.mkdirs()
            candidateDb.inputStream().use { input ->
                targetFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (ste: SocketTimeoutException) {
            Result.failure(IOException("Connection timed out", ste))
        } catch (uhe: UnknownHostException) {
            Result.failure(IOException("Unable to reach download server", uhe))
        } catch (ioe: IOException) {
            Result.failure(ioe)
        } catch (t: Throwable) {
            Result.failure(IOException(t.localizedMessage ?: "Download failed", t))
        } finally {
            rawDownloadFile?.delete()
            extractedDbFile?.delete()
        }
    }

    private suspend fun fetchWithRedirects(
        initialUrl: String,
        destFile: File,
        onProgress: (Int?) -> Unit,
    ) {
        var currentUrl = parseAllowedUrl(initialUrl)
        for (hop in 0..MAX_REDIRECTS) {
            coroutineContext.ensureActive()
            val connection = (currentUrl.openConnection() as HttpURLConnection)
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = connectTimeoutMs
                connection.readTimeout = readTimeoutMs
                connection.requestMethod = "GET"
                connection.setRequestProperty("Accept", "application/octet-stream")
                connection.setRequestProperty("User-Agent", "LatKwat-Android")
                connection.connect()

                val code = connection.responseCode
                if (code in REDIRECT_CODES) {
                    if (hop == MAX_REDIRECTS) {
                        throw IOException("Too many redirects while downloading pack")
                    }
                    val location = connection.getHeaderField("Location")
                        ?.takeIf { it.isNotBlank() }
                        ?: throw IOException("Redirect response missing Location header")
                    currentUrl = parseAllowedUrl(URL(currentUrl, location).toString())
                    continue
                }

                if (code != HttpURLConnection.HTTP_OK) {
                    throw IOException("Download failed (HTTP $code)")
                }

                val contentLength = connection.contentLengthLong
                onProgress(null)
                var totalRead = 0L
                var lastReportedPercent = -1
                var bytesSinceReport = 0L
                val buffer = ByteArray(IO_BUFFER_SIZE)

                connection.inputStream.use { input ->
                    destFile.outputStream().use { output ->
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            totalRead += read
                            if (totalRead > maxCompressedBytes) {
                                throw IOException("Download exceeds maximum allowed size")
                            }
                            output.write(buffer, 0, read)
                            if (contentLength > 0L) {
                                bytesSinceReport += read
                                val percent = ((totalRead * 100L) / contentLength)
                                    .toInt()
                                    .coerceIn(0, 100)
                                val crossedThreshold = lastReportedPercent < 0 ||
                                    (percent - lastReportedPercent >= 2) ||
                                    bytesSinceReport >= PROGRESS_BYTE_STEP ||
                                    percent == 100
                                if (crossedThreshold && percent != lastReportedPercent) {
                                    lastReportedPercent = percent
                                    bytesSinceReport = 0L
                                    onProgress(percent)
                                }
                            }
                        }
                    }
                }
                return
            } finally {
                connection.disconnect()
            }
        }
        throw IOException("Too many redirects while downloading pack")
    }

    private suspend fun decompressGzipBounded(sourceGz: File, destDb: File) {
        val buffer = ByteArray(IO_BUFFER_SIZE)
        var totalWritten = 0L
        try {
            GZIPInputStream(sourceGz.inputStream().buffered()).use { gzip ->
                destDb.outputStream().buffered().use { out ->
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = gzip.read(buffer)
                        if (read == -1) break
                        totalWritten += read
                        if (totalWritten > maxUncompressedBytes) {
                            throw IOException("Extracted dictionary exceeds maximum allowed size")
                        }
                        out.write(buffer, 0, read)
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (ze: ZipException) {
            throw IOException("Corrupt gzip payload", ze)
        } catch (eof: EOFException) {
            throw IOException("Incomplete gzip payload", eof)
        }
    }

    private fun parseAllowedUrl(rawUrl: String): URL {
        val parsed = runCatching { URL(rawUrl) }.getOrElse { err ->
            throw IOException("Invalid download URL", err)
        }
        val scheme = parsed.protocol.lowercase()
        val host = parsed.host.lowercase()
        val isHttps = scheme == "https"
        val isAllowedLocalhost = allowInsecureLocalhostForTest &&
            scheme == "http" &&
            (host == "127.0.0.1" || host == "localhost")
        if (!isHttps && !isAllowedLocalhost) {
            throw IOException("Unsupported download URL scheme")
        }
        return parsed
    }

    private fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(IO_BUFFER_SIZE)
        file.inputStream().use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { byte -> "%02x".format(byte) }
    }

    companion object {
        const val DEFAULT_CONNECT_TIMEOUT_MS = 30_000
        const val DEFAULT_READ_TIMEOUT_MS = 60_000
        const val MAX_REDIRECTS = 5
        const val MAX_COMPRESSED_BYTES = 32L * 1024L * 1024L
        const val MAX_UNCOMPRESSED_BYTES = 64L * 1024L * 1024L
        private const val IO_BUFFER_SIZE = 8192
        private const val PROGRESS_BYTE_STEP = 65_536L
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
    }
}

/** Coordinates bundled and downloadable language pack inventory, persistence, and deletion. */
interface LanguagePackManager {
    val items: StateFlow<List<LanguagePackItem>>
    suspend fun refresh()
    suspend fun downloadPack(packId: String)
    suspend fun deletePack(packId: String): Boolean
    fun download(packId: String)
    fun delete(packId: String)
}

/** Default implementation backed by [LanguagePackStorage] under `filesDir/language_packs/`. */
class DefaultLanguagePackManager(
    private val storage: LanguagePackStorage,
    private val catalog: List<LanguagePackManifestEntry> = DefaultCatalog,
    private val downloader: LanguagePackDownloader = DeferredLanguagePackDownloader(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val managerScope: CoroutineScope = CoroutineScope(SupervisorJob() + ioDispatcher),
) : LanguagePackManager {

    private data class DiskSnapshot(
        val installedById: Map<String, LanguagePackManifestEntry>,
        val sizesById: Map<String, Long>,
    )

    private val mutex = Mutex()
    private val inFlightDownloads = linkedSetOf<String>()
    private val _items = MutableStateFlow(buildInitialCatalogItems())
    override val items: StateFlow<List<LanguagePackItem>> = _items.asStateFlow()

    override fun download(packId: String) {
        managerScope.launch { downloadPack(packId) }
    }

    override fun delete(packId: String) {
        managerScope.launch { deletePack(packId) }
    }

    override suspend fun refresh() {
        mutex.withLock {
            val snapshot = readDiskSnapshot()
            _items.update { current -> mergeSnapshotPreservingDownloads(current, snapshot) }
        }
    }

    override suspend fun downloadPack(packId: String) {
        val entry = catalog.firstOrNull { it.id == packId } ?: return
        if (entry.source == LanguagePackSource.BUNDLED || entry.isComingSoon) return

        mutex.withLock {
            if (!inFlightDownloads.add(packId)) return
            updateItemStatusLocked(packId, LanguagePackStatus.Downloading(progressPercent = null))
        }

        try {
            var stagedFile: File? = null
            var saveResult: Result<Long>? = null
            try {
                stagedFile = withContext(ioDispatcher) {
                    File.createTempFile("latkwat-stage-${entry.id}-", ".tmp")
                }
                val downloadResult = downloader.downloadToFile(entry, stagedFile) { percent ->
                    _items.update { items ->
                        items.map { item ->
                            if (item.manifest.id == packId && item.status is LanguagePackStatus.Downloading) {
                                item.copy(status = LanguagePackStatus.Downloading(progressPercent = percent))
                            } else {
                                item
                            }
                        }
                    }
                }
                if (downloadResult.isFailure) {
                    saveResult = Result.failure(
                        downloadResult.exceptionOrNull() ?: IOException("Download failed"),
                    )
                } else {
                    mutex.withLock {
                        saveResult = runCatching {
                            withContext(ioDispatcher) {
                                storage.savePackFromFile(entry, stagedFile)
                            }
                        }
                        finishDownloadLocked(packId, saveResult!!)
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                saveResult = Result.failure(t)
            } finally {
                withContext(NonCancellable + ioDispatcher) {
                    stagedFile?.delete()
                }
            }

            if (saveResult != null && !saveResult!!.isSuccess) {
                val failureResult = saveResult!!
                mutex.withLock {
                    if (packId in inFlightDownloads) {
                        finishDownloadLocked(packId, failureResult)
                    }
                }
            }
        } catch (ce: CancellationException) {
            withContext(NonCancellable) {
                mutex.withLock {
                    inFlightDownloads.remove(packId)
                    val snapshot = runCatching { readDiskSnapshot() }.getOrNull()
                    if (snapshot != null) {
                        _items.update { current -> mergeSnapshotPreservingDownloads(current, snapshot) }
                    } else {
                        updateItemStatusLocked(packId, LanguagePackStatus.Available)
                    }
                }
            }
            throw ce
        }
    }

    override suspend fun deletePack(packId: String): Boolean {
        if (!LanguagePackStorage.isValidPackId(packId)) return false
        val catalogEntry = catalog.firstOrNull { it.id == packId }
        if (catalogEntry?.source == LanguagePackSource.BUNDLED) return false

        return mutex.withLock {
            if (packId in inFlightDownloads) return@withLock false
            val deleted = withContext(ioDispatcher) {
                storage.deletePack(packId)
            }
            val snapshot = readDiskSnapshot()
            _items.update { current -> mergeSnapshotPreservingDownloads(current, snapshot) }
            deleted
        }
    }

    private fun finishDownloadLocked(packId: String, result: Result<Long>) {
        inFlightDownloads.remove(packId)
        result.fold(
            onSuccess = { sizeBytes ->
                updateItemStatusLocked(packId, LanguagePackStatus.Installed(sizeBytes = sizeBytes))
            },
            onFailure = { error ->
                updateItemStatusLocked(
                    packId,
                    LanguagePackStatus.Error(
                        error.localizedMessage?.takeIf { it.isNotBlank() } ?: "Download failed",
                    ),
                )
            },
        )
    }

    private fun updateItemStatusLocked(packId: String, status: LanguagePackStatus) {
        _items.update { current ->
            current.map { item ->
                if (item.manifest.id == packId) item.copy(status = status) else item
            }
        }
    }

    private suspend fun readDiskSnapshot(): DiskSnapshot = withContext(ioDispatcher) {
        val installed = storage.readInstalledManifests().associateBy { it.id }
        val sizes = installed.keys.associateWith { id -> storage.calculatePackSizeBytes(id) }
        DiskSnapshot(installedById = installed, sizesById = sizes)
    }

    private fun buildInitialCatalogItems(): List<LanguagePackItem> =
        catalog.map { entry ->
            val status = when {
                entry.source == LanguagePackSource.BUNDLED -> LanguagePackStatus.Bundled
                entry.isComingSoon -> LanguagePackStatus.ComingSoon
                else -> LanguagePackStatus.Available
            }
            LanguagePackItem(manifest = entry, status = status)
        }

    private fun mergeSnapshotPreservingDownloads(
        current: List<LanguagePackItem>,
        snapshot: DiskSnapshot,
    ): List<LanguagePackItem> {
        val currentById = current.associateBy { it.manifest.id }
        val catalogIds = catalog.mapTo(linkedSetOf()) { it.id }

        val resolvedCatalog = catalog.map { entry ->
            val currentItem = currentById[entry.id]
            val status = when {
                entry.source == LanguagePackSource.BUNDLED -> LanguagePackStatus.Bundled
                entry.id in inFlightDownloads && currentItem?.status is LanguagePackStatus.Downloading -> {
                    currentItem.status
                }
                snapshot.installedById.containsKey(entry.id) -> {
                    LanguagePackStatus.Installed(snapshot.sizesById[entry.id] ?: 0L)
                }
                entry.isComingSoon -> LanguagePackStatus.ComingSoon
                else -> LanguagePackStatus.Available
            }
            LanguagePackItem(manifest = entry, status = status)
        }

        // Preserve any extra packs persisted on disk outside the built-in catalog.
        val extraInstalled = snapshot.installedById.values
            .filter { it.id !in catalogIds }
            .map { entry ->
                LanguagePackItem(
                    manifest = entry,
                    status = LanguagePackStatus.Installed(snapshot.sizesById[entry.id] ?: 0L),
                )
            }

        return resolvedCatalog + extraInstalled
    }

    companion object {
        const val JA_DICT_PAYLOAD_FILE_NAME = "ja_kanji.db"
        const val JA_DICT_TAG = "dict-ja-v1"
        const val JA_DICT_ASSET_NAME = "ja_kanji_v1.db.gz"
        val JA_DICT_DOWNLOAD_URL: String = buildProxyDownloadUrl(
            baseUrl = BuildConfig.PROXY_BASE_URL,
            tag = JA_DICT_TAG,
            assetFileName = JA_DICT_ASSET_NAME,
        )

        /** Builds a proxy-routed release asset download URL without trailing-slash duplication. */
        fun buildProxyDownloadUrl(
            baseUrl: String,
            tag: String,
            assetFileName: String,
        ): String {
            val normalizedBase = baseUrl.trim().trimEnd('/')
            require(normalizedBase.isNotEmpty()) { "Proxy base URL must not be blank" }
            return "$normalizedBase/download/${tag.trim()}/${assetFileName.trim()}"
        }

        val DefaultCatalog: List<LanguagePackManifestEntry> = listOf(
            LanguagePackManifestEntry(
                id = "en",
                displayName = "English",
                nativeName = "English",
                localeTag = "en_US",
                version = 1,
                estimatedSizeMb = 0,
                source = LanguagePackSource.BUNDLED,
            ),
            LanguagePackManifestEntry(
                id = "my",
                displayName = "Burmese",
                nativeName = "မြန်မာ",
                localeTag = "my_MM",
                version = 1,
                estimatedSizeMb = 0,
                source = LanguagePackSource.BUNDLED,
            ),
            LanguagePackManifestEntry(
                id = "ja",
                displayName = "Japanese",
                nativeName = "日本語",
                localeTag = "ja_JP",
                version = 1,
                estimatedSizeMb = 12,
                source = LanguagePackSource.DOWNLOADABLE,
                payloadFileName = JA_DICT_PAYLOAD_FILE_NAME,
                isComingSoon = false,
                downloadUrl = JA_DICT_DOWNLOAD_URL,
                // Pinned from ja_kanji_v1.manifest.json (`dbSha256`) once dict-ja-v1 asset is published.
                sha256 = null,
                isGzipped = true,
            ),
            LanguagePackManifestEntry(
                id = "ko",
                displayName = "Korean",
                nativeName = "한국어",
                localeTag = "ko_KR",
                version = 1,
                estimatedSizeMb = 0,
                source = LanguagePackSource.DOWNLOADABLE,
                isComingSoon = true,
            ),
            LanguagePackManifestEntry(
                id = "zh",
                displayName = "Chinese",
                nativeName = "中文",
                localeTag = "zh_CN",
                version = 1,
                estimatedSizeMb = 0,
                source = LanguagePackSource.DOWNLOADABLE,
                isComingSoon = true,
            ),
        )
    }
}

/** Shared singleton exposing [LanguagePackManager] backed by `<filesDir>/language_packs/`. */
object LanguagePackRegistry {
    @Volatile
    private var cachedManager: LanguagePackManager? = null

    fun get(context: Context): LanguagePackManager {
        cachedManager?.let { return it }
        return synchronized(this) {
            cachedManager ?: createManager(context.applicationContext).also { cachedManager = it }
        }
    }

    private fun createManager(appContext: Context): LanguagePackManager {
        val rootDir = File(appContext.filesDir, LanguagePackStorage.ROOT_DIR_NAME)
        val downloader = GitHubReleaseLanguagePackDownloader(
            connectivityChecker = AndroidNetworkConnectivityChecker(appContext),
        )
        return DefaultLanguagePackManager(
            storage = LanguagePackStorage(rootDir),
            downloader = downloader,
        )
    }
}
