<p align="center">
  <img src="assets/MusicLi.svg" alt="MusicLi Icon" height="220"/>
</p>

<h1 align="center">MusicLi</h1>

<p align="center">
 A Local-first beautiful Android music player with self-hosted and Jio-Saavn song streaming and downloads,  in-player Youtube music video playback, Multiple queues, home discover carousel and horizontal play queue, multi-provider synced lyrics lookup and bulk auto lyrics embed and download, cast and Android-auto support.
</p>

<p align="center">
  <a href="https://github.com/dr-liki/MusicLi/releases/latest">
    <img src="https://img.shields.io/github/v/release/dr-liki/MusicLi?include_prereleases&logo=github&style=for-the-badge&label=Latest%20Release" alt="Latest release">
  </a>
  <a href="https://github.com/dr-liki/MusicLi/releases">
    <img src="https://img.shields.io/github/downloads/dr-liki/MusicLi/total?logo=github&style=for-the-badge" alt="Total downloads">
  </a>
  <img src="https://img.shields.io/badge/Android-11%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android 11+">
  <img src="https://img.shields.io/badge/License-GPLv3-blue?style=for-the-badge" alt="GPLv3 license">
</p>

<p align="center">
  <img src="assets/screenshot1.jpg" alt="MusicLi Home screen" width="195"/>
  <img src="assets/screenshot2.jpg" alt="MusicLi Now Playing with synced cover video" width="195"/>
  <img src="assets/screenshot3.jpg" alt="MusicLi Romanized and translated synced lyrics" width="195"/>
  <img src="assets/screenshot4.jpg" alt="MusicLi Lyrics provider priority settings" width="195"/>
  <img src="assets/screenshot5.jpg" alt="MusicLi Bulk auto-embed synced lyrics" width="195"/>
  <img src="assets/screenshot6.jpg" alt="MusicLi Explore discovery hub" width="195"/>
  <img src="assets/screenshot7.jpg" alt="MusicLi Streaming Now Playing screen" width="195"/>
</p>

## What It Is

MusicLi (`com.drliki.MusicLi`) is an independent, free and open-source Android music player forked from [PixelPlayerOSS](https://github.com/PixelPlayerHQ/PixelPlayerOSS) and maintained by [@dr-liki](https://github.com/dr-liki). Built with Kotlin, Jetpack Compose, Material 3 Expressive, and AndroidX Media3 + FFmpeg, it keeps your local music library first while giving you full control over optional self-hosted servers and online enrichment.

The app works **100% offline by default**. No ads, no analytics, and no telemetry; optional Google Cast discovery (`play-services-cast-framework` & AndroidX MediaRouter) runs zero background scans until the Audio Output sheet opens and can be disabled anytime under **Connected Devices & Casting**.

## Features

### Material 3 Expressive UI & Personalization
- **Dynamic Design System, Now Playing Layouts & Icon Switcher**: Adaptive Material 3 Expressive interface with **Classic**, **Expressive** (full-bleed blurred artwork), **Kinetic**, and **Studio Dock** Now Playing layouts, album-art dynamic palettes, AMOLED/light/dark themes, live **Editorial / Classic** app icon switching (`AppIconManager`) & redesigned acoustic-ripple splash screen, configurable auto-scrolling marquee typography, blur effects, and high-refresh-rate controls.
- **Home, Saved Queues & Discovery Surfaces**: Endless **circular Home Discover carousel** with independent top & bottom gradient scrims, selectable **Horizontal play** queue display modes, Square Carousel **Recently Added** shelf, modern **Resume queues** card shelf (stretched `Resume` pill and matched `36.dp` Preview/Delete/3-dot controls with remaining duration progress bar), dedicated **Saved Queues** library with tablet two-pane **Preview** & Edit mode, Quick Settings **Resume Queue** tile with in-shade Queue Picker, and Glance home widgets with clickable Queue Switcher badges & Saved Queues chips.

### Playback, Multi-Queue & Connected Devices
- **Media3 + FFmpeg & Bit-Perfect Output**: Hardware and Jellyfin FFmpeg decoding for `MP3`, `FLAC`, `AAC`, `OGG`, `WAV`, `M4A`, plus gapless playback, crossfade, custom track transitions, USB DAC bit-perfect output (Android 14+), and external audio file opening.
- **Multi-Queue Playback**: Separate persistent queues for Folders, Albums, Artists, Playlists, Genres, Mixes, Search, Explore collections/search, Navidrome, Jellyfin, and manual custom queues—each restoring its exact last track, position, repeat/shuffle state, and optional per-queue playback speed (`0.25×`–`3×`). Supports pinning, locking (eviction & cursor freeze protection), splitting at track, copying/moving/merging tracks via a unified **Queue options** sheet, finish auto-advance chains, drag-to-reorder queue history, and `.pxpl` backup/restore.
- **Chromecast & Unified Output Sheet**: Cast speaker discovery merged directly inside `"Play on"` (`AudioOutputBottomSheet`) alongside Phone, Bluetooth, and Bit-Perfect USB outputs—backed by an authenticated local HTTP range server (`MediaFileHttpServerService`), lossless ALAC/FLAC/AC3-to-AAC Cast transcoding, and Explore/Jellyfin/Navidrome proxy streaming.
- **Playback Controls, Play Next Modes & Effects**: Switch **Play Next** between *After Playing Track* and sequential queuing inline from menus, reorderable queue with swipe-to-dismiss undo, sleep timer, Equalizer with custom/pinned presets and DSP effects, dual-deck DJ Mashup, and timestamped Audio Bookmarks.
- **Connected Devices & Android Auto**: Dedicated **Connected Devices & Casting** settings category with runtime toggles for **Enable Chromecast** and **Enable Android Auto** (plus **Offline library only on Android Auto**), built-in Android Auto media browse tree (*Saved Queues*, *For You & Mixes*, *Recently Played*, *Liked Songs*, *Albums*, *Artists*, *Playlists*, *Genres*, *Folders*, *Shuffle All*), grid/list layout hints, car Queue drawer support, playback resumption, and multi-entity search.

### Local Library & Management
- **Structured Browsing & Smart Mixes**: Expanding **Search** button in the Library top bar (with recent searches), fast-scrolling Songs (with release year sort), Albums, Artists, Mosaic/Tonal/Classic **Genres** tab (with persistent sort, Asc/Desc direction, date/year/duration sorts & metadata badges), **Years** library & Decade grouping (plus Search filter), Folders, **Liked** (with independent toolbar cycling filter `All → JioSaavn → Offline → Online → All`), **Playlists** (with dynamic source badges and populated-only toolbar cycling filter), Recently Played, Daily Mix, and offline Smart Mix generation.
- **Audio Cutter, Metadata & Maintenance**: Built-in MD3 Expressive **Audio cutter & effects editor** (local songs and downloaded offline cloud tracks; Trim/Cut-out, stereo Cera DSP effects, `M4A 128/320` & `FLAC lossless` export, metadata/artwork/lyrics preservation), multi-source online **Edit Song** metadata search (`iTunes`, `JioSaavn`, `Deezer` with geo-block playlist fallback, **Year**, and **Save language as genre**), dedicated **Online** cover art & artist image pickers with a 2×2 **Cover art options** grid, single and batch ID3/Vorbis/MP4 tag + crop-ready cover-art editor, duplicate song scanner, delimiter configuration, directory include/exclude manager, and Storage Sense cache analyzer.
- **Playlist Source Badges & Explore Discovery**: Dynamic `PlaylistSourceTag` badges (`Local`, `JioSaavn`, `Navidrome`, `Jellyfin`, `Smart`, `Smart Mix`, `Mix`) with custom playlist cover colors and M3U/backup compatibility; **Explore** discovery featuring **Popular Playlists**, **Start Radio** / non-repeating auto-play replenishment, 2-row detail sheet headers (`Play` / `Shuffle` / `Search` and `Add to playlist` / `Download all`), persistent JioSaavn **Like** support (Room `v12` `streamed_favorites` with `.pxpl` backup/restore), and JioSaavn deep links.
- **Listening Stats & Recap**: Room-backed listening analytics with dynamic MD3 coloring, custom date ranges, period comparisons, active streak and daily goal progress ring, completion vs. early-skip rates, 7×24 and yearly activity heatmaps, *Rising This Week* and *Rediscover Favorites* mixes, expandable Heavy Rotation leaderboards, CSV/JSON/ListenBrainz export & import, shareable Material You summary cards, and annual Musical Recap.

### Lyrics, Translation & Romanization
- **Multi-Format & 9-Provider Lookup**: Reads embedded audio tags and local `.lrc` / TTML files, and searches across `LRCLIB`, `BetterLyrics`, `lrc.red`, `Lastwave Lyrics`, `KuGou`, `JioSaavn`, `YouTube`, `NetEase`, and `Lyrics.ovh` with pre-filled Title & Artist search controls and optional auto-embedding.
- **Now Playing Mini Lyrics & Word Glow**: Live 1–2 line synced lyrics directly above the song title on Now Playing with syllable-level highlight sweep, auto-collapse on instrumental breaks, and tap-to-open full Lyrics.
- **Bulk Auto-Embed**: Priority-ordered library-wide synced lyrics fetcher with rate-limit pause/resume and MediaStore permission handling.
- **Translation & Phonetic Romanization**: On-demand live line translation plus offline Urdu and 7-script Indic phonetic romanization (including natural Tamil long-vowel and Aytham rules) alongside synced word/line highlighting.

### Explore, Synced Video & Self-Hosted Cloud
- **Explore Catalog & Offline Downloads**: Redesigned **Explore** feed with collapsing-header **See All** (`FeedWall` / `FeedMosaic` ↔ List toggle, search/sort, pagination), multi-select language chips (plus Malayalam, Marathi, Bengali, Gujarati), customizable **Default "All" feed languages** order in settings, dynamic JioSaavn home shelves, **Moods & Vibes** grid at the bottom, disk TTL caching, pull-to-refresh rotating feeds, streaming playback with direct artist navigation, persistent JioSaavn Likes, and offline M4A + `.lrc` downloads with automatic Title-Cased language genre tagging.
- **Synced Cover Videos, `9:16` Blurred Backdrop & PiP Mode**: Synced **YouTube cover-video** player with Flow-based extraction (PoToken/SABR/Brotli), decoder recovery & dropped-frame auto-downgrade, **Fit / Fill / Zoom** fullscreen resize modes with pinch-to-zoom/pan and double-tap ±10 s seek, tiered `4K`/`8K`/`HD` official video ranking modes, SponsorBlock intro-offset alignment, persistent `9:16` full-bleed blurred Now Playing video backdrop, **Picture-in-Picture (PiP)** mini-window playback (synced video or 1:1 album artwork with optional bottom lyric line and Prev/Play-Pause/Next actions), automatic and manual YouTube video matching, and fullscreen orientation lock.
- **Self-Hosted Servers & Enrichment**: **Navidrome / Subsonic** and **Jellyfin** account login, multi-library sync, streaming, and offline downloads; optional **ListenBrainz** scrobbling, **MusicBrainz** metadata matching, and **Deezer** artist portrait caching.

### Overview Matrix

| Area | Highlights |
| --- | --- |
| Playback & Multi-Queue | Media3 + Jellyfin FFmpeg decoder, gapless playback, crossfade, custom transitions, persistent Multi-Queue (pin/lock/split/chain/per-queue speed), Chromecast & Unified Output sheet, equalizer, mashup, audio bookmarks, sleep timer |
| Library & Stats | Local MediaStore scanning (`MP3`, `FLAC`, `AAC`, `OGG`, `WAV`, `M4A`), top-bar Search & Genre/Years tabs, dynamic playlist source badges & cycling filter, Liked source cycle, smart mixes, tag/cover-art & online image pickers, duplicate scanner, Storage Sense, deep Listening Stats & heatmaps, Recap |
| Self-Hosted | Navidrome/Subsonic and Jellyfin multi-library sync, streaming, resilient cover loading, and app-private offline downloads |
| Lyrics | Embedded tags, `.lrc`/TTML sidecars, 9-provider lookup (`Lastwave Lyrics`, `LRCLIB`, `BetterLyrics`, etc.) with optional auto-embed, Now Playing synced mini lyrics, priority-ordered bulk auto-embed, live translation, Urdu & 7-script Indic romanization |
| Explore & Video | Redesigned Explore (See All FeedWall/Mosaic, multi-select & custom language order, Moods & Vibes, disk cache), JioSaavn streaming, persistent Likes & offline M4A + LRC downloads, synced YouTube cover videos with `9:16` blurred Now Playing backdrop, PiP mode, and SponsorBlock offsets |
| UI & Platform | Album-art dynamic palette, Home Resume queues & circular carousel, Saved Queues split screen, Picture-in-Picture (`PipPlayerOverlay`), Vivo / iQOO OriginOS Music Card & Origin Island bridge (`MusicLi-*-vivo-origin.apk`), AMOLED theme, Glance widgets & QS Resume Queue tile, Connected Devices & Casting toggles, Android Auto, GitHub Releases updater |
| Backup & Sync | Encrypted (`AES-256-GCM`) and plain `.pxpl` backup/restore (with `PLAYBACK_QUEUES` schema `v7`) plus `.m3u8` folder sync (compatible with PixelPlayerOSS archives) |

## Migrating from PixelPlayerOSS

Because MusicLi uses its own package name (`com.drliki.MusicLi`) and signing key, Android installs it as a separate app:

1. In PixelPlayerOSS, export a `.pxpl` backup (`Settings → Backup & Restore`).
2. Install **MusicLi** from [GitHub Releases](https://github.com/dr-liki/MusicLi/releases).
3. Restore your `.pxpl` backup in MusicLi (during onboarding or in Settings) — playlists, stats, bookmarks, preferences, and `.m3u8` sync links carry right over.

## Download

Both **Stable** (`v*`) and **Alpha** (`v*-alpha.*`) builds are distributed exclusively on GitHub Releases and checked automatically in-app under **Settings → Updates**:

```text
https://github.com/dr-liki/MusicLi/releases
```

Package ID (for Obtainium / Android):

```text
com.drliki.MusicLi
```

Optional **Vivo / iQOO OriginOS** build (`MusicLi-<version>-vivo-origin.apk`, package ID `com.tencent.qqmusic`, `-PvivoOrigin=true`) enables OriginOS lock-screen card & Origin Island synced lyrics, loop mode, heart favorites, and queue/favorites/local lists with isolated in-app updates.

## Online Services & Privacy

MusicLi separates offline playback from optional network lookups:

| Service | Purpose | Default |
| --- | --- | --- |
| Navidrome / Subsonic | Self-hosted library sync, streaming, and offline downloads | User login required |
| Jellyfin | Self-hosted library sync, streaming, and offline downloads | User login required |
| Chromecast (Google Cast) | Unified Audio Output speaker discovery, authenticated LAN media/artwork streaming, and AAC transcoding | On (zero background scan until Output sheet opens; toggleable in Connected Devices & Casting) |
| ListenBrainz | Optional scrobbling & now-playing reporting | Off (token required) |
| MusicBrainz | On-demand metadata matching and identifier enrichment | Only when requested |
| Online Lyrics | Multi-provider synced/plain lyrics search & optional auto-embed | On (can be disabled in setup/settings) |
| Google Translate | On-demand live translation of lyric lines | Only when requested |
| Deezer | Missing artist portrait lookup and local caching | On (can be disabled in setup/settings) |
| Song Explore (JioSaavn) | Explore discovery, streaming, and offline M4A downloads | On (can be disabled in setup/settings) |
| Synced Music Video | Auto/manual YouTube cover-video playback & SponsorBlock offsets | On (can be disabled in setup/settings) |
| GitHub Releases | In-app Stable & Alpha update checks from `dr-liki/MusicLi` | User-controlled |

## Requirements

| Requirement | Version |
| --- | --- |
| Android | 11 or newer (`minSdk = 30`) |
| JDK | 21 |
| Android SDK | `compileSdk = 37` / `targetSdk = 37` |

## Build From Source

```sh
git clone https://github.com/dr-liki/MusicLi.git
cd MusicLi
./gradlew :app:assembleDebug -Ppixelplayer.enableAbiSplits=false
```

Run unit tests:

```sh
./gradlew :app:testDebugUnitTest
```

Build a universal unsigned release APK:

```sh
./gradlew :app:assembleRelease -Ppixelplayer.enableAbiSplits=false -Ppixelplayer.disableReleaseSigning=true
```

## System Overview

MusicLi is a multi-module Android Kotlin + Jetpack Compose application (`:app` and `:baselineprofile`) built around Hilt dependency injection, Room SQLite persistence (`PixelPlayerDatabase` v12), AndroidX Media3 playback (`MusicService` + `DualPlayerEngine`), Multi-Queue persistence (`MultiQueueRepository`), optional Chromecast routing (`CastPlayer` + `MediaFileHttpServerService`), WorkManager background synchronization, and Material 3 Expressive UI.

```text
app/src/main/java/com/drliki/MusicLi/
- data/             Room, repositories, preferences, services, workers
- di/               Hilt modules and qualifiers
- presentation/     Compose screens, components, navigation, ViewModels
- ui/               Theme and Glance widgets
- utils/            Shared utilities

baselineprofile/      Macrobenchmark and baseline profile generation
```

## Subdirectories & System Boundaries

- **app**: [`./app/README.md`](./app/README.md) — Main Android application module (`com.drliki.MusicLi`) housing [`data`](./app/src/main/java/com/drliki/MusicLi/data/README.md), [`di`](./app/src/main/java/com/drliki/MusicLi/di/README.md), [`presentation`](./app/src/main/java/com/drliki/MusicLi/presentation/README.md), [`ui`](./app/src/main/java/com/drliki/MusicLi/ui/README.md), [`utils`](./app/src/main/java/com/drliki/MusicLi/utils/README.md), and [`assets`](./app/src/main/assets/README.md).
- **baselineprofile**: [`./baselineprofile/README.md`](./baselineprofile/README.md) — AndroidX Macrobenchmark and Baseline Profile instrumentation module (`:baselineprofile`) targeting `:app` for ART profile generation and startup/gesture benchmarks.

## Global Invariants

- **Offline-First Network Gating**: Local playback and MediaStore/Room browsing operate offline by default; optional remote services remain gated behind explicit user preferences, actions, or credentials.
- **Single-Source Persistence & Concurrency**: Room (`pixelplayer_database`, WAL mode, schema v12) and DataStore preferences serve as the single source of truth; long-lived `@Singleton` state holders coordinate across ViewModel lifecycles via `OwnerStack` and serialize critical disk/database writes (library sync commits, Multi-Queue snapshots & cursor updates, `.pxpl` backup/restore, M3U folder sync, and crash-safe metadata write-back).
- **Media3, Multi-Queue & Cast Isolation**: `MusicService` wraps playback through `FadingPlayer -> MappingPlayer -> PreviousButtonPlayer`, gates Android Auto access via `androidAutoEnabled`, restricts privileged custom commands, isolates external `ACTION_VIEW`/`ACTION_SEND` playback through `ExternalPlayerActivity` and `DualPlayerEngine`, and confines Google Cast media serving to token-authenticated LAN connections (`CastSessionSecurity`) when enabled.

## Global Side Effects

- **Local Storage & MediaStore**: Reads/writes Android `MediaStore`, SAF document trees, Room SQLite (`pixelplayer_database`), DataStore preferences, audio file metadata/cover art, and app-private cache/files directories (`image_cache`, `explore_stream_cache`, `cast_transcode_*.aac`, `metadata_recovery`, `artist_art_*.jpg`, `lyrics/*.json`).
- **System Services & Background Execution**: Runs foreground `MusicService` media playback and notifications, on-demand `MediaFileHttpServerService` when casting, `WorkManager` sync/download/scrobble/update workers, `AlarmManager` sleep timer alarms, Glance widget & Quick Settings `ResumeQueueTileService` updates, and `ProcessLifecycleOwner` / `MediaStore` observers.
- **External Network Integrations**: When enabled or authenticated by the user, executes OkHttp/Retrofit requests against configured Navidrome/Subsonic, Jellyfin, ListenBrainz, LRCLIB/multi-provider lyrics, Google Translate, Deezer, MusicBrainz, JioSaavn/YouTube/SponsorBlock, and GitHub Releases endpoints.

## System Verification

- Run: `./gradlew :app:testDebugUnitTest`
- Baseline Profile (connected device/emulator): `./gradlew :baselineprofile:generateBaselineProfile`

## Tech Stack

| Area | Technology |
| --- | --- |
| Language | Kotlin |
| UI | Jetpack Compose |
| Design | Material 3 Expressive |
| Playback | AndroidX Media3, ExoPlayer, FFmpeg, Google Cast SDK, MediaRouter |
| Database | Room |
| Dependency Injection | Hilt |
| Preferences | DataStore |
| Background Work | WorkManager |
| Networking | Retrofit, OkHttp, Ktor |
| Images | Coil |
| Metadata | TagLib, JAudioTagger |

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md), [docs/RELEASE.md](docs/RELEASE.md), [PRIVACY.md](PRIVACY.md), and [SECURITY.md](SECURITY.md).

## Acknowledgements

MusicLi builds on the work of the open-source Android audio community and is inspired by several projects:

### Upstream & Original Authors
- **[PixelPlayerOSS](https://github.com/PixelPlayerHQ/PixelPlayerOSS)** by **[@lostf1sh](https://github.com/lostf1sh)** — FOSS upstream base and architecture that MusicLi is forked from.
- **PixelPlayer** by **[@theovilardo](https://github.com/theovilardo)** — Original author of PixelPlayer, its Material 3 Expressive player design, and Chromecast integration architecture.

### Inspiration & Related Projects
- **[PixelMusic](https://github.com/ianshulyadav/PixelMusic)** by **[@ianshulyadav](https://github.com/ianshulyadav)** — Explore UI and discovery card design inspiration.
- **[Rhythm](https://github.com/cromaguy/Rhythm)** by **[@cromaguy](https://github.com/cromaguy)** — Privacy-first Material 3 Expressive Android music player inspiration.
- **[LastWave-Native](https://github.com/Clash-Projects/LastWave-native)** by **[Clash-Projects](https://github.com/Clash-Projects)** — Audiophile playback and modern Material UI feature inspiration.

### Open-Source Libraries & Assets
- **Media & Audio Engine**: AndroidX Media3 / ExoPlayer, Jellyfin FFmpeg Decoder (`media3-ffmpeg-decoder`), TagLib (`Kyant0/taglib`), JAudioTagger, and JSyn.
- **UI & Graphics**: Jetpack Compose, Material 3 Expressive, `smooth-corner-rect-android-compose`, Coil, Wavy Slider, Capturable, Reorderable, and AndroidX Glance.
- **Architecture & Data**: Kotlin, Hilt, Room, DataStore, WorkManager, Retrofit, OkHttp, and Ktor.
- **Lyrics, Phonetics & Typography**: Kuromoji, `pinyin4j`, Wikidata CC0 artist-genre mappings, Google Sans Flex, and Roboto Flex (`SIL OFL 1.1`).

See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for complete license details.

### Self-Hosted & Community Services
- Navidrome / Subsonic, Jellyfin, ListenBrainz, MusicBrainz, LRCLIB & community lyrics providers, SponsorBlock, and Deezer.

## License

MusicLi is licensed under the [GNU General Public License v3.0](LICENSE) (`SPDX-License-Identifier: GPL-3.0-or-later`).

```text
MusicLi (forked from PixelPlayerOSS)
Copyright (C) 2026 Theo Vilardo
Copyright (C) 2026 MusicLi Contributors

This program is free software: you can redistribute it and/or modify
it under the terms of the GNU General Public License as published by
the Free Software Foundation, either version 3 of the License, or
(at your option) any later version.
```

Distributed APKs include third-party components under their own licenses (including `org.jellyfin.media3:media3-ffmpeg-decoder` under GPL-3.0); see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

<p align="center">
  Maintained by <a href="https://github.com/dr-liki">dr-liki</a>
</p>
