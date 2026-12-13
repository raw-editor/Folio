package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.model.FolioAssets
import com.example.data.model.FolioSettings
import com.example.data.model.SortOrder
import com.example.ui.components.AmbientHeaderGlow
import com.example.ui.components.LiquidGlassPill
import com.example.ui.theme.LocalFolioTokens
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: FolioSettings,
    glowColor: Color,
    accountEmail: String?,
    onSignOut: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenNotification: () -> Unit,
    onOpenFont: () -> Unit,
    onOpenAiTheme: () -> Unit,
    onOpenAiApi: () -> Unit,
    onAnimSpeedChange: (Float) -> Unit,
    onNoteSpacingChange: (Int) -> Unit,
    onCardRoundnessChange: (Int) -> Unit,
    onSortOrderChange: (SortOrder) -> Unit,
    onResetDemoNotes: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalFolioTokens.current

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.title_settings),
                style = MaterialTheme.typography.displayMedium,
                color = tokens.textPrimary
            )

            // Profile Row Card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 76.dp)
                    .clip(RoundedCornerShape(tokens.cardRoundness))
                    .background(tokens.glassFill)
                    .border(1.dp, tokens.glassBorder, RoundedCornerShape(tokens.cardRoundness))
                    .clickable(onClick = onOpenProfile)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .testTag("settings_profile_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ProfileAvatarCircle(
                    avatar = settings.avatar,
                    customAvatarPath = settings.customAvatarPath,
                    size = 52.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = settings.username,
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = "Edit profile & avatar",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textTertiary
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Edit profile",
                    tint = tokens.textTertiary
                )
            }

            // Firebase Cloud Sync & Google Account Card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(tokens.cardRoundness))
                    .background(tokens.glassFill)
                    .border(1.dp, tokens.accent.copy(alpha = 0.28f), RoundedCornerShape(tokens.cardRoundness))
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .testTag("settings_cloud_account_card"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(tokens.accent.copy(alpha = 0.16f))
                        .border(1.dp, tokens.accent.copy(alpha = 0.4f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.CloudDone,
                        contentDescription = "Cloud sync active",
                        tint = tokens.accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Cloud Sync Active",
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = accountEmail ?: "Signed in with Google",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textTertiary,
                        maxLines = 1
                    )
                }
                LiquidGlassPill(
                    onClick = onSignOut,
                    minHeight = 40.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("settings_sign_out_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = "Sign out",
                        tint = tokens.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Sign Out",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textPrimary
                    )
                }
            }

            // Customization Group Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(tokens.cardRoundness))
                    .background(tokens.glassFill)
                    .border(1.dp, tokens.glassBorder, RoundedCornerShape(tokens.cardRoundness))
            ) {
                SettingsActionRow(
                    icon = Icons.Filled.Notifications,
                    title = stringResource(R.string.setting_custom_notification),
                    trailingLabel = if (settings.notifEnabled) settings.formattedNotifTime else "Off",
                    highlightTrailing = settings.notifEnabled,
                    testTag = "settings_notification_row",
                    onClick = onOpenNotification
                )
                HorizontalDivider(color = tokens.glassBorderSubtle, modifier = Modifier.padding(horizontal = 16.dp))
                SettingsActionRow(
                    icon = Icons.Filled.TextFields,
                    title = stringResource(R.string.setting_app_font),
                    trailingLabel = settings.fontLabel,
                    testTag = "settings_font_row",
                    onClick = onOpenFont
                )
                HorizontalDivider(color = tokens.glassBorderSubtle, modifier = Modifier.padding(horizontal = 16.dp))
                SettingsActionRow(
                    icon = Icons.Filled.Palette,
                    title = stringResource(R.string.setting_ai_theme),
                    trailingLabel = settings.themeName,
                    swatchColor = tokens.accent,
                    testTag = "settings_ai_theme_row",
                    onClick = onOpenAiTheme
                )
                HorizontalDivider(color = tokens.glassBorderSubtle, modifier = Modifier.padding(horizontal = 16.dp))
                SettingsActionRow(
                    icon = Icons.Filled.Key,
                    title = "AI API & Quota",
                    trailingLabel = if (settings.isUsingCustomApiKey) "Custom Key" else "Built-in AI",
                    highlightTrailing = settings.isUsingCustomApiKey,
                    testTag = "settings_ai_api_row",
                    onClick = onOpenAiApi
                )
            }

            // Preferences Card with live sliders & Sort segmented pill
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(tokens.cardRoundness))
                    .background(tokens.glassFill)
                    .border(1.dp, tokens.glassBorder, RoundedCornerShape(tokens.cardRoundness))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = stringResource(R.string.section_preferences).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textTertiary
                )

                PreferenceSliderRow(
                    label = stringResource(R.string.pref_animation_speed),
                    valueLabel = String.format(Locale.US, "%.1fx", settings.animSpeed),
                    value = settings.animSpeed,
                    range = 0.5f..2.0f,
                    onValueChange = { onAnimSpeedChange((it * 10f).roundToInt() / 10f) },
                    testTag = "slider_anim_speed"
                )

                PreferenceSliderRow(
                    label = stringResource(R.string.pref_note_spacing),
                    valueLabel = "${settings.noteSpacing}px",
                    value = settings.noteSpacing.toFloat(),
                    range = 0f..24f,
                    onValueChange = { onNoteSpacingChange(it.roundToInt()) },
                    testTag = "slider_note_spacing"
                )

                PreferenceSliderRow(
                    label = stringResource(R.string.pref_card_roundness),
                    valueLabel = "${settings.cardRoundness}dp",
                    value = settings.cardRoundness.toFloat(),
                    range = 10f..36f,
                    onValueChange = { onCardRoundnessChange(it.roundToInt()) },
                    testTag = "slider_card_roundness"
                )

                HorizontalDivider(color = tokens.glassBorderSubtle)

                // Sort Notes segmented pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.pref_sort_notes),
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.textPrimary
                    )
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                            .border(1.dp, tokens.glassBorder, CircleShape)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        LiquidGlassPill(
                            onClick = { onSortOrderChange(SortOrder.NEWEST) },
                            accentFill = settings.sortOrder == SortOrder.NEWEST,
                            containerColor = if (settings.sortOrder == SortOrder.NEWEST) tokens.accent else Color.Transparent,
                            borderColor = Color.Transparent,
                            minHeight = 34.dp,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("sort_newest_pill")
                        ) {
                            Text(
                                text = stringResource(R.string.sort_newest),
                                color = if (settings.sortOrder == SortOrder.NEWEST) tokens.onAccent else tokens.textSecondary,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        LiquidGlassPill(
                            onClick = { onSortOrderChange(SortOrder.AZ) },
                            accentFill = settings.sortOrder == SortOrder.AZ,
                            containerColor = if (settings.sortOrder == SortOrder.AZ) tokens.accent else Color.Transparent,
                            borderColor = Color.Transparent,
                            minHeight = 34.dp,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("sort_az_pill")
                        ) {
                            Text(
                                text = stringResource(R.string.sort_az),
                                color = if (settings.sortOrder == SortOrder.AZ) tokens.onAccent else tokens.textSecondary,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }

            // Reset Demo Notes Pill
            LiquidGlassPill(
                onClick = onResetDemoNotes,
                minHeight = 52.dp,
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_reset_demo_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.Restore,
                    contentDescription = null,
                    tint = tokens.accent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.action_reset_demo_notes),
                    color = tokens.textPrimary,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
fun ProfileAvatarCircle(
    avatar: String,
    customAvatarPath: String?,
    size: Dp,
    modifier: Modifier = Modifier
) {
    val tokens = LocalFolioTokens.current
    val customFile = remember(customAvatarPath) {
        customAvatarPath?.let { File(it) }?.takeIf { it.exists() }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(tokens.glassFillStrong)
            .border(1.5.dp, tokens.accent.copy(alpha = 0.45f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        when {
            customFile != null -> {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(customFile)
                        .crossfade(true)
                        .build(),
                    contentDescription = "User avatar",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            avatar.startsWith("cover:") -> {
                val coverId = avatar.removePrefix("cover:")
                val cover = FolioAssets.coverById(coverId)
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(cover.drawableRes)
                        .size(160, 160)
                        .allowRgb565(true)
                        .crossfade(true)
                        .build(),
                    contentDescription = cover.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                Text(
                    text = avatar.ifBlank { "🦊" },
                    fontSize = (size.value * 0.48f).sp
                )
            }
        }
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    trailingLabel: String,
    testTag: String,
    onClick: () -> Unit,
    highlightTrailing: Boolean = false,
    swatchColor: Color? = null
) {
    val tokens = LocalFolioTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 60.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(tokens.glassFillStrong),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tokens.accent,
                modifier = Modifier.size(18.dp)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = tokens.textPrimary,
            modifier = Modifier.weight(1f)
        )
        if (swatchColor != null) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(swatchColor)
                    .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
            )
        }
        Text(
            text = trailingLabel,
            style = MaterialTheme.typography.labelLarge,
            color = if (highlightTrailing) tokens.accent else tokens.textTertiary
        )
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = tokens.textTertiary,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun PreferenceSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    testTag: String
) {
    val tokens = LocalFolioTokens.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = tokens.textPrimary
            )
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = tokens.accent
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = tokens.accent,
                activeTrackColor = tokens.accent,
                inactiveTrackColor = tokens.glassFillStrong
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}
