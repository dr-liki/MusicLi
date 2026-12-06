# Service Cast (`data/service/cast`)

## Overview
Google Cast configuration, codec detection, MIME type normalization, and immutable remote-playback projection helpers under `com.drliki.MusicLi.data.service.cast`.

## Interface
- `[CastOptionsProvider.kt:CastOptionsProvider]`: `OptionsProvider` registered via manifest metadata configuring `DEFAULT_MEDIA_RECEIVER_APPLICATION_ID`, Cast notification actions (`ACTION_TOGGLE_PLAYBACK`, `ACTION_STOP_CASTING`), and `CastMediaOptions`.
- `[CastAudioMimeUtils.kt]`: MIME helpers (`AUDIO_OGG`, `AUDIO_OGG_OPUS`, `AUDIO_OGG_VORBIS`, `baseMimeType`, `toCastSupportedMimeTypeOrNull`, `resolveOggContentType`, `isExactOggContentType`, `isCastSeekUnstableContentType`) normalizing local and remote stream content types for Cast receivers.
- `[IsoBmffAudioCodecDetector.kt:IsoBmffAudioCodecDetector]`: Header parser (`detectAudioCodec`) distinguishing lossless `alac` inside `.m4a` / ISO-BMFF containers from AAC (`mp4a`) streams.
- `[CastRemotePlaybackState.kt:CastRemotePlaybackState]`: Stateless mapper (`project`) converting raw Cast receiver state (queue items, media status, active item index, repeat mode, stream position, connection state) into app-facing UI state snapshots without reading mutable Android Views.

## Invariants
- `[CastAudioMimeUtils.kt:toCastSupportedMimeTypeOrNull]` accepts only MIME types supported cleanly by the Default Media Receiver and leaves container probing deterministic.
- `[IsoBmffAudioCodecDetector.kt:detectAudioCodec]` inspects container sample entry boxes (`alac` / `mp4a`) from bounded byte prefixes.

## Side Effects
- `[CastOptionsProvider.kt:CastOptionsProvider]` is instantiated by Google Cast SDK (`CastContext`) only when Cast discovery or session management initializes.

## Verification
- Run: `./gradlew :app:testDebugUnitTest`
