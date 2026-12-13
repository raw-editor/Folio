package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.ExportFormat
import com.example.data.model.ExportTheme
import com.example.data.model.FolioAssets
import com.example.data.model.NoteEntity
import com.example.platform.ai.PosterArtStyle
import com.example.platform.export.ExportResult
import com.example.ui.AiCoverGenState
import com.example.ui.AiEditorialState
import com.example.ui.components.AmbientHeaderGlow
import com.example.ui.components.LiquidGlassPill
import com.example.ui.components.NoteCoverImage
import com.example.ui.theme.FolioDanger
import com.example.ui.theme.FolioDangerBg
import com.example.ui.theme.LocalFolioTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun NoteDetailScreen(
    note: NoteEntity,
    relatedNotes: List<NoteEntity>,
    isExporting: Boolean,
    lastExport: ExportResult?,
    aiState: AiEditorialState,
    aiCoverState: AiCoverGenState,
    onBack: () -> Unit,
    onUpdateContent: (String, String) -> Unit,
    onToggleChecklistLine: (Int) -> Unit,
    onTogglePin: () -> Unit,
    onCycleCategory: () -> Unit,
    onCycleCover: () -> Unit,
    onPickCustomCover: (Uri) -> Unit,
    onGeneratePosterCover: (PosterArtStyle, String) -> Unit,
    onClearAiCoverError: () -> Unit,
    onRequestDelete: () -> Unit,
    onExport: (ExportTheme, Int, ExportFormat) -> Unit,
    onShareLastExport: () -> Unit,
    onRunAiAction: (label: String, instruction: String) -> Unit,
    onApplyAiText: (text: String, replaceBody: Boolean) -> Unit,
    onDismissAiResult: () -> Unit,
    onOpenApiSettings: () -> Unit,
    onOpenRelated: (String) -> Unit,
    onNewNote: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val tokens = LocalFolioTokens.current
    var isEditing by remember(note.id) { mutableStateOf(false) }
    var showExportDrawer by remember(note.id) { mutableStateOf(false) }
    var showAiDrawer by remember(note.id) { mutableStateOf(false) }
    var showPosterDrawer by remember(note.id) { mutableStateOf(false) }
    var isExpandedRead by remember(note.id) { mutableStateOf(false) }

    var draftTitle by remember(note.id) { mutableStateOf(note.title) }
    var draftBody by remember(note.id) { mutableStateOf(note.body) }

    // Keep drafts synced when checklists toggle in read mode
    LaunchedEffect(note.body, note.title) {
        if (!isEditing) {
            draftTitle = note.title
            draftBody = note.body
        }
    }

    // Export Studio state
    var exportThemeIdx by remember(note.id) { mutableIntStateOf(0) }
    var exportFontPt by remember(note.id) { mutableIntStateOf(14) }
    var exportFormat by remember(note.id) { mutableStateOf(ExportFormat.PDF) }

    val galleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onPickCustomCover(uri)
    }

    // Staggered upward reveal animation on entry
    val topReveal = remember(note.id) { Animatable(0f) }
    val heroReveal = remember(note.id) { Animatable(0f) }
    val bodyReveal = remember(note.id) { Animatable(0f) }
    LaunchedEffect(note.id) {
        launch { topReveal.animateTo(1f, spring(stiffness = 380f, dampingRatio = 0.82f)) }
        delay(45L)
        launch { heroReveal.animateTo(1f, spring(stiffness = 340f, dampingRatio = 0.82f)) }
        delay(55L)
        launch { bodyReveal.animateTo(1f, spring(stiffness = 320f, dampingRatio = 0.84f)) }
    }

    val rgb = note.coverRgb()
    val glowColor = Color(rgb.first, rgb.second, rgb.third)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background)
    ) {
        AmbientHeaderGlow(
            glowColor = glowColor,
            height = 240.dp,
            modifier = Modifier.align(Alignment.TopCenter)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Pill Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = topReveal.value
                        translationY = (1f - topReveal.value) * 24f
                    },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidGlassPill(
                    onClick = onBack,
                    minHeight = 44.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("detail_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = tokens.textPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.action_back),
                        color = tokens.textPrimary,
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LiquidGlassPill(
                        onClick = onCycleCategory,
                        minHeight = 40.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("detail_category_pill")
                    ) {
                        Text(
                            text = note.category,
                            color = tokens.textPrimary,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }

                    LiquidGlassPill(
                        minHeight = 40.dp,
                        contentPadding = PaddingValues(horizontal = 11.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = note.readTimeLabel,
                            color = tokens.textSecondary,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }

                    LiquidGlassPill(
                        onClick = onTogglePin,
                        accentFill = note.pinned,
                        minHeight = 40.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("detail_pin_pill")
                    ) {
                        Icon(
                            imageVector = if (note.pinned) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = stringResource(R.string.action_pin),
                            tint = if (note.pinned) tokens.onAccent else tokens.textPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (note.pinned) stringResource(R.string.action_pinned) else stringResource(R.string.action_pin),
                            color = if (note.pinned) tokens.onAccent else tokens.textPrimary,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            // Hero Cover Card with Bottom Overlay Pills & AI Poster Loading Shimmer
            val isGeneratingCover = aiCoverState is AiCoverGenState.Loading && aiCoverState.noteId == note.id
            val heroShape = RoundedCornerShape(tokens.cardRoundness)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(248.dp)
                    .graphicsLayer {
                        alpha = heroReveal.value
                        translationY = (1f - heroReveal.value) * 32f
                    }
                    .clip(heroShape)
                    .border(
                        width = 1.dp,
                        color = if (isGeneratingCover) tokens.accent.copy(alpha = 0.65f) else tokens.glassBorder,
                        shape = heroShape
                    )
            ) {
                NoteCoverImage(
                    note = note,
                    contentDescription = note.title,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.76f))
                            )
                        )
                )

                // Shimmer overlay while Gemini is synthesizing the 3:4 cinematic poster
                if (isGeneratingCover) {
                    val shimmerTransition = rememberInfiniteTransition(label = "poster_shimmer")
                    val shimmerAlpha by shimmerTransition.animateFloat(
                        initialValue = 0.35f,
                        targetValue = 0.78f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(950, easing = FastOutSlowInEasing),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "poster_shimmer_alpha"
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = shimmerAlpha)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                color = tokens.accent,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = "DESIGNING CINEMATIC POSTER…",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.accent
                            )
                            Text(
                                text = "Gemini AI Studio (30–60s)",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.textSecondary
                            )
                        }
                    }
                }

                // Top-Right AI Poster Trigger Pill on Cover
                LiquidGlassPill(
                    onClick = {
                        showPosterDrawer = !showPosterDrawer
                        if (showPosterDrawer) {
                            showAiDrawer = false
                            showExportDrawer = false
                        }
                    },
                    accentFill = showPosterDrawer,
                    containerColor = if (showPosterDrawer) tokens.accent else Color.Black.copy(alpha = 0.56f),
                    borderColor = if (showPosterDrawer) tokens.accent else tokens.accent.copy(alpha = 0.55f),
                    minHeight = 36.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                        .testTag("detail_ai_poster_toggle_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = "Generate AI Poster Cover",
                        tint = if (showPosterDrawer) tokens.onAccent else tokens.accent,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "AI Poster",
                        color = if (showPosterDrawer) tokens.onAccent else tokens.accent,
                        style = MaterialTheme.typography.labelMedium
                    )
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LiquidGlassPill(
                            onClick = onCycleCover,
                            containerColor = Color.Black.copy(alpha = 0.56f),
                            borderColor = Color.White.copy(alpha = 0.24f),
                            minHeight = 38.dp,
                            contentPadding = PaddingValues(horizontal = 11.dp, vertical = 7.dp),
                            modifier = Modifier.testTag("detail_cycle_cover_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Image,
                                contentDescription = stringResource(R.string.action_cover),
                                tint = tokens.textPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.action_cover),
                                color = tokens.textPrimary,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }

                        LiquidGlassPill(
                            onClick = {
                                galleryPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            containerColor = Color.Black.copy(alpha = 0.56f),
                            borderColor = Color.White.copy(alpha = 0.24f),
                            minHeight = 38.dp,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
                            modifier = Modifier.testTag("detail_gallery_cover_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PhotoLibrary,
                                contentDescription = stringResource(R.string.action_gallery_cover),
                                tint = tokens.textPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LiquidGlassPill(
                            onClick = {
                                showAiDrawer = !showAiDrawer
                                if (showAiDrawer) {
                                    showExportDrawer = false
                                    showPosterDrawer = false
                                }
                            },
                            accentFill = showAiDrawer,
                            containerColor = if (showAiDrawer) tokens.accent else Color.Black.copy(alpha = 0.56f),
                            borderColor = if (showAiDrawer) tokens.accent else tokens.accent.copy(alpha = 0.45f),
                            minHeight = 38.dp,
                            contentPadding = PaddingValues(horizontal = 11.dp, vertical = 7.dp),
                            modifier = Modifier.testTag("detail_gemini_toggle_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = "Gemini AI Studio",
                                tint = if (showAiDrawer) tokens.onAccent else tokens.accent,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "AI",
                                color = if (showAiDrawer) tokens.onAccent else tokens.accent,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }

                        LiquidGlassPill(
                            onClick = { isEditing = !isEditing },
                            accentFill = isEditing,
                            containerColor = if (isEditing) tokens.accent else Color.Black.copy(alpha = 0.56f),
                            borderColor = if (isEditing) tokens.accent else Color.White.copy(alpha = 0.24f),
                            minHeight = 38.dp,
                            contentPadding = PaddingValues(horizontal = 11.dp, vertical = 7.dp),
                            modifier = Modifier.testTag("detail_edit_toggle_btn")
                        ) {
                            Icon(
                                imageVector = if (isEditing) Icons.Filled.Check else Icons.Filled.Edit,
                                contentDescription = null,
                                tint = if (isEditing) tokens.onAccent else tokens.textPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isEditing) stringResource(R.string.action_done) else stringResource(R.string.action_edit),
                                color = if (isEditing) tokens.onAccent else tokens.textPrimary,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }

                        LiquidGlassPill(
                            onClick = {
                                showExportDrawer = !showExportDrawer
                                if (showExportDrawer) {
                                    showAiDrawer = false
                                    showPosterDrawer = false
                                }
                            },
                            accentFill = showExportDrawer,
                            containerColor = if (showExportDrawer) tokens.accent else Color.Black.copy(alpha = 0.56f),
                            borderColor = if (showExportDrawer) tokens.accent else Color.White.copy(alpha = 0.24f),
                            minHeight = 38.dp,
                            contentPadding = PaddingValues(horizontal = 11.dp, vertical = 7.dp),
                            modifier = Modifier.testTag("detail_export_toggle_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Upload,
                                contentDescription = null,
                                tint = if (showExportDrawer) tokens.onAccent else tokens.textPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.action_export),
                                color = if (showExportDrawer) tokens.onAccent else tokens.textPrimary,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }

            // Built-in Expandable AI Cinematic Poster Cover Studio
            AnimatedVisibility(
                visible = showPosterDrawer,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                InlineAiPosterStudioCard(
                    noteId = note.id,
                    coverState = aiCoverState,
                    onGenerate = onGeneratePosterCover,
                    onClearError = onClearAiCoverError,
                    onOpenApiSettings = onOpenApiSettings
                )
            }

            // Built-in Expandable Gemini Editorial Studio Drawer
            AnimatedVisibility(
                visible = showAiDrawer,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                InlineGeminiStudioCard(
                    aiState = aiState,
                    onRunAction = onRunAiAction,
                    onApplyText = onApplyAiText,
                    onDismissResult = onDismissAiResult,
                    onOpenApiSettings = onOpenApiSettings
                )
            }

            // Built-in Expandable Export Studio Drawer
            AnimatedVisibility(
                visible = showExportDrawer,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                InlineExportStudioCard(
                    theme = FolioAssets.exportThemes[exportThemeIdx],
                    fontSizePt = exportFontPt,
                    selectedFormat = exportFormat,
                    isExporting = isExporting,
                    lastExport = lastExport,
                    onCycleTheme = { exportThemeIdx = (exportThemeIdx + 1) % FolioAssets.exportThemes.size },
                    onDecreaseFont = { exportFontPt = (exportFontPt - 1).coerceAtLeast(11) },
                    onIncreaseFont = { exportFontPt = (exportFontPt + 1).coerceAtMost(20) },
                    onSelectFormat = { exportFormat = it },
                    onDownload = {
                        onExport(FolioAssets.exportThemes[exportThemeIdx], exportFontPt, exportFormat)
                    },
                    onShare = onShareLastExport
                )
            }

            // Note Title, Metadata, Inline Live Editor / Interactive Reader
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = bodyReveal.value
                        translationY = (1f - bodyReveal.value) * 36f
                    },
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "${note.fullDate.uppercase()}  ·  ${note.wordCount} WORDS",
                    color = tokens.accent.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.labelSmall
                )

                if (isEditing) {
                    BasicTextField(
                        value = draftTitle,
                        onValueChange = { updated ->
                            draftTitle = updated
                            onUpdateContent(updated, draftBody)
                        },
                        textStyle = MaterialTheme.typography.headlineLarge.copy(color = tokens.textPrimary),
                        cursorBrush = SolidColor(tokens.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("detail_title_input"),
                        decorationBox = { inner ->
                            if (draftTitle.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.hint_note_title),
                                    style = MaterialTheme.typography.headlineLarge,
                                    color = tokens.textTertiary
                                )
                            }
                            inner()
                        }
                    )

                    // Collapsible Formatting Pill Strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val appendSnippet: (String) -> Unit = { snippet ->
                            val prefix = if (draftBody.isBlank() || draftBody.endsWith("\n")) "" else "\n"
                            draftBody = draftBody + prefix + snippet
                            onUpdateContent(draftTitle, draftBody)
                        }
                        FormatChip("+ Bullet") { appendSnippet("• ") }
                        FormatChip("+ Task") { appendSnippet("[ ] ") }
                        FormatChip("+ Quote") { appendSnippet("“") }
                        FormatChip("+ Divider") { appendSnippet("\n---\n") }
                        LiquidGlassPill(
                            onClick = onRequestDelete,
                            containerColor = FolioDangerBg,
                            borderColor = FolioDanger.copy(alpha = 0.5f),
                            minHeight = 36.dp,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("detail_delete_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = stringResource(R.string.action_delete),
                                tint = FolioDanger,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.action_delete),
                                color = FolioDanger,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }

                    // Live auto-saving body editor
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(tokens.glassFill)
                            .border(1.dp, tokens.glassBorder, RoundedCornerShape(22.dp))
                            .padding(16.dp)
                    ) {
                        BasicTextField(
                            value = draftBody,
                            onValueChange = { updated ->
                                draftBody = updated
                                onUpdateContent(draftTitle, updated)
                            },
                            textStyle = TextStyle(
                                fontFamily = tokens.fontFamily,
                                color = tokens.textPrimary,
                                fontSize = 15.5.sp,
                                lineHeight = (23 + tokens.noteSpacing / 2).sp
                            ),
                            cursorBrush = SolidColor(tokens.accent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("detail_body_input"),
                            decorationBox = { inner ->
                                if (draftBody.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.hint_note_body),
                                        color = tokens.textTertiary,
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                }
                                inner()
                            }
                        )
                    }
                } else {
                    Text(
                        text = note.title,
                        style = MaterialTheme.typography.headlineLarge,
                        color = tokens.textPrimary
                    )

                    val allLines = remember(note.body) { note.body.lines() }
                    val isLong = allLines.size > 10
                    val visibleLines = if (isLong && !isExpandedRead) allLines.take(10) else allLines

                    Column(verticalArrangement = Arrangement.spacedBy((4 + tokens.noteSpacing / 2).dp)) {
                        visibleLines.forEachIndexed { idx, line ->
                            EditorialBodyLine(
                                line = line,
                                onToggleCheck = { onToggleChecklistLine(idx) }
                            )
                        }
                    }

                    if (isLong) {
                        LiquidGlassPill(
                            onClick = { isExpandedRead = !isExpandedRead },
                            minHeight = 40.dp,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("detail_read_more_btn")
                        ) {
                            Text(
                                text = if (isExpandedRead) stringResource(R.string.action_show_less) else stringResource(R.string.action_read_more),
                                color = tokens.accent,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Related Notes Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.label_related_notes).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textTertiary
                    )
                    LiquidGlassPill(
                        onClick = onNewNote,
                        accentFill = true,
                        minHeight = 34.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("detail_related_new_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            tint = tokens.onAccent,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = stringResource(R.string.action_new_short),
                            color = tokens.onAccent,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 28.dp)
                ) {
                    items(relatedNotes, key = { it.id }) { item ->
                        RelatedNoteCard(
                            note = item,
                            onClick = { onOpenRelated(item.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FormatChip(label: String, onClick: () -> Unit) {
    val tokens = LocalFolioTokens.current
    LiquidGlassPill(
        onClick = onClick,
        minHeight = 36.dp,
        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = tokens.textPrimary,
            style = MaterialTheme.typography.labelMedium
        )
    }
}

@Composable
private fun EditorialBodyLine(
    line: String,
    onToggleCheck: () -> Unit
) {
    val tokens = LocalFolioTokens.current
    val trimmed = line.trim()

    when {
        trimmed.isEmpty() -> Spacer(modifier = Modifier.height(4.dp))
        trimmed == "---" -> {
            HorizontalDivider(
                color = tokens.glassBorder,
                thickness = 1.dp,
                modifier = Modifier.padding(vertical = 6.dp)
            )
        }
        trimmed.startsWith("[ ] ") || trimmed.startsWith("[x] ", ignoreCase = true) -> {
            val checked = trimmed.startsWith("[x]", ignoreCase = true)
            val text = trimmed.drop(4)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onToggleCheck)
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(if (checked) tokens.accent else Color.Transparent)
                        .border(1.5.dp, if (checked) tokens.accent else tokens.textTertiary, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (checked) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "Completed task",
                            tint = tokens.onAccent,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        textDecoration = if (checked) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = if (checked) tokens.textTertiary else tokens.textPrimary
                )
            }
        }
        trimmed.startsWith("“") || trimmed.startsWith("\"") || trimmed.startsWith(">") -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(tokens.accent.copy(alpha = 0.08f))
                    .border(1.dp, tokens.accent.copy(alpha = 0.22f), RoundedCornerShape(16.dp))
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(36.dp)
                        .clip(CircleShape)
                        .background(tokens.accent)
                )
                Text(
                    text = trimmed.removePrefix(">").trim(),
                    style = MaterialTheme.typography.bodyLarge.copy(fontStyle = FontStyle.Italic),
                    color = tokens.accent
                )
            }
        }
        trimmed.startsWith("• ") || trimmed.startsWith("- ") -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 9.dp)
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(tokens.accent)
                )
                Text(
                    text = trimmed.drop(2),
                    style = MaterialTheme.typography.bodyLarge,
                    color = tokens.textPrimary.copy(alpha = 0.90f)
                )
            }
        }
        else -> {
            Text(
                text = line,
                style = MaterialTheme.typography.bodyLarge.copy(
                    lineHeight = (23 + tokens.noteSpacing / 2).sp
                ),
                color = tokens.textPrimary.copy(alpha = 0.90f)
            )
        }
    }
}

@Composable
private fun InlineExportStudioCard(
    theme: ExportTheme,
    fontSizePt: Int,
    selectedFormat: ExportFormat,
    isExporting: Boolean,
    lastExport: ExportResult?,
    onCycleTheme: () -> Unit,
    onDecreaseFont: () -> Unit,
    onIncreaseFont: () -> Unit,
    onSelectFormat: (ExportFormat) -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit
) {
    val tokens = LocalFolioTokens.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xFF101014))
            .border(1.dp, tokens.glassBorder, RoundedCornerShape(24.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.label_export_studio).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = tokens.accent
            )
            Text(
                text = "Downloads/FOLIO",
                style = MaterialTheme.typography.labelMedium,
                color = tokens.textTertiary
            )
        }

        // Theme cycler + Font pt stepper
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            LiquidGlassPill(
                onClick = onCycleTheme,
                minHeight = 40.dp,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier.testTag("export_theme_cycler")
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(Color(theme.bgHex))
                        .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = theme.name,
                    color = tokens.textPrimary,
                    style = MaterialTheme.typography.labelMedium
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LiquidGlassPill(
                    onClick = onDecreaseFont,
                    minHeight = 36.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("export_font_minus")
                ) {
                    Text("−", color = tokens.textPrimary, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = "${fontSizePt}pt",
                    color = tokens.textPrimary,
                    style = MaterialTheme.typography.labelLarge
                )
                LiquidGlassPill(
                    onClick = onIncreaseFont,
                    minHeight = 36.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("export_font_plus")
                ) {
                    Text("+", color = tokens.textPrimary, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 4 Format Pills (.PDF, .PNG, .JPG, .TXT)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ExportFormat.entries.forEach { fmt ->
                val active = fmt == selectedFormat
                LiquidGlassPill(
                    onClick = { onSelectFormat(fmt) },
                    accentFill = active,
                    minHeight = 40.dp,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("export_format_${fmt.ext}")
                ) {
                    Text(
                        text = fmt.label,
                        color = if (active) tokens.onAccent else tokens.textSecondary,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }

        // Split CTA Pill (Download File | PDF · 14pt) + Optional Instant Share Pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LiquidGlassPill(
                onClick = onDownload,
                accentFill = true,
                minHeight = 48.dp,
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("export_download_cta")
            ) {
                if (isExporting) {
                    CircularProgressIndicator(
                        color = tokens.onAccent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                } else {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = null,
                        tint = tokens.onAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = "${stringResource(R.string.action_download_file)}  |  ${selectedFormat.ext.uppercase()} · ${fontSizePt}pt",
                    color = tokens.onAccent,
                    style = MaterialTheme.typography.labelLarge
                )
            }

            if (lastExport != null) {
                LiquidGlassPill(
                    onClick = onShare,
                    minHeight = 48.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier.testTag("export_share_cta")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = stringResource(R.string.action_share_file),
                        tint = tokens.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.action_share_file),
                        color = tokens.accent,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun RelatedNoteCard(
    note: NoteEntity,
    onClick: () -> Unit
) {
    val tokens = LocalFolioTokens.current
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = Modifier
            .width(154.dp)
            .height(104.dp)
            .clip(shape)
            .border(1.dp, tokens.glassBorder, shape)
            .clickable(onClick = onClick)
    ) {
        NoteCoverImage(
            note = note,
            contentDescription = note.title,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)))
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(10.dp)
        ) {
            Text(
                text = note.dateLabel,
                color = tokens.accent,
                style = MaterialTheme.typography.labelSmall
            )
            Text(
                text = note.title,
                color = tokens.textPrimary,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun InlineGeminiStudioCard(
    aiState: AiEditorialState,
    onRunAction: (label: String, instruction: String) -> Unit,
    onApplyText: (text: String, replaceBody: Boolean) -> Unit,
    onDismissResult: () -> Unit,
    onOpenApiSettings: () -> Unit
) {
    val tokens = LocalFolioTokens.current
    var customPrompt by remember { mutableStateOf("") }
    val isBusy = aiState is AiEditorialState.Loading || aiState is AiEditorialState.Streaming

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xFF101014))
            .border(1.dp, tokens.accent.copy(alpha = 0.35f), RoundedCornerShape(24.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = tokens.accent,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "GEMINI EDITORIAL STUDIO",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.accent
                )
            }
            if (isBusy) {
                CircularProgressIndicator(
                    color = tokens.accent,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        // Quick 1-Tap Editorial Action Pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LiquidGlassPill(
                onClick = {
                    if (!isBusy) onRunAction(
                        "Polish",
                        "Rewrite and elevate this note with crisp editorial clarity while keeping the author's voice, checklist tasks, and key points intact."
                    )
                },
                minHeight = 36.dp,
                contentPadding = PaddingValues(horizontal = 13.dp, vertical = 7.dp),
                modifier = Modifier.testTag("gemini_action_polish")
            ) {
                Text("Polish", color = tokens.textPrimary, style = MaterialTheme.typography.labelMedium)
            }
            LiquidGlassPill(
                onClick = {
                    if (!isBusy) onRunAction(
                        "Summarize",
                        "Summarize the core ideas of this note into 3 crisp bullet points starting with '• '."
                    )
                },
                minHeight = 36.dp,
                contentPadding = PaddingValues(horizontal = 13.dp, vertical = 7.dp),
                modifier = Modifier.testTag("gemini_action_summarize")
            ) {
                Text("Summarize", color = tokens.textPrimary, style = MaterialTheme.typography.labelMedium)
            }
            LiquidGlassPill(
                onClick = {
                    if (!isBusy) onRunAction(
                        "Action Tasks",
                        "Extract concrete next-step action items from this note as FOLIO checklist lines starting with '[ ] '."
                    )
                },
                minHeight = 36.dp,
                contentPadding = PaddingValues(horizontal = 13.dp, vertical = 7.dp),
                modifier = Modifier.testTag("gemini_action_tasks")
            ) {
                Text("Extract Tasks", color = tokens.textPrimary, style = MaterialTheme.typography.labelMedium)
            }
            LiquidGlassPill(
                onClick = {
                    if (!isBusy) onRunAction(
                        "Continue",
                        "Write one thoughtful continuation paragraph that naturally extends this note's ideas and tone."
                    )
                },
                minHeight = 36.dp,
                contentPadding = PaddingValues(horizontal = 13.dp, vertical = 7.dp),
                modifier = Modifier.testTag("gemini_action_continue")
            ) {
                Text("Continue", color = tokens.textPrimary, style = MaterialTheme.typography.labelMedium)
            }
        }

        // Custom Prompt Pill Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(tokens.glassFill)
                .border(1.dp, tokens.glassBorder, CircleShape)
                .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BasicTextField(
                value = customPrompt,
                onValueChange = { customPrompt = it },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = tokens.textPrimary),
                cursorBrush = SolidColor(tokens.accent),
                modifier = Modifier
                    .weight(1f)
                    .testTag("gemini_custom_prompt_input"),
                decorationBox = { inner ->
                    if (customPrompt.isEmpty()) {
                        Text(
                            text = "Ask Gemini about this note…",
                            color = tokens.textTertiary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    inner()
                }
            )
            LiquidGlassPill(
                onClick = {
                    val prompt = customPrompt.trim()
                    if (prompt.isNotEmpty() && !isBusy) {
                        onRunAction("Custom", prompt)
                        customPrompt = ""
                    }
                },
                accentFill = true,
                minHeight = 36.dp,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                modifier = Modifier.testTag("gemini_custom_prompt_send")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send prompt to Gemini",
                    tint = tokens.onAccent,
                    modifier = Modifier.size(15.dp)
                )
            }
        }

        // Live Streaming / Success / Error Output Box
        when (aiState) {
            AiEditorialState.Idle -> Unit
            is AiEditorialState.Loading -> {
                Text(
                    text = "Gemini is working on ${aiState.label}…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textSecondary
                )
            }
            is AiEditorialState.Streaming -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(tokens.glassFill)
                        .border(1.dp, tokens.glassBorder, RoundedCornerShape(18.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "${aiState.label.uppercase()} · STREAMING",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.accent
                    )
                    Text(
                        text = aiState.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textPrimary
                    )
                }
            }
            is AiEditorialState.Success -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(tokens.glassFill)
                        .border(1.dp, tokens.accent.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = aiState.label.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.accent
                    )
                    Text(
                        text = aiState.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textPrimary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LiquidGlassPill(
                            onClick = { onApplyText(aiState.text, false) },
                            accentFill = true,
                            minHeight = 40.dp,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("gemini_append_btn")
                        ) {
                            Text("Append", color = tokens.onAccent, style = MaterialTheme.typography.labelMedium)
                        }
                        LiquidGlassPill(
                            onClick = { onApplyText(aiState.text, true) },
                            minHeight = 40.dp,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("gemini_replace_btn")
                        ) {
                            Text("Replace", color = tokens.textPrimary, style = MaterialTheme.typography.labelMedium)
                        }
                        LiquidGlassPill(
                            onClick = onDismissResult,
                            minHeight = 40.dp,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                            modifier = Modifier.testTag("gemini_dismiss_btn")
                        ) {
                            Text("Clear", color = tokens.textTertiary, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
            is AiEditorialState.Error -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(FolioDangerBg)
                        .border(1.dp, FolioDanger.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = aiState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = FolioDanger
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LiquidGlassPill(
                            onClick = onOpenApiSettings,
                            accentFill = true,
                            minHeight = 34.dp,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp),
                            modifier = Modifier.testTag("editorial_replace_api_btn")
                        ) {
                            Text("Replace API Key", color = tokens.onAccent, style = MaterialTheme.typography.labelSmall)
                        }
                        LiquidGlassPill(
                            onClick = onDismissResult,
                            minHeight = 34.dp,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text("Dismiss", color = tokens.textPrimary, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineAiPosterStudioCard(
    noteId: String,
    coverState: AiCoverGenState,
    onGenerate: (PosterArtStyle, String) -> Unit,
    onClearError: () -> Unit,
    onOpenApiSettings: () -> Unit
) {
    val tokens = LocalFolioTokens.current
    var selectedStyle by remember(noteId) { mutableStateOf(PosterArtStyle.CINEMATIC_EDITORIAL) }
    var customDirection by remember(noteId) { mutableStateOf("") }
    val isLoading = coverState is AiCoverGenState.Loading && coverState.noteId == noteId
    val errorMsg = (coverState as? AiCoverGenState.Error)?.takeIf { it.noteId == noteId }?.message

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xFF101014))
            .border(1.dp, tokens.accent.copy(alpha = 0.35f), RoundedCornerShape(24.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = tokens.accent,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "AI CINEMATIC POSTER COVER",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.accent
                )
            }
            Text(
                text = "3:4 Studio Art",
                style = MaterialTheme.typography.labelMedium,
                color = tokens.textTertiary
            )
        }

        // 4 Reference-Inspired Art Direction Pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PosterArtStyle.entries.forEach { style ->
                val active = style == selectedStyle
                LiquidGlassPill(
                    onClick = { if (!isLoading) selectedStyle = style },
                    accentFill = active,
                    minHeight = 36.dp,
                    contentPadding = PaddingValues(horizontal = 13.dp, vertical = 7.dp),
                    modifier = Modifier.testTag("poster_style_${style.id}")
                ) {
                    Text(
                        text = style.label,
                        color = if (active) tokens.onAccent else tokens.textSecondary,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }

        // Optional Custom Art Direction Pill Input
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(tokens.glassFill)
                .border(1.dp, tokens.glassBorder, CircleShape)
                .padding(horizontal = 16.dp, vertical = 11.dp)
        ) {
            BasicTextField(
                value = customDirection,
                onValueChange = { customDirection = it },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = tokens.textPrimary),
                cursorBrush = SolidColor(tokens.accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("poster_custom_direction_input"),
                decorationBox = { inner ->
                    if (customDirection.isEmpty()) {
                        Text(
                            text = "Optional vibe (e.g. antique hourglass, surreal marble)…",
                            color = tokens.textTertiary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    inner()
                }
            )
        }

        // Generate Poster CTA Pill
        LiquidGlassPill(
            onClick = {
                if (!isLoading) {
                    onGenerate(selectedStyle, customDirection)
                }
            },
            accentFill = true,
            minHeight = 48.dp,
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("poster_generate_cta")
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    color = tokens.onAccent,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Crafting ${selectedStyle.label} Poster…",
                    color = tokens.onAccent,
                    style = MaterialTheme.typography.labelLarge
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = tokens.onAccent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Generate Cinematic Poster  |  ${selectedStyle.label}",
                    color = tokens.onAccent,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }

        if (errorMsg != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(FolioDangerBg)
                    .border(1.dp, FolioDanger.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = errorMsg,
                    style = MaterialTheme.typography.bodyMedium,
                    color = FolioDanger
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LiquidGlassPill(
                        onClick = onOpenApiSettings,
                        accentFill = true,
                        minHeight = 34.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp),
                        modifier = Modifier.testTag("poster_replace_api_btn")
                    ) {
                        Text("Replace API Key", color = tokens.onAccent, style = MaterialTheme.typography.labelSmall)
                    }
                    LiquidGlassPill(
                        onClick = onClearError,
                        minHeight = 34.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text("Dismiss", color = tokens.textPrimary, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}
