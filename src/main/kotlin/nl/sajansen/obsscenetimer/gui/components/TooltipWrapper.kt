package nl.sajansen.obsscenetimer.gui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.TooltipPlacement
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.sajansen.obsscenetimer.themes.LocalAppThemeColors

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppTooltip(
    text: String?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (text.isNullOrBlank()) {
        Box(modifier = modifier) {
            content()
        }
        return
    }

    val appColors = LocalAppThemeColors.current

    TooltipArea(
        tooltip = {
            Surface(
                modifier = Modifier
                    .shadow(4.dp, RoundedCornerShape(6.dp))
                    .border(1.dp, appColors.border, RoundedCornerShape(6.dp)),
                shape = RoundedCornerShape(6.dp),
                color = appColors.surface,
            ) {
                Text(
                    text = text,
                    color = appColors.onSurface,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                )
            }
        },
        modifier = modifier,
        delayMillis = 400,
        tooltipPlacement = TooltipPlacement.CursorPoint(offset = DpOffset(0.dp, 16.dp)),
        content = content,
    )
}
