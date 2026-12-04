package me.htetoowai.latkwat.engine.ja

/**
 * Single Kana-to-Kanji dictionary entry ordered by ascending Mozc linguistic [cost].
 */
data class KanjiDictionaryEntry(
    val reading: String,
    val surface: String,
    val cost: Int,
)

/**
 * Pure-Kotlin read interface for offline Japanese Kana-to-Kanji dictionaries.
 *
 * Implementations (e.g., Android `SQLiteDatabase` in `:app` or in-memory test fakes)
 * expose availability plus exact and prefix reading lookups without leaking platform APIs
 * into `:engine-ja`.
 */
interface KanjiDictionaryStore {
    fun isAvailable(): Boolean

    /** Monotonic epoch bumped whenever the backing dictionary opens, reloads, or closes. */
    fun cacheEpoch(): Long = 0L

    fun lookupExact(
        reading: String,
        limit: Int = DEFAULT_EXACT_LIMIT,
    ): List<KanjiDictionaryEntry>

    fun lookupPrefix(
        prefix: String,
        limit: Int = DEFAULT_PREFIX_LIMIT,
    ): List<KanjiDictionaryEntry>

    companion object {
        const val DEFAULT_EXACT_LIMIT: Int = 10
        const val DEFAULT_PREFIX_LIMIT: Int = 6

        /**
         * Returns the exclusive UTF-16 upper bound string for B-tree prefix range scans
         * (`reading >= prefix AND reading < upperBound`), or `null` if [prefix] is empty
         * or ends with `Char.MAX_VALUE`.
         */
        fun prefixUpperBound(prefix: String): String? {
            if (prefix.isEmpty()) return null
            val last = prefix.last()
            if (last == Char.MAX_VALUE) return null
            return prefix.dropLast(1) + (last.code + 1).toChar()
        }
    }
}
