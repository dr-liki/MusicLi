package com.drliki.MusicLi.data.video

import com.drliki.MusicLi.data.video.cipher.CipherDeobfuscator
import com.drliki.MusicLi.data.video.cipher.PlayerJsFetcher
import com.drliki.MusicLi.data.video.potoken.PagePoToken
import com.drliki.MusicLi.data.video.potoken.WebPoTokenSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Discards the current YouTube visitor identity, client demotions, signature timestamp, player.js
 * cache, host-unreachable state, and rate-limit cooldowns (Flow's ResetYouTubeSession equivalent).
 */
internal object YouTubeSessionResetter {
    suspend fun reset() {
        WebPoTokenSession.rotateVisitorIdentity()
        PagePoToken.discardAll()
        ClientGateTracker.clear()
        StreamHostFallback.shared.clear()
        YouTubeRateLimitGuard.shared.resetAll()
        withContext(Dispatchers.IO) {
            PlayerJsFetcher.invalidateCache()
        }
    }
}
