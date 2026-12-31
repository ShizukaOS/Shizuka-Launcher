package com.shizuka.launcher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shizuka.launcher.data.AppInfo
import com.shizuka.launcher.data.DockSlot
import com.shizuka.launcher.data.DockSlots
import com.shizuka.launcher.ui.theme.LocalRetroPalette
import com.shizuka.launcher.ui.theme.retroBevel
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Five built-in quick-launch targets; each can be replaced by a pinned app in settings. */
enum class DockAction(val label: String) {
    TERMINAL("Терминал"),
    FILES("Файлы"),
    BROWSER("Браузер"),
    CAMERA("Камера"),
    SETTINGS("Настройки"),
}

private data class DockDragState(
    val fromIndex: Int,
    /** Pointer position in the dock container's local coordinates. */
    val pointer: Offset,
    val targetIndex: Int?,
    val outside: Boolean,
)

/**
 * Retro window pinned above the navigation bar.
 *
 * The navigation bar inset is applied here (inside the dock) so the wallpaper remains
 * visible behind a transparent gesture bar. The dock itself never draws a taskbar or a
 * status bar: the top strip belongs to SystemUI.
 *
 * Long-press a slot to drag it onto another slot (reorder) or upward out of the dock
 * to remove a pinned app (the slot falls back to its built-in action). While a desktop
 * icon is dragged over the dock, [dropTargetIndex] highlights the slot that would be
 * replaced by the pinned app.
 */
@Composable
fun RetroDock(
    slots: List<DockSlot>,
    apps: List<AppInfo>,
    onSlotClick: (DockSlot) -> Unit,
    modifier: Modifier = Modifier,
    dropTargetIndex: Int? = null,
    onReorderDock: (Int, Int) -> Unit = { _, _ -> },
    onRemoveDockSlot: (Int) -> Unit = {},
    onSlotCoordinates: (Int, LayoutCoordinates) -> Unit = { _, _ -> },
) {
    val palette = LocalRetroPalette.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val appsByKey = remember(apps) { apps.associateBy { it.key } }
    val normalizedSlots = remember(slots) { DockSlots.normalized(slots) }

    val dockCoordinates = remember { mutableStateOf<LayoutCoordinates?>(null) }
    val slotCoordinates = remember { arrayOfNulls<LayoutCoordinates>(DockSlots.SLOT_COUNT) }
    var drag by remember { mutableStateOf<DockDragState?>(null) }

    val removeThresholdPx = with(density) { 16.dp.toPx() }

    fun slotIndexAt(pointer: Offset): Int? {
        val dock = dockCoordinates.value ?: return null
        if (!dock.isAttached) return null
        for (index in 0 until DockSlots.SLOT_COUNT) {
            val coords = slotCoordinates[index] ?: continue
            if (!coords.isAttached) continue
            val bounds = dock.localBoundingBoxOf(coords, clipBounds = false)
            if (bounds.contains(pointer)) return index
        }
        return null
    }

    fun startDockDrag(index: Int, pointer: Offset) {
        if (drag != null) return
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        drag = DockDragState(
            fromIndex = index,
            pointer = pointer,
            targetIndex = slotIndexAt(pointer),
            outside = pointer.y < -removeThresholdPx,
        )
    }

    fun updateDockDrag(pointer: Offset) {
        val current = drag ?: return
        val target = slotIndexAt(pointer)
        val outside = pointer.y < -removeThresholdPx
        if (target != current.targetIndex || outside != current.outside) {
            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
        drag = current.copy(pointer = pointer, targetIndex = target, outside = outside)
    }

    fun finishDockDrag(commit: Boolean) {
        val current = drag ?: return
        drag = null
        if (!commit) return
        val target = slotIndexAt(current.pointer)
        val slot = normalizedSlots.getOrNull(current.fromIndex) ?: return
        if (target != null && target != current.fromIndex) {
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            onReorderDock(current.fromIndex, target)
        } else if (current.outside && slot is DockSlot.Pinned) {
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            onRemoveDockSlot(current.fromIndex)
        }
    }

    val currentDrag = drag

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { dockCoordinates.value = it }
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .retroBevel(backgroundColor = palette.panel)
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(DockSlots.SLOT_COUNT) { index ->
                val slot = normalizedSlots[index]
                DockButton(
                    slot = slot,
                    app = (slot as? DockSlot.Pinned)?.let { appsByKey[it.key] },
                    isDropTarget = dropTargetIndex == index || currentDrag?.targetIndex == index,
                    isDragging = currentDrag?.fromIndex == index,
                    dockCoordinates = dockCoordinates,
                    onClick = { onSlotClick(slot) },
                    onDragStart = { pointer -> startDockDrag(index, pointer) },
                    onDrag = ::updateDockDrag,
                    onDragEnd = { finishDockDrag(commit = true) },
                    onDragCancel = { finishDockDrag(commit = false) },
                    onPositioned = { coords ->
                        slotCoordinates[index] = coords
                        onSlotCoordinates(index, coords)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dock_slot_$index"),
                )
            }
        }

        // Floating copy of the dragged dock slot follows the finger, even above the dock.
        if (currentDrag != null) {
            val floatSize = 38.dp
            val floatSizePx = with(density) { floatSize.toPx() }
            val slot = normalizedSlots.getOrNull(currentDrag.fromIndex)
            if (slot != null) {
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (currentDrag.pointer.x - floatSizePx / 2f).roundToInt(),
                                (currentDrag.pointer.y - floatSizePx / 2f).roundToInt(),
                            )
                        }
                        .graphicsLayer {
                            scaleX = 1.06f
                            scaleY = 1.06f
                        }
                        .retroBevel(backgroundColor = palette.panel)
                        .padding(4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    DockSlotIcon(
                        slot = slot,
                        app = (slot as? DockSlot.Pinned)?.let { appsByKey[it.key] },
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        }

        if (currentDrag != null &&
            currentDrag.outside &&
            normalizedSlots.getOrNull(currentDrag.fromIndex) is DockSlot.Pinned
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = (-38).dp)
                    .retroBevel(backgroundColor = palette.window)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(
                    text = "ОТПУСТИТЕ, ЧТОБЫ УБРАТЬ ИЗ ДОКА",
                    color = palette.textPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun DockSlotIcon(
    slot: DockSlot,
    app: AppInfo?,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRetroPalette.current
    when (slot) {
        is DockSlot.Builtin -> DockGlyph(
            action = slot.action,
            color = palette.textPrimary,
            modifier = modifier,
        )

        is DockSlot.Pinned -> if (app != null) {
            PixelIcon(
                bitmap = app.icon,
                modifier = modifier,
            )
        } else {
            Box(
                modifier = modifier,
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "[?]",
                    color = palette.textMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun DockButton(
    slot: DockSlot,
    app: AppInfo?,
    isDropTarget: Boolean,
    isDragging: Boolean,
    dockCoordinates: State<LayoutCoordinates?>,
    onClick: () -> Unit,
    onDragStart: (Offset) -> Unit,
    onDrag: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
    onPositioned: (LayoutCoordinates) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRetroPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val buttonCoordinates = remember { mutableStateOf<LayoutCoordinates?>(null) }
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnDragCancel by rememberUpdatedState(onDragCancel)
    val label = when (slot) {
        is DockSlot.Builtin -> slot.action.label
        is DockSlot.Pinned -> app?.label ?: slot.label
    }
    val sunken = pressed || isDropTarget

    Column(
        modifier = modifier
            .height(50.dp)
            .graphicsLayer { alpha = if (isDragging) 0.25f else 1f }
            .onGloballyPositioned {
                buttonCoordinates.value = it
                onPositioned(it)
            }
            .pointerInput(slot) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { localPosition ->
                        val button = buttonCoordinates.value
                        val dock = dockCoordinates.value
                        if (button != null && dock != null && button.isAttached && dock.isAttached) {
                            currentOnDragStart(dock.localPositionOf(button, localPosition))
                        }
                    },
                    onDrag = { change, _ ->
                        val button = buttonCoordinates.value
                        val dock = dockCoordinates.value
                        if (button != null && dock != null && button.isAttached && dock.isAttached) {
                            currentOnDrag(dock.localPositionOf(button, change.position))
                        }
                        change.consume()
                    },
                    onDragEnd = { currentOnDragEnd() },
                    onDragCancel = { currentOnDragCancel() },
                )
            }
            .then(
                if (sunken) {
                    Modifier.retroBevel(
                        backgroundColor = palette.window,
                        inset = true,
                    )
                } else {
                    Modifier
                }
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 2.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        DockSlotIcon(
            slot = slot,
            app = app,
            modifier = Modifier.size(26.dp),
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            color = palette.textPrimary,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            lineHeight = 10.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Hand-drawn line-art glyphs on a virtual 32x32 pixel grid.
 * Square caps, miter joins and integer coordinates keep the icons crisp and retro.
 */
@Composable
internal fun DockGlyph(
    action: DockAction,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val unit = min(size.width, size.height) / 32f
        val originX = (size.width - unit * 32f) / 2f
        val originY = (size.height - unit * 32f) / 2f

        fun point(x: Float, y: Float) = Offset(originX + x * unit, originY + y * unit)

        fun stroke(width: Float) = Stroke(
            width = width * unit,
            cap = StrokeCap.Square,
            join = StrokeJoin.Miter,
        )

        fun line(
            x1: Float,
            y1: Float,
            x2: Float,
            y2: Float,
            width: Float = 2f,
        ) {
            drawLine(
                color = color,
                start = point(x1, y1),
                end = point(x2, y2),
                strokeWidth = width * unit,
                cap = StrokeCap.Square,
            )
        }

        fun rectangle(
            x: Float,
            y: Float,
            width: Float,
            height: Float,
            strokeWidth: Float = 2f,
        ) {
            drawRect(
                color = color,
                topLeft = point(x, y),
                size = Size(width * unit, height * unit),
                style = stroke(strokeWidth),
            )
        }

        fun circle(
            centerX: Float,
            centerY: Float,
            radius: Float,
            strokeWidth: Float = 2f,
        ) {
            drawCircle(
                color = color,
                radius = radius * unit,
                center = point(centerX, centerY),
                style = stroke(strokeWidth),
            )
        }

        fun polyline(
            points: List<Pair<Float, Float>>,
            strokeWidth: Float = 2f,
            close: Boolean = false,
        ) {
            val path = Path()
            points.forEachIndexed { index, (x, y) ->
                val position = point(x, y)
                if (index == 0) {
                    path.moveTo(position.x, position.y)
                } else {
                    path.lineTo(position.x, position.y)
                }
            }
            if (close) path.close()
            drawPath(path = path, color = color, style = stroke(strokeWidth))
        }

        when (action) {
            DockAction.TERMINAL -> {
                // Prompt window: [>_]
                rectangle(x = 3f, y = 5f, width = 26f, height = 22f)
                line(x1 = 3f, y1 = 11f, x2 = 29f, y2 = 11f)
                polyline(listOf(8f to 16f, 12f to 19f, 8f to 22f))
                line(x1 = 15f, y1 = 22f, x2 = 22f, y2 = 22f, width = 2.2f)
            }

            DockAction.FILES -> {
                // Classic tabbed folder outline.
                polyline(
                    listOf(
                        3f to 26f,
                        3f to 9f,
                        12f to 9f,
                        14.5f to 6f,
                        23.5f to 6f,
                        26f to 9f,
                        29f to 9f,
                        29f to 26f,
                    ),
                    close = true,
                )
                line(x1 = 7f, y1 = 21f, x2 = 16f, y2 = 21f)
            }

            DockAction.BROWSER -> {
                // Globe with meridians and latitude lines.
                circle(centerX = 16f, centerY = 16f, radius = 12.5f)
                line(x1 = 3.5f, y1 = 16f, x2 = 28.5f, y2 = 16f, width = 1.6f)
                drawOval(
                    color = color,
                    topLeft = point(10.5f, 3.5f),
                    size = Size(11f * unit, 25f * unit),
                    style = stroke(1.6f),
                )

                val upperLatitude = Path().apply {
                    moveTo(point(5f, 10.7f).x, point(5f, 10.7f).y)
                    cubicTo(
                        point(9.5f, 8.9f).x, point(9.5f, 8.9f).y,
                        point(22.5f, 8.9f).x, point(22.5f, 8.9f).y,
                        point(27f, 10.7f).x, point(27f, 10.7f).y,
                    )
                }
                val lowerLatitude = Path().apply {
                    moveTo(point(5f, 21.3f).x, point(5f, 21.3f).y)
                    cubicTo(
                        point(9.5f, 23.1f).x, point(9.5f, 23.1f).y,
                        point(22.5f, 23.1f).x, point(22.5f, 23.1f).y,
                        point(27f, 21.3f).x, point(27f, 21.3f).y,
                    )
                }
                drawPath(upperLatitude, color, style = stroke(1.5f))
                drawPath(lowerLatitude, color, style = stroke(1.5f))
            }

            DockAction.CAMERA -> {
                // Rangefinder-style camera body, prism hump and lens.
                rectangle(x = 3f, y = 10.5f, width = 26f, height = 16.5f)
                polyline(
                    listOf(
                        9.5f to 10.5f,
                        12f to 7f,
                        20f to 7f,
                        22.5f to 10.5f,
                    )
                )
                circle(centerX = 16f, centerY = 18.8f, radius = 5.4f)
                circle(centerX = 16f, centerY = 18.8f, radius = 1.8f, strokeWidth = 1.6f)
                line(x1 = 23.5f, y1 = 13.5f, x2 = 25.5f, y2 = 13.5f, width = 1.8f)
            }

            DockAction.SETTINGS -> {
                // Eight-tooth gear with a hollow centre.
                val teeth = 8
                val step = (2.0 * PI / teeth).toFloat()
                val toothHalf = step * 0.21f
                val outerRadius = 12.5f
                val rootRadius = 9.1f
                val gearPath = Path()

                for (tooth in 0 until teeth) {
                    val centerAngle = tooth * step - (PI / 2.0).toFloat()
                    val vertices = listOf(
                        outerRadius to (centerAngle - toothHalf),
                        outerRadius to (centerAngle + toothHalf),
                        rootRadius to (centerAngle + toothHalf),
                        rootRadius to (centerAngle + step - toothHalf),
                    )
                    vertices.forEachIndexed { index, (radius, angle) ->
                        val x = 16f + radius * cos(angle)
                        val y = 16f + radius * sin(angle)
                        val position = point(x, y)
                        if (tooth == 0 && index == 0) {
                            gearPath.moveTo(position.x, position.y)
                        } else {
                            gearPath.lineTo(position.x, position.y)
                        }
                    }
                }
                gearPath.close()
                drawPath(gearPath, color, style = stroke(2f))
                circle(centerX = 16f, centerY = 16f, radius = 4.2f)
            }
        }
    }
}
