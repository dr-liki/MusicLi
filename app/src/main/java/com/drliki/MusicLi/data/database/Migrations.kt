package com.drliki.MusicLi.data.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Returns true if [table] already has a column named [column].
 *
 * Platform Auto Backup can restore a database that reports the right schema version but whose
 * columns have drifted, so migrations guard each `ALTER` with this check instead of assuming a
 * bare `ADD COLUMN` is safe (see the migration notes in CLAUDE.md / CONTRIBUTING).
 */
private fun SupportSQLiteDatabase.hasColumn(table: String, column: String): Boolean {
    query("PRAGMA table_info(`$table`)").use { cursor ->
        val nameIndex = cursor.getColumnIndex("name")
        if (nameIndex < 0) return false
        while (cursor.moveToNext()) {
            if (cursor.getString(nameIndex) == column) return true
        }
    }
    return false
}

private fun SupportSQLiteDatabase.addColumnIfMissing(table: String, column: String, ddl: String) {
    if (!hasColumn(table, column)) {
        execSQL("ALTER TABLE `$table` ADD COLUMN $ddl")
    }
}

/**
 * v1 -> v2: album-artist support for the unified library (issue #8).
 *
 * - `songs.album_artist_id`: id of the *effective* album artist (the song's `album_artist` when
 *   present, otherwise its primary track artist). Source-independent, so the "Group by Album
 *   Artist" Artists tab can collapse on it at runtime without forcing a re-sync.
 * - `navidrome_songs.album_artist` / `jellyfin_songs.album_artist`: carry the server's
 *   album-artist tag through the cloud cache so the unified projection can populate the above.
 *
 * Additive and idempotent — each column is added only when missing. `album_artist_id` is then
 * backfilled to the existing primary artist so the collapsed Artists tab is populated before the
 * next library sync recomputes precise values (e.g. collapsing compilations under one artist).
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addColumnIfMissing("songs", "album_artist_id", "`album_artist_id` INTEGER NOT NULL DEFAULT 0")
        db.addColumnIfMissing("navidrome_songs", "album_artist", "`album_artist` TEXT")
        db.addColumnIfMissing("jellyfin_songs", "album_artist", "`album_artist` TEXT")

        db.execSQL("UPDATE songs SET album_artist_id = artist_id WHERE album_artist_id = 0")

        db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_album_artist_id` ON `songs` (`album_artist_id`)")
    }
}

/**
 * v2 -> v3: opt-in ListenBrainz scrobbling + MusicBrainz identifier storage.
 *
 * - `listenbrainz_pending_listens`: offline scrobble queue. Rows snapshot track metadata at
 *   enqueue time and are deleted on successful submission or permanent rejection.
 * - `songs.mb_recording_id` / `mb_release_id` / `mb_artist_id`: MusicBrainz identifiers, read
 *   from embedded file tags or applied via tag lookup. Scrobbles carry the recording MBID when
 *   known for better server-side matching.
 *
 * Additive and idempotent, per the Auto Backup drift guard above.
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
                CREATE TABLE IF NOT EXISTS `listenbrainz_pending_listens` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `listened_at_ms` INTEGER NOT NULL,
                    `track_name` TEXT NOT NULL,
                    `artist_name` TEXT NOT NULL,
                    `release_name` TEXT,
                    `duration_ms` INTEGER,
                    `recording_mbid` TEXT,
                    `source` TEXT NOT NULL,
                    `attempts` INTEGER NOT NULL DEFAULT 0,
                    `created_at_ms` INTEGER NOT NULL
                )
            """.trimIndent()
        )

        db.addColumnIfMissing("songs", "mb_recording_id", "`mb_recording_id` TEXT")
        db.addColumnIfMissing("songs", "mb_release_id", "`mb_release_id` TEXT")
        db.addColumnIfMissing("songs", "mb_artist_id", "`mb_artist_id` TEXT")
    }
}

/**
 * v3 -> v4: audio bookmarks — named position markers inside a track (audiobooks, DJ sets,
 * podcasts), grouped per song on the Bookmarks screen.
 *
 * `audio_bookmarks` snapshots song metadata at save time so a bookmark stays presentable even
 * if the underlying song leaves the library. Additive and idempotent, per the Auto Backup
 * drift guard above.
 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
                CREATE TABLE IF NOT EXISTS `audio_bookmarks` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `song_id` TEXT NOT NULL,
                    `song_title` TEXT NOT NULL,
                    `artist_name` TEXT NOT NULL,
                    `album_art_uri` TEXT,
                    `title` TEXT NOT NULL,
                    `timestamp_ms` INTEGER NOT NULL,
                    `created_time` INTEGER NOT NULL
                )
            """.trimIndent()
        )
    }
}

/** v4 -> v5: app-private offline copies of Navidrome and Jellyfin tracks. */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
                CREATE TABLE IF NOT EXISTS `offline_tracks` (
                    `download_id` TEXT NOT NULL,
                    `attempt_id` TEXT NOT NULL,
                    `song_id` TEXT NOT NULL,
                    `source_uri` TEXT NOT NULL,
                    `provider` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `mime_type` TEXT,
                    `local_path` TEXT,
                    `state` TEXT NOT NULL,
                    `bytes_downloaded` INTEGER NOT NULL,
                    `total_bytes` INTEGER,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    `error_message` TEXT,
                    PRIMARY KEY(`download_id`)
                )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_offline_tracks_source_uri` " +
                "ON `offline_tracks` (`source_uri`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_offline_tracks_song_id` " +
                "ON `offline_tracks` (`song_id`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_offline_tracks_state` " +
                "ON `offline_tracks` (`state`)"
        )
    }
}

/**
 * v5 -> v6: playlist positions are unique, while song ids may repeat.
 *
 * M3U playlists can intentionally contain the same track more than once. The previous
 * `(playlist_id, song_id)` primary key silently collapsed those entries during persistence.
 * Existing rows are copied in their current order and assigned dense positions so even legacy
 * databases with duplicate sort values migrate without dropping a song.
 */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("DROP TABLE IF EXISTS `playlist_songs_v6`")
        db.execSQL(
            """
                CREATE TABLE `playlist_songs_v6` (
                    `playlist_id` TEXT NOT NULL,
                    `song_id` TEXT NOT NULL,
                    `sort_order` INTEGER NOT NULL,
                    PRIMARY KEY(`playlist_id`, `sort_order`)
                )
            """.trimIndent()
        )
        db.execSQL(
            """
                INSERT INTO `playlist_songs_v6` (`playlist_id`, `song_id`, `sort_order`)
                SELECT
                    `playlist_id`,
                    `song_id`,
                    ROW_NUMBER() OVER (
                        PARTITION BY `playlist_id`
                        ORDER BY `sort_order`, `rowid`
                    ) - 1
                FROM `playlist_songs`
            """.trimIndent()
        )
        db.execSQL("DROP TABLE `playlist_songs`")
        db.execSQL("ALTER TABLE `playlist_songs_v6` RENAME TO `playlist_songs`")
        db.execSQL(
            "CREATE INDEX `index_playlist_songs_playlist_id_sort_order` " +
                "ON `playlist_songs` (`playlist_id`, `sort_order`)"
        )
        db.execSQL(
            "CREATE INDEX `index_playlist_songs_song_id` ON `playlist_songs` (`song_id`)"
        )
    }
}

/**
 * v6 -> v7: synced music videos — maps song keys to official or user-chosen video IDs,
 * video metadata, and manual override status.
 */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
                CREATE TABLE IF NOT EXISTS `synced_videos` (
                    `song_key` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `artist` TEXT NOT NULL,
                    `video_id` TEXT NOT NULL,
                    `video_title` TEXT,
                    `video_channel` TEXT,
                    `duration_seconds` INTEGER,
                    `is_manual_override` INTEGER NOT NULL,
                    `updated_at_ms` INTEGER NOT NULL,
                    PRIMARY KEY(`song_key`)
                )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_synced_videos_video_id` ON `synced_videos` (`video_id`)"
        )
    }
}

val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
                CREATE TABLE IF NOT EXISTS `playback_events` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `song_id` TEXT NOT NULL,
                    `timestamp` INTEGER NOT NULL,
                    `duration_ms` INTEGER NOT NULL,
                    `start_timestamp` INTEGER NOT NULL,
                    `end_timestamp` INTEGER NOT NULL,
                    `track_duration_ms` INTEGER NOT NULL,
                    `source_type` TEXT NOT NULL
                )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_playback_events_song_id` ON `playback_events` (`song_id`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_playback_events_end_timestamp` ON `playback_events` (`end_timestamp`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_playback_events_start_timestamp` ON `playback_events` (`start_timestamp`)"
        )
        db.execSQL(
            """
                CREATE TABLE IF NOT EXISTS `streamed_song_snapshots` (
                    `song_id` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `artist` TEXT NOT NULL,
                    `album` TEXT NOT NULL,
                    `album_artist` TEXT,
                    `genre` TEXT,
                    `album_art_uri` TEXT,
                    `content_uri` TEXT NOT NULL,
                    `duration_ms` INTEGER NOT NULL,
                    `year` INTEGER NOT NULL,
                    `mime_type` TEXT,
                    `bitrate` INTEGER,
                    `sample_rate` INTEGER,
                    `updated_at_ms` INTEGER NOT NULL,
                    PRIMARY KEY(`song_id`)
                )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_streamed_song_snapshots_updated_at_ms` ON `streamed_song_snapshots` (`updated_at_ms`)"
        )
    }
}

/**
 * v8 -> v9: multi-queue persistence — stores named/per-context playback queues, their active
 * and original unshuffled track lists, per-queue cursor/position, and lock/pin/sync/chain metadata.
 */
val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
                CREATE TABLE IF NOT EXISTS `playback_queues` (
                    `queue_id` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `source_type` TEXT NOT NULL,
                    `context_ref` TEXT,
                    `playlist_id` TEXT,
                    `track_count` INTEGER NOT NULL DEFAULT 0,
                    `current_index` INTEGER NOT NULL DEFAULT 0,
                    `current_media_id` TEXT,
                    `current_title` TEXT,
                    `current_artist` TEXT,
                    `current_artwork_uri` TEXT,
                    `current_duration_ms` INTEGER NOT NULL DEFAULT 0,
                    `current_position_ms` INTEGER NOT NULL DEFAULT 0,
                    `total_duration_ms` INTEGER NOT NULL DEFAULT 0,
                    `remaining_duration_ms` INTEGER NOT NULL DEFAULT 0,
                    `is_shuffle_enabled` INTEGER NOT NULL DEFAULT 0,
                    `repeat_mode` INTEGER NOT NULL DEFAULT 0,
                    `is_pinned` INTEGER NOT NULL DEFAULT 0,
                    `is_locked` INTEGER NOT NULL DEFAULT 0,
                    `sync_mode` TEXT NOT NULL DEFAULT 'live_sync',
                    `finish_action` TEXT NOT NULL DEFAULT 'stop',
                    `chain_target_queue_id` TEXT,
                    `is_active` INTEGER NOT NULL DEFAULT 0,
                    `has_streaming_items` INTEGER NOT NULL DEFAULT 0,
                    `artwork_uris_json` TEXT NOT NULL DEFAULT '[]',
                    `last_played_at_ms` INTEGER NOT NULL DEFAULT 0,
                    `updated_at_ms` INTEGER NOT NULL DEFAULT 0,
                    `created_at_ms` INTEGER NOT NULL DEFAULT 0,
                    PRIMARY KEY(`queue_id`)
                )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_playback_queues_is_active` ON `playback_queues` (`is_active`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_playback_queues_is_pinned_last_played_at_ms` ON `playback_queues` (`is_pinned`, `last_played_at_ms`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_playback_queues_last_played_at_ms` ON `playback_queues` (`last_played_at_ms`)"
        )
        db.execSQL(
            """
                CREATE TABLE IF NOT EXISTS `playback_queue_items` (
                    `queue_id` TEXT NOT NULL,
                    `order_kind` TEXT NOT NULL,
                    `sort_order` INTEGER NOT NULL,
                    `media_id` TEXT NOT NULL,
                    `uri` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `artist` TEXT NOT NULL,
                    `artist_id` INTEGER NOT NULL DEFAULT -1,
                    `album_title` TEXT NOT NULL DEFAULT '',
                    `album_id` INTEGER NOT NULL DEFAULT -1,
                    `album_artist` TEXT,
                    `path` TEXT NOT NULL DEFAULT '',
                    `artwork_uri` TEXT,
                    `duration_ms` INTEGER NOT NULL DEFAULT 0,
                    `genre` TEXT,
                    `track_number` INTEGER NOT NULL DEFAULT 0,
                    `disc_number` INTEGER,
                    `year` INTEGER NOT NULL DEFAULT 0,
                    `date_added` INTEGER NOT NULL DEFAULT 0,
                    `mime_type` TEXT,
                    `bitrate` INTEGER,
                    `sample_rate` INTEGER,
                    `playlist_id` TEXT,
                    `navidrome_id` TEXT,
                    `jellyfin_id` TEXT,
                    PRIMARY KEY(`queue_id`, `order_kind`, `sort_order`),
                    FOREIGN KEY(`queue_id`) REFERENCES `playback_queues`(`queue_id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_playback_queue_items_queue_id_order_kind_sort_order` ON `playback_queue_items` (`queue_id`, `order_kind`, `sort_order`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_playback_queue_items_media_id` ON `playback_queue_items` (`media_id`)"
        )
    }
}

/**
 * v9 -> v10: Per-queue playback speed override column on `playback_queues`.
 *
 * Nullable REAL (`NULL` inherits global playback speed; non-null applies a queue-specific speed).
 */
val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addColumnIfMissing("playback_queues", "playback_speed", "`playback_speed` REAL")
    }
}

/**
 * v10 -> v11: Mix playlists (PR #268) — a pair rule can carry an authored DJ-style transition
 * (start point, window and volume keyframes) as JSON. Existing rules keep a NULL column.
 */
val MIGRATION_10_11 = object : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addColumnIfMissing("transition_rules", "mixJson", "`mixJson` TEXT")
    }
}

/**
 * v11 -> v12: Persistent favorites table for streamed providers (e.g. JioSaavn / Explore) whose
 * non-numeric IDs cannot be stored in the `Long`-keyed `favorites` table joined to `songs`.
 */
val MIGRATION_11_12 = object : Migration(11, 12) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `streamed_favorites` (
                `song_id` TEXT NOT NULL,
                `provider` TEXT NOT NULL,
                `title` TEXT NOT NULL,
                `artist` TEXT NOT NULL,
                `album_name` TEXT NOT NULL,
                `album_art_uri` TEXT,
                `content_uri` TEXT NOT NULL,
                `duration_ms` INTEGER NOT NULL,
                `year` INTEGER NOT NULL,
                `genre` TEXT,
                `timestamp` INTEGER NOT NULL,
                PRIMARY KEY(`song_id`)
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_streamed_favorites_timestamp` ON `streamed_favorites` (`timestamp`)"
        )
    }
}

/**
 * v12 -> v13: Adds permanent per-video manual sync offset nudge (`manual_offset_ms`) for synced
 * music videos so users can fine-tune video-to-audio alignment across restarts and backups.
 */
val MIGRATION_12_13 = object : Migration(12, 13) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "ALTER TABLE `synced_videos` ADD COLUMN `manual_offset_ms` INTEGER NOT NULL DEFAULT 0"
        )
    }
}

