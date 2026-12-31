package com.shizuka.launcher

import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.shizuka.launcher.data.AppInfo
import com.shizuka.launcher.data.AppOrdering
import com.shizuka.launcher.data.AppRepository
import com.shizuka.launcher.data.DockSlot
import com.shizuka.launcher.data.DockSlots
import com.shizuka.launcher.data.LauncherState
import com.shizuka.launcher.data.MAX_CUSTOM_LABEL_LENGTH
import com.shizuka.launcher.data.RetroGlyph
import com.shizuka.launcher.data.RetroGlyphLibrary
import com.shizuka.launcher.data.RetroIconGenerator
import com.shizuka.launcher.data.SettingsRepository
import com.shizuka.launcher.data.SortMode
import com.shizuka.launcher.system.RootAccess
import com.shizuka.launcher.system.RootCommand
import com.shizuka.launcher.system.RootShell
import com.shizuka.launcher.system.RootStatusRepository
import com.shizuka.launcher.system.RootUiState
import com.shizuka.launcher.ui.AppContextSheet
import com.shizuka.launcher.ui.AppSearchOverlay
import com.shizuka.launcher.ui.DockAction
import com.shizuka.launcher.ui.LauncherScreen
import com.shizuka.launcher.ui.PAGE_COUNT
import com.shizuka.launcher.ui.PowerAction
import com.shizuka.launcher.ui.RetroAppPickerDialog
import com.shizuka.launcher.ui.SettingsWindow
import com.shizuka.launcher.ui.theme.RetroPalettes
import com.shizuka.launcher.ui.theme.ShizukaTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Single home activity of the launcher.
 *
 * The window itself is transparent (Theme.Wallpaper.NoTitleBar.Fullscreen) and draws
 * edge-to-edge without painting an opaque background, so the live Android wallpaper
 * remains visible behind the desktop. The top status bar strip is left empty for the
 * separate SystemUI taskbar module, which talks to this activity through broadcasts:
 *
 *  - incoming: com.retrorice.SWITCH_PAGE with Int extra "page" -> animateScrollToPage();
 *  - outgoing: com.retrorice.PAGE_CHANGED with Int extra "page" -> current settled page.
 */
class MainActivity : ComponentActivity() {

    private enum class Overlay {
        NONE,
        SETTINGS,
        SEARCH,
    }

    private val pageSwitchRequests = Channel<Int>(Channel.CONFLATED)
    private var switchPageReceiverRegistered = false
    private var packageChangeReceiverRegistered = false
    private var packageChangeTick by mutableIntStateOf(0)
    private var homeResetTick by mutableIntStateOf(0)

    private val switchPageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ACTION_SWITCH_PAGE) return
            val requestedPage = intent.getIntExtra(EXTRA_PAGE, INVALID_PAGE)
            if (requestedPage >= 0) {
                Log.d(TAG, "SWITCH_PAGE -> $requestedPage")
                pageSwitchRequests.trySend(requestedPage)
            }
        }
    }

    private val packageChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_PACKAGE_ADDED,
                Intent.ACTION_PACKAGE_REMOVED,
                Intent.ACTION_PACKAGE_CHANGED,
                Intent.ACTION_PACKAGE_REPLACED,
                -> packageChangeTick++
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureEdgeToEdgeWallpaperWindow()

        setContent {
            val context = LocalContext.current
            val settingsRepository = remember { SettingsRepository(context) }
            val settings by settingsRepository.settings.collectAsState()
            val palette = remember(settings.paletteId) { RetroPalettes.byId(settings.paletteId) }

            ShizukaTheme(palette = palette) {
                val repository = remember { AppRepository.get(context) }
                val scope = rememberCoroutineScope()

                var reloadToken by remember { mutableIntStateOf(0) }
                var overlay by remember { mutableStateOf(Overlay.NONE) }
                var pickerForAction by remember { mutableStateOf<DockAction?>(null) }
                var rootState by remember { mutableStateOf(RootUiState()) }
                var contextAppKey by remember { mutableStateOf<String?>(null) }

                // Pressing the system Home button while a panel/menu is open returns to
                // the desktop instead of leaving the overlay on top of the home screen.
                LaunchedEffect(homeResetTick) {
                    if (homeResetTick > 0) {
                        overlay = Overlay.NONE
                        contextAppKey = null
                        pickerForAction = null
                    }
                }
                val dataRevision = remember(reloadToken, packageChangeTick) {
                    reloadToken to packageChangeTick
                }

                val cachedApps = remember(settings.iconStyle, settings.paletteId) {
                    repository.cachedApps(settings.iconStyle, settings.paletteId)
                }
                val launcherState by produceState<LauncherState>(
                    initialValue = when {
                        cachedApps == null -> LauncherState.Loading
                        cachedApps.isEmpty() -> LauncherState.Empty
                        else -> LauncherState.Ready(cachedApps)
                    },
                    key1 = settings.iconStyle,
                    key2 = settings.paletteId,
                    key3 = dataRevision,
                ) {
                    // Keep the already rendered desktop on screen while refreshing
                    // (style/palette switch or activity recreation); only show the
                    // loading panel when there is nothing to display yet.
                    if (value !is LauncherState.Ready) value = LauncherState.Loading
                    value = try {
                        val startedAt = android.os.SystemClock.elapsedRealtime()
                        val loaded = repository.loadLaunchableApps(settings, palette)
                        Log.d(TAG, "loadLaunchableApps: ${android.os.SystemClock.elapsedRealtime() - startedAt}ms, ${loaded.size} apps")
                        if (loaded.isEmpty()) LauncherState.Empty else LauncherState.Ready(loaded)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        Log.e(TAG, "Unable to load launchable apps", error)
                        LauncherState.Error(error.message ?: "Не удалось загрузить приложения")
                    }
                }

                val rawApps = (launcherState as? LauncherState.Ready)?.apps.orEmpty()
                val allApps = remember(rawApps, settings.customLabels) {
                    rawApps.map { app ->
                        val custom = settings.customLabels[app.key]
                        if (custom != null) app.copy(label = custom) else app
                    }
                }
                val settingsTile = remember(settings.paletteId) {
                    val icon = RetroIconGenerator.canvasToBitmap(
                        RetroGlyphLibrary.render(RetroGlyph.CONTROLS),
                        palette.iconTones,
                    )
                    AppInfo(
                        label = "Shizuka",
                        packageName = context.packageName,
                        activityName = SETTINGS_TILE_ACTIVITY,
                        icon = icon,
                    )
                }
                val visibleApps = remember(
                    allApps,
                    settings.hiddenApps,
                    settings.sortMode,
                    settings.appOrder,
                    settings.launchCounts,
                    settingsTile,
                ) {
                    // allApps already carries custom display labels, so ordering,
                    // search and the dock all see the same renamed text.
                    val filtered = allApps.filterNot { it.key in settings.hiddenApps }
                    val positions = settings.appOrder.withIndex()
                        .associate { (index, key) -> key to index }
                    val orderedReal = AppOrdering.order(
                        items = filtered,
                        mode = settings.sortMode,
                        key = { it.key },
                        label = { it.label },
                        launchCounts = settings.launchCounts,
                        appOrder = settings.appOrder,
                    )
                    if (settings.sortMode == SortMode.CUSTOM) {
                        (listOf(settingsTile) + orderedReal).sortedWith(
                            compareBy<AppInfo> {
                                positions[it.key]
                                    ?: if (it.key == settingsTile.key) -1 else Int.MAX_VALUE
                            }.thenBy { it.label.lowercase(Locale.getDefault()) }
                        )
                    } else {
                        listOf(settingsTile) + orderedReal
                    }
                }

                // Five pages by contract; overflow pages appear only when the current
                // grid cannot fit every visible app, so no app is ever dropped.
                val pageCount = maxOf(
                    PAGE_COUNT,
                    (visibleApps.size + settings.perPage - 1) / settings.perPage,
                )
                val pagerState = rememberPagerState(
                    initialPage = 0,
                    pageCount = { pageCount },
                )

                LaunchedEffect(pageCount) {
                    if (pagerState.currentPage >= pageCount) {
                        pagerState.scrollToPage(pageCount - 1)
                    }
                }

                // SWITCH_PAGE -> smooth scroll. collectLatest cancels a running scroll
                // when a fresher command arrives, so the taskbar always wins.
                LaunchedEffect(pagerState) {
                    pageSwitchRequests.receiveAsFlow().collectLatest { requestedPage ->
                        val target = requestedPage.coerceIn(0, pagerState.pageCount - 1)
                        pagerState.animateScrollToPage(target)
                    }
                }

                LaunchedEffect(Unit) {
                    val managers = withContext(Dispatchers.IO) {
                        RootStatusRepository.detectManagers(context)
                    }
                    rootState = rootState.copy(managers = managers)
                }

                fun showToast(message: String) {
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }

                fun checkRoot() {
                    if (rootState.busy) return
                    rootState = rootState.copy(busy = true, message = "Проверка su -c id...")
                    scope.launch {
                        val access = RootStatusRepository.checkRootAccess(force = true)
                        val managers = withContext(Dispatchers.IO) {
                            RootStatusRepository.detectManagers(context)
                        }
                        rootState = rootState.copy(
                            busy = false,
                            managers = managers,
                            rootAccess = access,
                            message = if (access == RootAccess.GRANTED) {
                                "su: доступ получен (uid=0)"
                            } else {
                                "su: доступ запрещён или отсутствует"
                            },
                        )
                    }
                }

                fun readKsud() {
                    if (rootState.busy) return
                    rootState = rootState.copy(busy = true, message = "Чтение версии ksud...")
                    scope.launch {
                        val version = RootStatusRepository.readKsudVersion(force = true)
                        rootState = rootState.copy(
                            busy = false,
                            ksudVersion = version,
                            message = if (version != null) {
                                "ksud: $version"
                            } else {
                                "ksud не найден или нет root"
                            },
                        )
                    }
                }

                fun runPower(action: PowerAction) {
                    if (!settings.rootCommandsEnabled) {
                        showToast("Сначала включите root-команды")
                        return
                    }
                    val command = when (action) {
                        PowerAction.REBOOT -> RootCommand.REBOOT
                        PowerAction.RECOVERY -> RootCommand.REBOOT_RECOVERY
                        PowerAction.BOOTLOADER -> RootCommand.REBOOT_BOOTLOADER
                    }
                    rootState = rootState.copy(busy = true, message = "Команда: ${command.shell}")
                    scope.launch {
                        val result = RootShell.run(command, timeoutSeconds = 6L)
                        rootState = rootState.copy(
                            busy = false,
                            message = if (result.ok) {
                                "Команда выполнена: ${command.shell}"
                            } else {
                                "Ответ: ${result.output.ifBlank { "код ${result.exitCode}" }}"
                            },
                        )
                        if (!result.ok) {
                            showToast("Питание: ${result.output.ifBlank { "код ${result.exitCode}" }}")
                        }
                    }
                }

                fun sleepScreen() {
                    if (!settings.rootCommandsEnabled) {
                        showToast("Двойной тап: включите root-команды")
                        return
                    }
                    scope.launch {
                        val result = RootShell.run(RootCommand.SCREEN_OFF)
                        if (!result.ok) {
                            showToast(
                                "Экран: ${result.output.ifBlank { "код ${result.exitCode}" }}"
                            )
                        }
                    }
                }

                fun openAppInfo(app: AppInfo) {
                    val intent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:${app.packageName}"),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (!startActivitySafely(intent)) {
                        showToast("Не удалось открыть настройки приложения")
                    }
                }

                fun openUsageAccess(app: AppInfo) {
                    val direct = Intent(
                        Settings.ACTION_USAGE_ACCESS_SETTINGS,
                        Uri.parse("package:${app.packageName}"),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (startActivitySafely(direct)) return
                    val fallback = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (!startActivitySafely(fallback)) {
                        showToast("Не удалось открыть статистику использования")
                    }
                }

                fun uninstallApp(app: AppInfo) {
                    contextAppKey = null
                    val intent = Intent(
                        Intent.ACTION_DELETE,
                        Uri.parse("package:${app.packageName}"),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (!startActivitySafely(intent)) {
                        showToast("Не удалось открыть удаление приложения")
                    }
                }

                fun hideApp(app: AppInfo) {
                    contextAppKey = null
                    settingsRepository.update { current ->
                        current.copy(
                            hiddenApps = current.hiddenApps + app.key,
                            dockSlots = DockSlots.removePinnedApp(current.dockSlots, app.key),
                        )
                    }
                    showToast("Приложение скрыто. Вернуть: НАСТРОЙКИ → СТОЛ → СКРЫТЫЕ ПРИЛОЖЕНИЯ")
                }

                fun pinAppToSlot(app: AppInfo, index: Int) {
                    contextAppKey = null
                    settingsRepository.update { current ->
                        current.copy(
                            dockSlots = DockSlots.pin(
                                current.dockSlots,
                                index,
                                DockSlot.Pinned(
                                    packageName = app.packageName,
                                    activityName = app.activityName,
                                    label = app.label,
                                ),
                            )
                        )
                    }
                    showToast("Закреплено в доке: слот ${index + 1}")
                }

                fun unpinApp(app: AppInfo) {
                    contextAppKey = null
                    settingsRepository.update { current ->
                        current.copy(
                            dockSlots = DockSlots.removePinnedApp(current.dockSlots, app.key)
                        )
                    }
                    showToast("Откреплено от дока")
                }

                fun renameApp(app: AppInfo, originalLabel: String, newLabel: String) {
                    contextAppKey = null
                    val trimmed = newLabel.trim().take(MAX_CUSTOM_LABEL_LENGTH)
                    val displayLabel = if (trimmed.isBlank() || trimmed == originalLabel) {
                        originalLabel
                    } else {
                        trimmed
                    }
                    settingsRepository.update { current ->
                        val labels = current.customLabels.toMutableMap()
                        if (displayLabel == originalLabel) {
                            labels.remove(app.key)
                        } else {
                            labels[app.key] = displayLabel
                        }
                        val slots = DockSlots.normalized(current.dockSlots).map { slot ->
                            if (slot is DockSlot.Pinned && slot.key == app.key) {
                                slot.copy(label = displayLabel)
                            } else {
                                slot
                            }
                        }
                        current.copy(customLabels = labels, dockSlots = slots)
                    }
                }

                val launchApp: (AppInfo) -> Unit = { app ->
                    if (app.key == SETTINGS_TILE_KEY) {
                        overlay = Overlay.SETTINGS
                    } else if (launchComponent(app.packageName, app.activityName, app.label)) {
                        settingsRepository.incrementLaunch(app.key)
                    }
                }

                val onDockSlotClick: (DockSlot) -> Unit = { slot ->
                    when (slot) {
                        is DockSlot.Builtin -> {
                            if (!launchDockAction(slot.action)) {
                                pickerForAction = slot.action
                            }
                        }

                        is DockSlot.Pinned -> {
                            if (slot.key == SETTINGS_TILE_KEY) {
                                overlay = Overlay.SETTINGS
                            } else if (launchComponent(slot.packageName, slot.activityName, slot.label)) {
                                settingsRepository.incrementLaunch(slot.key)
                            }
                        }
                    }
                }

                val contextApp = contextAppKey?.let { key ->
                    visibleApps.firstOrNull { it.key == key }
                }
                val contextOriginalLabel = contextAppKey?.let { key ->
                    rawApps.firstOrNull { it.key == key }?.label
                } ?: contextApp?.label.orEmpty()
                val contextIsSystemApp = contextApp?.let { app ->
                    isSystemPackage(app.packageName)
                } ?: false
                val contextPinnedSlot = contextApp?.let { app ->
                    DockSlots.indexOfPinned(settings.dockSlots, app.key)
                }

                LaunchedEffect(contextAppKey, visibleApps) {
                    if (contextAppKey != null && contextApp == null) {
                        contextAppKey = null
                    }
                }

                BackHandler(enabled = contextAppKey != null || overlay != Overlay.NONE) {
                    when {
                        contextAppKey != null -> contextAppKey = null
                        else -> overlay = Overlay.NONE
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    LauncherScreen(
                        state = launcherState,
                        apps = visibleApps,
                        settings = settings,
                        pagerState = pagerState,
                        onLaunchApp = launchApp,
                        onReorderApps = { keys ->
                            settingsRepository.update { current ->
                                val visibleKeys = keys.toSet()
                                val hiddenOrder = current.appOrder.filterNot { it in visibleKeys }
                                current.copy(
                                    appOrder = keys + hiddenOrder,
                                    sortMode = SortMode.CUSTOM,
                                )
                            }
                        },
                        onDockSlotClick = onDockSlotClick,
                        onPinToDock = { index, app ->
                            settingsRepository.update { current ->
                                current.copy(
                                    dockSlots = DockSlots.pin(
                                        current.dockSlots,
                                        index,
                                        DockSlot.Pinned(
                                            packageName = app.packageName,
                                            activityName = app.activityName,
                                            label = app.label,
                                        ),
                                    )
                                )
                            }
                        },
                        onReorderDock = { from, to ->
                            settingsRepository.update { current ->
                                current.copy(
                                    dockSlots = DockSlots.move(current.dockSlots, from, to)
                                )
                            }
                        },
                        onRemoveDockSlot = { index ->
                            settingsRepository.update { current ->
                                current.copy(
                                    dockSlots = DockSlots.removePinned(current.dockSlots, index)
                                )
                            }
                        },
                        onOpenSearch = { overlay = Overlay.SEARCH },
                        onSleep = { sleepScreen() },
                        onAppLongPress = { app ->
                            if (app.key != SETTINGS_TILE_KEY) contextAppKey = app.key
                        },
                        onPageChanged = ::notifyPageChanged,
                        onOpenSettings = { overlay = Overlay.SETTINGS },
                        onRetry = { reloadToken++ },
                        modifier = Modifier.fillMaxSize(),
                    )

                    when (overlay) {
                        Overlay.SETTINGS -> SettingsWindow(
                            settings = settings,
                            apps = allApps,
                            repository = settingsRepository,
                            rootState = rootState,
                            onCheckRoot = { checkRoot() },
                            onReadKsud = { readKsud() },
                            onPowerAction = { action -> runPower(action) },
                            onDismiss = { overlay = Overlay.NONE },
                        )

                        Overlay.SEARCH -> AppSearchOverlay(
                            apps = visibleApps,
                            onLaunch = { app ->
                                launchApp(app)
                                overlay = Overlay.NONE
                            },
                            onDismiss = { overlay = Overlay.NONE },
                        )

                        Overlay.NONE -> Unit
                    }

                    contextApp?.let { app ->
                        AppContextSheet(
                            app = app,
                            originalLabel = contextOriginalLabel,
                            isSystemApp = contextIsSystemApp,
                            pinnedSlot = contextPinnedSlot,
                            dockSlots = settings.dockSlots,
                            onPinToSlot = { index -> pinAppToSlot(app, index) },
                            onUnpin = { unpinApp(app) },
                            onHide = { hideApp(app) },
                            onUninstall = { uninstallApp(app) },
                            onOpenAppInfo = {
                                contextAppKey = null
                                openAppInfo(app)
                            },
                            onRename = { newLabel ->
                                renameApp(app, contextOriginalLabel, newLabel)
                            },
                            onOpenUsageAccess = {
                                contextAppKey = null
                                openUsageAccess(app)
                            },
                            onOpenSettings = {
                                contextAppKey = null
                                overlay = Overlay.SETTINGS
                            },
                            onDismiss = { contextAppKey = null },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                pickerForAction?.let { action ->
                    RetroAppPickerDialog(
                        missingAction = action,
                        apps = visibleApps,
                        onSelect = { app ->
                            launchApp(app)
                            pickerForAction = null
                        },
                        onDismiss = { pickerForAction = null },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            homeResetTick++
        }
    }

    override fun onStart() {
        super.onStart()
        if (!switchPageReceiverRegistered) {
            // EXPORTED is required on Android 13+ because SystemUI (another process)
            // sends SWITCH_PAGE to this dynamically registered receiver.
            ContextCompat.registerReceiver(
                this,
                switchPageReceiver,
                IntentFilter(ACTION_SWITCH_PAGE),
                ContextCompat.RECEIVER_EXPORTED,
            )
            switchPageReceiverRegistered = true
        }
        if (!packageChangeReceiverRegistered) {
            val packageFilter = IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addAction(Intent.ACTION_PACKAGE_CHANGED)
                addAction(Intent.ACTION_PACKAGE_REPLACED)
                addDataScheme("package")
            }
            ContextCompat.registerReceiver(
                this,
                packageChangeReceiver,
                packageFilter,
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            packageChangeReceiverRegistered = true
        }
    }

    override fun onStop() {
        if (switchPageReceiverRegistered) {
            try {
                unregisterReceiver(switchPageReceiver)
            } catch (_: IllegalArgumentException) {
                // Already unregistered by the framework; nothing to clean up.
            }
            switchPageReceiverRegistered = false
        }
        if (packageChangeReceiverRegistered) {
            try {
                unregisterReceiver(packageChangeReceiver)
            } catch (_: IllegalArgumentException) {
                // Already unregistered by the framework; nothing to clean up.
            }
            packageChangeReceiverRegistered = false
        }
        super.onStop()
    }

    private fun isSystemPackage(packageName: String): Boolean {
        if (packageName == this.packageName) return true
        return try {
            val info = packageManager.getApplicationInfo(packageName, 0)
            (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
        } catch (_: Exception) {
            true
        }
    }

    /**
     * Keeps the framework wallpaper theme while turning the window truly edge-to-edge.
     * Theme.Wallpaper.NoTitleBar.Fullscreen sets FLAG_FULLSCREEN; it is cleared so the
     * status bar exists and WindowInsets.statusBars reports the strip reserved for the
     * SystemUI taskbar. System bars stay transparent with light icons.
     */
    private fun configureEdgeToEdgeWallpaperWindow() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)

        @Suppress("DEPRECATION")
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = android.graphics.Color.TRANSPARENT

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }

        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
            show(WindowInsetsCompat.Type.statusBars())
            show(WindowInsetsCompat.Type.navigationBars())
        }
    }

    // ---------------------------------------------------------------------------------
    // Desktop apps
    // ---------------------------------------------------------------------------------

    private fun launchComponent(
        packageName: String,
        activityName: String,
        label: String,
    ): Boolean {
        val componentIntent = Intent.makeMainActivity(
            ComponentName(packageName, activityName)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        }

        if (startActivitySafely(componentIntent)) return true

        val fallback = packageManager.getLaunchIntentForPackage(packageName)
        if (fallback != null && startActivitySafely(withLauncherFlags(fallback))) return true

        Toast.makeText(
            this,
            "Не удалось запустить «$label»",
            Toast.LENGTH_SHORT,
        ).show()
        return false
    }

    // ---------------------------------------------------------------------------------
    // Dock quick-launch targets
    // ---------------------------------------------------------------------------------

    /**
     * Resolves and launches the best matching system app for [action].
     * Returns false when nothing on the device can handle any candidate; MainActivity
     * then opens [RetroAppPickerDialog] so the user can choose an installed app.
     */
    private fun launchDockAction(action: DockAction): Boolean {
        for (candidate in dockCandidates(action)) {
            val resolved = try {
                candidate.resolveActivity(packageManager)
            } catch (_: Exception) {
                null
            }
            if (resolved == null) continue
            if (startActivitySafely(candidate)) return true
        }
        return false
    }

    private fun dockCandidates(action: DockAction): List<Intent> = when (action) {
        DockAction.TERMINAL -> packageLaunchIntents(
            "com.termux",
            "jackpal.androidterm",
            "com.AndroidTerminal",
        )

        DockAction.FILES -> packageLaunchIntents(
            "com.sec.android.app.myfiles",
            "com.google.android.apps.nbu.files",
            "com.android.fileexplorer",
            "com.mi.android.globalFileexplorer",
            "com.oneplus.filemanager",
            "com.oppo.filemanager",
            "com.coloros.filemanager",
            "com.huawei.filemanager",
            "com.asus.filemanager",
        ) + listOf(
            // AOSP DocumentsUI / system document picker as a last-resort file browser.
            withLauncherFlags(
                Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*")
            )
        )

        DockAction.BROWSER -> defaultBrowserLaunchIntents()

        DockAction.CAMERA -> listOf(
            // Standard system camera entry point.
            withLauncherFlags(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
        ) + packageLaunchIntents(
            "com.sec.android.app.camera",
            "com.google.android.GoogleCamera",
            "com.android.camera2",
            "com.android.camera",
            "com.google.android.apps.cameralite",
            "org.codeaurora.snapcam",
            "com.oplus.camera",
            "com.oneplus.camera",
            "com.huawei.camera",
            "com.xiaomi.camera",
        ) + listOf(
            // Any camera that only exposes the capture intent.
            withLauncherFlags(Intent(MediaStore.ACTION_IMAGE_CAPTURE))
        )

        DockAction.SETTINGS -> listOf(
            withLauncherFlags(Intent(Settings.ACTION_SETTINGS))
        ) + packageLaunchIntents(
            "com.android.settings",
            "com.samsung.android.settings",
        )
    }

    /**
     * Launches the default browser like its launcher icon (no forced URL page).
     * Resolves the system's default browser package and opens its normal launcher
     * activity; falls back to CATEGORY_APP_BROWSER and common browser packages.
     */
    private fun defaultBrowserLaunchIntents(): List<Intent> {
        val intents = mutableListOf<Intent>()
        val defaultBrowserPackage: String? = try {
            packageManager.resolveActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://localhost")),
                PackageManager.MATCH_DEFAULT_ONLY,
            )
                ?.activityInfo
                ?.packageName
                ?.takeIf { it != "android" && it != packageName }
        } catch (_: Exception) {
            null
        }
        if (defaultBrowserPackage != null) {
            packageManager.getLaunchIntentForPackage(defaultBrowserPackage)
                ?.let(::withLauncherFlags)
                ?.let(intents::add)
        }
        intents += withLauncherFlags(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER)
        )
        intents += packageLaunchIntents(
            "com.android.chrome",
            "com.sec.android.app.sbrowser",
            "org.mozilla.firefox",
            "com.brave.browser",
            "com.microsoft.emmx",
            "com.opera.browser",
            "com.duckduckgo.mobile.android",
            "com.android.browser",
        )
        return intents
    }

    private fun packageLaunchIntents(vararg packageNames: String): List<Intent> =
        packageNames.mapNotNull { packageName ->
            packageManager.getLaunchIntentForPackage(packageName)
                ?.let(::withLauncherFlags)
        }

    private fun withLauncherFlags(intent: Intent): Intent =
        intent.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
        )

    private fun startActivitySafely(intent: Intent): Boolean = try {
        startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (error: Exception) {
        Log.w(TAG, "Launch failed for $intent", error)
        false
    }

    // ---------------------------------------------------------------------------------
    // SystemUI taskbar bridge
    // ---------------------------------------------------------------------------------

    /** Sends the settled page back to SystemUI so the top taskbar can react. */
    private fun notifyPageChanged(page: Int) {
        Log.d(TAG, "PAGE_CHANGED -> $page")
        sendBroadcast(
            Intent(ACTION_PAGE_CHANGED).putExtra(EXTRA_PAGE, page)
        )
    }

    companion object {
        const val ACTION_SWITCH_PAGE = "com.retrorice.SWITCH_PAGE"
        const val ACTION_PAGE_CHANGED = "com.retrorice.PAGE_CHANGED"
        const val EXTRA_PAGE = "page"

        private const val SETTINGS_TILE_ACTIVITY = "SettingsShortcut"
        private const val SETTINGS_TILE_KEY = "com.shizuka.launcher/$SETTINGS_TILE_ACTIVITY"
        private const val INVALID_PAGE = -1
        private const val TAG = "ShizukaLauncher"
    }
}
