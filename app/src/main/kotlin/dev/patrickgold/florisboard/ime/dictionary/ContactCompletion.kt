package dev.patrickgold.florisboard.ime.dictionary

import dev.patrickgold.florisboard.ime.editor.InputAttributes
import java.text.Normalizer

internal enum class ContactField { NAME, EMAIL, PHONE }

internal data class ContactQuery(val field: ContactField, val prefix: String) {
    val key = contactKey(prefix, field)
}

internal fun contactQuery(
    input: InputAttributes,
    privateField: Boolean,
    before: String,
    after: String,
): ContactQuery? {
    if (privateField || after.firstOrNull()?.let { it.isLetterOrDigit() || it in "@._+-" } == true) return null
    val token = before.takeLastWhile { !it.isWhitespace() && it !in ",;:<>()" }
    val field = when (input.type) {
        InputAttributes.Type.PHONE -> ContactField.PHONE
        InputAttributes.Type.TEXT -> when (input.variation) {
            InputAttributes.Variation.EMAIL_ADDRESS, InputAttributes.Variation.WEB_EMAIL_ADDRESS -> ContactField.EMAIL
            InputAttributes.Variation.NORMAL, InputAttributes.Variation.PERSON_NAME,
            InputAttributes.Variation.SHORT_MESSAGE, InputAttributes.Variation.LONG_MESSAGE,
            InputAttributes.Variation.WEB_EDIT_TEXT -> when {
                input.flagTextNoSuggestions -> return null
                '@' in token -> ContactField.EMAIL
                token.all { it.isLetter() || it in "-'’" } -> ContactField.NAME
                else -> return null
            }
            else -> return null
        }
        else -> return null
    }
    val prefix = if (field == ContactField.PHONE) before.trimStart() else token
    if (prefix.isEmpty() || prefix.length > 128) return null
    if (field == ContactField.PHONE && prefix.any { !it.isDigit() && it !in " +()-." }) return null
    val query = ContactQuery(field, prefix)
    return query.takeIf { it.key.count(Char::isLetterOrDigit) >= if (field == ContactField.PHONE) 3 else 2 }
}

private fun contactKey(text: String, field: ContactField): String =
    if (field == ContactField.PHONE) text.filter(Char::isDigit)
    else Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
        .filterNot { it.category == CharCategory.NON_SPACING_MARK }

internal class ContactEntry(val name: String, val value: String, field: ContactField) {
    private val key = contactKey(value, field)
    private val names = if (field == ContactField.PHONE) emptyList() else
        contactKey(name, ContactField.NAME).split(' ', '-', ',')

    fun matches(query: ContactQuery): Boolean = !value.equals(query.prefix, ignoreCase = true) &&
        (key.startsWith(query.key) || names.any { it.startsWith(query.key) })
}
