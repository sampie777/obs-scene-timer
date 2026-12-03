package nl.sajansen.obsscenetimer.gui.components

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import nl.sajansen.obsscenetimer.NotificationsUiState
import nl.sajansen.obsscenetimer.StatusUiState
import nl.sajansen.obsscenetimer.gui.dialogs.accentColor
import nl.sajansen.obsscenetimer.gui.dialogs.icon
import nl.sajansen.obsscenetimer.gui.utils.AppIcons
import nl.sajansen.obsscenetimer.objects.notifications.Notification
import nl.sajansen.obsscenetimer.objects.notifications.sanitizeNotificationMessage
import nl.sajansen.obsscenetimer.obs.OBSConnectionStatus
import nl.sajansen.obsscenetimer.remotesync.objects.ConnectionState
import nl.sajansen.obsscenetimer.themes.LocalAppThemeColors
import java.awt.Cursor

private const val NOTIFICATION_TICKER_DURATION_MS = 3500L

fun formatObsStatusRepresentation(state: StatusUiState): String {
    if (state.obsClientActivityStatus != null) {
        return state.obsClientActivityStatus.status
    }
    if (state.obsConnectionStatus == OBSConnectionStatus.CONNECTING) {
        return "Connecting to ${state.obsHost}:${state.obsPort}..."
    }
    return state.obsConnectionStatus.status
}

fun formatRemoteSyncStatusRepresentation(state: StatusUiState): String {
    if (state.remoteSyncClientState == ConnectionState.CONNECTING) {
        return "Connecting to ${state.remoteSyncServerHost}:${state.remoteSyncServerPort}..."
    }
    return state.remoteSyncClientState.text
}

fun formatStatusLabel(state: StatusUiState): String {
    return if (state.remoteSyncClientEnabled) {
        "Remote sync: ${formatRemoteSyncStatusRepresentation(state)}"
    } else {
        "OBS: ${formatObsStatusRepresentation(state)}"
    }
}

fun formatStatusTooltip(state: StatusUiState): String {
    val settingsLine = "Settings file: ${state.settingsFilePath}"
    return if (state.remoteSyncClientEnabled) {
        if (state.remoteSyncClientState == ConnectionState.CONNECTED) {
            "Connected to ${state.remoteSyncServerHost}:${state.remoteSyncServerPort}.\n$settingsLine"
        } else {
            settingsLine
        }
    } else {
        if (state.obsConnectionStatus == OBSConnectionStatus.CONNECTED) {
            "Connected to ${state.obsHost}:${state.obsPort}.\n$settingsLine"
        } else {
            settingsLine
        }
    }
}

internal fun formatNotificationTickerText(notification: Notification): String {
    val body = sanitizeNotificationMessage(notification.message)
        .replace('\r', ' ')
        .replace('\n', ' ')
        .trim()
    return if (notification.subject.isNotBlank()) {
        "${notification.subject}: $body"
    } else {
        body
    }
}

@Composable
fun OBSStatusBar(
    statusState: StatusUiState,
    notificationsState: NotificationsUiState,
    onOpenNotifications: () -> Unit,
    modifier: Modifier = Modifier,
    notificationDisplayDurationMs: Long = NOTIFICATION_TICKER_DURATION_MS,
) {
    val appColors = LocalAppThemeColors.current
    val statusText = formatStatusLabel(statusState)
    val tooltipText = formatStatusTooltip(statusState)

    val seenNotificationIds = remember { mutableSetOf<String>() }
    val pendingNotifications = remember { mutableStateListOf<Notification>() }
    var activeNotification by remember { mutableStateOf<Notification?>(null) }

    LaunchedEffect(notificationsState.notifications) {
        val unreadIds = notificationsState.notifications
            .asSequence()
            .filter { !it.isRead }
            .map { it.id }
            .toHashSet()

        notificationsState.notifications.forEach { notification ->
            if (!notification.isRead && seenNotificationIds.add(notification.id)) {
                pendingNotifications.add(notification)
            }
        }

        pendingNotifications.removeAll { it.id !in unreadIds }

        val currentActive = activeNotification
        if (currentActive != null && currentActive.id !in unreadIds) {
            activeNotification = null
        }

        if (activeNotification == null && pendingNotifications.isNotEmpty()) {
            activeNotification = pendingNotifications.removeAt(0)
        }
    }

    LaunchedEffect(activeNotification?.id) {
        if (activeNotification == null) return@LaunchedEffect
        delay(notificationDisplayDurationMs)
        activeNotification = if (pendingNotifications.isNotEmpty()) {
            pendingNotifications.removeAt(0)
        } else {
            null
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        AnimatedContent(
            targetState = activeNotification,
            transitionSpec = {
                (slideInVertically(animationSpec = tween(260)) { height -> height } + fadeIn(tween(200)))
                    .togetherWith(
                        slideOutVertically(animationSpec = tween(260)) { height -> -height } + fadeOut(tween(180))
                    )
                    .using(SizeTransform(clip = true))
            },
            contentKey = { it?.id ?: "__status__" },
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
                .clipToBounds(),
        ) { currentNotification ->
            if (currentNotification == null) {
                AppTooltip(text = tooltipText) {
                    Text(
                        text = statusText,
                        fontSize = 14.sp,
                        color = appColors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("obs_status_text"),
                    )
                }
            } else {
                val tickerText = formatNotificationTickerText(currentNotification)
                val accentColor = currentNotification.severity.accentColor(appColors.isDark)
                AppTooltip(text = sanitizeNotificationMessage(currentNotification.message)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .pointerHoverIcon(PointerIcon(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)))
                            .clickable(role = Role.Button, onClick = onOpenNotifications)
                            .padding(vertical = 2.dp)
                            .testTag("status_notification_ticker"),
                    ) {
                        Icon(
                            imageVector = currentNotification.severity.icon(),
                            contentDescription = currentNotification.severity.label,
                            tint = accentColor,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = tickerText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = appColors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("status_notification_ticker_text"),
                        )
                    }
                }
            }
        }

        NotificationsBellButton(
            unreadCount = notificationsState.unreadCount,
            onClick = onOpenNotifications,
        )
    }
}

@Composable
internal fun NotificationsBellButton(
    unreadCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    defaultTint: androidx.compose.ui.graphics.Color? = null,
    alertTint: androidx.compose.ui.graphics.Color? = null,
    textColor: androidx.compose.ui.graphics.Color? = null,
) {
    val appColors = LocalAppThemeColors.current
    val hasUnread = unreadCount > 0
    val bellTooltip = if (hasUnread) "New notifications available" else "No new notifications"
    val resolvedDefaultTint = defaultTint ?: appColors.onSurface
    val resolvedAlertTint = alertTint ?: appColors.notificationAlert
    val resolvedTextColor = textColor ?: appColors.onSurface

    AppTooltip(text = bellTooltip) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            modifier = modifier
                .height(32.dp)
                .defaultMinSize(minWidth = 32.dp)
                .clip(RoundedCornerShape(16.dp))
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 6.dp)
                .testTag("notifications_button"),
        ) {
            Icon(
                imageVector = if (hasUnread) AppIcons.NotificationsActive else AppIcons.Notifications,
                contentDescription = bellTooltip,
                tint = if (hasUnread) resolvedAlertTint else resolvedDefaultTint,
                modifier = Modifier.size(20.dp),
            )
            if (hasUnread) {
                Text(
                    text = "($unreadCount)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = resolvedTextColor,
                    style = LocalTextStyle.current.copy(
                        lineHeight = 12.sp,
                        lineHeightStyle = LineHeightStyle(
                            alignment = LineHeightStyle.Alignment.Center,
                            trim = LineHeightStyle.Trim.Both,
                        ),
                    ),
                )
            }
        }
    }
}
