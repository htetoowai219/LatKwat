package me.htetoowai.latkwat.handwriting

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class HandwritingModelDiskSizeCalculatorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `recursively sums matching language directories and skips false substring matches`() {
        val noBackupDir = tempFolder.newFolder("no_backup")
        val filesDir = tempFolder.newFolder("files")

        val mlkitDir = File(noBackupDir, "com.google.mlkit.vision.digitalink/models").apply { mkdirs() }
        val burmeseModelDir = File(mlkitDir, "my-Zsym").apply { mkdirs() }
        File(burmeseModelDir, "weights.tflite").writeBytes(ByteArray(1200))
        File(File(burmeseModelDir, "sub").apply { mkdirs() }, "vocab.txt").writeBytes(ByteArray(800))

        // Unrelated directories that happen to contain "my" as a substring must NOT match.
        val unrelatedDir = File(mlkitDir, "dummy_cache").apply { mkdirs() }
        File(unrelatedDir, "enemy_model.bin").writeBytes(ByteArray(5000))

        // Empty language_packs and unrelated filesDir files must never leak into handwriting sizes.
        val langPackDir = File(filesDir, "language_packs/my").apply { mkdirs() }
        File(langPackDir, "my_pack.bin").writeBytes(ByteArray(9000))
        val dataStoreDir = File(filesDir, "datastore").apply { mkdirs() }
        File(dataStoreDir, "my.preferences_pb").writeBytes(ByteArray(4000))
        val otherFilesDir = File(filesDir, "other").apply { mkdirs() }
        File(otherFilesDir, "my_notes.txt").writeBytes(ByteArray(3000))

        // English model under filesDir ML Kit directory.
        val filesMlkitDir = File(filesDir, "com.google.mlkit.digitalink/models").apply { mkdirs() }
        val englishFile = File(filesMlkitDir, "en.tflite")
        englishFile.writeBytes(ByteArray(3456))

        // Japanese model under ML Kit models directory plus false substring lookalike ("java").
        val japaneseModelDir = File(mlkitDir, "ja").apply { mkdirs() }
        File(japaneseModelDir, "ja_recognizer.tflite").writeBytes(ByteArray(4100))
        val javaLookalikeDir = File(mlkitDir, "java").apply { mkdirs() }
        File(javaLookalikeDir, "rt.bin").writeBytes(ByteArray(9999))
        val jaPackDir = File(filesDir, "language_packs/ja").apply { mkdirs() }
        File(jaPackDir, "ja_kanji.db").writeBytes(ByteArray(12_000))

        val calculator = AndroidHandwritingModelDiskSizeCalculator(listOf(noBackupDir, filesDir))

        assertEquals(2000L, calculator.calculateSizeBytes(HandwritingLanguage.BURMESE))
        assertEquals(3456L, calculator.calculateSizeBytes(HandwritingLanguage.ENGLISH))
        assertEquals(4100L, calculator.calculateSizeBytes(HandwritingLanguage.JAPANESE))
    }

    @Test
    fun `returns null when no matching non-empty files exist`() {
        val emptyRoot = tempFolder.newFolder("empty")
        val calculator = AndroidHandwritingModelDiskSizeCalculator(listOf(emptyRoot, null))

        assertNull(calculator.calculateSizeBytes(HandwritingLanguage.BURMESE))
        assertNull(calculator.calculateSizeBytes(HandwritingLanguage.ENGLISH))
        assertNull(calculator.calculateSizeBytes(HandwritingLanguage.JAPANESE))
    }

    @Test
    fun `formatModelSizeMb formats megabytes consistently and avoids zero for tiny files`() {
        assertEquals("18.4 MB", formatModelSizeMb((18.4 * 1024.0 * 1024.0).toLong()))
        assertEquals("0.1 MB", formatModelSizeMb(1024L))
    }
}
