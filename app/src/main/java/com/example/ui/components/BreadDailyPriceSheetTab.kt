package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import kotlinx.coroutines.launch
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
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
import com.example.ui.theme.HeritageGold
import com.example.utils.MediaAndExportUtils
import kotlin.math.abs

private data class MerchantTierAggregate(
    val count: Long = 0L,
    val birr: Double = 0.0,
    val unpaid: Double = 0.0,
    val yesterdayCollected: Double = 0.0
)

/**
 * Unified Official Form: የወልቂጤ ዩኒቨርሲቲ የዕለታዊ ዳቦ ሪፖርትና የነጋዴዎች መከታተያ ሰነድ
 * Strictly follows `ዕለታዊ የዳቦ ሪፖርት Updated.pdf` & `wku ነጋዴዎች updated.xlsx`:
 * - Section 1: ዕለታዊ የኦዲትና ምዘና ማጠቃለያ (ቀን፣ ሳምንት፣ ወር፣ የወጣ ዳቦ፣ ለነዳያን የተሰጠ፣ የተሸጠ)
 * - Section 2: በዋጋ ደረጃ የተከፋፈለ የዳቦ ሽያጭና የዱቤ መዝገብ (ባለ 9–15 ብር) — synced automatically from Merchant Logs by matching (reportDate, breadPriceBirr)
 * - Section 3: የኦዲተር ማረጋገጫ (በዕለቱ የነበሩ የኦዲተር ስም ብቻ)
 * - Merged Merchant Dube Sheet + Saved Daily Slips Archive
 */
private val DAILY_BREAD_ETHIOPIAN_MONTHS = listOf(
    "መስከረም", "ጥቅምት", "ኅዳር", "ታኅሣሥ", "ጥር", "የካቲት",
    "መጋቢት", "ሚያዝያ", "ግንቦት", "ሰኔ", "ሐምሌ", "ነሐሴ", "ጳጉሜ"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BreadDailyPriceSheetTab(
    settings: SystemSettings,
    currentUserName: String = "",
    canFillAndEdit: Boolean,
    canConfirmHandover: Boolean,
    isOwner: Boolean,
    dailyReports: List<BreadDailyReport>,
    merchantLogs: List<BreadMerchantLog> = emptyList(),
    merchantSheets: List<BreadMerchantSheet> = emptyList(),
    onAddDailyReport: (BreadDailyReport) -> Unit,
    onUpdateDailyReport: (reportId: String, report: BreadDailyReport) -> Unit,
    onDeleteDailyReport: (reportId: String) -> Unit,
    onConfirmHandover: (reportId: String, receiver: String) -> Unit,
    onAddMerchantLog: (BreadMerchantLog) -> Unit = {},
    onUpdateMerchantLog: (logId: String, log: BreadMerchantLog) -> Unit = { _, _ -> },
    onDeleteMerchantLog: (logId: String) -> Unit = {},
    onSettleMerchantDube: (logId: String, collected: Double) -> Unit = { _, _ -> },
    onSaveMerchantSheet: (BreadMerchantSheet, (String) -> Unit) -> Unit = { _, _ -> },
    onDeleteMerchantSheet: (sheetId: String) -> Unit = {}
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val merchantState = rememberBreadMerchantDubeState(
        merchantLogs = merchantLogs,
        merchantSheets = merchantSheets,
        listState = listState
    )

    // Interactive Form 1 inputs
    var editingReportId by remember { mutableStateOf<String?>(null) }
    var reportDate by remember { mutableStateOf(com.example.utils.EthiopianCalendarUtils.todayFormatted()) }
    var weekNumber by remember { mutableStateOf("") }
    var monthLabel by remember { mutableStateOf(com.example.utils.EthiopianCalendarUtils.currentMonthAmharic()) }
    var monthDropdownExpanded by remember { mutableStateOf(false) }
    var totalIssuedText by remember { mutableStateOf("") }
    var givenToNeedyText by remember { mutableStateOf("") }
    var auditorName by remember { mutableStateOf("") }
    var depositSlipBase64 by remember { mutableStateOf("") }
    var manualBankDepositedText by remember { mutableStateOf("") }

    // 5 price-tier row states (default 9, 10, 11, 12, 15 ETB — price column editable ONLY by Owner)
    val priceInputs = remember {
        mutableStateListOf<String>().apply {
            addAll(OFFICIAL_BREAD_PRICE_TIERS.map { it.toString() })
        }
    }
    val countInputs = remember { mutableStateMapOf<Int, String>() }
    val valuedOverrides = remember { mutableStateMapOf<Int, String>() }
    val unpaidInputs = remember { mutableStateMapOf<Int, String>() }
    val yestInputs = remember { mutableStateMapOf<Int, String>() }

    // Delta-tracking maps for live sync from Merchant Logs matched by (reportDate, breadPriceBirr)
    val syncedMerchantCount = remember { mutableStateMapOf<Int, Long>() }
    val syncedMerchantUnpaid = remember { mutableStateMapOf<Int, Double>() }
    val syncedMerchantYest = remember { mutableStateMapOf<Int, Double>() }
    var lastSyncedDateKey by remember { mutableStateOf<String?>(null) }

    // Direct editable overrides for the "ድምር" (Totals) row
    var totalQtyOverride by remember { mutableStateOf<String?>(null) }
    var totalValuedOverride by remember { mutableStateOf<String?>(null) }
    var totalUnpaidOverride by remember { mutableStateOf<String?>(null) }
    var totalYestOverride by remember { mutableStateOf<String?>(null) }

    var handoverTarget by remember { mutableStateOf<BreadDailyReport?>(null) }
    var deleteTarget by remember { mutableStateOf<BreadDailyReport?>(null) }

    fun aggregateMerchantsForDate(targetDate: String): Map<Int, MerchantTierAggregate> {
        val cleanDate = targetDate.trim()
        if (cleanDate.isBlank()) return emptyMap()
        val selectedWeek = weekNumber.toLongOrNull()
        val result = mutableMapOf<Int, MerchantTierAggregate>()
        merchantLogs
            .filter { log ->
                if (log.reportDate.trim() != cleanDate) return@filter false
                val logExplicitWeek = log.dailyReportId
                    .takeIf { it.startsWith("week_") }
                    ?.removePrefix("week_")
                    ?.toLongOrNull()
                selectedWeek == null || logExplicitWeek == null || logExplicitWeek == selectedWeek
            }
            .forEach { log ->
                val unitPrice = parseMerchantBreadPriceBirr(log)
                if (unitPrice <= 0.0) return@forEach
                val matchedIdx = priceInputs.indices.firstOrNull { idx ->
                    val tierPrice = priceInputs[idx].toDoubleOrNull() ?: -1.0
                    abs(tierPrice - unitPrice) < 0.05
                } ?: return@forEach

                val prev = result[matchedIdx] ?: MerchantTierAggregate()
                val effUnpaid = if (log.settled) 0.0 else log.unpaidCreditToday.coerceAtLeast(0.0)
                result[matchedIdx] = MerchantTierAggregate(
                    count = prev.count + log.breadCount.coerceAtLeast(0L),
                    birr = prev.birr + log.breadBirr.coerceAtLeast(0.0),
                    unpaid = prev.unpaid + effUnpaid,
                    yesterdayCollected = prev.yesterdayCollected + log.yesterdayCreditCollected.coerceAtLeast(0.0)
                )
            }
        return result
    }

    fun applyMerchantDeltaSync(forceResetOldDate: Boolean = false) {
        val currentDate = reportDate.trim()
        val dateChanged = lastSyncedDateKey != null && lastSyncedDateKey != currentDate
        if (forceResetOldDate || dateChanged) {
            priceInputs.indices.forEach { idx ->
                val oldCnt = syncedMerchantCount[idx] ?: 0L
                val oldUnp = syncedMerchantUnpaid[idx] ?: 0.0
                val oldYest = syncedMerchantYest[idx] ?: 0.0
                if (oldCnt > 0L) {
                    val cur = countInputs[idx]?.toLongOrNull() ?: 0L
                    val next = (cur - oldCnt).coerceAtLeast(0L)
                    if (next > 0L) countInputs[idx] = next.toString() else countInputs.remove(idx)
                }
                if (oldUnp > 0.0) {
                    val cur = unpaidInputs[idx]?.toDoubleOrNull() ?: 0.0
                    val next = (cur - oldUnp).coerceAtLeast(0.0)
                    if (next > 0.0) unpaidInputs[idx] = formatPriceNumber(next) else unpaidInputs.remove(idx)
                }
                if (oldYest > 0.0) {
                    val cur = yestInputs[idx]?.toDoubleOrNull() ?: 0.0
                    val next = (cur - oldYest).coerceAtLeast(0.0)
                    if (next > 0.0) yestInputs[idx] = formatPriceNumber(next) else yestInputs.remove(idx)
                }
            }
            syncedMerchantCount.clear()
            syncedMerchantUnpaid.clear()
            syncedMerchantYest.clear()
        }

        val aggByTier = aggregateMerchantsForDate(currentDate)
        var anyRowChanged = false
        priceInputs.indices.forEach { idx ->
            val agg = aggByTier[idx] ?: MerchantTierAggregate()
            val prevCnt = syncedMerchantCount[idx] ?: 0L
            val prevUnp = syncedMerchantUnpaid[idx] ?: 0.0
            val prevYest = syncedMerchantYest[idx] ?: 0.0

            val deltaCnt = agg.count - prevCnt
            val deltaUnp = agg.unpaid - prevUnp
            val deltaYest = agg.yesterdayCollected - prevYest

            if (deltaCnt != 0L) {
                val cur = countInputs[idx]?.toLongOrNull() ?: 0L
                val next = (cur + deltaCnt).coerceAtLeast(0L)
                if (next > 0L) countInputs[idx] = next.toString() else countInputs.remove(idx)
                valuedOverrides.remove(idx)
                anyRowChanged = true
            }
            if (abs(deltaUnp) > 0.001) {
                val cur = unpaidInputs[idx]?.toDoubleOrNull() ?: 0.0
                val next = (cur + deltaUnp).coerceAtLeast(0.0)
                if (next > 0.0) unpaidInputs[idx] = formatPriceNumber(next) else unpaidInputs.remove(idx)
                anyRowChanged = true
            }
            if (abs(deltaYest) > 0.001) {
                val cur = yestInputs[idx]?.toDoubleOrNull() ?: 0.0
                val next = (cur + deltaYest).coerceAtLeast(0.0)
                if (next > 0.0) yestInputs[idx] = formatPriceNumber(next) else yestInputs.remove(idx)
                anyRowChanged = true
            }

            if (agg.count > 0L) syncedMerchantCount[idx] = agg.count else syncedMerchantCount.remove(idx)
            if (agg.unpaid > 0.0) syncedMerchantUnpaid[idx] = agg.unpaid else syncedMerchantUnpaid.remove(idx)
            if (agg.yesterdayCollected > 0.0) syncedMerchantYest[idx] = agg.yesterdayCollected else syncedMerchantYest.remove(idx)
        }
        if (anyRowChanged) {
            totalQtyOverride = null
            totalValuedOverride = null
            totalUnpaidOverride = null
            totalYestOverride = null
        }
        lastSyncedDateKey = currentDate
    }

    LaunchedEffect(reportDate, weekNumber, merchantLogs, priceInputs.toList()) {
        applyMerchantDeltaSync()
    }
    LaunchedEffect(weekNumber) {
        if (weekNumber.isNotBlank() && merchantState.activeSheetId.isBlank()) {
            merchantState.weekNumber = weekNumber
        }
    }

    fun resetFormInputs() {
        editingReportId = null
        totalIssuedText = ""
        givenToNeedyText = ""
        auditorName = ""
        manualBankDepositedText = ""
        priceInputs.clear()
        priceInputs.addAll(OFFICIAL_BREAD_PRICE_TIERS.map { it.toString() })
        countInputs.clear()
        valuedOverrides.clear()
        unpaidInputs.clear()
        yestInputs.clear()
        syncedMerchantCount.clear()
        syncedMerchantUnpaid.clear()
        syncedMerchantYest.clear()
        lastSyncedDateKey = null
        totalQtyOverride = null
        totalValuedOverride = null
        totalUnpaidOverride = null
        totalYestOverride = null
        depositSlipBase64 = ""
        applyMerchantDeltaSync()
    }

    fun loadReportIntoEditor(report: BreadDailyReport) {
        val parsed = BreadTierCodec.decode(
            encoded = report.tierBreakdown,
            fallbackSoldCount = report.soldCount,
            fallbackRevenue = report.totalRevenueBirr,
            fallbackBank = report.bankDepositedBirr
        )
        editingReportId = report.id
        reportDate = report.reportDate
        weekNumber = report.weekNumber.toString()
        monthLabel = report.monthLabel
        totalIssuedText = if (report.totalIssued > 0L) report.totalIssued.toString() else ""
        givenToNeedyText = if (report.givenToNeedy > 0L) report.givenToNeedy.toString() else ""
        auditorName = report.auditorOnDuty
        depositSlipBase64 = report.depositSlipBase64
        val loadedBank = if (report.bankDepositedBirr > 0.0) report.bankDepositedBirr else parsed.totalBankDeposited
        manualBankDepositedText = if (loadedBank > 0.0) formatPriceNumber(loadedBank) else ""
        priceInputs.clear()
        countInputs.clear()
        valuedOverrides.clear()
        unpaidInputs.clear()
        yestInputs.clear()
        syncedMerchantCount.clear()
        syncedMerchantUnpaid.clear()
        syncedMerchantYest.clear()
        totalQtyOverride = null
        totalValuedOverride = null
        totalUnpaidOverride = null
        totalYestOverride = null
        parsed.rows.forEachIndexed { idx, row ->
            priceInputs.add(formatPriceNumber(row.priceBirr))
            if (row.count > 0L) countInputs[idx] = row.count.toString()
            if (row.unpaidCreditToday > 0.0) unpaidInputs[idx] = formatPriceNumber(row.unpaidCreditToday)
            if (row.yesterdayCreditCollected > 0.0) yestInputs[idx] = formatPriceNumber(row.yesterdayCreditCollected)
        }
        while (priceInputs.size < OFFICIAL_BREAD_PRICE_TIERS.size) {
            priceInputs.add(OFFICIAL_BREAD_PRICE_TIERS[priceInputs.size].toString())
        }
        // Baseline synced values from what is already captured in the saved report so we don't double-count
        val existingAgg = aggregateMerchantsForDate(report.reportDate)
        parsed.rows.forEachIndexed { idx, row ->
            val agg = existingAgg[idx]
            if (agg != null) {
                val baseCnt = minOf(row.count, agg.count)
                val baseUnp = minOf(row.unpaidCreditToday, agg.unpaid)
                val baseYest = minOf(row.yesterdayCreditCollected, agg.yesterdayCollected)
                if (baseCnt > 0L) syncedMerchantCount[idx] = baseCnt
                if (baseUnp > 0.0) syncedMerchantUnpaid[idx] = baseUnp
                if (baseYest > 0.0) syncedMerchantYest[idx] = baseYest
            }
        }
        lastSyncedDateKey = report.reportDate.trim()
        Toast.makeText(
            context,
            "የ${report.reportDate} ዕለታዊ ቅጽ ለማስተካከል ከላይ ተከፍቷል",
            Toast.LENGTH_SHORT
        ).show()
        scope.launch { listState.animateScrollToItem(0) }
    }

    val tierRows = priceInputs.indices.map { index ->
        BreadTierRowData(
            priceBirr = priceInputs[index].toDoubleOrNull() ?: 0.0,
            count = countInputs[index]?.toLongOrNull() ?: 0L,
            bankDeposited = 0.0,
            unpaidCreditToday = unpaidInputs[index]?.toDoubleOrNull() ?: 0.0,
            yesterdayCreditCollected = yestInputs[index]?.toDoubleOrNull() ?: 0.0
        )
    }

    val effectiveRowValuedBirr = tierRows.mapIndexed { index, row ->
        valuedOverrides[index]?.toDoubleOrNull() ?: row.valuedBirr
    }

    val autoTotalSoldCount = tierRows.sumOf { it.count }
    val tierTotalSoldCount = totalQtyOverride?.toLongOrNull() ?: autoTotalSoldCount
    val totalIssuedVal = totalIssuedText.toLongOrNull() ?: 0L
    val givenToNeedyVal = givenToNeedyText.toLongOrNull() ?: 0L
    val computedSoldCount = if (tierTotalSoldCount > 0L) {
        tierTotalSoldCount
    } else {
        (totalIssuedVal - givenToNeedyVal).coerceAtLeast(0L)
    }
    val effectiveIssued = if (totalIssuedVal > 0L) totalIssuedVal else (computedSoldCount + givenToNeedyVal)

    val autoSumValuedBirr = effectiveRowValuedBirr.sum()
    val autoSumUnpaidToday = tierRows.sumOf { it.unpaidCreditToday }
    val autoSumYesterdayCollected = tierRows.sumOf { it.yesterdayCreditCollected }

    val sumValuedBirr = totalValuedOverride?.toDoubleOrNull() ?: autoSumValuedBirr
    val sumBankDeposited = manualBankDepositedText.toDoubleOrNull() ?: 0.0
    val sumUnpaidToday = totalUnpaidOverride?.toDoubleOrNull() ?: autoSumUnpaidToday
    val sumYesterdayCollected = totalYestOverride?.toDoubleOrNull() ?: autoSumYesterdayCollected

    val dayMerchants = merchantLogs.filter { it.reportDate.trim() == reportDate.trim() }

    val canSave = reportDate.isNotBlank() && (
        editingReportId != null ||
            effectiveIssued > 0L ||
            tierTotalSoldCount > 0L ||
            sumValuedBirr > 0.0 ||
            sumBankDeposited > 0.0
        )

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // INTERACTIVE OFFICIAL DAILY FORM (Auditors, Admins & Owner can fill & edit; Price tiers 9-15 & deleting recorded files are Owner-only)
        if (canFillAndEdit) {
            if (!isOwner) {
                item {
                    PortalCard(accentColor = ComplianceEmerald) {
                        Text(
                            text = if (canConfirmHandover) {
                                "የአስተዳዳሪ ፈቃድ፡ ቅጾችን መሙላት፣ ማስተካከል እና ርክክብ ማረጋገጥ ይችላሉ፤ የዳቦ ዋጋ (9–15 ብር) መቀየር እና መሰረዝ ለኃላፊ ብቻ ነው።"
                            } else {
                                "የኦዲተር ፈቃድ፡ ባዶ ቦታዎችን እና ሰንጠረዡን መሙላትና ማስተካከል ይችላሉ፤ የዳቦ ዋጋ (9–15 ብር) መቀየር እና የተመዘገበ ፋይል መሰረዝ ለኃላፊ ብቻ ነው።"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            item {
                OfficialBreadPaperCard(
                    fiscalYear = settings.fiscalYear,
                    documentTitle = if (editingReportId != null) {
                        "የተመዘገበ ዕለታዊ ቅጽ በማስተካከል ላይ"
                    } else {
                        OFFICIAL_BREAD_DAILY_UNIFIED_TITLE
                    }
                ) {
                    if (editingReportId != null) {
                        Surface(
                            color = HeritageGold.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "በማስተካከል ላይ: $reportDate (${weekNumber.ifBlank { "1" }}ኛ ሳምንት)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { resetFormInputs() }) {
                                    Text("አዲስ ቅጽ")
                                }
                            }
                        }
                    }

                    Text(
                        text = "1. ዕለታዊ የኦዲትና ምዘና ማጠቃለያ",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = reportDate,
                            onValueChange = { reportDate = it },
                            label = { Text("ቀን", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1.2f)
                                .testTag("form3_date_input")
                        )
                        OutlinedTextField(
                            value = weekNumber,
                            onValueChange = { weekNumber = it.filter(Char::isDigit).take(2) },
                            label = { Text("ሳምንት", fontSize = 11.sp) },
                            placeholder = { Text("ለምሳሌ 1", fontSize = 11.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(0.8f)
                                .testTag("form3_week_input")
                        )
                        ExposedDropdownMenuBox(
                            expanded = monthDropdownExpanded,
                            onExpandedChange = { monthDropdownExpanded = !monthDropdownExpanded },
                            modifier = Modifier.weight(1.1f)
                        ) {
                            OutlinedTextField(
                                value = monthLabel,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("ወር", fontSize = 11.sp) },
                                singleLine = true,
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = monthDropdownExpanded) },
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                                    .testTag("form3_month_dropdown")
                            )
                            ExposedDropdownMenu(
                                expanded = monthDropdownExpanded,
                                onDismissRequest = { monthDropdownExpanded = false }
                            ) {
                                DAILY_BREAD_ETHIOPIAN_MONTHS.forEach { ethMonth ->
                                    DropdownMenuItem(
                                        text = { Text(ethMonth) },
                                        onClick = {
                                            monthLabel = ethMonth
                                            monthDropdownExpanded = false
                                        },
                                        modifier = Modifier.testTag("form3_month_option_$ethMonth")
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = totalIssuedText,
                            onValueChange = { totalIssuedText = it.filter(Char::isDigit) },
                            label = { Text("ጠቅላላ በዕለቱ የወጣ የዳቦ ብዛት", fontSize = 10.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("form3_issued_input")
                        )
                        OutlinedTextField(
                            value = givenToNeedyText,
                            onValueChange = { givenToNeedyText = it.filter(Char::isDigit) },
                            label = { Text("ለነዳያን የተሰጠ ዳቦ", fontSize = 10.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("form3_needy_input")
                        )
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "የወጣ: $effectiveIssued",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "ለነዳያን: $givenToNeedyVal",
                                style = MaterialTheme.typography.labelMedium
                            )
                            Text(
                                text = "የተሸጠ ዳቦ: $computedSoldCount",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = ComplianceEmerald
                            )
                        }
                    }

                    // Live Merchant -> Daily Report Sync Indicator
                    Surface(
                        color = AuditSapphire.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (dayMerchants.isNotEmpty()) {
                                    "ከነጋዴዎች ፋይል (${reportDate.trim()})፡ ${dayMerchants.size} መዝገብ (${dayMerchants.sumOf { it.breadCount }} ዳቦ) በዋጋ ደረጃ ገብቷል"
                                } else {
                                    "ለቀን ${reportDate.trim()} በነጋዴዎች ፋይል የተመዘገበ መረጃ የለም"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = AuditSapphire,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { applyMerchantDeltaSync(forceResetOldDate = true) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.testTag("form3_sync_merchants_btn")
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("አድስ", fontSize = 11.sp)
                            }
                        }
                    }

                    Text(
                        text = "2. በዋጋ ደረጃ የተከፋፈለ የዳቦ ሽያጭና የዱቤ መዝገብ",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    // 5-COLUMN OFFICIAL PRICE TIER TABLE (Bank deposited moved to a manual row below ድምር)
                    val colWPrice = 110.dp
                    val colWQty = 82.dp
                    val colWValued = 100.dp
                    val colWUnpaid = 108.dp
                    val colWYest = 108.dp
                    val totalTableWidth = colWPrice + colWQty + colWValued + colWUnpaid + colWYest
                    val rowHeight = 48.dp

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .border(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Row {
                            PaperTableHeaderCell("የዳቦ ዋጋ በብር", colWPrice, height = 52.dp)
                            PaperTableHeaderCell("የዳቦ ብዛት", colWQty, height = 52.dp)
                            PaperTableHeaderCell("ዳቦ በብር ሲተመን", colWValued, height = 52.dp)
                            PaperTableHeaderCell("የዛሬ ያልተከፈለ ዱቤ ብር", colWUnpaid, height = 52.dp)
                            PaperTableHeaderCell("የትላንት ዱቤ ገቢ ብር", colWYest, height = 52.dp)
                        }

                        tierRows.forEachIndexed { index, row ->
                            val rowValuedText = valuedOverrides[index]
                                ?: if (row.valuedBirr > 0.0) formatPriceNumber(row.valuedBirr) else ""
                            Row {
                                if (isOwner) {
                                    EditablePriceCell(
                                        value = priceInputs[index],
                                        onValueChange = {
                                            priceInputs[index] = filterDecimalInput(it)
                                            valuedOverrides.remove(index)
                                            totalValuedOverride = null
                                        },
                                        width = colWPrice,
                                        height = rowHeight,
                                        tag = "form3_price_$index"
                                    )
                                } else {
                                    PaperTableDataCell(
                                        text = formatPriceTierLabel(row.priceBirr),
                                        width = colWPrice,
                                        height = rowHeight,
                                        bold = true,
                                        textAlign = TextAlign.Start,
                                        backgroundColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                    )
                                }
                                EditableTableNumericCell(
                                    value = countInputs[index] ?: "",
                                    onValueChange = {
                                        countInputs[index] = it
                                        valuedOverrides.remove(index)
                                        totalQtyOverride = null
                                        totalValuedOverride = null
                                    },
                                    width = colWQty,
                                    height = rowHeight,
                                    decimal = false,
                                    tag = "form3_qty_$index"
                                )
                                EditableTableNumericCell(
                                    value = rowValuedText,
                                    onValueChange = { newVal ->
                                        if (newVal.isEmpty()) {
                                            valuedOverrides.remove(index)
                                        } else {
                                            valuedOverrides[index] = newVal
                                        }
                                        totalValuedOverride = null
                                    },
                                    width = colWValued,
                                    height = rowHeight,
                                    decimal = true,
                                    bold = effectiveRowValuedBirr[index] > 0.0,
                                    textColor = if (effectiveRowValuedBirr[index] > 0.0) ComplianceEmerald else MaterialTheme.colorScheme.onSurface,
                                    tag = "form3_valued_$index"
                                )
                                EditableTableNumericCell(
                                    value = unpaidInputs[index] ?: "",
                                    onValueChange = {
                                        unpaidInputs[index] = it
                                        totalUnpaidOverride = null
                                    },
                                    width = colWUnpaid,
                                    height = rowHeight,
                                    decimal = true,
                                    tag = "form3_unpaid_$index"
                                )
                                EditableTableNumericCell(
                                    value = yestInputs[index] ?: "",
                                    onValueChange = {
                                        yestInputs[index] = it
                                        totalYestOverride = null
                                    },
                                    width = colWYest,
                                    height = rowHeight,
                                    decimal = true,
                                    tag = "form3_yest_$index"
                                )
                            }
                        }

                        // Exact Totals Row: ድምር
                        val totalBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                        val totalQtyText = totalQtyOverride ?: if (autoTotalSoldCount > 0L) autoTotalSoldCount.toString() else ""
                        val totalValuedText = totalValuedOverride ?: if (autoSumValuedBirr > 0.0) formatPriceNumber(autoSumValuedBirr) else ""
                        val totalUnpaidText = totalUnpaidOverride ?: if (autoSumUnpaidToday > 0.0) formatPriceNumber(autoSumUnpaidToday) else ""
                        val totalYestText = totalYestOverride ?: if (autoSumYesterdayCollected > 0.0) formatPriceNumber(autoSumYesterdayCollected) else ""
                        Row {
                            PaperTableDataCell("ድምር", colWPrice, height = 48.dp, bold = true, textAlign = TextAlign.Start, backgroundColor = totalBg)
                            EditableTableNumericCell(
                                value = totalQtyText,
                                onValueChange = { totalQtyOverride = it.ifEmpty { null } },
                                width = colWQty,
                                height = 48.dp,
                                decimal = false,
                                bold = true,
                                backgroundColor = totalBg,
                                tag = "form3_total_qty"
                            )
                            EditableTableNumericCell(
                                value = totalValuedText,
                                onValueChange = { totalValuedOverride = it.ifEmpty { null } },
                                width = colWValued,
                                height = 48.dp,
                                decimal = true,
                                bold = true,
                                backgroundColor = totalBg,
                                textColor = ComplianceEmerald,
                                tag = "form3_total_valued"
                            )
                            EditableTableNumericCell(
                                value = totalUnpaidText,
                                onValueChange = { totalUnpaidOverride = it.ifEmpty { null } },
                                width = colWUnpaid,
                                height = 48.dp,
                                decimal = true,
                                bold = true,
                                backgroundColor = totalBg,
                                textColor = if (sumUnpaidToday > 0.0) AlertCrimson else MaterialTheme.colorScheme.onSurface,
                                tag = "form3_total_unpaid"
                            )
                            EditableTableNumericCell(
                                value = totalYestText,
                                onValueChange = { totalYestOverride = it.ifEmpty { null } },
                                width = colWYest,
                                height = 48.dp,
                                decimal = true,
                                bold = true,
                                backgroundColor = totalBg,
                                tag = "form3_total_yest"
                            )
                        }

                        // Dedicated manually filled row below ድምር: ወደ ባንክ የገባ ብር
                        val bankRowBg = ComplianceEmerald.copy(alpha = 0.08f)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .width(totalTableWidth)
                                .background(bankRowBg)
                        ) {
                            PaperTableDataCell(
                                text = "ወደ ባንክ የገባ ብር",
                                width = colWPrice + colWQty,
                                height = 50.dp,
                                bold = true,
                                textAlign = TextAlign.Start,
                                backgroundColor = bankRowBg,
                                textColor = MaterialTheme.colorScheme.onSurface
                            )
                            EditableTableNumericCell(
                                value = manualBankDepositedText,
                                onValueChange = { manualBankDepositedText = it },
                                width = colWValued + colWUnpaid + colWYest,
                                height = 50.dp,
                                decimal = true,
                                bold = true,
                                placeholder = "በእጅ ያስገቡ (ብር)",
                                backgroundColor = MaterialTheme.colorScheme.surface,
                                textColor = ComplianceEmerald,
                                textAlign = TextAlign.Center,
                                tag = "form3_manual_bank_deposited"
                            )
                        }
                    }

                    Text(
                        text = "3. የኦዲተር ማረጋገጫ",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    OutlinedTextField(
                        value = auditorName,
                        onValueChange = { auditorName = it },
                        label = { Text("በዕለቱ የነበሩ የኦዲተር ስም", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("form3_auditor_input")
                    )

                    // Optional Bank Deposit Slip Photo
                    PhotoAttachmentPicker(
                        label = "የባንክ ገቢ ደረሰኝ ፎቶ",
                        base64Image = depositSlipBase64,
                        onImagePicked = { depositSlipBase64 = it }
                    )

                    // Exact Mandatory Handover Reminder Notice
                    Surface(
                        color = HeritageGold.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = OFFICIAL_BREAD_HANDOVER_NOTICE,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(10.dp)
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (editingReportId != null) {
                            OutlinedButton(
                                onClick = { resetFormInputs() },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("form3_cancel_edit")
                            ) {
                                Text("ይቅር")
                            }
                        }
                        Button(
                            onClick = {
                                val encodedTiers = BreadTierCodec.encode(tierRows)
                                val notesSummary = buildString {
                                    if (sumUnpaidToday > 0.0) append("የዛሬ ያልተከፈለ ዱቤ: ${MediaAndExportUtils.formatBirr(sumUnpaidToday)} | ")
                                    if (sumYesterdayCollected > 0.0) append("የትላንት ዱቤ ገቢ: ${MediaAndExportUtils.formatBirr(sumYesterdayCollected)}")
                                }.trimEnd(' ', '|')
                                val payload = BreadDailyReport(
                                    id = editingReportId.orEmpty(),
                                    reportDate = reportDate.trim(),
                                    weekNumber = (weekNumber.toLongOrNull() ?: 1L).coerceIn(1L, 20L),
                                    monthLabel = monthLabel.trim().ifBlank { "የካቲት" },
                                    totalIssued = effectiveIssued,
                                    givenToNeedy = givenToNeedyVal,
                                    soldCount = computedSoldCount,
                                    tierBreakdown = encodedTiers,
                                    totalRevenueBirr = sumValuedBirr,
                                    bankDepositedBirr = sumBankDeposited,
                                    depositSlipBase64 = depositSlipBase64,
                                    auditorOnDuty = auditorName.trim().ifBlank { "[ኦዲተር ስም]" },
                                    notes = notesSummary
                                )
                                val targetId = editingReportId
                                if (targetId != null) {
                                    onUpdateDailyReport(targetId, payload)
                                } else {
                                    onAddDailyReport(payload)
                                }
                                resetFormInputs()
                            },
                            enabled = canSave,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("form3_save_daily_slip")
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (editingReportId != null) "ለውጥ አስቀምጥ" else "ዕለታዊ ቅጽ መዝግብ")
                        }
                    }

                    val buildUnifiedDaySections = {
                        val tierLines = listOf("የዳቦ ዋጋ | ብዛት | ሲተመን | የዛሬ ዱቤ | የትላንት ዱቤ") +
                            tierRows.mapIndexed { idx, r ->
                                "${formatPriceTierLabel(r.priceBirr)} | ${r.count} | ${MediaAndExportUtils.formatBirr(effectiveRowValuedBirr[idx])} | ${MediaAndExportUtils.formatBirr(r.unpaidCreditToday)} | ${MediaAndExportUtils.formatBirr(r.yesterdayCreditCollected)}"
                            } + listOf(
                                "ድምር | $computedSoldCount | ${MediaAndExportUtils.formatBirr(sumValuedBirr)} | ${MediaAndExportUtils.formatBirr(sumUnpaidToday)} | ${MediaAndExportUtils.formatBirr(sumYesterdayCollected)}",
                                "ወደ ባንክ የገባ ብር | — | ${MediaAndExportUtils.formatBirr(sumBankDeposited)} | — | —"
                            )
                        val merchantLines = if (dayMerchants.isEmpty()) {
                            listOf("ለቀን ${reportDate.trim()} የተመዘገበ የነጋዴ ዱቤ የለም")
                        } else {
                            listOf("ተ.ቁ | የነጋዴ ስም | የዳቦ ዋጋ በብር | ብዛት | ብር | የዛሬ ዱቤ | የትላንት ገቢ | ክፍያ") +
                                dayMerchants.mapIndexed { i, m ->
                                    "${i + 1} | ${m.merchantName} | ባለ ${formatPriceNumber(parseMerchantBreadPriceBirr(m))} ብር | ${m.breadCount} | ${MediaAndExportUtils.formatBirr(m.breadBirr)} | ${MediaAndExportUtils.formatBirr(if (m.settled) 0.0 else m.unpaidCreditToday)} | ${MediaAndExportUtils.formatBirr(m.yesterdayCreditCollected)} | ${if (m.settled || m.unpaidCreditToday <= 0.0) "ተከፍሏል" else "ቀሪ"}"
                                }
                        }
                        listOf(
                            "1. ዕለታዊ የኦዲትና ምዘና ማጠቃለያ" to listOf(
                                "ቀን፡ ${reportDate.trim()} | ሳምንት፡ ${weekNumber.ifBlank { "1" }}ኛ (${monthLabel.trim()})",
                                "ጠቅላላ በዕለቱ የወጣ የዳቦ ብዛት፡ $effectiveIssued | ለነዳያን የተሰጠ ዳቦ፡ $givenToNeedyVal | የተሸጠ ዳቦ፡ $computedSoldCount"
                            ),
                            "2. በዋጋ ደረጃ የተከፋፈለ የዳቦ ሽያጭና የዱቤ መዝገብ" to tierLines,
                            "የነጋዴዎች ዳቦና ዱቤ (${reportDate.trim()})" to merchantLines,
                            "3. የኦዲተር ማረጋገጫ" to listOf(
                                "በዕለቱ የነበሩ የኦዲተር ስም፡ ${auditorName.trim().ifBlank { "____" }}",
                                OFFICIAL_BREAD_HANDOVER_NOTICE
                            )
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = {
                                MediaAndExportUtils.exportTextSectionsAsPdf(
                                    context = context,
                                    fileName = "WKU_Unified_Daily_Bread_${reportDate.trim().replace("/", "-")}",
                                    reportTitle = "$OFFICIAL_BREAD_DAILY_UNIFIED_TITLE | ${settings.fiscalYear}",
                                    fiscalYear = settings.fiscalYear,
                                    leaderTitle = "በዕለቱ የነበሩ የኦዲተር ስም",
                                    leaderName = auditorName.trim().ifBlank { settings.leaderNamePlaceholder },
                                    sections = buildUnifiedDaySections()
                                )
                            },
                            modifier = Modifier.weight(1f).testTag("unified_daily_export_pdf_btn")
                        ) {
                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("ሙሉ ዕለታዊ ፒዲኤፍ", fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                MediaAndExportUtils.exportTextSectionsAsDocx(
                                    context = context,
                                    fileName = "WKU_Unified_Daily_Bread_${reportDate.trim().replace("/", "-")}",
                                    reportTitle = "$OFFICIAL_BREAD_DAILY_UNIFIED_TITLE | ${settings.fiscalYear}",
                                    fiscalYear = settings.fiscalYear,
                                    leaderTitle = "በዕለቱ የነበሩ የኦዲተር ስም",
                                    leaderName = auditorName.trim().ifBlank { settings.leaderNamePlaceholder },
                                    sections = buildUnifiedDaySections()
                                )
                            },
                            modifier = Modifier.weight(1f).testTag("unified_daily_export_docx_btn")
                        ) {
                            Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("ሙሉ ዕለታዊ ወርድ", fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        // MERGED SECTION: የነጋዴዎች ዳቦ እና ዱቤ
        breadMerchantDubeItems(
            state = merchantState,
            settings = settings,
            currentUserName = currentUserName,
            canFillAndEdit = canFillAndEdit,
            isOwner = isOwner,
            merchantLogs = merchantLogs,
            merchantSheets = merchantSheets,
            onSettleMerchantDube = onSettleMerchantDube,
            onSaveMerchantSheet = onSaveMerchantSheet,
            syncDateButtonLabel = "የክፍል 1 ቀን ($reportDate) እና ሳምንት (${weekNumber.ifBlank { "1" }}ኛ) ወደ ነጋዴ ዱቤ አምጣ",
            onSyncWithDailyDate = { reportDate },
            onSyncWithDailyWeek = { weekNumber }
        )

        // SAVED OFFICIAL DAILY SLIPS
        item {
            SectionHeader(
                title = "የተመዘገቡ ዕለታዊ ቅጾች (${dailyReports.size})",
                subtitle = "በዕለቱ የወጣ ዳቦ፣ ባለ 9–15 ብር ሠንጠረዥ እና የፈረቃ ርክክብ"
            )
        }

        if (dailyReports.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                    title = "የተመዘገበ ዕለታዊ ቅጽ የለም",
                    message = "ከላይ ያለውን ባለ 9፣ 10፣ 11፣ 12፣ 15 ብር ሠንጠረዥ ሞልተው ሲመዘግቡ እዚህ በይፋዊ ቅጽ መልክ ይታያል።"
                )
            }
        } else {
            items(dailyReports, key = { it.id }) { report ->
                val canEditSlip = canFillAndEdit && (!report.handoverConfirmed || canConfirmHandover || isOwner)
                val buildSlipSections: (ParsedDailySheetData) -> List<Pair<String, List<String>>> = { parsed ->
                    listOf(
                        "1. ዕለታዊ የኦዲትና ምዘና ማጠቃለያ" to listOf(
                            "ቀን፡ ${report.reportDate} | ሳምንት፡ ${report.weekNumber} (${report.monthLabel})",
                            "ጠቅላላ በዕለቱ የወጣ የዳቦ ብዛት፡ ${report.totalIssued} | ለነዳያን የተሰጠ ዳቦ፡ ${report.givenToNeedy} | የተሸጠ ዳቦ፡ ${report.soldCount}"
                        ),
                        "2. በዋጋ ደረጃ የተከፋፈለ የዳቦ ሽያጭና የዱቤ መዝገብ" to (
                            listOf("የዳቦ ዋጋ | ብዛት | ሲተመን | የዛሬ ዱቤ | የትላንት ዱቤ") +
                                parsed.rows.map { r ->
                                    "${formatPriceTierLabel(r.priceBirr)} | ${r.count} | ${MediaAndExportUtils.formatBirr(r.valuedBirr)} | ${MediaAndExportUtils.formatBirr(r.unpaidCreditToday)} | ${MediaAndExportUtils.formatBirr(r.yesterdayCreditCollected)}"
                                } + listOf(
                                    "ድምር | ${parsed.totalCount} | ${MediaAndExportUtils.formatBirr(parsed.totalValuedBirr)} | ${MediaAndExportUtils.formatBirr(parsed.totalUnpaidCredit)} | ${MediaAndExportUtils.formatBirr(parsed.totalYesterdayCredit)}",
                                    "ወደ ባንክ የገባ ብር | — | ${MediaAndExportUtils.formatBirr(if (report.bankDepositedBirr > 0.0) report.bankDepositedBirr else parsed.totalBankDeposited)} | — | —"
                                )
                            ),
                        "3. የኦዲተር ማረጋገጫ እና ርክክብ" to listOf(
                            "በዕለቱ የነበሩ የኦዲተር ስም፡ ${report.auditorOnDuty}",
                            "ተረካቢ፡ ${if (report.handoverConfirmed) report.handoverReceiver else "በመጠባበቅ ላይ"}",
                            OFFICIAL_BREAD_HANDOVER_NOTICE
                        )
                    )
                }
                SavedDailyPriceSlipCard(
                    fiscalYear = settings.fiscalYear,
                    canEdit = canEditSlip,
                    canConfirmHandover = canConfirmHandover,
                    isOwner = isOwner,
                    report = report,
                    onEditSlip = { loadReportIntoEditor(report) },
                    onDeleteSlip = { deleteTarget = report },
                    onRequestHandover = { handoverTarget = report },
                    onExportSlipPdf = { parsed ->
                        val slipAtts = if (report.depositSlipBase64.isNotBlank()) {
                            listOf(
                                com.example.utils.ExportAttachment(
                                    label = "የዕለቱ ባንክ ገቢ ደረሰኝ — ${report.reportDate}",
                                    fileName = "bread_deposit_${report.reportDate.replace("/", "-")}.jpg",
                                    mimeType = "image/jpeg",
                                    base64Image = report.depositSlipBase64,
                                    notes = "ባንክ የገባ፡ ${MediaAndExportUtils.formatBirr(report.bankDepositedBirr)}"
                                )
                            )
                        } else emptyList()
                        MediaAndExportUtils.exportTextSectionsAsPdf(
                            context = context,
                            fileName = "WKU_Daily_Bread_${report.reportDate.replace("/", "-")}",
                            reportTitle = "$OFFICIAL_BREAD_DAILY_UNIFIED_TITLE | ${settings.fiscalYear}",
                            fiscalYear = settings.fiscalYear,
                            leaderTitle = "በዕለቱ የነበሩ የኦዲተር ስም",
                            leaderName = report.auditorOnDuty,
                            sections = buildSlipSections(parsed),
                            attachments = slipAtts
                        )
                    },
                    onExportSlipDocx = { parsed ->
                        val slipAtts = if (report.depositSlipBase64.isNotBlank()) {
                            listOf(
                                com.example.utils.ExportAttachment(
                                    label = "የዕለቱ ባንክ ገቢ ደረሰኝ — ${report.reportDate}",
                                    fileName = "bread_deposit_${report.reportDate.replace("/", "-")}.jpg",
                                    mimeType = "image/jpeg",
                                    base64Image = report.depositSlipBase64,
                                    notes = "ባንክ የገባ፡ ${MediaAndExportUtils.formatBirr(report.bankDepositedBirr)}"
                                )
                            )
                        } else emptyList()
                        MediaAndExportUtils.exportTextSectionsAsDocx(
                            context = context,
                            fileName = "WKU_Daily_Bread_${report.reportDate.replace("/", "-")}",
                            reportTitle = "$OFFICIAL_BREAD_DAILY_UNIFIED_TITLE | ${settings.fiscalYear}",
                            fiscalYear = settings.fiscalYear,
                            leaderTitle = "በዕለቱ የነበሩ የኦዲተር ስም",
                            leaderName = report.auditorOnDuty,
                            sections = buildSlipSections(parsed),
                            attachments = slipAtts
                        )
                    }
                )
            }
        }
    }

    handoverTarget?.let { target ->
        var receiver by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { handoverTarget = null },
            title = { Text("የፈረቃ ርክክብ ማረጋገጫ") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(OFFICIAL_BREAD_HANDOVER_NOTICE, style = MaterialTheme.typography.bodySmall, color = HeritageGold)
                    OutlinedTextField(
                        value = receiver,
                        onValueChange = { receiver = it },
                        label = { Text("የተረካቢ አገልጋይ ስም *") }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onConfirmHandover(target.id, receiver)
                        handoverTarget = null
                    },
                    enabled = receiver.isNotBlank()
                ) { Text("ርክክብ አረጋግጥ") }
            },
            dismissButton = { TextButton(onClick = { handoverTarget = null }) { Text("ይቅር") } }
        )
    }

    if (isOwner) {
        deleteTarget?.let { target ->
            AlertDialog(
                onDismissRequest = { deleteTarget = null },
                title = { Text("ዕለታዊ ቅጽ ይሰረዝ?") },
                text = {
                    Text("የ${target.reportDate} (${target.weekNumber}ኛ ሳምንት) ዕለታዊ የዳቦ መዝገብ በቋሚነት ይሰረዛል።")
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onDeleteDailyReport(target.id)
                            if (editingReportId == target.id) resetFormInputs()
                            deleteTarget = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson),
                        modifier = Modifier.testTag("confirm_delete_bread_slip_btn")
                    ) { Text("ሰርዝ") }
                },
                dismissButton = {
                    TextButton(onClick = { deleteTarget = null }) { Text("ይቅር") }
                }
            )
        }
    }

    BreadMerchantDubeDialogs(
        state = merchantState,
        isOwner = isOwner,
        dailyReports = dailyReports,
        onAddMerchantLog = onAddMerchantLog,
        onUpdateMerchantLog = onUpdateMerchantLog,
        onDeleteMerchantLog = onDeleteMerchantLog,
        onSettleMerchantDube = onSettleMerchantDube,
        onDeleteMerchantSheet = onDeleteMerchantSheet
    )
}

@Composable
private fun SavedDailyPriceSlipCard(
    fiscalYear: String,
    canEdit: Boolean,
    canConfirmHandover: Boolean,
    isOwner: Boolean,
    report: BreadDailyReport,
    onEditSlip: () -> Unit,
    onDeleteSlip: () -> Unit,
    onRequestHandover: () -> Unit,
    onExportSlipPdf: (ParsedDailySheetData) -> Unit,
    onExportSlipDocx: (ParsedDailySheetData) -> Unit
) {
    val parsed = remember(report.tierBreakdown, report.soldCount, report.totalRevenueBirr, report.bankDepositedBirr) {
        BreadTierCodec.decode(
            encoded = report.tierBreakdown,
            fallbackSoldCount = report.soldCount,
            fallbackRevenue = report.totalRevenueBirr,
            fallbackBank = report.bankDepositedBirr
        )
    }

    OfficialBreadPaperCard(fiscalYear = fiscalYear) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "ቀን: ${report.reportDate}  (${report.weekNumber}ኛ ሳምንት · ${report.monthLabel})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            StatusPill(
                text = if (report.handoverConfirmed) "ርክክብ ተረጋግጧል" else "ርክክብ ይጠበቃል",
                containerColor = if (report.handoverConfirmed) ComplianceEmerald.copy(alpha = 0.2f) else HeritageGold.copy(alpha = 0.2f),
                contentColor = if (report.handoverConfirmed) ComplianceEmerald else HeritageGold
            )
        }

        Text(
            text = "ጠቅላላ በዕለቱ የወጣ የዳቦ ብዛት: ${report.totalIssued}   |   ለነዳያን የተሰጠ ዳቦ: ${report.givenToNeedy}   |   የተሸጠ ዳቦ: ${report.soldCount}",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium
        )

        val colWPrice = 96.dp
        val colWQty = 76.dp
        val colWValued = 94.dp
        val colWUnpaid = 100.dp
        val colWYest = 100.dp
        val effectiveBank = if (report.bankDepositedBirr > 0.0) report.bankDepositedBirr else parsed.totalBankDeposited

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .border(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Row {
                PaperTableHeaderCell("የዳቦ ዋጋ በብር", colWPrice)
                PaperTableHeaderCell("የዳቦ ብዛት", colWQty)
                PaperTableHeaderCell("ዳቦ በብር ሲተመን", colWValued)
                PaperTableHeaderCell("የዛሬ ያልተከፈለ ዱቤ ብር", colWUnpaid)
                PaperTableHeaderCell("የትላንት ዱቤ ገቢ ብር", colWYest)
            }
            parsed.rows.forEach { row ->
                Row {
                    PaperTableDataCell(formatPriceTierLabel(row.priceBirr), colWPrice, bold = true, textAlign = TextAlign.Start)
                    PaperTableDataCell(formatTableCount(row.count), colWQty)
                    PaperTableDataCell(formatTableNumber(row.valuedBirr), colWValued)
                    PaperTableDataCell(formatTableNumber(row.unpaidCreditToday), colWUnpaid)
                    PaperTableDataCell(formatTableNumber(row.yesterdayCreditCollected), colWYest)
                }
            }
            val totalBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
            Row {
                PaperTableDataCell("ድምር", colWPrice, bold = true, textAlign = TextAlign.Start, backgroundColor = totalBg)
                PaperTableDataCell(formatTableCount(if (parsed.totalCount > 0) parsed.totalCount else report.soldCount), colWQty, bold = true, backgroundColor = totalBg)
                PaperTableDataCell(formatTableNumber(if (parsed.totalValuedBirr > 0) parsed.totalValuedBirr else report.totalRevenueBirr), colWValued, bold = true, backgroundColor = totalBg, textColor = ComplianceEmerald)
                PaperTableDataCell(formatTableNumber(parsed.totalUnpaidCredit), colWUnpaid, bold = true, backgroundColor = totalBg)
                PaperTableDataCell(formatTableNumber(parsed.totalYesterdayCredit), colWYest, bold = true, backgroundColor = totalBg)
            }
            val bankBg = ComplianceEmerald.copy(alpha = 0.08f)
            Row {
                PaperTableDataCell("ወደ ባንክ የገባ ብር", colWPrice + colWQty, bold = true, textAlign = TextAlign.Start, backgroundColor = bankBg)
                PaperTableDataCell(
                    text = if (effectiveBank > 0.0) MediaAndExportUtils.formatBirr(effectiveBank) else "—",
                    width = colWValued + colWUnpaid + colWYest,
                    bold = true,
                    textAlign = TextAlign.Center,
                    backgroundColor = bankBg,
                    textColor = ComplianceEmerald
                )
            }
        }

        Text(
            text = "በዕለቱ የነበሩ የኦዲተር ስም: ${report.auditorOnDuty}",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium
        )

        Text(
            text = OFFICIAL_BREAD_HANDOVER_NOTICE,
            style = MaterialTheme.typography.labelSmall,
            color = HeritageGold
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            if (!report.handoverConfirmed) {
                if (canConfirmHandover) {
                    Button(
                        onClick = onRequestHandover,
                        modifier = Modifier.testTag("confirm_handover_${report.id}")
                    ) {
                        Text("ርክክብ አረጋግጥ")
                    }
                } else {
                    Text(
                        text = "ርክክብ በመጠባበቅ ላይ",
                        style = MaterialTheme.typography.labelMedium,
                        color = HeritageGold
                    )
                }
            } else {
                Text(
                    text = "ተረካቢ: ${report.handoverReceiver}",
                    style = MaterialTheme.typography.labelMedium,
                    color = ComplianceEmerald,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (canEdit) {
                FilledTonalButton(
                    onClick = onEditSlip,
                    modifier = Modifier.testTag("edit_bread_slip_${report.id}")
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("አስተካክል")
                }
            }
            OutlinedButton(
                onClick = { onExportSlipPdf(parsed) },
                modifier = Modifier.testTag("export_slip_pdf_${report.id}")
            ) {
                Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("ፒዲኤፍ")
            }
            OutlinedButton(
                onClick = { onExportSlipDocx(parsed) },
                modifier = Modifier.testTag("export_slip_docx_${report.id}")
            ) {
                Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("ወርድ")
            }
            if (isOwner) {
                OutlinedButton(
                    onClick = onDeleteSlip,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson),
                    modifier = Modifier.testTag("delete_bread_slip_${report.id}")
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = "ዕለታዊ ቅጽ ሰርዝ", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("ሰርዝ")
                }
            }
        }
    }
}

@Composable
private fun EditablePriceCell(
    value: String,
    onValueChange: (String) -> Unit,
    width: Dp,
    height: Dp,
    tag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .width(width)
            .height(height)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .border(0.6.dp, MaterialTheme.colorScheme.outlineVariant)
            .padding(horizontal = 6.dp)
    ) {
        Text(
            text = "ባለ",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 4.dp, vertical = 6.dp)
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(6.dp))
                .border(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                .fillMaxHeight()
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        if (value.isEmpty()) {
                            Text(
                                text = "0",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                            )
                        }
                        inner()
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(tag)
            )
        }
        Text(
            text = "ብር",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
