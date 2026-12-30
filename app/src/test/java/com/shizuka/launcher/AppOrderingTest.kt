package com.shizuka.launcher

import com.shizuka.launcher.data.AppOrdering
import com.shizuka.launcher.data.SortMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class AppOrderingTest {

    private data class Item(val key: String, val label: String, val packageName: String)

    private val apps = listOf(
        Item("a/1", "Альфа", "com.example.alpha"),
        Item("b/2", "Бета", "com.example.beta"),
        Item("c/3", "Ёлка", "com.example.elka"),
    )

    private fun order(
        mode: SortMode,
        counts: Map<String, Int> = emptyMap(),
        appOrder: List<String> = emptyList(),
    ): List<String> = AppOrdering.order(
        items = apps,
        mode = mode,
        key = { it.key },
        label = { it.label },
        launchCounts = counts,
        appOrder = appOrder,
        locale = Locale.ROOT,
    ).map { it.key }

    @Test
    fun sortModesProduceExpectedOrder() {
        assertEquals(listOf("a/1", "b/2", "c/3"), order(SortMode.LABEL_ASC))
        assertEquals(listOf("c/3", "b/2", "a/1"), order(SortMode.LABEL_DESC))
        assertEquals(
            listOf("b/2", "c/3", "a/1"),
            order(SortMode.MOST_USED, counts = mapOf("b/2" to 5, "c/3" to 2)),
        )
        // Ties in MOST_USED fall back to label order; unused apps go last.
        assertEquals(
            listOf("a/1", "c/3", "b/2"),
            order(SortMode.MOST_USED, counts = mapOf("c/3" to 1, "a/1" to 1)),
        )
        // CUSTOM puts ordered keys first, unknown keys after them in label order.
        assertEquals(
            listOf("c/3", "b/2", "a/1"),
            order(SortMode.CUSTOM, appOrder = listOf("c/3", "unknown/x", "b/2")),
        )
    }

    @Test
    fun normalizeLowercasesCollapsesSpacesAndReplacesYo() {
        assertEquals("елка привет", AppOrdering.normalize("  ЁЛКА   Привет  "))
        assertEquals("", AppOrdering.normalize("   \t\n"))
        assertEquals("yandex mail", AppOrdering.normalize("Yandex\tMail"))
    }

    @Test
    fun matchesByLabelPackageAndTokens() {
        assertTrue(AppOrdering.matches("Яндекс Почта", "ru.yandex.mail", "почта"))
        assertTrue(AppOrdering.matches("Яндекс Почта", "ru.yandex.mail", "ЯНДЕКС"))
        assertTrue(AppOrdering.matches("Яндекс Почта", "ru.yandex.mail", "яндекс mail"))
        assertTrue(AppOrdering.matches("Ёлка", "com.example.elka", "елка"))
        assertTrue(AppOrdering.matches("Ёлка", "com.example.elka", "example"))
        assertTrue(AppOrdering.matches("Anything", "com.anything", "   "))
        assertFalse(AppOrdering.matches("Яндекс Почта", "ru.yandex.mail", "яндекс карты"))
        assertFalse(AppOrdering.matches("Калькулятор", "com.android.calc", "почта"))
    }

    @Test
    fun filterReturnsAllForBlankQueryAndSubsetOtherwise() {
        fun filter(query: String) = AppOrdering.filter(
            items = apps,
            query = query,
            label = { it.label },
            packageName = { it.packageName },
        )

        assertEquals(apps, filter("  "))

        assertEquals(listOf("c/3"), filter("елка").map { it.key })
        assertEquals(listOf("b/2"), filter("BETA").map { it.key })
        assertTrue(filter("нет такого").isEmpty())
    }
}
