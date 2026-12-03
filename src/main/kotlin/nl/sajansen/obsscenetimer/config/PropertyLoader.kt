package nl.sajansen.obsscenetimer.config

import com.google.gson.Gson
import getCurrentJarDirectory
import jsonBuilder
import nl.sajansen.obsscenetimer.objects.Json
import nl.sajansen.obsscenetimer.utils.getAppDataDirectory
import org.slf4j.LoggerFactory
import java.awt.Color
import java.awt.Dimension
import java.awt.Point
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.lang.reflect.Modifier
import java.util.*

object PropertyLoader {
    private val logger = LoggerFactory.getLogger(toString())

    private const val PROPERTIES_FILE_NAME = "obs-scene-timer.properties"

    // En-/disables the creation of a properties file and writing to a properties file.
    // Leave disabled when running tests.
    var writeToFile: Boolean = false

    private var userPropertiesFile = File(getAppDataDirectory(), PROPERTIES_FILE_NAME)
    private var legacyPropertiesFile: File? = runCatching {
        File(getCurrentJarDirectory(this), PROPERTIES_FILE_NAME)
    }.getOrNull()

    private var userProperties = Properties()

    private const val sceneValuePairDelimiter = "%=>"
    private const val sceneValuesDelimiter = "%;;"
    private const val defaultValueDelimiter = ","

    fun load() {
        loadUserProperties()
    }

    fun getPropertiesFile(): File {
        return userPropertiesFile
    }

    internal fun setPropertiesFileForTest(file: File, legacyFile: File? = null) {
        userPropertiesFile = file
        legacyPropertiesFile = legacyFile
    }

    fun getUserProperties(): Properties {
        return userProperties
    }

    private fun loadUserProperties() {
        migrateLegacyPropertiesFileIfNeeded()

        logger.info("Loading user properties from file: " + userPropertiesFile.absolutePath)

        if (createNewPropertiesFile()) {
            return
        }

        val userProperties = Properties()

        FileInputStream(userPropertiesFile).use { fileInputStream -> userProperties.load(fileInputStream) }

        PropertyLoader.userProperties = userProperties
    }

    private fun migrateLegacyPropertiesFileIfNeeded() {
        if (!writeToFile || userPropertiesFile.exists()) {
            return
        }

        val legacyFile = legacyPropertiesFile ?: return
        if (!legacyFile.isFile || legacyFile.absolutePath == userPropertiesFile.absolutePath) {
            return
        }

        logger.info("Migrating legacy properties file from ${legacyFile.absolutePath} to ${userPropertiesFile.absolutePath}")
        try {
            userPropertiesFile.parentFile?.mkdirs()
            legacyFile.copyTo(userPropertiesFile, overwrite = false)
        } catch (e: Exception) {
            logger.warn("Failed to migrate legacy properties file: ${e.localizedMessage}")
        }
    }

    fun save() {
        saveUserPropertiesToFIle()
    }

    private fun saveUserPropertiesToFIle() {
        logger.info("Saving user properties")

        if (!writeToFile) {
            logger.info("writeToFile is turned off, so not saving properties to file")
            return
        }

        createNewPropertiesFile()

        FileOutputStream(userPropertiesFile).use { fileOutputStream ->
            userProperties.store(
                fileOutputStream,
                "User properties for OBS Websocket Client"
            )
        }
    }

    fun loadConfig(configClass: Class<*>) {
        try {
            for (field in configClass.declaredFields) {
                if (field.name == "INSTANCE" || field.name == "logger" || field.isSynthetic || Modifier.isFinal(field.modifiers)) {
                    continue
                }

                logger.debug("Loading config field: ${field.name}")

                try {
                    if (!Modifier.isStatic(field.modifiers)) {
                        continue
                    }

                    field.isAccessible = true
                    field.set(null, propertyValueToTypedValue(userProperties, field.name, field.type))

                } catch (e: IllegalArgumentException) {
                    logger.warn(e.toString())
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            throw RuntimeException("Error loading configuration: $e", e)
        }
    }

    /**
     * Populates the userProperties object with the values from the given Config object.
     * Returns true if the values have changed, otherwise returns false
     */
    fun saveConfig(configClass: Class<*>): Boolean {
        val newProperties = Properties()

        try {
            for (field in configClass.declaredFields) {
                if (field.name == "INSTANCE" || field.name == "logger" || field.isSynthetic || Modifier.isFinal(field.modifiers)) {
                    continue
                }

                try {
                    if (!Modifier.isStatic(field.modifiers)) {
                        continue
                    }

                    field.isAccessible = true
                    val configValue = field.get(Config)

                    logger.trace("Saving config field: {} with value: {}", field.name, configValue)
                    typedValueToPropertyValue(newProperties, field.name, field.type, configValue)

                } catch (e: IllegalArgumentException) {
                    logger.warn(e.toString())
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            throw RuntimeException("Error saving configuration: $e", e)
        }

        if (userProperties == newProperties) {
            return false
        }
        userProperties = newProperties
        return true
    }

    private fun propertyValueToTypedValue(props: Properties, name: String, type: Class<*>): Any? {
        val value = props.getProperty(name) ?: throw IllegalArgumentException("Missing configuration value: $name")

        if (type == String::class.java) return value
        if (type == Boolean::class.javaPrimitiveType) return java.lang.Boolean.parseBoolean(value)
        if (type == Int::class.javaPrimitiveType) return value.toInt()
        if (type == Float::class.javaPrimitiveType) return value.toFloat()
        if (type == Long::class.javaPrimitiveType) return value.toLong()
        if (type == Double::class.javaPrimitiveType) return value.toDouble()
        if (type == Color::class.java) {
            if (value.isEmpty()) return null
            val rgb = value.split(defaultValueDelimiter)
            if (rgb.size < 3) {
                throw IllegalArgumentException("Configuration parameter '$name' has invalid value: $value")
            }
            return Color(rgb[0].toInt(), rgb[1].toInt(), rgb[2].toInt())
        }
        if (type == HashMap::class.java) {
            if (value.isEmpty()) {
                return HashMap<String, Int>()
            }
            return value.split(sceneValuesDelimiter)
                .map {
                    val pair: List<String> = it.split(sceneValuePairDelimiter)
                    if (pair.size != 2) {
                        logger.warn("Invalid property pair: $it")
                    }
                    pair
                }
                .filter { it.size == 2 }
                .map { it[0] to it[1].toInt() }
                .toMap(HashMap())
        }
        if (type == Point::class.java) {
            val values = value.split(defaultValueDelimiter)
            if (values.size != 2) {
                throw IllegalArgumentException("Configuration parameter '$name' has invalid value: $value")
            }
            return Point(values[0].toInt(), values[1].toInt())
        }
        if (type == Dimension::class.java) {
            val values = value.split(defaultValueDelimiter)
            if (values.size != 2) {
                throw IllegalArgumentException("Configuration parameter '$name' has invalid value: $value")
            }
            return Dimension(values[0].toInt(), values[1].toInt())
        }
        if (type == Json::class.java || type == Json.TScenes::class.java || type == Json.TScene::class.java) {
            return Gson().fromJson(value, type)
        }

        throw IllegalArgumentException("Unknown configuration value type: " + type.name)
    }

    private fun typedValueToPropertyValue(props: Properties, name: String, type: Class<*>, value: Any?) {
        if (value == null) {
            props.setProperty(name, "")
            return
        }

        if (type == Color::class.java) {
            val color = value as Color
            val stringValue = listOf(color.red, color.green, color.blue).joinToString(defaultValueDelimiter)
            props.setProperty(name, stringValue)
            return
        }
        if (type == HashMap::class.java) {
            val hashmap = value as HashMap<*, *>
            val stringValue = hashmap.entries.stream()
                .map { (key, v) -> "$key$sceneValuePairDelimiter$v" }
                .toArray()
                .joinToString(sceneValuesDelimiter)

            props.setProperty(name, stringValue)
            return
        }
        if (type == Point::class.java) {
            val point = value as Point
            val stringValue = point.x.toString() + defaultValueDelimiter + point.y

            props.setProperty(name, stringValue)
            return
        }
        if (type == Dimension::class.java) {
            val dimension = value as Dimension
            val stringValue = dimension.width.toString() + defaultValueDelimiter + dimension.height

            props.setProperty(name, stringValue)
            return
        }
        if (type == Json::class.java || type == Json.TScenes::class.java || type == Json.TScene::class.java) {
            val stringValue = jsonBuilder().toJson(value)

            props.setProperty(name, stringValue)
            return
        }

        props.setProperty(name, value.toString())
    }

    private fun createNewPropertiesFile(): Boolean {
        if (userPropertiesFile.exists()) {
            return false
        }

        if (!writeToFile) {
            logger.info("writeToFile is turned off, so not creating a new file")
            return true
        }

        logger.info("Creating file: " + userPropertiesFile.absolutePath)
        userPropertiesFile.parentFile?.mkdirs()
        userPropertiesFile.createNewFile()
        return true
    }
}