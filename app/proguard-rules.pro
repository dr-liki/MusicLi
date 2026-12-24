
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

-keepattributes Signature, InnerClasses, EnclosingMethod, AnnotationDefault, *Annotation*

# Cast framework classes loaded via manifest/reflective entry points.
-keep class com.drliki.MusicLi.data.service.cast.CastOptionsProvider { *; }
-keep class * implements com.google.android.gms.cast.framework.OptionsProvider

-keep class com.kyant.taglib.** { *; }

-keep class org.jaudiotagger.tag.** { *; }
-dontwarn org.jaudiotagger.**

-dontwarn java.awt.**
-dontwarn javax.imageio.**
-dontwarn javax.sound.sampled.**
-dontwarn javax.swing.filechooser.FileFilter
-dontwarn javax.lang.model.**

-keep class androidx.media3.decoder.ffmpeg.** { *; }
-keep class androidx.media3.exoplayer.ffmpeg.** { *; }

-keep class androidx.media3.decoder.midi.** { *; }
-keep class com.jsyn.** { *; }
-keep class com.softsynth.** { *; }
-dontwarn com.jsyn.**
-dontwarn com.softsynth.**

-keepclassmembers class com.drliki.MusicLi.data.model.** { *; }
-keep class com.drliki.MusicLi.data.explore.** { *; }
-keepclassmembers class com.drliki.MusicLi.data.explore.** { *; }

-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken

-keep class com.drliki.MusicLi.data.preferences.PreferenceBackupEntry { *; }
-keep class com.drliki.MusicLi.data.backup.model.** { *; }
-keep class com.drliki.MusicLi.data.backup.module.** { *; }
-keep class com.drliki.MusicLi.data.database.FavoritesEntity { *; }
-keep class com.drliki.MusicLi.data.database.SongEngagementEntity { *; }
-keep class com.drliki.MusicLi.data.database.LyricsEntity { *; }
-keep class com.drliki.MusicLi.data.database.SearchHistoryEntity { *; }
-keep class com.drliki.MusicLi.data.database.TransitionRuleEntity { *; }
-keep class com.drliki.MusicLi.data.database.AudioBookmarkEntity { *; }
-keep class com.drliki.MusicLi.data.database.StreamedSongSnapshotEntity { *; }
-keep class com.drliki.MusicLi.data.stats.PlaybackStatsRepository$PlayedSongSnapshot { *; }

-keep class io.ktor.server.engine.** { *; }
-keep class io.ktor.server.cio.** { *; }
-dontwarn io.ktor.**
-dontwarn kotlinx.coroutines.**
-dontwarn org.slf4j.**
-dontwarn java.lang.management.**
-dontwarn reactor.blockhound.**

-keep class com.atilika.kuromoji.** { *; }
-keepnames class com.atilika.kuromoji.** { *; }
-dontwarn com.atilika.kuromoji.**

-keep class net.sourceforge.pinyin4j.** { *; }
-keepclassmembers class net.sourceforge.pinyin4j.** { *; }
-dontwarn net.sourceforge.pinyin4j.**

-keep class * extends androidx.glance.appwidget.action.ActionCallback { <init>(); }

-assumenosideeffects class timber.log.Timber {
    public static void v(...);
    public static void d(...);
    public static void i(...);
    public static timber.log.Timber$Tree tag(java.lang.String);
}
-assumenosideeffects class timber.log.Timber$Tree {
    public void v(...);
    public void d(...);
    public void i(...);
}
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# NewPipe's YouTube extractor loads service implementations and its
# JavaScript deobfuscation engine dynamically.
-keep class org.schabi.newpipe.extractor.** { *; }
-dontwarn org.schabi.newpipe.extractor.**
-keep class org.jsoup.** { *; }
-dontwarn org.jsoup.**
-dontwarn java.beans.**
# NewPipe's JS engine (Rhino) resolves classes by name at runtime
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter { *; }
-dontwarn org.mozilla.javascript.**
-dontwarn org.mozilla.classfile.**
-dontwarn javax.script.**

# Video extraction WebView JS bridges, InnerTube kotlinx.serialization models, and Brotli SABR decoding.
-keepclassmembers class com.drliki.MusicLi.data.video.cipher.CipherWebView {
    @android.webkit.JavascriptInterface <methods>;
}
-keepclassmembers class com.drliki.MusicLi.data.video.potoken.PoTokenWebView {
    @android.webkit.JavascriptInterface <methods>;
}
-keepclasseswithmembers class com.drliki.MusicLi.data.video.innertube.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers class com.drliki.MusicLi.data.video.innertube.** {
    *** Companion;
}
-keep class com.drliki.MusicLi.data.video.innertube.** { *; }
-dontwarn org.brotli.**

# Gson models for Deezer track search and online tag metadata.
-keep class com.drliki.MusicLi.data.network.deezer.** { *; }
-dontwarn androidx.media3.exoplayer.hls.**

