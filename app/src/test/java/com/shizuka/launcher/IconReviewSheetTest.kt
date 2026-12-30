package com.shizuka.launcher

import com.shizuka.launcher.data.IconToneColors
import com.shizuka.launcher.data.PixelCanvas
import com.shizuka.launcher.data.RetroGlyph
import com.shizuka.launcher.data.RetroGlyphLibrary
import com.shizuka.launcher.data.RetroPixelArt
import com.shizuka.launcher.data.RetroTones
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.GradientPaint
import java.awt.Graphics2D
import java.awt.Polygon
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.geom.Path2D
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/**
 * Renders synthetic Android-style app icons through the pure-Kotlin pixel-art pipeline
 * (AUTO, DITHER, SILHOUETTE) and across all launcher palettes so the procedural icon
 * output can be reviewed on a workstation without installing the APK.
 */
class IconReviewSheetTest {

    private data class Sample(val name: String, val pixels: IntArray)

    private val graphite = IconToneColors.Graphite

    private val palettes = listOf(
        "Graphite" to IconToneColors.Graphite,
        "Platinum" to IconToneColors(
            ink = 0xFF000000.toInt(),
            dark = 0xFF555555.toInt(),
            mid = 0xFF9A9AA2.toInt(),
            light = 0xFFFFFFFF.toInt(),
        ),
        "Amber" to IconToneColors(
            ink = 0xFF1A0F00.toInt(),
            dark = 0xFF7A4A00.toInt(),
            mid = 0xFFFF9A00.toInt(),
            light = 0xFFFFE0A0.toInt(),
        ),
        "Phosphor" to IconToneColors(
            ink = 0xFF041008.toInt(),
            dark = 0xFF1C6B3C.toInt(),
            mid = 0xFF4FCB7B.toInt(),
            light = 0xFFC8FFD8.toInt(),
        ),
    )

    // ---------------------------------------------------------------------------------
    // Synthetic icon factory
    // ---------------------------------------------------------------------------------

    private fun icon(name: String, draw: (Graphics2D) -> Unit): Sample {
        val image = BufferedImage(144, 144, BufferedImage.TYPE_INT_ARGB)
        val g = image.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
        g.color = Color(0, 0, 0, 0)
        g.fillRect(0, 0, 144, 144)
        draw(g)
        g.dispose()
        val pixels = IntArray(144 * 144)
        image.getRGB(0, 0, 144, 144, pixels, 0, 144)
        return Sample(name, pixels)
    }

    private fun gradient(g: Graphics2D, c1: Color, c2: Color, x1: Float = 0f, y1: Float = 0f, x2: Float = 144f, y2: Float = 144f) {
        g.paint = GradientPaint(x1, y1, c1, x2, y2, c2)
        g.fillRect(0, 0, 144, 144)
    }

    private fun gearPath(cx: Float, cy: Float, outer: Float, root: Float, teeth: Int): Path2D.Float {
        val path = Path2D.Float()
        val step = (Math.PI * 2 / teeth).toFloat()
        val toothHalf = step * 0.24f
        val rootHalf = step * 0.40f
        for (i in 0 until teeth) {
            val center = i * step - Math.PI.toFloat() / 2f
            fun point(radius: Float, angle: Float): Pair<Float, Float> =
                (cx + radius * kotlin.math.cos(angle)) to (cy + radius * kotlin.math.sin(angle))
            val p1 = point(root, center - rootHalf)
            val p2 = point(outer, center - toothHalf)
            val p3 = point(outer, center + toothHalf)
            val p4 = point(root, center + rootHalf)
            if (i == 0) path.moveTo(p1.first, p1.second) else path.lineTo(p1.first, p1.second)
            path.lineTo(p2.first, p2.second)
            path.lineTo(p3.first, p3.second)
            path.lineTo(p4.first, p4.second)
        }
        path.closePath()
        return path
    }

    private fun samples(): List<Sample> = listOf(
        icon("Chrome-like") { g ->
            gradient(g, Color(0xF4, 0xF4, 0xF4), Color(0xFF, 0xFF, 0xFF), 0f, 0f, 0f, 144f)
            g.stroke = BasicStroke(20f)
            g.color = Color(0xD9, 0x30, 0x25); g.drawArc(22, 22, 100, 100, 150, 120)
            g.color = Color(0xEA, 0xB0, 0x2A); g.drawArc(22, 22, 100, 100, 30, 120)
            g.color = Color(0x1E, 0x9E, 0x5A); g.drawArc(22, 22, 100, 100, -90, 120)
            g.color = Color(0x1A, 0x73, 0xE8)
            g.fill(Ellipse2D.Float(47f, 47f, 50f, 50f))
            g.color = Color(0x9A, 0xBF, 0xF5)
            g.fill(Ellipse2D.Float(55f, 55f, 34f, 34f))
        },
        icon("Settings gear") { g ->
            gradient(g, Color(0x64, 0xB5, 0xF6), Color(0x15, 0x65, 0xC0))
            g.color = Color(0xFA, 0xFA, 0xFA)
            g.fill(gearPath(72f, 72f, 52f, 38f, 8))
            g.color = Color(0x15, 0x65, 0xC0)
            g.fill(Ellipse2D.Float(54f, 54f, 36f, 36f))
        },
        icon("Legacy circle badge") { g ->
            g.color = Color(0xFF, 0xFF, 0xFF)
            g.fill(Ellipse2D.Float(8f, 8f, 128f, 128f))
            g.color = Color(0x12, 0x1C, 0x33)
            g.fill(RoundRectangle2D.Float(32f, 36f, 80f, 58f, 18f, 18f))
            val tail = Path2D.Float()
            tail.moveTo(52f, 90f); tail.lineTo(48f, 112f); tail.lineTo(72f, 92f); tail.closePath()
            g.fill(tail)
            g.color = Color(0xE6, 0xE6, 0xE6)
            g.fill(RoundRectangle2D.Float(42f, 52f, 60f, 8f, 4f, 4f))
            g.fill(RoundRectangle2D.Float(42f, 68f, 42f, 8f, 4f, 4f))
        },
        icon("Sunset photo") { g ->
            gradient(g, Color(0xFF, 0xC8, 0x6B), Color(0xFF, 0x76, 0x5C), 0f, 0f, 0f, 144f)
            g.color = Color(0xFF, 0xE9, 0x8A)
            g.fill(Ellipse2D.Float(84f, 26f, 40f, 40f))
            val hills = Path2D.Float()
            hills.moveTo(0f, 144f); hills.lineTo(0f, 98f); hills.lineTo(44f, 68f)
            hills.lineTo(90f, 105f); hills.lineTo(144f, 78f); hills.lineTo(144f, 144f); hills.closePath()
            g.color = Color(0x1B, 0x3B, 0x2F)
            g.fill(hills)
            g.color = Color(0x2C, 0x5E, 0x43)
            val hill2 = Path2D.Float()
            hill2.moveTo(0f, 144f); hill2.lineTo(0f, 116f); hill2.lineTo(66f, 92f)
            hill2.lineTo(120f, 122f); hill2.lineTo(144f, 108f); hill2.lineTo(144f, 144f); hill2.closePath()
            g.fill(hill2)
        },
        icon("Neon dark") { g ->
            gradient(g, Color(0x0C, 0x0C, 0x16), Color(0x1A, 0x10, 0x2E))
            val bolt = Polygon(
                intArrayOf(84, 46, 72, 62, 58, 66, 92, 42, 88, 74, 58, 80, 52, 102, 90, 68, 76, 72, 62, 100),
                intArrayOf(18, 18, 54, 54, 54, 54, 80, 80, 100, 100, 108, 108, 126, 126, 126, 126, 100, 100, 76, 76),
                20,
            )
            g.color = Color(0x3E, 0xF2, 0xFF)
            g.fill(bolt)
            g.stroke = BasicStroke(4f)
            g.color = Color(0xFF, 0x4F, 0xD8)
            g.draw(bolt)
        },
        icon("Light plate dark glyph") { g ->
            gradient(g, Color(0xFB, 0xFB, 0xFB), Color(0xE2, 0xE2, 0xE2))
            g.color = Color(0x1E, 0x1E, 0x22)
            g.fill(RoundRectangle2D.Float(28f, 42f, 88f, 64f, 14f, 14f))
            g.fill(Polygon(intArrayOf(52, 28, 68, 52), intArrayOf(44, 44, 30, 30, 44, 44), 3))
            g.color = Color(0xF2, 0xF2, 0xF2)
            g.fill(Ellipse2D.Float(52f, 54f, 40f, 40f))
            g.color = Color(0x1E, 0x1E, 0x22)
            g.fill(Ellipse2D.Float(62f, 64f, 20f, 20f))
        },
        icon("Dark plate light glyph") { g ->
            gradient(g, Color(0x2B, 0x2E, 0x38), Color(0x12, 0x14, 0x1A))
            g.color = Color(0xF0, 0xF0, 0xF0)
            g.fill(RoundRectangle2D.Float(26f, 46f, 92f, 62f, 8f, 8f))
            val flap = Path2D.Float()
            flap.moveTo(28f, 50f); flap.lineTo(72f, 82f); flap.lineTo(116f, 50f)
            flap.lineTo(116f, 60f); flap.lineTo(72f, 94f); flap.lineTo(28f, 60f); flap.closePath()
            g.color = Color(0x9A, 0x9A, 0xA2)
            g.fill(flap)
        },
        icon("Transparent black glyph") { g ->
            g.color = Color(0x11, 0x11, 0x11)
            g.fill(Ellipse2D.Float(36f, 30f, 72f, 72f))
            g.fill(RoundRectangle2D.Float(84f, 22f, 8f, 72f, 4f, 4f))
            g.fill(Ellipse2D.Float(66f, 78f, 32f, 24f))
            g.fill(RoundRectangle2D.Float(32f, 96f, 64f, 14f, 7f, 7f))
        },
        icon("Transparent white glyph") { g ->
            g.color = Color(0xFA, 0xFA, 0xFA)
            g.stroke = BasicStroke(14f)
            g.draw(Ellipse2D.Float(26f, 26f, 92f, 92f))
            val play = Polygon(intArrayOf(62, 92, 62), intArrayOf(48, 72, 96), 3)
            g.fill(play)
        },
        icon("Green chat") { g ->
            gradient(g, Color(0x2F, 0xE0, 0x7A), Color(0x0E, 0x9D, 0x58))
            g.color = Color(0xFA, 0xFA, 0xFA)
            g.fill(RoundRectangle2D.Float(26f, 34f, 92f, 64f, 22f, 22f))
            val tail = Path2D.Float()
            tail.moveTo(46f, 92f); tail.lineTo(38f, 116f); tail.lineTo(68f, 96f); tail.closePath()
            g.fill(tail)
            g.color = Color(0x1F, 0xA8, 0x62)
            for (i in 0 until 3) g.fill(Ellipse2D.Float(48f + i * 20f, 60f, 12f, 12f))
        },
        icon("Store bag") { g ->
            gradient(g, Color(0xFF, 0x7A, 0x59), Color(0xFF, 0x3D, 0x77))
            g.color = Color(0xFD, 0xFD, 0xFD)
            g.fill(RoundRectangle2D.Float(30f, 48f, 84f, 70f, 10f, 10f))
            g.stroke = BasicStroke(9f)
            g.draw(Ellipse2D.Float(50f, 20f, 44f, 56f))
            val fold = Path2D.Float()
            fold.moveTo(30f, 56f); fold.lineTo(72f, 82f); fold.lineTo(114f, 56f)
            fold.lineTo(114f, 66f); fold.lineTo(72f, 92f); fold.lineTo(30f, 66f); fold.closePath()
            g.color = Color(0xC9, 0xC9, 0xD2)
            g.fill(fold)
        },
        icon("Ring plate") { g ->
            gradient(g, Color(0xF2, 0xF2, 0xF2), Color(0xD8, 0xD8, 0xDD))
            g.color = Color(0x1C, 0x1C, 0x22)
            g.fill(Ellipse2D.Float(20f, 20f, 104f, 104f))
            g.color = Color(0xF0, 0xF0, 0xF0)
            g.fill(Ellipse2D.Float(48f, 48f, 48f, 48f))
        },
        icon("Map pin") { g ->
            gradient(g, Color(0xD9, 0xEC, 0xD5), Color(0xBF, 0xE0, 0xB8))
            g.color = Color(0xA9, 0xD6, 0xA0)
            g.fillRect(0, 0, 144, 52)
            g.color = Color(0x8F, 0xC9, 0x8A)
            g.fillRect(0, 84, 144, 60)
            g.color = Color(0xFF, 0xF8, 0xE6)
            g.fillRect(92, 0, 16, 144)
            g.fillRect(0, 62, 144, 12)
            val pin = Path2D.Float()
            pin.moveTo(72f, 126f)
            pin.curveTo(40f, 96f, 28f, 78f, 28f, 60f)
            pin.curveTo(28f, 36f, 48f, 18f, 72f, 18f)
            pin.curveTo(96f, 18f, 116f, 36f, 116f, 60f)
            pin.curveTo(116f, 78f, 104f, 96f, 72f, 126f)
            pin.closePath()
            g.color = Color(0xE5, 0x39, 0x35)
            g.fill(pin)
            g.color = Color(0xFF, 0xF1, 0xF1)
            g.fill(Ellipse2D.Float(57f, 45f, 30f, 30f))
        },
        icon("Gallery flower") { g ->
            gradient(g, Color(0xFF, 0xFF, 0xFF), Color(0xEC, 0xEC, 0xF2))
            val petalColors = listOf(
                Color(0xF2, 0x48, 0x4B), Color(0xFF, 0x9F, 0x1C), Color(0xFF, 0xD6, 0x2E),
                Color(0x34, 0xC7, 0x59), Color(0x32, 0x8A, 0xFF), Color(0xA5, 0x4C, 0xF5),
            )
            for (i in petalColors.indices) {
                val angle = i * Math.PI / 3
                val cx = 72f + 27f * kotlin.math.cos(angle).toFloat()
                val cy = 72f + 27f * kotlin.math.sin(angle).toFloat()
                g.color = petalColors[i]
                g.fill(Ellipse2D.Float(cx - 21f, cy - 21f, 42f, 42f))
            }
            g.color = Color(0xFF, 0xE4, 0x5C)
            g.fill(Ellipse2D.Float(56f, 56f, 32f, 32f))
            g.color = Color(0xFF, 0xFF, 0xFF)
            g.fill(Ellipse2D.Float(64f, 64f, 16f, 16f))
        },
        icon("Music note") { g ->
            gradient(g, Color(0xF5, 0x2B, 0x63), Color(0xA2, 0x14, 0x55))
            g.color = Color(0xFF, 0xFF, 0xFF)
            g.fill(Ellipse2D.Float(30f, 82f, 34f, 26f))
            g.fill(Ellipse2D.Float(80f, 72f, 34f, 26f))
            g.fillRect(54, 36, 10, 56)
            g.fillRect(100, 26, 10, 56)
            val beam = Polygon(intArrayOf(54, 110, 110, 54), intArrayOf(36, 26, 44, 54), 4)
            g.fill(beam)
        },
        icon("Camera lens") { g ->
            gradient(g, Color(0x4D, 0xD0, 0xC4), Color(0x0F, 0x8F, 0x8A))
            g.color = Color(0x13, 0x2A, 0x30)
            g.fill(RoundRectangle2D.Float(24f, 42f, 96f, 70f, 14f, 14f))
            g.fill(RoundRectangle2D.Float(50f, 28f, 44f, 22f, 6f, 6f))
            g.color = Color(0xD7, 0xF6, 0xF2)
            g.fill(Ellipse2D.Float(46f, 50f, 52f, 52f))
            g.color = Color(0x13, 0x2A, 0x30)
            g.fill(Ellipse2D.Float(57f, 61f, 30f, 30f))
            g.color = Color(0x77, 0xE8, 0xDC)
            g.fill(Ellipse2D.Float(65f, 69f, 14f, 14f))
            g.color = Color(0xFF, 0x6B, 0x6B)
            g.fill(Ellipse2D.Float(104f, 50f, 10f, 10f))
        },
    )

    // ---------------------------------------------------------------------------------
    // Sheets
    // ---------------------------------------------------------------------------------

    private fun renderStyleSheet(sampleList: List<Sample>, output: File) {
        val scale = 3
        val iconPx = 32 * scale
        val cellW = iconPx + 24
        val cellH = iconPx + 34
        val columns = 4
        val width = 24 + columns * cellW
        val height = 24 + sampleList.size * cellH
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        val g = image.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.color = Color(0x1F, 0x1F, 0x23)
        g.fillRect(0, 0, width, height)

        val titles = listOf("SOURCE", "AUTO", "DITHER", "SILHOUETTE")
        g.font = Font(Font.MONOSPACED, Font.BOLD, 12)
        g.color = Color(0xC8, 0xC8, 0xD0)
        for (col in 0 until columns) {
            g.drawString(titles[col], 28 + col * cellW, 16)
        }

        for ((row, sample) in sampleList.withIndex()) {
            val y = 26 + row * cellH
            g.color = Color(0xE5, 0xE5, 0xE5)
            g.font = Font(Font.MONOSPACED, Font.BOLD, 12)
            g.drawString(sample.name, 20, y + iconPx + 18)

            // Source preview at 3x via Java2D.
            val sourceImage = BufferedImage(144, 144, BufferedImage.TYPE_INT_ARGB)
            sourceImage.setRGB(0, 0, 144, 144, sample.pixels, 0, 144)
            g.color = when (row % 2) {
                0 -> Color(0x2A, 0x2E, 0x3A)
                else -> Color(0x3A, 0x32, 0x2E)
            }
            g.fillRect(20, y, iconPx + 8, iconPx + 8)
            g.drawImage(sourceImage, 24, y + 4, iconPx, iconPx, null)

            val auto = RetroPixelArt.renderIconTile(sample.pixels, 144, 144, dithered = false)
            val dither = RetroPixelArt.renderIconTile(sample.pixels, 144, 144, dithered = true)
            val mask = RetroPixelArt.extractSilhouetteMask(sample.pixels, 144, 144)
            val silhouette = mask?.let { RetroPixelArt.renderSilhouetteTile(it, 144, 144) }
            println("sample ${sample.name}: auto=${auto?.let { "ok" } ?: "null"} silhouetteMask=${mask?.count { it }} silhouette=${silhouette?.let { "ok" } ?: "null"}")

            val tiles = listOf(auto, dither, silhouette)
            for ((col, tile) in tiles.withIndex()) {
                val x = 24 + (col + 1) * cellW
                g.color = Color(0x2A, 0x2E, 0x3A)
                g.fillRect(x, y, iconPx + 8, iconPx + 8)
                if (tile == null) {
                    g.color = Color(0xFF, 0x5C, 0x5C)
                    g.drawString("null", x + 8, y + iconPx / 2)
                } else {
                    drawToneTile(g, tile, x + 4, y + 4, scale, graphite)
                }
            }
        }
        g.dispose()
        output.parentFile?.mkdirs()
        ImageIO.write(image, "png", output)
        assertTrue(output.length() > 0)
    }

    private fun drawToneTile(g: Graphics2D, tones: IntArray, x: Int, y: Int, scale: Int, palette: IconToneColors) {
        for (py in 0 until 32) {
            for (px in 0 until 32) {
                val argb = palette.argb(tones[py * 32 + px])
                if ((argb ushr 24) == 0) continue
                g.color = Color(argb, true)
                g.fillRect(x + px * scale, y + py * scale, scale, scale)
            }
        }
    }

    private fun renderPaletteSheet(samples: List<Sample>, output: File) {
        val scale = 3
        val iconPx = 32 * scale
        val cellW = iconPx + 18
        val cellH = iconPx + 34
        val columns = 9
        val width = 24 + columns * cellW
        val height = 44 + palettes.size * cellH
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        val g = image.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.color = Color(0x1F, 0x1F, 0x23)
        g.fillRect(0, 0, width, height)
        g.font = Font(Font.MONOSPACED, Font.BOLD, 12)
        g.color = Color(0xC8, 0xC8, 0xD0)
        val titles = listOf("TERMINAL", "CONTACTS", "AUTO", "DITHER", "SILHOUETTE", "MONO 1", "MONO 2", "MONO 3", "MONO 4")
        for (col in 0 until columns) g.drawString(titles[col], 28 + col * cellW, 16)

        val monogramPackages = findMonogramPackages()
        val sampleA = samples[1] // gear
        val sampleB = samples[10] // store bag
        val auto = RetroPixelArt.renderIconTile(sampleA.pixels, 144, 144, dithered = false)
        val dither = RetroPixelArt.renderIconTile(sampleB.pixels, 144, 144, dithered = true)
        val mask = RetroPixelArt.extractSilhouetteMask(sampleA.pixels, 144, 144)
        val silhouette = mask?.let { RetroPixelArt.renderSilhouetteTile(it, 144, 144) }

        for ((row, entry) in palettes.withIndex()) {
            val (name, palette) = entry
            val y = 44 + row * cellH
            g.color = Color(0x2A, 0x2E, 0x3A)
            g.fillRect(12, y - 6, width - 24, iconPx + 24)
            g.font = Font(Font.MONOSPACED, Font.BOLD, 12)
            g.color = Color(0xE5, 0xE5, 0xE5)
            g.drawString(name, 20, y + iconPx + 18)

            val tiles = ArrayList<IntArray?>()
            tiles += RetroGlyphLibrary.render(RetroGlyph.TERMINAL).pixels
            tiles += RetroGlyphLibrary.render(RetroGlyph.CONTACTS).pixels
            tiles += auto
            tiles += dither
            tiles += silhouette
            for (pkg in monogramPackages) {
                tiles += RetroGlyphLibrary.renderMonogram(pkg, pkg.substringAfterLast('.').uppercase()).pixels
            }
            for ((col, tile) in tiles.withIndex()) {
                val x = 20 + col * cellW
                if (tile != null) drawToneTile(g, tile, x, y, scale, palette)
            }
        }
        g.dispose()
        output.parentFile?.mkdirs()
        ImageIO.write(image, "png", output)
        assertTrue(output.length() > 0)
    }

    /** Finds package names hashing to all three monogram badge variants plus a fourth. */
    private fun findMonogramPackages(): List<String> {
        val result = ArrayList<String>()
        val seenVariants = HashSet<Int>()
        var index = 0
        while ((result.size < 4 || seenVariants.size < 3) && index < 500) {
            val pkg = "com.letter.app$index"
            val canvas = RetroGlyphLibrary.renderMonogram(pkg, "A", shadow = false)
            val variant = when (canvas.pixels[5 * 32 + 5]) {
                RetroTones.DARK -> 0
                RetroTones.LIGHT -> 1
                RetroTones.MID -> 2
                else -> -1
            }
            if (variant >= 0) {
                if (seenVariants.size < 3 && !seenVariants.contains(variant)) {
                    seenVariants += variant
                    result += pkg
                } else if (seenVariants.size >= 3 && result.size < 4) {
                    result += pkg
                }
            }
            index++
        }
        return result
    }

    private fun assertTileValid(tile: IntArray?, label: String) {
        assertNotNull("$label is null", tile)
        val pixels = tile!!
        assertEquals("$label size", 32 * 32, pixels.size)
        val allowed = setOf(0, RetroTones.INK, RetroTones.DARK, RetroTones.MID, RetroTones.LIGHT)
        assertTrue("$label uses foreign tones: ${pixels.toSet()}", pixels.all { it in allowed })
        assertTrue("$label is empty", pixels.any { it != 0 })
        for (i in 0 until 32) {
            assertEquals("$label top edge at $i", 0, pixels[i])
            assertEquals("$label bottom edge at $i", 0, pixels[31 * 32 + i])
            assertEquals("$label left edge at $i", 0, pixels[i * 32])
            assertEquals("$label right edge at $i", 0, pixels[i * 32 + 31])
        }
    }

    @Test
    fun renderStyleSheets() {
        val all = samples()
        renderStyleSheet(all.take(8), File("/tmp/opencode/icon_styles_1.png"))
        renderStyleSheet(all.drop(8), File("/tmp/opencode/icon_styles_2.png"))
        renderPaletteSheet(all, File("/tmp/opencode/icon_palettes.png"))
    }

    @Test
    fun syntheticIconsProduceValidDistinctStyles() {
        val all = samples()
        var autoDiffersFromDither = false
        for (sample in all) {
            val auto = RetroPixelArt.renderIconTile(sample.pixels, 144, 144, dithered = false)
            val dither = RetroPixelArt.renderIconTile(sample.pixels, 144, 144, dithered = true)
            assertTileValid(auto, "${sample.name} AUTO")
            assertTileValid(dither, "${sample.name} DITHER")
            if (!auto.contentEquals(dither)) autoDiffersFromDither = true

            val mask = RetroPixelArt.extractSilhouetteMask(sample.pixels, 144, 144)
            assertNotNull("${sample.name} silhouette mask", mask)
            val silhouette = RetroPixelArt.renderSilhouetteTile(mask!!, 144, 144)
            assertTileValid(silhouette, "${sample.name} SILHOUETTE")
            val silhouetteTones = silhouette!!.toSet()
            assertTrue(
                "${sample.name} silhouette must be monochrome paper/ink: $silhouetteTones",
                silhouetteTones.all { it == 0 || it == RetroTones.INK || it == RetroTones.LIGHT },
            )
        }
        assertTrue("DITHER should differ from AUTO on gradient icons", autoDiffersFromDither)

        // Transparent dark glyphs land on the paper badge; bright glyphs on the dark badge.
        val blackGlyph = all.first { it.name == "Transparent black glyph" }
        val whiteGlyph = all.first { it.name == "Transparent white glyph" }
        val blackTile = RetroPixelArt.renderIconTile(blackGlyph.pixels, 144, 144, dithered = false)!!
        val whiteTile = RetroPixelArt.renderIconTile(whiteGlyph.pixels, 144, 144, dithered = false)!!
        assertEquals("dark glyph badge fill", RetroTones.LIGHT, blackTile[4 * 32 + 4])
        assertEquals("light glyph badge fill", RetroTones.DARK, whiteTile[4 * 32 + 4])

        // Silhouette of a full-bleed plate with a hole (settings gear) keeps its counter.
        val gear = all.first { it.name == "Settings gear" }
        val gearMask = RetroPixelArt.extractSilhouetteMask(gear.pixels, 144, 144)!!
        assertTrue(gearMask[72 * 144 + 30]) // gear tooth ring
        assertTrue(!gearMask[72 * 144 + 72]) // centre hole removed
    }

    @Test
    fun alphaThresholdAndFullFrameContract() {
        // 3x3 -> 3x3 keeps alpha exact; alpha 127 must drop, alpha 128 must survive.
        val a127 = 0x7F00FF00.toInt()
        val a128 = 0x80FF0000.toInt()
        val pixels = intArrayOf(
            a127, a128, a127,
            a127, a127, a127,
            a127, a127, a127,
        )
        val ds = RetroPixelArt.downsampleDetailed(pixels, 3, 3, 3, 3)
        val clean = RetroPixelArt.cleanTones(ds, 3)
        assertEquals(RetroTones.NONE, clean[0])
        assertTrue(clean[1] != RetroTones.NONE)
        assertEquals(RetroTones.NONE, clean[2])

        // Full-frame conversion returns 32x32 fixed-palette tone indices.
        val srcW = 64
        val srcH = 64
        val source = IntArray(srcW * srcH) { index ->
            val x = index % srcW
            val y = index / srcW
            when {
                x < 12 -> 0x00000000
                else -> {
                    val shade = (x * 4 + y * 2).coerceIn(0, 255)
                    (0xFF shl 24) or (shade shl 16) or (shade shl 8) or shade
                }
            }
        }
        val full = RetroPixelArt.fullFrameTones(source, srcW, srcH, 32)
        assertEquals(32 * 32, full.size)
        assertTrue(full.all { it in 0..4 })
        assertTrue(full.any { it == RetroTones.NONE })
        assertTrue(full.toSet().size >= 3)
        assertEquals(0xFF161618.toInt(), RetroTones.argb(RetroTones.INK))
        assertEquals(0xFFE5E5E5.toInt(), RetroTones.argb(RetroTones.LIGHT))
        // Flat icon maps to exactly one tone without checkerboard noise.
        val flatSource = IntArray(32 * 32) { 0xFF202020.toInt() }
        val flatDs = RetroPixelArt.downsampleDetailed(flatSource, 32, 32, 16, 16)
        val flatDither = RetroPixelArt.ditherTones(flatDs, 16)
        assertEquals(1, flatDither.toSet().size)
    }

    @Test
    fun monogramsCoverVariantsPaletteAndMargins() {
        val packages = findMonogramPackages()
        assertEquals(4, packages.size)
        val fills = packages.map {
            RetroGlyphLibrary.renderMonogram(it, "A", shadow = false).pixels[5 * 32 + 5]
        }.toSet()
        assertTrue("variants missing: $fills", fills.containsAll(listOf(RetroTones.DARK, RetroTones.LIGHT, RetroTones.MID)))

        val allowed = setOf(0, RetroTones.INK, RetroTones.DARK, RetroTones.MID, RetroTones.LIGHT)
        for (pkg in packages) {
            val canvas = RetroGlyphLibrary.renderMonogram(pkg, "Shizuka")
            assertTrue(canvas.pixels.all { it in allowed })
            for (i in 0 until 32) {
                assertEquals(0, canvas.get(i, 0))
                assertEquals(0, canvas.get(i, 31))
                assertEquals(0, canvas.get(0, i))
                assertEquals(0, canvas.get(31, i))
            }
            val flat = RetroGlyphLibrary.renderMonogram(pkg, "Shizuka", shadow = false)
            assertTrue("shadow must add pixels", canvas.pixels.count { it != 0 } > flat.pixels.count { it != 0 })
        }
    }
}
