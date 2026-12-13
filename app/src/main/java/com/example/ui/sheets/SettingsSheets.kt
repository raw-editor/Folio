package com.example.ui.sheets

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AiThemePreset
import com.example.data.model.FolioAssets
import com.example.data.model.FolioSettings
import com.example.ui.AiThemeGenState
import com.example.ui.components.LiquidGlassPill
import com.example.ui.screens.ProfileAvatarCircle
import com.example.ui.theme.FolioDanger
import com.example.ui.theme.FolioDangerBg
import com.example.ui.theme.LocalFolioTokens
import com.example.ui.theme.parseHexColor
import com.example.ui.theme.resolveFolioFontFamily
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditProfileSheet(
    settings: FolioSettings,
    onDismiss: () -> Unit,
    onImportAvatar: suspend (Uri) -> String?,
    onSave: (username: String, avatar: String, customAvatarPath: String?) -> Unit
) {
    val tokens = LocalFolioTokens.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var username by remember { mutableStateOf(settings.username) }
    var selectedAvatar by remember { mutableStateOf(settings.avatar) }
    var customPath by remember { mutableStateOf(settings.customAvatarPath) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val path = onImportAvatar(uri)
                if (path != null) {
                    customPath = path
                }
            }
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Edit Profile",
                style = MaterialTheme.typography.headlineMedium,
                color = tokens.textPrimary,
                modifier = Modifier.fillMaxWidth()
            )

            // Large Circular Avatar with Camera Badge
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .clickable {
                        galleryLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                    .testTag("profile_avatar_picker"),
                contentAlignment = Alignment.Center
            ) {
                ProfileAvatarCircle(
                    avatar = selectedAvatar,
                    customAvatarPath = customPath,
                    size = 92.dp
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(tokens.accent)
                        .border(2.dp, Color(0xFF0C0C0F), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.CameraAlt,
                        contentDescription = stringResource(R.string.action_upload_gallery),
                        tint = tokens.onAccent,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            LiquidGlassPill(
                onClick = {
                    galleryLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                minHeight = 42.dp,
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 9.dp),
                modifier = Modifier.testTag("profile_upload_gallery_btn")
            ) {
                Text(
                    text = stringResource(R.string.action_upload_gallery),
                    color = tokens.accent,
                    style = MaterialTheme.typography.labelLarge
                )
            }

            // 6 Preset Avatars
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                FolioAssets.presetAvatars.forEach { preset ->
                    val active = customPath == null && selectedAvatar == preset
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(if (active) tokens.accent.copy(alpha = 0.22f) else tokens.glassFill)
                            .border(
                                width = if (active) 2.dp else 1.dp,
                                color = if (active) tokens.accent else tokens.glassBorder,
                                shape = CircleShape
                            )
                            .clickable {
                                selectedAvatar = preset
                                customPath = null
                            }
                            .testTag("profile_preset_$preset"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (preset.startsWith("cover:")) {
                            val cover = FolioAssets.coverById(preset.removePrefix("cover:"))
                            Image(
                                painter = painterResource(id = cover.drawableRes),
                                contentDescription = cover.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().clip(CircleShape)
                            )
                        } else {
                            Text(text = preset, fontSize = 22.sp)
                        }
                    }
                }
            }

            // Username Pill Input
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(tokens.glassFill)
                    .border(1.dp, tokens.glassBorder, CircleShape)
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                BasicTextField(
                    value = username,
                    onValueChange = { username = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.titleMedium.copy(color = tokens.textPrimary),
                    cursorBrush = SolidColor(tokens.accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_username_input")
                )
            }

            LiquidGlassPill(
                onClick = { onSave(username, selectedAvatar, customPath) },
                accentFill = true,
                minHeight = 50.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_save_btn")
            ) {
                Text(
                    text = "Save Profile",
                    color = tokens.onAccent,
                    style = MaterialTheme.typography.labelLarge
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomNotificationSheet(
    settings: FolioSettings,
    onDismiss: () -> Unit,
    onDisable: () -> Unit,
    onEnableAndSchedule: (hour: Int, min: Int, amPm: String, title: String, msg: String) -> Unit
) {
    val tokens = LocalFolioTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var hour by remember { mutableIntStateOf(settings.notifHour.coerceIn(1, 12)) }
    var minute by remember { mutableIntStateOf(settings.notifMin.coerceIn(0, 59)) }
    var amPm by remember { mutableStateOf(settings.notifAmPm) }
    var title by remember { mutableStateOf(settings.notifTitle) }
    var message by remember { mutableStateOf(settings.notifMsg) }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        onEnableAndSchedule(hour, minute, amPm, title, message)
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.setting_custom_notification),
                style = MaterialTheme.typography.headlineMedium,
                color = tokens.textPrimary,
                modifier = Modifier.fillMaxWidth()
            )

            // Live Compose Canvas Analog Clock + Digital Readout
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(tokens.glassFill)
                    .border(1.dp, tokens.glassBorder, RoundedCornerShape(26.dp))
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                LiveAnalogClock(
                    hour12 = hour,
                    minute = minute,
                    modifier = Modifier.size(86.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = String.format(Locale.US, "%d:%02d %s", hour, minute, amPm),
                        style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum"),
                        color = tokens.accent
                    )
                    Text(
                        text = if (settings.notifEnabled) "Daily reminder active" else "Daily reminder off",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textTertiary
                    )
                }
            }

            // 3-Column Scrollable iOS Drum Wheel Picker
            IosDrumTimePicker(
                hour = hour,
                minute = minute,
                amPm = amPm,
                onHourChanged = { hour = it },
                onMinuteChanged = { minute = it },
                onAmPmChanged = { amPm = it }
            )

            // Title Pill Input
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(tokens.glassFill)
                    .border(1.dp, tokens.glassBorder, CircleShape)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                BasicTextField(
                    value = title,
                    onValueChange = { title = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.titleMedium.copy(color = tokens.textPrimary),
                    cursorBrush = SolidColor(tokens.accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("notif_title_input"),
                    decorationBox = { inner ->
                        if (title.isEmpty()) Text("Notification title", color = tokens.textTertiary)
                        inner()
                    }
                )
            }

            // Message Pill Input
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(tokens.glassFill)
                    .border(1.dp, tokens.glassBorder, CircleShape)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                BasicTextField(
                    value = message,
                    onValueChange = { message = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = tokens.textPrimary),
                    cursorBrush = SolidColor(tokens.accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("notif_msg_input"),
                    decorationBox = { inner ->
                        if (message.isEmpty()) Text("Notification message", color = tokens.textTertiary)
                        inner()
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LiquidGlassPill(
                    onClick = onDisable,
                    minHeight = 48.dp,
                    modifier = Modifier
                        .weight(0.9f)
                        .testTag("notif_turn_off_btn")
                ) {
                    Text(
                        text = stringResource(R.string.action_turn_off),
                        color = tokens.textSecondary,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                LiquidGlassPill(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onEnableAndSchedule(hour, minute, amPm, title, message)
                        }
                    },
                    accentFill = true,
                    minHeight = 48.dp,
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("notif_schedule_btn")
                ) {
                    Text(
                        text = stringResource(R.string.action_enable_schedule),
                        color = tokens.onAccent,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun LiveAnalogClock(
    hour12: Int,
    minute: Int,
    modifier: Modifier = Modifier
) {
    val tokens = LocalFolioTokens.current
    val targetMinAngle = minute * 6f
    val targetHourAngle = ((hour12 % 12) + minute / 60f) * 30f

    val animMin by animateFloatAsState(
        targetValue = targetMinAngle,
        animationSpec = spring(stiffness = 320f, dampingRatio = 0.78f),
        label = "clock_min_hand"
    )
    val animHour by animateFloatAsState(
        targetValue = targetHourAngle,
        animationSpec = spring(stiffness = 320f, dampingRatio = 0.78f),
        label = "clock_hour_hand"
    )

    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.minDimension / 2f - 3.dp.toPx()

        drawCircle(
            color = Color(0xFF16161B),
            radius = r,
            center = Offset(cx, cy)
        )
        drawCircle(
            color = tokens.accent.copy(alpha = 0.35f),
            radius = r,
            center = Offset(cx, cy),
            style = Stroke(width = 1.5.dp.toPx())
        )

        // 12 dial hour ticks
        for (i in 0 until 12) {
            val angleRad = (i * 30.0 - 90.0) * PI / 180.0
            val outer = r - 4.dp.toPx()
            val inner = if (i % 3 == 0) r - 10.dp.toPx() else r - 7.dp.toPx()
            drawLine(
                color = if (i % 3 == 0) tokens.accent else Color.White.copy(alpha = 0.32f),
                start = Offset(cx + (inner * cos(angleRad)).toFloat(), cy + (inner * sin(angleRad)).toFloat()),
                end = Offset(cx + (outer * cos(angleRad)).toFloat(), cy + (outer * sin(angleRad)).toFloat()),
                strokeWidth = if (i % 3 == 0) 2.dp.toPx() else 1.2.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // Hour hand
        val hRad = (animHour - 90f) * PI / 180.0
        drawLine(
            color = Color.White,
            start = Offset(cx, cy),
            end = Offset(cx + (r * 0.48f * cos(hRad)).toFloat(), cy + (r * 0.48f * sin(hRad)).toFloat()),
            strokeWidth = 3.2.dp.toPx(),
            cap = StrokeCap.Round
        )

        // Minute hand
        val mRad = (animMin - 90f) * PI / 180.0
        drawLine(
            color = tokens.accent,
            start = Offset(cx, cy),
            end = Offset(cx + (r * 0.72f * cos(mRad)).toFloat(), cy + (r * 0.72f * sin(mRad)).toFloat()),
            strokeWidth = 2.2.dp.toPx(),
            cap = StrokeCap.Round
        )

        drawCircle(color = tokens.accent, radius = 3.5.dp.toPx(), center = Offset(cx, cy))
    }
}

@Composable
private fun IosDrumTimePicker(
    hour: Int,
    minute: Int,
    amPm: String,
    onHourChanged: (Int) -> Unit,
    onMinuteChanged: (Int) -> Unit,
    onAmPmChanged: (String) -> Unit
) {
    val tokens = LocalFolioTokens.current
    val hours = remember { (1..12).map { it.toString() } }
    val minutes = remember { (0..59).map { String.format(Locale.US, "%02d", it) } }
    val periods = remember { listOf("AM", "PM") }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xFF09090C))
            .border(1.dp, tokens.glassBorder, RoundedCornerShape(24.dp)),
        contentAlignment = Alignment.Center
    ) {
        // Center selection highlight pill
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .height(44.dp)
                .clip(CircleShape)
                .background(tokens.accent.copy(alpha = 0.14f))
                .border(1.dp, tokens.accent.copy(alpha = 0.35f), CircleShape)
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DrumWheelColumn(
                items = hours,
                initialIndex = (hour - 1).coerceIn(0, 11),
                onIndexChanged = { onHourChanged(it + 1) },
                modifier = Modifier.weight(1f)
            )
            DrumWheelColumn(
                items = minutes,
                initialIndex = minute.coerceIn(0, 59),
                onIndexChanged = { onMinuteChanged(it) },
                modifier = Modifier.weight(1f)
            )
            DrumWheelColumn(
                items = periods,
                initialIndex = if (amPm == "AM") 0 else 1,
                onIndexChanged = { onAmPmChanged(periods[it]) },
                modifier = Modifier.weight(1f)
            )
        }

        // Top & bottom fade masks
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(42.dp)
                .background(
                    Brush.verticalGradient(listOf(Color(0xFF09090C), Color.Transparent))
                )
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(42.dp)
                .background(
                    Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF09090C)))
                )
        )
    }
}

@Composable
private fun DrumWheelColumn(
    items: List<String>,
    initialIndex: Int,
    onIndexChanged: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalFolioTokens.current
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val snapBehavior = rememberSnapFlingBehavior(lazyListState = listState)

    val centerIndex by remember {
        derivedStateOf {
            val layout = listState.layoutInfo
            val centerY = layout.viewportStartOffset + layout.viewportSize.height / 2
            val closest = layout.visibleItemsInfo.minByOrNull { item ->
                kotlin.math.abs((item.offset + item.size / 2) - centerY)
            }
            (closest?.index ?: initialIndex).coerceIn(0, items.lastIndex)
        }
    }

    LaunchedEffect(centerIndex) {
        onIndexChanged(centerIndex)
    }

    LazyColumn(
        state = listState,
        flingBehavior = snapBehavior,
        contentPadding = PaddingValues(vertical = 53.dp),
        modifier = modifier.height(150.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        items(items.size) { idx ->
            val selected = idx == centerIndex
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = items[idx],
                    color = if (selected) tokens.textPrimary else tokens.textTertiary,
                    fontSize = if (selected) 20.sp else 16.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppFontSheet(
    settings: FolioSettings,
    onDismiss: () -> Unit,
    onSelectPreset: (key: String, label: String) -> Unit,
    onImportFont: (Uri) -> Unit
) {
    val tokens = LocalFolioTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val fontPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportFont(uri)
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.setting_app_font),
                style = MaterialTheme.typography.headlineMedium,
                color = tokens.textPrimary
            )

            // Live Preview Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(tokens.glassFill)
                    .border(1.dp, tokens.glassBorder, RoundedCornerShape(24.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Aa",
                    fontFamily = tokens.fontFamily,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = tokens.accent
                )
                Text(
                    text = "Capture your best ideas",
                    fontFamily = tokens.fontFamily,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary
                )
                Text(
                    text = "Offline notes, your way — 1234",
                    fontFamily = tokens.fontFamily,
                    fontSize = 13.5.sp,
                    color = tokens.textSecondary
                )
            }

            // 4 Built-In Font Presets
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FolioAssets.fontPresets.forEach { preset ->
                    val active = settings.fontKey == preset.key
                    val previewFamily = remember(preset.key) { resolveFolioFontFamily(preset.key, null) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(if (active) tokens.accent else tokens.glassFill)
                            .border(1.dp, if (active) tokens.accent else tokens.glassBorder, CircleShape)
                            .clickable { onSelectPreset(preset.key, preset.label) }
                            .padding(horizontal = 18.dp, vertical = 13.dp)
                            .testTag("font_preset_${preset.key}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = preset.label,
                                fontFamily = previewFamily,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (active) tokens.onAccent else tokens.textPrimary
                            )
                            Text(
                                text = preset.subtitle,
                                fontSize = 12.sp,
                                color = if (active) tokens.onAccent.copy(alpha = 0.72f) else tokens.textTertiary
                            )
                        }
                        if (active) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = "Selected font",
                                tint = tokens.onAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Custom .ttf / .otf Import Pill
            LiquidGlassPill(
                onClick = {
                    fontPicker.launch(arrayOf("font/*", "application/x-font-ttf", "application/octet-stream", "*/*"))
                },
                minHeight = 50.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("font_import_custom_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.UploadFile,
                    contentDescription = null,
                    tint = tokens.accent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.action_upload_font),
                    color = tokens.textPrimary,
                    style = MaterialTheme.typography.labelLarge
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiThemeSheet(
    settings: FolioSettings,
    genState: AiThemeGenState,
    onDismiss: () -> Unit,
    onSelectPreset: (AiThemePreset) -> Unit,
    onGenerateWithGemini: (moodPrompt: String, imageUri: Uri?) -> Unit,
    onApplyJson: (String) -> Boolean,
    onResetDefault: () -> Unit,
    onOpenApiSettings: () -> Unit,
    onPromptCopied: () -> Unit
) {
    val tokens = LocalFolioTokens.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var moodInput by remember { mutableStateOf("") }
    var jsonInput by remember { mutableStateOf("") }
    val isGenerating = genState is AiThemeGenState.Loading

    val photoThemePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null && !isGenerating) {
            onGenerateWithGemini(moodInput.trim(), uri)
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.setting_ai_theme),
                style = MaterialTheme.typography.headlineMedium,
                color = tokens.textPrimary
            )

            // Instant Gemini Palette Generator (Photo or Mood Prompt)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF141419))
                    .border(1.dp, tokens.accent.copy(alpha = 0.35f), RoundedCornerShape(22.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = tokens.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "GENERATE LIVE WITH GEMINI",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.accent
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(tokens.glassFill)
                        .border(1.dp, tokens.glassBorder, CircleShape)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    BasicTextField(
                        value = moodInput,
                        onValueChange = { moodInput = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = tokens.textPrimary),
                        cursorBrush = SolidColor(tokens.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gemini_theme_mood_input"),
                        decorationBox = { inner ->
                            if (moodInput.isEmpty()) {
                                Text(
                                    text = "Describe a mood (e.g. Kyoto moss dusk)…",
                                    color = tokens.textTertiary,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            inner()
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LiquidGlassPill(
                        onClick = {
                            if (!isGenerating) {
                                photoThemePicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        },
                        minHeight = 44.dp,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("gemini_theme_photo_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PhotoLibrary,
                            contentDescription = "Generate theme from photo",
                            tint = tokens.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("From Photo", color = tokens.textPrimary, style = MaterialTheme.typography.labelMedium)
                    }

                    LiquidGlassPill(
                        onClick = {
                            if (!isGenerating) {
                                val prompt = moodInput.trim().ifBlank { "Warm luxury editorial midnight palette" }
                                onGenerateWithGemini(prompt, null)
                            }
                        },
                        accentFill = true,
                        minHeight = 44.dp,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("gemini_theme_generate_btn")
                    ) {
                        if (isGenerating) {
                            CircularProgressIndicator(
                                color = tokens.onAccent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Generating…", color = tokens.onAccent, style = MaterialTheme.typography.labelMedium)
                        } else {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = tokens.onAccent,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Generate", color = tokens.onAccent, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                if (genState is AiThemeGenState.Error) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(FolioDangerBg)
                            .border(1.dp, FolioDanger.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = genState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = FolioDanger
                        )
                        LiquidGlassPill(
                            onClick = onOpenApiSettings,
                            accentFill = true,
                            minHeight = 34.dp,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp),
                            modifier = Modifier.testTag("theme_replace_api_btn")
                        ) {
                            Text("Replace API Key", color = tokens.onAccent, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            // 4 Preset Swatches
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FolioAssets.aiThemePresets.forEach { preset ->
                    val swatch = remember(preset.accentHex) { parseHexColor(preset.accentHex, tokens.accent) }
                    val active = settings.themeAccentHex.equals(preset.accentHex, ignoreCase = true)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (active) swatch.copy(alpha = 0.16f) else tokens.glassFill)
                            .border(
                                width = if (active) 1.5.dp else 1.dp,
                                color = if (active) swatch else tokens.glassBorder,
                                shape = RoundedCornerShape(20.dp)
                            )
                            .clickable { onSelectPreset(preset) }
                            .padding(vertical = 12.dp, horizontal = 6.dp)
                            .testTag("theme_preset_${preset.id}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(swatch)
                        )
                        Text(
                            text = preset.name.substringBefore(" "),
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.textPrimary,
                            maxLines = 1
                        )
                    }
                }
            }

            // Copyable Prompt Box
            Text(
                text = "STEP 1 — COPY PROMPT",
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textTertiary
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF141419))
                    .border(1.dp, tokens.glassBorder, RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = FolioAssets.AI_THEME_PROMPT,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                    color = tokens.textSecondary
                )
                LiquidGlassPill(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("FOLIO Theme Prompt", FolioAssets.AI_THEME_PROMPT))
                        onPromptCopied()
                    },
                    minHeight = 40.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("theme_copy_prompt_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = null,
                        tint = tokens.accent,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_copy_prompt),
                        color = tokens.textPrimary,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            // JSON Input & Apply
            Text(
                text = "STEP 2 — PASTE JSON PALETTE",
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textTertiary
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 84.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(tokens.glassFill)
                    .border(1.dp, tokens.glassBorder, RoundedCornerShape(20.dp))
                    .padding(14.dp)
            ) {
                BasicTextField(
                    value = jsonInput,
                    onValueChange = { jsonInput = it },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = tokens.textPrimary),
                    cursorBrush = SolidColor(tokens.accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .testTag("theme_json_input"),
                    decorationBox = { inner ->
                        if (jsonInput.isEmpty()) {
                            Text(
                                text = "{\"name\":\"Ember\",\"accent\":\"#FFBA3B\",\"bg\":\"#000000\"}",
                                color = tokens.textTertiary,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        inner()
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LiquidGlassPill(
                    onClick = onResetDefault,
                    minHeight = 48.dp,
                    modifier = Modifier
                        .weight(0.75f)
                        .testTag("theme_reset_btn")
                ) {
                    Text(
                        text = stringResource(R.string.action_reset),
                        color = tokens.textSecondary,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                LiquidGlassPill(
                    onClick = { onApplyJson(jsonInput) },
                    accentFill = true,
                    minHeight = 48.dp,
                    modifier = Modifier
                        .weight(1.45f)
                        .testTag("theme_apply_json_btn")
                ) {
                    Text(
                        text = stringResource(R.string.action_apply_json_theme),
                        color = tokens.onAccent,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
