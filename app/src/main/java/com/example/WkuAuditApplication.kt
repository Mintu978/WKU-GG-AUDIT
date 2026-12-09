package com.example

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.work.Configuration
import com.example.data.firestore.FirebaseBootstrapFlags
import com.example.data.firestore.FirestoreProvider
import com.example.data.model.BroadcastNotice
import com.example.data.model.ChatChannels
import com.example.data.model.CourseInspectionReport
import com.example.data.model.GroupChatMessage
import com.example.data.model.InspectionReport
import com.example.data.model.MonthlyActionPlan
import com.example.data.model.MonthlyAuditSummaryReport
import com.example.data.model.SpiritualTeaching
import com.example.data.model.TrainingReport
import com.example.data.model.UserRoles
import com.example.data.model.WORKSPACE_ID
import com.example.data.offline.OfflineFormSyncManager
import com.example.utils.BackgroundNotificationJobService
import com.example.utils.FormSubmissionAlert
import com.example.utils.SpiritualTeachingNotifier
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.launch

/**
 * Process-wide Application entry point for WKU Audit:
 * - Pre-warms Firestore, ThemePreferences cache, and notification channels on a background IO dispatcher
 *   so Application.onCreate() never stalls MainActivity's first-frame SurfaceSyncGroup.
 * - Maintains role-scoped, index-free process-lifetime Firestore snapshot listeners on a background executor:
 *   * ALL roles: Spiritual Teachings & role-relevant Broadcast Notices (no historical replay on login).
 *   * Owner & Admin ONLY: Group Chat + Form Submission notifications (Auditor & Sira Asfetsami forms).
 */
class WkuAuditApplication : Application(), Configuration.Provider {

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setJobSchedulerJobIdRange(1000, 40000)
            .build()

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val backgroundSnapshotExecutor = Dispatchers.IO.asExecutor()

    @Volatile
    private var teachingListener: ListenerRegistration? = null
    @Volatile
    private var broadcastListener: ListenerRegistration? = null
    private val chatListeners = mutableListOf<ListenerRegistration>()
    private val formListeners = mutableListOf<ListenerRegistration>()
    @Volatile
    private var attachedUid: String? = null
    @Volatile
    private var attachedScopeKey: String? = null

    private val authListener = FirebaseAuth.AuthStateListener { auth ->
        val uid = runCatching { auth.currentUser?.uid }.getOrNull()
        appScope.launch {
            if (uid == null) {
                detachBackgroundListeners()
            } else {
                val ctx = SpiritualTeachingNotifier.getFullUserContext(this@WkuAuditApplication)
                val newScopeKey = "$uid|${ctx.role}|${ctx.canAccessExecChat}"
                if (attachedUid != uid || attachedScopeKey != newScopeKey) {
                    attachBackgroundListeners(uid)
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        activeInstance = this

        appScope.launch {
            // Allow MainActivity to finish its initial SurfaceSyncGroup frame commit before
            // competing for FirebaseApp locks, SharedPreferences I/O, SQLite, or JobScheduler IPC.
            kotlinx.coroutines.delay(1_800L)

            runCatching { com.example.notifications.NotificationPreferencesStore.init(this@WkuAuditApplication) }
                .onFailure { Log.w(TAG, "Failed to init NotificationPreferencesStore", it) }
            runCatching { com.example.notifications.PortalNotificationEngine.ensureChannels(this@WkuAuditApplication) }
                .onFailure { Log.w(TAG, "Failed to ensure portal notification channels", it) }
            runCatching { SpiritualTeachingNotifier.ensureChannel(this@WkuAuditApplication) }
                .onFailure { Log.w(TAG, "Failed to ensure teaching notification channel", it) }
            runCatching { com.example.utils.DeadlineReminderManager.ensureChannel(this@WkuAuditApplication) }
                .onFailure { Log.w(TAG, "Failed to ensure reminder notification channel", it) }
            runCatching {
                if (FirebaseApp.getApps(this@WkuAuditApplication).isEmpty()) {
                    FirebaseApp.initializeApp(this@WkuAuditApplication)
                }
                if (FirebaseApp.getApps(this@WkuAuditApplication).isNotEmpty()) {
                    FirestoreProvider.getInstance(this@WkuAuditApplication)
                    FirebaseBootstrapFlags.firestoreWarmedUp.set(true)
                    val auth = FirebaseAuth.getInstance()
                    FirebaseBootstrapFlags.authWarmedUp.set(true)
                    auth.addAuthStateListener(authListener)
                    auth.currentUser?.uid?.let { attachBackgroundListeners(it) }
                }
            }.onFailure {
                Log.w(TAG, "FirebaseAuth unavailable during Application startup", it)
            }

            runCatching { OfflineFormSyncManager.init(this@WkuAuditApplication) }
                .onFailure { Log.w(TAG, "Failed to init OfflineFormSyncManager", it) }
            runCatching { com.example.data.offline.OfflineFormSyncWorker.enqueueIfPending(this@WkuAuditApplication) }
                .onFailure { Log.w(TAG, "Failed to schedule pending offline sync worker", it) }
            runCatching { BackgroundNotificationJobService.schedulePeriodic(this@WkuAuditApplication) }
                .onFailure { Log.w(TAG, "Failed to schedule background job", it) }
        }
    }

    @Synchronized
    private fun attachBackgroundListeners(uid: String) {
        val saved = SpiritualTeachingNotifier.getFullUserContext(this)
        if (saved.uid != uid) {
            // Wait until saveUserContext establishes the per-user login baseline before attaching listeners.
            return
        }
        val effectiveRole = saved.role.ifBlank { UserRoles.VISITOR }
        val canAccessExecChat = saved.canAccessExecChat
        val isOwnerOrAdmin = effectiveRole == UserRoles.OWNER || effectiveRole == UserRoles.ADMIN
        val scopeKey = "$uid|$effectiveRole|$canAccessExecChat"

        if (attachedUid == uid && attachedScopeKey == scopeKey && teachingListener != null) return
        detachBackgroundListeners()
        attachedUid = uid
        attachedScopeKey = scopeKey

        runCatching {
            val db = FirestoreProvider.getInstance(this)
            val est = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE

            // 1. Spiritual Teachings — ALL roles
            teachingListener = db.collection("spiritual_teachings")
                .whereEqualTo("workspaceId", WORKSPACE_ID)
                .addSnapshotListener(backgroundSnapshotExecutor) { snap, err ->
                    if (err != null || snap == null) return@addSnapshotListener
                    val list = snap.documents.mapNotNull {
                        runCatching { it.toObject(SpiritualTeaching::class.java, est) }.getOrNull()
                    }.sortedByDescending { it.createdAt?.seconds ?: 0L }
                    SpiritualTeachingNotifier.notifyNewTeachingsIfAny(
                        context = this,
                        teachings = list,
                        currentUserId = uid
                    )
                }

            // 2. Broadcasts / Notices — ALL roles (Visitors receive targetTeam == "visitor" notices only)
            val broadcastQuery = if (effectiveRole == UserRoles.VISITOR) {
                db.collection("broadcasts")
                    .whereEqualTo("workspaceId", WORKSPACE_ID)
                    .whereEqualTo("targetTeam", "visitor")
            } else {
                db.collection("broadcasts")
                    .whereEqualTo("workspaceId", WORKSPACE_ID)
            }
            broadcastListener = broadcastQuery.addSnapshotListener(backgroundSnapshotExecutor) { snap, err ->
                if (err != null || snap == null) return@addSnapshotListener
                val current = SpiritualTeachingNotifier.getFullUserContext(this)
                val list = snap.documents.mapNotNull {
                    runCatching { it.toObject(BroadcastNotice::class.java, est) }.getOrNull()
                }.sortedByDescending { it.createdAt?.seconds ?: 0L }
                SpiritualTeachingNotifier.notifyNewBroadcastsIfAny(
                    context = this,
                    broadcasts = list,
                    currentUserId = current.uid.ifBlank { uid },
                    currentUserRole = current.role.ifBlank { effectiveRole }
                )
            }

            // 3. Group Chat & Form Submission listeners — Owner & Admin ONLY
            if (isOwnerOrAdmin) {
                val chatChannels = when {
                    effectiveRole == UserRoles.OWNER || canAccessExecChat ->
                        listOf(ChatChannels.SIRA_ASFETSAMI, ChatChannels.MAEKEL_GROUP)
                    else -> listOf(ChatChannels.MAEKEL_GROUP)
                }

                chatChannels.forEach { channel ->
                    val registration = db.collection("group_chat_messages")
                        .whereEqualTo("workspaceId", WORKSPACE_ID)
                        .whereEqualTo("channel", channel)
                        .addSnapshotListener(backgroundSnapshotExecutor) { snap, err ->
                            if (err != null || snap == null) return@addSnapshotListener
                            val current = SpiritualTeachingNotifier.getFullUserContext(this)
                            val list = snap.documents.mapNotNull {
                                runCatching { it.toObject(GroupChatMessage::class.java, est) }.getOrNull()
                            }.sortedByDescending { it.createdAt?.seconds ?: 0L }
                            SpiritualTeachingNotifier.notifyNewChatMessagesIfAny(
                                context = this,
                                messages = list,
                                currentUserId = current.uid.ifBlank { uid },
                                currentUserRole = current.role,
                                canAccessExecChat = current.canAccessExecChat
                            )
                        }
                    chatListeners.add(registration)
                }

                // Real-time form submission listeners for Owner & Admin
                formListeners.add(
                    db.collection("inspection_reports")
                        .whereEqualTo("workspaceId", WORKSPACE_ID)
                        .addSnapshotListener(backgroundSnapshotExecutor) { snap, err ->
                            if (err != null || snap == null) return@addSnapshotListener
                            val current = SpiritualTeachingNotifier.getFullUserContext(this)
                            val alerts = snap.documents.mapNotNull { doc ->
                                runCatching { doc.toObject(InspectionReport::class.java, est) }.getOrNull()?.let { r ->
                                    FormSubmissionAlert(
                                        uniqueKey = "insp_${r.id}",
                                        formTypeLabel = "የስብሰባ ኢንስፔክሽን ቅጽ",
                                        title = r.auditedDepartment.ifBlank { r.meetingTitle },
                                        subtitle = r.auditorNamePlaceholder.ifBlank { r.meetingDate },
                                        submittedByUid = r.createdBy,
                                        createdAtSec = r.createdAt?.seconds
                                    )
                                }
                            }
                            SpiritualTeachingNotifier.notifyNewFormSubmissionsIfAny(this, alerts, current.uid.ifBlank { uid }, current.role)
                        }
                )
                formListeners.add(
                    db.collection("course_inspection_reports")
                        .whereEqualTo("workspaceId", WORKSPACE_ID)
                        .addSnapshotListener(backgroundSnapshotExecutor) { snap, err ->
                            if (err != null || snap == null) return@addSnapshotListener
                            val current = SpiritualTeachingNotifier.getFullUserContext(this)
                            val alerts = snap.documents.mapNotNull { doc ->
                                runCatching { doc.toObject(CourseInspectionReport::class.java, est) }.getOrNull()?.let { c ->
                                    FormSubmissionAlert(
                                        uniqueKey = "course_${c.id}",
                                        formTypeLabel = "የኮርስ ኢንስፔክሽን ቅጽ",
                                        title = c.courseTitle.ifBlank { c.batchName.ifBlank { "የኮርስ መርሃግብር" } },
                                        subtitle = c.auditorName.ifBlank { c.reportDate },
                                        submittedByUid = c.createdBy,
                                        createdAtSec = c.createdAt?.seconds
                                    )
                                }
                            }
                            SpiritualTeachingNotifier.notifyNewFormSubmissionsIfAny(this, alerts, current.uid.ifBlank { uid }, current.role)
                        }
                )
                formListeners.add(
                    db.collection("training_reports")
                        .whereEqualTo("workspaceId", WORKSPACE_ID)
                        .addSnapshotListener(backgroundSnapshotExecutor) { snap, err ->
                            if (err != null || snap == null) return@addSnapshotListener
                            val current = SpiritualTeachingNotifier.getFullUserContext(this)
                            val alerts = snap.documents.mapNotNull { doc ->
                                runCatching { doc.toObject(TrainingReport::class.java, est) }.getOrNull()?.let { t ->
                                    FormSubmissionAlert(
                                        uniqueKey = "train_${t.id}",
                                        formTypeLabel = "የስልጠና ሪፖርት",
                                        title = t.trainingTitle.ifBlank { t.organizerDepartment },
                                        subtitle = t.auditorName.ifBlank { t.trainingDate },
                                        submittedByUid = t.createdBy,
                                        createdAtSec = t.createdAt?.seconds
                                    )
                                }
                            }
                            SpiritualTeachingNotifier.notifyNewFormSubmissionsIfAny(this, alerts, current.uid.ifBlank { uid }, current.role)
                        }
                )
                formListeners.add(
                    db.collection("monthly_audit_summaries")
                        .whereEqualTo("workspaceId", WORKSPACE_ID)
                        .addSnapshotListener(backgroundSnapshotExecutor) { snap, err ->
                            if (err != null || snap == null) return@addSnapshotListener
                            val current = SpiritualTeachingNotifier.getFullUserContext(this)
                            val alerts = snap.documents.mapNotNull { doc ->
                                runCatching { doc.toObject(MonthlyAuditSummaryReport::class.java, est) }.getOrNull()?.let { s ->
                                    FormSubmissionAlert(
                                        uniqueKey = "msum_${s.id}",
                                        formTypeLabel = "ወርሃዊ ማጠቃለያ ሪፖርት",
                                        title = "${s.auditMonth} ${s.fiscalYear}".trim(),
                                        subtitle = s.leadAuditorName,
                                        submittedByUid = s.createdBy,
                                        createdAtSec = s.createdAt?.seconds
                                    )
                                }
                            }
                            SpiritualTeachingNotifier.notifyNewFormSubmissionsIfAny(this, alerts, current.uid.ifBlank { uid }, current.role)
                        }
                )
                formListeners.add(
                    db.collection("monthly_action_plans")
                        .whereEqualTo("workspaceId", WORKSPACE_ID)
                        .addSnapshotListener(backgroundSnapshotExecutor) { snap, err ->
                            if (err != null || snap == null) return@addSnapshotListener
                            val current = SpiritualTeachingNotifier.getFullUserContext(this)
                            val alerts = snap.documents.mapNotNull { doc ->
                                runCatching { doc.toObject(MonthlyActionPlan::class.java, est) }.getOrNull()?.let { p ->
                                    FormSubmissionAlert(
                                        uniqueKey = "mplan_${p.id}",
                                        formTypeLabel = "ወርሐዊ የድርጊት ዕቅድ",
                                        title = "${p.departmentName} (${p.monthAmharic})",
                                        subtitle = p.preparedBySignature.ifBlank { p.departmentHeadName },
                                        submittedByUid = p.createdBy,
                                        createdAtSec = p.createdAt?.seconds
                                    )
                                }
                            }
                            SpiritualTeachingNotifier.notifyNewFormSubmissionsIfAny(this, alerts, current.uid.ifBlank { uid }, current.role)
                        }
                )
            }
        }.onFailure {
            Log.w(TAG, "Failed to attach process-level notification listeners", it)
        }
    }

    private fun detachBackgroundListeners() {
        runCatching { teachingListener?.remove() }
        runCatching { broadcastListener?.remove() }
        chatListeners.forEach { listener -> runCatching { listener.remove() } }
        chatListeners.clear()
        formListeners.forEach { listener -> runCatching { listener.remove() } }
        formListeners.clear()
        teachingListener = null
        broadcastListener = null
        attachedUid = null
        attachedScopeKey = null
    }

    companion object {
        private const val TAG = "WkuAuditApp"
        @Volatile
        private var activeInstance: WkuAuditApplication? = null

        fun refreshBackgroundListenersIfActive(context: Context) {
            val app = activeInstance ?: (context.applicationContext as? WkuAuditApplication) ?: return
            val user = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull() ?: return
            app.appScope.launch {
                app.attachBackgroundListeners(user.uid)
            }
        }
    }
}
