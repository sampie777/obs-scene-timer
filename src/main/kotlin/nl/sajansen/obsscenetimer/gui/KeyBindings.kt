package nl.sajansen.obsscenetimer.gui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyShortcut
import nl.sajansen.obsscenetimer.themes.isMacOs
import java.awt.Desktop
import javax.swing.SwingUtilities

data class AppMenuShortcuts(
    val reloadScenes: KeyShortcut,
    val notifications: KeyShortcut,
    val settings: KeyShortcut,
    val toggleFullscreen: KeyShortcut,
    val info: KeyShortcut,
    val quit: KeyShortcut,
    val groupSettings: KeyShortcut,
    val networkScanner: KeyShortcut,
)

object AppKeyBindings {
    fun menuShortcuts(macOs: Boolean = isMacOs()): AppMenuShortcuts {
        if (macOs) {
            return AppMenuShortcuts(
                reloadScenes = KeyShortcut(Key.R, meta = true),
                notifications = KeyShortcut(Key.N, meta = true),
                settings = KeyShortcut(Key.Comma, meta = true),
                toggleFullscreen = KeyShortcut(Key.F, ctrl = true, meta = true),
                info = KeyShortcut(Key.I, meta = true),
                quit = KeyShortcut(Key.Q, meta = true),
                groupSettings = KeyShortcut(Key.G, meta = true),
                networkScanner = KeyShortcut(Key.W, meta = true, alt = true),
            )
        }

        return AppMenuShortcuts(
            reloadScenes = KeyShortcut(Key.R, ctrl = true, alt = true),
            notifications = KeyShortcut(Key.N, ctrl = true, alt = true),
            settings = KeyShortcut(Key.S, ctrl = true, alt = true),
            toggleFullscreen = KeyShortcut(Key.F11),
            info = KeyShortcut(Key.I, ctrl = true, alt = true),
            quit = KeyShortcut(Key.Q, ctrl = true),
            groupSettings = KeyShortcut(Key.G, ctrl = true, alt = true),
            networkScanner = KeyShortcut(Key.W, ctrl = true, alt = true),
        )
    }
}

object MacOsDesktopHandlers {
    fun register(
        onOpenSettings: () -> Unit,
        onOpenInfo: () -> Unit,
        onQuit: () -> Unit,
    ): () -> Unit {
        if (!isMacOs()) return {}

        return try {
            if (!Desktop.isDesktopSupported()) return {}
            val desktop = Desktop.getDesktop()

            if (desktop.isSupported(Desktop.Action.APP_PREFERENCES)) {
                desktop.setPreferencesHandler {
                    SwingUtilities.invokeLater { onOpenSettings() }
                }
            }
            if (desktop.isSupported(Desktop.Action.APP_ABOUT)) {
                desktop.setAboutHandler {
                    SwingUtilities.invokeLater { onOpenInfo() }
                }
            }
            if (desktop.isSupported(Desktop.Action.APP_QUIT_HANDLER)) {
                desktop.setQuitHandler { _, response ->
                    onQuit()
                    response.performQuit()
                }
            }

            {
                try {
                    if (desktop.isSupported(Desktop.Action.APP_PREFERENCES)) {
                        desktop.setPreferencesHandler(null)
                    }
                    if (desktop.isSupported(Desktop.Action.APP_ABOUT)) {
                        desktop.setAboutHandler(null)
                    }
                    if (desktop.isSupported(Desktop.Action.APP_QUIT_HANDLER)) {
                        desktop.setQuitHandler(null)
                    }
                } catch (_: Throwable) {
                }
            }
        } catch (_: Throwable) {
            {}
        }
    }
}
