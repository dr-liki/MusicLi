package com.drliki.MusicLi.data.video.cipher

import android.net.Uri
import android.util.Log
import com.drliki.MusicLi.data.video.VideoRuntimeContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

object CipherDeobfuscator {
    private const val TAG = "CipherDeobfuscator"

    private var cipherWebView: CipherWebView? = null
    private var currentPlayerHash: String? = null
    private val webViewMutex = Mutex()

    @Volatile
    private var cachedSignatureTimestamp: Int? = null

    @Volatile
    private var lastAnalyzedHash: String? = null

    @Volatile
    private var refetchedForHash: String? = null

    suspend fun ensureSignatureTimestamp(): Int? {
        cachedSignatureTimestamp?.let { return it }
        return try {
            val playerJs = PlayerJsFetcher.getPlayerJs()?.first ?: return null
            FunctionNameExtractor.extractSignatureTimestamp(playerJs)?.also { cachedSignatureTimestamp = it }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "ensureSignatureTimestamp failed: ${e.message}")
            cachedSignatureTimestamp
        }
    }

    suspend fun deobfuscateSignature(signature: String): String? = try {
        val webView = webViewMutex.withLock { getOrCreateWebView(forceRefresh = false) }
        webView?.takeIf { it.sigFunctionAvailable }?.decipherSignature(signature)?.takeIf { it != signature }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Signature decipher failed: ${e.message}")
        null
    }

    suspend fun playerHash(): String? = PlayerJsFetcher.getPlayerJs()?.second

    suspend fun transformNParamInUrl(url: String): String {
        val nMatch = Regex("[?&]n=([^&]+)").find(url) ?: return url
        val nValue = Uri.decode(nMatch.groupValues[1])
        return try {
            val webView = webViewMutex.withLock { getOrCreateWebView(forceRefresh = false) } ?: return url
            if (!webView.nFunctionAvailable) return url
            val transformedN = webView.transformN(nValue)
            url.replaceFirst(Regex("([?&])n=[^&]+"), "$1n=${Uri.encode(transformedN)}")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "N-transform failed: ${e.message}")
            url
        }
    }

    private suspend fun getOrCreateWebView(forceRefresh: Boolean): CipherWebView? {
        if (!forceRefresh && cipherWebView?.isDestroyed == false) return cipherWebView
        if (cipherWebView != null) closeWebView()
        buildWebView(forceRefresh)?.let { return it }
        val failedHash = lastAnalyzedHash
        if (forceRefresh || failedHash == null || refetchedForHash == failedHash) return null
        refetchedForHash = failedHash
        PlayerJsFetcher.invalidateCache()
        return buildWebView(forceRefresh = true)
    }

    private suspend fun buildWebView(forceRefresh: Boolean): CipherWebView? {
        val (playerJs, hash) = PlayerJsFetcher.getPlayerJs(forceRefresh = forceRefresh) ?: return null
        val analysis = FunctionNameExtractor.analyzePlayerJs(playerJs, knownHash = hash)
        cachedSignatureTimestamp = analysis.signatureTimestamp
        lastAnalyzedHash = hash
        if (analysis.sigInfo == null && analysis.nFuncInfo == null) return null
        val webView = CipherWebView.create(
            context = VideoRuntimeContext.requireAppContext(),
            playerJs = playerJs,
            sigInfo = analysis.sigInfo,
            nFuncInfo = analysis.nFuncInfo,
        )
        cipherWebView = webView
        currentPlayerHash = hash
        return webView
    }

    private suspend fun closeWebView() {
        withContext(Dispatchers.Main) { cipherWebView?.close() }
        cipherWebView = null
        currentPlayerHash = null
    }
}
