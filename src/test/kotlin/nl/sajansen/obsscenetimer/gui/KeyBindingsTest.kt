package nl.sajansen.obsscenetimer.gui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyShortcut
import nl.sajansen.obsscenetimer.gui.dialogs.shouldCloseDialogKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KeyBindingsTest {

    @Test
    fun testMacOsMenuShortcutsUseStandardMacBindings() {
        val shortcuts = AppKeyBindings.menuShortcuts(macOs = true)

        assertEquals(KeyShortcut(Key.R, meta = true), shortcuts.reloadScenes)
        assertEquals(KeyShortcut(Key.N, meta = true), shortcuts.notifications)
        assertEquals(KeyShortcut(Key.Comma, meta = true), shortcuts.settings)
        assertEquals(KeyShortcut(Key.F, ctrl = true, meta = true), shortcuts.toggleFullscreen)
        assertEquals(KeyShortcut(Key.I, meta = true), shortcuts.info)
        assertEquals(KeyShortcut(Key.Q, meta = true), shortcuts.quit)
        assertEquals(KeyShortcut(Key.G, meta = true), shortcuts.groupSettings)
        assertEquals(KeyShortcut(Key.W, meta = true, alt = true), shortcuts.networkScanner)
    }

    @Test
    fun testNonMacMenuShortcutsKeepDefaultBindings() {
        val shortcuts = AppKeyBindings.menuShortcuts(macOs = false)

        assertEquals(KeyShortcut(Key.R, ctrl = true, alt = true), shortcuts.reloadScenes)
        assertEquals(KeyShortcut(Key.N, ctrl = true, alt = true), shortcuts.notifications)
        assertEquals(KeyShortcut(Key.S, ctrl = true, alt = true), shortcuts.settings)
        assertEquals(KeyShortcut(Key.F11), shortcuts.toggleFullscreen)
        assertEquals(KeyShortcut(Key.I, ctrl = true, alt = true), shortcuts.info)
        assertEquals(KeyShortcut(Key.Q, ctrl = true), shortcuts.quit)
        assertEquals(KeyShortcut(Key.G, ctrl = true, alt = true), shortcuts.groupSettings)
        assertEquals(KeyShortcut(Key.W, ctrl = true, alt = true), shortcuts.networkScanner)
    }

    @Test
    fun testDialogCloseKeyBindings() {
        assertTrue(
            shouldCloseDialogKey(
                isKeyDown = true,
                key = Key.Escape,
                isMetaPressed = false,
                isCtrlPressed = false,
                isAltPressed = false,
                isShiftPressed = false,
                closeOnEscape = true,
                macOs = false,
            )
        )
        assertTrue(
            shouldCloseDialogKey(
                isKeyDown = true,
                key = Key.W,
                isMetaPressed = true,
                isCtrlPressed = false,
                isAltPressed = false,
                isShiftPressed = false,
                closeOnEscape = false,
                macOs = true,
            )
        )
        assertFalse(
            shouldCloseDialogKey(
                isKeyDown = true,
                key = Key.W,
                isMetaPressed = true,
                isCtrlPressed = false,
                isAltPressed = false,
                isShiftPressed = false,
                closeOnEscape = true,
                macOs = false,
            )
        )
        assertFalse(
            shouldCloseDialogKey(
                isKeyDown = true,
                key = Key.W,
                isMetaPressed = true,
                isCtrlPressed = false,
                isAltPressed = true,
                isShiftPressed = false,
                closeOnEscape = true,
                macOs = true,
            )
        )
        assertFalse(
            shouldCloseDialogKey(
                isKeyDown = false,
                key = Key.W,
                isMetaPressed = true,
                isCtrlPressed = false,
                isAltPressed = false,
                isShiftPressed = false,
                closeOnEscape = true,
                macOs = true,
            )
        )
    }
}
