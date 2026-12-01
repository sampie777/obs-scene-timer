package nl.sajansen.obsscenetimer.gui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.sajansen.obsscenetimer.ApplicationInfo
import nl.sajansen.obsscenetimer.themes.LocalAppThemeColors
import java.awt.Cursor
import java.nio.file.Paths

@Composable
fun InfoDialog(
    onClose: () -> Unit,
) {
    ThemedDialogWindow(
        onCloseRequest = onClose,
        size = DpSize(480.dp, 280.dp),
        title = "Information",
    ) {
        InfoDialogContent(onClose = onClose)
    }
}

@Composable
fun InfoDialogContent(onClose: () -> Unit) {
    val appColors = LocalAppThemeColors.current
    val uriHandler = LocalUriHandler.current
    val logPath = Paths.get(System.getProperty("java.io.tmpdir"), "obs-scene-timer.log").toString()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(appColors.background)
            .padding(20.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = ApplicationInfo.name,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = appColors.onSurface,
            )
            Text(
                text = "By ${ApplicationInfo.author}",
                fontSize = 14.sp,
                color = appColors.onSurface,
            )
            Text(
                text = "Version: ${ApplicationInfo.version}",
                fontSize = 14.sp,
                color = appColors.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Source code (GitHub)",
                fontSize = 14.sp,
                color = appColors.link,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier
                    .pointerHoverIcon(PointerIcon(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)))
                    .clickable { uriHandler.openUri(ApplicationInfo.url) },
            )
            Text(
                text = "Donate to ${ApplicationInfo.name}",
                fontSize = 14.sp,
                color = appColors.link,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier
                    .pointerHoverIcon(PointerIcon(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)))
                    .clickable { uriHandler.openUri(ApplicationInfo.donationUrl) },
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Application log file location: $logPath",
                fontSize = 12.sp,
                fontStyle = FontStyle.Italic,
                color = appColors.mutedText,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(onClick = onClose) {
                Text("Close")
            }
        }
    }
}
