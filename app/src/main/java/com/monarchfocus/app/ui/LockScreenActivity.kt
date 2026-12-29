package com.monarchfocus.app.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.monarchfocus.app.BuildConfig
import com.monarchfocus.app.MainActivity
import com.monarchfocus.app.core.data.FocusRepository
import com.monarchfocus.app.core.model.ActiveSessionState
import com.monarchfocus.app.core.model.ExitMethod
import com.monarchfocus.app.core.model.SessionStatus
import com.monarchfocus.app.core.progression.ProgressionEngine
import com.monarchfocus.app.core.remote.RemoteConfigRepository
import com.monarchfocus.app.core.theme.BuiltInThemes
import com.monarchfocus.app.core.theme.ThemeSpec
import com.monarchfocus.app.lock.DndController
import com.monarchfocus.app.lock.FocusGuardService
import com.monarchfocus.app.lock.FocusTimerService
import com.monarchfocus.app.lock.LockHelper
import com.monarchfocus.app.lock.ReminderScheduler
import com.monarchfocus.app.ui.screens.LockScreenUi
import com.monarchfocus.app.ui.screens.SessionCompletionSummary
import com.monarchfocus.app.ui.theme.MonarchTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Fullscreen immersive Activity rendering the active focus lock timer, call-safe emergency
 * dialing controls, Strict Lock enforcement, 10s hold + PIN unlock flow, and v2.0 completion actions.
 */
class LockScreenActivity : ComponentActivity() {

    private lateinit var repo: FocusRepository
    private val remoteConfigRepo = RemoteConfigRepository(BuildConfig.VERSION_CODE)

    private var activeSessionState by mutableStateOf<ActiveSessionState?>(null)
    private var currentThemeState by mutableStateOf<ThemeSpec>(BuiltInThemes.SHADOW_MONARCH)
    private var globalQuotesState by mutableStateOf<List<String>>(emptyList())
    private var isFocusGuardActiveState by mutableStateOf(false)
    private var animationsEnabledState by mutableStateOf(true)
    private var completionSummaryState by mutableStateOf<SessionCompletionSummary?>(null)

    private var isExiting: Boolean = false
    private var receiverRegistered: Boolean = false
    private var initialXpBeforeSession: Int? = null
    private var lastKnownSession: ActiveSessionState? = null

    private val sessionCompletedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != FocusTimerService.ACTION_SESSION_COMPLETED) return
            val xpAwarded = intent.getIntExtra(FocusTimerService.EXTRA_XP_AWARDED, 0)
            val durationMinutes = intent.getIntExtra(FocusTimerService.EXTRA_DURATION_MIN, 0)
            val themeId = intent.getStringExtra(FocusTimerService.EXTRA_THEME_ID).orEmpty()
            lifecycleScope.launch {
                presentCompletionSummary(
                    xpAwarded = xpAwarded,
                    durationMinutes = durationMinutes,
                    themeId = themeId
                )
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        hideSystemBars()

        repo = FocusRepository.getInstance(applicationContext)
        registerCompletionReceiver()

        lifecycleScope.launch {
            hydrateState()
        }

        setContent {
            val activeSession = activeSessionState
            val theme = currentThemeState
            val quotes = globalQuotesState
            val completionSummary = completionSummaryState
            val guardActive = isFocusGuardActiveState
            val animationsEnabled = animationsEnabledState

            var remainingMs by remember(activeSession?.sessionId) {
                mutableLongStateOf(
                    activeSession?.let {
                        (it.targetEndEpochMs - System.currentTimeMillis()).coerceAtLeast(0L)
                    } ?: 0L
                )
            }

            // Wall-clock 250ms ticker with safe fallback completion if the service was killed
            LaunchedEffect(activeSession?.sessionId, completionSummary) {
                val session = activeSession ?: return@LaunchedEffect
                if (completionSummary != null) return@LaunchedEffect

                var zeroElapsedAtMs: Long? = null
                var completeNowRequested = false

                while (isActive) {
                    val left = (session.targetEndEpochMs - System.currentTimeMillis()).coerceAtLeast(0L)
                    remainingMs = left

                    if (left == 0L) {
                        val now = System.currentTimeMillis()
                        if (zeroElapsedAtMs == null) {
                            zeroElapsedAtMs = now
                        }
                        val waitedMs = now - zeroElapsedAtMs
                        if (waitedMs >= SERVICE_GRACE_MS && !completeNowRequested) {
                            completeNowRequested = true
                            FocusTimerService.completeNow(applicationContext)
                        }
                        if (waitedMs >= FALLBACK_COMPLETE_MS) {
                            completeSessionFallbackIfNeeded(session)
                            break
                        }
                    }
                    delay(250L)
                }
            }

            MonarchTheme(themeSpec = theme) {
                LockScreenUi(
                    session = activeSession,
                    theme = theme,
                    quotes = quotes,
                    remainingMs = remainingMs,
                    isFocusGuardActive = guardActive,
                    animationsEnabled = animationsEnabled,
                    completionSummary = completionSummary,
                    onOpenPhoneDialer = { LockHelper.launchPhoneDialer(this@LockScreenActivity) },
                    onOpenEmergencyDialer = { LockHelper.launchEmergencyDialer(this@LockScreenActivity) },
                    onVerifyPin = { pin -> repo.verifyPin(pin) },
                    onEmergencyAbandonConfirmed = { performEmergencyAbandon() },
                    onMarkLinkedTaskDone = { taskId -> markLinkedTaskDone(taskId) },
                    onSaveLearningTakeaway = { topicId, title, takeaway, sessionId ->
                        saveLearningTakeaway(topicId, title, takeaway, sessionId)
                    },
                    onReturnToHub = { returnToMainHub() }
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        FocusTimerService.isLockScreenVisible = true
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
        lifecycleScope.launch {
            if (isExiting || completionSummaryState != null) return@launch
            val session = repo.getActiveSession()
            val settings = repo.getSettings()
            animationsEnabledState = settings.animationsEnabled
            isFocusGuardActiveState =
                LockHelper.isAccessibilityServiceEnabled(applicationContext) &&
                    settings.accessibilityDisclosureAccepted

            if (session != null) {
                lastKnownSession = session
                activeSessionState = session
                FocusGuardService.notifySessionChanged(session)
                if (session.targetEndEpochMs > System.currentTimeMillis()) {
                    if (!FocusTimerService.isRunning) {
                        FocusTimerService.sync(applicationContext)
                    }
                    LockHelper.startPinning(this@LockScreenActivity)
                }
            } else {
                checkRecentCompletionOrExit()
            }
        }
    }

    override fun onStop() {
        FocusTimerService.isLockScreenVisible = false
        super.onStop()
    }

    override fun onDestroy() {
        unregisterCompletionReceiver()
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemBars()
        }
    }

    private suspend fun hydrateState() {
        val settings = repo.getSettings()
        animationsEnabledState = settings.animationsEnabled
        val bundled = withContext(Dispatchers.IO) {
            remoteConfigRepo.loadBundledDefault(applicationContext).getOrNull()
        }
        val cached = settings.cachedRemoteConfigJson?.let { raw ->
            remoteConfigRepo.parseCached(raw).getOrNull()
        }
        val effectiveConfig = cached ?: bundled
        val extraThemes = effectiveConfig?.validThemes.orEmpty()
        globalQuotesState = effectiveConfig?.validQuotes.orEmpty()
        isFocusGuardActiveState =
            LockHelper.isAccessibilityServiceEnabled(applicationContext) &&
                settings.accessibilityDisclosureAccepted

        val session = repo.getActiveSession()
        val progress = repo.getProgress()
        val themeId = session?.themeId ?: settings.selectedThemeId
        currentThemeState = BuiltInThemes.byId(themeId, extraThemes)

        if (session != null) {
            if (initialXpBeforeSession == null) {
                initialXpBeforeSession = progress.totalXp
            }
            lastKnownSession = session
            activeSessionState = session
            FocusGuardService.notifySessionChanged(session)
            if (!FocusTimerService.isRunning) {
                FocusTimerService.sync(applicationContext)
            }
            if (session.targetEndEpochMs > System.currentTimeMillis() && !isExiting) {
                LockHelper.startPinning(this)
            }
        } else {
            checkRecentCompletionOrExit()
        }
    }

    private suspend fun checkRecentCompletionOrExit() {
        if (completionSummaryState != null || isExiting) return
        val progress = repo.getProgress()
        val latest = progress.history.firstOrNull()
        val now = System.currentTimeMillis()
        if (
            latest != null &&
            latest.status == SessionStatus.COMPLETED &&
            (now - latest.finishedEpochMs) in 0L..RECENT_COMPLETION_WINDOW_MS
        ) {
            presentCompletionSummary(
                xpAwarded = latest.xpAwarded,
                durationMinutes = latest.durationMinutes,
                themeId = latest.themeId
            )
        } else if (activeSessionState == null) {
            returnToMainHub()
        }
    }

    private suspend fun completeSessionFallbackIfNeeded(session: ActiveSessionState) {
        if (completionSummaryState != null || isExiting) return
        val completion = repo.completeActiveSession(
            finishedEpochMs = System.currentTimeMillis(),
            exitMethod = ExitMethod.TIMER_COMPLETE
        )
        FocusGuardService.notifySessionChanged(null)
        if (session.dndApplied) {
            DndController.restoreFilter(applicationContext, session.priorInterruptionFilter)
        }
        if (completion != null) {
            val (record, totalXpAwarded) = completion
            presentCompletionSummary(
                xpAwarded = totalXpAwarded,
                durationMinutes = record.durationMinutes,
                themeId = record.themeId
            )
        } else {
            checkRecentCompletionOrExit()
        }
    }

    private suspend fun presentCompletionSummary(
        xpAwarded: Int,
        durationMinutes: Int,
        themeId: String
    ) {
        if (completionSummaryState != null) return
        val settings = repo.getSettings()
        animationsEnabledState = settings.animationsEnabled
        val cached = settings.cachedRemoteConfigJson?.let { raw ->
            remoteConfigRepo.parseCached(raw).getOrNull()
        }
        val bundled = withContext(Dispatchers.IO) {
            remoteConfigRepo.loadBundledDefault(applicationContext).getOrNull()
        }
        val extraThemes = (cached ?: bundled)?.validThemes.orEmpty()
        val resolvedTheme = BuiltInThemes.byId(
            themeId.ifBlank { settings.selectedThemeId },
            extraThemes
        )
        currentThemeState = resolvedTheme

        val progress = repo.getProgress()
        val planner = repo.getPlanner()
        val latestRecord = progress.history.firstOrNull()
        val previousXp = initialXpBeforeSession ?: (progress.totalXp - xpAwarded).coerceAtLeast(0)
        val beforeRank = ProgressionEngine.computeRank(previousXp, resolvedTheme)
        val afterRank = ProgressionEngine.computeRank(progress.totalXp, resolvedTheme)

        val resolvedSessionId = lastKnownSession?.sessionId ?: latestRecord?.id.orEmpty()
        val resolvedLabel = lastKnownSession?.label ?: latestRecord?.label ?: "Deep Focus"
        val resolvedDuration = if (durationMinutes > 0) {
            durationMinutes
        } else {
            lastKnownSession?.durationMinutes ?: latestRecord?.durationMinutes ?: 0
        }
        val resolvedTaskId = lastKnownSession?.linkedTaskId ?: latestRecord?.linkedTaskId
        val linkedTask = resolvedTaskId?.let { id -> planner.tasks.firstOrNull { it.id == id } }
        val resolvedTopicId = lastKnownSession?.linkedTopicId ?: latestRecord?.linkedTopicId
        val linkedTopic = resolvedTopicId?.let { id -> planner.topics.firstOrNull { it.id == id } }

        activeSessionState = null
        completionSummaryState = SessionCompletionSummary(
            sessionId = resolvedSessionId,
            sessionLabel = resolvedLabel,
            durationMinutes = resolvedDuration,
            xpAwarded = xpAwarded.coerceAtLeast(0),
            updatedRank = afterRank,
            previousRankTitle = beforeRank.title,
            rankedUp = afterRank.levelIndex > beforeRank.levelIndex,
            currentStreak = progress.currentStreak,
            linkedTaskId = linkedTask?.id,
            linkedTaskTitle = linkedTask?.title,
            linkedTaskDone = linkedTask?.completed == true,
            linkedTopicId = linkedTopic?.id,
            linkedTopicName = linkedTopic?.name,
            takeawaySaved = false
        )
    }

    private fun markLinkedTaskDone(taskId: String) {
        lifecycleScope.launch {
            val updated = repo.toggleTaskCompleted(taskId)
            if (updated?.completed == true) {
                ReminderScheduler.cancelTaskReminder(applicationContext, taskId)
                ReminderScheduler.cancelTaskNotification(applicationContext, taskId)
                ReminderScheduler.rescheduleAll(applicationContext)
                val current = completionSummaryState ?: return@launch
                val refreshedProgress = repo.getProgress()
                val refreshedRank = ProgressionEngine.computeRank(refreshedProgress.totalXp, currentThemeState)
                completionSummaryState = current.copy(
                    linkedTaskDone = true,
                    updatedRank = refreshedRank,
                    rankedUp = current.rankedUp || refreshedRank.levelIndex > current.updatedRank.levelIndex
                )
            }
        }
    }

    private fun saveLearningTakeaway(
        topicId: String,
        title: String,
        takeaway: String,
        sessionId: String
    ) {
        lifecycleScope.launch {
            repo.addLearningNote(
                topicId = topicId,
                title = title,
                takeaway = takeaway,
                sessionId = sessionId.ifBlank { null }
            )
            completionSummaryState = completionSummaryState?.copy(takeawaySaved = true)
        }
    }

    private fun performEmergencyAbandon() {
        if (isExiting) return
        val session = lastKnownSession ?: activeSessionState
        if (session?.strictNoExit == true) return

        isExiting = true
        lifecycleScope.launch {
            val latestSession = repo.getActiveSession() ?: session
            FocusTimerService.stopForAbandon(applicationContext)
            repo.abandonActiveSession(System.currentTimeMillis())
            if (latestSession?.dndApplied == true) {
                DndController.restoreFilter(applicationContext, latestSession.priorInterruptionFilter)
            }
            FocusGuardService.notifySessionChanged(null)
            returnToMainHub()
        }
    }

    private fun returnToMainHub() {
        isExiting = true
        LockHelper.stopPinning(this)
        val mainIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        }
        startActivity(mainIntent)
        finish()
    }

    private fun hideSystemBars() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    private fun registerCompletionReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter(FocusTimerService.ACTION_SESSION_COMPLETED)
        ContextCompat.registerReceiver(
            this,
            sessionCompletedReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        receiverRegistered = true
    }

    private fun unregisterCompletionReceiver() {
        if (!receiverRegistered) return
        runCatching { unregisterReceiver(sessionCompletedReceiver) }
        receiverRegistered = false
    }

    companion object {
        private const val SERVICE_GRACE_MS = 1_200L
        private const val FALLBACK_COMPLETE_MS = 3_200L
        private const val RECENT_COMPLETION_WINDOW_MS = 120_000L
    }
}
