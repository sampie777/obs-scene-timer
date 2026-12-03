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
import nl.sajansen.obsscenetimer.objects.notifications.Notifications
import nl.sajansen.obsscenetimer.utils.Rollbar
import org.slf4j.LoggerFactory
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import java.util.function.Consumer

object OBSClient {
    private var logger = LoggerFactory.getLogger(OBSClient::class.java.name)

    private var controller: OBSRemoteController? = null
    fun getController() = controller
    private var reconnecting: Boolean = false
    private var isRunning: Boolean = false
    fun isRunning() = isRunning
    private var isForceStopped: Boolean = false
    internal fun isForceStopped() = isForceStopped
    private var connectionGeneration: Long = 0L
    private var connectionRetryTimer: Timer? = null
    internal var sceneSwitcher: ((String) -> Unit)? = null
    internal var controllerFactory: ((host: String, port: Int, password: String?) -> OBSRemoteController?)? = null

    fun start() {
        if (Config.remoteSyncClientEnabled || isForceStopped) {
            isRunning = false
            return
        }
        val generation = ++connectionGeneration
        isRunning = true

        logger.info("Connecting to OBS on: ws://${Config.obsHost}:${Config.obsPort}")
        OBSState.connectionStatus =
            if (!reconnecting) OBSConnectionStatus.CONNECTING else OBSConnectionStatus.RECONNECTING
        AppState.refreshOBSStatus()

        val obsPassword: String? = Config.obsPassword.ifEmpty { null }

        controller?.let { oldController ->
            controller = null
            Thread {
                try {
                    oldController.disconnect()
                    oldController.stop()
                } catch (e: Exception) {
                    logger.warn("Failed to stop previous controller: ${e.localizedMessage}")
                }
            }.also {
                it.isDaemon = true
                it.start()
            }
        }

        try {
            val customFactory = controllerFactory
            controller = if (customFactory != null) {
                customFactory.invoke(Config.obsHost, Config.obsPort, obsPassword)
            } else {
                OBSRemoteController.builder()
                    .host(Config.obsHost)
                    .port(Config.obsPort)
                    .connectionTimeout(3)
                    .communicator(createCommunicator(obsPassword, generation))
                    .lifecycle()
                    .onControllerError { onControllerError(it, generation) }
                    .and()
                    .autoConnect(true)
                    .build()
            }
        } catch (e: IllegalArgumentException) {
            if (!arrayOf("Host or Port are invalid", "Password is required").contains(e.message)) {
                Rollbar.error(
                    e,
                    mapOf("obsHost" to Config.obsHost, "obsPort" to Config.obsPort),
                    "Failed to create controller"
                )
            }
            logger.error("Failed to create controller. ${e.localizedMessage}")
            processFailedConnection("Could not connect to OBS: ${e.localizedMessage}", reconnect = false)
        } catch (e: Exception) {
            logger.error("Failed to create controller. ${e.localizedMessage}")
            Rollbar.error(
                e,
                mapOf("obsHost" to Config.obsHost, "obsPort" to Config.obsPort),
                "Failed to create controller"
            )
            processFailedConnection("Could not connect to OBS: ${e.localizedMessage}", reconnect = false)
        }
    }

    fun restart() {
        logger.info("Restarting OBS client")
        isForceStopped = false
        reconnecting = false
        if (isRunning || controller != null || connectionRetryTimer != null) {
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
        connectionGeneration++
        isForceStopped = force
        ObsMediaSync.stop()
        OBSState.connectionStatus = OBSConnectionStatus.CLOSING
        AppState.refreshOBSStatus()

        connectionRetryTimer?.cancel()
        connectionRetryTimer?.purge()
        connectionRetryTimer = null

        val oldController = controller
        controller = null
        if (oldController != null) {
            Thread {
                try {
                    oldController.disconnect()
                    oldController.stop()
                } catch (e: Exception) {
                    logger.warn("Failed to stop OBS controller: ${e.localizedMessage}")
                }
            }.also {
                it.isDaemon = false
                it.start()
            }
        }

        isRunning = false
    }

    private fun processFailedConnection(message: String, reconnect: Boolean = true) {
        ObsMediaSync.stop()
        OBSState.connectionStatus = OBSConnectionStatus.CONNECTION_FAILED
        OBSState.clientActivityStatus = null
        AppState.refreshOBSStatus()

        if (!reconnecting) {
            Notifications.add(message, "OBS")
        }

        if (reconnect) {
            startReconnectingTimeout()
        }
    }

    private fun startReconnectingTimeout() {
        if (Config.remoteSyncClientEnabled || isForceStopped) {
            reconnecting = false
            return
        }

        if (connectionRetryTimer != null) {
            return
        }

        val timer = Timer(true)
        connectionRetryTimer = timer
        timer.schedule(object : TimerTask() {
            override fun run() {
                timer.cancel()
                reconnecting = true
                connectionRetryTimer = null
                start()
            }
        }, Config.obsReconnectionTimeout)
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
            Notifications.add("Could not process new scene change: ${t.localizedMessage}", "OBS")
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

    private fun onControllerError(throwable: ReasonThrowable, generation: Long) {
        if (isForceStopped || generation != connectionGeneration) return

        logger.error("OBS Controller gave an error: ${throwable.reason}")
        throwable.throwable.printStackTrace()

        processFailedConnection("OBS connection gave an unexpected error: ${throwable.reason}", reconnect = true)
    }

    private fun onCommunicatorError(throwable: ReasonThrowable, generation: Long) {
        if (isForceStopped || generation != connectionGeneration) return

        logger.error("OBS Communicator gave an error: ${throwable.reason}")
        throwable.throwable.printStackTrace()

        processFailedConnection("OBS connection gave an unexpected error: ${throwable.reason}", reconnect = true)
    }

    private fun onConnectionFailed(code: WebSocketCloseCode, generation: Long) {
        if (isForceStopped || generation != connectionGeneration) {
            logger.info("Failed to connect to OBS: $code (WebSocketCloseCode)")
            return
        }
        logger.error("Failed to connect to OBS: $code (WebSocketCloseCode)")

        ObsMediaSync.stop()
        OBSState.connectionStatus = OBSConnectionStatus.CONNECTION_FAILED
        OBSState.clientActivityStatus = null
        Notifications.add(
            "Failed to connect to OBS: $code (WebSocketCloseCode)",
            "OBS"
        )

        AppState.refreshOBSStatus()
    }

    private fun onDisconnected(generation: Long) {
        logger.info("Disconnected from OBS")

        if (isForceStopped || generation != connectionGeneration) return

        ObsMediaSync.stop()
        OBSState.connectionStatus = OBSConnectionStatus.DISCONNECTED
        OBSState.clientActivityStatus = null
        AppState.refreshOBSStatus()

        Notifications.add("Disconnected from OBS", "OBS")

        startReconnectingTimeout()
    }

    private fun onConnected(generation: Long) {
        if (isForceStopped || generation != connectionGeneration) return

        logger.info("Connected to OBS")
        OBSState.connectionStatus = OBSConnectionStatus.CONNECTED
        AppState.refreshOBSStatus()

        if (reconnecting) {
            Notifications.add("Connection re-established", "OBS", markAsRead = true)
        }
        reconnecting = false

        ObsSceneProcessor.loadScenes()

        try {
            ObsSceneProcessor.getCurrentSceneFromOBS()
        } catch (t: Throwable) {
            logger.error("Could not get current scene from OBS. ${t.localizedMessage}")
            Rollbar.error(t, "Could not get current scene from OBS")
            t.printStackTrace()
            Notifications.add("Could not get current scene: ${t.localizedMessage}", "OBS")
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
                    Notifications.add("Could not switch OBS scene to '$sceneName'", "OBS")
                }
            }
        } catch (t: Throwable) {
            logger.error("Failed to switch OBS scene to '$sceneName'. ${t.localizedMessage}")
            Rollbar.error(t, mapOf("sceneName" to sceneName), "Failed to switch OBS scene")
            Notifications.add("Could not switch OBS scene to '$sceneName': ${t.localizedMessage}", "OBS")
        }
    }
}
