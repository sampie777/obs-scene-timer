package nl.sajansen.obsscenetimer.gui.utils

import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import nl.sajansen.obsscenetimer.ApplicationInfo
import org.slf4j.LoggerFactory
import java.awt.Image
import java.awt.Taskbar
import java.awt.image.BufferedImage
import javax.imageio.ImageIO

private val logger = LoggerFactory.getLogger("nl.sajansen.obsscenetimer.gui.utils.IconLoader")

fun loadBufferedImageResource(path: String): BufferedImage? {
    return try {
        val stream = ApplicationInfo::class.java.getResourceAsStream(path)
        if (stream == null) {
            logger.warn("Could not find icon resource: $path")
            return null
        }
        stream.use { input ->
            ImageIO.read(input)
        }
    } catch (t: Throwable) {
        logger.warn("Failed to load icon resource: $path", t)
        null
    }
}

fun loadPainterResource(path: String): Painter? {
    return loadBufferedImageResource(path)?.let { BitmapPainter(it.toComposeImageBitmap()) }
}

fun setTaskbarIconImage(image: Image?) {
    if (image == null) return
    try {
        if (Taskbar.isTaskbarSupported()) {
            val taskbar = Taskbar.getTaskbar()
            if (taskbar.isSupported(Taskbar.Feature.ICON_IMAGE)) {
                taskbar.iconImage = image
            }
        }
    } catch (t: Throwable) {
        logger.warn("Failed to set taskbar icon image", t)
    }
}
