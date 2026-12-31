package com.drliki.MusicLi.data.explore

import com.drliki.MusicLi.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ExploreRepository @Inject constructor(
    private val api: JioSaavnApiClient,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val cacheStore: ExploreCacheStore? = null,
) {
    private data class CachedSearchEntry(
        val savedAtMs: Long,
        val isFull: Boolean,
        val results: ExploreSearchResults,
    )

    private data class CachedSuggestionsEntry(
        val savedAtMs: Long,
        val suggestions: List<ExploreSearchSuggestion>,
    )

    private val feedCache = ConcurrentHashMap<String, ExploreHomeFeed>()
    private val feedPageOffsets = ConcurrentHashMap<String, Int>()
    private val searchCacheLock = Any()
    private val searchCache = object : LinkedHashMap<String, CachedSearchEntry>(MAX_SEARCH_CACHE_ENTRIES + 4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedSearchEntry>?): Boolean =
            size > MAX_SEARCH_CACHE_ENTRIES
    }
    private val suggestionsCacheLock = Any()
    private val suggestionsCache = object : LinkedHashMap<String, CachedSuggestionsEntry>(MAX_SUGGESTIONS_CACHE_ENTRIES + 4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedSuggestionsEntry>?): Boolean =
            size > MAX_SUGGESTIONS_CACHE_ENTRIES
    }
    @Volatile
    private var lastResolvedBaseUrl: String? = null
    private val legacyUrlMigrated = AtomicBoolean(false)

    companion object {
        internal const val MAX_SEARCH_CACHE_ENTRIES = 40
        internal const val SEARCH_CACHE_TTL_MS = 10L * 60L * 1000L
        internal const val MAX_SUGGESTIONS_CACHE_ENTRIES = 30
        internal const val SUGGESTIONS_CACHE_TTL_MS = 5L * 60L * 1000L

        internal const val LIVE_SEARCH_SONGS_LIMIT = 15
        internal const val LIVE_SEARCH_ALBUMS_LIMIT = 10
        internal const val LIVE_SEARCH_ARTISTS_LIMIT = 8
        internal const val LIVE_SEARCH_PLAYLISTS_LIMIT = 10

        internal const val FULL_SEARCH_SONGS_LIMIT = 30
        internal const val FULL_SEARCH_ALBUMS_LIMIT = 18
        internal const val FULL_SEARCH_ARTISTS_LIMIT = 15
        internal const val FULL_SEARCH_PLAYLISTS_LIMIT = 18
    }

    val connectionDiagnostics: StateFlow<ExploreConnectionDiagnostics>
        get() = api.diagnostics

    fun clearFeedCache() {
        feedCache.clear()
        feedPageOffsets.clear()
        clearSearchCaches()
    }

    fun clearSearchCaches() {
        synchronized(searchCacheLock) { searchCache.clear() }
        synchronized(suggestionsCacheLock) { suggestionsCache.clear() }
    }

    suspend fun clearAllCaches() {
        clearFeedCache()
        cacheStore?.clear()
    }

    suspend fun testApiConnection(): ExploreConnectionTestResult = api.testConnection(baseUrl())

    private suspend fun baseUrl(): String {
        if (legacyUrlMigrated.compareAndSet(false, true)) {
            runSuspendCatching { userPreferencesRepository.migrateLegacyExploreUrlIfNeeded() }
        }
        runSuspendCatching {
            api.setAllowMirrorFallback(userPreferencesRepository.exploreAllowMirrorFallbackFlow.first())
        }
        val resolved = userPreferencesRepository.exploreApiBaseUrlFlow.first()
        val prev = lastResolvedBaseUrl
        if (prev != null && !prev.equals(resolved, ignoreCase = true)) {
            clearSearchCaches()
        }
        lastResolvedBaseUrl = resolved
        return resolved
    }

    private fun readSearchCache(
        key: String,
        requireFull: Boolean,
        nowMs: Long = System.currentTimeMillis(),
    ): ExploreSearchResults? = synchronized(searchCacheLock) {
        val entry = searchCache[key] ?: return null
        if (nowMs - entry.savedAtMs !in 0L..SEARCH_CACHE_TTL_MS) {
            searchCache.remove(key)
            return null
        }
        if (requireFull && !entry.isFull) return null
        entry.results
    }

    private fun writeSearchCache(
        key: String,
        results: ExploreSearchResults,
        isFull: Boolean,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (
            results.songs.isEmpty() &&
            results.albums.isEmpty() &&
            results.artists.isEmpty() &&
            results.playlists.isEmpty()
        ) {
            return
        }
        synchronized(searchCacheLock) {
            val existing = searchCache[key]
            if (existing != null && existing.isFull && !isFull &&
                nowMs - existing.savedAtMs in 0L..SEARCH_CACHE_TTL_MS
            ) {
                return
            }
            searchCache[key] = CachedSearchEntry(savedAtMs = nowMs, isFull = isFull, results = results)
        }
    }

    private fun searchCacheKey(url: String, langCookie: String, page: Int, query: String): String =
        "$url|$langCookie|$page|${query.trim().lowercase()}"

    suspend fun getHomeFeed(language: String = "All", forceRefresh: Boolean = false): Result<ExploreHomeFeed> {
        val parsed = language.split(",").map { it.trim().lowercase() }.filter { it.isNotBlank() && it != "all" }.distinct()
        return getHomeFeed(languages = parsed, forceRefresh = forceRefresh)
    }

    suspend fun getHomeFeed(languages: List<String>, forceRefresh: Boolean = false): Result<ExploreHomeFeed> =
        runSuspendCatching {
            val cleanLangs = languages.map { it.trim().lowercase() }.filter { it.isNotBlank() && it != "all" }.distinct()
            val isAllLanguages = cleanLangs.isEmpty()
            val defaultAllLangs = userPreferencesRepository.exploreDefaultAllLanguagesFlow.first()
                .ifEmpty { DEFAULT_EXPLORE_ALL_LANGUAGES }
            val effectiveLangs = if (isAllLanguages) defaultAllLangs else cleanLangs
            val primaryLang = effectiveLangs.first()
            val launchLangCookie = effectiveLangs.joinToString(",")
            val langKey = if (isAllLanguages) "all:$launchLangCookie" else cleanLangs.sorted().joinToString(",")

            if (!forceRefresh) {
                feedCache[langKey]?.let { return@runSuspendCatching it }
                cacheStore?.read(langKey)?.let { envelope ->
                    val cached = envelope.feed
                    if (cached != null && cacheStore.isFresh(envelope)) {
                        feedCache[langKey] = cached
                        return@runSuspendCatching cached
                    }
                }
            }
            val nextPage = if (forceRefresh) {
                feedPageOffsets.compute(langKey) { _, prev -> ((prev ?: 0) + 1) % 5 } ?: 0
            } else {
                feedPageOffsets[langKey] ?: 0
            }
            val url = baseUrl()
            val primaryDisplay = primaryLang.replaceFirstChar { it.uppercase() }
            val langQuery = if (isAllLanguages) "$primaryDisplay hits" else "$primaryDisplay hits"
            val albumQuery = if (isAllLanguages) "$primaryDisplay new albums" else "$primaryDisplay album"
            val playlistQuery = if (isAllLanguages) "$primaryDisplay playlists" else "$primaryDisplay playlists"
            val artistQuery = when (primaryLang) {
                "english" -> listOf("The Weeknd", "Taylor Swift", "Coldplay", "Ed Sheeran", "Imagine Dragons")[nextPage % 5]
                "kannada" -> listOf("Sanjith Hegde", "Vijay Prakash", "Sonu Nigam", "Raghu Dixit", "Armaan Malik")[nextPage % 5]
                "tamil" -> listOf("Anirudh Ravichander", "A.R. Rahman", "Yuvan Shankar Raja", "Sid Sriram", "Harris Jayaraj")[nextPage % 5]
                "telugu" -> listOf("Devi Sri Prasad", "Thaman S", "Sid Sriram", "Anirudh Ravichander", "M.M. Keeravani")[nextPage % 5]
                "punjabi" -> listOf("Diljit Dosanjh", "AP Dhillon", "Karan Aujla", "Sidhu Moose Wala", "Shubh")[nextPage % 5]
                "malayalam" -> listOf("Sushin Shyam", "Hesham Abdul Wahab", "Gopi Sundar", "Vineeth Sreenivasan", "Shaan Rahman")[nextPage % 5]
                "marathi" -> listOf("Ajay-Atul", "Shreya Ghoshal", "Avdhoot Gupte", "Aarya Ambekar", "Swapnil Bandodkar")[nextPage % 5]
                "bengali" -> listOf("Arijit Singh", "Anupam Roy", "Shreya Ghoshal", "Atif Aslam", "Fossils")[nextPage % 5]
                "gujarati" -> listOf("Sachin-Jigar", "Darshan Raval", "Jigardan Gadhavi", "Kinjal Dave", "Aditya Gadhvi")[nextPage % 5]
                "hindi" -> listOf("Arijit Singh", "Pritam", "Shreya Ghoshal", "A.R. Rahman", "Atif Aslam")[nextPage % 5]
                else -> listOf("A.R. Rahman", "Anirudh Ravichander", "Arijit Singh", "Devi Sri Prasad", "Diljit Dosanjh")[nextPage % 5]
            }

            fun matchesSelectedLanguage(itemLang: String?): Boolean {
                if (isAllLanguages) return true
                val normalized = itemLang?.trim()?.lowercase()?.takeIf { it.isNotBlank() } ?: return false
                return cleanLangs.any { sel -> normalized.contains(sel) }
            }

            fun <T> applyStrictLanguageFilter(
                items: List<T>,
                langOf: (T) -> String?,
                minPreferred: Int = 6,
            ): List<T> {
                if (isAllLanguages || items.isEmpty()) return items
                val strict = items.filter { matchesSelectedLanguage(langOf(it)) }
                return if (strict.size >= minPreferred || strict.size == items.size) {
                    strict
                } else {
                    (strict + items.filterNot { matchesSelectedLanguage(langOf(it)) }).distinct()
                }
            }

            suspend fun fetchFeedPage(page: Int): ExploreHomeFeed = coroutineScope {
                val useNativeLaunch = isNativeSaavnApiUrl(url)
                if (useNativeLaunch) {
                    val launchDeferred = async { runCatching { api.getLaunchData(url, launchLangCookie) } }
                    val newReleasesDeferred = async {
                        runCatching { api.getNewReleases(url, launchLangCookie, page = page, limit = 24) }
                    }
                    val trendingSongsDeferred = async {
                        runCatching {
                            val perLang = (20 / effectiveLangs.size.coerceAtLeast(1)).coerceIn(4, 15)
                            val langJobs = effectiveLangs.take(4).map { lang ->
                                async {
                                    runCatching {
                                        api.getTrendingSongs(url, lang, "$lang hits", page, perLang, languageCookie = launchLangCookie)
                                            .data?.results.orEmpty()
                                    }.getOrDefault(emptyList())
                                }
                            }
                            val buckets = langJobs.map { it.await() }
                            val mixed = roundRobinMerge(buckets).take(24)
                            if (mixed.isNotEmpty()) {
                                SaavnSongSearchResponse(success = true, data = SaavnSongSearchResponse.Data(total = mixed.size, results = mixed))
                            } else {
                                api.searchSongs(url, langQuery, page, 20, languageCookie = launchLangCookie)
                            }
                        }
                    }
                    val artistSearchDeferred = async {
                        runCatching { api.searchArtists(url, artistQuery, page, 12, languageCookie = launchLangCookie) }
                    }
                    val popularPlaylistQuery = if (isAllLanguages) {
                        "$primaryDisplay popular playlists"
                    } else {
                        "${cleanLangs.joinToString(" ")} popular playlists"
                    }
                    val popularSearchDeferred = async {
                        runCatching {
                            api.searchPlaylists(url, popularPlaylistQuery, page, 20, languageCookie = launchLangCookie)
                                .data?.results.orEmpty()
                        }.getOrDefault(emptyList())
                    }
                    val trendingPlaylistsDeferred = async {
                        runCatching {
                            if (effectiveLangs.size == 1) {
                                api.getTrendingPlaylists(url, primaryLang, playlistQuery, page, 20, languageCookie = launchLangCookie)
                                    .data?.results.orEmpty()
                            } else {
                                val jobs = effectiveLangs.take(3).map { lang ->
                                    async {
                                        runCatching {
                                            api.getTrendingPlaylists(url, lang, "$lang playlists", page, 10, languageCookie = launchLangCookie)
                                                .data?.results.orEmpty()
                                        }.getOrDefault(emptyList())
                                    }
                                }
                                roundRobinMerge(jobs.map { it.await() })
                            }
                        }.getOrDefault(emptyList())
                    }

                    val launchResult = launchDeferred.await()
                    val newReleasesResult = newReleasesDeferred.await()
                    val trendingResult = trendingSongsDeferred.await()
                    val artistSearchResult = artistSearchDeferred.await()
                    val popularSearchRaw = popularSearchDeferred.await()
                    val trendingPlaylistsRaw = trendingPlaylistsDeferred.await()

                    val launch = launchResult.getOrNull() ?: SaavnLaunchData()
                    val releases = newReleasesResult.getOrNull() ?: SaavnNewReleasesResult()

                    val trendingRaw = trendingResult.getOrNull()?.data?.results.orEmpty()
                    val hydratedChartSongs = if (trendingRaw.size < 6 || (effectiveLangs.size == 1 && primaryLang == "english")) {
                        val chartTarget = launch.charts.firstOrNull { chart ->
                            matchesSelectedLanguage(chart.language) ||
                                decodeSaavnHtml(chart.name).lowercase().contains(primaryLang)
                        } ?: launch.charts.firstOrNull()
                        chartTarget?.id?.let { plId ->
                            runCatching { api.getPlaylistById(url, plId, 0, 20).data?.songs.orEmpty() }
                                .getOrDefault(emptyList())
                        }.orEmpty()
                    } else {
                        emptyList()
                    }

                    val songPool = if (effectiveLangs.size == 1 && primaryLang == "english") {
                        hydratedChartSongs + trendingRaw + launch.trendingSongs + releases.songs
                    } else {
                        trendingRaw + launch.trendingSongs + releases.songs + hydratedChartSongs
                    }
                    val combinedSongs = applyStrictLanguageFilter(
                        songPool.distinctBy { it.id }.mapNotNull { it.toExploreSong() },
                        langOf = { it.language },
                    ).take(24)

                    val rawAlbums = (
                        if (page > 0 && releases.albums.isNotEmpty()) {
                            releases.albums + launch.newAlbums
                        } else {
                            launch.newAlbums + releases.albums
                        }
                        ).distinctBy { it.id }
                    val albumFallback = if (rawAlbums.isEmpty()) {
                        runCatching {
                            api.getTrendingAlbums(url, primaryLang, albumQuery, page, 18, languageCookie = launchLangCookie)
                                .data?.results.orEmpty()
                        }.getOrDefault(emptyList())
                    } else {
                        rawAlbums
                    }
                    val combinedAlbums = rotateList(
                        applyStrictLanguageFilter(
                            albumFallback.mapNotNull { it.toExploreAlbum() },
                            langOf = { it.language },
                        ),
                        page = page,
                        limit = 18,
                    )

                    val allPlaylistDtos = (launch.charts + launch.topPlaylists + trendingPlaylistsRaw).distinctBy { it.id }
                    val featuredPool = applyStrictLanguageFilter(
                        allPlaylistDtos.mapNotNull { it.toExplorePlaylist() },
                        langOf = { it.language },
                    )
                    val featuredRaw = rotateList(featuredPool, page = page, limit = 18)

                    val popularCandidatesRaw = (
                        allPlaylistDtos.drop(10) + popularSearchRaw
                        ).distinctBy { it.id }.mapNotNull { it.toExplorePlaylist() }
                    val popularFiltered = rotateList(
                        applyStrictLanguageFilter(
                            popularCandidatesRaw,
                            langOf = { it.language },
                        ),
                        page = page,
                        limit = 24,
                    )
                    val (combinedPlaylists, combinedPopularPlaylists) = splitFeaturedAndPopularPlaylists(
                        featured = featuredRaw,
                        candidates = popularFiltered,
                        limit = 18,
                    )

                    val searchedArtists = artistSearchResult.getOrNull()?.data?.results.orEmpty()
                    val rawArtists = if (isAllLanguages || primaryLang == "hindi") {
                        (launch.artistRecos + searchedArtists).distinctBy { it.id }
                    } else {
                        (searchedArtists + launch.artistRecos).distinctBy { it.id }
                    }
                    val combinedArtists = rotateList(rawArtists, page = page, limit = 15)
                        .mapNotNull { it.toExploreArtist() }

                    val coreSongIds = combinedSongs.mapTo(HashSet()) { it.id }
                    val coreAlbumIds = combinedAlbums.mapTo(HashSet()) { it.id }
                    val corePlaylistIds = (combinedPlaylists + combinedPopularPlaylists).mapTo(HashSet()) { it.id }
                    val dynamicShelves = launch.extraModules.mapNotNull { mod ->
                        val modSongs = mod.songs.mapNotNull { it.toExploreSong() }.filterNot { it.id in coreSongIds }
                        val modAlbums = mod.albums.mapNotNull { it.toExploreAlbum() }.filterNot { it.id in coreAlbumIds }
                        val modPlaylists = mod.playlists.mapNotNull { it.toExplorePlaylist() }.filterNot { it.id in corePlaylistIds }
                        val modArtists = mod.artists.mapNotNull { it.toExploreArtist() }
                        val shelf = ExploreDynamicShelf(
                            id = mod.id,
                            title = decodeSaavnHtml(mod.title),
                            subtitle = decodeSaavnHtml(mod.subtitle),
                            songs = modSongs,
                            albums = modAlbums,
                            playlists = modPlaylists,
                            artists = modArtists,
                        )
                        shelf.takeUnless { it.isEmpty }
                    }.take(5)

                    val moods = launch.moods.map { dto ->
                        ExploreMoodItem(
                            id = dto.id,
                            title = decodeSaavnHtml(dto.title),
                            query = decodeSaavnHtml(dto.title),
                            subtitle = decodeSaavnHtml(dto.subtitle),
                            artworkUrl = dto.artworkUrl,
                        )
                    }.ifEmpty { defaultExploreMoods(primaryDisplay) }

                    val resultFeed = ExploreHomeFeed(
                        trendingSongs = combinedSongs,
                        topAlbums = combinedAlbums,
                        featuredPlaylists = combinedPlaylists,
                        popularPlaylists = combinedPopularPlaylists,
                        topArtists = combinedArtists,
                        dynamicShelves = dynamicShelves,
                        moods = moods,
                    )
                    if (!resultFeed.hasAnyContent) {
                        val failure = listOfNotNull(
                            launchResult.exceptionOrNull(),
                            trendingResult.exceptionOrNull(),
                            newReleasesResult.exceptionOrNull(),
                            artistSearchResult.exceptionOrNull(),
                        ).firstOrNull()
                        if (failure != null) throw failure
                    }
                    return@coroutineScope resultFeed
                }

                val popularPlaylistQuery = if (isAllLanguages) "$primaryDisplay popular playlists" else "${cleanLangs.joinToString(" ")} popular playlists"
                val songsDeferred = async { runSuspendCatching { api.searchSongs(url, langQuery, page, 20, languageCookie = launchLangCookie) } }
                val albumsDeferred = async { runSuspendCatching { api.searchAlbums(url, albumQuery, page, 18, languageCookie = launchLangCookie) } }
                val playlistsDeferred = async { runSuspendCatching { api.searchPlaylists(url, playlistQuery, page, 18, languageCookie = launchLangCookie) } }
                val popularDeferred = async { runSuspendCatching { api.searchPlaylists(url, popularPlaylistQuery, page, 18, languageCookie = launchLangCookie) } }
                val artistsDeferred = async { runSuspendCatching { api.searchArtists(url, artistQuery, page, 15, languageCookie = launchLangCookie) } }

                val songsResult = songsDeferred.await()
                val albumsResult = albumsDeferred.await()
                val playlistsResult = playlistsDeferred.await()
                val popularResult = popularDeferred.await()
                val artistsResult = artistsDeferred.await()

                val songs = applyStrictLanguageFilter(
                    songsResult.getOrNull()?.data?.results.orEmpty().mapNotNull { it.toExploreSong() },
                    langOf = { it.language },
                )
                val albums = applyStrictLanguageFilter(
                    albumsResult.getOrNull()?.data?.results.orEmpty().mapNotNull { it.toExploreAlbum() },
                    langOf = { it.language },
                )
                val featuredCandidates = applyStrictLanguageFilter(
                    playlistsResult.getOrNull()?.data?.results.orEmpty().mapNotNull { it.toExplorePlaylist() },
                    langOf = { it.language },
                )
                val popularCandidates = applyStrictLanguageFilter(
                    popularResult.getOrNull()?.data?.results.orEmpty().mapNotNull { it.toExplorePlaylist() },
                    langOf = { it.language },
                )
                val (playlists, popularPlaylists) = splitFeaturedAndPopularPlaylists(
                    featured = featuredCandidates,
                    candidates = popularCandidates,
                    limit = 18,
                )
                val artists = artistsResult.getOrNull()?.data?.results.orEmpty().mapNotNull { it.toExploreArtist() }

                val resultFeed = ExploreHomeFeed(
                    trendingSongs = songs,
                    topAlbums = albums,
                    featuredPlaylists = playlists,
                    popularPlaylists = popularPlaylists,
                    topArtists = artists,
                    moods = defaultExploreMoods(primaryDisplay),
                )
                if (!resultFeed.hasAnyContent) {
                    val failure = listOfNotNull(
                        songsResult.exceptionOrNull(),
                        albumsResult.exceptionOrNull(),
                        playlistsResult.exceptionOrNull(),
                        popularResult.exceptionOrNull(),
                        artistsResult.exceptionOrNull(),
                    ).firstOrNull()
                    if (failure != null) throw failure
                }
                resultFeed
            }

            var feed = try {
                fetchFeedPage(nextPage)
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Exception) {
                val stale = cacheStore?.read(langKey)?.feed
                if (stale != null && stale.hasAnyContent) {
                    feedCache[langKey] = stale
                    return@runSuspendCatching stale
                }
                throw err
            }
            if (nextPage > 0 && !feed.hasAnyContent) {
                feedPageOffsets[langKey] = 0
                feed = fetchFeedPage(0)
            }
            if (feed.hasAnyContent) {
                feedCache[langKey] = feed
                cacheStore?.write(langKey, feed)
            }
            feed
        }

    suspend fun fetchSuggestions(
        query: String,
        languages: List<String> = emptyList(),
    ): List<ExploreSearchSuggestion> {
        val trimmed = query.trim()
        if (trimmed.length < 2) return emptyList()
        val url = baseUrl()
        val langCookie = defaultCookieFor(languages)
        val key = "$url|$langCookie|${trimmed.lowercase()}"
        val now = System.currentTimeMillis()
        synchronized(suggestionsCacheLock) {
            val cached = suggestionsCache[key]
            if (cached != null) {
                if (now - cached.savedAtMs in 0L..SUGGESTIONS_CACHE_TTL_MS) {
                    return cached.suggestions
                }
                suggestionsCache.remove(key)
            }
        }
        val fetched = api.autocomplete(url, trimmed, languageCookie = langCookie)
        if (fetched.isNotEmpty()) {
            synchronized(suggestionsCacheLock) {
                suggestionsCache[key] = CachedSuggestionsEntry(savedAtMs = now, suggestions = fetched)
            }
        }
        return fetched
    }

    fun searchAllProgressive(
        query: String,
        languages: List<String> = emptyList(),
        page: Int = 0,
        isLiveTyping: Boolean = false,
        forceRefresh: Boolean = false,
    ): Flow<ExploreSearchUpdate> = channelFlow {
        val trimmed = query.trim()
        if (trimmed.isBlank()) {
            send(ExploreSearchUpdate())
            return@channelFlow
        }
        val url = baseUrl()
        val langCookie = defaultCookieFor(languages)
        val cacheKey = searchCacheKey(url, langCookie, page, trimmed)
        if (!forceRefresh) {
            readSearchCache(cacheKey, requireFull = !isLiveTyping)?.let { cached ->
                send(ExploreSearchUpdate(results = cached, pendingSections = emptySet()))
                return@channelFlow
            }
        }

        val songsLimit = if (isLiveTyping) LIVE_SEARCH_SONGS_LIMIT else FULL_SEARCH_SONGS_LIMIT
        val albumsLimit = if (isLiveTyping) LIVE_SEARCH_ALBUMS_LIMIT else FULL_SEARCH_ALBUMS_LIMIT
        val artistsLimit = if (isLiveTyping) LIVE_SEARCH_ARTISTS_LIMIT else FULL_SEARCH_ARTISTS_LIMIT
        val playlistsLimit = if (isLiveTyping) LIVE_SEARCH_PLAYLISTS_LIMIT else FULL_SEARCH_PLAYLISTS_LIMIT
        val allowFallbacks = !isLiveTyping

        val mutex = Mutex()
        var currentResults = ExploreSearchResults()
        val pending = mutableSetOf(
            ExploreSearchSection.SONGS,
            ExploreSearchSection.ALBUMS,
            ExploreSearchSection.ARTISTS,
            ExploreSearchSection.PLAYLISTS,
        )
        var firstError: Throwable? = null

        suspend fun publish(
            section: ExploreSearchSection,
            error: Throwable? = null,
            updater: (ExploreSearchResults) -> ExploreSearchResults,
        ) {
            val snapshot = mutex.withLock {
                currentResults = updater(currentResults)
                pending.remove(section)
                if (firstError == null && error != null) {
                    firstError = error
                }
                ExploreSearchUpdate(
                    results = currentResults,
                    pendingSections = pending.toSet(),
                    firstError = firstError,
                )
            }
            send(snapshot)
        }

        val songsJob = launch {
            val result = runSuspendCatching {
                api.searchSongs(
                    baseUrl = url,
                    query = trimmed,
                    page = page,
                    limit = songsLimit,
                    languageCookie = langCookie,
                    allowEmptyFallbacks = allowFallbacks,
                    useSearchTimeouts = true,
                ).data?.results.orEmpty().mapNotNull { it.toExploreSong() }
            }
            publish(ExploreSearchSection.SONGS, result.exceptionOrNull()) {
                it.copy(songs = result.getOrDefault(emptyList()))
            }
        }
        val albumsJob = launch {
            val result = runSuspendCatching {
                api.searchAlbums(
                    baseUrl = url,
                    query = trimmed,
                    page = page,
                    limit = albumsLimit,
                    languageCookie = langCookie,
                    allowRetries = allowFallbacks,
                    useSearchTimeouts = true,
                ).data?.results.orEmpty().mapNotNull { it.toExploreAlbum() }
            }
            publish(ExploreSearchSection.ALBUMS, result.exceptionOrNull()) {
                it.copy(albums = result.getOrDefault(emptyList()))
            }
        }
        val artistsJob = launch {
            val result = runSuspendCatching {
                api.searchArtists(
                    baseUrl = url,
                    query = trimmed,
                    page = page,
                    limit = artistsLimit,
                    languageCookie = langCookie,
                    allowRetries = allowFallbacks,
                    useSearchTimeouts = true,
                ).data?.results.orEmpty().mapNotNull { it.toExploreArtist() }
            }
            publish(ExploreSearchSection.ARTISTS, result.exceptionOrNull()) {
                it.copy(artists = result.getOrDefault(emptyList()))
            }
        }
        val playlistsJob = launch {
            val result = runSuspendCatching {
                api.searchPlaylists(
                    baseUrl = url,
                    query = trimmed,
                    page = page,
                    limit = playlistsLimit,
                    languageCookie = langCookie,
                    allowRetries = allowFallbacks,
                    useSearchTimeouts = true,
                ).data?.results.orEmpty().mapNotNull { it.toExplorePlaylist() }
            }
            publish(ExploreSearchSection.PLAYLISTS, result.exceptionOrNull()) {
                it.copy(playlists = result.getOrDefault(emptyList()))
            }
        }

        joinAll(songsJob, albumsJob, artistsJob, playlistsJob)
        val finalResults = mutex.withLock { currentResults }
        writeSearchCache(cacheKey, finalResults, isFull = !isLiveTyping)
    }

    suspend fun searchAll(
        query: String,
        languages: List<String> = emptyList(),
        page: Int = 0,
    ): Result<ExploreSearchResults> = runSuspendCatching {
        val url = baseUrl()
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@runSuspendCatching ExploreSearchResults()
        val langCookie = defaultCookieFor(languages)
        val cacheKey = searchCacheKey(url, langCookie, page, trimmed)
        readSearchCache(cacheKey, requireFull = true)?.let { return@runSuspendCatching it }

        val resolved = coroutineScope {
            val songsDeferred = async { runSuspendCatching { api.searchSongs(url, trimmed, page, FULL_SEARCH_SONGS_LIMIT, languageCookie = langCookie, useSearchTimeouts = true) } }
            val albumsDeferred = async { runSuspendCatching { api.searchAlbums(url, trimmed, page, FULL_SEARCH_ALBUMS_LIMIT, languageCookie = langCookie, useSearchTimeouts = true) } }
            val artistsDeferred = async { runSuspendCatching { api.searchArtists(url, trimmed, page, FULL_SEARCH_ARTISTS_LIMIT, languageCookie = langCookie, useSearchTimeouts = true) } }
            val playlistsDeferred = async { runSuspendCatching { api.searchPlaylists(url, trimmed, page, FULL_SEARCH_PLAYLISTS_LIMIT, languageCookie = langCookie, useSearchTimeouts = true) } }

            val songsResult = songsDeferred.await()
            val albumsResult = albumsDeferred.await()
            val artistsResult = artistsDeferred.await()
            val playlistsResult = playlistsDeferred.await()

            val songs = songsResult.getOrNull()?.data?.results.orEmpty().mapNotNull { it.toExploreSong() }
            val albums = albumsResult.getOrNull()?.data?.results.orEmpty().mapNotNull { it.toExploreAlbum() }
            val artists = artistsResult.getOrNull()?.data?.results.orEmpty().mapNotNull { it.toExploreArtist() }
            val playlists = playlistsResult.getOrNull()?.data?.results.orEmpty().mapNotNull { it.toExplorePlaylist() }

            if (songs.isEmpty() && albums.isEmpty() && artists.isEmpty() && playlists.isEmpty()) {
                val failure = listOfNotNull(
                    songsResult.exceptionOrNull(),
                    albumsResult.exceptionOrNull(),
                    artistsResult.exceptionOrNull(),
                    playlistsResult.exceptionOrNull(),
                ).firstOrNull()
                if (failure != null) throw failure
            }

            ExploreSearchResults(
                songs = songs,
                albums = albums,
                artists = artists,
                playlists = playlists,
            )
        }
        writeSearchCache(cacheKey, resolved, isFull = true)
        resolved
    }

    private suspend fun defaultCookieFor(languages: List<String>): String {
        val clean = languages.map { it.trim().lowercase() }.filter { it.isNotBlank() && it != "all" }.distinct()
        return if (clean.isNotEmpty()) clean.joinToString(",")
        else userPreferencesRepository.exploreDefaultAllLanguagesFlow.first()
            .ifEmpty { DEFAULT_EXPLORE_ALL_LANGUAGES }
            .joinToString(",")
    }

    suspend fun loadMoreShelfSongs(query: String, languages: List<String>, page: Int): Result<List<ExploreSong>> = runSuspendCatching {
        val cookie = defaultCookieFor(languages)
        api.searchSongs(baseUrl(), query, page, 24, languageCookie = cookie, useSearchTimeouts = true).data?.results.orEmpty().mapNotNull { it.toExploreSong() }
    }

    suspend fun loadMoreShelfAlbums(query: String, languages: List<String>, page: Int): Result<List<ExploreAlbum>> = runSuspendCatching {
        val cookie = defaultCookieFor(languages)
        api.searchAlbums(baseUrl(), query, page, 18, languageCookie = cookie, useSearchTimeouts = true).data?.results.orEmpty().mapNotNull { it.toExploreAlbum() }
    }

    suspend fun loadMoreShelfPlaylists(query: String, languages: List<String>, page: Int): Result<List<ExplorePlaylist>> = runSuspendCatching {
        val cookie = defaultCookieFor(languages)
        api.searchPlaylists(baseUrl(), query, page, 18, languageCookie = cookie, useSearchTimeouts = true).data?.results.orEmpty().mapNotNull { it.toExplorePlaylist() }
    }

    suspend fun loadMoreShelfArtists(query: String, languages: List<String>, page: Int): Result<List<ExploreArtist>> = runSuspendCatching {
        val cookie = defaultCookieFor(languages)
        api.searchArtists(baseUrl(), query, page, 15, languageCookie = cookie, useSearchTimeouts = true).data?.results.orEmpty().mapNotNull { it.toExploreArtist() }
    }

    private fun defaultExploreMoods(primaryDisplay: String): List<ExploreMoodItem> = listOf(
        ExploreMoodItem("mood_workout", "Workout", "$primaryDisplay workout", "High energy"),
        ExploreMoodItem("mood_chill", "Chill", "$primaryDisplay chill", "Relax & unwind"),
        ExploreMoodItem("mood_romance", "Romance", "$primaryDisplay love songs", "Heartfelt hits"),
        ExploreMoodItem("mood_party", "Party", "$primaryDisplay party", "Dance floor"),
        ExploreMoodItem("mood_focus", "Focus", "instrumental focus", "Deep concentration"),
        ExploreMoodItem("mood_roadtrip", "Drive", "$primaryDisplay road trip", "Open road vibes"),
    )

    private fun <T> roundRobinMerge(buckets: List<List<T>>): List<T> {
        val maxLen = buckets.maxOfOrNull { it.size } ?: return emptyList()
        val out = ArrayList<T>()
        for (i in 0 until maxLen) {
            for (b in buckets) {
                if (i < b.size) out.add(b[i])
            }
        }
        return out
    }

    suspend fun resolveSong(songId: String, includeLyrics: Boolean = true): Result<ExploreSong> = runCatching {
        val url = baseUrl()
        val response = api.getSongById(url, songId, includeLyrics)
        val dto = response.data?.firstOrNull()
            ?: throw IllegalStateException("Song details unavailable for id=$songId")
        dto.toExploreSong() ?: throw IllegalStateException("Invalid song metadata for id=$songId")
    }

    /**
     * Resolves a parsed JioSaavn web link using JioSaavn's native `webapi.get` endpoint first,
     * falling back to slug-based search if the direct token lookup returns empty or fails.
     */
    suspend fun resolveDeepLink(link: ExploreDeepLink): Result<ExploreDeepLinkTarget> = runCatching {
        val url = baseUrl()
        val apiType = when (link.type) {
            ExploreDeepLinkType.SONG -> "song"
            ExploreDeepLinkType.ALBUM -> "album"
            ExploreDeepLinkType.ARTIST -> "artist"
            ExploreDeepLinkType.PLAYLIST -> "playlist"
        }
        val directResult = runCatching {
            val raw = api.resolveWebApiLinkRaw(url, link.token, apiType)
            when (link.type) {
                ExploreDeepLinkType.SONG -> {
                    val song = SaavnNativeParser.parseSongResponse(raw).data?.firstOrNull()?.toExploreSong()
                    song?.let { ExploreDeepLinkTarget.Song(it) }
                }
                ExploreDeepLinkType.ALBUM -> {
                    val data = SaavnNativeParser.parseAlbumDetailResponse(raw).data
                    data?.let { d ->
                        val songs = d.songs.orEmpty().mapIndexedNotNull { i, dto -> dto.toExploreSong(trackNumber = i + 1) }
                        ExploreDeepLinkTarget.Album(
                            ExploreAlbum(
                                id = d.id ?: link.token,
                                title = decodeSaavnHtml(d.name).ifBlank { "Album" },
                                artist = formatArtists(d.artists ?: d.legacyArtist),
                                year = d.year ?: 0,
                                language = d.language,
                                songCount = songs.size,
                                artworkUrl = pickBestImageUrl(d.image),
                                songs = songs,
                            )
                        )
                    }
                }
                ExploreDeepLinkType.PLAYLIST -> {
                    val data = SaavnNativeParser.parsePlaylistDetailResponse(raw).data
                    data?.let { d ->
                        val songs = d.songs.orEmpty().mapIndexedNotNull { i, dto -> dto.toExploreSong(trackNumber = i + 1) }
                        ExploreDeepLinkTarget.Playlist(
                            ExplorePlaylist(
                                id = d.id ?: link.token,
                                title = decodeSaavnHtml(d.name).ifBlank { "Playlist" },
                                subtitle = decodeSaavnHtml(d.description).ifBlank { "${songs.size} tracks" },
                                language = d.language,
                                songCount = maxOf(d.songCount ?: 0, songs.size),
                                artworkUrl = pickBestImageUrl(d.image),
                                songs = songs,
                            )
                        )
                    }
                }
                ExploreDeepLinkType.ARTIST -> {
                    val data = SaavnNativeParser.parseArtistDetailResponse(raw).data
                    data?.let { d ->
                        ExploreDeepLinkTarget.Artist(
                            ExploreArtist(
                                id = d.id ?: link.token,
                                name = decodeSaavnHtml(d.name).ifBlank { "Artist" },
                                role = decodeSaavnHtml(d.dominantType).ifBlank { "Artist" },
                                artworkUrl = pickBestImageUrl(d.image),
                                followerCount = d.followerCount ?: 0,
                                topSongs = d.topSongs.orEmpty().mapNotNull { it.toExploreSong() },
                                topAlbums = d.topAlbums.orEmpty().mapNotNull { it.toExploreAlbum() },
                            )
                        )
                    }
                }
            }
        }.getOrNull()
        if (directResult != null) return@runCatching directResult

        // Fallback: search by URL slug if webapi.get returned empty/error
        val slugQuery = extractSlugQueryFromDeepLink(link.rawUrl)
            ?: throw IllegalStateException("Could not resolve JioSaavn link")
        when (link.type) {
            ExploreDeepLinkType.SONG -> {
                val hit = api.searchSongs(url, slugQuery, page = 0, limit = 1)
                    .data?.results?.firstOrNull()?.toExploreSong()
                    ?: throw IllegalStateException("Song not found for \"$slugQuery\"")
                ExploreDeepLinkTarget.Song(hit)
            }
            ExploreDeepLinkType.ALBUM -> {
                val hit = api.searchAlbums(url, slugQuery, page = 0, limit = 1)
                    .data?.results?.firstOrNull()?.id
                    ?: throw IllegalStateException("Album not found for \"$slugQuery\"")
                ExploreDeepLinkTarget.Album(getAlbumDetail(hit).getOrThrow())
            }
            ExploreDeepLinkType.PLAYLIST -> {
                val hit = api.searchPlaylists(url, slugQuery, page = 0, limit = 1)
                    .data?.results?.firstOrNull()?.id
                    ?: throw IllegalStateException("Playlist not found for \"$slugQuery\"")
                ExploreDeepLinkTarget.Playlist(getPlaylistDetail(hit).getOrThrow())
            }
            ExploreDeepLinkType.ARTIST -> {
                val hit = api.searchArtists(url, slugQuery, page = 0, limit = 1)
                    .data?.results?.firstOrNull()?.id
                    ?: throw IllegalStateException("Artist not found for \"$slugQuery\"")
                ExploreDeepLinkTarget.Artist(getArtistDetail(hit).getOrThrow())
            }
        }
    }

    suspend fun getAlbumDetail(albumId: String): Result<ExploreAlbum> = runCatching {
        val url = baseUrl()
        val data = api.getAlbumById(url, albumId).data
            ?: throw IllegalStateException("Album details unavailable")
        val songs = data.songs.orEmpty().mapIndexedNotNull { idx, dto ->
            dto.toExploreSong(trackNumber = idx + 1)
        }
        val artistName = formatArtists(data.artists ?: data.legacyArtist)
        ExploreAlbum(
            id = data.id ?: albumId,
            title = decodeSaavnHtml(data.name).ifBlank { "Album" },
            artist = artistName,
            year = data.year ?: 0,
            language = data.language,
            songCount = songs.size,
            artworkUrl = pickBestImageUrl(data.image),
            songs = songs,
            description = decodeSaavnHtml(data.description).takeIf { it.isNotBlank() },
            releaseDate = songs.firstOrNull()?.releaseDate,
            label = songs.firstOrNull()?.label,
        )
    }

    suspend fun getPlaylistDetail(playlistId: String): Result<ExplorePlaylist> = runCatching {
        val url = baseUrl()
        val data = api.getPlaylistById(url, playlistId).data
            ?: throw IllegalStateException("Playlist details unavailable")
        val songs = data.songs.orEmpty().mapIndexedNotNull { idx, dto ->
            dto.toExploreSong(trackNumber = idx + 1)
        }
        ExplorePlaylist(
            id = data.id ?: playlistId,
            title = decodeSaavnHtml(data.name).ifBlank { "Playlist" },
            subtitle = decodeSaavnHtml(data.description).ifBlank { "${songs.size} tracks" },
            language = data.language,
            songCount = maxOf(data.songCount ?: 0, songs.size),
            artworkUrl = pickBestImageUrl(data.image),
            songs = songs,
            description = decodeSaavnHtml(data.description).takeIf { it.isNotBlank() },
        )
    }

    suspend fun getArtistDetail(artistId: String): Result<ExploreArtist> = runCatching {
        val url = baseUrl()
        val data = api.getArtistById(url, artistId).data
            ?: throw IllegalStateException("Artist details unavailable")
        ExploreArtist(
            id = data.id ?: artistId,
            name = decodeSaavnHtml(data.name).ifBlank { "Artist" },
            role = decodeSaavnHtml(data.dominantType).ifBlank { "Artist" },
            artworkUrl = pickBestImageUrl(data.image),
            followerCount = data.followerCount ?: data.fanCount ?: 0,
            topSongs = data.topSongs.orEmpty().mapNotNull { it.toExploreSong() },
            topAlbums = data.topAlbums.orEmpty().mapNotNull { it.toExploreAlbum() },
            singles = data.singles.orEmpty().mapNotNull { it.toExploreAlbum() },
        )
    }

    /**
     * Resolves a JioSaavn artist detail page from a streaming track's Saavn ID and/or artist name.
     * Prefers structured artist IDs embedded on the song response, falling back to artist search.
     */
    suspend fun resolveArtistDetailForStream(
        saavnSongId: String?,
        artistName: String,
    ): Result<ExploreArtist> = runCatching {
        val url = baseUrl()
        val cleanName = artistName.trim()

        val idFromSong = if (!saavnSongId.isNullOrBlank()) {
            runCatching {
                val songDto = api.getSongById(url, saavnSongId, includeLyrics = false).data?.firstOrNull()
                val candidates = (songDto?.artists?.primary.orEmpty() + songDto?.artists?.all.orEmpty())
                    .filter { !it.id.isNullOrBlank() && !it.name.isNullOrBlank() }
                val exact = candidates.firstOrNull {
                    cleanName.isNotBlank() && decodeSaavnHtml(it.name).equals(cleanName, ignoreCase = true)
                }
                val partial = candidates.firstOrNull {
                    cleanName.isNotBlank() && decodeSaavnHtml(it.name).contains(cleanName, ignoreCase = true)
                }
                (exact ?: partial ?: candidates.firstOrNull())?.id
            }.getOrNull()
        } else {
            null
        }

        val resolvedId = idFromSong ?: run {
            require(cleanName.isNotBlank()) { "Artist name unavailable" }
            val artists = api.searchArtists(url, cleanName, 0, 5).data?.results
                .orEmpty()
                .mapNotNull { it.toExploreArtist() }
            val exact = artists.firstOrNull { it.name.equals(cleanName, ignoreCase = true) }
            val partial = artists.firstOrNull { it.name.contains(cleanName, ignoreCase = true) }
            (exact ?: partial ?: artists.firstOrNull())?.id
                ?: throw IllegalStateException("No JioSaavn artist found for \"$cleanName\"")
        }

        getArtistDetail(resolvedId).getOrThrow()
    }

    /**
     * Resolves a JioSaavn album detail page from a streaming track's Saavn ID and/or album name.
     * Prefers the structured album ID embedded on the song response, falling back to album search
     * by album name and artist.
     */
    suspend fun resolveAlbumDetailForStream(
        saavnSongId: String?,
        albumName: String,
        artistName: String = "",
    ): Result<ExploreAlbum> = runCatching {
        val url = baseUrl()
        val cleanAlbum = albumName.trim()
        val cleanArtist = artistName.trim()

        val idFromSong = if (!saavnSongId.isNullOrBlank()) {
            runCatching {
                api.getSongById(url, saavnSongId, includeLyrics = false)
                    .data?.firstOrNull()?.album?.id?.takeIf { it.isNotBlank() }
            }.getOrNull()
        } else {
            null
        }

        val resolvedId = idFromSong ?: run {
            require(cleanAlbum.isNotBlank()) { "Album name unavailable" }
            val queries = listOfNotNull(
                "$cleanAlbum $cleanArtist".trim().takeIf { cleanArtist.isNotBlank() },
                cleanAlbum,
            ).distinct()
            var candidates: List<ExploreAlbum> = emptyList()
            for (query in queries) {
                candidates = api.searchAlbums(url, query, 0, 5).data?.results
                    .orEmpty()
                    .mapNotNull { it.toExploreAlbum() }
                if (candidates.isNotEmpty()) break
            }
            val exact = candidates.firstOrNull { it.title.equals(cleanAlbum, ignoreCase = true) }
            val partial = candidates.firstOrNull { it.title.contains(cleanAlbum, ignoreCase = true) }
            (exact ?: partial ?: candidates.firstOrNull())?.id
                ?: throw IllegalStateException("No JioSaavn album found for \"$cleanAlbum\"")
        }

        getAlbumDetail(resolvedId).getOrThrow()
    }

    internal fun mapSongDto(dto: SaavnSongDto, trackNumber: Int = 0): ExploreSong? =
        dto.toExploreSong(trackNumber)

    private fun SaavnSongDto.toExploreSong(trackNumber: Int = 0): ExploreSong? {
        val songId = id?.takeIf { it.isNotBlank() } ?: return null
        val title = decodeSaavnHtml(name).ifBlank { return null }
        val primary = artists?.primary.orEmpty().map { decodeSaavnHtml(it.name) }.filter(String::isNotBlank)
        val all = artists?.all.orEmpty().map { decodeSaavnHtml(it.name) }.filter(String::isNotBlank)
        val artistStr = (if (primary.isNotEmpty()) primary else all).distinct().joinToString(", ").ifBlank { "Unknown Artist" }
        val albumArtistStr = all.distinct().joinToString(", ").ifBlank { artistStr }
        val streamMap = buildMap {
            downloadUrl.orEmpty().forEach { item ->
                val url = item.url?.takeIf { it.isNotBlank() } ?: return@forEach
                val kbps = Regex("""\d+""").find(item.quality.orEmpty())?.value?.toIntOrNull() ?: 320
                put(kbps, url)
            }
        }
        return ExploreSong(
            id = songId,
            title = title,
            artist = artistStr,
            albumArtist = albumArtistStr,
            albumId = album?.id.orEmpty(),
            albumName = decodeSaavnHtml(album?.name),
            year = year?.trim()?.toIntOrNull() ?: 0,
            releaseDate = releaseDate,
            durationSeconds = duration?.toInt() ?: 0,
            language = language?.takeIf { it.isNotBlank() }?.replaceFirstChar { it.uppercase() },
            label = decodeSaavnHtml(label).takeIf { it.isNotBlank() },
            copyright = decodeSaavnHtml(copyright).takeIf { it.isNotBlank() },
            hasLyrics = hasLyrics == true,
            lyricsText = lyrics?.lyrics?.let(::decodeSaavnHtml)?.takeIf { it.isNotBlank() },
            artworkUrl = pickBestImageUrl(image),
            thumbnailUrl = pickThumbnailUrl(image),
            streamUrlsByQuality = streamMap,
            saavnUrl = url,
            explicitContent = explicitContent == true,
            trackNumber = trackNumber,
        )
    }

    private fun SaavnAlbumSearchItemDto.toExploreAlbum(): ExploreAlbum? {
        val albumId = id?.takeIf { it.isNotBlank() } ?: return null
        val title = decodeSaavnHtml(name).ifBlank { return null }
        return ExploreAlbum(
            id = albumId,
            title = title,
            artist = formatArtists(artists ?: legacyArtist),
            year = year ?: 0,
            language = language,
            songCount = 0,
            artworkUrl = pickBestImageUrl(image),
        )
    }

    private fun SaavnPlaylistsSearchResponse.Data.ItemDto.toExplorePlaylist(): ExplorePlaylist? {
        val plId = id?.takeIf { it.isNotBlank() } ?: return null
        val title = decodeSaavnHtml(name).ifBlank { return null }
        val count = songCount ?: 0
        return ExplorePlaylist(
            id = plId,
            title = title,
            subtitle = if (count > 0) "$count songs" else (language.orEmpty()),
            language = language,
            songCount = count,
            artworkUrl = pickBestImageUrl(image),
        )
    }

    private fun SaavnArtistRefDto.toExploreArtist(): ExploreArtist? {
        val artistId = id?.takeIf { it.isNotBlank() } ?: return null
        val artistName = decodeSaavnHtml(name).ifBlank { return null }
        return ExploreArtist(
            id = artistId,
            name = artistName,
            role = decodeSaavnHtml(role).ifBlank { "Artist" },
            artworkUrl = pickBestImageUrl(image),
        )
    }

    private fun formatArtists(group: SaavnArtistsGroupDto?): String {
        val primary = group?.primary.orEmpty().map { decodeSaavnHtml(it.name) }.filter(String::isNotBlank)
        val all = group?.all.orEmpty().map { decodeSaavnHtml(it.name) }.filter(String::isNotBlank)
        return (if (primary.isNotEmpty()) primary else all).distinct().joinToString(", ").ifBlank { "Various Artists" }
    }

    private fun pickBestImageUrl(images: List<SaavnImageDto>?): String? {
        if (images.isNullOrEmpty()) return null
        return images.lastOrNull { !it.url.isNullOrBlank() }?.url
    }

    private fun <T> interleave(first: List<T>, second: List<T>): List<T> {
        val result = ArrayList<T>(first.size + second.size)
        val maxLen = maxOf(first.size, second.size)
        for (i in 0 until maxLen) {
            if (i < first.size) result.add(first[i])
            if (i < second.size) result.add(second[i])
        }
        return result
    }

    private fun <T> rotateList(items: List<T>, page: Int, limit: Int): List<T> {
        if (items.isEmpty() || limit <= 0) return emptyList()
        if (items.size <= limit || page <= 0) return items.take(limit)
        val offset = ((page * 4) % items.size).coerceAtLeast(0)
        return (items.drop(offset) + items.take(offset)).take(limit)
    }

    private fun pickThumbnailUrl(images: List<SaavnImageDto>?): String? {
        if (images.isNullOrEmpty()) return null
        return images.firstOrNull { it.quality?.contains("150") == true && !it.url.isNullOrBlank() }?.url
            ?: pickBestImageUrl(images)
    }
}
