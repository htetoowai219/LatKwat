package me.htetoowai.latkwat.engine.ja

/**
 * Offline Kana-to-Kanji [KanaCandidateProvider] backed by [KanjiDictionaryStore].
 *
 * Ranking order for non-empty Hiragana readings when [store] is available:
 * 1. Exact Kanji/conversion matches ordered by ascending Mozc cost, or a greedy
 *    longest-prefix segmented conversion when no full-reading exact match exists.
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

    override fun candidatesFor(hiraganaReading: String): List<String> {
        if (hiraganaReading.isEmpty()) return emptyList()
        if (!store.isAvailable()) return fallback.candidatesFor(hiraganaReading)

        val exact = store.lookupExact(hiraganaReading, exactLimit)
            .sortedBy { it.cost }
            .map { it.surface }

        val kana = fallback.candidatesFor(hiraganaReading)

        val primary = if (exact.isNotEmpty()) {
            exact
        } else if (hiraganaReading.length > 1) {
            val segmented = segmentLongestPrefix(hiraganaReading)
            if (segmented != hiraganaReading) listOf(segmented) else emptyList()
        } else {
            emptyList()
        }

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

    private fun segmentLongestPrefix(reading: String): String {
        val segmentCache = HashMap<String, String?>().apply {
            // Only called when exact lookup for full reading returned empty.
            put(reading, null)
        }
        val out = StringBuilder(reading.length)
        var index = 0

        while (index < reading.length) {
            val maxLen = minOf(maxSegmentLength, reading.length - index)
            var matchedSurface: String? = null
            var matchedLen = 0

            for (len in maxLen downTo 1) {
                val sub = reading.substring(index, index + len)
                val cached = if (segmentCache.containsKey(sub)) {
                    segmentCache[sub]
                } else {
                    store.lookupExact(sub, 1)
                        .minByOrNull { it.cost }
                        ?.surface
                        .also { segmentCache[sub] = it }
                }
                if (cached != null) {
                    matchedSurface = cached
                    matchedLen = len
                    break
                }
            }

            if (matchedSurface != null) {
                out.append(matchedSurface)
                index += matchedLen
            } else {
                out.append(reading[index])
                index += 1
            }
        }

        return out.toString()
    }

    companion object {
        const val MAX_CANDIDATES: Int = 16
        const val MAX_SEGMENT_LENGTH: Int = 12
    }
}
