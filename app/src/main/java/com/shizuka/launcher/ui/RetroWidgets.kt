package com.shizuka.launcher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shizuka.launcher.ui.theme.LocalRetroPalette
import com.shizuka.launcher.ui.theme.retroBevel
import kotlin.math.roundToInt

/** Crisp nearest-neighbour pixel icon (32x32 art scaled with FilterQuality.None). */
@Composable
fun PixelIcon(
    bitmap: ImageBitmap,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    Image(
        bitmap = bitmap,
        contentDescription = contentDescription,
        filterQuality = FilterQuality.None,
        modifier = modifier,
    )
}

/** Classic raised / pressed bevel button. */
@Composable
fun RetroButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    fontSize: TextUnit = 12.sp,
    horizontalPadding: Int = 12,
    verticalPadding: Int = 7,
) {
    val palette = LocalRetroPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val sunken = pressed || selected

    Box(
        modifier = modifier
            .retroBevel(
                backgroundColor = if (sunken) palette.panel else palette.window,
                inset = sunken,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = horizontalPadding.dp, vertical = verticalPadding.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (enabled) palette.textPrimary else palette.textMuted,
            fontFamily = FontFamily.Monospace,
            fontSize = fontSize,
            lineHeight = (fontSize.value + 4).sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Retro `[x]` / `[ ]` checkbox row. */
@Composable
fun RetroCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 12.sp,
) {
    val palette = LocalRetroPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Checkbox,
                onClick = { onCheckedChange(!checked) },
            )
            .padding(vertical = 5.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(16.dp)
                .retroBevel(
                    backgroundColor = if (checked) palette.textPrimary else palette.window,
                    inset = checked,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Text(
                    text = "X",
                    color = palette.window,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    lineHeight = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            color = palette.textPrimary,
            fontFamily = FontFamily.Monospace,
            fontSize = fontSize,
            lineHeight = (fontSize.value + 4).sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

/** Row of mutually exclusive beveled options; the selected one is inverted. */
@Composable
fun RetroSegmented(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 10.sp,
) {
    val palette = LocalRetroPalette.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { index, option ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .retroBevel(
                        backgroundColor = if (selected) palette.textPrimary else palette.window,
                        inset = selected,
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.RadioButton,
                        onClick = { onSelect(index) },
                    )
                    .padding(horizontal = 2.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = option,
                    color = if (selected) palette.window else palette.textPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = fontSize,
                    lineHeight = (fontSize.value + 3).sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Square-thumb stepped slider. [value] is in 0..1; [steps] is the number of intervals. */
@Composable
fun RetroSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    steps: Int = 0,
) {
    val palette = LocalRetroPalette.current
    val thumbSize = 12.dp
    val thumbPx = with(LocalDensity.current) { thumbSize.toPx() }
    var widthPx = 0
    val fraction = value.coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .height(28.dp)
            .onSizeChanged { widthPx = it.width }
            .pointerInput(steps) {
                awaitEachGesture {
                    fun update(x: Float) {
                        val raw = (x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        val stepped = if (steps > 0) {
                            (raw * steps).roundToInt() / steps.toFloat()
                        } else {
                            raw
                        }
                        onValueChange(stepped)
                    }
                    val down = awaitFirstDown()
                    update(down.position.x)
                    down.consume()
                    drag(down.id) { change ->
                        update(change.position.x)
                        change.consume()
                    }
                }
            },
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .height(8.dp)
                .retroBevel(backgroundColor = palette.window, inset = true)
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth(fraction)
                .height(8.dp)
                .padding(horizontal = 2.dp)
                .background(palette.textMuted)
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset {
                    val travel = (widthPx - thumbPx).coerceAtLeast(0f)
                    IntOffset((travel * fraction).roundToInt(), 0)
                }
                .size(thumbSize)
                .retroBevel(backgroundColor = palette.textPrimary),
        )
    }
}

/** Section caption inside retro windows. */
@Composable
fun RetroSectionTitle(text: String, modifier: Modifier = Modifier) {
    val palette = LocalRetroPalette.current
    Text(
        text = text,
        modifier = modifier.padding(top = 10.dp, bottom = 4.dp),
        color = palette.textMuted,
        fontFamily = FontFamily.Monospace,
        fontSize = 10.sp,
        lineHeight = 13.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
    )
}

/** Thin horizontal rule. */
@Composable
fun RetroDivider(modifier: Modifier = Modifier, color: Color? = null) {
    val palette = LocalRetroPalette.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(color ?: palette.border.copy(alpha = 0.45f))
    )
}

/** Retro window title bar with optional close button `[x]`. */
@Composable
fun RetroTitleBar(
    title: String,
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    val palette = LocalRetroPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.panel)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            color = palette.textPrimary,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (onClose != null) {
            Text(
                text = "[x]",
                modifier = Modifier
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onClose,
                    )
                    .padding(start = 10.dp, top = 2.dp, bottom = 2.dp),
                color = palette.textPrimary,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
