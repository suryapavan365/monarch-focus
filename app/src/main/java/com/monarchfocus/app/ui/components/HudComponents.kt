package com.monarchfocus.app.ui.components

import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.monarchfocus.app.core.model.DailyQuest
import com.monarchfocus.app.core.model.RankStatus
import com.monarchfocus.app.core.remote.RemoteConfigValidator
import com.monarchfocus.app.core.remote.UpdateNotice
import com.monarchfocus.app.core.security.PinHasher
import com.monarchfocus.app.lock.LockHelper
import com.monarchfocus.app.ui.theme.LocalMonarchPalette
import com.monarchfocus.app.ui.theme.TabularNumStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * OLED Canvas-drawn countdown ring with radial aura glow, outer tick marks,
 * smooth SweepGradient progress arc, glowing head orb, and centered tabular numerals.
 */
@Composable
fun AuraTimerRing(
    progress: Float,
    timeText: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    ringSize: Dp = 264.dp,
    strokeWidth: Dp = 14.dp,
    timeTextStyle: TextStyle = MaterialTheme.typography.displayLarge,
    animated: Boolean = true
) {
    val palette = LocalMonarchPalette.current
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = if (animated) 220 else 0, easing = FastOutSlowInEasing),
        label = "auraRingProgress"
    )
    val glowPulse = if (animated) {
        val infiniteTransition = rememberInfiniteTransition(label = "auraGlowPulse")
        val value by infiniteTransition.animateFloat(
            initialValue = 0.86f,
            targetValue = 1.14f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2_800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "auraBreath"
        )
        value
    } else {
        1f
    }

    Box(
        modifier = modifier.size(ringSize),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val canvasSize = size.minDimension
            val center = Offset(size.width / 2f, size.height / 2f)
            val strokePx = strokeWidth.toPx()
            val tickOuterRadius = canvasSize / 2f - 4.dp.toPx()
            val ringRadius = canvasSize / 2f - 22.dp.toPx() - strokePx / 2f
            val arcTopLeft = Offset(center.x - ringRadius, center.y - ringRadius)
            val arcSize = Size(ringRadius * 2f, ringRadius * 2f)

            // Subtle breathing ambient radial aura
            val auraAlphaScale = (if (animated) glowPulse else 1f).coerceIn(0.8f, 1.2f)
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to palette.primary.copy(alpha = (0.19f * auraAlphaScale).coerceAtMost(0.28f)),
                        0.48f to palette.secondary.copy(alpha = (0.11f * auraAlphaScale).coerceAtMost(0.18f)),
                        0.78f to palette.primary.copy(alpha = 0.03f),
                        1.0f to Color.Transparent
                    ),
                    center = center,
                    radius = (canvasSize * 0.50f * (if (animated) 0.96f + (glowPulse - 0.86f) * 0.14f else 1f))
                ),
                radius = canvasSize * 0.50f,
                center = center
            )

            // Subtle outer dashed tick marks
            val totalTicks = 60
            for (i in 0 until totalTicks) {
                val isMajor = i % 5 == 0
                val angleRad = (i * (360.0 / totalTicks) - 90.0) * (PI / 180.0)
                val innerR = tickOuterRadius - if (isMajor) 9.dp.toPx() else 5.dp.toPx()
                val start = Offset(
                    x = center.x + (cos(angleRad) * innerR).toFloat(),
                    y = center.y + (sin(angleRad) * innerR).toFloat()
                )
                val end = Offset(
                    x = center.x + (cos(angleRad) * tickOuterRadius).toFloat(),
                    y = center.y + (sin(angleRad) * tickOuterRadius).toFloat()
                )
                val fraction = i.toFloat() / totalTicks.toFloat()
                val tickColor = if (fraction <= animatedProgress && animatedProgress > 0f) {
                    if (isMajor) palette.accent.copy(alpha = 0.72f) else palette.primary.copy(alpha = 0.42f)
                } else {
                    palette.textMuted.copy(alpha = if (isMajor) 0.26f else 0.12f)
                }
                drawLine(
                    color = tickColor,
                    start = start,
                    end = end,
                    strokeWidth = if (isMajor) 2.dp.toPx() else 1.2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Inner hairline ring border for architectural depth
            drawCircle(
                color = palette.textPrimary.copy(alpha = 0.05f),
                radius = ringRadius - strokePx * 0.85f,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )

            // Background track ring
            drawCircle(
                color = palette.surfaceElevated.copy(alpha = 0.92f),
                radius = ringRadius,
                center = center,
                style = Stroke(width = strokePx)
            )

            // Progress arc rotated so sweep gradient starts smoothly at 12 o'clock
            if (animatedProgress > 0.002f) {
                val sweepDegrees = (animatedProgress * 360f).coerceAtMost(360f)
                val sweepBrush = Brush.sweepGradient(
                    colorStops = arrayOf(
                        0.0f to palette.secondary,
                        0.38f to palette.primary,
                        0.82f to palette.accent,
                        1.0f to palette.secondary
                    ),
                    center = center
                )

                rotate(degrees = -90f, pivot = center) {
                    // Soft glow under-stroke
                    drawArc(
                        brush = sweepBrush,
                        startAngle = 0f,
                        sweepAngle = sweepDegrees,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        alpha = 0.24f,
                        style = Stroke(width = strokePx * 1.9f, cap = StrokeCap.Round)
                    )
                    // Crisp foreground arc
                    drawArc(
                        brush = sweepBrush,
                        startAngle = 0f,
                        sweepAngle = sweepDegrees,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }

                // Glowing head orb positioned at the leading arc tip
                val tipAngleRad = (-90.0 + sweepDegrees) * (PI / 180.0)
                val orbCenter = Offset(
                    x = center.x + (cos(tipAngleRad) * ringRadius).toFloat(),
                    y = center.y + (sin(tipAngleRad) * ringRadius).toFloat()
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            palette.accent.copy(alpha = 0.85f),
                            palette.primary.copy(alpha = 0.35f),
                            Color.Transparent
                        ),
                        center = orbCenter,
                        radius = strokePx * 1.45f
                    ),
                    radius = strokePx * 1.45f,
                    center = orbCenter
                )
                drawCircle(
                    color = palette.textPrimary,
                    radius = strokePx * 0.36f,
                    center = orbCenter
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 28.dp)
        ) {
            Text(
                text = timeText,
                style = timeTextStyle.merge(TabularNumStyle),
                color = palette.textPrimary,
                maxLines = 1
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.merge(TabularNumStyle),
                    color = palette.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    letterSpacing = 1.2.sp
                )
            }
        }
    }
}

/**
 * Compact rank emblem badge displaying the active theme's rank title and tier index.
 */
@Composable
fun RankBadge(
    rankStatus: RankStatus,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val palette = LocalMonarchPalette.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = palette.primary.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.42f))
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 10.dp else 12.dp,
                vertical = if (compact) 4.dp else 6.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.MilitaryTech,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(if (compact) 14.dp else 16.dp)
            )
            Text(
                text = rankStatus.title,
                style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                color = palette.textPrimary,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            if (!compact) {
                Text(
                    text = if (rankStatus.isMaxRank) "MAX" else "LV.${rankStatus.levelIndex + 1}",
                    style = MaterialTheme.typography.labelSmall.merge(TabularNumStyle),
                    color = palette.accent,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Animated XP progress bar toward the next rank threshold.
 */
@Composable
fun XpProgressBar(
    rankStatus: RankStatus,
    modifier: Modifier = Modifier,
    showHeader: Boolean = true
) {
    val palette = LocalMonarchPalette.current
    val numberFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }
    val fillFraction by animateFloatAsState(
        targetValue = rankStatus.progressFraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "xpBarProgress"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        if (showHeader) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = rankStatus.title.uppercase(Locale.US),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp
                )
                Text(
                    text = if (rankStatus.isMaxRank) {
                        "${numberFmt.format(rankStatus.currentXp)} XP • MAX"
                    } else {
                        "${numberFmt.format(rankStatus.currentXp)} / ${numberFmt.format(rankStatus.nextThreshold)} XP"
                    },
                    style = MaterialTheme.typography.labelMedium.merge(TabularNumStyle),
                    color = palette.textPrimary
                )
            }
            Spacer(modifier = Modifier.height(7.dp))
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(palette.surfaceElevated)
        ) {
            if (fillFraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fillFraction.coerceAtLeast(0.03f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(palette.secondary, palette.primary, palette.accent)
                            )
                        )
                )
            }
        }
    }
}

/**
 * Daily quest progress card with linear fill, reward XP pill, and completion badge.
 */
@Composable
fun QuestCard(
    quest: DailyQuest,
    modifier: Modifier = Modifier
) {
    val palette = LocalMonarchPalette.current
    val ratio = if (quest.targetValue <= 0) {
        0f
    } else {
        (quest.currentValue.toFloat() / quest.targetValue.toFloat()).coerceIn(0f, 1f)
    }
    val animatedRatio by animateFloatAsState(
        targetValue = ratio,
        animationSpec = tween(durationMillis = 360),
        label = "questProgress"
    )
    val borderColor = if (quest.completed) {
        palette.success.copy(alpha = 0.50f)
    } else {
        palette.borderSubtle
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = palette.surface,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (quest.completed) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Completed",
                                tint = palette.success,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = quest.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.textPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = quest.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (quest.completed) {
                        palette.success.copy(alpha = 0.16f)
                    } else {
                        palette.primary.copy(alpha = 0.14f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (quest.completed) palette.success.copy(alpha = 0.45f)
                        else palette.primary.copy(alpha = 0.35f)
                    )
                ) {
                    Text(
                        text = if (quest.completed) "CLAIMED +${quest.rewardXp}" else "+${quest.rewardXp} XP",
                        style = MaterialTheme.typography.labelSmall.merge(TabularNumStyle),
                        color = if (quest.completed) palette.success else palette.accent,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.surfaceElevated)
                ) {
                    if (animatedRatio > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(animatedRatio.coerceAtLeast(0.03f))
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (quest.completed) palette.success else palette.primary
                                )
                        )
                    }
                }
                Text(
                    text = "${quest.currentValue}/${quest.targetValue}",
                    style = MaterialTheme.typography.labelMedium.merge(TabularNumStyle),
                    color = if (quest.completed) palette.success else palette.textMuted
                )
            }
        }
    }
}

/**
 * High-contrast OLED metric tile for stats dashboards.
 */
@Composable
fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    helper: String? = null,
    accentColor: Color = LocalMonarchPalette.current.primary
) {
    val palette = LocalMonarchPalette.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = palette.surface,
        border = BorderStroke(1.dp, palette.borderSubtle)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
                Text(
                    text = label.uppercase(Locale.US),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted,
                    letterSpacing = 0.8.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium.merge(TabularNumStyle),
                color = palette.textPrimary,
                maxLines = 1
            )
            if (!helper.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = helper,
                    style = MaterialTheme.typography.bodySmall.merge(TabularNumStyle),
                    color = palette.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Compact status indicator pill with optional click callback.
 */
@Composable
fun StatusPill(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    activeColor: Color = LocalMonarchPalette.current.success,
    onClick: (() -> Unit)? = null
) {
    val palette = LocalMonarchPalette.current
    val dotColor = if (active) activeColor else palette.textMuted
    val bgColor = if (active) activeColor.copy(alpha = 0.13f) else palette.surfaceElevated
    val borderColor = if (active) activeColor.copy(alpha = 0.42f) else palette.borderSubtle

    val clickableModifier = if (onClick != null) {
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
    } else {
        Modifier
    }

    Surface(
        modifier = modifier.then(clickableModifier),
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) palette.textPrimary else palette.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Deliberate 10-second continuous press-and-hold emergency exit control.
 * Animates smoothly from 0% to 100%, pulses haptic feedback once per elapsed second,
 * snaps back cleanly on early release or cancel, and calls [onCompleted] at 10s.
 */
@Composable
fun HoldToExitButton(
    onCompleted: () -> Unit,
    modifier: Modifier = Modifier,
    holdDurationMs: Long = 10_000L,
    enabled: Boolean = true,
    label: String = "Hold 10s for Emergency Exit"
) {
    val palette = LocalMonarchPalette.current
    val haptic = LocalHapticFeedback.current
    val currentOnCompleted by rememberUpdatedState(onCompleted)

    var isHolding by remember { mutableStateOf(false) }
    var remainingSeconds by remember { mutableIntStateOf((holdDurationMs / 1000L).toInt()) }
    val fillAnim = remember { Animatable(0f) }

    LaunchedEffect(isHolding, enabled, holdDurationMs) {
        if (isHolding && enabled) {
            val safeDuration = holdDurationMs.coerceAtLeast(1_000L)
            val startElapsed = SystemClock.elapsedRealtime()
            var lastTickSecond = 0
            val totalSeconds = (safeDuration / 1000L).toInt()
            remainingSeconds = totalSeconds
            while (isActive) {
                val elapsed = SystemClock.elapsedRealtime() - startElapsed
                val fraction = (elapsed.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
                fillAnim.snapTo(fraction)

                val elapsedSec = (elapsed / 1000L).toInt()
                val leftSec = ceil(((safeDuration - elapsed).coerceAtLeast(0L)) / 1000.0).toInt()
                remainingSeconds = leftSec

                if (elapsedSec > lastTickSecond && elapsed < safeDuration) {
                    lastTickSecond = elapsedSec
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }

                if (elapsed >= safeDuration) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    isHolding = false
                    fillAnim.snapTo(0f)
                    remainingSeconds = totalSeconds
                    currentOnCompleted()
                    break
                }
                delay(16L)
            }
        } else {
            remainingSeconds = (holdDurationMs / 1000L).toInt()
            fillAnim.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
            )
        }
    }

    val borderColor by animateColorAsState(
        targetValue = if (isHolding) palette.danger.copy(alpha = 0.85f) else palette.danger.copy(alpha = 0.36f),
        label = "holdBorder"
    )
    val fillAlpha = fillAnim.value

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(palette.surface.copy(alpha = 0.90f))
            .border(1.dp, borderColor, RoundedCornerShape(16.dp))
            .pointerInput(enabled, holdDurationMs) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    isHolding = true
                    try {
                        do {
                            val event = awaitPointerEvent()
                        } while (event.changes.any { it.pressed })
                    } finally {
                        isHolding = false
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // Linear fill progress sweep from left to right
        if (fillAlpha > 0f) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxWidth(fillAlpha)
                    .fillMaxHeight()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                palette.danger.copy(alpha = 0.28f),
                                palette.danger.copy(alpha = 0.52f)
                            )
                        )
                    )
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 16.dp)
        ) {
            Box(
                modifier = Modifier.size(22.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = 2.4.dp.toPx()
                    drawCircle(
                        color = palette.danger.copy(alpha = 0.25f),
                        style = Stroke(width = stroke)
                    )
                    if (fillAlpha > 0f) {
                        drawArc(
                            color = palette.danger,
                            startAngle = -90f,
                            sweepAngle = fillAlpha * 360f,
                            useCenter = false,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = if (isHolding) palette.textPrimary else palette.danger,
                    modifier = Modifier.size(12.dp)
                )
            }

            Text(
                text = if (isHolding) {
                    "Keep holding… ${remainingSeconds}s"
                } else {
                    label
                },
                style = MaterialTheme.typography.labelLarge.merge(TabularNumStyle),
                color = if (isHolding) palette.textPrimary else palette.danger.copy(alpha = 0.92f),
                maxLines = 1
            )
        }
    }
}

/**
 * Masked PIN verification dialog for emergency unlock. Shakes on wrong PIN and never
 * reveals any stored credential or hash details.
 */
@Composable
fun PinVerifyDialog(
    onVerify: suspend (String) -> Boolean,
    onSuccess: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalMonarchPalette.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    var pinInput by remember { mutableStateOf("") }
    var showPin by remember { mutableStateOf(false) }
    var isVerifying by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    val shakeOffset = remember { Animatable(0f) }

    fun submit() {
        if (isVerifying) return
        if (!PinHasher.isValidPinInput(pinInput)) {
            errorText = "Enter your ${PinHasher.MIN_PIN_LENGTH}–${PinHasher.MAX_PIN_LENGTH} character exit PIN."
            scope.launch {
                triggerShake(shakeOffset)
            }
            return
        }
        isVerifying = true
        errorText = null
        scope.launch {
            val matched = try {
                onVerify(pinInput)
            } catch (_: Exception) {
                false
            }
            isVerifying = false
            if (matched) {
                pinInput = ""
                onSuccess()
            } else {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                pinInput = ""
                errorText = "Incorrect PIN. Try again."
                triggerShake(shakeOffset)
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!isVerifying) onDismiss() },
        properties = DialogProperties(dismissOnClickOutside = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(shakeOffset.value.roundToInt(), 0) },
            shape = RoundedCornerShape(22.dp),
            color = palette.surface,
            border = BorderStroke(1.dp, palette.borderSubtle)
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = palette.danger.copy(alpha = 0.14f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = palette.danger,
                            modifier = Modifier
                                .padding(8.dp)
                                .size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Emergency Exit",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary
                        )
                        Text(
                            text = "Ending early resets your current streak.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textMuted
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                OutlinedTextField(
                    value = pinInput,
                    onValueChange = {
                        if (it.length <= PinHasher.MAX_PIN_LENGTH) {
                            pinInput = it
                            errorText = null
                        }
                    },
                    label = { Text("Exit PIN or passphrase") },
                    singleLine = true,
                    enabled = !isVerifying,
                    visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    trailingIcon = {
                        IconButton(onClick = { showPin = !showPin }) {
                            Icon(
                                imageVector = if (showPin) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showPin) "Hide PIN" else "Show PIN",
                                tint = palette.textMuted
                            )
                        }
                    },
                    isError = errorText != null,
                    colors = monarchTextFieldColors(palette),
                    modifier = Modifier.fillMaxWidth()
                )

                if (errorText != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = palette.danger,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = errorText ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.danger
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !isVerifying,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, palette.borderSubtle)
                    ) {
                        Text("Cancel", color = palette.textPrimary)
                    }
                    Button(
                        onClick = { submit() },
                        enabled = !isVerifying,
                        modifier = Modifier.weight(1.2f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.danger,
                            contentColor = Color.White
                        )
                    ) {
                        if (isVerifying) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                        } else {
                            Text("Unlock & Abandon", maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

private suspend fun triggerShake(animatable: Animatable<Float, *>) {
    val offsets = listOf(-14f, 14f, -10f, 10f, -5f, 5f, 0f)
    for (target in offsets) {
        animatable.animateTo(target, animationSpec = tween(durationMillis = 36))
    }
}

/**
 * Dialog to create or update the local 4–24 character emergency exit PIN/passphrase.
 */
@Composable
fun PinSetupDialog(
    isUpdatingExisting: Boolean,
    onSavePin: suspend (String) -> Boolean,
    onDismiss: () -> Unit,
    onSaved: () -> Unit = {}
) {
    val palette = LocalMonarchPalette.current
    val scope = rememberCoroutineScope()

    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var showPin by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    fun save() {
        if (isSaving) return
        when {
            !PinHasher.isValidPinInput(newPin) -> {
                errorText = "PIN must be ${PinHasher.MIN_PIN_LENGTH}–${PinHasher.MAX_PIN_LENGTH} characters (trimmed)."
            }
            newPin.trim() != confirmPin.trim() -> {
                errorText = "Entries do not match. Please re-enter."
            }
            else -> {
                isSaving = true
                errorText = null
                scope.launch {
                    val saved = onSavePin(newPin.trim())
                    isSaving = false
                    if (saved) {
                        newPin = ""
                        confirmPin = ""
                        onSaved()
                        onDismiss()
                    } else {
                        errorText = "Could not save PIN. Check the length and try again."
                    }
                }
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(dismissOnClickOutside = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = palette.surface,
            border = BorderStroke(1.dp, palette.borderSubtle)
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Text(
                    text = if (isUpdatingExisting) "Change Emergency Exit PIN" else "Set Emergency Exit PIN",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Stored locally using salted SHA-256 hashing. Required after the 10-second hold to leave an active session early.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted
                )

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = newPin,
                    onValueChange = {
                        if (it.length <= PinHasher.MAX_PIN_LENGTH) {
                            newPin = it
                            errorText = null
                        }
                    },
                    label = { Text("New PIN or passphrase (${PinHasher.MIN_PIN_LENGTH}–${PinHasher.MAX_PIN_LENGTH})") },
                    singleLine = true,
                    enabled = !isSaving,
                    visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Next
                    ),
                    trailingIcon = {
                        IconButton(onClick = { showPin = !showPin }) {
                            Icon(
                                imageVector = if (showPin) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showPin) "Hide PIN" else "Show PIN",
                                tint = palette.textMuted
                            )
                        }
                    },
                    colors = monarchTextFieldColors(palette),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = {
                        if (it.length <= PinHasher.MAX_PIN_LENGTH) {
                            confirmPin = it
                            errorText = null
                        }
                    },
                    label = { Text("Confirm PIN or passphrase") },
                    singleLine = true,
                    enabled = !isSaving,
                    visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                    isError = errorText != null,
                    colors = monarchTextFieldColors(palette),
                    modifier = Modifier.fillMaxWidth()
                )

                if (errorText != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = errorText ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.danger
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !isSaving,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, palette.borderSubtle)
                    ) {
                        Text("Cancel", color = palette.textPrimary)
                    }
                    Button(
                        onClick = { save() },
                        enabled = !isSaving,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.primary,
                            contentColor = palette.onPrimary
                        )
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = palette.onPrimary
                            )
                        } else {
                            Text("Save PIN")
                        }
                    }
                }
            }
        }
    }
}

/**
 * Standalone Google-Play-compliant prominent in-app disclosure for AccessibilityService usage.
 * Must be shown and affirmatively accepted before directing users to Android Accessibility Settings.
 */
@Composable
fun AccessibilityDisclosureDialog(
    onAgreeAndOpenSettings: () -> Unit,
    onDeclineBasicPinning: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalMonarchPalette.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 28.dp)
                .heightIn(max = 680.dp),
            shape = RoundedCornerShape(24.dp),
            color = palette.surface,
            border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.32f))
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = palette.primary.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.36f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PrivacyTip,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier
                                .padding(10.dp)
                                .size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "PROMINENT DISCLOSURE",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.accent,
                            letterSpacing = 1.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Monarch Focus Guard",
                            style = MaterialTheme.typography.headlineSmall,
                            color = palette.textPrimary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = palette.borderSubtle)
                Spacer(modifier = Modifier.height(14.dp))

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = palette.warning.copy(alpha = 0.11f),
                        border = BorderStroke(1.dp, palette.warning.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = "Monarch Focus is NOT an accessibility aid for users with disabilities. This optional AccessibilityService is used solely to support focus sessions that you start yourself.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textPrimary,
                            modifier = Modifier.padding(12.dp)
                        )
                    }

                    DisclosureSection(
                        title = "What data is accessed",
                        body = "ONLY the active foreground app package name (window-state change events) during an active focus session. Screen content retrieval is disabled at the OS level — Monarch Focus NEVER reads screen text, messages, passwords, contacts, notifications, or keystrokes."
                    )
                    DisclosureSection(
                        title = "How it is used",
                        body = "Checked transiently in memory on your device against a small local allowlist (Monarch Focus, your default phone dialer, incoming call screens, and 112 emergency dialing). Distracting apps return you to your active timer while calls remain uninterrupted."
                    )
                    DisclosureSection(
                        title = "Zero collection or sharing",
                        body = "Zero data is collected, saved to disk, logged, uploaded, shared, or sold to any third party. All checks stay strictly on-device."
                    )
                    DisclosureSection(
                        title = "Optional & revocable anytime",
                        body = "You can decline and continue using every timer, theme, quest, and PIN feature with basic Android Screen Pinning mode. You may turn Focus Guard off anytime in Android Settings → Accessibility."
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                Button(
                    onClick = onAgreeAndOpenSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.primary,
                        contentColor = palette.onPrimary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Agree & Open Settings", fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedButton(
                    onClick = onDeclineBasicPinning,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, palette.borderSubtle)
                ) {
                    Text("Not Now (Use Basic Pinning)", color = palette.textPrimary)
                }
            }
        }
    }
}

@Composable
private fun DisclosureSection(title: String, body: String) {
    val palette = LocalMonarchPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = palette.textPrimary
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textMuted
        )
    }
}

/**
 * Validated HTTPS update banner rendered only when [notice] carries a safe HTTPS URL.
 */
@Composable
fun UpdateBanner(
    notice: UpdateNotice,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!RemoteConfigValidator.isValidHttpsUrl(notice.updateUrl)) {
        return
    }
    val palette = LocalMonarchPalette.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = palette.primary.copy(alpha = 0.11f),
        border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.42f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Update available • v${notice.latestVersionName}",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.textPrimary
                )
                if (notice.message.isNotBlank()) {
                    Text(
                        text = notice.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            TextButton(onClick = { onOpenUrl(notice.updateUrl) }) {
                Text("Open", color = palette.accent, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.width(3.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

/**
 * Compact dark OLED pill segmented toggle shared by Focus (Timer|Quests), Tasks (List|Calendar),
 * and Learn (Due|Upcoming|Mastered).
 */
@Composable
fun <T> MonarchSegmentedToggle(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    animated: Boolean = true
) {
    val palette = LocalMonarchPalette.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = palette.surface,
        border = BorderStroke(1.dp, palette.borderSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEach { (value, label) ->
                val active = value == selected
                val bgColor by animateColorAsState(
                    targetValue = if (active) palette.primary.copy(alpha = 0.20f) else Color.Transparent,
                    animationSpec = tween(if (animated) 200 else 0),
                    label = "segBg"
                )
                val borderColor by animateColorAsState(
                    targetValue = if (active) palette.primary.copy(alpha = 0.65f) else Color.Transparent,
                    animationSpec = tween(if (animated) 200 else 0),
                    label = "segBorder"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(bgColor)
                        .border(1.dp, borderColor, RoundedCornerShape(10.dp))
                        .clickable { onSelect(value) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (active) palette.accent else palette.textMuted,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Confirmation modal presented before sealing a Strict Lock (no early exit) session.
 */
@Composable
fun StrictModeConfirmDialog(
    durationMinutes: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalMonarchPalette.current
    val formatted = LockHelper.formatRemaining(durationMinutes * 60_000L)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = palette.surface,
            border = BorderStroke(1.dp, palette.warning.copy(alpha = 0.55f))
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = palette.warning.copy(alpha = 0.14f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = palette.warning,
                            modifier = Modifier
                                .padding(8.dp)
                                .size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Confirm Strict Lock",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary
                        )
                        Text(
                            text = "No early exit for $formatted",
                            style = MaterialTheme.typography.labelMedium.merge(TabularNumStyle),
                            color = palette.warning
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Zero early stop until $formatted hits 00:00. The Emergency Exit button stays hidden for the entire session, and all non-call apps and reminders are blocked or deferred.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Incoming/outgoing phone calls and ${LockHelper.EMERGENCY_NUMBER} emergency dialing remain allowed at all times.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted
                )

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, palette.borderSubtle),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel", color = palette.textPrimary)
                    }
                    Button(
                        onClick = onConfirm,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.warning,
                            contentColor = Color(0xFF0A0704)
                        ),
                        modifier = Modifier.weight(1.25f)
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Seal Focus Lock", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }
    }
}

/**
 * Brief radial sealing animation played when entering an active Focus Lock session.
 */
@Composable
fun LockSealIntroOverlay(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMonarchPalette.current
    val progress = remember { Animatable(0f) }
    val currentOnFinished by rememberUpdatedState(onFinished)

    LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 680, easing = FastOutSlowInEasing)
        )
        currentOnFinished()
    }

    val t = progress.value
    val overlayAlpha = (1f - ((t - 0.65f) / 0.35f).coerceIn(0f, 1f)) * 0.96f

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bg.copy(alpha = overlayAlpha)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = size.minDimension * 0.62f
            val closingR = (1f - t) * maxR + t * 56.dp.toPx()
            drawCircle(
                color = palette.primary.copy(alpha = (1f - t * 0.45f) * 0.72f),
                radius = closingR,
                center = center,
                style = Stroke(width = (10f - t * 5f).dp.toPx())
            )
            drawCircle(
                color = palette.accent.copy(alpha = (1f - t) * 0.50f),
                radius = closingR * 0.74f,
                center = center,
                style = Stroke(width = 3.dp.toPx())
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.primary.copy(alpha = (1f - t) * 0.32f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = closingR * 1.15f
                ),
                radius = closingR * 1.15f,
                center = center
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = null,
                tint = palette.accent.copy(alpha = overlayAlpha.coerceIn(0f, 1f)),
                modifier = Modifier.size(44.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "LOCK SEALED",
                style = MaterialTheme.typography.labelLarge,
                color = palette.textPrimary.copy(alpha = overlayAlpha.coerceIn(0f, 1f)),
                letterSpacing = 2.sp,
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/**
 * Radial Canvas particle burst rendered behind the Session Complete card on Rank-Up.
 */
@Composable
fun RankUpBurstCanvas(
    modifier: Modifier = Modifier
) {
    val palette = LocalMonarchPalette.current
    val anim = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        anim.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1_500, easing = LinearEasing)
        )
    }

    val t = anim.value
    if (t >= 1f) return

    Canvas(modifier = modifier.fillMaxSize()) {
        val center = Offset(size.width / 2f, size.height * 0.42f)
        val maxDist = size.minDimension * 0.56f
        val particleCount = 26
        val colors = listOf(palette.accent, palette.primary, palette.warning, palette.success)

        // Expanding shockwave ring
        val waveRadius = maxDist * (0.12f + t * 0.92f)
        drawCircle(
            color = palette.accent.copy(alpha = ((1f - t) * 0.45f).coerceIn(0f, 1f)),
            radius = waveRadius,
            center = center,
            style = Stroke(width = (5f * (1f - t)).coerceAtLeast(1f).dp.toPx())
        )

        for (i in 0 until particleCount) {
            val angle = (i * (360.0 / particleCount) + (i % 3) * 7.0) * (PI / 180.0)
            val speed = 0.58f + (i % 5) * 0.12f
            val dist = maxDist * t * speed
            val radius = (6.dp.toPx() * (1f - t * 0.72f)).coerceAtLeast(1.5.dp.toPx())
            val alpha = ((1f - t) * 0.92f).coerceIn(0f, 1f)
            val pos = Offset(
                x = center.x + (cos(angle) * dist).toFloat(),
                y = center.y + (sin(angle) * dist).toFloat()
            )
            drawCircle(
                color = colors[i % colors.size].copy(alpha = alpha),
                radius = radius,
                center = pos
            )
        }
    }
}

@Composable
internal fun monarchTextFieldColors(palette: com.monarchfocus.app.ui.theme.MonarchPalette) =
    OutlinedTextFieldDefaults.colors(
        focusedBorderColor = palette.primary,
        unfocusedBorderColor = palette.borderSubtle,
        focusedLabelColor = palette.accent,
        unfocusedLabelColor = palette.textMuted,
        cursorColor = palette.accent,
        focusedTextColor = palette.textPrimary,
        unfocusedTextColor = palette.textPrimary,
        focusedContainerColor = palette.surfaceElevated.copy(alpha = 0.55f),
        unfocusedContainerColor = palette.surfaceElevated.copy(alpha = 0.35f)
    )
