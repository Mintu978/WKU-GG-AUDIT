package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.horizontalScroll
import com.example.R
import com.example.data.model.AccessRequest
import com.example.data.model.ResponsibilityOptions
import com.example.data.model.SeedData
import com.example.data.model.SexOptions
import com.example.data.model.SystemSettings
import com.example.data.model.UserProfile
import com.example.data.model.UserRoles
import com.example.ui.components.AppVersionAndUpdateCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.JoinRoleRequestCard
import com.example.ui.components.PortalCard
import com.example.ui.components.RoleBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold

/**
 * Dedicated User Profile Screen:
 * - Displays and edits Name, Phone Number, ID Number, Yeneseha Abat (የንስሐ አባት), and Sex
 *   with clear placeholders for every field.
 * - Editable by the signed-in user for their own record, and by the Owner for ANY member.
 */
@Composable
fun UserProfileScreen(
    profile: UserProfile,
    allUsers: List<UserProfile>,
    settings: SystemSettings = SystemSettings(),
    myAccessRequests: List<AccessRequest> = emptyList(),
    isBusy: Boolean,
    onUpdateMyProfile: (
        displayName: String,
        phone: String,
        sex: String,
        idNumber: String,
        yenesehaAbat: String,
        department: String,
        batch: String,
        serviceDepartment: String,
        responsibility: String
    ) -> Unit,
    onOwnerUpdateUserProfile: (
        targetUid: String,
        displayName: String,
        phone: String,
        sex: String,
        idNumber: String,
        yenesehaAbat: String,
        department: String,
        batch: String,
        serviceDepartment: String,
        responsibility: String
    ) -> Unit,
    onDeleteUser: (targetUid: String) -> Unit = {},
    onChangeMyPassword: (newPassword: String, onSaved: () -> Unit, onError: (String) -> Unit) -> Unit = { _, _, _ -> },
    onClearMyPassword: (onCleared: () -> Unit, onError: (String) -> Unit) -> Unit = { _, _ -> },
    onSubmitJoinRoleRequest: ((details: String) -> Unit)? = null,
    onOpenNotificationSettings: (() -> Unit)? = null,
    onLockApp: (() -> Unit)? = null,
    onSignOut: () -> Unit
) {
    val isOwner = profile.role == UserRoles.OWNER
    var activeTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var editingMember by remember { mutableStateOf<UserProfile?>(null) }
    var deletingMember by remember { mutableStateOf<UserProfile?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        if (isOwner) {
            TabRow(
                selectedTabIndex = activeTab,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    text = { Text("የእኔ መገለጫ", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    icon = { Icon(Icons.Filled.Person, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("profile_tab_my")
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = {
                        Text(
                            "ተጠቃሚዎች (${allUsers.size})",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    icon = { Icon(Icons.Filled.ManageAccounts, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("profile_tab_owner_members")
                )
            }
        }

        if (!isOwner || activeTab == 0) {
            MyProfileEditorContent(
                profile = profile,
                settings = settings,
                myAccessRequests = myAccessRequests,
                isBusy = isBusy,
                onSave = onUpdateMyProfile,
                onChangeMyPassword = onChangeMyPassword,
                onClearMyPassword = onClearMyPassword,
                onSubmitJoinRoleRequest = onSubmitJoinRoleRequest,
                onOpenNotificationSettings = onOpenNotificationSettings,
                onLockApp = onLockApp,
                onSignOut = onSignOut
            )
        } else {
            OwnerMemberProfilesTab(
                ownerUid = profile.uid,
                allUsers = allUsers,
                searchQuery = searchQuery,
                onSearchQueryChange = { searchQuery = it },
                onEditUser = { editingMember = it },
                onDeleteUser = { deletingMember = it },
                onSignOut = onSignOut
            )
        }
    }

    if (isOwner) {
        editingMember?.let { member ->
            OwnerEditUserProfileDialog(
                targetUser = member,
                isBusy = isBusy,
                onDismiss = { editingMember = null },
                onSave = { uid, name, phone, sex, idNum, abat, dept, batch, servDept, resp ->
                    onOwnerUpdateUserProfile(uid, name, phone, sex, idNum, abat, dept, batch, servDept, resp)
                    editingMember = null
                }
            )
        }
        deletingMember?.let { member ->
            AlertDialog(
                onDismissRequest = { deletingMember = null },
                title = { Text("ተጠቃሚ ከስርዓቱ ይወገድ?") },
                text = {
                    Text("${member.displayName.ifBlank { member.email }} (${member.email}) ከስርዓቱ ይወገዳል።")
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onDeleteUser(member.uid)
                            deletingMember = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson),
                        modifier = Modifier.testTag("profile_confirm_delete_user_button")
                    ) { Text("አስወግድ") }
                },
                dismissButton = {
                    TextButton(onClick = { deletingMember = null }) { Text("ይቅር") }
                }
            )
        }
    }
}

@Composable
private fun MyProfileEditorContent(
    profile: UserProfile,
    settings: SystemSettings,
    myAccessRequests: List<AccessRequest> = emptyList(),
    isBusy: Boolean,
    onSave: (
        displayName: String,
        phone: String,
        sex: String,
        idNumber: String,
        yenesehaAbat: String,
        department: String,
        batch: String,
        serviceDepartment: String,
        responsibility: String
    ) -> Unit,
    onChangeMyPassword: (newPassword: String, onSaved: () -> Unit, onError: (String) -> Unit) -> Unit = { _, _, _ -> },
    onClearMyPassword: (onCleared: () -> Unit, onError: (String) -> Unit) -> Unit = { _, _ -> },
    onSubmitJoinRoleRequest: ((details: String) -> Unit)? = null,
    onOpenNotificationSettings: (() -> Unit)? = null,
    onLockApp: (() -> Unit)? = null,
    onSignOut: () -> Unit
) {
    var fullName by remember(profile.uid, profile.displayName) { mutableStateOf(profile.displayName) }
    var phone by remember(profile.uid, profile.phone) { mutableStateOf(profile.phone) }
    var idNumber by remember(profile.uid, profile.idNumber) { mutableStateOf(profile.idNumber) }
    var yenesehaAbat by remember(profile.uid, profile.yenesehaAbat) { mutableStateOf(profile.yenesehaAbat) }
    var department by remember(profile.uid, profile.department) { mutableStateOf(profile.department) }
    var batch by remember(profile.uid, profile.batch) { mutableStateOf(profile.batch) }
    var serviceDepartment by remember(profile.uid, profile.serviceDepartment) { mutableStateOf(profile.serviceDepartment) }
    var responsibility by remember(profile.uid, profile.responsibility) { mutableStateOf(profile.responsibility) }
    var sex by remember(profile.uid, profile.sex) {
        mutableStateOf(profile.sex.ifBlank { SexOptions.MALE })
    }

    val officialServiceDepts = remember { SeedData.officialDepartments().map { it.amharicName } }

    val hasUnsavedChanges =
        fullName.trim() != profile.displayName.trim() ||
            phone.trim() != profile.phone.trim() ||
            idNumber.trim() != profile.idNumber.trim() ||
            yenesehaAbat.trim() != profile.yenesehaAbat.trim() ||
            department.trim() != profile.department.trim() ||
            batch.trim() != profile.batch.trim() ||
            serviceDepartment.trim() != profile.serviceDepartment.trim() ||
            responsibility.trim() != profile.responsibility.trim() ||
            sex != profile.sex.ifBlank { SexOptions.MALE }

    val roleAccent = when (profile.role) {
        UserRoles.OWNER -> HeritageGold
        UserRoles.ADMIN -> AuditSapphire
        UserRoles.AUDITOR -> ComplianceEmerald
        UserRoles.SIRA_ASFETSAMI -> AuditSapphire
        UserRoles.MAEKEL -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }

    val completedCount = listOf(
        profile.displayName.isNotBlank(),
        profile.phone.isNotBlank(),
        profile.idNumber.isNotBlank(),
        profile.yenesehaAbat.isNotBlank(),
        profile.department.isNotBlank(),
        profile.batch.isNotBlank(),
        profile.serviceDepartment.isNotBlank(),
        profile.responsibility.isNotBlank()
    ).count { it }

    val initials = remember(profile.displayName, profile.email) {
        val source = profile.displayName.ifBlank { profile.email }.trim()
        source.split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifBlank { "U" }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 580.dp)
        ) {
            // 1. Hero Identity Summary Card
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, roleAccent.copy(alpha = 0.45f)),
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        roleAccent.copy(alpha = 0.22f),
                                        roleAccent.copy(alpha = 0.06f)
                                    )
                                )
                            )
                            .padding(16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(60.dp)
                                    .clip(CircleShape)
                                    .background(roleAccent.copy(alpha = 0.2f))
                            ) {
                                Text(
                                    text = initials,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = roleAccent
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile.displayName.ifBlank { stringResource(R.string.profile_placeholder_name) },
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = profile.email,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    RoleBadge(role = profile.role)
                                    StatusPill(
                                        text = "$completedCount/8 ሙሉ",
                                        containerColor = if (completedCount == 8) {
                                            ComplianceEmerald.copy(alpha = 0.16f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        },
                                        contentColor = if (completedCount == 8) {
                                            ComplianceEmerald
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Live Profile Snapshot Row (shows saved values or clear placeholders)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        ProfileSnapshotItem(
                            icon = Icons.Filled.Person,
                            label = stringResource(R.string.profile_label_name),
                            value = profile.displayName,
                            placeholder = stringResource(R.string.profile_empty_placeholder)
                        )
                        ProfileSnapshotItem(
                            icon = Icons.Filled.Phone,
                            label = stringResource(R.string.profile_label_phone),
                            value = profile.phone,
                            placeholder = stringResource(R.string.profile_empty_placeholder)
                        )
                        ProfileSnapshotItem(
                            icon = Icons.Filled.Badge,
                            label = stringResource(R.string.profile_label_id),
                            value = profile.idNumber,
                            placeholder = stringResource(R.string.profile_empty_placeholder)
                        )
                        ProfileSnapshotItem(
                            icon = Icons.Filled.VolunteerActivism,
                            label = stringResource(R.string.profile_label_yeneseha_abat),
                            value = profile.yenesehaAbat,
                            placeholder = stringResource(R.string.profile_empty_placeholder)
                        )
                        ProfileSnapshotItem(
                            icon = Icons.Filled.AccountBalance,
                            label = "ዲፓርትመንት",
                            value = profile.department,
                            placeholder = stringResource(R.string.profile_empty_placeholder)
                        )
                        ProfileSnapshotItem(
                            icon = Icons.Filled.DateRange,
                            label = "ባች",
                            value = profile.batch,
                            placeholder = stringResource(R.string.profile_empty_placeholder)
                        )
                        ProfileSnapshotItem(
                            icon = Icons.Filled.AccountTree,
                            label = "የአገልግሎት ክፍል",
                            value = profile.serviceDepartment,
                            placeholder = stringResource(R.string.profile_empty_placeholder)
                        )
                        ProfileSnapshotItem(
                            icon = Icons.Filled.VerifiedUser,
                            label = "ኃላፊነት",
                            value = profile.responsibility,
                            placeholder = stringResource(R.string.profile_empty_placeholder)
                        )
                        if (profile.role == UserRoles.AUDITOR && profile.assignedGroup.isNotBlank()) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                            ProfileSnapshotItem(
                                icon = Icons.Filled.Groups,
                                label = "የኦዲት ቡድን",
                                value = profile.assignedGroup,
                                placeholder = "አልተመደበም",
                                valueColor = ComplianceEmerald
                            )
                        }
                    }
                }
            }

            // 2. Editable Personal Details Form Card
            PortalCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.EditNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.profile_edit_section_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.profile_edit_section_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text(stringResource(R.string.profile_label_name)) },
                    placeholder = { Text(stringResource(R.string.profile_placeholder_name)) },
                    leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_name_input")
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text(stringResource(R.string.profile_label_phone)) },
                    placeholder = { Text(stringResource(R.string.profile_placeholder_phone)) },
                    leadingIcon = { Icon(Icons.Filled.Phone, contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_phone_input")
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = idNumber,
                    onValueChange = { idNumber = it },
                    label = { Text(stringResource(R.string.profile_label_id)) },
                    placeholder = { Text(stringResource(R.string.profile_placeholder_id)) },
                    leadingIcon = { Icon(Icons.Filled.Badge, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_id_input")
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = yenesehaAbat,
                    onValueChange = { yenesehaAbat = it },
                    label = { Text(stringResource(R.string.profile_label_yeneseha_abat)) },
                    placeholder = { Text(stringResource(R.string.profile_placeholder_yeneseha_abat)) },
                    leadingIcon = { Icon(Icons.Filled.VolunteerActivism, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_yeneseha_abat_input")
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = department,
                        onValueChange = { department = it },
                        label = { Text("ዲፓርትመንት") },
                        placeholder = { Text("ለምሳሌ፡ ሶፍትዌር ምህንድስና") },
                        leadingIcon = { Icon(Icons.Filled.AccountBalance, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1.3f)
                            .testTag("profile_department_input")
                    )
                    OutlinedTextField(
                        value = batch,
                        onValueChange = { batch = it },
                        label = { Text("ባች") },
                        placeholder = { Text("2015 / 4ኛ ዓመት") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(0.9f)
                            .testTag("profile_batch_input")
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "የአገልግሎት ክፍል",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    officialServiceDepts.forEach { deptName ->
                        FilterChip(
                            selected = serviceDepartment == deptName,
                            onClick = { serviceDepartment = deptName },
                            label = { Text(deptName, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = serviceDepartment,
                    onValueChange = { serviceDepartment = it },
                    label = { Text("የአገልግሎት ክፍል") },
                    placeholder = { Text("ከላይ ይምረጡ ወይም ይጻፉ") },
                    leadingIcon = { Icon(Icons.Filled.AccountTree, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_service_department_input")
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "ኃላፊነት (ተጠሪ፣ ምክትል፣ ጸሐፊ፣ አባል)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ResponsibilityOptions.ALL.forEach { option ->
                        FilterChip(
                            selected = responsibility == option,
                            onClick = { responsibility = option },
                            label = { Text(option, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("profile_responsibility_$option")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "ጾታ",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SexOptions.ALL.forEach { option ->
                        FilterChip(
                            selected = sex == option,
                            onClick = { sex = option },
                            label = { Text(if (option == SexOptions.MALE) "ወንድ" else "ሴት") },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("profile_sex_$option")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                AnimatedVisibility(visible = hasUnsavedChanges) {
                    Text(
                        text = "ያልተቀመጡ ለውጦች አሉ",
                        style = MaterialTheme.typography.labelSmall,
                        color = HeritageGold,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (hasUnsavedChanges) {
                        OutlinedButton(
                            onClick = {
                                fullName = profile.displayName
                                phone = profile.phone
                                idNumber = profile.idNumber
                                yenesehaAbat = profile.yenesehaAbat
                                department = profile.department
                                batch = profile.batch
                                serviceDepartment = profile.serviceDepartment
                                responsibility = profile.responsibility
                                sex = profile.sex.ifBlank { SexOptions.MALE }
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("profile_reset_button")
                        ) {
                            Text("መልስ")
                        }
                    }
                    Button(
                        onClick = {
                            onSave(
                                fullName.trim(),
                                phone.trim(),
                                sex,
                                idNumber.trim(),
                                yenesehaAbat.trim(),
                                department.trim(),
                                batch.trim(),
                                serviceDepartment.trim(),
                                responsibility.trim()
                            )
                        },
                        enabled = !isBusy && fullName.isNotBlank() && hasUnsavedChanges,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("profile_save_button")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        } else {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(stringResource(R.string.profile_save_cta))
                    }
                }
            }

            // 2.4 Join Request / Role Upgrade (Non-Owner roles)
            if (profile.role != UserRoles.OWNER && onSubmitJoinRoleRequest != null) {
                JoinRoleRequestCard(
                    profile = profile,
                    myAccessRequests = myAccessRequests,
                    isBusy = isBusy,
                    onSubmitJoinRoleRequest = onSubmitJoinRoleRequest
                )
            }

            // 2.5 Change / Clear Own Portal Password & Notification Settings Cards
            var showChangePasswordDialog by remember { mutableStateOf(false) }
            var showClearPasswordConfirm by remember { mutableStateOf(false) }
            var isClearingPassword by remember { mutableStateOf(false) }
            val hasPortalPassword = profile.portalPasswordHash.isNotBlank()
            PortalCard(accentColor = AuditSapphire) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Key, contentDescription = null, tint = AuditSapphire)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (onOpenNotificationSettings != null) "የመለያ ደህንነት እና ማሳወቂያዎች" else "የመለያ ደህንነት (የይለፍ ቃል)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = when {
                                hasPortalPassword -> "የመተግበሪያ መቆለፊያ (የይለፍ ቃል) በርቷል፤ መቀየር ወይም ማጽዳት ይችላሉ"
                                onOpenNotificationSettings != null -> "የይለፍ ቃል ያዘጋጁ ወይም የማሳወቂያ ቅንብሮችን ያስተካክሉ"
                                else -> "የይለፍ ቃልዎን ያዘጋጁ፤ መተግበሪያው ሲከፈት መቆለፊያ እንዲጠይቅ ያድርጉ"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = { showChangePasswordDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("profile_change_password_btn")
                    ) {
                        Icon(Icons.Filled.LockReset, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (hasPortalPassword) "የይለፍ ቃል ቀይር" else "የይለፍ ቃል አዘጋጅ",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (onOpenNotificationSettings != null) {
                        OutlinedButton(
                            onClick = onOpenNotificationSettings,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("profile_open_notif_settings_btn")
                        ) {
                            Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("ማሳወቂያ ቅንብር", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    } else if (hasPortalPassword && onLockApp != null) {
                        OutlinedButton(
                            onClick = onLockApp,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("profile_lock_app_btn")
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("መተግበሪያውን ቆልፍ", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (hasPortalPassword) {
                    if (onOpenNotificationSettings != null && onLockApp != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onLockApp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("profile_lock_app_owner_btn")
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("መተግበሪያውን ቆልፍ")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { showClearPasswordConfirm = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("profile_clear_password_btn")
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("የይለፍ ቃል አጽዳ / አስወግድ")
                    }
                }
            }

            if (showClearPasswordConfirm) {
                AlertDialog(
                    onDismissRequest = { if (!isClearingPassword) showClearPasswordConfirm = false },
                    icon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = AlertCrimson) },
                    title = { Text("የይለፍ ቃል ይጽዳ?", fontWeight = FontWeight.Bold) },
                    text = {
                        Text("የተቀመጠው የይለፍ ቃል ይጠፋል፤ መተግበሪያው ሲከፈት ከዚህ በኋላ የይለፍ ቃል አይጠይቅም።")
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                isClearingPassword = true
                                onClearMyPassword(
                                    {
                                        isClearingPassword = false
                                        showClearPasswordConfirm = false
                                    },
                                    {
                                        isClearingPassword = false
                                        showClearPasswordConfirm = false
                                    }
                                )
                            },
                            enabled = !isClearingPassword,
                            colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson),
                            modifier = Modifier.testTag("profile_confirm_clear_password_btn")
                        ) {
                            Text(if (isClearingPassword) "በማጽዳት ላይ..." else "አጽዳ / አስወግድ")
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = { showClearPasswordConfirm = false },
                            enabled = !isClearingPassword
                        ) { Text("ይቅር") }
                    }
                )
            }

            if (showChangePasswordDialog) {
                SelfChangePasswordDialog(
                    hasExistingPassword = hasPortalPassword,
                    onDismiss = { showChangePasswordDialog = false },
                    onSave = { newPw, onSaved, onError ->
                        onChangeMyPassword(newPw, onSaved, onError)
                    },
                    onClearPassword = { onCleared, onError ->
                        onClearMyPassword(onCleared, onError)
                    }
                )
            }

            // 3. App Version & In-Place Updater Card (visible ONLY in Profile page)
            AppVersionAndUpdateCard(settings = settings)

            // 4. Account Session & Logout Card
            PortalCard(accentColor = AlertCrimson.copy(alpha = 0.55f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = null,
                        tint = AlertCrimson,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ከመለያ ውጣ",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "የገቡበት መለያ፡ ${profile.email}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onSignOut,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AlertCrimson,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("profile_sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.auth_sign_out))
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun OwnerMemberProfilesTab(
    ownerUid: String,
    allUsers: List<UserProfile>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onEditUser: (UserProfile) -> Unit,
    onDeleteUser: (UserProfile) -> Unit = {},
    onSignOut: () -> Unit
) {
    val filteredUsers = remember(allUsers, searchQuery) {
        allUsers.filter { user ->
            searchQuery.isBlank() ||
                user.displayName.contains(searchQuery, ignoreCase = true) ||
                user.phone.contains(searchQuery, ignoreCase = true) ||
                user.idNumber.contains(searchQuery, ignoreCase = true) ||
                user.yenesehaAbat.contains(searchQuery, ignoreCase = true) ||
                user.department.contains(searchQuery, ignoreCase = true) ||
                user.batch.contains(searchQuery, ignoreCase = true) ||
                user.serviceDepartment.contains(searchQuery, ignoreCase = true) ||
                user.responsibility.contains(searchQuery, ignoreCase = true) ||
                user.email.contains(searchQuery, ignoreCase = true)
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            SectionHeader(
                title = "የተጠቃሚዎች መገለጫ አስተዳደር (${allUsers.size})",
                subtitle = "ኃላፊ የማንኛውንም አባል መገለጫ፣ ዲፓርትመንት፣ ባች፣ የአገልግሎት ክፍል እና ኃላፊነት ማስተካከል ይችላል"
            )
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                label = { Text("ፈልግ (ስም፣ ስልክ፣ መታወቂያ፣ ዲፓርትመንት፣ ክፍል፣ ኃላፊነት)") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("owner_profile_search_input")
            )
        }

        if (filteredUsers.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.PeopleOutline,
                    title = "ተጠቃሚ አልተገኘም",
                    message = "ከፍለጋዎ ጋር የሚዛመድ የተጠቃሚ መገለጫ የለም።"
                )
            }
        } else {
            items(filteredUsers, key = { "owner_prof_${it.id.ifBlank { it.uid }}" }) { member ->
                val accent = when (member.role) {
                    UserRoles.OWNER -> HeritageGold
                    UserRoles.ADMIN -> AuditSapphire
                    UserRoles.AUDITOR -> ComplianceEmerald
                    UserRoles.SIRA_ASFETSAMI -> AuditSapphire
                    UserRoles.MAEKEL -> MaterialTheme.colorScheme.tertiary
                    else -> MaterialTheme.colorScheme.outline
                }
                PortalCard(accentColor = accent) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = member.displayName.ifBlank { "ያልተሰየመ ተጠቃሚ" } +
                                    if (member.uid == ownerUid) " (እርስዎ)" else "",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = member.email,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        RoleBadge(role = member.role)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    ProfileSnapshotItem(
                        icon = Icons.Filled.Phone,
                        label = "ስልክ",
                        value = member.phone,
                        placeholder = "አልተሞላም"
                    )
                    ProfileSnapshotItem(
                        icon = Icons.Filled.Badge,
                        label = "መታወቂያ",
                        value = member.idNumber,
                        placeholder = "አልተሞላም"
                    )
                    ProfileSnapshotItem(
                        icon = Icons.Filled.VolunteerActivism,
                        label = "የንስሐ አባት",
                        value = member.yenesehaAbat,
                        placeholder = "አልተሞላም"
                    )
                    ProfileSnapshotItem(
                        icon = Icons.Filled.AccountBalance,
                        label = "ዲፓርትመንት / ባች",
                        value = listOf(member.department, member.batch).filter { it.isNotBlank() }.joinToString(" • "),
                        placeholder = "አልተሞላም"
                    )
                    ProfileSnapshotItem(
                        icon = Icons.Filled.AccountTree,
                        label = "የአገልግሎት ክፍል / ኃላፊነት",
                        value = listOf(member.serviceDepartment, member.responsibility).filter { it.isNotBlank() }.joinToString(" • "),
                        placeholder = "አልተሞላም"
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = { onEditUser(member) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("owner_edit_member_profile_${member.uid}")
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("መገለጫ አስተካክል")
                        }
                        if (member.uid != ownerUid && member.role != UserRoles.OWNER) {
                            OutlinedButton(
                                onClick = { onDeleteUser(member) },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("owner_profile_delete_user_${member.uid}")
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = "ተጠቃሚ አስወግድ", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedButton(
                onClick = onSignOut,
                border = BorderStroke(1.dp, AlertCrimson.copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("owner_members_sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.auth_sign_out))
            }
        }
    }
}

@Composable
private fun ProfileSnapshotItem(
    icon: ImageVector,
    label: String,
    value: String,
    placeholder: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    val isMissing = value.isBlank()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = if (isMissing) placeholder else value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isMissing) FontWeight.Normal else FontWeight.SemiBold,
            color = if (isMissing) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f) else valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Reusable dialog allowing the Department Owner to edit ANY user's profile fields
 * (Full Name, Phone Number, ID Number, Yeneseha Abat, and Sex).
 */
@Composable
fun OwnerEditUserProfileDialog(
    targetUser: UserProfile,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        targetUid: String,
        displayName: String,
        phone: String,
        sex: String,
        idNumber: String,
        yenesehaAbat: String,
        department: String,
        batch: String,
        serviceDepartment: String,
        responsibility: String
    ) -> Unit
) {
    var fullName by remember(targetUser.uid) { mutableStateOf(targetUser.displayName) }
    var phone by remember(targetUser.uid) { mutableStateOf(targetUser.phone) }
    var idNumber by remember(targetUser.uid) { mutableStateOf(targetUser.idNumber) }
    var yenesehaAbat by remember(targetUser.uid) { mutableStateOf(targetUser.yenesehaAbat) }
    var department by remember(targetUser.uid) { mutableStateOf(targetUser.department) }
    var batch by remember(targetUser.uid) { mutableStateOf(targetUser.batch) }
    var serviceDepartment by remember(targetUser.uid) { mutableStateOf(targetUser.serviceDepartment) }
    var responsibility by remember(targetUser.uid) { mutableStateOf(targetUser.responsibility) }
    var sex by remember(targetUser.uid) {
        mutableStateOf(targetUser.sex.ifBlank { SexOptions.MALE })
    }
    val officialServiceDepts = remember { SeedData.officialDepartments().map { it.amharicName } }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        icon = {
            Icon(
                imageVector = Icons.Filled.Edit,
                contentDescription = null,
                tint = HeritageGold
            )
        },
        title = {
            Text(
                text = "የተጠቃሚ ፕሮፋይል አስተካክል",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = targetUser.email,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text(stringResource(R.string.profile_label_name)) },
                    placeholder = { Text(stringResource(R.string.profile_placeholder_name)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("owner_dialog_name_input")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text(stringResource(R.string.profile_label_phone)) },
                    placeholder = { Text(stringResource(R.string.profile_placeholder_phone)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("owner_dialog_phone_input")
                )
                OutlinedTextField(
                    value = idNumber,
                    onValueChange = { idNumber = it },
                    label = { Text(stringResource(R.string.profile_label_id)) },
                    placeholder = { Text(stringResource(R.string.profile_placeholder_id)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("owner_dialog_id_input")
                )
                OutlinedTextField(
                    value = yenesehaAbat,
                    onValueChange = { yenesehaAbat = it },
                    label = { Text(stringResource(R.string.profile_label_yeneseha_abat)) },
                    placeholder = { Text(stringResource(R.string.profile_placeholder_yeneseha_abat)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("owner_dialog_yeneseha_abat_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = department,
                        onValueChange = { department = it },
                        label = { Text("ዲፓርትመንት") },
                        singleLine = true,
                        modifier = Modifier.weight(1.2f)
                    )
                    OutlinedTextField(
                        value = batch,
                        onValueChange = { batch = it },
                        label = { Text("ባች") },
                        singleLine = true,
                        modifier = Modifier.weight(0.8f)
                    )
                }
                Text("የአገልግሎት ክፍል", style = MaterialTheme.typography.labelLarge)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    officialServiceDepts.forEach { deptName ->
                        FilterChip(
                            selected = serviceDepartment == deptName,
                            onClick = { serviceDepartment = deptName },
                            label = { Text(deptName, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedTextField(
                    value = serviceDepartment,
                    onValueChange = { serviceDepartment = it },
                    label = { Text("የአገልግሎት ክፍል") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("ኃላፊነት", style = MaterialTheme.typography.labelLarge)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ResponsibilityOptions.ALL.forEach { option ->
                        FilterChip(
                            selected = responsibility == option,
                            onClick = { responsibility = option },
                            label = { Text(option, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Text("ጾታ", style = MaterialTheme.typography.labelLarge)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SexOptions.ALL.forEach { option ->
                        FilterChip(
                            selected = sex == option,
                            onClick = { sex = option },
                            label = { Text(if (option == SexOptions.MALE) "ወንድ" else "ሴት") },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        targetUser.uid,
                        fullName.trim(),
                        phone.trim(),
                        sex,
                        idNumber.trim(),
                        yenesehaAbat.trim(),
                        department.trim(),
                        batch.trim(),
                        serviceDepartment.trim(),
                        responsibility.trim()
                    )
                },
                enabled = !isBusy && fullName.isNotBlank(),
                modifier = Modifier.testTag("owner_dialog_save_profile_btn")
            ) {
                Text(stringResource(R.string.profile_save_cta))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isBusy
            ) {
                Text("ይቅር")
            }
        }
    )
}

@Composable
private fun SelfChangePasswordDialog(
    hasExistingPassword: Boolean,
    onDismiss: () -> Unit,
    onSave: (newPassword: String, onSaved: () -> Unit, onError: (String) -> Unit) -> Unit,
    onClearPassword: (onCleared: () -> Unit, onError: (String) -> Unit) -> Unit
) {
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        icon = { Icon(Icons.Filled.LockReset, contentDescription = null, tint = AuditSapphire) },
        title = {
            Text(
                text = if (hasExistingPassword) "የይለፍ ቃል ቀይር / አጽዳ" else "የይለፍ ቃል አዘጋጅ",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (hasExistingPassword) {
                        "ቢያንስ 6 ፊደላት ወይም ቁጥሮች ያሉት አዲስ የይለፍ ቃል ያስገቡ ወይም የተቀመጠውን የይለፍ ቃል ያጽዱ።"
                    } else {
                        "ቢያንስ 6 ፊደላት ወይም ቁጥሮች ያሉት አዲስ የይለፍ ቃል ያስገቡ።"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = newPassword,
                    onValueChange = {
                        newPassword = it
                        errorMessage = null
                    },
                    label = { Text("አዲስ የይለፍ ቃል") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        TextButton(onClick = { showPassword = !showPassword }) {
                            Text(
                                text = if (showPassword) "ደብቅ" else "አሳይ",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("self_new_password_input")
                )
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = {
                        confirmPassword = it
                        errorMessage = null
                    },
                    label = { Text("አዲሱን የይለፍ ቃል ያረጋግጡ") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("self_confirm_password_input")
                )
                if (hasExistingPassword) {
                    OutlinedButton(
                        onClick = {
                            isSaving = true
                            errorMessage = null
                            onClearPassword(
                                {
                                    isSaving = false
                                    onDismiss()
                                },
                                { err ->
                                    isSaving = false
                                    errorMessage = err
                                }
                            )
                        },
                        enabled = !isSaving,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("self_clear_password_btn")
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("የይለፍ ቃል አጽዳ / አስወግድ")
                    }
                }
                errorMessage?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = AlertCrimson
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = newPassword.trim()
                    when {
                        trimmed.length < 6 -> errorMessage = "የይለፍ ቃሉ ቢያንስ 6 ፊደላት/ቁጥሮች መሆን አለበት።"
                        trimmed != confirmPassword.trim() -> errorMessage = "ሁለቱ የይለፍ ቃላት አይመሳሰሉም።"
                        else -> {
                            isSaving = true
                            errorMessage = null
                            onSave(
                                trimmed,
                                {
                                    isSaving = false
                                    onDismiss()
                                },
                                { err ->
                                    isSaving = false
                                    errorMessage = err
                                }
                            )
                        }
                    }
                },
                enabled = !isSaving && newPassword.trim().length >= 6,
                modifier = Modifier.testTag("self_change_password_confirm_btn")
            ) {
                Text(if (isSaving) "በማስቀመጥ ላይ..." else "አስቀምጥ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) { Text("ይቅር") }
        }
    )
}

