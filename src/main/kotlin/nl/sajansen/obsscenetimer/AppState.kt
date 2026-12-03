package nl.sajansen.obsscenetimer

import getTimeAsClock
import isAddressLocalhost
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.config.PropertyLoader
import nl.sajansen.obsscenetimer.gui.mainFrame.WindowTitle
import nl.sajansen.obsscenetimer.objects.OBSSceneTimer
import nl.sajansen.obsscenetimer.objects.TScene
import nl.sajansen.obsscenetimer.objects.TimerState
import nl.sajansen.obsscenetimer.objects.notifications.Notification
import nl.sajansen.obsscenetimer.objects.notifications.Notifications
import nl.sajansen.obsscenetimer.obs.OBSClientStatus
import nl.sajansen.obsscenetimer.obs.OBSConnectionStatus
import nl.sajansen.obsscenetimer.obs.OBSState
import nl.sajansen.obsscenetimer.obs.ObsMediaSync
import nl.sajansen.obsscenetimer.remotesync.client.TimerClient
import nl.sajansen.obsscenetimer.remotesync.objects.ConnectionState
import nl.sajansen.obsscenetimer.remotesync.server.ServerStatus
import nl.sajansen.obsscenetimer.remotesync.server.TimerServer
import nl.sajansen.obsscenetimer.themes.Theme

data class TimerUiState(
    val elapsedSeconds: Long = 0L,
    val remainingSeconds: Long = 0L,
    val maxSeconds: Long = 0L,
    val elapsedClock: String = "0:00:00",
    val remainingClock: String = "0:00:00",
    val isTimed: Boolean = false,
    val timerState: TimerState = TimerState.NEUTRAL,
    val sceneDisplayName: String = "Waiting for connection...",
    val remoteSyncClientMode: Boolean = false,
    val flashToken: Long = 0L,
    val countUpFontSize: Int = 80,
    val countDownFontSize: Int = 100,
    val isPaused: Boolean = false,
    val isLooping: Boolean = false,
)

data class ScenesUiState(
    val scenes: List<TScene> = emptyList(),
    val currentSceneName: String = "",
    val remoteSyncClientMode: Boolean = false,
    val autoCalculateBySources: Boolean = true,
    val isObsLocalhost: Boolean = true,
    val clientActivityStatus: OBSClientStatus? = null,
    val revision: Long = 0L,
)

data class StatusUiState(
    val obsConnectionStatus: OBSConnectionStatus = OBSConnectionStatus.UNKNOWN,
    val obsClientActivityStatus: OBSClientStatus? = null,
    val obsHost: String = "localhost",
    val obsPort: Int = 4455,
    val remoteSyncClientEnabled: Boolean = false,
    val remoteSyncServerEnabled: Boolean = false,
    val remoteSyncClientState: ConnectionState = ConnectionState.NOT_CONNECTED,
    val remoteSyncServerHost: String = "localhost",
    val remoteSyncServerPort: Int = 4050,
    val remoteSyncServerClientsCount: Int = 0,
    val settingsFilePath: String = PropertyLoader.getPropertiesFile().absolutePath,
)

data class NotificationsUiState(
    val notifications: List<Notification> = emptyList(),
    val unreadCount: Int = 0,
    val popupNotification: Notification? = null,
)

data class WindowUiState(
    val title: String = ApplicationInfo.name,
    val themeName: String = Config.theme,
    val alwaysOnTop: Boolean = Config.mainWindowAlwaysOnTop,
    val isFullscreen: Boolean = Config.mainWindowsIsFullscreen,
    val updateAvailableVersion: String? = null,
    val configRevision: Long = 0L,
)

object AppState {
    private val _timerState = MutableStateFlow(TimerUiState())
    val timerState: StateFlow<TimerUiState> = _timerState.asStateFlow()

    private val _scenesState = MutableStateFlow(ScenesUiState())
    val scenesState: StateFlow<ScenesUiState> = _scenesState.asStateFlow()

    private val _statusState = MutableStateFlow(StatusUiState())
    val statusState: StateFlow<StatusUiState> = _statusState.asStateFlow()

    private val _notificationsState = MutableStateFlow(NotificationsUiState())
    val notificationsState: StateFlow<NotificationsUiState> = _notificationsState.asStateFlow()

    private val _windowState = MutableStateFlow(WindowUiState())
    val windowState: StateFlow<WindowUiState> = _windowState.asStateFlow()

    private var onSaveWindowStateCallback: (() -> Unit)? = null

    fun setWindowCloseCallback(callback: (() -> Unit)?) {
        onSaveWindowStateCallback = callback
    }

    fun saveWindowState() {
        onSaveWindowStateCallback?.invoke()
    }

    fun refreshAll() {
        switchedScenes()
        refreshTimer()
        refreshScenes()
        refreshOBSStatus()
        refreshRemoteSync()
        refreshNotifications()
        refreshConfig()
    }

    fun refreshTimer() {
        val timerState = OBSSceneTimer.getTimerState()
        val elapsed = OBSSceneTimer.getValue()
        val max = OBSSceneTimer.getMaxTimerValue()
        val remaining = OBSSceneTimer.getRemainingTime()
        val isTimed = if (Config.remoteSyncClientEnabled) {
            OBSSceneTimer.timerMessage?.isTimed ?: false
        } else {
            max > 0L
        }
        val remainingClock = if (Config.remoteSyncClientEnabled) {
            OBSSceneTimer.timerMessage?.remainingTime ?: getTimeAsClock(remaining)
        } else {
            getTimeAsClock(remaining)
        }
        val shouldFlash = timerState == TimerState.APPROACHING &&
                Config.timerFlashForRemainingTimeLessThan > 0 &&
                remaining <= Config.timerFlashForRemainingTimeLessThan

        val isPaused = !Config.remoteSyncClientEnabled && OBSSceneTimer.isPaused()
        val isLooping = !Config.remoteSyncClientEnabled && ObsMediaSync.isActiveMediaLooping()

        _timerState.update { current ->
            current.copy(
                elapsedSeconds = elapsed,
                remainingSeconds = remaining,
                maxSeconds = max,
                elapsedClock = OBSSceneTimer.getTimerAsClock(),
                remainingClock = remainingClock,
                isTimed = isTimed,
                timerState = timerState,
                sceneDisplayName = computeSceneDisplayName(),
                remoteSyncClientMode = Config.remoteSyncClientEnabled,
                flashToken = if (shouldFlash) current.flashToken + 1 else current.flashToken,
                countUpFontSize = Config.timerCountUpFontSize,
                countDownFontSize = Config.timerCountDownFontSize,
                isPaused = isPaused,
                isLooping = isLooping,
            )
        }

        _windowState.update { it.copy(title = WindowTitle.generateWindowTitle()) }

        if (Config.remoteSyncServerEnabled && !Config.remoteSyncClientEnabled) {
            TimerServer.onTimerRefreshed()
        }
    }

    fun switchedScenes() {
        val currentSceneName = OBSState.currentScene.name
        _timerState.update { current ->
            current.copy(
                sceneDisplayName = computeSceneDisplayName(),
                remoteSyncClientMode = Config.remoteSyncClientEnabled,
            )
        }
        _scenesState.update { current ->
            current.copy(
                scenes = OBSState.scenesSnapshot(),
                currentSceneName = currentSceneName,
                remoteSyncClientMode = Config.remoteSyncClientEnabled,
                autoCalculateBySources = Config.autoCalculateSceneLimitsBySources,
                isObsLocalhost = isAddressLocalhost(Config.obsHost),
                clientActivityStatus = OBSState.clientActivityStatus,
                revision = current.revision + 1,
            )
        }
        _windowState.update { it.copy(title = WindowTitle.generateWindowTitle()) }

        if (Config.remoteSyncServerEnabled && !Config.remoteSyncClientEnabled) {
            TimerServer.onSceneSwitched()
        }
    }

    fun refreshScenes() {
        _scenesState.update { current ->
            current.copy(
                scenes = OBSState.scenesSnapshot(),
                currentSceneName = OBSState.currentScene.name,
                remoteSyncClientMode = Config.remoteSyncClientEnabled,
                autoCalculateBySources = Config.autoCalculateSceneLimitsBySources,
                isObsLocalhost = isAddressLocalhost(Config.obsHost),
                clientActivityStatus = OBSState.clientActivityStatus,
                revision = current.revision + 1,
            )
        }
    }

    fun refreshGroups() {
        refreshScenes()
    }

    fun onSceneTimeLimitUpdated(scene: TScene) {
        if (scene.name == OBSState.currentScene.name) {
            OBSSceneTimer.setMaxTimerValue(scene.getFinalTimeLimit().toLong())
            refreshTimer()
        }
        refreshScenes()
    }

    fun refreshOBSStatus() {
        _statusState.update { current ->
            current.copy(
                obsConnectionStatus = OBSState.connectionStatus,
                obsClientActivityStatus = OBSState.clientActivityStatus,
                obsHost = Config.obsHost,
                obsPort = Config.obsPort,
                remoteSyncClientEnabled = Config.remoteSyncClientEnabled,
                remoteSyncServerEnabled = Config.remoteSyncServerEnabled,
                remoteSyncClientState = TimerClient.getConnectionState(),
                remoteSyncServerHost = Config.remoteSyncServerHost,
                remoteSyncServerPort = Config.remoteSyncServerPort,
                remoteSyncServerClientsCount = ServerStatus.clients.size,
                settingsFilePath = PropertyLoader.getPropertiesFile().absolutePath,
            )
        }
        _timerState.update { it.copy(sceneDisplayName = computeSceneDisplayName()) }
        refreshScenes()
    }

    fun refreshRemoteSync() {
        _statusState.update { current ->
            current.copy(
                remoteSyncClientEnabled = Config.remoteSyncClientEnabled,
                remoteSyncServerEnabled = Config.remoteSyncServerEnabled,
                remoteSyncClientState = TimerClient.getConnectionState(),
                remoteSyncServerHost = Config.remoteSyncServerHost,
                remoteSyncServerPort = Config.remoteSyncServerPort,
                remoteSyncServerClientsCount = ServerStatus.clients.size,
            )
        }
        _timerState.update {
            it.copy(
                sceneDisplayName = computeSceneDisplayName(),
                remoteSyncClientMode = Config.remoteSyncClientEnabled,
            )
        }
        refreshScenes()
    }

    fun refreshNotifications() {
        _notificationsState.update { current ->
            current.copy(
                notifications = Notifications.list.toList(),
                unreadCount = Notifications.unreadNotifications,
            )
        }
    }

    fun showPopupNotification(notification: Notification) {
        _notificationsState.update { current ->
            current.copy(
                notifications = Notifications.list.toList(),
                unreadCount = Notifications.unreadNotifications,
                popupNotification = notification,
            )
        }
    }

    fun dismissPopupNotification() {
        _notificationsState.update { it.copy(popupNotification = null) }
    }

    fun showUpdatePopup(version: String) {
        _windowState.update { it.copy(updateAvailableVersion = version) }
    }

    fun dismissUpdatePopup() {
        _windowState.update { it.copy(updateAvailableVersion = null) }
    }

    fun setFullscreen(value: Boolean) {
        Config.mainWindowsIsFullscreen = value
        Config.save()
        _windowState.update { it.copy(isFullscreen = value) }
    }

    fun toggleFullscreen() {
        setFullscreen(!_windowState.value.isFullscreen)
    }

    fun refreshConfig() {
        Theme.init()
        _windowState.update { current ->
            current.copy(
                title = WindowTitle.generateWindowTitle(),
                themeName = Config.theme,
                alwaysOnTop = Config.mainWindowAlwaysOnTop,
                isFullscreen = Config.mainWindowsIsFullscreen,
                configRevision = current.configRevision + 1,
            )
        }
        refreshTimer()
        refreshOBSStatus()
        refreshRemoteSync()
    }

    private fun computeSceneDisplayName(): String {
        val isDisconnected = if (Config.remoteSyncClientEnabled) {
            TimerClient.getConnectionState() != ConnectionState.CONNECTED
        } else {
            OBSState.connectionStatus != OBSConnectionStatus.CONNECTED
        }
        return if (isDisconnected) "Waiting for connection..." else OBSState.currentScene.name
    }
}
