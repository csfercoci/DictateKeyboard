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

/** Exact Romanian spellings that the corpus cannot safely infer from character distance alone. */
internal object RomanianOrthographyCorrections {
    private val fixes = mapOf(
        "fami" to "fă-mi",
        "fati" to "fă-ți",
        // Both spellings occur in the corpus, but standard Romanian writes the demonstrative with ă.
        "ala" to "ăla",
    )

    fun correction(word: String): String? = fixes[word.lowercase()]

    /** Keep a curated suggestion visible even when the corpus has no frequency for its hyphenated form. */
    fun frequencyOf(form: String): Int = if (form in fixes.values) RomanianAccents.FREQ else 0
}
