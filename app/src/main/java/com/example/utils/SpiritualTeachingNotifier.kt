package com.example.utils

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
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
import android.provider.OpenableColumns
import android.util.Base64
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import com.example.MainActivity
import com.example.R
import com.example.data.model.BroadcastNotice
import com.example.data.model.ChatChannels
import com.example.data.model.GroupChatMessage
import com.example.data.model.SpiritualTeaching
import com.example.data.model.UserRoles
import org.json.JSONArray
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

/**
 * Lightweight descriptor of a newly submitted form (Inspection, Course Inspection, Training Report,
 * Monthly Audit Summary, or Monthly Action Plan) used to notify Owner & Admin in real time.
 */
data class FormSubmissionAlert(
    val uniqueKey: String,
    val formTypeLabel: String,
    val title: String,
    val subtitle: String,
    val submittedByUid: String,
    val createdAtSec: Long?,
    val targetRoute: String = "audit"
)

object SpiritualTeachingNotifier {

    // High-priority popup channels so Android guarantees heads-up banners, sound, vibration, and lock-screen visibility
    private const val CHANNEL_TEACHINGS_ID = "wku_spiritual_teachings_v3"
    private const val CHANNEL_TEACHINGS_NAME = "አዲስ መንፈሳዊ ትምህርቶች"
    private const val CHANNEL_TEACHINGS_DESC = "አዲስ መንፈሳዊ ትምህርት ሲለጠፍ በPopup፣ በLock Screen እና በማሳወቂያ ባር ላይ ያሳያል።"

    private const val CHANNEL_NOTICES_ID = "wku_notices_popup_v3"
    private const val CHANNEL_NOTICES_NAME = "ማስታወቂያዎች እና መልዕክቶች"
    private const val CHANNEL_NOTICES_DESC = "አዲስ ማስታወቂያ ወይም የቡድን ውይይት መልዕክት ሲደርስ በPopup፣ በLock Screen እና በማሳወቂያ ባር ላይ ያሳያል።"

    private const val CHANNEL_FORMS_ID = "wku_form_submissions_v1"
    private const val CHANNEL_FORMS_NAME = "አዲስ የተመዘገቡ ቅጾች"
    private const val CHANNEL_FORMS_DESC = "ኦዲተር ወይም ስራ አስፈጻሚ አዲስ ቅጽ ሲመዘግብ ለባለቤትና ለአስተዳዳሪ ማሳወቂያ ያሳያል።"

    private const val GROUP_TEACHINGS = "com.example.wku_audit.GROUP_TEACHINGS"
    private const val GROUP_MESSAGES = "com.example.wku_audit.GROUP_MESSAGES"
    private const val GROUP_FORMS = "com.example.wku_audit.GROUP_FORMS"
    private const val SUMMARY_ID_TEACHINGS = 9101
    private const val SUMMARY_ID_MESSAGES = 9102
    private const val SUMMARY_ID_FORMS = 9103
    private const val BRAND_ACCENT_COLOR = 0xFF1B365D.toInt()
    private const val GOLD_ACCENT_COLOR = 0xFFB8860B.toInt()
    private const val EMERALD_ACCENT_COLOR = 0xFF047857.toInt()

    private const val PREFS_NAME = "wku_spiritual_teaching_prefs"
    private const val MAX_NOTIF_AGE_SECONDS = 2L * 3600L
    private const val CLOCK_SKEW_GRACE_SECONDS = 15L

    // Persistent recent inbox preview lines + background user context
    private const val KEY_RECENT_TEACHING_LINES = "recent_teaching_summary_lines"
    private const val KEY_RECENT_MSG_LINES = "recent_msg_summary_lines"
    private const val KEY_RECENT_FORM_LINES = "recent_form_summary_lines"
    private const val KEY_BG_USER_UID = "bg_notif_user_uid"
    private const val KEY_BG_USER_ROLE = "bg_notif_user_role"
    private const val KEY_BG_CAN_ACCESS_EXEC_CHAT = "bg_notif_can_access_exec_chat"
    private const val KEY_BG_SERVICE_DEPT = "bg_notif_service_dept"
    private const val KEY_BG_ACADEMIC_DEPT = "bg_notif_academic_dept"

    private val notifLock = Any()

    @Volatile
    private var cachedAppLogo: Bitmap? = null

    data class SavedNotifUserContext(
        val uid: String,
        val role: String,
        val canAccessExecChat: Boolean,
        val serviceDepartment: String = "",
        val department: String = ""
    )

    private fun userKey(prefix: String, uid: String): String {
        val safe = uid.trim().ifBlank { "anon" }
        return "${prefix}_$safe"
    }

    private fun keyBaseline(uid: String) = userKey("notif_baseline_sec", uid)
    private fun keyInitTeachings(uid: String) = userKey("init_teach", uid)
    private fun keySeenTeachings(uid: String) = userKey("seen_teach", uid)
    private fun keyInitBroadcasts(uid: String) = userKey("init_bc", uid)
    private fun keySeenBroadcasts(uid: String) = userKey("seen_bc", uid)
    private fun keyInitChat(uid: String) = userKey("init_chat", uid)
    private fun keySeenChat(uid: String) = userKey("seen_chat", uid)
    private fun keyInitForms(uid: String) = userKey("init_forms", uid)
    private fun keySeenForms(uid: String) = userKey("seen_forms", uid)

    fun saveUserContext(
        context: Context,
        uid: String,
        role: String,
        canAccessExecChat: Boolean = false,
        serviceDepartment: String = "",
        department: String = ""
    ) {
        if (uid.isBlank()) return
        val appCtx = context.applicationContext
        val cleanServiceDept = serviceDepartment.trim()
        val cleanDept = department.trim()
        val changed = synchronized(notifLock) {
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val prevUid = prefs.getString(KEY_BG_USER_UID, "").orEmpty()
            val prevRole = prefs.getString(KEY_BG_USER_ROLE, "").orEmpty()
            val prevExec = prefs.getBoolean(KEY_BG_CAN_ACCESS_EXEC_CHAT, false)
            val prevServiceDept = prefs.getString(KEY_BG_SERVICE_DEPT, "").orEmpty()
            val prevDept = prefs.getString(KEY_BG_ACADEMIC_DEPT, "").orEmpty()
            val isFreshSignIn = prevUid != uid
            val nowSec = System.currentTimeMillis() / 1000L

            prefs.edit(commit = true) {
                putString(KEY_BG_USER_UID, uid)
                putString(KEY_BG_USER_ROLE, role)
                putBoolean(KEY_BG_CAN_ACCESS_EXEC_CHAT, canAccessExecChat)
                putString(KEY_BG_SERVICE_DEPT, cleanServiceDept)
                putString(KEY_BG_ACADEMIC_DEPT, cleanDept)
                if (isFreshSignIn) {
                    // Fresh sign-in or account switch: establish a brand-new baseline and require
                    // every stream's first snapshot to silently seed seen IDs without replaying history.
                    putLong(keyBaseline(uid), nowSec)
                    putBoolean(keyInitTeachings(uid), false)
                    putBoolean(keyInitBroadcasts(uid), false)
                    putBoolean(keyInitChat(uid), false)
                    putBoolean(keyInitForms(uid), false)
                    remove(KEY_RECENT_TEACHING_LINES)
                    remove(KEY_RECENT_MSG_LINES)
                    remove(KEY_RECENT_FORM_LINES)
                } else if (!prefs.contains(keyBaseline(uid))) {
                    putLong(keyBaseline(uid), nowSec)
                }
            }
            isFreshSignIn || prevRole != role || prevExec != canAccessExecChat ||
                prevServiceDept != cleanServiceDept || prevDept != cleanDept
        }
        if (changed) {
            com.example.WkuAuditApplication.refreshBackgroundListenersIfActive(appCtx)
        }
    }

    fun getSavedUserContext(context: Context): Pair<String, String> {
        val full = getFullUserContext(context)
        return full.uid to full.role
    }

    fun getFullUserContext(context: Context): SavedNotifUserContext {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return SavedNotifUserContext(
            uid = prefs.getString(KEY_BG_USER_UID, "").orEmpty(),
            role = prefs.getString(KEY_BG_USER_ROLE, UserRoles.VISITOR).orEmpty(),
            canAccessExecChat = prefs.getBoolean(KEY_BG_CAN_ACCESS_EXEC_CHAT, false),
            serviceDepartment = prefs.getString(KEY_BG_SERVICE_DEPT, "").orEmpty(),
            department = prefs.getString(KEY_BG_ACADEMIC_DEPT, "").orEmpty()
        )
    }

    fun clearUserContext(context: Context) {
        synchronized(notifLock) {
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit(commit = true) {
                remove(KEY_BG_USER_UID)
                remove(KEY_BG_USER_ROLE)
                remove(KEY_BG_CAN_ACCESS_EXEC_CHAT)
                remove(KEY_BG_SERVICE_DEPT)
                remove(KEY_BG_ACADEMIC_DEPT)
                remove(KEY_RECENT_TEACHING_LINES)
                remove(KEY_RECENT_MSG_LINES)
                remove(KEY_RECENT_FORM_LINES)
            }
        }
    }

    fun clearRecentSummaryBuffers(context: Context) {
        synchronized(notifLock) {
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
                remove(KEY_RECENT_TEACHING_LINES)
                remove(KEY_RECENT_MSG_LINES)
                remove(KEY_RECENT_FORM_LINES)
            }
        }
    }

    private fun appendSummaryLine(context: Context, prefKey: String, line: String): List<String> = synchronized(notifLock) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = runCatching {
            val arr = JSONArray(prefs.getString(prefKey, "[]") ?: "[]")
            buildList {
                for (i in 0 until arr.length()) {
                    arr.optString(i).takeIf { it.isNotBlank() }?.let { add(it) }
                }
            }
        }.getOrDefault(emptyList())
        val updated = (listOf(line) + existing.filterNot { it == line }).take(6)
        val arr = JSONArray()
        updated.forEach { arr.put(it) }
        prefs.edit(commit = true) { putString(prefKey, arr.toString()) }
        updated
    }

    private fun getAppLogoBitmap(context: Context): Bitmap? {
        cachedAppLogo?.let { if (!it.isRecycled) return it }
        return runCatching {
            val raw = BitmapFactory.decodeResource(context.resources, R.drawable.img_fellowship_logo)
                ?: return null
            val targetPx = (48 * context.resources.displayMetrics.density).toInt().coerceIn(96, 192)
            val scaled = raw.scale(targetPx, targetPx)
            if (scaled !== raw) raw.recycle()
            cachedAppLogo = scaled
            scaled
        }.getOrNull()
    }

    /**
     * Generates a crisp circular initial avatar for sender/author notifications.
     */
    private fun createCircularAvatarBitmap(context: Context, label: String, bgColor: Int): Bitmap {
        val sizePx = (48 * context.resources.displayMetrics.density).toInt().coerceIn(96, 160)
        val bitmap = createBitmap(sizePx, sizePx)
        val canvas = Canvas(bitmap)
        val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = bgColor
            style = Paint.Style.FILL
        }
        val radius = sizePx / 2f
        canvas.drawCircle(radius, radius, radius, circlePaint)

        val initial = label.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "W"
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = sizePx * 0.44f
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
        }
        val bounds = Rect()
        textPaint.getTextBounds(initial, 0, initial.length, bounds)
        val y = radius - bounds.exactCenterY()
        canvas.drawText(initial, radius, y, textPaint)
        return bitmap
    }

    private fun decodeBase64PreviewBitmap(base64: String): Bitmap? {
        if (base64.isBlank()) return null
        return runCatching {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        }.getOrNull()
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val defaultSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val vibration = longArrayOf(0L, 260L, 120L, 260L)

            if (manager.getNotificationChannel(CHANNEL_TEACHINGS_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_TEACHINGS_ID,
                    CHANNEL_TEACHINGS_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = CHANNEL_TEACHINGS_DESC
                    setShowBadge(true)
                    enableVibration(true)
                    vibrationPattern = vibration
                    enableLights(true)
                    lightColor = GOLD_ACCENT_COLOR
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    setSound(defaultSound, audioAttrs)
                }
                manager.createNotificationChannel(channel)
            }

            if (manager.getNotificationChannel(CHANNEL_NOTICES_ID) == null) {
                val msgChannel = NotificationChannel(
                    CHANNEL_NOTICES_ID,
                    CHANNEL_NOTICES_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = CHANNEL_NOTICES_DESC
                    setShowBadge(true)
                    enableVibration(true)
                    vibrationPattern = vibration
                    enableLights(true)
                    lightColor = BRAND_ACCENT_COLOR
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    setSound(defaultSound, audioAttrs)
                }
                manager.createNotificationChannel(msgChannel)
            }

            if (manager.getNotificationChannel(CHANNEL_FORMS_ID) == null) {
                val formChannel = NotificationChannel(
                    CHANNEL_FORMS_ID,
                    CHANNEL_FORMS_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = CHANNEL_FORMS_DESC
                    setShowBadge(true)
                    enableVibration(true)
                    vibrationPattern = vibration
                    enableLights(true)
                    lightColor = EMERALD_ACCENT_COLOR
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    setSound(defaultSound, audioAttrs)
                }
                manager.createNotificationChannel(formChannel)
            }
        }
    }

    private fun resolveEffectiveUid(prefs: SharedPreferences, explicitUid: String): String {
        return explicitUid.trim().ifBlank { prefs.getString(KEY_BG_USER_UID, "").orEmpty().trim() }
    }

    private fun ensureBaselineEpochSec(prefs: SharedPreferences, uid: String, nowSec: Long): Long {
        val key = keyBaseline(uid)
        val existing = prefs.getLong(key, 0L)
        if (existing > 0L) return existing
        prefs.edit(commit = true) { putLong(key, nowSec) }
        return nowSec
    }

    internal fun isCurrentNotificationTimestamp(createdAtSec: Long?, baselineSec: Long, nowSec: Long): Boolean {
        // Strict guard: never treat missing/zero timestamps as "new" so old records never replay on login.
        if (createdAtSec == null || createdAtSec <= 0L) return false
        val minAllowed = maxOf(baselineSec - CLOCK_SKEW_GRACE_SECONDS, nowSec - MAX_NOTIF_AGE_SECONDS)
        return createdAtSec >= minAllowed
    }

    private fun boundedSeenCopy(seenIds: Set<String>, prioritizeIds: List<String> = emptyList()): HashSet<String> {
        val copy = HashSet<String>(seenIds)
        if (copy.size <= 600) return copy
        val keep = HashSet<String>(450)
        prioritizeIds.forEach { if (it.isNotBlank()) keep.add(it) }
        for (id in copy) {
            if (keep.size >= 450) break
            keep.add(id)
        }
        return keep
    }

    /**
     * Checks newly synced spiritual teachings and fires heads-up popup, lock-screen,
     * and top notification bar alerts ONLY for current unseen posts created after this user's login baseline.
     * Delivered to ALL roles (Owner, Admin, Auditor, Sira Asfetsami, Maekel, Visitor).
     */
    fun notifyNewTeachingsIfAny(
        context: Context,
        teachings: List<SpiritualTeaching>,
        currentUserId: String = ""
    ) {
        if (teachings.isEmpty()) return
        ensureChannel(context)
        if (!hasNotificationPermission(context)) return

        val appCtx = context.applicationContext
        val toNotify: List<SpiritualTeaching> = synchronized(notifLock) {
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val uid = resolveEffectiveUid(prefs, currentUserId)
            if (uid.isBlank()) return
            val initKey = keyInitTeachings(uid)
            val seenKey = keySeenTeachings(uid)

            val initialized = prefs.getBoolean(initKey, false)
            val nowSec = System.currentTimeMillis() / 1000L
            val baselineSec = ensureBaselineEpochSec(prefs, uid, nowSec)
            val seenIds = HashSet<String>(prefs.getStringSet(seenKey, emptySet()) ?: emptySet())

            val validPosts = teachings.filter { it.id.isNotBlank() }
            if (validPosts.isEmpty()) return

            val unseen = validPosts.filter { it.id !in seenIds }
            if (unseen.isEmpty() && initialized) return

            validPosts.forEach { seenIds.add(it.id) }
            val updatedSet = boundedSeenCopy(seenIds, validPosts.map { it.id })
            prefs.edit(commit = true) {
                putBoolean(initKey, true)
                putStringSet(seenKey, updatedSet)
            }

            if (!initialized) {
                // First sync after login establishes baseline silently — NEVER replay historical teachings.
                emptyList()
            } else {
                unseen
                    .filter {
                        it.createdBy != uid &&
                            isCurrentNotificationTimestamp(it.createdAt?.seconds, baselineSec, nowSec)
                    }
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
                    .take(4)
            }
        }

        toNotify.forEach { post ->
            showHeadsUpNotification(appCtx, post)
        }
    }

    /**
     * Fires heads-up popup, lock-screen, and grouped top-bar notifications
     * ONLY for current unseen Broadcast announcements relevant to the signed-in user's role.
     * Delivered to ALL roles (including Visitors for targetTeam == "visitor").
     */
    fun notifyNewBroadcastsIfAny(
        context: Context,
        broadcasts: List<BroadcastNotice>,
        currentUserId: String,
        currentUserRole: String
    ) {
        if (broadcasts.isEmpty() || currentUserRole.isBlank()) return
        ensureChannel(context)
        if (!hasNotificationPermission(context)) return

        val relevant = broadcasts.filter { notice ->
            notice.id.isNotBlank() && isBroadcastRelevantToRole(notice.targetTeam, currentUserRole)
        }
        if (relevant.isEmpty()) return

        val appCtx = context.applicationContext
        val toNotify: List<BroadcastNotice> = synchronized(notifLock) {
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val uid = resolveEffectiveUid(prefs, currentUserId)
            if (uid.isBlank()) return
            val initKey = keyInitBroadcasts(uid)
            val seenKey = keySeenBroadcasts(uid)

            val initialized = prefs.getBoolean(initKey, false)
            val nowSec = System.currentTimeMillis() / 1000L
            val baselineSec = ensureBaselineEpochSec(prefs, uid, nowSec)
            val seenIds = HashSet<String>(prefs.getStringSet(seenKey, emptySet()) ?: emptySet())

            val unseen = relevant.filter { it.id !in seenIds }
            if (unseen.isEmpty() && initialized) return

            relevant.forEach { seenIds.add(it.id) }
            val updatedSet = boundedSeenCopy(seenIds, relevant.map { it.id })
            prefs.edit(commit = true) {
                putBoolean(initKey, true)
                putStringSet(seenKey, updatedSet)
            }

            if (!initialized) {
                // First sync after login establishes baseline silently — NEVER replay historical notices.
                emptyList()
            } else {
                unseen
                    .filter {
                        it.createdBy != uid &&
                            isCurrentNotificationTimestamp(it.createdAt?.seconds, baselineSec, nowSec)
                    }
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
                    .take(4)
            }
        }

        toNotify.forEach { notice ->
            showBroadcastHeadsUpNotification(appCtx, notice)
        }
    }

    /**
     * Fires heads-up popup, lock-screen, and grouped top-bar notifications
     * ONLY for Owner & Admin when new Group Chat messages arrive after login baseline.
     * Non-Owner/non-Admin roles receive Spiritual Teachings and Broadcast Notices ONLY.
     */
    fun notifyNewChatMessagesIfAny(
        context: Context,
        messages: List<GroupChatMessage>,
        currentUserId: String,
        currentUserRole: String = "",
        canAccessExecChat: Boolean = false
    ) {
        val isOwnerOrAdmin = currentUserRole == UserRoles.OWNER || currentUserRole == UserRoles.ADMIN
        if (!isOwnerOrAdmin || messages.isEmpty()) return
        ensureChannel(context)
        if (!hasNotificationPermission(context)) return

        val appCtx = context.applicationContext
        val effectiveExecAccess = canAccessExecChat || currentUserRole == UserRoles.OWNER
        val effectiveMaekelAccess = true

        val validMessages = messages.filter { it.id.isNotBlank() }
        if (validMessages.isEmpty()) return

        val incoming: List<GroupChatMessage> = synchronized(notifLock) {
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val uid = resolveEffectiveUid(prefs, currentUserId)
            if (uid.isBlank()) return
            val initKey = keyInitChat(uid)
            val seenKey = keySeenChat(uid)

            val initialized = prefs.getBoolean(initKey, false)
            val nowSec = System.currentTimeMillis() / 1000L
            val baselineSec = ensureBaselineEpochSec(prefs, uid, nowSec)
            val seenIds = HashSet<String>(prefs.getStringSet(seenKey, emptySet()) ?: emptySet())

            val unseen = validMessages.filter { it.id !in seenIds }
            if (unseen.isEmpty() && initialized) return

            validMessages.forEach { seenIds.add(it.id) }
            val updatedSet = boundedSeenCopy(seenIds, validMessages.map { it.id })
            prefs.edit(commit = true) {
                putBoolean(initKey, true)
                putStringSet(seenKey, updatedSet)
            }

            if (!initialized) {
                emptyList()
            } else {
                unseen
                    .filter { msg ->
                        val channelPermitted = when (msg.channel) {
                            ChatChannels.SIRA_ASFETSAMI -> effectiveExecAccess
                            ChatChannels.MAEKEL_GROUP -> effectiveMaekelAccess
                            else -> false
                        }
                        channelPermitted &&
                            msg.senderUid != uid &&
                            isCurrentNotificationTimestamp(msg.createdAt?.seconds, baselineSec, nowSec)
                    }
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
                    .take(4)
            }
        }

        incoming.forEach { msg ->
            showChatMessageHeadsUpNotification(appCtx, msg)
        }
    }

    /**
     * Notifies Owner & Admin ONLY whenever an Auditor or Sira Asfetsami registers/submits
     * a new form (Inspection, Course Inspection, Training Report, Monthly Summary, Monthly Action Plan).
     * Never replays historical forms on sign-in and never notifies about self-submissions.
     */
    fun notifyNewFormSubmissionsIfAny(
        context: Context,
        forms: List<FormSubmissionAlert>,
        currentUserId: String,
        currentUserRole: String
    ) {
        val isOwnerOrAdmin = currentUserRole == UserRoles.OWNER || currentUserRole == UserRoles.ADMIN
        if (!isOwnerOrAdmin || forms.isEmpty()) return
        ensureChannel(context)
        if (!hasNotificationPermission(context)) return

        val validForms = forms.filter { it.uniqueKey.isNotBlank() }
        if (validForms.isEmpty()) return

        val appCtx = context.applicationContext
        val incoming: List<FormSubmissionAlert> = synchronized(notifLock) {
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val uid = resolveEffectiveUid(prefs, currentUserId)
            if (uid.isBlank()) return
            val initKey = keyInitForms(uid)
            val seenKey = keySeenForms(uid)

            val initialized = prefs.getBoolean(initKey, false)
            val nowSec = System.currentTimeMillis() / 1000L
            val baselineSec = ensureBaselineEpochSec(prefs, uid, nowSec)
            val seenIds = HashSet<String>(prefs.getStringSet(seenKey, emptySet()) ?: emptySet())

            val unseen = validForms.filter { it.uniqueKey !in seenIds }
            if (unseen.isEmpty() && initialized) return

            validForms.forEach { seenIds.add(it.uniqueKey) }
            val updatedSet = boundedSeenCopy(seenIds, validForms.map { it.uniqueKey })
            prefs.edit(commit = true) {
                putBoolean(initKey, true)
                putStringSet(seenKey, updatedSet)
            }

            if (!initialized) {
                // First sync after login establishes baseline silently — NEVER replay historical forms.
                emptyList()
            } else {
                unseen
                    .filter { form ->
                        form.submittedByUid != uid &&
                            isCurrentNotificationTimestamp(form.createdAtSec, baselineSec, nowSec)
                    }
                    .sortedByDescending { it.createdAtSec ?: 0L }
                    .take(4)
            }
        }

        incoming.forEach { form ->
            showFormSubmissionHeadsUpNotification(appCtx, form)
        }
    }

    internal fun isBroadcastRelevantToRole(targetTeam: String, role: String): Boolean {
        return when (role) {
            UserRoles.OWNER, UserRoles.ADMIN -> true
            UserRoles.VISITOR -> targetTeam == "visitor"
            UserRoles.SIRA_ASFETSAMI -> targetTeam == "sira_asfetsami" || targetTeam == "all"
            UserRoles.MAEKEL -> targetTeam == "maekel" || targetTeam == "all"
            UserRoles.AUDITOR -> targetTeam !in listOf("sira_asfetsami", "maekel", "visitor")
            else -> targetTeam == "all"
        }
    }

    private fun buildPopupAndLockScreenNotification(
        context: Context,
        channelId: String,
        title: String,
        body: String,
        subText: String,
        whenMillis: Long,
        groupKey: String,
        category: String,
        largeIcon: Bitmap?,
        bigPicture: Bitmap?,
        pendingIntent: PendingIntent
    ): Notification {
        val defaultSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val vibration = longArrayOf(0L, 260L, 120L, 260L)

        val publicLockScreenNotification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_bell)
            .setColor(BRAND_ACCENT_COLOR)
            .setContentTitle(title)
            .setContentText(body)
            .setSubText(subText)
            .setWhen(whenMillis)
            .setShowWhen(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()

        val style: NotificationCompat.Style = if (bigPicture != null) {
            NotificationCompat.BigPictureStyle()
                .bigPicture(bigPicture)
                .bigLargeIcon(null as Bitmap?)
                .setBigContentTitle(title)
                .setSummaryText(body)
        } else {
            NotificationCompat.BigTextStyle()
                .setBigContentTitle(title)
                .bigText(body)
                .setSummaryText(subText)
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_bell)
            .setColor(BRAND_ACCENT_COLOR)
            .setContentTitle(title)
            .setContentText(body)
            .setSubText(subText)
            .setTicker("$title — $body")
            .setWhen(whenMillis)
            .setShowWhen(true)
            .setStyle(style)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(category)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPublicVersion(publicLockScreenNotification)
            .setSound(defaultSound)
            .setVibrate(vibration)
            .setLights(BRAND_ACCENT_COLOR, 600, 1000)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setOnlyAlertOnce(false)
            .setGroup(groupKey)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(
                R.drawable.ic_notification_bell,
                "ክፈት",
                pendingIntent
            )

        (largeIcon ?: getAppLogoBitmap(context))?.let { builder.setLargeIcon(it) }
        return builder.build()
    }

    private fun postStackedGroupSummary(
        context: Context,
        channelId: String,
        groupKey: String,
        summaryId: Int,
        prefKey: String,
        groupTitle: String,
        latestLine: String,
        openRoute: String
    ) {
        val lines = appendSummaryLine(context, prefKey, latestLine)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("open_route", openRoute)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            summaryId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val inboxStyle = NotificationCompat.InboxStyle()
            .setBigContentTitle("$groupTitle • ${lines.size} አዳዲስ")
            .setSummaryText("${context.getString(R.string.app_name)} • ${lines.size} አዳዲስ መልዕክቶች")
        lines.take(5).forEach { inboxStyle.addLine(it) }

        val summary = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_bell)
            .setColor(BRAND_ACCENT_COLOR)
            .setContentTitle("$groupTitle (${lines.size})")
            .setContentText(latestLine)
            .setSubText("${lines.size} አዳዲስ")
            .setNumber(lines.size)
            .setStyle(inboxStyle)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setGroup(groupKey)
            .setGroupSummary(true)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        postNotificationSafe(context, summaryId, summary)
    }

    fun showFormSubmissionHeadsUpNotification(context: Context, form: FormSubmissionAlert) {
        if (!hasNotificationPermission(context)) return
        ensureChannel(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("open_route", form.targetRoute)
        }
        val reqCode = ("form_" + form.uniqueKey).hashCode().takeIf { it != 0 } ?: 4001
        val pendingIntent = PendingIntent.getActivity(
            context,
            reqCode,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = "አዲስ ${form.formTypeLabel}"
        val body = listOf(form.title, form.subtitle)
            .filter { it.isNotBlank() }
            .joinToString(" • ")
            .ifBlank { "አዲስ ቅጽ ተመዝግቧል" }
            .take(280)
        val whenMs = (form.createdAtSec ?: (System.currentTimeMillis() / 1000L)) * 1000L
        val avatar = createCircularAvatarBitmap(context, form.formTypeLabel, EMERALD_ACCENT_COLOR)

        val notification = buildPopupAndLockScreenNotification(
            context = context,
            channelId = CHANNEL_FORMS_ID,
            title = title,
            body = body,
            subText = "አዲስ የተመዘገበ ቅጽ",
            whenMillis = whenMs,
            groupKey = GROUP_FORMS,
            category = NotificationCompat.CATEGORY_STATUS,
            largeIcon = avatar,
            bigPicture = null,
            pendingIntent = pendingIntent
        )
        postNotificationSafe(context, reqCode, notification)
        postStackedGroupSummary(
            context = context,
            channelId = CHANNEL_FORMS_ID,
            groupKey = GROUP_FORMS,
            summaryId = SUMMARY_ID_FORMS,
            prefKey = KEY_RECENT_FORM_LINES,
            groupTitle = CHANNEL_FORMS_NAME,
            latestLine = "$title: ${body.take(80)}",
            openRoute = form.targetRoute
        )
    }

    fun showBroadcastHeadsUpNotification(context: Context, notice: BroadcastNotice) {
        if (!hasNotificationPermission(context)) return
        ensureChannel(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("open_route", if (notice.targetTeam == "visitor") "dashboard" else "team")
        }
        val reqCode = ("bc_" + notice.id).hashCode().takeIf { it != 0 } ?: 2001
        val pendingIntent = PendingIntent.getActivity(
            context,
            reqCode,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val urgentTag = if (notice.priority == "urgent") "አስቸኳይ • " else ""
        val title = "${urgentTag}${notice.title.ifBlank { "ማስታወቂያ" }}"
        val body = notice.message.take(280)
        val whenMs = notice.createdAt?.toDate()?.time ?: System.currentTimeMillis()
        val subText = if (notice.authorName.isNotBlank()) "ማስታወቂያ • ${notice.authorName}" else "ማስታወቂያ"
        val avatar = createCircularAvatarBitmap(
            context = context,
            label = notice.authorName.ifBlank { title },
            bgColor = if (notice.priority == "urgent") 0xFFB71C1C.toInt() else BRAND_ACCENT_COLOR
        )

        val notification = buildPopupAndLockScreenNotification(
            context = context,
            channelId = CHANNEL_NOTICES_ID,
            title = title,
            body = body,
            subText = subText,
            whenMillis = whenMs,
            groupKey = GROUP_MESSAGES,
            category = NotificationCompat.CATEGORY_MESSAGE,
            largeIcon = avatar,
            bigPicture = null,
            pendingIntent = pendingIntent
        )
        postNotificationSafe(context, reqCode, notification)
        postStackedGroupSummary(
            context = context,
            channelId = CHANNEL_NOTICES_ID,
            groupKey = GROUP_MESSAGES,
            summaryId = SUMMARY_ID_MESSAGES,
            prefKey = KEY_RECENT_MSG_LINES,
            groupTitle = CHANNEL_NOTICES_NAME,
            latestLine = "$title: ${body.take(80)}",
            openRoute = if (notice.targetTeam == "visitor") "dashboard" else "team"
        )
    }

    fun showChatMessageHeadsUpNotification(context: Context, msg: GroupChatMessage) {
        if (!hasNotificationPermission(context)) return
        ensureChannel(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("open_route", "team")
        }
        val reqCode = ("chat_" + msg.id).hashCode().takeIf { it != 0 } ?: 3001
        val pendingIntent = PendingIntent.getActivity(
            context,
            reqCode,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val channelLabel = when (msg.channel) {
            ChatChannels.MAEKEL_GROUP -> "የማዕከል ውይይት"
            else -> "የስራ አስፈጻሚ ውይይት"
        }
        val typeLabel = when (msg.messageType) {
            "photo" -> "[ፎቶ] "
            "audio" -> "[ድምፅ] "
            "file" -> "[ፋይል] "
            else -> ""
        }
        val sender = msg.senderName.ifBlank { "አባል" }
        val bodyText = (typeLabel + msg.text.ifBlank { msg.attachmentName.ifBlank { "አዲስ መልዕክት" } }).take(280)
        val whenMs = msg.createdAt?.toDate()?.time ?: System.currentTimeMillis()
        val avatar = createCircularAvatarBitmap(context, sender, 0xFF1565C0.toInt())

        val notification = buildPopupAndLockScreenNotification(
            context = context,
            channelId = CHANNEL_NOTICES_ID,
            title = sender,
            body = bodyText,
            subText = channelLabel,
            whenMillis = whenMs,
            groupKey = GROUP_MESSAGES,
            category = NotificationCompat.CATEGORY_MESSAGE,
            largeIcon = avatar,
            bigPicture = null,
            pendingIntent = pendingIntent
        )
        postNotificationSafe(context, reqCode, notification)
        postStackedGroupSummary(
            context = context,
            channelId = CHANNEL_NOTICES_ID,
            groupKey = GROUP_MESSAGES,
            summaryId = SUMMARY_ID_MESSAGES,
            prefKey = KEY_RECENT_MSG_LINES,
            groupTitle = CHANNEL_NOTICES_NAME,
            latestLine = "$sender: ${bodyText.take(80)}",
            openRoute = "team"
        )
    }

    fun showHeadsUpNotification(context: Context, teaching: SpiritualTeaching) {
        if (!hasNotificationPermission(context)) return
        ensureChannel(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("open_route", "dashboard")
        }
        val reqCode = ("teach_" + teaching.id).hashCode().takeIf { it != 0 } ?: 1001
        val pendingIntent = PendingIntent.getActivity(
            context,
            reqCode,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val mediaTags = buildList {
            if (teaching.audioBase64.isNotBlank() || teaching.audioLocalPath.isNotBlank() || teaching.audioUrl.isNotBlank()) add("ድምፅ")
            if (teaching.photoBase64.isNotBlank()) add("ፎቶ")
            if (teaching.linkUrl.isNotBlank()) add("ሊንክ")
        }
        val prefix = if (mediaTags.isNotEmpty()) "[${mediaTags.joinToString(" • ")}] " else ""
        val previewBody = (prefix + teaching.bodyText.ifBlank { teaching.category }).take(260)
        val title = teaching.title.ifBlank { "አዲስ መንፈሳዊ ትምህርት" }
        val whenMs = teaching.createdAt?.toDate()?.time ?: System.currentTimeMillis()
        val subText = "መንፈሳዊ ትምህርት • ${teaching.category.ifBlank { "አዲስ" }}"
        val photoPreview = decodeBase64PreviewBitmap(teaching.photoBase64)

        val notification = buildPopupAndLockScreenNotification(
            context = context,
            channelId = CHANNEL_TEACHINGS_ID,
            title = title,
            body = previewBody,
            subText = subText,
            whenMillis = whenMs,
            groupKey = GROUP_TEACHINGS,
            category = NotificationCompat.CATEGORY_RECOMMENDATION,
            largeIcon = photoPreview ?: getAppLogoBitmap(context),
            bigPicture = photoPreview,
            pendingIntent = pendingIntent
        )
        postNotificationSafe(context, reqCode, notification)
        postStackedGroupSummary(
            context = context,
            channelId = CHANNEL_TEACHINGS_ID,
            groupKey = GROUP_TEACHINGS,
            summaryId = SUMMARY_ID_TEACHINGS,
            prefKey = KEY_RECENT_TEACHING_LINES,
            groupTitle = CHANNEL_TEACHINGS_NAME,
            latestLine = "$title — ${previewBody.take(80)}",
            openRoute = "dashboard"
        )
    }

    private fun postNotificationSafe(
        context: Context,
        notificationId: Int,
        notification: Notification
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        }
    }

    const val MAX_AUDIO_UPLOAD_BYTES: Long = 50L * 1024L * 1024L // 50 MB
    private const val INLINE_BASE64_LIMIT_BYTES: Long = 420_000L

    data class AudioReadResult(
        val fileName: String,
        val base64: String,
        val localPath: String = "",
        val sizeBytes: Long = 0L
    )

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        return when {
            bytes >= 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f ሜ.ባ", bytes.toDouble() / (1024.0 * 1024.0))
            bytes >= 1024L -> "${bytes / 1024L} ኪ.ባ"
            else -> "$bytes ባ"
        }
    }

    /**
     * Reads an audio or media file up to 50 MB.
     * - Files <= 420 KB are also Base64-encoded for instant cross-device Firestore playback.
     * - Files 420 KB .. 50 MB are persisted locally in app storage (`filesDir/wku_media`)
     *   so Firestore documents remain safely within the 1 MiB limit while playback works offline.
     */
    fun readAudioUpTo50Mb(
        context: Context,
        uri: Uri,
        maxBytes: Long = MAX_AUDIO_UPLOAD_BYTES
    ): Result<AudioReadResult> {
        return try {
            val resolver = context.contentResolver
            var name = "audio_clip.mp3"
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) name = c.getString(idx)?.takeIf { it.isNotBlank() } ?: name
                }
            }
            val safeName = name.replace(Regex("[^a-zA-Z0-9._-]"), "_").takeLast(60).ifBlank { "audio.mp3" }
            val mediaDir = File(context.filesDir, "wku_media").apply { mkdirs() }
            val targetFile = File(mediaDir, "aud_${System.currentTimeMillis()}_$safeName")

            var totalBytes = 0L
            val inlineBaos = ByteArrayOutputStream()
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(targetFile).use { out ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        totalBytes += read
                        if (totalBytes > maxBytes) {
                            runCatching { targetFile.delete() }
                            return Result.failure(
                                IllegalArgumentException("የድምፅ ፋይሉ ከ50 ሜ.ባ በላይ ነው። እባክዎ 50 ሜ.ባ ወይም ከዚያ በታች ፋይል ይምረጡ።")
                            )
                        }
                        out.write(buf, 0, read)
                        if (totalBytes <= INLINE_BASE64_LIMIT_BYTES) {
                            inlineBaos.write(buf, 0, read)
                        }
                    }
                }
            } ?: return Result.failure(IllegalStateException("የድምፅ ፋይሉን መክፈት አልተቻለም።"))

            if (totalBytes == 0L) {
                runCatching { targetFile.delete() }
                return Result.failure(IllegalArgumentException("የተመረጠው ፋይል ባዶ ነው።"))
            }

            val inlineBase64 = if (totalBytes <= INLINE_BASE64_LIMIT_BYTES) {
                Base64.encodeToString(inlineBaos.toByteArray(), Base64.NO_WRAP)
            } else {
                ""
            }
            Result.success(
                AudioReadResult(
                    fileName = name,
                    base64 = inlineBase64,
                    localPath = targetFile.absolutePath,
                    sizeBytes = totalBytes
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun readSmallAudioToBase64(
        context: Context,
        uri: Uri,
        maxBytes: Int = 420_000
    ): Result<AudioReadResult> = readAudioUpTo50Mb(context, uri, maxBytes.toLong())

    fun decodeBase64AudioToCacheFile(context: Context, teachingId: String, base64: String): File? {
        if (base64.isBlank()) return null
        return try {
            val dir = File(context.cacheDir, "teaching_audio").apply { mkdirs() }
            val safeId = teachingId.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "clip" }
            val file = File(dir, "$safeId.audio")
            if (!file.exists() || file.length() == 0L) {
                val bytes = Base64.decode(base64, Base64.DEFAULT)
                FileOutputStream(file).use { it.write(bytes) }
            }
            file
        } catch (_: Exception) {
            null
        }
    }
}
