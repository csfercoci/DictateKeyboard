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
            assertNull(query(type, "ana", privateField = true))
        }
    }

    @Test
    fun onlyEmailAddressesAreOffered() {
        assertNull(query(InputType.TYPE_CLASS_PHONE, "+40723123"))
        assertNull(query(text or InputType.TYPE_TEXT_VARIATION_PERSON_NAME, "Ana"))
        assertNull(query(text or InputType.TYPE_TEXT_VARIATION_POSTAL_ADDRESS, "Ana"))
        assertEquals("ana", query(email, "ana")?.prefix)
        assertEquals("ana", query(text or InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS, "ana")?.prefix)
        assertEquals("ana", query(text, "Bună ana")?.prefix)
        assertEquals("ana@ex", query(text, "Scrie la ana@ex")?.prefix)
        assertNull(query(text, "ana", "lia"))
    }

    @Test
    fun matchesRomanianNamesAndAddressesWithoutReplacingPreviousRecipients() {
        val entry = ContactEntry("Ștefan Ionescu", "work@example.com")
        for (prefix in listOf("stef", "Ion", "WORK@", "work@ex")) {
            val q = query(email, "first@example.org, $prefix")!!
            assertEquals(prefix, q.prefix)
            assertTrue(entry.matches(q))
        }
        assertFalse(entry.matches(query(email, "work@example.com")!!))
    }

    @Test
    fun prefixCheckSurvivesUnreliableEditorReads() {
        val prefix = "ana@ex"
        // The exact editor answer is authoritative, and an answer that also carries the text before
        // the prefix still proves the cursor is right after it.
        assertTrue(contactPrefixStillMatches(prefix, prefix, "stale", "after", "snapshot"))
        assertTrue(contactPrefixStillMatches(prefix, "Scrie ana@ex", "stale", "after", "snapshot"))
        // Chromium/vendor input connections can answer non-null but wrong; the snapshot still counts.
        assertTrue(contactPrefixStillMatches(prefix, "", "Scrie ana@ex", "after", "after"))
        assertTrue(contactPrefixStillMatches(prefix, "altceva", "Scrie ana@ex", "after", "after"))
        assertTrue(contactPrefixStillMatches(prefix, null, "Scrie ana@ex", "after", "after"))
        // No insert when the text moved on, the text after changed, or neither answer confirms it.
        assertFalse(contactPrefixStillMatches(prefix, "ana@exg", "Scrie ana@ex", "after", "after"))
        assertFalse(contactPrefixStillMatches(prefix, "Scrie ana@exg", "Scrie ana@exg", "after", "after"))
        assertFalse(contactPrefixStillMatches(prefix, null, "Scrie ana@exg", "after", "after"))
        assertFalse(contactPrefixStillMatches(prefix, null, "Scrie ana@ex", "after!", "after"))
        assertFalse(contactPrefixStillMatches(prefix, "altceva", "Scrie altceva", "after", "after"))
    }
}