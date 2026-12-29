package com.monarchfocus.app.ui

import android.Manifest
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.monarchfocus.app.BuildConfig
import com.monarchfocus.app.core.data.FocusRepository
import com.monarchfocus.app.core.model.ActiveSessionState
import com.monarchfocus.app.core.model.AppSettings
import com.monarchfocus.app.core.model.DailyQuest
import com.monarchfocus.app.core.model.LearningNote
import com.monarchfocus.app.core.model.LearningTopic
import com.monarchfocus.app.core.model.PlannerSnapshot
import com.monarchfocus.app.core.model.RankStatus
import com.monarchfocus.app.core.model.SessionStatus
import com.monarchfocus.app.core.model.TaskItem
import com.monarchfocus.app.core.model.UserProgress
import com.monarchfocus.app.core.planner.IcsCalendarCodec
import com.monarchfocus.app.core.planner.PlannerEngine
import com.monarchfocus.app.core.progression.ProgressionEngine
import com.monarchfocus.app.core.remote.RemoteConfigRepository
import com.monarchfocus.app.core.remote.RemoteConfigValidator
import com.monarchfocus.app.core.remote.UpdateNotice
import com.monarchfocus.app.core.remote.ValidatedRemoteConfig
import com.monarchfocus.app.core.security.PinHasher
import com.monarchfocus.app.core.theme.BuiltInThemes
import com.monarchfocus.app.core.theme.ThemeSpec
import com.monarchfocus.app.lock.DndController
import com.monarchfocus.app.lock.FocusGuardService
import com.monarchfocus.app.lock.FocusTimerService
import com.monarchfocus.app.lock.LockHelper
import com.monarchfocus.app.lock.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Snapshot of OS permission and shield readiness flags.
 */
data class PermissionReadiness(
    val isAccessibilityEnabled: Boolean = false,
    val isDndGranted: Boolean = false,
    val isDeviceAdminActive: Boolean = false,
    val hasPostNotifications: Boolean = true,
    val canScheduleExactAlarms: Boolean = true
)

/**
 * Transient feedback, selection, and pending focus-handoff state across hub tabs.
 */
private data class TransientUiState(
    val isRefreshingConfig: Boolean = false,
    val statusMessage: String? = null,
    val statusIsError: Boolean = false,
    val showPinSetupDialog: Boolean = false,
    val showDisclosureDialog: Boolean = false,
    val selectedDateIso: String = PlannerEngine.todayIso(),
    val pendingLinkedTaskId: String? = null,
    val pendingLinkedTopicId: String? = null,
    val pendingDurationMinutes: Int? = null,
    val pendingLabel: String? = null,
    val pendingFocusRequestSeq: Long = 0L
)

/**
 * Combined immutable UI state driving all v2.0 hub screens of Monarch Focus.
 */
data class MonarchUiState(
    val activeSession: ActiveSessionState? = null,
    val progress: UserProgress = UserProgress(),
    val settings: AppSettings = AppSettings(),
    val planner: PlannerSnapshot = PlannerSnapshot(),
    val selectedDateIso: String = PlannerEngine.todayIso(),
    val todayTasks: List<TaskItem> = emptyList(),
    val dueReviews: List<LearningNote> = emptyList(),
    val currentTheme: ThemeSpec = BuiltInThemes.SHADOW_MONARCH,
    val allThemes: List<ThemeSpec> = BuiltInThemes.ALL,
    val globalQuotes: List<String> = emptyList(),
    val rankStatus: RankStatus = ProgressionEngine.computeRank(0, BuiltInThemes.SHADOW_MONARCH),
    val dailyQuests: List<DailyQuest> = emptyList(),
    val todayMinutes: Int = 0,
    val completionRate: Int = 0,
    val updateNotice: UpdateNotice? = null,
    val lastConfigFetchEpochMs: Long = 0L,
    val isAccessibilityEnabled: Boolean = false,
    val isDndGranted: Boolean = false,
    val isDeviceAdminActive: Boolean = false,
    val hasPostNotifications: Boolean = true,
    val canScheduleExactAlarms: Boolean = true,
    val isRefreshingConfig: Boolean = false,
    val statusMessage: String? = null,
    val statusIsError: Boolean = false,
    val showPinSetupDialog: Boolean = false,
    val showDisclosureDialog: Boolean = false,
    val pendingLinkedTaskId: String? = null,
    val pendingLinkedTopicId: String? = null,
    val pendingDurationMinutes: Int? = null,
    val pendingLabel: String? = null,
    val pendingFocusRequestSeq: Long = 0L
) {
    val isFocusGuardFullyReady: Boolean
        get() = isAccessibilityEnabled && settings.accessibilityDisclosureAccepted
}

/**
 * Hub ViewModel combining local DataStore flows, planner/learning snapshot, bundled/cached
 * remote config, computed progression, alarm scheduling, and OS readiness checks.
 */
class MonarchViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext: Context = application.applicationContext
    private val repo = FocusRepository.getInstance(appContext)
    private val remoteConfigRepo = RemoteConfigRepository(BuildConfig.VERSION_CODE)

    private val bundledConfigFlow = MutableStateFlow<ValidatedRemoteConfig?>(null)
    private val permissionsFlow = MutableStateFlow(readPermissionsSnapshot())
    private val transientFlow = MutableStateFlow(TransientUiState())

    private val coreDataFlow = combine(
        repo.activeSessionFlow,
        repo.progressFlow,
        repo.settingsFlow
    ) { active, progress, settings ->
        Triple(active, progress, settings)
    }

    val uiState: StateFlow<MonarchUiState> = combine(
        coreDataFlow,
        repo.plannerFlow,
        bundledConfigFlow,
        permissionsFlow,
        transientFlow
    ) { (active, progress, settings), planner, bundledConfig, perms, transient ->
        val cachedConfig = settings.cachedRemoteConfigJson?.let { raw ->
            remoteConfigRepo.parseCached(raw).getOrNull()
        }
        val effectiveConfig = cachedConfig ?: bundledConfig

        val extraThemes = effectiveConfig?.validThemes.orEmpty()
        val seenIds = mutableSetOf<String>()
        val allThemes = (BuiltInThemes.ALL + extraThemes).filter { seenIds.add(it.id) }
        val currentTheme = BuiltInThemes.byId(settings.selectedThemeId, extraThemes)

        val nowMs = System.currentTimeMillis()
        val todayEpochDay = ProgressionEngine.epochDayFor(nowMs)
        val todayIso = PlannerEngine.todayIso()
        val todayTasks = PlannerEngine.tasksForDate(planner.tasks, todayIso)
        val dueReviews = PlannerEngine.dueReviews(planner.learningNotes, todayEpochDay)

        val dailyQuests = ProgressionEngine.computeDailyQuests(todayEpochDay, progress.history)
        val todayMinutes = progress.history
            .asSequence()
            .filter { record ->
                record.status == SessionStatus.COMPLETED &&
                    ProgressionEngine.epochDayFor(record.finishedEpochMs) == todayEpochDay
            }
            .sumOf { it.durationMinutes.coerceAtLeast(0) }

        val rankStatus = ProgressionEngine.computeRank(progress.totalXp, currentTheme)
        val completionRate = ProgressionEngine.computeCompletionRate(progress)

        MonarchUiState(
            activeSession = active,
            progress = progress,
            settings = settings,
            planner = planner,
            selectedDateIso = transient.selectedDateIso,
            todayTasks = todayTasks,
            dueReviews = dueReviews,
            currentTheme = currentTheme,
            allThemes = allThemes,
            globalQuotes = effectiveConfig?.validQuotes.orEmpty(),
            rankStatus = rankStatus,
            dailyQuests = dailyQuests,
            todayMinutes = todayMinutes,
            completionRate = completionRate,
            updateNotice = effectiveConfig?.updateNotice,
            lastConfigFetchEpochMs = settings.lastConfigFetchEpochMs,
            isAccessibilityEnabled = perms.isAccessibilityEnabled,
            isDndGranted = perms.isDndGranted,
            isDeviceAdminActive = perms.isDeviceAdminActive,
            hasPostNotifications = perms.hasPostNotifications,
            canScheduleExactAlarms = perms.canScheduleExactAlarms,
            isRefreshingConfig = transient.isRefreshingConfig,
            statusMessage = transient.statusMessage,
            statusIsError = transient.statusIsError,
            showPinSetupDialog = transient.showPinSetupDialog,
            showDisclosureDialog = transient.showDisclosureDialog,
            pendingLinkedTaskId = transient.pendingLinkedTaskId,
            pendingLinkedTopicId = transient.pendingLinkedTopicId,
            pendingDurationMinutes = transient.pendingDurationMinutes,
            pendingLabel = transient.pendingLabel,
            pendingFocusRequestSeq = transient.pendingFocusRequestSeq
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = MonarchUiState(
            isAccessibilityEnabled = permissionsFlow.value.isAccessibilityEnabled,
            isDndGranted = permissionsFlow.value.isDndGranted,
            isDeviceAdminActive = permissionsFlow.value.isDeviceAdminActive,
            hasPostNotifications = permissionsFlow.value.hasPostNotifications,
            canScheduleExactAlarms = permissionsFlow.value.canScheduleExactAlarms
        )
    )

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val bundled = remoteConfigRepo.loadBundledDefault(appContext).getOrNull()
            bundledConfigFlow.value = bundled
        }
        refreshPermissions()
    }

    // --- Theme & Remote Config ---

    fun selectTheme(themeId: String) {
        viewModelScope.launch {
            repo.setSelectedTheme(themeId)
            val themeName = uiState.value.allThemes.firstOrNull { it.id == themeId }?.name
                ?: BuiltInThemes.byId(themeId).name
            postStatus("Applied $themeName theme.")
        }
    }

    fun refreshRemoteConfig(customUrl: String? = null) {
        if (transientFlow.value.isRefreshingConfig) return

        viewModelScope.launch {
            val currentSettings = repo.getSettings()
            val candidateUrl = (customUrl ?: currentSettings.remoteFeedUrl).trim()

            if (customUrl != null) {
                if (candidateUrl.isNotEmpty() && !RemoteConfigValidator.isValidHttpsUrl(candidateUrl)) {
                    postStatus("Feed URL must be a valid https:// address.", isError = true)
                    return@launch
                }
                repo.setRemoteFeedUrl(candidateUrl)
            }

            if (candidateUrl.isEmpty()) {
                transientFlow.update { it.copy(isRefreshingConfig = true, statusMessage = null) }
                val bundled = withContext(Dispatchers.IO) {
                    remoteConfigRepo.loadBundledDefault(appContext)
                }
                transientFlow.update { it.copy(isRefreshingConfig = false) }
                bundled.onSuccess { validated ->
                    bundledConfigFlow.value = validated
                    postStatus("Bundled feed loaded (${validated.validThemes.size} bonus theme). Add an HTTPS URL for live updates.")
                }.onFailure { err ->
                    postStatus(err.message ?: "Unable to read bundled config.", isError = true)
                }
                return@launch
            }

            if (!RemoteConfigValidator.isValidHttpsUrl(candidateUrl)) {
                postStatus("Remote config URL must start with https://.", isError = true)
                return@launch
            }

            transientFlow.update { it.copy(isRefreshingConfig = true, statusMessage = null) }
            val result = remoteConfigRepo.fetchRemoteConfigWithRaw(candidateUrl)
            transientFlow.update { it.copy(isRefreshingConfig = false) }

            result.onSuccess { (rawJson, validated) ->
                repo.saveCachedRemoteConfig(rawJson, System.currentTimeMillis())
                val updateText = validated.updateNotice?.let { " • Update v${it.latestVersionName} available" }.orEmpty()
                postStatus("Feed updated: ${validated.validThemes.size} remote theme(s), ${validated.validQuotes.size} quote(s)$updateText.")
            }.onFailure { error ->
                postStatus("Feed refresh failed: ${error.message ?: "Check HTTPS URL and network."}", isError = true)
            }
        }
    }

    // --- Tasks & Day-by-Day Calendar ---

    fun selectDate(dateIso: String) {
        transientFlow.update { it.copy(selectedDateIso = dateIso) }
    }

    fun upsertTask(task: TaskItem) {
        viewModelScope.launch {
            repo.upsertTask(task)
            if (task.reminderEnabled && !task.completed) {
                ReminderScheduler.scheduleTaskReminder(appContext, task)
                val exact = ReminderScheduler.canScheduleExactAlarms(appContext)
                val suffix = if (exact) "" else " (enable Exact Alarms in Shield for precision)"
                postStatus("Saved \"${task.title.trim()}\"$suffix.")
            } else {
                ReminderScheduler.cancelTaskReminder(appContext, task.id)
                ReminderScheduler.cancelTaskNotification(appContext, task.id)
                postStatus("Saved \"${task.title.trim()}\".")
            }
        }
    }

    fun toggleTaskCompleted(taskId: String) {
        viewModelScope.launch {
            val updated = repo.toggleTaskCompleted(taskId) ?: return@launch
            ReminderScheduler.cancelTaskNotification(appContext, taskId)
            if (updated.completed) {
                ReminderScheduler.cancelTaskReminder(appContext, taskId)
                ReminderScheduler.rescheduleAll(appContext)
                postStatus("Task completed (+${PlannerEngine.TASK_COMPLETE_XP} XP).")
            } else {
                ReminderScheduler.scheduleTaskReminder(appContext, updated)
            }
        }
    }

    fun toggleSubTask(taskId: String, subTaskId: String) {
        viewModelScope.launch {
            repo.toggleSubTask(taskId, subTaskId)
        }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            ReminderScheduler.cancelTaskReminder(appContext, taskId)
            ReminderScheduler.cancelTaskNotification(appContext, taskId)
            repo.deleteTask(taskId)
            postStatus("Task removed.")
        }
    }

    fun addTaskList(name: String) {
        viewModelScope.launch {
            repo.addTaskList(name)
            postStatus("Added list \"${name.trim()}\".")
        }
    }

    /**
     * Serializes all local tasks into an RFC 5545 `.ics` string for Google Calendar export.
     */
    fun buildTasksIcsExport(): String {
        val snapshot = uiState.value.planner
        return IcsCalendarCodec.exportToIcs(
            tasks = snapshot.tasks,
            topics = snapshot.topics
        )
    }

    /**
     * Parses an imported `.ics` file, persists deduplicated tasks, and reschedules reminders.
     */
    fun importTasksFromIcs(icsContent: String) {
        viewModelScope.launch {
            val parsed = withContext(Dispatchers.IO) {
                IcsCalendarCodec.importFromIcs(icsContent)
            }
            if (parsed.isEmpty()) {
                postStatus("No valid events found in .ics file.", isError = true)
                return@launch
            }
            val importedCount = repo.importTasks(parsed)
            if (importedCount > 0) {
                ReminderScheduler.rescheduleAll(appContext)
                postStatus("Imported $importedCount task(s) from .ics.")
            } else {
                postStatus("No new tasks found in .ics (duplicates skipped).")
            }
        }
    }

    fun queueTaskForFocus(task: TaskItem) {
        transientFlow.update {
            it.copy(
                pendingLinkedTaskId = task.id,
                pendingLinkedTopicId = task.linkedTopicId,
                pendingDurationMinutes = task.durationMinutes.coerceIn(1, 240),
                pendingLabel = task.title.trim().take(60),
                pendingFocusRequestSeq = it.pendingFocusRequestSeq + 1L
            )
        }
    }

    fun queueTopicForFocus(topic: LearningTopic) {
        transientFlow.update {
            it.copy(
                pendingLinkedTaskId = null,
                pendingLinkedTopicId = topic.id,
                pendingDurationMinutes = topic.dailyGoalMinutes.coerceIn(15, 90),
                pendingLabel = topic.name.trim().take(60),
                pendingFocusRequestSeq = it.pendingFocusRequestSeq + 1L
            )
        }
    }

    fun applyNotificationFocusIntent(
        taskId: String?,
        taskTitle: String?,
        durationMinutes: Int
    ) {
        if (taskId.isNullOrBlank() && taskTitle.isNullOrBlank()) return
        viewModelScope.launch {
            val matchedTask = taskId?.takeIf { it.isNotBlank() }?.let { id ->
                repo.getPlanner().tasks.firstOrNull { it.id == id }
            }
            val resolvedDuration = (matchedTask?.durationMinutes ?: durationMinutes).coerceIn(1, 240)
            val resolvedLabel = (matchedTask?.title ?: taskTitle.orEmpty()).trim().take(60)
                .ifBlank { "Focused Task" }
            transientFlow.update {
                it.copy(
                    pendingLinkedTaskId = taskId?.takeIf { id -> id.isNotBlank() },
                    pendingLinkedTopicId = matchedTask?.linkedTopicId,
                    pendingDurationMinutes = resolvedDuration,
                    pendingLabel = resolvedLabel,
                    pendingFocusRequestSeq = it.pendingFocusRequestSeq + 1L
                )
            }
        }
    }

    fun clearPendingFocusLink() {
        transientFlow.update {
            it.copy(
                pendingLinkedTaskId = null,
                pendingLinkedTopicId = null,
                pendingDurationMinutes = null,
                pendingLabel = null
            )
        }
    }

    // --- Self-Learning & Spaced Repetition ---

    fun upsertTopic(topic: LearningTopic) {
        viewModelScope.launch {
            repo.upsertTopic(topic)
            postStatus("Saved topic \"${topic.name.trim()}\".")
        }
    }

    fun deleteTopic(topicId: String) {
        viewModelScope.launch {
            repo.deleteTopic(topicId)
            if (transientFlow.value.pendingLinkedTopicId == topicId) {
                transientFlow.update { it.copy(pendingLinkedTopicId = null) }
            }
            postStatus("Topic removed.")
        }
    }

    fun addLearningNote(
        topicId: String,
        title: String,
        takeaway: String,
        sessionId: String? = null
    ) {
        viewModelScope.launch {
            repo.addLearningNote(
                topicId = topicId,
                title = title,
                takeaway = takeaway,
                sessionId = sessionId
            )
            postStatus("Saved takeaway for Day 1 review.")
        }
    }

    fun markNoteReviewed(noteId: String) {
        viewModelScope.launch {
            val previousStage = repo.getPlanner().learningNotes.firstOrNull { it.id == noteId }?.stage
            val updated = repo.markNoteReviewed(noteId) ?: return@launch
            val stageLabel = when (updated.stage) {
                com.monarchfocus.app.core.model.ReviewStage.DAY_1 -> "Day 1"
                com.monarchfocus.app.core.model.ReviewStage.DAY_3 -> "Day 3"
                com.monarchfocus.app.core.model.ReviewStage.DAY_7 -> "Day 7"
                com.monarchfocus.app.core.model.ReviewStage.MASTERED -> "Mastered"
            }
            val xpNote = if (previousStage != com.monarchfocus.app.core.model.ReviewStage.MASTERED) {
                " (+${PlannerEngine.REVIEW_COMPLETE_XP} XP)"
            } else {
                ""
            }
            postStatus("Reviewed -> $stageLabel$xpNote.")
        }
    }

    fun deleteLearningNote(noteId: String) {
        viewModelScope.launch {
            repo.deleteLearningNote(noteId)
            postStatus("Takeaway removed.")
        }
    }

    // --- PIN, Disclosure & Settings ---

    suspend fun savePin(pin: String): Boolean {
        if (!PinHasher.isValidPinInput(pin)) {
            return false
        }
        return try {
            repo.setPin(pin)
            postStatus("Emergency exit PIN saved securely on-device.")
            true
        } catch (_: Exception) {
            postStatus("Failed to save emergency exit PIN.", isError = true)
            false
        }
    }

    suspend fun verifyPin(pin: String): Boolean {
        return repo.verifyPin(pin)
    }

    fun openPinSetupDialog() {
        transientFlow.update { it.copy(showPinSetupDialog = true) }
    }

    fun dismissPinSetupDialog() {
        transientFlow.update { it.copy(showPinSetupDialog = false) }
    }

    fun openAccessibilityDisclosure() {
        transientFlow.update { it.copy(showDisclosureDialog = true) }
    }

    fun dismissAccessibilityDisclosure() {
        transientFlow.update { it.copy(showDisclosureDialog = false) }
    }

    fun acceptAccessibilityDisclosure(context: Context) {
        viewModelScope.launch {
            repo.setAccessibilityDisclosureAccepted(true)
            FocusGuardService.notifyDisclosureChanged(true)
            transientFlow.update { it.copy(showDisclosureDialog = false) }
            LockHelper.openAccessibilitySettings(context)
        }
    }

    fun declineAccessibilityDisclosure() {
        viewModelScope.launch {
            repo.setAccessibilityDisclosureAccepted(false)
            FocusGuardService.notifyDisclosureChanged(false)
            transientFlow.update { it.copy(showDisclosureDialog = false) }
            postStatus("Using Basic Screen Pinning mode. You can opt into Focus Guard anytime in Shield.")
        }
    }

    fun toggleAutoDnd(enabled: Boolean) {
        viewModelScope.launch {
            repo.setAutoDndEnabled(enabled)
            val granted = DndController.hasPolicyAccess(appContext)
            refreshPermissions()
            if (enabled && !granted) {
                postStatus("Grant Do Not Disturb access in Shield to silence non-call alerts during focus.")
            } else if (enabled) {
                postStatus("Calls-only DND will activate automatically during focus sessions.")
            } else {
                postStatus("Auto Do Not Disturb disabled.")
            }
        }
    }

    fun setMorningDigest(enabled: Boolean, minuteOfDay: Int) {
        viewModelScope.launch {
            repo.setMorningDigest(enabled, minuteOfDay)
            ReminderScheduler.scheduleMorningDigest(appContext, enabled, minuteOfDay)
            if (enabled) {
                postStatus("Morning digest scheduled for ${PlannerEngine.formatMinuteOfDay(minuteOfDay)}.")
            } else {
                postStatus("Morning plan digest disabled.")
            }
        }
    }

    fun setAnimationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repo.setAnimationsEnabled(enabled)
            postStatus(if (enabled) "Motion animations enabled." else "Reduced motion mode enabled.")
        }
    }

    fun setStrictModeDefault(enabled: Boolean) {
        viewModelScope.launch {
            repo.setStrictModeDefault(enabled)
            postStatus(
                if (enabled) "Strict Lock set as default for new sessions."
                else "Standard PIN-protected exit set as default."
            )
        }
    }

    // --- Focus Lock Start ---

    /**
     * Starts a user-initiated focus session. Non-strict sessions require an Emergency Exit PIN
     * configured beforehand; Strict Lock sessions can start directly after user confirmation.
     */
    fun startFocusSession(
        context: Context,
        durationMinutes: Int,
        label: String,
        strictNoExit: Boolean = false,
        linkedTaskId: String? = null,
        linkedTopicId: String? = null
    ) {
        viewModelScope.launch {
            if (!strictNoExit && !repo.hasPin()) {
                transientFlow.update {
                    it.copy(
                        showPinSetupDialog = true,
                        statusMessage = "Set an Emergency Exit PIN before entering standard Focus Lock.",
                        statusIsError = false
                    )
                }
                return@launch
            }

            val settings = repo.getSettings()
            val themeId = uiState.value.currentTheme.id
            val priorFilter = if (settings.autoDndEnabled && DndController.hasPolicyAccess(appContext)) {
                DndController.enableCallsOnlyMode(appContext)
            } else {
                null
            }
            val dndApplied = priorFilter != null

            val session = repo.startSession(
                durationMinutes = durationMinutes.coerceIn(1, 240),
                themeId = themeId,
                label = label,
                priorInterruptionFilter = priorFilter,
                dndApplied = dndApplied,
                strictNoExit = strictNoExit,
                linkedTaskId = linkedTaskId,
                linkedTopicId = linkedTopicId
            )
            clearPendingFocusLink()
            FocusGuardService.notifySessionChanged(session)
            FocusTimerService.start(appContext)
            LockHelper.openLockScreen(context)
        }
    }

    fun refreshPermissions() {
        permissionsFlow.value = readPermissionsSnapshot()
    }

    fun clearStatusMessage() {
        transientFlow.update { it.copy(statusMessage = null, statusIsError = false) }
    }

    fun postStatus(message: String, isError: Boolean = false) {
        transientFlow.update { it.copy(statusMessage = message, statusIsError = isError) }
    }

    fun openExternalHttpsUrl(context: Context, url: String) {
        val trimmed = url.trim()
        if (!RemoteConfigValidator.isValidHttpsUrl(trimmed)) {
            postStatus("Blocked non-HTTPS link.", isError = true)
            return
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(trimmed)).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            postStatus("No browser found to open link.", isError = true)
        } catch (_: SecurityException) {
            postStatus("Unable to open external link.", isError = true)
        }
    }

    private fun readPermissionsSnapshot(): PermissionReadiness {
        val notificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return PermissionReadiness(
            isAccessibilityEnabled = LockHelper.isAccessibilityServiceEnabled(appContext),
            isDndGranted = DndController.hasPolicyAccess(appContext),
            isDeviceAdminActive = LockHelper.isDeviceAdminActive(appContext),
            hasPostNotifications = notificationsGranted,
            canScheduleExactAlarms = ReminderScheduler.canScheduleExactAlarms(appContext)
        )
    }
}
