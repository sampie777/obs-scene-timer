package nl.sajansen.obsscenetimer.gui.components

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import nl.sajansen.obsscenetimer.NotificationsUiState
import nl.sajansen.obsscenetimer.StatusUiState
import nl.sajansen.obsscenetimer.obs.OBSClientStatus
import nl.sajansen.obsscenetimer.obs.OBSConnectionStatus
import nl.sajansen.obsscenetimer.remotesync.objects.ConnectionState
import nl.sajansen.obsscenetimer.themes.AppTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class OBSStatusBarTest {

    @Test
    fun testObsStatusFormatting() {
        assertEquals("Unknown", formatObsStatusRepresentation(StatusUiState(obsConnectionStatus = OBSConnectionStatus.UNKNOWN)))
        assertEquals(
            "Connecting to localhost:4455...",
            formatObsStatusRepresentation(StatusUiState(obsConnectionStatus = OBSConnectionStatus.CONNECTING, obsHost = "localhost", obsPort = 4455)),
        )
        assertEquals("Connected", formatObsStatusRepresentation(StatusUiState(obsConnectionStatus = OBSConnectionStatus.CONNECTED)))
        assertEquals("Disconnected", formatObsStatusRepresentation(StatusUiState(obsConnectionStatus = OBSConnectionStatus.DISCONNECTED)))
        assertEquals("Connection failed!", formatObsStatusRepresentation(StatusUiState(obsConnectionStatus = OBSConnectionStatus.CONNECTION_FAILED)))
        assertEquals(
            "Loading scenes...",
            formatObsStatusRepresentation(
                StatusUiState(
                    obsConnectionStatus = OBSConnectionStatus.CONNECTED,
                    obsClientActivityStatus = OBSClientStatus.LOADING_SCENES,
                )
            ),
        )
    }

    @Test
    fun testTooltipFormatting() {
        val disconnectedTooltip = formatStatusTooltip(StatusUiState(obsConnectionStatus = OBSConnectionStatus.UNKNOWN))
        assertFalse(disconnectedTooltip.contains("Connected to"))

        val connectedTooltip = formatStatusTooltip(StatusUiState(obsConnectionStatus = OBSConnectionStatus.CONNECTED))
        assertTrue(connectedTooltip.contains("Connected to localhost:4455."))

        val remoteTooltip = formatStatusTooltip(
            StatusUiState(
                remoteSyncClientEnabled = true,
                remoteSyncClientState = ConnectionState.CONNECTED,
                remoteSyncServerHost = "10.0.0.2",
                remoteSyncServerPort = 4050,
            )
        )
        assertTrue(remoteTooltip.contains("Connected to 10.0.0.2:4050."))
    }

    @Test
    fun testStatusBarDisplaysTextUnreadBadgeAndClick() = runComposeUiTest {
        var clicked = false

        setContent {
            AppTheme {
                OBSStatusBar(
                    statusState = StatusUiState(obsConnectionStatus = OBSConnectionStatus.CONNECTED),
                    notificationsState = NotificationsUiState(unreadCount = 3),
                    onOpenNotifications = { clicked = true },
                )
            }
        }

        onNodeWithTag("obs_status_text").assertIsDisplayed().assertTextEquals("OBS: Connected")
        onNodeWithText("(3)").assertIsDisplayed()
        onNodeWithTag("notifications_button").performClick()
        assertTrue(clicked)
    }
}
