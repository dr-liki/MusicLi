package com.drliki.MusicLi.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.model.YearGroup
import com.drliki.MusicLi.ui.theme.RoundedSans
import com.drliki.MusicLi.utils.formatSongCount
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape

@Composable
fun yearDisplayLabel(year: Int): String =
    if (year > 0) year.toString() else stringResource(R.string.year_unknown)

@Composable
fun yearDecadeLabel(decade: Int): String =
    if (decade >= 0) {
        stringResource(R.string.years_decade_format, decade)
    } else {
        stringResource(R.string.years_decade_other)
    }

@Composable
fun YearMosaicGridItem(
    yearGroup: YearGroup,
    onClick: () -> Unit,
    onQuickPlay: () -> Unit,
    modifier: Modifier = Modifier,
    artworkShape: Shape = remember {
        AbsoluteSmoothCornerShape(
            cornerRadiusTL = 18.dp, smoothnessAsPercentTL = 60,
            cornerRadiusTR = 18.dp, smoothnessAsPercentTR = 60,
            cornerRadiusBL = 18.dp, smoothnessAsPercentBL = 60,
            cornerRadiusBR = 18.dp, smoothnessAsPercentBR = 60
        )
    }
) {
    val label = yearDisplayLabel(yearGroup.year)
    val songCountText = formatSongCount(yearGroup.songCount)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(bottom = 4.dp)
    ) {
        HybridMosaicArtwork(
            artworkUris = yearGroup.artworkUris,
            contentDescription = stringResource(R.string.cd_year_artwork, label),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(artworkShape),
            showQuickPlay = true,
            onQuickPlayClick = onQuickPlay,
            quickPlayContentDescription = stringResource(R.string.cd_play_year, label),
            emptyContent = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarToday,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
        )

        Spacer(modifier = Modifier.height(6.dp))

        AutoScrollingText(
            text = label,
            role = ScrollingTextRole.CARD,
            style = MaterialTheme.typography.titleSmall.copy(
                fontFamily = RoundedSans,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp)
        )

        AutoScrollingText(
            text = songCountText,
            role = ScrollingTextRole.CARD,
            style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp)
        )
    }
}

@Composable
fun YearListItem(
    yearGroup: YearGroup,
    onClick: () -> Unit,
    onQuickPlay: () -> Unit,
    shape: Shape,
    modifier: Modifier = Modifier
) {
    val label = yearDisplayLabel(yearGroup.year)
    val songCountText = formatSongCount(yearGroup.songCount)
    val subtitle = if (yearGroup.albumCount > 0) {
        stringResource(R.string.year_detail_subtitle_template, yearGroup.albumCount, songCountText)
    } else {
        songCountText
    }

    Surface(
        onClick = onClick,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            HybridMosaicArtwork(
                artworkUris = yearGroup.artworkUris,
                contentDescription = stringResource(R.string.cd_year_artwork, label),
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(12.dp)),
                showQuickPlay = false,
                emptyContent = {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarToday,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                AutoScrollingText(
                    text = label,
                    role = ScrollingTextRole.LIST_ROW,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = RoundedSans,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                )
                AutoScrollingText(
                    text = subtitle,
                    role = ScrollingTextRole.LIST_ROW,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
            }

            FilledTonalIconButton(
                onClick = onQuickPlay,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(R.string.cd_play_year, label)
                )
            }
        }
    }
}

@Composable
fun YearDecadeHeader(
    decade: Int,
    yearCount: Int,
    songCount: Int,
    modifier: Modifier = Modifier
) {
    val label = yearDecadeLabel(decade)
    val meta = formatSongCount(songCount)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            fontFamily = RoundedSans,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = "$meta ($yearCount)",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
