package nl.sajansen.obsscenetimer.gui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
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
import nl.sajansen.obsscenetimer.gui.utils.AppIcons
import nl.sajansen.obsscenetimer.obs.OBSState
import nl.sajansen.obsscenetimer.themes.LocalAppThemeColors
import org.slf4j.LoggerFactory
import java.awt.Cursor

private val autoAdvanceLogger = LoggerFactory.getLogger("AutoAdvanceDialog")

@Composable
fun AutoAdvanceDialog(
    scenesState: ScenesUiState,
    onClose: () -> Unit,
) {
    val closeWithSave = {
        Config.save()
        onClose()
    }

    ThemedDialogWindow(
        onCloseRequest = closeWithSave,
        size = DpSize(500.dp, 460.dp),
        title = "Auto-Advance Settings",
    ) {
        AutoAdvanceDialogContent(
            scenesState = scenesState,
            onClearAll = {
                autoAdvanceLogger.info("Clearing all auto-advance toggles")
                OBSState.scenes.forEach { it.autoAdvanceToNextScene = false }
                AppState.refreshScenes()
                Config.save()
            },
            onDone = {
                autoAdvanceLogger.info("Closing auto-advance configuration window")
                closeWithSave()
            },
        )
    }
}

@Composable
fun AutoAdvanceDialogContent(
    scenesState: ScenesUiState,
    onClearAll: () -> Unit,
    onDone: () -> Unit,
) {
    val appColors = LocalAppThemeColors.current
    val scenes = scenesState.scenes
    val verticalScroll = rememberScrollState()
    var revision by remember(scenesState.revision) { mutableStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(appColors.background)
            .padding(12.dp),
    ) {
        Text(
            text = "Automatically advance to the next OBS scene when the countdown reaches 0 (last scene does nothing).",
            color = appColors.mutedText,
            fontSize = 12.sp,
            modifier = Modifier.padding(bottom = 8.dp),
        )

        when {
            scenesState.remoteSyncClientMode -> {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Scenes are not loaded in Client mode.",
                        color = appColors.mutedText,
                        fontSize = 14.sp,
                    )
                }
            }

            scenes.isEmpty() -> {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "No scenes available.",
                        color = appColors.mutedText,
                        fontSize = 14.sp,
                    )
                }
            }

            else -> {
                key(revision) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                        ) {
                            Text(
                                text = "Scene",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = appColors.onSurface,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                            )
                            Text(
                                text = "Auto-advance",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = appColors.onSurface,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.width(100.dp),
                            )
                        }

                        HorizontalDivider(color = appColors.border.copy(alpha = 0.4f))

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(verticalScroll),
                        ) {
                            scenes.forEachIndexed { index, scene ->
                                val isLastScene = index == scenes.lastIndex
                                val tooltipText = if (isLastScene) {
                                    "Last scene in list (nothing to advance to unless another scene follows)"
                                } else {
                                    "Auto-advance from '${scene.name}' to '${scenes[index + 1].name}' when countdown reaches 0"
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 1.dp)
                                        .testTag("auto_advance_row_${scene.name}"),
                                ) {
                                    Text(
                                        text = scene.name,
                                        fontSize = 12.sp,
                                        color = appColors.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                                    )
                                    Box(
                                        modifier = Modifier.width(100.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        AppTooltip(text = tooltipText) {
                                            CompactCheckbox(
                                                checked = scene.autoAdvanceToNextScene,
                                                onCheckedChange = { checked ->
                                                    scene.autoAdvanceToNextScene = checked
                                                    revision++
                                                    AppState.refreshScenes()
                                                    Config.save()
                                                },
                                                modifier = Modifier.testTag("auto_advance_checkbox_${scene.name}"),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = appColors.border.copy(alpha = 0.4f))
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = {
                    onClearAll()
                    revision++
                },
                enabled = scenes.isNotEmpty() && !scenesState.remoteSyncClientMode,
            ) {
                Text("Clear all")
            }
            Spacer(Modifier.width(10.dp))
            Button(onClick = onDone) {
                Text("Done")
            }
        }
    }
}

@Composable
private fun CompactCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val appColors = LocalAppThemeColors.current

    Box(
        modifier = modifier
            .size(22.dp)
            .clip(RoundedCornerShape(4.dp))
            .pointerHoverIcon(PointerIcon(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)))
            .toggleable(
                value = checked,
                role = Role.Checkbox,
                onValueChange = onCheckedChange,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(16.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(if (checked) MaterialTheme.colorScheme.primary else appColors.textFieldBackground)
                .border(
                    width = 1.dp,
                    color = if (checked) MaterialTheme.colorScheme.primary else appColors.border,
                    shape = RoundedCornerShape(3.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Icon(
                    imageVector = AppIcons.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
    }
}
