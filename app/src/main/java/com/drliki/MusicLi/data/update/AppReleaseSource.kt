package com.drliki.MusicLi.data.update

import android.os.Build
import com.drliki.MusicLi.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Looks up the newest published build of each channel. */
@Singleton
class AppReleaseSource @Inject constructor(
    baseClient: OkHttpClient,
) {
    private val client = baseClient.newBuilder()
        .addInterceptor { chain ->
            chain.proceed(
                chain.request().newBuilder()
                    .header("User-Agent", "MusicLi/${BuildConfig.VERSION_NAME} ($PROJECT_URL)")
                    .build()
            )
        }
        .build()

    /** Newest release of [channel], or null when the channel has nothing installable for this device. */
    suspend fun latest(channel: UpdateChannel): AppRelease? = withContext(Dispatchers.IO) {
        val releases = JSONArray(getBody(GITHUB_RELEASES_API))
        val abis = Build.SUPPORTED_ABIS.toList()
        when (channel) {
            UpdateChannel.STABLE -> parseLatestStable(releases, supportedAbis = abis)
            UpdateChannel.ALPHA -> parseLatestAlpha(releases, supportedAbis = abis)
        }
    }

    private fun getBody(url: String): String {
        val request = Request.Builder().url(url).header("Accept", "application/json").get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} from $url")
            return response.body.string()
        }
    }

    companion object {
        private const val PROJECT_URL = "https://github.com/dr-liki/MusicLi"

        /** Release applicationId; debug builds add a suffix but should still see real releases. */
        internal const val PUBLISHED_PACKAGE = "com.drliki.MusicLi"
        internal const val VIVO_ORIGIN_PACKAGE = "com.tencent.qqmusic"
        private const val GITHUB_RELEASES_API =
            "https://api.github.com/repos/dr-liki/MusicLi/releases?per_page=30"

        internal fun expectedPublishedPackage(isVivoOrigin: Boolean = BuildConfig.VIVO_ORIGIN): String {
            return if (isVivoOrigin) VIVO_ORIGIN_PACKAGE else PUBLISHED_PACKAGE
        }

        /**
         * Newest stable GitHub Release with an APK for one of [supportedAbis] (or universal APK).
         * Release workflow assets are named `MusicLi-<version>-<abi>.apk`, `MusicLi-<version>.apk`,
         * or `MusicLi-<version>-vivo-origin.apk` when [isVivoOrigin] is enabled.
         */
        internal fun parseLatestStable(
            releases: JSONArray,
            supportedAbis: List<String>,
            isVivoOrigin: Boolean = BuildConfig.VIVO_ORIGIN,
        ): AppRelease? {
            return (0 until releases.length())
                .mapNotNull { releases.optJSONObject(it) }
                .filter { !it.optBoolean("prerelease") && !it.optBoolean("draft") }
                .mapNotNull { release ->
                    val tag = release.optString("tag_name")
                    val version = StableVersion.parse(tag) ?: return@mapNotNull null
                    val asset = pickAsset(
                        assets = release.optJSONArray("assets"),
                        supportedAbis = supportedAbis,
                        isVivoOrigin = isVivoOrigin,
                    ) ?: return@mapNotNull null
                    version to AppRelease(
                        channel = UpdateChannel.STABLE,
                        versionName = tag.removePrefix("v"),
                        versionCode = null,
                        apkUrl = asset.optString("browser_download_url"),
                        apkSizeBytes = asset.optLong("size", -1L).takeIf { it > 0 },
                        pageUrl = release.optString("html_url").ifBlank { "$PROJECT_URL/releases/tag/$tag" },
                    )
                }
                .maxByOrNull { (version, _) -> version }
                ?.second
        }

        /**
         * Newest alpha prerelease with an APK for one of [supportedAbis] (in device preference
         * order), or `MusicLi-<version>-vivo-origin.apk` when [isVivoOrigin] is enabled.
         */
        internal fun parseLatestAlpha(
            releases: JSONArray,
            supportedAbis: List<String>,
            isVivoOrigin: Boolean = BuildConfig.VIVO_ORIGIN,
        ): AppRelease? {
            return (0 until releases.length())
                .mapNotNull { releases.optJSONObject(it) }
                .filter { it.optBoolean("prerelease") && !it.optBoolean("draft") }
                .mapNotNull { release ->
                    val tag = release.optString("tag_name")
                    val version = AlphaVersion.parse(tag) ?: return@mapNotNull null
                    val asset = pickAsset(
                        assets = release.optJSONArray("assets"),
                        supportedAbis = supportedAbis,
                        isVivoOrigin = isVivoOrigin,
                    ) ?: return@mapNotNull null
                    version to AppRelease(
                        channel = UpdateChannel.ALPHA,
                        versionName = tag.removePrefix("v"),
                        versionCode = null,
                        apkUrl = asset.optString("browser_download_url"),
                        apkSizeBytes = asset.optLong("size", -1L).takeIf { it > 0 },
                        pageUrl = release.optString("html_url").ifBlank { "$PROJECT_URL/releases/tag/$tag" },
                    )
                }
                .maxByOrNull { (version, _) -> version }
                ?.second
        }

        private fun pickAsset(
            assets: JSONArray?,
            supportedAbis: List<String>,
            isVivoOrigin: Boolean = BuildConfig.VIVO_ORIGIN,
        ): JSONObject? {
            if (assets == null) return null
            val apks = (0 until assets.length())
                .mapNotNull { assets.optJSONObject(it) }
                .filter {
                    val name = it.optString("name")
                    name.endsWith(".apk") && it.optString("browser_download_url").isNotBlank()
                }
            if (isVivoOrigin) {
                return apks.firstOrNull { asset ->
                    asset.optString("name").lowercase().contains("vivo")
                }
            }
            val standardApks = apks.filterNot { asset ->
                asset.optString("name").lowercase().contains("vivo")
            }
            return supportedAbis.firstNotNullOfOrNull { abi ->
                standardApks.firstOrNull { it.optString("name").endsWith("-$abi.apk") }
            } ?: standardApks.firstOrNull { name ->
                val n = name.optString("name")
                !n.contains("-arm64-v8a.apk") && !n.contains("-armeabi-v7a.apk") && !n.contains("-x86")
            }
        }
    }
}
