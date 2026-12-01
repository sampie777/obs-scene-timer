package nl.sajansen.obsscenetimer.gui.dialogs

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.themes.AppTheme
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class UpdatePopupDialogTest {

    @BeforeTest
    fun before() {
        Config.updatesCheckForUpdates = true
    }

    @Test
    fun testUpdatePopupDisplaysVersionAndUpdatesConfigOnSkip() = runComposeUiTest {
        var closed = false

        setContent {
            AppTheme {
                UpdatePopupContent(
                    version = "v1.2.3",
                    onClose = { closed = true },
                )
            }
        }

        onNodeWithText("OBS Scene Timer v1.2.3 is available").assertIsDisplayed()
        onNodeWithText("Release notes").assertIsDisplayed()
        onNodeWithText("Don't check for future updates").assertIsDisplayed()

        onNodeWithTag("update_disable_checkbox").performClick()
        onNodeWithText("Skip").performClick()

        assertTrue(closed)
        assertFalse(Config.updatesCheckForUpdates)
    }
}
