package nl.sajansen.obsscenetimer.gui.dialogs

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import nl.sajansen.obsscenetimer.ApplicationInfo
import nl.sajansen.obsscenetimer.themes.AppTheme
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class InfoDialogTest {

    @Test
    fun testInfoDialogDisplaysAppInfoAndCloses() = runComposeUiTest {
        var closed = false

        setContent {
            AppTheme {
                InfoDialogContent(onClose = { closed = true })
            }
        }

        onNodeWithText(ApplicationInfo.name).assertIsDisplayed()
        onNodeWithText("By ${ApplicationInfo.author}").assertIsDisplayed()
        onNodeWithText("Source code (GitHub)").assertIsDisplayed()

        onNodeWithText("Close").performClick()
        assertTrue(closed)
    }
}
