package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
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

/**
 * Official Form: የነጋዴዎች ዳቦ እና ዱቤ መከታተያ ሠንጠረዥ (Side-by-Side 2-Date Sheet)
 * Matches `wku ነጋዴዎች updated.xlsx` strictly:
 * - መሰረታዊ መረጃ (ተ.ቁ | የነጋዴ ስም)
 * - ቀን 1 & ቀን 2 (የዳቦ ብዛት | የዳቦ ዋጋ በብር | ዳቦ በብር | የዛሬ ያልተከፈለ ዱቤ ብር | የትላንት ዱቤ ገቢ ብር | ክፍያ)
 * - Summary rows 16–19
 * - Direct Dube (ዱቤ) payment confirmation area
 */
@Composable
fun BreadMerchantDubeSheetTab(
    settings: SystemSettings,
    currentUserName: String,
    canFillAndEdit: Boolean,
    isOwner: Boolean,
    dailyReports: List<BreadDailyReport>,
    merchantLogs: List<BreadMerchantLog>,
    merchantSheets: List<BreadMerchantSheet>,
    onAddMerchantLog: (BreadMerchantLog) -> Unit,
    onUpdateMerchantLog: (logId: String, log: BreadMerchantLog) -> Unit,
    onDeleteMerchantLog: (logId: String) -> Unit,
    onSettleMerchantDube: (logId: String, collected: Double) -> Unit,
    onSaveMerchantSheet: (BreadMerchantSheet, (String) -> Unit) -> Unit,
    onDeleteMerchantSheet: (sheetId: String) -> Unit
) {
    val listState = rememberLazyListState()
    val state = rememberBreadMerchantDubeState(
        merchantLogs = merchantLogs,
        merchantSheets = merchantSheets,
        listState = listState
    )

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        breadMerchantDubeItems(
            state = state,
            settings = settings,
            currentUserName = currentUserName,
            canFillAndEdit = canFillAndEdit,
            isOwner = isOwner,
            merchantLogs = merchantLogs,
            merchantSheets = merchantSheets,
            onSettleMerchantDube = onSettleMerchantDube,
            onSaveMerchantSheet = onSaveMerchantSheet
        )
    }

    BreadMerchantDubeDialogs(
        state = state,
        isOwner = isOwner,
        dailyReports = dailyReports,
        onAddMerchantLog = onAddMerchantLog,
        onUpdateMerchantLog = onUpdateMerchantLog,
        onDeleteMerchantLog = onDeleteMerchantLog,
        onSettleMerchantDube = onSettleMerchantDube,
        onDeleteMerchantSheet = onDeleteMerchantSheet
    )
}

@Stable
class BreadMerchantDubeState(
    val context: android.content.Context,
    val scope: kotlinx.coroutines.CoroutineScope,
    val listState: LazyListState,
    val defaultDayOne: String,
    val defaultDayTwo: String
) {
    var activeSheetId by mutableStateOf("")
    var sheetTitle by mutableStateOf("")
    var weekNumber by mutableStateOf("")
    var dateOne by mutableStateOf(defaultDayOne)
    var dateTwo by mutableStateOf(defaultDayTwo)
    var sheetNotes by mutableStateOf("")

    var d1SoldBreadOverride by mutableStateOf<String?>(null)
    var d2SoldBreadOverride by mutableStateOf<String?>(null)
    var d1SoldBirrOverride by mutableStateOf<String?>(null)
    var d2SoldBirrOverride by mutableStateOf<String?>(null)
    var d1RemainingOverride by mutableStateOf<String?>(null)
    var d2RemainingOverride by mutableStateOf<String?>(null)
    var d1NetIncomeOverride by mutableStateOf<String?>(null)
    var d2NetIncomeOverride by mutableStateOf<String?>(null)

    var showAll36Rows by mutableStateOf(false)
    var showAddDialog by mutableStateOf(false)
    var editingMerchantLog by mutableStateOf<BreadMerchantLog?>(null)
    var deletingMerchantLog by mutableStateOf<BreadMerchantLog?>(null)
    var deletingSheet by mutableStateOf<BreadMerchantSheet?>(null)
    var dialogPresetDate by mutableStateOf("")
    var dialogPresetMerchant by mutableStateOf("")
    var dialogPresetPriceBirr by mutableStateOf("10")
    var settleTarget by mutableStateOf<BreadMerchantLog?>(null)

    fun loadSavedSheet(sheet: BreadMerchantSheet, scrollToEditor: Boolean = false) {
        activeSheetId = sheet.id
        sheetTitle = sheet.sheetTitle
        weekNumber = extractWeekNumberFromSheetTitle(sheet.sheetTitle)
        dateOne = sheet.dateOne.ifBlank { defaultDayOne }
        dateTwo = sheet.dateTwo.ifBlank { defaultDayTwo }
        sheetNotes = sheet.notes
        d1SoldBreadOverride = sheet.d1SoldBread.ifBlank { null }
        d2SoldBreadOverride = sheet.d2SoldBread.ifBlank { null }
        d1SoldBirrOverride = sheet.d1SoldBirr.ifBlank { null }
        d2SoldBirrOverride = sheet.d2SoldBirr.ifBlank { null }
        d1RemainingOverride = sheet.d1RemainingBirr.ifBlank { null }
        d2RemainingOverride = sheet.d2RemainingBirr.ifBlank { null }
        d1NetIncomeOverride = sheet.d1NetIncomeBirr.ifBlank { null }
        d2NetIncomeOverride = sheet.d2NetIncomeBirr.ifBlank { null }
        if (scrollToEditor) {
            Toast.makeText(
                context,
                "\"${sheet.sheetTitle.ifBlank { "${sheet.dateOne} – ${sheet.dateTwo}" }}\" ለማስተካከል ተከፍቷል",
                Toast.LENGTH_SHORT
            ).show()
            scope.launch { listState.animateScrollToItem(0) }
        }
    }
}

private val MERCHANT_SHEET_WEEK_REGEX = Regex("(?:([1-9][0-9]?)\\s*ኛ|ሳምንት\\s*[:#]?\\s*([1-9][0-9]?))")

private fun extractWeekNumberFromSheetTitle(title: String): String {
    val match = MERCHANT_SHEET_WEEK_REGEX.find(title) ?: return ""
    val num = (match.groupValues[1].ifBlank { match.groupValues[2] }).toLongOrNull() ?: return ""
    return if (num in 1L..20L) num.toString() else ""
}

private fun buildWeekTaggedMerchantTitle(rawTitle: String, weekNumber: String, dateOne: String, dateTwo: String): String {
    val base = rawTitle.trim().ifBlank { "${dateOne.trim()} – ${dateTwo.trim()}" }
    val wk = weekNumber.trim().toLongOrNull()?.takeIf { it in 1L..20L } ?: return base
    return if (MERCHANT_SHEET_WEEK_REGEX.containsMatchIn(base)) {
        base
    } else {
        "${wk}ኛ ሳምንት • $base"
    }
}

@Composable
fun rememberBreadMerchantDubeState(
    merchantLogs: List<BreadMerchantLog>,
    merchantSheets: List<BreadMerchantSheet>,
    listState: LazyListState
): BreadMerchantDubeState {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val defaultDayTwo = remember { com.example.utils.EthiopianCalendarUtils.todayFormatted() }
    val defaultDayOne = remember {
        com.example.utils.EthiopianCalendarUtils.fromMillis(
            System.currentTimeMillis() - 86_400_000L
        ).formatted()
    }
    val state = remember(listState) {
        BreadMerchantDubeState(
            context = context,
            scope = scope,
            listState = listState,
            defaultDayOne = defaultDayOne,
            defaultDayTwo = defaultDayTwo
        )
    }

    val visibleMerchantSheets = remember(merchantSheets) {
        merchantSheets.filterNot { it.sheetTitle.startsWith(WEEKLY_META_SHEET_PREFIX) }
    }
    val distinctDates = remember(merchantLogs) {
        merchantLogs.map { it.reportDate.trim() }.filter { it.isNotBlank() }.distinct().sorted()
    }
    var initializedFromCloud by remember { mutableStateOf(false) }
    LaunchedEffect(visibleMerchantSheets, distinctDates) {
        if (!initializedFromCloud) {
            val latestSheet = visibleMerchantSheets.firstOrNull()
            if (latestSheet != null) {
                state.loadSavedSheet(latestSheet)
                initializedFromCloud = true
            } else if (distinctDates.isNotEmpty()) {
                val recentTwo = distinctDates.takeLast(2)
                state.dateOne = recentTwo.getOrNull(0) ?: defaultDayOne
                state.dateTwo = recentTwo.getOrNull(1) ?: state.dateOne
                initializedFromCloud = true
            }
        }
    }
    return state
}

fun LazyListScope.breadMerchantDubeItems(
    state: BreadMerchantDubeState,
    settings: SystemSettings,
    currentUserName: String,
    canFillAndEdit: Boolean,
    isOwner: Boolean,
    merchantLogs: List<BreadMerchantLog>,
    merchantSheets: List<BreadMerchantSheet>,
    onSettleMerchantDube: (logId: String, collected: Double) -> Unit,
    onSaveMerchantSheet: (BreadMerchantSheet, (String) -> Unit) -> Unit,
    syncDateButtonLabel: String? = null,
    onSyncWithDailyDate: (() -> String)? = null,
    onSyncWithDailyWeek: (() -> String)? = null
) {
    val context = state.context
    val visibleMerchantSheets = merchantSheets
        .filterNot { it.sheetTitle.startsWith(WEEKLY_META_SHEET_PREFIX) }
        .sortedWith(
            compareByDescending<BreadMerchantSheet> {
                val k1 = parseEthiopianDateSortKeyDesc(it.dateOne)
                val k2 = parseEthiopianDateSortKeyDesc(it.dateTwo)
                maxOf(k1.first * 10000 + k1.second * 100 + k1.third, k2.first * 10000 + k2.second * 100 + k2.third)
            }
                .thenByDescending { it.updatedAt?.seconds ?: 0L }
                .thenByDescending { it.createdAt?.seconds ?: 0L }
        )
    val distinctDates = merchantLogs.map { it.reportDate.trim() }.filter { it.isNotBlank() }.distinct().sorted()
    val dateOne = state.dateOne
    val dateTwo = state.dateTwo
    val day1Logs = merchantLogs.filter { it.reportDate.trim() == dateOne.trim() }
    val day2Logs = merchantLogs.filter { it.reportDate.trim() == dateTwo.trim() && dateTwo.trim() != dateOne.trim() }

    val merchantRows = (day1Logs + day2Logs)
        .groupBy { it.merchantName.trim() to parseMerchantBreadPriceBirr(it) }
        .entries
        .map { (key, logs) ->
            val d1 = logs.firstOrNull { it.reportDate.trim() == dateOne.trim() }
            val d2 = logs.firstOrNull { it.reportDate.trim() == dateTwo.trim() && dateTwo.trim() != dateOne.trim() }
            MerchantDualRow(
                merchantName = key.first,
                priceBirr = key.second,
                day1 = d1,
                day2 = d2
            )
        }

    val totalDisplayRows = if (state.showAll36Rows) maxOf(36, merchantRows.size) else maxOf(15, merchantRows.size)

    val autoD1SoldBread = day1Logs.sumOf { it.breadCount }
    val autoD1SoldBirr = day1Logs.sumOf { it.breadBirr }
    val autoD1RemainingBirr = day1Logs.sumOf { if (it.settled) 0.0 else it.unpaidCreditToday }
    val autoD1YesterdayCollected = day1Logs.sumOf { it.yesterdayCreditCollected }

    val autoD2SoldBread = day2Logs.sumOf { it.breadCount }
    val autoD2SoldBirr = day2Logs.sumOf { it.breadBirr }
    val autoD2RemainingBirr = day2Logs.sumOf { if (it.settled) 0.0 else it.unpaidCreditToday }
    val autoD2YesterdayCollected = day2Logs.sumOf { it.yesterdayCreditCollected }

    val d1SoldBread = state.d1SoldBreadOverride?.toLongOrNull() ?: autoD1SoldBread
    val d1SoldBirr = state.d1SoldBirrOverride?.toDoubleOrNull() ?: autoD1SoldBirr
    val d1RemainingBirr = state.d1RemainingOverride?.toDoubleOrNull() ?: autoD1RemainingBirr
    val d1YesterdayCollected = state.d1NetIncomeOverride?.toDoubleOrNull() ?: autoD1YesterdayCollected

    val d2SoldBread = state.d2SoldBreadOverride?.toLongOrNull() ?: autoD2SoldBread
    val d2SoldBirr = state.d2SoldBirrOverride?.toDoubleOrNull() ?: autoD2SoldBirr
    val d2RemainingBirr = state.d2RemainingOverride?.toDoubleOrNull() ?: autoD2RemainingBirr
    val d2YesterdayCollected = state.d2NetIncomeOverride?.toDoubleOrNull() ?: autoD2YesterdayCollected

    val d1SoldBreadText = state.d1SoldBreadOverride ?: if (autoD1SoldBread > 0L) autoD1SoldBread.toString() else ""
    val d2SoldBreadText = state.d2SoldBreadOverride ?: if (autoD2SoldBread > 0L) autoD2SoldBread.toString() else ""
    val d1SoldBirrText = state.d1SoldBirrOverride ?: if (autoD1SoldBirr > 0.0) formatPriceNumber(autoD1SoldBirr) else ""
    val d2SoldBirrText = state.d2SoldBirrOverride ?: if (autoD2SoldBirr > 0.0) formatPriceNumber(autoD2SoldBirr) else ""
    val d1RemainingText = state.d1RemainingOverride ?: if (autoD1RemainingBirr > 0.0) formatPriceNumber(autoD1RemainingBirr) else ""
    val d2RemainingText = state.d2RemainingOverride ?: if (autoD2RemainingBirr > 0.0) formatPriceNumber(autoD2RemainingBirr) else ""
    val d1YestCollectedText = state.d1NetIncomeOverride ?: if (autoD1YesterdayCollected > 0.0) formatPriceNumber(autoD1YesterdayCollected) else ""
    val d2YestCollectedText = state.d2NetIncomeOverride ?: if (autoD2YesterdayCollected > 0.0) formatPriceNumber(autoD2YesterdayCollected) else ""

    val activeCloudSheet = visibleMerchantSheets.firstOrNull { it.id == state.activeSheetId }
    val hasUnsavedSheetChanges = if (activeCloudSheet == null) {
        true
    } else {
        val effectiveTitle = buildWeekTaggedMerchantTitle(state.sheetTitle, state.weekNumber, dateOne, dateTwo)
        activeCloudSheet.sheetTitle != effectiveTitle ||
            activeCloudSheet.dateOne != dateOne.trim() ||
            activeCloudSheet.dateTwo != dateTwo.trim() ||
            activeCloudSheet.notes != state.sheetNotes.trim() ||
            activeCloudSheet.d1SoldBread != state.d1SoldBreadOverride.orEmpty().trim() ||
            activeCloudSheet.d2SoldBread != state.d2SoldBreadOverride.orEmpty().trim() ||
            activeCloudSheet.d1SoldBirr != state.d1SoldBirrOverride.orEmpty().trim() ||
            activeCloudSheet.d2SoldBirr != state.d2SoldBirrOverride.orEmpty().trim() ||
            activeCloudSheet.d1RemainingBirr != state.d1RemainingOverride.orEmpty().trim() ||
            activeCloudSheet.d2RemainingBirr != state.d2RemainingOverride.orEmpty().trim() ||
            activeCloudSheet.d1NetIncomeBirr != state.d1NetIncomeOverride.orEmpty().trim() ||
            activeCloudSheet.d2NetIncomeBirr != state.d2NetIncomeOverride.orEmpty().trim()
    }

    val activeLogs = day1Logs + day2Logs
    val unpaidActive = activeLogs.filter { !it.settled && it.unpaidCreditToday > 0.0 }
    val unpaidOther = merchantLogs.filter {
        !it.settled &&
            it.unpaidCreditToday > 0.0 &&
            it.reportDate.trim() != dateOne.trim() &&
            it.reportDate.trim() != dateTwo.trim()
    }
    val unpaidAll = (unpaidActive + unpaidOther).sortedWith(
        compareByDescending<BreadMerchantLog> { parseEthiopianDateSortKeyDesc(it.reportDate).first }
            .thenByDescending { parseEthiopianDateSortKeyDesc(it.reportDate).second }
            .thenByDescending { parseEthiopianDateSortKeyDesc(it.reportDate).third }
            .thenByDescending { it.updatedAt?.seconds ?: 0L }
            .thenByDescending { it.createdAt?.seconds ?: 0L }
            .thenByDescending { it.reportDate }
    )
    val settledAllLogs = merchantLogs
        .filter { it.settled && (it.breadCount > 0L || it.yesterdayCreditCollected > 0.0 || it.breadBirr > 0.0) }
        .sortedWith(
            compareByDescending<BreadMerchantLog> { parseEthiopianDateSortKeyDesc(it.reportDate).first }
                .thenByDescending { parseEthiopianDateSortKeyDesc(it.reportDate).second }
                .thenByDescending { parseEthiopianDateSortKeyDesc(it.reportDate).third }
                .thenByDescending { it.updatedAt?.seconds ?: 0L }
                .thenByDescending { it.createdAt?.seconds ?: 0L }
                .thenByDescending { it.reportDate }
        )

    item {
        OfficialBreadPaperCard(
            fiscalYear = settings.fiscalYear,
            documentTitle = "ክፍል 2፡ $OFFICIAL_BREAD_MERCHANT_SHEET_TITLE"
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (activeCloudSheet != null) {
                        "የተቀመጠ ቅጽ: ${activeCloudSheet.sheetTitle}"
                    } else {
                        "የነጋዴ ዱቤ ክትትል (ቀን 1 እና ቀን 2)"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                StatusPill(
                    text = if (activeCloudSheet != null && !hasUnsavedSheetChanges) "ተቀምጧል" else "ለውጥ አስቀምጥ",
                    containerColor = if (activeCloudSheet != null && !hasUnsavedSheetChanges) {
                        ComplianceEmerald.copy(alpha = 0.2f)
                    } else {
                        HeritageGold.copy(alpha = 0.2f)
                    },
                    contentColor = if (activeCloudSheet != null && !hasUnsavedSheetChanges) {
                        ComplianceEmerald
                    } else {
                        HeritageGold
                    }
                )
            }

            if (syncDateButtonLabel != null && onSyncWithDailyDate != null && canFillAndEdit) {
                OutlinedButton(
                    onClick = {
                        val dailyDate = onSyncWithDailyDate().trim()
                        if (dailyDate.isNotBlank()) {
                            state.dateOne = dailyDate
                        }
                        val dailyWeek = onSyncWithDailyWeek?.invoke()?.trim().orEmpty()
                        if (dailyWeek.isNotBlank()) {
                            state.weekNumber = dailyWeek
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(syncDateButtonLabel)
                }
            }

            OutlinedTextField(
                value = state.sheetTitle,
                onValueChange = { state.sheetTitle = it },
                enabled = canFillAndEdit,
                label = { Text("የቅጹ መለያ ስም (ለምሳሌ 1ኛ ሳምንት ቀን 1–2)", fontSize = 11.sp) },
                placeholder = { Text("${dateOne.trim()} – ${dateTwo.trim()}") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("form1_sheet_title_input")
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = state.weekNumber,
                    onValueChange = { state.weekNumber = it.filter(Char::isDigit).take(2) },
                    enabled = canFillAndEdit,
                    label = { Text("ሳምንት", fontSize = 11.sp) },
                    placeholder = { Text("ለምሳሌ 1", fontSize = 11.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .weight(0.75f)
                        .testTag("form1_week_input")
                )
                OutlinedTextField(
                    value = dateOne,
                    onValueChange = { state.dateOne = it },
                    enabled = canFillAndEdit,
                    label = { Text("ቀን 1", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("form1_date1_input")
                )
                OutlinedTextField(
                    value = dateTwo,
                    onValueChange = { state.dateTwo = it },
                    enabled = canFillAndEdit,
                    label = { Text("ቀን 2", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("form1_date2_input")
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                if (canFillAndEdit) {
                    Button(
                        onClick = {
                            val effectiveTitle = buildWeekTaggedMerchantTitle(
                                rawTitle = state.sheetTitle,
                                weekNumber = state.weekNumber,
                                dateOne = dateOne,
                                dateTwo = dateTwo
                            )
                            val payload = BreadMerchantSheet(
                                id = state.activeSheetId,
                                sheetTitle = effectiveTitle,
                                dateOne = dateOne.trim().ifBlank { "2019-06-01" },
                                dateTwo = dateTwo.trim().ifBlank { "2019-06-02" },
                                d1SoldBread = state.d1SoldBreadOverride.orEmpty().trim(),
                                d2SoldBread = state.d2SoldBreadOverride.orEmpty().trim(),
                                d1SoldBirr = state.d1SoldBirrOverride.orEmpty().trim(),
                                d2SoldBirr = state.d2SoldBirrOverride.orEmpty().trim(),
                                d1RemainingBirr = state.d1RemainingOverride.orEmpty().trim(),
                                d2RemainingBirr = state.d2RemainingOverride.orEmpty().trim(),
                                d1NetIncomeBirr = state.d1NetIncomeOverride.orEmpty().trim(),
                                d2NetIncomeBirr = state.d2NetIncomeOverride.orEmpty().trim(),
                                notes = state.sheetNotes.trim(),
                                savedByName = currentUserName.ifBlank { "ኦዲተር" }
                            )
                            onSaveMerchantSheet(payload) { savedId ->
                                state.activeSheetId = savedId
                                state.sheetTitle = effectiveTitle
                            }
                        },
                        enabled = dateOne.isNotBlank() && dateTwo.isNotBlank(),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("form1_save_sheet_btn")
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (state.activeSheetId.isBlank()) "ቅጹን አስቀምጥ" else "ለውጥ አስቀምጥ")
                    }

                    FilledTonalButton(
                        onClick = {
                            state.editingMerchantLog = null
                            state.dialogPresetDate = dateOne
                            state.dialogPresetMerchant = ""
                            state.dialogPresetPriceBirr = "10"
                            state.showAddDialog = true
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("form1_add_merchant_btn")
                    ) {
                        Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("+ ነጋዴ መዝግብ")
                    }

                    OutlinedButton(
                        onClick = {
                            state.activeSheetId = ""
                            state.sheetTitle = ""
                            state.sheetNotes = ""
                            state.d1SoldBreadOverride = null
                            state.d2SoldBreadOverride = null
                            state.d1SoldBirrOverride = null
                            state.d2SoldBirrOverride = null
                            state.d1RemainingOverride = null
                            state.d2RemainingOverride = null
                            state.d1NetIncomeOverride = null
                            state.d2NetIncomeOverride = null
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("form1_new_sheet_btn")
                    ) {
                        Icon(Icons.Filled.AddCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("አዲስ ቅጽ")
                    }

                    if (isOwner && activeCloudSheet != null) {
                        OutlinedButton(
                            onClick = { state.deletingSheet = activeCloudSheet },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("form1_delete_active_sheet_btn")
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "ቅጹን ሰርዝ", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("ቅጹን ሰርዝ")
                        }
                    }
                }

                FilterChip(
                    selected = state.showAll36Rows,
                    onClick = { state.showAll36Rows = !state.showAll36Rows },
                    label = { Text(if (state.showAll36Rows) "36 ረድፎች (ንቁ)" else "ሙሉ 36 ረድፍ") },
                    modifier = Modifier.testTag("form1_toggle_36_rows")
                )

                val buildMerchantSections = {
                    listOf(
                        "የነጋዴዎች ዳቦና ዱቤ ዝርዝር (ቀን 1፡ $dateOne | ቀን 2፡ $dateTwo)" to (
                            listOf("ተ.ቁ | የነጋዴ ስም | ቀን 1 ብዛት | ዋጋ በብር | ዳቦ በብር | የዛሬ ዱቤ | የትላንት ገቢ | ክፍያ | ቀን 2 ብዛት | ዋጋ በብር | ዳቦ በብር | የዛሬ ዱቤ | የትላንት ገቢ | ክፍያ") +
                                merchantRows.mapIndexed { i, r ->
                                    val d1Price = r.day1?.let { formatPriceNumber(parseMerchantBreadPriceBirr(it)) } ?: "—"
                                    val d2Price = r.day2?.let { formatPriceNumber(parseMerchantBreadPriceBirr(it)) } ?: "—"
                                    val d1Paid = r.day1?.let { if (it.settled || it.unpaidCreditToday <= 0.0) "ተከፍሏል" else "ቀሪ" } ?: "—"
                                    val d2Paid = r.day2?.let { if (it.settled || it.unpaidCreditToday <= 0.0) "ተከፍሏል" else "ቀሪ" } ?: "—"
                                    "${i + 1} | ${r.merchantName} | ${r.day1?.breadCount ?: 0} | $d1Price | ${r.day1?.breadBirr ?: 0.0} | ${if (r.day1?.settled == true) 0.0 else (r.day1?.unpaidCreditToday ?: 0.0)} | ${r.day1?.yesterdayCreditCollected ?: 0.0} | $d1Paid | ${r.day2?.breadCount ?: 0} | $d2Price | ${r.day2?.breadBirr ?: 0.0} | ${if (r.day2?.settled == true) 0.0 else (r.day2?.unpaidCreditToday ?: 0.0)} | ${r.day2?.yesterdayCreditCollected ?: 0.0} | $d2Paid"
                                }
                            ),
                        "ማጠቃለያ ረድፎች" to listOf(
                            "ጠቅላላ ለነጋዴ የተሸጠ ዳቦ ብዛት — ቀን 1፡ $d1SoldBread | ቀን 2፡ $d2SoldBread",
                            "ጠቅላላ የተሸጠ ዳቦ በብር — ቀን 1፡ ${MediaAndExportUtils.formatBirr(d1SoldBirr)} | ቀን 2፡ ${MediaAndExportUtils.formatBirr(d2SoldBirr)}",
                            "ጠቅላላ የዛሬ ያልተከፈለ ዱቤ ብር — ቀን 1፡ ${MediaAndExportUtils.formatBirr(d1RemainingBirr)} | ቀን 2፡ ${MediaAndExportUtils.formatBirr(d2RemainingBirr)}",
                            "ጠቅላላ የትላንት ዱቤ ገቢ ብር — ቀን 1፡ ${MediaAndExportUtils.formatBirr(d1YesterdayCollected)} | ቀን 2፡ ${MediaAndExportUtils.formatBirr(d2YesterdayCollected)}"
                        )
                    )
                }

                OutlinedButton(
                    onClick = {
                        MediaAndExportUtils.exportTextSectionsAsPdf(
                            context = context,
                            fileName = "WKU_Bread_Merchants_${dateOne.replace("/", "-")}",
                            reportTitle = "$OFFICIAL_BREAD_HEADER_PREFIX | ${settings.fiscalYear}",
                            fiscalYear = settings.fiscalYear,
                            leaderTitle = settings.leaderTitle,
                            leaderName = settings.leaderNamePlaceholder,
                            sections = buildMerchantSections()
                        )
                    },
                    modifier = Modifier.testTag("form1_export_pdf_btn")
                ) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("ፒዲኤፍ")
                }

                OutlinedButton(
                    onClick = {
                        MediaAndExportUtils.exportTextSectionsAsDocx(
                            context = context,
                            fileName = "WKU_Bread_Merchants_${dateOne.replace("/", "-")}",
                            reportTitle = "$OFFICIAL_BREAD_HEADER_PREFIX | ${settings.fiscalYear}",
                            fiscalYear = settings.fiscalYear,
                            leaderTitle = settings.leaderTitle,
                            leaderName = settings.leaderNamePlaceholder,
                            sections = buildMerchantSections()
                        )
                    },
                    modifier = Modifier.testTag("form1_export_docx_btn")
                ) {
                    Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("ወርድ")
                }

                OutlinedButton(
                    onClick = {
                        MediaAndExportUtils.exportCsvAndShare(
                            context = context,
                            fileName = "WKU_Bread_Merchants_Dube",
                            headers = listOf("ተ.ቁ", "የነጋዴ ስም", "ቀን", "የዳቦ ብዛት", "የዳቦ ዋጋ በብር", "ዳቦ በብር", "የዛሬ ያልተከፈለ ዱቤ ብር", "የትላንት ዱቤ ገቢ ብር", "ክፍያ ሁኔታ"),
                            rows = merchantLogs.mapIndexed { idx, m ->
                                listOf(
                                    (idx + 1).toString(),
                                    m.merchantName,
                                    m.reportDate,
                                    m.breadCount.toString(),
                                    formatPriceNumber(parseMerchantBreadPriceBirr(m)),
                                    m.breadBirr.toString(),
                                    (if (m.settled) 0.0 else m.unpaidCreditToday).toString(),
                                    m.yesterdayCreditCollected.toString(),
                                    if (m.settled || m.unpaidCreditToday <= 0.0) "ተከፍሏል" else "አልተከፈለም"
                                )
                            },
                            shareTitle = "የነጋዴዎች ዳቦና ዱቤ ቅጽ",
                            reportTitle = "የነጋዴዎች ዳቦና ዱቤ ቅጽ ($dateOne - $dateTwo)",
                            fiscalYear = settings.fiscalYear
                        )
                    }
                ) { Text("ኤክሴል") }
            }

            if (distinctDates.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(distinctDates) { recordedDate ->
                        val isSelectedDate = recordedDate == dateOne.trim() || recordedDate == dateTwo.trim()
                        FilterChip(
                            selected = isSelectedDate,
                            onClick = {
                                if (recordedDate != dateOne.trim() && recordedDate != dateTwo.trim()) {
                                    state.dateOne = dateTwo
                                    state.dateTwo = recordedDate
                                }
                            },
                            label = { Text(recordedDate, fontSize = 11.sp) }
                        )
                    }
                }
            }

            // OFFICIAL DUAL-DATE TABLE MATCHING `wku ነጋዴዎች updated.xlsx` (No ደረጃ column; includes የዳቦ ዋጋ በብር & ክፍያ confirmation)
            val colNo = 42.dp
            val colName = 130.dp
            val colQty = 68.dp
            val colPrice = 76.dp
            val colBirr = 76.dp
            val colUnpaid = 88.dp
            val colYest = 88.dp
            val colConfirm = 82.dp
            val colDelete = 52.dp
            val infoGroupWidth = colNo + colName
            val dayGroupWidth = colQty + colPrice + colBirr + colUnpaid + colYest + colConfirm

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .border(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                // Top Merged Header Band: [መሰረታዊ መረጃ] | [ቀን ____] | [ቀን ____] | [ድርጊት?]
                Row {
                    PaperTableHeaderCell(
                        text = "መሰረታዊ መረጃ",
                        width = infoGroupWidth,
                        height = 34.dp,
                        backgroundColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                    PaperTableHeaderCell(
                        text = "ቀን: $dateOne",
                        width = dayGroupWidth,
                        height = 34.dp,
                        backgroundColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
                    )
                    PaperTableHeaderCell(
                        text = "ቀን: $dateTwo",
                        width = dayGroupWidth,
                        height = 34.dp,
                        backgroundColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f)
                    )
                    if (isOwner) {
                        PaperTableHeaderCell(
                            text = "ድርጊት",
                            width = colDelete,
                            height = 34.dp,
                            backgroundColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                        )
                    }
                }

                // Exact Column Headers
                Row {
                    PaperTableHeaderCell("ተ.ቁ", colNo, height = 56.dp)
                    PaperTableHeaderCell("የነጋዴ ስም", colName, height = 56.dp)
                    // Day 1 Columns
                    PaperTableHeaderCell("የዳቦ ብዛት", colQty, height = 56.dp)
                    PaperTableHeaderCell("የዳቦ ዋጋ በብር", colPrice, height = 56.dp)
                    PaperTableHeaderCell("ዳቦ በብር", colBirr, height = 56.dp)
                    PaperTableHeaderCell("የዛሬ ያልተከፈለ ዱቤ ብር", colUnpaid, height = 56.dp)
                    PaperTableHeaderCell("የትላንት ዱቤ ገቢ ብር", colYest, height = 56.dp)
                    PaperTableHeaderCell("ክፍያ ማረጋገጫ", colConfirm, height = 56.dp)
                    // Day 2 Columns
                    PaperTableHeaderCell("የዳቦ ብዛት", colQty, height = 56.dp)
                    PaperTableHeaderCell("የዳቦ ዋጋ በብር", colPrice, height = 56.dp)
                    PaperTableHeaderCell("ዳቦ በብር", colBirr, height = 56.dp)
                    PaperTableHeaderCell("የዛሬ ያልተከፈለ ዱቤ ብር", colUnpaid, height = 56.dp)
                    PaperTableHeaderCell("የትላንት ዱቤ ገቢ ብር", colYest, height = 56.dp)
                    PaperTableHeaderCell("ክፍያ ማረጋገጫ", colConfirm, height = 56.dp)
                    if (isOwner) {
                        PaperTableHeaderCell("ሰርዝ", colDelete, height = 56.dp)
                    }
                }

                // Numbered Rows 1..15 (expandable to 36+)
                for (index in 0 until totalDisplayRows) {
                    val rowNum = index + 1
                    val entry = merchantRows.getOrNull(index)
                    val rowBg = if (index % 2 == 1) {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    }

                    fun openForDay(targetDay: Int) {
                        if (!canFillAndEdit) return
                        val targetDate = if (targetDay == 2) dateTwo else dateOne
                        if (entry != null) {
                            val existingLog = if (targetDay == 2) entry.day2 else entry.day1
                            state.editingMerchantLog = existingLog
                            state.dialogPresetMerchant = existingLog?.merchantName ?: entry.merchantName
                            val presetPrice = existingLog?.let { parseMerchantBreadPriceBirr(it) }
                                ?.takeIf { it > 0.0 }
                                ?: entry.priceBirr.takeIf { it > 0.0 }
                                ?: 10.0
                            state.dialogPresetPriceBirr = formatPriceNumber(presetPrice)
                            state.dialogPresetDate = existingLog?.reportDate ?: targetDate
                            state.showAddDialog = true
                        } else {
                            state.editingMerchantLog = null
                            state.dialogPresetMerchant = ""
                            state.dialogPresetPriceBirr = "10"
                            state.dialogPresetDate = targetDate
                            state.showAddDialog = true
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Merchant Info Block
                        Row(
                            modifier = if (canFillAndEdit) Modifier.clickable { openForDay(1) } else Modifier
                        ) {
                            PaperTableDataCell(rowNum.toString(), colNo, backgroundColor = rowBg)
                            PaperTableDataCell(
                                text = entry?.merchantName ?: "",
                                width = colName,
                                textAlign = TextAlign.Start,
                                bold = entry != null,
                                backgroundColor = rowBg
                            )
                        }

                        // Day 1 Block
                        val d1 = entry?.day1
                        Row(
                            modifier = if (canFillAndEdit) Modifier.clickable { openForDay(1) } else Modifier
                        ) {
                            val d1Debt = d1 != null && !d1.settled && d1.unpaidCreditToday > 0.0
                            val d1UnitPrice = d1?.let { parseMerchantBreadPriceBirr(it) }?.takeIf { it > 0.0 }
                            PaperTableDataCell(d1?.let { formatTableCount(it.breadCount) } ?: "", colQty, backgroundColor = rowBg)
                            PaperTableDataCell(d1UnitPrice?.let { "${formatPriceNumber(it)} ብር" } ?: "", colPrice, backgroundColor = rowBg)
                            PaperTableDataCell(d1?.let { formatTableNumber(it.breadBirr) } ?: "", colBirr, backgroundColor = rowBg)
                            PaperTableDataCell(
                                text = d1?.let { formatTableNumber(if (it.settled) 0.0 else it.unpaidCreditToday) } ?: "",
                                width = colUnpaid,
                                backgroundColor = rowBg,
                                textColor = if (d1Debt) AlertCrimson else MaterialTheme.colorScheme.onSurface
                            )
                            PaperTableDataCell(d1?.let { formatTableNumber(it.yesterdayCreditCollected) } ?: "", colYest, backgroundColor = rowBg)
                        }
                        MerchantDubeConfirmCell(
                            log = d1,
                            canFillAndEdit = canFillAndEdit,
                            width = colConfirm,
                            backgroundColor = rowBg,
                            tagPrefix = "table_confirm_d1",
                            onConfirm = { state.settleTarget = it }
                        )

                        // Day 2 Block
                        val d2 = entry?.day2
                        Row(
                            modifier = if (canFillAndEdit) Modifier.clickable { openForDay(2) } else Modifier
                        ) {
                            val d2Debt = d2 != null && !d2.settled && d2.unpaidCreditToday > 0.0
                            val d2UnitPrice = d2?.let { parseMerchantBreadPriceBirr(it) }?.takeIf { it > 0.0 }
                            PaperTableDataCell(d2?.let { formatTableCount(it.breadCount) } ?: "", colQty, backgroundColor = rowBg)
                            PaperTableDataCell(d2UnitPrice?.let { "${formatPriceNumber(it)} ብር" } ?: "", colPrice, backgroundColor = rowBg)
                            PaperTableDataCell(d2?.let { formatTableNumber(it.breadBirr) } ?: "", colBirr, backgroundColor = rowBg)
                            PaperTableDataCell(
                                text = d2?.let { formatTableNumber(if (it.settled) 0.0 else it.unpaidCreditToday) } ?: "",
                                width = colUnpaid,
                                backgroundColor = rowBg,
                                textColor = if (d2Debt) AlertCrimson else MaterialTheme.colorScheme.onSurface
                            )
                            PaperTableDataCell(d2?.let { formatTableNumber(it.yesterdayCreditCollected) } ?: "", colYest, backgroundColor = rowBg)
                        }
                        MerchantDubeConfirmCell(
                            log = d2,
                            canFillAndEdit = canFillAndEdit,
                            width = colConfirm,
                            backgroundColor = rowBg,
                            tagPrefix = "table_confirm_d2",
                            onConfirm = { state.settleTarget = it }
                        )

                        if (isOwner) {
                            val targetToDelete = entry?.day1 ?: entry?.day2
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .width(colDelete)
                                    .height(38.dp)
                                    .border(0.6.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                if (targetToDelete != null) {
                                    IconButton(
                                        onClick = { state.deletingMerchantLog = targetToDelete },
                                        modifier = Modifier
                                            .size(36.dp)
                                            .testTag("table_delete_merchant_${targetToDelete.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "ነጋዴ ሰርዝ",
                                            tint = AlertCrimson,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // SUMMARY FOOTER ROWS 16–19 MATCHING `wku ነጋዴዎች updated.xlsx`
                val summaryBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                val summaryRowHeight = 48.dp

                // Row 16: ጠቅላላ ለነጋዴ የተሸጠ ዳቦ ብዛት
                Row {
                    PaperTableDataCell((totalDisplayRows + 1).toString(), colNo, height = summaryRowHeight, bold = true, backgroundColor = summaryBg)
                    PaperTableDataCell("ጠቅላላ ለነጋዴ የተሸጠ ዳቦ ብዛት", colName, height = summaryRowHeight, bold = true, textAlign = TextAlign.Start, backgroundColor = summaryBg)
                    EditableTableNumericCell(
                        value = d1SoldBreadText,
                        onValueChange = { state.d1SoldBreadOverride = it.ifEmpty { null } },
                        width = dayGroupWidth,
                        height = summaryRowHeight,
                        decimal = false,
                        bold = true,
                        backgroundColor = summaryBg,
                        enabled = canFillAndEdit,
                        tag = "form1_row16_d1"
                    )
                    EditableTableNumericCell(
                        value = d2SoldBreadText,
                        onValueChange = { state.d2SoldBreadOverride = it.ifEmpty { null } },
                        width = dayGroupWidth,
                        height = summaryRowHeight,
                        decimal = false,
                        bold = true,
                        backgroundColor = summaryBg,
                        enabled = canFillAndEdit,
                        tag = "form1_row16_d2"
                    )
                }
                // Row 17: ጠቅላላ የተሸጠ ዳቦ በብር
                Row {
                    PaperTableDataCell((totalDisplayRows + 2).toString(), colNo, height = summaryRowHeight, bold = true, backgroundColor = summaryBg)
                    PaperTableDataCell("ጠቅላላ የተሸጠ ዳቦ በብር", colName, height = summaryRowHeight, bold = true, textAlign = TextAlign.Start, backgroundColor = summaryBg)
                    EditableTableNumericCell(
                        value = d1SoldBirrText,
                        onValueChange = { state.d1SoldBirrOverride = it.ifEmpty { null } },
                        width = dayGroupWidth,
                        height = summaryRowHeight,
                        decimal = true,
                        bold = true,
                        backgroundColor = summaryBg,
                        enabled = canFillAndEdit,
                        tag = "form1_row17_d1"
                    )
                    EditableTableNumericCell(
                        value = d2SoldBirrText,
                        onValueChange = { state.d2SoldBirrOverride = it.ifEmpty { null } },
                        width = dayGroupWidth,
                        height = summaryRowHeight,
                        decimal = true,
                        bold = true,
                        backgroundColor = summaryBg,
                        enabled = canFillAndEdit,
                        tag = "form1_row17_d2"
                    )
                }
                // Row 18: ጠቅላላ የዛሬ ያልተከፈለ ዱቤ ብር
                Row {
                    PaperTableDataCell((totalDisplayRows + 3).toString(), colNo, height = summaryRowHeight, bold = true, backgroundColor = summaryBg)
                    PaperTableDataCell("ጠቅላላ የዛሬ ያልተከፈለ ዱቤ ብር", colName, height = summaryRowHeight, bold = true, textAlign = TextAlign.Start, backgroundColor = summaryBg)
                    EditableTableNumericCell(
                        value = d1RemainingText,
                        onValueChange = { state.d1RemainingOverride = it.ifEmpty { null } },
                        width = dayGroupWidth,
                        height = summaryRowHeight,
                        decimal = true,
                        bold = true,
                        backgroundColor = summaryBg,
                        textColor = if (d1RemainingBirr > 0.0) AlertCrimson else MaterialTheme.colorScheme.onSurface,
                        enabled = canFillAndEdit,
                        tag = "form1_row18_d1"
                    )
                    EditableTableNumericCell(
                        value = d2RemainingText,
                        onValueChange = { state.d2RemainingOverride = it.ifEmpty { null } },
                        width = dayGroupWidth,
                        height = summaryRowHeight,
                        decimal = true,
                        bold = true,
                        backgroundColor = summaryBg,
                        textColor = if (d2RemainingBirr > 0.0) AlertCrimson else MaterialTheme.colorScheme.onSurface,
                        enabled = canFillAndEdit,
                        tag = "form1_row18_d2"
                    )
                }
                // Row 19: ጠቅላላ የትላንት ዱቤ ገቢ ብር
                Row {
                    PaperTableDataCell((totalDisplayRows + 4).toString(), colNo, height = summaryRowHeight, bold = true, backgroundColor = summaryBg)
                    PaperTableDataCell("ጠቅላላ የትላንት ዱቤ ገቢ ብር", colName, height = summaryRowHeight, bold = true, textAlign = TextAlign.Start, backgroundColor = summaryBg)
                    EditableTableNumericCell(
                        value = d1YestCollectedText,
                        onValueChange = { state.d1NetIncomeOverride = it.ifEmpty { null } },
                        width = dayGroupWidth,
                        height = summaryRowHeight,
                        decimal = true,
                        bold = true,
                        backgroundColor = summaryBg,
                        textColor = ComplianceEmerald,
                        enabled = canFillAndEdit,
                        tag = "form1_row19_d1"
                    )
                    EditableTableNumericCell(
                        value = d2YestCollectedText,
                        onValueChange = { state.d2NetIncomeOverride = it.ifEmpty { null } },
                        width = dayGroupWidth,
                        height = summaryRowHeight,
                        decimal = true,
                        bold = true,
                        backgroundColor = summaryBg,
                        textColor = ComplianceEmerald,
                        enabled = canFillAndEdit,
                        tag = "form1_row19_d2"
                    )
                }
            }

            // Multi-day handover/continuation notes saved alongside the sheet
            OutlinedTextField(
                value = state.sheetNotes,
                onValueChange = { state.sheetNotes = it },
                enabled = canFillAndEdit,
                label = { Text("የቀጣይ ቀን ማስታወሻ") },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("form1_sheet_notes_input")
            )

            Text(
                text = if (isOwner) {
                    "ማስታወሻ፡ በነጋዴ ቅጽ የተመዘገቡ መረጃዎች በቀንና በዳቦ ዋጋ በብር ወደ ክፍል 1 (ዕለታዊ ሪፖርት) በራስ-ሰር ይገባሉ፤ መሰረዝ ለኃላፊ ብቻ ነው።"
                } else if (canFillAndEdit) {
                    "ማስታወሻ፡ በነጋዴ ቅጽ የተመዘገቡ መረጃዎች በቀንና በዳቦ ዋጋ በብር ወደ ክፍል 1 (ዕለታዊ ሪፖርት) በራስ-ሰር ይገባሉ።"
                } else {
                    "ንባብ ብቻ"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    // Saved Multi-Day Sheets Archive
    item {
        SectionHeader(
            title = "የተቀመጡ የነጋዴ ዱቤ ቅጾች (${visibleMerchantSheets.size})",
            subtitle = "ባለብዙ ቀን የተቀመጡ ቅጾች — 'ክፈት / አስተካክል' በመንካት ከላይ ቅጹን ያስተካክሉ"
        )
    }
    if (visibleMerchantSheets.isEmpty()) {
        item {
            EmptyStateCard(
                icon = Icons.Filled.FolderOpen,
                title = "ገና የተቀመጠ ባለ 2 ቀን ቅጽ የለም",
                message = "ከላይ የነጋዴ መረጃዎችንና ቀናትን ሞልተው 'ቅጹን አስቀምጥ' ሲጫኑ ቅጹ እዚህ በቋሚነት ይቀመጣል።"
            )
        }
    } else {
        items(visibleMerchantSheets, key = { it.id }) { sheet ->
            val isLoaded = sheet.id == state.activeSheetId
            val sheetD1Count = merchantLogs.count { it.reportDate.trim() == sheet.dateOne.trim() }
            val sheetD2Count = merchantLogs.count { it.reportDate.trim() == sheet.dateTwo.trim() && sheet.dateTwo.trim() != sheet.dateOne.trim() }
            Surface(
                onClick = { state.loadSavedSheet(sheet, scrollToEditor = true) },
                shape = RoundedCornerShape(14.dp),
                color = if (isLoaded) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    width = if (isLoaded) 1.5.dp else 1.dp,
                    color = if (isLoaded) ComplianceEmerald else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("saved_merchant_sheet_${sheet.id}")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(12.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = sheet.sheetTitle.ifBlank { "${sheet.dateOne} – ${sheet.dateTwo}" },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            if (isLoaded) {
                                StatusPill("ክፍት", ComplianceEmerald.copy(alpha = 0.2f), ComplianceEmerald)
                            }
                        }
                        Text(
                            text = "ቀን 1: ${sheet.dateOne} ($sheetD1Count ነጋዴ) • ቀን 2: ${sheet.dateTwo} ($sheetD2Count ነጋዴ)",
                            style = MaterialTheme.typography.bodySmall,
                            color = AuditSapphire
                        )
                        Text(
                            text = "ያስቀመጠው: ${sheet.savedByName.ifBlank { "ኦዲተር" }}" +
                                if (sheet.notes.isNotBlank()) " • ${sheet.notes.take(60)}" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { state.loadSavedSheet(sheet, scrollToEditor = true) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("open_merchant_sheet_${sheet.id}")
                        ) {
                            Icon(
                                imageVector = if (canFillAndEdit) Icons.Filled.Edit else Icons.Filled.FolderOpen,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (canFillAndEdit) "ክፈት / አስተካክል" else "ክፈት")
                        }
                        if (isOwner) {
                            IconButton(
                                onClick = { state.deletingSheet = sheet },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("delete_merchant_sheet_${sheet.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Delete,
                                    contentDescription = "የተቀመጠ ቅጽ ሰርዝ",
                                    tint = AlertCrimson
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Dedicated Dube (ዱቤ) Payment Confirmation Place (በእለቱ በነጋዴ የተወሰዱ የዳቦ ዱቤዎችን መከፈሉን ማረጋገጫ ቦታ)
    if (unpaidAll.isNotEmpty() || settledAllLogs.isNotEmpty()) {
        item {
            SectionHeader(
                title = "በዕለቱ በነጋዴ የተወሰዱ የዳቦ ዱቤዎች ክፍያ ማረጋገጫ (${unpaidAll.size} ቀሪ)",
                subtitle = if (unpaidAll.isNotEmpty()) {
                    "ጠቅላላ ያልተከፈለ ዱቤ: ${MediaAndExportUtils.formatBirr(unpaidAll.sumOf { it.unpaidCreditToday })}"
                } else {
                    "የዕለቱ ዱቤዎች በሙሉ ተከፍለው ተረጋግጠዋል"
                }
            )
        }
        items(unpaidAll, key = { "unpaid_${it.id}" }) { log ->
            val priceVal = parseMerchantBreadPriceBirr(log)
            PortalCard(accentColor = AlertCrimson) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${log.merchantName} (ባለ ${formatPriceNumber(priceVal)} ብር)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "ቀን: ${log.reportDate} • ዳቦ: ${log.breadCount} • ያልተከፈለ ዱቤ: ${MediaAndExportUtils.formatBirr(log.unpaidCreditToday)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = AlertCrimson
                        )
                    }
                    if (canFillAndEdit) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Button(
                                onClick = { state.settleTarget = log },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("settle_dube_${log.id}")
                            ) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("መከፈሉን አረጋግጥ")
                            }
                            if (isOwner) {
                                IconButton(
                                    onClick = { state.deletingMerchantLog = log },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("delete_merchant_${log.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = "የነጋዴ መዝገብ ሰርዝ",
                                        tint = AlertCrimson
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        if (settledAllLogs.isNotEmpty()) {
            item {
                PortalCard(accentColor = ComplianceEmerald) {
                    Text(
                        text = "ክፍያቸው የተረጋገጠ የዕለቱ መዝገቦች (${settledAllLogs.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = ComplianceEmerald
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    settledAllLogs.forEach { log ->
                        val priceVal = parseMerchantBreadPriceBirr(log)
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                        ) {
                            Text(
                                text = "${log.merchantName} • ${log.reportDate} • ባለ ${formatPriceNumber(priceVal)} ብር (${log.breadCount})",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            StatusPill(
                                text = "ተከፍሏል",
                                containerColor = ComplianceEmerald.copy(alpha = 0.16f),
                                contentColor = ComplianceEmerald
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MerchantDubeConfirmCell(
    log: BreadMerchantLog?,
    canFillAndEdit: Boolean,
    width: Dp,
    backgroundColor: Color,
    tagPrefix: String,
    onConfirm: (BreadMerchantLog) -> Unit
) {
    if (log == null) {
        PaperTableDataCell("", width, backgroundColor = backgroundColor)
        return
    }
    val hasUnpaid = !log.settled && log.unpaidCreditToday > 0.0
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .width(width)
            .height(38.dp)
            .background(backgroundColor)
            .border(0.6.dp, MaterialTheme.colorScheme.outlineVariant)
            .then(
                if (hasUnpaid && canFillAndEdit) {
                    Modifier
                        .clickable { onConfirm(log) }
                        .testTag("${tagPrefix}_${log.id}")
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 4.dp)
    ) {
        if (hasUnpaid) {
            Surface(
                color = if (canFillAndEdit) ComplianceEmerald.copy(alpha = 0.15f) else AlertCrimson.copy(alpha = 0.12f),
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(0.75.dp, if (canFillAndEdit) ComplianceEmerald else AlertCrimson)
            ) {
                Text(
                    text = if (canFillAndEdit) "አረጋግጥ" else "ቀሪ",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (canFillAndEdit) ComplianceEmerald else AlertCrimson,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }
        } else {
            Text(
                text = "ተከፍሏል",
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = ComplianceEmerald
            )
        }
    }
}

@Composable
fun BreadMerchantDubeDialogs(
    state: BreadMerchantDubeState,
    isOwner: Boolean,
    dailyReports: List<BreadDailyReport>,
    onAddMerchantLog: (BreadMerchantLog) -> Unit,
    onUpdateMerchantLog: (logId: String, log: BreadMerchantLog) -> Unit,
    onDeleteMerchantLog: (logId: String) -> Unit,
    onSettleMerchantDube: (logId: String, collected: Double) -> Unit,
    onDeleteMerchantSheet: (sheetId: String) -> Unit
) {
    val dateOne = state.dateOne
    val dateTwo = state.dateTwo

    if (state.showAddDialog) {
        val currentEditing = state.editingMerchantLog
        val initialPrice = currentEditing?.let { parseMerchantBreadPriceBirr(it) }
            ?.takeIf { it > 0.0 }
            ?.let { formatPriceNumber(it) }
            ?: state.dialogPresetPriceBirr.ifBlank { "10" }

        val initialWeekFromLog = currentEditing?.dailyReportId
            ?.takeIf { it.startsWith("week_") }
            ?.removePrefix("week_")
            ?: currentEditing?.dailyReportId
                ?.let { id -> dailyReports.firstOrNull { it.id == id }?.weekNumber?.toString() }
            ?: state.weekNumber

        var merchant by remember(currentEditing, state.dialogPresetMerchant) { mutableStateOf(currentEditing?.merchantName ?: state.dialogPresetMerchant) }
        var priceBirrText by remember(currentEditing, state.dialogPresetPriceBirr) { mutableStateOf(initialPrice) }
        var date by remember(currentEditing, state.dialogPresetDate) { mutableStateOf(currentEditing?.reportDate ?: state.dialogPresetDate.ifBlank { dateOne }) }
        var dialogWeek by remember(currentEditing, state.weekNumber) { mutableStateOf(initialWeekFromLog) }
        var count by remember(currentEditing) { mutableStateOf(currentEditing?.breadCount?.takeIf { it > 0L }?.toString() ?: "") }
        var birr by remember(currentEditing) { mutableStateOf(currentEditing?.breadBirr?.takeIf { it > 0.0 }?.let { formatPriceNumber(it) } ?: "") }
        var birrManuallyEdited by remember(currentEditing) { mutableStateOf(currentEditing != null && currentEditing.breadBirr > 0.0) }
        var unpaidToday by remember(currentEditing) { mutableStateOf(currentEditing?.unpaidCreditToday?.takeIf { it > 0.0 }?.let { formatPriceNumber(it) } ?: "") }
        var yesterdayCollected by remember(currentEditing) { mutableStateOf(currentEditing?.yesterdayCreditCollected?.takeIf { it > 0.0 }?.let { formatPriceNumber(it) } ?: "") }
        var creditConfirmedPaid by remember(currentEditing) {
            mutableStateOf(currentEditing?.let { it.settled && it.unpaidCreditToday <= 0.0 } ?: false)
        }

        fun recalcBirrIfNeeded(qtyStr: String, priceStr: String) {
            if (!birrManuallyEdited) {
                val q = qtyStr.toLongOrNull() ?: 0L
                val p = priceStr.toDoubleOrNull() ?: 0.0
                birr = if (q > 0L && p > 0.0) formatPriceNumber(q * p) else ""
            }
        }

        AlertDialog(
            onDismissRequest = {
                state.showAddDialog = false
                state.editingMerchantLog = null
            },
            title = {
                Text(if (currentEditing != null) "የነጋዴ መዝገብ" else "የነጋዴ ዳቦ እና ዱቤ መዝገብ")
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = date.trim() == dateOne.trim(),
                            onClick = { date = dateOne.trim() },
                            label = { Text("ቀን 1 ($dateOne)", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = date.trim() == dateTwo.trim(),
                            onClick = { date = dateTwo.trim() },
                            label = { Text("ቀን 2 ($dateTwo)", fontSize = 11.sp) }
                        )
                    }
                    OutlinedTextField(
                        value = merchant,
                        onValueChange = { merchant = it },
                        label = { Text("የነጋዴ ስም *") },
                        singleLine = true,
                        modifier = Modifier.testTag("merchant_dialog_name_input")
                    )

                    Text(
                        text = "የዳቦ ዋጋ በብር *",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(OFFICIAL_BREAD_PRICE_TIERS) { tier ->
                            val tierStr = tier.toString()
                            FilterChip(
                                selected = priceBirrText.toDoubleOrNull() == tier.toDouble(),
                                onClick = {
                                    priceBirrText = tierStr
                                    recalcBirrIfNeeded(count, tierStr)
                                },
                                label = { Text("ባለ $tier ብር", fontSize = 11.sp) },
                                modifier = Modifier.testTag("merchant_price_chip_$tier")
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = priceBirrText,
                            onValueChange = { raw ->
                                val filtered = filterDecimalInput(raw)
                                priceBirrText = filtered
                                recalcBirrIfNeeded(count, filtered)
                            },
                            label = { Text("የዳቦ ዋጋ በብር") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("merchant_dialog_price_input")
                        )
                        OutlinedTextField(
                            value = date,
                            onValueChange = { date = it },
                            label = { Text("የዕለቱ ቀን *") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1.1f)
                                .testTag("merchant_dialog_date_input")
                        )
                        OutlinedTextField(
                            value = dialogWeek,
                            onValueChange = { dialogWeek = it.filter(Char::isDigit).take(2) },
                            label = { Text("ሳምንት") },
                            placeholder = { Text("1") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(0.65f)
                                .testTag("merchant_dialog_week_input")
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = count,
                            onValueChange = { raw ->
                                val digits = raw.filter(Char::isDigit)
                                count = digits
                                recalcBirrIfNeeded(digits, priceBirrText)
                            },
                            label = { Text("የዳቦ ብዛት") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("merchant_dialog_count_input")
                        )
                        OutlinedTextField(
                            value = birr,
                            onValueChange = { raw ->
                                val filtered = filterDecimalInput(raw)
                                birr = filtered
                                birrManuallyEdited = filtered.isNotEmpty()
                            },
                            label = { Text("ዳቦ በብር") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("merchant_dialog_birr_input")
                        )
                    }
                    OutlinedTextField(
                        value = unpaidToday,
                        onValueChange = { raw ->
                            val filtered = filterDecimalInput(raw)
                            unpaidToday = filtered
                            if ((filtered.toDoubleOrNull() ?: 0.0) > 0.0) {
                                creditConfirmedPaid = false
                            }
                        },
                        enabled = !creditConfirmedPaid,
                        label = { Text("የዛሬ ያልተከፈለ ዱቤ ብር") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.testTag("merchant_dialog_unpaid_input")
                    )
                    OutlinedTextField(
                        value = yesterdayCollected,
                        onValueChange = { yesterdayCollected = filterDecimalInput(it) },
                        label = { Text("የትላንት ዱቤ ገቢ ብር") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.testTag("merchant_dialog_yest_input")
                    )

                    Surface(
                        color = if (creditConfirmedPaid) ComplianceEmerald.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                creditConfirmedPaid = !creditConfirmedPaid
                                if (creditConfirmedPaid) unpaidToday = ""
                            }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Checkbox(
                                checked = creditConfirmedPaid,
                                onCheckedChange = { checked ->
                                    creditConfirmedPaid = checked
                                    if (checked) unpaidToday = ""
                                },
                                modifier = Modifier.testTag("merchant_dialog_paid_checkbox")
                            )
                            Text(
                                text = "በዕለቱ የተወሰደ የዳቦ ዱቤ መከፈሉ ተረጋግጧል",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (creditConfirmedPaid) ComplianceEmerald else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    if (currentEditing != null && isOwner) {
                        OutlinedButton(
                            onClick = {
                                state.showAddDialog = false
                                state.editingMerchantLog = null
                                state.deletingMerchantLog = currentEditing
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dialog_delete_merchant_${currentEditing.id}")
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
                        val qtyVal = count.toLongOrNull() ?: 0L
                        val unitPrice = priceBirrText.toDoubleOrNull()?.takeIf { it > 0.0 } ?: 10.0
                        val birrVal = birr.toDoubleOrNull() ?: (qtyVal.toDouble() * unitPrice)
                        val unpaidVal = if (creditConfirmedPaid) 0.0 else (unpaidToday.toDoubleOrNull() ?: 0.0)
                        val isSettled = creditConfirmedPaid || unpaidVal <= 0.0
                        val explicitWeek = dialogWeek.toLongOrNull()?.takeIf { it in 1L..20L }
                        val matchedDaily = dailyReports.firstOrNull { dr ->
                            dr.reportDate.trim() == date.trim() &&
                                (explicitWeek == null || dr.weekNumber == explicitWeek)
                        } ?: dailyReports.firstOrNull { it.reportDate.trim() == date.trim() }
                        val resolvedDailyReportId = when {
                            matchedDaily != null -> matchedDaily.id
                            explicitWeek != null -> "week_$explicitWeek"
                            !currentEditing?.dailyReportId.isNullOrBlank() -> currentEditing.dailyReportId
                            else -> "standalone"
                        }
                        val payload = BreadMerchantLog(
                            id = currentEditing?.id.orEmpty(),
                            dailyReportId = resolvedDailyReportId,
                            reportDate = date.trim(),
                            merchantName = merchant.trim(),
                            grade = formatMerchantPriceStorage(unitPrice),
                            breadCount = qtyVal,
                            breadBirr = birrVal,
                            unpaidCreditToday = unpaidVal,
                            yesterdayCreditCollected = yesterdayCollected.toDoubleOrNull() ?: 0.0,
                            settled = isSettled
                        )
                        if (currentEditing != null) {
                            onUpdateMerchantLog(currentEditing.id, payload)
                        } else {
                            onAddMerchantLog(payload)
                        }
                        state.showAddDialog = false
                        state.editingMerchantLog = null
                    },
                    enabled = merchant.isNotBlank() && date.isNotBlank() && (priceBirrText.toDoubleOrNull() ?: 0.0) > 0.0,
                    modifier = Modifier.testTag("merchant_dialog_save_btn")
                ) { Text(if (currentEditing != null) "ለውጥ አስቀምጥ" else "መዝግብ") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        state.showAddDialog = false
                        state.editingMerchantLog = null
                    }
                ) { Text("ይቅር") }
            }
        )
    }

    state.settleTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { state.settleTarget = null },
            title = { Text("የዳቦ ዱቤ ክፍያ ማረጋገጫ") },
            text = {
                Text(
                    "የነጋዴ ${target.merchantName} (${target.reportDate}) ያልተከፈለ ዱቤ ${MediaAndExportUtils.formatBirr(target.unpaidCreditToday)} እንደተከፈለ ያረጋግጡ?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSettleMerchantDube(target.id, target.unpaidCreditToday)
                        state.settleTarget = null
                    },
                    modifier = Modifier.testTag("confirm_settle_dube_btn")
                ) { Text("ተከፍሏል አረጋግጥ") }
            },
            dismissButton = { TextButton(onClick = { state.settleTarget = null }) { Text("ይቅር") } }
        )
    }

    if (isOwner) {
        state.deletingMerchantLog?.let { target ->
            AlertDialog(
                onDismissRequest = { state.deletingMerchantLog = null },
                title = { Text("የነጋዴ መዝገብ ይሰረዝ?") },
                text = {
                    Text("የ${target.merchantName} (${target.reportDate}) መዝገብ በቋሚነት ይሰረዛል።")
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onDeleteMerchantLog(target.id)
                            state.deletingMerchantLog = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson),
                        modifier = Modifier.testTag("confirm_delete_merchant_log_btn")
                    ) { Text("ሰርዝ") }
                },
                dismissButton = {
                    TextButton(onClick = { state.deletingMerchantLog = null }) { Text("ይቅር") }
                }
            )
        }

        state.deletingSheet?.let { target ->
            AlertDialog(
                onDismissRequest = { state.deletingSheet = null },
                title = { Text("የተቀመጠው ቅጽ ይሰረዝ?") },
                text = {
                    Text("\"${target.sheetTitle}\" (${target.dateOne} – ${target.dateTwo}) በቋሚነት ይሰረዛል።")
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (state.activeSheetId == target.id) state.activeSheetId = ""
                            onDeleteMerchantSheet(target.id)
                            state.deletingSheet = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson),
                        modifier = Modifier.testTag("confirm_delete_merchant_sheet_btn")
                    ) { Text("ሰርዝ") }
                },
                dismissButton = {
                    TextButton(onClick = { state.deletingSheet = null }) { Text("ይቅር") }
                }
            )
        }
    }
}

private data class MerchantDualRow(
    val merchantName: String,
    val priceBirr: Double,
    val day1: BreadMerchantLog?,
    val day2: BreadMerchantLog?
)
