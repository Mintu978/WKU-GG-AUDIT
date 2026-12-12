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
import com.google.firebase.firestore.Source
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
 * Durable offline write cache & automatic connectivity-driven sync engine for ALL app forms.
 *
 * - When online: writes directly to Firestore with an 8-second network timeout. If the network
 *   drops or times out, transparently caches the exact typed payload to internal storage.
 * - When offline: immediately persists the typed payload to `filesDir/wku_offline_write_queue.json`
 *   so forms close cleanly without hanging, survive app restarts, and auto-upload to Firestore
 *   the moment internet connectivity returns.
 */
object OfflineFormSyncManager {

    private const val TAG = "OfflineFormSync"
    private const val QUEUE_FILE_NAME = "wku_offline_write_queue.json"
    private const val ONLINE_WRITE_TIMEOUT_MS = 8_000L
    private const val MAX_ITEM_AGE_MS = 7L * 24L * 60L * 60L * 1000L // 7 days
    private const val SERVER_TIMESTAMP_SENTINEL = "__WKU_SERVER_TIMESTAMP__"

    private const val AUTO_SYNC_COOLDOWN_MS = 6_000L

    private val initialized = AtomicBoolean(false)
    private val syncMutex = Mutex()
    private val queueLock = Any()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var lastAutoSyncEpochMs: Long = 0L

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
                if (manualTrigger) {
                    _syncEvents.tryEmit("ዳታቤዝ ማዘመን አልተቻለም፤ እባክዎ ኢንተርኔትዎን ያረጋግጡ።")
                }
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
        _syncEvents.tryEmit("የተቀመጠው ቅጽ ከመጠባበቂያ ዝርዝር ተወግዷል።")
    }

    fun clearAllPendingWrites() {
        val ctx = appContext ?: return
        synchronized(queueLock) {
            _pendingWrites.value = emptyList()
            _pendingCount.value = 0
            persistQueueToDiskLocked(ctx, emptyList())
            OfflineFormSyncWorker.cancel(ctx)
        }
        _syncEvents.tryEmit("ሁሉም በመጠባበቅ ላይ የነበሩ ቅጾች ጸድተዋል።")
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
            enqueueWrite(collection, documentId, operation, payload, labelAmharic)
            lastWriteCachedFlag = true
            return OfflineWriteOutcome.CACHED_OFFLINE
        }

        return try {
            withTimeout(ONLINE_WRITE_TIMEOUT_MS) {
                performDirectFirestoreWrite(db, collection, documentId, operation, payload)
            }
            lastWriteCachedFlag = false
            OfflineWriteOutcome.SYNCED_NOW
        } catch (e: TimeoutCancellationException) {
            Log.w(TAG, "Online write timed out for $collection/$documentId; caching offline.")
            enqueueWrite(collection, documentId, operation, payload, labelAmharic)
            lastWriteCachedFlag = true
            OfflineWriteOutcome.CACHED_OFFLINE
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val fsErr = generateSequence<Throwable>(e) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            val isNetworkFailure = fsErr != null && fsErr.code in setOf(
                FirebaseFirestoreException.Code.UNAVAILABLE,
                FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
                FirebaseFirestoreException.Code.ABORTED,
                FirebaseFirestoreException.Code.UNKNOWN
            ) || !isCurrentlyOnline()

            if (isNetworkFailure) {
                Log.w(TAG, "Network failure during write to $collection/$documentId; caching offline.", e)
                enqueueWrite(collection, documentId, operation, payload, labelAmharic)
                lastWriteCachedFlag = true
                OfflineWriteOutcome.CACHED_OFFLINE
            } else {
                lastWriteCachedFlag = false
                throw e
            }
        }
    }

    private suspend fun performDirectFirestoreWrite(
        db: FirebaseFirestore,
        collection: String,
        documentId: String,
        operation: String,
        payload: Map<String, Any>
    ) {
        val docRef = db.collection(collection).document(documentId)
        when (operation) {
            "SET" -> docRef.set(payload).await()
            "SET_MERGE" -> docRef.set(payload, SetOptions.merge()).await()
            "UPDATE" -> docRef.update(payload).await()
            "DELETE" -> docRef.delete().await()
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
        synchronized(queueLock) {
            val current = _pendingWrites.value
            val existingSameDoc = current.lastOrNull {
                it.collection == collection && it.documentId == documentId
            }
            val withoutSameDoc = current.filterNot {
                it.collection == collection && it.documentId == documentId
            }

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
                    payloadJson = encodeTypedPayload(payload).toString(),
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
                    payloadJson = encodeTypedPayload(payload).toString(),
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
     * Replays all cached offline form writes in FIFO order once online and signed in.
     * Automatically clears permanently rejected / stale writes so the sync banner never loops forever.
     */
    suspend fun syncPendingNow(
        db: FirebaseFirestore,
        manualTrigger: Boolean = false
    ): Int {
        val ctx = appContext ?: return 0
        if (!isCurrentlyOnline()) {
            if (manualTrigger) {
                _syncEvents.tryEmit("ኢንተርኔት የለም — ቅጾቹ ኢንተርኔት ሲኖር ወዲያውኑ ይጫናሉ።")
            }
            return 0
        }
        if (!isUserSignedIn()) {
            if (manualTrigger) {
                _syncEvents.tryEmit("እባክዎ መጀመሪያ በመለያዎ ይግቡ።")
            }
            return 0
        }

        return syncMutex.withLock {
            val snapshot = synchronized(queueLock) { _pendingWrites.value.toList() }
            if (snapshot.isEmpty()) {
                OfflineFormSyncWorker.cancel(ctx)
                return@withLock 0
            }

            _isSyncing.value = true
            var syncedCount = 0
            var droppedCount = 0
            val remaining = mutableListOf<QueuedFirestoreWrite>()

            try {
                for (item in snapshot) {
                    if (item.collection.isBlank() || item.documentId.isBlank()) {
                        droppedCount++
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
                                    // Direct idempotent write using the pre-generated documentId (no redundant server GET)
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
                            droppedCount++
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
                    // Preserve any brand-new items queued while this sync pass was running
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

            when {
                syncedCount > 0 && droppedCount == 0 -> {
                    _syncEvents.tryEmit(
                        "ከኢንተርኔት ውጭ ተቀምጠው የነበሩ $syncedCount ቅጾች ወደ ዳታቤዝ በተሳካ ሁኔታ ተጭነዋል!"
                    )
                }
                syncedCount > 0 && droppedCount > 0 -> {
                    _syncEvents.tryEmit(
                        "$syncedCount ቅጾች ወደ ዳታቤዝ ተጭነዋል፤ $droppedCount ጊዜ ያለፈባቸው መዛግብት ጸድተዋል።"
                    )
                }
                droppedCount > 0 -> {
                    _syncEvents.tryEmit(
                        "ተደጋግሞ ያልተጫነው $droppedCount የቆየ መዝገብ ከመጠባበቂያ ተጸድቷል።"
                    )
                }
                manualTrigger && remaining.isNotEmpty() -> {
                    _syncEvents.tryEmit(
                        "አንዳንድ ቅጾች በኔትወርክ ምክንያት ገና አልተጫኑም፤ ዝርዝሩን ነክተው ማየት ወይም ማጽዳት ይችላሉ።"
                    )
                }
            }
            syncedCount
        }
    }

    private fun loadQueueFromDisk(context: Context) {
        synchronized(queueLock) {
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
            // Deduplicate any historical redundant entries on disk per (collection, documentId)
            val deduped = linkedMapOf<String, QueuedFirestoreWrite>()
            loaded.forEach { deduped["${it.collection}/${it.documentId}"] = it }
            val cleanList = deduped.values.toList()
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
