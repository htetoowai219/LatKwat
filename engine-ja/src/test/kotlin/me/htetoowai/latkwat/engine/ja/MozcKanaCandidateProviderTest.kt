package me.htetoowai.latkwat.engine.ja

import me.htetoowai.latkwat.core.EditorContext
import me.htetoowai.latkwat.core.EngineKeyEvent
import me.htetoowai.latkwat.core.InputAction
import me.htetoowai.latkwat.core.InputBufferContext
import me.htetoowai.latkwat.core.KeyCodes
import me.htetoowai.latkwat.core.KeyboardState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun greedyLongestPrefixSegmentationConvertsMultiWordReadingWithoutExactMatch() {
        val store = FakeKanjiDictionaryStore(
            entries = listOf(
                KanjiDictionaryEntry("にほんご", "日本語", 2800),
                KanjiDictionaryEntry("にほん", "日本", 2500),
                KanjiDictionaryEntry("きょう", "今日", 2100),
            ),
        )
        val provider = MozcKanaCandidateProvider(store)

        // Exact "にほんごきょう" does not exist; longest-prefix splits into にほんご + きょう -> 日本語今日
        val candidates = provider.candidatesFor("にほんごきょう")
        assertEquals(listOf("日本語今日", "にほんごきょう", "ニホンゴキョウ"), candidates)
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
        val firstCount = store.exactQueryCount
        // Ensure repeated "いま" at offset 2 didn't re-query exact("いま")
        // Substrings queried: "いまいま" (exact), "いまい", "いま", "ま", "いま" (cached) -> 4 exact calls max? Wait:
        // exact("いまいま")=1; loop offset 0: "いまいま"(hit cache!), "いまい"=2, "いま"=3 -> match;
        // offset 2: "いま"(cached!), "い"=not reached -> total 3!
        assertEquals(3, firstCount)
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
}
