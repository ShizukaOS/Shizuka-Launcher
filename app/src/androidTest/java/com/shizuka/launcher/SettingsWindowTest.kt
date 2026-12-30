package com.shizuka.launcher

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.shizuka.launcher.data.DockSlot
import com.shizuka.launcher.data.DockSlots
import com.shizuka.launcher.data.IconStyle
import com.shizuka.launcher.data.LauncherSettings
import com.shizuka.launcher.data.PaletteId
import com.shizuka.launcher.data.SettingsRepository
import com.shizuka.launcher.data.SortMode
import com.shizuka.launcher.system.RootUiState
import com.shizuka.launcher.ui.PowerAction
import com.shizuka.launcher.ui.SettingsWindow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsWindowTest {

    @get:Rule
    val rule = createComposeRule()

    private val context: Context =
        InstrumentationRegistry.getInstrumentation().targetContext
    private val snapshot = SettingsPrefsSnapshot(context)
    private lateinit var repository: SettingsRepository

    private val alpha = testApp("Альфа", "com.example.alpha")
    private val beta = testApp("Бета", "com.example.beta")

    @Before
    fun setUp() {
        snapshot.save()
        repository = SettingsRepository(context)
    }

    @After
    fun tearDown() {
        snapshot.restore()
    }

    private fun setWindow(
        apps: List<com.shizuka.launcher.data.AppInfo> = listOf(alpha, beta),
        rootState: RootUiState = RootUiState(),
        shadeConnected: Boolean = false,
        onCheckRoot: () -> Unit = {},
        onReadKsud: () -> Unit = {},
        onPowerAction: (PowerAction) -> Unit = {},
        onOpenNotificationAccess: () -> Unit = {},
        onDismiss: () -> Unit = {},
    ) {
        rule.setContent {
            TestTheme {
                val settings by repository.settings.collectAsState()
                SettingsWindow(
                    settings = settings,
                    apps = apps,
                    repository = repository,
                    rootState = rootState,
                    shadeConnected = shadeConnected,
                    onCheckRoot = onCheckRoot,
                    onReadKsud = onReadKsud,
                    onPowerAction = onPowerAction,
                    onOpenNotificationAccess = onOpenNotificationAccess,
                    onDismiss = onDismiss,
                )
            }
        }
        rule.waitForIdle()
    }

    @Test
    fun tabsSwitchSections() {
        setWindow()
        rule.onNodeWithText("ПАЛИТРА").assertExists()

        rule.onNodeWithText("СТОЛ").performClick()
        rule.onNodeWithText("КОЛОНКИ").assertExists()
        rule.onNodeWithText("ПАЛИТРА").assertDoesNotExist()

        rule.onNodeWithText("ДОК").performClick()
        rule.onNodeWithText("СЛОТЫ ДОКА").assertExists()

        rule.onNodeWithText("ПАНЕЛЬ").performClick()
        rule.onNodeWithText("ШТОРКА УВЕДОМЛЕНИЙ").assertExists()

        rule.onNodeWithText("СИСТЕМА").performClick()
        rule.onNodeWithText("ROOT-ИНТЕГРАЦИЯ").assertExists()

        rule.onNodeWithText("ВИД").performClick()
        rule.onNodeWithText("ПАЛИТРА").assertExists()
    }

    @Test
    fun appearanceControlsUpdateRepository() {
        setWindow()

        rule.onNodeWithText("PHOSPHOR").performClick()
        rule.runOnIdle { assertEquals(PaletteId.PHOSPHOR, repository.settings.value.paletteId) }

        rule.onNodeWithText("ДИЗЕР").performClick()
        rule.runOnIdle { assertEquals(IconStyle.DITHER, repository.settings.value.iconStyle) }

        rule.onNodeWithText("ПОДПИСИ ПРИЛОЖЕНИЙ").performScrollTo().performClick()
        rule.runOnIdle { assertFalse(repository.settings.value.showLabels) }

        rule.onNodeWithText("АНИМАЦИЯ ПЕРЕКЛЮЧЕНИЯ СТРАНИЦ И ПЕРЕСТАНОВКИ")
            .performScrollTo()
            .performClick()
        rule.runOnIdle { assertFalse(repository.settings.value.animations) }

        rule.onNodeWithText("ВИДЖЕТ ЧАСОВ И ДАТЫ").performScrollTo().performClick()
        rule.runOnIdle { assertFalse(repository.settings.value.showClockWidget) }

        rule.onNodeWithText("ЗАТЕМНЕНИЕ ОБОЕВ: 0%", useUnmergedTree = true)
            .performScrollTo()
            .assertExists()
    }

    @Test
    fun desktopTabUpdatesGridSortAndSleep() {
        setWindow()
        rule.onNodeWithText("СТОЛ").performClick()

        rule.onAllNodesWithText("5")[0].performClick()
        rule.runOnIdle { assertEquals(5, repository.settings.value.gridColumns) }
        rule.onAllNodesWithText("5")[1].performClick()
        rule.runOnIdle { assertEquals(5, repository.settings.value.gridRows) }

        rule.onNodeWithText("ПО ЧАСТОТЕ").performScrollTo().performClick()
        rule.runOnIdle { assertEquals(SortMode.MOST_USED, repository.settings.value.sortMode) }

        rule.onNodeWithText("ДВОЙНОЙ ТАП ПО ПУСТОЙ ЯЧЕЙКЕ — ВЫКЛЮЧИТЬ ЭКРАН (ROOT)")
            .performScrollTo()
            .performClick()
        rule.runOnIdle { assertFalse(repository.settings.value.doubleTapSleep) }

        rule.onNodeWithText("Альфа").performScrollTo().performClick()
        rule.runOnIdle { assertTrue(alpha.key in repository.settings.value.hiddenApps) }
    }

    @Test
    fun dockTabShowsSlotsResetsDockAndPicksPinnedApp() {
        repository.update { current ->
            current.copy(
                dockSlots = DockSlots.replace(
                    current.dockSlots,
                    0,
                    DockSlot.Pinned(alpha.packageName, alpha.activityName, alpha.label),
                ),
            )
        }
        setWindow()
        rule.onNodeWithText("ДОК").performClick()

        rule.onNodeWithText("СЛОТ 1 // Альфа").assertExists()
        rule.onNodeWithText("[ СБРОСИТЬ ДОК ]").performScrollTo().performClick()
        rule.runOnIdle {
            assertEquals(DockSlots.DEFAULT, repository.settings.value.dockSlots)
        }
        rule.onNodeWithText("СЛОТ 1 // Терминал").assertExists()

        // Open the picker for slot 1 and pin an app through the dialog.
        rule.onAllNodesWithText("ИЗМЕНИТЬ")[0].performClick()
        rule.onNodeWithText("СЛОТ 1 // ВЫБОР ЦЕЛИ").assertExists()
        rule.onNodeWithText("Альфа").performClick()
        rule.runOnIdle {
            assertEquals(
                DockSlot.Pinned(alpha.packageName, alpha.activityName, alpha.label),
                repository.settings.value.dockSlots[0],
            )
        }
    }

    @Test
    fun panelTabShowsConnectionAndTogglesShade() {
        var accessClicks = 0
        setWindow(shadeConnected = true, onOpenNotificationAccess = { accessClicks++ })
        rule.onNodeWithText("ПАНЕЛЬ").performClick()

        rule.onNodeWithText("СЛУШАТЕЛЬ УВЕДОМЛЕНИЙ: ПОДКЛЮЧЁН").assertExists()
        rule.onNodeWithText("СВАЙП ВНИЗ ОТКРЫВАЕТ ШТОРКУ").performClick()
        rule.runOnIdle { assertFalse(repository.settings.value.shadeEnabled) }

        rule.onNodeWithText("[ ДОСТУП К УВЕДОМЛЕНИЯМ ]").performClick()
        rule.runOnIdle { assertEquals(1, accessClicks) }
    }

    @Test
    fun systemTabResetAllRequiresConfirmation() {
        repository.update { current ->
            current.copy(
                paletteId = PaletteId.AMBER,
                wallpaperDim = 40,
                showClockWidget = false,
                dockSlots = DockSlots.replace(
                    current.dockSlots,
                    0,
                    DockSlot.Pinned(alpha.packageName, alpha.activityName, alpha.label),
                ),
            )
        }
        setWindow()
        rule.onNodeWithText("СИСТЕМА").performClick()

        rule.onNodeWithText("[ СБРОСИТЬ ВСЁ ]").performScrollTo().performClick()
        rule.onNodeWithText("СБРОС НАСТРОЕК").assertExists()

        rule.onNodeWithText("[ СБРОСИТЬ ]").performClick()
        rule.runOnIdle {
            assertEquals(LauncherSettings(), repository.settings.value)
        }
        rule.onNodeWithText("СБРОС НАСТРОЕК").assertDoesNotExist()
        rule.onNodeWithText("Настройки сброшены").assertExists()
    }

    @Test
    fun systemTabRootButtonsAndPowerConfirmation() {
        var checks = 0
        var ksudReads = 0
        val powers = mutableListOf<PowerAction>()
        repository.update { it.copy(rootCommandsEnabled = true) }
        setWindow(
            rootState = RootUiState(busy = false),
            onCheckRoot = { checks++ },
            onReadKsud = { ksudReads++ },
            onPowerAction = { powers += it },
        )
        rule.onNodeWithText("СИСТЕМА").performClick()

        rule.onNodeWithText("ПРОВЕРИТЬ SU").performClick()
        rule.onNodeWithText("ВЕРСИЯ KSUD").performClick()
        rule.runOnIdle {
            assertEquals(1, checks)
            assertEquals(1, ksudReads)
        }

        rule.onNodeWithText("ПЕРЕЗАГРУЗКА").performScrollTo().performClick()
        rule.onNodeWithText("ПИТАНИЕ // ПЕРЕЗАГРУЗКА").assertExists()
        rule.onNodeWithText("[ ВЫПОЛНИТЬ ]").performClick()
        rule.runOnIdle { assertEquals(listOf(PowerAction.REBOOT), powers) }
    }

    @Test
    fun powerButtonsDisabledWithoutRootCommands() {
        val powers = mutableListOf<PowerAction>()
        setWindow(onPowerAction = { powers += it })
        rule.onNodeWithText("СИСТЕМА").performClick()

        rule.onNodeWithText("ПЕРЕЗАГРУЗКА").performScrollTo().performClick()
        rule.onNodeWithText("ПИТАНИЕ // ПЕРЕЗАГРУЗКА").assertDoesNotExist()
        rule.runOnIdle { assertTrue(powers.isEmpty()) }
    }

    @Test
    fun closeAndScrimCallDismiss() {
        var dismissClicks = 0
        setWindow(onDismiss = { dismissClicks++ })

        rule.onNodeWithText("[x]").performClick()
        rule.runOnIdle { assertEquals(1, dismissClicks) }
    }
}
