package nl.sajansen.obsscenetimer.gui.dialogs

import androidx.compose.ui.test.*
import nl.sajansen.obsscenetimer.AppState
import nl.sajansen.obsscenetimer.ScenesUiState
import nl.sajansen.obsscenetimer.objects.TScene
import nl.sajansen.obsscenetimer.obs.OBSState
import nl.sajansen.obsscenetimer.resetConfig
import nl.sajansen.obsscenetimer.themes.AppTheme
import kotlin.test.*

@OptIn(ExperimentalTestApi::class)
class AutoAdvanceDialogTest {

    @BeforeTest
    fun before() {
        resetConfig()
        OBSState.scenes.clear()
        AppState.refreshAll()
    }

    @Test
    fun testTogglesPerSceneAutoAdvanceAndClearAll() = runComposeUiTest {
        val scene1 = TScene("Scene 1", timeLimit = 10)
        val scene2 = TScene("Scene 2", timeLimit = 20).apply { autoAdvanceToNextScene = true }
        OBSState.scenes.addAll(listOf(scene1, scene2))
        var doneClicked = false

        setContent {
            AppTheme {
                AutoAdvanceDialogContent(
                    scenesState = ScenesUiState(scenes = listOf(scene1, scene2)),
                    onClearAll = {
                        OBSState.scenes.forEach { it.autoAdvanceToNextScene = false }
                    },
                    onDone = { doneClicked = true },
                )
            }
        }

        onNodeWithTag("auto_advance_row_Scene 1").assertIsDisplayed()
        onNodeWithTag("auto_advance_row_Scene 2").assertIsDisplayed()
        onNodeWithTag("auto_advance_checkbox_Scene 1").assertIsOff()
        onNodeWithTag("auto_advance_checkbox_Scene 2").assertIsOn()

        onNodeWithTag("auto_advance_checkbox_Scene 1").performClick()
        assertTrue(scene1.autoAdvanceToNextScene)
        onNodeWithTag("auto_advance_checkbox_Scene 1").assertIsOn()

        onNodeWithText("Clear all").performClick()
        assertFalse(scene1.autoAdvanceToNextScene)
        assertFalse(scene2.autoAdvanceToNextScene)
        onNodeWithTag("auto_advance_checkbox_Scene 1").assertIsOff()
        onNodeWithTag("auto_advance_checkbox_Scene 2").assertIsOff()

        onNodeWithText("Done").performClick()
        assertTrue(doneClicked)
    }

    @Test
    fun testDisplaysEmptyMessage() = runComposeUiTest {
        setContent {
            AppTheme {
                AutoAdvanceDialogContent(
                    scenesState = ScenesUiState(scenes = emptyList()),
                    onClearAll = {},
                    onDone = {},
                )
            }
        }

        onNodeWithText("No scenes available.").assertIsDisplayed()
        onNodeWithText("Clear all").assertIsNotEnabled()
    }

    @Test
    fun testDisplaysClientModeMessage() = runComposeUiTest {
        setContent {
            AppTheme {
                AutoAdvanceDialogContent(
                    scenesState = ScenesUiState(
                        scenes = listOf(TScene("Scene 1")),
                        remoteSyncClientMode = true,
                    ),
                    onClearAll = {},
                    onDone = {},
                )
            }
        }

        onNodeWithText("Scenes are not loaded in Client mode.").assertIsDisplayed()
        onNodeWithText("Clear all").assertIsNotEnabled()
    }
}
