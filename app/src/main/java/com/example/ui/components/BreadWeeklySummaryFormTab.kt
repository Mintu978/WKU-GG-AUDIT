package com.example.ui.components

import android.widget.Toast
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BreadDailyReport
import com.example.data.model.BreadMerchantLog
import com.example.data.model.BreadMerchantSheet
import com.example.data.model.SystemSettings
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.utils.MediaAndExportUtils

private data class WeeklyMergedDayRow(
    val weekNumber: Long,
    val reportDate: String,
    val dailyReport: BreadDailyReport?,
    val matchedMerchantLogs: List<BreadMerchantLog> = emptyList(),
    val effectiveIssued: Long = 0L,
    val effectiveNeedy: Long = 0L,
    val effectiveSoldCount: Long = 0L,
    val effectiveSoldBirr: Double = 0.0,
    val effectiveBankBirr: Double = 0.0,
    val merchantSoldCount: Long = 0L,
    val merchantSoldBirr: Double = 0.0,
    val merchantUnpaidDube: Double = 0.0
)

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

/**
 * Parses an Ethiopian or ISO date string into a chronological (year, month, day) sort key
 * so dates within a week are ordered chronologically rather than alphabetically by month name.
 */
internal fun parseEthiopianDateSortKey(rawDate: String): Triple<Int, Int, Int> {
    val clean = rawDate.trim()
    ISO_DATE_REGEX.find(clean)?.let { m ->
        val y = m.groupValues[1].toIntOrNull() ?: 9999
        val mo = m.groupValues[2].toIntOrNull() ?: 99
        val d = m.groupValues[3].toIntOrNull() ?: 99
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

private val BREAD_DATE_COMPARATOR = compareBy<String>(
    { parseEthiopianDateSortKey(it).first },
    { parseEthiopianDateSortKey(it).second },
    { parseEthiopianDateSortKey(it).third },
    { it }
)

private fun resolveWeekForMerchantLog(
    log: BreadMerchantLog,
    dailyById: Map<String, BreadDailyReport>,
    dailyByDate: Map<String, List<BreadDailyReport>>,
    merchantSheets: List<BreadMerchantSheet>,
    fallbackDateIndex: Int
): Long {
    // 1. Direct link to a daily report ID
    dailyById[log.dailyReportId]?.let { linked ->
        return linked.weekNumber.coerceIn(1L, 20L)
    }
    // 2. Explicit week tag encoded on merchant log ("week_2")
    if (log.dailyReportId.startsWith("week_")) {
        log.dailyReportId.removePrefix("week_").toLongOrNull()?.takeIf { it in 1L..20L }?.let { return it }
    }
    val dateKey = log.reportDate.trim()
    // 3. Matching daily report by date
    dailyByDate[dateKey]?.firstOrNull()?.let { matchedDaily ->
        return matchedDaily.weekNumber.coerceIn(1L, 20L)
    }
    // 4. Matching saved merchant sheet containing this date with week in title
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

/**
 * Official Monthly / Weekly Form: በወር ውስጥ በጾም ወቅት የሚወጡ ዳቦዎች መከታተያና ወርሃዊ/ሳምንታዊ ሪፖርት
 * - 6-column weekly table (ተ.ቁ | ቀን | የወጣ ዳቦ ብዛት | ለነዳያን የተሰጠ ዳቦ | የተሸጠ ዳቦ | የተሸጠ ዳቦ በብር)
 * - In "ሁሉም ወራት" mode, separates placement strictly by week number only (not by month)
 * - Allows adding extra weeks (`+ ሳምንት ጨምር`) persisted to Firestore
 * - Bottom analysis table (`የወሩ ጠቅላላ ድምር ትንታኔ ማስቀመጫ ሰንጠረዥ`):
 *   - Keeps የወጣ ዳቦ ድምር, የተሸጠ ዳቦ ድምር, ለነደያን የተሰጠ ዳቦ ድምር
 *   - Removes የብር ድምር
 *   - Adds 6 manually fillable & persisted fields for Student, Individual, and Merchant bread counts & Birr totals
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

    val mergedRows = remember(filteredDailyReports, filteredMerchantLogs, merchantSheets) {
        val dailyById = filteredDailyReports.associateBy { it.id }
        val dailyByDate = filteredDailyReports
            .filter { it.reportDate.trim().isNotBlank() }
            .groupBy { it.reportDate.trim() }

        // Group strictly by (weekNumber, reportDate) — never separated by monthLabel
        val dailyGroups = filteredDailyReports
            .groupBy { it.weekNumber.coerceIn(1L, 20L) to it.reportDate.trim() }

        val sortedMerchantDates = filteredMerchantLogs
            .map { it.reportDate.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .sortedWith(BREAD_DATE_COMPARATOR)
        val merchantDateIndexMap = sortedMerchantDates.withIndex().associate { it.value to it.index }

        val merchantGroups = filteredMerchantLogs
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
        allKeys.map { key ->
            val (weekNum, dateKey) = key
            val dailyList = dailyGroups[key].orEmpty()
            val primaryDaily = dailyList.firstOrNull()
            val matchedLogs = merchantGroups[key].orEmpty()

            val dailyIssued = dailyList.sumOf { it.totalIssued.coerceAtLeast(0L) }
            val dailyNeedy = dailyList.sumOf { it.givenToNeedy.coerceAtLeast(0L) }
            val dailySold = dailyList.sumOf { it.soldCount.coerceAtLeast(0L) }
            val dailyBirr = dailyList.sumOf { it.totalRevenueBirr.coerceAtLeast(0.0) }
            val dailyBank = dailyList.sumOf { it.bankDepositedBirr.coerceAtLeast(0.0) }

            val merchantQty = matchedLogs.sumOf { it.breadCount.coerceAtLeast(0L) }
            val merchantBirr = matchedLogs.sumOf { it.breadBirr.coerceAtLeast(0.0) }
            val merchantUnpaid = matchedLogs
                .filter { !it.settled && it.unpaidCreditToday > 0.0 }
                .sumOf { it.unpaidCreditToday }

            val effSoldCount = maxOf(dailySold, merchantQty)
            val effSoldBirr = maxOf(dailyBirr, merchantBirr)
            val effNeedy = dailyNeedy
            val effIssued = if (dailyIssued > 0L) dailyIssued else (effSoldCount + effNeedy)

            WeeklyMergedDayRow(
                weekNumber = weekNum,
                reportDate = dateKey,
                dailyReport = primaryDaily,
                matchedMerchantLogs = matchedLogs,
                effectiveIssued = effIssued,
                effectiveNeedy = effNeedy,
                effectiveSoldCount = effSoldCount,
                effectiveSoldBirr = effSoldBirr,
                effectiveBankBirr = dailyBank,
                merchantSoldCount = merchantQty,
                merchantSoldBirr = merchantBirr,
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

    val byWeek = remember(mergedRows) {
        mergedRows.groupBy { it.weekNumber }.toSortedMap()
    }

    // Persistent Weekly/Monthly metadata & manual summary fields stored safely in BreadMerchantSheet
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

    val autoTotalIssued = activeMergedRows.sumOf { it.effectiveIssued }
    val autoTotalSold = activeMergedRows.sumOf { it.effectiveSoldCount }
    val autoTotalNeedy = activeMergedRows.sumOf { it.effectiveNeedy }
    val autoMerchantTotalQty = activeMergedRows.sumOf { it.merchantSoldCount }
    val autoMerchantTotalBirr = activeMergedRows.sumOf { it.merchantSoldBirr }
    val totalBank = activeMergedRows.sumOf { it.effectiveBankBirr }
    val totalUnpaidDube = if (isAllMonthsMode && selectedWeekFilter != null) {
        activeMergedRows.sumOf { it.merchantUnpaidDube }
    } else {
        filteredMerchantLogs.filter { !it.settled && it.unpaidCreditToday > 0.0 }.sumOf { it.unpaidCreditToday }
    }

    val savedNeedyFromNotes = remember(metaSheet?.notes) {
        metaSheet?.notes?.substringAfter("needy=", "")?.takeIf { it.isNotBlank() }
    }

    // Editable overrides for auto-summed top 3 summary rows
    var issuedSummaryOverride by remember(mergedRows.size, autoTotalIssued, selectedMonth, metaSheet?.id, metaSheet?.d2RemainingBirr) {
        mutableStateOf(metaSheet?.d2RemainingBirr?.takeIf { it.isNotBlank() })
    }
    var soldSummaryOverride by remember(mergedRows.size, autoTotalSold, selectedMonth, metaSheet?.id, metaSheet?.d2NetIncomeBirr) {
        mutableStateOf(metaSheet?.d2NetIncomeBirr?.takeIf { it.isNotBlank() })
    }
    var needySummaryOverride by remember(mergedRows.size, autoTotalNeedy, selectedMonth, metaSheet?.id, savedNeedyFromNotes) {
        mutableStateOf(savedNeedyFromNotes)
    }

    // 6 Manual fields requested for የወሩ ጠቅላላ ድምር ትንታኔ ማስቀመጫ ሰንጠረዥ
    // Merchant Qty & Birr auto-default from cross-checked merchant logs unless manually overridden
    var studentQtyText by remember(selectedMonth, metaSheet?.id, metaSheet?.d1SoldBread) {
        mutableStateOf(metaSheet?.d1SoldBread.orEmpty())
    }
    var studentBirrText by remember(selectedMonth, metaSheet?.id, metaSheet?.d1SoldBirr) {
        mutableStateOf(metaSheet?.d1SoldBirr.orEmpty())
    }
    var individualQtyText by remember(selectedMonth, metaSheet?.id, metaSheet?.d2SoldBread) {
        mutableStateOf(metaSheet?.d2SoldBread.orEmpty())
    }
    var individualBirrText by remember(selectedMonth, metaSheet?.id, metaSheet?.d2SoldBirr) {
        mutableStateOf(metaSheet?.d2SoldBirr.orEmpty())
    }
    var merchantQtyOverride by remember(selectedMonth, metaSheet?.id, metaSheet?.d1RemainingBirr) {
        mutableStateOf(metaSheet?.d1RemainingBirr?.takeIf { it.isNotBlank() })
    }
    var merchantBirrOverride by remember(selectedMonth, metaSheet?.id, metaSheet?.d1NetIncomeBirr) {
        mutableStateOf(metaSheet?.d1NetIncomeBirr?.takeIf { it.isNotBlank() })
    }

    val merchantQtyDisplayText = merchantQtyOverride ?: if (autoMerchantTotalQty > 0L) autoMerchantTotalQty.toString() else ""
    val merchantBirrDisplayText = merchantBirrOverride ?: if (autoMerchantTotalBirr > 0.0) formatPriceNumber(autoMerchantTotalBirr) else ""

    fun persistMonthlyMeta(targetMaxWeek: Long = maxWeek, showToast: Boolean = false) {
        val sheetPayload = BreadMerchantSheet(
            id = localMetaSheetId.ifBlank { metaSheet?.id.orEmpty() },
            sheetTitle = metaTitleKey,
            dateOne = targetMaxWeek.coerceIn(4L, 20L).toString(),
            dateTwo = selectedMonth.take(40),
            d1SoldBread = studentQtyText.trim().take(40),
            d1SoldBirr = studentBirrText.trim().take(40),
            d2SoldBread = individualQtyText.trim().take(40),
            d2SoldBirr = individualBirrText.trim().take(40),
            d1RemainingBirr = merchantQtyOverride.orEmpty().trim().take(40),
            d1NetIncomeBirr = merchantBirrOverride.orEmpty().trim().take(40),
            d2RemainingBirr = issuedSummaryOverride.orEmpty().trim().take(40),
            d2NetIncomeBirr = soldSummaryOverride.orEmpty().trim().take(40),
            notes = needySummaryOverride.orEmpty().trim().let { if (it.isNotEmpty()) "needy=$it" else "" },
            savedByName = currentUserName.ifBlank { "ኦዲተር" }
        )
        onSaveMerchantSheet(sheetPayload) { savedId ->
            localMetaSheetId = savedId
            if (showToast) {
                Toast.makeText(context, "የወሩ ትንታኔና ሳምንታት ተቀምጠዋል", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val totalIssued = issuedSummaryOverride?.toLongOrNull() ?: autoTotalIssued
    val totalSold = soldSummaryOverride?.toLongOrNull() ?: autoTotalSold
    val totalNeedy = needySummaryOverride?.toLongOrNull() ?: autoTotalNeedy
    val studentQtyVal = studentQtyText.toLongOrNull() ?: 0L
    val studentBirrVal = studentBirrText.toDoubleOrNull() ?: 0.0
    val individualQtyVal = individualQtyText.toLongOrNull() ?: 0L
    val individualBirrVal = individualBirrText.toDoubleOrNull() ?: 0.0
    val merchantQtyVal = merchantQtyDisplayText.toLongOrNull() ?: 0L
    val merchantBirrVal = merchantBirrDisplayText.toDoubleOrNull() ?: 0.0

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
                            text = if (isAllMonthsMode) {
                                "ሁሉም ወራት፡ በሳምንት ብቻ ተለይቶ የተደረደረ (1ኛ–${maxWeek}ኛ ሳምንት • ${activeMergedRows.size} ቀናት)"
                            } else {
                                "ከዕለታዊ ዳቦ ቅጽ (${filteredDailyReports.size} ቀናት) እና ከነጋዴ ዱቤ (${filteredMerchantLogs.size} መዛግብት) በቀን እና በሳምንት ተገናዝቦ የተጠቃለለ"
                            },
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

                // In "ሁሉም ወራት" mode, allow separating / filtering placement strictly by week only (never by month)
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
                                    persistMonthlyMeta(targetMaxWeek = nextMax, showToast = false)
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

                // 6-Column Weekly Table (Removed merchant qty & merchant Birr columns per request)
                val colWeek = 78.dp
                val colDate = 100.dp
                val colIssued = 94.dp
                val colNeedy = 98.dp
                val colSold = 90.dp
                val colBirr = 104.dp
                val rowHeight = 40.dp

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .border(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Row {
                        PaperTableHeaderCell("ተ.ቁ", colWeek, height = 54.dp)
                        PaperTableHeaderCell("ቀን", colDate, height = 54.dp)
                        PaperTableHeaderCell("የወጣ ዳቦ ብዛት", colIssued, height = 54.dp)
                        PaperTableHeaderCell("ለነዳያን የተሰጠ ዳቦ", colNeedy, height = 54.dp)
                        PaperTableHeaderCell("የተሸጠ ዳቦ", colSold, height = 54.dp)
                        PaperTableHeaderCell("የተሸጠ ዳቦ በብር", colBirr, height = 54.dp)
                    }

                    weeksToDisplay.forEach { weekNum ->
                        val weekEntries = byWeek[weekNum].orEmpty().sortedWith(
                            compareBy(
                                { parseEthiopianDateSortKey(it.reportDate).first },
                                { parseEthiopianDateSortKey(it.reportDate).second },
                                { parseEthiopianDateSortKey(it.reportDate).third },
                                { it.reportDate }
                            )
                        )
                        val slots = maxOf(5, weekEntries.size)
                        val showWeekSubtotal = isAllMonthsMode && weekEntries.isNotEmpty()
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
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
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
                                        PaperTableDataCell(row?.reportDate ?: "", colDate, height = rowHeight, bold = row != null)
                                        PaperTableDataCell(row?.let { formatTableCount(it.effectiveIssued) } ?: "", colIssued, height = rowHeight)
                                        PaperTableDataCell(row?.let { formatTableCount(it.effectiveNeedy) } ?: "", colNeedy, height = rowHeight)
                                        PaperTableDataCell(row?.let { formatTableCount(it.effectiveSoldCount) } ?: "", colSold, height = rowHeight)
                                        PaperTableDataCell(
                                            text = row?.let { formatTableNumber(it.effectiveSoldBirr) } ?: "",
                                            width = colBirr,
                                            height = rowHeight,
                                            bold = row != null && row.effectiveSoldBirr > 0.0,
                                            textColor = if (row != null && row.effectiveSoldBirr > 0.0) ComplianceEmerald else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                                if (showWeekSubtotal) {
                                    val wkIssued = weekEntries.sumOf { it.effectiveIssued }
                                    val wkNeedy = weekEntries.sumOf { it.effectiveNeedy }
                                    val wkSold = weekEntries.sumOf { it.effectiveSoldCount }
                                    val wkBirr = weekEntries.sumOf { it.effectiveSoldBirr }
                                    Row(
                                        modifier = Modifier.background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f))
                                    ) {
                                        PaperTableDataCell("የ${weekNum}ኛ ድምር", colDate, height = rowHeight, bold = true)
                                        PaperTableDataCell(formatTableCount(wkIssued), colIssued, height = rowHeight, bold = true)
                                        PaperTableDataCell(formatTableCount(wkNeedy), colNeedy, height = rowHeight, bold = true)
                                        PaperTableDataCell(formatTableCount(wkSold), colSold, height = rowHeight, bold = true)
                                        PaperTableDataCell(
                                            text = formatTableNumber(wkBirr),
                                            width = colBirr,
                                            height = rowHeight,
                                            bold = true,
                                            textColor = ComplianceEmerald
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // BOTTOM SUMMARY TABLE: የወሩ ጠቅላላ ድምር ትንታኔ ማስቀመጫ ሰንጠረዥ
                Text(
                    text = if (selectedMonth == "ሁሉም") {
                        "የወሩ ጠቅላላ ድምር ትንታኔ ማስቀመጫ ሰንጠረዥ"
                    } else {
                        "የ$selectedMonth ወር ጠቅላላ ድምር ትንታኔ ማስቀመጫ ሰንጠረዥ"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                val summaryBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                val issuedSummaryText = issuedSummaryOverride ?: if (autoTotalIssued > 0L) autoTotalIssued.toString() else ""
                val soldSummaryText = soldSummaryOverride ?: if (autoTotalSold > 0L) autoTotalSold.toString() else ""
                val needySummaryText = needySummaryOverride ?: if (autoTotalNeedy > 0L) autoTotalNeedy.toString() else ""

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    EditableSummaryAnalysisRow(
                        label = "የወጣ ዳቦ ድምር",
                        value = issuedSummaryText,
                        onValueChange = { issuedSummaryOverride = it.ifEmpty { null } },
                        decimal = false,
                        enabled = canFillAndEdit,
                        backgroundColor = summaryBg,
                        tag = "weekly_summary_issued"
                    )
                    EditableSummaryAnalysisRow(
                        label = "የተሸጠ ዳቦ ድምር",
                        value = soldSummaryText,
                        onValueChange = { soldSummaryOverride = it.ifEmpty { null } },
                        decimal = false,
                        enabled = canFillAndEdit,
                        backgroundColor = MaterialTheme.colorScheme.surface,
                        tag = "weekly_summary_sold"
                    )
                    EditableSummaryAnalysisRow(
                        label = "ለነደያን የተሰጠ ዳቦ ድምር",
                        value = needySummaryText,
                        onValueChange = { needySummaryOverride = it.ifEmpty { null } },
                        decimal = false,
                        enabled = canFillAndEdit,
                        backgroundColor = summaryBg,
                        tag = "weekly_summary_needy"
                    )
                    // 6 Manual Fields: Student, Individual, Merchant (Qty & Birr) — Removed የብር ድምር
                    EditableSummaryAnalysisRow(
                        label = "ለተማሪ የተሸጠ ብዛት ድምር",
                        value = studentQtyText,
                        onValueChange = { studentQtyText = it },
                        decimal = false,
                        enabled = canFillAndEdit,
                        backgroundColor = MaterialTheme.colorScheme.surface,
                        tag = "weekly_summary_student_qty"
                    )
                    EditableSummaryAnalysisRow(
                        label = "ለተማሪ የተሸጠ ዳቦ በብር ድምር",
                        value = studentBirrText,
                        onValueChange = { studentBirrText = it },
                        decimal = true,
                        suffix = "ብር",
                        enabled = canFillAndEdit,
                        backgroundColor = summaryBg,
                        valueColor = ComplianceEmerald,
                        tag = "weekly_summary_student_birr"
                    )
                    EditableSummaryAnalysisRow(
                        label = "ለግለሰብ የተሸጠ ብዛት ድምር",
                        value = individualQtyText,
                        onValueChange = { individualQtyText = it },
                        decimal = false,
                        enabled = canFillAndEdit,
                        backgroundColor = MaterialTheme.colorScheme.surface,
                        tag = "weekly_summary_individual_qty"
                    )
                    EditableSummaryAnalysisRow(
                        label = "ለግለሰብ የተሸጠ ዳቦ በብር ድምር",
                        value = individualBirrText,
                        onValueChange = { individualBirrText = it },
                        decimal = true,
                        suffix = "ብር",
                        enabled = canFillAndEdit,
                        backgroundColor = summaryBg,
                        valueColor = ComplianceEmerald,
                        tag = "weekly_summary_individual_birr"
                    )
                    EditableSummaryAnalysisRow(
                        label = "ለነጋዴ የተሸጠ ብዛት ድምር",
                        value = merchantQtyDisplayText,
                        onValueChange = { merchantQtyOverride = it.ifEmpty { null } },
                        decimal = false,
                        enabled = canFillAndEdit,
                        backgroundColor = MaterialTheme.colorScheme.surface,
                        tag = "weekly_summary_merchant_qty"
                    )
                    EditableSummaryAnalysisRow(
                        label = "ለነጋዴ የተሸጠ ዳቦ በብር ድምር",
                        value = merchantBirrDisplayText,
                        onValueChange = { merchantBirrOverride = it.ifEmpty { null } },
                        decimal = true,
                        suffix = "ብር",
                        enabled = canFillAndEdit,
                        backgroundColor = summaryBg,
                        valueColor = ComplianceEmerald,
                        tag = "weekly_summary_merchant_birr"
                    )
                }

                if (canFillAndEdit) {
                    Button(
                        onClick = { persistMonthlyMeta(targetMaxWeek = maxWeek, showToast = true) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("weekly_save_summary_btn")
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("የወሩን ድምር ትንታኔ አስቀምጥ")
                    }
                }

                // Live Bank & Credit Reconciliation Strip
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
                                MediaAndExportUtils.formatBirr(totalBank),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = ComplianceEmerald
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
                    val weeklyLines = listOf("ሳምንት | ቀን | የወጣ | ለነዳያን | የተሸጠ | በብር") +
                        weeksToDisplay.flatMap { wk ->
                            val items = byWeek[wk].orEmpty().sortedWith(
                                compareBy(
                                    { parseEthiopianDateSortKey(it.reportDate).first },
                                    { parseEthiopianDateSortKey(it.reportDate).second },
                                    { parseEthiopianDateSortKey(it.reportDate).third },
                                    { it.reportDate }
                                )
                            )
                            if (items.isEmpty()) {
                                listOf("${wk}ኛ ሳምንት | — | 0 | 0 | 0 | 0.00 ብር")
                            } else {
                                items.map { row ->
                                    "${wk}ኛ ሳምንት | ${row.reportDate} | ${row.effectiveIssued} | ${row.effectiveNeedy} | ${row.effectiveSoldCount} | ${MediaAndExportUtils.formatBirr(row.effectiveSoldBirr)}"
                                }
                            }
                        }
                    listOf(
                        "ሳምንታዊ ዝርዝር" to weeklyLines,
                        "የወሩ ጠቅላላ ድምር ትንታኔ ማስቀመጫ ሰንጠረዥ" to listOf(
                            "የወጣ ዳቦ ድምር፡ $totalIssued",
                            "የተሸጠ ዳቦ ድምር፡ $totalSold",
                            "ለነደያን የተሰጠ ዳቦ ድምር፡ $totalNeedy",
                            "ለተማሪ የተሸጠ ብዛት ድምር፡ $studentQtyVal",
                            "ለተማሪ የተሸጠ ዳቦ በብር ድምር፡ ${MediaAndExportUtils.formatBirr(studentBirrVal)}",
                            "ለግለሰብ የተሸጠ ብዛት ድምር፡ $individualQtyVal",
                            "ለግለሰብ የተሸጠ ዳቦ በብር ድምር፡ ${MediaAndExportUtils.formatBirr(individualBirrVal)}",
                            "ለነጋዴ የተሸጠ ብዛት ድምር፡ $merchantQtyVal",
                            "ለነጋዴ የተሸጠ ዳቦ በብር ድምር፡ ${MediaAndExportUtils.formatBirr(merchantBirrVal)}",
                            "ባንክ የገባ ገንዘብ፡ ${MediaAndExportUtils.formatBirr(totalBank)}",
                            "ያልተሰበሰበ ዱቤ፡ ${MediaAndExportUtils.formatBirr(totalUnpaidDube)}"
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
                            MediaAndExportUtils.exportCsvAndShare(
                                context = context,
                                fileName = "WKU_Fasting_Bread_Monthly_Report",
                                headers = listOf("ሳምንት", "ቀን", "የወጣ ዳቦ", "ለነዳያን", "የተሸጠ", "የተሸጠ በብር", "ባንክ የገባ", "ኦዲተር"),
                                rows = activeMergedRows.map { row ->
                                    val dr = row.dailyReport
                                    listOf(
                                        "${row.weekNumber}ኛ ሳምንት",
                                        row.reportDate,
                                        row.effectiveIssued.toString(),
                                        row.effectiveNeedy.toString(),
                                        row.effectiveSoldCount.toString(),
                                        row.effectiveSoldBirr.toString(),
                                        row.effectiveBankBirr.toString(),
                                        dr?.auditorOnDuty.orEmpty()
                                    )
                                },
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
        var date by remember(currentRow, dialogPresetWeek) { mutableStateOf(currentRow?.reportDate ?: com.example.utils.EthiopianCalendarUtils.todayFormatted()) }
        var weekText by remember(currentRow, dialogPresetWeek) { mutableStateOf((currentRow?.weekNumber ?: dialogPresetWeek).toString()) }
        var issuedText by remember(currentRow) { mutableStateOf((currentRow?.effectiveIssued ?: 0L).takeIf { it > 0L }?.toString() ?: "") }
        var needyText by remember(currentRow) { mutableStateOf((currentRow?.effectiveNeedy ?: 0L).takeIf { it > 0L }?.toString() ?: "") }
        var soldText by remember(currentRow) { mutableStateOf((currentRow?.effectiveSoldCount ?: 0L).takeIf { it > 0L }?.toString() ?: "") }
        var birrText by remember(currentRow) { mutableStateOf((currentRow?.effectiveSoldBirr ?: 0.0).takeIf { it > 0.0 }?.let { formatPriceNumber(it) } ?: "") }
        var bankText by remember(currentRow) { mutableStateOf((currentRow?.effectiveBankBirr ?: 0.0).takeIf { it > 0.0 }?.let { formatPriceNumber(it) } ?: "") }
        var auditor by remember(currentRow) { mutableStateOf(current?.auditorOnDuty ?: "") }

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
                            label = { Text("የወጣ ዳቦ ብዛት") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = needyText,
                            onValueChange = { needyText = it.filter(Char::isDigit) },
                            label = { Text("ለነዳያን የተሰጠ") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = soldText,
                            onValueChange = { soldText = it.filter(Char::isDigit) },
                            label = { Text("የተሸጠ ዳቦ") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = birrText,
                            onValueChange = { birrText = filterDecimalInput(it) },
                            label = { Text("የተሸጠ ዳቦ በብር") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = bankText,
                        onValueChange = { bankText = filterDecimalInput(it) },
                        label = { Text("ወደ ባንክ የገባ ብር") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = auditor,
                        onValueChange = { auditor = it },
                        label = { Text("የኦዲተር ስም") },
                        singleLine = true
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
                        val issuedVal = issuedText.toLongOrNull() ?: 0L
                        val needyVal = needyText.toLongOrNull() ?: 0L
                        val soldVal = soldText.toLongOrNull() ?: (issuedVal - needyVal).coerceAtLeast(0L)
                        val effIssued = if (issuedVal > 0L) issuedVal else (soldVal + needyVal)
                        val birrVal = birrText.toDoubleOrNull() ?: 0.0
                        val bankVal = bankText.toDoubleOrNull() ?: 0.0
                        val targetWeek = (weekText.toLongOrNull() ?: dialogPresetWeek).coerceIn(1L, 20L)
                        if (targetWeek > maxWeek) {
                            addedMaxWeek = targetWeek
                        }

                        val hasDailyChanges = current != null || effIssued > 0L || soldVal > 0L || birrVal > 0.0 || bankVal > 0.0
                        if (hasDailyChanges) {
                            val payload = BreadDailyReport(
                                id = current?.id.orEmpty(),
                                reportDate = date.trim(),
                                weekNumber = targetWeek,
                                monthLabel = current?.monthLabel?.ifBlank { "የካቲት" }
                                    ?: com.example.utils.EthiopianCalendarUtils.currentMonthAmharic(),
                                totalIssued = effIssued,
                                givenToNeedy = needyVal,
                                soldCount = soldVal,
                                tierBreakdown = current?.tierBreakdown.orEmpty(),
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
                        }

                        showWeeklyEntryDialog = false
                        editingRow = null
                    },
                    enabled = date.isNotBlank() && (
                        currentRow != null ||
                            (issuedText.toLongOrNull() ?: 0L) > 0L ||
                            (soldText.toLongOrNull() ?: 0L) > 0L ||
                            (birrText.toDoubleOrNull() ?: 0.0) > 0.0
                        )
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
private fun EditableSummaryAnalysisRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    decimal: Boolean,
    suffix: String = "",
    enabled: Boolean,
    backgroundColor: Color,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    tag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .background(backgroundColor)
            .border(0.6.dp, MaterialTheme.colorScheme.outlineVariant)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1.35f)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End,
            modifier = Modifier
                .weight(1f)
                .height(36.dp)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp)
        ) {
            BasicTextField(
                value = value,
                onValueChange = { raw ->
                    onValueChange(if (decimal) filterDecimalInput(raw) else raw.filter(Char::isDigit))
                },
                enabled = enabled,
                singleLine = true,
                textStyle = TextStyle(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = valueColor,
                    textAlign = TextAlign.End
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number
                ),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterEnd, modifier = Modifier.fillMaxSize()) {
                        if (value.isEmpty()) {
                            Text(
                                text = "0",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = valueColor.copy(alpha = 0.45f)
                            )
                        }
                        inner()
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag(tag)
            )
            if (suffix.isNotBlank()) {
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = suffix,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = valueColor
                )
            }
        }
    }
}
