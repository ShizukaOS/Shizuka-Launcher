package com.shizuka.launcher.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Persistent launcher settings backed by SharedPreferences (synchronous first read,
 * so there is no theme flash on startup) exposed as a [StateFlow].
 */
class SettingsRepository(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<LauncherSettings> = _settings.asStateFlow()

    @Synchronized
    fun update(transform: (LauncherSettings) -> LauncherSettings) {
        val current = _settings.value
        val next = transform(current)
        if (next == current) return
        _settings.value = next
        persist(next)
    }

    fun incrementLaunch(key: String) {
        update { current ->
            val count = current.launchCounts[key] ?: 0
            current.copy(launchCounts = current.launchCounts + (key to count + 1))
        }
    }

    fun exportJson(): String = SettingsJson.encode(_settings.value)

    fun importJson(text: String): Result<Unit> = runCatching {
        val parsed = SettingsJson.decode(text)
        update { parsed }
    }

    fun reset() {
        update { LauncherSettings() }
    }

    private fun load(): LauncherSettings {
        val stored = prefs.getString(KEY_SETTINGS, null) ?: return LauncherSettings()
        return runCatching { SettingsJson.decode(stored) }.getOrElse { LauncherSettings() }
    }

    private fun persist(settings: LauncherSettings) {
        prefs.edit().putString(KEY_SETTINGS, SettingsJson.encode(settings)).apply()
    }

    private companion object {
        const val PREFS_NAME = "shizuka_settings"
        const val KEY_SETTINGS = "settings_json_v1"
    }
}
