package com.example.data.model

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey val id: String,
    val title: String,
    val dateLabel: String,
    val fullDate: String,
    val category: String,
    val pinned: Boolean,
    val coverId: String,
    val customCoverPath: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val body: String
) {
    val wordCount: Int
        get() = body.trim().split(Regex("\\s+")).count { it.isNotBlank() }

    val readTimeMinutes: Int
        get() = max(1, (wordCount / 180.0).roundToInt())

    val readTimeLabel: String
        get() = "$readTimeMinutes min"

    val previewExcerpt: String
        get() = body
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" ") { line ->
                line.removePrefix("[x] ").removePrefix("[ ] ").removePrefix("• ").removePrefix("- ")
            }
            .ifBlank { "Tap to write your thoughts…" }

    fun coverRgb(): Triple<Int, Int, Int> {
        val bundled = FolioAssets.coverById(coverId)
        return bundled.rgb
    }
}

@Entity(tableName = "focus_sessions")
data class FocusSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val goalActivity: String,
    val durationMinutes: Int,
    val completedAt: Long
)

data class BundledCover(
    val id: String,
    val name: String,
    @DrawableRes val drawableRes: Int,
    val rgb: Triple<Int, Int, Int>
) {
    val color: Color get() = Color(rgb.first, rgb.second, rgb.third)
}

enum class HomeFilter { PINNED, ALL, LATEST }

enum class DockTab(val index: Int) { HOME(0), SEARCH(1), FOCUS(2), SETTINGS(3) }

enum class SortOrder(val key: String) { NEWEST("newest"), AZ("az") }

enum class ExportFormat(val ext: String, val label: String, val mimeType: String) {
    PDF("pdf", ".PDF", "application/pdf"),
    PNG("png", ".PNG", "image/png"),
    JPG("jpg", ".JPG", "image/jpeg"),
    TXT("txt", ".TXT", "text/plain")
}

data class ExportTheme(
    val id: String,
    val name: String,
    val bgHex: Long,
    val cardHex: Long,
    val textHex: Long,
    val mutedHex: Long,
    val accentHex: Long
)

data class AiThemePreset(
    val id: String,
    val name: String,
    val accentHex: String,
    val bgHex: String
)

data class FontPreset(
    val key: String,
    val label: String,
    val subtitle: String
)

enum class FocusStatus { READY, FOCUSING, PAUSED, DONE }

data class FolioSettings(
    val username: String = "raw_dev",
    val avatar: String = "🦊",
    val customAvatarPath: String? = null,
    val notifEnabled: Boolean = false,
    val notifHour: Int = 5,
    val notifMin: Int = 0,
    val notifAmPm: String = "PM",
    val notifTitle: String = "Time to focus",
    val notifMsg: String = "Open FOLIO and commit to one small goal.",
    val fontKey: String = "sans",
    val fontLabel: String = "Inter Sans",
    val customFontPath: String? = null,
    val themeName: String = "Warm Cream",
    val themeAccentHex: String = "#EDE8D0",
    val themeBgHex: String = "#000000",
    val animSpeed: Float = 1.0f,
    val noteSpacing: Int = 10,
    val cardRoundness: Int = 28,
    val sortOrder: SortOrder = SortOrder.NEWEST,
    val focusGoalIdx: Int = 0,
    val focusMinutes: Int = 15,
    val aiUseCustomApiKey: Boolean = false,
    val customGeminiApiKey: String = "",
    val customTextModel: String = "gemini-2.5-flash",
    val customImageModel: String = "gemini-2.5-flash-image"
) {
    val formattedNotifTime: String
        get() = "%d:%02d %s".format(Locale.US, notifHour, notifMin, notifAmPm)

    val isUsingCustomApiKey: Boolean
        get() = aiUseCustomApiKey && customGeminiApiKey.isNotBlank()
}

object FolioAssets {
    val covers = listOf(
        BundledCover("concrete", "Fog Concrete", R.drawable.cover_concrete, Triple(132, 144, 140)),
        BundledCover("twilight", "Cobalt Moon", R.drawable.cover_twilight, Triple(46, 86, 152)),
        BundledCover("dunes", "Golden Dunes", R.drawable.cover_dunes, Triple(176, 128, 86)),
        BundledCover("forest", "Nordic Mist", R.drawable.cover_forest, Triple(64, 108, 92))
    )

    fun coverById(id: String): BundledCover = covers.firstOrNull { it.id == id } ?: covers.first()

    val categories = listOf("Design", "Ideas", "Journal", "Study", "Tasks")
    val focusGoals = listOf("Sketch", "Write", "Study", "Design", "Code", "Read")
    val presetAvatars = listOf("🦊", "🐼", "🐸", "🦄", "🐙", "cover:concrete")

    val fontPresets = listOf(
        FontPreset("sans", "Sans", "Clean geometric grotesque"),
        FontPreset("serif", "Editorial Serif", "High-contrast magazine serif"),
        FontPreset("mono", "Mono", "Technical fixed-width"),
        FontPreset("rounded", "Rounded", "Soft pill-friendly sans")
    )

    val aiThemePresets = listOf(
        AiThemePreset("cream", "Warm Cream", "#EDE8D0", "#000000"),
        AiThemePreset("ember", "Glow Ember", "#FFBA3B", "#050402"),
        AiThemePreset("cobalt", "Cobalt Ice", "#74B3FF", "#02050A"),
        AiThemePreset("emerald", "Emerald Mist", "#8AE6B8", "#020705")
    )

    val exportThemes = listOf(
        ExportTheme("dark", "Editorial Dark", 0xFF0A0A0D, 0xFF141419, 0xFFFFFFFF, 0xFFA3A3AD, 0xFFEDE8D0),
        ExportTheme("champagne", "Warm Champagne", 0xFFEDE8D0, 0xFFF7F4E6, 0xFF141416, 0xFF57554E, 0xFF141416),
        ExportTheme("paper", "Pure Paper Light", 0xFFFFFFFF, 0xFFF4F4F6, 0xFF111114, 0xFF5F5F68, 0xFF111114)
    )

    const val AI_THEME_PROMPT =
        "You are a colour theme designer for a mobile notes app called FOLIO. I will send one reference photo. Read its palette and mood, then reply with ONLY a JSON object — no text before or after, no code fences: {\"name\":\"Ember\",\"accent\":\"#FFBA3B\",\"bg\":\"#000000\"}"

    fun defaultDemoNotes(): List<NoteEntity> = listOf(
        NoteEntity(
            id = "note-1",
            title = "SPATIAL MOTION SYSTEM",
            dateLabel = "12 DEC",
            fullDate = "12 Dec 2026",
            category = "Design",
            pinned = true,
            coverId = "concrete",
            createdAt = 4_000L,
            updatedAt = 4_000L,
            body = "Every surface should feel physically anchored yet weightless. When transitioning between views, maintain continuous ambient color bleed from the hero artwork into the navigation chrome.\n\n[x] Tune macOS app-launch zoom spring transitions\n[x] Keep editing and export directly inside each note\n[ ] Refine 60fps 3D cylindrical card-deck momentum\n\n“Good interfaces disappear into rhythm—when the curve is right, you feel the gesture before you notice the animation.”"
        ),
        NoteEntity(
            id = "note-2",
            title = "MIDNIGHT OCEAN ESSAY",
            dateLabel = "10 DEC",
            fullDate = "10 Dec 2026",
            category = "Journal",
            pinned = true,
            coverId = "twilight",
            createdAt = 3_000L,
            updatedAt = 3_000L,
            body = "Quiet hours after midnight have a different acoustic texture. Ideas that felt noisy at noon distill down into two or three clear sentences.\n\n• Keep a single capture sheet open for raw thoughts\n• Export finished essays to PDF before archiving\n• Review pinned notes every Sunday evening\n\nNothing beats writing in an uncluttered dark room with warm cream highlights."
        ),
        NoteEntity(
            id = "note-3",
            title = "Q1 PRODUCT ROADMAP",
            dateLabel = "08 DEC",
            fullDate = "08 Dec 2026",
            category = "Ideas",
            pinned = false,
            coverId = "dunes",
            createdAt = 2_000L,
            updatedAt = 2_000L,
            body = "Focus on three high-leverage releases rather than twelve half-finished experiments.\n\n[x] Finalize in-note export engine (.PDF, .PNG, .JPG, .TXT)\n[ ] Build instant Focus ruler & Hold-to-Commit timer\n[ ] Add AI Colour Theme & custom font settings\n\nKeep onboarding zero-friction: open directly to the visual 3D card stack with real editable notes."
        ),
        NoteEntity(
            id = "note-4",
            title = "NORDIC ARCHITECTURE STUDY",
            dateLabel = "05 DEC",
            fullDate = "05 Dec 2026",
            category = "Study",
            pinned = false,
            coverId = "forest",
            createdAt = 1_000L,
            updatedAt = 1_000L,
            body = "Key principles observed in contemporary Nordic concrete and timber pavilions:\n\n• Light enters indirectly through recessed clerestory slits\n• Material honesty—raw stone, matte glass, and warm linen\n• Generous negative space lets a single focal object breathe\n\nTranslate these exact spatial proportions into digital typography and dark-mode contrast ratios."
        )
    )

    fun currentDateLabels(now: Date = Date()): Pair<String, String> {
        val shortFmt = SimpleDateFormat("dd MMM", Locale.US)
        val fullFmt = SimpleDateFormat("dd MMM yyyy", Locale.US)
        return shortFmt.format(now).uppercase(Locale.US) to fullFmt.format(now)
    }
}
