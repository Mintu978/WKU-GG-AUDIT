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
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold
import com.example.utils.MediaAndExportUtils

/**
 * Unified Official Form: ዕለታዊ የዳቦ ዋጋ፣ የነጋዴ ዱቤ፣ ባንክ ገቢ እና ርክክብ ቅጽ (እለታዊ የዳቦ ረፖርት FF)
 * Combines:
 * - Section 1 & 2: ዕለታዊ ጠቅላላ መረጃ + ባለ 9, 10, 11, 12, 15 ብር ሠንጠረዥ + የኦዲተር ፊርማና ርክክብ
 * - Section 3: የነጋዴዎች ዳቦ እና ዱቤ መከታተያ (ባለ 2 ቀን ሠንጠረዥ፣ ያልተከፈለ ዱቤ እና የተቀመጡ ቅጾች)
 * - Section 4: የተመዘገቡ ዕለታዊ ቅጾች ማህደር
 */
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

    // Interactive Form 3 inputs
    var editingReportId by remember { mutableStateOf<String?>(null) }
    var reportDate by remember { mutableStateOf(com.example.utils.EthiopianCalendarUtils.todayFormatted()) }
    var weekNumber by remember { mutableStateOf("1") }
    var monthLabel by remember { mutableStateOf(com.example.utils.EthiopianCalendarUtils.currentMonthAmharic()) }
    var totalIssuedText by remember { mutableStateOf("") }
    var givenToNeedyText by remember { mutableStateOf("") }
    var auditorName by remember { mutableStateOf("") }
    var auditorSignature by remember { mutableStateOf("") }
    var depositSlipBase64 by remember { mutableStateOf("") }

    // 5 price-tier row states (default 9, 10, 11, 12, 15 ETB — price column editable ONLY by Owner)
    val priceInputs = remember {
        mutableStateListOf<String>().apply {
            addAll(OFFICIAL_BREAD_PRICE_TIERS.map { it.toString() })
        }
    }
    val countInputs = remember { mutableStateMapOf<Int, String>() }
    val valuedOverrides = remember { mutableStateMapOf<Int, String>() }
    val bankInputs = remember { mutableStateMapOf<Int, String>() }
    val unpaidInputs = remember { mutableStateMapOf<Int, String>() }
    val yestInputs = remember { mutableStateMapOf<Int, String>() }

    // Direct editable overrides for the "ድምር" (Totals) row so users can also fill summary cells directly
    var totalQtyOverride by remember { mutableStateOf<String?>(null) }
    var totalValuedOverride by remember { mutableStateOf<String?>(null) }
    var totalBankOverride by remember { mutableStateOf<String?>(null) }
    var totalUnpaidOverride by remember { mutableStateOf<String?>(null) }
    var totalYestOverride by remember { mutableStateOf<String?>(null) }

    var handoverTarget by remember { mutableStateOf<BreadDailyReport?>(null) }
    var deleteTarget by remember { mutableStateOf<BreadDailyReport?>(null) }

    fun resetFormInputs() {
        editingReportId = null
        totalIssuedText = ""
        givenToNeedyText = ""
        auditorName = ""
        auditorSignature = ""
        priceInputs.clear()
        priceInputs.addAll(OFFICIAL_BREAD_PRICE_TIERS.map { it.toString() })
        countInputs.clear()
        valuedOverrides.clear()
        bankInputs.clear()
        unpaidInputs.clear()
        yestInputs.clear()
        totalQtyOverride = null
        totalValuedOverride = null
        totalBankOverride = null
        totalUnpaidOverride = null
        totalYestOverride = null
        depositSlipBase64 = ""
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
        auditorSignature = parsed.auditorSignature
        depositSlipBase64 = report.depositSlipBase64
        priceInputs.clear()
        countInputs.clear()
        valuedOverrides.clear()
        bankInputs.clear()
        unpaidInputs.clear()
        yestInputs.clear()
        totalQtyOverride = null
        totalValuedOverride = null
        totalBankOverride = null
        totalUnpaidOverride = null
        totalYestOverride = null
        parsed.rows.forEachIndexed { idx, row ->
            priceInputs.add(formatPriceNumber(row.priceBirr))
            if (row.count > 0L) countInputs[idx] = row.count.toString()
            if (row.bankDeposited > 0.0) bankInputs[idx] = formatPriceNumber(row.bankDeposited)
            if (row.unpaidCreditToday > 0.0) unpaidInputs[idx] = formatPriceNumber(row.unpaidCreditToday)
            if (row.yesterdayCreditCollected > 0.0) yestInputs[idx] = formatPriceNumber(row.yesterdayCreditCollected)
        }
        while (priceInputs.size < OFFICIAL_BREAD_PRICE_TIERS.size) {
            priceInputs.add(OFFICIAL_BREAD_PRICE_TIERS[priceInputs.size].toString())
        }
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
            bankDeposited = bankInputs[index]?.toDoubleOrNull() ?: 0.0,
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
    val autoSumBankDeposited = tierRows.sumOf { it.bankDeposited }
    val autoSumUnpaidToday = tierRows.sumOf { it.unpaidCreditToday }
    val autoSumYesterdayCollected = tierRows.sumOf { it.yesterdayCreditCollected }

    val sumValuedBirr = totalValuedOverride?.toDoubleOrNull() ?: autoSumValuedBirr
    val sumBankDeposited = totalBankOverride?.toDoubleOrNull() ?: autoSumBankDeposited
    val sumUnpaidToday = totalUnpaidOverride?.toDoubleOrNull() ?: autoSumUnpaidToday
    val sumYesterdayCollected = totalYestOverride?.toDoubleOrNull() ?: autoSumYesterdayCollected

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
        // INTERACTIVE OFFICIAL FORM 3 (Auditors, Admins & Owner can fill & edit; Price tiers 9-15 & deleting recorded files are Owner-only)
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
                        "ክፍል 1፡ $OFFICIAL_BREAD_DAILY_UNIFIED_TITLE"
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
                                text = "በማስተካከል ላይ: $reportDate (${weekNumber}ኛ ሳምንት)",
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
                // Inline Top Metadata Strip matching:
                // ቀን ____  ጠቅላላ በዕለቱ የወጣ የዳቦ ብዛት ____  ለነዳያን የተሰጠ ዳቦ ____  የተሸጠ ዳቦ ____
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
                        onValueChange = { weekNumber = it.filter(Char::isDigit) },
                        label = { Text("ሳምንት #", fontSize = 11.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(0.75f)
                    )
                    OutlinedTextField(
                        value = monthLabel,
                        onValueChange = { monthLabel = it },
                        label = { Text("ወር", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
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

                // EXACT 6-COLUMN OFFICIAL PRICE TIER TABLE (All input columns including price are editable)
                val colWPrice = 108.dp
                val colWQty = 76.dp
                val colWValued = 92.dp
                val colWBank = 94.dp
                val colWUnpaid = 98.dp
                val colWYest = 98.dp
                val rowHeight = 48.dp

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .border(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    // Header Row (exact column names from Form 3)
                    Row {
                        PaperTableHeaderCell("የዳቦ ዋጋ በብር", colWPrice, height = 52.dp)
                        PaperTableHeaderCell("የዳቦ ብዛት", colWQty, height = 52.dp)
                        PaperTableHeaderCell("ዳቦ በብር ሲተመን", colWValued, height = 52.dp)
                        PaperTableHeaderCell("ወደ ባንክ የገባ ብር", colWBank, height = 52.dp)
                        PaperTableHeaderCell("የዛሬ ያልተከፈለ ዱቤ ብር", colWUnpaid, height = 52.dp)
                        PaperTableHeaderCell("የትላንት ዱቤ ገቢ ብር", colWYest, height = 52.dp)
                    }

                    // 5 Price Tier Rows (defaults: ባለ 9, 10, 11, 12, 15 ብር — price editable ONLY by Owner)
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
                                value = bankInputs[index] ?: "",
                                onValueChange = {
                                    bankInputs[index] = it
                                    totalBankOverride = null
                                },
                                width = colWBank,
                                height = rowHeight,
                                decimal = true,
                                tag = "form3_bank_$index"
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

                    // Exact Totals Row: ድምር (Auto-computed AND directly editable — no static "—" placeholders)
                    val totalBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                    val totalQtyText = totalQtyOverride ?: if (autoTotalSoldCount > 0L) autoTotalSoldCount.toString() else ""
                    val totalValuedText = totalValuedOverride ?: if (autoSumValuedBirr > 0.0) formatPriceNumber(autoSumValuedBirr) else ""
                    val totalBankText = totalBankOverride ?: if (autoSumBankDeposited > 0.0) formatPriceNumber(autoSumBankDeposited) else ""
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
                            value = totalBankText,
                            onValueChange = { totalBankOverride = it.ifEmpty { null } },
                            width = colWBank,
                            height = 48.dp,
                            decimal = true,
                            bold = true,
                            backgroundColor = totalBg,
                            tag = "form3_total_bank"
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
                }

                // Exact Signature Line: በዕለቱ የነበሩ የኦዲተር ስም ____ ፊርማ ____
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = auditorName,
                        onValueChange = { auditorName = it },
                        label = { Text("በዕለቱ የነበሩ የኦዲተር ስም", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1.3f)
                            .testTag("form3_auditor_input")
                    )
                    OutlinedTextField(
                        value = auditorSignature,
                        onValueChange = { auditorSignature = it },
                        label = { Text("ፊርማ", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(0.8f)
                            .testTag("form3_signature_input")
                    )
                }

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
                            val encodedTiers = BreadTierCodec.encode(tierRows, auditorSignature)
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

                val dayMerchants = merchantLogs.filter { it.reportDate.trim() == reportDate.trim() }
                val buildUnifiedDaySections = {
                    val tierLines = listOf("የዳቦ ዋጋ | ብዛት | ሲተመን | ባንክ የገባ | የዛሬ ዱቤ | የትላንት ዱቤ") +
                        tierRows.mapIndexed { idx, r ->
                            "${formatPriceTierLabel(r.priceBirr)} | ${r.count} | ${MediaAndExportUtils.formatBirr(effectiveRowValuedBirr[idx])} | ${MediaAndExportUtils.formatBirr(r.bankDeposited)} | ${MediaAndExportUtils.formatBirr(r.unpaidCreditToday)} | ${MediaAndExportUtils.formatBirr(r.yesterdayCreditCollected)}"
                        } + listOf(
                            "ድምር | $computedSoldCount | ${MediaAndExportUtils.formatBirr(sumValuedBirr)} | ${MediaAndExportUtils.formatBirr(sumBankDeposited)} | ${MediaAndExportUtils.formatBirr(sumUnpaidToday)} | ${MediaAndExportUtils.formatBirr(sumYesterdayCollected)}"
                        )
                    val merchantLines = if (dayMerchants.isEmpty()) {
                        listOf("ለቀን ${reportDate.trim()} የተመዘገበ የነጋዴ ዱቤ የለም")
                    } else {
                        listOf("ተ.ቁ | የነጋዴ ስም | ደረጃ | ብዛት | ብር | የዛሬ ዱቤ | የትላንት ገቢ | ሁኔታ") +
                            dayMerchants.mapIndexed { i, m ->
                                "${i + 1} | ${m.merchantName} | ${m.grade} | ${m.breadCount} | ${MediaAndExportUtils.formatBirr(m.breadBirr)} | ${MediaAndExportUtils.formatBirr(if (m.settled) 0.0 else m.unpaidCreditToday)} | ${MediaAndExportUtils.formatBirr(m.yesterdayCreditCollected)} | ${if (m.settled) "ተከፍሏል" else "ቀሪ"}"
                            }
                    }
                    listOf(
                        "ዕለታዊ ጠቅላላ መረጃ" to listOf(
                            "ቀን፡ ${reportDate.trim()} | ሳምንት፡ ${weekNumber}ኛ (${monthLabel.trim()})",
                            "ጠቅላላ የወጣ ዳቦ፡ $effectiveIssued | ለነዳያን የተሰጠ፡ $givenToNeedyVal | የተሸጠ፡ $computedSoldCount"
                        ),
                        "የዳቦ ዋጋ ዝርዝር (ባለ 9–15 ብር)" to tierLines,
                        "የነጋዴዎች ዳቦና ዱቤ (${reportDate.trim()})" to merchantLines,
                        "የኦዲተር ፊርማና ማሳሰቢያ" to listOf(
                            "ኦዲተር፡ ${auditorName.trim().ifBlank { "____" }} | ፊርማ፡ ${auditorSignature.trim().ifBlank { "____" }}",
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

        // MERGED SECTION: የነጋዴዎች ዳቦ እና ዱቤ (Form 1 merged seamlessly into Unified Daily Report)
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
            syncDateButtonLabel = "የክፍል 1 ቀን ($reportDate) ወደ ነጋዴ ዱቤ አምጣ",
            onSyncWithDailyDate = { reportDate }
        )

        // SAVED OFFICIAL DAILY SLIPS (Rendered in exact Form 3 table format!)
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
                        "ዕለታዊ ጠቅላላ መረጃ" to listOf(
                            "ቀን፡ ${report.reportDate} | ሳምንት፡ ${report.weekNumber} (${report.monthLabel})",
                            "ጠቅላላ የወጣ ዳቦ፡ ${report.totalIssued} | ለነዳያን የተሰጠ፡ ${report.givenToNeedy} | የተሸጠ፡ ${report.soldCount}"
                        ),
                        "የዳቦ ዋጋ ዝርዝር" to (
                            listOf("የዳቦ ዋጋ | ብዛት | ሲተመን | ባንክ የገባ | የዛሬ ዱቤ | የትላንት ዱቤ") +
                                parsed.rows.map { r ->
                                    "${formatPriceTierLabel(r.priceBirr)} | ${r.count} | ${MediaAndExportUtils.formatBirr(r.valuedBirr)} | ${MediaAndExportUtils.formatBirr(r.bankDeposited)} | ${MediaAndExportUtils.formatBirr(r.unpaidCreditToday)} | ${MediaAndExportUtils.formatBirr(r.yesterdayCreditCollected)}"
                                } + listOf(
                                    "ድምር | ${parsed.totalCount} | ${MediaAndExportUtils.formatBirr(parsed.totalValuedBirr)} | ${MediaAndExportUtils.formatBirr(parsed.totalBankDeposited)} | ${MediaAndExportUtils.formatBirr(parsed.totalUnpaidCredit)} | ${MediaAndExportUtils.formatBirr(parsed.totalYesterdayCredit)}"
                                )
                            ),
                        "ርክክብ እና ማሳሰቢያ" to listOf(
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
                            reportTitle = "$OFFICIAL_BREAD_HEADER_PREFIX | ${settings.fiscalYear}",
                            fiscalYear = settings.fiscalYear,
                            leaderTitle = "በዕለቱ የነበሩ የኦዲተር ስም",
                            leaderName = "${report.auditorOnDuty}  |  ፊርማ፡ ${parsed.auditorSignature.ifBlank { "____" }}",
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
                            reportTitle = "$OFFICIAL_BREAD_HEADER_PREFIX | ${settings.fiscalYear}",
                            fiscalYear = settings.fiscalYear,
                            leaderTitle = "በዕለቱ የነበሩ የኦዲተር ስም",
                            leaderName = "${report.auditorOnDuty}  |  ፊርማ፡ ${parsed.auditorSignature.ifBlank { "____" }}",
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
        // Header strip matching Form 3 verbatim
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
                text = if (report.handoverConfirmed) "ርክክብ ✓" else "ርክክብ ይጠበቃል",
                containerColor = if (report.handoverConfirmed) ComplianceEmerald.copy(alpha = 0.2f) else HeritageGold.copy(alpha = 0.2f),
                contentColor = if (report.handoverConfirmed) ComplianceEmerald else HeritageGold
            )
        }

        Text(
            text = "ጠቅላላ በዕለቱ የወጣ የዳቦ ብዛት: ${report.totalIssued}   |   ለነዳያን የተሰጠ ዳቦ: ${report.givenToNeedy}   |   የተሸጠ ዳቦ: ${report.soldCount}",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium
        )

        val colWPrice = 88.dp
        val colWQty = 72.dp
        val colWValued = 88.dp
        val colWBank = 88.dp
        val colWUnpaid = 94.dp
        val colWYest = 94.dp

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
                PaperTableHeaderCell("ወደ ባንክ የገባ ብር", colWBank)
                PaperTableHeaderCell("የዛሬ ያልተከፈለ ዱቤ ብር", colWUnpaid)
                PaperTableHeaderCell("የትላንት ዱቤ ገቢ ብር", colWYest)
            }
            parsed.rows.forEach { row ->
                Row {
                    PaperTableDataCell(formatPriceTierLabel(row.priceBirr), colWPrice, bold = true, textAlign = TextAlign.Start)
                    PaperTableDataCell(formatTableCount(row.count), colWQty)
                    PaperTableDataCell(formatTableNumber(row.valuedBirr), colWValued)
                    PaperTableDataCell(formatTableNumber(row.bankDeposited), colWBank)
                    PaperTableDataCell(formatTableNumber(row.unpaidCreditToday), colWUnpaid)
                    PaperTableDataCell(formatTableNumber(row.yesterdayCreditCollected), colWYest)
                }
            }
            val totalBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
            Row {
                PaperTableDataCell("ድምር", colWPrice, bold = true, textAlign = TextAlign.Start, backgroundColor = totalBg)
                PaperTableDataCell(formatTableCount(if (parsed.totalCount > 0) parsed.totalCount else report.soldCount), colWQty, bold = true, backgroundColor = totalBg)
                PaperTableDataCell(formatTableNumber(if (parsed.totalValuedBirr > 0) parsed.totalValuedBirr else report.totalRevenueBirr), colWValued, bold = true, backgroundColor = totalBg, textColor = ComplianceEmerald)
                PaperTableDataCell(formatTableNumber(if (parsed.totalBankDeposited > 0) parsed.totalBankDeposited else report.bankDepositedBirr), colWBank, bold = true, backgroundColor = totalBg)
                PaperTableDataCell(formatTableNumber(parsed.totalUnpaidCredit), colWUnpaid, bold = true, backgroundColor = totalBg)
                PaperTableDataCell(formatTableNumber(parsed.totalYesterdayCredit), colWYest, bold = true, backgroundColor = totalBg)
            }
        }

        Text(
            text = "በዕለቱ የነበሩ የኦዲተር ስም: ${report.auditorOnDuty}     ፊርማ: ${parsed.auditorSignature.ifBlank { "____________" }}",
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
