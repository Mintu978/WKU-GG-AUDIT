package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AccessRequest
import com.example.data.model.SexOptions
import com.example.data.model.UserProfile
import com.example.ui.components.OfficialInstitutionalHeader
import com.example.ui.components.PortalCard
import com.example.ui.components.RoleBadge
import com.example.ui.components.StatusPill
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold

/**
 * Landing portal for newly registered users with role == "visitor".
 * Visitors can view/edit their own saved registration record and message the Owner,
 * while remaining strictly isolated from confidential audit, finance, and staff collections.
 */
@Composable
fun VisitorPortalScreen(
    profile: UserProfile,
    fiscalYear: String,
    customLogoBase64: String,
    isBusy: Boolean,
    myRequests: List<AccessRequest>,
    snackbarHostState: SnackbarHostState,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onUpdateProfile: (fullName: String, phone: String, sex: String, idNumber: String, yenesehaAbat: String) -> Unit,
    onSubmitInquiry: (type: String, details: String) -> Unit,
    onSignOut: () -> Unit
) {
    var showEditDialog by remember { mutableStateOf(false) }
    var showRequestDialog by remember { mutableStateOf(false) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            OfficialInstitutionalHeader(
                fiscalYear = fiscalYear,
                customLogoBase64 = customLogoBase64,
                profile = profile,
                darkTheme = darkTheme,
                onToggleTheme = onToggleTheme,
                onOpenProfile = { showEditDialog = true }
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 580.dp)
            ) {
                // Status Banner Card
                PortalCard(accentColor = HeritageGold) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Surface(
                            color = HeritageGold.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.VerifiedUser,
                                    contentDescription = null,
                                    tint = HeritageGold,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "እንኳን ደህና መጡ • የጎብኚ መግቢያ",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "መረጃዎ በዳታቤዝ ተመዝግቧል። የኦዲት ክፍሉ ኃላፊ ሚና ሲመድቡልዎ ሙሉ ፖርታሉ በራስ-ሰር ይከፈታል።",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Member Identity Record Card
                PortalCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "የተመዘገበ መረጃዎ",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        RoleBadge(role = profile.role)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(12.dp))

                    VisitorProfileRow(label = "ሙሉ ስም", value = profile.displayName.ifBlank { stringResource(R.string.profile_empty_placeholder) })
                    VisitorProfileRow(label = "ስልክ ቁጥር", value = profile.phone.ifBlank { stringResource(R.string.profile_empty_placeholder) })
                    VisitorProfileRow(label = "ጾታ", value = profile.sex.ifBlank { stringResource(R.string.profile_empty_placeholder) })
                    VisitorProfileRow(label = "መታወቂያ ቁጥር", value = profile.idNumber.ifBlank { stringResource(R.string.profile_empty_placeholder) })
                    VisitorProfileRow(label = "የንስሐ አባት", value = profile.yenesehaAbat.ifBlank { stringResource(R.string.profile_empty_placeholder) })
                    VisitorProfileRow(label = "ኢሜይል", value = profile.email)

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = { showEditDialog = true },
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("visitor_edit_profile_button")
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("መረጃ አስተካክል")
                        }
                        OutlinedButton(
                            onClick = { showRequestDialog = true },
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("visitor_request_role_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("ለኃላፊ ላክ")
                        }
                    }
                }

                if (myRequests.isNotEmpty()) {
                    PortalCard {
                        Text(
                            text = "የተላኩ መልዕክቶች (${myRequests.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        myRequests.forEach { req ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                Text(
                                    text = req.details,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                StatusPill(
                                    text = if (req.status == "resolved") "ተፈትቷል" else "ክፍት",
                                    containerColor = if (req.status == "resolved") {
                                        ComplianceEmerald.copy(alpha = 0.16f)
                                    } else {
                                        HeritageGold.copy(alpha = 0.16f)
                                    },
                                    contentColor = if (req.status == "resolved") ComplianceEmerald else HeritageGold
                                )
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("visitor_sign_out_button")
                ) {
                    Text(stringResource(R.string.auth_sign_out))
                }
            }
        }
    }

    if (showEditDialog) {
        var fullName by remember(profile) { mutableStateOf(profile.displayName) }
        var phone by remember(profile) { mutableStateOf(profile.phone) }
        var sex by remember(profile) { mutableStateOf(profile.sex.ifBlank { SexOptions.MALE }) }
        var idNumber by remember(profile) { mutableStateOf(profile.idNumber) }
        var yenesehaAbat by remember(profile) { mutableStateOf(profile.yenesehaAbat) }

        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text("የግል መረጃ አስተካክል") },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        label = { Text(stringResource(R.string.profile_label_name)) },
                        placeholder = { Text(stringResource(R.string.profile_placeholder_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text(stringResource(R.string.profile_label_phone)) },
                        placeholder = { Text(stringResource(R.string.profile_placeholder_phone)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = idNumber,
                        onValueChange = { idNumber = it },
                        label = { Text(stringResource(R.string.profile_label_id)) },
                        placeholder = { Text(stringResource(R.string.profile_placeholder_id)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = yenesehaAbat,
                        onValueChange = { yenesehaAbat = it },
                        label = { Text(stringResource(R.string.profile_label_yeneseha_abat)) },
                        placeholder = { Text(stringResource(R.string.profile_placeholder_yeneseha_abat)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("ጾታ", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        SexOptions.ALL.forEach { option ->
                            FilterChip(
                                selected = sex == option,
                                onClick = { sex = option },
                                label = { Text(if (option == SexOptions.MALE) "ወንድ" else "ሴት") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateProfile(
                            fullName.trim(),
                            phone.trim(),
                            sex,
                            idNumber.trim(),
                            yenesehaAbat.trim()
                        )
                        showEditDialog = false
                    },
                    enabled = fullName.isNotBlank()
                ) {
                    Text("አስቀምጥ")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) { Text("ይቅር") }
            }
        )
    }

    if (showRequestDialog) {
        var details by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showRequestDialog = false },
            title = { Text("ለክፍሉ ኃላፊ መልዕክት ላክ") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "እንደ ኦዲተር ወይም አስተዳዳሪ እንዲመደቡ ከፈለጉ አጭር ማብራሪያ ለክፍሉ ኃላፊ ይላኩ።",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = details,
                        onValueChange = { details = it },
                        label = { Text("መልዕክት") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (details.isNotBlank()) {
                            onSubmitInquiry("role_upgrade", details.trim())
                            showRequestDialog = false
                        }
                    },
                    enabled = details.isNotBlank()
                ) {
                    Text("ላክ")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRequestDialog = false }) { Text("ይቅር") }
            }
        )
    }
}

@Composable
private fun VisitorProfileRow(label: String, value: String) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
    }
}
