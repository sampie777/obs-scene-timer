package nl.sajansen.obsscenetimer.gui.dialogs

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.objects.notifications.Notifications
import nl.sajansen.obsscenetimer.resetConfig
import nl.sajansen.obsscenetimer.themes.AppTheme
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ConfigDialogTest {

    @BeforeTest
    fun before() {
        resetConfig()
        Notifications.clear()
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
    fun testSaveAllInvalidRejectsEmptyHost() {
        Config.obsHost = ""
        val formState = ConfigFormState()

        Config.obsHost = "somevalue"
        assertFalse(formState.saveAll())
        assertEquals("somevalue", Config.obsHost)
        assertTrue(formState.validationErrors.isNotEmpty())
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
