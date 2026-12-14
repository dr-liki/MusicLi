package com.drliki.MusicLi.presentation.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.drliki.MusicLi.R
import com.drliki.MusicLi.presentation.model.SettingsCategory
import com.drliki.MusicLi.presentation.navigation.Screen

/**
 * The accent family a settings row is tinted with. Rows name a role of the active [ColorScheme]
 * instead of a fixed colour, so they follow the now-playing, wallpaper, preset and AMOLED schemes.
 */
internal enum class SettingsIconTone { PRIMARY, SECONDARY, TERTIARY }

/** Icon circle background paired with the icon tint for a row of the given [tone]. */
internal fun ColorScheme.settingsIconColors(tone: SettingsIconTone): Pair<Color, Color> = when (tone) {
    SettingsIconTone.PRIMARY -> primaryContainer to onPrimaryContainer
    SettingsIconTone.SECONDARY -> secondaryContainer to onSecondaryContainer
    SettingsIconTone.TERTIARY -> tertiaryContainer to onTertiaryContainer
}

/**
 * Accent for thin markers such as the settings search result bars. Container colours sit too
 * close to the card surface to read at that width, so markers use the accent role itself.
 */
internal fun ColorScheme.settingsAccentColor(tone: SettingsIconTone): Color = when (tone) {
    SettingsIconTone.PRIMARY -> primary
    SettingsIconTone.SECONDARY -> secondary
    SettingsIconTone.TERTIARY -> tertiary
}

/** Fixed per category, so a category keeps its tone in the main list and in search results. */
internal val SettingsCategory.iconTone: SettingsIconTone
    get() = when (this) {
        SettingsCategory.LIBRARY -> SettingsIconTone.PRIMARY
        SettingsCategory.APPEARANCE -> SettingsIconTone.TERTIARY
        SettingsCategory.HOME_NAVIGATION -> SettingsIconTone.PRIMARY
        SettingsCategory.PLAYBACK -> SettingsIconTone.SECONDARY
        SettingsCategory.BEHAVIOR -> SettingsIconTone.PRIMARY
        SettingsCategory.BACKUP_RESTORE -> SettingsIconTone.TERTIARY
        SettingsCategory.DEVELOPER -> SettingsIconTone.SECONDARY
        SettingsCategory.EQUALIZER -> SettingsIconTone.TERTIARY
        SettingsCategory.CONNECTED_DEVICES -> SettingsIconTone.SECONDARY
        SettingsCategory.DEVICE_CAPABILITIES -> SettingsIconTone.SECONDARY
        SettingsCategory.ABOUT -> SettingsIconTone.SECONDARY
    }

/** A row of the main Settings list. */
internal sealed interface MainSettingsEntry {
    val iconTone: SettingsIconTone
    val route: String

    /** A row drawn from the category's own title, subtitle and icon. */
    data class Category(val category: SettingsCategory) : MainSettingsEntry {
        override val iconTone: SettingsIconTone
            get() = category.iconTone

        override val route: String
            get() = when (category) {
                SettingsCategory.EQUALIZER -> Screen.Equalizer.createRoute()
                SettingsCategory.DEVICE_CAPABILITIES -> Screen.DeviceCapabilities.createRoute()
                SettingsCategory.ABOUT -> Screen.About.createRoute()
                else -> Screen.SettingsCategory.createRoute(category.id)
            }
    }

    /** A row for a settings screen that is not a [SettingsCategory]. */
    enum class Destination(
        @StringRes val titleRes: Int,
        @StringRes val subtitleRes: Int,
        val icon: ImageVector,
        override val iconTone: SettingsIconTone,
        override val route: String
    ) : MainSettingsEntry {
        // Settings search groups the lyrics options under Playback, so the row shares its tone.
        LYRICS(
            titleRes = R.string.setcat_lyrics_title,
            subtitleRes = R.string.setcat_lyrics_subtitle,
            icon = Icons.Rounded.Lyrics,
            iconTone = SettingsIconTone.SECONDARY,
            route = Screen.LyricsSettings.createRoute()
        ),
        DOWNLOADS(
            titleRes = R.string.cloud_downloads_title,
            subtitleRes = R.string.cloud_downloads_settings_subtitle,
            icon = Icons.Rounded.CloudDownload,
            iconTone = SettingsIconTone.PRIMARY,
            route = Screen.CloudDownloads.createRoute()
        ),
        STORAGE_SENSE(
            titleRes = R.string.storage_sense_title,
            subtitleRes = R.string.storage_sense_settings_subtitle,
            icon = Icons.Rounded.Storage,
            iconTone = SettingsIconTone.TERTIARY,
            route = Screen.StorageSense.createRoute()
        ),
        ACCOUNTS(
            titleRes = R.string.settings_accounts_row_title,
            subtitleRes = R.string.settings_accounts_row_subtitle,
            icon = Icons.Rounded.AccountCircle,
            iconTone = SettingsIconTone.PRIMARY,
            route = Screen.Accounts.createRoute()
        ),
        UPDATES(
            titleRes = R.string.updates_title,
            subtitleRes = R.string.updates_settings_subtitle,
            icon = Icons.Rounded.SystemUpdate,
            iconTone = SettingsIconTone.PRIMARY,
            route = Screen.Updates.createRoute()
        )
    }
}

/** A labeled Expressive section of the main Settings screen. */
internal data class SettingsMenuSection(
    @StringRes val titleRes: Int,
    val entries: List<MainSettingsEntry>
)

/**
 * The 5 cohesive top-level groups in main Settings. Row corner shapes are scoped per group so
 * each group forms its own Material 3 Expressive card block.
 */
internal val mainSettingsSections: List<SettingsMenuSection> = listOf(
    SettingsMenuSection(
        titleRes = R.string.settings_group_audio_playback,
        entries = listOf(
            MainSettingsEntry.Category(SettingsCategory.PLAYBACK),
            MainSettingsEntry.Category(SettingsCategory.EQUALIZER),
            MainSettingsEntry.Destination.LYRICS,
            MainSettingsEntry.Category(SettingsCategory.CONNECTED_DEVICES)
        )
    ),
    SettingsMenuSection(
        titleRes = R.string.settings_group_look_navigation,
        entries = listOf(
            MainSettingsEntry.Category(SettingsCategory.APPEARANCE),
            MainSettingsEntry.Category(SettingsCategory.HOME_NAVIGATION),
            MainSettingsEntry.Category(SettingsCategory.BEHAVIOR)
        )
    ),
    SettingsMenuSection(
        titleRes = R.string.settings_group_library_cloud_storage,
        entries = listOf(
            MainSettingsEntry.Category(SettingsCategory.LIBRARY),
            MainSettingsEntry.Destination.ACCOUNTS,
            MainSettingsEntry.Destination.DOWNLOADS,
            MainSettingsEntry.Destination.STORAGE_SENSE
        )
    ),
    SettingsMenuSection(
        titleRes = R.string.settings_group_data_system,
        entries = listOf(
            MainSettingsEntry.Category(SettingsCategory.BACKUP_RESTORE),
            MainSettingsEntry.Category(SettingsCategory.DEVICE_CAPABILITIES),
            MainSettingsEntry.Category(SettingsCategory.DEVELOPER)
        )
    ),
    SettingsMenuSection(
        titleRes = R.string.settings_group_app_updates,
        entries = listOf(
            MainSettingsEntry.Destination.UPDATES,
            MainSettingsEntry.Category(SettingsCategory.ABOUT)
        )
    )
)

/** Flat list of every row on the main Settings screen in display order. */
internal val mainSettingsEntries: List<MainSettingsEntry> =
    mainSettingsSections.flatMap { it.entries }

private val SingleGroupItemShape = RoundedCornerShape(24.dp)
private val FirstGroupItemShape =
    RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
private val MiddleGroupItemShape = RoundedCornerShape(4.dp)
private val LastGroupItemShape =
    RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 24.dp, bottomEnd = 24.dp)

/** Shape of row [index] in a group of [count] rows: only the group's outer corners are fully rounded. */
internal fun settingsGroupItemShape(index: Int, count: Int): Shape = when {
    count == 1 -> SingleGroupItemShape
    index == 0 -> FirstGroupItemShape
    index == count - 1 -> LastGroupItemShape
    else -> MiddleGroupItemShape
}
