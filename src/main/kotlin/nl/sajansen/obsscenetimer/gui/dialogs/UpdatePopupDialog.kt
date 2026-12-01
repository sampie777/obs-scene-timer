package nl.sajansen.obsscenetimer.gui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.sajansen.obsscenetimer.ApplicationInfo
import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.gui.components.AppTooltip
import nl.sajansen.obsscenetimer.themes.LocalAppThemeColors
import org.slf4j.LoggerFactory
import java.awt.Cursor

private val updateLogger = LoggerFactory.getLogger("UpdatePopupDialog")

@Composable
fun UpdatePopupDialog(
    version: String,
    onClose: () -> Unit,
) {
    ThemedDialogWindow(
        onCloseRequest = onClose,
        size = DpSize(500.dp, 260.dp),
        title = "New update available",
    ) {
        UpdatePopupContent(
            version = version,
            onClose = onClose,
        )
    }
}

@Composable
fun UpdatePopupContent(
    version: String,
    onClose: () -> Unit,
) {
    val appColors = LocalAppThemeColors.current
    val uriHandler = LocalUriHandler.current
    var disableFutureChecks by remember { mutableStateOf(!Config.updatesCheckForUpdates) }

    fun applyPreferenceAndClose() {
        updateLogger.info("Closing update window")
        val nextSetting = !disableFutureChecks
        if (Config.updatesCheckForUpdates != nextSetting) {
            updateLogger.info("Updating Config.updatesCheckForUpdates to $nextSetting")
        }
        Config.updatesCheckForUpdates = nextSetting
        Config.save()
        onClose()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(appColors.background)
            .padding(20.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "${ApplicationInfo.name} $version is available",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = appColors.onSurface,
            )
            Text(
                text = "A new version is available. You currently have ${ApplicationInfo.version}.",
                fontSize = 14.sp,
                color = appColors.onSurface,
            )
            Text(
                text = "Click 'Download' below to open the download webpage to get the new version.",
                fontSize = 14.sp,
                color = appColors.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Release notes",
                fontSize = 14.sp,
                color = appColors.link,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier
                    .pointerHoverIcon(PointerIcon(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)))
                    .clickable { uriHandler.openUri(ApplicationInfo.updatesInfoUrl) },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            AppTooltip(text = "This can be re-enabled in the settings screen") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { disableFutureChecks = !disableFutureChecks },
                ) {
                    Checkbox(
                        checked = disableFutureChecks,
                        onCheckedChange = { disableFutureChecks = it },
                        modifier = Modifier.testTag("update_disable_checkbox"),
                    )
                    Text(
                        text = "Don't check for future updates",
                        fontSize = 12.sp,
                        color = appColors.onSurface,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { applyPreferenceAndClose() }) {
                    Text("Skip")
                }
                AppTooltip(text = "The download website will be opened") {
                    Button(onClick = {
                        updateLogger.info("Opening update download website")
                        uriHandler.openUri(ApplicationInfo.downloadsUrl)
                        applyPreferenceAndClose()
                    }) {
                        Text("Download")
                    }
                }
            }
        }
    }
}
