package com.example.data.offline

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.util.Log
import com.example.data.firestore.FirestoreProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

enum class OfflineWriteOutcome {
    SYNCED_NOW,
    CACHED_OFFLINE
}

data class QueuedFirestoreWrite(
    val id: String,
    val collection: String,
    val documentId: String,
    val operation: String, // "SET", "SET_MERGE", "UPDATE", "DELETE"
    val payloadJson: String,
    val labelAmharic: String,
    val createdAtMillis: Long,
    val retryCount: Int = 0,
    val lastError: String = ""
)

/**
 * Silent, durable offline write cache & automatic background sync engine for ALL app forms.
 *
 * - Runs completely in the background without any visible upload banner.
 * - Uses SHA-256 semantic payload fingerprinting (ignoring volatile timestamps/IDs) persisted
 *   on disk so redundant offline writes whose content is already queued or already uploaded
 *   to Firestore are silently ignored instead of uploaded twice.
 */
object OfflineFormSyncManager {

    private const val TAG = "OfflineFormSync"
    private const val QUEUE_FILE_NAME = "wku_offline_write_queue.json"
    private const val UPLOADED_FPS_FILE_NAME = "wku_offline_uploaded_fps.json"
    private const val FAST_ACK_TIMEOUT_MS = 1_600L
    private const val LARGE_MEDIA_ACK_TIMEOUT_MS = 350L
    private const val LARGE_MEDIA_CHAR_THRESHOLD = 12_000
    private const val LARGE_STRING_FP_THRESHOLD = 2_048
    private const val MAX_ITEM_AGE_MS = 7L * 24L * 60L * 60L * 1000L // 7 days
    private const val MAX_UPLOADED_FINGERPRINTS = 300
    private const val SERVER_TIMESTAMP_SENTINEL = "__WKU_SERVER_TIMESTAMP__"

    private const val AUTO_SYNC_COOLDOWN_MS = 6_000L

    private val VOLATILE_KEYS = setOf(
        "id",
        "createdAt",
        "updatedAt",
        "timestamp",
        "submittedAt",
        "lastModifiedAt"
    )

    private val initialized = AtomicBoolean(false)
    private val syncMutex = Mutex()
    private val queueLock = Any()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var lastAutoSyncEpochMs: Long = 0L

    // Semantic fingerprint -> uploaded epoch millis (protected by queueLock)
    private val uploadedFingerprints = LinkedHashMap<String, Long>()
    private var fingerprintsLoaded = false

    private val _isOnline = MutableStateFlow(true)
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _pendingWrites = MutableStateFlow<List<QueuedFirestoreWrite>>(emptyList())
    val pendingWrites: StateFlow<List<QueuedFirestoreWrite>> = _pendingWrites.asStateFlow()

    private val _pendingCount = MutableStateFlow(0)
    val pendingCount: StateFlow<Int> = _pendingCount.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _syncEvents = MutableSharedFlow<String>(extraBufferCapacity = 12)
    val syncEvents: SharedFlow<String> = _syncEvents.asSharedFlow()

    @Volatile
    private var lastWriteCachedFlag: Boolean = false

    fun consumeLastWriteWasCached(): Boolean {
        val wasCached = lastWriteCachedFlag
        lastWriteCachedFlag = false
        return wasCached
    }

    fun ensureQueueLoadedSync(context: Context) {
        loadQueueFromDisk(context.applicationContext)
    }

    fun init(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        if (!initialized.compareAndSet(false, true)) {
            return
        }
        scope.launch {
            loadQueueFromDisk(ctx)
            refreshNetworkState(ctx)
            registerNetworkCallback(ctx)
            if (_pendingWrites.value.isNotEmpty()) {
                if (_isOnline.value && isUserSignedIn()) {
                    triggerAutoSync()
                } else {
                    OfflineFormSyncWorker.enqueue(ctx)
                }
            } else {
                OfflineFormSyncWorker.cancel(ctx)
            }
        }
    }

    private fun isUserSignedIn(): Boolean = runCatching {
        FirebaseAuth.getInstance().currentUser != null
    }.getOrDefault(false)

    fun isCurrentlyOnline(): Boolean {
        val ctx = appContext ?: return _isOnline.value
        val online = checkActiveNetwork(ctx)
        _isOnline.value = online
        return online
    }

    private fun refreshNetworkState(context: Context) {
        _isOnline.value = checkActiveNetwork(context)
    }

    private fun checkActiveNetwork(context: Context): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }.getOrElse {
            runCatching {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                val active = cm?.activeNetwork ?: return false
                val caps = cm.getNetworkCapabilities(active) ?: return false
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            }.getOrDefault(false)
        }
    }

    private fun registerNetworkCallback(context: Context) {
        runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(request, object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    scope.launch {
                        // Brief settle delay allows Android ConnectivityService to finish DNS/HTTP validation
                        delay(1_200L)
                        val wasOnline = _isOnline.value
                        refreshNetworkState(context)
                        if (_isOnline.value && !wasOnline && _pendingWrites.value.isNotEmpty()) {
                            if (isUserSignedIn()) {
                                triggerAutoSync()
                            } else {
                                OfflineFormSyncWorker.enqueue(context)
                            }
                        }
                    }
                }

                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    val hasNet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                    val transitionedOnline = hasNet && !_isOnline.value
                    _isOnline.value = hasNet
                    if (transitionedOnline && _pendingWrites.value.isNotEmpty()) {
                        if (isUserSignedIn()) {
                            triggerAutoSync()
                        } else {
                            OfflineFormSyncWorker.enqueue(context)
                        }
                    }
                }

                override fun onLost(network: Network) {
                    refreshNetworkState(context)
                }
            })
        }
    }

    fun triggerAutoSync(manualTrigger: Boolean = false) {
        val ctx = appContext ?: return
        if (!manualTrigger) {
            if (_pendingWrites.value.isEmpty() || _isSyncing.value) return
            val now = System.currentTimeMillis()
            if (now - lastAutoSyncEpochMs < AUTO_SYNC_COOLDOWN_MS) return
            lastAutoSyncEpochMs = now
        }
        scope.launch {
            runCatching {
                val db = FirestoreProvider.getInstance(ctx)
                syncPendingNow(db, manualTrigger = manualTrigger)
            }.onFailure { err ->
                Log.w(TAG, "triggerAutoSync failed", err)
            }
        }
    }

    fun removePendingWrite(id: String) {
        val ctx = appContext ?: return
        synchronized(queueLock) {
            val updated = _pendingWrites.value.filterNot { it.id == id }
            _pendingWrites.value = updated
            _pendingCount.value = updated.size
            persistQueueToDiskLocked(ctx, updated)
            if (updated.isEmpty()) OfflineFormSyncWorker.cancel(ctx)
        }
    }

    fun clearAllPendingWrites() {
        val ctx = appContext ?: return
        synchronized(queueLock) {
            _pendingWrites.value = emptyList()
            _pendingCount.value = 0
            persistQueueToDiskLocked(ctx, emptyList())
            OfflineFormSyncWorker.cancel(ctx)
        }
    }

    suspend fun setDocument(
        db: FirebaseFirestore,
        collection: String,
        documentId: String,
        payload: Map<String, Any>,
        labelAmharic: String,
        merge: Boolean = false
    ): OfflineWriteOutcome {
        return executeOrQueue(
            db = db,
            collection = collection,
            documentId = documentId,
            operation = if (merge) "SET_MERGE" else "SET",
            payload = payload,
            labelAmharic = labelAmharic
        )
    }

    suspend fun updateDocument(
        db: FirebaseFirestore,
        collection: String,
        documentId: String,
        updates: Map<String, Any>,
        labelAmharic: String
    ): OfflineWriteOutcome {
        return executeOrQueue(
            db = db,
            collection = collection,
            documentId = documentId,
            operation = "UPDATE",
            payload = updates,
            labelAmharic = labelAmharic
        )
    }

    suspend fun deleteDocument(
        db: FirebaseFirestore,
        collection: String,
        documentId: String,
        labelAmharic: String
    ): OfflineWriteOutcome {
        return executeOrQueue(
            db = db,
            collection = collection,
            documentId = documentId,
            operation = "DELETE",
            payload = emptyMap(),
            labelAmharic = labelAmharic
        )
    }

    private fun estimatePayloadChars(payload: Map<String, Any>): Int {
        var total = 0
        for ((k, v) in payload) {
            total += k.length
            total += when (v) {
                is String -> v.length
                is List<*> -> v.sumOf { (it as? String)?.length ?: 16 }
                is Map<*, *> -> v.size * 32
                else -> 16
            }
        }
        return total
    }

    private fun startDirectFirestoreWrite(
        db: FirebaseFirestore,
        collection: String,
        documentId: String,
        operation: String,
        payload: Map<String, Any>
    ): com.google.android.gms.tasks.Task<Void> {
        val docRef = db.collection(collection).document(documentId)
        return when (operation) {
            "SET" -> docRef.set(payload)
            "SET_MERGE" -> docRef.set(payload, SetOptions.merge())
            "UPDATE" -> docRef.update(payload)
            "DELETE" -> docRef.delete()
            else -> docRef.set(payload)
        }
    }

    private fun isNetworkException(e: Throwable): Boolean {
        val fsErr = generateSequence(e) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        return (fsErr != null && fsErr.code in setOf(
            FirebaseFirestoreException.Code.UNAVAILABLE,
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
            FirebaseFirestoreException.Code.ABORTED,
            FirebaseFirestoreException.Code.UNKNOWN
        )) || !isCurrentlyOnline()
    }

    private fun recordFingerprintAsync(
        collection: String,
        documentId: String,
        operation: String,
        payload: Map<String, Any>
    ) {
        val ctx = appContext ?: return
        scope.launch {
            runCatching {
                val fp = computeSemanticFingerprintFromMap(collection, documentId, operation, payload)
                synchronized(queueLock) {
                    ensureFingerprintsLoadedLocked(ctx)
                    recordUploadedFingerprintLocked(ctx, fp, System.currentTimeMillis())
                }
            }
        }
    }

    private suspend fun executeOrQueue(
        db: FirebaseFirestore,
        collection: String,
        documentId: String,
        operation: String,
        payload: Map<String, Any>,
        labelAmharic: String
    ): OfflineWriteOutcome {
        val online = isCurrentlyOnline()
        if (!online) {
            scope.launch {
                enqueueWrite(collection, documentId, operation, payload, labelAmharic)
            }
            lastWriteCachedFlag = true
            return OfflineWriteOutcome.CACHED_OFFLINE
        }

        val estimatedChars = estimatePayloadChars(payload)
        val fastAckTimeout = if (estimatedChars >= LARGE_MEDIA_CHAR_THRESHOLD) {
            LARGE_MEDIA_ACK_TIMEOUT_MS
        } else {
            FAST_ACK_TIMEOUT_MS
        }

        // Firestore commits to its persistent local SQLite cache in <5ms and updates all
        // live snapshots() listeners immediately while streaming the write to the server.
        val writeTask = startDirectFirestoreWrite(db, collection, documentId, operation, payload)

        return try {
            withTimeout(fastAckTimeout) {
                writeTask.await()
            }
            recordFingerprintAsync(collection, documentId, operation, payload)
            lastWriteCachedFlag = false
            OfflineWriteOutcome.SYNCED_NOW
        } catch (_: TimeoutCancellationException) {
            // The write is already persisted locally in Firestore's SQLite cache and actively
            // uploading over gRPC. Do NOT stall the UI or double-upload; observe this same task
            // in the background and only fall back to the disk queue if it actually fails.
            scope.launch {
                try {
                    writeTask.await()
                    recordFingerprintAsync(collection, documentId, operation, payload)
                } catch (bgErr: Exception) {
                    if (isNetworkException(bgErr)) {
                        Log.w(TAG, "Background upload interrupted for $collection/$documentId; caching offline.", bgErr)
                        enqueueWrite(collection, documentId, operation, payload, labelAmharic)
                    } else {
                        Log.w(TAG, "Background upload failed permanently for $collection/$documentId", bgErr)
                    }
                }
            }
            lastWriteCachedFlag = false
            OfflineWriteOutcome.SYNCED_NOW
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isNetworkException(e)) {
                Log.w(TAG, "Network failure during write to $collection/$documentId; caching offline.", e)
                scope.launch {
                    enqueueWrite(collection, documentId, operation, payload, labelAmharic)
                }
                lastWriteCachedFlag = true
                OfflineWriteOutcome.CACHED_OFFLINE
            } else {
                lastWriteCachedFlag = false
                throw e
            }
        }
    }

    private fun mergeTypedJsonObjects(baseJson: String, overlay: Map<String, Any>): String {
        val merged = runCatching { JSONObject(baseJson) }.getOrElse { JSONObject() }
        val overlayObj = encodeTypedPayload(overlay)
        val keys = overlayObj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            merged.put(k, overlayObj.opt(k))
        }
        return merged.toString()
    }

    private fun enqueueWrite(
        collection: String,
        documentId: String,
        operation: String,
        payload: Map<String, Any>,
        labelAmharic: String
    ) {
        val ctx = appContext ?: return
        if (collection.isBlank() || documentId.isBlank()) return
        val now = System.currentTimeMillis()
        val candidateFp = computeSemanticFingerprintFromMap(collection, documentId, operation, payload)

        synchronized(queueLock) {
            ensureFingerprintsLoadedLocked(ctx)
            // Ignore silently if this exact content was already uploaded to Firestore
            if (isAlreadyUploadedLocked(candidateFp, now)) {
                Log.d(TAG, "Ignoring already-uploaded offline write for $collection/$documentId")
                return
            }

            val current = _pendingWrites.value
            // Ignore silently if an identical semantic payload is already waiting in the queue
            val duplicateQueued = current.any { existing ->
                computeSemanticFingerprint(
                    existing.collection,
                    existing.documentId,
                    existing.operation,
                    existing.payloadJson
                ) == candidateFp
            }
            if (duplicateQueued) {
                Log.d(TAG, "Ignoring duplicate queued offline write for $collection/$documentId")
                return
            }

            val existingSameDoc = current.lastOrNull {
                it.collection == collection && it.documentId == documentId
            }
            val withoutSameDoc = current.filterNot {
                it.collection == collection && it.documentId == documentId
            }

            val encodedJson by lazy { encodeTypedPayload(payload).toString() }

            // Coalesce operations for the same document so redundant writes are eliminated:
            // - SET + DELETE -> drop both (doc was never created on server)
            // - SET/SET_MERGE + UPDATE -> single merged SET/SET_MERGE
            // - UPDATE + UPDATE -> single merged UPDATE
            // - Any + SET -> latest SET
            // - UPDATE + DELETE -> single DELETE
            val coalescedItem: QueuedFirestoreWrite? = when {
                existingSameDoc == null -> QueuedFirestoreWrite(
                    id = UUID.randomUUID().toString(),
                    collection = collection,
                    documentId = documentId,
                    operation = operation,
                    payloadJson = encodedJson,
                    labelAmharic = labelAmharic,
                    createdAtMillis = now
                )
                operation == "DELETE" && existingSameDoc.operation == "SET" -> null
                operation == "UPDATE" && (existingSameDoc.operation == "SET" || existingSameDoc.operation == "SET_MERGE") ->
                    existingSameDoc.copy(
                        payloadJson = mergeTypedJsonObjects(existingSameDoc.payloadJson, payload),
                        labelAmharic = labelAmharic.ifBlank { existingSameDoc.labelAmharic },
                        createdAtMillis = now,
                        retryCount = 0,
                        lastError = ""
                    )
                operation == "UPDATE" && existingSameDoc.operation == "UPDATE" ->
                    existingSameDoc.copy(
                        payloadJson = mergeTypedJsonObjects(existingSameDoc.payloadJson, payload),
                        labelAmharic = labelAmharic.ifBlank { existingSameDoc.labelAmharic },
                        createdAtMillis = now,
                        retryCount = 0,
                        lastError = ""
                    )
                else -> QueuedFirestoreWrite(
                    id = UUID.randomUUID().toString(),
                    collection = collection,
                    documentId = documentId,
                    operation = operation,
                    payloadJson = encodedJson,
                    labelAmharic = labelAmharic,
                    createdAtMillis = now
                )
            }

            val updated = if (coalescedItem != null) withoutSameDoc + coalescedItem else withoutSameDoc
            _pendingWrites.value = updated
            _pendingCount.value = updated.size
            persistQueueToDiskLocked(ctx, updated)
            if (updated.isEmpty()) {
                OfflineFormSyncWorker.cancel(ctx)
            } else {
                OfflineFormSyncWorker.enqueue(ctx)
            }
        }
    }

    /**
     * Silently replays all unique, not-yet-uploaded cached offline form writes in FIFO order
     * once online and signed in. Skips/ignores any write whose semantic fingerprint was already
     * uploaded so redundant uploads never occur.
     */
    suspend fun syncPendingNow(
        db: FirebaseFirestore,
        manualTrigger: Boolean = false
    ): Int {
        val ctx = appContext ?: return 0
        if (!isCurrentlyOnline() || !isUserSignedIn()) {
            return 0
        }

        return syncMutex.withLock {
            val snapshot = synchronized(queueLock) {
                ensureFingerprintsLoadedLocked(ctx)
                _pendingWrites.value.toList()
            }
            if (snapshot.isEmpty()) {
                OfflineFormSyncWorker.cancel(ctx)
                return@withLock 0
            }

            _isSyncing.value = true
            var syncedCount = 0
            val remaining = mutableListOf<QueuedFirestoreWrite>()
            val seenFingerprintsInPass = mutableSetOf<String>()

            try {
                for (item in snapshot) {
                    if (item.collection.isBlank() || item.documentId.isBlank()) {
                        continue
                    }
                    val fp = computeSemanticFingerprint(
                        item.collection,
                        item.documentId,
                        item.operation,
                        item.payloadJson
                    )
                    val alreadyDone = synchronized(queueLock) {
                        isAlreadyUploadedLocked(fp, System.currentTimeMillis())
                    }
                    if (alreadyDone || !seenFingerprintsInPass.add(fp)) {
                        Log.d(TAG, "Skipping already-uploaded/duplicate cached item ${item.collection}/${item.documentId}")
                        continue
                    }

                    if (!isCurrentlyOnline()) {
                        remaining.add(item)
                        continue
                    }
                    val outcome = runCatching {
                        withTimeout(12_000L) {
                            val docRef = db.collection(item.collection).document(item.documentId)
                            when (item.operation) {
                                "SET" -> {
                                    val restored = decodeTypedPayload(JSONObject(item.payloadJson))
                                    docRef.set(restored).await()
                                }
                                "SET_MERGE" -> {
                                    val restored = decodeTypedPayload(JSONObject(item.payloadJson))
                                    docRef.set(restored, SetOptions.merge()).await()
                                }
                                "UPDATE" -> {
                                    val restored = decodeTypedPayload(JSONObject(item.payloadJson))
                                    docRef.update(restored).await()
                                }
                                "DELETE" -> {
                                    docRef.delete().await()
                                }
                            }
                        }
                    }

                    if (outcome.isSuccess) {
                        syncedCount++
                        synchronized(queueLock) {
                            recordUploadedFingerprintLocked(ctx, fp, System.currentTimeMillis())
                        }
                    } else {
                        val err = outcome.exceptionOrNull()
                        val fsErr = generateSequence(err) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()

                        val isTransientNetwork = err is TimeoutCancellationException ||
                            !isCurrentlyOnline() ||
                            (fsErr != null && fsErr.code in setOf(
                                FirebaseFirestoreException.Code.UNAVAILABLE,
                                FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
                                FirebaseFirestoreException.Code.ABORTED,
                                FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED
                            ))

                        val isPermanentFailure = !isTransientNetwork && (
                            err is JSONException ||
                                err is IllegalArgumentException ||
                                (fsErr != null && fsErr.code in setOf(
                                    FirebaseFirestoreException.Code.PERMISSION_DENIED,
                                    FirebaseFirestoreException.Code.INVALID_ARGUMENT,
                                    FirebaseFirestoreException.Code.NOT_FOUND,
                                    FirebaseFirestoreException.Code.FAILED_PRECONDITION,
                                    FirebaseFirestoreException.Code.OUT_OF_RANGE,
                                    FirebaseFirestoreException.Code.ALREADY_EXISTS,
                                    FirebaseFirestoreException.Code.DATA_LOSS,
                                    FirebaseFirestoreException.Code.UNIMPLEMENTED
                                ))
                            )

                        if (isPermanentFailure || (manualTrigger && item.retryCount >= 1 && !isTransientNetwork) || item.retryCount >= 12) {
                            Log.w(TAG, "Pruning unrecoverable cached write ${item.collection}/${item.documentId}: ${err?.message}")
                        } else {
                            val errReason = fsErr?.code?.name ?: err?.javaClass?.simpleName ?: "NETWORK"
                            remaining.add(
                                item.copy(
                                    retryCount = item.retryCount + 1,
                                    lastError = errReason
                                )
                            )
                        }
                    }
                }
            } finally {
                synchronized(queueLock) {
                    val processedIds = snapshot.map { it.id }.toSet()
                    val newlyAdded = _pendingWrites.value.filterNot { it.id in processedIds }
                    val finalList = remaining + newlyAdded
                    _pendingWrites.value = finalList
                    _pendingCount.value = finalList.size
                    persistQueueToDiskLocked(ctx, finalList)
                    if (finalList.isEmpty()) {
                        OfflineFormSyncWorker.cancel(ctx)
                    } else {
                        OfflineFormSyncWorker.enqueue(ctx)
                    }
                }
                _isSyncing.value = false
            }
            syncedCount
        }
    }

    /**
     * Computes a deterministic SHA-256 semantic fingerprint for a Firestore write so identical
     * payloads (even with different random documentIds or server timestamps) are recognized
     * as duplicates and ignored if already queued or already uploaded.
     */
    internal fun computeSemanticFingerprintFromMap(
        collection: String,
        documentId: String,
        operation: String,
        payload: Map<String, Any>
    ): String {
        val canonicalPayload = if (operation == "DELETE") {
            "DELETE:$documentId"
        } else {
            canonicalizeDirectMap(payload)
        }
        return sha256Hex("$collection|$operation|$canonicalPayload")
    }

    private fun canonicalizeDirectMap(map: Map<*, *>): String {
        val sortedKeys = map.keys.filterIsInstance<String>().sorted()
        val sb = StringBuilder("{")
        var first = true
        for (k in sortedKeys) {
            if (k in VOLATILE_KEYS) continue
            val v = map[k]
            if (v is FieldValue) continue
            if (!first) sb.append(',')
            first = false
            sb.append('"').append(k).append("\":").append(canonicalizeDirectValue(v))
        }
        sb.append('}')
        return sb.toString()
    }

    private fun canonicalizeStringForFingerprint(raw: String): String {
        val trimmed = raw.trim()
        val len = trimmed.length
        if (len <= LARGE_STRING_FP_THRESHOLD) return "\"$trimmed\""
        // O(1) deterministic summary for large Base64 photo/audio payloads (avoids copying 500 KB+)
        val mid = (len / 2) - 32
        return "\"__LARGE__:$len:${trimmed.substring(0, 64)}:${trimmed.substring(mid, mid + 64)}:${trimmed.substring(len - 64, len)}\""
    }

    private fun canonicalizeDirectValue(value: Any?): String {
        return when (value) {
            null -> "null"
            is String -> canonicalizeStringForFingerprint(value)
            is Boolean -> value.toString()
            is Int -> "L:${value.toLong()}"
            is Long -> "L:$value"
            is Float -> "D:${value.toDouble()}"
            is Double -> "D:$value"
            is FieldValue -> "\"__TS__\""
            is Map<*, *> -> canonicalizeDirectMap(value)
            is List<*> -> {
                val sb = StringBuilder("[")
                for (i in value.indices) {
                    if (i > 0) sb.append(',')
                    sb.append(canonicalizeDirectValue(value[i]))
                }
                sb.append(']')
                sb.toString()
            }
            else -> canonicalizeStringForFingerprint(value.toString())
        }
    }

    internal fun computeSemanticFingerprint(
        collection: String,
        documentId: String,
        operation: String,
        payloadJson: String
    ): String {
        val canonicalPayload = if (operation == "DELETE") {
            "DELETE:$documentId"
        } else {
            val parsed = runCatching { MiniJsonParser(payloadJson).parseValue() }.getOrNull()
            if (parsed is Map<*, *>) canonicalizeMap(parsed) else payloadJson.trim()
        }
        val raw = "$collection|$operation|$canonicalPayload"
        return sha256Hex(raw)
    }

    private fun canonicalizeMap(map: Map<*, *>): String {
        val sortedKeys = map.keys.filterIsInstance<String>().sorted()
        val sb = StringBuilder("{")
        var first = true
        for (k in sortedKeys) {
            if (k in VOLATILE_KEYS) continue
            val v = map[k]
            // Skip typed server timestamps so re-submissions produce identical fingerprints
            if (v is Map<*, *> && v["__t"] == "TS") continue
            if (!first) sb.append(',')
            first = false
            sb.append('"').append(k).append("\":").append(canonicalizeParsedValue(v))
        }
        sb.append('}')
        return sb.toString()
    }

    private fun canonicalizeParsedValue(value: Any?): String {
        return when (value) {
            null -> "null"
            is String -> canonicalizeStringForFingerprint(value)
            is Boolean, is Number -> value.toString()
            is Map<*, *> -> {
                val typeTag = value["__t"] as? String
                if (typeTag != null && value.containsKey("v")) {
                    val inner = value["v"]
                    when (typeTag) {
                        "TS" -> "\"__TS__\""
                        "MAP" -> if (inner is Map<*, *>) canonicalizeMap(inner) else "{}"
                        "LIST" -> if (inner is List<*>) canonicalizeList(inner) else "[]"
                        "S" -> canonicalizeStringForFingerprint(inner?.toString().orEmpty())
                        "B" -> inner.toString()
                        else -> "$typeTag:${canonicalizeParsedValue(inner)}"
                    }
                } else {
                    canonicalizeMap(value)
                }
            }
            is List<*> -> canonicalizeList(value)
            else -> value.toString()
        }
    }

    private fun canonicalizeList(list: List<*>): String {
        val sb = StringBuilder("[")
        for (i in list.indices) {
            if (i > 0) sb.append(',')
            sb.append(canonicalizeParsedValue(list[i]))
        }
        sb.append(']')
        return sb.toString()
    }

    private class MiniJsonParser(private val src: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= src.length) return null
            return when (src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> { pos += 4; true }
                'f' -> { pos += 5; false }
                'n' -> { pos += 4; null }
                else -> parseNumber()
            }
        }

        private fun parseObject(): Map<String, Any?> {
            pos++ // skip '{'
            val map = LinkedHashMap<String, Any?>()
            skipWhitespace()
            if (pos < src.length && src[pos] == '}') {
                pos++
                return map
            }
            while (pos < src.length) {
                skipWhitespace()
                val key = parseString()
                skipWhitespace()
                if (pos < src.length && src[pos] == ':') pos++
                val value = parseValue()
                map[key] = value
                skipWhitespace()
                if (pos < src.length && src[pos] == ',') {
                    pos++
                } else {
                    if (pos < src.length && src[pos] == '}') pos++
                    break
                }
            }
            return map
        }

        private fun parseArray(): List<Any?> {
            pos++ // skip '['
            val list = ArrayList<Any?>()
            skipWhitespace()
            if (pos < src.length && src[pos] == ']') {
                pos++
                return list
            }
            while (pos < src.length) {
                list.add(parseValue())
                skipWhitespace()
                if (pos < src.length && src[pos] == ',') {
                    pos++
                } else {
                    if (pos < src.length && src[pos] == ']') pos++
                    break
                }
            }
            return list
        }

        private fun parseString(): String {
            if (pos < src.length && src[pos] == '"') pos++
            val sb = StringBuilder()
            while (pos < src.length) {
                val ch = src[pos++]
                when {
                    ch == '"' -> return sb.toString()
                    ch == '\\' && pos < src.length -> {
                        when (val esc = src[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> if (pos + 4 <= src.length) {
                                val code = src.substring(pos, pos + 4).toIntOrNull(16)
                                if (code != null) sb.append(code.toChar())
                                pos += 4
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            return sb.toString()
        }

        private fun parseNumber(): Number {
            val start = pos
            while (pos < src.length && src[pos] in "-+0123456789.eE") pos++
            val token = src.substring(start, pos)
            return token.toLongOrNull() ?: token.toDoubleOrNull() ?: 0
        }

        private fun skipWhitespace() {
            while (pos < src.length && src[pos] <= ' ') pos++
        }
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun ensureFingerprintsLoadedLocked(context: Context) {
        if (fingerprintsLoaded) return
        fingerprintsLoaded = true
        val file = File(context.filesDir, UPLOADED_FPS_FILE_NAME)
        if (!file.exists()) return
        val now = System.currentTimeMillis()
        runCatching {
            val obj = JSONObject(file.readText())
            val keys = obj.keys()
            while (keys.hasNext()) {
                val fp = keys.next()
                val ts = obj.optLong(fp, 0L)
                if (ts > 0L && now - ts <= MAX_ITEM_AGE_MS) {
                    uploadedFingerprints[fp] = ts
                }
            }
        }
    }

    private fun isAlreadyUploadedLocked(fingerprint: String, now: Long): Boolean {
        val ts = uploadedFingerprints[fingerprint] ?: return false
        if (now - ts > MAX_ITEM_AGE_MS) {
            uploadedFingerprints.remove(fingerprint)
            return false
        }
        return true
    }

    private fun recordUploadedFingerprintLocked(context: Context, fingerprint: String, now: Long) {
        uploadedFingerprints.remove(fingerprint)
        uploadedFingerprints[fingerprint] = now
        val iter = uploadedFingerprints.entries.iterator()
        while (iter.hasNext() && uploadedFingerprints.size > MAX_UPLOADED_FINGERPRINTS) {
            iter.next()
            iter.remove()
        }
        persistFingerprintsToDiskLocked(context)
    }

    private fun persistFingerprintsToDiskLocked(context: Context) {
        runCatching {
            val file = File(context.filesDir, UPLOADED_FPS_FILE_NAME)
            val obj = JSONObject()
            uploadedFingerprints.forEach { (fp, ts) -> obj.put(fp, ts) }
            val tmp = File(context.filesDir, "$UPLOADED_FPS_FILE_NAME.tmp")
            tmp.writeText(obj.toString())
            tmp.renameTo(file)
        }
    }

    private fun loadQueueFromDisk(context: Context) {
        synchronized(queueLock) {
            ensureFingerprintsLoadedLocked(context)
            val file = File(context.filesDir, QUEUE_FILE_NAME)
            if (!file.exists()) {
                _pendingWrites.value = emptyList()
                _pendingCount.value = 0
                return
            }
            val now = System.currentTimeMillis()
            var rawCount = 0
            val loaded = runCatching {
                val arr = JSONArray(file.readText())
                rawCount = arr.length()
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val col = obj.optString("collection")
                        val docId = obj.optString("documentId")
                        val created = obj.optLong("createdAtMillis", now)
                        if (col.isBlank() || docId.isBlank()) continue
                        if (now - created > MAX_ITEM_AGE_MS) continue
                        add(
                            QueuedFirestoreWrite(
                                id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                                collection = col,
                                documentId = docId,
                                operation = obj.optString("operation"),
                                payloadJson = obj.optString("payloadJson"),
                                labelAmharic = obj.optString("labelAmharic"),
                                createdAtMillis = created,
                                retryCount = obj.optInt("retryCount", 0),
                                lastError = obj.optString("lastError", "")
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())

            // Deduplicate per (collection, documentId), ignore items already uploaded,
            // and ignore duplicate semantic payloads across different document IDs.
            val dedupedByDoc = linkedMapOf<String, QueuedFirestoreWrite>()
            loaded.forEach { dedupedByDoc["${it.collection}/${it.documentId}"] = it }

            val seenFps = mutableSetOf<String>()
            val cleanList = dedupedByDoc.values.filter { item ->
                val fp = computeSemanticFingerprint(
                    item.collection,
                    item.documentId,
                    item.operation,
                    item.payloadJson
                )
                !isAlreadyUploadedLocked(fp, now) && seenFps.add(fp)
            }

            _pendingWrites.value = cleanList
            _pendingCount.value = cleanList.size
            if (cleanList.size != rawCount) {
                persistQueueToDiskLocked(context, cleanList)
            }
        }
    }

    private fun persistQueueToDiskLocked(context: Context, list: List<QueuedFirestoreWrite>) {
        runCatching {
            val file = File(context.filesDir, QUEUE_FILE_NAME)
            if (list.isEmpty()) {
                if (file.exists()) file.delete()
                return
            }
            val arr = JSONArray()
            list.forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("collection", item.collection)
                        put("documentId", item.documentId)
                        put("operation", item.operation)
                        put("payloadJson", item.payloadJson)
                        put("labelAmharic", item.labelAmharic)
                        put("createdAtMillis", item.createdAtMillis)
                        put("retryCount", item.retryCount)
                        put("lastError", item.lastError)
                    }
                )
            }
            val tmp = File(context.filesDir, "$QUEUE_FILE_NAME.tmp")
            tmp.writeText(arr.toString())
            tmp.renameTo(file)
        }
    }

    /**
     * Type-preserving JSON encoder so Firestore Security Rules (`is int`, `is number`,
     * `is bool`, `is list`, `FieldValue.serverTimestamp()`) validate identically on replay.
     */
    private fun encodeTypedPayload(map: Map<String, Any>): JSONObject {
        val root = JSONObject()
        map.forEach { (key, value) ->
            root.put(key, encodeValue(value))
        }
        return root
    }

    private fun encodeValue(value: Any?): Any {
        return when (value) {
            null -> JSONObject.NULL
            is String -> JSONObject().put("__t", "S").put("v", value)
            is Boolean -> JSONObject().put("__t", "B").put("v", value)
            is Int -> JSONObject().put("__t", "L").put("v", value.toLong())
            is Long -> JSONObject().put("__t", "L").put("v", value)
            is Float -> JSONObject().put("__t", "D").put("v", value.toDouble())
            is Double -> JSONObject().put("__t", "D").put("v", value)
            is FieldValue -> JSONObject().put("__t", "TS").put("v", SERVER_TIMESTAMP_SENTINEL)
            is List<*> -> {
                val arr = JSONArray()
                value.forEach { elem -> arr.put(encodeValue(elem)) }
                JSONObject().put("__t", "LIST").put("v", arr)
            }
            is Map<*, *> -> {
                val nested = JSONObject()
                value.forEach { (k, v) ->
                    if (k is String) nested.put(k, encodeValue(v))
                }
                JSONObject().put("__t", "MAP").put("v", nested)
            }
            else -> JSONObject().put("__t", "S").put("v", value.toString())
        }
    }

    private fun decodeTypedPayload(root: JSONObject): Map<String, Any> {
        val map = mutableMapOf<String, Any>()
        val keys = root.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val decoded = decodeValue(root.opt(key))
            if (decoded != null) {
                map[key] = decoded
            }
        }
        return map
    }

    private fun decodeValue(raw: Any?): Any? {
        if (raw == null || raw == JSONObject.NULL) return null
        if (raw is JSONObject && raw.has("__t")) {
            return when (raw.optString("__t")) {
                "S" -> raw.optString("v")
                "B" -> raw.optBoolean("v")
                "L" -> raw.optLong("v")
                "D" -> raw.optDouble("v")
                "TS" -> FieldValue.serverTimestamp()
                "LIST" -> {
                    val arr = raw.optJSONArray("v") ?: return emptyList<Any>()
                    buildList {
                        for (i in 0 until arr.length()) {
                            decodeValue(arr.opt(i))?.let { add(it) }
                        }
                    }
                }
                "MAP" -> {
                    val obj = raw.optJSONObject("v") ?: return emptyMap<String, Any>()
                    decodeTypedPayload(obj)
                }
                else -> raw.optString("v")
            }
        }
        return raw
    }
}
