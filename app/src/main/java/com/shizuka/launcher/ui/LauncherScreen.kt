package com.shizuka.launcher.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.shizuka.launcher.data.AppInfo
import com.shizuka.launcher.data.ClockFormatter
import com.shizuka.launcher.data.DockSlot
import com.shizuka.launcher.data.DockSlots
import com.shizuka.launcher.data.LauncherSettings
import com.shizuka.launcher.data.LauncherState
import com.shizuka.launcher.ui.theme.LocalRetroPalette
import com.shizuka.launcher.ui.theme.retroBevel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.floor
import kotlin.math.roundToInt

/** Number of desktop pages shown even on a freshly installed device. */
const val PAGE_COUNT: Int = 5
const val GRID_COLUMNS: Int = 4
const val GRID_ROWS: Int = 4
const val APPS_PER_PAGE: Int = GRID_COLUMNS * GRID_ROWS

private val GRID_H_PADDING = 10.dp
private val GRID_V_PADDING = 8.dp
private val GRID_MAX_CELL_HEIGHT = 118.dp
private val DRAG_EDGE_ZONE = 44.dp
private const val PAGE_FLIP_DELAY_MS = 420L
private const val REORDER_ANIM_MS = 240
private val SWIPE_SEARCH_DISTANCE = 56.dp

private data class DragState(
    val app: AppInfo,
    val originIndex: Int,
    val pointer: Offset,
    val targetIndex: Int?,
    val dockTargetIndex: Int? = null,
)

/**
 * Full launcher desktop: paged application grids, square page indicators and the dock.
 *
 * The root applies only the status bar inset, reserving a clean strip for the SystemUI
 * taskbar. No background is painted here, so the live Android wallpaper stays visible.
 * Page count is at least [PAGE_COUNT]; overflow pages are appended automatically.
 *
 * Long-press an app tile to drag it: the floating icon follows the finger, hovering
 * over a cell highlights the drop target, and holding near a page edge flips the pager.
 * On drop [onReorderApps] receives the new visible-app key order.
 */
@Composable
fun LauncherScreen(
    state: LauncherState,
    apps: List<AppInfo>,
    settings: LauncherSettings,
    pagerState: PagerState,
    onLaunchApp: (AppInfo) -> Unit,
    onReorderApps: (List<String>) -> Unit,
    onDockSlotClick: (DockSlot) -> Unit,
    onPinToDock: (Int, AppInfo) -> Unit = { _, _ -> },
    onReorderDock: (Int, Int) -> Unit = { _, _ -> },
    onRemoveDockSlot: (Int) -> Unit = {},
    onOpenSearch: () -> Unit = {},
    onSleep: () -> Unit = {},
    onPageChanged: (Int) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenShade: (() -> Unit)?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRetroPalette.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val rootCoordinates = remember { mutableStateOf<LayoutCoordinates?>(null) }
    val pagerCoordinates = remember { mutableStateOf<LayoutCoordinates?>(null) }
    val dockSlotCoordinates = remember { arrayOfNulls<LayoutCoordinates>(DockSlots.SLOT_COUNT) }
    var dragState by remember { mutableStateOf<DragState?>(null) }

    // Remember the previous visible-app order so a reorder can animate tiles from
    // their old cells to their new cells (240 ms translation + slight scale).
    val appKeys = remember(apps) { apps.map { it.key } }
    var previousKeys by remember { mutableStateOf(appKeys) }
    var reorderMoves by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var reorderGeneration by remember { mutableIntStateOf(0) }
    LaunchedEffect(appKeys) {
        if (previousKeys != appKeys) {
            if (settings.animations) {
                val oldIndex = previousKeys.withIndex().associate { (index, key) -> key to index }
                val moves = LinkedHashMap<String, Int>()
                appKeys.forEachIndexed { newIndex, key ->
                    val old = oldIndex[key]
                    if (old != null && old != newIndex) moves[key] = old
                }
                reorderMoves = moves
            } else {
                reorderMoves = emptyMap()
            }
            reorderGeneration++
        }
        previousKeys = appKeys
    }

    val horizontalPaddingPx = with(density) { GRID_H_PADDING.toPx() }
    val verticalPaddingPx = with(density) { GRID_V_PADDING.toPx() }
    val maxCellHeightPx = with(density) { GRID_MAX_CELL_HEIGHT.toPx() }
    val edgeZonePx = with(density) { DRAG_EDGE_ZONE.toPx() }

    val pages = remember(apps, pagerState.pageCount, settings.perPage) {
        val count = pagerState.pageCount
        List(count) { page ->
            val start = page * settings.perPage
            if (start >= apps.size) {
                emptyList()
            } else {
                apps.subList(start, minOf(start + settings.perPage, apps.size))
            }
        }
    }

    // Report the settled page after user swipes (and after programmatic switches).
    // While a drag/fling/animation is running the flow emits null, so PAGE_CHANGED
    // always describes a page the pager has actually come to rest on.
    val latestOnPageChanged by rememberUpdatedState(onPageChanged)
    val latestOnSleep by rememberUpdatedState(onSleep)
    val latestOnOpenSearch by rememberUpdatedState(onOpenSearch)
    val latestOnOpenShade by rememberUpdatedState(onOpenShade)
    LaunchedEffect(pagerState) {
        snapshotFlow {
            if (pagerState.isScrollInProgress) null else pagerState.currentPage
        }
            .filterNotNull()
            .distinctUntilChanged()
            .collect { settledPage -> latestOnPageChanged(settledPage) }
    }

    val coroutineScope = rememberCoroutineScope()

    fun gridIndexAt(pointer: Offset, page: Int): Int? {
        val root = rootCoordinates.value ?: return null
        val pager = pagerCoordinates.value ?: return null
        if (!root.isAttached || !pager.isAttached) return null
        val origin = root.localPositionOf(pager, Offset.Zero)
        val localX = pointer.x - origin.x
        val localY = pointer.y - origin.y
        val width = pager.size.width.toFloat()
        val height = pager.size.height.toFloat()
        if (width <= 0f || height <= 0f) return null
        if (localX < 0f || localX > width || localY < 0f || localY > height) return null

        val columns = settings.gridColumns
        val rows = settings.gridRows
        val cellWidth = (width - horizontalPaddingPx * 2f) / columns
        val cellHeight = ((height - verticalPaddingPx * 2f) / rows)
            .coerceAtMost(maxCellHeightPx)
        if (cellWidth <= 0f || cellHeight <= 0f) return null
        val gridBottom = verticalPaddingPx + rows * cellHeight
        if (localY < verticalPaddingPx * 0.25f || localY > gridBottom + verticalPaddingPx) {
            return null
        }

        val column = floor((localX - horizontalPaddingPx) / cellWidth)
            .toInt()
            .coerceIn(0, columns - 1)
        val row = floor((localY - verticalPaddingPx) / cellHeight)
            .toInt()
            .coerceIn(0, rows - 1)
        return page * settings.perPage + row * columns + column
    }

    fun targetIndexAt(pointer: Offset): Int? {
        if (apps.isEmpty()) return null
        // Use targetPage so a drop made while an edge-flip animation is still running
        // lands on the page the pager is settling to, not the one it is leaving.
        return gridIndexAt(pointer, pagerState.targetPage)?.coerceIn(0, apps.lastIndex)
    }

    fun appAtPointer(pointer: Offset): AppInfo? {
        val index = gridIndexAt(pointer, pagerState.currentPage) ?: return null
        return apps.getOrNull(index)
    }

    // Updated on every recomposition so the stable pointerInput blocks below never
    // evaluate a stale apps/settings snapshot or a stale callback lambda.
    val latestDoubleTapHandler by rememberUpdatedState<(Offset) -> Unit> { offset ->
        if (appAtPointer(offset) == null) latestOnSleep()
    }

    fun dockTargetAt(pointer: Offset): Int? {
        val root = rootCoordinates.value ?: return null
        if (!root.isAttached) return null
        for (index in 0 until DockSlots.SLOT_COUNT) {
            val coords = dockSlotCoordinates[index] ?: continue
            if (!coords.isAttached) continue
            val bounds = root.localBoundingBoxOf(coords, clipBounds = false)
            if (bounds.contains(pointer)) return index
        }
        return null
    }

    fun startDrag(app: AppInfo, pointer: Offset) {
        if (dragState != null) return
        val originIndex = apps.indexOfFirst { it.key == app.key }
        if (originIndex < 0) return
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        dragState = DragState(
            app = app,
            originIndex = originIndex,
            pointer = pointer,
            targetIndex = targetIndexAt(pointer),
            dockTargetIndex = dockTargetAt(pointer),
        )
    }

    fun updateDrag(pointer: Offset) {
        val current = dragState ?: return
        val newTarget = targetIndexAt(pointer)
        val newDockTarget = dockTargetAt(pointer)
        if (newTarget != current.targetIndex || newDockTarget != current.dockTargetIndex) {
            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
        dragState = current.copy(
            pointer = pointer,
            targetIndex = newTarget,
            dockTargetIndex = newDockTarget,
        )
    }

    fun finishDrag(commit: Boolean) {
        val current = dragState ?: return
        dragState = null
        if (!commit) return
        val dockTarget = dockTargetAt(current.pointer) ?: current.dockTargetIndex
        if (dockTarget != null) {
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            onPinToDock(dockTarget, current.app)
            return
        }
        val target = targetIndexAt(current.pointer) ?: current.targetIndex ?: return
        val list = apps.toMutableList()
        val fromIndex = list.indexOfFirst { it.key == current.app.key }
        if (fromIndex < 0 || target == fromIndex) return
        val moved = list.removeAt(fromIndex)
        list.add(target.coerceIn(0, list.size), moved)
        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        onReorderApps(list.map { it.key })
    }

    val currentDrag = dragState
    val edgeDir = if (currentDrag != null) {
        val root = rootCoordinates.value
        val pager = pagerCoordinates.value
        if (root != null && pager != null && root.isAttached && pager.isAttached) {
            val origin = root.localPositionOf(pager, Offset.Zero)
            val localX = currentDrag.pointer.x - origin.x
            val localY = currentDrag.pointer.y - origin.y
            val width = pager.size.width.toFloat()
            val height = pager.size.height.toFloat()
            val page = pagerState.targetPage
            when {
                localY < 0f || localY > height -> 0
                localX < edgeZonePx && page > 0 -> -1
                localX > width - edgeZonePx && page < pagerState.pageCount - 1 -> 1
                else -> 0
            }
        } else {
            0
        }
    } else {
        0
    }

    // Holding a dragged icon near the left/right edge flips to the adjacent page.
    // The effect is keyed only by the edge direction (not by currentPage): after a
    // flip the finger is still inside the edge zone, so a second flip requires the
    // user to move out of the zone and back in. This prevents a single hold from
    // skipping several pages while the pager animation is still running.
    LaunchedEffect(currentDrag != null, edgeDir) {
        if (currentDrag != null && edgeDir != 0) {
            delay(PAGE_FLIP_DELAY_MS)
            if (dragState != null && !pagerState.isScrollInProgress) {
                val fromPage = pagerState.targetPage
                val target = (fromPage + edgeDir)
                    .coerceIn(0, pagerState.pageCount - 1)
                if (target != fromPage) {
                    // Run the pager animation in the composition scope so leaving
                    // the edge zone mid-animation does not cancel it halfway.
                    coroutineScope.launch {
                        if (settings.animations) {
                            pagerState.animateScrollToPage(target)
                        } else {
                            pagerState.scrollToPage(target)
                        }
                    }
                }
            }
        }
    }

    // Keep the highlighted cell in sync when the pager flips under a stationary finger.
    LaunchedEffect(pagerState.targetPage, currentDrag != null) {
        val current = dragState ?: return@LaunchedEffect
        val target = targetIndexAt(current.pointer)
        val dockTarget = dockTargetAt(current.pointer)
        if (target != current.targetIndex || dockTarget != current.dockTargetIndex) {
            dragState = current.copy(targetIndex = target, dockTargetIndex = dockTarget)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Translucent wallpaper dim layer (0..80 %): the root itself stays transparent
        // so the live wallpaper remains visible behind it.
        val dimAlpha = settings.wallpaperDim.coerceIn(0, 80) / 100f
        if (dimAlpha > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = dimAlpha))
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { rootCoordinates.value = it },
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    if (settings.showClockWidget) {
                        ClockWidget(onDoubleTap = onSleep, onOpenShade = onOpenShade)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .testTag("desktop_pager")
                            .onGloballyPositioned { pagerCoordinates.value = it }
                            .pointerInput(settings.doubleTapSleep) {
                                if (settings.doubleTapSleep) {
                                    detectTapGestures(
                                        onDoubleTap = { offset ->
                                            // Only empty cells (and padding) turn the screen off;
                                            // occupied cells belong to the app tile.
                                            latestDoubleTapHandler(offset)
                                        },
                                    )
                                }
                            }
                            .pointerInput(Unit) {
                                val searchDistancePx = SWIPE_SEARCH_DISTANCE.toPx()
                                val shadeDistancePx = 24.dp.toPx()
                                val shadeStripPx = 28.dp.toPx()
                                var draggedUp = 0f
                                var draggedDown = 0f
                                var openedSearch = false
                                var openedShade = false
                                var fromShadeStrip = false
                                detectVerticalDragGestures(
                                    onDragStart = { startOffset ->
                                        draggedUp = 0f
                                        draggedDown = 0f
                                        openedSearch = false
                                        openedShade = false
                                        fromShadeStrip = startOffset.y <= shadeStripPx
                                    },
                                    onVerticalDrag = { change, dragAmount ->
                                        if (dragState == null) {
                                            if (!openedSearch && dragAmount < 0f) {
                                                draggedUp += dragAmount
                                                if (draggedUp <= -searchDistancePx) {
                                                    openedSearch = true
                                                    latestOnOpenSearch()
                                                }
                                            } else if (!openedShade && dragAmount > 0f && fromShadeStrip) {
                                                draggedDown += dragAmount
                                                if (draggedDown >= shadeDistancePx) {
                                                    openedShade = true
                                                    latestOnOpenShade?.invoke()
                                                }
                                            }
                                            change.consume()
                                        }
                                    },
                                    onDragEnd = {
                                        draggedUp = 0f
                                        draggedDown = 0f
                                        openedSearch = false
                                        openedShade = false
                                    },
                                    onDragCancel = {
                                        draggedUp = 0f
                                        draggedDown = 0f
                                        openedSearch = false
                                        openedShade = false
                                    },
                                )
                            },
                    ) {
                    when (state) {
                        LauncherState.Loading -> StatePanel(
                            title = "[ ЗАГРУЗКА... ]",
                            message = "Сканирование приложений и генерация ретро-иконок",
                            onRetry = null,
                            modifier = Modifier.align(Alignment.Center),
                        )

                        LauncherState.Empty -> StatePanel(
                            title = "[ ПУСТО ]",
                            message = "На устройстве не найдено запускаемых приложений.",
                            onRetry = onRetry,
                            retryLabel = "[ ОБНОВИТЬ ]",
                            modifier = Modifier.align(Alignment.Center),
                        )

                        is LauncherState.Error -> StatePanel(
                            title = "[ ОШИБКА ]",
                            message = state.message,
                            onRetry = onRetry,
                            modifier = Modifier.align(Alignment.Center),
                        )

                        is LauncherState.Ready -> if (apps.isEmpty()) {
                            StatePanel(
                                title = "[ ВСЕ СКРЫТЫ ]",
                                message = "Все приложения скрыты. Долгое нажатие по индикатору страниц откроет настройки.",
                                onRetry = null,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        } else {
                            HorizontalPager(
                                state = pagerState,
                                modifier = Modifier.fillMaxSize(),
                                pageSpacing = 0.dp,
                                beyondViewportPageCount = if (currentDrag != null) 2 else 1,
                            ) { page ->
                                AppGridPage(
                                    apps = pages.getOrElse(page) { emptyList() },
                                    pageIndex = page,
                                    pageStartIndex = page * settings.perPage,
                                    perPage = settings.perPage,
                                    columns = settings.gridColumns,
                                    rows = settings.gridRows,
                                    iconSize = settings.iconSizeDp.dp,
                                    showLabels = settings.showLabels,
                                    rootCoordinates = rootCoordinates,
                                    dragOriginIndex = currentDrag?.originIndex,
                                    dragTargetIndex = currentDrag?.targetIndex,
                                    reorderMoves = reorderMoves,
                                    reorderGeneration = reorderGeneration,
                                    animations = settings.animations,
                                    onLaunchApp = onLaunchApp,
                                    onDragStart = ::startDrag,
                                    onDrag = ::updateDrag,
                                    onDragEnd = { finishDrag(commit = true) },
                                    onDragCancel = { finishDrag(commit = false) },
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }

                    if (currentDrag != null && edgeDir != 0) {
                        Box(
                            modifier = Modifier
                                .align(
                                    if (edgeDir < 0) Alignment.CenterStart else Alignment.CenterEnd
                                )
                                .padding(horizontal = 4.dp)
                                .size(width = 28.dp, height = 84.dp)
                                .retroBevel(backgroundColor = palette.panel, inset = true),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (edgeDir < 0) "<" else ">",
                                color = palette.textPrimary,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                PageIndicator(
                    currentPage = pagerState.currentPage,
                    pageCount = pagerState.pageCount,
                    onPageSelected = { requestedPage ->
                        if (state is LauncherState.Ready && apps.isNotEmpty()) {
                            coroutineScope.launch {
                                val target = requestedPage.coerceIn(0, pagerState.pageCount - 1)
                                if (settings.animations) {
                                    pagerState.animateScrollToPage(target)
                                } else {
                                    pagerState.scrollToPage(target)
                                }
                            }
                        }
                    },
                    onOpenSettings = onOpenSettings,
                    onOpenShade = onOpenShade,
                    onOpenSearch = onOpenSearch,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, bottom = 2.dp),
                )

                RetroDock(
                    slots = settings.dockSlots,
                    apps = apps,
                    onSlotClick = onDockSlotClick,
                    dropTargetIndex = currentDrag?.dockTargetIndex,
                    onReorderDock = onReorderDock,
                    onRemoveDockSlot = onRemoveDockSlot,
                    onSlotCoordinates = { index, coords ->
                        dockSlotCoordinates[index] = coords
                    },
                )
            }

            // Floating copy of the dragged icon follows the finger above the grid,
            // clamped to the root bounds so it stays fully visible near screen edges.
            if (currentDrag != null) {
                val iconSize = settings.iconSizeDp.dp
                val floatSizePx = with(density) { (iconSize + 8.dp).toPx() }
                val rootSize = rootCoordinates.value?.size
                val maxFloatX = ((rootSize?.width ?: 0) - floatSizePx).coerceAtLeast(0f)
                val maxFloatY = ((rootSize?.height ?: 0) - floatSizePx).coerceAtLeast(0f)
                val floatX = (currentDrag.pointer.x - floatSizePx / 2f)
                    .coerceIn(0f, maxFloatX)
                val floatY = (currentDrag.pointer.y - floatSizePx / 2f)
                    .coerceIn(0f, maxFloatY)
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(floatX.roundToInt(), floatY.roundToInt())
                        }
                        .graphicsLayer {
                            scaleX = 1.06f
                            scaleY = 1.06f
                        }
                        .retroBevel(backgroundColor = palette.panel)
                        .padding(4.dp),
                ) {
                    PixelIcon(
                        bitmap = currentDrag.app.icon,
                        modifier = Modifier.size(iconSize),
                    )
                }
            }
        }

        }
    }
}

/**
 * Compact retro clock/date widget shown above the desktop grid. Double-tap turns the
 * screen off (when root commands and double-tap sleep are enabled).
 */
@Composable
private fun ClockWidget(
    onDoubleTap: () -> Unit,
    onOpenShade: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRetroPalette.current
    val currentOnDoubleTap by rememberUpdatedState(onDoubleTap)
    val currentOnOpenShade by rememberUpdatedState(onOpenShade)
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000L)
        }
    }
    val locale = remember { Locale.getDefault() }
    Row(
        modifier = modifier
            .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 2.dp)
            .fillMaxWidth()
            .testTag("clock_widget")
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { currentOnDoubleTap() })
            }
            .then(
                if (onOpenShade != null) {
                    Modifier.pointerInput(Unit) {
                        var dragged = 0f
                        var opened = false
                        detectVerticalDragGestures(
                            onDragStart = {
                                dragged = 0f
                                opened = false
                            },
                            onVerticalDrag = { change, dragAmount ->
                                if (!opened && dragAmount > 0f) {
                                    dragged += dragAmount
                                    if (dragged >= 24.dp.toPx()) {
                                        opened = true
                                        currentOnOpenShade?.invoke()
                                    }
                                }
                                change.consume()
                            },
                        )
                    }
                } else {
                    Modifier
                }
            )
            .retroBevel(backgroundColor = palette.panel)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = ClockFormatter.time(now, locale),
            color = palette.textPrimary,
            fontFamily = FontFamily.Monospace,
            fontSize = 20.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.Bold,
            style = TextStyle(
                shadow = Shadow(
                    color = palette.textShadow,
                    offset = Offset(1.5f, 1.5f),
                    blurRadius = 0f,
                )
            ),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = ClockFormatter.date(now, locale),
                color = palette.textMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "SHIZUKA // DESKTOP CLOCK",
                color = palette.textMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 7.sp,
                lineHeight = 9.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun StatePanel(
    title: String,
    message: String,
    onRetry: (() -> Unit)?,
    modifier: Modifier = Modifier,
    retryLabel: String = "[ ПОВТОРИТЬ ]",
) {
    val palette = LocalRetroPalette.current
    Column(
        modifier = modifier
            .padding(horizontal = 24.dp)
            .retroBevel(backgroundColor = palette.window)
            .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            color = palette.textPrimary,
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp,
            lineHeight = 17.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = message,
            color = palette.textMuted,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            textAlign = TextAlign.Center,
        )
        if (onRetry != null) {
            Spacer(Modifier.height(12.dp))
            RetroButton(text = retryLabel, onClick = onRetry)
        }
    }
}

/**
 * One desktop page: [columns] x [rows] cells. Empty cells stay transparent so the
 * wallpaper shows through between icons. While dragging, the origin tile is dimmed
 * and the hovered cell gets a sunken bevel highlight.
 */
@Composable
private fun AppGridPage(
    apps: List<AppInfo>,
    pageIndex: Int,
    pageStartIndex: Int,
    perPage: Int,
    columns: Int,
    rows: Int,
    iconSize: Dp,
    showLabels: Boolean,
    rootCoordinates: State<LayoutCoordinates?>,
    dragOriginIndex: Int?,
    dragTargetIndex: Int?,
    reorderMoves: Map<String, Int>,
    reorderGeneration: Int,
    animations: Boolean,
    onLaunchApp: (AppInfo) -> Unit,
    onDragStart: (AppInfo, Offset) -> Unit,
    onDrag: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRetroPalette.current
    val density = LocalDensity.current
    BoxWithConstraints(modifier = modifier) {
        val horizontalPadding = GRID_H_PADDING
        val verticalPadding = GRID_V_PADDING
        val cellHeight = ((maxHeight - verticalPadding - verticalPadding) / rows)
            .coerceAtMost(GRID_MAX_CELL_HEIGHT)
        val maxIconWidth = ((maxWidth - horizontalPadding - horizontalPadding) / columns) - 6.dp
        val fittedIconSize = minOf(iconSize, maxIconWidth).coerceAtLeast(32.dp)
        val cellWidthPx = with(density) {
            ((maxWidth - horizontalPadding - horizontalPadding) / columns).toPx()
        }
        val cellHeightPx = with(density) { cellHeight.toPx() }
        val pageWidthPx = with(density) { maxWidth.toPx() }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding, vertical = verticalPadding),
            verticalArrangement = Arrangement.Top,
        ) {
            repeat(rows) { row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(cellHeight),
                ) {
                    repeat(columns) { column ->
                        val index = row * columns + column
                        val globalIndex = pageStartIndex + index
                        val app = apps.getOrNull(index)
                        val isDropTarget = dragTargetIndex == globalIndex
                        val isDragOrigin = dragOriginIndex == globalIndex
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isDropTarget) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(4.dp)
                                        .retroBevel(
                                            backgroundColor = palette.panel,
                                            inset = true,
                                        ),
                                )
                            }
                            if (app != null) {
                                val moveFrom = reorderMoves[app.key]
                                val isMoving = animations &&
                                    moveFrom != null &&
                                    moveFrom != globalIndex
                                val progress = remember(app.key, reorderGeneration) {
                                    Animatable(if (isMoving) 1f else 0f)
                                }
                                LaunchedEffect(app.key, reorderGeneration) {
                                    if (progress.value > 0f) {
                                        progress.animateTo(
                                            targetValue = 0f,
                                            animationSpec = tween(
                                                durationMillis = REORDER_ANIM_MS,
                                                easing = FastOutSlowInEasing,
                                            ),
                                        )
                                    }
                                }
                                val fromIndex = moveFrom ?: globalIndex
                                val fromPage = fromIndex / perPage
                                val fromWithin = fromIndex % perPage
                                val fromRow = fromWithin / columns
                                val fromCol = fromWithin % columns
                                val moveDx = if (isMoving) {
                                    (fromCol - column) * cellWidthPx +
                                        (fromPage - pageIndex) * pageWidthPx
                                } else {
                                    0f
                                }
                                val moveDy = if (isMoving) {
                                    (fromRow - row) * cellHeightPx
                                } else {
                                    0f
                                }
                                AppTile(
                                    app = app,
                                    iconSize = fittedIconSize,
                                    showLabel = showLabels,
                                    rootCoordinates = rootCoordinates,
                                    onClick = { onLaunchApp(app) },
                                    onDragStart = { pointer -> onDragStart(app, pointer) },
                                    onDrag = onDrag,
                                    onDragEnd = onDragEnd,
                                    onDragCancel = onDragCancel,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .testTag("app_tile_${app.key}")
                                        .zIndex(if (isMoving) 1f else 0f)
                                        .graphicsLayer {
                                            val p = progress.value
                                            translationX = moveDx * p
                                            translationY = moveDy * p
                                            val scale = 1f - 0.08f * p
                                            scaleX = scale
                                            scaleY = scale
                                            alpha = if (isDragOrigin) 0.25f else 1f
                                        },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppTile(
    app: AppInfo,
    iconSize: Dp,
    showLabel: Boolean,
    rootCoordinates: State<LayoutCoordinates?>,
    onClick: () -> Unit,
    onDragStart: (Offset) -> Unit,
    onDrag: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRetroPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val tileCoordinates = remember { mutableStateOf<LayoutCoordinates?>(null) }
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnDragCancel by rememberUpdatedState(onDragCancel)

    Column(
        modifier = modifier
            .onGloballyPositioned { tileCoordinates.value = it }
            .pointerInput(app.key) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { localPosition ->
                        val tile = tileCoordinates.value
                        val root = rootCoordinates.value
                        if (tile != null && root != null && tile.isAttached && root.isAttached) {
                            currentOnDragStart(root.localPositionOf(tile, localPosition))
                        }
                    },
                    onDrag = { change, _ ->
                        val tile = tileCoordinates.value
                        val root = rootCoordinates.value
                        if (tile != null && root != null && tile.isAttached && root.isAttached) {
                            currentOnDrag(root.localPositionOf(tile, change.position))
                        }
                        change.consume()
                    },
                    onDragEnd = { currentOnDragEnd() },
                    onDragCancel = { currentOnDragCancel() },
                )
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 2.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .then(
                    if (pressed) {
                        Modifier.retroBevel(
                            backgroundColor = palette.window,
                            inset = true,
                        )
                    } else {
                        Modifier
                    }
                )
                .padding(if (pressed) 5.dp else 0.dp),
            contentAlignment = Alignment.Center,
        ) {
            PixelIcon(
                bitmap = app.icon,
                modifier = Modifier.size(iconSize),
            )
        }

        if (showLabel) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = app.label,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                color = palette.textPrimary,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                style = TextStyle(
                    shadow = Shadow(
                        color = palette.textShadow,
                        offset = Offset(1.5f, 1.5f),
                        blurRadius = 0f,
                    )
                ),
            )
        }
    }
}

/**
 * Strict square page indicators in retro bevel style. Tap selects a page, long-press
 * opens Shizuka Control Panels, and a downward swipe pulls the Quick Panel shade.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PageIndicator(
    currentPage: Int,
    pageCount: Int,
    onPageSelected: (Int) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenShade: (() -> Unit)?,
    onOpenSearch: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRetroPalette.current
    val currentOnOpenShade by rememberUpdatedState(onOpenShade)
    Row(
        modifier = modifier.then(
            if (onOpenShade != null) {
                Modifier.pointerInput(Unit) {
                    var dragged = 0f
                    var opened = false
                    detectVerticalDragGestures(
                        onDragStart = {
                            dragged = 0f
                            opened = false
                        },
                        onVerticalDrag = { change, dragAmount ->
                            if (!opened && dragAmount > 0f) {
                                dragged += dragAmount
                                if (dragged >= 28.dp.toPx()) {
                                    opened = true
                                    currentOnOpenShade?.invoke()
                                }
                            }
                            change.consume()
                        },
                    )
                }
            } else {
                Modifier
            }
        ),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(pageCount) { page ->
            val selected = page == currentPage
            val interactionSource = remember(page) { MutableInteractionSource() }

            Box(
                modifier = Modifier
                    .size(26.dp)
                    .combinedClickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Tab,
                        onClick = { onPageSelected(page) },
                        onLongClick = onOpenSettings,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .retroBevel(
                            backgroundColor = if (selected) {
                                palette.textPrimary
                            } else {
                                palette.window
                            },
                            inset = selected,
                        )
                )
            }
        }
        if (onOpenSearch != null) {
            Spacer(Modifier.width(6.dp))
            Text(
                text = "[ ПОИСК ]",
                modifier = Modifier
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onOpenSearch,
                    )
                    .padding(horizontal = 2.dp, vertical = 6.dp),
                color = palette.textPrimary,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/**
 * Retro fallback window shown when a dock target cannot be resolved on this device.
 * It lists every installed launcher activity so the user can pick an app manually.
 */
@Composable
fun RetroAppPickerDialog(
    missingAction: DockAction,
    apps: List<AppInfo>,
    onSelect: (AppInfo) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalRetroPalette.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .retroBevel(backgroundColor = palette.window),
        ) {
            RetroTitleBar(
                title = "[!] ${missingAction.label} // не найдено",
                onClose = onDismiss,
                leading = {
                    DockGlyph(
                        action = missingAction,
                        color = palette.textPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                },
            )

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(palette.border)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
            ) {
                Text(
                    text = "Приложение не найдено. Выберите установленное приложение для запуска:",
                    color = palette.textPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
                Spacer(Modifier.height(10.dp))

                if (apps.isEmpty()) {
                    Text(
                        text = "[ ПРИЛОЖЕНИЯ НЕ НАЙДЕНЫ ]",
                        modifier = Modifier.padding(vertical = 10.dp),
                        color = palette.textMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp)
                            .retroBevel(backgroundColor = palette.panel)
                            .padding(2.dp),
                    ) {
                        itemsIndexed(
                            items = apps,
                            key = { _, app -> app.key },
                        ) { index, app ->
                            if (index > 0) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp)
                                        .height(1.dp)
                                        .background(palette.border.copy(alpha = 0.45f))
                                )
                            }
                            PickerAppRow(
                                app = app,
                                onClick = { onSelect(app) },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                RetroButton(
                    text = "[ ОТМЕНА ]",
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End),
                )
            }
        }
    }
}

@Composable
private fun PickerAppRow(
    app: AppInfo,
    onClick: () -> Unit,
) {
    val palette = LocalRetroPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (pressed) {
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
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PixelIcon(
            bitmap = app.icon,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.label,
                color = palette.textPrimary,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = app.packageName,
                color = palette.textMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                lineHeight = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
