package me.htetoowai.latkwat.clipboard

import java.nio.charset.StandardCharsets
import me.htetoowai.latkwat.updater.PureJsonReader

/** Pure-Kotlin JSON encoder and defensive `PureJsonReader` decoder (`schemaVersion = 1`). */
object ClipboardHistoryCodec {
    const val SCHEMA_VERSION: Int = 1

    fun encodeJson(snapshot: ClipboardSnapshot): String {
        return buildString {
            append('{')
            append("\"schemaVersion\":").append(SCHEMA_VERSION).append(',')
            append("\"recent\":")
            appendClipList(snapshot.recent)
            append(',')
            append("\"pinned\":")
            appendClipList(snapshot.pinned)
            append('}')
        }
    }

    fun decodeJson(rawJson: String): ClipboardSnapshot? {
        if (rawJson.toByteArray(StandardCharsets.UTF_8).size > ClipboardHistoryBounds.MAX_JSON_FILE_BYTES) {
            return null
        }
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) return null

        val root = PureJsonReader(trimmed).readRootObject() ?: return null
        val schemaVersion = (root["schemaVersion"] as? Long)?.toInt() ?: return null
        if (schemaVersion != SCHEMA_VERSION) return null

        val recentRaw = root["recent"] as? List<*> ?: emptyList<Any?>()
        val pinnedRaw = root["pinned"] as? List<*> ?: emptyList<Any?>()

        val pinned = decodeClipList(pinnedRaw, pinned = true)
        val pinnedTexts = pinned.mapTo(HashSet()) { it.text }
        val recent = decodeClipList(recentRaw, pinned = false)
            .filter { it.text !in pinnedTexts }
            .distinctBy { it.text }
            .take(ClipboardHistoryBounds.MAX_RECENT_CLIPS)

        return ClipboardSnapshot(
            recent = recent,
            pinned = pinned.distinctBy { it.text },
        )
    }

    private fun decodeClipList(rawList: List<*>, pinned: Boolean): List<ClipboardClip> {
        val result = ArrayList<ClipboardClip>(rawList.size)
        val seenIds = HashSet<String>()
        for (entry in rawList) {
            @Suppress("UNCHECKED_CAST")
            val map = entry as? Map<String, Any?> ?: continue
            val id = (map["id"] as? String)?.takeIf { it.isNotBlank() } ?: continue
            val rawText = map["text"] as? String ?: continue
            if (!ClipboardSensitivityFilter.isCapturableText(rawText, isSensitive = false)) continue
            val createdAt = (map["createdAtEpochMs"] as? Long)?.takeIf { it > 0L } ?: continue
            if (!seenIds.add(id)) continue
            result += ClipboardClip(
                id = id,
                text = rawText,
                createdAtEpochMs = createdAt,
                pinned = pinned,
            )
        }
        return result
    }

    private fun StringBuilder.appendClipList(clips: List<ClipboardClip>) {
        append('[')
        for ((index, clip) in clips.withIndex()) {
            if (index > 0) append(',')
            append('{')
            append("\"id\":")
            appendJsonString(clip.id)
            append(",\"text\":")
            appendJsonString(clip.text)
            append(",\"createdAtEpochMs\":")
            append(clip.createdAtEpochMs)
            append('}')
        }
        append(']')
    }

    private fun StringBuilder.appendJsonString(value: String) {
        append('"')
        for (ch in value) {
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        append("\\u")
                        append(ch.code.toString(16).padStart(4, '0'))
                    } else {
                        append(ch)
                    }
                }
            }
        }
        append('"')
    }
}
