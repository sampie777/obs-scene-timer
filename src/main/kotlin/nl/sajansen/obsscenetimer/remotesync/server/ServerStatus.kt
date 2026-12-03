package nl.sajansen.obsscenetimer.remotesync.server

import org.eclipse.jetty.websocket.api.Session
import java.util.concurrent.ConcurrentHashMap

object ServerStatus {
    val clients = ConcurrentHashMap<String, Session>()
}