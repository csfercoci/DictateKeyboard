package dev.patrickgold.florisboard.ime.dictionary

import dev.patrickgold.florisboard.ime.editor.InputAttributes
import java.text.Normalizer

internal const val CONTACT_QUERY_MAX_PREFIX = 128

internal data class ContactQuery(val prefix: String) {
    val key = contactKey(prefix)
}

/**
 * Resolves the contact lookup for the current field. Only e-mail addresses are ever offered:
 * general text fields can start a lookup from a name or an address, while phone/name-specific
 * fields are left alone.
 */
internal fun contactQuery(
    input: InputAttributes,
    privateField: Boolean,
    before: String,
    after: String,
): ContactQuery? {
    if (privateField || after.firstOrNull()?.let { it.isLetterOrDigit() || it in "@._+-" } == true) return null
    val token = before.takeLastWhile { !it.isWhitespace() && it !in ",;:<>()" }
    when (input.type) {
        InputAttributes.Type.TEXT -> when (input.variation) {
            InputAttributes.Variation.EMAIL_ADDRESS, InputAttributes.Variation.WEB_EMAIL_ADDRESS -> Unit
            InputAttributes.Variation.NORMAL, InputAttributes.Variation.SHORT_MESSAGE,
            InputAttributes.Variation.LONG_MESSAGE, InputAttributes.Variation.WEB_EDIT_TEXT -> {
                if (input.flagTextNoSuggestions) return null
            }
            else -> return null
        }
        else -> return null
    }
    if (token.isEmpty() || token.length > CONTACT_QUERY_MAX_PREFIX) return null
    val query = ContactQuery(token)
    return query.takeIf { it.key.count(Char::isLetterOrDigit) >= 2 }
}

private fun contactKey(text: String): String =
    Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
        .filterNot { it.category == CharCategory.NON_SPACING_MARK }

internal class ContactEntry(val name: String, val value: String) {
    private val key = contactKey(value)
    private val names = contactKey(name).split(' ', '-', ',')

    fun matches(query: ContactQuery): Boolean = !value.equals(query.prefix, ignoreCase = true) &&
        (key.startsWith(query.key) || names.any { it.startsWith(query.key) })
}

/**
 * The prefix check a contact tap must pass before replacing text.
 *
 * An editor answer ending in [prefix] is authoritative even when it also contains the text before
 * it. One that contains the prefix and continues past it means the user has typed on, so the chip is
 * stale and no write is attempted. Some editors answer with a non-null but unrelated string instead
 * of null, so every other answer falls back to the content snapshot the chip was built from.
 */
internal fun contactPrefixStillMatches(
    prefix: String,
    liveBefore: String?,
    currentBefore: String,
    currentAfter: String,
    snapshotAfter: String,
): Boolean {
    if (liveBefore != null) {
        if (liveBefore.endsWith(prefix)) return true
        if (liveBefore.contains(prefix)) return false
    }
    return currentBefore.endsWith(prefix) && currentAfter == snapshotAfter
}
