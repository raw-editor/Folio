package com.example.ui.sheets

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.FolioAssets
import com.example.data.model.NoteEntity
import com.example.ui.components.LiquidGlassPill
import com.example.ui.components.NoteCoverImage
import com.example.ui.theme.FolioDanger
import com.example.ui.theme.FolioDangerBg
import com.example.ui.theme.LocalFolioTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchNotesSheet(
    notes: List<NoteEntity>,
    onDismiss: () -> Unit,
    onSelectNote: (String) -> Unit
) {
    val tokens = LocalFolioTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf("All") }

    val filters = listOf("All", "Pinned", "Design", "Ideas", "Journal", "Study")
    val results = remember(notes, query, activeFilter) {
        notes.filter { note ->
            val filterMatch = when (activeFilter) {
                "All" -> true
                "Pinned" -> note.pinned
                else -> note.category.equals(activeFilter, ignoreCase = true)
            }
            val q = query.trim()
            val textMatch = q.isEmpty() ||
                note.title.contains(q, ignoreCase = true) ||
                note.body.contains(q, ignoreCase = true) ||
                note.category.contains(q, ignoreCase = true)
            filterMatch && textMatch
        }
    }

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
                .padding(horizontal = 18.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Pill Search Input
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(tokens.glassFill)
                    .border(1.dp, tokens.glassBorder, CircleShape)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = tokens.textTertiary,
                    modifier = Modifier.size(18.dp)
                )
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = tokens.textPrimary),
                    cursorBrush = SolidColor(tokens.accent),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("search_query_input"),
                    decorationBox = { inner ->
                        if (query.isEmpty()) {
                            Text(
                                text = stringResource(R.string.hint_search_notes),
                                color = tokens.textTertiary,
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                        inner()
                    }
                )
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }, modifier = Modifier.size(28.dp)) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Clear search",
                            tint = tokens.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Category Filter Pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                filters.forEach { f ->
                    val active = f == activeFilter
                    LiquidGlassPill(
                        onClick = { activeFilter = f },
                        accentFill = active,
                        minHeight = 36.dp,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
                        modifier = Modifier.testTag("search_filter_${f.lowercase()}")
                    ) {
                        Text(
                            text = f,
                            color = if (active) tokens.onAccent else tokens.textSecondary,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            // Results List
            if (results.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No matching notes found.",
                        color = tokens.textTertiary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(results, key = { it.id }) { note ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(22.dp))
                                .background(tokens.glassFill)
                                .border(1.dp, tokens.glassBorder, RoundedCornerShape(22.dp))
                                .clickable { onSelectNote(note.id) }
                                .padding(12.dp)
                                .testTag("search_result_${note.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            NoteCoverImage(
                                note = note,
                                contentDescription = note.title,
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(16.dp))
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "${note.dateLabel} · ${note.category}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.accent
                                    )
                                    if (note.pinned) {
                                        Icon(
                                            imageVector = Icons.Filled.Star,
                                            contentDescription = "Pinned",
                                            tint = tokens.accent,
                                            modifier = Modifier.size(11.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = note.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = tokens.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = note.previewExcerpt,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = tokens.textTertiary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewNoteSheet(
    onDismiss: () -> Unit,
    onCreate: (title: String, category: String, coverId: String, body: String) -> Unit
) {
    val tokens = LocalFolioTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(FolioAssets.categories.first()) }
    var selectedCoverId by remember { mutableStateOf(FolioAssets.covers.first().id) }
    var body by remember { mutableStateOf("") }
    val todayShort = remember { FolioAssets.currentDateLabels().first }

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
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "New Editorial Note",
                style = MaterialTheme.typography.headlineMedium,
                color = tokens.textPrimary
            )

            // Title Pill Input
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(tokens.glassFill)
                    .border(1.dp, tokens.glassBorder, CircleShape)
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                BasicTextField(
                    value = title,
                    onValueChange = { title = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.titleMedium.copy(color = tokens.textPrimary),
                    cursorBrush = SolidColor(tokens.accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_note_title_input"),
                    decorationBox = { inner ->
                        if (title.isEmpty()) {
                            Text(
                                text = stringResource(R.string.hint_note_title),
                                color = tokens.textTertiary,
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        inner()
                    }
                )
            }

            // Category Pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FolioAssets.categories.forEach { cat ->
                    val active = cat == selectedCategory
                    LiquidGlassPill(
                        onClick = { selectedCategory = cat },
                        accentFill = active,
                        minHeight = 36.dp,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
                        modifier = Modifier.testTag("new_note_cat_${cat.lowercase()}")
                    ) {
                        Text(
                            text = cat,
                            color = if (active) tokens.onAccent else tokens.textSecondary,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            // 4-Column Bundled Cover Picker
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FolioAssets.covers.forEach { cover ->
                    val active = cover.id == selectedCoverId
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(74.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .border(
                                width = if (active) 2.dp else 1.dp,
                                color = if (active) tokens.accent else tokens.glassBorder,
                                shape = RoundedCornerShape(18.dp)
                            )
                            .clickable { selectedCoverId = cover.id }
                            .testTag("new_note_cover_${cover.id}")
                    ) {
                        Image(
                            painter = painterResource(id = cover.drawableRes),
                            contentDescription = cover.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(74.dp)
                        )
                        if (active) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(tokens.accent),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "Selected cover",
                                    tint = tokens.onAccent,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Body Textarea
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 124.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(tokens.glassFill)
                    .border(1.dp, tokens.glassBorder, RoundedCornerShape(22.dp))
                    .padding(16.dp)
            ) {
                BasicTextField(
                    value = body,
                    onValueChange = { body = it },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = tokens.textPrimary),
                    cursorBrush = SolidColor(tokens.accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 96.dp)
                        .testTag("new_note_body_input"),
                    decorationBox = { inner ->
                        if (body.isEmpty()) {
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

            // Split CTA: Create Note | <DATE>
            LiquidGlassPill(
                onClick = { onCreate(title, selectedCategory, selectedCoverId, body) },
                accentFill = true,
                minHeight = 52.dp,
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("new_note_submit_btn")
            ) {
                Text(
                    text = "${stringResource(R.string.action_create_note)}  |  $todayShort",
                    color = tokens.onAccent,
                    style = MaterialTheme.typography.labelLarge
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeleteConfirmSheet(
    noteTitle: String,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    val tokens = LocalFolioTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Delete Note?",
                style = MaterialTheme.typography.headlineMedium,
                color = tokens.textPrimary
            )
            Text(
                text = "“$noteTitle” will be permanently removed from offline storage.",
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textSecondary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LiquidGlassPill(
                    onClick = onDismiss,
                    minHeight = 48.dp,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("delete_cancel_btn")
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = tokens.textPrimary,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                LiquidGlassPill(
                    onClick = onConfirmDelete,
                    containerColor = FolioDangerBg,
                    borderColor = FolioDanger.copy(alpha = 0.65f),
                    minHeight = 48.dp,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("delete_confirm_btn")
                ) {
                    Text(
                        text = stringResource(R.string.action_confirm_delete),
                        color = FolioDanger,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}
