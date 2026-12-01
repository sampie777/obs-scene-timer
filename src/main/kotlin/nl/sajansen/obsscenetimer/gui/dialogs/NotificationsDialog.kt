package nl.sajansen.obsscenetimer.gui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.sajansen.obsscenetimer.NotificationsUiState
import nl.sajansen.obsscenetimer.objects.notifications.Notification
import nl.sajansen.obsscenetimer.objects.notifications.Notifications
import nl.sajansen.obsscenetimer.themes.LocalAppThemeColors
import java.text.SimpleDateFormat

@Composable
fun NotificationsDialog(
    state: NotificationsUiState,
    onClose: () -> Unit,
) {
    LaunchedEffect(Unit) {
        Notifications.markAllAsRead()
    }

    ThemedDialogWindow(
        onCloseRequest = onClose,
        size = DpSize(460.dp, 520.dp),
        title = "Notifications",
    ) {
        NotificationsDialogContent(
            notifications = state.notifications,
            onClear = { Notifications.clear() },
            onClose = onClose,
        )
    }
}

@Composable
fun NotificationsDialogContent(
    notifications: List<Notification>,
    onClear: () -> Unit,
    onClose: () -> Unit,
) {
    val appColors = LocalAppThemeColors.current
    val sortedNotifications = notifications.sortedByDescending { it.timestamp }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(appColors.background)
            .padding(16.dp),
    ) {
        if (sortedNotifications.isEmpty()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No notifications",
                    fontSize = 15.sp,
                    color = appColors.mutedText,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(sortedNotifications) { notification ->
                    NotificationCard(notification)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = appColors.border.copy(alpha = 0.4f))
        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (sortedNotifications.isNotEmpty()) {
                OutlinedButton(onClick = onClear) {
                    Text("Clear")
                }
                Spacer(Modifier.width(10.dp))
            }
            Button(onClick = onClose) {
                Text("Close")
            }
        }
    }
}

@Composable
private fun NotificationCard(notification: Notification) {
    val appColors = LocalAppThemeColors.current
    val timeText = SimpleDateFormat("HH:mm").format(notification.timestamp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(appColors.surface)
            .border(1.dp, appColors.border.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
            .padding(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = notification.subject.uppercase(),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = appColors.mutedText,
            )
            Text(
                text = timeText,
                fontSize = 11.sp,
                color = appColors.mutedText,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = sanitizeNotificationMessage(notification.message),
            fontSize = 14.sp,
            color = appColors.onSurface,
        )
    }
}

private val brTagRegex = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
private val htmlTagRegex = Regex("<[^>]*>")

internal fun sanitizeNotificationMessage(message: String): String {
    return message
        .replace(brTagRegex, "\n")
        .replace(htmlTagRegex, "")
}

@Composable
fun NotificationPopupDialog(
    notification: Notification,
    onDismiss: () -> Unit,
) {
    val appColors = LocalAppThemeColors.current

    ThemedDialogWindow(
        onCloseRequest = onDismiss,
        size = DpSize(400.dp, 200.dp),
        title = notification.subject.ifBlank { "Notification" },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(appColors.background)
                .padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = sanitizeNotificationMessage(notification.message),
                fontSize = 14.sp,
                color = appColors.onSurface,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                Button(onClick = onDismiss) {
                    Text("OK")
                }
            }
        }
    }
}
