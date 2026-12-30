package com.shizuka.launcher

import com.shizuka.launcher.data.DockSlot
import com.shizuka.launcher.data.DockSlots
import com.shizuka.launcher.data.IconStyle
import com.shizuka.launcher.data.LauncherSettings
import com.shizuka.launcher.data.PaletteId
import com.shizuka.launcher.data.SortMode
import com.shizuka.launcher.system.isRootIdOutput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsModelTest {

    @Test
    fun rootIdOutputDetection() {
        assertTrue(isRootIdOutput("uid=0(root) gid=0(root) groups=0(root) context=u:r:ksu:s0"))
        assertTrue(isRootIdOutput("uid=0"))
        assertFalse(isRootIdOutput("uid=2000(shell) gid=2000(shell)"))
        assertFalse(isRootIdOutput("uid=1000(system)"))
        assertFalse(isRootIdOutput("uid=10000(app)"))
        assertFalse(isRootIdOutput(""))
    }

    @Test
    fun settingsDefaultsAndDockContract() {
        val defaults = LauncherSettings()
        assertEquals(4, defaults.gridColumns)
        assertEquals(4, defaults.gridRows)
        assertEquals(16, defaults.perPage)
        assertEquals(56, defaults.iconSizeDp)
        assertEquals(IconStyle.AUTO, defaults.iconStyle)
        assertEquals(PaletteId.GRAPHITE, defaults.paletteId)
        assertEquals(SortMode.LABEL_ASC, defaults.sortMode)
        assertEquals(5, defaults.dockSlots.size)
        assertEquals(DockSlots.SLOT_COUNT, DockSlots.DEFAULT.size)
        assertTrue(DockSlots.DEFAULT.all { it is DockSlot.Builtin })

        val pinned = DockSlot.Pinned("com.example.app", "com.example.app.Main", "Example")
        assertEquals("com.example.app/com.example.app.Main", pinned.key)
        assertEquals(listOf("AUTO", "GLYPH", "SILHOUETTE", "DITHER"), IconStyle.entries.map { it.name })
        assertEquals(0, defaults.wallpaperDim)
        assertTrue(defaults.showClockWidget)
        assertTrue(defaults.doubleTapSleep)
    }
}
