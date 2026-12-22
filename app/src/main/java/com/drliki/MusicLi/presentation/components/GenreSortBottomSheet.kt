package com.drliki.MusicLi.presentation.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.drliki.MusicLi.R
import com.drliki.MusicLi.presentation.components.subcomps.TightWrapText
import com.drliki.MusicLi.presentation.viewmodel.SortOption
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GenreSortBottomSheet(
    onDismiss: () -> Unit,
    currentSort: SortOption,
    isAscending: Boolean = true,
    onSortSelected: (SortOption) -> Unit,
    onDirectionToggle: () -> Unit = {},
    onShuffle: () -> Unit,
    headerContent: @Composable (() -> Unit)? = null
) {
    val sheetState = rememberModalSheetState(
        skipPartiallyExpanded = true
    )
    
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,

        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 48.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.presentation_batch_g_genre_sort_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onShuffle,
                    modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = AbsoluteSmoothCornerShape(16.dp, 60)
                ) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    TightWrapText(
                        text = stringResource(R.string.presentation_batch_g_genre_sort_shuffle),
                        modifier = Modifier.padding(end = 4.dp),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        overflow = TextOverflow.Ellipsis,
                        maxLines = 2,
                        lineHeight = 22.sp,
                    )
                }
            }
            
            if (headerContent != null) {
                Spacer(modifier = Modifier.height(16.dp))
                headerContent()
            }
            
            Spacer(modifier = Modifier.height(32.dp))
            
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.presentation_batch_g_genre_sort_by),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold
                )
                FilledTonalButton(
                    onClick = onDirectionToggle,
                    shape = AbsoluteSmoothCornerShape(12.dp, 60)
                ) {
                    Icon(
                        imageVector = if (isAscending) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                        contentDescription = stringResource(R.string.cd_toggle_sort_direction),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(
                            if (isAscending) R.string.genre_sort_ascending else R.string.genre_sort_descending
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SortOptionCard(
                    text = stringResource(R.string.presentation_batch_g_genre_sort_artist),
                    icon = Icons.Rounded.Person,
                    isSelected = currentSort == SortOption.ARTIST,
                    onClick = {
                        if (currentSort == SortOption.ARTIST) onDirectionToggle()
                        else onSortSelected(SortOption.ARTIST)
                    }
                )
                SortOptionCard(
                    text = stringResource(R.string.presentation_batch_g_genre_sort_album),
                    icon = Icons.Rounded.Album,
                    isSelected = currentSort == SortOption.ALBUM,
                    onClick = {
                        if (currentSort == SortOption.ALBUM) onDirectionToggle()
                        else onSortSelected(SortOption.ALBUM)
                    }
                )
                SortOptionCard(
                    text = stringResource(R.string.presentation_batch_g_genre_sort_title_opt),
                    icon = Icons.Rounded.SortByAlpha,
                    isSelected = currentSort == SortOption.TITLE,
                    onClick = {
                        if (currentSort == SortOption.TITLE) onDirectionToggle()
                        else onSortSelected(SortOption.TITLE)
                    }
                )
                SortOptionCard(
                    text = stringResource(R.string.genre_sort_date_added),
                    icon = Icons.Rounded.CalendarToday,
                    isSelected = currentSort == SortOption.DATE_ADDED,
                    onClick = {
                        if (currentSort == SortOption.DATE_ADDED) onDirectionToggle()
                        else onSortSelected(SortOption.DATE_ADDED)
                    }
                )
                SortOptionCard(
                    text = stringResource(R.string.genre_sort_date_modified),
                    icon = Icons.Rounded.Update,
                    isSelected = currentSort == SortOption.DATE_MODIFIED,
                    onClick = {
                        if (currentSort == SortOption.DATE_MODIFIED) onDirectionToggle()
                        else onSortSelected(SortOption.DATE_MODIFIED)
                    }
                )
                SortOptionCard(
                    text = stringResource(R.string.genre_sort_release_year),
                    icon = Icons.Rounded.Event,
                    isSelected = currentSort == SortOption.YEAR,
                    onClick = {
                        if (currentSort == SortOption.YEAR) onDirectionToggle()
                        else onSortSelected(SortOption.YEAR)
                    }
                )
                SortOptionCard(
                    text = stringResource(R.string.genre_sort_duration),
                    icon = Icons.Rounded.Schedule,
                    isSelected = currentSort == SortOption.DURATION,
                    onClick = {
                        if (currentSort == SortOption.DURATION) onDirectionToggle()
                        else onSortSelected(SortOption.DURATION)
                    }
                )
            }
        }
    }
}

@Composable
fun SortOptionCard(
    text: String,
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val containerColor = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val contentColor = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface

    Surface(
        onClick = onClick,
        color = containerColor,
        shape = AbsoluteSmoothCornerShape(16.dp, 60),
        modifier = Modifier.fillMaxWidth().height(64.dp)
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(24.dp)
            )
            
            Spacer(modifier = Modifier.width(16.dp))
            
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                modifier = Modifier.weight(1f)
            )
            
            if (isSelected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = stringResource(R.string.presentation_batch_g_cd_selected),
                    tint = contentColor
                )
            }
        }
    }
}
