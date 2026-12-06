package com.alpha10.probhatferi

import com.alpha10.probhatferi.data.SymbolCategory
import com.alpha10.probhatferi.layout.EmojiCatalog
import com.alpha10.probhatferi.layout.SymbolLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SymbolLayoutTest {

    @Test
    fun approvedSymbolGridHas10_9_7Dimensions() {
        assertEquals(listOf(10, 9, 7), SymbolLayout.NORMAL_ROWS.map { it.size })
        assertEquals(listOf(10, 9, 7), SymbolLayout.SHIFT_ROWS.map { it.size })
    }

    @Test
    fun approvedNormalAndShiftRowsMatchSpecification() {
        assertEquals(
            listOf("@", "#", "৳", "$", "%", "&", "*", "-", "+", "="),
            SymbolLayout.NORMAL_ROWS[0]
        )
        assertEquals(
            listOf("~", "№", "₹", "€", "‰", "§", "×", "_", "±", "≠"),
            SymbolLayout.SHIFT_ROWS[0]
        )
        assertEquals(
            listOf("|", "≤", "≥", "`", "^", "√", "°"),
            SymbolLayout.SHIFT_ROWS[2]
        )
    }

    @Test
    fun contextRowHasAllElevenJsonCategoriesWithRecentFirst() {
        assertEquals(
            listOf(
                SymbolCategory.RECENT,
                SymbolCategory.GENERAL,
                SymbolCategory.BANGLA,
                SymbolCategory.LEKHA,
                SymbolCategory.MATH,
                SymbolCategory.GREEK,
                SymbolCategory.ARROWS,
                SymbolCategory.CURRENCY,
                SymbolCategory.SUPERSCRIPT_SUBSCRIPT,
                SymbolCategory.SHAPES,
                SymbolCategory.TECHNICAL
            ),
            SymbolLayout.CATEGORY_ORDER
        )
    }

    @Test
    fun developerComboFilterRemovesCombosWhenDisabled() {
        val withCombos = SymbolLayout.longPressOptionsFor(
            symbol = "=",
            oppositeLayerSymbol = "≠",
            includeDevCombos = true,
            includePairs = true,
            isShiftLayer = false
        )
        val withoutCombos = SymbolLayout.longPressOptionsFor(
            symbol = "=",
            oppositeLayerSymbol = "≠",
            includeDevCombos = false,
            includePairs = true,
            isShiftLayer = false
        )
        assertTrue(withCombos.any { it.label == "===" })
        assertEquals(listOf("≠"), withoutCombos.map { it.label })
    }

    @Test
    fun dashAndColonVariantsAreAvailableRegardlessOfDevComboSetting() {
        val dashOptions = SymbolLayout.longPressOptionsFor(
            symbol = "-",
            oppositeLayerSymbol = "_",
            includeDevCombos = false,
            includePairs = false,
            isShiftLayer = false
        ).map { it.label }
        assertTrue(dashOptions.contains("—"))
        assertTrue(dashOptions.contains("–"))

        val colonOptions = SymbolLayout.longPressOptionsFor(
            symbol = ":",
            oppositeLayerSymbol = "…",
            includeDevCombos = false,
            includePairs = false,
            isShiftLayer = false
        ).map { it.label }
        assertTrue(colonOptions.contains(":-"))
    }

    @Test
    fun extraSymbolGroupsContainNoEmptyItems() {
        assertTrue(SymbolLayout.EXTRA_SYMBOL_GROUPS.isNotEmpty())
        SymbolLayout.EXTRA_SYMBOL_GROUPS.forEach { group ->
            assertTrue(group.items.isNotEmpty())
            group.items.forEach { item ->
                assertTrue(item.label.isNotEmpty())
                assertTrue(item.output.isNotEmpty())
            }
        }
    }

    @Test
    fun jsonParsersExtractExactSymbolsAndEmojiVariants() {
        val sampleSymbolsJson = """{"General":["@","#","\"","\\"],"Math":["∑","∫"]}"""
        assertEquals(
            listOf("@", "#", "\"", "\\"),
            SymbolLayout.parseCategoryFromJson(sampleSymbolsJson, "General").map { it.output }
        )
        assertEquals(listOf("∑", "∫"), SymbolLayout.parseCategoryFromJson(sampleSymbolsJson, "Math").map { it.output })

        val sampleEmojiJson = """{"unicode":"18.0","groups":[{"name":"People & Body","emojis":[["👋","waving hand",0.6,["👋🏻","👋🏼"]]]}]}"""
        val parsed = EmojiCatalog.parseGroupFromJson(sampleEmojiJson, "People & Body") { true }
        assertEquals(1, parsed.size)
        assertEquals("👋", parsed[0].base)
        assertEquals(listOf("👋🏻", "👋🏼"), parsed[0].variants)
    }
}
