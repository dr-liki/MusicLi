package com.drliki.MusicLi.data.backup.module

import com.drliki.MusicLi.data.backup.model.BackupSection
import com.drliki.MusicLi.data.backup.model.BackupValidationResult
import com.drliki.MusicLi.data.backup.validation.ContentSanitizer
import com.drliki.MusicLi.data.backup.validation.ModuleSchemaValidator
import com.drliki.MusicLi.data.database.MusicDao
import com.drliki.MusicLi.data.database.SongEntity
import com.drliki.MusicLi.data.database.SongSummary
import com.drliki.MusicLi.data.model.PlaybackQueueDetail
import com.drliki.MusicLi.data.model.PlaybackQueueSummary
import com.drliki.MusicLi.data.model.QueueKey
import com.drliki.MusicLi.data.model.QueueSourceType
import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.data.repository.MultiQueueRepository
import com.google.gson.GsonBuilder
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PlaybackQueuesModuleHandlerTest {

    private val gson = GsonBuilder().serializeNulls().create()
    private val sourceDao = mockk<MusicDao>()
    private val targetDao = mockk<MusicDao>()
    private val multiQueueRepository = mockk<MultiQueueRepository>(relaxed = true)

    private fun song(id: String, title: String, art: String = "art://$id") = Song(
        id = id,
        title = title,
        artist = "Artist",
        artistId = 1L,
        album = "Album",
        albumId = 1L,
        contentUriString = "jellyfin://$id",
        albumArtUriString = art,
        duration = 200_000L,
        genre = "Pop",
        path = "",
        mimeType = "audio/mpeg",
        bitrate = null,
        sampleRate = null,
    )

    private fun entitySong(id: Long, title: String, art: String) = SongEntity(
        id = id,
        title = title,
        artistName = "Artist",
        artistId = 1L,
        albumName = "Album",
        albumId = 1L,
        contentUriString = "jellyfin://$id",
        albumArtUriString = art,
        duration = 200_000L,
        genre = "Pop",
        filePath = "",
        parentDirectoryPath = "",
    )

    @Test
    fun `backed-up queues remap local MediaStore song ids across devices and pass validation`() = runTest {
        val songOne = song("1", "Track One")
        val songTwo = song("2", "Track Two")
        val exportedDetail = PlaybackQueueDetail(
            summary = PlaybackQueueSummary(
                queueId = QueueKey.album(9L),
                title = "Favorite Album",
                sourceType = QueueSourceType.ALBUM,
                trackCount = 2,
                currentIndex = 1,
                currentPositionMs = 15_000L,
                isPinned = true,
                playbackSpeed = 1.5f,
            ),
            songs = listOf(songOne, songTwo),
            originalSongs = listOf(songOne, songTwo),
            originalPlaylistIds = listOf(null, null),
        )
        coEvery { multiQueueRepository.exportAllForBackup() } returns listOf(exportedDetail)
        coEvery { sourceDao.getAllLocalSongSummaries() } returns listOf(
            SongSummary(1L, "Track One", "Artist", "Album", 200_000L),
            SongSummary(2L, "Track Two", "Artist", "Album", 200_000L),
        )

        val payload = PlaybackQueuesModuleHandler(
            multiQueueRepository = multiQueueRepository,
            songResolver = BackupSongResolver(sourceDao),
            gson = gson,
        ).export()

        val validationResult = ModuleSchemaValidator(ContentSanitizer()).validate(
            BackupSection.PLAYBACK_QUEUES,
            payload,
        )
        assertTrue(validationResult is BackupValidationResult.Valid)

        coEvery { targetDao.getAllLocalSongSummaries() } returns listOf(
            SongSummary(1L, "Unrelated", "Artist", "Album", 200_000L),
            SongSummary(41L, "Track One", "Artist", "Album", 200_000L),
            SongSummary(42L, "Track Two", "Artist", "Album", 200_000L),
        )
        coEvery { targetDao.getSongsByIdsListSimple(any()) } returns listOf(
            entitySong(41L, "Track One", "art://new/41"),
            entitySong(42L, "Track Two", "art://new/42"),
        )
        val restoredSlot = slot<List<PlaybackQueueDetail>>()
        coEvery { multiQueueRepository.replaceAllFromBackup(capture(restoredSlot)) } just Runs

        PlaybackQueuesModuleHandler(
            multiQueueRepository = multiQueueRepository,
            songResolver = BackupSongResolver(targetDao),
            gson = gson,
        ).restore(payload)

        val restored = restoredSlot.captured.single()
        assertEquals(listOf("41", "42"), restored.songs.map { it.id })
        assertEquals("42", restored.summary.currentMediaId)
        assertEquals(15_000L, restored.summary.currentPositionMs)
        assertTrue(restored.summary.isPinned)
        assertEquals(1.5f, restored.summary.playbackSpeed)
    }
}
