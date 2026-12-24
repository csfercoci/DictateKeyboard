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

import java.io.File

/**
 * The curated Romanian lexicon: accent restorations, noun genders and conversational phrases.
 *
 * The data ships as plain text under `ime/dict/` so it can be reviewed and extended without
 * touching code — `ro_accents.txt`, `ro_gender.txt` and `ro_phrases.txt`, one entry per line,
 * `#` for comments. `tools/glide-dict/ro_lexicon_export.py` writes them from the tables this
 * object used to carry inline.
 *
 * Reading happens through [install], which the language provider wires to the asset manager;
 * without it the files are looked up under `ime/dict/` by walking up from the working directory,
 * the same way the unit tests reach the shipped dictionaries. Both paths return the same data,
 * so an entry added to a file is picked up by the app and by the tests alike.
 */
internal object RomanianLexicon {
    private const val DICT_DIR = "ime/dict"

    /** `fold key -> spelling to restore`, from `ro_accents.txt`. */
    val accents: Map<String, String> by lazy { parsePairs(file("ro_accents.txt")).toMap() }

    /** Noun folded key -> gender, from the `[nouns]` section of `ro_gender.txt`. */
    val genders: Map<String, RomanianWordGender.Gender> by lazy {
        parseSections(file("ro_gender.txt"))["nouns"].orEmpty().associate { (noun, gender) ->
            DictFold.foldKey("ro", noun) to RomanianWordGender.Gender.valueOf(gender)
        }
    }

    /** Feminine -> masculine adjective forms, from the `[adjectives]` section of `ro_gender.txt`. */
    val adjectives: List<Pair<String, String>> by lazy {
        parsePairs(file("ro_gender.txt"), section = "adjectives")
    }

    /** Context -> continuations, split by the `[openings]` / `[continuations]` of `ro_phrases.txt`. */
    val phrases: Map<String, List<Pair<String, List<String>>>> by lazy {
        parseSections(file("ro_phrases.txt")).mapValues { (_, rows) ->
            rows.map { (context, words) -> context to words.split(' ') }
        }
    }

    private var reader: ((String) -> String?)? = null

    /** Wire the lexicon to the asset manager. Dropping the reader falls back to the file lookup. */
    fun install(read: (String) -> String?) {
        reader = read
    }

    private fun file(name: String): String {
        reader?.let { read -> read("$DICT_DIR/$name")?.let { return it } }
        return locate(name)?.readText() ?: ""
    }

    /** `ime/dict/<name>` wherever the build or the test run left it. */
    private fun locate(name: String): File? {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            File(dir, "app/src/main/assets/$DICT_DIR/$name").takeIf { it.isFile }?.let { return it }
            File(dir, "src/main/assets/$DICT_DIR/$name").takeIf { it.isFile }?.let { return it }
            dir = dir.parentFile
        }
        return null
    }

    private fun parseSections(text: String): Map<String, List<Pair<String, String>>> {
        val out = linkedMapOf<String, MutableList<Pair<String, String>>>()
        var section = ""
        for (line in text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }) {
            if (line.startsWith("[") && line.endsWith("]")) {
                section = line.substring(1, line.length - 1)
                continue
            }
            out.getOrPut(section) { mutableListOf() }
                .add(line.substringBefore('\t') to line.substringAfter('\t', missingDelimiterValue = ""))
        }
        return out
    }

    private fun parsePairs(text: String, section: String? = null): List<Pair<String, String>> {
        val rows = if (section == null) {
            parseSections(text)[""].orEmpty()
        } else {
            parseSections(text)[section].orEmpty()
        }
        return rows.map { (key, value) -> key to value }.filter { it.second.isNotEmpty() }
    }
}
