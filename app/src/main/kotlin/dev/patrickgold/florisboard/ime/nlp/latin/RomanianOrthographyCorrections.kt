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

/** Common clitic forms people type without a hyphen, and exact Romanian accent fixes. */
internal object RomanianOrthographyCorrections {
    private val fixes = listOf(
        "fă-mi", "fă-ți",
        "să-mi", "să-ți", "să-și",
        "dă-mi", "du-te", "spune-mi", "lasă-mă", "arată-mi", "ajută-mă", "iartă-mă",
        "mi-ai", "ți-ai", "și-a", "n-am",
        // Colloquial demonstrative. Both spellings occur in the corpus.
        "ăla",
    ).associateBy { DictFold.foldKey("ro", it.replace("-", "")) }

    fun correction(word: String): String? {
        val fixed = fixes[DictFold.foldKey("ro", word)] ?: return null
        return fixed.takeIf {
            !word.equals(it, ignoreCase = true) && AccentRestoration.keepsTypedAccents(word, it.replace("-", ""))
        }
    }

    /** Keep dictionary words and proper names such as Sami when their spelling and case match. */
    fun allowsAutoCommit(word: String, fixed: String, dictionaryForms: List<String>): Boolean =
        '-' in fixed && word.drop(1).none { it.isUpperCase() } &&
            dictionaryForms.none { it.equals(word, ignoreCase = it.first().isLowerCase()) }
}
