package me.htetoowai.latkwat.engine.ja

/**
 * Offline Kana-to-Kanji [KanaCandidateProvider] backed by [KanjiDictionaryStore].
 *
 * Ranking order for non-empty Hiragana readings when [store] is available:
 * 1. Exact full-reading Kanji matches ordered by ascending Mozc cost, plus top-K distinct DP
 *    segmented phrases produced by [JapaneseLatticeSegmenter] (with post-word Hiragana particle
 *    preservation), excluding pure Hiragana/Katakana duplicates until step 2.
 * 2. Hiragana and Katakana candidates (from [fallback]).
 * 3. Prefix completions (`reading.startsWith(hiraganaReading)` and `reading != hiraganaReading`).
 *
 * Falls back transparently to [DefaultKanaCandidateProvider] when [store] is unavailable.
 */
class MozcKanaCandidateProvider(
    private val store: KanjiDictionaryStore,
    private val fallback: KanaCandidateProvider = DefaultKanaCandidateProvider(),
    private val exactLimit: Int = KanjiDictionaryStore.DEFAULT_EXACT_LIMIT,
    private val prefixLimit: Int = KanjiDictionaryStore.DEFAULT_PREFIX_LIMIT,
    private val maxCandidates: Int = MAX_CANDIDATES,
    private val maxSegmentLength: Int = MAX_SEGMENT_LENGTH,
) : KanaCandidateProvider {

    private val segmenter = JapaneseLatticeSegmenter(
        store = store,
        maxSegmentLength = maxSegmentLength,
    )

    private val substringFetchLimit: Int =
        maxOf(exactLimit, JapaneseLatticeSegmenter.DEFAULT_SEGMENT_DICT_LIMIT)
    private var lastCacheEpoch: Long = store.cacheEpoch()
    private val substringCache = object : LinkedHashMap<String, List<KanjiDictionaryEntry>>(
        MAX_SUBSTRING_CACHE_ENTRIES + 1,
        0.75f,
        true,
    ) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, List<KanjiDictionaryEntry>>?,
        ): Boolean = size > MAX_SUBSTRING_CACHE_ENTRIES
    }

    fun clearCache() {
        synchronized(substringCache) {
            substringCache.clear()
        }
    }

    override fun candidatesFor(hiraganaReading: String): List<String> {
        if (hiraganaReading.isEmpty()) return emptyList()
        if (!store.isAvailable()) {
            clearCache()
            return fallback.candidatesFor(hiraganaReading)
        }

        val epoch = store.cacheEpoch()
        if (epoch != lastCacheEpoch) {
            synchronized(substringCache) {
                if (epoch != lastCacheEpoch) {
                    substringCache.clear()
                    lastCacheEpoch = epoch
                }
            }
        }

        val exactEntries = lookupExactCached(hiraganaReading, exactLimit)
        val exact = exactEntries.map { it.surface }

        val kana = fallback.candidatesFor(hiraganaReading)
        val katakana = kana.getOrNull(1)

        val segmented = if (hiraganaReading.length > 1) {
            segmenter.segment(
                reading = hiraganaReading,
                precomputedExact = exactEntries,
                lookupExact = ::lookupExactCached,
            ).map { it.surface }
        } else {
            emptyList()
        }

        val primary = (
            exact.filter { it != hiraganaReading } +
                segmented.filter { it != hiraganaReading && it != katakana }
            ).distinct()

        val combinedPrefixFree = (primary + kana).distinct()
        val prefix = if (combinedPrefixFree.size < maxCandidates) {
            store.lookupPrefix(hiraganaReading, prefixLimit)
                .filter { it.reading != hiraganaReading && it.reading.startsWith(hiraganaReading) }
                .sortedWith(compareBy<KanjiDictionaryEntry> { it.reading.length }.thenBy { it.cost })
                .map { it.surface }
        } else {
            emptyList()
        }

        return (combinedPrefixFree + prefix)
            .distinct()
            .take(maxCandidates)
    }

    private fun lookupExactCached(reading: String, limit: Int): List<KanjiDictionaryEntry> {
        if (reading.isEmpty() || limit <= 0) return emptyList()
        val cached = synchronized(substringCache) { substringCache[reading] }
            ?: store.lookupExact(reading, substringFetchLimit)
                .sortedWith(compareBy<KanjiDictionaryEntry> { it.cost }.thenBy { it.surface })
                .also { fetched ->
                    synchronized(substringCache) {
                        substringCache[reading] = fetched
                    }
                }
        return if (cached.size <= limit) cached else cached.take(limit)
    }

    companion object {
        const val MAX_CANDIDATES: Int = 16
        const val MAX_SEGMENT_LENGTH: Int = 12
        const val MAX_SUBSTRING_CACHE_ENTRIES: Int = 512
    }
}
