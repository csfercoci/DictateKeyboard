/*
 * Copyright (C) 2020-2025 The FlorisBoard Contributors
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

package dev.patrickgold.florisboard.ime.theme

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.BlendMode
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.widget.ImageView
import androidx.annotation.RequiresApi
import androidx.autofill.inline.UiVersions
import androidx.autofill.inline.common.ImageViewStyle
import androidx.autofill.inline.common.TextViewStyle
import androidx.autofill.inline.common.ViewStyle
import androidx.autofill.inline.v1.InlineSuggestionUi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.appContext
import dev.patrickgold.florisboard.extensionManager
import dev.patrickgold.florisboard.ime.smartbar.CachedInlineSuggestionsStyle
import dev.patrickgold.florisboard.ime.smartbar.CachedInlineSuggestionsThemeStyle
import dev.patrickgold.florisboard.lib.devtools.flogInfo
import dev.patrickgold.florisboard.lib.ext.ExtensionComponentName
import dev.patrickgold.florisboard.lib.ext.ExtensionMeta
import dev.patrickgold.florisboard.lib.io.ZipUtils
import dev.patrickgold.florisboard.lib.util.TimeUtils.javaLocalTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.florisboard.lib.kotlin.collectIn
import org.florisboard.lib.kotlin.io.FsDir
import org.florisboard.lib.kotlin.io.deleteContentsRecursively
import org.florisboard.lib.kotlin.io.subDir
import org.florisboard.lib.kotlin.io.subFile
import org.florisboard.lib.snygg.SnyggStylesheet
import org.florisboard.lib.snygg.ui.querySnyggStylesheet
import org.florisboard.lib.snygg.value.SnyggDpSizeValue
import org.florisboard.lib.snygg.value.SnyggStaticColorValue
import java.time.LocalTime
import java.util.*
import java.util.concurrent.atomic.AtomicInteger

/**
 * Core class which manages the keyboard theme. Note, that this does not affect the UI theme of the
 * Settings Activities.
 */
class ThemeManager(context: Context) {
    private val prefs by FlorisPreferenceStore
    private val appContext by context.appContext()
    private val extensionManager by context.extensionManager()

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    private val _indexedThemeConfigs = MutableStateFlow(mapOf<ExtensionComponentName, ThemeExtensionComponent>() to 0)
    val indexedThemeConfigs get() = _indexedThemeConfigs.asStateFlow()
    private val indexedThemeConfigVersion = AtomicInteger(0)

    val previewThemeId = MutableStateFlow<ExtensionComponentName?>(null)
    val previewThemeInfo = MutableStateFlow<ThemeInfo?>(null)
    val configurationChangeCounter = MutableStateFlow(0)

    private val cachedThemeInfos = mutableListOf<ThemeInfo>()
    private val activeThemeGuard = Mutex(locked = false)
    private val _activeThemeInfo = MutableStateFlow(ThemeInfo.DEFAULT)
    val activeThemeInfo get() = _activeThemeInfo.asStateFlow()

    init {
        extensionManager.themes.collectIn(scope) { themeExtensions ->
            val version = indexedThemeConfigVersion.incrementAndGet()
            _indexedThemeConfigs.value = buildMap {
                for (themeExtension in themeExtensions) {
                    for (themeComponent in themeExtension.themes) {
                        put(ExtensionComponentName(themeExtension.meta.id, themeComponent.id), themeComponent)
                    }
                }
            } to version
        }
        indexedThemeConfigs.collectIn(scope) {
            updateActiveTheme { cachedThemeInfos.clear() }
        }
        combine(
            prefs.theme.mode.asFlow(),
            prefs.theme.dayThemeId.asFlow(),
            prefs.theme.nightThemeId.asFlow(),
            previewThemeId,
            previewThemeInfo,
            configurationChangeCounter,
        ) {}.collectIn(scope) {
            updateActiveTheme()
        }
    }

    /**
     * Updates the current theme ref and loads the corresponding theme, as well as notifies all
     * callback receivers about the new theme.
     */
    suspend fun updateActiveTheme(action: () -> Unit = { }) = activeThemeGuard.withLock {
        action()
        previewThemeInfo.value?.let { previewThemeInfo ->
            _activeThemeInfo.value = previewThemeInfo
            return@withLock
        }
        val activeName = evaluateActiveThemeName()
        val cachedInfo = cachedThemeInfos.find { it.name == activeName }
        if (cachedInfo != null) {
            _activeThemeInfo.value = cachedInfo
            return@withLock
        }
        val themeExt = extensionManager.getExtensionById(activeName.extensionId) as? ThemeExtension
        val themeExtRef = themeExt?.sourceRef
        if (themeExtRef == null) {
            return@withLock
        }
        val themeConfig = themeExt.themes.find { it.id == activeName.componentId }
        if (themeConfig == null) {
            return@withLock
        }
        // TODO: loaded dir is implemented already...
        // TODO: this leaks the loaded dir, but at least the state is not kaput from compose viewpoint
        val loadedDir = appContext.cacheDir.subDir("loaded").subDir(UUID.randomUUID().toString())
        runCatching {
            loadedDir.mkdirs()
            loadedDir.deleteContentsRecursively()
            ZipUtils.unzip(appContext, themeExtRef, loadedDir).getOrThrow()
            flogInfo { "Loaded extension ${themeExt.meta.id} into $loadedDir" }
            val stylesheetFile = loadedDir.subFile(themeConfig.stylesheetPath())
            val stylesheetJson = stylesheetFile.readText()
            SnyggStylesheet.fromJson(stylesheetJson).getOrThrow()
        }.fold(
            onSuccess = { newStylesheet ->
                val newInfo = ThemeInfo(activeName, themeConfig, newStylesheet, loadedDir, null)
                cachedThemeInfos.add(newInfo)
                _activeThemeInfo.value = newInfo
            },
            onFailure = { cause ->
                _activeThemeInfo.value = ThemeInfo.DEFAULT.copy(
                    loadFailure = LoadFailure(themeExt.meta, themeConfig, cause)
                )
            },
        )
    }

    private fun evaluateActiveThemeName(): ExtensionComponentName {
        previewThemeId.value?.let { return it }
        return when (prefs.theme.mode.get()) {
            ThemeMode.ALWAYS_DAY -> {
                prefs.theme.dayThemeId.get()
            }
            ThemeMode.ALWAYS_NIGHT -> {
                prefs.theme.nightThemeId.get()
            }
            ThemeMode.FOLLOW_SYSTEM -> if (appContext.resources.configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            ) {
                prefs.theme.nightThemeId.get()
            } else {
                prefs.theme.dayThemeId.get()
            }
            ThemeMode.FOLLOW_TIME -> {
                val current = LocalTime.now()
                val sunrise = prefs.theme.sunriseTime.get().javaLocalTime
                val sunset = prefs.theme.sunsetTime.get().javaLocalTime
                if (current in sunrise..sunset) {
                    prefs.theme.dayThemeId.get()
                } else {
                    prefs.theme.nightThemeId.get()
                }
            }
        }
    }

    /**
     * Creates a new inline suggestion UI bundle.
     *
     * @param context The context of the parent view/controller.
     *
     * @return A bundle containing all necessary attributes for the inline suggestion views to properly display.
     */
    @SuppressLint("RestrictedApi")
    @RequiresApi(Build.VERSION_CODES.R)
    fun createInlineSuggestionUiStyleBundle(context: Context): Bundle? {
        val activeTheme = _activeThemeInfo.value
        val accentColor = prefs.theme.accentColor.get()
        val cached = CachedInlineSuggestionsStyle
        val themeStyle = if (
            cached != null &&
            cached.themeName == activeTheme.name &&
            cached.accentColor == accentColor
        ) {
            cached
        } else {
            val queried = querySnyggStylesheet(
                context = context,
                stylesheet = activeTheme.stylesheet,
                elementNames = listOf(
                    FlorisImeUi.InlineAutofillChip.elementName,
                    FlorisImeUi.Window.elementName,
                ),
                dynamicAccentColor = accentColor,
                materialYouFlags = activeTheme.config.materialYouFlags,
            )
            CachedInlineSuggestionsThemeStyle(
                themeName = activeTheme.name,
                accentColor = accentColor,
                chipStyleSet = queried.getValue(FlorisImeUi.InlineAutofillChip.elementName),
                windowStyleSet = queried.getValue(FlorisImeUi.Window.elementName),
            ).also { CachedInlineSuggestionsStyle = it }
        }

        val isNightTheme = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val fallbackBg = if (isNightTheme) Color(0xFF2B2D31) else Color(0xFFFFFFFF)
        val fallbackFg = if (isNightTheme) Color.White else Color.Black
        val fallbackWindowBg = if (isNightTheme) Color(0xFF141A23) else Color(0xFFE8EAED)

        val chipStyleSet = themeStyle.chipStyleSet
        val bgColor = chipStyleSet.background(default = fallbackBg)
        val fgColor = chipStyleSet.foreground(default = fallbackFg)
        val windowBgColor = themeStyle.windowStyleSet.background(default = fallbackWindowBg)
        val explicitBorderWidthDp = (chipStyleSet.borderWidth as? SnyggDpSizeValue)?.dp?.value ?: 0f

        val visualSpec = resolveInlineChipVisualSpec(
            bgColor = bgColor,
            fgColor = fgColor,
            windowBgColor = windowBgColor,
            isNightTheme = isNightTheme,
            explicitBorderWidthDp = explicitBorderWidthDp,
        )

        val bgDrawable = Icon.createWithResource(context, visualSpec.drawableResId).apply {
            val tintArgb = visualSpec.tintArgb
            val blendMode = when (visualSpec.tintMode) {
                InlineChipTintMode.NONE -> null
                InlineChipTintMode.MODULATE -> BlendMode.MODULATE
                InlineChipTintMode.SRC_ATOP -> BlendMode.SRC_ATOP
            }
            if (tintArgb != null && blendMode != null) {
                setTint(tintArgb)
                setTintBlendMode(blendMode)
            }
        }

        val res = context.resources
        val chipPadStart = res.getDimensionPixelSize(R.dimen.suggestion_chip_bg_padding_start)
        val chipPadTop = res.getDimensionPixelSize(R.dimen.suggestion_chip_bg_padding_top)
        val chipPadEnd = res.getDimensionPixelSize(R.dimen.suggestion_chip_bg_padding_end)
        val chipPadBottom = res.getDimensionPixelSize(R.dimen.suggestion_chip_bg_padding_bottom)
        val singleIconPad = res.getDimensionPixelSize(R.dimen.suggestion_single_icon_chip_padding)
        val iconSize = res.getDimensionPixelSize(R.dimen.suggestion_chip_icon_size)
        val elementGap = res.getDimensionPixelSize(R.dimen.suggestion_chip_element_gap)

        val chipStyle = ViewStyle.Builder().run {
            setBackground(bgDrawable)
            setPadding(chipPadStart, chipPadTop, chipPadEnd, chipPadBottom)
            build()
        }
        val singleIconChipStyle = ViewStyle.Builder().run {
            setBackground(bgDrawable)
            setPadding(singleIconPad, chipPadTop, singleIconPad, chipPadBottom)
            build()
        }
        val startIconStyle = ImageViewStyle.Builder().run {
            setScaleType(ImageView.ScaleType.FIT_CENTER)
            setMaxWidth(iconSize)
            setMaxHeight(iconSize)
            setLayoutMargin(0, 0, elementGap, 0)
            build()
        }
        val endIconStyle = ImageViewStyle.Builder().run {
            setScaleType(ImageView.ScaleType.FIT_CENTER)
            setMaxWidth(iconSize)
            setMaxHeight(iconSize)
            setLayoutMargin(elementGap, 0, 0, 0)
            build()
        }
        val singleIconChipIconStyle = ImageViewStyle.Builder().run {
            setScaleType(ImageView.ScaleType.FIT_CENTER)
            setMaxWidth(iconSize)
            setMaxHeight(iconSize)
            setLayoutMargin(0, 0, 0, 0)
            build()
        }
        val titleStyle = TextViewStyle.Builder().run {
            setLayoutMargin(
                res.getDimensionPixelSize(R.dimen.suggestion_chip_fg_title_margin_start),
                res.getDimensionPixelSize(R.dimen.suggestion_chip_fg_title_margin_top),
                res.getDimensionPixelSize(R.dimen.suggestion_chip_fg_title_margin_end),
                res.getDimensionPixelSize(R.dimen.suggestion_chip_fg_title_margin_bottom),
            )
            setTextColor(visualSpec.titleColorArgb)
            setTextSize(14f)
            setTypeface("sans-serif-medium", Typeface.NORMAL)
            build()
        }
        val subtitleStyle = TextViewStyle.Builder().run {
            setLayoutMargin(
                res.getDimensionPixelSize(R.dimen.suggestion_chip_fg_subtitle_margin_start),
                res.getDimensionPixelSize(R.dimen.suggestion_chip_fg_subtitle_margin_top),
                res.getDimensionPixelSize(R.dimen.suggestion_chip_fg_subtitle_margin_end),
                res.getDimensionPixelSize(R.dimen.suggestion_chip_fg_subtitle_margin_bottom),
            )
            setTextColor(visualSpec.subtitleColorArgb)
            setTextSize(12.5f)
            setTypeface("sans-serif", Typeface.NORMAL)
            build()
        }
        val suggestionStyle = InlineSuggestionUi.newStyleBuilder().run {
            setSingleIconChipStyle(singleIconChipStyle)
            setSingleIconChipIconStyle(singleIconChipIconStyle)
            setChipStyle(chipStyle)
            setStartIconStyle(startIconStyle)
            setEndIconStyle(endIconStyle)
            setTitleStyle(titleStyle)
            setSubtitleStyle(subtitleStyle)
            build()
        }
        return UiVersions.newStylesBuilder().run {
            addStyle(suggestionStyle)
            build()
        }
    }

    data class ThemeInfo(
        val name: ExtensionComponentName,
        val config: ThemeExtensionComponent,
        val stylesheet: SnyggStylesheet,
        val loadedDir: FsDir?,
        val loadFailure: LoadFailure?,
    ) {
        override fun toString(): String {
            return "ThemeInfo(name=$name, config=$config, loadedDir=$loadedDir)"
        }

        companion object {
            val DEFAULT = ThemeInfo(
                name = extCoreTheme("base"),
                config = ThemeExtensionComponentImpl(id = "base", label = "Base", authors = listOf()),
                stylesheet = FlorisImeThemeBaseStyle,
                loadedDir = null,
                loadFailure = null,
            )
        }
    }

    data class LoadFailure(
        val extension: ExtensionMeta,
        val component: ThemeExtensionComponent,
        val cause: Throwable,
    )

    data class RemoteColors(
        val packageName: String,
        val colorPrimary: SnyggStaticColorValue?,
        val colorPrimaryVariant: SnyggStaticColorValue?,
        val colorSecondary: SnyggStaticColorValue?,
    ) {
        companion object {
            val DEFAULT = RemoteColors("undefined", null, null, null)
        }
    }
}

internal enum class InlineChipTintMode {
    NONE,
    MODULATE,
    SRC_ATOP,
}

internal data class InlineChipVisualSpec(
    val isDarkChip: Boolean,
    val drawableResId: Int,
    val tintArgb: Int?,
    val tintMode: InlineChipTintMode,
    val titleColorArgb: Int,
    val subtitleColorArgb: Int,
    val opaqueBgArgb: Int,
)

private fun compositeOver(fg: Color, bg: Color): Color {
    val outAlpha = fg.alpha + bg.alpha * (1f - fg.alpha)
    if (outAlpha <= 0f) return Color.Transparent
    val inv = fg.alpha
    val bgFactor = bg.alpha * (1f - fg.alpha)
    return Color(
        red = ((fg.red * inv + bg.red * bgFactor) / outAlpha).coerceIn(0f, 1f),
        green = ((fg.green * inv + bg.green * bgFactor) / outAlpha).coerceIn(0f, 1f),
        blue = ((fg.blue * inv + bg.blue * bgFactor) / outAlpha).coerceIn(0f, 1f),
        alpha = outAlpha.coerceIn(0f, 1f),
    )
}

internal fun resolveInlineChipVisualSpec(
    bgColor: Color,
    fgColor: Color,
    windowBgColor: Color,
    isNightTheme: Boolean,
    explicitBorderWidthDp: Float,
): InlineChipVisualSpec {
    val isDarkChip = if (fgColor.alpha > 0f) fgColor.luminance() > 0.5f else isNightTheme
    val baseWindow = if (isDarkChip) Color(0xFF141A23) else Color(0xFFE8EAED)
    val effectiveWindow = if (windowBgColor.alpha >= 1f) {
        windowBgColor
    } else {
        compositeOver(windowBgColor, baseWindow)
    }
    val opaqueBg = (if (bgColor.alpha >= 1f) bgColor else compositeOver(bgColor, effectiveWindow))
        .copy(alpha = 1f)
    val opaqueBgArgb = opaqueBg.toArgb()
    val hasExplicitBorder = explicitBorderWidthDp >= 1f

    val drawableResId: Int
    val tintArgb: Int?
    val tintMode: InlineChipTintMode

    if (!isDarkChip) {
        drawableResId = if (hasExplicitBorder) {
            R.drawable.inline_autofill_chip_bg_contrast
        } else {
            R.drawable.inline_autofill_chip_bg
        }
        tintArgb = opaqueBgArgb
        tintMode = InlineChipTintMode.MODULATE
    } else if (hasExplicitBorder && (opaqueBgArgb and 0x00FFFFFF) == 0) {
        drawableResId = R.drawable.inline_autofill_chip_bg_contrast_dark
        tintArgb = null
        tintMode = InlineChipTintMode.NONE
    } else {
        val r = opaqueBg.red
        val g = opaqueBg.green
        val b = opaqueBg.blue
        val maxChannel = maxOf(r, g, b)
        if (maxChannel > 0.96f) {
            drawableResId = R.drawable.inline_autofill_chip_bg
            tintArgb = opaqueBgArgb
            tintMode = InlineChipTintMode.MODULATE
        } else {
            val targetRim = if (hasExplicitBorder) 0.65f else 0.14f
            val sa = maxOf(1f - targetRim, maxChannel).coerceIn(0.05f, 0.96f)
            val tintColor = Color(
                red = (r / sa).coerceIn(0f, 1f),
                green = (g / sa).coerceIn(0f, 1f),
                blue = (b / sa).coerceIn(0f, 1f),
                alpha = sa,
            )
            drawableResId = if (hasExplicitBorder) {
                R.drawable.inline_autofill_chip_bg_contrast_dark
            } else {
                R.drawable.inline_autofill_chip_bg_dark
            }
            tintArgb = tintColor.toArgb()
            tintMode = InlineChipTintMode.SRC_ATOP
        }
    }

    val effectiveFg = if (fgColor.alpha > 0f) {
        fgColor
    } else if (isDarkChip) {
        Color.White
    } else {
        Color.Black
    }
    val titleColorArgb = effectiveFg.copy(alpha = 1f).toArgb()
    val subtitleColorArgb = effectiveFg.copy(alpha = if (hasExplicitBorder) 1f else 178f / 255f).toArgb()

    return InlineChipVisualSpec(
        isDarkChip = isDarkChip,
        drawableResId = drawableResId,
        tintArgb = tintArgb,
        tintMode = tintMode,
        titleColorArgb = titleColorArgb,
        subtitleColorArgb = subtitleColorArgb,
        opaqueBgArgb = opaqueBgArgb,
    )
}
