package com.drliki.MusicLi.data.canvas

import android.util.Base64
import java.net.URLEncoder
import java.util.Date
import java.util.Locale
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber

/**
 * Fetches Apple Music animated album artwork (`editorialVideo` HLS `.m3u8` loops) using
 * Apple Music's public web player JWT (zero user login required).
 *
 * Adapted from `Clash-Projects/LastWave-native` (`GPL-3.0`).
 */
object AppleMusicCanvas {
    private const val PLAYER_ENTRY_URL = "https://music.apple.com/us/new"
    private const val CATALOG_ROOT = "https://amp-api.music.apple.com/v1/catalog"
    private const val RETRY_COOLDOWN_MS = 10L * 60 * 1000L

    private val bundleScriptRegex = Regex("""/assets/index~[A-Za-z0-9_-]+\.js""")
    private val bearerJwtRegex = Regex("""eyJ[A-Za-z0-9_-]+\.eyJ[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+""")
    private val expFieldRegex = Regex(""""exp"\s*:\s*(\d+)""")

    private var activeBearer: String? = null
    private var bearerExpiryMs: Long = 0L
    private var nextAttemptAfterMs: Long = 0L
    private val invalidatedTokens = mutableSetOf<String>()

    fun searchSong(
        client: OkHttpClient,
        title: String,
        artist: String,
        album: String? = null,
        storefront: String = defaultStorefront(),
    ): CanvasArtwork? {
        val jwt = resolveToken(client) ?: return null
        val term = listOfNotNull(
            title.trim().takeIf { it.isNotEmpty() },
            artist.trim().takeIf { it.isNotEmpty() },
        ).joinToString(" ")
        if (term.isEmpty()) return null

        val encodedTerm = URLEncoder.encode(term, "UTF-8")
        val storefronts = listOf(storefront, "us").distinct()

        for (region in storefronts) {
            val url = "$CATALOG_ROOT/$region/search" +
                "?term=$encodedTerm&types=songs,albums&limit=8&extend=editorialVideo"
            val body = authorizedRequest(client, url, jwt) ?: continue
            val root = runCatching { JSONObject(body) }.getOrNull() ?: continue
            parseCatalogSearch(root, title, artist, album)?.let { return it }
        }
        return null
    }

    internal fun parseCatalogSearch(
        root: JSONObject,
        wantTitle: String,
        wantArtist: String,
        wantAlbum: String?,
    ): CanvasArtwork? {
        val results = root.optJSONObject("results") ?: return null
        val songs = results.optJSONObject("songs")?.optJSONArray("data")
        val albums = results.optJSONObject("albums")?.optJSONArray("data")

        // Prefer song entries matching title/artist first, then matching album editorialVideo.
        pickFromItems(songs, wantTitle, wantArtist, isAlbum = false)?.let { return it }
        pickFromItems(albums, wantAlbum ?: wantTitle, wantArtist, isAlbum = true)?.let { return it }
        return null
    }

    private fun pickFromItems(
        items: JSONArray?,
        wantTitle: String,
        wantArtist: String,
        isAlbum: Boolean,
    ): CanvasArtwork? {
        if (items == null) return null
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val attrs = item.optJSONObject("attributes") ?: continue
            val name = attrs.optString("name").takeIf { it.isNotBlank() }
            val artist = attrs.optString("artistName").takeIf { it.isNotBlank() }
            val album = if (isAlbum) name else attrs.optString("albumName").takeIf { it.isNotBlank() }
            val videoNode = attrs.optJSONObject("editorialVideo") ?: continue
            val assets = extractVideoAssets(videoNode) ?: continue

            val candidate = CanvasArtwork(
                url = assets.primary,
                fallbackUrl = assets.alternate,
                tallUrl = assets.tall,
                wideUrl = assets.wide,
                title = if (isAlbum) wantTitle else name,
                artist = artist,
                album = album,
                source = CanvasSource.APPLE,
            )
            val valid = if (isAlbum) {
                artist != null && wantArtist.isNotBlank() &&
                    candidate.matches(wantTitle, wantArtist)
            } else {
                candidate.matches(wantTitle, wantArtist)
            }
            if (valid) return candidate
        }
        return null
    }

    internal data class VideoAssets(
        val primary: String,
        val alternate: String?,
        val tall: String?,
        val wide: String?,
    )

    internal fun extractVideoAssets(videoNode: JSONObject): VideoAssets? {
        fun pickUrl(key: String): String? =
            videoNode.optJSONObject(key)?.optString("video")?.takeIf { it.startsWith("http") }

        val square = pickUrl("motionDetailSquare")
            ?: pickUrl("motionSquareVideo1x1")
            ?: pickUrl("motionSquare")
        val raw = pickUrl("motionDetailRaw")
        val tall = pickUrl("motionDetailTall")
            ?: pickUrl("motionDetailTall3x4")
            ?: pickUrl("motionTall")
        val wide = pickUrl("motionDetailWide")
            ?: pickUrl("motionArtistWide16x9")
            ?: pickUrl("motionArtistWide")

        var anyAvailable: String? = null
        val keys = videoNode.keys()
        while (keys.hasNext() && anyAvailable == null) {
            anyAvailable = pickUrl(keys.next())
        }

        val primary = square ?: raw ?: tall ?: wide ?: anyAvailable ?: return null
        val alternate = listOfNotNull(square, raw, tall, wide).firstOrNull { it != primary }
        return VideoAssets(primary, alternate, tall, wide)
    }

    private fun defaultStorefront(): String {
        val code = Locale.getDefault().country?.lowercase(Locale.ROOT)
        return if (code != null && code.length == 2 && code.all(Char::isLetter)) code else "us"
    }

    @Synchronized
    private fun resolveToken(client: OkHttpClient): String? {
        val now = System.currentTimeMillis()
        activeBearer?.let { current ->
            if (now < bearerExpiryMs - 60_000L) return current
        }
        if (now < nextAttemptAfterMs) return null

        val pageHtml = canvasHttpGet(client, PLAYER_ENTRY_URL)
            ?: canvasHttpGet(client, "https://music.apple.com/us/browse")
            ?: return null

        val scriptPaths = bundleScriptRegex.findAll(pageHtml).map(MatchResult::value).distinct().toList()
        for (scriptPath in scriptPaths) {
            val jsSource = canvasHttpGet(client, "https://music.apple.com$scriptPath") ?: continue
            val validTokens = bearerJwtRegex.findAll(jsSource)
                .map(MatchResult::value)
                .distinct()
                .filter { it !in invalidatedTokens }
                .mapNotNull { jwt -> parseExpiryMillis(jwt)?.let { exp -> jwt to exp } }
                .filter { (_, exp) -> exp > now }
                .toList()
            if (validTokens.isEmpty()) continue

            val (chosenJwt, expiresAt) = validTokens.firstOrNull { (jwt, _) -> isWebPlayerJwt(jwt) }
                ?: validTokens.first()
            activeBearer = chosenJwt
            bearerExpiryMs = expiresAt
            Timber.d("Apple Music web player token cached until %s", Date(expiresAt))
            return chosenJwt
        }

        Timber.w("No usable Apple Music web player token in %d bundle(s); backing off", scriptPaths.size)
        nextAttemptAfterMs = now + RETRY_COOLDOWN_MS
        return null
    }

    private fun authorizedRequest(client: OkHttpClient, url: String, jwt: String): String? {
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $jwt")
            .header("Origin", "https://music.apple.com")
            .header("Referer", "https://music.apple.com/")
            .header("User-Agent", CANVAS_UA)
            .build()

        return try {
            client.newCall(req).execute().use { res ->
                when {
                    res.isSuccessful -> res.body.string()
                    res.code == 401 -> {
                        synchronized(this) {
                            invalidatedTokens.add(jwt)
                            if (activeBearer == jwt) {
                                activeBearer = null
                                bearerExpiryMs = 0L
                            }
                        }
                        null
                    }
                    else -> null
                }
            }
        } catch (ex: Exception) {
            Timber.d(ex, "Apple Music catalog request failed")
            null
        }
    }

    private fun isWebPlayerJwt(jwt: String): Boolean = try {
        val segments = jwt.split('.')
        val header = String(Base64.decode(segments[0], Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING), Charsets.UTF_8)
        val payload = String(Base64.decode(segments[1], Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING), Charsets.UTF_8)
        header.contains("WebPlayKid") || payload.contains("AMPWebPlay")
    } catch (_: Exception) {
        false
    }

    internal fun parseExpiryMillis(jwt: String): Long? = try {
        val segments = jwt.split('.')
        if (segments.size < 2) return null
        val payload = String(Base64.decode(segments[1], Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING), Charsets.UTF_8)
        expFieldRegex.find(payload)?.groupValues?.get(1)?.toLongOrNull()?.times(1000L)
    } catch (_: Exception) {
        null
    }
}
