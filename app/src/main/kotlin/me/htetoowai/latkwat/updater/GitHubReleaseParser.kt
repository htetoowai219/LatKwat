package me.htetoowai.latkwat.updater

/** Single release asset entry returned by `/latest`. */
data class GitHubReleaseAsset(
    val name: String,
    val sizeBytes: Long? = null,
    val browserDownloadUrl: String? = null,
)

/** Parsed `/latest` release payload from the Cloudflare Worker proxy. */
data class GitHubRelease(
    val tagName: String,
    val name: String,
    val body: String,
    val draft: Boolean,
    val prerelease: Boolean,
    val publishedAt: String? = null,
    val htmlUrl: String? = null,
    val assets: List<GitHubReleaseAsset> = emptyList(),
)

/** Actionable release ready to present in the companion UI and download via proxy. */
data class AvailableRelease(
    val tagName: String,
    val version: ReleaseVersion,
    val title: String,
    val releaseNotes: String,
    val apkAssetName: String,
    val apkSizeBytes: Long?,
    val downloadUrl: String,
)

/**
 * Pure-Kotlin GitHub Releases JSON parser, asset selector, and Cloudflare proxy URL builder.
 * Avoids `org.json.JSONObject` so JVM unit tests run without Android framework stubs.
 */
object GitHubReleaseParser {

    private val PATH_SEGMENT_REGEX = Regex("^[a-zA-Z0-9._-]+$")
    private const val MAX_PATH_SEGMENT_LENGTH = 128

    fun parseLatestRelease(json: String): GitHubRelease? {
        val root = PureJsonReader(json).readRootObject() ?: return null
        val tagName = (root["tag_name"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val releaseName = (root["name"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: tagName
        val body = (root["body"] as? String)?.trim().orEmpty()
        val draft = root["draft"] as? Boolean ?: false
        val prerelease = root["prerelease"] as? Boolean ?: false
        val publishedAt = root["published_at"] as? String
        val htmlUrl = root["html_url"] as? String
        val rawAssets = root["assets"] as? List<*> ?: emptyList<Any?>()
        val assets = rawAssets.mapNotNull { item ->
            val assetObj = item as? Map<*, *> ?: return@mapNotNull null
            val assetName = (assetObj["name"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
                ?: return@mapNotNull null
            val sizeBytes = (assetObj["size"] as? Number)?.toLong()?.takeIf { it >= 0L }
            val browserDownloadUrl = assetObj["browser_download_url"] as? String
            GitHubReleaseAsset(
                name = assetName,
                sizeBytes = sizeBytes,
                browserDownloadUrl = browserDownloadUrl,
            )
        }
        return GitHubRelease(
            tagName = tagName,
            name = releaseName,
            body = body,
            draft = draft,
            prerelease = prerelease,
            publishedAt = publishedAt,
            htmlUrl = htmlUrl,
            assets = assets,
        )
    }

    /**
     * Picks the best `.apk` asset matching valid proxy path segment constraints.
     * Prefers non-`debug` APKs, then `universal`, then `release`, then stable filename order.
     */
    fun selectApkAsset(assets: List<GitHubReleaseAsset>): GitHubReleaseAsset? {
        val apkAssets = assets.filter { asset ->
            asset.name.endsWith(".apk", ignoreCase = true) && isValidPathSegment(asset.name)
        }
        if (apkAssets.isEmpty()) return null
        val nonDebugAssets = apkAssets.filterNot { it.name.contains("debug", ignoreCase = true) }
        val pool = nonDebugAssets.ifEmpty { apkAssets }
        return pool.sortedWith(
            compareBy<GitHubReleaseAsset>(
                { !it.name.contains("universal", ignoreCase = true) },
                { !it.name.contains("release", ignoreCase = true) },
                { it.name },
            ),
        ).firstOrNull()
    }

    fun isValidPathSegment(segment: String): Boolean =
        segment.length in 1..MAX_PATH_SEGMENT_LENGTH &&
            segment != "." &&
            !segment.contains("..") &&
            PATH_SEGMENT_REGEX.matches(segment)

    fun buildProxyAssetDownloadUrl(
        proxyBaseUrl: String,
        tagName: String,
        assetName: String,
    ): String? {
        val trimmedBase = proxyBaseUrl.trim().trimEnd('/')
        if (trimmedBase.isEmpty()) return null
        if (!trimmedBase.startsWith("https://") && !trimmedBase.startsWith("http://")) return null
        if (!isValidPathSegment(tagName) || !isValidPathSegment(assetName)) return null
        return "$trimmedBase/download/$tagName/$assetName"
    }

    fun toAvailableRelease(
        release: GitHubRelease,
        currentVersionName: String,
        proxyBaseUrl: String,
    ): AvailableRelease? {
        if (release.draft || release.prerelease) return null
        val version = ReleaseVersion.parse(release.tagName) ?: return null
        if (!version.isNewerThan(currentVersionName)) return null
        val apkAsset = selectApkAsset(release.assets) ?: return null
        val downloadUrl = buildProxyAssetDownloadUrl(
            proxyBaseUrl = proxyBaseUrl,
            tagName = release.tagName,
            assetName = apkAsset.name,
        ) ?: return null
        return AvailableRelease(
            tagName = release.tagName,
            version = version,
            title = release.name,
            releaseNotes = release.body,
            apkAssetName = apkAsset.name,
            apkSizeBytes = apkAsset.sizeBytes,
            downloadUrl = downloadUrl,
        )
    }
}

internal class PureJsonReader(private val input: String) {
    private var index = 0

    fun readRootObject(): Map<String, Any?>? {
        return try {
            skipWhitespace()
            if (index >= input.length || input[index] != '{') return null
            val obj = readObject(depth = 0)
            skipWhitespace()
            if (index != input.length) return null
            obj
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun readValue(depth: Int): Any? {
        skipWhitespace()
        if (index >= input.length) throw IllegalArgumentException("Unexpected end of JSON")
        return when (val ch = input[index]) {
            '{' -> readObject(depth)
            '[' -> readArray(depth)
            '"' -> readString()
            't' -> readLiteral("true", true)
            'f' -> readLiteral("false", false)
            'n' -> readLiteral("null", null)
            '-', in '0'..'9' -> readNumber()
            else -> throw IllegalArgumentException("Unexpected char $ch at $index")
        }
    }

    private fun readObject(depth: Int): Map<String, Any?> {
        if (depth >= MAX_JSON_DEPTH) {
            throw IllegalArgumentException("Max JSON nesting depth exceeded")
        }
        expect('{')
        val result = linkedMapOf<String, Any?>()
        skipWhitespace()
        if (peek() == '}') {
            index++
            return result
        }
        while (true) {
            skipWhitespace()
            val key = readString()
            skipWhitespace()
            expect(':')
            val value = readValue(depth + 1)
            result[key] = value
            skipWhitespace()
            when (peek()) {
                ',' -> index++
                '}' -> {
                    index++
                    return result
                }
                else -> throw IllegalArgumentException("Expected ',' or '}' at $index")
            }
        }
    }

    private fun readArray(depth: Int): List<Any?> {
        if (depth >= MAX_JSON_DEPTH) {
            throw IllegalArgumentException("Max JSON nesting depth exceeded")
        }
        expect('[')
        val result = mutableListOf<Any?>()
        skipWhitespace()
        if (peek() == ']') {
            index++
            return result
        }
        while (true) {
            result += readValue(depth + 1)
            skipWhitespace()
            when (peek()) {
                ',' -> index++
                ']' -> {
                    index++
                    return result
                }
                else -> throw IllegalArgumentException("Expected ',' or ']' at $index")
            }
        }
    }

    companion object {
        private const val MAX_JSON_DEPTH = 64
    }

    private fun readString(): String {
        expect('"')
        val sb = StringBuilder()
        while (index < input.length) {
            when (val ch = input[index++]) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (index >= input.length) throw IllegalArgumentException("Dangling escape")
                    when (val esc = input[index++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (index + 4 > input.length) {
                                throw IllegalArgumentException("Incomplete unicode escape")
                            }
                            val hex = input.substring(index, index + 4)
                            index += 4
                            val codePoint = hex.toIntOrNull(16)
                                ?: throw IllegalArgumentException("Invalid unicode escape: $hex")
                            sb.append(codePoint.toChar())
                        }
                        else -> throw IllegalArgumentException("Invalid escape \\$esc")
                    }
                }
                else -> {
                    if (ch.code < 0x20) throw IllegalArgumentException("Control char in JSON string")
                    sb.append(ch)
                }
            }
        }
        throw IllegalArgumentException("Unterminated string")
    }

    private fun readNumber(): Number {
        val start = index
        if (peek() == '-') index++
        if (index >= input.length || !input[index].isDigit()) {
            throw IllegalArgumentException("Invalid number at $start")
        }
        if (input[index] == '0') {
            index++
        } else {
            while (index < input.length && input[index].isDigit()) index++
        }
        var isFloating = false
        if (index < input.length && input[index] == '.') {
            isFloating = true
            index++
            if (index >= input.length || !input[index].isDigit()) {
                throw IllegalArgumentException("Invalid fraction at $index")
            }
            while (index < input.length && input[index].isDigit()) index++
        }
        if (index < input.length && (input[index] == 'e' || input[index] == 'E')) {
            isFloating = true
            index++
            if (index < input.length && (input[index] == '+' || input[index] == '-')) index++
            if (index >= input.length || !input[index].isDigit()) {
                throw IllegalArgumentException("Invalid exponent at $index")
            }
            while (index < input.length && input[index].isDigit()) index++
        }
        val raw = input.substring(start, index)
        return if (isFloating) {
            raw.toDoubleOrNull() ?: throw IllegalArgumentException("Invalid double: $raw")
        } else {
            raw.toLongOrNull() ?: raw.toDoubleOrNull()
                ?: throw IllegalArgumentException("Invalid number: $raw")
        }
    }

    private fun <T> readLiteral(literal: String, value: T): T {
        if (!input.startsWith(literal, startIndex = index)) {
            throw IllegalArgumentException("Expected $literal at $index")
        }
        index += literal.length
        return value
    }

    private fun skipWhitespace() {
        while (index < input.length && input[index].isWhitespace()) index++
    }

    private fun peek(): Char? = if (index < input.length) input[index] else null

    private fun expect(expected: Char) {
        if (index >= input.length || input[index] != expected) {
            throw IllegalArgumentException("Expected '$expected' at $index")
        }
        index++
    }
}
