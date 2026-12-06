package com.drliki.MusicLi.presentation.viewmodel

import com.drliki.MusicLi.MainCoroutineExtension
import com.drliki.MusicLi.data.preferences.UserPreferencesRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

@ExtendWith(MainCoroutineExtension::class)
class AudioOutputViewModelTest {

    @Test
    fun `closing picker stops cast discovery when not casting`() {
        val audioOutputStateHolder = mockk<AudioOutputStateHolder>(relaxed = true) {
            every { outputs } returns MutableStateFlow(emptyList())
        }
        val castStateHolder = mockk<CastStateHolder>(relaxed = true) {
            every { castRoutes } returns MutableStateFlow(emptyList())
            every { selectedRoute } returns MutableStateFlow(null)
            every { isRemotePlaybackActive } returns MutableStateFlow(false)
            every { isCastConnecting } returns MutableStateFlow(false)
            every { routeVolume } returns MutableStateFlow(0)
            every { isRefreshingRoutes } returns MutableStateFlow(false)
            every { castSession } returns MutableStateFlow(null)
        }
        val castRouteStateHolder = mockk<CastRouteStateHolder>(relaxed = true)
        val userPreferencesRepository = mockk<UserPreferencesRepository>(relaxed = true) {
            every { chromecastEnabledFlow } returns MutableStateFlow(true)
        }

        val viewModel = AudioOutputViewModel(
            audioOutputStateHolder = audioOutputStateHolder,
            castStateHolder = castStateHolder,
            castRouteStateHolder = castRouteStateHolder,
            userPreferencesRepository = userPreferencesRepository,
        )

        viewModel.setPickerActive(false)

        verify { audioOutputStateHolder.stop() }
        verify { castStateHolder.stopDiscovery() }
    }

    @Test
    fun `selecting local audio device disconnects active cast session`() {
        val audioOutputStateHolder = mockk<AudioOutputStateHolder>(relaxed = true) {
            every { outputs } returns MutableStateFlow(emptyList())
        }
        val castStateHolder = mockk<CastStateHolder>(relaxed = true) {
            every { castRoutes } returns MutableStateFlow(emptyList())
            every { selectedRoute } returns MutableStateFlow(null)
            every { isRemotePlaybackActive } returns MutableStateFlow(true)
            every { isCastConnecting } returns MutableStateFlow(false)
            every { routeVolume } returns MutableStateFlow(0)
            every { isRefreshingRoutes } returns MutableStateFlow(false)
            every { castSession } returns MutableStateFlow(null)
        }
        val castRouteStateHolder = mockk<CastRouteStateHolder>(relaxed = true)
        val userPreferencesRepository = mockk<UserPreferencesRepository>(relaxed = true) {
            every { chromecastEnabledFlow } returns MutableStateFlow(true)
        }

        val viewModel = AudioOutputViewModel(
            audioOutputStateHolder = audioOutputStateHolder,
            castStateHolder = castStateHolder,
            castRouteStateHolder = castRouteStateHolder,
            userPreferencesRepository = userPreferencesRepository,
        )

        viewModel.selectOutput(42)

        verify { castRouteStateHolder.disconnect() }
        verify { audioOutputStateHolder.select(42) }
    }
}
