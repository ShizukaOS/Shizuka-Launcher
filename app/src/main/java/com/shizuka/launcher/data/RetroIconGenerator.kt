package com.shizuka.launcher.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Retro pixel-art icon generator.
 *
 * Priority:
 *  1. hand-drawn 32x32 glyph from [RetroGlyphLibrary] (instant, no Drawable load);
 *  2. procedural path from the real app icon, framed in the same rounded badge:
 *     - AUTO: clean four-tone posterisation preserving the real icon silhouette;
 *     - DITHER: ordered Bayer dithering with clean flat regions;
 *     - SILHOUETTE: monochrome/silhouette badge of the real icon's foreground;
 *  3. pixel-font monogram badge (never throws, always available).
 *
 * Every finished icon uses only the active four-tone palette plus transparency and
 * shares the same 27x27 rounded badge with a hard 1px INK drop shadow.
 */
class RetroIconGenerator {

    private val glyphCache = object : LruCache<String, ImageBitmap>(GLYPH_CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
    }

    /**
     * Returns an icon that needs no Drawable at all (glyph or, for [IconStyle.GLYPH],
     * a monogram). Returns null when the procedural path has to be used.
     */
    fun fastIcon(
        packageName: String,
        label: String,
        style: IconStyle,
        tones: IconToneColors,
    ): ImageBitmap? {
        if (style == IconStyle.SILHOUETTE || style == IconStyle.DITHER) return null
        val glyph = RetroGlyphLibrary.matchRetroGlyph(packageName, label)
        if (glyph != null) return glyphBitmap(glyph, tones)
        if (style == IconStyle.GLYPH) return monogramBitmap(packageName, label, tones)
        return null
    }

    fun generate(
        packageName: String,
        label: String,
        style: IconStyle,
        tones: IconToneColors,
        drawableProvider: () -> Drawable?,
    ): ImageBitmap {
        fastIcon(packageName, label, style, tones)?.let { return it }

        if (style != IconStyle.GLYPH) {
            val drawable = try {
                drawableProvider()
            } catch (_: Exception) {
                null
            }
            if (drawable != null) {
                try {
                    val tonePixels = when (style) {
                        IconStyle.DITHER -> renderProcedural(drawable, dithered = true)
                        IconStyle.SILHOUETTE -> renderSilhouette(drawable)
                        IconStyle.AUTO -> renderProcedural(drawable, dithered = false)
                        IconStyle.GLYPH -> null
                    }
                    if (tonePixels != null) return tonesToBitmap(tonePixels, tones)
                } catch (_: Exception) {
                    // Fall through to the guaranteed monogram fallback.
                }
            }
        }
        return monogramBitmap(packageName, label, tones)
    }

    fun monogramBitmap(packageName: String, label: String, tones: IconToneColors): ImageBitmap =
        canvasToBitmap(RetroGlyphLibrary.renderMonogram(packageName, label), tones)

    private fun glyphBitmap(glyph: RetroGlyph, tones: IconToneColors): ImageBitmap {
        val key = "glyph:${glyph.name}:${RetroGlyphLibrary.VERSION}:${tones.cacheKey}"
        glyphCache.get(key)?.let { return it }
        val bitmap = canvasToBitmap(RetroGlyphLibrary.render(glyph), tones)
        glyphCache.put(key, bitmap)
        return bitmap
    }

    // ---------------------------------------------------------------------------------
    // Procedural paths (AUTO clean / DITHER / SILHOUETTE)
    // ---------------------------------------------------------------------------------

    private fun renderProcedural(drawable: Drawable, dithered: Boolean): IntArray? {
        val pixels = renderSourcePixels(drawable) ?: return null
        return RetroPixelArt.renderIconTile(pixels, WORK, WORK, dithered)
    }

    private fun renderSilhouette(drawable: Drawable): IntArray? {
        if (drawable is AdaptiveIconDrawable) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val monoBitmap = renderLayerCropped(drawable.monochrome, ADAPTIVE, WORK)
                if (monoBitmap != null) {
                    val pixels = pixelsOf(monoBitmap)
                    val mask = RetroPixelArt.alphaMask(pixels, WORK, WORK)
                    if (mask.count { it } > 20) {
                        RetroPixelArt.renderSilhouetteTile(mask, WORK, WORK)?.let { return it }
                    }
                }
            }

            val fgBitmap = renderLayerCropped(drawable.foreground, ADAPTIVE, WORK)
            if (fgBitmap != null) {
                val pixels = pixelsOf(fgBitmap)
                val coverage = RetroPixelArt.alphaMask(pixels, WORK, WORK).count { it }.toFloat() / (WORK * WORK)
                if (coverage in 0.02f..0.72f) {
                    val mask = RetroPixelArt.alphaMask(pixels, WORK, WORK)
                    RetroPixelArt.renderSilhouetteTile(mask, WORK, WORK)?.let { return it }
                }
            }
        }

        val sourcePixels = renderSourcePixels(drawable) ?: return null
        val mask = RetroPixelArt.extractSilhouetteMask(sourcePixels, WORK, WORK) ?: return null
        return RetroPixelArt.renderSilhouetteTile(mask, WORK, WORK)
    }

    /** Renders the app icon at the adaptive visible viewport (or legacy fit-center). */
    private fun renderSourcePixels(drawable: Drawable): IntArray? {
        val bitmap = if (drawable is AdaptiveIconDrawable) {
            renderAdaptiveComposite(drawable) ?: renderLegacyFitCenter(drawable, WORK)
        } else {
            renderLegacyFitCenter(drawable, WORK)
        }
        return pixelsOf(bitmap)
    }

    private fun pixelsOf(bitmap: Bitmap): IntArray {
        try {
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            return pixels
        } finally {
            bitmap.recycle()
        }
    }

    /**
     * Composites adaptive background + foreground and keeps the central 72/108 visible
     * viewport (144x144 out of the 216x216 layer canvas).
     */
    private fun renderAdaptiveComposite(drawable: AdaptiveIconDrawable): Bitmap? {
        val background = drawable.background
        val foreground = drawable.foreground
        if (background == null && foreground == null) return null
        val bitmap = Bitmap.createBitmap(WORK, WORK, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val offset = -(ADAPTIVE - WORK) / 2f
        canvas.save()
        canvas.translate(offset, offset)
        drawLayer(canvas, background, ADAPTIVE)
        drawLayer(canvas, foreground, ADAPTIVE)
        canvas.restore()
        return bitmap
    }

    private fun renderLayerCropped(layer: Drawable?, layerSize: Int, cropSize: Int): Bitmap? {
        if (layer == null) return null
        val bitmap = Bitmap.createBitmap(cropSize, cropSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val offset = -(layerSize - cropSize) / 2f
        canvas.save()
        canvas.translate(offset, offset)
        drawLayer(canvas, layer, layerSize)
        canvas.restore()
        return bitmap
    }

    private fun drawLayer(canvas: Canvas, layer: Drawable?, size: Int) {
        if (layer == null) return
        val copy = layer.mutate()
        copy.setBounds(0, 0, size, size)
        copy.draw(canvas)
    }

    private fun renderLegacyFitCenter(drawable: Drawable, side: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val intrinsicW = drawable.intrinsicWidth.takeIf { it > 0 } ?: side
        val intrinsicH = drawable.intrinsicHeight.takeIf { it > 0 } ?: side
        val scale = min(side.toFloat() / intrinsicW, side.toFloat() / intrinsicH)
        val width = (intrinsicW * scale).roundToInt().coerceAtLeast(1)
        val height = (intrinsicH * scale).roundToInt().coerceAtLeast(1)
        val left = (side - width) / 2
        val top = (side - height) / 2
        val copy = drawable.mutate()
        copy.setBounds(left, top, left + width, top + height)
        copy.draw(canvas)
        return bitmap
    }

    companion object {
        const val VERSION = 3
        const val SIZE = 32
        private const val WORK = 144
        private const val ADAPTIVE = 216
        private const val GLYPH_CACHE_BYTES = 1024 * 1024

        fun canvasToBitmap(canvas: PixelCanvas, tones: IconToneColors): ImageBitmap {
            val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
            bitmap.setPixels(canvas.toArgb(tones), 0, SIZE, 0, 0, SIZE, SIZE)
            return bitmap.asImageBitmap()
        }

        /** Rasterises a 32x32 tone-index buffer (0..4) through the active palette. */
        fun tonesToBitmap(tonePixels: IntArray, tones: IconToneColors): ImageBitmap {
            require(tonePixels.size == SIZE * SIZE) { "Expected ${SIZE * SIZE} tone pixels" }
            val argb = IntArray(tonePixels.size) { index -> tones.argb(tonePixels[index]) }
            val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
            bitmap.setPixels(argb, 0, SIZE, 0, 0, SIZE, SIZE)
            return bitmap.asImageBitmap()
        }
    }
}
