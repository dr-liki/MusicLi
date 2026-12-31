package com.drliki.MusicLi.data.video

import com.drliki.MusicLi.data.preferences.SyncedVideoRankingMode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class VideoCandidateMatchTest {

    private fun matches(
        title: String,
        channel: String = "Label Records",
        seconds: Int? = null,
        song: String,
        artist: String = "Asha Singer",
        durationMs: Long? = null,
    ) = isSameSongVideo(title, channel, seconds, song, artist, durationMs)

    @Test
    fun rejectsADifferentSongWithASimilarName() {
        assertFalse(matches("Haseena", channel = "Crishna", seconds = 200, song = "Hosanna", artist = "Crishna", durationMs = 200_000))
    }

    @Test
    fun rejectsAnOfficialVideoForAnotherSong() {
        assertFalse(
            matches(
                "Abhijay Sharma - sheher (Official Music Video) | dir. harsh",
                channel = "Abhijay Sharma",
                seconds = 180,
                song = "Qissa",
                artist = "Abhijay Sharma",
                durationMs = 180_000,
            ),
        )
    }

    @Test
    fun acceptsTitleWithExtrasWhenItNamesTheArtist() {
        assertTrue(matches("Aasmaan Jaley(Official Video) | Abhay J | Abhijeet S", song = "Aasmaan Jaley", artist = "Abhijeet Srivastava"))
    }

    @Test
    fun acceptsLabelUploadWhenLengthMatches() {
        assertTrue(matches("Kasturi | Amar Prem Ki Prem Kahani", channel = "Tips", seconds = 240, song = "Kasturi", durationMs = 233_000))
    }

    @Test
    fun rejectsSameTitleWithOtherArtistAndLength() {
        assertFalse(matches("Kaagaz", channel = "Other Person", seconds = 400, song = "Kaagaz", durationMs = 205_000))
    }

    @Test
    fun rejectsWhenLengthIsUnknownAndArtistIsAbsent() {
        assertFalse(matches("Kaagaz", song = "Kaagaz", durationMs = 205_000))
    }

    @Test
    fun extractYoutubeVideoIdFromVariousFormats() {
        assertEquals("dQw4w9WgXcQ", extractYoutubeVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", extractYoutubeVideoId("https://youtu.be/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", extractYoutubeVideoId("https://music.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", extractYoutubeVideoId("dQw4w9WgXcQ"))
        assertNull(extractYoutubeVideoId("not_a_valid_url_at_all"))
        assertNull(extractYoutubeVideoId("invalid"))
    }

    @Test
    fun fallbackQueryIncludesKeytermsGenreAnd4K8KTags() {
        val extractor = io.mockk.mockk<YouTubeStreamExtractor>(relaxed = true)
        val dao = io.mockk.mockk<com.drliki.MusicLi.data.database.SyncedVideoDao>(relaxed = true)
        val http = okhttp3.OkHttpClient()
        val context = io.mockk.mockk<android.content.Context>(relaxed = true)
        val repo = SyncedVideoRepository(extractor, dao, http, context)

        val queryWithGenre = repo.fallbackVideoSearchQuery("Blinding Lights", "The Weeknd", "Synthwave")
        assertTrue(queryWithGenre.contains("Blinding Lights"))
        assertTrue(queryWithGenre.contains("The Weeknd"))
        assertTrue(queryWithGenre.contains("Synthwave"))
        assertTrue(queryWithGenre.contains("full video"))
        assertTrue(queryWithGenre.contains("official video"))
        assertTrue(queryWithGenre.contains("song"))

        val queryUhd = repo.fallbackVideoSearchQuery(
            "Starboy",
            "The Weeknd",
            null,
            rankingMode = SyncedVideoRankingMode.UHD_4K_8K,
        )
        assertTrue(queryUhd.contains("Starboy"))
        assertTrue(queryUhd.contains("The Weeknd"))
        assertTrue(queryUhd.contains("4K"))
        assertTrue(queryUhd.contains("8K"))
    }

    @Test
    fun extractsCodecsAndPrioritizesAvc1OverVp9HevcAndAv1() {
        assertEquals("avc1.640028", extractCodecFromMimeType("""video/mp4; codecs="avc1.640028""""))
        assertEquals("av01.0.08M.08", extractCodecFromMimeType("""video/mp4; codecs="av01.0.08M.08""""))
        assertNull(extractCodecFromMimeType("video/mp4"))

        assertTrue(videoCodecPreference("avc1.640028") > videoCodecPreference("vp09.00.41.08"))
        assertTrue(videoCodecPreference("vp09.00.41.08") > videoCodecPreference("hev1.1.6.L120.B0"))
        assertTrue(videoCodecPreference("hev1.1.6.L120.B0") > videoCodecPreference("av01.0.08M.08"))
    }

    @Test
    fun officialLabelMusicVideoOutscoresStaticTopicAndLyricUploads() {
        val official = scoreVideoCandidate(
            candidateTitle = "@SaiAbhyankkar - Radhimaa (Music Video) | Think Indie",
            candidateArtist = "Think Music India",
            candidateDurationSec = 210,
            wantedTitle = "Radhimaa",
            wantedArtist = "Sai Abhyankkar",
            expectedDurationMs = 205_000L,
        )!!
        val topicUpload = scoreVideoCandidate(
            candidateTitle = "Radhimaa",
            candidateArtist = "Sai Abhyankkar - Topic",
            candidateDurationSec = 205,
            wantedTitle = "Radhimaa",
            wantedArtist = "Sai Abhyankkar",
            expectedDurationMs = 205_000L,
        )
        val lyricalUpload = scoreVideoCandidate(
            candidateTitle = "Radhimaa (Official Lyric Video)",
            candidateArtist = "Think Music India",
            candidateDurationSec = 205,
            wantedTitle = "Radhimaa",
            wantedArtist = "Sai Abhyankkar",
            expectedDurationMs = 205_000L,
        )
        assertTrue(topicUpload == null || official > topicUpload)
        assertTrue(lyricalUpload == null || official > lyricalUpload)
    }

    @Test
    fun detectsStillArtAndAudioOnlyUploadsConsistently() {
        assertTrue(isStillArtOrAudioUpload("Radhimaa", "Sai Abhyankkar - Topic"))
        assertTrue(
            isStillArtOrAudioUpload(
                title = "Radhimaa",
                channel = "Think Indie",
                descriptionSnippet = "Provided to YouTube by Believe SAS"
            )
        )
        assertTrue(
            isStillArtOrAudioUpload(
                title = "Radhimaa",
                channel = "Think Indie",
                hasSquareCoverThumbnail = true
            )
        )
        assertTrue(isStillArtOrAudioUpload("Radhimaa (Official Audio)", "Think Music India"))
        assertTrue(isStillArtOrAudioUpload("Radhimaa [Audio Only]", "Think Music India"))
        assertFalse(isStillArtOrAudioUpload("Radhimaa (Official Music Video)", "Think Music India"))
        assertFalse(isStillArtOrAudioUpload("Radhimaa (Official Lyric Video)", "Think Music India"))
    }

    @Test
    fun rankingModesReorderLyricsAndUhdCandidatesAsConfigured() {
        val official = scoreVideoCandidate(
            candidateTitle = "Radhimaa (Official Music Video)",
            candidateArtist = "Think Music India",
            candidateDurationSec = 205,
            wantedTitle = "Radhimaa",
            wantedArtist = "Sai Abhyankkar",
            expectedDurationMs = 205_000L,
            rankingMode = SyncedVideoRankingMode.LYRICS_AND_VISUALIZER,
        )!!
        val lyric = scoreVideoCandidate(
            candidateTitle = "Radhimaa (Official Lyric Video)",
            candidateArtist = "Think Music India",
            candidateDurationSec = 205,
            wantedTitle = "Radhimaa",
            wantedArtist = "Sai Abhyankkar",
            expectedDurationMs = 205_000L,
            rankingMode = SyncedVideoRankingMode.LYRICS_AND_VISUALIZER,
        )!!
        assertTrue(lyric > official)

        val hd = scoreVideoCandidate(
            candidateTitle = "Radhimaa (Official Music Video)",
            candidateArtist = "Think Music India",
            candidateDurationSec = 205,
            wantedTitle = "Radhimaa",
            wantedArtist = "Sai Abhyankkar",
            expectedDurationMs = 205_000L,
            rankingMode = SyncedVideoRankingMode.UHD_4K_8K,
            is4kBadged = false,
        )!!
        val uhd = scoreVideoCandidate(
            candidateTitle = "Radhimaa (Official Music Video 4K Remaster)",
            candidateArtist = "Think Music India",
            candidateDurationSec = 205,
            wantedTitle = "Radhimaa",
            wantedArtist = "Sai Abhyankkar",
            expectedDurationMs = 205_000L,
            rankingMode = SyncedVideoRankingMode.UHD_4K_8K,
            is4kBadged = true,
        )!!
        assertTrue(uhd > hd)
        assertTrue(hasUhdVideoTag("Track 4K", is4kBadged = false))
        assertTrue(hasLyricOrVisualizerTag("Track (Official Visualizer)"))
    }

    @Test
    fun tieredPreferenceOrdersUhdofficialThenFullVideoSongThenVideoSongThenFullVideoThenFullSong() {
        val candidates = listOf(
            RawVideoResult("id_full_song", "Track - Artist (Full Song)", "T-Series", 202),
            RawVideoResult("id_full_video", "Track - Artist (Full Video)", "T-Series", 201),
            RawVideoResult("id_video_song", "Track - Artist Video Song", "T-Series", 200),
            RawVideoResult("id_full_video_song", "Track - Artist (Full Video Song)", "T-Series", 201),
            RawVideoResult("id_hd_official", "Track - Artist (Official Video) HD", "T-Series", 203),
            RawVideoResult("id_lyric", "Track - Artist (Official Lyrical Video)", "T-Series", 200),
        )
        val picked = pickBestTieredVideoCandidate(
            candidates = candidates,
            expectedDurationMs = 200_000L,
            titleOf = { it.title },
            durationSecOf = { it.durationSeconds },
            is4kBadgedOf = { it.is4kBadged },
            baseScoreOf = { 100 },
        )
        assertEquals("id_hd_official", picked?.videoId)

        val noUhdofficial = candidates.filterNot { it.videoId == "id_hd_official" }
        assertEquals(
            "id_full_video_song",
            pickBestTieredVideoCandidate(
                candidates = noUhdofficial,
                expectedDurationMs = 200_000L,
                titleOf = { it.title },
                durationSecOf = { it.durationSeconds },
                is4kBadgedOf = { it.is4kBadged },
                baseScoreOf = { 100 },
            )?.videoId
        )

        val lyricalOnly = listOf(
            RawVideoResult("id_lyr_loose", "Track (Official Lyrical Video)", "T-Series", 240),
            RawVideoResult("id_lyr_song", "Track (Lyrical Song)", "T-Series", 202),
            RawVideoResult("id_lyr_strict", "Track (Full Lyrical Song)", "T-Series", 204),
        )
        assertEquals(
            "id_lyr_strict",
            pickBestTieredVideoCandidate(
                candidates = lyricalOnly,
                expectedDurationMs = 200_000L,
                titleOf = { it.title },
                durationSecOf = { it.durationSeconds },
                is4kBadgedOf = { it.is4kBadged },
                baseScoreOf = { 100 },
            )?.videoId
        )
    }

    @Test
    fun unrelatedGamingAndTitleMismatchUploadsAreRejected() {
        assertTrue(isUnrelatedVideoUpload("PUBG Mobile Montage | Full Video", "Pro Gamer", "Kesariya"))
        assertTrue(isUnrelatedVideoUpload("BGMI Clutch 4K", "TSeries", "Kesariya"))
        assertTrue(isUnrelatedVideoUpload("Song Full Video", "CoolGamingYT", "Kesariya"))
        assertFalse(isUnrelatedVideoUpload("PUBG Theme Song Official Video", "Official Channel", "PUBG Theme"))
        assertFalse(isUnrelatedVideoUpload("Kesariya (Official Video) 4K", "Sony Music India", "Kesariya"))

        assertFalse(hasMinimumTitleTokenOverlap("Random PUBG Montage", "Kesariya"))
        assertTrue(hasMinimumTitleTokenOverlap("Kesariya Full Video", "Kesariya"))
    }
}
