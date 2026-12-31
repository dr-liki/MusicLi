# Changelog

All notable changes to PixelPlayerOSS will be documented in this file.

## [Unreleased]

## [1.9.0] - 2026-12-31

### Summary
MusicLi `1.9.0` is a stable release consolidating five alpha updates (`v1.8.6`–`v1.8.10`) alongside the new **Playlists toolbar cycling filter button**:
- **Library Navigation, Search & Source Filtering**: Moved **Search** from bottom navigation into the **Library** top bar (expanding inline search box with Back arrow, hiding the bottom bar while active, recent searches with clear option, migrating `LaunchTab.SEARCH` → `LIBRARY`) and promoted **Genre** to a dedicated Library tab; aligned Library tab bar height and vertical spacing above/below the Shuffle button row; added an independent **Liked** toolbar source filter cycle (`All → JioSaavn → Offline → Online → All` with JioSaavn icon) and replaced **Playlists** filter chips with a matching toolbar cycling filter button covering `All` plus populated categories (`Local`, `JioSaavn`, `Navidrome`, `Jellyfin`, `Smart`, `Smart Mix`, `Mix`).
- **Upgraded Explore & Language Customization**: Added full-screen **See All** (`FeedWall` collapsing cover-collage header, `FeedMosaic` ↔ List toggle, search/sort, pagination, right-arrow buttons on Artists and Search shelves), multi-select language chips (adding Malayalam, Marathi, Bengali, and Gujarati), a customizable **Default "All" feed languages** reorderable dialog in Explore settings (default `tamil,telugu,kannada,hindi,english,punjabi`), dynamic JioSaavn home shelves, paged song columns & podium, **Moods & Vibes** placed at the bottom of the home feed, disk TTL caching (`ExploreCacheStore`), instant play-first resolution, and 2-row Explore detail sheet action headers (`Play` / `Shuffle` / `Search` on row 1, `Add to playlist` / `Download all` on row 2).
- **Online Cover Art & Artist Image Pickers + Streamlined Metadata**: Added dedicated **Online** cover art picking inside **Edit Song** (2×2 **Cover art options** grid: `Change` / `Online`, `Export` / `Delete`), moved optional metadata below Lyrics while keeping standalone Composer & Year above Lyrics, fixed online artist image search opening directly and applying cleanly, removed **MusicBrainz** from Edit Song tag search and Cover Art Archive (keeping embedded `mb_*_id` tags and ListenBrainz lookup), and fixed **Deezer** error handling with a playlist-track fallback for geo-blocked regions.
- **Persistent Explore Likes, Playlist Source Badges & Focused Feature Set**: Added Room `v11 → v12` (`streamed_favorites`, `MIGRATION_11_12`, `.pxpl` backup/restore) so the **Like** button inside `ExploreSongInfoSheet` persists JioSaavn tracks across restarts; added dynamic `PlaylistSourceTag` badges on playlist list & grid cards (preserving `Playlist.source` for M3U/backup compatibility); converted Explore `"Save as playlist"` to `"Add to playlist"` using `PlaylistBottomSheet`; fixed abrupt-close queue loss and active-queue reordering forks; and removed **Browse & Discover** 2×2 buttons, **AutoMix / DJ Mix**, **Animated Artwork / Canvas**, **Fluid Artwork Background**, and **Mix Exclusions**.

### Added
- **Playlists Toolbar Cycling Filter Button (`ProviderSource`, `PlaylistViewModel`, `LibraryActionRow`, `LibraryScreen`, `LibraryMediaTabs`)**: Replaced the Playlists `LazyRow` filter chip bar with an expressive cycling icon button left of Sort showing `All` plus populated `PlaylistSourceTag` categories (`Local`, `JioSaavn`, `Navidrome`, `Jellyfin`, `Smart`, `Smart Mix`, `Mix`, reserved `YouTube`) with category-specific icons and tooltips; keeps `PlaylistSourceBadge` pills on list and grid cards, scopes multi-select "Select All" to filtered playlists, stays in memory (resets to `All` on restart), and auto-resets if a category becomes empty.
- **Independent Liked Source Filter Button (`LikedSourceFilter`, `LibraryActionRow`, `LibraryViewModel`)**: Added `All → JioSaavn → Offline → Online → All` cycling with custom `ic_jiosaavn` icon left of Sort on the Liked tab, independent from Songs/Albums/Artists storage filters, and removed the Liked chip bar.
- **Room `v12` Streamed Favorites (`StreamedFavoriteEntity`, `StreamedFavoriteDao`, `MIGRATION_11_12`, `FavoritesModuleHandler`)**: Persists liked JioSaavn tracks from `ExploreSongInfoSheet` across app restarts and includes them in `.pxpl` backup/restore.
- **Dynamic Playlist Source Badges (`PlaylistSourceTag`, `MixPreferences`)**: Displays `Local`, `JioSaavn`, `Navidrome`, `Jellyfin`, `Smart`, `Smart Mix` (over `Mix`), and `Mix` (multi-provider) pills on playlist list and grid cards without altering stored `Playlist.source`.
- **Explore Upgrades (`ExploreSeeAllScreen`, `ExploreMoodsGrid`, `ExploreCacheStore`, `DefaultExploreLanguagesDialog`)**: Added collapsing-header `FeedWall`/`FeedMosaic` See All screen with Mosaic ↔ List toggle, multi-select language chips, reorderable **Default "All" feed languages** setting (`explore_default_all_languages`, ordered cache key `all:<csv>`), dynamic JioSaavn shelves, Moods & Vibes section moved to the bottom of Explore home, and disk TTL caching.
- **Online Cover Art & Artist Image Pickers**: Added standalone **Online** cover art selection in `EditSongSheet` (reorganized into `"Cover art options"` heading + 2×2 grid) and fixed online artist image selection directly from Artist details.

### Changed & Removed
- **Library Search & Genre Tab**: Moved Search to an expanding Library top-bar button (with Back arrow, recent searches + clear, and hidden bottom bar while searching) and moved Genre into the Library tabs.
- **Explore Detail Top Actions & Add to Playlist**: Reorganized playlist, album, and artist detail top boxes into 2 rows (`Play` / `Shuffle` / `Search` and `Add to playlist` / `Download all`, inline filter hidden until Search tapped); reverted `ExplorePlaylistPocketSheet` back to `PlaylistBottomSheet`, swapped Album/Playlist card styles (keeping badges), and removed redundant Explore save/duplicate dialogs and dead `"Prompt before saving"` setting (Queue `"Save as playlist"` remains).
- **Focused Scope Cleanup**: Removed **Browse & Discover** 2×2 buttons/sheets, **AutoMix / DJ Mix** (`MixEditorScreen`, beat/waveform analysis; kept Crossfade, Smart Crossfade, Smart Mix, Daily Mix, and `MIGRATION_10_11` / nullable `mixJson`), **Animated Artwork / Canvas** and **Fluid Artwork Background** (kept Synced Music Videos), **Mix Exclusions** (songs/albums/preferences/generators), and **MusicBrainz** from Edit Song online tag search and Cover Art Archive (embedded `mb_*_id` tags & ListenBrainz preserved).

### Fixed
- **Default `"All"` Feed Languages Dialog Crash (`ExploreDownloadsScreen`)**: Fixed `IllegalStateException` caused by nesting `.verticalScroll(rememberScrollState())` inside `MusicLiDialog`.
- **Queue Loss & Reorder Forking**: Fixed active queues, recent edits, and playback position vanishing on sudden app termination, and ensured reordering songs inside an active queue updates the same saved queue instead of spawning a duplicate custom queue (while keeping reordering blocked on locked queues).
- **Online Artist Image Search & Edit Song Metadata Save**: Fixed Artist online image button requiring an extra song-edit step and turning blank on selection; fixed occasional save errors when saving online metadata edits.
- **Deezer Geo-Block Fallback (`OnlineTagSearchRepository`, `DeezerApiService`)**: Fixed HTTP 200 `error` payloads and nullable `data` handling, added `/search/playlist` → `/playlist/{id}/tracks` fallback (top 3 playlists, 50 tracks each, 5s timeout, min score 48), and surfaced `"Unavailable in your region"` when blocked and fallback is empty.
- **Explore Bugs & Multi-Author Filtering**: Fixed Trending 1% download ring, detail sheet Retry closing the sheet, `loadFeed` race, hardcoded year badge and `320 kbps` label, duplicate-save cancel, `popularPlaylists` cache/prefetch gaps, slow sequential `resolvePlayableQueue`, swallowed download errors, and empty multi-author chips in Explore Artists.
- **Library Spacing & Tab Height**: Fixed Library tab bar height to align with the lower border of the Shuffle button row and matched vertical spacing above and below the Shuffle row.

## [1.8.5] - 2026-12-24

### Summary
MusicLi `1.8.5` is a stable release consolidating four alpha updates (`v1.8.1`–`v1.8.4`) and fixing Explore tracks disappearing inside saved and local playlists (including full `.pxpl` backup/restore support):
- **Explore Playlist Fix & Full Backup/Restore Compatibility**: Wired `PlaybackStatsRepository` and `ExploreRepository` into `MusicRepositoryImpl` via Hilt so Explore (`saavn_*`) track snapshots persist and display inside both saved Explore playlists and local playlists; added automatic online backfill when opening previously saved playlists; raised `MAX_STREAMED_SNAPSHOTS` to `5,000` while exempting playlist-referenced snapshots from eviction; resolved stream URLs before adding tracks via `PlaylistBottomSheet`; and updated `.pxpl` backup/restore (`PlaylistsModuleHandler`) to include `source = "EXPLORE"` playlists, preserve `saavn_*` IDs across restore, and bundle/restore referenced `streamedSongSnapshots`.
- **Online Tag Search, Year Metadata & Animated Canvas (`v1.8.1`)**: Added multi-source **Edit Song** metadata search (`iTunes`, `JioSaavn`, `MusicBrainz` + Cover Art Archive, `Deezer`) with persisted `Save language as genre` toggle, dedicated **Year** tag editing, Apple Music Motion canvas (`1:1` Classic/Kinetic/Studio Dock, `9:16` Expressive, Wi-Fi-only toggle), and offline **FluidArtworkBackground** under Online Services.
- **Upstream PixelPlayerOSS Sync (`v1.8.2`–`v1.8.3`)**: Synced 20 upstream PRs plus **#268 Playlist Mix** DJ-style transitions (`MixEditorScreen`, beat/waveform analysis, Room DB `v10 → v11` `MIGRATION_10_11`), **#331** Bluetooth auto-play & Quick Settings Play tile, **#356** custom playlist cover colors, **#361** Classic full-player Equalizer shortcut, and **#351** `SongTapAction` across detail/search/stats screens (preserving Multi-Queue).
- **Explore Melodify Enhancements, Playlist Actions, Deep Links & Radio (`v1.8.3`–`v1.8.4`)**: Added **Popular Playlists** shelf, compact **Recent Search Chips**, live in-album/in-playlist filtering, Artist sort chips (`Popular`, `A–Z`, `Year`), **2×2 MD3 Explore Playlist action grid** (`Play`, `Download all`, `Shuffle`, `Save as playlist` with offline artwork saving, duplicate check, snackbar `Open`, and optional **Prompt before saving playlists** toggle), **JioSaavn deep link handling** (`webapi.get` + slug-search fallback), **Start Radio** in `SongInfoBottomSheet`, and automatic non-repeating queue replenishment at `≤ 2` tracks remaining.

### Fixed
- **Empty Explore / Saved Playlists (`AppModule`, `MusicRepositoryImpl`, `PlaylistViewModel`)**: Fixed `AppModule.provideMusicRepository(...)` omitting `playbackStatsRepository` and `exploreRepository` (which caused `saveStreamedSongSnapshots(...)` to silently no-op and `getSongsByIds(...)` to omit every `saavn_*` track). `PlaylistViewModel.loadPlaylistDetails` now resolves via `getSongsByIdsOnce(...)` (preserving manual order) so existing playlists backfill missing Explore metadata automatically.
- **Streamed Snapshot Eviction (`PlaybackStatsRepository`, `StatsDao`)**: Raised `MAX_STREAMED_SNAPSHOTS` from `1,000` to `5,000` and exempted snapshots referenced by user playlists from LRU pruning (chunked SQLite deletes to stay below the 999 bind-variable limit).
- **Explore Playlist Picker URL Resolution (`ExploreScreen`)**: Resolved playable stream URLs at preferred bitrate before passing Explore songs to `PlaylistBottomSheet`.
- **Explore Playlist Backup & Restore (`PlaylistsModuleHandler`)**: Included `EXPLORE` playlists in `.pxpl` exports, kept `saavn_*` IDs intact during `resolvePlaylists(...)`, and exported/restored referenced `streamedSongSnapshots` so restored Explore playlists keep full metadata and artwork offline.

## [1.8.0] - 2026-12-22

### Summary
MusicLi `1.8.0` consolidates nine alpha iterations (`v1.7.1`–`v1.7.9`) into a major release across audio editing, Now Playing layouts, synced video playback, Explore, Home surfaces, and Android Auto:
- **MD3 Expressive Audio Cutter & Effects Editor**: Open **Audio cutter** directly from **Song Info** (above **Set as sound**) on local songs and downloaded offline cloud tracks to trim/cut with anti-click fades, preview and apply stereo Cera DSP effects, export to `M4A 128`, `M4A 320`, or `FLAC lossless`, and save as a new file (default `_edit` / `(edit)` with editable name and metadata, preserving tags, cover art, and lyrics) or replace the original.
- **New Now Playing Layouts & Expressive Full-Bleed Art**: Added **Expressive**, **Kinetic**, and **Studio Dock** layouts alongside **Classic**, full-bleed zoomed and progressively blurred artwork in **Expressive** with horizontal swipe-to-skip and transparent top-bar controls, a **Studio Dock** 3-object dynamic layout with Classic-sized transport and centered `16:9`-seeded video slot, and persistent `9:16` backdrop mode across track changes with blurred artwork fallback while loading.
- **Upgraded Synced Video Engine & Fullscreen Resize Modes**: Integrated the Flow-based YouTube extraction ladder (`VISIONOS`, guarded `WEB`/`MWEB` PoToken + SABR with Brotli decoding, `TV_TIZEN`, `ANDROID_VR`, and muxed/NewPipe fallbacks), decoder recovery and dropped-frame auto-downgrade, **Fit / Fill / Zoom** fullscreen resize modes with pinch-to-zoom/pan and double-tap ±10 s seek, tiered `4K`/`8K`/`HD` official video ranking modes, unrelated gaming/auto-match filtering, and fast cached `9:16` letterbox crop detection.
- **Explore, Home, Genre & Connected Devices Upgrades**: Refreshed **Explore** with expressive motion, dynamic tinted cards (including upgraded full-width circle Artist cards), direct download and add-to-playlist actions; added multiple **Home Play Queue** display styles; moved Square Carousel styling to **Recently Added**; upgraded **Resume queues** cards with a stretched `Resume` pill and matched `36.dp` Preview/Delete/3-dot controls; added dynamic MD3 coloring in **Listening Stats**; expanded **Genre** sorting (`DATE_ADDED`, `DATE_MODIFIED`, `YEAR`, `DURATION`) with metadata badges; merged **Play On** device discovery into one sheet with a single **Volume** slider; and fixed **Android Auto** discovery.

### Added
- **Audio Cutter & Stereo Cera Effects (`data/audioeditor`, `presentation/audioeditor`)**: Full two-stage MD3 Expressive editor (credited to `ilka-ctrl/cera`, `GPL-3.0` in `THIRD_PARTY_NOTICES.md`) with interactive waveform/handles/playhead, Trim & Cut-out modes (6 ms anti-click crossfades), stereo-safe DSP chain (`Normalize`, `Amplify`, `Compressor`, `High-pass`, `Voice EQ`, `De-esser`, `Level`, `Dereverb`, `Fade in/out`, and `Noise reduction` with profile capture), `M4A 128`/`M4A 320`/`FLAC lossless` export (WAV fallback), metadata/artwork/lyrics preservation, and Replace Original support for local files.
- **Now Playing Layouts (`NowPlayingLayout`, `NowPlayingAlternateLayouts`)**: Added **Expressive** (full-bleed zoomed blurred cover, swipe left/right to skip, transparent top bar, bookmark left of favorite, direct `9:16` video launch), **Kinetic** (bookmark left of favorite, clean top bar), and **Studio Dock** (3-smart-object layout, full-width square artwork, `24.dp` top/bottom/transport spacing, Classic-sized transport buttons, and dynamic queue button).
- **Flow Video Playback & Fullscreen Controls (`FlowVideoExtractor`, `SabrUrlResolver`, `VideoRenderersFactory`, `SyncedVideoDialog`)**: Added multi-client extraction with `ClientGateTracker` and `StreamDenialClassifier`, `org.brotli:dec:0.1.2` SABR decoding, `AdaptiveSyncedVideoSurface`, `VideoDecoderRecoveryPolicy`, **Fit / Fill / Zoom** persisted resize modes, pinch-to-zoom/pan, double-tap ±10 s seek, 3 s HUD auto-hide, and `9:16` tap-to-reveal controls that persist across track changes.
- **Synced Video Ranking Modes (`SyncedVideoRankingMode`, `VideoCandidateMatch`)**: Added selectable ranking presets (`Balanced OMV`, `Best Audio Sync`, `Lyrics & Visualizer`, `UHD 4K/8K`) prioritizing tiered `4K`/`8K`/`HD` official music videos and falling back to strictly time-matched lyrical videos.
- **Explore, Home & Genre Enhancements (`ExploreTintedCards`, `ExploreMotion`, `HomePlayQueueDisplayMode`, `GenreDetailViewModel`)**: Expressive Explore motion and tinted cards (including full-width circle Artist cards), Trending download buttons, add-to-playlist from Explore, Browse/Discover screen styling updates, selectable horizontal **Home Play Queue** display styles (`Compact Square`, `Card`, `M3 Multi-Browse`, `M3 Hero`, `Pick Cards`, `Card Classic`, `Uncontained`), **Recently Added** Square Carousel, expanded **Genre** sort options (`DATE_ADDED`, `DATE_MODIFIED`, `YEAR`, `DURATION`, newest-first defaults) with trailing metadata badges, and dynamic MD3 colors across **Listening Stats** (*Rotation*, *Rising This Week*, *Rediscover Favorites*).

### Improved
- **Home Resume Queues Card (`HomeResumeQueuesSection`)**: Larger MD3-tinted card with non-clickable card body and a clean `36.dp` bottom action bar (`Resume` stretched pill → `Preview` icon → red `Delete` icon → `3-dot` menu keeping `Pin/Unpin` and `Lock/Unlock`), with `"3 left"` clutter removed from the third line.
- **Mini Lyrics & Unified Play On Sheet (`NowPlayingMiniLyrics`, `AudioOutputBottomSheet`)**: Romanized-first mini lyrics support when the toggle is active, consolidated **More devices** content directly inside **Play On** (removing the extra popup), and replaced duplicate sliders with a single **Volume** slider.
- **UI & Appearance Polish**: Added **Full-screen player** toggle in Appearance, removed beta text/symbol from the initial setup screen, removed genre icon design options from Search, improved `Saved queues` active chip placement and line wrapping, removed redundant `Next mode` selector from Song Info, removed the redundant `Retry`/`Choose video` buttons beneath centered stream-ended text, and cleaned up Play Queue card controls (removing `3 row pills` and moving/simplifying overlay buttons).

### Fixed
- **Studio Dock Minimize & PiP Crashes (`NowPlayingAlternateLayouts`)**: Eliminated the `IllegalArgumentException: Cannot coerce value to an empty range` crash when minimizing from fullscreen (`142.8.dp < 170.0.dp`) or entering PiP (`44.54.dp < 170.0.dp`) by clamping `maxMediaHeight` safely without an unsafe lower bound.
- **Unrelated / Gaming Video Auto-Match (`VideoCandidateMatch`, `SyncedVideoRepository`)**: Added `isUnrelatedVideoUpload`, `hasMinimumTitleTokenOverlap`, and stale cache invalidation to stop unrelated gaming videos from being auto-selected for tracks.
- **Video Freezing, Still Frames, Sizing & `9:16` Letterbox Crop**: Addressed fullscreen freezes, auto-downgraded dropped-frame streams, seeded video box aspect ratio cleanly at `16:9` per track in the centered Studio Dock slot, and added fast cached `9:16` letterbox detection (`180/450/1100/2400 ms` with `220 ms` ease-out).
- **Android Auto Discovery & Saved Queues Mode (`automotive_app_desc.xml`, `AutoMediaBrowseTree`, `QueueSwitcherBottomSheet`)**: Fixed Android Auto visibility on head units and ensured saved queues display mode triggers consistently from every queue sheet entry point.
- **Discover Carousel Cropping (`DiscoverCarouselSection`, `SmartImage`)**: Fixed album artwork that previously showed only the top portion of covers.

## [1.7.0] - 2026-12-14

### Summary
MusicLi `1.7.0` delivers major upgrades across Now Playing visuals, Picture-in-Picture, lyrics providers, and Vivo OriginOS system integration:
- **Now Playing Mini Lyrics**: Live 1–2 line synced lyrics right above the song title on Now Playing—with word-level highlight sweep, automatic collapse on instrumental breaks or unsynced tracks, tap-to-open full Lyrics, and a dedicated toggle in **Settings → Lyrics**.
- **9:16 Blurred Background Video**: Tap the `9:16` toggle pill on the inline synced music video to expand it into a full-bleed Now Playing backdrop with API 31+ progressive bottom-half blur, dark contrast scrim, high-contrast white controls, top-right collapse button, and upper double-tap ±10s seek.
- **Picture-in-Picture (PiP) Mode**: Minimize playing music videos or square album artwork into a floating PiP window with dynamic **Previous / Play-Pause / Next** media actions, optional bottom synced lyric subtitles, API 31+ gesture auto-enter & seamless resize (plus API 30 Home auto-enter), and configurable **Picture-in-Picture mode** (`Video only`, `Video & Album Art`, `Manual only`) in Settings.
- **Lastwave Lyrics & Lyrics/YouTube Fixes**: Replaced `Paxsenix` with **Lastwave Lyrics** (`clashgram.org`), fixed synced lyrics attribution, cloud track reset/save (`String` song IDs + `MusicDao` cache cleanup), TTML `ms` timestamps, compressed LRC multi-timestamps, single-digit minutes, word-sweep clamping, and reliable single-surface YouTube video sync handoff.
- **Vivo Origin Package Build & OriginOS Music Card**: Added a dedicated **`MusicLi-1.7.0-vivo-origin.apk`** release flavor (`com.tencent.qqmusic`, `-PvivoOrigin=true`) with isolated GitHub in-app updates, fixed `AppIconManager` namespace component resolution, and runtime `com.vivo.musicwidgetmix` integration on vivo / iQOO devices for lock-screen / Origin Island LRC lyrics, loop mode, heart favorites, and queue/favorites/local browsing.

### Added
- **Synced Mini Lyrics on Now Playing (`NowPlayingMiniLyrics`)**: 60 fps interpolated frame clock, auto-sizing 1–2 line typography, RTL direction handling, shared `SyncedWordFlow` sweep highlighting, sequential fade transitions, smooth height collapse on instrumental gaps, and `NOW_PLAYING_MINI_LYRICS_ENABLED` (default ON) with `.pxpl` backup support.
- **9:16 Blurred Video Backdrop (`SyncedBackgroundVideoLayer`)**: Shared `SyncedVideoClockEffect` (50 ms PLL sync), automatic letterbox bar detection/cropping, Android 12+ (`API 31+`) `RenderEffect` progressive bottom blur (`48%`–bottom), vertical dark gradient scrim, automatic reset on track switch or tablet two-pane mode, and scoped white-on-dark Now Playing typography.
- **Picture-in-Picture Mode (`PipParamsHelper`, `PipPlayerOverlay`)**: Manifest `supportsPictureInPicture="true"`, `PictureInPictureAlt` launch buttons on inline, fullscreen dialog, and 9:16 top controls, `PipAutoEnterMode` (`VIDEO_ONLY`, `VIDEO_AND_ART`, `MANUAL_ONLY`) + `PIP_SHOW_LYRICS` (default ON) in Settings, Settings Search, and `.pxpl` backup, plus single-`TextureView` handoff between player views and PiP overlay.
- **Vivo / iQOO OriginOS Support (`OriginOsMusicCard`, `-PvivoOrigin=true`)**: Parameterized application ID/intents/shortcuts/widget actions via `BuildConfig.APPLICATION_ID` and Gradle `resValues`, isolated `AppReleaseSource` / `AppUpdateManager` APK filtering (`-vivo-origin.apk` vs. standard ABI/universal APKs), CI workflow verification & staging, and `MusicService` + `MappingPlayer` + `AutoMediaBrowseTree` support for Vivo Music Card LRC push, loop mode switching, `HeartRating`, and Current/Favorites/Local lists.
- **Lastwave Lyrics Provider (`LastWaveLyricsProvider`)**: Integrated lookup against `clashgram.org` synced/word-level lyrics and removed `PaxsenixLyricsProvider`.

### Fixed
- **Lyrics Parsing, UI & Persistence (`LyricsRepositoryImpl`, `LyricsUtils`, `TtmlLyricsParser`, `LyricsSheet`, `EmbeddedLyricsPane`)**: Fixed `ms` vs `s` unit detection in TTML timing attributes, preserved `[...]` text in plain lyrics, expanded multi-timestamp LRC lines (`[mm:ss.xx][mm:ss.yy]`), supported single-digit minutes (`[m:ss.xx]`), clamped trailing syllable sweep highlights, prevented bold width jitter when Romanized lines appear first, kept synced provider attribution accurate across storage & display, cleared `songs.lyrics` cache and translator state on reset/import, raised TTML import cap (`MAX_TTML_TEXT_CHARS`), paused immersive auto-hide while paused or sheets are open, and fixed RTL swipe direction & navigation-bar padding.
- **Icon Switcher Under Overridden Package IDs (`AppIconManager`)**: Resolved `.MainActivityEditorial` and `.MainActivityClassic` aliases against the code namespace (`com.drliki.MusicLi`) instead of runtime `context.packageName`, fixing runtime launcher icon switching on Vivo Origin (`com.tencent.qqmusic`) and debug (`.debug`) builds.

## [1.6.6] - 2026-12-14

### Summary
MusicLi `1.6.6` is a hotfix release resolving the `v1.6.5` Song Info / selection sheet crash and polishing **Play Next** sequential queuing and button consistency:
- **Bottom Sheet Layout Crash Fix**: Eliminated the `SubcomposeLayout` intrinsic measurement crash (`IllegalStateException` inside `SongInfoBottomSheet` and multi-selection action rows) by replacing `BoxWithConstraints` inside `AutoScrollingText` with standard `Modifier.layout` / `Modifier.onPlaced` width measurement.
- **Sequential Play Next Stacking & Unchanged Next Buttons**: Fixed `PlayNextPointerTracker` and `PlayerViewModel` so **Sequential** stacks Play Next tracks one after another across track transitions, removals, undo, and drag-reordering instead of inserting behind the current song—while keeping every `Next` and `Play next` button icon and label unchanged across all modes.

### Fixed
- **Marquee Intrinsic Measurement Crash (`MarqueeText.kt`)**: Rewrote `AutoScrollingText` on a regular `Box` with `Modifier.layout` and `Modifier.onPlaced` so parents using `IntrinsicSize.Min` inside `HorizontalPager` / `LazyColumn` sheets (`SongInfoBottomSheet`, `MultiSelectionBottomSheet`, `AlbumMultiSelectionOptionSheet`, `GenreMultiSelectionOptionSheet`) measure without throwing.
- **Sequential Play Next Stacking (`PlayNextPointerTracker.kt`, `PlayerViewModel.kt`)**: Updated `onMediaItemTransition`, `removeSongFromQueue`, `undoRemoveSongFromQueue`, and `reorderQueueItem` to preserve and advance the remaining staged Play Next block across track transitions and queue edits, and switched batch `addSelectedAsNext` insertion to an atomic `MediaController.addMediaItems` call.
- **Next Button Icons & Labels (`PlayNextModeUi.kt`, `MediaDetailHero.kt`)**: Preserved each `Next` / `Play next` button's original icon (`SkipNext` / `QueueMusic`) and label across `After playing`, `Sequential`, and `Tap or hold` modes.

## [1.6.5] - 2026-12-14

### Summary
MusicLi `1.6.5` delivers seven major usability and visual upgrades across icons, settings, typography, library browsing, queue control, and personalization:
- **Editorial & Classic Icon Switcher + Splash Redesign**: Switch live between **Editorial** and **Classic** app icons/themed monochrome glyphs from **Settings → Appearance**, paired with a ~560 ms acoustic ripple and smooth dissolve splash transition with `0 ms` OS handoff and dynamic Home top-bar branding.
- **Years Library & Decade Grouping**: Browse songs organized by release year in a dedicated **Years** library tab and Search filter (`HybridMosaicArtwork` cards with quick play, 3/4/5 adaptive columns, Grid/List layout, decade headers, release-year song sorting, and expandable album sections on `YearDetailScreen`).
- **Enhanced Genres (Hybrid Mosaic, Tonal & Classic Cards + Persistent Sort)**: Choose **Mosaic**, **Tonal**, or **Classic** genre tiles in Library/Search or **Settings → Library**, persist Genre detail sort criteria and Ascending/Descending direction across visits, and view left-aligned album artwork when sorting a Genre by Title.
- **Play Next Queue Modes & Overflow Controls**: Switch **Play Next** behavior between **After Playing Track** and sequential **At End of Next Block** in Settings and inline bottom-sheet controls (`Song Info`, `Discover Carousel`, `Queue Tools`, and multi-selection sheets).
- **Split Top & Bottom Discover Gradients + Adaptive Scrolling Text + Reorganized Settings**: Independently toggle/tint top and bottom Discover carousel gradient scrims, read overflowing track/queue/detail text with configurable auto-scrolling marquee scopes and speeds, and navigate an intelligently grouped 5-section Settings hub (`Now Playing`, `Playback`, `Library`, `Look & Feel`, `Backup & System`).

### Added
- **App Icon Switcher & Splash Screen Redesign**: Added `AppIconStyle` (`Editorial` / `Classic`) powered by `AppIconManager` launcher activity aliases, tonal layered classic monochrome vectors, `HomeGradientTopBar` / `AboutScreen` / `FullPlayerContent` emblem sync, and a lightweight `~560 ms` acoustic-ripple `PixelPlayerSplash`.
- **Years Library Tab, Search Filter & Year Detail**: Added `YearGroup`, `MusicDao` release-year & artwork aggregation queries, `SortOption.YEARS` (`YearNewest`, `YearOldest`, `YearSongCountDesc`, `YearSongCountAsc`) plus `SongReleaseYear`/`SongReleaseYearAsc` song sorting, `QueueSourceType.YEAR` / `QueueKey.year`, `LibraryYearsTab` (Grid/List, 3/4/5 columns, optional Decade grouping), Search `YEARS` filter chip/cards, and `YearDetailScreen` with expandable album sections.
- **Play Next Sequential vs. After-Playing Modes**: Added `PlayNextMode`, `PlayNextPointerTracker`, `PlayNextActionButton`, and `PlayNextInlineModeStrip` so users can queue tracks immediately after the playing track or append "Play Next" picks sequentially, with dynamic labels and inline mode switchers.
- **Split Discover Carousel Gradient Overlays**: Replaced the single Discover gradient toggle with independent **Bottom gradient** and **Top gradient** switches plus `DiscoverGradientColorMode` and `DiscoverGradientStrength` controls.
- **Genre Card Styles & Persistent Genre Sort**: Added `GenreCardStyle` (`HYBRID_MOSAIC`, `TONAL_MOSAIC`, `CLASSIC_ILLUSTRATED`), deduplicated genre mosaic cover aggregation (`collectGenreArtworkMap`), `GenreCardStyleSelectorRow` in Search/Library/Settings, persisted `GenreDetailViewModel` sort field + ascending/descending direction toggle, and left-hand album art on Title-sorted genre song rows.

### Improved
- **Reorganized Settings Hub & Search**: Restructured `SettingsScreen` into clear functional categories alongside `SettingsRegistry` keyword & highlight routing (`?highlightKey`), including dedicated sub-pages and quick discovery.
- **Smart Auto-Scrolling Marquee Engine**: Upgraded `AutoScrollingText` with width measurement (`rememberTextMeasurer`), edge-fade masking (`BlendMode.DstIn`), role gating (`FOCUS`, `CARD`, `LIST_ROW`), and user-configurable scope/speed preferences across screens, player sheets, and queue rows, while keeping marquee running smoothly on paused focus cards.

## [1.6.0] - 2026-12-07

### Summary
MusicLi `1.6.0` introduces **Multi-Queue playback**, **Chromecast support** inside the unified Audio Output sheet, dedicated **Connected Devices & Casting** settings toggles, and a redesigned **Home & Saved Queues** experience:
- **Multi-Queue Playback (`Room v10`)**: Independent persistent queues across every folder, album, artist, playlist, genre, mix, Explore collection, Navidrome, Jellyfin, and custom queue—with Pin/Lock protections, Split/Copy/Move/Merge/Sort/Reverse/Deduplicate tools, Auto-Advance Chains, per-queue playback speed, drag-to-reorder history, and `.pxpl` backup/restore.
- **Redesigned Home, Saved Queues & Queue UI**: Bold `RoundedSans` **"MusicLi"** Home header, larger **Resume queues** cards with right-aligned album art & 3-dot menu, dedicated **Saved Queues** screen with adaptive tablet two-pane split view, compact single-row **Preview** actions (`Resume`, `Cursor`, `Back to active`), unified **Queue options** sheet, **Resume Queue** Quick Settings tile, and Glance widget Queue Switcher & **Saved queues** shortcuts.
- **Chromecast, Connected Devices & Android Auto**: Google Cast speaker discovery merged directly into `"Play on"` alongside Phone, Bluetooth, and Bit-Perfect USB (with local HTTP range streaming, ALAC/FLAC/AC3-to-AAC transcoding, and Explore/Jellyfin/Navidrome stream proxying), runtime toggles for **Enable Chromecast** and **Enable Android Auto** under **Connected Devices & Casting**, **Saved Queues** browsing in Android Auto, and improved Tamil romanization.

### Added
- **Chromecast Support & Unified Audio Output Sheet**: Ported full Chromecast playback, Ktor HTTP media/artwork server (`MediaFileHttpServerService` with ALAC/FLAC/AC3-to-AAC transcoding plus proxying for Explore/JioSaavn, Jellyfin, and Navidrome streams and cover art), and per-queue playback speed/multi-queue sync from upstream PixelPlayer—merged directly inside the `"Play on"` audio output sheet with speaker discovery, active speaker status, Cast volume slider, disconnect control, Now Playing top-bar Cast badge, and zero background scanning when the sheet is closed.
- **Connected Devices & Casting Settings**: Added a dedicated **Connected Devices & Casting** settings category containing runtime toggles for **Enable Chromecast** (default ON) and **Enable Android Auto** (default ON), with **Offline library only on Android Auto** relocated directly underneath (and disabled when Android Auto is switched off).
- **Home `"MusicLi"` Header & Unified `"More queue options"` Sheet**: Added bold `RoundedSans` **"MusicLi"** branding to the Home top bar, consolidated secondary multi-queue actions (`Add to queue...`, `Copy to queue...`, `Move to queue...`, `Play in new queue`, and `Split queue from here`) into one Material 3 **More queue options** pill button in Song Info and Multi-Selection sheets opening an upgraded **Queue options** sheet, and upgraded Saved Queues / Switcher Preview & menu buttons with circular M3 `FilledTonalIconButton` containers.
- **Redesigned Home Resume Queue Cards**: Sized up horizontal cards (`304.dp` width, `86.dp` artwork) with right-aligned album art collage + circular M3 3-dot button anchored on its bottom-right corner and 4 clean lines on the left (Queue Source + Pin/Lock/Cloud/Speed icons, bold Queue Name, Song Name, Track # & remaining duration) above the bottom progress bar.
- **Multi-Queue Playback (Room DB `v10`)**: Separate persistent playback queues for each Folder (direct songs per folder path), Album, Artist, Playlist, Genre, Daily Mix, Rising This Week, Rediscover Favorites, Recently Added, Heavy Rotation, Liked Songs, Recently Played, Search, Explore (including per-album/artist/playlist collection queues while Search/Trending share `explore`), Navidrome, and Jellyfin—each restoring its exact last track, playback position, repeat mode, shuffle state, and optional playback speed anytime.
- **Hybrid Queue Management & Protections**: Create manual custom queues (`+ New Queue`), Pin important queues (unlimited pinned + configurable LRU cap including `Unlimited`), Lock queues (strict cursor freeze + LRU eviction exemption and unpin eviction confirmation), Rename, Duplicate, **Split Queue at Track**, **Copy / Move to queue...**, Merge, Deduplicate, Sort, Reverse, Save as Playlist, **Auto-Advance Chain**, **Per-Queue Playback Speed**, and Per-Queue Sleep Timer.
- **Dedicated `Saved Queues` Screen, Two-Pane Split & Queue History Reordering**: Full Material You **Saved Queues** screen with adaptive two-pane Peek & Edit layout on tablets/foldables (toggleable in Settings -> Appearance between **Dedicated screen (Default)** and **Modal bottom sheet**), Search, Filters, Sorting, Multi-select bulk actions, modern Home **Resume queues** shelf (excluding the active queue), zero-clutter MiniPlayer long-press switcher, and full drag-to-reorder across previously played tracks when **Show queue history** is enabled.
- **Redesigned Quick Settings Tile, Glance Home Widgets & Backup (`v7`)**: `Resume Queue` Quick Settings tile with live active-queue countdown and in-shade Queue Picker dialog (or optional 1-tap play/pause toggle), Home Glance widgets with dedicated clickable Queue Switcher badges and 1-tap **Saved queues** chips in the Extra Large layout, **Multi-Queue & Resumption** settings, Android Auto **Saved Queues** browsing, launcher shortcuts, and `PLAYBACK_QUEUES` Backup & Restore (`schemaVersion = 7`).

### Fixed
- **Queue Peek Header & Single-Row Action Strip**: Renamed the queue peek header to **"Preview"**, removed the redundant peek status line, and locked `Resume`, `Cursor`, and `Back to active` onto a single compact horizontal row across sheet and tablet two-pane views; cleared stale peek state whenever opening Queue from Full Player or MiniPlayer.
- **Android Auto Browse Error Handling & Context Resilience**: Wrapped Android Auto browse/search callbacks in `SessionError.ERROR_UNKNOWN` safety guards, added `rememberLastBrowsedParent` contextual playback fallback, and enforced runtime `androidAutoEnabled` access checks on Auto controller connect/browse calls.
- **Tamil lyric romanization**: Improved long vowel clarity across both styles (`ஈ`/`ீ` -> `ee` such as `நீ -> nee` / `நீயே -> neeyae`, and `ஏ`/`ே` -> `ae`), replacing a stray Telugu character in the vowel check.
- **Queue Options Menu**: Removed the redundant `+ New queue` pill button from the **Queue options** sheet alongside `Play in new queue` (where `"Play immediately"` can still be toggled inside the creation dialog).

## [1.5.0] - 2026-12-03

### Added
- **Listening Stats overhaul & Room SQLite migration (`v8`)**: Migrated `playback_history.json` and `streamed_song_metadata.json` automatically to indexed Room tables (`playback_events`, `streamed_song_snapshots`), and added Custom Date Range picker, period-over-period comparisons, active streak + configurable daily goal ring, source split (`Offline` / `Explore` / `Navidrome` / `Jellyfin`), completion vs. early-skip insights, 7×24 & 365-day activity heatmaps, interactive timeline bar selection, Heavy Rotation **View All** (up to 100 items, sort by Time/Plays + search), **Rising This Week** & **Rediscover Favorites** mixes, optional **Combine local & streamed**, CSV/JSON export, JSON/CSV/ListenBrainz import, and shareable Material You summary card PNG.
- **Setup Step 5 & Online Services toggles**: All four Online Services (`Online lyrics`, `Artist artwork from Deezer`, `Synced music video`, `Song Explore and downloads`) are now available in fresh Setup & Settings and enabled by default, allowing users to opt out cleanly (disabling Explore hides Explore tabs/shortcuts while keeping downloaded files).
- **Explore download "Save language as genre" toggle**: Enabled by default in Explore Options to write Title-Cased language tags into both M4A tags and Android MediaStore.
- **Android Auto overhaul**: Updated root branding to `"MusicLi"`, enabled Queue drawer access for Android Auto while keeping Bluetooth AVRCP protected, added playback resumption (`onPlaybackResumption`), contextual parent-queue playback (`Shuffle` header + starting from tapped song), Grid/List content style hints, expanded categories (`For You & Mixes`, `Recently Added`, `Genres`, `Folders`, `Shuffle All`), multi-entity search, and an **Offline library only on Android Auto** toggle in Settings -> Playback.

### Improved
- **Tamil lyric romanization**: Improved long vowel clarity (`ஈ`/`ீ` -> `ee` across both styles, including `நீ -> nee`), `ஏ`/`ே` (`ae`/`e`), `ஊ`/`ூ` (`oo`), word-initial `ச -> s`, `த்த -> tth`, and Aytham compounds (`ஃப -> f`, `ஃஜ -> j`, `ஃஸ -> x`, `ஃக -> kh`).

## [1.4.1] - 2026-12-03

### Added
- **Horizontal Play Queue locate button**: Added a circular locate icon (`MyLocation`) to the left of `OPEN` in Home's Play queue header that smoothly scrolls the horizontal queue so the currently playing track aligns on the left.
- **Multi-artist picker & Explore routing in streaming Song Info**: Tapping Artists on multi-artist streaming tracks now opens the Pick an Artist sheet across all screens (with `"Open in Explore"` labels on synthetic streaming rows) and routes selected artists straight to Explore.
- **Clear Synced Video status prompts**: Added dedicated offline, YouTube rate-limit, and video-stream-ended messages above the **Retry** and **Choose Video** buttons in both inline and fullscreen video views, with clean restart or backward-seek auto-resume after stream end.

### Fixed
- **Official music video codec & candidate selection**: Prioritized H.264 (`avc1`) decoded streams over VP9/HEVC/AV1 in YouTube InnerTube resolution and expanded official label channels (`Think Music India`, etc.) with stronger static `- Topic` / `Audio` / `Lyrical` penalties so official music videos play actual video instead of static images.
- **Explore → Home bottom bar bug**: Fixed returning from Explore after being redirected from another screen/sheet so tapping Home in the bottom bar opens Home properly instead of reopening Explore.
- **Now Playing top-bar button symmetry**: Matched the left collapse down-arrow button (`38.dp` circle, `20.dp` icon) to the four right top-bar action buttons.
- **Listening Stats metadata for streamed songs**: Eliminated stale `cachedSongs`, ensured snapshot writes complete before playback stats record/refresh, removed the 25-track backfill limit with retry on transient network errors, and mapped untagged Navidrome/Jellyfin streams to `"Streaming / Subsonic"` and `"Streaming / Jellyfin"`.
- **In-app Alpha/Stable update path**: Updated `UpdateChannel` gating so switching `Stable -> Alpha` only offers alphas strictly newer than the installed stable version while upcoming `1.4.1` builds upgrade cleanly across channels.

## [1.4.0] - 2026-12-03

Consolidates all Explore UI/UX, romanization, and direct JioSaavn networking improvements from `1.3.1`–`1.3.2` alphas alongside full streaming recognition across stats and ListenBrainz.

### Added
- **Streaming tracks in Listening Stats, Recap, and Recently Played**: Explore (`saavn_*`), Navidrome (`navidrome_*`), Jellyfin (`jellyfin_*`), and external streams now persist playback metadata snapshots and resolve cleanly in Listening Stats, Heavy Rotation, Musical Recap, Home Recently Played pills, and the Recently Played screen.
- **Tap-to-play & Explore artist/album navigation from Stats / Recently Played / Song Info**: Tapping a streamed song in Heavy Rotation, Home Recently Played, or Recently Played refreshes expired JioSaavn stream URLs and plays seamlessly; tapping a streamed artist or album in the Song Info sheet (from Now Playing, Queue, Recently Played, Home, Search, or Playlists) or Heavy Rotation navigates directly to its Explore detail sheet (with album-search fallback if a track lacks an album ID).
- **Now Playing top-right ⋮ menu button**: Added a dedicated three-dot button in the Now Playing top bar (`Output`, `Bookmark`, `Queue`, `⋮`) that opens the Song Info bottom sheet directly.
- **Online backfill for past Explore streams**: Previously played `saavn_*` IDs already stored in local playback history automatically resolve metadata online so historical streamed plays appear in stats.
- **ListenBrainz stream scrobbling toggle**: Explore/online streams, Navidrome, and Jellyfin tracks now scrobble to ListenBrainz (`Playing Now` + queued listens), with a new **Scrobble Explore & online streams** toggle in Accounts -> ListenBrainz.
- **Genre grouping for JioSaavn streams**: JioSaavn streams are grouped under **Streaming / JioSaavn** in Listening Stats and Recap instead of scattering language tags as genres, while individual multi-artist credits stay split accurately.

### Fixed
- Fixed single-song downloads from Explore Album, Artist, or Playlist sheets creating separate per-album/artist/playlist subfolders even when the **Organize downloads in subfolders** toggle was switched off.

## [1.3.2] - 2026-11-28

### Added
- Explore language selector replaced with animated PixelMusic-style pill buttons: smooth container/content color animation, animated leading check-icon, `BorderStroke` when unselected, auto-scroll to selected pill on change.
- Album, artist, and playlist detail sheets now expand to the full screen height (`skipPartiallyExpanded = true` + dynamic `maxH = screenHeight - statusBar - 24dp`) instead of capping at 640dp.
- Tapping ⋮ on any Explore song now opens the full `SongInfoBottomSheet` (download, share link, play/queue/next, artist & album navigation) instead of a small dropdown menu.
- Offline mixed-queue skip: when no internet is detected during `onMediaItemTransition`, streaming items are automatically skipped and a Toast is shown. Same check in `onPlayerError` for network I/O failures. Rate-limited to one Toast per 5 seconds.

### Fixed
- Removed redundant circular play button overlay on album art in `ExploreSongSquareCard` and `ExploreCollectionSquareCard` — tapping the card already triggers playback.
- Tapping a song from Explore search results now plays only that song (`streamSongs(listOf(song), song, song.title)`) instead of queuing all results.

### Improved
- **Romanization**: Indic schwa deletion now correctly preserves the vowel before anusvara/chandrabindu postmodifiers (preventing corrupted nasal syllables). Korean HANGUL_ROMAJA_MAP extended with aspirated-final assimilation (`ᇂᄃ→t`, `ᇂᄇ→p`, `ᇂᄌ→ch`) and `ᆼᄅ→ngn` nasal-liquid assimilation. Chinese `POLYPHONE_OVERRIDE` expanded with ~15 high-frequency Mandopop characters. `CONTEXT_PINYIN` extended with common bigram context pairs. Japanese post-ICU macron normalization: `ō→oo`, `ū→uu` for sing-along readability.

## [1.3.1] - 2026-11-27

### Fixed
- Preserved custom `User-Agent` headers in `AppModule.provideOkHttpClient()` and `provideFastOkHttpClient()`, and added an IPv4-first 15–20s Explore HTTP client so direct `www.jiosaavn.com/api.php` requests don't silently fail into the `melotune` fallback mirror on mobile data.
- Added one-time migration resetting previously saved `"https://melotune.harshbits.com/api/"` preferences back to direct JioSaavn (`www.jiosaavn.com/api.php`) while leaving custom user mirrors intact.
- Added intra-host `ctx=android` and `autocomplete.get` -> `song.getDetails` search recovery on direct JioSaavn, plus English chart playlist hydration (`International : India Superhits Top 50`) for the Explore English feed.

### Added
- Added an in-app **Test Connection** diagnostic, live endpoint status indicator, and **Allow mirror fallback** toggle inside Explore Options.
- Added auto-detection and adapter support for custom `ODSkyler/jiosaavn-api` (`bom1` Mumbai) mirror URLs alongside `saavn.dev` wrappers and direct `jiosaavn.com/api.php`.

## [1.3.0] - 2026-11-27

### Fixed
- Fixed Explore not showing English songs on search queries and browse sections by switching the default endpoint to direct JioSaavn (`https://www.jiosaavn.com/api.php`) with Mumbai geo/language cookies, client-side DES media URL decryption, and automatic fallback to `https://melotune.harshbits.com/api/`.
- Upgraded Explore home feeds and Browse & Discover categories (`New Releases`, `Charts`, `Playlists`, `Artists`) to use JioSaavn native `webapi.getLaunchData` and `content.getAlbums` feeds per selected language.
- Preserved `.php` endpoint URLs in Explore API normalization while keeping custom mirror URLs configurable in Explore Options.

### Added
- Added `Kannada` to the Explore language selector bar.

## [1.2.0] - 2026-11-27

### Added
- Upgraded Explore UI with a 2×2 Browse & Discover bento grid (`New Releases`, `Charts`, `Playlists`, `Artists`), section subtitles with Shuffle All actions, Play FAB + `⋮` More menu + `NEW`/`E` badge overlays on square cards, upgraded circular Artist Spotlight cards, and a vertical Recent Searches list with per-item removal and `Clear all`.
- Unified edge-to-edge-width popup dialog shell (`MusicLiDialog` & `MusicLiDialogShell`) across app popups with `12.dp` horizontal margins, tonal top icon badges, and 50/50 side-by-side Outlined/Filled action buttons.
- Moved Release & Build Info (`BetaInfoBottomSheet`) from the Home top bar pill into an interactive card inside Settings → About.
- Added an interactive Changelog card inside Settings → Updates opening the updated in-app `ChangelogBottomSheet` covering MusicLi `1.2.0`, `1.1.0`, and `1.0.0`.

### Changed
- Simplified `HomeGradientTopBar` by removing the standalone build-type status pill button.

## [1.1.0] - 2026-11-27

### Added
- Endless circular wrap-around scrolling in the Home Discover carousel on both phone and tablet layouts.
- Pull-to-refresh and header refresh button in Explore with automatic page rotation for fresh recommendations.
- Clicking a streaming song's artist now opens the artist's JioSaavn Explore page directly (with picker support for multi-artist tracks).
- Updated the Found Matches lyrics dialog with pre-filled Title and Artist/Album fields at the top, side-by-side Search and Cancel buttons, and results listed below.

### Changed
- Removed the Storage Sense icon shortcut from the Explore Downloads header.

## [1.0.0] - 2026-11-27

Initial independent release of **MusicLi** (`com.drliki.MusicLi`), forked from PixelPlayerOSS `0.4.0`.

### Added
- Independent app identity (`MusicLi`, `com.drliki.MusicLi`), Material 3 `'M'` launcher/adaptive/monochrome icons, and matching animated splash icon.
- GitHub Releases-only in-app updater supporting both Stable and Alpha channels from `dr-liki/MusicLi`.
- Explore discovery, streaming, and persistent offline M4A + LRC downloading (JioSaavn).
- Synced YouTube cover-video player with fullscreen orientation lock, quality persistence, SponsorBlock intro offset lookup, and Room/backup persistence.
- Multi-provider synced/plain lyrics search across 9 providers (`LRCLIB`, `BetterLyrics`, `lrc.red`, `Paxsenix`, `KuGou`, `JioSaavn`, `YouTube`, `NetEase`, `Lyrics.ovh`), priority-ordered bulk synced lyrics auto-embedding with rate-limit pause/resume, live lyrics translation, and Urdu + 7-language Indic romanization.
- Storage Sense cache breakdown/cleanup, Discover Carousel, Home horizontal Play Queue, blur & high-refresh-rate settings, and Android Auto browse tree.
- Upstream fix: Navidrome/Subsonic and Jellyfin covers no longer stall other artwork loads ([#118](https://github.com/PixelPlayerHQ/PixelPlayerOSS/issues/118)).
- Full backward compatibility for importing `.pxpl` backups and `.m3u8` sync folders from PixelPlayerOSS.

## [0.4.0] - 2026-10-17

### Added
- An Updates screen (Settings → Updates, also linked from Settings → About) that checks for new versions on a chosen channel: Stable pulls from F-Droid, Alpha from the GitHub prereleases built for every merged change. Same-channel updates download and install in the app; switching channels walks through backing up, downloading the other build, and uninstalling, since F-Droid and GitHub builds are signed with different keys. An optional daily check notifies when an update is available (on by default for alpha builds, off for F-Droid builds).
- Smart Mix composer that replaces the "Describe it" dialog. Describe a mix, adjust its energy and length, preview it, then play it, save it as a playlist, or use it as today's Daily Mix (with undo). It suggests mixes based on your library and listening habits and remembers recent requests. History can be cleared in Settings. Everything still runs offline.
- The offline mix engine handles more requests: include or exclude artists and genres, "rock but not metal", "only" requests, "like <playlist>", spelled-out decades, and mood words nobody listed by hand. It ranks results by your listening habits and keeps mixes varied. Songs without genre tags get a genre from their artist, using a bundled Wikidata (CC0) table.
- AMOLED theme preset with true-black surfaces.
- Lyrics settings screen with an adjustable lyrics font size.
- Multi-selection in Search for songs, albums, playlists, and genres.
- Optional swipe-to-skip on the mini player.
- Audio output picker in the player (phone speaker, wired, USB, or a Bluetooth device).
- Audio bookmarks are now part of backups, can be selected and deleted in bulk, and reconnect to their songs after a rescan, even when the scan gives their old song id to a different song.
- Excluded folders now open on their own screen, with a list of every audio folder.
- In-app licenses screen under About.
- Battery optimization exemption prompt in setup and Playback settings.
- "Show scrollbar" setting, grid view for the Playlists tab, and customizable sidebar shortcuts.
- Redesigned album and artist headers, segmented library lists, a new Stats screen with Heavy Rotation drill-down, and an animated splash.
- Playback speed in exact 0.05× steps from 0.25× to 3×, with − and + buttons, presets, and a typed value with two decimals. The same controls open from a new Speed button in the Next up queue, which is highlighted while the speed isn't 1× ([#145](https://github.com/PixelPlayerHQ/PixelPlayerOSS/issues/145)).
- "Auto-play on skip" setting (Settings → Behavior, on by default): Next, Previous, and the mini player's swipe-to-skip start playback when you skip while paused.
- Hide library tabs you don't use from the Reorder library tabs sheet, and bring them back from its Hidden tabs group.
- Multi-selection on genre pages.
- Choose the app language from the setup welcome page.
- Five new Home collage patterns.
- The Next up queue follows the predictive back gesture on Android 14 and newer.

### Changed
- The playback service now runs the sleep timer. Duration timers no longer drift while audio offload lets the CPU sleep. End-of-track pauses exactly at the end of the song, even with crossfade on. Counted play restores your previous repeat mode.
- Shuffle All queues up to 10,000 songs instead of 500.
- On devices where audio offload stalls, playback falls back after 1.5 seconds instead of 4, and offload stays off until the next system update.
- Library tabs keep their scroll position when you come back to them.
- Better online lyrics matching for non-Latin titles.
- Settings search scrolls to the matching setting and highlights it once. It also finds the playback speed (with words like "podcast"), Auto-play on skip, crossfade duration, ReplayGain mode, the lyrics auto-hide delay, the artist parsing options, and Listening stats.
- The library toolbar animates between its Shuffle, New playlist, and folder modes, and the storage filter button is tinted while a filter is active.
- Sleep-timer sliders tick as you drag, and equalizer knobs no longer buzz continuously.
- Smoother player expand and collapse: the full player keeps its layout and the mini player stays aligned with its card, including next to the navigation rail.
- Navidrome/Subsonic logins accept server addresses typed without http:// or https://, using http for local and VPN hosts and https otherwise, as Jellyfin already did.
- Performance reports include library scan, metadata, and artwork timings.

### Fixed
- Navidrome/Subsonic and Jellyfin album artwork no longer gets stuck on the placeholder after a few songs. The player loaded cloud covers through the app's own artwork content provider, and concurrent loads could exhaust the image decoder slots that provider waited on, freezing every artwork load until the app restarted. Server error responses are also no longer cached as cover images, and concurrent cover downloads no longer corrupt each other's cache file ([#138](https://github.com/PixelPlayerHQ/PixelPlayerOSS/issues/138)).
- System media controls can load album artwork through the app's artwork URI again. System UI reads that URI without connecting as a media controller, so it never received the per-track read grant and was refused on every track; privileged media surfaces (holders of `MEDIA_CONTENT_CONTROL`) may now open the artwork the session currently shows, while every other cover, and every other app, still needs the explicit grant. Stock Android fell back to the session bitmap, but System UIs without that fallback could show no artwork.
- Jellyfin playlists no longer go missing on Jellyfin 10.10 and newer, where playlists can hold mixed content and audio playlists are often reported without a media type.
- With crossfade on, queues longer than 200 songs no longer shrink to a 200-song window after a transition, and the shortened queue is no longer restored after the app is killed.
- Restoring a backup before the library scan finishes no longer drops songs from playlists. They are added back once the scan finds them, without undoing changes you made to those playlists in the meantime. Transition rules restored on another device now point at the right songs.
- Correctly accented titles such as "Château" or "CORAÇÃO" are no longer turned into garbled text during library scans. Libraries scanned by an earlier version are checked once after updating, so titles that were already garbled are repaired.
- Reordering the queue no longer flickers, and a swiped-away queue item no longer jumps back before it is removed.
- Metadata edits work on files that can only be written through the system's media permission. If saving the edited file is interrupted, the app keeps a full copy and restores the song instead of leaving it cut off.
- Songs whose files were already deleted can now be removed from the library.
- Empty library tabs no longer stay stuck on the loading placeholder.
- File info (bitrate, sample rate) no longer disappears when you toggle shuffle or repeat.
- Tracks no decoder can play now pause and show a message, instead of playing silence while the progress bar moves.
- The widget's "next up" artwork follows shuffle and repeat order.
- When a song from elsewhere is queued between playlist songs, it now gets the playlist's default transition. A song pair's custom transition only plays while the two songs are still next to each other, and shuffling no longer gives playlist transitions to a song you queued again by hand.
- The scrollbar no longer keeps outdated state or reserves space when the list can't scroll. The folder picker no longer lists folders that contain no audio.
- The "locate current song" button no longer appears in Liked for songs that aren't liked, or in Folders for folders that don't contain the current song.
- Back closes the settings search before leaving Settings.
- Kugou word-by-word lyrics get correct spacing. Plain lyrics no longer have romanization written into the text. Large Apple Music TTML files and `<smil>`-rooted TTML import correctly. Titles containing `$`, `#`, or `%` are no longer cut short when searching for lyrics.
- Recently Played hour labels follow the system 24-hour setting, and the Search filter chips are translated.
- Updated Netty to 4.2.28 for security fixes.
- Pressing back with the Now Playing screen or the Next up queue open inside a folder in the Folders tab now closes the player instead of leaving the folder ([#136](https://github.com/PixelPlayerHQ/PixelPlayerOSS/issues/136)).
- Albums copied to the device while music was playing, while a library scan was running, or while the app was in the background no longer show only some of their songs. Syncs started by new files, pull-to-refresh, and Refresh library no longer wait up to about 15 minutes for playback to stop, and changes that arrive during a scan get a follow-up scan ([#126](https://github.com/PixelPlayerHQ/PixelPlayerOSS/issues/126)).
- Listening Stats are easier to find: the Home card is always shown, with loading and "No listening data yet" states, and the Home menu button opens a sidebar with a Listening Stats shortcut ([#142](https://github.com/PixelPlayerHQ/PixelPlayerOSS/issues/142)).
- Previous goes back to the previous song during the first 10 seconds of a track. After 3 seconds it used to restart the current song.
- Adding songs to a playlist or creating one no longer breaks library sorting, search, album colours, the seek bar, and the sleep timer until the app restarts.
- Closing the player that opens audio files from other apps no longer breaks library sorting, search, album colours, the seek bar, and the sleep timer in the app until it restarts.
- Closing the app while music keeps playing no longer splits the current song's listening session in your stats.
- Reordering a playlist no longer removes songs that are currently unavailable (excluded folder, unmounted storage, signed-out server, or not scanned yet). Deleting a playlist or removing songs from it also removes their saved transition rules.
- Deleting several selected playlists in Library or Search asks for confirmation first. Select all in Liked selects every liked song, not only the ones loaded so far.
- The Songs tab's locate button works again, Locate on Liked scrolls to the playing song's place in the Liked list, and Locate no longer moves the neighbouring tab. The Folders locate button keeps working after moving between folders, and the Library header and back handling follow the tab on screen during fast swipes.
- Rapid next/previous taps in the full player no longer land on an intermediate song or stall the album carousel, and the player colours keep up. Paging the carousel with TalkBack, Switch Access, the keyboard, or a mouse wheel changes the song again.
- The full player's album carousel no longer keeps re-measuring on every frame after it scrolls to another song.
- The full player no longer keeps redrawing on every frame after you pause it, which wasted battery while it sat paused.
- A paused full player also stops animating its flat progress wave out of sight, which kept the app busy on every screen refresh.
- Pulling the Next up queue down from its list and back up brings it back with your finger.
- Widget controls no longer flash a placeholder notification or drop the paused media notification after the app is swiped away. The main widget follows the album palette like the other widgets.
- Library scans no longer extract embedded artwork from poorly tagged files or log per-file tag details.
- Public IPv6 servers are no longer treated as local, so they no longer skip the HTTPS requirement; .home and .internal hosts count as local. Cloud streaming and offline downloads accept .ogg, .webm, .mka, and .3gp files served with video/ or application/ content types.
- The setup wizard's Next button stays above the navigation bar, and setup pages scroll on short screens and with large font sizes. Changing the app language also updates text from background work, such as backup restore progress.
- Stats weekday, month, and "Week N" labels, library sort options, collage pattern names, the bottom navigation labels, and the message shown when cloud downloads start follow the app language.
- Song counts, listening durations, and "time ago" labels are translated, with each language's plural forms (for example Russian 2 песни and 5 песен). Zero songs reads "0 Songs" instead of "0 Song".
- Lyrics sheet: square corners at rest, a loading skeleton, and the options sheet stays below the status bar.
- The playlist options sheet scrolls on small screens and in landscape, so Export stays reachable. The New playlist dialog opens with the keyboard ready, creates the playlist on Done, and ignores names made only of spaces.
- Multi-selection sheets no longer clip long translated labels, and the genre header keeps its size after rotation.
- Home and Audio bookmarks restore their scroll position when you come back to them.
- Equalizer sliders no longer draw dark fills while the equalizer is off, and checked switches in the sort sheet are readable.
- The cover editor shows a music-note placeholder instead of a broken-image icon when artwork can't be loaded.
- The playing song's scrolling title in song lists fades with its row highlight.
- The screen revealed by a predictive back gesture is dimmed every time, not only every other time after a cancelled gesture.

## [0.3.0] - 2026-08-15

### Added
- Optional ListenBrainz scrobbling, disabled by default. Connect a ListenBrainz account with a user token from the Accounts screen; listens that reach the ListenBrainz threshold (4 minutes or half the track, whichever is lower) queue offline and submit with retry, with per-source toggles for local files, Subsonic, and Jellyfin playback. Now-playing status is reported while scrobbling is enabled, and disconnecting deletes any queued listens. An optional custom server URL scrobbles to self-hosted ListenBrainz-compatible servers such as Maloja instead of listenbrainz.org.
- Offline downloads for Navidrome/Subsonic and Jellyfin tracks, with per-track progress, retry/removal actions, album downloads, app-private storage, and transparent local playback when a download is available, plus a dedicated download management screen.
- On-demand MusicBrainz enrichment with ranked result selection and local recording, release, and artist identifiers. Existing metadata is preserved except for missing or unknown values.
- Translations for twelve languages with an in-app language picker, including Turkish and Simplified Chinese (`zh-rCN`). The selected language now also applies to the login and external player screens.
- Audio bookmarks for saving your place inside long tracks such as mixes, audiobooks, and DJ sets.
- Offline natural-language playlist creation: describe the playlist you want and it is built locally, with no network calls.
- Passphrase-protected backups.
- Search in Settings, so a toggle can be found without digging through categories.
- Tempo-matched crossfades and smoother play/pause transitions.
- Opt-in performance recorder for debugging lag reports.

### Changed
- Listening-stats hour labels follow the system 12/24-hour clock format.
- Cached album art is size-capped and artwork extraction is skipped during library scans, reducing memory use and scan time.
- Alpha releases are skipped for docs-only and CI-only changes; the standalone phone APK workflows were dropped in favour of alpha releases.

### Fixed
- Cloud artwork now reaches media notifications, the lock screen, and external media controllers.
- Offline download cancellation races that could leave partial files or stuck progress.
- Restored queues no longer keep dead local proxy links.
- Cloud streams that cannot be resolved now surface a clear error instead of failing silently.
- Synced embedded lyrics are preferred, and the lyrics API rate limiter no longer throttles valid requests.
- Shuffle changes stay in sync with the media session.
- Folder filters stay in sync with the library, and comma-separated genre tags are split correctly.
- The song info sheet no longer overflows on small screens.
- Bookmark buttons that were still hardcoded English are localized.
- The themed launcher icon is restored.

### Security
- Credentials are redacted from debug network logs.

### Removed
- Android Auto media-library browsing and discovery. Standard MediaSession playback controls for notifications, lock screen, Bluetooth devices, and other system surfaces remain available.

## [0.2.0] - 2026-07-17

### Added
- Navidrome library selector for servers that expose more than one music library.
- The Artists tab and cloud albums are grouped by album artist.
- Source code and F-Droid links in the About screen, plus GitHub Sponsors metadata.

### Changed
- Material 3 Expressive pass: motion scheme, wavy progress indicators, and shape morphs.
- New app icon and redesigned header.
- Leaner R8 rules and regenerated baseline profiles.
- Coroutines, Flow, and Compose hygiene pass, plus dead-code and deprecated-API cleanup.
- Dependency bumps across Material 3, Compose, OkHttp, core-ktx, and lifecycle.

### Fixed
- Local server connections on Android 17.
- Plain HTTP is allowed for local Navidrome and Jellyfin servers, including Tailscale and VPN hosts.
- GitLab mirror repository guard after the organisation move.

### Security
- User-installed CAs are trusted so self-signed cloud servers work without disabling verification.
- State-changing media session commands are restricted to trusted clients, and artwork sharing stays private behind explicit URI grants.

## [0.1.0] - 2026-06-09

### Initial release
- First public FOSS release of PixelPlayerOSS, an OSS-focused Android music player.
- Includes local music playback, playlists, favorites, lyrics, listening stats, dynamic Material 3 theming, widgets, and backup/restore.
- Keeps self-hosted library support for Navidrome/Subsonic and Jellyfin, plus optional LRCLIB lyrics and Deezer artist artwork lookups.

### Removed for FOSS
- Removed non-FOSS and Google Play oriented integrations: Telegram, NetEase, QQ Music, Google Drive, Gemini, Cast, Wear OS, Play Store billing, Firebase, Crashlytics, and Google Play Services runtime dependencies.
- Removed public scrobbling integrations such as Last.fm and ListenBrainz; self-hosted Navidrome/Subsonic playback reporting remains scoped to the user's own server.
- Removed bundled translations and the in-app language selector for the first FOSS release; the initial source release ships with English resources only.
- Removed release paths that depended on local/private signing artifacts, dummy signing values, or app-store-only assumptions.

### Release readiness
- Added F-Droid metadata, Fastlane store metadata, dependency/license documentation, privacy notes, security notes, and contributor guidance.
- Release builds now stay unsigned when local signing keys are absent, and `pixelplayer.disableReleaseSigning=true` forces unsigned verification builds even on a maintainer machine.
- Documented third-party asset and dependency licenses, including native/binary Maven artifacts and JitPack source trails.

### Security and privacy
- The loopback cloud-stream proxy now requires a per-session token so other apps on the device cannot stream the user's cloud library by guessing local proxy URLs.
- Backup restore now ignores preference keys owned by dedicated module handlers, preventing crafted global-settings payloads from bypassing module validation.
- Release logging is tightened so HTTP request headers and remaining raw Android logs do not bypass the Timber release filter.

### App polish included in this FOSS release
- Added smart playlist persistence, duplicate-track scanning, playback speed control, clearer playback/sync failure messages, and retry actions on album/artist detail failures.
- Improved accessibility for toggle states and song row actions.
