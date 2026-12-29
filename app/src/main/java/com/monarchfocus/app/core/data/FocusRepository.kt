package com.monarchfocus.app.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.monarchfocus.app.core.model.ActiveSessionState
import com.monarchfocus.app.core.model.AppSettings
import com.monarchfocus.app.core.model.ExitMethod
import com.monarchfocus.app.core.model.FocusSessionRecord
import com.monarchfocus.app.core.model.LearningNote
import com.monarchfocus.app.core.model.LearningTopic
import com.monarchfocus.app.core.model.PinCredential
import com.monarchfocus.app.core.model.PlannerSnapshot
import com.monarchfocus.app.core.model.ReviewStage
import com.monarchfocus.app.core.model.SessionStatus
import com.monarchfocus.app.core.model.TaskItem
import com.monarchfocus.app.core.model.UserProgress
import com.monarchfocus.app.core.planner.PlannerEngine
import com.monarchfocus.app.core.progression.ProgressionEngine
import com.monarchfocus.app.core.remote.RemoteConfigValidator
import com.monarchfocus.app.core.security.PinHasher
import com.monarchfocus.app.core.theme.BuiltInThemes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException
import java.util.Locale
import java.util.UUID

private val Context.monarchFocusDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "monarch_focus_prefs"
)

/**
 * Thread-safe singleton repository backed by a single Preferences DataStore (`monarch_focus_prefs`).
 *
 * All state mutations run atomically inside DataStore `edit` blocks so foreground service,
 * boot receiver, reminder receiver, and UI callers cannot race on session completion or XP updates.
 */
class FocusRepository private constructor(context: Context) {
    private val appContext: Context = context.applicationContext
    private val dataStore: DataStore<Preferences> = appContext.monarchFocusDataStore

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val safePreferencesFlow: Flow<Preferences> = dataStore.data.catch { error ->
        if (error is IOException) {
            emit(emptyPreferences())
        } else {
            throw error
        }
    }

    val activeSessionFlow: Flow<ActiveSessionState?> = safePreferencesFlow.map { prefs ->
        decodeActiveSession(prefs)
    }

    val progressFlow: Flow<UserProgress> = safePreferencesFlow.map { prefs ->
        decodeProgress(prefs)
    }

    val plannerFlow: Flow<PlannerSnapshot> = safePreferencesFlow.map { prefs ->
        decodePlanner(prefs)
    }

    val settingsFlow: Flow<AppSettings> = safePreferencesFlow.map { prefs ->
        AppSettings(
            selectedThemeId = prefs[KEY_SELECTED_THEME_ID] ?: BuiltInThemes.DEFAULT_THEME_ID,
            accessibilityDisclosureAccepted = prefs[KEY_ACCESSIBILITY_DISCLOSURE_ACCEPTED] ?: false,
            autoDndEnabled = prefs[KEY_AUTO_DND_ENABLED] ?: false,
            remoteFeedUrl = prefs[KEY_REMOTE_FEED_URL] ?: "",
            hasPinConfigured = decodePinCredential(prefs) != null,
            onboardingSeen = prefs[KEY_ONBOARDING_SEEN] ?: false,
            cachedRemoteConfigJson = prefs[KEY_CACHED_REMOTE_CONFIG_JSON],
            lastConfigFetchEpochMs = prefs[KEY_LAST_CONFIG_FETCH_EPOCH_MS] ?: 0L,
            morningDigestEnabled = prefs[KEY_MORNING_DIGEST_ENABLED] ?: false,
            morningDigestMinuteOfDay = (prefs[KEY_MORNING_DIGEST_MIN] ?: DEFAULT_MORNING_DIGEST_MIN)
                .coerceIn(0, MAX_MINUTE_OF_DAY),
            animationsEnabled = prefs[KEY_ANIMATIONS_ENABLED] ?: true,
            strictModeDefault = prefs[KEY_STRICT_DEFAULT] ?: false
        )
    }

    suspend fun getActiveSession(): ActiveSessionState? = activeSessionFlow.first()

    suspend fun getProgress(): UserProgress = progressFlow.first()

    suspend fun getPlanner(): PlannerSnapshot = plannerFlow.first()

    suspend fun getSettings(): AppSettings = settingsFlow.first()

    /**
     * Persists a new active focus session and returns it.
     */
    suspend fun startSession(
        durationMinutes: Int,
        themeId: String,
        label: String,
        priorInterruptionFilter: Int?,
        dndApplied: Boolean,
        strictNoExit: Boolean = false,
        linkedTaskId: String? = null,
        linkedTopicId: String? = null
    ): ActiveSessionState {
        require(durationMinutes in MIN_DURATION_MINUTES..MAX_DURATION_MINUTES) {
            "Duration must be between $MIN_DURATION_MINUTES and $MAX_DURATION_MINUTES minutes."
        }
        val now = System.currentTimeMillis()
        val session = ActiveSessionState(
            sessionId = UUID.randomUUID().toString(),
            startEpochMs = now,
            targetEndEpochMs = now + durationMinutes * MILLIS_PER_MINUTE,
            durationMinutes = durationMinutes,
            themeId = themeId.trim().ifBlank { BuiltInThemes.DEFAULT_THEME_ID },
            label = label.trim().take(MAX_LABEL_LENGTH).ifBlank { DEFAULT_SESSION_LABEL },
            priorInterruptionFilter = priorInterruptionFilter,
            dndApplied = dndApplied,
            strictNoExit = strictNoExit,
            linkedTaskId = linkedTaskId?.trim()?.takeIf { it.isNotEmpty() },
            linkedTopicId = linkedTopicId?.trim()?.takeIf { it.isNotEmpty() }
        )
        dataStore.edit { prefs ->
            prefs[KEY_ACTIVE_SESSION_JSON] = json.encodeToString(session)
        }
        return session
    }

    /**
     * Atomically completes the active session, updates XP, streak, daily quests, history,
     * and linked learning topic minutes, returning `(record, totalXpAwardedIncludingQuests)`
     * or null if no active session exists.
     */
    suspend fun completeActiveSession(
        finishedEpochMs: Long,
        exitMethod: ExitMethod = ExitMethod.TIMER_COMPLETE
    ): Pair<FocusSessionRecord, Int>? {
        var result: Pair<FocusSessionRecord, Int>? = null
        dataStore.edit { prefs ->
            result = null
            val active = decodeActiveSession(prefs) ?: return@edit
            val progress = decodeProgress(prefs)
            val sessionXp = ProgressionEngine.computeSessionXp(
                durationMinutes = active.durationMinutes,
                currentStreak = progress.currentStreak,
                status = SessionStatus.COMPLETED
            )
            val record = FocusSessionRecord(
                id = active.sessionId,
                startEpochMs = active.startEpochMs,
                targetEndEpochMs = active.targetEndEpochMs,
                finishedEpochMs = finishedEpochMs,
                durationMinutes = active.durationMinutes,
                themeId = active.themeId,
                label = active.label,
                status = SessionStatus.COMPLETED,
                xpAwarded = sessionXp,
                exitMethod = exitMethod,
                strictNoExit = active.strictNoExit,
                linkedTaskId = active.linkedTaskId,
                linkedTopicId = active.linkedTopicId
            )
            val epochDay = ProgressionEngine.epochDayFor(finishedEpochMs)
            val (updatedProgress, totalXpAwarded) = ProgressionEngine.applyCompletion(
                current = progress,
                record = record,
                epochDay = epochDay
            )
            prefs.remove(KEY_ACTIVE_SESSION_JSON)
            prefs[KEY_USER_PROGRESS_JSON] = json.encodeToString(updatedProgress)

            val topicId = active.linkedTopicId
            if (topicId != null) {
                val planner = decodePlanner(prefs)
                var topicMatched = false
                val updatedTopics = planner.topics.map { topic ->
                    if (topic.id == topicId) {
                        topicMatched = true
                        topic.copy(
                            totalMinutesLogged = topic.totalMinutesLogged + active.durationMinutes.coerceAtLeast(0)
                        )
                    } else {
                        topic
                    }
                }
                if (topicMatched) {
                    prefs[KEY_PLANNER_JSON] = json.encodeToString(planner.copy(topics = updatedTopics))
                }
            }

            result = record to totalXpAwarded
        }
        return result
    }

    /**
     * Atomically marks the active session abandoned, resets the streak to zero,
     * and clears active session state. Returns null if no active session exists.
     */
    suspend fun abandonActiveSession(finishedEpochMs: Long): FocusSessionRecord? {
        var result: FocusSessionRecord? = null
        dataStore.edit { prefs ->
            result = null
            val active = decodeActiveSession(prefs) ?: return@edit
            val progress = decodeProgress(prefs)
            val record = FocusSessionRecord(
                id = active.sessionId,
                startEpochMs = active.startEpochMs,
                targetEndEpochMs = active.targetEndEpochMs,
                finishedEpochMs = finishedEpochMs,
                durationMinutes = active.durationMinutes,
                themeId = active.themeId,
                label = active.label,
                status = SessionStatus.ABANDONED,
                xpAwarded = 0,
                exitMethod = ExitMethod.EMERGENCY_HOLD_PIN,
                strictNoExit = active.strictNoExit,
                linkedTaskId = active.linkedTaskId,
                linkedTopicId = active.linkedTopicId
            )
            val updatedProgress = ProgressionEngine.applyAbandonment(progress, record)
            prefs.remove(KEY_ACTIVE_SESSION_JSON)
            prefs[KEY_USER_PROGRESS_JSON] = json.encodeToString(updatedProgress)
            result = record
        }
        return result
    }

    /**
     * Inserts or updates [task] inside the local planner snapshot.
     */
    suspend fun upsertTask(task: TaskItem) {
        val cleanTitle = task.title.trim().take(MAX_TASK_TITLE_LENGTH)
        if (cleanTitle.isEmpty()) {
            return
        }
        val cleanListName = task.listName.trim().take(MAX_LIST_NAME_LENGTH)
            .ifBlank { DEFAULT_TASK_LIST }
        val sanitizedTask = task.copy(
            id = task.id.trim().ifBlank { UUID.randomUUID().toString() },
            title = cleanTitle,
            notes = task.notes.trim().take(MAX_TASK_NOTES_LENGTH),
            dateIso = task.dateIso.trim(),
            startMinuteOfDay = task.startMinuteOfDay?.coerceIn(0, MAX_MINUTE_OF_DAY),
            durationMinutes = task.durationMinutes.coerceIn(MIN_DURATION_MINUTES, MAX_DURATION_MINUTES),
            listName = cleanListName,
            linkedTopicId = task.linkedTopicId?.trim()?.takeIf { it.isNotEmpty() }
        )
        dataStore.edit { prefs ->
            val planner = decodePlanner(prefs)
            val exists = planner.tasks.any { it.id == sanitizedTask.id }
            val updatedTasks = if (exists) {
                planner.tasks.map { if (it.id == sanitizedTask.id) sanitizedTask else it }
            } else {
                planner.tasks + sanitizedTask
            }
            val updatedLists = if (planner.lists.any { it.equals(cleanListName, ignoreCase = true) }) {
                planner.lists
            } else {
                planner.lists + cleanListName
            }
            prefs[KEY_PLANNER_JSON] = json.encodeToString(
                planner.copy(tasks = updatedTasks, lists = updatedLists)
            )
        }
    }

    /**
     * Toggles completion on [taskId]. When transitioning to completed, awards
     * [PlannerEngine.TASK_COMPLETE_XP] and schedules the next recurring occurrence if
     * `repeatRule != NONE` and no task with the same title already exists on that date.
     */
    suspend fun toggleTaskCompleted(
        taskId: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ): TaskItem? {
        var result: TaskItem? = null
        dataStore.edit { prefs ->
            result = null
            val planner = decodePlanner(prefs)
            val target = planner.tasks.firstOrNull { it.id == taskId } ?: return@edit
            val nowCompleted = !target.completed
            val updatedTarget = target.copy(
                completed = nowCompleted,
                completedEpochMs = if (nowCompleted) nowEpochMs else null
            )
            val updatedTasks = planner.tasks.map {
                if (it.id == taskId) updatedTarget else it
            }.toMutableList()

            if (nowCompleted) {
                val progress = decodeProgress(prefs)
                prefs[KEY_USER_PROGRESS_JSON] = json.encodeToString(
                    progress.copy(totalXp = progress.totalXp + PlannerEngine.TASK_COMPLETE_XP)
                )

                val nextDateIso = PlannerEngine.nextOccurrenceDateIso(
                    target.dateIso,
                    target.repeatRule
                )
                if (nextDateIso != null) {
                    val duplicateExists = updatedTasks.any {
                        it.dateIso == nextDateIso && it.title.equals(target.title, ignoreCase = true)
                    }
                    if (!duplicateExists) {
                        updatedTasks.add(
                            target.copy(
                                id = UUID.randomUUID().toString(),
                                dateIso = nextDateIso,
                                completed = false,
                                completedEpochMs = null,
                                subtasks = target.subtasks.map { it.copy(completed = false) },
                                createdEpochMs = nowEpochMs
                            )
                        )
                    }
                }
            }

            prefs[KEY_PLANNER_JSON] = json.encodeToString(planner.copy(tasks = updatedTasks))
            result = updatedTarget
        }
        return result
    }

    /**
     * Flips completion on a nested subtask belonging to [taskId].
     */
    suspend fun toggleSubTask(taskId: String, subTaskId: String) {
        dataStore.edit { prefs ->
            val planner = decodePlanner(prefs)
            val updatedTasks = planner.tasks.map { task ->
                if (task.id != taskId) {
                    task
                } else {
                    task.copy(
                        subtasks = task.subtasks.map { sub ->
                            if (sub.id == subTaskId) sub.copy(completed = !sub.completed) else sub
                        }
                    )
                }
            }
            prefs[KEY_PLANNER_JSON] = json.encodeToString(planner.copy(tasks = updatedTasks))
        }
    }

    suspend fun deleteTask(taskId: String) {
        dataStore.edit { prefs ->
            val planner = decodePlanner(prefs)
            val updatedTasks = planner.tasks.filterNot { it.id == taskId }
            if (updatedTasks.size != planner.tasks.size) {
                prefs[KEY_PLANNER_JSON] = json.encodeToString(planner.copy(tasks = updatedTasks))
            }
        }
    }

    /**
     * Imports [tasks] into the local planner, skipping blank titles/dates and deduplicating
     * against existing and in-batch tasks by `(title.trim().lowercase(), dateIso, startMinuteOfDay)`.
     * Adds any new list names to `planner.lists` and returns the exact count newly imported.
     */
    suspend fun importTasks(tasks: List<TaskItem>): Int {
        if (tasks.isEmpty()) {
            return 0
        }
        var importedCount = 0
        dataStore.edit { prefs ->
            importedCount = 0
            val planner = decodePlanner(prefs)
            val existingKeys = planner.tasks.mapTo(mutableSetOf()) { taskDedupKey(it) }
            val updatedTasks = planner.tasks.toMutableList()
            val updatedLists = planner.lists.toMutableList()

            for (rawTask in tasks) {
                val cleanTitle = rawTask.title.trim().take(MAX_TASK_TITLE_LENGTH)
                val cleanDateIso = rawTask.dateIso.trim()
                if (cleanTitle.isEmpty() || cleanDateIso.isEmpty()) {
                    continue
                }
                val cleanListName = rawTask.listName.trim().take(MAX_LIST_NAME_LENGTH)
                    .ifBlank { DEFAULT_TASK_LIST }
                val sanitized = rawTask.copy(
                    id = rawTask.id.trim().ifBlank { UUID.randomUUID().toString() },
                    title = cleanTitle,
                    notes = rawTask.notes.trim().take(MAX_TASK_NOTES_LENGTH),
                    dateIso = cleanDateIso,
                    startMinuteOfDay = rawTask.startMinuteOfDay?.coerceIn(0, MAX_MINUTE_OF_DAY),
                    durationMinutes = rawTask.durationMinutes.coerceIn(
                        MIN_DURATION_MINUTES,
                        MAX_DURATION_MINUTES
                    ),
                    listName = cleanListName,
                    linkedTopicId = rawTask.linkedTopicId?.trim()?.takeIf { it.isNotEmpty() }
                )
                if (!existingKeys.add(taskDedupKey(sanitized))) {
                    continue
                }
                val finalTask = if (updatedTasks.any { it.id == sanitized.id }) {
                    sanitized.copy(id = UUID.randomUUID().toString())
                } else {
                    sanitized
                }
                updatedTasks.add(finalTask)
                if (updatedLists.none { it.equals(cleanListName, ignoreCase = true) }) {
                    updatedLists.add(cleanListName)
                }
                importedCount += 1
            }

            if (importedCount > 0) {
                prefs[KEY_PLANNER_JSON] = json.encodeToString(
                    planner.copy(tasks = updatedTasks, lists = updatedLists)
                )
            }
        }
        return importedCount
    }

    private fun taskDedupKey(task: TaskItem): Triple<String, String, Int?> {
        return Triple(
            task.title.trim().lowercase(Locale.ROOT),
            task.dateIso.trim(),
            task.startMinuteOfDay
        )
    }

    suspend fun addTaskList(name: String) {
        val cleanName = name.trim().take(MAX_LIST_NAME_LENGTH)
        if (cleanName.isEmpty()) {
            return
        }
        dataStore.edit { prefs ->
            val planner = decodePlanner(prefs)
            if (planner.lists.none { it.equals(cleanName, ignoreCase = true) }) {
                prefs[KEY_PLANNER_JSON] = json.encodeToString(
                    planner.copy(lists = planner.lists + cleanName)
                )
            }
        }
    }

    suspend fun upsertTopic(topic: LearningTopic) {
        val cleanName = topic.name.trim().take(MAX_TOPIC_NAME_LENGTH)
        if (cleanName.isEmpty()) {
            return
        }
        val cleanColor = RemoteConfigValidator.normalizeHexColor(topic.colorHex) ?: DEFAULT_TOPIC_COLOR_HEX
        val sanitizedTopic = topic.copy(
            id = topic.id.trim().ifBlank { UUID.randomUUID().toString() },
            name = cleanName,
            colorHex = cleanColor,
            dailyGoalMinutes = topic.dailyGoalMinutes.coerceIn(5, MAX_TOPIC_GOAL_MINUTES),
            totalMinutesLogged = topic.totalMinutesLogged.coerceAtLeast(0)
        )
        dataStore.edit { prefs ->
            val planner = decodePlanner(prefs)
            val exists = planner.topics.any { it.id == sanitizedTopic.id }
            val updatedTopics = if (exists) {
                planner.topics.map { if (it.id == sanitizedTopic.id) sanitizedTopic else it }
            } else {
                planner.topics + sanitizedTopic
            }
            prefs[KEY_PLANNER_JSON] = json.encodeToString(planner.copy(topics = updatedTopics))
        }
    }

    suspend fun deleteTopic(topicId: String) {
        dataStore.edit { prefs ->
            val planner = decodePlanner(prefs)
            val updatedTopics = planner.topics.filterNot { it.id == topicId }
            val updatedNotes = planner.learningNotes.filterNot { it.topicId == topicId }
            val updatedTasks = planner.tasks.map { task ->
                if (task.linkedTopicId == topicId) task.copy(linkedTopicId = null) else task
            }
            prefs[KEY_PLANNER_JSON] = json.encodeToString(
                planner.copy(
                    tasks = updatedTasks,
                    topics = updatedTopics,
                    learningNotes = updatedNotes
                )
            )
        }
    }

    /**
     * Adds a spaced-repetition takeaway note scheduled for initial review tomorrow (`DAY_1`).
     */
    suspend fun addLearningNote(
        topicId: String,
        title: String,
        takeaway: String,
        sessionId: String? = null
    ): LearningNote {
        val todayEpochDay = ProgressionEngine.epochDayFor(System.currentTimeMillis())
        val note = LearningNote(
            id = UUID.randomUUID().toString(),
            topicId = topicId.trim(),
            title = title.trim().take(MAX_NOTE_TITLE_LENGTH).ifBlank { DEFAULT_NOTE_TITLE },
            takeaway = takeaway.trim().take(MAX_NOTE_TAKEAWAY_LENGTH),
            createdEpochDay = todayEpochDay,
            nextReviewEpochDay = todayEpochDay + ReviewStage.DAY_1.intervalDays,
            stage = ReviewStage.DAY_1,
            sessionId = sessionId?.trim()?.takeIf { it.isNotEmpty() }
        )
        dataStore.edit { prefs ->
            val planner = decodePlanner(prefs)
            prefs[KEY_PLANNER_JSON] = json.encodeToString(
                planner.copy(learningNotes = listOf(note) + planner.learningNotes)
            )
        }
        return note
    }

    /**
     * Advances [noteId] to the next spaced-repetition stage and awards
     * [PlannerEngine.REVIEW_COMPLETE_XP] if it was not already mastered.
     */
    suspend fun markNoteReviewed(noteId: String): LearningNote? {
        var result: LearningNote? = null
        dataStore.edit { prefs ->
            result = null
            val planner = decodePlanner(prefs)
            val target = planner.learningNotes.firstOrNull { it.id == noteId } ?: return@edit
            val todayEpochDay = ProgressionEngine.epochDayFor(System.currentTimeMillis())
            val (nextStage, nextReviewDay) = PlannerEngine.advanceReviewStage(
                target.stage,
                todayEpochDay
            )
            val updatedNote = target.copy(
                stage = nextStage,
                nextReviewEpochDay = nextReviewDay
            )
            val updatedNotes = planner.learningNotes.map {
                if (it.id == noteId) updatedNote else it
            }
            prefs[KEY_PLANNER_JSON] = json.encodeToString(planner.copy(learningNotes = updatedNotes))

            if (target.stage != ReviewStage.MASTERED) {
                val progress = decodeProgress(prefs)
                prefs[KEY_USER_PROGRESS_JSON] = json.encodeToString(
                    progress.copy(totalXp = progress.totalXp + PlannerEngine.REVIEW_COMPLETE_XP)
                )
            }
            result = updatedNote
        }
        return result
    }

    suspend fun deleteLearningNote(noteId: String) {
        dataStore.edit { prefs ->
            val planner = decodePlanner(prefs)
            val updatedNotes = planner.learningNotes.filterNot { it.id == noteId }
            if (updatedNotes.size != planner.learningNotes.size) {
                prefs[KEY_PLANNER_JSON] = json.encodeToString(
                    planner.copy(learningNotes = updatedNotes)
                )
            }
        }
    }

    suspend fun hasAcceptedAccessibilityDisclosure(): Boolean {
        return safePreferencesFlow.first()[KEY_ACCESSIBILITY_DISCLOSURE_ACCEPTED] ?: false
    }

    suspend fun setAccessibilityDisclosureAccepted(accepted: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_ACCESSIBILITY_DISCLOSURE_ACCEPTED] = accepted
        }
    }

    suspend fun setSelectedTheme(themeId: String) {
        val cleanId = themeId.trim().ifBlank { BuiltInThemes.DEFAULT_THEME_ID }
        dataStore.edit { prefs ->
            prefs[KEY_SELECTED_THEME_ID] = cleanId
        }
    }

    suspend fun setPin(pin: String) {
        val credential = PinHasher.hash(pin)
        dataStore.edit { prefs ->
            prefs[KEY_PIN_CREDENTIAL_JSON] = json.encodeToString(credential)
        }
    }

    suspend fun verifyPin(pin: String): Boolean {
        val credential = decodePinCredential(safePreferencesFlow.first()) ?: return false
        return PinHasher.verify(pin, credential)
    }

    suspend fun hasPin(): Boolean {
        return decodePinCredential(safePreferencesFlow.first()) != null
    }

    suspend fun setAutoDndEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_AUTO_DND_ENABLED] = enabled
        }
    }

    suspend fun setRemoteFeedUrl(url: String) {
        val trimmed = url.trim()
        dataStore.edit { prefs ->
            prefs[KEY_REMOTE_FEED_URL] = trimmed
        }
    }

    suspend fun setOnboardingSeen(seen: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_ONBOARDING_SEEN] = seen
        }
    }

    suspend fun saveCachedRemoteConfig(json: String, fetchedEpochMs: Long) {
        dataStore.edit { prefs ->
            prefs[KEY_CACHED_REMOTE_CONFIG_JSON] = json
            prefs[KEY_LAST_CONFIG_FETCH_EPOCH_MS] = fetchedEpochMs
        }
    }

    suspend fun setMorningDigest(enabled: Boolean, minuteOfDay: Int) {
        dataStore.edit { prefs ->
            prefs[KEY_MORNING_DIGEST_ENABLED] = enabled
            prefs[KEY_MORNING_DIGEST_MIN] = minuteOfDay.coerceIn(0, MAX_MINUTE_OF_DAY)
        }
    }

    suspend fun setAnimationsEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_ANIMATIONS_ENABLED] = enabled
        }
    }

    suspend fun setStrictModeDefault(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_STRICT_DEFAULT] = enabled
        }
    }

    private fun decodeActiveSession(prefs: Preferences): ActiveSessionState? {
        val raw = prefs[KEY_ACTIVE_SESSION_JSON] ?: return null
        return runCatching { json.decodeFromString<ActiveSessionState>(raw) }.getOrNull()
    }

    private fun decodeProgress(prefs: Preferences): UserProgress {
        val raw = prefs[KEY_USER_PROGRESS_JSON] ?: return UserProgress()
        return runCatching { json.decodeFromString<UserProgress>(raw) }.getOrElse { UserProgress() }
    }

    private fun decodePlanner(prefs: Preferences): PlannerSnapshot {
        val raw = prefs[KEY_PLANNER_JSON] ?: return PlannerSnapshot()
        return runCatching { json.decodeFromString<PlannerSnapshot>(raw) }.getOrElse { PlannerSnapshot() }
    }

    private fun decodePinCredential(prefs: Preferences): PinCredential? {
        val raw = prefs[KEY_PIN_CREDENTIAL_JSON] ?: return null
        return runCatching { json.decodeFromString<PinCredential>(raw) }.getOrNull()
    }

    companion object {
        private const val MIN_DURATION_MINUTES = 1
        private const val MAX_DURATION_MINUTES = 240
        private const val MAX_LABEL_LENGTH = 60
        private const val MAX_TASK_TITLE_LENGTH = 120
        private const val MAX_TASK_NOTES_LENGTH = 500
        private const val MAX_LIST_NAME_LENGTH = 32
        private const val MAX_TOPIC_NAME_LENGTH = 48
        private const val MAX_TOPIC_GOAL_MINUTES = 600
        private const val MAX_NOTE_TITLE_LENGTH = 80
        private const val MAX_NOTE_TAKEAWAY_LENGTH = 500
        private const val DEFAULT_SESSION_LABEL = "Deep Focus"
        private const val DEFAULT_TASK_LIST = "My Tasks"
        private const val DEFAULT_TOPIC_COLOR_HEX = "#38BDF8"
        private const val DEFAULT_NOTE_TITLE = "Key Takeaway"
        private const val DEFAULT_MORNING_DIGEST_MIN = 480
        private const val MAX_MINUTE_OF_DAY = 1439
        private const val MILLIS_PER_MINUTE = 60_000L

        private val KEY_ACTIVE_SESSION_JSON = stringPreferencesKey("active_session_json")
        private val KEY_USER_PROGRESS_JSON = stringPreferencesKey("user_progress_json")
        private val KEY_PLANNER_JSON = stringPreferencesKey("planner_json")
        private val KEY_PIN_CREDENTIAL_JSON = stringPreferencesKey("pin_credential_json")
        private val KEY_SELECTED_THEME_ID = stringPreferencesKey("selected_theme_id")
        private val KEY_ACCESSIBILITY_DISCLOSURE_ACCEPTED =
            booleanPreferencesKey("accessibility_disclosure_accepted")
        private val KEY_AUTO_DND_ENABLED = booleanPreferencesKey("auto_dnd_enabled")
        private val KEY_REMOTE_FEED_URL = stringPreferencesKey("remote_feed_url")
        private val KEY_ONBOARDING_SEEN = booleanPreferencesKey("onboarding_seen")
        private val KEY_CACHED_REMOTE_CONFIG_JSON =
            stringPreferencesKey("cached_remote_config_json")
        private val KEY_LAST_CONFIG_FETCH_EPOCH_MS =
            longPreferencesKey("last_config_fetch_epoch_ms")
        private val KEY_MORNING_DIGEST_ENABLED =
            booleanPreferencesKey("morning_digest_enabled")
        private val KEY_MORNING_DIGEST_MIN = intPreferencesKey("morning_digest_min")
        private val KEY_ANIMATIONS_ENABLED = booleanPreferencesKey("animations_enabled")
        private val KEY_STRICT_DEFAULT = booleanPreferencesKey("strict_default")

        @Volatile
        private var instance: FocusRepository? = null

        fun getInstance(context: Context): FocusRepository {
            return instance ?: synchronized(this) {
                instance ?: FocusRepository(context.applicationContext).also { instance = it }
            }
        }
    }
}
