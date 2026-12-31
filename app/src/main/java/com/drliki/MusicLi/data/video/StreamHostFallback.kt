package com.drliki.MusicLi.data.video

import java.net.URI
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Tracks unreachable `googlevideo.com` CDN servers named in a signed stream URL's `mn` query
 * parameter and rewrites the host to the next reachable alternate server (adapted from Flow).
 */
internal class StreamHostFallback(
    private val forgetAfterMs: Long = FORGET_AFTER_MS,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val unreachable = ConcurrentHashMap<String, Long>()

    fun markUnreachable(url: String) {
        hostOf(url)?.let { unreachable[serverOf(it)] = clock() }
    }

    /** Returns [url] routed to the first reachable server named in `mn`, or null if none remain. */
    fun route(url: String): String? {
        val host = hostOf(url) ?: return url
        if (!isUnreachable(host)) return url
        return otherHosts(url, host)
            .firstOrNull { !isUnreachable(it) }
            ?.let { url.onHost(host, it) }
    }

    /** Like [route], falling back to the server that failed longest ago when all failed. */
    fun routeOrOldest(url: String): String {
        route(url)?.let { return it }
        val host = hostOf(url) ?: return url
        val oldest = (listOf(host) + otherHosts(url, host))
            .minByOrNull { unreachable[serverOf(it)] ?: 0L }
            ?: return url
        return url.onHost(host, oldest)
    }

    fun clear() {
        unreachable.clear()
    }

    private fun otherHosts(url: String, host: String): List<String> {
        val prefix = host.substringBefore(SERVER_SEPARATOR, missingDelimiterValue = "")
        if (prefix.isEmpty() || !host.endsWith(GOOGLEVIDEO_SUFFIX, ignoreCase = true)) return emptyList()
        return servers(url)
            .map { "$prefix$SERVER_SEPARATOR$it$GOOGLEVIDEO_SUFFIX" }
            .filter { !it.equals(host, ignoreCase = true) }
    }

    private fun isUnreachable(host: String): Boolean {
        val key = serverOf(host)
        val failedAt = unreachable[key] ?: return false
        if (clock() - failedAt >= forgetAfterMs) {
            unreachable.remove(key, failedAt)
            return false
        }
        return true
    }

    private fun hostOf(url: String): String? =
        runCatching { URI(url).host?.takeIf { it.isNotBlank() } }.getOrNull()

    private fun serverOf(host: String): String {
        val afterPrefix = host.substringAfter(SERVER_SEPARATOR, missingDelimiterValue = host)
        return afterPrefix.removeSuffix(GOOGLEVIDEO_SUFFIX).lowercase()
    }

    private fun servers(url: String): List<String> {
        val rawQuery = runCatching { URI(url).rawQuery }.getOrNull() ?: return emptyList()
        val mnPair = rawQuery.split('&').firstOrNull { it.startsWith("mn=") } ?: return emptyList()
        val rawValue = mnPair.removePrefix("mn=")
        val decoded = runCatching { URLDecoder.decode(rawValue, Charsets.UTF_8.name()) }.getOrDefault(rawValue)
        return decoded.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }

    private fun String.onHost(oldHost: String, newHost: String): String =
        if (oldHost.equals(newHost, ignoreCase = true)) this else replaceFirst(oldHost, newHost)

    companion object {
        const val FORGET_AFTER_MS = 5 * 60 * 1000L
        private const val SERVER_SEPARATOR = "---"
        private const val GOOGLEVIDEO_SUFFIX = ".googlevideo.com"

        val shared = StreamHostFallback()
    }
}
