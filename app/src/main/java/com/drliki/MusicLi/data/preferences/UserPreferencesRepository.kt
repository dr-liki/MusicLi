package com.drliki.MusicLi.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.media3.common.Player
import com.drliki.MusicLi.data.diagnostics.AdvancedPerformanceDiagnostics
import com.drliki.MusicLi.data.model.PlaybackQueueSnapshot
import com.drliki.MusicLi.data.model.Playlist
import com.drliki.MusicLi.data.model.SortOption
import com.drliki.MusicLi.data.model.FolderSource
import com.drliki.MusicLi.data.model.LyricsSourcePreference
import com.drliki.MusicLi.data.model.AudioOutputMode
import com.drliki.MusicLi.data.model.TransitionSettings
import com.drliki.MusicLi.data.equalizer.EqualizerPreset
import com.drliki.MusicLi.data.model.StorageFilter
import com.drliki.MusicLi.data.update.UpdateChannel
import com.drliki.MusicLi.utils.PlaybackSpeedUtils
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.text.get
import kotlin.text.set
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

object ThemePreference {
    const val DEFAULT = "default"
    const val DYNAMIC = "dynamic"
    const val ALBUM_ART = "album_art"
    const val GLOBAL = "global"
}

object AppThemeMode {
    const val FOLLOW_SYSTEM = "follow_system"
    const val LIGHT = "light"
    const val DARK = "dark"
}

const val MIN_NAV_BAR_CORNER_RADIUS = 0
const val MAX_NAV_BAR_CORNER_RADIUS = 60

internal fun sanitizeNavBarCornerRadius(radius: Int): Int =
        radius.coerceIn(MIN_NAV_BAR_CORNER_RADIUS, MAX_NAV_BAR_CORNER_RADIUS)

/**
 * Length of the volume fade on play/pause. The default keeps the fade the app has always
 * had; 0 disables it, so play and pause cut the audio instantly.
 */
const val DEFAULT_PLAY_PAUSE_FADE_DURATION_MS = 500
const val MAX_PLAY_PAUSE_FADE_DURATION_MS = 2000

internal fun sanitizePlayPauseFadeDurationMs(durationMs: Int): Int =
        durationMs.coerceIn(0, MAX_PLAY_PAUSE_FADE_DURATION_MS)

/**
 * Album art quality settings for developer options.
 * Controls maximum resolution for album artwork in player view.
 * Thumbnails in lists always use low resolution for performance.
 *
 * @property maxSize Maximum size in pixels (0 = original size)
 * @property label Human-readable label for UI
 */
enum class AlbumArtQuality(val maxSize: Int, val label: String) {
    LOW(256, "Low (256px) - Better performance"),
    MEDIUM(512, "Medium (512px) - Balanced"),
    HIGH(800, "High (800px) - Best quality"),
    ORIGINAL(0, "Original - Maximum quality")
}

data class AdvancedPerformanceDiagnosticsSettings(
    val enabled: Boolean,
    val sessionStartedEpochMs: Long?,
    val expiresAtEpochMs: Long?
) {
    fun isActive(nowEpochMs: Long = System.currentTimeMillis()): Boolean =
        enabled && expiresAtEpochMs?.let { nowEpochMs < it } == true
}

internal data class LocalAlbumGroupingSettings(
    val byTitle: Boolean = false,
    val indexVersion: String = "false:0",
    val requiresReindex: Boolean = false
)

@Singleton
class UserPreferencesRepository
@Inject
constructor(
        private val dataStore: DataStore<Preferences>,
        private val json: Json
) {

    private val backupExcludedKeyNames = setOf(
        PreferencesKeys.INITIAL_SETUP_DONE.name,
        // Describes this device's artwork cache, not a user choice — restoring another
        // device's value would misreport what the local cache was built from.
        PreferencesKeys.FOLDER_ALBUM_ART_CACHE_STATE.name,
        // Describes which text repair this install's library database went through, not a user
        // choice — restoring another device's value could skip or repeat the repair here.
        PreferencesKeys.METADATA_CHARSET_REPAIR_VERSION.name,
        PreferencesKeys.EMBEDDED_TAG_SCAN_VERSION.name,
        PreferencesKeys.LOCAL_ALBUM_GROUPING_REVISION.name,
        PreferencesKeys.APPLIED_LOCAL_ALBUM_GROUPING_VERSION.name,
        "cloud_download_export_tree_uri",
        "cloud_download_export_tree_name",
        "listenbrainz_token",
        "lastfm_session_key",
        // Update settings describe this install's release channel preferences; keep them local.
        PreferencesKeys.UPDATE_CHANNEL.name,
        PreferencesKeys.UPDATE_AUTO_CHECK.name,
        PreferencesKeys.UPDATE_LAST_NOTIFIED_VERSION.name,
        PreferencesKeys.MULTI_QUEUE_LEGACY_MIGRATED.name
    )

    private object PreferencesKeys {
        val APP_REBRAND_DIALOG_SHOWN = booleanPreferencesKey("app_rebrand_dialog_shown")
        val RECAP_HOME_CARD_DISMISSED_YEAR = intPreferencesKey("recap_home_card_dismissed_year")
        val ALLOWED_DIRECTORIES = stringSetPreferencesKey("allowed_directories")
        val BLOCKED_DIRECTORIES = stringSetPreferencesKey("blocked_directories")
        val INITIAL_SETUP_DONE = booleanPreferencesKey("initial_setup_done")
        val PLAYER_THEME_PREFERENCE = stringPreferencesKey("player_theme_preference_v2")
        val ALBUM_ART_PALETTE_STYLE = stringPreferencesKey("album_art_palette_style_v1")
        val APP_THEME_MODE = stringPreferencesKey("app_theme_mode")
        val APP_ICON_STYLE = stringPreferencesKey("app_icon_style_v1")
        val FAVORITE_SONG_IDS = stringSetPreferencesKey("favorite_song_ids")
        val USER_PLAYLISTS = stringPreferencesKey("user_playlists_json_v1")
        val PLAYLIST_SONG_ORDER_MODES = stringPreferencesKey("playlist_song_order_modes")

        val SONGS_SORT_OPTION = stringPreferencesKey("songs_sort_option")
        val SONGS_SECONDARY_SORT_OPTION = stringPreferencesKey("songs_secondary_sort_option")
        val SONGS_SORT_OPTION_MIGRATED = booleanPreferencesKey("songs_sort_option_migrated_v2")
        val ALBUMS_SORT_OPTION = stringPreferencesKey("albums_sort_option")
        val ARTISTS_SORT_OPTION = stringPreferencesKey("artists_sort_option")
        val PLAYLISTS_SORT_OPTION = stringPreferencesKey("playlists_sort_option")
        val FOLDERS_SORT_OPTION = stringPreferencesKey("folders_sort_option")
        val FOLDER_SONGS_SORT_OPTION = stringPreferencesKey("folder_songs_sort_option")
        val GENRES_SORT_OPTION = stringPreferencesKey("genres_sort_option")
        val YEARS_SORT_OPTION = stringPreferencesKey("years_sort_option")
        val GENRE_DETAIL_SORT_OPTION = stringPreferencesKey("genre_detail_sort_option")
        val GENRE_DETAIL_SORT_ASCENDING = booleanPreferencesKey("genre_detail_sort_ascending")
        val GENRE_CARD_STYLE = stringPreferencesKey("genre_card_style")
        val LIKED_SONGS_SORT_OPTION = stringPreferencesKey("liked_songs_sort_option")

        val LAST_LIBRARY_TAB_INDEX =
                intPreferencesKey("last_library_tab_index")
        val LAST_STORAGE_FILTER = stringPreferencesKey("last_storage_filter")
        val MOCK_GENRES_ENABLED = booleanPreferencesKey("mock_genres_enabled")
        val LAST_DAILY_MIX_UPDATE = longPreferencesKey("last_daily_mix_update")
        val DAILY_MIX_REPLACED_AT = longPreferencesKey("daily_mix_replaced_at")
        val DAILY_MIX_SONG_IDS = stringPreferencesKey("daily_mix_song_ids")
        val YOUR_MIX_SONG_IDS = stringPreferencesKey("your_mix_song_ids")
        val NAV_BAR_CORNER_RADIUS = intPreferencesKey("nav_bar_corner_radius")
        val NAV_BAR_STYLE = stringPreferencesKey("nav_bar_style")
        val NAV_BAR_COMPACT_MODE = booleanPreferencesKey("nav_bar_compact_mode")
        val CAROUSEL_STYLE = stringPreferencesKey("carousel_style")
        val LIBRARY_NAVIGATION_MODE = stringPreferencesKey("library_navigation_mode")
        val LAUNCH_TAB = stringPreferencesKey("launch_tab")

        val GLOBAL_TRANSITION_SETTINGS = stringPreferencesKey("global_transition_settings_json")
        val LIBRARY_TABS_ORDER = stringPreferencesKey("library_tabs_order")
        val LIBRARY_TABS_FOLDERS_MIGRATED = booleanPreferencesKey("library_tabs_folders_migrated")
        val LIBRARY_TABS_GENRES_MIGRATED = booleanPreferencesKey("library_tabs_genres_migrated")
        val LIBRARY_TABS_YEARS_MIGRATED = booleanPreferencesKey("library_tabs_years_migrated")
        val IS_FOLDER_FILTER_ACTIVE = booleanPreferencesKey("is_folder_filter_active")
        val IS_FOLDERS_PLAYLIST_VIEW = booleanPreferencesKey("is_folders_playlist_view")
        val HIDE_LOCAL_MEDIA = booleanPreferencesKey("hide_local_media")
        val FOLDERS_SOURCE = stringPreferencesKey("folders_source")
        val NAVIDROME_SELECTED_MUSIC_FOLDER_IDS =
                stringSetPreferencesKey("navidrome_selected_music_folder_ids")
        val JELLYFIN_SELECTED_LIBRARY_IDS =
                stringSetPreferencesKey("jellyfin_selected_library_ids")
        val JELLYFIN_SYNC_FAVORITES = booleanPreferencesKey("jellyfin_sync_favorites")
        val FOLDER_BACK_GESTURE_NAVIGATION = booleanPreferencesKey("folder_back_gesture_navigation")
        val USE_SMOOTH_CORNERS = booleanPreferencesKey("use_smooth_corners")
        val KEEP_PLAYING_IN_BACKGROUND = booleanPreferencesKey("keep_playing_in_background")
        val KEEP_SCREEN_AWAKE_WHILE_PLAYING =
                booleanPreferencesKey("keep_screen_awake_while_playing")
        val IS_CROSSFADE_ENABLED = booleanPreferencesKey("is_crossfade_enabled")
        val AUDIO_OUTPUT_MODE = stringPreferencesKey("audio_output_mode_v1")
        val SMART_CROSSFADE_ENABLED = booleanPreferencesKey("smart_crossfade_enabled")
        val HI_FI_MODE_ENABLED = booleanPreferencesKey("hi_fi_mode_enabled")
        val CROSSFADE_DURATION = intPreferencesKey("crossfade_duration")
        val PLAY_PAUSE_FADE_DURATION = intPreferencesKey("play_pause_fade_duration_ms")
        val PLAYBACK_SPEED = androidx.datastore.preferences.core.floatPreferencesKey("playback_speed")
        val CUSTOM_GENRES = androidx.datastore.preferences.core.stringSetPreferencesKey("custom_genres")
        val CUSTOM_GENRE_ICONS = stringPreferencesKey("custom_genre_icons")
        val REPEAT_MODE = intPreferencesKey("repeat_mode")
        val IS_SHUFFLE_ON = booleanPreferencesKey("is_shuffle_on")
        val PERSISTENT_SHUFFLE_ENABLED = booleanPreferencesKey("persistent_shuffle_enabled")
        val RESUME_ON_HEADSET_RECONNECT = booleanPreferencesKey("resume_on_headset_reconnect")
        val BLUETOOTH_AUTOPLAY = booleanPreferencesKey("bluetooth_autoplay")
        val BLUETOOTH_AUTOPLAY_SOURCE = stringPreferencesKey("bluetooth_autoplay_source")
        val QS_TILE_PLAY_SOURCE = stringPreferencesKey("qs_tile_play_source")
        val SHOW_QUEUE_HISTORY = booleanPreferencesKey("show_queue_history")
        val PLAYBACK_QUEUE_SNAPSHOT = stringPreferencesKey("playback_queue_snapshot_v1")
        val FULL_PLAYER_SHOW_FILE_INFO = booleanPreferencesKey("full_player_show_file_info")
        val FULL_PLAYER_DELAY_ALL = booleanPreferencesKey("full_player_delay_all")
        val FULL_PLAYER_DELAY_ALBUM = booleanPreferencesKey("full_player_delay_album")
        val FULL_PLAYER_DELAY_METADATA = booleanPreferencesKey("full_player_delay_metadata")
        val FULL_PLAYER_DELAY_PROGRESS = booleanPreferencesKey("full_player_delay_progress")
        val FULL_PLAYER_DELAY_CONTROLS = booleanPreferencesKey("full_player_delay_controls")
        val FULL_PLAYER_PLACEHOLDERS = booleanPreferencesKey("full_player_placeholders")
        val FULL_PLAYER_PLACEHOLDER_TRANSPARENT = booleanPreferencesKey("full_player_placeholder_transparent")
        val FULL_PLAYER_PLACEHOLDERS_ON_CLOSE = booleanPreferencesKey("full_player_placeholders_on_close")
        val FULL_PLAYER_SWITCH_ON_DRAG_RELEASE = booleanPreferencesKey("full_player_switch_on_drag_release")
        val FULL_PLAYER_DELAY_THRESHOLD = intPreferencesKey("full_player_delay_threshold_percent")
        val FULL_PLAYER_CLOSE_THRESHOLD = intPreferencesKey("full_player_close_threshold_percent")
        val USE_PLAYER_SHEET_V2 = booleanPreferencesKey("use_player_sheet_v2")

        val ARTIST_DELIMITERS = stringPreferencesKey("artist_delimiters")
        val ARTIST_WORD_DELIMITERS = stringPreferencesKey("artist_word_delimiters")
        val EXTRACT_ARTISTS_FROM_TITLE = booleanPreferencesKey("extract_artists_from_title")
        val GROUP_BY_ALBUM_ARTIST = booleanPreferencesKey("group_by_album_artist")
        val GROUP_LOCAL_ALBUMS_BY_TITLE = booleanPreferencesKey("group_local_albums_by_title")
        val LOCAL_ALBUM_GROUPING_REVISION = longPreferencesKey("local_album_grouping_revision")
        val APPLIED_LOCAL_ALBUM_GROUPING_VERSION =
            stringPreferencesKey("applied_local_album_grouping_version")
        val ARTIST_ALBUMS_COLLAPSED_BY_DEFAULT =
                booleanPreferencesKey("artist_albums_collapsed_by_default")
        val ARTIST_SETTINGS_RESCAN_REQUIRED =
                booleanPreferencesKey("artist_settings_rescan_required")

        val EQUALIZER_ENABLED = booleanPreferencesKey("equalizer_enabled")
        val EQUALIZER_PRESET = stringPreferencesKey("equalizer_preset")
        val EQUALIZER_CUSTOM_BANDS = stringPreferencesKey("equalizer_custom_bands")
        val BASS_BOOST_STRENGTH = intPreferencesKey("bass_boost_strength")
        val VIRTUALIZER_STRENGTH = intPreferencesKey("virtualizer_strength")
        val BASS_BOOST_ENABLED = booleanPreferencesKey("bass_boost_enabled")
        val VIRTUALIZER_ENABLED = booleanPreferencesKey("virtualizer_enabled")
        val LOUDNESS_ENHANCER_ENABLED = booleanPreferencesKey("loudness_enhancer_enabled")
        val LOUDNESS_ENHANCER_STRENGTH = intPreferencesKey("loudness_enhancer_strength")

        val BASS_BOOST_DISMISSED = booleanPreferencesKey("bass_boost_dismissed")
        val VIRTUALIZER_DISMISSED = booleanPreferencesKey("virtualizer_dismissed")
        val LOUDNESS_DISMISSED = booleanPreferencesKey("loudness_dismissed")
        val BACKUP_INFO_DISMISSED = booleanPreferencesKey("backup_info_dismissed")

        val VIEW_MODE = stringPreferencesKey("equalizer_view_mode")

        val CUSTOM_PRESETS = stringPreferencesKey("custom_presets_json")
        val PINNED_PRESETS = stringPreferencesKey("pinned_presets_json")

        val LAST_SYNC_TIMESTAMP = longPreferencesKey("last_sync_timestamp")
        val DIRECTORY_RULES_VERSION = intPreferencesKey("directory_rules_version")
        val LAST_APPLIED_DIRECTORY_RULES_VERSION =
            intPreferencesKey("last_applied_directory_rules_version")
        val METADATA_CHARSET_REPAIR_VERSION = intPreferencesKey("metadata_charset_repair_version")
        val EMBEDDED_TAG_SCAN_VERSION = intPreferencesKey("embedded_tag_scan_version")

        val LYRICS_SYNC_OFFSETS = stringPreferencesKey("lyrics_sync_offsets_json")

        val LYRICS_SOURCE_PREFERENCE = stringPreferencesKey("lyrics_source_preference")
        val AUTO_SCAN_LRC_FILES = booleanPreferencesKey("auto_scan_lrc_files")
        val EXTERNAL_LYRICS_ENABLED = booleanPreferencesKey("external_lyrics_enabled")
        val EXTERNAL_ARTIST_IMAGES_ENABLED = booleanPreferencesKey("external_artist_images_enabled")

        val ALBUM_ART_QUALITY = stringPreferencesKey("album_art_quality")
        val ALBUM_ART_CACHE_LIMIT_MB = intPreferencesKey("album_art_cache_limit_mb")
        val USE_FOLDER_ALBUM_ART = booleanPreferencesKey("use_folder_album_art")
        val FOLDER_ALBUM_ART_CACHE_STATE = booleanPreferencesKey("folder_album_art_cache_state")
        val TAP_BACKGROUND_CLOSES_PLAYER = booleanPreferencesKey("tap_background_closes_player")
        val MINI_PLAYER_SWIPE_TO_SKIP = booleanPreferencesKey("mini_player_swipe_to_skip")
        val AUTOPLAY_ON_SKIP = booleanPreferencesKey("autoplay_on_skip")
        val PREVIOUS_BUTTON_BEHAVIOR = stringPreferencesKey("previous_button_behavior")
        val SWIPE_TO_QUEUE_ACTION = stringPreferencesKey("swipe_to_queue_action")
        val SONG_TAP_ACTION = stringPreferencesKey("song_tap_action")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val ADVANCED_PERFORMANCE_DIAGNOSTICS_ENABLED =
            booleanPreferencesKey("advanced_performance_diagnostics_enabled")
        val ADVANCED_PERFORMANCE_DIAGNOSTICS_STARTED_AT =
            longPreferencesKey("advanced_performance_diagnostics_started_at_epoch_ms")
        val ADVANCED_PERFORMANCE_DIAGNOSTICS_EXPIRES_AT =
            longPreferencesKey("advanced_performance_diagnostics_expires_at_epoch_ms")
        val IMMERSIVE_LYRICS_ENABLED = booleanPreferencesKey("immersive_lyrics_enabled")
        val IMMERSIVE_LYRICS_TIMEOUT = longPreferencesKey("immersive_lyrics_timeout")
        val NOW_PLAYING_MINI_LYRICS_ENABLED = booleanPreferencesKey("now_playing_mini_lyrics_enabled")
        val USE_ANIMATED_LYRICS = booleanPreferencesKey("use_animated_lyrics")
        val ANIMATED_LYRICS_BLUR_ENABLED = booleanPreferencesKey("animated_lyrics_blur_enabled")
        val ANIMATED_LYRICS_BLUR_STRENGTH = androidx.datastore.preferences.core.floatPreferencesKey("animated_lyrics_blur_strength")
        val PLAYER_BACKGROUND_BLUR_ENABLED = booleanPreferencesKey("player_background_blur_enabled")
        val PLAYER_BACKGROUND_BLUR_RADIUS = androidx.datastore.preferences.core.floatPreferencesKey("player_background_blur_radius")
        val NOW_PLAYING_LAYOUT = stringPreferencesKey("now_playing_layout")
        val FULLSCREEN_PLAYER_ENABLED = booleanPreferencesKey("fullscreen_player_enabled")
        val LYRICS_SHEET_BACKDROP_BLUR_ENABLED = booleanPreferencesKey("lyrics_sheet_backdrop_blur_enabled")
        val APP_OVERLAY_BLUR_ENABLED = booleanPreferencesKey("app_overlay_blur_enabled")
        val HIGH_REFRESH_RATE_ENABLED = booleanPreferencesKey("high_refresh_rate_enabled")
        val EXPLORE_STREAM_CACHE_LIMIT_MB = intPreferencesKey("explore_stream_cache_limit_mb")
        val EXPLORE_STREAM_CACHE_AUTO_CLEAN_DAYS = intPreferencesKey("explore_stream_cache_auto_clean_days")

        val IS_GENRE_GRID_VIEW = booleanPreferencesKey("is_genre_grid_view")
        val IS_YEARS_LIST_VIEW = booleanPreferencesKey("is_years_list_view")
        val IS_YEARS_DECADE_GROUPED = booleanPreferencesKey("is_years_decade_grouped")

        val IS_ALBUMS_LIST_VIEW = booleanPreferencesKey("is_albums_list_view")
        val IS_PLAYLISTS_GRID_VIEW = booleanPreferencesKey("is_playlists_grid_view")
        val SHOW_SCROLLBAR = booleanPreferencesKey("show_scrollbar")
        val SCROLLING_TEXT_SCOPE = stringPreferencesKey("scrolling_text_scope")
        val SCROLLING_TEXT_SPEED = stringPreferencesKey("scrolling_text_speed")

        val COLLAGE_PATTERN = stringPreferencesKey("collage_pattern")
        val COLLAGE_AUTO_ROTATE = booleanPreferencesKey("collage_auto_rotate")

        val DISCOVER_ITEM_COUNT = intPreferencesKey("discover_item_count")
        val DISCOVER_REFRESH_INTERVAL_MINUTES = intPreferencesKey("discover_refresh_interval_minutes")
        val DISCOVER_AUTO_SCROLL = booleanPreferencesKey("discover_auto_scroll")
        val DISCOVER_SHOW_ALBUM_NAME = booleanPreferencesKey("discover_show_album_name")
        val DISCOVER_SHOW_ARTIST_NAME = booleanPreferencesKey("discover_show_artist_name")
        val DISCOVER_SHOW_YEAR = booleanPreferencesKey("discover_show_year")
        val DISCOVER_SHOW_PLAY_BUTTON = booleanPreferencesKey("discover_show_play_button")
        val DISCOVER_SHOW_NEXT_BUTTON = booleanPreferencesKey("discover_show_next_button")
        val DISCOVER_SHOW_QUEUE_BUTTON = booleanPreferencesKey("discover_show_queue_button")
        val DISCOVER_SHOW_GRADIENT = booleanPreferencesKey("discover_show_gradient")
        val DISCOVER_SHOW_BOTTOM_GRADIENT = booleanPreferencesKey("discover_show_bottom_gradient")
        val DISCOVER_SHOW_TOP_GRADIENT = booleanPreferencesKey("discover_show_top_gradient")
        val DISCOVER_GRADIENT_STRENGTH = stringPreferencesKey("discover_gradient_strength")
        val DISCOVER_GRADIENT_COLOR_MODE = stringPreferencesKey("discover_gradient_color_mode")
        val SHOW_HOME_PLAY_QUEUE = booleanPreferencesKey("show_home_play_queue")
        val HOME_PLAY_QUEUE_DISPLAY_MODE = stringPreferencesKey("home_play_queue_display_mode")

        val LAST_PLAYLIST_ID = stringPreferencesKey("last_playlist_id")
        val LAST_PLAYLIST_NAME = stringPreferencesKey("last_playlist_name")

        val MIN_SONG_DURATION = intPreferencesKey("min_song_duration_ms")

        val MIN_TRACKS_PER_ALBUM = intPreferencesKey("min_tracks_per_album")
        val MIN_TRACKS_PER_ARTIST = intPreferencesKey("min_tracks_per_artist")

        val REPLAYGAIN_ENABLED = booleanPreferencesKey("replaygain_enabled")
        val REPLAYGAIN_USE_ALBUM_GAIN = booleanPreferencesKey("replaygain_use_album_gain")
        val SYNCED_VIDEO_ENABLED = booleanPreferencesKey("enable_synced_video")
        val PREFERRED_VIDEO_QUALITY = intPreferencesKey("preferred_video_quality")
        val PREFERRED_VIDEO_RESIZE_MODE = stringPreferencesKey("preferred_video_resize_mode")
        val SYNCED_VIDEO_RANKING_MODE = stringPreferencesKey("synced_video_ranking_mode")
        val HIDE_STILL_ART_VIDEOS = booleanPreferencesKey("hide_still_art_videos")
        val VIDEO_CAP_30_FPS = booleanPreferencesKey("video_cap_30_fps")
        val VIDEO_ALLOW_SOFTWARE_AV1 = booleanPreferencesKey("video_allow_software_av1")
        val VIDEO_PREFERRED_CLIENT = stringPreferencesKey("video_preferred_client")
        val VIDEO_SPONSOR_BLOCK_ENABLED = booleanPreferencesKey("video_sponsor_block_enabled")
        val VIDEO_END_BEHAVIOR = stringPreferencesKey("video_end_behavior")
        val PIP_AUTO_ENTER_MODE = stringPreferencesKey("pip_auto_enter_mode")
        val PIP_SHOW_LYRICS = booleanPreferencesKey("pip_show_lyrics")
        val PIP_USE_SEEK_BUTTONS = booleanPreferencesKey("pip_use_seek_buttons")
        val ONLINE_TAG_SEARCH_ENABLED = booleanPreferencesKey("online_tag_search_enabled")
        val ONLINE_TAG_LANGUAGE_AS_GENRE = booleanPreferencesKey("online_tag_language_as_genre")

        val UPDATE_CHANNEL = stringPreferencesKey("update_channel")
        val UPDATE_AUTO_CHECK = booleanPreferencesKey("update_auto_check")
        val UPDATE_LAST_NOTIFIED_VERSION = stringPreferencesKey("update_last_notified_version")

        val EXPLORE_API_BASE_URL = stringPreferencesKey("explore_api_base_url")
        val EXPLORE_ENABLED = booleanPreferencesKey("explore_enabled")
        val EXPLORE_MIGRATED_DEFAULT_V131 = booleanPreferencesKey("explore_migrated_default_v131")
        val EXPLORE_ALLOW_MIRROR_FALLBACK = booleanPreferencesKey("explore_allow_mirror_fallback")
        val EXPLORE_STREAM_QUALITY = intPreferencesKey("explore_stream_quality")
        val EXPLORE_DOWNLOAD_QUALITY = intPreferencesKey("explore_download_quality")
        val EXPLORE_DOWNLOAD_SUBFOLDERS = booleanPreferencesKey("explore_download_subfolders")
        val EXPLORE_DOWNLOAD_LYRICS = booleanPreferencesKey("explore_download_lyrics")
        val EXPLORE_DOWNLOAD_LANGUAGE_AS_GENRE = booleanPreferencesKey("explore_download_language_as_genre")
        val EXPLORE_AUTO_PLAY_SIMILAR = booleanPreferencesKey("explore_auto_play_similar")
        val EXPLORE_DOWNLOAD_SAF_URI = stringPreferencesKey("explore_download_saf_uri")
        val EXPLORE_RECENT_SEARCHES = stringPreferencesKey("explore_recent_searches")
        val EXPLORE_SELECTED_LANGUAGES = stringPreferencesKey("explore_selected_languages")
        val EXPLORE_DEFAULT_ALL_LANGUAGES = stringPreferencesKey("explore_default_all_languages")
        val CHROMECAST_ENABLED = booleanPreferencesKey("chromecast_enabled")
        val ANDROID_AUTO_ENABLED = booleanPreferencesKey("android_auto_enabled")
        val ANDROID_AUTO_OFFLINE_ONLY = booleanPreferencesKey("android_auto_offline_only")
        val STATS_COMBINE_LOCAL_AND_STREAMED = booleanPreferencesKey("stats_combine_local_and_streamed")
        val STATS_DAILY_GOAL_MINUTES = intPreferencesKey("stats_daily_goal_minutes")
        val LYRICS_TRANSLATION_TARGET_LANG = stringPreferencesKey("lyrics_translation_target_lang")
        val LYRICS_SEARCH_STRATEGY = stringPreferencesKey("lyrics_search_strategy")
        val LYRICS_PREFER_SYNCED = booleanPreferencesKey("lyrics_prefer_synced")
        val LYRICS_ENABLED_PROVIDERS = stringPreferencesKey("lyrics_enabled_providers")
        val LYRICS_PROVIDER_ORDER = stringPreferencesKey("lyrics_provider_order")
        val LYRICS_ROMANIZATION_STYLE = stringPreferencesKey("lyrics_romanization_style")
        val LYRICS_ROMANIZED_FIRST = booleanPreferencesKey("lyrics_romanized_first")

        val MULTI_QUEUE_LRU_CAP = intPreferencesKey("multi_queue_lru_cap")
        val EXPLORE_SEARCH_TAP_BEHAVIOR = stringPreferencesKey("explore_search_tap_behavior")
        val FOLDER_PLAYLIST_LIVE_SYNC_DEFAULT = booleanPreferencesKey("folder_playlist_live_sync_default")
        val DEFAULT_QUEUE_FINISH_ACTION = stringPreferencesKey("default_queue_finish_action")
        val SHOW_HOME_RESUME_QUEUES = booleanPreferencesKey("show_home_resume_queues")
        val MULTI_QUEUE_LEGACY_MIGRATED = booleanPreferencesKey("multi_queue_legacy_migrated")
        val PER_QUEUE_PLAYBACK_SPEED_ENABLED = booleanPreferencesKey("per_queue_playback_speed_enabled")
        val QUEUES_NAVIGATION_MODE = stringPreferencesKey("queues_navigation_mode")
        val RESUME_QUEUE_TILE_ACTION = stringPreferencesKey("resume_queue_tile_action")
        val PLAY_NEXT_MODE = stringPreferencesKey("play_next_mode")
    }

    /** Null until the user picks a channel; the updater then follows the installed build. */
    val updateChannelFlow: Flow<UpdateChannel?> = dataStore.data.map { preferences ->
        UpdateChannel.fromStorageKey(preferences[PreferencesKeys.UPDATE_CHANNEL])
    }

    suspend fun setUpdateChannel(channel: UpdateChannel) {
        dataStore.edit { preferences -> preferences[PreferencesKeys.UPDATE_CHANNEL] = channel.storageKey }
    }

    /** Null until the user toggles it; the default depends on the installed channel. */
    val updateAutoCheckFlow: Flow<Boolean?> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.UPDATE_AUTO_CHECK]
    }

    suspend fun setUpdateAutoCheck(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[PreferencesKeys.UPDATE_AUTO_CHECK] = enabled }
    }

    suspend fun getLastNotifiedUpdateVersion(): String? =
        dataStore.data.first()[PreferencesKeys.UPDATE_LAST_NOTIFIED_VERSION]

    suspend fun setLastNotifiedUpdateVersion(version: String) {
        dataStore.edit { preferences -> preferences[PreferencesKeys.UPDATE_LAST_NOTIFIED_VERSION] = version }
    }

    val appRebrandDialogShownFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.APP_REBRAND_DIALOG_SHOWN] ?: false
            }

    suspend fun setAppRebrandDialogShown(wasShown: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.APP_REBRAND_DIALOG_SHOWN] = wasShown
        }
    }

    /** The year whose seasonal Home recap card the user dismissed, or 0 when none was. */
    val recapHomeCardDismissedYearFlow: Flow<Int> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.RECAP_HOME_CARD_DISMISSED_YEAR] ?: 0
            }.distinctUntilChanged()

    suspend fun setRecapHomeCardDismissedYear(year: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.RECAP_HOME_CARD_DISMISSED_YEAR] = year
        }
    }

    val isCrossfadeEnabledFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.IS_CROSSFADE_ENABLED] ?: false
            }

    suspend fun setCrossfadeEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.IS_CROSSFADE_ENABLED] = enabled
        }
    }

    val smartCrossfadeEnabledFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.SMART_CROSSFADE_ENABLED] ?: false
            }

    suspend fun setSmartCrossfadeEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.SMART_CROSSFADE_ENABLED] = enabled
        }
    }

    val audioOutputModeFlow: Flow<AudioOutputMode> =
        dataStore.data.map { preferences ->
            AudioOutputMode.fromStorageKey(
                value = preferences[PreferencesKeys.AUDIO_OUTPUT_MODE],
                legacyHiFiEnabled = preferences[PreferencesKeys.HI_FI_MODE_ENABLED] ?: false
            )
        }.distinctUntilChanged()

    suspend fun setAudioOutputMode(mode: AudioOutputMode) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.AUDIO_OUTPUT_MODE] = mode.storageKey
            preferences.remove(PreferencesKeys.HI_FI_MODE_ENABLED)
        }
    }

    val backupInfoDismissedFlow: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.BACKUP_INFO_DISMISSED] ?: false
    }

    suspend fun setBackupInfoDismissed(dismissed: Boolean) {
        dataStore.edit { preferences -> preferences[PreferencesKeys.BACKUP_INFO_DISMISSED] = dismissed }
    }

    enum class EqualizerViewMode {
        SLIDERS, GRAPH, HYBRID
    }

    val crossfadeDurationFlow: Flow<Int> =
            dataStore.data.map { preferences ->
                (preferences[PreferencesKeys.CROSSFADE_DURATION] ?: 2000).coerceIn(1000, 12000)
            }

    suspend fun setCrossfadeDuration(duration: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.CROSSFADE_DURATION] = duration.coerceIn(1000, 12000)
        }
    }

    val playPauseFadeDurationMsFlow: Flow<Int> =
            dataStore.data.map { preferences ->
                sanitizePlayPauseFadeDurationMs(
                    preferences[PreferencesKeys.PLAY_PAUSE_FADE_DURATION]
                        ?: DEFAULT_PLAY_PAUSE_FADE_DURATION_MS
                )
            }.distinctUntilChanged()

    suspend fun setPlayPauseFadeDurationMs(durationMs: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.PLAY_PAUSE_FADE_DURATION] =
                sanitizePlayPauseFadeDurationMs(durationMs)
        }
    }

    /**
     * Normalized to hundredths on read and write, so legacy noisy values such as 0.74999994f,
     * NaN or backup imports outside the range come back as a clean, supported speed.
     */
    val playbackSpeedFlow: Flow<Float> =
            dataStore.data.map { preferences ->
                PlaybackSpeedUtils.normalize(
                    preferences[PreferencesKeys.PLAYBACK_SPEED] ?: PlaybackSpeedUtils.DEFAULT_SPEED
                )
            }.distinctUntilChanged()

    suspend fun setPlaybackSpeed(speed: Float) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.PLAYBACK_SPEED] = PlaybackSpeedUtils.normalize(speed)
        }
    }

    val customGenresFlow: Flow<Set<String>> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.CUSTOM_GENRES] ?: emptySet()
        }

    val customGenreIconsFlow: Flow<Map<String, Int>> =
        dataStore.data.map { preferences ->
            val jsonString = preferences[PreferencesKeys.CUSTOM_GENRE_ICONS]
            if (jsonString != null) {
                try {
                    json.decodeFromString<Map<String, Int>>(jsonString)
                } catch (e: Exception) {
                    emptyMap()
                }
            } else {
                emptyMap()
            }
        }

    suspend fun addCustomGenre(genre: String, iconResId: Int? = null) {
        dataStore.edit { preferences ->
            val currentGenres = preferences[PreferencesKeys.CUSTOM_GENRES] ?: emptySet()
            preferences[PreferencesKeys.CUSTOM_GENRES] = currentGenres + genre

            if (iconResId != null) {
                val currentIconsJson = preferences[PreferencesKeys.CUSTOM_GENRE_ICONS]
                val currentIcons = if (currentIconsJson != null) {
                    try {
                        json.decodeFromString<Map<String, Int>>(currentIconsJson)
                    } catch (e: Exception) {
                        emptyMap()
                    }
                } else {
                    emptyMap()
                }

                val newIcons = currentIcons.toMutableMap()
                newIcons[genre] = iconResId
                preferences[PreferencesKeys.CUSTOM_GENRE_ICONS] = json.encodeToString(newIcons)
            }
        }
    }
    val repeatModeFlow: Flow<Int> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.REPEAT_MODE] ?: Player.REPEAT_MODE_OFF
            }

    suspend fun setRepeatMode(@Player.RepeatMode mode: Int) {
        dataStore.edit { preferences -> preferences[PreferencesKeys.REPEAT_MODE] = mode }
    }

    val isShuffleOnFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.IS_SHUFFLE_ON] ?: false
            }

    suspend fun setShuffleOn(on: Boolean) {
        dataStore.edit { preferences -> preferences[PreferencesKeys.IS_SHUFFLE_ON] = on }
    }

    val persistentShuffleEnabledFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.PERSISTENT_SHUFFLE_ENABLED] ?: false
            }

    suspend fun setPersistentShuffleEnabled(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[PreferencesKeys.PERSISTENT_SHUFFLE_ENABLED] = enabled }
    }

    val playbackQueueSnapshotFlow: Flow<PlaybackQueueSnapshot?> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.PLAYBACK_QUEUE_SNAPSHOT]?.let { raw ->
                    runCatching { json.decodeFromString<PlaybackQueueSnapshot>(raw) }.getOrNull()
                }
            }

    suspend fun getPlaybackQueueSnapshotOnce(): PlaybackQueueSnapshot? {
        return playbackQueueSnapshotFlow.first()
    }

    suspend fun setPlaybackQueueSnapshot(snapshot: PlaybackQueueSnapshot?) {
        dataStore.edit { preferences ->
            if (snapshot == null || snapshot.items.isEmpty()) {
                preferences.remove(PreferencesKeys.PLAYBACK_QUEUE_SNAPSHOT)
            } else {
                preferences[PreferencesKeys.PLAYBACK_QUEUE_SNAPSHOT] = json.encodeToString(snapshot)
            }
        }
    }

    val artistDelimitersFlow: Flow<List<String>> =
            dataStore.data.map { preferences ->
                val stored = preferences[PreferencesKeys.ARTIST_DELIMITERS]
                if (stored != null) {
                    try {
                        json.decodeFromString<List<String>>(stored)
                    } catch (e: Exception) {
                        DEFAULT_ARTIST_DELIMITERS
                    }
                } else {
                    DEFAULT_ARTIST_DELIMITERS
                }
            }

    suspend fun setArtistDelimiters(delimiters: List<String>) {
        if (delimiters.isEmpty()) {
            return
        }

        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ARTIST_DELIMITERS] = json.encodeToString(delimiters)
            preferences[PreferencesKeys.ARTIST_SETTINGS_RESCAN_REQUIRED] = true
        }
    }

    suspend fun resetArtistDelimitersToDefault() {
        setArtistDelimiters(DEFAULT_ARTIST_DELIMITERS)
    }

    val artistWordDelimitersFlow: Flow<List<String>> =
        dataStore.data.map { preferences ->
            val stored = preferences[PreferencesKeys.ARTIST_WORD_DELIMITERS]
            if (stored != null) {
                try {
                    json.decodeFromString<List<String>>(stored)
                } catch (e: Exception) {
                    DEFAULT_ARTIST_WORD_DELIMITERS
                }
            } else {
                DEFAULT_ARTIST_WORD_DELIMITERS
            }
        }

    suspend fun setArtistWordDelimiters(delimiters: List<String>) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ARTIST_WORD_DELIMITERS] = json.encodeToString(delimiters)
            preferences[PreferencesKeys.ARTIST_SETTINGS_RESCAN_REQUIRED] = true
        }
    }

    suspend fun resetArtistWordDelimitersToDefault() {
        setArtistWordDelimiters(DEFAULT_ARTIST_WORD_DELIMITERS)
    }

    val extractArtistsFromTitleFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.EXTRACT_ARTISTS_FROM_TITLE] ?: true
        }

    suspend fun setExtractArtistsFromTitle(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.EXTRACT_ARTISTS_FROM_TITLE] = enabled
            preferences[PreferencesKeys.ARTIST_SETTINGS_RESCAN_REQUIRED] = true
        }
    }

    val groupByAlbumArtistFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.GROUP_BY_ALBUM_ARTIST] ?: false
            }

    suspend fun setGroupByAlbumArtist(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.GROUP_BY_ALBUM_ARTIST] = enabled
            preferences[PreferencesKeys.ARTIST_SETTINGS_RESCAN_REQUIRED] = true
        }
    }

    /** Display-only: the artist page reads it when it opens, so no rescan is needed. */
    val artistAlbumsCollapsedByDefaultFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.ARTIST_ALBUMS_COLLAPSED_BY_DEFAULT] ?: false
            }.distinctUntilChanged()

    suspend fun setArtistAlbumsCollapsedByDefault(collapsed: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ARTIST_ALBUMS_COLLAPSED_BY_DEFAULT] = collapsed
        }
    }

    val artistSettingsRescanRequiredFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.ARTIST_SETTINGS_RESCAN_REQUIRED] ?: false
            }

    suspend fun clearArtistSettingsRescanRequired() {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ARTIST_SETTINGS_RESCAN_REQUIRED] = false
        }
    }

    val lastSyncTimestampFlow: Flow<Long> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.LAST_SYNC_TIMESTAMP] ?: 0L
            }

    val directoryRulesVersionFlow: Flow<Int> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.DIRECTORY_RULES_VERSION] ?: 0
            }

    val lastAppliedDirectoryRulesVersionFlow: Flow<Int> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.LAST_APPLIED_DIRECTORY_RULES_VERSION] ?: 0
            }

    suspend fun getLastSyncTimestamp(): Long {
        return lastSyncTimestampFlow.first()
    }

    suspend fun getDirectoryRulesVersion(): Int {
        return directoryRulesVersionFlow.first()
    }

    suspend fun getLastAppliedDirectoryRulesVersion(): Int {
        return lastAppliedDirectoryRulesVersionFlow.first()
    }

    /**
     * Version of the metadata text repair the stored library was synced with. Bumping
     * `SyncWorker.CURRENT_METADATA_CHARSET_REPAIR_VERSION` makes the next sync re-check every
     * song once.
     */
    suspend fun getMetadataCharsetRepairVersion(): Int =
        dataStore.data.first()[PreferencesKeys.METADATA_CHARSET_REPAIR_VERSION] ?: 0

    suspend fun setMetadataCharsetRepairVersion(version: Int) {
        dataStore.edit { it[PreferencesKeys.METADATA_CHARSET_REPAIR_VERSION] = version }
    }

    suspend fun getEmbeddedTagScanVersion(): Int =
        dataStore.data.first()[PreferencesKeys.EMBEDDED_TAG_SCAN_VERSION] ?: 0

    suspend fun setEmbeddedTagScanVersion(version: Int) {
        dataStore.edit { it[PreferencesKeys.EMBEDDED_TAG_SCAN_VERSION] = version }
    }

    suspend fun setLastSyncTimestamp(timestamp: Long) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_SYNC_TIMESTAMP] = timestamp
        }
    }

    suspend fun markDirectoryRulesVersionApplied(version: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_APPLIED_DIRECTORY_RULES_VERSION] = version
        }
    }

    /**
     * Lyrics sync offset per song in milliseconds.
     * Stored as a JSON map: { "songId": offsetMs, ... }
     * Positive values = lyrics appear later (use when lyrics are ahead of audio)
     * Negative values = lyrics appear earlier (use when lyrics are behind audio)
     */
    private val lyricsSyncOffsetsFlow: Flow<Map<String, Int>> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.LYRICS_SYNC_OFFSETS]?.let { jsonString ->
                    try {
                        json.decodeFromString<Map<String, Int>>(jsonString)
                    } catch (e: Exception) {
                        emptyMap()
                    }
                } ?: emptyMap()
            }

    fun getLyricsSyncOffsetFlow(songId: String): Flow<Int> {
        return lyricsSyncOffsetsFlow.map { offsets -> offsets[songId] ?: 0 }
    }

    suspend fun getLyricsSyncOffset(songId: String): Int {
        return getLyricsSyncOffsetFlow(songId).first()
    }

    suspend fun setLyricsSyncOffset(songId: String, offsetMs: Int) {
        dataStore.edit { preferences ->
            val currentOffsets = preferences[PreferencesKeys.LYRICS_SYNC_OFFSETS]?.let { jsonString ->
                try {
                    json.decodeFromString<Map<String, Int>>(jsonString).toMutableMap()
                } catch (e: Exception) {
                    mutableMapOf()
                }
            } ?: mutableMapOf()

            if (offsetMs == 0) {
                currentOffsets.remove(songId)
            } else {
                currentOffsets[songId] = offsetMs
            }

            preferences[PreferencesKeys.LYRICS_SYNC_OFFSETS] = json.encodeToString(currentOffsets)
        }
    }

    val lyricsSourcePreferenceFlow: Flow<LyricsSourcePreference> =
            dataStore.data.map { preferences ->
                LyricsSourcePreference.fromName(preferences[PreferencesKeys.LYRICS_SOURCE_PREFERENCE])
            }

    suspend fun setLyricsSourcePreference(preference: LyricsSourcePreference) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LYRICS_SOURCE_PREFERENCE] = preference.name
        }
    }

    val externalLyricsEnabledFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.EXTERNAL_LYRICS_ENABLED] ?: true
            }.distinctUntilChanged()

    suspend fun setExternalLyricsEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.EXTERNAL_LYRICS_ENABLED] = enabled
            if (!enabled && preferences[PreferencesKeys.LYRICS_SOURCE_PREFERENCE] == LyricsSourcePreference.API_FIRST.name) {
                preferences[PreferencesKeys.LYRICS_SOURCE_PREFERENCE] = LyricsSourcePreference.EMBEDDED_FIRST.name
            }
        }
    }

    val externalArtistImagesEnabledFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.EXTERNAL_ARTIST_IMAGES_ENABLED] ?: true
            }.distinctUntilChanged()

    suspend fun setExternalArtistImagesEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.EXTERNAL_ARTIST_IMAGES_ENABLED] = enabled
        }
    }

    val autoScanLrcFilesFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.AUTO_SCAN_LRC_FILES] ?: false
            }

    suspend fun setAutoScanLrcFiles(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.AUTO_SCAN_LRC_FILES] = enabled
        }
    }

    val immersiveLyricsEnabledFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.IMMERSIVE_LYRICS_ENABLED] ?: false
            }

    val immersiveLyricsTimeoutFlow: Flow<Long> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.IMMERSIVE_LYRICS_TIMEOUT] ?: 4000L
            }

    suspend fun setImmersiveLyricsEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.IMMERSIVE_LYRICS_ENABLED] = enabled
        }
    }

    suspend fun setImmersiveLyricsTimeout(timeout: Long) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.IMMERSIVE_LYRICS_TIMEOUT] = timeout
        }
    }

    val globalTransitionSettingsFlow: Flow<TransitionSettings> =
            dataStore.data.map { preferences ->
                val duration = (preferences[PreferencesKeys.CROSSFADE_DURATION] ?: 2000).coerceIn(1000, 12000)
                val settings =
                        preferences[PreferencesKeys.GLOBAL_TRANSITION_SETTINGS]?.let { jsonString ->
                            try {
                                json.decodeFromString<TransitionSettings>(jsonString)
                            } catch (e: Exception) {
                                TransitionSettings()
                            }
                        }
                                ?: TransitionSettings()

                settings.copy(durationMs = duration)
            }

    suspend fun saveGlobalTransitionSettings(settings: TransitionSettings) {
        dataStore.edit { preferences ->
            val jsonString = json.encodeToString(settings)
            preferences[PreferencesKeys.GLOBAL_TRANSITION_SETTINGS] = jsonString
        }
    }

    val dailyMixSongIdsFlow: Flow<List<String>> =
            dataStore.data.map { preferences ->
                val jsonString = preferences[PreferencesKeys.DAILY_MIX_SONG_IDS]
                if (jsonString != null) {
                    try {
                        json.decodeFromString<List<String>>(jsonString)
                    } catch (e: Exception) {
                        emptyList()
                    }
                } else {
                    emptyList()
                }
            }

    suspend fun saveDailyMixSongIds(songIds: List<String>) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.DAILY_MIX_SONG_IDS] = json.encodeToString(songIds)
        }
    }

    val yourMixSongIdsFlow: Flow<List<String>> =
            dataStore.data.map { preferences ->
                val jsonString = preferences[PreferencesKeys.YOUR_MIX_SONG_IDS]
                if (jsonString != null) {
                    try {
                        json.decodeFromString<List<String>>(jsonString)
                    } catch (e: Exception) {
                        emptyList()
                    }
                } else {
                    emptyList()
                }
            }

    suspend fun saveYourMixSongIds(songIds: List<String>) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.YOUR_MIX_SONG_IDS] = json.encodeToString(songIds)
        }
    }

    val isGenreGridViewFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.IS_GENRE_GRID_VIEW] ?: true
        }

    suspend fun setGenreGridView(isGrid: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.IS_GENRE_GRID_VIEW] = isGrid
        }
    }

    val isAlbumsListViewFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.IS_ALBUMS_LIST_VIEW] ?: false
        }

    suspend fun setAlbumsListView(isList: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.IS_ALBUMS_LIST_VIEW] = isList
        }
    }

    /** Grid layout for the Playlists tab and the Folders tab's playlist view. */
    val isPlaylistsGridViewFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.IS_PLAYLISTS_GRID_VIEW] ?: false
        }

    suspend fun setPlaylistsGridView(isGrid: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.IS_PLAYLISTS_GRID_VIEW] = isGrid
        }
    }

    val showScrollbarFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.SHOW_SCROLLBAR] ?: true
        }

    suspend fun setShowScrollbar(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.SHOW_SCROLLBAR] = enabled
        }
    }

    val lastDailyMixUpdateFlow: Flow<Long> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.LAST_DAILY_MIX_UPDATE] ?: 0L
            }

    suspend fun saveLastDailyMixUpdateTimestamp(timestamp: Long) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_DAILY_MIX_UPDATE] = timestamp
        }
    }

    /** When the user last replaced the Daily Mix (e.g. with a Smart Mix), or 0 if never. */
    val dailyMixReplacedAtFlow: Flow<Long> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.DAILY_MIX_REPLACED_AT] ?: 0L
            }

    suspend fun saveDailyMixReplacedAt(timestamp: Long) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.DAILY_MIX_REPLACED_AT] = timestamp
        }
    }

    /** Minimum song duration in milliseconds. Default 10000ms (10 seconds). */
    val minSongDurationFlow: Flow<Int> =
        dataStore.data.map { preferences ->
            (preferences[PreferencesKeys.MIN_SONG_DURATION] ?: 10000).coerceIn(0, 120000)
        }

    suspend fun setMinSongDuration(durationMs: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.MIN_SONG_DURATION] = durationMs.coerceIn(0, 120000)
        }
    }

    suspend fun getMinSongDuration(): Int {
        return minSongDurationFlow.first()
    }

    val minTracksPerAlbumFlow: Flow<Int> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.MIN_TRACKS_PER_ALBUM] ?: 1
        }.distinctUntilChanged()

    suspend fun setMinTracksPerAlbum(minTracks: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.MIN_TRACKS_PER_ALBUM] = minTracks
        }
    }

    val groupLocalAlbumsByTitleFlow: Flow<Boolean> = dataStore.data.map {
        it[PreferencesKeys.GROUP_LOCAL_ALBUMS_BY_TITLE] ?: false
    }.distinctUntilChanged()

    suspend fun setGroupLocalAlbumsByTitle(enabled: Boolean) {
        dataStore.edit { preferences ->
            if (enabled == (preferences[PreferencesKeys.GROUP_LOCAL_ALBUMS_BY_TITLE] ?: false)) {
                return@edit
            }
            preferences[PreferencesKeys.GROUP_LOCAL_ALBUMS_BY_TITLE] = enabled
            preferences[PreferencesKeys.LOCAL_ALBUM_GROUPING_REVISION] =
                (preferences[PreferencesKeys.LOCAL_ALBUM_GROUPING_REVISION] ?: 0L) + 1L
        }
    }

    internal suspend fun getLocalAlbumGroupingSettings(): LocalAlbumGroupingSettings =
        dataStore.data.first().let { preferences ->
            val byTitle = preferences[PreferencesKeys.GROUP_LOCAL_ALBUMS_BY_TITLE] ?: false
            val revision = preferences[PreferencesKeys.LOCAL_ALBUM_GROUPING_REVISION] ?: 0L
            val indexVersion = "$byTitle:$revision"
            LocalAlbumGroupingSettings(
                byTitle = byTitle,
                indexVersion = indexVersion,
                requiresReindex = indexVersion !=
                    (preferences[PreferencesKeys.APPLIED_LOCAL_ALBUM_GROUPING_VERSION] ?: "false:0")
            )
        }

    internal suspend fun markLocalAlbumGroupingApplied(indexVersion: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.APPLIED_LOCAL_ALBUM_GROUPING_VERSION] = indexVersion
        }
    }

    val minTracksPerArtistFlow: Flow<Int> =
        dataStore.data.map { preferences ->
            (preferences[PreferencesKeys.MIN_TRACKS_PER_ARTIST] ?: 1).coerceIn(1, 5)
        }.distinctUntilChanged()

    suspend fun setMinTracksPerArtist(minTracks: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.MIN_TRACKS_PER_ARTIST] = minTracks.coerceIn(1, 5)
        }
    }

    val replayGainEnabledFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.REPLAYGAIN_ENABLED] ?: false
        }

    val replayGainUseAlbumGainFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.REPLAYGAIN_USE_ALBUM_GAIN] ?: false
        }

    suspend fun setReplayGainEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.REPLAYGAIN_ENABLED] = enabled
        }
    }

    suspend fun setReplayGainUseAlbumGain(useAlbumGain: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.REPLAYGAIN_USE_ALBUM_GAIN] = useAlbumGain
        }
    }

    val syncedVideoEnabledFlow: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.SYNCED_VIDEO_ENABLED] ?: true
    }

    suspend fun setSyncedVideoEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.SYNCED_VIDEO_ENABLED] = enabled
        }
    }

    val syncedVideoRankingModeFlow: Flow<SyncedVideoRankingMode> = dataStore.data.map { preferences ->
        SyncedVideoRankingMode.fromStorageKey(preferences[PreferencesKeys.SYNCED_VIDEO_RANKING_MODE])
    }

    suspend fun setSyncedVideoRankingMode(mode: SyncedVideoRankingMode) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.SYNCED_VIDEO_RANKING_MODE] = mode.storageKey
        }
    }

    val hideStillArtVideosFlow: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.HIDE_STILL_ART_VIDEOS] ?: true
    }

    suspend fun setHideStillArtVideos(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.HIDE_STILL_ART_VIDEOS] = enabled
        }
    }

    val videoCap30FpsFlow: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.VIDEO_CAP_30_FPS] ?: false
    }

    suspend fun setVideoCap30Fps(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.VIDEO_CAP_30_FPS] = enabled
        }
    }

    val videoAllowSoftwareAv1Flow: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.VIDEO_ALLOW_SOFTWARE_AV1] ?: false
    }

    suspend fun setVideoAllowSoftwareAv1(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.VIDEO_ALLOW_SOFTWARE_AV1] = enabled
        }
    }

    val videoPreferredClientFlow: Flow<com.drliki.MusicLi.data.video.PreferredYouTubeClient> = dataStore.data.map { preferences ->
        com.drliki.MusicLi.data.video.PreferredYouTubeClient.fromStorageKey(
            preferences[PreferencesKeys.VIDEO_PREFERRED_CLIENT]
        )
    }

    suspend fun setVideoPreferredClient(client: com.drliki.MusicLi.data.video.PreferredYouTubeClient) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.VIDEO_PREFERRED_CLIENT] = client.storageKey
        }
    }

    val videoSponsorBlockEnabledFlow: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.VIDEO_SPONSOR_BLOCK_ENABLED] ?: true
    }

    suspend fun setVideoSponsorBlockEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.VIDEO_SPONSOR_BLOCK_ENABLED] = enabled
        }
    }

    val videoEndBehaviorFlow: Flow<com.drliki.MusicLi.data.video.VideoEndBehavior> = dataStore.data.map { preferences ->
        com.drliki.MusicLi.data.video.VideoEndBehavior.fromStorageKey(
            preferences[PreferencesKeys.VIDEO_END_BEHAVIOR]
        )
    }

    suspend fun setVideoEndBehavior(behavior: com.drliki.MusicLi.data.video.VideoEndBehavior) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.VIDEO_END_BEHAVIOR] = behavior.storageKey
        }
    }

    val pipUseSeekButtonsFlow: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.PIP_USE_SEEK_BUTTONS] ?: false
    }

    suspend fun setPipUseSeekButtons(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.PIP_USE_SEEK_BUTTONS] = enabled
        }
    }

    val onlineTagSearchEnabledFlow: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.ONLINE_TAG_SEARCH_ENABLED] ?: true
    }

    suspend fun setOnlineTagSearchEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ONLINE_TAG_SEARCH_ENABLED] = enabled
        }
    }

    val onlineTagLanguageAsGenreFlow: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.ONLINE_TAG_LANGUAGE_AS_GENRE] ?: false
    }

    suspend fun setOnlineTagLanguageAsGenre(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ONLINE_TAG_LANGUAGE_AS_GENRE] = enabled
        }
    }

    val pipAutoEnterModeFlow: Flow<PipAutoEnterMode> = dataStore.data.map { preferences ->
        PipAutoEnterMode.fromStorageKey(preferences[PreferencesKeys.PIP_AUTO_ENTER_MODE])
    }

    suspend fun setPipAutoEnterMode(mode: PipAutoEnterMode) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.PIP_AUTO_ENTER_MODE] = mode.storageKey
        }
    }

    val pipShowLyricsFlow: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.PIP_SHOW_LYRICS] ?: true
    }

    suspend fun setPipShowLyrics(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.PIP_SHOW_LYRICS] = enabled
        }
    }

    val showHomePlayQueueFlow: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.SHOW_HOME_PLAY_QUEUE] ?: true
    }

    suspend fun setShowHomePlayQueue(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.SHOW_HOME_PLAY_QUEUE] = enabled
        }
    }

    val homePlayQueueDisplayModeFlow: Flow<HomePlayQueueDisplayMode> = dataStore.data.map { preferences ->
        HomePlayQueueDisplayMode.fromStorageKey(preferences[PreferencesKeys.HOME_PLAY_QUEUE_DISPLAY_MODE])
    }

    suspend fun setHomePlayQueueDisplayMode(mode: HomePlayQueueDisplayMode) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.HOME_PLAY_QUEUE_DISPLAY_MODE] = mode.storageKey
        }
    }

    val showHomeResumeQueuesFlow: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.SHOW_HOME_RESUME_QUEUES] ?: true
    }

    suspend fun setShowHomeResumeQueues(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.SHOW_HOME_RESUME_QUEUES] = enabled
        }
    }

    val multiQueueLruCapFlow: Flow<Int> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.MULTI_QUEUE_LRU_CAP] ?: 25
    }

    suspend fun setMultiQueueLruCap(cap: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.MULTI_QUEUE_LRU_CAP] = cap
        }
    }

    val exploreSearchTapBehaviorFlow: Flow<com.drliki.MusicLi.data.model.ExploreSearchTapBehavior> =
        dataStore.data.map { preferences ->
            com.drliki.MusicLi.data.model.ExploreSearchTapBehavior.fromStorageKey(
                preferences[PreferencesKeys.EXPLORE_SEARCH_TAP_BEHAVIOR]
            )
        }

    suspend fun setExploreSearchTapBehavior(
        behavior: com.drliki.MusicLi.data.model.ExploreSearchTapBehavior
    ) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.EXPLORE_SEARCH_TAP_BEHAVIOR] = behavior.storageKey
        }
    }

    val folderPlaylistLiveSyncDefaultFlow: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.FOLDER_PLAYLIST_LIVE_SYNC_DEFAULT] ?: true
    }

    suspend fun setFolderPlaylistLiveSyncDefault(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FOLDER_PLAYLIST_LIVE_SYNC_DEFAULT] = enabled
        }
    }

    val defaultQueueFinishActionFlow: Flow<com.drliki.MusicLi.data.model.QueueFinishAction> =
        dataStore.data.map { preferences ->
            com.drliki.MusicLi.data.model.QueueFinishAction.fromStorageKey(
                preferences[PreferencesKeys.DEFAULT_QUEUE_FINISH_ACTION]
            )
        }

    suspend fun setDefaultQueueFinishAction(
        action: com.drliki.MusicLi.data.model.QueueFinishAction
    ) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.DEFAULT_QUEUE_FINISH_ACTION] = action.storageKey
        }
    }

    val multiQueueLegacyMigratedFlow: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.MULTI_QUEUE_LEGACY_MIGRATED] ?: false
    }

    suspend fun setMultiQueueLegacyMigrated(migrated: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.MULTI_QUEUE_LEGACY_MIGRATED] = migrated
        }
    }

    val perQueuePlaybackSpeedEnabledFlow: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.PER_QUEUE_PLAYBACK_SPEED_ENABLED] ?: true
    }

    suspend fun setPerQueuePlaybackSpeedEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.PER_QUEUE_PLAYBACK_SPEED_ENABLED] = enabled
        }
    }

    val queuesNavigationModeFlow: Flow<com.drliki.MusicLi.data.model.QueuesNavigationMode> =
        dataStore.data.map { preferences ->
            com.drliki.MusicLi.data.model.QueuesNavigationMode.fromStorageKey(
                preferences[PreferencesKeys.QUEUES_NAVIGATION_MODE]
            )
        }

    suspend fun setQueuesNavigationMode(
        mode: com.drliki.MusicLi.data.model.QueuesNavigationMode
    ) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.QUEUES_NAVIGATION_MODE] = mode.storageKey
        }
    }

    val resumeQueueTileActionFlow: Flow<com.drliki.MusicLi.data.model.ResumeQueueTileAction> =
        dataStore.data.map { preferences ->
            com.drliki.MusicLi.data.model.ResumeQueueTileAction.fromStorageKey(
                preferences[PreferencesKeys.RESUME_QUEUE_TILE_ACTION]
            )
        }

    suspend fun setResumeQueueTileAction(
        action: com.drliki.MusicLi.data.model.ResumeQueueTileAction
    ) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.RESUME_QUEUE_TILE_ACTION] = action.storageKey
        }
    }

    val preferredVideoQualityFlow: Flow<Int?> = dataStore.data.map { preferences ->
        val stored = preferences[PreferencesKeys.PREFERRED_VIDEO_QUALITY]
        when {
            stored == null -> 720 // Default quality is 720p
            stored <= 0 -> null // User explicitly selected Auto
            else -> stored
        }
    }

    suspend fun setPreferredVideoQuality(height: Int?) {
        dataStore.edit { preferences ->
            if (height == null || height <= 0) {
                preferences[PreferencesKeys.PREFERRED_VIDEO_QUALITY] = -1 // Explicit Auto
            } else {
                preferences[PreferencesKeys.PREFERRED_VIDEO_QUALITY] = height
            }
        }
    }

    val preferredVideoResizeModeFlow: Flow<com.drliki.MusicLi.data.video.VideoResizeMode> = dataStore.data.map { preferences ->
        com.drliki.MusicLi.data.video.VideoResizeMode.fromStorageKey(
            preferences[PreferencesKeys.PREFERRED_VIDEO_RESIZE_MODE],
        )
    }

    suspend fun setPreferredVideoResizeMode(mode: com.drliki.MusicLi.data.video.VideoResizeMode) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.PREFERRED_VIDEO_RESIZE_MODE] = mode.storageKey
        }
    }

    val exploreApiBaseUrlFlow: Flow<String> = dataStore.data.map { preferences ->
        val raw = preferences[PreferencesKeys.EXPLORE_API_BASE_URL]?.trim().orEmpty()
        normalizeExploreApiBaseUrl(raw.ifBlank { DEFAULT_EXPLORE_API_BASE_URL })
    }

    val exploreAllowMirrorFallbackFlow: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.EXPLORE_ALLOW_MIRROR_FALLBACK] ?: true
    }

    suspend fun setExploreAllowMirrorFallback(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.EXPLORE_ALLOW_MIRROR_FALLBACK] = enabled
        }
    }

    /**
     * Migrates legacy saved melotune mirror URLs back to direct JioSaavn once while leaving
     * custom user-specified mirrors untouched.
     */
    suspend fun migrateLegacyExploreUrlIfNeeded() {
        dataStore.edit { preferences ->
            if (preferences[PreferencesKeys.EXPLORE_MIGRATED_DEFAULT_V131] == true) return@edit
            val current = preferences[PreferencesKeys.EXPLORE_API_BASE_URL]?.trim().orEmpty()
            if (current.isNotBlank() &&
                normalizeExploreApiBaseUrl(current).equals(FALLBACK_EXPLORE_API_BASE_URL, ignoreCase = true)
            ) {
                preferences.remove(PreferencesKeys.EXPLORE_API_BASE_URL)
            }
            preferences[PreferencesKeys.EXPLORE_MIGRATED_DEFAULT_V131] = true
        }
    }

    suspend fun setExploreApiBaseUrl(url: String?) {
        dataStore.edit { preferences ->
            val trimmed = url?.trim().orEmpty()
            preferences[PreferencesKeys.EXPLORE_MIGRATED_DEFAULT_V131] = true
            if (trimmed.isBlank()) {
                preferences.remove(PreferencesKeys.EXPLORE_API_BASE_URL)
            } else {
                preferences[PreferencesKeys.EXPLORE_API_BASE_URL] =
                    normalizeExploreApiBaseUrl(trimmed)
            }
        }
    }

    val exploreStreamQualityFlow: Flow<Int> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.EXPLORE_STREAM_QUALITY] ?: 320
    }

    suspend fun setExploreStreamQuality(kbps: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.EXPLORE_STREAM_QUALITY] = kbps
        }
    }

    val exploreRecentSearchesFlow: Flow<List<String>> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.EXPLORE_RECENT_SEARCHES]
            ?.split("\n")
            ?.map(String::trim)
            ?.filter(String::isNotBlank)
            .orEmpty()
    }

    suspend fun saveExploreRecentSearches(searches: List<String>) {
        dataStore.edit { preferences ->
            val clean = searches.map(String::trim).filter(String::isNotBlank).take(10)
            if (clean.isEmpty()) {
                preferences.remove(PreferencesKeys.EXPLORE_RECENT_SEARCHES)
            } else {
                preferences[PreferencesKeys.EXPLORE_RECENT_SEARCHES] = clean.joinToString("\n")
            }
        }
    }

    val exploreSelectedLanguagesFlow: Flow<List<String>> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.EXPLORE_SELECTED_LANGUAGES]
            ?.split(",")
            ?.map { it.trim().lowercase() }
            ?.filter { it.isNotBlank() && it != "all" }
            ?.distinct()
            ?: emptyList()
    }

    suspend fun setExploreSelectedLanguages(languages: List<String>) {
        val clean = languages.map { it.trim().lowercase() }.filter { it.isNotBlank() && it != "all" }.distinct()
        dataStore.edit { preferences ->
            if (clean.isEmpty()) {
                preferences.remove(PreferencesKeys.EXPLORE_SELECTED_LANGUAGES)
            } else {
                preferences[PreferencesKeys.EXPLORE_SELECTED_LANGUAGES] = clean.joinToString(",")
            }
        }
    }

    val exploreDefaultAllLanguagesFlow: Flow<List<String>> = dataStore.data.map { preferences ->
        val raw = preferences[PreferencesKeys.EXPLORE_DEFAULT_ALL_LANGUAGES]
        val parsed = raw
            ?.split(",")
            ?.map { it.trim().lowercase() }
            ?.filter { it.isNotBlank() && it != "all" }
            ?.distinct()
            .orEmpty()
        parsed.ifEmpty { com.drliki.MusicLi.data.explore.DEFAULT_EXPLORE_ALL_LANGUAGES }
    }.distinctUntilChanged()

    suspend fun setExploreDefaultAllLanguages(languages: List<String>) {
        val clean = languages
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() && it != "all" }
            .distinct()
        dataStore.edit { preferences ->
            if (clean.isEmpty() || clean == com.drliki.MusicLi.data.explore.DEFAULT_EXPLORE_ALL_LANGUAGES) {
                preferences.remove(PreferencesKeys.EXPLORE_DEFAULT_ALL_LANGUAGES)
            } else {
                preferences[PreferencesKeys.EXPLORE_DEFAULT_ALL_LANGUAGES] = clean.joinToString(",")
            }
        }
    }

    val lyricsTranslationTargetLangFlow: Flow<String> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.LYRICS_TRANSLATION_TARGET_LANG]?.takeIf { it.isNotBlank() } ?: "auto"
    }

    suspend fun setLyricsTranslationTargetLang(langCode: String) {
        dataStore.edit { preferences ->
            val normalized = langCode.trim().ifBlank { "auto" }
            preferences[PreferencesKeys.LYRICS_TRANSLATION_TARGET_LANG] = normalized
        }
    }

    val lyricsSearchStrategyFlow: Flow<com.drliki.MusicLi.data.network.lyrics.providers.LyricsSearchStrategy> =
        dataStore.data.map { preferences ->
            com.drliki.MusicLi.data.network.lyrics.providers.LyricsSearchStrategy.fromStorage(
                preferences[PreferencesKeys.LYRICS_SEARCH_STRATEGY]
            )
        }

    suspend fun setLyricsSearchStrategy(
        strategy: com.drliki.MusicLi.data.network.lyrics.providers.LyricsSearchStrategy
    ) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LYRICS_SEARCH_STRATEGY] = strategy.storageValue
        }
    }

    val lyricsPreferSyncedFlow: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.LYRICS_PREFER_SYNCED] ?: true
    }

    suspend fun setLyricsPreferSynced(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LYRICS_PREFER_SYNCED] = enabled
        }
    }

    val enabledLyricsProvidersFlow: Flow<Set<com.drliki.MusicLi.data.network.lyrics.providers.LyricsProviderId>> =
        dataStore.data.map { preferences ->
            com.drliki.MusicLi.data.network.lyrics.providers.LyricsProviderId.parseEnabled(
                preferences[PreferencesKeys.LYRICS_ENABLED_PROVIDERS]
            )
        }

    suspend fun setEnabledLyricsProviders(
        providers: Set<com.drliki.MusicLi.data.network.lyrics.providers.LyricsProviderId>
    ) {
        if (providers.isEmpty()) return
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LYRICS_ENABLED_PROVIDERS] = providers.joinToString(",") { it.name }
        }
    }

    val lyricsProviderOrderFlow: Flow<List<com.drliki.MusicLi.data.network.lyrics.providers.LyricsProviderId>> =
        dataStore.data.map { preferences ->
            com.drliki.MusicLi.data.network.lyrics.providers.LyricsProviderId.parseOrder(
                preferences[PreferencesKeys.LYRICS_PROVIDER_ORDER]
            )
        }

    suspend fun setLyricsProviderOrder(
        order: List<com.drliki.MusicLi.data.network.lyrics.providers.LyricsProviderId>
    ) {
        val fullOrder = com.drliki.MusicLi.data.network.lyrics.providers.LyricsProviderId.parseOrder(
            order.joinToString(",") { it.name }
        )
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LYRICS_PROVIDER_ORDER] = fullOrder.joinToString(",") { it.name }
        }
    }

    val lyricsRomanizationStyleFlow: Flow<com.drliki.MusicLi.utils.romanize.RomanizationStyle> =
        dataStore.data.map { preferences ->
            com.drliki.MusicLi.utils.romanize.RomanizationStyle.fromStorage(
                preferences[PreferencesKeys.LYRICS_ROMANIZATION_STYLE]
            )
        }

    suspend fun setLyricsRomanizationStyle(
        style: com.drliki.MusicLi.utils.romanize.RomanizationStyle
    ) {
        com.drliki.MusicLi.utils.MultiLangRomanizer.preferredIndicStyle = style
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LYRICS_ROMANIZATION_STYLE] = style.storageValue
        }
    }

    val lyricsRomanizedFirstFlow: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.LYRICS_ROMANIZED_FIRST] ?: false
    }

    suspend fun setLyricsRomanizedFirst(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LYRICS_ROMANIZED_FIRST] = enabled
        }
    }

    val exploreDownloadQualityFlow: Flow<Int> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.EXPLORE_DOWNLOAD_QUALITY] ?: 320
    }

    suspend fun setExploreDownloadQuality(kbps: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.EXPLORE_DOWNLOAD_QUALITY] = kbps
        }
    }

    val exploreDownloadSubfoldersFlow: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.EXPLORE_DOWNLOAD_SUBFOLDERS] ?: true
    }

    suspend fun setExploreDownloadSubfolders(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.EXPLORE_DOWNLOAD_SUBFOLDERS] = enabled
        }
    }

    val exploreDownloadLyricsFlow: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.EXPLORE_DOWNLOAD_LYRICS] ?: true
    }

    suspend fun setExploreDownloadLyrics(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.EXPLORE_DOWNLOAD_LYRICS] = enabled
        }
    }

    val exploreEnabledFlow: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.EXPLORE_ENABLED] ?: true
    }.distinctUntilChanged()

    suspend fun setExploreEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.EXPLORE_ENABLED] = enabled
        }
    }

    val exploreDownloadLanguageAsGenreFlow: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.EXPLORE_DOWNLOAD_LANGUAGE_AS_GENRE] ?: true
    }.distinctUntilChanged()

    suspend fun setExploreDownloadLanguageAsGenre(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.EXPLORE_DOWNLOAD_LANGUAGE_AS_GENRE] = enabled
        }
    }

    val exploreAutoPlaySimilarFlow: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.EXPLORE_AUTO_PLAY_SIMILAR] ?: true
    }.distinctUntilChanged()

    suspend fun setExploreAutoPlaySimilar(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.EXPLORE_AUTO_PLAY_SIMILAR] = enabled
        }
    }

    val chromecastEnabledFlow: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.CHROMECAST_ENABLED] ?: true
    }.distinctUntilChanged()

    suspend fun setChromecastEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.CHROMECAST_ENABLED] = enabled
        }
    }

    val androidAutoEnabledFlow: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.ANDROID_AUTO_ENABLED] ?: true
    }.distinctUntilChanged()

    suspend fun setAndroidAutoEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ANDROID_AUTO_ENABLED] = enabled
        }
    }

    val androidAutoOfflineOnlyFlow: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.ANDROID_AUTO_OFFLINE_ONLY] ?: false
    }.distinctUntilChanged()

    suspend fun setAndroidAutoOfflineOnly(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ANDROID_AUTO_OFFLINE_ONLY] = enabled
        }
    }

    val statsCombineLocalAndStreamedFlow: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.STATS_COMBINE_LOCAL_AND_STREAMED] ?: false
    }.distinctUntilChanged()

    suspend fun setStatsCombineLocalAndStreamed(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.STATS_COMBINE_LOCAL_AND_STREAMED] = enabled
        }
    }

    val statsDailyGoalMinutesFlow: Flow<Int> = dataStore.data.map { preferences ->
        (preferences[PreferencesKeys.STATS_DAILY_GOAL_MINUTES] ?: 30).coerceIn(0, 600)
    }.distinctUntilChanged()

    suspend fun setStatsDailyGoalMinutes(minutes: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.STATS_DAILY_GOAL_MINUTES] = minutes.coerceIn(0, 600)
        }
    }

    val exploreDownloadSafUriFlow: Flow<String?> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.EXPLORE_DOWNLOAD_SAF_URI]?.takeIf { it.isNotBlank() }
    }

    suspend fun setExploreDownloadSafUri(uriString: String?) {
        dataStore.edit { preferences ->
            if (uriString.isNullOrBlank()) {
                preferences.remove(PreferencesKeys.EXPLORE_DOWNLOAD_SAF_URI)
            } else {
                preferences[PreferencesKeys.EXPLORE_DOWNLOAD_SAF_URI] = uriString
            }
        }
    }

    val allowedDirectoriesFlow: Flow<Set<String>> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.ALLOWED_DIRECTORIES] ?: emptySet()
            }.distinctUntilChanged()

    val blockedDirectoriesFlow: Flow<Set<String>> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.BLOCKED_DIRECTORIES] ?: emptySet()
            }.distinctUntilChanged()

    val initialSetupDoneFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.INITIAL_SETUP_DONE] ?: false
            }

    val keepPlayingInBackgroundFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.KEEP_PLAYING_IN_BACKGROUND] ?: true
            }

    val keepScreenAwakeWhilePlayingFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.KEEP_SCREEN_AWAKE_WHILE_PLAYING] ?: false
            }.distinctUntilChanged()

    val resumeOnHeadsetReconnectFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.RESUME_ON_HEADSET_RECONNECT] ?: false
            }

    val bluetoothAutoPlayFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.BLUETOOTH_AUTOPLAY] ?: false
            }.distinctUntilChanged()

    val bluetoothAutoPlaySourceFlow: Flow<String> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.BLUETOOTH_AUTOPLAY_SOURCE]?.takeIf { it.isNotBlank() }
                    ?: BluetoothAutoPlaySource.LAST_QUEUE
            }.distinctUntilChanged()

    val qsTilePlaySourceFlow: Flow<String> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.QS_TILE_PLAY_SOURCE]?.takeIf { it.isNotBlank() }
                    ?: BluetoothAutoPlaySource.LAST_QUEUE
            }.distinctUntilChanged()

    val showQueueHistoryFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.SHOW_QUEUE_HISTORY] ?: false
            }

    suspend fun setShowQueueHistory(show: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.SHOW_QUEUE_HISTORY] = show
        }
    }

    val showPlayerFileInfoFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.FULL_PLAYER_SHOW_FILE_INFO] ?: true
            }

    suspend fun setShowPlayerFileInfo(show: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FULL_PLAYER_SHOW_FILE_INFO] = show
        }
    }

    val fullPlayerLoadingTweaksFlow: Flow<FullPlayerLoadingTweaks> = dataStore.data
        .map { preferences ->
            val delayAlbum = preferences[PreferencesKeys.FULL_PLAYER_DELAY_ALBUM] ?: true
            val delayMetadata = preferences[PreferencesKeys.FULL_PLAYER_DELAY_METADATA] ?: true
            val delayProgress = preferences[PreferencesKeys.FULL_PLAYER_DELAY_PROGRESS] ?: true
            val delayControls = preferences[PreferencesKeys.FULL_PLAYER_DELAY_CONTROLS] ?: true

            val delayAll = delayAlbum && delayMetadata && delayProgress && delayControls

            FullPlayerLoadingTweaks(
                delayAll = delayAll,
                delayAlbumCarousel = delayAlbum,
                delaySongMetadata = delayMetadata,
                delayProgressBar = delayProgress,
                delayControls = delayControls,
                showPlaceholders = preferences[PreferencesKeys.FULL_PLAYER_PLACEHOLDERS] ?: true,
                transparentPlaceholders = preferences[PreferencesKeys.FULL_PLAYER_PLACEHOLDER_TRANSPARENT] ?: false,
                applyPlaceholdersOnClose = preferences[PreferencesKeys.FULL_PLAYER_PLACEHOLDERS_ON_CLOSE] ?: false,
                switchOnDragRelease = preferences[PreferencesKeys.FULL_PLAYER_SWITCH_ON_DRAG_RELEASE] ?: true,
                contentAppearThresholdPercent = preferences[PreferencesKeys.FULL_PLAYER_DELAY_THRESHOLD] ?: 98,
                contentCloseThresholdPercent = preferences[PreferencesKeys.FULL_PLAYER_CLOSE_THRESHOLD] ?: 0
            )
        }

    val favoriteSongIdsFlow: Flow<Set<String>> =
            dataStore.data
                    .map { preferences ->
                preferences[PreferencesKeys.FAVORITE_SONG_IDS] ?: emptySet()
            }

    val playlistSongOrderModesFlow: Flow<Map<String, String>> =
            dataStore.data.map { preferences ->
                val serializedModes = preferences[PreferencesKeys.PLAYLIST_SONG_ORDER_MODES]
                if (serializedModes.isNullOrBlank()) {
                    emptyMap()
                } else {
                    runCatching { json.decodeFromString<Map<String, String>>(serializedModes) }
                            .getOrDefault(emptyMap())
                }
            }

    val legacyUserPlaylistsFlow: Flow<List<Playlist>> =
            dataStore.data.map { preferences ->
                val jsonString = preferences[PreferencesKeys.USER_PLAYLISTS]
                if (jsonString != null) {
                    runCatching { json.decodeFromString<List<Playlist>>(jsonString) }
                        .getOrDefault(emptyList())
                } else {
                    emptyList()
                }
            }

    suspend fun getLegacyUserPlaylistsOnce(): List<Playlist> = legacyUserPlaylistsFlow.first()

    suspend fun clearLegacyUserPlaylists() {
        dataStore.edit { preferences ->
            preferences.remove(PreferencesKeys.USER_PLAYLISTS)
        }
    }

    suspend fun setPlaylistSongOrderMode(playlistId: String, modeValue: String) {
        dataStore.edit { preferences ->
            val existingModes =
                    preferences[PreferencesKeys.PLAYLIST_SONG_ORDER_MODES]?.let { raw ->
                        runCatching { json.decodeFromString<Map<String, String>>(raw) }
                                .getOrDefault(emptyMap())
                    }
                            ?: emptyMap()

            val updated = existingModes.toMutableMap()
            updated[playlistId] = modeValue

            preferences[PreferencesKeys.PLAYLIST_SONG_ORDER_MODES] = json.encodeToString(updated)
        }
    }

    suspend fun setPlaylistSongOrderModes(modes: Map<String, String>) {
        dataStore.edit { preferences ->
            if (modes.isEmpty()) {
                preferences.remove(PreferencesKeys.PLAYLIST_SONG_ORDER_MODES)
            } else {
                preferences[PreferencesKeys.PLAYLIST_SONG_ORDER_MODES] = json.encodeToString(modes)
            }
        }
    }

    suspend fun clearPlaylistSongOrderMode(playlistId: String) {
        dataStore.edit { preferences ->
            val existingModes =
                    preferences[PreferencesKeys.PLAYLIST_SONG_ORDER_MODES]?.let { raw ->
                        runCatching { json.decodeFromString<Map<String, String>>(raw) }
                                .getOrDefault(emptyMap())
                    }
                            ?: emptyMap()

            if (!existingModes.containsKey(playlistId)) return@edit

            val updated = existingModes.toMutableMap()
            updated.remove(playlistId)

            preferences[PreferencesKeys.PLAYLIST_SONG_ORDER_MODES] = json.encodeToString(updated)
        }
    }

    suspend fun updateAllowedDirectories(allowedPaths: Set<String>) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ALLOWED_DIRECTORIES] = allowedPaths
            preferences[PreferencesKeys.LAST_SYNC_TIMESTAMP] = 0L
            val currentVersion = preferences[PreferencesKeys.DIRECTORY_RULES_VERSION] ?: 0
            preferences[PreferencesKeys.DIRECTORY_RULES_VERSION] =
                if (currentVersion == Int.MAX_VALUE) 0 else currentVersion + 1
        }
    }

    suspend fun updateDirectorySelections(allowedPaths: Set<String>, blockedPaths: Set<String>) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ALLOWED_DIRECTORIES] = allowedPaths
            preferences[PreferencesKeys.BLOCKED_DIRECTORIES] = blockedPaths
            preferences[PreferencesKeys.LAST_SYNC_TIMESTAMP] = 0L
            val currentVersion = preferences[PreferencesKeys.DIRECTORY_RULES_VERSION] ?: 0
            preferences[PreferencesKeys.DIRECTORY_RULES_VERSION] =
                if (currentVersion == Int.MAX_VALUE) 0 else currentVersion + 1
        }
    }

    suspend fun toggleFavoriteSong(
            songId: String,
            removing: Boolean = false
    ) {
        dataStore.edit { preferences ->
            val currentFavorites = preferences[PreferencesKeys.FAVORITE_SONG_IDS] ?: emptySet()
            val contains = currentFavorites.contains(songId)

            if (contains) preferences[PreferencesKeys.FAVORITE_SONG_IDS] = currentFavorites - songId
            else {
                if (removing)
                        preferences[PreferencesKeys.FAVORITE_SONG_IDS] = currentFavorites - songId
                else preferences[PreferencesKeys.FAVORITE_SONG_IDS] = currentFavorites + songId
            }
        }
    }

    suspend fun setFavoriteSong(songId: String, isFavorite: Boolean) {
        dataStore.edit { preferences ->
            val currentFavorites = preferences[PreferencesKeys.FAVORITE_SONG_IDS] ?: emptySet()
            preferences[PreferencesKeys.FAVORITE_SONG_IDS] = if (isFavorite) {
                currentFavorites + songId
            } else {
                currentFavorites - songId
            }
        }
    }

    suspend fun clearFavoriteSongIds() {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FAVORITE_SONG_IDS] = emptySet()
        }
    }

    suspend fun setInitialSetupDone(isDone: Boolean) {
        dataStore.edit { preferences -> preferences[PreferencesKeys.INITIAL_SETUP_DONE] = isDone }
    }

    val songsSortOptionFlow: Flow<String> =
            dataStore.data.map { preferences ->
                SortOption.fromStorageKey(
                                preferences[PreferencesKeys.SONGS_SORT_OPTION],
                                SortOption.SONGS,
                                SortOption.SongTitleAZ
                        )
                        .storageKey
            }

    val songsSecondarySortOptionFlow: Flow<SortOption?> =
        dataStore.data.map { preferences ->
            val key = preferences[PreferencesKeys.SONGS_SECONDARY_SORT_OPTION]
            SortOption.SONG_SECONDARY.firstOrNull { it.storageKey == key }
        }.distinctUntilChanged()

    suspend fun setSongsSecondarySortOption(option: SortOption?) {
        dataStore.edit { preferences ->
            if (option == null) {
                preferences.remove(PreferencesKeys.SONGS_SECONDARY_SORT_OPTION)
            } else {
                preferences[PreferencesKeys.SONGS_SECONDARY_SORT_OPTION] = option.storageKey
            }
        }
    }

    val albumsSortOptionFlow: Flow<String> =
            dataStore.data.map { preferences ->
                SortOption.fromStorageKey(
                                preferences[PreferencesKeys.ALBUMS_SORT_OPTION],
                                SortOption.ALBUMS,
                                SortOption.AlbumTitleAZ
                        )
                        .storageKey
            }

    val artistsSortOptionFlow: Flow<String> =
            dataStore.data.map { preferences ->
                SortOption.fromStorageKey(
                                preferences[PreferencesKeys.ARTISTS_SORT_OPTION],
                                SortOption.ARTISTS,
                                SortOption.ArtistNameAZ
                        )
                        .storageKey
            }

    val playlistsSortOptionFlow: Flow<String> =
            dataStore.data.map { preferences ->
                SortOption.fromStorageKey(
                                preferences[PreferencesKeys.PLAYLISTS_SORT_OPTION],
                                SortOption.PLAYLISTS,
                                SortOption.PlaylistNameAZ
                        )
                        .storageKey
            }

    val foldersSortOptionFlow: Flow<String> =
            dataStore.data.map { preferences ->
                SortOption.fromStorageKey(
                                preferences[PreferencesKeys.FOLDERS_SORT_OPTION],
                                SortOption.FOLDERS,
                                SortOption.FolderNameAZ
                        )
                        .storageKey
            }

    val folderSongsSortOptionFlow: Flow<String> =
            dataStore.data.map { preferences ->
                resolveFolderSongsSortOption(preferences).storageKey
            }

    /**
     * Folder songs used to follow the folder sort: Name (Z-A) listed them Z-A too. Until a folder
     * songs sort is stored, that order is derived from the folder sort so updating keeps it.
     */
    private fun resolveFolderSongsSortOption(preferences: Preferences): SortOption {
        val stored = preferences[PreferencesKeys.FOLDER_SONGS_SORT_OPTION]
        if (stored != null) {
            return SortOption.fromStorageKey(
                    stored,
                    SortOption.FOLDER_SONGS,
                    SortOption.FolderSongTitleAZ
            )
        }
        val folderSort = SortOption.fromStorageKey(
                preferences[PreferencesKeys.FOLDERS_SORT_OPTION],
                SortOption.FOLDERS,
                SortOption.FolderNameAZ
        )
        return if (folderSort == SortOption.FolderNameZA) {
            SortOption.FolderSongTitleZA
        } else {
            SortOption.FolderSongTitleAZ
        }
    }

    val genresSortOptionFlow: Flow<String> =
            dataStore.data.map { preferences ->
                SortOption.fromStorageKey(
                                preferences[PreferencesKeys.GENRES_SORT_OPTION],
                                SortOption.GENRES,
                                SortOption.GenreNameAZ
                        )
                        .storageKey
            }

    val likedSongsSortOptionFlow: Flow<String> =
            dataStore.data.map { preferences ->
                SortOption.fromStorageKey(
                                preferences[PreferencesKeys.LIKED_SONGS_SORT_OPTION],
                                SortOption.LIKED,
                                SortOption.LikedSongDateLiked
                        )
                        .storageKey
            }

    suspend fun setSongsSortOption(optionKey: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.SONGS_SORT_OPTION] = optionKey
            preferences[PreferencesKeys.SONGS_SORT_OPTION_MIGRATED] = true
        }
    }

    suspend fun setAlbumsSortOption(optionKey: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ALBUMS_SORT_OPTION] = optionKey
        }
    }

    suspend fun setArtistsSortOption(optionKey: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ARTISTS_SORT_OPTION] = optionKey
        }
    }

    suspend fun setPlaylistsSortOption(optionKey: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.PLAYLISTS_SORT_OPTION] = optionKey
        }
    }

    suspend fun setFoldersSortOption(optionKey: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FOLDERS_SORT_OPTION] = optionKey
        }
    }

    suspend fun setFolderSongsSortOption(optionKey: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FOLDER_SONGS_SORT_OPTION] = optionKey
        }
    }

    suspend fun setGenresSortOption(optionKey: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.GENRES_SORT_OPTION] = optionKey
        }
    }

    suspend fun setLikedSongsSortOption(optionKey: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LIKED_SONGS_SORT_OPTION] = optionKey
        }
    }

    suspend fun ensureLibrarySortDefaults() {
        dataStore.edit { preferences ->
            val songsMigrated = preferences[PreferencesKeys.SONGS_SORT_OPTION_MIGRATED] ?: false
            val rawSongSort = preferences[PreferencesKeys.SONGS_SORT_OPTION]
            val resolvedSongSort =
                    SortOption.fromStorageKey(rawSongSort, SortOption.SONGS, SortOption.SongTitleAZ)
            val shouldForceSongDefault =
                    !songsMigrated &&
                            (rawSongSort.isNullOrBlank() ||
                                    rawSongSort == SortOption.SongTitleZA.storageKey ||
                                    rawSongSort == SortOption.SongTitleZA.displayName)

            preferences[PreferencesKeys.SONGS_SORT_OPTION] =
                    if (shouldForceSongDefault) {
                        SortOption.SongTitleAZ.storageKey
                    } else {
                        resolvedSongSort.storageKey
                    }
            if (!songsMigrated) {
                preferences[PreferencesKeys.SONGS_SORT_OPTION_MIGRATED] = true
            }

            migrateSortPreference(
                    preferences,
                    PreferencesKeys.SONGS_SORT_OPTION,
                    SortOption.SONGS,
                    SortOption.SongTitleAZ
            )
            migrateSortPreference(
                    preferences,
                    PreferencesKeys.ALBUMS_SORT_OPTION,
                    SortOption.ALBUMS,
                    SortOption.AlbumTitleAZ
            )
            migrateSortPreference(
                    preferences,
                    PreferencesKeys.ARTISTS_SORT_OPTION,
                    SortOption.ARTISTS,
                    SortOption.ArtistNameAZ
            )
            migrateSortPreference(
                    preferences,
                    PreferencesKeys.PLAYLISTS_SORT_OPTION,
                    SortOption.PLAYLISTS,
                    SortOption.PlaylistNameAZ
            )
            migrateSortPreference(
                    preferences,
                    PreferencesKeys.FOLDERS_SORT_OPTION,
                    SortOption.FOLDERS,
                    SortOption.FolderNameAZ
            )
            // Stored once, so the folder songs sort stops following a later folder sort change.
            val folderSongsSort = resolveFolderSongsSortOption(preferences).storageKey
            if (preferences[PreferencesKeys.FOLDER_SONGS_SORT_OPTION] != folderSongsSort) {
                preferences[PreferencesKeys.FOLDER_SONGS_SORT_OPTION] = folderSongsSort
            }
            migrateSortPreference(
                    preferences,
                    PreferencesKeys.LIKED_SONGS_SORT_OPTION,
                    SortOption.LIKED,
                    SortOption.LikedSongDateLiked
            )
            migrateSortPreference(
                    preferences,
                    PreferencesKeys.GENRES_SORT_OPTION,
                    SortOption.GENRES,
                    SortOption.GenreNameAZ
            )
        }
    }

    private fun migrateSortPreference(
            preferences: MutablePreferences,
            key: Preferences.Key<String>,
            allowed: Collection<SortOption>,
            fallback: SortOption
    ) {
        val resolved = SortOption.fromStorageKey(preferences[key], allowed, fallback)
        if (preferences[key] != resolved.storageKey) {
            preferences[key] = resolved.storageKey
        }
    }

    val lastLibraryTabIndexFlow: Flow<Int> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.LAST_LIBRARY_TAB_INDEX] ?: 0
            }

    suspend fun saveLastLibraryTabIndex(tabIndex: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_LIBRARY_TAB_INDEX] = tabIndex
        }
    }

    val lastStorageFilterFlow: Flow<StorageFilter> =
        dataStore.data.map { preferences ->
            when (preferences[PreferencesKeys.LAST_STORAGE_FILTER]) {
                "ONLINE"  -> StorageFilter.ONLINE
                "OFFLINE" -> StorageFilter.OFFLINE
                else      -> StorageFilter.ALL
            }
        }

    suspend fun saveLastStorageFilter(filter: StorageFilter) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_STORAGE_FILTER] = filter.name
        }
    }

    val mockGenresEnabledFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.MOCK_GENRES_ENABLED] ?: false
            }

    suspend fun setMockGenresEnabled(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[PreferencesKeys.MOCK_GENRES_ENABLED] = enabled }
    }

    companion object {
        const val DEFAULT_EXPLORE_API_BASE_URL = "https://www.jiosaavn.com/api.php"
        const val FALLBACK_EXPLORE_API_BASE_URL = "https://melotune.harshbits.com/api/"

        internal fun normalizeExploreApiBaseUrl(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isBlank()) return DEFAULT_EXPLORE_API_BASE_URL
            val withoutTrailingSlash = trimmed.trimEnd('/')
            return if (withoutTrailingSlash.endsWith(".php", ignoreCase = true)) {
                withoutTrailingSlash
            } else {
                "$withoutTrailingSlash/"
            }
        }
        /** Default character delimiters for splitting multi-artist tags */
        val DEFAULT_ARTIST_DELIMITERS = listOf("/", ";", ",", "+", "&", "•")
        /** Default word-based delimiters (matched case-insensitively with whitespace boundaries) */
        val DEFAULT_ARTIST_WORD_DELIMITERS = listOf("featuring", "feat.", "feat", "ft.", "ft", "vs.", "vs", "versus", "with", "prod.", "prod")
        const val DEFAULT_ALBUM_ART_CACHE_LIMIT_MB = 200

        /**
         * Synchronous read of the folder-cover-art opt-in.
         *
         * [com.drliki.MusicLi.utils.AlbumArtUtils] resolves artwork from a Coil fetcher
         * and a ContentProvider, both off the main thread, and it cannot proceed without knowing
         * this value: resolving under a wrong assumption persists a cache entry or a "no art"
         * marker that later reads then trust. The mirror is normally pushed in long before any
         * artwork is requested, so this only runs if a very early request wins that race.
         */
        fun readUseFolderAlbumArtBlocking(context: Context): Boolean = runBlocking {
            runCatching {
                context.applicationContext.dataStore.data.first()[PreferencesKeys.USE_FOLDER_ALBUM_ART]
            }.getOrNull() ?: false
        }
    }

    val navBarCornerRadiusFlow: Flow<Int> =
            dataStore.data.map { preferences ->
                sanitizeNavBarCornerRadius(preferences[PreferencesKeys.NAV_BAR_CORNER_RADIUS] ?: 32)
            }

    suspend fun setNavBarCornerRadius(radius: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.NAV_BAR_CORNER_RADIUS] = sanitizeNavBarCornerRadius(radius)
        }
    }

    val navBarStyleFlow: Flow<String> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.NAV_BAR_STYLE] ?: NavBarStyle.DEFAULT
            }

    suspend fun setNavBarStyle(style: String) {
        dataStore.edit { preferences -> preferences[PreferencesKeys.NAV_BAR_STYLE] = style }
    }

    val navBarCompactModeFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.NAV_BAR_COMPACT_MODE] ?: false
            }

    suspend fun setNavBarCompactMode(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.NAV_BAR_COMPACT_MODE] = enabled
        }
    }

    val libraryNavigationModeFlow: Flow<String> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.LIBRARY_NAVIGATION_MODE]
                        ?: LibraryNavigationMode.TAB_ROW
            }

    suspend fun setLibraryNavigationMode(mode: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LIBRARY_NAVIGATION_MODE] = mode
        }
    }

    val carouselStyleFlow: Flow<String> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.CAROUSEL_STYLE] ?: CarouselStyle.NO_PEEK
            }

    suspend fun setCarouselStyle(style: String) {
        dataStore.edit { preferences -> preferences[PreferencesKeys.CAROUSEL_STYLE] = style }
    }

    val launchTabFlow: Flow<String> =
            dataStore.data.map { preferences ->
                val stored = preferences[PreferencesKeys.LAUNCH_TAB] ?: LaunchTab.HOME
                if (stored == LaunchTab.SEARCH) LaunchTab.LIBRARY else stored
            }

    suspend fun setLaunchTab(tab: String) {
        dataStore.edit { preferences -> preferences[PreferencesKeys.LAUNCH_TAB] = tab }
    }

    suspend fun setKeepPlayingInBackground(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.KEEP_PLAYING_IN_BACKGROUND] = enabled
        }
    }

    suspend fun setKeepScreenAwakeWhilePlaying(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.KEEP_SCREEN_AWAKE_WHILE_PLAYING] = enabled
        }
    }

    suspend fun setBluetoothAutoPlaySource(source: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.BLUETOOTH_AUTOPLAY_SOURCE] = source
        }
    }

    suspend fun setQsTilePlaySource(source: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.QS_TILE_PLAY_SOURCE] = source
        }
    }

    suspend fun setBluetoothAutoPlay(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.BLUETOOTH_AUTOPLAY] = enabled
        }
    }

    suspend fun setResumeOnHeadsetReconnect(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.RESUME_ON_HEADSET_RECONNECT] = enabled
        }
    }

    suspend fun setDelayAllFullPlayerContent(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FULL_PLAYER_DELAY_ALL] = enabled

            preferences[PreferencesKeys.FULL_PLAYER_DELAY_ALBUM] = enabled
            preferences[PreferencesKeys.FULL_PLAYER_DELAY_METADATA] = enabled
            preferences[PreferencesKeys.FULL_PLAYER_DELAY_PROGRESS] = enabled
            preferences[PreferencesKeys.FULL_PLAYER_DELAY_CONTROLS] = enabled
        }
    }

    suspend fun setDelayAlbumCarousel(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FULL_PLAYER_DELAY_ALBUM] = enabled
        }
    }

    suspend fun setDelaySongMetadata(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FULL_PLAYER_DELAY_METADATA] = enabled
        }
    }

    suspend fun setDelayProgressBar(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FULL_PLAYER_DELAY_PROGRESS] = enabled
        }
    }

    suspend fun setDelayControls(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FULL_PLAYER_DELAY_CONTROLS] = enabled
        }
    }

    suspend fun setFullPlayerPlaceholders(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FULL_PLAYER_PLACEHOLDERS] = enabled
            if (!enabled) {
                preferences[PreferencesKeys.FULL_PLAYER_PLACEHOLDER_TRANSPARENT] = false
            }
        }
    }

    suspend fun setTransparentPlaceholders(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FULL_PLAYER_PLACEHOLDER_TRANSPARENT] = enabled
        }
    }

    suspend fun setFullPlayerPlaceholdersOnClose(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FULL_PLAYER_PLACEHOLDERS_ON_CLOSE] = enabled
        }
    }

    suspend fun setFullPlayerSwitchOnDragRelease(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FULL_PLAYER_SWITCH_ON_DRAG_RELEASE] = enabled
        }
    }

    suspend fun setFullPlayerAppearThreshold(thresholdPercent: Int) {
        val coercedValue = thresholdPercent.coerceIn(0, 100)
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FULL_PLAYER_DELAY_THRESHOLD] = coercedValue
        }
    }

    suspend fun setFullPlayerCloseThreshold(thresholdPercent: Int) {
        val coercedValue = thresholdPercent.coerceIn(0, 100)
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FULL_PLAYER_CLOSE_THRESHOLD] = coercedValue
        }
    }

    suspend fun clearDeprecatedPlayerSheetPreference() {
        dataStore.edit { preferences ->
            preferences.remove(PreferencesKeys.USE_PLAYER_SHEET_V2)
        }
    }

    val useAnimatedLyricsFlow: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.USE_ANIMATED_LYRICS] ?: false
        }

    suspend fun setUseAnimatedLyrics(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.USE_ANIMATED_LYRICS] = enabled
        }
    }

    val nowPlayingMiniLyricsEnabledFlow: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.NOW_PLAYING_MINI_LYRICS_ENABLED] ?: true
        }

    suspend fun setNowPlayingMiniLyricsEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.NOW_PLAYING_MINI_LYRICS_ENABLED] = enabled
        }
    }

    val animatedLyricsBlurEnabledFlow: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.ANIMATED_LYRICS_BLUR_ENABLED] ?: true
        }

    suspend fun setAnimatedLyricsBlurEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ANIMATED_LYRICS_BLUR_ENABLED] = enabled
        }
    }

    val animatedLyricsBlurStrengthFlow: Flow<Float> = dataStore.data
        .map { preferences ->
            (preferences[PreferencesKeys.ANIMATED_LYRICS_BLUR_STRENGTH] ?: 2.0f).coerceIn(0.1f, 2.0f)
        }

    suspend fun setAnimatedLyricsBlurStrength(strength: Float) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ANIMATED_LYRICS_BLUR_STRENGTH] = strength
        }
    }

    val playerBackgroundBlurEnabledFlow: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.PLAYER_BACKGROUND_BLUR_ENABLED] ?: false
        }

    suspend fun setPlayerBackgroundBlurEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.PLAYER_BACKGROUND_BLUR_ENABLED] = enabled
        }
    }

    val playerBackgroundBlurRadiusFlow: Flow<Float> = dataStore.data
        .map { preferences ->
            (preferences[PreferencesKeys.PLAYER_BACKGROUND_BLUR_RADIUS] ?: 28f).coerceIn(8f, 48f)
        }

    suspend fun setPlayerBackgroundBlurRadius(radiusDp: Float) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.PLAYER_BACKGROUND_BLUR_RADIUS] = radiusDp.coerceIn(8f, 48f)
        }
    }

    val nowPlayingLayoutFlow: Flow<NowPlayingLayout> = dataStore.data.map { preferences ->
        NowPlayingLayout.fromStorageKey(preferences[PreferencesKeys.NOW_PLAYING_LAYOUT])
    }

    suspend fun setNowPlayingLayout(layout: NowPlayingLayout) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.NOW_PLAYING_LAYOUT] = layout.storageKey
        }
    }

    val fullscreenPlayerEnabledFlow: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.FULLSCREEN_PLAYER_ENABLED] ?: false
    }

    suspend fun setFullscreenPlayerEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FULLSCREEN_PLAYER_ENABLED] = enabled
        }
    }

    val lyricsSheetBackdropBlurEnabledFlow: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.LYRICS_SHEET_BACKDROP_BLUR_ENABLED] ?: true
        }

    suspend fun setLyricsSheetBackdropBlurEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LYRICS_SHEET_BACKDROP_BLUR_ENABLED] = enabled
        }
    }

    val appOverlayBlurEnabledFlow: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.APP_OVERLAY_BLUR_ENABLED] ?: false
        }

    suspend fun setAppOverlayBlurEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.APP_OVERLAY_BLUR_ENABLED] = enabled
        }
    }

    val highRefreshRateEnabledFlow: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.HIGH_REFRESH_RATE_ENABLED] ?: false
        }

    suspend fun setHighRefreshRateEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.HIGH_REFRESH_RATE_ENABLED] = enabled
        }
    }

    val exploreStreamCacheLimitMbFlow: Flow<Int> = dataStore.data
        .map { preferences ->
            (preferences[PreferencesKeys.EXPLORE_STREAM_CACHE_LIMIT_MB] ?: 250).coerceAtLeast(0)
        }

    suspend fun setExploreStreamCacheLimitMb(limitMb: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.EXPLORE_STREAM_CACHE_LIMIT_MB] = limitMb.coerceAtLeast(0)
        }
    }

    val exploreStreamCacheAutoCleanDaysFlow: Flow<Int> = dataStore.data
        .map { preferences ->
            (preferences[PreferencesKeys.EXPLORE_STREAM_CACHE_AUTO_CLEAN_DAYS] ?: 14).coerceAtLeast(0)
        }

    suspend fun setExploreStreamCacheAutoCleanDays(days: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.EXPLORE_STREAM_CACHE_AUTO_CLEAN_DAYS] = days.coerceAtLeast(0)
        }
    }

    val lyricsFontSizeFlow: Flow<Float> = dataStore.data
        .map { preferences ->
            sanitizeLyricsFontSize(preferences[LYRICS_FONT_SIZE_SP_KEY] ?: DEFAULT_LYRICS_FONT_SIZE_SP)
        }
        .distinctUntilChanged()

    suspend fun setLyricsFontSize(fontSizeSp: Float) {
        dataStore.edit { preferences ->
            preferences[LYRICS_FONT_SIZE_SP_KEY] = sanitizeLyricsFontSize(fontSizeSp)
        }
    }

    val lyricsWordHighlightStyleFlow: Flow<LyricsWordHighlightStyle> = dataStore.data
        .map { preferences ->
            LyricsWordHighlightStyle.fromStorage(preferences[LYRICS_WORD_HIGHLIGHT_STYLE_KEY])
        }
        .distinctUntilChanged()

    suspend fun setLyricsWordHighlightStyle(style: LyricsWordHighlightStyle) {
        dataStore.edit { preferences ->
            preferences[LYRICS_WORD_HIGHLIGHT_STYLE_KEY] = style.storageValue
        }
    }

    val lyricsDuetLayoutEnabledFlow: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[LYRICS_DUET_LAYOUT_KEY] ?: DEFAULT_LYRICS_DUET_LAYOUT_ENABLED
        }
        .distinctUntilChanged()

    suspend fun setLyricsDuetLayoutEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[LYRICS_DUET_LAYOUT_KEY] = enabled
        }
    }

    val showLyricsBackgroundVocalsFlow: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[SHOW_LYRICS_BACKGROUND_VOCALS_KEY] ?: DEFAULT_SHOW_LYRICS_BACKGROUND_VOCALS
        }
        .distinctUntilChanged()

    suspend fun setShowLyricsBackgroundVocals(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[SHOW_LYRICS_BACKGROUND_VOCALS_KEY] = enabled
        }
    }

    val libraryTabsOrderFlow: Flow<String?> = dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.LIBRARY_TABS_ORDER]
        }

    suspend fun saveLibraryTabsOrder(order: String) {
        dataStore.edit { preferences -> preferences[PreferencesKeys.LIBRARY_TABS_ORDER] = order }
    }

    suspend fun resetLibraryTabsOrder() {
        dataStore.edit { preferences -> preferences.remove(PreferencesKeys.LIBRARY_TABS_ORDER) }
    }

    /**
     * One-shot backfill of the Folders tab for orders saved before it existed.
     *
     * The stored order doubles as the list of *visible* tabs, so this must never run more
     * than once: re-adding FOLDERS on every launch would undo a user who deliberately hid
     * that tab.
     */
    suspend fun migrateTabOrder() {
        dataStore.edit { preferences ->
            if (preferences[PreferencesKeys.LIBRARY_TABS_FOLDERS_MIGRATED] == true) return@edit
            preferences[PreferencesKeys.LIBRARY_TABS_FOLDERS_MIGRATED] = true

            val orderJson = preferences[PreferencesKeys.LIBRARY_TABS_ORDER] ?: return@edit
            val order = runCatching {
                json.decodeFromString<MutableList<String>>(orderJson)
            }.getOrNull() ?: return@edit // Abort on malformed data; don't overwrite user data.

            if ("FOLDERS" !in order) {
                val insertAfter = order.indexOf("LIKED").takeIf { it != -1 } ?: order.lastIndex
                order.add(insertAfter + 1, "FOLDERS")
                preferences[PreferencesKeys.LIBRARY_TABS_ORDER] = json.encodeToString(order)
            }
        }
    }

    /**
     * One-shot backfill of the Genres tab, appended last, for orders saved before it existed.
     *
     * Like [migrateTabOrder] it runs once, so a user who later hides Genres keeps it hidden.
     * Appending keeps every existing tab at its index, which the remembered last tab relies on.
     */
    suspend fun migrateGenresTab() {
        dataStore.edit { preferences ->
            if (preferences[PreferencesKeys.LIBRARY_TABS_GENRES_MIGRATED] == true) return@edit
            preferences[PreferencesKeys.LIBRARY_TABS_GENRES_MIGRATED] = true

            val orderJson = preferences[PreferencesKeys.LIBRARY_TABS_ORDER] ?: return@edit
            val order = runCatching {
                json.decodeFromString<MutableList<String>>(orderJson)
            }.getOrNull() ?: return@edit // Abort on malformed data; don't overwrite user data.

            if (order.isNotEmpty() && "GENRES" !in order) {
                order.add("GENRES")
                preferences[PreferencesKeys.LIBRARY_TABS_ORDER] = json.encodeToString(order)
            }
        }
    }

    /**
     * One-shot backfill of the Years tab, placed beside Genres/Albums when not yet migrated.
     */
    suspend fun migrateYearsTab() {
        dataStore.edit { preferences ->
            if (preferences[PreferencesKeys.LIBRARY_TABS_YEARS_MIGRATED] == true) return@edit
            preferences[PreferencesKeys.LIBRARY_TABS_YEARS_MIGRATED] = true

            val orderJson = preferences[PreferencesKeys.LIBRARY_TABS_ORDER] ?: return@edit
            val order = runCatching {
                json.decodeFromString<MutableList<String>>(orderJson)
            }.getOrNull() ?: return@edit

            if (order.isNotEmpty() && "YEARS" !in order) {
                val genresIdx = order.indexOf("GENRES")
                if (genresIdx != -1) {
                    order.add(genresIdx + 1, "YEARS")
                } else {
                    order.add("YEARS")
                }
                preferences[PreferencesKeys.LIBRARY_TABS_ORDER] = json.encodeToString(order)
            }
        }
    }

    val isFolderFilterActiveFlow: Flow<Boolean> =
            dataStore.data.map { preferences ->
                preferences[PreferencesKeys.IS_FOLDER_FILTER_ACTIVE] ?: false
            }

    suspend fun setFolderFilterActive(isActive: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.IS_FOLDER_FILTER_ACTIVE] = isActive
        }
    }

    val isFoldersPlaylistViewFlow: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.IS_FOLDERS_PLAYLIST_VIEW] ?: false
        }

    val hideLocalMediaFlow: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.HIDE_LOCAL_MEDIA] ?: false
        }.distinctUntilChanged()

    val foldersSourceFlow: Flow<FolderSource> = dataStore.data
        .map { preferences ->
            FolderSource.fromStorageKey(preferences[PreferencesKeys.FOLDERS_SOURCE])
        }

    val navidromeSelectedMusicFolderIdsFlow: Flow<Set<String>> = dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.NAVIDROME_SELECTED_MUSIC_FOLDER_IDS].orEmpty()
        }
        .distinctUntilChanged()

    val jellyfinSelectedLibraryIdsFlow: Flow<Set<String>> = dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.JELLYFIN_SELECTED_LIBRARY_IDS].orEmpty()
        }
        .distinctUntilChanged()

    val jellyfinSyncFavoritesFlow: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.JELLYFIN_SYNC_FAVORITES] ?: false
        }
        .distinctUntilChanged()

    val folderBackGestureNavigationFlow: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.FOLDER_BACK_GESTURE_NAVIGATION] ?: true
        }

    val useSmoothCornersFlow: Flow<Boolean> = dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.USE_SMOOTH_CORNERS] ?: false
        }

    suspend fun setUseSmoothCorners(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.USE_SMOOTH_CORNERS] = enabled
        }
    }

    suspend fun setFoldersPlaylistView(isPlaylistView: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.IS_FOLDERS_PLAYLIST_VIEW] = isPlaylistView
        }
    }

    suspend fun setHideLocalMedia(hide: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.HIDE_LOCAL_MEDIA] = hide
        }
    }

    suspend fun setFoldersSource(source: FolderSource) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FOLDERS_SOURCE] = source.storageKey
        }
    }

    suspend fun setNavidromeSelectedMusicFolderIds(folderIds: Set<String>) {
        dataStore.edit { preferences ->
            if (folderIds.isEmpty()) {
                preferences.remove(PreferencesKeys.NAVIDROME_SELECTED_MUSIC_FOLDER_IDS)
            } else {
                preferences[PreferencesKeys.NAVIDROME_SELECTED_MUSIC_FOLDER_IDS] = folderIds
            }
        }
    }

    suspend fun clearNavidromeSelectedMusicFolderIds() {
        dataStore.edit { preferences ->
            preferences.remove(PreferencesKeys.NAVIDROME_SELECTED_MUSIC_FOLDER_IDS)
        }
    }

    suspend fun setJellyfinSelectedLibraryIds(libraryIds: Set<String>) {
        dataStore.edit { preferences ->
            if (libraryIds.isEmpty()) {
                preferences.remove(PreferencesKeys.JELLYFIN_SELECTED_LIBRARY_IDS)
            } else {
                preferences[PreferencesKeys.JELLYFIN_SELECTED_LIBRARY_IDS] = libraryIds
            }
        }
    }

    suspend fun clearJellyfinSelectedLibraryIds() {
        dataStore.edit { preferences ->
            preferences.remove(PreferencesKeys.JELLYFIN_SELECTED_LIBRARY_IDS)
        }
    }

    suspend fun setJellyfinSyncFavorites(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.JELLYFIN_SYNC_FAVORITES] = enabled
        }
    }

    suspend fun clearJellyfinSyncFavorites() {
        dataStore.edit { preferences ->
            preferences.remove(PreferencesKeys.JELLYFIN_SYNC_FAVORITES)
        }
    }

    suspend fun setFolderBackGestureNavigation(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FOLDER_BACK_GESTURE_NAVIGATION] = enabled
        }
    }

    /**
     * Album art quality for player view.
     * Controls the maximum resolution for album artwork displayed in the full player.
     * Thumbnails in lists always use low resolution (256px) for optimal performance.
     */
    val albumArtQualityFlow: Flow<AlbumArtQuality> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.ALBUM_ART_QUALITY]
                ?.let {
                    try { AlbumArtQuality.valueOf(it) }
                    catch (e: Exception) { AlbumArtQuality.HIGH }
                }
                ?: AlbumArtQuality.HIGH
        }

    suspend fun setAlbumArtQuality(quality: AlbumArtQuality) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ALBUM_ART_QUALITY] = quality.name
        }
    }

    val albumArtCacheLimitMbFlow: Flow<Int> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.ALBUM_ART_CACHE_LIMIT_MB] ?: DEFAULT_ALBUM_ART_CACHE_LIMIT_MB
        }

    suspend fun setAlbumArtCacheLimitMb(limitMb: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ALBUM_ART_CACHE_LIMIT_MB] = limitMb.coerceIn(50, 1500)
        }
    }

    /**
     * Whether a cover image sitting next to the audio file (cover.jpg, folder.jpg, …) should be
     * used as album art in preference to embedded artwork. Off by default: folder images are only
     * trusted when the user explicitly opts in, because generic directories can hold unrelated
     * pictures. See [com.drliki.MusicLi.utils.AlbumArtUtils.findExternalAlbumArtFile].
     */
    val useFolderAlbumArtFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.USE_FOLDER_ALBUM_ART] ?: false
        }.distinctUntilChanged()

    suspend fun setUseFolderAlbumArt(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.USE_FOLDER_ALBUM_ART] = enabled
        }
    }

    /**
     * The effective folder-cover state the artwork cache was last built under, or null if it has
     * never been recorded.
     *
     * Persisted because the cache it describes is: covers live in `filesDir` and outlive the
     * process, so an in-memory flag could not tell whether entries were produced with or without
     * folder access. Effective means the preference *and* the image permission — losing the
     * permission silently changes what gets cached just as much as switching the setting off.
     */
    val folderAlbumArtCacheStateFlow: Flow<Boolean?> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.FOLDER_ALBUM_ART_CACHE_STATE]
        }

    suspend fun setFolderAlbumArtCacheState(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FOLDER_ALBUM_ART_CACHE_STATE] = enabled
        }
    }

    /**
     * Whether tapping the background area of the player sheet closes it.
     * Default is false to avoid accidental dismissals while interacting with the full player.
     */
    val tapBackgroundClosesPlayerFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.TAP_BACKGROUND_CLOSES_PLAYER] ?: false
        }

    suspend fun setTapBackgroundClosesPlayer(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.TAP_BACKGROUND_CLOSES_PLAYER] = enabled
        }
    }

    /**
     * Whether horizontal swipes on the mini player change track, moving dismissal to a downward
     * swipe. Off by default, where short swipes change track and long swipes dismiss.
     */
    val miniPlayerSwipeToSkipFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.MINI_PLAYER_SWIPE_TO_SKIP] ?: false
        }

    suspend fun setMiniPlayerSwipeToSkip(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.MINI_PLAYER_SWIPE_TO_SKIP] = enabled
        }
    }

    /**
     * Whether skipping to another song from the app's own controls while paused starts
     * playback. On by default.
     */
    val autoplayOnSkipFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.AUTOPLAY_ON_SKIP] ?: true
        }.distinctUntilChanged()

    suspend fun setAutoplayOnSkip(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.AUTOPLAY_ON_SKIP] = enabled
        }
    }

    /**
     * What previous does partway through a song. Applies to the app's own controls and to the
     * session (notification, lock screen, headset keys, Android Auto, widget). Restarts by default.
     */
    val previousButtonBehaviorFlow: Flow<PreviousButtonBehavior> =
        dataStore.data.map { preferences ->
            PreviousButtonBehavior.fromStorageKey(preferences[PreferencesKeys.PREVIOUS_BUTTON_BEHAVIOR])
        }.distinctUntilChanged()

    suspend fun setPreviousButtonBehavior(behavior: PreviousButtonBehavior) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.PREVIOUS_BUTTON_BEHAVIOR] = behavior.storageKey
        }
    }

    val swipeToQueueActionFlow: Flow<SwipeToQueueAction> =
        dataStore.data.map { preferences ->
            SwipeToQueueAction.fromStorageKey(preferences[PreferencesKeys.SWIPE_TO_QUEUE_ACTION])
        }.distinctUntilChanged()

    suspend fun setSwipeToQueueAction(action: SwipeToQueueAction) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.SWIPE_TO_QUEUE_ACTION] = action.storageKey
        }
    }

    val songTapActionFlow: Flow<SongTapAction> =
        dataStore.data.map { preferences ->
            SongTapAction.fromStorageKey(preferences[PreferencesKeys.SONG_TAP_ACTION])
        }.distinctUntilChanged()

    suspend fun setSongTapAction(action: SongTapAction) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.SONG_TAP_ACTION] = action.storageKey
        }
    }

    val hapticsEnabledFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.HAPTICS_ENABLED] ?: true
        }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.HAPTICS_ENABLED] = enabled
        }
    }

    val advancedPerformanceDiagnosticsSettingsFlow: Flow<AdvancedPerformanceDiagnosticsSettings> =
        dataStore.data.map { preferences ->
            AdvancedPerformanceDiagnosticsSettings(
                enabled = preferences[PreferencesKeys.ADVANCED_PERFORMANCE_DIAGNOSTICS_ENABLED] ?: false,
                sessionStartedEpochMs =
                    preferences[PreferencesKeys.ADVANCED_PERFORMANCE_DIAGNOSTICS_STARTED_AT],
                expiresAtEpochMs =
                    preferences[PreferencesKeys.ADVANCED_PERFORMANCE_DIAGNOSTICS_EXPIRES_AT]
            )
        }.distinctUntilChanged()

    suspend fun setAdvancedPerformanceDiagnosticsEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            if (enabled) {
                val now = System.currentTimeMillis()
                preferences[PreferencesKeys.ADVANCED_PERFORMANCE_DIAGNOSTICS_ENABLED] = true
                preferences[PreferencesKeys.ADVANCED_PERFORMANCE_DIAGNOSTICS_STARTED_AT] = now
                preferences[PreferencesKeys.ADVANCED_PERFORMANCE_DIAGNOSTICS_EXPIRES_AT] =
                    now + AdvancedPerformanceDiagnostics.DEFAULT_SESSION_DURATION_MS
            } else {
                preferences[PreferencesKeys.ADVANCED_PERFORMANCE_DIAGNOSTICS_ENABLED] = false
                preferences.remove(PreferencesKeys.ADVANCED_PERFORMANCE_DIAGNOSTICS_STARTED_AT)
                preferences.remove(PreferencesKeys.ADVANCED_PERFORMANCE_DIAGNOSTICS_EXPIRES_AT)
            }
        }
    }

    suspend fun disableExpiredAdvancedPerformanceDiagnostics(nowEpochMs: Long = System.currentTimeMillis()) {
        dataStore.edit { preferences ->
            val enabled = preferences[PreferencesKeys.ADVANCED_PERFORMANCE_DIAGNOSTICS_ENABLED] ?: false
            val expiresAt = preferences[PreferencesKeys.ADVANCED_PERFORMANCE_DIAGNOSTICS_EXPIRES_AT]
            if (enabled && (expiresAt == null || nowEpochMs >= expiresAt)) {
                preferences[PreferencesKeys.ADVANCED_PERFORMANCE_DIAGNOSTICS_ENABLED] = false
                preferences.remove(PreferencesKeys.ADVANCED_PERFORMANCE_DIAGNOSTICS_STARTED_AT)
                preferences.remove(PreferencesKeys.ADVANCED_PERFORMANCE_DIAGNOSTICS_EXPIRES_AT)
            }
        }
    }

    suspend fun clearPreferencesByKeys(keyNames: Set<String>) {
        if (keyNames.isEmpty()) return
        dataStore.edit { preferences ->
            preferences.asMap().keys
                .filter { key -> key.name in keyNames && key.name !in backupExcludedKeyNames }
                .forEach { key ->
                    @Suppress("UNCHECKED_CAST")
                    preferences.remove(key as Preferences.Key<Any>)
                }
        }
    }

    suspend fun clearPreferencesExceptKeys(excludedKeyNames: Set<String>) {
        val protectedKeyNames = excludedKeyNames + backupExcludedKeyNames
        dataStore.edit { preferences ->
            preferences.asMap().keys
                .filterNot { key -> key.name in protectedKeyNames }
                .forEach { key ->
                    @Suppress("UNCHECKED_CAST")
                    preferences.remove(key as Preferences.Key<Any>)
                }
        }
    }

    suspend fun exportPreferencesForBackup(): List<PreferenceBackupEntry> {
        val snapshot = dataStore.data.first().asMap()
        return snapshot.mapNotNull { (key, value) ->
            val keyName = key.name
            if (keyName in backupExcludedKeyNames) {
                return@mapNotNull null
            }
            when (value) {
                is String -> PreferenceBackupEntry(
                    key = keyName,
                    type = "string",
                    stringValue = value
                )
                is Int -> PreferenceBackupEntry(
                    key = keyName,
                    type = "int",
                    intValue = value
                )
                is Long -> PreferenceBackupEntry(
                    key = keyName,
                    type = "long",
                    longValue = value
                )
                is Boolean -> PreferenceBackupEntry(
                    key = keyName,
                    type = "boolean",
                    booleanValue = value
                )
                is Float -> PreferenceBackupEntry(
                    key = keyName,
                    type = "float",
                    floatValue = value
                )
                is Double -> PreferenceBackupEntry(
                    key = keyName,
                    type = "double",
                    doubleValue = value
                )
                is Set<*> -> {
                    val stringSet = value.filterIsInstance<String>().toSet()
                    PreferenceBackupEntry(
                        key = keyName,
                        type = "string_set",
                        stringSetValue = stringSet
                    )
                }
                else -> null
            }
        }
    }

    suspend fun importPreferencesFromBackup(
        entries: List<PreferenceBackupEntry>,
        clearExisting: Boolean = true
    ) {
        dataStore.edit { preferences ->
            if (clearExisting) {
                preferences.asMap().keys
                    .filterNot { key -> key.name in backupExcludedKeyNames }
                    .forEach { key ->
                        @Suppress("UNCHECKED_CAST")
                        preferences.remove(key as Preferences.Key<Any>)
                    }
            }

            entries.forEach { entry ->
                if (entry.key in backupExcludedKeyNames) {
                    return@forEach
                }
                when (entry.type) {
                    "string" -> {
                        val value = entry.stringValue ?: return@forEach
                        preferences[stringPreferencesKey(entry.key)] = value
                    }
                    "int" -> {
                        val value = entry.intValue
                            ?: entry.doubleValue?.toInt()
                            ?: entry.longValue?.toInt()
                            ?: return@forEach
                        preferences[intPreferencesKey(entry.key)] = value
                    }
                    "long" -> {
                        val value = entry.longValue
                            ?: entry.doubleValue?.toLong()
                            ?: entry.intValue?.toLong()
                            ?: return@forEach
                        preferences[longPreferencesKey(entry.key)] = value
                    }
                    "boolean" -> {
                        val value = entry.booleanValue ?: return@forEach
                        preferences[booleanPreferencesKey(entry.key)] = value
                    }
                    "float" -> {
                        val value = entry.floatValue
                            ?: entry.doubleValue?.toFloat()
                            ?: return@forEach
                        preferences[androidx.datastore.preferences.core.floatPreferencesKey(entry.key)] = value
                    }
                    "double" -> {
                        val value = entry.doubleValue
                            ?: entry.floatValue?.toDouble()
                            ?: return@forEach
                        preferences[androidx.datastore.preferences.core.doublePreferencesKey(entry.key)] = value
                    }
                    "string_set" -> {
                        val value = entry.stringSetValue ?: return@forEach
                        preferences[stringSetPreferencesKey(entry.key)] = value
                    }
                }
            }
        }
    }

    val collagePatternFlow: Flow<CollagePattern> =
        dataStore.data.map { preferences ->
            CollagePattern.fromStorageKey(preferences[PreferencesKeys.COLLAGE_PATTERN])
        }

    suspend fun setCollagePattern(pattern: CollagePattern) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.COLLAGE_PATTERN] = pattern.storageKey
        }
    }

    val collageAutoRotateFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.COLLAGE_AUTO_ROTATE] ?: false
        }

    suspend fun setCollageAutoRotate(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.COLLAGE_AUTO_ROTATE] = enabled
        }
    }

    val discoverItemCountFlow: Flow<Int> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.DISCOVER_ITEM_COUNT] ?: 10
        }

    suspend fun setDiscoverItemCount(count: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.DISCOVER_ITEM_COUNT] = count.coerceIn(3, 20)
        }
    }

    val discoverRefreshIntervalMinutesFlow: Flow<Int> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.DISCOVER_REFRESH_INTERVAL_MINUTES] ?: 5
        }

    suspend fun setDiscoverRefreshIntervalMinutes(minutes: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.DISCOVER_REFRESH_INTERVAL_MINUTES] = minutes.coerceIn(1, 20)
        }
    }

    val discoverAutoScrollFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.DISCOVER_AUTO_SCROLL] ?: true
        }

    suspend fun setDiscoverAutoScroll(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.DISCOVER_AUTO_SCROLL] = enabled
        }
    }

    val discoverShowAlbumNameFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.DISCOVER_SHOW_ALBUM_NAME] ?: true
        }

    suspend fun setDiscoverShowAlbumName(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.DISCOVER_SHOW_ALBUM_NAME] = enabled
        }
    }

    val discoverShowArtistNameFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.DISCOVER_SHOW_ARTIST_NAME] ?: true
        }

    suspend fun setDiscoverShowArtistName(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.DISCOVER_SHOW_ARTIST_NAME] = enabled
        }
    }

    val discoverShowYearFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.DISCOVER_SHOW_YEAR] ?: true
        }

    suspend fun setDiscoverShowYear(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.DISCOVER_SHOW_YEAR] = enabled
        }
    }

    val discoverShowPlayButtonFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.DISCOVER_SHOW_PLAY_BUTTON] ?: true
        }

    suspend fun setDiscoverShowPlayButton(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.DISCOVER_SHOW_PLAY_BUTTON] = enabled
        }
    }

    val discoverShowNextButtonFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.DISCOVER_SHOW_NEXT_BUTTON] ?: true
        }

    suspend fun setDiscoverShowNextButton(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.DISCOVER_SHOW_NEXT_BUTTON] = enabled
        }
    }

    val discoverShowQueueButtonFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.DISCOVER_SHOW_QUEUE_BUTTON] ?: true
        }

    suspend fun setDiscoverShowQueueButton(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.DISCOVER_SHOW_QUEUE_BUTTON] = enabled
        }
    }

    val discoverShowGradientFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.DISCOVER_SHOW_GRADIENT] ?: true
        }

    suspend fun setDiscoverShowGradient(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.DISCOVER_SHOW_GRADIENT] = enabled
        }
    }

    val discoverShowBottomGradientFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.DISCOVER_SHOW_BOTTOM_GRADIENT]
                ?: preferences[PreferencesKeys.DISCOVER_SHOW_GRADIENT]
                ?: true
        }.distinctUntilChanged()

    suspend fun setDiscoverShowBottomGradient(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.DISCOVER_SHOW_BOTTOM_GRADIENT] = enabled
        }
    }

    val discoverShowTopGradientFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.DISCOVER_SHOW_TOP_GRADIENT] ?: false
        }.distinctUntilChanged()

    suspend fun setDiscoverShowTopGradient(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.DISCOVER_SHOW_TOP_GRADIENT] = enabled
        }
    }

    val discoverGradientStrengthFlow: Flow<DiscoverGradientStrength> =
        dataStore.data.map { preferences ->
            DiscoverGradientStrength.fromStorageKey(preferences[PreferencesKeys.DISCOVER_GRADIENT_STRENGTH])
        }.distinctUntilChanged()

    suspend fun setDiscoverGradientStrength(strength: DiscoverGradientStrength) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.DISCOVER_GRADIENT_STRENGTH] = strength.storageKey
        }
    }

    val discoverGradientColorModeFlow: Flow<DiscoverGradientColorMode> =
        dataStore.data.map { preferences ->
            DiscoverGradientColorMode.fromStorageKey(preferences[PreferencesKeys.DISCOVER_GRADIENT_COLOR_MODE])
        }.distinctUntilChanged()

    suspend fun setDiscoverGradientColorMode(mode: DiscoverGradientColorMode) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.DISCOVER_GRADIENT_COLOR_MODE] = mode.storageKey
        }
    }

    val scrollingTextScopeFlow: Flow<ScrollingTextScope> =
        dataStore.data.map { preferences ->
            ScrollingTextScope.fromStorageKey(preferences[PreferencesKeys.SCROLLING_TEXT_SCOPE])
        }.distinctUntilChanged()

    suspend fun setScrollingTextScope(scope: ScrollingTextScope) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.SCROLLING_TEXT_SCOPE] = scope.storageKey
        }
    }

    val scrollingTextSpeedFlow: Flow<ScrollingTextSpeed> =
        dataStore.data.map { preferences ->
            ScrollingTextSpeed.fromStorageKey(preferences[PreferencesKeys.SCROLLING_TEXT_SPEED])
        }.distinctUntilChanged()

    suspend fun setScrollingTextSpeed(speed: ScrollingTextSpeed) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.SCROLLING_TEXT_SPEED] = speed.storageKey
        }
    }

    val playNextModeFlow: Flow<PlayNextMode> =
        dataStore.data.map { preferences ->
            PlayNextMode.fromStorageKey(preferences[PreferencesKeys.PLAY_NEXT_MODE])
        }.distinctUntilChanged()

    suspend fun setPlayNextMode(mode: PlayNextMode) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.PLAY_NEXT_MODE] = mode.storageKey
        }
    }

    val yearsSortOptionFlow: Flow<SortOption> =
        dataStore.data.map { preferences ->
            SortOption.fromStorageKey(
                rawValue = preferences[PreferencesKeys.YEARS_SORT_OPTION],
                allowed = SortOption.YEARS,
                fallback = SortOption.YearNewest
            )
        }.distinctUntilChanged()

    suspend fun setYearsSortOption(option: SortOption) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.YEARS_SORT_OPTION] = option.storageKey
        }
    }

    val isYearsListViewFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.IS_YEARS_LIST_VIEW] ?: false
        }.distinctUntilChanged()

    suspend fun setYearsListView(isListView: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.IS_YEARS_LIST_VIEW] = isListView
        }
    }

    val isYearsDecadeGroupedFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.IS_YEARS_DECADE_GROUPED] ?: false
        }.distinctUntilChanged()

    suspend fun setYearsDecadeGrouped(grouped: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.IS_YEARS_DECADE_GROUPED] = grouped
        }
    }

    val genreDetailSortOptionFlow: Flow<String> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.GENRE_DETAIL_SORT_OPTION] ?: "artist"
        }.distinctUntilChanged()

    suspend fun setGenreDetailSortOption(sortKey: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.GENRE_DETAIL_SORT_OPTION] = sortKey
        }
    }

    val genreDetailSortAscendingFlow: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.GENRE_DETAIL_SORT_ASCENDING] ?: true
        }.distinctUntilChanged()

    suspend fun setGenreDetailSortAscending(ascending: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.GENRE_DETAIL_SORT_ASCENDING] = ascending
        }
    }

    val genreCardStyleFlow: Flow<GenreCardStyle> =
        dataStore.data.map { preferences ->
            GenreCardStyle.fromStorageKey(preferences[PreferencesKeys.GENRE_CARD_STYLE])
        }.distinctUntilChanged()

    suspend fun setGenreCardStyle(style: GenreCardStyle) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.GENRE_CARD_STYLE] = style.storageKey
        }
    }

    val lastPlaylistIdFlow: Flow<String?> =
        dataStore.data.map { preferences ->
            preferences[PreferencesKeys.LAST_PLAYLIST_ID]?.takeIf { it.isNotBlank() }
        }

    val lastPlaylistNameFlow: Flow<String?> =
        dataStore.data.map { it[PreferencesKeys.LAST_PLAYLIST_NAME] }

    suspend fun setLastPlaylist(playlistId: String, playlistName: String) {
        dataStore.edit {
            it[PreferencesKeys.LAST_PLAYLIST_ID] = playlistId
            it[PreferencesKeys.LAST_PLAYLIST_NAME] = playlistName
        }
    }

    suspend fun clearLastPlaylist() {
        dataStore.edit {
            it.remove(PreferencesKeys.LAST_PLAYLIST_ID)
            it.remove(PreferencesKeys.LAST_PLAYLIST_NAME)
        }
    }
}
