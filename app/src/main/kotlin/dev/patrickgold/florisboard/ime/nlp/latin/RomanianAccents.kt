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
 * Spellings that should be restored for Romanian even where the general rules hold back.
 *
 * Two cases, both measured on 1.76 M words of held-out Romanian Wikipedia against the shipped
 * dictionary (`RomanianRestorationEvalTest` and the probe that curated this table):
 *
 * 1. The bare spelling is not a Romanian word, but it *is* an English or German one (`si`, `in`,
 *    `daca`, `is`…), so the foreign-language guard in [LatinLanguageProvider] keeps the keyboard from
 *    touching it — right for `the`, `will` and the many proper nouns the dictionary carries
 *    (`Jack`, `New`, `The`), wrong for the handful of plain Romanian words listed here.
 * 2. The accented word is missing from the dictionary entirely (`deși`, `populație`, `același`,
 *    `național`… 26.7 % of the accented words in the measurement). The restore rules can only ever
 *    offer dictionary spellings, so these need a table to be offered at all.
 *
 * Curation rule: a bare spelling that is itself a valid Romanian word is never listed (`sa`, `ca`,
 *    `fata`, `sau`, `ii`, `exista`, `pana`, `intre`…) — the sentence decides those (see
 *    [AccentRestoration]). No proper nouns, no bare spellings that are more likely to be English
 *    typed on purpose (`is`, `cream`, `band`, `pagan`).
 */
internal object RomanianAccents {
    /**
     * Frequency for curated spellings the dictionary does not carry. 200 is comfortably above
     * [AccentRestoration.MIN_FREQ] so the restore commits the way a dictionary word of that rank
     * would, and sits mid-table between the conversational words (218–255) and the long tail.
     */
    const val FREQ = 200

    /** Fold key → the spelling to restore. Keys are never valid Romanian words themselves. */
    internal val SPELLINGS: Map<String, String>
        get() = RomanianLexicon.accents

    private val TARGETS: Set<String>
        get() = SPELLINGS.values.toSet()

    /** The spelling to restore for [key] (a folded word), or null when nothing is curated. */
    fun spellingOf(key: String): String? = SPELLINGS[key]

    /** [FREQ] for a curated spelling the dictionary does not carry, 0 for anything else. */
    fun freqFor(form: String): Int = if (form in TARGETS) FREQ else 0

    /** True when [word] is one of the spellings this table restores — i.e. a word the keyboard
     *  should treat as known even though the dictionary does not carry it. */
    fun isCuratedSpelling(word: String): Boolean =
        SPELLINGS[DictFold.foldKey("ro", word)]?.equals(word, ignoreCase = true) == true
}