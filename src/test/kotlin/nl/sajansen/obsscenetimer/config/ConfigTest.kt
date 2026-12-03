package nl.sajansen.obsscenetimer.config

import nl.sajansen.obsscenetimer.objects.TScene
import nl.sajansen.obsscenetimer.objects.notifications.Notifications
import nl.sajansen.obsscenetimer.obs.OBSState
import nl.sajansen.obsscenetimer.resetConfig
import kotlin.test.*

class ConfigTest {

    @BeforeTest
    fun before() {
        resetConfig()
        Notifications.clear()
    }

    @Test
    fun testConfigGetExistingKey() {
        Config.obsHost = "x"

        assertEquals("x", Config.get("obsHost"))
        assertTrue(Notifications.list.isEmpty())
    }

    @Test
    fun testConfigGetNonExistingKey() {
        assertNull(Config.get("nonexistingkey"))
        assertEquals(1, Notifications.list.size)
        assertEquals(
            "Could not get configuration setting: nonexistingkey (nonexistingkey)",
            Notifications.list[0].message
        )
    }

    @Test
    fun testConfigSetExistingKey() {
        Config.obsHost = "x"

        Config.set("obsHost", "new")
        assertEquals("new", Config.obsHost)
        assertTrue(Notifications.list.isEmpty())
    }

    @Test
    fun testConfigSetNonExistingKey() {
        Config.set("nonexistingkey", "x")

        assertEquals(1, Notifications.list.size)
        assertEquals(
            "Could not set configuration setting: nonexistingkey (nonexistingkey)",
            Notifications.list[0].message
        )
        assertNull(Config.get("nonexistingkey"))
    }

    @Test
    fun testEnableWriteToFileSetTrue() {
        PropertyLoader.writeToFile = false

        Config.enableWriteToFile(true)

        assertTrue(PropertyLoader.writeToFile)
    }

    @Test
    fun testEnableWriteToFileSetFalse() {
        PropertyLoader.writeToFile = true

        Config.enableWriteToFile(false)

        assertFalse(PropertyLoader.writeToFile)
    }

    @Test
    fun testGroupNamesDefaultToNumbersAndSupportCustomNames() {
        assertEquals("1", Config.getGroupName(1))
        assertEquals("32", Config.getGroupName(32))

        Config.setGroupName(1, "  Intro  ")
        assertEquals("Intro", Config.getGroupName(1))
        assertEquals("Intro", Config.groupNames.names[1])

        Config.setGroupName(1, "   ")
        assertEquals("1", Config.getGroupName(1))
        assertFalse(Config.groupNames.names.containsKey(1))

        Config.setGroupName(2, "Main")
        Config.setGroupName(2, "2")
        assertEquals("2", Config.getGroupName(2))
        assertFalse(Config.groupNames.names.containsKey(2))
    }

    @Test
    fun testDeleteGroupShiftsSubsequentNamesAndSceneGroups() {
        val scene1 = TScene("Scene 1").apply {
            addToGroup(1)
            addToGroup(2)
        }
        val scene2 = TScene("Scene 2").apply {
            addToGroup(2)
            addToGroup(3)
        }
        OBSState.scenes.clear()
        OBSState.scenes.addAll(listOf(scene1, scene2))
        Config.setGroupName(1, "Intro")
        Config.setGroupName(2, "Middle")
        Config.setGroupName(3, "Outro")
        Config.groupCount = 3

        Config.deleteGroup(groupNumber = 2, currentGroupCount = 3)

        assertEquals(2, Config.groupCount)
        assertEquals("Intro", Config.getGroupName(1))
        assertEquals("Outro", Config.getGroupName(2))
        assertEquals("3", Config.getGroupName(3))
        assertEquals(setOf(1), scene1.groups)
        assertEquals(setOf(2), scene2.groups)
    }
}