package nl.sajansen.obsscenetimer.gui.components

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import nl.sajansen.obsscenetimer.TimerUiState
import nl.sajansen.obsscenetimer.objects.TimerState
import nl.sajansen.obsscenetimer.themes.AppTheme
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class TimerPanelTest {

    @Test
    fun testTimerPanelDisplaysElapsedAndRemainingOnlyWhenTimed() = runComposeUiTest {
        val state = mutableStateOf(
            TimerUiState(
                elapsedSeconds = 0L,
                remainingSeconds = 0L,
                maxSeconds = 0L,
                elapsedClock = "0:00:00",
                remainingClock = "0:00:00",
                isTimed = false,
                sceneDisplayName = "Waiting for connection...",
            )
        )

        setContent {
            AppTheme(themeName = "LightTheme") {
                TimerPanel(state = state.value)
            }
        }

        onNodeWithTag("timer_scene_label").assertTextEquals("Waiting for connection...")
        onNodeWithTag("timer_up_label").assertIsDisplayed().assertTextEquals("0:00:00")
        onNodeWithTag("timer_down_label").assertDoesNotExist()
        onNodeWithTag("timer_progress_bar").assertDoesNotExist()

        state.value = state.value.copy(
            elapsedSeconds = 2L,
            remainingSeconds = 1L,
            maxSeconds = 3L,
            elapsedClock = "0:00:02",
            remainingClock = "0:00:01",
            isTimed = true,
            timerState = TimerState.APPROACHING,
            sceneDisplayName = "scene1",
        )

        onNodeWithTag("timer_scene_label").assertTextEquals("scene1")
        onNodeWithTag("timer_up_label").assertTextEquals("0:00:02")
        onNodeWithTag("timer_down_label").assertIsDisplayed().assertTextEquals("0:00:01")
        onNodeWithTag("timer_progress_bar").assertIsDisplayed()
    }

    @Test
    fun testResetButtonAndClientModeToggle() = runComposeUiTest {
        var resetClicked = false
        val state = mutableStateOf(TimerUiState(remoteSyncClientMode = false))

        setContent {
            AppTheme(themeName = "DarkTheme") {
                TimerPanel(
                    state = state.value,
                    onResetTimer = { resetClicked = true },
                )
            }
        }

        onNodeWithTag("reset_timer_button").assertIsDisplayed().performClick()
        assertTrue(resetClicked)

        state.value = state.value.copy(remoteSyncClientMode = true)
        onNodeWithTag("reset_timer_button").assertDoesNotExist()
        onNodeWithText("Client mode").assertIsDisplayed()
    }

    @Test
    fun testTimerPanelDisplaysPausedAndLoopingMediaStatus() = runComposeUiTest {
        val state = mutableStateOf(TimerUiState(isPaused = false, isLooping = false))

        setContent {
            AppTheme(themeName = "LightTheme") {
                TimerPanel(state = state.value)
            }
        }

        onNodeWithTag("timer_media_status").assertDoesNotExist()

        state.value = state.value.copy(isPaused = true, isLooping = false)
        onNodeWithTag("timer_media_status").assertIsDisplayed().assertTextEquals("Paused")

        state.value = state.value.copy(isPaused = true, isLooping = true)
        onNodeWithTag("timer_media_status").assertIsDisplayed().assertTextEquals("Paused • Looping")

        state.value = state.value.copy(remoteSyncClientMode = true)
        onNodeWithTag("timer_media_status").assertDoesNotExist()
    }
}
