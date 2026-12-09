package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import com.example.data.firestore.FirestoreProvider
import com.example.data.model.ChatChannels
import com.example.data.model.WORKSPACE_ID
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Handles interactive Android notification actions directly from the notification tray:
 * - Inline Reply (RemoteInput) -> posts directly to Firestore `group_chat_messages`
 * - Mark as Read -> updates Firestore `user_notifications/{id}` (`read = true`) for cross-device sync
 * - Mute Chat / Thread -> persists muted thread in NotificationPreferencesStore
 */
class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val trayId = intent.getIntExtra(EXTRA_TRAY_ID, -1)
        val notificationId = intent.getStringExtra(PortalNotificationEngine.EXTRA_NOTIFICATION_ID).orEmpty()
        val threadKey = intent.getStringExtra(PortalNotificationEngine.EXTRA_THREAD_KEY).orEmpty()
        val channel = intent.getStringExtra(PortalNotificationEngine.EXTRA_DEEP_LINK_CHANNEL).orEmpty()

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (action) {
                    ACTION_INLINE_REPLY -> {
                        val replyText = RemoteInput.getResultsFromIntent(intent)
                            ?.getCharSequence(PortalNotificationEngine.KEY_INLINE_REPLY_TEXT)
                            ?.toString()
                            ?.trim()
                            .orEmpty()
                        if (replyText.isNotBlank()) {
                            sendInlineChatReply(context, channel, replyText)
                        }
                        if (notificationId.isNotBlank()) {
                            markNotificationReadInFirestore(context, notificationId)
                        }
                        if (trayId >= 0) {
                            runCatching { NotificationManagerCompat.from(context).cancel(trayId) }
                        }
                    }

                    ACTION_MARK_READ -> {
                        if (notificationId.isNotBlank()) {
                            markNotificationReadInFirestore(context, notificationId)
                        }
                        if (trayId >= 0) {
                            runCatching { NotificationManagerCompat.from(context).cancel(trayId) }
                        }
                    }

                    ACTION_MUTE_THREAD -> {
                        if (threadKey.isNotBlank()) {
                            NotificationPreferencesStore.muteThread(context, threadKey)
                        }
                        if (trayId >= 0) {
                            runCatching { NotificationManagerCompat.from(context).cancel(trayId) }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Notification action $action failed", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun sendInlineChatReply(context: Context, channel: String, text: String) {
        val user = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull() ?: return
        val db = FirestoreProvider.getInstance(context.applicationContext)
        val resolvedChannel = when (channel) {
            ChatChannels.SIRA_ASFETSAMI, ChatChannels.MAEKEL_GROUP -> channel
            else -> ChatChannels.MAEKEL_GROUP
        }
        val profileSnap = runCatching {
            db.collection("users").document(user.uid).get().await()
        }.getOrNull()
        val resolvedName = profileSnap?.getString("displayName")?.takeIf { it.isNotBlank() }
            ?: user.displayName?.takeIf { it.isNotBlank() }
            ?: "አባል"
        val resolvedRole = profileSnap?.getString("role")?.takeIf {
            it in setOf("owner", "admin", "auditor", "sira_asfetsami", "maekel")
        } ?: "auditor"
        val payload = hashMapOf(
            "workspaceId" to WORKSPACE_ID,
            "channel" to resolvedChannel,
            "messageType" to "text",
            "text" to text.take(4000),
            "senderUid" to user.uid,
            "senderName" to resolvedName.take(120),
            "senderRole" to resolvedRole,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("group_chat_messages").add(payload).await()
    }

    private suspend fun markNotificationReadInFirestore(context: Context, notificationId: String) {
        val uid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull() ?: return
        if (uid.isBlank() || notificationId.startsWith("fcm_")) return
        val db = FirestoreProvider.getInstance(context.applicationContext)
        db.collection("user_notifications").document(notificationId)
            .update(
                mapOf(
                    "read" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
    }

    companion object {
        private const val TAG = "NotifActionReceiver"
        const val ACTION_INLINE_REPLY = "com.example.notifications.ACTION_INLINE_REPLY"
        const val ACTION_MARK_READ = "com.example.notifications.ACTION_MARK_READ"
        const val ACTION_MUTE_THREAD = "com.example.notifications.ACTION_MUTE_THREAD"
        const val EXTRA_TRAY_ID = "portal_tray_id"
    }
}
