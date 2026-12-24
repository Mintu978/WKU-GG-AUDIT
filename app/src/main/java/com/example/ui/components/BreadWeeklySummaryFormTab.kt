package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BreadDailyReport
import com.example.data.model.BreadMerchantLog
import com.example.data.model.BreadMerchantSheet
import com.example.data.model.SystemSettings
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.utils.EthiopianCalendarUtils
import com.example.utils.MediaAndExportUtils
import kotlin.math.abs

private const val STUDENT_UNIT_PRICE = 10.0
private const val INDIVIDUAL_UNIT_PRICE = 15.0
private const val MERCHANT_UNIT_PRICE = 12.0

private data class WeeklyMergedDayRow(
    val weekNumber: Long,
    val reportDate: String,
    val dailyReport: BreadDailyReport?,
    val matchedMerchantLogs: List<BreadMerchantLog> = emptyList(),
    val effectiveIssued: Long = 0L,
    val effectiveNeedy: Long = 0L,
    val studentQty: Long = 0L,
    val individualQty: Long = 0L,
    val merchantQty: Long = 0L,
    val effectiveBankBirr: Double = 0.0,
    val merchantUnpaidDube: Double = 0.0
) {
    val studentBirr: Double get() = studentQty * STUDENT_UNIT_PRICE
    val individualBirr: Double get() = individualQty * INDIVIDUAL_UNIT_PRICE
    val merchantBirr: Double get() = merchantQty * MERCHANT_UNIT_PRICE
    val totalBirr: Double get() = studentBirr + individualBirr + merchantBirr
}

private val WEEK_NUMBER_REGEX = Regex("(?:([1-9][0-9]?)\\s*ኛ|ሳምንት\\s*[:#]?\\s*([1-9][0-9]?))")
private val ISO_DATE_REGEX = Regex("""(\d{4})[-/](\d{1,2})[-/](\d{1,2})""")
private val ETH_MONTH_INDEX_MAP = listOf(
    "መስከረም" to 1,
    "ጥቅምት" to 2,
    "ኅዳር" to 3,
    "ህዳር" to 3,
    "ታኅሣሥ" to 4,
    "ታህሳስ" to 4,
    "ጥር" to 5,
    "የካቲት" to 6,
    "መጋቢት" to 7,
    "ሚያዝያ" to 8,
    "ሚያዚያ" to 8,
    "ግንቦት" to 9,
    "ሰኔ" to 10,
    "ሐምሌ" to 11,
    "ሀምሌ" to 11,
    "ነሐሴ" to 12,
    "ነሀሴ" to 12,
    "ጳጉሜን" to 13,
    "ጳጉሜ" to 13
)

private val SLASH_DATE_REGEX = Regex("""\b(\d{1,2})/(\d{1,2})/(\d{4})\b""")

/**
 * Parses an Ethiopian (Amharic month or DD/MM/YYYY) or ISO (YYYY-MM-DD) date string
 * into a chronological (year, month, day) sort key for ascending order.
 */
internal fun parseEthiopianDateSortKey(rawDate: String): Triple<Int, Int, Int> {
    val clean = rawDate.trim()
    ISO_DATE_REGEX.find(clean)?.let { m ->
        val y = m.groupValues[1].toIntOrNull() ?: 9999
        val mo = m.groupValues[2].toIntOrNull() ?: 99
        val d = m.groupValues[3].toIntOrNull() ?: 99
        return Triple(y, mo, d)
    }
    SLASH_DATE_REGEX.find(clean)?.let { m ->
        val d = m.groupValues[1].toIntOrNull() ?: 99
        val mo = m.groupValues[2].toIntOrNull() ?: 99
        val y = m.groupValues[3].toIntOrNull() ?: 9999
        return Triple(y, mo, d)
    }
    val matchedMonth = ETH_MONTH_INDEX_MAP.firstOrNull { (name, _) -> clean.contains(name) }?.second
    if (matchedMonth != null) {
        val nums = Regex("""\d+""").findAll(clean).mapNotNull { it.value.toIntOrNull() }.toList()
        val year = nums.firstOrNull { it >= 1900 } ?: 2019
        val day = nums.firstOrNull { it in 1..30 } ?: 1
        return Triple(year, matchedMonth, day)
    }
    return Triple(9999, 99, 99)
}

/**
 * Same chronological sort key as [parseEthiopianDateSortKey], but maps unparseable dates
 * to (0, 0, 0) so descending (newest-first) sorts keep unknown dates at the bottom.
 */
internal fun parseEthiopianDateSortKeyDesc(rawDate: String): Triple<Int, Int, Int> {
    val key = parseEthiopianDateSortKey(rawDate)
    return if (key.first >= 9999) Triple(0, 0, 0) else key
}

private fun resolveWeekForMerchantLog(
    log: BreadMerchantLog,
    dailyById: Map<String, BreadDailyReport>,
    dailyByDate: Map<String, List<BreadDailyReport>>,
    merchantSheets: List<BreadMerchantSheet>,
    fallbackDateIndex: Int
): Long {
    dailyById[log.dailyReportId]?.let { linked ->
        return linked.weekNumber.coerceIn(1L, 20L)
    }
    if (log.dailyReportId.startsWith("week_")) {
        log.dailyReportId.removePrefix("week_").toLongOrNull()?.takeIf { it in 1L..20L }?.let { return it }
    }
    val dateKey = log.reportDate.trim()
    dailyByDate[dateKey]?.firstOrNull()?.let { matchedDaily ->
        return matchedDaily.weekNumber.coerceIn(1L, 20L)
    }
    val matchingSheet = merchantSheets.firstOrNull {
        !it.sheetTitle.startsWith(WEEKLY_META_SHEET_PREFIX) &&
            (it.dateOne.trim() == dateKey || it.dateTwo.trim() == dateKey)
    }
    if (matchingSheet != null) {
        val m = WEEK_NUMBER_REGEX.find(matchingSheet.sheetTitle)
        val fromTitle = m?.let { (it.groupValues[1].ifBlank { it.groupValues[2] }).toLongOrNull() }
        if (fromTitle != null && fromTitle in 1L..20L) return fromTitle
    }
    return ((fallbackDateIndex / 5) + 1L).coerceIn(1L, 20L)
}

private fun buildMergedWeeklyRows(
    dailyReports: List<BreadDailyReport>,
    merchantLogs: List<BreadMerchantLog>,
    merchantSheets: List<BreadMerchantSheet>
): List<WeeklyMergedDayRow> {
    val dailyById = dailyReports.associateBy { it.id }
    val dailyByDate = dailyReports
        .filter { it.reportDate.trim().isNotBlank() }
        .groupBy { it.reportDate.trim() }

    // Group strictly by (weekNumber, reportDate) — separated by week only
    val dailyGroups = dailyReports
        .groupBy { it.weekNumber.coerceIn(1L, 20L) to it.reportDate.trim() }

    val sortedMerchantDates = merchantLogs
        .map { it.reportDate.trim() }
        .filter { it.isNotBlank() }
        .distinct()
        .sortedWith(
            compareBy(
                { parseEthiopianDateSortKey(it).first },
                { parseEthiopianDateSortKey(it).second },
                { parseEthiopianDateSortKey(it).third },
                { it }
            )
        )
    val merchantDateIndexMap = sortedMerchantDates.withIndex().associate { it.value to it.index }

    val merchantGroups = merchantLogs
        .filter { it.reportDate.trim().isNotBlank() }
        .groupBy { log ->
            val dateKey = log.reportDate.trim()
            val wk = resolveWeekForMerchantLog(
                log = log,
                dailyById = dailyById,
                dailyByDate = dailyByDate,
                merchantSheets = merchantSheets,
                fallbackDateIndex = merchantDateIndexMap[dateKey] ?: 0
            )
            wk to dateKey
        }

    val allKeys = (dailyGroups.keys + merchantGroups.keys).distinct()
    return allKeys.map { key ->
        val (weekNum, dateKey) = key
        val dailyList = dailyGroups[key].orEmpty()
        val primaryDaily = dailyList.firstOrNull()
        val matchedLogs = merchantGroups[key].orEmpty()

        var studentFromDaily = 0L
        var individualFromDaily = 0L
        var merchantFromDaily = 0L
        var dailyBank = 0.0

        dailyList.forEach { rep ->
            val parsed = BreadTierCodec.decode(
                encoded = rep.tierBreakdown,
                fallbackSoldCount = rep.soldCount,
                fallbackRevenue = rep.totalRevenueBirr,
                fallbackBank = rep.bankDepositedBirr
            )
            parsed.rows.forEach { tier ->
                when {
                    abs(tier.priceBirr - STUDENT_UNIT_PRICE) < 0.05 -> studentFromDaily += tier.count.coerceAtLeast(0L)
                    abs(tier.priceBirr - INDIVIDUAL_UNIT_PRICE) < 0.05 -> individualFromDaily += tier.count.coerceAtLeast(0L)
                    abs(tier.priceBirr - MERCHANT_UNIT_PRICE) < 0.05 -> merchantFromDaily += tier.count.coerceAtLeast(0L)
                }
            }
            dailyBank += if (rep.bankDepositedBirr > 0.0) rep.bankDepositedBirr else parsed.totalBankDeposited
        }

        val merchantLog10 = matchedLogs.filter { abs(parseMerchantBreadPriceBirr(it) - STUDENT_UNIT_PRICE) < 0.05 }
            .sumOf { it.breadCount.coerceAtLeast(0L) }
        val merchantLog15 = matchedLogs.filter { abs(parseMerchantBreadPriceBirr(it) - INDIVIDUAL_UNIT_PRICE) < 0.05 }
            .sumOf { it.breadCount.coerceAtLeast(0L) }
        val merchantLog12 = matchedLogs.filter { abs(parseMerchantBreadPriceBirr(it) - MERCHANT_UNIT_PRICE) < 0.05 }
            .sumOf { it.breadCount.coerceAtLeast(0L) }
        val merchantLogOther = matchedLogs.filter {
            val p = parseMerchantBreadPriceBirr(it)
            abs(p - STUDENT_UNIT_PRICE) >= 0.05 &&
                abs(p - INDIVIDUAL_UNIT_PRICE) >= 0.05 &&
                abs(p - MERCHANT_UNIT_PRICE) >= 0.05
        }.sumOf { it.breadCount.coerceAtLeast(0L) }

        val effStudentQty = maxOf(studentFromDaily, merchantLog10)
        val effIndividualQty = maxOf(individualFromDaily, merchantLog15)
        val effMerchantQty = maxOf(merchantFromDaily, merchantLog12 + merchantLogOther)

        val dailyIssued = dailyList.sumOf { it.totalIssued.coerceAtLeast(0L) }
        val dailyNeedy = dailyList.sumOf { it.givenToNeedy.coerceAtLeast(0L) }
        val effSoldSum = effStudentQty + effIndividualQty + effMerchantQty
        val effIssued = if (dailyIssued > 0L) dailyIssued else (dailyNeedy + effSoldSum)
        val merchantUnpaid = matchedLogs
            .filter { !it.settled && it.unpaidCreditToday > 0.0 }
            .sumOf { it.unpaidCreditToday }

        WeeklyMergedDayRow(
            weekNumber = weekNum,
            reportDate = dateKey,
            dailyReport = primaryDaily,
            matchedMerchantLogs = matchedLogs,
            effectiveIssued = effIssued,
            effectiveNeedy = dailyNeedy,
            studentQty = effStudentQty,
            individualQty = effIndividualQty,
            merchantQty = effMerchantQty,
            effectiveBankBirr = dailyBank,
            merchantUnpaidDube = merchantUnpaid
        )
    }.sortedWith(
        compareBy<WeeklyMergedDayRow>(
            { it.weekNumber },
            { parseEthiopianDateSortKey(it.reportDate).first },
            { parseEthiopianDateSortKey(it.reportDate).second },
            { parseEthiopianDateSortKey(it.reportDate).third },
            { it.reportDate }
        )
    )
}

/**
 * Official Monthly / Weekly Fasting Bread Report with exact requested columns & sub-columns:
 * 1) ሳምንት
 * 2) ቀን
 * 3) የወጣ ዳቦ
 * 4) ለነዳያን
 * 5) የተማሪ: E.1) ብዛት | E.2) በብር ሲተመን = E.1 * 10
 * 6) የግለሰብ: F.1) ብዛት | F.2) በብር ሲተመን = F.1 * 15
 * 7) የነጋዴ: G.1) ብዛት | G.2) በብር ሲተመን = G.1 * 12
 * 8) አጠቃላይ ብር = E.2 + F.2 + G.2
 * 9) ወደ ባንክ የገባ ብር
 * 10) Grand Total row summing ALL weeks and months
 */
@Composable
fun BreadWeeklySummaryFormTab(
    settings: SystemSettings,
    currentUserName: String = "",
    canFillAndEdit: Boolean,
    isOwner: Boolean,
    dailyReports: List<BreadDailyReport>,
    merchantLogs: List<BreadMerchantLog>,
    merchantSheets: List<BreadMerchantSheet> = emptyList(),
    onAddDailyReport: (BreadDailyReport) -> Unit,
    onUpdateDailyReport: (reportId: String, report: BreadDailyReport) -> Unit,
    onDeleteDailyReport: (reportId: String) -> Unit,
    onAddMerchantLog: (BreadMerchantLog) -> Unit = {},
    onUpdateMerchantLog: (logId: String, log: BreadMerchantLog) -> Unit = { _, _ -> },
    onSaveMerchantSheet: (BreadMerchantSheet, (String) -> Unit) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current

    val availableMonths = remember(dailyReports) {
        dailyReports.map { it.monthLabel.trim() }.filter { it.isNotBlank() }.distinct()
    }
    var selectedMonth by remember { mutableStateOf("ሁሉም") }
    var selectedWeekFilter by remember(selectedMonth) { mutableStateOf<Long?>(null) }

    val isAllMonthsMode = selectedMonth == "ሁሉም"

    // Full dataset across ALL weeks and months for the row-10 Grand Total
    val allMergedRows = remember(dailyReports, merchantLogs, merchantSheets) {
        buildMergedWeeklyRows(dailyReports, merchantLogs, merchantSheets)
    }

    val filteredDailyReports = remember(dailyReports, selectedMonth) {
        if (selectedMonth == "ሁሉም") dailyReports
        else dailyReports.filter { it.monthLabel.trim() == selectedMonth }
    }
    val filteredDatesSet = remember(filteredDailyReports) {
        filteredDailyReports.map { it.reportDate.trim() }.filter { it.isNotBlank() }.toSet()
    }
    val filteredMerchantLogs = remember(merchantLogs, selectedMonth, filteredDatesSet) {
        if (selectedMonth == "ሁሉም") merchantLogs
        else merchantLogs.filter { it.reportDate.trim() in filteredDatesSet }
    }

    val mergedRows = remember(filteredDailyReports, filteredMerchantLogs, merchantSheets, isAllMonthsMode, allMergedRows) {
        if (isAllMonthsMode) allMergedRows
        else buildMergedWeeklyRows(filteredDailyReports, filteredMerchantLogs, merchantSheets)
    }

    val byWeek = remember(mergedRows) {
        mergedRows.groupBy { it.weekNumber }.toSortedMap()
    }

    // Persistent extra week count stored in BreadMerchantSheet
    val metaTitleKey = "$WEEKLY_META_SHEET_PREFIX$selectedMonth"
    val metaSheet = remember(merchantSheets, metaTitleKey) {
        merchantSheets.firstOrNull { it.sheetTitle == metaTitleKey }
    }
    var localMetaSheetId by remember(selectedMonth, metaSheet?.id) {
        mutableStateOf(metaSheet?.id.orEmpty())
    }
    val allSavedMetaMaxWeek = remember(merchantSheets) {
        merchantSheets
            .filter { it.sheetTitle.startsWith(WEEKLY_META_SHEET_PREFIX) }
            .mapNotNull { it.dateOne.toLongOrNull()?.coerceIn(4L, 20L) }
            .maxOrNull() ?: 4L
    }
    var addedMaxWeek by remember(selectedMonth, metaSheet?.id, metaSheet?.dateOne, allSavedMetaMaxWeek) {
        val base = if (selectedMonth == "ሁሉም") {
            maxOf(metaSheet?.dateOne?.toLongOrNull()?.coerceIn(4L, 20L) ?: 4L, allSavedMetaMaxWeek)
        } else {
            metaSheet?.dateOne?.toLongOrNull()?.coerceIn(4L, 20L) ?: 4L
        }
        mutableStateOf(base)
    }

    val dataMaxWeek = byWeek.keys.maxOrNull() ?: 4L
    val maxWeek = maxOf(4L, dataMaxWeek, addedMaxWeek).coerceAtMost(20L)
    val allWeeksRange = (1L..maxWeek).toList()
    val weeksToDisplay = remember(allWeeksRange, selectedWeekFilter, isAllMonthsMode) {
        if (isAllMonthsMode && selectedWeekFilter != null) {
            listOf(selectedWeekFilter!!)
        } else {
            allWeeksRange
        }
    }
    val activeMergedRows = remember(mergedRows, selectedWeekFilter, isAllMonthsMode) {
        if (isAllMonthsMode && selectedWeekFilter != null) {
            mergedRows.filter { it.weekNumber == selectedWeekFilter }
        } else {
            mergedRows
        }
    }

    // Grand totals across ALL weeks and months (Row 10 requirement)
    val grandIssued = allMergedRows.sumOf { it.effectiveIssued }
    val grandNeedy = allMergedRows.sumOf { it.effectiveNeedy }
    val grandStudentQty = allMergedRows.sumOf { it.studentQty }
    val grandStudentBirr = allMergedRows.sumOf { it.studentBirr }
    val grandIndividualQty = allMergedRows.sumOf { it.individualQty }
    val grandIndividualBirr = allMergedRows.sumOf { it.individualBirr }
    val grandMerchantQty = allMergedRows.sumOf { it.merchantQty }
    val grandMerchantBirr = allMergedRows.sumOf { it.merchantBirr }
    val grandTotalBirr = allMergedRows.sumOf { it.totalBirr }
    val grandBankBirr = allMergedRows.sumOf { it.effectiveBankBirr }
    val totalUnpaidDube = merchantLogs
        .filter { !it.settled && it.unpaidCreditToday > 0.0 }
        .sumOf { it.unpaidCreditToday }

    fun persistMaxWeek(targetMaxWeek: Long) {
        val sheetPayload = BreadMerchantSheet(
            id = localMetaSheetId.ifBlank { metaSheet?.id.orEmpty() },
            sheetTitle = metaTitleKey,
            dateOne = targetMaxWeek.coerceIn(4L, 20L).toString(),
            dateTwo = selectedMonth.take(40),
            savedByName = currentUserName.ifBlank { "ኦዲተር" }
        )
        onSaveMerchantSheet(sheetPayload) { savedId ->
            localMetaSheetId = savedId
        }
    }

    var showWeeklyEntryDialog by remember { mutableStateOf(false) }
    var editingRow by remember { mutableStateOf<WeeklyMergedDayRow?>(null) }
    var dialogPresetWeek by remember { mutableStateOf(1L) }
    var deletingEntry by remember { mutableStateOf<BreadDailyReport?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            OfficialBreadPaperCard(
                fiscalYear = settings.fiscalYear,
                showInvocation = true,
                documentTitle = OFFICIAL_BREAD_WEEKLY_TITLE
            ) {
                Surface(
                    color = AuditSapphire.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            tint = AuditSapphire,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "ከዕለታዊ ዳቦ ቅጽ (${dailyReports.size} ቀናት) እና ከነጋዴ ቅጽ (${merchantLogs.size} መዛግብት) ጋር በቀንና በሳምንት የተገናኘ (ተማሪ=10፣ ግለሰብ=15፣ ነጋዴ=12 ብር)",
                            style = MaterialTheme.typography.labelSmall,
                            color = AuditSapphire
                        )
                    }
                }

                if (availableMonths.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item {
                            FilterChip(
                                selected = selectedMonth == "ሁሉም",
                                onClick = { selectedMonth = "ሁሉም" },
                                label = { Text("ሁሉም ወራት") },
                                modifier = Modifier.testTag("weekly_month_all")
                            )
                        }
                        items(availableMonths) { month ->
                            FilterChip(
                                selected = selectedMonth == month,
                                onClick = { selectedMonth = month },
                                label = { Text(month) },
                                modifier = Modifier.testTag("weekly_month_$month")
                            )
                        }
                    }
                }

                if (isAllMonthsMode) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item {
                            FilterChip(
                                selected = selectedWeekFilter == null,
                                onClick = { selectedWeekFilter = null },
                                label = { Text("ሁሉም ሳምንታት (1–$maxWeek)") },
                                modifier = Modifier.testTag("weekly_filter_all_weeks")
                            )
                        }
                        items(allWeeksRange) { wk ->
                            val cnt = byWeek[wk]?.size ?: 0
                            FilterChip(
                                selected = selectedWeekFilter == wk,
                                onClick = { selectedWeekFilter = if (selectedWeekFilter == wk) null else wk },
                                label = { Text(if (cnt > 0) "${wk}ኛ ሳምንት ($cnt)" else "${wk}ኛ ሳምንት") },
                                modifier = Modifier.testTag("weekly_filter_week_$wk")
                            )
                        }
                    }
                }

                if (canFillAndEdit) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = "ሳምንታት: $maxWeek (${mergedRows.size} ቀናት)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        OutlinedButton(
                            onClick = {
                                if (maxWeek < 20L) {
                                    val nextMax = (maxWeek + 1L).coerceAtMost(20L)
                                    addedMaxWeek = nextMax
                                    persistMaxWeek(nextMax)
                                }
                            },
                            enabled = maxWeek < 20L,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("weekly_add_week_btn")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("ሳምንት ጨምር")
                        }
                        FilledTonalButton(
                            onClick = {
                                editingRow = null
                                dialogPresetWeek = maxWeek
                                showWeeklyEntryDialog = true
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("weekly_add_entry_btn")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("መዝገብ ሙላ")
                        }
                    }
                }

                // EXACT 9-COLUMN + SUB-COLUMN GROUPED TABLE + ROW 10 GRAND TOTAL
                val colWeek = 72.dp
                val colDate = 96.dp
                val colIssued = 76.dp
                val colNeedy = 70.dp
                val colSubQty = 68.dp
                val colSubBirr = 86.dp
                val colTotalBirr = 96.dp
                val colBank = 96.dp
                val headerTopH = 38.dp
                val headerSubH = 44.dp
                val headerFullH = headerTopH + headerSubH
                val rowHeight = 40.dp
                val headerBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                val studentBg = AuditSapphire.copy(alpha = 0.14f)
                val individualBg = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
                val merchantBg = ComplianceEmerald.copy(alpha = 0.14f)
                val totalRowBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .border(1.2.dp, MaterialTheme.colorScheme.outline)
                ) {
                    // GROUPED HEADER ROW (2 tiers for E.1/E.2, F.1/F.2, G.1/G.2)
                    Row {
                        PaperTableHeaderCell("ሳምንት", colWeek, height = headerFullH, backgroundColor = headerBg)
                        PaperTableHeaderCell("ቀን", colDate, height = headerFullH, backgroundColor = headerBg)
                        PaperTableHeaderCell("የወጣ ዳቦ", colIssued, height = headerFullH, backgroundColor = headerBg)
                        PaperTableHeaderCell("ለነዳያን", colNeedy, height = headerFullH, backgroundColor = headerBg)

                        Column {
                            GroupedHeaderCell("የተማሪ (10 ብር)", colSubQty + colSubBirr, headerTopH, studentBg)
                            Row {
                                PaperTableHeaderCell("E.1)\nብዛት", colSubQty, height = headerSubH, backgroundColor = studentBg)
                                PaperTableHeaderCell("E.2) በብር\n(E.1×10)", colSubBirr, height = headerSubH, backgroundColor = studentBg)
                            }
                        }

                        Column {
                            GroupedHeaderCell("የግለሰብ (15 ብር)", colSubQty + colSubBirr, headerTopH, individualBg)
                            Row {
                                PaperTableHeaderCell("F.1)\nብዛት", colSubQty, height = headerSubH, backgroundColor = individualBg)
                                PaperTableHeaderCell("F.2) በብር\n(F.1×15)", colSubBirr, height = headerSubH, backgroundColor = individualBg)
                            }
                        }

                        Column {
                            GroupedHeaderCell("የነጋዴ (12 ብር)", colSubQty + colSubBirr, headerTopH, merchantBg)
                            Row {
                                PaperTableHeaderCell("G.1)\nብዛት", colSubQty, height = headerSubH, backgroundColor = merchantBg)
                                PaperTableHeaderCell("G.2) በብር\n(G.1×12)", colSubBirr, height = headerSubH, backgroundColor = merchantBg)
                            }
                        }

                        PaperTableHeaderCell("አጠቃላይ ብር\n(E.2+F.2+G.2)", colTotalBirr, height = headerFullH, backgroundColor = headerBg)
                        PaperTableHeaderCell("ወደ ባንክ\nየገባ ብር", colBank, height = headerFullH, backgroundColor = headerBg)
                    }

                    // WEEK BLOCKS
                    weeksToDisplay.forEach { weekNum ->
                        val weekEntries = byWeek[weekNum].orEmpty()
                        val slots = maxOf(2, weekEntries.size)
                        val showWeekSubtotal = weekEntries.isNotEmpty()
                        val blockHeight = rowHeight * (slots + if (showWeekSubtotal) 1 else 0)

                        Row(
                            modifier = Modifier.border(0.75.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .width(colWeek)
                                    .height(blockHeight)
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                    .border(0.6.dp, MaterialTheme.colorScheme.outline)
                                    .padding(4.dp)
                            ) {
                                Text(
                                    text = "${weekNum}ኛ\nሳምንት",
                                    fontSize = 11.5.sp,
                                    lineHeight = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            Column {
                                for (idx in 0 until slots) {
                                    val row = weekEntries.getOrNull(idx)
                                    val entry = row?.dailyReport
                                    val canTapRow = canFillAndEdit && (entry == null || !entry.handoverConfirmed || isOwner)
                                    Row(
                                        modifier = if (canTapRow) {
                                            Modifier.clickable {
                                                editingRow = row
                                                dialogPresetWeek = weekNum
                                                showWeeklyEntryDialog = true
                                            }
                                        } else {
                                            Modifier
                                        }
                                    ) {
                                        PaperTableDataCell(row?.reportDate.orEmpty(), colDate, height = rowHeight, bold = row != null)
                                        PaperTableDataCell(row?.let { formatTableCount(it.effectiveIssued) }.orEmpty(), colIssued, height = rowHeight)
                                        PaperTableDataCell(row?.let { formatTableCount(it.effectiveNeedy) }.orEmpty(), colNeedy, height = rowHeight)

                                        PaperTableDataCell(row?.let { formatTableCount(it.studentQty) }.orEmpty(), colSubQty, height = rowHeight)
                                        PaperTableDataCell(row?.let { formatTableNumber(it.studentBirr) }.orEmpty(), colSubBirr, height = rowHeight)

                                        PaperTableDataCell(row?.let { formatTableCount(it.individualQty) }.orEmpty(), colSubQty, height = rowHeight)
                                        PaperTableDataCell(row?.let { formatTableNumber(it.individualBirr) }.orEmpty(), colSubBirr, height = rowHeight)

                                        PaperTableDataCell(row?.let { formatTableCount(it.merchantQty) }.orEmpty(), colSubQty, height = rowHeight)
                                        PaperTableDataCell(row?.let { formatTableNumber(it.merchantBirr) }.orEmpty(), colSubBirr, height = rowHeight)

                                        PaperTableDataCell(
                                            text = row?.let { formatTableNumber(it.totalBirr) }.orEmpty(),
                                            width = colTotalBirr,
                                            height = rowHeight,
                                            bold = row != null && row.totalBirr > 0.0,
                                            textColor = if (row != null && row.totalBirr > 0.0) ComplianceEmerald else MaterialTheme.colorScheme.onSurface
                                        )
                                        PaperTableDataCell(
                                            text = row?.let { formatTableNumber(it.effectiveBankBirr) }.orEmpty(),
                                            width = colBank,
                                            height = rowHeight,
                                            bold = row != null && row.effectiveBankBirr > 0.0
                                        )
                                    }
                                }
                                if (showWeekSubtotal) {
                                    val subBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                                    Row(modifier = Modifier.background(subBg)) {
                                        PaperTableDataCell("የ${weekNum}ኛ ድምር", colDate, height = rowHeight, bold = true, backgroundColor = subBg)
                                        PaperTableDataCell(formatTableCount(weekEntries.sumOf { it.effectiveIssued }), colIssued, height = rowHeight, bold = true, backgroundColor = subBg)
                                        PaperTableDataCell(formatTableCount(weekEntries.sumOf { it.effectiveNeedy }), colNeedy, height = rowHeight, bold = true, backgroundColor = subBg)

                                        PaperTableDataCell(formatTableCount(weekEntries.sumOf { it.studentQty }), colSubQty, height = rowHeight, bold = true, backgroundColor = subBg)
                                        PaperTableDataCell(formatTableNumber(weekEntries.sumOf { it.studentBirr }), colSubBirr, height = rowHeight, bold = true, backgroundColor = subBg)

                                        PaperTableDataCell(formatTableCount(weekEntries.sumOf { it.individualQty }), colSubQty, height = rowHeight, bold = true, backgroundColor = subBg)
                                        PaperTableDataCell(formatTableNumber(weekEntries.sumOf { it.individualBirr }), colSubBirr, height = rowHeight, bold = true, backgroundColor = subBg)

                                        PaperTableDataCell(formatTableCount(weekEntries.sumOf { it.merchantQty }), colSubQty, height = rowHeight, bold = true, backgroundColor = subBg)
                                        PaperTableDataCell(formatTableNumber(weekEntries.sumOf { it.merchantBirr }), colSubBirr, height = rowHeight, bold = true, backgroundColor = subBg)

                                        PaperTableDataCell(formatTableNumber(weekEntries.sumOf { it.totalBirr }), colTotalBirr, height = rowHeight, bold = true, backgroundColor = subBg, textColor = ComplianceEmerald)
                                        PaperTableDataCell(formatTableNumber(weekEntries.sumOf { it.effectiveBankBirr }), colBank, height = rowHeight, bold = true, backgroundColor = subBg)
                                    }
                                }
                            }
                        }
                    }

                    // ROW 10: GRAND TOTAL FOR ALL WEEKS AND MONTHS
                    Row(
                        modifier = Modifier
                            .background(totalRowBg)
                            .border(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        PaperTableDataCell(
                            text = "ጠቅላላ ድምር\n(ሁሉም)",
                            width = colWeek + colDate,
                            height = 48.dp,
                            bold = true,
                            textAlign = TextAlign.Center,
                            backgroundColor = totalRowBg,
                            textColor = MaterialTheme.colorScheme.primary
                        )
                        PaperTableDataCell(formatTableCount(grandIssued), colIssued, height = 48.dp, bold = true, backgroundColor = totalRowBg)
                        PaperTableDataCell(formatTableCount(grandNeedy), colNeedy, height = 48.dp, bold = true, backgroundColor = totalRowBg)

                        PaperTableDataCell(formatTableCount(grandStudentQty), colSubQty, height = 48.dp, bold = true, backgroundColor = totalRowBg)
                        PaperTableDataCell(formatTableNumber(grandStudentBirr), colSubBirr, height = 48.dp, bold = true, backgroundColor = totalRowBg)

                        PaperTableDataCell(formatTableCount(grandIndividualQty), colSubQty, height = 48.dp, bold = true, backgroundColor = totalRowBg)
                        PaperTableDataCell(formatTableNumber(grandIndividualBirr), colSubBirr, height = 48.dp, bold = true, backgroundColor = totalRowBg)

                        PaperTableDataCell(formatTableCount(grandMerchantQty), colSubQty, height = 48.dp, bold = true, backgroundColor = totalRowBg)
                        PaperTableDataCell(formatTableNumber(grandMerchantBirr), colSubBirr, height = 48.dp, bold = true, backgroundColor = totalRowBg)

                        PaperTableDataCell(formatTableNumber(grandTotalBirr), colTotalBirr, height = 48.dp, bold = true, backgroundColor = totalRowBg, textColor = ComplianceEmerald)
                        PaperTableDataCell(formatTableNumber(grandBankBirr), colBank, height = 48.dp, bold = true, backgroundColor = totalRowBg, textColor = ComplianceEmerald)
                    }
                }

                // Live Bank & Unpaid Credit Reconciliation Strip
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Column {
                            Text("ባንክ የገባ ጠቅላላ", style = MaterialTheme.typography.labelSmall)
                            Text(
                                MediaAndExportUtils.formatBirr(grandBankBirr),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = ComplianceEmerald
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("ጠቅላላ ሽያጭ", style = MaterialTheme.typography.labelSmall)
                            Text(
                                MediaAndExportUtils.formatBirr(grandTotalBirr),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = AuditSapphire
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("ያልተሰበሰበ ዱቤ (ቀሪ)", style = MaterialTheme.typography.labelSmall)
                            Text(
                                MediaAndExportUtils.formatBirr(totalUnpaidDube),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (totalUnpaidDube > 0.0) AlertCrimson else ComplianceEmerald
                            )
                        }
                    }
                }

                // Export Official Form as PDF, Word, or Excel
                val buildWeeklySections = {
                    val header = "ሳምንት | ቀን | የወጣ | ለነዳያን | ተማሪ E.1 | ተማሪ E.2 | ግለሰብ F.1 | ግለሰብ F.2 | ነጋዴ G.1 | ነጋዴ G.2 | አጠቃላይ ብር | ባንክ የገባ"
                    val rows = activeMergedRows.map { row ->
                        "${row.weekNumber}ኛ | ${row.reportDate} | ${row.effectiveIssued} | ${row.effectiveNeedy} | " +
                            "${row.studentQty} | ${formatPriceNumber(row.studentBirr)} | " +
                            "${row.individualQty} | ${formatPriceNumber(row.individualBirr)} | " +
                            "${row.merchantQty} | ${formatPriceNumber(row.merchantBirr)} | " +
                            "${formatPriceNumber(row.totalBirr)} | ${formatPriceNumber(row.effectiveBankBirr)}"
                    }
                    val totalRow = "ጠቅላላ ድምር | ሁሉም | $grandIssued | $grandNeedy | " +
                        "$grandStudentQty | ${formatPriceNumber(grandStudentBirr)} | " +
                        "$grandIndividualQty | ${formatPriceNumber(grandIndividualBirr)} | " +
                        "$grandMerchantQty | ${formatPriceNumber(grandMerchantBirr)} | " +
                        "${formatPriceNumber(grandTotalBirr)} | ${formatPriceNumber(grandBankBirr)}"
                    listOf(
                        "ወርሃዊ/ሳምንታዊ የዳቦ ሪፖርት" to (listOf(header) + rows + listOf(totalRow)),
                        "የሁሉም ሳምንታትና ወራት ማጠቃለያ" to listOf(
                            "የወጣ ዳቦ ድምር፡ $grandIssued",
                            "ለነዳያን የተሰጠ ድምር፡ $grandNeedy",
                            "የተማሪ (10 ብር)፡ $grandStudentQty ዳቦ • ${MediaAndExportUtils.formatBirr(grandStudentBirr)}",
                            "የግለሰብ (15 ብር)፡ $grandIndividualQty ዳቦ • ${MediaAndExportUtils.formatBirr(grandIndividualBirr)}",
                            "የነጋዴ (12 ብር)፡ $grandMerchantQty ዳቦ • ${MediaAndExportUtils.formatBirr(grandMerchantBirr)}",
                            "አጠቃላይ ብር (E.2+F.2+G.2)፡ ${MediaAndExportUtils.formatBirr(grandTotalBirr)}",
                            "ወደ ባንክ የገባ ብር፡ ${MediaAndExportUtils.formatBirr(grandBankBirr)}",
                            "ያልተሰበሰበ ዱቤ (ቀሪ)፡ ${MediaAndExportUtils.formatBirr(totalUnpaidDube)}"
                        )
                    )
                }

                val weeklyAttachments = remember(dailyReports, settings.breadNeedySupportPhotoBase64, settings.breadNeedyFeedingPhotoBase64) {
                    buildList {
                        dailyReports.filter { it.depositSlipBase64.isNotBlank() }.forEachIndexed { idx, rep ->
                            add(
                                com.example.utils.ExportAttachment(
                                    label = "የባንክ ገቢ ደረሰኝ — ${rep.reportDate}",
                                    fileName = "bread_bank_slip_${idx + 1}.jpg",
                                    mimeType = "image/jpeg",
                                    base64Image = rep.depositSlipBase64,
                                    notes = "ባንክ ገቢ፡ ${MediaAndExportUtils.formatBirr(rep.bankDepositedBirr)}"
                                )
                            )
                        }
                        if (settings.breadNeedySupportPhotoBase64.isNotBlank()) {
                            add(
                                com.example.utils.ExportAttachment(
                                    label = "የነደያን ድጋፍ ማስረጃ ፎቶ",
                                    fileName = "needy_support_photo.jpg",
                                    mimeType = "image/jpeg",
                                    base64Image = settings.breadNeedySupportPhotoBase64,
                                    notes = "የጾም ዳቦ አገልግሎት"
                                )
                            )
                        }
                        if (settings.breadNeedyFeedingPhotoBase64.isNotBlank()) {
                            add(
                                com.example.utils.ExportAttachment(
                                    label = "የነደያን ምገባ ማስረጃ ፎቶ",
                                    fileName = "needy_feeding_photo.jpg",
                                    mimeType = "image/jpeg",
                                    base64Image = settings.breadNeedyFeedingPhotoBase64,
                                    notes = "የጾም ዳቦ አገልግሎት"
                                )
                            )
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = {
                            MediaAndExportUtils.exportTextSectionsAsPdf(
                                context = context,
                                fileName = "WKU_Fasting_Bread_Monthly_Form",
                                reportTitle = OFFICIAL_BREAD_WEEKLY_TITLE,
                                fiscalYear = settings.fiscalYear,
                                leaderTitle = settings.leaderTitle,
                                leaderName = settings.leaderNamePlaceholder,
                                sections = buildWeeklySections(),
                                attachments = weeklyAttachments
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_bread_pdf_btn")
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("ፒዲኤፍ", maxLines = 1)
                    }

                    FilledTonalButton(
                        onClick = {
                            MediaAndExportUtils.exportTextSectionsAsDocx(
                                context = context,
                                fileName = "WKU_Fasting_Bread_Monthly_Form",
                                reportTitle = OFFICIAL_BREAD_WEEKLY_TITLE,
                                fiscalYear = settings.fiscalYear,
                                leaderTitle = settings.leaderTitle,
                                leaderName = settings.leaderNamePlaceholder,
                                sections = buildWeeklySections(),
                                attachments = weeklyAttachments
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_bread_docx_btn")
                    ) {
                        Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("ወርድ", maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = {
                            val csvHeaders = listOf(
                                "ሳምንት", "ቀን", "የወጣ ዳቦ", "ለነዳያን",
                                "የተማሪ E.1 (ብዛት)", "የተማሪ E.2 (በብር ×10)",
                                "የግለሰብ F.1 (ብዛት)", "የግለሰብ F.2 (በብር ×15)",
                                "የነጋዴ G.1 (ብዛት)", "የነጋዴ G.2 (በብር ×12)",
                                "አጠቃላይ ብር (E.2+F.2+G.2)", "ወደ ባንክ የገባ ብር"
                            )
                            val csvRows = activeMergedRows.map { row ->
                                listOf(
                                    "${row.weekNumber}ኛ ሳምንት",
                                    row.reportDate,
                                    row.effectiveIssued.toString(),
                                    row.effectiveNeedy.toString(),
                                    row.studentQty.toString(),
                                    formatPriceNumber(row.studentBirr),
                                    row.individualQty.toString(),
                                    formatPriceNumber(row.individualBirr),
                                    row.merchantQty.toString(),
                                    formatPriceNumber(row.merchantBirr),
                                    formatPriceNumber(row.totalBirr),
                                    formatPriceNumber(row.effectiveBankBirr)
                                )
                            } + listOf(
                                listOf(
                                    "ጠቅላላ ድምር", "ሁሉም",
                                    grandIssued.toString(), grandNeedy.toString(),
                                    grandStudentQty.toString(), formatPriceNumber(grandStudentBirr),
                                    grandIndividualQty.toString(), formatPriceNumber(grandIndividualBirr),
                                    grandMerchantQty.toString(), formatPriceNumber(grandMerchantBirr),
                                    formatPriceNumber(grandTotalBirr), formatPriceNumber(grandBankBirr)
                                )
                            )
                            MediaAndExportUtils.exportCsvAndShare(
                                context = context,
                                fileName = "WKU_Fasting_Bread_Monthly_Report",
                                headers = csvHeaders,
                                rows = csvRows,
                                shareTitle = "የጾም ዳቦ ወርሃዊ/ሳምንታዊ ሪፖርት",
                                reportTitle = OFFICIAL_BREAD_WEEKLY_TITLE,
                                fiscalYear = settings.fiscalYear
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_bread_csv_btn")
                    ) {
                        Icon(Icons.Filled.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("ኤክሴል", maxLines = 1)
                    }
                }
            }
        }
    }

    if (showWeeklyEntryDialog) {
        val currentRow = editingRow
        val current = currentRow?.dailyReport
        var date by remember(currentRow, dialogPresetWeek) { mutableStateOf(currentRow?.reportDate ?: EthiopianCalendarUtils.todayFormatted()) }
        var weekText by remember(currentRow, dialogPresetWeek) { mutableStateOf((currentRow?.weekNumber ?: dialogPresetWeek).toString()) }
        var issuedText by remember(currentRow) { mutableStateOf((currentRow?.effectiveIssued ?: 0L).takeIf { it > 0L }?.toString() ?: "") }
        var needyText by remember(currentRow) { mutableStateOf((currentRow?.effectiveNeedy ?: 0L).takeIf { it > 0L }?.toString() ?: "") }
        var studentQtyText by remember(currentRow) { mutableStateOf((currentRow?.studentQty ?: 0L).takeIf { it > 0L }?.toString() ?: "") }
        var individualQtyText by remember(currentRow) { mutableStateOf((currentRow?.individualQty ?: 0L).takeIf { it > 0L }?.toString() ?: "") }
        var merchantQtyText by remember(currentRow) { mutableStateOf((currentRow?.merchantQty ?: 0L).takeIf { it > 0L }?.toString() ?: "") }
        var bankText by remember(currentRow) { mutableStateOf((currentRow?.effectiveBankBirr ?: 0.0).takeIf { it > 0.0 }?.let { formatPriceNumber(it) } ?: "") }
        var auditor by remember(currentRow) { mutableStateOf(current?.auditorOnDuty ?: "") }

        val previewStudent = (studentQtyText.toLongOrNull() ?: 0L) * STUDENT_UNIT_PRICE
        val previewIndividual = (individualQtyText.toLongOrNull() ?: 0L) * INDIVIDUAL_UNIT_PRICE
        val previewMerchant = (merchantQtyText.toLongOrNull() ?: 0L) * MERCHANT_UNIT_PRICE
        val previewTotal = previewStudent + previewIndividual + previewMerchant

        AlertDialog(
            onDismissRequest = {
                showWeeklyEntryDialog = false
                editingRow = null
            },
            title = {
                Text(if (currentRow != null) "ሳምንታዊ መዝገብ አስተካክል" else "ሳምንታዊ የዳቦ መዝገብ ሙላ")
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = date,
                            onValueChange = { date = it },
                            label = { Text("ቀን *") },
                            singleLine = true,
                            modifier = Modifier.weight(1.3f)
                        )
                        OutlinedTextField(
                            value = weekText,
                            onValueChange = { weekText = it.filter(Char::isDigit) },
                            label = { Text("ሳምንት #") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(0.8f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = issuedText,
                            onValueChange = { issuedText = it.filter(Char::isDigit) },
                            label = { Text("የወጣ ዳቦ") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = needyText,
                            onValueChange = { needyText = it.filter(Char::isDigit) },
                            label = { Text("ለነዳያን") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = studentQtyText,
                        onValueChange = { studentQtyText = it.filter(Char::isDigit) },
                        label = { Text("የተማሪ E.1 (10 ብር) → ${formatPriceNumber(previewStudent)} ብር") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = individualQtyText,
                        onValueChange = { individualQtyText = it.filter(Char::isDigit) },
                        label = { Text("የግለሰብ F.1 (15 ብር) → ${formatPriceNumber(previewIndividual)} ብር") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = merchantQtyText,
                        onValueChange = { merchantQtyText = it.filter(Char::isDigit) },
                        label = { Text("የነጋዴ G.1 (12 ብር) → ${formatPriceNumber(previewMerchant)} ብር") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Surface(
                        color = ComplianceEmerald.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "አጠቃላይ ብር (E.2+F.2+G.2)፡ ${MediaAndExportUtils.formatBirr(previewTotal)}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = ComplianceEmerald,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    OutlinedTextField(
                        value = bankText,
                        onValueChange = { bankText = filterDecimalInput(it) },
                        label = { Text("ወደ ባንክ የገባ ብር") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = auditor,
                        onValueChange = { auditor = it },
                        label = { Text("የኦዲተር ስም") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (current != null && isOwner) {
                        OutlinedButton(
                            onClick = {
                                showWeeklyEntryDialog = false
                                editingRow = null
                                deletingEntry = current
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("weekly_dialog_delete_${current.id}")
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("መዝገቡን ሰርዝ")
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val sQty = studentQtyText.toLongOrNull() ?: 0L
                        val iQty = individualQtyText.toLongOrNull() ?: 0L
                        val mQty = merchantQtyText.toLongOrNull() ?: 0L
                        val soldVal = sQty + iQty + mQty
                        val needyVal = needyText.toLongOrNull() ?: 0L
                        val issuedVal = issuedText.toLongOrNull() ?: 0L
                        val effIssued = if (issuedVal > 0L) issuedVal else (soldVal + needyVal)
                        val birrVal = (sQty * STUDENT_UNIT_PRICE) + (iQty * INDIVIDUAL_UNIT_PRICE) + (mQty * MERCHANT_UNIT_PRICE)
                        val bankVal = bankText.toDoubleOrNull() ?: 0.0
                        val targetWeek = (weekText.toLongOrNull() ?: dialogPresetWeek).coerceIn(1L, 20L)
                        if (targetWeek > maxWeek) {
                            addedMaxWeek = targetWeek
                        }

                        // Preserve existing non-10/12/15 tier entries (9 & 11) while updating 10, 12, 15
                        val existingDecoded = current?.let {
                            BreadTierCodec.decode(
                                encoded = it.tierBreakdown,
                                fallbackSoldCount = it.soldCount,
                                fallbackRevenue = it.totalRevenueBirr,
                                fallbackBank = it.bankDepositedBirr
                            ).rows
                        } ?: OFFICIAL_BREAD_PRICE_TIERS.map { BreadTierRowData(priceBirr = it.toDouble()) }

                        val updatedRows = existingDecoded.map { tier ->
                            when {
                                abs(tier.priceBirr - STUDENT_UNIT_PRICE) < 0.05 -> tier.copy(count = sQty, bankDeposited = 0.0)
                                abs(tier.priceBirr - MERCHANT_UNIT_PRICE) < 0.05 -> tier.copy(count = mQty, bankDeposited = 0.0)
                                abs(tier.priceBirr - INDIVIDUAL_UNIT_PRICE) < 0.05 -> tier.copy(count = iQty, bankDeposited = 0.0)
                                else -> tier.copy(bankDeposited = 0.0)
                            }
                        }

                        val payload = BreadDailyReport(
                            id = current?.id.orEmpty(),
                            reportDate = date.trim(),
                            weekNumber = targetWeek,
                            monthLabel = current?.monthLabel?.ifBlank { EthiopianCalendarUtils.currentMonthAmharic() }
                                ?: EthiopianCalendarUtils.currentMonthAmharic(),
                            totalIssued = effIssued,
                            givenToNeedy = needyVal,
                            soldCount = soldVal,
                            tierBreakdown = BreadTierCodec.encode(updatedRows),
                            totalRevenueBirr = birrVal,
                            bankDepositedBirr = bankVal,
                            depositSlipBase64 = current?.depositSlipBase64.orEmpty(),
                            auditorOnDuty = auditor.trim().ifBlank { "[ኦዲተር ስም]" },
                            notes = current?.notes.orEmpty()
                        )
                        if (current != null) {
                            onUpdateDailyReport(current.id, payload)
                        } else {
                            onAddDailyReport(payload)
                        }

                        showWeeklyEntryDialog = false
                        editingRow = null
                    },
                    enabled = date.isNotBlank()
                ) { Text(if (currentRow != null) "ለውጥ አስቀምጥ" else "መዝግብ") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showWeeklyEntryDialog = false
                        editingRow = null
                    }
                ) { Text("ይቅር") }
            }
        )
    }

    if (isOwner) {
        deletingEntry?.let { target ->
            AlertDialog(
                onDismissRequest = { deletingEntry = null },
                title = { Text("ሳምንታዊ መዝገብ ይሰረዝ?") },
                text = { Text("የ${target.reportDate} (${target.weekNumber}ኛ ሳምንት) መዝገብ በቋሚነት ይሰረዛል።") },
                confirmButton = {
                    Button(
                        onClick = {
                            onDeleteDailyReport(target.id)
                            deletingEntry = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson)
                    ) { Text("ሰርዝ") }
                },
                dismissButton = {
                    TextButton(onClick = { deletingEntry = null }) { Text("ይቅር") }
                }
            )
        }
    }
}

@Composable
private fun GroupedHeaderCell(
    text: String,
    width: Dp,
    height: Dp,
    backgroundColor: Color
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .width(width)
            .height(height)
            .background(backgroundColor)
            .border(0.75.dp, MaterialTheme.colorScheme.outline)
            .padding(horizontal = 4.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
