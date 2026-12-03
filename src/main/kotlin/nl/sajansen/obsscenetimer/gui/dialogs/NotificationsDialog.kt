package nl.sajansen.obsscenetimer.gui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.sajansen.obsscenetimer.NotificationsUiState
import nl.sajansen.obsscenetimer.gui.components.AppTooltip
import nl.sajansen.obsscenetimer.gui.utils.AppIcons
import nl.sajansen.obsscenetimer.objects.notifications.Notification
import nl.sajansen.obsscenetimer.objects.notifications.NotificationSeverity
import nl.sajansen.obsscenetimer.objects.notifications.Notifications
import nl.sajansen.obsscenetimer.themes.LocalAppThemeColors
import java.awt.Cursor
import java.text.SimpleDateFormat

@Composable
fun NotificationsDialog(
    state: NotificationsUiState,
    onClose: () -> Unit,
) {
    ThemedDialogWindow(
        onCloseRequest = onClose,
        size = DpSize(500.dp, 540.dp),
        title = "Notifications",
    ) {
        NotificationsDialogContent(
            notifications = state.notifications,
            onMarkAsRead = { Notifications.markAsRead(it) },
            onMarkAllAsRead = { Notifications.markAllAsRead() },
            onDismiss = { Notifications.dismiss(it) },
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
    onMarkAsRead: (String) -> Unit = {},
    onMarkAllAsRead: () -> Unit = {},
    onDismiss: (String) -> Unit = {},
) {
    val appColors = LocalAppThemeColors.current
    val sortedNotifications = notifications.asReversed().sortedByDescending { it.timestamp }
    val unreadCount = sortedNotifications.count { !it.isRead }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(appColors.background)
            .padding(16.dp),
    ) {
        if (sortedNotifications.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val totalLabel = if (sortedNotifications.size == 1) "1 notification" else "${sortedNotifications.size} notifications"
                    Text(
                        text = totalLabel,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = appColors.mutedText,
                    )
                    if (unreadCount > 0) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = if (appColors.isDark) 0.22f else 0.12f))
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = "$unreadCount unread",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                if (unreadCount > 0) {
                    TextButton(
                        onClick = onMarkAllAsRead,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier
                            .height(28.dp)
                            .pointerHoverIcon(PointerIcon(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)))
                            .testTag("mark_all_read_button"),
                    ) {
                        Text(
                            text = "Mark all read",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }

        if (sortedNotifications.isEmpty()) {
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = AppIcons.Notifications,
                    contentDescription = null,
                    tint = appColors.mutedText.copy(alpha = 0.6f),
                    modifier = Modifier.size(36.dp),
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "No notifications",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = appColors.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Errors and status updates will appear here.",
                    fontSize = 12.sp,
                    color = appColors.mutedText,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(sortedNotifications, key = { it.id }) { notification ->
                    NotificationCard(
                        notification = notification,
                        onMarkAsRead = { onMarkAsRead(notification.id) },
                        onDismiss = { onDismiss(notification.id) },
                    )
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

internal fun NotificationSeverity.accentColor(isDark: Boolean): Color {
    return when (this) {
        NotificationSeverity.ERROR -> if (isDark) Color(0xFFEF5350) else Color(0xFFD32F2F)
        NotificationSeverity.WARNING -> if (isDark) Color(0xFFF59E0B) else Color(0xFFD97706)
        NotificationSeverity.INFO -> if (isDark) Color(0xFF60A5FA) else Color(0xFF2563EB)
    }
}

internal fun NotificationSeverity.icon(): ImageVector {
    return when (this) {
        NotificationSeverity.ERROR -> AppIcons.Error
        NotificationSeverity.WARNING -> AppIcons.Warning
        NotificationSeverity.INFO -> AppIcons.Info
    }
}

private data class SeverityVisuals(
    val accent: Color,
    val icon: ImageVector,
    val label: String,
)

private fun severityVisuals(severity: NotificationSeverity, isDark: Boolean): SeverityVisuals {
    return SeverityVisuals(
        accent = severity.accentColor(isDark),
        icon = severity.icon(),
        label = severity.label,
    )
}

@Composable
private fun NotificationCard(
    notification: Notification,
    onMarkAsRead: () -> Unit,
    onDismiss: () -> Unit,
) {
    val appColors = LocalAppThemeColors.current
    val visuals = severityVisuals(notification.severity, appColors.isDark)
    val isUnread = !notification.isRead

    val timeText = SimpleDateFormat("HH:mm").format(notification.timestamp)
    val fullTimestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(notification.timestamp)

    val cardShape = RoundedCornerShape(10.dp)
    val cardBackground = if (isUnread) {
        visuals.accent
            .copy(alpha = if (appColors.isDark) 0.09f else 0.05f)
            .compositeOver(appColors.surface)
    } else {
        appColors.surface.copy(alpha = if (appColors.isDark) 0.72f else 0.85f)
    }
    val cardBorderColor = if (isUnread) {
        visuals.accent.copy(alpha = 0.45f)
    } else {
        appColors.border.copy(alpha = 0.4f)
    }
    val accentStripColor = if (isUnread) {
        visuals.accent
    } else {
        appColors.border.copy(alpha = 0.35f)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(cardShape)
            .background(cardBackground)
            .border(1.dp, cardBorderColor, cardShape)
            .then(
                if (isUnread) {
                    Modifier
                        .pointerHoverIcon(PointerIcon(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)))
                        .clickable(onClick = onMarkAsRead)
                } else {
                    Modifier
                }
            )
            .testTag("notification_card_${notification.id}"),
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .fillMaxHeight()
                .background(accentStripColor),
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (notification.subject.isNotBlank()) {
                        Text(
                            text = notification.subject.uppercase(),
                            fontSize = 11.sp,
                            fontWeight = if (isUnread) FontWeight.Bold else FontWeight.Medium,
                            color = if (isUnread) appColors.onSurface else appColors.mutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (isUnread) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(visuals.accent)
                                .testTag("unread_dot_${notification.id}"),
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AppTooltip(text = fullTimestamp) {
                        Text(
                            text = timeText,
                            fontSize = 11.sp,
                            color = appColors.mutedText,
                        )
                    }

                    if (isUnread) {
                        AppTooltip(text = "Mark as read") {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .pointerHoverIcon(PointerIcon(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)))
                                    .clickable(role = Role.Button, onClick = onMarkAsRead)
                                    .testTag("mark_read_notification_${notification.id}"),
                            ) {
                                Icon(
                                    imageVector = AppIcons.Check,
                                    contentDescription = "Mark notification as read",
                                    tint = visuals.accent,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }

                    AppTooltip(text = "Dismiss") {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(22.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .pointerHoverIcon(PointerIcon(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)))
                                .clickable(role = Role.Button, onClick = onDismiss)
                                .testTag("dismiss_notification_${notification.id}"),
                        ) {
                            Icon(
                                imageVector = AppIcons.Close,
                                contentDescription = "Dismiss notification",
                                tint = appColors.mutedText,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            Text(
                text = sanitizeNotificationMessage(notification.message),
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = if (isUnread) appColors.onSurface else appColors.onSurface.copy(alpha = 0.78f),
            )
        }
    }
}

internal fun sanitizeNotificationMessage(message: String): String {
    return nl.sajansen.obsscenetimer.objects.notifications.sanitizeNotificationMessage(message)
}

@Composable
fun NotificationPopupDialog(
    notification: Notification,
    onDismiss: () -> Unit,
) {
    val appColors = LocalAppThemeColors.current

    ThemedDialogWindow(
        onCloseRequest = onDismiss,
        size = DpSize(420.dp, 220.dp),
        title = notification.subject.ifBlank { "Notification" },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(appColors.background)
                .padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = sanitizeNotificationMessage(notification.message),
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = appColors.onSurface,
                )
            }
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
