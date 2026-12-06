package com.example.ui.components

import android.net.Uri
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.local.MangaTitleWithChapters
import com.example.data.model.LibraryViewStyle
import com.example.ui.theme.LocalRetroPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun CrtOverlay(
    scanlinesEnabled: Boolean,
    vignetteEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    if (!scanlinesEnabled && !vignetteEnabled) return

    Canvas(modifier = modifier.fillMaxSize()) {
        if (scanlinesEnabled) {
            val stepPx = 3.dp.toPx().coerceAtLeast(4f)
            val lineHeightPx = 1.dp.toPx().coerceAtLeast(1.5f)
            val lineColor = Color.Black.copy(alpha = 0.10f)
            var y = 0f
            while (y < size.height) {
                drawRect(
                    color = lineColor,
                    topLeft = Offset(0f, y),
                    size = Size(size.width, lineHeightPx)
                )
                y += stepPx
            }
        }
        if (vignetteEnabled) {
            val radius = maxOf(size.width, size.height) * 0.72f
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.10f),
                        Color.Black.copy(alpha = 0.28f)
                    ),
                    center = Offset(size.width / 2f, size.height / 2f),
                    radius = radius
                ),
                size = size
            )
        }
    }
}

fun Modifier.retroPanel(
    backgroundColor: Color,
    borderColor: Color,
    shadowColor: Color,
    borderWidth: Dp = 2.dp,
    shadowOffset: Dp = 4.dp
): Modifier = this.drawBehind {
    val shadowPx = shadowOffset.toPx()
    val borderPx = borderWidth.toPx()
    if (shadowPx > 0f) {
        drawRect(
            color = shadowColor,
            topLeft = Offset(shadowPx, shadowPx),
            size = size
        )
    }
    drawRect(
        color = backgroundColor,
        topLeft = Offset.Zero,
        size = size
    )
    if (borderPx > 0f) {
        val half = borderPx / 2f
        drawRect(
            color = borderColor,
            topLeft = Offset(half, half),
            size = Size(
                width = (size.width - borderPx).coerceAtLeast(0f),
                height = (size.height - borderPx).coerceAtLeast(0f)
            ),
            style = Stroke(width = borderPx)
        )
    }
}

@Composable
fun RetroBox(
    modifier: Modifier = Modifier,
    backgroundColor: Color = LocalRetroPalette.current.surface,
    borderColor: Color = LocalRetroPalette.current.border,
    shadowColor: Color = LocalRetroPalette.current.hardShadow,
    borderWidth: Dp = 2.dp,
    shadowOffset: Dp = 4.dp,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .padding(end = shadowOffset, bottom = shadowOffset)
            .retroPanel(
                backgroundColor = backgroundColor,
                borderColor = borderColor,
                shadowColor = shadowColor,
                borderWidth = borderWidth,
                shadowOffset = shadowOffset
            ),
        contentAlignment = contentAlignment,
        content = content
    )
}

@Composable
fun RetroButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = LocalRetroPalette.current.accent,
    contentColor: Color = LocalRetroPalette.current.onAccent,
    borderColor: Color = LocalRetroPalette.current.border,
    shadowColor: Color = LocalRetroPalette.current.hardShadow,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    content: @Composable RowScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressShift = if (isPressed && enabled) 2.dp else 0.dp
    val effectiveBg = if (enabled) containerColor else containerColor.copy(alpha = 0.4f)
    val effectiveBorder = if (enabled) borderColor else borderColor.copy(alpha = 0.4f)
    val effectiveContent = if (enabled) contentColor else contentColor.copy(alpha = 0.6f)

    Box(
        modifier = modifier
            .padding(end = 4.dp, bottom = 4.dp)
            .defaultMinSize(minHeight = 48.dp)
            .drawBehind {
                val shadowPx = 4.dp.toPx()
                drawRect(
                    color = shadowColor,
                    topLeft = Offset(shadowPx, shadowPx),
                    size = size
                )
            }
            .offset(x = pressShift, y = pressShift)
            .background(effectiveBg)
            .border(2.dp, effectiveBorder)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(contentPadding),
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides effectiveContent
        ) {
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                content = content
            )
        }
    }
}

@Composable
fun RetroOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = LocalRetroPalette.current.surface,
    contentColor: Color = LocalRetroPalette.current.textPrimary,
    borderColor: Color = LocalRetroPalette.current.border,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    content: @Composable RowScope.() -> Unit
) {
    RetroButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        containerColor = containerColor,
        contentColor = contentColor,
        borderColor = borderColor,
        contentPadding = contentPadding,
        content = content
    )
}

@Composable
fun RetroTopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    backLabel: String = stringResource(R.string.menu_back_label),
    backTestTag: String = "retro_top_back_button",
    actions: @Composable RowScope.() -> Unit = {}
) {
    val palette = LocalRetroPalette.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.background)
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 56.dp)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .border(2.dp, palette.border)
                    .background(palette.surface)
                    .clickable(role = Role.Button, onClick = onBack)
                    .padding(horizontal = 10.dp, vertical = 10.dp)
                    .testTag(backTestTag),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = backLabel,
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.accent,
                    maxLines = 1
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            actions()
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(palette.border)
        )
    }
}

@Composable
fun PixelLoadingBar(
    modifier: Modifier = Modifier,
    label: String = stringResource(R.string.loading_retro)
) {
    val palette = LocalRetroPalette.current
    val transition = rememberInfiniteTransition(label = "pixel_loading")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 10f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pixel_loading_phase"
    )
    val activeCount = phase.toInt().coerceIn(1, 10)

    Column(
        modifier = modifier.padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = palette.accent
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier
                .width(220.dp)
                .border(2.dp, palette.border)
                .background(palette.surface)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            for (i in 0 until 10) {
                val filled = i < activeCount
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(14.dp)
                        .background(if (filled) palette.accent else palette.surfaceElevated)
                )
            }
        }
    }
}

@Composable
fun SegmentedPixelProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    segments: Int = 10,
    fillColor: Color = LocalRetroPalette.current.textPrimary,
    trackColor: Color = LocalRetroPalette.current.surfaceElevated,
    borderColor: Color = LocalRetroPalette.current.border,
    segmentHeight: Dp = 10.dp
) {
    val clamped = progress.coerceIn(0f, 1f)
    val activeSegments = (clamped * segments).toInt().let {
        if (clamped > 0f && it == 0) 1 else it
    }
    Row(
        modifier = modifier
            .border(1.5.dp, borderColor)
            .background(LocalRetroPalette.current.background)
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        for (i in 0 until segments) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(segmentHeight)
                    .background(if (i < activeSegments) fillColor else trackColor)
            )
        }
    }
}

@Composable
fun PixelEmptyState(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    actionTestTag: String = "empty_state_action",
    onAction: (() -> Unit)? = null
) {
    val palette = LocalRetroPalette.current
    val transition = rememberInfiniteTransition(label = "insert_coin")
    val blinkAlpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 550),
            repeatMode = RepeatMode.Reverse
        ),
        label = "insert_coin_blink"
    )

    Column(
        modifier = modifier.padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        PixelArcadeSprite(
            accentColor = palette.accent,
            primaryColor = palette.textPrimary,
            borderColor = palette.border,
            modifier = Modifier.size(92.dp)
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = stringResource(R.string.insert_coin),
            style = MaterialTheme.typography.labelLarge,
            color = palette.accent.copy(alpha = blinkAlpha),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = palette.textPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(18.dp))
            RetroButton(
                onClick = onAction,
                modifier = Modifier.testTag(actionTestTag)
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun PixelArcadeSprite(
    accentColor: Color,
    primaryColor: Color,
    borderColor: Color,
    modifier: Modifier = Modifier
) {
    // 12x12 retro cartridge/coin pixel art
    val sprite = remember {
        listOf(
            "001111111100",
            "011222222110",
            "112233332211",
            "112331133211",
            "112312213211",
            "112312213211",
            "112331133211",
            "112233332211",
            "112222222211",
            "111111111111",
            "013013013010",
            "013013013010"
        )
    }
    Canvas(modifier = modifier) {
        val cols = 12
        val rows = 12
        val cellW = size.width / cols
        val cellH = size.height / rows
        for (r in 0 until rows) {
            val rowStr = sprite[r]
            for (c in 0 until cols) {
                val ch = rowStr[c]
                if (ch != '0') {
                    val color = when (ch) {
                        '1' -> borderColor
                        '2' -> primaryColor.copy(alpha = 0.25f)
                        '3' -> accentColor
                        else -> primaryColor
                    }
                    drawRect(
                        color = color,
                        topLeft = Offset(c * cellW, r * cellH),
                        size = Size(cellW + 0.5f, cellH + 0.5f)
                    )
                }
            }
        }
    }
}

@Composable
fun PixelAchievementIcon(
    achievementId: String,
    unlocked: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalRetroPalette.current
    val mainColor = if (unlocked) palette.accent else palette.textSecondary.copy(alpha = 0.45f)
    val rimColor = if (unlocked) palette.textPrimary else palette.textSecondary.copy(alpha = 0.35f)
    val grid = remember(achievementId) {
        when (achievementId) {
            AppDatabase.Companion.AchievementIds.FIRST_CHAPTER -> listOf(
                "011110011110",
                "122221122221",
                "121121121121",
                "122221122221",
                "121121121121",
                "122221122221",
                "121121121121",
                "122221122221",
                "122221122221",
                "011111111110",
                "000000000000",
                "000000000000"
            )
            AppDatabase.Companion.AchievementIds.TEN_CHAPTERS -> listOf(
                "001111111100",
                "012222222210",
                "112211112211",
                "102212212201",
                "102222222201",
                "011222222110",
                "000122221000",
                "000012210000",
                "000012210000",
                "001112211100",
                "012222222210",
                "011111111110"
            )
            AppDatabase.Companion.AchievementIds.HUNDRED_CHAPTERS -> listOf(
                "010001100010",
                "011012210110",
                "012122221210",
                "112221122211",
                "122222222221",
                "121222222121",
                "122222222221",
                "111111111111",
                "012222222210",
                "011111111110",
                "000000000000",
                "000000000000"
            )
            AppDatabase.Companion.AchievementIds.FIRST_TITLE_COMPLETED -> listOf(
                "000001100000",
                "000012210000",
                "000122221000",
                "111122221111",
                "012222222210",
                "001222222100",
                "001221122100",
                "012210012210",
                "012100001210",
                "111000000111",
                "000000000000",
                "000000000000"
            )
            else -> listOf( // STREAK_7_DAYS pixel flame
                "000001100000",
                "000012210000",
                "000122221000",
                "001222122100",
                "012221222210",
                "012212221210",
                "122222222221",
                "122122221221",
                "122222222221",
                "012222222210",
                "001111111100",
                "000000000000"
            )
        }
    }

    Canvas(modifier = modifier) {
        val cols = 12
        val rows = 12
        val w = size.width / cols
        val h = size.height / rows
        for (r in 0 until rows) {
            val row = grid[r]
            for (c in 0 until cols) {
                val ch = row[c]
                if (ch != '0') {
                    drawRect(
                        color = if (ch == '1') rimColor else mainColor,
                        topLeft = Offset(c * w, r * h),
                        size = Size(w + 0.5f, h + 0.5f)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryShelfCard(
    item: MangaTitleWithChapters,
    viewStyle: LibraryViewStyle,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalRetroPalette.current
    val title = item.title
    val unreadCount = item.chapters.count { !it.isRead }
    val statusColor = title.status.accentColor()
    val context = LocalContext.current

    var inserting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val shiftY by animateDpAsState(
        targetValue = if (inserting) 6.dp else 0.dp,
        animationSpec = tween(durationMillis = 120),
        label = "cartridge_insert"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .offset(y = shiftY)
            .combinedClickable(
                onClick = {
                    if (!inserting) {
                        inserting = true
                        scope.launch {
                            delay(130L)
                            inserting = false
                            onClick()
                        }
                    }
                },
                onLongClick = onLongClick
            )
            .testTag("manga_card_${title.id}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        when (viewStyle) {
            LibraryViewStyle.CARTRIDGE -> {
                CartridgeCardFrame(
                    coverUri = title.coverUri,
                    titleName = title.title,
                    statusColor = statusColor,
                    unreadCount = unreadCount,
                    context = context
                )
            }
            LibraryViewStyle.CASSETTE -> {
                CassetteCardFrame(
                    coverUri = title.coverUri,
                    titleName = title.title,
                    statusColor = statusColor,
                    unreadCount = unreadCount,
                    context = context
                )
            }
            LibraryViewStyle.COVER_ONLY -> {
                PlainCoverCardFrame(
                    coverUri = title.coverUri,
                    titleName = title.title,
                    statusColor = statusColor,
                    unreadCount = unreadCount,
                    context = context
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = title.title,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textPrimary,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp)
        )
    }
}

@Composable
private fun CartridgeCardFrame(
    coverUri: String?,
    titleName: String,
    statusColor: Color,
    unreadCount: Int,
    context: android.content.Context
) {
    val palette = LocalRetroPalette.current
    val shellColor = palette.surfaceElevated
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.76f)
            .padding(end = 3.dp, bottom = 3.dp)
            .retroPanel(
                backgroundColor = shellColor,
                borderColor = palette.border,
                shadowColor = palette.hardShadow,
                borderWidth = 2.dp,
                shadowOffset = 3.dp
            )
    ) {
        // Cartridge top grip ribs + bottom connector pins drawn via Canvas
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            // Top notch/indent header
            val headerH = h * 0.13f
            drawRect(
                color = statusColor.copy(alpha = 0.25f),
                topLeft = Offset(0f, 0f),
                size = Size(w, headerH)
            )
            // Pixel grip grooves left & right
            for (i in 0..2) {
                val y = headerH * (0.28f + i * 0.25f)
                drawRect(
                    color = palette.border,
                    topLeft = Offset(w * 0.08f, y),
                    size = Size(w * 0.20f, 2.dp.toPx())
                )
                drawRect(
                    color = palette.border,
                    topLeft = Offset(w * 0.72f, y),
                    size = Size(w * 0.20f, 2.dp.toPx())
                )
            }
            // Center notch arrow
            drawRect(
                color = statusColor,
                topLeft = Offset(w * 0.44f, headerH * 0.35f),
                size = Size(w * 0.12f, headerH * 0.32f)
            )
            // Bottom pins bar
            val pinAreaH = h * 0.11f
            val pinAreaTop = h - pinAreaH
            drawRect(
                color = palette.background,
                topLeft = Offset(w * 0.08f, pinAreaTop),
                size = Size(w * 0.84f, pinAreaH - 2.dp.toPx())
            )
            val pinCount = 7
            val pinsWidth = w * 0.76f
            val startX = w * 0.12f
            val slotW = pinsWidth / pinCount
            for (p in 0 until pinCount) {
                drawRect(
                    color = if (p % 2 == 0) palette.cartridgePinGold else palette.cartridgePinCopper,
                    topLeft = Offset(startX + p * slotW + slotW * 0.18f, pinAreaTop + 2.dp.toPx()),
                    size = Size(slotW * 0.64f, pinAreaH - 5.dp.toPx())
                )
            }
        }

        // Cover sticker window inside cartridge
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 7.dp, end = 7.dp, top = 18.dp, bottom = 16.dp)
                .border(2.dp, statusColor)
                .background(palette.background),
            contentAlignment = Alignment.Center
        ) {
            CoverArtwork(coverUri = coverUri, titleName = titleName, context = context)
        }

        UnreadRetroBadge(
            unreadCount = unreadCount,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(3.dp)
        )
    }
}

@Composable
private fun CassetteCardFrame(
    coverUri: String?,
    titleName: String,
    statusColor: Color,
    unreadCount: Int,
    context: android.content.Context
) {
    val palette = LocalRetroPalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.76f)
            .padding(end = 3.dp, bottom = 3.dp)
            .retroPanel(
                backgroundColor = palette.surfaceElevated,
                borderColor = palette.border,
                shadowColor = palette.hardShadow,
                borderWidth = 2.dp,
                shadowOffset = 3.dp
            )
    ) {
        // Cassette window in center
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 6.dp, end = 6.dp, top = 16.dp, bottom = 18.dp)
                .border(2.dp, palette.border)
                .background(palette.background),
            contentAlignment = Alignment.Center
        ) {
            CoverArtwork(coverUri = coverUri, titleName = titleName, context = context)
        }

        // Cassette corner screws, top status label strip, bottom spool hubs & trapezoid
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val screwSize = 3.dp.toPx()
            val pad = 4.dp.toPx()
            drawRect(palette.border, Offset(pad, pad), Size(screwSize, screwSize))
            drawRect(palette.border, Offset(w - pad - screwSize, pad), Size(screwSize, screwSize))
            drawRect(palette.border, Offset(pad, h - pad - screwSize), Size(screwSize, screwSize))
            drawRect(palette.border, Offset(w - pad - screwSize, h - pad - screwSize), Size(screwSize, screwSize))

            // Top cassette label bar
            drawRect(
                color = statusColor,
                topLeft = Offset(w * 0.16f, 5.dp.toPx()),
                size = Size(w * 0.68f, 6.dp.toPx())
            )
            // Bottom cassette bridge with two tape holes
            val bottomY = h - 13.dp.toPx()
            drawRect(
                color = palette.border,
                topLeft = Offset(w * 0.20f, bottomY),
                size = Size(w * 0.60f, 8.dp.toPx())
            )
            drawRect(
                color = palette.background,
                topLeft = Offset(w * 0.28f, bottomY + 2.dp.toPx()),
                size = Size(5.dp.toPx(), 4.dp.toPx())
            )
            drawRect(
                color = palette.background,
                topLeft = Offset(w * 0.67f, bottomY + 2.dp.toPx()),
                size = Size(5.dp.toPx(), 4.dp.toPx())
            )
        }

        UnreadRetroBadge(
            unreadCount = unreadCount,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(3.dp)
        )
    }
}

@Composable
private fun PlainCoverCardFrame(
    coverUri: String?,
    titleName: String,
    statusColor: Color,
    unreadCount: Int,
    context: android.content.Context
) {
    val palette = LocalRetroPalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.76f)
            .padding(end = 3.dp, bottom = 3.dp)
            .retroPanel(
                backgroundColor = palette.background,
                borderColor = palette.border,
                shadowColor = palette.hardShadow,
                borderWidth = 2.dp,
                shadowOffset = 3.dp
            ),
        contentAlignment = Alignment.Center
    ) {
        CoverArtwork(coverUri = coverUri, titleName = titleName, context = context)
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .height(4.dp)
                .background(statusColor)
        )
        UnreadRetroBadge(
            unreadCount = unreadCount,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
        )
    }
}

@Composable
private fun CoverArtwork(
    coverUri: String?,
    titleName: String,
    context: android.content.Context
) {
    val palette = LocalRetroPalette.current
    if (!coverUri.isNullOrBlank()) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(Uri.parse(coverUri))
                .crossfade(false)
                .build(),
            contentDescription = titleName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    } else {
        Icon(
            imageVector = Icons.Outlined.MenuBook,
            contentDescription = titleName,
            tint = palette.textSecondary,
            modifier = Modifier.size(28.dp)
        )
    }
}

@Composable
private fun UnreadRetroBadge(
    unreadCount: Int,
    modifier: Modifier = Modifier
) {
    if (unreadCount <= 0) return
    val palette = LocalRetroPalette.current
    Box(
        modifier = modifier
            .border(1.5.dp, palette.border)
            .background(palette.accent)
            .padding(horizontal = 4.dp, vertical = 2.dp)
    ) {
        Text(
            text = unreadCount.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = palette.onAccent,
            maxLines = 1
        )
    }
}

@Composable
fun ShelfPlankDivider(modifier: Modifier = Modifier) {
    val palette = LocalRetroPalette.current
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(palette.shelfEdge)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .background(palette.shelfPlank)
                .border(1.dp, palette.border.copy(alpha = 0.45f))
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .background(palette.hardShadow)
        )
    }
}
