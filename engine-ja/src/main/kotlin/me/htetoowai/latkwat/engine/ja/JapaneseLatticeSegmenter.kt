package me.htetoowai.latkwat.engine.ja

/**
 * Pure-Kotlin K-best Viterbi-style DP lattice segmenter over [KanjiDictionaryStore].
 *
 * Weights Mozc dictionary entries with a constant [SEGMENT_BOUNDARY_PENALTY] so multi-kana words
 * outrank fragmented single-kana splits, and injects low-cost Hiragana particle edges at post-word
 * positions (`start > 0`) so grammatical particles stay in Hiragana rather than becoming accidental
 * Kanji homophones.
 */
internal class JapaneseLatticeSegmenter(
    private val store: KanjiDictionaryStore,
    private val maxSegmentLength: Int = MozcKanaCandidateProvider.MAX_SEGMENT_LENGTH,
    private val segmentDictLimit: Int = DEFAULT_SEGMENT_DICT_LIMIT,
    private val beamWidth: Int = DEFAULT_BEAM_WIDTH,
    private val maxLatticeChars: Int = MAX_LATTICE_CHARS,
) {
    internal data class LatticeEdge(
        val start: Int,
        val end: Int,
        val surface: String,
        val cost: Int,
        val isUnknown: Boolean = false,
    )

    internal data class LatticePath(
        val surface: String,
        val cost: Int,
        val hasUnknown: Boolean = false,
    )

    fun segment(
        reading: String,
        precomputedExact: List<KanjiDictionaryEntry>? = null,
        lookupExact: (String, Int) -> List<KanjiDictionaryEntry> = store::lookupExact,
    ): List<LatticePath> {
        if (reading.isEmpty()) return emptyList()

        val bounded = if (reading.length > maxLatticeChars) {
            reading.substring(0, maxLatticeChars)
        } else {
            reading
        }
        val tail = if (reading.length > maxLatticeChars) {
            reading.substring(maxLatticeChars)
        } else {
            ""
        }

        val n = bounded.length
        val segmentCache = HashMap<String, List<KanjiDictionaryEntry>>()
        if (precomputedExact != null && tail.isEmpty()) {
            segmentCache[bounded] = precomputedExact
        }

        val buckets = Array(n + 1) { ArrayList<LatticePath>() }
        buckets[0].add(LatticePath(surface = "", cost = 0, hasUnknown = false))

        for (i in 0 until n) {
            val activePaths = prunePaths(buckets[i], beamWidth)
            if (activePaths.isEmpty()) continue

            val maxLen = minOf(maxSegmentLength, n - i)
            for (len in 1..maxLen) {
                val sub = bounded.substring(i, i + len)
                val edges = buildEdges(
                    start = i,
                    end = i + len,
                    sub = sub,
                    segmentCache = segmentCache,
                    lookupExact = lookupExact,
                )
                if (edges.isEmpty()) continue

                val targetBucket = buckets[i + len]
                for (prefixPath in activePaths) {
                    for (edge in edges) {
                        targetBucket.add(
                            LatticePath(
                                surface = prefixPath.surface + edge.surface,
                                cost = prefixPath.cost + edge.cost,
                                hasUnknown = prefixPath.hasUnknown || edge.isUnknown,
                            ),
                        )
                    }
                }
            }
        }

        val finalPaths = prunePaths(buckets[n], beamWidth)
        val cleanPaths = finalPaths.filter { !it.hasUnknown }
        val selected = if (cleanPaths.isNotEmpty() || !precomputedExact.isNullOrEmpty()) {
            cleanPaths
        } else {
            finalPaths
        }

        return if (tail.isEmpty()) {
            selected
        } else {
            selected.map { it.copy(surface = it.surface + tail) }
        }
    }

    private fun buildEdges(
        start: Int,
        end: Int,
        sub: String,
        segmentCache: MutableMap<String, List<KanjiDictionaryEntry>>,
        lookupExact: (String, Int) -> List<KanjiDictionaryEntry>,
    ): List<LatticeEdge> {
        val dictEntries = segmentCache.getOrPut(sub) {
            lookupExact(sub, segmentDictLimit)
        }
        val particleCost = if (start > 0 && sub in PARTICLES) {
            if (sub.length > 1) PARTICLE_COMPOUND_COST else PARTICLE_SINGLE_COST
        } else {
            null
        }

        if (dictEntries.isEmpty() && particleCost == null) {
            return if (end - start == 1) {
                listOf(
                    LatticeEdge(
                        start = start,
                        end = end,
                        surface = sub,
                        cost = UNKNOWN_CHAR_COST,
                        isUnknown = true,
                    ),
                )
            } else {
                emptyList()
            }
        }

        val edges = ArrayList<LatticeEdge>(dictEntries.size + 1)
        if (particleCost != null) {
            edges.add(
                LatticeEdge(
                    start = start,
                    end = end,
                    surface = sub,
                    cost = particleCost,
                    isUnknown = false,
                ),
            )
        }
        for (entry in dictEntries) {
            if (particleCost != null && entry.surface == sub) continue
            edges.add(
                LatticeEdge(
                    start = start,
                    end = end,
                    surface = entry.surface,
                    cost = entry.cost + SEGMENT_BOUNDARY_PENALTY,
                    isUnknown = false,
                ),
            )
        }
        return edges
    }

    private fun prunePaths(
        raw: List<LatticePath>,
        limit: Int,
    ): List<LatticePath> {
        if (raw.isEmpty()) return emptyList()
        val bestBySurface = HashMap<String, LatticePath>(raw.size)
        for (candidate in raw) {
            val existing = bestBySurface[candidate.surface]
            if (existing == null || candidate.cost < existing.cost) {
                bestBySurface[candidate.surface] = candidate
            }
        }
        val costComparator = compareBy<LatticePath> { it.cost }.thenBy { it.surface }
        val clean = bestBySurface.values.filter { !it.hasUnknown }.sortedWith(costComparator)
        if (clean.size >= limit) return clean.take(limit)
        val unknown = bestBySurface.values.filter { it.hasUnknown }.sortedWith(costComparator)
        return clean + unknown.take(limit - clean.size)
    }

    companion object {
        val PARTICLES: Set<String> = setOf(
            "は", "が", "を", "に", "で", "と", "も", "の", "へ",
            "には", "では", "から", "まで",
        )
        const val SEGMENT_BOUNDARY_PENALTY: Int = 1500
        const val PARTICLE_SINGLE_COST: Int = 2300
        const val PARTICLE_COMPOUND_COST: Int = 2000
        const val UNKNOWN_CHAR_COST: Int = 15000
        const val DEFAULT_SEGMENT_DICT_LIMIT: Int = 5
        const val DEFAULT_BEAM_WIDTH: Int = 8
        const val MAX_LATTICE_CHARS: Int = 48
    }
}
