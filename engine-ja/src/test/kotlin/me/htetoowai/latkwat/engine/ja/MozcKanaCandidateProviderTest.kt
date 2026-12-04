package me.htetoowai.latkwat.engine.ja

import me.htetoowai.latkwat.core.EditorContext
import me.htetoowai.latkwat.core.EngineKeyEvent
import me.htetoowai.latkwat.core.InputAction
import me.htetoowai.latkwat.core.InputBufferContext
import me.htetoowai.latkwat.core.KeyCodes
import me.htetoowai.latkwat.core.KeyboardState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MozcKanaCandidateProviderTest {

    private class FakeKanjiDictionaryStore(
        var available: Boolean = true,
        entries: List<KanjiDictionaryEntry> = emptyList(),
    ) : KanjiDictionaryStore {
        private val allEntries = entries.toList()
        var exactQueryCount: Int = 0
            private set

        override fun isAvailable(): Boolean = available

        override fun lookupExact(reading: String, limit: Int): List<KanjiDictionaryEntry> {
            if (!available) return emptyList()
            exactQueryCount += 1
            return allEntries
                .filter { it.reading == reading }
                .sortedWith(compareBy<KanjiDictionaryEntry> { it.cost }.thenBy { it.surface })
                .take(limit)
        }

        override fun lookupPrefix(prefix: String, limit: Int): List<KanjiDictionaryEntry> {
            if (!available) return emptyList()
            prefixQueryCount += 1
            val upper = KanjiDictionaryStore.prefixUpperBound(prefix) ?: return emptyList()
            return allEntries
                .filter { it.reading > prefix && it.reading < upper }
                .sortedWith(compareBy<KanjiDictionaryEntry> { it.reading.length }.thenBy { it.cost })
                .take(limit)
        }

        var prefixQueryCount: Int = 0
            private set
    }

    @Test
    fun ranksNihongoExactKanjiThenKanaThenPrefixCompletions() {
        val store = FakeKanjiDictionaryStore(
            entries = listOf(
                KanjiDictionaryEntry("にほんご", "日本語", 2800),
                KanjiDictionaryEntry("にほんご", "日本後", 6200),
                KanjiDictionaryEntry("にほんごがく", "日本語学", 4200),
                KanjiDictionaryEntry("にほんごのうりょく", "日本語能力", 5100),
                KanjiDictionaryEntry("にほん", "日本", 2500),
            ),
        )
        val provider = MozcKanaCandidateProvider(store)

        val candidates = provider.candidatesFor("にほんご")
        assertEquals(
            listOf("日本語", "日本後", "にほんご", "ニホンゴ", "日本語学", "日本語能力"),
            candidates,
        )
    }

    @Test
    fun deduplicatesSurfacesAndRespectsCostOrder() {
        val store = FakeKanjiDictionaryStore(
            entries = listOf(
                KanjiDictionaryEntry("き", "木", 3100),
                KanjiDictionaryEntry("き", "気", 2200),
                KanjiDictionaryEntry("きょう", "今日", 2100),
                KanjiDictionaryEntry("きょう", "木", 6500),
            ),
        )
        val provider = MozcKanaCandidateProvider(store)

        assertEquals(listOf("気", "木", "き", "キ", "今日"), provider.candidatesFor("き"))
    }

    @Test
    fun dpLatticeConvertsMultiWordReadingAndSurfacesKBestHomophones() {
        val store = FakeKanjiDictionaryStore(
            entries = listOf(
                KanjiDictionaryEntry("にほんご", "日本語", 2800),
                KanjiDictionaryEntry("にほんご", "日本後", 6200),
                KanjiDictionaryEntry("にほん", "日本", 2500),
                KanjiDictionaryEntry("きょう", "今日", 2100),
            ),
        )
        val provider = MozcKanaCandidateProvider(store)

        val candidates = provider.candidatesFor("にほんごきょう")
        assertEquals(
            listOf("日本語今日", "日本後今日", "にほんごきょう", "ニホンゴキョウ"),
            candidates,
        )
    }

    @Test
    fun dpLatticeSegmentsNihonNoMachiNiWaPreservingParticlesAndRankingHomophones() {
        val store = FakeKanjiDictionaryStore(
            entries = listOf(
                KanjiDictionaryEntry("にほん", "日本", 2500),
                KanjiDictionaryEntry("にほん", "二本", 4500),
                KanjiDictionaryEntry("まち", "町", 2500),
                KanjiDictionaryEntry("まち", "街", 2900),
                KanjiDictionaryEntry("まち", "待ち", 3800),
                KanjiDictionaryEntry("の", "野", 3500),
                KanjiDictionaryEntry("に", "二", 3000),
                KanjiDictionaryEntry("は", "葉", 3200),
                KanjiDictionaryEntry("には", "庭", 3000),
            ),
        )
        val provider = MozcKanaCandidateProvider(store)

        val machi = provider.candidatesFor("まち")
        assertEquals(listOf("町", "街", "待ち", "まち", "マチ"), machi)

        val phrase = provider.candidatesFor("にほんのまちには")
        assertEquals("日本の町には", phrase[0])
        assertEquals("日本の街には", phrase[1])
        assertEquals("日本の待ちには", phrase[2])
        assertTrue(phrase.indexOf("日本の町には") < phrase.indexOf("にほんのまちには"))
        assertTrue(phrase.indexOf("にほんのまちには") < phrase.indexOf("ニホンノマチニハ"))
    }

    @Test
    fun allThirteenParticlesStayHiraganaAfterWordWhileStandaloneReturnsKanjiFirst() {
        val particlesWithKanji = listOf(
            "は" to "葉",
            "が" to "蛾",
            "を" to "尾",
            "に" to "二",
            "で" to "出",
            "と" to "戸",
            "も" to "藻",
            "の" to "野",
            "へ" to "辺",
            "には" to "庭",
            "では" to "出葉",
            "から" to "空",
            "まで" to "迄",
        )
        val entries = buildList {
            add(KanjiDictionaryEntry("まち", "町", 2500))
            for ((reading, kanji) in particlesWithKanji) {
                add(KanjiDictionaryEntry(reading, kanji, 3000))
            }
        }
        val provider = MozcKanaCandidateProvider(FakeKanjiDictionaryStore(entries = entries))

        for ((particle, kanji) in particlesWithKanji) {
            val postWord = provider.candidatesFor("まち$particle")
            assertEquals("Expected particle $particle after 町", "町$particle", postWord.first())

            val standalone = provider.candidatesFor(particle)
            assertEquals("Expected standalone $particle -> $kanji first", kanji, standalone.first())
        }
    }

    @Test
    fun segmentBoundaryPenaltyPrefersWholeDictionaryWordOverFragmentedSingleKana() {
        val store = FakeKanjiDictionaryStore(
            entries = listOf(
                KanjiDictionaryEntry("にほん", "日本", 2500),
                KanjiDictionaryEntry("に", "二", 2000),
                KanjiDictionaryEntry("ほ", "帆", 2000),
                KanjiDictionaryEntry("ん", "ん", 2000),
                KanjiDictionaryEntry("きょう", "今日", 2100),
            ),
        )
        val provider = MozcKanaCandidateProvider(store)

        val candidates = provider.candidatesFor("にほんきょう")
        assertEquals("日本今日", candidates.first())
    }

    @Test
    fun cachesRepeatedSubstringLookupsDuringSegmentation() {
        val store = FakeKanjiDictionaryStore(
            entries = listOf(
                KanjiDictionaryEntry("いま", "今", 2500),
            ),
        )
        val provider = MozcKanaCandidateProvider(store)

        val candidates = provider.candidatesFor("いまいま")
        assertEquals(listOf("今今", "いまいま", "イマイマ"), candidates)
        // Unique substrings in "いまいま" of len 1..4:
        // "いまいま" (exact), "い", "いま", "いまい", "ま", "まい", "まいま" = 7 distinct lookups.
        // Repeated "いま", "い", and "ま" at offsets 2 and 3 reuse segmentCache.
        assertEquals(7, store.exactQueryCount)
    }

    @Test
    fun enforcesMaxLatticeCharsLimitLeavingTailInHiragana() {
        val store = FakeKanjiDictionaryStore(
            entries = listOf(
                KanjiDictionaryEntry("まち", "町", 2500),
            ),
        )
        val provider = MozcKanaCandidateProvider(store)
        val longReading = "まち".repeat(26) // 52 chars > MAX_LATTICE_CHARS (48)

        val candidates = provider.candidatesFor(longReading)
        assertEquals("町".repeat(24) + "まちまち", candidates.first())
    }

    @Test
    fun fallsBackToDefaultKanaCandidatesWhenStoreUnavailable() {
        val store = FakeKanjiDictionaryStore(
            available = false,
            entries = listOf(KanjiDictionaryEntry("にほんご", "日本語", 2800)),
        )
        val provider = MozcKanaCandidateProvider(store)

        assertEquals(listOf("にほんご", "ニホンゴ"), provider.candidatesFor("にほんご"))
        assertEquals(emptyList<String>(), provider.candidatesFor(""))
    }

    @Test
    fun japaneseEngineSpaceCommitsTopKanjiCandidateWithoutTrailingSpace() {
        val store = FakeKanjiDictionaryStore(
            entries = listOf(KanjiDictionaryEntry("にほんご", "日本語", 2800)),
        )
        val engine = JapaneseEngine(MozcKanaCandidateProvider(store))
        val state = KeyboardState(activeEngineId = "ja")
        val editor = EditorContext()

        var composing = ""
        for (ch in "nihongo") {
            val res = engine.onKey(
                EngineKeyEvent(code = ch.code),
                state,
                editor,
                InputBufferContext(composingText = composing),
            )
            for (action in res.actions) {
                if (action is InputAction.SetComposingText) composing = action.text
            }
        }
        val spaceResult = engine.onKey(
            EngineKeyEvent(code = KeyCodes.SPACE),
            state,
            editor,
            InputBufferContext(composingText = composing),
        )

        assertEquals(
            listOf(InputAction.CommitText("日本語")),
            spaceResult.actions,
        )
        assertEquals(emptyList<String>(), spaceResult.candidates)
    }

    @Test
    fun skipsPrefixLookupWhenExactAndKanaAlreadyFillMaxCandidates() {
        val store = FakeKanjiDictionaryStore(
            entries = listOf(
                KanjiDictionaryEntry("き", "木", 2000),
                KanjiDictionaryEntry("き", "気", 2200),
                KanjiDictionaryEntry("きょう", "今日", 2100),
            ),
        )
        val provider = MozcKanaCandidateProvider(store, maxCandidates = 4)

        assertEquals(listOf("木", "気", "き", "キ"), provider.candidatesFor("き"))
        assertEquals(0, store.prefixQueryCount)
    }

    @Test
    fun prefixUpperBoundHandlesNormalAndBoundaryInputs() {
        assertEquals("にほんご".dropLast(1) + 'さ', KanjiDictionaryStore.prefixUpperBound("にほんご"))
        assertNull(KanjiDictionaryStore.prefixUpperBound(""))
        assertNull(KanjiDictionaryStore.prefixUpperBound("abc\uFFFF"))
    }

    @Test
    fun reusesSubstringCacheAcrossKeystrokesAndInvalidatesWhenStoreUnavailableOrEpochChanges() {
        var epoch = 1L
        val dynamicEntries = mutableListOf(
            KanjiDictionaryEntry("いま", "今", 2500),
            KanjiDictionaryEntry("まち", "町", 2500),
        )
        val store = object : KanjiDictionaryStore {
            var available: Boolean = true
            var exactQueries: Int = 0
            override fun isAvailable(): Boolean = available
            override fun cacheEpoch(): Long = epoch
            override fun lookupExact(reading: String, limit: Int): List<KanjiDictionaryEntry> {
                exactQueries += 1
                return dynamicEntries.filter { it.reading == reading }.sortedBy { it.cost }.take(limit)
            }
            override fun lookupPrefix(prefix: String, limit: Int): List<KanjiDictionaryEntry> = emptyList()
        }
        val provider = MozcKanaCandidateProvider(store)

        assertEquals("今町", provider.candidatesFor("いままち").first())
        val firstQueries = store.exactQueries

        // Extending reading reuses cached "いま" and "まち" lookups.
        provider.candidatesFor("いままちか")
        assertTrue(store.exactQueries < firstQueries * 2)

        // Epoch bump clears cached entries cleanly.
        dynamicEntries[0] = KanjiDictionaryEntry("いま", "居間", 1500)
        epoch = 2L
        assertEquals("居間町", provider.candidatesFor("いままち").first())

        // Unavailable store falls back cleanly and clears cache.
        store.available = false
        assertEquals(listOf("いま", "イマ"), provider.candidatesFor("いま"))
    }

    @Test
    fun preservesExactKatakanaLoanwordsFirstWhileKeepingSegmentedKatakanaAfterHiragana() {
        val store = FakeKanjiDictionaryStore(
            entries = listOf(
                KanjiDictionaryEntry("てれび", "テレビ", 2200),
            ),
        )
        val provider = MozcKanaCandidateProvider(store)

        assertEquals(listOf("テレビ", "てれび"), provider.candidatesFor("てれび"))
    }

    @Test
    fun cleanPathsAreNotEvictedByCheaperUnknownFallbackPathsDuringBeamPruning() {
        val entries = (1..9).map { idx ->
            KanjiDictionaryEntry("あ", "亜$idx", 2000 + idx)
        } + listOf(
            KanjiDictionaryEntry("い", "胃", 19000),
            KanjiDictionaryEntry("う", "宇", 19000),
        )
        val store = FakeKanjiDictionaryStore(entries = entries)
        val provider = MozcKanaCandidateProvider(store)

        val candidates = provider.candidatesFor("あいう")
        assertTrue("Expected clean candidate 亜1胃宇 before Hiragana fallback", candidates.first() == "亜1胃宇")
    }
}
