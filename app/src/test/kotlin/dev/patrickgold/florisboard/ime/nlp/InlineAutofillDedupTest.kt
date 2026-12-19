package dev.patrickgold.florisboard.ime.nlp

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private data class Row(
    val id: Int,
    val type: String = "suggestion",
    val hints: Int = 1,
    val platform: Boolean = false,
    val providerStyled: Boolean = false,
    val pinned: Boolean = false,
)

private fun filter(rows: List<Row>, sdkInt: Int) = dropRedundantCredentialTwins(
    rows,
    sdkInt = sdkInt,
    keyOf = { InlineSuggestionKey(it.type, it.hints) },
    isPlatformSourced = { it.platform },
    isProviderStyled = { it.providerStyled },
    isPinned = { it.pinned },
)

class InlineAutofillDedupTest {
    private val android11To14 = 30..34
    private val android15 = 35
    private val android16 = 36
    private val android17 = 37

    @Test
    fun `android 11 to 14 keep every suggestion`() {
        // Only the user's autofill service answers on these versions, so nothing is a twin.
        val input = listOf(
            Row(1, platform = true),
            Row(2),
            Row(3, providerStyled = true),
        )
        for (sdkInt in android11To14) {
            assertEquals(input, filter(input, sdkInt), "sdkInt=$sdkInt")
        }
    }

    @Test
    fun `android 15 drops the platform twin of a direct suggestion`() {
        val input = listOf(
            Row(1, platform = true),
            Row(2),
        )
        assertEquals(listOf(input[1]), filter(input, android15))
    }

    @Test
    fun `android 15 keeps a provider styled autofill suggestion`() {
        // Ignoring the IME's style is not a twin marker before the Android 17 credman integration.
        val input = listOf(
            Row(1, providerStyled = true),
            Row(2),
        )
        assertEquals(input, filter(input, android15))
        assertEquals(input, filter(input, android16))
    }

    @Test
    fun `android 16 still drops only the platform twin`() {
        val input = listOf(
            Row(1, platform = true),
            Row(2),
        )
        assertEquals(listOf(input[1]), filter(input, android16))
    }

    @Test
    fun `android 17 drops the provider styled twin of a direct suggestion`() {
        val input = listOf(
            Row(1, providerStyled = true),
            Row(2),
        )
        assertEquals(listOf(input[1]), filter(input, android17))
    }

    @Test
    fun `android 17 drops platform twins as well`() {
        val input = listOf(
            Row(1, platform = true),
            Row(2),
        )
        assertEquals(listOf(input[1]), filter(input, android17))
    }

    @Test
    fun `android 17 keeps provider styled suggestions when no direct one exists`() {
        val input = listOf(
            Row(1, providerStyled = true),
            Row(2, providerStyled = true),
        )
        assertEquals(input, filter(input, android17))
        assertEquals(input, filter(input, android15))
    }

    @Test
    fun `twins of another kind are kept`() {
        val input = listOf(
            Row(1),
            Row(2, platform = true, hints = 2),
            Row(3, providerStyled = true, type = "action"),
        )
        assertEquals(input, filter(input, android17))
        assertEquals(input, filter(input, android15))
    }

    @Test
    fun `a pinned twin is kept`() {
        val input = listOf(
            Row(1),
            Row(2, platform = true, pinned = true),
            Row(3, providerStyled = true, pinned = true),
        )
        assertEquals(input, filter(input, android17))
    }

    @Test
    fun `all direct suggestions of the same kind are kept`() {
        // Several credentials from the same provider share the field-level key.
        val input = listOf(
            Row(1),
            Row(2),
            Row(3),
        )
        assertEquals(input, filter(input, android17))
    }

    @Test
    fun `order of surviving rows is preserved`() {
        val input = listOf(
            Row(1, platform = true),
            Row(2),
            Row(3, type = "action"),
            Row(4, providerStyled = true, hints = 2),
        )
        assertEquals(listOf(input[1], input[2], input[3]), filter(input, android17))
    }

    @Test
    fun `empty and single row lists are returned unchanged`() {
        assertEquals(emptyList(), filter(emptyList(), android17))
        val single = listOf(Row(1, platform = true))
        assertEquals(single, filter(single, android17))
    }

    @Test
    fun `style bundles match on scalars and nested bundles`() {
        val ours = mapOf(
            "version" to "v1",
            "content" to mapOf(
                "title" to mapOf("color" to 0xFF112233.toInt(), "size" to 14f, "family" to "sans-serif-medium"),
                "icon" to Any(),
            ),
        )
        val afterParcelRoundTrip = mapOf(
            "version" to "v1",
            "content" to mapOf(
                "title" to mapOf("color" to 0xFF112233.toInt(), "size" to 14f, "family" to "sans-serif-medium"),
                "icon" to Any(), // parcelable values are not part of the comparison
            ),
        )
        val provider = mapOf(
            "version" to "v1",
            "content" to mapOf(
                "title" to mapOf("color" to 0xFF000000.toInt(), "size" to 14f, "family" to "sans-serif-medium"),
                "icon" to Any(),
            ),
        )
        assertTrue(styleBundlesMatch(ours, afterParcelRoundTrip))
        assertFalse(styleBundlesMatch(ours, provider))
        assertFalse(styleBundlesMatch(ours, provider + ("extra" to true)))
        assertTrue(styleBundlesMatch(emptyMap<String, Any?>(), emptyMap<String, Any?>()))
        assertFalse(styleBundlesMatch(ours, emptyMap<String, Any?>()))
    }
}