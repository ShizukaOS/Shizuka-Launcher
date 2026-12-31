package com.shizuka.launcher.data

import com.shizuka.launcher.data.Json.arr
import com.shizuka.launcher.data.Json.asObject
import com.shizuka.launcher.data.Json.bool
import com.shizuka.launcher.data.Json.int
import com.shizuka.launcher.data.Json.obj
import com.shizuka.launcher.data.Json.string
import com.shizuka.launcher.ui.DockAction

/** Colour palettes available in Shizuka Control Panels. */
enum class PaletteId(val title: String) {
    GRAPHITE("GRAPHITE"),
    PLATINUM("PLATINUM"),
    AMBER("AMBER CRT"),
    PHOSPHOR("PHOSPHOR"),
}

/** Icon rendering strategy. */
enum class IconStyle(val title: String) {
    AUTO("АВТО"),
    GLYPH("ГЛИФЫ"),
    SILHOUETTE("СИЛУЭТЫ"),
    DITHER("ДИЗЕР"),
}

enum class SortMode(val title: String) {
    LABEL_ASC("А–Я"),
    LABEL_DESC("Я–А"),
    MOST_USED("ПО ЧАСТОТЕ"),
    CUSTOM("СВОЙ ПОРЯДОК"),
}

/** One slot of the bottom dock: either a built-in quick action or a pinned app. */
sealed interface DockSlot {
    data class Builtin(val action: DockAction) : DockSlot
    data class Pinned(
        val packageName: String,
        val activityName: String,
        val label: String,
    ) : DockSlot {
        val key: String get() = "$packageName/$activityName"
    }
}

object DockSlots {
    val DEFAULT: List<DockSlot> = listOf(
        DockSlot.Builtin(DockAction.TERMINAL),
        DockSlot.Builtin(DockAction.FILES),
        DockSlot.Builtin(DockAction.BROWSER),
        DockSlot.Builtin(DockAction.CAMERA),
        DockSlot.Builtin(DockAction.SETTINGS),
    )
    const val SLOT_COUNT = 5

    /** Pads a short list with defaults and truncates anything beyond five slots. */
    fun normalized(slots: List<DockSlot>): List<DockSlot> {
        val result = ArrayList<DockSlot>(SLOT_COUNT)
        for (index in 0 until SLOT_COUNT) {
            result += slots.getOrNull(index) ?: DEFAULT[index]
        }
        return result
    }

    /** Replaces slot [index], keeping exactly [SLOT_COUNT] slots. */
    fun replace(slots: List<DockSlot>, index: Int, slot: DockSlot): List<DockSlot> {
        if (index !in 0 until SLOT_COUNT) return normalized(slots)
        val result = normalized(slots).toMutableList()
        result[index] = slot
        return result
    }

    /** Moves the slot at [from] to position [to], shifting the slots in between. */
    fun move(slots: List<DockSlot>, from: Int, to: Int): List<DockSlot> {
        if (from !in 0 until SLOT_COUNT || to !in 0 until SLOT_COUNT || from == to) {
            return normalized(slots)
        }
        val result = normalized(slots).toMutableList()
        val moved = result.removeAt(from)
        result.add(to, moved)
        return result
    }

    /**
     * Removes a pinned app from slot [index], restoring the built-in action that
     * originally lived in that slot. Built-in slots are left untouched.
     */
    fun removePinned(slots: List<DockSlot>, index: Int): List<DockSlot> {
        if (index !in 0 until SLOT_COUNT) return normalized(slots)
        val current = normalized(slots)
        if (current[index] !is DockSlot.Pinned) return current
        return replace(current, index, DEFAULT[index])
    }

    /** Returns the slot index holding a pinned app with [key], or null if absent. */
    fun indexOfPinned(slots: List<DockSlot>, key: String): Int? {
        val index = normalized(slots).indexOfFirst { it is DockSlot.Pinned && it.key == key }
        return index.takeIf { it >= 0 }
    }

    /** Removes every pinned slot for the app [key], restoring built-ins in those slots. */
    fun removePinnedApp(slots: List<DockSlot>, key: String): List<DockSlot> {
        var result = normalized(slots)
        for (index in 0 until SLOT_COUNT) {
            val slot = result[index]
            if (slot is DockSlot.Pinned && slot.key == key) {
                result = replace(result, index, DEFAULT[index])
            }
        }
        return result
    }

    /**
     * Pins [slot] at [index]. Any earlier pinned slot for the same app key is
     * restored to its built-in action first, so an app never occupies two slots.
     */
    fun pin(slots: List<DockSlot>, index: Int, slot: DockSlot): List<DockSlot> {
        if (index !in 0 until SLOT_COUNT) return normalized(slots)
        val key = (slot as? DockSlot.Pinned)?.key
        val base = if (key != null) removePinnedApp(slots, key) else normalized(slots)
        return replace(base, index, slot)
    }
}

/** Maximum length of a user-defined app label. */
const val MAX_CUSTOM_LABEL_LENGTH: Int = 40

data class LauncherSettings(
    val paletteId: PaletteId = PaletteId.GRAPHITE,
    val iconStyle: IconStyle = IconStyle.AUTO,
    val iconSizeDp: Int = 56,
    val showLabels: Boolean = true,
    val gridColumns: Int = 4,
    val gridRows: Int = 4,
    val sortMode: SortMode = SortMode.LABEL_ASC,
    /** Desktop order saved by drag-and-drop, as `package/activity` keys. */
    val appOrder: List<String> = emptyList(),
    val hiddenApps: Set<String> = emptySet(),
    /** User-defined display labels keyed by `package/activity`. */
    val customLabels: Map<String, String> = emptyMap(),
    val dockSlots: List<DockSlot> = DockSlots.DEFAULT,
    val animations: Boolean = true,
    val rootCommandsEnabled: Boolean = false,
    val launchCounts: Map<String, Int> = emptyMap(),
    /** Wallpaper dimming in percent (0..80). */
    val wallpaperDim: Int = 0,
    /** Double-tap on an empty desktop cell turns the screen off (requires root commands). */
    val doubleTapSleep: Boolean = true,
) {
    val perPage: Int get() = gridColumns * gridRows
}

/** JSON codec for settings export / import (SAF) and SharedPreferences persistence. */
object SettingsJson {
    const val SCHEMA = 1

    fun encode(settings: LauncherSettings): String = Json.stringify(
        linkedMapOf(
            "schema" to SCHEMA,
            "settings" to toMap(settings),
        )
    )

    fun decode(text: String): LauncherSettings {
        val parsed = try {
            Json.parse(text)
        } catch (error: IllegalArgumentException) {
            throw IllegalArgumentException("Некорректный JSON: ${error.message}")
        }
        val root = asObject(parsed) ?: throw IllegalArgumentException("Корень файла должен быть объектом")
        val schema = root.int("schema", 0)
        require(schema == SCHEMA) { "Неподдерживаемая версия файла: $schema" }
        val json = root.obj("settings") ?: throw IllegalArgumentException("Нет секции settings")
        return fromMap(json)
    }

    private fun toMap(settings: LauncherSettings): Map<String, Any?> {
        val hidden = settings.hiddenApps.sorted()
        val order = settings.appOrder
        val slots = settings.dockSlots.map { slot ->
            when (slot) {
                is DockSlot.Builtin -> linkedMapOf<String, Any?>(
                    "type" to "builtin",
                    "action" to slot.action.name,
                )
                is DockSlot.Pinned -> linkedMapOf<String, Any?>(
                    "type" to "pinned",
                    "package" to slot.packageName,
                    "activity" to slot.activityName,
                    "label" to slot.label,
                )
            }
        }
        val counts = LinkedHashMap<String, Any?>()
        for ((key, value) in settings.launchCounts) counts[key] = value
        val labels = LinkedHashMap<String, Any?>()
        for ((key, value) in settings.customLabels.toSortedMap()) {
            if (key.isNotBlank() && value.isNotBlank()) labels[key] = value
        }

        return linkedMapOf(
            "palette" to settings.paletteId.name,
            "iconStyle" to settings.iconStyle.name,
            "iconSizeDp" to settings.iconSizeDp,
            "showLabels" to settings.showLabels,
            "gridColumns" to settings.gridColumns,
            "gridRows" to settings.gridRows,
            "sortMode" to settings.sortMode.name,
            "appOrder" to order,
            "hiddenApps" to hidden,
            "customLabels" to labels,
            "dockSlots" to slots,
            "animations" to settings.animations,
            "rootCommandsEnabled" to settings.rootCommandsEnabled,
            "launchCounts" to counts,
            "wallpaperDim" to settings.wallpaperDim,
            "doubleTapSleep" to settings.doubleTapSleep,
        )
    }

    private fun fromMap(json: Map<String, Any?>): LauncherSettings {
        val defaults = LauncherSettings()
        val paletteId = enumOrNull<PaletteId>(json.string("palette").orEmpty()) ?: defaults.paletteId
        val iconStyle = enumOrNull<IconStyle>(json.string("iconStyle").orEmpty()) ?: defaults.iconStyle
        val sortMode = enumOrNull<SortMode>(json.string("sortMode").orEmpty()) ?: defaults.sortMode
        val iconSize = json.int("iconSizeDp", defaults.iconSizeDp).coerceIn(48, 72)
        val columns = json.int("gridColumns", defaults.gridColumns).coerceIn(4, 5)
        val rows = json.int("gridRows", defaults.gridRows).coerceIn(4, 5)
        val wallpaperDim = json.int("wallpaperDim", defaults.wallpaperDim).coerceIn(0, 80)

        val hidden = LinkedHashSet<String>()
        json.arr("hiddenApps")?.forEach { item ->
            val key = (item as? String)?.takeIf { it.isNotBlank() }
            if (key != null) hidden += key
        }

        val order = LinkedHashSet<String>()
        json.arr("appOrder")?.forEach { item ->
            val key = (item as? String)?.takeIf { it.isNotBlank() }
            if (key != null) order += key
        }

        val slots = ArrayList<DockSlot>(DockSlots.SLOT_COUNT)
        json.arr("dockSlots")?.forEach { item ->
            if (slots.size >= DockSlots.SLOT_COUNT) return@forEach
            val entry = asObject(item) ?: return@forEach
            when (entry.string("type")) {
                "builtin" -> {
                    val action = enumOrNull<DockAction>(entry.string("action").orEmpty()) ?: return@forEach
                    slots += DockSlot.Builtin(action)
                }
                "pinned" -> {
                    val pkg = entry.string("package").orEmpty()
                    val activity = entry.string("activity").orEmpty()
                    if (pkg.isNotBlank() && activity.isNotBlank()) {
                        slots += DockSlot.Pinned(
                            packageName = pkg,
                            activityName = activity,
                            label = entry.string("label")?.takeIf { it.isNotBlank() } ?: pkg,
                        )
                    }
                }
            }
        }

        val counts = HashMap<String, Int>()
        json.obj("launchCounts")?.forEach { (key, raw) ->
            val value = when (raw) {
                is Number -> raw.toInt()
                is String -> raw.toIntOrNull() ?: 0
                else -> 0
            }
            if (key.isNotBlank() && value > 0) counts[key] = value
        }

        val labels = LinkedHashMap<String, String>()
        json.obj("customLabels")?.forEach { (key, raw) ->
            val label = (raw as? String)?.trim()?.take(MAX_CUSTOM_LABEL_LENGTH)?.trim()
            if (key.isNotBlank() && !label.isNullOrBlank()) labels[key] = label
        }

        return LauncherSettings(
            paletteId = paletteId,
            iconStyle = iconStyle,
            iconSizeDp = iconSize,
            showLabels = json.bool("showLabels", defaults.showLabels),
            gridColumns = columns,
            gridRows = rows,
            sortMode = sortMode,
            appOrder = order.toList(),
            hiddenApps = hidden,
            customLabels = labels,
            dockSlots = DockSlots.normalized(slots),
            animations = json.bool("animations", defaults.animations),
            rootCommandsEnabled = json.bool("rootCommandsEnabled", defaults.rootCommandsEnabled),
            launchCounts = counts,
            wallpaperDim = wallpaperDim,
            doubleTapSleep = json.bool("doubleTapSleep", defaults.doubleTapSleep),
        )
    }

    private inline fun <reified T : Enum<T>> enumOrNull(name: String): T? =
        enumValues<T>().firstOrNull { it.name == name }
}
