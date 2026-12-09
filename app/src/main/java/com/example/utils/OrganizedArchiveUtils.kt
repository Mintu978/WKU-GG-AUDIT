package com.example.utils

import android.content.Context
import android.net.Uri
import com.example.data.model.*
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class OrganizedRecordRow(
    val title: String,
    val subtitle: String,
    val columns: List<String>
)

data class OrganizedArchiveCategory(
    val key: String,
    val titleAmharic: String,
    val sheetName: String,
    val headers: List<String>,
    val rows: List<OrganizedRecordRow>
) {
    val count: Int get() = rows.size
}

data class OrganizedArchiveBundle(
    val archiveId: String,
    val title: String,
    val fiscalYear: String,
    val nextFiscalYear: String,
    val archivedDateLabel: String,
    val archivedByName: String,
    val notes: String,
    val isLiveWorkspace: Boolean,
    val totalRecordsCount: Long,
    val totalIncomeBirr: Double,
    val totalExpenseBirr: Double,
    val gaApprovedBudgetBirr: Double,
    val breadRevenueBirr: Double,
    val categories: List<OrganizedArchiveCategory>,
    val rawJson: String
)

/**
 * Organizes all WKU Audit workspace records into structured categories for:
 * - Non-destructive Owner Fresh-Start archiving (zero wipeout)
 * - In-app organized browsing & search across archived and live cycles
 * - Multi-format file export: Multi-Sheet Excel (.xlsx), PDF (.pdf), Word (.docx), and JSON (.json)
 */
object OrganizedArchiveUtils {

    private const val MAX_FIRESTORE_JSON_CHARS = 760_000

    fun suggestNextFiscalYear(currentFiscalYear: String): String {
        val match = Regex("(\\d{4})").find(currentFiscalYear)
        return if (match != null) {
            val yearNum = match.groupValues[1].toIntOrNull()
            if (yearNum != null) {
                currentFiscalYear.replaceFirst(match.groupValues[1], (yearNum + 1).toString())
            } else {
                "$currentFiscalYear (አዲስ)"
            }
        } else {
            "2020 ዓ.ም"
        }
    }

    fun currentDateTimeLabel(): String =
        "${EthiopianCalendarUtils.todayFormatted()} ${SimpleDateFormat("HH:mm", Locale.US).format(Date())}"

    fun buildLiveOrganizedBundle(
        title: String,
        nextFiscalYear: String,
        archivedByName: String,
        notes: String,
        isLiveWorkspace: Boolean,
        settings: SystemSettings,
        departments: List<GibiGubaeDepartment>,
        strategicTasks: List<StrategicPlanTask>,
        monthlyPlans: List<MonthlyActionPlan>,
        annualDocuments: List<DepartmentAnnualDocument>,
        budgetRequests: List<BudgetRequest>,
        inspectionReports: List<InspectionReport>,
        monthlyAuditSummaries: List<MonthlyAuditSummaryReport>,
        courseInspectionReports: List<CourseInspectionReport>,
        financeLedger: List<FinanceLedgerEntry>,
        fixedAssets: List<FixedAsset>,
        developmentAssets: List<DevelopmentAsset>,
        breadDailyReports: List<BreadDailyReport>,
        breadMerchantLogs: List<BreadMerchantLog>,
        teamRosters: List<TeamRosterMember>,
        broadcasts: List<BroadcastNotice>,
        spiritualTeachings: List<SpiritualTeaching>,
        dynamicSubmissions: List<DynamicFormSubmission>
    ): OrganizedArchiveBundle {
        val dateLabel = currentDateTimeLabel()
        val categories = buildList {
            // 1. Departments & Secretariat
            val orderedUnits = buildList {
                departments.firstOrNull { ExecutiveOfficeIds.isExecutiveOffice(it) }?.let { add(it) }
                addAll(departments.filterNot { ExecutiveOfficeIds.isExecutiveOffice(it) }.sortedBy { it.sortOrder })
            }
            add(
                OrganizedArchiveCategory(
                    key = "departments",
                    titleAmharic = "10ሩ ክፍላት እና ጽሕፈት ቤት",
                    sheetName = "10_ክፍላትና_ጽሕፈት_ቤት",
                    headers = listOf("ኮድ", "ስም", "ዓይነት", "የተመደበ በጀት", "የወጣ በጀት", "የበጀት ሁኔታ", "ኃላፊ", "ጸሐፊ", "የበጀት ሰነድ", "ዓላማ"),
                    rows = orderedUnits.map { d ->
                        val kind = if (ExecutiveOfficeIds.isExecutiveOffice(d)) "የበላይ አስተዳዳሪ (ጽሕፈት ቤት)" else "ክፍል"
                        val budgetHealth = when {
                            d.allocatedBudget > 0.0 && d.spentBudget > d.allocatedBudget -> "ከበጀት አልፏል"
                            d.spentBudget > 0.0 -> "በበጀት ውስጥ"
                            else -> "ወጪ የለም"
                        }
                        OrganizedRecordRow(
                            title = d.amharicName,
                            subtitle = "$kind • በጀት ${MediaAndExportUtils.formatBirr(d.allocatedBudget)} • ወጪ ${MediaAndExportUtils.formatBirr(d.spentBudget)} • $budgetHealth",
                            columns = listOf(
                                d.code,
                                d.amharicName,
                                kind,
                                String.format(Locale.US, "%.2f", d.allocatedBudget),
                                String.format(Locale.US, "%.2f", d.spentBudget),
                                budgetHealth,
                                d.leaderNamePlaceholder,
                                d.secretaryNamePlaceholder,
                                d.budgetFileName,
                                d.budgetIntendedAim.take(300)
                            )
                        )
                    }
                )
            )

            // 2. Strategic Plan Tasks (Annual Action Plan)
            add(
                OrganizedArchiveCategory(
                    key = "strategic_tasks",
                    titleAmharic = "ዓመታዊ የድርጊት ዕቅድ (Strategic Tasks)",
                    sheetName = "ዓመታዊ_ዕቅድ",
                    headers = listOf("ኮድ", "ንዑስ ክፍል", "የታቀደው ሥራ", "መለኪያ / KPI", "ሁኔታ", "የተከናወነው ሥራ / ማብራሪያ"),
                    rows = strategicTasks.sortedBy { it.taskCode }.map { t ->
                        val statusAm = when (t.status) {
                            "completed" -> "ተጠናቋል"
                            "in_progress" -> "በሂደት ላይ"
                            else -> "ገና አልተጀመረም"
                        }
                        OrganizedRecordRow(
                            title = "${t.taskCode} — ${t.titleAmharic}",
                            subtitle = "$statusAm • ${t.kpiMetric.ifBlank { t.notes.take(80) }}",
                            columns = listOf(
                                t.taskCode,
                                t.divisionCode,
                                t.titleAmharic,
                                t.kpiMetric.ifBlank { "መደበኛ" },
                                statusAm,
                                t.notes.ifBlank { t.titleAmharic.take(300) }
                            )
                        )
                    }
                )
            )

            // 3. Monthly Action Plans
            add(
                OrganizedArchiveCategory(
                    key = "monthly_plans",
                    titleAmharic = "ወርሐዊ የድርጊት ዕቅዶች",
                    sheetName = "ወርሐዊ_ዕቅዶች",
                    headers = listOf("ክፍል", "ወር", "ዓመት", "ተግባር", "የታቀደ በጀት", "ሁኔታ", "ተግዳሮት", "የኦዲት አስተያየት"),
                    rows = monthlyPlans.map { p ->
                        val planStatusAm = when (p.status) {
                            "completed" -> "ተጠናቋል"
                            "reviewed" -> "በኦዲት ተገምግሟል"
                            "submitted" -> "ቀርቧል"
                            else -> "ረቂቅ"
                        }
                        OrganizedRecordRow(
                            title = "${p.departmentName} — ${p.monthAmharic} (${p.monthlyObjective.ifBlank { p.activityTitle }})",
                            subtitle = "$planStatusAm • በጀት ${MediaAndExportUtils.formatBirr(p.plannedBudget)}",
                            columns = listOf(
                                p.departmentName,
                                p.monthAmharic,
                                p.fiscalYear,
                                p.monthlyObjective.ifBlank { p.activityTitle },
                                String.format(Locale.US, "%.2f", p.plannedBudget),
                                planStatusAm,
                                p.deptChallenges.take(300),
                                p.auditFindingsComments.take(300)
                            )
                        )
                    }
                )
            )

            // 4. Annual Plan & Budget Docs
            add(
                OrganizedArchiveCategory(
                    key = "annual_documents",
                    titleAmharic = "የዓመቱ ተግባርና በጀት ሰነዶች",
                    sheetName = "ዓመታዊ_ሰነዶች",
                    headers = listOf("ክፍል", "ዓመት", "የሰነድ ርዕስ", "ፋይል", "የተመደበ በጀት", "የተለዩ ተግባራት", "የበጀት ዝርዝር", "አስገቢ"),
                    rows = annualDocuments.map { doc ->
                        OrganizedRecordRow(
                            title = "${doc.departmentName} — ${doc.documentTitle}",
                            subtitle = "ፋይል፡ ${doc.fileName} • በጀት ${MediaAndExportUtils.formatBirr(doc.allocatedBudgetBirr)}",
                            columns = listOf(
                                doc.departmentName,
                                doc.fiscalYear,
                                doc.documentTitle,
                                doc.fileName,
                                String.format(Locale.US, "%.2f", doc.allocatedBudgetBirr),
                                doc.extractedPlan.take(600),
                                doc.extractedBudget.take(600),
                                doc.uploadedByName
                            )
                        )
                    }
                )
            )

            // 5. Budget Requests
            add(
                OrganizedArchiveCategory(
                    key = "budget_requests",
                    titleAmharic = "የበጀት ጥያቄዎች",
                    sheetName = "የበጀት_ጥያቄዎች",
                    headers = listOf("ክፍል", "ርዕስ", "የተጠየቀ ብር", "ዓላማ", "ቃለ ጉባኤ", "ሁኔታ", "በኦዲት ተስማሚ", "ማስታወሻ"),
                    rows = budgetRequests.map { r ->
                        OrganizedRecordRow(
                            title = "${r.departmentName} — ${r.lineItem}",
                            subtitle = "${MediaAndExportUtils.formatBirr(r.requestedAmount)} • ${r.status} • ቃለ ጉባኤ ${r.minutesRef.ifBlank { "—" }}",
                            columns = listOf(
                                r.departmentName,
                                r.lineItem,
                                String.format(Locale.US, "%.2f", r.requestedAmount),
                                r.purpose.take(300),
                                r.minutesRef,
                                r.status,
                                if (r.auditorCompliant) "አዎ" else "አይ",
                                r.auditorNotes.take(250)
                            )
                        )
                    }
                )
            )

            // 6. Meeting Inspection Reports
            add(
                OrganizedArchiveCategory(
                    key = "inspection_reports",
                    titleAmharic = "የስብሰባ ኢንስፔክሽን ሪፖርቶች",
                    sheetName = "ስብሰባ_ኢንስፔክሽን",
                    headers = listOf("መለያ ቁጥር", "ርዕስ", "ቀን", "ክፍል", "ምልዓተ ጉባኤ", "ስጋት", "ሁኔታ", "ግኝት", "የእርምት እርምጃ", "ኦዲተር"),
                    rows = inspectionReports.map { i ->
                        OrganizedRecordRow(
                            title = "${i.meetingTitle} (${i.meetingDate})",
                            subtitle = "ክፍል፡ ${i.auditedDepartment.ifBlank { "—" }} • ስጋት፡ ${i.riskRating} • ${i.presentCount}/${i.invitedCount} ተገኙ",
                            columns = listOf(
                                i.documentRefNo,
                                i.meetingTitle,
                                i.meetingDate,
                                i.auditedDepartment,
                                if (i.quorumMet) "ተሟልቷል (${i.presentCount}/${i.invitedCount})" else "አልተሟላም (${i.presentCount}/${i.invitedCount})",
                                i.riskRating,
                                i.status,
                                i.findingExecution.take(350),
                                i.correctiveActions.take(350),
                                i.auditorNamePlaceholder
                            )
                        )
                    }
                )
            )

            // 7. Monthly Audit Summaries
            add(
                OrganizedArchiveCategory(
                    key = "monthly_audit_summaries",
                    titleAmharic = "ወርሐዊ የኦዲት ማጠቃለያ ሪፖርቶች",
                    sheetName = "ወርሐዊ_ማጠቃለያ",
                    headers = listOf("መለያ ቁጥር", "ወር", "ዓመት", "የታዩ ክፍላት", "ደረጃ", "ከፍተኛ/መካከለኛ/ዝቅተኛ", "ዋና ማጠቃለያ", "ዋና ኦዲተር"),
                    rows = monthlyAuditSummaries.map { s ->
                        OrganizedRecordRow(
                            title = "${s.auditMonth} ${s.fiscalYear} — ${s.documentRefNo}",
                            subtitle = "${s.auditedDepartmentsCount} ክፍላት • ደረጃ፡ ${s.overallCenterRating} • ስጋት (${s.highRiskCount}/${s.mediumRiskCount}/${s.lowRiskCount})",
                            columns = listOf(
                                s.documentRefNo,
                                s.auditMonth,
                                s.fiscalYear,
                                s.auditedDepartmentsCount.toString(),
                                s.overallCenterRating,
                                "H:${s.highRiskCount} M:${s.mediumRiskCount} L:${s.lowRiskCount}",
                                s.executiveSummary.take(400),
                                s.leadAuditorName
                            )
                        )
                    }
                )
            )

            // 8. Course Inspections
            add(
                OrganizedArchiveCategory(
                    key = "course_inspections",
                    titleAmharic = "የኮርስ ኢንስፔክሽን ሪፖርቶች",
                    sheetName = "ኮርስ_ኢንስፔክሽን",
                    headers = listOf("መለያ", "ቀን", "የኮርስ ርዕስ", "መምህር", "ባች", "ወንድ", "ሴት", "ስጋት", "ጠንካራ ጎን", "ክፍተት", "ምክረ ሐሳብ"),
                    rows = courseInspectionReports.map { c ->
                        OrganizedRecordRow(
                            title = "${c.courseTitle} (${c.reportDate})",
                            subtitle = "መምህር፡ ${c.teacherName.ifBlank { "—" }} • ተማሪዎች፡ ${c.maleStudentCount + c.femaleStudentCount} • ስጋት፡ ${c.riskRating}",
                            columns = listOf(
                                c.documentRefNo,
                                c.reportDate,
                                c.courseTitle,
                                c.teacherName,
                                c.batchName,
                                c.maleStudentCount.toString(),
                                c.femaleStudentCount.toString(),
                                c.riskRating,
                                c.feedbackStrengths.take(250),
                                c.feedbackGaps.take(250),
                                c.feedbackRecommendations.take(250)
                            )
                        )
                    }
                )
            )

            // 9. Finance Ledger
            add(
                OrganizedArchiveCategory(
                    key = "finance_ledger",
                    titleAmharic = "የፋይናንስ ገቢና ወጪ መዝገብ",
                    sheetName = "ፋይናንስ_መዝገብ",
                    headers = listOf("ቀን", "ዓይነት", "ምድብ", "ክፍል", "ዝርዝር", "መጠን (ብር)", "ቃለ ጉባኤ", "ከዕቅድ ውጭ", "ተወራርዷል"),
                    rows = financeLedger.map { f ->
                        val typeAm = if (f.entryType == "income") "ገቢ" else "ወጪ"
                        OrganizedRecordRow(
                            title = "$typeAm — ${f.category} (${MediaAndExportUtils.formatBirr(f.amount)})",
                            subtitle = "${f.entryDate} • ${f.departmentName} • ${f.description.take(90)}",
                            columns = listOf(
                                f.entryDate,
                                typeAm,
                                f.category,
                                f.departmentName,
                                f.description.take(300),
                                String.format(Locale.US, "%.2f", f.amount),
                                f.minutesRef,
                                if (f.unplannedFlag) "አዎ" else "አይ",
                                if (f.settledFlag) "አዎ" else "አይ"
                            )
                        )
                    }
                )
            )

            // 10. Fixed Assets
            add(
                OrganizedArchiveCategory(
                    key = "fixed_assets",
                    titleAmharic = "ቋሚ ንብረት ቆጠራ",
                    sheetName = "ቋሚ_ንብረት",
                    headers = listOf("ኮድ", "የንብረት ስም", "ምድብ", "ብዛት", "ሁኔታ", "ክፍል", "ርክክብ ማረጋገጫ", "የቆጠራ ቀን", "ማስታወሻ"),
                    rows = fixedAssets.map { a ->
                        OrganizedRecordRow(
                            title = "${a.assetCode} — ${a.assetName}",
                            subtitle = "ብዛት፡ ${a.quantity} • ${a.assignedDepartment} • ሁኔታ፡ ${a.condition}",
                            columns = listOf(
                                a.assetCode,
                                a.assetName,
                                a.category,
                                a.quantity.toString(),
                                a.condition,
                                a.assignedDepartment,
                                if (a.handoverSigned) "ተፈርሟል" else "አልተፈረመም",
                                a.trimesterCountDate,
                                a.notes.take(250)
                            )
                        )
                    }
                )
            )

            // 11. Development / Department Property Assets
            add(
                OrganizedArchiveCategory(
                    key = "development_assets",
                    titleAmharic = "የክፍላት ንብረት ቆጠራ",
                    sheetName = "የክፍላት_ንብረት",
                    headers = listOf("ኮድ", "ንብረት", "ክፍል", "ወር", "መለኪያ", "ቀሪ ብዛት", "ጠቅላላ ዋጋ (ብር)", "ተረካቢ", "ሁኔታ", "ወርሐዊ ቁጥጥር"),
                    rows = developmentAssets.map { a ->
                        OrganizedRecordRow(
                            title = "${a.itemCode} — ${a.itemName}",
                            subtitle = "${a.departmentName.ifBlank { a.category }} • ቀሪ ${a.currentBalanceQty} ${a.unit} • ${MediaAndExportUtils.formatBirr(a.totalValueBirr)}",
                            columns = listOf(
                                a.itemCode,
                                a.itemName,
                                a.departmentName,
                                a.trackingMonth,
                                a.unit,
                                a.currentBalanceQty.toString(),
                                String.format(Locale.US, "%.2f", a.totalValueBirr),
                                a.custodian,
                                a.condition,
                                a.monthlyCheckStatus
                            )
                        )
                    }
                )
            )

            // 12. Fasting Bread Daily Reports
            add(
                OrganizedArchiveCategory(
                    key = "bread_daily_reports",
                    titleAmharic = "የጾም ዳቦ ዕለታዊ ሪፖርቶች",
                    sheetName = "የጾም_ዳቦ_ዕለታዊ",
                    headers = listOf("ቀን", "ሳምንት", "ወር", "የወጣ ዳቦ", "ለተቸገሩ", "የተሸጠ", "ገቢ (ብር)", "ባንክ የገባ (ብር)", "ኦዲተር", "ርክክብ"),
                    rows = breadDailyReports.map { b ->
                        OrganizedRecordRow(
                            title = "${b.reportDate} (ሳምንት ${b.weekNumber} • ${b.monthLabel})",
                            subtitle = "የወጣ ${b.totalIssued} • ገቢ ${MediaAndExportUtils.formatBirr(b.totalRevenueBirr)} • ባንክ ${MediaAndExportUtils.formatBirr(b.bankDepositedBirr)}",
                            columns = listOf(
                                b.reportDate,
                                b.weekNumber.toString(),
                                b.monthLabel,
                                b.totalIssued.toString(),
                                b.givenToNeedy.toString(),
                                b.soldCount.toString(),
                                String.format(Locale.US, "%.2f", b.totalRevenueBirr),
                                String.format(Locale.US, "%.2f", b.bankDepositedBirr),
                                b.auditorOnDuty,
                                if (b.handoverConfirmed) "ተረጋግጧል (${b.handoverReceiver})" else "አልተረጋገጠም"
                            )
                        )
                    }
                )
            )

            // 13. Bread Merchant Dube Logs
            add(
                OrganizedArchiveCategory(
                    key = "bread_merchant_logs",
                    titleAmharic = "የነጋዴ ዳቦ ዱቤ መዝገብ",
                    sheetName = "የነጋዴ_ዱቤ",
                    headers = listOf("ቀን", "የነጋዴ ስም", "ደረጃ", "የዳቦ ብዛት", "ጠቅላላ ብር", "ያልተከፈለ ዱቤ", "የትላንት የተሰበሰበ", "ተከፍሏል"),
                    rows = breadMerchantLogs.map { m ->
                        OrganizedRecordRow(
                            title = "${m.merchantName} (${m.reportDate})",
                            subtitle = "ዳቦ ${m.breadCount} • ዱቤ ${MediaAndExportUtils.formatBirr(m.unpaidCreditToday)} • ${if (m.settled) "ተከፍሏል" else "አልተከፈለም"}",
                            columns = listOf(
                                m.reportDate,
                                m.merchantName,
                                m.grade,
                                m.breadCount.toString(),
                                String.format(Locale.US, "%.2f", m.breadBirr),
                                String.format(Locale.US, "%.2f", m.unpaidCreditToday),
                                String.format(Locale.US, "%.2f", m.yesterdayCreditCollected),
                                if (m.settled) "አዎ" else "አይ"
                            )
                        )
                    }
                )
            )

            // 14. Team Roster
            add(
                OrganizedArchiveCategory(
                    key = "team_rosters",
                    titleAmharic = "የኦዲት ቡድን ዝርዝር",
                    sheetName = "የኦዲት_ቡድን",
                    headers = listOf("ክፍል", "ኃላፊነት", "ስም", "ስልክ", "ዲፓርትመንት/ባች", "ተግባር", "ተረኛ ቀን"),
                    rows = teamRosters.sortedBy { it.sortOrder }.map { m ->
                        OrganizedRecordRow(
                            title = "${m.roleTitle} — ${m.memberNamePlaceholder.ifBlank { "—" }}",
                            subtitle = "ክፍል፡ ${m.section} • ስልክ፡ ${m.phone.ifBlank { "—" }}",
                            columns = listOf(
                                m.section,
                                m.roleTitle,
                                m.memberNamePlaceholder,
                                m.phone,
                                m.batchDepartment,
                                m.assignedDuties.take(250),
                                m.shiftDay
                            )
                        )
                    }
                )
            )

            // 15. Broadcast Notices
            add(
                OrganizedArchiveCategory(
                    key = "broadcasts",
                    titleAmharic = "ማስታወቂያዎች",
                    sheetName = "ማስታወቂያዎች",
                    headers = listOf("ርዕስ", "ተቀባይ ቡድን", "ቅድሚያ", "ላኪ", "መልዕክት"),
                    rows = broadcasts.map { n ->
                        OrganizedRecordRow(
                            title = n.title,
                            subtitle = "ለ፡ ${n.targetTeam} • ላኪ፡ ${n.authorName} • ${n.priority}",
                            columns = listOf(
                                n.title,
                                n.targetTeam,
                                n.priority,
                                n.authorName,
                                n.message.take(400)
                            )
                        )
                    }
                )
            )

            // 16. Spiritual Teachings
            add(
                OrganizedArchiveCategory(
                    key = "spiritual_teachings",
                    titleAmharic = "መንፈሳዊ ትምህርቶች",
                    sheetName = "መንፈሳዊ_ትምህርቶች",
                    headers = listOf("ርዕስ", "ምድብ", "አዘጋጅ", "ሊንክ", "ጽሑፍ"),
                    rows = spiritualTeachings.map { s ->
                        OrganizedRecordRow(
                            title = s.title,
                            subtitle = "${s.category} • አዘጋጅ፡ ${s.authorName}",
                            columns = listOf(
                                s.title,
                                s.category,
                                s.authorName,
                                s.linkUrl,
                                s.bodyText.take(500)
                            )
                        )
                    }
                )
            )

            // 17. Custom Dynamic Form Submissions
            if (dynamicSubmissions.isNotEmpty()) {
                add(
                    OrganizedArchiveCategory(
                        key = "dynamic_submissions",
                        titleAmharic = "የብጁ ቅጽ ምላሾች",
                        sheetName = "ብጁ_ቅጽ_ምላሾች",
                        headers = listOf("የቅጽ ርዕስ", "ላኪ", "የተሞሉ መረጃዎች"),
                        rows = dynamicSubmissions.map { sub ->
                            OrganizedRecordRow(
                                title = sub.formTitle,
                                subtitle = "ላኪ፡ ${sub.submitterName}",
                                columns = listOf(sub.formTitle, sub.submitterName, sub.answers.take(600))
                            )
                        }
                    )
                )
            }
        }

        val totalIncome = financeLedger.filter { it.entryType == "income" }.sumOf { it.amount }
        val totalExpense = financeLedger.filter { it.entryType == "expense" }.sumOf { it.amount }
        val breadRevenue = breadDailyReports.sumOf { it.totalRevenueBirr }
        val totalCount = categories.sumOf { it.count.toLong() }

        val jsonRoot = serializeCategoriesToJson(
            title = title,
            fiscalYear = settings.fiscalYear,
            nextFiscalYear = nextFiscalYear,
            archivedDateLabel = dateLabel,
            archivedByName = archivedByName,
            notes = notes,
            gaApprovedBudget = settings.gaApprovedBudget,
            totalIncome = totalIncome,
            totalExpense = totalExpense,
            breadRevenue = breadRevenue,
            categories = categories
        )

        return OrganizedArchiveBundle(
            archiveId = if (isLiveWorkspace) "live_workspace" else "",
            title = title,
            fiscalYear = settings.fiscalYear,
            nextFiscalYear = nextFiscalYear,
            archivedDateLabel = dateLabel,
            archivedByName = archivedByName,
            notes = notes,
            isLiveWorkspace = isLiveWorkspace,
            totalRecordsCount = totalCount,
            totalIncomeBirr = totalIncome,
            totalExpenseBirr = totalExpense,
            gaApprovedBudgetBirr = settings.gaApprovedBudget,
            breadRevenueBirr = breadRevenue,
            categories = categories,
            rawJson = jsonRoot
        )
    }

    fun toFirestoreArchiveEntity(bundle: OrganizedArchiveBundle): FiscalYearArchive {
        val countsObj = JSONObject()
        bundle.categories.forEach { cat ->
            countsObj.put(cat.key, cat.count)
        }
        val safeJson = fitJsonWithinFirestoreLimit(bundle)
        return FiscalYearArchive(
            archiveTitle = bundle.title.trim().take(200).ifBlank { "${bundle.fiscalYear} መዝገብ ማኅደር" },
            fiscalYear = bundle.fiscalYear.trim().take(40).ifBlank { "2019 ዓ.ም" },
            nextFiscalYear = bundle.nextFiscalYear.trim().take(40).ifBlank { suggestNextFiscalYear(bundle.fiscalYear) },
            archivedDateLabel = bundle.archivedDateLabel.trim().take(80).ifBlank { currentDateTimeLabel() },
            archivedByName = bundle.archivedByName.trim().take(120).ifBlank { "Owner" },
            notes = bundle.notes.trim().take(1500),
            totalRecordsCount = bundle.totalRecordsCount,
            totalIncomeBirr = bundle.totalIncomeBirr.coerceAtLeast(0.0),
            totalExpenseBirr = bundle.totalExpenseBirr.coerceAtLeast(0.0),
            gaApprovedBudgetBirr = bundle.gaApprovedBudgetBirr.coerceAtLeast(0.0),
            breadRevenueBirr = bundle.breadRevenueBirr.coerceAtLeast(0.0),
            categoryCountsJson = countsObj.toString().take(8000),
            organizedDataJson = safeJson
        )
    }

    fun parseStoredArchive(archive: FiscalYearArchive): OrganizedArchiveBundle {
        val categories = mutableListOf<OrganizedArchiveCategory>()
        try {
            val root = JSONObject(archive.organizedDataJson.ifBlank { "{}" })
            val arr = root.optJSONArray("categories") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val headersArr = obj.optJSONArray("headers") ?: JSONArray()
                val headers = (0 until headersArr.length()).map { headersArr.optString(it) }
                val rowsArr = obj.optJSONArray("rows") ?: JSONArray()
                val rows = (0 until rowsArr.length()).mapNotNull { rIdx ->
                    val rObj = rowsArr.optJSONObject(rIdx) ?: return@mapNotNull null
                    val colsArr = rObj.optJSONArray("columns") ?: JSONArray()
                    val cols = (0 until colsArr.length()).map { colsArr.optString(it) }
                    OrganizedRecordRow(
                        title = rObj.optString("title"),
                        subtitle = rObj.optString("subtitle"),
                        columns = cols
                    )
                }
                categories.add(
                    OrganizedArchiveCategory(
                        key = obj.optString("key", "cat_$i"),
                        titleAmharic = obj.optString("titleAmharic", "ምድብ ${i + 1}"),
                        sheetName = obj.optString("sheetName", "Sheet_${i + 1}"),
                        headers = headers,
                        rows = rows
                    )
                )
            }
        } catch (_: Exception) {
            // Keep empty list safely if malformed
        }

        return OrganizedArchiveBundle(
            archiveId = archive.id,
            title = archive.archiveTitle.ifBlank { "${archive.fiscalYear} መዝገብ ማኅደር" },
            fiscalYear = archive.fiscalYear,
            nextFiscalYear = archive.nextFiscalYear,
            archivedDateLabel = archive.archivedDateLabel,
            archivedByName = archive.archivedByName,
            notes = archive.notes,
            isLiveWorkspace = false,
            totalRecordsCount = archive.totalRecordsCount,
            totalIncomeBirr = archive.totalIncomeBirr,
            totalExpenseBirr = archive.totalExpenseBirr,
            gaApprovedBudgetBirr = archive.gaApprovedBudgetBirr,
            breadRevenueBirr = archive.breadRevenueBirr,
            categories = categories,
            rawJson = archive.organizedDataJson
        )
    }

    private fun serializeCategoriesToJson(
        title: String,
        fiscalYear: String,
        nextFiscalYear: String,
        archivedDateLabel: String,
        archivedByName: String,
        notes: String,
        gaApprovedBudget: Double,
        totalIncome: Double,
        totalExpense: Double,
        breadRevenue: Double,
        categories: List<OrganizedArchiveCategory>,
        maxCellChars: Int = 600
    ): String {
        val root = JSONObject()
        root.put("archiveTitle", title)
        root.put("fiscalYear", fiscalYear)
        root.put("nextFiscalYear", nextFiscalYear)
        root.put("archivedDateLabel", archivedDateLabel)
        root.put("archivedByName", archivedByName)
        root.put("notes", notes)
        root.put("summary", JSONObject().apply {
            put("totalRecordsCount", categories.sumOf { it.count })
            put("gaApprovedBudgetBirr", gaApprovedBudget)
            put("totalIncomeBirr", totalIncome)
            put("totalExpenseBirr", totalExpense)
            put("breadRevenueBirr", breadRevenue)
        })
        val catsArr = JSONArray()
        categories.forEach { cat ->
            val catObj = JSONObject()
            catObj.put("key", cat.key)
            catObj.put("titleAmharic", cat.titleAmharic)
            catObj.put("sheetName", cat.sheetName)
            catObj.put("headers", JSONArray(cat.headers))
            val rowsArr = JSONArray()
            cat.rows.forEach { row ->
                val rowObj = JSONObject()
                rowObj.put("title", row.title.take(240))
                rowObj.put("subtitle", row.subtitle.take(300))
                rowObj.put("columns", JSONArray(row.columns.map { it.take(maxCellChars) }))
                rowsArr.put(rowObj)
            }
            catObj.put("rows", rowsArr)
            catsArr.put(catObj)
        }
        root.put("categories", catsArr)
        return root.toString()
    }

    private fun fitJsonWithinFirestoreLimit(bundle: OrganizedArchiveBundle): String {
        if (bundle.rawJson.length <= MAX_FIRESTORE_JSON_CHARS) return bundle.rawJson
        // Progressively tighten long text cells if a huge dataset approaches Firestore's 1MB cap
        for (limit in listOf(220, 110, 60)) {
            val compact = serializeCategoriesToJson(
                title = bundle.title,
                fiscalYear = bundle.fiscalYear,
                nextFiscalYear = bundle.nextFiscalYear,
                archivedDateLabel = bundle.archivedDateLabel,
                archivedByName = bundle.archivedByName,
                notes = bundle.notes,
                gaApprovedBudget = bundle.gaApprovedBudgetBirr,
                totalIncome = bundle.totalIncomeBirr,
                totalExpense = bundle.totalExpenseBirr,
                breadRevenue = bundle.breadRevenueBirr,
                categories = bundle.categories,
                maxCellChars = limit
            )
            if (compact.length <= MAX_FIRESTORE_JSON_CHARS) return compact
        }
        return serializeCategoriesToJson(
            title = bundle.title,
            fiscalYear = bundle.fiscalYear,
            nextFiscalYear = bundle.nextFiscalYear,
            archivedDateLabel = bundle.archivedDateLabel,
            archivedByName = bundle.archivedByName,
            notes = bundle.notes,
            gaApprovedBudget = bundle.gaApprovedBudgetBirr,
            totalIncome = bundle.totalIncomeBirr,
            totalExpense = bundle.totalExpenseBirr,
            breadRevenue = bundle.breadRevenueBirr,
            categories = bundle.categories.map { it.copy(rows = it.rows.take(150)) },
            maxCellChars = 60
        ).take(MAX_FIRESTORE_JSON_CHARS)
    }

    // --- MULTI-FORMAT EXPORTS (EXCEL WORKBOOK, PDF, WORD, JSON) ---

    fun exportBundleAsMultiSheetExcel(
        context: Context,
        bundle: OrganizedArchiveBundle
    ): Result<Uri> {
        val summaryRows = buildList {
            add(listOf("የማኅደር ስም", bundle.title))
            add(listOf("የበጀት ዓመት", bundle.fiscalYear))
            add(listOf("ቀጣይ ዓመት", bundle.nextFiscalYear))
            add(listOf("የተቀመጠበት ቀን", bundle.archivedDateLabel))
            add(listOf("ያዘጋጀው ኃላፊ", bundle.archivedByName))
            add(listOf("ጠቅላላ መዛግብት", bundle.totalRecordsCount.toString()))
            add(listOf("የጠቅላላ ጉባኤ በጀት", MediaAndExportUtils.formatBirr(bundle.gaApprovedBudgetBirr)))
            add(listOf("ጠቅላላ ገቢ", MediaAndExportUtils.formatBirr(bundle.totalIncomeBirr)))
            add(listOf("ጠቅላላ ወጪ", MediaAndExportUtils.formatBirr(bundle.totalExpenseBirr)))
            add(listOf("የጾም ዳቦ ገቢ", MediaAndExportUtils.formatBirr(bundle.breadRevenueBirr)))
            if (bundle.notes.isNotBlank()) add(listOf("ማስታወሻ", bundle.notes))
            add(listOf("—", "—"))
            bundle.categories.forEach { cat ->
                add(listOf(cat.titleAmharic, "${cat.count} መዛግብት"))
            }
        }
        val sheets = buildList {
            add(
                XlsxExportUtils.XlsxSheetData(
                    sheetName = "ማጠቃለያ",
                    headers = listOf("መረጃ / ምድብ", "ዝርዝር / ብዛት"),
                    rows = summaryRows
                )
            )
            bundle.categories.forEach { cat ->
                val dataRows = if (cat.rows.isEmpty()) {
                    listOf(List(cat.headers.size) { idx -> if (idx == 0) "ምንም መረጃ አልተመዘገበም" else "—" })
                } else {
                    cat.rows.map { it.columns }
                }
                add(
                    XlsxExportUtils.XlsxSheetData(
                        sheetName = cat.sheetName,
                        headers = cat.headers,
                        rows = dataRows
                    )
                )
            }
        }
        return XlsxExportUtils.exportMultiSheetXlsxAndShare(
            context = context,
            fileName = "WKU_Audit_Organized_Archive_${bundle.fiscalYear}.xlsx",
            sheets = sheets,
            shareTitle = "የተደራጀ ሙሉ መዝገብ ኤክሴል (${bundle.fiscalYear})"
        )
    }

    fun exportSingleCategoryAsExcel(
        context: Context,
        bundle: OrganizedArchiveBundle,
        category: OrganizedArchiveCategory
    ): Result<Uri> {
        val rows = if (category.rows.isEmpty()) {
            listOf(List(category.headers.size) { idx -> if (idx == 0) "ምንም መረጃ የለም" else "—" })
        } else {
            category.rows.map { it.columns }
        }
        return XlsxExportUtils.exportTableAsXlsxAndShare(
            context = context,
            fileName = "WKU_Audit_${category.key}_${bundle.fiscalYear}.xlsx",
            sheetName = category.sheetName,
            headers = category.headers,
            rows = rows,
            shareTitle = "${category.titleAmharic} (${bundle.fiscalYear})"
        )
    }

    fun buildReportSections(
        bundle: OrganizedArchiveBundle,
        singleCategory: OrganizedArchiveCategory? = null
    ): List<Pair<String, List<String>>> {
        val targetCats = if (singleCategory != null) listOf(singleCategory) else bundle.categories
        return buildList {
            add(
                "የተደራጀ የመረጃ ማኅደር ማጠቃለያ (${bundle.fiscalYear})" to buildList {
                    add("የማኅደር ስም፡ ${bundle.title}")
                    add("የበጀት ዓመት፡ ${bundle.fiscalYear} | ቀጣይ ዓመት፡ ${bundle.nextFiscalYear}")
                    add("የተቀመጠበት ቀን፡ ${bundle.archivedDateLabel} | ያዘጋጀው፡ ${bundle.archivedByName}")
                    add("ጠቅላላ መዛግብት፡ ${bundle.totalRecordsCount} | የጠቅላላ ጉባኤ በጀት፡ ${MediaAndExportUtils.formatBirr(bundle.gaApprovedBudgetBirr)}")
                    add("ጠቅላላ ገቢ፡ ${MediaAndExportUtils.formatBirr(bundle.totalIncomeBirr)} | ጠቅላላ ወጪ፡ ${MediaAndExportUtils.formatBirr(bundle.totalExpenseBirr)} | የጾም ዳቦ ገቢ፡ ${MediaAndExportUtils.formatBirr(bundle.breadRevenueBirr)}")
                    if (bundle.notes.isNotBlank()) add("ማስታወሻ፡ ${bundle.notes}")
                }
            )
            targetCats.forEachIndexed { idx, cat ->
                val lines = if (cat.rows.isEmpty()) {
                    listOf("በዚህ ምድብ ውስጥ የተመዘገበ መረጃ የለም።")
                } else {
                    buildList {
                        add(cat.headers.joinToString(" | "))
                        cat.rows.forEachIndexed { rIdx, row ->
                            add("${rIdx + 1}. ${row.title} — ${row.subtitle}")
                        }
                    }
                }
                add("${idx + 1}. ${cat.titleAmharic} (${cat.count})" to lines)
            }
        }
    }

    fun exportBundleAsPdf(
        context: Context,
        bundle: OrganizedArchiveBundle,
        settings: SystemSettings,
        singleCategory: OrganizedArchiveCategory? = null
    ): Result<Uri> {
        val label = singleCategory?.titleAmharic ?: bundle.title
        val suffix = singleCategory?.key ?: "Full_Archive"
        return MediaAndExportUtils.exportTextSectionsAsPdf(
            context = context,
            fileName = "WKU_Audit_${suffix}_${bundle.fiscalYear}.pdf",
            reportTitle = label,
            fiscalYear = bundle.fiscalYear,
            leaderTitle = settings.leaderTitle,
            leaderName = settings.leaderNamePlaceholder,
            sections = buildReportSections(bundle, singleCategory)
        )
    }

    fun exportBundleAsDocx(
        context: Context,
        bundle: OrganizedArchiveBundle,
        settings: SystemSettings,
        singleCategory: OrganizedArchiveCategory? = null
    ): Result<Uri> {
        val label = singleCategory?.titleAmharic ?: bundle.title
        val suffix = singleCategory?.key ?: "Full_Archive"
        return MediaAndExportUtils.exportTextSectionsAsDocx(
            context = context,
            fileName = "WKU_Audit_${suffix}_${bundle.fiscalYear}.docx",
            reportTitle = label,
            fiscalYear = bundle.fiscalYear,
            leaderTitle = settings.leaderTitle,
            leaderName = settings.leaderNamePlaceholder,
            sections = buildReportSections(bundle, singleCategory)
        )
    }

    fun exportBundleAsJson(
        context: Context,
        bundle: OrganizedArchiveBundle
    ): Result<Uri> {
        val pretty = try {
            JSONObject(bundle.rawJson).toString(2)
        } catch (_: Exception) {
            bundle.rawJson
        }
        return MediaAndExportUtils.exportJsonBackupAndShare(
            context = context,
            fileName = "WKU_Audit_Archive_${bundle.fiscalYear}.json",
            jsonPayload = pretty
        )
    }
}
