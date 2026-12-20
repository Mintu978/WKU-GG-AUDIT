package com.example.ui.components

import com.example.data.model.DepartmentAnnualDocument
import com.example.data.model.GibiGubaeDepartment
import com.example.data.model.InspectionReport
import com.example.data.model.MonthlyActionPlan
import com.example.data.model.SystemSettings
import com.example.data.model.UserProfile
import com.example.data.model.UserRoles
import com.example.ui.viewmodel.ExecutiveMetrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportAndDashboardTest {

    @Test
    fun `final report periods include Q1 through Q4 semi-annual and annual final`() {
        val periods = EotcReportingPeriod.entries
        assertEquals(
            listOf(
                EotcReportingPeriod.Q1,
                EotcReportingPeriod.Q2,
                EotcReportingPeriod.Q3,
                EotcReportingPeriod.Q4,
                EotcReportingPeriod.SEMI_ANNUAL,
                EotcReportingPeriod.ANNUAL_FINAL
            ),
            periods
        )
        assertEquals("3ኛ ሩብ ዓመት", EotcReportingPeriod.Q3.amharic)
        assertEquals("4ኛ ሩብ ዓመት", EotcReportingPeriod.Q4.amharic)
        assertTrue(EotcReportingPeriod.Q3.defaultDateWindowAmharic.contains("መጋቢት"))
        assertTrue(EotcReportingPeriod.Q4.defaultDateWindowAmharic.contains("ሰኔ"))
    }

    @Test
    fun `plan verification builds structured unit rows cleanly`() {
        val dept = GibiGubaeDepartment(
            id = "dept_edu",
            amharicName = "ትምህርትና ሐዋርያዊ አገልግሎት ክፍል",
            englishName = "Education",
            sortOrder = 1
        )
        val relations = buildAllUnitWorkflowRelations(
            departments = listOf(dept),
            annualDocuments = listOf(
                DepartmentAnnualDocument(
                    id = "doc1",
                    departmentId = dept.id,
                    departmentName = dept.amharicName,
                    documentTitle = "የ2019 ዓመታዊ ዕቅድ"
                )
            ),
            strategicTasks = emptyList(),
            monthlyPlans = listOf(
                MonthlyActionPlan(
                    id = "mp1",
                    departmentId = dept.id,
                    departmentName = dept.amharicName,
                    monthAmharic = "መጋቢት",
                    actualProgressPercent = 85.0
                )
            ),
            inspectionReports = listOf(
                InspectionReport(
                    id = "insp1",
                    auditedDepartment = dept.amharicName,
                    quorumMet = true,
                    riskRating = "low",
                    overallAuditRating = "satisfactory"
                )
            ),
            budgetRequests = emptyList(),
            financeLedger = emptyList()
        )
        val fourForms = analyzeFourOperationalAuditForms(
            inspectionReports = relations.flatMap { it.inspections },
            monthlyAuditSummaries = emptyList(),
            courseInspectionReports = emptyList(),
            monthlyPlans = relations.flatMap { it.monthlyPlans }
        )

        val verification = buildPlanVsInspectionVerification(relations, fourForms)

        val eduItem = verification.unitVerifications.first { it.departmentId == dept.id }
        assertEquals(1, eduItem.annualDocsCount)
        assertEquals(1, eduItem.monthlyPlansCount)
        assertEquals(1, eduItem.inspectionsCount)
        assertEquals(PlanAlignmentLevel.ALIGNED, eduItem.alignmentLevel)
        assertTrue(verification.unitVerificationLines.none { it.contains("→") })
    }

    @Test
    fun `final pdf builder renders Q3 and Q4 period headers without errors`() {
        val profile = UserProfile(uid = "u1", displayName = "Test Auditor", role = UserRoles.AUDITOR)
        val settings = SystemSettings(fiscalYear = "2019 ዓ.ም")
        val metrics = ExecutiveMetrics()

        listOf(EotcReportingPeriod.Q3, EotcReportingPeriod.Q4).forEach { period ->
            val sections = buildMkEotcFinalPdfSections(
                profile = profile,
                settings = settings,
                metrics = metrics,
                departments = emptyList(),
                strategicTasks = emptyList(),
                monthlyPlans = emptyList(),
                annualDocuments = emptyList(),
                budgetRequests = emptyList(),
                inspectionReports = emptyList(),
                financeLedger = emptyList(),
                fixedAssets = emptyList(),
                selectedPeriod = period,
                selectedOpinion = EotcAuditOpinion.UNQUALIFIED,
                docRefNo = "REF-1",
                minutesRef = "MIN-1",
                reportDateWindow = period.defaultDateWindowAmharic,
                introductionText = MkReportTextDefaults.DEFAULT_INTRODUCTION,
                additionalActivitiesText = MkReportTextDefaults.DEFAULT_ADDITIONAL_ACTIVITIES,
                deptChallengesText = MkReportTextDefaults.DEFAULT_DEPT_CHALLENGES,
                deptSolutionsText = MkReportTextDefaults.DEFAULT_DEPT_SOLUTIONS,
                selectedMethods = MkReportTextDefaults.METHODOLOGY_ITEMS.toSet(),
                departmentObservations = emptyMap(),
                crossCuttingGapsText = MkReportTextDefaults.DEFAULT_CROSS_CUTTING_GAPS,
                nextDirectionsText = MkReportTextDefaults.DEFAULT_NEXT_DIRECTIONS,
                balanceSheet = MkBalanceSheetInput(),
                recommendations = "1. Test",
                inspectionLeadName = "",
                financeLeadName = "",
                deptHeadName = ""
            )
            assertFalse(sections.isEmpty())
            val coverLines = sections.first().second
            assertTrue(coverLines.any { it.contains(period.amharic) })
            assertTrue(coverLines.any { it.contains(period.defaultDateWindowAmharic) })
        }
    }

    @Test
    fun `executive chat access restricts plain admin and allows owner exec and tsihefet bet`() {
        val owner = UserProfile(uid = "o1", role = UserRoles.OWNER, status = "approved")
        val exec = UserProfile(uid = "e1", role = UserRoles.SIRA_ASFETSAMI, status = "approved")
        val tsihefetAuditor = UserProfile(
            uid = "t1",
            role = UserRoles.AUDITOR,
            status = "approved",
            serviceDepartment = "ጽሕፈት ቤት ፀሐፊ"
        )
        val plainAdmin = UserProfile(
            uid = "a1",
            role = UserRoles.ADMIN,
            status = "approved",
            serviceDepartment = "ትምህርት ክፍል"
        )
        val plainAuditor = UserProfile(
            uid = "u2",
            role = UserRoles.AUDITOR,
            status = "approved",
            serviceDepartment = "ፋይናንስ ኦዲት"
        )
        val maekel = UserProfile(uid = "m1", role = UserRoles.MAEKEL, status = "approved")

        assertTrue(UserRoles.canAccessExecutiveChat(owner))
        assertTrue(UserRoles.canAccessExecutiveChat(exec))
        assertTrue(UserRoles.canAccessExecutiveChat(tsihefetAuditor))
        assertFalse(UserRoles.canAccessExecutiveChat(plainAdmin))
        assertFalse(UserRoles.canAccessExecutiveChat(plainAuditor))
        assertFalse(UserRoles.canAccessExecutiveChat(maekel))
    }

    @Test
    fun `consolidated audit analytics and quarterly analysis track real tasks without work plan percentages`() {
        val tasks = listOf(
            com.example.data.model.StrategicPlanTask(
                id = "t_main",
                taskCode = "0.1",
                divisionCode = "DIV1_MAIN",
                titleAmharic = "ዋና ዕቅድ",
                targetCount = 4.0,
                q1Done = 1.0,
                q2Done = 1.0,
                q3Done = 1.0,
                q4Done = 1.0,
                status = "completed",
                notes = "ሁሉም ተግባር ተጠናቋል"
            ),
            com.example.data.model.StrategicPlanTask(
                id = "t_op",
                taskCode = "1.1",
                divisionCode = "DIV2_OPERATIONAL",
                titleAmharic = "ክዋኔ 1.1",
                targetCount = 4.0,
                q1Done = 1.0,
                q2Done = 1.0,
                status = "in_progress"
            ),
            com.example.data.model.StrategicPlanTask(
                id = "t_fin",
                taskCode = "3.1",
                divisionCode = "DIV3_FINANCE",
                titleAmharic = "ፋይናንስ 3.1",
                targetCount = 4.0,
                q1Done = 1.0,
                status = "in_progress"
            ),
            com.example.data.model.StrategicPlanTask(
                id = "t_dept",
                taskCode = "DEPT-1",
                divisionCode = "DEPT_GOAL",
                titleAmharic = "ክፍል ግብ"
            )
        )

        val dept = GibiGubaeDepartment(
            id = "d1",
            amharicName = "ጽሕፈት ቤት",
            allocatedBudget = 1000.0,
            spentBudget = 250.0
        )
        val analytics = computeAdminAnalyticsSummary(
            settings = SystemSettings(gaApprovedBudget = 2000.0),
            metrics = ExecutiveMetrics(totalAllocatedBudget = 1000.0, totalSpentBudget = 250.0),
            departments = listOf(dept),
            strategicTasks = tasks,
            inspectionReports = listOf(InspectionReport(id = "r1", riskRating = "low", status = "resolved")),
            financeLedger = emptyList()
        )
        assertEquals(3, analytics.totalPlanTasks)
        assertEquals(1, analytics.completedPlanTasks)
        assertEquals(3, analytics.divisions.size)
        assertEquals(4, analytics.quarterlyExecution.size)
        assertEquals(3, analytics.quarterlyExecution[0].activeTasksCount)
        assertEquals(2, analytics.quarterlyExecution[1].activeTasksCount)
        assertEquals(1, analytics.resolvedInspections)
        assertEquals(25.0, analytics.departmentBudgets.first().utilizationPercent, 0.01)

        val quarterly = analyzeQuarterlyAudit(
            quarter = AuditQuarter.Q1,
            settings = SystemSettings(fiscalYear = "2019 ዓ.ም", gaApprovedBudget = 2000.0),
            departments = listOf(dept),
            strategicTasks = tasks,
            monthlyPlans = emptyList(),
            annualDocuments = emptyList(),
            budgetRequests = emptyList(),
            inspectionReports = listOf(InspectionReport(id = "r1", meetingDate = "መስከረም 10, 2019", riskRating = "low", status = "resolved")),
            monthlyAuditSummaries = emptyList(),
            courseInspectionReports = emptyList(),
            financeLedger = emptyList(),
            fixedAssets = emptyList(),
            developmentAssets = emptyList(),
            breadDailyReports = emptyList(),
            breadMerchantLogs = emptyList(),
            teamRosters = emptyList(),
            broadcasts = emptyList(),
            spiritualTeachings = emptyList()
        )
        val pdfSections = buildQuarterlyAuditPdfSections(quarterly)
        val planSection = pdfSections.first { it.first.startsWith("2.") }.second.joinToString("\n")
        assertFalse(planSection.contains("%"))
        assertTrue(planSection.contains("ተጠናቋል"))
    }

    @Test
    fun `monthly plan time limit is off by default and window is open`() {
        val defaultSettings = SystemSettings()
        assertFalse(defaultSettings.monthlyPlanWindowEnabled)
        assertFalse(defaultSettings.monthlyPlanForceClosed)
        val status = com.example.utils.EthiopianCalendarUtils.monthlyPlanWindowStatus(defaultSettings)
        assertTrue(status.isOpen)
    }

    @Test
    fun `unified daily bread and monthly weekly bread form titles are configured`() {
        assertTrue(OFFICIAL_BREAD_DAILY_UNIFIED_TITLE.contains("የዕለታዊ ዳቦ ሪፖርትና የነጋዴዎች"))
        assertTrue(OFFICIAL_BREAD_DAILY_UNIFIED_TITLE.contains("መከታተያ ሰነድ"))
        assertTrue(OFFICIAL_BREAD_WEEKLY_TITLE.contains("ወርሃዊ"))
    }

    @Test
    fun `merchant bread price parsing and BreadTierCodec roundtrip without signature`() {
        val logByPriceGrade = com.example.data.model.BreadMerchantLog(
            id = "m1",
            merchantName = "ነጋዴ ፩",
            grade = formatMerchantPriceStorage(12.0),
            breadCount = 20L,
            breadBirr = 240.0
        )
        assertEquals(12.0, parseMerchantBreadPriceBirr(logByPriceGrade), 0.01)

        val logInferredFromTotals = com.example.data.model.BreadMerchantLog(
            id = "m2",
            merchantName = "ነጋዴ ፪",
            grade = "ደረጃ 1",
            breadCount = 10L,
            breadBirr = 150.0
        )
        assertEquals(15.0, parseMerchantBreadPriceBirr(logInferredFromTotals), 0.01)

        val encoded = BreadTierCodec.encode(
            listOf(
                BreadTierRowData(priceBirr = 9.0, count = 10L, bankDeposited = 90.0),
                BreadTierRowData(priceBirr = 12.0, count = 20L, unpaidCreditToday = 100.0, yesterdayCreditCollected = 40.0)
            )
        )
        assertFalse(encoded.contains(";SIG="))
        val decoded = BreadTierCodec.decode(encoded)
        assertEquals(30L, decoded.totalCount)
        assertEquals(330.0, decoded.totalValuedBirr, 0.01)
        assertEquals(90.0, decoded.totalBankDeposited, 0.01)
        assertEquals(100.0, decoded.totalUnpaidCredit, 0.01)
        assertEquals(40.0, decoded.totalYesterdayCredit, 0.01)
    }

    @Test
    fun `monthly audit summary excludes secretariat and audit department and analyzes strictly 9 departments`() {
        val seedDepts = com.example.data.model.SeedData.officialDepartments()
        val sampleInspection = InspectionReport(
            id = "insp_1",
            auditedDepartment = "ትምህርትና ሐዋርያዊ አገልግሎት ክፍል",
            meetingDate = "ኅዳር 15, 2019 ዓ.ም",
            invitedCount = 20,
            presentCount = 18,
            quorumMet = true,
            riskRating = "low",
            overallAuditRating = "satisfactory",
            findingParticipation = "90% ተሳትፎ"
        )
        val auditDeptInspection = InspectionReport(
            id = "insp_audit",
            auditedDepartment = "ኦዲትና ኢንስፔክሽን ክፍል",
            meetingDate = "ኅዳር 16, 2019 ዓ.ም"
        )
        val summary = buildAutoAggregatedMonthlySummary(
            monthName = "ኅዳር",
            fiscalYear = "2019 ዓ.ም",
            departments = seedDepts,
            inspectionReports = listOf(sampleInspection, auditDeptInspection),
            defaultAuditorName = "ዋና ኦዲተር",
            defaultLeaderName = "ዲ/ን ባለቤት",
            monthlyPlans = listOf(
                MonthlyActionPlan(
                    id = "mp_1",
                    departmentId = "dept_1",
                    departmentName = "ትምህርትና ሐዋርያዊ አገልግሎት ክፍል",
                    monthAmharic = "ኅዳር",
                    plannedBudget = 1500.0,
                    actualProgressPercent = 80.0
                )
            )
        )

        val statusRows = summary.deptStatusTable.lines().filter { it.isNotBlank() }
        assertEquals(9, statusRows.size)
        assertTrue(statusRows.none { it.contains("ጽሕፈት ቤት") })
        assertTrue(statusRows.none { it.contains("ኦዲትና ኢንስፔክሽን") })
        assertEquals("ዲ/ን ባለቤት", summary.auditHeadName)
        assertFalse(summary.executiveSummary.contains("ወርሐዊ ዕቅድ"))
        assertFalse(summary.executiveSummary.contains("ኮርስ ኢንስፔክሽን"))
        assertFalse(summary.executiveSummary.contains("ስልጠና"))
        assertTrue(summary.coverageNotes.isBlank())

        val exportSections = buildMonthlyAuditSummarySections(summary, "ዲ/ን ባለቤት")
        val tableSection = exportSections.first { it.first.startsWith("፪.") }.second
        assertEquals(10, tableSection.size) // 1 header + 9 department rows
        assertTrue(tableSection.none { it.contains("ጽሕፈት ቤት") || it.contains("ኦዲትና ኢንስፔክሽን") })
        val sectionTitles = exportSections.map { it.first }
        assertTrue(sectionTitles.contains("፩. ማጠቃለያ"))
        assertTrue(sectionTitles.contains("፫. አጀንዳዎች"))
        assertTrue(sectionTitles.contains("፬. የመርሐግብር ዝርዝሮች"))
        assertTrue(sectionTitles.contains("፭. ጠንካራና ደካማ ጎኖች"))
        val headerLines = exportSections.first { it.first == "የሰነድ መለያ" }.second
        assertTrue(headerLines.none { it.contains("የማዕከሉ") || it.contains("የሪፖርት ቀን") })
        val summaryLines = exportSections.first { it.first == "፩. ማጠቃለያ" }.second
        assertTrue(summaryLines.none { it.contains("የሽፋን መጠን") })
    }

    @Test
    fun `monthly action plan export strictly follows uploaded PDF 3-section structure`() {
        val plan = MonthlyActionPlan(
            id = "p1",
            departmentName = "ትምህርትና ሐዋርያዊ አገልግሎት ክፍል",
            monthAmharic = "ኅዳር",
            fiscalYear = "2019 ዓ.ም",
            departmentHeadName = "አበበ ከበደ",
            preparedBySignature = "ዳዊት ተስፋዬ",
            monthlyObjective = "የተማሪዎች ኮርስ ማጠናከር",
            actionItemsTable = serializeMonthlyActionRows(
                listOf(
                    MonthlyActionItemRow(
                        activity = "ኮርስ ማዘጋጀት",
                        kpiTarget = "2 ኮርስ",
                        responsible = "መምህር አለሙ",
                        timeframe = "ኅዳር 1-15",
                        budgetBirr = "1200 ብር",
                        statusRemarks = "ጽሕፈት ቤት"
                    )
                )
            ),
            requiredResourcesTable = serializeMonthlyResourceRows(
                listOf(
                    MonthlyResourceRow(
                        resourceType = "የመማሪያ ክፍል እጥረት",
                        source = "ቀድሞ ቦታ ማስያዝ",
                        estimatedCostNotes = "የክፍሉ ኃላፊ"
                    )
                )
            )
        )

        val sections = buildMonthlyPlanExportSections(plan)
        val titles = sections.map { it.first }
        assertTrue(titles.contains("፩. አጠቃላይ መረጃ"))
        assertTrue(titles.contains("፪. የወርሃዊ የድርጊት መርሃ ግብር ዝርዝር"))
        assertTrue(titles.contains("፫. ስጋቶች፣ ማነቆዎች እና የመፍትሔ እርምጃዎች"))
        assertTrue(titles.none { it.startsWith("፬.") })

        val sec2 = sections.first { it.first.startsWith("፪.") }.second
        assertEquals(6, sec2.size) // header + 5 padded PDF rows
        assertTrue(sec2.first().contains("የስኬት መለኪያ"))
        assertTrue(sec2.first().contains("ጥገኝነት / ተባባሪ አካል"))

        val sec3 = sections.first { it.first.startsWith("፫.") }.second
        assertEquals(3, sec3.size) // header + 2 padded PDF rows
        assertTrue(sec3.first().contains("ሊያጋጥም የሚችል ስጋት / ማነቆ"))
    }

    @Test
    fun `owner head name resolution replaces placeholders and notifications restrict non-admin roles`() {
        assertEquals("ዲ/ን ባለቤት", com.example.data.model.resolveOwnerHeadName("[Editable Leader Name]", "ዲ/ን ባለቤት"))
        assertEquals("ዲ/ን ባለቤት", com.example.data.model.resolveOwnerHeadName("", "ዲ/ን ባለቤት"))
        assertEquals("ዲ/ን ባለቤት", com.example.data.model.resolveOwnerHeadName("________", "ዲ/ን ባለቤት"))

        val now = 1_750_000_000L
        assertFalse(com.example.utils.SpiritualTeachingNotifier.isCurrentNotificationTimestamp(null, now, now))
        assertFalse(com.example.utils.SpiritualTeachingNotifier.isCurrentNotificationTimestamp(0L, now, now))
        assertFalse(com.example.utils.SpiritualTeachingNotifier.isCurrentNotificationTimestamp(now - 3600L, now, now))
        assertTrue(com.example.utils.SpiritualTeachingNotifier.isCurrentNotificationTimestamp(now + 5L, now, now + 10L))

        // Visitor receives visitor broadcasts, non-Owner/Admin get ZERO deadline reminders
        assertTrue(com.example.utils.SpiritualTeachingNotifier.isBroadcastRelevantToRole("visitor", UserRoles.VISITOR))
        assertFalse(com.example.utils.SpiritualTeachingNotifier.isBroadcastRelevantToRole("all", UserRoles.VISITOR))

        val settings = SystemSettings(monthlyPlanWindowEnabled = true, monthlyPlanOpenDay = 1L, monthlyPlanDeadlineDay = 10L)
        val today = com.example.utils.EthiopianDate(2019, 3, 9, java.util.Calendar.MONDAY)
        val officialDepts = com.example.data.model.SeedData.officialDepartments()
        val unpaidMerchant = com.example.data.model.BreadMerchantLog(
            id = "m1",
            merchantName = "ነጋዴ 1",
            unpaidCreditToday = 250.0,
            settled = false
        )
        assertTrue(
            com.example.utils.DeadlineReminderManager.evaluateActiveReminders(
                settings = settings,
                departments = officialDepts,
                monthlyPlans = emptyList(),
                financeLedger = emptyList(),
                breadMerchantLogs = listOf(unpaidMerchant),
                currentUserRole = UserRoles.AUDITOR,
                today = today
            ).isEmpty()
        )
        assertTrue(
            com.example.utils.DeadlineReminderManager.evaluateActiveReminders(
                settings = settings,
                departments = officialDepts,
                monthlyPlans = emptyList(),
                financeLedger = emptyList(),
                breadMerchantLogs = listOf(unpaidMerchant),
                currentUserRole = UserRoles.SIRA_ASFETSAMI,
                today = today
            ).isEmpty()
        )
        assertFalse(
            com.example.utils.DeadlineReminderManager.evaluateActiveReminders(
                settings = settings,
                departments = officialDepts,
                monthlyPlans = emptyList(),
                financeLedger = emptyList(),
                breadMerchantLogs = listOf(unpaidMerchant),
                currentUserRole = UserRoles.OWNER,
                today = today
            ).isEmpty()
        )
    }
}
