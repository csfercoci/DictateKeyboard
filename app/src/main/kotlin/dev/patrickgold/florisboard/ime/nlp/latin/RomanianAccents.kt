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
    internal val SPELLINGS: Map<String, String> = mapOf(
        // Bare spelling is an English/German word too — the foreign guard would hold these back.
        "in" to "în",
        "daca" to "dacă",
        "rau" to "rău",
        "tau" to "tău",
        "il" to "îl",
        "inca" to "încă",
        "si" to "și",
        "isi" to "își",
        "fa" to "fă",
        "baut" to "băut",
        "raman" to "rămân",
        "iata" to "iată",
        "trait" to "trăit",
        "capitan" to "căpitan",
        "rani" to "răni",
        "sai" to "săi",
        "strain" to "străin",
        "plans" to "plâns",
        "camp" to "câmp",
        "maxima" to "maximă",
        "strange" to "strânge",
        "strang" to "strâng",
        "coma" to "comă",
        "sani" to "sâni",
        "umar" to "umăr",
        "vaca" to "vacă",
        "impart" to "împart",
        "bland" to "blând",
        "grau" to "grâu",
        "electronica" to "electronică",
        "suga" to "sugă",
        "avant" to "avânt",
        "aman" to "amân",
        "urbana" to "urbană",
        "fina" to "fină",
        "indes" to "îndes",
        "substantial" to "substanțial",
        // The accented word is missing from the dictionary entirely (the two lists above can also
        // overlap that way); measured on held-out Wikipedia, most frequent first.
        "desi" to "deși",
        "populatie" to "populație",
        "acelasi" to "același",
        "sfarsitul" to "sfârșitul",
        "suprafata" to "suprafață",
        "orasului" to "orașului",
        "populatia" to "populația",
        "totusi" to "totuși",
        "initial" to "inițial",
        "reusit" to "reușit",
        "national" to "național",
        "castigat" to "câștigat",
        "aceeasi" to "aceeași",
        "acestia" to "aceștia",
        "toti" to "toți",
        "functie" to "funcție",
        "nationale" to "naționale",
        "nationala" to "națională",
        "vietii" to "vieții",
        "functia" to "funcția",
        "parti" to "părți",
        "fortele" to "forțele",
        "populatiei" to "populației",
        "recensamantului" to "recensământului",
        "piata" to "piață",
        "forta" to "forța",
        "obtinut" to "obținut",
        "usor" to "ușor",
        "alti" to "alți",
        "contine" to "conține",
        "carti" to "cărți",
        "presedinte" to "președinte",
        "informatii" to "informații",
        "anuntat" to "anunțat",
        "pozitia" to "poziția",
        "sustinut" to "susținut",
        "cresterea" to "creșterea",
        "barbati" to "bărbați",
        "romanesti" to "românești",
        "sotia" to "soția",
        "romaneasca" to "românească",
        "international" to "internațional",
        "gaseste" to "găsește",
        "cativa" to "câțiva",
        "societatii" to "societății",
        "situatia" to "situația",
        "foloseste" to "folosește",
        "priveste" to "privește",
        "universitatii" to "universității",
        "aparitia" to "apariția",
        "presedintele" to "președintele",
        "obtine" to "obține",
        "productie" to "producție",
        "autoritatile" to "autoritățile",
        "internationale" to "internaționale",
        "orase" to "orașe",
        "infiintat" to "înființat",
        "actiune" to "acțiune",
        "pozitie" to "poziție",
        "constructia" to "construcția",
        "stiinta" to "știință",
        "nastere" to "naștere",
        "sef" to "șef",
        "insusi" to "însuși",
        "soldati" to "soldați",
        "sustine" to "susține",
        "exceptia" to "excepția",
        "crestere" to "creștere",
        // Everyday words missing from the dictionary, found by hand probing.
        "sti" to "ști",
        "stim" to "știm",
        "sunteti" to "sunteți",
        "cati" to "câți",
        "tin" to "țin",
        "sofer" to "șofer",
        "sterg" to "șterge",
        "sters" to "șters",
        "stire" to "știre",
        "sah" to "șah",
        "sansa" to "șansă",
        "sedinta" to "ședință",
    )

    private val TARGETS: Set<String> = SPELLINGS.values.toSet()

    /** The spelling to restore for [key] (a folded word), or null when nothing is curated. */
    fun spellingOf(key: String): String? = SPELLINGS[key]

    /** [FREQ] for a curated spelling the dictionary does not carry, 0 for anything else. */
    fun freqFor(form: String): Int = if (form in TARGETS) FREQ else 0

    /** True when [word] is one of the spellings this table restores — i.e. a word the keyboard
     *  should treat as known even though the dictionary does not carry it. */
    fun isCuratedSpelling(word: String): Boolean =
        SPELLINGS[DictFold.foldKey("ro", word)]?.equals(word, ignoreCase = true) == true
}
