package com.monarchfocus.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.monarchfocus.app.core.model.LearningTopic
import com.monarchfocus.app.core.model.RepeatRule
import com.monarchfocus.app.core.model.SubTask
import com.monarchfocus.app.core.model.TaskItem
import com.monarchfocus.app.core.model.TaskPriority
import com.monarchfocus.app.core.planner.IcsCalendarCodec
import com.monarchfocus.app.core.planner.PlannerEngine
import com.monarchfocus.app.lock.ReminderScheduler
import com.monarchfocus.app.ui.MonarchUiState
import com.monarchfocus.app.ui.components.MonarchSegmentedToggle
import com.monarchfocus.app.ui.components.monarchTextFieldColors
import com.monarchfocus.app.ui.theme.LocalMonarchPalette
import com.monarchfocus.app.ui.theme.TabularNumStyle
import com.monarchfocus.app.ui.theme.parseHexColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import java.util.UUID

private enum class TasksViewMode { LIST, CALENDAR }

private val QUICK_DURATIONS = listOf(15, 25, 45, 50, 60, 90)
private val MINUTE_STEPS = listOf(0, 15, 30, 45)

/**
 * Combined Google-Tasks-style list and interactive day-by-day hourly Calendar planner.
 */
@Composable
fun TasksScreen(
    uiState: MonarchUiState,
    onSelectDate: (String) -> Unit,
    onUpsertTask: (TaskItem) -> Unit,
    onToggleTaskCompleted: (String) -> Unit,
    onToggleSubTask: (String, String) -> Unit,
    onDeleteTask: (String) -> Unit,
    onAddTaskList: (String) -> Unit,
    onStartFocusForTask: (TaskItem) -> Unit,
    onExportIcs: () -> String,
    onImportIcs: (String) -> Unit,
    onPostStatus: (message: String, isError: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMonarchPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val animationsEnabled = uiState.settings.animationsEnabled
    val todayIso = remember { PlannerEngine.todayIso() }

    val exportIcsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/calendar")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val payload = onExportIcs()
            val exportedCount = uiState.planner.tasks.size
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val stream = context.contentResolver.openOutputStream(uri)
                        ?: error("Unable to open destination file.")
                    stream.use { out ->
                        out.write(payload.toByteArray(Charsets.UTF_8))
                    }
                }
            }
            result.onSuccess {
                onPostStatus("Exported $exportedCount task(s) to .ics.", false)
            }.onFailure { err ->
                onPostStatus("Export failed: ${err.message ?: "Unable to write file."}", true)
            }
        }
    }

    val importIcsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val readResult = withContext(Dispatchers.IO) {
                runCatching {
                    val stream = context.contentResolver.openInputStream(uri)
                        ?: error("Unable to open selected file.")
                    stream.use { input ->
                        val maxBytes = IcsCalendarCodec.MAX_IMPORT_BYTES
                        val buffer = ByteArray(4096)
                        val output = ByteArrayOutputStream()
                        var total = 0
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            total += read
                            if (total > maxBytes) {
                                error("File exceeds 2 MB .ics import limit.")
                            }
                            output.write(buffer, 0, read)
                        }
                        output.toString(Charsets.UTF_8.name())
                    }
                }
            }
            readResult.onSuccess { content ->
                onImportIcs(content)
            }.onFailure { err ->
                onPostStatus("Import failed: ${err.message ?: "Unable to read file."}", true)
            }
        }
    }

    var viewMode by rememberSaveable { mutableStateOf(TasksViewMode.LIST) }
    var selectedListFilter by rememberSaveable { mutableStateOf("All") }
    var showAddListDialog by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<TaskItem?>(null) }
    var showTaskEditor by remember { mutableStateOf(false) }
    var prefillDateIso by remember { mutableStateOf(uiState.selectedDateIso) }
    var prefillStartMinute by remember { mutableStateOf<Int?>(null) }

    fun openCreateTask(dateIso: String, startMinute: Int?) {
        editingTask = null
        prefillDateIso = dateIso
        prefillStartMinute = startMinute
        showTaskEditor = true
    }

    fun openEditTask(task: TaskItem) {
        editingTask = task
        prefillDateIso = task.dateIso
        prefillStartMinute = task.startMinuteOfDay
        showTaskEditor = true
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        // Header row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Tasks & Plan",
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.textPrimary
                )
                val openToday = uiState.todayTasks.count { !it.completed }
                Text(
                    text = "$openToday remaining today",
                    style = MaterialTheme.typography.bodySmall.merge(TabularNumStyle),
                    color = palette.textMuted
                )
            }
            Button(
                onClick = { openCreateTask(uiState.selectedDateIso, null) },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.primary,
                    contentColor = palette.onPrimary
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("New Task", fontWeight = FontWeight.Bold)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Compact SAF Google Calendar .ics export / import pills (zero storage permissions)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { exportIcsLauncher.launch("monarch_focus_tasks.ics") },
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, palette.borderSubtle),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Upload,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = "Export .ics",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
            OutlinedButton(
                onClick = {
                    importIcsLauncher.launch(
                        arrayOf("text/calendar", "application/octet-stream", "*/*")
                    )
                },
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, palette.borderSubtle),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = "Import .ics",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Segmented toggle: List | Calendar
        MonarchSegmentedToggle(
            options = listOf(TasksViewMode.LIST to "List", TasksViewMode.CALENDAR to "Calendar"),
            selected = viewMode,
            onSelect = { viewMode = it },
            animated = animationsEnabled
        )

        Spacer(modifier = Modifier.height(12.dp))

        AnimatedContent(
            targetState = viewMode,
            transitionSpec = {
                if (animationsEnabled) {
                    fadeIn(tween(220)) togetherWith fadeOut(tween(180))
                } else {
                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                }
            },
            label = "tasksModeContent",
            modifier = Modifier.weight(1f)
        ) { mode ->
            when (mode) {
                TasksViewMode.LIST -> TasksListContent(
                    uiState = uiState,
                    todayIso = todayIso,
                    selectedListFilter = selectedListFilter,
                    onSelectListFilter = { selectedListFilter = it },
                    onOpenAddList = { showAddListDialog = true },
                    onToggleTask = onToggleTaskCompleted,
                    onToggleSubTask = onToggleSubTask,
                    onEditTask = ::openEditTask,
                    onDeleteTask = onDeleteTask,
                    onFocusTask = onStartFocusForTask,
                    animationsEnabled = animationsEnabled
                )

                TasksViewMode.CALENDAR -> TasksCalendarContent(
                    uiState = uiState,
                    todayIso = todayIso,
                    onSelectDate = onSelectDate,
                    onTapEmptyHour = { hour -> openCreateTask(uiState.selectedDateIso, hour * 60) },
                    onToggleTask = onToggleTaskCompleted,
                    onEditTask = ::openEditTask,
                    onFocusTask = onStartFocusForTask,
                    animationsEnabled = animationsEnabled
                )
            }
        }
    }

    if (showTaskEditor) {
        TaskEditorDialog(
            existingTask = editingTask,
            initialDateIso = prefillDateIso,
            initialStartMinute = prefillStartMinute,
            defaultListName = selectedListFilter.takeIf { it != "All" } ?: "My Tasks",
            lists = uiState.planner.lists,
            topics = uiState.planner.topics,
            canScheduleExactAlarms = uiState.canScheduleExactAlarms,
            onSave = { task ->
                onUpsertTask(task)
                showTaskEditor = false
            },
            onDismiss = { showTaskEditor = false }
        )
    }

    if (showAddListDialog) {
        AddListDialog(
            onAdd = { name ->
                onAddTaskList(name)
                selectedListFilter = name.trim()
                showAddListDialog = false
            },
            onDismiss = { showAddListDialog = false }
        )
    }
}

@Composable
private fun TasksListContent(
    uiState: MonarchUiState,
    todayIso: String,
    selectedListFilter: String,
    onSelectListFilter: (String) -> Unit,
    onOpenAddList: () -> Unit,
    onToggleTask: (String) -> Unit,
    onToggleSubTask: (String, String) -> Unit,
    onEditTask: (TaskItem) -> Unit,
    onDeleteTask: (String) -> Unit,
    onFocusTask: (TaskItem) -> Unit,
    animationsEnabled: Boolean
) {
    val palette = LocalMonarchPalette.current
    val topicsById = remember(uiState.planner.topics) {
        uiState.planner.topics.associateBy { it.id }
    }
    val filteredTasks = remember(uiState.planner.tasks, selectedListFilter) {
        val base = if (selectedListFilter == "All") {
            uiState.planner.tasks
        } else {
            uiState.planner.tasks.filter { it.listName.equals(selectedListFilter, ignoreCase = true) }
        }
        base.sortedWith(
            compareBy<TaskItem>(
                { it.completed },
                { it.dateIso },
                { if (it.startMinuteOfDay != null) 0 else 1 },
                { it.startMinuteOfDay ?: Int.MAX_VALUE },
                { -it.priority.ordinal }
            )
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Horizontal list filter chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ListFilterChip(
                label = "All",
                selected = selectedListFilter == "All",
                onClick = { onSelectListFilter("All") }
            )
            uiState.planner.lists.forEach { listName ->
                ListFilterChip(
                    label = listName,
                    selected = selectedListFilter.equals(listName, ignoreCase = true),
                    onClick = { onSelectListFilter(listName) }
                )
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = palette.surface,
                border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.45f)),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onOpenAddList)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add list",
                        tint = palette.accent,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "List",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.accent
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (filteredTasks.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = palette.surface,
                border = BorderStroke(1.dp, palette.borderSubtle)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = palette.textMuted,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = "No tasks yet",
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "Tap New Task to schedule focus blocks, subtasks, or ringing reminders.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 14.dp)
            ) {
                items(filteredTasks, key = { it.id }) { task ->
                    TaskRowCard(
                        task = task,
                        todayIso = todayIso,
                        linkedTopic = task.linkedTopicId?.let { topicsById[it] },
                        onToggleTask = { onToggleTask(task.id) },
                        onToggleSubTask = { subId -> onToggleSubTask(task.id, subId) },
                        onEdit = { onEditTask(task) },
                        onDelete = { onDeleteTask(task.id) },
                        onFocus = { onFocusTask(task) },
                        animationsEnabled = animationsEnabled
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskRowCard(
    task: TaskItem,
    todayIso: String,
    linkedTopic: LearningTopic?,
    onToggleTask: () -> Unit,
    onToggleSubTask: (String) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onFocus: () -> Unit,
    animationsEnabled: Boolean
) {
    val palette = LocalMonarchPalette.current
    var expanded by remember { mutableStateOf(false) }

    val priorityColor = priorityColorFor(task.priority, palette.primary, palette.warning, palette.danger, palette.textMuted)
    val checkBg by animateColorAsState(
        targetValue = if (task.completed) palette.success else Color.Transparent,
        animationSpec = tween(if (animationsEnabled) 200 else 0),
        label = "taskCheckBg"
    )
    val checkBorder by animateColorAsState(
        targetValue = if (task.completed) palette.success else priorityColor.copy(alpha = 0.78f),
        animationSpec = tween(if (animationsEnabled) 200 else 0),
        label = "taskCheckBorder"
    )
    val dateBadge = remember(task.dateIso, todayIso) {
        formatFriendlyDate(task.dateIso, todayIso)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = if (animationsEnabled) {
                    spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
                } else {
                    spring(stiffness = Spring.StiffnessHigh)
                }
            )
            .alpha(if (task.completed) 0.72f else 1f),
        shape = RoundedCornerShape(16.dp),
        color = palette.surface,
        border = BorderStroke(
            1.dp,
            if (task.completed) palette.success.copy(alpha = 0.25f) else palette.borderSubtle
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Animated checkbox circle
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(checkBg)
                        .border(2.dp, checkBorder, CircleShape)
                        .clickable(onClick = onToggleTask),
                    contentAlignment = Alignment.Center
                ) {
                    if (task.completed) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Completed",
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(priorityColor)
                        )
                        Text(
                            text = task.title,
                            style = MaterialTheme.typography.titleSmall.copy(
                                textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None
                            ),
                            color = if (task.completed) palette.textMuted else palette.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MetaPill(label = dateBadge)
                        task.startMinuteOfDay?.let { min ->
                            MetaPill(label = "${PlannerEngine.formatMinuteOfDay(min)} • ${task.durationMinutes}m")
                        } ?: MetaPill(label = "${task.durationMinutes}m")

                        if (task.repeatRule != RepeatRule.NONE) {
                            MetaPill(
                                label = if (task.repeatRule == RepeatRule.DAILY) "Daily" else "Weekly",
                                icon = Icons.Rounded.Repeat
                            )
                        }
                        if (task.reminderEnabled) {
                            MetaPill(
                                label = if (task.ringingAlarm) "Alarm" else "Remind",
                                icon = if (task.ringingAlarm) Icons.Rounded.Alarm else Icons.Rounded.NotificationsActive,
                                accentColor = if (task.ringingAlarm) palette.warning else palette.accent
                            )
                        }
                        if (linkedTopic != null) {
                            MetaPill(
                                label = linkedTopic.name,
                                accentColor = parseHexColor(linkedTopic.colorHex, palette.primary)
                            )
                        }
                        if (task.subtasks.isNotEmpty()) {
                            val doneSub = task.subtasks.count { it.completed }
                            MetaPill(label = "$doneSub/${task.subtasks.size} steps")
                        }
                    }
                }

                // Quick Focus CTA
                if (!task.completed) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = palette.primary.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.45f)),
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
                                contentDescription = "Focus on task",
                                tint = palette.accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Focus",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.accent,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Expand toggle + actions row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (task.notes.isNotBlank() || task.subtasks.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { expanded = !expanded }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = palette.textMuted,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (expanded) "Hide details" else "Details",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textMuted
                        )
                    }
                } else {
                    Text(
                        text = task.listName,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textMuted
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = onEdit, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit task",
                            tint = palette.textMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete task",
                            tint = palette.danger.copy(alpha = 0.85f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(color = palette.borderSubtle)
                    if (task.notes.isNotBlank()) {
                        Text(
                            text = task.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textMuted
                        )
                    }
                    task.subtasks.forEach { sub ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onToggleSubTask(sub.id) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(if (sub.completed) palette.success else Color.Transparent)
                                    .border(
                                        1.5.dp,
                                        if (sub.completed) palette.success else palette.textMuted.copy(alpha = 0.6f),
                                        RoundedCornerShape(5.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (sub.completed) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                            Text(
                                text = sub.title,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    textDecoration = if (sub.completed) TextDecoration.LineThrough else TextDecoration.None
                                ),
                                color = if (sub.completed) palette.textMuted else palette.textPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TasksCalendarContent(
    uiState: MonarchUiState,
    todayIso: String,
    onSelectDate: (String) -> Unit,
    onTapEmptyHour: (Int) -> Unit,
    onToggleTask: (String) -> Unit,
    onEditTask: (TaskItem) -> Unit,
    onFocusTask: (TaskItem) -> Unit,
    animationsEnabled: Boolean
) {
    val palette = LocalMonarchPalette.current
    val dateStrip = remember(todayIso) {
        val base = LocalDate.parse(todayIso)
        (-2L..11L).map { offset -> base.plusDays(offset) }
    }
    val tasksByDate = remember(uiState.planner.tasks) {
        uiState.planner.tasks.groupBy { it.dateIso }
    }
    val hourBuckets = remember(uiState.planner.tasks, uiState.selectedDateIso) {
        PlannerEngine.hourBucketsForDate(uiState.planner.tasks, uiState.selectedDateIso)
    }
    val untimedTasks = remember(uiState.planner.tasks, uiState.selectedDateIso) {
        PlannerEngine.tasksForDate(uiState.planner.tasks, uiState.selectedDateIso)
            .filter { it.startMinuteOfDay == null }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // 14-day horizontal date strip
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(dateStrip, key = { it.toString() }) { date ->
                val iso = date.toString()
                val selected = iso == uiState.selectedDateIso
                val hasTasks = tasksByDate[iso].orEmpty().any { !it.completed }
                val isToday = iso == todayIso
                val dayLabel = date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.US).uppercase(Locale.US)

                val bgColor by animateColorAsState(
                    targetValue = if (selected) palette.primary.copy(alpha = 0.20f) else palette.surface,
                    animationSpec = tween(if (animationsEnabled) 180 else 0),
                    label = "calDayBg"
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = bgColor,
                    border = BorderStroke(
                        1.dp,
                        when {
                            selected -> palette.primary.copy(alpha = 0.85f)
                            isToday -> palette.accent.copy(alpha = 0.45f)
                            else -> palette.borderSubtle
                        }
                    ),
                    modifier = Modifier
                        .width(54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectDate(iso) }
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 9.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = dayLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = if (selected) palette.accent else palette.textMuted
                        )
                        Text(
                            text = date.dayOfMonth.toString(),
                            style = MaterialTheme.typography.titleSmall.merge(TabularNumStyle),
                            color = if (selected) palette.textPrimary else palette.textMuted,
                            fontWeight = FontWeight.Bold
                        )
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        hasTasks && selected -> palette.accent
                                        hasTasks -> palette.primary
                                        else -> Color.Transparent
                                    }
                                )
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            if (untimedTasks.isNotEmpty()) {
                item {
                    Text(
                        text = "ANYTIME TODAY",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textMuted,
                        letterSpacing = 0.9.sp,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        untimedTasks.forEach { task ->
                            CalendarTaskBlock(
                                task = task,
                                onToggle = { onToggleTask(task.id) },
                                onEdit = { onEditTask(task) },
                                onFocus = { onFocusTask(task) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }

            items((6..23).toList(), key = { it }) { hour ->
                val slotTasks = hourBuckets[hour].orEmpty()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = PlannerEngine.formatMinuteOfDay(hour * 60),
                        style = MaterialTheme.typography.labelSmall.merge(TabularNumStyle),
                        color = palette.textMuted,
                        modifier = Modifier
                            .width(44.dp)
                            .padding(top = 10.dp)
                    )

                    if (slotTasks.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = palette.surface.copy(alpha = 0.40f),
                            border = BorderStroke(1.dp, palette.borderSubtle.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onTapEmptyHour(hour) }
                        ) {
                            Box(
                                contentAlignment = Alignment.CenterStart,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            ) {
                                Text(
                                    text = "+ Schedule",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textMuted.copy(alpha = 0.50f)
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            slotTasks.forEach { task ->
                                CalendarTaskBlock(
                                    task = task,
                                    onToggle = { onToggleTask(task.id) },
                                    onEdit = { onEditTask(task) },
                                    onFocus = { onFocusTask(task) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarTaskBlock(
    task: TaskItem,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onFocus: () -> Unit
) {
    val palette = LocalMonarchPalette.current
    val priorityColor = priorityColorFor(task.priority, palette.primary, palette.warning, palette.danger, palette.textMuted)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (task.completed) 0.65f else 1f)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onEdit),
        shape = RoundedCornerShape(12.dp),
        color = priorityColor.copy(alpha = 0.13f),
        border = BorderStroke(1.dp, priorityColor.copy(alpha = 0.48f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(if (task.completed) palette.success else Color.Transparent)
                    .border(
                        1.8.dp,
                        if (task.completed) palette.success else priorityColor,
                        CircleShape
                    )
                    .clickable(onClick = onToggle),
                contentAlignment = Alignment.Center
            ) {
                if (task.completed) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "${task.startMinuteOfDay?.let { PlannerEngine.formatMinuteOfDay(it) + " • " } ?: ""}${task.durationMinutes}m",
                        style = MaterialTheme.typography.labelSmall.merge(TabularNumStyle),
                        color = palette.textMuted
                    )
                    if (task.reminderEnabled) {
                        Icon(
                            imageVector = if (task.ringingAlarm) Icons.Rounded.Alarm else Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = if (task.ringingAlarm) palette.warning else palette.accent,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }

            if (!task.completed) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = palette.surface.copy(alpha = 0.72f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onFocus)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Focus",
                        tint = palette.accent,
                        modifier = Modifier
                            .padding(5.dp)
                            .size(16.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskEditorDialog(
    existingTask: TaskItem?,
    initialDateIso: String,
    initialStartMinute: Int?,
    defaultListName: String,
    lists: List<String>,
    topics: List<LearningTopic>,
    canScheduleExactAlarms: Boolean,
    onSave: (TaskItem) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalMonarchPalette.current
    val context = LocalContext.current

    var title by remember { mutableStateOf(existingTask?.title.orEmpty()) }
    var notes by remember { mutableStateOf(existingTask?.notes.orEmpty()) }
    var listName by remember { mutableStateOf(existingTask?.listName ?: defaultListName) }
    var dateIso by remember { mutableStateOf(existingTask?.dateIso ?: initialDateIso) }
    var hasTimeSlot by remember { mutableStateOf((existingTask?.startMinuteOfDay ?: initialStartMinute) != null) }
    val initMin = existingTask?.startMinuteOfDay ?: initialStartMinute ?: 540
    var hour by remember { mutableIntStateOf((initMin / 60).coerceIn(0, 23)) }
    var minute by remember { mutableIntStateOf(MINUTE_STEPS.minByOrNull { kotlin.math.abs(it - (initMin % 60)) } ?: 0) }
    var durationMinutes by remember { mutableIntStateOf(existingTask?.durationMinutes ?: 25) }
    var priority by remember { mutableStateOf(existingTask?.priority ?: TaskPriority.NORMAL) }
    var repeatRule by remember { mutableStateOf(existingTask?.repeatRule ?: RepeatRule.NONE) }
    var reminderEnabled by remember { mutableStateOf(existingTask?.reminderEnabled ?: false) }
    var ringingAlarm by remember { mutableStateOf(existingTask?.ringingAlarm ?: false) }
    var linkedTopicId by remember { mutableStateOf(existingTask?.linkedTopicId) }
    var newSubtaskText by remember { mutableStateOf("") }
    val subtasks = remember {
        mutableStateListOf<SubTask>().apply {
            addAll(existingTask?.subtasks.orEmpty())
        }
    }
    var errorText by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 22.dp)
                .heightIn(max = 700.dp),
            shape = RoundedCornerShape(22.dp),
            color = palette.surface,
            border = BorderStroke(1.dp, palette.borderSubtle)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (existingTask == null) "New Task" else "Edit Task",
                        style = MaterialTheme.typography.headlineSmall,
                        color = palette.textPrimary
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = palette.textMuted)
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { if (it.length <= 120) { title = it; errorText = null } },
                        label = { Text("Task title") },
                        singleLine = true,
                        isError = errorText != null,
                        colors = monarchTextFieldColors(palette),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { if (it.length <= 500) notes = it },
                        label = { Text("Notes (optional)") },
                        maxLines = 3,
                        colors = monarchTextFieldColors(palette),
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Date stepper
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Date", style = MaterialTheme.typography.labelMedium, color = palette.textMuted)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    dateIso = runCatching { LocalDate.parse(dateIso).minusDays(1).toString() }.getOrDefault(dateIso)
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous day", tint = palette.textPrimary)
                            }
                            Text(
                                text = formatFriendlyDate(dateIso, PlannerEngine.todayIso()),
                                style = MaterialTheme.typography.labelLarge.merge(TabularNumStyle),
                                color = palette.accent,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            )
                            IconButton(
                                onClick = {
                                    dateIso = runCatching { LocalDate.parse(dateIso).plusDays(1).toString() }.getOrDefault(dateIso)
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.ChevronRight, contentDescription = "Next day", tint = palette.textPrimary)
                            }
                        }
                    }

                    // Optional time slot
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Scheduled time", style = MaterialTheme.typography.labelMedium, color = palette.textMuted)
                        Switch(
                            checked = hasTimeSlot,
                            onCheckedChange = { hasTimeSlot = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = palette.onPrimary,
                                checkedTrackColor = palette.primary
                            )
                        )
                    }
                    if (hasTimeSlot) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { hour = (hour + 23) % 24 }) { Text("-1h", color = palette.accent) }
                                Text(
                                    text = PlannerEngine.formatMinuteOfDay(hour * 60 + minute),
                                    style = MaterialTheme.typography.titleMedium.merge(TabularNumStyle),
                                    color = palette.textPrimary
                                )
                                TextButton(onClick = { hour = (hour + 1) % 24 }) { Text("+1h", color = palette.accent) }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                MINUTE_STEPS.forEach { m ->
                                    SelectableMiniChip(
                                        label = String.format(Locale.US, ":%02d", m),
                                        selected = minute == m,
                                        onClick = { minute = m }
                                    )
                                }
                            }
                        }
                    }

                    // Duration
                    EditorSectionLabel("DURATION")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        QUICK_DURATIONS.forEach { min ->
                            SelectableMiniChip(
                                label = "${min}m",
                                selected = durationMinutes == min,
                                onClick = { durationMinutes = min }
                            )
                        }
                    }

                    // List
                    EditorSectionLabel("LIST")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        lists.forEach { candidate ->
                            SelectableMiniChip(
                                label = candidate,
                                selected = listName.equals(candidate, ignoreCase = true),
                                onClick = { listName = candidate }
                            )
                        }
                    }

                    // Priority
                    EditorSectionLabel("PRIORITY")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TaskPriority.entries.forEach { p ->
                            SelectableMiniChip(
                                label = p.name.lowercase(Locale.US).replaceFirstChar { it.uppercase() },
                                selected = priority == p,
                                onClick = { priority = p }
                            )
                        }
                    }

                    // Repeat
                    EditorSectionLabel("REPEAT")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        RepeatRule.entries.forEach { rule ->
                            SelectableMiniChip(
                                label = rule.name.lowercase(Locale.US).replaceFirstChar { it.uppercase() },
                                selected = repeatRule == rule,
                                onClick = { repeatRule = rule }
                            )
                        }
                    }

                    // Linked Learning Topic
                    if (topics.isNotEmpty()) {
                        EditorSectionLabel("LEARNING TOPIC (OPTIONAL)")
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SelectableMiniChip(
                                label = "None",
                                selected = linkedTopicId == null,
                                onClick = { linkedTopicId = null }
                            )
                            topics.forEach { topic ->
                                SelectableMiniChip(
                                    label = topic.name,
                                    selected = linkedTopicId == topic.id,
                                    onClick = { linkedTopicId = topic.id }
                                )
                            }
                        }
                    }

                    // Reminder & Ringing Alarm
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Schedule reminder", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                            Text("Deferred automatically during active Focus Lock", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                        }
                        Switch(
                            checked = reminderEnabled,
                            onCheckedChange = {
                                reminderEnabled = it
                                if (!it) ringingAlarm = false
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = palette.onPrimary,
                                checkedTrackColor = palette.primary
                            )
                        )
                    }

                    if (reminderEnabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Ringing alarm alert", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                                Text("Loops alarm tone up to 60s with Snooze/Dismiss", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                            }
                            Switch(
                                checked = ringingAlarm,
                                onCheckedChange = { ringingAlarm = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = palette.onPrimary,
                                    checkedTrackColor = palette.warning
                                )
                            )
                        }
                        if (!canScheduleExactAlarms) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = palette.warning.copy(alpha = 0.11f),
                                border = BorderStroke(1.dp, palette.warning.copy(alpha = 0.36f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Exact alarms off (uses fallback timing).",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = { ReminderScheduler.openExactAlarmSettings(context) }) {
                                        Text("Allow", color = palette.warning, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    // Subtasks builder
                    EditorSectionLabel("SUBTASKS")
                    subtasks.forEachIndexed { idx, sub ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "• ${sub.title}",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { subtasks.removeAt(idx) },
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove", tint = palette.textMuted, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = newSubtaskText,
                            onValueChange = { if (it.length <= 80) newSubtaskText = it },
                            placeholder = { Text("Add subtask step…") },
                            singleLine = true,
                            colors = monarchTextFieldColors(palette),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = {
                                val cleaned = newSubtaskText.trim()
                                if (cleaned.isNotEmpty()) {
                                    subtasks.add(SubTask(id = UUID.randomUUID().toString(), title = cleaned))
                                    newSubtaskText = ""
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, palette.borderSubtle)
                        ) {
                            Text("Add", color = palette.accent)
                        }
                    }
                }

                if (errorText != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(text = errorText ?: "", style = MaterialTheme.typography.bodySmall, color = palette.danger)
                }

                Spacer(modifier = Modifier.height(14.dp))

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
                        onClick = {
                            if (title.trim().isEmpty()) {
                                errorText = "Enter a task title."
                                return@Button
                            }
                            val saved = TaskItem(
                                id = existingTask?.id ?: UUID.randomUUID().toString(),
                                title = title.trim(),
                                notes = notes.trim(),
                                dateIso = dateIso,
                                startMinuteOfDay = if (hasTimeSlot) hour * 60 + minute else null,
                                durationMinutes = durationMinutes,
                                priority = priority,
                                repeatRule = repeatRule,
                                reminderEnabled = reminderEnabled,
                                ringingAlarm = reminderEnabled && ringingAlarm,
                                completed = existingTask?.completed ?: false,
                                completedEpochMs = existingTask?.completedEpochMs,
                                subtasks = subtasks.toList(),
                                listName = listName,
                                linkedTopicId = linkedTopicId,
                                createdEpochMs = existingTask?.createdEpochMs ?: System.currentTimeMillis()
                            )
                            onSave(saved)
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.primary,
                            contentColor = palette.onPrimary
                        ),
                        modifier = Modifier.weight(1.2f)
                    ) {
                        Text("Save Task", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun AddListDialog(
    onAdd: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalMonarchPalette.current
    var name by remember { mutableStateOf("") }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = palette.surface,
            border = BorderStroke(1.dp, palette.borderSubtle)
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("New Task List", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 32) name = it },
                    label = { Text("List name") },
                    singleLine = true,
                    colors = monarchTextFieldColors(palette),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f), border = BorderStroke(1.dp, palette.borderSubtle)) {
                        Text("Cancel", color = palette.textPrimary)
                    }
                    Button(
                        onClick = { if (name.isNotBlank()) onAdd(name) },
                        enabled = name.isNotBlank(),
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.primary, contentColor = palette.onPrimary)
                    ) {
                        Text("Add")
                    }
                }
            }
        }
    }
}

@Composable
private fun ListFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalMonarchPalette.current
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (selected) palette.primary.copy(alpha = 0.18f) else palette.surface,
        border = BorderStroke(
            1.dp,
            if (selected) palette.primary.copy(alpha = 0.78f) else palette.borderSubtle
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) palette.accent else palette.textMuted,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun SelectableMiniChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalMonarchPalette.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) palette.primary.copy(alpha = 0.20f) else palette.surfaceElevated,
        border = BorderStroke(
            1.dp,
            if (selected) palette.primary.copy(alpha = 0.78f) else palette.borderSubtle
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) palette.accent else palette.textMuted,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun MetaPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    accentColor: Color = LocalMonarchPalette.current.textMuted
) {
    val palette = LocalMonarchPalette.current
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = palette.surfaceElevated.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, palette.borderSubtle)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (icon != null) {
                Icon(imageVector = icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(11.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.merge(TabularNumStyle).copy(fontSize = 10.sp),
                color = accentColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun EditorSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = LocalMonarchPalette.current.textMuted,
        letterSpacing = 0.8.sp,
        fontWeight = FontWeight.Bold
    )
}

private fun priorityColorFor(
    priority: TaskPriority,
    normal: Color,
    high: Color,
    critical: Color,
    low: Color
): Color = when (priority) {
    TaskPriority.LOW -> low
    TaskPriority.NORMAL -> normal
    TaskPriority.HIGH -> high
    TaskPriority.CRITICAL -> critical
}

private fun formatFriendlyDate(dateIso: String, todayIso: String): String {
    val parsed = runCatching { LocalDate.parse(dateIso) }.getOrNull() ?: return dateIso
    val today = runCatching { LocalDate.parse(todayIso) }.getOrNull() ?: return dateIso
    return when (parsed) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        today.minusDays(1) -> "Yesterday"
        else -> {
            val mon = parsed.month.getDisplayName(TextStyle.SHORT, Locale.US)
            "$mon ${parsed.dayOfMonth}"
        }
    }
}
