package com.example.utils

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.example.MainActivity
import com.example.R
import com.example.data.model.BreadMerchantLog
import com.example.data.model.CourseInspectionReport
import com.example.data.model.DepartmentAnnualDocument
import com.example.data.model.ExecutiveOfficeIds
import com.example.data.model.FinanceLedgerEntry
import com.example.data.model.GibiGubaeDepartment
import com.example.data.model.InspectionReport
import com.example.data.model.MonthlyActionPlan
import com.example.data.model.SystemSettings
import com.example.data.model.TrainingReport
import com.example.data.model.UserRoles

private val reminderLock = Any()

/**
 * Represents a live actionable deadline or overdue reminder derived from Ethiopian calendar dates
 * and active Firestore records (Monthly Action Plans, Month-End Close, Inspection/Course/Training
 * deadlines, Fasting Bread Dube, and Unsettled Expense Receipts).
 */
data class ActiveDeadlineReminder(
    val id: String,
    val titleAmharic: String,
    val messageAmharic: String,
    val targetRoute: String,
    val isUrgent: Boolean
)

/**
 * Local notification engine for automated Ethiopian-calendar submission & overdue reminders (የጊዜ ገደብ ማስታወሻ):
 * Role Routing:
 * - Admin & Owner: ALL reminders (Monthly Plan, Month-End, Inspection/Course/Training, Fasting Bread Dube, Unsettled Expenses)
 * - Sira Asfetsami (ሥራ አስፈጻሚ): Monthly Action Plan submission deadline reminder ONLY
 * - Auditor (ኦዲተር): Inspection, Course Inspection, and Training Report deadline notifications ONLY
 * - Visitor (ጎብኚ): None (Visitors receive Spiritual Teachings notifications only)
 */
object DeadlineReminderManager {

    private const val CHANNEL_REMINDERS_ID = "wku_deadline_reminders_v1"
    private const val CHANNEL_REMINDERS_NAME = "የጊዜ ገደብ እና ውዝፍ ማስታወሻዎች"
    private const val CHANNEL_REMINDERS_DESC =
        "የወርሐዊ ዕቅድ መጨረሻ ቀን፣ የኢንስፔክሽን/ኮርስ/ስልጠና ሪፖርት ጊዜ ገደብ፣ የዳቦ ዱቤ እና ያልተወራረዱ ደረሰኞች አውቶማቲክ ማስታወሻ።"

    private const val GROUP_REMINDERS = "com.example.wku_audit.GROUP_DEADLINE_REMINDERS"
    private const val PREFS_NAME = "wku_deadline_reminder_prefs"
    private const val ACCENT_CRIMSON = 0xFFB91C1C.toInt()
    private const val ACCENT_GOLD = 0xFFB45309.toInt()

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (manager.getNotificationChannel(CHANNEL_REMINDERS_ID) != null) return

            val defaultSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val vibration = longArrayOf(0L, 280L, 120L, 280L)

            val channel = NotificationChannel(
                CHANNEL_REMINDERS_ID,
                CHANNEL_REMINDERS_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = CHANNEL_REMINDERS_DESC
                setShowBadge(true)
                enableVibration(true)
                vibrationPattern = vibration
                enableLights(true)
                lightColor = ACCENT_GOLD
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setSound(defaultSound, audioAttrs)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun matchesCurrentEthMonth(rawDate: String, today: EthiopianDate): Boolean {
        val t = rawDate.trim()
        if (t.isBlank()) return false
        if (t.contains(today.monthAmharic)) return true
        val monthPad = today.month.toString().padStart(2, '0')
        return t.contains("${today.year}-$monthPad") || t.contains("${today.year}/$monthPad")
    }

    /**
     * Pure evaluator returning all currently active Ethiopian-calendar deadline & overdue reminders
     * strictly filtered for the signed-in user role.
     */
    fun evaluateActiveReminders(
        settings: SystemSettings,
        departments: List<GibiGubaeDepartment>,
        monthlyPlans: List<MonthlyActionPlan>,
        financeLedger: List<FinanceLedgerEntry>,
        breadMerchantLogs: List<BreadMerchantLog>,
        currentUserRole: String,
        inspectionReports: List<InspectionReport> = emptyList(),
        courseInspectionReports: List<CourseInspectionReport> = emptyList(),
        trainingReports: List<TrainingReport> = emptyList(),
        today: EthiopianDate = EthiopianCalendarUtils.today()
    ): List<ActiveDeadlineReminder> {
        // Deadline & overdue reminder notifications are delivered strictly to Owner & Admin.
        // All other roles (Auditor, Sira Asfetsami, Maekel, Visitor) receive Spiritual Teachings & Notices ONLY.
        val isOwnerOrAdmin = currentUserRole == UserRoles.OWNER || currentUserRole == UserRoles.ADMIN
        if (!isOwnerOrAdmin) return emptyList()

        val isSiraAsfetsami = false
        val isAuditor = false

        val reminders = mutableListOf<ActiveDeadlineReminder>()
        val remainingDaysInMonth = EthiopianCalendarUtils.daysRemainingInMonth(today)

        // 2. Inspection, Course Inspection, and Training Report Deadline Notifications
        //    Sent ONLY to Owner, Admin, and Auditor (ኦዲተር)
        val canReceiveAuditorDeadlines = isOwnerOrAdmin || isAuditor
        if (canReceiveAuditorDeadlines) {
            val isClosingHalfOfMonth = today.month == 13 || today.day >= 20
            val isMonthEndWindow = EthiopianCalendarUtils.isMonthEndReminderWindow(today)

            // 2a. Meeting Inspection Deadline (ስብሰባ ኢንስፔክሽን)
            val thisMonthInspections = inspectionReports.count { matchesCurrentEthMonth(it.meetingDate, today) }
            val openHighRiskInspections = inspectionReports.count {
                it.riskRating == "high" && it.status != "resolved"
            }
            if ((isClosingHalfOfMonth && thisMonthInspections == 0) || (isMonthEndWindow && openHighRiskInspections > 0)) {
                val msg = if (thisMonthInspections == 0) {
                    "በ${today.monthAmharic} ወር የስብሰባ ኢንስፔክሽን ሪፖርት ገና አልገባም ($remainingDaysInMonth ቀን ቀሪ)። እባክዎ ከወር መጨረሻ በፊት ያስገቡ።"
                } else {
                    "$openHighRiskInspections ከፍተኛ ስጋት ያላቸው ያልተዘጉ የኢንስፔክሽን ግኝቶች አሉ ($remainingDaysInMonth ቀን ቀሪ)።"
                }
                reminders.add(
                    ActiveDeadlineReminder(
                        id = "auditor_inspection_deadline_${today.dayKey()}",
                        titleAmharic = "የኢንስፔክሽን ሪፖርት ጊዜ ገደብ ማስታወሻ (${today.monthAmharic})",
                        messageAmharic = msg,
                        targetRoute = "audit",
                        isUrgent = isMonthEndWindow || openHighRiskInspections > 0
                    )
                )
            }

            // 2b. Course Inspection Deadline (የኮርስ መርሃግብር ኢንስፔክሽን)
            val thisMonthCourses = courseInspectionReports.count { matchesCurrentEthMonth(it.reportDate, today) }
            if (isClosingHalfOfMonth && thisMonthCourses == 0) {
                reminders.add(
                    ActiveDeadlineReminder(
                        id = "auditor_course_deadline_${today.dayKey()}",
                        titleAmharic = "የኮርስ ኢንስፔክሽን ሪፖርት ጊዜ ገደብ (${today.monthAmharic})",
                        messageAmharic = "በ${today.monthAmharic} ወር የኮርስ መርሃግብር ኢንስፔክሽን ቅጽ ገና አልተሞላም ($remainingDaysInMonth ቀን ቀሪ)። እባክዎ ፍተሻውን ያስገቡ።",
                        targetRoute = "audit",
                        isUrgent = isMonthEndWindow
                    )
                )
            }

            // 2c. Training Report Deadline (የስልጠና ሪፖርት)
            val thisMonthTrainings = trainingReports.count { matchesCurrentEthMonth(it.trainingDate, today) }
            val trainingsNeedingFollowUp = trainingReports.count { it.overallRating == "needs_improvement" }
            if ((isMonthEndWindow && thisMonthTrainings == 0) || (isMonthEndWindow && trainingsNeedingFollowUp > 0)) {
                val msg = if (trainingsNeedingFollowUp > 0) {
                    "$trainingsNeedingFollowUp ማሻሻያ የሚሹ የስልጠና ሪፖርቶች አሉ ($remainingDaysInMonth ቀን ቀሪ)። እባክዎ ክትትል ያድርጉ።"
                } else {
                    "በ${today.monthAmharic} ወር የተሰጠ ስልጠና ካለ የስልጠና ሪፖርት ከወር መጨረሻ ($remainingDaysInMonth ቀን ቀሪ) በፊት ያስገቡ።"
                }
                reminders.add(
                    ActiveDeadlineReminder(
                        id = "auditor_training_deadline_${today.dayKey()}",
                        titleAmharic = "የስልጠና ሪፖርት ጊዜ ገደብ ማስታወሻ (${today.monthAmharic})",
                        messageAmharic = msg,
                        targetRoute = "audit",
                        isUrgent = isMonthEndWindow
                    )
                )
            }
        }

        // 3. End of Ethiopian Month Summary Close Reminder — Owner & Admin ONLY
        if (isOwnerOrAdmin && EthiopianCalendarUtils.isMonthEndReminderWindow(today)) {
            reminders.add(
                ActiveDeadlineReminder(
                    id = "month_end_${today.monthKey()}_${today.dayKey()}",
                    titleAmharic = "የ${today.monthAmharic} ወር መጨረሻ ሪፖርት ማስታወሻ",
                    messageAmharic = "ዛሬ ${today.formatted()} ነው ($remainingDaysInMonth ቀን ቀሪ)። እባክዎ የወርሐዊ ኦዲት ማጠቃለያ፣ ኢንስፔክሽን እና የፋይናንስ ሪፖርቶችን ያጠናቅቁ።",
                    targetRoute = "audit",
                    isUrgent = remainingDaysInMonth <= 1
                )
            )
        }

        // 4. Overdue Fasting Bread Merchant Credit (ዱቤ) — Owner & Admin ONLY
        if (isOwnerOrAdmin) {
            val overdueMerchants = breadMerchantLogs.filter { !it.settled && it.unpaidCreditToday > 0.0 }
            if (overdueMerchants.isNotEmpty()) {
                val totalDube = overdueMerchants.sumOf { it.unpaidCreditToday }
                val sampleNames = overdueMerchants.mapNotNull { it.merchantName.takeIf(String::isNotBlank) }
                    .distinct()
                    .take(3)
                    .joinToString("፣ ")
                val namesPart = if (sampleNames.isNotBlank()) " ($sampleNames)" else ""
                reminders.add(
                    ActiveDeadlineReminder(
                        id = "bread_dube_overdue_${today.dayKey()}",
                        titleAmharic = "ያልተከፈለ የጾም ዳቦ ነጋዴ ዱቤ ማስታወሻ",
                        messageAmharic = "${overdueMerchants.size} የዱቤ መዝገቦች$namesPart ጠቅላላ ${MediaAndExportUtils.formatBirr(totalDube)} ገና አልተወራረዱም።",
                        targetRoute = "bread",
                        isUrgent = true
                    )
                )
            }
        }

        // 5. Overdue Unsettled Expense Receipts (ያልተወራረዱ የወጪ ደረሰኞች) — Owner & Admin ONLY
        if (isOwnerOrAdmin) {
            val unsettledExpenses = financeLedger.filter {
                it.entryType.equals("expense", ignoreCase = true) && !it.settledFlag
            }
            if (unsettledExpenses.isNotEmpty()) {
                val totalUnsettled = unsettledExpenses.sumOf { it.amount }
                reminders.add(
                    ActiveDeadlineReminder(
                        id = "expense_unsettled_overdue_${today.dayKey()}",
                        titleAmharic = "ያልተወራረዱ የወጪ ደረሰኞች ማስታወሻ",
                        messageAmharic = "${unsettledExpenses.size} የወጪ ደረሰኞች (${MediaAndExportUtils.formatBirr(totalUnsettled)}) ገና አልተወራረዱም። እባክዎ ኦዲትና ማረጋገጫ ያከናውኑ።",
                        targetRoute = "audit",
                        isUrgent = true
                    )
                )
            }
        }

        return reminders
    }

    /**
     * Evaluates active reminders and dispatches high-priority local notifications (popup heads-up,
     * lock screen, and status bar), deduplicated per Ethiopian calendar day so users are never spammed.
     */
    fun evaluateAndNotifyReminders(
        context: Context,
        settings: SystemSettings,
        departments: List<GibiGubaeDepartment>,
        monthlyPlans: List<MonthlyActionPlan>,
        financeLedger: List<FinanceLedgerEntry>,
        breadMerchantLogs: List<BreadMerchantLog>,
        currentUserRole: String,
        inspectionReports: List<InspectionReport> = emptyList(),
        courseInspectionReports: List<CourseInspectionReport> = emptyList(),
        trainingReports: List<TrainingReport> = emptyList(),
        today: EthiopianDate = EthiopianCalendarUtils.today()
    ): List<ActiveDeadlineReminder> {
        val active = evaluateActiveReminders(
            settings = settings,
            departments = departments,
            monthlyPlans = monthlyPlans,
            financeLedger = financeLedger,
            breadMerchantLogs = breadMerchantLogs,
            currentUserRole = currentUserRole,
            inspectionReports = inspectionReports,
            courseInspectionReports = courseInspectionReports,
            trainingReports = trainingReports,
            today = today
        )
        if (active.isEmpty()) return active

        ensureChannel(context)
        if (!hasNotificationPermission(context)) return active

        val appCtx = context.applicationContext
        val toFire = synchronized(reminderLock) {
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val firedKeys = HashSet<String>(prefs.getStringSet("fired_reminder_keys", emptySet()) ?: emptySet())
            val todayPrefix = today.dayKey()

            // Keep only recent keys to avoid unbounded SharedPreferences growth
            if (firedKeys.size > 60) {
                firedKeys.retainAll { it.contains(todayPrefix) }
            }

            val pending = mutableListOf<Pair<Int, ActiveDeadlineReminder>>()
            active.forEachIndexed { idx, reminder ->
                if (reminder.id !in firedKeys) {
                    firedKeys.add(reminder.id)
                    pending.add(idx to reminder)
                }
            }
            if (pending.isNotEmpty()) {
                prefs.edit(commit = true) { putStringSet("fired_reminder_keys", HashSet(firedKeys)) }
            }
            pending
        }
        toFire.forEach { (idx, reminder) ->
            postReminderNotification(appCtx, reminder, 7400 + idx)
        }
        return active
    }

    /**
     * Pure evaluator for Annual Plan & Budget Document scheduled workflow reminders:
     * - Sira Asfetsami: notifies ONLY about due/overdue tasks matching their assigned department.
     * - Owner, Admin, Maekel: notifies about due/overdue tasks across ALL 10 departments.
     * - Auditor & Visitor: none.
     */
    fun evaluateAnnualPlanScheduleReminders(
        annualDocuments: List<DepartmentAnnualDocument>,
        departments: List<GibiGubaeDepartment>,
        currentUserRole: String,
        userServiceDepartment: String = "",
        userDepartment: String = "",
        today: EthiopianDate = EthiopianCalendarUtils.today()
    ): List<ActiveDeadlineReminder> {
        val isFullViewer = currentUserRole == UserRoles.OWNER ||
            currentUserRole == UserRoles.ADMIN ||
            currentUserRole == UserRoles.MAEKEL
        val isSiraAsfetsami = currentUserRole == UserRoles.SIRA_ASFETSAMI
        if (!isFullViewer && !isSiraAsfetsami) return emptyList()
        if (annualDocuments.isEmpty()) return emptyList()

        val deptById = departments.associateBy { it.id }
        val relevantDocs = if (isSiraAsfetsami) {
            annualDocuments.filter { doc ->
                val matchedDept = deptById[doc.departmentId]
                AnnualPlanAnalyzer.matchesDepartmentFields(
                    userServiceDept = userServiceDepartment,
                    userAcademicOrDept = userDepartment,
                    deptId = doc.departmentId,
                    deptCode = matchedDept?.code.orEmpty(),
                    deptAmharicName = matchedDept?.amharicName?.ifBlank { doc.departmentName } ?: doc.departmentName,
                    deptEnglishName = matchedDept?.englishName.orEmpty()
                )
            }
        } else {
            annualDocuments
        }

        if (relevantDocs.isEmpty()) return emptyList()

        val dueItemsByDept = linkedMapOf<String, MutableList<Pair<ScheduledPlanWorkItem, ScheduledWorkDueState>>>()
        relevantDocs.forEach { doc ->
            val deptName = deptById[doc.departmentId]?.amharicName
                ?.ifBlank { doc.departmentName }
                ?: doc.departmentName.ifBlank { "የአገልግሎት ክፍል" }
            val items = AnnualPlanAnalyzer.resolveDocumentScheduledItems(doc)
            items.forEach { item ->
                val dueState = AnnualPlanAnalyzer.evaluateScheduledItemDueState(item, today)
                if (dueState == ScheduledWorkDueState.DUE_NOW || dueState == ScheduledWorkDueState.OVERDUE) {
                    dueItemsByDept.getOrPut(deptName) { mutableListOf() }.add(item to dueState)
                }
            }
        }

        if (dueItemsByDept.isEmpty()) return emptyList()

        if (isSiraAsfetsami) {
            val allMyDue = dueItemsByDept.values.flatten()
            val overdueCount = allMyDue.count { it.second == ScheduledWorkDueState.OVERDUE }
            val dueNowCount = allMyDue.count { it.second == ScheduledWorkDueState.DUE_NOW }
            val sampleTasks = allMyDue.take(2).joinToString("፣ ") {
                "[${it.first.scheduledTimeLabel}] ${it.first.taskTitle}"
            }
            val deptTitle = dueItemsByDept.keys.firstOrNull().orEmpty()
            return listOf(
                ActiveDeadlineReminder(
                    id = "annual_plan_exec_${today.dayKey()}_${allMyDue.size}",
                    titleAmharic = "የ$deptTitle የሥራ መርሃግብር ማስታወሻ",
                    messageAmharic = "ዛሬ (${today.monthAmharic}) $dueNowCount በዚህ ወር የሚሰሩ እና $overdueCount ያለፈባቸው ተግባራት አሉዎት፦ $sampleTasks",
                    targetRoute = "dashboard",
                    isUrgent = overdueCount > 0 || dueNowCount > 0
                )
            )
        }

        // Owner / Admin / Maekel summary across all due departments
        val totalDue = dueItemsByDept.values.sumOf { it.count { p -> p.second == ScheduledWorkDueState.DUE_NOW } }
        val totalOverdue = dueItemsByDept.values.sumOf { it.count { p -> p.second == ScheduledWorkDueState.OVERDUE } }
        val deptSummary = dueItemsByDept.entries.take(3).joinToString("፣ ") { (name, list) ->
            "$name (${list.size})"
        }
        return listOf(
            ActiveDeadlineReminder(
                id = "annual_plan_org_${today.dayKey()}_${totalDue}_${totalOverdue}",
                titleAmharic = "የክፍላት ዓመታዊ ዕቅድ መርሃግብር (${today.monthAmharic})",
                messageAmharic = "በ${dueItemsByDept.size} ክፍላት ($deptSummary) $totalDue በዚህ ወር የሚሰሩ እና $totalOverdue ያለፈባቸው የዓመት ዕቅድ ተግባራት አሉ።",
                targetRoute = "dashboard",
                isUrgent = totalOverdue > 0
            )
        )
    }

    fun evaluateAndNotifyAnnualPlanSchedule(
        context: Context,
        annualDocuments: List<DepartmentAnnualDocument>,
        departments: List<GibiGubaeDepartment>,
        currentUserRole: String,
        userServiceDepartment: String = "",
        userDepartment: String = "",
        today: EthiopianDate = EthiopianCalendarUtils.today()
    ): List<ActiveDeadlineReminder> {
        val active = evaluateAnnualPlanScheduleReminders(
            annualDocuments = annualDocuments,
            departments = departments,
            currentUserRole = currentUserRole,
            userServiceDepartment = userServiceDepartment,
            userDepartment = userDepartment,
            today = today
        )
        if (active.isEmpty()) return active

        ensureChannel(context)
        if (!hasNotificationPermission(context)) return active

        val appCtx = context.applicationContext
        val toFire = synchronized(reminderLock) {
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val firedKeys = HashSet<String>(prefs.getStringSet("fired_plan_sched_keys", emptySet()) ?: emptySet())
            val todayPrefix = today.dayKey()
            if (firedKeys.size > 40) {
                firedKeys.retainAll { it.contains(todayPrefix) }
            }
            val pending = mutableListOf<Pair<Int, ActiveDeadlineReminder>>()
            active.forEachIndexed { idx, reminder ->
                if (reminder.id !in firedKeys) {
                    firedKeys.add(reminder.id)
                    pending.add(idx to reminder)
                }
            }
            if (pending.isNotEmpty()) {
                prefs.edit(commit = true) { putStringSet("fired_plan_sched_keys", HashSet(firedKeys)) }
            }
            pending
        }
        toFire.forEach { (idx, reminder) ->
            postReminderNotification(appCtx, reminder, 7600 + idx)
        }
        return active
    }

    private fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun postReminderNotification(
        context: Context,
        reminder: ActiveDeadlineReminder,
        notificationId: Int
    ) {
        if (!hasNotificationPermission(context)) return

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("open_route", reminder.targetRoute)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val accentColor = if (reminder.isUrgent) ACCENT_CRIMSON else ACCENT_GOLD
        val subText = "የጊዜ ገደብ ማስታወሻ • ${EthiopianCalendarUtils.todayFormatted()}"
        val defaultSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val publicVersion = NotificationCompat.Builder(context, CHANNEL_REMINDERS_ID)
            .setSmallIcon(R.drawable.ic_notification_bell)
            .setColor(accentColor)
            .setContentTitle(reminder.titleAmharic)
            .setContentText(reminder.messageAmharic)
            .setSubText(subText)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()

        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDERS_ID)
            .setSmallIcon(R.drawable.ic_notification_bell)
            .setColor(accentColor)
            .setContentTitle(reminder.titleAmharic)
            .setContentText(reminder.messageAmharic)
            .setSubText(subText)
            .setTicker("${reminder.titleAmharic} — ${reminder.messageAmharic}")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle(reminder.titleAmharic)
                    .bigText(reminder.messageAmharic)
                    .setSummaryText(subText)
            )
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPublicVersion(publicVersion)
            .setSound(defaultSound)
            .setVibrate(longArrayOf(0L, 280L, 120L, 280L))
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setGroup(GROUP_REMINDERS)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(R.drawable.ic_notification_bell, "ክፈት", pendingIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
        }
    }
}
