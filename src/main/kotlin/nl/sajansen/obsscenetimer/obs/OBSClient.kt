package nl.sajansen.obsscenetimer.obs

import io.obswebsocket.community.client.OBSCommunicator
import io.obswebsocket.community.client.OBSRemoteController
import io.obswebsocket.community.client.WebSocketCloseCode
import io.obswebsocket.community.client.authenticator.AuthenticatorImpl
import io.obswebsocket.community.client.authenticator.NoOpAuthenticator
import io.obswebsocket.community.client.listener.event.OBSEventListenerImpl
import io.obswebsocket.community.client.listener.lifecycle.ReasonThrowable
import io.obswebsocket.community.client.listener.lifecycle.communicator.CompositeCommunicatorLifecycleListener
import io.obswebsocket.community.client.listener.lifecycle.communicator.DelegatingCommunicatorLifecycleListener
import io.obswebsocket.community.client.listener.lifecycle.communicator.LoggingCommunicatorLifecycleListener
import io.obswebsocket.community.client.listener.request.ObsRequestListenerImpl
import io.obswebsocket.community.client.message.event.Event
import io.obswebsocket.community.client.message.event.inputs.InputNameChangedEvent
import io.obswebsocket.community.client.message.event.inputs.InputRemovedEvent
import io.obswebsocket.community.client.message.event.mediainputs.MediaInputActionTriggeredEvent
import io.obswebsocket.community.client.message.event.mediainputs.MediaInputPlaybackEndedEvent
import io.obswebsocket.community.client.message.event.mediainputs.MediaInputPlaybackStartedEvent
import io.obswebsocket.community.client.message.event.sceneitems.SceneItemCreatedEvent
import io.obswebsocket.community.client.message.event.sceneitems.SceneItemEnableStateChangedEvent
import io.obswebsocket.community.client.message.event.sceneitems.SceneItemRemovedEvent
import io.obswebsocket.community.client.message.event.scenes.CurrentProgramSceneChangedEvent
import io.obswebsocket.community.client.message.event.scenes.SceneListChangedEvent
import nl.sajansen.obsscenetimer.AppState
import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.objects.notifications.NotificationSeverity
import nl.sajansen.obsscenetimer.objects.notifications.Notifications
import nl.sajansen.obsscenetimer.utils.Rollbar
import org.slf4j.LoggerFactory
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import java.util.function.Consumer

object OBSClient {
    private var logger = LoggerFactory.getLogger(OBSClient::class.java.name)
    private val stateLock = Any()

    @Volatile
    private var controller: OBSRemoteController? = null
    fun getController() = controller
    @Volatile
    private var reconnecting: Boolean = false
    @Volatile
    private var hasActiveConnection: Boolean = false
    @Volatile
    private var isRunning: Boolean = false
    fun isRunning() = isRunning
    @Volatile
    private var isForceStopped: Boolean = false
    internal fun isForceStopped() = isForceStopped
    @Volatile
    private var connectionGeneration: Long = 0L
    internal fun currentConnectionGeneration() = connectionGeneration
    private var connectionRetryTimer: Timer? = null
    internal var sceneSwitcher: ((String) -> Unit)? = null
    internal var controllerFactory: ((host: String, port: Int, password: String?) -> OBSRemoteController?)? = null

    fun start() {
        val generation: Long
        val obsHost: String
        val obsPort: Int
        val obsPassword: String?
        val oldController: OBSRemoteController?
        val wasConnected: Boolean

        synchronized(stateLock) {
            if (Config.remoteSyncClientEnabled || isForceStopped) {
                isRunning = false
                return
            }

            connectionRetryTimer?.cancel()
            connectionRetryTimer?.purge()
            connectionRetryTimer = null

            generation = ++connectionGeneration
            isRunning = true
            wasConnected = hasActiveConnection
            hasActiveConnection = false

            obsHost = Config.obsHost
            obsPort = Config.obsPort
            obsPassword = Config.obsPassword.ifEmpty { null }

            oldController = controller
            controller = null

            OBSState.connectionStatus =
                if (!reconnecting) OBSConnectionStatus.CONNECTING else OBSConnectionStatus.RECONNECTING
        }

        logger.info("Connecting to OBS on: ws://$obsHost:$obsPort")
        AppState.refreshOBSStatus()

        cleanupControllerAsync(oldController, disconnect = wasConnected, daemon = true)

        try {
            val customFactory = controllerFactory
            if (customFactory != null) {
                val created = customFactory.invoke(obsHost, obsPort, obsPassword)
                synchronized(stateLock) {
                    if (isForceStopped || generation != connectionGeneration) {
                        cleanupControllerAsync(created, disconnect = false, daemon = true)
                        return
                    }
                    controller = created
                }
                return
            }

            val newController = OBSRemoteController.builder()
                .host(obsHost)
                .port(obsPort)
                .connectionTimeout(3)
                .communicator(createCommunicator(obsPassword, generation))
                .lifecycle()
                .onControllerError { onControllerError(it, generation) }
                .and()
                .autoConnect(false)
                .build()

            synchronized(stateLock) {
                if (isForceStopped || generation != connectionGeneration) {
                    cleanupControllerAsync(newController, disconnect = false, daemon = true)
                    return
                }
                controller = newController
            }

            Thread({
                if (isForceStopped || generation != connectionGeneration) {
                    cleanupControllerAsync(newController, disconnect = false, daemon = true)
                    return@Thread
                }
                try {
                    newController.connect()
                } catch (t: Throwable) {
                    onControllerError(ReasonThrowable("Failed to connect to OBS: ${t.localizedMessage}", t), generation)
                }
            }, "obs-client-connect-$generation").also {
                it.isDaemon = true
                it.start()
            }
        } catch (e: IllegalArgumentException) {
            if (!arrayOf("Host or Port are invalid", "Password is required").contains(e.message)) {
                Rollbar.error(
                    e,
                    mapOf("obsHost" to obsHost, "obsPort" to obsPort),
                    "Failed to create controller"
                )
            }
            logger.error("Failed to create controller. ${e.localizedMessage}")
            processFailedConnection(
                "Could not connect to OBS: ${e.localizedMessage}",
                reconnect = false,
                generation = generation,
            )
        } catch (e: Exception) {
            logger.error("Failed to create controller. ${e.localizedMessage}")
            Rollbar.error(
                e,
                mapOf("obsHost" to obsHost, "obsPort" to obsPort),
                "Failed to create controller"
            )
            processFailedConnection(
                "Could not connect to OBS: ${e.localizedMessage}",
                reconnect = true,
                generation = generation,
            )
        }
    }

    fun restart() {
        logger.info("Restarting OBS client")
        val shouldStop = synchronized(stateLock) {
            isForceStopped = false
            reconnecting = false
            isRunning || controller != null || connectionRetryTimer != null
        }
        if (shouldStop) {
            stop(force = false)
        }
        start()
    }

    private fun createCommunicator(obsPassword: String?, generation: Long): OBSCommunicator {
        val authenticator = if (obsPassword == null) NoOpAuthenticator() else AuthenticatorImpl(obsPassword)
        val lifecycleListener = CompositeCommunicatorLifecycleListener(
            listOf(
                DelegatingCommunicatorLifecycleListener(
                    null,
                    null,
                    null,
                    Runnable { onConnected(generation) },
                    Consumer { onConnectionFailed(it, generation) },
                    Runnable { onDisconnected(generation) },
                    Consumer { onCommunicatorError(it, generation) },
                ),
                LoggingCommunicatorLifecycleListener(),
            )
        )
        val eventListeners = ConcurrentHashMap<Class<out Event<*>>, Consumer<*>>().apply {
            registerEvent(SceneListChangedEvent::class.java, generation, OBSClient::onSceneListChanged)
            registerEvent(CurrentProgramSceneChangedEvent::class.java, generation, OBSClient::onCurrentProgramSceneChanged)
            registerEvent(MediaInputPlaybackStartedEvent::class.java, generation, OBSClient::onMediaInputPlaybackStarted)
            registerEvent(MediaInputPlaybackEndedEvent::class.java, generation, OBSClient::onMediaInputPlaybackEnded)
            registerEvent(MediaInputActionTriggeredEvent::class.java, generation, OBSClient::onMediaInputActionTriggered)
            registerEvent(SceneItemEnableStateChangedEvent::class.java, generation, OBSClient::onSceneItemEnableStateChanged)
            registerEvent(SceneItemCreatedEvent::class.java, generation, OBSClient::onSceneItemCreated)
            registerEvent(SceneItemRemovedEvent::class.java, generation, OBSClient::onSceneItemRemoved)
            registerEvent(InputNameChangedEvent::class.java, generation, OBSClient::onInputNameChanged)
            registerEvent(InputRemovedEvent::class.java, generation, OBSClient::onInputRemoved)
        }
        return OBSCommunicator(
            ObsGsonMessageTranslator(),
            authenticator,
            lifecycleListener,
            ObsRequestListenerImpl(),
            OBSEventListenerImpl(eventListeners),
        )
    }

    private fun <T : Event<*>> ConcurrentHashMap<Class<out Event<*>>, Consumer<*>>.registerEvent(
        eventClass: Class<T>,
        generation: Long,
        handler: (T) -> Unit,
    ) {
        put(eventClass, Consumer<T> {
            if (isForceStopped || generation != connectionGeneration) return@Consumer
            handler(it)
        })
    }

    fun stop(force: Boolean = false) {
        logger.info("Disconnecting with OBS (force stop=$force)")
        val oldController: OBSRemoteController?
        val wasConnected: Boolean
        synchronized(stateLock) {
            connectionGeneration++
            isForceStopped = force
            reconnecting = false
            wasConnected = hasActiveConnection
            hasActiveConnection = false
            OBSState.connectionStatus = OBSConnectionStatus.CLOSING

            connectionRetryTimer?.cancel()
            connectionRetryTimer?.purge()
            connectionRetryTimer = null

            oldController = controller
            controller = null
            isRunning = false
        }

        ObsMediaSync.stop()
        AppState.refreshOBSStatus()
        cleanupControllerAsync(oldController, disconnect = wasConnected, daemon = false)
    }

    private fun cleanupControllerAsync(
        oldController: OBSRemoteController?,
        disconnect: Boolean,
        daemon: Boolean,
    ) {
        if (oldController == null) return
        Thread({
            try {
                if (disconnect) {
                    oldController.disconnect()
                }
                oldController.stop()
            } catch (e: Exception) {
                logger.warn("Failed to stop OBS controller: ${e.localizedMessage}")
            }
        }, "obs-client-cleanup").also {
            it.isDaemon = daemon
            it.start()
        }
    }

    private fun processFailedConnection(
        message: String,
        reconnect: Boolean = true,
        generation: Long? = null,
    ) {
        val shouldNotify: Boolean
        synchronized(stateLock) {
            if (generation != null && (isForceStopped || generation != connectionGeneration)) {
                return
            }
            val shouldReconnectImmediately = hasActiveConnection
            hasActiveConnection = false
            OBSState.connectionStatus = OBSConnectionStatus.CONNECTION_FAILED
            OBSState.clientActivityStatus = null
            shouldNotify = !reconnecting
            if (reconnect) {
                scheduleReconnectLocked(immediate = shouldReconnectImmediately)
            }
        }

        ObsMediaSync.stop()
        AppState.refreshOBSStatus()

        if (shouldNotify) {
            Notifications.add(
                message,
                "OBS",
                severity = NotificationSeverity.ERROR,
            )
        }
    }

    private fun scheduleReconnectLocked(immediate: Boolean = false) {
        if (Config.remoteSyncClientEnabled || isForceStopped) {
            reconnecting = false
            return
        }

        if (connectionRetryTimer != null) {
            return
        }

        val delay = if (immediate) 0L else Config.obsReconnectionTimeout.coerceAtLeast(0L)
        val timer = Timer(true)
        connectionRetryTimer = timer
        timer.schedule(object : TimerTask() {
            override fun run() {
                synchronized(stateLock) {
                    if (connectionRetryTimer !== timer || Config.remoteSyncClientEnabled || isForceStopped) {
                        return
                    }
                    timer.cancel()
                    reconnecting = true
                    connectionRetryTimer = null
                }
                start()
            }
        }, delay)
    }

    private fun onCurrentProgramSceneChanged(event: CurrentProgramSceneChangedEvent) {
        if (isForceStopped) return

        logger.debug("Processing scene switch event to: ${event.sceneName}")

        if (OBSState.currentScene.name == event.sceneName) {
            return
        }

        try {
            ObsSceneProcessor.processNewScene(event.sceneName)
        } catch (t: Throwable) {
            logger.error("Could not process new scene change. ${t.localizedMessage}")
            Rollbar.error(t, mapOf("event" to event), "Could not process new scene change")
            t.printStackTrace()
            Notifications.add(
                "Could not process new scene change: ${t.localizedMessage}",
                "OBS",
                severity = NotificationSeverity.ERROR,
            )
        }
    }

    private fun onSceneListChanged(event: SceneListChangedEvent) {
        if (isForceStopped) return

        logger.debug("Processing scenes changed event for ${event.scenes.size} scenes")
        ObsSceneProcessor.loadScenes()
    }

    private fun onMediaInputPlaybackStarted(event: MediaInputPlaybackStartedEvent) {
        if (isForceStopped) return
        ObsMediaSync.onMediaInputPlaybackStarted(event.inputName)
    }

    private fun onMediaInputPlaybackEnded(event: MediaInputPlaybackEndedEvent) {
        if (isForceStopped) return
        ObsMediaSync.onMediaInputPlaybackEnded(event.inputName)
    }

    private fun onMediaInputActionTriggered(event: MediaInputActionTriggeredEvent) {
        if (isForceStopped) return
        ObsMediaSync.onMediaInputActionTriggered(event.inputName, event.mediaAction)
    }

    private fun onSceneItemEnableStateChanged(event: SceneItemEnableStateChangedEvent) {
        if (isForceStopped) return
        ObsMediaSync.onSceneItemEnableStateChanged(
            sceneName = event.sceneName,
            sceneItemId = event.sceneItemId?.toInt(),
            enabled = event.sceneItemEnabled,
        )
    }

    private fun onSceneItemCreated(event: SceneItemCreatedEvent) {
        if (isForceStopped) return
        event.sceneName?.let { ObsSceneProcessor.reloadSceneItems(it) }
    }

    private fun onSceneItemRemoved(event: SceneItemRemovedEvent) {
        if (isForceStopped) return
        event.sceneName?.let { ObsSceneProcessor.reloadSceneItems(it) }
    }

    private fun onInputNameChanged(event: InputNameChangedEvent) {
        if (isForceStopped) return
        ObsMediaSync.onInputNameChanged(event.oldInputName, event.inputName)
    }

    private fun onInputRemoved(event: InputRemovedEvent) {
        if (isForceStopped) return
        ObsMediaSync.onInputRemoved(event.inputName)
    }

    internal fun onControllerError(throwable: ReasonThrowable, generation: Long) {
        logger.error("OBS Controller gave an error: ${throwable.reason}")
        throwable.throwable.printStackTrace()

        processFailedConnection(
            "OBS connection gave an unexpected error: ${throwable.reason}",
            reconnect = true,
            generation = generation,
        )
    }

    internal fun onCommunicatorError(throwable: ReasonThrowable, generation: Long) {
        logger.error("OBS Communicator gave an error: ${throwable.reason}")
        throwable.throwable.printStackTrace()

        processFailedConnection(
            "OBS connection gave an unexpected error: ${throwable.reason}",
            reconnect = true,
            generation = generation,
        )
    }

    internal fun onConnectionFailed(code: WebSocketCloseCode, generation: Long) {
        val shouldNotify: Boolean
        synchronized(stateLock) {
            if (isForceStopped || generation != connectionGeneration) {
                logger.info("Failed to connect to OBS: $code (WebSocketCloseCode)")
                return
            }
            val shouldReconnectImmediately = hasActiveConnection
            hasActiveConnection = false
            OBSState.connectionStatus = OBSConnectionStatus.CONNECTION_FAILED
            OBSState.clientActivityStatus = null
            shouldNotify = !reconnecting
            scheduleReconnectLocked(immediate = shouldReconnectImmediately)
        }
        logger.error("Failed to connect to OBS: $code (WebSocketCloseCode)")

        ObsMediaSync.stop()
        if (shouldNotify) {
            Notifications.add(
                "Failed to connect to OBS: $code (WebSocketCloseCode)",
                "OBS",
                severity = NotificationSeverity.ERROR,
            )
        }

        AppState.refreshOBSStatus()
    }

    internal fun onDisconnected(generation: Long) {
        logger.info("Disconnected from OBS")

        val shouldNotify: Boolean
        synchronized(stateLock) {
            if (isForceStopped || generation != connectionGeneration) return
            val shouldReconnectImmediately = hasActiveConnection
            hasActiveConnection = false
            OBSState.connectionStatus = OBSConnectionStatus.DISCONNECTED
            OBSState.clientActivityStatus = null
            shouldNotify = !reconnecting
            scheduleReconnectLocked(immediate = shouldReconnectImmediately)
        }

        ObsMediaSync.stop()
        AppState.refreshOBSStatus()

        if (shouldNotify) {
            Notifications.add(
                "Disconnected from OBS",
                "OBS",
                severity = NotificationSeverity.WARNING,
            )
        }
    }

    internal fun onConnected(generation: Long) {
        val wasReconnecting: Boolean
        synchronized(stateLock) {
            if (isForceStopped || generation != connectionGeneration) return
            hasActiveConnection = true
            wasReconnecting = reconnecting
            reconnecting = false
            connectionRetryTimer?.cancel()
            connectionRetryTimer?.purge()
            connectionRetryTimer = null
            OBSState.connectionStatus = OBSConnectionStatus.CONNECTED
        }

        logger.info("Connected to OBS")
        AppState.refreshOBSStatus()

        if (wasReconnecting) {
            Notifications.add(
                "Connection re-established",
                "OBS",
                markAsRead = true,
                severity = NotificationSeverity.INFO,
            )
        }

        ObsSceneProcessor.loadScenes()

        try {
            ObsSceneProcessor.getCurrentSceneFromOBS()
        } catch (t: Throwable) {
            logger.error("Could not get current scene from OBS. ${t.localizedMessage}")
            Rollbar.error(t, "Could not get current scene from OBS")
            t.printStackTrace()
            Notifications.add(
                "Could not get current scene: ${t.localizedMessage}",
                "OBS",
                severity = NotificationSeverity.ERROR,
            )
        }
    }

    fun switchToScene(sceneName: String) {
        if (Config.remoteSyncClientEnabled || isForceStopped) return

        logger.info("Switching OBS scene to: $sceneName")
        try {
            val customSwitcher = sceneSwitcher
            if (customSwitcher != null) {
                customSwitcher.invoke(sceneName)
                return
            }

            val activeController = controller
            if (activeController == null) {
                logger.warn("Cannot switch OBS scene to '$sceneName': OBS controller is not initialized")
                return
            }

            activeController.setCurrentProgramScene(sceneName) { response ->
                if (!response.isSuccessful) {
                    logger.warn("Failed to switch OBS scene to '$sceneName'")
                    Notifications.add(
                        "Could not switch OBS scene to '$sceneName'",
                        "OBS",
                        severity = NotificationSeverity.ERROR,
                    )
                }
            }
        } catch (t: Throwable) {
            logger.error("Failed to switch OBS scene to '$sceneName'. ${t.localizedMessage}")
            Rollbar.error(t, mapOf("sceneName" to sceneName), "Failed to switch OBS scene")
            Notifications.add(
                "Could not switch OBS scene to '$sceneName': ${t.localizedMessage}",
                "OBS",
                severity = NotificationSeverity.ERROR,
            )
        }
    }
}
