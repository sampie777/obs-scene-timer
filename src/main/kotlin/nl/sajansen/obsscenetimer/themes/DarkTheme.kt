package nl.sajansen.obsscenetimer.themes

import java.awt.Color

open class DarkTheme : BaseTheme() {
    override val FONT_FAMILY = "Dialog"
    override val FONT_COLOR = Color(200, 200, 200)
    override val LINK_FONT_COLOR = Color(106, 149, 239)
    override val BACKGROUND_COLOR = Color(16, 16, 16)
    override val TEXT_FIELD_BACKGROUND_COLOR = Color(26, 26, 26)
    override val LIST_BACKGROUND_COLOR = Color(24, 24, 24)
    override val BUTTON_BACKGROUND_COLOR = Color(30, 30, 30)
    override val TABLE_HEADER_BACKGROUND_COLOR = Color(16, 16, 16)
    override val TABLE_BACKGROUND_COLOR = Color(26, 26, 26)

    override val BORDER_COLOR = Color(62, 62, 62)
    override val MENU_BAR_BORDER_COLOR = Color(34, 34, 34)

    override val LIST_SELECTION_FONT_COLOR_LIGHT = Color(200, 200, 200)
    override val LIST_SELECTION_FONT_COLOR_DARK = Color(51, 51, 51)
    override val LIST_SELECTION_BACKGROUND_COLOR = Color(54, 62, 72)
    override val LIST_SELECTION_FONT_COLOR_DEFAULT = LIST_SELECTION_FONT_COLOR_LIGHT

    override val TIMER_APPROACHING_FONT_COLOR = Color(51, 51, 51)
    override val TIMER_APPROACHING_BACKGROUND_COLOR = Color(201, 127, 0)
    override val TIMER_EXCEEDED_FONT_COLOR = Color(51, 51, 51)
    override val TIMER_EXCEEDED_BACKGROUND_COLOR = Color(255, 0, 0)

    override val NOTIFICATIONS_BUTTON_ICON_DEFAULT =
        "/nl/sajansen/obsscenetimer/notification-bell-empty-inverted-24.png"
    override val NOTIFICATIONS_BUTTON_ICON_ALERT = "/nl/sajansen/obsscenetimer/notification-bell-yellow-inverted-24.png"
}