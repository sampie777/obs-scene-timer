package nl.sajansen.obsscenetimer.remotesync.client

import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.objects.OBSSceneTimer
import nl.sajansen.obsscenetimer.objects.TimerState
import nl.sajansen.obsscenetimer.objects.notifications.Notifications
import nl.sajansen.obsscenetimer.remotesync.objects.ConnectionState
import nl.sajansen.obsscenetimer.remotesync.objects.TimerMessage
import nl.sajansen.obsscenetimer.resetConfig
import org.eclipse.jetty.server.Server
import org.eclipse.jetty.server.ServerConnector
import org.eclipse.jetty.servlet.ServletContextHandler
import org.eclipse.jetty.servlet.ServletHolder
import org.eclipse.jetty.websocket.api.Session
import org.eclipse.jetty.websocket.api.WebSocketAdapter
import org.eclipse.jetty.websocket.servlet.WebSocketServlet
import org.eclipse.jetty.websocket.servlet.WebSocketServletFactory
import org.junit.After
import org.junit.Before
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TimerClientTest {

    private var testServer: Server? = null

    @Before
    fun before() {
        resetConfig()
        Notifications.clear()
        TimerClient.connectTimeoutMillis = TimerClient.DEFAULT_CONNECT_TIMEOUT_MS
        TimerClient.disconnect()
        OBSSceneTimer.timerMessage = null
    }

    @After
    fun after() {
        TimerClient.disconnect()
        TimerClient.connectTimeoutMillis = TimerClient.DEFAULT_CONNECT_TIMEOUT_MS
        testServer?.stop()
        testServer = null
        OBSSceneTimer.timerMessage = null
        resetConfig()
    }

    @Test
    fun testConnectIsNonBlockingAndTransitionsOnTimeout() {
        ServerSocket(0).use { silentSocket ->
            Config.remoteSyncClientEnabled = true
            Config.remoteSyncClientReconnectionTimeout = 60_000L
            TimerClient.connectTimeoutMillis = 200L

            val startNs = System.nanoTime()
            TimerClient.connect("ws://localhost:${silentSocket.localPort}")
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L

            assertTrue(elapsedMs < 150L, "connect() blocked caller for ${elapsedMs}ms")
            assertEquals(ConnectionState.CONNECTING, TimerClient.getConnectionState())

            waitUntil(timeoutMs = 3000L) {
                TimerClient.getConnectionState() == ConnectionState.CONNECTION_FAILED
            }
            assertEquals(ConnectionState.CONNECTION_FAILED, TimerClient.getConnectionState())

            TimerClient.disconnect()
            assertEquals(ConnectionState.NOT_CONNECTED, TimerClient.getConnectionState())
        }
    }

    @Test
    fun testClientConnectsDisconnectsAndReconnectsWithFreshSocket() {
        var currentScene = "Scene One"
        val connectCount = AtomicInteger(0)
        val port = startTestServer(
            sceneNameProvider = { currentScene },
            connectCount = connectCount,
        )
        val url = "ws://localhost:$port"

        Config.remoteSyncClientEnabled = true
        TimerClient.connect(url)

        waitUntil(timeoutMs = 5000L) {
            TimerClient.getConnectionState() == ConnectionState.CONNECTED &&
                OBSSceneTimer.timerMessage?.sceneName == "Scene One"
        }
        assertEquals(ConnectionState.CONNECTED, TimerClient.getConnectionState())
        assertEquals("Scene One", OBSSceneTimer.timerMessage?.sceneName)
        assertEquals(1, connectCount.get())

        Config.remoteSyncClientEnabled = false
        TimerClient.disconnect()
        assertEquals(ConnectionState.NOT_CONNECTED, TimerClient.getConnectionState())

        currentScene = "Scene Two"
        OBSSceneTimer.timerMessage = null
        Config.remoteSyncClientEnabled = true
        TimerClient.connect(url)

        waitUntil(timeoutMs = 5000L) {
            TimerClient.getConnectionState() == ConnectionState.CONNECTED &&
                OBSSceneTimer.timerMessage?.sceneName == "Scene Two"
        }
        assertEquals(ConnectionState.CONNECTED, TimerClient.getConnectionState())
        assertEquals("Scene Two", OBSSceneTimer.timerMessage?.sceneName)
        assertEquals(2, connectCount.get())
    }

    private fun startTestServer(
        sceneNameProvider: () -> String,
        connectCount: AtomicInteger,
    ): Int {
        val server = Server()
        val connector = ServerConnector(server).apply { port = 0 }
        server.addConnector(connector)

        val context = ServletContextHandler(ServletContextHandler.SESSIONS).apply {
            contextPath = "/"
        }
        val servlet = object : WebSocketServlet() {
            override fun configure(factory: WebSocketServletFactory) {
                factory.creator = org.eclipse.jetty.websocket.servlet.WebSocketCreator { _, _ ->
                    object : WebSocketAdapter() {
                        override fun onWebSocketConnect(session: Session) {
                            super.onWebSocketConnect(session)
                            connectCount.incrementAndGet()
                            val msg = TimerMessage(
                                sceneName = sceneNameProvider(),
                                elapsedTime = "0:00:00",
                                elapsedTimeRaw = 0L,
                                timerState = TimerState.NEUTRAL,
                            ).json()
                            session.remote.sendString(msg)
                        }
                    }
                }
            }
        }
        context.addServlet(ServletHolder("test-ws", servlet), "/")
        server.handler = context
        server.start()
        testServer = server
        return connector.localPort
    }

    private fun waitUntil(timeoutMs: Long, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition()) {
                return
            }
            Thread.sleep(20)
        }
        assertTrue(condition(), "Condition was not met within ${timeoutMs}ms")
    }
}
