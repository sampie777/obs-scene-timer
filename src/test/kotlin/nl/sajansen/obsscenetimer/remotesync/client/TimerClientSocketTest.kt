package nl.sajansen.obsscenetimer.remotesync.client

import nl.sajansen.obsscenetimer.objects.OBSSceneTimer
import nl.sajansen.obsscenetimer.objects.TScene
import nl.sajansen.obsscenetimer.objects.notifications.Notifications
import nl.sajansen.obsscenetimer.obs.OBSState
import org.eclipse.jetty.websocket.api.Session
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.net.InetSocketAddress
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue


class TimerClientSocketTest {

    @Test
    fun testMessageProcessing() {
        OBSSceneTimer.timerMessage = null
        OBSState.currentScene = TScene("current scene")

        val message =
            "{\"sceneName\":\"scenename\",\"elapsedTime\":\"00:00:10\",\"elapsedTimeRaw\":10,\"timerState\":\"NEUTRAL\",\"isTimed\":true,\"remainingTime\":\"00:00:20\",\"remainingTimeRaw\":20,\"maximumTime\":30,\"timestamp\":\"2020-06-04T16:49:58.670Z\",\"messageType\":\"TimerMessage\"}"
        val socket = TimerClientSocket({}, {})

        socket.onTextMessage(message)

        assertEquals("scenename", OBSSceneTimer.timerMessage?.sceneName)
        assertEquals(10, OBSSceneTimer.timerMessage?.elapsedTimeRaw)
        assertEquals("scenename", OBSState.currentScene.name)
    }

    @Test
    fun testLatchResetsOnCloseAndDisconnect() {
        Notifications.clear()
        val session = mock(Session::class.java)
        `when`(session.remoteAddress).thenReturn(InetSocketAddress("127.0.0.1", 4050))

        val socket = TimerClientSocket({}, {})
        assertFalse(socket.awaitConnect(10, TimeUnit.MILLISECONDS))

        socket.onConnect(session)
        assertTrue(socket.awaitConnect(10, TimeUnit.MILLISECONDS))

        socket.onClose(session, 1000, "closed")
        assertFalse(socket.awaitConnect(10, TimeUnit.MILLISECONDS))
        assertEquals(1, Notifications.unreadNotifications)

        Notifications.clear()
        socket.onConnect(session)
        assertTrue(socket.awaitConnect(10, TimeUnit.MILLISECONDS))

        socket.disconnect()
        assertFalse(socket.awaitConnect(10, TimeUnit.MILLISECONDS))
        socket.onClose(session, 1000, "manual")
        assertEquals(0, Notifications.unreadNotifications)
    }

}