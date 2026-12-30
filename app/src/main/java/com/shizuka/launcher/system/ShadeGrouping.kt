package com.shizuka.launcher.system

import androidx.compose.ui.graphics.ImageBitmap

/** Notifications of one app, newest first, with the latest header metadata. */
data class ShadeGroup(
    val packageName: String,
    val appLabel: String,
    val icon: ImageBitmap?,
    val notifications: List<ShadeNotification>,
) {
    val latestPostedAt: Long get() = notifications.firstOrNull()?.postedAt ?: 0L
}

/** Pure grouping helper for the Quick Panel shade; groups by package, newest group first. */
object ShadeGrouping {
    fun group(notifications: List<ShadeNotification>): List<ShadeGroup> {
        val byPackage = LinkedHashMap<String, MutableList<ShadeNotification>>()
        for (notification in notifications) {
            byPackage.getOrPut(notification.packageName) { ArrayList() } += notification
        }
        return byPackage.map { (packageName, items) ->
            val sorted = items.sortedByDescending { it.postedAt }
            val latest = sorted.first()
            ShadeGroup(
                packageName = packageName,
                appLabel = latest.appLabel,
                icon = sorted.firstNotNullOfOrNull { it.icon },
                notifications = sorted,
            )
        }.sortedByDescending { it.latestPostedAt }
    }
}
