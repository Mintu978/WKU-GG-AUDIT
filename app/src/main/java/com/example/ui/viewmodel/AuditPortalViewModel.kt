package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.*
import com.example.data.offline.OfflineFormSyncManager
import com.example.data.offline.QueuedFirestoreWrite
import com.example.data.repository.AuditRepository
import com.example.data.repository.FinanceBreadRepository
import com.example.data.repository.NotificationRepository
import com.example.notifications.NotificationPreferencesStore
import com.example.notifications.PortalNotificationEngine
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import com.example.utils.OrganizedArchiveBundle
import com.example.utils.OrganizedArchiveUtils
import org.json.JSONObject

sealed interface ProfileGateState {
    data object Loading : ProfileGateState
    data object NeedsRegistration : ProfileGateState
    data class Visitor(val profile: UserProfile) : ProfileGateState
    data class PendingApproval(val profile: UserProfile) : ProfileGateState
    data class Rejected(val profile: UserProfile) : ProfileGateState
    data class Approved(val profile: UserProfile) : ProfileGateState
    data class Error(val message: String) : ProfileGateState
}

data class ExecutiveMetrics(
    val totalPlanPointsEarned: Double = 0.0,
    val totalPlanPointsTarget: Double = 100.0,
    val planExecutionPercent: Double = 0.0,
    val gaApprovedBudget: Double = 0.0,
    val totalAllocatedBudget: Double = 0.0,
    val totalSpentBudget: Double = 0.0,
    val remainingBudget: Double = 0.0,
    val totalIncome: Double = 0.0,
    val totalExpense: Double = 0.0,
    val netFinanceBalance: Double = 0.0,
    val unplannedExpenseCount: Int = 0,
    val breadTotalIssued: Long = 0L,
    val breadTotalSold: Long = 0L,
    val breadNetRevenue: Double = 0.0,
    val breadBankDeposited: Double = 0.0,
    val breadUnpaidCreditDube: Double = 0.0,
    val pendingUserApprovals: Int = 0,
    val pendingBudgetRequests: Int = 0,
    val highRiskFindingsCount: Int = 0,
    val openAccessRequestsCount: Int = 0
)

@OptIn(ExperimentalCoroutinesApi::class)
class AuditPortalViewModel(
    private val auditRepo: AuditRepository,
    private val financeBreadRepo: FinanceBreadRepository,
    private val currentUserId: String,
    initialCachedProfile: UserProfile? = null,
    private val notificationRepo: NotificationRepository? = null,
    private val appContext: android.content.Context? = null,
    initialCachedSettings: SystemSettings? = null
) : ViewModel() {

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 10)
    val snackbarMessage: SharedFlow<String> = _snackbarMessage.asSharedFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _departmentsLoaded = MutableStateFlow(false)
    private val _settingsLoaded = MutableStateFlow(false)
    val settingsLoaded: StateFlow<Boolean> = _settingsLoaded.asStateFlow()
    val isInitialSyncing: StateFlow<Boolean> = _departmentsLoaded
        .map { loaded -> !loaded }
        .stateIn(viewModelScope, SharingStarted.Lazily, true)

    val isOnline: StateFlow<Boolean> = OfflineFormSyncManager.isOnline
    val pendingOfflineWrites: StateFlow<List<QueuedFirestoreWrite>> = OfflineFormSyncManager.pendingWrites
    val pendingOfflineCount: StateFlow<Int> = OfflineFormSyncManager.pendingCount
    val isSyncingOfflineQueue: StateFlow<Boolean> = OfflineFormSyncManager.isSyncing

    fun triggerOfflineSyncNow() {
        OfflineFormSyncManager.triggerAutoSync(manualTrigger = true)
    }

    fun removePendingOfflineWrite(id: String) {
        OfflineFormSyncManager.removePendingWrite(id)
    }

    fun clearAllPendingOfflineWrites() {
        OfflineFormSyncManager.clearAllPendingWrites()
    }

    private val _unlockedPasswordHash = MutableStateFlow<String?>(null)
    val unlockedPasswordHash: StateFlow<String?> = _unlockedPasswordHash.asStateFlow()

    fun verifyAndUnlockPortalPassword(
        enteredPassword: String,
        expectedHash: String,
        onResult: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            val ok = kotlinx.coroutines.withContext(Dispatchers.Default) {
                com.example.utils.PasswordSecurityUtils.verifyPassword(enteredPassword, expectedHash)
            }
            if (ok) {
                _unlockedPasswordHash.value = expectedHash
            }
            onResult(ok)
        }
    }

    fun lockPortalSession() {
        _unlockedPasswordHash.value = null
    }

    val notificationPreferences: StateFlow<NotificationPreferences> =
        NotificationPreferencesStore.preferences

    val myNotifications: StateFlow<List<AppNotificationItem>> =
        (notificationRepo?.observeMyNotifications(currentUserId) ?: flowOf(emptyList()))
            .safeStateIn(emptyList(), "user_notifications")

    val unreadNotificationCount: StateFlow<Int> = combine(myNotifications, notificationPreferences) { list, prefs ->
        val role = (profileGate.value as? ProfileGateState.Approved)?.profile?.role
            ?: initialCachedProfile?.role
            ?: UserRoles.VISITOR
        val effective = NotificationPreferencesStore.effectiveForRole(prefs, role)
        list.count { !it.read && NotificationPreferencesStore.isInAppEnabledForCategory(effective, it.category) }
    }.flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Lazily, 0)

    fun registerFcmTokenAndSyncQueue() {
        val repo = notificationRepo ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repo.registerDeviceFcmToken(currentUserId)
            repo.flushOfflineNotificationQueue(currentUserId)
        }
    }

    suspend fun unregisterFcmTokenBeforeSignOut() {
        notificationRepo?.unregisterDeviceFcmToken(currentUserId)
    }

    fun markNotificationRead(item: AppNotificationItem, context: android.content.Context) {
        if (item.id.isBlank()) return
        PortalNotificationEngine.cancelForReadNotification(context, item)
        viewModelScope.launch(Dispatchers.IO) {
            notificationRepo?.markNotificationRead(item.id)
        }
    }

    fun markAllNotificationsRead() {
        val current = myNotifications.value
        viewModelScope.launch(Dispatchers.IO) {
            notificationRepo?.markAllNotificationsRead(currentUserId, current)
        }
    }

    fun deleteNotification(notificationId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            notificationRepo?.deleteNotification(notificationId)
        }
    }

    fun updateNotificationPreferences(context: android.content.Context, updated: NotificationPreferences) {
        NotificationPreferencesStore.save(context, updated)
        PortalNotificationEngine.ensureChannels(context)
        _snackbarMessage.tryEmit("የማሳወቂያ ቅንብሮች ተቀምጠዋል")
    }

    fun unmuteNotificationThread(context: android.content.Context, threadKey: String) {
        NotificationPreferencesStore.unmuteThread(context, threadKey)
        _snackbarMessage.tryEmit("የውይይት ድምፅ ተከፍቷል")
    }

    private var seededTriggered = false

    private data class ApprovedSessionKey(
        val uid: String,
        val role: String,
        val canAccessExecChat: Boolean = false
    )
    private data class AccessRequestScopeKey(val active: Boolean, val isAdmin: Boolean)

    private fun <T> Flow<T>.safeStateIn(
        initial: T,
        label: String,
        started: SharingStarted = SharingStarted.Lazily
    ): StateFlow<T> =
        this.catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            val root = fsErr ?: error
            Log.w(TAG, "Stream error [$label]: ${root.message}", root)
            emit(initial)
        }.stateIn(
            scope = viewModelScope,
            started = started,
            initialValue = initial
        )

    private fun <T> Flow<T>.safeScopedStateIn(initial: T, label: String): StateFlow<T> =
        safeStateIn(initial, label, SharingStarted.WhileSubscribed(5_000L))

    private fun isStaffRole(role: String): Boolean =
        role in listOf(
            UserRoles.OWNER,
            UserRoles.ADMIN,
            UserRoles.AUDITOR,
            UserRoles.SIRA_ASFETSAMI,
            UserRoles.MAEKEL
        )

    private fun toProfileGateState(profile: UserProfile?): ProfileGateState = when {
        profile == null -> ProfileGateState.NeedsRegistration
        profile.status == UserStatuses.REJECTED -> ProfileGateState.Rejected(profile)
        profile.status == UserStatuses.APPROVED -> ProfileGateState.Approved(profile)
        else -> ProfileGateState.PendingApproval(profile)
    }

    private val initialProfileGate: ProfileGateState =
        if (initialCachedProfile != null) toProfileGateState(initialCachedProfile) else ProfileGateState.Loading

    // 1. User Profile Gate
    val profileGate: StateFlow<ProfileGateState> = auditRepo.observeMyProfile(currentUserId)
        .map { profile -> toProfileGateState(profile) }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            emit(ProfileGateState.Error((fsErr ?: error).localizedMessage ?: "መገለጫዎን መጫን አልተቻለም።"))
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, initialProfileGate)

    // Keyed strictly on (uid, role, canAccessExecChat) so confirming cachedProfile with Firestore timestamps
    // or editing unrelated profile details NEVER cancels and restarts the Firestore listeners.
    private val approvedSessionFlow: Flow<ApprovedSessionKey?> = profileGate
        .map { gate ->
            (gate as? ProfileGateState.Approved)?.profile?.let {
                ApprovedSessionKey(
                    uid = it.uid,
                    role = it.role,
                    canAccessExecChat = UserRoles.canAccessExecutiveChat(it)
                )
            }
        }
        .distinctUntilChanged()

    private val staffSessionFlow: Flow<ApprovedSessionKey?> = approvedSessionFlow
        .map { session -> session?.takeIf { isStaffRole(it.role) } }
        .distinctUntilChanged()

    private val initialSettingsValue: SystemSettings = initialCachedSettings ?: SystemSettings()

    val settings: StateFlow<SystemSettings> = auditRepo.observeSystemSettingsWithMeta()
        .map { (remote, exists) ->
            _settingsLoaded.value = true
            appContext?.let {
                com.example.data.offline.SystemSettingsCache.mergeWithRemote(it, remote, exists)
            } ?: remote
        }
        .flowOn(Dispatchers.IO)
        .safeStateIn(initialSettingsValue, "settings")

    // Visible to ALL approved roles including Visitor
    val departments: StateFlow<List<GibiGubaeDepartment>> = approvedSessionFlow
        .flatMapLatest { session ->
            if (session != null) {
                auditRepo.observeDepartments().onEach { _departmentsLoaded.value = true }
            } else {
                flowOf(emptyList())
            }
        }
        .safeStateIn(emptyList(), "departments")

    // Visible to ALL approved roles including Visitor (for 3.1/3.2 tasks overview)
    val strategicTasks: StateFlow<List<StrategicPlanTask>> = approvedSessionFlow
        .flatMapLatest { session -> if (session != null) auditRepo.observeStrategicTasks() else flowOf(emptyList()) }
        .safeStateIn(emptyList(), "strategic_tasks")

    // Visible to ALL approved roles including Visitor (for Dashboard plan-only priority)
    val departmentAnnualDocuments: StateFlow<List<DepartmentAnnualDocument>> = approvedSessionFlow
        .flatMapLatest { session ->
            if (session != null) auditRepo.observeDepartmentAnnualDocuments() else flowOf(emptyList())
        }
        .safeStateIn(emptyList(), "department_annual_documents")

    // Staff-only collections (NEVER subscribed by Visitor to preserve zero-trust isolation)
    val monthlyPlans: StateFlow<List<MonthlyActionPlan>> = staffSessionFlow
        .flatMapLatest { session -> if (session != null) auditRepo.observeMonthlyActionPlans() else flowOf(emptyList()) }
        .safeStateIn(emptyList(), "monthly_plans")

    val budgetRequests: StateFlow<List<BudgetRequest>> = staffSessionFlow
        .flatMapLatest { session -> if (session != null) auditRepo.observeBudgetRequests() else flowOf(emptyList()) }
        .safeStateIn(emptyList(), "budget_requests")

    val inspectionReports: StateFlow<List<InspectionReport>> = staffSessionFlow
        .flatMapLatest { session -> if (session != null) auditRepo.observeInspectionReports() else flowOf(emptyList()) }
        .safeStateIn(emptyList(), "inspection_reports")

    val bylawArticles: StateFlow<List<BylawArticle>> = staffSessionFlow
        .flatMapLatest { session -> if (session != null) auditRepo.observeBylawArticles() else flowOf(emptyList()) }
        .safeScopedStateIn(emptyList(), "bylaw_articles")

    val monthlyAuditSummaries: StateFlow<List<MonthlyAuditSummaryReport>> = staffSessionFlow
        .flatMapLatest { session -> if (session != null) auditRepo.observeMonthlyAuditSummaries() else flowOf(emptyList()) }
        .safeScopedStateIn(emptyList(), "monthly_audit_summaries")

    val courseInspectionReports: StateFlow<List<CourseInspectionReport>> = staffSessionFlow
        .flatMapLatest { session -> if (session != null) auditRepo.observeCourseInspectionReports() else flowOf(emptyList()) }
        .safeScopedStateIn(emptyList(), "course_inspection_reports")

    val trainingReports: StateFlow<List<TrainingReport>> = staffSessionFlow
        .flatMapLatest { session -> if (session != null) auditRepo.observeTrainingReports() else flowOf(emptyList()) }
        .safeScopedStateIn(emptyList(), "training_reports")

    val financeLedger: StateFlow<List<FinanceLedgerEntry>> = staffSessionFlow
        .flatMapLatest { session -> if (session != null) financeBreadRepo.observeFinanceLedger() else flowOf(emptyList()) }
        .safeStateIn(emptyList(), "finance_ledger")

    val fixedAssets: StateFlow<List<FixedAsset>> = staffSessionFlow
        .flatMapLatest { session -> if (session != null) financeBreadRepo.observeFixedAssets() else flowOf(emptyList()) }
        .safeScopedStateIn(emptyList(), "fixed_assets")

    val developmentAssets: StateFlow<List<DevelopmentAsset>> = staffSessionFlow
        .flatMapLatest { session -> if (session != null) financeBreadRepo.observeDevelopmentAssets() else flowOf(emptyList()) }
        .safeScopedStateIn(emptyList(), "development_assets")

    val breadDailyReports: StateFlow<List<BreadDailyReport>> = staffSessionFlow
        .flatMapLatest { session -> if (session != null) financeBreadRepo.observeBreadDailyReports() else flowOf(emptyList()) }
        .safeStateIn(emptyList(), "bread_daily")

    val breadMerchantLogs: StateFlow<List<BreadMerchantLog>> = staffSessionFlow
        .flatMapLatest { session -> if (session != null) financeBreadRepo.observeBreadMerchantLogs() else flowOf(emptyList()) }
        .safeStateIn(emptyList(), "bread_merchants")

    val breadMerchantSheets: StateFlow<List<BreadMerchantSheet>> = staffSessionFlow
        .flatMapLatest { session ->
            if (session != null) {
                financeBreadRepo.observeBreadMerchantSheets().map { list ->
                    list.sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                }.flowOn(Dispatchers.Default)
            } else {
                flowOf(emptyList())
            }
        }
        .distinctUntilChanged()
        .safeScopedStateIn(emptyList(), "bread_merchant_sheets")

    val teamRosters: StateFlow<List<TeamRosterMember>> = staffSessionFlow
        .flatMapLatest { session -> if (session != null) financeBreadRepo.observeTeamRosters() else flowOf(emptyList()) }
        .safeStateIn(emptyList(), "team_rosters")

    val broadcasts: StateFlow<List<BroadcastNotice>> = approvedSessionFlow
        .flatMapLatest { session ->
            when {
                session == null -> flowOf(emptyList())
                session.role == UserRoles.VISITOR -> financeBreadRepo.observeVisitorBroadcasts()
                else -> financeBreadRepo.observeBroadcasts()
            }
        }
        .safeStateIn(emptyList(), "broadcasts")

    val groupChatMessages: StateFlow<List<GroupChatMessage>> = approvedSessionFlow
        .flatMapLatest { session ->
            when {
                session == null -> flowOf(emptyList())
                session.role == UserRoles.OWNER -> financeBreadRepo.observeGroupChatMessages(null)
                session.canAccessExecChat && session.role in setOf(UserRoles.ADMIN, UserRoles.MAEKEL) ->
                    financeBreadRepo.observeGroupChatMessages(null)
                session.canAccessExecChat -> financeBreadRepo.observeGroupChatMessages(ChatChannels.SIRA_ASFETSAMI)
                session.role in setOf(UserRoles.ADMIN, UserRoles.MAEKEL) ->
                    financeBreadRepo.observeGroupChatMessages(ChatChannels.MAEKEL_GROUP)
                else -> flowOf(emptyList())
            }
        }
        .safeStateIn(emptyList(), "group_chat_messages")

    val spiritualTeachings: StateFlow<List<SpiritualTeaching>> = approvedSessionFlow
        .flatMapLatest { session ->
            if (session != null) {
                financeBreadRepo.observeSpiritualTeachings().map { list ->
                    list.sortedByDescending { it.createdAt?.seconds ?: 0L }
                }.flowOn(Dispatchers.Default)
            } else {
                flowOf(emptyList())
            }
        }
        .distinctUntilChanged()
        .safeStateIn(emptyList(), "spiritual_teachings")

    val dynamicForms: StateFlow<List<DynamicForm>> = staffSessionFlow
        .flatMapLatest { session -> if (session != null) financeBreadRepo.observeDynamicForms() else flowOf(emptyList()) }
        .safeScopedStateIn(emptyList(), "dynamic_forms")

    val dynamicFormSubmissions: StateFlow<List<DynamicFormSubmission>> = staffSessionFlow
        .flatMapLatest { session -> if (session != null) financeBreadRepo.observeDynamicFormSubmissions() else flowOf(emptyList()) }
        .safeScopedStateIn(emptyList(), "dynamic_submissions")

    val allUsers: StateFlow<List<UserProfile>> = staffSessionFlow
        .flatMapLatest { session ->
            if (session != null && session.role == UserRoles.OWNER) {
                auditRepo.observeAllUsers()
            } else {
                flowOf(emptyList())
            }
        }
        .safeStateIn(emptyList(), "all_users")

    val adminCandidates: StateFlow<List<AdminCandidate>> = staffSessionFlow
        .flatMapLatest { session ->
            if (session != null && session.role == UserRoles.OWNER) {
                financeBreadRepo.observeAdminCandidates()
            } else {
                flowOf(emptyList())
            }
        }
        .safeScopedStateIn(emptyList(), "admin_candidates")

    val fiscalYearArchives: StateFlow<List<FiscalYearArchive>> = staffSessionFlow
        .flatMapLatest { session ->
            if (session != null && session.role == UserRoles.OWNER) {
                auditRepo.observeFiscalYearArchives()
            } else {
                flowOf(emptyList())
            }
        }
        .safeScopedStateIn(emptyList(), "fiscal_year_archives")

    val accessRequests: StateFlow<List<AccessRequest>> = profileGate
        .map { gate ->
            when (gate) {
                is ProfileGateState.Approved -> AccessRequestScopeKey(
                    active = true,
                    isAdmin = gate.profile.role == UserRoles.OWNER || gate.profile.role == UserRoles.ADMIN
                )
                is ProfileGateState.Visitor, is ProfileGateState.PendingApproval, is ProfileGateState.Rejected ->
                    AccessRequestScopeKey(active = true, isAdmin = false)
                else -> AccessRequestScopeKey(active = false, isAdmin = false)
            }
        }
        .distinctUntilChanged()
        .flatMapLatest { scopeKey ->
            if (scopeKey.active) {
                auditRepo.observeAccessRequests(scopeKey.isAdmin, currentUserId)
            } else {
                flowOf(emptyList())
            }
        }
        .safeStateIn(emptyList(), "access_requests")

    // Live computed Executive KPIs (ZERO hardcoded numbers)
    val metrics: StateFlow<ExecutiveMetrics> = combine(
        combine(settings, departments, strategicTasks, budgetRequests) { s, d, t, b -> Quad(s, d, t, b) },
        combine(financeLedger, breadDailyReports, breadMerchantLogs, inspectionReports) { f, br, bm, ir -> Quad(f, br, bm, ir) },
        combine(allUsers, accessRequests) { u, ar -> u to ar }
    ) { (s, depts, tasks, reqs), (ledger, breadDays, merchants, inspections), (users, accReqs) ->
        val auditTasks = tasks.filter { it.divisionCode != "DEPT_GOAL" }
        val earned = auditTasks.sumOf { it.earnedPoints }
        val totalWeight = auditTasks.sumOf { it.weightPoints }.takeIf { it > 0.0 } ?: s.totalPlanPointsTarget.coerceAtLeast(1.0)
        val execPct = ((earned / totalWeight) * 100.0).coerceIn(0.0, 100.0)

        val totalAlloc = depts.sumOf { it.allocatedBudget }
        val totalSpent = depts.sumOf { it.spentBudget }
        val income = ledger.filter { it.entryType == "income" }.sumOf { it.amount }
        val expense = ledger.filter { it.entryType == "expense" }.sumOf { it.amount }

        ExecutiveMetrics(
            totalPlanPointsEarned = earned,
            totalPlanPointsTarget = totalWeight,
            planExecutionPercent = execPct,
            gaApprovedBudget = s.gaApprovedBudget,
            totalAllocatedBudget = totalAlloc,
            totalSpentBudget = totalSpent,
            remainingBudget = (s.gaApprovedBudget - totalSpent).coerceAtLeast(0.0),
            totalIncome = income,
            totalExpense = expense,
            netFinanceBalance = income - expense,
            unplannedExpenseCount = ledger.count { it.entryType == "expense" && it.unplannedFlag },
            breadTotalIssued = breadDays.sumOf { it.totalIssued },
            breadTotalSold = breadDays.sumOf { it.soldCount },
            breadNetRevenue = breadDays.sumOf { it.totalRevenueBirr },
            breadBankDeposited = breadDays.sumOf { it.bankDepositedBirr },
            breadUnpaidCreditDube = merchants.filter { !it.settled }.sumOf { it.unpaidCreditToday },
            pendingUserApprovals = users.count { it.status == UserStatuses.PENDING },
            pendingBudgetRequests = reqs.count { it.status == "pending" },
            highRiskFindingsCount = inspections.count { it.riskRating == "high" && it.status != "resolved" },
            openAccessRequestsCount = accReqs.count { it.status == "open" }
        )
    }.conflate()
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), ExecutiveMetrics())

    init {
        // Relay background / connectivity-triggered offline queue upload confirmations to Snackbar
        viewModelScope.launch {
            OfflineFormSyncManager.syncEvents.collect { msg ->
                _snackbarMessage.tryEmit(msg)
            }
        }

        // Seed official templates ONLY after Firestore actually delivers a snapshot confirming
        // either departments are empty or Secretariat office is not yet created.
        viewModelScope.launch {
            combine(approvedSessionFlow, _departmentsLoaded, departments) { session, loaded, depts ->
                Triple(session, loaded, depts)
            }.collect { (session, loaded, depts) ->
                val missingSecretariat = depts.isNotEmpty() &&
                    depts.none { ExecutiveOfficeIds.isExecutiveOffice(it) }
                if (loaded &&
                    session != null &&
                    (session.role == UserRoles.OWNER || session.role == UserRoles.ADMIN) &&
                    (depts.isEmpty() || missingSecretariat) &&
                    !seededTriggered
                ) {
                    delay(250L)
                    val stillNeedsSeed = departments.value.isEmpty() ||
                        departments.value.none { ExecutiveOfficeIds.isExecutiveOffice(it) }
                    if (stillNeedsSeed && !seededTriggered) {
                        seededTriggered = true
                        auditRepo.initializeOfficialWorkspaceData(session.role == UserRoles.OWNER)
                    }
                }
            }
        }
        // Persist Owner UID to system_settings/global only after real settings have loaded
        viewModelScope.launch(Dispatchers.IO) {
            combine(profileGate, _settingsLoaded, settings) { gate, loaded, currentSettings ->
                Triple(gate, loaded, currentSettings)
            }.collect { (gate, loaded, currentSettings) ->
                val approved = (gate as? ProfileGateState.Approved)?.profile
                if (loaded &&
                    approved != null &&
                    approved.role == UserRoles.OWNER &&
                    currentSettings.ownerUid.isBlank()
                ) {
                    auditRepo.ensureOwnerUidInSettings(approved.uid, approved.email)
                }
            }
        }
    }

    private fun currentSubmitterName(): String {
        val profile = when (val gate = profileGate.value) {
            is ProfileGateState.Approved -> gate.profile
            is ProfileGateState.Visitor -> gate.profile
            is ProfileGateState.PendingApproval -> gate.profile
            is ProfileGateState.Rejected -> gate.profile
            else -> null
        }
        return profile?.displayName?.trim()?.ifBlank { profile.email.trim() }
            ?.ifBlank { "የግቢ ጉባኤ አባል" } ?: "የግቢ ጉባኤ አባል"
    }

    private fun notifyOwnerOfFormSubmission(
        formType: String,
        detail: String,
        deepLinkRoute: String,
        submitterOverride: String? = null
    ) {
        val repo = notificationRepo ?: return
        val currentProfile = (profileGate.value as? ProfileGateState.Approved)?.profile
        val resolvedOwnerUid = settings.value.ownerUid.ifBlank {
            allUsers.value.firstOrNull { it.role == UserRoles.OWNER }?.uid.orEmpty()
        }.ifBlank {
            if (currentProfile?.role == UserRoles.OWNER) currentUserId else ""
        }
        if (resolvedOwnerUid.isBlank()) return
        val sender = submitterOverride?.trim()?.ifBlank { currentSubmitterName() } ?: currentSubmitterName()
        val cleanDetail = detail.trim().ifBlank { formType }
        viewModelScope.launch(Dispatchers.IO) {
            repo.createNotification(
                recipientUid = resolvedOwnerUid,
                category = NotificationCategories.SOCIAL_INTERACTION,
                title = "አዲስ ቅጽ ገብቷል: $formType",
                body = "$sender — $cleanDetail",
                senderName = sender,
                senderUid = currentUserId,
                threadKey = "form_submissions",
                deepLinkRoute = deepLinkRoute
            )
        }
    }

    private fun runMutation(
        successMessage: String,
        onSuccessNotifyOwner: (() -> Unit)? = null,
        block: suspend () -> Result<Any?>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = block()
            _isBusy.value = false
            result.fold(
                onSuccess = {
                    OfflineFormSyncManager.consumeLastWriteWasCached()
                    _snackbarMessage.tryEmit(successMessage)
                    onSuccessNotifyOwner?.invoke()
                },
                onFailure = { err -> _snackbarMessage.tryEmit(err.localizedMessage ?: "ተግባሩ አልተሳካም") }
            )
        }
    }

    fun registerProfile(
        displayName: String,
        phone: String,
        idNumber: String,
        department: String,
        batch: String,
        yenesehaAbat: String = "",
        serviceDepartment: String = "",
        responsibility: String = "",
        sex: String = "",
        portalPassword: String = "",
        onRegistered: () -> Unit = {},
        onFailed: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = auditRepo.registerUserProfile(
                displayName = displayName,
                phone = phone,
                idNumber = idNumber,
                department = department,
                batch = batch,
                yenesehaAbat = yenesehaAbat,
                serviceDepartment = serviceDepartment,
                responsibility = responsibility,
                sex = sex,
                portalPassword = portalPassword
            )
            _isBusy.value = false
            result.fold(
                onSuccess = {
                    _snackbarMessage.tryEmit("መረጃዎ በዳታቤዝ ተቀምጧል")
                    notifyOwnerOfFormSubmission(
                        formType = "አዲስ ተጠቃሚ ምዝገባ",
                        detail = "${displayName.trim()} (${department.trim().ifBlank { idNumber.trim() }})",
                        deepLinkRoute = "admin",
                        submitterOverride = displayName
                    )
                    onRegistered()
                },
                onFailure = { err ->
                    val message = err.localizedMessage ?: "ምዝገባው አልተሳካም"
                    _snackbarMessage.tryEmit(message)
                    onFailed(message)
                }
            )
        }
    }

    fun deleteUserProfile(targetUid: String) {
        runMutation("ተጠቃሚው ከስርዓቱ ተወግዷል") {
            auditRepo.deleteUserProfile(targetUid)
        }
    }

    fun updateMyPersonalProfile(
        displayName: String,
        phone: String,
        sex: String,
        idNumber: String,
        yenesehaAbat: String = "",
        department: String = "",
        batch: String = "",
        serviceDepartment: String = "",
        responsibility: String = ""
    ) {
        runMutation("የግል መረጃዎ ተዘምኗል") {
            auditRepo.updateMyPersonalProfile(
                displayName = displayName,
                phone = phone,
                sex = sex,
                idNumber = idNumber,
                yenesehaAbat = yenesehaAbat,
                department = department,
                batch = batch,
                serviceDepartment = serviceDepartment,
                responsibility = responsibility
            )
        }
    }

    fun ownerUpdateUserProfile(
        targetUid: String,
        displayName: String,
        phone: String,
        sex: String,
        idNumber: String,
        yenesehaAbat: String,
        department: String = "",
        batch: String = "",
        serviceDepartment: String = "",
        responsibility: String = ""
    ) {
        runMutation("የተጠቃሚ መረጃ ተዘምኗል") {
            auditRepo.ownerUpdateUserProfile(
                targetUid = targetUid,
                displayName = displayName,
                phone = phone,
                sex = sex,
                idNumber = idNumber,
                yenesehaAbat = yenesehaAbat,
                department = department,
                batch = batch,
                serviceDepartment = serviceDepartment,
                responsibility = responsibility
            )
        }
    }

    fun setMyPortalPassword(
        newPassword: String,
        onSaved: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = auditRepo.setMyPortalPassword(newPassword)
            _isBusy.value = false
            result.fold(
                onSuccess = { newHash ->
                    _unlockedPasswordHash.value = newHash
                    _snackbarMessage.tryEmit("የይለፍ ቃልዎ በተሳካ ሁኔታ ተቀይሯል")
                    viewModelScope.launch(Dispatchers.IO) {
                        notificationRepo?.createNotification(
                            recipientUid = currentUserId,
                            category = NotificationCategories.SYSTEM_SECURITY,
                            title = "የይለፍ ቃል ለውጥ ማረጋገጫ",
                            body = "የመለያዎ የይለፍ ቃል በተሳካ ሁኔታ ተቀይሯል። ይህን ያደረጉት እርስዎ ካልሆኑ ለባለቤቱ ያሳውቁ።",
                            senderName = "የደህንነት ሲስተም",
                            senderUid = currentUserId,
                            deepLinkRoute = "profile"
                        )
                    }
                    onSaved()
                },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: "የይለፍ ቃል ማስቀመጥ አልተቻለም"
                    _snackbarMessage.tryEmit(msg)
                    onError(msg)
                }
            )
        }
    }

    fun ownerResetUserPassword(
        targetUid: String,
        newPassword: String,
        onSaved: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = auditRepo.ownerResetUserPassword(targetUid, newPassword)
            _isBusy.value = false
            result.fold(
                onSuccess = {
                    _snackbarMessage.tryEmit("አዲስ የይለፍ ቃል በዳታቤዝ ተቀምጧል")
                    viewModelScope.launch(Dispatchers.IO) {
                        notificationRepo?.createNotification(
                            recipientUid = targetUid,
                            category = NotificationCategories.SYSTEM_SECURITY,
                            title = "የይለፍ ቃልዎ በኃላፊ ተቀይሯል",
                            body = "የመተግበሪያው ባለቤት አዲስ የይለፍ ቃል ሰጥቶዎታል። በአዲሱ የይለፍ ቃል መግባት ይችላሉ።",
                            senderName = "የኦዲት ክፍል ባለቤት",
                            senderUid = currentUserId,
                            deepLinkRoute = "profile"
                        )
                    }
                    onSaved()
                },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: "የይለፍ ቃል መቀየር አልተቻለም"
                    _snackbarMessage.tryEmit(msg)
                    onError(msg)
                }
            )
        }
    }

    fun clearMyPortalPassword(
        onCleared: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = auditRepo.clearMyPortalPassword()
            _isBusy.value = false
            result.fold(
                onSuccess = {
                    _unlockedPasswordHash.value = null
                    _snackbarMessage.tryEmit("የይለፍ ቃልዎ ተነስቷል (ተጠርጓል)")
                    viewModelScope.launch(Dispatchers.IO) {
                        notificationRepo?.createNotification(
                            recipientUid = currentUserId,
                            category = NotificationCategories.SYSTEM_SECURITY,
                            title = "የይለፍ ቃል ተነስቷል",
                            body = "የመለያዎ የመተግበሪያ መቆለፊያ የይለፍ ቃል ተጠርጓል / ተነስቷል።",
                            senderName = "የደህንነት ሲስተም",
                            senderUid = currentUserId,
                            deepLinkRoute = "profile"
                        )
                    }
                    onCleared()
                },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: "የይለፍ ቃል ማጽዳት አልተቻለም"
                    _snackbarMessage.tryEmit(msg)
                    onError(msg)
                }
            )
        }
    }

    fun ownerClearUserPassword(
        targetUid: String,
        onCleared: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = auditRepo.ownerClearUserPassword(targetUid)
            _isBusy.value = false
            result.fold(
                onSuccess = {
                    _snackbarMessage.tryEmit("የተጠቃሚው የይለፍ ቃል ተነስቷል (ተጠርጓል)")
                    viewModelScope.launch(Dispatchers.IO) {
                        notificationRepo?.createNotification(
                            recipientUid = targetUid,
                            category = NotificationCategories.SYSTEM_SECURITY,
                            title = "የይለፍ ቃልዎ በኃላፊ ተነስቷል",
                            body = "የመተግበሪያው ባለቤት የመግቢያ የይለፍ ቃልዎን አጽድተዋል (አንስተዋል)።",
                            senderName = "የኦዲት ክፍል ባለቤት",
                            senderUid = currentUserId,
                            deepLinkRoute = "profile"
                        )
                    }
                    onCleared()
                },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: "የይለፍ ቃል ማጽዳት አልተቻለም"
                    _snackbarMessage.tryEmit(msg)
                    onError(msg)
                }
            )
        }
    }

    fun approveOrRejectUser(
        uid: String,
        status: String,
        role: String? = null,
        assignedGroup: String? = null
    ) {
        val label = when {
            role == UserRoles.AUDITOR && !assignedGroup.isNullOrBlank() ->
                "ኦዲተር ጸድቋል • ቡድን፡ $assignedGroup"
            role == UserRoles.ADMIN ->
                "ወደ አስተዳዳሪነት ጸድቋል"
            role == UserRoles.SIRA_ASFETSAMI ->
                "ሥራ አስፈጻሚ ሚና ተሰጥቷል"
            role == UserRoles.MAEKEL ->
                "ማዕከል ሚና ተሰጥቷል"
            role == UserRoles.VISITOR ->
                "ወደ ጎብኚ ተቀይሯል"
            status == UserStatuses.APPROVED ->
                "ተጠቃሚ ጸድቋል"
            else ->
                "ሁኔታ ተዘምኗል"
        }
        runMutation(label) { auditRepo.updateUserApproval(uid, status, role, assignedGroup) }
    }

    fun syncExecutiveAndMaekelRostersIfOwner() {
        val current = (profileGate.value as? ProfileGateState.Approved)?.profile ?: return
        if (current.role != UserRoles.OWNER) return
        val usersSnapshot = allUsers.value
        if (usersSnapshot.isEmpty()) return
        val rostersSnapshot = teamRosters.value
        viewModelScope.launch {
            financeBreadRepo.syncLeadershipUsersToTeamRosters(usersSnapshot, rostersSnapshot)
        }
    }

    fun submitAccessInquiry(name: String, type: String, details: String) {
        runMutation(
            successMessage = "ጥያቄዎ ለኃላፊው ተልኳል",
            onSuccessNotifyOwner = {
                notifyOwnerOfFormSubmission(
                    formType = "የፍቃድ / እገዛ ጥያቄ",
                    detail = "$type • ${details.take(120)}",
                    deepLinkRoute = "admin",
                    submitterOverride = name
                )
            }
        ) {
            auditRepo.submitAccessRequest(name, type, details)
        }
    }

    fun resolveAccessInquiry(id: String, status: String) {
        runMutation("ጥያቄው ተዘግቷል") {
            auditRepo.resolveAccessRequest(id, status)
        }
    }

    fun saveGlobalSettings(newSettings: SystemSettings) {
        val safeMerged = newSettings.copy(
            gibiGubaeVision = newSettings.gibiGubaeVision.ifBlank { settings.value.gibiGubaeVision },
            gibiGubaeMission = newSettings.gibiGubaeMission.ifBlank { settings.value.gibiGubaeMission },
            gibiGubaeObjectives = newSettings.gibiGubaeObjectives.ifBlank { settings.value.gibiGubaeObjectives },
            gibiGubaePlan = newSettings.gibiGubaePlan.ifBlank { settings.value.gibiGubaePlan }
        )
        appContext?.let { com.example.data.offline.SystemSettingsCache.saveFull(it, safeMerged) }
        runMutation("አጠቃላይ ቅንብር ተቀምጧል") {
            auditRepo.saveSystemSettings(safeMerged)
        }
    }

    fun updateMissionVisionPlan(
        vision: String,
        mission: String,
        objectives: String,
        plan: String
    ) {
        val cleanVision = vision.trim().take(2000)
        val cleanMission = mission.trim().take(2000)
        val cleanObjectives = objectives.trim().take(4000)
        val cleanPlan = plan.trim().take(6000)
        appContext?.let {
            com.example.data.offline.SystemSettingsCache.saveMissionVisionPlan(
                it,
                cleanVision,
                cleanMission,
                cleanObjectives,
                cleanPlan
            )
        }
        runMutation("የግቢ ጉባኤው ዓላማ፣ ራዕይ እና ዕቅድ ተዘምኗል") {
            auditRepo.updateMissionVisionPlan(
                vision = cleanVision,
                mission = cleanMission,
                objectives = cleanObjectives,
                plan = cleanPlan,
                fallbackSettings = settings.value
            )
        }
    }

    fun updateGaBudget(amount: Double, minutesRef: String) {
        val safeAmount = amount.coerceAtLeast(0.0)
        val cleanRef = minutesRef.trim().take(120)
        appContext?.let {
            com.example.data.offline.SystemSettingsCache.saveGaBudget(it, safeAmount, cleanRef)
        }
        runMutation("የጠቅላላ ጉባኤ በጀት ተቀምጧል") {
            auditRepo.updateGaBudget(
                amount = safeAmount,
                minutesRef = cleanRef,
                fallbackSettings = settings.value
            )
        }
    }

    fun syncOwnerSettingsDefaults(githubRepo: String?, leaderName: String?) {
        appContext?.let {
            com.example.data.offline.SystemSettingsCache.saveOwnerDefaults(it, githubRepo, leaderName)
        }
        viewModelScope.launch(Dispatchers.IO) {
            auditRepo.syncOwnerSettingsDefaults(
                githubRepo = githubRepo,
                leaderName = leaderName,
                fallbackSettings = settings.value
            )
        }
    }

    fun transferOwnership(
        targetUid: String,
        targetEmail: String,
        onTransferred: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = auditRepo.transferOwnership(
                targetUid = targetUid,
                targetEmail = targetEmail,
                currentSettings = settings.value
            )
            _isBusy.value = false
            result.fold(
                onSuccess = {
                    _snackbarMessage.tryEmit("የመተግበሪያው ባለቤትነት በተሳካ ሁኔታ ተላልፏል። ሚናዎ ወደ አስተዳዳሪነት ተቀይሯል።")
                    onTransferred()
                },
                onFailure = { err ->
                    _snackbarMessage.tryEmit(err.localizedMessage ?: "ባለቤትነት ማስተላለፍ አልተቻለም")
                }
            )
        }
    }

    fun seedWorkspaceNow(isOwner: Boolean) {
        runMutation("የመተዳደሪያ ደንብ እና 10 ክፍላት ተጫነዋል") {
            auditRepo.initializeOfficialWorkspaceData(isOwner)
        }
    }

    fun updateDepartment(
        deptId: String,
        leader: String,
        secretary: String,
        allocated: Double,
        spent: Double,
        executionPct: Double
    ) {
        runMutation("የክፍል መረጃ ተዘምኗል") {
            auditRepo.updateDepartmentDetails(deptId, leader, secretary, allocated, spent, executionPct)
        }
    }

    fun updateDepartmentBudgetFromFile(
        deptId: String,
        allocatedBudget: Double,
        budgetFileName: String,
        budgetIntendedAim: String,
        budgetFileSummary: String
    ) {
        runMutation("የክፍሉ ዓመታዊ በጀት በሰነዱ መሠረት ተመድቧል") {
            auditRepo.updateDepartmentBudgetFromFile(
                deptId = deptId,
                allocatedBudget = allocatedBudget,
                budgetFileName = budgetFileName,
                budgetIntendedAim = budgetIntendedAim,
                budgetFileSummary = budgetFileSummary
            )
        }
    }

    fun createPlanTask(task: StrategicPlanTask) {
        runMutation(
            successMessage = "ዕቅድ ተመዝግቧል",
            onSuccessNotifyOwner = {
                notifyOwnerOfFormSubmission(
                    formType = "የክፍል / ኦዲት ዕቅድ",
                    detail = task.titleAmharic.ifBlank { task.taskCode },
                    deepLinkRoute = "departments"
                )
            }
        ) { auditRepo.createStrategicTask(task) }
    }

    fun updatePlanTaskProgress(
        taskId: String,
        q1: Double,
        q2: Double,
        q3: Double,
        q4: Double,
        status: String,
        notes: String,
        weightPoints: Double? = null,
        targetCount: Double? = null
    ) {
        runMutation("የዕቅድ አፈጻጸም ተዘምኗል") {
            auditRepo.updateStrategicTaskProgress(taskId, q1, q2, q3, q4, status, notes, weightPoints, targetCount)
        }
    }

    fun addMonthlyActionPlan(plan: MonthlyActionPlan) {
        runMutation(
            successMessage = "ወርሐዊ የድርጊት ዕቅድ ተመዝግቧል",
            onSuccessNotifyOwner = {
                notifyOwnerOfFormSubmission(
                    formType = "ወርሐዊ የድርጊት ዕቅድ",
                    detail = "${plan.departmentName} (${plan.monthAmharic}) • ${plan.activityTitle.ifBlank { plan.monthlyObjective }.take(80)}",
                    deepLinkRoute = "audit"
                )
            }
        ) {
            auditRepo.createMonthlyActionPlan(plan)
        }
    }

    fun editMonthlyActionPlan(planId: String, plan: MonthlyActionPlan) {
        runMutation("ወርሐዊ የድርጊት ዕቅድ ተስተካክሏል") {
            auditRepo.updateMonthlyActionPlan(planId, plan)
        }
    }

    fun deleteMonthlyActionPlan(planId: String) {
        runMutation("ወርሐዊ የድርጊት ዕቅድ ተሰርዟል") {
            auditRepo.deleteMonthlyActionPlan(planId)
        }
    }

    fun addBudgetRequest(req: BudgetRequest) {
        runMutation(
            successMessage = "የበጀት ጥያቄ ተመዝግቧል",
            onSuccessNotifyOwner = {
                notifyOwnerOfFormSubmission(
                    formType = "የበጀት ጥያቄ ቅጽ",
                    detail = "${req.departmentName} • ${req.lineItem} (${com.example.utils.MediaAndExportUtils.formatBirr(req.requestedAmount)})",
                    deepLinkRoute = "budget"
                )
            }
        ) {
            auditRepo.createBudgetRequest(req)
        }
    }

    fun reviewBudgetRequest(id: String, status: String?, compliant: Boolean, notes: String) {
        runMutation("የበጀት ግምገማ ተቀምጧል") {
            auditRepo.updateBudgetRequestReview(id, status, compliant, notes)
        }
    }

    fun attachBudgetRequestPhoto(id: String, photoBase64: String) {
        runMutation("የበጀት ጥያቄ ፎቶ ተያይዟል") {
            auditRepo.updateBudgetRequestPhoto(id, photoBase64)
        }
    }

    fun addInspectionReport(report: InspectionReport) {
        runMutation(
            successMessage = "የስብሰባ ኢንስፔክሽን ሪፖርት ተመዝግቧል",
            onSuccessNotifyOwner = {
                notifyOwnerOfFormSubmission(
                    formType = "የስብሰባ ኢንስፔክሽን ቅጽ",
                    detail = "${report.auditedDepartment.ifBlank { report.meetingTitle }} (${report.meetingDate})",
                    deepLinkRoute = "audit"
                )
            }
        ) {
            auditRepo.createInspectionReport(report)
        }
    }

    fun editInspectionReport(reportId: String, report: InspectionReport) {
        runMutation("የኢንስፔክሽን ቅጽ ተስተካክሏል") {
            auditRepo.updateInspectionReport(reportId, report)
        }
    }

    fun deleteInspectionReport(reportId: String) {
        runMutation("የኢንስፔክሽን ቅጽ ተሰርዟል") {
            auditRepo.deleteInspectionReport(reportId)
        }
    }

    fun updateOrOverrideInspection(
        reportId: String,
        riskRating: String,
        status: String,
        correctiveActions: String,
        overrideEntry: String?
    ) {
        runMutation("የኢንስፔክሽን ሪፖርት ተዘምኗል") {
            auditRepo.overrideInspectionReport(reportId, riskRating, status, correctiveActions, overrideEntry)
        }
    }

    fun addMonthlyAuditSummary(report: MonthlyAuditSummaryReport) {
        runMutation(
            successMessage = "የወርሃዊ ኦዲት ማጠቃለያ ሪፖርት ተመዝግቧል",
            onSuccessNotifyOwner = {
                notifyOwnerOfFormSubmission(
                    formType = "ወርሃዊ ማጠቃለያ ሪፖርት",
                    detail = "${report.auditMonth} ${report.fiscalYear}".trim(),
                    deepLinkRoute = "audit"
                )
            }
        ) {
            auditRepo.createMonthlyAuditSummary(report)
        }
    }

    fun editMonthlyAuditSummary(reportId: String, report: MonthlyAuditSummaryReport) {
        runMutation("የወርሃዊ ኦዲት ማጠቃለያ ሪፖርት ተስተካክሏል") {
            auditRepo.updateMonthlyAuditSummary(reportId, report)
        }
    }

    fun deleteMonthlyAuditSummary(reportId: String) {
        runMutation("የወርሃዊ ኦዲት ማጠቃለያ ሪፖርት ተሰርዟል") {
            auditRepo.deleteMonthlyAuditSummary(reportId)
        }
    }

    fun addCourseInspectionReport(report: CourseInspectionReport) {
        runMutation(
            successMessage = "የኮርስ መርሃግብር ኢንስፔክሽን ሪፖርት ተመዝግቧል",
            onSuccessNotifyOwner = {
                notifyOwnerOfFormSubmission(
                    formType = "የኮርስ ኢንስፔክሽን ቅጽ",
                    detail = "${report.courseTitle.ifBlank { report.batchName }} (${report.reportDate})",
                    deepLinkRoute = "audit"
                )
            }
        ) {
            auditRepo.createCourseInspectionReport(report)
        }
    }

    fun editCourseInspectionReport(reportId: String, report: CourseInspectionReport) {
        runMutation("የኮርስ መርሃግብር ኢንስፔክሽን ሪፖርት ተስተካክሏል") {
            auditRepo.updateCourseInspectionReport(reportId, report)
        }
    }

    fun deleteCourseInspectionReport(reportId: String) {
        runMutation("የኮርስ መርሃግብር ኢንስፔክሽን ሪፖርት ተሰርዟል") {
            auditRepo.deleteCourseInspectionReport(reportId)
        }
    }

    fun addTrainingReport(report: TrainingReport) {
        runMutation(
            successMessage = "የስልጠና ሪፖርት ተመዝግቧል",
            onSuccessNotifyOwner = {
                notifyOwnerOfFormSubmission(
                    formType = "የስልጠና ሪፖርት",
                    detail = "${report.trainingTitle.ifBlank { report.organizerDepartment }} (${report.trainingDate})",
                    deepLinkRoute = "audit"
                )
            }
        ) {
            auditRepo.createTrainingReport(report)
        }
    }

    fun editTrainingReport(reportId: String, report: TrainingReport) {
        runMutation("የስልጠና ሪፖርት ተስተካክሏል") {
            auditRepo.updateTrainingReport(reportId, report)
        }
    }

    fun deleteTrainingReport(reportId: String) {
        runMutation("የስልጠና ሪፖርት ተሰርዟል") {
            auditRepo.deleteTrainingReport(reportId)
        }
    }

    fun addFinanceLedgerEntry(entry: FinanceLedgerEntry) {
        val typeLabel = if (entry.entryType == "income") "ገቢ" else "ወጪ"
        runMutation(
            successMessage = "የፋይናንስ ደረሰኝ መዝገብ ገብቷል",
            onSuccessNotifyOwner = {
                notifyOwnerOfFormSubmission(
                    formType = "የ$typeLabel ደረሰኝ መዝገብ",
                    detail = "${entry.category} • ${com.example.utils.MediaAndExportUtils.formatBirr(entry.amount)} (${entry.departmentName})",
                    deepLinkRoute = "audit"
                )
            }
        ) {
            financeBreadRepo.addFinanceEntry(entry)
        }
    }

    fun updateFinanceLedgerEntry(entryId: String, entry: FinanceLedgerEntry) {
        runMutation("የገቢ/ወጪ ደረሰኝ ተስተካክሏል") {
            financeBreadRepo.updateFinanceEntry(entryId, entry)
        }
    }

    fun updateFinanceLedgerReceiptPhoto(entryId: String, photoBase64: String) {
        runMutation("የደረሰኝ ፎቶ ተዘምኗል") {
            financeBreadRepo.updateFinanceReceiptPhoto(entryId, photoBase64)
        }
    }

    fun deleteFinanceLedgerEntry(entryId: String) {
        runMutation("የገቢ/ወጪ ደረሰኝ ተሰርዟል") {
            financeBreadRepo.deleteFinanceEntry(entryId)
        }
    }

    fun toggleFinanceSettled(entryId: String, settled: Boolean) {
        runMutation("የወጪ ማወራረጃ ሁኔታ ተዘምኗል") {
            financeBreadRepo.toggleLedgerSettled(entryId, settled)
        }
    }

    fun addFixedAsset(asset: FixedAsset) {
        runMutation(
            successMessage = "ቋሚ ንብረት ተመዝግቧል",
            onSuccessNotifyOwner = {
                notifyOwnerOfFormSubmission(
                    formType = "ቋሚ ንብረት መዝገብ",
                    detail = "${asset.assetName} (${asset.assignedDepartment} • ብዛት ${asset.quantity})",
                    deepLinkRoute = "audit"
                )
            }
        ) {
            financeBreadRepo.addFixedAsset(asset)
        }
    }

    fun updateFixedAsset(
        assetId: String,
        condition: String,
        handoverSigned: Boolean,
        trimesterDate: String,
        yearEndHandover: Boolean
    ) {
        runMutation("የንብረት ቆጠራ ተዘምኗል") {
            financeBreadRepo.updateFixedAssetAudit(assetId, condition, handoverSigned, trimesterDate, yearEndHandover)
        }
    }

    fun updateFixedAssetFull(assetId: String, asset: FixedAsset) {
        runMutation("ቋሚ ንብረት ተስተካክሏል") {
            financeBreadRepo.updateFixedAssetFull(assetId, asset)
        }
    }

    fun deleteFixedAsset(assetId: String) {
        runMutation("ቋሚ ንብረት ተሰርዟል") {
            financeBreadRepo.deleteFixedAsset(assetId)
        }
    }

    fun addBreadDailyReport(report: BreadDailyReport) {
        runMutation(
            successMessage = "የዕለቱ ዳቦ ሪፖርት ተመዝግቧል",
            onSuccessNotifyOwner = {
                notifyOwnerOfFormSubmission(
                    formType = "ዕለታዊ የዳቦ ሪፖርት",
                    detail = "ቀን ${report.reportDate} • የወጣ ${report.totalIssued} • ገቢ ${com.example.utils.MediaAndExportUtils.formatBirr(report.totalRevenueBirr)}",
                    deepLinkRoute = "bread"
                )
            }
        ) {
            financeBreadRepo.addBreadDailyReport(report)
        }
    }

    fun updateBreadDailyReport(reportId: String, report: BreadDailyReport) {
        runMutation("የዕለቱ ዳቦ ቅጽ ተስተካክሏል") {
            financeBreadRepo.updateBreadDailyReport(reportId, report)
        }
    }

    fun deleteBreadDailyReport(reportId: String) {
        runMutation("የዕለቱ ዳቦ ቅጽ ተሰርዟል") {
            financeBreadRepo.deleteBreadDailyReport(reportId)
        }
    }

    fun confirmBreadHandover(reportId: String, receiver: String) {
        runMutation("የፈረቃ ርክክብ ተረጋግጧል") {
            financeBreadRepo.confirmBreadShiftHandover(reportId, receiver)
        }
    }

    fun addMerchantLog(log: BreadMerchantLog) {
        runMutation(
            successMessage = "የነጋዴ ዳቦ መዝገብ ገብቷል",
            onSuccessNotifyOwner = {
                notifyOwnerOfFormSubmission(
                    formType = "የነጋዴ ዳቦ መዝገብ",
                    detail = "${log.merchantName} (${log.reportDate}) • ብዛት ${log.breadCount}",
                    deepLinkRoute = "bread"
                )
            }
        ) {
            financeBreadRepo.addBreadMerchantLog(log)
        }
    }

    fun updateMerchantLog(logId: String, log: BreadMerchantLog) {
        runMutation("የነጋዴ ዳቦ መዝገብ ተስተካክሏል") {
            financeBreadRepo.updateBreadMerchantLog(logId, log)
        }
    }

    fun deleteMerchantLog(logId: String) {
        runMutation("የነጋዴ መዝገብ ተሰርዟል") {
            financeBreadRepo.deleteBreadMerchantLog(logId)
        }
    }

    fun settleMerchantDube(logId: String, collected: Double) {
        runMutation("የዱቤ ክፍያ ተወራርዷል") {
            financeBreadRepo.settleMerchantCredit(logId, collected)
        }
    }

    fun saveBreadMerchantSheet(sheet: BreadMerchantSheet, onSavedId: (String) -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = financeBreadRepo.saveBreadMerchantSheet(sheet)
            _isBusy.value = false
            res.onSuccess { savedId ->
                onSavedId(savedId)
                OfflineFormSyncManager.consumeLastWriteWasCached()
                _snackbarMessage.tryEmit("የነጋዴ ዱቤ ቅጽ በቋሚነት ተቀምጧል")
                notifyOwnerOfFormSubmission(
                    formType = "የነጋዴዎች ዱቤ ቅጽ",
                    detail = sheet.sheetTitle.ifBlank { "${sheet.dateOne} – ${sheet.dateTwo}" },
                    deepLinkRoute = "bread"
                )
            }.onFailure { err ->
                _snackbarMessage.tryEmit(err.localizedMessage ?: "ቅጹን ማስቀመጥ አልተቻለም")
            }
        }
    }

    fun deleteBreadMerchantSheet(sheetId: String) {
        runMutation("የተቀመጠው የነጋዴ ዱቤ ቅጽ ተሰርዟል") {
            financeBreadRepo.deleteBreadMerchantSheet(sheetId)
        }
    }

    fun saveTeamMember(member: TeamRosterMember) {
        runMutation("የቡድን አባል ተቀምጧል") {
            financeBreadRepo.saveTeamMember(member)
        }
    }

    fun deleteTeamMember(memberId: String) {
        runMutation("ከዝርዝር ተሰርዟል") {
            financeBreadRepo.deleteTeamMember(memberId)
        }
    }

    fun renameTeamGroup(memberIds: List<String>, newGroupTitle: String) {
        runMutation("የቡድን ስም ተቀይሯል") {
            financeBreadRepo.renameTeamGroup(memberIds, newGroupTitle)
        }
    }

    fun loadOfficialAuditGroups(isOwner: Boolean = false) {
        runMutation("8 የኦዲት ቡድኖች ተጭነዋል") {
            financeBreadRepo.loadOfficialAuditGroups(isOwner)
        }
    }

    fun postBroadcast(
        title: String,
        message: String,
        targetTeam: String,
        priority: String,
        attachmentLabel: String,
        authorName: String
    ) {
        runMutation("ማስታወቂያ ተለጥፏል") {
            financeBreadRepo.publishBroadcast(title, message, targetTeam, priority, attachmentLabel, authorName)
        }
    }

    fun markBroadcastRead(broadcastId: String, readBy: List<String>) {
        viewModelScope.launch {
            financeBreadRepo.acknowledgeBroadcast(broadcastId, readBy)
        }
    }

    fun deleteBroadcast(broadcastId: String) {
        runMutation("ማስታወቂያው ተሰርዟል") {
            financeBreadRepo.deleteBroadcast(broadcastId)
        }
    }

    fun postSpiritualTeaching(teaching: SpiritualTeaching) {
        runMutation("መንፈሳዊ ትምህርት ተለጥፏል") {
            financeBreadRepo.createSpiritualTeaching(teaching)
        }
    }

    fun updateSpiritualTeaching(teachingId: String, teaching: SpiritualTeaching) {
        runMutation("መንፈሳዊ ትምህርት ተዘምኗል") {
            financeBreadRepo.updateSpiritualTeaching(teachingId, teaching)
        }
    }

    fun deleteSpiritualTeaching(teachingId: String) {
        runMutation("መንፈሳዊ ትምህርት ተሰርዟል") {
            financeBreadRepo.deleteSpiritualTeaching(teachingId)
        }
    }

    fun createCustomForm(title: String, desc: String, module: String, fields: List<String>) {
        runMutation("አዲስ ቅጽ ተፈጥሯል") {
            financeBreadRepo.createDynamicForm(title, desc, module, fields)
        }
    }

    fun submitCustomForm(formId: String, formTitle: String, answers: String, submitterName: String) {
        runMutation(
            successMessage = "ቅጹ ተልኳል",
            onSuccessNotifyOwner = {
                notifyOwnerOfFormSubmission(
                    formType = formTitle.ifBlank { "ተጨማሪ ቅጽ" },
                    detail = answers.take(120),
                    deepLinkRoute = "admin",
                    submitterOverride = submitterName
                )
            }
        ) {
            financeBreadRepo.submitDynamicFormResponse(formId, formTitle, answers, submitterName)
        }
    }

    fun saveAdminCandidate(candidate: AdminCandidate) {
        runMutation("የአስተዳዳሪ ዕጩ ተቀምጧል") {
            financeBreadRepo.saveAdminCandidate(candidate)
        }
    }

    fun deleteAdminCandidate(candidateId: String) {
        runMutation("የአስተዳዳሪ ዕጩ ተሰርዟል") {
            financeBreadRepo.deleteAdminCandidate(candidateId)
        }
    }

    fun addDevelopmentAsset(asset: DevelopmentAsset) {
        runMutation(
            successMessage = "የክፍል ንብረት ቆጠራ ተመዝግቧል",
            onSuccessNotifyOwner = {
                notifyOwnerOfFormSubmission(
                    formType = "የክፍል ንብረት ቆጠራ ቅጽ",
                    detail = "${asset.departmentName} • ${asset.itemName} (${asset.trackingMonth})",
                    deepLinkRoute = "audit"
                )
            }
        ) {
            financeBreadRepo.addDevelopmentAsset(asset)
        }
    }

    fun updateDevelopmentAsset(assetId: String, asset: DevelopmentAsset) {
        runMutation("የክፍል ንብረት ቆጠራ ተዘምኗል") {
            financeBreadRepo.updateDevelopmentAsset(assetId, asset)
        }
    }

    fun deleteDevelopmentAsset(assetId: String) {
        runMutation("የክፍል ንብረት ቆጠራ ተሰርዟል") {
            financeBreadRepo.deleteDevelopmentAsset(assetId)
        }
    }

    fun sendGroupChatMessage(msg: GroupChatMessage) {
        runMutation("መልዕክት ተልኳል") {
            financeBreadRepo.sendGroupChatMessage(msg)
        }
    }

    fun deleteGroupChatMessage(messageId: String) {
        runMutation("የውይይት መልዕክት ተሰርዟል") {
            financeBreadRepo.deleteGroupChatMessage(messageId)
        }
    }

    fun addDepartmentAnnualDocument(doc: DepartmentAnnualDocument) {
        runMutation(
            successMessage = "የዓመቱ ተግባርና በጀት ሰነድ ተተንትኖ የክፍሉ መግለጫ ተዘምኗል",
            onSuccessNotifyOwner = {
                notifyOwnerOfFormSubmission(
                    formType = "የዓመቱ ተግባርና በጀት ሰነድ",
                    detail = "${doc.departmentName} • ${doc.documentTitle.ifBlank { doc.fileName }}",
                    deepLinkRoute = "departments"
                )
            }
        ) {
            auditRepo.addDepartmentAnnualDocument(doc)
        }
    }

    fun updateScheduledPlanTasks(docId: String, scheduledTasksJson: String) {
        runMutation("የዕቅድ ክንውን ሁኔታ ተዘምኗል") {
            auditRepo.updateDepartmentAnnualScheduleJson(docId, scheduledTasksJson)
        }
    }

    fun deleteDepartmentAnnualDocument(docId: String) {
        runMutation("የዓመቱ ሰነድ ተሰርዟል") {
            auditRepo.deleteDepartmentAnnualDocument(docId)
        }
    }

    fun cleanCorruptedAnnualDocuments() {
        viewModelScope.launch {
            val res = auditRepo.cleanCorruptedAnnualDocuments(
                docs = departmentAnnualDocuments.value,
                departments = departments.value
            )
            res.onSuccess { count ->
                _snackbarMessage.tryEmit(
                    if (count > 0) {
                        "$count የተበላሹ የPDF ሰነዶች ጽሑፎች ተጽድተዋል።"
                    } else {
                        "የተበላሸ ጽሑፍ አልተገኘም።"
                    }
                )
            }.onFailure { err ->
                _snackbarMessage.tryEmit("ሰነዶችን ማጽዳት አልተቻለም፡ ${err.localizedMessage ?: "ስህተት"}")
            }
        }
    }

    fun updateBreadPurposePhoto(slot: String, photoBase64: String) {
        runMutation("የጾም ዳቦ ዓላማ ፎቶ ተቀምጧል") {
            auditRepo.updateBreadPurposePhoto(slot, photoBase64, settings.value)
        }
    }

    fun buildLiveOrganizedArchiveBundle(
        title: String = "${settings.value.fiscalYear} — አሁን ያለው የተደራጀ መዝገብ",
        nextFiscalYear: String = OrganizedArchiveUtils.suggestNextFiscalYear(settings.value.fiscalYear),
        archivedByName: String = (profileGate.value as? ProfileGateState.Approved)?.profile?.displayName.orEmpty().ifBlank { "Owner" },
        notes: String = "",
        isLiveWorkspace: Boolean = true
    ): OrganizedArchiveBundle = OrganizedArchiveUtils.buildLiveOrganizedBundle(
        title = title,
        nextFiscalYear = nextFiscalYear,
        archivedByName = archivedByName,
        notes = notes,
        isLiveWorkspace = isLiveWorkspace,
        settings = settings.value,
        departments = departments.value,
        strategicTasks = strategicTasks.value,
        monthlyPlans = monthlyPlans.value,
        annualDocuments = departmentAnnualDocuments.value,
        budgetRequests = budgetRequests.value,
        inspectionReports = inspectionReports.value,
        monthlyAuditSummaries = monthlyAuditSummaries.value,
        courseInspectionReports = courseInspectionReports.value,
        financeLedger = financeLedger.value,
        fixedAssets = fixedAssets.value,
        developmentAssets = developmentAssets.value,
        breadDailyReports = breadDailyReports.value,
        breadMerchantLogs = breadMerchantLogs.value,
        teamRosters = teamRosters.value,
        broadcasts = broadcasts.value,
        spiritualTeachings = spiritualTeachings.value,
        dynamicSubmissions = dynamicFormSubmissions.value
    )

    fun saveArchiveSnapshotOnly(
        archiveTitle: String,
        notes: String,
        onSaved: () -> Unit = {}
    ) {
        val currentProfile = (profileGate.value as? ProfileGateState.Approved)?.profile
        val bundle = buildLiveOrganizedArchiveBundle(
            title = archiveTitle.ifBlank { "${settings.value.fiscalYear} — የመረጃ ማኅደር" },
            nextFiscalYear = settings.value.fiscalYear,
            archivedByName = currentProfile?.displayName.orEmpty().ifBlank { "Owner" },
            notes = notes,
            isLiveWorkspace = false
        )
        val entity = OrganizedArchiveUtils.toFirestoreArchiveEntity(bundle)
        runMutation("የተደራጀ የመረጃ ማኅደር በደህንነት ተቀምጧል") {
            auditRepo.saveFiscalYearArchive(entity).map {
                onSaved()
            }
        }
    }

    fun performNonDestructiveFreshStart(
        options: FreshStartResetOptions,
        onCompleted: () -> Unit = {}
    ) {
        val currentProfile = (profileGate.value as? ProfileGateState.Approved)?.profile
        val bundle = buildLiveOrganizedArchiveBundle(
            title = options.archiveTitle.ifBlank { "${settings.value.fiscalYear} — ሙሉ መዝገብ ማኅደር" },
            nextFiscalYear = options.nextFiscalYear,
            archivedByName = currentProfile?.displayName.orEmpty().ifBlank { "Owner" },
            notes = options.notes,
            isLiveWorkspace = false
        )
        val entity = OrganizedArchiveUtils.toFirestoreArchiveEntity(bundle)
        runMutation("ሁሉም መረጃ በማኅደር ተቀምጦ መተግበሪያው ለ${options.nextFiscalYear} ከመነሻው ጀምሯል") {
            auditRepo.performNonDestructiveFreshStart(
                options = options,
                archive = entity,
                currentSettings = settings.value
            ).map {
                onCompleted()
            }
        }
    }

    fun buildJsonBackup(): String {
        return buildLiveOrganizedArchiveBundle().rawJson
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    private companion object {
        const val TAG = "AuditPortalVM"
    }
}
