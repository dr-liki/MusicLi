package com.drliki.MusicLi.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.size.Size
import com.drliki.MusicLi.data.preferences.CollagePattern

/**
 * Shared artwork surface for grouped library entities (Years & Genres).
 *
 * Renders `0` artworks via [emptyContent], `1` artwork full-bleed, `2–3` artworks as a split
 * tile grid, and `4–9` artworks as a tilted diagonal 3×3 collage matching MusicLi's Expressive
 * library look, with an optional bottom-right quick-play badge.
 */
@Composable
fun HybridMosaicArtwork(
    artworkUris: List<String>,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    backdropColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    tileGap: Dp = 2.dp,
    tileCornerRadius: Dp = 8.dp,
    tiltDegrees: Float = -11f,
    collageScale: Float = 1.28f,
    targetTileSize: Size = Size(160, 160),
    showQuickPlay: Boolean = false,
    onQuickPlayClick: (() -> Unit)? = null,
    quickPlayContentDescription: String? = null,
    emptyContent: @Composable BoxScope.() -> Unit
) {
    val distinctArts = remember(artworkUris) {
        artworkUris.asSequence()
            .filter { it.isNotBlank() }
            .distinct()
            .take(9)
            .toList()
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(backdropColor),
        contentAlignment = Alignment.Center
    ) {
        when (distinctArts.size) {
            0 -> emptyContent()
            1 -> {
                SmartImage(
                    model = distinctArts[0],
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    targetSize = Size(320, 320),
                    modifier = Modifier.fillMaxSize()
                )
            }
            2 -> {
                val cellShape = RoundedCornerShape(tileCornerRadius)
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(tileGap),
                    horizontalArrangement = Arrangement.spacedBy(tileGap)
                ) {
                    SmartImage(
                        model = distinctArts[0],
                        contentDescription = contentDescription,
                        contentScale = ContentScale.Crop,
                        targetSize = Size(200, 320),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(cellShape)
                    )
                    SmartImage(
                        model = distinctArts[1],
                        contentDescription = contentDescription,
                        contentScale = ContentScale.Crop,
                        targetSize = Size(200, 320),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(cellShape)
                    )
                }
            }
            3 -> {
                val cellShape = RoundedCornerShape(tileCornerRadius)
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(tileGap),
                    horizontalArrangement = Arrangement.spacedBy(tileGap)
                ) {
                    SmartImage(
                        model = distinctArts[0],
                        contentDescription = contentDescription,
                        contentScale = ContentScale.Crop,
                        targetSize = Size(220, 320),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(cellShape)
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(tileGap)
                    ) {
                        SmartImage(
                            model = distinctArts[1],
                            contentDescription = contentDescription,
                            contentScale = ContentScale.Crop,
                            targetSize = targetTileSize,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clip(cellShape)
                        )
                        SmartImage(
                            model = distinctArts[2],
                            contentDescription = contentDescription,
                            contentScale = ContentScale.Crop,
                            targetSize = targetTileSize,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clip(cellShape)
                        )
                    }
                }
            }
            else -> {
                val cellShape = RoundedCornerShape(tileCornerRadius)
                val count = distinctArts.size
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            rotationZ = tiltDegrees
                            scaleX = collageScale
                            scaleY = collageScale
                        }
                        .padding(tileGap),
                    verticalArrangement = Arrangement.spacedBy(tileGap)
                ) {
                    for (row in 0 until 3) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(tileGap)
                        ) {
                            for (col in 0 until 3) {
                                val artIndex = mosaicCellArtIndex(row = row, col = col, artCount = count)
                                SmartImage(
                                    model = distinctArts[artIndex],
                                    contentDescription = if (row == 1 && col == 1) contentDescription else null,
                                    contentScale = ContentScale.Crop,
                                    targetSize = targetTileSize,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(cellShape)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showQuickPlay && onQuickPlayClick != null) {
            IconButton(
                onClick = onQuickPlayClick,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = Color.Black.copy(alpha = 0.56f),
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .size(28.dp)
                    .clip(CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = quickPlayContentDescription,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/** Picks deterministic cell artwork indices so vertical neighbors never repeat when 4..9 covers exist. */
internal fun mosaicCellArtIndex(row: Int, col: Int, artCount: Int): Int {
    if (artCount <= 0) return 0
    val raw = row * 3 + col
    // Shift subsequent rows when count is divisible by 3 (e.g., 6) so columns don't align vertically.
    val rowOffset = if (artCount in 4..8 && artCount % 3 == 0) row else 0
    return (raw + rowOffset) % artCount
}
