package nl.sajansen.obsscenetimer.gui.utils

import org.slf4j.LoggerFactory
import java.awt.KeyEventDispatcher
import java.awt.KeyboardFocusManager
import java.awt.Window
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import javax.swing.JDialog
import javax.swing.KeyStroke
import javax.swing.WindowConstants

class DefaultDialogKeyDispatcher(private val frame: Window) : KeyEventDispatcher {

    private val logger = LoggerFactory.getLogger(DefaultDialogKeyDispatcher::class.java.name)

    private val keyEvents = HashMap<Int, (e: KeyEvent) -> Unit>()
    private val keyStrokes = HashMap<KeyStroke, (e: KeyEvent) -> Unit>()

    init {
        if (frame is JDialog && frame.defaultCloseOperation == WindowConstants.HIDE_ON_CLOSE) {
            frame.defaultCloseOperation = WindowConstants.DISPOSE_ON_CLOSE
        }

        frame.addWindowListener(object : WindowAdapter() {
            override fun windowClosed(e: WindowEvent) {
                unregister()
                frame.removeWindowListener(this)
            }
        })

        keyEvents[KeyEvent.VK_ESCAPE] = {
            closeWindow()
        }

        keyStrokes[KeyStroke.getKeyStroke(KeyEvent.VK_W, InputEvent.CTRL_MASK)] = {
            closeWindow()
        }
    }

    private fun unregister() {
        KeyboardFocusManager
            .getCurrentKeyboardFocusManager()
            .removeKeyEventDispatcher(this)
    }

    private fun closeWindow() {
        frame.dispose()
        unregister()
    }

    override fun dispatchKeyEvent(keyEvent: KeyEvent): Boolean {
        if (keyEvent.id != KeyEvent.KEY_PRESSED) {
            return false
        }

        val callback = if (keyEvent.modifiers == 0) {
            keyEvents[keyEvent.keyCode]
        } else {
            getKeyStroke(keyEvent)
        }

        if (callback == null) {
            return false
        }

        logger.info("Executing keystroke for keyevent: $keyEvent")

        try {
            callback.invoke(keyEvent)
        } catch (e: Exception) {
            logger.warn("Failed to execute keystroke: ${keyEvent.keyCode}")
            e.printStackTrace()
        } finally {
            return false
        }
    }

    private fun getKeyStroke(keyEvent: KeyEvent): ((KeyEvent) -> Unit)? {
        val key = keyStrokes.keys
            .find {
                // Mask modifier with 63 (in bits) to discard all higher up key DOWN_MASKS,
                // because the normal MASK is sufficient
                it.keyCode == keyEvent.keyCode && it.modifiers.and(63) == keyEvent.modifiers
            } ?: return null
        return keyStrokes[key]
    }
}