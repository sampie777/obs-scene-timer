package nl.sajansen.obsscenetimer.gui

import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import nl.sajansen.obsscenetimer.AppState
import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.objects.notifications.Notifications
import nl.sajansen.obsscenetimer.resetConfig
import java.awt.Dimension
import java.awt.Point
import kotlin.test.*

class MainWindowConfigTest {

    @BeforeTest
    fun before() {
        resetConfig()
        Notifications.clear()
        Config.mainWindowLocation = Point(0, 0)
        Config.mainWindowSize = Dimension(900, 600)
        Config.mainWindowsIsMaximized = false
        Config.mainWindowsIsFullscreen = false
        Config.mainPanelDividerLocation = 370
        Config.windowRestoreLastPosition = true
        AppState.refreshAll()
    }

    @Test
    fun testRestoreWindowConfigUsesSavedValuesWithMinimumSize() {
        Config.windowRestoreLastPosition = true
        Config.mainWindowLocation = Point(12, 13)
        Config.mainWindowSize = Dimension(20, 30)
        Config.mainWindowsIsMaximized = true
        Config.mainPanelDividerLocation = 410

        val initial = WindowConfigHelper.createInitialWindowConfig()

        assertEquals(WindowPosition.Absolute(12.dp, 13.dp), initial.position)
        assertEquals(DpSize(60.dp, 60.dp), initial.size)
        assertEquals(WindowPlacement.Maximized, initial.placement)
        assertEquals(410, initial.dividerPositionPx)
    }

    @Test
    fun testDoNotRestoreWindowConfigUsesDefaults() {
        Config.windowRestoreLastPosition = false
        Config.mainWindowLocation = Point(1112, 1113)
        Config.mainWindowSize = Dimension(11101, 11102)
        Config.mainWindowsIsMaximized = true

        val initial = WindowConfigHelper.createInitialWindowConfig()

        assertEquals(WindowPosition.Aligned(Alignment.Center), initial.position)
        assertEquals(DpSize(900.dp, 600.dp), initial.size)
        assertEquals(WindowPlacement.Floating, initial.placement)
        assertEquals(370, initial.dividerPositionPx)
    }

    @Test
    fun testPersistWindowStateFloatingSavesLocationAndSize() {
        WindowConfigHelper.persistWindowState(
            location = Point(51, 52),
            size = Dimension(501, 502),
            placement = WindowPlacement.Floating,
            dividerPositionPx = 320,
        )

        assertEquals(Point(51, 52), Config.mainWindowLocation)
        assertEquals(Dimension(501, 502), Config.mainWindowSize)
        assertFalse(Config.mainWindowsIsMaximized)
        assertEquals(320, Config.mainPanelDividerLocation)
    }

    @Test
    fun testPersistWindowStateMaximizedPreservesExistingSize() {
        Config.mainWindowSize = Dimension(800, 500)

        WindowConfigHelper.persistWindowState(
            location = Point(8, 9),
            size = Dimension(1920, 1080),
            placement = WindowPlacement.Maximized,
            dividerPositionPx = 390,
        )

        assertEquals(Point(8, 9), Config.mainWindowLocation)
        assertEquals(Dimension(800, 500), Config.mainWindowSize)
        assertTrue(Config.mainWindowsIsMaximized)
        assertEquals(390, Config.mainPanelDividerLocation)
    }

    @Test
    fun testRemoteSyncControllerStopClientAndStopServer() {
        Config.remoteSyncClientEnabled = true
        RemoteSyncController.stopClient()

        assertFalse(Config.remoteSyncClientEnabled)
        assertFalse(AppState.statusState.value.remoteSyncClientEnabled)
        assertEquals(1, Notifications.unreadNotifications)
        assertEquals("Please restart the application to (re)connect to OBS", Notifications.list[0].message)

        Notifications.clear()
        Config.remoteSyncServerEnabled = true
        RemoteSyncController.stopServer()

        assertFalse(Config.remoteSyncServerEnabled)
        assertFalse(AppState.statusState.value.remoteSyncServerEnabled)
        assertEquals(1, Notifications.unreadNotifications)
        assertEquals("Remote sync server stopped", Notifications.list[0].message)
    }
}
