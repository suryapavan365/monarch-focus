package com.monarchfocus.app.core.progression

import com.monarchfocus.app.core.model.DailyQuest
import com.monarchfocus.app.core.model.FocusSessionRecord
import com.monarchfocus.app.core.model.RankStatus
import com.monarchfocus.app.core.model.SessionStatus
import com.monarchfocus.app.core.model.UserProgress
import com.monarchfocus.app.core.theme.ThemeSpec
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * Pure JVM progression engine handling XP formulas, ranks, streaks,
 * daily quests, and bounded session history updates.
 */
object ProgressionEngine {
    val RANK_THRESHOLDS: List<Int> = listOf(0, 300, 800, 1600, 2800, 4500, 7000)

    const val MAX_HISTORY_ENTRIES = 100

    const val QUEST_FIRST_TRIAL = "first_trial"
    const val QUEST_IRON_WILL = "iron_will"
    const val QUEST_UNBROKEN_SEAL = "unbroken_seal"

    private const val FIRST_TRIAL_TARGET_SESSIONS = 1
    private const val FIRST_TRIAL_REWARD_XP = 100

    private const val IRON_WILL_TARGET_MINUTES = 60
    private const val IRON_WILL_REWARD_XP = 200

    private const val UNBROKEN_SEAL_TARGET_SESSIONS = 2
    private const val UNBROKEN_SEAL_REWARD_XP = 150

    /**
     * Computes session XP for a completed focus session.
     *
     * Formula: `(durationMinutes * 10 + durationBonus) * (1.0 + minOf(currentStreak, 5) * 0.10)`,
     * rounded to the nearest integer. Non-completed sessions earn 0 XP.
     */
    fun computeSessionXp(durationMinutes: Int, currentStreak: Int, status: SessionStatus): Int {
        if (status != SessionStatus.COMPLETED || durationMinutes <= 0) {
            return 0
        }
        val base = durationMinutes * 10
        val bonus = when {
            durationMinutes >= 50 -> 100
            durationMinutes >= 25 -> 50
            else -> 0
        }
        val streakMultiplier = 1.0 + minOf(currentStreak.coerceAtLeast(0), 5) * 0.10
        return ((base + bonus) * streakMultiplier).roundToInt()
    }

    /**
     * Maps [totalXp] to the corresponding rank threshold and title within [theme].
     */
    fun computeRank(totalXp: Int, theme: ThemeSpec): RankStatus {
        val safeXp = totalXp.coerceAtLeast(0)
        var levelIndex = 0
        for (index in RANK_THRESHOLDS.indices) {
            if (safeXp >= RANK_THRESHOLDS[index]) {
                levelIndex = index
            } else {
                break
            }
        }

        val maxIndex = RANK_THRESHOLDS.lastIndex
        val isMaxRank = levelIndex == maxIndex
        val currentThreshold = RANK_THRESHOLDS[levelIndex]
        val nextThreshold = if (isMaxRank) currentThreshold else RANK_THRESHOLDS[levelIndex + 1]
        val progressFraction = if (isMaxRank) {
            1f
        } else {
            val span = (nextThreshold - currentThreshold).coerceAtLeast(1)
            ((safeXp - currentThreshold).toFloat() / span.toFloat()).coerceIn(0f, 1f)
        }

        val title = theme.rankTitles.getOrElse(levelIndex) {
            theme.rankTitles.lastOrNull() ?: "Rank ${levelIndex + 1}"
        }

        return RankStatus(
            levelIndex = levelIndex,
            title = title,
            currentXp = safeXp,
            currentThreshold = currentThreshold,
            nextThreshold = nextThreshold,
            progressFraction = progressFraction,
            isMaxRank = isMaxRank
        )
    }

    /**
     * Evaluates the 3 daily quests for [todayEpochDay] against [history].
     */
    fun computeDailyQuests(
        todayEpochDay: Long,
        history: List<FocusSessionRecord>
    ): List<DailyQuest> {
        return computeDailyQuests(todayEpochDay, history, ZoneId.systemDefault())
    }

    /**
     * Timezone-explicit overload used for deterministic testing.
     */
    internal fun computeDailyQuests(
        todayEpochDay: Long,
        history: List<FocusSessionRecord>,
        zoneId: ZoneId
    ): List<DailyQuest> {
        val todayRecords = history.filter { record ->
            epochDayFor(record.finishedEpochMs, zoneId) == todayEpochDay
        }
        val completedToday = todayRecords.count { it.status == SessionStatus.COMPLETED }
        val abandonedToday = todayRecords.count { it.status == SessionStatus.ABANDONED }
        val focusedMinutesToday = todayRecords
            .filter { it.status == SessionStatus.COMPLETED }
            .sumOf { it.durationMinutes.coerceAtLeast(0) }

        val firstTrialCompleted = completedToday >= FIRST_TRIAL_TARGET_SESSIONS
        val ironWillCompleted = focusedMinutesToday >= IRON_WILL_TARGET_MINUTES
        val unbrokenSealCompleted =
            abandonedToday == 0 && completedToday >= UNBROKEN_SEAL_TARGET_SESSIONS

        return listOf(
            DailyQuest(
                id = QUEST_FIRST_TRIAL,
                title = "First Trial",
                description = "Complete 1 focus session today.",
                targetValue = FIRST_TRIAL_TARGET_SESSIONS,
                currentValue = completedToday.coerceAtMost(FIRST_TRIAL_TARGET_SESSIONS),
                rewardXp = FIRST_TRIAL_REWARD_XP,
                completed = firstTrialCompleted
            ),
            DailyQuest(
                id = QUEST_IRON_WILL,
                title = "Iron Will",
                description = "Accumulate 60 focused minutes today.",
                targetValue = IRON_WILL_TARGET_MINUTES,
                currentValue = focusedMinutesToday.coerceAtMost(IRON_WILL_TARGET_MINUTES),
                rewardXp = IRON_WILL_REWARD_XP,
                completed = ironWillCompleted
            ),
            DailyQuest(
                id = QUEST_UNBROKEN_SEAL,
                title = "Unbroken Seal",
                description = "Complete 2 sessions today with zero abandoned.",
                targetValue = UNBROKEN_SEAL_TARGET_SESSIONS,
                currentValue = if (abandonedToday == 0) {
                    completedToday.coerceAtMost(UNBROKEN_SEAL_TARGET_SESSIONS)
                } else {
                    0
                },
                rewardXp = UNBROKEN_SEAL_REWARD_XP,
                completed = unbrokenSealCompleted
            )
        )
    }

    /**
     * Applies a completed session record to [current], updates streaks, awards newly
     * completed daily quests idempotently, and returns the updated progress paired with
     * total XP awarded (session XP plus newly claimed quest bonuses).
     */
    fun applyCompletion(
        current: UserProgress,
        record: FocusSessionRecord,
        epochDay: Long
    ): Pair<UserProgress, Int> {
        return applyCompletion(current, record, epochDay, ZoneId.systemDefault())
    }

    /**
     * Timezone-explicit overload used for deterministic testing.
     */
    internal fun applyCompletion(
        current: UserProgress,
        record: FocusSessionRecord,
        epochDay: Long,
        zoneId: ZoneId
    ): Pair<UserProgress, Int> {
        val lastDay = current.lastCompletedEpochDay
        val newStreak = when {
            lastDay == null -> 1
            epochDay == lastDay -> maxOf(current.currentStreak, 1)
            epochDay == lastDay + 1L -> current.currentStreak + 1
            epochDay > lastDay + 1L -> 1
            else -> maxOf(current.currentStreak, 1)
        }
        val newLastCompletedDay = if (lastDay == null) epochDay else maxOf(lastDay, epochDay)
        val newBestStreak = maxOf(current.bestStreak, newStreak)

        val completedRecord = record.copy(
            status = SessionStatus.COMPLETED,
            xpAwarded = record.xpAwarded.coerceAtLeast(0)
        )
        val updatedHistory = (listOf(completedRecord) + current.history).take(MAX_HISTORY_ENTRIES)

        val newClaimedKeys = current.claimedQuestKeys.toMutableSet()
        var questBonusXp = 0
        val quests = computeDailyQuests(epochDay, updatedHistory, zoneId)
        for (quest in quests) {
            val claimKey = "$epochDay:${quest.id}"
            if (quest.completed && newClaimedKeys.add(claimKey)) {
                questBonusXp += quest.rewardXp
            }
        }

        val totalAwarded = completedRecord.xpAwarded + questBonusXp
        val updatedProgress = current.copy(
            totalXp = current.totalXp + totalAwarded,
            currentStreak = newStreak,
            bestStreak = newBestStreak,
            lastCompletedEpochDay = newLastCompletedDay,
            totalCompletedSessions = current.totalCompletedSessions + 1,
            totalFocusedMinutes = current.totalFocusedMinutes + completedRecord.durationMinutes.coerceAtLeast(0),
            claimedQuestKeys = newClaimedKeys,
            history = updatedHistory
        )

        return updatedProgress to totalAwarded
    }

    /**
     * Applies an abandoned session record to [current], resetting the active streak to zero
     * and prepending the record into history (capped at [MAX_HISTORY_ENTRIES]).
     */
    fun applyAbandonment(current: UserProgress, record: FocusSessionRecord): UserProgress {
        val abandonedRecord = record.copy(
            status = SessionStatus.ABANDONED,
            xpAwarded = 0
        )
        val updatedHistory = (listOf(abandonedRecord) + current.history).take(MAX_HISTORY_ENTRIES)
        return current.copy(
            currentStreak = 0,
            totalAbandonedSessions = current.totalAbandonedSessions + 1,
            history = updatedHistory
        )
    }

    /**
     * Computes integer completion rate percentage in the range `0..100`.
     */
    fun computeCompletionRate(progress: UserProgress): Int {
        val completed = progress.totalCompletedSessions.coerceAtLeast(0)
        val abandoned = progress.totalAbandonedSessions.coerceAtLeast(0)
        val total = completed + abandoned
        if (total == 0) {
            return 0
        }
        return ((completed * 100.0) / total).roundToInt().coerceIn(0, 100)
    }

    /**
     * Converts an epoch millisecond timestamp to a local calendar epoch day.
     */
    fun epochDayFor(epochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): Long {
        return Instant.ofEpochMilli(epochMs).atZone(zoneId).toLocalDate().toEpochDay()
    }
}
