package com.shizuka.launcher

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.shizuka.launcher.system.QuickAction
import com.shizuka.launcher.system.QuickState
import com.shizuka.launcher.system.ShadeNotification
import com.shizuka.launcher.system.ShadeRepository
import com.shizuka.launcher.ui.QuickPanel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QuickPanelTest {

    @get:Rule
    val rule = createComposeRule()

    private val collectorScope = CoroutineScope(Dispatchers.Unconfined)
    private val dismissed = mutableListOf<String>()
    private val opened = mutableListOf<String>()
    private val actions = mutableListOf<Pair<String, Int>>()

    @Before
    fun setUp() {
        ShadeRepository.clear()
        ShadeRepository.setConnected(false)
        collectorScope.launch {
            ShadeRepository.dismissRequests.collect { dismissed += it }
        }
        collectorScope.launch {
            ShadeRepository.openRequests.collect { opened += it }
        }
        collectorScope.launch {
            ShadeRepository.actionRequests.collect { actions += it }
        }
    }

    @After
    fun tearDown() {
        collectorScope.cancel()
        ShadeRepository.clear()
        ShadeRepository.setConnected(false)
    }

    private fun notification(
        key: String,
        packageName: String,
        appLabel: String,
        title: String,
        postedAt: Long,
        actions: List<String> = emptyList(),
        hasContentIntent: Boolean = true,
        icon: ImageBitmap? = null,
    ) = ShadeNotification(
        key = key,
        packageName = packageName,
        appLabel = appLabel,
        title = title,
        text = "Текст для $title",
        postedAt = postedAt,
        isOngoing = false,
        icon = icon,
        actions = actions,
        hasContentIntent = hasContentIntent,
    )

    private fun setPanel(
        quickState: QuickState = QuickState(
            wifiEnabled = true,
            dataEnabled = false,
            airplaneMode = false,
            bluetoothEnabled = true,
        ),
        rootCommandsEnabled: Boolean = false,
        shadeConnected: Boolean = true,
        notifications: List<ShadeNotification> = emptyList(),
        onToggleQuick: (QuickAction) -> Unit = {},
        onOpenNotificationAccess: () -> Unit = {},
        onOpenSettings: () -> Unit = {},
        onClose: () -> Unit = {},
    ) {
        ShadeRepository.setConnected(shadeConnected)
        ShadeRepository.update(notifications)
        rule.setContent {
            TestTheme {
                QuickPanel(
                    quickState = quickState,
                    rootCommandsEnabled = rootCommandsEnabled,
                    onToggleQuick = onToggleQuick,
                    onOpenNotificationAccess = onOpenNotificationAccess,
                    onOpenSettings = onOpenSettings,
                    onClose = onClose,
                )
            }
        }
        rule.waitForIdle()
    }

    @Test
    fun disconnectedShowsPromptAndOpensNotificationAccess() {
        var accessClicks = 0
        setPanel(shadeConnected = false, onOpenNotificationAccess = { accessClicks++ })

        rule.onNodeWithText("СЛУШАТЕЛЬ УВЕДОМЛЕНИЙ НЕ ПОДКЛЮЧЁН").assertExists()
        rule.onNodeWithText("[ ДОСТУП К УВЕДОМЛЕНИЯМ ]").performClick()
        rule.runOnIdle { assertEquals(1, accessClicks) }
    }

    @Test
    fun connectedWithoutNotificationsShowsEmptyState() {
        setPanel(shadeConnected = true, notifications = emptyList())
        rule.onNodeWithText("[ НЕТ УВЕДОМЛЕНИЙ ]").assertExists()
        rule.onNodeWithText("УВЕДОМЛЕНИЯ (0)").assertExists()
    }

    @Test
    fun quickTogglesAndBottomButtonsInvokeCallbacks() {
        val toggled = mutableListOf<QuickAction>()
        var settingsClicks = 0
        var closeClicks = 0
        setPanel(
            quickState = QuickState(
                wifiEnabled = true,
                dataEnabled = false,
                airplaneMode = false,
                bluetoothEnabled = true,
            ),
            rootCommandsEnabled = true,
            onToggleQuick = { toggled += it },
            onOpenSettings = { settingsClicks++ },
            onClose = { closeClicks++ },
        )

        rule.onNodeWithText("WI-FI: ВКЛ").assertExists()
        rule.onNodeWithText("ДАННЫЕ: ВЫКЛ").assertExists()
        rule.onNodeWithText("САМОЛЁТ: ВЫКЛ").assertExists()
        rule.onNodeWithText("BLUETOOTH: ВКЛ").assertExists()
        rule.onNodeWithText("ROOT-КОМАНДЫ ВКЛЮЧЕНЫ // ПЕРЕКЛЮЧАТЕЛИ РАБОТАЮТ ЧЕРЕЗ SU").assertExists()

        rule.onNodeWithText("WI-FI: ВКЛ").performClick()
        rule.onNodeWithText("ДАННЫЕ: ВЫКЛ").performClick()
        rule.onNodeWithText("САМОЛЁТ: ВЫКЛ").performClick()
        rule.onNodeWithText("BLUETOOTH: ВКЛ").performClick()
        rule.onNodeWithText("[ НАСТРОЙКИ ]").performClick()
        rule.onNodeWithText("[ СВЕРНУТЬ ]").performClick()

        rule.runOnIdle {
            assertEquals(
                listOf(QuickAction.WIFI, QuickAction.DATA, QuickAction.AIRPLANE, QuickAction.BLUETOOTH),
                toggled,
            )
            assertEquals(1, settingsClicks)
            assertEquals(1, closeClicks)
        }
    }

    @Test
    fun nonRootModeShowsSettingsFallbackHint() {
        setPanel(rootCommandsEnabled = false)
        rule.onNodeWithText("ROOT ВЫКЛЮЧЕН // WI-FI, САМОЛЁТ И BT ОТКРОЮТ НАСТРОЙКИ").assertExists()
    }

    @Test
    fun notificationsAreGroupedAndCanBeCollapsed() {
        val icon = ImageBitmap(32, 32)
        setPanel(
            notifications = listOf(
                notification("mail-old", "com.mail", "Почта", "Старое письмо", 100L),
                notification("chat-1", "com.chat", "Чат", "Сообщение", 200L),
                notification("mail-new", "com.mail", "Почта", "Новое письмо", 300L, icon = icon),
            ),
        )

        rule.onNodeWithText("УВЕДОМЛЕНИЯ (3) // ГРУПП: 2").assertExists()
        rule.onNodeWithText("ПОЧТА (2)").assertExists()
        rule.onNodeWithText("ЧАТ").assertExists()
        rule.onNodeWithText("Новое письмо").assertExists()
        rule.onNodeWithText("Старое письмо").assertExists()
        rule.onNodeWithText("Сообщение").assertExists()

        // Collapse the two-notification mail group.
        rule.onNodeWithText("ПОЧТА (2)").performClick()
        rule.onNodeWithText("Новое письмо").assertDoesNotExist()
        rule.onNodeWithText("Старое письмо").assertDoesNotExist()
        rule.onNodeWithText("Сообщение").assertExists()
        rule.onNodeWithText("ПОЧТА (2)").assertExists()

        // Expand it again.
        rule.onNodeWithText("ПОЧТА (2)").performClick()
        rule.onNodeWithText("Новое письмо").assertExists()
        rule.onNodeWithText("Старое письмо").assertExists()
    }

    @Test
    fun tappingNotificationOpensItAndClosesShade() {
        var closeClicks = 0
        setPanel(
            notifications = listOf(
                notification("mail-1", "com.mail", "Почта", "Новое письмо", 100L),
            ),
            onClose = { closeClicks++ },
        )

        rule.onNodeWithText("Новое письмо").performClick()
        rule.runOnIdle {
            assertEquals(listOf("mail-1"), opened)
            assertEquals(1, closeClicks)
        }
    }

    @Test
    fun tappingNotificationWithoutContentIntentDoesNothing() {
        var closeClicks = 0
        setPanel(
            notifications = listOf(
                notification(
                    key = "mail-1",
                    packageName = "com.mail",
                    appLabel = "Почта",
                    title = "Новое письмо",
                    postedAt = 100L,
                    hasContentIntent = false,
                ),
            ),
            onClose = { closeClicks++ },
        )

        rule.onNodeWithTag("shade_notification_mail-1").performClick()
        rule.runOnIdle {
            assertEquals(emptyList<String>(), opened)
            assertEquals(0, closeClicks)
        }
    }

    @Test
    fun actionButtonEmitsActionAndClosesShade() {
        var closeClicks = 0
        setPanel(
            notifications = listOf(
                notification(
                    key = "chat-1",
                    packageName = "com.chat",
                    appLabel = "Чат",
                    title = "Сообщение",
                    postedAt = 100L,
                    actions = listOf("Ответить", "Удалить"),
                ),
            ),
            onClose = { closeClicks++ },
        )

        rule.onNodeWithText("ОТВЕТИТЬ").assertExists()
        rule.onNodeWithText("УДАЛИТЬ").assertExists()
        rule.onNodeWithText("ОТВЕТИТЬ").performClick()
        rule.runOnIdle {
            assertEquals(listOf("chat-1" to 0), actions)
            assertEquals(1, closeClicks)
        }
    }

    @Test
    fun dismissSingleNotificationAndDismissAll() {
        setPanel(
            notifications = listOf(
                notification("a-1", "com.a", "App A", "First", 100L),
                notification("b-1", "com.b", "App B", "Second", 200L),
            ),
        )

        rule.onNodeWithText("[ ОЧИСТИТЬ ]").performClick()
        rule.runOnIdle {
            assertEquals(listOf("a-1", "b-1"), dismissed)
        }
    }

    @Test
    fun dismissButtonOnSingleNotificationEmitsDismiss() {
        setPanel(
            notifications = listOf(
                notification("only-1", "com.only", "Только", "Одно уведомление", 100L),
            ),
        )

        rule.onNodeWithTag("shade_dismiss_only-1").performClick()
        rule.runOnIdle {
            assertEquals(listOf("only-1"), dismissed)
            assertEquals(emptyList<String>(), opened)
        }
    }

    @Test
    fun dismissGroupRemovesAllNotificationsInGroup() {
        setPanel(
            notifications = listOf(
                notification("mail-old", "com.mail", "Почта", "Старое письмо", 100L),
                notification("mail-new", "com.mail", "Почта", "Новое письмо", 300L),
            ),
        )

        rule.onNodeWithTag("shade_dismiss_group").performClick()
        rule.runOnIdle {
            assertEquals(listOf("mail-new", "mail-old"), dismissed)
        }
    }
}
