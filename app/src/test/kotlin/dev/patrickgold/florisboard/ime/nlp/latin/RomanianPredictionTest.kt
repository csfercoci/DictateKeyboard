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
            val context = fold(text).split(' ').takeLast(2)
            val word = context.last()
            val prefix = context.joinToString(" ")
            val deep = if (context.size == 2) triples.topContinuations(prefix, 3) else emptyList()
            return LatinLanguageProvider.mergePredictions(
                emptyList(), deep, pairs.topContinuations(word, 3), 3,
            ).map { (key, _) ->
                triples.spellingOf("$prefix $key")?.first ?: pairs.spellingOf("$word $key")!!.first
            }
        }

        assertEquals("să", predict("Vreau").first())
        assertEquals(listOf("vă", "mă", "fiu"), predict("vreau sa"))
        assertEquals(predict("vreau să"), predict("VREAU SA"))
        assertEquals("asta", predict("vreau să fac").first())
    }
}
