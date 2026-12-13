package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.firebase.FirestoreFolioRepository
import com.example.data.model.DockTab
import com.example.data.model.FolioSettings
import com.example.data.model.NoteEntity
import com.example.data.repository.FolioRepository
import com.example.platform.firebase.authStateFlow
import com.example.platform.firebase.signOutFromGoogle
import com.example.ui.components.DynamicIslandToast
import com.example.ui.components.FloatingLiquidGlassDock
import com.example.ui.components.FolioSprings
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.FocusScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.NoteDetailScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.sheets.AiApiConfigSheet
import com.example.ui.sheets.AiThemeSheet
import com.example.ui.sheets.AppFontSheet
import com.example.ui.sheets.CustomNotificationSheet
import com.example.ui.sheets.DeleteConfirmSheet
import com.example.ui.sheets.EditProfileSheet
import com.example.ui.sheets.NewNoteSheet
import com.example.ui.sheets.SearchNotesSheet
import com.example.ui.theme.FolioTheme
import com.example.ui.theme.LocalFolioTokens
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

@Composable
fun FolioApp(
    auth: FirebaseAuth = Firebase.auth
) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        // Unauthenticated session: render editorial Google Sign-In screen only.
        // Feature ViewModel and Firestore listeners are NOT instantiated here.
        FolioTheme(settings = FolioSettings()) {
            AuthScreen(
                onAuthSuccess = { /* AuthStateListener emits authenticated user reactively */ }
            )
        }
    } else {
        // Authenticated session: key composition AND ViewModel by uid so signing out
        // or switching Google accounts tears down listeners and recreates state cleanly.
        val uid = user.uid
        key(uid) {
            AuthenticatedFolioContent(user = user)
        }
    }
}

@Composable
private fun AuthenticatedFolioContent(
    user: FirebaseUser
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: FolioViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val firestoreDb = FirebaseFirestore.getInstance(databaseId)
                FolioViewModel(
                    appContext = app.applicationContext,
                    repository = FolioRepository(app.applicationContext),
                    cloudRepository = FirestoreFolioRepository(firestoreDb),
                    currentUserId = user.uid,
                    accountEmail = user.email,
                    accountDisplayName = user.displayName
                )
            }
        }
    )

    val dataState by viewModel.dataState.collectAsStateWithLifecycle()
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val homeFilter by viewModel.homeFilter.collectAsStateWithLifecycle()
    val deckIndex by viewModel.activeDeckIndex.collectAsStateWithLifecycle()
    val selectedNoteId by viewModel.selectedNoteId.collectAsStateWithLifecycle()
    val heroOriginRect by viewModel.heroOriginRect.collectAsStateWithLifecycle()
    val activeSheet by viewModel.activeSheet.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val isExporting by viewModel.isExporting.collectAsStateWithLifecycle()
    val lastExport by viewModel.lastExport.collectAsStateWithLifecycle()
    val aiEditorialState by viewModel.aiEditorialState.collectAsStateWithLifecycle()
    val aiThemeGenState by viewModel.aiThemeGenState.collectAsStateWithLifecycle()
    val aiCoverGenState by viewModel.aiCoverGenState.collectAsStateWithLifecycle()
    val aiKeyTestState by viewModel.aiKeyTestState.collectAsStateWithLifecycle()

    LaunchedEffect(dataState.cloudSyncError) {
        val err = dataState.cloudSyncError
        if (!err.isNullOrBlank()) {
            viewModel.showToast("Cloud sync issue: $err")
        }
    }

    FolioTheme(settings = dataState.settings) {
        val tokens = LocalFolioTokens.current
        val density = LocalDensity.current

        val selectedNote = remember(dataState.notes, selectedNoteId) {
            selectedNoteId?.let { id -> dataState.notes.firstOrNull { it.id == id } }
        }
        // Keep last rendered note mounted during smooth iOS hero collapse animation
        var mountedNote by remember { mutableStateOf<NoteEntity?>(null) }
        val heroProgress = remember { Animatable(0f) }

        LaunchedEffect(selectedNote?.id) {
            if (selectedNote != null) {
                mountedNote = selectedNote
                heroProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = FolioSprings.iosHeroMorph(tokens.animSpeed)
                )
            } else if (mountedNote != null) {
                heroProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = FolioSprings.iosFluid(tokens.animSpeed)
                )
                mountedNote = null
            }
        }
        // Keep mounted note live-updated while open (e.g. edits, cover change, pin toggle)
        val liveMountedNote = remember(mountedNote?.id, dataState.notes) {
            mountedNote?.let { m -> dataState.notes.firstOrNull { it.id == m.id } ?: m }
        }

        val activeGlowColor = remember(dataState.notes, deckIndex) {
            val front = dataState.notes.getOrNull(
                deckIndex.coerceIn(0, (dataState.notes.size - 1).coerceAtLeast(0))
            )
            val rgb = front?.coverRgb() ?: Triple(132, 144, 140)
            Color(rgb.first, rgb.second, rgb.third)
        }

        BackHandler(enabled = selectedNote == null && activeTab != DockTab.HOME && activeSheet == ActiveSheet.None) {
            viewModel.selectDockTab(DockTab.HOME)
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(tokens.background)
        ) {
            val rootHeightPx = with(density) { maxHeight.toPx() }
            val isDetailOverlayVisible by remember(selectedNote?.id) {
                derivedStateOf { selectedNote != null || heroProgress.value > 0.005f }
            }

            // Background deck recedes with continuous iOS depth scale + corner morph synced to heroProgress
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val clampedP = heroProgress.value.coerceIn(0f, 1f)
                        val s = (1f - 0.075f * clampedP).coerceIn(0.85f, 1f)
                        scaleX = s
                        scaleY = s
                        alpha = (1f - 0.72f * clampedP).coerceIn(0f, 1f)
                        val cornerDp = (30f * clampedP).coerceAtLeast(0f)
                        shape = RoundedCornerShape(cornerDp.dp)
                        clip = cornerDp > 0.5f
                    }
            ) {
                // Spatial Directional iOS Parallax + Depth Zoom-Bloom Tab Transitions
                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = {
                        val dir = if (targetState.index >= initialState.index) 1 else -1
                        val enterMs = tokens.durationMs(320)
                        val exitMs = tokens.durationMs(240)
                        val enterAnim = slideInHorizontally(
                            animationSpec = FolioSprings.iosFluid(tokens.animSpeed)
                        ) { fullW -> (fullW * 0.14f * dir).toInt() } +
                            scaleIn(
                                initialScale = 0.92f,
                                animationSpec = FolioSprings.iosFluid(tokens.animSpeed),
                                transformOrigin = TransformOrigin.Center
                            ) +
                            fadeIn(tween(enterMs))

                        val exitAnim = slideOutHorizontally(
                            animationSpec = tween(exitMs)
                        ) { fullW -> (-fullW * 0.10f * dir).toInt() } +
                            scaleOut(
                                targetScale = 0.95f,
                                animationSpec = tween(exitMs)
                            ) +
                            fadeOut(tween(exitMs))

                        enterAnim togetherWith exitAnim
                    },
                    label = "ios_spatial_tab_transition"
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
                                accountEmail = viewModel.accountEmail,
                                onSignOut = {
                                    signOutFromGoogle(
                                        credentialManager = credentialManager,
                                        scope = scope
                                    )
                                },
                                onOpenProfile = { viewModel.openSheet(ActiveSheet.EditProfile) },
                                onOpenNotification = { viewModel.openSheet(ActiveSheet.CustomNotification) },
                                onOpenFont = { viewModel.openSheet(ActiveSheet.AppFont) },
                                onOpenAiTheme = { viewModel.openSheet(ActiveSheet.AiTheme) },
                                onOpenAiApi = { viewModel.openSheet(ActiveSheet.AiApiConfig) },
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

            // True Card-Origin iOS Hero Morph Overlay for Note Detail
            if (liveMountedNote != null && isDetailOverlayVisible) {
                val originOffsetY = remember(heroOriginRect, rootHeightPx) {
                    val rect = heroOriginRect
                    if (rect != null && rootHeightPx > 0f) {
                        (rect.center.y - rootHeightPx * 0.5f).coerceIn(-rootHeightPx * 0.25f, rootHeightPx * 0.25f)
                    } else {
                        rootHeightPx * 0.08f
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = heroProgress.value
                            val clampedP = p.coerceIn(0f, 1f)
                            val inv = 1f - p
                            val clampedInv = (1f - clampedP).coerceIn(0f, 1f)
                            val scale = (0.86f + 0.14f * p).coerceAtLeast(0.5f)
                            scaleX = scale
                            scaleY = scale
                            translationY = originOffsetY * inv
                            alpha = (clampedP * 1.35f).coerceIn(0f, 1f)
                            val cornerDp = (tokens.cardRoundness.value * clampedInv).coerceAtLeast(0f)
                            shape = RoundedCornerShape(cornerDp.dp)
                            clip = cornerDp > 0.5f
                        }
                ) {
                    val related = remember(dataState.notes, liveMountedNote.id) {
                        dataState.notes.filter { it.id != liveMountedNote.id }
                    }
                    NoteDetailScreen(
                        note = liveMountedNote,
                        relatedNotes = related,
                        isExporting = isExporting,
                        lastExport = lastExport,
                        aiState = aiEditorialState,
                        aiCoverState = aiCoverGenState,
                        onBack = viewModel::closeNote,
                        onUpdateContent = { t, b -> viewModel.updateNoteContent(liveMountedNote, t, b) },
                        onToggleChecklistLine = { idx -> viewModel.toggleChecklistLine(liveMountedNote, idx) },
                        onTogglePin = { viewModel.togglePin(liveMountedNote) },
                        onCycleCategory = { viewModel.cycleCategory(liveMountedNote) },
                        onCycleCover = { viewModel.cycleCover(liveMountedNote) },
                        onPickCustomCover = { uri -> viewModel.setCustomCoverFromGallery(liveMountedNote, uri) },
                        onGeneratePosterCover = { style, customDir ->
                            viewModel.generateNotePosterCover(liveMountedNote, style, customDir)
                        },
                        onClearAiCoverError = viewModel::clearAiCoverError,
                        onRequestDelete = {
                            viewModel.openSheet(ActiveSheet.DeleteConfirm(liveMountedNote.id, liveMountedNote.title))
                        },
                        onExport = { theme, pt, fmt -> viewModel.exportNote(liveMountedNote, theme, pt, fmt) },
                        onShareLastExport = viewModel::shareLastExport,
                        onRunAiAction = { label, instruction ->
                            viewModel.runNoteAiAction(liveMountedNote, label, instruction)
                        },
                        onApplyAiText = { text, replace ->
                            viewModel.applyAiOutputToNote(liveMountedNote, text, replace)
                        },
                        onDismissAiResult = viewModel::clearAiEditorialState,
                        onOpenApiSettings = { viewModel.openSheet(ActiveSheet.AiApiConfig) },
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
                    onOpenApiSettings = { viewModel.openSheet(ActiveSheet.AiApiConfig) },
                    onPromptCopied = { viewModel.showToast("Prompt Copied ✓") }
                )
                ActiveSheet.AiApiConfig -> AiApiConfigSheet(
                    settings = dataState.settings,
                    testState = aiKeyTestState,
                    onDismiss = viewModel::dismissSheet,
                    onTestKey = viewModel::testCustomApiKey,
                    onSaveConfig = viewModel::saveAiApiConfig,
                    onResetDefault = viewModel::resetAiApiToDefault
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
