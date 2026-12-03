package nl.sajansen.obsscenetimer.remotesync.server

import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.objects.OBSSceneTimer
import nl.sajansen.obsscenetimer.objects.TScene
import nl.sajansen.obsscenetimer.obs.OBSState
import nl.sajansen.obsscenetimer.resetConfig
import org.eclipse.jetty.websocket.api.Session
import org.eclipse.jetty.websocket.api.annotations.OnWebSocketMessage
import org.eclipse.jetty.websocket.api.annotations.WebSocket
import org.eclipse.jetty.websocket.client.ClientUpgradeRequest
import org.eclipse.jetty.websocket.client.WebSocketClient
import org.junit.After
import org.junit.Before
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue


class TimerServerTest {

    @WebSocket
    class TestClientSocket {
        val messageLatch = CountDownLatch(1)
        var receivedMessage: String? = null

        @OnWebSocketMessage
        fun onMessage(@Suppress("UNUSED_PARAMETER") session: Session, message: String) {
            receivedMessage = message
            messageLatch.countDown()
        }
    }

    @Before
    fun before() {
        resetConfig()
        ServerStatus.clients.clear()
    }

    @After
    fun after() {
        if (TimerServer.isStarted) {
            TimerServer.stopServer()
        }
        ServerStatus.clients.clear()
        resetConfig()
    }

    @Test
    fun testGetCurrentTimerMessage() {
        OBSState.currentScene = TScene("scenename")
        OBSSceneTimer.resetValue()
        OBSSceneTimer.increase()    // Set value to 1
        OBSSceneTimer.setMaxTimerValue(100)

        val message = TimerServer.getCurrentTimerMessage()

        assertEquals("scenename", message.sceneName)
        assertTrue(message.isTimed)
        assertEquals(1, message.elapsedTimeRaw)
        assertEquals(99, message.remainingTimeRaw)
        assertEquals("0:01:39", message.remainingTime)
        assertEquals(100, message.maximumTime)
    }

    @Test
    fun testServesOverlayHtmlAndFaviconOverHttp() {
        Config.remoteSyncServerEnabled = true
        Config.remoteSyncServerPort = 0
        TimerServer.startServer()

        val port = TimerServer.boundPort()
        assertTrue(port > 0)

        val httpClient = HttpClient.newHttpClient()

        val rootResponse = httpClient.send(
            HttpRequest.newBuilder(URI("http://localhost:$port/")).GET().build(),
            HttpResponse.BodyHandlers.ofString(),
        )
        assertEquals(200, rootResponse.statusCode())
        assertTrue(rootResponse.headers().firstValue("Content-Type").orElse("").contains("text/html"))
        assertTrue(rootResponse.body().contains("id=\"scene-name\""))
        assertTrue(rootResponse.body().contains("id=\"progress-bar-fill\""))
        assertTrue(rootResponse.body().contains("transparent"))

        val filePathResponse = httpClient.send(
            HttpRequest.newBuilder(URI("http://localhost:$port/obs-scene-timer-client-v0.2.html")).GET().build(),
            HttpResponse.BodyHandlers.ofString(),
        )
        assertEquals(200, filePathResponse.statusCode())

        val faviconResponse = httpClient.send(
            HttpRequest.newBuilder(URI("http://localhost:$port/favicon.ico")).GET().build(),
            HttpResponse.BodyHandlers.ofByteArray(),
        )
        assertEquals(200, faviconResponse.statusCode())
        assertTrue(faviconResponse.body().isNotEmpty())

        val missingResponse = httpClient.send(
            HttpRequest.newBuilder(URI("http://localhost:$port/nonexistent")).GET().build(),
            HttpResponse.BodyHandlers.discarding(),
        )
        assertEquals(404, missingResponse.statusCode())
    }

    @Test
    fun testWebsocketReceivesInitialTimerMessageOnConnect() {
        OBSState.currentScene = TScene("Overlay Scene")
        OBSSceneTimer.resetValue()
        OBSSceneTimer.setMaxTimerValue(60)
        Config.remoteSyncServerEnabled = true
        Config.remoteSyncServerPort = 0
        TimerServer.startServer()

        val port = TimerServer.boundPort()
        val wsClient = WebSocketClient()
        val socket = TestClientSocket()

        try {
            wsClient.start()
            val session = wsClient.connect(socket, URI("ws://localhost:$port/"), ClientUpgradeRequest()).get(5, TimeUnit.SECONDS)
            assertTrue(socket.messageLatch.await(5, TimeUnit.SECONDS))
            val message = socket.receivedMessage
            assertNotNull(message)
            assertTrue(message.contains("\"sceneName\":\"Overlay Scene\""))
            assertTrue(message.contains("\"maximumTime\":60"))
            session.close()
        } finally {
            wsClient.stop()
        }
    }

    @Test
    fun testRestartServerAppliesUpdatedPort() {
        val firstPort = java.net.ServerSocket(0).use { it.localPort }
        val secondPort = java.net.ServerSocket(0).use { it.localPort }

        Config.remoteSyncServerEnabled = true
        Config.remoteSyncServerPort = firstPort
        TimerServer.startServer()
        assertEquals(firstPort, TimerServer.boundPort())

        Config.remoteSyncServerPort = secondPort
        TimerServer.startServer()
        assertEquals(secondPort, TimerServer.boundPort())

        val httpClient = HttpClient.newHttpClient()
        val response = httpClient.send(
            HttpRequest.newBuilder(URI("http://localhost:$secondPort/")).GET().build(),
            HttpResponse.BodyHandlers.discarding(),
        )
        assertEquals(200, response.statusCode())

        TimerServer.stopServer()
        assertEquals(secondPort, TimerServer.boundPort())
    }
}