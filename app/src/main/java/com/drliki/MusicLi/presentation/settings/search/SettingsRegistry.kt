package com.drliki.MusicLi.presentation.settings.search

import com.drliki.MusicLi.R
import com.drliki.MusicLi.presentation.model.SettingsCategory
import com.drliki.MusicLi.presentation.navigation.Screen
import com.drliki.MusicLi.presentation.navigation.navigateSafely

object SettingsRegistry {

    val allSettings: List<SettingSpec> by lazy {
        listOf(
            // --- LIBRARY CATEGORY (Music Management, Accounts & Online, Cloud Downloads, Storage Sense) ---
            SettingSpec(
                id = "library_excluded_directories",
                itemKey = "item_library_excluded_directories",
                titleRes = R.string.setcat_excluded_directories_title,
                subtitleRes = R.string.setcat_excluded_directories_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.ExcludedDirectories.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("folder", "ignore", "exclude", "blacklist", "directories", "hidden")
            ),
            SettingSpec(
                id = "library_artists",
                itemKey = "item_library_artists",
                titleRes = R.string.setcat_artists_title,
                subtitleRes = R.string.setcat_artists_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.ArtistSettings.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("artist", "delimiters", "split", "multi artist", "parsing", "separator")
            ),
            SettingSpec(
                id = "library_group_local_albums_by_title",
                itemKey = "item_library_group_local_albums_by_title",
                titleRes = R.string.setcat_group_local_albums_by_title,
                subtitleRes = R.string.setcat_group_local_albums_by_title_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.SettingsCategory.createRoute("library"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("album artist", "album title", "merge albums", "split albums", "compilation"),
                getValue = { it.groupLocalAlbumsByTitle },
                onToggle = { viewModel, checked -> viewModel.setGroupLocalAlbumsByTitle(checked) }
            ),
            // Rows of the artist settings page.
            SettingSpec(
                id = "artist_char_delimiters",
                itemKey = "item_artist_char_delimiters",
                titleRes = R.string.presentation_batch_g_artist_item_char_delimiters,
                subtitleRes = R.string.setcat_artists_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.ArtistSettings.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf(
                    "delimiter", "separator", "split artists", "multiple artists", "slash", "semicolon", "comma"
                )
            ),
            SettingSpec(
                id = "artist_word_delimiters",
                itemKey = "item_artist_word_delimiters",
                titleRes = R.string.presentation_batch_g_artist_item_word_delimiters,
                subtitleRes = R.string.setcat_artists_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.ArtistSettings.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("word delimiter", "feat", "featuring", "ft", "split artists")
            ),
            // Navigable rather than SWITCH: these toggles live in ArtistSettingsViewModel.
            SettingSpec(
                id = "artist_extract_from_title",
                itemKey = "item_artist_extract_from_title",
                titleRes = R.string.presentation_batch_g_artist_extract_from_title,
                subtitleRes = R.string.presentation_batch_g_artist_extract_from_title_sub,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.ArtistSettings.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("feat in title", "featured artists", "extract artists", "song title")
            ),
            SettingSpec(
                id = "artist_group_by_album_artist",
                itemKey = "item_artist_group_by_album_artist",
                titleRes = R.string.presentation_batch_g_artist_group_by_album_artist,
                subtitleRes = R.string.presentation_batch_g_artist_group_by_album_artist_sub,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.ArtistSettings.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("album artist", "group albums", "collaborations", "compilation", "organize")
            ),
            SettingSpec(
                id = "artist_albums_collapsed_by_default",
                itemKey = "item_artist_albums_collapsed_by_default",
                titleRes = R.string.artist_page_albums_collapsed_by_default,
                subtitleRes = R.string.artist_page_albums_collapsed_by_default_sub,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.ArtistSettings.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("collapse", "collapsed", "expand", "fold", "artist page", "album list")
            ),
            // An action because the stats route declares no highlightKey argument.
            SettingSpec(
                id = "listening_stats",
                itemKey = "item_listening_stats",
                titleRes = R.string.presentation_batch_g_stats_title,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.Stats.route,
                type = SettingType.ACTION,
                keywordsStatic = listOf(
                    "stats", "statistics", "listening", "history", "habits", "top songs", "most played", "heavy rotation"
                ),
                onAction = { it.navigateSafely(Screen.Stats.route) }
            ),
            SettingSpec(
                id = "library_min_duration",
                itemKey = "item_library_min_duration",
                titleRes = R.string.setcat_min_song_duration,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.SettingsCategory.createRoute("library"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("duration", "short songs", "filter", "seconds", "length")
            ),
            SettingSpec(
                id = "library_genre_card_style",
                itemKey = "item_library_genre_card_style",
                titleRes = R.string.genre_card_style_title,
                subtitleRes = R.string.genre_card_style_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.SettingsCategory.createRoute("library"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("genre", "mosaic", "tonal", "classic", "card", "style", "artwork")
            ),
            SettingSpec(
                id = "library_min_tracks",
                itemKey = "item_library_min_tracks",
                titleRes = R.string.setcat_min_tracks_per_album,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.SettingsCategory.createRoute("library"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("tracks", "album", "filter", "singles")
            ),
            SettingSpec(
                id = "library_min_artist_tracks",
                itemKey = "item_library_min_artist_tracks",
                titleRes = R.string.setcat_min_tracks_per_artist,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.SettingsCategory.createRoute("library"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("tracks", "artist", "filter", "songs")
            ),
            SettingSpec(
                id = "library_album_art_cache",
                itemKey = "item_library_album_art_cache",
                titleRes = R.string.setcat_album_art_cache_limit,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.SettingsCategory.createRoute("library"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("cache", "storage", "album art", "artwork", "size", "space")
            ),
            SettingSpec(
                id = "library_refresh",
                itemKey = "item_library_refresh",
                titleRes = R.string.presentation_batch_f_refresh_library_title,
                subtitleRes = R.string.presentation_batch_f_refresh_library_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.SettingsCategory.createRoute("library"),
                type = SettingType.ACTION,
                keywordsStatic = listOf("scan", "rescan", "sync", "refresh", "rebuild", "database")
            ),
            SettingSpec(
                id = "library_m3u_sync",
                itemKey = "item_library_m3u_sync",
                titleRes = R.string.setcat_m3u_sync_title,
                subtitleRes = R.string.setcat_m3u_sync_disabled_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.SettingsCategory.createRoute("library"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("m3u", "m3u8", "playlist", "sync", "folder", "import", "export")
            ),
            SettingSpec(
                id = "library_m3u_sync_now",
                itemKey = "item_library_m3u_sync_now",
                titleRes = R.string.setcat_m3u_sync_now_title,
                subtitleRes = R.string.setcat_m3u_sync_now_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.SettingsCategory.createRoute("library"),
                type = SettingType.ACTION,
                keywordsStatic = listOf("m3u", "playlist", "sync now", "reconcile")
            ),
            SettingSpec(
                id = "library_smart_mix_history",
                itemKey = "item_library_smart_mix_history",
                titleRes = R.string.setcat_smart_mix_history_title,
                subtitleRes = R.string.setcat_smart_mix_history_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.SettingsCategory.createRoute("library"),
                type = SettingType.ACTION,
                keywordsStatic = listOf("smart mix", "mix", "history", "clear", "recent requests")
            ),
            SettingSpec(
                id = "library_folder_album_art",
                itemKey = "item_library_folder_album_art",
                titleRes = R.string.setcat_folder_album_art_title,
                subtitleRes = R.string.setcat_folder_album_art_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.SettingsCategory.createRoute("library"),
                // Navigates instead of toggling in place: enabling needs a READ_MEDIA_IMAGES prompt.
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf(
                    "cover", "cover.jpg", "folder.jpg", "album art", "artwork", "image", "folder",
                    "artist", "artist.jpg", "artist.png", "band.jpg", "band.png", "artist photo"
                )
            ),
            SettingSpec(
                id = "library_find_duplicates",
                itemKey = "item_library_find_duplicates",
                titleRes = R.string.setcat_find_duplicates_title,
                subtitleRes = R.string.setcat_find_duplicates_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.Duplicates.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("duplicate", "cleanup", "copies", "same song")
            ),

            // --- ACCOUNTS, ONLINE SERVICES, DOWNLOADS & STORAGE SENSE (grouped under Library) ---
            SettingSpec(
                id = "accounts_hub",
                itemKey = "item_accounts_hub",
                titleRes = R.string.settings_accounts_row_title,
                subtitleRes = R.string.settings_accounts_row_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.Accounts.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf(
                    "accounts", "navidrome", "jellyfin", "subsonic", "streaming",
                    "server", "login", "favorites", "favourites", "sync", "online"
                )
            ),
            SettingSpec(
                id = "library_external_explore",
                itemKey = "item_library_external_explore",
                titleRes = R.string.setcat_external_explore_title,
                subtitleRes = R.string.setcat_external_explore_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.Accounts.createRoute(),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("explore", "jiosaavn", "saavn", "download", "streaming", "online services"),
                getValue = { it.exploreEnabled },
                onToggle = { viewModel, checked -> viewModel.setExploreEnabled(checked) }
            ),
            SettingSpec(
                id = "accounts_explore_downloads",
                itemKey = "item_accounts_explore_downloads",
                titleRes = R.string.accounts_explore_downloads_row_title,
                subtitleRes = R.string.accounts_explore_downloads_row_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.Accounts.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("explore options", "bitrate", "jiosaavn", "mirror", "download folder")
            ),
            SettingSpec(
                id = "library_external_artist_images",
                itemKey = "item_library_external_artist_images",
                titleRes = R.string.setcat_external_artist_images_title,
                subtitleRes = R.string.setcat_external_artist_images_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.Accounts.createRoute(),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("deezer", "artist image", "artwork", "photos", "pictures"),
                getValue = { it.externalArtistImagesEnabled },
                onToggle = { viewModel, checked -> viewModel.setExternalArtistImagesEnabled(checked) }
            ),
            SettingSpec(
                id = "playback_synced_video",
                itemKey = "item_playback_synced_video",
                titleRes = R.string.setcat_synced_video_title,
                subtitleRes = R.string.setcat_synced_video_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.Accounts.createRoute(),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("video", "music video", "youtube", "synced video", "watch video", "mv"),
                getValue = { it.syncedVideoEnabled },
                onToggle = { viewModel, checked -> viewModel.setSyncedVideoEnabled(checked) }
            ),
            SettingSpec(
                id = "online_tag_search",
                itemKey = "item_online_tag_search",
                titleRes = R.string.setcat_online_tag_search_title,
                subtitleRes = R.string.setcat_online_tag_search_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.Accounts.createRoute(),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("metadata", "tags", "itunes", "musicbrainz", "jiosaavn", "deezer", "edit song", "search online", "year"),
                getValue = { it.onlineTagSearchEnabled },
                onToggle = { viewModel, checked -> viewModel.setOnlineTagSearchEnabled(checked) }
            ),
            SettingSpec(
                id = "animated_artwork",
                itemKey = "item_animated_artwork",
                titleRes = R.string.setcat_animated_artwork_title,
                subtitleRes = R.string.setcat_animated_artwork_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.Accounts.createRoute(),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("canvas", "animated artwork", "motion", "apple music", "moving cover", "loop"),
                getValue = { it.animatedArtworkEnabled },
                onToggle = { viewModel, checked -> viewModel.setAnimatedArtworkEnabled(checked) }
            ),
            SettingSpec(
                id = "animated_artwork_cellular",
                itemKey = "item_animated_artwork_cellular",
                titleRes = R.string.setcat_animated_artwork_cellular_title,
                subtitleRes = R.string.setcat_animated_artwork_cellular_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.Accounts.createRoute(),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("canvas", "mobile data", "cellular", "wifi", "animated artwork"),
                getValue = { it.animatedArtworkCellularAllowed },
                onToggle = { viewModel, checked -> viewModel.setAnimatedArtworkCellularAllowed(checked) }
            ),
            SettingSpec(
                id = "playback_default_video_quality",
                itemKey = "item_playback_default_video_quality",
                titleRes = R.string.setcat_default_video_quality_label,
                subtitleRes = R.string.setcat_default_video_quality_desc,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.Accounts.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("video quality", "resolution", "1080p", "720p", "4k", "youtube", "mv")
            ),
            SettingSpec(
                id = "playback_video_ranking_mode",
                itemKey = "item_playback_video_ranking_mode",
                titleRes = R.string.setcat_video_ranking_mode_label,
                subtitleRes = R.string.setcat_video_ranking_mode_desc,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.Accounts.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("video ranking", "official music video", "audio sync", "lyrics", "visualizer", "4k", "8k", "youtube")
            ),
            SettingSpec(
                id = "playback_hide_still_art_videos",
                itemKey = "item_playback_hide_still_art_videos",
                titleRes = R.string.setcat_hide_still_art_videos_title,
                subtitleRes = R.string.setcat_hide_still_art_videos_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.Accounts.createRoute(),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("still art", "album art", "youtube music", "topic", "audio only", "videos only", "filter"),
                getValue = { it.hideStillArtVideos },
                onToggle = { viewModel, checked -> viewModel.setHideStillArtVideos(checked) }
            ),
            SettingSpec(
                id = "playback_pip_auto_enter_mode",
                itemKey = "item_playback_pip_auto_enter_mode",
                titleRes = R.string.setcat_pip_auto_enter_label,
                subtitleRes = R.string.setcat_pip_auto_enter_desc,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.Accounts.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("pip", "picture in picture", "floating window", "mini window", "video")
            ),
            SettingSpec(
                id = "playback_pip_show_lyrics",
                itemKey = "item_playback_pip_show_lyrics",
                titleRes = R.string.setcat_pip_show_lyrics_title,
                subtitleRes = R.string.setcat_pip_show_lyrics_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.Accounts.createRoute(),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("pip", "picture in picture", "lyrics", "subtitle", "floating") ,
                getValue = { it.pipShowLyrics },
                onToggle = { viewModel, checked -> viewModel.setPipShowLyrics(checked) }
            ),
            SettingSpec(
                id = "accounts_listenbrainz",
                itemKey = "item_accounts_listenbrainz",
                titleRes = R.string.accounts_listenbrainz_title,
                subtitleStatic = "Scrobble your listens to ListenBrainz",
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.Accounts.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("scrobble", "scrobbling", "listens", "maloja", "last.fm", "history")
            ),
            SettingSpec(
                id = "accounts_listenbrainz_local",
                itemKey = "item_accounts_listenbrainz_local",
                titleRes = R.string.accounts_listenbrainz_scrobble_local,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.Accounts.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("listenbrainz", "scrobble", "local", "offline")
            ),
            SettingSpec(
                id = "accounts_listenbrainz_navidrome",
                itemKey = "item_accounts_listenbrainz_navidrome",
                titleRes = R.string.accounts_listenbrainz_scrobble_navidrome,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.Accounts.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("listenbrainz", "scrobble", "navidrome", "subsonic")
            ),
            SettingSpec(
                id = "accounts_listenbrainz_jellyfin",
                itemKey = "item_accounts_listenbrainz_jellyfin",
                titleRes = R.string.accounts_listenbrainz_scrobble_jellyfin,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.Accounts.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("listenbrainz", "scrobble", "jellyfin")
            ),
            SettingSpec(
                id = "accounts_listenbrainz_stream",
                itemKey = "item_accounts_listenbrainz_stream",
                titleRes = R.string.accounts_listenbrainz_scrobble_stream,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.Accounts.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("listenbrainz", "scrobble", "explore", "online stream")
            ),
            SettingSpec(
                id = "explore_downloads",
                itemKey = "item_explore_downloads",
                titleRes = R.string.explore_downloads_title,
                subtitleRes = R.string.explore_downloads_settings_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.ExploreDownloads.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("explore downloads", "jiosaavn", "downloaded", "offline tracks")
            ),
            SettingSpec(
                id = "explore_stream_quality",
                itemKey = "item_explore_stream_quality",
                titleRes = R.string.setcat_explore_stream_quality_label,
                subtitleRes = R.string.setcat_explore_stream_quality_desc,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.ExploreDownloads.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("explore", "stream quality", "320 kbps", "160 kbps", "bitrate")
            ),
            SettingSpec(
                id = "explore_download_quality",
                itemKey = "item_explore_download_quality",
                titleRes = R.string.setcat_explore_quality_label,
                subtitleRes = R.string.setcat_explore_quality_desc,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.ExploreDownloads.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("explore", "download quality", "m4a", "320 kbps", "bitrate")
            ),
            SettingSpec(
                id = "explore_folder",
                itemKey = "item_explore_folder",
                titleRes = R.string.setcat_explore_folder_title,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.ExploreDownloads.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("explore", "download folder", "storage", "saf", "location")
            ),
            SettingSpec(
                id = "explore_subfolders",
                itemKey = "item_explore_subfolders",
                titleRes = R.string.setcat_explore_subfolders_title,
                subtitleRes = R.string.setcat_explore_subfolders_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.ExploreDownloads.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("explore", "subfolders", "artist folder", "album folder")
            ),
            SettingSpec(
                id = "explore_lyrics",
                itemKey = "item_explore_lyrics",
                titleRes = R.string.setcat_explore_lyrics_title,
                subtitleRes = R.string.setcat_explore_lyrics_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.ExploreDownloads.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("explore", "lrc", "download lyrics", "synced")
            ),
            SettingSpec(
                id = "explore_language_genre",
                itemKey = "item_explore_language_genre",
                titleRes = R.string.setcat_explore_language_genre_title,
                subtitleRes = R.string.setcat_explore_language_genre_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.ExploreDownloads.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("explore", "language", "genre tag", "metadata")
            ),
            SettingSpec(
                id = "explore_mirror_fallback",
                itemKey = "item_explore_mirror_fallback",
                titleRes = R.string.presentation_batch_g_explore_fallback_toggle_title,
                subtitleRes = R.string.presentation_batch_g_explore_fallback_toggle_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.ExploreDownloads.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("explore", "mirror", "fallback", "melotune", "jiosaavn")
            ),
            SettingSpec(
                id = "explore_api_url",
                itemKey = "item_explore_api_url",
                titleRes = R.string.setcat_explore_api_url_title,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.ExploreDownloads.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("explore", "api", "endpoint", "mirror", "server", "test connection")
            ),
            SettingSpec(
                id = "cloud_downloads",
                itemKey = "item_cloud_downloads",
                titleRes = R.string.cloud_downloads_title,
                subtitleRes = R.string.cloud_downloads_settings_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.CloudDownloads.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("downloads", "offline", "cloud", "storage", "navidrome", "jellyfin")
            ),
            SettingSpec(
                id = "storage_sense",
                itemKey = "item_storage_sense",
                titleRes = R.string.storage_sense_title,
                subtitleRes = R.string.storage_sense_settings_subtitle,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.StorageSense.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("storage sense", "stream cache", "clear cache", "explore cache", "image cache")
            ),
            SettingSpec(
                id = "storage_sense_stream_limit",
                itemKey = "item_storage_sense_stream_limit",
                titleRes = R.string.storage_sense_stream_cache_limit,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.StorageSense.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("storage sense", "stream cache", "limit", "mb", "gb")
            ),
            SettingSpec(
                id = "storage_sense_auto_clean",
                itemKey = "item_storage_sense_auto_clean",
                titleRes = R.string.storage_sense_auto_clean_streams,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.StorageSense.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("storage sense", "auto clean", "retention", "days", "expire")
            ),
            SettingSpec(
                id = "storage_sense_clear_all",
                itemKey = "item_storage_sense_clear_all",
                titleRes = R.string.storage_sense_cache_footprint,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.StorageSense.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("clear safe caches", "free space", "cleanup", "storage sense")
            ),
            SettingSpec(
                id = "storage_sense_clear_image",
                itemKey = "item_storage_sense_clear_image",
                titleRes = R.string.storage_sense_image_cache_title,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.StorageSense.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("image cache", "album art cache", "clear images")
            ),
            SettingSpec(
                id = "storage_sense_clear_temp",
                itemKey = "item_storage_sense_clear_temp",
                titleRes = R.string.storage_sense_temp_cache_title,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.StorageSense.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("temp files", "export cache", "clear temp")
            ),
            SettingSpec(
                id = "storage_sense_clear_lyrics",
                itemKey = "item_storage_sense_clear_lyrics",
                titleRes = R.string.storage_sense_lyrics_cache_title,
                category = SettingsCategory.LIBRARY,
                subscreenRoute = Screen.StorageSense.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("cached lyrics", "clear lyrics files", "storage sense")
            ),

            // --- LYRICS SUBSCREEN (grouped under Playback) ---
            SettingSpec(
                id = "playback_lyrics_subscreen",
                itemKey = "item_playback_lyrics_subscreen",
                titleRes = R.string.setcat_lyrics_title,
                subtitleRes = R.string.setcat_lyrics_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.LyricsSettings.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("lyrics", "words", "text", "font", "lrc", "synced lyrics")
            ),
            SettingSpec(
                id = "lyrics_font_size",
                itemKey = "item_lyrics_font_size",
                titleRes = R.string.setcat_lyrics_font_size_title,
                subtitleRes = R.string.setcat_lyrics_font_size_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.LyricsSettings.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("lyrics size", "text size", "font size", "bigger lyrics", "accessibility")
            ),
            SettingSpec(
                id = "lyrics_word_highlight",
                itemKey = "item_lyrics_word_highlight",
                titleRes = R.string.lyrics_highlight_style_title,
                subtitleRes = R.string.lyrics_highlight_style_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.LyricsSettings.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("karaoke", "word highlight", "gradient", "sweep", "fade", "word by word")
            ),
            SettingSpec(
                id = "lyrics_duet_layout",
                itemKey = "item_lyrics_duet_layout",
                titleRes = R.string.lyrics_duet_layout_title,
                subtitleRes = R.string.lyrics_duet_layout_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.LyricsSettings.createRoute(),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("duet", "singer", "voices", "v1", "v2", "alignment"),
                getValue = { it.lyricsDuetLayoutEnabled },
                onToggle = { viewModel, checked -> viewModel.setLyricsDuetLayoutEnabled(checked) }
            ),
            SettingSpec(
                id = "lyrics_background_vocals",
                itemKey = "item_lyrics_background_vocals",
                titleRes = R.string.lyrics_background_vocals_title,
                subtitleRes = R.string.lyrics_background_vocals_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.LyricsSettings.createRoute(),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("background vocals", "backing vocals", "bg", "adlib", "harmony"),
                getValue = { it.showLyricsBackgroundVocals },
                onToggle = { viewModel, checked -> viewModel.setShowLyricsBackgroundVocals(checked) }
            ),
            SettingSpec(
                id = "lyrics_now_playing_mini",
                itemKey = "item_lyrics_now_playing_mini",
                titleRes = R.string.lyrics_now_playing_mini_title,
                subtitleRes = R.string.lyrics_now_playing_mini_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.LyricsSettings.createRoute(),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("mini lyrics", "now playing lyrics", "preview", "synced lyrics", "above title"),
                getValue = { it.nowPlayingMiniLyricsEnabled },
                onToggle = { viewModel, checked -> viewModel.setNowPlayingMiniLyricsEnabled(checked) }
            ),
            SettingSpec(
                id = "appearance_immersive_lyrics",
                itemKey = "item_appearance_immersive_lyrics",
                titleRes = R.string.setcat_immersive_lyrics_title,
                subtitleRes = R.string.setcat_immersive_lyrics_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.LyricsSettings.createRoute(),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("immersive", "lyrics", "fullscreen", "auto hide", "controls"),
                getValue = { it.immersiveLyricsEnabled },
                onToggle = { viewModel, checked -> viewModel.setImmersiveLyricsEnabled(checked) }
            ),
            SettingSpec(
                id = "appearance_lyrics_auto_hide_delay",
                itemKey = "item_appearance_lyrics_auto_hide_delay",
                titleRes = R.string.setcat_auto_hide_delay_label,
                subtitleRes = R.string.setcat_auto_hide_delay_desc,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.LyricsSettings.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("auto hide", "delay", "timeout", "lyrics", "controls")
            ),
            SettingSpec(
                id = "appearance_lyrics_backdrop_blur",
                itemKey = "item_appearance_lyrics_backdrop_blur",
                titleRes = R.string.setcat_lyrics_backdrop_blur_title,
                subtitleRes = R.string.setcat_lyrics_backdrop_blur_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.LyricsSettings.createRoute(),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("blur", "lyrics backdrop", "glass", "frosted"),
                getValue = { it.lyricsSheetBackdropBlurEnabled },
                onToggle = { viewModel, checked -> viewModel.setLyricsSheetBackdropBlurEnabled(checked) }
            ),
            SettingSpec(
                id = "lyrics_animated_lyrics",
                itemKey = "item_lyrics_animated_lyrics",
                titleRes = R.string.presentation_batch_f_exp_animated_lyrics_title,
                subtitleRes = R.string.presentation_batch_f_exp_animated_lyrics_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.LyricsSettings.createRoute(),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("animated lyrics", "motion", "smooth lyrics", "scale"),
                getValue = { it.useAnimatedLyrics },
                onToggle = { viewModel, checked -> viewModel.setUseAnimatedLyrics(checked) }
            ),
            SettingSpec(
                id = "lyrics_animated_blur",
                itemKey = "item_lyrics_animated_blur",
                titleRes = R.string.presentation_batch_f_exp_lyric_blur_title,
                subtitleRes = R.string.presentation_batch_f_exp_lyric_blur_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.LyricsSettings.createRoute(),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("lyrics blur", "animated blur", "depth of field"),
                getValue = { it.animatedLyricsBlurEnabled },
                onToggle = { viewModel, checked -> viewModel.setAnimatedLyricsBlurEnabled(checked) }
            ),
            SettingSpec(
                id = "lyrics_animated_blur_strength",
                itemKey = "item_lyrics_animated_blur_strength",
                titleRes = R.string.presentation_batch_f_exp_blur_strength,
                subtitleRes = R.string.presentation_batch_f_exp_blur_strength_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.LyricsSettings.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("lyrics blur strength", "blur intensity", "depth")
            ),
            SettingSpec(
                id = "lyrics_source_priority",
                itemKey = "item_lyrics_source_priority",
                titleRes = R.string.setcat_lyrics_source_priority_label,
                subtitleRes = R.string.setcat_lyrics_source_priority_desc,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.LyricsSettings.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("lyrics source", "embedded", "online", "priority", "lrc", "lrclib")
            ),
            SettingSpec(
                id = "library_auto_scan_lrc",
                itemKey = "item_library_auto_scan_lrc",
                titleRes = R.string.setcat_auto_scan_lrc_title,
                subtitleRes = R.string.setcat_auto_scan_lrc_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.LyricsSettings.createRoute(),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("lrc", "lyrics", "file", "scan"),
                getValue = { it.autoScanLrcFiles },
                onToggle = { viewModel, checked -> viewModel.setAutoScanLrcFiles(checked) }
            ),
            SettingSpec(
                id = "library_external_lyrics",
                itemKey = "item_library_external_lyrics",
                titleRes = R.string.setcat_external_lyrics_title,
                subtitleRes = R.string.setcat_external_lyrics_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.LyricsSettings.createRoute(),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("lrclib", "online lyrics", "fetch", "internet", "download lyrics"),
                getValue = { it.externalLyricsEnabled },
                onToggle = { viewModel, checked -> viewModel.setExternalLyricsEnabled(checked) }
            ),
            SettingSpec(
                id = "lyrics_translation_target",
                itemKey = "item_lyrics_translation_target",
                titleRes = R.string.lyrics_translation_target_label,
                subtitleRes = R.string.lyrics_translation_target_desc,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.LyricsSettings.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("translate", "translation", "language", "lyrics")
            ),
            SettingSpec(
                id = "lyrics_romanization_style",
                itemKey = "item_lyrics_romanization_style",
                titleRes = R.string.lyrics_romanization_style_label,
                subtitleRes = R.string.lyrics_romanization_style_desc,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.LyricsSettings.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("romanization", "phonetic", "sing-along", "indic", "latin", "tamil", "hindi")
            ),
            SettingSpec(
                id = "lyrics_romanized_first",
                itemKey = "item_lyrics_romanized_first",
                titleRes = R.string.lyrics_romanized_first_title,
                subtitleRes = R.string.lyrics_romanized_first_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.LyricsSettings.createRoute(),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("romanized first", "romanization", "layout", "larger", "phonetic"),
                getValue = { it.lyricsRomanizedFirst },
                onToggle = { viewModel, checked -> viewModel.setLyricsRomanizedFirst(checked) }
            ),
            SettingSpec(
                id = "lyrics_reset_imported",
                itemKey = "item_lyrics_reset_imported",
                titleRes = R.string.setcat_reset_imported_lyrics_title,
                subtitleRes = R.string.setcat_reset_imported_lyrics_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.LyricsSettings.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("reset lyrics", "imported lyrics", "clear", "remove", "delete lyrics")
            ),
            SettingSpec(
                id = "bulk_lyrics_embed",
                itemKey = "item_bulk_lyrics_embed",
                titleRes = R.string.bulk_lyrics_entry_title,
                subtitleRes = R.string.bulk_lyrics_entry_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.BulkLyricsEmbed.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("bulk lyrics", "auto embed lyrics", "synced lyrics", "embed tags", "lrc", "rate limit")
            ),
            SettingSpec(
                id = "lyrics_search_strategy",
                itemKey = "item_lyrics_search_strategy",
                titleRes = R.string.lyrics_search_strategy_label,
                subtitleRes = R.string.lyrics_search_strategy_desc,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.LyricsSettings.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("search strategy", "auto fastest", "priority order", "providers")
            ),
            SettingSpec(
                id = "lyrics_prefer_synced",
                itemKey = "item_lyrics_prefer_synced",
                titleRes = R.string.lyrics_prefer_synced_title,
                subtitleRes = R.string.lyrics_prefer_synced_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.LyricsSettings.createRoute(),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("prefer synced", "lrc", "timed lyrics", "providers"),
                getValue = { it.lyricsPreferSynced },
                onToggle = { viewModel, checked -> viewModel.setLyricsPreferSynced(checked) }
            ),
            SettingSpec(
                id = "lyrics_providers",
                itemKey = "item_lyrics_providers",
                titleRes = R.string.setcat_lyrics_providers_section,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.LyricsSettings.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("lrclib", "lastwave", "clashgram", "betterlyrics", "kugou", "netease", "providers")
            ),

            // --- APPEARANCE CATEGORY ---
            SettingSpec(
                id = "appearance_app_language",
                itemKey = "item_appearance_app_language",
                titleRes = R.string.setcat_app_language_label,
                subtitleRes = R.string.setcat_app_language_desc,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("language", "locale", "translation", "english", "region")
            ),
            SettingSpec(
                id = "appearance_app_theme",
                itemKey = "item_appearance_app_theme",
                titleRes = R.string.setcat_app_theme_label,
                subtitleRes = R.string.setcat_app_theme_desc,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("dark mode", "light mode", "theme", "system", "night")
            ),
            SettingSpec(
                id = "appearance_theme_preset",
                itemKey = "item_appearance_theme_preset",
                titleRes = R.string.setcat_theme_preset_label,
                subtitleRes = R.string.setcat_theme_preset_desc,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("amoled", "black", "oled", "true black", "dark", "theme", "preset")
            ),
            SettingSpec(
                id = "appearance_system_font",
                itemKey = "item_appearance_system_font",
                titleRes = R.string.setcat_system_font_title,
                subtitleRes = R.string.setcat_system_font_subtitle,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("font", "typeface", "text", "system"),
                getValue = { it.interfaceAppearance.useSystemFont },
                onToggle = { viewModel, checked -> viewModel.setUseSystemFont(checked) }
            ),
            SettingSpec(
                id = "appearance_interface_scale",
                itemKey = "item_appearance_interface_scale",
                titleRes = R.string.setcat_interface_scale_title,
                subtitleRes = R.string.setcat_interface_scale_subtitle,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("scale", "size", "display", "zoom")
            ),
            SettingSpec(
                id = "appearance_global_now_playing_theme",
                itemKey = "item_appearance_global_now_playing_theme",
                titleRes = R.string.setcat_global_now_playing_theme_title,
                subtitleRes = R.string.setcat_global_now_playing_theme_subtitle,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("now playing", "album art", "dynamic colors", "app theme", "palette"),
                getValue = { it.globalNowPlayingThemeEnabled },
                onToggle = { viewModel, checked -> viewModel.setGlobalNowPlayingThemeEnabled(checked) }
            ),
            SettingSpec(
                id = "appearance_app_icon_style",
                itemKey = "item_appearance_app_icon_style",
                titleRes = R.string.setcat_app_icon_style_label,
                subtitleRes = R.string.setcat_app_icon_style_desc,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("app icon", "icon", "editorial", "classic", "mint", "launcher", "splash")
            ),
            SettingSpec(
                id = "appearance_smooth_corners",
                itemKey = "item_appearance_smooth_corners",
                titleRes = R.string.setcat_smooth_corners_title,
                subtitleRes = R.string.setcat_smooth_corners_subtitle,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("corners", "shape", "rounded", "squircle", "performance")
            ),
            SettingSpec(
                id = "appearance_show_scrollbar",
                itemKey = "item_appearance_show_scrollbar",
                titleRes = R.string.setcat_show_scrollbar_title,
                subtitleRes = R.string.setcat_show_scrollbar_subtitle,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("scrollbar", "scroll", "fast scroll", "bar"),
                getValue = { it.showScrollbar },
                onToggle = { viewModel, checked -> viewModel.setShowScrollbar(checked) }
            ),
            SettingSpec(
                id = "appearance_player_theme",
                itemKey = "item_appearance_player_theme",
                titleRes = R.string.setcat_player_theme_label,
                subtitleRes = R.string.setcat_player_theme_desc,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("player theme", "album art", "dynamic colors", "now playing")
            ),
            SettingSpec(
                id = "appearance_show_player_file_info",
                itemKey = "item_appearance_show_player_file_info",
                titleRes = R.string.setcat_show_player_file_info_title,
                subtitleRes = R.string.setcat_show_player_file_info_subtitle,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("codec", "bitrate", "sample rate", "file info", "format"),
                getValue = { it.showPlayerFileInfo },
                onToggle = { viewModel, checked -> viewModel.setShowPlayerFileInfo(checked) }
            ),
            SettingSpec(
                id = "appearance_palette_style",
                itemKey = "item_appearance_palette_style",
                titleRes = R.string.setcat_album_art_palette_title,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.PaletteStyle.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("palette", "color", "monet", "material you", "accent", "album colors")
            ),
            SettingSpec(
                id = "appearance_album_art_quality",
                itemKey = "item_appearance_album_art_quality",
                titleRes = R.string.presentation_batch_f_exp_album_art_resolution,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("album art resolution", "cover quality", "image quality", "high resolution", "original")
            ),
            SettingSpec(
                id = "appearance_carousel_style",
                itemKey = "item_appearance_carousel_style",
                titleRes = R.string.setcat_carousel_style_label,
                subtitleRes = R.string.setcat_carousel_style_desc,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("carousel", "peek", "album covers", "swipe")
            ),
            SettingSpec(
                id = "appearance_now_playing_layout",
                itemKey = "item_appearance_now_playing_layout",
                titleRes = R.string.setcat_now_playing_layout_label,
                subtitleRes = R.string.setcat_now_playing_layout_desc,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("now playing", "layout", "classic", "expressive", "kinetic", "studio dock", "player ui")
            ),
            SettingSpec(
                id = "appearance_fullscreen_player",
                itemKey = "item_appearance_fullscreen_player",
                titleRes = R.string.setcat_fullscreen_player_title,
                subtitleRes = R.string.setcat_fullscreen_player_subtitle,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("full screen", "fullscreen", "status bar", "immersive", "now playing"),
                getValue = { it.fullscreenPlayerEnabled },
                onToggle = { viewModel, checked -> viewModel.setFullscreenPlayerEnabled(checked) }
            ),
            SettingSpec(
                id = "appearance_fluid_backdrop",
                itemKey = "item_appearance_fluid_backdrop",
                titleRes = R.string.setcat_fluid_backdrop_title,
                subtitleRes = R.string.setcat_fluid_backdrop_subtitle,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("fluid", "animated backdrop", "swirl", "blur", "now playing", "background", "lastwave"),
                getValue = { it.fluidArtworkBackgroundEnabled },
                onToggle = { viewModel, checked -> viewModel.setFluidArtworkBackgroundEnabled(checked) }
            ),
            SettingSpec(
                id = "appearance_high_refresh_rate",
                itemKey = "item_appearance_high_refresh_rate",
                titleRes = R.string.setcat_high_refresh_rate_title,
                subtitleRes = R.string.setcat_high_refresh_rate_subtitle,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("refresh rate", "120hz", "90hz", "smooth", "fps", "display"),
                getValue = { it.highRefreshRateEnabled },
                onToggle = { viewModel, checked -> viewModel.setHighRefreshRateEnabled(checked) }
            ),
            SettingSpec(
                id = "appearance_player_blur",
                itemKey = "item_appearance_player_blur",
                titleRes = R.string.setcat_player_blur_title,
                subtitleRes = R.string.setcat_player_blur_subtitle,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("blur", "glass", "player background", "frosted"),
                getValue = { it.playerBackgroundBlurEnabled },
                onToggle = { viewModel, checked -> viewModel.setPlayerBackgroundBlurEnabled(checked) }
            ),
            SettingSpec(
                id = "appearance_blur_strength",
                itemKey = "item_appearance_blur_strength",
                titleRes = R.string.setcat_blur_intensity_label,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("blur intensity", "blur radius", "blur strength", "glass", "dp")
            ),
            SettingSpec(
                id = "appearance_overlay_blur",
                itemKey = "item_appearance_overlay_blur",
                titleRes = R.string.setcat_overlay_blur_title,
                subtitleRes = R.string.setcat_overlay_blur_subtitle,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("blur", "overlay", "backdrop", "glass"),
                getValue = { it.appOverlayBlurEnabled },
                onToggle = { viewModel, checked -> viewModel.setAppOverlayBlurEnabled(checked) }
            ),
            SettingSpec(
                id = "appearance_scrolling_text_scope",
                itemKey = "item_appearance_scrolling_text_scope",
                titleRes = R.string.setcat_scrolling_text_scope_label,
                subtitleRes = R.string.setcat_scrolling_text_scope_desc,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("marquee", "scroll", "scrolling text", "truncate", "ellipsis", "smart", "everywhere")
            ),
            SettingSpec(
                id = "appearance_scrolling_text_speed",
                itemKey = "item_appearance_scrolling_text_speed",
                titleRes = R.string.setcat_scrolling_text_speed_label,
                subtitleRes = R.string.setcat_scrolling_text_speed_desc,
                category = SettingsCategory.APPEARANCE,
                subscreenRoute = Screen.SettingsCategory.createRoute("appearance"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("marquee speed", "scroll speed", "slow", "normal", "fast")
            ),

            // --- HOME & NAVIGATION CATEGORY ---
            SettingSpec(
                id = "appearance_default_tab",
                itemKey = "item_appearance_default_tab",
                titleRes = R.string.setcat_default_tab_label,
                subtitleRes = R.string.setcat_default_tab_desc,
                category = SettingsCategory.HOME_NAVIGATION,
                subscreenRoute = Screen.SettingsCategory.createRoute("home_navigation"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("launch", "start screen", "default tab", "startup")
            ),
            SettingSpec(
                id = "appearance_library_navigation",
                itemKey = "item_appearance_library_navigation",
                titleRes = R.string.setcat_library_navigation_label,
                subtitleRes = R.string.setcat_library_navigation_desc,
                category = SettingsCategory.HOME_NAVIGATION,
                subscreenRoute = Screen.SettingsCategory.createRoute("home_navigation"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("library tabs", "pill", "navigation mode", "tab row")
            ),
            SettingSpec(
                id = "appearance_queues_nav_mode",
                itemKey = "item_appearance_queues_nav_mode",
                titleRes = R.string.setcat_queues_nav_mode_label,
                subtitleRes = R.string.setcat_queues_nav_mode_desc,
                category = SettingsCategory.HOME_NAVIGATION,
                subscreenRoute = Screen.SettingsCategory.createRoute("home_navigation"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("saved queues", "queues screen", "bottom sheet", "rail")
            ),
            SettingSpec(
                id = "appearance_navbar_style",
                itemKey = "item_appearance_navbar_style",
                titleRes = R.string.setcat_navbar_style_label,
                subtitleRes = R.string.setcat_navbar_style_desc,
                category = SettingsCategory.HOME_NAVIGATION,
                subscreenRoute = Screen.SettingsCategory.createRoute("home_navigation"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("navbar", "navigation bar", "full width", "bottom bar")
            ),
            SettingSpec(
                id = "appearance_navbar_compact",
                itemKey = "item_appearance_navbar_compact",
                titleRes = R.string.setcat_compact_mode_title,
                subtitleRes = R.string.setcat_compact_mode_subtitle,
                category = SettingsCategory.HOME_NAVIGATION,
                subscreenRoute = Screen.SettingsCategory.createRoute("home_navigation"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("compact", "navbar", "icons", "height", "small"),
                getValue = { it.navBarCompactMode },
                onToggle = { viewModel, checked -> viewModel.setNavBarCompactMode(checked) }
            ),
            SettingSpec(
                id = "appearance_navbar_corner",
                itemKey = "item_appearance_navbar_corner",
                titleRes = R.string.setcat_navbar_corner_title,
                subtitleRes = R.string.setcat_navbar_corner_subtitle,
                category = SettingsCategory.HOME_NAVIGATION,
                subscreenRoute = Screen.NavBarCrRad.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("corner radius", "rounded", "navbar", "roundness")
            ),
            SettingSpec(
                id = "appearance_home_play_queue",
                itemKey = "item_appearance_home_play_queue",
                titleRes = R.string.setcat_home_play_queue_title,
                subtitleRes = R.string.setcat_home_play_queue_subtitle,
                category = SettingsCategory.HOME_NAVIGATION,
                subscreenRoute = Screen.SettingsCategory.createRoute("home_navigation"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("home", "play queue", "horizontal queue", "shelf"),
                getValue = { it.showHomePlayQueue },
                onToggle = { viewModel, checked -> viewModel.setShowHomePlayQueue(checked) }
            ),
            SettingSpec(
                id = "appearance_home_play_queue_style",
                itemKey = "item_appearance_home_play_queue_style",
                titleRes = R.string.setcat_home_play_queue_style_label,
                subtitleRes = R.string.setcat_home_play_queue_style_desc,
                category = SettingsCategory.HOME_NAVIGATION,
                subscreenRoute = Screen.SettingsCategory.createRoute("home_navigation"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("play queue", "style", "carousel", "hero", "pills", "quick picks", "compact")
            ),
            SettingSpec(
                id = "appearance_home_resume_queues",
                itemKey = "item_appearance_home_resume_queues",
                titleRes = R.string.setcat_home_resume_queues_title,
                subtitleRes = R.string.setcat_home_resume_queues_subtitle,
                category = SettingsCategory.HOME_NAVIGATION,
                subscreenRoute = Screen.SettingsCategory.createRoute("home_navigation"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("home", "resume queues", "multi queue", "saved queues", "shelf"),
                getValue = { it.showHomeResumeQueues },
                onToggle = { viewModel, checked -> viewModel.setShowHomeResumeQueues(checked) }
            ),
            SettingSpec(
                id = "appearance_discover_item_count",
                itemKey = "item_appearance_discover_item_count",
                titleRes = R.string.setcat_discover_item_count_label,
                subtitleRes = R.string.setcat_discover_item_count_desc,
                category = SettingsCategory.HOME_NAVIGATION,
                subscreenRoute = Screen.SettingsCategory.createRoute("home_navigation"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("discover", "carousel", "featured", "albums", "count", "home")
            ),
            SettingSpec(
                id = "appearance_discover_refresh_interval",
                itemKey = "item_appearance_discover_refresh_interval",
                titleRes = R.string.setcat_discover_refresh_interval_label,
                subtitleRes = R.string.setcat_discover_refresh_interval_desc,
                category = SettingsCategory.HOME_NAVIGATION,
                subscreenRoute = Screen.SettingsCategory.createRoute("home_navigation"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("refresh", "interval", "frequency", "discover", "carousel", "featured", "albums", "home")
            ),
            SettingSpec(
                id = "appearance_discover_auto_scroll",
                itemKey = "item_appearance_discover_auto_scroll",
                titleRes = R.string.setcat_discover_auto_scroll_title,
                subtitleRes = R.string.setcat_discover_auto_scroll_subtitle,
                category = SettingsCategory.HOME_NAVIGATION,
                subscreenRoute = Screen.SettingsCategory.createRoute("home_navigation"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("auto scroll", "carousel", "slide", "cycle", "discover", "home"),
                getValue = { it.discoverAutoScroll },
                onToggle = { viewModel, checked -> viewModel.setDiscoverAutoScroll(checked) }
            ),
            SettingSpec(
                id = "appearance_discover_show_album_name",
                itemKey = "item_appearance_discover_show_album_name",
                titleRes = R.string.setcat_discover_show_album_name_title,
                subtitleRes = R.string.setcat_discover_show_album_name_subtitle,
                category = SettingsCategory.HOME_NAVIGATION,
                subscreenRoute = Screen.SettingsCategory.createRoute("home_navigation"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("album title", "discover", "carousel", "home"),
                getValue = { it.discoverShowAlbumName },
                onToggle = { viewModel, checked -> viewModel.setDiscoverShowAlbumName(checked) }
            ),
            SettingSpec(
                id = "appearance_discover_show_artist_name",
                itemKey = "item_appearance_discover_show_artist_name",
                titleRes = R.string.setcat_discover_show_artist_name_title,
                subtitleRes = R.string.setcat_discover_show_artist_name_subtitle,
                category = SettingsCategory.HOME_NAVIGATION,
                subscreenRoute = Screen.SettingsCategory.createRoute("home_navigation"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("artist name", "discover", "carousel", "home"),
                getValue = { it.discoverShowArtistName },
                onToggle = { viewModel, checked -> viewModel.setDiscoverShowArtistName(checked) }
            ),
            SettingSpec(
                id = "appearance_discover_show_year",
                itemKey = "item_appearance_discover_show_year",
                titleRes = R.string.setcat_discover_show_year_title,
                subtitleRes = R.string.setcat_discover_show_year_subtitle,
                category = SettingsCategory.HOME_NAVIGATION,
                subscreenRoute = Screen.SettingsCategory.createRoute("home_navigation"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("year", "release year", "discover", "carousel", "home"),
                getValue = { it.discoverShowYear },
                onToggle = { viewModel, checked -> viewModel.setDiscoverShowYear(checked) }
            ),
            SettingSpec(
                id = "appearance_discover_show_play_button",
                itemKey = "item_appearance_discover_show_play_button",
                titleRes = R.string.setcat_discover_show_play_button_title,
                subtitleRes = R.string.setcat_discover_show_play_button_subtitle,
                category = SettingsCategory.HOME_NAVIGATION,
                subscreenRoute = Screen.SettingsCategory.createRoute("home_navigation"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("play button", "discover", "carousel", "quick play", "home"),
                getValue = { it.discoverShowPlayButton },
                onToggle = { viewModel, checked -> viewModel.setDiscoverShowPlayButton(checked) }
            ),
            SettingSpec(
                id = "appearance_discover_show_next_button",
                itemKey = "item_appearance_discover_show_next_button",
                titleRes = R.string.setcat_discover_show_next_button_title,
                subtitleRes = R.string.setcat_discover_show_next_button_subtitle,
                category = SettingsCategory.HOME_NAVIGATION,
                subscreenRoute = Screen.SettingsCategory.createRoute("home_navigation"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("next button", "play next", "discover", "carousel", "home"),
                getValue = { it.discoverShowNextButton },
                onToggle = { viewModel, checked -> viewModel.setDiscoverShowNextButton(checked) }
            ),
            SettingSpec(
                id = "appearance_discover_show_queue_button",
                itemKey = "item_appearance_discover_show_queue_button",
                titleRes = R.string.setcat_discover_show_queue_button_title,
                subtitleRes = R.string.setcat_discover_show_queue_button_subtitle,
                category = SettingsCategory.HOME_NAVIGATION,
                subscreenRoute = Screen.SettingsCategory.createRoute("home_navigation"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("queue button", "add to queue", "discover", "carousel", "home"),
                getValue = { it.discoverShowQueueButton },
                onToggle = { viewModel, checked -> viewModel.setDiscoverShowQueueButton(checked) }
            ),
            SettingSpec(
                id = "appearance_discover_show_bottom_gradient",
                itemKey = "item_appearance_discover_show_bottom_gradient",
                titleRes = R.string.setcat_discover_show_bottom_gradient_title,
                subtitleRes = R.string.setcat_discover_show_bottom_gradient_subtitle,
                category = SettingsCategory.HOME_NAVIGATION,
                subscreenRoute = Screen.SettingsCategory.createRoute("home_navigation"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("bottom gradient", "gradient", "scrim", "discover", "carousel", "home"),
                getValue = { it.discoverShowBottomGradient },
                onToggle = { viewModel, checked -> viewModel.setDiscoverShowBottomGradient(checked) }
            ),
            SettingSpec(
                id = "appearance_discover_show_top_gradient",
                itemKey = "item_appearance_discover_show_top_gradient",
                titleRes = R.string.setcat_discover_show_top_gradient_title,
                subtitleRes = R.string.setcat_discover_show_top_gradient_subtitle,
                category = SettingsCategory.HOME_NAVIGATION,
                subscreenRoute = Screen.SettingsCategory.createRoute("home_navigation"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("top gradient", "gradient", "scrim", "discover", "carousel", "home"),
                getValue = { it.discoverShowTopGradient },
                onToggle = { viewModel, checked -> viewModel.setDiscoverShowTopGradient(checked) }
            ),
            SettingSpec(
                id = "home_discover_gradient_strength",
                itemKey = "item_home_discover_gradient_strength",
                titleRes = R.string.setcat_discover_gradient_strength_label,
                subtitleRes = R.string.setcat_discover_gradient_strength_desc,
                category = SettingsCategory.HOME_NAVIGATION,
                subscreenRoute = Screen.SettingsCategory.createRoute("home_navigation"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("gradient strength", "subtle", "standard", "strong", "scrim", "discover")
            ),
            SettingSpec(
                id = "home_discover_gradient_color",
                itemKey = "item_home_discover_gradient_color",
                titleRes = R.string.setcat_discover_gradient_color_label,
                subtitleRes = R.string.setcat_discover_gradient_color_desc,
                category = SettingsCategory.HOME_NAVIGATION,
                subscreenRoute = Screen.SettingsCategory.createRoute("home_navigation"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("gradient color", "album art palette", "theme background", "discover", "scrim")
            ),

            // --- PLAYBACK CATEGORY ---
            SettingSpec(
                id = "playback_keep_playing",
                itemKey = "item_playback_keep_playing",
                titleRes = R.string.setcat_keep_playing_label,
                subtitleRes = R.string.setcat_keep_playing_desc,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("background", "close app", "swipe away", "recents", "keep playing"),
                getValue = { it.keepPlayingInBackground },
                onToggle = { viewModel, checked -> viewModel.setKeepPlayingInBackground(checked) }
            ),
            SettingSpec(
                id = "playback_battery_optimization",
                itemKey = "item_playback_battery_optimization",
                titleRes = R.string.setcat_battery_optimization_title,
                subtitleRes = R.string.setcat_battery_optimization_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.ACTION,
                keywordsStatic = listOf("battery", "optimization", "doze", "background", "killed", "interrupted")
            ),
            SettingSpec(
                id = "playback_keep_screen_awake",
                itemKey = "item_playback_keep_screen_awake",
                titleRes = R.string.setcat_keep_screen_awake_title,
                subtitleRes = R.string.setcat_keep_screen_awake_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("screen", "awake", "display", "driving", "sleep", "lock"),
                getValue = { it.keepScreenAwakeWhilePlaying },
                onToggle = { viewModel, checked -> viewModel.setKeepScreenAwakeWhilePlaying(checked) }
            ),
            SettingSpec(
                id = "playback_replaygain",
                itemKey = "item_playback_replaygain",
                titleRes = R.string.setcat_replaygain_enable_title,
                subtitleRes = R.string.setcat_replaygain_enable_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("replaygain", "volume", "normalization", "gain", "loudness"),
                getValue = { it.replayGainEnabled },
                onToggle = { viewModel, checked -> viewModel.setReplayGainEnabled(checked) }
            ),
            SettingSpec(
                id = "playback_gain_mode",
                itemKey = "item_playback_gain_mode",
                titleRes = R.string.setcat_gain_mode_label,
                subtitleRes = R.string.setcat_gain_mode_desc,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("gain mode", "replaygain", "album gain", "track gain", "normalization")
            ),
            SettingSpec(
                id = "playback_headset_resume",
                itemKey = "item_playback_headset_resume",
                titleRes = R.string.setcat_headphones_resume_title,
                subtitleRes = R.string.setcat_headphones_resume_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("headphones", "bluetooth", "resume", "reconnect", "earbuds"),
                getValue = { it.resumeOnHeadsetReconnect },
                onToggle = { viewModel, checked -> viewModel.setResumeOnHeadsetReconnect(checked) }
            ),
            SettingSpec(
                id = "playback_bluetooth_autoplay",
                itemKey = "item_playback_bluetooth_autoplay",
                titleRes = R.string.setcat_bluetooth_autoplay_title,
                subtitleRes = R.string.setcat_bluetooth_autoplay_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("bluetooth", "autoplay", "auto play", "connect", "car", "headphones", "speaker"),
                getValue = { it.bluetoothAutoPlay },
                onToggle = { viewModel, checked -> viewModel.setBluetoothAutoPlay(checked) }
            ),
            SettingSpec(
                id = "playback_crossfade",
                itemKey = "item_playback_crossfade",
                titleRes = R.string.setcat_crossfade_label,
                subtitleRes = R.string.setcat_crossfade_desc,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("crossfade", "fade", "transition", "smooth", "blend"),
                getValue = { it.isCrossfadeEnabled },
                onToggle = { viewModel, checked -> viewModel.setCrossfadeEnabled(checked) }
            ),
            SettingSpec(
                id = "playback_crossfade_duration",
                itemKey = "item_playback_crossfade_duration",
                titleRes = R.string.setcat_crossfade_duration,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("crossfade", "duration", "seconds", "fade length", "transition time")
            ),
            SettingSpec(
                id = "playback_smart_crossfade",
                itemKey = "item_playback_smart_crossfade",
                titleRes = R.string.setcat_smart_crossfade_title,
                subtitleRes = R.string.setcat_smart_crossfade_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("smart", "crossfade", "bpm", "tempo", "beat", "dj", "blend"),
                getValue = { it.smartCrossfadeEnabled },
                onToggle = { viewModel, checked -> viewModel.setSmartCrossfadeEnabled(checked) }
            ),
            SettingSpec(
                id = "playback_play_pause_fade_duration",
                itemKey = "item_playback_play_pause_fade_duration",
                titleRes = R.string.setcat_play_pause_fade_duration,
                subtitleRes = R.string.setcat_play_pause_fade_duration_desc,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf(
                    "fade", "fade in", "fade out", "play", "pause", "volume",
                    "disable fade", "instant", "duration"
                )
            ),
            SettingSpec(
                id = "playback_speed",
                itemKey = "item_playback_speed",
                titleRes = R.string.setcat_playback_speed,
                subtitleRes = R.string.playback_speed_description,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf(
                    "speed", "tempo", "rate", "faster", "slower", "podcast", "audiobook", "custom", "exact"
                )
            ),
            SettingSpec(
                id = "playback_audio_output_mode",
                itemKey = "item_playback_audio_output_mode",
                titleRes = R.string.setcat_audio_output_mode_title,
                subtitleRes = R.string.setcat_audio_output_mode_description,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf(
                    "audio", "output", "direct", "hifi", "high fidelity", "pcm", "float",
                    "quality", "lossless", "bit-perfect", "bitperfect", "usb", "dac"
                )
            ),
            SettingSpec(
                id = "playback_persistent_shuffle",
                itemKey = "item_playback_persistent_shuffle",
                titleRes = R.string.setcat_persistent_shuffle_title,
                subtitleRes = R.string.setcat_persistent_shuffle_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("shuffle", "remember", "persist", "random"),
                getValue = { it.persistentShuffleEnabled },
                onToggle = { viewModel, checked -> viewModel.setPersistentShuffleEnabled(checked) }
            ),
            SettingSpec(
                id = "playback_show_queue_history",
                itemKey = "item_playback_show_queue_history",
                titleRes = R.string.setcat_show_queue_history_title,
                subtitleRes = R.string.setcat_show_queue_history_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("queue", "history", "previous songs", "played"),
                getValue = { it.showQueueHistory },
                onToggle = { viewModel, checked -> viewModel.setShowQueueHistory(checked) }
            ),
            SettingSpec(
                id = "playback_multi_queue_lru_cap",
                itemKey = "item_playback_multi_queue_lru_cap",
                titleRes = R.string.setcat_multi_queue_lru_cap_label,
                subtitleRes = R.string.setcat_multi_queue_lru_cap_desc,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("multi queue", "multiple queues", "retention", "limit", "cap", "pinned", "unlimited")
            ),
            SettingSpec(
                id = "playback_play_next_mode",
                itemKey = "item_playback_play_next_mode",
                titleRes = R.string.setcat_play_next_mode_label,
                subtitleRes = R.string.setcat_play_next_mode_desc,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("play next", "next", "sequential", "queue order", "after playing", "tap", "long press")
            ),
            SettingSpec(
                id = "playback_explore_search_tap",
                itemKey = "item_playback_explore_search_tap",
                titleRes = R.string.setcat_explore_search_tap_label,
                subtitleRes = R.string.setcat_explore_search_tap_desc,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("explore", "search", "tap", "ask", "queue", "multi queue")
            ),
            SettingSpec(
                id = "playback_folder_live_sync",
                itemKey = "item_playback_folder_live_sync",
                titleRes = R.string.setcat_folder_live_sync_title,
                subtitleRes = R.string.setcat_folder_live_sync_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("live sync", "folder", "playlist", "snapshot", "multi queue"),
                getValue = { it.folderPlaylistLiveSyncDefault },
                onToggle = { viewModel, checked -> viewModel.setFolderPlaylistLiveSyncDefault(checked) }
            ),
            SettingSpec(
                id = "playback_per_queue_speed",
                itemKey = "item_playback_per_queue_speed",
                titleRes = R.string.setcat_per_queue_speed_title,
                subtitleRes = R.string.setcat_per_queue_speed_subtitle,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("playback speed", "per queue", "remember speed", "multi queue"),
                getValue = { it.perQueuePlaybackSpeedEnabled },
                onToggle = { viewModel, checked -> viewModel.setPerQueuePlaybackSpeedEnabled(checked) }
            ),
            SettingSpec(
                id = "playback_queue_finish_action",
                itemKey = "item_playback_queue_finish_action",
                titleRes = R.string.setcat_queue_finish_action_label,
                subtitleRes = R.string.setcat_queue_finish_action_desc,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("queue finish", "chaining", "auto resume", "next queue", "multi queue")
            ),
            SettingSpec(
                id = "playback_resume_tile_action",
                itemKey = "item_playback_resume_tile_action",
                titleRes = R.string.setcat_resume_tile_action_label,
                subtitleRes = R.string.setcat_resume_tile_action_desc,
                category = SettingsCategory.PLAYBACK,
                subscreenRoute = Screen.SettingsCategory.createRoute("playback"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("quick settings", "tile", "resume queue", "picker", "play pause")
            ),

            // --- CONNECTED DEVICES & CASTING CATEGORY ---
            SettingSpec(
                id = "connected_chromecast_enabled",
                itemKey = "item_connected_chromecast_enabled",
                titleRes = R.string.setcat_chromecast_enabled_title,
                subtitleRes = R.string.setcat_chromecast_enabled_subtitle,
                category = SettingsCategory.CONNECTED_DEVICES,
                subscreenRoute = Screen.SettingsCategory.createRoute("connected_devices"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("chromecast", "cast", "google cast", "speaker", "tv", "wireless", "output"),
                getValue = { it.chromecastEnabled },
                onToggle = { viewModel, checked -> viewModel.setChromecastEnabled(checked) }
            ),
            SettingSpec(
                id = "connected_android_auto_enabled",
                itemKey = "item_connected_android_auto_enabled",
                titleRes = R.string.setcat_android_auto_enabled_title,
                subtitleRes = R.string.setcat_android_auto_enabled_subtitle,
                category = SettingsCategory.CONNECTED_DEVICES,
                subscreenRoute = Screen.SettingsCategory.createRoute("connected_devices"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("android auto", "car", "driving", "gearhead", "vehicle"),
                getValue = { it.androidAutoEnabled },
                onToggle = { viewModel, checked -> viewModel.setAndroidAutoEnabled(checked) }
            ),
            SettingSpec(
                id = "playback_android_auto_offline",
                itemKey = "item_playback_android_auto_offline",
                titleRes = R.string.setcat_android_auto_offline_only_title,
                subtitleRes = R.string.setcat_android_auto_offline_only_subtitle,
                category = SettingsCategory.CONNECTED_DEVICES,
                subscreenRoute = Screen.SettingsCategory.createRoute("connected_devices"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("android auto", "car", "offline", "driving", "gearhead"),
                getValue = { it.androidAutoOfflineOnly },
                onToggle = { viewModel, checked -> viewModel.setAndroidAutoOfflineOnly(checked) }
            ),

            // --- BEHAVIOR CATEGORY ---
            SettingSpec(
                id = "behavior_folder_back_gesture",
                itemKey = "item_behavior_folder_back_gesture",
                titleRes = R.string.setcat_folder_back_gesture_title,
                subtitleRes = R.string.setcat_folder_back_gesture_subtitle,
                category = SettingsCategory.BEHAVIOR,
                subscreenRoute = Screen.SettingsCategory.createRoute("behavior"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("back gesture", "folders", "navigation", "system back"),
                getValue = { it.folderBackGestureNavigation },
                onToggle = { viewModel, checked -> viewModel.setFolderBackGestureNavigation(checked) }
            ),
            SettingSpec(
                id = "behavior_tap_bg_closes",
                itemKey = "item_behavior_tap_bg_closes",
                titleRes = R.string.setcat_tap_bg_closes_title,
                subtitleRes = R.string.setcat_tap_bg_closes_subtitle,
                category = SettingsCategory.BEHAVIOR,
                subscreenRoute = Screen.SettingsCategory.createRoute("behavior"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("tap", "background", "close player", "gesture", "dismiss"),
                getValue = { it.tapBackgroundClosesPlayer },
                onToggle = { viewModel, checked -> viewModel.setTapBackgroundClosesPlayer(checked) }
            ),
            SettingSpec(
                id = "behavior_mini_swipe_skip",
                itemKey = "item_behavior_mini_swipe_skip",
                titleRes = R.string.setcat_mini_player_swipe_to_skip_title,
                subtitleRes = R.string.setcat_mini_player_swipe_to_skip_subtitle,
                category = SettingsCategory.BEHAVIOR,
                subscreenRoute = Screen.SettingsCategory.createRoute("behavior"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf(
                    "mini player", "miniplayer", "swipe", "skip", "next song", "previous song", "swipe down", "dismiss", "gesture"
                ),
                getValue = { it.miniPlayerSwipeToSkip },
                onToggle = { viewModel, checked -> viewModel.setMiniPlayerSwipeToSkip(checked) }
            ),
            SettingSpec(
                id = "behavior_autoplay_skip",
                itemKey = "item_behavior_autoplay_skip",
                titleRes = R.string.setcat_autoplay_on_skip_title,
                subtitleRes = R.string.setcat_autoplay_on_skip_subtitle,
                category = SettingsCategory.BEHAVIOR,
                subscreenRoute = Screen.SettingsCategory.createRoute("behavior"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("autoplay", "auto play", "skip", "next song", "previous song", "paused", "resume"),
                getValue = { it.autoplayOnSkip },
                onToggle = { viewModel, checked -> viewModel.setAutoplayOnSkip(checked) }
            ),
            SettingSpec(
                id = "behavior_previous_button",
                itemKey = "item_behavior_previous_button",
                titleRes = R.string.setcat_previous_button_title,
                subtitleRes = R.string.setcat_previous_button_description,
                category = SettingsCategory.BEHAVIOR,
                subscreenRoute = Screen.SettingsCategory.createRoute("behavior"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf(
                    "previous", "previous song", "previous track", "rewind", "back", "skip back", "restart", "replay", "button"
                )
            ),
            SettingSpec(
                id = "behavior_swipe_to_queue",
                itemKey = "item_behavior_swipe_to_queue",
                titleRes = R.string.setcat_swipe_to_queue_title,
                subtitleRes = R.string.setcat_swipe_to_queue_description,
                category = SettingsCategory.BEHAVIOR,
                subscreenRoute = Screen.SettingsCategory.createRoute("behavior"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("swipe", "gesture", "queue", "add to queue", "play next", "song list", "playlist")
            ),
            SettingSpec(
                id = "behavior_song_tap_action",
                itemKey = "item_behavior_song_tap_action",
                titleRes = R.string.setcat_song_tap_action_title,
                subtitleRes = R.string.setcat_song_tap_action_description,
                category = SettingsCategory.BEHAVIOR,
                subscreenRoute = Screen.SettingsCategory.createRoute("behavior"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf(
                    "tap", "song tap", "play now", "play next", "add to queue", "ask",
                    "queue", "song list", "playlist"
                )
            ),
            SettingSpec(
                id = "behavior_haptics",
                itemKey = "item_behavior_haptics",
                titleRes = R.string.setcat_haptic_feedback_title,
                subtitleRes = R.string.setcat_haptic_feedback_subtitle,
                category = SettingsCategory.BEHAVIOR,
                subscreenRoute = Screen.SettingsCategory.createRoute("behavior"),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("vibration", "haptic", "feedback", "buzz"),
                getValue = { it.hapticsEnabled },
                onToggle = { viewModel, checked -> viewModel.setHapticsEnabled(checked) }
            ),

            // --- BACKUP & RESTORE CATEGORY ---
            SettingSpec(
                id = "backup_export",
                itemKey = "item_backup_export",
                titleRes = R.string.setcat_export_backup_title,
                category = SettingsCategory.BACKUP_RESTORE,
                subscreenRoute = Screen.SettingsCategory.createRoute("backup_restore"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("backup", "export", "save", "pxpl", "transfer")
            ),
            SettingSpec(
                id = "backup_import",
                itemKey = "item_backup_import",
                titleRes = R.string.setcat_import_backup_title,
                subtitleRes = R.string.setcat_import_backup_subtitle,
                category = SettingsCategory.BACKUP_RESTORE,
                subscreenRoute = Screen.SettingsCategory.createRoute("backup_restore"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("restore", "import", "backup", "recover")
            ),

            // --- DEVELOPER & EXPERIMENTAL CATEGORY ---
            SettingSpec(
                id = "developer_experimental",
                itemKey = "item_developer_experimental",
                titleRes = R.string.setcat_experimental_title,
                subtitleRes = R.string.setcat_experimental_subtitle,
                category = SettingsCategory.DEVELOPER,
                subscreenRoute = Screen.Experimental.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("experimental", "labs", "tweaks", "beta")
            ),
            SettingSpec(
                id = "experimental_delay_all",
                itemKey = "item_experimental_delay_all",
                titleRes = R.string.presentation_batch_f_exp_delay_everything_title,
                subtitleRes = R.string.presentation_batch_f_exp_delay_everything_subtitle,
                category = SettingsCategory.DEVELOPER,
                subscreenRoute = Screen.Experimental.createRoute(),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("experimental", "delay", "player", "sheet", "performance", "loading"),
                getValue = { it.fullPlayerLoadingTweaks.delayAll },
                onToggle = { viewModel, checked -> viewModel.setDelayAllFullPlayerContent(checked) }
            ),
            SettingSpec(
                id = "experimental_delay_album",
                itemKey = "item_experimental_delay_album",
                titleRes = R.string.presentation_batch_f_exp_album_carousel_title,
                subtitleRes = R.string.presentation_batch_f_exp_album_carousel_subtitle,
                category = SettingsCategory.DEVELOPER,
                subscreenRoute = Screen.Experimental.createRoute(),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("experimental", "delay", "album carousel", "player"),
                getValue = { it.fullPlayerLoadingTweaks.delayAlbumCarousel },
                onToggle = { viewModel, checked -> viewModel.setDelayAlbumCarousel(checked) }
            ),
            SettingSpec(
                id = "experimental_delay_metadata",
                itemKey = "item_experimental_delay_metadata",
                titleRes = R.string.presentation_batch_f_exp_song_metadata_title,
                subtitleRes = R.string.presentation_batch_f_exp_song_metadata_subtitle,
                category = SettingsCategory.DEVELOPER,
                subscreenRoute = Screen.Experimental.createRoute(),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("experimental", "delay", "metadata", "song title"),
                getValue = { it.fullPlayerLoadingTweaks.delaySongMetadata },
                onToggle = { viewModel, checked -> viewModel.setDelaySongMetadata(checked) }
            ),
            SettingSpec(
                id = "experimental_delay_progress",
                itemKey = "item_experimental_delay_progress",
                titleRes = R.string.presentation_batch_f_exp_progress_bar_title,
                subtitleRes = R.string.presentation_batch_f_exp_progress_bar_subtitle,
                category = SettingsCategory.DEVELOPER,
                subscreenRoute = Screen.Experimental.createRoute(),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("experimental", "delay", "progress bar", "seekbar"),
                getValue = { it.fullPlayerLoadingTweaks.delayProgressBar },
                onToggle = { viewModel, checked -> viewModel.setDelayProgressBar(checked) }
            ),
            SettingSpec(
                id = "experimental_delay_controls",
                itemKey = "item_experimental_delay_controls",
                titleRes = R.string.presentation_batch_f_exp_playback_controls_title,
                subtitleRes = R.string.presentation_batch_f_exp_playback_controls_subtitle,
                category = SettingsCategory.DEVELOPER,
                subscreenRoute = Screen.Experimental.createRoute(),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("experimental", "delay", "controls", "buttons"),
                getValue = { it.fullPlayerLoadingTweaks.delayControls },
                onToggle = { viewModel, checked -> viewModel.setDelayControls(checked) }
            ),
            SettingSpec(
                id = "experimental_placeholders",
                itemKey = "item_experimental_placeholders",
                titleRes = R.string.presentation_batch_f_exp_use_placeholders_title,
                subtitleRes = R.string.presentation_batch_f_exp_use_placeholders_subtitle,
                category = SettingsCategory.DEVELOPER,
                subscreenRoute = Screen.Experimental.createRoute(),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("experimental", "placeholders", "skeleton", "shimmer"),
                getValue = { it.fullPlayerLoadingTweaks.showPlaceholders },
                onToggle = { viewModel, checked -> viewModel.setFullPlayerPlaceholders(checked) }
            ),
            SettingSpec(
                id = "experimental_trigger_mode",
                itemKey = "item_experimental_trigger_mode",
                titleRes = R.string.presentation_batch_f_exp_step3_trigger_header,
                category = SettingsCategory.DEVELOPER,
                subscreenRoute = Screen.Experimental.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("experimental", "trigger", "drag release", "threshold", "player")
            ),
            SettingSpec(
                id = "experimental_appear_threshold",
                itemKey = "item_experimental_appear_threshold",
                titleRes = R.string.presentation_batch_f_exp_expand_threshold_title,
                subtitleRes = R.string.presentation_batch_f_exp_expand_threshold_subtitle,
                category = SettingsCategory.DEVELOPER,
                subscreenRoute = Screen.Experimental.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("experimental", "threshold", "expand", "appear", "player")
            ),
            SettingSpec(
                id = "experimental_apply_on_close",
                itemKey = "item_experimental_apply_on_close",
                titleRes = R.string.presentation_batch_f_exp_apply_on_close_title,
                subtitleRes = R.string.presentation_batch_f_exp_apply_on_close_subtitle,
                category = SettingsCategory.DEVELOPER,
                subscreenRoute = Screen.Experimental.createRoute(),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("experimental", "placeholders", "collapse", "close"),
                getValue = { it.fullPlayerLoadingTweaks.applyPlaceholdersOnClose },
                onToggle = { viewModel, checked -> viewModel.setFullPlayerPlaceholdersOnClose(checked) }
            ),
            SettingSpec(
                id = "experimental_close_threshold",
                itemKey = "item_experimental_close_threshold",
                titleRes = R.string.presentation_batch_f_exp_close_threshold_title,
                subtitleRes = R.string.presentation_batch_f_exp_close_threshold_subtitle,
                category = SettingsCategory.DEVELOPER,
                subscreenRoute = Screen.Experimental.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("experimental", "close threshold", "collapse", "placeholders")
            ),
            SettingSpec(
                id = "experimental_transparent_placeholders",
                itemKey = "item_experimental_transparent_placeholders",
                titleRes = R.string.presentation_batch_f_exp_transparent_placeholders_title,
                subtitleRes = R.string.presentation_batch_f_exp_transparent_placeholders_subtitle,
                category = SettingsCategory.DEVELOPER,
                subscreenRoute = Screen.Experimental.createRoute(),
                type = SettingType.SWITCH,
                keywordsStatic = listOf("experimental", "transparent", "placeholders", "invisible"),
                getValue = { it.fullPlayerLoadingTweaks.transparentPlaceholders },
                onToggle = { viewModel, checked -> viewModel.setTransparentPlaceholders(checked) }
            ),
            SettingSpec(
                id = "developer_daily_mix",
                itemKey = "item_developer_daily_mix",
                titleRes = R.string.setcat_force_daily_mix_title,
                subtitleRes = R.string.setcat_force_daily_mix_subtitle,
                category = SettingsCategory.DEVELOPER,
                subscreenRoute = Screen.SettingsCategory.createRoute("developer"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("daily mix", "regenerate", "playlist")
            ),
            SettingSpec(
                id = "developer_stats_regen",
                itemKey = "item_developer_stats_regen",
                titleRes = R.string.setcat_force_stats_title,
                subtitleRes = R.string.setcat_force_stats_subtitle,
                category = SettingsCategory.DEVELOPER,
                subscreenRoute = Screen.SettingsCategory.createRoute("developer"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("statistics", "stats", "recalculate", "listening")
            ),
            SettingSpec(
                id = "developer_palette_regen",
                itemKey = "item_developer_palette_regen",
                titleRes = R.string.setcat_force_palette_title,
                subtitleRes = R.string.setcat_force_palette_subtitle,
                category = SettingsCategory.DEVELOPER,
                subscreenRoute = Screen.SettingsCategory.createRoute("developer"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("palette", "regenerate", "colors", "album art")
            ),
            SettingSpec(
                id = "developer_test_setup",
                itemKey = "item_developer_test_setup",
                titleRes = R.string.setcat_test_setup_title,
                subtitleRes = R.string.setcat_test_setup_subtitle,
                category = SettingsCategory.DEVELOPER,
                subscreenRoute = Screen.SettingsCategory.createRoute("developer"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("onboarding", "setup", "first run", "welcome")
            ),
            SettingSpec(
                id = "developer_test_crash",
                itemKey = "item_developer_test_crash",
                titleRes = R.string.setcat_trigger_crash_title,
                subtitleRes = R.string.setcat_trigger_crash_subtitle,
                category = SettingsCategory.DEVELOPER,
                subscreenRoute = Screen.SettingsCategory.createRoute("developer"),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("crash", "test", "diagnostics", "debug")
            ),

            // --- EQUALIZER & DEVICE ---
            SettingSpec(
                id = "equalizer_main",
                itemKey = "item_equalizer_main",
                titleRes = R.string.settings_category_equalizer_title,
                subtitleRes = R.string.settings_category_equalizer_subtitle,
                category = SettingsCategory.EQUALIZER,
                subscreenRoute = Screen.Equalizer.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("equalizer", "eq", "bass", "treble", "bands", "frequencies", "presets")
            ),
            SettingSpec(
                id = "device_capabilities",
                itemKey = "item_device_capabilities",
                titleRes = R.string.settings_category_device_capabilities_title,
                subtitleRes = R.string.settings_category_device_capabilities_subtitle,
                category = SettingsCategory.DEVICE_CAPABILITIES,
                subscreenRoute = Screen.DeviceCapabilities.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("device", "audio output", "capabilities", "formats", "hardware")
            ),
            SettingSpec(
                id = "device_capabilities_performance_diagnostics",
                itemKey = "item_device_capabilities_performance_diagnostics",
                titleRes = R.string.device_capabilities_advanced_diagnostics_title,
                subtitleRes = R.string.device_capabilities_advanced_diagnostics_description,
                category = SettingsCategory.DEVICE_CAPABILITIES,
                subscreenRoute = Screen.DeviceCapabilities.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("performance", "diagnostics", "lag", "stall", "report", "beta", "debug")
            ),

            // --- ABOUT & UPDATES ---
            SettingSpec(
                id = "about_app",
                itemKey = "item_about_app",
                titleRes = R.string.setcat_about_pixelplayer_title,
                subtitleRes = R.string.setcat_about_pixelplayer_subtitle,
                category = SettingsCategory.ABOUT,
                subscreenRoute = Screen.About.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("version", "credits", "about", "info", "app")
            ),
            SettingSpec(
                id = "updates",
                itemKey = "item_updates",
                titleRes = R.string.updates_title,
                subtitleRes = R.string.updates_settings_subtitle,
                category = SettingsCategory.ABOUT,
                subscreenRoute = Screen.Updates.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("update", "upgrade", "version", "alpha", "stable", "github", "releases")
            ),
            SettingSpec(
                id = "updates_channel",
                itemKey = "item_updates_channel",
                titleRes = R.string.updates_channel_title,
                subtitleRes = R.string.updates_channel_stable_description,
                category = SettingsCategory.ABOUT,
                subscreenRoute = Screen.Updates.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("update channel", "stable", "alpha", "release channel", "branch")
            ),
            SettingSpec(
                id = "updates_auto_check",
                itemKey = "item_updates_auto_check",
                titleRes = R.string.updates_auto_check_title,
                subtitleRes = R.string.updates_auto_check_subtitle,
                category = SettingsCategory.ABOUT,
                subscreenRoute = Screen.Updates.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("auto check", "automatic updates", "check for updates", "notification")
            ),
            SettingSpec(
                id = "about_licenses",
                itemKey = "item_about_licenses",
                titleRes = R.string.about_licenses_title,
                subtitleRes = R.string.about_licenses_subtitle,
                category = SettingsCategory.ABOUT,
                subscreenRoute = Screen.Licenses.createRoute(),
                type = SettingType.NAVIGABLE_CARD,
                keywordsStatic = listOf("licenses", "open source", "third party", "notices", "attribution", "fonts")
            )
        )
    }
}
