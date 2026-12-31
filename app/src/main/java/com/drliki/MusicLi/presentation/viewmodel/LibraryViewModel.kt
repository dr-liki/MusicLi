package com.drliki.MusicLi.presentation.viewmodel

import androidx.lifecycle.viewModelScope
import androidx.paging.cachedIn
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val libraryStateHolder: LibraryStateHolder
) : ViewModel() {

    val songsPagingFlow = libraryStateHolder.songsPagingFlow.cachedIn(viewModelScope)

    val albumsPagingFlow = libraryStateHolder.albumsPagingFlow.cachedIn(viewModelScope)

    val artistsPagingFlow = libraryStateHolder.artistsPagingFlow.cachedIn(viewModelScope)

    val favoritesPagingFlow = libraryStateHolder.favoritesPagingFlow.cachedIn(viewModelScope)

    val favoriteSongCountFlow = libraryStateHolder.favoriteSongCountFlow

    val streamedFavoritesFlow = libraryStateHolder.streamedFavoritesFlow

    val favoriteProviderFilter = libraryStateHolder.favoriteProviderFilter

    val filteredDbFavoritesFlow = libraryStateHolder.filteredDbFavoritesFlow

    val availableDbFavoriteProvidersFlow = libraryStateHolder.availableDbFavoriteProvidersFlow

    fun setFavoriteProviderFilter(filter: com.drliki.MusicLi.data.model.FavoriteProviderFilter) {
        libraryStateHolder.setFavoriteProviderFilter(filter)
    }

    val isLoadingLibrary = libraryStateHolder.isLoadingLibrary
}
