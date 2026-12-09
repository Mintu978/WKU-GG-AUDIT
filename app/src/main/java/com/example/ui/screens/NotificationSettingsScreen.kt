package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.NotificationPreferences
import com.example.ui.components.PortalCard
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AuditSapphire
import com.example.ui.theme.ComplianceEmerald
import com.example.ui.theme.HeritageGold
import java.util.Locale

/**
 * Granular Notification Settings Screen:
 * - Separate Push & In-App toggles per category (Direct Messages, Social, Security, Digests)
 * - Lock-screen message preview privacy switch
 * - Custom notification sound picker (RingtoneManager)
 * - Quiet Hours / Do Not Disturb schedule (start & end time)
 * - Muted conversations management + Android OS channel settings shortcut
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationSettingsScreen(
    preferences: NotificationPreferences,
    onUpdatePreferences: (NotificationPreferences) -> Unit,
    onUnmuteThread: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current

    val soundPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            onUpdatePreferences(preferences.copy(customSoundUri = uri?.toString().orEmpty()))
        }
    }

    val currentSoundName = remember(preferences.customSoundUri) {
        if (preferences.customSoundUri.isBlank()) {
            "ነባሪ የስልክ ድምፅ (Default)"
        } else {
            runCatching {
                RingtoneManager.getRingtone(context, Uri.parse(preferences.customSoundUri))?.getTitle(context)
            }.getOrNull().orEmpty().ifBlank { "ብጁ ድምፅ ተመርጧል" }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("የማሳወቂያ ቅንብሮች", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("notif_settings_back_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "ተመለስ")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            // 1. Category Channels (Push & In-App granular control)
            PortalCard(accentColor = ComplianceEmerald) {
                Text(
                    text = "የማሳወቂያ ምድቦች (Push እና In-App)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "ለእያንዳንዱ ምድብ የስልክ ማሳወቂያ (Push) እና የመተግበሪያ ውስጥ ዝርዝር (In-App) በተናጠል ይቆጣጠሩ።",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))

                CategoryToggleRow(
                    title = "ቀጥተኛ መልዕክቶች (High Priority)",
                    subtitle = "ፈጣን የውይይት መልዕክቶች፣ ድምፅ እና Heads-Up",
                    pushEnabled = preferences.pushDirectMessages,
                    inAppEnabled = preferences.inAppDirectMessages,
                    onPushChange = { onUpdatePreferences(preferences.copy(pushDirectMessages = it)) },
                    onInAppChange = { onUpdatePreferences(preferences.copy(inAppDirectMessages = it)) }
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                CategoryToggleRow(
                    title = "ማስታወቂያዎች እና እንቅስቃሴዎች (Default)",
                    subtitle = "ማስታወቂያዎች፣ አስተያየቶች እና የክፍል እንቅስቃሴዎች",
                    pushEnabled = preferences.pushSocial,
                    inAppEnabled = preferences.inAppSocial,
                    onPushChange = { onUpdatePreferences(preferences.copy(pushSocial = it)) },
                    onInAppChange = { onUpdatePreferences(preferences.copy(inAppSocial = it)) }
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                CategoryToggleRow(
                    title = "የሲስተም እና ደህንነት ማንቂያዎች (Critical)",
                    subtitle = "አዲስ መግቢያ፣ የይለፍ ቃል ለውጥ እና ወሳኝ ማንቂያዎች",
                    pushEnabled = preferences.pushSecurity,
                    inAppEnabled = preferences.inAppSecurity,
                    onPushChange = { onUpdatePreferences(preferences.copy(pushSecurity = it)) },
                    onInAppChange = { onUpdatePreferences(preferences.copy(inAppSecurity = it)) }
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                CategoryToggleRow(
                    title = "ማጠቃለያዎች (Low Priority / ጸጥ ያለ)",
                    subtitle = "ያለ ድምፅና ያለ መቋረጥ ወደ ማሳወቂያ ዝርዝር የሚገቡ",
                    pushEnabled = preferences.pushDigests,
                    inAppEnabled = preferences.inAppDigests,
                    onPushChange = { onUpdatePreferences(preferences.copy(pushDigests = it)) },
                    onInAppChange = { onUpdatePreferences(preferences.copy(inAppDigests = it)) }
                )
            }

            // 2. Lock-Screen Privacy & Custom Notification Sound
            PortalCard(accentColor = AuditSapphire) {
                Text(
                    text = "ግላዊነት እና የማሳወቂያ ድምፅ",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "በመቆለፊያ ገጽ ላይ የመልዕክት ይዘት ደብቅ",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "ስልኩ ሲቆለፍ «አዲስ መልዕክት ደርሷል» ብቻ እንዲታይ ያደርጋል።",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = preferences.hideLockScreenPreview,
                        onCheckedChange = { onUpdatePreferences(preferences.copy(hideLockScreenPreview = it)) },
                        modifier = Modifier.testTag("notif_hide_lockscreen_switch")
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("የማሳወቂያ ድምፅ", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(currentSoundName, style = MaterialTheme.typography.labelSmall, color = AuditSapphire)
                    }
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "የማሳወቂያ ድምፅ ይምረጡ")
                                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                if (preferences.customSoundUri.isNotBlank()) {
                                    putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(preferences.customSoundUri))
                                }
                            }
                            soundPickerLauncher.launch(intent)
                        },
                        modifier = Modifier.testTag("notif_sound_picker_btn")
                    ) {
                        Icon(Icons.Filled.Notifications, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("ድምፅ ምረጥ")
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                TextButton(
                    onClick = {
                        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        }
                        runCatching { context.startActivity(intent) }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("የAndroid ሲስተም የማሳወቂያ ቻናሎችን ክፈት")
                }
            }

            // 3. Quiet Hours / Do Not Disturb Schedule
            PortalCard(accentColor = HeritageGold) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "የጸጥታ ሰዓታት (Quiet Hours / DND)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "በተመረጡት ሰዓታት መደበኛ ማሳወቂያዎች ጸጥ ይላሉ (የደህንነት ማንቂያዎች ግን አይታገዱም)።",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = preferences.quietHoursEnabled,
                        onCheckedChange = { onUpdatePreferences(preferences.copy(quietHoursEnabled = it)) },
                        modifier = Modifier.testTag("notif_quiet_hours_switch")
                    )
                }

                if (preferences.quietHoursEnabled) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        HourSelectorCard(
                            label = "መጀመሪያ ሰዓት",
                            hour = preferences.quietStartHour,
                            minute = preferences.quietStartMinute,
                            onChangeHour = { h -> onUpdatePreferences(preferences.copy(quietStartHour = h)) },
                            modifier = Modifier.weight(1f)
                        )
                        HourSelectorCard(
                            label = "ማብቂያ ሰዓት",
                            hour = preferences.quietEndHour,
                            minute = preferences.quietEndMinute,
                            onChangeHour = { h -> onUpdatePreferences(preferences.copy(quietEndHour = h)) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 4. Muted Conversations
            if (preferences.mutedThreads.isNotEmpty()) {
                PortalCard(accentColor = AlertCrimson) {
                    Text(
                        text = "ድምፅ የተዘጋባቸው ውይይቶች (${preferences.mutedThreads.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    preferences.mutedThreads.forEach { threadKey ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Text(
                                text = threadKey,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { onUnmuteThread(threadKey) }) {
                                Text("ድምፅ ክፈት")
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun CategoryToggleRow(
    title: String,
    subtitle: String,
    pushEnabled: Boolean,
    inAppEnabled: Boolean,
    onPushChange: (Boolean) -> Unit,
    onInAppChange: (Boolean) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            FilterChip(
                selected = pushEnabled,
                onClick = { onPushChange(!pushEnabled) },
                label = { Text(if (pushEnabled) "Push: በርቷል" else "Push: ጠፍቷል") },
                leadingIcon = {
                    Icon(
                        imageVector = if (pushEnabled) Icons.Filled.Notifications else Icons.Filled.Close,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = inAppEnabled,
                onClick = { onInAppChange(!inAppEnabled) },
                label = { Text(if (inAppEnabled) "In-App: በርቷል" else "In-App: ጠፍቷል") },
                leadingIcon = {
                    Icon(
                        imageVector = if (inAppEnabled) Icons.Filled.Email else Icons.Filled.Close,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun HourSelectorCard(
    label: String,
    hour: Int,
    minute: Int,
    onChangeHour: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(10.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = { onChangeHour((hour + 23) % 24) },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(Icons.Filled.RemoveCircleOutline, contentDescription = "ቀንስ", modifier = Modifier.size(18.dp))
                }
                Text(
                    text = String.format(Locale.US, "%02d:%02d", hour, minute),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = { onChangeHour((hour + 1) % 24) },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "ጨምር", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
