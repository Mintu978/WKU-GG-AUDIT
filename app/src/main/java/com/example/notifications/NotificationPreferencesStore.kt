package com.example.notifications

import android.content.Context
import androidx.core.content.edit
import com.example.data.model.AppNotificationItem
import com.example.data.model.NotificationCategories
import com.example.data.model.NotificationPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/**
 * Persistent preferences, active foreground screen tracker (for banner suppression),
 * Quiet Hours / DND evaluator, muted-thread registry, and offline notification queue.
 */
object NotificationPreferencesStore {
    private const val PREFS_NAME = "wku_portal_notification_prefs"

    private const val KEY_PUSH_DM = "push_dm"
    private const val KEY_INAPP_DM = "inapp_dm"
    private const val KEY_PUSH_SOCIAL = "push_social"
    private const val KEY_INAPP_SOCIAL = "inapp_social"
    private const val KEY_PUSH_SECURITY = "push_security"
    private const val KEY_INAPP_SECURITY = "inapp_security"
    private const val KEY_PUSH_DIGEST = "push_digest"
    private const val KEY_INAPP_DIGEST = "inapp_digest"
    private const val KEY_HIDE_LOCK_PREVIEW = "hide_lock_preview"
    private const val KEY_CUSTOM_SOUND_URI = "custom_sound_uri"
    private const val KEY_QUIET_ENABLED = "quiet_enabled"
    private const val KEY_QUIET_START_H = "quiet_start_h"
    private const val KEY_QUIET_START_M = "quiet_start_m"
    private const val KEY_QUIET_END_H = "quiet_end_h"
    private const val KEY_QUIET_END_M = "quiet_end_m"
    private const val KEY_MUTED_THREADS = "muted_threads"
    private const val KEY_PENDING_FCM_TOKEN = "pending_fcm_token"
    private const val KEY_OFFLINE_NOTIF_QUEUE = "offline_notif_queue"

    private val lock = Any()
    private val _preferences = MutableStateFlow(NotificationPreferences())
    val preferences: StateFlow<NotificationPreferences> = _preferences.asStateFlow()

    @Volatile
    private var appInForeground: Boolean = false

    @Volatile
    private var activeRoute: String = ""

    @Volatile
    private var activeChatChannel: String = ""

    fun init(context: Context) {
        _preferences.value = load(context)
    }

    fun load(context: Context): NotificationPreferences = synchronized(lock) {
        val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        NotificationPreferences(
            pushDirectMessages = p.getBoolean(KEY_PUSH_DM, true),
            inAppDirectMessages = p.getBoolean(KEY_INAPP_DM, true),
            pushSocial = p.getBoolean(KEY_PUSH_SOCIAL, true),
            inAppSocial = p.getBoolean(KEY_INAPP_SOCIAL, true),
            pushSecurity = p.getBoolean(KEY_PUSH_SECURITY, true),
            inAppSecurity = p.getBoolean(KEY_INAPP_SECURITY, true),
            pushDigests = p.getBoolean(KEY_PUSH_DIGEST, true),
            inAppDigests = p.getBoolean(KEY_INAPP_DIGEST, true),
            hideLockScreenPreview = p.getBoolean(KEY_HIDE_LOCK_PREVIEW, false),
            customSoundUri = p.getString(KEY_CUSTOM_SOUND_URI, "").orEmpty(),
            quietHoursEnabled = p.getBoolean(KEY_QUIET_ENABLED, false),
            quietStartHour = p.getInt(KEY_QUIET_START_H, 22).coerceIn(0, 23),
            quietStartMinute = p.getInt(KEY_QUIET_START_M, 0).coerceIn(0, 59),
            quietEndHour = p.getInt(KEY_QUIET_END_H, 7).coerceIn(0, 23),
            quietEndMinute = p.getInt(KEY_QUIET_END_M, 0).coerceIn(0, 59),
            mutedThreads = p.getStringSet(KEY_MUTED_THREADS, emptySet()).orEmpty().toSet()
        )
    }

    fun save(context: Context, prefs: NotificationPreferences) {
        synchronized(lock) {
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit(commit = true) {
                putBoolean(KEY_PUSH_DM, prefs.pushDirectMessages)
                putBoolean(KEY_INAPP_DM, prefs.inAppDirectMessages)
                putBoolean(KEY_PUSH_SOCIAL, prefs.pushSocial)
                putBoolean(KEY_INAPP_SOCIAL, prefs.inAppSocial)
                putBoolean(KEY_PUSH_SECURITY, prefs.pushSecurity)
                putBoolean(KEY_INAPP_SECURITY, prefs.inAppSecurity)
                putBoolean(KEY_PUSH_DIGEST, prefs.pushDigests)
                putBoolean(KEY_INAPP_DIGEST, prefs.inAppDigests)
                putBoolean(KEY_HIDE_LOCK_PREVIEW, prefs.hideLockScreenPreview)
                putString(KEY_CUSTOM_SOUND_URI, prefs.customSoundUri)
                putBoolean(KEY_QUIET_ENABLED, prefs.quietHoursEnabled)
                putInt(KEY_QUIET_START_H, prefs.quietStartHour.coerceIn(0, 23))
                putInt(KEY_QUIET_START_M, prefs.quietStartMinute.coerceIn(0, 59))
                putInt(KEY_QUIET_END_H, prefs.quietEndHour.coerceIn(0, 23))
                putInt(KEY_QUIET_END_M, prefs.quietEndMinute.coerceIn(0, 59))
                putStringSet(KEY_MUTED_THREADS, prefs.mutedThreads)
            }
            _preferences.value = prefs
        }
    }

    fun muteThread(context: Context, threadKey: String) {
        if (threadKey.isBlank()) return
        val current = load(context)
        save(context, current.copy(mutedThreads = current.mutedThreads + threadKey))
    }

    fun unmuteThread(context: Context, threadKey: String) {
        if (threadKey.isBlank()) return
        val current = load(context)
        save(context, current.copy(mutedThreads = current.mutedThreads - threadKey))
    }

    fun setAppForeground(inForeground: Boolean) {
        appInForeground = inForeground
    }

    fun setActiveScreen(route: String, chatChannel: String = "") {
        activeRoute = route
        activeChatChannel = chatChannel
    }

    /**
     * Suppresses disruptive push banners when the user is actively viewing the exact
     * target chat thread or notifications screen in the foreground (Telegram/Instagram UX).
     */
    fun isForegroundSuppressed(route: String, threadKey: String = "", channel: String = ""): Boolean {
        if (!appInForeground) return false
        if (activeRoute == "notifications") return true
        if (route == "team" && activeRoute == "team") {
            if (channel.isBlank() || activeChatChannel.isBlank()) return true
            if (channel.equals(activeChatChannel, ignoreCase = true)) return true
            if (threadKey.isNotBlank() && threadKey.contains(activeChatChannel, ignoreCase = true)) return true
        }
        return false
    }

    fun effectiveForRole(prefs: NotificationPreferences, role: String): NotificationPreferences {
        return if (role == com.example.data.model.UserRoles.OWNER) {
            prefs
        } else {
            prefs.copy(
                pushDirectMessages = true,
                inAppDirectMessages = true,
                pushSocial = true,
                inAppSocial = true,
                pushSecurity = true,
                inAppSecurity = true,
                pushDigests = true,
                inAppDigests = true
            )
        }
    }

    fun isPushEnabledForCategory(prefs: NotificationPreferences, category: String): Boolean = when (category) {
        NotificationCategories.DIRECT_MESSAGE -> prefs.pushDirectMessages
        NotificationCategories.SOCIAL_INTERACTION -> prefs.pushSocial
        NotificationCategories.SYSTEM_SECURITY -> prefs.pushSecurity
        NotificationCategories.DIGEST_SILENT -> prefs.pushDigests
        else -> true
    }

    fun isInAppEnabledForCategory(prefs: NotificationPreferences, category: String): Boolean = when (category) {
        NotificationCategories.DIRECT_MESSAGE -> prefs.inAppDirectMessages
        NotificationCategories.SOCIAL_INTERACTION -> prefs.inAppSocial
        NotificationCategories.SYSTEM_SECURITY -> prefs.inAppSecurity
        NotificationCategories.DIGEST_SILENT -> prefs.inAppDigests
        else -> true
    }

    /**
     * Evaluates whether a given local time falls inside the user's Quiet Hours / DND schedule.
     * Supports both same-day windows (e.g. 13:00–15:00) and overnight windows (e.g. 22:00–07:00).
     */
    fun isWithinQuietHours(hour: Int, minute: Int, prefs: NotificationPreferences): Boolean {
        if (!prefs.quietHoursEnabled) return false
        val nowMinutes = hour.coerceIn(0, 23) * 60 + minute.coerceIn(0, 59)
        val startMinutes = prefs.quietStartHour.coerceIn(0, 23) * 60 + prefs.quietStartMinute.coerceIn(0, 59)
        val endMinutes = prefs.quietEndHour.coerceIn(0, 23) * 60 + prefs.quietEndMinute.coerceIn(0, 59)
        if (startMinutes == endMinutes) return true
        return if (startMinutes < endMinutes) {
            nowMinutes in startMinutes until endMinutes
        } else {
            nowMinutes >= startMinutes || nowMinutes < endMinutes
        }
    }

    fun isQuietHoursNow(prefs: NotificationPreferences): Boolean {
        val cal = Calendar.getInstance()
        return isWithinQuietHours(
            hour = cal.get(Calendar.HOUR_OF_DAY),
            minute = cal.get(Calendar.MINUTE),
            prefs = prefs
        )
    }

    fun savePendingFcmToken(context: Context, token: String) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit(commit = true) {
            putString(KEY_PENDING_FCM_TOKEN, token)
        }
    }

    fun getPendingFcmToken(context: Context): String =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PENDING_FCM_TOKEN, "").orEmpty()

    /**
     * Stores incoming FCM payloads received while offline so they sync cleanly to the in-app feed
     * as soon as connectivity returns.
     */
    fun enqueueOfflineNotification(context: Context, item: AppNotificationItem) = synchronized(lock) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val arr = runCatching { JSONArray(prefs.getString(KEY_OFFLINE_NOTIF_QUEUE, "[]") ?: "[]") }
            .getOrElse { JSONArray() }
        val obj = JSONObject().apply {
            put("id", item.id)
            put("category", item.category)
            put("title", item.title)
            put("body", item.body)
            put("senderName", item.senderName)
            put("senderUid", item.senderUid)
            put("threadKey", item.threadKey)
            put("deepLinkRoute", item.deepLinkRoute)
            put("deepLinkChannel", item.deepLinkChannel)
            put("deepLinkTargetId", item.deepLinkTargetId)
        }
        arr.put(obj)
        val trimmed = JSONArray()
        val startIdx = (arr.length() - 30).coerceAtLeast(0)
        for (i in startIdx until arr.length()) {
            trimmed.put(arr.get(i))
        }
        prefs.edit(commit = true) { putString(KEY_OFFLINE_NOTIF_QUEUE, trimmed.toString()) }
    }

    fun drainOfflineNotifications(context: Context): List<AppNotificationItem> = synchronized(lock) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val arr = runCatching { JSONArray(prefs.getString(KEY_OFFLINE_NOTIF_QUEUE, "[]") ?: "[]") }
            .getOrElse { JSONArray() }
        if (arr.length() == 0) return emptyList()
        prefs.edit(commit = true) { remove(KEY_OFFLINE_NOTIF_QUEUE) }
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(
                    AppNotificationItem(
                        id = obj.optString("id"),
                        category = obj.optString("category", NotificationCategories.SOCIAL_INTERACTION),
                        title = obj.optString("title"),
                        body = obj.optString("body"),
                        senderName = obj.optString("senderName"),
                        senderUid = obj.optString("senderUid"),
                        threadKey = obj.optString("threadKey"),
                        deepLinkRoute = obj.optString("deepLinkRoute", "dashboard"),
                        deepLinkChannel = obj.optString("deepLinkChannel"),
                        deepLinkTargetId = obj.optString("deepLinkTargetId")
                    )
                )
            }
        }
    }
}
