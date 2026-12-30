package com.shizuka.launcher.data

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The four-tone Classic Mac OS / Linux rice palette used by every generated icon.
 * Kept free of Android imports so the whole generator can be rendered and reviewed
 * in plain JVM unit tests (see GlyphSheetTest) as well as on a device.
 */
object RetroTones {
    const val NONE = 0
    const val INK = 1    // #161618  outlines, shadows, cut-outs
    const val DARK = 2   // #4A4A52  bevel shading / deep fill
    const val MID = 3    // #9A9AA2  secondary strokes
    const val LIGHT = 4  // #E5E5E5  primary strokes

    fun argb(tone: Int): Int = when (tone) {
        INK -> 0xFF161618.toInt()
        DARK -> 0xFF4A4A52.toInt()
        MID -> 0xFF9A9AA2.toInt()
        LIGHT -> 0xFFE5E5E5.toInt()
        else -> 0
    }
}

/**
 * Shared rounded-square badge frame used by every generated icon so glyphs,
 * procedural icons, silhouettes and monograms read as one family.
 *
 * Geometry on the 32x32 grid:
 *  - INK 1px outline at (2, 2) 27x27, radius 5;
 *  - inner fill at (3, 3) 25x25, radius 4 (art area 5..25 after a 2px safe margin);
 *  - 1px INK drop shadow pushed toward the bottom-right in [finish].
 */
object RetroBadge {
    const val SIZE = 32
    const val TILE_X = 2
    const val TILE_Y = 2
    const val TILE_W = 27
    const val TILE_H = 27
    const val TILE_RADIUS = 5
    const val INNER_X = 3
    const val INNER_Y = 3
    const val INNER_W = 25
    const val INNER_H = 25
    const val INNER_RADIUS = 4

    /** Paints the badge outline and fill, returning the inner fill tone. */
    fun draw(canvas: PixelCanvas, paper: Boolean): Int {
        val fill = if (paper) RetroTones.LIGHT else RetroTones.DARK
        canvas.fillRoundRect(TILE_X, TILE_Y, TILE_W, TILE_H, TILE_RADIUS, RetroTones.INK)
        canvas.fillRoundRect(INNER_X, INNER_Y, INNER_W, INNER_H, INNER_RADIUS, fill)
        return fill
    }

    /** Adds the shared hard diagonal drop shadow. Call after the artwork is drawn. */
    fun finish(canvas: PixelCanvas) {
        canvas.addDropShadow(RetroTones.INK, extrude = false)
    }
}

/**
 * A tiny tone-indexed pixel raster with hard-edged, non anti-aliased drawing primitives.
 *
 * Coordinates address pixel cells: (0, 0) is the top-left pixel and (size - 1, size - 1)
 * is the bottom-right one. A stroke of thickness 2 paints the pixel under the cursor plus
 * the one to the right/below it, which keeps hand-authored art easy to reason about.
 */
class PixelCanvas(val size: Int = 32) {

    /** Tone index per pixel, row-major: 0 transparent, 1 INK .. 4 LIGHT. */
    val pixels = IntArray(size * size)

    fun get(x: Int, y: Int): Int =
        if (x in 0 until size && y in 0 until size) pixels[y * size + x] else RetroTones.NONE

    fun set(x: Int, y: Int, tone: Int) {
        if (x in 0 until size && y in 0 until size) {
            pixels[y * size + x] = tone
        }
    }

    fun clear() = pixels.fill(RetroTones.NONE)

    fun copy(): PixelCanvas {
        val clone = PixelCanvas(size)
        pixels.copyInto(clone.pixels)
        return clone
    }

    private fun stamp(x: Int, y: Int, tone: Int, thickness: Int) {
        val start = -((thickness - 1) / 2)
        for (dy in 0 until thickness) {
            for (dx in 0 until thickness) {
                set(x + start + dx, y + start + dy, tone)
            }
        }
    }

    fun fillRect(x: Int, y: Int, w: Int, h: Int, tone: Int) {
        if (w <= 0 || h <= 0) return
        for (py in y until y + h) {
            for (px in x until x + w) set(px, py, tone)
        }
    }

    fun rect(x: Int, y: Int, w: Int, h: Int, tone: Int, thickness: Int = 2) {
        if (w <= 0 || h <= 0) return
        val t = thickness.coerceIn(1, min(w, h))
        fillRect(x, y, w, t, tone)
        fillRect(x, y + h - t, w, t, tone)
        fillRect(x, y, t, h, tone)
        fillRect(x + w - t, y, t, h, tone)
    }

    /** Filled rectangle with pixel-rounded corners. */
    fun fillRoundRect(x: Int, y: Int, w: Int, h: Int, radius: Int, tone: Int) {
        if (w <= 0 || h <= 0) return
        val r = radius.coerceIn(0, min(w, h) / 2)
        if (r == 0) {
            fillRect(x, y, w, h, tone)
            return
        }
        for (py in y until y + h) {
            for (px in x until x + w) {
                val dx: Float? = when {
                    px < x + r -> x + r - 0.5f - px
                    px >= x + w - r -> px - (x + w - r - 0.5f)
                    else -> null
                }
                val dy: Float? = when {
                    py < y + r -> y + r - 0.5f - py
                    py >= y + h - r -> py - (y + h - r - 0.5f)
                    else -> null
                }
                if (dx != null && dy != null && dx * dx + dy * dy > r * r) continue
                set(px, py, tone)
            }
        }
    }

    /** Rounded-rectangle outline (draws the filled shape, then erases the inside). */
    fun roundRect(x: Int, y: Int, w: Int, h: Int, radius: Int, tone: Int, thickness: Int = 2) {
        if (w <= 0 || h <= 0) return
        val t = thickness.coerceIn(1, min(w, h) / 2)
        fillRoundRect(x, y, w, h, radius, tone)
        fillRoundRect(
            x + t,
            y + t,
            w - t * 2,
            h - t * 2,
            (radius - t).coerceAtLeast(0),
            RetroTones.NONE,
        )
    }

    /** Bresenham line with a square brush. */
    fun line(x0: Int, y0: Int, x1: Int, y1: Int, tone: Int, thickness: Int = 2) {
        var x = x0
        var y = y0
        val dx = abs(x1 - x0)
        val sx = if (x0 < x1) 1 else -1
        val dy = -abs(y1 - y0)
        val sy = if (y0 < y1) 1 else -1
        var err = dx + dy
        while (true) {
            stamp(x, y, tone, thickness)
            if (x == x1 && y == y1) break
            val e2 = 2 * err
            if (e2 >= dy) {
                err += dy
                x += sx
            }
            if (e2 <= dx) {
                err += dx
                y += sy
            }
        }
    }

    fun path(tone: Int, thickness: Int = 2, vararg points: Pair<Int, Int>) {
        for (index in 0 until points.lastIndex) {
            val (x0, y0) = points[index]
            val (x1, y1) = points[index + 1]
            line(x0, y0, x1, y1, tone, thickness)
        }
    }

    fun fillCircle(cx: Float, cy: Float, r: Float, tone: Int) {
        val x0 = floor(cx - r - 1f).toInt()
        val x1 = ceil(cx + r + 1f).toInt()
        val y0 = floor(cy - r - 1f).toInt()
        val y1 = ceil(cy + r + 1f).toInt()
        for (y in y0..y1) {
            for (x in x0..x1) {
                if (hypot(x - cx, y - cy) <= r + 0.35f) set(x, y, tone)
            }
        }
    }

    fun circle(cx: Float, cy: Float, r: Float, tone: Int, thickness: Int = 2) {
        val band = thickness / 2f - 0.05f
        val reach = r + band + 1.5f
        val x0 = floor(cx - reach).toInt()
        val x1 = ceil(cx + reach).toInt()
        val y0 = floor(cy - reach).toInt()
        val y1 = ceil(cy + reach).toInt()
        for (y in y0..y1) {
            for (x in x0..x1) {
                if (abs(hypot(x - cx, y - cy) - r) <= band) set(x, y, tone)
            }
        }
    }

    fun fillEllipse(cx: Float, cy: Float, rx: Float, ry: Float, tone: Int) {
        if (rx <= 0f || ry <= 0f) return
        val x0 = floor(cx - rx - 1f).toInt()
        val x1 = ceil(cx + rx + 1f).toInt()
        val y0 = floor(cy - ry - 1f).toInt()
        val y1 = ceil(cy + ry + 1f).toInt()
        val tolerance = 0.35f / min(rx, ry)
        for (y in y0..y1) {
            for (x in x0..x1) {
                val nx = (x - cx) / rx
                val ny = (y - cy) / ry
                if (nx * nx + ny * ny <= 1f + tolerance) set(x, y, tone)
            }
        }
    }

    fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float, tone: Int, thickness: Int = 2) {
        if (rx <= 0f || ry <= 0f) return
        val band = thickness / 2f - 0.05f
        val x0 = floor(cx - rx - 2f).toInt()
        val x1 = ceil(cx + rx + 2f).toInt()
        val y0 = floor(cy - ry - 2f).toInt()
        val y1 = ceil(cy + ry + 2f).toInt()
        for (y in y0..y1) {
            for (x in x0..x1) {
                val nx = (x - cx) / rx
                val ny = (y - cy) / ry
                val distance = abs(hypot(nx, ny) - 1f) * min(rx, ry)
                if (distance <= band) set(x, y, tone)
            }
        }
    }

    /**
     * Circular arc drawn clockwise from [startDeg] to [endDeg] (screen degrees:
     * 0 = right, 90 = down, 180 = left, 270 = up).
     */
    fun arc(
        cx: Float,
        cy: Float,
        r: Float,
        startDeg: Float,
        endDeg: Float,
        tone: Int,
        thickness: Int = 2,
    ) {
        var start = startDeg
        var sweep = endDeg - startDeg
        if (sweep < 0f) {
            start = endDeg
            sweep = -sweep
        }
        val fullCircle = sweep >= 359.9f
        sweep %= 360f
        val band = thickness / 2f - 0.05f
        val reach = r + band + 1.5f
        val x0 = floor(cx - reach).toInt()
        val x1 = ceil(cx + reach).toInt()
        val y0 = floor(cy - reach).toInt()
        val y1 = ceil(cy + reach).toInt()
        for (y in y0..y1) {
            for (x in x0..x1) {
                val dx = x - cx
                val dy = y - cy
                if (abs(hypot(dx, dy) - r) > band) continue
                if (fullCircle) {
                    set(x, y, tone)
                    continue
                }
                val angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                var rel = (angle - start) % 360f
                if (rel < 0f) rel += 360f
                // Endpoints belong to the arc even when rounding lands just outside.
                if (rel <= sweep || rel >= 360f - 1.5f) set(x, y, tone)
            }
        }
    }

    /** Scanline even-odd polygon fill. Vertex coordinates are pixel centres. */
    fun fillPoly(tone: Int, vararg points: Pair<Int, Int>) {
        if (points.size < 3) return
        var minY = Int.MAX_VALUE
        var maxY = Int.MIN_VALUE
        for ((_, y) in points) {
            if (y < minY) minY = y
            if (y > maxY) maxY = y
        }
        for (y in minY..maxY) {
            val crossings = ArrayList<Float>(4)
            val scan = y + 0.5f
            for (index in points.indices) {
                val (x1, y1) = points[index]
                val (x2, y2) = points[(index + 1) % points.size]
                if (y1 == y2) continue
                if ((y1 <= scan && y2 > scan) || (y2 <= scan && y1 > scan)) {
                    val t = (scan - y1) / (y2 - y1)
                    crossings.add(x1 + t * (x2 - x1))
                }
            }
            crossings.sort()
            var index = 0
            while (index + 1 < crossings.size) {
                val left = crossings[index]
                val right = crossings[index + 1]
                var px = ceil(left - 0.5f).toInt()
                while (px + 0.5f <= right) {
                    set(px, y, tone)
                    px++
                }
                index += 2
            }
        }
    }

    /** Ear-clipping-free convex/star helper: connects points with straight strokes. */
    fun poly(tone: Int, thickness: Int = 2, vararg points: Pair<Int, Int>) {
        path(tone, thickness, *points, points.first())
    }

    /**
     * Replaces every opaque pixel with [tone] where a shape sits (used to cleanly punch
     * holes or re-tint regions). Not a flood fill: it simply overwrites inside [polygon]
     * or via the other primitives, which callers invoke directly.
     */

    /**
     * Adds a hard 1px pixel drop shadow: every transparent pixel directly below, right or
     * below-right of an opaque pixel becomes [tone]. This is what makes white line-art
     * readable on bright live wallpapers without anti-aliasing.
     */
    fun addDropShadow(tone: Int = RetroTones.INK, extrude: Boolean = true) {
        val source = pixels.copyOf()
        fun opaque(x: Int, y: Int): Boolean {
            if (x !in 0 until size || y !in 0 until size) return false
            return source[y * size + x] != RetroTones.NONE
        }

        for (y in 0 until size) {
            for (x in 0 until size) {
                if (source[y * size + x] != RetroTones.NONE) continue
                val shadow = (x > 0 && y > 0 && opaque(x - 1, y - 1)) ||
                    (extrude && ((x > 0 && opaque(x - 1, y)) || (y > 0 && opaque(x, y - 1))))
                if (shadow) pixels[y * size + x] = tone
            }
        }
    }

    /** List of (x, y) coordinates of every non-transparent pixel, in reading order. */
    fun opaquePoints(): List<Pair<Int, Int>> {
        val result = ArrayList<Pair<Int, Int>>()
        for (y in 0 until size) {
            for (x in 0 until size) {
                if (pixels[y * size + x] != RetroTones.NONE) result.add(x to y)
            }
        }
        return result
    }

    fun toArgb(): IntArray = IntArray(pixels.size) { index -> RetroTones.argb(pixels[index]) }

    companion object {
        /** Helper for radial layouts (gears, rays): integer point on a circle. */
        fun polar(cx: Float, cy: Float, radius: Float, degrees: Float): Pair<Int, Int> {
            val radians = Math.toRadians(degrees.toDouble())
            return (cx + radius * cos(radians)).roundToInt() to
                (cy + radius * sin(radians)).roundToInt()
        }
    }
}
