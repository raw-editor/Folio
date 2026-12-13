package com.example.ui

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.compose.ui.geometry.Rect
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.FirestoreFolioRepository
import com.example.data.firebase.FirestoreFocusSessionDoc
import com.example.data.firebase.FirestoreNoteDoc
import com.example.data.model.AiThemePreset
import com.example.data.model.DockTab
import com.example.data.model.ExportFormat
import com.example.data.model.ExportTheme
import com.example.data.model.FocusStatus
import com.example.data.model.FolioAssets
import com.example.data.model.FolioSettings
import com.example.data.model.HomeFilter
import com.example.data.model.NoteEntity
import com.example.data.model.SortOrder
import com.example.data.repository.FolioRepository
import com.example.platform.ai.AiRuntimeConfig
import com.example.platform.ai.FolioAiService
import com.example.platform.ai.PosterArtStyle
import com.example.platform.export.ExportResult
import com.example.platform.export.NoteExportEngine
import com.example.platform.focus.FocusTimerRuntime
import com.example.platform.focus.FocusTimerService
import com.example.platform.notifications.ReminderScheduler
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONObject

private const val AI_TAG = "FolioAiViewModel"
private const val SYNC_TAG = "FolioSyncViewModel"

sealed interface CloudStreamState<out T> {
    data object Loading : CloudStreamState<Nothing>
    data class Success<T>(val data: T) : CloudStreamState<T>
    data class Error(val message: String) : CloudStreamState<Nothing>
}

sealed interface AiEditorialState {
    data object Idle : AiEditorialState
    data class Loading(val label: String) : AiEditorialState
    data class Streaming(val label: String, val text: String) : AiEditorialState
    data class Success(val label: String, val text: String) : AiEditorialState
    data class Error(val message: String) : AiEditorialState
}

sealed interface AiThemeGenState {
    data object Idle : AiThemeGenState
    data object Loading : AiThemeGenState
    data class Error(val message: String) : AiThemeGenState
}

sealed interface AiCoverGenState {
    data object Idle : AiCoverGenState
    data class Loading(val noteId: String, val styleLabel: String) : AiCoverGenState
    data class Error(val noteId: String, val message: String) : AiCoverGenState
}

sealed interface AiKeyTestState {
    data object Idle : AiKeyTestState
    data object Testing : AiKeyTestState
    data class Success(val message: String) : AiKeyTestState
    data class Error(val message: String) : AiKeyTestState
}

sealed interface ActiveSheet {
    data object None : ActiveSheet
    data object NewNote : ActiveSheet
    data object Search : ActiveSheet
    data object EditProfile : ActiveSheet
    data object CustomNotification : ActiveSheet
    data object AppFont : ActiveSheet
    data object AiTheme : ActiveSheet
    data object AiApiConfig : ActiveSheet
    data class DeleteConfirm(val noteId: String, val noteTitle: String) : ActiveSheet
}

data class FolioUiState(
    val notes: List<NoteEntity> = emptyList(),
    val settings: FolioSettings = FolioSettings(),
    val focusSessionCount: Int = 0,
    val focusTotalMinutes: Int = 0,
    val focusRuntime: FocusTimerRuntime = FocusTimerRuntime(),
    val isCloudLoading: Boolean = true,
    val cloudSyncError: String? = null
)

class FolioViewModel(
    private val appContext: Context,
    private val repository: FolioRepository,
    private val cloudRepository: FirestoreFolioRepository,
    private val currentUserId: String,
    val accountEmail: String?,
    val accountDisplayName: String?
) : ViewModel() {

    private val aiService = FolioAiService()

    private val _aiEditorialState = MutableStateFlow<AiEditorialState>(AiEditorialState.Idle)
    val aiEditorialState: StateFlow<AiEditorialState> = _aiEditorialState.asStateFlow()

    private val _aiThemeGenState = MutableStateFlow<AiThemeGenState>(AiThemeGenState.Idle)
    val aiThemeGenState: StateFlow<AiThemeGenState> = _aiThemeGenState.asStateFlow()

    private val _aiCoverGenState = MutableStateFlow<AiCoverGenState>(AiCoverGenState.Idle)
    val aiCoverGenState: StateFlow<AiCoverGenState> = _aiCoverGenState.asStateFlow()

    private val _aiKeyTestState = MutableStateFlow<AiKeyTestState>(AiKeyTestState.Idle)
    val aiKeyTestState: StateFlow<AiKeyTestState> = _aiKeyTestState.asStateFlow()

    private var aiEditorialJob: Job? = null
    private var aiCoverJob: Job? = null
    private var aiKeyTestJob: Job? = null

    private fun currentAiConfig(): AiRuntimeConfig {
        val s = dataState.value.settings
        return AiRuntimeConfig(
            useCustomKey = s.aiUseCustomApiKey,
            customApiKey = s.customGeminiApiKey,
            customTextModel = s.customTextModel,
            customImageModel = s.customImageModel
        )
    }

    // Two-tier Flow error handling: unwrap CancellationException -> FirebaseFirestoreException
    private val cloudNotesFlow: StateFlow<CloudStreamState<List<FirestoreNoteDoc>>> =
        cloudRepository.observeNotes(currentUserId)
            .map<List<FirestoreNoteDoc>, CloudStreamState<List<FirestoreNoteDoc>>> {
                CloudStreamState.Success(it)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(SYNC_TAG, "Error observing cloud notes", rootError)
                emit(CloudStreamState.Error(rootError.localizedMessage ?: "Failed to sync notes"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = CloudStreamState.Loading
            )

    private val cloudSessionsFlow: StateFlow<CloudStreamState<List<FirestoreFocusSessionDoc>>> =
        cloudRepository.observeFocusSessions(currentUserId)
            .map<List<FirestoreFocusSessionDoc>, CloudStreamState<List<FirestoreFocusSessionDoc>>> {
                CloudStreamState.Success(it)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(SYNC_TAG, "Error observing cloud focus sessions", rootError)
                emit(CloudStreamState.Error(rootError.localizedMessage ?: "Failed to sync focus history"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = CloudStreamState.Loading
            )

    val dataState: StateFlow<FolioUiState> = combine(
        cloudNotesFlow,
        repository.localCustomCoversFlow,
        repository.settingsFlow,
        cloudSessionsFlow,
        FocusTimerService.runtimeFlow
    ) { notesState, localCovers, settings, sessionsState, runtime ->
        val noteDocs = (notesState as? CloudStreamState.Success)?.data.orEmpty()
        val mappedNotes = noteDocs.map { doc ->
            doc.toNoteEntity(customCoverPath = localCovers[doc.id])
        }
        val sorted = when (settings.sortOrder) {
            SortOrder.NEWEST -> mappedNotes.sortedByDescending { it.createdAt }
            SortOrder.AZ -> mappedNotes.sortedBy { it.title.lowercase() }
        }
        val sessionDocs = (sessionsState as? CloudStreamState.Success)?.data.orEmpty()
        val syncError = (notesState as? CloudStreamState.Error)?.message
            ?: (sessionsState as? CloudStreamState.Error)?.message

        FolioUiState(
            notes = sorted,
            settings = settings,
            focusSessionCount = sessionDocs.size,
            focusTotalMinutes = sessionDocs.sumOf { it.durationMinutes.toInt() },
            focusRuntime = runtime,
            isCloudLoading = notesState is CloudStreamState.Loading,
            cloudSyncError = syncError
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = FolioUiState()
    )

    private val _activeTab = MutableStateFlow(DockTab.HOME)
    val activeTab: StateFlow<DockTab> = _activeTab.asStateFlow()

    private val _homeFilter = MutableStateFlow(HomeFilter.ALL)
    val homeFilter: StateFlow<HomeFilter> = _homeFilter.asStateFlow()

    private val _activeDeckIndex = MutableStateFlow(0)
    val activeDeckIndex: StateFlow<Int> = _activeDeckIndex.asStateFlow()

    private val _selectedNoteId = MutableStateFlow<String?>(null)
    val selectedNoteId: StateFlow<String?> = _selectedNoteId.asStateFlow()

    private val _heroOriginRect = MutableStateFlow<Rect?>(null)
    val heroOriginRect: StateFlow<Rect?> = _heroOriginRect.asStateFlow()

    private val _activeSheet = MutableStateFlow<ActiveSheet>(ActiveSheet.None)
    val activeSheet: StateFlow<ActiveSheet> = _activeSheet.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _isExporting = MutableStateFlow(false)
    val isExporting: StateFlow<Boolean> = _isExporting.asStateFlow()

    private val _lastExport = MutableStateFlow<ExportResult?>(null)
    val lastExport: StateFlow<ExportResult?> = _lastExport.asStateFlow()

    private var toastJob: Job? = null

    init {
        viewModelScope.launch {
            val s = repository.settingsStore.getSettingsOnce()
            val goal = FolioAssets.focusGoals.getOrElse(s.focusGoalIdx) { "Sketch" }
            FocusTimerService.syncIdleConfig(goal, s.focusMinutes)

            val initialName = accountDisplayName?.takeIf { it.isNotBlank() }
                ?: s.username.ifBlank { "raw_dev" }
            cloudRepository.ensureProfileAndSeedNotes(initialName, s).onFailure { err ->
                Log.w(SYNC_TAG, "Initial cloud profile/seed failed", err)
            }
        }

        // Keep local appearance & profile synced with user's cloud profile document
        viewModelScope.launch {
            cloudRepository.observeUserProfile(currentUserId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(SYNC_TAG, "Profile sync error", firestoreError ?: error)
                }
                .collect { profile ->
                    if (profile != null) {
                        val local = repository.settingsStore.getSettingsOnce()
                        if (local.username != profile.username || local.avatar != profile.avatar) {
                            repository.updateProfile(profile.username, profile.avatar, local.customAvatarPath)
                        }
                        if (local.themeName != profile.themeName ||
                            local.themeAccentHex != profile.themeAccentHex ||
                            local.themeBgHex != profile.themeBgHex
                        ) {
                            repository.updateTheme(profile.themeName, profile.themeAccentHex, profile.themeBgHex)
                        }
                        if (local.fontKey != profile.fontKey && local.fontKey != "custom") {
                            repository.updateFont(profile.fontKey, profile.fontLabel, null)
                        }
                        val cloudSort = SortOrder.entries.firstOrNull { it.key == profile.sortOrder }
                            ?: SortOrder.NEWEST
                        if (local.sortOrder != cloudSort) {
                            repository.updateSortOrder(cloudSort)
                        }
                    }
                }
        }
    }

    fun showToast(message: String) {
        toastJob?.cancel()
        _toastMessage.value = message
        toastJob = viewModelScope.launch {
            delay(2_400L)
            _toastMessage.value = null
        }
    }

    fun selectDockTab(tab: DockTab) {
        if (tab == DockTab.SEARCH) {
            _activeSheet.value = ActiveSheet.Search
        } else {
            _activeSheet.value = ActiveSheet.None
            _activeTab.value = tab
        }
    }

    fun setHomeFilter(filter: HomeFilter) {
        _homeFilter.value = filter
        _activeDeckIndex.value = 0
    }

    fun setDeckIndex(index: Int) {
        _activeDeckIndex.value = index.coerceAtLeast(0)
    }

    fun openNote(noteId: String, originRect: Rect? = null) {
        _activeSheet.value = ActiveSheet.None
        _heroOriginRect.value = originRect
        _lastExport.value = null
        clearAiEditorialState()
        _selectedNoteId.value = noteId
    }

    fun closeNote() {
        _selectedNoteId.value = null
        _lastExport.value = null
        clearAiEditorialState()
    }

    fun openSheet(sheet: ActiveSheet) {
        if (sheet is ActiveSheet.AiTheme) {
            _aiThemeGenState.value = AiThemeGenState.Idle
        }
        if (sheet is ActiveSheet.AiApiConfig) {
            _aiKeyTestState.value = AiKeyTestState.Idle
        }
        _activeSheet.value = sheet
    }

    fun dismissSheet() {
        _activeSheet.value = ActiveSheet.None
        _aiThemeGenState.value = AiThemeGenState.Idle
        _aiKeyTestState.value = AiKeyTestState.Idle
    }

    fun testCustomApiKey(apiKey: String, textModel: String) {
        aiKeyTestJob?.cancel()
        aiKeyTestJob = viewModelScope.launch {
            _aiKeyTestState.value = AiKeyTestState.Testing
            val res = aiService.testCustomApiKey(apiKey, textModel)
            res.onSuccess { msg ->
                _aiKeyTestState.value = AiKeyTestState.Success(msg)
            }.onFailure { err ->
                _aiKeyTestState.value = AiKeyTestState.Error(
                    err.localizedMessage ?: "Connection test failed."
                )
            }
        }
    }

    fun saveAiApiConfig(
        useCustomKey: Boolean,
        apiKey: String,
        textModel: String,
        imageModel: String
    ) {
        viewModelScope.launch {
            if (useCustomKey && apiKey.isBlank()) {
                _aiKeyTestState.value = AiKeyTestState.Error("Paste a Gemini API key before activating custom mode.")
                return@launch
            }
            repository.updateAiApiConfig(useCustomKey, apiKey, textModel, imageModel)
            _activeSheet.value = ActiveSheet.None
            _aiKeyTestState.value = AiKeyTestState.Idle
            showToast(if (useCustomKey) "Custom Gemini API Key Active ✓" else "Switched to Built-in AI ✓")
        }
    }

    fun resetAiApiToDefault() {
        viewModelScope.launch {
            repository.updateAiApiConfig(false, "", "gemini-2.5-flash", "gemini-2.5-flash-image")
            _activeSheet.value = ActiveSheet.None
            _aiKeyTestState.value = AiKeyTestState.Idle
            showToast("Reset to Built-in Firebase AI ✓")
        }
    }

    // Gemini Editorial Assistant inside Note Detail
    fun runNoteAiAction(note: NoteEntity, label: String, instruction: String) {
        aiEditorialJob?.cancel()
        aiEditorialJob = viewModelScope.launch {
            _aiEditorialState.value = AiEditorialState.Loading(label)
            try {
                val result = aiService.streamNoteAssistant(
                    noteTitle = note.title,
                    noteCategory = note.category,
                    noteBody = note.body,
                    instruction = instruction,
                    config = currentAiConfig(),
                    onChunk = { accumulated ->
                        _aiEditorialState.value = AiEditorialState.Streaming(label, accumulated)
                    }
                )
                if (result.isNotBlank()) {
                    _aiEditorialState.value = AiEditorialState.Success(label, result)
                } else {
                    _aiEditorialState.value = AiEditorialState.Error("Gemini returned an empty response.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(AI_TAG, "Gemini editorial generation timed out", e)
                _aiEditorialState.value = AiEditorialState.Error("Gemini timed out. Please try again.")
            } catch (e: QuotaExceededException) {
                Log.e(AI_TAG, "Gemini editorial quota exceeded", e)
                _aiEditorialState.value = AiEditorialState.Error("AI quota reached. Tap Replace API Key to switch to your own Gemini key.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AI_TAG, "Gemini editorial generation failed", e)
                _aiEditorialState.value = AiEditorialState.Error(
                    e.localizedMessage ?: "Gemini request failed."
                )
            }
        }
    }

    fun clearAiEditorialState() {
        aiEditorialJob?.cancel()
        _aiEditorialState.value = AiEditorialState.Idle
    }

    fun applyAiOutputToNote(note: NoteEntity, generatedText: String, replaceBody: Boolean) {
        val nextBody = if (replaceBody || note.body.isBlank()) {
            generatedText.trim()
        } else {
            "${note.body.trimEnd()}\n\n${generatedText.trim()}"
        }
        viewModelScope.launch {
            cloudRepository.updateNoteContent(note.id, note.title, nextBody)
                .onSuccess {
                    clearAiEditorialState()
                    showToast(if (replaceBody) "Note Updated with Gemini ✓" else "Appended to Note ✓")
                }
                .onFailure {
                    showToast("Sync failed · Try again")
                }
        }
    }

    // Gemini Multimodal / Prompt AI Colour Theme Generator
    fun generateAiThemeWithGemini(moodPrompt: String, imageUri: Uri?) {
        viewModelScope.launch {
            _aiThemeGenState.value = AiThemeGenState.Loading
            try {
                val palette = aiService.generateThemePalette(
                    context = appContext,
                    moodPrompt = moodPrompt,
                    imageUri = imageUri,
                    config = currentAiConfig()
                )
                repository.updateTheme(palette.name, palette.accentHex, palette.bgHex)
                cloudRepository.syncTheme(palette.name, palette.accentHex, palette.bgHex)
                _aiThemeGenState.value = AiThemeGenState.Idle
                _activeSheet.value = ActiveSheet.None
                showToast("Gemini Theme · ${palette.name}")
            } catch (e: TimeoutCancellationException) {
                Log.e(AI_TAG, "Gemini theme generation timed out", e)
                _aiThemeGenState.value = AiThemeGenState.Error("Theme generation timed out. Please try again.")
            } catch (e: QuotaExceededException) {
                Log.e(AI_TAG, "Gemini theme quota exceeded", e)
                _aiThemeGenState.value = AiThemeGenState.Error("AI quota reached. Tap Replace API Key below to use your own Gemini key.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AI_TAG, "Gemini theme generation failed", e)
                _aiThemeGenState.value = AiThemeGenState.Error(
                    e.localizedMessage ?: "Could not generate theme."
                )
            }
        }
    }

    // Gemini Cinematic Poster Cover Generator (gemini-nano-banana-2.1)
    fun generateNotePosterCover(
        note: NoteEntity,
        style: PosterArtStyle,
        customDirection: String = ""
    ) {
        aiCoverJob?.cancel()
        aiCoverJob = viewModelScope.launch {
            _aiCoverGenState.value = AiCoverGenState.Loading(note.id, style.label)
            try {
                val bitmap = aiService.generateNotePosterCover(
                    noteTitle = note.title,
                    noteCategory = note.category,
                    noteBody = note.body,
                    style = style,
                    customDirection = customDirection,
                    config = currentAiConfig()
                )
                val savedPath = repository.saveGeneratedCoverBitmap(bitmap, note.id)
                bitmap.recycle()
                if (savedPath != null) {
                    repository.setLocalCustomCoverPath(note.id, savedPath)
                    _aiCoverGenState.value = AiCoverGenState.Idle
                    showToast("AI Poster Cover Ready ✓")
                } else {
                    _aiCoverGenState.value = AiCoverGenState.Error(
                        note.id,
                        "Could not save generated poster image."
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(AI_TAG, "AI poster generation timed out after 60s", e)
                _aiCoverGenState.value = AiCoverGenState.Error(
                    note.id,
                    "Poster generation timed out after 60 seconds. Please try again."
                )
            } catch (e: QuotaExceededException) {
                Log.e(AI_TAG, "AI poster quota exceeded", e)
                _aiCoverGenState.value = AiCoverGenState.Error(
                    note.id,
                    "Image generation quota reached. Ensure Firebase Blaze billing & rate limits allow image generation."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AI_TAG, "AI poster generation failed", e)
                _aiCoverGenState.value = AiCoverGenState.Error(
                    note.id,
                    e.localizedMessage ?: "Poster generation failed."
                )
            }
        }
    }

    fun clearAiCoverError() {
        if (_aiCoverGenState.value is AiCoverGenState.Error) {
            _aiCoverGenState.value = AiCoverGenState.Idle
        }
    }

    fun createNote(title: String, category: String, coverId: String, body: String) {
        viewModelScope.launch {
            cloudRepository.createNote(title, category, coverId, body)
                .onSuccess { created ->
                    _activeSheet.value = ActiveSheet.None
                    _activeTab.value = DockTab.HOME
                    _homeFilter.value = HomeFilter.ALL
                    _activeDeckIndex.value = 0
                    showToast("Note Synced to Cloud ✓")
                    openNote(created.id)
                }
                .onFailure {
                    showToast("Could not create note · Check connection")
                }
        }
    }

    fun updateNoteContent(note: NoteEntity, newTitle: String, newBody: String) {
        viewModelScope.launch {
            cloudRepository.updateNoteContent(note.id, newTitle, newBody)
                .onFailure {
                    showToast("Could not save changes")
                }
        }
    }

    fun toggleChecklistLine(note: NoteEntity, lineIndex: Int) {
        val lines = note.body.lines().toMutableList()
        if (lineIndex !in lines.indices) return
        val line = lines[lineIndex]
        val trimmed = line.trimStart()
        val leading = line.substring(0, line.length - trimmed.length)
        lines[lineIndex] = when {
            trimmed.startsWith("[ ] ") -> "$leading[x] ${trimmed.removePrefix("[ ] ")}"
            trimmed.startsWith("[x] ", ignoreCase = true) -> "$leading[ ] ${trimmed.drop(4)}"
            else -> return
        }
        viewModelScope.launch {
            cloudRepository.updateNoteContent(note.id, note.title, lines.joinToString("\n"))
                .onFailure {
                    showToast("Could not update checklist")
                }
        }
    }

    fun togglePin(note: NoteEntity) {
        viewModelScope.launch {
            val next = !note.pinned
            cloudRepository.updateNotePinned(note.id, next)
                .onSuccess {
                    showToast(if (next) "Pinned to Deck ★" else "Unpinned")
                }
                .onFailure {
                    showToast("Could not update pin")
                }
        }
    }

    fun cycleCategory(note: NoteEntity) {
        val cats = FolioAssets.categories
        val idx = cats.indexOf(note.category)
        val nextCat = cats[(idx + 1).mod(cats.size)]
        viewModelScope.launch {
            cloudRepository.updateNoteCategory(note.id, nextCat)
                .onSuccess {
                    showToast("Category · $nextCat")
                }
                .onFailure {
                    showToast("Could not update category")
                }
        }
    }

    fun cycleCover(note: NoteEntity) {
        val covers = FolioAssets.covers
        val idx = covers.indexOfFirst { it.id == note.coverId }
        val nextCover = covers[(idx + 1).mod(covers.size)]
        viewModelScope.launch {
            repository.setLocalCustomCoverPath(note.id, null)
            cloudRepository.updateNoteCoverId(note.id, nextCover.id)
                .onSuccess {
                    showToast("Cover · ${nextCover.name}")
                }
                .onFailure {
                    showToast("Could not update cover")
                }
        }
    }

    fun setCustomCoverFromGallery(note: NoteEntity, uri: Uri) {
        viewModelScope.launch {
            val savedPath = repository.saveCustomCover(uri, note.id)
            if (savedPath != null) {
                repository.setLocalCustomCoverPath(note.id, savedPath)
                showToast("Custom Cover Set ✓")
            } else {
                showToast("Could not load image")
            }
        }
    }

    fun confirmDeleteNote(noteId: String) {
        viewModelScope.launch {
            cloudRepository.deleteNote(noteId)
                .onSuccess {
                    repository.setLocalCustomCoverPath(noteId, null)
                    _activeSheet.value = ActiveSheet.None
                    if (_selectedNoteId.value == noteId) {
                        _selectedNoteId.value = null
                    }
                    showToast("Note Deleted")
                }
                .onFailure {
                    showToast("Could not delete note")
                }
        }
    }

    fun exportNote(
        note: NoteEntity,
        theme: ExportTheme,
        fontSizePt: Int,
        format: ExportFormat
    ) {
        if (_isExporting.value) return
        viewModelScope.launch {
            _isExporting.value = true
            val result = NoteExportEngine.exportNote(appContext, note, theme, fontSizePt, format)
            _isExporting.value = false
            result.onSuccess { exported ->
                _lastExport.value = exported
                showToast("Saved ${exported.fileName} (${exported.savedLocationLabel})")
            }.onFailure {
                showToast("Export failed")
            }
        }
    }

    fun shareLastExport() {
        val last = _lastExport.value ?: return
        NoteExportEngine.launchShareIntent(appContext, last)
    }

    // Focus controls
    fun cycleFocusGoal() {
        val current = dataState.value.settings
        val nextIdx = (current.focusGoalIdx + 1) % FolioAssets.focusGoals.size
        val goal = FolioAssets.focusGoals[nextIdx]
        viewModelScope.launch {
            repository.updateFocusConfig(nextIdx, current.focusMinutes)
            FocusTimerService.syncIdleConfig(goal, current.focusMinutes)
        }
    }

    fun setFocusMinutes(minutes: Int) {
        val clamped = minutes.coerceIn(1, 60)
        val current = dataState.value.settings
        val goal = FolioAssets.focusGoals.getOrElse(current.focusGoalIdx) { "Sketch" }
        FocusTimerService.syncIdleConfig(goal, clamped)
        viewModelScope.launch {
            repository.updateFocusConfig(current.focusGoalIdx, clamped)
        }
    }

    fun commitStartFocus() {
        val settings = dataState.value.settings
        val goal = FolioAssets.focusGoals.getOrElse(settings.focusGoalIdx) { "Sketch" }
        FocusTimerService.start(appContext, goal, settings.focusMinutes)
        showToast("Focus Started · ${settings.focusMinutes}m")
    }

    fun toggleFocusPauseResume() {
        when (dataState.value.focusRuntime.status) {
            FocusStatus.FOCUSING -> {
                FocusTimerService.pause(appContext)
                showToast("Focus Paused")
            }
            FocusStatus.PAUSED -> {
                FocusTimerService.resume(appContext)
                showToast("Focus Resumed")
            }
            else -> Unit
        }
    }

    fun resetFocusTimer() {
        val settings = dataState.value.settings
        val goal = FolioAssets.focusGoals.getOrElse(settings.focusGoalIdx) { "Sketch" }
        FocusTimerService.reset(appContext, goal, settings.focusMinutes)
        showToast("Timer Reset")
    }

    // Profile & Settings
    fun saveProfile(username: String, avatar: String, customAvatarPath: String?) {
        viewModelScope.launch {
            repository.updateProfile(username, avatar, customAvatarPath)
            cloudRepository.syncProfileFields(username, avatar)
            _activeSheet.value = ActiveSheet.None
            showToast("Profile Synced ✓")
        }
    }

    suspend fun importAvatarFromGallery(uri: Uri): String? = repository.saveGalleryAvatar(uri)

    fun saveAndScheduleNotification(
        hour: Int,
        min: Int,
        amPm: String,
        title: String,
        msg: String
    ) {
        viewModelScope.launch {
            repository.updateNotification(true, hour, min, amPm, title, msg)
            ReminderScheduler.scheduleDaily(appContext, hour, min, amPm, title, msg)
            _activeSheet.value = ActiveSheet.None
            val timeStr = "%d:%02d %s".format(hour, min, amPm)
            showToast("Reminder Set · $timeStr")
        }
    }

    fun disableNotification() {
        val s = dataState.value.settings
        viewModelScope.launch {
            repository.updateNotification(false, s.notifHour, s.notifMin, s.notifAmPm, s.notifTitle, s.notifMsg)
            ReminderScheduler.cancel(appContext)
            _activeSheet.value = ActiveSheet.None
            showToast("Daily Reminder Off")
        }
    }

    fun selectFontPreset(key: String, label: String) {
        viewModelScope.launch {
            repository.updateFont(key, label, null)
            cloudRepository.syncFont(key, label)
            showToast("Font · $label")
        }
    }

    fun importCustomFont(uri: Uri) {
        viewModelScope.launch {
            val saved = repository.saveCustomFont(uri)
            if (saved != null) {
                repository.updateFont("custom", saved.second, saved.first)
                showToast("Loaded Font · ${saved.second}")
            } else {
                showToast("Invalid font file (.ttf / .otf)")
            }
        }
    }

    fun selectAiThemePreset(preset: AiThemePreset) {
        viewModelScope.launch {
            repository.updateTheme(preset.name, preset.accentHex, preset.bgHex)
            cloudRepository.syncTheme(preset.name, preset.accentHex, preset.bgHex)
            showToast("Theme · ${preset.name}")
        }
    }

    fun applyJsonTheme(rawJson: String): Boolean {
        val trimmed = rawJson.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val parsed = runCatching {
            val obj = JSONObject(trimmed)
            val name = obj.optString("name", "Custom AI").trim().ifBlank { "Custom AI" }
            val accent = obj.optString("accent", "").trim()
            val bg = obj.optString("bg", "#000000").trim()
            val hexRegex = Regex("^#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?$")
            if (!hexRegex.matches(accent)) return@runCatching null
            val validBg = if (hexRegex.matches(bg)) bg else "#000000"
            Triple(name, accent.uppercase(), validBg.uppercase())
        }.getOrNull()

        if (parsed == null) {
            showToast("Invalid JSON · Expect {\"name\",\"accent\",\"bg\"}")
            return false
        }
        viewModelScope.launch {
            repository.updateTheme(parsed.first, parsed.second, parsed.third)
            cloudRepository.syncTheme(parsed.first, parsed.second, parsed.third)
            _activeSheet.value = ActiveSheet.None
            showToast("Applied · ${parsed.first}")
        }
        return true
    }

    fun resetThemeToDefault() {
        viewModelScope.launch {
            repository.updateTheme("Warm Cream", "#EDE8D0", "#000000")
            cloudRepository.syncTheme("Warm Cream", "#EDE8D0", "#000000")
            showToast("Theme Reset · Warm Cream")
        }
    }

    fun updateAnimSpeed(speed: Float) {
        viewModelScope.launch { repository.updateAnimSpeed(speed) }
    }

    fun updateNoteSpacing(spacing: Int) {
        viewModelScope.launch { repository.updateNoteSpacing(spacing) }
    }

    fun updateCardRoundness(roundness: Int) {
        viewModelScope.launch { repository.updateCardRoundness(roundness) }
    }

    fun updateSortOrder(order: SortOrder) {
        viewModelScope.launch {
            repository.updateSortOrder(order)
            cloudRepository.syncSortOrder(order)
            showToast(if (order == SortOrder.NEWEST) "Sorted · Newest" else "Sorted · A–Z")
        }
    }

    fun resetDemoNotes() {
        viewModelScope.launch {
            cloudRepository.resetDemoNotes()
                .onSuccess {
                    _activeDeckIndex.value = 0
                    showToast("Demo Notes Restored to Cloud ✓")
                }
                .onFailure {
                    showToast("Could not restore demo notes")
                }
        }
    }
}
