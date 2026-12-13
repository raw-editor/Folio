package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.example.R
import com.example.data.model.DockTab
import com.example.data.model.FolioAssets
import com.example.data.model.NoteEntity
import com.example.ui.theme.LocalFolioTokens
import java.io.File

/**
 * Low-overhead GPU ambient header glow drawn in the draw phase without triggering layout/recomposition.
 */
@Composable
fun AmbientHeaderGlow(
    glowColor: Color,
    modifier: Modifier = Modifier,
    height: Dp = 240.dp
) {
    val tokens = LocalFolioTokens.current
    val animatedColor by animateColorAsState(
        targetValue = glowColor,
        animationSpec = tween(durationMillis = tokens.durationMs(460)),
        label = "ambient_glow_color"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .drawBehind {
                val radius = (size.width * 0.88f).coerceAtLeast(1f)
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            animatedColor.copy(alpha = 0.50f),
                            animatedColor.copy(alpha = 0.16f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.5f, 0f),
                        radius = radius
                    )
                )
            }
    )
}

/**
 * Memory-optimized image loader using RGB_565 + bounded decoding size for lag-free scrolling on low-RAM Android 9+ devices.
 */
@Composable
fun NoteCoverImage(
    note: NoteEntity,
    contentDescription: String,
    modifier: Modifier = Modifier,
    targetWidthPx: Int = 820,
    targetHeightPx: Int = 1080
) {
    val context = LocalContext.current
    val customPath = note.customCoverPath
    val dataSource: Any = remember(customPath, note.coverId) {
        val f = customPath?.let { File(it) }?.takeIf { it.exists() }
        f ?: FolioAssets.coverById(note.coverId).drawableRes
    }

    val request = remember(dataSource, targetWidthPx, targetHeightPx) {
        ImageRequest.Builder(context)
            .data(dataSource)
            .size(targetWidthPx, targetHeightPx)
            .scale(Scale.FILL)
            .allowRgb565(true)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .crossfade(220)
            .build()
    }

    AsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = modifier
    )
}

@Composable
fun LiquidGlassPill(
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    accentFill: Boolean = false,
    containerColor: Color? = null,
    borderColor: Color? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
    minHeight: Dp = 36.dp,
    content: @Composable RowScope.() -> Unit
) {
    val tokens = LocalFolioTokens.current
    val bg = containerColor ?: when {
        accentFill || selected -> tokens.accent
        else -> tokens.glassFill
    }
    val stroke = borderColor ?: when {
        accentFill || selected -> tokens.accent.copy(alpha = 0.6f)
        else -> tokens.glassBorder
    }

    val interactiveModifier = if (onClick != null) {
        Modifier
            .iosSpringPress(pressedScale = 0.94f)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true, color = Color.White),
                role = Role.Button,
                onClick = onClick
            )
    } else {
        Modifier
    }

    Row(
        modifier = modifier
            .defaultMinSize(minHeight = minHeight)
            .clip(CircleShape)
            .background(bg)
            .border(BorderStroke(1.dp, stroke), CircleShape)
            .then(interactiveModifier)
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        content = content
    )
}

@Composable
fun FloatingLiquidGlassDock(
    activeTab: DockTab,
    isSearchOpen: Boolean,
    visible: Boolean,
    onSelectTab: (DockTab) -> Unit,
    onNewNoteClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalFolioTokens.current
    val visualIndex = if (isSearchOpen) DockTab.SEARCH.index else activeTab.index

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            initialOffsetY = { it },
            animationSpec = FolioSprings.iosFluid(tokens.animSpeed)
        ) + fadeIn(tween(tokens.durationMs(220))),
        exit = slideOutVertically(
            targetOffsetY = { it },
            animationSpec = tween(tokens.durationMs(200))
        ) + fadeOut(tween(tokens.durationMs(180))),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 4-Column Frosted Dark Glass Capsule
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .height(64.dp)
                    .shadow(14.dp, CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
                    .clip(CircleShape)
                    .background(Color(0xEB111115))
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.24f),
                                Color.White.copy(alpha = 0.08f)
                            )
                        ),
                        shape = CircleShape
                    )
                    .padding(5.dp)
            ) {
                val columnWidth = maxWidth / 4f
                val gliderOffset by animateDpAsState(
                    targetValue = columnWidth * visualIndex,
                    animationSpec = FolioSprings.iosSnappy(tokens.animSpeed),
                    label = "dock_glider_offset"
                )

                // Sliding Warm Cream Glider Pill
                Box(
                    modifier = Modifier
                        .offset(x = gliderOffset)
                        .width(columnWidth)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(tokens.accent)
                )

                Row(modifier = Modifier.fillMaxSize()) {
                    DockTabItem(
                        label = stringResource(R.string.nav_home),
                        selected = visualIndex == DockTab.HOME.index,
                        selectedIcon = Icons.Filled.Home,
                        unselectedIcon = Icons.Outlined.Home,
                        testTag = "dock_tab_home",
                        onClick = { onSelectTab(DockTab.HOME) },
                        modifier = Modifier.weight(1f)
                    )
                    DockTabItem(
                        label = stringResource(R.string.nav_search),
                        selected = visualIndex == DockTab.SEARCH.index,
                        selectedIcon = Icons.Filled.Search,
                        unselectedIcon = Icons.Outlined.Search,
                        testTag = "dock_tab_search",
                        onClick = { onSelectTab(DockTab.SEARCH) },
                        modifier = Modifier.weight(1f)
                    )
                    DockTabItem(
                        label = stringResource(R.string.nav_focus),
                        selected = visualIndex == DockTab.FOCUS.index,
                        selectedIcon = Icons.Filled.Timer,
                        unselectedIcon = Icons.Outlined.Timer,
                        testTag = "dock_tab_focus",
                        onClick = { onSelectTab(DockTab.FOCUS) },
                        modifier = Modifier.weight(1f)
                    )
                    DockTabItem(
                        label = stringResource(R.string.nav_settings),
                        selected = visualIndex == DockTab.SETTINGS.index,
                        selectedIcon = Icons.Filled.Settings,
                        unselectedIcon = Icons.Outlined.Settings,
                        testTag = "dock_tab_settings",
                        onClick = { onSelectTab(DockTab.SETTINGS) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Detached 58dp Circular Warm Cream '+' Button with iOS spring press
            Surface(
                onClick = onNewNoteClick,
                shape = CircleShape,
                color = tokens.accent,
                contentColor = tokens.onAccent,
                shadowElevation = 10.dp,
                modifier = Modifier
                    .size(58.dp)
                    .iosSpringPress(pressedScale = 0.89f)
                    .testTag("dock_new_note_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = stringResource(R.string.action_new_note),
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DockTabItem(
    label: String,
    selected: Boolean,
    selectedIcon: ImageVector,
    unselectedIcon: ImageVector,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalFolioTokens.current
    val contentColor by animateColorAsState(
        targetValue = if (selected) tokens.onAccent else tokens.textSecondary,
        animationSpec = tween(160),
        label = "dock_item_color"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.10f else 1.0f,
        animationSpec = FolioSprings.iosBouncy(tokens.animSpeed),
        label = "dock_icon_scale"
    )

    Column(
        modifier = modifier
            .fillMaxHeight()
            .clip(CircleShape)
            .iosSpringPress(pressedScale = 0.92f)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = if (selected) selectedIcon else unselectedIcon,
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier
                .size(20.dp)
                .graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                }
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = contentColor,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun DynamicIslandToast(
    message: String?,
    modifier: Modifier = Modifier
) {
    val tokens = LocalFolioTokens.current
    AnimatedVisibility(
        visible = message != null,
        enter = slideInVertically(
            initialOffsetY = { -it },
            animationSpec = FolioSprings.iosBouncy(tokens.animSpeed)
        ) + fadeIn(tween(180)),
        exit = slideOutVertically(
            targetOffsetY = { -it },
            animationSpec = tween(180)
        ) + fadeOut(tween(160)),
        modifier = modifier
            .statusBarsPadding()
            .padding(top = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .shadow(12.dp, CircleShape)
                .clip(CircleShape)
                .background(Color(0xF2141418))
                .border(1.dp, tokens.accent.copy(alpha = 0.35f), CircleShape)
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(tokens.accent)
            )
            Text(
                text = message.orEmpty(),
                color = tokens.textPrimary,
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}
