package com.drliki.MusicLi.data.video

/**
 * Holds the first attested SABR web bundle opened during extraction at zero extra request cost,
 * used as an automatic fallback when every other YouTube client is blocked (e.g. on a VPN).
 */
internal class SpareWebSession {
    @Volatile
    private var spareBundle: SyncedVideoStreamBundle? = null

    fun keep(bundle: SyncedVideoStreamBundle) {
        if (spareBundle == null && bundle.sabrInfo != null) {
            spareBundle = bundle
        }
    }

    fun take(): SyncedVideoStreamBundle? {
        val held = spareBundle
        spareBundle = null
        return held
    }
}
