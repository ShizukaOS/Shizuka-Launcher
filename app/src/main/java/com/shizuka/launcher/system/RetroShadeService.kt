package com.shizuka.launcher.system

import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Notification listener powering the Quick Panel shade. It never posts notifications
 * itself; it mirrors the current shade into [ShadeRepository] and honours dismiss,
 * open and action requests coming from the panel.
 */
class RetroShadeService : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val iconCache = HashMap<String, ImageBitmap?>()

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
        scope.launch {
            ShadeRepository.openRequests.collect { key ->
                try {
                    findActive(key)?.notification?.contentIntent?.send()
                } catch (_: Exception) {
                    // The notification may have been dismissed meanwhile.
                }
            }
        }
        scope.launch {
            ShadeRepository.actionRequests.collect { (key, actionIndex) ->
                try {
                    val action = findActive(key)?.notification?.actions?.getOrNull(actionIndex)
                    action?.actionIntent?.send()
                } catch (_: Exception) {
                    // Action intent is no longer valid.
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
        iconCache.clear()
        scope.cancel()
        super.onDestroy()
    }

    private fun findActive(key: String): StatusBarNotification? = try {
        activeNotifications?.firstOrNull { it.key == key }
    } catch (_: Exception) {
        null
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

        val actions = notification.actions
            ?.take(MAX_ACTIONS)
            ?.map { action ->
                action.title?.toString()?.trim()?.takeIf { it.isNotEmpty() } ?: "ДЕЙСТВИЕ"
            }
            .orEmpty()

        return ShadeNotification(
            key = sbn.key,
            packageName = sbn.packageName,
            appLabel = label,
            title = title.ifEmpty { label },
            text = text,
            postedAt = sbn.postTime,
            isOngoing = flags and Notification.FLAG_ONGOING_EVENT != 0,
            icon = loadIcon(sbn.packageName),
            actions = actions,
            hasContentIntent = notification.contentIntent != null,
        )
    }

    private fun loadIcon(packageName: String): ImageBitmap? {
        if (iconCache.containsKey(packageName)) return iconCache[packageName]
        val loaded = try {
            val drawable = packageManager.getApplicationIcon(packageName)
            val bitmap = Bitmap.createBitmap(ICON_SIZE, ICON_SIZE, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, ICON_SIZE, ICON_SIZE)
            drawable.draw(canvas)
            bitmap.asImageBitmap()
        } catch (_: Exception) {
            null
        }
        iconCache[packageName] = loaded
        return loaded
    }

    companion object {
        private const val ICON_SIZE = 32
        private const val MAX_ACTIONS = 3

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
