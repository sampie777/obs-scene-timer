package nl.sajansen.obsscenetimer.objects.notifications

import nl.sajansen.obsscenetimer.AppState
import org.slf4j.LoggerFactory

object Notifications {
    private val logger = LoggerFactory.getLogger(Notifications.toString())

    private const val maxNotifications = 200
    val list: ArrayList<Notification> = ArrayList()
    var unreadNotifications: Int = 0

    fun add(notification: Notification, markAsRead: Boolean = false) {
        logger.info("Adding new notification: $notification")
        list.add(notification)
        while (list.size > maxNotifications) {
            list.removeAt(0)
        }

        if (!markAsRead) {
            unreadNotifications++
        }

        AppState.refreshNotifications()
    }

    fun add(message: String, subject: String = "", markAsRead: Boolean = false) {
        add(Notification(message, subject), markAsRead)
    }

    fun markAllAsRead() {
        logger.info("Marking all notifications as read")
        unreadNotifications = 0
        AppState.refreshNotifications()
    }

    fun clear() {
        list.clear()
        markAllAsRead()
    }

    fun popup(notification: Notification, markAsRead: Boolean = true) {
        add(notification, markAsRead)
        AppState.showPopupNotification(notification)
    }

    fun popup(message: String, subject: String = "", markAsRead: Boolean = true) {
        popup(Notification(message, subject), markAsRead)
    }
}