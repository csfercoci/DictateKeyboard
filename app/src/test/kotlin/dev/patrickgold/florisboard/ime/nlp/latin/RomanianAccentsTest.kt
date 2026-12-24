/*
 * Copyright (C) 2026 The FlorisBoard Contributors
 *
 * This file is part of FlorisBoard and licensed under the Apache License,
 * Version 2.0 (the "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package dev.patrickgold.florisboard.ime.nlp.latin

import dev.patrickgold.florisboard.ime.editor.EditorContent
import dev.patrickgold.florisboard.ime.editor.EditorRange
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RomanianAccentsTest {
    private val formsByKey by lazy {
        EvalKeyboard.readDict("ro.json").keys.groupBy { DictFold.foldKey("ro", it) }
    }

    private fun correct(word: String) =
        RomanianOrthographyCorrections.correction(word) { formsByKey[it].orEmpty() }

    @Test
    fun `the spellings it restores are the accented ones`() {
        assertEquals("și", RomanianAccents.spellingOf("si"))
        assertEquals("în", RomanianAccents.spellingOf("in"))
        assertEquals("deși", RomanianAccents.spellingOf("desi"))
        assertEquals("populație", RomanianAccents.spellingOf("populatie"))
        assertEquals("șterg", RomanianAccents.spellingOf("sterg"))
        assertEquals("șters", RomanianAccents.spellingOf("sters"))
    }


    @Test
    fun `common Romanian noun gender ranks matching adjective forms`() {
        assertEquals(RomanianWordGender.Gender.FEMININE, RomanianWordGender.genderOf("casa"))
        assertEquals(RomanianWordGender.Gender.MASCULINE, RomanianWordGender.genderOf("baiat"))
        assertEquals(RomanianWordGender.Gender.NEUTER, RomanianWordGender.genderOf("copil"))
        assertEquals(
            listOf("frumoasă", "bună", "mică", "nouă", "mare"),
            RomanianPhrases.suggestions(listOf("casa")).values.drop(3),
        )
        assertEquals(
            listOf("frumos", "bun", "mic", "nou", "mare"),
            RomanianPhrases.suggestions(listOf("baiat")).values.toList(),
        )
        assertTrue(RomanianPhrases.suggestions(listOf("necunoscut")).isEmpty())
    }


    @Test
    fun `exact Romanian clitic and demonstrative spellings are curated`() {
        assertEquals("fă-mi", correct("fami"))
        assertEquals("fă-ți", correct("fati"))
        assertEquals("ăla", correct("ala"))
        assertEquals("fă-mi", correct("FAMI"))
        assertNull(correct("familie"))
        assertNull(correct("fata"))
    }

    @Test
    fun `missing clitic hyphens are corrected with or without diacritics`() {
        assertEquals("să-ți", correct("sati"))
        assertEquals("să-ți", correct("săți"))
        assertEquals("să-mi", correct("sami"))
        assertEquals("să-și", correct("săsi"))
        assertEquals("dă-mi", correct("dami"))
        assertEquals("lasă-mă", correct("lasama"))
        assertEquals("mi-ai", correct("miai"))
        assertNull(correct("să-mi"))
        assertNull(correct("șati"))
        assertNull(correct("sau"))
        assertNull(correct("dai"))
        assertNull(correct("neam"))
    }

    @Test
    fun `grammatical patterns use the bundled dictionary and preserve colliding words`() {
        assertEquals("mi-am", correct("miam"))
        assertEquals("le-a", correct("lea"))
        assertEquals("n-are", correct("nare"))
        assertEquals("întoarce-te", correct("intoarcete"))
        assertEquals("pregătește-te", correct("pregatestete"))
        assertNull(correct("ridicate"))
        assertNull(correct("nul"))
        assertEquals("dintr-o", correct("dintro"))
        assertEquals("într-un", correct("intrun"))
        assertEquals("printr-o", correct("printro"))
        assertEquals("într-o", correct("intro"))
        assertFalse(RomanianOrthographyCorrections.allowsAutoCommit("intro", "într-o", emptyList()) { false })
        assertNull(correct("sai"))
        assertNull(correct("dati"))
        assertNull(correct("sau"))
        assertNull(correct("familie"))
        assertNull(RomanianOrthographyCorrections.correction("intrun"))
    }

    @Test
    fun `automatic hyphen fixes respect the original spelling in the dictionary`() {
        fun canReplace(word: String, fixed: String, forms: List<String>) =
            RomanianOrthographyCorrections.allowsAutoCommit(word, fixed, forms) { false }

        val names = listOf("Sami")
        assertTrue(canReplace("sati", "să-ți", emptyList()))
        assertTrue(canReplace("sami", "să-mi", names))
        assertFalse(canReplace("Sami", "să-mi", names))
        assertFalse(canReplace("SAMI", "să-mi", names))
        assertFalse(canReplace("sami", "să-mi", listOf("sami")))
        assertFalse(canReplace("ala", "ăla", emptyList()))
    }

    @Test
    fun `lowercase sami is corrected in Romanian even with the English dictionary enabled`() {
        val english = EvalKeyboard.readDict("en.json")
        assertTrue("sami" in english)
        assertTrue("Sami" in formsByKey["sami"].orEmpty())
        fun canReplace(word: String, fixed: String) = RomanianOrthographyCorrections.allowsAutoCommit(
            word, fixed, formsByKey[DictFold.foldKey("ro", word)].orEmpty(),
        ) { word.lowercase() in english }

        assertTrue(canReplace("sami", "să-mi"))
        assertFalse(canReplace("Sami", "să-mi"))
        assertFalse(canReplace("SAMI", "să-mi"))
        assertFalse(RomanianOrthographyCorrections.allowsAutoCommit("miai", "mi-ai", emptyList()) { true })
    }

    private fun boundaryFix(word: String, before: String = "", after: String = ""): String? {
        val end = before.length + word.length
        val composing = EditorRange(before.length, end)
        return RomanianOrthographyCorrections.correctionAtWordBoundary(
            EditorContent(before + word + after, 0, EditorRange(end, end), composing, composing),
        )
    }


    @Test
    fun `Romanian word boundary rules read the actual composing text and preserve word tails`() {
        assertEquals("așa", boundaryFix("asa", "tot "))
        assertEquals("Așa", boundaryFix("Asa"))
        assertEquals("să-mi", boundaryFix("sami", "vreau "))
        assertEquals("să-mi", boundaryFix("sămi"))
        assertEquals("ce am", boundaryFix("ceam", "Tocmai ", " tastat"))
        assertNull(boundaryFix("ceam", "uite "))
        assertNull(boundaryFix("Sami", "Salut, "))
        assertNull(boundaryFix("Asa", "Salut, "))
        assertNull(boundaryFix("ASA"))
        assertNull(boundaryFix("asa", "tot ", "na"))
        assertNull(boundaryFix("asa", "https://exemplu.ro/"))
    }

    @Test
    fun `Romanian accents at Space follow language and adjective contexts`() {
        assertEquals("setată", boundaryFix("setata", "limba era "))
        assertEquals("Setată", boundaryFix("Setata"))
        assertEquals("română", boundaryFix("romana", "limba era setată pe "))
        assertEquals("română", boundaryFix("romana", "în "))
        assertEquals("română", boundaryFix("romana", "limba "))
        assertEquals("corectă", boundaryFix("corecta", "nu este "))
        assertEquals("corectă", boundaryFix("corecta", "varianta "))
        assertNull(boundaryFix("corecta", "pentru a "))
        assertNull(boundaryFix("corecta", "el ", " temele"))
        assertNull(boundaryFix("romana"))
        assertNull(boundaryFix("româna", "vorbesc "))
        assertNull(boundaryFix("romană", "limba "))
        assertNull(boundaryFix("romana", "limba\n"))
    }

    @Test
    fun `a bare spelling that is itself a Romanian word is left to the sentence`() {
        assertNull(RomanianAccents.spellingOf("sa"))
        assertNull(RomanianAccents.spellingOf("ca"))
        assertNull(RomanianAccents.spellingOf("fata"))
        assertNull(RomanianAccents.spellingOf("sau"))
    }

    @Test
    fun `no proper noun or English word is restored into Romanian`() {
        assertNull(RomanianAccents.spellingOf("the"))
        assertNull(RomanianAccents.spellingOf("jack"))
        assertNull(RomanianAccents.spellingOf("is"))
        assertNull(RomanianAccents.spellingOf("cream"))
    }

    @Test
    fun `the restored spellings never carry a capital`() {
        RomanianAccents.SPELLINGS.forEach { (key, form) ->
            assertEquals(form.lowercase(), form, "$key → $form must be lowercase")
            assertEquals(key, DictFold.foldKey("ro", form), "$key → $form must differ only in accents")
        }
    }

    @Test
    fun `every curated key is a word the Romanian dictionary does not carry`() {
        val ro = EvalKeyboard.readDict("ro.json")
        RomanianAccents.SPELLINGS.forEach { (key, _) ->
            assertNull(ro[key], "the dictionary carries $key; the sentence rules should own it")
        }
    }

    @Test
    fun `a word the table restores counts as known, one it does not does not`() {
        assertTrue(RomanianAccents.isCuratedSpelling("deși"))
        assertTrue(RomanianAccents.isCuratedSpelling("Deși"))
        assertFalse(RomanianAccents.isCuratedSpelling("desi"))
        assertFalse(RomanianAccents.isCuratedSpelling("mereu"))
    }

    @Test
    fun `curated spellings missing from the dictionary are frequent enough to commit`() {
        assertTrue(RomanianAccents.FREQ >= AccentRestoration.MIN_FREQ)
        assertEquals(RomanianAccents.FREQ, RomanianAccents.freqFor("deși"))
        assertEquals(0, RomanianAccents.freqFor("mereu"))
    }
}
