/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package dev.patrickgold.florisboard.ime.nlp.latin

/**
 * What the previous word says about the accents of the word being typed (issue #451).
 *
 * The spelling restoration ([LatinLanguageProvider.suggest]) knows from the dictionary alone that
 * `bedzie` must be `będzie`. It cannot know whether `czesc` is `cześć` (hello) or `część` (part), and it
 * leaves `ze` alone because `ze` is a word — although after `wiem` it is `że` practically every time.
 * Both are questions about the sentence, and the folded bigram table answers them: for "wiem ze" it
 * holds how the corpus spelled the second word, and how often ([NgramIndex.spellingOf]).
 *
 * Pure functions, so the rules can be measured against held-out text without a keyboard
 * (`PolishRestorationEvalTest`, `RomanianRestorationEvalTest`).
 */
internal object AccentRestoration {

    /**
     * The languages the sentence evidence and [MIN_FREQ] were measured for. French and Afrikaans fold the
     * same way and would take the same rules, but nobody has measured what they do to correct French or
     * Afrikaans yet — until then they restore exactly as before. Romanian was measured second
     * (`RomanianRestorationEvalTest`), on the shipped `ro.json` and `ro_bigrams.txt`: `sa` is a word
     * (mașina sa) and is `să` after `vreau`, `pot`, `trebuie`.
     */
    val LANGS = setOf("pl", "ro")

    /**
     * How strongly the sentence has to speak before it may replace a word that is itself correct: the
     * other spelling at least [DOMINANCE] times as often after this word as every other spelling together,
     * and seen at least [MIN_COUNT] times.
     *
     * Measured on 1.26 M words of held-out Polish Wikipedia (`PolishRestorationEvalTest`): with the
     * sentence, 77.7 % of the accents left off come back instead of 76.8 % (`że` after `to`, `mimo`,
     * `fakt`; `mają` after `nie`; `nazwą` after `pod`), for 0.003 % more correctly typed words rewritten —
     * `ze` before `względu`, which only the next word could tell apart. A simulation on the same text put
     * 16× / 20 at half again the gain and four times the harm.
     *
     * Romanian needs far less of it — [RO_DOMINANCE] — and says why there.
     */
    const val DOMINANCE = 64
    const val MIN_COUNT = 50

    /**
     * The same for Romanian, measured on 1.59 M words of held-out Romanian Wikipedia against the shipped
     * `ro.json` and `ro_bigrams.txt` (`RomanianRestorationEvalTest`).
     *
     * It cannot be 64. The context table is counted on text that keeps its diacritics (`ro_bigrams.txt`,
     * Leipzig news and Wikipedia without the sentences typed bare — `ngramcount.bare_sentence`), and on
     * it the conjunctive still only reaches `o sa` 8×, `ca sa` 7× and `hai sa` 5×: a fifth of what is
     * left is one writer's habit of typing `ă` and leaving out `â` and `î`. What keeps the two readings
     * of `sa` apart is the kind of word before it. After a noun the corpus writes the possessive bare —
     * `casa sa` 4.6 to one, `mașina sa` 2.8 to one, `ziua sa` always — and the sentence then agrees with
     * what was typed, whatever the dominance. The conjunctive sits apart from it: `trebuie` 26×,
     * `vreau` 25×, `putea` 30×, `pot` 21×, `trebuia` 20×, `vrea` 16×, `el` 12×, `o` 8×, `ca` 7×, `nu` 6×,
     * `hai` 5×. 5 is under all of them and over every possessive, and it halves the rewrites of the bare
     * pronoun `aceasta` onto the adjective `această` — 56 on the held-out text instead of 126 — for a
     * quarter of a point of the accents restored.
     *
     * With the sentence, 81.3 % of the accents left off come back instead of 73.1 %; of the words typed
     * bare 0.53 % are rewritten instead of 0.41 %, and of the words typed correctly 0.38 % instead of
     * 0.30 %. That is a gain of 26 to 1.
     */
    const val RO_DOMINANCE = 5

    /** The dominance the sentence needs in [lang]: its own where the language was measured at one. */
    fun dominance(lang: String): Int = if (lang == "ro") RO_DOMINANCE else DOMINANCE

    /**
     * The languages in which a word that arrived with accents is left to its author, whatever the
     * dictionary holds under its key: it is neither replaced by the sentence ([rival]) nor "restored"
     * ([restorations]). Measured for Romanian only; Polish has a gain in exactly this place — typed with
     * one of its two accents, `dziekuję` is `dziękuję` — and keeps it.
     *
     * Romanian spells the article onto the noun: `față` (the face) is `fața` with it, and the dictionary
     * holds `față` and `fata` but not one articulated form in ten. Typed with its ț, `fața` folds onto
     * a key whose commonest spelling differs from it by one more accent, and the sentence alone rewrote
     * 537 of them in the held-out text, with `rezistența`, `pași` and `cântăreața` behind it — all correct
     * words. Whoever types the ț writes diacritics; the plain `a` after it is the article, not an accent
     * left off. The rule costs nothing that is measured: the bare pass types bare words, and rewriting an
     * accented one is never a gain. It leaves the rewritten plain words as the only harm — `in` and `si`
     * out of Latin and Italian phrases, and the articulated nouns the corpus itself wrote bare.
     */
    val LEAVES_ACCENTED_ALONE = setOf("ro")

    /**
     * The dictionary frequency a restored spelling needs before Space may swap it in, for [LANGS] — the
     * lowest the dictionary has, so any listed word. Everywhere else it is [AutoCommitGate.MIN_FREQ], as
     * for any correction.
     *
     * The floor exists because a correction overrides what was typed, and for a typo that takes evidence.
     * A word that lacks only its accents is different: the dictionary does not know it, and the one word
     * it folds onto is the explanation. Measured on the same held-out text, the usual floor of 170 brought
     * back 41 % of the accents and no floor 78 %, at 0.06 % of correctly typed words rewritten against
     * 0.02 % — mostly English words in Polish text (`game` → gamę) and abbreviations. Romanian reads the
     * same way, at its own floor ([RO_MIN_FREQ]): 170 would bring back 69.7 % of its accents for 0.46 %
     * of the words typed bare, and 128 brings back 85.8 % for 0.59 %. Each of those is
     * taken back with one Backspace, and taken back twice the spelling is promoted into the personal
     * dictionary and left alone from then on (`isUsersOwnSpelling` in [LatinLanguageProvider]).
     */
    const val MIN_FREQ = 128

    /**
     * The same for Romanian, whose dictionary is counted on text with its diacritics (Leipzig news and
     * Wikipedia, with EUR-Lex for its legal words) and lists 83 000 spellings where the old one, off
     * subtitles, listed 55 000: the lowest step of its scale is a rarer word. On the held-out Wikipedia the
     * floor of 128 brings back 85.8 % of the accents for 0.59 % of the bare words and 0.43 % of the
     * correct ones rewritten; 150 brings back 81.3 % for 0.53 % and 0.38 %, and 170 69.7 % for 0.46 %
     * and 0.34 %.
     */
    const val RO_MIN_FREQ = 150

    /** The floor in [lang]: its own where the language was measured at one. */
    fun minFreq(lang: String): Int = if (lang == "ro") RO_MIN_FREQ else MIN_FREQ

    /** How the corpus spelled the word after the previous one: [spelling], [count] of [total] times. */
    data class Evidence(val spelling: String, val count: Int, val total: Long)

    /**
     * The dictionary spellings to offer for [typed], a word that is *not* itself one of them, best first:
     * the one the sentence calls for, then the rest by frequency. [forms] arrive most frequent first.
     * In a language that folds accents ([lang], [DictFold.foldsAccents]) only the spellings that keep the
     * accents already typed ([keepsTypedAccents]), so the list can be empty. Arabic folds letter forms
     * rather than accents, and every one of them stays a candidate there, as it always was. A word that
     * came with accents of its own is left alone altogether in [LEAVES_ACCENTED_ALONE].
     */
    fun restorations(lang: String, typed: String, forms: List<String>, evidence: Evidence?): List<String> {
        if (lang in LEAVES_ACCENTED_ALONE && typed.any { isAccented(it) }) return emptyList()
        val kept = if (DictFold.foldsAccents(lang)) forms.filter { keepsTypedAccents(typed, it) } else forms
        val preferred = preferred(kept, evidence) ?: return kept
        return listOf(preferred) + kept.filter { it != preferred }
    }

    /**
     * The other spelling the sentence calls for when [typed] is already a correct word, and whether the
     * evidence is strong enough to swap it in on Space — or null when the sentence agrees with what was
     * typed, says nothing, would take an accent away, or [typed] came with accents of its own in a
     * language that leaves those alone ([LEAVES_ACCENTED_ALONE]).
     */
    fun rival(typed: String, forms: List<String>, evidence: Evidence?, lang: String): Pair<String, Boolean>? {
        if (evidence == null) return null
        val preferred = preferred(forms, evidence) ?: return null
        if (preferred.equals(typed, ignoreCase = true) || !keepsTypedAccents(typed, preferred)) return null
        if (lang in LEAVES_ACCENTED_ALONE && typed.any { isAccented(it) }) return null
        return preferred to mayReplace(evidence, lang)
    }

    /**
     * Whether [form] keeps every accented letter [typed] already has, in its place. A restoration puts in
     * the accents that were left off; it never takes one away. Someone who typed `kompozycją` meant it,
     * and the dictionary holding only `kompozycja` says nothing about that — but the fold made the two one
     * key, so without this the rarer case would be "restored" into the commoner one. Same for `że` after a
     * word the corpus mostly follows with `ze`.
     */
    fun keepsTypedAccents(typed: String, form: String): Boolean {
        val accented = typed.indices.filter { isAccented(typed[it]) }
        if (accented.isEmpty()) return true
        // Accented letters fold one-to-one; only the ligatures change the length, and a word typed with
        // accents and compared against one spelled with a ligature is not a restoration anyway.
        if (typed.length != form.length) return false
        return accented.all { typed[it].equals(form[it], ignoreCase = true) }
    }

    private fun isAccented(ch: Char): Boolean = DictFold.foldAccents(ch.toString()) != ch.lowercase()

    /** Whether [evidence] outweighs every other spelling enough to override a correct word. */
    fun mayReplace(evidence: Evidence, lang: String): Boolean =
        evidence.count >= MIN_COUNT &&
            evidence.count.toLong() >= dominance(lang) * maxOf(1L, evidence.total - evidence.count)

    private fun preferred(forms: List<String>, evidence: Evidence?): String? =
        evidence?.let { e -> forms.firstOrNull { it.equals(e.spelling, ignoreCase = true) } }
}
