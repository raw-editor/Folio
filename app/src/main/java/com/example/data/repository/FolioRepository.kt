package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.example.data.local.FolioDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.model.FocusSessionEntity
import com.example.data.model.FolioAssets
import com.example.data.model.FolioSettings
import com.example.data.model.NoteEntity
import com.example.data.model.SortOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.min

class FolioRepository(private val context: Context) {

    private val db by lazy { FolioDatabase.getInstance(context) }
    private val noteDao by lazy { db.noteDao() }
    private val focusDao by lazy { db.focusSessionDao() }
    val settingsStore = SettingsDataStore(context)

    private val localCoverPrefs by lazy {
        context.applicationContext.getSharedPreferences("folio_local_covers", Context.MODE_PRIVATE)
    }
    private val _localCustomCovers = kotlinx.coroutines.flow.MutableStateFlow<Map<String, String>>(emptyMap())
    val localCustomCoversFlow: Flow<Map<String, String>> = kotlinx.coroutines.flow.flow {
        val loaded = withContext(Dispatchers.IO) { loadLocalCoversMap() }
        _localCustomCovers.value = loaded
        _localCustomCovers.collect { emit(it) }
    }

    private fun loadLocalCoversMap(): Map<String, String> =
        localCoverPrefs.all.mapNotNull { (k, v) ->
            val path = v as? String
            if (!path.isNullOrBlank()) k to path else null
        }.toMap()

    fun setLocalCustomCoverPath(noteId: String, path: String?) {
        val editor = localCoverPrefs.edit()
        if (path.isNullOrBlank()) {
            editor.remove(noteId)
        } else {
            editor.putString(noteId, path)
        }
        editor.apply()
        val next = _localCustomCovers.value.toMutableMap()
        if (path.isNullOrBlank()) next.remove(noteId) else next[noteId] = path
        _localCustomCovers.value = next
    }

    val notesFlow: Flow<List<NoteEntity>> by lazy { noteDao.observeAllNotes() }
    val settingsFlow: Flow<FolioSettings> = settingsStore.settingsFlow
    val focusSessionCountFlow: Flow<Int> by lazy { focusDao.observeSessionCount() }
    val focusTotalMinutesFlow: Flow<Int> by lazy { focusDao.observeTotalMinutes() }

    suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
        if (!settingsStore.isSeeded()) {
            if (noteDao.count() == 0) {
                noteDao.upsertAll(FolioAssets.defaultDemoNotes())
            }
            settingsStore.markSeeded()
        }
    }

    suspend fun resetDemoNotes() = withContext(Dispatchers.IO) {
        noteDao.deleteAll()
        noteDao.upsertAll(FolioAssets.defaultDemoNotes())
    }

    suspend fun createNote(
        title: String,
        category: String,
        coverId: String,
        body: String
    ): NoteEntity = withContext(Dispatchers.IO) {
        val (shortDate, fullDate) = FolioAssets.currentDateLabels()
        val now = System.currentTimeMillis()
        val note = NoteEntity(
            id = "note-${UUID.randomUUID().toString().take(8)}",
            title = title.trim().ifBlank { "UNTITLED NOTE" }.uppercase(),
            dateLabel = shortDate,
            fullDate = fullDate,
            category = category,
            pinned = false,
            coverId = coverId,
            customCoverPath = null,
            createdAt = now,
            updatedAt = now,
            body = body.trim()
        )
        noteDao.upsert(note)
        note
    }

    suspend fun updateNote(note: NoteEntity) = withContext(Dispatchers.IO) {
        noteDao.upsert(note.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteNote(id: String) = withContext(Dispatchers.IO) {
        noteDao.deleteById(id)
    }

    suspend fun recordFocusSession(goalActivity: String, minutes: Int) = withContext(Dispatchers.IO) {
        focusDao.insert(
            FocusSessionEntity(
                goalActivity = goalActivity,
                durationMinutes = minutes,
                completedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun saveGalleryAvatar(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext null
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: return@withContext null
            val side = min(decoded.width, decoded.height)
            val left = (decoded.width - side) / 2
            val top = (decoded.height - side) / 2
            val square = Bitmap.createBitmap(decoded, left, top, side, side)
            val scaled = Bitmap.createScaledBitmap(square, 512, 512, true)
            val target = File(context.filesDir, "avatar_${System.currentTimeMillis()}.jpg")
            // Clean previous avatars
            context.filesDir.listFiles { f -> f.name.startsWith("avatar_") }?.forEach { it.delete() }
            FileOutputStream(target).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            if (square !== decoded) square.recycle()
            if (scaled !== square) scaled.recycle()
            decoded.recycle()
            target.absolutePath
        }.getOrNull()
    }

    suspend fun saveCustomCover(uri: Uri, noteId: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext null
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: return@withContext null
            val maxDim = 1440
            val scale = min(1f, maxDim.toFloat() / maxOf(decoded.width, decoded.height))
            val outW = (decoded.width * scale).toInt().coerceAtLeast(1)
            val outH = (decoded.height * scale).toInt().coerceAtLeast(1)
            val scaled = if (scale < 1f) Bitmap.createScaledBitmap(decoded, outW, outH, true) else decoded
            val dir = File(context.filesDir, "covers").apply { mkdirs() }
            val target = File(dir, "cover_${noteId}_${System.currentTimeMillis()}.jpg")
            FileOutputStream(target).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            if (scaled !== decoded) scaled.recycle()
            decoded.recycle()
            target.absolutePath
        }.getOrNull()
    }

    suspend fun saveGeneratedCoverBitmap(bitmap: Bitmap, noteId: String): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val maxDim = 1280
                val scale = min(1f, maxDim.toFloat() / maxOf(bitmap.width, bitmap.height))
                val outW = (bitmap.width * scale).toInt().coerceAtLeast(1)
                val outH = (bitmap.height * scale).toInt().coerceAtLeast(1)
                val scaled = if (scale < 1f) Bitmap.createScaledBitmap(bitmap, outW, outH, true) else bitmap
                val dir = File(context.filesDir, "covers").apply { mkdirs() }
                val target = File(dir, "ai_poster_${noteId}_${System.currentTimeMillis()}.jpg")
                FileOutputStream(target).use { out ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, 92, out)
                }
                if (scaled !== bitmap) scaled.recycle()
                target.absolutePath
            }.getOrNull()
        }

    suspend fun saveCustomFont(uri: Uri): Pair<String, String>? = withContext(Dispatchers.IO) {
        runCatching {
            val target = File(context.filesDir, "custom_font_${System.currentTimeMillis()}.ttf")
            context.filesDir.listFiles { f -> f.name.startsWith("custom_font_") }?.forEach { it.delete() }
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(target).use { output -> input.copyTo(output) }
            } ?: return@withContext null
            // Verify Android can load this Typeface cleanly
            val tf = android.graphics.Typeface.createFromFile(target)
            if (tf == null) {
                target.delete()
                return@withContext null
            }
            val displayName = uri.lastPathSegment
                ?.substringAfterLast('/')
                ?.substringAfterLast(':')
                ?.substringBeforeLast('.')
                ?.replace('_', ' ')
                ?.take(22)
                ?.ifBlank { "Custom Font" } ?: "Custom Font"
            target.absolutePath to displayName
        }.getOrNull()
    }

    suspend fun updateProfile(username: String, avatar: String, customAvatarPath: String?) =
        settingsStore.updateProfile(username, avatar, customAvatarPath)

    suspend fun updateNotification(
        enabled: Boolean,
        hour: Int,
        min: Int,
        amPm: String,
        title: String,
        msg: String
    ) = settingsStore.updateNotification(enabled, hour, min, amPm, title, msg)

    suspend fun updateFont(fontKey: String, fontLabel: String, customFontPath: String?) =
        settingsStore.updateFont(fontKey, fontLabel, customFontPath)

    suspend fun updateTheme(name: String, accentHex: String, bgHex: String) =
        settingsStore.updateTheme(name, accentHex, bgHex)

    suspend fun updateAnimSpeed(speed: Float) = settingsStore.updateAnimSpeed(speed)
    suspend fun updateNoteSpacing(spacing: Int) = settingsStore.updateNoteSpacing(spacing)
    suspend fun updateCardRoundness(roundness: Int) = settingsStore.updateCardRoundness(roundness)
    suspend fun updateSortOrder(order: SortOrder) = settingsStore.updateSortOrder(order)
    suspend fun updateFocusConfig(goalIdx: Int, minutes: Int) =
        settingsStore.updateFocusConfig(goalIdx, minutes)

    suspend fun updateAiApiConfig(
        useCustomKey: Boolean,
        apiKey: String,
        textModel: String,
        imageModel: String
    ) = settingsStore.updateAiApiConfig(useCustomKey, apiKey, textModel, imageModel)
}
