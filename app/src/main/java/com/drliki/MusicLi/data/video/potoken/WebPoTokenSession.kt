package com.drliki.MusicLi.data.video.potoken

import android.util.Log
import com.drliki.MusicLi.data.video.InFlightRequestCoalescer
import com.drliki.MusicLi.data.video.innertube.FlowInnerTubeApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

enum class PlayerWallReroll {
    REROLLED,
    FRESH_VISITOR_WALLED,
    UNAVAILABLE,
}

object WebPoTokenSession {
    private const val TAG = "WebPoTokenSession"
    private const val REFUSALS_BEFORE_ROTATION = 2
    private const val ROTATION_COOLDOWN_MS = 5 * 60 * 1000L
    private const val WALL_REROLL_SETTLE_MS = 10 * 60 * 1000L

    private val generator = PoTokenGenerator
    private val rerollScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var lastWallRerollMs = 0L

    @Volatile
    private var playerWallRerollGeneration = -1
    private val visitorMutex = Mutex()
    private val rotationMutex = Mutex()

    @Volatile
    private var consecutiveLowTrustMints = 0

    @Volatile
    private var tokenRejections = 0

    @Volatile
    private var forceReattestNextMint = false

    @Volatile
    private var lastRotationMs = 0L

    private val attestationStuck: Boolean
        get() = tokenRejections >= REFUSALS_BEFORE_ROTATION

    @Volatile
    var identityGeneration: Int = 0
        private set

    private val mintCoalescer = InFlightRequestCoalescer<String, PoTokenResult?>(
        CoroutineScope(SupervisorJob() + Dispatchers.IO),
    )

    suspend fun sessionVisitorData(): String? {
        if (attestationStuck) rotateVisitorIdentity()
        FlowInnerTubeApi.visitorData?.takeIf { it.isNotBlank() }?.let { return it }
        return visitorMutex.withLock {
            FlowInnerTubeApi.visitorData?.takeIf { it.isNotBlank() }?.let { return@withLock it }
            val fetched = FlowInnerTubeApi.visitorData().getOrNull()?.takeIf { it.isNotBlank() }
            if (fetched != null) {
                FlowInnerTubeApi.visitorData = fetched
            }
            fetched
        }
    }

    suspend fun mintBounded(
        videoId: String,
        maxWaitMs: Long = 8_000L,
    ): PoTokenResult? = withTimeoutOrNull(maxWaitMs) {
        mintCoalescer.run(videoId) {
            val vd = sessionVisitorData() ?: return@run null
            try {
                generator.getWebClientPoTokenSuspend(videoId, vd, consumeReattestationRequest())
                    .also { noteMintTrust(it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Bounded PoToken mint failed for $videoId: ${e.message}")
                null
            }
        }
    }

    suspend fun mintForVisitorData(videoId: String, visitorData: String): PoTokenResult? =
        mintForVisitorData(videoId, visitorData, forceRefresh = false)

    suspend fun refreshForVisitorData(videoId: String, visitorData: String): PoTokenResult? =
        mintForVisitorData(videoId, visitorData, forceRefresh = true)

    private suspend fun mintForVisitorData(
        videoId: String,
        visitorData: String,
        forceRefresh: Boolean,
    ): PoTokenResult? {
        if (visitorData.isBlank()) return null
        return withTimeoutOrNull(45_000L) {
            try {
                generator.getWebClientPoTokenSuspend(videoId, visitorData, forceRefresh || consumeReattestationRequest())
                    .also { noteMintTrust(it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "PoToken mint failed for $videoId: ${e.message}")
                null
            }
        }
    }

    fun reportTokenRejected() {
        forceReattestNextMint = true
        tokenRejections++
    }

    private fun consumeReattestationRequest(): Boolean {
        if (!forceReattestNextMint) return false
        forceReattestNextMint = false
        return true
    }

    private fun noteMintTrust(result: PoTokenResult?) {
        if (result == null) return
        consecutiveLowTrustMints = if (generator.lastStreamingTokenWasLowTrust) {
            consecutiveLowTrustMints + 1
        } else {
            0
        }
    }

    suspend fun rotateVisitorIdentity() {
        rotationMutex.withLock {
            if (!attestationStuck) return@withLock
            val sinceLast = System.currentTimeMillis() - lastRotationMs
            if (lastRotationMs != 0L && sinceLast < ROTATION_COOLDOWN_MS) {
                tokenRejections = 0
                return@withLock
            }
            lastRotationMs = System.currentTimeMillis()
            consecutiveLowTrustMints = 0
            tokenRejections = 0
            generator.resetSession()
            FlowInnerTubeApi.visitorData = null
            identityGeneration++
        }
    }

    fun rerollAfterWall(client: String) {
        rerollScope.launch {
            rotationMutex.withLock {
                val now = System.currentTimeMillis()
                if (now - lastWallRerollMs < WALL_REROLL_SETTLE_MS) return@withLock
                val store = FlowInnerTubeApi.visitorIdentityStore() ?: return@withLock
                val takenAt = store.tryTakeReroll(now) ?: return@withLock
                val fresh = FlowInnerTubeApi.visitorData().getOrNull()?.takeIf { it.isNotBlank() }
                if (fresh == null) {
                    store.refundReroll(takenAt)
                    return@withLock
                }
                lastWallRerollMs = now
                generator.resetSession()
                consecutiveLowTrustMints = 0
                tokenRejections = 0
                FlowInnerTubeApi.visitorData = fresh
                identityGeneration++
                Log.w(TAG, "$client walled this visitor; re-rolled visitor identity")
            }
        }
    }

    suspend fun rerollAfterPlayerWall(walledGeneration: Int): PlayerWallReroll {
        rotationMutex.withLock {
            if (identityGeneration != walledGeneration) return PlayerWallReroll.REROLLED
            if (playerWallRerollGeneration == identityGeneration) {
                return PlayerWallReroll.FRESH_VISITOR_WALLED
            }
            val store = FlowInnerTubeApi.visitorIdentityStore() ?: return PlayerWallReroll.UNAVAILABLE
            val now = System.currentTimeMillis()
            val newNetwork = store.mintedOnOtherNetwork()
            val takenAt = if (newNetwork) null else store.tryTakeReroll(now) ?: return PlayerWallReroll.UNAVAILABLE
            val fresh = FlowInnerTubeApi.visitorData().getOrNull()?.takeIf { it.isNotBlank() }
            if (fresh == null) {
                takenAt?.let(store::refundReroll)
                return PlayerWallReroll.UNAVAILABLE
            }
            lastWallRerollMs = now
            generator.resetSession()
            consecutiveLowTrustMints = 0
            tokenRejections = 0
            FlowInnerTubeApi.visitorData = fresh
            identityGeneration++
            playerWallRerollGeneration = identityGeneration
            return PlayerWallReroll.REROLLED
        }
    }
}
