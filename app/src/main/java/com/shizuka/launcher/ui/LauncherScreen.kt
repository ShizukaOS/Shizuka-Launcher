package com.shizuka.launcher.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.shizuka.launcher.data.AppInfo
import com.shizuka.launcher.data.DockSlot
import com.shizuka.launcher.data.LauncherSettings
import com.shizuka.launcher.data.LauncherState
import com.shizuka.launcher.ui.theme.LocalRetroPalette
import com.shizuka.launcher.ui.theme.retroBevel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/** Number of desktop pages shown even on a freshly installed device. */
const val PAGE_COUNT: Int = 5
const val GRID_COLUMNS: Int = 4
const val GRID_ROWS: Int = 4
const val APPS_PER_PAGE: Int = GRID_COLUMNS * GRID_ROWS

/**
 * Full launcher desktop: paged application grids, square page indicators and the dock.
 *
 * The root applies only the status bar inset, reserving a clean strip for the SystemUI
 * taskbar. No background is painted here, so the live Android wallpaper stays visible.
 * Page count is at least [PAGE_COUNT]; overflow pages are appended automatically.
 */
@Composable
fun LauncherScreen(
    state: LauncherState,
    apps: List<AppInfo>,
    settings: LauncherSettings,
    pagerState: PagerState,
    onLaunchApp: (AppInfo) -> Unit,
    onDockSlotClick: (DockSlot) -> Unit,
    onPageChanged: (Int) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenShade: (() -> Unit)?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val allApps = (state as? LauncherState.Ready)?.apps.orEmpty()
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
    LaunchedEffect(pagerState) {
        snapshotFlow {
            if (pagerState.isScrollInProgress) null else pagerState.currentPage
        }
            .filterNotNull()
            .distinctUntilChanged()
            .collect { settledPage -> latestOnPageChanged(settledPage) }
    }

    val coroutineScope = rememberCoroutineScope()

    Box(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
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
                            beyondViewportPageCount = 1,
                        ) { page ->
                            AppGridPage(
                                apps = pages.getOrElse(page) { emptyList() },
                                columns = settings.gridColumns,
                                rows = settings.gridRows,
                                iconSize = settings.iconSizeDp.dp,
                                showLabels = settings.showLabels,
                                onLaunchApp = onLaunchApp,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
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
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp, bottom = 2.dp),
            )

            RetroDock(
                slots = settings.dockSlots,
                apps = allApps,
                onSlotClick = onDockSlotClick,
            )
        }

        // Swipe down in the narrow strip right under the taskbar to pull the shade.
        if (onOpenShade != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(28.dp)
                    .pointerInput(onOpenShade) {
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
                                        onOpenShade()
                                    }
                                }
                                change.consume()
                            },
                        )
                    },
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
 * wallpaper shows through between icons.
 */
@Composable
private fun AppGridPage(
    apps: List<AppInfo>,
    columns: Int,
    rows: Int,
    iconSize: Dp,
    showLabels: Boolean,
    onLaunchApp: (AppInfo) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier) {
        val horizontalPadding = 10.dp
        val verticalPadding = 8.dp
        val cellHeight = ((maxHeight - verticalPadding - verticalPadding) / rows)
            .coerceAtMost(118.dp)
        val maxIconWidth = ((maxWidth - horizontalPadding - horizontalPadding) / columns) - 6.dp
        val fittedIconSize = minOf(iconSize, maxIconWidth).coerceAtLeast(32.dp)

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
                        val app = apps.getOrNull(index)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (app != null) {
                                AppTile(
                                    app = app,
                                    iconSize = fittedIconSize,
                                    showLabel = showLabels,
                                    onClick = { onLaunchApp(app) },
                                    modifier = Modifier.fillMaxSize(),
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
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRetroPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    Column(
        modifier = modifier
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
    modifier: Modifier = Modifier,
) {
    val palette = LocalRetroPalette.current
    Row(
        modifier = modifier.then(
            if (onOpenShade != null) {
                Modifier.pointerInput(onOpenShade) {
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
                                    onOpenShade()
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
