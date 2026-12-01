package nl.sajansen.obsscenetimer.objects.notifications

import nl.sajansen.obsscenetimer.GUI
import nl.sajansen.obsscenetimer.gui.mainFrame.MainFrame
import org.slf4j.LoggerFactory
import java.awt.EventQueue
import javax.swing.JOptionPane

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

        GUI.refreshNotifications()
    }

    fun add(message: String, subject: String = "", markAsRead: Boolean = false) {
        add(Notification(message, subject), markAsRead)
    }

    fun markAllAsRead() {
        logger.info("Marking all notifications as read")
        unreadNotifications = 0
        GUI.refreshNotifications()
    }

    fun clear() {
        list.clear()
        markAllAsRead()
    }

    fun popup(notification: Notification, markAsRead: Boolean = true) {
        add(notification, markAsRead)

        EventQueue.invokeLater {
            JOptionPane.showMessageDialog(
                MainFrame.getInstance(),
                notification.message,
                notification.subject,
                JOptionPane.PLAIN_MESSAGE
            )
        }
    }

    fun popup(message: String, subject: String = "", markAsRead: Boolean = true) {
        popup(Notification(message, subject), markAsRead)
    }
}