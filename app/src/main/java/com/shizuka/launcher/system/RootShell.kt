package com.shizuka.launcher.system

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * The complete allowlist of privileged shell commands the launcher may ever run.
 *
 * There is deliberately no public API accepting an arbitrary command string: the UI can
 * only pick one of these constants, and every command is executed through `su -c`.
 */
enum class RootCommand(val shell: String) {
    ID("id"),
    WIFI_ENABLE("svc wifi enable"),
    WIFI_DISABLE("svc wifi disable"),
    DATA_ENABLE("svc data enable"),
    DATA_DISABLE("svc data disable"),
    BLUETOOTH_ENABLE("svc bluetooth enable"),
    BLUETOOTH_DISABLE("svc bluetooth disable"),
    AIRPLANE_ENABLE(
        "settings put global airplane_mode_on 1; " +
            "am broadcast -a android.intent.action.AIRPLANE_MODE --ez state true"
    ),
    AIRPLANE_DISABLE(
        "settings put global airplane_mode_on 0; " +
            "am broadcast -a android.intent.action.AIRPLANE_MODE --ez state false"
    ),
    KSUD_VERSION("/data/adb/ksud -V"),
    SCREEN_OFF("input keyevent 26"),
    REBOOT("svc power reboot"),
    REBOOT_RECOVERY("reboot recovery"),
    REBOOT_BOOTLOADER("reboot bootloader"),
}

data class ShellResult(
    val exitCode: Int,
    val output: String,
) {
    val ok: Boolean get() = exitCode == 0
}

object RootShell {

    private const val DEFAULT_TIMEOUT_SECONDS = 5L

    /**
     * KernelSU/BakaSU intercepts execve on the absolute su path even when the file is
     * hidden from the app's mount namespace, while plain "su" can fail PATH lookup.
     */
    private val SU_BINARIES = listOf("/system/bin/su", "su")

    suspend fun run(
        command: RootCommand,
        timeoutSeconds: Long = DEFAULT_TIMEOUT_SECONDS,
    ): ShellResult = withContext(Dispatchers.IO) {
        var process: Process? = null
        var lastError: Exception? = null
        for (binary in SU_BINARIES) {
            try {
                process = ProcessBuilder(binary, "-c", command.shell)
                    .redirectErrorStream(true)
                    .start()
                break
            } catch (error: Exception) {
                lastError = error
            }
        }
        val suProcess = process
            ?: return@withContext ShellResult(-1, lastError?.message ?: "su недоступен")

        try {
            val finished = suProcess.waitFor(timeoutSeconds, TimeUnit.SECONDS)
            if (!finished) {
                suProcess.destroyForcibly()
                ShellResult(-2, "Таймаут команды (${timeoutSeconds} с)")
            } else {
                val text = try {
                    suProcess.inputStream.bufferedReader().use { it.readText() }.trim()
                } catch (_: Exception) {
                    ""
                }
                ShellResult(suProcess.exitValue(), text)
            }
        } catch (_: InterruptedException) {
            suProcess.destroyForcibly()
            Thread.currentThread().interrupt()
            ShellResult(-1, "Команда прервана")
        } finally {
            if (suProcess.isAlive) suProcess.destroyForcibly()
        }
    }
}
