package nl.sajansen.obsscenetimer.remotesync.client

import com.google.gson.Gson
import nl.sajansen.obsscenetimer.AppState
import nl.sajansen.obsscenetimer.objects.OBSSceneTimer
import nl.sajansen.obsscenetimer.objects.TScene
import nl.sajansen.obsscenetimer.objects.notifications.NotificationSeverity
import nl.sajansen.obsscenetimer.objects.notifications.Notifications
import nl.sajansen.obsscenetimer.obs.OBSState
import nl.sajansen.obsscenetimer.remotesync.objects.TimerMessage
import nl.sajansen.obsscenetimer.utils.Rollbar
import org.eclipse.jetty.websocket.api.Session
import org.eclipse.jetty.websocket.api.annotations.*
import org.slf4j.LoggerFactory
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@WebSocket
class TimerClientSocket(
    private val onConnectCallback: () -> Unit,
    private val onCloseCallback: (reason: String?) -> Unit
) {

    private val logger = LoggerFactory.getLogger(TimerClientSocket::class.java.name)

    @Volatile
    private var session: Session? = null
    @Volatile
    private var latch = CountDownLatch(1)
    @Volatile
    private var intentionallyDisconnected = false

    @OnWebSocketConnect
    fun onConnect(session: Session) {
        logger.info("Connected to server: ${session.remoteAddress?.hostString}")
        this.session = session
        intentionallyDisconnected = false
        latch.countDown()

        onConnectCallback.invoke()
    }

    @OnWebSocketMessage
    fun onTextMessage(message: String) {
        logger.debug("Received message: $message")

        val timerMessage = try {
            Gson().fromJson(message, TimerMessage::class.java)
        } catch (e: Exception) {
            logger.warn("Failed to convert received message to json: $message. ${e.localizedMessage}")
            Rollbar.warning(e, mapOf("message" to message), "Failed to convert received message to json.")
            e.printStackTrace()
            return
        }

        processTimerMessage(timerMessage)
    }

    @OnWebSocketError
    fun onSocketError(t: Throwable) {
        logger.error("Connection error received. ${t.localizedMessage}")
        t.printStackTrace()
    }

    @OnWebSocketClose
    fun onClose(session: Session, @Suppress("UNUSED_PARAMETER") status: Int, reason: String?) {
        logger.info("Connection closed with: ${session.remoteAddress?.hostString}. Reason: $reason")
        this.session = null
        latch = CountDownLatch(1)
        if (!intentionallyDisconnected) {
            Notifications.add(
                "Connection with timer server lost",
                "Scene Timer",
                severity = NotificationSeverity.WARNING,
            )
        }

        onCloseCallback.invoke(reason)
    }

    fun sendMessage(message: String) {
        logger.info("Sending message: $message")
        val currentSession = session
        if (currentSession == null || !currentSession.isOpen) {
            logger.warn("Cannot send message: not connected")
            return
        }

        try {
            currentSession.remote.sendString(message)
        } catch (e: Exception) {
            logger.error("Failed to send message to timer server. ${e.localizedMessage}")
            Rollbar.error(
                e,
                mapOf("message" to message, "session" to currentSession, "remote" to currentSession.remote),
                "Failed to send message to timer server"
            )
            e.printStackTrace()
        }
    }

    fun awaitConnect(timeout: Long, unit: TimeUnit): Boolean = latch.await(timeout, unit)

    fun disconnect() {
        logger.info("Disconnecting client socket")
        intentionallyDisconnected = true
        val currentSession = session
        session = null
        latch = CountDownLatch(1)
        currentSession?.close()
    }

    private fun processTimerMessage(message: TimerMessage) {
        OBSSceneTimer.timerMessage = message
        OBSState.currentScene = TScene(message.sceneName)
        AppState.switchedScenes()
        AppState.refreshTimer()
    }
}