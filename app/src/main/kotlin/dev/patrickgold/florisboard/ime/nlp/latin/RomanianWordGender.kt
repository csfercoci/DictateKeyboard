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

/** Small, explicit gender lexicon for common Romanian nouns used to rank agreement suggestions. */
internal object RomanianWordGender {
    enum class Gender { FEMININE, MASCULINE, NEUTER }

    private val nouns = mapOf(
        "casă" to Gender.FEMININE,
        "carte" to Gender.FEMININE,
        "mașină" to Gender.FEMININE,
        "zi" to Gender.FEMININE,
        "seară" to Gender.FEMININE,
        "problemă" to Gender.FEMININE,
        "idee" to Gender.FEMININE,
        "fată" to Gender.FEMININE,
        "apă" to Gender.FEMININE,
        "mâncare" to Gender.FEMININE,
        "întrebare" to Gender.FEMININE,
        "băiat" to Gender.MASCULINE,
        "om" to Gender.MASCULINE,
        "telefon" to Gender.NEUTER,
        "mesaj" to Gender.NEUTER,
        "drum" to Gender.NEUTER,
        "câine" to Gender.MASCULINE,
        "prieten" to Gender.MASCULINE,
        "copil" to Gender.NEUTER,
    ).mapKeys { (word, _) -> DictFold.foldKey("ro", word) }

    private val feminineAdjectives = listOf("frumoasă", "bună", "mică", "nouă", "mare")
    private val masculineAdjectives = listOf("frumos", "bun", "mic", "nou", "mare")

    fun genderOf(foldedNoun: String): Gender? = nouns[foldedNoun]

    /** Romanian neuter nouns take masculine forms in singular, feminine forms in plural. */
    fun adjectiveSuggestions(foldedNoun: String): List<String> = when (genderOf(foldedNoun)) {
        Gender.FEMININE -> feminineAdjectives
        Gender.MASCULINE, Gender.NEUTER -> masculineAdjectives
        null -> emptyList()
    }
}
