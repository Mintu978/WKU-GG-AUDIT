package com.example.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.BreadDailyReport
import com.example.data.model.SystemSettings
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold
import com.example.utils.ExportAttachment
import com.example.utils.MediaAndExportUtils

/**
 * Dedicated tab for saved official daily Fasting Bread reports (የተመዘገቡ ዕለታዊ ቅጾች),
 * split beside the Daily Bread Report entry form for faster scrolling and cleaner workflow.
 */
@Composable
fun BreadSavedDailyReportsTab(
    settings: SystemSettings,
    canFillAndEdit: Boolean,
    canConfirmHandover: Boolean,
    isOwner: Boolean,
    dailyReports: List<BreadDailyReport>,
    onEditDailyReport: (BreadDailyReport) -> Unit,
    onDeleteDailyReport: (reportId: String) -> Unit,
    onConfirmHandover: (reportId: String, receiver: String) -> Unit
) {
    val context = LocalContext.current
    var handoverTarget by remember { mutableStateOf<BreadDailyReport?>(null) }
    var deleteTarget by remember { mutableStateOf<BreadDailyReport?>(null) }
    val sortedDailyReports = remember(dailyReports) {
        dailyReports.sortedWith(
            compareByDescending<BreadDailyReport> { parseEthiopianDateSortKeyDesc(it.reportDate).first }
                .thenByDescending { parseEthiopianDateSortKeyDesc(it.reportDate).second }
                .thenByDescending { parseEthiopianDateSortKeyDesc(it.reportDate).third }
                .thenByDescending { it.updatedAt?.seconds ?: 0L }
                .thenByDescending { it.createdAt?.seconds ?: 0L }
                .thenByDescending { it.weekNumber }
                .thenByDescending { it.reportDate }
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("saved_daily_reports_list")
    ) {
        item {
            SectionHeader(
                title = "የተመዘገቡ ዕለታዊ ቅጾች (${sortedDailyReports.size})",
                subtitle = "በዕለቱ የወጣ ዳቦ፣ ባለ 9–15 ብር ሠንጠረዥ እና የፈረቃ ርክክብ"
            )
        }

        if (sortedDailyReports.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                    title = "የተመዘገበ ዕለታዊ ቅጽ የለም",
                    message = "በ«ዕለታዊ የዳቦ ሪፖርት» ትር ያለውን ባለ 9፣ 10፣ 11፣ 12፣ 15 ብር ሠንጠረዥ ሞልተው ሲመዘግቡ እዚህ በይፋዊ ቅጽ መልክ ይታያል።"
                )
            }
        } else {
            items(sortedDailyReports, key = { it.id }) { report ->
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
                val buildAttachments: () -> List<ExportAttachment> = {
                    if (report.depositSlipBase64.isNotBlank()) {
                        listOf(
                            ExportAttachment(
                                label = "የዕለቱ ባንክ ገቢ ደረሰኝ — ${report.reportDate}",
                                fileName = "bread_deposit_${report.reportDate.replace("/", "-")}.jpg",
                                mimeType = "image/jpeg",
                                base64Image = report.depositSlipBase64,
                                notes = "ባንክ የገባ፡ ${MediaAndExportUtils.formatBirr(report.bankDepositedBirr)}"
                            )
                        )
                    } else emptyList()
                }
                SavedDailyPriceSlipCard(
                    fiscalYear = settings.fiscalYear,
                    canEdit = canEditSlip,
                    canConfirmHandover = canConfirmHandover,
                    isOwner = isOwner,
                    report = report,
                    onEditSlip = { onEditDailyReport(report) },
                    onDeleteSlip = { deleteTarget = report },
                    onRequestHandover = { handoverTarget = report },
                    onExportSlipPdf = { parsed ->
                        MediaAndExportUtils.exportTextSectionsAsPdf(
                            context = context,
                            fileName = "WKU_Daily_Bread_${report.reportDate.replace("/", "-")}",
                            reportTitle = "$OFFICIAL_BREAD_DAILY_UNIFIED_TITLE | ${settings.fiscalYear}",
                            fiscalYear = settings.fiscalYear,
                            leaderTitle = "በዕለቱ የነበሩ የኦዲተር ስም",
                            leaderName = report.auditorOnDuty,
                            sections = buildSlipSections(parsed),
                            attachments = buildAttachments()
                        )
                    },
                    onExportSlipDocx = { parsed ->
                        MediaAndExportUtils.exportTextSectionsAsDocx(
                            context = context,
                            fileName = "WKU_Daily_Bread_${report.reportDate.replace("/", "-")}",
                            reportTitle = "$OFFICIAL_BREAD_DAILY_UNIFIED_TITLE | ${settings.fiscalYear}",
                            fiscalYear = settings.fiscalYear,
                            leaderTitle = "በዕለቱ የነበሩ የኦዲተር ስም",
                            leaderName = report.auditorOnDuty,
                            sections = buildSlipSections(parsed),
                            attachments = buildAttachments()
                        )
                    }
                )
            }
        }
    }

    handoverTarget?.let { target ->
        var receiver by remember(target.id) { mutableStateOf("") }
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
