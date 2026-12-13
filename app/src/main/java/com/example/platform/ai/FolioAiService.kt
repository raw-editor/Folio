package com.example.platform.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import kotlin.math.min

private const val TAG = "FolioAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val IMAGE_MODEL = "gemini-nano-banana-2.1"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_GEN_TIMEOUT_MS = 60_000L

enum class PosterArtStyle(
    val id: String,
    val label: String,
    val artDirection: String
) {
    CINEMATIC_EDITORIAL(
        id = "editorial",
        label = "Editorial",
        artDirection = "Avant-garde fine-art editorial graphic design poster. Combine one hyper-detailed sculptural centerpiece object symbolizing the note's core subject with bold monumental Swiss/magazine display typography integrated behind and around the object, fine archival paper grain texture, subtle geometric studio grid lines, dramatic directional rim lighting, and a single luminous accent brush stroke or light streak."
    ),
    AVANT_GARDE_COLLAGE(
        id = "collage",
        label = "Surreal Collage",
        artDirection = "Surreal contemporary studio collage poster on warm textured archival paper grain. Pair high-contrast monochrome sculptural photography (hands, classical marble columns, symbolic artifacts) with raw charcoal ink brushstrokes, minimal cross marks, and bold distressed condensed editorial headline typography."
    ),
    BRUTALIST_PRINT(
        id = "brutalist",
        label = "Brutalist Print",
        artDirection = "High-impact neo-brutalist risograph art poster on tactile speckled grain paper. Feature massive stacked split-word bold grotesk headline typography with one vivid burnt-orange or warm-cream accent syllable, gritty monochrome halftone focal photography, a sweeping bold ochre/yellow marker stroke behind the subject, and minimalist hand-drawn arrow accents."
    ),
    BAROQUE_GALLERY(
        id = "baroque",
        label = "Gallery Frame",
        artDirection = "Minimalist European design studio poster combining refined gallery restraint with surreal fine art. Feature an ornate antique gilded gold frame holding a dramatic high-contrast monochrome surreal scene symbolizing the note, set against pale textured paper with subtle sweeping architectural arcs and refined editorial serif + calligraphic typography."
    )
}

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class GeneratedThemePalette(
    val name: String,
    val accentHex: String,
    val bgHex: String
)

class FolioAiService {

    private val editorialInstruction = content {
        text(
            "You are the editorial writing assistant inside FOLIO, a minimalist dark-mode notes app. " +
                "Respond cleanly with plain text suited for FOLIO notes: use concise paragraphs, " +
                "bullet points prefixed with '• ', checklist tasks prefixed with '[ ] ', and quotes in “...”. " +
                "Avoid markdown headings (#), bold asterisks (**), or code fences."
        )
    }

    private fun createEditorialModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = editorialInstruction,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryEditorialModel by lazy {
        createEditorialModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackEditorialModel by lazy {
        createEditorialModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private val themeSchema = Schema.obj(
        properties = mapOf(
            "name" to Schema.string(description = "Short 1-2 word evocative palette name, e.g. Ember Dusk"),
            "accent" to Schema.string(description = "High-contrast bright hex accent color on dark AMOLED background, e.g. #FFBA3B"),
            "bg" to Schema.string(description = "Very dark near-black AMOLED background hex color, e.g. #000000 or #050406")
        )
    )

    private fun createThemeModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = themeSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryThemeModel by lazy {
        createThemeModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackThemeModel by lazy {
        createThemeModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private val posterImageModel by lazy {
        Firebase.ai.generativeModel(
            modelName = IMAGE_MODEL,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(AspectRatio.PORTRAIT_3x4)
                    .setImageSize(ImageSize.SIZE_1K)
                    .build()
            }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun streamNoteAssistant(
        noteTitle: String,
        noteCategory: String,
        noteBody: String,
        instruction: String,
        onChunk: (accumulatedText: String) -> Unit
    ): String {
        val prompt = buildString {
            appendLine("Note Title: $noteTitle")
            appendLine("Category: $noteCategory")
            appendLine("Current Note Content:")
            appendLine(noteBody.ifBlank { "(empty note)" })
            appendLine()
            appendLine("Task: $instruction")
        }

        return runWithFallback(primaryEditorialModel, fallbackEditorialModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            buffer.toString().trim()
        }
    }

    suspend fun generateThemePalette(
        context: Context,
        moodPrompt: String,
        imageUri: Uri?
    ): GeneratedThemePalette {
        val bitmap = if (imageUri != null) loadScaledBitmap(context, imageUri) else null
        try {
            val requestContent = content {
                if (bitmap != null) {
                    image(bitmap)
                }
                text(
                    buildString {
                        append("Design a refined dark-mode editorial colour theme for the FOLIO notes app. ")
                        if (bitmap != null) {
                            append("Extract the dominant luminous accent hue and matching deep near-black AMOLED background from this reference image. ")
                        }
                        if (moodPrompt.isNotBlank()) {
                            append("Theme mood direction: $moodPrompt. ")
                        }
                        append("Return valid 6-digit hex codes with leading '#'. Accent must be bright and legible against near-black.")
                    }
                )
            }

            val rawJson = runWithFallback(primaryThemeModel, fallbackThemeModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(requestContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                    }
                }
                buffer.toString()
            }

            if (rawJson.isBlank()) {
                throw IllegalStateException("Gemini returned an empty theme response.")
            }

            val obj = JSONObject(rawJson)
            val hexRegex = Regex("^#[0-9A-Fa-f]{6}$")
            val name = obj.optString("name", "Gemini Palette").trim().ifBlank { "Gemini Palette" }
            val accent = obj.optString("accent", "").trim().uppercase()
            val bg = obj.optString("bg", "#000000").trim().uppercase()

            if (!hexRegex.matches(accent)) {
                throw IllegalStateException("Gemini returned an invalid accent color: $accent")
            }
            val safeBg = if (hexRegex.matches(bg)) bg else "#000000"
            return GeneratedThemePalette(name = name, accentHex = accent, bgHex = safeBg)
        } finally {
            bitmap?.recycle()
        }
    }

    suspend fun generateNotePosterCover(
        noteTitle: String,
        noteCategory: String,
        noteBody: String,
        style: PosterArtStyle,
        customDirection: String = ""
    ): Bitmap {
        val excerpt = noteBody
            .replace("\n", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(420)
        val cleanTitle = noteTitle.trim().take(48).ifBlank { "FOLIO" }

        val prompt = buildString {
            append("Design a breathtaking, studio-quality vertical 3:4 cinematic graphic-design poster cover artwork for a note. ")
            append(style.artDirection)
            append(" ")
            append("Subject inspired by the note — Title: \"$cleanTitle\" (Category: $noteCategory). ")
            if (excerpt.isNotBlank()) {
                append("Note essence & concepts to visualize metaphorically: $excerpt. ")
            }
            if (customDirection.isNotBlank()) {
                append("Extra creative direction from user: ${customDirection.trim()}. ")
            }
            append("Incorporate the short headline \"$cleanTitle\" artistically into the upper or mid-upper poster composition with museum-grade graphic design balance. ")
            append("Keep the lower 30% clean and visually calm with subtle dark tonal depth so overlaid app metadata remains legible. ")
            append("No watermarks, no QR codes, no social media buttons, no phone frames, no borders around the canvas—full bleed edge-to-edge poster art.")
        }

        val response = withTimeout(IMAGE_GEN_TIMEOUT_MS) {
            posterImageModel.generateContent(prompt)
        }
        val imagePart = response.candidates.firstOrNull()
            ?.content?.parts?.filterIsInstance<ImagePart>()
            ?.firstOrNull()

        return imagePart?.image
            ?: throw IllegalStateException("Gemini did not return a poster image. Please try again.")
    }

    private suspend fun loadScaledBitmap(context: Context, uri: Uri): Bitmap? =
        withContext(Dispatchers.IO) {
            runCatching {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: return@withContext null
                val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?: return@withContext null
                val maxSide = 1024
                val scale = min(1f, maxSide.toFloat() / maxOf(decoded.width, decoded.height))
                if (scale < 1f) {
                    val scaled = Bitmap.createScaledBitmap(
                        decoded,
                        (decoded.width * scale).toInt().coerceAtLeast(1),
                        (decoded.height * scale).toInt().coerceAtLeast(1),
                        true
                    )
                    decoded.recycle()
                    scaled
                } else {
                    decoded
                }
            }.getOrNull()
        }
}
