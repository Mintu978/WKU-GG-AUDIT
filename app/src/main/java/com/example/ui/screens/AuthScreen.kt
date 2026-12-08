package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.auth.AuthManager
import com.example.data.firestore.FirestoreProvider
import com.example.data.model.AccessRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.example.data.model.BOOTSTRAPPED_OWNER_EMAIL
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

/**
 * Clean 1-tap Google Sign-In screen backed exclusively by Firebase Auth + Jetpack Credential Manager
 * (`GetSignInWithGoogleOption`). Works immediately for both new and existing users with zero manual setup.
 */
@Composable
fun SignInScreen(
    onAuthCompleted: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var credentialManager by remember(context) { mutableStateOf<androidx.credentials.CredentialManager?>(null) }

    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    var mismatchedApkSha1 by remember { mutableStateOf<String?>(null) }
    var sha1Copied by remember { mutableStateOf(false) }
    var autoSignInJob by remember { mutableStateOf<Job?>(null) }
    var activeAuthJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(Unit) {
        // Let the first rendered frame commit its SurfaceSyncGroup cleanly before
        // initializing CredentialManager Binder connections or Firestore SQLite cache.
        delay(1_200L)
        val cm = credentialManager ?: AuthManager.getCredentialManagerOrNull(context).also {
            credentialManager = it
        }
        scope.launch(Dispatchers.IO) {
            runCatching { FirestoreProvider.getInstance(context.applicationContext) }
        }
        // Fast silent auto sign-in for returning authorized users (skipped after manual sign-out)
        if (!AuthManager.skipNextAutoSignIn && !isLoading) {
            autoSignInJob = AuthManager.attemptAutoSignIn(
                context = context,
                credentialManager = cm,
                scope = scope,
                onAuthSuccess = {
                    isLoading = false
                    onAuthCompleted()
                },
                onUnauthenticated = { /* Stay quietly on the 1-tap Google button */ }
            )
        }
    }

    val handleGoogleAuth: () -> Unit = {
        if (!isLoading) {
            autoSignInJob?.cancel()
            autoSignInJob = null
            activeAuthJob?.cancel()
            isLoading = true
            errorMessage = null
            infoMessage = null
            mismatchedApkSha1 = null
            sha1Copied = false
            val cm = credentialManager ?: AuthManager.getCredentialManagerOrNull(context).also {
                credentialManager = it
            }
            activeAuthJob = AuthManager.signInInteractive(
                context = context,
                credentialManager = cm,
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
                        errorMessage = "የመተግበሪያው ፊርማ ቁልፍ ($wrongSha1) ገና አልተመዘገበም። እባክዎ ቁልፉን ቀድተው ለአስተዳዳሪው ያሳውቁ።"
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
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (size.width > 0f && size.height > 0f) {
                    val glowRadius = (size.minDimension * 0.68f).coerceAtLeast(1f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(LoginIndigoGlowSoft.copy(alpha = 0.09f), Color.Transparent),
                            center = Offset(size.width * 0.5f, size.height * 0.52f),
                            radius = glowRadius
                        ),
                        radius = glowRadius,
                        center = Offset(size.width * 0.5f, size.height * 0.52f)
                    )
                }
            }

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
                    shadowElevation = 6.dp,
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
                                .height(210.dp)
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
                                border = BorderStroke(1.5.dp, LoginBrandIndigo.copy(alpha = 0.35f)),
                                shadowElevation = 2.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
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
                                        text = "የይለፍ ቃል አያስፈልግም — አዲስ ተጠቃሚዎች በራስ-ሰር በጎብኚነት ይመዘገባሉ፤ ኃላፊው ሚና ይመድባል።",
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
 * First-time Profile Completion Screen for newly signed-in Google users without a Firestore profile yet.
 * Collects Full Name, Phone Number, Sex, and ID Number.
 */
@Composable
fun CompleteProfileScreen(
    defaultName: String,
    email: String,
    isBusy: Boolean,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onSubmitProfile: (fullName: String, phone: String, sex: String, idNumber: String) -> Unit,
    onSignOut: () -> Unit
) {
    val pending = remember(email) {
        AuthManager.pendingSignUpProfile?.takeIf {
            it.email.equals(email, ignoreCase = true) &&
                it.fullName.isNotBlank() &&
                it.phone.isNotBlank() &&
                it.idNumber.isNotBlank()
        }
    }
    var autoSubmitted by remember { mutableStateOf(false) }

    LaunchedEffect(pending) {
        if (pending != null && !autoSubmitted) {
            autoSubmitted = true
            onSubmitProfile(pending.fullName, pending.phone, pending.sex, pending.idNumber)
            AuthManager.pendingSignUpProfile = null
        }
    }

    val isBootstrapOwner = remember(email) {
        email.equals(BOOTSTRAPPED_OWNER_EMAIL, ignoreCase = true)
    }
    var fullName by remember(defaultName, pending) {
        mutableStateOf(pending?.fullName ?: defaultName)
    }
    var phone by remember(pending) { mutableStateOf(pending?.phone.orEmpty()) }
    var sex by remember(pending) { mutableStateOf(pending?.sex?.ifBlank { SexOptions.MALE } ?: SexOptions.MALE) }
    var idNumber by remember(pending) { mutableStateOf(pending?.idNumber.orEmpty()) }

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
                    text = "መረጃዎን ያጠናቅቁ",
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
                                    text = "የተረጋገጠ የክፍሉ ኃላፊ — መለያዎ በቀጥታ በሙሉ የኃላፊነት ፍቃድ ይከፈታል።",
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
                                text = "አዲስ መለያዎች በጎብኚነት ይመዘገባሉ። ከምዝገባ በኋላ የክፍሉ ኃላፊ ሚናዎን ሊመድብልዎ ይችላል።",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        label = { Text("ሙሉ ስም *") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("register_name_input")
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("ስልክ ቁጥር *") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("register_phone_input")
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    Text("ጾታ *", style = MaterialTheme.typography.labelLarge)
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
                                    .testTag("register_sex_$option")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = idNumber,
                        onValueChange = { idNumber = it },
                        label = { Text("መታወቂያ ቁጥር *") },
                        placeholder = { Text("ለምሳሌ፡ WKU/1234/16") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("register_id_number_input")
                    )

                    Spacer(modifier = Modifier.height(20.dp))
                    Button(
                        onClick = {
                            onSubmitProfile(fullName.trim(), phone.trim(), sex, idNumber.trim())
                        },
                        enabled = !isBusy && fullName.isNotBlank() && phone.isNotBlank() && idNumber.isNotBlank(),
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
                            Text("መዝግብና ቀጥል")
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
    Spacer(
        modifier = modifier.drawWithCache {
            val center = Offset(size.width * 0.5f, 0f)
            val glowRadius = (size.width * 0.72f).coerceAtLeast(1f)
            val glowBrush = Brush.radialGradient(
                colors = listOf(
                    LoginIndigoGlow.copy(alpha = 0.14f),
                    LoginIndigoGlowSoft.copy(alpha = 0.05f),
                    Color.Transparent
                ),
                center = center,
                radius = glowRadius
            )
            val gridRadius = maxOf(size.width * 0.65f, size.height, 1f)
            val gridBrush = Brush.radialGradient(
                colors = listOf(
                    LoginBrandIndigo.copy(alpha = 0.11f),
                    LoginBrandIndigo.copy(alpha = 0.04f),
                    Color.Transparent
                ),
                center = center,
                radius = gridRadius
            )
            val cell = 28.dp.toPx().coerceAtLeast(4f)
            val strokeStyle = Stroke(width = 1.dp.toPx())
            val gridPath = Path().apply {
                var x = 0f
                while (x <= size.width) {
                    moveTo(x, 0f)
                    lineTo(x, size.height)
                    x += cell
                }
                var y = 0f
                while (y <= size.height) {
                    moveTo(0f, y)
                    lineTo(size.width, y)
                    y += cell
                }
            }
            onDrawBehind {
                drawRect(brush = glowBrush)
                drawPath(path = gridPath, brush = gridBrush, style = strokeStyle)
            }
        }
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
