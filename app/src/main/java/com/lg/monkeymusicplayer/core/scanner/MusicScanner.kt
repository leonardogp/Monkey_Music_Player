package com.lg.monkeymusicplayer.core.scanner

import android.content.ContentUris
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.lg.monkeymusicplayer.BuildConfig
import com.lg.monkeymusicplayer.data.model.Song
import com.lg.monkeymusicplayer.util.PermissionHelper
import timber.log.Timber
import java.io.File

class MusicScanner(private val context: Context) {

    fun invalidateGenreCache() {
        genreCache = null
        genreCacheTimeMs = 0L
    }

    private var genreCache: Map<Long, String>? = null
    private var genreCacheTimeMs: Long = 0L
    private val GENRE_CACHE_TTL_MS = 5L * 60L * 1000L

    internal fun isPathExcluded(fullPath: String, excludedPaths: List<String>): Boolean {
        if (fullPath.isBlank() || excludedPaths.isEmpty()) return false
        val normalizedFile = fullPath.trimEnd('/')
        return excludedPaths.any { ex ->
            val normalizedEx = ex.trimEnd('/')
            normalizedFile == normalizedEx || normalizedFile.startsWith("$normalizedEx/")
        }
    }

    suspend fun scan(
        excludedPaths: List<String> = emptyList(),
        existingIds: Set<Long> = emptySet(),
        onProgress: (Int, Int) -> Unit = { _, _ -> },
        onSongsFound: suspend (List<Song>) -> Unit = {}
    ): List<Song> {
        val songs = mutableListOf<Song>()
        val scannedPaths = mutableSetOf<String>()

        val genreMap = loadAllGenres()

        if (!PermissionHelper.hasReadPermissions(context)) {
            Timber.w("MusicScanner: scan abortado — permisos no concedidos")
            return songs
        }

        // 1. Trigger MediaScanner en directorios principales de almacenamiento
        val storageDirs = getStorageDirectories(context)
        storageDirs.forEach { dir ->
            try {
                MediaScannerConnection.scanFile(context, arrayOf(dir.absolutePath), null, null)
            } catch (e: Exception) {
                Timber.e(e, "Error triggering MediaScannerConnection for ${dir.absolutePath}")
            }
        }

        // 2. Determinar volúmenes de almacenamiento montados
        val volumesToScan: Set<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                MediaStore.getExternalVolumeNames(context)
            } catch (_: Exception) {
                setOf("external_primary")
            }
        } else {
            setOf("external")
        }

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DURATION
        )

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 " +
                "AND (${MediaStore.Audio.Media.IS_RINGTONE} = 0 OR ${MediaStore.Audio.Media.IS_RINGTONE} IS NULL) " +
                "AND (${MediaStore.Audio.Media.IS_ALARM} = 0 OR ${MediaStore.Audio.Media.IS_ALARM} IS NULL) " +
                "AND (${MediaStore.Audio.Media.IS_NOTIFICATION} = 0 OR ${MediaStore.Audio.Media.IS_NOTIFICATION} IS NULL) " +
                "AND (${MediaStore.Audio.Media.DURATION} IS NULL OR ${MediaStore.Audio.Media.DURATION} >= 10000)"

        val artworkBase = Uri.parse("content://media/external/audio/albumart")

        for (volumeName in volumesToScan) {
            val volumeMediaUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Audio.Media.getContentUri(volumeName)
            } else {
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            }

            // Diagnóstico de conteo de filas en builds de depuración
            if (BuildConfig.DEBUG) {
                val rawCount = try {
                    context.contentResolver.query(
                        volumeMediaUri,
                        arrayOf(MediaStore.Audio.Media._ID),
                        null, null, null
                    )?.use { it.count } ?: 0
                } catch (_: Exception) { -1 }

                val filteredCount = try {
                    context.contentResolver.query(
                        volumeMediaUri,
                        arrayOf(MediaStore.Audio.Media._ID),
                        selection,
                        null, null
                    )?.use { it.count } ?: 0
                } catch (_: Exception) { -1 }

                Timber.d("MusicScanner: volume [$volumeName] -> raw rows: $rawCount, music filtered rows: $filteredCount")
            }

            val cursor = context.contentResolver.query(
                volumeMediaUri,
                projection,
                selection,
                null, null
            )

            cursor?.use { c ->
                val colId       = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val colAlbumId  = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val colTitle    = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val colArtist   = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val colAlbum    = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val colData     = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                val colDuration = c.getColumnIndex(MediaStore.Audio.Media.DURATION)

                val BATCH_SIZE = 150
                val batch = mutableListOf<Song>()

                while (c.moveToNext()) {
                    val fullPath = c.getString(colData) ?: ""

                    if (fullPath.isNotEmpty() && isPathExcluded(fullPath, excludedPaths)) continue
                    if (fullPath.isNotEmpty()) scannedPaths.add(fullPath)

                    val mediaStoreId = c.getLong(colId)
                    val albumId      = c.getLong(colAlbumId)
                    val durationMs   = if (colDuration != -1) c.getLong(colDuration) else 0L

                    batch.add(Song(
                        id          = 0L,
                        albumId     = albumId,
                        title       = c.getString(colTitle)  ?: "Desconocido",
                        artist      = c.getString(colArtist) ?: "Artista Desconocido",
                        album       = c.getString(colAlbum)  ?: "Álbum Desconocido",
                        genre       = genreMap[mediaStoreId] ?: "Sin género",
                        folder      = if (fullPath.isNotEmpty())
                                          File(fullPath).parentFile?.name ?: "Raíz"
                                      else "Desconocida",
                        path        = ContentUris.withAppendedId(volumeMediaUri, mediaStoreId).toString(),
                        albumArtUri = ContentUris.withAppendedId(artworkBase, albumId).toString(),
                        duration    = durationMs,
                        replayGain  = null,
                        volumeName  = volumeName,
                        mediaStoreId = mediaStoreId
                    ))

                    if (batch.size >= BATCH_SIZE) {
                        songs.addAll(batch)
                        onSongsFound(batch.toList())
                        batch.clear()
                    }
                }

                if (batch.isNotEmpty()) {
                    songs.addAll(batch)
                    onSongsFound(batch.toList())
                }
            }
        }

        onProgress(songs.size, songs.size)
        return songs
    }

    private fun getStorageDirectories(context: Context): List<File> {
        val dirs = mutableListOf<File>()
        try {
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)?.let { if (it.exists()) dirs.add(it) }
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)?.let { if (it.exists()) dirs.add(it) }
            Environment.getExternalStorageDirectory()?.let { if (it.exists()) dirs.add(it) }

            ContextCompat.getExternalFilesDirs(context, null).forEach { file ->
                file?.let {
                    var root: File? = it
                    while (root != null && root.absolutePath != "/storage" && root.absolutePath != "/") {
                        val parent = root.parentFile
                        if (parent != null && parent.absolutePath == "/storage") {
                            dirs.add(root)
                            break
                        }
                        root = parent
                    }
                }
            }

            val storageDir = File("/storage")
            if (storageDir.exists() && storageDir.isDirectory) {
                storageDir.listFiles()?.forEach { volume ->
                    if (volume.isDirectory && volume.name != "emulated" && volume.name != "self") {
                        dirs.add(volume)
                    }
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "Error detecting storage directories")
        }
        return dirs.distinctBy { it.absolutePath }
    }

    private fun loadAllGenres(): Map<Long, String> {
        val now = System.currentTimeMillis()
        genreCache?.let {
            if (now - genreCacheTimeMs < GENRE_CACHE_TTL_MS) return it
        }
        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            loadGenresApi29()
        else
            loadGenresLegacy()
        genreCache = result
        genreCacheTimeMs = now
        return result
    }

    private fun loadGenresApi29(): Map<Long, String> {
        val result = mutableMapOf<Long, String>()
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.GENRE),
            "${MediaStore.Audio.Media.IS_MUSIC} != 0",
            null, null
        )?.use { c ->
            val colId    = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val colGenre = c.getColumnIndex(MediaStore.Audio.Media.GENRE)
            if (colGenre == -1) return loadGenresLegacy()
            while (c.moveToNext()) {
                val genre = c.getString(colGenre)
                if (!genre.isNullOrBlank()) result[c.getLong(colId)] = genre
            }
        }
        return result
    }

    private fun loadGenresLegacy(): Map<Long, String> {
        val result = mutableMapOf<Long, String>()
        context.contentResolver.query(
            MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Audio.Genres._ID, MediaStore.Audio.Genres.NAME),
            null, null, null
        )?.use { gc ->
            val colId   = gc.getColumnIndexOrThrow(MediaStore.Audio.Genres._ID)
            val colName = gc.getColumnIndexOrThrow(MediaStore.Audio.Genres.NAME)
            while (gc.moveToNext()) {
                val genreId   = gc.getLong(colId)
                val genreName = gc.getString(colName) ?: continue
                context.contentResolver.query(
                    MediaStore.Audio.Genres.Members.getContentUri("external", genreId),
                    arrayOf(MediaStore.Audio.Genres.Members.AUDIO_ID),
                    null, null, null
                )?.use { sc ->
                    val colAudio = sc.getColumnIndexOrThrow(MediaStore.Audio.Genres.Members.AUDIO_ID)
                    while (sc.moveToNext()) {
                        val sid = sc.getLong(colAudio)
                        if (!result.containsKey(sid)) result[sid] = genreName
                    }
                }
            }
        }
        return result
    }
}
