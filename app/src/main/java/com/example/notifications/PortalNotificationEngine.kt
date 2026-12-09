package com.example.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.AppNotificationItem
import com.example.data.model.NotificationCategories
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.absoluteValue

/**
 * Telegram/Instagram-grade Android Notification Engine:
 * - 4 OS-level channels (Direct Messages, Social Interactions, System & Security, Digests/Silent)
 * - Smart Thread Grouping via MessagingStyle (latest 3 messages + "+X ተጨማሪ")
 * - 2-minute rapid event batching ("X እና Y ሌሎች...")
 * - Active foreground route/thread suppression & Quiet Hours / DND enforcement
 * - Interactive actions: Inline Reply (RemoteInput), Mark as Read, Mute Thread
 * - Lock-screen privacy redaction, custom sound URI, rich thumbnails & badge counts
 * - Cross-device read sync tray cancellation
 */
object PortalNotificationEngine {

    const val CHANNEL_DIRECT_MESSAGES = "wku_direct_messages_v1"
    const val CHANNEL_SOCIAL = "wku_social_interactions_v1"
    const val CHANNEL_SECURITY = "wku_system_security_v1"
    const val CHANNEL_DIGESTS_SILENT = "wku_digests_silent_v1"

    const val EXTRA_OPEN_ROUTE = "open_route"
    const val EXTRA_DEEP_LINK_CHANNEL = "deep_link_channel"
    const val EXTRA_DEEP_LINK_TARGET_ID = "deep_link_target_id"
    const val EXTRA_NOTIFICATION_ID = "portal_notification_id"
    const val EXTRA_THREAD_KEY = "portal_thread_key"

    const val KEY_INLINE_REPLY_TEXT = "wku_inline_reply_text"

    private const val GROUP_MESSAGES = "com.example.wku_audit.PORTAL_GROUP_DM"
    private const val GROUP_SOCIAL = "com.example.wku_audit.PORTAL_GROUP_SOCIAL"
    private const val SUMMARY_ID_DM = 7101
    private const val SUMMARY_ID_SOCIAL = 7102
    private const val BATCH_WINDOW_MS = 120_000L // 2-minute rapid event aggregation window

    private data class ThreadMessageEntry(
        val sender: String,
        val text: String,
        val timestampMs: Long
    )

    private data class RapidBatchWindow(
        val windowStartMs: Long,
        val actors: MutableList<String>,
        var lastBody: String,
        var count: Int
    )

    private val threadHistories = ConcurrentHashMap<String, MutableList<ThreadMessageEntry>>()
    private val rapidSocialBatches = ConcurrentHashMap<String, RapidBatchWindow>()

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val role = com.example.utils.SpiritualTeachingNotifier.getFullUserContext(context).role
        val prefs = NotificationPreferencesStore.effectiveForRole(NotificationPreferencesStore.load(context), role)
        val soundUri = resolveSoundUri(prefs.customSoundUri)
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_COMMUNICATION_INSTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        // 1. Direct Messages (High Priority: heads-up banner, instant sound, vibration)
        val dmChannel = NotificationChannel(
            CHANNEL_DIRECT_MESSAGES,
            "ቀጥተኛ መልዕክቶች እና የቡድን ውይይት",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "ፈጣን የውይይት መልዕክቶች (ድምፅ፣ ንዝረት እና Heads-Up ማሳወቂያ)"
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 180L, 90L, 180L)
            enableLights(true)
            lightColor = 0xFF1B5E20.toInt()
            setShowBadge(true)
            lockscreenVisibility = if (prefs.hideLockScreenPreview) {
                Notification.VISIBILITY_PRIVATE
            } else {
                Notification.VISIBILITY_PUBLIC
            }
            setSound(soundUri, audioAttrs)
        }

        // 2. Social Interactions (Default Priority: notices, mentions, activity)
        val socialChannel = NotificationChannel(
            CHANNEL_SOCIAL,
            "ማስታወቂያዎች እና እንቅስቃሴዎች",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "ማስታወቂያዎች፣ አስተያየቶች፣ ጥቅሶች እና የክፍል እንቅስቃሴዎች"
            enableVibration(true)
            setShowBadge(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        // 3. System & Security Alerts (Critical: logins, password changes, account warnings)
        val securityChannel = NotificationChannel(
            CHANNEL_SECURITY,
            "የሲስተም እና ደህንነት ማንቂያዎች",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "አዲስ መግቢያ፣ የይለፍ ቃል ለውጥ እና ወሳኝ የደህንነት ማንቂያዎች"
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 250L, 120L, 250L)
            enableLights(true)
            lightColor = 0xFFC62828.toInt()
            setShowBadge(true)
            setBypassDnd(true)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }

        // 4. Marketing & Digests (Low Priority: silent delivery to tray)
        val digestChannel = NotificationChannel(
            CHANNEL_DIGESTS_SILENT,
            "ማጠቃለያዎች እና ጸጥ ያሉ መረጃዎች",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "ያለ ድምፅና ያለ መቋረጥ ወደ ማሳወቂያ ዝርዝር የሚገቡ ማጠቃለያዎች"
            enableVibration(false)
            setSound(null, null)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        nm.createNotificationChannels(listOf(dmChannel, socialChannel, securityChannel, digestChannel))
    }

    /**
     * Pure helper for 2-minute rapid event aggregation (Telegram/Instagram style).
     * Example: ["አበበ", "ከበደ", "ማርታ"] -> "አበበ እና 2 ሌሎች"
     */
    fun buildBatchedSocialSummary(actors: List<String>, fallbackTitle: String): String {
        val unique = actors.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        return when (unique.size) {
            0 -> fallbackTitle
            1 -> unique[0]
            2 -> "${unique[0]} እና ${unique[1]}"
            else -> "${unique[0]} እና ${unique.size - 1} ሌሎች"
        }
    }

    /**
     * Pure helper that returns the latest 3 messages for thread stacking plus overflow count.
     */
    fun sliceLatestThreadMessages(messages: List<String>, maxVisible: Int = 3): Pair<List<String>, Int> {
        if (messages.size <= maxVisible) return messages to 0
        val overflow = messages.size - maxVisible
        return messages.takeLast(maxVisible) to overflow
    }

    fun dispatchNotification(
        context: Context,
        item: AppNotificationItem,
        unreadBadgeCount: Int = 1
    ) {
        val appCtx = context.applicationContext
        val role = com.example.utils.SpiritualTeachingNotifier.getFullUserContext(appCtx).role
        val prefs = NotificationPreferencesStore.effectiveForRole(NotificationPreferencesStore.load(appCtx), role)

        // 1. Respect user category toggle (System Security alerts can still be configured)
        if (!NotificationPreferencesStore.isPushEnabledForCategory(prefs, item.category)) return

        // 2. Respect muted thread (never mute critical security alerts)
        if (item.category != NotificationCategories.SYSTEM_SECURITY &&
            item.threadKey.isNotBlank() &&
            item.threadKey in prefs.mutedThreads
        ) return

        // 3. Respect Quiet Hours / DND (critical security alerts bypass Quiet Hours)
        val quietNow = NotificationPreferencesStore.isQuietHoursNow(prefs)
        if (quietNow && item.category != NotificationCategories.SYSTEM_SECURITY) return

        // 4. Suppress banner if user is actively viewing that screen/thread in foreground
        if (NotificationPreferencesStore.isForegroundSuppressed(
                route = item.deepLinkRoute,
                threadKey = item.threadKey,
                channel = item.deepLinkChannel
            )
        ) return

        // 5. Check Android 13+ POST_NOTIFICATIONS runtime permission
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(appCtx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        ensureChannels(appCtx)

        when (item.category) {
            NotificationCategories.DIRECT_MESSAGE -> postDirectMessageStacked(appCtx, item, prefs, unreadBadgeCount)
            NotificationCategories.SOCIAL_INTERACTION -> postSocialBatched(appCtx, item, prefs, unreadBadgeCount)
            NotificationCategories.SYSTEM_SECURITY -> postSecurityAlert(appCtx, item, unreadBadgeCount)
            else -> postSilentDigest(appCtx, item, unreadBadgeCount)
        }
    }

    private fun postDirectMessageStacked(
        context: Context,
        item: AppNotificationItem,
        prefs: com.example.data.model.NotificationPreferences,
        badgeCount: Int
    ) {
        val threadKey = item.threadKey.ifBlank { item.deepLinkChannel.ifBlank { "dm_general" } }
        val notifId = stableNotificationId("dm_$threadKey")
        val nowMs = System.currentTimeMillis()
        val history = threadHistories.getOrPut(threadKey) { mutableListOf() }
        synchronized(history) {
            history.add(
                ThreadMessageEntry(
                    sender = item.senderName.ifBlank { item.title.ifBlank { "አባል" } },
                    text = item.body.ifBlank { "አዲስ መልዕክት" },
                    timestampMs = nowMs
                )
            )
            if (history.size > 15) {
                history.removeAt(0)
            }
        }

        val snapshot = synchronized(history) { history.toList() }
        val visible = snapshot.takeLast(3)
        val overflowCount = (snapshot.size - 3).coerceAtLeast(0)

        val selfPerson = Person.Builder().setName("እርስዎ").build()
        val style = NotificationCompat.MessagingStyle(selfPerson)
            .setConversationTitle(
                if (overflowCount > 0) "${item.title.ifBlank { "ውይይት" }} (+$overflowCount ተጨማሪ)"
                else item.title.ifBlank { "ውይይት" }
            )
            .setGroupConversation(true)

        visible.forEach { msg ->
            val avatarBmp = createCircularAvatar(context, msg.sender, 0xFF1B5E20.toInt())
            val senderPerson = Person.Builder()
                .setName(msg.sender)
                .setIcon(IconCompat.createWithBitmap(avatarBmp))
                .build()
            style.addMessage(msg.text, msg.timestampMs, senderPerson)
        }

        val tapIntent = buildDeepLinkPendingIntent(context, item, notifId)

        // Inline Reply (RemoteInput)
        val remoteInput = RemoteInput.Builder(KEY_INLINE_REPLY_TEXT)
            .setLabel("ፈጣን መልስ ይጻፉ...")
            .build()
        val replyIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_INLINE_REPLY
            putExtra(EXTRA_NOTIFICATION_ID, item.id)
            putExtra(EXTRA_THREAD_KEY, threadKey)
            putExtra(EXTRA_DEEP_LINK_CHANNEL, item.deepLinkChannel.ifBlank { threadKey })
            putExtra(NotificationActionReceiver.EXTRA_TRAY_ID, notifId)
        }
        val replyFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val replyPending = PendingIntent.getBroadcast(context, notifId + 1000, replyIntent, replyFlags)
        val replyAction = NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_send,
            "መልስ ስጥ",
            replyPending
        ).addRemoteInput(remoteInput).setAllowGeneratedReplies(true).build()

        // Mark as Read quick action
        val markReadAction = buildQuickAction(
            context = context,
            actionName = NotificationActionReceiver.ACTION_MARK_READ,
            label = "ተነብቧል",
            iconRes = android.R.drawable.ic_menu_view,
            item = item,
            threadKey = threadKey,
            trayId = notifId,
            reqCode = notifId + 2000
        )

        // Mute Thread quick action
        val muteAction = buildQuickAction(
            context = context,
            actionName = NotificationActionReceiver.ACTION_MUTE_THREAD,
            label = "ድምፅ ዝጋ",
            iconRes = android.R.drawable.ic_lock_silent_mode,
            item = item,
            threadKey = threadKey,
            trayId = notifId,
            reqCode = notifId + 3000
        )

        val largeAvatar = createCircularAvatar(context, item.senderName.ifBlank { item.title }, 0xFF1B5E20.toInt())
        val builder = NotificationCompat.Builder(context, CHANNEL_DIRECT_MESSAGES)
            .setSmallIcon(R.drawable.ic_notification_bell)
            .setLargeIcon(largeAvatar)
            .setContentTitle(item.title.ifBlank { item.senderName })
            .setContentText(item.body)
            .setStyle(style)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setNumber(badgeCount.coerceAtLeast(1))
            .setGroup(GROUP_MESSAGES)
            .setContentIntent(tapIntent)
            .addAction(replyAction)
            .addAction(markReadAction)
            .addAction(muteAction)

        if (prefs.hideLockScreenPreview) {
            val redacted = NotificationCompat.Builder(context, CHANNEL_DIRECT_MESSAGES)
                .setSmallIcon(R.drawable.ic_notification_bell)
                .setContentTitle("WKU GG Audit")
                .setContentText("አዲስ መልዕክት ደርሷል (ይዘቱ ተደብቋል)")
                .build()
            builder.setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(redacted)
        } else {
            builder.setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        }

        resolveSoundUri(prefs.customSoundUri)?.let { builder.setSound(it) }

        val nm = NotificationManagerCompat.from(context)
        nm.notify(notifId, builder.build())

        val summary = NotificationCompat.Builder(context, CHANNEL_DIRECT_MESSAGES)
            .setSmallIcon(R.drawable.ic_notification_bell)
            .setContentTitle("WKU GG Audit መልዕክቶች")
            .setContentText("አዲስ የውይይት መልዕክቶች አሉ")
            .setGroup(GROUP_MESSAGES)
            .setGroupSummary(true)
            .setAutoCancel(true)
            .setNumber(badgeCount.coerceAtLeast(1))
            .build()
        nm.notify(SUMMARY_ID_DM, summary)
    }

    private fun postSocialBatched(
        context: Context,
        item: AppNotificationItem,
        prefs: com.example.data.model.NotificationPreferences,
        badgeCount: Int
    ) {
        val batchKey = item.threadKey.ifBlank { "social_${item.deepLinkRoute}" }
        val nowMs = System.currentTimeMillis()
        val actor = item.senderName.ifBlank { item.title.ifBlank { "አባል" } }
        val window = rapidSocialBatches.compute(batchKey) { _, existing ->
            if (existing == null || (nowMs - existing.windowStartMs) > BATCH_WINDOW_MS) {
                RapidBatchWindow(nowMs, mutableListOf(actor), item.body, 1)
            } else {
                existing.actors.add(actor)
                existing.lastBody = item.body
                existing.count += 1
                existing
            }
        }!!

        val isBatched = window.count > 1
        val displayTitle = if (isBatched) {
            "${buildBatchedSocialSummary(window.actors, item.title)} (${window.count} እንቅስቃሴዎች)"
        } else {
            item.title.ifBlank { "አዲስ ማስታወቂያ" }
        }
        val displayBody = if (isBatched) window.lastBody else item.body
        val notifId = stableNotificationId("social_$batchKey")
        val tapIntent = buildDeepLinkPendingIntent(context, item, notifId)

        val previewBitmap = decodeThumbnailBitmap(item.imageBase64)
        val builder = NotificationCompat.Builder(context, CHANNEL_SOCIAL)
            .setSmallIcon(R.drawable.ic_notification_bell)
            .setLargeIcon(previewBitmap ?: createCircularAvatar(context, actor, 0xFF1565C0.toInt()))
            .setContentTitle(displayTitle)
            .setContentText(displayBody)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setAutoCancel(true)
            .setNumber(badgeCount.coerceAtLeast(1))
            .setGroup(GROUP_SOCIAL)
            .setOnlyAlertOnce(isBatched)
            .setContentIntent(tapIntent)
            .addAction(
                buildQuickAction(
                    context = context,
                    actionName = NotificationActionReceiver.ACTION_MARK_READ,
                    label = "ተነብቧል",
                    iconRes = android.R.drawable.ic_menu_view,
                    item = item,
                    threadKey = batchKey,
                    trayId = notifId,
                    reqCode = notifId + 4000
                )
            )

        if (previewBitmap != null) {
            builder.setStyle(
                NotificationCompat.BigPictureStyle()
                    .bigPicture(previewBitmap)
                    .setSummaryText(displayBody)
            )
        } else {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(displayBody))
        }

        if (prefs.hideLockScreenPreview) {
            builder.setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        }

        val nm = NotificationManagerCompat.from(context)
        nm.notify(notifId, builder.build())

        val summary = NotificationCompat.Builder(context, CHANNEL_SOCIAL)
            .setSmallIcon(R.drawable.ic_notification_bell)
            .setContentTitle("WKU GG Audit ማስታወቂያዎች")
            .setContentText(displayTitle)
            .setGroup(GROUP_SOCIAL)
            .setGroupSummary(true)
            .setAutoCancel(true)
            .build()
        nm.notify(SUMMARY_ID_SOCIAL, summary)
    }

    private fun postSecurityAlert(
        context: Context,
        item: AppNotificationItem,
        badgeCount: Int
    ) {
        val notifId = stableNotificationId("sec_${item.id.ifBlank { item.title }}")
        val tapIntent = buildDeepLinkPendingIntent(context, item, notifId)
        val builder = NotificationCompat.Builder(context, CHANNEL_SECURITY)
            .setSmallIcon(R.drawable.ic_notification_bell)
            .setLargeIcon(createCircularAvatar(context, "!", 0xFFC62828.toInt()))
            .setColor(0xFFC62828.toInt())
            .setContentTitle(item.title.ifBlank { "የደህንነት ማንቂያ" })
            .setContentText(item.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(item.body))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setNumber(badgeCount.coerceAtLeast(1))
            .setContentIntent(tapIntent)
        NotificationManagerCompat.from(context).notify(notifId, builder.build())
    }

    private fun postSilentDigest(
        context: Context,
        item: AppNotificationItem,
        badgeCount: Int
    ) {
        val notifId = stableNotificationId("digest_${item.id.ifBlank { item.title }}")
        val tapIntent = buildDeepLinkPendingIntent(context, item, notifId)
        val builder = NotificationCompat.Builder(context, CHANNEL_DIGESTS_SILENT)
            .setSmallIcon(R.drawable.ic_notification_bell)
            .setContentTitle(item.title.ifBlank { "ወቅታዊ ማጠቃለያ" })
            .setContentText(item.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(item.body))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .setAutoCancel(true)
            .setNumber(badgeCount.coerceAtLeast(1))
            .setContentIntent(tapIntent)
        NotificationManagerCompat.from(context).notify(notifId, builder.build())
    }

    /**
     * Cross-device read sync: cancels Android tray notifications when marked read on another device.
     */
    fun cancelForReadNotification(context: Context, item: AppNotificationItem) {
        val nm = NotificationManagerCompat.from(context.applicationContext)
        when (item.category) {
            NotificationCategories.DIRECT_MESSAGE -> {
                val threadKey = item.threadKey.ifBlank { item.deepLinkChannel.ifBlank { "dm_general" } }
                threadHistories.remove(threadKey)
                nm.cancel(stableNotificationId("dm_$threadKey"))
            }
            NotificationCategories.SOCIAL_INTERACTION -> {
                val batchKey = item.threadKey.ifBlank { "social_${item.deepLinkRoute}" }
                rapidSocialBatches.remove(batchKey)
                nm.cancel(stableNotificationId("social_$batchKey"))
            }
            NotificationCategories.SYSTEM_SECURITY -> {
                nm.cancel(stableNotificationId("sec_${item.id.ifBlank { item.title }}"))
            }
            else -> {
                nm.cancel(stableNotificationId("digest_${item.id.ifBlank { item.title }}"))
            }
        }
    }

    fun clearAllTrayNotifications(context: Context) {
        threadHistories.clear()
        rapidSocialBatches.clear()
        runCatching { NotificationManagerCompat.from(context.applicationContext).cancelAll() }
    }

    private fun buildDeepLinkPendingIntent(
        context: Context,
        item: AppNotificationItem,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(EXTRA_OPEN_ROUTE, item.deepLinkRoute.ifBlank { "notifications" })
            putExtra(EXTRA_DEEP_LINK_CHANNEL, item.deepLinkChannel)
            putExtra(EXTRA_DEEP_LINK_TARGET_ID, item.deepLinkTargetId)
            putExtra(EXTRA_NOTIFICATION_ID, item.id)
            putExtra(EXTRA_THREAD_KEY, item.threadKey)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildQuickAction(
        context: Context,
        actionName: String,
        label: String,
        iconRes: Int,
        item: AppNotificationItem,
        threadKey: String,
        trayId: Int,
        reqCode: Int
    ): NotificationCompat.Action {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = actionName
            putExtra(EXTRA_NOTIFICATION_ID, item.id)
            putExtra(EXTRA_THREAD_KEY, threadKey)
            putExtra(NotificationActionReceiver.EXTRA_TRAY_ID, trayId)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Action.Builder(iconRes, label, pi).build()
    }

    private fun resolveSoundUri(customUri: String): Uri? =
        if (customUri.isNotBlank()) runCatching { Uri.parse(customUri) }.getOrNull()
        else RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

    private fun stableNotificationId(key: String): Int =
        10_000 + (key.hashCode().absoluteValue % 40_000)

    private fun createCircularAvatar(context: Context, label: String, bgColor: Int): Bitmap {
        val sizePx = (48 * context.resources.displayMetrics.density).toInt().coerceIn(96, 160)
        val bitmap = createBitmap(sizePx, sizePx)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor }
        val r = sizePx / 2f
        canvas.drawCircle(r, r, r, paint)
        val initial = label.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "W"
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = sizePx * 0.44f
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
        }
        val bounds = Rect()
        textPaint.getTextBounds(initial, 0, initial.length, bounds)
        canvas.drawText(initial, r, r - bounds.exactCenterY(), textPaint)
        return bitmap
    }

    private fun decodeThumbnailBitmap(base64: String): Bitmap? {
        if (base64.isBlank()) return null
        return runCatching {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        }.getOrNull()
    }
}
