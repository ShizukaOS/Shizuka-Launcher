package com.shizuka.launcher.system

import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

data class ShadeNotification(
    val key: String,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val text: String,
    val postedAt: Long,
    val isOngoing: Boolean,
    val icon: ImageBitmap? = null,
    /** Titles of the notification actions, in the same order as the service actions. */
    val actions: List<String> = emptyList(),
    val hasContentIntent: Boolean = false,
)

/**
 * In-process bridge between [RetroShadeService] (NotificationListenerService) and the
 * Compose Quick Panel. The service is the only writer of the notification list.
 */
object ShadeRepository {

    private val _notifications = MutableStateFlow<List<ShadeNotification>>(emptyList())
    val notifications: StateFlow<List<ShadeNotification>> = _notifications.asStateFlow()

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private val _dismissRequests = MutableSharedFlow<String>(extraBufferCapacity = 64)
    val dismissRequests: SharedFlow<String> = _dismissRequests.asSharedFlow()

    private val _openRequests = MutableSharedFlow<String>(extraBufferCapacity = 64)
    val openRequests: SharedFlow<String> = _openRequests.asSharedFlow()

    private val _actionRequests = MutableSharedFlow<Pair<String, Int>>(extraBufferCapacity = 64)
    val actionRequests: SharedFlow<Pair<String, Int>> = _actionRequests.asSharedFlow()

    fun setConnected(connected: Boolean) {
        _connected.value = connected
    }

    fun update(notifications: List<ShadeNotification>) {
        _notifications.value = notifications
    }

    fun requestDismiss(key: String) {
        _dismissRequests.tryEmit(key)
    }

    fun requestDismissAll() {
        _notifications.value.forEach { _dismissRequests.tryEmit(it.key) }
    }

    /** Opens the notification's content intent (the service resolves it by key). */
    fun requestOpen(key: String) {
        _openRequests.tryEmit(key)
    }

    /** Fires the notification action at [actionIndex] (the service resolves it by key). */
    fun requestAction(key: String, actionIndex: Int) {
        _actionRequests.tryEmit(key to actionIndex)
    }

    fun clear() {
        _notifications.value = emptyList()
    }
}
