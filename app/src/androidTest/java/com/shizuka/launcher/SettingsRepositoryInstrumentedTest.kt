package com.shizuka.launcher

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.shizuka.launcher.data.DockSlot
import com.shizuka.launcher.data.DockSlots
import com.shizuka.launcher.data.IconStyle
import com.shizuka.launcher.data.LauncherSettings
import com.shizuka.launcher.data.PaletteId
import com.shizuka.launcher.data.SettingsJson
import com.shizuka.launcher.data.SettingsRepository
import com.shizuka.launcher.data.SortMode
import com.shizuka.launcher.ui.DockAction
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsRepositoryInstrumentedTest {

    private val context: Context =
        InstrumentationRegistry.getInstrumentation().targetContext
    private val prefs = context.getSharedPreferences("shizuka_settings", Context.MODE_PRIVATE)
    private var original: String? = null

    @Before
    fun snapshot() {
        original = prefs.getString("settings_json_v1", null)
        prefs.edit().remove("settings_json_v1").commit()
    }

    @After
    fun restore() {
        val editor = prefs.edit()
        val value = original
        if (value == null) {
            editor.remove("settings_json_v1")
        } else {
            editor.putString("settings_json_v1", value)
        }
        editor.commit()
    }

    @Test
    fun freshRepositoryStartsWithDefaults() {
        val repository = SettingsRepository(context)
        assertEquals(LauncherSettings(), repository.settings.value)
        assertEquals(PaletteId.GRAPHITE, repository.settings.value.paletteId)
        assertEquals(IconStyle.AUTO, repository.settings.value.iconStyle)
        assertEquals(0, repository.settings.value.wallpaperDim)
        assertTrue(repository.settings.value.showClockWidget)
        assertTrue(repository.settings.value.doubleTapSleep)
    }

    @Test
    fun updatePersistsAcrossRepositoryInstances() {
        val repository = SettingsRepository(context)
        repository.update { current ->
            current.copy(
                paletteId = PaletteId.PHOSPHOR,
                iconStyle = IconStyle.DITHER,
                iconSizeDp = 64,
                gridColumns = 5,
                gridRows = 5,
                wallpaperDim = 35,
                showClockWidget = false,
                doubleTapSleep = false,
                dockSlots = DockSlots.replace(
                    current.dockSlots,
                    2,
                    DockSlot.Pinned("com.example.alpha", "com.example.alpha.MainActivity", "Альфа"),
                ),
            )
        }

        val stored = prefs.getString("settings_json_v1", null)
        assertTrue("settings should be written to prefs", stored != null)
        assertTrue(stored!!.contains("\"schema\": 1"))

        val reloaded = SettingsRepository(context)
        val value = reloaded.settings.value
        assertEquals(PaletteId.PHOSPHOR, value.paletteId)
        assertEquals(IconStyle.DITHER, value.iconStyle)
        assertEquals(64, value.iconSizeDp)
        assertEquals(5, value.gridColumns)
        assertEquals(5, value.gridRows)
        assertEquals(35, value.wallpaperDim)
        assertFalse(value.showClockWidget)
        assertFalse(value.doubleTapSleep)
        assertEquals(
            DockSlot.Pinned("com.example.alpha", "com.example.alpha.MainActivity", "Альфа"),
            value.dockSlots[2],
        )
    }

    @Test
    fun exportImportRoundTripAndReset() {
        val repository = SettingsRepository(context)
        repository.update { current ->
            current.copy(
                paletteId = PaletteId.AMBER,
                sortMode = SortMode.CUSTOM,
                appOrder = listOf("a/1", "b/2"),
                hiddenApps = setOf("h/1"),
                animations = false,
                shadeEnabled = false,
                rootCommandsEnabled = true,
                launchCounts = mapOf("a/1" to 4),
                wallpaperDim = 50,
                showClockWidget = false,
                doubleTapSleep = false,
                dockSlots = DockSlots.replace(
                    current.dockSlots,
                    0,
                    DockSlot.Builtin(DockAction.CAMERA),
                ),
            )
        }
        val exported = repository.exportJson()
        val expected = repository.settings.value

        repository.reset()
        assertEquals(LauncherSettings(), repository.settings.value)

        val result = repository.importJson(exported)
        assertTrue(result.isSuccess)
        assertEquals(expected, repository.settings.value)

        val reloaded = SettingsRepository(context)
        assertEquals(expected, reloaded.settings.value)
    }

    @Test
    fun invalidImportLeavesSettingsUntouched() {
        val repository = SettingsRepository(context)
        repository.update { it.copy(paletteId = PaletteId.PLATINUM, wallpaperDim = 20) }
        val before = repository.settings.value

        assertTrue(repository.importJson("{not json").isFailure)
        assertEquals(before, repository.settings.value)

        assertTrue(repository.importJson("""{"schema": 2, "settings": {}}""").isFailure)
        assertEquals(before, repository.settings.value)

        assertTrue(repository.importJson("""{"schema": 1}""").isFailure)
        assertEquals(before, repository.settings.value)
    }

    @Test
    fun importClampsOutOfRangeValues() {
        val repository = SettingsRepository(context)
        val imported = """
            {
              "schema": 1,
              "settings": {
                "palette": "NOPE",
                "iconStyle": "NOPE",
                "iconSizeDp": 999,
                "gridColumns": 9,
                "gridRows": 1,
                "sortMode": "NOPE",
                "wallpaperDim": 250
              }
            }
        """.trimIndent()

        val result = repository.importJson(imported)
        assertTrue(result.isSuccess)
        val value = repository.settings.value
        assertEquals(PaletteId.GRAPHITE, value.paletteId)
        assertEquals(IconStyle.AUTO, value.iconStyle)
        assertEquals(72, value.iconSizeDp)
        assertEquals(5, value.gridColumns)
        assertEquals(4, value.gridRows)
        assertEquals(SortMode.LABEL_ASC, value.sortMode)
        assertEquals(80, value.wallpaperDim)
        assertEquals(DockSlots.DEFAULT, value.dockSlots)
    }

    @Test
    fun corruptStoredJsonFallsBackToDefaults() {
        prefs.edit().putString("settings_json_v1", "{broken").commit()
        val repository = SettingsRepository(context)
        assertEquals(LauncherSettings(), repository.settings.value)
    }

    @Test
    fun incrementLaunchPersistsCounts() {
        val repository = SettingsRepository(context)
        repository.incrementLaunch("a/1")
        repository.incrementLaunch("a/1")
        repository.incrementLaunch("b/2")
        assertEquals(mapOf("a/1" to 2, "b/2" to 1), repository.settings.value.launchCounts)

        val reloaded = SettingsRepository(context)
        assertEquals(mapOf("a/1" to 2, "b/2" to 1), reloaded.settings.value.launchCounts)
    }

    @Test
    fun storedJsonMatchesExportFormat() {
        val repository = SettingsRepository(context)
        repository.update { it.copy(wallpaperDim = 15) }
        val stored = prefs.getString("settings_json_v1", null)
        assertEquals(SettingsJson.encode(repository.settings.value), stored)
    }
}
