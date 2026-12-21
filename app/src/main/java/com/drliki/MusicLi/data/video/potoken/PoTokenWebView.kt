package com.drliki.MusicLi.data.video.potoken

import com.drliki.MusicLi.BuildConfig
import com.drliki.MusicLi.data.video.innertube.FlowInnerTubeApi
import android.content.Context
import android.util.Log
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.MainThread
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Headers.Companion.toHeaders
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class PoTokenWebView private constructor(
    context: Context,
    private val bootstrap: PageBootstrap? = null,
) {
    private val userAgent = if (bootstrap != null) webViewUserAgent(context) else USER_AGENT
    private val webView = WebView(context)
    private val scope = MainScope()
    private val poTokenContinuations = Collections.synchronizedMap(HashMap<String, Continuation<String>>())
    private val exceptionHandler = CoroutineExceptionHandler { _, t -> onAttestationError(t) }
    private lateinit var expirationInstant: Instant
    private val attestationContinuation = AtomicReference<Continuation<Unit>?>(null)
    private val attestationGeneration = AtomicInteger(0)

    @Volatile
    private var broken = false

    @Volatile
    var isDestroyed = false
        private set

    init {
        val webViewSettings = webView.settings
        @Suppress("SetJavaScriptEnabled")
        webViewSettings.javaScriptEnabled = true
        webViewSettings.userAgentString = userAgent
        webViewSettings.blockNetworkLoads = true
        webView.addJavascriptInterface(this, JS_INTERFACE)

        webView.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                val msg = m.message()
                if (msg.contains("Uncaught")) {
                    val fmt = "\"$msg\", source: ${m.sourceId()} (${m.lineNumber()})"
                    val exception = BadWebViewException(fmt)
                    Log.e(TAG, "Uncaught JS error in BotGuard WebView: $fmt")
                    broken = true
                    failAttestation(exception)
                    popAllPoTokenContinuations().forEach { (_, cont) -> cont.resumeWithException(exception) }
                }
                return super.onConsoleMessage(m)
            }
        }

        webView.webViewClient = object : WebViewClient() {
            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                Log.w(TAG, "BotGuard renderer gone (crashed=${detail.didCrash()}), dropping this WebView")
                release(rendererAlive = false)
                val error = PoTokenException("BotGuard WebView renderer gone")
                failAttestation(error)
                popAllPoTokenContinuations().forEach { (_, cont) -> cont.resumeWithException(error) }
                return true
            }
        }
    }

    suspend fun attest() {
        check(!isDestroyed) { "attest() called on a destroyed PoTokenWebView" }
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                attestationGeneration.incrementAndGet()
                broken = false
                attestationContinuation.set(cont)
                cont.invokeOnCancellation { attestationContinuation.compareAndSet(cont, null) }
                loadHtmlAndObtainBotguard()
            }
        }
    }

    private fun resumeAttestation() {
        attestationContinuation.getAndSet(null)?.resume(Unit)
    }

    private fun failAttestation(error: Throwable) {
        attestationContinuation.getAndSet(null)?.resumeWithException(error)
    }

    private fun loadHtmlAndObtainBotguard() {
        scope.launch(exceptionHandler) {
            val html = withContext(Dispatchers.IO) {
                webView.context.assets.open("po_token.html").bufferedReader().use { it.readText() }
            }
            val data = html.replaceFirst("</script>", "\n$JS_INTERFACE.downloadAndRunBotguard()</script>")
            webView.loadDataWithBaseURL(bootstrap?.origin ?: "https://www.youtube.com", data, "text/html", "utf-8", null)
        }
    }

    @JavascriptInterface
    fun downloadAndRunBotguard() {
        if (bootstrap != null) {
            runPageChallenge(bootstrap)
            return
        }
        makeBotguardServiceRequest(
            "https://www.youtube.com/api/jnn/v1/Create",
            "[ \"$REQUEST_KEY\" ]",
        ) { responseBody ->
            runBotGuard(parseChallengeData(responseBody))
        }
    }

    private fun runPageChallenge(boot: PageBootstrap) {
        val generation = attestationGeneration.get()
        scope.launch(exceptionHandler) {
            val interpreter = boot.interpreterJavascript
                ?: withContext(Dispatchers.IO) { downloadInterpreter(requireNotNull(boot.interpreterUrl)) }
            if (generation != attestationGeneration.get()) return@launch
            runBotGuard(
                boot.challengeJson(interpreter),
                prelude =
                    "window.yt = window.yt || {}; window.yt.config_ = window.yt.config_ || {}; " +
                        "window.yt.config_.EVENT_ID = ${JsonPrimitive(boot.eventId)};",
            )
        }
    }

    private fun downloadInterpreter(url: String): String {
        val request = Request.Builder().url(url).header("User-Agent", userAgent).build()
        return FlowInnerTubeApi.httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw PoTokenException("BotGuard interpreter answered ${response.code}")
            response.body.string()
        }
    }

    private fun runBotGuard(challengeJson: String, prelude: String = "") {
        webView.evaluateJavascript(
            """try {
                $prelude
                data = $challengeJson
                runBotGuard(data).then(function (result) {
                    this.webPoSignalOutput = result.webPoSignalOutput
                    $JS_INTERFACE.onRunBotguardResult(result.botguardResponse)
                }, function (error) {
                    $JS_INTERFACE.onJsInitializationError(error + "\n" + error.stack)
                })
            } catch (error) {
                $JS_INTERFACE.onJsInitializationError(error + "\n" + error.stack)
            }""",
            null,
        )
    }

    @JavascriptInterface
    fun onJsInitializationError(error: String) {
        if (BuildConfig.DEBUG) Log.e(TAG, "JS init error: $error")
        onAttestationError(buildExceptionForJsError(error))
    }

    @JavascriptInterface
    fun onRunBotguardResult(botguardResponse: String) {
        makeBotguardServiceRequest(
            if (bootstrap != null) WAA_GENERATE_IT else "https://www.youtube.com/api/jnn/v1/GenerateIT",
            "[ \"$REQUEST_KEY\", \"$botguardResponse\" ]",
        ) { responseBody ->
            try {
                val (integrityToken, expirationTimeInSeconds) = parseIntegrityTokenData(responseBody)
                expirationInstant = Instant.now().plusSeconds(expirationTimeInSeconds).minus(10, ChronoUnit.MINUTES)
                webView.evaluateJavascript(
                    """try {
                        this.integrityToken = $integrityToken
                        createPoTokenMinter(webPoSignalOutput, integrityToken).then(function() {
                            $JS_INTERFACE.onMinterCreated()
                        }).catch(function(error) {
                            $JS_INTERFACE.onJsInitializationError(error + "\n" + (error.stack || ''))
                        })
                    } catch (error) {
                        $JS_INTERFACE.onJsInitializationError(error + "\n" + error.stack)
                    }""",
                    null,
                )
            } catch (e: Exception) {
                onAttestationError(PoTokenException("parseIntegrityTokenData failed: ${e.message}"))
            }
        }
    }

    @JavascriptInterface
    fun onMinterCreated() {
        resumeAttestation()
    }

    suspend fun generatePoToken(identifier: String): String = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            if (isDestroyed) {
                cont.resumeWithException(PoTokenException("generatePoToken() called on a destroyed PoTokenWebView"))
                return@suspendCancellableCoroutine
            }
            addPoTokenEmitter(identifier, cont)
            cont.invokeOnCancellation { popPoTokenContinuation(identifier) }
            webView.evaluateJavascript(
                """try {
                    identifier = "$identifier"
                    u8Identifier = ${stringToU8(identifier)}
                    obtainPoToken(u8Identifier).then(function(poTokenU8) {
                        poTokenU8String = poTokenU8.join(",")
                        $JS_INTERFACE.onObtainPoTokenResult(identifier, poTokenU8String)
                    }).catch(function(error) {
                        $JS_INTERFACE.onObtainPoTokenError(identifier, error + "\n" + (error.stack || ''))
                    })
                } catch (error) {
                    $JS_INTERFACE.onObtainPoTokenError(identifier, error + "\n" + error.stack)
                }""",
                null,
            )
        }
    }

    @JavascriptInterface
    fun onObtainPoTokenError(identifier: String, error: String) {
        popPoTokenContinuation(identifier)?.resumeWithException(buildExceptionForJsError(error))
    }

    @JavascriptInterface
    fun onObtainPoTokenResult(identifier: String, poTokenU8: String) {
        val poToken = try {
            u8ToBase64(poTokenU8)
        } catch (t: Throwable) {
            popPoTokenContinuation(identifier)?.resumeWithException(t)
            return
        }
        popPoTokenContinuation(identifier)?.resume(poToken)
    }

    val isExpired: Boolean
        get() = broken || !::expirationInstant.isInitialized || Instant.now().isAfter(expirationInstant)

    private fun addPoTokenEmitter(identifier: String, continuation: Continuation<String>) {
        poTokenContinuations[identifier] = continuation
    }

    private fun popPoTokenContinuation(identifier: String): Continuation<String>? = poTokenContinuations.remove(identifier)

    private fun popAllPoTokenContinuations(): Map<String, Continuation<String>> {
        val result = poTokenContinuations.toMap()
        poTokenContinuations.clear()
        return result
    }

    private fun makeBotguardServiceRequest(
        url: String,
        data: String,
        handleResponseBody: (String) -> Unit,
    ) {
        val generation = attestationGeneration.get()
        scope.launch(exceptionHandler) {
            val requestBuilder = Request.Builder()
                .post(data.toRequestBody())
                .headers(
                    mapOf(
                        "User-Agent" to userAgent,
                        "Accept" to "application/json",
                        "Content-Type" to "application/json+protobuf",
                        "x-goog-api-key" to GOOGLE_API_KEY,
                        "x-user-agent" to "grpc-web-javascript/0.1",
                    ).toHeaders(),
                )
                .url(url)
            val response = withContext(Dispatchers.IO) {
                FlowInnerTubeApi.httpClient.newCall(requestBuilder.build()).execute()
            }
            response.use { res ->
                if (res.code != 200) {
                    onAttestationError(PoTokenException("Invalid response code: ${res.code}"))
                } else {
                    val body = withContext(Dispatchers.IO) { res.body.string() }
                    if (generation != attestationGeneration.get()) return@launch
                    handleResponseBody(body)
                }
            }
        }
    }

    private fun onAttestationError(error: Throwable) {
        broken = true
        failAttestation(error)
    }

    @MainThread
    fun close() = release(rendererAlive = true)

    @MainThread
    private fun release(rendererAlive: Boolean) {
        if (isDestroyed) return
        isDestroyed = true
        broken = true
        scope.cancel()
        if (rendererAlive) {
            webView.clearHistory()
            webView.clearCache(true)
            webView.loadUrl("about:blank")
            webView.onPause()
        }
        webView.removeAllViews()
        webView.destroy()
    }

    companion object {
        private const val TAG = "PoTokenWebView"
        private const val GOOGLE_API_KEY = "AIzaSyDyT5W0Jh49F30Pqqtyfdf7pDLFKLJoAnw"
        private const val REQUEST_KEY = "O43z0dpjhgX20SCx4KAo"
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) " +
                "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.3"
        private const val JS_INTERFACE = "PoTokenWebView"
        private const val WAA_GENERATE_IT = "https://jnn-pa.googleapis.com/\$rpc/google.internal.waa.v1.Waa/GenerateIT"

        fun webViewUserAgent(context: Context): String =
            WebSettings.getDefaultUserAgent(context.applicationContext).replace("; wv", "")

        suspend fun create(context: Context, bootstrap: PageBootstrap? = null): PoTokenWebView {
            val instance = withContext(Dispatchers.Main) { PoTokenWebView(context, bootstrap) }
            try {
                instance.attest()
            } catch (t: Throwable) {
                withContext(NonCancellable + Dispatchers.Main) { instance.close() }
                throw t
            }
            return instance
        }
    }
}
