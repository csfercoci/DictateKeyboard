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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RomanianAccentsTest {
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
        assertEquals("fă-mi", RomanianOrthographyCorrections.correction("fami"))
        assertEquals("fă-ți", RomanianOrthographyCorrections.correction("fati"))
        assertEquals("ăla", RomanianOrthographyCorrections.correction("ala"))
        assertEquals(RomanianAccents.FREQ, RomanianOrthographyCorrections.frequencyOf("fă-mi"))
        assertEquals("fă-mi", RomanianOrthographyCorrections.correction("FAMI"))
        assertNull(RomanianOrthographyCorrections.correction("familie"))
        assertNull(RomanianOrthographyCorrections.correction("fata"))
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
