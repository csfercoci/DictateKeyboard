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

package dev.patrickgold.florisboard.ime.smartbar

import android.os.Build
import android.view.View
import android.view.ViewGroup
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.ime.nlp.NlpInlineAutofillSuggestion
import dev.patrickgold.florisboard.ime.popup.GlobalStateNumPopupsShowing
import dev.patrickgold.florisboard.ime.theme.FlorisImeUi
import dev.patrickgold.florisboard.lib.ext.ExtensionComponentName
import dev.patrickgold.florisboard.lib.toIntOffset
import org.florisboard.lib.compose.florisHorizontalScroll
import org.florisboard.lib.snygg.SnyggSinglePropertySet
import org.florisboard.lib.snygg.ui.rememberSnyggThemeQuery

val InlineSuggestionsChipMargin = PaddingValues(horizontal = 4.dp, vertical = 6.dp)

internal data class CachedInlineSuggestionsThemeStyle(
    val themeName: ExtensionComponentName,
    val accentColor: Color,
    val chipStyleSet: SnyggSinglePropertySet,
    val windowStyleSet: SnyggSinglePropertySet,
)

@Volatile
internal var CachedInlineSuggestionsStyle: CachedInlineSuggestionsThemeStyle? = null

@Composable
fun InlineSuggestionsStyleCache(themeName: ExtensionComponentName, accentColor: Color) {
    val chipStyleSet = rememberSnyggThemeQuery(FlorisImeUi.InlineAutofillChip.elementName)
    val windowStyleSet = rememberSnyggThemeQuery(FlorisImeUi.Window.elementName)
    SideEffect {
        CachedInlineSuggestionsStyle = CachedInlineSuggestionsThemeStyle(
            themeName = themeName,
            accentColor = accentColor,
            chipStyleSet = chipStyleSet,
            windowStyleSet = windowStyleSet,
        )
    }
}

@RequiresApi(Build.VERSION_CODES.R)
@Composable
fun InlineSuggestionsUi(
    inlineSuggestions: List<NlpInlineAutofillSuggestion>,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    val numPopupsShowing by GlobalStateNumPopupsShowing.collectAsState()
    val isZOrderedOnTop by remember { derivedStateOf { numPopupsShowing == 0 } }

    Row(
        modifier = modifier
            .fillMaxSize()
            .florisHorizontalScroll(
                state = scrollState,
                scrollbarHeight = CandidatesRowScrollbarHeight,
            )
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (inlineSuggestion in inlineSuggestions) {
            val suggestionView = inlineSuggestion.view ?: continue
            // Keyed on the view itself, because that is the thing being placed. Without a key Compose
            // may reuse this slot for a different suggestion when the autofill service refreshes its
            // list, and then hand a still-attached view to a second holder (issue #287).
            key(suggestionView) {
                var chipPos by remember { mutableStateOf<IntOffset?>(null) }
                val cornerRadius = dimensionResource(R.dimen.suggestions_chip_corner_radius)
                val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
                AndroidView(
                    modifier = Modifier
                        .padding(InlineSuggestionsChipMargin)
                        .onGloballyPositioned { chipPos = it.positionInParent().toIntOffset() }
                        .clip(shape),
                    factory = {
                        // These views are made by the autofill service, not here, so this factory
                        // hands back one that already exists — and it may still be sitting in the
                        // holder built for the previous list. ViewGroup.addView throws outright in
                        // that case and takes the keyboard with it, so detach it first.
                        (suggestionView.parent as? ViewGroup)?.removeView(suggestionView)
                        suggestionView
                    },
                    update = { view ->
                        view.isZOrderedOnTop = isZOrderedOnTop
                        val position = chipPos
                        if (position == null || scrollState.viewportSize == 0 || view.width == 0) {
                            view.clipBounds = null
                            view.visibility = View.VISIBLE
                            return@AndroidView
                        }
                        val xMin = scrollState.value
                        val xMax = scrollState.value + scrollState.viewportSize
                        if (xMin <= position.x && position.x + view.width <= xMax) {
                            view.clipBounds = null
                            view.visibility = View.VISIBLE
                        } else {
                            view.clipBounds = android.graphics.Rect(
                                (xMin - position.x).coerceAtLeast(0),
                                0,
                                (xMax - position.x).coerceAtMost(view.width),
                                view.height,
                            )
                            view.visibility = if (view.clipBounds.isEmpty) View.INVISIBLE else View.VISIBLE
                        }
                    },
                )
            }
        }
        // Android credentials always come first. Address and phone completions remain reachable.
        for (offer in contactOffers(inline = true)) {
            CandidateItem(
                candidate = offer.candidate,
                displayMode = CandidatesDisplayMode.DYNAMIC_SCROLLABLE,
                modifier = Modifier.fillMaxHeight().widthIn(max = 220.dp),
                onClick = offer.accept,
                longPressDelay = 500L,
            )
        }
    }
}
