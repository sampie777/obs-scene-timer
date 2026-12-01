package nl.sajansen.obsscenetimer.gui.utils

import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import nl.sajansen.obsscenetimer.ApplicationInfo
import org.slf4j.LoggerFactory
import javax.imageio.ImageIO

private val logger = LoggerFactory.getLogger("nl.sajansen.obsscenetimer.gui.utils.IconLoader")

fun loadPainterResource(path: String): Painter? {
    return try {
        val stream = ApplicationInfo::class.java.getResourceAsStream(path)
        if (stream == null) {
            logger.warn("Could not find icon resource: $path")
            return null
        }
        stream.use { input ->
            val bufferedImage = ImageIO.read(input) ?: return null
            BitmapPainter(bufferedImage.toComposeImageBitmap())
        }
    } catch (t: Throwable) {
        logger.warn("Failed to load icon resource: $path", t)
        null
    }
}
