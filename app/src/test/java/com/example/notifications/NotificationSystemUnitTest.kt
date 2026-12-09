package com.example.notifications

import com.example.data.model.NotificationPreferences
import com.example.data.model.SystemSettings
import com.example.utils.EthiopianCalendarUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationSystemUnitTest {

    @Test
    fun quietHours_disabled_alwaysReturnsFalse() {
        val prefs = NotificationPreferences(
            quietHoursEnabled = false,
            quietStartHour = 22,
            quietStartMinute = 0,
            quietEndHour = 7,
            quietEndMinute = 0
        )
        assertFalse(NotificationPreferencesStore.isWithinQuietHours(23, 30, prefs))
        assertFalse(NotificationPreferencesStore.isWithinQuietHours(2, 0, prefs))
    }

    @Test
    fun quietHours_overnightRange_evaluatesCorrectly() {
        val prefs = NotificationPreferences(
            quietHoursEnabled = true,
            quietStartHour = 22,
            quietStartMinute = 0,
            quietEndHour = 7,
            quietEndMinute = 0
        )
        assertTrue(NotificationPreferencesStore.isWithinQuietHours(22, 0, prefs))
        assertTrue(NotificationPreferencesStore.isWithinQuietHours(23, 45, prefs))
        assertTrue(NotificationPreferencesStore.isWithinQuietHours(0, 15, prefs))
        assertTrue(NotificationPreferencesStore.isWithinQuietHours(6, 59, prefs))
        assertFalse(NotificationPreferencesStore.isWithinQuietHours(7, 0, prefs))
        assertFalse(NotificationPreferencesStore.isWithinQuietHours(14, 30, prefs))
        assertFalse(NotificationPreferencesStore.isWithinQuietHours(21, 59, prefs))
    }

    @Test
    fun quietHours_sameDayRange_evaluatesCorrectly() {
        val prefs = NotificationPreferences(
            quietHoursEnabled = true,
            quietStartHour = 13,
            quietStartMinute = 0,
            quietEndHour = 15,
            quietEndMinute = 30
        )
        assertFalse(NotificationPreferencesStore.isWithinQuietHours(12, 59, prefs))
        assertTrue(NotificationPreferencesStore.isWithinQuietHours(13, 0, prefs))
        assertTrue(NotificationPreferencesStore.isWithinQuietHours(14, 15, prefs))
        assertFalse(NotificationPreferencesStore.isWithinQuietHours(15, 30, prefs))
    }

    @Test
    fun batchedSocialSummary_formatsSingleDualAndOverflowActors() {
        assertEquals(
            "fallback",
            PortalNotificationEngine.buildBatchedSocialSummary(emptyList(), "fallback")
        )
        assertEquals(
            "Abebe",
            PortalNotificationEngine.buildBatchedSocialSummary(listOf("Abebe"), "fallback")
        )
        assertEquals(
            "Abebe እና Kebede",
            PortalNotificationEngine.buildBatchedSocialSummary(listOf("Abebe", "Kebede"), "fallback")
        )
        assertEquals(
            "Abebe እና 4 ሌሎች",
            PortalNotificationEngine.buildBatchedSocialSummary(
                listOf("Abebe", "Kebede", "Hana", "Dawit", "Sara"),
                "fallback"
            )
        )
    }

    @Test
    fun sliceLatestThreadMessages_keepsLatestThreeAndCountsOverflow() {
        val (smallVisible, smallOverflow) = PortalNotificationEngine.sliceLatestThreadMessages(
            listOf("m1", "m2"),
            maxVisible = 3
        )
        assertEquals(listOf("m1", "m2"), smallVisible)
        assertEquals(0, smallOverflow)

        val (largeVisible, largeOverflow) = PortalNotificationEngine.sliceLatestThreadMessages(
            listOf("m1", "m2", "m3", "m4", "m5"),
            maxVisible = 3
        )
        assertEquals(listOf("m3", "m4", "m5"), largeVisible)
        assertEquals(2, largeOverflow)
    }

    @Test
    fun monthlyPlanWindow_dependsOnlyOnOwnerOpenCloseSwitch() {
        val sampleDate = com.example.utils.EthiopianDate(
            year = 2019,
            month = 4,
            day = 28,
            dayOfWeekCalendar = java.util.Calendar.MONDAY
        )
        val openSettings = SystemSettings(
            monthlyPlanWindowEnabled = true,
            monthlyPlanOpenDay = 1,
            monthlyPlanDeadlineDay = 5,
            monthlyPlanForceClosed = false
        )
        val openStatus = EthiopianCalendarUtils.monthlyPlanWindowStatus(openSettings, sampleDate)
        assertTrue(openStatus.isOpen)
        assertFalse(openStatus.isForceClosed)

        val closedSettings = openSettings.copy(monthlyPlanForceClosed = true)
        val closedStatus = EthiopianCalendarUtils.monthlyPlanWindowStatus(closedSettings, sampleDate)
        assertFalse(closedStatus.isOpen)
        assertTrue(closedStatus.isForceClosed)
    }
}
