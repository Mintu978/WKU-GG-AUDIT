package com.example.data.repository

import android.content.Context
import com.example.data.firestore.FirestoreProvider
import com.example.data.firestore.OperationType
import com.example.data.firestore.handleFirestoreError
import com.example.data.model.*
import com.example.data.offline.OfflineFormSyncManager
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FinanceBreadRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(FirestoreProvider.getInstance(context))

    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User must be signed in with Google.")

    private fun <T> observeWorkspaceCollection(
        collectionName: String,
        clazz: Class<T>
    ): Flow<List<T>> = flow {
        val uid = requireUid()
        val query = db.collection(collectionName)
            .whereEqualTo("workspaceId", WORKSPACE_ID)
        val cached = runCatching {
            query.get(Source.CACHE).await()
                .toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }.getOrNull()
        if (!cached.isNullOrEmpty()) {
            emit(cached)
        }
        emitAll(
            query
                .snapshots()
                .map { snap -> snap.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .distinctUntilChanged()
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, collectionName)
                    }
                    throw error
                }
        )
    }.flowOn(Dispatchers.Default)

    // --- FINANCE LEDGER & FIXED ASSETS ---

    fun observeFinanceLedger(): Flow<List<FinanceLedgerEntry>> =
        observeWorkspaceCollection("finance_ledger", FinanceLedgerEntry::class.java)

    fun observeFixedAssets(): Flow<List<FixedAsset>> =
        observeWorkspaceCollection("fixed_assets", FixedAsset::class.java)

    suspend fun addFinanceEntry(entry: FinanceLedgerEntry): Result<Unit> {
        var path = "finance_ledger"
        return try {
            val uid = requireUid()
            val docRef = db.collection("finance_ledger").document()
            path = docRef.path
            val safeEntryType = if (entry.entryType == "income") "income" else "expense"
            val safeCategory = entry.category.trim().ifBlank {
                if (safeEntryType == "income") "ሌላ ገቢ" else "ሌላ ወጪ"
            }.take(120)
            val safeDeptId = entry.departmentId.trim().ifBlank { "dept_finance_prop" }.take(80)
            val safeDeptName = entry.departmentName.trim().ifBlank { "ሒሳብና ንብረት ክፍል" }.take(160)
            val safeDesc = entry.description.trim().ifBlank { safeCategory }.take(500)
            val safeDate = entry.entryDate.trim().ifBlank {
                com.example.utils.EthiopianCalendarUtils.todayFormatted()
            }.take(40)
            val safeReceipt = com.example.utils.MediaAndExportUtils.capJoinedBase64Images(
                entry.receiptPhotoBase64,
                590_000
            )
            val payload = mutableMapOf<String, Any>(
                "workspaceId" to WORKSPACE_ID,
                "entryType" to safeEntryType,
                "category" to safeCategory,
                "departmentId" to safeDeptId,
                "departmentName" to safeDeptName,
                "description" to safeDesc,
                "amount" to entry.amount.coerceAtLeast(0.0),
                "entryDate" to safeDate,
                "minutesRef" to entry.minutesRef.trim().take(200),
                "unplannedFlag" to entry.unplannedFlag,
                "settledFlag" to entry.settledFlag,
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (safeReceipt.isNotBlank()) {
                payload["receiptPhotoBase64"] = safeReceipt
            }
            OfflineFormSyncManager.setDocument(
                db = db,
                collection = "finance_ledger",
                documentId = docRef.id,
                payload = payload,
                labelAmharic = "የፋይናንስ ገቢ/ወጪ መዝገብ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateFinanceEntry(entryId: String, entry: FinanceLedgerEntry): Result<Unit> {
        val path = "finance_ledger/$entryId"
        return try {
            requireUid()
            val safeEntryType = if (entry.entryType == "income") "income" else "expense"
            val safeCategory = entry.category.trim().ifBlank {
                if (safeEntryType == "income") "ሌላ ገቢ" else "ሌላ ወጪ"
            }.take(120)
            val safeDeptId = entry.departmentId.trim().ifBlank { "dept_finance_prop" }.take(80)
            val safeDeptName = entry.departmentName.trim().ifBlank { "ሒሳብና ንብረት ክፍል" }.take(160)
            val safeDesc = entry.description.trim().ifBlank { safeCategory }.take(500)
            val safeDate = entry.entryDate.trim().ifBlank {
                com.example.utils.EthiopianCalendarUtils.todayFormatted()
            }.take(40)
            val safeReceipt = com.example.utils.MediaAndExportUtils.capJoinedBase64Images(
                entry.receiptPhotoBase64,
                590_000
            )
            val updates = mutableMapOf<String, Any>(
                "entryType" to safeEntryType,
                "category" to safeCategory,
                "departmentId" to safeDeptId,
                "departmentName" to safeDeptName,
                "description" to safeDesc,
                "amount" to entry.amount.coerceAtLeast(0.0),
                "entryDate" to safeDate,
                "minutesRef" to entry.minutesRef.trim().take(200),
                "unplannedFlag" to (safeEntryType == "expense" && entry.unplannedFlag),
                "settledFlag" to entry.settledFlag,
                "receiptPhotoBase64" to safeReceipt,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            OfflineFormSyncManager.updateDocument(
                db = db,
                collection = "finance_ledger",
                documentId = entryId,
                updates = updates,
                labelAmharic = "የገቢ/ወጪ ደረሰኝ ማስተካከያ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateFinanceReceiptPhoto(entryId: String, photoBase64: String): Result<Unit> {
        val path = "finance_ledger/$entryId"
        return try {
            requireUid()
            val safeReceipt = com.example.utils.MediaAndExportUtils.capJoinedBase64Images(
                photoBase64,
                590_000
            )
            OfflineFormSyncManager.updateDocument(
                db = db,
                collection = "finance_ledger",
                documentId = entryId,
                updates = mapOf(
                    "receiptPhotoBase64" to safeReceipt,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                labelAmharic = "የገቢ/ወጪ ደረሰኝ ፎቶ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteFinanceEntry(entryId: String): Result<Unit> {
        val path = "finance_ledger/$entryId"
        return try {
            requireUid()
            OfflineFormSyncManager.deleteDocument(
                db = db,
                collection = "finance_ledger",
                documentId = entryId,
                labelAmharic = "የገቢ/ወጪ ደረሰኝ መሰረዝ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleLedgerSettled(entryId: String, settled: Boolean): Result<Unit> {
        val path = "finance_ledger/$entryId"
        return try {
            requireUid()
            OfflineFormSyncManager.updateDocument(
                db = db,
                collection = "finance_ledger",
                documentId = entryId,
                updates = mapOf(
                    "settledFlag" to settled,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                labelAmharic = "የወጪ ማወራረጃ ሁኔታ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addFixedAsset(asset: FixedAsset): Result<Unit> {
        var path = "fixed_assets"
        return try {
            val uid = requireUid()
            val docRef = db.collection("fixed_assets").document()
            path = docRef.path
            val payload = mutableMapOf<String, Any>(
                "workspaceId" to WORKSPACE_ID,
                "assetCode" to asset.assetCode.trim().take(60),
                "assetName" to asset.assetName.trim().take(200),
                "category" to asset.category.trim().take(100),
                "quantity" to asset.quantity.coerceAtLeast(0L),
                "condition" to asset.condition,
                "assignedDepartment" to asset.assignedDepartment.trim().take(160),
                "handoverSigned" to asset.handoverSigned,
                "trimesterCountDate" to asset.trimesterCountDate.trim().take(40),
                "yearEndCenterHandover" to asset.yearEndCenterHandover,
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (asset.notes.isNotBlank()) payload["notes"] = asset.notes.take(1000)
            OfflineFormSyncManager.setDocument(
                db = db,
                collection = "fixed_assets",
                documentId = docRef.id,
                payload = payload,
                labelAmharic = "የቋሚ ንብረት መዝገብ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateFixedAssetAudit(
        assetId: String,
        condition: String,
        handoverSigned: Boolean,
        trimesterCountDate: String,
        yearEndCenterHandover: Boolean
    ): Result<Unit> {
        val path = "fixed_assets/$assetId"
        return try {
            requireUid()
            OfflineFormSyncManager.updateDocument(
                db = db,
                collection = "fixed_assets",
                documentId = assetId,
                updates = mapOf(
                    "condition" to condition,
                    "handoverSigned" to handoverSigned,
                    "trimesterCountDate" to trimesterCountDate.trim().take(40),
                    "yearEndCenterHandover" to yearEndCenterHandover,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                labelAmharic = "የንብረት ቆጠራ ዝመና"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateFixedAssetFull(assetId: String, asset: FixedAsset): Result<Unit> {
        val path = "fixed_assets/$assetId"
        return try {
            requireUid()
            val validCondition = if (asset.condition in listOf("good", "needs_repair", "damaged", "missing")) {
                asset.condition
            } else {
                "good"
            }
            OfflineFormSyncManager.updateDocument(
                db = db,
                collection = "fixed_assets",
                documentId = assetId,
                updates = mapOf(
                    "assetCode" to asset.assetCode.trim().ifBlank { "WKU-AST" }.take(60),
                    "assetName" to asset.assetName.trim().take(200),
                    "category" to asset.category.trim().ifBlank { "ቋሚ ንብረት" }.take(100),
                    "quantity" to asset.quantity.coerceAtLeast(0L),
                    "condition" to validCondition,
                    "assignedDepartment" to asset.assignedDepartment.trim().ifBlank { "ሒሳብና ንብረት ክፍል" }.take(160),
                    "handoverSigned" to asset.handoverSigned,
                    "trimesterCountDate" to asset.trimesterCountDate.trim().take(40),
                    "yearEndCenterHandover" to asset.yearEndCenterHandover,
                    "notes" to asset.notes.trim().take(1000),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                labelAmharic = "ቋሚ ንብረት ማስተካከያ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteFixedAsset(assetId: String): Result<Unit> {
        val path = "fixed_assets/$assetId"
        return try {
            requireUid()
            OfflineFormSyncManager.deleteDocument(
                db = db,
                collection = "fixed_assets",
                documentId = assetId,
                labelAmharic = "ቋሚ ንብረት መሰረዝ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- FASTING BREAD TRACKER & MERCHANT CREDIT (DUBE) ---

    fun observeBreadDailyReports(): Flow<List<BreadDailyReport>> =
        observeWorkspaceCollection("bread_daily_reports", BreadDailyReport::class.java)

    fun observeBreadMerchantLogs(): Flow<List<BreadMerchantLog>> =
        observeWorkspaceCollection("bread_merchant_logs", BreadMerchantLog::class.java)

    fun observeBreadMerchantSheets(): Flow<List<BreadMerchantSheet>> =
        observeWorkspaceCollection("bread_merchant_sheets", BreadMerchantSheet::class.java)

    suspend fun addBreadDailyReport(report: BreadDailyReport): Result<String> {
        var path = "bread_daily_reports"
        return try {
            val uid = requireUid()
            val docRef = db.collection("bread_daily_reports").document()
            path = docRef.path
            val payload = mutableMapOf<String, Any>(
                "workspaceId" to WORKSPACE_ID,
                "reportDate" to report.reportDate.trim().take(40),
                "weekNumber" to report.weekNumber.coerceIn(1L, 20L),
                "monthLabel" to report.monthLabel.trim().take(60),
                "totalIssued" to report.totalIssued.coerceAtLeast(0L),
                "givenToNeedy" to report.givenToNeedy.coerceAtLeast(0L),
                "soldCount" to report.soldCount.coerceAtLeast(0L),
                "tierBreakdown" to report.tierBreakdown.trim().take(500),
                "totalRevenueBirr" to report.totalRevenueBirr.coerceAtLeast(0.0),
                "bankDepositedBirr" to report.bankDepositedBirr.coerceAtLeast(0.0),
                "auditorOnDuty" to report.auditorOnDuty.trim().take(120),
                "handoverConfirmed" to report.handoverConfirmed,
                "handoverReceiver" to report.handoverReceiver.trim().take(120),
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (report.depositSlipBase64.isNotBlank()) {
                payload["depositSlipBase64"] = com.example.utils.MediaAndExportUtils.capJoinedBase64Images(
                    report.depositSlipBase64,
                    590_000
                )
            }
            if (report.notes.isNotBlank()) payload["notes"] = report.notes.take(1000)
            OfflineFormSyncManager.setDocument(
                db = db,
                collection = "bread_daily_reports",
                documentId = docRef.id,
                payload = payload,
                labelAmharic = "የዕለቱ ዳቦ ሪፖርት"
            )
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateBreadDailyReport(reportId: String, report: BreadDailyReport): Result<Unit> {
        val path = "bread_daily_reports/$reportId"
        return try {
            requireUid()
            val payload = mutableMapOf<String, Any>(
                "reportDate" to report.reportDate.trim().ifBlank { "2019-06-01" }.take(40),
                "weekNumber" to report.weekNumber.coerceIn(1L, 20L),
                "monthLabel" to report.monthLabel.trim().ifBlank { "የካቲት" }.take(60),
                "totalIssued" to report.totalIssued.coerceAtLeast(0L),
                "givenToNeedy" to report.givenToNeedy.coerceAtLeast(0L),
                "soldCount" to report.soldCount.coerceAtLeast(0L),
                "tierBreakdown" to report.tierBreakdown.trim().take(500),
                "totalRevenueBirr" to report.totalRevenueBirr.coerceAtLeast(0.0),
                "bankDepositedBirr" to report.bankDepositedBirr.coerceAtLeast(0.0),
                "auditorOnDuty" to report.auditorOnDuty.trim().ifBlank { "[ኦዲተር ስም]" }.take(120),
                "notes" to report.notes.take(1000),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (report.depositSlipBase64.isNotBlank()) {
                payload["depositSlipBase64"] = com.example.utils.MediaAndExportUtils.capJoinedBase64Images(
                    report.depositSlipBase64,
                    590_000
                )
            }
            OfflineFormSyncManager.updateDocument(
                db = db,
                collection = "bread_daily_reports",
                documentId = reportId,
                updates = payload,
                labelAmharic = "የዕለቱ ዳቦ ቅጽ ማስተካከያ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteBreadDailyReport(reportId: String): Result<Unit> {
        val path = "bread_daily_reports/$reportId"
        return try {
            requireUid()
            OfflineFormSyncManager.deleteDocument(
                db = db,
                collection = "bread_daily_reports",
                documentId = reportId,
                labelAmharic = "የዕለቱ ዳቦ ቅጽ መሰረዝ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun confirmBreadShiftHandover(reportId: String, receiverName: String): Result<Unit> {
        val path = "bread_daily_reports/$reportId"
        return try {
            requireUid()
            OfflineFormSyncManager.updateDocument(
                db = db,
                collection = "bread_daily_reports",
                documentId = reportId,
                updates = mapOf(
                    "handoverConfirmed" to true,
                    "handoverReceiver" to receiverName.trim().take(120),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                labelAmharic = "የዳቦ ፈረቃ ርክክብ ማረጋገጫ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addBreadMerchantLog(log: BreadMerchantLog): Result<Unit> {
        var path = "bread_merchant_logs"
        return try {
            val uid = requireUid()
            val docRef = db.collection("bread_merchant_logs").document()
            path = docRef.path
            val effectiveUnpaid = if (log.settled) 0.0 else log.unpaidCreditToday.coerceAtLeast(0.0)
            val effectiveSettled = log.settled || effectiveUnpaid <= 0.0
            val payload = mapOf(
                "workspaceId" to WORKSPACE_ID,
                "dailyReportId" to log.dailyReportId.ifBlank { "standalone" }.take(128),
                "reportDate" to log.reportDate.trim().take(40),
                "merchantName" to log.merchantName.trim().take(120),
                "grade" to log.grade.trim().take(60),
                "breadCount" to log.breadCount.coerceAtLeast(0L),
                "breadBirr" to log.breadBirr.coerceAtLeast(0.0),
                "unpaidCreditToday" to effectiveUnpaid,
                "yesterdayCreditCollected" to log.yesterdayCreditCollected.coerceAtLeast(0.0),
                "settled" to effectiveSettled,
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            OfflineFormSyncManager.setDocument(
                db = db,
                collection = "bread_merchant_logs",
                documentId = docRef.id,
                payload = payload,
                labelAmharic = "የነጋዴ ዳቦ መዝገብ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateBreadMerchantLog(logId: String, log: BreadMerchantLog): Result<Unit> {
        val path = "bread_merchant_logs/$logId"
        return try {
            requireUid()
            val effectiveUnpaid = if (log.settled) 0.0 else log.unpaidCreditToday.coerceAtLeast(0.0)
            val effectiveSettled = log.settled || effectiveUnpaid <= 0.0
            OfflineFormSyncManager.updateDocument(
                db = db,
                collection = "bread_merchant_logs",
                documentId = logId,
                updates = mapOf(
                    "reportDate" to log.reportDate.trim().take(40),
                    "merchantName" to log.merchantName.trim().take(120),
                    "grade" to log.grade.trim().take(60),
                    "breadCount" to log.breadCount.coerceAtLeast(0L),
                    "breadBirr" to log.breadBirr.coerceAtLeast(0.0),
                    "unpaidCreditToday" to effectiveUnpaid,
                    "yesterdayCreditCollected" to log.yesterdayCreditCollected.coerceAtLeast(0.0),
                    "settled" to effectiveSettled,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                labelAmharic = "የነጋዴ መዝገብ ማስተካከያ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteBreadMerchantLog(logId: String): Result<Unit> {
        val path = "bread_merchant_logs/$logId"
        return try {
            requireUid()
            OfflineFormSyncManager.deleteDocument(
                db = db,
                collection = "bread_merchant_logs",
                documentId = logId,
                labelAmharic = "የነጋዴ መዝገብ መሰረዝ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun settleMerchantCredit(logId: String, collectedAmount: Double): Result<Unit> {
        val path = "bread_merchant_logs/$logId"
        return try {
            requireUid()
            OfflineFormSyncManager.updateDocument(
                db = db,
                collection = "bread_merchant_logs",
                documentId = logId,
                updates = mapOf(
                    "unpaidCreditToday" to 0.0,
                    "settled" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                labelAmharic = "የነጋዴ ዱቤ ማወራረጃ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveBreadMerchantSheet(sheet: BreadMerchantSheet): Result<String> {
        var path = "bread_merchant_sheets"
        return try {
            val uid = requireUid()
            val cleanedTitle = sheet.sheetTitle.trim().ifBlank { "${sheet.dateOne.trim()} – ${sheet.dateTwo.trim()}" }.take(160)
            val cleanedDateOne = sheet.dateOne.trim().ifBlank { "2019-06-01" }.take(40)
            val cleanedDateTwo = sheet.dateTwo.trim().ifBlank { "2019-06-02" }.take(40)
            val cleanedSavedBy = sheet.savedByName.trim().ifBlank { "WKU Auditor" }.take(120)

            if (sheet.id.isBlank()) {
                val docRef = db.collection("bread_merchant_sheets").document()
                path = docRef.path
                OfflineFormSyncManager.setDocument(
                    db = db,
                    collection = "bread_merchant_sheets",
                    documentId = docRef.id,
                    payload = mapOf(
                        "workspaceId" to WORKSPACE_ID,
                        "sheetTitle" to cleanedTitle,
                        "dateOne" to cleanedDateOne,
                        "dateTwo" to cleanedDateTwo,
                        "d1SoldBread" to sheet.d1SoldBread.trim().take(40),
                        "d2SoldBread" to sheet.d2SoldBread.trim().take(40),
                        "d1SoldBirr" to sheet.d1SoldBirr.trim().take(40),
                        "d2SoldBirr" to sheet.d2SoldBirr.trim().take(40),
                        "d1RemainingBirr" to sheet.d1RemainingBirr.trim().take(40),
                        "d2RemainingBirr" to sheet.d2RemainingBirr.trim().take(40),
                        "d1NetIncomeBirr" to sheet.d1NetIncomeBirr.trim().take(40),
                        "d2NetIncomeBirr" to sheet.d2NetIncomeBirr.trim().take(40),
                        "notes" to sheet.notes.trim().take(1000),
                        "savedByName" to cleanedSavedBy,
                        "createdBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    labelAmharic = "የነጋዴ ዱቤ ቅጽ"
                )
                Result.success(docRef.id)
            } else {
                path = "bread_merchant_sheets/${sheet.id}"
                OfflineFormSyncManager.updateDocument(
                    db = db,
                    collection = "bread_merchant_sheets",
                    documentId = sheet.id,
                    updates = mapOf(
                        "sheetTitle" to cleanedTitle,
                        "dateOne" to cleanedDateOne,
                        "dateTwo" to cleanedDateTwo,
                        "d1SoldBread" to sheet.d1SoldBread.trim().take(40),
                        "d2SoldBread" to sheet.d2SoldBread.trim().take(40),
                        "d1SoldBirr" to sheet.d1SoldBirr.trim().take(40),
                        "d2SoldBirr" to sheet.d2SoldBirr.trim().take(40),
                        "d1RemainingBirr" to sheet.d1RemainingBirr.trim().take(40),
                        "d2RemainingBirr" to sheet.d2RemainingBirr.trim().take(40),
                        "d1NetIncomeBirr" to sheet.d1NetIncomeBirr.trim().take(40),
                        "d2NetIncomeBirr" to sheet.d2NetIncomeBirr.trim().take(40),
                        "notes" to sheet.notes.trim().take(1000),
                        "savedByName" to cleanedSavedBy,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    labelAmharic = "የነጋዴ ዱቤ ቅጽ ማስተካከያ"
                )
                Result.success(sheet.id)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteBreadMerchantSheet(sheetId: String): Result<Unit> {
        val path = "bread_merchant_sheets/$sheetId"
        return try {
            requireUid()
            OfflineFormSyncManager.deleteDocument(
                db = db,
                collection = "bread_merchant_sheets",
                documentId = sheetId,
                labelAmharic = "የነጋዴ ዱቤ ቅጽ መሰረዝ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- TEAM ROSTERS, BROADCASTS & DYNAMIC FORMS ---

    fun observeTeamRosters(): Flow<List<TeamRosterMember>> =
        observeWorkspaceCollection("team_rosters", TeamRosterMember::class.java)
            .map { list -> list.sortedBy { it.sortOrder } }

    fun observeBroadcasts(): Flow<List<BroadcastNotice>> =
        observeWorkspaceCollection("broadcasts", BroadcastNotice::class.java)

    fun observeVisitorBroadcasts(): Flow<List<BroadcastNotice>> = flow {
        val uid = requireUid()
        emitAll(
            db.collection("broadcasts")
                .whereEqualTo("workspaceId", WORKSPACE_ID)
                .whereEqualTo("targetTeam", "visitor")
                .snapshots()
                .map { snap -> snap.toObjects(BroadcastNotice::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .distinctUntilChanged()
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, "broadcasts")
                    }
                    throw error
                }
        )
    }.flowOn(Dispatchers.Default)

    fun observeDynamicForms(): Flow<List<DynamicForm>> =
        observeWorkspaceCollection("dynamic_forms", DynamicForm::class.java)

    fun observeDynamicFormSubmissions(): Flow<List<DynamicFormSubmission>> =
        observeWorkspaceCollection("dynamic_form_submissions", DynamicFormSubmission::class.java)

    suspend fun saveTeamMember(member: TeamRosterMember): Result<Unit> {
        var path = "team_rosters"
        return try {
            val uid = requireUid()
            if (member.id.isBlank()) {
                val docRef = db.collection("team_rosters").document()
                path = docRef.path
                OfflineFormSyncManager.setDocument(
                    db = db,
                    collection = "team_rosters",
                    documentId = docRef.id,
                    payload = mapOf(
                        "workspaceId" to WORKSPACE_ID,
                        "section" to member.section,
                        "roleTitle" to member.roleTitle.trim().take(160),
                        "memberNamePlaceholder" to member.memberNamePlaceholder.trim().take(120),
                        "phone" to member.phone.trim().take(40),
                        "batchDepartment" to member.batchDepartment.trim().take(120),
                        "assignedDuties" to member.assignedDuties.trim().take(500),
                        "shiftDay" to member.shiftDay.trim().take(60),
                        "sortOrder" to member.sortOrder.coerceIn(0L, 500L),
                        "createdBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    labelAmharic = "የቡድን አባል ምዝገባ"
                )
            } else {
                path = "team_rosters/${member.id}"
                OfflineFormSyncManager.updateDocument(
                    db = db,
                    collection = "team_rosters",
                    documentId = member.id,
                    updates = mapOf(
                        "section" to member.section,
                        "roleTitle" to member.roleTitle.trim().take(160),
                        "memberNamePlaceholder" to member.memberNamePlaceholder.trim().take(120),
                        "phone" to member.phone.trim().take(40),
                        "batchDepartment" to member.batchDepartment.trim().take(120),
                        "assignedDuties" to member.assignedDuties.trim().take(500),
                        "shiftDay" to member.shiftDay.trim().take(60),
                        "sortOrder" to member.sortOrder.coerceIn(0L, 500L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    labelAmharic = "የቡድን አባል ማስተካከያ"
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Mirrors approved Sira Asfetsami & Maekel users into `team_rosters` (`exec_member_<uid>`)
     * so Executive and Maekel members can view their colleagues' roster cards without broadening
     * read access on the private `users` collection. Called exclusively by Owner.
     */
    suspend fun syncLeadershipUsersToTeamRosters(
        users: List<UserProfile>,
        existingRosters: List<TeamRosterMember>
    ) {
        val ownerUid = auth.currentUser?.uid ?: return
        val existingById = existingRosters.associateBy { it.id }
        val targetUsers = users.filter {
            it.status == UserStatuses.APPROVED &&
                (it.role == UserRoles.SIRA_ASFETSAMI || it.role == UserRoles.MAEKEL)
        }
        val expectedIds = mutableSetOf<String>()

        targetUsers.forEachIndexed { idx, user ->
            val docId = "exec_member_${user.uid.take(80)}"
            expectedIds.add(docId)
            val section = if (user.role == UserRoles.SIRA_ASFETSAMI) "sira_asfetsami" else "maekel"
            val name = user.displayName.trim().ifBlank { user.email.trim() }.take(120)
            val roleTitle = user.responsibility.trim().ifBlank {
                if (user.role == UserRoles.SIRA_ASFETSAMI) "የስራ አስፈጻሚ አባል" else "የማዕከል ተጠሪ"
            }.take(160)
            val groupLabel = user.serviceDepartment.trim().ifBlank {
                if (user.role == UserRoles.SIRA_ASFETSAMI) "የግቢ ጉባኤ ስራ አስፈጻሚ ቡድን" else "የወልቂጤ ማዕከል ተጠሪዎች"
            }.take(120)
            val phone = user.phone.trim().take(40)
            val duties = listOfNotNull(
                user.department.trim().takeIf { it.isNotBlank() },
                user.batch.trim().takeIf { it.isNotBlank() }?.let { "ባች፡ $it" }
            ).joinToString(" • ").take(500)
            val sortOrder = (400L + idx.toLong()).coerceIn(0L, 500L)

            val prev = existingById[docId]
            val unchanged = prev != null &&
                prev.section == section &&
                prev.memberNamePlaceholder == name &&
                prev.roleTitle == roleTitle &&
                prev.batchDepartment == groupLabel &&
                prev.phone == phone &&
                prev.assignedDuties == duties

            if (!unchanged) {
                runCatching {
                    if (prev == null) {
                        db.collection("team_rosters").document(docId).set(
                            mapOf(
                                "workspaceId" to WORKSPACE_ID,
                                "section" to section,
                                "roleTitle" to roleTitle,
                                "memberNamePlaceholder" to name,
                                "phone" to phone,
                                "batchDepartment" to groupLabel,
                                "assignedDuties" to duties,
                                "shiftDay" to "",
                                "sortOrder" to sortOrder,
                                "createdBy" to ownerUid,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    } else {
                        db.collection("team_rosters").document(docId).update(
                            mapOf(
                                "section" to section,
                                "roleTitle" to roleTitle,
                                "memberNamePlaceholder" to name,
                                "phone" to phone,
                                "batchDepartment" to groupLabel,
                                "assignedDuties" to duties,
                                "shiftDay" to "",
                                "sortOrder" to sortOrder,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
            }
        }

        // Remove stale mirrored executive/maekel roster docs for users who were demoted/rejected
        existingRosters
            .filter { it.id.startsWith("exec_member_") && it.id !in expectedIds }
            .forEach { stale ->
                runCatching {
                    db.collection("team_rosters").document(stale.id).delete().await()
                }
            }
    }

    suspend fun renameTeamGroup(memberIds: List<String>, newGroupTitle: String): Result<Unit> {
        val path = "team_rosters"
        return try {
            requireUid()
            val cleanedTitle = newGroupTitle.trim().take(120)
            if (cleanedTitle.isBlank() || memberIds.isEmpty()) return Result.success(Unit)
            val batch = db.batch()
            memberIds.forEach { id ->
                val ref = db.collection("team_rosters").document(id)
                batch.update(
                    ref,
                    mapOf(
                        "batchDepartment" to cleanedTitle,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun loadOfficialAuditGroups(isOwner: Boolean = false): Result<Unit> {
        val path = "team_rosters"
        return try {
            val uid = requireUid()
            val batch = db.batch()
            // Remove legacy generic placeholder roster slots only when Owner runs this (delete is Owner-only)
            val legacyIds = listOf(
                "roster_lead_1", "roster_lead_2", "roster_op_1",
                "roster_fin_1", "roster_bread_mon", "roster_bread_wed", "roster_bread_fri"
            )
            val existingSnap = db.collection("team_rosters")
                .whereEqualTo("workspaceId", WORKSPACE_ID)
                .get()
                .await()
            val existingIds = existingSnap.documents.map { it.id }.toSet()
            if (isOwner) {
                legacyIds.filter { it in existingIds }.forEach { id ->
                    batch.delete(db.collection("team_rosters").document(id))
                }
            }
            SeedData.initialTeamRosterSlots(uid).forEach { member ->
                val ref = db.collection("team_rosters").document(member.id)
                if (member.id !in existingIds) {
                    batch.set(
                        ref,
                        mapOf(
                            "workspaceId" to WORKSPACE_ID,
                            "section" to member.section,
                            "roleTitle" to member.roleTitle,
                            "memberNamePlaceholder" to member.memberNamePlaceholder,
                            "phone" to member.phone,
                            "batchDepartment" to member.batchDepartment,
                            "assignedDuties" to member.assignedDuties,
                            "shiftDay" to member.shiftDay,
                            "sortOrder" to member.sortOrder,
                            "createdBy" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTeamMember(memberId: String): Result<Unit> {
        val path = "team_rosters/$memberId"
        return try {
            requireUid()
            OfflineFormSyncManager.deleteDocument(
                db = db,
                collection = "team_rosters",
                documentId = memberId,
                labelAmharic = "የቡድን አባል መሰረዝ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun publishBroadcast(
        title: String,
        message: String,
        targetTeam: String,
        priority: String,
        attachmentLabel: String,
        authorName: String
    ): Result<Unit> {
        var path = "broadcasts"
        return try {
            val uid = requireUid()
            val docRef = db.collection("broadcasts").document()
            path = docRef.path
            val payload = mutableMapOf<String, Any>(
                "workspaceId" to WORKSPACE_ID,
                "title" to title.trim().take(200),
                "message" to message.trim().take(2000),
                "targetTeam" to targetTeam,
                "priority" to priority,
                "createdBy" to uid,
                "authorName" to authorName.trim().take(120).ifBlank { "Audit Admin" },
                "readByUids" to listOf(uid),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (attachmentLabel.isNotBlank()) payload["attachmentLabel"] = attachmentLabel.trim().take(160)
            OfflineFormSyncManager.setDocument(
                db = db,
                collection = "broadcasts",
                documentId = docRef.id,
                payload = payload,
                labelAmharic = "ማስታወቂያ መልጠፍ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun acknowledgeBroadcast(broadcastId: String, currentReadBy: List<String>): Result<Unit> {
        val path = "broadcasts/$broadcastId"
        return try {
            val uid = requireUid()
            if (uid in currentReadBy) return Result.success(Unit)
            val updated = (currentReadBy + uid).distinct().take(200)
            OfflineFormSyncManager.updateDocument(
                db = db,
                collection = "broadcasts",
                documentId = broadcastId,
                updates = mapOf(
                    "readByUids" to updated,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                labelAmharic = "ማስታወቂያ ማንበብ ማረጋገጫ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteBroadcast(broadcastId: String): Result<Unit> {
        val path = "broadcasts/$broadcastId"
        return try {
            requireUid()
            OfflineFormSyncManager.deleteDocument(
                db = db,
                collection = "broadcasts",
                documentId = broadcastId,
                labelAmharic = "ማስታወቂያ መሰረዝ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun createDynamicForm(
        title: String,
        description: String,
        targetModule: String,
        fields: List<String>
    ): Result<Unit> {
        var path = "dynamic_forms"
        return try {
            val uid = requireUid()
            val docRef = db.collection("dynamic_forms").document()
            path = docRef.path
            OfflineFormSyncManager.setDocument(
                db = db,
                collection = "dynamic_forms",
                documentId = docRef.id,
                payload = mapOf(
                    "workspaceId" to WORKSPACE_ID,
                    "title" to title.trim().take(200),
                    "description" to description.trim().take(1000),
                    "targetModule" to targetModule.trim().take(80),
                    "fields" to fields.take(50),
                    "active" to true,
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                labelAmharic = "አዲስ ተጨማሪ ቅጽ መፍጠር"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun submitDynamicFormResponse(
        formId: String,
        formTitle: String,
        answersSummary: String,
        submitterName: String
    ): Result<Unit> {
        var path = "dynamic_form_submissions"
        return try {
            val uid = requireUid()
            val docRef = db.collection("dynamic_form_submissions").document()
            path = docRef.path
            OfflineFormSyncManager.setDocument(
                db = db,
                collection = "dynamic_form_submissions",
                documentId = docRef.id,
                payload = mapOf(
                    "workspaceId" to WORKSPACE_ID,
                    "formId" to formId,
                    "formTitle" to formTitle.take(200),
                    "answers" to answersSummary.trim().take(5000),
                    "submittedBy" to uid,
                    "submitterName" to submitterName.trim().take(120).ifBlank { "Auditor" },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                labelAmharic = "የተጨማሪ ቅጽ መልስ ($formTitle)"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- OWNER-ONLY EDITABLE ADMIN CANDIDATES ---

    fun observeAdminCandidates(): Flow<List<AdminCandidate>> =
        observeWorkspaceCollection("admin_candidates", AdminCandidate::class.java)

    suspend fun saveAdminCandidate(candidate: AdminCandidate): Result<Unit> {
        var path = "admin_candidates"
        return try {
            val uid = requireUid()
            val cleanedName = candidate.fullName.trim().take(120)
            require(cleanedName.isNotEmpty()) { "Candidate full name is required" }
            val validRole = if (candidate.proposedRole in AdminCandidateRoles.ALL) {
                candidate.proposedRole
            } else {
                AdminCandidateRoles.ADMIN
            }
            val validStatus = if (candidate.status in AdminCandidateStatuses.ALL) {
                candidate.status
            } else {
                AdminCandidateStatuses.SHORTLISTED
            }
            if (candidate.id.isBlank()) {
                val docRef = db.collection("admin_candidates").document()
                path = docRef.path
                OfflineFormSyncManager.setDocument(
                    db = db,
                    collection = "admin_candidates",
                    documentId = docRef.id,
                    payload = mapOf(
                        "workspaceId" to WORKSPACE_ID,
                        "fullName" to cleanedName,
                        "email" to candidate.email.trim().take(200),
                        "phone" to candidate.phone.trim().take(40),
                        "department" to candidate.department.trim().take(160),
                        "proposedRole" to validRole,
                        "status" to validStatus,
                        "notes" to candidate.notes.trim().take(1000),
                        "createdBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    labelAmharic = "የአስተዳዳሪ ዕጩ ምዝገባ"
                )
            } else {
                path = "admin_candidates/${candidate.id}"
                OfflineFormSyncManager.updateDocument(
                    db = db,
                    collection = "admin_candidates",
                    documentId = candidate.id,
                    updates = mapOf(
                        "fullName" to cleanedName,
                        "email" to candidate.email.trim().take(200),
                        "phone" to candidate.phone.trim().take(40),
                        "department" to candidate.department.trim().take(160),
                        "proposedRole" to validRole,
                        "status" to validStatus,
                        "notes" to candidate.notes.trim().take(1000),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    labelAmharic = "የአስተዳዳሪ ዕጩ ማስተካከያ"
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAdminCandidate(candidateId: String): Result<Unit> {
        val path = "admin_candidates/$candidateId"
        return try {
            requireUid()
            OfflineFormSyncManager.deleteDocument(
                db = db,
                collection = "admin_candidates",
                documentId = candidateId,
                labelAmharic = "የአስተዳዳሪ ዕጩ መሰረዝ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- SPIRITUAL TEACHINGS (መንፈሳዊ ትምህርቶች) ---

    fun observeSpiritualTeachings(): Flow<List<SpiritualTeaching>> =
        observeWorkspaceCollection("spiritual_teachings", SpiritualTeaching::class.java)

    suspend fun createSpiritualTeaching(teaching: SpiritualTeaching): Result<Unit> {
        var path = "spiritual_teachings"
        return try {
            val uid = requireUid()
            val docRef = db.collection("spiritual_teachings").document()
            path = docRef.path
            val safeRole = if (teaching.authorRole == UserRoles.OWNER) UserRoles.OWNER else UserRoles.ADMIN
            val payload = mutableMapOf<String, Any>(
                "workspaceId" to WORKSPACE_ID,
                "title" to teaching.title.trim().take(200),
                "category" to teaching.category.trim().ifBlank { "ትምህርተ ሃይማኖት" }.take(80),
                "bodyText" to teaching.bodyText.trim().take(8000),
                "authorName" to teaching.authorName.trim().ifBlank { "WKU Audit Admin" }.take(120),
                "authorRole" to safeRole,
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (teaching.photoBase64.isNotBlank()) {
                payload["photoBase64"] = com.example.utils.MediaAndExportUtils.capJoinedBase64Images(
                    teaching.photoBase64,
                    590_000
                )
            }
            if (teaching.audioUrl.isNotBlank()) payload["audioUrl"] = teaching.audioUrl.trim().take(1000)
            if (teaching.audioBase64.isNotBlank()) payload["audioBase64"] = teaching.audioBase64.take(600000)
            if (teaching.audioLocalPath.isNotBlank()) payload["audioLocalPath"] = teaching.audioLocalPath.trim().take(400)
            if (teaching.audioFileName.isNotBlank()) payload["audioFileName"] = teaching.audioFileName.trim().take(160)
            if (teaching.audioFileSizeBytes > 0L) payload["audioFileSizeBytes"] = teaching.audioFileSizeBytes.coerceIn(0L, 52428800L)
            if (teaching.linkUrl.isNotBlank()) payload["linkUrl"] = teaching.linkUrl.trim().take(1000)
            if (teaching.linkLabel.isNotBlank()) payload["linkLabel"] = teaching.linkLabel.trim().take(160)
            OfflineFormSyncManager.setDocument(
                db = db,
                collection = "spiritual_teachings",
                documentId = docRef.id,
                payload = payload,
                labelAmharic = "መንፈሳዊ ትምህርት መልጠፍ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateSpiritualTeaching(teachingId: String, teaching: SpiritualTeaching): Result<Unit> {
        val path = "spiritual_teachings/$teachingId"
        return try {
            requireUid()
            val updates = mapOf<String, Any>(
                "title" to teaching.title.trim().take(200),
                "category" to teaching.category.trim().ifBlank { "ትምህርተ ሃይማኖት" }.take(80),
                "bodyText" to teaching.bodyText.trim().take(8000),
                "photoBase64" to com.example.utils.MediaAndExportUtils.capJoinedBase64Images(
                    teaching.photoBase64,
                    590_000
                ),
                "audioUrl" to teaching.audioUrl.trim().take(1000),
                "audioBase64" to teaching.audioBase64.take(600000),
                "audioLocalPath" to teaching.audioLocalPath.trim().take(400),
                "audioFileName" to teaching.audioFileName.trim().take(160),
                "audioFileSizeBytes" to teaching.audioFileSizeBytes.coerceIn(0L, 52428800L),
                "linkUrl" to teaching.linkUrl.trim().take(1000),
                "linkLabel" to teaching.linkLabel.trim().take(160),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            OfflineFormSyncManager.updateDocument(
                db = db,
                collection = "spiritual_teachings",
                documentId = teachingId,
                updates = updates,
                labelAmharic = "መንፈሳዊ ትምህርት ማስተካከያ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSpiritualTeaching(teachingId: String): Result<Unit> {
        val path = "spiritual_teachings/$teachingId"
        return try {
            requireUid()
            OfflineFormSyncManager.deleteDocument(
                db = db,
                collection = "spiritual_teachings",
                documentId = teachingId,
                labelAmharic = "መንፈሳዊ ትምህርት መሰረዝ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- DEVELOPMENT DEPARTMENT INVENTORY COUNT (የልማት ክፍል ንብረት ቆጠራ) ---

    fun observeDevelopmentAssets(): Flow<List<DevelopmentAsset>> =
        observeWorkspaceCollection("development_assets", DevelopmentAsset::class.java)
            .map { list -> list.sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L } }

    suspend fun addDevelopmentAsset(asset: DevelopmentAsset): Result<Unit> {
        var path = "development_assets"
        return try {
            val uid = requireUid()
            val docRef = db.collection("development_assets").document()
            path = docRef.path
            val balance = if (asset.currentBalanceQty > 0L) {
                asset.currentBalanceQty.coerceAtLeast(0L)
            } else {
                (asset.openingQty + asset.addedQty - asset.damagedOrDisposedQty).coerceAtLeast(0L)
            }
            val totalVal = if (asset.totalValueBirr > 0.0) {
                asset.totalValueBirr.coerceAtLeast(0.0)
            } else {
                (balance * asset.unitValueBirr).coerceAtLeast(0.0)
            }
            val validCondition = if (asset.condition in listOf("good", "needs_repair", "damaged", "missing")) {
                asset.condition
            } else "good"
            val validMonthlyStatus = if (asset.monthlyCheckStatus in listOf("pending", "verified", "issue_found")) {
                asset.monthlyCheckStatus
            } else "pending"
            val effectiveCustodian = asset.receiverName.trim().ifBlank { asset.custodian.trim() }

            val payload = mutableMapOf<String, Any>(
                "workspaceId" to WORKSPACE_ID,
                "departmentId" to asset.departmentId.trim().take(80),
                "departmentName" to asset.departmentName.trim().take(160),
                "trackingMonth" to asset.trackingMonth.trim().ifBlank { "መስከረም" }.take(40),
                "itemCode" to asset.itemCode.trim().ifBlank { "AST-${System.currentTimeMillis() % 10000}" }.take(60),
                "itemName" to asset.itemName.trim().take(200),
                "category" to asset.category.trim().ifBlank { "ቋሚ ንብረት" }.take(120),
                "factoryNumber" to asset.factoryNumber.trim().take(80),
                "registrationNumber" to asset.registrationNumber.trim().take(80),
                "unit" to asset.unit.trim().ifBlank { "ቁጥር" }.take(40),
                "openingQty" to asset.openingQty.coerceAtLeast(0L),
                "addedQty" to asset.addedQty.coerceAtLeast(0L),
                "damagedOrDisposedQty" to asset.damagedOrDisposedQty.coerceAtLeast(0L),
                "currentBalanceQty" to balance,
                "unitValueBirr" to asset.unitValueBirr.coerceAtLeast(0.0),
                "totalValueBirr" to totalVal,
                "custodian" to effectiveCustodian.take(160),
                "receiverName" to effectiveCustodian.take(160),
                "giverName" to asset.giverName.trim().take(160),
                "giverDepartment" to asset.giverDepartment.trim().take(160),
                "jobPosition" to asset.jobPosition.trim().take(120),
                "storeOffice" to asset.storeOffice.trim().take(160),
                "receiverSignature" to asset.receiverSignature.trim().take(120),
                "giverSignature" to asset.giverSignature.trim().take(120),
                "observerOne" to asset.observerOne.trim().take(160),
                "observerTwo" to asset.observerTwo.trim().take(160),
                "condition" to validCondition,
                "countDate" to asset.countDate.trim().take(40),
                "handoverSigned" to asset.handoverSigned,
                "monthlyCheckStatus" to validMonthlyStatus,
                "monthlyCheckNotes" to asset.monthlyCheckNotes.trim().take(500),
                "monthlyCheckedDate" to asset.monthlyCheckedDate.trim().take(40),
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (asset.notes.isNotBlank()) payload["notes"] = asset.notes.trim().take(1000)
            OfflineFormSyncManager.setDocument(
                db = db,
                collection = "development_assets",
                documentId = docRef.id,
                payload = payload,
                labelAmharic = "የንብረት ቆጠራ ቅጽ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateDevelopmentAsset(assetId: String, asset: DevelopmentAsset): Result<Unit> {
        val path = "development_assets/$assetId"
        return try {
            requireUid()
            val balance = if (asset.currentBalanceQty > 0L) {
                asset.currentBalanceQty.coerceAtLeast(0L)
            } else {
                (asset.openingQty + asset.addedQty - asset.damagedOrDisposedQty).coerceAtLeast(0L)
            }
            val totalVal = if (asset.totalValueBirr > 0.0) {
                asset.totalValueBirr.coerceAtLeast(0.0)
            } else {
                (balance * asset.unitValueBirr).coerceAtLeast(0.0)
            }
            val validCondition = if (asset.condition in listOf("good", "needs_repair", "damaged", "missing")) {
                asset.condition
            } else "good"
            val validMonthlyStatus = if (asset.monthlyCheckStatus in listOf("pending", "verified", "issue_found")) {
                asset.monthlyCheckStatus
            } else "pending"
            val effectiveCustodian = asset.receiverName.trim().ifBlank { asset.custodian.trim() }

            OfflineFormSyncManager.updateDocument(
                db = db,
                collection = "development_assets",
                documentId = assetId,
                updates = mapOf(
                    "departmentId" to asset.departmentId.trim().take(80),
                    "departmentName" to asset.departmentName.trim().take(160),
                    "trackingMonth" to asset.trackingMonth.trim().ifBlank { "መስከረም" }.take(40),
                    "itemCode" to asset.itemCode.trim().ifBlank { "AST-01" }.take(60),
                    "itemName" to asset.itemName.trim().take(200),
                    "category" to asset.category.trim().ifBlank { "ቋሚ ንብረት" }.take(120),
                    "factoryNumber" to asset.factoryNumber.trim().take(80),
                    "registrationNumber" to asset.registrationNumber.trim().take(80),
                    "unit" to asset.unit.trim().ifBlank { "ቁጥር" }.take(40),
                    "openingQty" to asset.openingQty.coerceAtLeast(0L),
                    "addedQty" to asset.addedQty.coerceAtLeast(0L),
                    "damagedOrDisposedQty" to asset.damagedOrDisposedQty.coerceAtLeast(0L),
                    "currentBalanceQty" to balance,
                    "unitValueBirr" to asset.unitValueBirr.coerceAtLeast(0.0),
                    "totalValueBirr" to totalVal,
                    "custodian" to effectiveCustodian.take(160),
                    "receiverName" to effectiveCustodian.take(160),
                    "giverName" to asset.giverName.trim().take(160),
                    "giverDepartment" to asset.giverDepartment.trim().take(160),
                    "jobPosition" to asset.jobPosition.trim().take(120),
                    "storeOffice" to asset.storeOffice.trim().take(160),
                    "receiverSignature" to asset.receiverSignature.trim().take(120),
                    "giverSignature" to asset.giverSignature.trim().take(120),
                    "observerOne" to asset.observerOne.trim().take(160),
                    "observerTwo" to asset.observerTwo.trim().take(160),
                    "condition" to validCondition,
                    "countDate" to asset.countDate.trim().take(40),
                    "handoverSigned" to asset.handoverSigned,
                    "monthlyCheckStatus" to validMonthlyStatus,
                    "monthlyCheckNotes" to asset.monthlyCheckNotes.trim().take(500),
                    "monthlyCheckedDate" to asset.monthlyCheckedDate.trim().take(40),
                    "notes" to asset.notes.trim().take(1000),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                labelAmharic = "የንብረት ቆጠራ ማስተካከያ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteDevelopmentAsset(assetId: String): Result<Unit> {
        val path = "development_assets/$assetId"
        return try {
            requireUid()
            OfflineFormSyncManager.deleteDocument(
                db = db,
                collection = "development_assets",
                documentId = assetId,
                labelAmharic = "የንብረት ቆጠራ መሰረዝ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- EXECUTIVE & CENTER GROUP CHAT (ስራ አስፈጻሚ & ማዕከል ቻት) ---

    fun observeGroupChatMessages(channel: String?): Flow<List<GroupChatMessage>> {
        if (channel != null) {
            return observeGroupChatChannel(channel)
        }
        return combine(
            observeGroupChatChannel(ChatChannels.SIRA_ASFETSAMI),
            observeGroupChatChannel(ChatChannels.MAEKEL_GROUP)
        ) { execMessages, maekelMessages ->
            (execMessages + maekelMessages)
                .distinctBy { it.id }
                .sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
        }.distinctUntilChanged()
    }

    private fun observeGroupChatChannel(channel: String): Flow<List<GroupChatMessage>> = flow {
        val uid = requireUid()
        val query = db.collection("group_chat_messages")
            .whereEqualTo("workspaceId", WORKSPACE_ID)
            .whereEqualTo("channel", channel)
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(GroupChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .distinctUntilChanged()
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, "group_chat_messages/$channel")
                    }
                    throw error
                }
        )
    }.flowOn(Dispatchers.Default)

    suspend fun sendGroupChatMessage(msg: GroupChatMessage): Result<Unit> {
        var path = "group_chat_messages"
        return try {
            val uid = requireUid()
            val docRef = db.collection("group_chat_messages").document()
            path = docRef.path
            val safeChannel = if (msg.channel in listOf(ChatChannels.SIRA_ASFETSAMI, ChatChannels.MAEKEL_GROUP)) {
                msg.channel
            } else ChatChannels.SIRA_ASFETSAMI
            val safeType = if (msg.messageType in listOf("text", "photo", "audio", "file")) {
                msg.messageType
            } else "text"
            val safeRole = if (msg.senderRole in listOf(
                    UserRoles.OWNER,
                    UserRoles.ADMIN,
                    UserRoles.AUDITOR,
                    UserRoles.SIRA_ASFETSAMI,
                    UserRoles.MAEKEL
                )
            ) {
                msg.senderRole
            } else UserRoles.SIRA_ASFETSAMI
            val payload = mutableMapOf<String, Any>(
                "workspaceId" to WORKSPACE_ID,
                "channel" to safeChannel,
                "messageType" to safeType,
                "senderUid" to uid,
                "senderName" to msg.senderName.trim().ifBlank { "Member" }.take(120),
                "senderRole" to safeRole,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (msg.text.isNotBlank()) payload["text"] = msg.text.trim().take(4000)
            if (msg.attachmentName.isNotBlank()) payload["attachmentName"] = msg.attachmentName.trim().take(200)
            if (msg.attachmentMimeType.isNotBlank()) payload["attachmentMimeType"] = msg.attachmentMimeType.trim().take(120)
            if (msg.attachmentBase64.isNotBlank()) payload["attachmentBase64"] = msg.attachmentBase64.take(600000)
            if (msg.attachmentLocalPath.isNotBlank()) payload["attachmentLocalPath"] = msg.attachmentLocalPath.trim().take(400)
            if (msg.attachmentUrl.isNotBlank()) payload["attachmentUrl"] = msg.attachmentUrl.trim().take(1000)
            if (msg.attachmentSizeBytes > 0L) payload["attachmentSizeBytes"] = msg.attachmentSizeBytes.coerceIn(0L, 52428800L)
            OfflineFormSyncManager.setDocument(
                db = db,
                collection = "group_chat_messages",
                documentId = docRef.id,
                payload = payload,
                labelAmharic = "የቡድን ውይይት መልዕክት"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteGroupChatMessage(messageId: String): Result<Unit> {
        val path = "group_chat_messages/$messageId"
        return try {
            requireUid()
            OfflineFormSyncManager.deleteDocument(
                db = db,
                collection = "group_chat_messages",
                documentId = messageId,
                labelAmharic = "የውይይት መልዕክት መሰረዝ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}

