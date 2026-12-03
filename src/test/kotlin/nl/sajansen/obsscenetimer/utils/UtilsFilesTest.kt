package nl.sajansen.obsscenetimer.utils

import nl.sajansen.obsscenetimer.resetConfig
import org.junit.Before
import org.junit.Test
import java.io.File
import kotlin.test.assertEquals

class UtilsFilesTest {

    @Before
    fun before() {
        resetConfig()
    }

    @Test
    fun testGetVideoLength() {
        val filename =
            File(javaClass.classLoader.getResource("nl/sajansen/obsscenetimer/video2seconds.mkv")!!.file).absolutePath

        assertEquals(2, getVideoLength(filename))
    }

    @Test
    fun testGetVideoLengthForNonExistingVideo() {
        val filename = "nonexistingfile"

        assertEquals(0, getVideoLength(filename))
    }

    @Test
    fun testGetAppDataDirectoryMacOs() {
        val dir = getAppDataDirectory(
            osName = "Mac OS X",
            userHome = "/Users/testuser",
            appDataEnv = null,
            xdgConfigHomeEnv = null,
        )

        assertEquals(
            File("/Users/testuser").resolve("Library").resolve("Application Support").resolve("OBS Scene Timer"),
            dir,
        )
    }

    @Test
    fun testGetAppDataDirectoryWindowsWithAppDataAndFallback() {
        val withEnv = getAppDataDirectory(
            osName = "Windows 11",
            userHome = "/Users/testuser",
            appDataEnv = "/custom/AppData/Roaming",
            xdgConfigHomeEnv = null,
        )
        assertEquals(File("/custom/AppData/Roaming").resolve("OBS Scene Timer"), withEnv)

        val fallback = getAppDataDirectory(
            osName = "Windows 11",
            userHome = "/Users/testuser",
            appDataEnv = "  ",
            xdgConfigHomeEnv = null,
        )
        assertEquals(
            File("/Users/testuser").resolve("AppData").resolve("Roaming").resolve("OBS Scene Timer"),
            fallback,
        )
    }

    @Test
    fun testGetAppDataDirectoryLinuxWithXdgConfigHomeAndFallback() {
        val withEnv = getAppDataDirectory(
            osName = "Linux",
            userHome = "/home/testuser",
            appDataEnv = null,
            xdgConfigHomeEnv = "/home/testuser/.xdg-config",
        )
        assertEquals(File("/home/testuser/.xdg-config").resolve("obs-scene-timer"), withEnv)

        val fallback = getAppDataDirectory(
            osName = "Linux",
            userHome = "/home/testuser",
            appDataEnv = null,
            xdgConfigHomeEnv = "",
        )
        assertEquals(File("/home/testuser").resolve(".config").resolve("obs-scene-timer"), fallback)
    }

}