package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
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
import com.example.data.model.FinanceLedgerEntry
import com.example.data.model.SystemSettings
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold
import com.example.utils.MediaAndExportUtils

/**
 * Encodes receipt reference (`ደረሰኝ`), optional bank name (`የባንክ ስም`),
 * and optional expense refund (`ከወጪ ተመላሽ`) into `FinanceLedgerEntry.minutesRef`
 * without breaking backward compatibility with existing Firestore documents.
 */
object FinanceLedgerBankCodec {
    private const val BANK_PREFIX = "ባንክ:"
    private const val REFUND_PREFIX = "ተመላሽ:"

    fun encodeMinutesRef(
        receiptRef: String,
        bankName: String,
        keWechiTemelash: Double? = null
    ): String {
        val cleanRef = receiptRef.replace("|", " ").trim()
        val cleanBank = bankName.replace("|", " ").trim()
        val cleanRefund = keWechiTemelash?.takeIf { it > 0.0 }
        val parts = buildList {
            if (cleanRef.isNotBlank()) add(cleanRef)
            if (cleanBank.isNotBlank()) add("$BANK_PREFIX$cleanBank")
            if (cleanRefund != null) add("$REFUND_PREFIX${formatCleanAmount(cleanRefund)}")
        }
        return parts.joinToString(" | ").take(200)
    }

    fun extractReceiptLabel(entry: FinanceLedgerEntry): String {
        val raw = entry.minutesRef.trim()
        if (raw.isBlank()) return ""
        return raw.split("|")
            .map { it.trim() }
            .filter { part ->
                part.isNotBlank() &&
                    !part.startsWith(BANK_PREFIX) &&
                    !part.startsWith(REFUND_PREFIX)
            }
            .joinToString(" • ")
    }

    fun extractBankName(entry: FinanceLedgerEntry): String {
        val raw = entry.minutesRef.trim()
        if (raw.isBlank()) return ""
        return raw.split("|")
            .map { it.trim() }
            .firstOrNull { it.startsWith(BANK_PREFIX) }
            ?.removePrefix(BANK_PREFIX)
            ?.trim()
            .orEmpty()
    }

    fun extractKeWechiTemelash(entry: FinanceLedgerEntry): Double {
        val raw = entry.minutesRef.trim()
        if (raw.isBlank()) return 0.0
        return raw.split("|")
            .map { it.trim() }
            .firstOrNull { it.startsWith(REFUND_PREFIX) }
            ?.removePrefix(REFUND_PREFIX)
            ?.replace(",", "")
            ?.trim()
            ?.toDoubleOrNull()
            ?.coerceAtLeast(0.0)
            ?: 0.0
    }

    private fun formatCleanAmount(value: Double): String {
        return if (value % 1.0 == 0.0) value.toLong().toString() else String.format(java.util.Locale.US, "%.2f", value)
    }
}

data class FinanceReportTableRow(
    val entry: FinanceLedgerEntry,
    val date: String,
    val gebi: Double,
    val wechi: Double,
    val keWechiTemelash: Double = 0.0,
    val tekemach: Double,
    val keri: Double,
    val bank: String,
    val deresegn: String,
    val hasReceiptPhoto: Boolean,
    val mkneyat: String
)

/**
 * Pure computation helper that syncs all `FinanceLedgerEntry` records from ገቢ/ወጪ
 * into chronological 9-column accounting rows:
 * ቀን | ገቢ | ወጪ | ከወጪ ተመላሽ | ተቀማጭ | ቀሪ | ባንክ | ደረሰኝ | ምክንያት
 */
fun buildFinanceLedgerReportRows(
    ledger: List<FinanceLedgerEntry>,
    openingTekemach: Double = 0.0
): List<FinanceReportTableRow> {
    val sorted = ledger.sortedWith(
        compareBy<FinanceLedgerEntry>(
            { it.entryDate.trim() },
            { it.createdAt?.seconds ?: 0L },
            { it.id }
        )
    )
    var runningBalance = openingTekemach
    return sorted.map { entry ->
        val isIncome = entry.entryType == "income"
        val gebi = if (isIncome) entry.amount.coerceAtLeast(0.0) else 0.0
        val wechi = if (!isIncome) entry.amount.coerceAtLeast(0.0) else 0.0
        val keWechiTemelash = FinanceLedgerBankCodec.extractKeWechiTemelash(entry)
        val tekemachBefore = runningBalance
        val keriAfter = tekemachBefore + gebi - wechi + keWechiTemelash
        runningBalance = keriAfter

        val bankName = FinanceLedgerBankCodec.extractBankName(entry).ifBlank { "—" }
        val receiptNum = FinanceLedgerBankCodec.extractReceiptLabel(entry)
        val hasPhoto = entry.receiptPhotoBase64.isNotBlank()
        val receiptDisplay = when {
            receiptNum.isNotBlank() && hasPhoto -> "$receiptNum (ፎቶ)"
            receiptNum.isNotBlank() -> receiptNum
            hasPhoto -> "ፎቶ አለ ✓"
            else -> "—"
        }
        val reasonDisplay = buildString {
            if (entry.description.isNotBlank()) {
                append(entry.description.trim())
                if (entry.category.isNotBlank() && !entry.description.contains(entry.category, ignoreCase = true)) {
                    append(" (").append(entry.category.trim()).append(")")
                }
            } else {
                append(entry.category.trim().ifBlank { "—" })
            }
        }

        FinanceReportTableRow(
            entry = entry,
            date = entry.entryDate.trim().ifBlank { "—" },
            gebi = gebi,
            wechi = wechi,
            keWechiTemelash = keWechiTemelash,
            tekemach = tekemachBefore,
            keri = keriAfter,
            bank = bankName,
            deresegn = receiptDisplay,
            hasReceiptPhoto = hasPhoto,
            mkneyat = reasonDisplay
        )
    }
}

/**
 * Synced ገቢ/ወጪ ሪፖርት Table Tab placed right beside ገቢ/ወጪ.
 * Automatically reads & calculates every row from `ledger` (ገቢ/ወጪ) with columns:
 * ቀን | ገቢ | ወጪ | ከወጪ ተመላሽ | ተቀማጭ | ቀሪ | ባንክ | ደረሰኝ | ምክንያት
 * Supports adding/editing ገቢ/ወጪ entries directly and exporting to PDF, Word, and Excel.
 */
@Composable
fun FinanceLedgerReportTableTab(
    settings: SystemSettings,
    ledger: List<FinanceLedgerEntry>,
    canManage: Boolean,
    onAddLedgerClick: () -> Unit,
    onEditLedgerEntry: (FinanceLedgerEntry) -> Unit = {},
    onPreviewReceiptPhoto: (String) -> Unit
) {
    val context = LocalContext.current
    var openingTekemachText by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf("ALL") } // ALL, INCOME, EXPENSE

    val openingTekemach = openingTekemachText.replace(",", "").trim().toDoubleOrNull() ?: 0.0

    val allRows = remember(ledger, openingTekemach) {
        buildFinanceLedgerReportRows(ledger, openingTekemach)
    }
    val visibleRows = remember(allRows, typeFilter) {
        when (typeFilter) {
            "INCOME" -> allRows.filter { it.gebi > 0.0 }
            "EXPENSE" -> allRows.filter { it.wechi > 0.0 }
            else -> allRows
        }
    }

    val totalGebi = visibleRows.sumOf { it.gebi }
    val totalWechi = visibleRows.sumOf { it.wechi }
    val totalKeWechiTemelash = visibleRows.sumOf { it.keWechiTemelash }
    val finalKeri = visibleRows.lastOrNull()?.keri ?: openingTekemach
    val bankEntriesCount = visibleRows.count { it.bank != "—" }
    val receiptCount = visibleRows.count { it.deresegn != "—" }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("finance_ledger_report_tab")
    ) {
        item {
            OfficialBreadPaperCard(
                fiscalYear = settings.fiscalYear,
                showInvocation = true,
                documentTitle = "የገቢ እና ወጪ ሒሳብ ሪፖርት ሠንጠረዥ"
            ) {
                // Live sync indicator + quick add button
                Surface(
                    color = AuditSapphire.copy(alpha = 0.09f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, AuditSapphire.copy(alpha = 0.25f)),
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
                            text = "ከገቢ/ወጪ መዝገብ (${ledger.size} ግብይቶች) በቀጥታ ተገናዝቦ የሚሰላ ሠንጠረዥ",
                            style = MaterialTheme.typography.labelSmall,
                            color = AuditSapphire,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Opening deposit (መነሻ ተቀማጭ) + Add button row
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = openingTekemachText,
                        onValueChange = { raw ->
                            openingTekemachText = filterDecimalInput(raw)
                        },
                        label = { Text("መነሻ ተቀማጭ (ብር)", fontSize = 11.sp) },
                        placeholder = { Text("0.00", fontSize = 11.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ledger_report_opening_balance_input")
                    )
                    if (canManage) {
                        Button(
                            onClick = onAddLedgerClick,
                            modifier = Modifier
                                .heightIn(min = 52.dp)
                                .testTag("ledger_report_add_entry_btn")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("ገቢ/ወጪ ጨምር", fontSize = 12.sp)
                        }
                    }
                }

                // Filter chips
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    FilterChip(
                        selected = typeFilter == "ALL",
                        onClick = { typeFilter = "ALL" },
                        label = { Text("ሁሉም (${allRows.size})") },
                        modifier = Modifier.testTag("ledger_report_filter_all")
                    )
                    FilterChip(
                        selected = typeFilter == "INCOME",
                        onClick = { typeFilter = "INCOME" },
                        label = { Text("ገቢ ብቻ (${allRows.count { it.gebi > 0.0 }})") },
                        modifier = Modifier.testTag("ledger_report_filter_income")
                    )
                    FilterChip(
                        selected = typeFilter == "EXPENSE",
                        onClick = { typeFilter = "EXPENSE" },
                        label = { Text("ወጪ ብቻ (${allRows.count { it.wechi > 0.0 }})") },
                        modifier = Modifier.testTag("ledger_report_filter_expense")
                    )
                }

                if (visibleRows.isEmpty()) {
                    EmptyStateCard(
                        icon = Icons.AutoMirrored.Filled.ReceiptLong,
                        title = "የገቢ/ወጪ ሪፖርት መዝገብ የለም",
                        message = "በገቢ/ወጪ ክፍል ወይም ከላይ ባለው «ገቢ/ወጪ ጨምር» ቁልፍ መዝገብ ሲያስገቡ እዚህ ሠንጠረዥ ላይ በራስ ሰር ይገባል።",
                        actionLabel = if (canManage) "ገቢ/ወጪ መዝግብ" else null,
                        onAction = if (canManage) onAddLedgerClick else null
                    )
                } else {
                    // 9-Column Official Report Table:
                    // ቀን | ገቢ | ወጪ | ከወጪ ተመላሽ | ተቀማጭ | ቀሪ | ባንክ | ደረሰኝ | ምክንያት
                    val colDate = 94.dp
                    val colGebi = 96.dp
                    val colWechi = 96.dp
                    val colTemelash = 104.dp
                    val colTekemach = 104.dp
                    val colKeri = 104.dp
                    val colBank = 118.dp
                    val colDeresegn = 112.dp
                    val colMkneyat = 190.dp
                    val rowHeight = 46.dp

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .border(1.dp, MaterialTheme.colorScheme.outline)
                            .testTag("finance_ledger_report_table")
                    ) {
                        // Header Row
                        Row {
                            PaperTableHeaderCell("ቀን", colDate, height = 46.dp)
                            PaperTableHeaderCell("ገቢ", colGebi, height = 46.dp)
                            PaperTableHeaderCell("ወጪ", colWechi, height = 46.dp)
                            PaperTableHeaderCell("ከወጪ ተመላሽ", colTemelash, height = 46.dp)
                            PaperTableHeaderCell("ተቀማጭ", colTekemach, height = 46.dp)
                            PaperTableHeaderCell("ቀሪ", colKeri, height = 46.dp)
                            PaperTableHeaderCell("ባንክ", colBank, height = 46.dp)
                            PaperTableHeaderCell("ደረሰኝ", colDeresegn, height = 46.dp)
                            PaperTableHeaderCell("ምክንያት", colMkneyat, height = 46.dp)
                        }

                        // Data Rows
                        visibleRows.forEachIndexed { idx, row ->
                            val rowBg = if (idx % 2 == 0) {
                                MaterialTheme.colorScheme.surface
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                            }
                            Row(
                                modifier = if (canManage) {
                                    Modifier.clickable { onEditLedgerEntry(row.entry) }
                                } else {
                                    Modifier
                                }
                            ) {
                                LedgerTableCell(
                                    text = row.date,
                                    width = colDate,
                                    height = rowHeight,
                                    bold = true,
                                    backgroundColor = rowBg
                                )
                                LedgerTableCell(
                                    text = if (row.gebi > 0.0) formatMoneyCell(row.gebi) else "—",
                                    width = colGebi,
                                    height = rowHeight,
                                    bold = row.gebi > 0.0,
                                    textColor = if (row.gebi > 0.0) ComplianceEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                    backgroundColor = rowBg
                                )
                                LedgerTableCell(
                                    text = if (row.wechi > 0.0) formatMoneyCell(row.wechi) else "—",
                                    width = colWechi,
                                    height = rowHeight,
                                    bold = row.wechi > 0.0,
                                    textColor = if (row.wechi > 0.0) AlertCrimson else MaterialTheme.colorScheme.onSurfaceVariant,
                                    backgroundColor = rowBg
                                )
                                LedgerTableCell(
                                    text = if (row.keWechiTemelash > 0.0) formatMoneyCell(row.keWechiTemelash) else "—",
                                    width = colTemelash,
                                    height = rowHeight,
                                    bold = row.keWechiTemelash > 0.0,
                                    textColor = if (row.keWechiTemelash > 0.0) ComplianceEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                    backgroundColor = rowBg
                                )
                                LedgerTableCell(
                                    text = formatMoneyCell(row.tekemach),
                                    width = colTekemach,
                                    height = rowHeight,
                                    textColor = AuditSapphire,
                                    backgroundColor = rowBg
                                )
                                LedgerTableCell(
                                    text = formatMoneyCell(row.keri),
                                    width = colKeri,
                                    height = rowHeight,
                                    bold = true,
                                    textColor = if (row.keri >= 0.0) ComplianceEmerald else AlertCrimson,
                                    backgroundColor = rowBg
                                )
                                LedgerTableCell(
                                    text = row.bank,
                                    width = colBank,
                                    height = rowHeight,
                                    bold = row.bank != "—",
                                    textColor = if (row.bank != "—") HeritageGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                    backgroundColor = rowBg
                                )
                                // Deresegn cell (clickable to preview receipt photo if attached)
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .width(colDeresegn)
                                        .height(rowHeight)
                                        .background(rowBg)
                                        .border(0.6.dp, MaterialTheme.colorScheme.outlineVariant)
                                        .then(
                                            if (row.hasReceiptPhoto) {
                                                Modifier.clickable {
                                                    val firstPhoto = MediaAndExportUtils
                                                        .splitBase64Images(row.entry.receiptPhotoBase64)
                                                        .firstOrNull()
                                                    if (!firstPhoto.isNullOrBlank()) {
                                                        onPreviewReceiptPhoto(firstPhoto)
                                                    }
                                                }
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = row.deresegn,
                                        fontSize = 11.sp,
                                        fontWeight = if (row.hasReceiptPhoto) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (row.hasReceiptPhoto) AuditSapphire else MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                LedgerTableCell(
                                    text = row.mkneyat,
                                    width = colMkneyat,
                                    height = rowHeight,
                                    textAlign = TextAlign.Start,
                                    backgroundColor = rowBg
                                )
                            }
                        }

                        // Totals Row (ድምር)
                        val totalBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                        Row {
                            LedgerTableCell("ድምር", colDate, height = 48.dp, bold = true, backgroundColor = totalBg)
                            LedgerTableCell(
                                text = formatMoneyCell(totalGebi),
                                width = colGebi,
                                height = 48.dp,
                                bold = true,
                                textColor = ComplianceEmerald,
                                backgroundColor = totalBg
                            )
                            LedgerTableCell(
                                text = formatMoneyCell(totalWechi),
                                width = colWechi,
                                height = 48.dp,
                                bold = true,
                                textColor = AlertCrimson,
                                backgroundColor = totalBg
                            )
                            LedgerTableCell(
                                text = formatMoneyCell(totalKeWechiTemelash),
                                width = colTemelash,
                                height = 48.dp,
                                bold = true,
                                textColor = ComplianceEmerald,
                                backgroundColor = totalBg
                            )
                            LedgerTableCell(
                                text = formatMoneyCell(openingTekemach),
                                width = colTekemach,
                                height = 48.dp,
                                bold = true,
                                textColor = AuditSapphire,
                                backgroundColor = totalBg
                            )
                            LedgerTableCell(
                                text = formatMoneyCell(finalKeri),
                                width = colKeri,
                                height = 48.dp,
                                bold = true,
                                textColor = if (finalKeri >= 0.0) ComplianceEmerald else AlertCrimson,
                                backgroundColor = totalBg
                            )
                            LedgerTableCell(
                                text = "$bankEntriesCount በባንክ",
                                width = colBank,
                                height = 48.dp,
                                bold = true,
                                textColor = HeritageGold,
                                backgroundColor = totalBg
                            )
                            LedgerTableCell(
                                text = "$receiptCount ደረሰኝ",
                                width = colDeresegn,
                                height = 48.dp,
                                bold = true,
                                backgroundColor = totalBg
                            )
                            LedgerTableCell(
                                text = "ጠቅላላ ${visibleRows.size} ግብይቶች",
                                width = colMkneyat,
                                height = 48.dp,
                                bold = true,
                                textAlign = TextAlign.Start,
                                backgroundColor = totalBg
                            )
                        }
                    }

                    // Bottom Quick Summary Strip
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("ጠቅላላ ገቢ፡ ${MediaAndExportUtils.formatBirr(totalGebi)}", style = MaterialTheme.typography.labelMedium, color = ComplianceEmerald, fontWeight = FontWeight.Bold)
                                Text("ጠቅላላ ወጪ፡ ${MediaAndExportUtils.formatBirr(totalWechi)}", style = MaterialTheme.typography.labelMedium, color = AlertCrimson, fontWeight = FontWeight.Bold)
                            }
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("የመጨረሻ ቀሪ፡ ${MediaAndExportUtils.formatBirr(finalKeri)}", style = MaterialTheme.typography.labelMedium, color = if (finalKeri >= 0.0) ComplianceEmerald else AlertCrimson, fontWeight = FontWeight.Bold)
                                Text("በባንክ የተመዘገቡ፡ $bankEntriesCount", style = MaterialTheme.typography.labelMedium, color = HeritageGold, fontWeight = FontWeight.Bold)
                            }
                            if (totalKeWechiTemelash > 0.0) {
                                Text(
                                    text = "ከወጪ ተመላሽ ጠቅላላ፡ ${MediaAndExportUtils.formatBirr(totalKeWechiTemelash)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ComplianceEmerald,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // Export Row (PDF, Word, Excel)
                    val buildExportSections = {
                        val tableLines = listOf("ቀን | ገቢ | ወጪ | ከወጪ ተመላሽ | ተቀማጭ | ቀሪ | ባንክ | ደረሰኝ | ምክንያት") +
                            visibleRows.map { r ->
                                "${r.date} | ${formatMoneyCell(r.gebi)} | ${formatMoneyCell(r.wechi)} | ${formatMoneyCell(r.keWechiTemelash)} | ${formatMoneyCell(r.tekemach)} | ${formatMoneyCell(r.keri)} | ${r.bank} | ${r.deresegn} | ${r.mkneyat}"
                            } +
                            listOf(
                                "ድምር | ${formatMoneyCell(totalGebi)} | ${formatMoneyCell(totalWechi)} | ${formatMoneyCell(totalKeWechiTemelash)} | ${formatMoneyCell(openingTekemach)} | ${formatMoneyCell(finalKeri)} | $bankEntriesCount በባንክ | $receiptCount ደረሰኝ | ጠቅላላ ${visibleRows.size} ግብይቶች"
                            )
                        listOf(
                            "የገቢ እና ወጪ ሒሳብ ማጠቃለያ" to listOf(
                                "መነሻ ተቀማጭ፡ ${MediaAndExportUtils.formatBirr(openingTekemach)}",
                                "ጠቅላላ ገቢ፡ ${MediaAndExportUtils.formatBirr(totalGebi)}",
                                "ጠቅላላ ወጪ፡ ${MediaAndExportUtils.formatBirr(totalWechi)}",
                                "ከወጪ ተመላሽ ጠቅላላ፡ ${MediaAndExportUtils.formatBirr(totalKeWechiTemelash)}",
                                "የመጨረሻ ቀሪ ሒሳብ፡ ${MediaAndExportUtils.formatBirr(finalKeri)}",
                                "በባንክ የተመዘገቡ ግብይቶች፡ $bankEntriesCount"
                            ),
                            "የገቢ/ወጪ ሪፖርት ሠንጠረዥ" to tableLines
                        )
                    }
                    val reportAttachments = remember(visibleRows) {
                        visibleRows
                            .filter { it.hasReceiptPhoto }
                            .mapIndexed { idx, r ->
                                com.example.utils.ExportAttachment(
                                    label = "ደረሰኝ — ${r.date} (${r.mkneyat.take(30)})",
                                    fileName = "gebi_wechi_receipt_${idx + 1}.jpg",
                                    mimeType = "image/jpeg",
                                    base64Image = r.entry.receiptPhotoBase64,
                                    notes = "ደረሰኝ፡ ${r.deresegn}"
                                )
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
                                    fileName = "WKU_Gebi_Wechi_Report_Table",
                                    reportTitle = "የገቢ እና ወጪ ሒሳብ ሪፖርት ሠንጠረዥ",
                                    fiscalYear = settings.fiscalYear,
                                    leaderTitle = settings.leaderTitle,
                                    leaderName = settings.leaderNamePlaceholder,
                                    sections = buildExportSections(),
                                    attachments = reportAttachments
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("export_gebi_wechi_report_pdf_btn")
                        ) {
                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("ፒዲኤፍ", maxLines = 1)
                        }
                        FilledTonalButton(
                            onClick = {
                                MediaAndExportUtils.exportTextSectionsAsDocx(
                                    context = context,
                                    fileName = "WKU_Gebi_Wechi_Report_Table",
                                    reportTitle = "የገቢ እና ወጪ ሒሳብ ሪፖርት ሠንጠረዥ",
                                    fiscalYear = settings.fiscalYear,
                                    leaderTitle = settings.leaderTitle,
                                    leaderName = settings.leaderNamePlaceholder,
                                    sections = buildExportSections(),
                                    attachments = reportAttachments
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("export_gebi_wechi_report_docx_btn")
                        ) {
                            Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("ወርድ", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                MediaAndExportUtils.exportCsvAndShare(
                                    context = context,
                                    fileName = "WKU_Gebi_Wechi_Report_Table",
                                    headers = listOf("ቀን", "ገቢ", "ወጪ", "ከወጪ ተመላሽ", "ተቀማጭ", "ቀሪ", "ባንክ", "ደረሰኝ", "ምክንያት"),
                                    rows = visibleRows.map { r ->
                                        listOf(
                                            r.date,
                                            formatMoneyCell(r.gebi),
                                            formatMoneyCell(r.wechi),
                                            formatMoneyCell(r.keWechiTemelash),
                                            formatMoneyCell(r.tekemach),
                                            formatMoneyCell(r.keri),
                                            r.bank,
                                            r.deresegn,
                                            r.mkneyat
                                        )
                                    } + listOf(
                                        listOf(
                                            "ድምር",
                                            formatMoneyCell(totalGebi),
                                            formatMoneyCell(totalWechi),
                                            formatMoneyCell(totalKeWechiTemelash),
                                            formatMoneyCell(openingTekemach),
                                            formatMoneyCell(finalKeri),
                                            "$bankEntriesCount በባንክ",
                                            "$receiptCount ደረሰኝ",
                                            "ጠቅላላ ${visibleRows.size} ግብይቶች"
                                        )
                                    ),
                                    shareTitle = "የገቢ እና ወጪ ሪፖርት ሠንጠረዥ",
                                    reportTitle = "የገቢ እና ወጪ ሒሳብ ሪፖርት ሠንጠረዥ",
                                    fiscalYear = settings.fiscalYear
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("export_gebi_wechi_report_csv_btn")
                        ) {
                            Icon(Icons.Filled.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("ኤክሴል", maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LedgerTableCell(
    text: String,
    width: Dp,
    height: Dp,
    bold: Boolean = false,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    textAlign: TextAlign = TextAlign.Center,
    backgroundColor: Color = MaterialTheme.colorScheme.surface
) {
    Box(
        contentAlignment = if (textAlign == TextAlign.Start) Alignment.CenterStart else Alignment.Center,
        modifier = Modifier
            .width(width)
            .height(height)
            .background(backgroundColor)
            .border(0.6.dp, MaterialTheme.colorScheme.outlineVariant)
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            color = textColor,
            textAlign = textAlign,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun formatMoneyCell(amount: Double): String {
    return String.format(java.util.Locale.US, "%,.2f", amount)
}
