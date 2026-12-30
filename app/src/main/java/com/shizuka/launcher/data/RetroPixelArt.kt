package com.shizuka.launcher.data

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * The four-tone Classic Mac OS / Linux rice palette used by pixel-art icons:
 * window black, bevel graphite, mid grey and paper white.
 *
 * Kept sorted from darkest to lightest so nearest-color lookup is a simple scan.
 * The values match [RetroTones] / [IconToneColors.Graphite].
 */
private val RetroPixelPalette = intArrayOf(
    0xFF161618.toInt(),
    0xFF4A4A52.toInt(),
    0xFF9A9AA2.toInt(),
    0xFFE5E5E5.toInt(),
)

/**
 * Converts any Android application icon into crisp, ordered-dithered 32x32 pixel art.
 *
 * Pipeline:
 *  1. Area-average downsample to [targetSize] x [targetSize] in premultiplied ARGB
 *     (keeping alpha coverage accurate instead of dropping pixels).
 *  2. Contrast-normalise the opaque luminance histogram (2nd..98th percentile) so
 *     washed-out plates and dark emblems both use the full four-tone range.
 *  3. Ordered 4x4 Bayer dithering between palette tones, while flat-colour regions
 *     (zero local variance in the source) snap cleanly to the nearest tone so plates
 *     and backgrounds never turn into checkerboard noise.
 *  4. Alpha is thresholded: pixels below 50% coverage (< 128) become fully transparent;
 *     quantized pixels are opaque palette colours.
 *
 * The returned [ImageBitmap] is meant to be drawn with `filterQuality = FilterQuality.None`
 * so every source pixel stays a hard, square block when scaled (for example to 56.dp).
 */
fun Bitmap.toRetroPixelArt(targetSize: Int = 32): ImageBitmap {
    require(targetSize > 0) { "targetSize must be positive, was $targetSize" }

    val sourcePixels = IntArray(width * height)
    getPixels(sourcePixels, 0, width, 0, 0, width, height)
    val tones = RetroPixelArt.fullFrameTones(sourcePixels, width, height, targetSize)
    val resultPixels = IntArray(tones.size) { index -> RetroTones.argb(tones[index]) }

    val output = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
    output.setPixels(resultPixels, 0, targetSize, 0, 0, targetSize, targetSize)
    return output.asImageBitmap()
}

/**
 * Pure-Kotlin pixel-art pipeline shared by the Android generator and JVM review tests.
 * All functions work on ARGB pixels and return tone indices:
 * 0 = transparent, 1 = INK, 2 = DARK, 3 = MID, 4 = LIGHT.
 */
object RetroPixelArt {

    const val ICON_SIZE = 32
    const val ALPHA_THRESHOLD = 128

    private const val ART_SIZE = 21
    private const val ART_X = 5
    private const val ART_Y = 5

    /** Tone luma stops of the reference palette (Rec. 601 on [RetroTones]). */
    private const val INK_LUMA = 22.2f
    private const val DARK_LUMA = 74.9f
    private const val MID_LUMA = 154.9f
    private const val LIGHT_LUMA = 229.0f

    /** Normalised luminance thresholds between the four tones after stretch. */
    private const val TONE_T1 = 0.16f
    private const val TONE_T2 = 0.44f
    private const val TONE_T3 = 0.74f

    /** Pixels whose source footprint is flatter than this std-dev skip dithering. */
    private const val FLAT_STDDEV = 1.4f

    /** Max squared per-channel step while flood-filling a plate background. */
    private const val PLATE_STEP_SQ = 180

    /** Coarse RGB bucket count for cutting plate-coloured holes out of silhouettes. */
    private const val PLATE_BUCKETS = 512

    /** Bayer 4x4 ordered dithering matrix. */
    private val BAYER_4X4 = intArrayOf(
        0, 8, 2, 10,
        12, 4, 14, 6,
        3, 11, 1, 9,
        15, 7, 13, 5,
    )

    class DownsampleResult(
        val pixels: IntArray,
        val lumaVariance: FloatArray,
        val size: Int,
    )

    // ---------------------------------------------------------------------------------
    // Downsampling
    // ---------------------------------------------------------------------------------

    /**
     * Area-weighted downscale in premultiplied alpha. Returns straight ARGB pixels plus
     * the per-pixel luma variance of the source footprint (used to keep flat plates clean).
     */
    fun downsampleDetailed(
        source: IntArray,
        srcWidth: Int,
        srcHeight: Int,
        dstWidth: Int,
        dstHeight: Int,
    ): DownsampleResult {
        require(srcWidth > 0 && srcHeight > 0 && dstWidth > 0 && dstHeight > 0)
        val dst = IntArray(dstWidth * dstHeight)
        val variance = FloatArray(dstWidth * dstHeight)
        val scaleX = srcWidth.toFloat() / dstWidth
        val scaleY = srcHeight.toFloat() / dstHeight
        val cellArea = scaleX * scaleY

        for (dy in 0 until dstHeight) {
            val y0 = dy * scaleY
            val y1 = y0 + scaleY
            val sy0 = floor(y0).toInt().coerceIn(0, srcHeight - 1)
            val sy1 = ceil(y1).toInt().coerceIn(0, srcHeight)
            for (dx in 0 until dstWidth) {
                val x0 = dx * scaleX
                val x1 = x0 + scaleX
                val sx0 = floor(x0).toInt().coerceIn(0, srcWidth - 1)
                val sx1 = ceil(x1).toInt().coerceIn(0, srcWidth)

                var weightSum = 0f
                var alphaWeight = 0f
                var rSum = 0f
                var gSum = 0f
                var bSum = 0f
                var lumaSum = 0f
                var lumaSqSum = 0f

                for (sy in sy0 until sy1) {
                    val wy = min(sy + 1f, y1) - max(sy.toFloat(), y0)
                    if (wy <= 0f) continue
                    val row = sy * srcWidth
                    for (sx in sx0 until sx1) {
                        val wx = min(sx + 1f, x1) - max(sx.toFloat(), x0)
                        if (wx <= 0f) continue
                        val weight = wx * wy
                        weightSum += weight
                        val argb = source[row + sx]
                        val a = (argb ushr 24) and 0xFF
                        if (a == 0) continue
                        val alphaContribution = weight * (a / 255f)
                        val luma = lumaOf(argb)
                        alphaWeight += alphaContribution
                        rSum += redOf(argb) * alphaContribution
                        gSum += greenOf(argb) * alphaContribution
                        bSum += blueOf(argb) * alphaContribution
                        lumaSum += luma * alphaContribution
                        lumaSqSum += luma * luma * alphaContribution
                    }
                }

                val index = dy * dstWidth + dx
                if (alphaWeight <= 0f || weightSum <= 0f) {
                    dst[index] = 0
                    variance[index] = 0f
                    continue
                }
                val alpha = (alphaWeight / weightSum * 255f).toInt().coerceIn(0, 255)
                val r = (rSum / alphaWeight).toInt().coerceIn(0, 255)
                val g = (gSum / alphaWeight).toInt().coerceIn(0, 255)
                val b = (bSum / alphaWeight).toInt().coerceIn(0, 255)
                dst[index] = (alpha shl 24) or (r shl 16) or (g shl 8) or b
                val mean = lumaSum / alphaWeight
                val varianceValue = (lumaSqSum / alphaWeight) - mean * mean
                variance[index] = varianceValue.coerceAtLeast(0f)
            }
        }
        return DownsampleResult(dst, variance, dstWidth)
    }

    fun downsample(
        source: IntArray,
        srcWidth: Int,
        srcHeight: Int,
        dstWidth: Int,
        dstHeight: Int,
    ): IntArray = downsampleDetailed(source, srcWidth, srcHeight, dstWidth, dstHeight).pixels

    // ---------------------------------------------------------------------------------
    // Tone quantisation
    // ---------------------------------------------------------------------------------

    /**
     * Clean four-tone posterisation without dithering: contrast stretch plus nearest
     * palette tone, followed by a conservative single-pixel cleanup pass.
     */
    fun cleanTones(result: DownsampleResult, size: Int = result.size, alphaThreshold: Int = ALPHA_THRESHOLD): IntArray {
        val opaque = BooleanArray(result.pixels.size) { index ->
            ((result.pixels[index] ushr 24) and 0xFF) >= alphaThreshold
        }
        val normalised = normaliseLuma(result.pixels, opaque, size)
        val tones = IntArray(result.pixels.size)
        for (index in tones.indices) {
            if (!opaque[index]) continue
            tones[index] = toneForNormalised(normalised[index])
        }
        despeckle(tones, opaque, size)
        return tones
    }

    /**
     * Ordered Bayer dithering with contrast stretch. Flat source regions (plates,
     * solid shapes) snap to the closest tone; gradients/shading get a clean 4x4 pattern.
     */
    fun ditherTones(result: DownsampleResult, size: Int = result.size, alphaThreshold: Int = ALPHA_THRESHOLD): IntArray {
        val opaque = BooleanArray(result.pixels.size) { index ->
            ((result.pixels[index] ushr 24) and 0xFF) >= alphaThreshold
        }
        val normalised = normaliseLuma(result.pixels, opaque, size)
        val tones = IntArray(result.pixels.size)
        for (y in 0 until size) {
            for (x in 0 until size) {
                val index = y * size + x
                if (!opaque[index]) continue
                val value = normalised[index]
                val flat = sqrt(result.lumaVariance[index]) < FLAT_STDDEV
                tones[index] = if (flat) {
                    toneForNormalised(value)
                } else {
                    val threshold = (BAYER_4X4[(y and 3) * 4 + (x and 3)] + 0.5f) / 16f
                    // Spread the dither across the width of the active tone step.
                    val noise = (threshold - 0.5f) * 0.34f
                    toneForNormalised((value + noise).coerceIn(0f, 1f))
                }
            }
        }
        despeckle(tones, opaque, size)
        return tones
    }

    /** Full-frame dithered conversion used by `Bitmap.toRetroPixelArt`. */
    fun fullFrameTones(
        source: IntArray,
        srcWidth: Int,
        srcHeight: Int,
        targetSize: Int,
        alphaThreshold: Int = ALPHA_THRESHOLD,
    ): IntArray {
        val result = downsampleDetailed(source, srcWidth, srcHeight, targetSize, targetSize)
        return ditherTones(result, targetSize, alphaThreshold)
    }

    /** Full-frame clean posterisation (review helper). */
    fun fullFrameCleanTones(
        source: IntArray,
        srcWidth: Int,
        srcHeight: Int,
        targetSize: Int,
        alphaThreshold: Int = ALPHA_THRESHOLD,
    ): IntArray {
        val result = downsampleDetailed(source, srcWidth, srcHeight, targetSize, targetSize)
        return cleanTones(result, targetSize, alphaThreshold)
    }

    private fun normaliseLuma(pixels: IntArray, opaque: BooleanArray, size: Int): FloatArray {
        val count = size * size
        val rawLuma = FloatArray(count)
        val histogram = IntArray(256)
        var total = 0
        for (index in 0 until count) {
            if (!opaque[index]) continue
            val luma = lumaOf(pixels[index])
            rawLuma[index] = luma
            histogram[luma.toInt().coerceIn(0, 255)]++
            total++
        }
        val result = FloatArray(count)
        if (total == 0) return result
        val low = histogramPercentile(histogram, total, 0.02f)
        val high = histogramPercentile(histogram, total, 0.98f)
        val span = high - low
        if (span < 12f) {
            // Essentially flat icon: map its one luma directly to the palette.
            for (index in 0 until count) {
                if (!opaque[index]) continue
                val t = ((rawLuma[index] - INK_LUMA) / (LIGHT_LUMA - INK_LUMA)).coerceIn(0f, 1f)
                result[index] = t
            }
            return result
        }
        for (index in 0 until count) {
            if (!opaque[index]) continue
            result[index] = ((rawLuma[index] - low) / span).coerceIn(0f, 1f)
        }
        return result
    }

    private fun histogramPercentile(histogram: IntArray, total: Int, fraction: Float): Float {
        val target = (total * fraction).toInt().coerceIn(0, total - 1)
        var seen = 0
        for (luma in histogram.indices) {
            seen += histogram[luma]
            if (seen > target) return luma.toFloat()
        }
        return 255f
    }

    private fun toneForNormalised(value: Float): Int = when {
        value < TONE_T1 -> RetroTones.INK
        value < TONE_T2 -> RetroTones.DARK
        value < TONE_T3 -> RetroTones.MID
        else -> RetroTones.LIGHT
    }

    /**
     * Removes isolated single pixels (surrounded on all four sides by one identical
     * other tone) without eroding intentional 1px strokes.
     */
    private fun despeckle(tones: IntArray, opaque: BooleanArray, size: Int) {
        val source = tones.copyOf()
        for (y in 1 until size - 1) {
            for (x in 1 until size - 1) {
                val index = y * size + x
                if (!opaque[index]) continue
                val left = source[index - 1]
                if (left == 0 || left == source[index]) continue
                val right = source[index + 1]
                val up = source[index - size]
                val down = source[index + size]
                if (left == right && left == up && left == down) {
                    tones[index] = left
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------
    // Badge-framed icon styles (AUTO procedural / DITHER / SILHOUETTE)
    // ---------------------------------------------------------------------------------

    /**
     * Renders a real app icon into the shared rounded badge.
     *
     * @param dithered false for clean flat posterisation (AUTO), true for ordered
     * dithering (DITHER).
     * @return 32x32 tone indices including badge outline and drop shadow, or null when
     * the source is effectively empty.
     */
    fun renderIconTile(
        source: IntArray,
        srcWidth: Int,
        srcHeight: Int,
        dithered: Boolean,
    ): IntArray? {
        val innerW = RetroBadge.INNER_W
        val innerH = RetroBadge.INNER_H
        val ds = downsampleDetailed(source, srcWidth, srcHeight, innerW, innerH)
        val tones = if (dithered) ditherTones(ds, innerW) else cleanTones(ds, innerW)

        var opaqueCount = 0
        var lumaSum = 0f
        for (index in ds.pixels.indices) {
            if (((ds.pixels[index] ushr 24) and 0xFF) >= ALPHA_THRESHOLD) {
                opaqueCount++
                lumaSum += lumaOf(ds.pixels[index])
            }
        }
        if (opaqueCount < 6) return null
        val transparentFraction = 1f - opaqueCount.toFloat() / ds.pixels.size
        val meanLuma = lumaSum / opaqueCount
        // Black glyphs on a transparent canvas need a paper badge; everything else
        // (including full-bleed adaptive icons) sits on the dark tile.
        val paper = transparentFraction > 0.10f && meanLuma < 118f

        val canvas = PixelCanvas(RetroBadge.SIZE)
        val fill = RetroBadge.draw(canvas, paper)
        for (dy in 0 until innerH) {
            for (dx in 0 until innerW) {
                val tone = tones[dy * innerW + dx]
                if (tone == RetroTones.NONE) continue
                val x = RetroBadge.INNER_X + dx
                val y = RetroBadge.INNER_Y + dy
                // Keep the rounded outline intact: only overwrite actual inner fill pixels.
                if (canvas.get(x, y) == fill) canvas.set(x, y, tone)
            }
        }
        RetroBadge.finish(canvas)
        return canvas.pixels
    }

    // ---------------------------------------------------------------------------------
    // Silhouette extraction and rendering
    // ---------------------------------------------------------------------------------

    /** Foreground mask of a transparent-background layer (alpha >= threshold). */
    fun alphaMask(source: IntArray, width: Int, height: Int, threshold: Int = 100): BooleanArray {
        val mask = BooleanArray(width * height)
        for (index in mask.indices) {
            mask[index] = ((source[index] ushr 24) and 0xFF) >= threshold
        }
        return mask
    }

    /**
     * Extracts a foreground silhouette from an app icon bitmap.
     *
     * Full-bleed icons (and shapes with transparent corners) are seeded from their outer
     * rim; a conservative neighbour-similarity flood strips solid or gently graded plates
     * without leaking across anti-aliased edges. Plate-coloured counters (gear centres,
     * rings) are then punched out using coarse colour buckets. Icons that are themselves
     * a coloured logo on transparency (low alpha coverage) use their alpha shape directly.
     * Returns null when no plausible foreground is found.
     */
    fun extractSilhouetteMask(
        source: IntArray,
        width: Int,
        height: Int,
        alphaThreshold: Int = 100,
    ): BooleanArray? {
        val total = width * height
        val alpha = BooleanArray(total) { ((source[it] ushr 24) and 0xFF) >= alphaThreshold }
        var opaque = 0
        for (value in alpha) if (value) opaque++
        if (opaque < 8) return null

        var borderOpaque = 0
        var borderTotal = 0
        for (x in 0 until width) {
            borderTotal += 2
            if (alpha[x]) borderOpaque++
            if (alpha[(height - 1) * width + x]) borderOpaque++
        }
        for (y in 1 until height - 1) {
            borderTotal += 2
            if (alpha[y * width]) borderOpaque++
            if (alpha[y * width + width - 1]) borderOpaque++
        }
        val transparentBorder = borderTotal > 0 && borderOpaque.toFloat() / borderTotal < 0.55f
        val alphaCoverage = opaque.toFloat() / total

        // A logo drawn straight on transparency: its alpha shape is already the silhouette.
        if (transparentBorder && alphaCoverage < 0.40f) {
            return alpha.copyOf().also {
                removeSmallComponents(it, width, height, minArea = max(4, total / 800), connectivity8 = true)
            }.takeIf { mask -> mask.count { it } >= 8 }
        }

        val edgeOpaque = BooleanArray(total)
        if (transparentBorder) {
            for (y in 0 until height) {
                for (x in 0 until width) {
                    val index = y * width + x
                    if (!alpha[index]) continue
                    if (x == 0 || y == 0 || x == width - 1 || y == height - 1 ||
                        !alpha[index - 1] || !alpha[index + 1] ||
                        !alpha[index - width] || !alpha[index + width]
                    ) {
                        edgeOpaque[index] = true
                    }
                }
            }
        }

        val plate = BooleanArray(total)
        val queue = IntArray(total)
        var head = 0
        var tail = 0
        fun push(index: Int) {
            if (alpha[index] && !plate[index]) {
                plate[index] = true
                queue[tail++] = index
            }
        }
        if (transparentBorder) {
            for (index in 0 until total) if (edgeOpaque[index]) push(index)
        } else {
            for (x in 0 until width) {
                push(x)
                push((height - 1) * width + x)
            }
            for (y in 1 until height - 1) {
                push(y * width)
                push(y * width + width - 1)
            }
        }
        while (head < tail) {
            val index = queue[head++]
            val x = index % width
            val y = index / width
            val color = source[index]
            if (x > 0) {
                val next = index - 1
                if (visitPlate(next, color, source, alpha, plate)) queue[tail++] = next
            }
            if (x < width - 1) {
                val next = index + 1
                if (visitPlate(next, color, source, alpha, plate)) queue[tail++] = next
            }
            if (y > 0) {
                val next = index - width
                if (visitPlate(next, color, source, alpha, plate)) queue[tail++] = next
            }
            if (y < height - 1) {
                val next = index + width
                if (visitPlate(next, color, source, alpha, plate)) queue[tail++] = next
            }
        }

        // Coarse colour buckets of the plate remove enclosed plate-coloured holes.
        val plateBuckets = BooleanArray(PLATE_BUCKETS)
        for (index in 0 until total) {
            if (!plate[index]) continue
            plateBuckets[bucketOf(source[index])] = true
        }
        val foreground = BooleanArray(total) { index ->
            alpha[index] && !plate[index] && !plateBuckets[bucketOf(source[index])]
        }
        if (transparentBorder) {
            // Anti-aliased rim pixels left outside the flood belong to the badge edge,
            // not to the inner pictogram: drop components touching the transparent border.
            dropComponentsTouching(foreground, edgeOpaque, width, height)
        }

        val minForeground = max(8, total / 150)
        val coverage = foreground.count { it }.toFloat() / total
        if (foreground.count { it } < minForeground || coverage > 0.66f) {
            if (!transparentBorder) return null
            // Plate extraction was inconclusive; fall back to the alpha shape.
            foreground.fill(false)
            for (index in 0 until total) foreground[index] = alpha[index]
        }
        removeSmallComponents(foreground, width, height, minArea = max(4, total / 800), connectivity8 = true)
        return foreground.takeIf { mask -> mask.count { it } >= 8 }
    }

    private fun bucketOf(color: Int): Int =
        ((redOf(color) ushr 5) shl 6) or ((greenOf(color) ushr 5) shl 3) or (blueOf(color) ushr 5)

    private fun visitPlate(
        index: Int,
        color: Int,
        source: IntArray,
        alpha: BooleanArray,
        plate: BooleanArray,
    ): Boolean {
        if (!alpha[index] || plate[index]) return false
        val other = source[index]
        val dr = redOf(color) - redOf(other)
        val dg = greenOf(color) - greenOf(other)
        val db = blueOf(color) - blueOf(other)
        // Small per-step tolerance follows smooth gradients but stops at anti-aliased edges.
        if (dr * dr + dg * dg + db * db > PLATE_STEP_SQ) return false
        plate[index] = true
        return true
    }

    private fun dropComponentsTouching(
        mask: BooleanArray,
        seeds: BooleanArray,
        width: Int,
        height: Int,
    ) {
        val size = width * height
        val visited = BooleanArray(size)
        val queue = IntArray(size)
        for (start in 0 until size) {
            if (!mask[start] || visited[start]) continue
            var head = 0
            var tail = 0
            visited[start] = true
            queue[tail++] = start
            val component = ArrayList<Int>()
            var touchesEdge = false
            while (head < tail) {
                val index = queue[head++]
                component += index
                if (seeds[index]) touchesEdge = true
                val x = index % width
                val y = index / width
                if (x > 0) {
                    val next = index - 1
                    if (mask[next] && !visited[next]) { visited[next] = true; queue[tail++] = next }
                }
                if (x < width - 1) {
                    val next = index + 1
                    if (mask[next] && !visited[next]) { visited[next] = true; queue[tail++] = next }
                }
                if (y > 0) {
                    val next = index - width
                    if (mask[next] && !visited[next]) { visited[next] = true; queue[tail++] = next }
                }
                if (y < height - 1) {
                    val next = index + width
                    if (mask[next] && !visited[next]) { visited[next] = true; queue[tail++] = next }
                }
            }
            if (touchesEdge) {
                for (index in component) mask[index] = false
            }
        }
    }

    /**
     * Fits the mask bounding box into a 21x21 art square centred inside a PAPER badge
     * and draws the silhouette in INK.
     */
    fun renderSilhouetteTile(mask: BooleanArray, width: Int, height: Int): IntArray? {
        var minX = width
        var maxX = -1
        var minY = height
        var maxY = -1
        for (y in 0 until height) {
            for (x in 0 until width) {
                if (!mask[y * width + x]) continue
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
        }
        if (maxX < minX || maxY < minY) return null
        val boxW = maxX - minX + 1
        val boxH = maxY - minY + 1
        val side = max(boxW, boxH).toFloat() * 1.08f
        val centerX = (minX + maxX + 1) / 2f
        val centerY = (minY + maxY + 1) / 2f
        val srcX0 = centerX - side / 2f
        val srcY0 = centerY - side / 2f
        val step = side / ART_SIZE

        val art = BooleanArray(ART_SIZE * ART_SIZE)
        for (ay in 0 until ART_SIZE) {
            for (ax in 0 until ART_SIZE) {
                val fx0 = srcX0 + ax * step
                val fx1 = fx0 + step
                val fy0 = srcY0 + ay * step
                val fy1 = fy0 + step
                val sx0 = floor(fx0).toInt().coerceAtLeast(0)
                val sx1 = ceil(fx1).toInt().coerceAtMost(width)
                val sy0 = floor(fy0).toInt().coerceAtLeast(0)
                val sy1 = ceil(fy1).toInt().coerceAtMost(height)
                var covered = 0f
                for (sy in sy0 until sy1) {
                    val wy = min(sy + 1f, fy1) - max(sy.toFloat(), fy0)
                    if (wy <= 0f) continue
                    for (sx in sx0 until sx1) {
                        val wx = min(sx + 1f, fx1) - max(sx.toFloat(), fx0)
                        if (wx <= 0f) continue
                        if (mask[sy * width + sx]) covered += wx * wy
                    }
                }
                if (covered / (step * step) >= 0.40f) art[ay * ART_SIZE + ax] = true
            }
        }
        removeSmallComponents(art, ART_SIZE, ART_SIZE, minArea = 3, connectivity8 = true)
        val artCount = art.count { it }
        if (artCount < 5) return null

        val canvas = PixelCanvas(RetroBadge.SIZE)
        RetroBadge.draw(canvas, paper = true)
        for (ay in 0 until ART_SIZE) {
            for (ax in 0 until ART_SIZE) {
                if (!art[ay * ART_SIZE + ax]) continue
                val x = ART_X + ax
                val y = ART_Y + ay
                if (canvas.get(x, y) != RetroTones.INK) canvas.set(x, y, RetroTones.INK)
            }
        }
        RetroBadge.finish(canvas)
        return canvas.pixels
    }

    private fun removeSmallComponents(
        mask: BooleanArray,
        width: Int,
        height: Int,
        minArea: Int,
        connectivity8: Boolean,
    ) {
        val size = width * height
        val visited = BooleanArray(size)
        val component = IntArray(size)
        val queue = IntArray(size)
        for (start in 0 until size) {
            if (!mask[start] || visited[start]) continue
            var head = 0
            var tail = 0
            visited[start] = true
            queue[tail++] = start
            var count = 0
            while (head < tail) {
                val index = queue[head++]
                component[count++] = index
                val x = index % width
                val y = index / width
                for (dy in -1..1) {
                    for (dx in -1..1) {
                        if (dx == 0 && dy == 0) continue
                        if (!connectivity8 && dx != 0 && dy != 0) continue
                        val nx = x + dx
                        val ny = y + dy
                        if (nx !in 0 until width || ny !in 0 until height) continue
                        val next = ny * width + nx
                        if (!mask[next] || visited[next]) continue
                        visited[next] = true
                        queue[tail++] = next
                    }
                }
            }
            if (count < minArea) {
                for (i in 0 until count) mask[component[i]] = false
            }
        }
    }

    // ---------------------------------------------------------------------------------
    // Bit helpers (pure, no android.graphics.Color calls so JVM tests can run)
    // ---------------------------------------------------------------------------------

    private fun redOf(color: Int): Int = (color ushr 16) and 0xFF
    private fun greenOf(color: Int): Int = (color ushr 8) and 0xFF
    private fun blueOf(color: Int): Int = color and 0xFF

    private fun lumaOf(color: Int): Float =
        0.299f * redOf(color) + 0.587f * greenOf(color) + 0.114f * blueOf(color)
}
