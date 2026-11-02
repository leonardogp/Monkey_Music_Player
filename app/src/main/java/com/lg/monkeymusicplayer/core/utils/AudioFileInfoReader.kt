package com.lg.monkeymusicplayer.core.utils

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.net.toUri
import com.lg.monkeymusicplayer.R
import com.lg.monkeymusicplayer.data.model.Song
import com.mpatric.mp3agic.Mp3File
import timber.log.Timber
import java.io.File
import java.util.Locale

data class AudioFileInfo(
    val fileName: String,
    val filePath: String,
    val fileSizeFormatted: String,
    val fileSizeBytes: Long,
    val extension: String,
    val mimeType: String,
    val durationFormatted: String,

    val bitrateFormatted: String,
    val sampleRateFormatted: String,
    val channelsFormatted: String,
    val bitDepthFormatted: String,
    val replayGainFormatted: String,

    val title: String,
    val artist: String,
    val album: String,
    val genre: String,
    val year: String,
    val composer: String
)

object AudioFileInfoReader {

    fun readInfo(context: Context, song: Song): AudioFileInfo {
        val notAvailable = context.getString(R.string.file_info_not_available)
        var resolvedFilePath: String? = null
        var fileSizeBytes: Long = -1L
        var uri: Uri? = null

        if (song.path.startsWith("/")) {
            resolvedFilePath = song.path
            val file = File(song.path)
            if (file.exists()) {
                fileSizeBytes = file.length()
            }
        } else if (song.path.startsWith("content://")) {
            val contentUri = song.path.toUri()
            uri = contentUri
            resolvedFilePath = resolveFilePathFromUri(context, contentUri, song.id)
            if (!resolvedFilePath.isNullOrBlank()) {
                val file = File(resolvedFilePath)
                if (file.exists()) {
                    fileSizeBytes = file.length()
                }
            }
            if (fileSizeBytes <= 0L) {
                try {
                    context.contentResolver.openAssetFileDescriptor(contentUri, "r")?.use { afd ->
                        fileSizeBytes = afd.length
                    }
                } catch (e: Exception) {
                    Timber.v("AudioFileInfoReader: could not open AFD for size")
                }
            }
        }

        val displayPath = resolvedFilePath ?: song.path
        val fileName = when {
            !resolvedFilePath.isNullOrBlank() -> File(resolvedFilePath).name
            else -> song.title.ifBlank { "Archivo" }
        }

        val extension = when {
            fileName.contains(".") -> fileName.substringAfterLast(".").lowercase(Locale.ROOT)
            !resolvedFilePath.isNullOrBlank() && resolvedFilePath.contains(".") -> resolvedFilePath.substringAfterLast(".").lowercase(Locale.ROOT)
            else -> notAvailable
        }

        val fileSizeFormatted = if (fileSizeBytes > 0) formatFileSize(fileSizeBytes) else notAvailable

        var mimeType = notAvailable
        var bitrateFormatted = notAvailable
        var sampleRateFormatted = notAvailable
        var channelsFormatted = notAvailable
        var year = notAvailable
        var composer = notAvailable
        var extractedDurationMs = song.duration

        val retriever = MediaMetadataRetriever()
        try {
            if (!resolvedFilePath.isNullOrBlank() && File(resolvedFilePath).exists()) {
                retriever.setDataSource(resolvedFilePath)
            } else if (uri != null) {
                retriever.setDataSource(context, uri)
            }

            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)?.let {
                if (it.isNotBlank()) mimeType = it
            }

            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.let { dur ->
                if (dur > 0L) extractedDurationMs = dur
            }

            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()?.let { bps ->
                if (bps > 0) {
                    val kbps = bps / 1000
                    bitrateFormatted = "$kbps kbps"
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull()?.let { sr ->
                    if (sr > 0) {
                        sampleRateFormatted = formatSampleRate(sr)
                    }
                }
            }

            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)?.let {
                if (it.isNotBlank()) year = it
            }

            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_COMPOSER)?.let {
                if (it.isNotBlank()) composer = it
            }
        } catch (e: Exception) {
            Timber.v("AudioFileInfoReader: error extracting metadata via retriever — ${e.message}")
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
                // Ignore release exception
            }
        }

        // Complement with mp3agic for MP3 files
        if (!resolvedFilePath.isNullOrBlank() && extension == "mp3") {
            try {
                val mp3 = Mp3File(resolvedFilePath)
                if (extractedDurationMs <= 0L && mp3.lengthInSeconds > 0) {
                    extractedDurationMs = mp3.lengthInSeconds * 1000L
                }
                if (bitrateFormatted == notAvailable && mp3.bitrate > 0) {
                    bitrateFormatted = "${mp3.bitrate} kbps"
                }
                if (sampleRateFormatted == notAvailable && mp3.sampleRate > 0) {
                    sampleRateFormatted = formatSampleRate(mp3.sampleRate)
                }
                if (!mp3.channelMode.isNullOrBlank()) {
                    channelsFormatted = mp3.channelMode
                }
            } catch (e: Exception) {
                Timber.v("AudioFileInfoReader: mp3agic parse error — ${e.message}")
            }
        }

        val durationFormatted = if (extractedDurationMs > 0L) formatDuration(extractedDurationMs) else notAvailable
        val replayGainFormatted = song.replayGain?.let { "${if (it >= 0) "+" else ""}${String.format(Locale.US, "%.2f", it)} dB" } ?: notAvailable

        return AudioFileInfo(
            fileName = fileName,
            filePath = displayPath,
            fileSizeFormatted = fileSizeFormatted,
            fileSizeBytes = fileSizeBytes,
            extension = extension.uppercase(Locale.ROOT),
            mimeType = mimeType,
            durationFormatted = durationFormatted,
            bitrateFormatted = bitrateFormatted,
            sampleRateFormatted = sampleRateFormatted,
            channelsFormatted = channelsFormatted,
            bitDepthFormatted = notAvailable,
            replayGainFormatted = replayGainFormatted,
            title = song.title.ifBlank { notAvailable },
            artist = song.artist.ifBlank { notAvailable },
            album = song.album.ifBlank { notAvailable },
            genre = song.genre.ifBlank { notAvailable },
            year = year,
            composer = composer
        )
    }

    private fun resolveFilePathFromUri(context: Context, uri: Uri, songId: Long): String? {
        val projection = arrayOf(MediaStore.Audio.Media.DATA)
        try {
            context.contentResolver.query(
                uri, projection, null, null, null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val col = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                    if (col != -1) {
                        val path = cursor.getString(col)
                        if (!path.isNullOrBlank()) return path
                    }
                }
            }
        } catch (e: Exception) {
            Timber.v("AudioFileInfoReader: could not query Uri directly")
        }

        try {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                "${MediaStore.Audio.Media._ID} = ?",
                arrayOf(songId.toString()),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val col = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                    if (col != -1) {
                        val path = cursor.getString(col)
                        if (!path.isNullOrBlank()) return path
                    }
                }
            }
        } catch (e: Exception) {
            Timber.v("AudioFileInfoReader: could not query MediaStore by ID")
        }
        return null
    }

    private fun formatFileSize(bytes: Long): String {
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return if (mb >= 1.0) {
            String.format(Locale.US, "%.2f MB (%d bytes)", mb, bytes)
        } else {
            String.format(Locale.US, "%.1f KB (%d bytes)", kb, bytes)
        }
    }

    private fun formatSampleRate(hz: Int): String {
        val khz = hz / 1000.0
        return String.format(Locale.US, "%.1f kHz (%d Hz)", khz, hz)
    }

    private fun formatDuration(durationMs: Long): String {
        val totalSeconds = durationMs / 1000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}
