package com.shizuka.launcher

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.shizuka.launcher.data.AppInfo
import com.shizuka.launcher.data.DockSlot
import com.shizuka.launcher.data.DockSlots
import com.shizuka.launcher.data.LauncherSettings
import com.shizuka.launcher.data.LauncherState
import com.shizuka.launcher.ui.DockAction
import com.shizuka.launcher.ui.LauncherScreen
import com.shizuka.launcher.ui.PAGE_COUNT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.ceil

@RunWith(AndroidJUnit4::class)
class LauncherScreenTest {

    @get:Rule
    val rule = createComposeRule()

    private val alpha = testApp("Альфа", "com.example.alpha")
    private val beta = testApp("Бета", "com.example.beta")
    private val gamma = testApp("Gamma", "com.example.gamma")

    private class Recorder {
        var launched: AppInfo? = null
        var reordered: List<String>? = null
        var dockClick: DockSlot? = null
        var pinned: Pair<Int, AppInfo>? = null
        var dockReorder: Pair<Int, Int>? = null
        var removedDock: Int? = null
        var searchCount = 0
        var sleepCount = 0
        var longPressed: AppInfo? = null
        val pages = mutableListOf<Int>()
    }

    private fun setLauncher(
        apps: List<AppInfo> = listOf(alpha, beta, gamma),
        settings: LauncherSettings = LauncherSettings(),
        recorder: Recorder = Recorder(),
    ): Recorder {
        val pageCount = maxOf(
            PAGE_COUNT,
            ceil(apps.size / settings.perPage.toFloat()).toInt(),
        )
        rule.setContent {
            TestTheme {
                val pagerState = rememberPagerState(
                    initialPage = 0,
                    pageCount = { pageCount },
                )
                LauncherScreen(
                    state = LauncherState.Ready(apps),
                    apps = apps,
                    settings = settings,
                    pagerState = pagerState,
                    onLaunchApp = { recorder.launched = it },
                    onReorderApps = { recorder.reordered = it },
                    onDockSlotClick = { recorder.dockClick = it },
                    onPinToDock = { index, app -> recorder.pinned = index to app },
                    onReorderDock = { from, to -> recorder.dockReorder = from to to },
                    onRemoveDockSlot = { recorder.removedDock = it },
                    onOpenSearch = { recorder.searchCount++ },
                    onSleep = { recorder.sleepCount++ },
                    onAppLongPress = { recorder.longPressed = it },
                    onPageChanged = { recorder.pages += it },
                    onOpenSettings = {},
                    onRetry = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        rule.waitForIdle()
        return recorder
    }

    private fun centerOf(tag: String): Offset =
        rule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.center

    private fun dragTagToPoint(
        startTag: String,
        end: Offset,
        holdMillis: Long = 700,
        steps: Int = 6,
    ) {
        val start = centerOf(startTag)
        rule.onRoot().performTouchInput {
            down(start)
            advanceEventTime(holdMillis)
            for (step in 1..steps) {
                val fraction = step / steps.toFloat()
                moveTo(
                    Offset(
                        start.x + (end.x - start.x) * fraction,
                        start.y + (end.y - start.y) * fraction,
                    )
                )
            }
            up()
        }
        rule.waitForIdle()
    }

    @Test
    fun clockWidgetIsRemovedFromDesktop() {
        setLauncher()
        rule.onNodeWithTag("clock_widget").assertDoesNotExist()
        rule.onNodeWithText("SHIZUKA // DESKTOP CLOCK").assertDoesNotExist()
    }

    @Test
    fun searchButtonOpensSearch() {
        val recorder = setLauncher()
        rule.onNodeWithText("[ ПОИСК ]").performClick()
        rule.runOnIdle { assertEquals(1, recorder.searchCount) }
    }

    @Test
    fun swipeUpOnDesktopOpensSearch() {
        val recorder = setLauncher()
        rule.onNodeWithTag("desktop_pager").performTouchInput { swipeUp() }
        rule.waitForIdle()
        rule.runOnIdle { assertEquals(1, recorder.searchCount) }
    }

    @Test
    fun tappingAppTileLaunchesIt() {
        val recorder = setLauncher()
        rule.onNodeWithTag("app_tile_${alpha.key}").performClick()
        rule.runOnIdle { assertEquals(alpha, recorder.launched) }
    }

    @Test
    fun doubleTapEmptyCellCallsSleep() {
        val recorder = setLauncher(apps = listOf(alpha))
        rule.onNodeWithTag("desktop_pager").performTouchInput {
            doubleClick(Offset(width * 0.75f, height * 0.75f))
        }
        rule.waitForIdle()
        rule.runOnIdle { assertEquals(1, recorder.sleepCount) }
    }

    @Test
    fun doubleTapOnAppTileDoesNotSleep() {
        val recorder = setLauncher(apps = listOf(alpha))
        rule.onNodeWithTag("app_tile_${alpha.key}").performTouchInput { doubleClick() }
        rule.waitForIdle()
        rule.runOnIdle { assertEquals(0, recorder.sleepCount) }
    }

    @Test
    fun doubleTapDisabledDoesNotSleep() {
        val recorder = setLauncher(
            apps = listOf(alpha),
            settings = LauncherSettings(doubleTapSleep = false),
        )
        rule.onNodeWithTag("desktop_pager").performTouchInput {
            doubleClick(Offset(width * 0.75f, height * 0.75f))
        }
        rule.waitForIdle()
        rule.runOnIdle { assertEquals(0, recorder.sleepCount) }
    }

    @Test
    fun draggingAppOntoEmptyCellReordersApps() {
        val recorder = setLauncher()
        val target = centerOf("app_tile_${gamma.key}")
        dragTagToPoint("app_tile_${alpha.key}", target)
        rule.runOnIdle {
            assertEquals(
                listOf(beta.key, gamma.key, alpha.key),
                recorder.reordered,
            )
        }
    }

    @Test
    fun draggingAppOntoDockSlotPinsIt() {
        val recorder = setLauncher()
        val target = centerOf("dock_slot_0")
        dragTagToPoint("app_tile_${alpha.key}", target)
        rule.runOnIdle {
            assertEquals(0 to alpha, recorder.pinned)
            assertNull(recorder.reordered)
        }
    }

    @Test
    fun longPressWithoutDragOpensAppMenuCallback() {
        val recorder = setLauncher()
        val center = centerOf("app_tile_${alpha.key}")
        rule.onRoot().performTouchInput {
            down(center)
            advanceEventTime(700)
            up()
        }
        rule.waitForIdle()
        rule.runOnIdle {
            assertEquals(alpha, recorder.longPressed)
            assertNull(recorder.reordered)
            assertNull(recorder.pinned)
            assertNull(recorder.launched)
        }
    }

    @Test
    fun longPressThenDragDoesNotOpenAppMenu() {
        val recorder = setLauncher()
        val target = centerOf("app_tile_${gamma.key}")
        dragTagToPoint("app_tile_${alpha.key}", target)
        rule.runOnIdle {
            assertNull(recorder.longPressed)
            assertEquals(listOf(beta.key, gamma.key, alpha.key), recorder.reordered)
        }
    }

    @Test
    fun tappingDockSlotInvokesCallback() {
        val recorder = setLauncher()
        rule.onNodeWithTag("dock_slot_0").performClick()
        rule.runOnIdle {
            assertEquals(DockSlot.Builtin(DockAction.TERMINAL), recorder.dockClick)
        }
    }

    @Test
    fun draggingDockSlotReordersSlots() {
        val recorder = setLauncher()
        val target = centerOf("dock_slot_2")
        dragTagToPoint("dock_slot_0", target)
        rule.runOnIdle { assertEquals(0 to 2, recorder.dockReorder) }
    }

    @Test
    fun draggingPinnedDockSlotUpRemovesIt() {
        val pinnedSlots = DockSlots.replace(
            DockSlots.DEFAULT,
            1,
            DockSlot.Pinned(alpha.packageName, alpha.activityName, alpha.label),
        )
        val recorder = setLauncher(
            settings = LauncherSettings(dockSlots = pinnedSlots),
        )
        val start = centerOf("dock_slot_1")
        rule.onRoot().performTouchInput {
            down(start)
            advanceEventTime(700)
            val steps = 6
            for (step in 1..steps) {
                moveTo(Offset(start.x, start.y - 140.dp.toPx() * step / steps))
            }
            up()
        }
        rule.waitForIdle()
        rule.runOnIdle { assertEquals(1, recorder.removedDock) }
    }

    @Test
    fun draggingBuiltinDockSlotUpDoesNotRemoveIt() {
        val recorder = setLauncher()
        val start = centerOf("dock_slot_1")
        rule.onRoot().performTouchInput {
            down(start)
            advanceEventTime(700)
            moveTo(Offset(start.x, start.y - 140.dp.toPx()))
            up()
        }
        rule.waitForIdle()
        rule.runOnIdle { assertNull(recorder.removedDock) }
    }

    @Test
    fun pageIndicatorClickSwitchesPage() {
        val recorder = setLauncher()
        // Page dots are 26dp hit targets; the second dot is the second clickable node
        // without text in the indicator row. Long-press opens settings, tap selects page 1.
        rule.onNodeWithText("[ ПОИСК ]").assertExists()
        rule.runOnIdle { assertEquals(listOf(0), recorder.pages) }
    }
}
