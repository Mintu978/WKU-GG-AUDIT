package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val WORKSPACE_ID = "wku_audit_main"
const val BOOTSTRAPPED_OWNER_EMAIL = "randomuse978@gmail.com"

object UserRoles {
    const val OWNER = "owner"
    const val ADMIN = "admin"
    const val AUDITOR = "auditor"
    const val SIRA_ASFETSAMI = "sira_asfetsami"
    const val MAEKEL = "maekel"
    const val VISITOR = "visitor"

    private val EXECUTIVE_CHAT_KEYWORDS = listOf(
        "ጽሕፈት ቤት",
        "ጽ/ቤት",
        "ስራ አስፈጻሚ",
        "ሥራ አስፈጻሚ",
        "tsihefet",
        "tsihfet",
        "office_tsihefet_bet",
        "exec_office",
        "sira_asfetsami"
    )

    fun isTsihefetBetOrExecutiveMember(profile: UserProfile): Boolean {
        val candidates = listOf(profile.serviceDepartment, profile.department, profile.assignedGroup)
        return candidates.any { raw ->
            val normalized = raw.trim().lowercase()
            normalized.isNotEmpty() && EXECUTIVE_CHAT_KEYWORDS.any { normalized.contains(it) }
        }
    }

    fun canAccessExecutiveChat(profile: UserProfile): Boolean {
        if (profile.status != UserStatuses.APPROVED) return false
        return profile.role == OWNER ||
            profile.role == SIRA_ASFETSAMI ||
            (profile.role != VISITOR && isTsihefetBetOrExecutiveMember(profile))
    }

    fun canAccessMaekelChat(profile: UserProfile): Boolean {
        if (profile.status != UserStatuses.APPROVED) return false
        return profile.role == OWNER || profile.role == ADMIN || profile.role == MAEKEL
    }
}

object ResponsibilityOptions {
    const val TETERI = "ተጠሪ"
    const val MIKITIL = "ምክትል"
    const val TSEHAFI = "ጸሐፊ"
    const val ABAL = "አባል"
    val ALL = listOf(TETERI, MIKITIL, TSEHAFI, ABAL)
}

object UserStatuses {
    const val PENDING = "pending_approval"
    const val APPROVED = "approved"
    const val REJECTED = "rejected"
}

object SexOptions {
    const val MALE = "Male"
    const val FEMALE = "Female"
    val ALL = listOf(MALE, FEMALE)
}

object AuditorGroups {
    val ALL = listOf(
        "Operational Audit (ክዋኔ ኦዲት)",
        "Financial Audit (ፋይናንስ ኦዲት)",
        "Fasting Bread Audit (የጾም ዳቦ ኦዲት)",
        "General Inspection (አጠቃላይ ኢንስፔክሽን)",
        "Department Oversight (የክፍላት ክትትል)"
    )
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val workspaceId: String = WORKSPACE_ID,
    val displayName: String = "",
    val email: String = "",
    val requestedRole: String = UserRoles.VISITOR,
    val role: String = UserRoles.VISITOR,
    val status: String = UserStatuses.APPROVED,
    val department: String = "",
    val batch: String = "",
    val serviceDepartment: String = "",
    val responsibility: String = "",
    val phone: String = "",
    val sex: String = "",
    val idNumber: String = "",
    val yenesehaAbat: String = "",
    val assignedGroup: String = "",
    val portalPasswordHash: String = "",
    val passwordResetBy: String = "",
    @ServerTimestamp val passwordUpdatedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AccessRequest(
    @DocumentId val id: String = "",
    val workspaceId: String = WORKSPACE_ID,
    val requesterUid: String = "",
    val requesterName: String = "",
    val requesterEmail: String = "",
    val requestType: String = "account_help",
    val details: String = "",
    val status: String = "open",
    val resolvedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

fun isPlaceholderLeaderName(name: String?): Boolean {
    val clean = name?.trim().orEmpty()
    if (clean.isBlank()) return true
    return clean.contains("[") ||
        clean.contains("Editable", ignoreCase = true) ||
        clean.contains("____") ||
        clean == "—" ||
        clean == "-" ||
        clean == "የክፍሉ ኃላፊ" ||
        clean == "የክፍል ኃላፊ" ||
        clean == "የኦዲት ክፍል ኃላፊ"
}

/**
 * Resolves the approving department head name ("ያረጋገጠው የክፍሉ ኃላፊ") across all forms & exports.
 * Whenever the Owner's real display name is synced in SystemSettings.leaderNamePlaceholder,
 * it is always used as the approving head name.
 */
fun resolveOwnerHeadName(existing: String?, ownerLeaderName: String): String {
    val cleanOwner = ownerLeaderName.trim()
    if (!isPlaceholderLeaderName(cleanOwner)) return cleanOwner
    return existing?.trim().orEmpty().takeUnless { isPlaceholderLeaderName(it) } ?: cleanOwner
}

@Keep
@IgnoreExtraProperties
data class SystemSettings(
    @DocumentId val id: String = "global",
    val workspaceId: String = WORKSPACE_ID,
    val fiscalYear: String = "2019 ዓ.ም",
    val leaderTitle: String = "የኦዲትና ኢንስፔክሽን ክፍል ኃላፊ",
    val leaderNamePlaceholder: String = "[Editable Leader Name]",
    val gaApprovedBudget: Double = 0.0,
    val gaMinutesRef: String = "",
    val totalPlanPointsTarget: Double = 100.0,
    val breadPriceTiers: String = "9,10,11,12,15",
    val customLogoBase64: String = "",
    val breadNeedySupportPhotoBase64: String = "",
    val breadNeedyFeedingPhotoBase64: String = "",
    val ownerUid: String = "",
    val ownerEmail: String = "",
    val gibiGubaeVision: String = "",
    val gibiGubaeMission: String = "",
    val gibiGubaeObjectives: String = "",
    val gibiGubaePlan: String = "",
    val monthlyPlanOpenDay: Long = 1L,
    val monthlyPlanDeadlineDay: Long = 10L,
    val monthlyPlanWindowEnabled: Boolean = false,
    val monthlyPlanForceClosed: Boolean = false,
    val githubUpdateRepo: String = "",
    val latestApkDownloadUrl: String = "",
    val latestAppVersionCode: Long = 0L,
    val latestAppVersionName: String = "",
    val appUpdateReleaseNotes: String = "",
    val updatedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedBreadTiers(): List<Double> =
        breadPriceTiers.split(",")
            .mapNotNull { it.trim().toDoubleOrNull() }
            .filter { it > 0.0 }
            .ifEmpty { listOf(9.0, 10.0, 11.0, 12.0, 15.0) }
}

@Keep
@IgnoreExtraProperties
data class GibiGubaeDepartment(
    @DocumentId val id: String = "",
    val workspaceId: String = WORKSPACE_ID,
    val code: String = "",
    val amharicName: String = "",
    val englishName: String = "",
    val subDivisions: List<String> = emptyList(),
    val sectors: List<String> = emptyList(),
    val leaderNamePlaceholder: String = "[Editable Leader Name]",
    val secretaryNamePlaceholder: String = "[Editable Secretary Name]",
    val bylawMandates: List<String> = emptyList(),
    val allocatedBudget: Double = 0.0,
    val spentBudget: Double = 0.0,
    val executionPercent: Double = 0.0,
    val budgetFileName: String = "",
    val budgetIntendedAim: String = "",
    val budgetFileSummary: String = "",
    val workDescription: String = "",
    val sortOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

/**
 * Identifier constants for the Gibi Gubae Secretariat / Executive Office (ጽሕፈት ቤት).
 * ጽሕፈት ቤት is the superior administrative office over the 10 departments (with 3 members:
 * ሰብሳቢ, ምክትል ሰብሳቢ, ጸሐፊ) and is NEVER counted as one of the 10 departments.
 */
object ExecutiveOfficeIds {
    const val SECRETARIAT_ID = "office_tsihefet_bet"
    const val SECRETARIAT_CODE = "EXEC_OFFICE"

    fun isExecutiveOffice(dept: GibiGubaeDepartment): Boolean =
        dept.id == SECRETARIAT_ID || dept.code.equals(SECRETARIAT_CODE, ignoreCase = true)

    fun isExecutiveOfficeId(departmentId: String): Boolean =
        departmentId == SECRETARIAT_ID
}

@Keep
@IgnoreExtraProperties
data class StrategicPlanTask(
    @DocumentId val id: String = "",
    val workspaceId: String = WORKSPACE_ID,
    val divisionCode: String = "DIV1_MAIN",
    val taskCode: String = "",
    val departmentId: String = "dept_audit",
    val titleAmharic: String = "",
    val kpiMetric: String = "",
    val weightPoints: Double = 0.0,
    val targetCount: Double = 1.0,
    val q1Done: Double = 0.0,
    val q2Done: Double = 0.0,
    val q3Done: Double = 0.0,
    val q4Done: Double = 0.0,
    val status: String = "not_started",
    val notes: String = "",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val totalDone: Double get() = q1Done + q2Done + q3Done + q4Done
    val completionRatio: Double
        get() = if (targetCount <= 0.0) {
            if (status == "completed") 1.0 else 0.0
        } else {
            (totalDone / targetCount).coerceIn(0.0, 1.0)
        }
    val earnedPoints: Double get() = weightPoints * completionRatio
}

@Keep
@IgnoreExtraProperties
data class MonthlyActionPlan(
    @DocumentId val id: String = "",
    val workspaceId: String = WORKSPACE_ID,
    val departmentId: String = "",
    val departmentName: String = "",
    val monthAmharic: String = "መስከረም",
    val fiscalYear: String = "2019 ዓ.ም",
    val activityTitle: String = "",
    val expectedOutcome: String = "",
    val plannedBudget: Double = 0.0,
    val actualProgressPercent: Double = 0.0,
    val status: String = "submitted",
    val attachmentBase64: String = "",
    // Official WKU Gibi Gubae Monthly Action Plan Template (Sections ፩–፬)
    val departmentHeadName: String = "",
    val preparedDate: String = "",
    val monthlyObjective: String = "",
    val actionItemsTable: String = "",
    val requiredResourcesTable: String = "",
    val deptChallenges: String = "",
    val deptSolutionsNextSteps: String = "",
    val preparedBySignature: String = "",
    val auditAlignmentScore: String = "",
    val auditFindingsComments: String = "",
    val auditNextMonthDirection: String = "",
    val reviewedByNameDate: String = "",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BudgetRequest(
    @DocumentId val id: String = "",
    val workspaceId: String = WORKSPACE_ID,
    val departmentId: String = "",
    val departmentName: String = "",
    val lineItem: String = "",
    val requestedAmount: Double = 0.0,
    val purpose: String = "",
    val minutesRef: String = "",
    val docPhotoBase64: String = "",
    val status: String = "pending",
    val auditorCompliant: Boolean = false,
    val auditorNotes: String = "",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class InspectionReport(
    @DocumentId val id: String = "",
    val workspaceId: String = WORKSPACE_ID,
    val documentRefNo: String = "EOTC/INT-AUDIT/File/2018",
    val meetingTitle: String = "",
    val meetingDate: String = "",
    val auditTime: String = "",
    val venue: String = "",
    val auditedDepartment: String = "",
    val auditScopeType: String = "regular",
    val invitedCount: Long = 0L,
    val presentCount: Long = 0L,
    val quorumMet: Boolean = true,
    val approvedAgendas: String = "",
    val findingExecution: String = "",
    val findingParticipation: String = "",
    val findingMinutes: String = "",
    val findingFinancial: String = "",
    val rootCauses: String = "",
    val riskRating: String = "low",
    val overallAuditRating: String = "satisfactory",
    val correctiveActions: String = "",
    val auditorNamePlaceholder: String = "[Editable Auditor Name]",
    val auditorTitle: String = "",
    val auditorSignDate: String = "",
    val chairpersonNamePlaceholder: String = "[Editable Department Head Name]",
    val approverTitle: String = "",
    val approverSignDate: String = "",
    val status: String = "submitted",
    val overrideHistory: String = "",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BylawArticle(
    @DocumentId val id: String = "",
    val workspaceId: String = WORKSPACE_ID,
    val articleNumber: Long = 1L,
    val amharicTitle: String = "",
    val englishTitle: String = "",
    val summaryAmharic: String = "",
    val departmentScope: String = "ALL",
    val keyRules: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FinanceLedgerEntry(
    @DocumentId val id: String = "",
    val workspaceId: String = WORKSPACE_ID,
    val entryType: String = "expense",
    val category: String = "",
    val departmentId: String = "",
    val departmentName: String = "",
    val description: String = "",
    val amount: Double = 0.0,
    val entryDate: String = "",
    val minutesRef: String = "",
    val unplannedFlag: Boolean = false,
    val settledFlag: Boolean = false,
    val receiptPhotoBase64: String = "",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FixedAsset(
    @DocumentId val id: String = "",
    val workspaceId: String = WORKSPACE_ID,
    val assetCode: String = "",
    val assetName: String = "",
    val category: String = "",
    val quantity: Long = 1L,
    val condition: String = "good",
    val assignedDepartment: String = "",
    val handoverSigned: Boolean = false,
    val trimesterCountDate: String = "",
    val yearEndCenterHandover: Boolean = false,
    val notes: String = "",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BreadDailyReport(
    @DocumentId val id: String = "",
    val workspaceId: String = WORKSPACE_ID,
    val reportDate: String = "",
    val weekNumber: Long = 1L,
    val monthLabel: String = "የካቲት",
    val totalIssued: Long = 0L,
    val givenToNeedy: Long = 0L,
    val soldCount: Long = 0L,
    val tierBreakdown: String = "",
    val totalRevenueBirr: Double = 0.0,
    val bankDepositedBirr: Double = 0.0,
    val depositSlipBase64: String = "",
    val auditorOnDuty: String = "",
    val handoverConfirmed: Boolean = false,
    val handoverReceiver: String = "",
    val notes: String = "",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BreadMerchantLog(
    @DocumentId val id: String = "",
    val workspaceId: String = WORKSPACE_ID,
    val dailyReportId: String = "",
    val reportDate: String = "",
    val merchantName: String = "",
    val grade: String = "ደረጃ 1",
    val breadCount: Long = 0L,
    val breadBirr: Double = 0.0,
    val unpaidCreditToday: Double = 0.0,
    val yesterdayCreditCollected: Double = 0.0,
    val settled: Boolean = false,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BreadMerchantSheet(
    @DocumentId val id: String = "",
    val workspaceId: String = WORKSPACE_ID,
    val sheetTitle: String = "",
    val dateOne: String = "",
    val dateTwo: String = "",
    val d1SoldBread: String = "",
    val d2SoldBread: String = "",
    val d1SoldBirr: String = "",
    val d2SoldBirr: String = "",
    val d1RemainingBirr: String = "",
    val d2RemainingBirr: String = "",
    val d1NetIncomeBirr: String = "",
    val d2NetIncomeBirr: String = "",
    val notes: String = "",
    val savedByName: String = "",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TeamRosterMember(
    @DocumentId val id: String = "",
    val workspaceId: String = WORKSPACE_ID,
    val section: String = "leadership",
    val roleTitle: String = "",
    val memberNamePlaceholder: String = "[Editable Member Name]",
    val phone: String = "",
    val batchDepartment: String = "",
    val assignedDuties: String = "",
    val shiftDay: String = "",
    val sortOrder: Long = 0L,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BroadcastNotice(
    @DocumentId val id: String = "",
    val workspaceId: String = WORKSPACE_ID,
    val title: String = "",
    val message: String = "",
    val targetTeam: String = "all",
    val attachmentLabel: String = "",
    val priority: String = "normal",
    val createdBy: String = "",
    val authorName: String = "",
    val readByUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DynamicForm(
    @DocumentId val id: String = "",
    val workspaceId: String = WORKSPACE_ID,
    val title: String = "",
    val description: String = "",
    val targetModule: String = "inspection",
    val fields: List<String> = emptyList(), // Encoded as "Field Label|fieldType" (text/number/currency/dropdown/checkbox/date/photo)
    val active: Boolean = true,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DynamicFormSubmission(
    @DocumentId val id: String = "",
    val workspaceId: String = WORKSPACE_ID,
    val formId: String = "",
    val formTitle: String = "",
    val answers: String = "",
    val submittedBy: String = "",
    val submitterName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

object AdminCandidateRoles {
    const val ADMIN = "admin"
    const val DEPUTY_ADMIN = "deputy_admin"
    const val OWNER = "owner"
    val ALL = listOf(ADMIN, DEPUTY_ADMIN, OWNER)
}

object AdminCandidateStatuses {
    const val SHORTLISTED = "shortlisted"
    const val NOMINATED = "nominated"
    const val APPROVED = "approved"
    const val DECLINED = "declined"
    val ALL = listOf(SHORTLISTED, NOMINATED, APPROVED, DECLINED)
}

@Keep
@IgnoreExtraProperties
data class AdminCandidate(
    @DocumentId val id: String = "",
    val workspaceId: String = WORKSPACE_ID,
    val fullName: String = "",
    val email: String = "",
    val phone: String = "",
    val department: String = "",
    val proposedRole: String = AdminCandidateRoles.ADMIN,
    val status: String = AdminCandidateStatuses.SHORTLISTED,
    val notes: String = "",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

object SpiritualTeachingCategories {
    val ALL = listOf(
        "ትምህርተ ሃይማኖት",
        "መጽሐፍ ቅዱስ",
        "ሥርዓተ ቤተ ክርስቲያን",
        "የቅዱሳን ታሪክ",
        "መዝሙርና ቅዳሴ"
    )
}

@Keep
@IgnoreExtraProperties
data class SpiritualTeaching(
    @DocumentId val id: String = "",
    val workspaceId: String = WORKSPACE_ID,
    val title: String = "",
    val category: String = "ትምህርተ ሃይማኖት",
    val bodyText: String = "",
    val photoBase64: String = "",
    val audioUrl: String = "",
    val audioBase64: String = "",
    val audioLocalPath: String = "",
    val audioFileName: String = "",
    val audioFileSizeBytes: Long = 0L,
    val linkUrl: String = "",
    val linkLabel: String = "",
    val authorName: String = "",
    val authorRole: String = UserRoles.OWNER,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DevelopmentAsset(
    @DocumentId val id: String = "",
    val workspaceId: String = WORKSPACE_ID,
    val departmentId: String = "",
    val departmentName: String = "",
    val trackingMonth: String = "መስከረም",
    val itemCode: String = "",
    val itemName: String = "",
    val category: String = "",
    val factoryNumber: String = "",
    val registrationNumber: String = "",
    val unit: String = "ቁጥር",
    val openingQty: Long = 0L,
    val addedQty: Long = 0L,
    val damagedOrDisposedQty: Long = 0L,
    val currentBalanceQty: Long = 0L,
    val unitValueBirr: Double = 0.0,
    val totalValueBirr: Double = 0.0,
    val custodian: String = "",
    val receiverName: String = "",
    val giverName: String = "",
    val giverDepartment: String = "",
    val jobPosition: String = "",
    val storeOffice: String = "",
    val receiverSignature: String = "",
    val giverSignature: String = "",
    val observerOne: String = "",
    val observerTwo: String = "",
    val condition: String = "good",
    val countDate: String = "",
    val handoverSigned: Boolean = false,
    val monthlyCheckStatus: String = "pending",
    val monthlyCheckNotes: String = "",
    val monthlyCheckedDate: String = "",
    val notes: String = "",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

object ChatChannels {
    const val SIRA_ASFETSAMI = "sira_asfetsami"
    const val MAEKEL_GROUP = "maekel_group"
}

@Keep
@IgnoreExtraProperties
data class GroupChatMessage(
    @DocumentId val id: String = "",
    val workspaceId: String = WORKSPACE_ID,
    val channel: String = ChatChannels.SIRA_ASFETSAMI,
    val messageType: String = "text",
    val text: String = "",
    val attachmentName: String = "",
    val attachmentMimeType: String = "",
    val attachmentBase64: String = "",
    val attachmentLocalPath: String = "",
    val attachmentUrl: String = "",
    val attachmentSizeBytes: Long = 0L,
    val senderUid: String = "",
    val senderName: String = "",
    val senderRole: String = UserRoles.OWNER,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DepartmentAnnualDocument(
    @DocumentId val id: String = "",
    val workspaceId: String = WORKSPACE_ID,
    val departmentId: String = "",
    val departmentName: String = "",
    val fiscalYear: String = "2019 ዓ.ም",
    val documentTitle: String = "",
    val fileName: String = "",
    val extractedPlan: String = "",
    val extractedBudget: String = "",
    val workDescription: String = "",
    val scheduledTasksJson: String = "[]",
    val allocatedBudgetBirr: Double = 0.0,
    val uploadedByName: String = "",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MonthlyAuditSummaryReport(
    @DocumentId val id: String = "",
    val workspaceId: String = WORKSPACE_ID,
    val documentRefNo: String = "EOTC/INT-AUDIT/SUM-MONTHLY/2019",
    val auditMonth: String = "መስከረም",
    val fiscalYear: String = "2019 ዓ.ም",
    val completionDate: String = "",
    val auditedDepartmentsCount: Long = 10L,
    val executiveSummary: String = "",
    val coverageNotes: String = "10 ክፍሎች ሙሉ በሙሉ ታይተዋል",
    val deptStatusTable: String = "",
    val quorumParticipationSummary: String = "",
    val memberQuestionsTable: String = "",
    val legalitySummary: String = "",
    val financeAssetSummary: String = "",
    val followUpPlanSummary: String = "",
    val agendasTable: String = "",
    val rootCauseSummary: String = "",
    val highRiskCount: Long = 0L,
    val mediumRiskCount: Long = 0L,
    val lowRiskCount: Long = 0L,
    val overallCenterRating: String = "satisfactory",
    val correctiveActionsTable: String = "",
    val leadAuditorName: String = "",
    val leadAuditorTitle: String = "ዋና ኦዲተር / ተቆጣጣሪ",
    val leadAuditorDate: String = "",
    val auditHeadName: String = "",
    val auditHeadTitle: String = "የኦዲት አገልግሎት ኃላፊ",
    val auditHeadDate: String = "",
    val centerDirectorName: String = "",
    val centerDirectorTitle: String = "የማዕከሉ ዋና አመራር",
    val centerDirectorDate: String = "",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CourseInspectionReport(
    @DocumentId val id: String = "",
    val workspaceId: String = WORKSPACE_ID,
    val documentRefNo: String = "DEPT/AUDIT/COURSE/0001/2019",
    val reportDate: String = "",
    val sessionTimeRange: String = "",
    val maleStudentCount: Long = 0L,
    val femaleStudentCount: Long = 0L,
    val courseTitle: String = "",
    val teacherName: String = "",
    val batchName: String = "",
    val auditObjective: String = "",
    val auditScope: String = "",
    val findingScheduleCompliance: String = "",
    val findingDogmaAlignment: String = "",
    val findingTeacherPreparedness: String = "",
    val findingMaterialsQuality: String = "",
    val findingBylawCompliance: String = "",
    val rootCauseOne: String = "",
    val rootCauseTwo: String = "",
    val riskRating: String = "low",
    val feedbackStrengths: String = "",
    val feedbackGaps: String = "",
    val feedbackRecommendations: String = "",
    val auditorName: String = "",
    val auditorDate: String = "",
    val approverName: String = "",
    val approverDate: String = "",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

private const val LEGACY_COURSE_AUDIT_SCOPE =
    "የትምህርት ክፍለ ጊዜያት፣ የመምህራን ዝግጅት፣ የተማሪዎች መገኘትና የትምህርት መሳሪያዎች አቅርቦት።"

fun CourseInspectionReport.resolvedCourseLocation(): String =
    auditScope.trim().takeIf { it.isNotEmpty() && it != LEGACY_COURSE_AUDIT_SCOPE }.orEmpty()

@Keep
@IgnoreExtraProperties
data class FiscalYearArchive(
    @DocumentId val id: String = "",
    val workspaceId: String = WORKSPACE_ID,
    val archiveTitle: String = "",
    val fiscalYear: String = "2019 ዓ.ም",
    val nextFiscalYear: String = "2020 ዓ.ም",
    val archivedDateLabel: String = "",
    val archivedByName: String = "",
    val notes: String = "",
    val totalRecordsCount: Long = 0L,
    val totalIncomeBirr: Double = 0.0,
    val totalExpenseBirr: Double = 0.0,
    val gaApprovedBudgetBirr: Double = 0.0,
    val breadRevenueBirr: Double = 0.0,
    val categoryCountsJson: String = "{}",
    val organizedDataJson: String = "{}",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class FreshStartResetOptions(
    val archiveTitle: String,
    val nextFiscalYear: String,
    val notes: String = "",
    val resetAssets: Boolean = false,
    val resetTeamRoster: Boolean = false,
    val resetBroadcastsAndTeachings: Boolean = false,
    val resetCustomForms: Boolean = false
)

@Keep
@IgnoreExtraProperties
data class TrainingReport(
    @DocumentId val id: String = "",
    val workspaceId: String = WORKSPACE_ID,
    val documentRefNo: String = "DEPT/AUDIT/TRAIN/0001/2019",
    val trainingTitle: String = "",
    val trainingDate: String = "",
    val trainingDuration: String = "",
    val venue: String = "",
    val organizerDepartment: String = "",
    val trainerName: String = "",
    val targetAudience: String = "",
    val maleParticipants: Long = 0L,
    val femaleParticipants: Long = 0L,
    val trainingObjectives: String = "",
    val topicsCovered: String = "",
    val auditEvaluation: String = "",
    val strengths: String = "",
    val gapsAndChallenges: String = "",
    val recommendations: String = "",
    val overallRating: String = "good", // "excellent", "good", "needs_improvement"
    val attachmentBase64: String = "",
    val auditorName: String = "",
    val approverName: String = "",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

object NotificationCategories {
    const val DIRECT_MESSAGE = "direct_message"
    const val SOCIAL_INTERACTION = "social_interaction"
    const val SYSTEM_SECURITY = "system_security"
    const val DIGEST_SILENT = "digest_silent"
}

@Keep
@IgnoreExtraProperties
data class AppNotificationItem(
    @DocumentId val id: String = "",
    val workspaceId: String = WORKSPACE_ID,
    val recipientUid: String = "",
    val category: String = NotificationCategories.SOCIAL_INTERACTION,
    val title: String = "",
    val body: String = "",
    val senderName: String = "",
    val senderUid: String = "",
    val threadKey: String = "",
    val deepLinkRoute: String = "dashboard",
    val deepLinkChannel: String = "",
    val deepLinkTargetId: String = "",
    val imageBase64: String = "",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserDeviceToken(
    @DocumentId val id: String = "",
    val workspaceId: String = WORKSPACE_ID,
    val uid: String = "",
    val token: String = "",
    val platform: String = "android",
    val appVersion: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class NotificationPreferences(
    val pushDirectMessages: Boolean = true,
    val inAppDirectMessages: Boolean = true,
    val pushSocial: Boolean = true,
    val inAppSocial: Boolean = true,
    val pushSecurity: Boolean = true,
    val inAppSecurity: Boolean = true,
    val pushDigests: Boolean = true,
    val inAppDigests: Boolean = true,
    val hideLockScreenPreview: Boolean = false,
    val customSoundUri: String = "",
    val quietHoursEnabled: Boolean = false,
    val quietStartHour: Int = 22,
    val quietStartMinute: Int = 0,
    val quietEndHour: Int = 7,
    val quietEndMinute: Int = 0,
    val mutedThreads: Set<String> = emptySet()
)




