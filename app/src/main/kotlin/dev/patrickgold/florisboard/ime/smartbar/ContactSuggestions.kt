package dev.patrickgold.florisboard.ime.smartbar

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract.CommonDataKinds as Kind
import android.provider.ContactsContract.Data
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.editorInstance
import dev.patrickgold.florisboard.ime.dictionary.ContactEntry
import dev.patrickgold.florisboard.ime.dictionary.ContactField
import dev.patrickgold.florisboard.ime.dictionary.contactQuery
import dev.patrickgold.florisboard.ime.nlp.WordSuggestionCandidate
import dev.patrickgold.florisboard.keyboardManager
import dev.patrickgold.jetpref.datastore.model.collectAsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

private fun Context.canReadContacts() =
    checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

// Only fetch the relevant kind of data. Keystrokes never go into a provider query.
private suspend fun Context.readEntries(field: ContactField): List<ContactEntry> = withContext(Dispatchers.IO) {
    val mime = when (field) {
        ContactField.EMAIL -> Kind.Email.CONTENT_ITEM_TYPE
        ContactField.PHONE -> Kind.Phone.CONTENT_ITEM_TYPE
        ContactField.NAME -> Kind.StructuredName.CONTENT_ITEM_TYPE
    }
    val rows = mutableListOf<ContactEntry>()
    try {
        contentResolver.query(
            Data.CONTENT_URI, arrayOf(Data.DISPLAY_NAME_PRIMARY, Data.DATA1),
            "${Data.MIMETYPE} = ?", arrayOf(mime), "${Data.DISPLAY_NAME_PRIMARY} COLLATE LOCALIZED ASC",
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                currentCoroutineContext().ensureActive()
                val name = cursor.getString(0).orEmpty().trim()
                val value = if (field == ContactField.NAME) name else cursor.getString(1).orEmpty().trim()
                if (value.isNotEmpty() && value.none(Char::isISOControl)) rows.add(ContactEntry(name, value, field))
            }
        }
        rows
    } catch (e: RuntimeException) {
        currentCoroutineContext().ensureActive()
        emptyList()
    }
}

internal class ContactOffer(val candidate: WordSuggestionCandidate, val accept: () -> Unit)

@Composable
internal fun contactOffers(inline: Boolean = false): List<ContactOffer> {
    val prefs by FlorisPreferenceStore
    val enabled by prefs.suggestion.contactSuggestions.collectAsState()
    val suggestions by prefs.suggestion.enabled.collectAsState()
    if (!enabled || !suggestions) return emptyList()
    val context = LocalContext.current
    val editor by context.editorInstance()
    val keyboard by context.keyboardManager()
    val internalField by remember(keyboard) {
        combine(
            listOf<Flow<Any?>>(
                keyboard.translateQuery, keyboard.translateFocused, keyboard.emojiSearchQuery,
                keyboard.gifSearchQuery, keyboard.stickerSearchQuery, keyboard.clipboardSearchQuery,
            ),
        ) { keyboard.fieldTakesKeys }.distinctUntilChanged()
    }.collectAsState(initial = keyboard.fieldTakesKeys)
    if (internalField) return emptyList()
    val state by keyboard.activeState.collectAsState()
    val info by editor.activeInfoFlow.collectAsState()
    val privateField = state.isIncognitoMode || info.imeOptions.flagNoPersonalizedLearning
    if (privateField || info.isRawInputEditor || !context.canReadContacts()) return emptyList()
    val content by editor.activeContentFlow.collectAsState()
    if (content.selection.isSelectionMode || content.phantomSpacePending) return emptyList()
    val query = contactQuery(info.inputAttributes, privateField, content.textBeforeSelection, content.textAfterSelection)
        ?: return emptyList()
    if (inline && query.field == ContactField.NAME) return emptyList()

    // Forget the rows on field change, opt-out, or leaving this suggestion strip.
    return key(info.base, query.field) {
        val entries by produceState<List<ContactEntry>>(emptyList()) { value = context.readEntries(query.field) }
        key(query, entries.isNotEmpty()) {
            val matches by produceState<List<ContactEntry>>(emptyList()) {
                value = withContext(Dispatchers.Default) {
                    entries.asSequence().filter { it.matches(query) }.distinctBy { it.value }.take(4).toList()
                }
            }
            matches.map { row ->
                ContactOffer(WordSuggestionCandidate(row.value, row.name.takeIf { it.isNotBlank() && it != row.value })) {
                    val currentContent = editor.activeContent
                    val liveBefore = editor.textBeforeCursorFromEditor(query.prefix.length)
                    val prefixMatches = liveBefore?.equals(query.prefix) ?: (
                        currentContent.textBeforeSelection.endsWith(query.prefix) &&
                            currentContent.textAfterSelection == content.textAfterSelection
                    )
                    if (!keyboard.fieldTakesKeys && editor.activeInfo.base === info.base &&
                        !keyboard.activeState.isIncognitoMode && !editor.activeInfo.imeOptions.flagNoPersonalizedLearning &&
                        prefs.suggestion.contactSuggestions.get() && prefs.suggestion.enabled.get() &&
                        context.canReadContacts() && !currentContent.selection.isSelectionMode && prefixMatches
                    ) {
                        editor.replaceTextBeforeCursor(query.prefix.length, row.value)
                    }
                }
            }
        }
    }
}
