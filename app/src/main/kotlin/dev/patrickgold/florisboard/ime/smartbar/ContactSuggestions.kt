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
import dev.patrickgold.florisboard.ime.dictionary.CONTACT_QUERY_MAX_PREFIX
import dev.patrickgold.florisboard.ime.dictionary.ContactEntry
import dev.patrickgold.florisboard.ime.dictionary.contactPrefixStillMatches
import dev.patrickgold.florisboard.ime.dictionary.contactQuery
import dev.patrickgold.florisboard.ime.editor.FlorisEditorInfo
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

// Only e-mail rows are read. Keystrokes never go into a provider query.
private suspend fun Context.readEmailEntries(): List<ContactEntry> = withContext(Dispatchers.IO) {
    val rows = mutableListOf<ContactEntry>()
    try {
        contentResolver.query(
            Data.CONTENT_URI, arrayOf(Data.DISPLAY_NAME_PRIMARY, Kind.Email.ADDRESS),
            "${Data.MIMETYPE} = ?", arrayOf(Kind.Email.CONTENT_ITEM_TYPE),
            "${Data.DISPLAY_NAME_PRIMARY} COLLATE LOCALIZED ASC",
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                currentCoroutineContext().ensureActive()
                val name = cursor.getString(0).orEmpty().trim()
                val value = cursor.getString(1).orEmpty().trim()
                if (value.isNotEmpty() && value.none(Char::isISOControl)) rows.add(ContactEntry(name, value))
            }
        }
        rows
    } catch (e: RuntimeException) {
        currentCoroutineContext().ensureActive()
        emptyList()
    }
}

internal class ContactOffer(val candidate: WordSuggestionCandidate, val accept: () -> Unit)

/**
 * Whether [current] still describes the field [captured] was composed for. The EditorInfo object
 * can be replaced for the same field, so identity is only the fast path.
 */
private fun isSameContactField(captured: FlorisEditorInfo, current: FlorisEditorInfo): Boolean {
    if (captured.base === current.base) return true
    return captured.packageName == current.packageName &&
        captured.inputAttributes.raw == current.inputAttributes.raw &&
        captured.base.fieldId == current.base.fieldId &&
        captured.base.fieldName == current.base.fieldName
}

@Composable
internal fun contactOffers(): List<ContactOffer> {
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

    // Forget the rows on field change, opt-out, or leaving this suggestion strip.
    return key(info.base) {
        val entries by produceState<List<ContactEntry>>(emptyList()) { value = context.readEmailEntries() }
        key(query, entries.isNotEmpty()) {
            val matches by produceState<List<ContactEntry>>(emptyList()) {
                value = withContext(Dispatchers.Default) {
                    entries.asSequence().filter { it.matches(query) }.distinctBy { it.value }.take(4).toList()
                }
            }
            matches.map { row ->
                ContactOffer(WordSuggestionCandidate(row.value, row.name.takeIf { it.isNotBlank() && it != row.value })) {
                    val currentInfo = editor.activeInfo
                    val currentContent = editor.activeContent
                    val liveBefore = runCatching {
                        editor.textBeforeCursorFromEditor(CONTACT_QUERY_MAX_PREFIX)
                    }.getOrNull()
                    val prefixMatches = contactPrefixStillMatches(
                        prefix = query.prefix,
                        liveBefore = liveBefore,
                        currentBefore = currentContent.textBeforeSelection,
                        currentAfter = currentContent.textAfterSelection,
                        snapshotAfter = content.textAfterSelection,
                    )
                    if (!keyboard.fieldTakesKeys && isSameContactField(info, currentInfo) &&
                        !keyboard.activeState.isIncognitoMode && !currentInfo.imeOptions.flagNoPersonalizedLearning &&
                        prefs.suggestion.contactSuggestions.get() && prefs.suggestion.enabled.get() &&
                        context.canReadContacts() && !currentContent.selection.isSelectionMode && prefixMatches
                    ) {
                        runCatching { editor.replaceTextBeforeCursor(query.prefix.length, row.value) }
                    }
                }
            }
        }
    }
}
