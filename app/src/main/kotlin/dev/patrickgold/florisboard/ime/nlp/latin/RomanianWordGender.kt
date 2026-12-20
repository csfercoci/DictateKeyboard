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

/**
 * Small, explicit gender lexicon for common Romanian nouns used to rank agreement suggestions.
 * The words live in `ime/dict/ro_gender.txt` so the list can be extended without touching code.
 */
internal object RomanianWordGender {
    enum class Gender { FEMININE, MASCULINE, NEUTER }

    private val nouns: Map<String, Gender>
        get() = RomanianLexicon.genders.mapKeys { (word, _) -> DictFold.foldKey("ro", word) }

    private val feminineAdjectives: List<String>
        get() = RomanianLexicon.adjectives.map { it.first }

    private val masculineAdjectives: List<String>
        get() = RomanianLexicon.adjectives.map { it.second }

    fun genderOf(foldedNoun: String): Gender? = nouns[foldedNoun]

    /** Romanian neuter nouns take masculine forms in singular, feminine forms in plural. */
    fun adjectiveSuggestions(foldedNoun: String): List<String> = when (genderOf(foldedNoun)) {
        Gender.FEMININE -> feminineAdjectives
        Gender.MASCULINE, Gender.NEUTER -> masculineAdjectives
        null -> emptyList()
    }
}
