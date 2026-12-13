package com.example.ui.sheets

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.FolioSettings
import com.example.platform.ai.isVertexExpressApiKey
import com.example.ui.AiKeyTestState
import com.example.ui.components.LiquidGlassPill
import com.example.ui.theme.FolioDanger
import com.example.ui.theme.FolioDangerBg
import com.example.ui.theme.LocalFolioTokens

private val TEXT_MODEL_PRESETS = listOf(
    "gemini-2.5-flash",
    "gemini-2.5-flash-lite",
    "gemini-2.5-pro"
)

private val IMAGE_MODEL_PRESETS = listOf(
    "gemini-2.5-flash-image",
    "gemini-2.0-flash-exp-image-generation"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AiApiConfigSheet(
    settings: FolioSettings,
    testState: AiKeyTestState,
    onDismiss: () -> Unit,
    onTestKey: (apiKey: String, textModel: String) -> Unit,
    onSaveConfig: (useCustomKey: Boolean, apiKey: String, textModel: String, imageModel: String) -> Unit,
    onResetDefault: () -> Unit
) {
    val tokens = LocalFolioTokens.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var useCustom by remember { mutableStateOf(settings.isUsingCustomApiKey) }
    var apiKeyInput by remember { mutableStateOf(settings.customGeminiApiKey) }
    var showKey by remember { mutableStateOf(false) }
    var textModel by remember { mutableStateOf(settings.customTextModel) }
    var imageModel by remember { mutableStateOf(settings.customImageModel) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0C0C0F),
        contentColor = tokens.textPrimary,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(tokens.accent.copy(alpha = 0.16f))
                        .border(1.dp, tokens.accent.copy(alpha = 0.4f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Key,
                        contentDescription = null,
                        tint = tokens.accent,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Column {
                    Text(
                        text = "AI API & Quota",
                        style = MaterialTheme.typography.headlineMedium,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = "Switch to your own Gemini key if default quota runs out",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textTertiary
                    )
                }
            }

            // Provider Mode Segmented Capsule
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .border(1.dp, tokens.glassBorder, CircleShape)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LiquidGlassPill(
                    onClick = { useCustom = false },
                    accentFill = !useCustom,
                    containerColor = if (!useCustom) tokens.accent else Color.Transparent,
                    borderColor = Color.Transparent,
                    minHeight = 42.dp,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("api_mode_firebase_pill")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = if (!useCustom) tokens.onAccent else tokens.textSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Built-in AI",
                        color = if (!useCustom) tokens.onAccent else tokens.textSecondary,
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                LiquidGlassPill(
                    onClick = { useCustom = true },
                    accentFill = useCustom,
                    containerColor = if (useCustom) tokens.accent else Color.Transparent,
                    borderColor = Color.Transparent,
                    minHeight = 42.dp,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("api_mode_custom_pill")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Key,
                        contentDescription = null,
                        tint = if (useCustom) tokens.onAccent else tokens.textSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Custom API Key",
                        color = if (useCustom) tokens.onAccent else tokens.textSecondary,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            if (!useCustom) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(tokens.glassFill)
                        .border(1.dp, tokens.glassBorder, RoundedCornerShape(22.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "BUILT-IN FIREBASE AI LOGIC",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.accent
                    )
                    Text(
                        text = "Uses FOLIO's built-in keyless Gemini backend with App Check. If you ever hit a daily quota limit, switch to Custom API Key above and paste a Vertex AI (AQ.…) or Google AI Studio (AIza…) key.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )
                }
            } else {
                val trimmedKey = apiKeyInput.trim()
                val detectedProvider = when {
                    isVertexExpressApiKey(trimmedKey) -> "Vertex AI Express · AQ."
                    trimmedKey.startsWith("AIza") -> "Google AI Studio · AIza"
                    else -> null
                }

                // Custom API Key Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color(0xFF141419))
                        .border(1.dp, tokens.accent.copy(alpha = 0.35f), RoundedCornerShape(22.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "GEMINI / VERTEX API KEY",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.accent
                            )
                            if (detectedProvider != null) {
                                Text(
                                    text = "Auto-detected: $detectedProvider",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF86EFAC)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(tokens.glassFill)
                                .border(1.dp, tokens.glassBorderSubtle, CircleShape)
                                .clickable {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    val pasted = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
                                    if (!pasted.isNullOrBlank()) {
                                        apiKeyInput = pasted
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                .testTag("api_key_paste_btn"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentPaste,
                                contentDescription = "Paste API key",
                                tint = tokens.accent,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Paste",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textPrimary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(tokens.glassFill)
                            .border(1.dp, tokens.glassBorder, CircleShape)
                            .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicTextField(
                            value = apiKeyInput,
                            onValueChange = { apiKeyInput = it },
                            singleLine = true,
                            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = tokens.textPrimary,
                                fontSize = 13.sp
                            ),
                            cursorBrush = SolidColor(tokens.accent),
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 10.dp)
                                .testTag("custom_api_key_input"),
                            decorationBox = { inner ->
                                if (apiKeyInput.isEmpty()) {
                                    Text(
                                        text = "AQ.… or AIza… (paste your API key)",
                                        color = tokens.textTertiary,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                                inner()
                            }
                        )
                        IconButton(
                            onClick = { showKey = !showKey },
                            modifier = Modifier.testTag("api_key_toggle_visibility")
                        ) {
                            Icon(
                                imageVector = if (showKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (showKey) "Hide API key" else "Show API key",
                                tint = tokens.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    // Text Model Selection
                    Text(
                        text = "TEXT & THEME MODEL",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textTertiary
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(tokens.glassFill)
                            .border(1.dp, tokens.glassBorderSubtle, CircleShape)
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        BasicTextField(
                            value = textModel,
                            onValueChange = { textModel = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = tokens.textPrimary),
                            cursorBrush = SolidColor(tokens.accent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_text_model_input")
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TEXT_MODEL_PRESETS.forEach { preset ->
                            val selected = textModel.trim() == preset
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (selected) tokens.accent else tokens.glassFill)
                                    .border(1.dp, if (selected) tokens.accent else tokens.glassBorderSubtle, CircleShape)
                                    .clickable { textModel = preset }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = preset,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) tokens.onAccent else tokens.textSecondary
                                )
                            }
                        }
                    }

                    // Image Poster Model Selection
                    Text(
                        text = "POSTER IMAGE MODEL",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textTertiary
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(tokens.glassFill)
                            .border(1.dp, tokens.glassBorderSubtle, CircleShape)
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        BasicTextField(
                            value = imageModel,
                            onValueChange = { imageModel = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = tokens.textPrimary),
                            cursorBrush = SolidColor(tokens.accent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_image_model_input")
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IMAGE_MODEL_PRESETS.forEach { preset ->
                            val selected = imageModel.trim() == preset
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (selected) tokens.accent else tokens.glassFill)
                                    .border(1.dp, if (selected) tokens.accent else tokens.glassBorderSubtle, CircleShape)
                                    .clickable { imageModel = preset }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = preset,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) tokens.onAccent else tokens.textSecondary
                                )
                            }
                        }
                    }

                    // Live Connection Test Pill
                    LiquidGlassPill(
                        onClick = {
                            if (testState !is AiKeyTestState.Testing) {
                                onTestKey(apiKeyInput, textModel)
                            }
                        },
                        minHeight = 44.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("api_key_test_btn")
                    ) {
                        if (testState is AiKeyTestState.Testing) {
                            CircularProgressIndicator(
                                color = tokens.accent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Testing API Key…",
                                color = tokens.textPrimary,
                                style = MaterialTheme.typography.labelLarge
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = tokens.accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Test Connection",
                                color = tokens.textPrimary,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    when (testState) {
                        is AiKeyTestState.Success -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFF10301E))
                                    .border(1.dp, Color(0xFF4ADE80).copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                    .padding(10.dp)
                            ) {
                                Text(
                                    text = testState.message,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color(0xFF86EFAC)
                                )
                            }
                        }
                        is AiKeyTestState.Error -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(FolioDangerBg)
                                    .border(1.dp, FolioDanger.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                    .padding(10.dp)
                            ) {
                                Text(
                                    text = testState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FolioDanger
                                )
                            }
                        }
                        else -> Unit
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = tokens.textTertiary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Stored locally on this device only — never uploaded to Firestore.",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textTertiary
                        )
                    }
                }
            }

            // Bottom Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LiquidGlassPill(
                    onClick = onResetDefault,
                    minHeight = 50.dp,
                    modifier = Modifier
                        .weight(0.85f)
                        .testTag("api_key_reset_btn")
                ) {
                    Text(
                        text = "Use Default",
                        color = tokens.textSecondary,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                LiquidGlassPill(
                    onClick = {
                        onSaveConfig(useCustom, apiKeyInput, textModel, imageModel)
                    },
                    accentFill = true,
                    minHeight = 50.dp,
                    modifier = Modifier
                        .weight(1.35f)
                        .testTag("api_key_save_btn")
                ) {
                    Text(
                        text = if (useCustom) "Save & Activate Key" else "Use Built-in AI",
                        color = tokens.onAccent,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
