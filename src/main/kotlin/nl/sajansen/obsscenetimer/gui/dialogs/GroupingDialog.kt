package nl.sajansen.obsscenetimer.gui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.sajansen.obsscenetimer.AppState
import nl.sajansen.obsscenetimer.ScenesUiState
import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.config.GroupColorPalette
import nl.sajansen.obsscenetimer.gui.components.AppTooltip
import nl.sajansen.obsscenetimer.gui.utils.AppIcons
import nl.sajansen.obsscenetimer.gui.utils.GroupColors
import nl.sajansen.obsscenetimer.obs.OBSState
import nl.sajansen.obsscenetimer.themes.LocalAppThemeColors
import org.slf4j.LoggerFactory
import java.awt.Cursor
import kotlin.math.min

private val groupingLogger = LoggerFactory.getLogger("GroupingDialog")
private val sceneColumnWidth = 140.dp
private val groupColumnWidth = 36.dp
private val editingGroupColumnWidth = 96.dp
private val groupHeaderHeight = 124.dp

@Composable
fun GroupingDialog(
    scenesState: ScenesUiState,
    onClose: () -> Unit,
) {
    var isEditingGroupName by remember { mutableStateOf(false) }

    val closeWithSave = {
        Config.save()
        onClose()
    }

    ThemedDialogWindow(
        onCloseRequest = closeWithSave,
        size = DpSize(640.dp, 460.dp),
        title = "Group Settings",
        closeOnEscape = !isEditingGroupName,
    ) {
        GroupingDialogContent(
            scenesState = scenesState,
            onEditingChanged = { isEditingGroupName = it },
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
    onEditingChanged: (Boolean) -> Unit = {},
) {
    val appColors = LocalAppThemeColors.current
    val scenes = scenesState.scenes
    val verticalScroll = rememberScrollState()
    val horizontalScroll = rememberScrollState()

    // Track local revision to trigger immediate checkbox and header updates
    var revision by remember(scenesState.revision) { mutableStateOf(0) }
    var scrollToEndTrigger by remember { mutableStateOf(0) }
    var editingGroupNumber by remember { mutableStateOf<Int?>(null) }
    var editingText by remember { mutableStateOf(TextFieldValue("")) }
    var colorPickerGroupNumber by remember { mutableStateOf<Int?>(null) }

    val groupAmount = if (scenes.size < 2) {
        0
    } else {
        val highestUsedGroup = scenes.flatMap { it.groups }.maxOrNull() ?: 0
        val highestNamedGroup = Config.groupNames.names.keys.maxOrNull() ?: 0
        val highestColoredGroup = Config.groupColors.colors.keys.maxOrNull() ?: 0
        val baseGroupAmount = if (Config.groupCount >= 0) {
            Config.groupCount
        } else {
            min(scenes.size - 1, Config.maxGroups).coerceAtLeast(0)
        }
        maxOf(baseGroupAmount, highestUsedGroup, highestNamedGroup, highestColoredGroup)
    }

    LaunchedEffect(editingGroupNumber) {
        onEditingChanged(editingGroupNumber != null)
    }

    LaunchedEffect(scrollToEndTrigger) {
        if (scrollToEndTrigger > 0) {
            horizontalScroll.scrollTo(horizontalScroll.maxValue)
        }
    }

    val commitEdit = {
        val groupNumber = editingGroupNumber
        if (groupNumber != null) {
            Config.setGroupName(groupNumber, editingText.text)
            editingGroupNumber = null
            AppState.refreshGroups()
            Config.save()
            revision++
        }
    }

    val cancelEdit = {
        editingGroupNumber = null
    }

    val startEdit: (Int) -> Unit = { groupNumber ->
        colorPickerGroupNumber = null
        if (editingGroupNumber != groupNumber) {
            commitEdit()
            val currentName = Config.getGroupName(groupNumber)
            editingGroupNumber = groupNumber
            editingText = TextFieldValue(
                text = currentName,
                selection = TextRange(0, currentName.length),
            )
        }
    }

    val deleteGroup: (Int) -> Unit = { groupNumber ->
        colorPickerGroupNumber = null
        if (editingGroupNumber == groupNumber) {
            cancelEdit()
        } else {
            commitEdit()
        }
        Config.deleteGroup(groupNumber, groupAmount, scenes)
        AppState.refreshGroups()
        Config.save()
        revision++
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(appColors.background)
            .padding(12.dp),
    ) {
        when {
            scenes.size < 2 -> {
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
            }

            groupAmount <= 0 -> {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "No groups configured. Click 'Add group' to add one.",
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
                            .fillMaxWidth()
                            .verticalScroll(verticalScroll)
                            .horizontalScroll(horizontalScroll),
                    ) {
                        // Header row
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            modifier = Modifier.padding(bottom = 4.dp),
                        ) {
                            Text(
                                text = "Scene",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = appColors.onSurface,
                                modifier = Modifier
                                    .width(sceneColumnWidth)
                                    .padding(end = 8.dp, bottom = 4.dp),
                            )
                            for (groupNumber in 1..groupAmount) {
                                val groupName = Config.getGroupName(groupNumber)
                                if (editingGroupNumber == groupNumber) {
                                    Box(
                                        modifier = Modifier
                                            .width(editingGroupColumnWidth)
                                            .height(groupHeaderHeight)
                                            .padding(horizontal = 2.dp, vertical = 2.dp),
                                        contentAlignment = Alignment.BottomCenter,
                                    ) {
                                        GroupHeaderEditor(
                                            value = editingText,
                                            onValueChange = { editingText = it },
                                            onCommit = commitEdit,
                                            onCancel = cancelEdit,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("group_header_input_$groupNumber"),
                                        )
                                    }
                                } else {
                                    Column(
                                        modifier = Modifier
                                            .width(groupColumnWidth)
                                            .height(groupHeaderHeight)
                                            .padding(horizontal = 2.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .border(
                                                1.dp,
                                                appColors.border.copy(alpha = 0.3f),
                                                RoundedCornerShape(4.dp),
                                            )
                                            .padding(horizontal = 2.dp, vertical = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        AppTooltip(text = "Delete group $groupName") {
                                            Box(
                                                modifier = Modifier
                                                    .size(16.dp)
                                                    .clip(RoundedCornerShape(3.dp))
                                                    .pointerHoverIcon(
                                                        PointerIcon(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR))
                                                    )
                                                    .clickable { deleteGroup(groupNumber) }
                                                    .testTag("group_delete_$groupNumber"),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = AppIcons.Close,
                                                    contentDescription = "Delete group $groupName",
                                                    tint = appColors.mutedText,
                                                    modifier = Modifier.size(11.dp),
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        AppTooltip(
                                            text = "$groupName (click to rename)",
                                            modifier = Modifier.weight(1f).fillMaxWidth(),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .pointerHoverIcon(
                                                        PointerIcon(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR))
                                                    )
                                                    .clickable { startEdit(groupNumber) }
                                                    .padding(vertical = 2.dp)
                                                    .testTag("group_header_$groupNumber"),
                                                contentAlignment = Alignment.BottomCenter,
                                            ) {
                                                Text(
                                                    text = groupName,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp,
                                                    color = appColors.onSurface,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.vertical(),
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        GroupColorDotButton(
                                            groupNumber = groupNumber,
                                            groupName = groupName,
                                            expanded = colorPickerGroupNumber == groupNumber,
                                            onOpen = {
                                                val editing = editingGroupNumber
                                                if (editing != null) {
                                                    Config.setGroupName(editing, editingText.text)
                                                    editingGroupNumber = null
                                                    AppState.refreshGroups()
                                                    Config.save()
                                                }
                                                colorPickerGroupNumber = groupNumber
                                            },
                                            onDismiss = {
                                                if (colorPickerGroupNumber == groupNumber) {
                                                    colorPickerGroupNumber = null
                                                }
                                            },
                                            onSelectHex = { selectedHex ->
                                                Config.setGroupColorHex(groupNumber, selectedHex)
                                                AppState.refreshGroups()
                                                Config.save()
                                                colorPickerGroupNumber = null
                                                revision++
                                            },
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = appColors.border.copy(alpha = 0.4f))

                        scenes.forEach { scene ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(vertical = 1.dp),
                            ) {
                                Text(
                                    text = scene.name,
                                    fontSize = 12.sp,
                                    color = appColors.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.width(sceneColumnWidth).padding(end = 8.dp),
                                )
                                for (groupNumber in 1..groupAmount) {
                                    val selected = scene.isInGroup(groupNumber)
                                    val groupName = Config.getGroupName(groupNumber)
                                    val columnWidth = if (editingGroupNumber == groupNumber) {
                                        editingGroupColumnWidth
                                    } else {
                                        groupColumnWidth
                                    }
                                    Box(
                                        modifier = Modifier.width(columnWidth),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        AppTooltip(text = "Assign '${scene.name}' to group $groupName") {
                                            CompactCheckbox(
                                                checked = selected,
                                                onCheckedChange = { checked ->
                                                    commitEdit()
                                                    if (checked) {
                                                        scene.addToGroup(groupNumber)
                                                    } else {
                                                        scene.removeFromGroup(groupNumber)
                                                    }
                                                    revision++
                                                    AppState.refreshGroups()
                                                    Config.save()
                                                },
                                                modifier = Modifier.testTag("group_checkbox_${scene.name}_$groupNumber"),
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
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = {
                    commitEdit()
                    Config.groupCount = groupAmount + 1
                    Config.save()
                    revision++
                    scrollToEndTrigger++
                },
                enabled = scenes.size >= 2,
                modifier = Modifier.testTag("add_group_button"),
            ) {
                Text("Add group")
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(onClick = {
                    cancelEdit()
                    onClearAll()
                    revision++
                }) {
                    Text("Clear all")
                }
                Spacer(Modifier.width(10.dp))
                Button(onClick = {
                    commitEdit()
                    onDone()
                }) {
                    Text("Done")
                }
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

@Composable
private fun GroupHeaderEditor(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    onCommit: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val appColors = LocalAppThemeColors.current
    val focusRequester = remember { FocusRequester() }
    var hasBeenFocused by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = TextStyle(
            color = appColors.onSurface,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        ),
        cursorBrush = SolidColor(appColors.onSurface),
        modifier = modifier
            .focusRequester(focusRequester)
            .onFocusChanged { focusState ->
                if (focusState.isFocused) {
                    hasBeenFocused = true
                } else if (hasBeenFocused) {
                    onCommit()
                }
            }
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type != KeyEventType.KeyDown) {
                    return@onPreviewKeyEvent false
                }
                when (keyEvent.key) {
                    Key.Enter, Key.NumPadEnter -> {
                        onCommit()
                        true
                    }
                    Key.Escape -> {
                        onCancel()
                        true
                    }
                    else -> false
                }
            }
            .clip(RoundedCornerShape(4.dp))
            .background(appColors.textFieldBackground)
            .border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp))
            .padding(horizontal = 4.dp, vertical = 3.dp),
    )
}

private fun Modifier.vertical() = layout { measurable, constraints ->
    val placeable = measurable.measure(
        constraints.copy(
            minWidth = constraints.minHeight,
            maxWidth = constraints.maxHeight,
            minHeight = constraints.minWidth,
            maxHeight = constraints.maxWidth,
        )
    )
    layout(placeable.height, placeable.width) {
        placeable.placeWithLayer(
            x = -(placeable.width - placeable.height) / 2,
            y = (placeable.width - placeable.height) / 2,
        ) {
            rotationZ = 90f
        }
    }
}

@Composable
private fun GroupColorDotButton(
    groupNumber: Int,
    groupName: String,
    expanded: Boolean,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    onSelectHex: (String?) -> Unit,
) {
    val appColors = LocalAppThemeColors.current
    val currentHex = Config.getGroupColorHex(groupNumber)
    val currentColor = GroupColors.parseHexColor(currentHex)

    Box(contentAlignment = Alignment.Center) {
        AppTooltip(text = "Color for group $groupName (click to change)") {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .pointerHoverIcon(PointerIcon(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)))
                    .clickable(onClick = onOpen)
                    .testTag("group_color_$groupNumber"),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(currentColor)
                        .border(1.dp, appColors.border.copy(alpha = 0.7f), CircleShape),
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismiss,
            modifier = Modifier
                .background(appColors.surface)
                .border(1.dp, appColors.border, RoundedCornerShape(4.dp)),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "Group color",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = appColors.mutedText,
                )
                GroupColorPalette.defaultHexColors.chunked(4).forEach { rowHexes ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        rowHexes.forEach { hex ->
                            val swatchColor = GroupColors.parseHexColor(hex)
                            val isSelected = hex == currentHex
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) appColors.onSurface else appColors.border.copy(alpha = 0.6f),
                                        shape = CircleShape,
                                    )
                                    .pointerHoverIcon(PointerIcon(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)))
                                    .clickable { onSelectHex(hex) }
                                    .testTag("group_color_option_${groupNumber}_$hex"),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isSelected) {
                                    val checkTint = if (swatchColor.luminance() > 0.5f) Color.Black else Color.White
                                    Icon(
                                        imageVector = AppIcons.Check,
                                        contentDescription = "Selected color",
                                        tint = checkTint,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                if (Config.groupColors.colors.containsKey(groupNumber)) {
                    HorizontalDivider(color = appColors.border.copy(alpha = 0.4f))
                    Text(
                        text = "Reset to default",
                        fontSize = 11.sp,
                        color = appColors.link,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .pointerHoverIcon(PointerIcon(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)))
                            .clickable { onSelectHex(null) }
                            .padding(vertical = 2.dp, horizontal = 2.dp)
                            .testTag("group_color_reset_$groupNumber"),
                    )
                }
            }
        }
    }
}
