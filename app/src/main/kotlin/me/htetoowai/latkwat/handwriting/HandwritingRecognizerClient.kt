package me.htetoowai.latkwat.handwriting

import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognition
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizer
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizerOptions
import com.google.mlkit.vision.digitalink.recognition.Ink

/** Lightweight touch point for handwriting ink capture decoupled from ML Kit types. */
data class InkPoint(
    val x: Float,
    val y: Float,
    val timestampMs: Long,
)

/** Single continuous finger/stylus stroke made up of [InkPoint] samples. */
data class InkStroke(
    val points: List<InkPoint>,
)

/** Async digital-ink recognition client interface isolated for pure JUnit testing. */
interface HandwritingRecognizerClient {
    fun recognize(
        language: HandwritingLanguage,
        strokes: List<InkStroke>,
        onSuccess: (List<String>) -> Unit,
        onFailure: (Throwable) -> Unit,
    )

    fun invalidate(language: HandwritingLanguage)

    fun close()
}

/** ML Kit [DigitalInkRecognizer] wrapper keeping only one recognizer instance open at a time. */
class MlKitHandwritingRecognizerClient : HandwritingRecognizerClient {

    private var cachedLanguage: HandwritingLanguage? = null
    private var cachedRecognizer: DigitalInkRecognizer? = null

    override fun recognize(
        language: HandwritingLanguage,
        strokes: List<InkStroke>,
        onSuccess: (List<String>) -> Unit,
        onFailure: (Throwable) -> Unit,
    ) {
        if (strokes.isEmpty()) {
            onSuccess(emptyList())
            return
        }

        val recognizer = try {
            getOrCreateRecognizer(language)
        } catch (t: Throwable) {
            onFailure(t)
            return
        }

        val inkBuilder = Ink.builder()
        for (stroke in strokes) {
            if (stroke.points.isEmpty()) continue
            val strokeBuilder = Ink.Stroke.builder()
            for (point in stroke.points) {
                strokeBuilder.addPoint(Ink.Point.create(point.x, point.y, point.timestampMs))
            }
            inkBuilder.addStroke(strokeBuilder.build())
        }

        recognizer.recognize(inkBuilder.build())
            .addOnSuccessListener { result ->
                onSuccess(result.candidates.map { it.text })
            }
            .addOnFailureListener(onFailure)
    }

    override fun invalidate(language: HandwritingLanguage) {
        if (cachedLanguage == language) {
            close()
        }
    }

    override fun close() {
        cachedRecognizer?.close()
        cachedRecognizer = null
        cachedLanguage = null
    }

    private fun getOrCreateRecognizer(language: HandwritingLanguage): DigitalInkRecognizer {
        val existing = cachedRecognizer
        if (existing != null && cachedLanguage == language) {
            return existing
        }
        close()
        val identifier = DigitalInkRecognitionModelIdentifier.fromLanguageTag(language.bcp47Tag)
            ?: throw IllegalStateException("Unsupported handwriting model: ${language.bcp47Tag}")
        val model = DigitalInkRecognitionModel.builder(identifier).build()
        val recognizer = DigitalInkRecognition.getClient(
            DigitalInkRecognizerOptions.builder(model).build(),
        )
        cachedLanguage = language
        cachedRecognizer = recognizer
        return recognizer
    }
}
