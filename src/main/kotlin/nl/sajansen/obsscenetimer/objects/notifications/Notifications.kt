package nl.sajansen.obsscenetimer.objects.notifications

import nl.sajansen.obsscenetimer.AppState
import org.slf4j.LoggerFactory

object Notifications {
    private val logger = LoggerFactory.getLogger(toString())
    private val lock = Any()

    private const val maxNotifications = 200
    val list: ArrayList<Notification> = ArrayList()
    val unreadNotifications: Int
        get() = synchronized(lock) { list.count { !it.isRead } }

    fun snapshot(): List<Notification> {
        return synchronized(lock) { list.toList() }
    }

    fun add(notification: Notification, markAsRead: Boolean = false) {
        val entry = if (markAsRead && !notification.isRead) {
            notification.copy(isRead = true)
        } else {
            notification
        }

        logger.info("Adding new notification: $entry")
        synchronized(lock) {
            list.add(entry)
            while (list.size > maxNotifications) {
                list.removeAt(0)
            }
        }

        AppState.refreshNotifications()
    }

    fun add(
        message: String,
        subject: String = "",
        markAsRead: Boolean = false,
        severity: NotificationSeverity = NotificationSeverity.INFO,
    ) {
        add(
            Notification(
                message = message,
                subject = subject,
                severity = severity,
                isRead = markAsRead,
            ),
            markAsRead = markAsRead,
        )
    }

    fun markAsRead(id: String) {
        val updated = synchronized(lock) {
            val index = list.indexOfFirst { it.id == id }
            if (index < 0 || list[index].isRead) {
                false
            } else {
                list[index] = list[index].copy(isRead = true)
                true
            }
        }

        if (updated) {
            logger.info("Marking notification as read: $id")
            AppState.refreshNotifications()
        }
    }

    fun markAllAsRead() {
        logger.info("Marking all notifications as read")
        synchronized(lock) {
            for (i in list.indices) {
                if (!list[i].isRead) {
                    list[i] = list[i].copy(isRead = true)
                }
            }
        }
        AppState.refreshNotifications()
    }

    fun dismiss(id: String) {
        val removed = synchronized(lock) {
            list.removeIf { it.id == id }
        }

        if (removed) {
            logger.info("Dismissing notification: $id")
            AppState.refreshNotifications()
        }
    }

    fun clear() {
        synchronized(lock) {
            list.clear()
        }
        markAllAsRead()
    }

    fun popup(notification: Notification, markAsRead: Boolean = true) {
        val entry = if (markAsRead && !notification.isRead) {
            notification.copy(isRead = true)
        } else {
            notification
        }
        add(entry, markAsRead)
        AppState.showPopupNotification(entry)
    }

    fun popup(
        message: String,
        subject: String = "",
        markAsRead: Boolean = true,
        severity: NotificationSeverity = NotificationSeverity.INFO,
    ) {
        popup(
            Notification(
                message = message,
                subject = subject,
                severity = severity,
                isRead = markAsRead,
            ),
            markAsRead = markAsRead,
        )
    }
}