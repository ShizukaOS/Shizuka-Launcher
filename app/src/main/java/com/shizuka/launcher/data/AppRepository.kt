package com.shizuka.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.shizuka.launcher.ui.theme.RetroPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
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
 *
 * Performance:
 *  - process-wide singleton with an in-memory snapshot so activity recreation
 *    (returning from another app) shows the desktop immediately;
 *  - label/component metadata is snapshotted on disk so a cold process can paint the
 *    desktop from cached icons before the full PackageManager refresh finishes;
 *  - hand-drawn glyph icons bypass the disk cache (they are cheap to re-render) while
 *    procedural icons are persisted as raw 32x32 ARGB tiles in the cache directory.
 */
class AppRepository private constructor(context: Context) {

    private val appContext: Context = context.applicationContext
    private val packageManager: PackageManager = appContext.packageManager
    private val generator = RetroIconGenerator()

    /** Byte-sized LRU: 4 MB is ~1000 icons of 32x32 ARGB_8888. */
    private val iconCache = object : LruCache<String, ImageBitmap>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
    }

    private val iconDiskDir = File(appContext.cacheDir, DISK_CACHE_DIR)
    private val entriesFile = File(appContext.cacheDir, ENTRIES_CACHE_FILE)

    private val collator = Collator.getInstance(Locale.getDefault())

    /**
     * Last successfully loaded app list for the active style/palette, kept for the
     * lifetime of the process so an activity recreation (returning from another app)
     * can show the desktop immediately instead of flashing the loading panel.
     */
    @Volatile
    private var cachedSnapshot: CachedSnapshot? = null

    private data class CachedSnapshot(
        val style: IconStyle,
        val paletteId: PaletteId,
        val apps: List<AppInfo>,
    )

    private data class AppEntry(
        val packageName: String,
        val activityName: String,
        val label: String,
        val lastUpdateTime: Long,
    ) {
        val key: String get() = "$packageName/$activityName"
    }

    /** Returns the in-memory desktop snapshot for [style]/[paletteId], if still valid. */
    fun cachedApps(style: IconStyle, paletteId: PaletteId): List<AppInfo>? {
        val snapshot = cachedSnapshot ?: return null
        return if (snapshot.style == style && snapshot.paletteId == paletteId) snapshot.apps else null
    }

    /**
     * Fast path for a fresh process: rebuilds the desktop from the on-disk metadata
     * snapshot and cached icons. Returns null on the very first launch or when the
     * snapshot is unreadable; the caller then falls back to the loading panel while
     * [loadLaunchableApps] scans PackageManager.
     */
    suspend fun loadCachedApps(
        settings: LauncherSettings,
        palette: RetroPalette,
    ): List<AppInfo>? = withContext(Dispatchers.IO) {
        cachedApps(settings.iconStyle, palette.id)?.let { return@withContext it }
        val entries = readEntries() ?: return@withContext null
        if (entries.isEmpty()) return@withContext null
        val apps = entries.map { entry ->
            AppInfo(
                label = entry.label,
                packageName = entry.packageName,
                activityName = entry.activityName,
                icon = cachedEntryIcon(entry, settings.iconStyle, palette.iconTones),
            )
        }
        cachedSnapshot = CachedSnapshot(settings.iconStyle, palette.id, apps)
        apps
    }

    suspend fun loadLaunchableApps(
        settings: LauncherSettings,
        palette: RetroPalette,
    ): List<AppInfo> = withContext(Dispatchers.IO) {
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolvedActivities = queryLauncherActivities(launcherIntent)
        val updateTimes = packageUpdateTimes()
        val appsByComponent = LinkedHashMap<String, AppInfo>(resolvedActivities.size)
        val entries = ArrayList<AppEntry>(resolvedActivities.size)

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
            val updateTime = updateTimes[activityInfo.packageName] ?: 0L

            val icon = loadIcon(
                resolveInfo = resolveInfo,
                key = key,
                label = label,
                packageName = activityInfo.packageName,
                lastUpdateTime = updateTime,
                style = settings.iconStyle,
                tones = palette.iconTones,
            )

            appsByComponent[key] = AppInfo(
                label = label,
                packageName = activityInfo.packageName,
                activityName = activityInfo.name,
                icon = icon,
            )
            entries += AppEntry(
                packageName = activityInfo.packageName,
                activityName = activityInfo.name,
                label = label,
                lastUpdateTime = updateTime,
            )
        }

        // Locale-aware ordering: Cyrillic labels sort properly on Russian devices.
        val sorted = appsByComponent.values.sortedWith { first, second ->
            collator.compare(first.label, second.label)
        }
        val sortedEntries = entries.sortedWith { first, second ->
            collator.compare(first.label, second.label)
        }
        writeEntries(sortedEntries)
        cachedSnapshot = CachedSnapshot(settings.iconStyle, palette.id, sorted)
        sorted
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
        if (style == IconStyle.GLYPH || (style == IconStyle.AUTO && glyph != null)) {
            // Hand-drawn glyphs render in a few milliseconds and are cached inside the
            // generator, so they never need disk I/O.
            return glyphIcon(packageName, label, style, tones)
        }

        val cacheKey = iconCacheKey(key, packageName, label, lastUpdateTime, glyph, style, tones)
        iconCache.get(cacheKey)?.let { return it }
        readDiskIcon(cacheKey)?.let { cached ->
            iconCache.put(cacheKey, cached)
            return cached
        }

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
        writeDiskIcon(cacheKey, icon)
        return icon
    }

    private fun glyphIcon(
        packageName: String,
        label: String,
        style: IconStyle,
        tones: IconToneColors,
    ): ImageBitmap = try {
        generator.fastIcon(packageName, label, style, tones)
            ?: generator.monogramBitmap(packageName, label, tones)
    } catch (_: Exception) {
        generator.monogramBitmap(packageName, label, tones)
    }

    private fun cachedEntryIcon(
        entry: AppEntry,
        style: IconStyle,
        tones: IconToneColors,
    ): ImageBitmap {
        val glyph = RetroGlyphLibrary.matchRetroGlyph(entry.packageName, entry.label)
        if (style == IconStyle.GLYPH || (style == IconStyle.AUTO && glyph != null)) {
            return glyphIcon(entry.packageName, entry.label, style, tones)
        }
        val cacheKey = iconCacheKey(
            key = entry.key,
            packageName = entry.packageName,
            label = entry.label,
            lastUpdateTime = entry.lastUpdateTime,
            glyph = glyph,
            style = style,
            tones = tones,
        )
        iconCache.get(cacheKey)?.let { return it }
        readDiskIcon(cacheKey)?.let { cached ->
            iconCache.put(cacheKey, cached)
            return cached
        }
        // Placeholder while the full refresh resolves the real Drawable.
        return glyphIcon(entry.packageName, entry.label, style, tones)
    }

    private fun iconCacheKey(
        key: String,
        packageName: String,
        label: String,
        lastUpdateTime: Long,
        glyph: RetroGlyph?,
        style: IconStyle,
        tones: IconToneColors,
    ): String = buildString {
        append("v").append(RetroIconGenerator.VERSION)
        append(':').append(RetroGlyphLibrary.VERSION)
        append(':').append(style.name)
        append(':').append(tones.cacheKey)
        append(':').append(glyph?.name ?: "proc")
        append(':').append(key)
        append('@').append(lastUpdateTime)
        append('#').append(label.hashCode())
    }

    /** Reads a previously generated 32x32 icon from the app's cache directory. */
    private fun readDiskIcon(cacheKey: String): ImageBitmap? = try {
        val file = File(iconDiskDir, diskFileName(cacheKey))
        if (!file.isFile || file.length() != ICON_BYTES.toLong()) {
            null
        } else {
            val bytes = file.readBytes()
            val pixels = IntArray(ICON_SIZE * ICON_SIZE)
            ByteBuffer.wrap(bytes).asIntBuffer().get(pixels)
            val bitmap = Bitmap.createBitmap(ICON_SIZE, ICON_SIZE, Bitmap.Config.ARGB_8888)
            bitmap.setPixels(pixels, 0, ICON_SIZE, 0, 0, ICON_SIZE, ICON_SIZE)
            bitmap.asImageBitmap()
        }
    } catch (_: Exception) {
        null
    }

    /** Persists a generated icon so cold starts after process death skip rendering. */
    private fun writeDiskIcon(cacheKey: String, icon: ImageBitmap) {
        try {
            iconDiskDir.mkdirs()
            val pixels = IntArray(ICON_SIZE * ICON_SIZE)
            icon.asAndroidBitmap().getPixels(pixels, 0, ICON_SIZE, 0, 0, ICON_SIZE, ICON_SIZE)
            val buffer = ByteBuffer.allocate(ICON_BYTES)
            buffer.asIntBuffer().put(pixels)
            val target = File(iconDiskDir, diskFileName(cacheKey))
            val temp = File(iconDiskDir, "${target.name}.tmp")
            temp.writeBytes(buffer.array())
            if (!temp.renameTo(target)) {
                target.writeBytes(buffer.array())
                temp.delete()
            }
        } catch (_: Exception) {
            // Cache write failures are harmless; the in-memory icon is already returned.
        }
    }

    private fun diskFileName(cacheKey: String): String {
        var hash = 0xcbf29ce484222325uL
        for (char in cacheKey) {
            hash = (hash xor char.code.toULong()) * 0x100000001b3uL
        }
        return hash.toString(16) + ".ico"
    }

    // ---------------------------------------------------------------------------------
    // On-disk app metadata snapshot (avoids a 600 ms label scan on cold start)
    // ---------------------------------------------------------------------------------

    private fun readEntries(): List<AppEntry>? = try {
        if (!entriesFile.isFile) {
            null
        } else {
            DataInputStream(BufferedInputStream(FileInputStream(entriesFile))).use { input ->
                val version = input.readInt()
                val count = input.readInt()
                if (version != ENTRIES_VERSION || count !in 1..MAX_ENTRIES) {
                    null
                } else {
                    val entries = ArrayList<AppEntry>(count)
                    for (index in 0 until count) {
                        val packageName = input.readUTF()
                        val activityName = input.readUTF()
                        val label = input.readUTF()
                        val lastUpdateTime = input.readLong()
                        entries += AppEntry(packageName, activityName, label, lastUpdateTime)
                    }
                    entries
                }
            }
        }
    } catch (_: Exception) {
        null
    }

    private fun writeEntries(entries: List<AppEntry>) {
        if (entries.isEmpty()) return
        try {
            val temp = File(appContext.cacheDir, "$ENTRIES_CACHE_FILE.tmp")
            DataOutputStream(BufferedOutputStream(FileOutputStream(temp))).use { output ->
                output.writeInt(ENTRIES_VERSION)
                output.writeInt(entries.size)
                for (entry in entries) {
                    output.writeUTF(entry.packageName)
                    output.writeUTF(entry.activityName)
                    output.writeUTF(entry.label)
                    output.writeLong(entry.lastUpdateTime)
                }
            }
            if (!temp.renameTo(entriesFile)) {
                temp.copyTo(entriesFile, overwrite = true)
                temp.delete()
            }
        } catch (_: Exception) {
            // Snapshot is an optimization only; ignore write failures.
        }
    }

    /**
     * Batch variant of `getPackageInfo(pkg, 0).lastUpdateTime`: same PackageInfo
     * value, one PackageManager call instead of one IPC per app.
     */
    private fun packageUpdateTimes(): Map<String, Long> {
        val result = HashMap<String, Long>()
        try {
            val packages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getInstalledPackages(PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getInstalledPackages(0)
            }
            for (info in packages) {
                result[info.packageName] = info.lastUpdateTime
            }
        } catch (_: Exception) {
            // Missing entries fall back to 0 below, same as a failed getPackageInfo.
        }
        return result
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

    companion object {
        private const val MAX_CACHE_BYTES = 4 * 1024 * 1024
        private const val DISK_CACHE_DIR = "retro_icons"
        private const val ENTRIES_CACHE_FILE = "app_entries_v1.bin"
        private const val ENTRIES_VERSION = 1
        private const val MAX_ENTRIES = 2000
        private const val ICON_SIZE = RetroIconGenerator.SIZE
        private const val ICON_BYTES = ICON_SIZE * ICON_SIZE * 4

        @Volatile
        private var instance: AppRepository? = null

        /** Process-wide singleton so icon caches survive activity recreation. */
        fun get(context: Context): AppRepository =
            instance ?: synchronized(this) {
                instance ?: AppRepository(context.applicationContext).also { instance = it }
            }
    }
}
