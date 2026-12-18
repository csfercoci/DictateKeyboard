package dev.patrickgold.florisboard.ime.dictionary

import android.text.InputType
import dev.patrickgold.florisboard.ime.editor.InputAttributes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ContactCompletionTest {
    private val text = InputType.TYPE_CLASS_TEXT
    private val email = text or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
    private fun query(type: Int, prefix: String, after: String = "", privateField: Boolean = false) =
        contactQuery(InputAttributes.wrap(type), privateField, prefix, after)

    @Test
    fun sensitiveFieldsNeverOfferContacts() {
        for (type in listOf(
            text or InputType.TYPE_TEXT_VARIATION_PASSWORD,
            text or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            text or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD,
            text or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,
        )) assertNull(query(type, "ana@example"))
        for (type in listOf(email, text, InputType.TYPE_CLASS_PHONE)) {
            assertNull(query(type, "1234", privateField = true))
        }
    }

    @Test
    fun matchesRomanianNamesAndAddressesWithoutReplacingPreviousRecipients() {
        val entry = ContactEntry("Ștefan Ionescu", "work@example.com", ContactField.EMAIL)
        for (prefix in listOf("stef", "Ion", "WORK@", "work@ex")) {
            val q = query(email, "first@example.org, $prefix")!!
            assertEquals(prefix, q.prefix)
            assertTrue(entry.matches(q))
        }
        assertFalse(entry.matches(query(email, "work@example.com")!!))
        assertEquals(ContactField.EMAIL, query(text, "Scrie la ana@ex")?.field)
        assertEquals(ContactField.EMAIL, query(text or InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS, "ana")?.field)
        assertEquals(ContactField.NAME, query(text, "Bună Ana")?.field)
    }

    @Test
    fun phoneFormattingAndMinimumLengths() {
        val phone = InputType.TYPE_CLASS_PHONE
        assertTrue(ContactEntry("Ana", "+40 723-123", ContactField.PHONE).matches(query(phone, "+40 72")!!))
        assertNull(query(phone, "+40"))
        assertNull(query(text, "a"))
        assertNull(query(text, "ana", "lia"))
        assertNull(query(InputType.TYPE_CLASS_NUMBER, "1234"))
    }
}
