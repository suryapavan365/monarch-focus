package com.monarchfocus.app.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.monarchfocus.app.core.model.ExitMethod
import com.monarchfocus.app.core.model.FocusSessionRecord
import com.monarchfocus.app.core.model.SessionStatus
import com.monarchfocus.app.ui.MonarchUiState
import com.monarchfocus.app.ui.components.QuestCard
import com.monarchfocus.app.ui.components.StatTile
import com.monarchfocus.app.ui.theme.LocalMonarchPalette
import com.monarchfocus.app.ui.theme.TabularNumStyle
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val HISTORY_DATE_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d • HH:mm", Locale.US)

/**
 * Quests, metrics, and session history screen.
 */
@Composable
fun StatsScreen(
    uiState: MonarchUiState,
    modifier: Modifier = Modifier
) {
    val palette = LocalMonarchPalette.current
    val recentHistory = remember(uiState.progress.history) {
        uiState.progress.history.take(30)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Quests & Stats",
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "${uiState.rankStatus.title} • ${uiState.progress.totalXp} XP total",
                        style = MaterialTheme.typography.bodySmall.merge(TabularNumStyle),
                        color = palette.textMuted
                    )
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = palette.warning.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, palette.warning.copy(alpha = 0.42f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocalFireDepartment,
                            contentDescription = null,
                            tint = palette.warning,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${uiState.progress.currentStreak}d",
                            style = MaterialTheme.typography.labelLarge.merge(TabularNumStyle),
                            color = palette.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // 2x2 metric grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatTile(
                        label = "Today",
                        value = "${uiState.todayMinutes}m",
                        helper = "Focused today",
                        accentColor = palette.primary,
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        label = "Total Time",
                        value = "${uiState.progress.totalFocusedMinutes}m",
                        helper = "All-time locked",
                        accentColor = palette.accent,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatTile(
                        label = "Streak",
                        value = "${uiState.progress.currentStreak}",
                        helper = "Best ${uiState.progress.bestStreak} days",
                        accentColor = palette.warning,
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        label = "Completion",
                        value = "${uiState.completionRate}%",
                        helper = "${uiState.progress.totalCompletedSessions} done • ${uiState.progress.totalAbandonedSessions} left",
                        accentColor = palette.success,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Daily quests section
        item {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "DAILY QUESTS",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted,
                letterSpacing = 1.sp,
                fontWeight = FontWeight.Bold
            )
        }

        items(uiState.dailyQuests, key = { it.id }) { quest ->
            QuestCard(quest = quest)
        }

        // Session history section
        item {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "RECENT SESSIONS",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted,
                    letterSpacing = 1.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${uiState.progress.history.size} recorded",
                    style = MaterialTheme.typography.labelSmall.merge(TabularNumStyle),
                    color = palette.textMuted
                )
            }
        }

        if (recentHistory.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = palette.surface,
                    border = BorderStroke(1.dp, palette.borderSubtle)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = palette.textMuted,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = "No sessions yet",
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.textPrimary
                        )
                        Text(
                            text = "Complete your first focus session to claim the First Trial bonus XP.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textMuted
                        )
                    }
                }
            }
        } else {
            items(recentHistory, key = { it.id }) { record ->
                HistoryRowCard(record = record)
            }
        }

        item {
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun HistoryRowCard(record: FocusSessionRecord) {
    val palette = LocalMonarchPalette.current
    val isCompleted = record.status == SessionStatus.COMPLETED
    val statusColor = if (isCompleted) palette.success else palette.danger
    val formattedDate = remember(record.finishedEpochMs) {
        Instant.ofEpochMilli(record.finishedEpochMs)
            .atZone(ZoneId.systemDefault())
            .format(HISTORY_DATE_FORMATTER)
    }
    val exitLabel = when (record.exitMethod) {
        ExitMethod.TIMER_COMPLETE -> "Timer Complete"
        ExitMethod.EMERGENCY_HOLD_PIN -> "Emergency Hold + PIN"
        ExitMethod.REBOOT_EXPIRED -> "Reboot Finalized"
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = palette.surface,
        border = BorderStroke(1.dp, palette.borderSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = statusColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.42f))
                    ) {
                        Text(
                            text = if (isCompleted) "COMPLETED" else "ABANDONED",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = statusColor,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = record.label.ifBlank { "Deep Focus" },
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = "$exitLabel • $formattedDate",
                    style = MaterialTheme.typography.bodySmall.merge(TabularNumStyle),
                    color = palette.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${record.durationMinutes}m",
                    style = MaterialTheme.typography.titleSmall.merge(TabularNumStyle),
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isCompleted) "+${record.xpAwarded} XP" else "0 XP",
                    style = MaterialTheme.typography.labelSmall.merge(TabularNumStyle),
                    color = if (isCompleted) palette.accent else palette.textMuted
                )
            }
        }
    }
}
