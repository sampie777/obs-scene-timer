package nl.sajansen.obsscenetimer.gui.dialogs

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import nl.sajansen.obsscenetimer.objects.notifications.Notification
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
}
