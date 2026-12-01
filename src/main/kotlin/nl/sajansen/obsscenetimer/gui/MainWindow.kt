package nl.sajansen.obsscenetimer.gui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.KeyShortcut
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ApplicationScope
import androidx.compose.ui.window.MenuBar
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import exitApplication as performApplicationExit
import nl.sajansen.obsscenetimer.AppState
import nl.sajansen.obsscenetimer.ApplicationInfo
import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.gui.components.HorizontalSplitPane
import nl.sajansen.obsscenetimer.gui.components.OBSStatusBar
import nl.sajansen.obsscenetimer.gui.components.SceneTablePanel
import nl.sajansen.obsscenetimer.gui.components.TimerPanel
import nl.sajansen.obsscenetimer.gui.dialogs.ConfigDialog
import nl.sajansen.obsscenetimer.gui.dialogs.GroupingDialog
import nl.sajansen.obsscenetimer.gui.dialogs.InfoDialog
import nl.sajansen.obsscenetimer.gui.dialogs.NotificationPopupDialog
import nl.sajansen.obsscenetimer.gui.dialogs.NotificationsDialog
import nl.sajansen.obsscenetimer.gui.dialogs.UpdatePopupDialog
import nl.sajansen.obsscenetimer.gui.dialogs.WebsocketScannerDialog
import nl.sajansen.obsscenetimer.gui.utils.WindowsTaskbarProgress
import nl.sajansen.obsscenetimer.gui.utils.loadPainterResource
import nl.sajansen.obsscenetimer.objects.OBSSceneTimer
import nl.sajansen.obsscenetimer.objects.TimerState
import nl.sajansen.obsscenetimer.objects.notifications.Notifications
import nl.sajansen.obsscenetimer.obs.OBSClient
import nl.sajansen.obsscenetimer.obs.ObsSceneProcessor
import nl.sajansen.obsscenetimer.remotesync.client.TimerClient
import nl.sajansen.obsscenetimer.remotesync.server.TimerServer
import nl.sajansen.obsscenetimer.themes.AppTheme
import nl.sajansen.obsscenetimer.themes.LocalAppThemeColors
import nl.sajansen.obsscenetimer.themes.SyncWindowThemeBackground
import nl.sajansen.obsscenetimer.utils.Rollbar
import openWebURL
import org.slf4j.LoggerFactory
import java.awt.Dimension
import java.awt.Point
import kotlin.math.max

data class InitialWindowConfig(
    val size: DpSize,
    val position: WindowPosition,
    val placement: WindowPlacement,
    val dividerPositionPx: Int,
)

object WindowConfigHelper {
    fun createInitialWindowConfig(): InitialWindowConfig {
        return if (Config.windowRestoreLastPosition) {
            val width = max(Config.mainWindowSize.width, 60)
            val height = max(Config.mainWindowSize.height, 60)
            val placement = when {
                Config.mainWindowsIsFullscreen -> WindowPlacement.Fullscreen
                Config.mainWindowsIsMaximized -> WindowPlacement.Maximized
                else -> WindowPlacement.Floating
            }
            InitialWindowConfig(
                size = DpSize(width.dp, height.dp),
                position = WindowPosition.Absolute(
                    x = Config.mainWindowLocation.x.dp,
                    y = Config.mainWindowLocation.y.dp,
                ),
                placement = placement,
                dividerPositionPx = if (Config.mainPanelDividerLocation > 0) Config.mainPanelDividerLocation else 370,
            )
        } else {
            InitialWindowConfig(
                size = DpSize(900.dp, 600.dp),
                position = WindowPosition.Aligned(Alignment.Center),
                placement = WindowPlacement.Floating,
                dividerPositionPx = 370,
            )
        }
    }

    fun persistWindowState(
        location: Point,
        size: Dimension,
        placement: WindowPlacement,
        dividerPositionPx: Int,
    ) {
        Config.mainWindowLocation = location
        if (placement == WindowPlacement.Maximized) {
            Config.mainWindowsIsMaximized = true
        } else {
            Config.mainWindowsIsMaximized = false
            if (placement == WindowPlacement.Floating) {
                Config.mainWindowSize = size
            }
        }
        Config.mainPanelDividerLocation = dividerPositionPx
    }
}

object RemoteSyncController {
    private val logger = LoggerFactory.getLogger(RemoteSyncController::class.java.name)

    fun startServer() {
        logger.info("Enabling remote sync server")
        Config.remoteSyncServerEnabled = true
        if (Config.remoteSyncClientEnabled) {
            Config.remoteSyncClientEnabled = false
            TimerClient.disconnect()
        }

        TimerServer.startServer()
        AppState.refreshRemoteSync()

        if (!OBSClient.isRunning()) {
            Notifications.popup("Please restart the application to (re)connect to OBS", "Remote Sync")
        }
    }

    fun stopServer() {
        logger.info("Disabling remote sync server")
        Config.remoteSyncServerEnabled = false
        TimerServer.stopServer()
        AppState.refreshRemoteSync()
    }

    fun startClient(asyncConnect: Boolean = true) {
        logger.info("Enabling remote sync client")
        Config.remoteSyncClientEnabled = true
        if (Config.remoteSyncServerEnabled) {
            Config.remoteSyncServerEnabled = false
            TimerServer.stopServer()
        }

        OBSSceneTimer.stop()

        val connectBlock = {
            OBSClient.stop()
            TimerClient.connect("ws://${Config.remoteSyncServerHost}:${Config.remoteSyncServerPort}")
        }

        try {
            if (asyncConnect) {
                Thread(connectBlock, "remote-sync-client-starter").start()
            } else {
                connectBlock()
            }
        } catch (e: Exception) {
            logger.error("Failed to start thread for stopping OBS and connecting to remote sync server. ${e.localizedMessage}")
            Rollbar.error(e, "Failed to start thread for stopping OBS and connecting to remote sync server")
            e.printStackTrace()
            Notifications.popup(
                "Could not setup connection to remote sync server: ${e.localizedMessage}. Try restarting ${ApplicationInfo.name}",
                "Remote Sync",
            )
        }

        AppState.refreshRemoteSync()
    }

    fun stopClient() {
        logger.info("Disabling remote sync client")
        Config.remoteSyncClientEnabled = false
        TimerClient.disconnect()
        AppState.refreshRemoteSync()
        Notifications.add("Please restart the application to (re)connect to OBS", "Remote Sync")
    }

    fun downloadHtmlClient() {
        logger.info("Opening HTML remote sync client")
        openWebURL(ApplicationInfo.downloadsUrl, "Download remote client")
    }
}

@Composable
fun ApplicationScope.MainWindow(
    onExitApplication: () -> Unit = { performApplicationExit() },
) {
    val timerState by AppState.timerState.collectAsState()
    val scenesState by AppState.scenesState.collectAsState()
    val statusState by AppState.statusState.collectAsState()
    val notificationsState by AppState.notificationsState.collectAsState()
    val windowUiState by AppState.windowState.collectAsState()

    val initialConfig = remember { WindowConfigHelper.createInitialWindowConfig() }
    val composeWindowState = rememberWindowState(
        placement = initialConfig.placement,
        size = initialConfig.size,
        position = initialConfig.position,
    )
    var dividerPositionPx by remember { mutableStateOf(initialConfig.dividerPositionPx) }

    var showConfigDialog by remember { mutableStateOf(false) }
    var showGroupingDialog by remember { mutableStateOf(false) }
    var showNotificationsDialog by remember { mutableStateOf(false) }
    var showScannerDialog by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }

    val defaultIcon = remember { loadPainterResource("/nl/sajansen/obsscenetimer/icon-512.png") }
    val orangeIcon = remember { loadPainterResource("/nl/sajansen/obsscenetimer/icon-orange-512.png") }
    val redIcon = remember { loadPainterResource("/nl/sajansen/obsscenetimer/icon-red-512.png") }
    val currentIcon = when (timerState.timerState) {
        TimerState.EXCEEDED -> redIcon
        TimerState.APPROACHING -> orangeIcon
        TimerState.NEUTRAL -> defaultIcon
    }

    val taskbarProgress = remember { WindowsTaskbarProgress() }

    LaunchedEffect(windowUiState.isFullscreen) {
        if (windowUiState.isFullscreen && composeWindowState.placement != WindowPlacement.Fullscreen) {
            composeWindowState.placement = WindowPlacement.Fullscreen
        } else if (!windowUiState.isFullscreen && composeWindowState.placement == WindowPlacement.Fullscreen) {
            composeWindowState.placement = if (Config.mainWindowsIsMaximized) {
                WindowPlacement.Maximized
            } else {
                WindowPlacement.Floating
            }
        }
    }

    Window(
        onCloseRequest = onExitApplication,
        state = composeWindowState,
        title = windowUiState.title,
        icon = currentIcon,
        alwaysOnTop = windowUiState.alwaysOnTop,
        onPreviewKeyEvent = { event ->
            if (event.type == KeyEventType.KeyDown &&
                event.isAltPressed &&
                !event.isCtrlPressed &&
                !event.isMetaPressed &&
                event.key == Key.R &&
                !timerState.remoteSyncClientMode
            ) {
                OBSSceneTimer.reset()
                true
            } else {
                false
            }
        },
    ) {
        val awtWindow = this.window
        DisposableEffect(awtWindow) {
            AppState.setWindowCloseCallback {
                WindowConfigHelper.persistWindowState(
                    location = awtWindow.location,
                    size = awtWindow.size,
                    placement = composeWindowState.placement,
                    dividerPositionPx = dividerPositionPx,
                )
            }
            onDispose {
                AppState.setWindowCloseCallback(null)
            }
        }

        LaunchedEffect(awtWindow, timerState, statusState) {
            taskbarProgress.update(awtWindow, timerState, statusState)
        }

        MenuBar {
            Menu("Application", mnemonic = 'A') {
                Item(
                    text = "Reload scenes",
                    mnemonic = 'R',
                    shortcut = KeyShortcut(Key.R, ctrl = true, alt = true),
                    onClick = { ObsSceneProcessor.loadScenes() },
                )
                Item(
                    text = "Notifications",
                    mnemonic = 'N',
                    shortcut = KeyShortcut(Key.N, ctrl = true, alt = true),
                    onClick = { showNotificationsDialog = true },
                )
                Item(
                    text = "Settings",
                    mnemonic = 'S',
                    shortcut = KeyShortcut(Key.S, ctrl = true, alt = true),
                    onClick = { showConfigDialog = true },
                )
                Separator()
                Item(
                    text = "Toggle fullscreen",
                    mnemonic = 'F',
                    shortcut = KeyShortcut(Key.F11),
                    onClick = { AppState.toggleFullscreen() },
                )
                Item(
                    text = "Info",
                    mnemonic = 'I',
                    shortcut = KeyShortcut(Key.I, ctrl = true, alt = true),
                    onClick = { showInfoDialog = true },
                )
                Item(
                    text = "Quit",
                    mnemonic = 'Q',
                    shortcut = KeyShortcut(Key.Q, ctrl = true),
                    onClick = onExitApplication,
                )
            }

            Menu("Tools", mnemonic = 'T') {
                Item(
                    text = "Group settings",
                    mnemonic = 'G',
                    shortcut = KeyShortcut(Key.G, ctrl = true, alt = true),
                    onClick = { showGroupingDialog = true },
                )
                Item(
                    text = "Network Scanner",
                    mnemonic = 'W',
                    shortcut = KeyShortcut(Key.W, ctrl = true, alt = true),
                    onClick = { showScannerDialog = true },
                )
                Menu("Remote sync", mnemonic = 'R') {
                    Item(
                        text = "Start as server",
                        mnemonic = 'S',
                        enabled = !statusState.remoteSyncServerEnabled,
                        onClick = { RemoteSyncController.startServer() },
                    )
                    Item(
                        text = "Stop as server",
                        mnemonic = 'S',
                        enabled = statusState.remoteSyncServerEnabled,
                        onClick = { RemoteSyncController.stopServer() },
                    )
                    Item(
                        text = "Start as client",
                        mnemonic = 'C',
                        enabled = !statusState.remoteSyncClientEnabled,
                        onClick = { RemoteSyncController.startClient() },
                    )
                    Item(
                        text = "Stop as client",
                        mnemonic = 'C',
                        enabled = statusState.remoteSyncClientEnabled,
                        onClick = { RemoteSyncController.stopClient() },
                    )
                    Separator()
                    Item(
                        text = "Download HTML client",
                        onClick = { RemoteSyncController.downloadHtmlClient() },
                    )
                }
            }
        }

        AppTheme(themeName = windowUiState.themeName) {
            val appColors = LocalAppThemeColors.current
            SyncWindowThemeBackground(awtWindow)

            HorizontalSplitPane(
                dividerPositionPx = dividerPositionPx,
                onDividerPositionChanged = { dividerPositionPx = it },
                modifier = Modifier.fillMaxSize().background(appColors.background),
                leftContent = {
                    Column(modifier = Modifier.fillMaxSize()) {
                        SceneTablePanel(
                            state = scenesState,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        )
                        HorizontalDivider(color = appColors.border.copy(alpha = 0.4f))
                        OBSStatusBar(
                            statusState = statusState,
                            notificationsState = notificationsState,
                            onOpenNotifications = { showNotificationsDialog = true },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                },
                rightContent = {
                    TimerPanel(
                        state = timerState,
                        modifier = Modifier.fillMaxSize(),
                    )
                },
            )

            if (showConfigDialog) {
                ConfigDialog(onClose = { showConfigDialog = false })
            }
            if (showGroupingDialog) {
                GroupingDialog(
                    scenesState = scenesState,
                    onClose = { showGroupingDialog = false },
                )
            }
            if (showNotificationsDialog) {
                NotificationsDialog(
                    state = notificationsState,
                    onClose = { showNotificationsDialog = false },
                )
            }
            if (showScannerDialog) {
                WebsocketScannerDialog(onClose = { showScannerDialog = false })
            }
            if (showInfoDialog) {
                InfoDialog(onClose = { showInfoDialog = false })
            }
            windowUiState.updateAvailableVersion?.let { version ->
                UpdatePopupDialog(
                    version = version,
                    onClose = { AppState.dismissUpdatePopup() },
                )
            }
            notificationsState.popupNotification?.let { notification ->
                NotificationPopupDialog(
                    notification = notification,
                    onDismiss = { AppState.dismissPopupNotification() },
                )
            }
        }
    }
}
