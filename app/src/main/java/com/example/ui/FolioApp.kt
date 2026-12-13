package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.DockTab
import com.example.ui.components.DynamicIslandToast
import com.example.ui.components.FloatingLiquidGlassDock
import com.example.ui.screens.FocusScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.NoteDetailScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.sheets.AiThemeSheet
import com.example.ui.sheets.AppFontSheet
import com.example.ui.sheets.CustomNotificationSheet
import com.example.ui.sheets.DeleteConfirmSheet
import com.example.ui.sheets.EditProfileSheet
import com.example.ui.sheets.NewNoteSheet
import com.example.ui.sheets.SearchNotesSheet
import com.example.ui.theme.FolioTheme
import com.example.ui.theme.LocalFolioTokens

@Composable
fun FolioApp(
    viewModel: FolioViewModel = viewModel()
) {
    val dataState by viewModel.dataState.collectAsStateWithLifecycle()
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val homeFilter by viewModel.homeFilter.collectAsStateWithLifecycle()
    val deckIndex by viewModel.activeDeckIndex.collectAsStateWithLifecycle()
    val selectedNoteId by viewModel.selectedNoteId.collectAsStateWithLifecycle()
    val activeSheet by viewModel.activeSheet.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val isExporting by viewModel.isExporting.collectAsStateWithLifecycle()
    val lastExport by viewModel.lastExport.collectAsStateWithLifecycle()
    val aiEditorialState by viewModel.aiEditorialState.collectAsStateWithLifecycle()
    val aiThemeGenState by viewModel.aiThemeGenState.collectAsStateWithLifecycle()

    FolioTheme(settings = dataState.settings) {
        val tokens = LocalFolioTokens.current

        val selectedNote = remember(dataState.notes, selectedNoteId) {
            selectedNoteId?.let { id -> dataState.notes.firstOrNull { it.id == id } }
        }
        val activeGlowColor = remember(dataState.notes, deckIndex) {
            val front = dataState.notes.getOrNull(deckIndex.coerceIn(0, (dataState.notes.size - 1).coerceAtLeast(0)))
            val rgb = front?.coverRgb() ?: Triple(132, 144, 140)
            Color(rgb.first, rgb.second, rgb.third)
        }

        // Handle back press on non-home main tabs to return smoothly to Home
        BackHandler(enabled = selectedNote == null && activeTab != DockTab.HOME && activeSheet == ActiveSheet.None) {
            viewModel.selectDockTab(DockTab.HOME)
        }

        // Home background softly recedes while Note Detail hero expands
        val deckRecedeScale by animateFloatAsState(
            targetValue = if (selectedNote != null) 0.93f else 1f,
            animationSpec = spring(stiffness = 340f, dampingRatio = 0.84f),
            label = "deck_recede_scale"
        )
        val deckRecedeAlpha by animateFloatAsState(
            targetValue = if (selectedNote != null) 0.28f else 1f,
            animationSpec = tween(tokens.durationMs(260)),
            label = "deck_recede_alpha"
        )
        val deckRecedeCorner by animateDpAsState(
            targetValue = if (selectedNote != null) 30.dp else 0.dp,
            animationSpec = tween(tokens.durationMs(240)),
            label = "deck_recede_corner"
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(tokens.background)
        ) {
            // Main 3-screen container with macOS app-launch zoom-bloom transitions
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = deckRecedeScale
                        scaleY = deckRecedeScale
                        alpha = deckRecedeAlpha
                    }
                    .clip(RoundedCornerShape(deckRecedeCorner))
            ) {
                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = {
                        val enterDuration = tokens.durationMs(320)
                        val exitDuration = tokens.durationMs(220)
                        (scaleIn(
                            initialScale = 0.91f,
                            animationSpec = tween(enterDuration),
                            transformOrigin = TransformOrigin.Center
                        ) + fadeIn(tween(enterDuration))) togetherWith (scaleOut(
                            targetScale = 1.04f,
                            animationSpec = tween(exitDuration)
                        ) + fadeOut(tween(exitDuration)))
                    },
                    label = "macos_zoom_tab_transition"
                ) { tab ->
                    when (tab) {
                        DockTab.HOME, DockTab.SEARCH -> {
                            HomeScreen(
                                notes = dataState.notes,
                                filter = homeFilter,
                                activeIndex = deckIndex,
                                onFilterChange = viewModel::setHomeFilter,
                                onIndexChange = viewModel::setDeckIndex,
                                onOpenNote = viewModel::openNote,
                                onNewNote = { viewModel.openSheet(ActiveSheet.NewNote) }
                            )
                        }
                        DockTab.FOCUS -> {
                            FocusScreen(
                                goalIdx = dataState.settings.focusGoalIdx,
                                selectedMinutes = dataState.settings.focusMinutes,
                                sessionsCount = dataState.focusSessionCount,
                                totalMinutes = dataState.focusTotalMinutes,
                                runtime = dataState.focusRuntime,
                                glowColor = activeGlowColor,
                                onCycleGoal = viewModel::cycleFocusGoal,
                                onMinutesChange = viewModel::setFocusMinutes,
                                onCommitStart = viewModel::commitStartFocus,
                                onTogglePauseResume = viewModel::toggleFocusPauseResume,
                                onReset = viewModel::resetFocusTimer
                            )
                        }
                        DockTab.SETTINGS -> {
                            SettingsScreen(
                                settings = dataState.settings,
                                glowColor = activeGlowColor,
                                onOpenProfile = { viewModel.openSheet(ActiveSheet.EditProfile) },
                                onOpenNotification = { viewModel.openSheet(ActiveSheet.CustomNotification) },
                                onOpenFont = { viewModel.openSheet(ActiveSheet.AppFont) },
                                onOpenAiTheme = { viewModel.openSheet(ActiveSheet.AiTheme) },
                                onAnimSpeedChange = viewModel::updateAnimSpeed,
                                onNoteSpacingChange = viewModel::updateNoteSpacing,
                                onCardRoundnessChange = viewModel::updateCardRoundness,
                                onSortOrderChange = viewModel::updateSortOrder,
                                onResetDemoNotes = viewModel::resetDemoNotes
                            )
                        }
                    }
                }
            }

            // Hero-Card Note Detail Overlay
            AnimatedVisibility(
                visible = selectedNote != null,
                enter = scaleIn(
                    initialScale = 0.86f,
                    animationSpec = spring(stiffness = 340f, dampingRatio = 0.82f)
                ) + fadeIn(tween(tokens.durationMs(240))),
                exit = scaleOut(
                    targetScale = 0.88f,
                    animationSpec = tween(tokens.durationMs(210))
                ) + fadeOut(tween(tokens.durationMs(180))),
                modifier = Modifier.fillMaxSize()
            ) {
                selectedNote?.let { note ->
                    val related = remember(dataState.notes, note.id) {
                        dataState.notes.filter { it.id != note.id }
                    }
                    NoteDetailScreen(
                        note = note,
                        relatedNotes = related,
                        isExporting = isExporting,
                        lastExport = lastExport,
                        aiState = aiEditorialState,
                        onBack = viewModel::closeNote,
                        onUpdateContent = { t, b -> viewModel.updateNoteContent(note, t, b) },
                        onToggleChecklistLine = { idx -> viewModel.toggleChecklistLine(note, idx) },
                        onTogglePin = { viewModel.togglePin(note) },
                        onCycleCategory = { viewModel.cycleCategory(note) },
                        onCycleCover = { viewModel.cycleCover(note) },
                        onPickCustomCover = { uri -> viewModel.setCustomCoverFromGallery(note, uri) },
                        onRequestDelete = {
                            viewModel.openSheet(ActiveSheet.DeleteConfirm(note.id, note.title))
                        },
                        onExport = { theme, pt, fmt -> viewModel.exportNote(note, theme, pt, fmt) },
                        onShareLastExport = viewModel::shareLastExport,
                        onRunAiAction = { label, instruction ->
                            viewModel.runNoteAiAction(note, label, instruction)
                        },
                        onApplyAiText = { text, replace ->
                            viewModel.applyAiOutputToNote(note, text, replace)
                        },
                        onDismissAiResult = viewModel::clearAiEditorialState,
                        onOpenRelated = { id -> viewModel.openNote(id) },
                        onNewNote = { viewModel.openSheet(ActiveSheet.NewNote) }
                    )
                }
            }

            // Zero-Glitch 4-Tab Floating Liquid Glass Dock + Detached '+' Pill
            FloatingLiquidGlassDock(
                activeTab = activeTab,
                isSearchOpen = activeSheet is ActiveSheet.Search,
                visible = selectedNote == null,
                onSelectTab = viewModel::selectDockTab,
                onNewNoteClick = { viewModel.openSheet(ActiveSheet.NewNote) },
                modifier = Modifier.align(Alignment.BottomCenter)
            )

            // Dynamic Island Status Toast Pill
            DynamicIslandToast(
                message = toastMessage,
                modifier = Modifier.align(Alignment.TopCenter)
            )

            // Modal Bottom Sheets
            when (val sheet = activeSheet) {
                ActiveSheet.None -> Unit
                ActiveSheet.Search -> SearchNotesSheet(
                    notes = dataState.notes,
                    onDismiss = viewModel::dismissSheet,
                    onSelectNote = { id -> viewModel.openNote(id) }
                )
                ActiveSheet.NewNote -> NewNoteSheet(
                    onDismiss = viewModel::dismissSheet,
                    onCreate = viewModel::createNote
                )
                ActiveSheet.EditProfile -> EditProfileSheet(
                    settings = dataState.settings,
                    onDismiss = viewModel::dismissSheet,
                    onImportAvatar = viewModel::importAvatarFromGallery,
                    onSave = viewModel::saveProfile
                )
                ActiveSheet.CustomNotification -> CustomNotificationSheet(
                    settings = dataState.settings,
                    onDismiss = viewModel::dismissSheet,
                    onDisable = viewModel::disableNotification,
                    onEnableAndSchedule = viewModel::saveAndScheduleNotification
                )
                ActiveSheet.AppFont -> AppFontSheet(
                    settings = dataState.settings,
                    onDismiss = viewModel::dismissSheet,
                    onSelectPreset = viewModel::selectFontPreset,
                    onImportFont = viewModel::importCustomFont
                )
                ActiveSheet.AiTheme -> AiThemeSheet(
                    settings = dataState.settings,
                    genState = aiThemeGenState,
                    onDismiss = viewModel::dismissSheet,
                    onSelectPreset = viewModel::selectAiThemePreset,
                    onGenerateWithGemini = viewModel::generateAiThemeWithGemini,
                    onApplyJson = viewModel::applyJsonTheme,
                    onResetDefault = viewModel::resetThemeToDefault,
                    onPromptCopied = { viewModel.showToast("Prompt Copied ✓") }
                )
                is ActiveSheet.DeleteConfirm -> DeleteConfirmSheet(
                    noteTitle = sheet.noteTitle,
                    onDismiss = viewModel::dismissSheet,
                    onConfirmDelete = { viewModel.confirmDeleteNote(sheet.noteId) }
                )
            }
        }
    }
}
