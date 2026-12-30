package com.drliki.MusicLi.presentation.components.explore

import android.content.Context
import android.util.LruCache
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import coil.size.Size
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.preferences.AlbumArtPaletteStyle
import com.drliki.MusicLi.presentation.components.AutoScrollingText
import com.drliki.MusicLi.presentation.components.ScrollingTextRole
import com.drliki.MusicLi.presentation.components.SmartImage
import com.drliki.MusicLi.presentation.components.SmartImageCompactListTargetSize
import com.drliki.MusicLi.presentation.components.subcomps.PlayingEqIcon
import com.drliki.MusicLi.presentation.utils.CardColorExtractor
import com.drliki.MusicLi.presentation.viewmodel.ColorSchemePair
import com.drliki.MusicLi.ui.theme.LocalPixelPlayerDarkTheme
import com.drliki.MusicLi.ui.theme.RoundedSans
import com.drliki.MusicLi.ui.theme.generateColorSchemeFromSeed
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

@Immutable
data class ExploreCardColors(
    val container: Color,
    val content: Color,
    val subContent: Color,
    val accent: Color,
    val onAccent: Color,
)

@Immutable
data class ExploreCardItem(
    val key: String,
    val title: String,
    val subtitle: String,
    val artworkUrl: String?,
    val badge: String? = null,
    val isCurrent: Boolean = false,
    val isPlaying: Boolean = false,
    val isDownloaded: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadProgress: Float? = null,
)

sealed interface ExploreHeaderAction {
    data class PlayAll(val onPlayAll: () -> Unit) : ExploreHeaderAction
    data class ShuffleAll(val onShuffle: () -> Unit) : ExploreHeaderAction
    data class SeeAll(val onSeeAll: () -> Unit) : ExploreHeaderAction
}

private val RailGap = 10.dp
private val RailPadding = PaddingValues(horizontal = 16.dp)
private val ExploreTileArtTargetSize = Size(320, 320)

val LocalExplorePaletteStyle = staticCompositionLocalOf { AlbumArtPaletteStyle.default }

private val exploreSchemeCache = LruCache<String, ColorSchemePair>(96)

private fun exploreSchemeFor(argb: Int, style: AlbumArtPaletteStyle): ColorSchemePair {
    val key = "$argb|${style.name}"
    return exploreSchemeCache.get(key) ?: generateColorSchemeFromSeed(Color(argb), style).also {
        exploreSchemeCache.put(key, it)
    }
}

@Composable
private fun screenWidthDp(): Dp = LocalConfiguration.current.screenWidthDp.dp

@Composable
fun rememberExploreCardColors(artworkUrl: String?): ExploreCardColors {
    val isDark = LocalPixelPlayerDarkTheme.current
    val style = LocalExplorePaletteStyle.current
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    var argb by remember(artworkUrl) { mutableStateOf(CardColorExtractor.peekColorArgb(artworkUrl)) }
    if (argb == null && !artworkUrl.isNullOrBlank()) {
        LaunchedEffect(artworkUrl) {
            argb = CardColorExtractor.extractColorArgb(context, artworkUrl)
        }
    }
    return remember(argb, isDark, style, scheme) {
        val art = argb?.let { exploreSchemeFor(it, style) }?.let { if (isDark) it.dark else it.light }
        if (art == null) {
            ExploreCardColors(
                container = scheme.surfaceContainerHigh,
                content = scheme.onSurface,
                subContent = scheme.onSurfaceVariant,
                accent = scheme.primary,
                onAccent = scheme.onPrimary,
            )
        } else {
            ExploreCardColors(
                container = art.primaryContainer,
                content = art.onPrimaryContainer,
                subContent = art.onPrimaryContainer.copy(alpha = 0.78f),
                accent = art.primary,
                onAccent = art.onPrimary,
            )
        }
    }
}

suspend fun prefetchExploreCardColors(context: Context, artworkUrls: List<String>) {
    coroutineScope {
        artworkUrls.distinct().forEach { url ->
            if (url.isNotBlank() && CardColorExtractor.peekColorArgb(url) == null) {
                launch { CardColorExtractor.extractColorArgb(context, url) }
            }
        }
    }
}

@Composable
private fun rememberCurrentProgress(isCurrent: Boolean): Float {
    val t by animateFloatAsState(
        targetValue = if (isCurrent) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 400f),
        label = "exploreCurrentProgress",
    )
    return t
}

@Composable
private fun rememberPlayingShape(
    isCurrent: Boolean,
    rest: Pair<Dp, Dp>,
    active: Pair<Dp, Dp>,
): RoundedCornerShape {
    val t = rememberCurrentProgress(isCurrent)
    val big = lerp(rest.first, active.first, t)
    val small = lerp(rest.second, active.second, t)
    return RoundedCornerShape(topStart = big, topEnd = small, bottomEnd = big, bottomStart = small)
}

@Composable
internal fun NowPlayingBadge(
    colors: ExploreCardColors,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(width = 30.dp, height = 26.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.accent),
        contentAlignment = Alignment.Center,
    ) {
        PlayingEqIcon(
            modifier = Modifier.size(width = 14.dp, height = 12.dp),
            color = colors.onAccent,
            isPlaying = isPlaying,
        )
    }
}

@Composable
private fun CardTitle(
    text: String,
    color: Color,
    size: Float,
    maxLines: Int = 1,
    weight: FontWeight = FontWeight.Bold,
    useMarquee: Boolean = false,
) {
    val style = androidx.compose.ui.text.TextStyle(
        color = color,
        fontFamily = RoundedSans,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = (size * 1.15f).sp,
        letterSpacing = (-0.01f * size).sp,
    )
    if (useMarquee && maxLines == 1) {
        AutoScrollingText(
            text = text,
            style = style,
            role = ScrollingTextRole.CARD,
            gradientWidth = 12.dp,
        )
    } else {
        Text(
            text = text,
            style = style,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CardSubtitle(text: String, color: Color, size: Float = 13f) {
    if (text.isBlank()) return
    AutoScrollingText(
        text = text,
        style = androidx.compose.ui.text.TextStyle(
            color = color,
            fontFamily = RoundedSans,
            fontWeight = FontWeight.Normal,
            fontSize = size.sp,
        ),
        role = ScrollingTextRole.CARD,
        gradientWidth = 10.dp,
    )
}

@Composable
private fun ExploreCardArtwork(
    url: String?,
    title: String,
    shape: Shape,
    colors: ExploreCardColors,
    modifier: Modifier = Modifier,
    large: Boolean = false,
) {
    if (url.isNullOrBlank()) {
        Box(
            modifier
                .clip(shape)
                .background(colors.accent.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Album,
                contentDescription = null,
                tint = colors.content.copy(alpha = 0.65f),
            )
        }
    } else {
        SmartImage(
            model = url,
            contentDescription = title,
            contentScale = ContentScale.Crop,
            shape = shape,
            targetSize = if (large) ExploreTileArtTargetSize else SmartImageCompactListTargetSize,
            modifier = modifier,
        )
    }
}

@Composable
fun ExploreShelfHeader(
    title: String,
    subtitle: String? = null,
    action: ExploreHeaderAction? = null,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = RoundedSans,
                fontWeight = FontWeight.Bold,
                fontSize = 21.sp,
                lineHeight = 25.sp,
                letterSpacing = (-0.3).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = RoundedSans,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        if (action != null) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .exploreBounceClick(scaleDown = 0.94f) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        when (action) {
                            is ExploreHeaderAction.PlayAll -> action.onPlayAll()
                            is ExploreHeaderAction.ShuffleAll -> action.onShuffle()
                            is ExploreHeaderAction.SeeAll -> action.onSeeAll()
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                when (action) {
                    is ExploreHeaderAction.PlayAll -> {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "Play all",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = RoundedSans,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    is ExploreHeaderAction.ShuffleAll -> {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = stringResource(R.string.detail_hero_shuffle),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = RoundedSans,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    is ExploreHeaderAction.SeeAll -> {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = "See all in $title",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ExplorePickRail(
    items: List<ExploreCardItem>,
    onItemClick: (Int) -> Unit,
    onItemMoreClick: ((Int) -> Unit)? = null,
    onItemDownloadClick: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val cardWidth = (screenWidthDp() * 0.72f).coerceIn(255.dp, 376.dp)
    LazyRow(
        modifier = modifier,
        contentPadding = RailPadding,
        horizontalArrangement = Arrangement.spacedBy(RailGap),
    ) {
        itemsIndexed(
            items = items,
            key = { _, it -> "pick_${it.key}" },
            contentType = { _, _ -> "explore_pick_card" },
        ) { index, item ->
            ExplorePickCard(
                item = item,
                modifier = Modifier.width(cardWidth),
                onDownloadClick = onItemDownloadClick?.let { { it(index) } },
                onLongClick = onItemMoreClick?.let { { it(index) } },
                onClick = { onItemClick(index) },
            )
        }
    }
}

@Composable
private fun ExplorePickCard(
    item: ExploreCardItem,
    modifier: Modifier,
    onDownloadClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)?,
    onClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val colors = rememberExploreCardColors(item.artworkUrl)
    val t = rememberCurrentProgress(item.isCurrent)
    val big = lerp(26.dp, 28.dp, t)
    val small = lerp(12.dp, 28.dp, t)
    Row(
        modifier = modifier
            .height(156.dp)
            .clip(RoundedCornerShape(topStart = big, topEnd = small, bottomEnd = big, bottomStart = small))
            .background(colors.container)
            .exploreBounceClick(
                scaleDown = 0.97f,
                onLongClick = onLongClick?.let { action ->
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        action()
                    }
                },
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            ),
    ) {
        Column(
            modifier = Modifier
                .weight(0.52f)
                .fillMaxHeight()
                .padding(start = 15.dp, top = 15.dp, end = 10.dp, bottom = 14.dp),
        ) {
            CardTitle(item.title, colors.content, 20f, maxLines = 2)
            Spacer(Modifier.height(4.dp))
            CardSubtitle(item.subtitle, colors.subContent)
            Spacer(Modifier.weight(1f))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.content),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (item.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(if (item.isPlaying) R.string.cd_pause else R.string.cd_play),
                        tint = colors.container,
                        modifier = Modifier.size(22.dp),
                    )
                }
                if (onDownloadClick != null) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(
                                if (item.isDownloaded) colors.accent
                                else colors.content.copy(alpha = 0.14f)
                            )
                            .exploreBounceClick(scaleDown = 0.9f) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (!item.isDownloaded && !item.isDownloading) {
                                    onDownloadClick()
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            item.isDownloading -> {
                                val progress = item.downloadProgress
                                if (progress != null && progress > 0f) {
                                    CircularProgressIndicator(
                                        progress = { progress.coerceIn(0f, 1f) },
                                        strokeWidth = 2.dp,
                                        color = colors.accent,
                                        trackColor = colors.content.copy(alpha = 0.2f),
                                        modifier = Modifier.size(16.dp),
                                    )
                                } else {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        color = colors.accent,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                            item.isDownloaded -> {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Downloaded",
                                    tint = colors.onAccent,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            else -> {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = "Download",
                                    tint = colors.content,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
                if (onLongClick != null) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(colors.content.copy(alpha = 0.14f))
                            .exploreBounceClick(scaleDown = 0.9f) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onLongClick()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "More options",
                            tint = colors.content,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .weight(0.48f)
                .fillMaxHeight(),
        ) {
            ExploreCardArtwork(
                url = item.artworkUrl,
                title = item.title,
                shape = RoundedCornerShape(0.dp),
                colors = colors,
                large = true,
                modifier = Modifier.fillMaxSize(),
            )
            if (item.badge != null) {
                Surface(
                    shape = CircleShape,
                    color = colors.accent,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                ) {
                    Text(
                        text = item.badge,
                        color = colors.onAccent,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
            if (item.isCurrent) {
                NowPlayingBadge(
                    colors = colors,
                    isPlaying = item.isPlaying,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                )
            }
        }
    }
}

@Composable
fun ExploreTintedTileRail(
    items: List<ExploreCardItem>,
    onItemClick: (Int) -> Unit,
    onItemLongClick: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val tileWidth = (screenWidthDp() * 0.39f).coerceIn(148.dp, 210.dp)
    LazyRow(
        modifier = modifier,
        contentPadding = RailPadding,
        horizontalArrangement = Arrangement.spacedBy(RailGap),
    ) {
        itemsIndexed(
            items = items,
            key = { _, it -> "tile_${it.key}" },
            contentType = { _, _ -> "explore_tinted_tile" },
        ) { index, item ->
            ExploreTintedTile(
                item = item,
                modifier = Modifier.width(tileWidth),
                onLongClick = onItemLongClick?.let { { it(index) } },
                onClick = { onItemClick(index) },
            )
        }
    }
}

@Composable
fun ExploreTintedTile(
    item: ExploreCardItem,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val colors = rememberExploreCardColors(item.artworkUrl)
    val t = rememberCurrentProgress(item.isCurrent)
    val top = lerp(24.dp, 30.dp, t)
    val bottom = lerp(12.dp, 30.dp, t)
    val shape = RoundedCornerShape(topStart = top, topEnd = top, bottomEnd = bottom, bottomStart = bottom)

    Column(
        modifier = modifier
            .clip(shape)
            .background(colors.container)
            .exploreBounceClick(
                scaleDown = 0.97f,
                onLongClick = onLongClick?.let { action ->
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        action()
                    }
                },
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
        ) {
            ExploreCardArtwork(
                url = item.artworkUrl,
                title = item.title,
                shape = RoundedCornerShape(0.dp),
                colors = colors,
                large = true,
                modifier = Modifier.fillMaxSize(),
            )
            if (!item.badge.isNullOrBlank()) {
                Surface(
                    shape = CircleShape,
                    color = colors.accent,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                ) {
                    Text(
                        text = item.badge,
                        color = colors.onAccent,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.5.sp,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
            if (item.isCurrent) {
                NowPlayingBadge(
                    colors = colors,
                    isPlaying = item.isPlaying,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                )
            }
        }
        Column(Modifier.padding(start = 13.dp, end = 13.dp, top = 10.dp, bottom = 13.dp)) {
            CardTitle(item.title, colors.content, 15f, weight = FontWeight.SemiBold, useMarquee = true)
            Spacer(Modifier.height(3.dp))
            CardSubtitle(item.subtitle, colors.subContent, size = 12.5f)
        }
    }
}

@Composable
fun ExploreVinylMixRail(
    items: List<ExploreCardItem>,
    onItemClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardWidth = (screenWidthDp() * 0.49f).coerceIn(178.dp, 246.dp)
    LazyRow(
        modifier = modifier,
        contentPadding = RailPadding,
        horizontalArrangement = Arrangement.spacedBy(RailGap),
    ) {
        itemsIndexed(
            items = items,
            key = { _, it -> "mix_${it.key}" },
            contentType = { _, _ -> "explore_vinyl_mix" },
        ) { index, item ->
            ExploreVinylMixCard(
                item = item,
                modifier = Modifier.width(cardWidth),
                onClick = { onItemClick(index) },
            )
        }
    }
}

@Composable
fun ExploreVinylMixCard(
    item: ExploreCardItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val colors = rememberExploreCardColors(item.artworkUrl)
    val shape = rememberPlayingShape(item.isCurrent, rest = 26.dp to 12.dp, active = 30.dp to 10.dp)

    Column(
        modifier = modifier
            .clip(shape)
            .background(colors.container)
            .exploreBounceClick(scaleDown = 0.97f) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(start = 13.dp, end = 13.dp, top = 13.dp, bottom = 15.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.64f),
        ) {
            VinylDisc(
                labelColor = colors.container,
                spinning = item.isPlaying,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight(0.94f)
                    .aspectRatio(1f),
            )
            ExploreCardArtwork(
                url = item.artworkUrl,
                title = item.title,
                shape = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 9.dp, bottomEnd = 9.dp),
                colors = colors,
                large = true,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .aspectRatio(1f),
            )
            if (item.isCurrent) {
                NowPlayingBadge(
                    colors = colors,
                    isPlaying = item.isPlaying,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                )
            } else if (!item.badge.isNullOrBlank()) {
                Surface(
                    shape = CircleShape,
                    color = colors.accent,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                ) {
                    Text(
                        text = item.badge,
                        color = colors.onAccent,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        CardTitle(item.title, colors.content, 19f, maxLines = 1, useMarquee = true)
        Spacer(Modifier.height(4.dp))
        CardSubtitle(item.subtitle, colors.subContent)
    }
}

@Composable
private fun VinylDisc(
    labelColor: Color,
    spinning: Boolean,
    modifier: Modifier = Modifier,
) {
    val spin = if (spinning) {
        rememberInfiniteTransition(label = "vinyl").animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing)),
            label = "vinylAngle",
        )
    } else null
    val vinyl = Color(0xFF242A28)
    val groove = Color(0xFF38403A)
    val hole = Color(0xFF29312C)
    Canvas(modifier = modifier.graphicsLayer { rotationZ = spin?.value ?: 0f }) {
        val r = size.minDimension / 2f
        drawCircle(vinyl, r)
        val step = 3.dp.toPx()
        var ring = r - step
        while (ring > r * 0.4f) {
            drawCircle(groove, ring, style = Stroke(width = 0.5.dp.toPx()))
            ring -= step
        }
        drawCircle(labelColor, r * 0.38f)
        drawArc(
            color = Color.White.copy(alpha = 0.14f),
            startAngle = -35f,
            sweepAngle = 55f,
            useCenter = false,
            topLeft = Offset(r * 0.18f, r * 0.18f),
            size = androidx.compose.ui.geometry.Size(r * 1.64f, r * 1.64f),
            style = Stroke(width = 2.dp.toPx()),
        )
        drawCircle(hole, r * 0.11f)
    }
}

@Composable
fun ExploreArtistCircleRail(
    items: List<ExploreCardItem>,
    onItemClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val tileWidth = (screenWidthDp() * 0.39f).coerceIn(148.dp, 210.dp)
    LazyRow(
        modifier = modifier,
        contentPadding = RailPadding,
        horizontalArrangement = Arrangement.spacedBy(RailGap),
    ) {
        itemsIndexed(
            items = items,
            key = { _, it -> "artist_${it.key}" },
            contentType = { _, _ -> "explore_artist_circle" },
        ) { index, item ->
            val colors = rememberExploreCardColors(item.artworkUrl)
            val shape = RoundedCornerShape(24.dp)
            Column(
                modifier = Modifier
                    .width(tileWidth)
                    .clip(shape)
                    .background(colors.container)
                    .exploreBounceClick(scaleDown = 0.97f) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onItemClick(index)
                    }
                    .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (item.artworkUrl.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(CircleShape)
                            .background(colors.accent.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = item.title.take(1).uppercase(),
                            fontFamily = RoundedSans,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 36.sp,
                            color = colors.content,
                        )
                    }
                } else {
                    SmartImage(
                        model = item.artworkUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        shape = CircleShape,
                        targetSize = ExploreTileArtTargetSize,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f),
                    )
                }
                Spacer(Modifier.height(10.dp))
                AutoScrollingText(
                    text = item.title,
                    style = androidx.compose.ui.text.TextStyle(
                        color = colors.content,
                        fontFamily = RoundedSans,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center,
                    ),
                    role = ScrollingTextRole.CARD,
                    gradientWidth = 10.dp,
                )
            }
        }
    }
}

@Composable
internal fun ExploreStackTrackRow(
    item: ExploreCardItem,
    isFirst: Boolean,
    isLast: Boolean,
    onClick: () -> Unit,
    onMoreClick: (() -> Unit)? = null,
    rowHeight: Dp = 64.dp,
    artSize: Dp = 46.dp,
) {
    val haptics = LocalHapticFeedback.current
    val tinted = rememberExploreCardColors(item.artworkUrl)
    val scheme = MaterialTheme.colorScheme
    val colors = if (item.isCurrent) tinted else ExploreCardColors(
        container = scheme.surfaceContainer,
        content = scheme.onSurface,
        subContent = scheme.onSurfaceVariant,
        accent = scheme.primary,
        onAccent = scheme.onPrimary,
    )
    val pill = rowHeight / 2
    val t = rememberCurrentProgress(item.isCurrent)
    val top = lerp(if (isFirst) 22.dp else 6.dp, pill, t)
    val bottom = lerp(if (isLast) 22.dp else 6.dp, pill, t)
    val artCorner = lerp(10.dp, artSize / 2, t)
    val shape = RoundedCornerShape(topStart = top, topEnd = top, bottomEnd = bottom, bottomStart = bottom)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(rowHeight)
            .clip(shape)
            .background(colors.container)
            .exploreBounceClick(
                scaleDown = 0.97f,
                onLongClick = onMoreClick?.let { action ->
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        action()
                    }
                },
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            )
            .padding(start = (rowHeight - artSize) / 2, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ExploreCardArtwork(
            url = item.artworkUrl,
            title = item.title,
            shape = RoundedCornerShape(artCorner),
            colors = colors,
            modifier = Modifier.size(artSize),
        )
        Column(modifier = Modifier.weight(1f)) {
            CardTitle(item.title, colors.content, 15f, weight = FontWeight.SemiBold, useMarquee = true)
            Spacer(Modifier.height(2.dp))
            CardSubtitle(item.subtitle, colors.subContent, size = 12.5f)
        }
        if (item.isCurrent) {
            NowPlayingBadge(colors = colors, isPlaying = item.isPlaying)
        }
        if (onMoreClick != null) {
            Box(
                modifier = Modifier
                    .size(width = 38.dp, height = 32.dp)
                    .clip(CircleShape)
                    .background(colors.content.copy(alpha = 0.10f))
                    .exploreBounceClick(scaleDown = 0.9f) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onMoreClick()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "More options for ${item.title}",
                    tint = colors.content,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreListSheet(
    title: String,
    items: List<ExploreCardItem>,
    onItemClick: (Int) -> Unit,
    onDismiss: () -> Unit,
    onItemMoreClick: ((Int) -> Unit)? = null,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Text(
            text = title,
            color = MaterialTheme.colorScheme.onSurface,
            fontFamily = RoundedSans,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
            letterSpacing = (-0.4).sp,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 14.dp),
        )
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            itemsIndexed(items, key = { _, it -> "sheet_${it.key}" }) { index, item ->
                ExploreStackTrackRow(
                    item = item,
                    isFirst = index == 0,
                    isLast = index == items.lastIndex,
                    onClick = { onItemClick(index) },
                    onMoreClick = onItemMoreClick?.let { { it(index) } },
                )
            }
        }
    }
}

@Composable
fun ExploreFeedShimmerSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        repeat(2) { section ->
            ShimmerBox(
                modifier = Modifier
                    .width(156.dp)
                    .height(22.dp),
                shape = RoundedCornerShape(8.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (section == 0) {
                    ShimmerBox(
                        modifier = Modifier
                            .weight(1f)
                            .height(152.dp),
                        shape = RoundedCornerShape(24.dp),
                    )
                    ShimmerBox(
                        modifier = Modifier
                            .width(96.dp)
                            .height(152.dp),
                        shape = RoundedCornerShape(24.dp),
                    )
                } else {
                    repeat(2) {
                        ShimmerBox(
                            modifier = Modifier
                                .weight(1f)
                                .height(190.dp),
                            shape = RoundedCornerShape(24.dp),
                        )
                    }
                }
            }
        }
    }
}
