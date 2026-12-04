package me.htetoowai.latkwat.languages

import java.io.File

/** Provenance of a language pack shown on the Languages tab. */
enum class LanguagePackSource {
    BUNDLED,
    DOWNLOADABLE,
}

/** Availability / lifecycle status of a language pack. */
sealed interface LanguagePackStatus {
    data object Bundled : LanguagePackStatus
    data object Available : LanguagePackStatus
    data class Downloading(val progressPercent: Int? = null) : LanguagePackStatus
    data class Installed(val sizeBytes: Long? = null) : LanguagePackStatus
    data object ComingSoon : LanguagePackStatus
    data class Error(val message: String) : LanguagePackStatus
}

/** Metadata describing a bundled or downloadable language pack entry. */
data class LanguagePackManifestEntry(
    val id: String,
    val displayName: String,
    val nativeName: String,
    val localeTag: String,
    val version: Int,
    val estimatedSizeMb: Int,
    val source: LanguagePackSource,
    val payloadFileName: String? = null,
    val isComingSoon: Boolean = false,
    val downloadUrl: String? = null,
    val sha256: String? = null,
    val isGzipped: Boolean = false,
)

/** Paired manifest metadata and resolved runtime status for UI presentation. */
data class LanguagePackItem(
    val manifest: LanguagePackManifestEntry,
    val status: LanguagePackStatus,
)

/**
 * Pure-Kotlin JSON codec for [LanguagePackManifestEntry] so local JVM unit tests work
 * without Android `org.json` stubs.
 */
object LanguagePackManifestCodec {

    fun encode(entry: LanguagePackManifestEntry): String = buildString {
        append('{')
        appendStringField("id", entry.id, trailingComma = true)
        appendStringField("displayName", entry.displayName, trailingComma = true)
        appendStringField("nativeName", entry.nativeName, trailingComma = true)
        appendStringField("localeTag", entry.localeTag, trailingComma = true)
        append("\"version\":").append(entry.version).append(',')
        append("\"estimatedSizeMb\":").append(entry.estimatedSizeMb).append(',')
        appendStringField("source", entry.source.name, trailingComma = true)
        appendNullableStringField("payloadFileName", entry.payloadFileName, trailingComma = true)
        append("\"isComingSoon\":").append(entry.isComingSoon).append(',')
        appendNullableStringField("downloadUrl", entry.downloadUrl, trailingComma = true)
        appendNullableStringField("sha256", entry.sha256, trailingComma = true)
        append("\"isGzipped\":").append(entry.isGzipped)
        append('}')
    }

    fun decode(json: String): LanguagePackManifestEntry? {
        val fields = parseFlatJsonObject(json) ?: return null
        val id = fields["id"] as? String ?: return null
        val displayName = fields["displayName"] as? String ?: return null
        val nativeName = fields["nativeName"] as? String ?: return null
        val localeTag = fields["localeTag"] as? String ?: return null
        val version = (fields["version"] as? Number)?.toInt() ?: return null
        val estimatedSizeMb = (fields["estimatedSizeMb"] as? Number)?.toInt() ?: return null
        val sourceRaw = fields["source"] as? String ?: return null
        val source = LanguagePackSource.entries.firstOrNull { it.name == sourceRaw } ?: return null
        val payloadFileName = fields["payloadFileName"] as? String
        val isComingSoon = (fields["isComingSoon"] as? Boolean) ?: false
        val downloadUrl = fields["downloadUrl"] as? String
        val sha256 = fields["sha256"] as? String
        val isGzipped = (fields["isGzipped"] as? Boolean) ?: false
        return LanguagePackManifestEntry(
            id = id,
            displayName = displayName,
            nativeName = nativeName,
            localeTag = localeTag,
            version = version,
            estimatedSizeMb = estimatedSizeMb,
            source = source,
            payloadFileName = payloadFileName,
            isComingSoon = isComingSoon,
            downloadUrl = downloadUrl,
            sha256 = sha256,
            isGzipped = isGzipped,
        )
    }

    private fun StringBuilder.appendNullableStringField(
        key: String,
        value: String?,
        trailingComma: Boolean,
    ) {
        if (value != null) {
            appendStringField(key, value, trailingComma = trailingComma)
        } else {
            append('"').append(escapeJson(key)).append("\":null")
            if (trailingComma) append(',')
        }
    }

    private fun StringBuilder.appendStringField(
        key: String,
        value: String,
        trailingComma: Boolean,
    ) {
        append('"').append(escapeJson(key)).append("\":\"")
        append(escapeJson(value)).append('"')
        if (trailingComma) append(',')
    }

    private fun escapeJson(value: String): String = buildString(value.length + 8) {
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }

    private fun parseFlatJsonObject(raw: String): Map<String, Any?>? {
        val text = raw.trim()
        if (!text.startsWith("{") || !text.endsWith("}")) return null
        val result = linkedMapOf<String, Any?>()
        var index = 1
        val end = text.length - 1

        fun skipWhitespace() {
            while (index < end && text[index].isWhitespace()) index++
        }

        fun readString(): String? {
            if (index >= end || text[index] != '"') return null
            index++
            val sb = StringBuilder()
            while (index < end) {
                val ch = text[index++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (index >= end) return null
                        when (val esc = text[index++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (index + 4 > end) return null
                                val hex = text.substring(index, index + 4)
                                val code = hex.toIntOrNull(16) ?: return null
                                sb.append(code.toChar())
                                index += 4
                            }
                            else -> return null
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            return null
        }

        skipWhitespace()
        while (index < end) {
            val key = readString() ?: return null
            skipWhitespace()
            if (index >= end || text[index] != ':') return null
            index++
            skipWhitespace()
            if (index >= end) return null

            val value: Any? = when (text[index]) {
                '"' -> readString() ?: return null
                't', 'f' -> {
                    when {
                        text.startsWith("true", index) -> {
                            index += 4
                            true
                        }
                        text.startsWith("false", index) -> {
                            index += 5
                            false
                        }
                        else -> return null
                    }
                }
                'n' -> {
                    if (!text.startsWith("null", index)) return null
                    index += 4
                    null
                }
                else -> {
                    val start = index
                    while (index < end && (text[index].isDigit() || text[index] == '-')) {
                        index++
                    }
                    text.substring(start, index).toLongOrNull() ?: return null
                }
            }
            result[key] = value
            skipWhitespace()
            if (index < end) {
                if (text[index] != ',') return null
                index++
                skipWhitespace()
            }
        }
        return result
    }
}

/**
 * Manages persisted downloadable language-pack directories under `<filesDir>/language_packs/<packId>/`.
 */
class LanguagePackStorage(
    private val rootDir: File,
) {
    fun packDir(packId: String): File {
        requireValidPackId(packId)
        return File(rootDir, packId)
    }

    fun savePack(manifest: LanguagePackManifestEntry, payloadBytes: ByteArray): Long {
        val dir = preparePackDir(manifest.id)
        val payloadName = manifest.payloadFileName ?: DEFAULT_PAYLOAD_FILE_NAME
        requireValidFileName(payloadName)
        writeAtomic(File(dir, payloadName), payloadBytes)
        writeManifestAtomic(dir, manifest)
        return calculatePackSizeBytes(manifest.id)
    }

    fun savePackFromFile(manifest: LanguagePackManifestEntry, sourceFile: File): Long {
        require(sourceFile.isFile) { "Source payload file does not exist: ${sourceFile.name}" }
        val dir = preparePackDir(manifest.id)
        val payloadName = manifest.payloadFileName ?: DEFAULT_PAYLOAD_FILE_NAME
        requireValidFileName(payloadName)
        val targetPayload = File(dir, payloadName)
        val tempPayload = File(dir, "$payloadName.tmp")
        try {
            sourceFile.inputStream().use { input ->
                tempPayload.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            replaceAtomically(tempPayload, targetPayload)
        } catch (t: Throwable) {
            tempPayload.delete()
            throw t
        }
        writeManifestAtomic(dir, manifest)
        return calculatePackSizeBytes(manifest.id)
    }

    fun packPayloadFile(packId: String): File? {
        if (!isValidPackId(packId)) return null
        val dir = File(rootDir, packId)
        val parsed = readValidManifest(dir) ?: return null
        val expectedPayload = parsed.payloadFileName ?: DEFAULT_PAYLOAD_FILE_NAME
        if (!isValidFileName(expectedPayload)) return null
        return File(dir, expectedPayload).takeIf { it.isFile }
    }

    fun readInstalledManifests(): List<LanguagePackManifestEntry> {
        val children = rootDir.listFiles() ?: return emptyList()
        return children.mapNotNull { dir ->
            val parsed = readValidManifest(dir) ?: return@mapNotNull null
            val expectedPayload = parsed.payloadFileName ?: DEFAULT_PAYLOAD_FILE_NAME
            if (!isValidFileName(expectedPayload)) return@mapNotNull null
            if (!File(dir, expectedPayload).isFile) return@mapNotNull null
            parsed
        }
    }

    private fun preparePackDir(packId: String): File {
        requireValidPackId(packId)
        val dir = packDir(packId)
        if (!dir.exists() && !dir.mkdirs()) {
            throw IllegalStateException("Unable to create language pack directory for $packId")
        }
        return dir
    }

    private fun writeManifestAtomic(dir: File, manifest: LanguagePackManifestEntry) {
        val manifestJson = LanguagePackManifestCodec.encode(manifest)
        writeAtomic(File(dir, MANIFEST_FILE_NAME), manifestJson.toByteArray(Charsets.UTF_8))
    }

    private fun readValidManifest(dir: File): LanguagePackManifestEntry? {
        if (!dir.isDirectory || !isValidPackId(dir.name)) return null
        val manifestFile = File(dir, MANIFEST_FILE_NAME)
        if (!manifestFile.isFile) return null
        val jsonText = runCatching { manifestFile.readText(Charsets.UTF_8) }.getOrNull()
            ?: return null
        val parsed = LanguagePackManifestCodec.decode(jsonText) ?: return null
        return parsed.takeIf { it.id == dir.name }
    }

    fun isPackInstalled(packId: String): Boolean {
        if (!VALID_PACK_ID_REGEX.matches(packId)) return false
        return readInstalledManifests().any { it.id == packId }
    }

    fun calculatePackSizeBytes(packId: String): Long {
        val dir = packDir(packId)
        if (!dir.exists()) return 0L
        return recursiveSizeBytes(dir)
    }

    fun deletePack(packId: String): Boolean {
        val dir = packDir(packId)
        if (!dir.exists()) return true
        return dir.deleteRecursively()
    }

    private fun writeAtomic(targetFile: File, bytes: ByteArray) {
        val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
        try {
            tempFile.writeBytes(bytes)
            replaceAtomically(tempFile, targetFile)
        } catch (t: Throwable) {
            tempFile.delete()
            throw t
        }
    }

    private fun replaceAtomically(tempFile: File, targetFile: File) {
        if (tempFile.renameTo(targetFile)) {
            return
        }
        if (targetFile.exists() && !targetFile.delete()) {
            tempFile.delete()
            throw IllegalStateException("Failed to replace ${targetFile.name}")
        }
        if (!tempFile.renameTo(targetFile)) {
            tempFile.delete()
            throw IllegalStateException("Failed to finalize ${targetFile.name}")
        }
    }

    private fun recursiveSizeBytes(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        val children = file.listFiles() ?: return 0L
        var total = 0L
        for (child in children) {
            total += recursiveSizeBytes(child)
        }
        return total
    }

    companion object {
        const val ROOT_DIR_NAME = "language_packs"
        const val MANIFEST_FILE_NAME = "manifest.json"
        const val DEFAULT_PAYLOAD_FILE_NAME = "pack.bin"
        private val VALID_PACK_ID_REGEX = Regex("^[a-z0-9_-]+$")
        private val VALID_FILE_NAME_REGEX = Regex("^[a-zA-Z0-9._-]+$")

        fun isValidPackId(packId: String): Boolean = VALID_PACK_ID_REGEX.matches(packId)

        fun requireValidPackId(packId: String) {
            require(isValidPackId(packId)) {
                "Invalid language pack id: '$packId'"
            }
        }

        private fun isValidFileName(fileName: String): Boolean =
            VALID_FILE_NAME_REGEX.matches(fileName) && fileName != "." && !fileName.contains("..")

        private fun requireValidFileName(fileName: String) {
            require(isValidFileName(fileName)) {
                "Invalid language pack payload file name: '$fileName'"
            }
        }
    }
}
