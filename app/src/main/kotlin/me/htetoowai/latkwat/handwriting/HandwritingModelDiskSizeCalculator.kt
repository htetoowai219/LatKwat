package me.htetoowai.latkwat.handwriting

import android.content.Context
import java.io.File
import java.util.Locale

/** Computes on-disk footprint of an installed offline handwriting model, or `null` if unknown. */
internal fun interface HandwritingModelDiskSizeCalculator {
    fun calculateSizeBytes(language: HandwritingLanguage): Long?
}

/**
 * Recursively inspects ML Kit digital-ink storage directories under `noBackupFilesDir` and
 * `filesDir`, matching [HandwritingLanguage.bcp47Tag] on segment boundaries.
 */
internal class AndroidHandwritingModelDiskSizeCalculator(
    private val roots: List<File?>,
) : HandwritingModelDiskSizeCalculator {

    constructor(context: Context) : this(
        roots = listOf(
            context.applicationContext.noBackupFilesDir,
            context.applicationContext.filesDir,
        ),
    )

    override fun calculateSizeBytes(language: HandwritingLanguage): Long? = runCatching {
        val tag = language.bcp47Tag.lowercase(Locale.ROOT)
        var totalBytes = 0L

        for (root in roots) {
            if (root == null || !root.exists() || !root.isDirectory) continue
            val children = root.listFiles() ?: continue
            for (child in children) {
                totalBytes += sumMatchingBytes(
                    node = child,
                    tagLower = tag,
                    insideMlKitScope = false,
                    insideMatchedTag = false,
                )
            }
        }

        totalBytes.takeIf { it > 0L }
    }.getOrNull()

    private fun sumMatchingBytes(
        node: File,
        tagLower: String,
        insideMlKitScope: Boolean,
        insideMatchedTag: Boolean,
    ): Long {
        if (!node.exists()) return 0L
        val lowerName = node.name.lowercase(Locale.ROOT)
        if (node.isDirectory && lowerName in EXCLUDED_DIRECTORIES) {
            return 0L
        }

        val nowInMlKit = insideMlKitScope ||
            lowerName.contains("digitalink") ||
            lowerName.contains("mlkit")
        val nowMatchedTag = insideMatchedTag || matchesTagOnBoundary(node.name, tagLower)

        if (node.isFile) {
            return if (nowInMlKit && nowMatchedTag) node.length() else 0L
        }
        if (!node.isDirectory) return 0L

        val children = node.listFiles() ?: return 0L
        var sum = 0L
        for (child in children) {
            sum += sumMatchingBytes(
                node = child,
                tagLower = tagLower,
                insideMlKitScope = nowInMlKit,
                insideMatchedTag = nowMatchedTag,
            )
        }
        return sum
    }

    companion object {
        private val EXCLUDED_DIRECTORIES = setOf("language_packs", "datastore")
        private val BOUNDARY_DELIMITERS = charArrayOf('-', '_', '.')

        internal fun matchesTagOnBoundary(name: String, tagLower: String): Boolean {
            if (name.isEmpty() || tagLower.isEmpty()) return false
            val segments = name.lowercase(Locale.ROOT).split(*BOUNDARY_DELIMITERS)
            return segments.any { it == tagLower }
        }
    }
}

/** Formats a positive byte count as a human-readable megabyte string (e.g. `"18.4 MB"`). */
fun formatModelSizeMb(sizeBytes: Long): String {
    val rawMb = sizeBytes.toDouble() / (1024.0 * 1024.0)
    val clampedMb = if (sizeBytes > 0L && rawMb < 0.1) 0.1 else rawMb
    return String.format(Locale.US, "%.1f MB", clampedMb)
}
