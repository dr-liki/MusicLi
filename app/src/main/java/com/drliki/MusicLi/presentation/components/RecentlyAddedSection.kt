package com.drliki.MusicLi.presentation.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.size.Size
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.data.preferences.AlbumArtPaletteStyle
import com.drliki.MusicLi.presentation.components.explore.LocalExplorePaletteStyle
import com.drliki.MusicLi.presentation.components.explore.rememberExploreCardColors
import com.drliki.MusicLi.presentation.components.subcomps.PlayingEqIcon
import kotlinx.collections.immutable.ImmutableList

private const val HomeRecentlyAddedLimit = 20
private val HomeRecentlyAddedCardArtSize = 156.dp
private val HomeRecentlyAddedArtTargetSize = Size(512, 512)

@Composable
fun RecentlyAddedSection(
    songs: ImmutableList<Song>,
    onSongClick: (Song) -> Unit,
    onSongLongClick: (Song) -> Unit,
    onPlayAllClick: () -> Unit,
    currentSongId: String? = null,
    isPlaybackPlaying: Boolean = false,
    albumArtPaletteStyle: AlbumArtPaletteStyle = AlbumArtPaletteStyle.default,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
    modifier: Modifier = Modifier
) {
    val visibleSongs = remember(songs) { songs.take(HomeRecentlyAddedLimit) }
    if (visibleSongs.isEmpty()) return

    val listState = rememberLazyListState()
    val layoutDirection = LocalLayoutDirection.current
    val startPad = maxOf(16.dp, contentPadding.calculateLeftPadding(layoutDirection))
    val endPad = maxOf(48.dp, contentPadding.calculateRightPadding(layoutDirection))

    CompositionLocalProvider(LocalExplorePaletteStyle provides albumArtPaletteStyle) {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    modifier = Modifier.padding(start = 6.dp),
                    text = stringResource(R.string.home_recently_added_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FilledIconButton(
                    modifier = Modifier
                        .height(40.dp)
                        .width(64.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.secondary
                    ),
                    onClick = onPlayAllClick
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.home_recently_added_play_cd),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            LazyRow(
                state = listState,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(start = startPad, end = endPad),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = visibleSongs,
                    key = { _, song -> song.id },
                    contentType = { _, _ -> "recently_added_square_card" }
                ) { _, song ->
                    val isCurrent = currentSongId == song.id
                    RecentlyAddedSquareCarouselCard(
                        song = song,
                        isCurrentSong = isCurrent,
                        isPlaybackPlaying = isCurrent && isPlaybackPlaying,
                        onClick = { onSongClick(song) },
                        onLongClick = { onSongLongClick(song) },
                        modifier = Modifier.graphicsLayer {
                            val layoutInfo = listState.layoutInfo
                            val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == song.id }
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
                                alpha = 0.85f
                            }
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentlyAddedSquareCarouselCard(
    song: Song,
    isCurrentSong: Boolean,
    isPlaybackPlaying: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = rememberExploreCardColors(song.albumArtUriString)
    val shape = RoundedCornerShape(if (isCurrentSong) 28.dp else 22.dp)

    Column(
        modifier = modifier
            .width(HomeRecentlyAddedCardArtSize + 16.dp)
            .clip(shape)
            .background(colors.container)
            .combinedClickable(
                onLongClickLabel = stringResource(R.string.presentation_batch_b_more_options),
                onLongClick = onLongClick,
                onClick = onClick
            )
            .padding(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(HomeRecentlyAddedCardArtSize)
                .clip(RoundedCornerShape(16.dp))
        ) {
            SmartImage(
                model = song.albumArtUriString,
                contentDescription = song.title,
                contentScale = ContentScale.Crop,
                targetSize = HomeRecentlyAddedArtTargetSize,
                allowHardware = false,
                placeholderResId = R.drawable.ic_music_placeholder,
                errorResId = R.drawable.ic_music_placeholder,
                modifier = Modifier.fillMaxSize()
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, top = 8.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                AutoScrollingText(
                    text = song.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = colors.content
                    ),
                    role = ScrollingTextRole.CARD,
                    gradientWidth = 10.dp
                )
                AutoScrollingText(
                    text = song.displayArtist,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = colors.subContent
                    ),
                    role = ScrollingTextRole.CARD,
                    gradientWidth = 10.dp
                )
            }
            Spacer(Modifier.width(6.dp))
            Surface(
                onClick = onClick,
                shape = CircleShape,
                color = colors.accent,
                contentColor = colors.onAccent,
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isCurrentSong && isPlaybackPlaying) {
                        PlayingEqIcon(
                            modifier = Modifier.size(width = 14.dp, height = 12.dp),
                            color = colors.onAccent,
                            isPlaying = true
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.cd_play),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}
