package com.drliki.MusicLi.presentation.components

import com.drliki.MusicLi.data.model.Album
import com.drliki.MusicLi.data.model.Artist
import com.drliki.MusicLi.data.model.Playlist
import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.data.model.SortOption
import com.drliki.MusicLi.data.model.YearGroup

internal fun songFastScrollLabel(song: Song?, sortOption: SortOption): String? =
    when (sortOption) {
        SortOption.SongTitleAZ,
        SortOption.SongTitleZA,
        SortOption.LikedSongTitleAZ,
        SortOption.LikedSongTitleZA -> extractFastScrollGlyph(song?.title)

        SortOption.SongArtist,
        SortOption.SongArtistDesc,
        SortOption.LikedSongArtist,
        SortOption.LikedSongArtistDesc -> extractFastScrollGlyph(song?.artist)

        SortOption.SongAlbum,
        SortOption.SongAlbumDesc,
        SortOption.LikedSongAlbum,
        SortOption.LikedSongAlbumDesc -> extractFastScrollGlyph(song?.album)

        SortOption.SongReleaseYear,
        SortOption.SongReleaseYearAsc -> song?.year?.takeIf { it > 0 }?.toString() ?: "–"

        else -> null
    }

internal fun albumFastScrollLabel(album: Album?, sortOption: SortOption): String? =
    when (sortOption) {
        SortOption.AlbumTitleAZ,
        SortOption.AlbumTitleZA -> extractFastScrollGlyph(album?.title)

        SortOption.AlbumArtist,
        SortOption.AlbumArtistDesc -> extractFastScrollGlyph(album?.artist)

        SortOption.AlbumReleaseYear,
        SortOption.AlbumReleaseYearAsc -> album?.year?.takeIf { it > 0 }?.toString() ?: "–"

        else -> null
    }

internal fun yearFastScrollLabel(yearGroup: YearGroup?, sortOption: SortOption): String? =
    when (sortOption) {
        SortOption.YearNewest,
        SortOption.YearOldest,
        SortOption.YearSongCountDesc,
        SortOption.YearSongCountAsc -> yearGroup?.let { if (it.isUnknownYear) "–" else it.year.toString() }
        else -> null
    }

internal fun artistFastScrollLabel(artist: Artist?, sortOption: SortOption): String? =
    when (sortOption) {
        SortOption.ArtistNameAZ,
        SortOption.ArtistNameZA -> extractFastScrollGlyph(artist?.name)
        else -> null
    }

internal fun playlistFastScrollLabel(playlist: Playlist?, sortOption: SortOption?): String? =
    when (sortOption) {
        SortOption.PlaylistNameAZ,
        SortOption.PlaylistNameZA -> extractFastScrollGlyph(playlist?.name)
        else -> null
    }
