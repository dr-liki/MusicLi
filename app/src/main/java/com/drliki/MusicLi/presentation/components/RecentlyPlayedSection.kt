package com.drliki.MusicLi.presentation.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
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
import com.drliki.MusicLi.presentation.model.RecentlyPlayedSongUiModel
import com.drliki.MusicLi.presentation.viewmodel.ThemeStateHolder
import kotlinx.collections.immutable.ImmutableList

private const val HomeRecentlyPlayedCardsLimit = 14
internal const val RecentlyPlayedSectionMinSongsToShow = 4
private val HomeRecentlyPlayedCardArtSize = 156.dp
private val HomeRecentlyPlayedDefaultContentPadding = PaddingValues(horizontal = 8.dp)

@Composable
fun RecentlyPlayedSection(
    songs: ImmutableList<RecentlyPlayedSongUiModel>,
    onSongClick: (Song) -> Unit,
    onSongLongClick: (Song) -> Unit,
    onOpenAllClick: () -> Unit,
    themeStateHolder: ThemeStateHolder,
    currentSongId: String? = null,
    isPlaybackPlaying: Boolean = false,
    albumArtPaletteStyle: AlbumArtPaletteStyle = AlbumArtPaletteStyle.default,
    contentPadding: PaddingValues = HomeRecentlyPlayedDefaultContentPadding,
    modifier: Modifier = Modifier,
) {
    val visibleSongs = remember(songs) { songs.take(HomeRecentlyPlayedCardsLimit) }
    if (visibleSongs.size < RecentlyPlayedSectionMinSongsToShow) return

    val listState = rememberLazyListState()
    val layoutDirection = LocalLayoutDirection.current
    val startPad = maxOf(16.dp, contentPadding.calculateLeftPadding(layoutDirection))
    val endPad = maxOf(48.dp, contentPadding.calculateRightPadding(layoutDirection))

    CompositionLocalProvider(LocalExplorePaletteStyle provides albumArtPaletteStyle) {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    modifier = Modifier.padding(start = 6.dp),
                    text = stringResource(R.string.presentation_batch_g_recently_played_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                FilledIconButton(
                    modifier = Modifier
                        .height(40.dp)
                        .width(64.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.secondary,
                    ),
                    onClick = onOpenAllClick,
                    enabled = visibleSongs.size >= RecentlyPlayedSectionMinSongsToShow,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            LazyRow(
                state = listState,
                contentPadding = PaddingValues(start = startPad, end = endPad),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                itemsIndexed(
                    items = visibleSongs,
                    key = { _, item -> item.song.id },
                    contentType = { _, _ -> "home_recently_played_square_card" },
                ) { index, item ->
                    val isCurrent = currentSongId == item.song.id
                    RecentlyPlayedSquareCarouselCard(
                        item = item,
                        isCurrentSong = isCurrent,
                        isPlaybackPlaying = isCurrent && isPlaybackPlaying,
                        onPlayClick = { onSongClick(item.song) },
                        onLongClick = { onSongLongClick(item.song) },
                        modifier = Modifier.graphicsLayer {
                            val layoutInfo = listState.layoutInfo
                            val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == item.song.id }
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
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentlyPlayedSquareCarouselCard(
    item: RecentlyPlayedSongUiModel,
    isCurrentSong: Boolean,
    isPlaybackPlaying: Boolean,
    onPlayClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = rememberExploreCardColors(item.song.albumArtUriString)
    val shape = RoundedCornerShape(if (isCurrentSong) 28.dp else 22.dp)

    Column(
        modifier = modifier
            .width(HomeRecentlyPlayedCardArtSize + 16.dp)
            .clip(shape)
            .background(colors.container)
            .combinedClickable(
                onLongClickLabel = stringResource(R.string.presentation_batch_b_more_options),
                onLongClick = onLongClick,
                onClick = onPlayClick,
            )
            .padding(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(HomeRecentlyPlayedCardArtSize)
                .clip(RoundedCornerShape(16.dp)),
        ) {
            SmartImage(
                model = item.song.albumArtUriString,
                contentDescription = item.song.title,
                contentScale = ContentScale.Crop,
                targetSize = Size(512, 512),
                allowHardware = false,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, top = 8.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                AutoScrollingText(
                    text = item.song.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = colors.content,
                    ),
                    role = ScrollingTextRole.CARD,
                    gradientWidth = 10.dp,
                )
                AutoScrollingText(
                    text = item.song.displayArtist,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = colors.subContent,
                    ),
                    role = ScrollingTextRole.CARD,
                    gradientWidth = 10.dp,
                )
            }
            Spacer(Modifier.width(6.dp))
            Surface(
                onClick = onPlayClick,
                shape = CircleShape,
                color = colors.accent,
                contentColor = colors.onAccent,
                modifier = Modifier.size(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isCurrentSong && isPlaybackPlaying) {
                        PlayingEqIcon(
                            modifier = Modifier.size(width = 14.dp, height = 12.dp),
                            color = colors.onAccent,
                            isPlaying = true,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.cd_play),
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }
}
