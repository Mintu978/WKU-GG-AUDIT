package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.unit.dp
import com.example.data.model.DepartmentAnnualDocument
import com.example.data.model.SeedData
import com.example.data.model.SystemSettings
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold

/**
 * Dashboard card visible to ALL users (Owner, Admin, Auditor, Sira Asfetsami, Maekel, Visitor).
 * Displays the Gibi Gubae Purpose, Vision, Mission, and Plan (የግቢ ጉባኤው ዓላማ፣ ራዕይ እና ተልዕኮ).
 * Editable exclusively by the Owner (ባለቤት).
 */
@Composable
fun GibiGubaeMissionVisionCard(
    annualDocuments: List<DepartmentAnnualDocument>,
    settings: SystemSettings = SystemSettings(),
    isOwner: Boolean = false,
    onSaveMissionVisionPlan: ((vision: String, mission: String, objectives: String, plan: String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val planDocs = remember(annualDocuments) {
        annualDocuments.filter { it.extractedPlan.isNotBlank() }
    }
    val effectiveVision = settings.gibiGubaeVision.ifBlank { SeedData.EOTC_MK_VISION_AM }
    val effectiveMission = settings.gibiGubaeMission.ifBlank { SeedData.EOTC_MK_MISSION_AM }
    val effectiveObjectives = remember(settings.gibiGubaeObjectives) {
        settings.gibiGubaeObjectives
            .lines()
            .map { it.trim().removePrefix("•").removePrefix("-").trim() }
            .filter { it.isNotBlank() }
            .ifEmpty { SeedData.EOTC_MK_OBJECTIVES_AM }
    }
    val ownerPlanText = settings.gibiGubaePlan.trim()

    var showAllPlans by remember { mutableStateOf(false) }
    var showFullEotcCharter by remember(planDocs.isNotEmpty(), ownerPlanText.isNotBlank()) {
        mutableStateOf(planDocs.isEmpty() && ownerPlanText.isBlank())
    }
    var showEditDialog by remember { mutableStateOf(false) }

    PortalCard(
        accentColor = AuditSapphire,
        modifier = modifier.testTag("gibi_gubae_mission_vision_card")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Filled.AccountBalance,
                contentDescription = null,
                tint = AuditSapphire,
                modifier = Modifier.size(24.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "የግቢ ጉባኤው ዓላማ፣ ራዕይ እና ተልዕኮ",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = AuditSapphire
                )
                Text(
                    text = "በኢ/ኦ/ተ/ቤ/ክ ሰንበት ት/ቤቶች ማደራጃ መምሪያ ማኅበረ ቅዱሳን",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (isOwner && onSaveMissionVisionPlan != null) {
                FilledTonalIconButton(
                    onClick = { showEditDialog = true },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("edit_mission_vision_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = "ዓላማ፣ ራዕይ እና ተልዕኮ አስተካክል",
                        tint = AuditSapphire
                    )
                }
            }
        }

        // Strategic Plan summary (if configured)
        if (ownerPlanText.isNotBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            MissionVisionBlock(
                badge = "የግቢ ጉባኤው ዕቅድ (${settings.fiscalYear})",
                accentColor = ComplianceEmerald,
                body = ownerPlanText
            )
        }

        // FIRST PRIORITY: Plan-only content extracted from uploaded annual Plan & Budget docs
        if (planDocs.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ComplianceEmerald.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, ComplianceEmerald.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        StatusPill(
                            text = "ቀዳሚ • ከዓመቱ ተግባር ሰነድ (ዕቅድ ብቻ)",
                            containerColor = ComplianceEmerald.copy(alpha = 0.18f),
                            contentColor = ComplianceEmerald
                        )
                        Text(
                            text = "${planDocs.size} ሰነድ",
                            style = MaterialTheme.typography.labelSmall,
                            color = ComplianceEmerald,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    val displayedPlans = if (showAllPlans) planDocs else planDocs.take(2)
                    displayedPlans.forEach { doc ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "${doc.documentTitle.ifBlank { doc.fileName }} (${doc.departmentName.ifBlank { "ግቢ ጉባኤ" }} • ${doc.fiscalYear})",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = doc.extractedPlan,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (doc != displayedPlans.last()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }

                    if (planDocs.size > 2) {
                        TextButton(
                            onClick = { showAllPlans = !showAllPlans },
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text(
                                text = if (showAllPlans) "ጥቂት አሳይ" else "ሁሉንም የዓመቱን ዕቅዶች እይ (${planDocs.size})",
                                color = ComplianceEmerald
                            )
                        }
                    }
                }
            }
        }

        // Gibi Gubae Vision, Mission, Objectives
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "የግቢ ጉባኤው ራዕይ፣ ተልዕኮና ዓላማ",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = HeritageGold,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = { showFullEotcCharter = !showFullEotcCharter },
                contentPadding = PaddingValues(horizontal = 6.dp)
            ) {
                Text(if (showFullEotcCharter) "ሰብስብ" else "ዝርዝር እይ")
            }
        }

        AnimatedVisibility(visible = showFullEotcCharter) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                MissionVisionBlock(
                    badge = "ራዕይ",
                    accentColor = HeritageGold,
                    body = effectiveVision
                )
                MissionVisionBlock(
                    badge = "ተልዕኮ",
                    accentColor = AuditSapphire,
                    body = effectiveMission
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(10.dp)
                    ) {
                        Text(
                            text = "ዋና ዋና ዓላማዎች",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = ComplianceEmerald
                        )
                        effectiveObjectives.forEachIndexed { idx, aim ->
                            Text(
                                text = "${idx + 1}. $aim",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }

    if (showEditDialog && isOwner && onSaveMissionVisionPlan != null) {
        EditMissionVisionDialog(
            initialVision = effectiveVision,
            initialMission = effectiveMission,
            initialObjectives = effectiveObjectives.joinToString("\n"),
            initialPlan = ownerPlanText,
            onDismiss = { showEditDialog = false },
            onSave = { v, m, obj, p ->
                onSaveMissionVisionPlan(v, m, obj, p)
                showEditDialog = false
            }
        )
    }
}

@Composable
private fun EditMissionVisionDialog(
    initialVision: String,
    initialMission: String,
    initialObjectives: String,
    initialPlan: String,
    onDismiss: () -> Unit,
    onSave: (vision: String, mission: String, objectives: String, plan: String) -> Unit
) {
    var vision by remember { mutableStateOf(initialVision) }
    var mission by remember { mutableStateOf(initialMission) }
    var objectives by remember { mutableStateOf(initialObjectives) }
    var plan by remember { mutableStateOf(initialPlan) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.EditNote,
                contentDescription = null,
                tint = AuditSapphire
            )
        },
        title = {
            Text(
                text = "የግቢ ጉባኤው ዓላማ፣ ራዕይ እና ተልዕኮ ማስተካከያ",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = vision,
                    onValueChange = { vision = it },
                    label = { Text("ራዕይ") },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_vision_input")
                )
                OutlinedTextField(
                    value = mission,
                    onValueChange = { mission = it },
                    label = { Text("ተልዕኮ") },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_mission_input")
                )
                OutlinedTextField(
                    value = objectives,
                    onValueChange = { objectives = it },
                    label = { Text("ዋና ዋና ዓላማዎች (በየመስመሩ አንድ ዓላማ)") },
                    minLines = 3,
                    maxLines = 8,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_objectives_input")
                )
                OutlinedTextField(
                    value = plan,
                    onValueChange = { plan = it },
                    label = { Text("የግቢ ጉባኤው ዕቅድ (አማራጭ)") },
                    minLines = 2,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_plan_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(vision.trim(), mission.trim(), objectives.trim(), plan.trim()) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("save_mission_vision_button")
            ) {
                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("አስቀምጥ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("ይቅር") }
        }
    )
}


@Composable
private fun MissionVisionBlock(
    badge: String,
    accentColor: androidx.compose.ui.graphics.Color,
    body: String
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = accentColor.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(10.dp)
        ) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
