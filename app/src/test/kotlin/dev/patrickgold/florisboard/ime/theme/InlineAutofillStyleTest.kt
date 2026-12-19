package dev.patrickgold.florisboard.ime.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import dev.patrickgold.florisboard.R
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InlineAutofillStyleTest {
    private fun srcAtopOverOpaque(tintArgb: Int, dstR: Float, dstG: Float, dstB: Float): Triple<Int, Int, Int> {
        val tint = Color(tintArgb)
        val sa = tint.alpha
        val outR = (tint.red * sa + dstR * (1f - sa)).coerceIn(0f, 1f)
        val outG = (tint.green * sa + dstG * (1f - sa)).coerceIn(0f, 1f)
        val outB = (tint.blue * sa + dstB * (1f - sa)).coerceIn(0f, 1f)
        return Triple((outR * 255f).roundToInt(), (outG * 255f).roundToInt(), (outB * 255f).roundToInt())
    }

    private fun assertRgbClose(expected: Color, actual: Triple<Int, Int, Int>, tolerance: Int = 1) {
        val er = (expected.red * 255f).roundToInt()
        val eg = (expected.green * 255f).roundToInt()
        val eb = (expected.blue * 255f).roundToInt()
        assertTrue(abs(er - actual.first) <= tolerance, "Expected R=$er, got ${actual.first}")
        assertTrue(abs(eg - actual.second) <= tolerance, "Expected G=$eg, got ${actual.second}")
        assertTrue(abs(eb - actual.third) <= tolerance, "Expected B=$eb, got ${actual.third}")
    }

    @Test
    fun lightThemesUseModulatedLightPillDrawableWithExactSurfaceColor() {
        val cases = listOf(
            Color(0xFFFFFFFF) to Color(0xFF000000), // Floris Day
            Color(0xFFFDFAF4) to Color(0xFF2B241D), // Dictate Sand
        )
        for ((surface, fg) in cases) {
            val spec = resolveInlineChipVisualSpec(
                bgColor = surface,
                fgColor = fg,
                windowBgColor = Color(0xFFE0E0E0),
                isNightTheme = false,
                explicitBorderWidthDp = 0f,
            )
            assertFalse(spec.isDarkChip)
            assertEquals(R.drawable.inline_autofill_chip_bg, spec.drawableResId)
            assertEquals(InlineChipTintMode.MODULATE, spec.tintMode)
            assertEquals(surface.toArgb(), spec.tintArgb)
            assertEquals(255, (spec.titleColorArgb ushr 24) and 0xFF)
            assertEquals(178, (spec.subtitleColorArgb ushr 24) and 0xFF)
        }
    }

    @Test
    fun darkThemesUseSrcAtopDarkPillWithExactFillAndVisibleLightRim() {
        val surfaces = listOf(
            Color(0xFF424242), // Floris Night
            Color(0xFF1D2733), // Dictate Deep
            Color(0xFF000000), // Pure Night / black surface
        )
        for (surface in surfaces) {
            val spec = resolveInlineChipVisualSpec(
                bgColor = surface,
                fgColor = Color(0xFFF1F6FB),
                windowBgColor = Color(0xFF0D1218),
                isNightTheme = true,
                explicitBorderWidthDp = 0f,
            )
            assertTrue(spec.isDarkChip)
            assertEquals(R.drawable.inline_autofill_chip_bg_dark, spec.drawableResId)
            assertEquals(InlineChipTintMode.SRC_ATOP, spec.tintMode)
            val tint = assertNotNull(spec.tintArgb)

            // Solid black base renders the exact theme surface color.
            val fill = srcAtopOverOpaque(tint, 0f, 0f, 0f)
            assertRgbClose(surface, fill)

            // White stroke renders a visibly lighter subtle rim (>= +20 per channel).
            val border = srcAtopOverOpaque(tint, 1f, 1f, 1f)
            assertTrue(border.first - fill.first >= 20, "Border R=${border.first} not lighter than fill R=${fill.first}")
            assertTrue(border.second - fill.second >= 20, "Border G=${border.second} not lighter than fill G=${fill.second}")
            assertTrue(border.third - fill.third >= 20, "Border B=${border.third} not lighter than fill B=${fill.third}")
        }
    }

    @Test
    fun translucentDarkGlassThemeFlattensToOpaqueDarkChip() {
        val spec = resolveInlineChipVisualSpec(
            bgColor = Color(1f, 1f, 1f, 0.13f),
            fgColor = Color(0xFFF5F9FD),
            windowBgColor = Color(10 / 255f, 14 / 255f, 20 / 255f, 0.10f),
            isNightTheme = false,
            explicitBorderWidthDp = 0f,
        )
        assertTrue(spec.isDarkChip)
        assertEquals(R.drawable.inline_autofill_chip_bg_dark, spec.drawableResId)
        assertEquals(InlineChipTintMode.SRC_ATOP, spec.tintMode)
        assertEquals(255, (spec.opaqueBgArgb ushr 24) and 0xFF)
        assertTrue(Color(spec.opaqueBgArgb).luminance() < 0.2f)
    }

    @Test
    fun highContrastThemesUseContrastDrawablesAndOpaqueSubtitles() {
        val light = resolveInlineChipVisualSpec(
            bgColor = Color.White,
            fgColor = Color.Black,
            windowBgColor = Color.White,
            isNightTheme = false,
            explicitBorderWidthDp = 2f,
        )
        assertFalse(light.isDarkChip)
        assertEquals(R.drawable.inline_autofill_chip_bg_contrast, light.drawableResId)
        assertEquals(InlineChipTintMode.MODULATE, light.tintMode)
        assertEquals(255, (light.subtitleColorArgb ushr 24) and 0xFF)

        val dark = resolveInlineChipVisualSpec(
            bgColor = Color.Black,
            fgColor = Color.White,
            windowBgColor = Color.Black,
            isNightTheme = true,
            explicitBorderWidthDp = 2f,
        )
        assertTrue(dark.isDarkChip)
        assertEquals(R.drawable.inline_autofill_chip_bg_contrast_dark, dark.drawableResId)
        assertEquals(InlineChipTintMode.NONE, dark.tintMode)
        assertNull(dark.tintArgb)
        assertEquals(255, (dark.subtitleColorArgb ushr 24) and 0xFF)
    }
}
