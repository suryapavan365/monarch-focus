package com.monarchfocus.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.monarchfocus.app.core.model.ActiveSessionState
import com.monarchfocus.app.core.model.RankStatus
import com.monarchfocus.app.core.planner.PlannerEngine
import com.monarchfocus.app.core.theme.ThemeSpec
import com.monarchfocus.app.lock.LockHelper
import com.monarchfocus.app.ui.components.AuraTimerRing
import com.monarchfocus.app.ui.components.HoldToExitButton
import com.monarchfocus.app.ui.components.LockSealIntroOverlay
import com.monarchfocus.app.ui.components.PinVerifyDialog
import com.monarchfocus.app.ui.components.RankBadge
import com.monarchfocus.app.ui.components.RankUpBurstCanvas
import com.monarchfocus.app.ui.components.XpProgressBar
import com.monarchfocus.app.ui.components.monarchTextFieldColors
import com.monarchfocus.app.ui.theme.LocalMonarchPalette
import com.monarchfocus.app.ui.theme.TabularNumStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * Immutable summary displayed inside the v2.0 session completion overlay.
 */
data class SessionCompletionSummary(
    val sessionId: String = "",
    val sessionLabel: String = "Deep Focus",
    val durationMinutes: Int,
    val xpAwarded: Int,
    val updatedRank: RankStatus,
    val previousRankTitle: String,
    val rankedUp: Boolean,
    val currentStreak: Int,
    val linkedTaskId: String? = null,
    val linkedTaskTitle: String? = null,
    val linkedTaskDone: Boolean = false,
    val linkedTopicId: String? = null,
    val linkedTopicName: String? = null,
    val takeawaySaved: Boolean = false
)

/**
 * Fullscreen OLED lock screen HUD with Lock-In seal animation, breathing AuraTimerRing,
 * rotating quotes, always-accessible Phone Dialer & 112 Emergency buttons,
 * Strict Lock (hides early exit until 00:00) vs standard 10s Hold + PIN exit,
 * and Rank-Up celebration + post-session task/takeaway actions.
 */
@Composable
fun LockScreenUi(
    session: ActiveSessionState?,
    theme: ThemeSpec,
    quotes: List<String>,
    remainingMs: Long,
    isFocusGuardActive: Boolean,
    animationsEnabled: Boolean,
    completionSummary: SessionCompletionSummary?,
    onOpenPhoneDialer: () -> Unit,
    onOpenEmergencyDialer: () -> Unit,
    onVerifyPin: suspend (String) -> Boolean,
    onEmergencyAbandonConfirmed: () -> Unit,
    onMarkLinkedTaskDone: (String) -> Unit,
    onSaveLearningTakeaway: (topicId: String, title: String, takeaway: String, sessionId: String) -> Unit,
    onReturnToHub: () -> Unit
) {
    val palette = LocalMonarchPalette.current
    var showPinDialog by remember { mutableStateOf(false) }
    var showSealIntro by remember(session?.sessionId) {
        mutableStateOf(animationsEnabled && session != null && completionSummary == null)
    }

    // Block system Back navigation during active lock
    BackHandler(enabled = completionSummary == null) { /* Intentionally blocked while locked. */ }
    BackHandler(enabled = completionSummary != null) { onReturnToHub() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to palette.bg,
                        0.45f to palette.surface.copy(alpha = 0.65f),
                        1.0f to palette.bg
                    )
                )
            )
            .safeDrawingPadding()
    ) {
        if (completionSummary != null) {
            if (completionSummary.rankedUp && animationsEnabled) {
                RankUpBurstCanvas()
            }
            SessionCompleteOverlay(
                summary = completionSummary,
                onMarkLinkedTaskDone = onMarkLinkedTaskDone,
                onSaveLearningTakeaway = onSaveLearningTakeaway,
                onReturnToHub = onReturnToHub
            )
        } else if (session != null) {
            val totalDurationMs = (session.durationMinutes * 60_000L).coerceAtLeast(1_000L)
            val progressFraction = (remainingMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
            val countdownText = LockHelper.formatRemaining(remainingMs)
            val effectiveQuotes = remember(quotes, theme.quotes) {
                (theme.quotes + quotes).distinct().ifEmpty {
                    listOf("Hold the line until the clock reaches zero.")
                }
            }
            var quoteIndex by remember(session.sessionId) { mutableIntStateOf(0) }

            LaunchedEffect(session.sessionId, effectiveQuotes.size) {
                if (effectiveQuotes.size <= 1) return@LaunchedEffect
                while (isActive) {
                    delay(18_000L)
                    quoteIndex = (quoteIndex + 1) % effectiveQuotes.size
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 22.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top section: theme badge + session label + guard / strict indicator
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = palette.primary.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.40f))
                    ) {
                        Text(
                            text = theme.name.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.accent,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }

                    Text(
                        text = session.label.ifBlank { "Deep Focus" },
                        style = MaterialTheme.typography.headlineSmall,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = palette.surfaceElevated.copy(alpha = 0.72f),
                            border = BorderStroke(
                                1.dp,
                                if (isFocusGuardActive) palette.success.copy(alpha = 0.42f) else palette.borderSubtle
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = if (isFocusGuardActive) palette.success else palette.textMuted,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (isFocusGuardActive) "Focus Guard Active" else "Screen Pinning Mode",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isFocusGuardActive) palette.textPrimary else palette.textMuted
                                )
                            }
                        }

                        if (session.strictNoExit) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = palette.warning.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, palette.warning.copy(alpha = 0.55f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.GppGood,
                                        contentDescription = null,
                                        tint = palette.warning,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "STRICT",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.warning,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                // Center section: huge OLED AuraTimerRing + rotating quote
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(22.dp)
                ) {
                    AuraTimerRing(
                        progress = progressFraction,
                        timeText = countdownText,
                        subtitle = "${session.durationMinutes} MIN SESSION",
                        ringSize = 296.dp,
                        strokeWidth = 15.dp,
                        timeTextStyle = MaterialTheme.typography.displayLarge.copy(
                            fontSize = if (countdownText.length > 5) 44.sp else 58.sp,
                            lineHeight = 62.sp
                        ),
                        animated = animationsEnabled
                    )

                    AnimatedContent(
                        targetState = effectiveQuotes[quoteIndex % effectiveQuotes.size],
                        transitionSpec = {
                            if (animationsEnabled) {
                                fadeIn(tween(500)) togetherWith fadeOut(tween(500))
                            } else {
                                fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                            }
                        },
                        label = "lockQuoteRotation"
                    ) { quote ->
                        Text(
                            text = "“$quote”",
                            style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                            color = palette.textMuted,
                            textAlign = TextAlign.Center,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp)
                        )
                    }
                }

                // Bottom section: Phone Dialer + 112 Emergency + Strict Sealed Pill OR 10s Hold-to-Exit
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onOpenPhoneDialer,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, palette.borderSubtle),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = palette.surface.copy(alpha = 0.85f),
                                contentColor = palette.textPrimary
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Call,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Phone Dialer", maxLines = 1, fontWeight = FontWeight.SemiBold)
                        }

                        OutlinedButton(
                            onClick = onOpenEmergencyDialer,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, palette.warning.copy(alpha = 0.55f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = palette.warning.copy(alpha = 0.12f),
                                contentColor = palette.textPrimary
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = palette.warning,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${LockHelper.EMERGENCY_NUMBER} Emergency",
                                maxLines = 1,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (session.strictNoExit) {
                        // Strict Lock hides early exit completely until timer reaches 00:00
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp),
                            shape = RoundedCornerShape(16.dp),
                            color = palette.warning.copy(alpha = 0.11f),
                            border = BorderStroke(1.dp, palette.warning.copy(alpha = 0.50f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GppGood,
                                    contentDescription = null,
                                    tint = palette.warning,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "STRICT LOCK · Calls & ${LockHelper.EMERGENCY_NUMBER} Only",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = palette.warning,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } else {
                        HoldToExitButton(
                            onCompleted = { showPinDialog = true },
                            holdDurationMs = 10_000L,
                            label = "Hold 10s for Emergency Exit"
                        )
                    }
                }
            }
        }

        if (showSealIntro && session != null && completionSummary == null) {
            LockSealIntroOverlay(
                onFinished = { showSealIntro = false }
            )
        }
    }

    if (showPinDialog && completionSummary == null && session?.strictNoExit != true) {
        PinVerifyDialog(
            onVerify = onVerifyPin,
            onSuccess = {
                showPinDialog = false
                onEmergencyAbandonConfirmed()
            },
            onDismiss = { showPinDialog = false }
        )
    }
}

@Composable
private fun SessionCompleteOverlay(
    summary: SessionCompletionSummary,
    onMarkLinkedTaskDone: (String) -> Unit,
    onSaveLearningTakeaway: (topicId: String, title: String, takeaway: String, sessionId: String) -> Unit,
    onReturnToHub: () -> Unit
) {
    val palette = LocalMonarchPalette.current
    var takeawayInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(26.dp),
            color = palette.surface.copy(alpha = 0.96f),
            border = BorderStroke(1.dp, palette.success.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = CircleShape,
                    color = palette.success.copy(alpha = 0.15f),
                    border = BorderStroke(1.dp, palette.success.copy(alpha = 0.45f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = palette.success,
                        modifier = Modifier
                            .padding(12.dp)
                            .size(38.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "SESSION COMPLETE",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.success,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${summary.durationMinutes} min locked",
                    style = MaterialTheme.typography.headlineMedium.merge(TabularNumStyle),
                    color = palette.textPrimary
                )

                Spacer(modifier = Modifier.height(14.dp))

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = palette.primary.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.48f))
                ) {
                    Text(
                        text = "+${summary.xpAwarded} XP AWARDED",
                        style = MaterialTheme.typography.titleSmall.merge(TabularNumStyle),
                        color = palette.accent,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }

                if (summary.rankedUp) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = palette.warning.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, palette.warning.copy(alpha = 0.48f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = palette.warning,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "RANK UP! ${summary.previousRankTitle} → ${summary.updatedRank.title}",
                                style = MaterialTheme.typography.labelLarge,
                                color = palette.textPrimary,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RankBadge(rankStatus = summary.updatedRank)
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = palette.warning.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, palette.warning.copy(alpha = 0.42f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocalFireDepartment,
                                contentDescription = null,
                                tint = palette.warning,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "${summary.currentStreak}d streak",
                                style = MaterialTheme.typography.labelMedium.merge(TabularNumStyle),
                                color = palette.textPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                XpProgressBar(rankStatus = summary.updatedRank)

                // Linked task one-tap completion
                if (!summary.linkedTaskId.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    if (summary.linkedTaskDone) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = palette.success.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, palette.success.copy(alpha = 0.42f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = palette.success, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Task marked complete", style = MaterialTheme.typography.labelMedium, color = palette.success)
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onMarkLinkedTaskDone(summary.linkedTaskId) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, palette.success.copy(alpha = 0.55f))
                        ) {
                            Icon(Icons.Rounded.TaskAlt, contentDescription = null, tint = palette.success, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Mark Task Done (+${PlannerEngine.TASK_COMPLETE_XP} XP)",
                                color = palette.success,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Linked learning topic quick takeaway capture
                if (!summary.linkedTopicId.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    if (summary.takeawaySaved) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = palette.primary.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.42f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Rounded.School, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Saved takeaway for Day 1 review", style = MaterialTheme.typography.labelMedium, color = palette.accent)
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = takeawayInput,
                                onValueChange = { if (it.length <= 240) takeawayInput = it },
                                label = {
                                    Text("Save Learning Takeaway (${summary.linkedTopicName ?: "Track"})")
                                },
                                placeholder = { Text("One crisp line to review tomorrow…") },
                                singleLine = true,
                                colors = monarchTextFieldColors(palette),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedButton(
                                onClick = {
                                    val cleaned = takeawayInput.trim()
                                    if (cleaned.isNotEmpty()) {
                                        onSaveLearningTakeaway(
                                            summary.linkedTopicId,
                                            summary.sessionLabel.ifBlank { summary.linkedTopicName ?: "Session Note" },
                                            cleaned,
                                            summary.sessionId
                                        )
                                    }
                                },
                                enabled = takeawayInput.isNotBlank(),
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.50f))
                            ) {
                                Text("Save to Review Queue", color = palette.accent, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Button(
                    onClick = onReturnToHub,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.primary,
                        contentColor = palette.onPrimary
                    )
                ) {
                    Text(
                        text = "Return to Hub",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.onPrimary
                    )
                }
            }
        }
    }
}
