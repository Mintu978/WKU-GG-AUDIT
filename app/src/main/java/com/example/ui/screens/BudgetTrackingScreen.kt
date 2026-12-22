package com.example.ui.screens

import java.util.Locale
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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

/**
 * Module 2: Gibi Gubae Budget Tracking, Per-Department Budget File Seating & Approval Photo Organizer.
 * Zero hardcoded financial figures — all values derive live from Firestore.
 */
@Composable
fun BudgetTrackingScreen(
    profile: UserProfile,
    settings: SystemSettings,
    metrics: ExecutiveMetrics,
    departments: List<GibiGubaeDepartment>,
    budgetRequests: List<BudgetRequest>,
    onUpdateGaBudget: (newBudget: Double, minutesRef: String) -> Unit,
    onUpdateDepartmentBudgetFromFile: (deptId: String, allocatedBudget: Double, fileName: String, intendedAim: String, fileSummary: String) -> Unit,
    onCreateBudgetRequest: (BudgetRequest) -> Unit,
    onReviewBudgetRequest: (id: String, status: String?, compliant: Boolean, notes: String) -> Unit,
    onAttachBudgetRequestPhoto: (id: String, photoBase64: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val canManage = profile.role == UserRoles.OWNER || profile.role == UserRoles.ADMIN

    var showEditGaDialog by remember { mutableStateOf(false) }
    var showNewRequestDialog by remember { mutableStateOf(false) }
    var previewPhotoBase64 by remember { mutableStateOf<String?>(null) }
    var photoTargetRequestId by remember { mutableStateOf<String?>(null) }
    var photoTargetExistingBase64 by remember { mutableStateOf("") }
    var isParsingBudgetFile by remember { mutableStateOf(false) }
    var deletingBudgetFileDept by remember { mutableStateOf<GibiGubaeDepartment?>(null) }

    // Zero-permission multi-photo picker for attaching/adding photos on an existing budget request
    val existingRequestPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = MediaAndExportUtils.MAX_MULTI_PHOTOS)
    ) { uris ->
        val reqId = photoTargetRequestId
        val existingPhotos = MediaAndExportUtils.splitBase64Images(photoTargetExistingBase64)
        photoTargetRequestId = null
        photoTargetExistingBase64 = ""
        if (uris.isNotEmpty() && reqId != null) {
            scope.launch {
                val combined = withContext(Dispatchers.Default) {
                    MediaAndExportUtils.compressUrisToBase64ListParallel(
                        context = context,
                        uris = uris,
                        existingImages = existingPhotos,
                        maxPhotos = MediaAndExportUtils.MAX_MULTI_PHOTOS
                    )
                }
                if (combined.isNotEmpty()) {
                    onAttachBudgetRequestPhoto(reqId, MediaAndExportUtils.joinBase64Images(combined))
                }
            }
        }
    }

    // Zero-permission document picker for seating any department's annual budget from file (runs on Dispatchers.IO)
    var fileTargetDept by remember { mutableStateOf<GibiGubaeDepartment?>(null) }
    var pendingDeptFile by remember { mutableStateOf<Pair<GibiGubaeDepartment, ParsedBudgetFile>?>(null) }
    val deptBudgetDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val dept = fileTargetDept
        fileTargetDept = null
        if (uri != null && dept != null) {
            isParsingBudgetFile = true
            scope.launch {
                val parsed = withContext(Dispatchers.IO) {
                    runCatching { parseDepartmentBudgetDocument(context, uri) }
                        .getOrElse {
                            ParsedBudgetFile(
                                fileName = "budget_file",
                                totalAmount = 0.0,
                                intendedAim = "",
                                summaryLines = "",
                                parsedAutomatically = false
                            )
                        }
                }
                isParsingBudgetFile = false
                pendingDeptFile = dept to parsed
            }
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // General Assembly Approved Annual Budget Banner
        item {
            PortalCard(accentColor = HeritageGold) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "በጠቅላላ ጉባኤ የጸደቀ ዓመታዊ በጀት",
                            style = MaterialTheme.typography.titleSmall,
                            color = HeritageGold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = MediaAndExportUtils.formatBirr(settings.gaApprovedBudget),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (settings.gaMinutesRef.isNotBlank()) {
                            Text(
                                text = "የቃለ ጉባኤ ቁጥር: ${settings.gaMinutesRef}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (profile.role == UserRoles.OWNER) {
                        IconButton(
                            onClick = { showEditGaDialog = true },
                            modifier = Modifier.testTag("edit_ga_budget_button")
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = "በጀት አስተካክል", tint = HeritageGold)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("የተደለደለ: ${MediaAndExportUtils.formatBirr(metrics.totalAllocatedBudget)}", style = MaterialTheme.typography.labelMedium)
                    Text("ወጪ: ${MediaAndExportUtils.formatBirr(metrics.totalSpentBudget)}", style = MaterialTheme.typography.labelMedium)
                    Text(
                        "ቀሪ: ${MediaAndExportUtils.formatBirr(metrics.remainingBudget)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = ComplianceEmerald
                    )
                }
            }
        }

        // Secretariat / Executive Office Budget Section (NOT counted as one of the 10 departments)
        val secretariatOffice = departments.firstOrNull { ExecutiveOfficeIds.isExecutiveOffice(it) }
            ?: SeedData.officialSecretariatOffice()
        val realTenDepartments = departments.filterNot { ExecutiveOfficeIds.isExecutiveOffice(it) }

        item(key = "secretariat_budget_header") {
            SectionHeader(
                title = "የጽሕፈት ቤት በጀት (የክፍላት የበላይ አስተዳዳሪ)",
                subtitle = "ጽሕፈት ቤት (ሰብሳቢ፣ ምክትል ሰብሳቢ እና ጸሐፊ) ከ10ሩ ክፍላት ውጭ የሚተዳደር የበላይ አካል ሲሆን የራሱን ዓመታዊ በጀት ይጠቀማል"
            )
        }
        item(key = "secretariat_budget_card") {
            val secUtilPct = if (secretariatOffice.allocatedBudget > 0.0) {
                (secretariatOffice.spentBudget / secretariatOffice.allocatedBudget * 100.0)
            } else 0.0
            val secHasFile = secretariatOffice.budgetFileName.isNotBlank()
            PortalCard(accentColor = HeritageGold) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("ጽሕፈት ቤት (የበላይ አስተዳዳሪ — 3 አባላት)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("ሰብሳቢ • ምክትል ሰብሳቢ • ጸሐፊ", style = MaterialTheme.typography.labelSmall, color = HeritageGold)
                    }
                    val secRemaining = secretariatOffice.allocatedBudget - secretariatOffice.spentBudget
                    val secOver = secretariatOffice.allocatedBudget > 0.0 && secRemaining < 0.0
                    StatusPill(
                        text = if (secOver) "ከበጀት በላይ" else "ቀሪ: ${MediaAndExportUtils.formatBirr(secRemaining.coerceAtLeast(0.0))}",
                        containerColor = (if (secOver) AlertCrimson else ComplianceEmerald).copy(alpha = 0.16f),
                        contentColor = if (secOver) AlertCrimson else ComplianceEmerald
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("ድልድል: ${MediaAndExportUtils.formatBirr(secretariatOffice.allocatedBudget)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("ወጪ: ${MediaAndExportUtils.formatBirr(secretariatOffice.spentBudget)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (secHasFile) "ሰነድ: ${secretariatOffice.budgetFileName}" else "የጽሕፈት ቤት የዓመቱ በጀት ሰነድ ቦታ (ባዶ)",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (secHasFile) ComplianceEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (secretariatOffice.budgetIntendedAim.isNotBlank()) {
                                Text(
                                    text = "ዓላማ: ${secretariatOffice.budgetIntendedAim}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (canManage) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = {
                                        fileTargetDept = secretariatOffice
                                        deptBudgetDocLauncher.launch(arrayOf("*/*"))
                                    },
                                    enabled = !isParsingBudgetFile,
                                    modifier = Modifier.testTag("budget_tab_upload_file_${secretariatOffice.id}")
                                ) {
                                    Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (secHasFile) "ቀይር" else "ሰነድ ጫን")
                                }
                                if (secHasFile) {
                                    IconButton(
                                        onClick = { deletingBudgetFileDept = secretariatOffice },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.DeleteOutline,
                                            contentDescription = "የተጫነውን ፋይል ሰርዝ",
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

        // 10-Department Budget Allocation Utilization & Budget Plan File Table
        item {
            SectionHeader(
                title = "የ10ሩ ክፍላት የበጀት ድልድል እና ሰነድ",
                subtitle = "ለእያንዳንዱ ክፍል የዓመቱን የበጀት ዕቅድ ሰነድ በመጫን በጀቱን በታለመለት ዓላማ ይመድቡ"
            )
        }

        items(realTenDepartments, key = { it.id }) { dept ->
            val utilPct = if (dept.allocatedBudget > 0.0) (dept.spentBudget / dept.allocatedBudget * 100.0) else 0.0
            val hasFile = dept.budgetFileName.isNotBlank()
            PortalCard(accentColor = if (hasFile) ComplianceEmerald else null) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(dept.amharicName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    val remaining = dept.allocatedBudget - dept.spentBudget
                    val isOver = dept.allocatedBudget > 0.0 && remaining < 0.0
                    StatusPill(
                        text = if (isOver) "ከበጀት በላይ" else "ቀሪ: ${MediaAndExportUtils.formatBirr(remaining.coerceAtLeast(0.0))}",
                        containerColor = (if (isOver) AlertCrimson else ComplianceEmerald).copy(alpha = 0.16f),
                        contentColor = if (isOver) AlertCrimson else ComplianceEmerald
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("ድልድል: ${MediaAndExportUtils.formatBirr(dept.allocatedBudget)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("ወጪ: ${MediaAndExportUtils.formatBirr(dept.spentBudget)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (hasFile) "ሰነድ: ${dept.budgetFileName}" else "የዓመቱ የበጀት ሰነድ ቦታ (ባዶ)",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (hasFile) ComplianceEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (dept.budgetIntendedAim.isNotBlank()) {
                                Text(
                                    text = "ዓላማ: ${dept.budgetIntendedAim}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (canManage) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = {
                                        fileTargetDept = dept
                                        deptBudgetDocLauncher.launch(arrayOf("*/*"))
                                    },
                                    enabled = !isParsingBudgetFile,
                                    modifier = Modifier.testTag("budget_tab_upload_file_${dept.id}")
                                ) {
                                    Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (hasFile) "ቀይር" else "ሰነድ ጫን")
                                }
                                if (hasFile) {
                                    IconButton(
                                        onClick = { deletingBudgetFileDept = dept },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.DeleteOutline,
                                            contentDescription = "የተጫነውን ፋይል ሰርዝ",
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

        // Budget Request & Approval Document Organizer
        item {
            SectionHeader(
                title = "የበጀት ጥያቄ እና ማጽደቂያ ሰነዶች (${budgetRequests.size})",
                subtitle = "የበጀት ጥያቄዎችን ከተፈረመ ደብዳቤ ወይም ደረሰኝ ፎቶ ጋር ይመዝግቡ",
                actionLabel = if (canManage) "+ አዲስ ጥያቄ" else null,
                onAction = if (canManage) { { showNewRequestDialog = true } } else null
            )
        }

        if (budgetRequests.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.RequestQuote,
                    title = "የበጀት ጥያቄ ሰነድ አልተመዘገበም",
                    message = "የክፍላትን የበጀት ጥያቄ፣ ቃለ ጉባኤ ማጣቀሻ እና የተፈረመ ደብዳቤ ፎቶ እዚህ ይመዝግቡ።",
                    actionLabel = if (canManage) "የበጀት ጥያቄ መዝግብ" else null,
                    onAction = if (canManage) { { showNewRequestDialog = true } } else null
                )
            }
        } else {
            items(budgetRequests, key = { it.id }) { req ->
                val statusColor = when (req.status) {
                    "approved" -> ComplianceEmerald
                    "rejected" -> AlertCrimson
                    else -> HeritageGold
                }
                PortalCard(accentColor = statusColor) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(req.lineItem, style = MaterialTheme.typography.titleSmall)
                            Text(req.departmentName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        StatusPill(req.status.uppercase(), statusColor.copy(alpha = 0.2f), statusColor)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("የተጠየቀ ገንዘብ: ${MediaAndExportUtils.formatBirr(req.requestedAmount)}", style = MaterialTheme.typography.titleSmall, color = HeritageGold)
                    Text("ዓላማ: ${req.purpose}", style = MaterialTheme.typography.bodySmall)
                    if (req.minutesRef.isNotBlank()) {
                        Text("ቃለ ጉባኤ: ${req.minutesRef}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    // Uploaded photo evidence preview (supports multiple photos + adding more)
                    val attachedPhotos = remember(req.docPhotoBase64) {
                        MediaAndExportUtils.splitBase64Images(req.docPhotoBase64)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    if (attachedPhotos.isNotEmpty()) {
                        MultiPhotoGalleryPreview(
                            base64Images = req.docPhotoBase64,
                            label = "የበጀት ጥያቄ ፎቶ",
                            onPhotoClick = { previewPhotoBase64 = it },
                            onRemovePhoto = if (canManage) { idxToRemove ->
                                val remaining = attachedPhotos.filterIndexed { i, _ -> i != idxToRemove }
                                onAttachBudgetRequestPhoto(req.id, MediaAndExportUtils.joinBase64Images(remaining))
                            } else null
                        )
                    }
                    if (canManage && attachedPhotos.size < MediaAndExportUtils.MAX_MULTI_PHOTOS) {
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = {
                                photoTargetRequestId = req.id
                                photoTargetExistingBase64 = req.docPhotoBase64
                                existingRequestPhotoLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("attach_budget_req_photo_${req.id}")
                        ) {
                            Icon(Icons.Filled.AddAPhoto, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                if (attachedPhotos.isEmpty()) "የበጀት ጥያቄ ፎቶ ጫን (ብዙ ፎቶ ይቻላል)"
                                else "+ ተጨማሪ ፎቶ ጨምር (${attachedPhotos.size}/${MediaAndExportUtils.MAX_MULTI_PHOTOS})"
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (canManage) {
                            FilterChip(
                                selected = req.auditorCompliant,
                                onClick = {
                                    onReviewBudgetRequest(req.id, null, !req.auditorCompliant, req.auditorNotes)
                                },
                                label = { Text(if (req.auditorCompliant) "በደንብ ተገቢ ✓" else "የኦዲት ማረጋገጫ") }
                            )
                            if (req.status == "pending") {
                                Button(
                                    onClick = { onReviewBudgetRequest(req.id, "approved", true, "Approved") },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) { Text("አጽድቅ") }
                                OutlinedButton(
                                    onClick = { onReviewBudgetRequest(req.id, "rejected", false, "Rejected") },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) { Text("ውድቅ") }
                            }
                        } else {
                            StatusPill(
                                text = if (req.auditorCompliant) "በደንብ ተገቢ ✓" else "በግምገማ ላይ",
                                containerColor = (if (req.auditorCompliant) ComplianceEmerald else HeritageGold).copy(alpha = 0.2f),
                                contentColor = if (req.auditorCompliant) ComplianceEmerald else HeritageGold
                            )
                        }
                    }
                }
            }
        }
    }

    // Confirm department budget seeded from uploaded file
    pendingDeptFile?.let { (dept, parsed) ->
        var budgetText by remember(parsed) {
            mutableStateOf(
                if (parsed.totalAmount > 0.0) parsed.totalAmount.toString()
                else if (dept.allocatedBudget > 0.0) dept.allocatedBudget.toString()
                else ""
            )
        }
        var aimText by remember(parsed) { mutableStateOf(parsed.intendedAim.ifBlank { dept.budgetIntendedAim }) }
        var summaryText by remember(parsed) { mutableStateOf(parsed.summaryLines) }

        AlertDialog(
            onDismissRequest = { pendingDeptFile = null },
            title = { Text("${dept.amharicName} — የበጀት ሰነድ") },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    Text("ሰነድ: ${parsed.fileName}", style = MaterialTheme.typography.labelLarge, color = ComplianceEmerald)
                    OutlinedTextField(
                        value = budgetText,
                        onValueChange = { budgetText = it },
                        label = { Text("የዚህ ዓመት የሚመደብ በጀት (ብር) *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = aimText,
                        onValueChange = { aimText = it },
                        label = { Text("የታለመለት ዓላማ *") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = summaryText,
                        onValueChange = { summaryText = it },
                        label = { Text("ከሰነዱ የተገኘ ዝርዝር") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val finalAmount = budgetText.replace(",", "").trim().toDoubleOrNull() ?: 0.0
                        onUpdateDepartmentBudgetFromFile(
                            dept.id,
                            finalAmount,
                            parsed.fileName,
                            aimText.trim(),
                            summaryText.trim()
                        )
                        pendingDeptFile = null
                    },
                    enabled = (budgetText.replace(",", "").trim().toDoubleOrNull() ?: -1.0) >= 0.0 && aimText.isNotBlank()
                ) { Text("በጀቱን መድብ") }
            },
            dismissButton = { TextButton(onClick = { pendingDeptFile = null }) { Text("ይቅር") } }
        )
    }

    // Full-screen uploaded photo viewer dialog
    previewPhotoBase64?.let { rawBase64 ->
        val fullBitmap = rememberDecodedBase64Bitmap(rawBase64)
        AlertDialog(
            onDismissRequest = { previewPhotoBase64 = null },
            title = { Text("የበጀት ጥያቄ ሰነድ ፎቶ") },
            text = {
                if (fullBitmap != null) {
                    Image(
                        bitmap = fullBitmap,
                        contentDescription = "የበጀት ጥያቄ ሰነድ ፎቶ",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 220.dp, max = 420.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                }
            },
            confirmButton = {
                Button(onClick = { previewPhotoBase64 = null }) { Text("ዝጋ") }
            }
        )
    }

    if (showEditGaDialog) {
        var amountText by remember(settings.gaApprovedBudget) {
            mutableStateOf(
                if (settings.gaApprovedBudget > 0.0) {
                    settings.gaApprovedBudget.toBigDecimal().stripTrailingZeros().toPlainString()
                } else {
                    ""
                }
            )
        }
        var minutesText by remember(settings.gaMinutesRef) { mutableStateOf(settings.gaMinutesRef) }
        AlertDialog(
            onDismissRequest = { showEditGaDialog = false },
            title = { Text("የጠቅላላ ጉባኤ በጀት ማስተካከያ") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = amountText, onValueChange = { amountText = it }, label = { Text("የጸደቀ ዓመታዊ በጀት (ብር)") })
                    OutlinedTextField(value = minutesText, onValueChange = { minutesText = it }, label = { Text("የቃለ ጉባኤ ማጣቀሻ") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    val parsed = amountText.replace(",", "").trim().toDoubleOrNull() ?: settings.gaApprovedBudget
                    onUpdateGaBudget(parsed, minutesText)
                    showEditGaDialog = false
                }) { Text("አስቀምጥ") }
            },
            dismissButton = { TextButton(onClick = { showEditGaDialog = false }) { Text("ይቅር") } }
        )
    }

    if (showNewRequestDialog) {
        val selectableUnits = remember(departments) {
            val sec = departments.firstOrNull { ExecutiveOfficeIds.isExecutiveOffice(it) }
                ?: SeedData.officialSecretariatOffice()
            listOf(sec) + departments.filterNot { ExecutiveOfficeIds.isExecutiveOffice(it) }
        }
        var selectedDept by remember { mutableStateOf(selectableUnits.firstOrNull()) }
        var lineItem by remember { mutableStateOf("") }
        var amount by remember { mutableStateOf("") }
        var purpose by remember { mutableStateOf("") }
        var minutesRef by remember { mutableStateOf("") }
        var photoBase64 by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showNewRequestDialog = false },
            title = { Text("አዲስ የበጀት ጥያቄ ሰነድ") },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = "ጽሕፈት ቤት ወይም ክፍል ይምረጡ:",
                        style = MaterialTheme.typography.labelLarge,
                        color = HeritageGold
                    )
                    if (selectableUnits.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(selectableUnits, key = { it.id }) { dept ->
                                FilterChip(
                                    selected = selectedDept?.id == dept.id,
                                    onClick = { selectedDept = dept },
                                    label = { Text(dept.amharicName, maxLines = 1) }
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = lineItem,
                        onValueChange = { lineItem = it },
                        label = { Text("የበጀት ርዕስ *") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        label = { Text("የተጠየቀ ገንዘብ (ብር) *") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = purpose,
                        onValueChange = { purpose = it },
                        label = { Text("ዓላማና ዝርዝር *") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = minutesRef,
                        onValueChange = { minutesRef = it },
                        label = { Text("የቃለ ጉባኤ ቁጥር") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "የበጀት ጥያቄ ፎቶ መጫኛ",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = HeritageGold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            PhotoAttachmentPicker(
                                label = "የተፈረመ ደብዳቤ / ደረሰኝ ፎቶ ጫን",
                                base64Image = photoBase64,
                                onImagePicked = { photoBase64 = it },
                                testTag = "budget_request_photo_picker"
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (lineItem.isNotBlank() && purpose.isNotBlank()) {
                            onCreateBudgetRequest(
                                BudgetRequest(
                                    departmentId = selectedDept?.id ?: "dept_audit",
                                    departmentName = selectedDept?.amharicName ?: "ኦዲትና ኢንስፔክሽን ክፍል",
                                    lineItem = lineItem,
                                    requestedAmount = amount.replace(",", "").trim().toDoubleOrNull() ?: 0.0,
                                    purpose = purpose,
                                    minutesRef = minutesRef,
                                    docPhotoBase64 = photoBase64
                                )
                            )
                            showNewRequestDialog = false
                        }
                    },
                    enabled = lineItem.isNotBlank() && purpose.isNotBlank(),
                    modifier = Modifier.testTag("submit_budget_request_btn")
                ) { Text("መዝግብ") }
            },
            dismissButton = { TextButton(onClick = { showNewRequestDialog = false }) { Text("ይቅር") } }
        )
    }

    deletingBudgetFileDept?.let { dept ->
        AlertDialog(
            onDismissRequest = { deletingBudgetFileDept = null },
            title = { Text("የተጫነው የበጀት ፋይል ይሰረዝ?") },
            text = {
                Text(
                    "የ«${dept.amharicName}» የተጫነ የበጀት ሰነድ («${dept.budgetFileName}») ይወገዳል። የተመደበው በጀት ቁጥር (${MediaAndExportUtils.formatBirr(dept.allocatedBudget)}) አይጠፋም።"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateDepartmentBudgetFromFile(dept.id, dept.allocatedBudget, "", "", "")
                        deletingBudgetFileDept = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson)
                ) { Text("ሰርዝ") }
            },
            dismissButton = {
                TextButton(onClick = { deletingBudgetFileDept = null }) { Text("ይቅር") }
            }
        )
    }
}
