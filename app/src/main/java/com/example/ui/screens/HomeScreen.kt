package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.data.model.HomeFilter
import com.example.data.model.NoteEntity
import com.example.ui.components.AmbientHeaderGlow
import com.example.ui.components.FolioSprings
import com.example.ui.components.LiquidGlassPill
import com.example.ui.components.NoteCoverImage
import com.example.ui.components.iosSpringPress
import com.example.ui.theme.LocalFolioTokens
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    notes: List<NoteEntity>,
    filter: HomeFilter,
    activeIndex: Int,
    onFilterChange: (HomeFilter) -> Unit,
    onIndexChange: (Int) -> Unit,
    onOpenNote: (String, Rect?) -> Unit,
    onNewNote: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalFolioTokens.current
    val haptic = LocalHapticFeedback.current
    val filteredNotes = remember(notes, filter) {
        when (filter) {
            HomeFilter.PINNED -> notes.filter { it.pinned }
            HomeFilter.ALL -> notes
            HomeFilter.LATEST -> notes.sortedByDescending { it.updatedAt }
        }
    }

    val safeIndex = activeIndex.coerceIn(0, (filteredNotes.size - 1).coerceAtLeast(0))
    val deckScroll = remember { Animatable(safeIndex.toFloat()) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(filter, filteredNotes.size) {
        val target = activeIndex.coerceIn(0, (filteredNotes.size - 1).coerceAtLeast(0)).toFloat()
        deckScroll.snapTo(target)
        onIndexChange(target.toInt())
    }

    // Only recomposes when the nearest integer card index changes (zero per-frame recomposition!)
    val currentCardIndex by remember(filteredNotes.size) {
        derivedStateOf {
            deckScroll.value.roundToInt().coerceIn(0, (filteredNotes.size - 1).coerceAtLeast(0))
        }
    }

    val frontNote = filteredNotes.getOrNull(currentCardIndex)
    val ambientColor = remember(frontNote?.id, frontNote?.coverId) {
        val rgb = frontNote?.coverRgb() ?: Triple(132, 144, 140)
        Color(rgb.first, rgb.second, rgb.third)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background)
    ) {
        AmbientHeaderGlow(
            glowColor = ambientColor,
            height = 250.dp,
            modifier = Modifier.align(Alignment.TopCenter)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            CurvedFolderTabHeader(
                activeFilter = filter,
                onSelectFilter = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onFilterChange(it)
                }
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(tokens.background)
                    .padding(horizontal = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Giant Bold Date Header with smooth iOS Odometer Vertical Cross-Slide
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedContent(
                        targetState = frontNote?.dateLabel ?: "FOLIO",
                        transitionSpec = {
                            val d = tokens.durationMs(240)
                            (slideInVertically(tween(d)) { it / 2 } + fadeIn(tween(d))) togetherWith
                                (slideOutVertically(tween(d)) { -it / 2 } + fadeOut(tween(d / 2)))
                        },
                        label = "hero_date_transition"
                    ) { dateText ->
                        Text(
                            text = dateText,
                            style = MaterialTheme.typography.displayLarge,
                            color = tokens.textPrimary,
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                if (filteredNotes.isEmpty()) {
                    EmptyDeckPlaceholder(
                        onNewNote = onNewNote,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(bottom = 110.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(bottom = 96.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        PerspectiveCardDeck(
                            notes = filteredNotes,
                            deckScroll = deckScroll,
                            activeIdx = currentCardIndex,
                            onIndexSettled = onIndexChange,
                            onOpenNote = onOpenNote,
                            onScrollToIndex = { targetIdx ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                scope.launch {
                                    deckScroll.animateTo(
                                        targetValue = targetIdx.toFloat(),
                                        animationSpec = FolioSprings.iosFluid(tokens.animSpeed)
                                    )
                                    onIndexChange(targetIdx)
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )

                        DeckVerticalDots(
                            count = filteredNotes.size,
                            activeIndex = currentCardIndex,
                            onSelect = { idx ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                scope.launch {
                                    deckScroll.animateTo(
                                        targetValue = idx.toFloat(),
                                        animationSpec = FolioSprings.iosFluid(tokens.animSpeed)
                                    )
                                    onIndexChange(idx)
                                }
                            },
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CurvedFolderTabHeader(
    activeFilter: HomeFilter,
    onSelectFilter: (HomeFilter) -> Unit
) {
    val tokens = LocalFolioTokens.current
    val targetFraction = when (activeFilter) {
        HomeFilter.PINNED -> 0.17f
        HomeFilter.ALL -> 0.50f
        HomeFilter.LATEST -> 0.83f
    }
    val cutoutCenter by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = FolioSprings.iosSnappy(tokens.animSpeed),
        label = "folder_cutout_center"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(62.dp)
            .padding(top = 6.dp)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .align(Alignment.BottomCenter)
        ) {
            val w = size.width
            val h = size.height
            val baseY = h * 0.68f
            val peakY = 2.dp.toPx()
            val halfTabW = (w * 0.145f).coerceIn(48.dp.toPx(), 78.dp.toPx())
            val shoulderW = 24.dp.toPx()
            val cx = (w * cutoutCenter).coerceIn(halfTabW + shoulderW, w - halfTabW - shoulderW)

            val path = Path().apply {
                moveTo(0f, h)
                lineTo(0f, baseY + 8.dp.toPx())
                quadraticTo(0f, baseY, 14.dp.toPx(), baseY)

                val leftFoot = (cx - halfTabW - shoulderW).coerceAtLeast(14.dp.toPx())
                val leftCrown = (cx - halfTabW).coerceAtLeast(18.dp.toPx())
                val rightCrown = (cx + halfTabW).coerceAtMost(w - 18.dp.toPx())
                val rightFoot = (cx + halfTabW + shoulderW).coerceAtMost(w - 14.dp.toPx())

                lineTo(leftFoot, baseY)
                cubicTo(
                    leftFoot + shoulderW * 0.55f, baseY,
                    leftCrown - shoulderW * 0.45f, peakY,
                    leftCrown, peakY
                )
                lineTo(rightCrown, peakY)
                cubicTo(
                    rightCrown + shoulderW * 0.45f, peakY,
                    rightFoot - shoulderW * 0.55f, baseY,
                    rightFoot, baseY
                )

                lineTo(w - 14.dp.toPx(), baseY)
                quadraticTo(w, baseY, w, baseY + 8.dp.toPx())
                lineTo(w, h)
                close()
            }

            drawPath(path = path, color = tokens.background)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            FolderTabPill(
                label = stringResource(R.string.tab_pinned),
                active = activeFilter == HomeFilter.PINNED,
                testTag = "home_tab_pinned",
                onClick = { onSelectFilter(HomeFilter.PINNED) },
                modifier = Modifier.weight(1f)
            )
            FolderTabPill(
                label = stringResource(R.string.tab_all_notes),
                active = activeFilter == HomeFilter.ALL,
                testTag = "home_tab_all",
                onClick = { onSelectFilter(HomeFilter.ALL) },
                modifier = Modifier.weight(1f)
            )
            FolderTabPill(
                label = stringResource(R.string.tab_latest),
                active = activeFilter == HomeFilter.LATEST,
                trailingChevron = true,
                testTag = "home_tab_latest",
                onClick = { onSelectFilter(HomeFilter.LATEST) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun FolderTabPill(
    label: String,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit,
    trailingChevron: Boolean = false,
    modifier: Modifier = Modifier
) {
    val tokens = LocalFolioTokens.current
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .iosSpringPress(pressedScale = 0.93f)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .then(
                    if (!active) {
                        Modifier
                            .background(Color.Black.copy(alpha = 0.36f))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = 13.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                color = if (active) tokens.textPrimary else tokens.textSecondary,
                fontSize = 12.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
            if (trailingChevron) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = if (active) tokens.textPrimary else tokens.textSecondary,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

/**
 * Low-end optimized 60fps 3D Perspective Card Deck:
 * - Culls cards outside [activeIdx - 2, activeIdx + 2]
 * - Defers deckScroll.value reads into GPU graphicsLayer lambda (zero per-frame recompositions during drag!)
 */
@Composable
private fun PerspectiveCardDeck(
    notes: List<NoteEntity>,
    deckScroll: Animatable<Float, *>,
    activeIdx: Int,
    onIndexSettled: (Int) -> Unit,
    onOpenNote: (String, Rect?) -> Unit,
    onScrollToIndex: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalFolioTokens.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val deadZonePx = with(density) { 12.dp.toPx() }
    val stepPx = with(density) { 215.dp.toPx() }
    val scope = rememberCoroutineScope()
    val cardRects = remember { mutableMapOf<String, Rect>() }

    Box(
        modifier = modifier
            .pointerInput(notes.size, tokens.animSpeed) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val velocityTracker = VelocityTracker()
                    var totalDy = 0f
                    var isDragging = false

                    while (true) {
                        val event = awaitPointerEvent()
                        val change: PointerInputChange? = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) {
                            break
                        }
                        val deltaY = change.positionChange().y
                        totalDy += deltaY
                        if (!isDragging && abs(totalDy) > deadZonePx) {
                            isDragging = true
                        }
                        if (isDragging) {
                            change.consume()
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            val raw = deckScroll.value - deltaY / stepPx
                            val maxIdx = notes.lastIndex.toFloat().coerceAtLeast(0f)
                            // Soft iOS elastic rubber-band resistance past first/last card
                            val bounded = when {
                                raw < 0f -> raw * 0.35f
                                raw > maxIdx -> maxIdx + (raw - maxIdx) * 0.35f
                                else -> raw
                            }.coerceIn(-0.35f, maxIdx + 0.35f)
                            scope.launch { deckScroll.snapTo(bounded) }
                        }
                    }

                    if (isDragging) {
                        val velY = velocityTracker.calculateVelocity().y
                        val momentum = (-velY / 2400f).coerceIn(-1.25f, 1.25f)
                        val targetIdx = (deckScroll.value + momentum)
                            .roundToInt()
                            .coerceIn(0, notes.lastIndex)
                        if (targetIdx != activeIdx) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        scope.launch {
                            deckScroll.animateTo(
                                targetValue = targetIdx.toFloat(),
                                animationSpec = FolioSprings.iosFluid(tokens.animSpeed)
                            )
                            onIndexSettled(targetIdx)
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val visibleStart = (activeIdx - 2).coerceAtLeast(0)
        val visibleEnd = (activeIdx + 2).coerceAtMost(notes.lastIndex)

        for (idx in visibleStart..visibleEnd) {
            val note = notes[idx]
            val isFront = idx == activeIdx
            val zOrder = 10f - abs(idx - activeIdx)

            DeckEditorialCard(
                note = note,
                index = idx,
                totalCount = notes.size,
                isFront = isFront,
                onTapCard = {
                    if (isFront) {
                        onOpenNote(note.id, cardRects[note.id])
                    } else {
                        onScrollToIndex(idx)
                    }
                },
                onOpenNoteButton = {
                    onOpenNote(note.id, cardRects[note.id])
                },
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .height(430.dp)
                    .zIndex(zOrder)
                    .onGloballyPositioned { coords ->
                        cardRects[note.id] = coords.boundsInRoot()
                    }
                    .graphicsLayer {
                        val rel = idx - deckScroll.value
                        val absRel = abs(rel)
                        cameraDistance = 14f * density.density
                        val cardScale = (1f - absRel * 0.082f).coerceIn(0.72f, 1f)
                        val translateYDp = if (rel >= 0f) rel * 44f else rel * 76f
                        scaleX = cardScale
                        scaleY = cardScale
                        translationY = translateYDp.dp.toPx()
                        rotationX = (rel * -9.5f).coerceIn(-28f, 28f)
                        alpha = (1f - absRel * 0.28f).coerceIn(0.18f, 1f)
                    }
            )
        }
    }
}

@Composable
private fun DeckEditorialCard(
    note: NoteEntity,
    index: Int,
    totalCount: Int,
    isFront: Boolean,
    onTapCard: () -> Unit,
    onOpenNoteButton: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalFolioTokens.current
    val shape = RoundedCornerShape(tokens.cardRoundness)

    Box(
        modifier = modifier
            .clip(shape)
            .border(1.dp, Color.White.copy(alpha = if (isFront) 0.22f else 0.12f), shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onTapCard
            )
            .testTag("deck_card_${note.id}")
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
                        colorStops = arrayOf(
                            0.0f to Color.Black.copy(alpha = 0.34f),
                            0.42f to Color.Black.copy(alpha = 0.10f),
                            0.68f to Color.Black.copy(alpha = 0.72f),
                            1.0f to Color.Black.copy(alpha = 0.94f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LiquidGlassPill(
                        containerColor = Color.Black.copy(alpha = 0.44f),
                        borderColor = Color.White.copy(alpha = 0.20f),
                        minHeight = 30.dp,
                        contentPadding = PaddingValues(horizontal = 11.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = note.readTimeLabel,
                            color = tokens.textPrimary,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    LiquidGlassPill(
                        containerColor = Color.Black.copy(alpha = 0.44f),
                        borderColor = Color.White.copy(alpha = 0.20f),
                        minHeight = 30.dp,
                        contentPadding = PaddingValues(horizontal = 11.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = note.category,
                            color = tokens.textPrimary,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }

                if (note.pinned) {
                    LiquidGlassPill(
                        containerColor = tokens.accent.copy(alpha = 0.22f),
                        borderColor = tokens.accent.copy(alpha = 0.55f),
                        minHeight = 30.dp,
                        contentPadding = PaddingValues(horizontal = 11.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = stringResource(R.string.action_pinned),
                            tint = tokens.accent,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.action_pinned),
                            color = tokens.accent,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${note.fullDate.uppercase()} · ${note.wordCount} WORDS",
                    color = tokens.accent.copy(alpha = 0.90f),
                    style = MaterialTheme.typography.labelSmall
                )

                Text(
                    text = note.title,
                    color = tokens.textPrimary,
                    style = MaterialTheme.typography.headlineMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = note.previewExcerpt,
                    color = tokens.textSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LiquidGlassPill(
                        onClick = onOpenNoteButton,
                        accentFill = true,
                        minHeight = 42.dp,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 9.dp),
                        modifier = Modifier.testTag("open_note_cta_${note.id}")
                    ) {
                        Text(
                            text = stringResource(R.string.action_open_note),
                            color = tokens.onAccent,
                            style = MaterialTheme.typography.labelLarge
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = tokens.onAccent,
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    LiquidGlassPill(
                        containerColor = Color.Black.copy(alpha = 0.50f),
                        borderColor = Color.White.copy(alpha = 0.20f),
                        minHeight = 32.dp,
                        contentPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "#${index + 1} / $totalCount",
                            color = tokens.textSecondary,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DeckVerticalDots(
    count: Int,
    activeIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalFolioTokens.current
    Column(
        modifier = modifier
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.48f))
            .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
            .padding(vertical = 8.dp, horizontal = 5.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        repeat(count) { idx ->
            val active = idx == activeIndex
            val dotHeight by animateDpAsState(
                targetValue = if (active) 20.dp else 6.dp,
                animationSpec = FolioSprings.iosBouncy(tokens.animSpeed),
                label = "dot_h_$idx"
            )
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .height(dotHeight)
                    .clip(CircleShape)
                    .background(if (active) tokens.accent else Color.White.copy(alpha = 0.34f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onSelect(idx) }
                    )
            )
        }
    }
}

@Composable
private fun EmptyDeckPlaceholder(
    onNewNote: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalFolioTokens.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(tokens.cardRoundness))
            .background(tokens.glassFill)
            .border(1.dp, tokens.glassBorder, RoundedCornerShape(tokens.cardRoundness))
            .padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.empty_notes_title),
            style = MaterialTheme.typography.titleLarge,
            color = tokens.textPrimary
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.empty_notes_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.textSecondary
        )
        Spacer(modifier = Modifier.height(20.dp))
        LiquidGlassPill(
            onClick = onNewNote,
            accentFill = true,
            minHeight = 48.dp,
            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
            modifier = Modifier.testTag("empty_state_new_note_btn")
        ) {
            Text(
                text = stringResource(R.string.action_create_note),
                color = tokens.onAccent,
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}
