package com.shizuka.launcher.data

import java.util.Locale

/**
 * Hand-drawn 32x32 pixel-art glyphs for the most common Android apps.
 *
 * Every glyph sits on the shared rounded badge from [RetroBadge] so the launcher
 * icons read as one coherent set: INK outline, DARK or paper LIGHT tile, chunky
 * filled pictograms in LIGHT / MID / DARK / INK and one hard diagonal drop shadow.
 */
enum class RetroGlyph {
    TERMINAL, FILES, BROWSER, CAMERA, SETTINGS,
    PHONE, MESSAGES, CONTACTS, MAIL, CLOCK,
    CALENDAR, CALCULATOR, MUSIC, MAPS, WEATHER,
    NOTES, STORE, PLAY_STORE, YOUTUBE, CHROME,
    FIREFOX, TELEGRAM, WHATSAPP, VK, INSTAGRAM,
    TIKTOK, GALLERY, ARCHIVE, SHIELD, SHIZUKU,
    VPN, HOME, RADIO, SEARCH, KEYBOARD,
    SEND, SAFE, LIVEBOOT, SIM, PINTEREST,
    CODE, CONTROLS, DISCORD, TWITCH, SIGNAL, REDDIT,
    SNAPCHAT, LINKEDIN, STEAM, NOTION,
}

object RetroGlyphLibrary {

    const val VERSION = 5

    private const val SIZE = 32
    private val INK = RetroTones.INK
    private val DARK = RetroTones.DARK
    private val MID = RetroTones.MID
    private val LIGHT = RetroTones.LIGHT

    /** Renders the fallback monogram badge for [packageName] / [label]. */
    fun renderMonogram(packageName: String, label: String, shadow: Boolean = true): PixelCanvas {
        val canvas = PixelCanvas(SIZE)
        val variant = (stableHash(packageName) and 0x7fffffff) % 3
        val letter = PixelFont.monogramLetter(label, fallback = packageName.ifEmpty { "?" })
            .toString()
        when (variant) {
            0 -> {
                // Dark badge, bright letter with a mid-tone pixel shadow.
                RetroBadge.draw(canvas, paper = false)
                PixelFont.drawText(canvas, letter, 9, 6, MID, scale = 3)
                PixelFont.drawText(canvas, letter, 8, 5, LIGHT, scale = 3)
            }
            1 -> {
                // Paper badge, ink letter with a mid-tone pixel shadow.
                RetroBadge.draw(canvas, paper = true)
                PixelFont.drawText(canvas, letter, 9, 6, MID, scale = 3)
                PixelFont.drawText(canvas, letter, 8, 5, INK, scale = 3)
            }
            else -> {
                // Mid-tone accent badge with a bold ink letter.
                canvas.fillRoundRect(
                    RetroBadge.TILE_X,
                    RetroBadge.TILE_Y,
                    RetroBadge.TILE_W,
                    RetroBadge.TILE_H,
                    RetroBadge.TILE_RADIUS,
                    INK,
                )
                canvas.fillRoundRect(
                    RetroBadge.INNER_X,
                    RetroBadge.INNER_Y,
                    RetroBadge.INNER_W,
                    RetroBadge.INNER_H,
                    RetroBadge.INNER_RADIUS,
                    MID,
                )
                PixelFont.drawText(canvas, letter, 9, 6, DARK, scale = 3)
                PixelFont.drawText(canvas, letter, 8, 5, INK, scale = 3)
            }
        }
        if (shadow) RetroBadge.finish(canvas)
        return canvas
    }

    private fun stableHash(text: String): Int {
        var hash = 0x811c9dc5.toInt()
        for (char in text) {
            hash = hash xor char.code
            hash *= 0x01000193
        }
        return hash
    }

    /** Renders [glyph] including the shared pixel shadow into a fresh canvas. */
    fun render(glyph: RetroGlyph, shadow: Boolean = true): PixelCanvas {
        val canvas = PixelCanvas(SIZE)
        draw(canvas, glyph)
        if (shadow) RetroBadge.finish(canvas)
        return canvas
    }

    /** Draws the raw glyph (no shadow) on [canvas], clearing it first. */
    fun draw(canvas: PixelCanvas, glyph: RetroGlyph) {
        canvas.clear()
        when (glyph) {
            RetroGlyph.TERMINAL -> drawTerminal(canvas)
            RetroGlyph.FILES -> drawFolder(canvas)
            RetroGlyph.BROWSER -> drawGlobe(canvas)
            RetroGlyph.CAMERA -> drawCamera(canvas)
            RetroGlyph.SETTINGS -> drawGear(canvas)
            RetroGlyph.PHONE -> drawPhone(canvas)
            RetroGlyph.MESSAGES -> drawMessages(canvas)
            RetroGlyph.CONTACTS -> drawContacts(canvas)
            RetroGlyph.MAIL -> drawMail(canvas)
            RetroGlyph.CLOCK -> drawClock(canvas)
            RetroGlyph.CALENDAR -> drawCalendar(canvas)
            RetroGlyph.CALCULATOR -> drawCalculator(canvas)
            RetroGlyph.MUSIC -> drawMusic(canvas)
            RetroGlyph.MAPS -> drawMaps(canvas)
            RetroGlyph.WEATHER -> drawWeather(canvas)
            RetroGlyph.NOTES -> drawNotes(canvas)
            RetroGlyph.STORE -> drawStore(canvas)
            RetroGlyph.PLAY_STORE -> drawPlayStore(canvas)
            RetroGlyph.YOUTUBE -> drawYoutube(canvas)
            RetroGlyph.CHROME -> drawChrome(canvas)
            RetroGlyph.FIREFOX -> drawFirefox(canvas)
            RetroGlyph.TELEGRAM -> drawTelegram(canvas)
            RetroGlyph.WHATSAPP -> drawWhatsapp(canvas)
            RetroGlyph.VK -> drawVk(canvas)
            RetroGlyph.INSTAGRAM -> drawInstagram(canvas)
            RetroGlyph.TIKTOK -> drawTiktok(canvas)
            RetroGlyph.GALLERY -> drawGallery(canvas)
            RetroGlyph.ARCHIVE -> drawArchive(canvas)
            RetroGlyph.SHIELD -> drawShield(canvas)
            RetroGlyph.SHIZUKU -> drawShizuku(canvas)
            RetroGlyph.VPN -> drawVpn(canvas)
            RetroGlyph.HOME -> drawHome(canvas)
            RetroGlyph.RADIO -> drawRadio(canvas)
            RetroGlyph.SEARCH -> drawSearch(canvas)
            RetroGlyph.KEYBOARD -> drawKeyboard(canvas)
            RetroGlyph.SEND -> drawSend(canvas)
            RetroGlyph.SAFE -> drawSafe(canvas)
            RetroGlyph.LIVEBOOT -> drawLiveboot(canvas)
            RetroGlyph.SIM -> drawSim(canvas)
            RetroGlyph.PINTEREST -> drawPinterest(canvas)
            RetroGlyph.CODE -> drawCode(canvas)
            RetroGlyph.CONTROLS -> drawControls(canvas)
            RetroGlyph.DISCORD -> drawDiscord(canvas)
            RetroGlyph.TWITCH -> drawTwitch(canvas)
            RetroGlyph.SIGNAL -> drawSignal(canvas)
            RetroGlyph.REDDIT -> drawReddit(canvas)
            RetroGlyph.SNAPCHAT -> drawSnapchat(canvas)
            RetroGlyph.LINKEDIN -> drawLinkedin(canvas)
            RetroGlyph.STEAM -> drawSteam(canvas)
            RetroGlyph.NOTION -> drawNotion(canvas)
        }
    }

    // ---------------------------------------------------------------------------------
    // Glyph artwork
    // ---------------------------------------------------------------------------------

    private fun drawTerminal(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        c.path(LIGHT, 3, 9 to 8, 15 to 15, 9 to 22)
        c.fillRect(18, 20, 7, 3, LIGHT)
    }

    private fun drawFolder(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        c.fillPoly(LIGHT, 5 to 11, 5 to 8, 9 to 8, 12 to 11)
        c.fillRoundRect(4, 11, 22, 13, 2, LIGHT)
        c.fillRect(7, 17, 16, 1, MID)
        c.fillRect(8, 20, 6, 2, MID)
    }

    private fun drawGlobe(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        c.fillCircle(15f, 15f, 9.5f, LIGHT)
        c.fillRect(6, 15, 19, 1, INK)
        c.fillRect(7, 11, 17, 1, INK)
        c.fillRect(7, 19, 17, 1, INK)
        c.ellipse(15f, 15f, 4.2f, 9.5f, INK, 1)
        c.fillCircle(10.5f, 13f, 2.0f, MID)
        c.fillCircle(19.5f, 18f, 2.4f, MID)
    }

    private fun drawCamera(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        c.fillRoundRect(4, 11, 22, 13, 2, LIGHT)
        c.fillPoly(LIGHT, 10 to 11, 12 to 7, 18 to 7, 20 to 11)
        c.fillRect(22, 13, 3, 2, MID)
        c.fillCircle(15f, 17f, 5.2f, INK)
        c.fillCircle(15f, 17f, 3.5f, MID)
        c.fillCircle(15f, 17f, 1.7f, INK)
        c.fillRect(13, 15, 2, 1, LIGHT)
    }

    private fun drawGear(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        val teeth = 8
        val step = 360f / teeth
        val outer = 10.6f
        val root = 7.9f
        val toothHalf = 10.5f
        val rootHalf = 16.5f
        val points = ArrayList<Pair<Int, Int>>(teeth * 4)
        for (index in 0 until teeth) {
            val center = index * step - 90f
            points += PixelCanvas.polar(15f, 15f, root, center - rootHalf)
            points += PixelCanvas.polar(15f, 15f, outer, center - toothHalf)
            points += PixelCanvas.polar(15f, 15f, outer, center + toothHalf)
            points += PixelCanvas.polar(15f, 15f, root, center + rootHalf)
        }
        c.fillPoly(LIGHT, *points.toTypedArray())
        c.fillCircle(15f, 15f, 4.2f, INK)
        c.fillCircle(15f, 15f, 2.0f, MID)
    }

    private fun drawPhone(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        // Curved receiver bridge between the two handset cups.
        for (step in 0..24) {
            val t = step / 24f
            val u = 1f - t
            val x = u * u * 9f + 2f * u * t * 24f + t * t * 22f
            val y = u * u * 9f + 2f * u * t * 5f + t * t * 22f
            c.fillCircle(x, y, 3.0f, LIGHT)
        }
        c.fillRoundRect(5, 5, 9, 9, 3, LIGHT)
        c.fillRoundRect(18, 18, 9, 9, 3, LIGHT)
        c.fillRect(8, 8, 3, 3, DARK)
        c.fillRect(21, 21, 3, 3, DARK)
    }

    private fun drawMessages(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        c.fillRoundRect(4, 6, 23, 16, 5, LIGHT)
        c.fillPoly(LIGHT, 8 to 20, 8 to 26, 15 to 21)
        c.fillCircle(10f, 14f, 1.7f, INK)
        c.fillCircle(15f, 14f, 1.7f, INK)
        c.fillCircle(20f, 14f, 1.7f, INK)
    }

    private fun drawContacts(c: PixelCanvas) {
        RetroBadge.draw(c, paper = true)
        c.fillCircle(15f, 11f, 4.8f, INK)
        c.fillRoundRect(5, 18, 20, 9, 4, INK)
    }

    private fun drawMail(c: PixelCanvas) {
        RetroBadge.draw(c, paper = true)
        c.fillRoundRect(4, 8, 22, 16, 2, INK)
        c.path(LIGHT, 2, 5 to 9, 15 to 17, 25 to 9)
        c.line(5, 21, 11, 17, MID, 1)
        c.line(25, 21, 19, 17, MID, 1)
    }

    private fun drawClock(c: PixelCanvas) {
        RetroBadge.draw(c, paper = true)
        c.fillCircle(15f, 15f, 10f, INK)
        c.fillCircle(15f, 15f, 8f, LIGHT)
        c.fillRect(14, 8, 2, 2, INK)
        c.fillRect(14, 20, 2, 2, INK)
        c.fillRect(8, 14, 2, 2, INK)
        c.fillRect(20, 14, 2, 2, INK)
        c.fillRect(14, 10, 2, 5, INK)
        c.fillRect(15, 14, 4, 2, INK)
        c.fillCircle(15f, 15f, 1.6f, INK)
    }

    private fun drawCalendar(c: PixelCanvas) {
        RetroBadge.draw(c, paper = true)
        c.fillRect(9, 4, 2, 4, INK)
        c.fillRect(19, 4, 2, 4, INK)
        c.fillRoundRect(5, 7, 20, 5, 1, INK)
        for (row in 0 until 3) {
            for (column in 0 until 4) {
                val tone = if (row == 1 && column == 2) MID else INK
                c.fillRect(7 + column * 5, 14 + row * 4, 2, 2, tone)
            }
        }
    }

    private fun drawCalculator(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        c.fillRoundRect(6, 4, 18, 22, 2, LIGHT)
        c.fillRect(8, 6, 14, 5, INK)
        c.fillRect(10, 8, 6, 2, MID)
        for (row in 0 until 3) {
            for (column in 0 until 3) {
                val tone = if (column == 2) MID else DARK
                c.fillRect(8 + column * 5, 13 + row * 4, 4, 3, tone)
            }
        }
    }

    private fun drawMusic(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        c.fillEllipse(9.5f, 21f, 4.2f, 3.2f, LIGHT)
        c.fillEllipse(20.5f, 19f, 4.2f, 3.2f, LIGHT)
        c.fillRect(12, 7, 2, 14, LIGHT)
        c.fillRect(23, 5, 2, 14, LIGHT)
        c.fillPoly(LIGHT, 12 to 7, 25 to 5, 25 to 11, 12 to 13)
    }

    private fun drawMaps(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        c.fillPoly(LIGHT, 4 to 9, 10 to 6, 20 to 9, 26 to 6, 26 to 22, 20 to 25, 10 to 22, 4 to 25)
        c.line(10, 7, 10, 22, INK, 1)
        c.line(20, 9, 20, 25, INK, 1)
        c.fillCircle(15f, 12f, 3.6f, INK)
        c.fillPoly(INK, 12 to 14, 18 to 14, 15 to 20)
        c.fillCircle(15f, 12f, 1.4f, MID)
    }

    private fun drawWeather(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        // Mid-tone sun peeking out behind a bright cloud with a hard shadow.
        c.fillCircle(9f, 9f, 3.2f, MID)
        c.fillRect(8, 3, 2, 2, MID)
        c.fillRect(3, 8, 2, 2, MID)
        c.fillRect(14, 8, 2, 2, MID)
        c.fillRect(4, 4, 2, 2, MID)
        drawCloud(c, MID, 1, 1)
        drawCloud(c, LIGHT, 0, 0)
        c.fillRect(9, 24, 2, 2, MID)
        c.fillRect(15, 24, 2, 2, MID)
        c.fillRect(21, 24, 2, 2, MID)
    }

    private fun drawCloud(c: PixelCanvas, tone: Int, dx: Int, dy: Int) {
        c.fillRoundRect(8 + dx, 15 + dy, 17, 7, 3, tone)
        c.fillCircle(12f + dx, 15f + dy, 4f, tone)
        c.fillCircle(18f + dx, 13.5f + dy, 4.4f, tone)
        c.fillCircle(22f + dx, 16f + dy, 3f, tone)
    }

    private fun drawNotes(c: PixelCanvas) {
        RetroBadge.draw(c, paper = true)
        c.fillPoly(DARK, 19 to 5, 25 to 11, 19 to 11)
        c.fillRect(8, 7, 7, 2, MID)
        c.fillRect(8, 13, 14, 2, INK)
        c.fillRect(8, 17, 16, 2, INK)
        c.fillRect(8, 21, 10, 2, INK)
    }

    private fun drawStore(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        c.arc(15f, 11f, 5f, 180f, 360f, LIGHT, 2)
        c.fillRoundRect(5, 11, 20, 15, 2, LIGHT)
        c.path(DARK, 2, 9 to 15, 12 to 18, 18 to 18, 21 to 15)
    }

    private fun drawPlayStore(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        // Clean two-tone Play triangle: bright body, shaded right tip.
        c.fillPoly(LIGHT, 7 to 5, 24 to 15, 7 to 25)
        c.fillPoly(MID, 16 to 10, 24 to 15, 16 to 20)
    }

    private fun drawYoutube(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        c.line(11, 9, 8, 5, LIGHT, 2)
        c.line(19, 9, 22, 5, LIGHT, 2)
        c.fillRoundRect(4, 9, 22, 16, 4, LIGHT)
        c.fillPoly(INK, 13 to 12, 21 to 17, 13 to 22)
    }

    private fun drawChrome(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        c.fillCircle(15f, 15f, 10f, LIGHT)
        for (angle in intArrayOf(90, 210, 330)) {
            val radians = Math.toRadians(angle.toDouble())
            val x0 = (15 + 5 * kotlin.math.cos(radians)).toInt()
            val y0 = (15 + 5 * kotlin.math.sin(radians)).toInt()
            val x1 = (15 + 9.5 * kotlin.math.cos(radians)).toInt()
            val y1 = (15 + 9.5 * kotlin.math.sin(radians)).toInt()
            c.line(x0, y0, x1, y1, INK, 1)
        }
        c.fillCircle(15f, 15f, 5.2f, INK)
        c.fillCircle(15f, 15f, 4.0f, MID)
        c.fillCircle(15f, 15f, 1.4f, LIGHT)
    }

    private fun drawFirefox(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        c.fillCircle(15f, 18f, 8f, LIGHT)
        c.fillPoly(LIGHT, 10 to 18, 12 to 11, 16 to 5, 20 to 10, 23 to 18)
        c.fillCircle(15f, 20f, 4.6f, MID)
        c.fillPoly(MID, 15 to 11, 19 to 17, 20 to 21, 11 to 21, 12 to 17)
        c.fillCircle(15f, 20f, 2.0f, INK)
    }

    private fun drawTelegram(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        c.fillPoly(LIGHT, 4 to 14, 26 to 5, 19 to 25, 14 to 17)
        c.fillPoly(MID, 26 to 5, 19 to 25, 14 to 17)
        c.line(14, 17, 26, 5, INK, 1)
    }

    private fun drawWhatsapp(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        c.fillCircle(15f, 14f, 9f, LIGHT)
        c.fillPoly(LIGHT, 8 to 19, 5 to 25, 14 to 22)
        // Small curved handset inside the speech bubble: round cups on a thin bar.
        for (step in 0..24) {
            val t = step / 24f
            val u = 1f - t
            val x = u * u * 11f + 2f * u * t * 21f + t * t * 17f
            val y = u * u * 10f + 2f * u * t * 8f + t * t * 17f
            c.fillCircle(x, y, 1.05f, INK)
        }
        c.fillRoundRect(9, 8, 5, 5, 2, INK)
        c.fillRoundRect(15, 15, 5, 5, 2, INK)
    }

    private fun drawVk(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        c.fillRoundRect(4, 6, 23, 19, 4, INK)
        c.fillRoundRect(5, 7, 21, 17, 3, MID)
        PixelFont.drawText(c, "VK", 6, 8, INK, scale = 2, spacing = 0)
    }

    private fun drawInstagram(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        c.fillRoundRect(4, 4, 23, 23, 6, LIGHT)
        c.fillRoundRect(7, 7, 17, 17, 4, DARK)
        c.fillCircle(15f, 15f, 4.6f, LIGHT)
        c.fillCircle(15f, 15f, 2.1f, INK)
        c.fillCircle(21f, 9f, 1.6f, LIGHT)
    }

    private fun drawTiktok(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        c.fillEllipse(10f, 22f, 4.4f, 3.6f, LIGHT)
        c.fillRect(12, 6, 3, 16, LIGHT)
        c.fillPoly(LIGHT, 15 to 6, 23 to 9, 23 to 16, 15 to 13)
    }

    private fun drawGallery(c: PixelCanvas) {
        RetroBadge.draw(c, paper = true)
        c.rect(5, 7, 20, 17, INK, 2)
        c.fillCircle(20f, 11f, 1.8f, MID)
        c.fillPoly(DARK, 7 to 21, 11 to 13, 15 to 18, 18 to 14, 22 to 21)
    }

    private fun drawArchive(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        c.fillRoundRect(4, 6, 22, 5, 1, LIGHT)
        c.fillRoundRect(6, 12, 18, 13, 2, LIGHT)
        c.fillRect(13, 15, 4, 3, INK)
    }

    private fun drawShield(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        c.fillPoly(LIGHT, 15 to 4, 25 to 8, 25 to 14, 22 to 20, 15 to 26, 8 to 20, 5 to 14, 5 to 8)
        c.fillPoly(MID, 15 to 4, 25 to 8, 25 to 14, 22 to 20, 15 to 26)
        c.fillCircle(15f, 13f, 2.4f, INK)
        c.fillRect(14, 14, 2, 5, INK)
    }

    private fun drawShizuku(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        c.fillCircle(8f, 24f, 2.6f, LIGHT)
        c.arc(8f, 24f, 8f, 270f, 360f, LIGHT, 3)
        c.arc(8f, 24f, 14f, 270f, 360f, LIGHT, 3)
        c.arc(8f, 24f, 19f, 270f, 360f, MID, 3)
    }

    private fun drawVpn(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        c.arc(15f, 14f, 5.5f, 180f, 360f, LIGHT, 3)
        c.fillRoundRect(6, 14, 19, 12, 2, LIGHT)
        c.fillCircle(15f, 18.5f, 2.2f, INK)
        c.fillRect(14, 19, 2, 4, INK)
    }

    private fun drawHome(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        c.fillRect(19, 7, 3, 6, LIGHT)
        c.fillPoly(LIGHT, 5 to 15, 15 to 5, 25 to 15)
        c.fillRect(8, 15, 15, 11, LIGHT)
        c.fillRoundRect(13, 18, 5, 8, 1, INK)
        c.fillRect(16, 21, 1, 2, MID)
    }

    private fun drawRadio(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        c.line(21, 13, 25, 5, LIGHT, 2)
        c.fillRoundRect(4, 12, 22, 14, 2, LIGHT)
        c.fillCircle(10f, 19f, 3.8f, INK)
        c.fillCircle(10f, 19f, 2.0f, MID)
        c.fillRect(16, 15, 8, 2, INK)
        c.fillRect(16, 19, 6, 2, INK)
        c.fillCircle(21.5f, 22.5f, 1.4f, INK)
    }

    private fun drawSearch(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        c.fillCircle(14f, 14f, 8f, LIGHT)
        c.fillCircle(14f, 14f, 5.2f, DARK)
        c.line(19, 19, 25, 25, LIGHT, 3)
    }

    private fun drawKeyboard(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        c.fillRoundRect(4, 8, 22, 16, 2, LIGHT)
        for (column in 0 until 6) {
            c.fillRect(6 + column * 3, 11, 2, 2, INK)
            c.fillRect(6 + column * 3, 15, 2, 2, INK)
        }
        c.fillRect(10, 19, 10, 2, INK)
    }

    private fun drawSend(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        c.fillPoly(LIGHT, 15 to 4, 24 to 13, 18 to 13, 18 to 20, 12 to 20, 12 to 13, 6 to 13)
        c.fillRoundRect(5, 23, 20, 4, 1, MID)
    }

    private fun drawSafe(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        c.fillRoundRect(5, 4, 22, 22, 3, LIGHT)
        c.fillRoundRect(8, 7, 16, 16, 2, DARK)
        c.fillCircle(13f, 15f, 4.6f, LIGHT)
        c.fillCircle(13f, 15f, 3.1f, INK)
        c.fillCircle(13f, 15f, 1.3f, LIGHT)
        c.fillRoundRect(20, 11, 3, 9, 1, LIGHT)
    }

    private fun drawLiveboot(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        c.fillRoundRect(4, 5, 22, 21, 3, LIGHT)
        c.fillRoundRect(6, 9, 18, 15, 1, INK)
        c.fillRect(7, 6, 2, 2, INK)
        c.fillRect(10, 6, 2, 2, INK)
        c.fillRect(8, 11, 8, 2, LIGHT)
        c.fillRect(8, 15, 12, 2, MID)
        c.fillRect(8, 19, 9, 2, LIGHT)
    }

    private fun drawSim(c: PixelCanvas) {
        RetroBadge.draw(c, paper = true)
        c.fillPoly(INK, 6 to 5, 16 to 5, 24 to 12, 24 to 26, 6 to 26)
        c.fillRoundRect(11, 13, 9, 8, 1, MID)
        c.fillRect(15, 13, 1, 8, INK)
        c.fillRect(11, 16, 9, 1, INK)
    }

    private fun drawPinterest(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        c.fillCircle(15f, 15f, 9.5f, LIGHT)
        PixelFont.drawText(c, "P", 10, 8, INK, scale = 2)
    }

    private fun drawCode(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        c.path(LIGHT, 3, 12 to 9, 6 to 15, 12 to 21)
        c.path(LIGHT, 3, 18 to 9, 24 to 15, 18 to 21)
        c.line(19, 8, 11, 22, MID, 2)
    }

    private fun drawControls(c: PixelCanvas) {
        RetroBadge.draw(c, paper = true)
        // Three horizontal sliders: chunky ink knobs with a mid-tone centre.
        val rows = intArrayOf(10, 16, 22)
        val knobs = intArrayOf(17, 9, 14)
        for (index in rows.indices) {
            val y = rows[index]
            c.fillRect(7, y, 16, 2, INK)
            val x = knobs[index]
            c.fillRect(x, y - 2, 4, 6, INK)
            c.fillRect(x + 1, y, 2, 2, MID)
        }
    }

    private fun drawDiscord(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        // Clyde: rounded controller face with wings, two eyes and a wide mouth.
        c.fillRoundRect(5, 8, 22, 16, 7, LIGHT)
        c.fillPoly(LIGHT, 7 to 20, 4 to 26, 11 to 23)
        c.fillPoly(LIGHT, 25 to 20, 28 to 26, 21 to 23)
        c.fillCircle(12f, 15f, 2.4f, INK)
        c.fillCircle(20f, 15f, 2.4f, INK)
        c.path(INK, 2, 11 to 20, 16 to 22, 21 to 20)
    }

    private fun drawTwitch(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        // Glitch speech bubble: blocky light outline, dark inset and two eye bars.
        c.fillPoly(
            LIGHT,
            5 to 6, 26 to 6, 26 to 20, 20 to 20, 20 to 25,
            15 to 25, 15 to 20, 5 to 20,
        )
        c.fillPoly(
            DARK,
            8 to 9, 23 to 9, 23 to 17, 18 to 17, 18 to 22,
            17 to 22, 17 to 17, 8 to 17,
        )
        c.fillRect(11, 11, 2, 5, LIGHT)
        c.fillRect(16, 11, 2, 5, LIGHT)
    }

    private fun drawSignal(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        // Speech bubble with a padlock keyhole.
        c.fillRoundRect(5, 7, 22, 17, 6, MID)
        c.fillRoundRect(5, 6, 22, 17, 6, LIGHT)
        c.fillPoly(LIGHT, 9 to 21, 9 to 26, 15 to 21)
        c.fillRect(14, 9, 4, 3, INK)
        c.fillRoundRect(13, 11, 6, 6, 1, INK)
        c.fillRect(15, 13, 2, 2, LIGHT)
    }

    private fun drawReddit(c: PixelCanvas) {
        RetroBadge.draw(c, paper = true)
        // Snoo: antenna, ears, ink head, light eyes and a smile.
        c.line(16, 10, 16, 6, INK, 2)
        c.fillCircle(16f, 5.5f, 2f, INK)
        c.fillCircle(8f, 15f, 2.5f, INK)
        c.fillCircle(24f, 15f, 2.5f, INK)
        c.fillRoundRect(7, 10, 18, 14, 6, INK)
        c.fillCircle(12f, 16f, 2.2f, LIGHT)
        c.fillCircle(20f, 16f, 2.2f, LIGHT)
        c.path(LIGHT, 2, 11 to 20, 16 to 22, 21 to 20)
    }

    private fun drawSnapchat(c: PixelCanvas) {
        RetroBadge.draw(c, paper = true)
        // White ghost with ink outline, domed head and wavy hem.
        c.fillRoundRect(7, 6, 17, 17, 8, INK)
        c.fillRect(7, 15, 17, 7, INK)
        c.fillPoly(
            INK,
            7 to 21, 6 to 25, 10 to 23, 13 to 26, 16 to 23,
            19 to 26, 22 to 23, 25 to 25, 24 to 21,
        )
        c.fillRoundRect(9, 8, 13, 14, 6, LIGHT)
        c.fillRect(9, 15, 13, 6, LIGHT)
        c.fillPoly(
            LIGHT,
            9 to 21, 9 to 23, 11 to 22, 13 to 24, 16 to 22,
            19 to 24, 21 to 22, 23 to 23, 22 to 21,
        )
        c.fillCircle(13f, 14f, 1.4f, INK)
        c.fillCircle(19f, 14f, 1.4f, INK)
    }

    private fun drawLinkedin(c: PixelCanvas) {
        RetroBadge.draw(c, paper = true)
        // Ink tile with the light "in" monogram.
        c.fillRoundRect(5, 5, 21, 21, 3, INK)
        c.fillRect(9, 9, 3, 3, LIGHT)
        c.fillRect(9, 14, 3, 8, LIGHT)
        c.fillRect(15, 14, 3, 8, LIGHT)
        c.fillRect(17, 14, 4, 3, LIGHT)
        c.fillRect(21, 14, 3, 8, LIGHT)
    }

    private fun drawSteam(c: PixelCanvas) {
        RetroBadge.draw(c, paper = false)
        // Piston: large joint circle, connecting arm and small joint.
        c.line(10, 21, 19, 15, LIGHT, 4)
        c.fillCircle(20f, 13f, 6.5f, LIGHT)
        c.fillCircle(20f, 13f, 4.2f, DARK)
        c.fillCircle(20f, 13f, 2.2f, LIGHT)
        c.fillCircle(9f, 22f, 4.5f, LIGHT)
        c.fillCircle(9f, 22f, 2.2f, DARK)
    }

    private fun drawNotion(c: PixelCanvas) {
        RetroBadge.draw(c, paper = true)
        // Framed page with a bold N.
        c.fillRoundRect(5, 5, 21, 21, 3, INK)
        c.fillRoundRect(8, 8, 15, 15, 1, LIGHT)
        PixelFont.drawText(c, "N", 11, 9, INK, scale = 2)
    }

    // ---------------------------------------------------------------------------------
    // Package / label matching
    // ---------------------------------------------------------------------------------

    fun matchRetroGlyph(packageName: String?, label: String?): RetroGlyph? {
        val pkg = packageName?.lowercase(Locale.ROOT).orEmpty()
        if (pkg.isNotEmpty()) {
            matchPackage(pkg)?.let { return it }
        }
        val name = normalizeLabel(label.orEmpty())
        if (name.isNotEmpty()) {
            matchLabel(name)?.let { return it }
        }
        return null
    }

    private fun matchPackage(pkg: String): RetroGlyph? {
        fun has(vararg needles: String) = needles.any { pkg.contains(it) }

        if (has("com.termux", "jackpal.androidterm", "androidterminal", "nhterm")) return RetroGlyph.TERMINAL
        if (has("musically", "ugc.trill", "tiktok")) return RetroGlyph.TIKTOK
        if (has("youtube.music", "spotify", "music", "audio.player", "podcast")) return RetroGlyph.MUSIC
        if (has("youtube")) return RetroGlyph.YOUTUBE
        if (has("resukisu", "kernelsu", "ksunext", "com.sukisu", "magisk", "apatch", "superuser")) return RetroGlyph.SHIELD
        if (has("shizuku")) return RetroGlyph.SHIZUKU
        if (has("authenticator", "bitwarden", "onepassword", "keeper", "lastpass", "aegis", "password")) return RetroGlyph.SAFE
        if (has("googlequicksearchbox", "search", "google.android.google")) return RetroGlyph.SEARCH
        if (has("inputmethod", "gboard", "swiftkey", "keyboard")) return RetroGlyph.KEYBOARD
        if (has("localsend", "nearby.share", "share")) return RetroGlyph.SEND
        if (has("liveboot")) return RetroGlyph.LIVEBOOT
        if (has("com.android.stk", "simtoolkit", "sim.toolkit")) return RetroGlyph.SIM
        if (has("pinterest")) return RetroGlyph.PINTEREST
        if (has("opencode", "vscode", "code.editor", "acode", "termux.ide")) return RetroGlyph.CODE
        if (has("vpn", "wireguard", "openvpn", "outline", "clash")) return RetroGlyph.VPN
        if (has("zarchiver", "archiver", "winzip", "rar", "zip")) return RetroGlyph.ARCHIVE
        if (has("vending", "playstore", "com.play")) return RetroGlyph.PLAY_STORE
        if (has("ozon", "wildberries", "amazon", "ebay", "aliexpress", "shop", "store", "market")) return RetroGlyph.STORE
        if (has("sec.android.app.fm", "radio", "fm.player")) return RetroGlyph.RADIO
        if (has("com.android.chrome", "chrome", "chromium")) return RetroGlyph.CHROME
        if (has("mozilla", "firefox", "fennec")) return RetroGlyph.FIREFOX
        if (has("discord")) return RetroGlyph.DISCORD
        if (has("twitch")) return RetroGlyph.TWITCH
        if (has("signal", "thoughtcrime.securesms", "whispersystems")) return RetroGlyph.SIGNAL
        if (has("reddit")) return RetroGlyph.REDDIT
        if (has("snapchat")) return RetroGlyph.SNAPCHAT
        if (has("linkedin")) return RetroGlyph.LINKEDIN
        if (has("valvesoftware", "steam")) return RetroGlyph.STEAM
        if (has("notion")) return RetroGlyph.NOTION
        if (has("telegram")) return RetroGlyph.TELEGRAM
        if (has("whatsapp")) return RetroGlyph.WHATSAPP
        if (has("vkontakte", "com.vk.", "vk.messenger")) return RetroGlyph.VK
        if (has("instagram")) return RetroGlyph.INSTAGRAM
        if (has("gallery", "photos", "gallery3d")) return RetroGlyph.GALLERY
        if (has("settings")) return RetroGlyph.SETTINGS
        if (has("calendar")) return RetroGlyph.CALENDAR
        if (has("clock", "deskclock", "alarm")) return RetroGlyph.CLOCK
        if (has("calculator")) return RetroGlyph.CALCULATOR
        if (has("myfiles", "fileexplorer", "filemanager", "documentsui", "file.manager", "nbu.files", "files")) return RetroGlyph.FILES
        if (has("messaging", "mms", "sms")) return RetroGlyph.MESSAGES
        if (has("contacts", "people", "contact")) return RetroGlyph.CONTACTS
        if (has("dialer", "dialtacts", "phone", "telecom")) return RetroGlyph.PHONE
        if (has("gmail", "com.google.android.gm", "email", "mail", "outlook", "yandex.mail")) return RetroGlyph.MAIL
        if (has("maps", "yandexmaps", "navigator")) return RetroGlyph.MAPS
        if (has("weather", "daemonapp")) return RetroGlyph.WEATHER
        if (has("keep", "notes", "notepad")) return RetroGlyph.NOTES
        if (has("browser", "sbrowser", "opera", "brave", "duckduckgo", "vivaldi", "microsoft.emmx")) return RetroGlyph.BROWSER
        if (has("camera")) return RetroGlyph.CAMERA
        if (has("launcher")) return RetroGlyph.HOME
        return null
    }

    private fun normalizeLabel(label: String): String {
        val lower = label.lowercase(Locale.ROOT).replace('ё', 'е')
        val out = StringBuilder(lower.length)
        for (char in lower) {
            if (char.isLetterOrDigit()) out.append(char)
        }
        return out.toString()
    }

    private fun matchLabel(name: String): RetroGlyph? {
        fun has(vararg needles: String) = needles.any { name.contains(it) }

        if (has("терминал", "terminal", "termux", "консоль")) return RetroGlyph.TERMINAL
        if (has("тикток", "tiktok")) return RetroGlyph.TIKTOK
        if (has("youtube", "ютуб")) {
            return if (has("music", "музык")) RetroGlyph.MUSIC else RetroGlyph.YOUTUBE
        }
        if (has("музык", "music", "плеер", "player", "spotify", "spotify")) return RetroGlyph.MUSIC
        if (has("shizuku")) return RetroGlyph.SHIZUKU
        if (has("bakasu", "kernelsu", "magisk", "superuser", "root", "суперпользователь")) return RetroGlyph.SHIELD
        if (has("authenticator", "аутентификатор", "сейф", "safe", "парол", "password", "bitwarden")) return RetroGlyph.SAFE
        if (has("google", "гугл", "поиск", "search")) return RetroGlyph.SEARCH
        if (has("клавиатур", "keyboard", "gboard")) return RetroGlyph.KEYBOARD
        if (has("localsend", "поделиться", "отправ", "send")) return RetroGlyph.SEND
        if (has("liveboot")) return RetroGlyph.LIVEBOOT
        if (has("sim", "сим", "stk")) return RetroGlyph.SIM
        if (has("pinterest")) return RetroGlyph.PINTEREST
        if (has("opencode", "vscode", "код", "code")) return RetroGlyph.CODE
        if (has("vpn", "впн")) return RetroGlyph.VPN
        if (has("архив", "archive", "zarchiver", "zip", "rar")) return RetroGlyph.ARCHIVE
        if (has("playмаркет", "playmarket", "googleplay", "playstore", "playstore", "игровоймагазин", "appstore")) return RetroGlyph.PLAY_STORE
        if (has("магазин", "store", "shop", "ozon", "озон", "wildberries", "вайлдберриз", "amazon")) return RetroGlyph.STORE
        if (has("радио", "radio", "fm")) return RetroGlyph.RADIO
        if (has("chrome", "хром")) return RetroGlyph.CHROME
        if (has("firefox", "фаерфокс", "mozilla")) return RetroGlyph.FIREFOX
        if (has("discord", "дискорд")) return RetroGlyph.DISCORD
        if (has("twitch", "твич")) return RetroGlyph.TWITCH
        if (has("signal", "сигнал")) return RetroGlyph.SIGNAL
        if (has("reddit", "реддит")) return RetroGlyph.REDDIT
        if (has("snapchat", "снапчат")) return RetroGlyph.SNAPCHAT
        if (has("linkedin", "линкедин")) return RetroGlyph.LINKEDIN
        if (has("steam", "стим")) return RetroGlyph.STEAM
        if (has("notion", "ноушен")) return RetroGlyph.NOTION
        if (has("telegram", "телеграм")) return RetroGlyph.TELEGRAM
        if (has("whatsapp", "ватсап", "вотсап")) return RetroGlyph.WHATSAPP
        if (has("вконтакте", "vkontakte", "вк", "vk")) return RetroGlyph.VK
        if (has("instagram", "инстаграм")) return RetroGlyph.INSTAGRAM
        if (has("галере", "gallery", "фото", "photos")) return RetroGlyph.GALLERY
        if (has("настройк", "settings", "параметр")) return RetroGlyph.SETTINGS
        if (has("календар", "calendar")) return RetroGlyph.CALENDAR
        if (has("часы", "clock", "будильник", "alarm")) return RetroGlyph.CLOCK
        if (has("калькулятор", "calculator")) return RetroGlyph.CALCULATOR
        if (has("файл", "file", "проводник", "explorer")) return RetroGlyph.FILES
        if (has("сообщен", "messag", "sms", "mms")) return RetroGlyph.MESSAGES
        if (has("контакт", "contact", "people")) return RetroGlyph.CONTACTS
        if (has("телефон", "phone", "dialer", "звонк")) return RetroGlyph.PHONE
        if (has("почт", "mail", "email", "gmail", "outlook")) return RetroGlyph.MAIL
        if (has("карт", "map", "навигатор")) return RetroGlyph.MAPS
        if (has("погод", "weather")) return RetroGlyph.WEATHER
        if (has("заметк", "note", "keep", "блокнот")) return RetroGlyph.NOTES
        if (has("браузер", "browser", "интернет", "internet")) return RetroGlyph.BROWSER
        if (has("камер", "camera")) return RetroGlyph.CAMERA
        if (has("лаунчер", "launcher", "дом", "home")) return RetroGlyph.HOME
        return null
    }
}
