package com.shizuka.launcher

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.shizuka.launcher.data.AppInfo
import com.shizuka.launcher.data.DockSlot
import com.shizuka.launcher.data.DockSlots
import com.shizuka.launcher.ui.AppContextSheet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppContextSheetTest {

    @get:Rule
    val rule = createComposeRule()

    private val alpha = testApp("Альфа", "com.example.alpha")

    private class Recorder {
        var pinnedSlot: Int? = null
        var unpinned = 0
        var hidden = 0
        var uninstalled = 0
        var info = 0
        var renamed: String? = null
        var usage = 0
        var settings = 0
        var dismissed = 0
    }

    private fun setSheet(
        app: AppInfo = alpha,
        originalLabel: String = alpha.label,
        isSystemApp: Boolean = false,
        pinnedSlot: Int? = null,
        dockSlots: List<DockSlot> = DockSlots.DEFAULT,
        recorder: Recorder = Recorder(),
    ): Recorder {
        rule.setContent {
            TestTheme {
                AppContextSheet(
                    app = app,
                    originalLabel = originalLabel,
                    isSystemApp = isSystemApp,
                    pinnedSlot = pinnedSlot,
                    dockSlots = dockSlots,
                    onPinToSlot = { recorder.pinnedSlot = it },
                    onUnpin = { recorder.unpinned++ },
                    onHide = { recorder.hidden++ },
                    onUninstall = { recorder.uninstalled++ },
                    onOpenAppInfo = { recorder.info++ },
                    onRename = { recorder.renamed = it },
                    onOpenUsageAccess = { recorder.usage++ },
                    onOpenSettings = { recorder.settings++ },
                    onDismiss = { recorder.dismissed++ },
                )
            }
        }
        rule.waitForIdle()
        return recorder
    }

    @Test
    fun headerRowsAndSystemUninstallExplanation() {
        val recorder = setSheet(isSystemApp = true)

        rule.onNodeWithText("Альфа").assertExists()
        rule.onNodeWithText("com.example.alpha").assertExists()
        rule.onNodeWithText("ЗАКРЕПИТЬ В ДОКЕ").assertExists()
        rule.onNodeWithText("СКРЫТЬ ПРИЛОЖЕНИЕ").assertExists()
        rule.onNodeWithText("УДАЛИТЬ").assertExists()
        rule.onNodeWithText("Это системное приложение, его нельзя удалить.").assertExists()
        rule.onNodeWithTag("app_menu_uninstall_disabled").assertExists()
        rule.onNodeWithTag("app_menu_uninstall").assertDoesNotExist()
        rule.onNodeWithTag("app_menu_unpin").assertDoesNotExist()

        rule.onNodeWithTag("app_menu_info").performClick()
        rule.onNodeWithTag("app_menu_settings").performClick()
        rule.runOnIdle {
            assertEquals(1, recorder.info)
            assertEquals(1, recorder.settings)
            assertEquals(0, recorder.uninstalled)
        }
    }

    @Test
    fun userAppCanUninstallPinToSlotAndHideWithConfirmation() {
        val recorder = setSheet(isSystemApp = false)

        rule.onNodeWithTag("app_menu_uninstall").performClick()
        rule.runOnIdle { assertEquals(1, recorder.uninstalled) }

        rule.onNodeWithTag("app_menu_pin").performClick()
        for (index in 0 until DockSlots.SLOT_COUNT) {
            rule.onNodeWithTag("app_menu_pin_slot_$index").assertExists()
        }
        rule.onNodeWithTag("app_menu_pin_slot_2").performClick()
        rule.runOnIdle { assertEquals(2, recorder.pinnedSlot) }

        rule.onNodeWithTag("app_menu_hide").performClick()
        rule.onNodeWithText("СКРЫТЬ ПРИЛОЖЕНИЕ?").assertExists()
        rule.runOnIdle { assertEquals(0, recorder.hidden) }
        rule.onNodeWithTag("app_menu_confirm_hide").performClick()
        rule.runOnIdle { assertEquals(1, recorder.hidden) }
    }

    @Test
    fun pinnedAppShowsUnpinRowAndCanBeUnpinned() {
        val slots = DockSlots.replace(
            DockSlots.DEFAULT,
            1,
            DockSlot.Pinned(alpha.packageName, alpha.activityName, alpha.label),
        )
        val recorder = setSheet(pinnedSlot = 1, dockSlots = slots)

        rule.onNodeWithText("ЗАКРЕПЛЕНО В СЛОТЕ 2").assertExists()
        rule.onNodeWithTag("app_menu_unpin").performClick()
        rule.runOnIdle { assertEquals(1, recorder.unpinned) }
    }

    @Test
    fun moreSectionExpandsAndOpensUsageAccess() {
        val recorder = setSheet()

        rule.onNodeWithTag("app_menu_more_usage").assertDoesNotExist()
        rule.onNodeWithTag("app_menu_more").performClick()
        rule.onNodeWithTag("app_menu_more_usage").assertExists()
        rule.onNodeWithTag("app_menu_more_rename").assertExists()
        rule.onNodeWithTag("app_menu_more_info").assertExists()

        rule.onNodeWithTag("app_menu_more_usage").performClick()
        rule.runOnIdle { assertEquals(1, recorder.usage) }
    }

    @Test
    fun renameDialogSavesTrimmedLabel() {
        val recorder = setSheet()

        rule.onNodeWithTag("app_menu_rename").performClick()
        rule.onNodeWithTag("app_menu_rename_field").performTextReplacement("  Моё приложение  ")
        rule.onNodeWithTag("app_menu_rename_save").performClick()
        rule.runOnIdle {
            assertEquals("Моё приложение", recorder.renamed)
        }
    }

    @Test
    fun scrimTapDismisses() {
        val recorder = setSheet()
        rule.onNodeWithTag("app_menu_sheet").performClick()
        rule.runOnIdle {
            assertEquals(0, recorder.dismissed)
            assertNull(recorder.renamed)
        }
    }
}
