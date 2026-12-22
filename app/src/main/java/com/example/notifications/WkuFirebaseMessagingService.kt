package com.example.notifications

import android.util.Log
import com.example.data.firestore.FirestoreProvider
import com.example.data.model.AppNotificationItem
import com.example.data.model.NotificationCategories
import com.example.data.model.WORKSPACE_ID
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * Firebase Cloud Messaging (FCM) receiver service:
 * - Registers & refreshes device FCM tokens in Firestore (`user_device_tokens`)
 * - Processes incoming push payloads through PortalNotificationEngine (grouping, Quiet Hours, privacy, deep linking)
 * - Queues offline notifications for seamless in-app Notification Center synchronization
 */
class WkuFirebaseMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onNewToken(token: String) {
        super.onNewToken(token)
        if (token.isBlank()) return
        NotificationPreferencesStore.savePendingFcmToken(applicationContext, token)
        val uid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull()
        if (uid.isNullOrBlank()) return
        serviceScope.launch {
            runCatching {
                val db = FirestoreProvider.getInstance(applicationContext)
                val tokenDocId = "${uid}_${token.hashCode().toUInt().toString(16)}"
                db.collection("user_device_tokens").document(tokenDocId)
                    .set(
                        mapOf(
                            "workspaceId" to WORKSPACE_ID,
                            "uid" to uid,
                            "token" to token,
                            "platform" to "android",
                            "appVersion" to com.example.BuildConfig.VERSION_NAME,
                            "updatedAt" to FieldValue.serverTimestamp()
                        ),
                        SetOptions.merge()
                    )
                    .await()
            }.onFailure {
                Log.w(TAG, "Deferred FCM token upload until next active session", it)
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        val notif = message.notification

        val category = data["category"]?.trim().takeIf { !it.isNullOrBlank() }
            ?: NotificationCategories.SOCIAL_INTERACTION
        val title = data["title"]?.trim().takeIf { !it.isNullOrBlank() }
            ?: notif?.title?.trim().orEmpty().ifBlank { "WKU GG Audit" }
        val body = data["body"]?.trim().takeIf { !it.isNullOrBlank() }
            ?: notif?.body?.trim().orEmpty()
        val senderName = data["senderName"]?.trim().orEmpty().ifBlank { title }
        val senderUid = data["senderUid"]?.trim().orEmpty()
        val threadKey = data["threadKey"]?.trim().orEmpty()
        val deepLinkRoute = data["deepLinkRoute"]?.trim().orEmpty().ifBlank { "notifications" }
        val deepLinkChannel = data["deepLinkChannel"]?.trim().orEmpty()
        val deepLinkTargetId = data["deepLinkTargetId"]?.trim().orEmpty()
        val notifId = data["notificationId"]?.trim().orEmpty().ifBlank { "fcm_${UUID.randomUUID().toString().take(12)}" }
        val uid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull().orEmpty()

        val item = AppNotificationItem(
            id = notifId,
            workspaceId = WORKSPACE_ID,
            recipientUid = uid,
            category = category,
            title = title,
            body = body,
            senderName = senderName,
            senderUid = senderUid,
            threadKey = threadKey,
            deepLinkRoute = deepLinkRoute,
            deepLinkChannel = deepLinkChannel,
            deepLinkTargetId = deepLinkTargetId,
            read = false
        )

        // Dispatch rich OS notification immediately (channels, stacking, Quiet Hours, privacy)
        PortalNotificationEngine.dispatchNotification(applicationContext, item)

        // Persist to offline queue so it syncs into the in-app Notification Center if network was down
        NotificationPreferencesStore.enqueueOfflineNotification(applicationContext, item)
    }

    companion object {
        private const val TAG = "WkuFcmService"
    }
}
