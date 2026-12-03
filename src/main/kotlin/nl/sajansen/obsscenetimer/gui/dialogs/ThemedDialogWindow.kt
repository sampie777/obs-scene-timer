package nl.sajansen.obsscenetimer.gui.dialogs

import androidx.compose.runtime.Composable
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.window.DialogWindow
import androidx.compose.ui.window.DialogWindowScope
import androidx.compose.ui.window.rememberDialogState
import nl.sajansen.obsscenetimer.themes.SyncWindowThemeBackground
import nl.sajansen.obsscenetimer.themes.isMacOs

internal fun shouldCloseDialogKey(
    isKeyDown: Boolean,
    key: Key,
    isMetaPressed: Boolean,
    isCtrlPressed: Boolean,
    isAltPressed: Boolean,
    isShiftPressed: Boolean,
    closeOnEscape: Boolean = true,
    macOs: Boolean = isMacOs(),
): Boolean {
    if (!isKeyDown) return false
    if (closeOnEscape && key == Key.Escape) return true
    return macOs &&
        key == Key.W &&
        isMetaPressed &&
        !isCtrlPressed &&
        !isAltPressed &&
        !isShiftPressed
}

internal fun shouldCloseDialogOnKeyEvent(
    event: KeyEvent,
    closeOnEscape: Boolean = true,
    macOs: Boolean = isMacOs(),
): Boolean {
    return shouldCloseDialogKey(
        isKeyDown = event.type == KeyEventType.KeyDown,
        key = event.key,
        isMetaPressed = event.isMetaPressed,
        isCtrlPressed = event.isCtrlPressed,
        isAltPressed = event.isAltPressed,
        isShiftPressed = event.isShiftPressed,
        closeOnEscape = closeOnEscape,
        macOs = macOs,
    )
}

@Composable
fun ThemedDialogWindow(
    onCloseRequest: () -> Unit,
    title: String,
    size: DpSize,
    closeOnEscape: Boolean = true,
    content: @Composable DialogWindowScope.() -> Unit,
) {
    val dialogState = rememberDialogState(size = size)

    DialogWindow(
        onCloseRequest = onCloseRequest,
        state = dialogState,
        title = title,
        onPreviewKeyEvent = { event ->
            if (shouldCloseDialogOnKeyEvent(event, closeOnEscape = closeOnEscape)) {
                onCloseRequest()
                true
            } else {
                false
            }
        },
    ) {
        SyncWindowThemeBackground(window)
        content()
    }
}
