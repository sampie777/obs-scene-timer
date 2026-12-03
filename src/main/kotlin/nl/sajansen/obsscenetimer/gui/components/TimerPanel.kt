package nl.sajansen.obsscenetimer.gui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import nl.sajansen.obsscenetimer.NotificationsUiState
import nl.sajansen.obsscenetimer.StatusUiState
import nl.sajansen.obsscenetimer.TimerUiState
import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.objects.OBSSceneTimer
import nl.sajansen.obsscenetimer.objects.TimerState
import nl.sajansen.obsscenetimer.remotesync.objects.ConnectionState
import nl.sajansen.obsscenetimer.themes.LocalAppThemeColors
import nl.sajansen.obsscenetimer.themes.isMacOs
import kotlin.math.max
import kotlin.time.Duration.Companion.milliseconds

internal fun formatClientStatusTooltip(statusState: StatusUiState): String {
    val hostPort = "${statusState.remoteSyncServerHost}:${statusState.remoteSyncServerPort}"
    return when (statusState.remoteSyncClientState) {
        ConnectionState.CONNECTED -> "Connected to $hostPort"
        ConnectionState.CONNECTING -> "Connecting to $hostPort..."
        ConnectionState.RECONNECTING -> "Reconnecting to $hostPort..."
        else -> "Server: $hostPort (${statusState.remoteSyncClientState.text})"
    }
}

@Composable
fun TimerPanel(
    state: TimerUiState,
    statusState: StatusUiState = StatusUiState(),
    notificationsState: NotificationsUiState = NotificationsUiState(),
    onOpenNotifications: () -> Unit = {},
    onResetTimer: () -> Unit = { OBSSceneTimer.reset() },
    modifier: Modifier = Modifier,
) {
    val appColors = LocalAppThemeColors.current
    var isFlashing by remember { mutableStateOf(false) }

    LaunchedEffect(state.flashToken) {
        if (state.flashToken > 0L) {
            isFlashing = true
            delay(Config.timerFlashDurationInMilliSeconds.toLong().coerceAtLeast(1L).milliseconds)
            isFlashing = false
        }
    }

    val effectiveState = if (isFlashing) TimerState.EXCEEDED else state.timerState

    val targetBackground = when (effectiveState) {
        TimerState.EXCEEDED -> appColors.timerExceededBackground
        TimerState.APPROACHING -> appColors.timerApproachingBackground
        TimerState.NEUTRAL -> appColors.timerNeutralBackground
    }

    val targetForeground = when (effectiveState) {
        TimerState.EXCEEDED -> appColors.timerExceededForeground
        TimerState.APPROACHING -> appColors.timerApproachingForeground
        TimerState.NEUTRAL -> appColors.timerNeutralForeground
    }

    val animatedBackground by animateColorAsState(
        targetValue = targetBackground,
        animationSpec = tween(durationMillis = 150),
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(animatedBackground)
            .padding(16.dp)
            .testTag("timer_panel"),
    ) {
        // Top bar: Media status + Scene title + Reset / Client status & notifications
        TimerHeaderRow(
            modifier = Modifier.fillMaxWidth(),
            left = {
                if (!state.remoteSyncClientMode && (state.isPaused || state.isLooping)) {
                    val mediaStatusText = listOfNotNull(
                        if (state.isPaused) "Paused" else null,
                        if (state.isLooping) "Looping" else null,
                    ).joinToString(" • ")

                    Text(
                        text = mediaStatusText,
                        fontSize = 12.sp,
                        fontStyle = FontStyle.Italic,
                        color = targetForeground,
                        modifier = Modifier.testTag("timer_media_status"),
                    )
                }
            },
            center = {
                Text(
                    text = state.sceneDisplayName,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Medium,
                    color = targetForeground,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .testTag("timer_scene_label"),
                )
            },
            right = {
                if (state.remoteSyncClientMode) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ClientStatusIndicator(
                            statusState = statusState,
                            foregroundColor = targetForeground,
                        )
                        NotificationsBellButton(
                            unreadCount = notificationsState.unreadCount,
                            onClick = onOpenNotifications,
                            defaultTint = targetForeground,
                            alertTint = if (effectiveState == TimerState.NEUTRAL) {
                                appColors.notificationAlert
                            } else {
                                targetForeground
                            },
                            textColor = targetForeground,
                        )
                    }
                } else {
                    val resetShortcutLabel = if (isMacOs()) "Option+R" else "Alt+R"
                    AppTooltip(text = "Reset timer to 0 ($resetShortcutLabel)") {
                        OutlinedButton(
                            onClick = onResetTimer,
                            modifier = Modifier.testTag("reset_timer_button"),
                        ) {
                            Text(
                                text = "Reset",
                                color = targetForeground,
                            )
                        }
                    }
                }
            },
        )

        // Center timers
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = state.elapsedClock,
                fontSize = state.countUpFontSize.coerceAtLeast(12).sp,
                fontWeight = FontWeight.Normal,
                color = targetForeground,
                textAlign = TextAlign.Center,
                style = LocalTextStyle.current.copy(lineHeight = TextUnit.Unspecified),
                modifier = Modifier.testTag("timer_up_label"),
            )

            if (state.isTimed) {
                Spacer(Modifier.height(16.dp))
                Text(
                    text = state.remainingClock,
                    fontSize = state.countDownFontSize.coerceAtLeast(12).sp,
                    fontWeight = FontWeight.Normal,
                    color = targetForeground,
                    textAlign = TextAlign.Center,
                    style = LocalTextStyle.current.copy(lineHeight = TextUnit.Unspecified),
                    modifier = Modifier.testTag("timer_down_label"),
                )
            }
        }

        // Bottom progress bar
        TimerProgressBar(
            elapsedSeconds = state.elapsedSeconds,
            maxSeconds = state.maxSeconds,
            trackColor = targetForeground,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 800.dp)
                .align(Alignment.CenterHorizontally),
        )
    }
}

@Composable
fun TimerProgressBar(
    elapsedSeconds: Long,
    maxSeconds: Long,
    trackColor: Color = Color.Black,
    modifier: Modifier = Modifier,
) {
    if (maxSeconds <= 0L) {
        Spacer(modifier = modifier.height(40.dp))
        return
    }

    val rawProgress = (elapsedSeconds.toFloat() / maxSeconds.toFloat()).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(durationMillis = 250),
    )

    Canvas(
        modifier = modifier
            .height(40.dp)
            .testTag("timer_progress_bar"),
    ) {
        val horizontalMargin = 12.dp.toPx()
        val trackHeight = 24.dp.toPx()
        val strokeWidth = 2.5.dp.toPx()
        val cursorRadius = 9.dp.toPx()

        val centerY = size.height / 2f
        val startX = horizontalMargin
        val endX = (size.width - horizontalMargin).coerceAtLeast(startX + 1f)

        // Left tick
        drawLine(
            color = trackColor,
            start = Offset(startX, centerY - trackHeight / 2f),
            end = Offset(startX, centerY + trackHeight / 2f),
            strokeWidth = strokeWidth,
        )
        // Center track
        drawLine(
            color = trackColor,
            start = Offset(startX, centerY),
            end = Offset(endX, centerY),
            strokeWidth = strokeWidth,
        )
        // Right tick
        drawLine(
            color = trackColor,
            start = Offset(endX, centerY - trackHeight / 2f),
            end = Offset(endX, centerY + trackHeight / 2f),
            strokeWidth = strokeWidth,
        )

        val cursorX = startX + animatedProgress * (endX - startX)
        drawCircle(
            color = Color.White,
            radius = cursorRadius,
            center = Offset(cursorX, centerY),
        )
        drawCircle(
            color = trackColor,
            radius = cursorRadius,
            center = Offset(cursorX, centerY),
            style = Stroke(width = strokeWidth),
        )
    }
}

@Composable
private fun TimerHeaderRow(
    modifier: Modifier = Modifier,
    left: @Composable () -> Unit,
    center: @Composable () -> Unit,
    right: @Composable () -> Unit,
) {
    Layout(
        modifier = modifier,
        content = {
            Box(contentAlignment = Alignment.CenterStart) { left() }
            Box(contentAlignment = Alignment.Center) { center() }
            Box(contentAlignment = Alignment.CenterEnd) { right() }
        },
    ) { measurables, constraints ->
        val looseConstraints = constraints.copy(minWidth = 0, minHeight = 0)
        val leftPlaceable = measurables[0].measure(looseConstraints)
        val rightPlaceable = measurables[2].measure(looseConstraints)
        val sideWidth = max(leftPlaceable.width, rightPlaceable.width)
        val centerMaxWidth = (constraints.maxWidth - sideWidth * 2).coerceAtLeast(0)
        val centerPlaceable = measurables[1].measure(
            constraints.copy(minWidth = 0, maxWidth = centerMaxWidth, minHeight = 0),
        )

        val width = constraints.maxWidth
        val height = maxOf(leftPlaceable.height, centerPlaceable.height, rightPlaceable.height)
            .coerceIn(constraints.minHeight, constraints.maxHeight)

        layout(width, height) {
            leftPlaceable.placeRelative(0, (height - leftPlaceable.height) / 2)
            centerPlaceable.placeRelative(
                (width - centerPlaceable.width) / 2,
                (height - centerPlaceable.height) / 2,
            )
            rightPlaceable.placeRelative(
                width - rightPlaceable.width,
                (height - rightPlaceable.height) / 2,
            )
        }
    }
}

@Composable
private fun ClientStatusIndicator(
    statusState: StatusUiState,
    foregroundColor: Color,
) {
    val indicatorColor = when (statusState.remoteSyncClientState) {
        ConnectionState.CONNECTED -> Color(0xFF22C55E)
        ConnectionState.CONNECTING,
        ConnectionState.RECONNECTING -> Color(0xFFF59E0B)
        ConnectionState.CONNECTION_FAILED,
        ConnectionState.DISCONNECTED,
        ConnectionState.NOT_CONNECTED -> Color(0xFFEF4444)
    }

    AppTooltip(text = formatClientStatusTooltip(statusState)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.testTag("client_connection_status"),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(indicatorColor)
                    .border(1.dp, foregroundColor.copy(alpha = 0.35f), CircleShape),
            )
            Text(
                text = statusState.remoteSyncClientState.text,
                fontSize = 12.sp,
                fontStyle = FontStyle.Italic,
                color = foregroundColor,
                maxLines = 1,
                modifier = Modifier.testTag("client_connection_status_text"),
            )
        }
    }
}
