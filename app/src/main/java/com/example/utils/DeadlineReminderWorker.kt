package com.example.utils

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.firestore.FirestoreProvider
import com.example.data.model.BreadMerchantLog
import com.example.data.model.CourseInspectionReport
import com.example.data.model.FinanceLedgerEntry
import com.example.data.model.GibiGubaeDepartment
import com.example.data.model.InspectionReport
import com.example.data.model.MonthlyActionPlan
import com.example.data.model.SystemSettings
import com.example.data.model.TrainingReport
import com.example.data.model.UserRoles
import com.example.data.model.WORKSPACE_ID
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.util.concurrent.TimeUnit

/**
 * WorkManager CoroutineWorker that periodically runs in the background (even after app close
 * or device reboot) to evaluate and fire role-scoped local deadline & overdue notifications:
 * - Owner/Admin: All reminders (Monthly Plan, Month-End, Inspection/Course/Training, Bread Dube, Expenses)
 * - Sira Asfetsami: Monthly Action Plan reminders only
 * - Auditor: Inspection, Course Inspection, and Training Report deadline reminders only
 * - Visitor: None (Spiritual Teachings only via BackgroundNotificationJobService)
 */
class DeadlineReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        DeadlineReminderManager.ensureChannel(context)

        val authUser = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()
            ?: return Result.success()

        val userCtx = SpiritualTeachingNotifier.getFullUserContext(context)
        val savedRole = userCtx.role
        val isOwnerOrAdmin = savedRole == UserRoles.OWNER || savedRole == UserRoles.ADMIN
        val needsAnnualSchedule = isOwnerOrAdmin ||
            savedRole == UserRoles.MAEKEL ||
            savedRole == UserRoles.SIRA_ASFETSAMI

        if (!isOwnerOrAdmin && !needsAnnualSchedule) {
            return Result.success()
        }

        return try {
            val db = FirestoreProvider.getInstance(context)
            withTimeout(15_000L) {
                coroutineScope {
                    val deptsDef = async {
                        runCatching {
                            db.collection("gibi_gubae_departments")
                                .whereEqualTo("workspaceId", WORKSPACE_ID)
                                .get().await()
                                .toObjects(GibiGubaeDepartment::class.java)
                        }.getOrDefault(emptyList())
                    }
                    val annualDocsDef = async {
                        if (!needsAnnualSchedule) emptyList() else runCatching {
                            db.collection("department_annual_documents")
                                .whereEqualTo("workspaceId", WORKSPACE_ID)
                                .get().await()
                                .toObjects(com.example.data.model.DepartmentAnnualDocument::class.java)
                        }.getOrDefault(emptyList())
                    }

                    if (isOwnerOrAdmin) {
                        val settingsDef = async {
                            runCatching {
                                db.collection("system_settings").document("global").get().await()
                                    .toObject(SystemSettings::class.java)
                            }.getOrNull() ?: SystemSettings()
                        }
                        val plansDef = async {
                            runCatching {
                                db.collection("monthly_action_plans")
                                    .whereEqualTo("workspaceId", WORKSPACE_ID)
                                    .get().await()
                                    .toObjects(MonthlyActionPlan::class.java)
                            }.getOrDefault(emptyList())
                        }
                        val ledgerDef = async {
                            runCatching {
                                db.collection("finance_ledger")
                                    .whereEqualTo("workspaceId", WORKSPACE_ID)
                                    .get().await()
                                    .toObjects(FinanceLedgerEntry::class.java)
                            }.getOrDefault(emptyList())
                        }
                        val merchantsDef = async {
                            runCatching {
                                db.collection("bread_merchant_logs")
                                    .whereEqualTo("workspaceId", WORKSPACE_ID)
                                    .get().await()
                                    .toObjects(BreadMerchantLog::class.java)
                            }.getOrDefault(emptyList())
                        }
                        val inspectionsDef = async {
                            runCatching {
                                db.collection("inspection_reports")
                                    .whereEqualTo("workspaceId", WORKSPACE_ID)
                                    .get().await()
                                    .toObjects(InspectionReport::class.java)
                            }.getOrDefault(emptyList())
                        }
                        val coursesDef = async {
                            runCatching {
                                db.collection("course_inspection_reports")
                                    .whereEqualTo("workspaceId", WORKSPACE_ID)
                                    .get().await()
                                    .toObjects(CourseInspectionReport::class.java)
                            }.getOrDefault(emptyList())
                        }
                        val trainingsDef = async {
                            runCatching {
                                db.collection("training_reports")
                                    .whereEqualTo("workspaceId", WORKSPACE_ID)
                                    .get().await()
                                    .toObjects(TrainingReport::class.java)
                            }.getOrDefault(emptyList())
                        }

                        DeadlineReminderManager.evaluateAndNotifyReminders(
                            context = context,
                            settings = settingsDef.await(),
                            departments = deptsDef.await(),
                            monthlyPlans = plansDef.await(),
                            financeLedger = ledgerDef.await(),
                            breadMerchantLogs = merchantsDef.await(),
                            currentUserRole = savedRole,
                            inspectionReports = inspectionsDef.await(),
                            courseInspectionReports = coursesDef.await(),
                            trainingReports = trainingsDef.await()
                        )
                    }

                    if (needsAnnualSchedule) {
                        DeadlineReminderManager.evaluateAndNotifyAnnualPlanSchedule(
                            context = context,
                            annualDocuments = annualDocsDef.await(),
                            departments = deptsDef.await(),
                            currentUserRole = savedRole,
                            userServiceDepartment = userCtx.serviceDepartment,
                            userDepartment = userCtx.department
                        )
                    }
                }
            }
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "DeadlineReminderWorker check skipped (${authUser.uid}): ${e.message}")
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "DeadlineReminderWorker"
        private const val PERIODIC_WORK_NAME = "wku_deadline_reminders_periodic"
        private const val IMMEDIATE_WORK_NAME = "wku_deadline_reminders_immediate"

        /**
         * Schedules a durable WorkManager periodic check every 6 hours (runs offline against
         * Firestore local cache as well as online) so reminders fire reliably even when closed.
         */
        fun schedulePeriodic(context: Context) {
            runCatching {
                DeadlineReminderManager.ensureChannel(context.applicationContext)
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
                    .build()

                val periodicRequest = PeriodicWorkRequestBuilder<DeadlineReminderWorker>(
                    6, TimeUnit.HOURS,
                    30, TimeUnit.MINUTES
                )
                    .setConstraints(constraints)
                    .build()

                WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                    PERIODIC_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    periodicRequest
                )
            }.onFailure {
                Log.w(TAG, "Failed to schedule periodic WorkManager reminders", it)
            }
        }

        /**
         * Enqueues a one-time background WorkManager evaluation (e.g., on app launch or login).
         */
        fun enqueueImmediateCheck(context: Context) {
            runCatching {
                DeadlineReminderManager.ensureChannel(context.applicationContext)
                val oneTime = OneTimeWorkRequestBuilder<DeadlineReminderWorker>()
                    .setInitialDelay(4, TimeUnit.SECONDS)
                    .build()
                WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                    IMMEDIATE_WORK_NAME,
                    ExistingWorkPolicy.REPLACE,
                    oneTime
                )
            }.onFailure {
                Log.w(TAG, "Failed to enqueue immediate WorkManager reminder check", it)
            }
        }
    }
}
