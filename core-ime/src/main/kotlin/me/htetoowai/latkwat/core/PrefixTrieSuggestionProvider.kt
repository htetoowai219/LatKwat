package me.htetoowai.latkwat.core

import java.util.Locale

/**
 * Fast in-memory prefix-trie [SuggestionProvider] preserving caller word frequency rank
 * with optional ASCII case-preserving output (`ignoreCase`) and Myanmar ZWSP stripping (`stripZwsp`).
 */
class PrefixTrieSuggestionProvider(
    words: List<String>,
    private val ignoreCase: Boolean = false,
    private val stripZwsp: Boolean = false,
) : SuggestionProvider {

    private class TrieNode {
        val children = HashMap<Char, TrieNode>()
        var word: String? = null
        var rank: Int = Int.MAX_VALUE
    }

    private data class RankedWord(
        val word: String,
        val rank: Int,
    )

    private val root = TrieNode()

    init {
        words.forEachIndexed { index, raw ->
            val cleanWord = if (stripZwsp) raw.replace(ZWSP, "") else raw
            if (cleanWord.isEmpty()) return@forEachIndexed
            val key = if (ignoreCase) cleanWord.lowercase(Locale.ROOT) else cleanWord
            var node = root
            for (ch in key) {
                node = node.children.getOrPut(ch) { TrieNode() }
            }
            if (index < node.rank) {
                node.word = cleanWord
                node.rank = index
            }
        }
    }

    override fun suggest(prefix: String, limit: Int): List<String> {
        if (limit <= 0) return emptyList()
        val cleaned = if (stripZwsp) prefix.replace(ZWSP, "") else prefix
        if (cleaned.isEmpty()) return emptyList()

        val key = if (ignoreCase) cleaned.lowercase(Locale.ROOT) else cleaned
        var node: TrieNode = root
        for (ch in key) {
            node = node.children[ch] ?: return emptyList()
        }

        val matches = ArrayList<RankedWord>()
        collect(node, matches)
        if (matches.isEmpty()) return emptyList()

        matches.sortBy { it.rank }
        val result = ArrayList<String>(minOf(limit, matches.size))
        for (i in 0 until minOf(limit, matches.size)) {
            val candidate = matches[i].word
            result.add(if (ignoreCase) applyCasePattern(cleaned, candidate) else candidate)
        }
        return result
    }

    private fun collect(node: TrieNode, out: MutableList<RankedWord>) {
        val terminalWord = node.word
        if (terminalWord != null) {
            out.add(RankedWord(word = terminalWord, rank = node.rank))
        }
        for (child in node.children.values) {
            collect(child, out)
        }
    }

    private fun applyCasePattern(query: String, candidate: String): String {
        val hasLetter = query.any { it.isLetter() }
        if (!hasLetter) return candidate

        if (query.length >= 2 && query.all { !it.isLetter() || it.isUpperCase() }) {
            return candidate.uppercase(Locale.ROOT)
        }
        if (query[0].isUpperCase() && query.drop(1).none { it.isUpperCase() }) {
            return candidate.replaceFirstChar { ch ->
                if (ch.isLowerCase()) ch.uppercaseChar() else ch
            }
        }
        return candidate
    }

    private companion object {
        const val ZWSP = "\u200B"
    }
}
