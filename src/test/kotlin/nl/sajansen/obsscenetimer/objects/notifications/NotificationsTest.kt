package nl.sajansen.obsscenetimer.objects.notifications

import kotlin.test.*


class NotificationsTest {

    @BeforeTest
    fun before() {
        Notifications.clear()
    }

    @Test
    fun testClearNotifications() {
        Notifications.add("message", "subject")
        Notifications.add("message", "subject")
        assertEquals(2, Notifications.unreadNotifications)
        assertEquals(2, Notifications.list.size)

        Notifications.clear()

        assertEquals(0, Notifications.unreadNotifications)
        assertEquals(0, Notifications.list.size)
    }

    @Test
    fun testAddNotificationObject() {
        val notification = Notification("message", "subject")
        Notifications.add(notification)

        assertEquals(1, Notifications.unreadNotifications)
        assertEquals(1, Notifications.list.size)
        assertEquals("message", Notifications.list[0].message)
        assertEquals("subject", Notifications.list[0].subject)
        assertEquals(NotificationSeverity.INFO, Notifications.list[0].severity)
        assertFalse(Notifications.list[0].isRead)
        assertEquals(notification, Notifications.list[0])
    }

    @Test
    fun testAddNotificationUsingArguments() {
        Notifications.add("message", "subject", severity = NotificationSeverity.ERROR)

        assertEquals(1, Notifications.unreadNotifications)
        assertEquals(1, Notifications.list.size)
        assertEquals("message", Notifications.list[0].message)
        assertEquals("subject", Notifications.list[0].subject)
        assertEquals(NotificationSeverity.ERROR, Notifications.list[0].severity)
    }

    @Test
    fun testAddNotificationWithoutNotifying() {
        Notifications.add("message", "subject", markAsRead = true)

        assertEquals(0, Notifications.unreadNotifications)
        assertEquals(1, Notifications.list.size)
        assertTrue(Notifications.list[0].isRead)
    }

    @Test
    fun testUniqueNotificationIds() {
        Notifications.add("first", "OBS")
        Notifications.add("second", "OBS")

        assertNotEquals(Notifications.list[0].id, Notifications.list[1].id)
    }

    @Test
    fun testMarkSingleNotificationAsReadAndMarkAllAsRead() {
        Notifications.add("first", "OBS", severity = NotificationSeverity.WARNING)
        Notifications.add("second", "Timer", severity = NotificationSeverity.ERROR)
        val firstId = Notifications.list[0].id
        val secondId = Notifications.list[1].id

        Notifications.markAsRead(firstId)

        assertEquals(1, Notifications.unreadNotifications)
        assertTrue(Notifications.list.first { it.id == firstId }.isRead)
        assertFalse(Notifications.list.first { it.id == secondId }.isRead)

        Notifications.markAllAsRead()

        assertEquals(0, Notifications.unreadNotifications)
        assertTrue(Notifications.list.all { it.isRead })
    }

    @Test
    fun testDismissNotificationRemovesOnlyMatchingItem() {
        Notifications.add("first", "OBS")
        Notifications.add("second", "Timer")
        val firstId = Notifications.list[0].id
        val secondId = Notifications.list[1].id

        Notifications.dismiss(firstId)

        assertEquals(1, Notifications.list.size)
        assertEquals(1, Notifications.unreadNotifications)
        assertEquals(secondId, Notifications.list[0].id)
    }

    @Test
    fun testSnapshotReturnsIndependentCopy() {
        Notifications.add("first", "OBS")
        val snap = Notifications.snapshot()
        Notifications.add("second", "OBS")

        assertEquals(1, snap.size)
        assertEquals(2, Notifications.list.size)
    }
}