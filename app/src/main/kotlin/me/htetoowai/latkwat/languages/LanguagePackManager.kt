package me.htetoowai.latkwat.languages

import android.content.Context
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Pluggable download transport seam for future v0.4.0 downloadable language packs. */
fun interface LanguagePackDownloader {
    suspend fun download(
        manifest: LanguagePackManifestEntry,
        onProgress: (Int?) -> Unit,
    ): Result<ByteArray>
}

/** Default v0.3.0 stub while remote downloadable payloads remain scheduled for v0.4.0. */
class DeferredLanguagePackDownloader : LanguagePackDownloader {
    override suspend fun download(
        manifest: LanguagePackManifestEntry,
        onProgress: (Int?) -> Unit,
    ): Result<ByteArray> = Result.failure(
        UnsupportedOperationException("Downloadable language packs are coming in v0.4.0"),
    )
}

/** Coordinates bundled and downloadable language pack inventory, persistence, and deletion. */
interface LanguagePackManager {
    val items: StateFlow<List<LanguagePackItem>>
    suspend fun refresh()
    suspend fun downloadPack(packId: String)
    suspend fun deletePack(packId: String): Boolean
}

/** Default implementation backed by [LanguagePackStorage] under `filesDir/language_packs/`. */
class DefaultLanguagePackManager(
    private val storage: LanguagePackStorage,
    private val catalog: List<LanguagePackManifestEntry> = DefaultCatalog,
    private val downloader: LanguagePackDownloader = DeferredLanguagePackDownloader(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : LanguagePackManager {

    private data class DiskSnapshot(
        val installedById: Map<String, LanguagePackManifestEntry>,
        val sizesById: Map<String, Long>,
    )

    private val mutex = Mutex()
    private val inFlightDownloads = linkedSetOf<String>()
    private val _items = MutableStateFlow(buildInitialCatalogItems())
    override val items: StateFlow<List<LanguagePackItem>> = _items.asStateFlow()

    override suspend fun refresh() {
        val snapshot = readDiskSnapshot()
        mutex.withLock {
            _items.value = mergeSnapshotPreservingDownloads(snapshot)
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
            val saveResult: Result<Long> = try {
                val downloadResult = downloader.download(entry) { percent ->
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
                downloadResult.fold(
                    onSuccess = { payloadBytes ->
                        val sizeBytes = withContext(ioDispatcher) {
                            storage.savePack(entry, payloadBytes)
                        }
                        Result.success(sizeBytes)
                    },
                    onFailure = { error ->
                        Result.failure(error)
                    },
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Result.failure(t)
            }

            mutex.withLock {
                inFlightDownloads.remove(packId)
                saveResult.fold(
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
        } catch (ce: CancellationException) {
            withContext(NonCancellable) {
                val snapshot = runCatching { readDiskSnapshot() }.getOrNull()
                mutex.withLock {
                    inFlightDownloads.remove(packId)
                    if (snapshot != null) {
                        _items.value = mergeSnapshotPreservingDownloads(snapshot)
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

        mutex.withLock {
            if (packId in inFlightDownloads) return false
        }

        val deleted = withContext(ioDispatcher) {
            storage.deletePack(packId)
        }
        val snapshot = readDiskSnapshot()
        mutex.withLock {
            _items.value = mergeSnapshotPreservingDownloads(snapshot)
        }
        return deleted
    }

    private fun updateItemStatusLocked(packId: String, status: LanguagePackStatus) {
        _items.value = _items.value.map { item ->
            if (item.manifest.id == packId) item.copy(status = status) else item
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

    private fun mergeSnapshotPreservingDownloads(snapshot: DiskSnapshot): List<LanguagePackItem> {
        val currentById = _items.value.associateBy { it.manifest.id }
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
                payloadFileName = "ja_pack.bin",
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
        return DefaultLanguagePackManager(storage = LanguagePackStorage(rootDir))
    }
}
