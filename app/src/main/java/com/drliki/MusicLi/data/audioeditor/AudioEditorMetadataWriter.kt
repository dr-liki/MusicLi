package com.drliki.MusicLi.data.audioeditor

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.kyant.taglib.Picture
import com.kyant.taglib.TagLib
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.images.AndroidArtwork
import timber.log.Timber
import java.io.File

/**
 * Copies embedded cover art & tags from the original song and writes edited metadata
 * into the exported audio file using MusicLi's existing TagLib / JAudioTagger stack.
 */
object AudioEditorMetadataWriter {

    data class CopiedArtwork(val bytes: ByteArray, val mimeType: String)

    fun extractSourceArtwork(context: Context, sourceUri: Uri, sourcePath: String?): CopiedArtwork? {
        runCatching {
            val file = sourcePath?.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.canRead() }
            val pfd = if (file != null) {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            } else {
                context.contentResolver.openFileDescriptor(sourceUri, "r")
            } ?: return null
            pfd.use { descriptor ->
                val dup = descriptor.detachFd()
                val pictures = TagLib.getPictures(dup)
                val front = pictures.firstOrNull { it.pictureType.contains("Front", ignoreCase = true) }
                    ?: pictures.firstOrNull()
                if (front != null && front.data.isNotEmpty()) {
                    return CopiedArtwork(front.data, front.mimeType.ifBlank { "image/jpeg" })
                }
            }
        }.onFailure {
            Timber.d(it, "TagLib artwork read skipped; trying JAudioTagger fallback")
        }

        val file = sourcePath?.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.canRead() } ?: return null
        return runCatching {
            val art = AudioFileIO.read(file)?.tag?.firstArtwork
            if (art != null && art.binaryData != null && art.binaryData.isNotEmpty()) {
                CopiedArtwork(art.binaryData, art.mimeType?.ifBlank { "image/jpeg" } ?: "image/jpeg")
            } else null
        }.getOrNull()
    }

    fun writeMetadataAndArtwork(
        targetFile: File,
        draft: AudioMetadataDraft,
        artwork: CopiedArtwork?,
    ): Boolean {
        if (!targetFile.exists() || targetFile.extension.equals("wav", ignoreCase = true)) {
            return targetFile.exists()
        }

        // Primary path: JAudioTagger handles M4A / FLAC tags & embedded artwork cleanly.
        val jAudioOk = runCatching {
            val audioFile = AudioFileIO.read(targetFile)
            val tag = audioFile.tagOrCreateAndSetDefault
            fun setOrClear(key: FieldKey, value: String) {
                val clean = value.trim()
                if (clean.isNotEmpty()) tag.setField(key, clean) else tag.deleteField(key)
            }
            setOrClear(FieldKey.TITLE, draft.title)
            setOrClear(FieldKey.ARTIST, draft.artist)
            setOrClear(FieldKey.ALBUM, draft.album)
            setOrClear(FieldKey.ALBUM_ARTIST, draft.albumArtist)
            setOrClear(FieldKey.GENRE, draft.genre)
            setOrClear(FieldKey.YEAR, draft.year)
            setOrClear(FieldKey.TRACK, draft.trackNumber)
            setOrClear(FieldKey.DISC_NO, draft.discNumber)
            setOrClear(FieldKey.LYRICS, draft.lyrics)
            if (artwork != null && artwork.bytes.isNotEmpty()) {
                val artObj = AndroidArtwork().apply {
                    binaryData = artwork.bytes
                    mimeType = artwork.mimeType
                    pictureType = 3 // Front cover
                }
                tag.deleteArtworkField()
                tag.setField(artObj)
            }
            audioFile.commit()
            true
        }.onFailure {
            Timber.w(it, "JAudioTagger write failed for %s; falling back to TagLib", targetFile.name)
        }.getOrDefault(false)

        if (jAudioOk) return true

        // Fallback path: TagLib
        return runCatching {
            val props = HashMap<String, Array<String>>().apply {
                if (draft.title.isNotBlank()) put("TITLE", arrayOf(draft.title.trim()))
                if (draft.artist.isNotBlank()) put("ARTIST", arrayOf(draft.artist.trim()))
                if (draft.album.isNotBlank()) put("ALBUM", arrayOf(draft.album.trim()))
                if (draft.albumArtist.isNotBlank()) put("ALBUMARTIST", arrayOf(draft.albumArtist.trim()))
                if (draft.genre.isNotBlank()) put("GENRE", arrayOf(draft.genre.trim()))
                if (draft.year.isNotBlank()) put("DATE", arrayOf(draft.year.trim()))
                if (draft.trackNumber.isNotBlank()) put("TRACKNUMBER", arrayOf(draft.trackNumber.trim()))
                if (draft.discNumber.isNotBlank()) put("DISCNUMBER", arrayOf(draft.discNumber.trim()))
                if (draft.lyrics.isNotBlank()) put("LYRICS", arrayOf(draft.lyrics.trim()))
            }
            ParcelFileDescriptor.open(targetFile, ParcelFileDescriptor.MODE_READ_WRITE).use { pfd ->
                TagLib.savePropertyMap(pfd.detachFd(), props)
            }
            if (artwork != null && artwork.bytes.isNotEmpty()) {
                ParcelFileDescriptor.open(targetFile, ParcelFileDescriptor.MODE_READ_WRITE).use { pfd ->
                    TagLib.savePictures(
                        pfd.detachFd(),
                        arrayOf(
                            Picture(
                                data = artwork.bytes,
                                mimeType = artwork.mimeType,
                                description = "Cover",
                                pictureType = "Front Cover",
                            )
                        ),
                    )
                }
            }
            true
        }.onFailure {
            Timber.w(it, "TagLib fallback write failed for %s", targetFile.name)
        }.getOrDefault(false)
    }
}
