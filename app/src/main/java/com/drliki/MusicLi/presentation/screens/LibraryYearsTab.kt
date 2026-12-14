@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.drliki.MusicLi.presentation.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import com.drliki.MusicLi.data.model.LibraryTabId
import com.drliki.MusicLi.data.model.SortOption
import com.drliki.MusicLi.data.model.StorageFilter
import com.drliki.MusicLi.data.model.YearGroup
import com.drliki.MusicLi.presentation.components.ExpressiveScrollBar
import com.drliki.MusicLi.presentation.components.MiniPlayerHeight
import com.drliki.MusicLi.presentation.components.YearDecadeHeader
import com.drliki.MusicLi.presentation.components.YearListItem
import com.drliki.MusicLi.presentation.components.YearMosaicGridItem
import com.drliki.MusicLi.presentation.components.animatedScrollbarInset
import com.drliki.MusicLi.presentation.components.yearFastScrollLabel
import com.drliki.MusicLi.presentation.utils.SegmentedItemShapeDefaults
import com.drliki.MusicLi.presentation.utils.getSegmentedItemShape
import com.drliki.MusicLi.presentation.viewmodel.LibraryYearsState
import com.drliki.MusicLi.presentation.viewmodel.PlayerViewModel
import com.drliki.MusicLi.ui.theme.LocalShowScrollbar
import kotlinx.collections.immutable.ImmutableList
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape

private sealed interface YearDisplayEntry {
    val key: String

    data class DecadeBanner(
        val decade: Int,
        val yearCount: Int,
        val songCount: Int
    ) : YearDisplayEntry {
        override val key: String = "decade_$decade"
    }

    data class YearRow(
        val group: YearGroup
    ) : YearDisplayEntry {
        override val key: String = "year_${group.year}"
    }
}

private fun buildYearDisplayEntries(
    years: ImmutableList<YearGroup>,
    isDecadeGrouped: Boolean,
    sortOption: SortOption
): List<YearDisplayEntry> {
    if (!isDecadeGrouped) {
        return years.map { YearDisplayEntry.YearRow(it) }
    }
    val (unknown, known) = years.partition { it.isUnknownYear }
    val grouped = known.groupBy { it.decade }
    val orderedDecades = when (sortOption) {
        SortOption.YearOldest -> grouped.entries.sortedBy { it.key }
        SortOption.YearSongCountDesc -> grouped.entries.sortedWith(
            compareByDescending<Map.Entry<Int, List<YearGroup>>> { entry -> entry.value.sumOf { it.songCount } }
                .thenByDescending { it.key }
        )
        SortOption.YearSongCountAsc -> grouped.entries.sortedWith(
            compareBy<Map.Entry<Int, List<YearGroup>>> { entry -> entry.value.sumOf { it.songCount } }
                .thenByDescending { it.key }
        )
        else -> grouped.entries.sortedByDescending { it.key }
    }

    return buildList {
        orderedDecades.forEach { (decade, items) ->
            add(
                YearDisplayEntry.DecadeBanner(
                    decade = decade,
                    yearCount = items.size,
                    songCount = items.sumOf { it.songCount }
                )
            )
            items.forEach { add(YearDisplayEntry.YearRow(it)) }
        }
        if (unknown.isNotEmpty()) {
            add(
                YearDisplayEntry.DecadeBanner(
                    decade = -1,
                    yearCount = unknown.size,
                    songCount = unknown.sumOf { it.songCount }
                )
            )
            unknown.forEach { add(YearDisplayEntry.YearRow(it)) }
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun LibraryYearsTab(
    state: LibraryYearsState?,
    playerViewModel: PlayerViewModel,
    bottomBarHeight: Dp,
    onYearClick: (Int) -> Unit,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    storageFilter: StorageFilter = StorageFilter.ALL
) {
    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()
    val isListView by playerViewModel.isYearsListView.collectAsStateWithLifecycle()
    val isDecadeGrouped by playerViewModel.isYearsDecadeGrouped.collectAsStateWithLifecycle()

    val configuration = LocalConfiguration.current
    val gridColumns = remember(configuration.screenWidthDp) {
        when {
            configuration.screenWidthDp >= 840 -> 5
            configuration.screenWidthDp >= 600 -> 4
            else -> 3
        }
    }

    val sortSignature = state?.let { "${it.sortOption.storageKey}|$isDecadeGrouped|$isListView" }
    var handledSignature by remember { mutableStateOf(sortSignature) }
    LaunchedEffect(sortSignature) {
        if (sortSignature == null || sortSignature == handledSignature) return@LaunchedEffect
        val isFirstLoad = handledSignature == null
        handledSignature = sortSignature
        if (!isFirstLoad) {
            gridState.scrollToItem(0)
            listState.scrollToItem(0)
        }
    }

    when {
        state == null -> Box(modifier = Modifier.fillMaxSize())

        state.years.isEmpty() -> LibraryExpressiveEmptyState(
            tabId = LibraryTabId.YEARS,
            storageFilter = storageFilter,
            bottomBarHeight = bottomBarHeight
        )

        else -> {
            val entries = remember(state.years, isDecadeGrouped, state.sortOption) {
                buildYearDisplayEntries(state.years, isDecadeGrouped, state.sortOption)
            }
            val dragLabelProvider: (Int) -> String? = remember(entries, state.sortOption) {
                { index ->
                    val yearGroup = (entries.getOrNull(index) as? YearDisplayEntry.YearRow)?.group
                    yearFastScrollLabel(yearGroup, state.sortOption)
                }
            }
            val showScrollbar = LocalShowScrollbar.current &&
                if (isListView) listState.canScrollForward || listState.canScrollBackward
                else gridState.canScrollForward || gridState.canScrollBackward
            val scrollbarInset = animatedScrollbarInset(visible = showScrollbar, shown = 8.dp)

            val pullToRefreshState = rememberPullToRefreshState()
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                state = pullToRefreshState,
                modifier = Modifier.fillMaxSize(),
                indicator = {
                    PullToRefreshDefaults.LoadingIndicator(
                        state = pullToRefreshState,
                        isRefreshing = isRefreshing,
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                }
            ) {
                val clipShape = remember {
                    AbsoluteSmoothCornerShape(
                        cornerRadiusTR = 24.dp, smoothnessAsPercentTR = 70,
                        cornerRadiusTL = 24.dp, smoothnessAsPercentTL = 70,
                        cornerRadiusBR = 0.dp, smoothnessAsPercentBR = 70,
                        cornerRadiusBL = 0.dp, smoothnessAsPercentBL = 70
                    )
                }
                val contentPadding = PaddingValues(
                    top = 8.dp,
                    bottom = bottomBarHeight + MiniPlayerHeight + ListExtraBottomGap
                )

                Box(modifier = Modifier.fillMaxSize()) {
                    if (isListView) {
                        val rowEntries = remember(entries) { entries }
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp)
                                .padding(end = scrollbarInset)
                                .clip(clipShape),
                            contentPadding = contentPadding,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(rowEntries, key = { _, item -> item.key }) { index, entry ->
                                when (entry) {
                                    is YearDisplayEntry.DecadeBanner -> {
                                        YearDecadeHeader(
                                            decade = entry.decade,
                                            yearCount = entry.yearCount,
                                            songCount = entry.songCount
                                        )
                                    }
                                    is YearDisplayEntry.YearRow -> {
                                        val rowCount = rowEntries.size
                                        val itemShape = getSegmentedItemShape(
                                            index = index,
                                            count = rowCount,
                                            outerRadius = SegmentedItemShapeDefaults.LibraryOuterCornerRadius
                                        )
                                        YearListItem(
                                            yearGroup = entry.group,
                                            onClick = { onYearClick(entry.group.year) },
                                            onQuickPlay = { playerViewModel.playYear(entry.group.year) },
                                            shape = itemShape
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(gridColumns),
                            state = gridState,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp)
                                .padding(end = scrollbarInset)
                                .clip(clipShape),
                            contentPadding = contentPadding,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(
                                items = entries,
                                key = { it.key },
                                span = { entry ->
                                    when (entry) {
                                        is YearDisplayEntry.DecadeBanner -> GridItemSpan(maxLineSpan)
                                        is YearDisplayEntry.YearRow -> GridItemSpan(1)
                                    }
                                }
                            ) { entry ->
                                when (entry) {
                                    is YearDisplayEntry.DecadeBanner -> {
                                        YearDecadeHeader(
                                            decade = entry.decade,
                                            yearCount = entry.yearCount,
                                            songCount = entry.songCount
                                        )
                                    }
                                    is YearDisplayEntry.YearRow -> {
                                        YearMosaicGridItem(
                                            yearGroup = entry.group,
                                            onClick = { onYearClick(entry.group.year) },
                                            onQuickPlay = { playerViewModel.playYear(entry.group.year) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (showScrollbar) {
                        if (isListView) {
                            ExpressiveScrollBar(
                                listState = listState,
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(top = 8.dp, bottom = bottomBarHeight + MiniPlayerHeight + 16.dp),
                                dragLabelProvider = dragLabelProvider
                            )
                        } else {
                            ExpressiveScrollBar(
                                gridState = gridState,
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(top = 8.dp, bottom = bottomBarHeight + MiniPlayerHeight + 16.dp),
                                dragLabelProvider = dragLabelProvider
                            )
                        }
                    }
                }
            }
        }
    }
}
