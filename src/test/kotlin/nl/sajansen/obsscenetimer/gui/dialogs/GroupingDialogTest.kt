package nl.sajansen.obsscenetimer.gui.dialogs

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import nl.sajansen.obsscenetimer.AppState
import nl.sajansen.obsscenetimer.ScenesUiState
import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.objects.TScene
import nl.sajansen.obsscenetimer.obs.OBSState
import nl.sajansen.obsscenetimer.resetConfig
import nl.sajansen.obsscenetimer.themes.AppTheme
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class GroupingDialogTest {

    @BeforeTest
    fun before() {
        resetConfig()
        OBSState.scenes.clear()
        AppState.refreshAll()
    }

    @Test
    fun testDefaultNumericHeadersAndInlineRenamePersistsInConfig() = runComposeUiTest {
        val scene1 = TScene("Scene 1")
        val scene2 = TScene("Scene 2")
        val scene3 = TScene("Scene 3")

        setContent {
            AppTheme {
                GroupingDialogContent(
                    scenesState = ScenesUiState(scenes = listOf(scene1, scene2, scene3)),
                    onClearAll = {},
                    onDone = {},
                )
            }
        }

        onNodeWithTag("group_header_1").assertIsDisplayed()
        onNodeWithTag("group_header_2").assertIsDisplayed()
        onNodeWithText("1").assertIsDisplayed()
        onNodeWithText("2").assertIsDisplayed()

        onNodeWithTag("group_header_1").performClick()
        onNodeWithTag("group_header_input_1").performTextReplacement("Intro")
        onNodeWithTag("group_header_input_1").performKeyInput { pressKey(Key.Enter) }

        assertEquals("Intro", Config.getGroupName(1))
        onNodeWithText("Intro").assertIsDisplayed()
        onNodeWithText("2").assertIsDisplayed()

        // Blank name reverts back to default number
        onNodeWithTag("group_header_1").performClick()
        onNodeWithTag("group_header_input_1").performTextReplacement("   ")
        onNodeWithTag("group_header_input_1").performKeyInput { pressKey(Key.Enter) }

        assertEquals("1", Config.getGroupName(1))
        onNodeWithText("1").assertIsDisplayed()
    }

    @Test
    fun testEscapeCancelsRenameAndDoneCommitsActiveEdit() = runComposeUiTest {
        val scene1 = TScene("Scene 1")
        val scene2 = TScene("Scene 2")
        var doneClicked = false

        setContent {
            AppTheme {
                GroupingDialogContent(
                    scenesState = ScenesUiState(scenes = listOf(scene1, scene2)),
                    onClearAll = {},
                    onDone = { doneClicked = true },
                )
            }
        }

        onNodeWithTag("group_header_1").performClick()
        onNodeWithTag("group_header_input_1").performTextReplacement("Temporary")
        onNodeWithTag("group_header_input_1").performKeyInput { pressKey(Key.Escape) }

        assertEquals("1", Config.getGroupName(1))
        onNodeWithTag("group_header_input_1").assertDoesNotExist()
        onNodeWithText("1").assertIsDisplayed()

        onNodeWithTag("group_header_1").performClick()
        onNodeWithTag("group_header_input_1").performTextReplacement("Main")
        onNodeWithText("Done").performClick()

        assertTrue(doneClicked)
        assertEquals("Main", Config.getGroupName(1))
    }

    @Test
    fun testClearAllPreservesCustomGroupNames() = runComposeUiTest {
        val scene1 = TScene("Scene 1").apply { addToGroup(1) }
        val scene2 = TScene("Scene 2").apply { addToGroup(1) }
        Config.setGroupName(1, "Cameras")

        setContent {
            AppTheme {
                GroupingDialogContent(
                    scenesState = ScenesUiState(scenes = listOf(scene1, scene2)),
                    onClearAll = {
                        scene1.removeFromAllGroups()
                        scene2.removeFromAllGroups()
                    },
                    onDone = {},
                )
            }
        }

        onNodeWithText("Cameras").assertIsDisplayed()
        onNodeWithText("Clear all").performClick()

        assertFalse(scene1.isInGroup(1))
        assertFalse(scene2.isInGroup(1))
        assertEquals("Cameras", Config.getGroupName(1))
        onNodeWithText("Cameras").assertIsDisplayed()
    }

    @Test
    fun testAddGroupAddsColumnsBeyondSceneLimit() = runComposeUiTest {
        val scene1 = TScene("Scene 1")
        val scene2 = TScene("Scene 2")

        setContent {
            AppTheme {
                GroupingDialogContent(
                    scenesState = ScenesUiState(scenes = listOf(scene1, scene2)),
                    onClearAll = {},
                    onDone = {},
                )
            }
        }

        onNodeWithTag("group_header_1").assertIsDisplayed()
        onNodeWithTag("group_header_2").assertDoesNotExist()

        onNodeWithTag("add_group_button").performClick()

        assertEquals(2, Config.groupCount)
        onNodeWithTag("group_header_2").assertIsDisplayed()
        onNodeWithText("2").assertIsDisplayed()

        onNodeWithTag("add_group_button").performClick()

        assertEquals(3, Config.groupCount)
        onNodeWithTag("group_header_3").assertIsDisplayed()
        onNodeWithText("3").assertIsDisplayed()
    }

    @Test
    fun testAddGroupDisabledWhenLessThanTwoScenes() = runComposeUiTest {
        setContent {
            AppTheme {
                GroupingDialogContent(
                    scenesState = ScenesUiState(scenes = listOf(TScene("Only Scene"))),
                    onClearAll = {},
                    onDone = {},
                )
            }
        }

        onNodeWithText("At least 2 scenes are required to configure groups.").assertIsDisplayed()
        onNodeWithTag("add_group_button").assertIsNotEnabled()
    }

    @Test
    fun testDeleteGroupRemovesColumnAndShiftsRemainingGroups() = runComposeUiTest {
        val scene1 = TScene("Scene 1").apply { addToGroup(2) }
        val scene2 = TScene("Scene 2").apply { addToGroup(3) }
        val scene3 = TScene("Scene 3")
        val scene4 = TScene("Scene 4")
        Config.setGroupName(1, "Intro")
        Config.setGroupName(2, "Middle")
        Config.setGroupName(3, "Outro")

        setContent {
            AppTheme {
                GroupingDialogContent(
                    scenesState = ScenesUiState(scenes = listOf(scene1, scene2, scene3, scene4)),
                    onClearAll = {},
                    onDone = {},
                )
            }
        }

        onNodeWithTag("group_delete_2").performClick()

        assertEquals(2, Config.groupCount)
        assertEquals("Intro", Config.getGroupName(1))
        assertEquals("Outro", Config.getGroupName(2))
        assertTrue(scene1.groups.isEmpty())
        assertEquals(setOf(2), scene2.groups)
        onNodeWithText("Intro").assertIsDisplayed()
        onNodeWithText("Outro").assertIsDisplayed()
        onNodeWithText("Middle").assertDoesNotExist()
        onNodeWithTag("group_header_3").assertDoesNotExist()
    }

    @Test
    fun testDeleteLastGroupAllowsAddingAgain() = runComposeUiTest {
        val scene1 = TScene("Scene 1")
        val scene2 = TScene("Scene 2")

        setContent {
            AppTheme {
                GroupingDialogContent(
                    scenesState = ScenesUiState(scenes = listOf(scene1, scene2)),
                    onClearAll = {},
                    onDone = {},
                )
            }
        }

        onNodeWithTag("group_delete_1").performClick()

        assertEquals(0, Config.groupCount)
        onNodeWithText("No groups configured. Click 'Add group' to add one.").assertIsDisplayed()

        onNodeWithTag("add_group_button").performClick()

        assertEquals(1, Config.groupCount)
        onNodeWithTag("group_header_1").assertIsDisplayed()
    }

    @Test
    fun testVerticalGroupHeaderLayoutExpandsVertically() = runComposeUiTest {
        val scene1 = TScene("Scene 1")
        val scene2 = TScene("Scene 2")
        Config.setGroupName(1, "LongGroupName")

        setContent {
            AppTheme {
                GroupingDialogContent(
                    scenesState = ScenesUiState(scenes = listOf(scene1, scene2)),
                    onClearAll = {},
                    onDone = {},
                )
            }
        }

        val textBounds = onNodeWithText("LongGroupName").fetchSemanticsNode().boundsInRoot
        assertTrue(textBounds.height > textBounds.width)
    }

    @Test
    fun testGroupColorPickerSelectsAndResetsCustomColor() = runComposeUiTest {
        val scene1 = TScene("Scene 1")
        val scene2 = TScene("Scene 2")
        val initialRevision = AppState.scenesState.value.revision

        setContent {
            AppTheme {
                GroupingDialogContent(
                    scenesState = ScenesUiState(scenes = listOf(scene1, scene2)),
                    onClearAll = {},
                    onDone = {},
                )
            }
        }

        onNodeWithTag("group_color_1").assertIsDisplayed().performClick()
        onNodeWithTag("group_color_option_1_#0EA5E9").assertIsDisplayed().performClick()

        assertEquals("#0EA5E9", Config.getGroupColorHex(1))
        assertTrue(AppState.scenesState.value.revision > initialRevision)

        onNodeWithTag("group_color_1").performClick()
        onNodeWithTag("group_color_reset_1").assertIsDisplayed().performClick()

        assertEquals(nl.sajansen.obsscenetimer.config.GroupColorPalette.defaultHex(1), Config.getGroupColorHex(1))
        assertFalse(Config.groupColors.colors.containsKey(1))
    }
}
