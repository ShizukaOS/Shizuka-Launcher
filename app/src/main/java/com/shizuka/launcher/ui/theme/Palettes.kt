package com.shizuka.launcher.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.shizuka.launcher.data.IconToneColors
import com.shizuka.launcher.data.PaletteId

/**
 * Complete Classic Mac OS style colour set. Every surface stays flat and opaque.
 */
data class RetroPalette(
    val id: PaletteId,
    val panel: Color,
    val window: Color,
    val border: Color,
    val textPrimary: Color,
    val textMuted: Color,
    val bevelLight: Color,
    val bevelDark: Color,
    val textShadow: Color,
    val scrim: Color,
    val iconTones: IconToneColors,
    val lightSystemBars: Boolean = false,
)

object RetroPalettes {
    val Graphite = RetroPalette(
        id = PaletteId.GRAPHITE,
        panel = Color(0xFF1F1F23),
        window = Color(0xFF161618),
        border = Color(0xFF666666),
        textPrimary = Color(0xFFE5E5E5),
        textMuted = Color(0xFF9A9AA2),
        bevelLight = Color(0xFF4A4A52),
        bevelDark = Color(0xFF0D0D0F),
        textShadow = Color(0xE6000000),
        scrim = Color(0xB3000000),
        iconTones = IconToneColors.Graphite,
    )

    val Platinum = RetroPalette(
        id = PaletteId.PLATINUM,
        panel = Color(0xFFAAAAAA),
        window = Color(0xFFCCCCCC),
        border = Color(0xFF000000),
        textPrimary = Color(0xFF000000),
        textMuted = Color(0xFF404040),
        bevelLight = Color(0xFFF2F2F2),
        bevelDark = Color(0xFF555555),
        textShadow = Color(0xCCFFFFFF),
        scrim = Color(0x99000000),
        iconTones = IconToneColors(
            ink = 0xFF000000.toInt(),
            dark = 0xFF555555.toInt(),
            mid = 0xFF9A9AA2.toInt(),
            light = 0xFFFFFFFF.toInt(),
        ),
    )

    val Amber = RetroPalette(
        id = PaletteId.AMBER,
        panel = Color(0xFF241703),
        window = Color(0xFF140D00),
        border = Color(0xFF8A5A00),
        textPrimary = Color(0xFFFFB000),
        textMuted = Color(0xFFC77F00),
        bevelLight = Color(0xFF5A3A00),
        bevelDark = Color(0xFF000000),
        textShadow = Color(0xE6000000),
        scrim = Color(0xB3000000),
        iconTones = IconToneColors(
            ink = 0xFF1A0F00.toInt(),
            dark = 0xFF7A4A00.toInt(),
            mid = 0xFFFF9A00.toInt(),
            light = 0xFFFFE0A0.toInt(),
        ),
    )

    val Phosphor = RetroPalette(
        id = PaletteId.PHOSPHOR,
        panel = Color(0xFF0B1F12),
        window = Color(0xFF05100A),
        border = Color(0xFF2E7D4F),
        textPrimary = Color(0xFF7CFF9B),
        textMuted = Color(0xFF3FA866),
        bevelLight = Color(0xFF1F5A36),
        bevelDark = Color(0xFF020805),
        textShadow = Color(0xE6000000),
        scrim = Color(0xB3000000),
        iconTones = IconToneColors(
            ink = 0xFF041008.toInt(),
            dark = 0xFF1C6B3C.toInt(),
            mid = 0xFF4FCB7B.toInt(),
            light = 0xFFC8FFD8.toInt(),
        ),
    )

    val All: List<RetroPalette> = listOf(Graphite, Platinum, Amber, Phosphor)

    fun byId(id: PaletteId): RetroPalette = when (id) {
        PaletteId.GRAPHITE -> Graphite
        PaletteId.PLATINUM -> Platinum
        PaletteId.AMBER -> Amber
        PaletteId.PHOSPHOR -> Phosphor
    }
}

val LocalRetroPalette = staticCompositionLocalOf { RetroPalettes.Graphite }
