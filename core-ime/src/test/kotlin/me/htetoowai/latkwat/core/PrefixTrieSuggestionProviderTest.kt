package me.htetoowai.latkwat.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PrefixTrieSuggestionProviderTest {

    @Test
    fun `english trie ranks by frequency honors limit and preserves casing`() {
        val provider = PrefixTrieSuggestionProvider(
            words = listOf("the", "they", "their", "there", "them", "these", "Myanmar", "I", "I'm"),
            ignoreCase = true,
            stripZwsp = false,
        )

        assertEquals(listOf("the", "they", "their", "there"), provider.suggest("th", limit = 4))
        assertEquals(listOf("The", "They", "Their", "There"), provider.suggest("Th", limit = 4))
        assertEquals(listOf("THE", "THEY", "THEIR"), provider.suggest("TH", limit = 3))
        assertEquals(listOf("Myanmar"), provider.suggest("my"))
        assertEquals(listOf("I", "I'm"), provider.suggest("i"))
        assertTrue(provider.suggest("").isEmpty())
        assertTrue(provider.suggest("zzz").isEmpty())
        assertTrue(provider.suggest("th", limit = 0).isEmpty())
    }

    @Test
    fun `burmese trie strips zwsp carriers and returns empty for bare zwsp or unattached preposed vowel`() {
        val provider = PrefixTrieSuggestionProvider(
            words = listOf("မင်္ဂလာပါ", "မြန်မာ", "မြန်မာနိုင်ငံ", "နေကောင်းလား", "နေ့"),
            ignoreCase = false,
            stripZwsp = true,
        )

        assertTrue(provider.suggest("").isEmpty())
        assertTrue(provider.suggest("\u200B").isEmpty())
        assertTrue(provider.suggest("\u200Bေ").isEmpty())

        assertEquals(listOf("မြန်မာ", "မြန်မာနိုင်ငံ"), provider.suggest("မြန်"))
        assertEquals(listOf("နေကောင်းလား", "နေ့"), provider.suggest("နေ"))
        assertEquals(listOf("နေကောင်းလား", "နေ့"), provider.suggest("\u200Bနေ"))
    }
}
