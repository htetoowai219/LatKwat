package me.htetoowai.latkwat.handwriting

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier
import java.util.EnumMap
import java.util.concurrent.Executors

/** Category of a failed handwriting model operation so UI shows accurate error & action copy. */
enum class HandwritingModelErrorKind {
    DOWNLOAD,
    DELETE,
    CHECK,
    OFFLINE,
    TIMEOUT,
}

/** Download/availability state of a single offline handwriting language pack. */
sealed interface HandwritingModelStatus {
    data object Unknown : HandwritingModelStatus
    data object NotInstalled : HandwritingModelStatus
    data class Downloading(
        val elapsedSeconds: Int = 0,
        val isSlowConnection: Boolean = false,
    ) : HandwritingModelStatus
    data class Installed(
        val sizeBytes: Long? = null,
    ) : HandwritingModelStatus
    data class Error(
        val message: String? = null,
        val kind: HandwritingModelErrorKind = HandwritingModelErrorKind.DOWNLOAD,
    ) : HandwritingModelStatus
}

/** Manages on-demand checks, user-initiated downloads, and deletion of offline handwriting packs. */
interface HandwritingModelManager {
    fun checkStatus(
        language: HandwritingLanguage,
        onResult: (HandwritingModelStatus) -> Unit = {},
    )

    fun download(
        language: HandwritingLanguage,
        onStateChange: (HandwritingModelStatus) -> Unit = {},
    )

    fun delete(
        language: HandwritingLanguage,
        onComplete: (HandwritingModelStatus) -> Unit = {},
    )

    fun getCachedStatus(language: HandwritingLanguage): HandwritingModelStatus

    fun addListener(listener: (HandwritingLanguage, HandwritingModelStatus) -> Unit)

    fun removeListener(listener: (HandwritingLanguage, HandwritingModelStatus) -> Unit)
}

/** Seam isolating ML Kit Task APIs so model management logic is unit-testable without Play Services. */
internal interface RemoteModelGateway {
    fun isModelDownloaded(
        language: HandwritingLanguage,
        onSuccess: (Boolean) -> Unit,
        onFailure: (Throwable) -> Unit,
    )

    fun downloadModel(
        language: HandwritingLanguage,
        onSuccess: () -> Unit,
        onFailure: (Throwable) -> Unit,
    )

    fun deleteModel(
        language: HandwritingLanguage,
        onSuccess: () -> Unit,
        onFailure: (Throwable) -> Unit,
    )
}

internal class DefaultHandwritingModelManager(
    private val gateway: RemoteModelGateway,
    private val connectivityChecker: NetworkConnectivityChecker = NetworkConnectivityChecker { true },
    private val diskSizeCalculator: HandwritingModelDiskSizeCalculator =
        HandwritingModelDiskSizeCalculator { null },
    private val scheduler: DebounceScheduler = HandlerDebounceScheduler(),
    private val diskSizeRunner: (HandwritingLanguage, (Long?) -> Unit) -> Unit = { lang, cb ->
        cb(diskSizeCalculator.calculateSizeBytes(lang))
    },
) : HandwritingModelManager {

    private val statuses = EnumMap<HandwritingLanguage, HandwritingModelStatus>(
        HandwritingLanguage::class.java,
    ).apply {
        HandwritingLanguage.entries.forEach { put(it, HandwritingModelStatus.Unknown) }
    }
    private val operationVersions = EnumMap<HandwritingLanguage, Long>(
        HandwritingLanguage::class.java,
    )
    private val activeTickers = EnumMap<HandwritingLanguage, Cancellable>(
        HandwritingLanguage::class.java,
    )
    private val listeners = LinkedHashSet<(HandwritingLanguage, HandwritingModelStatus) -> Unit>()

    override fun checkStatus(
        language: HandwritingLanguage,
        onResult: (HandwritingModelStatus) -> Unit,
    ) {
        val current = getCachedStatus(language)
        if (current is HandwritingModelStatus.Downloading) {
            onResult(current)
            return
        }
        val expectedVersion = operationVersions[language] ?: 0L
        gateway.isModelDownloaded(
            language = language,
            onSuccess = { downloaded ->
                if ((operationVersions[language] ?: 0L) != expectedVersion ||
                    getCachedStatus(language) is HandwritingModelStatus.Downloading
                ) {
                    onResult(getCachedStatus(language))
                    return@isModelDownloaded
                }
                if (downloaded) {
                    val existingSize = (getCachedStatus(language) as? HandwritingModelStatus.Installed)?.sizeBytes
                    val next = HandwritingModelStatus.Installed(sizeBytes = existingSize)
                    updateStatus(language, next)
                    onResult(next)
                    loadDiskSizeAsync(language, expectedVersion)
                } else {
                    val next = HandwritingModelStatus.NotInstalled
                    updateStatus(language, next)
                    onResult(next)
                }
            },
            onFailure = { error ->
                if ((operationVersions[language] ?: 0L) != expectedVersion ||
                    getCachedStatus(language) is HandwritingModelStatus.Downloading
                ) {
                    onResult(getCachedStatus(language))
                    return@isModelDownloaded
                }
                val next = HandwritingModelStatus.Error(
                    message = error.localizedMessage,
                    kind = HandwritingModelErrorKind.CHECK,
                )
                updateStatus(language, next)
                onResult(next)
            },
        )
    }

    override fun download(
        language: HandwritingLanguage,
        onStateChange: (HandwritingModelStatus) -> Unit,
    ) {
        val current = getCachedStatus(language)
        if (current is HandwritingModelStatus.Downloading) {
            onStateChange(current)
            return
        }
        if (current is HandwritingModelStatus.Installed) {
            onStateChange(current)
            return
        }
        if (!connectivityChecker.isOnline()) {
            cancelTicker(language)
            bumpOperationVersion(language)
            val offline = HandwritingModelStatus.Error(
                message = null,
                kind = HandwritingModelErrorKind.OFFLINE,
            )
            updateStatus(language, offline)
            onStateChange(offline)
            return
        }

        cancelTicker(language)
        val version = bumpOperationVersion(language)
        val initialDownloading = HandwritingModelStatus.Downloading(
            elapsedSeconds = 0,
            isSlowConnection = false,
        )
        updateStatus(language, initialDownloading)
        onStateChange(initialDownloading)
        scheduleDownloadTick(language, version, nextElapsedSeconds = 1, onStateChange = onStateChange)

        gateway.downloadModel(
            language = language,
            onSuccess = {
                if ((operationVersions[language] ?: 0L) != version) return@downloadModel
                cancelTicker(language)
                val installed = HandwritingModelStatus.Installed(sizeBytes = null)
                updateStatus(language, installed)
                onStateChange(installed)
                loadDiskSizeAsync(language, version)
            },
            onFailure = { error ->
                if ((operationVersions[language] ?: 0L) != version) return@downloadModel
                cancelTicker(language)
                val failed = HandwritingModelStatus.Error(
                    message = error.localizedMessage,
                    kind = HandwritingModelErrorKind.DOWNLOAD,
                )
                updateStatus(language, failed)
                onStateChange(failed)
            },
        )
    }

    override fun delete(
        language: HandwritingLanguage,
        onComplete: (HandwritingModelStatus) -> Unit,
    ) {
        val current = getCachedStatus(language)
        if (current is HandwritingModelStatus.Downloading) {
            onComplete(current)
            return
        }
        cancelTicker(language)
        val version = bumpOperationVersion(language)
        gateway.deleteModel(
            language = language,
            onSuccess = {
                if ((operationVersions[language] ?: 0L) != version) return@deleteModel
                updateStatus(language, HandwritingModelStatus.NotInstalled)
                onComplete(HandwritingModelStatus.NotInstalled)
            },
            onFailure = { error ->
                if ((operationVersions[language] ?: 0L) != version) return@deleteModel
                val failed = HandwritingModelStatus.Error(
                    message = error.localizedMessage,
                    kind = HandwritingModelErrorKind.DELETE,
                )
                updateStatus(language, failed)
                onComplete(failed)
            },
        )
    }

    override fun getCachedStatus(language: HandwritingLanguage): HandwritingModelStatus =
        statuses[language] ?: HandwritingModelStatus.Unknown

    override fun addListener(listener: (HandwritingLanguage, HandwritingModelStatus) -> Unit) {
        listeners.add(listener)
    }

    override fun removeListener(listener: (HandwritingLanguage, HandwritingModelStatus) -> Unit) {
        listeners.remove(listener)
    }

    private fun scheduleDownloadTick(
        language: HandwritingLanguage,
        version: Long,
        nextElapsedSeconds: Int,
        onStateChange: (HandwritingModelStatus) -> Unit,
    ) {
        activeTickers[language] = scheduler.schedule(TICK_INTERVAL_MS) {
            activeTickers.remove(language)
            if ((operationVersions[language] ?: 0L) != version) return@schedule
            if (nextElapsedSeconds >= DOWNLOAD_TIMEOUT_SECONDS) {
                // Bump version so any late ML Kit callback is ignored after timeout.
                bumpOperationVersion(language)
                val timedOut = HandwritingModelStatus.Error(
                    message = null,
                    kind = HandwritingModelErrorKind.TIMEOUT,
                )
                updateStatus(language, timedOut)
                onStateChange(timedOut)
                return@schedule
            }
            val nextStatus = HandwritingModelStatus.Downloading(
                elapsedSeconds = nextElapsedSeconds,
                isSlowConnection = nextElapsedSeconds >= SLOW_CONNECTION_THRESHOLD_SECONDS,
            )
            updateStatus(language, nextStatus)
            onStateChange(nextStatus)
            scheduleDownloadTick(language, version, nextElapsedSeconds + 1, onStateChange)
        }
    }

    private fun loadDiskSizeAsync(language: HandwritingLanguage, expectedVersion: Long) {
        diskSizeRunner(language) { measuredBytes ->
            if ((operationVersions[language] ?: 0L) != expectedVersion) return@diskSizeRunner
            if (getCachedStatus(language) !is HandwritingModelStatus.Installed) return@diskSizeRunner
            if (measuredBytes != null && measuredBytes > 0L) {
                updateStatus(language, HandwritingModelStatus.Installed(sizeBytes = measuredBytes))
            }
        }
    }

    private fun cancelTicker(language: HandwritingLanguage) {
        activeTickers.remove(language)?.cancel()
    }

    private fun bumpOperationVersion(language: HandwritingLanguage): Long {
        val next = (operationVersions[language] ?: 0L) + 1L
        operationVersions[language] = next
        return next
    }

    private fun updateStatus(language: HandwritingLanguage, status: HandwritingModelStatus) {
        statuses[language] = status
        for (listener in listeners.toList()) {
            listener(language, status)
        }
    }

    companion object {
        const val SLOW_CONNECTION_THRESHOLD_SECONDS = 15
        const val DOWNLOAD_TIMEOUT_SECONDS = 120
        const val TICK_INTERVAL_MS = 1000L
    }
}

internal class MlKitRemoteModelGateway : RemoteModelGateway {

    private val remoteModelManager: RemoteModelManager by lazy { RemoteModelManager.getInstance() }

    override fun isModelDownloaded(
        language: HandwritingLanguage,
        onSuccess: (Boolean) -> Unit,
        onFailure: (Throwable) -> Unit,
    ) {
        val model = resolveModelOrFail(language, onFailure) ?: return
        remoteModelManager.isModelDownloaded(model)
            .addOnSuccessListener(onSuccess)
            .addOnFailureListener(onFailure)
    }

    override fun downloadModel(
        language: HandwritingLanguage,
        onSuccess: () -> Unit,
        onFailure: (Throwable) -> Unit,
    ) {
        val model = resolveModelOrFail(language, onFailure) ?: return
        // User-initiated download: allow Wi-Fi or mobile data per plan decision.
        val conditions = DownloadConditions.Builder().build()
        remoteModelManager.download(model, conditions)
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener(onFailure)
    }

    override fun deleteModel(
        language: HandwritingLanguage,
        onSuccess: () -> Unit,
        onFailure: (Throwable) -> Unit,
    ) {
        val model = resolveModelOrFail(language, onFailure) ?: return
        remoteModelManager.deleteDownloadedModel(model)
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener(onFailure)
    }

    private fun resolveModelOrFail(
        language: HandwritingLanguage,
        onFailure: (Throwable) -> Unit,
    ): DigitalInkRecognitionModel? {
        val identifier = try {
            DigitalInkRecognitionModelIdentifier.fromLanguageTag(language.bcp47Tag)
        } catch (t: Throwable) {
            onFailure(t)
            return null
        }
        if (identifier == null) {
            onFailure(IllegalStateException("Unsupported handwriting model: ${language.bcp47Tag}"))
            return null
        }
        return DigitalInkRecognitionModel.builder(identifier).build()
    }
}

/** Shared singleton synchronizing download/installed/deleted status across IME and Settings. */
object HandwritingModelRegistry {
    @Volatile
    private var cachedManager: HandwritingModelManager? = null

    fun get(context: Context): HandwritingModelManager {
        cachedManager?.let { return it }
        return synchronized(this) {
            cachedManager ?: createManager(context.applicationContext).also { cachedManager = it }
        }
    }

    private fun createManager(appContext: Context): HandwritingModelManager {
        val diskCalculator = AndroidHandwritingModelDiskSizeCalculator(appContext)
        val executor = Executors.newSingleThreadExecutor()
        val mainHandler = Handler(Looper.getMainLooper())
        return DefaultHandwritingModelManager(
            gateway = MlKitRemoteModelGateway(),
            connectivityChecker = AndroidNetworkConnectivityChecker(appContext),
            diskSizeCalculator = diskCalculator,
            scheduler = HandlerDebounceScheduler(mainHandler),
            diskSizeRunner = { language, onMeasured ->
                executor.execute {
                    val bytes = diskCalculator.calculateSizeBytes(language)
                    mainHandler.post { onMeasured(bytes) }
                }
            },
        )
    }
}
