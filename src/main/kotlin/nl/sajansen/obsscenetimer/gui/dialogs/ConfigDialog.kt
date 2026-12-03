package nl.sajansen.obsscenetimer.gui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.sajansen.obsscenetimer.AppState
import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.config.PropertyLoader
import nl.sajansen.obsscenetimer.gui.components.AppTooltip
import nl.sajansen.obsscenetimer.gui.mainFrame.WindowTitle
import nl.sajansen.obsscenetimer.objects.notifications.NotificationSeverity
import nl.sajansen.obsscenetimer.objects.notifications.Notifications
import nl.sajansen.obsscenetimer.obs.OBSClient
import nl.sajansen.obsscenetimer.obs.ObsSceneProcessor
import nl.sajansen.obsscenetimer.themes.LocalAppThemeColors
import nl.sajansen.obsscenetimer.themes.Theme
import nl.sajansen.obsscenetimer.utils.Rollbar
import org.slf4j.LoggerFactory

sealed interface ConfigFieldItem {
    data class Header(val title: String) : ConfigFieldItem

    data class StringField(
        val key: String,
        val label: String,
        val allowEmpty: Boolean,
        val tooltip: String = "",
        val onSave: ((String) -> Unit)? = null,
    ) : ConfigFieldItem

    data class IntField(
        val key: String,
        val label: String,
        val min: Int? = null,
        val max: Int? = null,
        val onSave: ((Int) -> Unit)? = null,
    ) : ConfigFieldItem

    data class LongField(
        val key: String,
        val label: String,
        val min: Long? = null,
        val max: Long? = null,
        val onSave: ((Long) -> Unit)? = null,
    ) : ConfigFieldItem

    data class BooleanField(
        val key: String,
        val label: String,
        val tooltip: String = "",
        val onSave: ((Boolean) -> Unit)? = null,
    ) : ConfigFieldItem

    data class ThemeField(
        val key: String,
        val label: String,
    ) : ConfigFieldItem
}

class ConfigFormState {
    private val logger = LoggerFactory.getLogger(ConfigFormState::class.java.name)

    val items: List<ConfigFieldItem> = listOf(
        ConfigFieldItem.Header("OBS"),
        ConfigFieldItem.StringField(
            key = "obsHost",
            label = "OBS websocket host address",
            allowEmpty = false,
        ),
        ConfigFieldItem.IntField(
            key = "obsPort",
            label = "OBS websocket port",
            min = 0,
            max = 65535,
        ),
        ConfigFieldItem.StringField(
            key = "obsPassword",
            label = "OBS websocket password",
            allowEmpty = true,
            tooltip = "This value is not stored encrypted",
        ),
        ConfigFieldItem.LongField(
            key = "obsReconnectionTimeout",
            label = "Connection retry interval (millisec.)",
            min = 0L,
        ),
        ConfigFieldItem.BooleanField(
            key = "autoCalculateSceneLimitsBySources",
            label = "Automatically calculate scene time limits by scanning video sources",
            onSave = { newValue ->
                if (newValue != Config.autoCalculateSceneLimitsBySources) {
                    ObsSceneProcessor.loadScenes()
                }
            },
        ),
        ConfigFieldItem.BooleanField(
            key = "sumVlcPlaylistSourceLengths",
            label = "Sum VLC playlist source lengths instead of using the longest source in the playlist",
            onSave = { newValue ->
                if (newValue != Config.sumVlcPlaylistSourceLengths) {
                    ObsSceneProcessor.loadScenes()
                }
            },
        ),
        ConfigFieldItem.BooleanField(
            key = "liveMediaSyncEnabled",
            label = "Sync timer with live OBS media playback",
            tooltip = "Query OBS media cursor, pause, and loop state for active media sources (also works with remote OBS)",
            onSave = { newValue ->
                if (newValue != Config.liveMediaSyncEnabled) {
                    Config.liveMediaSyncEnabled = newValue
                    if (newValue) {
                        nl.sajansen.obsscenetimer.obs.ObsMediaSync.onSceneChanged(
                            nl.sajansen.obsscenetimer.obs.OBSState.currentScene
                        )
                    } else {
                        nl.sajansen.obsscenetimer.obs.ObsMediaSync.stop()
                    }
                    AppState.refreshTimer()
                }
            },
        ),
        ConfigFieldItem.Header("GUI"),
        ConfigFieldItem.ThemeField(
            key = "theme",
            label = "Theme",
        ),
        ConfigFieldItem.BooleanField(
            key = "windowRestoreLastPosition",
            label = "Restore window position on start up",
        ),
        ConfigFieldItem.BooleanField(
            key = "mainWindowAlwaysOnTop",
            label = "Keep window always on top",
        ),
        ConfigFieldItem.StringField(
            key = "mainWindowTitle",
            label = "Window title",
            allowEmpty = true,
            tooltip = "You can make use of these variables: " +
                    WindowTitle.variables().joinToString(", ") { WindowTitle.VARIABLE_IDENTIFIER.format(it) },
        ),
        ConfigFieldItem.Header("Timer styling"),
        ConfigFieldItem.IntField(
            key = "timerCountUpFontSize",
            label = "Elapsed time timer font size (pt.)",
            min = 0,
        ),
        ConfigFieldItem.IntField(
            key = "timerCountDownFontSize",
            label = "Remaining time timer font size (pt.)",
            min = 0,
        ),
        ConfigFieldItem.Header("Timer settings"),
        ConfigFieldItem.LongField(
            key = "timerStartDelay",
            label = "Start timer after this delay (millisec.)",
            min = -1000L,
        ),
        ConfigFieldItem.LongField(
            key = "smallTimeDifferenceForLimitApproaching",
            label = "1: Show warnings if remaining time becomes less than (sec.)",
            min = 0L,
        ),
        ConfigFieldItem.LongField(
            key = "smallMinLimitForLimitApproaching",
            label = "1: Only show above warning colors for time limits greater than (sec.)",
            min = 0L,
        ),
        ConfigFieldItem.LongField(
            key = "largeTimeDifferenceForLimitApproaching",
            label = "2: Show warning if remaining time becomes less than (sec.)",
            min = 0L,
        ),
        ConfigFieldItem.LongField(
            key = "largeMinLimitForLimitApproaching",
            label = "2: Only show above warning colors for time limits greater than (sec.)",
            min = 0L,
        ),
        ConfigFieldItem.LongField(
            key = "timerFlashForRemainingTimeLessThan",
            label = "Flash screen when remaining time becomes less than (sec.). Set to 0 to disable flashing",
            min = 0L,
        ),
        ConfigFieldItem.Header("Logging"),
        ConfigFieldItem.BooleanField(
            key = "enableAutomaticErrorReporting",
            label = "Automatic error reporting",
            tooltip = "Enable anonymous error log reporting\nso the developer can fix those errors faster",
        ),
        ConfigFieldItem.BooleanField(
            key = "enableSceneTimestampLogger",
            label = "Enable scene change logging",
        ),
        ConfigFieldItem.Header("Remote Synchronisation"),
        ConfigFieldItem.LongField(
            key = "remoteSyncClientReconnectionTimeout",
            label = "Connection retry interval (millisec.) (client only)",
            min = 0L,
        ),
        ConfigFieldItem.Header("Other"),
        ConfigFieldItem.BooleanField(
            key = "updatesCheckForUpdates",
            label = "Check for updates",
        ),
    )

    val stringValues = mutableStateMapOf<String, String>()
    val boolValues = mutableStateMapOf<String, Boolean>()
    var validationErrors by mutableStateOf<List<String>>(emptyList())

    init {
        loadFromConfig()
    }

    fun loadFromConfig() {
        items.forEach { item ->
            when (item) {
                is ConfigFieldItem.Header -> Unit
                is ConfigFieldItem.StringField -> {
                    stringValues[item.key] = (Config.get(item.key) as? String) ?: ""
                }

                is ConfigFieldItem.IntField -> {
                    val value = Config.get(item.key) as? Int
                    if (value != null && ((item.min != null && value < item.min) || (item.max != null && value > item.max))) {
                        notifyInvalidInitialValue(item.key, "Value $value out of range")
                    }
                    stringValues[item.key] = value?.toString() ?: ""
                }

                is ConfigFieldItem.LongField -> {
                    val value = (Config.get(item.key) as? Number)?.toLong()
                    if (value != null && ((item.min != null && value < item.min) || (item.max != null && value > item.max))) {
                        notifyInvalidInitialValue(item.key, "Value $value out of range")
                    }
                    stringValues[item.key] = value?.toString() ?: ""
                }

                is ConfigFieldItem.BooleanField -> {
                    boolValues[item.key] = (Config.get(item.key) as? Boolean) ?: false
                }

                is ConfigFieldItem.ThemeField -> {
                    stringValues[item.key] = (Config.get(item.key) as? String) ?: "LightTheme"
                }
            }
        }
    }

    private fun notifyInvalidInitialValue(key: String, detail: String) {
        logger.error("Invalid initial Config value for $key: $detail")
        Notifications.add(
            "Failed to load GUI input for config key: <strong>$key</strong>. Delete your <i>${PropertyLoader.getPropertiesFile().name}</i> file and try again. (Error: $detail)",
            "Configuration",
            severity = NotificationSeverity.ERROR,
        )
    }

    fun validate(): List<String> {
        val errors = mutableListOf<String>()
        items.forEach { item ->
            when (item) {
                is ConfigFieldItem.Header -> Unit
                is ConfigFieldItem.StringField -> {
                    val value = stringValues[item.key] ?: ""
                    if (!item.allowEmpty && value.isEmpty()) {
                        errors.add("Value for '${item.label}' may not be empty")
                    }
                }

                is ConfigFieldItem.IntField -> {
                    val raw = stringValues[item.key] ?: ""
                    val parsed = raw.toIntOrNull()
                    if (parsed == null) {
                        errors.add("Value for '${item.label}' must be a valid number")
                    } else {
                        if (item.min != null && parsed < item.min) {
                            errors.add("Value for '${item.label}' is too small (min ${item.min})")
                        }
                        if (item.max != null && parsed > item.max) {
                            errors.add("Value for '${item.label}' is too large (max ${item.max})")
                        }
                    }
                }

                is ConfigFieldItem.LongField -> {
                    val raw = stringValues[item.key] ?: ""
                    val parsed = raw.toLongOrNull()
                    if (parsed == null) {
                        errors.add("Value for '${item.label}' must be a valid number")
                    } else {
                        if (item.min != null && parsed < item.min) {
                            errors.add("Value for '${item.label}' is too small (min ${item.min})")
                        }
                        if (item.max != null && parsed > item.max) {
                            errors.add("Value for '${item.label}' is too large (max ${item.max})")
                        }
                    }
                }

                is ConfigFieldItem.BooleanField -> Unit
                is ConfigFieldItem.ThemeField -> {
                    val value = stringValues[item.key] ?: ""
                    if (Theme.availableThemes().none { it.internalName == value }) {
                        errors.add("Selected invalid value '$value' for '${item.label}'")
                    }
                }
            }
        }
        validationErrors = errors
        return errors
    }

    fun saveAll(): Boolean {
        val errors = validate()
        if (errors.isNotEmpty()) {
            logger.warn("Config validation failed: $errors")
            return false
        }

        val previousObsHost = Config.obsHost
        val previousObsPort = Config.obsPort
        val previousObsPassword = Config.obsPassword

        items.forEach { item ->
            when (item) {
                is ConfigFieldItem.Header -> Unit
                is ConfigFieldItem.StringField -> {
                    val value = stringValues[item.key] ?: ""
                    item.onSave?.invoke(value)
                    Config.set(item.key, value)
                }

                is ConfigFieldItem.IntField -> {
                    val value = stringValues[item.key]!!.toInt()
                    item.onSave?.invoke(value)
                    Config.set(item.key, value)
                }

                is ConfigFieldItem.LongField -> {
                    val value = stringValues[item.key]!!.toLong()
                    item.onSave?.invoke(value)
                    Config.set(item.key, value)
                }

                is ConfigFieldItem.BooleanField -> {
                    val value = boolValues[item.key] ?: false
                    item.onSave?.invoke(value)
                    Config.set(item.key, value)
                }

                is ConfigFieldItem.ThemeField -> {
                    val value = stringValues[item.key] ?: "LightTheme"
                    Config.set(item.key, value)
                }
            }
        }

        if (Config.obsHost != previousObsHost ||
            Config.obsPort != previousObsPort ||
            Config.obsPassword != previousObsPassword
        ) {
            OBSClient.restart()
        }
        return true
    }
}

@Composable
fun ConfigDialog(
    onClose: () -> Unit,
) {
    val formState = remember { ConfigFormState() }

    ThemedDialogWindow(
        onCloseRequest = onClose,
        size = DpSize(640.dp, 560.dp),
        title = "Settings",
    ) {
        ConfigDialogContent(
            formState = formState,
            onSave = {
                if (formState.saveAll()) {
                    Config.save()
                    Rollbar.enable(Config.enableAutomaticErrorReporting)
                    AppState.refreshConfig()
                    onClose()
                }
            },
            onCancel = onClose,
        )
    }
}

@Composable
fun ConfigDialogContent(
    formState: ConfigFormState,
    onSave: () -> Unit,
    onCancel: () -> Unit,
) {
    val appColors = LocalAppThemeColors.current
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(appColors.background)
            .padding(16.dp),
    ) {
        if (formState.validationErrors.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ),
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "Invalid data",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = formState.validationErrors.joinToString("\n"),
                        fontSize = 13.sp,
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            formState.items.forEach { item ->
                when (item) {
                    is ConfigFieldItem.Header -> {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = item.title,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = appColors.onSurface,
                        )
                        HorizontalDivider(color = appColors.border.copy(alpha = 0.5f))
                    }

                    is ConfigFieldItem.StringField -> {
                        ConfigTextRow(
                            label = item.label,
                            value = formState.stringValues[item.key] ?: "",
                            onValueChange = { formState.stringValues[item.key] = it },
                            tooltip = item.tooltip,
                        )
                    }

                    is ConfigFieldItem.IntField -> {
                        ConfigTextRow(
                            label = item.label,
                            value = formState.stringValues[item.key] ?: "",
                            onValueChange = { formState.stringValues[item.key] = it },
                        )
                    }

                    is ConfigFieldItem.LongField -> {
                        ConfigTextRow(
                            label = item.label,
                            value = formState.stringValues[item.key] ?: "",
                            onValueChange = { formState.stringValues[item.key] = it },
                        )
                    }

                    is ConfigFieldItem.BooleanField -> {
                        ConfigSwitchRow(
                            label = item.label,
                            checked = formState.boolValues[item.key] ?: false,
                            onCheckedChange = { formState.boolValues[item.key] = it },
                            tooltip = item.tooltip,
                        )
                    }

                    is ConfigFieldItem.ThemeField -> {
                        ConfigThemeDropdownRow(
                            label = item.label,
                            selectedInternalName = formState.stringValues[item.key] ?: "LightTheme",
                            onSelect = { formState.stringValues[item.key] = it },
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = appColors.border.copy(alpha = 0.4f))
        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(onClick = onCancel) {
                Text("Cancel")
            }
            Spacer(Modifier.width(10.dp))
            Button(onClick = onSave) {
                Text("Save")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConfigSettingRow(
    label: String,
    tooltip: String = "",
    control: @Composable () -> Unit,
) {
    val appColors = LocalAppThemeColors.current
    AppTooltip(
        text = tooltip.ifBlank { null },
        modifier = Modifier.fillMaxWidth(),
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = label,
                fontSize = 13.sp,
                color = appColors.onSurface,
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .padding(end = 12.dp),
            )
            Spacer(
                modifier = Modifier
                    .weight(1f)
                    .height(0.dp),
            )
            Box(
                modifier = Modifier.align(Alignment.CenterVertically),
            ) {
                control()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CompactOutlinedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val appColors = LocalAppThemeColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val colors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = appColors.onSurface,
        unfocusedTextColor = appColors.onSurface,
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = appColors.border,
        cursorColor = MaterialTheme.colorScheme.primary,
    )

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.defaultMinSize(minHeight = 32.dp),
        singleLine = true,
        textStyle = TextStyle(
            fontSize = 13.sp,
            color = appColors.onSurface,
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        interactionSource = interactionSource,
        decorationBox = { innerTextField ->
            OutlinedTextFieldDefaults.DecorationBox(
                value = value,
                innerTextField = innerTextField,
                enabled = true,
                singleLine = true,
                visualTransformation = VisualTransformation.None,
                interactionSource = interactionSource,
                colors = colors,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            )
        },
    )
}

@Composable
private fun ConfigTextRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    tooltip: String = "",
) {
    ConfigSettingRow(label = label, tooltip = tooltip) {
        CompactOutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.width(210.dp),
        )
    }
}

@Composable
private fun ConfigSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tooltip: String = "",
) {
    ConfigSettingRow(label = label, tooltip = tooltip) {
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun ConfigThemeDropdownRow(
    label: String,
    selectedInternalName: String,
    onSelect: (String) -> Unit,
) {
    val themes = Theme.availableThemes()
    val selectedTheme = themes.find { it.internalName == selectedInternalName } ?: themes.firstOrNull()
    var expanded by remember { mutableStateOf(false) }

    ConfigSettingRow(label = label) {
        Box {
            OutlinedButton(
                onClick = { expanded = true },
                modifier = Modifier.width(210.dp),
            ) {
                Text(selectedTheme?.displayName ?: selectedInternalName)
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
            ) {
                themes.forEach { wrapper ->
                    DropdownMenuItem(
                        text = { Text(wrapper.displayName) },
                        onClick = {
                            onSelect(wrapper.internalName)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}
