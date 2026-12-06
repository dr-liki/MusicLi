package com.drliki.MusicLi.presentation.settings.search

import com.drliki.MusicLi.presentation.model.SettingsCategory
import com.drliki.MusicLi.presentation.navigation.Screen
import com.drliki.MusicLi.presentation.screens.MainSettingsEntry
import com.drliki.MusicLi.presentation.screens.mainSettingsEntries
import com.drliki.MusicLi.presentation.viewmodel.SettingsUiState
import com.drliki.MusicLi.presentation.viewmodel.SettingsViewModel
import com.google.common.truth.Truth.assertThat
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Test

class ConnectedDevicesSettingsTest {

    @Test
    fun `connected devices category is exposed in main settings list`() {
        val entry = MainSettingsEntry.Category(SettingsCategory.CONNECTED_DEVICES)
        assertThat(mainSettingsEntries).contains(entry)
        assertThat(entry.route).isEqualTo(Screen.SettingsCategory.createRoute("connected_devices"))
    }

    @Test
    fun `chromecast and android auto toggles live under connected devices category`() {
        val settings = SettingsRegistry.allSettings
        val chromecast = settings.single { it.id == "connected_chromecast_enabled" }
        val androidAuto = settings.single { it.id == "connected_android_auto_enabled" }
        val autoOffline = settings.single { it.id == "playback_android_auto_offline" }

        assertThat(chromecast.category).isEqualTo(SettingsCategory.CONNECTED_DEVICES)
        assertThat(androidAuto.category).isEqualTo(SettingsCategory.CONNECTED_DEVICES)
        assertThat(autoOffline.category).isEqualTo(SettingsCategory.CONNECTED_DEVICES)

        assertThat(chromecast.getValue?.invoke(SettingsUiState())).isTrue()
        assertThat(androidAuto.getValue?.invoke(SettingsUiState())).isTrue()
        assertThat(autoOffline.getValue?.invoke(SettingsUiState())).isFalse()

        val viewModel = mockk<SettingsViewModel>(relaxed = true)
        chromecast.onToggle?.invoke(viewModel, false)
        androidAuto.onToggle?.invoke(viewModel, false)
        autoOffline.onToggle?.invoke(viewModel, true)

        verify { viewModel.setChromecastEnabled(false) }
        verify { viewModel.setAndroidAutoEnabled(false) }
        verify { viewModel.setAndroidAutoOfflineOnly(true) }
    }
}
