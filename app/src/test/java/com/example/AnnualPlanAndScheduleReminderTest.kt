package com.example

import com.example.data.model.DepartmentAnnualDocument
import com.example.data.model.GibiGubaeDepartment
import com.example.data.model.NotificationPreferences
import com.example.data.model.UserProfile
import com.example.data.model.UserRoles
import com.example.notifications.NotificationPreferencesStore
import com.example.utils.AnnualPlanAnalyzer
import com.example.utils.DeadlineReminderManager
import com.example.utils.EthiopianDate
import com.example.utils.ScheduledPlanWorkItem
import com.example.utils.ScheduledWorkDueState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnnualPlanAndScheduleReminderTest {

    @Test
    fun `analyzeRawText extracts workDescription, scheduled tasks, and budget from Amharic plan`() {
        val sample = """
            የክፍሉ የሥራ መግለጫ
            የተማሪዎችን መንፈሳዊ ዕውቀት ማሳደግና መደበኛ ኮርስ መስጠት
            መስከረም: አዳዲስ ተማሪዎችን መቀበል እና መመዝገብ, 2500
            ጥቅምት: 1ኛ መደበኛ ኮርስ ማስጀመር, 4000
            1ኛ ሩብ ዓመት: የመምህራን ዝግጅት ግምገማ, 1500
        """.trimIndent()

        val result = AnnualPlanAnalyzer.analyzeRawText("education_plan.txt", sample)

        assertTrue(result.parsedAutomatically)
        assertEquals(8000.0, result.totalBudgetBirr, 0.01)
        assertTrue(result.workDescription.contains("ኮርስ"))
        assertTrue(result.scheduledItems.isNotEmpty())
        assertTrue(result.scheduledItems.any { it.ethiopianMonthNumber == 1 })
        assertTrue(result.scheduledItems.any { it.ethiopianMonthNumber == 2 })
        assertTrue(result.scheduledItems.any { it.scheduleScope == "quarter_1" })

        val roundTripped = AnnualPlanAnalyzer.parseScheduledItems(result.scheduledTasksJson)
        assertEquals(result.scheduledItems.size, roundTripped.size)
    }

    @Test
    fun `evaluateScheduledItemDueState classifies due now, overdue, upcoming, and completed`() {
        val today = EthiopianDate(year = 2019, month = 4, day = 15, dayOfWeekCalendar = java.util.Calendar.MONDAY)

        val dueNow = ScheduledPlanWorkItem("1", "Task Now", "ታኅሣሥ", ethiopianMonthNumber = 4)
        val overdue = ScheduledPlanWorkItem("2", "Task Past", "ጥቅምት", ethiopianMonthNumber = 2)
        val upcoming = ScheduledPlanWorkItem("3", "Task Next", "ጥር", ethiopianMonthNumber = 5)
        val completed = ScheduledPlanWorkItem("4", "Task Done", "መስከረም", ethiopianMonthNumber = 1, status = "completed")

        assertEquals(ScheduledWorkDueState.DUE_NOW, AnnualPlanAnalyzer.evaluateScheduledItemDueState(dueNow, today))
        assertEquals(ScheduledWorkDueState.OVERDUE, AnnualPlanAnalyzer.evaluateScheduledItemDueState(overdue, today))
        assertEquals(ScheduledWorkDueState.UPCOMING, AnnualPlanAnalyzer.evaluateScheduledItemDueState(upcoming, today))
        assertEquals(ScheduledWorkDueState.COMPLETED, AnnualPlanAnalyzer.evaluateScheduledItemDueState(completed, today))
    }

    @Test
    fun `matchesUserDepartment scopes Sira Asfetsami strictly including Dept 08 exact name`() {
        val mediaDept = GibiGubaeDepartment(
            id = "dept_media_pr",
            code = "LANG_SPEC",
            amharicName = "የቋንቋዎችና ልዩ ፍላጎቶች አገልግሎት ማስተባበሪያ ክፍል",
            englishName = "Languages & Special Needs Coordination Department"
        )
        val eduDept = GibiGubaeDepartment(
            id = "dept_education",
            code = "EDU",
            amharicName = "ትምህርትና ሐዋርያዊ አገልግሎት ክፍል",
            englishName = "Education Department"
        )

        val mediaExec = UserProfile(
            uid = "u_media",
            role = UserRoles.SIRA_ASFETSAMI,
            serviceDepartment = "የቋንቋዎችና ልዩ ፍላጎቶች አገልግሎት ማስተባበሪያ ክፍል"
        )

        assertTrue(AnnualPlanAnalyzer.matchesUserDepartment(mediaExec, mediaDept))
        assertFalse(AnnualPlanAnalyzer.matchesUserDepartment(mediaExec, eduDept))
    }

    @Test
    fun `evaluateAnnualPlanScheduleReminders isolates Sira Asfetsami to own dept and shows all depts to Owner Admin Maekel`() {
        val today = EthiopianDate(year = 2019, month = 2, day = 12, dayOfWeekCalendar = java.util.Calendar.MONDAY)
        val eduDept = GibiGubaeDepartment(
            id = "dept_education",
            code = "EDU",
            amharicName = "ትምህርትና ሐዋርያዊ አገልግሎት ክፍል"
        )
        val finDept = GibiGubaeDepartment(
            id = "dept_finance_prop",
            code = "FIN",
            amharicName = "ሒሳብና ንብረት ክፍል"
        )
        val docs = listOf(
            DepartmentAnnualDocument(
                id = "doc_edu",
                departmentId = "dept_education",
                departmentName = "ትምህርትና ሐዋርያዊ አገልግሎት ክፍል",
                fileName = "edu.txt",
                scheduledTasksJson = AnnualPlanAnalyzer.serializeScheduledItems(
                    listOf(ScheduledPlanWorkItem("e1", "የአብነት ኮርስ ምዝገባ", "ጥቅምት", ethiopianMonthNumber = 2))
                )
            ),
            DepartmentAnnualDocument(
                id = "doc_fin",
                departmentId = "dept_finance_prop",
                departmentName = "ሒሳብና ንብረት ክፍል",
                fileName = "fin.txt",
                scheduledTasksJson = AnnualPlanAnalyzer.serializeScheduledItems(
                    listOf(ScheduledPlanWorkItem("f1", "ወርሃዊ ሒሳብ መዝጋት", "ጥቅምት", ethiopianMonthNumber = 2))
                )
            )
        )

        val execEdu = DeadlineReminderManager.evaluateAnnualPlanScheduleReminders(
            annualDocuments = docs,
            departments = listOf(eduDept, finDept),
            currentUserRole = UserRoles.SIRA_ASFETSAMI,
            userServiceDepartment = "ትምህርትና ሐዋርያዊ አገልግሎት ክፍል",
            today = today
        )
        assertEquals(1, execEdu.size)
        assertTrue(execEdu.first().messageAmharic.contains("የአብነት ኮርስ ምዝገባ"))
        assertFalse(execEdu.first().messageAmharic.contains("ወርሃዊ ሒሳብ መዝጋት"))

        val maekelAlerts = DeadlineReminderManager.evaluateAnnualPlanScheduleReminders(
            annualDocuments = docs,
            departments = listOf(eduDept, finDept),
            currentUserRole = UserRoles.MAEKEL,
            today = today
        )
        assertEquals(1, maekelAlerts.size)
        assertTrue(maekelAlerts.first().messageAmharic.contains("በ2 ክፍላት"))

        val auditorAlerts = DeadlineReminderManager.evaluateAnnualPlanScheduleReminders(
            annualDocuments = docs,
            departments = listOf(eduDept, finDept),
            currentUserRole = UserRoles.AUDITOR,
            today = today
        )
        assertTrue(auditorAlerts.isEmpty())
    }

    @Test
    fun `NotificationPreferencesStore effectiveForRole forces all notifications ON for non-owners`() {
        val disabled = NotificationPreferences(
            pushDirectMessages = false,
            inAppDirectMessages = false,
            pushSocial = false,
            inAppSocial = false,
            pushSecurity = false,
            inAppSecurity = false,
            pushDigests = false,
            inAppDigests = false
        )

        val ownerEffective = NotificationPreferencesStore.effectiveForRole(disabled, UserRoles.OWNER)
        assertFalse(ownerEffective.pushDirectMessages)
        assertFalse(ownerEffective.inAppSocial)

        listOf(UserRoles.ADMIN, UserRoles.AUDITOR, UserRoles.SIRA_ASFETSAMI, UserRoles.MAEKEL, UserRoles.VISITOR).forEach { role ->
            val effective = NotificationPreferencesStore.effectiveForRole(disabled, role)
            assertTrue("Expected pushDirectMessages ON for $role", effective.pushDirectMessages)
            assertTrue("Expected inAppDirectMessages ON for $role", effective.inAppDirectMessages)
            assertTrue("Expected pushSocial ON for $role", effective.pushSocial)
            assertTrue("Expected inAppSocial ON for $role", effective.inAppSocial)
            assertTrue("Expected pushSecurity ON for $role", effective.pushSecurity)
            assertTrue("Expected inAppSecurity ON for $role", effective.inAppSecurity)
            assertTrue("Expected pushDigests ON for $role", effective.pushDigests)
            assertTrue("Expected inAppDigests ON for $role", effective.inAppDigests)
        }
    }
}
