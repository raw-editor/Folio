package com.example.ui.screens

import android.Manifest
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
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
import com.example.ui.components.FolioSprings
import com.example.ui.components.LiquidGlassPill
import com.example.ui.theme.LocalFolioTokens
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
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
                        AnimatedContent(
                            targetState = goalName,
                            transitionSpec = {
                                (slideInVertically { it / 2 } + fadeIn(tween(180))) togetherWith
                                    (slideOutVertically { -it / 2 } + fadeOut(tween(140)))
                            },
                            label = "goal_name_roll"
                        ) { name ->
                            Text(
                                text = name,
                                color = tokens.onAccent,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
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

            // Giant Tabular MM:SS Clock with Rolling Odometer Digits & Breathing Focus Halo
            FocusClockHeader(
                formattedClock = runtime.formattedClock,
                subtitle = subtitleText,
                isFocusing = runtime.status == FocusStatus.FOCUSING
            )

            // Proper iOS Precision Scroll-Wheel Dial Ruler (1–60 min)
            IosPrecisionFocusRuler(
                minutes = selectedMinutes,
                enabled = !isActiveSession,
                onMinutesChange = onMinutesChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("focus_tick_ruler")
            )

            Spacer(modifier = Modifier.height(2.dp))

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

                AnimatedVisibility(
                    visible = isActiveSession || runtime.status == FocusStatus.DONE,
                    enter = scaleIn(FolioSprings.iosBouncy(tokens.animSpeed)) + fadeIn(tween(180)),
                    exit = scaleOut(tween(160)) + fadeOut(tween(140))
                ) {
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
private fun FocusClockHeader(
    formattedClock: String,
    subtitle: String,
    isFocusing: Boolean
) {
    val tokens = LocalFolioTokens.current
    val pulse = if (isFocusing) {
        val infinite = rememberInfiniteTransition(label = "focus_halo")
        infinite.animateFloat(
            initialValue = 0.88f,
            targetValue = 1.06f,
            animationSpec = infiniteRepeatable(
                animation = tween(2200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "focus_halo_pulse"
        ).value
    } else {
        1f
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isFocusing) {
            Box(
                modifier = Modifier
                    .size(190.dp, 88.dp)
                    .graphicsLayer {
                        scaleX = pulse
                        scaleY = pulse
                        alpha = 0.28f
                    }
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(tokens.accent.copy(alpha = 0.65f), Color.Transparent)
                        )
                    )
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.testTag("focus_clock_display")
            ) {
                formattedClock.forEachIndexed { idx, ch ->
                    if (ch == ':') {
                        Text(
                            text = ":",
                            style = MaterialTheme.typography.displayLarge.copy(
                                fontSize = 68.sp,
                                lineHeight = 72.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = if (isFocusing) tokens.accent else tokens.textPrimary,
                            modifier = Modifier.padding(horizontal = 1.dp)
                        )
                    } else {
                        AnimatedContent(
                            targetState = ch,
                            transitionSpec = {
                                (slideInVertically(tween(190)) { -it / 2 } + fadeIn(tween(150))) togetherWith
                                    (slideOutVertically(tween(190)) { it / 2 } + fadeOut(tween(120)))
                            },
                            label = "clock_digit_$idx"
                        ) { digit ->
                            Text(
                                text = digit.toString(),
                                style = MaterialTheme.typography.displayLarge.copy(
                                    fontSize = 68.sp,
                                    lineHeight = 72.sp,
                                    fontFeatureSettings = "tnum",
                                    letterSpacing = (-2).sp
                                ),
                                color = if (isFocusing) tokens.accent else tokens.textPrimary
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textTertiary,
                textAlign = TextAlign.Center
            )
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

/**
 * True iOS Camera/Apple Watch Precision Scroll-Wheel Ruler:
 * - Centered glowing needle + top diamond caret + animated readout pill
 * - Wide 16dp tick spacing scrolling smoothly underneath via spline decay + magnetic spring snap
 * - Gaussian magnification near center needle + subtle cylindrical depth falloff at edges
 * - Single-pass GPU Canvas draw (zero per-tick composables -> locked 60fps on low-end Android 9+)
 */
@Composable
private fun IosPrecisionFocusRuler(
    minutes: Int,
    enabled: Boolean,
    onMinutesChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalFolioTokens.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val decaySpec = rememberSplineBasedDecay<Float>()

    val tickSpacingPx = with(density) { 16.dp.toPx() }
    val scrollMinutes = remember { Animatable(minutes.toFloat()) }
    var lastHapticMin by remember { mutableIntStateOf(minutes) }
    val rulerAlpha by animateFloatAsState(
        targetValue = if (enabled) 1f else 0.38f,
        animationSpec = tween(220),
        label = "ios_ruler_alpha"
    )

    // Sync external minute changes smoothly (e.g. from presets or DataStore hydration)
    LaunchedEffect(minutes) {
        if (!scrollMinutes.isRunning && abs(scrollMinutes.value - minutes) > 0.05f) {
            scrollMinutes.animateTo(
                targetValue = minutes.toFloat(),
                animationSpec = FolioSprings.iosSnappy(tokens.animSpeed)
            )
        }
    }

    val labelPaint = remember(density, tokens.textSecondary) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = with(density) { 11.sp.toPx() }
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
    }

    val presets = remember { listOf(5, 15, 25, 45, 60) }
    val currentSnapped = scrollMinutes.value.roundToInt().coerceIn(1, 60)
    val bubblePop by animateFloatAsState(
        targetValue = if (scrollMinutes.isRunning) 1.07f else 1.0f,
        animationSpec = FolioSprings.iosBouncy(tokens.animSpeed),
        label = "ruler_bubble_pop"
    )

    Column(
        modifier = modifier
            .graphicsLayer { alpha = rulerAlpha }
            .clip(RoundedCornerShape(28.dp))
            .background(Color(0xFF0B0B0F))
            .border(1.dp, tokens.glassBorder, RoundedCornerShape(28.dp))
            .padding(top = 14.dp, bottom = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Floating iOS Readout Pill + Downward Caret Pointer
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = bubblePop
                        scaleY = bubblePop
                    }
                    .clip(CircleShape)
                    .background(tokens.accent)
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "$currentSnapped",
                        color = tokens.onAccent,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontFeatureSettings = "tnum"
                        )
                    )
                    Text(
                        text = "MIN",
                        color = tokens.onAccent.copy(alpha = 0.72f),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
            Canvas(modifier = Modifier.size(12.dp, 6.dp)) {
                val p = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(size.width, 0f)
                    lineTo(size.width / 2f, size.height)
                    close()
                }
                drawPath(p, color = tokens.accent)
            }
        }

        // Scrollable Single-Pass GPU iOS Precision Dial
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(82.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(enabled) {
                        if (!enabled) return@pointerInput
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val tracker = VelocityTracker()
                            scope.launch { scrollMinutes.stop() }
                            var dragged = false

                            horizontalDrag(down.id) { change ->
                                dragged = true
                                val dx = change.positionChange().x
                                change.consume()
                                tracker.addPosition(change.uptimeMillis, change.position)
                                // Elastic soft rubber-band past edges [1..60]
                                val raw = scrollMinutes.value - dx / tickSpacingPx
                                val bounded = when {
                                    raw < 1f -> 1f - (1f - raw) * 0.25f
                                    raw > 60f -> 60f + (raw - 60f) * 0.25f
                                    else -> raw
                                }
                                scope.launch { scrollMinutes.snapTo(bounded) }
                                val snapped = bounded.roundToInt().coerceIn(1, 60)
                                if (snapped != lastHapticMin) {
                                    lastHapticMin = snapped
                                    haptic.performHapticFeedback(
                                        if (snapped % 15 == 0) HapticFeedbackType.LongPress
                                        else HapticFeedbackType.TextHandleMove
                                    )
                                    onMinutesChange(snapped)
                                }
                            }

                            if (dragged) {
                                val velocityPx = tracker.calculateVelocity().x
                                val velocityMins = -velocityPx / tickSpacingPx
                                scope.launch {
                                    scrollMinutes.animateDecay(
                                        initialVelocity = velocityMins,
                                        animationSpec = decaySpec
                                    ) {
                                        val clamped = value.coerceIn(1f, 60f)
                                        val snapped = clamped.roundToInt().coerceIn(1, 60)
                                        if (snapped != lastHapticMin) {
                                            lastHapticMin = snapped
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onMinutesChange(snapped)
                                        }
                                        if (value <= 0.6f || value >= 60.4f) {
                                            scope.launch { scrollMinutes.stop() }
                                        }
                                    }
                                    val target = scrollMinutes.value.roundToInt().coerceIn(1, 60)
                                    onMinutesChange(target)
                                    scrollMinutes.animateTo(
                                        targetValue = target.toFloat(),
                                        animationSpec = FolioSprings.iosSnappy(tokens.animSpeed)
                                    )
                                }
                            }
                        }
                    }
            ) {
                val centerX = size.width / 2f
                val baselineY = size.height - 26.dp.toPx()
                val currentVal = scrollMinutes.value
                val visibleHalfRange = (size.width / 2f / tickSpacingPx).toInt() + 2
                val minTick = (currentVal.roundToInt() - visibleHalfRange).coerceAtLeast(1)
                val maxTick = (currentVal.roundToInt() + visibleHalfRange).coerceAtMost(60)

                // Subtle center needle aura
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(tokens.accent.copy(alpha = 0.22f), Color.Transparent)
                    ),
                    topLeft = Offset(centerX - 18.dp.toPx(), 4.dp.toPx()),
                    size = Size(36.dp.toPx(), baselineY),
                    cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx())
                )

                for (m in minTick..maxTick) {
                    val delta = m - currentVal
                    // Subtle cylindrical wheel foreshortening near edges
                    val norm = (delta * tickSpacingPx) / (size.width * 0.5f)
                    val x = centerX + delta * tickSpacingPx * (1f - 0.08f * norm * norm)
                    if (x < -16f || x > size.width + 16f) continue

                    // Gaussian bell-curve magnification right under the center needle
                    val proximity = exp((-delta * delta) / 7.5f)
                    val edgeFade = (1f - abs(norm).coerceIn(0f, 1f) * 0.78f).coerceIn(0.12f, 1f)

                    val isMajor = m == 1 || m % 5 == 0
                    val isQuarter = m % 15 == 0
                    val baseH = when {
                        isQuarter -> 28.dp.toPx()
                        isMajor -> 22.dp.toPx()
                        else -> 13.dp.toPx()
                    }
                    val tickH = baseH + proximity * 14.dp.toPx()
                    val strokeW = (if (isMajor) 2.2.dp.toPx() else 1.3.dp.toPx()) + proximity * 1.4.dp.toPx()

                    val tickColor = if (abs(delta) < 0.45f) {
                        tokens.accent
                    } else if (m < currentVal) {
                        tokens.accent.copy(alpha = (0.35f + proximity * 0.45f) * edgeFade)
                    } else {
                        Color.White.copy(alpha = ((if (isMajor) 0.58f else 0.28f) + proximity * 0.35f) * edgeFade)
                    }

                    drawLine(
                        color = tickColor,
                        start = Offset(x, baselineY - tickH),
                        end = Offset(x, baselineY),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round
                    )

                    if (isMajor) {
                        val labelAlpha = ((0.45f + proximity * 0.55f) * edgeFade).coerceIn(0.10f, 1f)
                        labelPaint.color = (if (abs(delta) < 0.5f) tokens.accent else Color.White)
                            .copy(alpha = labelAlpha)
                            .toArgb()
                        drawContext.canvas.nativeCanvas.drawText(
                            m.toString(),
                            x,
                            baselineY + 18.dp.toPx(),
                            labelPaint
                        )
                    }
                }

                // Fixed Glowing Center Needle
                drawLine(
                    color = tokens.accent,
                    start = Offset(centerX, 2.dp.toPx()),
                    end = Offset(centerX, baselineY + 2.dp.toPx()),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Smooth AMOLED edge fade masks
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(42.dp)
                    .height(82.dp)
                    .background(
                        Brush.horizontalGradient(listOf(Color(0xFF0B0B0F), Color.Transparent))
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(42.dp)
                    .height(82.dp)
                    .background(
                        Brush.horizontalGradient(listOf(Color.Transparent, Color(0xFF0B0B0F)))
                    )
            )
        }

        // Quick-Jump Preset Pills gliding the iOS dial with spring physics
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            presets.forEach { presetMin ->
                val selected = currentSnapped == presetMin
                LiquidGlassPill(
                    onClick = {
                        if (enabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            lastHapticMin = presetMin
                            onMinutesChange(presetMin)
                            scope.launch {
                                scrollMinutes.animateTo(
                                    targetValue = presetMin.toFloat(),
                                    animationSpec = FolioSprings.iosFluid(tokens.animSpeed)
                                )
                            }
                        }
                    },
                    accentFill = selected,
                    minHeight = 32.dp,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("focus_preset_${presetMin}m")
                ) {
                    Text(
                        text = "${presetMin}m",
                        color = if (selected) tokens.onAccent else tokens.textSecondary,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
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
        targetValue = if (holdProgress.value > 0.02f) 0.91f else 1f,
        animationSpec = FolioSprings.iosBouncy(tokens.animSpeed),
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
                                animationSpec = tween(durationMillis = 850, easing = LinearEasing)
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
