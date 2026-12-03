package nl.sajansen.obsscenetimer.gui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import getTimeAsClock
import nl.sajansen.obsscenetimer.ScenesUiState
import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.gui.utils.AppIcons
import nl.sajansen.obsscenetimer.gui.utils.GroupColors
import nl.sajansen.obsscenetimer.objects.TScene
import nl.sajansen.obsscenetimer.obs.OBSClientStatus
import nl.sajansen.obsscenetimer.themes.LocalAppThemeColors

@Composable
fun SceneTablePanel(
    state: ScenesUiState,
    modifier: Modifier = Modifier,
) {
    val appColors = LocalAppThemeColors.current
    var searchQuery by remember { mutableStateOf("") }
    val trimmedQuery = searchQuery.trim()
    val filteredScenes = remember(state.scenes, trimmedQuery) {
        if (trimmedQuery.isEmpty()) {
            state.scenes
        } else {
            state.scenes.filter { it.name.contains(trimmedQuery, ignoreCase = true) }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(appColors.background)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        if (state.remoteSyncClientMode) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopStart,
            ) {
                Text(
                    text = "Scenes are not loaded in Client mode",
                    fontSize = 15.sp,
                    fontStyle = FontStyle.Italic,
                    color = appColors.mutedText,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
            return@Column
        }

        if (state.scenes.isNotEmpty()) {
            SceneSearchBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
            )
            Spacer(Modifier.height(6.dp))
        }

        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Scene",
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                color = appColors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
            Text(
                text = "Max duration (sec.)",
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                color = appColors.onSurface,
                maxLines = 1,
            )
            Spacer(Modifier.width(28.dp))
        }

        HorizontalDivider(color = appColors.border.copy(alpha = 0.4f))

        when {
            state.scenes.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "No scenes available",
                        fontSize = 15.sp,
                        color = appColors.mutedText,
                    )
                }
            }

            filteredScenes.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "No matching scenes",
                        fontSize = 15.sp,
                        color = appColors.mutedText,
                        modifier = Modifier.testTag("scene_search_empty"),
                    )
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(
                        items = filteredScenes,
                        key = { it.name },
                    ) { scene ->
                        SceneTableRow(
                            scene = scene,
                            isCurrent = scene.name == state.currentSceneName,
                            state = state,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SceneSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
) {
    val appColors = LocalAppThemeColors.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(appColors.textFieldBackground)
            .border(1.dp, appColors.border, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = AppIcons.Search,
            contentDescription = null,
            tint = appColors.mutedText,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (query.isEmpty()) {
                Text(
                    text = "Filter scenes...",
                    fontSize = 13.sp,
                    color = appColors.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = appColors.onSurface,
                    fontSize = 13.sp,
                ),
                cursorBrush = SolidColor(appColors.onSurface),
                modifier = Modifier
                    .fillMaxWidth()
                    .onPreviewKeyEvent { keyEvent ->
                        if (keyEvent.type == KeyEventType.KeyDown &&
                            keyEvent.key == Key.Escape &&
                            query.isNotEmpty()
                        ) {
                            onQueryChange("")
                            true
                        } else {
                            false
                        }
                    }
                    .testTag("scene_search_input"),
            )
        }
        if (query.isNotEmpty()) {
            Spacer(Modifier.width(4.dp))
            AppTooltip(text = "Clear filter") {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.size(20.dp).testTag("scene_search_clear"),
                ) {
                    Icon(
                        imageVector = AppIcons.Close,
                        contentDescription = "Clear filter",
                        tint = appColors.mutedText,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SceneTableRow(
    scene: TScene,
    isCurrent: Boolean,
    state: ScenesUiState,
) {
    val appColors = LocalAppThemeColors.current
    val formattedLimit = SceneDurationHelper.formatDuration(scene)
    var inputText by remember(scene.name) { mutableStateOf(formattedLimit) }
    var hasFocus by remember { mutableStateOf(false) }

    // Keep text synchronized when external updates happen (e.g. FFmpeg auto-calculation or reload)
    LaunchedEffect(formattedLimit, hasFocus) {
        if (!hasFocus) {
            inputText = formattedLimit
        }
    }

    val rowBackground = if (isCurrent) {
        appColors.selectionBackground.copy(alpha = 0.45f)
    } else {
        androidx.compose.ui.graphics.Color.Transparent
    }

    val tooltip = if (scene.groups.isEmpty()) {
        null
    } else {
        "Group(s): ${scene.groups.sorted().joinToString(", ") { Config.getGroupName(it) }}"
    }

    val groupDots = scene.groups.sorted().map { it to GroupColors.getColor(it) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(rowBackground)
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag("scene_row_${scene.name}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f).padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppTooltip(
                text = tooltip,
                modifier = Modifier.weight(1f),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (groupDots.isNotEmpty()) {
                        GroupColorDots(
                            groupDots = groupDots,
                            sceneName = scene.name,
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = scene.name,
                        fontSize = 15.sp,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                        fontStyle = if (scene.groups.isNotEmpty()) FontStyle.Italic else FontStyle.Normal,
                        color = appColors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (scene.autoAdvanceToNextScene) {
                Spacer(Modifier.width(6.dp))
                AppTooltip(text = "Auto-advance to next scene enabled") {
                    Icon(
                        imageVector = AppIcons.SkipNext,
                        contentDescription = "Auto-advance enabled",
                        tint = appColors.mutedText,
                        modifier = Modifier
                            .size(16.dp)
                            .testTag("scene_auto_advance_${scene.name}"),
                    )
                }
            }
        }

        BasicTextField(
            value = inputText,
            onValueChange = { newValue ->
                inputText = newValue
                SceneDurationHelper.applyInputText(scene, newValue)
            },
            singleLine = true,
            textStyle = TextStyle(
                color = appColors.onSurface,
                fontSize = 15.sp,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                textAlign = TextAlign.End,
            ),
            cursorBrush = SolidColor(appColors.onSurface),
            modifier = Modifier
                .width(100.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(appColors.textFieldBackground)
                .border(1.dp, appColors.border, RoundedCornerShape(4.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .onFocusChanged { focusState ->
                    hasFocus = focusState.isFocused
                    if (!focusState.isFocused) {
                        inputText = SceneDurationHelper.formatDuration(scene)
                    }
                }
                .onPreviewKeyEvent { keyEvent ->
                    if (keyEvent.type == KeyEventType.KeyDown) {
                        when (keyEvent.key) {
                            Key.DirectionUp -> {
                                SceneDurationHelper.stepTimeLimit(scene, 1)
                                inputText = SceneDurationHelper.formatDuration(scene)
                                true
                            }

                            Key.DirectionDown -> {
                                SceneDurationHelper.stepTimeLimit(scene, -1)
                                inputText = SceneDurationHelper.formatDuration(scene)
                                true
                            }

                            else -> false
                        }
                    } else {
                        false
                    }
                }
                .testTag("scene_input_${scene.name}"),
        )

        Spacer(Modifier.width(6.dp))

        SceneSourceStatusSlot(scene = scene, state = state)
    }
}

@Composable
private fun SceneSourceStatusSlot(
    scene: TScene,
    state: ScenesUiState,
) {
    val appColors = LocalAppThemeColors.current

    Box(
        modifier = Modifier.size(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (!state.autoCalculateBySources) {
            return@Box
        }

        when {
            scene.allSourceTimesAreLoaded() -> {
                if (scene.timeLimit != null) {
                    val autoLength = getTimeAsClock(scene.maxVideoLength().toLong(), looseFormat = true)
                    AppTooltip(text = "Reset time to auto calculate max video length ($autoLength)") {
                        IconButton(
                            onClick = { SceneDurationHelper.resetToAutoCalculated(scene) },
                            modifier = Modifier.size(24.dp).testTag("scene_reload_${scene.name}"),
                        ) {
                            Icon(
                                imageVector = AppIcons.Replay,
                                contentDescription = "Reset to auto video length",
                                tint = appColors.onSurface,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
            }

            state.clientActivityStatus == OBSClientStatus.LOADING_SCENES ||
                    state.clientActivityStatus == OBSClientStatus.LOADING_SCENE_SOURCES ||
                    scene.someSourceTimesAreLoading() -> {
                AppTooltip(text = "Calculating media length...") {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp).testTag("scene_loading_${scene.name}"),
                        strokeWidth = 2.dp,
                        color = appColors.onSurface,
                    )
                }
            }

            else -> {
                AppTooltip(text = "Scene's items not loaded") {
                    Icon(
                        imageVector = AppIcons.Warning,
                        contentDescription = "Scene's items not loaded",
                        tint = appColors.warning,
                        modifier = Modifier.size(14.dp).testTag("scene_warning_${scene.name}"),
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupColorDots(
    groupDots: List<Pair<Int, androidx.compose.ui.graphics.Color>>,
    sceneName: String,
    modifier: Modifier = Modifier,
) {
    val columns = groupDots.chunked(3)

    Row(
        modifier = modifier.testTag("scene_group_dots_$sceneName"),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Top,
    ) {
        columns.forEach { columnDots ->
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                columnDots.forEach { (groupNumber, dotColor) ->
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                            .testTag("scene_group_dot_${sceneName}_$groupNumber"),
                    )
                }
            }
        }
    }
}
