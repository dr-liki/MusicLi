package com.drliki.MusicLi.data.video.potoken

import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebStorage
import com.drliki.MusicLi.data.video.VideoRuntimeContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

object PoTokenGenerator {
    private const val TAG = "PoTokenGenerator"
    private const val STREAMING_POT_ATTEMPTS = 3

    private val webViewSupported by lazy { runCatching { CookieManager.getInstance() }.isSuccess }
    private var webViewBadImpl = false

    private val webPoTokenGenLock = Mutex()
    private var webPoTokenSessionId: String? = null
    private var webPoTokenStreamingPot: String? = null
    private var webPoTokenGenerator: PoTokenWebView? = null
    private var webPoTokenStreamingPotLowTrust = false

    val lastStreamingTokenWasLowTrust: Boolean
        get() = webPoTokenStreamingPotLowTrust

    suspend fun getWebClientPoTokenSuspend(
        videoId: String,
        sessionId: String,
        forceRefresh: Boolean = false,
    ): PoTokenResult? {
        if (!webViewSupported || webViewBadImpl) return null
        return try {
            generateWebClientPoToken(videoId, sessionId, forceRecreate = forceRefresh)
        } catch (e: Exception) {
            if (e is BadWebViewException) {
                Log.e(TAG, "WebView broken for PoToken: ${e.message}")
                webViewBadImpl = true
                null
            } else {
                throw e
            }
        }
    }

    suspend fun resetSession() {
        webPoTokenGenLock.withLock {
            withContext(NonCancellable + Dispatchers.Main) {
                webPoTokenGenerator?.close()
                runCatching {
                    CookieManager.getInstance().removeAllCookies(null)
                    CookieManager.getInstance().flush()
                    WebStorage.getInstance().deleteAllData()
                }
            }
            webPoTokenGenerator = null
            webPoTokenSessionId = null
            webPoTokenStreamingPot = null
            webPoTokenStreamingPotLowTrust = false
            webViewBadImpl = false
        }
    }

    private suspend fun generateWebClientPoToken(
        videoId: String,
        sessionId: String,
        forceRecreate: Boolean,
    ): PoTokenResult {
        val (poTokenGenerator, streamingPot, hasBeenRecreated) =
            ensureWebPoTokenGenerator(sessionId, forceRecreate)

        val playerPot = try {
            poTokenGenerator.generatePoToken(videoId)
        } catch (throwable: Throwable) {
            if (hasBeenRecreated) throw throwable
            return generateWebClientPoToken(videoId, sessionId, forceRecreate = true)
        }

        return PoTokenResult(playerPot, streamingPot)
    }

    private suspend fun ensureWebPoTokenGenerator(
        sessionId: String,
        forceRecreate: Boolean,
    ): Triple<PoTokenWebView, String, Boolean> = webPoTokenGenLock.withLock {
        val shouldRecreate = PoTokenAttestationPolicy.shouldReattest(
            forceRecreate = forceRecreate,
            hasSession = webPoTokenGenerator != null,
            isExpired = webPoTokenGenerator?.isExpired == true,
            sessionIdChanged = webPoTokenSessionId != sessionId,
            lastTokenWasLowTrust = webPoTokenStreamingPotLowTrust,
        )

        if (shouldRecreate) {
            var newStreamingPot: String? = null
            var lowTrust = true
            val gvsBinding = VisitorId.gvsBinding(sessionId)
            var attempt = 0
            while (attempt < STREAMING_POT_ATTEMPTS) {
                val generator = attestedGenerator()
                val pot = generator.generatePoToken(gvsBinding)
                newStreamingPot = pot
                lowTrust = PoTokenAttestationPolicy.isLowTrust(pot)
                if (!lowTrust) break
                attempt++
            }
            webPoTokenStreamingPot = newStreamingPot
            webPoTokenSessionId = sessionId
            webPoTokenStreamingPotLowTrust = lowTrust
        }

        Triple(webPoTokenGenerator!!, webPoTokenStreamingPot!!, shouldRecreate)
    }

    private suspend fun attestedGenerator(): PoTokenWebView {
        val existing = webPoTokenGenerator?.takeIf { !it.isDestroyed }
        if (existing != null) {
            try {
                existing.attest()
                return existing
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                withContext(NonCancellable + Dispatchers.Main) { existing.close() }
                webPoTokenGenerator = null
            }
        }
        return PoTokenWebView.create(VideoRuntimeContext.requireAppContext()).also {
            webPoTokenGenerator = it
        }
    }
}
