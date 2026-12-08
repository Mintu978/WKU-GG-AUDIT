package com.example.utils

import com.example.data.model.SystemSettings
import java.util.Calendar
import java.util.TimeZone

/**
 * Pure-Kotlin exact Gregorian -> Ethiopian Calendar utility.
 * Uses Julian Day Number (JDN) arithmetic anchored to the Ethiopian epoch (1723856),
 * accurately handling 4-year leap cycles and Pagume (5 or 6 days).
 */
data class EthiopianDate(
    val year: Int,
    val month: Int, // 1..13 (1 = መስከረም, 13 = ጳጉሜን)
    val day: Int,   // 1..30 (or 1..5 / 1..6 for ጳጉሜን)
    val dayOfWeekCalendar: Int // Calendar.SUNDAY..Calendar.SATURDAY
) {
    val monthAmharic: String
        get() = EthiopianCalendarUtils.MONTHS_AMHARIC.getOrElse(month - 1) { "መስከረም" }

    val dayOfWeekAmharic: String
        get() = when (dayOfWeekCalendar) {
            Calendar.SUNDAY -> "እሑድ"
            Calendar.MONDAY -> "ሰኞ"
            Calendar.TUESDAY -> "ማክሰኞ"
            Calendar.WEDNESDAY -> "ረቡዕ"
            Calendar.THURSDAY -> "ሐሙስ"
            Calendar.FRIDAY -> "ዓርብ"
            Calendar.SATURDAY -> "ቅዳሜ"
            else -> ""
        }

    val daysInMonth: Int
        get() = if (month < 13) 30 else if (EthiopianCalendarUtils.isEthiopianLeapYear(year)) 6 else 5

    /** e.g., "ኅዳር 26, 2019 ዓ.ም" */
    fun formatted(): String = "$monthAmharic $day, $year ዓ.ም"

    /** e.g., "ቅዳሜ፣ ኅዳር 26, 2019 ዓ.ም" */
    fun formattedWithDayOfWeek(): String =
        if (dayOfWeekAmharic.isNotBlank()) "$dayOfWeekAmharic፣ ${formatted()}" else formatted()

    /** e.g., "26/03/2019 ዓ.ም" */
    fun shortNumeric(): String =
        "${day.toString().padStart(2, '0')}/${month.toString().padStart(2, '0')}/$year ዓ.ም"

    /** Unique sortable key per Ethiopian day, e.g., "2019-03-26" */
    fun dayKey(): String =
        "$year-${month.toString().padStart(2, '0')}-${day.toString().padStart(2, '0')}"

    /** Unique key per Ethiopian month, e.g., "2019-03" */
    fun monthKey(): String =
        "$year-${month.toString().padStart(2, '0')}"

    /** Fiscal year string matching app convention, e.g., "2019 ዓ.ም" */
    fun fiscalYearLabel(): String = "$year ዓ.ም"

    /** Standard EOTC quarterly cycle Q1..Q4 */
    fun quarterCode(): String = when (month) {
        in 1..3 -> "Q1"
        in 4..6 -> "Q2"
        in 7..9 -> "Q3"
        else -> "Q4"
    }
}

data class MonthlyPlanWindowStatus(
    val isOpen: Boolean,
    val isWindowEnabled: Boolean,
    val isForceClosed: Boolean,
    val openDay: Int,
    val deadlineDay: Int,
    val currentEthiopianDay: Int,
    val currentMonthAmharic: String,
    val daysUntilClose: Int, // >= 0 if open/upcoming, < 0 if past deadline
    val isDueSoon: Boolean,
    val statusLabelAmharic: String
)

object EthiopianCalendarUtils {
    private const val ETHIOPIAN_EPOCH = 1723856

    val MONTHS_AMHARIC = listOf(
        "መስከረም",
        "ጥቅምት",
        "ኅዳር",
        "ታኅሣሥ",
        "ጥር",
        "የካቲት",
        "መጋቢት",
        "ሚያዝያ",
        "ግንቦት",
        "ሰኔ",
        "ሐምሌ",
        "ነሐሴ",
        "ጳጉሜን"
    )

    /** 12 main Ethiopian months used in monthly action plans & summaries */
    val STANDARD_12_MONTHS = MONTHS_AMHARIC.take(12)

    fun isEthiopianLeapYear(ethYear: Int): Boolean = ((ethYear + 1) % 4) == 0

    fun fromMillis(millis: Long, timeZone: TimeZone = TimeZone.getDefault()): EthiopianDate {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = millis }
        val gYear = cal.get(Calendar.YEAR)
        val gMonth = cal.get(Calendar.MONTH) + 1 // 1..12
        val gDay = cal.get(Calendar.DAY_OF_MONTH)
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        return fromGregorian(gYear, gMonth, gDay, dow)
    }

    fun fromGregorian(
        gregorianYear: Int,
        gregorianMonth: Int,
        gregorianDay: Int,
        dayOfWeekCalendar: Int = Calendar.SUNDAY
    ): EthiopianDate {
        val a = (14 - gregorianMonth) / 12
        val y = gregorianYear + 4800 - a
        val m = gregorianMonth + 12 * a - 3
        val jdn = gregorianDay + (153 * m + 2) / 5 + 365 * y + y / 4 - y / 100 + y / 400 - 32045

        val r = (jdn - ETHIOPIAN_EPOCH) % 1461
        val n = (r % 365) + 365 * (r / 1460)

        val ethYear = 4 * ((jdn - ETHIOPIAN_EPOCH) / 1461) + (r / 365) - (r / 1460)
        val ethMonth = (n / 30) + 1
        val ethDay = (n % 30) + 1

        return EthiopianDate(
            year = ethYear,
            month = ethMonth.coerceIn(1, 13),
            day = ethDay.coerceIn(1, 30),
            dayOfWeekCalendar = dayOfWeekCalendar
        )
    }

    fun today(): EthiopianDate = fromMillis(System.currentTimeMillis())

    /** e.g., "ኅዳር 26, 2019 ዓ.ም" */
    fun todayFormatted(): String = today().formatted()

    /** e.g., "ቅዳሜ፣ ኅዳር 26, 2019 ዓ.ም" */
    fun todayWithDayOfWeek(): String = today().formattedWithDayOfWeek()

    /** e.g., "26/03/2019 ዓ.ም" */
    fun todayShortNumeric(): String = today().shortNumeric()

    /** Current Amharic month mapped to 12-month standard list (Pagume maps to ነሐሴ for monthly plans) */
    fun currentMonthAmharic(): String {
        val t = today()
        return if (t.month <= 12) t.monthAmharic else "ነሐሴ"
    }

    /** Exact Amharic month name including ጳጉሜን */
    fun exactCurrentMonthAmharic(): String = today().monthAmharic

    fun currentDayOfMonth(): Int = today().day

    fun currentFiscalYearAmharic(): String = today().fiscalYearLabel()

    fun currentQuarterCode(): String = today().quarterCode()

    fun daysRemainingInMonth(date: EthiopianDate = today()): Int =
        (date.daysInMonth - date.day).coerceAtLeast(0)

    /** True during last 4 days of a 30-day Ethiopian month (27..30) or during ጳጉሜን */
    fun isMonthEndReminderWindow(date: EthiopianDate = today()): Boolean =
        date.month == 13 || date.day >= 27

    /**
     * Evaluates whether Executive Committee (ሥራ አስፈጻሚ) can currently fill & edit
     * Monthly Action Plans based on Owner-configured day limits and current Ethiopian date.
     */
    fun monthlyPlanWindowStatus(
        settings: SystemSettings,
        date: EthiopianDate = today()
    ): MonthlyPlanWindowStatus {
        val openDay = settings.monthlyPlanOpenDay.toInt().coerceIn(1, 30)
        val deadlineDay = settings.monthlyPlanDeadlineDay.toInt().coerceIn(openDay, 30)
        val enabled = settings.monthlyPlanWindowEnabled
        val forceClosed = settings.monthlyPlanForceClosed
        val currentDay = date.day
        val monthName = if (date.month <= 12) date.monthAmharic else "ነሐሴ"

        if (forceClosed) {
            return MonthlyPlanWindowStatus(
                isOpen = false,
                isWindowEnabled = enabled,
                isForceClosed = true,
                openDay = openDay,
                deadlineDay = deadlineDay,
                currentEthiopianDay = currentDay,
                currentMonthAmharic = monthName,
                daysUntilClose = -1,
                isDueSoon = false,
                statusLabelAmharic = "ዝግ ነው (በባለቤት በጊዜያዊነት ተዘግቷል)"
            )
        }

        if (!enabled) {
            return MonthlyPlanWindowStatus(
                isOpen = true,
                isWindowEnabled = false,
                isForceClosed = false,
                openDay = openDay,
                deadlineDay = deadlineDay,
                currentEthiopianDay = currentDay,
                currentMonthAmharic = monthName,
                daysUntilClose = 30 - currentDay,
                isDueSoon = false,
                statusLabelAmharic = "ክፍት ነው (የቀን ገደብ አልተጣለም)"
            )
        }

        // During Pagume (month 13), consider window closed unless openDay <= 5 and deadlineDay >= currentDay
        val isOpen = date.month <= 12 && currentDay in openDay..deadlineDay
        val daysUntilClose = if (date.month <= 12) deadlineDay - currentDay else -1
        val isDueSoon = isOpen && daysUntilClose in 0..3

        val label = when {
            date.month == 13 -> "ዝግ ነው (ጳጉሜን ላይ — በመስከረም ቀን $openDay ይከፈታል)"
            currentDay < openDay -> "ገና አልተከፈተም (ከ$monthName $openDay እስከ $deadlineDay ይከፈታል)"
            currentDay == deadlineDay -> "ዛሬ የመጨረሻ ቀን ነው! ($monthName $deadlineDay እስከ ምሽት ክፍት)"
            isOpen -> "ክፍት ነው ($monthName $openDay – $deadlineDay • $daysUntilClose ቀን ቀሪ)"
            else -> "ተዘግቷል (የ$monthName መሙያ ቀን $openDay–$deadlineDay አልፏል)"
        }

        return MonthlyPlanWindowStatus(
            isOpen = isOpen,
            isWindowEnabled = true,
            isForceClosed = false,
            openDay = openDay,
            deadlineDay = deadlineDay,
            currentEthiopianDay = currentDay,
            currentMonthAmharic = monthName,
            daysUntilClose = daysUntilClose,
            isDueSoon = isDueSoon,
            statusLabelAmharic = label
        )
    }
}
