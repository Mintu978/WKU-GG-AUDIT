package com.example.utils

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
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
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/**
 * Periodic Android JobService that runs in the background (even when the UI is closed or
 * the screen is locked) to:
 * 1. Fetch new Spiritual Teachings & Broadcast Notices for ALL roles (role-scoped).
 * 2. For Owner & Admin ONLY, also fetch new Group Chat messages and newly submitted forms
 *    by Auditors & Sira Asfetsami.
 * 3. Flush any offline-cached form submissions in OfflineFormSyncManager back to Firestore.
 */
class BackgroundNotificationJobService : JobService() {

    private val jobScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartJob(params: JobParameters?): Boolean {
        val appContext = applicationContext
        SpiritualTeachingNotifier.ensureChannel(appContext)
        OfflineFormSyncManager.init(appContext)

        jobScope.launch {
            try {
                val authUser = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()
                if (authUser != null) {
                    val db = FirestoreProvider.getInstance(appContext)
                    val est = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE

                    // 1. Flush any offline cached forms first while network is available
                    runCatching {
                        OfflineFormSyncManager.syncPendingNow(db)
                    }

                    // 2. Poll latest role-scoped notifications
                    val userCtx = SpiritualTeachingNotifier.getFullUserContext(appContext)
                    val effectiveUid = userCtx.uid.ifBlank { authUser.uid }
                    val savedRole = if (userCtx.uid == authUser.uid) userCtx.role else UserRoles.VISITOR
                    val canAccessExec = userCtx.uid == authUser.uid && userCtx.canAccessExecChat
                    val isOwnerOrAdmin = savedRole == UserRoles.OWNER || savedRole == UserRoles.ADMIN

                    // 2a. Spiritual Teachings — ALL roles
                    runCatching {
                        withTimeout(10_000L) {
                            val teachSnap = db.collection("spiritual_teachings")
                                .whereEqualTo("workspaceId", WORKSPACE_ID)
                                .get(Source.SERVER)
                                .await()
                            val teachings = teachSnap.documents.mapNotNull {
                                runCatching { it.toObject(SpiritualTeaching::class.java, est) }.getOrNull()
                            }.sortedByDescending { it.createdAt?.seconds ?: 0L }
                            SpiritualTeachingNotifier.notifyNewTeachingsIfAny(
                                context = appContext,
                                teachings = teachings,
                                currentUserId = effectiveUid
                            )
                        }
                    }

                    // 2b. Broadcasts / Notices — ALL roles (Visitors query visitor notices only)
                    if (savedRole.isNotBlank()) {
                        runCatching {
                            withTimeout(10_000L) {
                                val bcQuery = if (savedRole == UserRoles.VISITOR) {
                                    db.collection("broadcasts")
                                        .whereEqualTo("workspaceId", WORKSPACE_ID)
                                        .whereEqualTo("targetTeam", "visitor")
                                } else {
                                    db.collection("broadcasts")
                                        .whereEqualTo("workspaceId", WORKSPACE_ID)
                                }
                                val bcSnap = bcQuery.get(Source.SERVER).await()
                                val notices = bcSnap.documents.mapNotNull {
                                    runCatching { it.toObject(BroadcastNotice::class.java, est) }.getOrNull()
                                }.sortedByDescending { it.createdAt?.seconds ?: 0L }
                                SpiritualTeachingNotifier.notifyNewBroadcastsIfAny(
                                    context = appContext,
                                    broadcasts = notices,
                                    currentUserId = effectiveUid,
                                    currentUserRole = savedRole
                                )
                            }
                        }
                    }

                    // 2c. Group Chat + Form Submissions — Owner & Admin ONLY
                    if (isOwnerOrAdmin) {
                        val chatChannels = when {
                            savedRole == UserRoles.OWNER || canAccessExec ->
                                listOf(ChatChannels.SIRA_ASFETSAMI, ChatChannels.MAEKEL_GROUP)
                            else -> listOf(ChatChannels.MAEKEL_GROUP)
                        }

                        runCatching {
                            withTimeout(10_000L) {
                                val messages = chatChannels.flatMap { channel ->
                                    val chatSnap = db.collection("group_chat_messages")
                                        .whereEqualTo("workspaceId", WORKSPACE_ID)
                                        .whereEqualTo("channel", channel)
                                        .get(Source.SERVER)
                                        .await()
                                    chatSnap.documents.mapNotNull {
                                        runCatching { it.toObject(GroupChatMessage::class.java, est) }.getOrNull()
                                    }
                                }.distinctBy { it.id }
                                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
                                SpiritualTeachingNotifier.notifyNewChatMessagesIfAny(
                                    context = appContext,
                                    messages = messages,
                                    currentUserId = effectiveUid,
                                    currentUserRole = savedRole,
                                    canAccessExecChat = canAccessExec
                                )
                            }
                        }

                        runCatching {
                            withTimeout(12_000L) {
                                val allForms = mutableListOf<FormSubmissionAlert>()

                                db.collection("inspection_reports")
                                    .whereEqualTo("workspaceId", WORKSPACE_ID)
                                    .get(Source.SERVER).await().documents.forEach { doc ->
                                        runCatching { doc.toObject(InspectionReport::class.java, est) }.getOrNull()?.let { r ->
                                            allForms.add(
                                                FormSubmissionAlert(
                                                    uniqueKey = "insp_${r.id}",
                                                    formTypeLabel = "የስብሰባ ኢንስፔክሽን ቅጽ",
                                                    title = r.auditedDepartment.ifBlank { r.meetingTitle },
                                                    subtitle = r.auditorNamePlaceholder.ifBlank { r.meetingDate },
                                                    submittedByUid = r.createdBy,
                                                    createdAtSec = r.createdAt?.seconds
                                                )
                                            )
                                        }
                                    }

                                db.collection("course_inspection_reports")
                                    .whereEqualTo("workspaceId", WORKSPACE_ID)
                                    .get(Source.SERVER).await().documents.forEach { doc ->
                                        runCatching { doc.toObject(CourseInspectionReport::class.java, est) }.getOrNull()?.let { c ->
                                            allForms.add(
                                                FormSubmissionAlert(
                                                    uniqueKey = "course_${c.id}",
                                                    formTypeLabel = "የኮርስ ኢንስፔክሽን ቅጽ",
                                                    title = c.courseTitle.ifBlank { c.batchName.ifBlank { "የኮርስ መርሃግብር" } },
                                                    subtitle = c.auditorName.ifBlank { c.reportDate },
                                                    submittedByUid = c.createdBy,
                                                    createdAtSec = c.createdAt?.seconds
                                                )
                                            )
                                        }
                                    }

                                db.collection("training_reports")
                                    .whereEqualTo("workspaceId", WORKSPACE_ID)
                                    .get(Source.SERVER).await().documents.forEach { doc ->
                                        runCatching { doc.toObject(TrainingReport::class.java, est) }.getOrNull()?.let { t ->
                                            allForms.add(
                                                FormSubmissionAlert(
                                                    uniqueKey = "train_${t.id}",
                                                    formTypeLabel = "የስልጠና ሪፖርት",
                                                    title = t.trainingTitle.ifBlank { t.organizerDepartment },
                                                    subtitle = t.auditorName.ifBlank { t.trainingDate },
                                                    submittedByUid = t.createdBy,
                                                    createdAtSec = t.createdAt?.seconds
                                                )
                                            )
                                        }
                                    }

                                db.collection("monthly_audit_summaries")
                                    .whereEqualTo("workspaceId", WORKSPACE_ID)
                                    .get(Source.SERVER).await().documents.forEach { doc ->
                                        runCatching { doc.toObject(MonthlyAuditSummaryReport::class.java, est) }.getOrNull()?.let { s ->
                                            allForms.add(
                                                FormSubmissionAlert(
                                                    uniqueKey = "msum_${s.id}",
                                                    formTypeLabel = "ወርሃዊ ማጠቃለያ ሪፖርት",
                                                    title = "${s.auditMonth} ${s.fiscalYear}".trim(),
                                                    subtitle = s.leadAuditorName,
                                                    submittedByUid = s.createdBy,
                                                    createdAtSec = s.createdAt?.seconds
                                                )
                                            )
                                        }
                                    }

                                db.collection("monthly_action_plans")
                                    .whereEqualTo("workspaceId", WORKSPACE_ID)
                                    .get(Source.SERVER).await().documents.forEach { doc ->
                                        runCatching { doc.toObject(MonthlyActionPlan::class.java, est) }.getOrNull()?.let { p ->
                                            allForms.add(
                                                FormSubmissionAlert(
                                                    uniqueKey = "mplan_${p.id}",
                                                    formTypeLabel = "ወርሐዊ የድርጊት ዕቅድ",
                                                    title = "${p.departmentName} (${p.monthAmharic})",
                                                    subtitle = p.preparedBySignature.ifBlank { p.departmentHeadName },
                                                    submittedByUid = p.createdBy,
                                                    createdAtSec = p.createdAt?.seconds
                                                )
                                            )
                                        }
                                    }

                                SpiritualTeachingNotifier.notifyNewFormSubmissionsIfAny(
                                    context = appContext,
                                    forms = allForms,
                                    currentUserId = effectiveUid,
                                    currentUserRole = savedRole
                                )
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Background notification/offline sync pass failed", e)
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        jobScope.cancel()
        return true
    }

    companion object {
        private const val TAG = "BgNotifJobService"
        private const val JOB_ID = 49019
        private const val PERIODIC_INTERVAL_MS = 15L * 60L * 1000L // Minimum Android JobScheduler interval

        fun schedulePeriodic(context: Context) {
            runCatching {
                val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler
                    ?: return
                val existing = scheduler.allPendingJobs.any { it.id == JOB_ID }
                if (existing) return

                val component = ComponentName(context, BackgroundNotificationJobService::class.java)
                val info = JobInfo.Builder(JOB_ID, component)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(PERIODIC_INTERVAL_MS)
                    .setPersisted(true)
                    .build()
                scheduler.schedule(info)
            }
            DeadlineReminderWorker.schedulePeriodic(context)
        }
    }
}

/**
 * Reschedules background notification, WorkManager deadline reminders, and offline sync after reboot or update.
 */
class BootSyncReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            SpiritualTeachingNotifier.ensureChannel(context.applicationContext)
            DeadlineReminderManager.ensureChannel(context.applicationContext)
            OfflineFormSyncManager.init(context.applicationContext)
            com.example.data.offline.OfflineFormSyncWorker.enqueueIfPending(context.applicationContext)
            BackgroundNotificationJobService.schedulePeriodic(context.applicationContext)
            DeadlineReminderWorker.schedulePeriodic(context.applicationContext)
        }
    }
}
