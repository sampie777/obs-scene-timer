package nl.sajansen.obsscenetimer

import androidx.compose.ui.window.application
import getCurrentJarDirectory
import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.gui.MainWindow
import nl.sajansen.obsscenetimer.obs.OBSClient
import nl.sajansen.obsscenetimer.remotesync.client.TimerClient
import nl.sajansen.obsscenetimer.remotesync.server.TimerServer
import nl.sajansen.obsscenetimer.themes.Theme
import nl.sajansen.obsscenetimer.themes.applyMacOsApplicationAppearance
import nl.sajansen.obsscenetimer.updater.UpdateChecker
import nl.sajansen.obsscenetimer.utils.Rollbar
import nl.sajansen.obsscenetimer.utils.getAppDataDirectory
import org.slf4j.LoggerFactory
import exitApplication as performApplicationExit

fun main(args: Array<String>) {
    val logger = LoggerFactory.getLogger("Application")

    logger.info("Starting application ${ApplicationInfo.artifactId}:${ApplicationInfo.version}")
    logger.info("Executing directory: " + getCurrentJarDirectory(Config).absolutePath)
    logger.info("Application data directory: " + getAppDataDirectory().absolutePath)

    try {
        Config.enableWriteToFile(true)
        Config.load()
        Rollbar.enable(Config.enableAutomaticErrorReporting)
        Config.save()

        Theme.init()
        applyMacOsApplicationAppearance(Theme.isDark())
        AppState.refreshAll()

        if ("--clear-update-history" in args) {
            UpdateChecker().clearUpdateHistory()
        }
        UpdateChecker().checkForUpdates()

        if (Config.remoteSyncClientEnabled) {
            logger.info("Start up with remote sync client enabled")
            TimerClient.connect("ws://${Config.remoteSyncServerHost}:${Config.remoteSyncServerPort}")
        } else {
            if (Config.remoteSyncServerEnabled) {
                logger.info("Start up with remote sync server enabled")
                TimerServer.startServer()
            }

            if ("--offline" !in args) {
                OBSClient.start()
            }
        }

        application {
            MainWindow {
                performApplicationExit()
            }
        }
        performApplicationExit()
    } catch (t: Throwable) {
        logger.error("Failed to start application. ${t.localizedMessage}", t)
        Rollbar.error(t, "Failed to start application")
        t.printStackTrace()
        performApplicationExit()
    }
}