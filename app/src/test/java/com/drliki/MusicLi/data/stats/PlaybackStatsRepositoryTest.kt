package com.drliki.MusicLi.data.stats

import com.google.common.truth.Truth.assertThat
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.database.PlaybackEventEntity
import com.drliki.MusicLi.data.database.StatsDao
import com.drliki.MusicLi.data.database.StreamedSongSnapshotEntity
import com.drliki.MusicLi.data.model.ArtistRef
import com.drliki.MusicLi.data.model.Song
import java.io.File
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import java.util.concurrent.TimeUnit
import io.mockk.every
import io.mockk.mockk
import kotlin.io.path.createTempDirectory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test

class PlaybackStatsRepositoryTest {

    @Test
    fun `loadSummary excludes event that only touches the start boundary`() = runTest {
        val repository = createRepository()
        val zoneId = ZoneId.systemDefault()
        val now = LocalDate.of(2026, 4, 10)
            .atStartOfDay(zoneId)
            .toInstant()
            .toEpochMilli()

        val boundaryTouchingEvent = PlaybackStatsRepository.PlaybackEvent(
            songId = "song-1",
            timestamp = now,
            durationMs = 10_000L,
            startTimestamp = now - 10_000L,
            endTimestamp = now
        )

        val summary = repository.buildSummaryFromEvents(
            range = StatsTimeRange.DAY,
            songs = listOf(song("song-1")),
            allEvents = listOf(boundaryTouchingEvent),
            nowMillis = now
        )

        assertThat(summary.totalDurationMs).isEqualTo(0L)
        assertThat(summary.totalPlayCount).isEqualTo(0)
    }

    @Test
    fun `loadSummary preserves playback longer than track duration`() = runTest {
        val repository = createRepository()
        val zoneId = ZoneId.systemDefault()
        val start = LocalDate.of(2026, 4, 10)
            .atTime(10, 0)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
        val listenedMs = TimeUnit.MINUTES.toMillis(15)
        val event = PlaybackStatsRepository.PlaybackEvent(
            songId = "song-1",
            timestamp = start + listenedMs,
            durationMs = listenedMs,
            startTimestamp = start,
            endTimestamp = start + listenedMs
        )

        val summary = repository.buildSummaryFromEvents(
            range = StatsTimeRange.DAY,
            songs = listOf(song("song-1", durationMs = TimeUnit.MINUTES.toMillis(3))),
            allEvents = listOf(event),
            nowMillis = start + listenedMs + 1_000L
        )

        assertThat(summary.totalDurationMs).isEqualTo(listenedMs)
        assertThat(summary.totalPlayCount).isEqualTo(1)
        assertThat(summary.songs.single().totalDurationMs).isEqualTo(listenedMs)
    }

    @Test
    fun `loadSummary does not count short gaps between spans as listened time`() = runTest {
        val repository = createRepository()
        val zoneId = ZoneId.systemDefault()
        val start = LocalDate.of(2026, 4, 10)
            .atTime(12, 0)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
        val firstDurationMs = 10_000L
        val secondDurationMs = 10_000L
        val gapMs = 1_000L
        val events = listOf(
            PlaybackStatsRepository.PlaybackEvent(
                songId = "song-1",
                timestamp = start + firstDurationMs,
                durationMs = firstDurationMs,
                startTimestamp = start,
                endTimestamp = start + firstDurationMs
            ),
            PlaybackStatsRepository.PlaybackEvent(
                songId = "song-2",
                timestamp = start + firstDurationMs + gapMs + secondDurationMs,
                durationMs = secondDurationMs,
                startTimestamp = start + firstDurationMs + gapMs,
                endTimestamp = start + firstDurationMs + gapMs + secondDurationMs
            )
        )

        val summary = repository.buildSummaryFromEvents(
            range = StatsTimeRange.DAY,
            songs = listOf(song("song-1"), song("song-2")),
            allEvents = events,
            nowMillis = start + firstDurationMs + gapMs + secondDurationMs + 1_000L
        )

        assertThat(summary.totalDurationMs).isEqualTo(firstDurationMs + secondDurationMs)
        assertThat(summary.totalPlayCount).isEqualTo(2)
    }

    @Test
    fun `buildSummaryFromEvents uses event spans without filesystem persistence`() = runTest {
        val repository = createRepository()
        val start = LocalDate.of(2026, 4, 10)
            .atTime(9, 0)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val durationMs = 30_000L
        val events = listOf(
            PlaybackStatsRepository.PlaybackEvent(
                songId = "song-1",
                timestamp = start + durationMs,
                durationMs = durationMs,
                startTimestamp = start,
                endTimestamp = start + durationMs
            )
        )

        val summary = repository.buildSummaryFromEvents(
            range = StatsTimeRange.DAY,
            songs = listOf(song("song-1")),
            allEvents = events,
            nowMillis = start + durationMs + 1_000L
        )

        assertThat(summary.totalDurationMs).isEqualTo(durationMs)
        assertThat(summary.uniqueSongs).isEqualTo(1)
    }

    @Test
    fun `loadSummary separates multi artist playback in top artists`() = runTest {
        val repository = createRepository()
        val zoneId = ZoneId.systemDefault()
        val start = LocalDate.of(2026, 4, 10)
            .atTime(14, 0)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
        val durationMs = 60_000L
        val event = PlaybackStatsRepository.PlaybackEvent(
            songId = "song-1",
            timestamp = start + durationMs,
            durationMs = durationMs,
            startTimestamp = start,
            endTimestamp = start + durationMs
        )
        val collaboration = song(
            songId = "song-1",
            artist = "Artist A",
            artists = listOf(
                ArtistRef(id = 1L, name = "Artist A", isPrimary = true),
                ArtistRef(id = 2L, name = "Artist B", isPrimary = false)
            )
        )

        val summary = repository.buildSummaryFromEvents(
            range = StatsTimeRange.DAY,
            songs = listOf(collaboration),
            allEvents = listOf(event),
            nowMillis = start + durationMs + 1_000L
        )

        assertThat(summary.topArtists.map { it.artist })
            .containsExactly("Artist A", "Artist B")
            .inOrder()
        summary.topArtists.forEach { artist ->
            assertThat(artist.totalDurationMs).isEqualTo(durationMs)
            assertThat(artist.playCount).isEqualTo(1)
            assertThat(artist.uniqueSongs).isEqualTo(1)
        }
    }

    @Test
    fun `loadSummary counts separated artists in genre uniqueness`() = runTest {
        val repository = createRepository()
        val zoneId = ZoneId.systemDefault()
        val start = LocalDate.of(2026, 4, 10)
            .atTime(15, 0)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
        val durationMs = 30_000L
        val event = PlaybackStatsRepository.PlaybackEvent(
            songId = "song-1",
            timestamp = start + durationMs,
            durationMs = durationMs,
            startTimestamp = start,
            endTimestamp = start + durationMs
        )
        val collaboration = song(
            songId = "song-1",
            artist = "Artist A",
            artists = listOf(
                ArtistRef(id = 1L, name = "Artist A", isPrimary = true),
                ArtistRef(id = 2L, name = "Artist B", isPrimary = false)
            ),
            genre = "Pop"
        )

        val summary = repository.buildSummaryFromEvents(
            range = StatsTimeRange.DAY,
            songs = listOf(collaboration),
            allEvents = listOf(event),
            nowMillis = start + durationMs + 1_000L
        )

        assertThat(summary.topGenres.single().uniqueArtists).isEqualTo(2)
    }

    @Test
    fun `loadSummary credits a multi-genre song to each of its genres`() = runTest {
        val repository = createRepository()
        val start = LocalDate.of(2026, 4, 10)
            .atTime(15, 0)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        fun play(songId: String, offsetMs: Long, durationMs: Long) = PlaybackStatsRepository.PlaybackEvent(
            songId = songId,
            timestamp = start + offsetMs + durationMs,
            durationMs = durationMs,
            startTimestamp = start + offsetMs,
            endTimestamp = start + offsetMs + durationMs
        )

        val summary = repository.buildSummaryFromEvents(
            range = StatsTimeRange.DAY,
            songs = listOf(
                song("song-1", genre = "House; Electronic"),
                song("song-2", genre = "house"),
                song("song-3", genre = null)
            ),
            allEvents = listOf(
                play("song-1", offsetMs = 0L, durationMs = 60_000L),
                play("song-2", offsetMs = 120_000L, durationMs = 30_000L),
                play("song-3", offsetMs = 240_000L, durationMs = 10_000L)
            ),
            nowMillis = start + 600_000L
        )

        val genres = summary.topGenres.associate { it.genre to it.totalDurationMs }
        assertThat(genres).containsExactly(
            "House", 90_000L,
            "Electronic", 60_000L
        )
        assertThat(summary.topGenres.single { it.genre == "House" }.playCount).isEqualTo(2)
    }

    @Test
    fun `hasListeningActivity is false for an empty summary and true when a play falls in range`() {
        val repository = createRepository()
        val start = LocalDate.of(2026, 4, 10)
            .atTime(9, 0)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val now = start + 60_000L

        val empty = repository.buildSummaryFromEvents(
            range = StatsTimeRange.WEEK,
            songs = listOf(song("song-1")),
            allEvents = emptyList(),
            nowMillis = now
        )
        val active = repository.buildSummaryFromEvents(
            range = StatsTimeRange.WEEK,
            songs = listOf(song("song-1")),
            allEvents = listOf(event("song-1", start, durationMs = 30_000L)),
            nowMillis = now
        )

        assertThat(empty.hasListeningActivity()).isFalse()
        assertThat(active.hasListeningActivity()).isTrue()
    }

    @Test
    fun `month timeline week labels use the localized week string`() {
        val repository = createRepository(weekLabel = { week -> "$week. Hafta" })
        val start = LocalDate.of(2026, 4, 10)
            .atTime(9, 0)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

        val summary = repository.buildSummaryFromEvents(
            range = StatsTimeRange.MONTH,
            songs = listOf(song("song-1")),
            allEvents = listOf(event("song-1", start, durationMs = 30_000L)),
            nowMillis = start + 60_000L
        )

        assertThat(summary.timeline.map { it.label })
            .containsExactly("1. Hafta", "2. Hafta", "3. Hafta", "4. Hafta")
            .inOrder()
    }

    @Test
    fun `weekday month and peak day labels follow the default locale`() {
        val turkish = Locale.forLanguageTag("tr-TR")
        withDefaultLocale(turkish) {
            val repository = createRepository()
            val zoneId = ZoneId.systemDefault()
            // Wednesday 2026-04-08, inside the week and the year that end on Friday 2026-04-10.
            val start = LocalDate.of(2026, 4, 8)
                .atTime(10, 0)
                .atZone(zoneId)
                .toInstant()
                .toEpochMilli()
            val now = LocalDate.of(2026, 4, 10)
                .atTime(18, 0)
                .atZone(zoneId)
                .toInstant()
                .toEpochMilli()
            val events = listOf(event("song-1", start, durationMs = 120_000L))

            val week = repository.buildSummaryFromEvents(
                range = StatsTimeRange.WEEK,
                songs = listOf(song("song-1")),
                allEvents = events,
                nowMillis = now
            )
            val year = repository.buildSummaryFromEvents(
                range = StatsTimeRange.YEAR,
                songs = listOf(song("song-1")),
                allEvents = events,
                nowMillis = now
            )

            assertThat(week.timeline.map { it.label })
                .containsExactlyElementsIn(
                    DayOfWeek.values().map { it.getDisplayName(TextStyle.SHORT_STANDALONE, turkish) }
                )
                .inOrder()
            assertThat(year.timeline.map { it.label })
                .containsExactlyElementsIn(
                    Month.values().map { it.getDisplayName(TextStyle.SHORT_STANDALONE, turkish) }
                )
                .inOrder()
            assertThat(week.peakDayLabel)
                .isEqualTo(DayOfWeek.WEDNESDAY.getDisplayName(TextStyle.FULL, turkish))
        }
    }

    @Test
    fun `year month labels use the standalone form rather than the in-date form`() {
        val russian = Locale.forLanguageTag("ru-RU")
        val mayInDate = Month.MAY.getDisplayName(TextStyle.SHORT, russian)
        val mayStandalone = Month.MAY.getDisplayName(TextStyle.SHORT_STANDALONE, russian)
        // Russian's in-date May is genitive ("of May"); only meaningful while the forms differ.
        assumeTrue(mayInDate != mayStandalone)
        withDefaultLocale(russian) {
            val repository = createRepository()
            val start = LocalDate.of(2026, 5, 12)
                .atTime(9, 0)
                .atZone(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()

            val year = repository.buildSummaryFromEvents(
                range = StatsTimeRange.YEAR,
                songs = listOf(song("song-1")),
                allEvents = listOf(event("song-1", start, durationMs = 30_000L)),
                nowMillis = start + 60_000L
            )

            assertThat(year.timeline.map { it.label })
                .containsExactlyElementsIn(
                    Month.values().map { it.getDisplayName(TextStyle.SHORT_STANDALONE, russian) }
                )
                .inOrder()
            assertThat(year.timeline.map { it.label }).doesNotContain(mayInDate)
        }
    }

    @Test
    fun `day timeline hour labels stay english am pm so the screen can reformat them`() {
        withDefaultLocale(Locale.forLanguageTag("tr-TR")) {
            val repository = createRepository()
            val start = LocalDate.of(2026, 4, 10)
                .atTime(9, 0)
                .atZone(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()

            val summary = repository.buildSummaryFromEvents(
                range = StatsTimeRange.DAY,
                songs = listOf(song("song-1")),
                allEvents = listOf(event("song-1", start, durationMs = 30_000L)),
                nowMillis = start + 60_000L
            )

            assertThat(summary.timeline).hasSize(6)
            summary.timeline.forEach { entry ->
                assertThat(entry.label).matches("^[0-9]{1,2}(am|pm)$")
            }
        }
    }

    @Test
    fun `streamed snapshots persist across loads and saavn streams group under Streaming JioSaavn genre with split artists`() = runTest {
        val repository = createRepository()
        val zoneId = ZoneId.systemDefault()
        val start = LocalDate.of(2026, 4, 10)
            .atTime(15, 0)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()

        val saavnSong = song(
            songId = "saavn_abc123",
            durationMs = 210_000L,
            artist = "Arijit Singh, Pritam",
            artists = listOf(
                ArtistRef(id = -10L, name = "Arijit Singh", isPrimary = true),
                ArtistRef(id = -11L, name = "Pritam", isPrimary = false)
            ),
            genre = "Hindi"
        )
        val snapshot = PlaybackStatsRepository.PlayedSongSnapshot(
            songId = saavnSong.id,
            title = saavnSong.title,
            artist = saavnSong.artist,
            album = saavnSong.album,
            genre = saavnSong.genre,
            contentUriString = saavnSong.contentUriString,
            durationMs = saavnSong.duration,
            mimeType = saavnSong.mimeType,
            bitrate = saavnSong.bitrate,
            sampleRate = saavnSong.sampleRate
        )
        repository.saveStreamedSongSnapshots(listOf(snapshot))

        val loadedSnapshots = repository.loadStreamedSongSnapshots()
        assertThat(loadedSnapshots).containsKey("saavn_abc123")
        val resolvedSongs = repository.readStreamedSongsByIdsSync(listOf("saavn_abc123"))
        assertThat(resolvedSongs["saavn_abc123"]?.title).isEqualTo("Song saavn_abc123")
        assertThat(resolvedSongs["saavn_abc123"]?.genre).isEqualTo("Hindi")

        val summary = repository.buildSummaryFromEvents(
            range = StatsTimeRange.DAY,
            songs = resolvedSongs.values.toList(),
            allEvents = listOf(event("saavn_abc123", startMillis = start, durationMs = 120_000L)),
            nowMillis = start + 125_000L
        )

        assertThat(summary.topGenres.map { it.genre }).containsExactly(PlaybackStatsRepository.STREAMING_JIOSAAVN_GENRE)
        assertThat(summary.topArtists.map { it.artist }).containsExactly("Arijit Singh", "Pritam")
        assertThat(summary.songs.single().songId).isEqualTo("saavn_abc123")
    }

    @Test
    fun `untagged navidrome and jellyfin streams use streaming genre fallbacks while tagged cloud streams preserve server genres`() {
        val repository = createRepository()
        val zoneId = ZoneId.systemDefault()
        val start = LocalDate.of(2026, 4, 10)
            .atTime(16, 0)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()

        val navUntagged = song(songId = "navidrome_u1", artist = "Sub Artist", genre = null)
        val jfUntagged = song(songId = "jellyfin_u1", artist = "Jf Artist", genre = "")
        val navTagged = song(songId = "navidrome_t1", artist = "Rock Artist", genre = "Alt Rock")

        val summary = repository.buildSummaryFromEvents(
            range = StatsTimeRange.DAY,
            songs = listOf(navUntagged, jfUntagged, navTagged),
            allEvents = listOf(
                event("navidrome_u1", startMillis = start, durationMs = 60_000L),
                event("jellyfin_u1", startMillis = start + 70_000L, durationMs = 60_000L),
                event("navidrome_t1", startMillis = start + 140_000L, durationMs = 60_000L),
            ),
            nowMillis = start + 210_000L,
        )

        assertThat(summary.topGenres.map { it.genre }).containsExactly(
            PlaybackStatsRepository.STREAMING_SUBSONIC_GENRE,
            PlaybackStatsRepository.STREAMING_JELLYFIN_GENRE,
            "Alt Rock",
        )
        assertThat(summary.topGenres.map { it.genre }).doesNotContain(PlaybackStatsRepository.UNKNOWN_GENRE)
    }

    @Test
    fun `room dao performs one-time migration from legacy json files cleanly`() = runTest {
        val uniqueDir = createTempDirectory("stats-migration-test-").toFile()
        val legacyHistory = File(uniqueDir, "playback_history.json")
        val legacySnapshots = File(uniqueDir, "streamed_song_metadata.json")
        val ts = System.currentTimeMillis() - 60_000L
        legacyHistory.writeText(
            """[{"songId":"saavn_mig1","timestamp":$ts,"durationMs":120000,"startTimestamp":${ts - 120000},"endTimestamp":$ts}]"""
        )
        legacySnapshots.writeText(
            """[{"songId":"saavn_mig1","title":"Munbe Vaa","artist":"Shreya Ghoshal","album":"Sillunu Oru Kaadhal","durationMs":300000,"updatedAtMs":$ts}]"""
        )

        val testContext = mockk<android.content.Context>(relaxed = true)
        every { testContext.filesDir } returns uniqueDir
        val fakeDao = FakeStatsDao()
        val repo = PlaybackStatsRepository(testContext, fakeDao)

        val playedIds = repo.loadPlayedSongIds()
        val snapshots = repo.loadStreamedSongSnapshots()

        assertThat(File(uniqueDir, "playback_history.json.migrated").exists()).isTrue()
        assertThat(File(uniqueDir, "streamed_song_metadata.json.migrated").exists()).isTrue()
        assertThat(fakeDao.getAllEvents()).hasSize(1)
        assertThat(fakeDao.getAllSnapshots()).hasSize(1)
        assertThat(playedIds).containsExactly("saavn_mig1")
        assertThat(snapshots["saavn_mig1"]?.title).isEqualTo("Munbe Vaa")
    }

    @Test
    fun `buildSummaryFromEvents computes completion rate, source breakdown, and combine versions`() = runTest {
        val repo = createRepository()
        val zone = ZoneId.of("UTC")
        val base = LocalDate.of(2026, Month.MAY, 12).atTime(14, 0).atZone(zone).toInstant().toEpochMilli()

        val localTrack = song(songId = "101", durationMs = 200_000L, artist = "A. R. Rahman").copy(title = "New York Nagaram")
        val streamedTrack = song(songId = "saavn_101", durationMs = 200_000L, artist = "A. R. Rahman").copy(title = "New York Nagaram")

        val events = listOf(
            // Full play on local (160s / 200s >= 60%)
            PlaybackStatsRepository.PlaybackEvent("101", base + 160_000L, 160_000L, base, base + 160_000L, 200_000L),
            // Early skip on streamed (15s / 200s < 30%)
            PlaybackStatsRepository.PlaybackEvent("saavn_101", base + 200_000L, 15_000L, base + 185_000L, base + 200_000L, 200_000L),
        )

        val combined = repo.buildSummaryFromEvents(
            range = StatsTimeRange.DAY,
            songs = listOf(localTrack, streamedTrack),
            nowMillis = base + 250_000L,
            allEvents = events,
            zoneId = zone,
            combineLocalAndStreamed = true,
        )

        assertThat(combined.completionInsights.fullPlayCount).isEqualTo(1)
        assertThat(combined.completionInsights.earlySkipCount).isEqualTo(1)
        assertThat(combined.completionInsights.completionRatePercent).isEqualTo(50)
        assertThat(combined.sourceBreakdown).hasSize(2)
        // Both merged under canonical local ID "101"
        assertThat(combined.songs.map { it.songId }).containsExactly("101")
    }

    @Test
    fun `csv export and listenbrainz json import roundtrip accurately`() = runTest {
        val uniqueDir = createTempDirectory("stats-export-test-").toFile()
        val testContext = mockk<android.content.Context>(relaxed = true)
        every { testContext.filesDir } returns uniqueDir
        val fakeDao = FakeStatsDao()
        val repo = PlaybackStatsRepository(testContext, fakeDao)

        val localSong = song(songId = "42", durationMs = 210_000L, artist = "Sid Sriram").copy(title = "Thalli Pogathey")
        val lbJson = """
            {"payload":{"listens":[{"listened_at":1700000000,"track_metadata":{"track_name":"Thalli Pogathey","artist_name":"Sid Sriram","additional_info":{"duration_ms":210000}}}]}}
        """.trimIndent()

        val importedCount = repo.importStatsHistory(lbJson, isCsv = false, librarySongs = listOf(localSong))
        assertThat(importedCount).isEqualTo(1)
        assertThat(repo.loadPlayedSongIds()).containsExactly("42")

        val csv = repo.exportStatsCsv(listOf(localSong))
        assertThat(csv).contains("Thalli Pogathey")
        val reparsed = PlaybackStatsAnalytics.parseEventsFromCsv(csv)
        assertThat(reparsed).hasSize(1)
        assertThat(reparsed.first().songId).isEqualTo("42")
    }

    private class FakeStatsDao : StatsDao {
        private val events = mutableListOf<PlaybackEventEntity>()
        private val snapshots = LinkedHashMap<String, StreamedSongSnapshotEntity>()
        private val snapshotsFlow = MutableStateFlow<List<StreamedSongSnapshotEntity>>(emptyList())
        private var nextId = 1L

        override suspend fun insertEvent(entity: PlaybackEventEntity): Long {
            val id = nextId++
            events += entity.copy(id = id)
            return id
        }

        override suspend fun insertEvents(entities: List<PlaybackEventEntity>) {
            entities.forEach { insertEvent(it) }
        }

        override suspend fun getAllEvents(): List<PlaybackEventEntity> = events.sortedBy { it.startTimestamp }

        override suspend fun getEventsInWindow(startMs: Long, endMs: Long): List<PlaybackEventEntity> =
            events.filter { it.endTimestamp >= startMs && it.startTimestamp <= endMs }.sortedBy { it.startTimestamp }

        override suspend fun getDistinctSongIds(): List<String> = events.map { it.songId }.distinct()

        override suspend fun getRecentEvents(limit: Int): List<PlaybackEventEntity> =
            events.sortedByDescending { it.timestamp }.take(limit)

        override suspend fun deleteEventsBefore(cutoffMs: Long) {
            events.removeAll { it.endTimestamp < cutoffMs }
        }

        override suspend fun deleteAllEvents() {
            events.clear()
        }

        override suspend fun upsertSnapshots(entities: List<StreamedSongSnapshotEntity>) {
            entities.forEach { snapshots[it.songId] = it }
            snapshotsFlow.value = snapshots.values.toList()
        }

        override suspend fun getAllSnapshots(): List<StreamedSongSnapshotEntity> = snapshots.values.toList()

        override fun observeAllSnapshots(): Flow<List<StreamedSongSnapshotEntity>> = snapshotsFlow

        override suspend fun deleteAllSnapshots() {
            snapshots.clear()
            snapshotsFlow.value = emptyList()
        }

        override suspend fun deleteSnapshotsByIds(songIds: List<String>) {
            songIds.forEach { snapshots.remove(it) }
            snapshotsFlow.value = snapshots.values.toList()
        }

        override suspend fun trimSnapshotsToNewest(limit: Int) {
            if (snapshots.size <= limit) return
            val keep = snapshots.values.sortedByDescending { it.updatedAtMs }.take(limit)
            snapshots.clear()
            keep.forEach { snapshots[it.songId] = it }
            snapshotsFlow.value = keep
        }
    }

    private fun withDefaultLocale(locale: Locale, block: () -> Unit) {
        val previous = Locale.getDefault()
        Locale.setDefault(locale)
        try {
            block()
        } finally {
            Locale.setDefault(previous)
        }
    }

    private fun event(songId: String, startMillis: Long, durationMs: Long) =
        PlaybackStatsRepository.PlaybackEvent(
            songId = songId,
            timestamp = startMillis + durationMs,
            durationMs = durationMs,
            startTimestamp = startMillis,
            endTimestamp = startMillis + durationMs
        )

    private fun createRepository(
        weekLabel: (Int) -> String = { week -> "Week $week" }
    ): PlaybackStatsRepository {
        val uniqueDir = createTempDirectory(
            "playback-stats-test-${Instant.now().toEpochMilli()}-"
        ).toFile()
        val testContext = mockk<android.content.Context>(relaxed = true)
        every { testContext.filesDir } returns uniqueDir
        every {
            testContext.getString(R.string.presentation_batch_g_stats_week_label, *anyVararg())
        } answers {
            // MockK may hand the vararg over as one array argument or as separate arguments.
            val formatArgs = args.drop(1).flatMap { arg ->
                if (arg is Array<*>) arg.toList() else listOf(arg)
            }
            weekLabel(formatArgs.first() as Int)
        }
        return PlaybackStatsRepository(testContext)
    }

    @Test
    fun `unknown buckets from deleted songs stay out of rankings but count in totals`() = runTest {
        val repository = createRepository()
        val zoneId = ZoneId.systemDefault()
        val start = LocalDate.of(2026, 4, 10)
            .atTime(10, 0)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
        fun event(songId: String, offsetMs: Long) = PlaybackStatsRepository.PlaybackEvent(
            songId = songId,
            timestamp = start + offsetMs + 60_000L,
            durationMs = 60_000L,
            startTimestamp = start + offsetMs,
            endTimestamp = start + offsetMs + 60_000L
        )

        val summary = repository.buildSummaryFromEvents(
            range = StatsTimeRange.DAY,
            songs = listOf(song("song-1", genre = "Rock")),
            allEvents = listOf(event("song-1", 0L), event("deleted-song", 120_000L)),
            nowMillis = start + 300_000L
        )

        assertThat(summary.totalPlayCount).isEqualTo(2)
        assertThat(summary.topArtists.map { it.artist }).containsExactly("Artist")
        assertThat(summary.topAlbums.map { it.album }).containsExactly("Album")
        assertThat(summary.topGenres.map { it.genre }).containsExactly("Rock")
    }

    @Test
    fun `missing tag placeholders from untagged songs stay out of rankings`() = runTest {
        val repository = createRepository()
        val zoneId = ZoneId.systemDefault()
        val start = LocalDate.of(2026, 4, 10)
            .atTime(10, 0)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
        fun event(songId: String, offsetMs: Long) = PlaybackStatsRepository.PlaybackEvent(
            songId = songId,
            timestamp = start + offsetMs + 60_000L,
            durationMs = 60_000L,
            startTimestamp = start + offsetMs,
            endTimestamp = start + offsetMs + 60_000L
        )

        val summary = repository.buildSummaryFromEvents(
            range = StatsTimeRange.DAY,
            songs = listOf(
                song("song-1", genre = "Rock"),
                song("untagged-1", artist = "<unknown>", album = "unknown", genre = "<unknown>"),
                song("untagged-2", artist = "unknown", album = "<unknown>", genre = "unknown")
            ),
            allEvents = listOf(
                event("song-1", 0L),
                event("untagged-1", 120_000L),
                event("untagged-2", 240_000L)
            ),
            nowMillis = start + 420_000L
        )

        assertThat(summary.totalPlayCount).isEqualTo(3)
        assertThat(summary.topArtists.map { it.artist }).containsExactly("Artist")
        assertThat(summary.topAlbums.map { it.album }).containsExactly("Album")
        assertThat(summary.topGenres.map { it.genre }).containsExactly("Rock")
    }

    private fun song(
        songId: String,
        durationMs: Long = 5 * 60 * 1000L,
        artist: String = "Artist",
        artists: List<ArtistRef> = emptyList(),
        genre: String? = null,
        album: String = "Album"
    ): Song = Song(
        id = songId,
        title = "Song $songId",
        artist = artist,
        artistId = 1L,
        artists = artists,
        album = album,
        albumId = 1L,
        path = "/music/$songId.mp3",
        contentUriString = "content://media/external/audio/media/$songId",
        albumArtUriString = null,
        duration = durationMs,
        genre = genre,
        mimeType = "audio/mpeg",
        bitrate = 320_000,
        sampleRate = 44_100
    )
}
