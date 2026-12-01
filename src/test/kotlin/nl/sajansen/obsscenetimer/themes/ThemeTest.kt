package nl.sajansen.obsscenetimer.themes

import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.mocks.ThemeMock
import org.junit.After
import java.awt.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@Suppress("DEPRECATION")
class ThemeTest {

    @After
    fun after() {
        Config.timerBackgroundColor = null
        Config.approachingLimitColor = null
        Config.exceededLimitColor = null
        Config.theme = "LightTheme"
        Theme.init()
    }

    @Test
    fun testSetAndApplyTheme() {
        Config.theme = "LightTheme"
        Theme.init()

        // Then
        assertEquals(LightTheme().BACKGROUND_COLOR, Theme.get.BACKGROUND_COLOR)
        assertFalse(Theme.isDark())

        // When
        Config.theme = "DarkTheme"
        Theme.init()

        // Then
        assertEquals(DarkTheme().BACKGROUND_COLOR, Theme.get.BACKGROUND_COLOR)
        assertTrue(Theme.isDark())
    }

    @Test
    fun testSetAndApplyNonExistingThemeDefaultsToDefaultTheme() {
        Config.theme = "NonExistingTheme"
        Theme.init()

        // Then
        assertEquals(LightTheme().BACKGROUND_COLOR, Theme.get.BACKGROUND_COLOR)
        assertFalse(Theme.isDark())
    }

    @Test
    fun testAddNewThemeAndSetAndApplyTheme() {
        Config.theme = "LightTheme"
        Theme.init()

        val initialCount = Theme.availableThemes().size
        assertEquals(LightTheme().BACKGROUND_COLOR, Theme.get.BACKGROUND_COLOR)

        // When
        Theme.addTheme("ThemeMock", "Mock Theme", ThemeMock::class.java)
        Config.theme = "ThemeMock"
        Theme.init()

        // Then
        assertEquals(initialCount + 1, Theme.availableThemes().size)
        assertEquals(Color.RED, Theme.get.BACKGROUND_COLOR)
    }

    @Test
    fun testGetDeprecatedTimerConfigColorIfCustomSpecified() {
        Config.timerBackgroundColor = Color.BLUE
        Config.approachingLimitColor = Color.GREEN
        Config.exceededLimitColor = Color.PINK

        assertEquals(Color.BLUE, Theme.getTimerDefaultBackgroundColor())
        assertEquals(Color.GREEN, Theme.getTimerApproachingBackgroundColor())
        assertEquals(Color.PINK, Theme.getTimerExceededBackgroundColor())

        assertNotNull(Config.timerBackgroundColor)
        assertNotNull(Config.approachingLimitColor)
        assertNotNull(Config.exceededLimitColor)
    }

    @Test
    fun testGetThemeTimerColorIfDefaultSpecifiedInConfig() {
        Config.timerBackgroundColor = Color(230,230,230)
        Config.approachingLimitColor = Color.ORANGE
        Config.exceededLimitColor = Color.RED

        assertEquals(Theme.get.BACKGROUND_COLOR, Theme.getTimerDefaultBackgroundColor())
        assertEquals(Theme.get.TIMER_APPROACHING_BACKGROUND_COLOR, Theme.getTimerApproachingBackgroundColor())
        assertEquals(Theme.get.TIMER_EXCEEDED_BACKGROUND_COLOR, Theme.getTimerExceededBackgroundColor())

        assertNull(Config.timerBackgroundColor)
        assertNull(Config.approachingLimitColor)
        assertNull(Config.exceededLimitColor)
    }

    @Test
    fun testGetThemeTimerColorIfNotSpecifiedInConfig() {
        Config.timerBackgroundColor = null
        Config.approachingLimitColor = null
        Config.exceededLimitColor = null

        assertEquals(Theme.get.BACKGROUND_COLOR, Theme.getTimerDefaultBackgroundColor())
        assertEquals(Theme.get.TIMER_APPROACHING_BACKGROUND_COLOR, Theme.getTimerApproachingBackgroundColor())
        assertEquals(Theme.get.TIMER_EXCEEDED_BACKGROUND_COLOR, Theme.getTimerExceededBackgroundColor())

        assertNull(Config.timerBackgroundColor)
        assertNull(Config.approachingLimitColor)
        assertNull(Config.exceededLimitColor)
    }
}