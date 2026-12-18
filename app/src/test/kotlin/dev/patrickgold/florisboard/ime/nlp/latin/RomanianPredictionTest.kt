package dev.patrickgold.florisboard.ime.nlp.latin

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RomanianPredictionTest {
    @Test
    fun `Romanian needs no download for next word prediction`() {
        assertTrue("ro" in GlideDictionaryCatalog.BUNDLED)
        assertTrue("ro" in BigramCatalog.BUNDLED)
        assertTrue("ro" in TrigramCatalog.BUNDLED)
        assertNull(GlideDictionaryCatalog.forLang("ro"))
        assertNull(BigramCatalog.forLang("ro"))
        assertNull(TrigramCatalog.forLang("ro"))
    }

    @Test
    fun `bundled Romanian tables restore accents and use two words when available`() {
        fun fold(text: String) = DictFold.foldKey("ro", text)
        fun table(name: String) = NgramIndex.parse(EvalKeyboard.dictFile(name).readText(), ::fold)
        val pairs = table("ro_bigrams.txt")
        val triples = table("ro_trigrams.txt")
        fun predict(text: String): List<String> {
            val context = fold(text).split(' ').takeLast(3)
            val word = context.last()
            val prefix = context.takeLast(2).joinToString(" ")
            val deep = if (context.size >= 2) triples.topContinuations(prefix, 3) else emptyList()
            val phrases = RomanianPhrases.suggestions(context)
            return RomanianPhrases.rank(
                emptyList(), phrases, deep, pairs.topContinuations(word, 3), 3,
            ).map { (key, _) ->
                phrases[key] ?: triples.spellingOf("$prefix $key")?.first ?: pairs.spellingOf("$word $key")!!.first
            }
        }

        assertEquals("să", predict("Vreau").first())
        assertEquals(listOf("fac", "merg", "vă"), predict("vreau sa"))
        assertEquals(predict("vreau să"), predict("VREAU SA"))
        assertEquals("asta", predict("vreau să fac").first())
        assertEquals("târziu", predict("eu te sun mai").first())
        assertEquals("mâine", predict("noi ne vedem").first())
        assertEquals("dimineața", predict("Buna").first())
    }

    @Test
    fun `greetings only lead at the beginning of a clause`() {
        assertEquals(listOf("dimineața", "ziua", "seara"), RomanianPhrases.suggestions(listOf("buna")).values.toList())
        assertTrue(RomanianPhrases.suggestions(listOf("cea", "mai", "buna")).isEmpty())
        assertTrue(RomanianPhrases.suggestions(listOf("in", "ce", "mai")).isEmpty())
        assertEquals("faci", RomanianPhrases.suggestions(listOf("ce", "mai")).values.first())
    }

    @Test
    fun `personal spellings win once even if the same word appears in every source`() {
        val phrases = RomanianPhrases.suggestions(listOf("noi", "ne", "vedem"))
        assertEquals(
            listOf("mâine" to true, "azi" to false, "la" to false),
            RomanianPhrases.rank(listOf("mâine", "maine"), phrases, listOf("maine", "la"), listOf("azi"), 3),
        )
    }

    @Test
    fun `conversational completion respects prefix accents and dictionary membership`() {
        val context = listOf("ne", "vedem")
        val keys = setOf("maine", "azi")
        assertEquals("mâine", RomanianPhrases.completion(context, "mai", keys)?.value)
        assertEquals("mâine", RomanianPhrases.completion(context, "Mâ", keys)?.value)
        assertNull(RomanianPhrases.completion(context, "mă", keys))
        assertNull(RomanianPhrases.completion(context, "ma", emptySet()))
        assertNull(RomanianPhrases.completion(context, "x", keys))
    }
}
