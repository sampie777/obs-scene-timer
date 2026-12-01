package nl.sajansen.obsscenetimer.themes

import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.objects.notifications.Notifications
import nl.sajansen.obsscenetimer.utils.Rollbar
import org.slf4j.LoggerFactory
import java.awt.Color


object Theme {
    private val logger = LoggerFactory.getLogger(Theme::class.java.name)

    lateinit var get: BaseTheme
    private val themeList: ArrayList<ThemeWrapper> = arrayListOf(
        ThemeWrapper("LightTheme", "Light", LightTheme::class.java),
        ThemeWrapper("DarkTheme", "Dark", DarkTheme::class.java)
    )

    init {
        set(Config.theme)
    }

    fun init() {
        set(Config.theme)
    }

    private fun set(themeInternalName: String) {
        try {
            val newTheme = loadTheme(themeInternalName)
            if (newTheme == null) {
                logger.warn("Could not find theme '$themeInternalName'. Using default theme.")

                if (themeList.size == 0) {
                    throw IndexOutOfBoundsException("No themes available")
                }

                get = loadTheme(themeList[0].internalName)!!
                return
            }

            get = newTheme
        } catch (e: Exception) {
            logger.error("Failed to set theme to '$themeInternalName'. ${e.localizedMessage}")
            Rollbar.error(e, "Failed to set theme to '$themeInternalName'")
            e.printStackTrace()
            Notifications.add("Failed to set theme to '$themeInternalName': ${e.localizedMessage}", "Theme")
        }
    }

    private fun loadTheme(themeInternalName: String): BaseTheme? {
        val themeWrapper = themeList.find { themeInternalName == it.internalName } ?: return null
        return themeWrapper.clazz.getDeclaredConstructor().newInstance() as BaseTheme
    }

    fun availableThemes(): List<ThemeWrapper> {
        return themeList
    }

    fun addTheme(themeInternalName: String, themeDisplayName: String, themeClass: Class<*>) {
        themeList.add(ThemeWrapper(themeInternalName, themeDisplayName, themeClass))
    }

    fun isDark(): Boolean = get is DarkTheme || Config.theme == "DarkTheme"

    @Suppress("DEPRECATION")
    fun getTimerDefaultBackgroundColor(): Color {
        if (Config.timerBackgroundColor == null) {
            return get.BACKGROUND_COLOR
        }

        // Compare config color with the default color
        if (Config.timerBackgroundColor != Color(230, 230, 230)) {
            return Config.timerBackgroundColor!!
        }

        Config.timerBackgroundColor = null
        return get.BACKGROUND_COLOR
    }

    @Suppress("DEPRECATION")
    fun getTimerApproachingBackgroundColor(): Color {
        if (Config.approachingLimitColor == null) {
            return get.TIMER_APPROACHING_BACKGROUND_COLOR
        }

        // Compare config color with the default color
        if (Config.approachingLimitColor != Color.ORANGE) {
            return Config.approachingLimitColor!!
        }

        Config.approachingLimitColor = null
        return get.TIMER_APPROACHING_BACKGROUND_COLOR
    }

    @Suppress("DEPRECATION")
    fun getTimerExceededBackgroundColor(): Color {
        if (Config.exceededLimitColor == null) {
            return get.TIMER_EXCEEDED_BACKGROUND_COLOR
        }

        // Compare config color with the default color
        if (Config.exceededLimitColor != Color.RED) {
            return Config.exceededLimitColor!!
        }

        Config.exceededLimitColor = null
        return get.TIMER_EXCEEDED_BACKGROUND_COLOR
    }
}