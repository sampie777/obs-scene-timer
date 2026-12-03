package nl.sajansen.obsscenetimer.gui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import nl.sajansen.obsscenetimer.AppState
import nl.sajansen.obsscenetimer.ScenesUiState
import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.config.PropertyLoader
import nl.sajansen.obsscenetimer.objects.OBSSceneTimer
import nl.sajansen.obsscenetimer.objects.TScene
import nl.sajansen.obsscenetimer.objects.TSource
import nl.sajansen.obsscenetimer.objects.TVideoFile
import nl.sajansen.obsscenetimer.obs.OBSClientStatus
import nl.sajansen.obsscenetimer.obs.OBSState
import nl.sajansen.obsscenetimer.resetConfig
import nl.sajansen.obsscenetimer.themes.AppTheme
import java.nio.file.Files
import kotlin.test.*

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
    fun testSceneDurationHelperSavesConfigOnEdit() {
        val originalFile = PropertyLoader.getPropertiesFile()
        val originalWriteToFile = PropertyLoader.writeToFile
        val tempDir = Files.createTempDirectory("obs-scene-timer-scene-edit-test-").toFile()
        try {
            val targetFile = tempDir.resolve("obs-scene-timer.properties")
            PropertyLoader.setPropertiesFileForTest(targetFile)
            PropertyLoader.writeToFile = true

            val scene = TScene("EditedScene").apply {
                sources.add(TSource(file = TVideoFile(duration = 12), settingsLoaded = true))
                sourcesAreLoaded = true
            }
            OBSState.scenes.add(scene)
            OBSState.currentScene = scene
            Config.save()

            assertTrue(SceneDurationHelper.applyInputText(scene, "0:42"))
            assertTrue(targetFile.readText().contains("\"timeLimit\"\\:42"))

            SceneDurationHelper.resetToAutoCalculated(scene)
            assertTrue(targetFile.readText().contains("\"timeLimit\"\\:null"))
        } finally {
            PropertyLoader.setPropertiesFileForTest(originalFile)
            PropertyLoader.writeToFile = originalWriteToFile
            tempDir.deleteRecursively()
        }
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

    @Test
    fun testSplitPaneMaintainsSceneTableWidthInDpOnHiDpi() = runComposeUiTest {
        val scene = TScene("My Scene Name", timeLimit = 15)

        setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f)) {
                AppTheme {
                    Box(modifier = Modifier.size(500.dp, 300.dp)) {
                        HorizontalSplitPane(
                            dividerPositionDp = 370,
                            onDividerPositionChanged = {},
                            minRightWidth = 100.dp,
                            leftContent = {
                                SceneTablePanel(
                                    state = ScenesUiState(scenes = listOf(scene)),
                                    modifier = Modifier.fillMaxSize().testTag("split_left_panel"),
                                )
                            },
                            rightContent = {
                                Box(modifier = Modifier.fillMaxSize())
                            },
                        )
                    }
                }
            }
        }

        val leftBounds = onNodeWithTag("split_left_panel").fetchSemanticsNode().boundsInRoot
        assertEquals(740f, leftBounds.width, 1f)
        onNodeWithText("My Scene Name").assertIsDisplayed()
        val sceneNameBounds = onNodeWithText("My Scene Name").fetchSemanticsNode().boundsInRoot
        assertTrue(sceneNameBounds.width > 100f)
    }

    @Test
    fun testSceneTableFiltersScenesAndClearsQuery() = runComposeUiTest {
        val intro = TScene("Intro Scene", timeLimit = 10)
        val main = TScene("Main Talk", timeLimit = 60)
        val outro = TScene("Outro Scene", timeLimit = 15)

        setContent {
            AppTheme {
                SceneTablePanel(
                    state = ScenesUiState(
                        scenes = listOf(intro, main, outro),
                    )
                )
            }
        }

        onNodeWithTag("scene_search_input").assertIsDisplayed()
        onNodeWithTag("scene_search_clear").assertDoesNotExist()
        onNodeWithTag("scene_row_Intro Scene").assertIsDisplayed()
        onNodeWithTag("scene_row_Main Talk").assertIsDisplayed()
        onNodeWithTag("scene_row_Outro Scene").assertIsDisplayed()

        onNodeWithTag("scene_search_input").performTextReplacement("scene")
        onNodeWithTag("scene_row_Intro Scene").assertIsDisplayed()
        onNodeWithTag("scene_row_Outro Scene").assertIsDisplayed()
        onNodeWithTag("scene_row_Main Talk").assertDoesNotExist()
        onNodeWithTag("scene_search_clear").assertIsDisplayed()

        onNodeWithTag("scene_search_input").performTextReplacement("nonexistent")
        onNodeWithTag("scene_search_empty").assertIsDisplayed()
        onNodeWithTag("scene_row_Intro Scene").assertDoesNotExist()

        onNodeWithTag("scene_search_clear").performClick()
        onNodeWithTag("scene_search_empty").assertDoesNotExist()
        onNodeWithTag("scene_row_Main Talk").assertIsDisplayed()
        onNodeWithTag("scene_search_clear").assertDoesNotExist()

        onNodeWithTag("scene_search_input").performTextReplacement("talk")
        onNodeWithTag("scene_row_Main Talk").assertIsDisplayed()
        onNodeWithTag("scene_row_Intro Scene").assertDoesNotExist()

        onNodeWithTag("scene_search_input").performKeyInput { pressKey(Key.Escape) }
        onNodeWithTag("scene_row_Intro Scene").assertIsDisplayed()
        onNodeWithTag("scene_search_clear").assertDoesNotExist()
    }

    @Test
    fun testSceneTableSearchHiddenWhenEmptyOrClientMode() = runComposeUiTest {
        setContent {
            AppTheme {
                SceneTablePanel(state = ScenesUiState(scenes = emptyList()))
            }
        }

        onNodeWithTag("scene_search_input").assertDoesNotExist()
        onNodeWithText("No scenes available").assertIsDisplayed()
    }

    @Test
    fun testSceneTableShowsAutoAdvanceIndicatorOnlyWhenEnabled() = runComposeUiTest {
        val enabledScene = TScene("A", timeLimit = 10).apply {
            autoAdvanceToNextScene = true
        }
        val enabledLongScene = TScene("Longer Enabled Scene Name", timeLimit = 15).apply {
            autoAdvanceToNextScene = true
        }
        val disabledScene = TScene("Disabled Scene", timeLimit = 20)

        setContent {
            AppTheme {
                Box(modifier = Modifier.width(500.dp)) {
                    SceneTablePanel(
                        state = ScenesUiState(scenes = listOf(enabledScene, enabledLongScene, disabledScene))
                    )
                }
            }
        }

        onNodeWithTag("scene_auto_advance_A").assertIsDisplayed()
        onNodeWithTag("scene_auto_advance_Longer Enabled Scene Name").assertIsDisplayed()
        onNodeWithTag("scene_auto_advance_Disabled Scene").assertDoesNotExist()

        val enabledInputBounds = onNodeWithTag("scene_input_A").fetchSemanticsNode().boundsInRoot
        val disabledInputBounds = onNodeWithTag("scene_input_Disabled Scene").fetchSemanticsNode().boundsInRoot
        assertEquals(disabledInputBounds.left, enabledInputBounds.left, 0.5f)
        assertEquals(disabledInputBounds.right, enabledInputBounds.right, 0.5f)

        val shortIconBounds = onNodeWithTag("scene_auto_advance_A").fetchSemanticsNode().boundsInRoot
        val longIconBounds = onNodeWithTag("scene_auto_advance_Longer Enabled Scene Name").fetchSemanticsNode().boundsInRoot
        assertEquals(longIconBounds.left, shortIconBounds.left, 0.5f)
        assertEquals(longIconBounds.right, shortIconBounds.right, 0.5f)
        assertTrue(shortIconBounds.right < enabledInputBounds.left)
    }

    @Test
    fun testSceneTableShowsGroupDotsLeftOfNameStackedMaxThreeVertically() = runComposeUiTest {
        val ungroupedScene = TScene("Ungrouped", timeLimit = 10)
        val multiGroupScene = TScene("MultiGroup", timeLimit = 20).apply {
            setGroups(setOf(1, 2, 3, 4, 5, 6, 7))
        }

        setContent {
            AppTheme {
                Box(modifier = Modifier.width(500.dp)) {
                    SceneTablePanel(
                        state = ScenesUiState(
                            scenes = listOf(ungroupedScene, multiGroupScene),
                        )
                    )
                }
            }
        }

        onNodeWithTag("scene_group_dots_Ungrouped").assertDoesNotExist()
        onNodeWithTag("scene_group_dots_MultiGroup").assertIsDisplayed()

        val dotsBounds = onNodeWithTag("scene_group_dots_MultiGroup").fetchSemanticsNode().boundsInRoot
        val nameBounds = onNodeWithText("MultiGroup").fetchSemanticsNode().boundsInRoot
        assertTrue(dotsBounds.right < nameBounds.left)

        val dot1 = onNodeWithTag("scene_group_dot_MultiGroup_1").fetchSemanticsNode().boundsInRoot
        val dot2 = onNodeWithTag("scene_group_dot_MultiGroup_2").fetchSemanticsNode().boundsInRoot
        val dot3 = onNodeWithTag("scene_group_dot_MultiGroup_3").fetchSemanticsNode().boundsInRoot
        val dot4 = onNodeWithTag("scene_group_dot_MultiGroup_4").fetchSemanticsNode().boundsInRoot
        val dot5 = onNodeWithTag("scene_group_dot_MultiGroup_5").fetchSemanticsNode().boundsInRoot
        val dot6 = onNodeWithTag("scene_group_dot_MultiGroup_6").fetchSemanticsNode().boundsInRoot
        val dot7 = onNodeWithTag("scene_group_dot_MultiGroup_7").fetchSemanticsNode().boundsInRoot

        // Column 1: 3 dots stacked vertically
        assertEquals(dot1.left, dot2.left, 0.5f)
        assertEquals(dot1.left, dot3.left, 0.5f)
        assertTrue(dot1.bottom < dot2.top)
        assertTrue(dot2.bottom < dot3.top)

        // Column 2: continues horizontally to the right of column 1
        assertTrue(dot4.left > dot1.right)
        assertEquals(dot4.left, dot5.left, 0.5f)
        assertEquals(dot4.left, dot6.left, 0.5f)
        assertEquals(dot1.top, dot4.top, 0.5f)
        assertEquals(dot2.top, dot5.top, 0.5f)
        assertEquals(dot3.top, dot6.top, 0.5f)

        // Column 3: continues horizontally to the right of column 2
        assertTrue(dot7.left > dot4.right)
        assertEquals(dot1.top, dot7.top, 0.5f)
    }
}
