package com.example.platform.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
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
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.min

private const val TAG = "FolioAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val IMAGE_MODEL = "gemini-nano-banana-2.1"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_GEN_TIMEOUT_MS = 60_000L
private const val GEMINI_REST_BASE = "https://generativelanguage.googleapis.com/v1beta/models"
private const val VERTEX_EXPRESS_REST_BASE = "https://aiplatform.googleapis.com/v1/publishers/google/models"

fun isVertexExpressApiKey(apiKey: String): Boolean =
    apiKey.trim().startsWith("AQ.")

data class AiRuntimeConfig(
    val useCustomKey: Boolean = false,
    val customApiKey: String = "",
    val customTextModel: String = "gemini-2.5-flash",
    val customImageModel: String = "gemini-2.5-flash-image"
) {
    val isCustomActive: Boolean
        get() = useCustomKey && customApiKey.isNotBlank()
}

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

private const val EDITORIAL_SYSTEM_PROMPT =
    "You are the editorial writing assistant inside FOLIO, a minimalist dark-mode notes app. " +
        "Respond cleanly with plain text suited for FOLIO notes: use concise paragraphs, " +
        "bullet points prefixed with '• ', checklist tasks prefixed with '[ ] ', and quotes in “...”. " +
        "Avoid markdown headings (#), bold asterisks (**), or code fences."

data class GeneratedThemePalette(
    val name: String,
    val accentHex: String,
    val bgHex: String
)

class CustomGeminiApiException(
    val httpStatus: Int,
    override val message: String
) : Exception(message)

class FolioAiService {

    private val editorialInstruction = content {
        text(EDITORIAL_SYSTEM_PROMPT)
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

    // --- 1. EDITORIAL NOTE ASSISTANT ---

    suspend fun streamNoteAssistant(
        noteTitle: String,
        noteCategory: String,
        noteBody: String,
        instruction: String,
        config: AiRuntimeConfig = AiRuntimeConfig(),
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

        if (config.isCustomActive) {
            val body = JSONObject().apply {
                put(
                    "systemInstruction",
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", EDITORIAL_SYSTEM_PROMPT)))
                )
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().apply {
                            put("role", "user")
                            put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                        }
                    )
                )
            }
            val responseJson = withTimeout(FALLBACK_TIMEOUT_MS) {
                executeCustomGeminiPost(
                    apiKey = config.customApiKey,
                    model = config.customTextModel,
                    payload = body,
                    readTimeoutMs = 32_000
                )
            }
            val text = extractTextFromRestResponse(responseJson).trim()
            if (text.isNotEmpty()) {
                onChunk(text)
            }
            return text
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

    // --- 2. AI COLOUR THEME GENERATOR ---

    suspend fun generateThemePalette(
        context: Context,
        moodPrompt: String,
        imageUri: Uri?,
        config: AiRuntimeConfig = AiRuntimeConfig()
    ): GeneratedThemePalette {
        val bitmap = if (imageUri != null) loadScaledBitmap(context, imageUri) else null
        try {
            val textPrompt = buildString {
                append("Design a refined dark-mode editorial colour theme for the FOLIO notes app. ")
                if (bitmap != null) {
                    append("Extract the dominant luminous accent hue and matching deep near-black AMOLED background from this reference image. ")
                }
                if (moodPrompt.isNotBlank()) {
                    append("Theme mood direction: $moodPrompt. ")
                }
                append("Return ONLY a valid JSON object with keys {\"name\",\"accent\",\"bg\"} where accent and bg are 6-digit hex codes with leading '#'. Accent must be bright and legible against near-black.")
            }

            val rawJson = if (config.isCustomActive) {
                val parts = JSONArray()
                if (bitmap != null) {
                    val b64 = bitmapToJpegBase64(bitmap)
                    parts.put(
                        JSONObject().put(
                            "inlineData",
                            JSONObject().apply {
                                put("mimeType", "image/jpeg")
                                put("data", b64)
                            }
                        )
                    )
                }
                parts.put(JSONObject().put("text", textPrompt))

                val body = JSONObject().apply {
                    put(
                        "contents",
                        JSONArray().put(
                            JSONObject().apply {
                                put("role", "user")
                                put("parts", parts)
                            }
                        )
                    )
                    put(
                        "generationConfig",
                        JSONObject().apply {
                            put("responseMimeType", "application/json")
                        }
                    )
                }
                val responseJson = withTimeout(FALLBACK_TIMEOUT_MS) {
                    executeCustomGeminiPost(
                        apiKey = config.customApiKey,
                        model = config.customTextModel,
                        payload = body,
                        readTimeoutMs = 32_000
                    )
                }
                extractTextFromRestResponse(responseJson)
            } else {
                val requestContent = content {
                    if (bitmap != null) {
                        image(bitmap)
                    }
                    text(textPrompt)
                }
                runWithFallback(primaryThemeModel, fallbackThemeModel) { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(requestContent).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                        }
                    }
                    buffer.toString()
                }
            }

            val cleanedJson = rawJson.trim()
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()

            if (cleanedJson.isBlank()) {
                throw IllegalStateException("Gemini returned an empty theme response.")
            }

            val obj = JSONObject(cleanedJson)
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

    // --- 3. AI CINEMATIC POSTER COVER GENERATOR ---

    suspend fun generateNotePosterCover(
        noteTitle: String,
        noteCategory: String,
        noteBody: String,
        style: PosterArtStyle,
        customDirection: String = "",
        config: AiRuntimeConfig = AiRuntimeConfig()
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

        if (config.isCustomActive) {
            val body = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().apply {
                            put("role", "user")
                            put(
                                "parts",
                                JSONArray().put(JSONObject().put("text", prompt))
                            )
                        }
                    )
                )
                put(
                    "generationConfig",
                    JSONObject().apply {
                        put("responseModalities", JSONArray().put("TEXT").put("IMAGE"))
                    }
                )
            }
            val responseJson = withTimeout(IMAGE_GEN_TIMEOUT_MS) {
                executeCustomGeminiPost(
                    apiKey = config.customApiKey,
                    model = config.customImageModel,
                    payload = body,
                    readTimeoutMs = 58_000
                )
            }
            return extractBitmapFromRestResponse(responseJson)
                ?: throw IllegalStateException("Custom Gemini model did not return a poster image. Try another image model in AI API Settings.")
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

    // --- 4. CUSTOM API KEY LIVE CONNECTION TEST ---

    suspend fun testCustomApiKey(apiKey: String, textModel: String): Result<String> {
        val cleanKey = apiKey.trim()
        val cleanModel = textModel.trim().ifBlank { "gemini-2.5-flash" }
        if (cleanKey.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter an API key first (AQ.… or AIza…)."))
        }
        return try {
            val payload = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().apply {
                            put("role", "user")
                            put(
                                "parts",
                                JSONArray().put(JSONObject().put("text", "Reply with only OK"))
                            )
                        }
                    )
                )
                put("generationConfig", JSONObject().put("maxOutputTokens", 16))
            }
            val response = withTimeout(15_000L) {
                executeCustomGeminiPost(
                    apiKey = cleanKey,
                    model = cleanModel,
                    payload = payload,
                    readTimeoutMs = 14_000
                )
            }
            val text = extractTextFromRestResponse(response).trim()
            if (text.isNotEmpty() || response.has("candidates")) {
                val provider = if (isVertexExpressApiKey(cleanKey)) "Vertex AI Express" else "Gemini API"
                Result.success("Connected to $cleanModel ($provider) ✓")
            } else {
                Result.failure(IllegalStateException("Unexpected response from API."))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- DIRECT GEMINI / VERTEX AI EXPRESS REST TRANSPORT (END-USER BYOK) ---

    private suspend fun executeCustomGeminiPost(
        apiKey: String,
        model: String,
        payload: JSONObject,
        readTimeoutMs: Int
    ): JSONObject = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        val sanitizedModel = model.trim().removePrefix("models/").ifBlank { "gemini-2.5-flash" }
        val encodedModel = URLEncoder.encode(sanitizedModel, "UTF-8")

        val isVertex = isVertexExpressApiKey(cleanKey)
        val primaryBase = if (isVertex) VERTEX_EXPRESS_REST_BASE else GEMINI_REST_BASE
        val fallbackBase = if (isVertex) GEMINI_REST_BASE else VERTEX_EXPRESS_REST_BASE

        try {
            performPostRequest(
                endpoint = "$primaryBase/$encodedModel:generateContent",
                apiKey = cleanKey,
                sanitizedModel = sanitizedModel,
                payload = payload,
                readTimeoutMs = readTimeoutMs
            )
        } catch (primaryError: CustomGeminiApiException) {
            // If key prefix is unrecognized (neither AQ. nor AIza), try the alternate endpoint on auth/key format errors
            val knownPrefix = isVertex || cleanKey.startsWith("AIza")
            if (!knownPrefix && primaryError.httpStatus in setOf(400, 401, 403)) {
                performPostRequest(
                    endpoint = "$fallbackBase/$encodedModel:generateContent",
                    apiKey = cleanKey,
                    sanitizedModel = sanitizedModel,
                    payload = payload,
                    readTimeoutMs = readTimeoutMs
                )
            } else {
                throw primaryError
            }
        }
    }

    private fun performPostRequest(
        endpoint: String,
        apiKey: String,
        sanitizedModel: String,
        payload: JSONObject,
        readTimeoutMs: Int
    ): JSONObject {
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = readTimeoutMs
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-goog-api-key", apiKey)
        }
        try {
            conn.outputStream.use { out ->
                out.write(payload.toString().toByteArray(Charsets.UTF_8))
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val bodyText = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

            if (code !in 200..299) {
                val apiMsg = runCatching {
                    JSONObject(bodyText).optJSONObject("error")?.optString("message")
                }.getOrNull().orEmpty()
                val friendly = when (code) {
                    400 -> apiMsg.ifBlank { "Invalid request or API key format (HTTP 400)." }
                    401, 403 -> apiMsg.ifBlank { "API key rejected or unauthorized (HTTP $code). Check your key." }
                    404 -> "Model '$sanitizedModel' not found (HTTP 404). Update the model name in AI API Settings."
                    429 -> "Custom API key quota exceeded (HTTP 429). Replace your key or switch model."
                    else -> apiMsg.ifBlank { "AI API error (HTTP $code)." }
                }
                throw CustomGeminiApiException(code, friendly)
            }
            return JSONObject(bodyText)
        } finally {
            conn.disconnect()
        }
    }

    private fun extractTextFromRestResponse(root: JSONObject): String {
        val candidates = root.optJSONArray("candidates") ?: return ""
        if (candidates.length() == 0) return ""
        val parts = candidates.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val t = parts.optJSONObject(i)?.optString("text").orEmpty()
            if (t.isNotEmpty()) sb.append(t)
        }
        return sb.toString()
    }

    private fun extractBitmapFromRestResponse(root: JSONObject): Bitmap? {
        val candidates = root.optJSONArray("candidates") ?: return null
        if (candidates.length() == 0) return null
        val parts = candidates.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts") ?: return null
        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            val inline = part.optJSONObject("inlineData") ?: part.optJSONObject("inline_data")
            val b64 = inline?.optString("data").orEmpty()
            if (b64.isNotBlank()) {
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                if (bmp != null) return bmp
            }
        }
        return null
    }

    private fun bitmapToJpegBase64(bitmap: Bitmap): String {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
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
