package com.drliki.MusicLi.presentation.video

import android.os.Build
import android.view.SurfaceView
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player

/**
 * Attaches [player] to a [SurfaceView] on Android 14+ (API 34+) where clipped containers and PiP
 * compose SurfaceView without visual artifacts, and falls back to [TextureView] on older APIs
 * (or whenever explicitly requested for RenderEffect blur).
 */
@Composable
internal fun AdaptiveSyncedVideoSurface(
    player: Player,
    modifier: Modifier = Modifier,
    forceTextureView: Boolean = false,
    onSurfaceAttached: () -> Unit = {},
) {
    val useSurfaceView = !forceTextureView && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
    if (useSurfaceView) {
        var surfaceView by remember { mutableStateOf<SurfaceView?>(null) }
        AndroidView(
            factory = { ctx ->
                SurfaceView(ctx).also { sv ->
                    surfaceView = sv
                    player.setVideoSurfaceView(sv)
                    onSurfaceAttached()
                }
            },
            update = { sv ->
                if (surfaceView !== sv) {
                    surfaceView = sv
                    player.setVideoSurfaceView(sv)
                    onSurfaceAttached()
                }
            },
            modifier = modifier,
        )
        DisposableEffect(player) {
            onDispose {
                surfaceView?.let { sv -> player.clearVideoSurfaceView(sv) }
                surfaceView = null
            }
        }
    } else {
        var textureView by remember { mutableStateOf<TextureView?>(null) }
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).also { tv ->
                    textureView = tv
                    player.setVideoTextureView(tv)
                    onSurfaceAttached()
                }
            },
            update = { tv ->
                if (textureView !== tv) {
                    textureView = tv
                    player.setVideoTextureView(tv)
                    onSurfaceAttached()
                }
            },
            modifier = modifier,
        )
        DisposableEffect(player) {
            onDispose {
                textureView?.let { tv -> player.clearVideoTextureView(tv) }
                textureView = null
            }
        }
    }
}
