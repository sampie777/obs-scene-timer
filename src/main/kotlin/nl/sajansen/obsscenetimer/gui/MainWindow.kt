package nl.sajansen.obsscenetimer.gui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.*
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import nl.sajansen.obsscenetimer.AppState
import nl.sajansen.obsscenetimer.ApplicationInfo
import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.config.ConfigDimension
import nl.sajansen.obsscenetimer.config.ConfigPoint
import nl.sajansen.obsscenetimer.gui.components.HorizontalSplitPane
import nl.sajansen.obsscenetimer.gui.components.OBSStatusBar
import nl.sajansen.obsscenetimer.gui.components.SceneTablePanel
import nl.sajansen.obsscenetimer.gui.components.TimerPanel
import nl.sajansen.obsscenetimer.gui.dialogs.*
import nl.sajansen.obsscenetimer.gui.utils.WindowsTaskbarProgress
import nl.sajansen.obsscenetimer.gui.utils.loadBufferedImageResource
import nl.sajansen.obsscenetimer.gui.utils.setTaskbarIconImage
import nl.sajansen.obsscenetimer.objects.OBSSceneTimer
import nl.sajansen.obsscenetimer.objects.TimerState
import nl.sajansen.obsscenetimer.objects.notifications.NotificationSeverity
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
import kotlin.math.max
import exitApplication as performApplicationExit

data class InitialWindowConfig(
    val size: DpSize,
    val position: WindowPosition,
    val placement: WindowPlacement,
    val dividerPositionDp: Int,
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
                dividerPositionDp = if (Config.mainPanelDividerLocation > 0) Config.mainPanelDividerLocation else 370,
            )
        } else {
            InitialWindowConfig(
                size = DpSize(900.dp, 600.dp),
                position = WindowPosition.Aligned(Alignment.Center),
                placement = WindowPlacement.Floating,
                dividerPositionDp = 370,
            )
        }
    }

    fun persistWindowState(
        location: ConfigPoint,
        size: ConfigDimension,
        placement: WindowPlacement,
        dividerPositionDp: Int,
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
        Config.mainPanelDividerLocation = dividerPositionDp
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
        Config.save()

        TimerServer.startServer()
        AppState.refreshRemoteSync()

        if (!OBSClient.isRunning()) {
            OBSClient.restart()
        }
    }

    fun stopServer() {
        logger.info("Disabling remote sync server")
        Config.remoteSyncServerEnabled = false
        Config.save()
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
        Config.save()

        OBSSceneTimer.stop()
        OBSClient.stop(true)

        val connectBlock = {
            if (Config.remoteSyncClientEnabled) {
                TimerClient.connect("ws://${Config.remoteSyncServerHost}:${Config.remoteSyncServerPort}")
            }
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
                severity = NotificationSeverity.ERROR,
            )
        }

        AppState.refreshRemoteSync()
    }

    fun stopClient() {
        logger.info("Disabling remote sync client")
        Config.remoteSyncClientEnabled = false
        Config.save()
        TimerClient.disconnect()
        AppState.refreshRemoteSync()
        OBSClient.restart()
    }

    fun openWebOverlay() {
        val url = "http://localhost:${TimerServer.boundPort()}"
        logger.info("Opening web overlay at $url")
        openWebURL(url, "Open web overlay")
    }

    fun downloadHtmlClient() {
        logger.info("Opening HTML remote sync client")
        openWebURL(ApplicationInfo.downloadsUrl, "Download remote client")
    }
}

@Composable
fun MainWindow(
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
    var dividerPositionDp by remember { mutableStateOf(initialConfig.dividerPositionDp) }

    var showConfigDialog by remember { mutableStateOf(false) }
    var showGroupingDialog by remember { mutableStateOf(false) }
    var showAutoAdvanceDialog by remember { mutableStateOf(false) }
    var showNotificationsDialog by remember { mutableStateOf(false) }
    var showScannerDialog by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }

    val shortcuts = remember { AppKeyBindings.menuShortcuts() }
    val currentOnExitApplication by rememberUpdatedState(onExitApplication)
    DisposableEffect(Unit) {
        val unregister = MacOsDesktopHandlers.register(
            onOpenSettings = { showConfigDialog = true },
            onOpenInfo = { showInfoDialog = true },
            onQuit = { currentOnExitApplication() },
        )
        onDispose {
            unregister()
        }
    }

    val defaultIconImage = remember { loadBufferedImageResource("/nl/sajansen/obsscenetimer/icon-512.png") }
    val orangeIconImage = remember { loadBufferedImageResource("/nl/sajansen/obsscenetimer/icon-orange-512.png") }
    val redIconImage = remember { loadBufferedImageResource("/nl/sajansen/obsscenetimer/icon-red-512.png") }
    val defaultIcon = remember(defaultIconImage) { defaultIconImage?.let { BitmapPainter(it.toComposeImageBitmap()) } }
    val orangeIcon = remember(orangeIconImage) { orangeIconImage?.let { BitmapPainter(it.toComposeImageBitmap()) } }
    val redIcon = remember(redIconImage) { redIconImage?.let { BitmapPainter(it.toComposeImageBitmap()) } }
    val currentIconImage = when (timerState.timerState) {
        TimerState.EXCEEDED -> redIconImage
        TimerState.APPROACHING -> orangeIconImage
        TimerState.NEUTRAL -> defaultIconImage
    }
    val currentIcon = when (timerState.timerState) {
        TimerState.EXCEEDED -> redIcon
        TimerState.APPROACHING -> orangeIcon
        TimerState.NEUTRAL -> defaultIcon
    }

    LaunchedEffect(currentIconImage) {
        setTaskbarIconImage(currentIconImage)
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
                    location = ConfigPoint(awtWindow.x, awtWindow.y),
                    size = ConfigDimension(awtWindow.width, awtWindow.height),
                    placement = composeWindowState.placement,
                    dividerPositionDp = dividerPositionDp,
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
                    shortcut = shortcuts.reloadScenes,
                    onClick = { ObsSceneProcessor.loadScenes() },
                )
                Item(
                    text = "Notifications",
                    mnemonic = 'N',
                    shortcut = shortcuts.notifications,
                    onClick = { showNotificationsDialog = true },
                )
                Item(
                    text = "Settings",
                    mnemonic = 'S',
                    shortcut = shortcuts.settings,
                    onClick = { showConfigDialog = true },
                )
                Separator()
                Item(
                    text = "Toggle fullscreen",
                    mnemonic = 'F',
                    shortcut = shortcuts.toggleFullscreen,
                    onClick = { AppState.toggleFullscreen() },
                )
                Item(
                    text = "Info",
                    mnemonic = 'I',
                    shortcut = shortcuts.info,
                    onClick = { showInfoDialog = true },
                )
                Item(
                    text = "Quit",
                    mnemonic = 'Q',
                    shortcut = shortcuts.quit,
                    onClick = onExitApplication,
                )
            }

            Menu("Tools", mnemonic = 'T') {
                Item(
                    text = "Group settings",
                    mnemonic = 'G',
                    shortcut = shortcuts.groupSettings,
                    onClick = { showGroupingDialog = true },
                )
                Item(
                    text = "Auto-advance settings",
                    mnemonic = 'A',
                    onClick = { showAutoAdvanceDialog = true },
                )
                Item(
                    text = "Network Scanner",
                    mnemonic = 'W',
                    shortcut = shortcuts.networkScanner,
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
                        text = "Open web overlay",
                        enabled = statusState.remoteSyncServerEnabled,
                        onClick = { RemoteSyncController.openWebOverlay() },
                    )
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

            if (statusState.remoteSyncClientEnabled) {
                TimerPanel(
                    state = timerState,
                    statusState = statusState,
                    notificationsState = notificationsState,
                    onOpenNotifications = { showNotificationsDialog = true },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                HorizontalSplitPane(
                    dividerPositionDp = dividerPositionDp,
                    onDividerPositionChanged = { dividerPositionDp = it },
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
            }

            if (showConfigDialog) {
                ConfigDialog(onClose = { showConfigDialog = false })
            }
            if (showGroupingDialog) {
                GroupingDialog(
                    scenesState = scenesState,
                    onClose = { showGroupingDialog = false },
                )
            }
            if (showAutoAdvanceDialog) {
                AutoAdvanceDialog(
                    scenesState = scenesState,
                    onClose = { showAutoAdvanceDialog = false },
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
