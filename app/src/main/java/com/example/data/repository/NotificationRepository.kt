package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.example.data.firestore.FirestoreProvider
import com.example.data.model.AppNotificationItem
import com.example.data.model.NotificationCategories
import com.example.data.model.WORKSPACE_ID
import com.example.notifications.NotificationPreferencesStore
import com.example.notifications.PortalNotificationEngine
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Firestore & FCM repository for the Notification Center, cross-device read synchronization,
 * and device FCM token lifecycle management (strictly targeting the named Firestore database).
 */
class NotificationRepository(private val context: Context) {

    private val db get() = FirestoreProvider.getInstance(context)
    private val est = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE

    fun observeMyNotifications(uid: String): Flow<List<AppNotificationItem>> = callbackFlow {
        if (uid.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val knownIds = mutableSetOf<String>()
        val knownReadState = mutableMapOf<String, Boolean>()
        var initialized = false

        val registration = db.collection("user_notifications")
            .whereEqualTo("workspaceId", WORKSPACE_ID)
            .whereEqualTo("recipientUid", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "user_notifications listener error", err)
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val items = snap?.documents.orEmpty().mapNotNull { doc ->
                    runCatching { doc.toObject(AppNotificationItem::class.java, est) }.getOrNull()
                }.sortedByDescending { it.createdAt?.seconds ?: 0L }

                val unreadCount = items.count { !it.read }
                if (!initialized) {
                    initialized = true
                    items.forEach {
                        knownIds.add(it.id)
                        knownReadState[it.id] = it.read
                    }
                } else {
                    items.forEach { item ->
                        val wasKnown = knownIds.add(item.id)
                        val prevRead = knownReadState.put(item.id, item.read)
                        if (wasKnown && !item.read) {
                            // Brand-new unread notification arrived -> trigger OS push channel
                            PortalNotificationEngine.dispatchNotification(
                                context = context,
                                item = item,
                                unreadBadgeCount = unreadCount.coerceAtLeast(1)
                            )
                        } else if (prevRead == false && item.read) {
                            // Cross-device read sync: marked read on another device -> cancel local tray notification
                            PortalNotificationEngine.cancelForReadNotification(context, item)
                        }
                    }
                }
                trySend(items)
            }

        awaitClose { registration.remove() }
    }

    suspend fun createNotification(
        recipientUid: String,
        category: String,
        title: String,
        body: String,
        senderName: String,
        senderUid: String,
        threadKey: String = "",
        deepLinkRoute: String = "dashboard",
        deepLinkChannel: String = "",
        deepLinkTargetId: String = "",
        imageBase64: String = ""
    ): Result<Unit> = runCatching {
        if (recipientUid.isBlank()) return@runCatching
        val payload = hashMapOf(
            "workspaceId" to WORKSPACE_ID,
            "recipientUid" to recipientUid.trim(),
            "category" to category.ifBlank { NotificationCategories.SOCIAL_INTERACTION },
            "title" to title.trim().take(160),
            "body" to body.trim().take(600),
            "senderName" to senderName.trim().take(120),
            "senderUid" to senderUid.trim(),
            "threadKey" to threadKey.trim().take(100),
            "deepLinkRoute" to deepLinkRoute.trim().ifBlank { "dashboard" }.take(60),
            "deepLinkChannel" to deepLinkChannel.trim().take(80),
            "deepLinkTargetId" to deepLinkTargetId.trim().take(100),
            "imageBase64" to imageBase64.take(120_000),
            "read" to false,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("user_notifications").add(payload).await()
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> = runCatching {
        if (notificationId.isBlank()) return@runCatching
        db.collection("user_notifications").document(notificationId)
            .update(
                mapOf(
                    "read" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
    }

    suspend fun markAllNotificationsRead(uid: String, items: List<AppNotificationItem>): Result<Unit> = runCatching {
        if (uid.isBlank()) return@runCatching
        val unread = items.filter { !it.read && it.id.isNotBlank() }
        if (unread.isEmpty()) return@runCatching
        val batch = db.batch()
        unread.take(450).forEach { item ->
            val ref = db.collection("user_notifications").document(item.id)
            batch.update(ref, mapOf("read" to true, "updatedAt" to FieldValue.serverTimestamp()))
        }
        batch.commit().await()
        PortalNotificationEngine.clearAllTrayNotifications(context)
    }

    suspend fun deleteNotification(notificationId: String): Result<Unit> = runCatching {
        if (notificationId.isBlank()) return@runCatching
        db.collection("user_notifications").document(notificationId).delete().await()
    }

    suspend fun flushOfflineNotificationQueue(uid: String) {
        if (uid.isBlank()) return
        val queued = NotificationPreferencesStore.drainOfflineNotifications(context)
        queued.forEach { item ->
            createNotification(
                recipientUid = uid,
                category = item.category,
                title = item.title,
                body = item.body,
                senderName = item.senderName,
                senderUid = item.senderUid,
                threadKey = item.threadKey,
                deepLinkRoute = item.deepLinkRoute,
                deepLinkChannel = item.deepLinkChannel,
                deepLinkTargetId = item.deepLinkTargetId
            )
        }
    }

    suspend fun registerDeviceFcmToken(uid: String): Result<String> = runCatching {
        if (uid.isBlank()) return@runCatching ""
        @Suppress("DEPRECATION")
        val liveToken = runCatching { FirebaseMessaging.getInstance().token.await() }.getOrNull()
        val token = liveToken?.takeIf { it.isNotBlank() }
            ?: NotificationPreferencesStore.getPendingFcmToken(context)
        if (token.isBlank()) return@runCatching ""
        NotificationPreferencesStore.savePendingFcmToken(context, token)
        val docId = "${uid}_${token.hashCode().toUInt().toString(16)}"
        db.collection("user_device_tokens").document(docId)
            .set(
                mapOf(
                    "workspaceId" to WORKSPACE_ID,
                    "uid" to uid,
                    "token" to token,
                    "platform" to "android",
                    "appVersion" to BuildConfig.VERSION_NAME,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            )
            .await()
        token
    }

    suspend fun unregisterDeviceFcmToken(uid: String) = withContext(NonCancellable) {
        if (uid.isBlank()) return@withContext
        runCatching {
            @Suppress("DEPRECATION")
            val token = NotificationPreferencesStore.getPendingFcmToken(context)
                .ifBlank { runCatching { FirebaseMessaging.getInstance().token.await() }.getOrDefault("") }
            if (token.isNotBlank()) {
                val docId = "${uid}_${token.hashCode().toUInt().toString(16)}"
                db.collection("user_device_tokens").document(docId).delete().await()
            }
        }.onFailure {
            Log.w(TAG, "Could not unregister FCM token on logout", it)
        }
    }

    companion object {
        private const val TAG = "NotificationRepo"
    }
}
