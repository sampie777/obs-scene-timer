package nl.sajansen.obsscenetimer.gui.dialogs

import androidx.compose.ui.test.*
import nl.sajansen.obsscenetimer.objects.notifications.Notification
import nl.sajansen.obsscenetimer.objects.notifications.NotificationSeverity
import nl.sajansen.obsscenetimer.themes.AppTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class NotificationsDialogTest {

    @Test
    fun testSanitizeNotificationMessageStripsHtmlTags() {
        val raw = "Failed to load key: <strong>obsHost</strong>.<br/>Check <i>file</i>."
        assertEquals("Failed to load key: obsHost.\nCheck file.", sanitizeNotificationMessage(raw))
    }

    @Test
    fun testNotificationsDialogEmptyAndClearActions() = runComposeUiTest {
        var cleared = false
        var closed = false

        setContent {
            AppTheme {
                NotificationsDialogContent(
                    notifications = listOf(
                        Notification("<strong>Hello</strong>", "TestSubject"),
                    ),
                    onClear = { cleared = true },
                    onClose = { closed = true },
                )
            }
        }

        onNodeWithText("TESTSUBJECT").assertIsDisplayed()
        onNodeWithText("Hello").assertIsDisplayed()

        onNodeWithText("Clear").performClick()
        assertTrue(cleared)

        onNodeWithText("Close").performClick()
        assertTrue(closed)
    }

    @Test
    fun testNotificationsDialogDisplaysEmptyPlaceholder() = runComposeUiTest {
        setContent {
            AppTheme {
                NotificationsDialogContent(
                    notifications = emptyList(),
                    onClear = {},
                    onClose = {},
                )
            }
        }

        onNodeWithText("No notifications").assertIsDisplayed()
    }

    @Test
    fun testNotificationsDialogSeverityBadgesReadActionsAndDismiss() = runComposeUiTest {
        val unreadWarning = Notification(
            message = "Connection lost",
            subject = "OBS",
            severity = NotificationSeverity.WARNING,
            isRead = false,
            id = "warn-1",
        )
        val readError = Notification(
            message = "Failed to save config",
            subject = "Configuration",
            severity = NotificationSeverity.ERROR,
            isRead = true,
            id = "err-1",
        )

        val markedReadIds = mutableListOf<String>()
        val dismissedIds = mutableListOf<String>()
        var markedAllRead = false

        setContent {
            AppTheme {
                NotificationsDialogContent(
                    notifications = listOf(unreadWarning, readError),
                    onClear = {},
                    onClose = {},
                    onMarkAsRead = { markedReadIds.add(it) },
                    onMarkAllAsRead = { markedAllRead = true },
                    onDismiss = { dismissedIds.add(it) },
                )
            }
        }

        onNodeWithText("1 unread").assertIsDisplayed()

        onNodeWithTag("unread_dot_warn-1", useUnmergedTree = true).assertIsDisplayed()
        onNodeWithTag("unread_dot_err-1", useUnmergedTree = true).assertDoesNotExist()
        onNodeWithTag("mark_read_notification_warn-1").assertIsDisplayed()
        onNodeWithTag("mark_read_notification_err-1").assertDoesNotExist()

        onNodeWithTag("mark_read_notification_warn-1").performClick()
        assertEquals(listOf("warn-1"), markedReadIds)

        onNodeWithTag("mark_all_read_button").performClick()
        assertTrue(markedAllRead)

        onNodeWithTag("dismiss_notification_err-1").performClick()
        assertEquals(listOf("err-1"), dismissedIds)
    }
}
