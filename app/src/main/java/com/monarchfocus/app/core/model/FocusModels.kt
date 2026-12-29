package com.monarchfocus.app.core.model

import kotlinx.serialization.Serializable

/**
 * Lifecycle state of a focus session record.
 */
@Serializable
enum class SessionStatus {
    ACTIVE,
    COMPLETED,
    ABANDONED
}

/**
 * Reason an active focus session terminated.
 */
@Serializable
enum class ExitMethod {
    TIMER_COMPLETE,
    EMERGENCY_HOLD_PIN,
    REBOOT_EXPIRED
}

/**
 * Persisted state of the currently running focus lock session.
 */
@Serializable
data class ActiveSessionState(
    val sessionId: String,
    val startEpochMs: Long,
    val targetEndEpochMs: Long,
    val durationMinutes: Int,
    val themeId: String,
    val label: String = "Deep Focus",
    val priorInterruptionFilter: Int? = null,
    val dndApplied: Boolean = false,
    val strictNoExit: Boolean = false,
    val linkedTaskId: String? = null,
    val linkedTopicId: String? = null
)

/**
 * Immutable historical summary of a completed or abandoned session.
 */
@Serializable
data class FocusSessionRecord(
    val id: String,
    val startEpochMs: Long,
    val targetEndEpochMs: Long,
    val finishedEpochMs: Long,
    val durationMinutes: Int,
    val themeId: String,
    val label: String,
    val status: SessionStatus,
    val xpAwarded: Int,
    val exitMethod: ExitMethod,
    val strictNoExit: Boolean = false,
    val linkedTaskId: String? = null,
    val linkedTopicId: String? = null
)

/**
 * Progress snapshot for a single daily focus quest.
 */
@Serializable
data class DailyQuest(
    val id: String,
    val title: String,
    val description: String,
    val targetValue: Int,
    val currentValue: Int,
    val rewardXp: Int,
    val completed: Boolean
)

/**
 * Computed rank progression state relative to a theme's rank titles.
 */
@Serializable
data class RankStatus(
    val levelIndex: Int,
    val title: String,
    val currentXp: Int,
    val currentThreshold: Int,
    val nextThreshold: Int,
    val progressFraction: Float,
    val isMaxRank: Boolean
)

/**
 * Aggregate local user progress, streak tracking, and bounded session history.
 */
@Serializable
data class UserProgress(
    val totalXp: Int = 0,
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val lastCompletedEpochDay: Long? = null,
    val totalCompletedSessions: Int = 0,
    val totalAbandonedSessions: Int = 0,
    val totalFocusedMinutes: Int = 0,
    val claimedQuestKeys: Set<String> = emptySet(),
    val history: List<FocusSessionRecord> = emptyList()
)

/**
 * Salted SHA-256 credential for the emergency exit PIN.
 */
@Serializable
data class PinCredential(
    val saltBase64: String,
    val sha256HashBase64: String
)

/**
 * Persisted user preferences and remote config cache metadata.
 */
@Serializable
data class AppSettings(
    val selectedThemeId: String = "shadow_monarch",
    val accessibilityDisclosureAccepted: Boolean = false,
    val autoDndEnabled: Boolean = false,
    val remoteFeedUrl: String = "",
    val hasPinConfigured: Boolean = false,
    val onboardingSeen: Boolean = false,
    val cachedRemoteConfigJson: String? = null,
    val lastConfigFetchEpochMs: Long = 0L,
    val morningDigestEnabled: Boolean = false,
    val morningDigestMinuteOfDay: Int = 480,
    val animationsEnabled: Boolean = true,
    val strictModeDefault: Boolean = false
)
