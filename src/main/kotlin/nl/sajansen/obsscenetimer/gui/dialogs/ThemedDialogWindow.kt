package nl.sajansen.obsscenetimer.gui.dialogs

import androidx.compose.runtime.Composable
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.window.DialogWindow
import androidx.compose.ui.window.DialogWindowScope
import androidx.compose.ui.window.rememberDialogState
import nl.sajansen.obsscenetimer.themes.SyncWindowThemeBackground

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
            if (closeOnEscape && event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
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
