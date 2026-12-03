package nl.sajansen.obsscenetimer.config

import nl.sajansen.obsscenetimer.mocks.ConfigMock
import java.io.File
import java.nio.file.Files
import kotlin.test.*

class PropertyLoaderTest {
    private val originalPropertiesFile = PropertyLoader.getPropertiesFile()
    private val originalWriteToFile = PropertyLoader.writeToFile

    @BeforeTest
    fun before() {
        ConfigMock.stringProperty1 = "stringValue1"
        ConfigMock.stringProperty2 = "stringValue2"
        ConfigMock.longProperty1 = 100
        ConfigMock.nullableStringProperty1 = null
        ConfigMock.pointProperty1 = ConfigPoint(5, 6)
        ConfigMock.dimensionProperty1 = ConfigDimension(10, 11)
    }

    @AfterTest
    fun after() {
        PropertyLoader.setPropertiesFileForTest(originalPropertiesFile)
        PropertyLoader.writeToFile = originalWriteToFile
    }

    @Test
    fun testSavePropertiesForConfig() {
        PropertyLoader.saveConfig(ConfigMock::class.java)

        assertEquals("stringValue1", PropertyLoader.getUserProperties().getProperty("stringProperty1"))
        assertEquals("stringValue2", PropertyLoader.getUserProperties().getProperty("stringProperty2"))
        assertEquals("100", PropertyLoader.getUserProperties().getProperty("longProperty1"))
        assertEquals("5,6", PropertyLoader.getUserProperties().getProperty("pointProperty1"))
        assertEquals("10,11", PropertyLoader.getUserProperties().getProperty("dimensionProperty1"))
    }

    @Test
    fun testLoadPropertiesForConfig() {
        PropertyLoader.getUserProperties().setProperty("stringProperty1", "stringValue1.1")
        PropertyLoader.getUserProperties().setProperty("stringProperty2", "stringValue2.1")
        PropertyLoader.getUserProperties().setProperty("longProperty1", "200")
        PropertyLoader.getUserProperties().setProperty("pointProperty1", "15,16")
        PropertyLoader.getUserProperties().setProperty("dimensionProperty1", "20,21")

        PropertyLoader.loadConfig(ConfigMock::class.java)

        assertEquals("stringValue1.1", PropertyLoader.getUserProperties().getProperty("stringProperty1"))
        assertEquals("stringValue2.1", PropertyLoader.getUserProperties().getProperty("stringProperty2"))
        assertEquals("200", PropertyLoader.getUserProperties().getProperty("longProperty1"))
        assertEquals("15,16", PropertyLoader.getUserProperties().getProperty("pointProperty1"))
        assertEquals("20,21", PropertyLoader.getUserProperties().getProperty("dimensionProperty1"))

        assertEquals("stringValue1.1", ConfigMock.stringProperty1)
        assertEquals("stringValue2.1", ConfigMock.stringProperty2)
        assertEquals(200, ConfigMock.longProperty1)
        assertEquals(ConfigPoint(15, 16), ConfigMock.pointProperty1)
        assertEquals(ConfigDimension(20, 21), ConfigMock.dimensionProperty1)
    }

    @Test
    fun testLoadPropertiesForConfigWithAbsentValues() {
        PropertyLoader.getUserProperties().remove("stringProperty1")
        PropertyLoader.getUserProperties().remove("stringProperty2")
        PropertyLoader.getUserProperties().remove("longProperty1")
        PropertyLoader.getUserProperties().remove("pointProperty1")
        PropertyLoader.getUserProperties().remove("dimensionProperty1")

        PropertyLoader.loadConfig(ConfigMock::class.java)

        assertEquals(null, PropertyLoader.getUserProperties().getProperty("stringProperty1"))
        assertEquals(null, PropertyLoader.getUserProperties().getProperty("stringProperty2"))
        assertEquals(null, PropertyLoader.getUserProperties().getProperty("longProperty1"))
        assertEquals(null, PropertyLoader.getUserProperties().getProperty("pointProperty1"))
        assertEquals(null, PropertyLoader.getUserProperties().getProperty("dimensionProperty1"))

        assertEquals("stringValue1", ConfigMock.stringProperty1)
        assertEquals("stringValue2", ConfigMock.stringProperty2)
        assertEquals(100, ConfigMock.longProperty1)
        assertEquals(ConfigPoint(5, 6), ConfigMock.pointProperty1)
        assertEquals(ConfigDimension(10, 11), ConfigMock.dimensionProperty1)
    }

    @Test
    fun testLoadPropertiesForConfigWithHashmapNoItems() {
        PropertyLoader.getUserProperties().setProperty("hashMapProperty1", "")

        PropertyLoader.loadConfig(ConfigMock::class.java)

        assertEquals(0, ConfigMock.hashMapProperty1.size)
    }

    @Test
    fun testLoadPropertiesForConfigWithHashmapOneItem() {
        PropertyLoader.getUserProperties().setProperty("hashMapProperty1", "Scene 1%=>10")

        PropertyLoader.loadConfig(ConfigMock::class.java)

        assertEquals(1, ConfigMock.hashMapProperty1.size)
        assertTrue(ConfigMock.hashMapProperty1.containsKey("Scene 1"))
        assertEquals(10, ConfigMock.hashMapProperty1["Scene 1"])
    }

    @Test
    fun testLoadPropertiesForConfigWithHashmapMultipleItems() {
        PropertyLoader.getUserProperties().setProperty("hashMapProperty1", "Scene 1%=>10%;;Scene 2%=>20")

        PropertyLoader.loadConfig(ConfigMock::class.java)

        assertEquals(2, ConfigMock.hashMapProperty1.size)
        assertTrue(ConfigMock.hashMapProperty1.containsKey("Scene 1"))
        assertTrue(ConfigMock.hashMapProperty1.containsKey("Scene 2"))
        assertEquals(10, ConfigMock.hashMapProperty1["Scene 1"])
        assertEquals(20, ConfigMock.hashMapProperty1["Scene 2"])
    }

    @Test
    fun testSavePropertiesWithNullValue() {
        ConfigMock.nullableStringProperty1 = null

        PropertyLoader.saveConfig(ConfigMock::class.java)

        assertEquals("", PropertyLoader.getUserProperties().getProperty("nullableStringProperty1"))
    }

    @Test
    fun testSaveConfigReturnsTrueForNewChanges() {
        PropertyLoader.saveConfig(ConfigMock::class.java)

        ConfigMock.stringProperty1 = "newValue"

        assertTrue(PropertyLoader.saveConfig(ConfigMock::class.java))
        assertEquals("newValue", PropertyLoader.getUserProperties().getProperty("stringProperty1"))
        assertEquals("stringValue2", PropertyLoader.getUserProperties().getProperty("stringProperty2"))
        assertEquals("100", PropertyLoader.getUserProperties().getProperty("longProperty1"))
    }

    @Test
    fun testSaveConfigReturnsFalseForNoChanges() {
        PropertyLoader.saveConfig(ConfigMock::class.java)

        assertFalse(PropertyLoader.saveConfig(ConfigMock::class.java))
        assertEquals("stringValue1", PropertyLoader.getUserProperties().getProperty("stringProperty1"))
        assertEquals("stringValue2", PropertyLoader.getUserProperties().getProperty("stringProperty2"))
        assertEquals("100", PropertyLoader.getUserProperties().getProperty("longProperty1"))
    }

    @Test
    fun testSaveCreatesMissingParentDirectories() {
        val tempDir = Files.createTempDirectory("obs-scene-timer-prop-test-").toFile()
        try {
            val targetFile = tempDir.resolve("nested/app-data/obs-scene-timer.properties")
            PropertyLoader.setPropertiesFileForTest(targetFile)
            PropertyLoader.writeToFile = true
            PropertyLoader.saveConfig(ConfigMock::class.java)

            PropertyLoader.save()

            assertTrue(targetFile.exists())
            assertTrue(targetFile.readText().contains("stringProperty1=stringValue1"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testLoadMigratesLegacyPropertiesFileWithoutDeletingIt() {
        val tempDir = Files.createTempDirectory("obs-scene-timer-migrate-test-").toFile()
        try {
            val legacyFile = tempDir.resolve("legacy/obs-scene-timer.properties").apply {
                parentFile.mkdirs()
                writeText("stringProperty1=migratedValue\n")
            }
            val targetFile = tempDir.resolve("appdata/OBS Scene Timer/obs-scene-timer.properties")
            PropertyLoader.setPropertiesFileForTest(targetFile, legacyFile)
            PropertyLoader.writeToFile = true

            PropertyLoader.load()

            assertTrue(targetFile.exists())
            assertTrue(legacyFile.exists())
            assertEquals("migratedValue", PropertyLoader.getUserProperties().getProperty("stringProperty1"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testSaveAndLoadGroupNamesInConfig() {
        val tempDir = Files.createTempDirectory("obs-scene-timer-group-names-test-").toFile()
        try {
            val targetFile = tempDir.resolve("obs-scene-timer.properties")
            PropertyLoader.setPropertiesFileForTest(targetFile)
            PropertyLoader.writeToFile = true

            Config.groupNames.names.clear()
            Config.setGroupName(1, "Intro")
            Config.setGroupName(3, "Cameras")
            Config.save()

            Config.groupNames.names.clear()
            PropertyLoader.load()
            PropertyLoader.loadConfig(Config::class.java)

            assertEquals("Intro", Config.getGroupName(1))
            assertEquals("2", Config.getGroupName(2))
            assertEquals("Cameras", Config.getGroupName(3))
        } finally {
            Config.groupNames.names.clear()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testSaveAndLoadGroupColorsInConfig() {
        val tempDir = Files.createTempDirectory("obs-scene-timer-group-colors-test-").toFile()
        try {
            val targetFile = tempDir.resolve("obs-scene-timer.properties")
            PropertyLoader.setPropertiesFileForTest(targetFile)
            PropertyLoader.writeToFile = true

            Config.groupColors.colors.clear()
            Config.setGroupColorHex(1, "#0EA5E9")
            Config.setGroupColorHex(3, "#F43F5E")
            Config.save()

            Config.groupColors.colors.clear()
            PropertyLoader.load()
            PropertyLoader.loadConfig(Config::class.java)

            assertEquals("#0EA5E9", Config.getGroupColorHex(1))
            assertEquals(GroupColorPalette.defaultHex(2), Config.getGroupColorHex(2))
            assertEquals("#F43F5E", Config.getGroupColorHex(3))
        } finally {
            Config.groupColors.colors.clear()
            tempDir.deleteRecursively()
        }
    }
}