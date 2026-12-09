package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.auth.AuthManager
import com.example.data.model.AccessRequest
import com.example.data.model.BOOTSTRAPPED_OWNER_EMAIL
import com.example.data.model.ResponsibilityOptions
import com.example.data.model.SeedData
import com.example.data.model.SexOptions
import com.example.data.model.UserProfile
import com.example.ui.components.FellowshipLogoImage
import com.example.ui.components.PortalCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.GoogleBrandBlue
import com.example.ui.theme.GoogleBrandGreen
import com.example.ui.theme.GoogleBrandRed
import com.example.ui.theme.GoogleBrandYellow
import com.example.ui.theme.HeritageGold
import com.example.ui.theme.LoginBrandIndigo
import com.example.ui.theme.LoginCanvasLight
import com.example.ui.theme.LoginCardBorder
import com.example.ui.theme.LoginCardSurface
import com.example.ui.theme.LoginIndigoGlow
import com.example.ui.theme.LoginIndigoGlowSoft
import com.example.ui.theme.LoginTextMuted
import com.example.ui.theme.LoginTextPrimary
import kotlinx.coroutines.Job

/**
 * Effortless 1-tap Google Sign-In screen backed exclusively by Firebase Auth + Jetpack Credential Manager
 * (`GetSignInWithGoogleOption`). Works immediately for both new and existing users — no password or
 * manual registration form required to enter the app.
 */
@Composable
fun SignInScreen(
    onAuthCompleted: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { AuthManager.getCredentialManagerOrNull(context) }

    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    var mismatchedApkSha1 by remember { mutableStateOf<String?>(null) }
    var sha1Copied by remember { mutableStateOf(false) }
    var activeAuthJob by remember { mutableStateOf<Job?>(null) }

    val handleGoogleAuth: () -> Unit = {
        if (!isLoading) {
            activeAuthJob?.cancel()
            isLoading = true
            errorMessage = null
            infoMessage = null
            mismatchedApkSha1 = null
            sha1Copied = false
            activeAuthJob = AuthManager.signInInteractive(
                context = context,
                credentialManager = credentialManager,
                scope = scope,
                onAuthSuccess = {
                    isLoading = false
                    mismatchedApkSha1 = null
                    onAuthCompleted()
                },
                onAuthError = { msg ->
                    isLoading = false
                    errorMessage = msg
                },
                onAuthCancelled = { reason, wrongSha1 ->
                    isLoading = false
                    if (!wrongSha1.isNullOrBlank()) {
                        mismatchedApkSha1 = wrongSha1
                        errorMessage = "የመተግበሪያው የደህንነት ቁልፍ ($wrongSha1) ገና አልተመዘገበም። እባክዎ ቁልፉን ቀድተው ለአስተዳዳሪው ያሳውቁ።"
                    } else {
                        infoMessage = if (!reason.isNullOrBlank() && !reason.contains("cancelled by the user", ignoreCase = true)) {
                            "የጎግል መለያ መምረጫው አልተከፈተም። እባክዎ እንደገና ይሞክሩ።"
                        } else {
                            "መግባት ተሰርዟል። ለመቀጠል 'በጎግል ይግቡ' የሚለውን ይጫኑ።"
                        }
                    }
                }
            )
        }
    }

    val cardShape = RoundedCornerShape(28.dp)

    Scaffold(containerColor = LoginCanvasLight) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(LoginCanvasLight)
                .padding(padding)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 28.dp)
            ) {
                Surface(
                    shape = cardShape,
                    color = LoginCardSurface,
                    border = BorderStroke(1.dp, LoginCardBorder),
                    shadowElevation = 0.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 430.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                    ) {
                        GlowingGridHeaderBackdrop(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .align(Alignment.TopCenter)
                        )

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 32.dp)
                        ) {
                            FellowshipLogoImage(customLogoBase64 = "", size = 76.dp)
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = stringResource(R.string.app_name),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = LoginBrandIndigo,
                                letterSpacing = (-0.3).sp
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.auth_title),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = LoginTextMuted,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(16.dp))

                            Text(
                                text = stringResource(R.string.auth_welcome_back),
                                fontSize = 25.sp,
                                fontWeight = FontWeight.Bold,
                                color = LoginTextPrimary,
                                letterSpacing = (-0.4).sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.auth_welcome_subtitle),
                                fontSize = 13.5.sp,
                                color = LoginTextMuted,
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(26.dp))

                            // Primary 1-Tap Google Sign-In Button
                            Surface(
                                onClick = handleGoogleAuth,
                                enabled = !isLoading,
                                shape = CircleShape,
                                color = LoginCardSurface,
                                border = BorderStroke(1.5.dp, LoginBrandIndigo.copy(alpha = 0.45f)),
                                shadowElevation = 0.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp)
                                    .testTag("google_circle_sign_in_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 20.dp)
                                ) {
                                    if (isLoading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = LoginBrandIndigo,
                                            strokeWidth = 2.2.dp
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = stringResource(R.string.auth_signing_in),
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = LoginTextPrimary
                                        )
                                    } else {
                                        GoogleLogoMark(modifier = Modifier.size(22.dp))
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = stringResource(R.string.auth_google_sign_in),
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = LoginTextPrimary
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))
                            Surface(
                                color = LoginBrandIndigo.copy(alpha = 0.06f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.VerifiedUser,
                                        contentDescription = null,
                                        tint = LoginBrandIndigo,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "በአንድ ንክኪ በቀጥታ ይግቡ — የይለፍ ቃልም ሆነ ረጅም ቅጽ መሙላት አያስፈልግም።",
                                        fontSize = 12.sp,
                                        color = LoginTextMuted
                                    )
                                }
                            }

                            if (infoMessage != null) {
                                Spacer(modifier = Modifier.height(14.dp))
                                Surface(
                                    color = ComplianceEmerald.copy(alpha = 0.08f),
                                    border = BorderStroke(1.dp, ComplianceEmerald.copy(alpha = 0.3f)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = infoMessage.orEmpty(),
                                        fontSize = 12.sp,
                                        color = LoginTextPrimary,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }

                            if (errorMessage != null) {
                                Spacer(modifier = Modifier.height(14.dp))
                                Surface(
                                    color = AlertCrimson.copy(alpha = 0.08f),
                                    border = BorderStroke(1.dp, AlertCrimson.copy(alpha = 0.28f)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.ErrorOutline,
                                            contentDescription = null,
                                            tint = AlertCrimson,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = errorMessage.orEmpty(),
                                            fontSize = 12.sp,
                                            color = AlertCrimson,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }

                            if (mismatchedApkSha1 != null) {
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = {
                                        val sha1 = mismatchedApkSha1
                                        if (!sha1.isNullOrBlank()) {
                                            runCatching {
                                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                clipboard?.setPrimaryClip(ClipData.newPlainText("የመተግበሪያ ቁልፍ", sha1))
                                            }
                                            sha1Copied = true
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("copy_apk_sha1_button")
                                ) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (sha1Copied) "ተቀድቷል!" else "የመተግበሪያ ቁልፍ ቅዳ",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = stringResource(R.string.auth_subtitle),
                    fontSize = 11.5.sp,
                    color = LoginTextMuted,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

/**
 * New user registration form collecting all required and optional Gibi Gubae member fields:
 * ሙሉ ስም, ስልክ ቁጥር, መታወቂያ ቁጥር (NSR OR SSR 1234/56), የንስሐ አባት (አማራጭ),
 * ዲፓርትመንት, ባች, የአገልግሎት ክፍል (አማራጭ), ኃላፊነት (አማራጭ), and ጾታ (አማራጭ).
 */
@Composable
fun CompleteProfileScreen(
    defaultName: String,
    email: String,
    isBusy: Boolean,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onSubmitProfile: (
        fullName: String,
        phone: String,
        idNumber: String,
        department: String,
        batch: String,
        yenesehaAbat: String,
        serviceDepartment: String,
        responsibility: String,
        sex: String
    ) -> Unit,
    onSignOut: () -> Unit
) {
    val fallbackName = remember(defaultName, email) {
        defaultName.trim().ifBlank {
            email.substringBefore("@").trim().ifBlank { "WKU Member" }
        }
    }
    val isBootstrapOwner = remember(email) {
        email.equals(BOOTSTRAPPED_OWNER_EMAIL, ignoreCase = true)
    }
    val idPattern = remember {
        Regex("""^(?:NSR|SSR)[\s/-]*\d{3,5}[\s/-]*\d{2,4}$""", RegexOption.IGNORE_CASE)
    }
    val serviceDepartmentSuggestions = remember {
        SeedData.officialDepartments().map { it.amharicName } + "ጽሕፈት ቤት"
    }

    var fullName by remember(fallbackName) { mutableStateOf(fallbackName) }
    var phone by remember { mutableStateOf("") }
    var idNumber by remember { mutableStateOf("") }
    var yenesehaAbat by remember { mutableStateOf("") }
    var department by remember { mutableStateOf("") }
    var batch by remember { mutableStateOf("") }
    var serviceDepartment by remember { mutableStateOf("") }
    var responsibility by remember { mutableStateOf("") }
    var sex by remember { mutableStateOf("") }

    val trimmedId = idNumber.trim()
    val isIdValid = idPattern.matches(trimmedId)
    val showIdError = trimmedId.isNotEmpty() && !isIdValid
    val canSubmit = !isBusy &&
        fullName.isNotBlank() &&
        phone.isNotBlank() &&
        isIdValid &&
        department.isNotBlank() &&
        batch.isNotBlank()

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 540.dp)
            ) {
                FellowshipLogoImage(customLogoBase64 = "", size = 72.dp)
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "የአዲስ ተመዝጋቢ መረጃ መሙያ",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = email,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(16.dp))

                PortalCard {
                    if (isBootstrapOwner) {
                        Surface(
                            color = HeritageGold.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, HeritageGold),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(12.dp)
                            ) {
                                Icon(Icons.Filled.Shield, contentDescription = null, tint = HeritageGold)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "የተረጋገጠ የክፍሉ ኃላፊ — መረጃዎን ካስገቡ በኋላ በሙሉ የኃላፊነት ፍቃድ ይከፈታል።",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = HeritageGold
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    } else {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "እባክዎ የሚጠየቁትን መሠረታዊ መረጃዎች (*) በትክክል ይሙሉ፤ አማራጭ መስኮችን እንደ አስፈላጊነቱ ማስገባት ይችላሉ።",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    // 1. ሙሉ ስም *
                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        label = { Text("ሙሉ ስም *") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("register_name_input")
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    // 2. ስልክ ቁጥር *
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("ስልክ ቁጥር *") },
                        placeholder = { Text("09xxxxxxxx") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("register_phone_input")
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    // 3. መታወቂያ ቁጥር (NSR OR SSR 1234/56) *
                    OutlinedTextField(
                        value = idNumber,
                        onValueChange = { idNumber = it.uppercase() },
                        label = { Text("መታወቂያ ቁጥር (NSR ወይም SSR 1234/56) *") },
                        placeholder = { Text("ለምሳሌ፡ NSR 1234/16 ወይም SSR/1234/16") },
                        isError = showIdError,
                        supportingText = if (showIdError) {
                            { Text("በ NSR ወይም SSR የሚጀምር ትክክለኛ መታወቂያ ያስገቡ (ለምሳሌ NSR 1234/16)") }
                        } else null,
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("register_id_number_input")
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    // 4. የንስሐ አባት (አማራጭ)
                    OutlinedTextField(
                        value = yenesehaAbat,
                        onValueChange = { yenesehaAbat = it },
                        label = { Text("የንስሐ አባት (አማራጭ)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("register_yeneseha_abat_input")
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    // 5. ዲፓርትመንት * & 6. ባች *
                    OutlinedTextField(
                        value = department,
                        onValueChange = { department = it },
                        label = { Text("ዲፓርትመንት *") },
                        placeholder = { Text("ለምሳሌ፡ ሶፍትዌር ምህንድስና") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("register_department_input")
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = batch,
                        onValueChange = { batch = it },
                        label = { Text("ባች / ዓመት *") },
                        placeholder = { Text("ለምሳሌ፡ 2016 / 3ኛ ዓመት") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("register_batch_input")
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    // 7. የአገልግሎት ክፍል (አማራጭ)
                    OutlinedTextField(
                        value = serviceDepartment,
                        onValueChange = { serviceDepartment = it },
                        label = { Text("የአገልግሎት ክፍል (አማራጭ)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("register_service_department_input")
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        serviceDepartmentSuggestions.forEach { deptName ->
                            FilterChip(
                                selected = serviceDepartment == deptName,
                                onClick = {
                                    serviceDepartment = if (serviceDepartment == deptName) "" else deptName
                                },
                                label = { Text(deptName, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))

                    // 8. ኃላፊነት (አማራጭ)
                    Text("ኃላፊነት (አማራጭ)", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        ResponsibilityOptions.ALL.forEach { option ->
                            FilterChip(
                                selected = responsibility == option,
                                onClick = { responsibility = if (responsibility == option) "" else option },
                                label = { Text(option) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("register_responsibility_$option")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))

                    Text("ጾታ (አማራጭ)", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        SexOptions.ALL.forEach { option ->
                            FilterChip(
                                selected = sex == option,
                                onClick = { sex = if (sex == option) "" else option },
                                label = { Text(if (option == SexOptions.MALE) "ወንድ" else "ሴት") },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("register_sex_$option")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))
                    Button(
                        onClick = {
                            onSubmitProfile(
                                fullName.trim(),
                                phone.trim(),
                                trimmedId.uppercase(),
                                department.trim(),
                                batch.trim(),
                                yenesehaAbat.trim(),
                                serviceDepartment.trim(),
                                responsibility.trim(),
                                sex
                            )
                        },
                        enabled = canSubmit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("submit_registration_button")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("ምዝገባ አጠናቅቅና ግባ")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(
                        onClick = onSignOut,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.auth_sign_out))
                    }
                }
            }
        }
    }
}

/**
 * Waiting / Rejected Approval Gate Screen for any legacy pending or rejected accounts.
 */
@Composable
fun ApprovalWaitingScreen(
    profile: UserProfile,
    rejected: Boolean,
    myRequests: List<AccessRequest>,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onSubmitInquiry: (type: String, details: String) -> Unit,
    onSignOut: () -> Unit
) {
    var showInquiryDialog by remember { mutableStateOf(false) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
            ) {
                Icon(
                    imageVector = if (rejected) Icons.Filled.GppBad else Icons.Filled.HourglassTop,
                    contentDescription = null,
                    tint = if (rejected) AlertCrimson else HeritageGold,
                    modifier = Modifier.size(64.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = if (rejected) stringResource(R.string.auth_rejected_title) else stringResource(R.string.auth_pending_title),
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (rejected) {
                        "የመግቢያ ጥያቄዎ በአስተዳደሩ ውድቅ ተደርጓል። ተጨማሪ ማብራሪያ ካለዎት የመለያ እገዛ መልዕክት ይላኩ።"
                    } else {
                        stringResource(R.string.auth_pending_body)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))

                PortalCard {
                    Text("ስም: ${profile.displayName}", style = MaterialTheme.typography.titleSmall)
                    Text("ኢሜይል: ${profile.email}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(6.dp))
                    StatusPill(
                        text = profile.status.uppercase(),
                        containerColor = if (rejected) AlertCrimson.copy(alpha = 0.2f) else HeritageGold.copy(alpha = 0.2f),
                        contentColor = if (rejected) AlertCrimson else HeritageGold
                    )
                    if (myRequests.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(8.dp))
                        myRequests.forEach { req ->
                            Text(
                                text = "• [${req.status}] ${req.details}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (req.status == "resolved") ComplianceEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = { showInquiryDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("open_access_help_button")
                        ) {
                            Text(stringResource(R.string.auth_access_help))
                        }
                        Button(
                            onClick = onSignOut,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("waiting_sign_out_button")
                        ) {
                            Text(stringResource(R.string.auth_sign_out))
                        }
                    }
                }
            }
        }
    }

    if (showInquiryDialog) {
        var details by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showInquiryDialog = false },
            title = { Text("የመለያ እገዛ") },
            text = {
                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it },
                    label = { Text("ዝርዝር መልዕክት") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (details.isNotBlank()) {
                            onSubmitInquiry("access_recovery", details.trim())
                            showInquiryDialog = false
                        }
                    },
                    enabled = details.isNotBlank()
                ) { Text("ላክ") }
            },
            dismissButton = {
                TextButton(onClick = { showInquiryDialog = false }) { Text("ይቅር") }
            }
        )
    }
}

@Composable
private fun GlowingGridHeaderBackdrop(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.background(
            brush = Brush.verticalGradient(
                colors = listOf(
                    LoginIndigoGlow.copy(alpha = 0.10f),
                    LoginIndigoGlowSoft.copy(alpha = 0.03f),
                    Color.Transparent
                )
            )
        )
    )
}

@Composable
private fun GoogleLogoMark(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val strokeWidth = size.minDimension * 0.21f
        val inset = strokeWidth / 2f
        val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
        val topLeft = Offset(inset, inset)
        val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Butt)

        drawArc(GoogleBrandRed, 215f, 105f, false, topLeft, arcSize, style = stroke)
        drawArc(GoogleBrandYellow, 140f, 78f, false, topLeft, arcSize, style = stroke)
        drawArc(GoogleBrandGreen, 45f, 98f, false, topLeft, arcSize, style = stroke)
        drawArc(GoogleBrandBlue, -5f, 55f, false, topLeft, arcSize, style = stroke)
        val centerY = size.height * 0.5f
        drawLine(
            color = GoogleBrandBlue,
            start = Offset(size.width * 0.50f, centerY),
            end = Offset(size.width * 0.96f, centerY),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Butt
        )
    }
}

@Composable
fun PortalPasswordLockScreen(
    profile: UserProfile,
    customLogoBase64: String,
    snackbarHostState: SnackbarHostState,
    onVerifyPassword: (enteredPassword: String, onResult: (Boolean) -> Unit) -> Unit,
    onSubmitForgotPasswordRequest: (details: String) -> Unit,
    onSignOut: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var isVerifying by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var resetRequestSent by remember { mutableStateOf(false) }

    val tryUnlock: () -> Unit = {
        val candidate = password.trim()
        when {
            candidate.isBlank() -> errorText = "እባክዎ የይለፍ ቃልዎን ያስገቡ።"
            !isVerifying -> {
                isVerifying = true
                errorText = null
                onVerifyPassword(candidate) { ok ->
                    isVerifying = false
                    if (!ok) {
                        errorText = "ያስገቡት የይለፍ ቃል ትክክል አይደለም። እባክዎ ደግመው ይሞክሩ።"
                    }
                }
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = LoginCanvasLight
    ) { padding ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 28.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = LoginCardSurface,
                border = BorderStroke(1.dp, LoginCardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 430.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 28.dp)
                ) {
                    FellowshipLogoImage(customLogoBase64 = customLogoBase64, size = 82.dp)
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.app_name),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = LoginBrandIndigo,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        color = LoginBrandIndigo.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = LoginBrandIndigo,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "የመተግበሪያ መቆለፊያ (የይለፍ ቃል)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = LoginBrandIndigo
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = profile.displayName.ifBlank { profile.email },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = LoginTextPrimary,
                        textAlign = TextAlign.Center
                    )
                    if (profile.email.isNotBlank()) {
                        Text(
                            text = profile.email,
                            style = MaterialTheme.typography.bodySmall,
                            color = LoginTextMuted,
                            textAlign = TextAlign.Center
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "መለያዎ በየይለፍ ቃል ተቆልፏል። ለመቀጠል የይለፍ ቃልዎን ያስገቡ።",
                        style = MaterialTheme.typography.bodySmall,
                        color = LoginTextMuted,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(18.dp))
                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            errorText = null
                        },
                        label = { Text("የይለፍ ቃል") },
                        singleLine = true,
                        enabled = !isVerifying,
                        isError = errorText != null,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Key,
                                contentDescription = null,
                                tint = LoginBrandIndigo
                            )
                        },
                        trailingIcon = {
                            TextButton(onClick = { showPassword = !showPassword }) {
                                Text(
                                    text = if (showPassword) "ደብቅ" else "አሳይ",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        },
                        visualTransformation = if (showPassword) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { tryUnlock() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("portal_lock_password_input")
                    )

                    if (errorText != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            color = AlertCrimson.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, AlertCrimson.copy(alpha = 0.25f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ErrorOutline,
                                    contentDescription = null,
                                    tint = AlertCrimson,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = errorText.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AlertCrimson
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))
                    Button(
                        onClick = tryUnlock,
                        enabled = !isVerifying && password.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("portal_lock_unlock_button")
                    ) {
                        if (isVerifying) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("በማረጋገጥ ላይ...")
                        } else {
                            Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("ክፈት", fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    if (resetRequestSent) {
                        Surface(
                            color = ComplianceEmerald.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "የይለፍ ቃል የማደስ ጥያቄዎ ለባለቤቱ ተልኳል።",
                                style = MaterialTheme.typography.bodySmall,
                                color = ComplianceEmerald,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = {
                                resetRequestSent = true
                                onSubmitForgotPasswordRequest(
                                    "ተጠቃሚው (${profile.displayName.ifBlank { profile.email }}) የመተግበሪያ መቆለፊያ የይለፍ ቃላቸውን ስለረሱ ዳግም እንዲያስተካክሉላቸው ጠይቀዋል።"
                                )
                            },
                            enabled = !resetRequestSent,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("portal_lock_forgot_btn")
                        ) {
                            Text(
                                text = "የይለፍ ቃል ረሳሁ",
                                style = MaterialTheme.typography.labelMedium,
                                textAlign = TextAlign.Center
                            )
                        }
                        OutlinedButton(
                            onClick = onSignOut,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("portal_lock_signout_btn")
                        ) {
                            Text(
                                text = "ከመለያ ውጣ",
                                style = MaterialTheme.typography.labelMedium,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

