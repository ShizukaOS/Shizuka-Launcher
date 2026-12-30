package com.shizuka.launcher.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Classic Mac OS / Linux rice palette (Graphite defaults, kept as constants for
 * non-composable helpers). Composables should read [LocalRetroPalette] instead.
 */
object RetroColors {
    val Panel = Color(0xFF1F1F23)
    val Window = Color(0xFF161618)
    val Border = Color(0xFF666666)
    val TextPrimary = Color(0xFFE5E5E5)
    val BevelLight = Color(0xFF4A4A52)
    val BevelDark = Color(0xFF0D0D0F)
    val TextMuted = Color(0xFF9A9AA2)
}

private fun retroColorScheme(palette: RetroPalette) = darkColorScheme(
    primary = palette.textPrimary,
    onPrimary = palette.window,
    primaryContainer = palette.panel,
    onPrimaryContainer = palette.textPrimary,
    secondary = palette.bevelLight,
    onSecondary = palette.textPrimary,
    secondaryContainer = palette.panel,
    onSecondaryContainer = palette.textPrimary,
    tertiary = palette.textPrimary,
    onTertiary = palette.window,
    background = palette.window,
    onBackground = palette.textPrimary,
    surface = palette.panel,
    onSurface = palette.textPrimary,
    surfaceVariant = palette.window,
    onSurfaceVariant = palette.textPrimary,
    outline = palette.border,
    outlineVariant = palette.bevelLight,
    error = palette.textPrimary,
    onError = palette.window,
    scrim = palette.scrim,
)

private fun retroTextStyle(
    palette: RetroPalette,
    size: TextUnit,
    lineHeight: TextUnit,
    weight: FontWeight = FontWeight.Normal,
): TextStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = weight,
    fontSize = size,
    lineHeight = lineHeight,
    letterSpacing = 0.sp,
    color = palette.textPrimary,
)

/** Material typography is monospace from top to bottom, so even dialogs stay in character. */
private fun retroTypography(palette: RetroPalette) = Typography(
    displayLarge = retroTextStyle(palette, 34.sp, 40.sp, FontWeight.Bold),
    displayMedium = retroTextStyle(palette, 28.sp, 34.sp, FontWeight.Bold),
    displaySmall = retroTextStyle(palette, 24.sp, 30.sp, FontWeight.Bold),
    headlineLarge = retroTextStyle(palette, 22.sp, 28.sp, FontWeight.Bold),
    headlineMedium = retroTextStyle(palette, 20.sp, 26.sp, FontWeight.Bold),
    headlineSmall = retroTextStyle(palette, 18.sp, 24.sp, FontWeight.Bold),
    titleLarge = retroTextStyle(palette, 16.sp, 22.sp, FontWeight.Bold),
    titleMedium = retroTextStyle(palette, 14.sp, 20.sp, FontWeight.Bold),
    titleSmall = retroTextStyle(palette, 13.sp, 18.sp, FontWeight.Bold),
    bodyLarge = retroTextStyle(palette, 14.sp, 20.sp),
    bodyMedium = retroTextStyle(palette, 13.sp, 18.sp),
    bodySmall = retroTextStyle(palette, 12.sp, 16.sp),
    labelLarge = retroTextStyle(palette, 12.sp, 16.sp, FontWeight.Bold),
    labelMedium = retroTextStyle(palette, 11.sp, 14.sp, FontWeight.Bold),
    labelSmall = retroTextStyle(palette, 10.sp, 12.sp, FontWeight.Bold),
)

@Composable
fun ShizukaTheme(
    palette: RetroPalette = RetroPalettes.Graphite,
    content: @Composable () -> Unit,
) {
    // Shapes are not overridden here: every surface is a custom beveled Box with
    // RectangleShape-equivalent 0.dp corners instead of a Material shape.
    CompositionLocalProvider(LocalRetroPalette provides palette) {
        MaterialTheme(
            colorScheme = retroColorScheme(palette),
            typography = retroTypography(palette),
            content = content,
        )
    }
}

/**
 * Classic 3D bevel border with a crisp pixel-snapped 1.dp outer frame.
 *
 * Edge order (outside to inside):
 *  1. 1.dp [borderColor] frame on all four sides;
 *  2. 1.dp [lightColor] on top/left and [darkColor] on bottom/right.
 *
 * Defaults come from the active [LocalRetroPalette]; pass [inset] = true for a
 * pressed/inset state, which swaps the light and dark bevel faces.
 */
@Composable
fun Modifier.retroBevel(
    backgroundColor: Color = Color.Unspecified,
    borderColor: Color = Color.Unspecified,
    lightColor: Color = Color.Unspecified,
    darkColor: Color = Color.Unspecified,
    borderWidth: Dp = 1.dp,
    bevelWidth: Dp = 1.dp,
    inset: Boolean = false,
): Modifier {
    val palette = LocalRetroPalette.current
    val bg = if (backgroundColor.isSpecified) backgroundColor else palette.window
    val frame = if (borderColor.isSpecified) borderColor else palette.border
    val light = if (lightColor.isSpecified) lightColor else palette.bevelLight
    val dark = if (darkColor.isSpecified) darkColor else palette.bevelDark

    return drawBehind {
        if (size.width <= 0f || size.height <= 0f) return@drawBehind

        drawRect(color = bg, size = size)

        // Pixel snapping keeps every edge razor sharp on fractional-density screens.
        val halfMin = size.minDimension / 2f
        val border = borderWidth.toPx()
            .roundToInt()
            .coerceAtLeast(1)
            .toFloat()
            .coerceAtMost(halfMin)

        // Outer 1.dp frame.
        drawRect(frame, Offset.Zero, Size(size.width, border))
        drawRect(frame, Offset(0f, size.height - border), Size(size.width, border))
        drawRect(frame, Offset.Zero, Size(border, size.height))
        drawRect(frame, Offset(size.width - border, 0f), Size(border, size.height))

        val innerWidth = size.width - border * 2f
        val innerHeight = size.height - border * 2f
        if (innerWidth <= 0f || innerHeight <= 0f) return@drawBehind

        val bevel = bevelWidth.toPx()
            .roundToInt()
            .toFloat()
            .coerceAtMost(min(innerWidth, innerHeight) / 2f)
        if (bevel <= 0f) return@drawBehind

        val topLeftColor = if (inset) dark else light
        val bottomRightColor = if (inset) light else dark

        // Top and left faces.
        drawRect(topLeftColor, Offset(border, border), Size(innerWidth, bevel))
        drawRect(topLeftColor, Offset(border, border), Size(bevel, innerHeight))

        // Bottom and right faces (drawn last so the bottom-right corner stays dark).
        drawRect(bottomRightColor, Offset(border, size.height - border - bevel), Size(innerWidth, bevel))
        drawRect(bottomRightColor, Offset(size.width - border - bevel, border), Size(bevel, innerHeight))
    }
}
