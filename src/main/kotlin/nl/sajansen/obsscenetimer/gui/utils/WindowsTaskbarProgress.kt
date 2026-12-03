package nl.sajansen.obsscenetimer.gui.utils

import nl.sajansen.obsscenetimer.StatusUiState
import nl.sajansen.obsscenetimer.TimerUiState
import nl.sajansen.obsscenetimer.objects.TimerState
import nl.sajansen.obsscenetimer.obs.OBSConnectionStatus
import nl.sajansen.obsscenetimer.remotesync.objects.ConnectionState
import org.slf4j.LoggerFactory
import java.awt.Taskbar
import java.awt.Window
import java.util.*

class WindowsTaskbarProgress {
    private val logger = LoggerFactory.getLogger(WindowsTaskbarProgress::class.java.name)

    private var taskbar: Taskbar? = null

    private val remoteSyncIndeterminateStates = arrayOf(
        ConnectionState.CONNECTING,
        ConnectionState.RECONNECTING,
        ConnectionState.CONNECTION_FAILED,
    )
    private val obsIndeterminateStates = arrayOf(
        OBSConnectionStatus.CONNECTING,
        OBSConnectionStatus.RECONNECTING,
        OBSConnectionStatus.CONNECTION_FAILED,
    )

    init {
        if (System.getProperty("os.name").lowercase(Locale.getDefault()).contains("win") && Taskbar.isTaskbarSupported()) {
            logger.info("Creating taskbar object")
            try {
                taskbar = Taskbar.getTaskbar()
            } catch (t: Throwable) {
                logger.warn("Could not create taskbar object for using taskbar progressbar", t)
            }
        }
    }

    fun update(window: Window, timerState: TimerUiState, statusState: StatusUiState) {
        val bar = taskbar ?: return
        if (!window.isDisplayable) return

        try {
            val state = getState(timerState, statusState)
            if (bar.isSupported(Taskbar.Feature.PROGRESS_STATE_WINDOW)) {
                bar.setWindowProgressState(window, state)
            }

            if (state in arrayOf(
                    Taskbar.State.ERROR,
                    Taskbar.State.PAUSED,
                    Taskbar.State.NORMAL,
                ) && bar.isSupported(Taskbar.Feature.PROGRESS_VALUE_WINDOW) && timerState.maxSeconds > 0L
            ) {
                val progress = ((timerState.elapsedSeconds * 100.0) / timerState.maxSeconds).toInt().coerceIn(0, 100)
                bar.setWindowProgressValue(window, progress)
            }
        } catch (t: Throwable) {
            logger.warn("Could not update taskbar progressbar", t)
        }
    }

    private fun getState(timerState: TimerUiState, statusState: StatusUiState): Taskbar.State {
        if (statusState.remoteSyncClientEnabled && remoteSyncIndeterminateStates.contains(statusState.remoteSyncClientState)) {
            return Taskbar.State.INDETERMINATE
        }

        if (!statusState.remoteSyncClientEnabled && obsIndeterminateStates.contains(statusState.obsConnectionStatus)) {
            return Taskbar.State.INDETERMINATE
        }

        if (timerState.maxSeconds <= 0L) {
            return Taskbar.State.OFF
        }

        return when (timerState.timerState) {
            TimerState.EXCEEDED -> Taskbar.State.ERROR
            TimerState.APPROACHING -> Taskbar.State.PAUSED
            else -> Taskbar.State.NORMAL
        }
    }
}
