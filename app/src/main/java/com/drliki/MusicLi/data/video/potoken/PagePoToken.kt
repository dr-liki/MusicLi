package com.drliki.MusicLi.data.video.potoken

import android.util.Log
import com.drliki.MusicLi.data.video.VideoRuntimeContext
import com.drliki.MusicLi.data.video.innertube.FlowInnerTubeApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request

class PagePoToken private constructor(
    private val surface: Surface,
) {
    enum class Surface(
        val clientName: String,
        val homeUrl: String,
        val cookie: String,
        val watchConfigId: String,
        val origin: String,
    ) {
        WEB(
            "WEB",
            "https://www.youtube.com/?app=desktop&persist_app=1",
            "PREF=hl=en&gl=US&app=desktop",
            "WEB_PLAYER_CONTEXT_CONFIG_ID_KEVLAR_WATCH",
            "https://www.youtube.com",
        ),
        MWEB(
            "MWEB",
            "https://m.youtube.com/?app=m&persist_app=1",
            "PREF=hl=en&gl=US&app=m",
            "WEB_PLAYER_CONTEXT_CONFIG_ID_MWEB_WATCH",
            "https://m.youtube.com",
        ),
    }

    data class Minted(
        val token: String,
        val visitorData: String,
        val clientVersion: String,
    )

    private val mutex = Mutex()
    private var webView: PoTokenWebView? = null
    private var page: PageBootstrap? = null

    @Volatile
    private var discarded = false

    suspend fun mint(
        videoId: String,
        fresh: Boolean = false,
    ): Minted? = mutex.withLock {
        try {
            val (minter, boot) = minter(fresh)
            val identifier = when (boot.binding) {
                PageBootstrap.Binding.CONTENT -> videoId
                PageBootstrap.Binding.SESSION -> boot.visitorData
                PageBootstrap.Binding.NONE -> throw PoTokenException("home page binds no PO token")
            }
            Minted(minter.generatePoToken(identifier), boot.visitorData, boot.clientVersion)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "${surface.clientName} page token unavailable: ${e.javaClass.simpleName}: ${e.message}")
            null
        }
    }

    fun discard() {
        discarded = true
    }

    private suspend fun minter(fresh: Boolean): Pair<PoTokenWebView, PageBootstrap> {
        val current = webView
        val boot = page
        val reusable = !fresh && !discarded && current != null && boot != null && !current.isDestroyed && !current.isExpired
        if (reusable) return current!! to boot!!
        discarded = false
        current?.let { withContext(NonCancellable + Dispatchers.Main) { it.close() } }
        webView = null
        page = null
        val context = VideoRuntimeContext.requireAppContext()
        val userAgent = withContext(Dispatchers.Main) { PoTokenWebView.webViewUserAgent(context) }
        val fetched = withContext(Dispatchers.IO) { fetchHomePage(userAgent) }
        val created = PoTokenWebView.create(context, fetched)
        webView = created
        page = fetched
        return created to fetched
    }

    private fun fetchHomePage(userAgent: String): PageBootstrap {
        val request = Request.Builder()
            .url(surface.homeUrl)
            .header("User-Agent", userAgent)
            .header("Accept-Language", "en-US")
            .header("Cookie", surface.cookie)
            .build()
        val html = FlowInnerTubeApi.httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw PoTokenException("home page answered ${response.code}")
            response.body.string()
        }
        return PageBootstrap.parse(html, surface.clientName, surface.watchConfigId, surface.origin)
    }

    companion object {
        private const val TAG = "PagePoToken"
        private val minters = Surface.entries.associateWith { PagePoToken(it) }

        fun forClient(clientName: String): PagePoToken? =
            minters.entries.firstOrNull { it.key.clientName == clientName }?.value

        fun discardAll() = minters.values.forEach { it.discard() }
    }
}
