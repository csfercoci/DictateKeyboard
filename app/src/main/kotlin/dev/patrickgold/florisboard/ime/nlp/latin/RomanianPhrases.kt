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
        "la mulți" to listOf("ani"),
        "ce mai" to listOf("faci", "zici"),
        "cum mai" to listOf("ești"),
        "să ai" to listOf("o"),
        "o zi" to listOf("frumoasă", "bună", "ușoară"),
        "o seară" to listOf("frumoasă", "plăcută", "liniștită"),
        "o săptămână" to listOf("frumoasă", "ușoară", "bună"),
        "un weekend" to listOf("plăcut", "frumos", "liniștit"),
        "mulțumesc" to listOf("mult", "frumos", "pentru"),
        "mersi" to listOf("mult", "frumos"),
        "scuze" to listOf("de", "pentru", "că"),
        "îmi pare" to listOf("rău", "bine"),
        "pe mai" to listOf("târziu"),
        "cu plăcere" to listOf("oricând"),
        "nu e" to listOf("problemă", "nimic", "cazul"),
        "nicio" to listOf("problemă", "grijă"),
        "totul e" to listOf("bine", "ok", "gata"),
        "abia aștept" to listOf("să"),
    )

    private val continuations = phrases(
        // Verb + conjunctive marker. This deliberately predicts the accented conjunction `să`.
        // The unaccented possessive `sa` is offered after nominal contexts below.
        "vreau" to listOf("să"),
        "vrei" to listOf("să"),
        "vrea" to listOf("să"),
        "vrem" to listOf("să"),
        "vreți" to listOf("să"),
        "vor" to listOf("să"),
        "pot" to listOf("să"),
        "poți" to listOf("să"),
        "poate" to listOf("să"),
        "putem" to listOf("să"),
        "puteți" to listOf("să"),
        "trebuie" to listOf("să"),
        "încerc" to listOf("să"),
        "încerci" to listOf("să"),
        "încearcă" to listOf("să"),
        "încep" to listOf("să"),
        "începem" to listOf("să"),
        "să" to listOf("mă"),
        "eu" to listOf("mă", "am", "sunt"),
        "vreau să" to listOf("fac", "merg", "mă"),
        "pot să" to listOf("fac", "vin", "ajung", "mă"),
        "nu pot să" to listOf("vin", "ajung", "cred"),
        "trebuie să" to listOf("merg", "plec", "fac", "mă"),
        "să mă" to listOf("duc", "uit", "întorc", "simt", "gândesc"),
        "mă duc" to listOf("la", "acasă", "acum"),
        "am nevoie" to listOf("de", "să"),
        "hai să" to listOf("vedem", "ne", "vorbim"),
        "să ne" to listOf("vedem", "auzim", "întâlnim"),
        "ne putem" to listOf("vedea", "întâlni", "auzi"),
        "ne vedem" to listOf("mâine", "azi"),
        "ne auzim" to listOf("mai", "mâine", "diseară"),
        "vorbim" to listOf("mai", "mâine", "diseară"),
        "te sun" to listOf("imediat", "mai", "diseară"),
        "te rog" to listOf("să", "frumos", "mult"),
        "îți mulțumesc" to listOf("mult", "pentru", "din"),
        "cu mare" to listOf("drag", "plăcere"),
        "cu siguranță" to listOf("da"),
        "în regulă" to listOf("mulțumesc"),
        "la ce" to listOf("oră"),
        "în câteva" to listOf("minute", "ore", "zile"),
        "peste câteva" to listOf("minute", "ore"),
        "cât mai" to listOf("repede", "curând", "devreme"),
        "când ai" to listOf("timp", "chef"),
        "ai timp" to listOf("azi", "mâine", "acum"),
        "ești liber" to listOf("azi", "mâine", "diseară"),
        "sunt pe" to listOf("drum", "aproape"),
        "am ajuns" to listOf("acasă", "deja"),
        "am plecat" to listOf("de", "spre"),
        "ajung în" to listOf("câteva", "zece", "două"),
        "te aștept" to listOf("la", "acasă", "afară"),
        "îți trimit" to listOf("acum", "imediat", "mâine"),
        "îți dau" to listOf("un", "mesaj", "de"),
        "dă-mi un" to listOf("semn", "mesaj", "telefon"),
        "lasă-mă să" to listOf("văd", "verific"),
        "nu știu" to listOf("dacă", "când", "sigur"),
        "cred că" to listOf("da", "nu", "e"),
        "sper că" to listOf("ești", "totul", "ai"),
        "îți doresc" to listOf("o", "mult", "numai"),
        "te sun mai" to listOf("târziu"),
        "ne auzim mai" to listOf("târziu"),
        "ne vedem mai" to listOf("târziu"),
        "vorbim mai" to listOf("târziu"),
        "să ai o" to listOf("zi", "seară", "săptămână"),
        "îți doresc o" to listOf("zi", "seară", "săptămână"),
        "o zi cât" to listOf("mai"),
        "mai vorbim" to listOf("mâine", "diseară", "noi"),
        "spune-mi dacă" to listOf("ai", "poți", "vrei"),
        "anunță-mă când" to listOf("ajungi", "ești", "poți"),
        // Postposed possessive forms agree with feminine nouns. They keep the unaccented spelling `sa`.
        "casa" to listOf("sa", "mea", "ta"),
        "cartea" to listOf("sa", "mea", "ta"),
        "mama" to listOf("sa", "mea", "ta"),
    )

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
