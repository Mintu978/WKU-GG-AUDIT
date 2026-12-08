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
import androidx.compose.foundation.text.BasicTextField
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
    val merchantLogsForDate: List<BreadMerchantLog>,
    val merchantSoldQty: Long,
    val merchantSoldBirr: Double,
    val merchantUnpaidDube: Double
)

private val WEEK_NUMBER_REGEX = Regex("([1-9][0-9]?)\\s*ኛ")

private fun inferWeekForMerchantOnlyDate(
    dateKey: String,
    dateIndexInSorted: Int,
    merchantSheets: List<BreadMerchantSheet>
): Long {
    val matchingSheet = merchantSheets.firstOrNull {
        it.dateOne.trim() == dateKey || it.dateTwo.trim() == dateKey
    }
    if (matchingSheet != null) {
        val fromTitle = WEEK_NUMBER_REGEX.find(matchingSheet.sheetTitle)?.groupValues?.getOrNull(1)?.toLongOrNull()
        if (fromTitle != null && fromTitle in 1L..20L) return fromTitle
    }
    return ((dateIndexInSorted / 5) + 1L).coerceIn(1L, 20L)
}

/**
 * Official Form 2: በጾም ወቅት የሚወጡ ዳቦዎች መከታተያና ሪፖርት ማቅረቢያ ቅጽ።
 * Automatically fetches & merges weekly transactions from BOTH:
 * 1) ዕለታዊ ቅጽ (`dailyReports`)
 * 2) የነጋዴ ዱቤ ቅጽ (`merchantLogs` & `merchantSheets`)
 * Every row (whether from Daily, Merchant Dube, or empty) and every summary cell is editable.
 */
@Composable
fun BreadWeeklySummaryFormTab(
    settings: SystemSettings,
    canFillAndEdit: Boolean,
    isOwner: Boolean,
    dailyReports: List<BreadDailyReport>,
    merchantLogs: List<BreadMerchantLog>,
    merchantSheets: List<BreadMerchantSheet> = emptyList(),
    onAddDailyReport: (BreadDailyReport) -> Unit,
    onUpdateDailyReport: (reportId: String, report: BreadDailyReport) -> Unit,
    onDeleteDailyReport: (reportId: String) -> Unit,
    onAddMerchantLog: (BreadMerchantLog) -> Unit = {},
    onUpdateMerchantLog: (logId: String, log: BreadMerchantLog) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current

    val availableMonths = remember(dailyReports) {
        dailyReports.map { it.monthLabel.trim() }.filter { it.isNotBlank() }.distinct()
    }
    var selectedMonth by remember { mutableStateOf("ሁሉም") }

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

    // Merge BOTH dailyReports AND merchantLogs into unified weekly rows so no transaction is missed
    val mergedRows = remember(filteredDailyReports, filteredMerchantLogs, merchantSheets) {
        val rows = mutableListOf<WeeklyMergedDayRow>()
        val consumedMerchantIds = mutableSetOf<String>()

        filteredDailyReports.sortedWith(compareBy({ it.weekNumber }, { it.reportDate })).forEach { report ->
            val dateKey = report.reportDate.trim()
            val matched = filteredMerchantLogs.filter { log ->
                (log.dailyReportId.isNotBlank() && log.dailyReportId == report.id) ||
                    (dateKey.isNotBlank() && log.reportDate.trim() == dateKey)
            }
            consumedMerchantIds.addAll(matched.map { it.id })
            rows.add(
                WeeklyMergedDayRow(
                    weekNumber = report.weekNumber.coerceIn(1L, 20L),
                    reportDate = report.reportDate,
                    dailyReport = report,
                    merchantLogsForDate = matched,
                    merchantSoldQty = matched.sumOf { it.breadCount },
                    merchantSoldBirr = matched.sumOf { it.breadBirr },
                    merchantUnpaidDube = matched.filter { !it.settled && it.unpaidCreditToday > 0.0 }
                        .sumOf { it.unpaidCreditToday }
                )
            )
        }

        // Also include dates recorded ONLY in የነጋዴ ዱቤ ቅጽ (without a daily report yet!)
        val orphanMerchantByDate = filteredMerchantLogs
            .filter { it.id !in consumedMerchantIds && it.reportDate.isNotBlank() }
            .groupBy { it.reportDate.trim() }
            .toSortedMap()

        orphanMerchantByDate.entries.forEachIndexed { idx, (dateKey, logs) ->
            val weekNum = inferWeekForMerchantOnlyDate(dateKey, idx, merchantSheets)
            rows.add(
                WeeklyMergedDayRow(
                    weekNumber = weekNum,
                    reportDate = dateKey,
                    dailyReport = null,
                    merchantLogsForDate = logs,
                    merchantSoldQty = logs.sumOf { it.breadCount },
                    merchantSoldBirr = logs.sumOf { it.breadBirr },
                    merchantUnpaidDube = logs.filter { !it.settled && it.unpaidCreditToday > 0.0 }
                        .sumOf { it.unpaidCreditToday }
                )
            )
        }

        rows.sortedWith(compareBy({ it.weekNumber }, { it.reportDate }))
    }

    val byWeek = remember(mergedRows) {
        mergedRows.groupBy { it.weekNumber }.toSortedMap()
    }
    val maxWeek = maxOf(4L, byWeek.keys.maxOrNull() ?: 4L)
    val weeksToDisplay = (1L..maxWeek).toList()

    val autoTotalIssued = filteredDailyReports.sumOf { it.totalIssued }
    val autoTotalSold = filteredDailyReports.sumOf { it.soldCount }
    val autoTotalNeedy = filteredDailyReports.sumOf { it.givenToNeedy }
    val autoTotalBirr = filteredDailyReports.sumOf { it.totalRevenueBirr }
    val autoTotalMerchantQty = filteredMerchantLogs.sumOf { it.breadCount }
    val autoTotalMerchantBirr = filteredMerchantLogs.sumOf { it.breadBirr }
    val totalBank = filteredDailyReports.sumOf { it.bankDepositedBirr }
    val totalUnpaidDube = filteredMerchantLogs.filter { !it.settled && it.unpaidCreditToday > 0.0 }.sumOf { it.unpaidCreditToday }

    // Direct editable overrides for the bottom summary analysis rows
    var issuedSummaryOverride by remember(filteredDailyReports.size, autoTotalIssued, selectedMonth) { mutableStateOf<String?>(null) }
    var soldSummaryOverride by remember(filteredDailyReports.size, autoTotalSold, selectedMonth) { mutableStateOf<String?>(null) }
    var needySummaryOverride by remember(filteredDailyReports.size, autoTotalNeedy, selectedMonth) { mutableStateOf<String?>(null) }
    var birrSummaryOverride by remember(filteredDailyReports.size, autoTotalBirr, selectedMonth) { mutableStateOf<String?>(null) }
    var merchantQtySummaryOverride by remember(filteredMerchantLogs.size, autoTotalMerchantQty, selectedMonth) { mutableStateOf<String?>(null) }
    var merchantBirrSummaryOverride by remember(filteredMerchantLogs.size, autoTotalMerchantBirr, selectedMonth) { mutableStateOf<String?>(null) }

    val totalIssued = issuedSummaryOverride?.toLongOrNull() ?: autoTotalIssued
    val totalSold = soldSummaryOverride?.toLongOrNull() ?: autoTotalSold
    val totalNeedy = needySummaryOverride?.toLongOrNull() ?: autoTotalNeedy
    val totalBirr = birrSummaryOverride?.toDoubleOrNull() ?: autoTotalBirr
    val totalMerchantQty = merchantQtySummaryOverride?.toLongOrNull() ?: autoTotalMerchantQty
    val totalMerchantBirr = merchantBirrSummaryOverride?.toDoubleOrNull() ?: autoTotalMerchantBirr

    // Tap-to-fill / tap-to-edit dialog state for weekly table rows (supports both daily + merchant data)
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
                // Live Auto-Fetch Sync Indicator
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
                            text = "ከዕለታዊ እና ከነጋዴ ዱቤ ቅጽ (${filteredDailyReports.size} ቀናት) በራስ-ሰር የተጠቃለለ — ማንኛውንም ረድፍ ነክተው ማስተካከል ይችላሉ",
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

                if (canFillAndEdit) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "ጠቅላላ ሳምንታዊ መዝገቦች: ${mergedRows.size} ቀናት",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = {
                                editingRow = null
                                dialogPresetWeek = 1L
                                showWeeklyEntryDialog = true
                            },
                            modifier = Modifier.testTag("weekly_add_entry_btn")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("መዝገብ ሙላ")
                        }
                    }
                }

                // 8-Column Weekly Table (Weeks 1..4+ with Daily & Merchant Sales merged)
                val colWeek = 78.dp
                val colDate = 96.dp
                val colIssued = 88.dp
                val colNeedy = 92.dp
                val colSold = 82.dp
                val colBirr = 98.dp
                val colMerchantQty = 94.dp
                val colMerchantBirr = 104.dp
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
                        PaperTableHeaderCell("ለነጋዴ የተሸጠ ብዛት", colMerchantQty, height = 54.dp)
                        PaperTableHeaderCell("ለነጋዴ የተሸጠ ዳቦ በብር", colMerchantBirr, height = 54.dp)
                    }

                    weeksToDisplay.forEach { weekNum ->
                        val weekEntries = byWeek[weekNum].orEmpty().sortedBy { it.reportDate }
                        val slots = maxOf(5, weekEntries.size)
                        val blockHeight = rowHeight * slots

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
                                    val merchQty = row?.merchantSoldQty ?: 0L
                                    val merchBirr = row?.merchantSoldBirr ?: 0.0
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
                                        PaperTableDataCell(entry?.let { formatTableCount(it.totalIssued) } ?: "", colIssued, height = rowHeight)
                                        PaperTableDataCell(entry?.let { formatTableCount(it.givenToNeedy) } ?: "", colNeedy, height = rowHeight)
                                        PaperTableDataCell(entry?.let { formatTableCount(it.soldCount) } ?: "", colSold, height = rowHeight)
                                        PaperTableDataCell(
                                            text = entry?.let { formatTableNumber(it.totalRevenueBirr) } ?: "",
                                            width = colBirr,
                                            height = rowHeight,
                                            bold = entry != null,
                                            textColor = if (entry != null) ComplianceEmerald else MaterialTheme.colorScheme.onSurface
                                        )
                                        PaperTableDataCell(
                                            text = if (merchQty > 0L) formatTableCount(merchQty) else "",
                                            width = colMerchantQty,
                                            height = rowHeight,
                                            bold = merchQty > 0L
                                        )
                                        PaperTableDataCell(
                                            text = if (merchBirr > 0.0) formatTableNumber(merchBirr) else "",
                                            width = colMerchantBirr,
                                            height = rowHeight,
                                            bold = merchBirr > 0.0,
                                            textColor = if (merchBirr > 0.0) ComplianceEmerald else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // EXACT BOTTOM SUMMARY TABLE: የወሩ ጠቅላላ ድምር ትንታኔ ማስቀመጫ ሰንጠረዥ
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
                val birrSummaryText = birrSummaryOverride ?: if (autoTotalBirr > 0.0) formatPriceNumber(autoTotalBirr) else ""
                val merchantQtySummaryText = merchantQtySummaryOverride ?: if (autoTotalMerchantQty > 0L) autoTotalMerchantQty.toString() else ""
                val merchantBirrSummaryText = merchantBirrSummaryOverride ?: if (autoTotalMerchantBirr > 0.0) formatPriceNumber(autoTotalMerchantBirr) else ""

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
                    EditableSummaryAnalysisRow(
                        label = "የብር ድምር",
                        value = birrSummaryText,
                        onValueChange = { birrSummaryOverride = it.ifEmpty { null } },
                        decimal = true,
                        suffix = "ብር",
                        enabled = canFillAndEdit,
                        backgroundColor = MaterialTheme.colorScheme.surface,
                        valueColor = ComplianceEmerald,
                        tag = "weekly_summary_birr"
                    )
                    EditableSummaryAnalysisRow(
                        label = "ለነጋዴ የተሸጠ ብዛት ድምር",
                        value = merchantQtySummaryText,
                        onValueChange = { merchantQtySummaryOverride = it.ifEmpty { null } },
                        decimal = false,
                        enabled = canFillAndEdit,
                        backgroundColor = summaryBg,
                        tag = "weekly_summary_merchant_qty"
                    )
                    EditableSummaryAnalysisRow(
                        label = "ለነጋዴ የተሸጠ ዳቦ በብር ድምር",
                        value = merchantBirrSummaryText,
                        onValueChange = { merchantBirrSummaryOverride = it.ifEmpty { null } },
                        decimal = true,
                        suffix = "ብር",
                        enabled = canFillAndEdit,
                        backgroundColor = MaterialTheme.colorScheme.surface,
                        valueColor = ComplianceEmerald,
                        tag = "weekly_summary_merchant_birr"
                    )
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

                // Export Official Form 2 as PDF, Word, or Excel
                val buildWeeklySections = {
                    val weeklyLines = listOf("ሳምንት | ቀን | የወጣ | ለነዳያን | የተሸጠ | በብር | ለነጋዴ ብዛት | ለነጋዴ በብር") +
                        weeksToDisplay.flatMap { wk ->
                            val items = byWeek[wk].orEmpty().sortedBy { it.reportDate }
                            if (items.isEmpty()) {
                                listOf("${wk}ኛ ሳምንት | — | 0 | 0 | 0 | 0.00 ብር | 0 | 0.00 ብር")
                            } else {
                                items.map { row ->
                                    val dr = row.dailyReport
                                    "${wk}ኛ ሳምንት | ${row.reportDate} | ${dr?.totalIssued ?: 0} | ${dr?.givenToNeedy ?: 0} | ${dr?.soldCount ?: 0} | ${MediaAndExportUtils.formatBirr(dr?.totalRevenueBirr ?: 0.0)} | ${row.merchantSoldQty} | ${MediaAndExportUtils.formatBirr(row.merchantSoldBirr)}"
                                }
                            }
                        }
                    listOf(
                        "ሳምንታዊ ዝርዝር (ከዕለታዊ እና ከነጋዴ ዱቤ ቅጾች)" to weeklyLines,
                        "የጠቅላላ ድምር ትንታኔ ማስቀመጫ ሰንጠረዥ" to listOf(
                            "የወጣ ዳቦ ድምር፡ $totalIssued",
                            "የተሸጠ ዳቦ ድምር፡ $totalSold",
                            "ለነደያን የተሰጠ ዳቦ ድምር፡ $totalNeedy",
                            "የብር ድምር፡ ${MediaAndExportUtils.formatBirr(totalBirr)}",
                            "ለነጋዴ የተሸጠ ብዛት ድምር፡ $totalMerchantQty",
                            "ለነጋዴ የተሸጠ ዳቦ በብር ድምር፡ ${MediaAndExportUtils.formatBirr(totalMerchantBirr)}",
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
                                fileName = "WKU_Fasting_Bread_Weekly_Form",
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
                                fileName = "WKU_Fasting_Bread_Weekly_Form",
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
                                fileName = "WKU_Fasting_Bread_Weekly_Report",
                                headers = listOf("ሳምንት", "ቀን", "የወጣ ዳቦ", "ለነዳያን", "የተሸጠ", "የተሸጠ በብር", "ለነጋዴ ብዛት", "ለነጋዴ በብር", "ባንክ የገባ", "ኦዲተር"),
                                rows = mergedRows.map { row ->
                                    val dr = row.dailyReport
                                    listOf(
                                        "${row.weekNumber}ኛ ሳምንት",
                                        row.reportDate,
                                        (dr?.totalIssued ?: 0L).toString(),
                                        (dr?.givenToNeedy ?: 0L).toString(),
                                        (dr?.soldCount ?: 0L).toString(),
                                        (dr?.totalRevenueBirr ?: 0.0).toString(),
                                        row.merchantSoldQty.toString(),
                                        row.merchantSoldBirr.toString(),
                                        (dr?.bankDepositedBirr ?: 0.0).toString(),
                                        dr?.auditorOnDuty.orEmpty()
                                    )
                                },
                                shareTitle = "የጾም ዳቦ ሳምንታዊ ሪፖርት",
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
        val existingMerchantQty = currentRow?.merchantSoldQty ?: 0L
        val existingMerchantBirr = currentRow?.merchantSoldBirr ?: 0.0
        var date by remember(currentRow, dialogPresetWeek) { mutableStateOf(currentRow?.reportDate ?: "2019-06-01") }
        var weekText by remember(currentRow, dialogPresetWeek) { mutableStateOf((currentRow?.weekNumber ?: dialogPresetWeek).toString()) }
        var issuedText by remember(currentRow) { mutableStateOf(current?.totalIssued?.takeIf { it > 0L }?.toString() ?: "") }
        var needyText by remember(currentRow) { mutableStateOf(current?.givenToNeedy?.takeIf { it > 0L }?.toString() ?: "") }
        var soldText by remember(currentRow) { mutableStateOf(current?.soldCount?.takeIf { it > 0L }?.toString() ?: "") }
        var birrText by remember(currentRow) { mutableStateOf(current?.totalRevenueBirr?.takeIf { it > 0.0 }?.let { formatPriceNumber(it) } ?: "") }
        var bankText by remember(currentRow) { mutableStateOf(current?.bankDepositedBirr?.takeIf { it > 0.0 }?.let { formatPriceNumber(it) } ?: "") }
        var merchQtyText by remember(currentRow) { mutableStateOf(existingMerchantQty.takeIf { it > 0L }?.toString() ?: "") }
        var merchBirrText by remember(currentRow) { mutableStateOf(existingMerchantBirr.takeIf { it > 0.0 }?.let { formatPriceNumber(it) } ?: "") }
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
                    HorizontalDivider()
                    Text(
                        text = "ለነጋዴ የተሸጠ (ከየነጋዴ ዱቤ ቅጽ ጋር የተገናኘ)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = AuditSapphire
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = merchQtyText,
                            onValueChange = { merchQtyText = it.filter(Char::isDigit) },
                            label = { Text("ለነጋዴ ብዛት") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = merchBirrText,
                            onValueChange = { merchBirrText = filterDecimalInput(it) },
                            label = { Text("ለነጋዴ በብር") },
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
                        val newMerchQty = merchQtyText.toLongOrNull() ?: 0L
                        val newMerchBirr = merchBirrText.toDoubleOrNull() ?: 0.0

                        val hasDailyChanges = current != null || effIssued > 0L || soldVal > 0L || birrVal > 0.0 || bankVal > 0.0
                        if (hasDailyChanges) {
                            val payload = BreadDailyReport(
                                id = current?.id.orEmpty(),
                                reportDate = date.trim(),
                                weekNumber = (weekText.toLongOrNull() ?: dialogPresetWeek).coerceIn(1L, 20L),
                                monthLabel = current?.monthLabel?.ifBlank { "የካቲት" } ?: "የካቲት",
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

                        // Sync edits to merchant sales back to bread_merchant_logs if changed
                        val merchChanged = newMerchQty != existingMerchantQty || newMerchBirr != existingMerchantBirr
                        if (merchChanged && (newMerchQty > 0L || newMerchBirr > 0.0)) {
                            val existingLogs = currentRow?.merchantLogsForDate.orEmpty()
                            if (existingLogs.size == 1) {
                                val onlyLog = existingLogs.first()
                                onUpdateMerchantLog(
                                    onlyLog.id,
                                    onlyLog.copy(
                                        reportDate = date.trim(),
                                        breadCount = newMerchQty,
                                        breadBirr = newMerchBirr
                                    )
                                )
                            } else if (existingLogs.isEmpty()) {
                                onAddMerchantLog(
                                    BreadMerchantLog(
                                        dailyReportId = current?.id?.ifBlank { "standalone" } ?: "standalone",
                                        reportDate = date.trim(),
                                        merchantName = "የዕለቱ ነጋዴዎች ጠቅላላ",
                                        grade = "ጠቅላላ",
                                        breadCount = newMerchQty,
                                        breadBirr = newMerchBirr
                                    )
                                )
                            } else {
                                val deltaQty = (newMerchQty - existingMerchantQty)
                                val deltaBirr = (newMerchBirr - existingMerchantBirr)
                                val firstLog = existingLogs.first()
                                onUpdateMerchantLog(
                                    firstLog.id,
                                    firstLog.copy(
                                        breadCount = (firstLog.breadCount + deltaQty).coerceAtLeast(0L),
                                        breadBirr = (firstLog.breadBirr + deltaBirr).coerceAtLeast(0.0)
                                    )
                                )
                            }
                        }

                        showWeeklyEntryDialog = false
                        editingRow = null
                    },
                    enabled = date.isNotBlank() && (
                        currentRow != null ||
                            (issuedText.toLongOrNull() ?: 0L) > 0L ||
                            (soldText.toLongOrNull() ?: 0L) > 0L ||
                            (birrText.toDoubleOrNull() ?: 0.0) > 0.0 ||
                            (merchQtyText.toLongOrNull() ?: 0L) > 0L ||
                            (merchBirrText.toDoubleOrNull() ?: 0.0) > 0.0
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
