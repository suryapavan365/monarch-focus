package com.monarchfocus.app.core.model

import kotlinx.serialization.Serializable

/**
 * Urgency tier for planner tasks and day-by-day scheduling.
 */
@Serializable
enum class TaskPriority {
    LOW,
    NORMAL,
    HIGH,
    CRITICAL
}

/**
 * Recurrence cadence applied when a task is marked complete.
 */
@Serializable
enum class RepeatRule {
    NONE,
    DAILY,
    WEEKLY
}

/**
 * Checklist item nested inside a [TaskItem].
 */
@Serializable
data class SubTask(
    val id: String,
    val title: String,
    val completed: Boolean = false
)

/**
 * Local-first scheduled task with optional time slot, recurrence, reminder alarm,
 * nested subtasks, and optional link to a self-learning topic.
 */
@Serializable
data class TaskItem(
    val id: String,
    val title: String,
    val notes: String = "",
    val dateIso: String,
    val startMinuteOfDay: Int? = null,
    val durationMinutes: Int = 25,
    val priority: TaskPriority = TaskPriority.NORMAL,
    val repeatRule: RepeatRule = RepeatRule.NONE,
    val reminderEnabled: Boolean = false,
    val ringingAlarm: Boolean = false,
    val completed: Boolean = false,
    val completedEpochMs: Long? = null,
    val subtasks: List<SubTask> = emptyList(),
    val listName: String = "My Tasks",
    val linkedTopicId: String? = null,
    val createdEpochMs: Long = 0L
)

/**
 * Self-learning track with daily focus target and accumulated minutes.
 */
@Serializable
data class LearningTopic(
    val id: String,
    val name: String,
    val colorHex: String = "#38BDF8",
    val dailyGoalMinutes: Int = 30,
    val totalMinutesLogged: Int = 0
)

/**
 * Spaced-repetition interval stage for a [LearningNote].
 */
@Serializable
enum class ReviewStage(val intervalDays: Int) {
    DAY_1(1),
    DAY_3(3),
    DAY_7(7),
    MASTERED(0)
}

/**
 * Concise takeaway note scheduled through the 1d -> 3d -> 7d -> Mastered review cycle.
 */
@Serializable
data class LearningNote(
    val id: String,
    val topicId: String,
    val title: String,
    val takeaway: String,
    val createdEpochDay: Long,
    val nextReviewEpochDay: Long,
    val stage: ReviewStage = ReviewStage.DAY_1,
    val sessionId: String? = null
)

/**
 * Persisted root container for tasks, task lists, learning topics, and review notes.
 */
@Serializable
data class PlannerSnapshot(
    val tasks: List<TaskItem> = emptyList(),
    val lists: List<String> = listOf("My Tasks", "Study", "Work"),
    val topics: List<LearningTopic> = defaultLearningTopics(),
    val learningNotes: List<LearningNote> = emptyList()
)

/**
 * Clean starter learning tracks seeded for new local-first installs.
 */
fun defaultLearningTopics(): List<LearningTopic> = listOf(
    LearningTopic(
        id = "dsa",
        name = "Core Algorithms",
        colorHex = "#38BDF8",
        dailyGoalMinutes = 45
    ),
    LearningTopic(
        id = "english",
        name = "Communication",
        colorHex = "#FF6B1A",
        dailyGoalMinutes = 20
    ),
    LearningTopic(
        id = "craft",
        name = "Deep Craft",
        colorHex = "#A855F7",
        dailyGoalMinutes = 40
    )
)
