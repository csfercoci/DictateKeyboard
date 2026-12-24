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
        assertEquals(listOf("fac", "merg", "mă"), predict("vreau sa"))
        assertEquals(predict("vreau să"), predict("VREAU SA"))
        assertEquals("o", predict("vreau să fac").first())
        assertEquals("târziu", predict("eu te sun mai").first())
        assertEquals("mâine", predict("noi ne vedem").first())
        assertEquals("dimineața", predict("Buna").first())
    }


    @Test
    fun `context ranks conjunctive sa differently from possessive sa`() {
        fun first(text: String): String {
            val context = DictFold.foldKey("ro", text).split(' ').takeLast(3)
            return RomanianPhrases.suggestions(context).values.first()
        }

        assertEquals("să", first("vreau"))
        assertEquals("să", first("putem"))
        assertEquals("să", first("trebuie"))
        assertEquals("sa", first("casa"))
        assertEquals("mă", first("să"))
        assertEquals("duc", first("să mă"))
        assertEquals("la", first("mă duc"))
        assertEquals(listOf("sa", "mea", "ta"), RomanianPhrases.suggestions(listOf("cartea")).values.toList())
        assertEquals("mă", RomanianPhrases.completion(listOf("sa"), "ma", setOf("ma", "mă"))?.value)
    }

    @Test
    fun `Romanian context retains internal hyphens used by the bundled corpus`() {
        fun fold(text: String) = DictFold.foldKey("ro", text)
        fun lastWord(text: String) = WordRun.trailingContextWord(text, keepInternalHyphens = true)
        val pairs = NgramIndex.parse(EvalKeyboard.dictFile("ro_bigrams.txt").readText(), ::fold)
        val triples = NgramIndex.parse(EvalKeyboard.dictFile("ro_trigrams.txt").readText(), ::fold)

        assertEquals("să-mi", lastWord("vreau să-mi"))
        assertEquals("du-te", lastWord("apoi du-te"))
        assertEquals("te", lastWord("du--te"))
        assertEquals("", lastWord("te-"))
        assertEquals("", lastWord("du-te."))
        assertEquals("te", WordRun.trailingContextWord("du-te", keepInternalHyphens = false))
        assertTrue("la" in pairs.topContinuations(fold(lastWord("apoi du-te")), 6))
        val first = lastWord("ca")
        val second = lastWord("ca să-mi")
        assertTrue(triples.topContinuations(fold("$first $second"), 6).isNotEmpty())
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

    @Test
    fun `bundled Romanian dictionary excludes malformed hyphenated entries and legacy cedillas`() {
        val text = EvalKeyboard.dictFile("ro.json").readText()
        assertTrue(listOf('ş', 'ţ', 'Ş', 'Ţ').none { it in text }, "Legacy cedilla found in ro.json")
        val words = Regex("\"([^\"]+)\":").findAll(text).map { it.groupValues[1] }.toSet()
        for (invalid in listOf(
            "ș-a", "s-ă", "sa-ti", "ti-am", "să-ti", "intr-o",
            "învată-mă", "saruta-l", "toarna-mi", "street-ul", "p-ăla",
            "la-l", "oh-oh", "mm-hmm", "bucurești",
            "iași", "bacău", "timișoara", "ciucă", "șoșoacă", "navalnîi",
            "sase", "sai", "masurile", "zahar", "împuscat", "împuscata",
        )) {
            assertTrue(invalid !in words, "Invalid entry '$invalid' should not be in ro.json")
        }
        for (valid in listOf(
            "s-a", "într-o", "să-ți", "mulțumesc", "București", "d-na", "d-le",
            "șase", "săi", "măsurile", "zahăr", "poți", "ușoară", "liniștit", "liniștită",
            "Iași", "Bacău", "Timișoara", "Ciucă", "Șoșoacă",
        )) {
            assertTrue(valid in words, "Valid entry '$valid' must remain in ro.json")
        }
    }

    @Test
    fun `expanded everyday Romanian phrases return natural continuations`() {
        assertEquals(listOf("ani"), RomanianPhrases.suggestions(listOf("la", "multi")).values.toList())
        assertEquals(listOf("problema", "grija"), RomanianPhrases.suggestions(listOf("nicio")).keys.toList())
        assertEquals(listOf("tarziu"), RomanianPhrases.suggestions(listOf("vorbim", "mai")).keys.toList())
        assertEquals(listOf("semn", "mesaj", "telefon"), RomanianPhrases.suggestions(listOf("da-mi", "un")).values.toList())
        assertEquals("poți", RomanianPhrases.suggestions(listOf("spune-mi", "daca")).values.toList()[1])
        assertEquals(listOf("ajungi", "ești", "poți"), RomanianPhrases.suggestions(listOf("anunta-ma", "cand")).values.toList())
    }
}
