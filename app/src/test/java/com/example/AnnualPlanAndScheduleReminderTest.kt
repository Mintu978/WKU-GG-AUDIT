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

    @Test
    fun `sanitizeDisplayText strips raw PDF coordinates objects FlateDecode and mojibake while keeping real Amharic text`() {
        val corrupted = """
            • 239990 661.119995 l
            • 000000 0.000000 0.000000 rg
            • 239990 658.080017 m
            • endobj
            • 273 0 obj
            • [ጥር] <</Filter /FlateDecode
            • [ጥር] /Length 322>> stream
            • [ጥር] 600 0 94 -714 505 0 d1
            • [ጥር] 666656 -424.33334 122.333336 -443.66666 95 -475 c
            • [ጥር] ÕKbïMCj£ÏË Ñ W!¡&Lv¡Yý·g?
            • [ጥር] የበጎ አድራጎት ገቢ ማሰባሰብ እና ድጋፍ ማድረግ
        """.trimIndent()

        val cleaned = AnnualPlanAnalyzer.sanitizeDisplayText(corrupted)
        assertFalse("Must strip PDF line operators", cleaned.contains("661.119995"))
        assertFalse("Must strip PDF rg color commands", cleaned.contains("0.000000 rg"))
        assertFalse("Must strip PDF endobj", cleaned.contains("endobj"))
        assertFalse("Must strip PDF FlateDecode", cleaned.contains("FlateDecode"))
        assertFalse("Must strip PDF Type3 d1", cleaned.contains("d1"))
        assertFalse("Must strip mojibake", cleaned.contains("FlateDecode"))
        assertTrue("Must preserve real Amharic plan text", cleaned.contains("የበጎ አድራጎት ገቢ ማሰባሰብ"))

        val exactBulletJoinedNoise =
            "239990 661.119995 l • 280029 661.119995 l • 000000 0.000000 0.000000 rg • 239990 658.080017 m • 000000 658.080017 l"
        assertEquals("", AnnualPlanAnalyzer.sanitizeDisplayText(exactBulletJoinedNoise))
        assertTrue(AnnualPlanAnalyzer.isPdfOrBinaryNoiseLine(exactBulletJoinedNoise))

        val mixedBulletJoined =
            "የበጎ አድራጎት ገቢ ማሰባሰብ • 239990 661.119995 l • 000000 0.000000 0.000000 rg • ለነዳያን ድጋፍ ማድረግ"
        assertEquals(
            "የበጎ አድራጎት ገቢ ማሰባሰብ • ለነዳያን ድጋፍ ማድረግ",
            AnnualPlanAnalyzer.sanitizeDisplayText(mixedBulletJoined)
        )
    }

    @Test
    fun `analyzeRawText ignores binary PDF streams when mistakenly passed as raw text`() {
        val rawPdfSnippet = """
            %PDF-1.7
            273 0 obj
            <</Filter /FlateDecode /Length 322>>
            stream
            600 0 94 -714 505 0 d1
            94 0 m
            94 -714 l
            endstream
            endobj
        """.trimIndent()

        val result = AnnualPlanAnalyzer.analyzeRawText("plan.pdf", rawPdfSnippet)
        assertTrue(result.extractedPlan.isBlank())
        assertTrue(result.scheduledItems.isEmpty())
    }

    @Test
    fun `OfflineFormSyncManager semantic fingerprint ignores volatile timestamps and doc IDs`() {
        val payloadA = """{"reportDate":{"__t":"S","v":"2019-06-10"},"soldCount":{"__t":"L","v":120},"createdAt":{"__t":"TS","v":"__WKU_SERVER_TIMESTAMP__"},"id":{"__t":"S","v":"doc_a"}}"""
        val payloadB = """{"id":{"__t":"S","v":"doc_b"},"soldCount":{"__t":"L","v":120},"reportDate":{"__t":"S","v":"2019-06-10"},"updatedAt":{"__t":"TS","v":"__WKU_SERVER_TIMESTAMP__"}}"""
        val payloadDifferent = """{"reportDate":{"__t":"S","v":"2019-06-10"},"soldCount":{"__t":"L","v":135}}"""

        val fpA = com.example.data.offline.OfflineFormSyncManager.computeSemanticFingerprint(
            "bread_daily_reports", "random_id_1", "SET", payloadA
        )
        val fpB = com.example.data.offline.OfflineFormSyncManager.computeSemanticFingerprint(
            "bread_daily_reports", "random_id_2", "SET", payloadB
        )
        val fpDiff = com.example.data.offline.OfflineFormSyncManager.computeSemanticFingerprint(
            "bread_daily_reports", "random_id_3", "SET", payloadDifferent
        )

        assertEquals("Identical semantic writes must produce identical fingerprints", fpA, fpB)
        assertFalse("Modified content must produce a distinct fingerprint", fpA == fpDiff)
    }

    @Test
    fun `buildFinanceLedgerReportRows syncs gebi wechi keWechiTemelash tekemach keri bank deresegn and mkneyat accurately`() {
        val entries = listOf(
            com.example.data.model.FinanceLedgerEntry(
                id = "e2",
                entryType = "expense",
                category = "ጽሕፈት መሣሪያ",
                description = "ወረቀትና ቀለም ግዥ",
                amount = 1200.0,
                entryDate = "2019-06-12",
                minutesRef = com.example.ui.components.FinanceLedgerBankCodec.encodeMinutesRef("ደረሰኝ-02", "", 200.0)
            ),
            com.example.data.model.FinanceLedgerEntry(
                id = "e1",
                entryType = "income",
                category = "የጾም ዳቦ ገቢ",
                description = "ሳምንታዊ የዳቦ ሽያጭ",
                amount = 5000.0,
                entryDate = "2019-06-10",
                minutesRef = com.example.ui.components.FinanceLedgerBankCodec.encodeMinutesRef("ደረሰኝ-01", "የኢትዮጵያ ንግድ ባንክ (CBE)")
            )
        )

        val rows = com.example.ui.components.buildFinanceLedgerReportRows(entries, openingTekemach = 1000.0)
        assertEquals(2, rows.size)

        // Row 1 (2019-06-10): opening 1000 + gebi 5000 = keri 6000, keWechiTemelash = 0, bank = CBE
        assertEquals("2019-06-10", rows[0].date)
        assertEquals(5000.0, rows[0].gebi, 0.01)
        assertEquals(0.0, rows[0].wechi, 0.01)
        assertEquals(0.0, rows[0].keWechiTemelash, 0.01)
        assertEquals(1000.0, rows[0].tekemach, 0.01)
        assertEquals(6000.0, rows[0].keri, 0.01)
        assertEquals("የኢትዮጵያ ንግድ ባንክ (CBE)", rows[0].bank)
        assertEquals("ደረሰኝ-01", rows[0].deresegn)
        assertTrue(rows[0].mkneyat.contains("ሳምንታዊ የዳቦ ሽያጭ"))

        // Row 2 (2019-06-12): tekemach 6000 - wechi 1200 + keWechiTemelash 200 = keri 5000, bank = —
        assertEquals("2019-06-12", rows[1].date)
        assertEquals(0.0, rows[1].gebi, 0.01)
        assertEquals(1200.0, rows[1].wechi, 0.01)
        assertEquals(200.0, rows[1].keWechiTemelash, 0.01)
        assertEquals(6000.0, rows[1].tekemach, 0.01)
        assertEquals(5000.0, rows[1].keri, 0.01)
        assertEquals("—", rows[1].bank)
        assertEquals("ደረሰኝ-02", rows[1].deresegn)
    }

    @Test
    fun `parseEthiopianDateSortKey orders Yekatit before Megabit chronologically`() {
        val yekatit28 = com.example.ui.components.parseEthiopianDateSortKey("የካቲት 28, 2019 ዓ.ም")
        val megabit2 = com.example.ui.components.parseEthiopianDateSortKey("መጋቢት 2, 2019 ዓ.ም")
        val megabit10 = com.example.ui.components.parseEthiopianDateSortKey("መጋቢት 10, 2019 ዓ.ም")

        assertEquals(Triple(2019, 6, 28), yekatit28)
        assertEquals(Triple(2019, 7, 2), megabit2)
        assertEquals(Triple(2019, 7, 10), megabit10)
        assertTrue(yekatit28.second < megabit2.second)
        assertTrue(megabit2.third < megabit10.third)
    }
}

