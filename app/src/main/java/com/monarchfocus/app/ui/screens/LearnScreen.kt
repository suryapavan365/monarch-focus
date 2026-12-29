package com.monarchfocus.app.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.window.Dialog
import com.monarchfocus.app.core.model.LearningNote
import com.monarchfocus.app.core.model.LearningTopic
import com.monarchfocus.app.core.model.ReviewStage
import com.monarchfocus.app.core.planner.PlannerEngine
import com.monarchfocus.app.core.progression.ProgressionEngine
import com.monarchfocus.app.ui.MonarchUiState
import com.monarchfocus.app.ui.components.MonarchSegmentedToggle
import com.monarchfocus.app.ui.components.monarchTextFieldColors
import com.monarchfocus.app.ui.theme.LocalMonarchPalette
import com.monarchfocus.app.ui.theme.TabularNumStyle
import com.monarchfocus.app.ui.theme.parseHexColor
import java.util.UUID

private enum class ReviewFilter { DUE, UPCOMING, MASTERED }

private val TOPIC_COLOR_OPTIONS = listOf(
    "#38BDF8",
    "#FF6B1A",
    "#A855F7",
    "#10B981",
    "#2DD4BF",
    "#F59E0B"
)

private val GOAL_MINUTE_PRESETS = listOf(15, 20, 30, 45, 60, 90)

/**
 * Productive self-learning screen with topic goal trackers and a spaced-repetition
 * review queue (`1d -> 3d -> 7d -> Mastered`).
 */
@Composable
fun LearnScreen(
    uiState: MonarchUiState,
    onUpsertTopic: (LearningTopic) -> Unit,
    onDeleteTopic: (String) -> Unit,
    onAddLearningNote: (topicId: String, title: String, takeaway: String) -> Unit,
    onMarkNoteReviewed: (String) -> Unit,
    onDeleteLearningNote: (String) -> Unit,
    onStartFocusForTopic: (LearningTopic) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMonarchPalette.current
    val animationsEnabled = uiState.settings.animationsEnabled
    val todayEpochDay = remember { ProgressionEngine.epochDayFor(System.currentTimeMillis()) }

    var reviewFilter by rememberSaveable { mutableStateOf(ReviewFilter.DUE) }
    var showAddTopicDialog by remember { mutableStateOf(false) }
    var showAddNoteDialog by remember { mutableStateOf(false) }

    val topicsById = remember(uiState.planner.topics) {
        uiState.planner.topics.associateBy { it.id }
    }
    val totalMinutesAllTopics = remember(uiState.planner.topics) {
        uiState.planner.topics.sumOf { it.totalMinutesLogged }
    }
    val displayedNotes = remember(uiState.planner.learningNotes, uiState.dueReviews, reviewFilter, todayEpochDay) {
        when (reviewFilter) {
            ReviewFilter.DUE -> uiState.dueReviews
            ReviewFilter.UPCOMING -> uiState.planner.learningNotes.filter {
                it.stage != ReviewStage.MASTERED && it.nextReviewEpochDay > todayEpochDay
            }.sortedBy { it.nextReviewEpochDay }
            ReviewFilter.MASTERED -> uiState.planner.learningNotes.filter {
                it.stage == ReviewStage.MASTERED
            }
        }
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
                        text = "Self-Learning",
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "${formatHoursMinutes(totalMinutesAllTopics)} logged • ${uiState.dueReviews.size} due today",
                        style = MaterialTheme.typography.bodySmall.merge(TabularNumStyle),
                        color = palette.textMuted
                    )
                }

                OutlinedButton(
                    onClick = { showAddTopicDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.55f)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Topic", color = palette.accent, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Topics header
        item {
            Text(
                text = "LEARNING TRACKS",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted,
                letterSpacing = 1.sp,
                fontWeight = FontWeight.Bold
            )
        }

        items(uiState.planner.topics, key = { it.id }) { topic ->
            val todayLogged = PlannerEngine.todayLearningMinutesForTopic(
                topicId = topic.id,
                history = uiState.progress.history,
                todayEpochDay = todayEpochDay
            )
            TopicCard(
                topic = topic,
                todayMinutes = todayLogged,
                onFocus = { onStartFocusForTopic(topic) },
                onDelete = { onDeleteTopic(topic.id) },
                animationsEnabled = animationsEnabled
            )
        }

        // Spaced-Repetition Queue header
        item {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "SPACED-REPETITION REVIEWS",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted,
                    letterSpacing = 1.sp,
                    fontWeight = FontWeight.Bold
                )
                Button(
                    onClick = { showAddNoteDialog = true },
                    enabled = uiState.planner.topics.isNotEmpty(),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.primary,
                        contentColor = palette.onPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Takeaway", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
            }
        }

        item {
            MonarchSegmentedToggle(
                options = listOf(
                    ReviewFilter.DUE to "Due (${uiState.dueReviews.size})",
                    ReviewFilter.UPCOMING to "Upcoming",
                    ReviewFilter.MASTERED to "Mastered"
                ),
                selected = reviewFilter,
                onSelect = { reviewFilter = it },
                animated = animationsEnabled
            )
        }

        if (displayedNotes.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = palette.surface,
                    border = BorderStroke(1.dp, palette.borderSubtle)
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoStories,
                            contentDescription = null,
                            tint = palette.textMuted,
                            modifier = Modifier.size(26.dp)
                        )
                        Text(
                            text = when (reviewFilter) {
                                ReviewFilter.DUE -> "All caught up for today"
                                ReviewFilter.UPCOMING -> "No upcoming reviews yet"
                                ReviewFilter.MASTERED -> "No mastered notes yet"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.textPrimary
                        )
                        Text(
                            text = "Add a takeaway after any learning session to reinforce it across Day 1, 3, and 7.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textMuted
                        )
                    }
                }
            }
        } else {
            items(displayedNotes, key = { it.id }) { note ->
                ReviewNoteCard(
                    note = note,
                    topic = topicsById[note.topicId],
                    todayEpochDay = todayEpochDay,
                    onMarkReviewed = { onMarkNoteReviewed(note.id) },
                    onDelete = { onDeleteLearningNote(note.id) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(10.dp)) }
    }

    if (showAddTopicDialog) {
        AddTopicDialog(
            onSave = { topic ->
                onUpsertTopic(topic)
                showAddTopicDialog = false
            },
            onDismiss = { showAddTopicDialog = false }
        )
    }

    if (showAddNoteDialog) {
        AddLearningNoteDialog(
            topics = uiState.planner.topics,
            onSave = { topicId, title, takeaway ->
                onAddLearningNote(topicId, title, takeaway)
                showAddNoteDialog = false
            },
            onDismiss = { showAddNoteDialog = false }
        )
    }
}

@Composable
private fun TopicCard(
    topic: LearningTopic,
    todayMinutes: Int,
    onFocus: () -> Unit,
    onDelete: () -> Unit,
    animationsEnabled: Boolean
) {
    val palette = LocalMonarchPalette.current
    val topicColor = remember(topic.colorHex) { parseHexColor(topic.colorHex, palette.primary) }
    val target = topic.dailyGoalMinutes.coerceAtLeast(1)
    val fraction by animateFloatAsState(
        targetValue = (todayMinutes.toFloat() / target.toFloat()).coerceIn(0f, 1f),
        animationSpec = tween(if (animationsEnabled) 380 else 0),
        label = "topicGoalProgress"
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = palette.surface,
        border = BorderStroke(1.dp, palette.borderSubtle)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = topicColor.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, topicColor.copy(alpha = 0.55f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.School,
                            contentDescription = null,
                            tint = topicColor,
                            modifier = Modifier
                                .padding(8.dp)
                                .size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = topic.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${formatHoursMinutes(topic.totalMinutesLogged)} total • Goal ${topic.dailyGoalMinutes}m/day",
                            style = MaterialTheme.typography.bodySmall.merge(TabularNumStyle),
                            color = palette.textMuted,
                            maxLines = 1
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = topicColor.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, topicColor.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onFocus)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Focus on topic",
                                tint = topicColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Focus",
                                style = MaterialTheme.typography.labelSmall,
                                color = topicColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete topic",
                            tint = palette.textMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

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
                    if (fraction > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction.coerceAtLeast(0.03f))
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(999.dp))
                                .background(topicColor)
                        )
                    }
                }
                Text(
                    text = "${todayMinutes}/${topic.dailyGoalMinutes}m",
                    style = MaterialTheme.typography.labelSmall.merge(TabularNumStyle),
                    color = if (todayMinutes >= topic.dailyGoalMinutes) palette.success else palette.textMuted
                )
            }
        }
    }
}

@Composable
private fun ReviewNoteCard(
    note: LearningNote,
    topic: LearningTopic?,
    todayEpochDay: Long,
    onMarkReviewed: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = LocalMonarchPalette.current
    val topicColor = remember(topic?.colorHex) { parseHexColor(topic?.colorHex ?: "#38BDF8", palette.primary) }
    val isMastered = note.stage == ReviewStage.MASTERED
    val daysUntilDue = note.nextReviewEpochDay - todayEpochDay
    val stageBadge = when (note.stage) {
        ReviewStage.DAY_1 -> "1d"
        ReviewStage.DAY_3 -> "3d"
        ReviewStage.DAY_7 -> "7d"
        ReviewStage.MASTERED -> "Mastered"
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = palette.surface,
        border = BorderStroke(
            1.dp,
            when {
                isMastered -> palette.success.copy(alpha = 0.35f)
                daysUntilDue <= 0L -> palette.accent.copy(alpha = 0.45f)
                else -> palette.borderSubtle
            }
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(topicColor)
                        )
                        Text(
                            text = topic?.name ?: "Learning",
                            style = MaterialTheme.typography.labelSmall,
                            color = topicColor
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = (if (isMastered) palette.success else palette.primary).copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = stageBadge,
                                style = MaterialTheme.typography.labelSmall.merge(TabularNumStyle).copy(fontSize = 10.sp),
                                color = if (isMastered) palette.success else palette.accent,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        text = note.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.textPrimary
                    )
                }

                IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete takeaway",
                        tint = palette.textMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            if (note.takeaway.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = note.takeaway,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (isMastered) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = palette.success, modifier = Modifier.size(16.dp))
                    Text("Reinforced & Mastered", style = MaterialTheme.typography.labelMedium, color = palette.success)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = when {
                            daysUntilDue < 0L -> "Overdue by ${-daysUntilDue}d"
                            daysUntilDue == 0L -> "Due today"
                            else -> "Due in ${daysUntilDue}d"
                        },
                        style = MaterialTheme.typography.labelSmall.merge(TabularNumStyle),
                        color = if (daysUntilDue <= 0L) palette.accent else palette.textMuted
                    )

                    Button(
                        onClick = onMarkReviewed,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.primary,
                            contentColor = palette.onPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "Mark Reviewed (+${PlannerEngine.REVIEW_COMPLETE_XP} XP)",
                            style = MaterialTheme.typography.labelSmall.merge(TabularNumStyle),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddTopicDialog(
    onSave: (LearningTopic) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalMonarchPalette.current
    var name by remember { mutableStateOf("") }
    var colorHex by remember { mutableStateOf(TOPIC_COLOR_OPTIONS.first()) }
    var dailyGoal by remember { mutableIntStateOf(30) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = palette.surface,
            border = BorderStroke(1.dp, palette.borderSubtle)
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("New Learning Track", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 48) name = it },
                    label = { Text("Topic name") },
                    placeholder = { Text("System Design, Writing, Piano…") },
                    singleLine = true,
                    colors = monarchTextFieldColors(palette),
                    modifier = Modifier.fillMaxWidth()
                )
                Text("ACCENT COLOR", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TOPIC_COLOR_OPTIONS.forEach { hex ->
                        val c = parseHexColor(hex, palette.primary)
                        val selected = hex == colorHex
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(c)
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) Color.White else palette.borderSubtle,
                                    shape = CircleShape
                                )
                                .clickable { colorHex = hex }
                        )
                    }
                }
                Text("DAILY GOAL", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    GOAL_MINUTE_PRESETS.forEach { min ->
                        val selected = dailyGoal == min
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) palette.primary.copy(alpha = 0.20f) else palette.surfaceElevated,
                            border = BorderStroke(1.dp, if (selected) palette.primary else palette.borderSubtle),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { dailyGoal = min }
                        ) {
                            Text(
                                text = "${min}m",
                                style = MaterialTheme.typography.labelSmall.merge(TabularNumStyle),
                                color = if (selected) palette.accent else palette.textMuted,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f), border = BorderStroke(1.dp, palette.borderSubtle)) {
                        Text("Cancel", color = palette.textPrimary)
                    }
                    Button(
                        onClick = {
                            if (name.isNotBlank()) {
                                onSave(
                                    LearningTopic(
                                        id = UUID.randomUUID().toString(),
                                        name = name.trim(),
                                        colorHex = colorHex,
                                        dailyGoalMinutes = dailyGoal
                                    )
                                )
                            }
                        },
                        enabled = name.isNotBlank(),
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.primary, contentColor = palette.onPrimary)
                    ) {
                        Text("Create", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddLearningNoteDialog(
    topics: List<LearningTopic>,
    onSave: (topicId: String, title: String, takeaway: String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalMonarchPalette.current
    var selectedTopicId by remember { mutableStateOf(topics.firstOrNull()?.id.orEmpty()) }
    var title by remember { mutableStateOf("") }
    var takeaway by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = palette.surface,
            border = BorderStroke(1.dp, palette.borderSubtle)
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Add Learning Takeaway", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    topics.forEach { topic ->
                        val selected = selectedTopicId == topic.id
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) palette.primary.copy(alpha = 0.20f) else palette.surfaceElevated,
                            border = BorderStroke(1.dp, if (selected) palette.primary else palette.borderSubtle),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { selectedTopicId = topic.id }
                        ) {
                            Text(
                                text = topic.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) palette.accent else palette.textMuted,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 80) title = it },
                    label = { Text("Concept / title") },
                    singleLine = true,
                    colors = monarchTextFieldColors(palette),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = takeaway,
                    onValueChange = { if (it.length <= 500) takeaway = it },
                    label = { Text("Key takeaway (for recall)") },
                    maxLines = 4,
                    colors = monarchTextFieldColors(palette),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f), border = BorderStroke(1.dp, palette.borderSubtle)) {
                        Text("Cancel", color = palette.textPrimary)
                    }
                    Button(
                        onClick = {
                            if (selectedTopicId.isNotBlank() && (title.isNotBlank() || takeaway.isNotBlank())) {
                                onSave(selectedTopicId, title.trim().ifBlank { "Key Takeaway" }, takeaway.trim())
                            }
                        },
                        enabled = selectedTopicId.isNotBlank() && (title.isNotBlank() || takeaway.isNotBlank()),
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.primary, contentColor = palette.onPrimary)
                    ) {
                        Text("Save", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun formatHoursMinutes(totalMinutes: Int): String {
    val safe = totalMinutes.coerceAtLeast(0)
    val h = safe / 60
    val m = safe % 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}
