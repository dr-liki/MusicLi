package com.drliki.MusicLi.presentation.components.explore

import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.drliki.MusicLi.data.model.Playlist
import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.data.model.isSmartPlaylist
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private data class FlyingCoverAnim(
    val id: Long,
    val artworkUrl: String?,
    val start: Offset,
    val end: Offset,
    val progress: Animatable<Float, *> = Animatable(0f),
)

/**
 * Mornye-inspired "Add to playlist" pocket sheet for Explore tracks:
 * - Dynamic artwork-tinted sheet
 * - Compact header with inline search toggle (when > 6 playlists) and stacked PocketHand preview
 * - Dipped-edge square playlist pocket cards with peeking covers
 * - Instant single-tap add/remove (no bottom Save button) with flying-cover animation
 *   (gracefully skipped when reduced motion / animator scale == 0)
 * - "+ New playlist" pocket morphing into an inline naming form with smart suggestions
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExplorePlaylistPocketSheet(
    playlists: List<Playlist>,
    songs: List<Song>,
    onAddSongsToPlaylist: (playlistId: String, songs: List<Song>) -> Unit,
    onRemoveSongsFromPlaylist: (playlistId: String, songIds: List<String>) -> Unit,
    onCreateExplorePlaylist: (name: String, songs: List<Song>) -> Unit,
    onDismiss: () -> Unit,
) {
    if (songs.isEmpty()) return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val reducedMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }

    val primaryArt = songs.firstOrNull()?.albumArtUriString
    val tint = rememberExploreCardColors(primaryArt)

    val editablePlaylists = remember(playlists) {
        playlists.filterNot { it.isSmartPlaylist }
            .sortedByDescending { it.lastModified }
    }
    val songIds = remember(songs) { songs.map { it.id }.toSet() }

    // Local optimistic membership state so toggles feel instant
    val optimisticCounts = remember(editablePlaylists, songIds) {
        mutableStateMapOf<String, Int>().apply {
            editablePlaylists.forEach { pl ->
                put(pl.id, pl.songIds.count { it in songIds })
            }
        }
    }

    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var isNamingNew by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }

    var sheetOrigin by remember { mutableStateOf(Offset.Zero) }
    var handCenter by remember { mutableStateOf(Offset.Zero) }
    val pocketCenters = remember { mutableMapOf<String, Offset>() }
    var activeFlight by remember { mutableStateOf<FlyingCoverAnim?>(null) }

    val filteredPlaylists = remember(editablePlaylists, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) editablePlaylists
        else editablePlaylists.filter { it.name.lowercase().contains(q) }
    }

    val nameIdeas = remember(songs, editablePlaylists) {
        val existing = editablePlaylists.mapTo(HashSet()) { it.name.trim().lowercase() }
        val month = SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date())
        buildList {
            songs.firstOrNull()?.displayArtist?.takeIf { it.isNotBlank() && songs.all { s -> s.displayArtist == it } }?.let(::add)
            songs.firstOrNull()?.album?.takeIf { it.isNotBlank() && songs.all { s -> s.album == it } }?.let(::add)
            add(month)
        }.filter { it.trim().lowercase() !in existing }.distinct().take(3)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tint.container,
        contentColor = tint.content,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { sheetOrigin = it.positionInRoot() },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 340.dp, max = 640.dp)
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Header: Title + subtitle | Search icon (if > 6) | PocketHand preview
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (isNamingNew) {
                        IconButton(onClick = { isNamingNew = false }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = tint.content)
                        }
                    }
                    if (showSearch && !isNamingNew) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Find playlist…") },
                            singleLine = true,
                            shape = CircleShape,
                            trailingIcon = {
                                IconButton(onClick = {
                                    if (searchQuery.isNotEmpty()) searchQuery = "" else showSearch = false
                                }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Close search")
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isNamingNew) "New playlist" else "Add to playlist",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = tint.content,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (songs.size == 1) songs.first().title else "${songs.size} songs",
                                style = MaterialTheme.typography.bodyMedium,
                                color = tint.subContent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (!isNamingNew && !showSearch && editablePlaylists.size > 6) {
                        FilledTonalIconButton(
                            onClick = { showSearch = true },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = tint.content.copy(alpha = 0.14f),
                                contentColor = tint.content,
                            ),
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = "Find playlist")
                        }
                    }
                    PocketHandPreview(
                        songs = songs,
                        modifier = Modifier.onGloballyPositioned { coords ->
                            val pos = coords.positionInRoot()
                            handCenter = Offset(
                                pos.x + coords.size.width / 2f,
                                pos.y + coords.size.height / 2f,
                            )
                        },
                    )
                }

                AnimatedContent(
                    targetState = isNamingNew,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                    label = "pocket_mode_swap",
                ) { naming ->
                    if (naming) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            OutlinedTextField(
                                value = newName,
                                onValueChange = { newName = it },
                                label = { Text("Playlist name") },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        val clean = newName.trim()
                                        if (clean.isNotEmpty()) {
                                            onCreateExplorePlaylist(clean, songs)
                                            onDismiss()
                                        }
                                    }
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (nameIdeas.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    nameIdeas.forEach { idea ->
                                        FilterChip(
                                            selected = newName == idea,
                                            onClick = { newName = idea },
                                            label = { Text(idea) },
                                        )
                                    }
                                }
                            }
                            Button(
                                onClick = {
                                    val clean = newName.trim()
                                    if (clean.isNotEmpty()) {
                                        onCreateExplorePlaylist(clean, songs)
                                        onDismiss()
                                    }
                                },
                                enabled = newName.isNotBlank(),
                                shape = CircleShape,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                            ) {
                                Text("Create & add")
                            }
                        }
                    } else {
                        // Grid of dipped-edge playlist pockets (+ New playlist first when browsing, last while searching)
                        val showNewFirst = searchQuery.isBlank()
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(top = 6.dp, bottom = 12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (showNewFirst) {
                                item(key = "__new_first__") {
                                    NewPlaylistPocketCard(
                                        tint = tint,
                                        onClick = {
                                            newName = searchQuery.trim().ifBlank { nameIdeas.firstOrNull().orEmpty() }
                                            isNamingNew = true
                                        },
                                    )
                                }
                            }
                            items(filteredPlaylists, key = { it.id }) { playlist ->
                                val heldCount = optimisticCounts[playlist.id] ?: playlist.songIds.count { it in songIds }
                                val isAllHeld = heldCount >= songs.size && songs.isNotEmpty()
                                val isPartial = heldCount in 1 until songs.size
                                PlaylistPocketCard(
                                    playlist = playlist,
                                    isAllHeld = isAllHeld,
                                    partialLabel = if (isPartial) "$heldCount/${songs.size}" else null,
                                    tint = tint,
                                    onPositioned = { center -> pocketCenters[playlist.id] = center },
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (isAllHeld) {
                                            optimisticCounts[playlist.id] = 0
                                            onRemoveSongsFromPlaylist(playlist.id, songs.map { it.id })
                                        } else {
                                            optimisticCounts[playlist.id] = songs.size
                                            onAddSongsToPlaylist(playlist.id, songs)
                                            val dest = pocketCenters[playlist.id]
                                            if (!reducedMotion && dest != null && handCenter != Offset.Zero) {
                                                val anim = FlyingCoverAnim(
                                                    id = System.nanoTime(),
                                                    artworkUrl = primaryArt,
                                                    start = handCenter - sheetOrigin,
                                                    end = dest - sheetOrigin,
                                                )
                                                activeFlight = anim
                                                scope.launch {
                                                    anim.progress.animateTo(
                                                        targetValue = 1f,
                                                        animationSpec = spring(
                                                            dampingRatio = 0.78f,
                                                            stiffness = Spring.StiffnessMediumLow,
                                                        ),
                                                    )
                                                    if (activeFlight?.id == anim.id) activeFlight = null
                                                }
                                            }
                                        }
                                    },
                                )
                            }
                            if (!showNewFirst) {
                                item(key = "__new_last__") {
                                    NewPlaylistPocketCard(
                                        tint = tint,
                                        onClick = {
                                            newName = searchQuery.trim()
                                            isNamingNew = true
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Flying cover overlay (Mornye parabolic flight from PocketHand into target pocket)
            activeFlight?.let { flight ->
                val t = flight.progress.value
                val x = flight.start.x + (flight.end.x - flight.start.x) * t
                val arc = -kotlin.math.sin(t * Math.PI).toFloat() * with(density) { 42.dp.toPx() }
                val y = flight.start.y + (flight.end.y - flight.start.y) * t + arc
                val scale = 1f - 0.35f * t
                Box(
                    modifier = Modifier
                        .offset { IntOffset((x - 24.dp.toPx()).roundToInt(), (y - 24.dp.toPx()).roundToInt()) }
                        .size(48.dp)
                        .scale(scale)
                        .rotate(10f * kotlin.math.sin(t * Math.PI).toFloat())
                        .clip(RoundedCornerShape(10.dp))
                        .background(tint.accent),
                ) {
                    AsyncImage(
                        model = flight.artworkUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

@Composable
private fun PocketHandPreview(songs: List<Song>, modifier: Modifier = Modifier) {
    val shown = songs.take(3)
    Box(
        modifier = modifier.size(width = 52.dp, height = 44.dp),
        contentAlignment = Alignment.Center,
    ) {
        shown.forEachIndexed { idx, song ->
            val reverseIdx = shown.lastIndex - idx
            val rotation = when (reverseIdx) {
                0 -> -4f
                1 -> 6f
                else -> -12f
            }
            val offsetX = (reverseIdx * 4).dp
            val offsetY = (reverseIdx * -2).dp
            Box(
                modifier = Modifier
                    .offset(x = offsetX, y = offsetY)
                    .size(36.dp)
                    .rotate(rotation)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) {
                if (!song.albumArtUriString.isNullOrBlank()) {
                    AsyncImage(
                        model = song.albumArtUriString,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun NewPlaylistPocketCard(
    tint: ExploreCardColors,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            contentAlignment = Alignment.Center,
        ) {
            PocketFrontShape(color = tint.content.copy(alpha = 0.14f))
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "New playlist",
                tint = tint.content,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .size(30.dp),
            )
        }
        Text(
            text = "New playlist",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = tint.content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PlaylistPocketCard(
    playlist: Playlist,
    isAllHeld: Boolean,
    partialLabel: String?,
    tint: ExploreCardColors,
    onPositioned: (Offset) -> Unit,
    onClick: () -> Unit,
) {
    val pocketColor = if (isAllHeld) tint.accent else tint.content.copy(alpha = 0.14f)
    val contentOnPocket = if (isAllHeld) tint.onAccent else tint.content

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .onGloballyPositioned { coords ->
                val p = coords.positionInRoot()
                onPositioned(Offset(p.x + coords.size.width / 2f, p.y + coords.size.height / 2f))
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
        ) {
            // Peeking artwork behind the dipped pocket upper edge
            if (!playlist.coverImageUri.isNullOrBlank()) {
                AsyncImage(
                    model = playlist.coverImageUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 12.dp, vertical = 2.dp)
                        .fillMaxWidth()
                        .aspectRatio(1.1f)
                        .clip(RoundedCornerShape(10.dp)),
                )
            }
            // Dipped pocket front
            PocketFrontShape(
                color = if (!playlist.coverImageUri.isNullOrBlank() && !isAllHeld) {
                    tint.container.copy(alpha = 0.88f)
                } else {
                    pocketColor
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .aspectRatio(1.12f),
            )
            // Song count / Explore tag inside pocket front
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (playlist.source.equals("EXPLORE", ignoreCase = true)) {
                    Text(
                        text = "EXPLORE",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Black,
                        color = contentOnPocket.copy(alpha = 0.72f),
                    )
                }
                Text(
                    text = "${playlist.songIds.size}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = contentOnPocket,
                )
            }
            if (isAllHeld) {
                Surface(
                    shape = CircleShape,
                    color = tint.content,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(22.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = tint.container, modifier = Modifier.size(14.dp))
                    }
                }
            } else if (partialLabel != null) {
                Surface(
                    shape = CircleShape,
                    color = tint.accent,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp),
                ) {
                    Text(
                        text = partialLabel,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = tint.onAccent,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
        }
        Text(
            text = playlist.name,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = tint.content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Curved dipped-upper-edge pocket silhouette inspired by Mornye's PlaylistPocket. */
@Composable
private fun PocketFrontShape(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val r = w * 0.16f
        val dipDepth = h * 0.16f
        val dipHalfW = w * 0.28f
        val path = Path().apply {
            moveTo(0f, r)
            quadraticTo(0f, 0f, r, 0f)
            lineTo(w / 2f - dipHalfW, 0f)
            cubicTo(
                w / 2f - dipHalfW * 0.45f, 0f,
                w / 2f - dipHalfW * 0.35f, dipDepth,
                w / 2f, dipDepth,
            )
            cubicTo(
                w / 2f + dipHalfW * 0.35f, dipDepth,
                w / 2f + dipHalfW * 0.45f, 0f,
                w / 2f + dipHalfW, 0f,
            )
            lineTo(w - r, 0f)
            quadraticTo(w, 0f, w, r)
            lineTo(w, h - r)
            quadraticTo(w, h, w - r, h)
            lineTo(r, h)
            quadraticTo(0f, h, 0f, h - r)
            close()
        }
        drawPath(path = path, color = color)
    }
}
