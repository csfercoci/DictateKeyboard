/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.ime.nlp.latin

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A measuring stand for Romanian typed without its diacritics: `vreau sa merg`, `am si`, `il vad`.
 *
 * The Romanian table [DictFold] already folds accents, so `sa` reaches `să` and `si` reaches `și`
 * without anyone asking. What it could not do until now is settle a word that is *itself* correct:
 * `sa` is a word (mașina sa), and the keyboard left it alone after `vreau` too. [AccentRestoration]
 * answers that from the folded bigram table, and this measures what the answer does to running text
 * — the same two passes as [PolishRestorationEvalTest]:
 *
 *  - **Typed bare.** Every word with its diacritics stripped. The gain is the share of accented words
 *    that come back right; the harm is the share of words *without* accents that get rewritten anyway.
 *  - **Typed correctly.** Every word exactly as written. Nothing here should change at all; whatever
 *    does is a correct word the keyboard took away from someone who typed it right.
 *
 * It replays the decisions of [LatinLanguageProvider.suggest] for a folding language — the
 * dictionary's spellings per fold key, [AccentRestoration] with the evidence of the folded bigram
 * table, and the frequency floors for a silent swap — over the **shipped** `ro.json` and
 * `ro_bigrams.txt`, so it measures exactly what a phone carries.
 *
 * ### Held out on purpose
 *
 * The bigram table was counted on Leipzig *news* (`ron_news_2024_1M`) and *Wikipedia*
 * (`ron_wikipedia_2021_1M`, nine sentences in ten); the text measured here is the tenth of the
 * Wikipedia corpus the table never saw. Both leave out the sentences typed without diacritics
 * (`ngramcount.bare_sentence`). Create the holdout once with
 *
 *     cd tools/glide-dict && python3 -c "import ngramcount; ngramcount.runs_path('ron_wikipedia_2021_1M', 'dist/corpora', 'holdout', 'ro')"
 *
 * The corpus is a generated artefact outside git, so the measurement skips when it is missing, like
 * [PolishRestorationEvalTest]; the rules themselves are covered by [AccentRestorationTest] either way.
 */
class RomanianRestorationEvalTest {

    private companion object {
        const val HELD_OUT = "tools/glide-dict/dist/corpora/ron_wikipedia_2021_1M-holdout.clean.runs"

        // Floors, not targets. Measured 81.27 % / 0.531 % / 0.383 % with the dictionary and the table both
        // counted on text with its diacritics (59.39 % / 0.452 % / 0.326 % when only the table was, and
        // 56.73 % / 0.514 % / 0.371 % on the unfiltered table); a change that trades one for the other has
        // to be argued in the commit, not slipped past a single-number assertion.
        // The harm is an order of magnitude above Polish's for a reason the corpus shows: the top of the
        // list is `in` and `si` as they stand in Latin phrases and foreign names, which a Romanian typist
        // meant as `în` and `și`.
        const val MIN_RESTORED = 0.55
        const val MAX_BARE_HARM = 0.0055
        const val MAX_CORRECT_HARM = 0.0040
    }

    private fun repoFile(relative: String): File? {
        var dir = File(".").absoluteFile
        repeat(5) {
            val candidate = File(dir, relative)
            if (candidate.isFile) return candidate
            dir = dir.parentFile ?: return null
        }
        return null
    }

    private fun fold(word: String) = DictFold.foldKey("ro", word)

    /** The provider's index over the shipped assets: every spelling of a fold key, most frequent first. */
    private inner class Shipped {
        val data = EvalKeyboard.parseDict(EvalKeyboard.dictFile("ro.json").readText())
        val forms = HashMap<String, MutableList<String>>(data.size)
        val bigrams = NgramIndex.parse(EvalKeyboard.dictFile("ro_bigrams.txt").readText()) { fold(it) }

        init {
            for (word in data.keys) forms.getOrPut(fold(word)) { ArrayList(1) }.add(word)
            for (list in forms.values) list.sortByDescending { data[it] ?: 0 }
        }

        /** What Space commits for [typed] after the folded word [prev], with autocorrect on. */
        fun committed(typed: String, prev: String?, floor: Int = AccentRestoration.minFreq("ro"), sentence: Boolean = true): String {
            val key = fold(typed)
            val spellings = forms[key] ?: return typed
            val evidence = prev?.takeIf { sentence }?.let { p ->
                bigrams.spellingOf("$p $key")?.let { (spelling, count) ->
                    AccentRestoration.Evidence(spelling, count, bigrams.countOf("$p $key"))
                }
            }
            // Case aside, as the user would capitalise a name the dictionary stores with a capital.
            if (spellings.any { it.equals(typed, ignoreCase = true) }) {
                val (form, mayReplace) = AccentRestoration.rival(typed, spellings, evidence, "ro") ?: return typed
                return if (mayReplace && (data[form] ?: 0) >= AutoCommitGate.MIN_FREQ) form else typed
            }
            val first = AccentRestoration.restorations("ro", typed, spellings, evidence).firstOrNull() ?: return typed
            return if ((data[first] ?: 0) >= floor) first else typed
        }
    }

    @Test
    fun `the sentence settles the words Romanian spells two ways`() {
        val shipped = Shipped()
        fun after(prev: String?, typed: String) = shipped.committed(typed, prev)

        // `sa` is a word — and after a verb that takes the conjunctive it is `să`, practically every time.
        for (verb in listOf("vreau", "pot", "trebuie", "putea", "vrem", "poate", "am")) {
            assertEquals("să", after(verb, "sa"), "`sa` after `$verb`")
        }
        // The colloquial future and the verb behind it: `o sa vad` is `o să văd`, and on text that
        // keeps its diacritics the table writes `o să` eight times as often as `o sa`, and `hai să` five.
        for (verb in listOf("vrea", "trebuia", "o", "hai")) {
            assertEquals("să", after(verb, "sa"), "`sa` after `$verb`")
        }
        assertEquals("să", after("o", "sa"))
        // …but the possessive is left alone: it is what was typed, and the sentence says so too.
        for (noun in listOf("masina", "cartea", "casa", "prietenul")) {
            assertEquals("sa", after(noun, "sa"), "`sa` after `$noun`")
        }
        // Without a sentence there is nothing to go on, so a correct word is never touched.
        assertEquals("sa", after(null, "sa"))
        assertEquals("va", after(null, "va"))

        // A spelling the language does not have comes back from the dictionary alone.
        assertEquals("și", after(null, "si"))
        assertEquals("și", after("am", "si"))
        assertEquals("îl", after(null, "il"))
        assertEquals("au", after("si", "au")) // `și au`: the accent belongs to the word before
        // Typed correctly, it stays exactly as typed — never folded onto a different word.
        assertEquals("să", after("masina", "să"))
        assertEquals("Sa", after("masina", "Sa"))
        assertEquals("Și", after(null, "Și"))
        // Someone who typed an accent meant it: it is never taken away to reach a commoner spelling.
        assertEquals("s-a", after("el", "s-a"))
        assertTrue("ro" in AccentRestoration.LANGS, "the rules were measured for Romanian")
    }

    @Test
    fun measureRomanianAccentRestoration() {
        val heldOut = repoFile(HELD_OUT)
        if (heldOut == null) {
            println("\n=== Romanian without diacritics ===")
            println("skipped: the generated corpora are not in the repository")
            return
        }
        val shipped = Shipped()

        class Result(
            val restored: Double,
            val bareHarm: Double,
            val correctHarm: Double,
            val missed: Map<String, Long>,
            val harms: Map<String, Long>,
            val correctHarms: Map<String, Long>,
        )

        fun measure(floor: Int, sentence: Boolean = true): Result {
            var accented = 0L
            var restored = 0L
            var plain = 0L
            var bareHarm = 0L
            var tokens = 0L
            var correctHarm = 0L
            val missed = HashMap<String, Long>()
            val harms = HashMap<String, Long>()
            val correctHarms = HashMap<String, Long>()
            for (run in heldOut.readLines()) {
                var prev: String? = null
                for (token in run.split(' ').filter { it.isNotEmpty() }) {
                    if (!token.all { it.isLetter() }) {
                        prev = null
                        continue
                    }
                    val bare = fold(token)
                    val fix = shipped.committed(bare, prev, floor, sentence).lowercase()
                    if (bare != token) {
                        accented++
                        if (fix == token) restored++ else missed.merge("$bare→$token", 1L, Long::plus)
                    } else {
                        plain++
                        if (fix != token) {
                            bareHarm++
                            harms.merge("$token→$fix", 1L, Long::plus)
                        }
                    }
                    tokens++
                    val kept = shipped.committed(token, prev, floor, sentence).lowercase()
                    if (kept != token) {
                        correctHarm++
                        correctHarms.merge("$token→$kept", 1L, Long::plus)
                    }
                    prev = bare
                }
            }
            return Result(
                restored.toDouble() / accented, bareHarm.toDouble() / plain, correctHarm.toDouble() / tokens,
                missed, harms, correctHarms,
            )
        }

        fun top(m: Map<String, Long>, n: Int) = m.entries.sortedByDescending { it.value }.take(n)
            .joinToString { "${it.key} (${it.value})" }
        println()
        println("=== Romanian without diacritics — held-out Wikipedia, bigram evidence from news ===")
        println("%-28s %12s %18s %18s".format("floor for a silent swap", "restored", "bare harm", "correct harm"))
        for (floor in listOf(128, AccentRestoration.minFreq("ro"), AutoCommitGate.MIN_FREQ)) {
            val r = measure(floor)
            println(
                "%-28s %11.2f%% %17.4f%% %17.4f%%".format(
                    if (floor == AccentRestoration.minFreq("ro")) "$floor  (shipped)" else "$floor",
                    100 * r.restored, 100 * r.bareHarm, 100 * r.correctHarm,
                ),
            )
        }
        // What the previous word adds: `sa` read as `să` after `vreau`, `pot`, `trebuie`.
        val blind = measure(AccentRestoration.minFreq("ro"), sentence = false)
        println(
            "%-28s %11.2f%% %17.4f%% %17.4f%%".format(
                "${AccentRestoration.minFreq("ro")}, no sentence",
                100 * blind.restored, 100 * blind.bareHarm, 100 * blind.correctHarm,
            ),
        )
        val result = measure(AccentRestoration.minFreq("ro"))
        println("  missed:        " + top(result.missed, 12))
        println("  bare harm:     " + top(result.harms, 12))
        println("  correct harm:  " + top(result.correctHarms, 12))
        println()

        assertTrue(result.restored >= MIN_RESTORED, "restored ${100 * result.restored}% < ${100 * MIN_RESTORED}%")
        assertTrue(result.bareHarm <= MAX_BARE_HARM, "bare harm ${100 * result.bareHarm}% > ${100 * MAX_BARE_HARM}%")
        assertTrue(
            result.correctHarm <= MAX_CORRECT_HARM,
            "correct harm ${100 * result.correctHarm}% > ${100 * MAX_CORRECT_HARM}%",
        )
    }
}
