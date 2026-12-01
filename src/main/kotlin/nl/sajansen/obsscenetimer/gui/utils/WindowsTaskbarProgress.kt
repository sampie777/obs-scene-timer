package nl.sajansen.obsscenetimer.gui.utils

import nl.sajansen.obsscenetimer.StatusUiState
import nl.sajansen.obsscenetimer.TimerUiState
import nl.sajansen.obsscenetimer.objects.TimerState
import nl.sajansen.obsscenetimer.obs.OBSConnectionStatus
import nl.sajansen.obsscenetimer.remotesync.objects.ConnectionState
import org.bridj.Pointer
import org.bridj.cpp.com.COMRuntime
import org.bridj.cpp.com.shell.ITaskbarList3
import org.bridj.jawt.JAWTUtils
import org.slf4j.LoggerFactory
import java.awt.Window
import java.util.*

class WindowsTaskbarProgress {
    private val logger = LoggerFactory.getLogger(WindowsTaskbarProgress::class.java.name)

    private var taskbarList: ITaskbarList3? = null
    private var hwnd: Pointer<Int>? = null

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
        if (System.getProperty("os.name").lowercase(Locale.getDefault()).contains("win")) {
            logger.info("Creating taskbar object")
            try {
                taskbarList = COMRuntime.newInstance(ITaskbarList3::class.java)
            } catch (t: Throwable) {
                logger.warn("Could not create taskbar object for using taskbar progressbar", t)
            }
        }
    }

    fun update(window: Window, timerState: TimerUiState, statusState: StatusUiState) {
        val list = taskbarList ?: return

        if (hwnd == null) {
            try {
                val hwndVal = JAWTUtils.getNativePeerHandle(window)
                @Suppress("UNCHECKED_CAST", "DEPRECATION")
                hwnd = Pointer.pointerToAddress(hwndVal) as Pointer<Int>?
            } catch (t: Throwable) {
                logger.warn("Could not get window handle for taskbar progressbar", t)
                return
            }
        }

        try {
            val flag = getFlag(timerState, statusState)
            list.SetProgressState(hwnd, flag)

            if (flag in arrayOf(
                    ITaskbarList3.TbpFlag.TBPF_ERROR,
                    ITaskbarList3.TbpFlag.TBPF_PAUSED,
                    ITaskbarList3.TbpFlag.TBPF_NORMAL,
                )
            ) {
                list.SetProgressValue(hwnd, timerState.elapsedSeconds, timerState.maxSeconds)
            }
        } catch (t: Throwable) {
            logger.warn("Could not update taskbar progressbar", t)
        }
    }

    private fun getFlag(timerState: TimerUiState, statusState: StatusUiState): ITaskbarList3.TbpFlag {
        if (statusState.remoteSyncClientEnabled && remoteSyncIndeterminateStates.contains(statusState.remoteSyncClientState)) {
            return ITaskbarList3.TbpFlag.TBPF_INDETERMINATE
        }

        if (!statusState.remoteSyncClientEnabled && obsIndeterminateStates.contains(statusState.obsConnectionStatus)) {
            return ITaskbarList3.TbpFlag.TBPF_INDETERMINATE
        }

        if (timerState.maxSeconds == 0L) {
            return ITaskbarList3.TbpFlag.TBPF_NOPROGRESS
        }

        return when (timerState.timerState) {
            TimerState.EXCEEDED -> ITaskbarList3.TbpFlag.TBPF_ERROR
            TimerState.APPROACHING -> ITaskbarList3.TbpFlag.TBPF_PAUSED
            else -> ITaskbarList3.TbpFlag.TBPF_NORMAL
        }
    }
}
