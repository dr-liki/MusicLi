# Service HTTP (`data/service/http`)

## Overview
Local HTTP server and session security layer (`MediaFileHttpServerService` + `CastSessionSecurity`) streaming local tracks, artwork, proxied cloud audio (Explore/JioSaavn, Jellyfin, Navidrome), and ALAC/FLAC/AC3-to-AAC transcodes to Google Cast receivers under `com.drliki.MusicLi.data.service.http`.

## Interface
- `[MediaFileHttpServerService.kt:MediaFileHttpServerService]`: Ktor CIO `Service` started on demand during Cast sessions (`ACTION_START_SERVER`, `ACTION_STOP_SERVER`, `EXTRA_CAST_DEVICE_IP`), serving byte-range audio streams, embedded/cached artwork, upstream proxy routes (`executeUpstream`), ALAC/FLAC/AC3-to-AAC transcoding (`cacheDir/cast_transcode_<songId>.aac`, `evictTranscodeCache`), and structured failure telemetry (`FailureReason`).
- `[CastSessionSecurity.kt:CastSessionSecurity]` & `[CastSessionSecurity.kt:CastAccessPolicy]`: Internal access policy helper (`AUTH_QUERY_PARAMETER`, `buildAccessPolicy`, `isLoopbackAddress`, `isAuthorizedClientAddress`, `isAuthorizedSongRequest`, `buildSongUrl`, `buildArtUrl`, `buildLoopbackSongUrl`, `redactAuthToken`).

## Invariants
- `[CastSessionSecurity.kt:CastSessionSecurity]` validates per-session `auth` query tokens, restricts song routes to the active `allowedSongIds` allowlist, and restricts non-loopback requests to the connected Cast device IP allowlist when known.
- `[MediaFileHttpServerService.kt:MediaFileHttpServerService]` accepts byte-range requests (`Range` / `206 Partial Content`) cleanly across local files, transcode cache files, and proxied streams.

## Side Effects
- `[MediaFileHttpServerService.kt:MediaFileHttpServerService]` binds a local TCP socket via Ktor CIO, reads local/MediaStore streams, executes FFmpeg/MediaCodec transcoding to `cacheDir/cast_transcode_<songId>.aac`, and proxies remote HTTP streams when casting online songs.

## Verification
- Run: `./gradlew :app:testDebugUnitTest`
