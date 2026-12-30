package com.shizuka.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shizuka.launcher.system.QuickAction
import com.shizuka.launcher.system.QuickState
import com.shizuka.launcher.system.ShadeGroup
import com.shizuka.launcher.system.ShadeGrouping
import com.shizuka.launcher.system.ShadeNotification
import com.shizuka.launcher.system.ShadeRepository
import com.shizuka.launcher.ui.theme.LocalRetroPalette
import com.shizuka.launcher.ui.theme.retroBevel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pull-down Quick Panel / notification shade. It is drawn below the status bar inset
 * so the external SystemUI taskbar stays visible and tappable.
 *
 * Notifications are grouped by package ([ShadeGrouping]); each card shows the app icon,
 * opens the notification content on tap and offers inline action buttons.
 */
@Composable
fun QuickPanel(
    quickState: QuickState,
    rootCommandsEnabled: Boolean,
    onToggleQuick: (QuickAction) -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onOpenSettings: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRetroPalette.current
    val notifications by ShadeRepository.notifications.collectAsState()
    val connected by ShadeRepository.connected.collectAsState()
    val groups = remember(notifications) { ShadeGrouping.group(notifications) }
    var collapsedPackages by remember { mutableStateOf<Set<String>>(emptySet()) }
    val panelInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .background(palette.scrim)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClose,
            )
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .align(Alignment.TopCenter)
                .retroBevel(backgroundColor = palette.window)
                .clickable(
                    interactionSource = panelInteraction,
                    indication = null,
                    onClick = {},
                ),
        ) {
            RetroTitleBar(
                title = "ЦЕНТР УПРАВЛЕНИЯ // SHIZUKA SHADE",
                onClose = onClose,
                leading = {
                    Text(
                        text = "[≡]",
                        color = palette.textPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                },
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    QuickToggleButton(
                        action = QuickAction.WIFI,
                        enabled = quickState.wifiEnabled,
                        onClick = { onToggleQuick(QuickAction.WIFI) },
                        modifier = Modifier.weight(1f),
                    )
                    QuickToggleButton(
                        action = QuickAction.DATA,
                        enabled = quickState.dataEnabled,
                        onClick = { onToggleQuick(QuickAction.DATA) },
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    QuickToggleButton(
                        action = QuickAction.AIRPLANE,
                        enabled = quickState.airplaneMode,
                        onClick = { onToggleQuick(QuickAction.AIRPLANE) },
                        modifier = Modifier.weight(1f),
                    )
                    QuickToggleButton(
                        action = QuickAction.BLUETOOTH,
                        enabled = quickState.bluetoothEnabled,
                        onClick = { onToggleQuick(QuickAction.BLUETOOTH) },
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (rootCommandsEnabled) {
                        "ROOT-КОМАНДЫ ВКЛЮЧЕНЫ // ПЕРЕКЛЮЧАТЕЛИ РАБОТАЮТ ЧЕРЕЗ SU"
                    } else {
                        "ROOT ВЫКЛЮЧЕН // WI-FI, САМОЛЁТ И BT ОТКРОЮТ НАСТРОЙКИ"
                    },
                    color = palette.textMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 8.sp,
                    lineHeight = 11.sp,
                    fontWeight = FontWeight.Medium,
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (groups.isEmpty()) {
                            "УВЕДОМЛЕНИЯ (0)"
                        } else {
                            "УВЕДОМЛЕНИЯ (${notifications.size}) // ГРУПП: ${groups.size}"
                        },
                        modifier = Modifier.weight(1f),
                        color = palette.textPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    if (notifications.isNotEmpty()) {
                        Text(
                            text = "[ ОЧИСТИТЬ ]",
                            modifier = Modifier
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    role = Role.Button,
                                    onClick = { ShadeRepository.requestDismissAll() },
                                )
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            color = palette.textMuted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                when {
                    !connected -> Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .retroBevel(backgroundColor = palette.panel)
                            .padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = "СЛУШАТЕЛЬ УВЕДОМЛЕНИЙ НЕ ПОДКЛЮЧЁН",
                            color = palette.textPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Выдайте Shizuka Launcher доступ к уведомлениям, чтобы видеть их в этой шторке.",
                            color = palette.textMuted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            lineHeight = 14.sp,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(12.dp))
                        RetroButton(
                            text = "[ ДОСТУП К УВЕДОМЛЕНИЯМ ]",
                            onClick = onOpenNotificationAccess,
                        )
                    }

                    notifications.isEmpty() -> Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .retroBevel(backgroundColor = palette.panel),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "[ НЕТ УВЕДОМЛЕНИЙ ]",
                            color = palette.textMuted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    else -> LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .retroBevel(backgroundColor = palette.panel)
                            .padding(2.dp),
                    ) {
                        itemsIndexed(
                            items = groups,
                            key = { _, group -> group.packageName },
                        ) { index, group ->
                            NotificationGroup(
                                group = group,
                                collapsed = group.packageName in collapsedPackages,
                                showDivider = index > 0,
                                onToggleCollapsed = {
                                    collapsedPackages = if (group.packageName in collapsedPackages) {
                                        collapsedPackages - group.packageName
                                    } else {
                                        collapsedPackages + group.packageName
                                    }
                                },
                                onDismissGroup = {
                                    group.notifications.forEach { notification ->
                                        ShadeRepository.requestDismiss(notification.key)
                                    }
                                },
                                onOpen = onClose,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    RetroButton(
                        text = "[ НАСТРОЙКИ ]",
                        onClick = onOpenSettings,
                        modifier = Modifier.weight(1f),
                        fontSize = 10.sp,
                    )
                    RetroButton(
                        text = "[ СВЕРНУТЬ ]",
                        onClick = onClose,
                        modifier = Modifier.weight(1f),
                        fontSize = 10.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickToggleButton(
    action: QuickAction,
    enabled: Boolean?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val status = when (enabled) {
        true -> "ВКЛ"
        false -> "ВЫКЛ"
        null -> "?"
    }
    RetroButton(
        text = "${action.title}: $status",
        onClick = onClick,
        modifier = modifier,
        selected = enabled == true,
        fontSize = 9.sp,
        horizontalPadding = 4,
        verticalPadding = 8,
    )
}

@Composable
private fun NotificationGroup(
    group: ShadeGroup,
    collapsed: Boolean,
    showDivider: Boolean,
    onToggleCollapsed: () -> Unit,
    onDismissGroup: () -> Unit,
    onOpen: () -> Unit,
) {
    val palette = LocalRetroPalette.current
    Column(modifier = Modifier.fillMaxWidth()) {
        if (showDivider) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .height(1.dp)
                    .background(palette.border.copy(alpha = 0.45f)),
            )
        }
        if (group.notifications.size == 1) {
            NotificationCard(
                notification = group.notifications.first(),
                showAppHeader = true,
                onOpen = onOpen,
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onToggleCollapsed,
                    )
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NotificationIcon(
                    icon = group.icon,
                    fallbackLabel = group.appLabel,
                    size = 18,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "${group.appLabel.uppercase(Locale.getDefault())} (${group.notifications.size})",
                    modifier = Modifier.weight(1f),
                    color = palette.textPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (collapsed) "[ РАЗВЕРНУТЬ ]" else "[ СВЕРНУТЬ ]",
                    color = palette.textMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 8.sp,
                    lineHeight = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "[x]",
                    modifier = Modifier
                        .testTag("shade_dismiss_group")
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                            onClick = onDismissGroup,
                        )
                        .padding(start = 8.dp, top = 2.dp, bottom = 2.dp),
                    color = palette.textPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            if (!collapsed) {
                group.notifications.forEach { notification ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp)
                            .height(1.dp)
                            .background(palette.border.copy(alpha = 0.25f)),
                    )
                    NotificationCard(
                        notification = notification,
                        showAppHeader = false,
                        onOpen = onOpen,
                    )
                }
            }
        }
    }
}

@Composable
private fun NotificationIcon(
    icon: ImageBitmap?,
    fallbackLabel: String,
    size: Int,
) {
    val palette = LocalRetroPalette.current
    if (icon != null) {
        PixelIcon(
            bitmap = icon,
            modifier = Modifier.size(size.dp),
        )
    } else {
        Box(
            modifier = Modifier
                .size(size.dp)
                .retroBevel(backgroundColor = palette.window),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = fallbackLabel.take(1).uppercase(Locale.getDefault()).ifEmpty { "?" },
                color = palette.textPrimary,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                lineHeight = 10.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun NotificationCard(
    notification: ShadeNotification,
    showAppHeader: Boolean,
    onOpen: () -> Unit,
) {
    val palette = LocalRetroPalette.current
    val time = remember(notification.postedAt) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(notification.postedAt))
    }
    val openable = notification.hasContentIntent
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("shade_notification_${notification.key}")
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = openable,
                role = Role.Button,
                onClick = {
                    ShadeRepository.requestOpen(notification.key)
                    onOpen()
                },
            )
            .padding(
                start = if (showAppHeader) 8.dp else 18.dp,
                end = 8.dp,
                top = 6.dp,
                bottom = 6.dp,
            ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (showAppHeader) {
                NotificationIcon(
                    icon = notification.icon,
                    fallbackLabel = notification.appLabel,
                    size = 18,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = notification.appLabel.uppercase(Locale.getDefault()),
                    modifier = Modifier.weight(1f),
                    color = palette.textMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.width(6.dp))
            Text(
                text = time,
                color = palette.textMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                lineHeight = 12.sp,
            )
            Text(
                text = "[x]",
                modifier = Modifier
                    .testTag("shade_dismiss_${notification.key}")
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = { ShadeRepository.requestDismiss(notification.key) },
                    )
                    .padding(start = 8.dp, top = 2.dp, bottom = 2.dp),
                color = palette.textPrimary,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        if (notification.title.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = notification.title,
                color = palette.textPrimary,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (notification.text.isNotBlank()) {
            Spacer(Modifier.height(1.dp))
            Text(
                text = notification.text,
                color = palette.textPrimary,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                lineHeight = 13.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (notification.actions.isNotEmpty()) {
            Spacer(Modifier.height(5.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                notification.actions.forEachIndexed { actionIndex, action ->
                    RetroButton(
                        text = action.uppercase(Locale.getDefault()),
                        onClick = {
                            ShadeRepository.requestAction(notification.key, actionIndex)
                            onOpen()
                        },
                        modifier = Modifier.weight(1f),
                        fontSize = 8.sp,
                        horizontalPadding = 3,
                        verticalPadding = 5,
                    )
                }
            }
        }
    }
}
