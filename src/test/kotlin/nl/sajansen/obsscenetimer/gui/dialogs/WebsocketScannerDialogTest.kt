package nl.sajansen.obsscenetimer.gui.dialogs

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.objects.websocketScanner.ScanResult
import nl.sajansen.obsscenetimer.resetConfig
import nl.sajansen.obsscenetimer.themes.AppTheme
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class WebsocketScannerDialogTest {

    @BeforeTest
    fun before() {
        resetConfig()
    }

    @Test
    fun testSaveSelectionFailsWhenNoSelection() {
        val controller = WebsocketScannerController()
        assertFalse(controller.saveSelection())
        assertTrue(controller.state.value.noSelectionError)
        assertNull(controller.state.value.selectedAddress())
    }

    @Test
    fun testUiStateSelectedAddressFormatting() {
        val uiState = WebsocketScannerUiState(
            results = listOf(ScanResult("address1", 123, true)),
            selectedIndex = 0,
        )
        assertEquals("ws://address1:123", uiState.selectedAddress())
    }

    @Test
    fun testWebsocketScannerDialogContentDisplaysResultsAndSaves() = runComposeUiTest {
        Config.obsAddress = "some address"
        var selectedIndex = -1
        var savedCalled = false
        val results = listOf(
            ScanResult("192.168.1.50", 4455, true, hostName = "obs-pc-1"),
            ScanResult("192.168.1.51", 4455, false, hostName = "obs-pc-2"),
        )

        setContent {
            AppTheme {
                WebsocketScannerDialogContent(
                    state = WebsocketScannerUiState(
                        status = "Scan finished",
                        results = results,
                        selectedIndex = 0,
                        isScanning = false,
                    ),
                    onStartScan = {},
                    onSelectRow = { selectedIndex = it },
                    onSave = { savedCalled = true },
                    onCancel = {},
                    onDismissNoSelectionError = {},
                )
            }
        }

        onNodeWithText("obs-pc-1").assertIsDisplayed()
        onNodeWithText("192.168.1.50").assertIsDisplayed()
        onNodeWithText("192.168.1.51").performClick()
        assertEquals(1, selectedIndex)

        onNodeWithText("Save").performClick()
        assertTrue(savedCalled)
    }
}
