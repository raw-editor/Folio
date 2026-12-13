package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.FolioSettings
import com.example.data.model.SortOrder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.folioDataStore: DataStore<Preferences> by preferencesDataStore(name = "folio_prefs")

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val USERNAME = stringPreferencesKey("username")
        val AVATAR = stringPreferencesKey("avatar")
        val CUSTOM_AVATAR_PATH = stringPreferencesKey("custom_avatar_path")
        val NOTIF_ENABLED = booleanPreferencesKey("notif_enabled")
        val NOTIF_HOUR = intPreferencesKey("notif_hour")
        val NOTIF_MIN = intPreferencesKey("notif_min")
        val NOTIF_AMPM = stringPreferencesKey("notif_ampm")
        val NOTIF_TITLE = stringPreferencesKey("notif_title")
        val NOTIF_MSG = stringPreferencesKey("notif_msg")
        val FONT_KEY = stringPreferencesKey("font_key")
        val FONT_LABEL = stringPreferencesKey("font_label")
        val CUSTOM_FONT_PATH = stringPreferencesKey("custom_font_path")
        val THEME_NAME = stringPreferencesKey("theme_name")
        val THEME_ACCENT_HEX = stringPreferencesKey("theme_accent_hex")
        val THEME_BG_HEX = stringPreferencesKey("theme_bg_hex")
        val ANIM_SPEED = floatPreferencesKey("anim_speed")
        val NOTE_SPACING = intPreferencesKey("note_spacing")
        val CARD_ROUNDNESS = intPreferencesKey("card_roundness")
        val SORT_ORDER = stringPreferencesKey("sort_order")
        val FOCUS_GOAL_IDX = intPreferencesKey("focus_goal_idx")
        val FOCUS_MINUTES = intPreferencesKey("focus_minutes")
        val SEEDED = booleanPreferencesKey("notes_seeded_v1")
        val AI_USE_CUSTOM_KEY = booleanPreferencesKey("ai_use_custom_key")
        val AI_CUSTOM_API_KEY = stringPreferencesKey("ai_custom_api_key")
        val AI_CUSTOM_TEXT_MODEL = stringPreferencesKey("ai_custom_text_model")
        val AI_CUSTOM_IMAGE_MODEL = stringPreferencesKey("ai_custom_image_model")
    }

    val settingsFlow: Flow<FolioSettings> = context.folioDataStore.data.map { p ->
        FolioSettings(
            username = p[Keys.USERNAME] ?: "raw_dev",
            avatar = p[Keys.AVATAR] ?: "🦊",
            customAvatarPath = p[Keys.CUSTOM_AVATAR_PATH]?.takeIf { it.isNotBlank() },
            notifEnabled = p[Keys.NOTIF_ENABLED] ?: false,
            notifHour = p[Keys.NOTIF_HOUR] ?: 5,
            notifMin = p[Keys.NOTIF_MIN] ?: 0,
            notifAmPm = p[Keys.NOTIF_AMPM] ?: "PM",
            notifTitle = p[Keys.NOTIF_TITLE] ?: "Time to focus",
            notifMsg = p[Keys.NOTIF_MSG] ?: "Open FOLIO and commit to one small goal.",
            fontKey = p[Keys.FONT_KEY] ?: "sans",
            fontLabel = p[Keys.FONT_LABEL] ?: "Sans",
            customFontPath = p[Keys.CUSTOM_FONT_PATH]?.takeIf { it.isNotBlank() },
            themeName = p[Keys.THEME_NAME] ?: "Warm Cream",
            themeAccentHex = p[Keys.THEME_ACCENT_HEX] ?: "#EDE8D0",
            themeBgHex = p[Keys.THEME_BG_HEX] ?: "#000000",
            animSpeed = p[Keys.ANIM_SPEED] ?: 1.0f,
            noteSpacing = p[Keys.NOTE_SPACING] ?: 10,
            cardRoundness = p[Keys.CARD_ROUNDNESS] ?: 28,
            sortOrder = if (p[Keys.SORT_ORDER] == SortOrder.AZ.key) SortOrder.AZ else SortOrder.NEWEST,
            focusGoalIdx = p[Keys.FOCUS_GOAL_IDX] ?: 0,
            focusMinutes = p[Keys.FOCUS_MINUTES] ?: 15,
            aiUseCustomApiKey = p[Keys.AI_USE_CUSTOM_KEY] ?: false,
            customGeminiApiKey = p[Keys.AI_CUSTOM_API_KEY] ?: "",
            customTextModel = p[Keys.AI_CUSTOM_TEXT_MODEL]?.takeIf { it.isNotBlank() } ?: "gemini-2.5-flash",
            customImageModel = p[Keys.AI_CUSTOM_IMAGE_MODEL]?.takeIf { it.isNotBlank() } ?: "gemini-2.5-flash-image"
        )
    }

    suspend fun getSettingsOnce(): FolioSettings = settingsFlow.first()

    suspend fun isSeeded(): Boolean = context.folioDataStore.data.first()[Keys.SEEDED] ?: false

    suspend fun markSeeded() {
        context.folioDataStore.edit { it[Keys.SEEDED] = true }
    }

    suspend fun updateProfile(username: String, avatar: String, customAvatarPath: String?) {
        context.folioDataStore.edit { p ->
            p[Keys.USERNAME] = username.trim().ifBlank { "raw_dev" }
            p[Keys.AVATAR] = avatar
            if (customAvatarPath != null) p[Keys.CUSTOM_AVATAR_PATH] = customAvatarPath
            else p.remove(Keys.CUSTOM_AVATAR_PATH)
        }
    }

    suspend fun updateNotification(
        enabled: Boolean,
        hour: Int,
        min: Int,
        amPm: String,
        title: String,
        msg: String
    ) {
        context.folioDataStore.edit { p ->
            p[Keys.NOTIF_ENABLED] = enabled
            p[Keys.NOTIF_HOUR] = hour.coerceIn(1, 12)
            p[Keys.NOTIF_MIN] = min.coerceIn(0, 59)
            p[Keys.NOTIF_AMPM] = if (amPm == "AM") "AM" else "PM"
            p[Keys.NOTIF_TITLE] = title.trim().ifBlank { "Time to focus" }
            p[Keys.NOTIF_MSG] = msg.trim().ifBlank { "Open FOLIO and commit to one small goal." }
        }
    }

    suspend fun updateFont(fontKey: String, fontLabel: String, customFontPath: String?) {
        context.folioDataStore.edit { p ->
            p[Keys.FONT_KEY] = fontKey
            p[Keys.FONT_LABEL] = fontLabel
            if (customFontPath != null) p[Keys.CUSTOM_FONT_PATH] = customFontPath
            else p.remove(Keys.CUSTOM_FONT_PATH)
        }
    }

    suspend fun updateTheme(name: String, accentHex: String, bgHex: String) {
        context.folioDataStore.edit { p ->
            p[Keys.THEME_NAME] = name
            p[Keys.THEME_ACCENT_HEX] = accentHex
            p[Keys.THEME_BG_HEX] = bgHex
        }
    }

    suspend fun updateAnimSpeed(speed: Float) {
        context.folioDataStore.edit { it[Keys.ANIM_SPEED] = speed.coerceIn(0.5f, 2.0f) }
    }

    suspend fun updateNoteSpacing(spacing: Int) {
        context.folioDataStore.edit { it[Keys.NOTE_SPACING] = spacing.coerceIn(0, 24) }
    }

    suspend fun updateCardRoundness(roundness: Int) {
        context.folioDataStore.edit { it[Keys.CARD_ROUNDNESS] = roundness.coerceIn(10, 36) }
    }

    suspend fun updateSortOrder(order: SortOrder) {
        context.folioDataStore.edit { it[Keys.SORT_ORDER] = order.key }
    }

    suspend fun updateFocusConfig(goalIdx: Int, minutes: Int) {
        context.folioDataStore.edit {
            it[Keys.FOCUS_GOAL_IDX] = goalIdx
            it[Keys.FOCUS_MINUTES] = minutes.coerceIn(1, 60)
        }
    }

    suspend fun updateAiApiConfig(
        useCustomKey: Boolean,
        apiKey: String,
        textModel: String,
        imageModel: String
    ) {
        context.folioDataStore.edit { p ->
            val cleanKey = apiKey.trim()
            p[Keys.AI_USE_CUSTOM_KEY] = useCustomKey && cleanKey.isNotBlank()
            if (cleanKey.isNotBlank()) p[Keys.AI_CUSTOM_API_KEY] = cleanKey
            else p.remove(Keys.AI_CUSTOM_API_KEY)
            p[Keys.AI_CUSTOM_TEXT_MODEL] = textModel.trim().ifBlank { "gemini-2.5-flash" }
            p[Keys.AI_CUSTOM_IMAGE_MODEL] = imageModel.trim().ifBlank { "gemini-2.5-flash-image" }
        }
    }
}
