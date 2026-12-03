package nl.sajansen.obsscenetimer.remotesync.client

import nl.sajansen.obsscenetimer.AppState
import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.objects.notifications.NotificationSeverity
import nl.sajansen.obsscenetimer.objects.notifications.Notifications
import nl.sajansen.obsscenetimer.remotesync.objects.ConnectionState
import org.eclipse.jetty.websocket.api.Session
import org.eclipse.jetty.websocket.client.ClientUpgradeRequest
import org.eclipse.jetty.websocket.client.WebSocketClient
import org.slf4j.LoggerFactory
import java.net.URI
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

object TimerClient {
    private val logger = LoggerFactory.getLogger(TimerClient::class.java.name)

    internal const val DEFAULT_CONNECT_TIMEOUT_MS = 5000L
    internal var connectTimeoutMillis = DEFAULT_CONNECT_TIMEOUT_MS

    private var websocketClient = WebSocketClient()
    private val connectExecutor: ExecutorService = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "TimerClient-Connect").apply {
            isDaemon = true
        }
    }
    private val retryExecutor: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "TimerClient-Retry").apply {
            isDaemon = true
        }
    }

    private val lock = Any()
    private val clientLifecycleLock = Any()
    private var connectionGeneration = 0L
    private var activeSocket: TimerClientSocket? = null
    private var session: Session? = null
    private var pendingConnection: Future<Session>? = null
    private var retryTask: ScheduledFuture<*>? = null
    private var lastUrl: String? = null

    @Volatile
    private var reconnecting: Boolean = false

    @Volatile
    private var connectionState: ConnectionState = ConnectionState.NOT_CONNECTED
    fun getConnectionState() = connectionState

    fun connect(url: String) {
        logger.info("Starting remote server connection")
        if (!Config.remoteSyncClientEnabled) {
            disconnect()
            return
        }

        val generation: Long
        val previousFuture: Future<Session>?
        val previousSocket: TimerClientSocket?
        val previousSession: Session?
        val targetState: ConnectionState
        synchronized(lock) {
            retryTask?.cancel(false)
            retryTask = null
            generation = ++connectionGeneration
            lastUrl = url
            previousFuture = pendingConnection
            pendingConnection = null
            previousSocket = activeSocket
            activeSocket = null
            previousSession = session
            session = null
            targetState = if (!reconnecting) ConnectionState.CONNECTING else ConnectionState.RECONNECTING
        }

        previousFuture?.cancel(true)
        previousSocket?.disconnect()
        previousSession?.close()
        updateConnectionState(targetState)

        connectExecutor.execute {
            connectAsync(url, generation)
        }
    }

    private fun connectAsync(url: String, generation: Long) {
        if (!isCurrentGeneration(generation) || !Config.remoteSyncClientEnabled) {
            return
        }

        lateinit var socket: TimerClientSocket
        socket = TimerClientSocket(
            onConnectCallback = { onConnect(generation, socket) },
            onCloseCallback = { onClose(generation, socket) },
        )

        var future: Future<Session>? = null
        try {
            synchronized(lock) {
                if (generation != connectionGeneration || !Config.remoteSyncClientEnabled) {
                    return
                }
                activeSocket = socket
            }

            val startedFuture = synchronized(clientLifecycleLock) {
                if (!isCurrentGeneration(generation) || !Config.remoteSyncClientEnabled) {
                    return
                }
                ensureWebSocketClientStarted()
                websocketClient.connect(socket, URI(url), ClientUpgradeRequest())
            }
            future = startedFuture

            synchronized(lock) {
                if (generation != connectionGeneration || !Config.remoteSyncClientEnabled) {
                    startedFuture.cancel(true)
                    return
                }
                pendingConnection = startedFuture
            }

            val connectedSession = startedFuture.get(connectTimeoutMillis, TimeUnit.MILLISECONDS)
            synchronized(lock) {
                if (generation != connectionGeneration || !Config.remoteSyncClientEnabled) {
                    connectedSession.close()
                    return
                }
                session = connectedSession
                pendingConnection = null
                reconnecting = false
            }
            logger.info("Connection started")
        } catch (e: Exception) {
            if (e is TimeoutException) {
                future?.cancel(true)
            }
            synchronized(lock) {
                if (pendingConnection === future) {
                    pendingConnection = null
                }
                if (generation != connectionGeneration || !Config.remoteSyncClientEnabled) {
                    return
                }
                if (activeSocket === socket) {
                    activeSocket = null
                }
                session = null
            }

            logger.error("Failed to start connection. ${e.localizedMessage}")
            e.printStackTrace()
            processFailedConnection(
                "Could not connect to remote server ($url): ${e.localizedMessage}",
                url = url,
                reconnect = true
            )
        }
    }

    private fun ensureWebSocketClientStarted() {
        if (websocketClient.isFailed) {
            websocketClient = WebSocketClient()
        }
        if (!websocketClient.isStarted && !websocketClient.isStarting) {
            websocketClient.connectTimeout = connectTimeoutMillis
            websocketClient.start()
        }
    }

    private fun isCurrentGeneration(generation: Long): Boolean = synchronized(lock) {
        generation == connectionGeneration
    }

    fun disconnect() {
        logger.info("Disconnecting form remote server")
        val futureToCancel: Future<Session>?
        val socketToClose: TimerClientSocket?
        val sessionToClose: Session?
        synchronized(lock) {
            connectionGeneration++
            retryTask?.cancel(false)
            retryTask = null
            reconnecting = false
            futureToCancel = pendingConnection
            pendingConnection = null
            socketToClose = activeSocket
            activeSocket = null
            sessionToClose = session
            session = null
        }

        try {
            futureToCancel?.cancel(true)
            socketToClose?.disconnect()
            sessionToClose?.close()
        } catch (e: Exception) {
            logger.warn("Failed to close connection session")
            e.printStackTrace()
        }

        try {
            synchronized(clientLifecycleLock) {
                if (websocketClient.isStarted || websocketClient.isStarting) {
                    websocketClient.stop()
                }
            }
        } catch (e: Exception) {
            logger.warn("Failed to close client")
            e.printStackTrace()
        }

        logger.info("Disconnected from remote server")
        updateConnectionState(ConnectionState.NOT_CONNECTED)
    }

    private fun processFailedConnection(message: String, url: String? = lastUrl, reconnect: Boolean = true) {
        updateConnectionState(ConnectionState.CONNECTION_FAILED)

        if (!reconnecting) {
            Notifications.add(
                message,
                "Scene Timer",
                severity = NotificationSeverity.ERROR,
            )
        }

        if (reconnect) {
            startReconnectingTimeout(url)
        }
    }

    private fun startReconnectingTimeout(url: String? = lastUrl) {
        if (!Config.remoteSyncClientEnabled) {
            reconnecting = false
            return
        }

        val targetUrl = url ?: "ws://${Config.remoteSyncServerHost}:${Config.remoteSyncServerPort}"
        val delayMs = Config.remoteSyncClientReconnectionTimeout.coerceAtLeast(0L)

        synchronized(lock) {
            if (!Config.remoteSyncClientEnabled) {
                reconnecting = false
                return
            }
            retryTask?.cancel(false)
            val generation = connectionGeneration
            retryTask = retryExecutor.schedule({
                synchronized(lock) {
                    if (generation != connectionGeneration || !Config.remoteSyncClientEnabled) {
                        return@schedule
                    }
                    retryTask = null
                    reconnecting = true
                }
                connect(targetUrl)
            }, delayMs, TimeUnit.MILLISECONDS)
        }
    }

    private fun updateConnectionState(state: ConnectionState) {
        connectionState = state
        AppState.refreshRemoteSync()
    }

    private fun onConnect(generation: Long, socket: TimerClientSocket) {
        synchronized(lock) {
            if (generation != connectionGeneration || activeSocket !== socket || !Config.remoteSyncClientEnabled) {
                return
            }
            reconnecting = false
        }
        updateConnectionState(ConnectionState.CONNECTED)
    }

    private fun onClose(generation: Long, socket: TimerClientSocket) {
        val reconnectUrl: String?
        synchronized(lock) {
            if (generation != connectionGeneration || activeSocket !== socket) {
                return
            }
            activeSocket = null
            session = null
            reconnectUrl = lastUrl
        }
        updateConnectionState(ConnectionState.DISCONNECTED)
        if (Config.remoteSyncClientEnabled) {
            startReconnectingTimeout(reconnectUrl)
        }
    }
}