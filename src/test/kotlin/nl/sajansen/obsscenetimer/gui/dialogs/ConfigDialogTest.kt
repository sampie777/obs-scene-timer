package nl.sajansen.obsscenetimer.gui.dialogs

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.objects.notifications.Notifications
import nl.sajansen.obsscenetimer.obs.OBSClient
import nl.sajansen.obsscenetimer.resetConfig
import nl.sajansen.obsscenetimer.themes.AppTheme
import kotlin.test.*

@OptIn(ExperimentalTestApi::class)
class ConfigDialogTest {

    private val restartedConnections = mutableListOf<Triple<String, Int, String?>>()

    @BeforeTest
    fun before() {
        resetConfig()
        Config.obsPassword = ""
        Notifications.clear()
        restartedConnections.clear()
        OBSClient.stop(true)
        OBSClient.controllerFactory = { host, port, password ->
            restartedConnections.add(Triple(host, port, password))
            null
        }
    }

    @AfterTest
    fun after() {
        OBSClient.stop(true)
        OBSClient.controllerFactory = null
        Config.obsPassword = ""
    }

    @Test
    fun testSaveAllValid() {
        Config.obsPassword = "somevalue"
        val formState = ConfigFormState()

        Config.obsPassword = ""
        assertTrue(formState.saveAll())
        assertEquals("somevalue", Config.obsPassword)
    }

    @Test
    fun testSaveAllRestartsObsClientWhenObsConnectionSettingsChange() {
        val formState = ConfigFormState()
        formState.stringValues["obsHost"] = "192.168.10.20"
        formState.stringValues["obsPort"] = "4456"
        formState.stringValues["obsPassword"] = "newpass"

        assertTrue(formState.saveAll())

        assertEquals(listOf(Triple<String, Int, String?>("192.168.10.20", 4456, "newpass")), restartedConnections)
    }

    @Test
    fun testSaveAllDoesNotRestartObsClientWhenUnrelatedSettingChanges() {
        val formState = ConfigFormState()
        formState.stringValues["timerCountUpFontSize"] = "90"

        assertTrue(formState.saveAll())

        assertTrue(restartedConnections.isEmpty())
    }

    @Test
    fun testSaveAllInvalidRejectsEmptyHost() {
        Config.obsHost = ""
        val formState = ConfigFormState()

        Config.obsHost = "somevalue"
        assertFalse(formState.saveAll())
        assertEquals("somevalue", Config.obsHost)
        assertTrue(formState.validationErrors.isNotEmpty())
        assertTrue(restartedConnections.isEmpty())
    }

    @Test
    fun testInitialInvalidValueTriggersNotification() {
        Notifications.clear()
        Config.set("timerCountUpFontSize", -9000)

        ConfigFormState()

        assertEquals(1, Notifications.unreadNotifications)
        assertTrue(Notifications.list[0].message.contains("timerCountUpFontSize"))
    }

    @Test
    fun testConfigDialogContentDisplaysValidationBannerAndHandlesCancel() = runComposeUiTest {
        Config.obsHost = ""
        val formState = ConfigFormState()
        var saved = false
        var cancelled = false

        setContent {
            AppTheme {
                ConfigDialogContent(
                    formState = formState,
                    onSave = {
                        if (formState.saveAll()) {
                            saved = true
                        }
                    },
                    onCancel = { cancelled = true },
                )
            }
        }

        onNodeWithText("Save").performClick()
        assertFalse(saved)
        assertTrue(formState.validationErrors.isNotEmpty())

        onNodeWithText("Cancel").performClick()
        assertTrue(cancelled)
    }
}
