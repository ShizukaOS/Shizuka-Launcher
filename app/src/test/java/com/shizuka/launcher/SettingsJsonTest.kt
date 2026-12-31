package com.shizuka.launcher

import com.shizuka.launcher.data.DockSlot
import com.shizuka.launcher.data.DockSlots
import com.shizuka.launcher.data.IconStyle
import com.shizuka.launcher.data.Json
import com.shizuka.launcher.data.LauncherSettings
import com.shizuka.launcher.data.PaletteId
import com.shizuka.launcher.data.SettingsJson
import com.shizuka.launcher.data.SortMode
import com.shizuka.launcher.ui.DockAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsJsonTest {

    @Test
    fun roundTripKeepsEveryField() {
        val settings = LauncherSettings(
            paletteId = PaletteId.PHOSPHOR,
            iconStyle = IconStyle.DITHER,
            iconSizeDp = 64,
            showLabels = false,
            gridColumns = 5,
            gridRows = 5,
            sortMode = SortMode.CUSTOM,
            appOrder = listOf("a/b", "c/d"),
            hiddenApps = linkedSetOf("x/y", "z/w"),
            customLabels = mapOf("a/b" to "Моё приложение", "c/d" to "Mail"),
            dockSlots = listOf(
                DockSlot.Pinned(
                    packageName = "com.example.app",
                    activityName = "com.example.app.Main",
                    label = "Пример \"кавычки\" \\ слэш\nстрока",
                ),
                DockSlot.Builtin(DockAction.CAMERA),
                DockSlot.Pinned("com.shizuka.launcher", "SettingsShortcut", "Shizuka"),
                DockSlot.Builtin(DockAction.TERMINAL),
                DockSlot.Builtin(DockAction.SETTINGS),
            ),
            animations = false,
            rootCommandsEnabled = true,
            launchCounts = mapOf("a/b" to 7, "c/d" to 1),
            wallpaperDim = 45,
            doubleTapSleep = false,
        )

        val encoded = SettingsJson.encode(settings)
        assertTrue(encoded.contains("\"schema\": 1"))
        assertTrue(encoded.contains("\"wallpaperDim\": 45"))

        val decoded = SettingsJson.decode(encoded)
        assertEquals(settings, decoded)
    }

    @Test
    fun decodeOldFileWithoutNewFieldsUsesDefaults() {
        val oldJson = """
            {
              "schema": 1,
              "settings": {
                "palette": "AMBER",
                "iconStyle": "SILHOUETTE",
                "iconSizeDp": 56,
                "showLabels": true,
                "gridColumns": 4,
                "gridRows": 4,
                "sortMode": "LABEL_DESC",
                "appOrder": ["a/b"],
                "hiddenApps": ["h/i"],
                "dockSlots": [{"type": "builtin", "action": "FILES"}],
                "animations": true,
                "shadeEnabled": true,
                "rootCommandsEnabled": false,
                "launchCounts": {"a/b": 2}
              }
            }
        """.trimIndent()

        val decoded = SettingsJson.decode(oldJson)
        assertEquals(PaletteId.AMBER, decoded.paletteId)
        assertEquals(IconStyle.SILHOUETTE, decoded.iconStyle)
        assertEquals(SortMode.LABEL_DESC, decoded.sortMode)
        assertEquals(listOf("a/b"), decoded.appOrder)
        assertEquals(setOf("h/i"), decoded.hiddenApps)
        assertEquals(5, decoded.dockSlots.size)
        assertEquals(DockSlot.Builtin(DockAction.FILES), decoded.dockSlots[0])
        assertEquals(DockSlots.DEFAULT[1], decoded.dockSlots[1])
        assertEquals(mapOf("a/b" to 2), decoded.launchCounts)
        assertEquals(0, decoded.wallpaperDim)
        assertTrue(decoded.doubleTapSleep)
        assertTrue(decoded.customLabels.isEmpty())
        assertFalse(SettingsJson.encode(decoded).contains("shadeEnabled"))
        assertFalse(SettingsJson.encode(decoded).contains("statusBarSwipeEnabled"))
    }

    @Test
    fun decodeClampsCustomLabels() {
        val longLabel = "Очень длинное название приложения ".repeat(4)
        val json = """
            {
              "schema": 1,
              "settings": {
                "customLabels": {
                  "a/b": "  Короткое имя  ",
                  "long/key": "$longLabel",
                  "blank/value": "   ",
                  "bad/number": 42,
                  "": "без ключа"
                }
              }
            }
        """.trimIndent()

        val decoded = SettingsJson.decode(json)
        assertEquals("Короткое имя", decoded.customLabels["a/b"])
        assertEquals("Очень длинное название приложения Очень", decoded.customLabels["long/key"])
        assertTrue(decoded.customLabels["long/key"]!!.length <= 40)
        assertFalse(decoded.customLabels.containsKey("blank/value"))
        assertFalse(decoded.customLabels.containsKey("bad/number"))
        assertFalse(decoded.customLabels.containsKey(""))
        assertEquals(2, decoded.customLabels.size)

        val encoded = SettingsJson.encode(decoded)
        assertTrue(encoded.contains("\"customLabels\""))
        assertEquals(decoded, SettingsJson.decode(encoded))
    }

    @Test
    fun decodeClampsOutOfRangeValuesAndSkipsInvalidEntries() {
        val json = """
            {
              "schema": 1,
              "settings": {
                "palette": "NOPE",
                "iconStyle": "NOPE",
                "iconSizeDp": 999,
                "gridColumns": 1,
                "gridRows": 9,
                "sortMode": "NOPE",
                "wallpaperDim": 150,
                "appOrder": ["a/b", "", 42, "a/b"],
                "hiddenApps": ["h/i", ""],
                "dockSlots": [
                  {"type": "builtin", "action": "TERMINAL"},
                  {"type": "pinned", "package": "p", "activity": "a"},
                  {"type": "builtin", "action": "NOPE"},
                  {"type": "pinned", "package": "", "activity": "x"},
                  {"type": "builtin", "action": "CAMERA"},
                  {"type": "builtin", "action": "SETTINGS"}
                ],
                "launchCounts": {"a/b": 4, "bad": -3, "str": "6", "x": "oops"},
                "showClockWidget": "yes"
              }
            }
        """.trimIndent()

        val decoded = SettingsJson.decode(json)
        assertEquals(PaletteId.GRAPHITE, decoded.paletteId)
        assertEquals(IconStyle.AUTO, decoded.iconStyle)
        assertEquals(SortMode.LABEL_ASC, decoded.sortMode)
        assertEquals(72, decoded.iconSizeDp)
        assertEquals(4, decoded.gridColumns)
        assertEquals(5, decoded.gridRows)
        assertEquals(80, decoded.wallpaperDim)
        assertEquals(listOf("a/b"), decoded.appOrder)
        assertEquals(setOf("h/i"), decoded.hiddenApps)
        assertEquals(
            listOf(
                DockSlot.Builtin(DockAction.TERMINAL),
                DockSlot.Pinned("p", "a", "p"),
                DockSlot.Builtin(DockAction.CAMERA),
                DockSlot.Builtin(DockAction.SETTINGS),
                DockSlot.Builtin(DockAction.SETTINGS),
            ),
            decoded.dockSlots,
        )
        assertEquals(mapOf("a/b" to 4, "str" to 6), decoded.launchCounts)

        val negativeDim = SettingsJson.decode(
            """{"schema":1,"settings":{"wallpaperDim":-20,"iconSizeDp":1,"gridColumns":9,"gridRows":1}}"""
        )
        assertEquals(0, negativeDim.wallpaperDim)
        assertEquals(48, negativeDim.iconSizeDp)
        assertEquals(5, negativeDim.gridColumns)
        assertEquals(4, negativeDim.gridRows)
        assertTrue(negativeDim.showLabels)
    }

    @Test
    fun decodeRejectsWrongSchemaAndBrokenJson() {
        assertThrows(IllegalArgumentException::class.java) {
            SettingsJson.decode("""{"schema":2,"settings":{}}""")
        }
        assertThrows(IllegalArgumentException::class.java) {
            SettingsJson.decode("""{"schema":1}""")
        }
        assertThrows(IllegalArgumentException::class.java) {
            SettingsJson.decode("""{"schema":1,"settings":{""")
        }
        assertThrows(IllegalArgumentException::class.java) {
            SettingsJson.decode("""[]""")
        }
        assertThrows(IllegalArgumentException::class.java) {
            SettingsJson.decode("""not json""")
        }
    }

    @Test
    fun jsonCodecEscapesStringsAndParsesNumbers() {
        val value = "Кавычки \" обратный \\ слэш\n\t\r\u0001 и юникод ✓"
        val encoded = Json.stringify(linkedMapOf("text" to value, "int" to 42, "long" to 3_000_000_000L, "bool" to true, "list" to listOf(1, "два", null)))
        val parsed = Json.asObject(Json.parse(encoded))
            ?: throw AssertionError("Корень должен быть объектом")
        assertEquals(value, parsed["text"])
        assertEquals(42L, parsed["int"])
        assertEquals(3_000_000_000L, parsed["long"])
        assertEquals(true, parsed["bool"])
        assertEquals(listOf(1L, "два", null), parsed["list"])

        val unicodeEscape = Json.asObject(Json.parse("""{"s":"\u041F\u0440\u0438\u0432\u0435\u0442\n\/"}"""))
        assertEquals("Привет\n/", unicodeEscape?.get("s"))
        assertEquals(emptyMap<String, Any?>(), Json.parse("{}"))
        assertEquals(emptyList<Any?>(), Json.parse("[]"))
        assertEquals(-1.5, Json.parse("-1.5"))
        assertEquals(1200.0, Json.parse("1.2e3"))
    }
}
