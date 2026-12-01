package nl.sajansen.obsscenetimer.gui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import nl.sajansen.obsscenetimer.themes.LocalAppThemeColors
import java.awt.Cursor
import kotlin.math.roundToInt

@Composable
fun HorizontalSplitPane(
    dividerPositionPx: Int,
    onDividerPositionChanged: (Int) -> Unit,
    minLeftWidth: Dp = 180.dp,
    minRightWidth: Dp = 200.dp,
    modifier: Modifier = Modifier,
    leftContent: @Composable () -> Unit,
    rightContent: @Composable () -> Unit,
) {
    val appColors = LocalAppThemeColors.current
    val density = LocalDensity.current
    var totalWidthPx by remember { mutableStateOf(900) }

    val minLeftPx = with(density) { minLeftWidth.toPx() }
    val minRightPx = with(density) { minRightWidth.toPx() }
    val dividerWidthDp = 6.dp
    val dividerWidthPx = with(density) { dividerWidthDp.toPx() }

    val maxLeftPx = (totalWidthPx - minRightPx - dividerWidthPx).coerceAtLeast(minLeftPx)
    val clampedLeftPx = dividerPositionPx.toFloat().coerceIn(minLeftPx, maxLeftPx)
    val leftWidthDp = with(density) { clampedLeftPx.toDp() }

    val currentClampedLeftPx by rememberUpdatedState(clampedLeftPx)
    val currentMinLeftPx by rememberUpdatedState(minLeftPx)
    val currentMaxLeftPx by rememberUpdatedState(maxLeftPx)
    val currentOnDividerPositionChanged by rememberUpdatedState(onDividerPositionChanged)
    var dividerCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    Row(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                if (size.width > 0) {
                    totalWidthPx = size.width
                }
            },
    ) {
        Box(
            modifier = Modifier
                .width(leftWidthDp)
                .fillMaxHeight(),
        ) {
            leftContent()
        }

        Box(
            modifier = Modifier
                .width(dividerWidthDp)
                .fillMaxHeight()
                .background(appColors.border.copy(alpha = 0.35f))
                .onGloballyPositioned { dividerCoords = it }
                .pointerHoverIcon(PointerIcon(Cursor.getPredefinedCursor(Cursor.E_RESIZE_CURSOR)))
                .pointerInput(Unit) {
                    var dragStartPointerRootX: Float? = null
                    var dragStartDividerPx = 0f
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            dragStartDividerPx = currentClampedLeftPx
                            dragStartPointerRootX = dividerCoords
                                ?.takeIf { it.isAttached }
                                ?.localToRoot(startOffset)
                                ?.x
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val coords = dividerCoords?.takeIf { it.isAttached }
                            val startRootX = dragStartPointerRootX
                            val updated = if (coords != null && startRootX != null) {
                                val currentRootX = coords.localToRoot(change.position).x
                                dragStartDividerPx + (currentRootX - startRootX)
                            } else {
                                currentClampedLeftPx + dragAmount.x
                            }
                            currentOnDividerPositionChanged(
                                updated.coerceIn(currentMinLeftPx, currentMaxLeftPx).roundToInt(),
                            )
                        },
                    )
                },
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
            rightContent()
        }
    }
}
