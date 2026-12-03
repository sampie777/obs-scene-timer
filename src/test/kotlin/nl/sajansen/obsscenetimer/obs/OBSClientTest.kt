package nl.sajansen.obsscenetimer.obs

import io.obswebsocket.community.client.WebSocketCloseCode
import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.objects.OBSSceneTimer
import nl.sajansen.obsscenetimer.objects.TScene
import nl.sajansen.obsscenetimer.objects.notifications.Notifications
import nl.sajansen.obsscenetimer.resetConfig
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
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
        assertEquals(listOf(Triple<String, Int, String?>("192.168.1.99", 4466, "secret")), createdConnections)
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

    @Test
    fun testDisconnectAfterActiveConnectionReconnectsImmediately() {
        val previousTimeout = Config.obsReconnectionTimeout
        Config.obsReconnectionTimeout = 10_000L
        try {
            val reconnectLatch = CountDownLatch(2)
            val factoryCalls = AtomicInteger(0)
            OBSClient.controllerFactory = { _, _, _ ->
                factoryCalls.incrementAndGet()
                reconnectLatch.countDown()
                null
            }

            OBSClient.restart()
            val generation = OBSClient.currentConnectionGeneration()
            OBSClient.onConnected(generation)
            OBSClient.onDisconnected(generation)

            assertTrue(reconnectLatch.await(1, TimeUnit.SECONDS))
            assertEquals(2, factoryCalls.get())
            assertEquals(OBSConnectionStatus.RECONNECTING, OBSState.connectionStatus)
        } finally {
            Config.obsReconnectionTimeout = previousTimeout
        }
    }

    @Test
    fun testConnectionFailedSchedulesImmediateReconnectAfterActiveConnection() {
        val previousTimeout = Config.obsReconnectionTimeout
        Config.obsReconnectionTimeout = 10_000L
        try {
            val reconnectLatch = CountDownLatch(2)
            OBSClient.controllerFactory = { _, _, _ ->
                reconnectLatch.countDown()
                null
            }

            OBSClient.restart()
            val generation = OBSClient.currentConnectionGeneration()
            OBSClient.onConnected(generation)
            OBSClient.onConnectionFailed(WebSocketCloseCode.UnknownCode, generation)

            assertTrue(reconnectLatch.await(1, TimeUnit.SECONDS))
            assertEquals(OBSConnectionStatus.RECONNECTING, OBSState.connectionStatus)
        } finally {
            Config.obsReconnectionTimeout = previousTimeout
        }
    }

    @Test
    fun testStaleGenerationDisconnectDoesNotTriggerReconnect() {
        val previousTimeout = Config.obsReconnectionTimeout
        Config.obsReconnectionTimeout = 10_000L
        try {
            val factoryCalls = AtomicInteger(0)
            OBSClient.controllerFactory = { _, _, _ ->
                factoryCalls.incrementAndGet()
                null
            }

            OBSClient.restart()
            val staleGeneration = OBSClient.currentConnectionGeneration()
            OBSClient.onConnected(staleGeneration)

            OBSClient.restart()
            val currentGeneration = OBSClient.currentConnectionGeneration()
            OBSClient.onConnected(currentGeneration)

            OBSClient.onDisconnected(staleGeneration)
            Thread.sleep(50)

            assertEquals(2, factoryCalls.get())
            assertEquals(OBSConnectionStatus.CONNECTED, OBSState.connectionStatus)
        } finally {
            Config.obsReconnectionTimeout = previousTimeout
        }
    }
}