package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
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
import com.example.ui.theme.HeritageGold
import com.example.utils.MediaAndExportUtils

/**
 * Official Form 1: የነጋዴዎች ዳቦ እና ዱቤ መከታተያ ሠንጠረዥ (Side-by-Side 2-Date Sheet)
 * Supports multi-day continuous recording & persistent cloud storage (`bread_merchant_sheets`):
 * - Auditors, Admins, and Owner can fill, edit, and SAVE the working 2-day sheet so the form
 *   stays stored across multiple days and can be resumed anytime.
 * - Direct Day 1 vs Day 2 cell tapping makes adding/updating multi-day merchant logs effortless.
 * - Delete of recorded logs or saved sheets remains strictly Owner-only.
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
    var dialogPresetGrade by mutableStateOf("ደረጃ 1")
    var settleTarget by mutableStateOf<BreadMerchantLog?>(null)

    fun loadSavedSheet(sheet: BreadMerchantSheet, scrollToEditor: Boolean = false) {
        activeSheetId = sheet.id
        sheetTitle = sheet.sheetTitle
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

    val distinctDates = remember(merchantLogs) {
        merchantLogs.map { it.reportDate.trim() }.filter { it.isNotBlank() }.distinct().sorted()
    }
    var initializedFromCloud by remember { mutableStateOf(false) }
    LaunchedEffect(merchantSheets, distinctDates) {
        if (!initializedFromCloud) {
            val latestSheet = merchantSheets.firstOrNull()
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
    onSyncWithDailyDate: (() -> String)? = null
) {
    val context = state.context
    val distinctDates = merchantLogs.map { it.reportDate.trim() }.filter { it.isNotBlank() }.distinct().sorted()
    val dateOne = state.dateOne
    val dateTwo = state.dateTwo
    val day1Logs = merchantLogs.filter { it.reportDate.trim() == dateOne.trim() }
    val day2Logs = merchantLogs.filter { it.reportDate.trim() == dateTwo.trim() && dateTwo.trim() != dateOne.trim() }

    val merchantRows = (day1Logs + day2Logs)
        .groupBy { it.merchantName.trim() to it.grade.trim() }
        .entries
        .map { (key, logs) ->
            val d1 = logs.firstOrNull { it.reportDate.trim() == dateOne.trim() }
            val d2 = logs.firstOrNull { it.reportDate.trim() == dateTwo.trim() && dateTwo.trim() != dateOne.trim() }
            MerchantDualRow(
                merchantName = key.first,
                grade = key.second,
                day1 = d1,
                day2 = d2
            )
        }

    val totalDisplayRows = if (state.showAll36Rows) maxOf(36, merchantRows.size) else maxOf(10, merchantRows.size)

    val autoD1SoldBread = day1Logs.sumOf { it.breadCount }
    val autoD1SoldBirr = day1Logs.sumOf { it.breadBirr }
    val autoD1RemainingBirr = day1Logs.sumOf { if (it.settled) 0.0 else it.unpaidCreditToday }
    val autoD1NetIncomeBirr = (autoD1SoldBirr - autoD1RemainingBirr).coerceAtLeast(0.0) + day1Logs.sumOf { it.yesterdayCreditCollected }

    val autoD2SoldBread = day2Logs.sumOf { it.breadCount }
    val autoD2SoldBirr = day2Logs.sumOf { it.breadBirr }
    val autoD2RemainingBirr = day2Logs.sumOf { if (it.settled) 0.0 else it.unpaidCreditToday }
    val autoD2NetIncomeBirr = (autoD2SoldBirr - autoD2RemainingBirr).coerceAtLeast(0.0) + day2Logs.sumOf { it.yesterdayCreditCollected }

    val d1SoldBread = state.d1SoldBreadOverride?.toLongOrNull() ?: autoD1SoldBread
    val d1SoldBirr = state.d1SoldBirrOverride?.toDoubleOrNull() ?: autoD1SoldBirr
    val d1RemainingBirr = state.d1RemainingOverride?.toDoubleOrNull() ?: autoD1RemainingBirr
    val d1NetIncomeBirr = state.d1NetIncomeOverride?.toDoubleOrNull() ?: autoD1NetIncomeBirr

    val d2SoldBread = state.d2SoldBreadOverride?.toLongOrNull() ?: autoD2SoldBread
    val d2SoldBirr = state.d2SoldBirrOverride?.toDoubleOrNull() ?: autoD2SoldBirr
    val d2RemainingBirr = state.d2RemainingOverride?.toDoubleOrNull() ?: autoD2RemainingBirr
    val d2NetIncomeBirr = state.d2NetIncomeOverride?.toDoubleOrNull() ?: autoD2NetIncomeBirr

    val d1SoldBreadText = state.d1SoldBreadOverride ?: if (autoD1SoldBread > 0L) autoD1SoldBread.toString() else ""
    val d2SoldBreadText = state.d2SoldBreadOverride ?: if (autoD2SoldBread > 0L) autoD2SoldBread.toString() else ""
    val d1SoldBirrText = state.d1SoldBirrOverride ?: if (autoD1SoldBirr > 0.0) formatPriceNumber(autoD1SoldBirr) else ""
    val d2SoldBirrText = state.d2SoldBirrOverride ?: if (autoD2SoldBirr > 0.0) formatPriceNumber(autoD2SoldBirr) else ""
    val d1RemainingText = state.d1RemainingOverride ?: if (autoD1RemainingBirr > 0.0) formatPriceNumber(autoD1RemainingBirr) else ""
    val d2RemainingText = state.d2RemainingOverride ?: if (autoD2RemainingBirr > 0.0) formatPriceNumber(autoD2RemainingBirr) else ""
    val d1NetIncomeText = state.d1NetIncomeOverride ?: if (autoD1NetIncomeBirr > 0.0) formatPriceNumber(autoD1NetIncomeBirr) else ""
    val d2NetIncomeText = state.d2NetIncomeOverride ?: if (autoD2NetIncomeBirr > 0.0) formatPriceNumber(autoD2NetIncomeBirr) else ""

    val activeCloudSheet = merchantSheets.firstOrNull { it.id == state.activeSheetId }
    val hasUnsavedSheetChanges = if (activeCloudSheet == null) {
        true
    } else {
        val effectiveTitle = state.sheetTitle.trim().ifBlank { "${dateOne.trim()} – ${dateTwo.trim()}" }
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

    val unpaidAll = merchantLogs.filter { !it.settled && it.unpaidCreditToday > 0.0 }
    val activeSheetLogs = day1Logs + day2Logs

    item {
        OfficialBreadPaperCard(
            fiscalYear = settings.fiscalYear,
            documentTitle = "ክፍል 2፡ የነጋዴዎች ዳቦ እና ዱቤ መከታተያ ሠንጠረዥ"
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
                    text = if (activeCloudSheet != null && !hasUnsavedSheetChanges) "ተቀምጧል ✓" else "ለውጥ አስቀምጥ",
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
                    },
                    modifier = Modifier.fillMaxWidth()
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
                            val effectiveTitle = state.sheetTitle.trim().ifBlank { "${dateOne.trim()} – ${dateTwo.trim()}" }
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
                            state.dialogPresetGrade = "ደረጃ 1"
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
                    label = { Text(if (state.showAll36Rows) "36 ረድፎች ✓" else "ሙሉ 36 ረድፍ") },
                    modifier = Modifier.testTag("form1_toggle_36_rows")
                )

                val buildMerchantSections = {
                    listOf(
                        "የነጋዴዎች ዳቦና ዱቤ ዝርዝር (ቀን 1፡ $dateOne | ቀን 2፡ $dateTwo)" to (
                            listOf("ተ.ቁ | የነጋዴ ስም | ደረጃ | ቀን 1 ብዛት | ቀን 1 ብር | ቀን 1 ዱቤ | ቀን 2 ብዛት | ቀን 2 ብር | ቀን 2 ዱቤ") +
                                merchantRows.mapIndexed { i, r ->
                                    "${i + 1} | ${r.merchantName} | ${r.grade.ifBlank { "—" }} | ${r.day1?.breadCount ?: 0} | ${r.day1?.breadBirr ?: 0.0} | ${r.day1?.unpaidCreditToday ?: 0.0} | ${r.day2?.breadCount ?: 0} | ${r.day2?.breadBirr ?: 0.0} | ${r.day2?.unpaidCreditToday ?: 0.0}"
                                }
                            ),
                        "ማጠቃለያ ረድፎች" to listOf(
                            "የተሸጠ ዳቦ — ቀን 1፡ $d1SoldBread | ቀን 2፡ $d2SoldBread",
                            "ጠቅላላ የተሸጠ ዳቦ በብር — ቀን 1፡ ${MediaAndExportUtils.formatBirr(d1SoldBirr)} | ቀን 2፡ ${MediaAndExportUtils.formatBirr(d2SoldBirr)}",
                            "ጠቅላላ ቀሪ በብር — ቀን 1፡ ${MediaAndExportUtils.formatBirr(d1RemainingBirr)} | ቀን 2፡ ${MediaAndExportUtils.formatBirr(d2RemainingBirr)}",
                            "ጠቅላላ ገቢ ብር — ቀን 1፡ ${MediaAndExportUtils.formatBirr(d1NetIncomeBirr)} | ቀን 2፡ ${MediaAndExportUtils.formatBirr(d2NetIncomeBirr)}"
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
                            headers = listOf("ተ.ቁ", "የነጋዴ ስም", "ደረጃ", "ቀን", "የዳቦ ብዛት", "የዳቦ ብር", "የዛሬ ዱቤ", "የትላንት ዱቤ ገቢ", "ተከፍሏል"),
                            rows = merchantLogs.mapIndexed { idx, m ->
                                listOf(
                                    (idx + 1).toString(),
                                    m.merchantName,
                                    m.grade,
                                    m.reportDate,
                                    m.breadCount.toString(),
                                    m.breadBirr.toString(),
                                    m.unpaidCreditToday.toString(),
                                    m.yesterdayCreditCollected.toString(),
                                    if (m.settled) "አዎ" else "አይ"
                                )
                            },
                            shareTitle = "የነጋዴ ዱቤ ቅጽ",
                            reportTitle = "የነጋዴ ዱቤ ቅጽ ($dateOne - $dateTwo)",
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

                // EXACT 11-COLUMN DUAL-DATE OFFICIAL TABLE (+ Owner delete column for each added merchant)
                val colNo = 42.dp
                val colName = 128.dp
                val colGrade = 66.dp
                val colQty = 68.dp
                val colBirr = 76.dp
                val colUnpaid = 88.dp
                val colYest = 88.dp
                val colDelete = 52.dp
                val dayGroupWidth = colQty + colBirr + colUnpaid + colYest

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .border(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    // Top Merged Date Band: [blank over 3 cols] | [ቀን ____] | [ቀን ____] | [ሰርዝ?]
                    Row {
                        PaperTableHeaderCell(
                            text = "የነጋዴ መረጃ",
                            width = colNo + colName + colGrade,
                            height = 34.dp,
                            backgroundColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                        PaperTableHeaderCell(
                            text = "ቀን 1: $dateOne",
                            width = dayGroupWidth,
                            height = 34.dp,
                            backgroundColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
                        )
                        PaperTableHeaderCell(
                            text = "ቀን 2: $dateTwo",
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

                    // Exact 11 Column Headers
                    Row {
                        PaperTableHeaderCell("ተ.ቁ", colNo, height = 54.dp)
                        PaperTableHeaderCell("የነጋዴ ስም", colName, height = 54.dp)
                        PaperTableHeaderCell("ደረጃ", colGrade, height = 54.dp)
                        // Day 1 Columns
                        PaperTableHeaderCell("የዳቦ ብዛት", colQty, height = 54.dp)
                        PaperTableHeaderCell("ዳቦ በብር", colBirr, height = 54.dp)
                        PaperTableHeaderCell("የዛሬ ያልተከፈለ ዱቤ ብር", colUnpaid, height = 54.dp)
                        PaperTableHeaderCell("የትላንት ዱቤ ገቢ ብር", colYest, height = 54.dp)
                        // Day 2 Columns
                        PaperTableHeaderCell("የዳቦ ብዛት", colQty, height = 54.dp)
                        PaperTableHeaderCell("ዳቦ በብር", colBirr, height = 54.dp)
                        PaperTableHeaderCell("የዛሬ ያልተከፈለ ዱቤ ብር", colUnpaid, height = 54.dp)
                        PaperTableHeaderCell("የትላንት ዱቤ ገቢ ብር", colYest, height = 54.dp)
                        if (isOwner) {
                            PaperTableHeaderCell("ሰርዝ", colDelete, height = 54.dp)
                        }
                    }

                    // Numbered Rows 1..N (up to 36+ matching the official sheet)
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
                                state.dialogPresetGrade = (existingLog?.grade ?: entry.grade).ifBlank { "ደረጃ 1" }
                                state.dialogPresetDate = existingLog?.reportDate ?: targetDate
                                state.showAddDialog = true
                            } else {
                                state.editingMerchantLog = null
                                state.dialogPresetMerchant = ""
                                state.dialogPresetGrade = "ደረጃ 1"
                                state.dialogPresetDate = targetDate
                                state.showAddDialog = true
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // Merchant Info Block -> taps open Day 1 (or add new merchant)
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
                                PaperTableDataCell(entry?.grade ?: "", colGrade, backgroundColor = rowBg)
                            }

                            // Day 1 Block -> directly opens/edits Day 1 record
                            Row(
                                modifier = if (canFillAndEdit) Modifier.clickable { openForDay(1) } else Modifier
                            ) {
                                val d1 = entry?.day1
                                val d1Debt = d1 != null && !d1.settled && d1.unpaidCreditToday > 0.0
                                PaperTableDataCell(d1?.let { formatTableCount(it.breadCount) } ?: "", colQty, backgroundColor = rowBg)
                                PaperTableDataCell(d1?.let { formatTableNumber(it.breadBirr) } ?: "", colBirr, backgroundColor = rowBg)
                                PaperTableDataCell(
                                    text = d1?.let { formatTableNumber(if (it.settled) 0.0 else it.unpaidCreditToday) } ?: "",
                                    width = colUnpaid,
                                    backgroundColor = rowBg,
                                    textColor = if (d1Debt) AlertCrimson else MaterialTheme.colorScheme.onSurface
                                )
                                PaperTableDataCell(d1?.let { formatTableNumber(it.yesterdayCreditCollected) } ?: "", colYest, backgroundColor = rowBg)
                            }

                            // Day 2 Block -> directly opens/edits Day 2 record for the same merchant!
                            Row(
                                modifier = if (canFillAndEdit) Modifier.clickable { openForDay(2) } else Modifier
                            ) {
                                val d2 = entry?.day2
                                val d2Debt = d2 != null && !d2.settled && d2.unpaidCreditToday > 0.0
                                PaperTableDataCell(d2?.let { formatTableCount(it.breadCount) } ?: "", colQty, backgroundColor = rowBg)
                                PaperTableDataCell(d2?.let { formatTableNumber(it.breadBirr) } ?: "", colBirr, backgroundColor = rowBg)
                                PaperTableDataCell(
                                    text = d2?.let { formatTableNumber(if (it.settled) 0.0 else it.unpaidCreditToday) } ?: "",
                                    width = colUnpaid,
                                    backgroundColor = rowBg,
                                    textColor = if (d2Debt) AlertCrimson else MaterialTheme.colorScheme.onSurface
                                )
                                PaperTableDataCell(d2?.let { formatTableNumber(it.yesterdayCreditCollected) } ?: "", colYest, backgroundColor = rowBg)
                            }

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

                    // EXACT SUMMARY FOOTER ROWS 37–40 (Auto-calculated AND persistently savable to Firestore)
                    val summaryBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                    val summaryLabelWidth = colName + colGrade
                    val summaryRowHeight = 48.dp

                    // Row 37: የተሸጠ ዳቦ
                    Row {
                        PaperTableDataCell("37", colNo, height = summaryRowHeight, bold = true, backgroundColor = summaryBg)
                        PaperTableDataCell("የተሸጠ ዳቦ", summaryLabelWidth, height = summaryRowHeight, bold = true, textAlign = TextAlign.Start, backgroundColor = summaryBg)
                        EditableTableNumericCell(
                            value = d1SoldBreadText,
                            onValueChange = { state.d1SoldBreadOverride = it.ifEmpty { null } },
                            width = dayGroupWidth,
                            height = summaryRowHeight,
                            decimal = false,
                            bold = true,
                            backgroundColor = summaryBg,
                            enabled = canFillAndEdit,
                            tag = "form1_row37_d1"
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
                            tag = "form1_row37_d2"
                        )
                    }
                    // Row 38: ጠቅላላ የተሸጠ ዳቦ በብር
                    Row {
                        PaperTableDataCell("38", colNo, height = summaryRowHeight, bold = true, backgroundColor = summaryBg)
                        PaperTableDataCell("ጠቅላላ የተሸጠ ዳቦ በብር", summaryLabelWidth, height = summaryRowHeight, bold = true, textAlign = TextAlign.Start, backgroundColor = summaryBg)
                        EditableTableNumericCell(
                            value = d1SoldBirrText,
                            onValueChange = { state.d1SoldBirrOverride = it.ifEmpty { null } },
                            width = dayGroupWidth,
                            height = summaryRowHeight,
                            decimal = true,
                            bold = true,
                            backgroundColor = summaryBg,
                            enabled = canFillAndEdit,
                            tag = "form1_row38_d1"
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
                            tag = "form1_row38_d2"
                        )
                    }
                    // Row 39: ጠቅላላ ቀሪ በብር
                    Row {
                        PaperTableDataCell("39", colNo, height = summaryRowHeight, bold = true, backgroundColor = summaryBg)
                        PaperTableDataCell("ጠቅላላ ቀሪ በብር", summaryLabelWidth, height = summaryRowHeight, bold = true, textAlign = TextAlign.Start, backgroundColor = summaryBg)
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
                            tag = "form1_row39_d1"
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
                            tag = "form1_row39_d2"
                        )
                    }
                    // Row 40: ጠቅላላ ገቢ ብር
                    Row {
                        PaperTableDataCell("40", colNo, height = summaryRowHeight, bold = true, backgroundColor = summaryBg)
                        PaperTableDataCell("ጠቅላላ ገቢ ብር", summaryLabelWidth, height = summaryRowHeight, bold = true, textAlign = TextAlign.Start, backgroundColor = summaryBg)
                        EditableTableNumericCell(
                            value = d1NetIncomeText,
                            onValueChange = { state.d1NetIncomeOverride = it.ifEmpty { null } },
                            width = dayGroupWidth,
                            height = summaryRowHeight,
                            decimal = true,
                            bold = true,
                            backgroundColor = summaryBg,
                            textColor = ComplianceEmerald,
                            enabled = canFillAndEdit,
                            tag = "form1_row40_d1"
                        )
                        EditableTableNumericCell(
                            value = d2NetIncomeText,
                            onValueChange = { state.d2NetIncomeOverride = it.ifEmpty { null } },
                            width = dayGroupWidth,
                            height = summaryRowHeight,
                            decimal = true,
                            bold = true,
                            backgroundColor = summaryBg,
                            textColor = ComplianceEmerald,
                            enabled = canFillAndEdit,
                            tag = "form1_row40_d2"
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
                        "ማስታወሻ፡ የቀን 1 ወይም የቀን 2 ረድፍ በመንካት መሙላትና ማስተካከል ይችላሉ፤ 'ቅጹን አስቀምጥ' ሲጫኑ ቅጹ በቋሚነት ይቀመጣል (መሰረዝ ለኃላፊ ብቻ)።"
                    } else if (canFillAndEdit) {
                        "ማስታወሻ፡ የቀን 1 ወይም የቀን 2 ረድፍ በመንካት መሙላትና ማስተካከል ይችላሉ፤ 'ቅጹን አስቀምጥ' ሲጫኑ ቅጹ ለቀጣይ ቀናት በቋሚነት ይቀመጣል።"
                    } else {
                        "ንባብ ብቻ"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // All Added Merchants for Active Dates (Easy Edit & Owner Delete for every added merchant!)
        if (activeSheetLogs.isNotEmpty() && (canFillAndEdit || isOwner)) {
            item {
                SectionHeader(
                    title = "በዚህ ቅጽ የተመዘገቡ ነጋዴዎች (${activeSheetLogs.size})",
                    subtitle = "እያንዳንዱን ነጋዴ ማስተካከል ወይም (ኃላፊ) መሰረዝ ይችላሉ"
                )
            }
            items(activeSheetLogs, key = { "active_log_${it.id}" }) { log ->
                PortalCard(accentColor = if (!log.settled && log.unpaidCreditToday > 0.0) AlertCrimson else ComplianceEmerald) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${log.merchantName} (${log.grade})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "ቀን: ${log.reportDate} • ዳቦ: ${log.breadCount} • ብር: ${MediaAndExportUtils.formatBirr(log.breadBirr)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (log.unpaidCreditToday > 0.0 && !log.settled) {
                                Text(
                                    text = "ቀሪ ዱቤ: ${MediaAndExportUtils.formatBirr(log.unpaidCreditToday)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AlertCrimson,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (canFillAndEdit) {
                                IconButton(
                                    onClick = {
                                        state.editingMerchantLog = log
                                        state.dialogPresetMerchant = log.merchantName
                                        state.dialogPresetGrade = log.grade.ifBlank { "ደረጃ 1" }
                                        state.dialogPresetDate = log.reportDate
                                        state.showAddDialog = true
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("edit_added_merchant_${log.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Edit,
                                        contentDescription = "ነጋዴ አስተካክል",
                                        tint = AuditSapphire
                                    )
                                }
                            }
                            if (isOwner) {
                                IconButton(
                                    onClick = { state.deletingMerchantLog = log },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("delete_added_merchant_${log.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = "ነጋዴ ሰርዝ",
                                        tint = AlertCrimson
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Saved Multi-Day Sheets Archive (so Auditors, Admins & Owner can resume, edit & Owner can delete any saved sheet)
        item {
            SectionHeader(
                title = "የተቀመጡ የነጋዴ ዱቤ ቅጾች (${merchantSheets.size})",
                subtitle = "ባለብዙ ቀን የተቀመጡ ቅጾች — 'ክፈት / አስተካክል' በመንካት ከላይ ቅጹን ያስተካክሉ"
            )
        }
        if (merchantSheets.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.FolderOpen,
                    title = "ገና የተቀመጠ ባለ 2 ቀን ቅጽ የለም",
                    message = "ከላይ የነጋዴ መረጃዎችንና ቀናትን ሞልተው 'ቅጹን አስቀምጥ' ሲጫኑ ቅጹ እዚህ በቋሚነት ይቀመጣል።"
                )
            }
        } else {
            items(merchantSheets, key = { it.id }) { sheet ->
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
                                    StatusPill("ክፍት ✓", ComplianceEmerald.copy(alpha = 0.2f), ComplianceEmerald)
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

        // Quick Action List for Unpaid Merchant Dube (ዱቤ)
        if (unpaidAll.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "ያልተከፈለ ዱቤ ያለባቸው ነጋዴዎች (${unpaidAll.size})",
                    subtitle = "ጠቅላላ ቀሪ ዱቤ: ${MediaAndExportUtils.formatBirr(unpaidAll.sumOf { it.unpaidCreditToday })}"
                )
            }
            items(unpaidAll.size) { i ->
                val log = unpaidAll[i]
                PortalCard(accentColor = AlertCrimson) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${log.merchantName} (${log.grade})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "ቀን: ${log.reportDate} • ያልተከፈለ ዱቤ: ${MediaAndExportUtils.formatBirr(log.unpaidCreditToday)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = AlertCrimson
                            )
                        }
                        if (canFillAndEdit) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Button(
                                    onClick = { onSettleMerchantDube(log.id, log.unpaidCreditToday) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("settle_dube_${log.id}")
                                ) {
                                    Text("ዱቤ ተከፍሏል")
                                }
                                if (isOwner) {
                                    IconButton(
                                        onClick = { state.deletingMerchantLog = log },
                                        modifier = Modifier.testTag("delete_merchant_${log.id}")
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
        var merchant by remember(currentEditing, state.dialogPresetMerchant) { mutableStateOf(currentEditing?.merchantName ?: state.dialogPresetMerchant) }
        var grade by remember(currentEditing, state.dialogPresetGrade) { mutableStateOf(currentEditing?.grade ?: state.dialogPresetGrade) }
        var date by remember(currentEditing, state.dialogPresetDate) { mutableStateOf(currentEditing?.reportDate ?: state.dialogPresetDate.ifBlank { dateOne }) }
        var count by remember(currentEditing) { mutableStateOf(currentEditing?.breadCount?.takeIf { it > 0L }?.toString() ?: "") }
        var birr by remember(currentEditing) { mutableStateOf(currentEditing?.breadBirr?.takeIf { it > 0.0 }?.let { formatPriceNumber(it) } ?: "") }
        var unpaidToday by remember(currentEditing) { mutableStateOf(currentEditing?.unpaidCreditToday?.takeIf { it > 0.0 }?.let { formatPriceNumber(it) } ?: "") }
        var yesterdayCollected by remember(currentEditing) { mutableStateOf(currentEditing?.yesterdayCreditCollected?.takeIf { it > 0.0 }?.let { formatPriceNumber(it) } ?: "") }

        AlertDialog(
            onDismissRequest = {
                state.showAddDialog = false
                state.editingMerchantLog = null
            },
            title = {
                Text(if (currentEditing != null) "የነጋዴ መዝገብ አስተካክል" else "የነጋዴ ዳቦ እና ዱቤ መዝገብ")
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
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = grade,
                            onValueChange = { grade = it },
                            label = { Text("ደረጃ") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = date,
                            onValueChange = { date = it },
                            label = { Text("ቀን") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = count,
                            onValueChange = { count = it.filter(Char::isDigit) },
                            label = { Text("የዳቦ ብዛት") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = birr,
                            onValueChange = { birr = it },
                            label = { Text("ዳቦ በብር") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = unpaidToday,
                        onValueChange = { unpaidToday = it },
                        label = { Text("የዛሬ ያልተከፈለ ዱቤ ብር") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = yesterdayCollected,
                        onValueChange = { yesterdayCollected = it },
                        label = { Text("የትላንት ዱቤ ገቢ ብር") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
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
                        val payload = BreadMerchantLog(
                            id = currentEditing?.id.orEmpty(),
                            dailyReportId = currentEditing?.dailyReportId?.ifBlank { null }
                                ?: dailyReports.firstOrNull { it.reportDate == date.trim() }?.id
                                ?: "standalone",
                            reportDate = date.trim(),
                            merchantName = merchant.trim(),
                            grade = grade.trim(),
                            breadCount = count.toLongOrNull() ?: 0L,
                            breadBirr = birr.toDoubleOrNull() ?: 0.0,
                            unpaidCreditToday = unpaidToday.toDoubleOrNull() ?: 0.0,
                            yesterdayCreditCollected = yesterdayCollected.toDoubleOrNull() ?: 0.0
                        )
                        if (currentEditing != null) {
                            onUpdateMerchantLog(currentEditing.id, payload)
                        } else {
                            onAddMerchantLog(payload)
                        }
                        state.showAddDialog = false
                        state.editingMerchantLog = null
                    },
                    enabled = merchant.isNotBlank() && date.isNotBlank()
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
            title = { Text("ዱቤ ማወራረጃ") },
            text = {
                Text(
                    "የነጋዴ ${target.merchantName} (${target.reportDate}) ያልተከፈለ ዱቤ ${MediaAndExportUtils.formatBirr(target.unpaidCreditToday)} እንደተከፈለ ያረጋግጡ?"
                )
            },
            confirmButton = {
                Button(onClick = {
                    onSettleMerchantDube(target.id, target.unpaidCreditToday)
                    state.settleTarget = null
                }) { Text("ተከፍሏል አረጋግጥ") }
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
    val grade: String,
    val day1: BreadMerchantLog?,
    val day2: BreadMerchantLog?
)
