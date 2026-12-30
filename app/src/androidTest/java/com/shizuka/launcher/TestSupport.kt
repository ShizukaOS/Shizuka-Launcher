package com.shizuka.launcher

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.ImageBitmap
import com.shizuka.launcher.data.AppInfo
import com.shizuka.launcher.ui.theme.LocalRetroPalette
import com.shizuka.launcher.ui.theme.RetroPalettes

internal fun testApp(
    label: String,
    packageName: String,
    activityName: String = "MainActivity",
): AppInfo = AppInfo(
    label = label,
    packageName = packageName,
    activityName = if ('.' in activityName) activityName else "$packageName.$activityName",
    icon = ImageBitmap(32, 32),
)

@Composable
internal fun TestTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalRetroPalette provides RetroPalettes.Graphite,
        content = content,
    )
}

/**
 * Snapshots the real launcher SharedPreferences before an instrumented test and restores
 * them afterwards so the device keeps the user's settings.
 */
internal class SettingsPrefsSnapshot(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private var original: String? = null

    fun save() {
        original = prefs.getString(KEY_SETTINGS, null)
        prefs.edit().remove(KEY_SETTINGS).commit()
    }

    fun restore() {
        val editor = prefs.edit()
        val value = original
        if (value == null) {
            editor.remove(KEY_SETTINGS)
        } else {
            editor.putString(KEY_SETTINGS, value)
        }
        editor.commit()
    }

    private companion object {
        const val PREFS_NAME = "shizuka_settings"
        const val KEY_SETTINGS = "settings_json_v1"
    }
}
