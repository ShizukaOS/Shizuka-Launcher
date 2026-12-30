package com.shizuka.launcher.data

/**
 * Four-tone palette used when rasterising a [PixelCanvas] to ARGB pixels.
 * The Graphite instance is the default Classic Mac / Linux rice palette.
 */
data class IconToneColors(
    val ink: Int,
    val dark: Int,
    val mid: Int,
    val light: Int,
) {
    fun argb(tone: Int): Int = when (tone) {
        RetroTones.INK -> ink
        RetroTones.DARK -> dark
        RetroTones.MID -> mid
        RetroTones.LIGHT -> light
        else -> 0
    }

    val cacheKey: String
        get() = "%08x%08x%08x%08x".format(ink, dark, mid, light)

    companion object {
        val Graphite = IconToneColors(
            ink = 0xFF161618.toInt(),
            dark = 0xFF4A4A52.toInt(),
            mid = 0xFF9A9AA2.toInt(),
            light = 0xFFE5E5E5.toInt(),
        )
    }
}

/** Maps tone indices (0..4) to ARGB colours using [colors]. */
fun PixelCanvas.toArgb(colors: IconToneColors): IntArray =
    IntArray(pixels.size) { index -> colors.argb(pixels[index]) }
