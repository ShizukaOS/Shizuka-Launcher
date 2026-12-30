package com.shizuka.launcher.system

import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Notification listener powering the Quick Panel shade. It never posts notifications
 * itself; it mirrors the current shade into [ShadeRepository] and honours dismiss
 * requests coming from the panel.
 */
class RetroShadeService : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            ShadeRepository.dismissRequests.collect { key ->
                try {
                    cancelNotification(key)
                } catch (_: Exception) {
                    // The notification may already be gone.
                }
            }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        ShadeRepository.setConnected(true)
        refresh()
    }

    override fun onListenerDisconnected() {
        ShadeRepository.setConnected(false)
        ShadeRepository.clear()
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refresh()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refresh()
    }

    override fun onDestroy() {
        ShadeRepository.setConnected(false)
        ShadeRepository.clear()
        scope.cancel()
        super.onDestroy()
    }

    private fun refresh() {
        val active = try {
            activeNotifications?.toList().orEmpty()
        } catch (_: Exception) {
            emptyList()
        }
        val mapped = active.mapNotNull { notification ->
            try {
                toShadeNotification(notification)
            } catch (_: Exception) {
                null
            }
        }.sortedByDescending { it.postedAt }
        ShadeRepository.update(mapped)
    }

    private fun toShadeNotification(sbn: StatusBarNotification): ShadeNotification? {
        if (sbn.packageName == packageName) return null
        val notification = sbn.notification ?: return null
        val flags = notification.flags
        if (flags and Notification.FLAG_GROUP_SUMMARY != 0) return null

        val extras = notification.extras ?: return null
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val plainText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { it?.toString()?.trim() }
            ?.filter { it.isNotEmpty() }
            ?.joinToString(" ")
            .orEmpty()
        val text = bigText.ifEmpty { plainText }.ifEmpty { lines }
        if (title.isEmpty() && text.isEmpty()) return null

        val label = try {
            val info = packageManager.getApplicationInfo(sbn.packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        } catch (_: Exception) {
            sbn.packageName
        }

        return ShadeNotification(
            key = sbn.key,
            packageName = sbn.packageName,
            appLabel = label,
            title = title.ifEmpty { label },
            text = text,
            postedAt = sbn.postTime,
            isOngoing = flags and Notification.FLAG_ONGOING_EVENT != 0,
        )
    }

    companion object {
        /** True when the user granted notification-listener access to this service. */
        fun isEnabled(context: Context): Boolean = try {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.isNotificationListenerAccessGranted(
                ComponentName(context, RetroShadeService::class.java)
            )
        } catch (_: Exception) {
            false
        }
    }
}
