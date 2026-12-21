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
            every { hasBluetoothPermission } returns MutableStateFlow(true)
            every { isBluetoothEnabled } returns MutableStateFlow(true)
            every { pairedBluetoothDevices } returns MutableStateFlow(emptyList())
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
            every { hasBluetoothPermission } returns MutableStateFlow(true)
            every { isBluetoothEnabled } returns MutableStateFlow(true)
            every { pairedBluetoothDevices } returns MutableStateFlow(emptyList())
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

    @Test
    fun `filterDisconnectedBondedBluetoothDevices excludes active devices and non-audio devices`() {
        val bonded = listOf(
            PairedBluetoothAudioDevice(address = "AA:BB:CC:11:22:33", name = "WH-1000XM5", isAudioCandidate = true),
            PairedBluetoothAudioDevice(address = "11:22:33:44:55:66", name = "Pixel Watch", isAudioCandidate = false),
            PairedBluetoothAudioDevice(address = "77:88:99:AA:BB:CC", name = "JBL Flip 6", isAudioCandidate = true),
            PairedBluetoothAudioDevice(address = "DD:EE:FF:00:11:22", name = "AirPods Pro", isAudioCandidate = true),
        )

        val result = AudioOutputStateHolder.filterDisconnectedBondedBluetoothDevices(
            bondedDevices = bonded,
            connectedAddresses = setOf("aa:bb:cc:11:22:33"),
            connectedNames = setOf("airpods pro"),
        )

        org.junit.jupiter.api.Assertions.assertEquals(1, result.size)
        org.junit.jupiter.api.Assertions.assertEquals("JBL Flip 6", result[0].name)
    }

    @Test
    fun `streamVolumeRatio and streamVolumeTargetIndex clamp cleanly and setDeviceVolume delegates`() {
        org.junit.jupiter.api.Assertions.assertEquals(0f, streamVolumeRatio(3, 0))
        org.junit.jupiter.api.Assertions.assertEquals(0.5f, streamVolumeRatio(8, 16))
        org.junit.jupiter.api.Assertions.assertEquals(1f, streamVolumeRatio(20, 15))
        org.junit.jupiter.api.Assertions.assertEquals(0, streamVolumeTargetIndex(0.4f, 0))
        org.junit.jupiter.api.Assertions.assertEquals(8, streamVolumeTargetIndex(0.5f, 15))
        org.junit.jupiter.api.Assertions.assertEquals(15, streamVolumeTargetIndex(1.4f, 15))

        val audioOutputStateHolder = mockk<AudioOutputStateHolder>(relaxed = true) {
            every { outputs } returns MutableStateFlow(emptyList())
            every { hasBluetoothPermission } returns MutableStateFlow(true)
            every { isBluetoothEnabled } returns MutableStateFlow(true)
            every { pairedBluetoothDevices } returns MutableStateFlow(emptyList())
            every { deviceVolume } returns MutableStateFlow(0.6f)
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

        viewModel.setDeviceVolume(0.75f)
        verify { audioOutputStateHolder.setDeviceVolume(0.75f) }
    }
}
