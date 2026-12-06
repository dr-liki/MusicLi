package com.drliki.MusicLi.data.service

object MusicNotificationProvider {
    const val CUSTOM_COMMAND_CLOSE_PLAYER = "com.drliki.MusicLi.CLOSE_PLAYER"
    const val CUSTOM_COMMAND_TOGGLE_SHUFFLE = "com.drliki.MusicLi.TOGGLE_SHUFFLE"
    const val CUSTOM_COMMAND_SHUFFLE_ON = "com.drliki.MusicLi.SHUFFLE_ON"
    const val CUSTOM_COMMAND_SHUFFLE_OFF = "com.drliki.MusicLi.SHUFFLE_OFF"
    const val CUSTOM_COMMAND_SET_SHUFFLE_STATE = "com.drliki.MusicLi.SET_SHUFFLE_STATE"
    const val EXTRA_SHUFFLE_ENABLED = "com.drliki.MusicLi.extra.SHUFFLE_ENABLED"
    const val CUSTOM_COMMAND_CYCLE_REPEAT_MODE = "com.drliki.MusicLi.CYCLE_REPEAT"
    const val CUSTOM_COMMAND_LIKE = "com.drliki.MusicLi.LIKE"
    const val CUSTOM_COMMAND_SET_FAVORITE_STATE = "com.drliki.MusicLi.SET_FAVORITE_STATE"
    const val EXTRA_FAVORITE_ENABLED = "com.drliki.MusicLi.extra.FAVORITE_ENABLED"
    const val CUSTOM_COMMAND_COUNTED_PLAY = "com.drliki.MusicLi.COUNTED_PLAY"
    const val CUSTOM_COMMAND_CANCEL_COUNTED_PLAY = "com.drliki.MusicLi.CANCEL_COUNTED_PLAY"
    const val CUSTOM_COMMAND_SET_SLEEP_TIMER_DURATION = "com.drliki.MusicLi.SET_SLEEP_TIMER_DURATION"
    const val CUSTOM_COMMAND_SET_SLEEP_TIMER_END_OF_TRACK = "com.drliki.MusicLi.SET_SLEEP_TIMER_END_OF_TRACK"
    const val CUSTOM_COMMAND_CANCEL_SLEEP_TIMER = "com.drliki.MusicLi.CANCEL_SLEEP_TIMER"
    const val EXTRA_SLEEP_TIMER_MINUTES = "com.drliki.MusicLi.extra.SLEEP_TIMER_MINUTES"
    const val EXTRA_END_OF_TRACK_ENABLED = "com.drliki.MusicLi.extra.END_OF_TRACK_ENABLED"
    const val CUSTOM_COMMAND_RESUME_QUEUE_BY_ID = "com.drliki.MusicLi.RESUME_QUEUE_BY_ID"
    const val CUSTOM_COMMAND_CLEAR_ACTIVE_QUEUE = "com.drliki.MusicLi.CLEAR_ACTIVE_QUEUE"
    const val EXTRA_QUEUE_ID = "com.drliki.MusicLi.extra.QUEUE_ID"
}
