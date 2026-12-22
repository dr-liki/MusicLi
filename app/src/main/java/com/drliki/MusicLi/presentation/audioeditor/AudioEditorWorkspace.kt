package com.drliki.MusicLi.presentation.audioeditor

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaPlayer
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.net.toUri
import com.drliki.MusicLi.data.audioeditor.AudioEditorExporter
import com.drliki.MusicLi.data.audioeditor.AudioEditorMetadataWriter
import com.drliki.MusicLi.data.audioeditor.AudioEditorMode
import com.drliki.MusicLi.data.audioeditor.AudioEffectsConfig
import com.drliki.MusicLi.data.audioeditor.AudioEffectsEngine
import com.drliki.MusicLi.data.audioeditor.AudioExportFormat
import com.drliki.MusicLi.data.audioeditor.AudioMetadataDraft
import com.drliki.MusicLi.data.audioeditor.AudioWaveformData
import com.drliki.MusicLi.data.audioeditor.AudioWaveformExtractor
import com.drliki.MusicLi.data.audioeditor.NoiseProfileData
import com.drliki.MusicLi.data.audioeditor.PreparedEditResult
import com.drliki.MusicLi.data.audioeditor.StereoWavIo
import com.drliki.MusicLi.data.audioeditor.buildDefaultEditBaseName
import com.drliki.MusicLi.data.audioeditor.buildDefaultEditTitle
import com.drliki.MusicLi.data.model.Song
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.IOException

sealed class AudioEditorSaveOutcome {
    data class Success(val message: String, val savedUri: Uri?) : AudioEditorSaveOutcome()
    data class RequiresDeleteApproval(
        val savedUri: Uri,
        val originalUri: Uri,
        val message: String,
    ) : AudioEditorSaveOutcome()
    data class Failure(val error: String) : AudioEditorSaveOutcome()
}

internal class AudioEditorWorkspace(
    private val context: Context,
    val song: Song,
    val sourcePath: String?,
) {
    private val workDir = File(context.cacheDir, "audio_editor_${song.id}_${System.currentTimeMillis()}").apply {
        mkdirs()
    }
    val decodedWavFile = File(workDir, "source.wav")
    private val slicedWavFile = File(workDir, "sliced.wav")
    private val effectedWavFile = File(workDir, "effected.wav")
    private val previewBaseFile = File(workDir, "preview_out")

    private var cachedArtwork: AudioEditorMetadataWriter.CopiedArtwork? = null
    private var mediaPlayer: MediaPlayer? = null
    private var currentPreviewPath: String? = null

    val sourceUri: Uri = if (!sourcePath.isNullOrBlank() && File(sourcePath).canRead()) {
        Uri.fromFile(File(sourcePath))
    } else {
        song.contentUriString.toUri()
    }

    val displayFileName: String = sourcePath
        ?.takeIf { it.isNotBlank() }
        ?.substringAfterLast('/')
        ?.substringAfterLast('\\')
        ?.takeIf { it.isNotBlank() }
        ?: "${song.title}.${AudioExportFormat.defaultForMimeOrPath(song.mimeType, song.path).extension}"

    fun initialMetadataDraft(): AudioMetadataDraft = AudioMetadataDraft(
        fileBaseName = buildDefaultEditBaseName(displayFileName.ifBlank { song.title }),
        title = buildDefaultEditTitle(song.title),
        artist = song.displayArtist,
        album = song.album,
        albumArtist = song.albumArtist.orEmpty(),
        genre = song.genre.orEmpty(),
        year = song.year.takeIf { it > 0 }?.toString().orEmpty(),
        trackNumber = song.trackNumber.takeIf { it > 0 }?.toString().orEmpty(),
        discNumber = song.discNumber?.takeIf { it > 0 }?.toString().orEmpty(),
        lyrics = song.lyrics.orEmpty(),
    )

    suspend fun loadWaveformAndArtwork(
        cancelled: () -> Boolean,
        onProgress: (Int) -> Unit,
    ): AudioWaveformData = withContext(Dispatchers.IO) {
        cachedArtwork = runCatching {
            AudioEditorMetadataWriter.extractSourceArtwork(context, song.contentUriString.toUri(), sourcePath)
        }.getOrNull()
        AudioWaveformExtractor.decodeToWavAndWaveform(
            context = context,
            sourceUri = song.contentUriString.toUri(),
            sourcePath = sourcePath,
            outWavFile = decodedWavFile,
            cancelled = cancelled,
            onProgress = onProgress,
        )
    }

    suspend fun captureNoiseProfile(fromMs: Long, toMs: Long): NoiseProfileData? = withContext(Dispatchers.IO) {
        if (!decodedWavFile.exists()) return@withContext null
        AudioEffectsEngine.captureNoiseProfile(decodedWavFile, fromMs, toMs)
    }

    suspend fun prepareEdit(
        startMs: Long,
        endMs: Long,
        mode: AudioEditorMode,
        effects: AudioEffectsConfig,
        noiseProfile: NoiseProfileData?,
        format: AudioExportFormat,
        cancelled: () -> Boolean,
        onProgress: (Int, String) -> Unit,
    ): PreparedEditResult = withContext(Dispatchers.IO) {
        stopPlayback()
        onProgress(5, "Trimming audio…")
        StereoWavIo.sliceToStereoWav(
            inFile = decodedWavFile,
            outFile = slicedWavFile,
            startMs = startMs,
            endMs = endMs,
            mode = mode,
            cancelled = cancelled,
        )
        if (cancelled()) throw CancellationException("Cancelled")

        val hasEffects = effects.activeCount > 0 &&
            (effects.noiseReductionDb < 1f || noiseProfile != null || effects.copy(noiseReductionDb = 0f).activeCount > 0)
        val wavForExport = if (hasEffects) {
            onProgress(25, "Applying effects…")
            AudioEffectsEngine.applyEffects(
                inWav = slicedWavFile,
                outWav = effectedWavFile,
                config = effects,
                noiseProfile = noiseProfile,
                cancelled = cancelled,
                onProgress = { pct -> onProgress(25 + pct * 35 / 100, "Applying effects…") },
            )
            effectedWavFile
        } else {
            slicedWavFile
        }

        if (cancelled()) throw CancellationException("Cancelled")
        onProgress(60, "Encoding ${format.title}…")
        val encoded = AudioEditorExporter.exportWav(
            inWav = wavForExport,
            outBaseFile = previewBaseFile,
            format = format,
            cancelled = cancelled,
            onProgress = { pct -> onProgress(60 + pct * 40 / 100, "Encoding ${format.title}…") },
        )
        onProgress(100, "Ready")
        PreparedEditResult(
            filePath = encoded.file.absolutePath,
            durationMs = encoded.durationMs,
            fileSizeBytes = encoded.file.length(),
            format = format,
            actualExtension = encoded.extension,
            actualMimeType = encoded.mimeType,
        )
    }

    suspend fun saveAsNewFile(
        prepared: PreparedEditResult,
        draft: AudioMetadataDraft,
    ): AudioEditorSaveOutcome = withContext(Dispatchers.IO) {
        runCatching {
            val taggedCopy = File(workDir, "tagged.${prepared.actualExtension}")
            File(prepared.filePath).copyTo(taggedCopy, overwrite = true)
            AudioEditorMetadataWriter.writeMetadataAndArtwork(taggedCopy, draft, cachedArtwork)

            val cleanBase = draft.fileBaseName
                .replace(Regex("""[\\/:*?"<>|]+"""), "_")
                .trim()
                .ifBlank { buildDefaultEditBaseName(song.title) }
            val fileName = "$cleanBase.${prepared.actualExtension}"
            val preferredRelativePath = resolvePreferredRelativePath(sourcePath)
            val savedUri = writeIntoMediaStore(
                sourceFile = taggedCopy,
                displayName = fileName,
                mimeType = prepared.actualMimeType,
                relativePath = preferredRelativePath,
                title = draft.title,
                artist = draft.artist,
                album = draft.album,
            ) ?: writeIntoMediaStore(
                sourceFile = taggedCopy,
                displayName = fileName,
                mimeType = prepared.actualMimeType,
                relativePath = "${Environment.DIRECTORY_MUSIC}/MusicLi Edits/",
                title = draft.title,
                artist = draft.artist,
                album = draft.album,
            ) ?: throw IOException("Failed to save edited file into MediaStore")

            triggerMediaScan(savedUri)
            AudioEditorSaveOutcome.Success("Saved as $fileName", savedUri)
        }.getOrElse { error ->
            AudioEditorSaveOutcome.Failure(error.message ?: "Failed to save edited file")
        }
    }

    suspend fun replaceOriginal(
        prepared: PreparedEditResult,
        draft: AudioMetadataDraft,
    ): AudioEditorSaveOutcome = withContext(Dispatchers.IO) {
        val originalPath = sourcePath?.takeIf { it.isNotBlank() }
        val originalFile = originalPath?.let(::File)
        val originalUri = song.contentUriString.toUri()

        runCatching {
            val taggedCopy = File(workDir, "replace_tagged.${prepared.actualExtension}")
            File(prepared.filePath).copyTo(taggedCopy, overwrite = true)
            AudioEditorMetadataWriter.writeMetadataAndArtwork(taggedCopy, draft, cachedArtwork)

            val sameExtension = originalFile != null &&
                originalFile.extension.equals(prepared.actualExtension, ignoreCase = true)

            if (sameExtension && originalFile != null && originalFile.canWrite()) {
                val backup = File(workDir, "orig_backup.${originalFile.extension}")
                originalFile.copyTo(backup, overwrite = true)
                try {
                    taggedCopy.copyTo(originalFile, overwrite = true)
                    MediaScannerConnection.scanFile(
                        context,
                        arrayOf(originalFile.absolutePath),
                        arrayOf(prepared.actualMimeType),
                        null,
                    )
                    return@runCatching AudioEditorSaveOutcome.Success(
                        "Replaced ${originalFile.name}",
                        originalUri,
                    )
                } catch (e: Exception) {
                    backup.copyTo(originalFile, overwrite = true)
                    throw e
                }
            }

            // Format changed or scoped storage requires creating the replacement first, then requesting delete.
            val cleanBase = draft.fileBaseName
                .replace(Regex("""[\\/:*?"<>|]+"""), "_")
                .trim()
                .ifBlank { buildDefaultEditBaseName(song.title) }
            val fileName = "$cleanBase.${prepared.actualExtension}"
            val preferredRelativePath = resolvePreferredRelativePath(sourcePath)
            val savedUri = writeIntoMediaStore(
                sourceFile = taggedCopy,
                displayName = fileName,
                mimeType = prepared.actualMimeType,
                relativePath = preferredRelativePath,
                title = draft.title,
                artist = draft.artist,
                album = draft.album,
            ) ?: writeIntoMediaStore(
                sourceFile = taggedCopy,
                displayName = fileName,
                mimeType = prepared.actualMimeType,
                relativePath = "${Environment.DIRECTORY_MUSIC}/MusicLi Edits/",
                title = draft.title,
                artist = draft.artist,
                album = draft.album,
            ) ?: throw IOException("Could not write replacement file")

            triggerMediaScan(savedUri)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                originalUri.scheme == "content"
            ) {
                AudioEditorSaveOutcome.RequiresDeleteApproval(
                    savedUri = savedUri,
                    originalUri = originalUri,
                    message = "Saved replacement as $fileName",
                )
            } else {
                val deleted = runCatching {
                    if (originalFile != null && originalFile.canWrite()) originalFile.delete()
                    else context.contentResolver.delete(originalUri, null, null) > 0
                }.getOrDefault(false)
                if (deleted) {
                    AudioEditorSaveOutcome.Success("Replaced with $fileName", savedUri)
                } else {
                    AudioEditorSaveOutcome.Success("Saved as $fileName (original kept)", savedUri)
                }
            }
        }.getOrElse { error ->
            AudioEditorSaveOutcome.Failure(error.message ?: "Failed to replace original file")
        }
    }

    private fun resolvePreferredRelativePath(path: String?): String {
        val fallback = "${Environment.DIRECTORY_MUSIC}/MusicLi Edits/"
        if (path.isNullOrBlank()) return fallback
        val root = Environment.getExternalStorageDirectory().absolutePath.trimEnd('/') + "/"
        if (!path.startsWith(root)) return fallback
        val parentRel = path.removePrefix(root).substringBeforeLast('/', missingDelimiterValue = "")
        if (parentRel.isBlank()) return fallback
        return "${parentRel.trimEnd('/')}/"
    }

    private fun writeIntoMediaStore(
        sourceFile: File,
        displayName: String,
        mimeType: String,
        relativePath: String,
        title: String,
        artist: String,
        album: String,
    ): Uri? {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
            put(MediaStore.Audio.Media.RELATIVE_PATH, relativePath)
            put(MediaStore.Audio.Media.TITLE, title)
            put(MediaStore.Audio.Media.ARTIST, artist)
            put(MediaStore.Audio.Media.ALBUM, album)
            put(MediaStore.Audio.Media.IS_MUSIC, 1)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
        }
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        val itemUri = runCatching { resolver.insert(collection, values) }.getOrNull() ?: return null
        return runCatching {
            resolver.openOutputStream(itemUri, "w")?.use { out ->
                FileInputStream(sourceFile).use { input -> input.copyTo(out) }
            } ?: throw IOException("Unable to open output stream")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val done = ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }
                resolver.update(itemUri, done, null, null)
            }
            itemUri
        }.onFailure {
            runCatching { resolver.delete(itemUri, null, null) }
        }.getOrNull()
    }

    private fun triggerMediaScan(uri: Uri) {
        runCatching {
            val id = ContentUris.parseId(uri)
            val projection = arrayOf(MediaStore.Audio.Media.DATA)
            context.contentResolver.query(
                uri, projection, null, null, null
            )?.use { c ->
                if (c.moveToFirst()) {
                    val data = c.getString(0)
                    if (!data.isNullOrBlank()) {
                        MediaScannerConnection.scanFile(context, arrayOf(data), null, null)
                    }
                }
            }
            id
        }
    }

    fun preparePlayerFor(path: String, onPrepared: (Long) -> Unit, onComplete: () -> Unit) {
        if (currentPreviewPath == path && mediaPlayer != null) {
            onPrepared(mediaPlayer?.duration?.toLong()?.coerceAtLeast(0L) ?: 0L)
            return
        }
        stopPlayback()
        releasePlayer()
        currentPreviewPath = path
        runCatching {
            MediaPlayer().apply {
                setDataSource(path)
                setOnPreparedListener { mp -> onPrepared(mp.duration.toLong().coerceAtLeast(0L)) }
                setOnCompletionListener { onComplete() }
                prepareAsync()
                mediaPlayer = this
            }
        }
    }

    fun seekTo(ms: Long) {
        runCatching {
            mediaPlayer?.seekTo(ms.coerceAtLeast(0L).toInt())
        }
    }

    fun play(fromMs: Long? = null) {
        runCatching {
            val mp = mediaPlayer ?: return
            if (fromMs != null) mp.seekTo(fromMs.coerceAtLeast(0L).toInt())
            if (!mp.isPlaying) mp.start()
        }
    }

    fun pause() {
        runCatching {
            mediaPlayer?.takeIf { it.isPlaying }?.pause()
        }
    }

    fun isPlaying(): Boolean = runCatching { mediaPlayer?.isPlaying == true }.getOrDefault(false)

    fun currentPositionMs(): Long = runCatching { mediaPlayer?.currentPosition?.toLong() ?: 0L }.getOrDefault(0L)

    fun stopPlayback() {
        pause()
    }

    fun releasePlayer() {
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        currentPreviewPath = null
    }

    fun cleanup() {
        releasePlayer()
        runCatching { workDir.deleteRecursively() }
    }
}
