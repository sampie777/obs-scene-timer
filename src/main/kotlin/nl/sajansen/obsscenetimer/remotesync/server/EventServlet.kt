package nl.sajansen.obsscenetimer.remotesync.server


import org.eclipse.jetty.websocket.servlet.WebSocketServlet
import org.eclipse.jetty.websocket.servlet.WebSocketServletFactory
import org.slf4j.LoggerFactory
import java.io.File
import javax.servlet.http.HttpServletRequest
import javax.servlet.http.HttpServletResponse

class EventServlet : WebSocketServlet() {
    private val logger = LoggerFactory.getLogger(EventServlet::class.java.name)

    override fun configure(factory: WebSocketServletFactory) {
        factory.register(EventSocket::class.java)
    }

    override fun doGet(req: HttpServletRequest, resp: HttpServletResponse) {
        val path = req.requestURI ?: "/"
        when (path) {
            "/", "/index.html", "/obs-scene-timer-client-v0.2.html", "/obs-scene-timer-client.html" -> {
                val htmlBytes = loadResourceBytes(
                    resourcePath = "/obs-scene-timer-client-v0.2.html",
                    fallbackFilePath = "static/obs-scene-timer-client-v0.2.html",
                )
                if (htmlBytes == null) {
                    logger.error("Could not find obs-scene-timer-client-v0.2.html resource")
                    resp.sendError(HttpServletResponse.SC_NOT_FOUND)
                    return
                }

                resp.status = HttpServletResponse.SC_OK
                resp.contentType = "text/html; charset=UTF-8"
                resp.setHeader("Cache-Control", "no-cache")
                resp.setContentLength(htmlBytes.size)
                resp.outputStream.write(htmlBytes)
            }

            "/favicon.ico" -> {
                val iconBytes = loadResourceBytes("/nl/sajansen/obsscenetimer/icon.ico")
                if (iconBytes == null) {
                    resp.sendError(HttpServletResponse.SC_NOT_FOUND)
                    return
                }

                resp.status = HttpServletResponse.SC_OK
                resp.contentType = "image/x-icon"
                resp.setContentLength(iconBytes.size)
                resp.outputStream.write(iconBytes)
            }

            else -> resp.sendError(HttpServletResponse.SC_NOT_FOUND)
        }
    }

    private fun loadResourceBytes(resourcePath: String, fallbackFilePath: String? = null): ByteArray? {
        val resourceBytes = EventServlet::class.java.getResourceAsStream(resourcePath)?.use { it.readBytes() }
        if (resourceBytes != null) {
            return resourceBytes
        }
        if (fallbackFilePath != null) {
            val file = File(fallbackFilePath)
            if (file.isFile) {
                return file.readBytes()
            }
        }
        return null
    }
}