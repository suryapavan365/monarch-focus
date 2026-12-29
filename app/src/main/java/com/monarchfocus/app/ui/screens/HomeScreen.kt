package com.monarchfocus.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.monarchfocus.app.BuildConfig
import com.monarchfocus.app.core.model.SessionStatus
import com.monarchfocus.app.core.progression.ProgressionEngine
import com.monarchfocus.app.lock.LockHelper
import com.monarchfocus.app.ui.MonarchUiState
import com.monarchfocus.app.ui.components.AuraTimerRing
import com.monarchfocus.app.ui.components.MonarchSegmentedToggle
import com.monarchfocus.app.ui.components.RankBadge
import com.monarchfocus.app.ui.components.StatusPill
import com.monarchfocus.app.ui.components.StrictModeConfirmDialog
import com.monarchfocus.app.ui.components.UpdateBanner
import com.monarchfocus.app.ui.components.XpProgressBar
import com.monarchfocus.app.ui.components.monarchTextFieldColors
import com.monarchfocus.app.ui.theme.LocalMonarchPalette
import com.monarchfocus.app.ui.theme.TabularNumStyle
import com.monarchfocus.app.ui.theme.parseHexColor
import kotlin.math.roundToInt

private enum class HomeSubTab { TIMER, QUESTS }

private val PRESET_MINUTES = listOf(15, 25, 50)

/**
 * Primary Focus Hub screen featuring a crisp `Timer | Quests` toggle, live AuraTimerRing,
 * linked task/topic badge, Strict Lock toggle + confirmation dialog, presets, and CTA.
 */
@Composable
fun HomeScreen(
    uiState: MonarchUiState,
    onSelectTheme: (String) -> Unit,
    onStartFocus: (durationMinutes: Int, label: String, strictNoExit: Boolean, linkedTaskId: String?, linkedTopicId: String?) -> Unit,
    onClearPendingLink: () -> Unit,
    onOpenPinSetup: () -> Unit,
    onOpenShieldTab: () -> Unit,
    onOpenUpdateUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMonarchPalette.current
    val animationsEnabled = uiState.settings.animationsEnabled

    var subTab by rememberSaveable { mutableStateOf(HomeSubTab.TIMER) }
    var selectedMinutes by rememberSaveable { mutableIntStateOf(25) }
    var isCustomSelected by rememberSaveable { mutableStateOf(false) }
    var sessionLabel by rememberSaveable { mutableStateOf("") }
    var strictNoExit by rememberSaveable { mutableStateOf(uiState.settings.strictModeDefault) }
    var showStrictConfirm by remember { mutableStateOf(false) }

    // Sync default strict lock when settings load or toggle changes
    LaunchedEffect(uiState.settings.strictModeDefault) {
        strictNoExit = uiState.settings.strictModeDefault
    }

    // Apply queued task/topic focus handoff from Tasks, Learn, or notification action
    LaunchedEffect(uiState.pendingFocusRequestSeq) {
        if (uiState.pendingFocusRequestSeq > 0L) {
            subTab = HomeSubTab.TIMER
            uiState.pendingDurationMinutes?.let { dur ->
                selectedMinutes = dur.coerceIn(1, 240)
                isCustomSelected = dur !in PRESET_MINUTES
            }
            uiState.pendingLabel?.let { lbl ->
                sessionLabel = lbl.take(60)
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Segmented top switcher keeps Quests/Stats/History one tap away inside the 5-tab v2 layout
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 4.dp)
        ) {
            MonarchSegmentedToggle(
                options = listOf(HomeSubTab.TIMER to "Timer", HomeSubTab.QUESTS to "Quests"),
                selected = subTab,
                onSelect = { subTab = it },
                animated = animationsEnabled
            )
        }

        AnimatedContent(
            targetState = subTab,
            transitionSpec = {
                if (animationsEnabled) {
                    fadeIn(tween(220)) togetherWith fadeOut(tween(180))
                } else {
                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                }
            },
            label = "homeSubTabContent",
            modifier = Modifier.weight(1f)
        ) { tab ->
            when (tab) {
                HomeSubTab.QUESTS -> StatsScreen(uiState = uiState)
                HomeSubTab.TIMER -> FocusTimerHubContent(
                    uiState = uiState,
                    selectedMinutes = selectedMinutes,
                    isCustomSelected = isCustomSelected,
                    sessionLabel = sessionLabel,
                    strictNoExit = strictNoExit,
                    onSelectPreset = { preset ->
                        isCustomSelected = false
                        selectedMinutes = preset
                    },
                    onSelectCustom = { isCustomSelected = true },
                    onChangeCustomMinutes = { selectedMinutes = it },
                    onChangeLabel = { if (it.length <= 60) sessionLabel = it },
                    onToggleStrict = { strictNoExit = it },
                    onSelectTheme = onSelectTheme,
                    onClearPendingLink = {
                        onClearPendingLink()
                        sessionLabel = ""
                    },
                    onEnterLockClick = {
                        if (strictNoExit) {
                            showStrictConfirm = true
                        } else if (!uiState.settings.hasPinConfigured) {
                            onOpenPinSetup()
                        } else {
                            onStartFocus(
                                selectedMinutes,
                                sessionLabel.trim().ifBlank { "Deep Focus" },
                                false,
                                uiState.pendingLinkedTaskId,
                                uiState.pendingLinkedTopicId
                            )
                        }
                    },
                    onOpenPinSetup = onOpenPinSetup,
                    onOpenShieldTab = onOpenShieldTab,
                    onOpenUpdateUrl = onOpenUpdateUrl
                )
            }
        }
    }

    if (showStrictConfirm) {
        StrictModeConfirmDialog(
            durationMinutes = selectedMinutes,
            onConfirm = {
                showStrictConfirm = false
                onStartFocus(
                    selectedMinutes,
                    sessionLabel.trim().ifBlank { "Deep Focus" },
                    true,
                    uiState.pendingLinkedTaskId,
                    uiState.pendingLinkedTopicId
                )
            },
            onDismiss = { showStrictConfirm = false }
        )
    }
}

@Composable
private fun FocusTimerHubContent(
    uiState: MonarchUiState,
    selectedMinutes: Int,
    isCustomSelected: Boolean,
    sessionLabel: String,
    strictNoExit: Boolean,
    onSelectPreset: (Int) -> Unit,
    onSelectCustom: () -> Unit,
    onChangeCustomMinutes: (Int) -> Unit,
    onChangeLabel: (String) -> Unit,
    onToggleStrict: (Boolean) -> Unit,
    onSelectTheme: (String) -> Unit,
    onClearPendingLink: () -> Unit,
    onEnterLockClick: () -> Unit,
    onOpenPinSetup: () -> Unit,
    onOpenShieldTab: () -> Unit,
    onOpenUpdateUrl: (String) -> Unit
) {
    val palette = LocalMonarchPalette.current

    val previewXp = remember(selectedMinutes, uiState.progress.currentStreak) {
        ProgressionEngine.computeSessionXp(
            durationMinutes = selectedMinutes,
            currentStreak = uiState.progress.currentStreak,
            status = SessionStatus.COMPLETED
        )
    }
    val previewRingFraction = remember(selectedMinutes) {
        (selectedMinutes.toFloat() / 60f).coerceIn(0.12f, 1f)
    }
    val previewTimeText = remember(selectedMinutes) {
        LockHelper.formatRemaining(selectedMinutes * 60_000L)
    }
    val linkedTopic = remember(uiState.planner.topics, uiState.pendingLinkedTopicId) {
        uiState.pendingLinkedTopicId?.let { id -> uiState.planner.topics.firstOrNull { it.id == id } }
    }
    val hasPendingLink = uiState.pendingLinkedTaskId != null || uiState.pendingLinkedTopicId != null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header: app identity, rank badge, shield shortcut
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Monarch Focus",
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${uiState.currentTheme.vibeTag} • v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted,
                    maxLines = 1
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RankBadge(rankStatus = uiState.rankStatus, compact = true)
                Surface(
                    shape = CircleShape,
                    color = if (uiState.isFocusGuardFullyReady) {
                        palette.success.copy(alpha = 0.14f)
                    } else {
                        palette.surfaceElevated
                    },
                    border = BorderStroke(
                        1.dp,
                        if (uiState.isFocusGuardFullyReady) palette.success.copy(alpha = 0.45f)
                        else palette.borderSubtle
                    ),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onOpenShieldTab)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = "Open Shield setup",
                        tint = if (uiState.isFocusGuardFullyReady) palette.success else palette.textMuted,
                        modifier = Modifier
                            .padding(8.dp)
                            .size(16.dp)
                    )
                }
            }
        }

        if (uiState.updateNotice != null) {
            Spacer(modifier = Modifier.height(10.dp))
            UpdateBanner(notice = uiState.updateNotice, onOpenUrl = onOpenUpdateUrl)
        }

        if (hasPendingLink) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = palette.primary.copy(alpha = 0.13f),
                border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.48f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = buildString {
                                if (uiState.pendingLinkedTaskId != null) {
                                    append("Task linked")
                                } else {
                                    append("Learning track")
                                }
                                if (linkedTopic != null) {
                                    append(" • ${linkedTopic.name}")
                                }
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onClearPendingLink, modifier = Modifier.size(28.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear link",
                            tint = palette.textMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Theme quick-switcher pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            uiState.allThemes.forEach { theme ->
                val isSelected = theme.id == uiState.currentTheme.id
                val swatch = remember(theme.primaryHex) {
                    parseHexColor(theme.primaryHex, palette.primary)
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isSelected) palette.primary.copy(alpha = 0.16f) else palette.surface,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) palette.primary.copy(alpha = 0.72f) else palette.borderSubtle
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onSelectTheme(theme.id) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(swatch)
                        )
                        Text(
                            text = theme.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isSelected) palette.textPrimary else palette.textMuted,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = palette.surface,
            border = BorderStroke(1.dp, palette.borderSubtle)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                XpProgressBar(rankStatus = uiState.rankStatus)
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        AuraTimerRing(
            progress = previewRingFraction,
            timeText = previewTimeText,
            subtitle = "+$previewXp XP • ${uiState.progress.currentStreak}D STREAK",
            ringSize = 236.dp,
            strokeWidth = 13.dp,
            animated = uiState.settings.animationsEnabled
        )

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PRESET_MINUTES.forEach { preset ->
                val active = !isCustomSelected && selectedMinutes == preset
                DurationChip(
                    label = "${preset}m",
                    selected = active,
                    onClick = { onSelectPreset(preset) },
                    modifier = Modifier.weight(1f)
                )
            }
            DurationChip(
                label = "Custom",
                selected = isCustomSelected,
                onClick = onSelectCustom,
                modifier = Modifier.weight(1.15f)
            )
        }

        AnimatedVisibility(visible = isCustomSelected) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                shape = RoundedCornerShape(16.dp),
                color = palette.surface,
                border = BorderStroke(1.dp, palette.borderSubtle)
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Custom Duration",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textMuted
                        )
                        Text(
                            text = "$selectedMinutes min",
                            style = MaterialTheme.typography.titleSmall.merge(TabularNumStyle),
                            color = palette.accent
                        )
                    }
                    Slider(
                        value = selectedMinutes.toFloat(),
                        onValueChange = { onChangeCustomMinutes(it.roundToInt().coerceIn(1, 240)) },
                        valueRange = 1f..240f,
                        colors = SliderDefaults.colors(
                            thumbColor = palette.accent,
                            activeTrackColor = palette.primary,
                            inactiveTrackColor = palette.surfaceElevated
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("1m", style = MaterialTheme.typography.labelSmall.merge(TabularNumStyle), color = palette.textMuted)
                        Text("240m (4h)", style = MaterialTheme.typography.labelSmall.merge(TabularNumStyle), color = palette.textMuted)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = sessionLabel,
            onValueChange = onChangeLabel,
            label = { Text("Session label (optional)") },
            placeholder = { Text("Deep Study, Exam Prep, Coding Sprint…", color = palette.textMuted.copy(alpha = 0.6f)) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = null,
                    tint = palette.textMuted,
                    modifier = Modifier.size(18.dp)
                )
            },
            singleLine = true,
            colors = monarchTextFieldColors(palette),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Readiness status pills
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusPill(
                label = if (uiState.isFocusGuardFullyReady) "Guard Active" else "Basic Pinning",
                active = uiState.isFocusGuardFullyReady,
                activeColor = palette.success,
                onClick = onOpenShieldTab
            )
            StatusPill(
                label = when {
                    uiState.settings.autoDndEnabled && uiState.isDndGranted -> "DND Calls-Only"
                    uiState.settings.autoDndEnabled -> "DND Needs Access"
                    else -> "DND Off"
                },
                active = uiState.settings.autoDndEnabled && uiState.isDndGranted,
                activeColor = palette.accent,
                onClick = onOpenShieldTab
            )
            StatusPill(
                label = if (uiState.settings.hasPinConfigured) "PIN Ready" else "Set PIN",
                active = uiState.settings.hasPinConfigured,
                activeColor = palette.success,
                onClick = onOpenPinSetup
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Strict Lock (No Early Stop) toggle card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = if (strictNoExit) palette.warning.copy(alpha = 0.11f) else palette.surface,
            border = BorderStroke(
                1.dp,
                if (strictNoExit) palette.warning.copy(alpha = 0.55f) else palette.borderSubtle
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GppGood,
                        contentDescription = null,
                        tint = if (strictNoExit) palette.warning else palette.textMuted,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Strict Lock · Calls Only",
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.textPrimary
                        )
                        Text(
                            text = if (strictNoExit) {
                                "Hides early exit until 00:00 (calls & 112 allowed)"
                            } else {
                                "Optional: remove emergency exit until timer finishes"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textMuted
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = strictNoExit,
                    onCheckedChange = onToggleStrict,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFF0A0704),
                        checkedTrackColor = palette.warning,
                        uncheckedThumbColor = palette.textMuted,
                        uncheckedTrackColor = palette.surfaceElevated
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Enter Focus Lock CTA
        Button(
            onClick = onEnterLockClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (strictNoExit) palette.warning else palette.primary,
                contentColor = if (strictNoExit) Color(0xFF0A0704) else palette.onPrimary
            )
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = when {
                    strictNoExit -> "Seal Strict Focus Lock"
                    uiState.settings.hasPinConfigured -> "Enter Focus Lock"
                    else -> "Set Exit PIN to Start"
                },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.3.sp
            )
        }

        if (!strictNoExit && !uiState.settings.hasPinConfigured) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenPinSetup),
                shape = RoundedCornerShape(12.dp),
                color = palette.warning.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, palette.warning.copy(alpha = 0.32f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = palette.warning,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Configure your local Emergency Exit PIN first so you can safely unlock standard sessions early.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textPrimary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))
    }
}

@Composable
private fun DurationChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMonarchPalette.current
    Surface(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) palette.primary.copy(alpha = 0.18f) else palette.surface,
        border = BorderStroke(
            1.dp,
            if (selected) palette.primary.copy(alpha = 0.78f) else palette.borderSubtle
        )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.merge(TabularNumStyle),
                color = if (selected) palette.accent else palette.textMuted,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}
