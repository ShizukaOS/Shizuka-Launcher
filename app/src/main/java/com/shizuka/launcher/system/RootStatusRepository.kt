package com.shizuka.launcher.system

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Root managers and privileged bridges known to the launcher. */
enum class RootManager(val packageName: String, val title: String) {
    BAKASU("com.resukisu.resukisu", "BakaSU"),
    KERNELSU("me.weishu.kernelsu", "KernelSU"),
    KSU_NEXT("com.rifsxd.ksunext", "KernelSU Next"),
    SUKISU_ULTRA("com.sukisu.ultra", "SukiSU Ultra"),
    MAGISK("com.topjohnwu.magisk", "Magisk"),
    APATCH("me.bmax.apatch", "APatch"),
    SHIZUKU("moe.shizuku.privileged.api", "Shizuku"),
}

data class RootManagerInfo(
    val manager: RootManager,
    val versionName: String?,
)

/** Matches the `uid=0(...)` prefix printed by `su -c id` only for the root user. */
internal fun isRootIdOutput(output: String): Boolean =
    Regex("(^|\\s)uid=0\\b").containsMatchIn(output)

enum class RootAccess {
    UNKNOWN,
    GRANTED,
    DENIED,
}

/** UI state for the "Система" section of Shizuka Control Panels. */
data class RootUiState(
    val managers: List<RootManagerInfo> = emptyList(),
    val rootAccess: RootAccess = RootAccess.UNKNOWN,
    val ksudVersion: String? = null,
    val busy: Boolean = false,
    val message: String? = null,
)

/**
 * Passive manager detection is free (PackageManager lookup). The active `su -c id`
 * probe is only performed when the user explicitly asks for it or runs a root action,
 * and its result is cached for the lifetime of the process.
 */
object RootStatusRepository {

    @Volatile
    private var cachedAccess: RootAccess = RootAccess.UNKNOWN

    @Volatile
    private var cachedKsudVersion: String? = null

    @Volatile
    private var ksudChecked: Boolean = false

    fun detectManagers(context: Context): List<RootManagerInfo> {
        val packageManager = context.applicationContext.packageManager
        return RootManager.entries.mapNotNull { manager ->
            try {
                @Suppress("DEPRECATION")
                val info = packageManager.getPackageInfo(manager.packageName, 0)
                RootManagerInfo(manager, info.versionName)
            } catch (_: Exception) {
                null
            }
        }
    }

    suspend fun checkRootAccess(force: Boolean = false): RootAccess {
        if (!force && cachedAccess != RootAccess.UNKNOWN) return cachedAccess
        val result = RootShell.run(RootCommand.ID)
        val granted = result.ok && isRootIdOutput(result.output)
        cachedAccess = if (granted) RootAccess.GRANTED else RootAccess.DENIED
        return cachedAccess
    }

    suspend fun readKsudVersion(force: Boolean = false): String? {
        if (!force && ksudChecked) return cachedKsudVersion
        ksudChecked = true
        val result = withContext(Dispatchers.IO) { RootShell.run(RootCommand.KSUD_VERSION) }
        cachedKsudVersion = if (result.ok) {
            result.output.lineSequence()
                .map { it.trim() }
                .firstOrNull { it.isNotEmpty() }
                ?.take(80)
        } else {
            null
        }
        return cachedKsudVersion
    }
}
