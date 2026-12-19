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

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WordSplitTest {
    private val freq = mapOf(
        "fac" to 223, "asta" to 243,
        "sunt" to 255, "un" to 243, "bun" to 215,
        "nu" to 254, "mai" to 242, "ai" to 3,
    )

    private fun split(word: String): String? = runBlocking {
        WordSplit.split(
            word,
            freqOf = { freq[it] ?: 0 },
            isKnown = { it.lowercase() in freq },
        )
    }

    @Test
    fun `a letter that replaced the space is dropped between two words`() {
        assertEquals("fac asta", split("facvasta"))
    }

    @Test
    fun `the most frequent reading wins where the junction letter is ambiguous`() {
        // `b` could be the missing space (→ `sunt un`) or the start of the second word (→ `sunt bun`);
        // `un` is the more frequent pair partner, so the space reading wins.
        assertEquals("sunt un", split("suntbun"))
    }

    @Test
    fun `a missing space with the letter starting the second word`() {
        // `numai` with `mai` far more frequent than `ai`: `nu mai`, not `nu ai`.
        assertEquals("nu mai", split("numai"))
    }

    @Test
    fun `both sides must be words of their own`() {
        assertNull(split("facvastax"))
        assertNull(split("facvvasta"))
    }

    @Test
    fun `a single letter is never a word of its own`() {
        assertNull(split("avasta"))
        assertNull(split("facva"))
    }

    @Test
    fun `the words keep the casing they were typed in`() {
        assertEquals("Fac asta", split("Facvasta"))
    }

    @Test
    fun `only letters beside the bar can be the missing space`() {
        assertNull(split("facqasta"))
    }
}
