package com.drliki.MusicLi

object MainActivityIntentContract {
    val ACTION_SHUFFLE_ALL = "${BuildConfig.APPLICATION_ID}.ACTION_SHUFFLE_ALL"
    val ACTION_OPEN_PLAYLIST = "${BuildConfig.APPLICATION_ID}.ACTION_OPEN_PLAYLIST"
    const val EXTRA_PLAYLIST_ID = "playlist_id"
    val ACTION_RESUME_QUEUE = "${BuildConfig.APPLICATION_ID}.ACTION_RESUME_QUEUE"
    val ACTION_OPEN_QUEUE_SWITCHER = "${BuildConfig.APPLICATION_ID}.ACTION_OPEN_QUEUE_SWITCHER"
    const val EXTRA_QUEUE_ID = "queue_id"
    val ACTION_OPEN_UPDATES = "${BuildConfig.APPLICATION_ID}.ACTION_OPEN_UPDATES"
}
