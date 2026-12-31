package com.drliki.MusicLi.data.video

import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import java.io.IOException

/**
 * Wraps an upstream [DataSource] and retries unreachable `googlevideo.com` hosts using alternate
 * `mn` servers on the same signed URL when transport-level [IOException]s occur.
 */
@UnstableApi
internal class ServerFallbackDataSource(
    private val upstream: DataSource,
    private val fallback: StreamHostFallback = StreamHostFallback.shared,
    private val maxHostTries: Int = MAX_HOST_TRIES,
) : DataSource by upstream {

    override fun open(dataSpec: DataSpec): Long {
        val originalUrl = dataSpec.uri.toString()
        val isGoogleVideo = dataSpec.uri.host?.contains("googlevideo.com", ignoreCase = true) == true
        if (!isGoogleVideo) {
            return upstream.open(dataSpec)
        }

        var currentUrl = fallback.route(originalUrl) ?: fallback.routeOrOldest(originalUrl)
        val tried = mutableSetOf<String>()
        var lastError: IOException? = null

        repeat(maxHostTries.coerceAtLeast(1)) {
            if (!tried.add(currentUrl)) {
                throw lastError ?: IOException("All googlevideo hosts unreachable")
            }
            val spec = if (currentUrl == originalUrl) {
                dataSpec
            } else {
                dataSpec.buildUpon().setUri(Uri.parse(currentUrl)).build()
            }
            try {
                return upstream.open(spec)
            } catch (httpErr: HttpDataSource.InvalidResponseCodeException) {
                // Server answered with HTTP status (e.g. 403/410); let ChunkedRangeDataSource handle it.
                throw httpErr
            } catch (ioErr: IOException) {
                lastError = ioErr
                runCatching { upstream.close() }
                fallback.markUnreachable(currentUrl)
                val nextUrl = fallback.route(currentUrl) ?: return@repeat
                currentUrl = nextUrl
            }
        }
        throw lastError ?: IOException("Unable to reach any googlevideo server")
    }

    companion object {
        private const val MAX_HOST_TRIES = 3
    }
}
