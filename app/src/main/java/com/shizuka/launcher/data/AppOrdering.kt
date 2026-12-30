package com.shizuka.launcher.data

import java.util.Locale

/**
 * Pure desktop ordering and search helpers shared by the launcher UI and JVM tests.
 *
 * Generic over the item type so tests can exercise the rules without Android
 * `ImageBitmap` instances.
 */
object AppOrdering {

    /** Applies [mode] to [items] (which are assumed to already be in label order). */
    fun <T> order(
        items: List<T>,
        mode: SortMode,
        key: (T) -> String,
        label: (T) -> String,
        launchCounts: Map<String, Int>,
        appOrder: List<String>,
        locale: Locale = Locale.getDefault(),
    ): List<T> = when (mode) {
        SortMode.LABEL_ASC -> items
        SortMode.LABEL_DESC -> items.reversed()
        SortMode.MOST_USED -> items.sortedWith(
            compareByDescending<T> { launchCounts[key(it)] ?: 0 }
                .thenBy { label(it).lowercase(locale) }
        )
        SortMode.CUSTOM -> {
            val positions = appOrder.withIndex().associate { (index, itemKey) -> itemKey to index }
            items.sortedWith(
                compareBy<T> { positions[key(it)] ?: Int.MAX_VALUE }
                    .thenBy { label(it).lowercase(locale) }
            )
        }
    }

    /** Normalises a search query: lowercase, `ё` -> `е`, whitespace collapsed. */
    fun normalize(text: String): String = buildString(text.length) {
        var pendingSpace = false
        for (raw in text.lowercase(Locale.ROOT)) {
            val char = if (raw == 'ё') 'е' else raw
            if (char.isWhitespace()) {
                if (isNotEmpty()) pendingSpace = true
            } else {
                if (pendingSpace) {
                    append(' ')
                    pendingSpace = false
                }
                append(char)
            }
        }
    }

    /**
     * True when every whitespace-separated token of [query] occurs in the label or
     * package name. An empty query matches everything.
     */
    fun matches(label: String, packageName: String, query: String): Boolean {
        val normalized = normalize(query)
        if (normalized.isEmpty()) return true
        val haystack = normalize("$label $packageName")
        return normalized.split(' ').all { token -> token.isEmpty() || haystack.contains(token) }
    }

    /** Filters [items] by [query] using [label] and [packageName]. */
    fun <T> filter(
        items: List<T>,
        query: String,
        label: (T) -> String,
        packageName: (T) -> String,
    ): List<T> {
        if (normalize(query).isEmpty()) return items
        return items.filter { matches(label(it), packageName(it), query) }
    }
}
