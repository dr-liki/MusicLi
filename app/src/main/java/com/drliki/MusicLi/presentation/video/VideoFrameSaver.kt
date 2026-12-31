package com.drliki.MusicLi.presentation.video

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * Captures the current video frame from either a [TextureView] or a [SurfaceView] (via
 * [PixelCopy]) and saves it into `Pictures/MusicLi` using MediaStore scoped storage.
 */
internal object VideoFrameSaver {
    suspend fun saveCurrentFrame(
        context: Context,
        rootView: View?,
        title: String,
    ): Uri? {
        val bitmap: Bitmap = captureBitmap(rootView) ?: return null
        return withContext(Dispatchers.IO) {
            try {
                val safeName = title
                    .replace(Regex("[^A-Za-z0-9._ -]+"), "_")
                    .trim()
                    .take(40)
                    .ifBlank { "MusicLi_Frame" }
                val fileName = "${safeName}_${System.currentTimeMillis()}.png"
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/MusicLi")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext null
                val wrote = resolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                } == true
                if (!wrote) {
                    runCatching { resolver.delete(uri, null, null) }
                    return@withContext null
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                }
                uri
            } catch (_: Throwable) {
                null
            } finally {
                bitmap.recycle()
            }
        }
    }

    private suspend fun captureBitmap(root: View?): Bitmap? {
        val videoSurface = findVideoView(root) ?: return null
        return when (videoSurface) {
            is TextureView -> videoSurface.takeIf { it.isAvailable }?.let {
                runCatching { it.bitmap }.getOrNull()
            }
            is SurfaceView -> {
                if (videoSurface.width <= 0 || videoSurface.height <= 0 || !videoSurface.holder.surface.isValid) {
                    return null
                }
                val bmp = Bitmap.createBitmap(
                    videoSurface.width,
                    videoSurface.height,
                    Bitmap.Config.ARGB_8888,
                )
                val copied = suspendCancellableCoroutine { cont ->
                    try {
                        PixelCopy.request(
                            videoSurface,
                            bmp,
                            { result ->
                                if (cont.isActive) cont.resume(result == PixelCopy.SUCCESS)
                            },
                            Handler(Looper.getMainLooper()),
                        )
                    } catch (_: Throwable) {
                        if (cont.isActive) cont.resume(false)
                    }
                }
                if (copied) bmp else {
                    bmp.recycle()
                    null
                }
            }
            else -> null
        }
    }

    private fun findVideoView(view: View?): View? {
        if (view == null) return null
        if (view is TextureView || view is SurfaceView) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                findVideoView(view.getChildAt(i))?.let { return it }
            }
        }
        return null
    }
}
