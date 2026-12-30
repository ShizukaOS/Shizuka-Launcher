package com.shizuka.launcher.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.shizuka.launcher.data.AppInfo
import com.shizuka.launcher.data.DockSlot
import com.shizuka.launcher.data.DockSlots
import com.shizuka.launcher.data.IconStyle
import com.shizuka.launcher.data.LauncherSettings
import com.shizuka.launcher.data.PaletteId
import com.shizuka.launcher.data.SettingsRepository
import com.shizuka.launcher.data.SortMode
import com.shizuka.launcher.system.RootAccess
import com.shizuka.launcher.system.RootUiState
import com.shizuka.launcher.ui.theme.LocalRetroPalette
import com.shizuka.launcher.ui.theme.retroBevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

enum class PowerAction(val title: String, val confirm: String) {
    REBOOT("ПЕРЕЗАГРУЗКА", "Перезагрузить устройство?"),
    RECOVERY("RECOVERY", "Загрузиться в режим recovery?"),
    BOOTLOADER("BOOTLOADER", "Загрузиться в bootloader?"),
}

/**
 * "Shizuka Control Panels" — the complete launcher settings window. It is an overlay
 * inside MainActivity, padded below the status bar so the SystemUI taskbar is not covered.
 */
@Composable
fun SettingsWindow(
    settings: LauncherSettings,
    apps: List<AppInfo>,
    repository: SettingsRepository,
    rootState: RootUiState,
    shadeConnected: Boolean,
    onCheckRoot: () -> Unit,
    onReadKsud: () -> Unit,
    onPowerAction: (PowerAction) -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRetroPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var tab by remember { mutableStateOf(0) }
    var dockPickerIndex by remember { mutableStateOf<Int?>(null) }
    var confirmPower by remember { mutableStateOf<PowerAction?>(null) }
    var confirmReset by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        val text = repository.exportJson()
                        context.contentResolver.openOutputStream(uri)?.use { stream ->
                            stream.write(text.toByteArray(Charsets.UTF_8))
                        } ?: error("не удалось открыть файл")
                    }
                }
                statusMessage = result.fold(
                    onSuccess = { "Настройки экспортированы" },
                    onFailure = { "Ошибка экспорта: ${it.message ?: "неизвестно"}" },
                )
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        val text = context.contentResolver.openInputStream(uri)
                            ?.bufferedReader(Charsets.UTF_8)
                            ?.use { it.readText() }
                            ?: error("пустой файл")
                        repository.importJson(text).getOrThrow()
                    }
                }
                statusMessage = result.fold(
                    onSuccess = { "Настройки импортированы" },
                    onFailure = { "Ошибка импорта: ${it.message ?: "неизвестно"}" },
                )
            }
        }
    }

    val windowInteraction = remember { MutableInteractionSource() }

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
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .retroBevel(backgroundColor = palette.window)
                .clickable(
                    interactionSource = windowInteraction,
                    indication = null,
                    onClick = {},
                ),
        ) {
            RetroTitleBar(
                title = "SHIZUKA CONTROL PANELS",
                onClose = onDismiss,
                leading = {
                    Text(
                        text = "[■]",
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
                    .padding(horizontal = 8.dp, vertical = 8.dp),
            ) {
                RetroSegmented(
                    options = listOf("ВИД", "СТОЛ", "ДОК", "ПАНЕЛЬ", "СИСТЕМА"),
                    selectedIndex = tab,
                    onSelect = { tab = it },
                    fontSize = 9.sp,
                )
            }
            RetroDivider()

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                when (tab) {
                    0 -> AppearanceTab(settings, apps, repository)
                    1 -> DesktopTab(settings, apps, repository)
                    2 -> DockTab(
                        settings = settings,
                        repository = repository,
                        onEditSlot = { dockPickerIndex = it },
                    )
                    3 -> PanelTab(
                        settings = settings,
                        repository = repository,
                        shadeConnected = shadeConnected,
                        onOpenNotificationAccess = onOpenNotificationAccess,
                    )
                    else -> SystemTab(
                        settings = settings,
                        repository = repository,
                        rootState = rootState,
                        onCheckRoot = onCheckRoot,
                        onReadKsud = onReadKsud,
                        onPower = { confirmPower = it },
                        onExport = { exportLauncher.launch("shizuka-settings.json") },
                        onImport = { importLauncher.launch(arrayOf("*/*")) },
                        onReset = { confirmReset = true },
                    )
                }
                Spacer(Modifier.heightIn(min = 8.dp))
            }

            statusMessage?.let { message ->
                RetroDivider()
                Text(
                    text = message,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    color = palette.textPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }

    dockPickerIndex?.let { index ->
        DockSlotPickerDialog(
            index = index,
            apps = apps,
            onSelect = { slot ->
                replaceDockSlot(repository, index, slot)
                dockPickerIndex = null
            },
            onDismiss = { dockPickerIndex = null },
        )
    }

    confirmPower?.let { action ->
        ConfirmDialog(
            title = "ПИТАНИЕ // ${action.title}",
            message = action.confirm,
            confirmLabel = "[ ВЫПОЛНИТЬ ]",
            onConfirm = {
                confirmPower = null
                onPowerAction(action)
            },
            onDismiss = { confirmPower = null },
        )
    }

    if (confirmReset) {
        ConfirmDialog(
            title = "СБРОС НАСТРОЕК",
            message = "Вернуть все настройки лаунчера к значениям по умолчанию?",
            confirmLabel = "[ СБРОСИТЬ ]",
            onConfirm = {
                confirmReset = false
                repository.reset()
                statusMessage = "Настройки сброшены"
            },
            onDismiss = { confirmReset = false },
        )
    }
}

@Composable
private fun AppearanceTab(
    settings: LauncherSettings,
    apps: List<AppInfo>,
    repository: SettingsRepository,
) {
    val palette = LocalRetroPalette.current
    RetroSectionTitle("ПАЛИТРА")
    RetroSegmented(
        options = PaletteId.entries.map { it.title },
        selectedIndex = settings.paletteId.ordinal,
        onSelect = { index ->
            repository.update { it.copy(paletteId = PaletteId.entries[index]) }
        },
        fontSize = 8.sp,
    )

    RetroSectionTitle("СТИЛЬ ИКОНОК")
    RetroSegmented(
        options = IconStyle.entries.map { it.title },
        selectedIndex = settings.iconStyle.ordinal,
        onSelect = { index ->
            repository.update { it.copy(iconStyle = IconStyle.entries[index]) }
        },
        fontSize = 8.sp,
    )
    SettingsHint("АВТО: глиф → разбор иконки → монограмма. ГЛИФЫ: только рукописные. СИЛУЭТЫ: контур из иконки. ДИЗЕР: упорядоченный дизер 4×4.")

    RetroSectionTitle("РАЗМЕР ИКОНОК: ${settings.iconSizeDp} DP")
    RetroSlider(
        value = (settings.iconSizeDp - 48) / 24f,
        onValueChange = { fraction ->
            val size = (48f + fraction * 24f).roundToInt().coerceIn(48, 72)
            repository.update { it.copy(iconSizeDp = size) }
        },
        steps = 24,
    )

    RetroCheckbox(
        checked = settings.showLabels,
        onCheckedChange = { checked -> repository.update { it.copy(showLabels = checked) } },
        label = "ПОДПИСИ ПРИЛОЖЕНИЙ",
    )
    RetroCheckbox(
        checked = settings.animations,
        onCheckedChange = { checked -> repository.update { it.copy(animations = checked) } },
        label = "АНИМАЦИЯ ПЕРЕКЛЮЧЕНИЯ СТРАНИЦ И ПЕРЕСТАНОВКИ",
    )

    RetroSectionTitle("ЗАТЕМНЕНИЕ ОБОЕВ: ${settings.wallpaperDim}%")
    RetroSlider(
        value = settings.wallpaperDim / 80f,
        onValueChange = { fraction ->
            val dim = (fraction * 80f).roundToInt().coerceIn(0, 80)
            repository.update { it.copy(wallpaperDim = dim) }
        },
        steps = 80,
    )
    SettingsHint("Полупрозрачный слой поверх живых обоев (0–80 %). Корневой фон остаётся прозрачным.")

    RetroCheckbox(
        checked = settings.showClockWidget,
        onCheckedChange = { checked -> repository.update { it.copy(showClockWidget = checked) } },
        label = "ВИДЖЕТ ЧАСОВ И ДАТЫ",
    )

    if (apps.isNotEmpty()) {
        RetroSectionTitle("ПРЕДПРОСМОТР")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .retroBevel(backgroundColor = palette.panel)
                .padding(8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            apps.take(4).forEach { app ->
                PixelIcon(
                    bitmap = app.icon,
                    modifier = Modifier.size(minOf(settings.iconSizeDp.dp, 56.dp)),
                )
            }
        }
    }
}

@Composable
private fun DesktopTab(
    settings: LauncherSettings,
    apps: List<AppInfo>,
    repository: SettingsRepository,
) {
    RetroSectionTitle("КОЛОНКИ")
    RetroSegmented(
        options = listOf("4", "5"),
        selectedIndex = (settings.gridColumns - 4).coerceIn(0, 1),
        onSelect = { index -> repository.update { it.copy(gridColumns = 4 + index) } },
        fontSize = 10.sp,
    )
    RetroSectionTitle("СТРОКИ")
    RetroSegmented(
        options = listOf("4", "5"),
        selectedIndex = (settings.gridRows - 4).coerceIn(0, 1),
        onSelect = { index -> repository.update { it.copy(gridRows = 4 + index) } },
        fontSize = 10.sp,
    )
    RetroSectionTitle("СОРТИРОВКА")
    RetroSegmented(
        options = SortMode.entries.map { it.title },
        selectedIndex = settings.sortMode.ordinal,
        onSelect = { index -> repository.update { it.copy(sortMode = SortMode.entries[index]) } },
        fontSize = 8.sp,
    )
    SettingsHint("Долгое нажатие на иконку — перетягивание. После перестановки порядок сохраняется как «СВОЙ ПОРЯДОК». Иконку можно перетащить прямо на слот дока, чтобы закрепить приложение.")
    SettingsHint("Свайп вверх по рабочему столу или кнопка [ ПОИСК ] в индикаторе открывает поиск приложений.")
    RetroCheckbox(
        checked = settings.doubleTapSleep,
        onCheckedChange = { checked -> repository.update { it.copy(doubleTapSleep = checked) } },
        label = "ДВОЙНОЙ ТАП ПО ПУСТОЙ ЯЧЕЙКЕ — ВЫКЛЮЧИТЬ ЭКРАН (ROOT)",
    )

    RetroSectionTitle("СКРЫТЫЕ ПРИЛОЖЕНИЯ (${settings.hiddenApps.size})")
    SettingsHint("Отметьте приложение, чтобы скрыть его с рабочего стола. Настройки и док остаются доступны.")
    if (apps.isEmpty()) {
        SettingsHint("Приложения ещё не загружены.")
    } else {
        apps.forEach { app ->
            RetroCheckbox(
                checked = app.key in settings.hiddenApps,
                onCheckedChange = { hide ->
                    repository.update { current ->
                        current.copy(
                            hiddenApps = if (hide) {
                                current.hiddenApps + app.key
                            } else {
                                current.hiddenApps - app.key
                            }
                        )
                    }
                },
                label = app.label,
                fontSize = 11.sp,
            )
        }
    }
}

@Composable
private fun DockTab(
    settings: LauncherSettings,
    repository: SettingsRepository,
    onEditSlot: (Int) -> Unit,
) {
    val palette = LocalRetroPalette.current
    RetroSectionTitle("СЛОТЫ ДОКА")
    SettingsHint("Пять слотов: встроенное действие или закреплённое приложение.")
    SettingsHint("Перетащите иконку с рабочего стола на слот дока, чтобы закрепить приложение. Долгое нажатие на слот — перенос по дока или вынос вверх для удаления закреплённого приложения.")
    for (index in 0 until DockSlots.SLOT_COUNT) {
        val slot = settings.dockSlots.getOrNull(index) ?: DockSlots.DEFAULT[index]
        val title = when (slot) {
            is DockSlot.Builtin -> slot.action.label
            is DockSlot.Pinned -> slot.label
        }
        val subtitle = when (slot) {
            is DockSlot.Builtin -> "ВСТРОЕННЫЙ ЗАПУСК"
            is DockSlot.Pinned -> slot.packageName
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 3.dp)
                .retroBevel(backgroundColor = palette.panel)
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "СЛОТ ${index + 1} // $title",
                    color = palette.textPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    color = palette.textMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            RetroButton(
                text = "ИЗМЕНИТЬ",
                onClick = { onEditSlot(index) },
                fontSize = 9.sp,
                horizontalPadding = 8,
                verticalPadding = 6,
            )
        }
    }
    Spacer(Modifier.heightIn(min = 8.dp))
    RetroButton(
        text = "[ СБРОСИТЬ ДОК ]",
        onClick = { repository.update { it.copy(dockSlots = DockSlots.DEFAULT) } },
        fontSize = 9.sp,
    )
    SettingsHint("Сброс возвращает пять встроенных действий: Терминал, Файлы, Браузер, Камера, Настройки.")
}

@Composable
private fun PanelTab(
    settings: LauncherSettings,
    repository: SettingsRepository,
    shadeConnected: Boolean,
    onOpenNotificationAccess: () -> Unit,
) {
    val palette = LocalRetroPalette.current
    RetroSectionTitle("ШТОРКА УВЕДОМЛЕНИЙ")
    RetroCheckbox(
        checked = settings.shadeEnabled,
        onCheckedChange = { checked -> repository.update { it.copy(shadeEnabled = checked) } },
        label = "СВАЙП ВНИЗ ОТКРЫВАЕТ ШТОРКУ",
    )
    Spacer(Modifier.heightIn(min = 4.dp))
    Text(
        text = if (shadeConnected) {
            "СЛУШАТЕЛЬ УВЕДОМЛЕНИЙ: ПОДКЛЮЧЁН"
        } else {
            "СЛУШАТЕЛЬ УВЕДОМЛЕНИЙ: НЕ ПОДКЛЮЧЁН"
        },
        color = if (shadeConnected) palette.textPrimary else palette.textMuted,
        fontFamily = FontFamily.Monospace,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Bold,
    )
    Spacer(Modifier.heightIn(min = 6.dp))
    Row(modifier = Modifier.fillMaxWidth()) {
        RetroButton(
            text = "[ ДОСТУП К УВЕДОМЛЕНИЯМ ]",
            onClick = onOpenNotificationAccess,
            modifier = Modifier.weight(1f),
            fontSize = 10.sp,
        )
    }
    Spacer(Modifier.heightIn(min = 6.dp))
    SettingsHint("Свайп вниз в верхней зоне экрана или по индикатору страниц открывает шторку. Закрытие — кнопка [x], клик по затемнению или Back.")
    SettingsHint("Быстрые действия в шторке: WI-FI, ДАННЫЕ, САМОЛЁТ, BLUETOOTH. Без root они открывают системные настройки.")
    SettingsHint("Уведомления группируются по приложениям: иконка, счётчик, сворачивание группы, кнопки действий и открытие уведомления нажатием.")
}

@Composable
private fun SystemTab(
    settings: LauncherSettings,
    repository: SettingsRepository,
    rootState: RootUiState,
    onCheckRoot: () -> Unit,
    onReadKsud: () -> Unit,
    onPower: (PowerAction) -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onReset: () -> Unit,
) {
    val palette = LocalRetroPalette.current
    RetroSectionTitle("ROOT-ИНТЕГРАЦИЯ")
    RetroCheckbox(
        checked = settings.rootCommandsEnabled,
        onCheckedChange = { checked -> repository.update { it.copy(rootCommandsEnabled = checked) } },
        label = "РАЗРЕШИТЬ ROOT-КОМАНДЫ (SU)",
    )

    val managersText = if (rootState.managers.isEmpty()) {
        "МЕНЕДЖЕР ROOT: НЕ ОБНАРУЖЕН"
    } else {
        rootState.managers.joinToString("\n") { info ->
            val version = info.versionName?.trim()?.takeIf { it.isNotBlank() }?.let { raw ->
                if (raw.startsWith("v", ignoreCase = true)) " $raw" else " v$raw"
            }.orEmpty()
            "${info.manager.title}$version"
        }
    }
    Text(
        text = managersText,
        color = palette.textPrimary,
        fontFamily = FontFamily.Monospace,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
    )
    Spacer(Modifier.heightIn(min = 4.dp))
    val accessText = when (rootState.rootAccess) {
        RootAccess.UNKNOWN -> "SU: НЕ ПРОВЕРЯЛСЯ"
        RootAccess.GRANTED -> "SU: ДОСТУП ЕСТЬ (uid=0)"
        RootAccess.DENIED -> "SU: НЕТ ДОСТУПА"
    }
    Text(
        text = accessText,
        color = palette.textPrimary,
        fontFamily = FontFamily.Monospace,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Bold,
    )
    rootState.ksudVersion?.let { version ->
        Text(
            text = "KSUD: $version",
            color = palette.textMuted,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            lineHeight = 14.sp,
        )
    }
    rootState.message?.let { message ->
        Text(
            text = message,
            color = palette.textMuted,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            lineHeight = 14.sp,
        )
    }
    Spacer(Modifier.heightIn(min = 6.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        RetroButton(
            text = "ПРОВЕРИТЬ SU",
            onClick = onCheckRoot,
            modifier = Modifier.weight(1f),
            enabled = !rootState.busy,
            fontSize = 9.sp,
            horizontalPadding = 4,
        )
        RetroButton(
            text = "ВЕРСИЯ KSUD",
            onClick = onReadKsud,
            modifier = Modifier.weight(1f),
            enabled = !rootState.busy,
            fontSize = 9.sp,
            horizontalPadding = 4,
        )
    }

    RetroSectionTitle("ПИТАНИЕ")
    SettingsHint("Только allowlist-команды RootShell; требуются включённые root-команды и подтверждение.")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PowerAction.entries.forEach { action ->
            RetroButton(
                text = action.title,
                onClick = { onPower(action) },
                modifier = Modifier.weight(1f),
                enabled = settings.rootCommandsEnabled && !rootState.busy,
                fontSize = 8.sp,
                horizontalPadding = 2,
                verticalPadding = 7,
            )
        }
    }

    RetroSectionTitle("НАСТРОЙКИ ФАЙЛОМ")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        RetroButton(
            text = "[ ЭКСПОРТ ]",
            onClick = onExport,
            modifier = Modifier.weight(1f),
            fontSize = 9.sp,
            horizontalPadding = 4,
        )
        RetroButton(
            text = "[ ИМПОРТ ]",
            onClick = onImport,
            modifier = Modifier.weight(1f),
            fontSize = 9.sp,
            horizontalPadding = 4,
        )
    }
    Spacer(Modifier.heightIn(min = 6.dp))
    RetroButton(
        text = "[ СБРОСИТЬ ВСЁ ]",
        onClick = onReset,
        fontSize = 9.sp,
    )
    SettingsHint("Файл настроек: JSON schema 1 (shizuka-settings.json).")
}

@Composable
private fun SettingsHint(text: String) {
    val palette = LocalRetroPalette.current
    Text(
        text = text,
        modifier = Modifier.padding(top = 2.dp, bottom = 4.dp),
        color = palette.textMuted,
        fontFamily = FontFamily.Monospace,
        fontSize = 9.sp,
        lineHeight = 13.sp,
    )
}

@Composable
private fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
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
                .padding(horizontal = 24.dp)
                .retroBevel(backgroundColor = palette.window),
        ) {
            RetroTitleBar(title = title, onClose = onDismiss)
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = message,
                    color = palette.textPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
                Spacer(Modifier.heightIn(min = 10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RetroButton(text = "[ ОТМЕНА ]", onClick = onDismiss)
                    Spacer(Modifier.width(8.dp))
                    RetroButton(text = confirmLabel, onClick = onConfirm)
                }
            }
        }
    }
}

@Composable
private fun DockSlotPickerDialog(
    index: Int,
    apps: List<AppInfo>,
    onSelect: (DockSlot) -> Unit,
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
                .padding(horizontal = 16.dp)
                .heightIn(max = 560.dp)
                .retroBevel(backgroundColor = palette.window),
        ) {
            RetroTitleBar(title = "СЛОТ ${index + 1} // ВЫБОР ЦЕЛИ", onClose = onDismiss)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(10.dp),
            ) {
                RetroSectionTitle("ВСТРОЕННЫЕ")
                DockAction.entries.forEach { action ->
                    PickerOptionRow(
                        label = action.label,
                        subtitle = "ВСТРОЕННЫЙ ЗАПУСК",
                        onClick = { onSelect(DockSlot.Builtin(action)) },
                        leading = {
                            DockGlyph(
                                action = action,
                                color = palette.textPrimary,
                                modifier = Modifier.size(22.dp),
                            )
                        },
                    )
                }
                RetroSectionTitle("ПРИЛОЖЕНИЯ (${apps.size})")
                if (apps.isEmpty()) {
                    SettingsHint("Список приложений пуст.")
                } else {
                    apps.forEach { app ->
                        PickerOptionRow(
                            label = app.label,
                            subtitle = app.packageName,
                            onClick = {
                                onSelect(
                                    DockSlot.Pinned(
                                        packageName = app.packageName,
                                        activityName = app.activityName,
                                        label = app.label,
                                    )
                                )
                            },
                            leading = {
                                PixelIcon(
                                    bitmap = app.icon,
                                    modifier = Modifier.size(22.dp),
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerOptionRow(
    label: String,
    subtitle: String,
    onClick: () -> Unit,
    leading: @Composable () -> Unit,
) {
    val palette = LocalRetroPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 4.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                color = palette.textPrimary,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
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

private fun replaceDockSlot(
    repository: SettingsRepository,
    index: Int,
    slot: DockSlot,
) {
    repository.update { current ->
        current.copy(dockSlots = DockSlots.replace(current.dockSlots, index, slot))
    }
}
