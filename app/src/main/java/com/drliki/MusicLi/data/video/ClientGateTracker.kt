package com.drliki.MusicLi.data.video

import com.drliki.MusicLi.data.video.potoken.WebPoTokenSession
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

open class ClientGateRegistry(
    private val ttlMs: Long,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val onGated: (clientName: String) -> Unit = {},
) {
    private val gatedUntilMs = ConcurrentHashMap<String, Long>()
    private val refusalStrikes = ConcurrentHashMap<String, Int>()

    fun reportGated(clientName: String?) {
        val key = clientName?.takeIf { it.isNotBlank() }?.uppercase() ?: return
        gatedUntilMs[key] = clockMs() + ttlMs
        onGated(key)
    }

    fun reportRefused(clientName: String?): Boolean {
        val key = clientName?.takeIf { it.isNotBlank() }?.uppercase() ?: return false
        val strikes = refusalStrikes.merge(key, 1, Int::plus) ?: 1
        if (strikes < REFUSALS_BEFORE_DEMOTION) return false
        refusalStrikes.remove(key)
        gatedUntilMs[key] = clockMs() + ttlMs
        return true
    }

    fun reportDenied(url: String?, fallbackClientName: String? = null): StreamDenialKind {
        val kind = StreamDenialClassifier.classify(url, nowSeconds = clockMs() / 1000)
        val client = StreamDenialClassifier.clientOf(url) ?: fallbackClientName
        when (kind) {
            StreamDenialKind.ATTESTATION_GATED -> reportGated(client)
            StreamDenialKind.TOKEN_REJECTED -> reportRefused(client)
            StreamDenialKind.URL_EXPIRED, StreamDenialKind.UNKNOWN -> Unit
        }
        return kind
    }

    fun isGated(clientName: String?): Boolean {
        val key = clientName?.takeIf { it.isNotBlank() }?.uppercase() ?: return false
        val until = gatedUntilMs[key] ?: return false
        if (clockMs() >= until) {
            gatedUntilMs.remove(key, until)
            return false
        }
        return true
    }

    fun gatedClients(): Set<String> {
        val now = clockMs()
        gatedUntilMs.entries.removeAll { it.value <= now }
        return gatedUntilMs.keys.toSet()
    }

    fun clear() {
        gatedUntilMs.clear()
        refusalStrikes.clear()
    }

    private companion object {
        const val REFUSALS_BEFORE_DEMOTION = 2
    }
}

private val VISITOR_WALLED_CLIENTS = setOf("VISIONOS", "ANDROID_VR")

object ClientGateTracker : ClientGateRegistry(
    ttlMs = TimeUnit.MINUTES.toMillis(30),
    onGated = { client ->
        if (client in VISITOR_WALLED_CLIENTS) {
            WebPoTokenSession.rerollAfterWall(client)
        }
    },
)
