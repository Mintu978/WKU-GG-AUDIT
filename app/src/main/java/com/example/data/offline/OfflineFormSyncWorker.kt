package com.example.data.offline

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.firestore.FirebaseBootstrapFlags
import com.example.data.firestore.FirestoreProvider
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import java.util.concurrent.TimeUnit

/**
 * Constraint-driven WorkManager worker (`NetworkType.CONNECTED`) that automatically uploads
 * offline-cached form writes whenever internet connectivity is restored — even if the user
 * closed or backgrounded the app immediately after saving offline.
 */
class OfflineFormSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        OfflineFormSyncManager.init(ctx)
        OfflineFormSyncManager.ensureQueueLoadedSync(ctx)

        if (OfflineFormSyncManager.pendingCount.value <= 0) {
            return Result.success()
        }

        val firebaseReady = runCatching {
            if (FirebaseApp.getApps(ctx).isEmpty()) {
                FirebaseApp.initializeApp(ctx)
            }
            FirebaseApp.getApps(ctx).isNotEmpty()
        }.getOrDefault(false)

        if (!firebaseReady) {
            return if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
        }

        val currentUser = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()
        if (currentUser == null) {
            // Keep pending items safely on disk until a signed-in user opens/logs back in.
            return Result.success()
        }

        return try {
            val db = FirestoreProvider.getInstance(ctx).also {
                FirebaseBootstrapFlags.firestoreWarmedUp.set(true)
            }
            OfflineFormSyncManager.syncPendingNow(db, manualTrigger = false)
            if (OfflineFormSyncManager.pendingCount.value > 0 && runAttemptCount < MAX_ATTEMPTS) {
                Result.retry()
            } else {
                Result.success()
            }
        } catch (e: Exception) {
            Log.w(TAG, "OfflineFormSyncWorker failed; scheduling retry", e)
            if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val TAG = "OfflineFormSyncWorker"
        private const val UNIQUE_WORK_NAME = "wku_offline_cache_auto_sync"
        private const val MAX_ATTEMPTS = 8

        fun enqueue(context: Context) {
            runCatching {
                val appCtx = context.applicationContext
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
                val request = OneTimeWorkRequestBuilder<OfflineFormSyncWorker>()
                    .setConstraints(constraints)
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 20, TimeUnit.SECONDS)
                    .build()
                WorkManager.getInstance(appCtx).enqueueUniqueWork(
                    UNIQUE_WORK_NAME,
                    ExistingWorkPolicy.KEEP,
                    request
                )
            }.onFailure { err ->
                Log.w(TAG, "Unable to enqueue OfflineFormSyncWorker", err)
            }
        }

        fun cancel(context: Context) {
            runCatching {
                WorkManager.getInstance(context.applicationContext)
                    .cancelUniqueWork(UNIQUE_WORK_NAME)
            }
        }

        fun enqueueIfPending(context: Context) {
            val appCtx = context.applicationContext
            OfflineFormSyncManager.ensureQueueLoadedSync(appCtx)
            if (OfflineFormSyncManager.pendingCount.value > 0) {
                enqueue(appCtx)
            } else {
                cancel(appCtx)
            }
        }
    }
}
