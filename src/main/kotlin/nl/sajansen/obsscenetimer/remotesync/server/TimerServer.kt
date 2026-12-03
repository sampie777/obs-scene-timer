package nl.sajansen.obsscenetimer.remotesync.server


import getTimeAsClock
import nl.sajansen.obsscenetimer.AppState
import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.objects.OBSSceneTimer
import nl.sajansen.obsscenetimer.objects.notifications.NotificationSeverity
import nl.sajansen.obsscenetimer.objects.notifications.Notifications
import nl.sajansen.obsscenetimer.obs.OBSState
import nl.sajansen.obsscenetimer.remotesync.objects.TimerMessage
import nl.sajansen.obsscenetimer.utils.Rollbar
import org.eclipse.jetty.server.Server
import org.eclipse.jetty.server.ServerConnector
import org.eclipse.jetty.servlet.ServletContextHandler
import org.eclipse.jetty.servlet.ServletHolder
import org.eclipse.jetty.websocket.api.Session
import org.slf4j.LoggerFactory
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

object TimerServer : Server() {
    private val logger = LoggerFactory.getLogger(TimerServer::class.java.name)

    private val port get() = Config.remoteSyncServerPort
    private var connector: ServerConnector? = null
    private var isSetup = false
    private val messageExecutor: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "TimerServer-Messages").apply {
            isDaemon = true
        }
    }

    private fun setup() {
        logger.info("Setting up timer server")

        val serverConnector = ServerConnector(this)
        serverConnector.port = port
        connector = serverConnector
        addConnector(serverConnector)

        val context = ServletContextHandler(ServletContextHandler.SESSIONS)
        context.contextPath = "/"
        handler = context

        val servletHolder = ServletHolder("ws-events", EventServlet::class.java)
        context.addServlet(servletHolder, "/")
        isSetup = true
    }

    internal fun boundPort(): Int = connector?.localPort?.takeIf { it > 0 } ?: port

    /**
     * startServer() will start a Jetty server, which by default starts in its own thread
     */
    fun startServer() {
        if (!isSetup) {
            try {
                setup()
            } catch (t: Throwable) {
                logger.error("Failed to initialize timer server. ${t.localizedMessage}", t)
                Rollbar.error(t, mapOf("port" to port), "Failed to initialize timer server")
                t.printStackTrace()
                Notifications.add(
                    "Failed to initialize server: ${t.localizedMessage}",
                    "Remote Sync",
                    severity = NotificationSeverity.ERROR,
                )
                AppState.refreshRemoteSync()
                return
            }
        } else {
            if (isStarted || isRunning) {
                if (connector?.port == port && (port != 0 || boundPort() > 0)) {
                    logger.info("Timer server already running on port ${boundPort()}")
                    return
                }
                logger.info("Restarting timer server for updated port $port")
                try {
                    stop()
                } catch (e: Exception) {
                    logger.warn("Failed to stop timer server before port update. ${e.localizedMessage}")
                }
            } else if (isFailed) {
                try {
                    stop()
                } catch (_: Exception) {
                }
            }
            connector?.port = port
        }

        logger.info("Starting timer server")
        try {
            start()
        } catch (t: Throwable) {
            logger.error("Failed to start timer server. ${t.localizedMessage}", t)
            Rollbar.error(t, mapOf("port" to port), "Failed to start timer server")
            t.printStackTrace()
            Notifications.add(
                "Could not start server: ${t.localizedMessage}",
                "Remote Sync",
                severity = NotificationSeverity.ERROR,
            )
            AppState.refreshRemoteSync()
            return
        }

        logger.info("Timer server started")
        AppState.refreshRemoteSync()
    }

    fun stopServer() {
        logger.info("Stopping timer server")

        try {
            stop()
        } catch (e: Exception) {
            e.printStackTrace()
            Notifications.add(
                "Could not stop server: ${e.localizedMessage}",
                "Remote Sync",
                severity = NotificationSeverity.ERROR,
            )
        } finally {
            ServerStatus.clients.clear()
        }

        logger.info("Timer server stopped")
        Notifications.add(
            "Remote sync server stopped",
            "Remote Sync",
            severity = NotificationSeverity.INFO,
        )
        AppState.refreshRemoteSync()
    }

    fun onSceneSwitched() {
        if (Config.remoteSyncClientEnabled || !Config.remoteSyncServerEnabled) {
            return
        }

        messageExecutor.execute { updateClientsWithTimerMessage() }
    }

    fun onTimerRefreshed() {
        if (Config.remoteSyncClientEnabled || !Config.remoteSyncServerEnabled) {
            return
        }

        messageExecutor.execute { updateClientsWithTimerMessage() }
    }

    fun sendCurrentStateToClient(session: Session) {
        if (Config.remoteSyncClientEnabled || (!Config.remoteSyncServerEnabled && !isStarted && !isStarting)) {
            return
        }

        messageExecutor.execute { sendMessageToClient(session, getCurrentTimerMessage().json()) }
    }

    private fun updateClientsWithTimerMessage() {
        val timerMessageJson = getCurrentTimerMessage().json()
        ServerStatus.clients.values.forEach {
            sendMessageToClient(it, timerMessageJson)
        }
    }

    private fun sendMessageToClient(it: Session, message: String, retries: Int = 2) {
        if (!it.isOpen) {
            return
        }

        try {
            it.remote.sendString(message)
        } catch (e: IllegalStateException) {
            logger.error("Failed to send timer message to client. ${e.localizedMessage}")

            if (retries > 0 && e.message != null && e.message!!.startsWith("Blocking message pending")) {
                messageExecutor.schedule({
                    logger.info("Retrying sending of message")
                    sendMessageToClient(it, message, retries - 1)
                }, 100, TimeUnit.MILLISECONDS)
                return
            }

            Rollbar.error(
                e, mapOf(
                    "message" to message,
                    "clientsCount" to ServerStatus.clients.size,
                    "client" to it,
                    "remote" to it.remote,
                    "retries" to retries,
                ),
                "Failed to send timer message to client. ${e.localizedMessage}"
            )
            e.printStackTrace()
        } catch (t: Throwable) {
            logger.error("Failed to send timer message to client. ${t.localizedMessage}")
            Rollbar.error(
                t, mapOf(
                    "message" to message,
                    "clientsCount" to ServerStatus.clients.size,
                    "client" to it,
                    "remote" to it.remote,
                    "retries" to retries,
                ),
                "Failed to send timer message to client. ${t.localizedMessage}"
            )
            t.printStackTrace()
        }
    }

    fun getCurrentTimerMessage(): TimerMessage {
        return TimerMessage(
            sceneName = OBSState.currentScene.name,
            elapsedTime = OBSSceneTimer.getTimerAsClock(),
            elapsedTimeRaw = OBSSceneTimer.getValue(),
            timerState = OBSSceneTimer.getTimerState(),
            isTimed = (OBSSceneTimer.getMaxTimerValue() > 0),
            remainingTime = getTimeAsClock(OBSSceneTimer.getMaxTimerValue() - OBSSceneTimer.getValue()),
            remainingTimeRaw = OBSSceneTimer.getMaxTimerValue() - OBSSceneTimer.getValue(),
            maximumTime = OBSSceneTimer.getMaxTimerValue()
        )
    }
}