package com.drliki.MusicLi.data.stats

import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.drliki.MusicLi.data.database.PlaybackEventEntity
import com.drliki.MusicLi.data.explore.SAAVN_SONG_ID_PREFIX
import com.drliki.MusicLi.data.model.Song
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.min
import kotlin.math.roundToInt

enum class PlaybackSourceCategory(val label: String) {
    OFFLINE("Offline"),
    EXPLORE("Explore"),
    NAVIDROME("Navidrome"),
    JELLYFIN("Jellyfin"),
}

data class SourceBreakdown(
    val category: PlaybackSourceCategory,
    val durationMs: Long,
    val playCount: Int,
    val uniqueSongs: Int,
)

data class CompletionInsights(
    val fullPlayCount: Int = 0,
    val partialPlayCount: Int = 0,
    val earlySkipCount: Int = 0,
    val completionRatePercent: Int = 0,
) {
    val totalClassifiedPlays: Int get() = fullPlayCount + partialPlayCount + earlySkipCount
}

data class DayHeatmapCell(
    val date: LocalDate,
    val durationMs: Long,
)

data class ActivityHeatmapData(
    val hourDayMatrixMs: List<List<Long>> = List(7) { List(24) { 0L } },
    val yearlyCells: List<DayHeatmapCell> = emptyList(),
)

data class PeriodDeltaStats(
    val durationDeltaPercent: Int? = null,
    val playsDeltaPercent: Int? = null,
)

data class DiscoveryShelfData(
    val forgottenFavoriteSongIds: List<String> = emptyList(),
    val risingThisWeekSongIds: List<String> = emptyList(),
)

internal object PlaybackStatsAnalytics {

    private const val DAYS_FOR_REDISCOVER = 21L
    private const val RECENT_RISING_DAYS = 7L
    private const val PRIOR_BASELINE_DAYS = 21L
    private const val MAX_SHELF_ITEMS = 15

    private fun PlaybackStatsRepository.PlaybackEvent.safeEndMs(): Long =
        (endTimestamp ?: timestamp).coerceAtLeast(0L)

    private fun PlaybackStatsRepository.PlaybackEvent.safeStartMs(): Long {
        val end = safeEndMs()
        return (startTimestamp ?: (end - durationMs.coerceAtLeast(0L))).coerceIn(0L, end)
    }

    fun canonicalSongLookup(songs: List<Song>): Map<Pair<String, String>, String> {
        val lookup = HashMap<Pair<String, String>, String>(songs.size)
        // Prefer local MediaStore songs over streamed variants when combining versions.
        val sorted = songs.sortedBy { song -> if (song.id.toLongOrNull() != null) 0 else 1 }
        sorted.forEach { song ->
            val key = canonicalKey(song.title, song.displayArtist)
            if (key.first.isNotEmpty() && !lookup.containsKey(key)) {
                lookup[key] = song.id
            }
        }
        return lookup
    }

    fun resolveCanonicalSongId(
        songId: String,
        songMap: Map<String, Song>,
        canonicalLookup: Map<Pair<String, String>, String>,
    ): String {
        val song = songMap[songId] ?: return songId
        val key = canonicalKey(song.title, song.displayArtist)
        return canonicalLookup[key] ?: songId
    }

    private fun canonicalKey(title: String, artist: String): Pair<String, String> {
        val cleanTitle = title.trim().lowercase(Locale.ROOT)
        val cleanArtist = artist.split(',', '&').firstOrNull().orEmpty().trim().lowercase(Locale.ROOT)
        return cleanTitle to cleanArtist
    }

    fun sourceCategoryForSongId(songId: String): PlaybackSourceCategory = when {
        songId.startsWith(SAAVN_SONG_ID_PREFIX) -> PlaybackSourceCategory.EXPLORE
        songId.startsWith("navidrome_") -> PlaybackSourceCategory.NAVIDROME
        songId.startsWith("jellyfin_") -> PlaybackSourceCategory.JELLYFIN
        else -> PlaybackSourceCategory.OFFLINE
    }

    fun computeSourceBreakdown(
        events: List<PlaybackStatsRepository.PlaybackEvent>,
    ): List<SourceBreakdown> {
        if (events.isEmpty()) return emptyList()
        val grouped = events.groupBy { sourceCategoryForSongId(it.songId) }
        return PlaybackSourceCategory.entries.mapNotNull { category ->
            val categoryEvents = grouped[category].orEmpty()
            if (categoryEvents.isEmpty()) return@mapNotNull null
            SourceBreakdown(
                category = category,
                durationMs = categoryEvents.sumOf { it.durationMs.coerceAtLeast(0L) },
                playCount = categoryEvents.size,
                uniqueSongs = categoryEvents.mapTo(HashSet()) { it.songId }.size,
            )
        }.sortedByDescending { it.durationMs }
    }

    fun computeCompletionInsights(
        events: List<PlaybackStatsRepository.PlaybackEvent>,
        songMap: Map<String, Song>,
    ): CompletionInsights {
        var fullPlays = 0
        var partialPlays = 0
        var earlySkips = 0
        events.forEach { event ->
            val listenedMs = event.durationMs.coerceAtLeast(0L)
            val trackMs = event.trackDurationMs.takeIf { it > 0L }
                ?: songMap[event.songId]?.duration?.takeIf { it > 0L }
                ?: 0L
            if (trackMs <= 0L) {
                if (listenedMs >= 30_000L) fullPlays++ else partialPlays++
                return@forEach
            }
            val fullThreshold = (trackMs * 0.60).toLong().coerceAtLeast(30_000L).coerceAtMost(trackMs)
            val skipThreshold = (trackMs * 0.30).toLong().coerceAtLeast(5_000L).coerceAtMost(trackMs / 2L)
            when {
                listenedMs >= fullThreshold -> fullPlays++
                listenedMs < skipThreshold -> earlySkips++
                else -> partialPlays++
            }
        }
        val total = fullPlays + partialPlays + earlySkips
        val completionPct = if (total > 0) ((fullPlays.toDouble() / total) * 100.0).roundToInt() else 0
        return CompletionInsights(
            fullPlayCount = fullPlays,
            partialPlayCount = partialPlays,
            earlySkipCount = earlySkips,
            completionRatePercent = completionPct.coerceIn(0, 100),
        )
    }

    fun computeCurrentStreakAndTodayDuration(
        allEvents: List<PlaybackStatsRepository.PlaybackEvent>,
        nowMillis: Long,
        zoneId: ZoneId,
    ): Pair<Int, Long> {
        if (allEvents.isEmpty()) return 0 to 0L
        val dailyTotals = HashMap<LocalDate, Long>()
        allEvents.forEach { event ->
            val start = event.safeStartMs()
            val end = event.safeEndMs()
            if (end <= start) return@forEach
            var cursor = start
            while (cursor < end) {
                val date = Instant.ofEpochMilli(cursor).atZone(zoneId).toLocalDate()
                val nextDayStart = date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
                val sliceEnd = min(end, nextDayStart)
                dailyTotals[date] = (dailyTotals[date] ?: 0L) + (sliceEnd - cursor).coerceAtLeast(0L)
                cursor = sliceEnd
            }
        }
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val todayMs = dailyTotals[today] ?: 0L
        val activeDates = dailyTotals.filterValues { it > 0L }.keys
        if (activeDates.isEmpty()) return 0 to todayMs

        var cursor = when {
            activeDates.contains(today) -> today
            activeDates.contains(today.minusDays(1)) -> today.minusDays(1)
            else -> return 0 to todayMs
        }
        var streak = 0
        while (activeDates.contains(cursor)) {
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak to todayMs
    }

    fun computePeriodDelta(
        currentDurationMs: Long,
        currentPlayCount: Int,
        previousDurationMs: Long,
        previousPlayCount: Int,
    ): PeriodDeltaStats {
        val durationPct = if (previousDurationMs > 0L) {
            (((currentDurationMs - previousDurationMs).toDouble() / previousDurationMs.toDouble()) * 100.0)
                .roundToInt()
        } else null
        val playsPct = if (previousPlayCount > 0) {
            (((currentPlayCount - previousPlayCount).toDouble() / previousPlayCount.toDouble()) * 100.0)
                .roundToInt()
        } else null
        return PeriodDeltaStats(durationDeltaPercent = durationPct, playsDeltaPercent = playsPct)
    }

    fun computePreviousWindowBounds(
        range: StatsTimeRange,
        startBound: Long?,
        endBound: Long,
    ): Pair<Long, Long>? {
        if (range == StatsTimeRange.ALL || startBound == null || endBound <= startBound) return null
        val spanMs = (endBound - startBound).coerceAtLeast(1L)
        val prevEnd = (startBound - 1L).coerceAtLeast(0L)
        val prevStart = (prevEnd - spanMs).coerceAtLeast(0L)
        return prevStart to prevEnd
    }

    fun computeActivityHeatmap(
        rangeEvents: List<PlaybackStatsRepository.PlaybackEvent>,
        allEvents: List<PlaybackStatsRepository.PlaybackEvent>,
        nowMillis: Long,
        zoneId: ZoneId,
    ): ActivityHeatmapData {
        // 7 rows (Mon=0 .. Sun=6) x 24 columns (0..23 hours)
        val matrix = Array(7) { LongArray(24) }
        rangeEvents.forEach { event ->
            var cursor = event.safeStartMs()
            val end = event.safeEndMs()
            while (cursor < end) {
                val zoned = Instant.ofEpochMilli(cursor).atZone(zoneId)
                val dayIdx = zoned.dayOfWeek.value - 1
                val hourIdx = zoned.hour.coerceIn(0, 23)
                val nextHourStart = zoned.withMinute(0).withSecond(0).withNano(0)
                    .plusHours(1).toInstant().toEpochMilli()
                val sliceEnd = min(end, nextHourStart)
                val slice = (sliceEnd - cursor).coerceAtLeast(0L)
                matrix[dayIdx][hourIdx] += slice
                cursor = if (sliceEnd > cursor) sliceEnd else end
            }
        }

        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val yearStartDate = today.minusDays(363)
        val yearStartMs = yearStartDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val dailyYearTotals = HashMap<LocalDate, Long>(365)
        allEvents.forEach { event ->
            if (event.safeEndMs() < yearStartMs) return@forEach
            var cursor = maxOf(event.safeStartMs(), yearStartMs)
            val end = minOf(event.safeEndMs(), nowMillis)
            while (cursor < end) {
                val date = Instant.ofEpochMilli(cursor).atZone(zoneId).toLocalDate()
                val nextDayStart = date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
                val sliceEnd = min(end, nextDayStart)
                dailyYearTotals[date] = (dailyYearTotals[date] ?: 0L) + (sliceEnd - cursor).coerceAtLeast(0L)
                cursor = if (sliceEnd > cursor) sliceEnd else end
            }
        }

        val yearlyCells = (0L..363L).map { offset ->
            val date = yearStartDate.plusDays(offset)
            DayHeatmapCell(date = date, durationMs = dailyYearTotals[date] ?: 0L)
        }

        return ActivityHeatmapData(
            hourDayMatrixMs = matrix.map { row -> row.toList() },
            yearlyCells = yearlyCells,
        )
    }

    fun computeDiscoveryShelves(
        allEvents: List<PlaybackStatsRepository.PlaybackEvent>,
        songMap: Map<String, Song>,
        nowMillis: Long,
    ): DiscoveryShelfData {
        if (allEvents.isEmpty() || songMap.isEmpty()) return DiscoveryShelfData()
        val rediscoverCutoff = nowMillis - TimeUnit.DAYS.toMillis(DAYS_FOR_REDISCOVER)
        val recentStart = nowMillis - TimeUnit.DAYS.toMillis(RECENT_RISING_DAYS)
        val priorStart = recentStart - TimeUnit.DAYS.toMillis(PRIOR_BASELINE_DAYS)

        val statsBySong = HashMap<String, Triple<Long, Long, Int>>() // totalMs, lastMs, count
        val recentMsBySong = HashMap<String, Long>()
        val priorMsBySong = HashMap<String, Long>()

        allEvents.forEach { event ->
            val songId = event.songId
            if (!songMap.containsKey(songId)) return@forEach
            val dur = event.durationMs.coerceAtLeast(0L)
            val end = event.safeEndMs()
            val prev = statsBySong[songId]
            statsBySong[songId] = if (prev == null) {
                Triple(dur, end, 1)
            } else {
                Triple(prev.first + dur, maxOf(prev.second, end), prev.third + 1)
            }
            when {
                end >= recentStart -> recentMsBySong[songId] = (recentMsBySong[songId] ?: 0L) + dur
                end >= priorStart -> priorMsBySong[songId] = (priorMsBySong[songId] ?: 0L) + dur
            }
        }

        val forgottenIds = statsBySong.entries
            .asSequence()
            .filter { (_, stats) ->
                val (totalMs, lastMs, count) = stats
                lastMs in 1L..rediscoverCutoff && (count >= 2 || totalMs >= 180_000L)
            }
            .sortedWith(
                compareByDescending<Map.Entry<String, Triple<Long, Long, Int>>> { it.value.first }
                    .thenByDescending { it.value.third }
            )
            .take(MAX_SHELF_ITEMS)
            .map { it.key }
            .toList()

        val risingIds = recentMsBySong.entries
            .asSequence()
            .mapNotNull { (songId, recentMs) ->
                val priorWeeklyAvgMs = (priorMsBySong[songId] ?: 0L) / 3L
                val gainMs = recentMs - priorWeeklyAvgMs
                if (recentMs >= 60_000L && gainMs > 45_000L) songId to gainMs else null
            }
            .sortedByDescending { it.second }
            .take(MAX_SHELF_ITEMS)
            .map { it.first }
            .toList()

        return DiscoveryShelfData(
            forgottenFavoriteSongIds = forgottenIds,
            risingThisWeekSongIds = risingIds,
        )
    }

    fun serializeEventsToCsv(
        events: List<PlaybackStatsRepository.PlaybackEvent>,
        songMap: Map<String, Song>,
    ): String {
        val sb = StringBuilder()
        sb.appendLine("songId,title,artist,album,startTimestampMs,endTimestampMs,durationMs,trackDurationMs,sourceType")
        events.sortedBy { it.timestamp }.forEach { event ->
            val song = songMap[event.songId]
            sb.append(csvEscape(event.songId)).append(',')
                .append(csvEscape(song?.title.orEmpty())).append(',')
                .append(csvEscape(song?.displayArtist.orEmpty())).append(',')
                .append(csvEscape(song?.album.orEmpty())).append(',')
                .append(event.safeStartMs()).append(',')
                .append(event.safeEndMs()).append(',')
                .append(event.durationMs).append(',')
                .append(event.trackDurationMs).append(',')
                .append(csvEscape(PlaybackEventEntity.inferSourceType(event.songId)))
                .append('\n')
        }
        return sb.toString()
    }

    private fun csvEscape(value: String): String {
        val needsQuotes = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (!needsQuotes) value else "\"${value.replace("\"", "\"\"")}\""
    }

    fun parseEventsFromCsv(rawCsv: String): List<PlaybackStatsRepository.PlaybackEvent> {
        val lines = rawCsv.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.size <= 1) return emptyList()
        val parsed = mutableListOf<PlaybackStatsRepository.PlaybackEvent>()
        lines.drop(1).forEach { line ->
            val cols = parseCsvLine(line)
            if (cols.size < 7) return@forEach
            val songId = cols[0].trim()
            val startMs = cols[4].trim().toLongOrNull()
            val endMs = cols[5].trim().toLongOrNull() ?: return@forEach
            val durationMs = cols[6].trim().toLongOrNull() ?: return@forEach
            val trackDurationMs = cols.getOrNull(7)?.trim()?.toLongOrNull() ?: 0L
            if (songId.isBlank() || durationMs <= 0L) return@forEach
            parsed += PlaybackStatsRepository.PlaybackEvent(
                songId = songId,
                timestamp = endMs,
                durationMs = durationMs,
                startTimestamp = startMs ?: (endMs - durationMs).coerceAtLeast(0L),
                endTimestamp = endMs,
                trackDurationMs = trackDurationMs.coerceAtLeast(0L),
            )
        }
        return parsed
    }

    private fun parseCsvLine(line: String): List<String> {
        val out = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> {
                    current.append('"')
                    i++
                }
                c == '"' -> inQuotes = !inQuotes
                c == ',' && !inQuotes -> {
                    out += current.toString()
                    current.setLength(0)
                }
                else -> current.append(c)
            }
            i++
        }
        out += current.toString()
        return out
    }

    fun parseEventsFromJsonOrListenBrainz(
        rawJson: String,
        librarySongs: List<Song>,
        gson: Gson,
    ): List<PlaybackStatsRepository.PlaybackEvent> {
        val root: JsonElement = runCatching { JsonParser.parseString(rawJson) }.getOrNull() ?: return emptyList()
        val libraryByTitleArtist = HashMap<Pair<String, String>, Song>(librarySongs.size)
        librarySongs.forEach { song ->
            val key = canonicalKey(song.title, song.displayArtist)
            if (!libraryByTitleArtist.containsKey(key)) {
                libraryByTitleArtist[key] = song
            }
        }

        val array = when {
            root.isJsonArray -> root.asJsonArray
            root.isJsonObject -> {
                val obj = root.asJsonObject
                when {
                    obj.has("events") && obj.get("events").isJsonArray -> obj.getAsJsonArray("events")
                    obj.has("payload") && obj.get("payload").isJsonObject ->
                        obj.getAsJsonObject("payload").getAsJsonArray("listens")
                    obj.has("listens") && obj.get("listens").isJsonArray -> obj.getAsJsonArray("listens")
                    else -> null
                }
            }
            else -> null
        } ?: return emptyList()

        val imported = mutableListOf<PlaybackStatsRepository.PlaybackEvent>()
        array.forEach { el ->
            if (!el.isJsonObject) return@forEach
            val obj = el.asJsonObject
            if (obj.has("listened_at") || obj.has("track_metadata")) {
                parseListenBrainzListen(obj, libraryByTitleArtist)?.let { imported += it }
            } else {
                runCatching {
                    gson.fromJson(obj, PlaybackStatsRepository.PlaybackEvent::class.java)
                }.getOrNull()?.takeIf { it.songId.isNotBlank() && it.durationMs > 0L }?.let {
                    imported += it
                }
            }
        }
        return imported
    }

    private fun parseListenBrainzListen(
        obj: JsonObject,
        libraryByTitleArtist: Map<Pair<String, String>, Song>,
    ): PlaybackStatsRepository.PlaybackEvent? {
        val listenedAtSec = obj.get("listened_at")?.takeIf { it.isJsonPrimitive }?.asLong ?: return null
        val meta = obj.getAsJsonObject("track_metadata") ?: return null
        val trackName = meta.get("track_name")?.takeIf { it.isJsonPrimitive }?.asString?.trim().orEmpty()
        val artistName = meta.get("artist_name")?.takeIf { it.isJsonPrimitive }?.asString?.trim().orEmpty()
        if (trackName.isBlank()) return null

        val additional = meta.getAsJsonObject("additional_info")
        val durationFromMeta = additional?.get("duration_ms")?.takeIf { it.isJsonPrimitive }?.asLong
            ?: additional?.get("duration")?.takeIf { it.isJsonPrimitive }?.asLong?.times(1000L)
            ?: 180_000L

        val matched = libraryByTitleArtist[canonicalKey(trackName, artistName)]
        val trackDurMs = (matched?.duration?.takeIf { it > 0L } ?: durationFromMeta).coerceAtLeast(30_000L)
        val songId = matched?.id ?: "lb_${trackName.lowercase(Locale.ROOT)}_${artistName.lowercase(Locale.ROOT)}"
        val startMs = listenedAtSec * 1000L
        val endMs = startMs + trackDurMs
        return PlaybackStatsRepository.PlaybackEvent(
            songId = songId,
            timestamp = endMs,
            durationMs = trackDurMs,
            startTimestamp = startMs,
            endTimestamp = endMs,
            trackDurationMs = trackDurMs,
        )
    }
}
