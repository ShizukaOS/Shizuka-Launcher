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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.shizuka.launcher.data.AppInfo
import com.shizuka.launcher.data.DockSlot
import com.shizuka.launcher.data.DockSlots
import com.shizuka.launcher.data.MAX_CUSTOM_LABEL_LENGTH
import com.shizuka.launcher.ui.theme.LocalRetroPalette
import com.shizuka.launcher.ui.theme.retroBevel

/**
 * Niagara-style bottom sheet shown after a long-press on a desktop app tile without
 * dragging. The header carries the icon, display name and quick actions (rename and
 * app info); the rows cover the launcher's equivalents of Niagara's app menu:
 * dock pinning ("favorites"), hide, uninstall (or a system-app explanation), an
 * expandable "ЕЩЁ" section and the home-screen settings shortcut.
 */
@Composable
fun AppContextSheet(
    app: AppInfo,
    originalLabel: String,
    isSystemApp: Boolean,
    pinnedSlot: Int?,
    dockSlots: List<DockSlot>,
    onPinToSlot: (Int) -> Unit,
    onUnpin: () -> Unit,
    onHide: () -> Unit,
    onUninstall: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onRename: (String) -> Unit,
    onOpenUsageAccess: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRetroPalette.current
    val panelInteraction = remember { MutableInteractionSource() }
    var pinExpanded by remember(app.key) { mutableStateOf(false) }
    var moreExpanded by remember(app.key) { mutableStateOf(false) }
    var confirmHide by remember(app.key) { mutableStateOf(false) }
    var renaming by remember(app.key) { mutableStateOf(false) }
    var renameText by remember(app.key) { mutableStateOf(app.label) }

    fun saveRename() {
        val value = renameText.trim().take(MAX_CUSTOM_LABEL_LENGTH)
        renaming = false
        onRename(value)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .background(palette.scrim)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            )
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .retroBevel(backgroundColor = palette.window)
                .clickable(
                    interactionSource = panelInteraction,
                    indication = null,
                    onClick = {},
                )
                .testTag("app_menu_sheet"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PixelIcon(
                        bitmap = app.icon,
                        modifier = Modifier.size(40.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = app.label,
                            color = palette.textPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 14.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = app.packageName,
                            color = palette.textMuted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp,
                            lineHeight = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    HeaderActionButton(
                        glyph = "✎",
                        description = "Переименовать",
                        onClick = { renaming = true },
                        modifier = Modifier.testTag("app_menu_rename"),
                    )
                    Spacer(Modifier.width(6.dp))
                    HeaderActionButton(
                        glyph = "i",
                        description = "О приложении",
                        onClick = onOpenAppInfo,
                        modifier = Modifier.testTag("app_menu_info"),
                    )
                }

                Spacer(Modifier.height(8.dp))
                RetroDivider()

                if (confirmHide) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                    ) {
                        Text(
                            text = "СКРЫТЬ ПРИЛОЖЕНИЕ?",
                            color = palette.textPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            lineHeight = 17.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = buildString {
                                append("Вы хотите скрыть «")
                                append(app.label)
                                append("»? Оно останется установленным и будет убрано с рабочего стола")
                                if (pinnedSlot != null) append(" и из дока")
                                append(". Вернуть можно в настройках: СТОЛ → СКРЫТЫЕ ПРИЛОЖЕНИЯ.")
                            },
                            color = palette.textMuted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            lineHeight = 15.sp,
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            RetroButton(
                                text = "[ ОТМЕНА ]",
                                onClick = { confirmHide = false },
                                modifier = Modifier.weight(1f),
                                fontSize = 10.sp,
                            )
                            RetroButton(
                                text = "[ СКРЫТЬ ]",
                                onClick = onHide,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("app_menu_confirm_hide"),
                                fontSize = 10.sp,
                            )
                        }
                    }
                } else {
                    if (pinnedSlot != null) {
                        AppMenuRow(
                            title = "ОТКРЕПИТЬ ОТ ДОКА",
                            summary = "ЗАКРЕПЛЕНО В СЛОТЕ ${pinnedSlot + 1}",
                            glyph = "[-]",
                            onClick = onUnpin,
                            modifier = Modifier.testTag("app_menu_unpin"),
                        )
                    }
                    AppMenuRow(
                        title = "ЗАКРЕПИТЬ В ДОКЕ",
                        summary = if (pinnedSlot != null) {
                            "ПЕРЕЗАКРЕПИТЬ В ДРУГОМ СЛОТЕ"
                        } else {
                            "ВЫБРАТЬ СЛОТ ДОКА (1–5)"
                        },
                        glyph = "[+]",
                        onClick = { pinExpanded = !pinExpanded },
                        modifier = Modifier.testTag("app_menu_pin"),
                    )
                    if (pinExpanded) {
                        val normalized = DockSlots.normalized(dockSlots)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 28.dp, bottom = 4.dp),
                        ) {
                            for (index in 0 until DockSlots.SLOT_COUNT) {
                                val slot = normalized[index]
                                val slotTitle = when (slot) {
                                    is DockSlot.Builtin -> slot.action.label
                                    is DockSlot.Pinned -> slot.label
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("app_menu_pin_slot_$index")
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            role = Role.Button,
                                            onClick = { onPinToSlot(index) },
                                        )
                                        .padding(horizontal = 4.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "СЛОТ ${index + 1}",
                                        color = palette.textPrimary,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        lineHeight = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = slotTitle,
                                        modifier = Modifier.weight(1f),
                                        color = palette.textMuted,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 9.sp,
                                        lineHeight = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                    AppMenuRow(
                        title = "СКРЫТЬ ПРИЛОЖЕНИЕ",
                        summary = "ОСТАНЕТСЯ УСТАНОВЛЕННЫМ",
                        glyph = "[x]",
                        onClick = { confirmHide = true },
                        modifier = Modifier.testTag("app_menu_hide"),
                    )
                    if (isSystemApp) {
                        AppMenuRow(
                            title = "УДАЛИТЬ",
                            summary = "Это системное приложение, его нельзя удалить.",
                            glyph = "[!]",
                            enabled = false,
                            onClick = null,
                            modifier = Modifier.testTag("app_menu_uninstall_disabled"),
                        )
                    } else {
                        AppMenuRow(
                            title = "УДАЛИТЬ",
                            summary = "ОТКРОЕТСЯ СИСТЕМНОЕ ПОДТВЕРЖДЕНИЕ",
                            glyph = "[!]",
                            onClick = onUninstall,
                            modifier = Modifier.testTag("app_menu_uninstall"),
                        )
                    }
                    AppMenuRow(
                        title = if (moreExpanded) "СВЕРНУТЬ" else "ЕЩЁ",
                        glyph = if (moreExpanded) "[^]" else "[v]",
                        onClick = { moreExpanded = !moreExpanded },
                        modifier = Modifier.testTag("app_menu_more"),
                    )
                    if (moreExpanded) {
                        AppMenuRow(
                            title = "ПЕРЕИМЕНОВАТЬ",
                            summary = "ЗАДАТЬ СВОЁ НАЗВАНИЕ",
                            glyph = "[A]",
                            onClick = { renaming = true },
                            modifier = Modifier.testTag("app_menu_more_rename"),
                        )
                        AppMenuRow(
                            title = "О ПРИЛОЖЕНИИ",
                            summary = "СИСТЕМНЫЕ НАСТРОЙКИ ПРИЛОЖЕНИЯ",
                            glyph = "[i]",
                            onClick = onOpenAppInfo,
                            modifier = Modifier.testTag("app_menu_more_info"),
                        )
                        AppMenuRow(
                            title = "ЭКРАННОЕ ВРЕМЯ",
                            summary = "СТАТИСТИКА ИСПОЛЬЗОВАНИЯ",
                            glyph = "[T]",
                            onClick = onOpenUsageAccess,
                            modifier = Modifier.testTag("app_menu_more_usage"),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    RetroDivider()
                    AppMenuRow(
                        title = "НАСТРОЙКИ ГЛАВНОГО ЭКРАНА",
                        glyph = "[■]",
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("app_menu_settings"),
                    )
                }
            }
        }
    }

    if (renaming) {
        Dialog(
            onDismissRequest = { renaming = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .retroBevel(backgroundColor = palette.window),
            ) {
                RetroTitleBar(
                    title = "ПЕРЕИМЕНОВАТЬ // ${app.label}",
                    onClose = { renaming = false },
                )
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "НОВОЕ НАЗВАНИЕ (ПУСТО — ВЕРНУТЬ «$originalLabel»)",
                        color = palette.textMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        lineHeight = 13.sp,
                    )
                    Spacer(Modifier.height(6.dp))
                    BasicTextField(
                        value = renameText,
                        onValueChange = { renameText = it.take(MAX_CUSTOM_LABEL_LENGTH) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("app_menu_rename_field")
                            .retroBevel(backgroundColor = palette.panel, inset = true)
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        singleLine = true,
                        textStyle = TextStyle(
                            color = palette.textPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        cursorBrush = SolidColor(palette.textPrimary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { saveRename() }),
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RetroButton(
                            text = "[ ОТМЕНА ]",
                            onClick = { renaming = false },
                        )
                        Spacer(Modifier.width(8.dp))
                        RetroButton(
                            text = "[ СОХРАНИТЬ ]",
                            onClick = { saveRename() },
                            modifier = Modifier.testTag("app_menu_rename_save"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderActionButton(
    glyph: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRetroPalette.current
    Box(
        modifier = modifier
            .size(32.dp)
            .retroBevel(backgroundColor = palette.panel)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = glyph,
            color = palette.textPrimary,
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun AppMenuRow(
    title: String,
    glyph: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
) {
    val palette = LocalRetroPalette.current
    val clickable = enabled && onClick != null
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = clickable,
                role = Role.Button,
                onClick = { onClick?.invoke() },
            )
            .padding(horizontal = 4.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = glyph,
            color = if (enabled) palette.textPrimary else palette.textMuted,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (enabled) palette.textPrimary else palette.textMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (summary != null) {
                Text(
                    text = summary,
                    color = palette.textMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    lineHeight = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
