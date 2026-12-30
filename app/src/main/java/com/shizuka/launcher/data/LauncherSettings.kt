package com.shizuka.launcher.data

import com.shizuka.launcher.ui.DockAction
import org.json.JSONArray
import org.json.JSONObject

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
}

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
    val dockSlots: List<DockSlot> = DockSlots.DEFAULT,
    val animations: Boolean = true,
    val shadeEnabled: Boolean = true,
    val rootCommandsEnabled: Boolean = false,
    val launchCounts: Map<String, Int> = emptyMap(),
) {
    val perPage: Int get() = gridColumns * gridRows
}

/** JSON codec for settings export / import (SAF) and SharedPreferences persistence. */
object SettingsJson {
    const val SCHEMA = 1

    fun encode(settings: LauncherSettings): String =
        JSONObject()
            .put("schema", SCHEMA)
            .put("settings", toJson(settings))
            .toString(2)

    fun decode(text: String): LauncherSettings {
        val root = JSONObject(text)
        val schema = root.optInt("schema", 0)
        require(schema == SCHEMA) { "Неподдерживаемая версия файла: $schema" }
        val json = root.optJSONObject("settings") ?: throw IllegalArgumentException("Нет секции settings")
        return fromJson(json)
    }

    private fun toJson(settings: LauncherSettings): JSONObject {
        val hidden = JSONArray()
        settings.hiddenApps.sorted().forEach { hidden.put(it) }

        val slots = JSONArray()
        for (slot in settings.dockSlots) {
            val item = JSONObject()
            when (slot) {
                is DockSlot.Builtin -> item.put("type", "builtin").put("action", slot.action.name)
                is DockSlot.Pinned -> item
                    .put("type", "pinned")
                    .put("package", slot.packageName)
                    .put("activity", slot.activityName)
                    .put("label", slot.label)
            }
            slots.put(item)
        }

        val counts = JSONObject()
        for ((key, value) in settings.launchCounts) counts.put(key, value)

        val order = JSONArray()
        settings.appOrder.forEach { order.put(it) }

        return JSONObject()
            .put("palette", settings.paletteId.name)
            .put("iconStyle", settings.iconStyle.name)
            .put("iconSizeDp", settings.iconSizeDp)
            .put("showLabels", settings.showLabels)
            .put("gridColumns", settings.gridColumns)
            .put("gridRows", settings.gridRows)
            .put("sortMode", settings.sortMode.name)
            .put("appOrder", order)
            .put("hiddenApps", hidden)
            .put("dockSlots", slots)
            .put("animations", settings.animations)
            .put("shadeEnabled", settings.shadeEnabled)
            .put("rootCommandsEnabled", settings.rootCommandsEnabled)
            .put("launchCounts", counts)
    }

    private fun fromJson(json: JSONObject): LauncherSettings {
        val defaults = LauncherSettings()
        val paletteId = enumOrNull<PaletteId>(json.optString("palette")) ?: defaults.paletteId
        val iconStyle = enumOrNull<IconStyle>(json.optString("iconStyle")) ?: defaults.iconStyle
        val sortMode = enumOrNull<SortMode>(json.optString("sortMode")) ?: defaults.sortMode
        val iconSize = json.optInt("iconSizeDp", defaults.iconSizeDp).coerceIn(48, 72)
        val columns = json.optInt("gridColumns", defaults.gridColumns).coerceIn(4, 5)
        val rows = json.optInt("gridRows", defaults.gridRows).coerceIn(4, 5)

        val hidden = LinkedHashSet<String>()
        json.optJSONArray("hiddenApps")?.let { array ->
            for (index in 0 until array.length()) {
                val key = array.optString(index).takeIf { it.isNotBlank() }
                if (key != null) hidden.add(key)
            }
        }

        val order = LinkedHashSet<String>()
        json.optJSONArray("appOrder")?.let { array ->
            for (index in 0 until array.length()) {
                val key = array.optString(index).takeIf { it.isNotBlank() }
                if (key != null) order.add(key)
            }
        }

        val slots = ArrayList<DockSlot>(DockSlots.SLOT_COUNT)
        json.optJSONArray("dockSlots")?.let { array ->
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                when (item.optString("type")) {
                    "builtin" -> {
                        val action = enumOrNull<DockAction>(item.optString("action")) ?: continue
                        slots.add(DockSlot.Builtin(action))
                    }
                    "pinned" -> {
                        val pkg = item.optString("package")
                        val activity = item.optString("activity")
                        if (pkg.isNotBlank() && activity.isNotBlank()) {
                            slots.add(
                                DockSlot.Pinned(
                                    packageName = pkg,
                                    activityName = activity,
                                    label = item.optString("label").ifBlank { pkg },
                                )
                            )
                        }
                    }
                }
                if (slots.size == DockSlots.SLOT_COUNT) break
            }
        }
        while (slots.size < DockSlots.SLOT_COUNT) {
            slots.add(DockSlots.DEFAULT[slots.size])
        }

        val counts = HashMap<String, Int>()
        json.optJSONObject("launchCounts")?.let { objectJson ->
            val keys = objectJson.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = objectJson.optInt(key, 0)
                if (value > 0) counts[key] = value
            }
        }

        return LauncherSettings(
            paletteId = paletteId,
            iconStyle = iconStyle,
            iconSizeDp = iconSize,
            showLabels = json.optBoolean("showLabels", defaults.showLabels),
            gridColumns = columns,
            gridRows = rows,
            sortMode = sortMode,
            appOrder = order.toList(),
            hiddenApps = hidden,
            dockSlots = slots,
            animations = json.optBoolean("animations", defaults.animations),
            shadeEnabled = json.optBoolean("shadeEnabled", defaults.shadeEnabled),
            rootCommandsEnabled = json.optBoolean("rootCommandsEnabled", defaults.rootCommandsEnabled),
            launchCounts = counts,
        )
    }

    private inline fun <reified T : Enum<T>> enumOrNull(name: String): T? =
        enumValues<T>().firstOrNull { it.name == name }
}
