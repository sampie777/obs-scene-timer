package nl.sajansen.obsscenetimer.obs

import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.objects.OBSSceneTimer
import nl.sajansen.obsscenetimer.objects.TScene
import nl.sajansen.obsscenetimer.objects.notifications.Notifications
import nl.sajansen.obsscenetimer.resetConfig
import kotlin.test.*

class OBSClientTest {

    @BeforeTest
    fun before() {
        resetConfig()
        Config.obsPassword = ""
        OBSClient.stop(true)
        OBSClient.controllerFactory = null
        OBSSceneTimer.stop()
        OBSSceneTimer.resetValue()
        OBSState.currentScene = TScene("")
        OBSState.scenes.clear()
        OBSState.connectionStatus = OBSConnectionStatus.UNKNOWN
        Notifications.clear()
    }

    @AfterTest
    fun after() {
        OBSClient.stop(true)
        OBSClient.controllerFactory = null
        Config.obsPassword = ""
    }

    @Test
    fun testNotRunningIfRemoteSyncClientEnabled() {
        Config.remoteSyncClientEnabled = true

        OBSClient.start()

        assertFalse(OBSClient.isRunning())
    }

    @Test
    fun testRestartClearsForceStoppedAndConnectsWithUpdatedConfig() {
        val createdConnections = mutableListOf<Triple<String, Int, String?>>()
        OBSClient.controllerFactory = { host, port, password ->
            createdConnections.add(Triple(host, port, password))
            null
        }

        OBSClient.stop(true)
        assertTrue(OBSClient.isForceStopped())

        Config.obsHost = "192.168.1.99"
        Config.obsPort = 4466
        Config.obsPassword = "secret"
        OBSClient.restart()

        assertFalse(OBSClient.isForceStopped())
        assertTrue(OBSClient.isRunning())
        assertEquals(OBSConnectionStatus.CONNECTING, OBSState.connectionStatus)
        assertEquals(listOf(Triple("192.168.1.99", 4466, "secret")), createdConnections)
    }

    @Test
    fun testRestartDoesNotStartWhenRemoteSyncClientEnabled() {
        var factoryCalls = 0
        OBSClient.controllerFactory = { _, _, _ ->
            factoryCalls++
            null
        }
        Config.remoteSyncClientEnabled = true
        OBSClient.stop(true)

        OBSClient.restart()

        assertFalse(OBSClient.isForceStopped())
        assertFalse(OBSClient.isRunning())
        assertEquals(0, factoryCalls)
    }
}