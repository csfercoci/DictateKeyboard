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
 * Finds two words glued together by a space that never made it.
 *
 * The space bar borders on the bottom letter row, so a thumb that means to hit space sometimes
 * lands on `c`, `v`, `b`, `n` or `m` instead: `facvasta` for `fac asta`. When the whole word is
 * unknown and one of those letters sits between two dictionary words, the letter was the missing
 * space and the words are offered split apart.
 *
 * Pure logic, no Android dependency: the caller supplies what counts as a known word and how
 * frequent it is.
 */
internal object WordSplit {
    /** Keys that neighbour the space bar on a QWERTY bottom row. */
    private val STRAY = setOf('c', 'v', 'b', 'n', 'm')

    /** Both words must be real words, so at least two letters each. */
    const val MIN_SIDE = 2

    /**
     * The split for [word], or null when no stray letter separates two known words.
     *
     * Three readings are tried at each stray letter and the most frequent pair wins, because the
     * junction letter is genuinely ambiguous — `suntbun` is as much `sunt un` (the letter *was* the
     * space) as `sunt bun` (the space is simply missing and the letter starts the second word):
     * 1. the letter was the space (`facvasta` → `fac asta`, letter dropped);
     * 2. the space is missing, the letter starts the right word (`bunvenit` → `bun venit`);
     * 3. the space is missing, the letter ends the left word.
     *
     * [isKnown] says whether a side is a word at all; [freqOf] ranks the readings (0 for words with
     * no frequency of their own, like the personal dictionary's).
     */
    suspend fun split(
        word: String,
        freqOf: (String) -> Int,
        isKnown: suspend (String) -> Boolean,
    ): String? {
        if (word.length < 2 * MIN_SIDE + 1) return null
        var best: String? = null
        var bestScore = 0L
        suspend fun consider(left: String, right: String) {
            if (!isKnown(left) || !isKnown(right)) return
            val score = maxOf(1, freqOf(left)).toLong() * maxOf(1, freqOf(right))
            if (score > bestScore) {
                bestScore = score
                best = "$left $right"
            }
        }
        for (i in MIN_SIDE..word.length - 1 - MIN_SIDE) {
            if (word[i] !in STRAY) continue
            consider(word.substring(0, i), word.substring(i + 1))
            consider(word.substring(0, i), word.substring(i))
            consider(word.substring(0, i + 1), word.substring(i + 1))
        }
        return best
    }
}
