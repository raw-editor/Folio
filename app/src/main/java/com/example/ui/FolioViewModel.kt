package com.example.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.compose.ui.geometry.Rect
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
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
import com.example.platform.ai.FolioAiService
import com.example.platform.export.ExportResult
import com.example.platform.export.NoteExportEngine
import com.example.platform.focus.FocusTimerRuntime
import com.example.platform.focus.FocusTimerService
import com.example.platform.notifications.ReminderScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONObject

private const val AI_TAG = "FolioAiViewModel"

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

sealed interface ActiveSheet {
    data object None : ActiveSheet
    data object NewNote : ActiveSheet
    data object Search : ActiveSheet
    data object EditProfile : ActiveSheet
    data object CustomNotification : ActiveSheet
    data object AppFont : ActiveSheet
    data object AiTheme : ActiveSheet
    data class DeleteConfirm(val noteId: String, val noteTitle: String) : ActiveSheet
}

data class FolioUiState(
    val notes: List<NoteEntity> = emptyList(),
    val settings: FolioSettings = FolioSettings(),
    val focusSessionCount: Int = 0,
    val focusTotalMinutes: Int = 0,
    val focusRuntime: FocusTimerRuntime = FocusTimerRuntime()
)

class FolioViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val repository = FolioRepository(appContext)
    private val aiService = FolioAiService()

    private val _aiEditorialState = MutableStateFlow<AiEditorialState>(AiEditorialState.Idle)
    val aiEditorialState: StateFlow<AiEditorialState> = _aiEditorialState.asStateFlow()

    private val _aiThemeGenState = MutableStateFlow<AiThemeGenState>(AiThemeGenState.Idle)
    val aiThemeGenState: StateFlow<AiThemeGenState> = _aiThemeGenState.asStateFlow()

    private var aiEditorialJob: Job? = null

    val dataState: StateFlow<FolioUiState> = combine(
        repository.notesFlow,
        repository.settingsFlow,
        repository.focusSessionCountFlow,
        repository.focusTotalMinutesFlow,
        FocusTimerService.runtimeFlow
    ) { notes, settings, sessions, totalMins, runtime ->
        val sorted = when (settings.sortOrder) {
            SortOrder.NEWEST -> notes.sortedByDescending { it.createdAt }
            SortOrder.AZ -> notes.sortedBy { it.title.lowercase() }
        }
        FolioUiState(
            notes = sorted,
            settings = settings,
            focusSessionCount = sessions,
            focusTotalMinutes = totalMins,
            focusRuntime = runtime
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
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
            repository.ensureSeeded()
            val s = repository.settingsStore.getSettingsOnce()
            val goal = FolioAssets.focusGoals.getOrElse(s.focusGoalIdx) { "Sketch" }
            FocusTimerService.syncIdleConfig(goal, s.focusMinutes)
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
        _activeSheet.value = sheet
    }

    fun dismissSheet() {
        _activeSheet.value = ActiveSheet.None
        _aiThemeGenState.value = AiThemeGenState.Idle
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
                _aiEditorialState.value = AiEditorialState.Error(
                    "Gemini timed out. Please try again."
                )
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
            repository.updateNote(note.copy(body = nextBody))
            clearAiEditorialState()
            showToast(if (replaceBody) "Note Updated with Gemini ✓" else "Appended to Note ✓")
        }
    }

    // Gemini Multimodal / Prompt AI Colour Theme Generator
    fun generateAiThemeWithGemini(moodPrompt: String, imageUri: Uri?) {
        viewModelScope.launch {
            _aiThemeGenState.value = AiThemeGenState.Loading
            try {
                val palette = aiService.generateThemePalette(appContext, moodPrompt, imageUri)
                repository.updateTheme(palette.name, palette.accentHex, palette.bgHex)
                _aiThemeGenState.value = AiThemeGenState.Idle
                _activeSheet.value = ActiveSheet.None
                showToast("Gemini Theme · ${palette.name}")
            } catch (e: TimeoutCancellationException) {
                Log.e(AI_TAG, "Gemini theme generation timed out", e)
                _aiThemeGenState.value = AiThemeGenState.Error("Theme generation timed out. Please try again.")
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

    fun createNote(title: String, category: String, coverId: String, body: String) {
        viewModelScope.launch {
            val created = repository.createNote(title, category, coverId, body)
            _activeSheet.value = ActiveSheet.None
            _activeTab.value = DockTab.HOME
            _homeFilter.value = HomeFilter.ALL
            _activeDeckIndex.value = 0
            showToast("Note Created ✓")
            openNote(created.id)
        }
    }

    fun updateNoteContent(note: NoteEntity, newTitle: String, newBody: String) {
        viewModelScope.launch {
            repository.updateNote(note.copy(title = newTitle, body = newBody))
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
            repository.updateNote(note.copy(body = lines.joinToString("\n")))
        }
    }

    fun togglePin(note: NoteEntity) {
        viewModelScope.launch {
            val next = !note.pinned
            repository.updateNote(note.copy(pinned = next))
            showToast(if (next) "Pinned to Deck ★" else "Unpinned")
        }
    }

    fun cycleCategory(note: NoteEntity) {
        val cats = FolioAssets.categories
        val idx = cats.indexOf(note.category)
        val nextCat = cats[(idx + 1).mod(cats.size)]
        viewModelScope.launch {
            repository.updateNote(note.copy(category = nextCat))
            showToast("Category · $nextCat")
        }
    }

    fun cycleCover(note: NoteEntity) {
        val covers = FolioAssets.covers
        val idx = covers.indexOfFirst { it.id == note.coverId }
        val nextCover = covers[(idx + 1).mod(covers.size)]
        viewModelScope.launch {
            repository.updateNote(note.copy(coverId = nextCover.id, customCoverPath = null))
            showToast("Cover · ${nextCover.name}")
        }
    }

    fun setCustomCoverFromGallery(note: NoteEntity, uri: Uri) {
        viewModelScope.launch {
            val savedPath = repository.saveCustomCover(uri, note.id)
            if (savedPath != null) {
                repository.updateNote(note.copy(customCoverPath = savedPath))
                showToast("Custom Cover Set ✓")
            } else {
                showToast("Could not load image")
            }
        }
    }

    fun confirmDeleteNote(noteId: String) {
        viewModelScope.launch {
            repository.deleteNote(noteId)
            _activeSheet.value = ActiveSheet.None
            if (_selectedNoteId.value == noteId) {
                _selectedNoteId.value = null
            }
            showToast("Note Deleted")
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
            _activeSheet.value = ActiveSheet.None
            showToast("Profile Updated ✓")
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
            _activeSheet.value = ActiveSheet.None
            showToast("Applied · ${parsed.first}")
        }
        return true
    }

    fun resetThemeToDefault() {
        viewModelScope.launch {
            repository.updateTheme("Warm Cream", "#EDE8D0", "#000000")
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
            showToast(if (order == SortOrder.NEWEST) "Sorted · Newest" else "Sorted · A–Z")
        }
    }

    fun resetDemoNotes() {
        viewModelScope.launch {
            repository.resetDemoNotes()
            _activeDeckIndex.value = 0
            showToast("Demo Notes Restored ✓")
        }
    }
}
