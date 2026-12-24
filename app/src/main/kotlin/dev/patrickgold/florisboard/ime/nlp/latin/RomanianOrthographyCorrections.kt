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
import dev.patrickgold.florisboard.ime.editor.wordTailLength

/** Common clitic forms people type without a hyphen, and exact Romanian accent fixes. */
internal object RomanianOrthographyCorrections {
    private val exceptions = listOf(
        // These imperatives are absent from the bundled dictionary.
        "fă-mi", "arată-mi",
        // Surface a choice even when Sami, sași or ala are in the dictionary.
        "să-mi", "să-și", "ăla",
    ).associateBy { DictFold.foldKey("ro", it.replace("-", "")) }

    private val pronounEndings = listOf("mi", "ți", "i", "l", "o", "mă", "te", "ne", "le", "vă", "și")
        .groupBy { DictFold.foldKey("ro", it) }

    // Common patterns for contractions and clitics. The dictionary must attest each generated
    // spelling. This admits mi-am or dintr-o without splitting arbitrary words at a matching suffix.
    private val combinations = buildList {
        val articles = listOf("o", "un")
        for (prefix in listOf("într", "dintr", "printr")) {
            for (article in articles) add("$prefix-$article")
        }
        for (pronoun in listOf("mi", "ți", "și", "i", "l")) add("să-$pronoun")
        add("s-o")

        val auxiliaries = listOf("am", "ai", "a", "ați", "au", "aș", "ar")
        for (left in listOf("i", "l", "le", "m", "mi", "n", "ne", "te", "ți", "v")) {
            for (auxiliary in auxiliaries) add("$left-$auxiliary")
        }
        addAll(listOf("s-a", "s-au", "s-ar", "și-a", "și-au", "și-ar"))

        for (verb in listOf("are", "avem", "aveți", "avea", "aveam", "aveau", "o")) add("n-$verb")
        for (shortForm in listOf("i", "l", "mi", "ți", "și", "s")) add("nu-$shortForm")
    }.groupBy { DictFold.foldKey("ro", it.replace("-", "")) }

    fun correction(word: String, formsOf: (String) -> List<String> = { emptyList() }): String? {
        val key = DictFold.foldKey("ro", word)
        fun preservesAccents(fixed: String) =
            !word.equals(fixed, ignoreCase = true) && AccentRestoration.keepsTypedAccents(word, fixed.replace("-", ""))

        exceptions[key]?.let { return it.takeIf(::preservesAccents) }

        // Bare forms like sau, la and dați can be correct even after losing their diacritics.
        if (key.length < 3 || formsOf(key).isNotEmpty()) return null
        val attested = buildSet {
            for (fixed in combinations[key].orEmpty()) {
                if (fixed in formsOf(DictFold.foldKey("ro", fixed))) add(fixed)
            }
            // A clitic can follow many different verbs. Try the small set of pronoun endings
            // against the dictionary rather than keeping a separate list of verbs.
            for ((ending, spellings) in pronounEndings) {
                val stemLength = key.length - ending.length
                if (stemLength < 2 || !key.endsWith(ending)) continue
                val withHyphen = key.substring(0, stemLength) + "-" + ending
                for (attestedForm in formsOf(withHyphen)) {
                    if (attestedForm.substringAfter('-') in spellings) add(attestedForm)
                }
            }
        }
        return attested.singleOrNull(::preservesAccents)
    }

    /** Exact replacements that can be resolved on the space key without loading a dictionary. */
    fun correctionAtWordBoundary(content: EditorContent): String? {
        val word = content.composingText
        if (word !in boundarySpellings) return null
        if (!content.localSelection.isCursorMode || content.localComposing.end != content.localSelection.end ||
            content.phantomSpacePending || wordTailLength(content.textAfterSelection) != 0
        ) return null
        val before = content.textBeforeSelection.removeSuffix(word)
        val precedingChar = before.lastOrNull()
        if (precedingChar != null &&
            (DictFold.isWordChar(precedingChar) || precedingChar.isDigit() || precedingChar in "-@_/")
        ) return null

        return when (word) {
            "asa" -> "așa"
            "Asa" -> {
                val previous = before.trimEnd().lastOrNull()
                "Așa".takeIf { previous in sentenceEndings || previous == null && content.offset == 0 }
            }
            "sami", "sămi" -> "să-mi"
            "setata" -> "setată"
            "Setata" -> "Setată"
            "romana" -> "română".takeIf { precedingKey(before) in languageContexts }
            "corecta" -> "corectă".takeIf { precedingKey(before) in adjectiveContexts }
            "ceam" -> "ce am".takeIf { precedingKey(before) == "tocmai" }
            else -> null
        }
    }

    private fun precedingKey(before: String): String =
        DictFold.foldKey("ro", WordRun.trailingContextWord(before.substringAfterLast('\n').trimEnd(), keepInternalHyphens = true))

    private val boundarySpellings = setOf("asa", "Asa", "sami", "sămi", "setata", "Setata", "romana", "corecta", "ceam")
    private val sentenceEndings = setOf('.', '!', '?', '…')

    // In a language setting, pe română is common. Keep the articulated româna and romană
    // wherever their accents have already been supplied. After a or a subject, corecta may be a verb.
    private val languageContexts = setOf("limba", "pe", "in", "vorbesc", "vorbim", "scriu", "scriem")
    private val adjectiveContexts = setOf("e", "este", "era", "forma", "varianta", "scrierea", "versiunea")

    /** Preserve local spellings and respect other keyboard languages for ordinary corrections. */
    inline fun allowsAutoCommit(
        word: String,
        fixed: String,
        dictionaryForms: List<String>,
        knownInAnotherLanguage: () -> Boolean,
    ): Boolean {
        if ('-' !in fixed || word.equals("intro", ignoreCase = true) || word.drop(1).any { it.isUpperCase() }) {
            return false
        }
        if (dictionaryForms.any { it.first().isLowerCase() || it == word }) return false
        // The bundled English dictionary stores the demonym Sami in lowercase. In Romanian,
        // lowercase sami is a frequent omission of the accent and hyphen. Sami still matches
        // the capitalized name above.
        return (word == "sami" && fixed == "să-mi") || !knownInAnotherLanguage()
    }
}
