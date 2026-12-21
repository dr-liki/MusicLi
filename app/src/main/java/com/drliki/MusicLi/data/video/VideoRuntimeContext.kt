package com.drliki.MusicLi.data.video

import android.content.Context

internal object VideoRuntimeContext {
    @Volatile
    var appContext: Context? = null
        private set

    fun ensureInitialized(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext
        }
    }

    fun requireAppContext(): Context =
        checkNotNull(appContext) { "VideoRuntimeContext not initialized" }
}
