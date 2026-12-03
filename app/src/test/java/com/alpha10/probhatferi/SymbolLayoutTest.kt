package com.alpha10.probhatferi

import com.alpha10.probhatferi.data.SymbolCategory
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
    fun contextRowHasExactlyEightCategoriesWithRecentFirst() {
        assertEquals(
            listOf(
                SymbolCategory.RECENT,
                SymbolCategory.GENERAL,
                SymbolCategory.BANGLA,
                SymbolCategory.LEKHA,
                SymbolCategory.MATH,
                SymbolCategory.GREEK,
                SymbolCategory.ARROWS,
                SymbolCategory.CURRENCY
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
    fun extraSymbolGroupsContainNoEmptyItems() {
        assertEquals(6, SymbolLayout.EXTRA_SYMBOL_GROUPS.size)
        SymbolLayout.EXTRA_SYMBOL_GROUPS.forEach { group ->
            assertTrue(group.items.isNotEmpty())
            group.items.forEach { item ->
                assertTrue(item.label.isNotEmpty())
                assertTrue(item.output.isNotEmpty())
            }
        }
    }
}
