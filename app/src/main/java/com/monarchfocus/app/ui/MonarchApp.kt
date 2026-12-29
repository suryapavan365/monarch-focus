package com.monarchfocus.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.monarchfocus.app.ui.components.AccessibilityDisclosureDialog
import com.monarchfocus.app.ui.components.PinSetupDialog
import com.monarchfocus.app.ui.screens.HomeScreen
import com.monarchfocus.app.ui.screens.LockSetupScreen
import com.monarchfocus.app.ui.screens.TasksScreen
import com.monarchfocus.app.ui.screens.ThemesScreen
import com.monarchfocus.app.ui.screens.LearnScreen
import com.monarchfocus.app.ui.theme.LocalMonarchPalette

private enum class MonarchTab(
    val label: String,
    val icon: ImageVector
) {
    FOCUS("Focus", Icons.Rounded.Timer),
    TASKS("Tasks", Icons.Rounded.CheckCircleOutline),
    LEARN("Learn", Icons.Rounded.School),
    THEMES("Themes", Icons.Rounded.Palette),
    SHIELD("Shield", Icons.Rounded.Shield)
}

/**
 * Root 5-tab OLED Scaffold for Monarch Focus v2.0 with silky AnimatedContent tab transitions
 * honoring `settings.animationsEnabled`.
 */
@Composable
fun MonarchApp(
    viewModel: MonarchViewModel,
    uiState: MonarchUiState
) {
    val palette = LocalMonarchPalette.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    var currentTab by rememberSaveable { mutableStateOf(MonarchTab.FOCUS) }
    val animationsEnabled = uiState.settings.animationsEnabled

    // Refresh OS permission badges whenever user returns from Android Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Jump straight to Focus tab when a Task/Topic Focus button or notification action fires
    LaunchedEffect(uiState.pendingFocusRequestSeq) {
        if (uiState.pendingFocusRequestSeq > 0L) {
            currentTab = MonarchTab.FOCUS
        }
    }

    LaunchedEffect(uiState.statusMessage) {
        val message = uiState.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(
            message = message,
            duration = SnackbarDuration.Short
        )
        viewModel.clearStatusMessage()
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg),
        containerColor = palette.bg,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(14.dp),
                    containerColor = palette.surfaceElevated,
                    contentColor = palette.textPrimary
                ) {
                    Text(
                        text = data.visuals.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (uiState.statusIsError) palette.danger else palette.textPrimary
                    )
                }
            }
        },
        bottomBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(color = palette.borderSubtle, thickness = 1.dp)
                NavigationBar(
                    containerColor = palette.surface,
                    tonalElevation = 0.dp
                ) {
                    MonarchTab.entries.forEach { tab ->
                        val selected = currentTab == tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = { currentTab = tab },
                            icon = {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.label
                                )
                            },
                            label = {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = palette.accent,
                                selectedTextColor = palette.accent,
                                indicatorColor = palette.primary.copy(alpha = 0.16f),
                                unselectedIconColor = palette.textMuted,
                                unselectedTextColor = palette.textMuted
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(palette.bg)
        ) {
            AnimatedContent(
                targetState = currentTab,
                transitionSpec = {
                    if (animationsEnabled) {
                        val goingForward = targetState.ordinal >= initialState.ordinal
                        val slideSpec = spring<IntOffset>(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                        (slideInHorizontally(animationSpec = slideSpec) { width ->
                            if (goingForward) width / 8 else -width / 8
                        } + fadeIn(tween(200))) togetherWith
                            (slideOutHorizontally(animationSpec = slideSpec) { width ->
                                if (goingForward) -width / 10 else width / 10
                            } + fadeOut(tween(150)))
                    } else {
                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    }
                },
                label = "monarchTabTransition"
            ) { tab ->
                when (tab) {
                    MonarchTab.FOCUS -> HomeScreen(
                        uiState = uiState,
                        onSelectTheme = { viewModel.selectTheme(it) },
                        onStartFocus = { durationMinutes, label, strictNoExit, linkedTaskId, linkedTopicId ->
                            viewModel.startFocusSession(
                                context = context,
                                durationMinutes = durationMinutes,
                                label = label,
                                strictNoExit = strictNoExit,
                                linkedTaskId = linkedTaskId,
                                linkedTopicId = linkedTopicId
                            )
                        },
                        onClearPendingLink = { viewModel.clearPendingFocusLink() },
                        onOpenPinSetup = { viewModel.openPinSetupDialog() },
                        onOpenShieldTab = { currentTab = MonarchTab.SHIELD },
                        onOpenUpdateUrl = { url -> viewModel.openExternalHttpsUrl(context, url) }
                    )

                    MonarchTab.TASKS -> TasksScreen(
                        uiState = uiState,
                        onSelectDate = { viewModel.selectDate(it) },
                        onUpsertTask = { viewModel.upsertTask(it) },
                        onToggleTaskCompleted = { viewModel.toggleTaskCompleted(it) },
                        onToggleSubTask = { taskId, subId -> viewModel.toggleSubTask(taskId, subId) },
                        onDeleteTask = { viewModel.deleteTask(it) },
                        onAddTaskList = { viewModel.addTaskList(it) },
                        onStartFocusForTask = { viewModel.queueTaskForFocus(it) },
                        onExportIcs = { viewModel.buildTasksIcsExport() },
                        onImportIcs = { content -> viewModel.importTasksFromIcs(content) },
                        onPostStatus = { message, isError -> viewModel.postStatus(message, isError) }
                    )

                    MonarchTab.LEARN -> LearnScreen(
                        uiState = uiState,
                        onUpsertTopic = { viewModel.upsertTopic(it) },
                        onDeleteTopic = { viewModel.deleteTopic(it) },
                        onAddLearningNote = { topicId, title, takeaway ->
                            viewModel.addLearningNote(topicId, title, takeaway)
                        },
                        onMarkNoteReviewed = { viewModel.markNoteReviewed(it) },
                        onDeleteLearningNote = { viewModel.deleteLearningNote(it) },
                        onStartFocusForTopic = { viewModel.queueTopicForFocus(it) }
                    )

                    MonarchTab.THEMES -> ThemesScreen(
                        uiState = uiState,
                        onSelectTheme = { viewModel.selectTheme(it) },
                        onRefreshConfig = { customUrl -> viewModel.refreshRemoteConfig(customUrl) },
                        onOpenUpdateUrl = { url -> viewModel.openExternalHttpsUrl(context, url) }
                    )

                    MonarchTab.SHIELD -> LockSetupScreen(
                        uiState = uiState,
                        onOpenPinSetup = { viewModel.openPinSetupDialog() },
                        onOpenDisclosure = { viewModel.openAccessibilityDisclosure() },
                        onToggleAutoDnd = { enabled -> viewModel.toggleAutoDnd(enabled) },
                        onSetMorningDigest = { enabled, min -> viewModel.setMorningDigest(enabled, min) },
                        onSetStrictModeDefault = { viewModel.setStrictModeDefault(it) },
                        onSetAnimationsEnabled = { viewModel.setAnimationsEnabled(it) },
                        onRefreshPermissions = { viewModel.refreshPermissions() },
                        onRefreshConfig = { customUrl -> viewModel.refreshRemoteConfig(customUrl) },
                        onOpenUpdateUrl = { url -> viewModel.openExternalHttpsUrl(context, url) }
                    )
                }
            }
        }
    }

    if (uiState.showPinSetupDialog) {
        PinSetupDialog(
            isUpdatingExisting = uiState.settings.hasPinConfigured,
            onSavePin = { pin -> viewModel.savePin(pin) },
            onDismiss = { viewModel.dismissPinSetupDialog() }
        )
    }

    if (uiState.showDisclosureDialog) {
        AccessibilityDisclosureDialog(
            onAgreeAndOpenSettings = { viewModel.acceptAccessibilityDisclosure(context) },
            onDeclineBasicPinning = { viewModel.declineAccessibilityDisclosure() },
            onDismiss = { viewModel.dismissAccessibilityDisclosure() }
        )
    }
}
