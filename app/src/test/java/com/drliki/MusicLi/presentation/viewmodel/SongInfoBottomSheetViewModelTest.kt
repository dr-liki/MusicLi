package com.drliki.MusicLi.presentation.viewmodel

import com.google.common.truth.Truth.assertThat
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.explore.ExploreRepository
import com.drliki.MusicLi.data.explore.ExploreTrackDownloader
import com.drliki.MusicLi.data.model.Song
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Test

class SongInfoBottomSheetViewModelTest {

    private val downloader: ExploreTrackDownloader = mockk(relaxed = true)
    private val exploreRepository: ExploreRepository = mockk(relaxed = true)

    private val viewModel = SongInfoBottomSheetViewModel(
        musicDao = mockk(relaxed = true),
        cloudOfflineRepository = mockk(relaxed = true),
        musicBrainzRepository = mockk(relaxed = true),
        exploreTrackDownloader = downloader,
        exploreRepository = exploreRepository,
        mixPreferences = mockk(relaxed = true),
        appContext = mockk(relaxed = true),
    )

    @Test
    fun `local song shows its file path under the localized path label`() {
        val info = viewModel.getSongLocationInfo(
            song(path = "/storage/emulated/0/Music/song.flac", contentUri = "content://media/external/audio/media/1")
        )

        assertThat(info.labelRes).isEqualTo(R.string.song_info_label_path)
        assertThat(info.value).isEqualTo("/storage/emulated/0/Music/song.flac")
        assertThat(info.isCloud).isFalse()
    }

    @Test
    fun `navidrome song shows the provider name under the localized provider label`() {
        val info = viewModel.getSongLocationInfo(song(path = "", contentUri = "navidrome://song-1"))

        assertThat(info.labelRes).isEqualTo(R.string.song_info_label_provider)
        assertThat(info.value).isEqualTo("Navidrome")
        assertThat(info.isCloud).isTrue()
    }

    @Test
    fun `jellyfin song shows the provider name under the localized provider label`() {
        val info = viewModel.getSongLocationInfo(song(path = "", contentUri = "jellyfin://item-1"))

        assertThat(info.labelRes).isEqualTo(R.string.song_info_label_provider)
        assertThat(info.value).isEqualTo("Jellyfin")
        assertThat(info.isCloud).isTrue()
    }

    @Test
    fun `explore stream song shows JioSaavn provider, audio meta, and non-editable`() {
        val streamSong = song(path = "", contentUri = "https://aac.saavncdn.com/test.mp4")
            .copy(id = "saavn_abc123", mimeType = "audio/mp4", bitrate = 320, sampleRate = 44100)

        val info = viewModel.getSongLocationInfo(streamSong)
        assertThat(info.labelRes).isEqualTo(R.string.song_info_label_provider)
        assertThat(info.value).isEqualTo("JioSaavn (Streaming)")
        assertThat(info.isCloud).isTrue()
        assertThat(viewModel.isSongEditable(streamSong)).isFalse()

        viewModel.loadAudioMeta(streamSong)
        val meta = viewModel.audioMeta.value
        assertThat(meta?.mimeType).isEqualTo("audio/mp4")
        assertThat(meta?.bitrate).isEqualTo(320_000)
        assertThat(meta?.sampleRate).isEqualTo(44100)
    }

    @Test
    fun `downloadExploreTrack delegates stream song to ExploreTrackDownloader`() {
        val streamSong = song(path = "", contentUri = "https://aac.saavncdn.com/track.mp4")
            .copy(id = "saavn_xyz987")

        viewModel.downloadExploreTrack(streamSong)

        verify(exactly = 1) {
            downloader.enqueueSongDownload(match { it.id == "xyz987" && it.title == "Song" }, isNull())
        }
    }

    @Test
    fun `loadArtistsForSong splits multi-artist streaming strings into synthetic explore artists`() {
        val multiArtistStream = song(path = "", contentUri = "https://aac.saavncdn.com/track.mp4")
            .copy(
                id = "saavn_multi1",
                artist = "Anirudh Ravichander, Jonita Gandhi feat. Badshah",
                artistId = -1L,
            )

        viewModel.loadArtistsForSong(multiArtistStream)

        val resolved = viewModel.resolvedArtists.value
        assertThat(resolved.map { it.name }).containsExactly(
            "Anirudh Ravichander",
            "Jonita Gandhi",
            "Badshah",
        ).inOrder()
        assertThat(resolved.all { it.id <= 0L && it.songCount == 0 }).isTrue()
    }

    private fun song(path: String, contentUri: String) = Song(
        id = "1",
        title = "Song",
        artist = "Artist",
        artistId = 1L,
        album = "Album",
        albumId = 1L,
        path = path,
        contentUriString = contentUri,
        albumArtUriString = null,
        duration = 60_000L,
        mimeType = "audio/flac",
        bitrate = null,
        sampleRate = null,
    )
}
