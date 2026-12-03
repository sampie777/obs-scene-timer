package nl.sajansen.obsscenetimer.gui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.sajansen.obsscenetimer.AppState
import nl.sajansen.obsscenetimer.ScenesUiState
import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.gui.components.AppTooltip
import nl.sajansen.obsscenetimer.obs.OBSState
import nl.sajansen.obsscenetimer.themes.LocalAppThemeColors
import org.slf4j.LoggerFactory
import kotlin.math.min

private val groupingLogger = LoggerFactory.getLogger("GroupingDialog")

@Composable
fun GroupingDialog(
    scenesState: ScenesUiState,
    onClose: () -> Unit,
) {
    val closeWithSave = {
        Config.save()
        onClose()
    }

    ThemedDialogWindow(
        onCloseRequest = closeWithSave,
        size = DpSize(640.dp, 460.dp),
        title = "Group Settings",
    ) {
        GroupingDialogContent(
            scenesState = scenesState,
            onClearAll = {
                groupingLogger.info("Clear all grouping")
                OBSState.scenes.forEach { it.removeFromAllGroups() }
                AppState.refreshGroups()
                Config.save()
            },
            onDone = {
                groupingLogger.info("Closing grouping configuration window")
                closeWithSave()
            },
        )
    }
}

@Composable
fun GroupingDialogContent(
    scenesState: ScenesUiState,
    onClearAll: () -> Unit,
    onDone: () -> Unit,
) {
    val appColors = LocalAppThemeColors.current
    val scenes = scenesState.scenes
    val groupAmount = min(scenes.size - 1, Config.maxGroups).coerceAtLeast(0)
    val verticalScroll = rememberScrollState()
    val horizontalScroll = rememberScrollState()

    // Track local revision to trigger immediate checkbox updates
    var revision by remember(scenesState.revision) { mutableStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(appColors.background)
            .padding(16.dp),
    ) {
        if (scenes.isEmpty() || groupAmount <= 0) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "At least 2 scenes are required to configure groups.",
                    color = appColors.mutedText,
                    fontSize = 14.sp,
                )
            }
        } else {
            key(revision) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(verticalScroll)
                        .horizontalScroll(horizontalScroll),
                ) {
                    // Header row
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 6.dp),
                    ) {
                        Text(
                            text = "Scene",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = appColors.onSurface,
                            modifier = Modifier.width(180.dp).padding(end = 12.dp),
                        )
                        for (groupNumber in 1..groupAmount) {
                            Text(
                                text = "$groupNumber",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = appColors.onSurface,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.width(42.dp),
                            )
                        }
                    }

                    HorizontalDivider(color = appColors.border.copy(alpha = 0.4f))

                    scenes.forEach { scene ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 2.dp),
                        ) {
                            Text(
                                text = scene.name,
                                fontSize = 13.sp,
                                color = appColors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.width(180.dp).padding(end = 12.dp),
                            )
                            for (groupNumber in 1..groupAmount) {
                                val selected = scene.isInGroup(groupNumber)
                                Box(
                                    modifier = Modifier.width(42.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    AppTooltip(text = "Assign '${scene.name}' to group $groupNumber") {
                                        Checkbox(
                                            checked = selected,
                                            onCheckedChange = { checked ->
                                                if (checked) {
                                                    scene.addToGroup(groupNumber)
                                                } else {
                                                    scene.removeFromGroup(groupNumber)
                                                }
                                                revision++
                                                AppState.refreshGroups()
                                                Config.save()
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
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
            OutlinedButton(onClick = {
                onClearAll()
                revision++
            }) {
                Text("Clear all")
            }
            Spacer(Modifier.width(10.dp))
            Button(onClick = onDone) {
                Text("Done")
            }
        }
    }
}
