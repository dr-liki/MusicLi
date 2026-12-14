package com.drliki.MusicLi.data.preferences

import androidx.compose.runtime.Immutable

@Immutable
enum class AppIconStyle(
    val storageKey: String,
    val aliasName: String
) {
    EDITORIAL(
        storageKey = "editorial",
        aliasName = ".MainActivityEditorial"
    ),
    CLASSIC(
        storageKey = "classic",
        aliasName = ".MainActivityClassic"
    );

    companion object {
        val default: AppIconStyle = EDITORIAL

        fun fromStorageKey(key: String?): AppIconStyle =
            entries.find { it.storageKey == key } ?: default
    }
}
