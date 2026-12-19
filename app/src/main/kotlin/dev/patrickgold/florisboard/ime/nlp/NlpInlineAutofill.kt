/*
 * Copyright (C) 2024-2025 The FlorisBoard Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package dev.patrickgold.florisboard.ime.nlp

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.util.Size
import android.view.ViewGroup
import android.view.inputmethod.InlineSuggestion
import android.view.inputmethod.InlineSuggestionInfo
import android.widget.inline.InlineContentView
import androidx.annotation.RequiresApi
import dev.patrickgold.florisboard.lib.devtools.LogTopic
import dev.patrickgold.florisboard.lib.devtools.flogInfo
import dev.patrickgold.florisboard.lib.devtools.flogWarning
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class NlpInlineAutofillSuggestion(
    val info: InlineSuggestionInfo,
    val view: InlineContentView?,
)

/**
 * Field-level key of an inline suggestion: what kind of suggestion it is, not which credential
 * it carries — the framework exposes no per-credential identity (`InlineSuggestionInfo` carries
 * only type, autofill hints, source and pinned state).
 */
internal data class InlineSuggestionKey(
    val type: String,
    val hints: Int,
)

/**
 * The API levels at which the platform starts handing the IME the same credential twice:
 *  - Android 15 (API 35, "Integrate Credential Manager with autofill"): credentials gathered from
 *    every credential provider are shown in the autofill fallback UIs, inline suggestions included,
 *    next to the ones the autofill service answered with — those arrive platform-sourced
 *    (`InlineSuggestionInfo.SOURCE_PLATFORM`).
 *  - Android 17 (API 37): the integrated credential autofill service answers through the regular
 *    autofill pipeline too, with chips that keep the provider's own style instead of the style the
 *    IME asked for in its request (the response ignores the host spec for them).
 *
 * Below API 35 only the user's autofill service answers, so nothing may be filtered out.
 */
internal const val PLATFORM_SOURCED_TWINS_FROM_API = Build.VERSION_CODES.VANILLA_ICE_CREAM
internal const val PROVIDER_STYLED_TWINS_FROM_API = 37

/**
 * Drops the redundant half of a credential that reaches the IME twice, keeping the chip that fills
 * the field directly whenever its twin is also present. Pure and framework-free so the version gate
 * and the twin matching stay unit-testable.
 */
internal fun <T> dropRedundantCredentialTwins(
    rows: List<T>,
    sdkInt: Int,
    keyOf: (T) -> InlineSuggestionKey,
    isPlatformSourced: (T) -> Boolean,
    isProviderStyled: (T) -> Boolean,
    isPinned: (T) -> Boolean,
): List<T> {
    if (rows.size <= 1) return rows
    val platformTwins = sdkInt >= PLATFORM_SOURCED_TWINS_FROM_API
    val providerStyledTwins = sdkInt >= PROVIDER_STYLED_TWINS_FROM_API
    if (!platformTwins && !providerStyledTwins) return rows

    // A pinned suggestion is one the provider requires the IME to show whenever it shows inline
    // suggestions, so a pinned chip is never the twin to remove.
    fun isTwin(row: T): Boolean = !isPinned(row) && (
        (platformTwins && isPlatformSourced(row)) ||
            (providerStyledTwins && isProviderStyled(row))
        )
    val directKeys = rows.asSequence().filterNot(::isTwin).map(keyOf).toHashSet()
    if (directKeys.isEmpty()) return rows
    return rows.filterNot { row -> isTwin(row) && keyOf(row) in directKeys }
}

/**
 * Compares two inline style bundles structurally, kept framework-free: only scalars and nested
 * bundles take part, so the style that made the round trip through the system server still matches
 * the one the IME built. Parcelable values (the chip background icon, for example) are skipped:
 * they can't tell our own theme's style from a provider's anyway.
 */
internal fun styleBundlesMatch(a: Map<*, *>, b: Map<*, *>): Boolean {
    if (a.size != b.size) return false
    for ((key, left) in a) {
        if (!b.containsKey(key) || !styleValuesMatch(left, b[key])) return false
    }
    return true
}

private fun styleValuesMatch(a: Any?, b: Any?): Boolean = when {
    a is Map<*, *> && b is Map<*, *> -> styleBundlesMatch(a, b)
    a is BooleanArray && b is BooleanArray -> a.contentEquals(b)
    a is IntArray && b is IntArray -> a.contentEquals(b)
    a is LongArray && b is LongArray -> a.contentEquals(b)
    a is FloatArray && b is FloatArray -> a.contentEquals(b)
    a is Array<*> && b is Array<*> -> a.size == b.size && a.indices.all { styleValuesMatch(a[it], b[it]) }
    a is Iterable<*> && b is Iterable<*> -> {
        val left = a.toList()
        val right = b.toList()
        left.size == right.size && left.indices.all { styleValuesMatch(left[it], right[it]) }
    }
    isStyleScalar(a) && isStyleScalar(b) -> a == b
    isStyleScalar(a) || isStyleScalar(b) -> false
    else -> true
}

private fun isStyleScalar(value: Any?): Boolean =
    value == null || value is String || value is Number || value is Boolean || value is Char || value is Enum<*>

object NlpInlineAutofill {
    private val currentSequenceId = AtomicInteger(0)

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    val suggestions: StateFlow<List<NlpInlineAutofillSuggestion>>
        field = MutableStateFlow(emptyList())

    var suggestionsChipHeightPx: Int = 0

    @RequiresApi(Build.VERSION_CODES.R)
    fun showInlineSuggestions(
        context: Context,
        rawSuggestions: List<InlineSuggestion>,
        hostStyle: Bundle? = null,
    ): Boolean {
        val sequenceId = generateSequenceId()

        // Decide before inflating: a twin that is dropped from a later inflate callback would flash
        // in the Smartbar for a frame or two before disappearing again.
        val suggestions = runCatching {
            dropRedundantCredentialTwins(
                rawSuggestions,
                sdkInt = Build.VERSION.SDK_INT,
                keyOf = { it.info.credentialKey() },
                isPlatformSourced = { it.info.source == InlineSuggestionInfo.SOURCE_PLATFORM },
                isProviderStyled = { !it.info.usesHostStyle(hostStyle) },
                isPinned = { it.info.isPinned },
            )
        }.onFailure { error ->
            flogWarning(LogTopic.IMS_EVENTS) { "Failed to compare inline suggestions: $error" }
        }.getOrDefault(rawSuggestions)

        if (suggestions.isEmpty()) {
            return false
        }

        rawSuggestions.forEachIndexed { index, suggestion ->
            val kept = suggestions.any { it === suggestion }
            flogInfo(LogTopic.IMS_EVENTS) {
                "Inline suggestion #$index ${suggestion.info.describeForLog(hostStyle)} " +
                    if (kept) "shown" else "dropped as credential twin"
            }
        }

        scope.launch {
            // InlineSuggestion.inflate() rejects an invalid size with IllegalArgumentException (issue #145):
            // a non-positive height — which happens when the Smartbar row is smaller than the chip margins
            // (some themes/keyboard heights make suggestionsChipHeightPx come out <= 0) — is neither within
            // the request's [min,max] nor wrap_content. Fall back to WRAP_CONTENT height so it stays valid.
            val height = suggestionsChipHeightPx
            val size = if (height > 0) {
                Size(ViewGroup.LayoutParams.WRAP_CONTENT, height)
            } else {
                Size(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            // Callbacks run on the main executor. Publish each usable view immediately, preserving
            // provider order even if a sibling fails to inflate or never calls back.
            val rows = arrayOfNulls<NlpInlineAutofillSuggestion>(suggestions.size)
            for ((index, suggestion) in suggestions.withIndex()) {
                if (currentSequenceId.get() != sequenceId) break
                try {
                    suggestion.inflate(context, size, context.mainExecutor) { view ->
                        if (view != null && currentSequenceId.get() == sequenceId) {
                            rows[index] = NlpInlineAutofillSuggestion(suggestion.info, view)
                            publish(sequenceId, rows.filterNotNull())
                        }
                    }
                } catch (_: IllegalArgumentException) {
                    flogWarning { "Autofill provider rejected inline suggestion size" }
                }
            }
        }

        return true
    }

    fun clearInlineSuggestions() {
        generateSequenceId()
    }

    @Synchronized
    @RequiresApi(Build.VERSION_CODES.R)
    private fun publish(sequenceId: Int, rows: List<NlpInlineAutofillSuggestion>) {
        if (sequenceId != currentSequenceId.get()) return
        // Keep pinned suggestions up front.
        suggestions.value = rows.sortedByDescending { it.info.isPinned }
    }

    @Synchronized
    private fun generateSequenceId(): Int {
        suggestions.value = emptyList()
        return currentSequenceId.incrementAndGet()
    }
}

@RequiresApi(Build.VERSION_CODES.R)
private fun InlineSuggestionInfo.credentialKey() = InlineSuggestionKey(
    type = type,
    hints = autofillHints?.contentHashCode() ?: 0,
)

@RequiresApi(Build.VERSION_CODES.R)
private fun InlineSuggestionInfo.describeForLog(hostStyle: Bundle?): String =
    "source=$source type=$type hints=${autofillHints?.joinToString()} pinned=$isPinned " +
        "hostStyle=${usesHostStyle(hostStyle)}"

@RequiresApi(Build.VERSION_CODES.R)
private fun InlineSuggestionInfo.usesHostStyle(hostStyle: Bundle?): Boolean {
    if (hostStyle == null) return true
    val style = inlinePresentationSpec.style ?: return false
    return styleBundlesMatch(hostStyle.toStyleValueMap(), style.toStyleValueMap())
}

private fun Bundle.toStyleValueMap(): Map<String, Any?> = keySet().associateWith { key ->
    when (val value = get(key)) {
        is Bundle -> value.toStyleValueMap()
        else -> value
    }
}