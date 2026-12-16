package me.htetoowai.latkwat.clipboard

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build

/**
 * Shared clipboard text extractor and Android 13+ (`API 33+`) sensitivity gate.
 * Rejects `ClipDescription.EXTRA_IS_SENSITIVE` clips, blank text, and oversized payloads.
 */
object ClipboardSensitivityFilter {

    /** Returns true when Android 13+ marks the clip as sensitive (e.g., passwords/OTPs). */
    fun isSensitiveFlagActive(
        extraIsSensitive: Boolean,
        sdkInt: Int = Build.VERSION.SDK_INT,
    ): Boolean = sdkInt >= Build.VERSION_CODES.TIRAMISU && extraIsSensitive

    /** Pure check for whether [text] may be persisted locally or surfaced as Quick-Paste. */
    fun isCapturableText(
        text: String?,
        isSensitive: Boolean,
    ): Boolean {
        if (isSensitive || text == null || text.isBlank()) return false
        return text.length <= ClipboardHistoryBounds.MAX_CLIP_TEXT_CHARS
    }

    /** Returns validated plain text or null if sensitive, blank, null, or oversized. */
    fun sanitizeCapturableText(
        rawText: CharSequence?,
        isSensitive: Boolean,
    ): String? {
        val text = rawText?.toString() ?: return null
        return text.takeIf { isCapturableText(it, isSensitive) }
    }

    /** Returns true if [clip] is marked sensitive on Android 13+ (`API 33+`), safely handling malformed extras. */
    fun isClipSensitive(
        clip: ClipData?,
        sdkInt: Int = Build.VERSION.SDK_INT,
    ): Boolean {
        if (clip == null || sdkInt < Build.VERSION_CODES.TIRAMISU) return false
        return try {
            val flagged = clip.description?.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE, false) ?: false
            isSensitiveFlagActive(flagged, sdkInt)
        } catch (_: RuntimeException) {
            false
        }
    }

    /** Extracts non-sensitive plain text from [clip], respecting [sdkInt] sensitivity rules. */
    fun extractNonSensitiveClipText(
        context: Context,
        clip: ClipData?,
        sdkInt: Int = Build.VERSION.SDK_INT,
    ): String? {
        if (clip == null || clip.itemCount <= 0) return null
        if (isClipSensitive(clip, sdkInt)) return null
        val rawText = try {
            clip.getItemAt(0).coerceToText(context)?.toString()
        } catch (_: RuntimeException) {
            null
        }
        return sanitizeCapturableText(rawText, isSensitive = false)
    }

    /** Safely reads the system [ClipboardManager] primary clip while enforcing sensitivity rules. */
    fun readNonSensitivePrimaryClipText(
        context: Context,
        sdkInt: Int = Build.VERSION.SDK_INT,
    ): String? {
        return try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                ?: return null
            extractNonSensitiveClipText(context, clipboard.primaryClip, sdkInt)
        } catch (_: RuntimeException) {
            null
        }
    }
}
