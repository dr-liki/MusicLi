package com.drliki.MusicLi.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.CarouselItemScope
import androidx.compose.material3.carousel.HorizontalCenteredHeroCarousel
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.size.Size
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.data.preferences.AlbumArtPaletteStyle
import com.drliki.MusicLi.data.preferences.HomePlayQueueDisplayMode
import com.drliki.MusicLi.presentation.components.explore.ExploreCardColors
import com.drliki.MusicLi.presentation.components.explore.LocalExplorePaletteStyle
import com.drliki.MusicLi.presentation.components.explore.rememberExploreCardColors
import com.drliki.MusicLi.presentation.components.subcomps.PlayingEqIcon
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape

private val HomePlayQueueCardWidth = 132.dp
private val HomePlayQueueCardRadius = 18.dp
private val HomePlayQueueArtRadius = 14.dp
private val HomePlayQueueSquareCardArtSize = 156.dp
private val HomePlayQueueClassicCardWidth = 148.dp
private val HomePlayQueueUncontainedSize = 156.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomePlayQueueSection(
    queue: ImmutableList<Song>,
    currentSongId: String?,
    onOpenQueueClick: () -> Unit,
    onArtworkClick: (song: Song, isCurrentSong: Boolean) -> Unit,
    onTextClick: (song: Song) -> Unit,
    onRemoveSong: (songId: String) -> Unit,
    modifier: Modifier = Modifier,
    displayMode: HomePlayQueueDisplayMode = HomePlayQueueDisplayMode.default,
    isPlaybackPlaying: Boolean = false,
    albumArtPaletteStyle: AlbumArtPaletteStyle = AlbumArtPaletteStyle.default,
) {
    if (queue.isEmpty()) return

    val listState = rememberLazyListState()
    val carouselState = rememberCarouselState { queue.size }
    val coroutineScope = rememberCoroutineScope()
    val activeIndex = remember(queue, currentSongId) {
        if (currentSongId == null) -1 else queue.indexOfFirst { it.id == currentSongId }
    }
    val itemKeys = remember(queue) {
        val counts = HashMap<String, Int>(queue.size)
        queue.map { song ->
            val count = counts.getOrDefault(song.id, 0)
            counts[song.id] = count + 1
            if (count == 0) song.id else "${song.id}#$count"
        }
    }

    val scrollToCurrent: () -> Unit = {
        if (activeIndex >= 0 && activeIndex < queue.size) {
            coroutineScope.launch {
                when (displayMode) {
                    HomePlayQueueDisplayMode.M3_MULTI_BROWSE,
                    HomePlayQueueDisplayMode.M3_HERO -> carouselState.animateScrollToItem(activeIndex)
                    else -> listState.animateScrollToItem(activeIndex)
                }
            }
        }
    }

    LaunchedEffect(activeIndex, queue.size, displayMode) {
        if (activeIndex >= 0 && activeIndex < queue.size) {
            when (displayMode) {
                HomePlayQueueDisplayMode.M3_MULTI_BROWSE,
                HomePlayQueueDisplayMode.M3_HERO -> carouselState.animateScrollToItem(activeIndex)
                else -> listState.animateScrollToItem(activeIndex)
            }
        }
    }

    CompositionLocalProvider(LocalExplorePaletteStyle provides albumArtPaletteStyle) {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.home_play_queue_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (activeIndex >= 0) {
                        Surface(
                            onClick = scrollToCurrent,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(34.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.MyLocation,
                                    contentDescription = stringResource(R.string.home_play_queue_locate_current),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    FilledTonalButton(
                        onClick = onOpenQueueClick,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                        modifier = Modifier.height(34.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.secondary,
                        ),
                    ) {
                        Text(
                            text = stringResource(R.string.home_play_queue_open),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            when (displayMode) {
                HomePlayQueueDisplayMode.COMPACT_SQUARE -> {
                    LazyRow(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        itemsIndexed(
                            items = queue,
                            key = { index, _ -> itemKeys[index] },
                            contentType = { _, _ -> "home_play_queue_card" },
                        ) { index, song ->
                            val isCurrent = if (activeIndex >= 0) index == activeIndex else song.id == currentSongId
                            HomePlayQueueCard(
                                song = song,
                                isCurrentSong = isCurrent,
                                isPlaybackPlaying = isCurrent && isPlaybackPlaying,
                                onArtworkClick = { onArtworkClick(song, isCurrent) },
                                onTextClick = { onTextClick(song) },
                                onRemoveClick = { onRemoveSong(song.id) },
                            )
                        }
                    }
                }

                HomePlayQueueDisplayMode.CARD -> {
                    LazyRow(
                        state = listState,
                        contentPadding = PaddingValues(start = 16.dp, end = 64.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        itemsIndexed(
                            items = queue,
                            key = { index, _ -> itemKeys[index] },
                            contentType = { _, _ -> "home_play_queue_tinted_square" },
                        ) { index, song ->
                            val isCurrent = if (activeIndex >= 0) index == activeIndex else song.id == currentSongId
                            HomePlayQueueTintedSquareCard(
                                song = song,
                                isCurrentSong = isCurrent,
                                isPlaybackPlaying = isCurrent && isPlaybackPlaying,
                                onArtworkClick = { onArtworkClick(song, isCurrent) },
                                onTextClick = { onTextClick(song) },
                                onRemoveClick = { onRemoveSong(song.id) },
                                modifier = Modifier.graphicsLayer {
                                    val layoutInfo = listState.layoutInfo
                                    val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == itemKeys[index] }
                                    if (itemInfo != null) {
                                        val viewportWidth = (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset).coerceAtLeast(1)
                                        val itemCenter = itemInfo.offset + itemInfo.size / 2f
                                        val fraction = (itemCenter / viewportWidth.toFloat()).coerceIn(0f, 1f)
                                        val scale = if (fraction > 0.6f) 1f - (fraction - 0.6f) * 0.25f else 1f
                                        scaleX = scale
                                        scaleY = scale
                                        alpha = 0.72f + 0.28f * scale
                                    } else {
                                        scaleX = 0.9f
                                        scaleY = 0.9f
                                        alpha = 0.72f
                                    }
                                },
                            )
                        }
                    }
                }

                HomePlayQueueDisplayMode.M3_MULTI_BROWSE -> {
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val framedWidth = 228.dp.coerceAtMost((maxWidth - 32.dp).coerceAtLeast(1.dp))
                        HorizontalMultiBrowseCarousel(
                            state = carouselState,
                            preferredItemWidth = framedWidth,
                            itemSpacing = 8.dp,
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(framedWidth + 74.dp),
                        ) { index ->
                            val song = queue[index]
                            val isCurrent = if (activeIndex >= 0) index == activeIndex else song.id == currentSongId
                            HomePlayQueueM3MultiBrowseItem(
                                song = song,
                                isCurrentSong = isCurrent,
                                isPlaybackPlaying = isCurrent && isPlaybackPlaying,
                                onArtworkClick = { onArtworkClick(song, isCurrent) },
                                onTextClick = { onTextClick(song) },
                                onRemoveClick = { onRemoveSong(song.id) },
                            )
                        }
                    }
                }

                HomePlayQueueDisplayMode.M3_HERO -> {
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val heroSize = 204.dp.coerceAtMost((maxWidth - 32.dp).coerceAtLeast(1.dp))
                        HorizontalCenteredHeroCarousel(
                            state = carouselState,
                            preferredItemWidth = heroSize,
                            minSmallItemWidth = 56.dp,
                            maxSmallItemWidth = 74.dp,
                            itemSpacing = 8.dp,
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(heroSize),
                        ) { index ->
                            val song = queue[index]
                            val isCurrent = if (activeIndex >= 0) index == activeIndex else song.id == currentSongId
                            HomePlayQueueM3HeroItem(
                                song = song,
                                isCurrentSong = isCurrent,
                                isPlaybackPlaying = isCurrent && isPlaybackPlaying,
                                onArtworkClick = { onArtworkClick(song, isCurrent) },
                                onTextClick = { onTextClick(song) },
                                onRemoveClick = { onRemoveSong(song.id) },
                            )
                        }
                    }
                }

                HomePlayQueueDisplayMode.PICK_CARDS -> {
                    LazyRow(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        itemsIndexed(
                            items = queue,
                            key = { index, _ -> itemKeys[index] },
                            contentType = { _, _ -> "home_play_queue_split_card" },
                        ) { index, song ->
                            val isCurrent = if (activeIndex >= 0) index == activeIndex else song.id == currentSongId
                            HomePlayQueueSplitCard(
                                song = song,
                                isCurrentSong = isCurrent,
                                isPlaybackPlaying = isCurrent && isPlaybackPlaying,
                                onArtworkClick = { onArtworkClick(song, isCurrent) },
                                onTextClick = { onTextClick(song) },
                                onRemoveClick = { onRemoveSong(song.id) },
                            )
                        }
                    }
                }

                HomePlayQueueDisplayMode.CARD_CLASSIC -> {
                    val context = LocalContext.current
                    val isReducedMotion = remember(context) {
                        runCatching {
                            android.provider.Settings.Global.getFloat(
                                context.contentResolver,
                                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                                1f,
                            ) == 0f
                        }.getOrDefault(false)
                    }
                    LaunchedEffect(queue) {
                        if (queue.size <= 1) return@LaunchedEffect
                        while (isActive) {
                            snapshotFlow { listState.isScrollInProgress }
                                .filter { !it }
                                .first()
                            delay(2_500L)
                            if (isActive && !listState.isScrollInProgress) {
                                val nextIndex = (listState.firstVisibleItemIndex + 1) % queue.size
                                if (isReducedMotion) {
                                    listState.scrollToItem(nextIndex)
                                } else {
                                    listState.animateScrollToItem(nextIndex)
                                }
                            }
                        }
                    }
                    LazyRow(
                        state = listState,
                        contentPadding = PaddingValues(start = 16.dp, end = 60.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        itemsIndexed(
                            items = queue,
                            key = { index, _ -> itemKeys[index] },
                            contentType = { _, _ -> "home_play_queue_classic" },
                        ) { index, song ->
                            val isCurrent = if (activeIndex >= 0) index == activeIndex else song.id == currentSongId
                            HomePlayQueueClassicCard(
                                song = song,
                                isCurrentSong = isCurrent,
                                isPlaybackPlaying = isCurrent && isPlaybackPlaying,
                                onArtworkClick = { onArtworkClick(song, isCurrent) },
                                onTextClick = { onTextClick(song) },
                                onRemoveClick = { onRemoveSong(song.id) },
                            )
                        }
                    }
                }

                HomePlayQueueDisplayMode.UNCONTAINED -> {
                    val uncontainedShape = remember { AbsoluteSmoothCornerShape(24.dp, 80) }
                    LazyRow(
                        state = listState,
                        contentPadding = PaddingValues(start = 16.dp, end = 76.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        itemsIndexed(
                            items = queue,
                            key = { index, _ -> itemKeys[index] },
                            contentType = { _, _ -> "home_play_queue_uncontained" },
                        ) { index, song ->
                            val isCurrent = if (activeIndex >= 0) index == activeIndex else song.id == currentSongId
                            HomePlayQueueUncontainedCard(
                                song = song,
                                shape = uncontainedShape,
                                isCurrentSong = isCurrent,
                                isPlaybackPlaying = isCurrent && isPlaybackPlaying,
                                onArtworkClick = { onArtworkClick(song, isCurrent) },
                                onTextClick = { onTextClick(song) },
                                onRemoveClick = { onRemoveSong(song.id) },
                                modifier = Modifier.graphicsLayer {
                                    val layoutInfo = listState.layoutInfo
                                    val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == itemKeys[index] }
                                    if (itemInfo != null) {
                                        val viewportWidth = (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset).coerceAtLeast(1)
                                        val itemCenter = itemInfo.offset + itemInfo.size / 2f
                                        val fraction = (itemCenter / viewportWidth.toFloat()).coerceIn(0f, 1f)
                                        val scale = if (fraction > 0.6f) 1f - (fraction - 0.6f) * 0.28f else 1f
                                        scaleX = scale
                                        scaleY = scale
                                        alpha = 0.7f + 0.3f * scale
                                    } else {
                                        scaleX = 0.88f
                                        scaleY = 0.88f
                                        alpha = 0.7f
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueCardActionButton(
    isCurrentSong: Boolean,
    isPlaybackPlaying: Boolean,
    colors: ExploreCardColors,
    shape: androidx.compose.ui.graphics.Shape,
    size: Dp,
    iconSize: Dp,
    activeContainer: Color = colors.accent,
    activeContent: Color = colors.onAccent,
    onPlayClick: () -> Unit,
    onRemoveClick: () -> Unit,
) {
    Surface(
        onClick = if (isCurrentSong) onPlayClick else onRemoveClick,
        shape = shape,
        color = if (isCurrentSong) activeContainer else colors.content.copy(alpha = 0.14f),
        contentColor = if (isCurrentSong) activeContent else colors.content,
        modifier = Modifier.size(size),
    ) {
        Box(contentAlignment = Alignment.Center) {
            when {
                isCurrentSong && isPlaybackPlaying -> {
                    PlayingEqIcon(
                        modifier = Modifier.size(width = 14.dp, height = 12.dp),
                        color = activeContent,
                        isPlaying = true,
                    )
                }
                isCurrentSong -> {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.cd_play),
                        modifier = Modifier.size(iconSize),
                    )
                }
                else -> {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.home_play_queue_remove_cd),
                        modifier = Modifier.size(iconSize * 0.85f),
                    )
                }
            }
        }
    }
}

@Composable
private fun QueueStatusOrRemoveBadge(
    isCurrentSong: Boolean,
    isPlaybackPlaying: Boolean,
    onRemoveClick: () -> Unit,
    modifier: Modifier = Modifier,
    colors: ExploreCardColors? = null,
) {
    if (isCurrentSong) {
        Surface(
            shape = CircleShape,
            color = colors?.accent ?: MaterialTheme.colorScheme.primary,
            modifier = modifier.size(28.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (isPlaybackPlaying) {
                    PlayingEqIcon(
                        modifier = Modifier.size(width = 14.dp, height = 12.dp),
                        color = colors?.onAccent ?: MaterialTheme.colorScheme.onPrimary,
                        isPlaying = true,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.home_play_queue_playing_cd),
                        tint = colors?.onAccent ?: MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    } else {
        Surface(
            onClick = onRemoveClick,
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.62f),
            modifier = modifier.size(28.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.home_play_queue_remove_cd),
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun HomePlayQueueCard(
    song: Song,
    isCurrentSong: Boolean,
    isPlaybackPlaying: Boolean,
    onArtworkClick: () -> Unit,
    onTextClick: () -> Unit,
    onRemoveClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor = if (isCurrentSong) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    val borderStroke = if (isCurrentSong) {
        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))
    } else null

    Card(
        shape = RoundedCornerShape(HomePlayQueueCardRadius),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = borderStroke,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = modifier.width(HomePlayQueueCardWidth),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(HomePlayQueueArtRadius))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable(onClick = onArtworkClick),
            ) {
                SmartImage(
                    model = song.albumArtUriString,
                    contentDescription = song.title,
                    contentScale = ContentScale.Crop,
                    targetSize = Size(512, 512),
                    allowHardware = false,
                    modifier = Modifier.fillMaxSize(),
                )
                QueueStatusOrRemoveBadge(
                    isCurrentSong = isCurrentSong,
                    isPlaybackPlaying = isPlaybackPlaying,
                    onRemoveClick = onRemoveClick,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp),
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onTextClick)
                    .padding(start = 10.dp, end = 10.dp, top = 2.dp, bottom = 10.dp),
            ) {
                AutoScrollingText(
                    text = song.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = if (isCurrentSong) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (isCurrentSong) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    ),
                    role = ScrollingTextRole.CARD,
                    gradientWidth = 12.dp,
                )
                Spacer(Modifier.height(2.dp))
                AutoScrollingText(
                    text = song.displayArtist,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    role = ScrollingTextRole.CARD,
                    gradientWidth = 12.dp,
                )
            }
        }
    }
}

@Composable
private fun HomePlayQueueTintedSquareCard(
    song: Song,
    isCurrentSong: Boolean,
    isPlaybackPlaying: Boolean,
    onArtworkClick: () -> Unit,
    onTextClick: () -> Unit,
    onRemoveClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = rememberExploreCardColors(song.albumArtUriString)
    val shape = RoundedCornerShape(if (isCurrentSong) 28.dp else 22.dp)
    Column(
        modifier = modifier
            .width(HomePlayQueueSquareCardArtSize + 16.dp)
            .clip(shape)
            .background(colors.container)
            .padding(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(HomePlayQueueSquareCardArtSize)
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onArtworkClick),
        ) {
            SmartImage(
                model = song.albumArtUriString,
                contentDescription = song.title,
                contentScale = ContentScale.Crop,
                targetSize = Size(512, 512),
                allowHardware = false,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onTextClick)
                .padding(start = 6.dp, top = 8.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                AutoScrollingText(
                    text = song.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = colors.content,
                    ),
                    role = ScrollingTextRole.CARD,
                    gradientWidth = 10.dp,
                )
                AutoScrollingText(
                    text = song.displayArtist,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = colors.subContent,
                    ),
                    role = ScrollingTextRole.CARD,
                    gradientWidth = 10.dp,
                )
            }
            Spacer(Modifier.width(6.dp))
            QueueCardActionButton(
                isCurrentSong = isCurrentSong,
                isPlaybackPlaying = isPlaybackPlaying,
                colors = colors,
                shape = CircleShape,
                size = 38.dp,
                iconSize = 22.dp,
                onPlayClick = onArtworkClick,
                onRemoveClick = onRemoveClick,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CarouselItemScope.HomePlayQueueM3MultiBrowseItem(
    song: Song,
    isCurrentSong: Boolean,
    isPlaybackPlaying: Boolean,
    onArtworkClick: () -> Unit,
    onTextClick: () -> Unit,
    onRemoveClick: () -> Unit,
) {
    val colors = rememberExploreCardColors(song.albumArtUriString)
    val shape = MaterialTheme.shapes.extraLarge
    val revealed: () -> Float = {
        val info = carouselItemDrawInfo
        val range = (info.maxSize - info.minSize).coerceAtLeast(1f)
        ((info.size - info.minSize) / range).coerceIn(0f, 1f)
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .maskClip(shape)
            .maskBorder(
                BorderStroke(
                    width = if (isCurrentSong) 1.5.dp else 1.dp,
                    color = colors.accent.copy(alpha = if (isCurrentSong) 0.7f else 0.3f),
                ),
                shape,
            )
            .background(colors.container),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, top = 10.dp)
                .clip(RoundedCornerShape(22.dp))
                .clickable(onClick = onArtworkClick),
        ) {
            SmartImage(
                model = song.albumArtUriString,
                contentDescription = song.title,
                contentScale = ContentScale.Crop,
                targetSize = Size(720, 720),
                allowHardware = false,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(74.dp)
                .graphicsLayer { alpha = revealed() }
                .clickable(onClick = onTextClick)
                .padding(start = 14.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                AutoScrollingText(
                    text = song.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = colors.content,
                    ),
                    role = ScrollingTextRole.CARD,
                    gradientWidth = 10.dp,
                )
                AutoScrollingText(
                    text = song.displayArtist,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = colors.subContent,
                    ),
                    role = ScrollingTextRole.CARD,
                    gradientWidth = 10.dp,
                )
            }
            Spacer(Modifier.width(8.dp))
            QueueCardActionButton(
                isCurrentSong = isCurrentSong,
                isPlaybackPlaying = isPlaybackPlaying,
                colors = colors,
                shape = CircleShape,
                size = 44.dp,
                iconSize = 24.dp,
                onPlayClick = onArtworkClick,
                onRemoveClick = onRemoveClick,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CarouselItemScope.HomePlayQueueM3HeroItem(
    song: Song,
    isCurrentSong: Boolean,
    isPlaybackPlaying: Boolean,
    onArtworkClick: () -> Unit,
    onTextClick: () -> Unit,
    onRemoveClick: () -> Unit,
) {
    val revealed: () -> Float = {
        val info = carouselItemDrawInfo
        val range = (info.maxSize - info.minSize).coerceAtLeast(1f)
        ((info.size - info.minSize) / range).coerceIn(0f, 1f)
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .maskClip(MaterialTheme.shapes.extraLarge)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onArtworkClick),
    ) {
        SmartImage(
            model = song.albumArtUriString,
            contentDescription = song.title,
            contentScale = ContentScale.Crop,
            targetSize = Size(720, 720),
            allowHardware = false,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.45f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.78f),
                    )
                )
                .graphicsLayer { alpha = revealed() },
        )
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
                .graphicsLayer { alpha = revealed() },
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            QueueStatusOrRemoveBadge(
                isCurrentSong = isCurrentSong,
                isPlaybackPlaying = isPlaybackPlaying,
                onRemoveClick = onRemoveClick,
            )
        }
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .graphicsLayer { alpha = revealed() }
                .clickable(onClick = onTextClick)
                .padding(start = 14.dp, end = 6.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                AutoScrollingText(
                    text = song.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    ),
                    role = ScrollingTextRole.CARD,
                    gradientWidth = 10.dp,
                )
                AutoScrollingText(
                    text = song.displayArtist,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = Color.White.copy(alpha = 0.8f),
                    ),
                    role = ScrollingTextRole.CARD,
                    gradientWidth = 10.dp,
                )
            }
            IconButton(onClick = onTextClick, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Song options",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun HomePlayQueueSplitCard(
    song: Song,
    isCurrentSong: Boolean,
    isPlaybackPlaying: Boolean,
    onArtworkClick: () -> Unit,
    onTextClick: () -> Unit,
    onRemoveClick: () -> Unit,
) {
    val colors = rememberExploreCardColors(song.albumArtUriString)
    val shape = if (isCurrentSong) {
        RoundedCornerShape(26.dp)
    } else {
        RoundedCornerShape(topStart = 24.dp, topEnd = 12.dp, bottomEnd = 24.dp, bottomStart = 12.dp)
    }
    Row(
        modifier = Modifier
            .width(268.dp)
            .height(140.dp)
            .clip(shape)
            .background(colors.container),
    ) {
        Column(
            modifier = Modifier
                .weight(0.54f)
                .fillMaxSize()
                .clickable(onClick = onTextClick)
                .padding(start = 14.dp, top = 14.dp, end = 8.dp, bottom = 12.dp),
        ) {
            AutoScrollingText(
                text = song.title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = colors.content,
                ),
                role = ScrollingTextRole.CARD,
                gradientWidth = 10.dp,
            )
            Spacer(Modifier.height(2.dp))
            AutoScrollingText(
                text = song.displayArtist,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = colors.subContent,
                ),
                role = ScrollingTextRole.CARD,
                gradientWidth = 10.dp,
            )
            Spacer(Modifier.weight(1f))
            QueueCardActionButton(
                isCurrentSong = isCurrentSong,
                isPlaybackPlaying = isPlaybackPlaying,
                colors = colors,
                shape = RoundedCornerShape(12.dp),
                size = 36.dp,
                iconSize = 20.dp,
                activeContainer = colors.content,
                activeContent = colors.container,
                onPlayClick = onArtworkClick,
                onRemoveClick = onRemoveClick,
            )
        }
        Box(
            modifier = Modifier
                .weight(0.46f)
                .fillMaxSize()
                .clickable(onClick = onArtworkClick),
        ) {
            SmartImage(
                model = song.albumArtUriString,
                contentDescription = song.title,
                contentScale = ContentScale.Crop,
                targetSize = Size(400, 400),
                allowHardware = false,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun HomePlayQueueClassicCard(
    song: Song,
    isCurrentSong: Boolean,
    isPlaybackPlaying: Boolean,
    onArtworkClick: () -> Unit,
    onTextClick: () -> Unit,
    onRemoveClick: () -> Unit,
) {
    Column(modifier = Modifier.width(HomePlayQueueClassicCardWidth)) {
        Card(
            shape = RoundedCornerShape(20.dp),
            border = if (isCurrentSong) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier
                .size(HomePlayQueueClassicCardWidth)
                .clickable(onClick = onArtworkClick),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                SmartImage(
                    model = song.albumArtUriString,
                    contentDescription = song.title,
                    contentScale = ContentScale.Crop,
                    targetSize = Size(480, 480),
                    allowHardware = false,
                    modifier = Modifier.fillMaxSize(),
                )
                QueueStatusOrRemoveBadge(
                    isCurrentSong = isCurrentSong,
                    isPlaybackPlaying = isPlaybackPlaying,
                    onRemoveClick = onRemoveClick,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onTextClick)
                .padding(horizontal = 4.dp),
        ) {
            AutoScrollingText(
                text = song.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    color = if (isCurrentSong) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                ),
                role = ScrollingTextRole.CARD,
                gradientWidth = 10.dp,
            )
            AutoScrollingText(
                text = song.displayArtist,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                role = ScrollingTextRole.CARD,
                gradientWidth = 10.dp,
            )
        }
    }
}

@Composable
private fun HomePlayQueueUncontainedCard(
    song: Song,
    shape: AbsoluteSmoothCornerShape,
    isCurrentSong: Boolean,
    isPlaybackPlaying: Boolean,
    onArtworkClick: () -> Unit,
    onTextClick: () -> Unit,
    onRemoveClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.width(HomePlayQueueUncontainedSize)) {
        Card(
            shape = shape,
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier
                .size(HomePlayQueueUncontainedSize)
                .clickable(onClick = onArtworkClick),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                SmartImage(
                    model = song.albumArtUriString,
                    contentDescription = song.title,
                    contentScale = ContentScale.Crop,
                    targetSize = Size(512, 512),
                    allowHardware = false,
                    modifier = Modifier.fillMaxSize(),
                )
                QueueStatusOrRemoveBadge(
                    isCurrentSong = isCurrentSong,
                    isPlaybackPlaying = isPlaybackPlaying,
                    onRemoveClick = onRemoveClick,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp),
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onTextClick)
                .padding(horizontal = 4.dp),
        ) {
            AutoScrollingText(
                text = song.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    color = if (isCurrentSong) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                ),
                role = ScrollingTextRole.CARD,
                gradientWidth = 10.dp,
            )
            AutoScrollingText(
                text = song.displayArtist,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                role = ScrollingTextRole.CARD,
                gradientWidth = 10.dp,
            )
        }
    }
}
