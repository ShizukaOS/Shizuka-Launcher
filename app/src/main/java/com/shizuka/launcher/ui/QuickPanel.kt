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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shizuka.launcher.system.QuickAction
import com.shizuka.launcher.system.QuickState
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
                        text = "УВЕДОМЛЕНИЯ (${notifications.size})",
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
                            items = notifications,
                            key = { _, notification -> notification.key },
                        ) { index, notification ->
                            if (index > 0) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp)
                                        .height(1.dp)
                                        .background(palette.border.copy(alpha = 0.45f)),
                                )
                            }
                            NotificationRow(notification = notification)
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
private fun NotificationRow(notification: ShadeNotification) {
    val palette = LocalRetroPalette.current
    val time = remember(notification.postedAt) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(notification.postedAt))
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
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
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
