package com.monarchfocus.app.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.monarchfocus.app.BuildConfig
import com.monarchfocus.app.core.planner.PlannerEngine
import com.monarchfocus.app.lock.DndController
import com.monarchfocus.app.lock.LockHelper
import com.monarchfocus.app.lock.ReminderScheduler
import com.monarchfocus.app.ui.MonarchUiState
import com.monarchfocus.app.ui.components.StatusPill
import com.monarchfocus.app.ui.components.UpdateBanner
import com.monarchfocus.app.ui.components.monarchTextFieldColors
import com.monarchfocus.app.ui.theme.LocalMonarchPalette
import com.monarchfocus.app.ui.theme.TabularNumStyle
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val FETCH_TIME_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.US)

private val DIGEST_HOUR_MINUTES = listOf(420, 480, 540, 600) // 07:00, 08:00, 09:00, 10:00

/**
 * Play-Store-compliant Shield setup checklist for Monarch Focus v2.0 covering PIN,
 * Focus Guard disclosure, notifications, exact alarms, morning digest, Auto DND,
 * default strict lock, motion animations, optional Device Admin, and remote config feed.
 */
@Composable
fun LockSetupScreen(
    uiState: MonarchUiState,
    onOpenPinSetup: () -> Unit,
    onOpenDisclosure: () -> Unit,
    onToggleAutoDnd: (Boolean) -> Unit,
    onSetMorningDigest: (enabled: Boolean, minuteOfDay: Int) -> Unit,
    onSetStrictModeDefault: (Boolean) -> Unit,
    onSetAnimationsEnabled: (Boolean) -> Unit,
    onRefreshPermissions: () -> Unit,
    onRefreshConfig: (String?) -> Unit,
    onOpenUpdateUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMonarchPalette.current
    val context = LocalContext.current

    var feedUrlInput by rememberSaveable { mutableStateOf(uiState.settings.remoteFeedUrl) }
    LaunchedEffect(uiState.settings.remoteFeedUrl) {
        if (feedUrlInput.isBlank() && uiState.settings.remoteFeedUrl.isNotBlank()) {
            feedUrlInput = uiState.settings.remoteFeedUrl
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        onRefreshPermissions()
    }

    val lastFetchLabel = remember(uiState.lastConfigFetchEpochMs) {
        if (uiState.lastConfigFetchEpochMs <= 0L) {
            "Using bundled seed"
        } else {
            val formatted = Instant.ofEpochMilli(uiState.lastConfigFetchEpochMs)
                .atZone(ZoneId.systemDefault())
                .format(FETCH_TIME_FORMATTER)
            "Updated $formatted"
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Shield Setup",
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.textPrimary
                )
                Text(
                    text = "Monarch Focus v${BuildConfig.VERSION_NAME} • Phone & 112 emergency calls always remain reachable.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted
                )
            }
        }

        // 1. Emergency Exit PIN
        item {
            SetupStepCard(
                stepNumber = 1,
                icon = Icons.Rounded.Lock,
                title = "Emergency Exit PIN",
                description = "Required after a 10-second press-and-hold to exit standard sessions early. Stored locally as a salted SHA-256 hash.",
                statusLabel = if (uiState.settings.hasPinConfigured) "Configured" else "Required",
                statusActive = uiState.settings.hasPinConfigured,
                statusColor = if (uiState.settings.hasPinConfigured) palette.success else palette.warning
            ) {
                Button(
                    onClick = onOpenPinSetup,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (uiState.settings.hasPinConfigured) palette.surfaceElevated else palette.primary,
                        contentColor = if (uiState.settings.hasPinConfigured) palette.textPrimary else palette.onPrimary
                    ),
                    border = if (uiState.settings.hasPinConfigured) BorderStroke(1.dp, palette.borderSubtle) else null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (uiState.settings.hasPinConfigured) "Change PIN" else "Set Exit PIN",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 2. Focus Guard Accessibility (Prominent Disclosure Gate)
        item {
            val guardStatusLabel = when {
                uiState.isFocusGuardFullyReady -> "Active"
                uiState.isAccessibilityEnabled -> "Consent Needed"
                else -> "Basic Pinning"
            }
            val guardStatusColor = when {
                uiState.isFocusGuardFullyReady -> palette.success
                uiState.isAccessibilityEnabled -> palette.warning
                else -> palette.textMuted
            }

            SetupStepCard(
                stepNumber = 2,
                icon = Icons.Rounded.AccessibilityNew,
                title = "Focus Guard Accessibility",
                description = "Optional on-device package guard returning you to your timer if you switch apps. Phone dialer and 112 always remain allowed.",
                statusLabel = guardStatusLabel,
                statusActive = uiState.isFocusGuardFullyReady || uiState.isAccessibilityEnabled,
                statusColor = guardStatusColor
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onOpenDisclosure,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.primary,
                            contentColor = palette.onPrimary
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = if (uiState.isFocusGuardFullyReady) "Review Disclosure" else "Enable Guard",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                    if (uiState.isAccessibilityEnabled) {
                        OutlinedButton(
                            onClick = { LockHelper.openAccessibilitySettings(context) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, palette.borderSubtle)
                        ) {
                            Text("Settings", color = palette.textPrimary)
                        }
                    }
                }
            }
        }

        // 3. Notifications (POST_NOTIFICATIONS on API 33+)
        item {
            SetupStepCard(
                stepNumber = 3,
                icon = Icons.Rounded.NotificationsActive,
                title = "Notifications",
                description = "Displays the silent live countdown, session completion alerts, and scheduled task reminders.",
                statusLabel = if (uiState.hasPostNotifications) "Granted" else "Not Granted",
                statusActive = uiState.hasPostNotifications,
                statusColor = if (uiState.hasPostNotifications) palette.success else palette.warning
            ) {
                if (!uiState.hasPostNotifications) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    onRefreshPermissions()
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.primary,
                                contentColor = palette.onPrimary
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Allow Notifications", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                }
                                runCatching { context.startActivity(intent) }
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, palette.borderSubtle)
                        ) {
                            Text("App Settings", color = palette.textPrimary)
                        }
                    }
                }
            }
        }

        // 4. Exact Reminder Alarms (SCHEDULE_EXACT_ALARM)
        item {
            SetupStepCard(
                stepNumber = 4,
                icon = Icons.Rounded.Alarm,
                title = "Exact Reminder Alarms",
                description = "Triggers scheduled task alarms precisely on time. Falls back gracefully to standard Doze-safe timing if disabled. Always deferred during Focus Lock.",
                statusLabel = if (uiState.canScheduleExactAlarms) "Exact Ready" else "Fallback",
                statusActive = uiState.canScheduleExactAlarms,
                statusColor = if (uiState.canScheduleExactAlarms) palette.success else palette.warning
            ) {
                if (!uiState.canScheduleExactAlarms) {
                    OutlinedButton(
                        onClick = { ReminderScheduler.openExactAlarmSettings(context) },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, palette.warning.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Allow Exact Alarms", color = palette.warning, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 5. Auto Do Not Disturb — Calls Only
        item {
            SetupStepCard(
                stepNumber = 5,
                icon = Icons.Rounded.DoNotDisturbOn,
                title = "Auto Do Not Disturb (Calls Only)",
                description = "Silences distracting alerts during sessions while letting incoming calls and repeat callers ring through. Restores your prior mode afterward.",
                statusLabel = if (uiState.isDndGranted) "Access Granted" else "Needs Access",
                statusActive = uiState.isDndGranted,
                statusColor = if (uiState.isDndGranted) palette.success else palette.warning
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Enable automatically on lock", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                        Switch(
                            checked = uiState.settings.autoDndEnabled,
                            onCheckedChange = onToggleAutoDnd,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = palette.onPrimary,
                                checkedTrackColor = palette.primary,
                                uncheckedThumbColor = palette.textMuted,
                                uncheckedTrackColor = palette.surfaceElevated
                            )
                        )
                    }
                    if (!uiState.isDndGranted) {
                        OutlinedButton(
                            onClick = { DndController.openPolicySettings(context) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.50f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Grant DND Policy Access", color = palette.accent, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // 6. Focus Preferences: Morning Plan Digest, Default Strict Lock, Motion Animations
        item {
            SetupStepCard(
                stepNumber = 6,
                icon = Icons.Rounded.WbSunny,
                title = "Morning Plan Digest",
                description = "Optional daily summary of today's scheduled tasks and due spaced-repetition learning reviews.",
                statusLabel = if (uiState.settings.morningDigestEnabled) {
                    PlannerEngine.formatMinuteOfDay(uiState.settings.morningDigestMinuteOfDay)
                } else {
                    "Off"
                },
                statusActive = uiState.settings.morningDigestEnabled,
                statusColor = palette.accent
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Send daily digest", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                        Switch(
                            checked = uiState.settings.morningDigestEnabled,
                            onCheckedChange = { enabled ->
                                onSetMorningDigest(enabled, uiState.settings.morningDigestMinuteOfDay)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = palette.onPrimary,
                                checkedTrackColor = palette.primary,
                                uncheckedThumbColor = palette.textMuted,
                                uncheckedTrackColor = palette.surfaceElevated
                            )
                        )
                    }
                    if (uiState.settings.morningDigestEnabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DIGEST_HOUR_MINUTES.forEach { minuteOfDay ->
                                val active = uiState.settings.morningDigestMinuteOfDay == minuteOfDay
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (active) palette.primary.copy(alpha = 0.20f) else palette.surfaceElevated,
                                    border = BorderStroke(
                                        1.dp,
                                        if (active) palette.primary.copy(alpha = 0.78f) else palette.borderSubtle
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onSetMorningDigest(true, minuteOfDay) }
                                ) {
                                    Text(
                                        text = PlannerEngine.formatMinuteOfDay(minuteOfDay),
                                        style = MaterialTheme.typography.labelSmall.merge(TabularNumStyle),
                                        color = if (active) palette.accent else palette.textMuted,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 7. Strict Lock & Motion Preferences
        item {
            SetupStepCard(
                stepNumber = 7,
                icon = Icons.Rounded.GppGood,
                title = "Focus Experience",
                description = "Customize default Strict Lock behavior and 60fps spring/aura motion effects.",
                statusLabel = if (uiState.settings.strictModeDefault) "Strict" else "Standard",
                statusActive = uiState.settings.strictModeDefault,
                statusColor = if (uiState.settings.strictModeDefault) palette.warning else palette.accent
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Default Strict Lock", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                            Text("Pre-enable no-early-stop mode on Timer", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                        }
                        Switch(
                            checked = uiState.settings.strictModeDefault,
                            onCheckedChange = onSetStrictModeDefault,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFF0A0704),
                                checkedTrackColor = palette.warning,
                                uncheckedThumbColor = palette.textMuted,
                                uncheckedTrackColor = palette.surfaceElevated
                            )
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                            Column {
                                Text("Motion Animations", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                                Text("Breathing aura, seal intro & rank burst", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                            }
                        }
                        Switch(
                            checked = uiState.settings.animationsEnabled,
                            onCheckedChange = onSetAnimationsEnabled,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = palette.onPrimary,
                                checkedTrackColor = palette.primary,
                                uncheckedThumbColor = palette.textMuted,
                                uncheckedTrackColor = palette.surfaceElevated
                            )
                        )
                    }
                }
            }
        }

        // 8. Uninstall Protection (Optional Device Admin)
        item {
            SetupStepCard(
                stepNumber = 8,
                icon = Icons.Rounded.AdminPanelSettings,
                title = "Uninstall Protection",
                description = "Optional Device Admin confirmation prompt before uninstalling. Requests zero wipe, password, or lock policies and can be disabled anytime.",
                statusLabel = if (uiState.isDeviceAdminActive) "Active" else "Optional • Off",
                statusActive = uiState.isDeviceAdminActive,
                statusColor = if (uiState.isDeviceAdminActive) palette.success else palette.textMuted
            ) {
                if (!uiState.isDeviceAdminActive) {
                    OutlinedButton(
                        onClick = { LockHelper.requestEnableDeviceAdmin(context) },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, palette.borderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Enable Uninstall Prompt", color = palette.textPrimary)
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null)
                            )
                            runCatching { context.startActivity(intent) }
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, palette.borderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Manage in Device Settings", color = palette.textMuted)
                    }
                }
            }
        }

        // 9. Remote Theme & Update Feed
        item {
            SetupStepCard(
                stepNumber = 9,
                icon = Icons.Rounded.CloudSync,
                title = "Remote Theme & Update Feed",
                description = "Monarch Focus v${BuildConfig.VERSION_NAME} • $lastFetchLabel. Optional HTTPS-only JSON feed with strict client-side validation.",
                statusLabel = "v${BuildConfig.VERSION_NAME}",
                statusActive = true,
                statusColor = palette.accent
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = feedUrlInput,
                        onValueChange = { feedUrlInput = it },
                        label = { Text("HTTPS feed URL (optional)") },
                        placeholder = { Text("https://example.com/remote_config.json") },
                        singleLine = true,
                        colors = monarchTextFieldColors(palette),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { onRefreshConfig(feedUrlInput.trim()) },
                        enabled = !uiState.isRefreshingConfig,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.surfaceElevated,
                            contentColor = palette.textPrimary
                        ),
                        border = BorderStroke(1.dp, palette.borderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (uiState.isRefreshingConfig) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = palette.accent
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (uiState.isRefreshingConfig) "Refreshing…" else "Save & Refresh Feed")
                    }

                    if (uiState.updateNotice != null) {
                        UpdateBanner(notice = uiState.updateNotice, onOpenUrl = onOpenUpdateUrl)
                    }
                }
            }
        }

        // Offline-first privacy summary footer
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = palette.surface.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, palette.borderSubtle)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = palette.success,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Local-first privacy: zero accounts, zero ads, zero telemetry, zero screen content reading.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(10.dp)) }
    }
}

@Composable
private fun SetupStepCard(
    stepNumber: Int,
    icon: ImageVector,
    title: String,
    description: String,
    statusLabel: String,
    statusActive: Boolean,
    statusColor: Color,
    content: @Composable () -> Unit
) {
    val palette = LocalMonarchPalette.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = palette.surface,
        border = BorderStroke(1.dp, palette.borderSubtle)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = palette.primary.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.36f))
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier
                                .padding(8.dp)
                                .size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "STEP $stepNumber",
                            style = MaterialTheme.typography.labelSmall.merge(TabularNumStyle),
                            color = palette.accent,
                            letterSpacing = 0.9.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.textPrimary
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                StatusPill(
                    label = statusLabel,
                    active = statusActive,
                    activeColor = statusColor
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted
            )
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}
