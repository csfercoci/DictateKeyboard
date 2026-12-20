package dev.patrickgold.florisboard.ime.nlp.latin

/**
 * Short conversational continuations underrepresented in the Romanian news tables.
 * Keys use the same accent folding as the dictionary. Values retain their display spelling.
 * These are tap suggestions only, never evidence for changing typed text on Space.
 */
internal object RomanianPhrases {
    private fun fold(word: String) = DictFold.foldKey("ro", word)

    // Only at the start of a run of words, so "cea mai bună" and "din ce în ce mai" are unaffected.
    // The entries live in `ime/dict/ro_phrases.txt` under [openings] / [continuations].
    private fun section(name: String): Map<String, Map<String, String>> =
        RomanianLexicon.phrases[name].orEmpty().associate { (context, words) ->
            fold(context) to words.associateBy(::fold)
        }

    private val openings: Map<String, Map<String, String>>
        get() = section("openings")

    private val continuations: Map<String, Map<String, String>>
        get() = section("continuations")

    /** [context] contains the last three folded words, or fewer at the start of a clause. */
    fun suggestions(context: List<String>): Map<String, String> {
        val key = context.joinToString(" ")
        val explicit = if (context.size <= 2) {
            openings[key] ?: continuations[key].orEmpty()
        } else {
            continuations[key] ?: continuations[key.substringAfter(' ')].orEmpty()
        }
        val agreement = context.lastOrNull()?.let(RomanianWordGender::adjectiveSuggestions).orEmpty()
        if (agreement.isEmpty()) return explicit
        return buildMap {
            putAll(explicit)
            for (word in agreement) putIfAbsent(fold(word), word)
        }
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