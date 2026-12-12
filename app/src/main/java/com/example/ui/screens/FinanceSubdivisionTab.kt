package com.example.ui.screens

import java.util.Locale
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.ui.components.*
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold
import com.example.ui.viewmodel.ExecutiveMetrics
import com.example.utils.MediaAndExportUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class FinanceSubTab(val label: String) {
    LEDGER("ገቢ/ወጪ"),
    LEDGER_REPORT("ገቢ/ወጪ ሪፖርት"),
    BUDGET("በጀት"),
    REPORT("ሪፖርት"),
    FIXED_ASSETS("ቋሚ ንብረት"),
    DEV_ASSETS("የግቢ ጉባኤ ክፍላት ንብረት ቆጠራ")
}

/**
 * Module 3.2: Finance Audit Sub-Division (ፋይናንስ ኦዲት)
 * Role-based visibility:
 * - Owner / Admin: All 6 sub-tabs (including በጀት) with full editing (delete Owner-only).
 * - Auditor: Hides ገቢ/ወጪ, በጀት, and ሪፖርት (shows ቋሚ ንብረት, የግቢ ጉባኤ ክፍላት ንብረት ቆጠራ, 3.1–3.9 read-only).
 * - Sira Asfetsami: Shows በጀት, ቋሚ ንብረት & የግቢ ጉባኤ ክፍላት ንብረት ቆጠራ.
 * - Maekel: Read-only; Final Report CTA hidden.
 */
@Composable
fun FinanceSubdivisionTab(
    profile: UserProfile,
    settings: SystemSettings,
    metrics: ExecutiveMetrics,
    departments: List<GibiGubaeDepartment>,
    budgetRequests: List<BudgetRequest> = emptyList(),
    openBudgetTrigger: Int = 0,
    ledger: List<FinanceLedgerEntry>,
    assets: List<FixedAsset>,
    developmentAssets: List<DevelopmentAsset> = emptyList(),
    onUpdateGaBudget: (newBudget: Double, minutesRef: String) -> Unit = { _, _ -> },
    onUpdateDepartmentBudgetFromFile: (deptId: String, allocatedBudget: Double, fileName: String, intendedAim: String, fileSummary: String) -> Unit = { _, _, _, _, _ -> },
    onCreateBudgetRequest: (BudgetRequest) -> Unit = {},
    onReviewBudgetRequest: (id: String, status: String?, compliant: Boolean, notes: String) -> Unit = { _, _, _, _ -> },
    onAttachBudgetRequestPhoto: (id: String, photoBase64: String) -> Unit = { _, _ -> },
    onAddLedgerEntry: (FinanceLedgerEntry) -> Unit,
    onUpdateLedgerEntry: (entryId: String, entry: FinanceLedgerEntry) -> Unit = { _, _ -> },
    onAttachLedgerPhoto: (entryId: String, photoBase64: String) -> Unit = { _, _ -> },
    onDeleteLedgerEntry: (entryId: String) -> Unit = {},
    onToggleSettled: (entryId: String, settled: Boolean) -> Unit,
    onAddFixedAsset: (FixedAsset) -> Unit,
    onUpdateAsset: (id: String, condition: String, signed: Boolean, trimesterDate: String, yearEnd: Boolean) -> Unit,
    onUpdateFixedAssetFull: (id: String, asset: FixedAsset) -> Unit = { _, _ -> },
    onDeleteFixedAsset: (id: String) -> Unit = {},
    onAddDevelopmentAsset: (DevelopmentAsset) -> Unit = {},
    onUpdateDevelopmentAsset: (String, DevelopmentAsset) -> Unit = { _, _ -> },
    onDeleteDevelopmentAsset: (String) -> Unit = {},
    onOpenFinalReport: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isOwner = profile.role == UserRoles.OWNER
    val canManage = isOwner || profile.role == UserRoles.ADMIN
    val showFinalReportCta = canManage

    val visibleTabs = remember(profile.role) {
        when (profile.role) {
            UserRoles.AUDITOR -> listOf(FinanceSubTab.FIXED_ASSETS, FinanceSubTab.DEV_ASSETS)
            UserRoles.SIRA_ASFETSAMI -> listOf(FinanceSubTab.BUDGET, FinanceSubTab.FIXED_ASSETS, FinanceSubTab.DEV_ASSETS)
            else -> listOf(
                FinanceSubTab.LEDGER,
                FinanceSubTab.LEDGER_REPORT,
                FinanceSubTab.BUDGET,
                FinanceSubTab.REPORT,
                FinanceSubTab.FIXED_ASSETS,
                FinanceSubTab.DEV_ASSETS
            )
        }
    }

    var selectedTab by remember(profile.role) { mutableStateOf(visibleTabs.first()) }
    LaunchedEffect(openBudgetTrigger) {
        if (openBudgetTrigger > 0 && FinanceSubTab.BUDGET in visibleTabs) {
            selectedTab = FinanceSubTab.BUDGET
        }
    }
    if (selectedTab !in visibleTabs) {
        selectedTab = visibleTabs.first()
    }

    var showAddLedgerDialog by remember { mutableStateOf(false) }
    var editingLedgerEntry by remember { mutableStateOf<FinanceLedgerEntry?>(null) }
    var deletingLedgerEntry by remember { mutableStateOf<FinanceLedgerEntry?>(null) }
    var previewLedgerPhotoBase64 by remember { mutableStateOf<String?>(null) }
    var ledgerPhotoTargetId by remember { mutableStateOf<String?>(null) }
    var ledgerPhotoTargetExisting by remember { mutableStateOf("") }
    var isUploadingLedgerPhoto by remember { mutableStateOf(false) }
    var showAddAssetDialog by remember { mutableStateOf(false) }
    var editingFixedAsset by remember { mutableStateOf<FixedAsset?>(null) }
    var deletingFixedAsset by remember { mutableStateOf<FixedAsset?>(null) }

    val existingLedgerPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(MediaAndExportUtils.MAX_MULTI_PHOTOS)
    ) { uris ->
        val targetId = ledgerPhotoTargetId
        val existingRaw = ledgerPhotoTargetExisting
        ledgerPhotoTargetId = null
        ledgerPhotoTargetExisting = ""
        if (uris.isNotEmpty() && !targetId.isNullOrBlank()) {
            scope.launch {
                isUploadingLedgerPhoto = true
                val combined = withContext(Dispatchers.Default) {
                    val existingList = MediaAndExportUtils.splitBase64Images(existingRaw)
                    val merged = MediaAndExportUtils.compressUrisToBase64ListParallel(
                        context = context,
                        uris = uris,
                        existingImages = existingList,
                        maxPhotos = MediaAndExportUtils.MAX_MULTI_PHOTOS
                    )
                    MediaAndExportUtils.joinBase64Images(merged, MediaAndExportUtils.MAX_MULTI_PHOTOS)
                }
                isUploadingLedgerPhoto = false
                if (combined.isNotBlank()) {
                    onAttachLedgerPhoto(targetId, combined)
                }
            }
        }
    }

    var selectedPropMonth by remember { mutableStateOf("ALL") }
    var selectedPropDeptId by remember { mutableStateOf("ALL") }
    var showDevAssetDialog by remember { mutableStateOf(false) }
    var editingDevAsset by remember { mutableStateOf<DevelopmentAsset?>(null) }
    var devAssetDefaultDeptId by remember { mutableStateOf("") }
    var devAssetDefaultDeptName by remember { mutableStateOf("") }
    var devAssetDefaultMonth by remember { mutableStateOf(EthiopianTrackingMonths.first()) }
    var devAssetTemplateHeader by remember { mutableStateOf<DevelopmentAsset?>(null) }
    var deletingDevAsset by remember { mutableStateOf<DevelopmentAsset?>(null) }
    var monthlyCheckTarget by remember { mutableStateOf<Triple<String, String, List<DevelopmentAsset>>?>(null) }

    var showPresentationMode by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            visibleTabs.forEach { tab ->
                FilterChip(
                    selected = selectedTab == tab,
                    onClick = { selectedTab = tab },
                    label = { Text(tab.label) },
                    modifier = Modifier.testTag("finance_subtab_${tab.name.lowercase()}")
                )
            }
        }

        if (selectedTab == FinanceSubTab.BUDGET) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                BudgetTrackingScreen(
                    profile = profile,
                    settings = settings,
                    metrics = metrics,
                    departments = departments,
                    budgetRequests = budgetRequests,
                    onUpdateGaBudget = onUpdateGaBudget,
                    onUpdateDepartmentBudgetFromFile = onUpdateDepartmentBudgetFromFile,
                    onCreateBudgetRequest = onCreateBudgetRequest,
                    onReviewBudgetRequest = onReviewBudgetRequest,
                    onAttachBudgetRequestPhoto = onAttachBudgetRequestPhoto
                )
            }
        } else if (selectedTab == FinanceSubTab.LEDGER_REPORT) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                FinanceLedgerReportTableTab(
                    settings = settings,
                    ledger = ledger,
                    canManage = canManage,
                    onAddLedgerClick = {
                        editingLedgerEntry = null
                        showAddLedgerDialog = true
                    },
                    onEditLedgerEntry = { entry ->
                        editingLedgerEntry = entry
                        showAddLedgerDialog = true
                    },
                    onPreviewReceiptPhoto = { previewLedgerPhotoBase64 = it }
                )
            }
        } else {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when (selectedTab) {
                FinanceSubTab.BUDGET, FinanceSubTab.LEDGER_REPORT -> Unit
                FinanceSubTab.LEDGER -> {
                    item {
                        SectionHeader(
                            title = "የገቢና ወጪ ደረሰኝ መዝገብ (${ledger.size})",
                            subtitle = "ከዕቅድ ውጭ ቁጥጥር እና ወጪ ማወራረጃ",
                            actionLabel = if (canManage) "+ አዲስ መዝገብ" else null,
                            onAction = if (canManage) {
                                {
                                    editingLedgerEntry = null
                                    showAddLedgerDialog = true
                                }
                            } else null
                        )
                    }
                    if (ledger.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.AutoMirrored.Filled.ReceiptLong,
                                title = "የፋይናንስ ደረሰኝ አልተመዘገበም",
                                message = "የፋሲካ፣ ገና፣ ዳቦ ወይም የክፍላት ገቢና ወጪ ደረሰኞችን ከፎቶ ጋር ይመዝግቡ።",
                                actionLabel = if (canManage) "ደረሰኝ መዝግብ" else null,
                                onAction = if (canManage) {
                                    {
                                        editingLedgerEntry = null
                                        showAddLedgerDialog = true
                                    }
                                } else null
                            )
                        }
                    } else {
                        items(
                            items = ledger,
                            key = { it.id },
                            contentType = { "ledger_entry_card" }
                        ) { entry ->
                            val isIncome = entry.entryType == "income"
                            val accent = when {
                                entry.unplannedFlag -> AlertCrimson
                                isIncome -> ComplianceEmerald
                                else -> HeritageGold
                            }
                            PortalCard(accentColor = accent) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(entry.category, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                    Text(
                                        "${if (isIncome) "+" else "-"}${MediaAndExportUtils.formatBirr(entry.amount)}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (isIncome) ComplianceEmerald else AlertCrimson,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("${entry.departmentName} • ${entry.entryDate}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(entry.description, style = MaterialTheme.typography.bodySmall)
                                val metaLine = remember(entry.minutesRef) {
                                    val receiptLabel = FinanceLedgerBankCodec.extractReceiptLabel(entry)
                                    val bankNameLabel = FinanceLedgerBankCodec.extractBankName(entry)
                                    val keWechiTemelashVal = FinanceLedgerBankCodec.extractKeWechiTemelash(entry)
                                    buildList {
                                        if (receiptLabel.isNotBlank()) add("ቃለ ጉባኤ / ደረሰኝ ቁ.: $receiptLabel")
                                        if (bankNameLabel.isNotBlank()) add("ባንክ: $bankNameLabel")
                                        if (keWechiTemelashVal > 0.0) add("ከወጪ ተመላሽ: ${MediaAndExportUtils.formatBirr(keWechiTemelashVal)}")
                                    }.joinToString(" • ")
                                }
                                if (metaLine.isNotBlank()) {
                                    Text(
                                        text = metaLine,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                val photoKey = remember(entry.id, entry.receiptPhotoBase64.length) {
                                    MediaAndExportUtils.fastImageCacheKey(entry.receiptPhotoBase64)
                                }
                                val receiptPhotos = remember(photoKey) {
                                    MediaAndExportUtils.splitBase64Images(entry.receiptPhotoBase64)
                                }
                                if (receiptPhotos.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    MultiPhotoGalleryPreview(
                                        base64Images = entry.receiptPhotoBase64,
                                        label = "የደረሰኝ ፎቶ",
                                        onPhotoClick = { previewLedgerPhotoBase64 = it },
                                        onRemovePhoto = if (canManage) { idxToRemove ->
                                            val remaining = receiptPhotos.filterIndexed { i, _ -> i != idxToRemove }
                                            onAttachLedgerPhoto(entry.id, MediaAndExportUtils.joinBase64Images(remaining))
                                        } else null
                                    )
                                }
                                if (canManage && receiptPhotos.size < MediaAndExportUtils.MAX_MULTI_PHOTOS) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    OutlinedButton(
                                        onClick = {
                                            ledgerPhotoTargetId = entry.id
                                            ledgerPhotoTargetExisting = entry.receiptPhotoBase64
                                            existingLedgerPhotoLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        enabled = !isUploadingLedgerPhoto,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("attach_ledger_photo_${entry.id}")
                                    ) {
                                        if (isUploadingLedgerPhoto && ledgerPhotoTargetId == entry.id) {
                                            CircularProgressIndicator(
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("ፎቶ በመጫን ላይ...")
                                        } else {
                                            Icon(Icons.Filled.AddAPhoto, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                if (receiptPhotos.isEmpty()) "የደረሰኝ ፎቶ ጫን (ብዙ ፎቶ ይቻላል)"
                                                else "+ ተጨማሪ ደረሰኝ ፎቶ (${receiptPhotos.size}/${MediaAndExportUtils.MAX_MULTI_PHOTOS})"
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.horizontalScroll(rememberScrollState())
                                ) {
                                    if (entry.unplannedFlag) {
                                        StatusPill("ከዕቅድ ውጭ!", AlertCrimson.copy(alpha = 0.2f), AlertCrimson)
                                    }
                                    if (receiptPhotos.isNotEmpty()) {
                                        StatusPill(
                                            "ደረሰኝ ፎቶ (${receiptPhotos.size}) ✓",
                                            MaterialTheme.colorScheme.secondaryContainer,
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                    if (!isIncome) {
                                        if (canManage) {
                                            FilterChip(
                                                selected = entry.settledFlag,
                                                onClick = { onToggleSettled(entry.id, !entry.settledFlag) },
                                                label = { Text(if (entry.settledFlag) "ተወራርዷል ✓" else "ወጪ ማወራረጃ") }
                                            )
                                        } else {
                                            StatusPill(
                                                text = if (entry.settledFlag) "ተወራርዷል ✓" else "ያልተወራረደ",
                                                containerColor = (if (entry.settledFlag) ComplianceEmerald else HeritageGold).copy(alpha = 0.2f),
                                                contentColor = if (entry.settledFlag) ComplianceEmerald else HeritageGold
                                            )
                                        }
                                    }
                                    if (canManage) {
                                        AssistChip(
                                            onClick = {
                                                editingLedgerEntry = entry
                                                showAddLedgerDialog = true
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Filled.Edit,
                                                    contentDescription = "አርትዕ",
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            label = { Text("አርትዕ") },
                                            modifier = Modifier.testTag("edit_ledger_entry_${entry.id}")
                                        )
                                    }
                                    if (isOwner) {
                                        IconButton(
                                            onClick = { deletingLedgerEntry = entry },
                                            modifier = Modifier
                                                .size(40.dp)
                                                .testTag("delete_ledger_entry_${entry.id}")
                                        ) {
                                            Icon(
                                                Icons.Filled.DeleteOutline,
                                                contentDescription = "የገቢ/ወጪ ደረሰኝ ሰርዝ",
                                                tint = AlertCrimson,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                FinanceSubTab.REPORT -> {
                    item {
                        PortalCard(accentColor = HeritageGold) {
                            Text("የጠቅላላ ጉባኤ የፋይናንስ ኦዲት ማጠቃለያ", style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("ጠቅላላ ገቢ: ${MediaAndExportUtils.formatBirr(metrics.totalIncome)}", style = MaterialTheme.typography.bodyLarge, color = ComplianceEmerald)
                            Text("ጠቅላላ ወጪ: ${MediaAndExportUtils.formatBirr(metrics.totalExpense)}", style = MaterialTheme.typography.bodyLarge, color = AlertCrimson)
                            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                            Text(
                                "የተጣራ ቀሪ ሒሳብ: ${MediaAndExportUtils.formatBirr(metrics.netFinanceBalance)}",
                                style = MaterialTheme.typography.titleMedium,
                                color = HeritageGold
                            )
                            Text("ከዕቅድ ውጭ ወጪዎች: ${metrics.unplannedExpenseCount}", style = MaterialTheme.typography.bodySmall)
                            if (showFinalReportCta) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(
                                    onClick = onOpenFinalReport,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("open_eotc_combined_final_report_btn")
                                ) {
                                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("መደበኛ የመጨረሻ ሪፖርት (ፋይናንስ እና ኢንስፔክሽን)")
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            val buildFinanceSections = {
                                listOf(
                                    "የሒሳብ ማጠቃለያ" to listOf(
                                        "የጸደቀ ዓመታዊ በጀት፡ ${MediaAndExportUtils.formatBirr(settings.gaApprovedBudget)}",
                                        "ጠቅላላ ገቢ፡ ${MediaAndExportUtils.formatBirr(metrics.totalIncome)}",
                                        "ጠቅላላ ወጪ፡ ${MediaAndExportUtils.formatBirr(metrics.totalExpense)}",
                                        "የተጣራ ቀሪ ሒሳብ፡ ${MediaAndExportUtils.formatBirr(metrics.netFinanceBalance)}",
                                        "ከዕቅድ ውጭ ወጪዎች ብዛት፡ ${metrics.unplannedExpenseCount}"
                                    ),
                                    "ዝርዝር ግብይቶች (${ledger.size})" to (
                                        listOf("ቀን | ዓይነት | ምድብ | መጠን | መግለጫ") +
                                            ledger.map {
                                                val typeLabel = if (it.entryType == "income") "ገቢ" else "ወጪ"
                                                "${it.entryDate} | $typeLabel | ${it.category} | ${MediaAndExportUtils.formatBirr(it.amount)} | ${it.description}"
                                            }
                                        )
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            ) {
                                OutlinedButton(
                                    onClick = { showPresentationMode = true },
                                    modifier = Modifier.testTag("ga_presentation_mode_btn")
                                ) {
                                    Icon(Icons.Filled.Slideshow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("ፈጣን እይታ")
                                }
                                val financeAttachments = remember(ledger) {
                                    ledger.filter { it.receiptPhotoBase64.isNotBlank() }.mapIndexed { idx, entry ->
                                        com.example.utils.ExportAttachment(
                                            label = "${if (entry.entryType == "income") "የገቢ" else "የወጪ"} ደረሰኝ — ${entry.departmentName.ifBlank { entry.category }} (${entry.entryDate})",
                                            fileName = "finance_receipt_${idx + 1}.jpg",
                                            mimeType = "image/jpeg",
                                            base64Image = entry.receiptPhotoBase64,
                                            notes = "${MediaAndExportUtils.formatBirr(entry.amount)} • ${entry.description.take(50)}"
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        MediaAndExportUtils.exportTextSectionsAsPdf(
                                            context = context,
                                            fileName = "WKU_Finance_Audit_Report",
                                            reportTitle = "የፋይናንስ ኦዲት ሪፖርት (ለጠቅላላ ጉባኤ)",
                                            fiscalYear = settings.fiscalYear,
                                            leaderTitle = settings.leaderTitle,
                                            leaderName = settings.leaderNamePlaceholder,
                                            sections = buildFinanceSections(),
                                            attachments = financeAttachments
                                        )
                                    }
                                ) { Text("ፒዲኤፍ") }
                                OutlinedButton(
                                    onClick = {
                                        MediaAndExportUtils.exportTextSectionsAsDocx(
                                            context = context,
                                            fileName = "WKU_Finance_Audit_Report",
                                            reportTitle = "የፋይናንስ ኦዲት ሪፖርት (ለጠቅላላ ጉባኤ)",
                                            fiscalYear = settings.fiscalYear,
                                            leaderTitle = settings.leaderTitle,
                                            leaderName = settings.leaderNamePlaceholder,
                                            sections = buildFinanceSections(),
                                            attachments = financeAttachments
                                        )
                                    },
                                    modifier = Modifier.testTag("export_finance_docx_btn")
                                ) { Text("ወርድ") }
                                OutlinedButton(
                                    onClick = {
                                        MediaAndExportUtils.exportCsvAndShare(
                                            context = context,
                                            fileName = "WKU_Finance_Ledger",
                                            headers = listOf("ቀን", "ዓይነት", "ምድብ", "ክፍል", "መጠን (ብር)", "ከዕቅድ ውጭ", "ተወራርዷል", "ቃለ ጉባኤ ቁጥር", "መግለጫ"),
                                            rows = ledger.map {
                                                listOf(
                                                    it.entryDate,
                                                    if (it.entryType == "income") "ገቢ" else "ወጪ",
                                                    it.category,
                                                    it.departmentName,
                                                    it.amount.toString(),
                                                    if (it.unplannedFlag) "አዎ" else "አይ",
                                                    if (it.settledFlag) "አዎ" else "አይ",
                                                    it.minutesRef,
                                                    it.description
                                                )
                                            },
                                            shareTitle = "የፋይናንስ ኦዲት መዝገብ",
                                            reportTitle = "የፋይናንስ ኦዲት መዝገብ",
                                            fiscalYear = settings.fiscalYear
                                        )
                                    }
                                ) { Text("ኤክሴል") }
                            }
                        }
                    }
                }
                FinanceSubTab.FIXED_ASSETS -> {
                    item {
                        SectionHeader(
                            title = "የቋሚ ንብረት መዝገብ (${assets.size})",
                            subtitle = "የ3 ወር ቆጠራ፣ ሰነድ ማውጣት እና የዓመት መጨረሻ ርክክብ",
                            actionLabel = if (canManage) "+ ንብረት መዝግብ" else null,
                            onAction = if (canManage) { { showAddAssetDialog = true } } else null
                        )
                    }
                    if (assets.isNotEmpty()) {
                        item(key = "fixed_assets_export_bar") {
                            PortalCard(accentColor = HeritageGold) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "ጠቅላላ ቋሚ ንብረት ብዛት: ${assets.sumOf { it.quantity }}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                val assetHeaders = listOf("ኮድ", "የንብረት ስም", "ምድብ", "ብዛት", "ሁኔታ", "ክፍል", "የቆጠራ ቀን", "ርክክብ ማረጋገጫ", "የማዕከል ርክክብ", "ማስታወሻ")
                                val assetRows = assets.map { a ->
                                    listOf(
                                        a.assetCode,
                                        a.assetName,
                                        a.category,
                                        a.quantity.toString(),
                                        assetConditionLabel(a.condition),
                                        a.assignedDepartment,
                                        a.trimesterCountDate.ifBlank { "—" },
                                        if (a.handoverSigned) "አዎ" else "አይ",
                                        if (a.yearEndCenterHandover) "አዎ" else "አይ",
                                        a.notes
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
                                                fileName = "WKU_Fixed_Assets_Registry",
                                                reportTitle = "የቋሚ ንብረት መዝገብ ሪፖርት",
                                                fiscalYear = settings.fiscalYear,
                                                leaderTitle = settings.leaderTitle,
                                                leaderName = settings.leaderNamePlaceholder,
                                                sections = listOf(
                                                    "ማጠቃለያ" to listOf(
                                                        "ጠቅላላ የንብረት ዓይነቶች፡ ${assets.size}",
                                                        "ጠቅላላ ብዛት፡ ${assets.sumOf { it.quantity }}",
                                                        "ርክክብ የተፈረመባቸው፡ ${assets.count { it.handoverSigned }}/${assets.size}",
                                                        "የዓመት መጨረሻ የማዕከል ርክክብ፡ ${assets.count { it.yearEndCenterHandover }}/${assets.size}"
                                                    ),
                                                    "ዝርዝር የቋሚ ንብረት መዝገብ" to (
                                                        listOf("ኮድ | ንብረት | ክፍል | ብዛት | ሁኔታ | ርክክብ") +
                                                            assets.map { a ->
                                                                "${a.assetCode} | ${a.assetName} | ${a.assignedDepartment} | ${a.quantity} | ${assetConditionLabel(a.condition)} | ${if (a.handoverSigned) "አዎ" else "አይ"}"
                                                            }
                                                        )
                                                )
                                            )
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("export_fixed_assets_pdf_btn")
                                    ) {
                                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("ፒዲኤፍ", maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            MediaAndExportUtils.exportTableAsDocx(
                                                context = context,
                                                fileName = "WKU_Fixed_Assets_Registry",
                                                reportTitle = "የቋሚ ንብረት መዝገብ ሪፖርት",
                                                fiscalYear = settings.fiscalYear,
                                                headers = assetHeaders,
                                                rows = assetRows,
                                                summaryLines = listOf(
                                                    "ጠቅላላ የንብረት ዓይነቶች፡ ${assets.size}",
                                                    "ጠቅላላ ብዛት፡ ${assets.sumOf { it.quantity }}",
                                                    "ርክክብ የተፈረመባቸው፡ ${assets.count { it.handoverSigned }}/${assets.size}"
                                                ),
                                                leaderTitle = settings.leaderTitle,
                                                leaderName = settings.leaderNamePlaceholder
                                            )
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("export_fixed_assets_docx_btn")
                                    ) {
                                        Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("ወርድ", maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            MediaAndExportUtils.exportCsvAndShare(
                                                context = context,
                                                fileName = "WKU_Fixed_Assets_Registry",
                                                headers = assetHeaders,
                                                rows = assetRows,
                                                shareTitle = "የቋሚ ንብረት መዝገብ",
                                                reportTitle = "የቋሚ ንብረት መዝገብ",
                                                fiscalYear = settings.fiscalYear
                                            )
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("export_fixed_assets_csv_btn")
                                    ) {
                                        Icon(Icons.Filled.TableView, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("ኤክሴል", maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                    if (assets.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Filled.Inventory2,
                                title = "ቋሚ ንብረት አልተመዘገበም",
                                message = "የድምፅ ማጉያ፣ ልብሰ ተክህኖ፣ የቢሮ ዕቃዎችና መጻሕፍትን በኮድ ይመዝግቡ።",
                                actionLabel = if (canManage) "ንብረት ጨምር" else null,
                                onAction = if (canManage) { { showAddAssetDialog = true } } else null
                            )
                        }
                    } else {
                        items(assets, key = { it.id }) { asset ->
                            PortalCard {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("[${asset.assetCode}] ${asset.assetName}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                    StatusPill(
                                        text = "ብዛት: ${asset.quantity}",
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Text(
                                    "${asset.category} • ${asset.assignedDepartment} • ሁኔታ: ${assetConditionLabel(asset.condition)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text("የ3 ወር ቆጠራ ቀን: ${asset.trimesterCountDate.ifBlank { "አልተቆጠረም" }}", style = MaterialTheme.typography.labelSmall)
                                if (asset.notes.isNotBlank()) {
                                    Text("ማስታወሻ: ${asset.notes}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.horizontalScroll(rememberScrollState())
                                ) {
                                    if (canManage) {
                                        FilterChip(
                                            selected = asset.handoverSigned,
                                            onClick = { onUpdateAsset(asset.id, asset.condition, !asset.handoverSigned, asset.trimesterCountDate, asset.yearEndCenterHandover) },
                                            label = { Text("ርክክብ ማረጋገጫ") }
                                        )
                                        FilterChip(
                                            selected = asset.yearEndCenterHandover,
                                            onClick = { onUpdateAsset(asset.id, asset.condition, asset.handoverSigned, asset.trimesterCountDate, !asset.yearEndCenterHandover) },
                                            label = { Text("የማዕከል ርክክብ") }
                                        )
                                    } else {
                                        StatusPill(
                                            text = if (asset.handoverSigned) "ርክክብ ተረጋግጧል ✓" else "ርክክብ ያልተረጋገጠ",
                                            containerColor = (if (asset.handoverSigned) ComplianceEmerald else HeritageGold).copy(alpha = 0.2f),
                                            contentColor = if (asset.handoverSigned) ComplianceEmerald else HeritageGold
                                        )
                                        StatusPill(
                                            text = if (asset.yearEndCenterHandover) "የማዕከል ርክክብ ✓" else "በክፍሉ እጅ",
                                            containerColor = (if (asset.yearEndCenterHandover) ComplianceEmerald else HeritageGold).copy(alpha = 0.2f),
                                            contentColor = if (asset.yearEndCenterHandover) ComplianceEmerald else HeritageGold
                                        )
                                    }
                                }
                                if (canManage || isOwner) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        if (canManage) {
                                            OutlinedButton(
                                                onClick = { editingFixedAsset = asset },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("edit_fixed_asset_${asset.id}")
                                            ) {
                                                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("አስተካክል")
                                            }
                                        }
                                        if (isOwner) {
                                            OutlinedButton(
                                                onClick = { deletingFixedAsset = asset },
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("delete_fixed_asset_${asset.id}")
                                            ) {
                                                Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("ሰርዝ")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                FinanceSubTab.DEV_ASSETS -> {
                    departmentPropertyInventoryItems(
                        assets = developmentAssets,
                        departments = departments,
                        settings = settings,
                        selectedMonth = selectedPropMonth,
                        selectedDeptId = selectedPropDeptId,
                        canManage = canManage,
                        isOwner = isOwner,
                        onSelectMonth = { selectedPropMonth = it },
                        onSelectDepartment = { selectedPropDeptId = it },
                        onAddClick = { deptId, deptName, month, templateAsset ->
                            editingDevAsset = null
                            devAssetDefaultDeptId = deptId
                            devAssetDefaultDeptName = deptName
                            devAssetDefaultMonth = month
                            devAssetTemplateHeader = templateAsset
                            showDevAssetDialog = true
                        },
                        onEditClick = { asset ->
                            editingDevAsset = asset
                            devAssetDefaultDeptId = asset.departmentId
                            devAssetDefaultDeptName = asset.departmentName
                            devAssetDefaultMonth = asset.trackingMonth.ifBlank { EthiopianTrackingMonths.first() }
                            devAssetTemplateHeader = asset
                            showDevAssetDialog = true
                        },
                        onOwnerMonthlyCheckClick = { deptName, monthLabel, targetAssets ->
                            monthlyCheckTarget = Triple(deptName, monthLabel, targetAssets)
                        },
                        onDeleteClick = { asset -> deletingDevAsset = asset },
                        onExportPdf = { deptTitle, monthLabel, list ->
                            val primary = list.firstOrNull()
                            MediaAndExportUtils.exportTextSectionsAsPdf(
                                context = context,
                                fileName = "WKU_Dept_Property_Handover_$monthLabel",
                                reportTitle = "ቋሚ ንብረት መረከቢያ ቅጽ — $deptTitle ($monthLabel)",
                                fiscalYear = settings.fiscalYear,
                                leaderTitle = settings.leaderTitle,
                                leaderName = settings.leaderNamePlaceholder,
                                sections = listOf(
                                    "የቅጹ ራስጌ" to listOf(
                                        "በኢትዮጵያ ኦርቶዶክስ ተዋሕዶ ቤተክርስቲያን በሰ/ት/ቤቶች ማ/መምሪያ",
                                        "ማኅበረ ቅዱሳን ወልቂጤ ማዕከል ዋና ግቢ ጉባኤ ልማት ተቋም አስተዳደር ክፍል",
                                        "የአገልግሎት ክፍል፡ $deptTitle | ወር፡ $monthLabel | ቀን፡ ${primary?.countDate?.ifBlank { "—" } ?: "—"}",
                                        "የተረካቢው ስም፡ ${primary?.receiverName?.ifBlank { primary.custodian }?.ifBlank { "—" } ?: "—"} | የአስረካቢ ስም፡ ${primary?.giverName?.ifBlank { "—" } ?: "—"}",
                                        "የሥራ መደብ፡ ${primary?.jobPosition?.ifBlank { "—" } ?: "—"} | የዕቃ ግምጃ ቤት/ንብረት ክፍል፡ ${primary?.storeOffice?.ifBlank { "—" } ?: "—"}"
                                    ),
                                    "የንብረት ዝርዝር ሰንጠረዥ (${list.size})" to (
                                        listOf("ተ.ቁ | የዕቃው ዓይነት | መለኪያ | ብዛት | ያንዱ ዋጋ | ጠቅላላ ዋጋ | ሁኔታ") +
                                            list.mapIndexed { idx, a ->
                                                "${idx + 1} | ${a.itemName} | ${a.unit} | ${a.currentBalanceQty} | ${MediaAndExportUtils.formatBirr(a.unitValueBirr)} | ${MediaAndExportUtils.formatBirr(a.totalValueBirr)} | ${assetConditionLabel(a.condition)}"
                                            }
                                        ),
                                    "ማረጋገጫዎችና የወርሃዊ ፍተሻ ሁኔታ" to listOf(
                                        "የተረካቢው ስምና ማረጋገጫ፡ ${primary?.receiverName.orEmpty()} ${primary?.receiverSignature.orEmpty()}",
                                        "የአስረካቢ ስምና ማረጋገጫ፡ ${primary?.giverName.orEmpty()} ${primary?.giverSignature.orEmpty()}",
                                        "ታዛቢ 1፡ ${primary?.observerOne?.ifBlank { "—" } ?: "—"} | ታዛቢ 2፡ ${primary?.observerTwo?.ifBlank { "—" } ?: "—"}",
                                        "የኃላፊ ወርሃዊ ፍተሻ ሁኔታ፡ ${monthlyStatusLabel(primary?.monthlyCheckStatus.orEmpty())} (${primary?.monthlyCheckedDate?.ifBlank { "—" } ?: "—"})",
                                        "ማስታወሻ፡- ንብረቱ ቢጠፋ ወይም ቢበላሽ በዕለቱ ለንብረት ክፍል/ ለሚመለከተው አካል እንዲያሳውቁ እንዲሁም ከንብረት ክፍል ፈቃድ ውጭ ለሌላ ተጠቃሚ ማስተላለፍ የተከለከለ ነው፡፡"
                                    )
                                )
                            )
                        },
                        onExportDocx = { deptTitle, monthLabel, list ->
                            val primary = list.firstOrNull()
                            MediaAndExportUtils.exportTableAsDocx(
                                context = context,
                                fileName = "WKU_Dept_Property_Handover_$monthLabel",
                                reportTitle = "ቋሚ ንብረት መረከቢያ ቅጽ — $deptTitle ($monthLabel)",
                                fiscalYear = settings.fiscalYear,
                                headers = listOf("ተ.ቁ", "የዕቃው ዓይነት", "ፋብሪካ ቁ.", "ምዝገባ ቁ.", "መለኪያ", "ብዛት", "ያንዱ ዋጋ", "ጠቅላላ ዋጋ", "ሁኔታ", "ማረጋገጫ"),
                                rows = list.mapIndexed { idx, a ->
                                    listOf(
                                        (idx + 1).toString(),
                                        a.itemName,
                                        a.factoryNumber.ifBlank { "—" },
                                        a.registrationNumber.ifBlank { a.itemCode }.ifBlank { "—" },
                                        a.unit,
                                        a.currentBalanceQty.toString(),
                                        MediaAndExportUtils.formatBirr(a.unitValueBirr),
                                        MediaAndExportUtils.formatBirr(a.totalValueBirr),
                                        assetConditionLabel(a.condition),
                                        a.receiverSignature.ifBlank { if (a.handoverSigned) "ተረጋግጧል" else "—" }
                                    )
                                },
                                summaryLines = listOf(
                                    "የአገልግሎት ክፍል፡ $deptTitle",
                                    "ወር፡ $monthLabel • ቀን፡ ${primary?.countDate?.ifBlank { "—" } ?: "—"}",
                                    "የተረካቢው ስም፡ ${primary?.receiverName?.ifBlank { primary.custodian }?.ifBlank { "—" } ?: "—"}",
                                    "የአስረካቢ ስም፡ ${primary?.giverName?.ifBlank { "—" } ?: "—"}",
                                    "የኃላፊ ወርሃዊ ፍተሻ ሁኔታ፡ ${monthlyStatusLabel(primary?.monthlyCheckStatus.orEmpty())}"
                                ),
                                leaderTitle = settings.leaderTitle,
                                leaderName = settings.leaderNamePlaceholder
                            )
                        },
                        onExportCsv = { deptTitle, monthLabel, list ->
                            MediaAndExportUtils.exportCsvAndShare(
                                context = context,
                                fileName = "WKU_Dept_Property_Inventory_$monthLabel",
                                headers = listOf(
                                    "ተ.ቁ", "ክፍል", "ወር", "ቀን", "የዕቃው ዓይነት",
                                    "የፋብሪካ ቁጥር", "የምዝገባ ቁጥር", "መለኪያ", "ብዛት",
                                    "ያንዱ ዋጋ", "ጠቅላላ ዋጋ", "ሁኔታ", "የተረካቢ ስም",
                                    "የተረካቢ ማረጋገጫ", "የአስረካቢ ስም", "የአስረካቢ ክፍል",
                                    "የሥራ መደብ", "ንብረት ክፍል", "ታዛቢ 1", "ታዛቢ 2",
                                    "የወርሃዊ ፍተሻ ሁኔታ", "የፍተሻ ቀን", "የፍተሻ ማስታወሻ", "ማስታወሻ"
                                ),
                                rows = list.mapIndexed { idx, a ->
                                    listOf(
                                        (idx + 1).toString(),
                                        a.departmentName.ifBlank { deptTitle },
                                        a.trackingMonth.ifBlank { monthLabel },
                                        a.countDate,
                                        a.itemName,
                                        a.factoryNumber,
                                        a.registrationNumber.ifBlank { a.itemCode },
                                        a.unit,
                                        a.currentBalanceQty.toString(),
                                        a.unitValueBirr.toString(),
                                        a.totalValueBirr.toString(),
                                        assetConditionLabel(a.condition),
                                        a.receiverName.ifBlank { a.custodian },
                                        a.receiverSignature.ifBlank { if (a.handoverSigned) "ተፈርሟል" else "" },
                                        a.giverName,
                                        a.giverDepartment,
                                        a.jobPosition,
                                        a.storeOffice,
                                        a.observerOne,
                                        a.observerTwo,
                                        monthlyStatusLabel(a.monthlyCheckStatus),
                                        a.monthlyCheckedDate,
                                        a.monthlyCheckNotes,
                                        a.notes
                                    )
                                },
                                shareTitle = "የ10ሩ ክፍላት ንብረት ቆጠራ",
                                reportTitle = "ቋሚ ንብረት መረከቢያ ቅጽ — $deptTitle ($monthLabel)",
                                fiscalYear = settings.fiscalYear
                            )
                        }
                    )
                }
            }
        }
        }
    }

    if (showAddLedgerDialog && canManage) {
        val editing = editingLedgerEntry
        val initialDeptIdx = remember(editing, departments) {
            if (editing == null) 0
            else departments.indexOfFirst {
                it.id == editing.departmentId || it.amharicName == editing.departmentName
            }.takeIf { it >= 0 } ?: 0
        }
        val initialReceiptRef = remember(editing) {
            editing?.let { FinanceLedgerBankCodec.extractReceiptLabel(it) }.orEmpty()
        }
        val initialBankName = remember(editing) {
            editing?.let { FinanceLedgerBankCodec.extractBankName(it) }.orEmpty()
        }
        val initialTemelashText = remember(editing) {
            val v = editing?.let { FinanceLedgerBankCodec.extractKeWechiTemelash(it) } ?: 0.0
            if (v > 0.0) {
                if (v % 1.0 == 0.0) v.toLong().toString() else String.format(Locale.US, "%.2f", v)
            } else ""
        }

        var entryType by remember(editing?.id) { mutableStateOf(editing?.entryType ?: "expense") }
        var category by remember(editing?.id) {
            mutableStateOf(editing?.category?.ifBlank { null } ?: SeedData.financeExpenseCategories.first())
        }
        var desc by remember(editing?.id) { mutableStateOf(editing?.description.orEmpty()) }
        var amount by remember(editing?.id) {
            mutableStateOf(
                editing?.amount?.takeIf { it > 0.0 }?.let {
                    if (it % 1.0 == 0.0) it.toLong().toString() else String.format(Locale.US, "%.2f", it)
                }.orEmpty()
            )
        }
        var date by remember(editing?.id) {
            mutableStateOf(editing?.entryDate?.ifBlank { null } ?: com.example.utils.EthiopianCalendarUtils.todayFormatted())
        }
        var minutesRef by remember(editing?.id) { mutableStateOf(initialReceiptRef) }
        var bankNameText by remember(editing?.id) { mutableStateOf(initialBankName) }
        var keWechiTemelashText by remember(editing?.id) { mutableStateOf(initialTemelashText) }
        var unplanned by remember(editing?.id) { mutableStateOf(editing?.unplannedFlag ?: false) }
        var photo by remember(editing?.id) { mutableStateOf(editing?.receiptPhotoBase64.orEmpty()) }
        var selectedDeptIdx by remember(editing?.id) { mutableIntStateOf(initialDeptIdx) }
        val selectedDept = departments.getOrNull(selectedDeptIdx)
        val parsedAmount = amount.replace(",", "").trim().toDoubleOrNull() ?: 0.0
        val parsedKeWechiTemelash = keWechiTemelashText.replace(",", "").trim().toDoubleOrNull()

        AlertDialog(
            onDismissRequest = {
                showAddLedgerDialog = false
                editingLedgerEntry = null
            },
            title = { Text(if (editing != null) "የገቢ/ወጪ ደረሰኝ አርትዕ" else "አዲስ የገቢ/ወጪ ደረሰኝ") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = entryType == "income", onClick = {
                            entryType = "income"
                            if (editing == null) category = SeedData.financeIncomeCategories.first()
                        }, label = { Text("ገቢ") })
                        FilterChip(selected = entryType == "expense", onClick = {
                            entryType = "expense"
                            if (editing == null) category = SeedData.financeExpenseCategories.first()
                        }, label = { Text("ወጪ") })
                    }
                    if (departments.isNotEmpty()) {
                        Text("ክፍል ይምረጡ:", style = MaterialTheme.typography.labelMedium)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            departments.forEachIndexed { idx, deptItem ->
                                FilterChip(
                                    selected = selectedDeptIdx == idx,
                                    onClick = { selectedDeptIdx = idx },
                                    label = { Text(deptItem.code.ifBlank { deptItem.amharicName.take(10) }) }
                                )
                            }
                        }
                        selectedDept?.let {
                            Text(
                                text = it.amharicName,
                                style = MaterialTheme.typography.labelSmall,
                                color = HeritageGold
                            )
                        }
                    }
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text("ምድብ") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        label = { Text("መጠን (ብር) *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("ledger_amount_input")
                    )
                    OutlinedTextField(
                        value = date,
                        onValueChange = { date = it },
                        label = { Text("ቀን") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("ዝርዝር መግለጫ *") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("ledger_desc_input")
                    )
                    OutlinedTextField(
                        value = minutesRef,
                        onValueChange = { minutesRef = it },
                        label = { Text("የቃለ ጉባኤ / ደረሰኝ ቁጥር") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = bankNameText,
                        onValueChange = { bankNameText = it },
                        label = { Text("የባንክ ስም (አማራጭ)") },
                        placeholder = { Text("ለምሳሌ፡ የኢትዮጵያ ንግድ ባንክ / CBE") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ledger_bank_name_input")
                    )
                    OutlinedTextField(
                        value = keWechiTemelashText,
                        onValueChange = { keWechiTemelashText = filterDecimalInput(it) },
                        label = { Text("ከወጪ ተመላሽ (ብር - አማራጭ)") },
                        placeholder = { Text("0.00") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ledger_ke_wechi_temelash_input")
                    )
                    if (entryType == "expense") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = unplanned, onCheckedChange = { unplanned = it })
                            Text("ከዕቅድ ውጭ ወጪ", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    PhotoAttachmentPicker(
                        label = "የደረሰኝ ፎቶ አያይዝ",
                        base64Image = photo,
                        onImagePicked = { photo = it },
                        testTag = "ledger_receipt_photo_picker"
                    )
                    if (desc.isBlank() || parsedAmount <= 0.0) {
                        Text(
                            text = "ለመመዝገብ መጠን (ከ0 በላይ) እና ዝርዝር መግለጫ ያስገቡ።",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val payload = FinanceLedgerEntry(
                            id = editing?.id.orEmpty(),
                            entryType = entryType,
                            category = category.trim().ifBlank {
                                if (entryType == "income") "ሌላ ገቢ" else "ሌላ ወጪ"
                            },
                            departmentId = selectedDept?.id?.ifBlank { "dept_finance_prop" } ?: (editing?.departmentId ?: "dept_finance_prop"),
                            departmentName = selectedDept?.amharicName?.ifBlank { "ሒሳብና ንብረት ክፍል" } ?: (editing?.departmentName ?: "ሒሳብና ንብረት ክፍል"),
                            description = desc.trim(),
                            amount = parsedAmount,
                            entryDate = date.trim().ifBlank { com.example.utils.EthiopianCalendarUtils.todayFormatted() },
                            minutesRef = FinanceLedgerBankCodec.encodeMinutesRef(
                                receiptRef = minutesRef,
                                bankName = bankNameText,
                                keWechiTemelash = parsedKeWechiTemelash
                            ),
                            unplannedFlag = entryType == "expense" && unplanned,
                            settledFlag = if (editing != null) editing.settledFlag else (entryType == "income"),
                            receiptPhotoBase64 = photo
                        )
                        if (editing != null && editing.id.isNotBlank()) {
                            onUpdateLedgerEntry(editing.id, payload)
                        } else {
                            onAddLedgerEntry(payload)
                        }
                        showAddLedgerDialog = false
                        editingLedgerEntry = null
                    },
                    enabled = desc.isNotBlank() && parsedAmount > 0.0,
                    modifier = Modifier.testTag("submit_ledger_entry_btn")
                ) { Text(if (editing != null) "ለውጥ አስቀምጥ" else "መዝግብ") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showAddLedgerDialog = false
                        editingLedgerEntry = null
                    }
                ) { Text("ይቅር") }
            }
        )
    }

    previewLedgerPhotoBase64?.let { rawBase64 ->
        val fullBitmap = rememberDecodedBase64Bitmap(rawBase64)
        AlertDialog(
            onDismissRequest = { previewLedgerPhotoBase64 = null },
            title = { Text("የገቢ/ወጪ ደረሰኝ ፎቶ") },
            text = {
                if (fullBitmap != null) {
                    Image(
                        bitmap = fullBitmap,
                        contentDescription = "የገቢ/ወጪ ደረሰኝ ፎቶ",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 220.dp, max = 420.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                }
            },
            confirmButton = {
                Button(onClick = { previewLedgerPhotoBase64 = null }) { Text("ዝጋ") }
            }
        )
    }

    deletingLedgerEntry?.let { target ->
        if (isOwner) {
            AlertDialog(
                onDismissRequest = { deletingLedgerEntry = null },
                title = { Text("የገቢ/ወጪ ደረሰኝ ይሰረዝ?") },
                text = {
                    Text(
                        "«${target.category} — ${MediaAndExportUtils.formatBirr(target.amount)}» ከፋይናንስ መዝገብ በቋሚነት ይሰረዛል።"
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onDeleteLedgerEntry(target.id)
                            deletingLedgerEntry = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson),
                        modifier = Modifier.testTag("confirm_delete_ledger_entry_btn")
                    ) { Text("ሰርዝ") }
                },
                dismissButton = {
                    TextButton(onClick = { deletingLedgerEntry = null }) { Text("ይቅር") }
                }
            )
        }
    }

    if (showAddAssetDialog && canManage) {
        var code by remember { mutableStateOf("WKU-AST-01") }
        var name by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("የድምፅና ሚዲያ ዕቃ") }
        var qty by remember { mutableStateOf("1") }
        var deptName by remember { mutableStateOf("ሒሳብና ንብረት ክፍል") }
        var countDate by remember { mutableStateOf(com.example.utils.EthiopianCalendarUtils.todayFormatted()) }

        AlertDialog(
            onDismissRequest = { showAddAssetDialog = false },
            title = { Text("አዲስ ቋሚ ንብረት መዝግብ") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("የንብረት ኮድ") })
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("የንብረት ስም *") })
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("ምድብ") })
                    OutlinedTextField(value = qty, onValueChange = { qty = it }, label = { Text("ብዛት") })
                    OutlinedTextField(value = deptName, onValueChange = { deptName = it }, label = { Text("የተረከበው ክፍል") })
                    OutlinedTextField(value = countDate, onValueChange = { countDate = it }, label = { Text("የ3 ወር ቆጠራ ቀን") })
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddFixedAsset(
                            FixedAsset(
                                assetCode = code,
                                assetName = name,
                                category = category,
                                quantity = qty.toLongOrNull() ?: 1L,
                                condition = "good",
                                assignedDepartment = deptName,
                                trimesterCountDate = countDate
                            )
                        )
                        showAddAssetDialog = false
                    },
                    enabled = name.isNotBlank()
                ) { Text("መዝግብ") }
            },
            dismissButton = { TextButton(onClick = { showAddAssetDialog = false }) { Text("ይቅር") } }
        )
    }

    editingFixedAsset?.let { target ->
        if (canManage) {
            var code by remember(target) { mutableStateOf(target.assetCode) }
            var name by remember(target) { mutableStateOf(target.assetName) }
            var category by remember(target) { mutableStateOf(target.category) }
            var qty by remember(target) { mutableStateOf(target.quantity.toString()) }
            var deptName by remember(target) { mutableStateOf(target.assignedDepartment) }
            var countDate by remember(target) { mutableStateOf(target.trimesterCountDate) }
            var condition by remember(target) { mutableStateOf(target.condition.ifBlank { "good" }) }
            var handoverSigned by remember(target) { mutableStateOf(target.handoverSigned) }
            var yearEnd by remember(target) { mutableStateOf(target.yearEndCenterHandover) }
            var notes by remember(target) { mutableStateOf(target.notes) }

            AlertDialog(
                onDismissRequest = { editingFixedAsset = null },
                title = { Text("ቋሚ ንብረት አስተካክል") },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    ) {
                        OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("የንብረት ኮድ") })
                        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("የንብረት ስም *") })
                        OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("ምድብ") })
                        OutlinedTextField(value = qty, onValueChange = { qty = it }, label = { Text("ብዛት") })
                        OutlinedTextField(value = deptName, onValueChange = { deptName = it }, label = { Text("የተረከበው ክፍል") })
                        OutlinedTextField(value = countDate, onValueChange = { countDate = it }, label = { Text("የ3 ወር ቆጠራ ቀን") })
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            listOf("good" to "ጥሩ", "needs_repair" to "ጥገና የሚሻ", "damaged" to "የተጎዳ", "missing" to "የጠፋ").forEach { (k, l) ->
                                FilterChip(selected = condition == k, onClick = { condition = k }, label = { Text(l) })
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = handoverSigned, onCheckedChange = { handoverSigned = it })
                            Text("ርክክብ ተረጋግጧል", style = MaterialTheme.typography.bodySmall)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = yearEnd, onCheckedChange = { yearEnd = it })
                            Text("የዓመት መጨረሻ የማዕከል ርክክብ", style = MaterialTheme.typography.bodySmall)
                        }
                        OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("ማስታወሻ") }, minLines = 2)
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onUpdateFixedAssetFull(
                                target.id,
                                target.copy(
                                    assetCode = code.trim(),
                                    assetName = name.trim(),
                                    category = category.trim(),
                                    quantity = qty.toLongOrNull()?.coerceAtLeast(0L) ?: target.quantity,
                                    condition = condition,
                                    assignedDepartment = deptName.trim(),
                                    trimesterCountDate = countDate.trim(),
                                    handoverSigned = handoverSigned,
                                    yearEndCenterHandover = yearEnd,
                                    notes = notes.trim()
                                )
                            )
                            editingFixedAsset = null
                        },
                        enabled = name.isNotBlank(),
                        modifier = Modifier.testTag("save_fixed_asset_edit_btn")
                    ) { Text("አስቀምጥ") }
                },
                dismissButton = {
                    TextButton(onClick = { editingFixedAsset = null }) { Text("ይቅር") }
                }
            )
        }
    }

    deletingFixedAsset?.let { target ->
        if (isOwner) {
            AlertDialog(
                onDismissRequest = { deletingFixedAsset = null },
                title = { Text("ቋሚ ንብረት ይሰረዝ?") },
                text = { Text("«[${target.assetCode}] ${target.assetName}» ከቋሚ ንብረት መዝገብ በቋሚነት ይሰረዛል።") },
                confirmButton = {
                    Button(
                        onClick = {
                            onDeleteFixedAsset(target.id)
                            deletingFixedAsset = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson),
                        modifier = Modifier.testTag("confirm_delete_fixed_asset_btn")
                    ) { Text("ሰርዝ") }
                },
                dismissButton = {
                    TextButton(onClick = { deletingFixedAsset = null }) { Text("ይቅር") }
                }
            )
        }
    }

    if (showDevAssetDialog && canManage) {
        DevelopmentAssetEditorDialog(
            initial = editingDevAsset,
            departments = departments,
            defaultDeptId = devAssetDefaultDeptId,
            defaultDeptName = devAssetDefaultDeptName,
            defaultMonth = devAssetDefaultMonth,
            templateHeaderAsset = devAssetTemplateHeader,
            onDismiss = {
                showDevAssetDialog = false
                editingDevAsset = null
            },
            onSave = { item ->
                val existing = editingDevAsset
                if (existing != null && existing.id.isNotBlank()) {
                    onUpdateDevelopmentAsset(existing.id, item)
                } else {
                    onAddDevelopmentAsset(item)
                }
                showDevAssetDialog = false
                editingDevAsset = null
            }
        )
    }

    monthlyCheckTarget?.let { (deptName, monthLabel, targetItems) ->
        if (isOwner && targetItems.isNotEmpty()) {
            val first = targetItems.first()
            OwnerMonthlyPropertyCheckDialog(
                departmentName = deptName,
                monthLabel = monthLabel,
                itemCount = targetItems.size,
                initialStatus = first.monthlyCheckStatus,
                initialNotes = first.monthlyCheckNotes,
                initialDate = first.monthlyCheckedDate,
                onDismiss = { monthlyCheckTarget = null },
                onConfirm = { newStatus, checkDate, notes ->
                    targetItems.forEach { asset ->
                        onUpdateDevelopmentAsset(
                            asset.id,
                            asset.copy(
                                monthlyCheckStatus = newStatus,
                                monthlyCheckedDate = checkDate,
                                monthlyCheckNotes = notes
                            )
                        )
                    }
                    monthlyCheckTarget = null
                }
            )
        }
    }

    deletingDevAsset?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingDevAsset = null },
            title = { Text("የክፍል ንብረት ቆጠራ ይሰረዝ?") },
            text = { Text("«${target.itemName}» ከ${target.departmentName.ifBlank { "ክፍሉ" }} ንብረት ቆጠራ በቋሚነት ይሰረዛል።") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteDevelopmentAsset(target.id)
                        deletingDevAsset = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson)
                ) { Text("ሰርዝ") }
            },
            dismissButton = {
                TextButton(onClick = { deletingDevAsset = null }) { Text("ይቅር") }
            }
        )
    }

    if (showPresentationMode) {
        AlertDialog(
            onDismissRequest = { showPresentationMode = false },
            title = { Text("የጠቅላላ ጉባኤ ማቅረቢያ") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("የበጀት ዓመት: ${settings.fiscalYear}", style = MaterialTheme.typography.labelLarge, color = HeritageGold)
                    Text("1. የጸደቀ በጀት: ${MediaAndExportUtils.formatBirr(settings.gaApprovedBudget)}")
                    Text("2. አጠቃላይ ገቢ: ${MediaAndExportUtils.formatBirr(metrics.totalIncome)}", color = ComplianceEmerald)
                    Text("3. አጠቃላይ ወጪ: ${MediaAndExportUtils.formatBirr(metrics.totalExpense)}", color = AlertCrimson)
                    Text("4. የተጣራ ቀሪ ሒሳብ: ${MediaAndExportUtils.formatBirr(metrics.netFinanceBalance)}", fontWeight = FontWeight.Bold)
                    Text("5. የጾም ዳቦ ገቢ: ${MediaAndExportUtils.formatBirr(metrics.breadNetRevenue)}")
                    Text("6. የዕቅድ አፈጻጸም፡ በተጨባጭ ሥራና ሪፖርት የተረጋገጠ", color = MaterialTheme.colorScheme.primary)
                    Text("ያቀረበው: ${settings.leaderTitle} (${settings.leaderNamePlaceholder})", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { Button(onClick = { showPresentationMode = false }) { Text("ዝጋ") } }
        )
    }
}
