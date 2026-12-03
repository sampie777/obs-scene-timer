package nl.sajansen.obsscenetimer.gui.utils

import androidx.compose.ui.graphics.Color
import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.config.GroupColorPalette

object GroupColors {
    fun getColor(groupNumber: Int): Color {
        return parseHexColor(Config.getGroupColorHex(groupNumber))
    }

    fun parseHexColor(hex: String): Color {
        val normalized = GroupColorPalette.normalizeHex(hex)
            ?: GroupColorPalette.defaultHex(1)
        val rgb = normalized.substring(1).toInt(16)
        return Color(
            red = (rgb shr 16) and 0xFF,
            green = (rgb shr 8) and 0xFF,
            blue = rgb and 0xFF,
        )
    }
}
