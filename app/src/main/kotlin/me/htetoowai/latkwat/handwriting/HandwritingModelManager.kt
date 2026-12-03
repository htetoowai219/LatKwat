package me.htetoowai.latkwat.handwriting

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier
import java.util.EnumMap

/** Category of a failed handwriting model operation so UI shows accurate error & action copy. */
enum class HandwritingModelErrorKind {
    DOWNLOAD,
    DELETE,
    CHECK,
}

/** Download/availability state of a single offline handwriting language pack. */
sealed interface HandwritingModelStatus {
    data object Unknown : HandwritingModelStatus
    data object NotInstalled : HandwritingModelStatus
    data object Downloading : HandwritingModelStatus
    data object Installed : HandwritingModelStatus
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
) : HandwritingModelManager {

    private val statuses = EnumMap<HandwritingLanguage, HandwritingModelStatus>(
        HandwritingLanguage::class.java,
    ).apply {
        HandwritingLanguage.entries.forEach { put(it, HandwritingModelStatus.Unknown) }
    }
    private val operationVersions = EnumMap<HandwritingLanguage, Long>(
        HandwritingLanguage::class.java,
    )
    private val listeners = LinkedHashSet<(HandwritingLanguage, HandwritingModelStatus) -> Unit>()

    override fun checkStatus(
        language: HandwritingLanguage,
        onResult: (HandwritingModelStatus) -> Unit,
    ) {
        val current = getCachedStatus(language)
        if (current == HandwritingModelStatus.Downloading) {
            onResult(current)
            return
        }
        val expectedVersion = operationVersions[language] ?: 0L
        gateway.isModelDownloaded(
            language = language,
            onSuccess = { downloaded ->
                if ((operationVersions[language] ?: 0L) != expectedVersion ||
                    getCachedStatus(language) == HandwritingModelStatus.Downloading
                ) {
                    onResult(getCachedStatus(language))
                    return@isModelDownloaded
                }
                val next = if (downloaded) {
                    HandwritingModelStatus.Installed
                } else {
                    HandwritingModelStatus.NotInstalled
                }
                updateStatus(language, next)
                onResult(next)
            },
            onFailure = { error ->
                if ((operationVersions[language] ?: 0L) != expectedVersion ||
                    getCachedStatus(language) == HandwritingModelStatus.Downloading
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
        if (current == HandwritingModelStatus.Downloading) {
            onStateChange(HandwritingModelStatus.Downloading)
            return
        }
        if (current == HandwritingModelStatus.Installed) {
            onStateChange(HandwritingModelStatus.Installed)
            return
        }

        val version = bumpOperationVersion(language)
        updateStatus(language, HandwritingModelStatus.Downloading)
        onStateChange(HandwritingModelStatus.Downloading)

        gateway.downloadModel(
            language = language,
            onSuccess = {
                if ((operationVersions[language] ?: 0L) != version) return@downloadModel
                updateStatus(language, HandwritingModelStatus.Installed)
                onStateChange(HandwritingModelStatus.Installed)
            },
            onFailure = { error ->
                if ((operationVersions[language] ?: 0L) != version) return@downloadModel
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
        if (getCachedStatus(language) == HandwritingModelStatus.Downloading) {
            onComplete(HandwritingModelStatus.Downloading)
            return
        }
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
    val instance: HandwritingModelManager by lazy {
        DefaultHandwritingModelManager(MlKitRemoteModelGateway())
    }
}
