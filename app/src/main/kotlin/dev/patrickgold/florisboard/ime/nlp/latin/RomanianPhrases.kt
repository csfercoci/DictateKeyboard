package dev.patrickgold.florisboard.ime.nlp.latin

/**
 * Short conversational continuations underrepresented in the Romanian news tables.
 * Keys use the same accent folding as the dictionary. Values retain their display spelling.
 * These are tap suggestions only, never evidence for changing typed text on Space.
 */
internal object RomanianPhrases {
    private fun fold(word: String) = DictFold.foldKey("ro", word)

    private fun phrases(vararg entries: Pair<String, List<String>>) = entries.associate { (context, words) ->
        fold(context) to words.associateBy(::fold)
    }

    // Only at the start of a run of words, so “cea mai bună” and “din ce în ce mai” are unaffected.
    private val openings = phrases(
        "bună" to listOf("dimineața", "ziua", "seara"),
        "noapte" to listOf("bună"),
        "ce mai" to listOf("faci"),
        "o zi" to listOf("frumoasă", "bună"),
        "o seară" to listOf("frumoasă", "plăcută"),
        "mulțumesc" to listOf("mult", "frumos"),
        "pe mai" to listOf("târziu"),
    )

    private val continuations = phrases(
        "vreau să" to listOf("fac", "merg"),
        "pot să" to listOf("fac"),
        "hai să" to listOf("vedem", "ne"),
        "să ne" to listOf("vedem", "auzim"),
        "ne putem" to listOf("vedea", "întâlni"),
        "ne vedem" to listOf("mâine", "azi"),
        "ne auzim" to listOf("mai", "mâine"),
        "te sun" to listOf("imediat", "mai"),
        "te rog" to listOf("să", "frumos"),
        "îți mulțumesc" to listOf("mult", "pentru"),
        "cu mare" to listOf("drag", "plăcere"),
        "la ce" to listOf("oră"),
        "în câteva" to listOf("minute"),
        "sunt pe" to listOf("drum"),
        "am ajuns" to listOf("acasă"),
        "te aștept" to listOf("la", "acasă"),
        "îți trimit" to listOf("acum", "imediat"),
        "îți doresc" to listOf("o"),
        "te sun mai" to listOf("târziu"),
        "ne auzim mai" to listOf("târziu"),
        "ne vedem mai" to listOf("târziu"),
        "îți doresc o" to listOf("zi", "seară"),
    )

    /** [context] contains the last three folded words, or fewer at the start of a clause. */
    fun suggestions(context: List<String>): Map<String, String> {
        val key = context.joinToString(" ")
        if (context.size <= 2) return openings[key] ?: continuations[key].orEmpty()
        return continuations[key] ?: continuations[key.substringAfter(' ')].orEmpty()
    }

    /** The learned store keeps literal spellings in frequency order. Compare all sources
     * by folded key, then restore the user's preferred spelling for a learned candidate. */
    fun rank(
        learned: List<String>,
        phrases: Map<String, String>,
        deep: List<String>,
        shallow: List<String>,
        max: Int,
    ): List<Pair<String, Boolean>> {
        val preferred = if (phrases.isEmpty()) deep else phrases.keys.toList() + deep
        if (learned.isEmpty()) return LatinLanguageProvider.mergePredictions(learned, preferred, shallow, max)
        val personal = buildMap {
            for (word in learned) putIfAbsent(fold(word), word)
        }
        return LatinLanguageProvider.mergePredictions(personal.keys.toList(), preferred, shallow, max)
            .map { (key, isLearned) -> (personal[key] ?: key) to isLearned }
    }

    fun completion(context: List<String>, typed: String, known: Set<String>): Map.Entry<String, String>? {
        val options = suggestions(context)
        if (options.isEmpty() || typed.isEmpty()) return null
        val prefix = fold(typed)
        return options.entries.firstOrNull { (key, spelling) ->
            key.startsWith(prefix) && key in known &&
                AccentRestoration.keepsTypedAccents(typed, spelling.take(typed.length))
        }
    }
}
