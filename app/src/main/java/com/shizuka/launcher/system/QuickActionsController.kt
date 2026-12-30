package com.shizuka.launcher.system

import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.net.wifi.WifiManager
import android.provider.Settings

enum class QuickAction(val title: String) {
    WIFI("WI-FI"),
    DATA("ДАННЫЕ"),
    AIRPLANE("САМОЛЁТ"),
    BLUETOOTH("BLUETOOTH"),
}

data class QuickState(
    val wifiEnabled: Boolean? = null,
    val dataEnabled: Boolean? = null,
    val airplaneMode: Boolean? = null,
    val bluetoothEnabled: Boolean? = null,
)

sealed interface QuickResult {
    data class Success(val message: String) : QuickResult
    data class Failure(val message: String) : QuickResult
    data object OpenedSettings : QuickResult
}

/**
 * Quick Settings actions. Without root (or with root commands disabled in settings)
 * Wi-Fi / airplane / Bluetooth open the matching system settings screen; mobile data
 * requires root because there is no public third-party toggle API.
 */
class QuickActionsController(context: Context) {

    private val appContext: Context = context.applicationContext

    fun readState(): QuickState {
        val wifi = try {
            (appContext.getSystemService(Context.WIFI_SERVICE) as WifiManager).isWifiEnabled
        } catch (_: Exception) {
            null
        }
        val airplane = try {
            Settings.Global.getInt(appContext.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0
        } catch (_: Exception) {
            null
        }
        val mobileData = try {
            val value = Settings.Global.getInt(appContext.contentResolver, "mobile_data", -1)
            if (value == -1) null else value != 0
        } catch (_: Exception) {
            null
        }
        val bluetooth = try {
            @Suppress("DEPRECATION")
            BluetoothAdapter.getDefaultAdapter()?.isEnabled
        } catch (_: Exception) {
            null
        }
        return QuickState(
            wifiEnabled = wifi,
            dataEnabled = mobileData,
            airplaneMode = airplane,
            bluetoothEnabled = bluetooth,
        )
    }

    suspend fun toggle(action: QuickAction, rootCommandsEnabled: Boolean): QuickResult {
        if (!rootCommandsEnabled) {
            return when (action) {
                QuickAction.DATA -> QuickResult.Failure("ДАННЫЕ: нужен root (Система → root-команды)")
                QuickAction.WIFI -> openSettings(Settings.ACTION_WIFI_SETTINGS)
                QuickAction.AIRPLANE -> openSettings(Settings.ACTION_AIRPLANE_MODE_SETTINGS)
                QuickAction.BLUETOOTH -> openSettings(Settings.ACTION_BLUETOOTH_SETTINGS)
            }
        }

        val state = readState()
        val command = when (action) {
            QuickAction.WIFI ->
                if (state.wifiEnabled == true) RootCommand.WIFI_DISABLE else RootCommand.WIFI_ENABLE
            QuickAction.DATA ->
                if (state.dataEnabled == true) RootCommand.DATA_DISABLE else RootCommand.DATA_ENABLE
            QuickAction.AIRPLANE ->
                if (state.airplaneMode == true) RootCommand.AIRPLANE_DISABLE else RootCommand.AIRPLANE_ENABLE
            QuickAction.BLUETOOTH ->
                if (state.bluetoothEnabled == true) RootCommand.BLUETOOTH_DISABLE else RootCommand.BLUETOOTH_ENABLE
        }
        val result = RootShell.run(command)
        val target = when (action) {
            QuickAction.WIFI -> if (command == RootCommand.WIFI_DISABLE) "выкл" else "вкл"
            QuickAction.DATA -> if (command == RootCommand.DATA_DISABLE) "выкл" else "вкл"
            QuickAction.AIRPLANE -> if (command == RootCommand.AIRPLANE_DISABLE) "выкл" else "вкл"
            QuickAction.BLUETOOTH -> if (command == RootCommand.BLUETOOTH_DISABLE) "выкл" else "вкл"
        }
        return if (result.ok) {
            QuickResult.Success("${action.title}: $target")
        } else {
            QuickResult.Failure(
                "${action.title}: ${result.output.ifBlank { "ошибка su (код ${result.exitCode})" }}"
            )
        }
    }

    private fun openSettings(action: String): QuickResult = try {
        appContext.startActivity(
            Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        QuickResult.OpenedSettings
    } catch (_: Exception) {
        QuickResult.Failure("Не удалось открыть системные настройки")
    }
}
