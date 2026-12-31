package com.drliki.MusicLi.data.repository

import com.drliki.MusicLi.data.database.TransitionDao
import com.drliki.MusicLi.data.database.TransitionRuleEntity
import com.drliki.MusicLi.data.model.TransitionMode
import com.drliki.MusicLi.data.model.TransitionSettings
import com.drliki.MusicLi.data.model.TransitionSource
import com.drliki.MusicLi.data.preferences.UserPreferencesRepository
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class TransitionRepositoryImplTest {
    private val dao = mockk<TransitionDao>()
    private val preferences = mockk<UserPreferencesRepository>()
    private val repository = TransitionRepositoryImpl(dao, preferences)

    private val global = TransitionSettings(mode = TransitionMode.OVERLAP, durationMs = 12_000)

    private fun pairRule() = TransitionRuleEntity(
        id = 1,
        playlistId = "p",
        fromTrackId = "a",
        toTrackId = "b",
        settings = TransitionSettings(mode = TransitionMode.OVERLAP, durationMs = 30_000),
    )

    @Test
    fun `a plain pair row resolves as playlist specific`() = runTest {
        val rule = pairRule()
        every { dao.getSpecificRule("p", "a", "b") } returns flowOf(rule)

        val resolution = repository.resolveTransitionSettings("p", "a", "b").first()

        assertEquals(TransitionSource.PLAYLIST_SPECIFIC, resolution.source)
        assertEquals(rule.settings, resolution.settings)
    }

    @Test
    fun `missing pair and playlist default falls back to global settings`() = runTest {
        every { dao.getSpecificRule("p", "a", "b") } returns flowOf(null)
        every { dao.getPlaylistDefaultRule("p") } returns flowOf(null)
        every { preferences.globalTransitionSettingsFlow } returns flowOf(global)

        val resolution = repository.resolveTransitionSettings("p", "a", "b").first()

        assertEquals(TransitionSource.GLOBAL_DEFAULT, resolution.source)
        assertEquals(global, resolution.settings)
    }
}
