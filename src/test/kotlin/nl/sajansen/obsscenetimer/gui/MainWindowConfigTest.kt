package nl.sajansen.obsscenetimer.gui

import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import nl.sajansen.obsscenetimer.AppState
import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.config.ConfigDimension
import nl.sajansen.obsscenetimer.config.ConfigPoint
import nl.sajansen.obsscenetimer.objects.notifications.Notifications
import nl.sajansen.obsscenetimer.obs.OBSClient
import nl.sajansen.obsscenetimer.obs.OBSConnectionStatus
import nl.sajansen.obsscenetimer.obs.OBSState
import nl.sajansen.obsscenetimer.resetConfig
import kotlin.test.*

class MainWindowConfigTest {

    @BeforeTest
    fun before() {
        resetConfig()
        Notifications.clear()
        OBSClient.stop(true)
        OBSClient.controllerFactory = { _, _, _ -> null }
        OBSState.connectionStatus = OBSConnectionStatus.UNKNOWN
        Config.mainWindowLocation = ConfigPoint(0, 0)
        Config.mainWindowSize = ConfigDimension(900, 600)
        Config.mainWindowsIsMaximized = false
        Config.mainWindowsIsFullscreen = false
        Config.mainPanelDividerLocation = 370
        Config.windowRestoreLastPosition = true
        AppState.refreshAll()
    }

    @AfterTest
    fun after() {
        OBSClient.stop(true)
        OBSClient.controllerFactory = null
    }

    @Test
    fun testRestoreWindowConfigUsesSavedValuesWithMinimumSize() {
        Config.windowRestoreLastPosition = true
        Config.mainWindowLocation = ConfigPoint(12, 13)
        Config.mainWindowSize = ConfigDimension(20, 30)
        Config.mainWindowsIsMaximized = true
        Config.mainPanelDividerLocation = 410

        val initial = WindowConfigHelper.createInitialWindowConfig()

        assertEquals(WindowPosition.Absolute(12.dp, 13.dp), initial.position)
        assertEquals(DpSize(60.dp, 60.dp), initial.size)
        assertEquals(WindowPlacement.Maximized, initial.placement)
        assertEquals(410, initial.dividerPositionDp)
    }

    @Test
    fun testDoNotRestoreWindowConfigUsesDefaults() {
        Config.windowRestoreLastPosition = false
        Config.mainWindowLocation = ConfigPoint(1112, 1113)
        Config.mainWindowSize = ConfigDimension(11101, 11102)
        Config.mainWindowsIsMaximized = true

        val initial = WindowConfigHelper.createInitialWindowConfig()

        assertEquals(WindowPosition.Aligned(Alignment.Center), initial.position)
        assertEquals(DpSize(900.dp, 600.dp), initial.size)
        assertEquals(WindowPlacement.Floating, initial.placement)
        assertEquals(370, initial.dividerPositionDp)
    }

    @Test
    fun testPersistWindowStateFloatingSavesLocationAndSize() {
        WindowConfigHelper.persistWindowState(
            location = ConfigPoint(51, 52),
            size = ConfigDimension(501, 502),
            placement = WindowPlacement.Floating,
            dividerPositionDp = 320,
        )

        assertEquals(ConfigPoint(51, 52), Config.mainWindowLocation)
        assertEquals(ConfigDimension(501, 502), Config.mainWindowSize)
        assertFalse(Config.mainWindowsIsMaximized)
        assertEquals(320, Config.mainPanelDividerLocation)
    }

    @Test
    fun testPersistWindowStateMaximizedPreservesExistingSize() {
        Config.mainWindowSize = ConfigDimension(800, 500)

        WindowConfigHelper.persistWindowState(
            location = ConfigPoint(8, 9),
            size = ConfigDimension(1920, 1080),
            placement = WindowPlacement.Maximized,
            dividerPositionDp = 390,
        )

        assertEquals(ConfigPoint(8, 9), Config.mainWindowLocation)
        assertEquals(ConfigDimension(800, 500), Config.mainWindowSize)
        assertTrue(Config.mainWindowsIsMaximized)
        assertEquals(390, Config.mainPanelDividerLocation)
    }

    @Test
    fun testRemoteSyncControllerStopClientAndStopServer() {
        Config.remoteSyncClientEnabled = true
        OBSClient.stop(true)
        assertTrue(OBSClient.isForceStopped())

        RemoteSyncController.stopClient()

        assertFalse(Config.remoteSyncClientEnabled)
        assertFalse(AppState.statusState.value.remoteSyncClientEnabled)
        assertFalse(OBSClient.isForceStopped())
        assertTrue(OBSClient.isRunning())
        assertEquals(OBSConnectionStatus.CONNECTING, AppState.statusState.value.obsConnectionStatus)
        assertEquals(0, Notifications.unreadNotifications)

        Notifications.clear()
        Config.remoteSyncServerEnabled = true
        RemoteSyncController.stopServer()

        assertFalse(Config.remoteSyncServerEnabled)
        assertFalse(AppState.statusState.value.remoteSyncServerEnabled)
        assertEquals(1, Notifications.unreadNotifications)
        assertEquals("Remote sync server stopped", Notifications.list[0].message)
    }
}
