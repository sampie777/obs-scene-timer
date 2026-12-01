package nl.sajansen.obsscenetimer.themes

import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.mocks.ThemeMock
import org.junit.After
import java.awt.Color
import java.awt.GraphicsEnvironment
import javax.swing.JFrame
import javax.swing.JMenu
import javax.swing.JMenuBar
import javax.swing.JMenuItem
import kotlin.test.*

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
        Config.timerBackgroundColor = Color(230, 230, 230)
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

    @Test
    fun testApplyMacOsApplicationAppearanceSetsPropertyOnMacOs() {
        val previous = System.getProperty("apple.awt.application.appearance")
        try {
            applyMacOsApplicationAppearance(isDark = true)
            if (isMacOs()) {
                assertEquals("NSAppearanceNameDarkAqua", System.getProperty("apple.awt.application.appearance"))
            }

            applyMacOsApplicationAppearance(isDark = false)
            if (isMacOs()) {
                assertEquals("NSAppearanceNameAqua", System.getProperty("apple.awt.application.appearance"))
            }
        } finally {
            if (previous == null) {
                System.clearProperty("apple.awt.application.appearance")
            } else {
                System.setProperty("apple.awt.application.appearance", previous)
            }
        }
    }

    @Test
    fun testApplyWindowThemeBackgroundThemesWindowRootPaneAndMenuBar() {
        if (GraphicsEnvironment.isHeadless()) return

        val previousAppearance = System.getProperty("apple.awt.application.appearance")
        val frame = JFrame()
        try {
            val menu = JMenu("Application")
            val item = JMenuItem("Settings")
            menu.add(item)
            val menuBar = JMenuBar().apply { add(menu) }
            frame.jMenuBar = menuBar

            applyMacOsApplicationAppearance(isDark = true)
            val darkTheme = DarkTheme()
            applyWindowThemeBackground(
                window = frame,
                backgroundColor = darkTheme.BACKGROUND_COLOR,
                isDark = true,
            )

            assertEquals(darkTheme.BACKGROUND_COLOR, frame.background)
            assertEquals(darkTheme.BACKGROUND_COLOR, frame.rootPane.background)
            assertEquals("NSAppearanceNameDarkAqua", frame.rootPane.getClientProperty("apple.awt.windowAppearance"))
            if (isMacOs()) {
                assertEquals(true, frame.rootPane.getClientProperty("apple.awt.transparentTitleBar"))
            }
            assertEquals(darkTheme.BACKGROUND_COLOR, menuBar.background)
            assertEquals(darkTheme.FONT_COLOR, menuBar.foreground)
            assertEquals(darkTheme.BACKGROUND_COLOR, item.background)
            assertEquals(darkTheme.FONT_COLOR, item.foreground)
        } finally {
            frame.dispose()
            if (previousAppearance == null) {
                System.clearProperty("apple.awt.application.appearance")
            } else {
                System.setProperty("apple.awt.application.appearance", previousAppearance)
            }
        }
    }
}