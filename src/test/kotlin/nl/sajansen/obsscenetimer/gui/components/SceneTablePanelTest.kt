package nl.sajansen.obsscenetimer.gui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import nl.sajansen.obsscenetimer.AppState
import nl.sajansen.obsscenetimer.ScenesUiState
import nl.sajansen.obsscenetimer.objects.OBSSceneTimer
import nl.sajansen.obsscenetimer.objects.TScene
import nl.sajansen.obsscenetimer.objects.TSource
import nl.sajansen.obsscenetimer.objects.TVideoFile
import nl.sajansen.obsscenetimer.obs.OBSClientStatus
import nl.sajansen.obsscenetimer.obs.OBSState
import nl.sajansen.obsscenetimer.resetConfig
import nl.sajansen.obsscenetimer.themes.AppTheme
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class SceneTablePanelTest {

    @BeforeTest
    fun before() {
        resetConfig()
        OBSState.scenes.clear()
        OBSState.currentScene = TScene("")
        OBSState.clientActivityStatus = null
        OBSSceneTimer.stop()
        OBSSceneTimer.setMaxTimerValue(0)
        AppState.refreshAll()
    }

    @Test
    fun testSceneDurationHelperParsesAndResetsNegative() {
        val scene = TScene("scene1")
        OBSState.currentScene = scene

        assertTrue(SceneDurationHelper.applyInputText(scene, "0:10"))
        assertEquals(10, scene.timeLimit)
        assertEquals(10L, OBSSceneTimer.getMaxTimerValue())

        SceneDurationHelper.applyInputText(scene, "-1")
        assertNull(scene.timeLimit)
        assertEquals(0L, OBSSceneTimer.getMaxTimerValue())
    }

    @Test
    fun testSceneTableDisplaysClientModeMessage() = runComposeUiTest {
        setContent {
            AppTheme {
                SceneTablePanel(state = ScenesUiState(remoteSyncClientMode = true))
            }
        }

        onNodeWithText("Scenes are not loaded in Client mode").assertIsDisplayed()
    }

    @Test
    fun testSceneTableEditsLimitAndShowsStatusIndicators() = runComposeUiTest {
        val loadedScene = TScene("Intro", timeLimit = 9).apply {
            sources.add(TSource(file = TVideoFile(duration = 20), settingsLoaded = true))
            sourcesAreLoaded = true
        }
        val loadingScene = TScene("LoadingScene").apply {
            sources.add(TSource(file = TVideoFile(duration = 10), settingsAreLoading = true))
            sourcesAreLoaded = true
        }
        val unloadedScene = TScene("WarningScene").apply {
            sourcesAreLoaded = false
        }

        OBSState.scenes.addAll(listOf(loadedScene, loadingScene, unloadedScene))
        OBSState.currentScene = loadedScene
        AppState.refreshScenes()

        setContent {
            AppTheme {
                SceneTablePanel(
                    state = ScenesUiState(
                        scenes = listOf(loadedScene, loadingScene, unloadedScene),
                        currentSceneName = "Intro",
                        autoCalculateBySources = true,
                        isObsLocalhost = true,
                        clientActivityStatus = null,
                    )
                )
            }
        }

        onNodeWithTag("scene_row_Intro").assertIsDisplayed()
        onNodeWithTag("scene_input_Intro").assertTextContains("0:09")
        onNodeWithTag("scene_reload_Intro").assertIsDisplayed()
        onNodeWithTag("scene_loading_LoadingScene").assertIsDisplayed()
        onNodeWithTag("scene_warning_WarningScene").assertIsDisplayed()

        onNodeWithTag("scene_input_Intro").performTextReplacement("0:25")
        assertEquals(25, loadedScene.timeLimit)
        assertEquals(25L, OBSSceneTimer.getMaxTimerValue())

        onNodeWithTag("scene_reload_Intro").performClick()
        assertNull(loadedScene.timeLimit)
        assertEquals(20L, OBSSceneTimer.getMaxTimerValue())
    }

    @Test
    fun testSceneSourceIndicatorsRespectLoadingClientActivityStatus() = runComposeUiTest {
        val scene = TScene("SceneA").apply {
            sources.add(TSource(file = TVideoFile(duration = 10)))
            sourcesAreLoaded = true
        }

        setContent {
            AppTheme {
                SceneTablePanel(
                    state = ScenesUiState(
                        scenes = listOf(scene),
                        autoCalculateBySources = true,
                        isObsLocalhost = true,
                        clientActivityStatus = OBSClientStatus.LOADING_SCENE_SOURCES,
                    )
                )
            }
        }

        onNodeWithTag("scene_loading_SceneA").assertIsDisplayed()
    }

    @Test
    fun testSceneTimeInputsAreAlignedToRight() = runComposeUiTest {
        val shortScene = TScene("A", timeLimit = 10)
        val groupedScene = TScene("Longer Scene Name", timeLimit = 20).apply {
            groups.add(1)
        }

        setContent {
            AppTheme {
                Box(modifier = Modifier.width(500.dp)) {
                    SceneTablePanel(
                        state = ScenesUiState(
                            scenes = listOf(shortScene, groupedScene),
                        )
                    )
                }
            }
        }

        val rowBounds = onNodeWithTag("scene_row_A").fetchSemanticsNode().boundsInRoot
        val shortInputBounds = onNodeWithTag("scene_input_A").fetchSemanticsNode().boundsInRoot
        val groupedInputBounds = onNodeWithTag("scene_input_Longer Scene Name").fetchSemanticsNode().boundsInRoot

        assertEquals(groupedInputBounds.left, shortInputBounds.left, 0.5f)
        assertEquals(groupedInputBounds.right, shortInputBounds.right, 0.5f)
        assertTrue(shortInputBounds.left > rowBounds.left + rowBounds.width / 2f)
    }
}
