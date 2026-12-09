package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.DevelopmentAsset
import com.example.data.model.GibiGubaeDepartment
import com.example.data.model.SeedData
import com.example.data.model.SystemSettings
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold
import com.example.utils.MediaAndExportUtils

val EthiopianTrackingMonths = listOf(
    "መስከረም", "ጥቅምት", "ኅዳር", "ታኅሣሥ", "ጥር", "የካቲት",
    "መጋቢት", "ሚያዝያ", "ግንቦት", "ሰኔ", "ሐምሌ", "ነሐሴ"
)

private const val OFFICIAL_ASSET_FORM_NOTICE =
    "ማስታወሻ፡- ንብረቱ ቢጠፋ ወይም ቢበላሽ በዕለቱ ለንብረት ክፍል/ ለሚመለከተው አካል እንዲያሳውቁ እንዲሁም ከንብረት ክፍል ፈቃድ ውጭ ለሌላ ተጠቃሚ ማስተላለፍ የተከለከለ ነው፡፡"

internal fun assetConditionLabel(condition: String): String = when (condition) {
    "good" -> "ጥሩ"
    "needs_repair" -> "ጥገና የሚሻ"
    "damaged" -> "የተጎዳ"
    "missing" -> "የጠፋ"
    else -> condition.ifBlank { "ጥሩ" }
}

internal fun monthlyStatusLabel(status: String): String = when (status) {
    "verified" -> "ተረጋግጧል ✓"
    "issue_found" -> "ችግር ተገኝቷል"
    else -> "በመጠባበቅ ላይ"
}

/**
 * 10-Department Monthly Property Inventory & Official Handover Form
 * ("የግቢ ጉባኤ ክፍላት ንብረት ቆጠራ") inside 3.2 Finance.
 *
 * - Supports all 10 Gibi Gubae departments with official fillable handover table matching EOTC MK form.
 * - Owner can inspect and verify each department's property situation every month.
 * - Add / Edit: Owner & Admin only.
 * - Delete & Monthly Verification Sign-off: Owner only.
 */
fun LazyListScope.departmentPropertyInventoryItems(
    assets: List<DevelopmentAsset>,
    departments: List<GibiGubaeDepartment>,
    settings: SystemSettings,
    selectedMonth: String,
    selectedDeptId: String,
    canManage: Boolean,
    isOwner: Boolean,
    onSelectMonth: (String) -> Unit,
    onSelectDepartment: (String) -> Unit,
    onAddClick: (deptId: String, deptName: String, month: String, templateAsset: DevelopmentAsset?) -> Unit,
    onEditClick: (DevelopmentAsset) -> Unit,
    onOwnerMonthlyCheckClick: (deptName: String, month: String, targetAssets: List<DevelopmentAsset>) -> Unit,
    onDeleteClick: (DevelopmentAsset) -> Unit,
    onExportPdf: (deptTitle: String, monthLabel: String, list: List<DevelopmentAsset>) -> Unit,
    onExportDocx: (deptTitle: String, monthLabel: String, list: List<DevelopmentAsset>) -> Unit,
    onExportCsv: (deptTitle: String, monthLabel: String, list: List<DevelopmentAsset>) -> Unit
) {
    val allDepts = departments.ifEmpty { SeedData.officialDepartments() }
    val selectedDept = allDepts.firstOrNull { it.id == selectedDeptId }

    val monthAssets = if (selectedMonth == "ALL") {
        assets
    } else {
        assets.filter { it.trackingMonth.ifBlank { "መስከረም" } == selectedMonth }
    }

    val filteredAssets = if (selectedDeptId == "ALL") {
        monthAssets
    } else {
        monthAssets.filter { asset ->
            asset.departmentId == selectedDeptId ||
                (selectedDept != null && asset.departmentName == selectedDept.amharicName)
        }
    }

    val activeDeptTitle = selectedDept?.amharicName ?: "ሁሉም 10 ክፍላት"
    val activeMonthTitle = if (selectedMonth == "ALL") "ሁሉም ወራት" else selectedMonth
    val totalQty = filteredAssets.sumOf { it.currentBalanceQty }
    val totalVal = filteredAssets.sumOf { it.totalValueBirr }
    val verifiedDeptCount = allDepts.count { dept ->
        val dAssets = monthAssets.filter { it.departmentId == dept.id || it.departmentName == dept.amharicName }
        dAssets.isNotEmpty() && dAssets.all { it.monthlyCheckStatus == "verified" }
    }

    // 1. Section Header
    item(key = "dept_prop_header") {
        SectionHeader(
            title = "የግቢ ጉባኤ ክፍላት ንብረት ቆጠራ (${filteredAssets.size})",
            subtitle = "የ10ሩ ክፍላት ወርሃዊ ቋሚ ንብረት መረከቢያ ቅጽ እና የኃላፊ ክትትል",
            actionLabel = if (canManage) "+ ንብረት መዝግብ" else null,
            onAction = if (canManage) {
                {
                    val targetDept = selectedDept ?: allDepts.first()
                    val targetMonth = if (selectedMonth == "ALL") EthiopianTrackingMonths.first() else selectedMonth
                    onAddClick(targetDept.id, targetDept.amharicName, targetMonth, filteredAssets.firstOrNull())
                }
            } else null
        )
    }

    // 2. Month Filter Row (12 Ethiopian Months + All Months)
    item(key = "dept_prop_month_selector") {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "ወርሃዊ ቆጠራ ወር ይምረጡ (${settings.fiscalYear}):",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item(key = "month_all") {
                    FilterChip(
                        selected = selectedMonth == "ALL",
                        onClick = { onSelectMonth("ALL") },
                        label = { Text("ሁሉም ወራት") },
                        modifier = Modifier.testTag("prop_month_all")
                    )
                }
                items(EthiopianTrackingMonths, key = { "m_$it" }) { m ->
                    val countInMonth = assets.count { it.trackingMonth.ifBlank { "መስከረም" } == m }
                    FilterChip(
                        selected = selectedMonth == m,
                        onClick = { onSelectMonth(m) },
                        label = { Text(if (countInMonth > 0) "$m ($countInMonth)" else m) },
                        modifier = Modifier.testTag("prop_month_$m")
                    )
                }
            }
        }
    }

    // 3. 10-Department Selector Row
    item(key = "dept_prop_dept_selector") {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "የአገልግሎት ክፍል ይምረጡ (10 ክፍላት):",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item(key = "dept_all") {
                    FilterChip(
                        selected = selectedDeptId == "ALL",
                        onClick = { onSelectDepartment("ALL") },
                        label = { Text("ሁሉም (10 ክፍላት)") },
                        modifier = Modifier.testTag("prop_dept_all")
                    )
                }
                items(allDepts, key = { "d_${it.id}" }) { dept ->
                    val dItems = monthAssets.filter { it.departmentId == dept.id || it.departmentName == dept.amharicName }
                    val badge = when {
                        dItems.isEmpty() -> ""
                        dItems.any { it.monthlyCheckStatus == "issue_found" } -> " !"
                        dItems.all { it.monthlyCheckStatus == "verified" } -> " ✓"
                        else -> " (${dItems.size})"
                    }
                    FilterChip(
                        selected = selectedDeptId == dept.id,
                        onClick = { onSelectDepartment(dept.id) },
                        label = { Text("${dept.amharicName}$badge", maxLines = 1) },
                        modifier = Modifier.testTag("prop_dept_${dept.id}")
                    )
                }
            }
        }
    }

    // 4. Summary & Monthly Verification Tracker Card
    item(key = "dept_prop_summary") {
        PortalCard(accentColor = AuditSapphire) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$activeDeptTitle • $activeMonthTitle (${settings.fiscalYear})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = AuditSapphire
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "ንብረት ዓይነት: ${filteredAssets.size} • ጠቅላላ ብዛት: $totalQty • የተረጋገጡ ክፍላት: $verifiedDeptCount/${allDepts.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "ጠቅላላ ዋጋ: ${MediaAndExportUtils.formatBirr(totalVal)}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = ComplianceEmerald
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                OutlinedButton(
                    onClick = { onExportPdf(activeDeptTitle, activeMonthTitle, filteredAssets) },
                    modifier = Modifier.testTag("export_dev_assets_pdf")
                ) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("ፒዲኤፍ")
                }
                OutlinedButton(
                    onClick = { onExportDocx(activeDeptTitle, activeMonthTitle, filteredAssets) },
                    modifier = Modifier.testTag("export_dev_assets_docx")
                ) {
                    Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("ወርድ")
                }
                OutlinedButton(
                    onClick = { onExportCsv(activeDeptTitle, activeMonthTitle, filteredAssets) },
                    modifier = Modifier.testTag("export_dev_assets_csv")
                ) {
                    Icon(Icons.Filled.TableView, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("ኤክሴል")
                }
                if (isOwner && filteredAssets.isNotEmpty() && selectedDept != null) {
                    FilledTonalButton(
                        onClick = {
                            onOwnerMonthlyCheckClick(selectedDept.amharicName, activeMonthTitle, filteredAssets)
                        },
                        modifier = Modifier.testTag("owner_monthly_check_btn")
                    ) {
                        Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("ወርሃዊ ፍተሻ አረጋግጥ")
                    }
                }
            }
        }
    }

    // 5. When viewing ALL 10 departments: Monthly Owner Tracking Dashboard across all 10 departments
    if (selectedDeptId == "ALL") {
        item(key = "dept_prop_10_tracker_header") {
            Text(
                text = "የ10ሩ ክፍላት ወርሃዊ የንብረት ሁኔታ መከታተያ ($activeMonthTitle)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        items(allDepts, key = { "tracker_${it.id}" }) { dept ->
            val dItems = monthAssets.filter { it.departmentId == dept.id || it.departmentName == dept.amharicName }
            val dTotalQty = dItems.sumOf { it.currentBalanceQty }
            val dTotalBirr = dItems.sumOf { it.totalValueBirr }
            val issueCount = dItems.count { it.condition in listOf("damaged", "missing", "needs_repair") || it.monthlyCheckStatus == "issue_found" }
            val deptStatus = when {
                dItems.isEmpty() -> "not_recorded"
                dItems.any { it.monthlyCheckStatus == "issue_found" } -> "issue_found"
                dItems.all { it.monthlyCheckStatus == "verified" } -> "verified"
                else -> "pending"
            }
            val (statusText, statusColor) = when (deptStatus) {
                "verified" -> "ወርሃዊ ፍተሻ ተረጋግጧል ✓" to ComplianceEmerald
                "issue_found" -> "ማስተካከያ ያስፈልጋል ($issueCount)" to AlertCrimson
                "pending" -> "ፍተሻ በመጠባበቅ ላይ" to HeritageGold
                else -> "ቅጽ አልተሞላም" to MaterialTheme.colorScheme.onSurfaceVariant
            }
            val latestCheckDate = dItems.firstOrNull { it.monthlyCheckedDate.isNotBlank() }?.monthlyCheckedDate.orEmpty()
            val latestCheckNote = dItems.firstOrNull { it.monthlyCheckNotes.isNotBlank() }?.monthlyCheckNotes.orEmpty()

            PortalCard(accentColor = statusColor) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = dept.amharicName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "ንብረቶች: ${dItems.size} • ጠቅላላ ብዛት: $dTotalQty • ዋጋ: ${MediaAndExportUtils.formatBirr(dTotalBirr)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(
                        text = statusText,
                        containerColor = statusColor.copy(alpha = 0.16f),
                        contentColor = statusColor
                    )
                }
                if (latestCheckDate.isNotBlank() || latestCheckNote.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = listOfNotNull(
                            latestCheckDate.takeIf { it.isNotBlank() }?.let { "የፍተሻ ቀን: $it" },
                            latestCheckNote.takeIf { it.isNotBlank() }?.let { "ማስታወሻ: $it" }
                        ).joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = AuditSapphire
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    FilledTonalButton(
                        onClick = { onSelectDepartment(dept.id) },
                        modifier = Modifier.testTag("open_dept_prop_form_${dept.id}")
                    ) {
                        Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("የንብረት ቅጽ ክፈት")
                    }
                    if (canManage) {
                        OutlinedButton(
                            onClick = {
                                val m = if (selectedMonth == "ALL") EthiopianTrackingMonths.first() else selectedMonth
                                onAddClick(dept.id, dept.amharicName, m, dItems.firstOrNull())
                            }
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("ንብረት ጨምር")
                        }
                    }
                    if (isOwner && dItems.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { onOwnerMonthlyCheckClick(dept.amharicName, activeMonthTitle, dItems) },
                            modifier = Modifier.testTag("owner_check_dept_${dept.id}")
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("ወርሃዊ ሁኔታ አረጋግጥ")
                        }
                    }
                }
            }
        }
    } else {
        // 6. Official Fillable Handover Paper Form matching the attached EOTC MK photo
        item(key = "official_handover_paper_form_${selectedDeptId}_$selectedMonth") {
            OfficialDepartmentHandoverFormCard(
                deptName = activeDeptTitle,
                monthLabel = activeMonthTitle,
                assets = filteredAssets,
                canManage = canManage,
                isOwner = isOwner,
                onAddRow = {
                    val targetDept = selectedDept ?: allDepts.first()
                    val m = if (selectedMonth == "ALL") EthiopianTrackingMonths.first() else selectedMonth
                    onAddClick(targetDept.id, targetDept.amharicName, m, filteredAssets.firstOrNull())
                },
                onEditRow = onEditClick,
                onDeleteRow = onDeleteClick
            )
        }
    }
}

@Composable
private fun OfficialDepartmentHandoverFormCard(
    deptName: String,
    monthLabel: String,
    assets: List<DevelopmentAsset>,
    canManage: Boolean,
    isOwner: Boolean,
    onAddRow: () -> Unit,
    onEditRow: (DevelopmentAsset) -> Unit,
    onDeleteRow: (DevelopmentAsset) -> Unit
) {
    val primary = assets.firstOrNull()
    val borderColor = MaterialTheme.colorScheme.outline
    val headerBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    val rowAltBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)

    Card(
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.2.dp, borderColor),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("official_property_handover_form")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            // Exact 3-line EOTC MK Header from the official paper form
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "በኢትዮጵያ ኦርቶዶክስ ተዋሕዶ ቤተክርስቲያን በሰ/ት/ቤቶች ማ/መምሪያ",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "ማኅበረ ቅዱሳን ወልቂጤ ማዕከል ዋና ግቢ ጉባኤ ልማት ተቋም አስተዳደር ክፍል",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "ቋሚ ንብረት መረከቢያ ቅጽ",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
            }

            // Date & Month Row
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                StatusPill(
                    text = "ወር: $monthLabel",
                    containerColor = AuditSapphire.copy(alpha = 0.14f),
                    contentColor = AuditSapphire
                )
                Text(
                    text = "ቀን: ${primary?.countDate?.ifBlank { "____/____/____" } ?: "____/____/____"}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            HorizontalDivider(color = borderColor)

            // Exact 3 Metadata Rows from the photo
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MetadataPairRow(
                    leftLabel = "የተረካቢው ስም",
                    leftVal = primary?.receiverName?.ifBlank { primary.custodian }.orEmpty(),
                    rightLabel = "የአስረካቢ ስም",
                    rightVal = primary?.giverName.orEmpty()
                )
                MetadataPairRow(
                    leftLabel = "የአገልግሎት ክፍል",
                    leftVal = deptName,
                    rightLabel = "የአገልግሎት ክፍል",
                    rightVal = primary?.giverDepartment.orEmpty()
                )
                MetadataPairRow(
                    leftLabel = "የሥራ መደብ",
                    leftVal = primary?.jobPosition.orEmpty(),
                    rightLabel = "የዕቃ ግምጃ ቤት / ንብረት ክፍል",
                    rightVal = primary?.storeOffice.orEmpty()
                )
            }

            // Monthly Owner Verification Status Pill
            if (primary != null) {
                val allVerified = assets.all { it.monthlyCheckStatus == "verified" }
                val hasIssue = assets.any { it.monthlyCheckStatus == "issue_found" }
                val checkColor = when {
                    hasIssue -> AlertCrimson
                    allVerified -> ComplianceEmerald
                    else -> HeritageGold
                }
                val checkText = when {
                    hasIssue -> "የኃላፊ ወርሃዊ ፍተሻ: ችግር ተገኝቷል"
                    allVerified -> "የኃላፊ ወርሃዊ ፍተሻ: ተረጋግጧል ✓"
                    else -> "የኃላፊ ወርሃዊ ፍተሻ: በመጠባበቅ ላይ"
                }
                StatusPill(
                    text = checkText + (primary.monthlyCheckedDate.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""),
                    containerColor = checkColor.copy(alpha = 0.15f),
                    contentColor = checkColor
                )
            }

            // Exact 10-Column Official Paper Table (Horizontally Scrollable)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .border(1.dp, borderColor)
            ) {
                // Table Header
                Row(modifier = Modifier.background(headerBg)) {
                    FormTableCell("ተ.ቁ", 44.dp, isHeader = true, borderColor = borderColor)
                    FormTableCell("የዕቃው / የንብረቱ ዓይነት", 165.dp, isHeader = true, borderColor = borderColor)
                    FormTableCell("የፋብሪካ ቁጥር", 96.dp, isHeader = true, borderColor = borderColor)
                    FormTableCell("የምዝገባ ቁጥር", 96.dp, isHeader = true, borderColor = borderColor)
                    FormTableCell("መለኪያ", 68.dp, isHeader = true, borderColor = borderColor)
                    FormTableCell("ብዛት", 58.dp, isHeader = true, borderColor = borderColor)
                    FormTableCell("ያንዱ ዋጋ", 82.dp, isHeader = true, borderColor = borderColor)
                    FormTableCell("ጠቅላላ ዋጋ", 92.dp, isHeader = true, borderColor = borderColor)
                    FormTableCell("ንብረቱ ያለበት ሁኔታ", 108.dp, isHeader = true, borderColor = borderColor)
                    FormTableCell("የተረካቢ ማረጋገጫ", 96.dp, isHeader = true, borderColor = borderColor)
                    if (canManage) {
                        FormTableCell("ድርጊት", 90.dp, isHeader = true, borderColor = borderColor)
                    }
                }

                if (assets.isEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    ) {
                        Text(
                            text = "በዚህ ክፍል እና ወር የተመዘገበ ንብረት የለም። «+ ረድፍ / ንብረት ጨምር» በመጫን ቅጹን ይሙሉ።",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    assets.forEachIndexed { idx, item ->
                        val rowBg = if (idx % 2 == 1) rowAltBg else MaterialTheme.colorScheme.surface
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .background(rowBg)
                                .clickable(enabled = canManage) { onEditRow(item) }
                        ) {
                            FormTableCell("${idx + 1}", 44.dp, borderColor = borderColor, alignCenter = true)
                            FormTableCell(item.itemName, 165.dp, borderColor = borderColor)
                            FormTableCell(item.factoryNumber.ifBlank { "—" }, 96.dp, borderColor = borderColor, alignCenter = true)
                            FormTableCell(item.registrationNumber.ifBlank { item.itemCode.ifBlank { "—" } }, 96.dp, borderColor = borderColor, alignCenter = true)
                            FormTableCell(item.unit.ifBlank { "ቁጥር" }, 68.dp, borderColor = borderColor, alignCenter = true)
                            FormTableCell("${item.currentBalanceQty}", 58.dp, borderColor = borderColor, alignCenter = true)
                            FormTableCell(
                                if (item.unitValueBirr > 0.0) String.format(java.util.Locale.US, "%.2f", item.unitValueBirr) else "—",
                                82.dp,
                                borderColor = borderColor,
                                alignCenter = true
                            )
                            FormTableCell(
                                if (item.totalValueBirr > 0.0) String.format(java.util.Locale.US, "%.2f", item.totalValueBirr) else "—",
                                92.dp,
                                borderColor = borderColor,
                                alignCenter = true
                            )
                            FormTableCell(assetConditionLabel(item.condition), 108.dp, borderColor = borderColor, alignCenter = true)
                            FormTableCell(
                                item.receiverSignature.ifBlank { if (item.handoverSigned) "ተረጋግጧል ✓" else "—" },
                                96.dp,
                                borderColor = borderColor,
                                alignCenter = true
                            )
                            if (canManage) {
                                Row(
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .width(90.dp)
                                        .heightIn(min = 44.dp)
                                        .border(0.5.dp, borderColor)
                                ) {
                                    IconButton(
                                        onClick = { onEditRow(item) },
                                        modifier = Modifier
                                            .size(36.dp)
                                            .testTag("edit_dev_asset_${item.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Edit,
                                            contentDescription = "አስተካክል",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    if (isOwner) {
                                        IconButton(
                                            onClick = { onDeleteRow(item) },
                                            modifier = Modifier
                                                .size(36.dp)
                                                .testTag("delete_dev_asset_${item.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.DeleteOutline,
                                                contentDescription = "ሰርዝ",
                                                tint = AlertCrimson,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (canManage) {
                Button(
                    onClick = onAddRow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("add_dept_property_row_btn")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("አዲስ ረድፍ / ንብረት ጨምር")
                }
            }

            HorizontalDivider(color = borderColor)

            // Exact Bottom Signatures from the photo
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MetadataPairRow(
                    leftLabel = "የተረካቢው ስም / ማረጋገጫ",
                    leftVal = listOfNotNull(
                        primary?.receiverName?.takeIf { it.isNotBlank() },
                        primary?.receiverSignature?.takeIf { it.isNotBlank() }
                    ).joinToString(" / "),
                    rightLabel = "የአስረካቢ ስም / ማረጋገጫ",
                    rightVal = listOfNotNull(
                        primary?.giverName?.takeIf { it.isNotBlank() },
                        primary?.giverSignature?.takeIf { it.isNotBlank() }
                    ).joinToString(" / ")
                )
                Text(
                    text = "ታዛቢ 1. ${primary?.observerOne?.ifBlank { "________________" } ?: "________________"}   2. ${primary?.observerTwo?.ifBlank { "________________" } ?: "________________"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Verbatim Official Notice
            Surface(
                color = HeritageGold.copy(alpha = 0.10f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = OFFICIAL_ASSET_FORM_NOTICE,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(8.dp)
                )
            }
        }
    }
}

@Composable
private fun MetadataPairRow(
    leftLabel: String,
    leftVal: String,
    rightLabel: String,
    rightVal: String
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = "$leftLabel: ${leftVal.ifBlank { "________" }}",
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = "$rightLabel: ${rightVal.ifBlank { "________" }}",
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun FormTableCell(
    text: String,
    width: Dp,
    isHeader: Boolean = false,
    borderColor: androidx.compose.ui.graphics.Color,
    alignCenter: Boolean = false
) {
    Box(
        contentAlignment = if (alignCenter || isHeader) Alignment.Center else Alignment.CenterStart,
        modifier = Modifier
            .width(width)
            .heightIn(min = 44.dp)
            .border(0.5.dp, borderColor)
            .padding(horizontal = 6.dp, vertical = 6.dp)
    ) {
        Text(
            text = text,
            style = if (isHeader) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodySmall,
            fontWeight = if (isHeader) FontWeight.Bold else FontWeight.Normal,
            textAlign = if (alignCenter || isHeader) TextAlign.Center else TextAlign.Start,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun DevelopmentAssetEditorDialog(
    initial: DevelopmentAsset?,
    departments: List<GibiGubaeDepartment>,
    defaultDeptId: String,
    defaultDeptName: String,
    defaultMonth: String,
    templateHeaderAsset: DevelopmentAsset? = null,
    onDismiss: () -> Unit,
    onSave: (DevelopmentAsset) -> Unit
) {
    val allDepts = departments.ifEmpty { SeedData.officialDepartments() }
    val initDeptId = initial?.departmentId?.ifBlank { defaultDeptId } ?: defaultDeptId.ifBlank { allDepts.first().id }
    val initDeptName = initial?.departmentName?.ifBlank {
        allDepts.firstOrNull { it.id == initDeptId }?.amharicName ?: defaultDeptName
    } ?: defaultDeptName.ifBlank { allDepts.first().amharicName }

    var selectedDeptId by remember(initial, defaultDeptId) { mutableStateOf(initDeptId) }
    var selectedDeptName by remember(initial, defaultDeptName) { mutableStateOf(initDeptName) }
    var trackingMonth by remember(initial, defaultMonth) {
        mutableStateOf(initial?.trackingMonth?.ifBlank { defaultMonth } ?: defaultMonth.ifBlank { EthiopianTrackingMonths.first() })
    }
    var countDate by remember(initial, templateHeaderAsset) {
        mutableStateOf(initial?.countDate?.ifBlank { templateHeaderAsset?.countDate.orEmpty() }?.ifBlank { "10-05-18" } ?: "10-05-18")
    }
    var itemName by remember(initial) { mutableStateOf(initial?.itemName.orEmpty()) }
    var factoryNumber by remember(initial) { mutableStateOf(initial?.factoryNumber.orEmpty()) }
    var registrationNumber by remember(initial) { mutableStateOf(initial?.registrationNumber?.ifBlank { initial.itemCode }.orEmpty()) }
    var unit by remember(initial) { mutableStateOf(initial?.unit?.ifBlank { "ቁጥር" } ?: "ቁጥር") }
    var qtyText by remember(initial) { mutableStateOf((initial?.currentBalanceQty?.takeIf { it > 0L } ?: 1L).toString()) }
    var unitValue by remember(initial) { mutableStateOf(initial?.unitValueBirr?.takeIf { it > 0.0 }?.toString().orEmpty()) }
    var condition by remember(initial) {
        val raw = initial?.condition.orEmpty()
        mutableStateOf(if (raw in listOf("good", "needs_repair", "damaged", "missing")) raw else "good")
    }
    var receiverName by remember(initial, templateHeaderAsset) {
        mutableStateOf(initial?.receiverName?.ifBlank { initial.custodian } ?: templateHeaderAsset?.receiverName?.ifBlank { templateHeaderAsset.custodian }.orEmpty())
    }
    var giverName by remember(initial, templateHeaderAsset) {
        mutableStateOf(initial?.giverName ?: templateHeaderAsset?.giverName.orEmpty())
    }
    var giverDepartment by remember(initial, templateHeaderAsset) {
        mutableStateOf(initial?.giverDepartment ?: templateHeaderAsset?.giverDepartment?.ifBlank { "ንብረት ክፍል" } ?: "ንብረት ክፍል")
    }
    var jobPosition by remember(initial, templateHeaderAsset) {
        mutableStateOf(initial?.jobPosition ?: templateHeaderAsset?.jobPosition.orEmpty())
    }
    var storeOffice by remember(initial, templateHeaderAsset) {
        mutableStateOf(initial?.storeOffice ?: templateHeaderAsset?.storeOffice?.ifBlank { "የግቢ ጉባኤ ዕቃ ግምጃ ቤት" } ?: "የግቢ ጉባኤ ዕቃ ግምጃ ቤት")
    }
    var receiverSignature by remember(initial, templateHeaderAsset) {
        mutableStateOf(initial?.receiverSignature ?: templateHeaderAsset?.receiverSignature.orEmpty())
    }
    var giverSignature by remember(initial, templateHeaderAsset) {
        mutableStateOf(initial?.giverSignature ?: templateHeaderAsset?.giverSignature.orEmpty())
    }
    var observerOne by remember(initial, templateHeaderAsset) {
        mutableStateOf(initial?.observerOne ?: templateHeaderAsset?.observerOne.orEmpty())
    }
    var observerTwo by remember(initial, templateHeaderAsset) {
        mutableStateOf(initial?.observerTwo ?: templateHeaderAsset?.observerTwo.orEmpty())
    }
    var handoverSigned by remember(initial, templateHeaderAsset) {
        mutableStateOf(initial?.handoverSigned ?: templateHeaderAsset?.handoverSigned ?: false)
    }
    var notes by remember(initial) { mutableStateOf(initial?.notes.orEmpty()) }

    val qtyVal = qtyText.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    val unitPriceVal = unitValue.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val totalVal = qtyVal * unitPriceVal

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initial != null) "የንብረት መረከቢያ ቅጽ አስተካክል" else "ቋሚ ንብረት መረከቢያ ቅጽ ሙላ",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text("የአገልግሎት ክፍል *", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(allDepts, key = { "ed_dept_${it.id}" }) { d ->
                        FilterChip(
                            selected = selectedDeptId == d.id,
                            onClick = {
                                selectedDeptId = d.id
                                selectedDeptName = d.amharicName
                            },
                            label = { Text(d.amharicName, maxLines = 1) }
                        )
                    }
                }

                Text("ወርሃዊ ቆጠራ ወር", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(EthiopianTrackingMonths, key = { "ed_m_$it" }) { m ->
                        FilterChip(
                            selected = trackingMonth == m,
                            onClick = { trackingMonth = m },
                            label = { Text(m) }
                        )
                    }
                }

                OutlinedTextField(
                    value = countDate,
                    onValueChange = { countDate = it },
                    label = { Text("ቀን") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = itemName,
                    onValueChange = { itemName = it },
                    label = { Text("የዕቃው / የንብረቱ ዓይነት *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = factoryNumber,
                        onValueChange = { factoryNumber = it },
                        label = { Text("የፋብሪካ ቁጥር") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = registrationNumber,
                        onValueChange = { registrationNumber = it },
                        label = { Text("የምዝገባ ቁጥር") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = unit,
                        onValueChange = { unit = it },
                        label = { Text("መለኪያ") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it },
                        label = { Text("ብዛት") },
                        singleLine = true,
                        modifier = Modifier.weight(0.8f)
                    )
                    OutlinedTextField(
                        value = unitValue,
                        onValueChange = { unitValue = it },
                        label = { Text("ያንዱ ዋጋ") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = "ጠቅላላ ዋጋ: ${MediaAndExportUtils.formatBirr(totalVal)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = ComplianceEmerald,
                    fontWeight = FontWeight.Bold
                )

                Text("ንብረቱ ያለበት ሁኔታ", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "good" to "ጥሩ",
                        "needs_repair" to "ጥገና የሚሻ",
                        "damaged" to "የተጎዳ",
                        "missing" to "የጠፋ"
                    ).forEach { (k, l) ->
                        item(key = "cond_$k") {
                            FilterChip(
                                selected = condition == k,
                                onClick = { condition = k },
                                label = { Text(l) }
                            )
                        }
                    }
                }

                HorizontalDivider()
                Text("የርክክብ ዝርዝርና ማረጋገጫዎች", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = receiverName,
                        onValueChange = { receiverName = it },
                        label = { Text("የተረካቢው ስም") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = giverName,
                        onValueChange = { giverName = it },
                        label = { Text("የአስረካቢ ስም") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = jobPosition,
                        onValueChange = { jobPosition = it },
                        label = { Text("የሥራ መደብ") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = giverDepartment,
                        onValueChange = { giverDepartment = it },
                        label = { Text("የአስረካቢ ክፍል") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = storeOffice,
                    onValueChange = { storeOffice = it },
                    label = { Text("የዕቃ ግምጃ ቤት / ንብረት ክፍል") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = receiverSignature,
                        onValueChange = { receiverSignature = it },
                        label = { Text("የተረካቢ ማረጋገጫ") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = giverSignature,
                        onValueChange = { giverSignature = it },
                        label = { Text("የአስረካቢ ማረጋገጫ") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = observerOne,
                        onValueChange = { observerOne = it },
                        label = { Text("ታዛቢ 1 ስምና ማረጋገጫ") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = observerTwo,
                        onValueChange = { observerTwo = it },
                        label = { Text("ታዛቢ 2 ስምና ማረጋገጫ") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = handoverSigned, onCheckedChange = { handoverSigned = it })
                    Text("የንብረት ርክክብ ተረጋግጧል", style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("ተጨማሪ ማስታወሻ") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val regCode = registrationNumber.trim().ifBlank { "AST-${System.currentTimeMillis() % 10000}" }
                    onSave(
                        DevelopmentAsset(
                            id = initial?.id.orEmpty(),
                            departmentId = selectedDeptId,
                            departmentName = selectedDeptName,
                            trackingMonth = trackingMonth,
                            itemCode = regCode,
                            itemName = itemName.trim(),
                            category = selectedDeptName.ifBlank { "ቋሚ ንብረት" },
                            factoryNumber = factoryNumber.trim(),
                            registrationNumber = registrationNumber.trim(),
                            unit = unit.trim().ifBlank { "ቁጥር" },
                            openingQty = qtyVal,
                            addedQty = 0L,
                            damagedOrDisposedQty = 0L,
                            currentBalanceQty = qtyVal,
                            unitValueBirr = unitPriceVal,
                            totalValueBirr = totalVal,
                            custodian = receiverName.trim(),
                            receiverName = receiverName.trim(),
                            giverName = giverName.trim(),
                            giverDepartment = giverDepartment.trim(),
                            jobPosition = jobPosition.trim(),
                            storeOffice = storeOffice.trim(),
                            receiverSignature = receiverSignature.trim(),
                            giverSignature = giverSignature.trim(),
                            observerOne = observerOne.trim(),
                            observerTwo = observerTwo.trim(),
                            condition = condition,
                            countDate = countDate.trim(),
                            handoverSigned = handoverSigned || receiverSignature.isNotBlank(),
                            monthlyCheckStatus = initial?.monthlyCheckStatus?.ifBlank { "pending" } ?: "pending",
                            monthlyCheckNotes = initial?.monthlyCheckNotes.orEmpty(),
                            monthlyCheckedDate = initial?.monthlyCheckedDate.orEmpty(),
                            notes = notes.trim()
                        )
                    )
                },
                enabled = itemName.isNotBlank(),
                modifier = Modifier.testTag("save_dev_asset_btn")
            ) { Text("አስቀምጥ") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("ይቅር") }
        }
    )
}

@Composable
fun OwnerMonthlyPropertyCheckDialog(
    departmentName: String,
    monthLabel: String,
    itemCount: Int,
    initialStatus: String,
    initialNotes: String,
    initialDate: String,
    onDismiss: () -> Unit,
    onConfirm: (status: String, checkDate: String, notes: String) -> Unit
) {
    var status by remember { mutableStateOf(initialStatus.ifBlank { "verified" }) }
    var checkDate by remember { mutableStateOf(initialDate.ifBlank { "2019-06-30" }) }
    var notes by remember { mutableStateOf(initialNotes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "የኃላፊ ወርሃዊ ንብረት ፍተሻ",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "$departmentName • ወር: $monthLabel ($itemCount ንብረቶች)",
                    style = MaterialTheme.typography.bodySmall,
                    color = AuditSapphire,
                    fontWeight = FontWeight.SemiBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "verified" to "ተረጋግጧል ✓",
                        "issue_found" to "ችግር አለ",
                        "pending" to "በመጠባበቅ"
                    ).forEach { (k, l) ->
                        FilterChip(
                            selected = status == k,
                            onClick = { status = k },
                            label = { Text(l) }
                        )
                    }
                }
                OutlinedTextField(
                    value = checkDate,
                    onValueChange = { checkDate = it },
                    label = { Text("የፍተሻ ቀን") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("የኃላፊ የወርሃዊ ፍተሻ አስተያየት") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(status, checkDate.trim(), notes.trim()) },
                modifier = Modifier.testTag("confirm_owner_monthly_check_btn")
            ) { Text("ፍተሻ አስቀምጥ") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("ይቅር") }
        }
    )
}
