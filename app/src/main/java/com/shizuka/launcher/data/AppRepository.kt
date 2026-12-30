package com.shizuka.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import com.shizuka.launcher.ui.theme.RetroPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale
import kotlin.coroutines.coroutineContext

/** A single launchable activity returned by PackageManager. */
data class AppInfo(
    val label: String,
    val packageName: String,
    val activityName: String,
    val icon: ImageBitmap,
) {
    val componentName: ComponentName
        get() = ComponentName(packageName, activityName)

    val key: String
        get() = "$packageName/$activityName"
}

/** Explicit loading states so the desktop never silently shows an empty grid. */
sealed interface LauncherState {
    data object Loading : LauncherState
    data object Empty : LauncherState
    data class Error(val message: String) : LauncherState
    data class Ready(
        val apps: List<AppInfo>,
        val refining: Boolean = false,
    ) : LauncherState
}

/**
 * Loads every application that exposes a MAIN/LAUNCHER activity and renders its icon
 * through [RetroIconGenerator] (hand-drawn glyph -> procedural fallback -> monogram).
 *
 * QUERY_ALL_PACKAGES in the manifest makes the full list visible on Android 11+.
 * The launcher itself is filtered out so it never appears on its own desktop.
 * Every icon is resolved in isolation: one broken Drawable can never drop the list.
 */
class AppRepository(context: Context) {

    private val appContext: Context = context.applicationContext
    private val packageManager: PackageManager = appContext.packageManager
    private val generator = RetroIconGenerator()

    /** Byte-sized LRU: 4 MB is ~1000 icons of 32x32 ARGB_8888. */
    private val iconCache = object : LruCache<String, ImageBitmap>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
    }

    private val collator = Collator.getInstance(Locale.getDefault())

    suspend fun loadLaunchableApps(
        settings: LauncherSettings,
        palette: RetroPalette,
    ): List<AppInfo> = withContext(Dispatchers.IO) {
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolvedActivities = queryLauncherActivities(launcherIntent)
        val appsByComponent = LinkedHashMap<String, AppInfo>(resolvedActivities.size)

        for (resolveInfo in resolvedActivities) {
            coroutineContext.ensureActive()
            val activityInfo = resolveInfo.activityInfo ?: continue
            // The launcher registers MAIN/LAUNCHER too; never list it as a desktop app.
            if (activityInfo.packageName == appContext.packageName) continue

            val key = "${activityInfo.packageName}/${activityInfo.name}"
            if (appsByComponent.containsKey(key)) continue

            val label = try {
                resolveInfo.loadLabel(packageManager)
                    ?.toString()
                    ?.trim()
                    .takeUnless { it.isNullOrEmpty() }
                    ?: activityInfo.packageName
            } catch (_: Exception) {
                activityInfo.packageName
            }

            val icon = loadIcon(
                resolveInfo = resolveInfo,
                key = key,
                label = label,
                packageName = activityInfo.packageName,
                lastUpdateTime = packageUpdateTime(activityInfo.packageName),
                style = settings.iconStyle,
                tones = palette.iconTones,
            )

            appsByComponent[key] = AppInfo(
                label = label,
                packageName = activityInfo.packageName,
                activityName = activityInfo.name,
                icon = icon,
            )
        }

        // Locale-aware ordering: Cyrillic labels sort properly on Russian devices.
        appsByComponent.values.sortedWith { first, second ->
            collator.compare(first.label, second.label)
        }
    }

    private fun loadIcon(
        resolveInfo: ResolveInfo,
        key: String,
        label: String,
        packageName: String,
        lastUpdateTime: Long,
        style: IconStyle,
        tones: IconToneColors,
    ): ImageBitmap {
        val glyph = RetroGlyphLibrary.matchRetroGlyph(packageName, label)
        val cacheKey = buildString {
            append("v").append(RetroIconGenerator.VERSION)
            append(':').append(RetroGlyphLibrary.VERSION)
            append(':').append(style.name)
            append(':').append(tones.cacheKey)
            append(':').append(glyph?.name ?: "proc")
            append(':').append(key)
            append('@').append(lastUpdateTime)
            append('#').append(label.hashCode())
        }
        iconCache.get(cacheKey)?.let { return it }

        val icon = try {
            generator.generate(
                packageName = packageName,
                label = label,
                style = style,
                tones = tones,
            ) {
                resolveInfo.loadIcon(packageManager)
            }
        } catch (_: Exception) {
            generator.monogramBitmap(packageName, label, tones)
        }
        iconCache.put(cacheKey, icon)
        return icon
    }

    /** Used only as part of the icon cache key, so 0 is a safe fallback. */
    private fun packageUpdateTime(packageName: String): Long = try {
        @Suppress("DEPRECATION")
        packageManager.getPackageInfo(packageName, 0).lastUpdateTime
    } catch (_: Exception) {
        0L
    }

    @Suppress("DEPRECATION")
    private fun queryLauncherActivities(launcherIntent: Intent): List<ResolveInfo> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(
                launcherIntent,
                PackageManager.ResolveInfoFlags.of(0L),
            )
        } else {
            packageManager.queryIntentActivities(launcherIntent, 0)
        }

    private companion object {
        const val MAX_CACHE_BYTES = 4 * 1024 * 1024
    }
}
