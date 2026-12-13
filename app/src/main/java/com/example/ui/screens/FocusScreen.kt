package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.FocusStatus
import com.example.data.model.FolioAssets
import com.example.platform.focus.FocusTimerRuntime
import com.example.ui.components.AmbientHeaderGlow
import com.example.ui.components.LiquidGlassPill
import com.example.ui.theme.LocalFolioTokens
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FocusScreen(
    goalIdx: Int,
    selectedMinutes: Int,
    sessionsCount: Int,
    totalMinutes: Int,
    runtime: FocusTimerRuntime,
    glowColor: Color,
    onCycleGoal: () -> Unit,
    onMinutesChange: (Int) -> Unit,
    onCommitStart: () -> Unit,
    onTogglePauseResume: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalFolioTokens.current
    val haptic = LocalHapticFeedback.current
    val goalName = FolioAssets.focusGoals.getOrElse(goalIdx) { "Sketch" }
    val isActiveSession = runtime.status == FocusStatus.FOCUSING || runtime.status == FocusStatus.PAUSED

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        onCommitStart()
    }

    val startWithNotificationCheck: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onCommitStart()
        }
    }

    val statusText = when (runtime.status) {
        FocusStatus.READY -> stringResource(R.string.status_ready)
        FocusStatus.FOCUSING -> stringResource(R.string.status_focusing)
        FocusStatus.PAUSED -> stringResource(R.string.status_paused)
        FocusStatus.DONE -> stringResource(R.string.status_done)
    }

    val subtitleText = when (runtime.status) {
        FocusStatus.READY -> stringResource(R.string.hint_hold_to_commit)
        FocusStatus.FOCUSING -> stringResource(R.string.hint_tap_pause)
        FocusStatus.PAUSED -> stringResource(R.string.hint_tap_resume)
        FocusStatus.DONE -> "Session complete · Hold to go again"
    }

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
                .verticalScroll(rememberScrollState())
                .padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 112.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.title_focus),
                style = MaterialTheme.typography.displayMedium,
                color = tokens.textPrimary,
                modifier = Modifier.fillMaxWidth()
            )

            // Interactive Goal Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(tokens.cardRoundness))
                    .background(tokens.glassFill)
                    .border(1.dp, tokens.glassBorder, RoundedCornerShape(tokens.cardRoundness))
                    .padding(18.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "My goal is to",
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.textSecondary,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                    LiquidGlassPill(
                        onClick = {
                            if (!isActiveSession) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onCycleGoal()
                            }
                        },
                        accentFill = true,
                        minHeight = 36.dp,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier
                            .align(Alignment.CenterVertically)
                            .testTag("focus_goal_pill")
                    ) {
                        Text(
                            text = goalName,
                            color = tokens.onAccent,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    Text(
                        text = "for",
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.textSecondary,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                    LiquidGlassPill(
                        containerColor = tokens.glassFillStrong,
                        borderColor = tokens.accent.copy(alpha = 0.45f),
                        minHeight = 36.dp,
                        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 6.dp),
                        modifier = Modifier.align(Alignment.CenterVertically)
                    ) {
                        Text(
                            text = "$selectedMinutes min",
                            color = tokens.accent,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    Text(
                        text = "today.",
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.textSecondary,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                }
            }

            // 3-Column Glass Stats Card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(tokens.cardRoundness))
                    .background(tokens.glassFill)
                    .border(1.dp, tokens.glassBorder, RoundedCornerShape(tokens.cardRoundness))
                    .padding(vertical = 16.dp, horizontal = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FocusStatCell(
                    value = sessionsCount.toString(),
                    label = stringResource(R.string.label_sessions),
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(30.dp)
                        .background(tokens.glassBorder)
                )
                FocusStatCell(
                    value = totalMinutes.toString(),
                    label = stringResource(R.string.label_minutes),
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(30.dp)
                        .background(tokens.glassBorder)
                )
                FocusStatCell(
                    value = statusText,
                    label = stringResource(R.string.label_status),
                    accentValue = runtime.status == FocusStatus.FOCUSING || runtime.status == FocusStatus.DONE,
                    modifier = Modifier.weight(1f)
                )
            }

            // Giant Tabular MM:SS Clock + Subtitle
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 8.dp)
            ) {
                Text(
                    text = runtime.formattedClock,
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 68.sp,
                        lineHeight = 72.sp,
                        fontFeatureSettings = "tnum",
                        letterSpacing = (-2).sp
                    ),
                    color = if (runtime.status == FocusStatus.FOCUSING) tokens.accent else tokens.textPrimary,
                    modifier = Modifier.testTag("focus_clock_display")
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textTertiary,
                    textAlign = TextAlign.Center
                )
            }

            // Interactive 1–60 Min Horizontal Tick Ruler
            FocusTickRuler(
                minutes = selectedMinutes,
                enabled = !isActiveSession,
                onMinutesChange = onMinutesChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("focus_tick_ruler")
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Hold-to-Commit Fingerprint Button + Active Pause/Reset Controls
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                HoldToCommitButton(
                    status = runtime.status,
                    onCommitComplete = startWithNotificationCheck,
                    onTapActive = onTogglePauseResume
                )

                AnimatedVisibility(visible = isActiveSession || runtime.status == FocusStatus.DONE) {
                    LiquidGlassPill(
                        onClick = onReset,
                        minHeight = 48.dp,
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                        modifier = Modifier.testTag("focus_reset_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = stringResource(R.string.action_reset),
                            tint = tokens.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_reset),
                            color = tokens.textPrimary,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FocusStatCell(
    value: String,
    label: String,
    accentValue: Boolean = false,
    modifier: Modifier = Modifier
) {
    val tokens = LocalFolioTokens.current
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            color = if (accentValue) tokens.accent else tokens.textPrimary,
            maxLines = 1
        )
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textTertiary,
            maxLines = 1
        )
    }
}

@Composable
private fun FocusTickRuler(
    minutes: Int,
    enabled: Boolean,
    onMinutesChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalFolioTokens.current
    val haptic = LocalHapticFeedback.current
    var dragAccumulator by remember(minutes) { mutableFloatStateOf(minutes.toFloat()) }
    var lastHapticMinute by remember { mutableIntStateOf(minutes) }
    val alpha by animateFloatAsState(if (enabled) 1f else 0.42f, label = "ruler_alpha")

    Column(
        modifier = modifier
            .graphicsLayer { this.alpha = alpha }
            .clip(RoundedCornerShape(24.dp))
            .background(tokens.glassFill)
            .border(1.dp, tokens.glassBorder, RoundedCornerShape(24.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Floating active minute pill bubble
        LiquidGlassPill(
            accentFill = true,
            minHeight = 30.dp,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 5.dp)
        ) {
            Text(
                text = "$minutes min",
                color = tokens.onAccent,
                style = MaterialTheme.typography.labelLarge
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Interactive Canvas Tick Ruler (1..60)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures { offset ->
                        val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val picked = (1 + frac * 59f).roundToInt().coerceIn(1, 60)
                        if (picked != lastHapticMinute) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            lastHapticMinute = picked
                        }
                        dragAccumulator = picked.toFloat()
                        onMinutesChange(picked)
                    }
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragStart = { dragAccumulator = minutes.toFloat() },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val pxPerMin = (size.width / 59f).coerceAtLeast(3f)
                            dragAccumulator = (dragAccumulator + dragAmount / pxPerMin).coerceIn(1f, 60f)
                            val snapped = dragAccumulator.roundToInt().coerceIn(1, 60)
                            if (snapped != lastHapticMinute) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                lastHapticMinute = snapped
                                onMinutesChange(snapped)
                            }
                        }
                    )
                }
        ) {
            val w = size.width
            val h = size.height
            val step = w / 59f

            for (m in 1..60) {
                val x = (m - 1) * step
                val isMajor = m == 1 || m % 15 == 0
                val isMid = m % 5 == 0
                val isSelected = m == minutes
                val tickH = when {
                    isSelected -> h * 0.92f
                    isMajor -> h * 0.68f
                    isMid -> h * 0.48f
                    else -> h * 0.30f
                }
                val color = when {
                    isSelected -> tokens.accent
                    m < minutes -> tokens.accent.copy(alpha = 0.55f)
                    isMajor -> Color.White.copy(alpha = 0.60f)
                    else -> Color.White.copy(alpha = 0.24f)
                }
                drawLine(
                    color = color,
                    start = Offset(x, h - tickH),
                    end = Offset(x, h),
                    strokeWidth = if (isSelected) 3.5.dp.toPx() else if (isMajor) 2.dp.toPx() else 1.2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Ruler scale labels: 1, 15, 30, 45, 60
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("1", "15", "30", "45", "60").forEach { lbl ->
                Text(
                    text = lbl,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textTertiary
                )
            }
        }
    }
}

@Composable
private fun HoldToCommitButton(
    status: FocusStatus,
    onCommitComplete: () -> Unit,
    onTapActive: () -> Unit
) {
    val tokens = LocalFolioTokens.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val holdProgress = remember { Animatable(0f) }
    val isActive = status == FocusStatus.FOCUSING || status == FocusStatus.PAUSED
    val pressScale by animateFloatAsState(
        targetValue = if (holdProgress.value > 0.02f) 0.93f else 1f,
        animationSpec = spring(stiffness = 400f, dampingRatio = 0.72f),
        label = "hold_scale"
    )

    Box(
        modifier = Modifier
            .size(92.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(CircleShape)
            .background(if (isActive) tokens.accent else tokens.glassFillStrong)
            .border(1.5.dp, tokens.accent.copy(alpha = 0.55f), CircleShape)
            .pointerInput(status) {
                if (isActive) {
                    detectTapGestures {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onTapActive()
                    }
                } else {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var committed = false
                        val animJob = scope.launch {
                            holdProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = 900, easing = LinearEasing)
                            )
                            committed = true
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onCommitComplete()
                            holdProgress.snapTo(0f)
                        }
                        waitForUpOrCancellation()
                        if (!committed) {
                            animJob.cancel()
                            scope.launch {
                                holdProgress.animateTo(0f, tween(180))
                            }
                        }
                    }
                }
            }
            .testTag("focus_hold_commit_btn"),
        contentAlignment = Alignment.Center
    ) {
        // Animated circular hold progress ring
        Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
            val strokePx = 4.dp.toPx()
            drawArc(
                color = tokens.accent.copy(alpha = 0.16f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
                topLeft = Offset(strokePx / 2, strokePx / 2),
                size = Size(size.width - strokePx, size.height - strokePx)
            )
            if (holdProgress.value > 0f) {
                drawArc(
                    color = tokens.accent,
                    startAngle = -90f,
                    sweepAngle = 360f * holdProgress.value,
                    useCenter = false,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    topLeft = Offset(strokePx / 2, strokePx / 2),
                    size = Size(size.width - strokePx, size.height - strokePx)
                )
            }
        }

        val icon = when (status) {
            FocusStatus.FOCUSING -> Icons.Filled.Pause
            FocusStatus.PAUSED -> Icons.Filled.PlayArrow
            else -> Icons.Filled.Fingerprint
        }
        Icon(
            imageVector = icon,
            contentDescription = when (status) {
                FocusStatus.FOCUSING -> "Pause focus"
                FocusStatus.PAUSED -> "Resume focus"
                else -> "Hold to commit focus session"
            },
            tint = if (isActive) tokens.onAccent else tokens.accent,
            modifier = Modifier.size(36.dp)
        )
    }
}
