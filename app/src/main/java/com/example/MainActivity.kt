package com.example

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.ai.configureAppCheck
import com.example.data.auth.AuthManager
import com.example.data.auth.authStateFlow
import com.example.data.firestore.FirebaseBootstrapFlags
import com.example.data.firestore.FirestoreProvider
import com.example.data.model.UserProfile
import com.example.data.model.UserRoles
import com.example.data.offline.OfflineFormSyncManager
import com.example.data.offline.QueuedFirestoreWrite
import com.example.data.prefs.ThemePreferences
import com.example.data.repository.AuditRepository
import com.example.data.repository.FinanceBreadRepository
import com.example.data.repository.NotificationRepository
import com.example.notifications.NotificationPreferencesStore
import com.example.notifications.PortalNotificationEngine
import com.example.ui.components.FellowshipLogoImage
import com.example.ui.components.OfficialInstitutionalHeader
import com.example.ui.components.OwnerDatabaseCounts
import com.example.ui.screens.*
import com.example.ui.theme.HeritageGoldDark
import com.example.ui.theme.LightPrimaryGreen
import com.example.ui.theme.WkuAuditTheme
import com.example.ui.viewmodel.AuditPortalViewModel
import com.example.ui.viewmodel.ProfileGateState
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

private const val APPCHECK_DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"

private sealed interface FirebaseBootstrapState {
    data object Loading : FirebaseBootstrapState
    data object MissingConfig : FirebaseBootstrapState
    data class Ready(val auth: FirebaseAuth) : FirebaseBootstrapState
}

class MainActivity : ComponentActivity() {
    private val pendingNotificationRoute = mutableStateOf<String?>(null)

    private fun scheduleAppCheckConfiguration(sourceIntent: Intent?) {
        val hasHarnessDebugToken = BuildConfig.DEBUG &&
            !sourceIntent?.getStringExtra(APPCHECK_DEBUG_TOKEN_EXTRA).isNullOrEmpty()
        if (hasHarnessDebugToken) {
            // Harness-injected debug token must be persisted synchronously before provider factory init.
            runCatching { configureAppCheck(this, sourceIntent) }
        } else {
            val appCtx = applicationContext
            lifecycleScope.launch(Dispatchers.IO) {
                runCatching { configureAppCheck(appCtx, sourceIntent) }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            // Clear pre-API-31 splash layer-list background so DecorView renders a fast solid surface
            window.setBackgroundDrawableResource(R.color.launch_background)
        }
        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = androidx.activity.SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        scheduleAppCheckConfiguration(intent)
        pendingNotificationRoute.value = intent?.getStringExtra("open_route")

        // Pre-warm Firestore (with 100MB persistent SQLite cache) on IO thread after Frame 1 commits
        if (!FirestoreProvider.isWarmedUp()) {
            val appContext = applicationContext
            lifecycleScope.launch(Dispatchers.IO) {
                delay(1_200L)
                runCatching {
                    if (FirebaseApp.getApps(appContext).isNotEmpty()) {
                        FirestoreProvider.getInstance(appContext)
                        FirebaseBootstrapFlags.firestoreWarmedUp.set(true)
                    }
                }
            }
        }

        setContent {
            val context = LocalContext.current
            val themePrefs = remember(context) { ThemePreferences(context) }
            val darkTheme by themePrefs.darkModeFlow.collectAsStateWithLifecycle(initialValue = false)
            val scope = rememberCoroutineScope()
            val openRoute by pendingNotificationRoute

            WkuAuditTheme(darkTheme = darkTheme) {
                AppNavigation(
                    themePrefs = themePrefs,
                    darkTheme = darkTheme,
                    onToggleTheme = { scope.launch { themePrefs.setDarkMode(!darkTheme) } },
                    pendingRoute = openRoute,
                    onConsumePendingRoute = { pendingNotificationRoute.value = null }
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        NotificationPreferencesStore.setAppForeground(true)
    }

    override fun onStop() {
        super.onStop()
        NotificationPreferencesStore.setAppForeground(false)
    }

    override fun onResume() {
        super.onResume()
        val appCtx = applicationContext
        lifecycleScope.launch(Dispatchers.IO) {
            delay(500L)
            runCatching { com.example.utils.SpiritualTeachingNotifier.clearRecentSummaryBuffers(appCtx) }
            if (OfflineFormSyncManager.pendingCount.value > 0) {
                OfflineFormSyncManager.triggerAutoSync()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        scheduleAppCheckConfiguration(intent)
        intent.getStringExtra(PortalNotificationEngine.EXTRA_OPEN_ROUTE)?.let { route ->
            pendingNotificationRoute.value = route
        }
    }
}

private data class PortalDestination(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector
)

private val portalDestinations: List<PortalDestination> by lazy {
    listOf(
        PortalDestination("dashboard", R.string.nav_dashboard, Icons.Filled.Dashboard),
        PortalDestination("departments", R.string.nav_departments, Icons.Filled.AccountTree),
        PortalDestination("audit", R.string.nav_audit, Icons.AutoMirrored.Filled.FactCheck),
        PortalDestination("bread", R.string.nav_bread, Icons.Filled.BakeryDining),
        PortalDestination("team", R.string.nav_team, Icons.Filled.Groups),
        PortalDestination("admin", R.string.nav_admin, Icons.Filled.AdminPanelSettings),
        PortalDestination("profile", R.string.nav_profile, Icons.Filled.AccountCircle)
    )
}

/**
 * Root Auth-Gated Navigation:
 * - Resolves FirebaseAuth directly on Frame 1 when FirebaseApp is already initialized in onCreate()
 *   so there is zero intermediate splash delay before showing SignInScreen or the portal.
 */
@Composable
fun AppNavigation(
    themePrefs: ThemePreferences,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    pendingRoute: String? = null,
    onConsumePendingRoute: () -> Unit = {}
) {
    val context = LocalContext.current
    val initialState = remember(context) {
        val appContext = context.applicationContext
        if (FirebaseApp.getApps(appContext).isNotEmpty()) {
            runCatching { Firebase.auth }.getOrNull()?.let { auth ->
                FirebaseBootstrapFlags.authWarmedUp.set(true)
                FirebaseBootstrapState.Ready(auth)
            } ?: FirebaseBootstrapState.Loading
        } else {
            FirebaseBootstrapState.Loading
        }
    }
    val bootstrapState by produceState<FirebaseBootstrapState>(initialValue = initialState, context) {
        if (value is FirebaseBootstrapState.Ready) return@produceState
        value = withContext(Dispatchers.IO) {
            val appContext = context.applicationContext
            val auth = runCatching {
                if (FirebaseApp.getApps(appContext).isEmpty()) {
                    FirebaseApp.initializeApp(appContext)
                }
                if (FirebaseApp.getApps(appContext).isNotEmpty()) {
                    Firebase.auth
                } else {
                    null
                }
            }.getOrNull()
            if (auth != null) {
                FirebaseBootstrapFlags.authWarmedUp.set(true)
                FirebaseBootstrapState.Ready(auth)
            } else {
                FirebaseBootstrapState.MissingConfig
            }
        }
    }

    when (val state = bootstrapState) {
        FirebaseBootstrapState.Loading -> {
            StartupLogoPlaceholder()
        }
        FirebaseBootstrapState.MissingConfig -> {
            FirebaseSetupRequiredScreen(
                darkTheme = darkTheme,
                onToggleTheme = onToggleTheme
            )
        }
        is FirebaseBootstrapState.Ready -> {
            AuthGatedContent(
                auth = state.auth,
                themePrefs = themePrefs,
                darkTheme = darkTheme,
                onToggleTheme = onToggleTheme,
                pendingRoute = pendingRoute,
                onConsumePendingRoute = onConsumePendingRoute
            )
        }
    }
}

@Composable
private fun StartupLogoPlaceholder() {
    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp)
        ) {
            FellowshipLogoImage(customLogoBase64 = "", size = 96.dp)
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun AuthGatedContent(
    auth: FirebaseAuth,
    themePrefs: ThemePreferences,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    pendingRoute: String? = null,
    onConsumePendingRoute: () -> Unit = {}
) {
    val authFlow = remember(auth) { auth.authStateFlow() }
    val currentUser by authFlow.collectAsStateWithLifecycle(initialValue = auth.currentUser)
    var authRefreshTick by remember { mutableIntStateOf(0) }

    val user = remember(currentUser, authRefreshTick) { auth.currentUser }

    if (user == null) {
        SignInScreen(
            onAuthCompleted = { authRefreshTick += 1 }
        )
        com.example.ui.components.AutoAppUpdatePromptHost()
    } else {
        key(user.uid) {
            AuthenticatedPortalShell(
                currentUserId = user.uid,
                userDefaultName = user.displayName ?: "",
                userEmail = user.email ?: "",
                themePrefs = themePrefs,
                darkTheme = darkTheme,
                onToggleTheme = onToggleTheme,
                pendingRoute = pendingRoute,
                onConsumePendingRoute = onConsumePendingRoute,
                onSignedOut = { authRefreshTick += 1 }
            )
        }
    }
}

@Composable
private fun FirebaseSetupRequiredScreen(
    darkTheme: Boolean,
    onToggleTheme: () -> Unit
) {
    Scaffold { innerPadding ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp)
        ) {
            FellowshipLogoImage(customLogoBase64 = "", size = 84.dp)
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(16.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(20.dp)
                ) {
                    Text(
                        text = "የFirebase ማዋቀሪያ ፋይል አልተካተተም",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = "ይህ APK ያለ google-services.json ስለተገነባ ከዳታቤዝ ጋር መገናኘት አልቻለም። ለማስተካከል፡",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "1. በGitHub ሪፖዚቶሪዎ Settings → Secrets and variables → Actions ይክፈቱ።\n" +
                            "2. GOOGLE_SERVICES_JSON የተባለ አዲስ Secret ይፍጠሩና ከAI Studio የapp/google-services.json ሙሉ ይዘት ያስገቡ።\n" +
                            "3. Actions → Build Android APK ውስጥ Re-run all jobs በመጫን አዲሱን APK ያውርዱ።",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedButton(
                onClick = onToggleTheme,
                modifier = Modifier.testTag("firebase_setup_toggle_theme")
            ) {
                Icon(
                    imageVector = if (darkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                    contentDescription = stringResource(R.string.cd_toggle_theme)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (darkTheme) "ብርሃን ገጽታ" else "ጨለማ ገጽታ")
            }
        }
    }
}

@Composable
private fun AuthenticatedPortalShell(
    currentUserId: String,
    userDefaultName: String,
    userEmail: String,
    themePrefs: ThemePreferences,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    pendingRoute: String? = null,
    onConsumePendingRoute: () -> Unit = {},
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var firestoreError by remember { mutableStateOf<String?>(null) }
    var firestoreRetryTick by remember { mutableIntStateOf(0) }
    val dbAndCachedProfile by produceState<Pair<FirebaseFirestore, UserProfile?>?>(
        initialValue = null,
        context,
        currentUserId,
        firestoreRetryTick
    ) {
        if (value != null) return@produceState
        firestoreError = null
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val db = FirestoreProvider.getInstance(context).also {
                    FirebaseBootstrapFlags.firestoreWarmedUp.set(true)
                }
                val profile = themePrefs.getCachedUserProfile(currentUserId)
                db to profile
            }
        }
        loaded.fold(
            onSuccess = { value = it },
            onFailure = { err ->
                firestoreError = err.localizedMessage ?: "ዳታቤዝን መክፈት አልተቻለም።"
            }
        )
    }

    val loadedPair = dbAndCachedProfile
    if (loadedPair == null) {
        var showDelayedSpinner by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            delay(650L)
            showDelayedSpinner = true
        }
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp)
            ) {
                FellowshipLogoImage(customLogoBase64 = "", size = 96.dp)
                Spacer(modifier = Modifier.height(16.dp))
                val errMsg = firestoreError
                if (errMsg == null) {
                    if (showDelayedSpinner) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    } else {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                } else {
                    Text(
                        text = errMsg,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { firestoreRetryTick += 1 }) {
                            Text("እንደገና ሞክር")
                        }
                        OutlinedButton(
                            onClick = {
                                val appCtx = context.applicationContext
                                scope.launch(Dispatchers.IO) {
                                    themePrefs.clearCachedUserProfile()
                                    com.example.utils.SpiritualTeachingNotifier.clearUserContext(appCtx)
                                }
                                AuthManager.signOut(
                                    credentialManager = AuthManager.getCredentialManagerOrNull(context),
                                    scope = scope
                                ) {
                                    onSignedOut()
                                }
                            }
                        ) {
                            Text("ውጣ")
                        }
                    }
                }
            }
        }
        return
    }

    val (db, cachedProfile) = loadedPair

    val viewModel: AuditPortalViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                AuditPortalViewModel(
                    auditRepo = AuditRepository(db),
                    financeBreadRepo = FinanceBreadRepository(db),
                    currentUserId = currentUserId,
                    initialCachedProfile = cachedProfile,
                    notificationRepo = NotificationRepository(context.applicationContext)
                )
            }
        }
    )

    val profileGate by viewModel.profileGate.collectAsStateWithLifecycle()
    val unlockedPasswordHash by viewModel.unlockedPasswordHash.collectAsStateWithLifecycle()
    val shellSettings by viewModel.settings.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    var backgroundedAtMs by remember(currentUserId) { mutableLongStateOf(0L) }
    DisposableEffect(lifecycleOwner, currentUserId, context) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    val isChangingConfig = (context as? android.app.Activity)?.isChangingConfigurations == true
                    if (!isChangingConfig) {
                        backgroundedAtMs = android.os.SystemClock.elapsedRealtime()
                    }
                }
                Lifecycle.Event.ON_START -> {
                    if (backgroundedAtMs > 0L) {
                        val elapsed = android.os.SystemClock.elapsedRealtime() - backgroundedAtMs
                        if (elapsed > 60_000L) {
                            viewModel.lockPortalSession()
                        }
                        backgroundedAtMs = 0L
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(profileGate) {
        val gate = profileGate
        val appCtx = context.applicationContext
        withContext(Dispatchers.IO) {
            when (gate) {
                is ProfileGateState.Approved -> {
                    themePrefs.saveCachedUserProfile(gate.profile)
                    com.example.utils.SpiritualTeachingNotifier.saveUserContext(
                        context = appCtx,
                        uid = gate.profile.uid,
                        role = gate.profile.role,
                        canAccessExecChat = UserRoles.canAccessExecutiveChat(gate.profile),
                        serviceDepartment = gate.profile.serviceDepartment,
                        department = gate.profile.department
                    )
                }
                is ProfileGateState.Visitor -> {
                    themePrefs.saveCachedUserProfile(gate.profile)
                    com.example.utils.SpiritualTeachingNotifier.saveUserContext(
                        context = appCtx,
                        uid = gate.profile.uid,
                        role = gate.profile.role,
                        canAccessExecChat = false,
                        serviceDepartment = gate.profile.serviceDepartment,
                        department = gate.profile.department
                    )
                }
                is ProfileGateState.PendingApproval -> themePrefs.saveCachedUserProfile(gate.profile)
                is ProfileGateState.Rejected -> themePrefs.saveCachedUserProfile(gate.profile)
                ProfileGateState.NeedsRegistration -> {
                    themePrefs.clearCachedUserProfile()
                    com.example.utils.SpiritualTeachingNotifier.clearUserContext(appCtx)
                }
                else -> Unit
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.snackbarMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val performSignOut: () -> Unit = {
        val appCtx = context.applicationContext
        scope.launch(Dispatchers.IO) {
            runCatching { viewModel.unregisterFcmTokenBeforeSignOut() }
            themePrefs.clearCachedUserProfile()
            com.example.utils.SpiritualTeachingNotifier.clearUserContext(appCtx)
            PortalNotificationEngine.clearAllTrayNotifications(appCtx)
        }
        AuthManager.signOut(
            credentialManager = AuthManager.getCredentialManagerOrNull(context),
            scope = scope
        ) {
            onSignedOut()
        }
    }

    when (val gate = profileGate) {
        ProfileGateState.Loading -> {
            var showDelayedSpinner by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                delay(650L)
                showDelayedSpinner = true
            }
            Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.fillMaxSize()
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    FellowshipLogoImage(customLogoBase64 = "", size = 96.dp)
                    Spacer(modifier = Modifier.height(16.dp))
                    if (showDelayedSpinner) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    } else {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
        ProfileGateState.NeedsRegistration -> {
            val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
            CompleteProfileScreen(
                defaultName = userDefaultName,
                email = userEmail,
                isBusy = isBusy,
                snackbarHostState = snackbarHostState,
                onSubmitProfile = { fullName, phone, idNumber, department, batch, yenesehaAbat, serviceDepartment, responsibility, sex ->
                    viewModel.registerProfile(
                        displayName = fullName,
                        phone = phone,
                        idNumber = idNumber,
                        department = department,
                        batch = batch,
                        yenesehaAbat = yenesehaAbat,
                        serviceDepartment = serviceDepartment,
                        responsibility = responsibility,
                        sex = sex
                    )
                },
                onSignOut = performSignOut
            )
        }
        is ProfileGateState.Visitor -> {
            val requiresPasswordUnlock = gate.profile.portalPasswordHash.isNotBlank() &&
                unlockedPasswordHash != gate.profile.portalPasswordHash
            if (requiresPasswordUnlock) {
                PortalPasswordLockScreen(
                    profile = gate.profile,
                    customLogoBase64 = shellSettings.customLogoBase64,
                    snackbarHostState = snackbarHostState,
                    onVerifyPassword = { entered, onResult ->
                        viewModel.verifyAndUnlockPortalPassword(
                            entered,
                            gate.profile.portalPasswordHash,
                            onResult
                        )
                    },
                    onSubmitForgotPasswordRequest = { details ->
                        viewModel.submitAccessInquiry(gate.profile.displayName, "password_reset", details)
                    },
                    onSignOut = performSignOut
                )
            } else {
                val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
                val accessRequests by viewModel.accessRequests.collectAsStateWithLifecycle()
                com.example.ui.components.AutoAppUpdatePromptHost(settings = shellSettings)
                VisitorPortalScreen(
                    profile = gate.profile,
                    fiscalYear = shellSettings.fiscalYear,
                    customLogoBase64 = shellSettings.customLogoBase64,
                    isBusy = isBusy,
                    myRequests = accessRequests,
                    snackbarHostState = snackbarHostState,
                    darkTheme = darkTheme,
                    onToggleTheme = onToggleTheme,
                    onUpdateProfile = { fullName, phone, sex, idNumber, yenesehaAbat ->
                        viewModel.updateMyPersonalProfile(fullName, phone, sex, idNumber, yenesehaAbat)
                    },
                    onSubmitInquiry = { type, details ->
                        viewModel.submitAccessInquiry(gate.profile.displayName, type, details)
                    },
                    onSignOut = performSignOut
                )
            }
        }
        is ProfileGateState.PendingApproval -> {
            val accessRequests by viewModel.accessRequests.collectAsStateWithLifecycle()
            ApprovalWaitingScreen(
                profile = gate.profile,
                rejected = false,
                myRequests = accessRequests,
                snackbarHostState = snackbarHostState,
                onSubmitInquiry = { type, details ->
                    viewModel.submitAccessInquiry(gate.profile.displayName, type, details)
                },
                onSignOut = performSignOut
            )
        }
        is ProfileGateState.Rejected -> {
            val accessRequests by viewModel.accessRequests.collectAsStateWithLifecycle()
            ApprovalWaitingScreen(
                profile = gate.profile,
                rejected = true,
                myRequests = accessRequests,
                snackbarHostState = snackbarHostState,
                onSubmitInquiry = { type, details ->
                    viewModel.submitAccessInquiry(gate.profile.displayName, type, details)
                },
                onSignOut = performSignOut
            )
        }
        is ProfileGateState.Error -> {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(gate.message, color = MaterialTheme.colorScheme.error)
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(onClick = performSignOut) { Text("ውጣ") }
                }
            }
        }
        is ProfileGateState.Approved -> {
            val requiresPasswordUnlock = gate.profile.portalPasswordHash.isNotBlank() &&
                unlockedPasswordHash != gate.profile.portalPasswordHash
            if (requiresPasswordUnlock) {
                PortalPasswordLockScreen(
                    profile = gate.profile,
                    customLogoBase64 = shellSettings.customLogoBase64,
                    snackbarHostState = snackbarHostState,
                    onVerifyPassword = { entered, onResult ->
                        viewModel.verifyAndUnlockPortalPassword(
                            entered,
                            gate.profile.portalPasswordHash,
                            onResult
                        )
                    },
                    onSubmitForgotPasswordRequest = { details ->
                        viewModel.submitAccessInquiry(gate.profile.displayName, "password_reset", details)
                    },
                    onSignOut = performSignOut
                )
            } else {
                ApprovedPortalWorkspace(
                    profile = gate.profile,
                    viewModel = viewModel,
                    snackbarHostState = snackbarHostState,
                    darkTheme = darkTheme,
                    onToggleTheme = onToggleTheme,
                    pendingRoute = pendingRoute,
                    onConsumePendingRoute = onConsumePendingRoute,
                    onSignOut = performSignOut
                )
            }
        }
    }
}

@Composable
private fun ApprovedPortalWorkspace(
    profile: UserProfile,
    viewModel: AuditPortalViewModel,
    snackbarHostState: SnackbarHostState,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    pendingRoute: String? = null,
    onConsumePendingRoute: () -> Unit = {},
    onSignOut: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: "dashboard"
    var selectedAuditTab by remember { mutableIntStateOf(0) }
    var financeBudgetOpenTrigger by remember { mutableIntStateOf(0) }
    var teamAiChatOpenTrigger by remember { mutableIntStateOf(0) }
    val isOwner = profile.role == UserRoles.OWNER
    val isOwnerOrAdmin = isOwner || profile.role == UserRoles.ADMIN

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val pendingOfflineWrites by viewModel.pendingOfflineWrites.collectAsStateWithLifecycle()
    val pendingOfflineCount by viewModel.pendingOfflineCount.collectAsStateWithLifecycle()
    val isSyncingOfflineQueue by viewModel.isSyncingOfflineQueue.collectAsStateWithLifecycle()
    var showOfflineQueueDialog by remember { mutableStateOf(false) }
    val workspaceContext = LocalContext.current

    var notifPermissionGranted by remember(workspaceContext) {
        mutableStateOf(com.example.utils.SpiritualTeachingNotifier.hasNotificationPermission(workspaceContext))
    }
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifPermissionGranted = granted
    }
    var backgroundMonitorsReady by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        // Let the first rendered frame complete its SurfaceSyncGroup transaction cleanly before
        // initializing WorkManager SQLite, requesting runtime notification permission, or starting
        // secondary background monitors.
        delay(1_200L)
        val appCtx = workspaceContext.applicationContext
        withContext(Dispatchers.IO) {
            NotificationPreferencesStore.init(appCtx)
            PortalNotificationEngine.ensureChannels(appCtx)
            com.example.utils.SpiritualTeachingNotifier.ensureChannel(appCtx)
            com.example.utils.DeadlineReminderManager.ensureChannel(appCtx)
            if (isOwnerOrAdmin || profile.role == UserRoles.MAEKEL || profile.role == UserRoles.SIRA_ASFETSAMI) {
                com.example.utils.DeadlineReminderWorker.schedulePeriodic(appCtx)
                com.example.utils.DeadlineReminderWorker.enqueueImmediateCheck(appCtx)
            }
        }
        viewModel.registerFcmTokenAndSyncQueue()
        backgroundMonitorsReady = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notifPermissionGranted) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(currentRoute) {
        NotificationPreferencesStore.setActiveScreen(currentRoute)
    }

    LaunchedEffect(
        profile.role,
        profile.displayName,
        settings.leaderNamePlaceholder,
        settings.githubUpdateRepo,
        settings.latestApkDownloadUrl,
        settings.latestAppVersionCode
    ) {
        val defaultRepo = com.example.utils.AppUpdateManager.normalizeGitHubRepo(BuildConfig.DEFAULT_UPDATE_REPO)
        val needsRepoDefault = profile.role == UserRoles.OWNER && defaultRepo.isNotBlank() && settings.githubUpdateRepo.isBlank()
        val ownerName = profile.displayName.trim()
        val needsOwnerLeaderSync = profile.role == UserRoles.OWNER &&
            ownerName.isNotBlank() &&
            settings.leaderNamePlaceholder.trim() != ownerName
        if (needsRepoDefault || needsOwnerLeaderSync) {
            viewModel.saveGlobalSettings(
                settings.copy(
                    githubUpdateRepo = if (needsRepoDefault) defaultRepo else settings.githubUpdateRepo,
                    leaderNamePlaceholder = if (needsOwnerLeaderSync) ownerName else settings.leaderNamePlaceholder
                )
            )
        }
    }

    com.example.ui.components.AutoAppUpdatePromptHost(settings = settings)

    if (backgroundMonitorsReady) {
        WorkspaceBackgroundMonitors(
            profile = profile,
            settings = settings,
            viewModel = viewModel,
            notifPermissionGranted = notifPermissionGranted
        )
    }

    val unreadNotifCount by viewModel.unreadNotificationCount.collectAsStateWithLifecycle()
    val allowedRoutes = remember(profile.role, isOwner) {
        val base = when (profile.role) {
            UserRoles.OWNER, UserRoles.ADMIN -> portalDestinations.map { it.route }.toSet()
            UserRoles.AUDITOR -> setOf("dashboard", "departments", "audit", "team", "profile")
            else -> setOf("dashboard", "departments", "audit", "bread", "team", "profile")
        }
        if (isOwner) base + setOf("notifications", "notification_settings")
        else base + setOf("notifications")
    }

    val navigateToDirect: (String) -> Unit = { route ->
        if (route in allowedRoutes) {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    val navigateTo: (String) -> Unit = { route ->
        when (route) {
            "budget" -> {
                if (profile.role != UserRoles.AUDITOR && profile.role != UserRoles.VISITOR) {
                    selectedAuditTab = 1
                    financeBudgetOpenTrigger += 1
                    navigateToDirect("audit")
                }
            }
            "ai_chat" -> {
                teamAiChatOpenTrigger += 1
                navigateToDirect("team")
            }
            else -> navigateToDirect(route)
        }
    }

    LaunchedEffect(pendingRoute, allowedRoutes) {
        val target = pendingRoute
        if (!target.isNullOrBlank()) {
            navigateTo(target)
            onConsumePendingRoute()
        }
    }

    val destByRoute = remember { portalDestinations.associateBy { it.route } }

    // Single-row tabbed bottom navigation for the remaining 5 primary sections
    // (Budget is inside Audit -> Finance; AI Chat is inside Team; Admin Panel is in Top Header for Owner/Admin)
    val bottomTabItems = remember(profile.role) {
        val routes = when (profile.role) {
            UserRoles.AUDITOR -> listOf("dashboard", "departments", "audit", "team")
            else -> listOf("dashboard", "departments", "audit", "bread", "team")
        }
        routes.mapNotNull { destByRoute[it] }
    }

    // Role-scoped NavigationRail items on medium/expanded screens
    val railNavItems = remember(profile.role) {
        portalDestinations.filter { it.route in allowedRoutes }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 700.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    OfficialInstitutionalHeader(
                        fiscalYear = settings.fiscalYear,
                        customLogoBase64 = settings.customLogoBase64,
                        profile = profile,
                        darkTheme = darkTheme,
                        onToggleTheme = onToggleTheme,
                        onOpenProfile = { navigateTo("profile") },
                        onOpenAdmin = if (isOwnerOrAdmin) { { navigateTo("admin") } } else null,
                        isAdminSelected = currentRoute == "admin",
                        unreadNotificationCount = unreadNotifCount,
                        onOpenNotifications = { navigateTo("notifications") },
                        isNotificationsSelected = currentRoute == "notifications" || currentRoute == "notification_settings"
                    )
                    if (!isOnline || pendingOfflineCount > 0) {
                        OfflineCacheStatusBar(
                            isOnline = isOnline,
                            pendingCount = pendingOfflineCount,
                            isSyncing = isSyncingOfflineQueue,
                            onSyncNow = viewModel::triggerOfflineSyncNow,
                            onClickInspect = { showOfflineQueueDialog = true }
                        )
                    }
                    com.example.ui.components.AppUpdateStatusBanner(settings = settings)
                }
            },
            bottomBar = {
                if (!useNavRail) {
                    PortalBottomTabBar(
                        items = bottomTabItems,
                        currentRoute = currentRoute,
                        onSelectRoute = navigateTo
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        railNavItems.forEach { dest ->
                            NavigationRailItem(
                                selected = currentRoute == dest.route,
                                onClick = { navigateTo(dest.route) },
                                icon = { Icon(dest.icon, contentDescription = stringResource(dest.labelRes)) },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag("rail_${dest.route}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    NavHost(
                        navController = navController,
                        startDestination = "dashboard",
                        enterTransition = { fadeIn(animationSpec = tween(140)) },
                        exitTransition = { fadeOut(animationSpec = tween(140)) },
                        popEnterTransition = { fadeIn(animationSpec = tween(140)) },
                        popExitTransition = { fadeOut(animationSpec = tween(140)) }
                    ) {
                        composable("dashboard") {
                            val isInitialSyncing by viewModel.isInitialSyncing.collectAsStateWithLifecycle()
                            val metrics by viewModel.metrics.collectAsStateWithLifecycle()
                            val departments by viewModel.departments.collectAsStateWithLifecycle()
                            val monthlyPlans by viewModel.monthlyPlans.collectAsStateWithLifecycle()
                            val inspectionReports by viewModel.inspectionReports.collectAsStateWithLifecycle()
                            val financeLedger by viewModel.financeLedger.collectAsStateWithLifecycle()
                            val fixedAssets by viewModel.fixedAssets.collectAsStateWithLifecycle()
                            val broadcasts by viewModel.broadcasts.collectAsStateWithLifecycle()
                            val spiritualTeachings by viewModel.spiritualTeachings.collectAsStateWithLifecycle()
                            val annualDocuments by viewModel.departmentAnnualDocuments.collectAsStateWithLifecycle()
                            DashboardScreen(
                                profile = profile,
                                settings = settings,
                                metrics = metrics,
                                departments = departments,
                                monthlyPlans = monthlyPlans,
                                inspectionReports = inspectionReports,
                                financeLedger = financeLedger,
                                fixedAssets = fixedAssets,
                                broadcasts = broadcasts,
                                spiritualTeachings = spiritualTeachings,
                                annualDocuments = annualDocuments,
                                isInitialSyncing = isInitialSyncing,
                                onPostSpiritualTeaching = viewModel::postSpiritualTeaching,
                                onUpdateSpiritualTeaching = viewModel::updateSpiritualTeaching,
                                onDeleteSpiritualTeaching = viewModel::deleteSpiritualTeaching,
                                onNavigateToRoute = navigateTo,
                                onOpenAuditTab = { tabIndex ->
                                    selectedAuditTab = tabIndex
                                    navigateTo("audit")
                                },
                                onAddMonthlyAllocation = viewModel::addMonthlyActionPlan,
                                onAddMonthlyExpense = viewModel::addFinanceLedgerEntry,
                                onSeedOfficialTemplates = {
                                    viewModel.seedWorkspaceNow(profile.role == UserRoles.OWNER)
                                },
                                onSaveMissionVisionPlan = viewModel::updateMissionVisionPlan,
                                onUpdateScheduledPlanTasks = viewModel::updateScheduledPlanTasks
                            )
                        }
                        composable("departments") {
                            val departments by viewModel.departments.collectAsStateWithLifecycle()
                            val strategicTasks by viewModel.strategicTasks.collectAsStateWithLifecycle()
                            val monthlyPlans by viewModel.monthlyPlans.collectAsStateWithLifecycle()
                            val financeLedger by viewModel.financeLedger.collectAsStateWithLifecycle()
                            val annualDocuments by viewModel.departmentAnnualDocuments.collectAsStateWithLifecycle()
                            DepartmentsScreen(
                                profile = profile,
                                settings = settings,
                                fiscalYear = settings.fiscalYear,
                                departments = departments,
                                strategicTasks = strategicTasks,
                                monthlyPlans = monthlyPlans,
                                financeLedger = financeLedger,
                                annualDocuments = annualDocuments,
                                onUpdateDepartment = viewModel::updateDepartment,
                                onUpdateDepartmentBudgetFromFile = viewModel::updateDepartmentBudgetFromFile,
                                onAddAnnualDocument = viewModel::addDepartmentAnnualDocument,
                                onDeleteAnnualDocument = viewModel::deleteDepartmentAnnualDocument,
                                onCreateDeptGoal = viewModel::createPlanTask,
                                onCreateMonthlyPlan = viewModel::addMonthlyActionPlan,
                                onEditMonthlyPlan = viewModel::editMonthlyActionPlan,
                                onDeleteMonthlyPlan = viewModel::deleteMonthlyActionPlan,
                                onSaveGlobalSettings = viewModel::saveGlobalSettings,
                                onSeedOfficialTemplates = {
                                    viewModel.seedWorkspaceNow(profile.role == UserRoles.OWNER)
                                }
                            )
                        }
                        composable("audit") {
                            val isInspectionTab = selectedAuditTab == 0
                            val isFinanceTab = selectedAuditTab == 1
                            val isReportTab = selectedAuditTab == 2 || selectedAuditTab == 3
                            val isPlanTab = selectedAuditTab == 4

                            val metrics by viewModel.metrics.collectAsStateWithLifecycle()
                            val departments by viewModel.departments.collectAsStateWithLifecycle()
                            val strategicTasks by if (isInspectionTab || isReportTab || isPlanTab) {
                                viewModel.strategicTasks.collectAsStateWithLifecycle()
                            } else {
                                remember { mutableStateOf(emptyList()) }
                            }
                            val monthlyPlans by if (isInspectionTab || isReportTab) {
                                viewModel.monthlyPlans.collectAsStateWithLifecycle()
                            } else {
                                remember { mutableStateOf(emptyList()) }
                            }
                            val annualDocuments by if (isReportTab) {
                                viewModel.departmentAnnualDocuments.collectAsStateWithLifecycle()
                            } else {
                                remember { mutableStateOf(emptyList()) }
                            }
                            val budgetRequests by if (isFinanceTab || isReportTab) {
                                viewModel.budgetRequests.collectAsStateWithLifecycle()
                            } else {
                                remember { mutableStateOf(emptyList()) }
                            }
                            val inspectionReports by if (isInspectionTab || isReportTab) {
                                viewModel.inspectionReports.collectAsStateWithLifecycle()
                            } else {
                                remember { mutableStateOf(emptyList()) }
                            }
                            val monthlyAuditSummaries by if (isInspectionTab || isReportTab) {
                                viewModel.monthlyAuditSummaries.collectAsStateWithLifecycle()
                            } else {
                                remember { mutableStateOf(emptyList()) }
                            }
                            val courseInspectionReports by if (isInspectionTab || isReportTab) {
                                viewModel.courseInspectionReports.collectAsStateWithLifecycle()
                            } else {
                                remember { mutableStateOf(emptyList()) }
                            }
                            val trainingReports by if (isInspectionTab || isReportTab) {
                                viewModel.trainingReports.collectAsStateWithLifecycle()
                            } else {
                                remember { mutableStateOf(emptyList()) }
                            }
                            val bylawArticles by if (isInspectionTab) {
                                viewModel.bylawArticles.collectAsStateWithLifecycle()
                            } else {
                                remember { mutableStateOf(emptyList()) }
                            }
                            val financeLedger by if (isFinanceTab || isReportTab) {
                                viewModel.financeLedger.collectAsStateWithLifecycle()
                            } else {
                                remember { mutableStateOf(emptyList()) }
                            }
                            val fixedAssets by if (isFinanceTab || isReportTab) {
                                viewModel.fixedAssets.collectAsStateWithLifecycle()
                            } else {
                                remember { mutableStateOf(emptyList()) }
                            }
                            val developmentAssets by if (isFinanceTab || isReportTab) {
                                viewModel.developmentAssets.collectAsStateWithLifecycle()
                            } else {
                                remember { mutableStateOf(emptyList()) }
                            }
                            val breadDaily by if (isReportTab) {
                                viewModel.breadDailyReports.collectAsStateWithLifecycle()
                            } else {
                                remember { mutableStateOf(emptyList()) }
                            }
                            val breadMerchants by if (isReportTab) {
                                viewModel.breadMerchantLogs.collectAsStateWithLifecycle()
                            } else {
                                remember { mutableStateOf(emptyList()) }
                            }
                            val teamRosters by if (selectedAuditTab == 3) {
                                viewModel.teamRosters.collectAsStateWithLifecycle()
                            } else {
                                remember { mutableStateOf(emptyList()) }
                            }
                            val broadcasts by if (selectedAuditTab == 3) {
                                viewModel.broadcasts.collectAsStateWithLifecycle()
                            } else {
                                remember { mutableStateOf(emptyList()) }
                            }
                            val spiritualTeachings by if (selectedAuditTab == 3) {
                                viewModel.spiritualTeachings.collectAsStateWithLifecycle()
                            } else {
                                remember { mutableStateOf(emptyList()) }
                            }
                            AuditSubdivisionScreen(
                                selectedTab = selectedAuditTab,
                                onSelectTab = { selectedAuditTab = it },
                                profile = profile,
                                settings = settings,
                                metrics = metrics,
                                departments = departments,
                                strategicTasks = strategicTasks,
                                monthlyPlans = monthlyPlans,
                                annualDocuments = annualDocuments,
                                budgetRequests = budgetRequests,
                                inspectionReports = inspectionReports,
                                monthlyAuditSummaries = monthlyAuditSummaries,
                                courseInspectionReports = courseInspectionReports,
                                trainingReports = trainingReports,
                                bylawArticles = bylawArticles,
                                financeLedger = financeLedger,
                                fixedAssets = fixedAssets,
                                developmentAssets = developmentAssets,
                                breadDailyReports = breadDaily,
                                breadMerchantLogs = breadMerchants,
                                teamRosters = teamRosters,
                                broadcasts = broadcasts,
                                spiritualTeachings = spiritualTeachings,
                                onUpdateTaskProgress = { id, q1, q2, q3, q4, st, notes, wt ->
                                    viewModel.updatePlanTaskProgress(id, q1, q2, q3, q4, st, notes, wt, null)
                                },
                                onCreateInspectionReport = viewModel::addInspectionReport,
                                onEditInspectionReport = viewModel::editInspectionReport,
                                onDeleteInspectionReport = viewModel::deleteInspectionReport,
                                onUpdateInspectionStatus = viewModel::updateOrOverrideInspection,
                                onCreateMonthlyAuditSummary = viewModel::addMonthlyAuditSummary,
                                onEditMonthlyAuditSummary = viewModel::editMonthlyAuditSummary,
                                onDeleteMonthlyAuditSummary = viewModel::deleteMonthlyAuditSummary,
                                onCreateCourseInspectionReport = viewModel::addCourseInspectionReport,
                                onEditCourseInspectionReport = viewModel::editCourseInspectionReport,
                                onDeleteCourseInspectionReport = viewModel::deleteCourseInspectionReport,
                                onCreateTrainingReport = viewModel::addTrainingReport,
                                onEditTrainingReport = viewModel::editTrainingReport,
                                onDeleteTrainingReport = viewModel::deleteTrainingReport,
                                onCreateMonthlyPlan = viewModel::addMonthlyActionPlan,
                                onEditMonthlyPlan = viewModel::editMonthlyActionPlan,
                                onDeleteMonthlyPlan = viewModel::deleteMonthlyActionPlan,
                                onAddLedgerEntry = viewModel::addFinanceLedgerEntry,
                                onAttachLedgerPhoto = viewModel::updateFinanceLedgerReceiptPhoto,
                                onDeleteLedgerEntry = viewModel::deleteFinanceLedgerEntry,
                                onToggleSettled = viewModel::toggleFinanceSettled,
                                onAddFixedAsset = viewModel::addFixedAsset,
                                onUpdateAsset = viewModel::updateFixedAsset,
                                onUpdateFixedAssetFull = viewModel::updateFixedAssetFull,
                                onDeleteFixedAsset = viewModel::deleteFixedAsset,
                                onAddDevelopmentAsset = viewModel::addDevelopmentAsset,
                                onUpdateDevelopmentAsset = viewModel::updateDevelopmentAsset,
                                onDeleteDevelopmentAsset = viewModel::deleteDevelopmentAsset,
                                openFinanceBudgetTrigger = financeBudgetOpenTrigger,
                                onUpdateGaBudget = { amount, ref ->
                                    viewModel.saveGlobalSettings(
                                        settings.copy(gaApprovedBudget = amount, gaMinutesRef = ref)
                                    )
                                },
                                onUpdateDepartmentBudgetFromFile = viewModel::updateDepartmentBudgetFromFile,
                                onCreateBudgetRequest = viewModel::addBudgetRequest,
                                onReviewBudgetRequest = viewModel::reviewBudgetRequest,
                                onAttachBudgetRequestPhoto = viewModel::attachBudgetRequestPhoto,
                                onSaveGlobalSettings = viewModel::saveGlobalSettings
                            )
                        }
                        composable("bread") {
                            val breadDaily by viewModel.breadDailyReports.collectAsStateWithLifecycle()
                            val breadMerchants by viewModel.breadMerchantLogs.collectAsStateWithLifecycle()
                            val breadMerchantSheets by viewModel.breadMerchantSheets.collectAsStateWithLifecycle()
                            FastingBreadScreen(
                                settings = settings,
                                userRole = profile.role,
                                currentUserName = profile.displayName.ifBlank { profile.email },
                                canFillAndEdit = isOwnerOrAdmin,
                                canConfirmHandover = isOwnerOrAdmin,
                                isOwner = profile.role == UserRoles.OWNER,
                                dailyReports = breadDaily,
                                merchantLogs = breadMerchants,
                                merchantSheets = breadMerchantSheets,
                                onAddDailyReport = viewModel::addBreadDailyReport,
                                onUpdateDailyReport = viewModel::updateBreadDailyReport,
                                onDeleteDailyReport = viewModel::deleteBreadDailyReport,
                                onConfirmHandover = viewModel::confirmBreadHandover,
                                onAddMerchantLog = viewModel::addMerchantLog,
                                onUpdateMerchantLog = viewModel::updateMerchantLog,
                                onDeleteMerchantLog = viewModel::deleteMerchantLog,
                                onSettleMerchantDube = viewModel::settleMerchantDube,
                                onSaveMerchantSheet = viewModel::saveBreadMerchantSheet,
                                onDeleteMerchantSheet = viewModel::deleteBreadMerchantSheet,
                                onUpdateBreadPurposePhoto = viewModel::updateBreadPurposePhoto
                            )
                        }
                        composable("team") {
                            val coroutineScope = rememberCoroutineScope()
                            val teamRosters by viewModel.teamRosters.collectAsStateWithLifecycle()
                            val allUsers by viewModel.allUsers.collectAsStateWithLifecycle()
                            val metrics by viewModel.metrics.collectAsStateWithLifecycle()
                            val departments by viewModel.departments.collectAsStateWithLifecycle()
                            val inspectionReports by viewModel.inspectionReports.collectAsStateWithLifecycle()
                            val breadDaily by viewModel.breadDailyReports.collectAsStateWithLifecycle()
                            val broadcasts by viewModel.broadcasts.collectAsStateWithLifecycle()
                            val groupChatMessages by viewModel.groupChatMessages.collectAsStateWithLifecycle()
                            val portalSummary = remember(
                                settings.fiscalYear,
                                settings.gaApprovedBudget,
                                metrics,
                                departments.size,
                                inspectionReports.size,
                                breadDaily.size
                            ) {
                                buildString {
                                    append("Fiscal Year: ${settings.fiscalYear}. ")
                                    append("Departments tracked: ${departments.size}. ")
                                    append("GA Approved Budget: ${String.format(Locale.US, "%.2f", settings.gaApprovedBudget)} ETB; ")
                                    append("Total Income: ${String.format(Locale.US, "%.2f", metrics.totalIncome)} ETB; ")
                                    append("Total Expense: ${String.format(Locale.US, "%.2f", metrics.totalExpense)} ETB. ")
                                    append("Inspection Reports: ${inspectionReports.size}; ")
                                    append("Fasting Bread Daily Logs: ${breadDaily.size}.")
                                }
                            }
                            TeamBroadcastScreen(
                                fiscalYear = settings.fiscalYear,
                                profile = profile,
                                teamRosters = teamRosters,
                                allUsers = allUsers,
                                broadcasts = broadcasts,
                                groupChatMessages = groupChatMessages,
                                portalContextSummary = portalSummary,
                                openAiChatTrigger = teamAiChatOpenTrigger,
                                onShowSnackbar = { msg ->
                                    coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                                },
                                onSaveTeamMember = viewModel::saveTeamMember,
                                onDeleteTeamMember = viewModel::deleteTeamMember,
                                onRenameTeamGroup = viewModel::renameTeamGroup,
                                onLoadOfficialAuditGroups = {
                                    viewModel.loadOfficialAuditGroups(profile.role == UserRoles.OWNER)
                                },
                                onPublishBroadcast = viewModel::postBroadcast,
                                onAcknowledgeBroadcast = viewModel::markBroadcastRead,
                                onDeleteBroadcast = viewModel::deleteBroadcast,
                                onSendGroupChatMessage = viewModel::sendGroupChatMessage,
                                onDeleteGroupChatMessage = viewModel::deleteGroupChatMessage
                            )
                        }
                        composable("admin") {
                            val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
                            val departments by viewModel.departments.collectAsStateWithLifecycle()
                            val strategicTasks by viewModel.strategicTasks.collectAsStateWithLifecycle()
                            val monthlyPlans by viewModel.monthlyPlans.collectAsStateWithLifecycle()
                            val budgetRequests by viewModel.budgetRequests.collectAsStateWithLifecycle()
                            val inspectionReports by viewModel.inspectionReports.collectAsStateWithLifecycle()
                            val financeLedger by viewModel.financeLedger.collectAsStateWithLifecycle()
                            val fixedAssets by viewModel.fixedAssets.collectAsStateWithLifecycle()
                            val breadDaily by viewModel.breadDailyReports.collectAsStateWithLifecycle()
                            val breadMerchants by viewModel.breadMerchantLogs.collectAsStateWithLifecycle()
                            val teamRosters by viewModel.teamRosters.collectAsStateWithLifecycle()
                            val allUsers by viewModel.allUsers.collectAsStateWithLifecycle()
                            val adminCandidates by viewModel.adminCandidates.collectAsStateWithLifecycle()
                            val accessRequests by viewModel.accessRequests.collectAsStateWithLifecycle()
                            val dynamicForms by viewModel.dynamicForms.collectAsStateWithLifecycle()
                            val dynamicSubmissions by viewModel.dynamicFormSubmissions.collectAsStateWithLifecycle()
                            val fiscalYearArchives by viewModel.fiscalYearArchives.collectAsStateWithLifecycle()
                            // Keep scoped collections warm while Owner is in Governance/Settings so snapshots include 100% of data
                            val annualDocsWarm by viewModel.departmentAnnualDocuments.collectAsStateWithLifecycle()
                            val summariesWarm by viewModel.monthlyAuditSummaries.collectAsStateWithLifecycle()
                            val coursesWarm by viewModel.courseInspectionReports.collectAsStateWithLifecycle()
                            val devAssetsWarm by viewModel.developmentAssets.collectAsStateWithLifecycle()
                            val teachingsWarm by viewModel.spiritualTeachings.collectAsStateWithLifecycle()
                            val broadcasts by viewModel.broadcasts.collectAsStateWithLifecycle()
                            val metrics by viewModel.metrics.collectAsStateWithLifecycle()
                            AdminGovernanceScreen(
                                profile = profile,
                                settings = settings,
                                isBusy = isBusy,
                                allUsers = allUsers,
                                adminCandidates = adminCandidates,
                                teamRosters = teamRosters,
                                accessRequests = accessRequests,
                                inspectionReports = inspectionReports,
                                dynamicForms = dynamicForms,
                                dynamicSubmissions = dynamicSubmissions,
                                departments = departments,
                                strategicTasks = strategicTasks,
                                financeLedger = financeLedger,
                                metrics = metrics,
                                ownerDbCounts = OwnerDatabaseCounts(
                                    users = allUsers.size,
                                    departments = departments.size,
                                    strategicTasks = strategicTasks.size,
                                    monthlyPlans = monthlyPlans.size,
                                    budgetRequests = budgetRequests.size,
                                    inspectionReports = inspectionReports.size,
                                    financeLedger = financeLedger.size,
                                    fixedAssets = fixedAssets.size + devAssetsWarm.size,
                                    breadDailyReports = breadDaily.size,
                                    breadMerchantLogs = breadMerchants.size,
                                    teamRosters = teamRosters.size,
                                    broadcasts = broadcasts.size + teachingsWarm.size,
                                    dynamicForms = dynamicForms.size + annualDocsWarm.size + summariesWarm.size + coursesWarm.size,
                                    accessRequests = accessRequests.size
                                ),
                                onApproveOrRejectUser = { uid, status, role, assignedGroup ->
                                    viewModel.approveOrRejectUser(uid, status, role, assignedGroup)
                                },
                                onOwnerUpdateUserProfile = viewModel::ownerUpdateUserProfile,
                                onOwnerResetUserPassword = viewModel::ownerResetUserPassword,
                                onOwnerClearUserPassword = viewModel::ownerClearUserPassword,
                                onSaveAdminCandidate = viewModel::saveAdminCandidate,
                                onDeleteAdminCandidate = viewModel::deleteAdminCandidate,
                                onResolveAccessRequest = viewModel::resolveAccessInquiry,
                                onSaveGlobalSettings = viewModel::saveGlobalSettings,
                                onSeedOfficialTemplates = {
                                    viewModel.seedWorkspaceNow(profile.role == UserRoles.OWNER)
                                },
                                onBuildJsonBackup = viewModel::buildJsonBackup,
                                onOverrideInspection = { id, risk, st, cap, hist ->
                                    viewModel.updateOrOverrideInspection(id, risk, st, cap, hist)
                                },
                                onCreateDynamicForm = viewModel::createCustomForm,
                                onSubmitDynamicForm = viewModel::submitCustomForm,
                                onTransferOwnership = { targetUid, targetEmail, onDone ->
                                    viewModel.transferOwnership(targetUid, targetEmail) {
                                        onDone()
                                        navigateTo("dashboard")
                                    }
                                },
                                fiscalYearArchives = fiscalYearArchives,
                                onBuildLiveArchiveBundle = {
                                    viewModel.buildLiveOrganizedArchiveBundle()
                                },
                                onSaveArchiveSnapshotOnly = { title, notes, onSaved ->
                                    viewModel.saveArchiveSnapshotOnly(title, notes, onSaved)
                                },
                                onPerformFreshStart = { options, onCompleted ->
                                    viewModel.performNonDestructiveFreshStart(options, onCompleted)
                                },
                                onDeleteUser = viewModel::deleteUserProfile
                            )
                        }
                        composable("profile") {
                            val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
                            val allUsers by viewModel.allUsers.collectAsStateWithLifecycle()
                            UserProfileScreen(
                                profile = profile,
                                allUsers = allUsers,
                                settings = settings,
                                isBusy = isBusy,
                                onUpdateMyProfile = viewModel::updateMyPersonalProfile,
                                onOwnerUpdateUserProfile = viewModel::ownerUpdateUserProfile,
                                onDeleteUser = viewModel::deleteUserProfile,
                                onChangeMyPassword = viewModel::setMyPortalPassword,
                                onClearMyPassword = viewModel::clearMyPortalPassword,
                                onOpenNotificationSettings = if (isOwner) {
                                    { navigateTo("notification_settings") }
                                } else null,
                                onLockApp = { viewModel.lockPortalSession() },
                                onSignOut = onSignOut
                            )
                        }
                        composable("notifications") {
                            val notifications by viewModel.myNotifications.collectAsStateWithLifecycle()
                            val rawNotifPrefs by viewModel.notificationPreferences.collectAsStateWithLifecycle()
                            val effectiveNotifPrefs = remember(rawNotifPrefs, profile.role) {
                                NotificationPreferencesStore.effectiveForRole(rawNotifPrefs, profile.role)
                            }
                            NotificationsCenterScreen(
                                notifications = notifications,
                                preferences = effectiveNotifPrefs,
                                onBack = { navigateTo("dashboard") },
                                onOpenSettings = if (isOwner) {
                                    { navigateTo("notification_settings") }
                                } else null,
                                onMarkRead = { item -> viewModel.markNotificationRead(item, workspaceContext) },
                                onMarkAllRead = viewModel::markAllNotificationsRead,
                                onDelete = viewModel::deleteNotification,
                                onOpenDeepLink = { route, _, _ ->
                                    navigateTo(if (route in allowedRoutes) route else "dashboard")
                                }
                            )
                        }
                        composable("notification_settings") {
                            if (!isOwner) {
                                LaunchedEffect(Unit) { navigateTo("notifications") }
                            } else {
                                val notifPrefs by viewModel.notificationPreferences.collectAsStateWithLifecycle()
                                NotificationSettingsScreen(
                                    preferences = notifPrefs,
                                    onUpdatePreferences = { updated ->
                                        viewModel.updateNotificationPreferences(workspaceContext, updated)
                                    },
                                    onUnmuteThread = { threadKey ->
                                        viewModel.unmuteNotificationThread(workspaceContext, threadKey)
                                    },
                                    onBack = { navigateTo("notifications") }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showOfflineQueueDialog) {
        OfflinePendingQueueDialog(
            isOnline = isOnline,
            isSyncing = isSyncingOfflineQueue,
            pendingWrites = pendingOfflineWrites,
            onSyncNow = viewModel::triggerOfflineSyncNow,
            onRemoveItem = viewModel::removePendingOfflineWrite,
            onClearAll = {
                viewModel.clearAllPendingOfflineWrites()
                showOfflineQueueDialog = false
            },
            onDismiss = { showOfflineQueueDialog = false }
        )
    }
}

@Composable
private fun OfflineCacheStatusBar(
    isOnline: Boolean,
    pendingCount: Int,
    isSyncing: Boolean,
    onSyncNow: () -> Unit,
    onClickInspect: () -> Unit
) {
    val bgColor = if (!isOnline) HeritageGoldDark else LightPrimaryGreen
    val message = when {
        !isOnline && pendingCount > 0 ->
            "ከኢንተርኔት ውጭ • $pendingCount ቅጾች በስልክ ተቀምጠዋል (ኢንተርኔት ሲኖር ይጫናሉ)"
        !isOnline ->
            "ከኢንተርኔት ውጭ • የሚሞሉ ቅጾች በስልክዎ ተቀምጠው ኢንተርኔት ሲኖር ወዲያውኑ ይጫናሉ"
        isSyncing ->
            "$pendingCount የተቀመጡ ቅጾች ወደ ዳታቤዝ በመጫን ላይ..."
        else ->
            "$pendingCount የተቀመጡ ቅጾች ወደ ዳታቤዝ ለመጫን ዝግጁ ናቸው"
    }
    Surface(
        color = bgColor,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClickInspect() }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = if (!isOnline) Icons.Filled.Storage else Icons.Filled.Save,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (isOnline && pendingCount > 0 && !isSyncing) {
                TextButton(
                    onClick = onSyncNow,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = Color.White)
                ) {
                    Text("አሁን ጫን", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun OfflinePendingQueueDialog(
    isOnline: Boolean,
    isSyncing: Boolean,
    pendingWrites: List<QueuedFirestoreWrite>,
    onSyncNow: () -> Unit,
    onRemoveItem: (String) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                Icons.Filled.Storage,
                contentDescription = null,
                tint = if (isOnline) LightPrimaryGreen else HeritageGoldDark
            )
        },
        title = {
            Text(
                text = if (isOnline) "ወደ ዳታቤዝ የሚጫኑ ቅጾች (${pendingWrites.size})"
                else "ከኢንተርኔት ውጭ የተቀመጡ ቅጾች (${pendingWrites.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = if (isOnline) {
                        "ኢንተርኔት አለ። የተቀመጡ ቅጾችን «አሁን ጫን» በመጫን መጫን ወይም የማይፈልጉትን ማስወገድ ይችላሉ።"
                    } else {
                        "ኢንተርኔት የለም። ሁሉም የሞሉዋቸው ቅጾች በደህንነት በስልክዎ ውስጥ ተቀምጠዋል፤ ኢንተርኔት ሲገኝ ወዲያውኑ ወደ ዳታቤዝ ይጫናሉ።"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (pendingWrites.isEmpty()) {
                    Text(
                        text = "በመጠባበቅ ላይ ያለ ቅጽ የለም — ሁሉም መረጃዎች ወደ ዳታቤዝ ተጭነዋል።",
                        style = MaterialTheme.typography.bodySmall,
                        color = LightPrimaryGreen,
                        fontWeight = FontWeight.SemiBold
                    )
                } else {
                    pendingWrites.forEachIndexed { idx, item ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${idx + 1}. ${item.labelAmharic.ifBlank { item.collection }}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "ተግባር፡ ${item.operation} • ክፍል፡ ${item.collection}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (item.lastError.isNotBlank()) {
                                        Text(
                                            text = "ሁኔታ፡ ${item.lastError}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onRemoveItem(item.id) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = "አስወግድ",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (pendingWrites.isNotEmpty() && !isSyncing) {
                    TextButton(
                        onClick = onClearAll,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("ሁሉንም አጽዳ")
                    }
                }
                if (isOnline && pendingWrites.isNotEmpty() && !isSyncing) {
                    Button(
                        onClick = onSyncNow,
                        colors = ButtonDefaults.buttonColors(containerColor = LightPrimaryGreen)
                    ) {
                        Text("አሁን ጫን")
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("ዝጋ") }
        }
    )
}

/**
 * Clean single-row Tabbed Bottom Navigation Bar for the 5 primary workspace sections.
 */
@Composable
private fun PortalBottomTabBar(
    items: List<PortalDestination>,
    currentRoute: String,
    onSelectRoute: (String) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        shadowElevation = 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .heightIn(min = 62.dp)
            ) {
                items.forEach { dest ->
                    val isSelected = currentRoute == dest.route
                    val label = stringResource(dest.labelRes)
                    val activeColor = MaterialTheme.colorScheme.primary
                    val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Top,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 62.dp)
                            .selectable(
                                selected = isSelected,
                                onClick = { onSelectRoute(dest.route) },
                                role = Role.Tab
                            )
                            .testTag("nav_${dest.route}")
                    ) {
                        // Top active tab indicator bar
                        Surface(
                            color = if (isSelected) activeColor else Color.Transparent,
                            shape = RoundedCornerShape(bottomStart = 3.dp, bottomEnd = 3.dp),
                            modifier = Modifier
                                .width(34.dp)
                                .height(3.dp)
                        ) {}

                        Spacer(modifier = Modifier.height(7.dp))

                        Icon(
                            imageVector = dest.icon,
                            contentDescription = label,
                            tint = if (isSelected) activeColor else inactiveColor,
                            modifier = Modifier.size(22.dp)
                        )

                        Spacer(modifier = Modifier.height(3.dp))

                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) activeColor else inactiveColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 2.dp)
                        )

                        Spacer(modifier = Modifier.height(6.dp))
                    }
                }
            }
        }
    }
}

/**
 * Isolated zero-UI side-effect composable for deadline reminders and foreground popup notifications.
 * Kept separate from ApprovedPortalWorkspace's Scaffold so streaming Firestore snapshots do not
 * trigger full-tree recompositions during first-frame SurfaceSyncGroup rendering.
 */
@Composable
private fun WorkspaceBackgroundMonitors(
    profile: UserProfile,
    settings: com.example.data.model.SystemSettings,
    viewModel: AuditPortalViewModel,
    notifPermissionGranted: Boolean
) {
    val workspaceContext = LocalContext.current.applicationContext
    val isOwner = profile.role == UserRoles.OWNER
    val isOwnerOrAdmin = isOwner || profile.role == UserRoles.ADMIN

    val spiritualTeachings by viewModel.spiritualTeachings.collectAsStateWithLifecycle()
    val broadcasts by viewModel.broadcasts.collectAsStateWithLifecycle()
    val groupChatMessages by viewModel.groupChatMessages.collectAsStateWithLifecycle()
    val reminderDepartments by viewModel.departments.collectAsStateWithLifecycle()
    val reminderMonthlyPlans by viewModel.monthlyPlans.collectAsStateWithLifecycle()
    val reminderFinanceLedger by viewModel.financeLedger.collectAsStateWithLifecycle()
    val reminderBreadMerchants by viewModel.breadMerchantLogs.collectAsStateWithLifecycle()
    val reminderInspections by if (isOwnerOrAdmin) {
        viewModel.inspectionReports.collectAsStateWithLifecycle()
    } else {
        remember { mutableStateOf(emptyList()) }
    }
    val reminderCourses by if (isOwnerOrAdmin) {
        viewModel.courseInspectionReports.collectAsStateWithLifecycle()
    } else {
        remember { mutableStateOf(emptyList()) }
    }
    val reminderTrainings by if (isOwnerOrAdmin) {
        viewModel.trainingReports.collectAsStateWithLifecycle()
    } else {
        remember { mutableStateOf(emptyList()) }
    }
    val allUsers by if (isOwner) {
        viewModel.allUsers.collectAsStateWithLifecycle()
    } else {
        remember { mutableStateOf(emptyList()) }
    }
    val teamRosters by if (isOwner) {
        viewModel.teamRosters.collectAsStateWithLifecycle()
    } else {
        remember { mutableStateOf(emptyList()) }
    }
    val reminderAnnualDocs by viewModel.departmentAnnualDocuments.collectAsStateWithLifecycle()

    // Owner mirrors approved Sira Asfetsami & Maekel users into team_rosters so they see their colleagues
    LaunchedEffect(isOwner, allUsers, teamRosters) {
        if (isOwner && allUsers.isNotEmpty()) {
            viewModel.syncExecutiveAndMaekelRostersIfOwner()
        }
    }

    // 1. Deadline & Overdue Reminders — Owner & Admin ONLY
    LaunchedEffect(
        settings,
        reminderDepartments,
        reminderMonthlyPlans,
        reminderFinanceLedger,
        reminderBreadMerchants,
        reminderInspections,
        reminderCourses,
        reminderTrainings,
        notifPermissionGranted,
        isOwnerOrAdmin
    ) {
        if (notifPermissionGranted && isOwnerOrAdmin) {
            withContext(Dispatchers.IO) {
                com.example.utils.DeadlineReminderManager.evaluateAndNotifyReminders(
                    context = workspaceContext,
                    settings = settings,
                    departments = reminderDepartments,
                    monthlyPlans = reminderMonthlyPlans,
                    financeLedger = reminderFinanceLedger,
                    breadMerchantLogs = reminderBreadMerchants,
                    currentUserRole = profile.role,
                    inspectionReports = reminderInspections,
                    courseInspectionReports = reminderCourses,
                    trainingReports = reminderTrainings
                )
            }
        }
    }

    // 1b. Annual Plan Scheduled Workflow Notifications
    //     - Sira Asfetsami: ONLY their matched department's due/overdue tasks
    //     - Owner, Admin, Maekel: ALL 10 departments' workflows
    LaunchedEffect(
        reminderAnnualDocs,
        reminderDepartments,
        profile.role,
        profile.serviceDepartment,
        profile.department,
        notifPermissionGranted
    ) {
        val eligible = profile.role in setOf(
            UserRoles.OWNER,
            UserRoles.ADMIN,
            UserRoles.MAEKEL,
            UserRoles.SIRA_ASFETSAMI
        )
        if (notifPermissionGranted && eligible && reminderAnnualDocs.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                com.example.utils.DeadlineReminderManager.evaluateAndNotifyAnnualPlanSchedule(
                    context = workspaceContext,
                    annualDocuments = reminderAnnualDocs,
                    departments = reminderDepartments,
                    currentUserRole = profile.role,
                    userServiceDepartment = profile.serviceDepartment,
                    userDepartment = profile.department
                )
            }
        }
    }

    // 2. Spiritual Teachings — ALL roles (per-user login baseline, zero historical replay)
    LaunchedEffect(spiritualTeachings, notifPermissionGranted, profile.uid) {
        if (spiritualTeachings.isNotEmpty() && notifPermissionGranted) {
            withContext(Dispatchers.IO) {
                com.example.utils.SpiritualTeachingNotifier.notifyNewTeachingsIfAny(
                    context = workspaceContext,
                    teachings = spiritualTeachings,
                    currentUserId = profile.uid
                )
            }
        }
    }

    // 3. Broadcast Notices — ALL roles (role-scoped, including Visitor notices for Visitors)
    LaunchedEffect(broadcasts, notifPermissionGranted, profile.uid, profile.role) {
        if (broadcasts.isNotEmpty() && notifPermissionGranted) {
            withContext(Dispatchers.IO) {
                com.example.utils.SpiritualTeachingNotifier.notifyNewBroadcastsIfAny(
                    context = workspaceContext,
                    broadcasts = broadcasts,
                    currentUserId = profile.uid,
                    currentUserRole = profile.role
                )
            }
        }
    }

    // 4. Group Chat — Owner & Admin ONLY
    LaunchedEffect(groupChatMessages, notifPermissionGranted, profile, isOwnerOrAdmin) {
        if (groupChatMessages.isNotEmpty() && notifPermissionGranted && isOwnerOrAdmin) {
            withContext(Dispatchers.IO) {
                com.example.utils.SpiritualTeachingNotifier.notifyNewChatMessagesIfAny(
                    context = workspaceContext,
                    messages = groupChatMessages,
                    currentUserId = profile.uid,
                    currentUserRole = profile.role,
                    canAccessExecChat = UserRoles.canAccessExecutiveChat(profile)
                )
            }
        }
    }

    // Note: Form submission notifications for the Owner are delivered directly via
    // `user_notifications` in AuditPortalViewModel for EVERY form type across the app,
    // avoiding duplicate full-collection monitoring here.
}
