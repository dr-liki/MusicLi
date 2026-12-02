package com.drliki.MusicLi.presentation.components.scoped

import com.drliki.MusicLi.data.explore.isExploreStream
import com.drliki.MusicLi.data.explore.saavnId
import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.presentation.navigation.navigateSafely
import com.drliki.MusicLi.presentation.navigation.navigateSafelyReplacing

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.navigation.NavController
import androidx.navigation.NavHostController
import com.drliki.MusicLi.presentation.navigation.Screen
import com.drliki.MusicLi.presentation.viewmodel.PlayerViewModel
import kotlinx.coroutines.flow.collectLatest

@Composable
internal fun PlayerArtistNavigationEffect(
    navController: NavHostController,
    sheetCollapsedTargetY: Float,
    sheetMotionController: SheetMotionController,
    playerViewModel: PlayerViewModel
) {
    val latestSheetCollapsedTargetY by rememberUpdatedState(sheetCollapsedTargetY)
    LaunchedEffect(navController) {
        playerViewModel.artistNavigationRequests.collectLatest { artistId ->
            sheetMotionController.snapCollapsed(latestSheetCollapsedTargetY)
            playerViewModel.collapsePlayerSheet()

            navController.navigateSafelyReplacing(
                route = Screen.ArtistDetail.createRoute(artistId),
                patternToPop = Screen.ArtistDetail.route
            )
        }
    }
    LaunchedEffect(navController) {
        playerViewModel.exploreArtistNavigationRequests.collectLatest { request ->
            if (request != null) {
                sheetMotionController.snapCollapsed(latestSheetCollapsedTargetY)
                playerViewModel.collapsePlayerSheet()
                navController.navigateSafely(Screen.Explore.route)
            }
        }
    }
    LaunchedEffect(navController) {
        playerViewModel.exploreAlbumNavigationRequests.collectLatest { request ->
            if (request != null) {
                sheetMotionController.snapCollapsed(latestSheetCollapsedTargetY)
                playerViewModel.collapsePlayerSheet()
                navController.navigateSafely(Screen.Explore.route)
            }
        }
    }
}

/**
 * Routes a song's album action either to JioSaavn Explore for streaming tracks or to the local
 * album detail screen when a valid library album ID exists.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal fun navigateToSongAlbum(
    song: Song,
    navController: NavController,
    playerViewModel: PlayerViewModel,
    replace: Boolean = true,
) {
    if (song.isExploreStream) {
        playerViewModel.triggerExploreAlbumNavigation(
            saavnSongId = song.saavnId,
            albumName = song.album,
            artistName = song.displayArtist,
        )
        return
    }
    if (song.albumId > 0L) {
        val route = Screen.AlbumDetail.createRoute(song.albumId)
        if (replace) {
            navController.navigateSafelyReplacing(
                route = route,
                patternToPop = Screen.AlbumDetail.route,
            )
        } else {
            navController.navigateSafely(route)
        }
    }
}
