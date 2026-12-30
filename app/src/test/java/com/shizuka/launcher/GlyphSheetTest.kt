package com.shizuka.launcher

import com.shizuka.launcher.data.RetroGlyph
import com.shizuka.launcher.data.RetroGlyphLibrary
import com.shizuka.launcher.data.RetroTones
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/**
 * Renders every hand-drawn glyph into a contact sheet PNG so the artwork can be
 * reviewed on a workstation without installing the APK. Also guards the palette
 * contract and the package matcher against regressions.
 */
class GlyphSheetTest {

    @Test
    fun renderContactSheet() {
        val glyphs = RetroGlyph.entries
        val scale = 4
        val icon = 32 * scale
        val columns = 7
        val cellW = icon + 24
        val cellH = icon + 48
        val rows = (glyphs.size + columns - 1) / columns
        val width = columns * cellW + 24
        val height = rows * cellH + 24

        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        val g = image.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.color = Color(0x1F, 0x1F, 0x23)
        g.fillRect(0, 0, width, height)

        // Alternating backdrop tones: dark wallpaper-like panel and a brighter "photo" one.
        for ((index, glyph) in glyphs.withIndex()) {
            val col = index % columns
            val row = index / columns
            val x = 12 + col * cellW + 12
            val y = 12 + row * cellH + 12

            g.color = when (index % 4) {
                0 -> Color(0x2A, 0x2E, 0x3A)
                1 -> Color(0x14, 0x14, 0x18)
                2 -> Color(0x5A, 0x66, 0x7A)
                else -> Color(0x3A, 0x2E, 0x2E)
            }
            g.fillRect(x - 4, y - 4, icon + 8, icon + 8)

            val canvas = RetroGlyphLibrary.render(glyph)
            for (py in 0 until 32) {
                for (px in 0 until 32) {
                    val tone = canvas.get(px, py)
                    if (tone == RetroTones.NONE) continue
                    g.color = Color(RetroTones.argb(tone), true)
                    g.fillRect(x + px * scale, y + py * scale, scale, scale)
                }
            }

            g.color = Color(0xE5, 0xE5, 0xE5)
            g.font = Font(Font.MONOSPACED, Font.BOLD, 13)
            g.drawString(glyph.name, x - 4, y + icon + 20)
        }
        g.dispose()

        val output = File("/tmp/opencode/glyph_sheet.png")
        output.parentFile?.mkdirs()
        ImageIO.write(image, "png", output)
        assertTrue(output.length() > 0)
    }

    @Test
    fun glyphsUseOnlyPaletteColours() {
        val allowed = setOf(0, RetroTones.INK, RetroTones.DARK, RetroTones.MID, RetroTones.LIGHT)
        for (glyph in RetroGlyph.entries) {
            val canvas = RetroGlyphLibrary.render(glyph)
            val tones = canvas.pixels.toSet()
            assertTrue("$glyph uses foreign tones: $tones", allowed.containsAll(tones))
            assertTrue("$glyph is empty", tones.any { it != 0 })
            // Safe margins: nothing may touch the outer 2px ring after the shadow.
            for (i in 0 until 32) {
                assertEquals("$glyph top edge at $i", 0, canvas.get(i, 0))
                assertEquals("$glyph top margin at $i", 0, canvas.get(i, 1))
                assertEquals("$glyph bottom edge at $i", 0, canvas.get(i, 31))
                assertEquals("$glyph left edge at $i", 0, canvas.get(0, i))
                assertEquals("$glyph left margin at $i", 0, canvas.get(1, i))
                assertEquals("$glyph right edge at $i", 0, canvas.get(31, i))
            }
        }
    }

    @Test
    fun matcherCoversDevicePackages() {
        val expected = mapOf(
            "com.termux" to RetroGlyph.TERMINAL,
            "com.android.chrome" to RetroGlyph.CHROME,
            "com.android.settings" to RetroGlyph.SETTINGS,
            "com.android.stk2" to RetroGlyph.SIM,
            "com.android.vending" to RetroGlyph.PLAY_STORE,
            "com.google.android.apps.authenticator2" to RetroGlyph.SAFE,
            "com.google.android.apps.cameralite" to RetroGlyph.CAMERA,
            "com.google.android.apps.messaging" to RetroGlyph.MESSAGES,
            "com.google.android.contacts" to RetroGlyph.CONTACTS,
            "com.google.android.gm" to RetroGlyph.MAIL,
            "com.google.android.googlequicksearchbox" to RetroGlyph.SEARCH,
            "com.google.android.inputmethod.latin" to RetroGlyph.KEYBOARD,
            "com.google.android.youtube" to RetroGlyph.YOUTUBE,
            "com.nashvpn.vpn" to RetroGlyph.VPN,
            "com.pinterest" to RetroGlyph.PINTEREST,
            "com.resukisu.resukisu" to RetroGlyph.SHIELD,
            "com.samsung.android.calendar" to RetroGlyph.CALENDAR,
            "com.samsung.android.contacts" to RetroGlyph.CONTACTS,
            "com.samsung.android.dialer" to RetroGlyph.PHONE,
            "com.samsung.android.messaging" to RetroGlyph.MESSAGES,
            "com.sec.android.app.camera" to RetroGlyph.CAMERA,
            "com.sec.android.app.clockpackage" to RetroGlyph.CLOCK,
            "com.sec.android.app.fm" to RetroGlyph.RADIO,
            "com.sec.android.app.myfiles" to RetroGlyph.FILES,
            "com.sec.android.gallery3d" to RetroGlyph.GALLERY,
            "com.zhiliaoapp.musically" to RetroGlyph.TIKTOK,
            "dev.opencode.mobile" to RetroGlyph.CODE,
            "eu.chainfire.liveboot" to RetroGlyph.LIVEBOOT,
            "moe.shizuku.privileged.api" to RetroGlyph.SHIZUKU,
            "org.localsend.localsend_app" to RetroGlyph.SEND,
            "org.mozilla.firefox" to RetroGlyph.FIREFOX,
            "ru.ozon.app.android" to RetroGlyph.STORE,
            "ru.zdevs.zarchiver" to RetroGlyph.ARCHIVE,
            "com.discord" to RetroGlyph.DISCORD,
            "tv.twitch.android.app" to RetroGlyph.TWITCH,
            "org.thoughtcrime.securesms" to RetroGlyph.SIGNAL,
            "com.reddit.frontpage" to RetroGlyph.REDDIT,
            "com.snapchat.android" to RetroGlyph.SNAPCHAT,
            "com.linkedin.android" to RetroGlyph.LINKEDIN,
            "com.valvesoftware.android.steam.community" to RetroGlyph.STEAM,
            "com.notion.id" to RetroGlyph.NOTION,
        )
        for ((pkg, glyph) in expected) {
            assertEquals("package $pkg", glyph, RetroGlyphLibrary.matchRetroGlyph(pkg, null))
        }
        assertEquals(null, RetroGlyphLibrary.matchRetroGlyph("com.skiy.lane", null))
        assertEquals(RetroGlyph.CALCULATOR, RetroGlyphLibrary.matchRetroGlyph("com.unknown.calc", "Калькулятор"))
        assertEquals(RetroGlyph.TELEGRAM, RetroGlyphLibrary.matchRetroGlyph("com.unknown.im", "Telegram"))
        assertEquals(RetroGlyph.MUSIC, RetroGlyphLibrary.matchRetroGlyph("com.google.android.apps.youtube.music", "YouTube Music"))
        assertEquals(RetroGlyph.TERMINAL, RetroGlyphLibrary.matchRetroGlyph("com.example.x", "Терминал"))

        // New social/work glyphs also match by localized label.
        assertEquals(RetroGlyph.DISCORD, RetroGlyphLibrary.matchRetroGlyph("com.example.chat", "Discord"))
        assertEquals(RetroGlyph.TWITCH, RetroGlyphLibrary.matchRetroGlyph("com.example.live", "Твич"))
        assertEquals(RetroGlyph.SIGNAL, RetroGlyphLibrary.matchRetroGlyph("com.example.msg", "Signal"))
        assertEquals(RetroGlyph.REDDIT, RetroGlyphLibrary.matchRetroGlyph("com.example.forum", "Reddit"))
        assertEquals(RetroGlyph.SNAPCHAT, RetroGlyphLibrary.matchRetroGlyph("com.example.snap", "Snapchat"))
        assertEquals(RetroGlyph.LINKEDIN, RetroGlyphLibrary.matchRetroGlyph("com.example.jobs", "LinkedIn"))
        assertEquals(RetroGlyph.STEAM, RetroGlyphLibrary.matchRetroGlyph("com.example.games", "Steam"))
        assertEquals(RetroGlyph.NOTION, RetroGlyphLibrary.matchRetroGlyph("com.example.work", "Notion"))
        assertEquals(5, RetroGlyphLibrary.VERSION)
        val newGlyphs = setOf(
            RetroGlyph.DISCORD, RetroGlyph.TWITCH, RetroGlyph.SIGNAL, RetroGlyph.REDDIT,
            RetroGlyph.SNAPCHAT, RetroGlyph.LINKEDIN, RetroGlyph.STEAM, RetroGlyph.NOTION,
        )
        assertTrue(RetroGlyph.entries.containsAll(newGlyphs))
    }
}
