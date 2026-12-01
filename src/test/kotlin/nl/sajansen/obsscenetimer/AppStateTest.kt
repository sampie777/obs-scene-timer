package nl.sajansen.obsscenetimer

import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.objects.OBSSceneTimer
import nl.sajansen.obsscenetimer.objects.TScene
import nl.sajansen.obsscenetimer.objects.TimerState
import nl.sajansen.obsscenetimer.objects.notifications.Notification
import nl.sajansen.obsscenetimer.objects.notifications.Notifications
import nl.sajansen.obsscenetimer.obs.OBSConnectionStatus
import nl.sajansen.obsscenetimer.obs.OBSState
import nl.sajansen.obsscenetimer.themes.Theme
import kotlin.test.*

class AppStateTest {

    @BeforeTest
    fun before() {
        resetConfig()
        Theme.init()
        OBSSceneTimer.stop()
        OBSSceneTimer.resetValue()
        OBSSceneTimer.setMaxTimerValue(0)
        OBSState.scenes.clear()
        OBSState.currentScene = TScene("")
        OBSState.connectionStatus = OBSConnectionStatus.UNKNOWN
        OBSState.clientActivityStatus = null
        Notifications.clear()
        AppState.setWindowCloseCallback(null)
        AppState.dismissPopupNotification()
        AppState.dismissUpdatePopup()
        AppState.refreshAll()
    }

    @Test
    fun testRefreshTimerUpdatesStateFlow() {
        OBSState.connectionStatus = OBSConnectionStatus.CONNECTED
        OBSState.currentScene = TScene("Intro", timeLimit = 60)
        OBSSceneTimer.setMaxTimerValue(60)
        OBSSceneTimer.increase()

        AppState.refreshTimer()

        val state = AppState.timerState.value
        assertEquals(1L, state.elapsedSeconds)
        assertEquals(59L, state.remainingSeconds)
        assertEquals(60L, state.maxSeconds)
        assertEquals("0:00:01", state.elapsedClock)
        assertEquals("0:00:59", state.remainingClock)
        assertTrue(state.isTimed)
        assertEquals(TimerState.NEUTRAL, state.timerState)
        assertEquals("Intro", state.sceneDisplayName)
    }

    @Test
    fun testSwitchedScenesAndOnSceneTimeLimitUpdated() {
        val scene1 = TScene("Scene 1", timeLimit = 15)
        OBSState.scenes.add(scene1)
        OBSState.currentScene = scene1
        OBSState.connectionStatus = OBSConnectionStatus.CONNECTED

        AppState.switchedScenes()
        assertEquals("Scene 1", AppState.scenesState.value.currentSceneName)
        assertEquals(1, AppState.scenesState.value.scenes.size)

        scene1.timeLimit = 45
        AppState.onSceneTimeLimitUpdated(scene1)

        assertEquals(45L, OBSSceneTimer.getMaxTimerValue())
        assertEquals(45L, AppState.timerState.value.maxSeconds)
    }

    @Test
    fun testNotificationsAndPopupLifecycle() {
        val notification = Notification("Alert body", "System")
        Notifications.list.add(notification)

        AppState.showPopupNotification(notification)
        assertEquals(notification, AppState.notificationsState.value.popupNotification)
        assertEquals(1, AppState.notificationsState.value.notifications.size)

        AppState.dismissPopupNotification()
        assertNull(AppState.notificationsState.value.popupNotification)
    }

    @Test
    fun testUpdatePopupAndFullscreenToggling() {
        AppState.showUpdatePopup("v9.9.9")
        assertEquals("v9.9.9", AppState.windowState.value.updateAvailableVersion)

        AppState.dismissUpdatePopup()
        assertNull(AppState.windowState.value.updateAvailableVersion)

        val initialFullscreen = AppState.windowState.value.isFullscreen
        AppState.toggleFullscreen()
        assertEquals(!initialFullscreen, AppState.windowState.value.isFullscreen)
        assertEquals(!initialFullscreen, Config.mainWindowsIsFullscreen)
    }

    @Test
    fun testWindowCloseCallbackIsInvokedBySaveWindowState() {
        var callbackCalled = false
        AppState.setWindowCloseCallback { callbackCalled = true }

        AppState.saveWindowState()

        assertTrue(callbackCalled)
    }
}
