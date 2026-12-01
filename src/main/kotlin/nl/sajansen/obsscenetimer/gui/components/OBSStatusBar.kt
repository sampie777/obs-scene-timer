package nl.sajansen.obsscenetimer.gui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.sajansen.obsscenetimer.NotificationsUiState
import nl.sajansen.obsscenetimer.StatusUiState
import nl.sajansen.obsscenetimer.obs.OBSConnectionStatus
import nl.sajansen.obsscenetimer.remotesync.objects.ConnectionState
import nl.sajansen.obsscenetimer.themes.LocalAppThemeColors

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

@Composable
fun OBSStatusBar(
    statusState: StatusUiState,
    notificationsState: NotificationsUiState,
    onOpenNotifications: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val appColors = LocalAppThemeColors.current
    val statusText = formatStatusLabel(statusState)
    val tooltipText = formatStatusTooltip(statusState)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        AppTooltip(
            text = tooltipText,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
        ) {
            Text(
                text = statusText,
                fontSize = 14.sp,
                color = appColors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("obs_status_text"),
            )
        }

        val hasUnread = notificationsState.unreadCount > 0
        val bellTooltip = if (hasUnread) "New notifications available" else "No new notifications"

        AppTooltip(text = bellTooltip) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                modifier = Modifier
                    .height(32.dp)
                    .defaultMinSize(minWidth = 32.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(role = Role.Button, onClick = onOpenNotifications)
                    .padding(horizontal = 6.dp)
                    .testTag("notifications_button"),
            ) {
                Icon(
                    imageVector = if (hasUnread) Icons.Filled.NotificationsActive else Icons.Outlined.Notifications,
                    contentDescription = bellTooltip,
                    tint = if (hasUnread) appColors.notificationAlert else appColors.onSurface,
                    modifier = Modifier.size(20.dp),
                )
                if (hasUnread) {
                    Text(
                        text = "(${notificationsState.unreadCount})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = appColors.onSurface,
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
}
