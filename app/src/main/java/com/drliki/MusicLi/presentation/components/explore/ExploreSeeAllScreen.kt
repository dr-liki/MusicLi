package com.drliki.MusicLi.presentation.components.explore

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.drliki.MusicLi.data.explore.ExploreAlbum
import com.drliki.MusicLi.data.explore.ExploreArtist
import com.drliki.MusicLi.data.explore.ExploreDownloadItem
import com.drliki.MusicLi.data.explore.ExplorePlaylist
import com.drliki.MusicLi.data.explore.ExploreSong
import com.drliki.MusicLi.presentation.viewmodel.ExploreSeeAllKind
import com.drliki.MusicLi.presentation.viewmodel.ExploreSeeAllState
import com.drliki.MusicLi.ui.theme.RoundedSans
import java.util.Calendar

private enum class SeeAllSort(val label: String) {
    DEFAULT("Default"),
    TITLE("A–Z"),
    YEAR("Year"),
}

private data class SeeAllEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val artworkUrl: String?,
    val badge: String? = null,
    val year: Int = 0,
    val isArtist: Boolean = false,
    val isCurrent: Boolean = false,
    val isPlaying: Boolean = false,
    val onClick: () -> Unit,
    val onMoreClick: (() -> Unit)? = null,
)

/**
 * Full-screen Mornye-inspired "See All" destination with a collapsing FeedWall cover collage
 * header, dynamic tint, FeedMosaic ↔ List toggle, FeedPodium for ranked songs/charts,
 * inline search/sort controls, and load-more pagination.
 */
@Composable
fun ExploreSeeAllScreen(
    state: ExploreSeeAllState,
    downloads: List<ExploreDownloadItem>,
    downloadedIds: Set<String>,
    currentPlayingSaavnId: String?,
    activeQueueId: String,
    isPlayerPlaying: Boolean,
    onBack: () -> Unit,
    onLoadMore: () -> Unit,
    onSongClick: (List<ExploreSong>, ExploreSong) -> Unit,
    onSongDownload: (ExploreSong) -> Unit,
    onSongAddToPlaylist: (ExploreSong) -> Unit,
    onSongMoreClick: (ExploreSong) -> Unit = onSongAddToPlaylist,
    onShuffleAllSongs: (List<ExploreSong>) -> Unit,
    onDownloadAllSongs: (List<ExploreSong>) -> Unit,
    onAlbumClick: (ExploreAlbum) -> Unit,
    onPlaylistClick: (ExplorePlaylist) -> Unit,
    onArtistClick: (ExploreArtist) -> Unit,
) {
    BackHandler(onBack = onBack)

    val currentYear = remember { Calendar.getInstance().get(Calendar.YEAR) }
    var isMosaic by remember(state.kind) { mutableStateOf(state.kind != ExploreSeeAllKind.SONGS) }
    var showSearch by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(SeeAllSort.DEFAULT) }

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listState = rememberLazyListState()

    val heroArtwork = remember(state) {
        state.songs.firstOrNull()?.artworkUrl
            ?: state.albums.firstOrNull()?.artworkUrl
            ?: state.playlists.firstOrNull()?.artworkUrl
            ?: state.artists.firstOrNull()?.artworkUrl
    }
    val wallArtworks = remember(state) {
        (state.songs.mapNotNull { it.artworkUrl } +
            state.albums.mapNotNull { it.artworkUrl } +
            state.playlists.mapNotNull { it.artworkUrl } +
            state.artists.mapNotNull { it.artworkUrl })
            .distinct()
            .take(18)
    }
    val tintColors = rememberExploreCardColors(heroArtwork)

    val filteredSongs = remember(state.songs, query, sort) {
        val q = query.trim()
        val base = if (q.isEmpty()) state.songs else state.songs.filter {
            it.title.contains(q, true) || it.artist.contains(q, true) || it.albumName.contains(q, true)
        }
        when (sort) {
            SeeAllSort.TITLE -> base.sortedBy { it.title.lowercase() }
            SeeAllSort.YEAR -> base.sortedByDescending { it.year }
            SeeAllSort.DEFAULT -> base
        }
    }

    val entries: List<SeeAllEntry> = remember(state, query, sort, currentYear, activeQueueId, isPlayerPlaying) {
        val q = query.trim()
        val raw = when (state.kind) {
            ExploreSeeAllKind.ALBUMS -> state.albums.map { album ->
                val isCurrent = activeQueueId.contains(album.id)
                SeeAllEntry(
                    id = "alb_${album.id}",
                    title = album.title,
                    subtitle = album.artist,
                    artworkUrl = album.artworkUrl,
                    badge = album.year.takeIf { it >= currentYear }?.let { "NEW" },
                    year = album.year,
                    isCurrent = isCurrent,
                    isPlaying = isCurrent && isPlayerPlaying,
                    onClick = { onAlbumClick(album) },
                )
            }
            ExploreSeeAllKind.PLAYLISTS -> state.playlists.map { pl ->
                val isCurrent = activeQueueId.contains(pl.id)
                SeeAllEntry(
                    id = "pl_${pl.id}",
                    title = pl.title,
                    subtitle = pl.subtitle,
                    artworkUrl = pl.artworkUrl,
                    badge = "MIX",
                    isCurrent = isCurrent,
                    isPlaying = isCurrent && isPlayerPlaying,
                    onClick = { onPlaylistClick(pl) },
                )
            }
            ExploreSeeAllKind.ARTISTS -> state.artists.map { artist ->
                SeeAllEntry(
                    id = "art_${artist.id}",
                    title = artist.name,
                    subtitle = artist.role,
                    artworkUrl = artist.artworkUrl,
                    isArtist = true,
                    onClick = { onArtistClick(artist) },
                )
            }
            ExploreSeeAllKind.MOOD -> {
                state.playlists.map { pl ->
                    SeeAllEntry(
                        id = "mpl_${pl.id}",
                        title = pl.title,
                        subtitle = pl.subtitle,
                        artworkUrl = pl.artworkUrl,
                        badge = "MIX",
                        onClick = { onPlaylistClick(pl) },
                    )
                } + state.albums.map { alb ->
                    SeeAllEntry(
                        id = "malb_${alb.id}",
                        title = alb.title,
                        subtitle = alb.artist,
                        artworkUrl = alb.artworkUrl,
                        year = alb.year,
                        onClick = { onAlbumClick(alb) },
                    )
                }
            }
            ExploreSeeAllKind.SONGS -> emptyList()
        }
        val filtered = if (q.isEmpty()) raw else raw.filter {
            it.title.contains(q, true) || it.subtitle.contains(q, true)
        }
        when (sort) {
            SeeAllSort.TITLE -> filtered.sortedBy { it.title.lowercase() }
            SeeAllSort.YEAR -> filtered.sortedByDescending { it.year }
            SeeAllSort.DEFAULT -> filtered
        }
    }

    val shouldLoadMore by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && last >= total - 3
        }
    }
    LaunchedEffect(shouldLoadMore, state.hasMore, state.isLoadingMore) {
        if (shouldLoadMore && state.hasMore && !state.isLoadingMore && query.isBlank()) {
            onLoadMore()
        }
    }

    val totalCountLabel = when (state.kind) {
        ExploreSeeAllKind.SONGS -> "${filteredSongs.size} songs"
        ExploreSeeAllKind.MOOD -> "${filteredSongs.size} songs · ${entries.size} collections"
        ExploreSeeAllKind.ALBUMS -> "${entries.size} albums"
        ExploreSeeAllKind.PLAYLISTS -> "${entries.size} playlists"
        ExploreSeeAllKind.ARTISTS -> "${entries.size} artists"
    }

    val collapseHeaderAlpha by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / 280f).coerceIn(0f, 1f)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = navBottom + 96.dp),
        ) {
            // Mornye FeedWall collapsing cover-collage header
            item(key = "wall_header") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(250.dp + statusTop)
                        .background(tintColors.container),
                ) {
                    if (wallArtworks.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .matchParentSize()
                                .alpha(0.5f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            repeat(3) { rowIdx ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    repeat(4) { colIdx ->
                                        val artIdx = (rowIdx * 4 + colIdx) % wallArtworks.size
                                        AsyncImage(
                                            model = wallArtworks[artIdx],
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxSize(),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        tintColors.container.copy(alpha = 0.25f),
                                        tintColors.container.copy(alpha = 0.72f),
                                        MaterialTheme.colorScheme.surface,
                                    )
                                )
                            ),
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = state.title,
                                    fontFamily = RoundedSans,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 32.sp,
                                    lineHeight = 36.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = listOfNotNull(
                                        totalCountLabel,
                                        state.subtitle.takeIf { it.isNotBlank() },
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if ((state.kind == ExploreSeeAllKind.SONGS || state.kind == ExploreSeeAllKind.MOOD) && filteredSongs.size >= 2) {
                                FilledIconButton(
                                    onClick = { onShuffleAllSongs(filteredSongs) },
                                    modifier = Modifier.size(52.dp),
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = tintColors.accent,
                                        contentColor = tintColors.onAccent,
                                    ),
                                ) {
                                    Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle")
                                }
                                FilledTonalIconButton(
                                    onClick = { onDownloadAllSongs(filteredSongs) },
                                    modifier = Modifier.size(44.dp),
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = "Download all")
                                }
                            }
                        }
                    }
                }
            }

            // Control strip: Sort chips + Mosaic/List toggle + Search toggle
            item(key = "controls") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SeeAllSort.entries.forEach { option ->
                                FilterChip(
                                    selected = sort == option,
                                    onClick = { sort = option },
                                    label = { Text(option.label) },
                                )
                            }
                        }
                        if (state.kind != ExploreSeeAllKind.SONGS) {
                            IconButton(onClick = { isMosaic = !isMosaic }) {
                                Icon(
                                    imageVector = if (isMosaic) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.Dashboard,
                                    contentDescription = if (isMosaic) "List view" else "Mosaic view",
                                )
                            }
                        }
                        IconButton(onClick = {
                            showSearch = !showSearch
                            if (!showSearch) query = ""
                        }) {
                            Icon(
                                imageVector = if (showSearch) Icons.Rounded.Close else Icons.Rounded.Search,
                                contentDescription = "Filter",
                            )
                        }
                    }
                    AnimatedVisibility(
                        visible = showSearch,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically(),
                    ) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = { Text("Filter ${state.title.lowercase()}…") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            trailingIcon = if (query.isNotEmpty()) {
                                {
                                    IconButton(onClick = { query = "" }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear", modifier = Modifier.size(18.dp))
                                    }
                                }
                            } else null,
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            if (state.isInitialLoading) {
                item(key = "initial_loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }

            // Songs podium + rows (for Songs or Mood pages)
            if (filteredSongs.isNotEmpty() && (state.kind == ExploreSeeAllKind.SONGS || state.kind == ExploreSeeAllKind.MOOD)) {
                val showPodium = filteredSongs.size > 3 && (state.isRanked || state.kind == ExploreSeeAllKind.SONGS) && sort == SeeAllSort.DEFAULT && query.isBlank()
                if (showPodium) {
                    item(key = "song_podium") {
                        ExploreFeedPodium(
                            songs = filteredSongs.take(3),
                            onSongClick = { song -> onSongClick(filteredSongs, song) },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                    }
                }
                val rows = if (showPodium) filteredSongs.drop(3) else filteredSongs
                val rankOffset = if (showPodium) 4 else 1
                itemsIndexed(rows, key = { _, s -> "sa_song_${s.id}" }) { idx, song ->
                    val dl = downloads.firstOrNull { it.song.id == song.id }
                    SeeAllSongRow(
                        song = song,
                        rank = if (state.isRanked) idx + rankOffset else null,
                        isCurrent = currentPlayingSaavnId == song.id,
                        isDownloaded = downloadedIds.contains(song.id),
                        progress = dl?.progress,
                        onClick = { onSongClick(filteredSongs, song) },
                        onDownload = { onSongDownload(song) },
                        onMoreClick = { onSongMoreClick(song) },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                    )
                }
            }

            // Mosaic or List body for Albums, Playlists, Artists, and Mood collections
            if (entries.isNotEmpty()) {
                if (state.kind == ExploreSeeAllKind.MOOD && filteredSongs.isNotEmpty()) {
                    item(key = "mood_collections_header") {
                        Text(
                            text = "Playlists & Albums",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                    }
                }
                if (isMosaic) {
                    val bands = buildMosaicBands(entries)
                    itemsIndexed(bands, key = { idx, _ -> "mosaic_band_$idx" }) { _, band ->
                        SeeAllMosaicBand(
                            band = band,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp),
                        )
                    }
                } else {
                    itemsIndexed(entries, key = { _, e -> "list_${e.id}" }) { idx, entry ->
                        val shape = when {
                            entries.size == 1 -> RoundedCornerShape(20.dp)
                            idx == 0 -> RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
                            idx == entries.lastIndex -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 20.dp, bottomEnd = 20.dp)
                            else -> RoundedCornerShape(6.dp)
                        }
                        SeeAllListRow(
                            entry = entry,
                            shape = shape,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                        )
                    }
                }
            }

            if (state.isLoadingMore) {
                item(key = "load_more") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                    }
                }
            }
        }

        // Floating sticky top bar that fades in smoothly as the FeedWall collapses
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface.copy(alpha = collapseHeaderAlpha * 0.96f))
                .padding(top = statusTop + 6.dp, bottom = 6.dp, start = 10.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledTonalIconButton(
                onClick = onBack,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = state.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .alpha(collapseHeaderAlpha),
            )
        }
    }
}

private sealed interface MosaicBandData {
    data class FeatureLeft(val hero: SeeAllEntry, val sideTop: SeeAllEntry, val sideBottom: SeeAllEntry) : MosaicBandData
    data class FeatureRight(val sideTop: SeeAllEntry, val sideBottom: SeeAllEntry, val hero: SeeAllEntry) : MosaicBandData
    data class TripleRow(val items: List<SeeAllEntry>) : MosaicBandData
}

private fun buildMosaicBands(entries: List<SeeAllEntry>): List<MosaicBandData> {
    val bands = mutableListOf<MosaicBandData>()
    var i = 0
    var flip = false
    while (i < entries.size) {
        val rem = entries.size - i
        if (rem >= 3 && (bands.isEmpty() || bands.size % 2 == 1)) {
            if (flip) {
                bands += MosaicBandData.FeatureRight(entries[i], entries[i + 1], entries[i + 2])
            } else {
                bands += MosaicBandData.FeatureLeft(entries[i], entries[i + 1], entries[i + 2])
            }
            flip = !flip
            i += 3
        } else {
            val take = minOf(3, rem)
            bands += MosaicBandData.TripleRow(entries.subList(i, i + take))
            i += take
        }
    }
    return bands
}

@Composable
private fun SeeAllMosaicBand(band: MosaicBandData, modifier: Modifier = Modifier) {
    when (band) {
        is MosaicBandData.FeatureLeft -> Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MosaicTile(entry = band.hero, large = true, modifier = Modifier.weight(2f))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MosaicTile(entry = band.sideTop, large = false, modifier = Modifier.fillMaxWidth())
                MosaicTile(entry = band.sideBottom, large = false, modifier = Modifier.fillMaxWidth())
            }
        }
        is MosaicBandData.FeatureRight -> Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MosaicTile(entry = band.sideTop, large = false, modifier = Modifier.fillMaxWidth())
                MosaicTile(entry = band.sideBottom, large = false, modifier = Modifier.fillMaxWidth())
            }
            MosaicTile(entry = band.hero, large = true, modifier = Modifier.weight(2f))
        }
        is MosaicBandData.TripleRow -> Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            band.items.forEach { entry ->
                MosaicTile(entry = entry, large = false, modifier = Modifier.weight(1f))
            }
            repeat((3 - band.items.size).coerceAtLeast(0)) {
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun MosaicTile(entry: SeeAllEntry, large: Boolean, modifier: Modifier = Modifier) {
    val colors = rememberExploreCardColors(entry.artworkUrl)
    Surface(
        shape = if (entry.isArtist) RoundedCornerShape(22.dp) else RoundedCornerShape(if (large) 20.dp else 14.dp),
        color = colors.container,
        modifier = modifier
            .clip(RoundedCornerShape(if (large) 20.dp else 14.dp))
            .clickable(onClick = entry.onClick),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
            ) {
                AsyncImage(
                    model = entry.artworkUrl,
                    contentDescription = entry.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(if (entry.isArtist) 10.dp else 0.dp)
                        .clip(if (entry.isArtist) CircleShape else RoundedCornerShape(0.dp)),
                )
                entry.badge?.takeIf { it.isNotBlank() }?.let { badge ->
                    Surface(
                        shape = CircleShape,
                        color = colors.accent,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp),
                    ) {
                        Text(
                            text = badge,
                            color = colors.onAccent,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                if (entry.isCurrent) {
                    NowPlayingBadge(
                        colors = colors,
                        isPlaying = entry.isPlaying,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.padding(horizontal = if (large) 12.dp else 8.dp, vertical = if (large) 10.dp else 6.dp),
            ) {
                Text(
                    text = entry.title,
                    style = if (large) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (entry.subtitle.isNotBlank()) {
                    Text(
                        text = entry.subtitle,
                        style = if (large) MaterialTheme.typography.bodySmall else MaterialTheme.typography.labelSmall,
                        color = colors.subContent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun SeeAllListRow(entry: SeeAllEntry, shape: RoundedCornerShape, modifier: Modifier = Modifier) {
    val colors = rememberExploreCardColors(entry.artworkUrl)
    Surface(
        shape = shape,
        color = if (entry.isCurrent) colors.container else MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = entry.onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AsyncImage(
                model = entry.artworkUrl,
                contentDescription = entry.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(48.dp)
                    .clip(if (entry.isArtist || entry.isCurrent) CircleShape else RoundedCornerShape(10.dp)),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (entry.isCurrent) colors.content else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (entry.subtitle.isNotBlank()) {
                    Text(
                        text = entry.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (entry.isCurrent) colors.subContent else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            entry.badge?.takeIf { it.isNotBlank() }?.let { badge ->
                Surface(shape = CircleShape, color = colors.accent.copy(alpha = 0.2f)) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
            entry.onMoreClick?.let { onMore ->
                IconButton(onClick = onMore) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "More options")
                }
            }
        }
    }
}

@Composable
private fun ExploreFeedPodium(
    songs: List<ExploreSong>,
    onSongClick: (ExploreSong) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (songs.size < 3) return
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PodiumCard(
            song = songs[0],
            rank = 1,
            height = 176.dp,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 6.dp),
            onClick = { onSongClick(songs[0]) },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            PodiumCard(
                song = songs[1],
                rank = 2,
                height = 148.dp,
                shape = RoundedCornerShape(6.dp),
                onClick = { onSongClick(songs[1]) },
                modifier = Modifier.weight(1f),
            )
            PodiumCard(
                song = songs[2],
                rank = 3,
                height = 148.dp,
                shape = RoundedCornerShape(6.dp),
                onClick = { onSongClick(songs[2]) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun PodiumCard(
    song: ExploreSong,
    rank: Int,
    height: androidx.compose.ui.unit.Dp,
    shape: RoundedCornerShape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = rememberExploreCardColors(song.artworkUrl)
    Box(
        modifier = modifier
            .height(height)
            .clip(shape)
            .clickable(onClick = onClick),
    ) {
        AsyncImage(
            model = song.artworkUrl ?: song.thumbnailUrl,
            contentDescription = song.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.72f),
                        )
                    )
                ),
        )
        Surface(
            shape = CircleShape,
            color = colors.accent,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp),
        ) {
            Text(
                text = "#$rank",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Black,
                color = colors.onAccent,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(12.dp),
        ) {
            Text(
                text = song.title,
                style = if (rank == 1) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = song.artist,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Surface(
            shape = CircleShape,
            color = colors.accent,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(10.dp)
                .size(if (rank == 1) 42.dp else 34.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = colors.onAccent)
            }
        }
    }
}

@Composable
private fun SeeAllSongRow(
    song: ExploreSong,
    rank: Int?,
    isCurrent: Boolean,
    isDownloaded: Boolean,
    progress: Float?,
    onClick: () -> Unit,
    onDownload: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = rememberExploreCardColors(song.artworkUrl)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isCurrent) colors.container else MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (rank != null) {
                Text(
                    text = rank.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(24.dp),
                )
            }
            AsyncImage(
                model = song.thumbnailUrl ?: song.artworkUrl,
                contentDescription = song.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(10.dp)),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isCurrent) colors.content else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = song.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isCurrent) colors.subContent else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (progress != null && !isDownloaded) {
                CircularProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                )
            } else {
                IconButton(onClick = onDownload, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.Download, contentDescription = "Download", modifier = Modifier.size(18.dp))
                }
            }
            IconButton(onClick = onMoreClick, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "More options", modifier = Modifier.size(18.dp))
            }
        }
    }
}
