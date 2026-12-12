package com.example.ui.components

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
import com.example.data.model.SystemSettings
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold

/**
 * Dashboard card visible to ALL users (Owner, Admin, Auditor, Sira Asfetsami, Maekel, Visitor).
 * Displays the manually entered Gibi Gubae Purpose, Vision, Mission, and Plan
 * (የግቢ ጉባኤው ዓላማ፣ ራዕይ እና ተልዕኮ).
 * Filled and edited manually by the Owner (ባለቤት) — no auto-filled PDF text or hardcoded defaults.
 */
@Composable
fun GibiGubaeMissionVisionCard(
    @Suppress("UNUSED_PARAMETER") annualDocuments: List<DepartmentAnnualDocument> = emptyList(),
    settings: SystemSettings = SystemSettings(),
    isOwner: Boolean = false,
    onSaveMissionVisionPlan: ((vision: String, mission: String, objectives: String, plan: String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val manualVision = settings.gibiGubaeVision.trim()
    val manualMission = settings.gibiGubaeMission.trim()
    val manualObjectives = remember(settings.gibiGubaeObjectives) {
        settings.gibiGubaeObjectives
            .lines()
            .map { it.trim().removePrefix("•").removePrefix("-").trim() }
            .filter { it.isNotBlank() }
    }
    val manualPlan = settings.gibiGubaePlan.trim()
    val hasAnyManualContent = manualVision.isNotBlank() ||
        manualMission.isNotBlank() ||
        manualObjectives.isNotEmpty() ||
        manualPlan.isNotBlank()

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
                        contentDescription = "ዓላማ፣ ራዕይ እና ተልዕኮ በእጅ ሙላ",
                        tint = AuditSapphire
                    )
                }
            }
        }

        if (!hasAnyManualContent) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(12.dp)
                ) {
                    Text(
                        text = "የግቢ ጉባኤው ዓላማ፣ ራዕይ እና ተልዕኮ ገና በእጅ አልተሞላም።",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isOwner && onSaveMissionVisionPlan != null) {
                        Button(
                            onClick = { showEditDialog = true },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("fill_mission_vision_manually_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.EditNote,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("በእጅ ሙላ")
                        }
                    }
                }
            }
        } else {
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (manualVision.isNotBlank()) {
                    MissionVisionBlock(
                        badge = "ራዕይ",
                        accentColor = HeritageGold,
                        body = manualVision
                    )
                }
                if (manualMission.isNotBlank()) {
                    MissionVisionBlock(
                        badge = "ተልዕኮ",
                        accentColor = AuditSapphire,
                        body = manualMission
                    )
                }
                if (manualObjectives.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ComplianceEmerald.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, ComplianceEmerald.copy(alpha = 0.3f)),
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
                            manualObjectives.forEachIndexed { idx, aim ->
                                Text(
                                    text = "${idx + 1}. $aim",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
                if (manualPlan.isNotBlank()) {
                    MissionVisionBlock(
                        badge = "የግቢ ጉባኤው ዕቅድ (${settings.fiscalYear})",
                        accentColor = ComplianceEmerald,
                        body = manualPlan
                    )
                }
            }
        }
    }

    if (showEditDialog && isOwner && onSaveMissionVisionPlan != null) {
        EditMissionVisionDialog(
            initialVision = manualVision,
            initialMission = manualMission,
            initialObjectives = settings.gibiGubaeObjectives.trim(),
            initialPlan = manualPlan,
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
                text = "የግቢ ጉባኤው ዓላማ፣ ራዕይ እና ተልዕኮ (በእጅ መሙያ)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = vision,
                    onValueChange = { vision = it },
                    label = { Text("ራዕይ") },
                    placeholder = { Text("የግቢ ጉባኤውን ራዕይ በእጅ ያስገቡ...") },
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
                    placeholder = { Text("የግቢ ጉባኤውን ተልዕኮ በእጅ ያስገቡ...") },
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
                    placeholder = { Text("እያንዳንዱን ዓላማ በአዲስ መስመር ይጻፉ...") },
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
                    placeholder = { Text("ተጨማሪ የግቢ ጉባኤ ዕቅድ ካለ ይጻፉ...") },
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
