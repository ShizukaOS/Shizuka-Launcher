package com.shizuka.launcher

import com.shizuka.launcher.system.ShadeGrouping
import com.shizuka.launcher.system.ShadeNotification
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShadeGroupingTest {

    private fun notification(
        key: String,
        pkg: String,
        label: String,
        title: String,
        postedAt: Long,
    ) = ShadeNotification(
        key = key,
        packageName = pkg,
        appLabel = label,
        title = title,
        text = "text-$key",
        postedAt = postedAt,
        isOngoing = false,
    )

    @Test
    fun groupsByPackageNewestGroupAndNotificationFirst() {
        val input = listOf(
            notification("a-old", "com.a", "App A", "Old", 100L),
            notification("b-new", "com.b", "App B", "B latest", 200L),
            notification("a-new", "com.a", "App A2", "A latest", 300L),
            notification("b-old", "com.b", "App B", "B old", 50L),
            notification("c-only", "com.c", "App C", "C", 150L),
        )

        val groups = ShadeGrouping.group(input)
        assertEquals(listOf("com.a", "com.b", "com.c"), groups.map { it.packageName })
        assertEquals(300L, groups[0].latestPostedAt)
        assertEquals("App A2", groups[0].appLabel)
        assertEquals(listOf("a-new", "a-old"), groups[0].notifications.map { it.key })
        assertEquals(listOf("b-new", "b-old"), groups[1].notifications.map { it.key })
        assertEquals(1, groups[2].notifications.size)
        assertTrue(groups.all { it.icon == null })
    }

    @Test
    fun emptyInputProducesNoGroups() {
        assertTrue(ShadeGrouping.group(emptyList()).isEmpty())
    }
}
