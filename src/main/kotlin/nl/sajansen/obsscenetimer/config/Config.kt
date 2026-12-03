package nl.sajansen.obsscenetimer.config

import nl.sajansen.obsscenetimer.gui.mainFrame.WindowTitle
import nl.sajansen.obsscenetimer.objects.Json
import nl.sajansen.obsscenetimer.objects.TScene
import nl.sajansen.obsscenetimer.objects.notifications.NotificationSeverity
import nl.sajansen.obsscenetimer.objects.notifications.Notifications
import nl.sajansen.obsscenetimer.obs.OBSState
import nl.sajansen.obsscenetimer.utils.Rollbar
import org.slf4j.LoggerFactory
import java.io.FileNotFoundException

data class ConfigPoint(val x: Int, val y: Int)

data class ConfigDimension(val width: Int, val height: Int)

object GroupColorPalette {
    val defaultHexColors: List<String> = listOf(
        "#EF4444", // Red
        "#3B82F6", // Blue
        "#22C55E", // Green
        "#F59E0B", // Amber
        "#A855F7", // Purple
        "#06B6D4", // Cyan
        "#EC4899", // Pink
        "#84CC16", // Lime
        "#6366F1", // Indigo
        "#F97316", // Orange
        "#14B8A6", // Teal
        "#EAB308", // Yellow
        "#F43F5E", // Rose
        "#0EA5E9", // Sky
        "#8B5CF6", // Violet
        "#94A3B8", // Slate
    )

    fun defaultHex(groupNumber: Int): String {
        val index = (groupNumber - 1).coerceAtLeast(0) % defaultHexColors.size
        return defaultHexColors[index]
    }

    fun normalizeHex(hex: String): String? {
        val trimmed = hex.trim()
        val raw = if (trimmed.startsWith("#")) trimmed.substring(1) else trimmed
        if (raw.length != 6 || !raw.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
            return null
        }
        return "#${raw.uppercase()}"
    }
}

object Config {
    private val logger = LoggerFactory.getLogger(toString())

    // OBS Connection
    var obsHost: String = "localhost"
    var obsPort: Int = 4455
    var obsPassword: String = ""
    var obsReconnectionTimeout: Long = 3000
    var timerStartDelay: Long = -300
    var autoCalculateSceneLimitsBySources: Boolean = true
    var sumVlcPlaylistSourceLengths: Boolean = true
    var reverseSceneOrder: Boolean = false
    var liveMediaSyncEnabled: Boolean = true

    // Timer Style
    var timerCountUpFontSize: Int = 80
    var timerCountDownFontSize: Int = 100

    var largeMinLimitForLimitApproaching: Long = 60
    var largeTimeDifferenceForLimitApproaching: Long = 30
    var smallMinLimitForLimitApproaching: Long = 20
    var smallTimeDifferenceForLimitApproaching: Long = 10
    var timerFlashForRemainingTimeLessThan: Long = 10
    var timerFlashDurationInMilliSeconds: Int = 100

    var maxGroups: Int = 32
    var groupCount: Int = -1
    var sceneProperties: Json.TScenes = Json.TScenes(ArrayList())
    var groupNames: Json.GroupNames = Json.GroupNames(HashMap())
    var groupColors: Json.GroupColors = Json.GroupColors(HashMap())

    // Logging
    var enableSceneTimestampLogger: Boolean = false
    var enableAutomaticErrorReporting: Boolean = true

    // Window Layout
    var theme: String = "DarkTheme"
    var windowRestoreLastPosition: Boolean = true
    var mainWindowLocation: ConfigPoint = ConfigPoint(0, 0)
    var mainWindowSize: ConfigDimension = ConfigDimension(900, 600)
    var mainWindowsIsMaximized: Boolean = false
    var mainWindowsIsFullscreen: Boolean = false
    var mainPanelDividerLocation: Int = 370
    var mainWindowTitle: String =
        "${WindowTitle.VARIABLE_IDENTIFIER.format(WindowTitle.SCENE_NAME)}: ${
            WindowTitle.VARIABLE_IDENTIFIER.format(
                WindowTitle.TIMER_ELAPSED
            )
        }"
    var mainWindowAlwaysOnTop: Boolean = false

    // Remote Sync
    var remoteSyncServerEnabled: Boolean = false
    var remoteSyncClientEnabled: Boolean = false

    var remoteSyncServerHost: String = obsHost
    var remoteSyncServerPort: Int = 4050
    var remoteSyncClientReconnectionTimeout: Long = 3000

    // Other
    var updatesCheckForUpdates: Boolean = true

    fun load() {
        try {
            PropertyLoader.load()
            PropertyLoader.loadConfig(this::class.java)
        } catch (e: Exception) {
            logger.error("Failed to load Config. ${e.localizedMessage}")
            e.printStackTrace()
            Notifications.add(
                "Failed to load configuration from file: ${e.localizedMessage}",
                "Configuration",
                severity = NotificationSeverity.ERROR,
            )
        }
    }

    fun save() {
        OBSState.scenes.forEach { tScene ->
            sceneProperties.tScenes.removeIf { it.name == tScene.name }
            sceneProperties.tScenes.add(tScene.toJson())
        }

        try {
            if (PropertyLoader.saveConfig(this::class.java)) {
                PropertyLoader.save()
            }
        } catch (e: FileNotFoundException) {
            logger.error("Failed to save Config. ${e.localizedMessage}")

            if (e.message == null || !e.message!!.contains("Operation not permitted")) {
                Rollbar.error(
                    e,
                    mapOf(
                        "properties" to PropertyLoader.getUserProperties().toString(),
                        "file" to PropertyLoader.getPropertiesFile().absolutePath
                    ),
                    "Failed to save Config"
                )
            }

            e.printStackTrace()
            Notifications.add(
                "Failed to save configuration to file: ${e.localizedMessage}",
                "Configuration",
                severity = NotificationSeverity.ERROR,
            )
        } catch (e: Exception) {
            logger.error("Failed to save Config. ${e.localizedMessage}")
            Rollbar.error(
                e,
                mapOf(
                    "properties" to PropertyLoader.getUserProperties().toString(),
                    "file" to PropertyLoader.getPropertiesFile().absolutePath
                ),
                "Failed to save Config"
            )
            e.printStackTrace()
            Notifications.add(
                "Failed to save configuration to file: ${e.localizedMessage}",
                "Configuration",
                severity = NotificationSeverity.ERROR,
            )
        }
    }

    fun get(key: String): Any? {
        try {
            return javaClass.getDeclaredField(key).get(this)
        } catch (e: Exception) {
            logger.error("Could not get config key $key. ${e.localizedMessage}")
            e.printStackTrace()
            Notifications.add(
                "Could not get configuration setting: $key (${e.localizedMessage})",
                "Configuration",
                severity = NotificationSeverity.ERROR,
            )
        }
        return null
    }

    fun set(key: String, value: Any?) {
        try {
            javaClass.getDeclaredField(key).set(this, value)
        } catch (e: Exception) {
            logger.error("Could not set config key $key. ${e.localizedMessage}")
            Rollbar.error(e, mapOf("key" to key, "value" to value), "Could not set config key $key")
            e.printStackTrace()
            Notifications.add(
                "Could not set configuration setting: $key (${e.localizedMessage})",
                "Configuration",
                severity = NotificationSeverity.ERROR,
            )
        }
    }

    fun enableWriteToFile(value: Boolean) {
        PropertyLoader.writeToFile = value
    }

    fun getGroupName(groupNumber: Int): String {
        return groupNames.names[groupNumber]?.takeIf { it.isNotBlank() } ?: groupNumber.toString()
    }

    fun setGroupName(groupNumber: Int, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || trimmed == groupNumber.toString()) {
            groupNames.names.remove(groupNumber)
            return
        }
        groupNames.names[groupNumber] = trimmed
    }

    fun getGroupColorHex(groupNumber: Int): String {
        return groupColors.colors[groupNumber]?.let { GroupColorPalette.normalizeHex(it) }
            ?: GroupColorPalette.defaultHex(groupNumber)
    }

    fun setGroupColorHex(groupNumber: Int, hex: String?) {
        val normalized = hex?.let { GroupColorPalette.normalizeHex(it) }
        if (normalized == null || normalized == GroupColorPalette.defaultHex(groupNumber)) {
            groupColors.colors.remove(groupNumber)
            return
        }
        groupColors.colors[groupNumber] = normalized
    }

    fun deleteGroup(groupNumber: Int, currentGroupCount: Int, scenes: Collection<TScene> = emptyList()) {
        (OBSState.scenes + scenes).distinct().forEach { scene ->
            scene.setGroups(shiftGroupsAfterDeletion(scene.groups, groupNumber))
        }

        val updatedSceneProperties = sceneProperties.tScenes.map { scene ->
            scene.copy(groups = shiftGroupsAfterDeletion(scene.groups, groupNumber))
        }
        sceneProperties.tScenes.clear()
        sceneProperties.tScenes.addAll(updatedSceneProperties)

        val updatedNames = HashMap<Int, String>()
        groupNames.names.forEach { (key, value) ->
            when {
                key < groupNumber -> updatedNames[key] = value
                key > groupNumber -> updatedNames[key - 1] = value
            }
        }
        groupNames.names.clear()
        groupNames.names.putAll(updatedNames)

        val updatedColors = HashMap<Int, String>()
        groupColors.colors.forEach { (key, value) ->
            when {
                key < groupNumber -> updatedColors[key] = value
                key > groupNumber -> updatedColors[key - 1] = value
            }
        }
        groupColors.colors.clear()
        groupColors.colors.putAll(updatedColors)

        groupCount = (currentGroupCount - 1).coerceAtLeast(0)
    }

    private fun shiftGroupsAfterDeletion(groups: Set<Int>, deletedGroup: Int): Set<Int> {
        return groups.mapNotNull { group ->
            when {
                group < deletedGroup -> group
                group > deletedGroup -> group - 1
                else -> null
            }
        }.toSet()
    }
}