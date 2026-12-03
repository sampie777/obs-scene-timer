package nl.sajansen.obsscenetimer.objects.notifications

import java.util.Date
import java.util.UUID

enum class NotificationSeverity(val label: String) {
    INFO("Info"),
    WARNING("Warning"),
    ERROR("Error"),
}

data class Notification(
    val message: String,
    val subject: String = "",
    val severity: NotificationSeverity = NotificationSeverity.INFO,
    val isRead: Boolean = false,
    val id: String = UUID.randomUUID().toString(),
    val timestamp: Date = Date(),
) {
    override fun toString(): String {
        return "[Notification: id=$id; severity=$severity; subject=$subject; message=$message; isRead=$isRead; timestamp=$timestamp]"
    }
}

private val brTagRegex = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
private val htmlTagRegex = Regex("<[^>]*>")

fun sanitizeNotificationMessage(message: String): String {
    return message
        .replace(brTagRegex, "\n")
        .replace(htmlTagRegex, "")
}