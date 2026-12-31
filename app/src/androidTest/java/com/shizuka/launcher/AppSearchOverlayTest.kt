package com.shizuka.launcher

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.geometry.Offset
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.shizuka.launcher.data.AppInfo
import com.shizuka.launcher.ui.AppSearchOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppSearchOverlayTest {

    @get:Rule
    val rule = createComposeRule()

    private val alpha = testApp("Альфа", "com.example.alpha")
    private val beta = testApp("Бета Почта", "ru.example.mail")
    private val gamma = testApp("Gamma", "com.example.gamma")

    private fun setOverlay(
        apps: List<AppInfo> = listOf(alpha, beta, gamma),
        onLaunch: (AppInfo) -> Unit = {},
        onDismiss: () -> Unit = {},
    ) {
        rule.setContent {
            TestTheme {
                AppSearchOverlay(
                    apps = apps,
                    onLaunch = onLaunch,
                    onDismiss = onDismiss,
                )
            }
        }
        rule.waitForIdle()
    }

    @Test
    fun listsAllAppsAndFiltersByLabelAndPackage() {
        setOverlay()

        rule.onNodeWithText("ВСЕ ПРИЛОЖЕНИЯ (3)").assertExists()
        rule.onNodeWithText("Альфа").assertExists()
        rule.onNodeWithText("Бета Почта").assertExists()
        rule.onNodeWithText("Gamma").assertExists()

        rule.onNodeWithTag("search_field").performClick()
        rule.onNodeWithTag("search_field").performTextInput("почта")
        rule.onNodeWithText("НАЙДЕНО: 1").assertExists()
        rule.onNodeWithText("Бета Почта").assertExists()
        rule.onNodeWithText("Альфа").assertDoesNotExist()

        rule.onNodeWithTag("search_field").performTextReplacement("GAMMA")
        rule.onNodeWithText("НАЙДЕНО: 1").assertExists()
        rule.onNodeWithText("Gamma").assertExists()
        rule.onNodeWithText("Бета Почта").assertDoesNotExist()

        // Package-name matching works too.
        rule.onNodeWithTag("search_field").performTextReplacement("ru.example")
        rule.onNodeWithText("НАЙДЕНО: 1").assertExists()
        rule.onNodeWithText("Бета Почта").assertExists()
    }

    @Test
    fun emptyResultShowsPlaceholderAndClearRestoresList() {
        setOverlay()

        rule.onNodeWithTag("search_field").performClick()
        rule.onNodeWithTag("search_field").performTextInput("zzz-no-such-app")
        rule.onNodeWithText("[ НИЧЕГО НЕ НАЙДЕНО ]").assertExists()
        rule.onNodeWithText("НАЙДЕНО: 0").assertExists()

        rule.onNodeWithTag("search_clear").performClick()
        rule.onNodeWithText("ВСЕ ПРИЛОЖЕНИЯ (3)").assertExists()
        rule.onNodeWithText("Альфа").assertExists()
        rule.onNodeWithTag("search_clear").assertDoesNotExist()
    }

    @Test
    fun imeSearchActionLaunchesFirstMatch() {
        var launched: AppInfo? = null
        setOverlay(onLaunch = { launched = it })

        rule.onNodeWithTag("search_field").performClick()
        rule.onNodeWithTag("search_field").performTextInput("mail")
        rule.onNodeWithText("НАЙДЕНО: 1").assertExists()
        rule.onNodeWithTag("search_field").performImeAction()

        rule.runOnIdle { assertEquals(beta, launched) }
    }

    @Test
    fun imeSearchActionWithNoResultsDoesNotLaunch() {
        var launched: AppInfo? = null
        setOverlay(onLaunch = { launched = it })

        rule.onNodeWithTag("search_field").performClick()
        rule.onNodeWithTag("search_field").performTextInput("zzz")
        rule.onNodeWithTag("search_field").performImeAction()

        rule.runOnIdle { assertNull(launched) }
    }

    @Test
    fun clickingResultLaunchesThatApp() {
        var launched: AppInfo? = null
        setOverlay(onLaunch = { launched = it })

        rule.onNodeWithText("Альфа").performClick()
        rule.runOnIdle { assertEquals(alpha, launched) }
    }

    @Test
    fun closeButtonAndScrimDismiss() {
        var dismissCount = 0
        setOverlay(onDismiss = { dismissCount++ })

        rule.onNodeWithText("[ ЗАКРЫТЬ ]").performClick()
        rule.runOnIdle { assertEquals(1, dismissCount) }

        // Left edge of the scrim, outside the inset panel (below the status bar inset).
        rule.onRoot().performTouchInput { click(Offset(4f, center.y)) }
        rule.runOnIdle { assertEquals(2, dismissCount) }
    }
}
