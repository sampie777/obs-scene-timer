package nl.sajansen.obsscenetimer.gui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import nl.sajansen.obsscenetimer.NotificationsUiState
import nl.sajansen.obsscenetimer.StatusUiState
import nl.sajansen.obsscenetimer.objects.notifications.Notification
import nl.sajansen.obsscenetimer.objects.notifications.NotificationSeverity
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
        assertEquals(
            "Unknown",
            formatObsStatusRepresentation(StatusUiState(obsConnectionStatus = OBSConnectionStatus.UNKNOWN))
        )
        assertEquals(
            "Connecting to localhost:4455...",
            formatObsStatusRepresentation(
                StatusUiState(
                    obsConnectionStatus = OBSConnectionStatus.CONNECTING,
                    obsHost = "localhost",
                    obsPort = 4455
                )
            ),
        )
        assertEquals(
            "Connected",
            formatObsStatusRepresentation(StatusUiState(obsConnectionStatus = OBSConnectionStatus.CONNECTED))
        )
        assertEquals(
            "Disconnected",
            formatObsStatusRepresentation(StatusUiState(obsConnectionStatus = OBSConnectionStatus.DISCONNECTED))
        )
        assertEquals(
            "Connection failed!",
            formatObsStatusRepresentation(StatusUiState(obsConnectionStatus = OBSConnectionStatus.CONNECTION_FAILED))
        )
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

    @Test
    fun testStatusBarScrollsThroughNewUnreadNotificationsOnceAndReturnsToStatus() = runComposeUiTest {
        mainClock.autoAdvance = false

        var notificationsState by mutableStateOf(NotificationsUiState())
        var clicked = false

        setContent {
            AppTheme {
                OBSStatusBar(
                    statusState = StatusUiState(obsConnectionStatus = OBSConnectionStatus.CONNECTED),
                    notificationsState = notificationsState,
                    onOpenNotifications = { clicked = true },
                    notificationDisplayDurationMs = 1000L,
                )
            }
        }

        onNodeWithTag("obs_status_text").assertIsDisplayed()

        val first = Notification(
            message = "Disconnected from OBS",
            subject = "OBS",
            severity = NotificationSeverity.WARNING,
            id = "n1",
        )
        val second = Notification(
            message = "<strong>Config</strong> error",
            subject = "Configuration",
            severity = NotificationSeverity.ERROR,
            id = "n2",
        )
        val alreadyRead = Notification(
            message = "Old info",
            subject = "System",
            severity = NotificationSeverity.INFO,
            isRead = true,
            id = "n3",
        )

        notificationsState = NotificationsUiState(
            notifications = listOf(first, second, alreadyRead),
            unreadCount = 2,
        )

        mainClock.advanceTimeBy(400L)
        onNodeWithTag("status_notification_ticker_text", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("OBS: Disconnected from OBS")

        onNodeWithTag("status_notification_ticker").performClick()
        assertTrue(clicked)

        mainClock.advanceTimeBy(1000L)
        onNodeWithTag("status_notification_ticker_text", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("Configuration: Config error")

        mainClock.advanceTimeBy(1000L)
        onNodeWithTag("obs_status_text")
            .assertIsDisplayed()
            .assertTextEquals("OBS: Connected")

        // Ensure notifications are not shown a second time
        mainClock.advanceTimeBy(2000L)
        onNodeWithTag("obs_status_text").assertIsDisplayed()
        onNodeWithTag("status_notification_ticker").assertDoesNotExist()
    }
}
