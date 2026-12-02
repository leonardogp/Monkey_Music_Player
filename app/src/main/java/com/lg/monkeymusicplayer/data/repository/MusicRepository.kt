package com.lg.monkeymusicplayer.data.repository

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.provider.MediaStore
import com.lg.monkeymusicplayer.R
import com.lg.monkeymusicplayer.core.lyrics.LrcLibService
import com.lg.monkeymusicplayer.core.result.Result
import timber.log.Timber
import com.lg.monkeymusicplayer.core.scanner.MusicScanner
import com.lg.monkeymusicplayer.core.worker.ReplayGainWorker
import com.lg.monkeymusicplayer.data.database.EqPresetEntity
import com.lg.monkeymusicplayer.data.database.FavoriteEntity
import com.lg.monkeymusicplayer.data.database.HistoryEntity
import com.lg.monkeymusicplayer.data.database.MusicDao
import com.lg.monkeymusicplayer.data.database.PlaylistEntity
import com.lg.monkeymusicplayer.data.database.PlaylistSongCrossRef
import com.lg.monkeymusicplayer.data.database.PlaylistWithCount
import com.lg.monkeymusicplayer.data.database.SongEntity
import com.lg.monkeymusicplayer.data.model.Song
import com.mpatric.mp3agic.ID3v24Tag
import com.mpatric.mp3agic.Mp3File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

class MusicRepository(
    private val context: Context,
    private val musicDao: MusicDao,
    private val excludedFolders: ExcludedFoldersRepository
) {

    private val scanner = MusicScanner(context)

    val allSongsFlow: Flow<List<Song>> = musicDao.getAllSongsFlow().map { entities ->
        entities.map { it.toDomainModel() }
    }

    val favorites: Flow<List<Long>> = musicDao.getFavorites()
    val history: Flow<List<HistoryEntity>> = musicDao.getHistory()
    val playlists: Flow<List<PlaylistEntity>> = musicDao.getPlaylists()
    val playlistsWithCount: Flow<List<PlaylistWithCount>> = musicDao.getPlaylistsWithCount()

    suspend fun getSongs(): List<Song> = withContext(Dispatchers.IO) {
        musicDao.getAllSongs().map { it.toDomainModel() }
    }

    suspend fun refreshMusicDatabase(
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ) = withContext(Dispatchers.IO) {
        val allScannedIds = mutableSetOf<Long>()
        try {
            val existingIds = musicDao.getAllIds().toSet()
            val currentExcludedPaths = excludedFolders.excludedFolders.value

            val scanResult = scanner.scan(
                excludedPaths = currentExcludedPaths,
                existingIds   = existingIds,
                onProgress    = onProgress,
                onSongsFound  = { songsBatch ->
                    val newSongs = mutableListOf<SongEntity>()
                    val oldSongs = mutableListOf<SongEntity>()

                    for (song in songsBatch) {
                        val existing = if (song.volumeName != null && song.mediaStoreId != null) {
                            musicDao.findByOrigin(song.volumeName, song.mediaStoreId)
                        } else null

                        val match = existing ?: musicDao.findByPath(song.path)

                        if (match != null) {
                            val entity = song.copy(id = match.id).toEntity().copy(isAvailable = true)
                            oldSongs.add(entity)
                            allScannedIds.add(match.id)
                        } else {
                            val entity = song.copy(id = 0L).toEntity().copy(isAvailable = true)
                            newSongs.add(entity)
                        }
                    }

                    if (newSongs.isNotEmpty()) {
                        val insertedIds = musicDao.insertSongs(newSongs)
                        insertedIds.filter { it > 0L }.forEach { allScannedIds.add(it) }
                    }
                    if (oldSongs.isNotEmpty()) {
                        musicDao.updateSongMetadataBatch(oldSongs)
                    }
                }
            )

            // Reconciliación de disponibilidad (Soft delete / Exclusiones) sin borrar datos de usuario
            val storedSongs = musicDao.getAllSongsIncludingUnavailable()
            val successfullyScannedVolumes = scanResult.successfullyScannedVolumes
            val scannedOrigins = scanResult.scannedOriginKeys

            val normalizedScannedVolumes: Set<String> = successfullyScannedVolumes.map { normalizeVolume(it) }.toSet()
            val normalizedScannedOrigins: Set<Pair<String, Long>> = scannedOrigins.map { Pair(normalizeVolume(it.first), it.second) }.toSet()

            for (song in storedSongs) {
                val songVolume = song.volumeName
                val songMediaStoreId = song.mediaStoreId
                val normSongVolume = normalizeVolume(songVolume)

                if (songVolume != null && normalizedScannedVolumes.contains(normSongVolume)) {
                    val wasFoundInMediaStore = songMediaStoreId != null && 
                        normalizedScannedOrigins.any { origin -> origin.first == normSongVolume && origin.second == songMediaStoreId }
                    val isExcluded = scanner.isPathExcluded(song.path, currentExcludedPaths)

                    val shouldBeAvailable = wasFoundInMediaStore && !isExcluded

                    if (song.isAvailable != shouldBeAvailable) {
                        musicDao.updateSongAvailability(song.id, shouldBeAvailable)
                    }
                } else if (songVolume == null) {
                    val isExcluded = scanner.isPathExcluded(song.path, currentExcludedPaths)
                    val foundByPath = scanResult.songs.any { it.path == song.path }
                    val shouldBeAvailable = foundByPath && !isExcluded
                    if (song.isAvailable != shouldBeAvailable) {
                        musicDao.updateSongAvailability(song.id, shouldBeAvailable)
                    }
                }
                // Si el volumen no fue escaneado con éxito (error, no montado, sin permisos),
                // no modificamos isAvailable para evitar falsos positivos.
            }
        } catch (e: Exception) {
            Timber.e(e, "refreshMusicDatabase failed after scanning ${allScannedIds.size} songs")
        } finally {
            scanner.invalidateGenreCache()
            ReplayGainWorker.schedule(context)
        }
    }

    suspend fun toggleFavorite(songId: Long, isFavorite: Boolean) {
        if (isFavorite) {
            musicDao.insertFavorite(FavoriteEntity(songId))
        } else {
            musicDao.deleteFavorite(FavoriteEntity(songId))
        }
    }

    suspend fun addToHistory(songId: Long) {
        musicDao.addToHistory(
            HistoryEntity(songId = songId, timestamp = System.currentTimeMillis())
        )
        musicDao.trimHistory()
    }

    suspend fun createPlaylist(name: String) {
        musicDao.createPlaylist(PlaylistEntity(name = name))
    }

    suspend fun deletePlaylist(playlist: PlaylistEntity) = withContext(Dispatchers.IO) {
        musicDao.deleteSongsFromPlaylist(playlist.id)
        musicDao.deletePlaylist(playlist)
    }

    suspend fun addSongToPlaylist(playlistId: Long, songId: Long) {
        musicDao.addSongToPlaylist(PlaylistSongCrossRef(playlistId, songId))
    }

    suspend fun addSongsToPlaylist(playlistId: Long, songs: List<Song>) =
        withContext(Dispatchers.IO) {
            val crossRefs = songs.map { PlaylistSongCrossRef(playlistId, it.id) }
            musicDao.addSongsToPlaylist(crossRefs)
        }

    suspend fun removeSongFromPlaylist(playlistId: Long, songId: Long) {
        musicDao.removeSongFromPlaylist(PlaylistSongCrossRef(playlistId, songId))
    }

    suspend fun getSongsInPlaylist(playlistId: Long): List<Song> = withContext(Dispatchers.IO) {
        val songIds = musicDao.getSongsInPlaylist(playlistId)
        if (songIds.isEmpty()) return@withContext emptyList()
        musicDao.getSongsByIds(songIds).map { it.toDomainModel() }
    }

    suspend fun updateSongTags(
        song: Song,
        newTitle: String,
        newArtist: String,
        newAlbum: String,
        newGenre: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val filePath = getFilePathFromId(song.id)
                ?: return@withContext Result.Error(context.getString(R.string.no_items))

            val originalFile = File(filePath)
            if (!originalFile.exists()) {
                return@withContext Result.Error(context.getString(R.string.no_items))
            }

            val tempFile = File(context.cacheDir, "tag_edit_${System.currentTimeMillis()}.mp3")
            val editedFile = File(context.cacheDir, "tag_edit_${System.currentTimeMillis()}_out.mp3")

            try {
                originalFile.copyTo(tempFile, overwrite = true)
                val mp3File = Mp3File(tempFile.absolutePath)

                val existingTag: com.mpatric.mp3agic.ID3v2? =
                    if (mp3File.hasId3v2Tag()) mp3File.id3v2Tag else null

                val tag = ID3v24Tag()
                existingTag?.albumImage?.let { art ->
                    tag.setAlbumImage(art, existingTag.albumImageMimeType ?: "image/jpeg")
                }
                existingTag?.track?.let { tag.track = it }
                existingTag?.year?.let { tag.year = it }

                tag.title = newTitle
                tag.artist = newArtist
                tag.album = newAlbum
                tag.genreDescription = newGenre

                mp3File.id3v2Tag = tag
                mp3File.save(editedFile.absolutePath)
                editedFile.copyTo(originalFile, overwrite = true)

            } catch (e: Exception) {
                Timber.e(e, "Error writing ID3 tags to file")
            } finally {
                tempFile.delete()
                editedFile.delete()
            }

            if (song.mediaStoreId != null && song.mediaStoreId > 0L) {
                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.TITLE, newTitle)
                    put(MediaStore.Audio.Media.ARTIST, newArtist)
                    put(MediaStore.Audio.Media.ALBUM, newAlbum)
                }
                context.contentResolver.update(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    values,
                    "${MediaStore.Audio.Media._ID} = ?",
                    arrayOf(song.mediaStoreId.toString())
                )
            }

            suspendCoroutine { continuation ->
                MediaScannerConnection.scanFile(
                    context, arrayOf(originalFile.absolutePath), null
                ) { _, _ -> continuation.resume(Unit) }
            }

            musicDao.updateSongTags(song.id, newTitle, newArtist, newAlbum, newGenre)
            scanner.invalidateGenreCache()

            Result.Success(Unit)

        } catch (e: Exception) {
            Timber.e(e, "updateSongTags failed")
            Result.Error(context.getString(R.string.tags_save_error, e.message ?: context.getString(R.string.error_unknown)))
        }
    }

    internal fun getFilePathFromId(songId: Long): String? {
        val songEntity = runCatching {
            kotlinx.coroutines.runBlocking { musicDao.getSongById(songId) }
        }.getOrNull() ?: return null

        if (songEntity.path.startsWith("/")) return songEntity.path

        val uri = Uri.parse(songEntity.path)
        val projection = arrayOf(MediaStore.Audio.Media.DATA)
        return try {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val col = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                    if (col != -1) cursor.getString(col) else null
                } else null
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun SongEntity.toDomainModel() = Song(
        id = id,
        albumId = albumId,
        title = title,
        artist = artist,
        album = album,
        genre = genre,
        folder = folder,
        path = path,
        albumArtUri = albumArtUri,
        duration = duration,
        replayGain = replayGain,
        volumeName = volumeName,
        mediaStoreId = mediaStoreId
    )

    private fun Song.toEntity() = SongEntity(
        id = id,
        albumId = albumId,
        title = title,
        artist = artist,
        album = album,
        genre = genre,
        folder = folder,
        path = path,
        albumArtUri = albumArtUri,
        duration = duration,
        replayGain = replayGain,
        volumeName = volumeName,
        mediaStoreId = mediaStoreId,
        isAvailable = true
    )

    private fun normalizeVolume(vol: String?): String {
        if (vol.isNullOrBlank() || vol == "external" || vol == "external_primary") {
            return "external_primary"
        }
        return vol
    }

    // ── EQ Presets ──────────────────────────────────────────────────────────────

    val eqPresets: Flow<List<EqPresetEntity>> = musicDao.getEqPresets()

    suspend fun saveEqPreset(name: String, levels: List<Float>) = withContext(Dispatchers.IO) {
        musicDao.insertEqPreset(EqPresetEntity.fromLevels(name.trim(), levels))
    }

    suspend fun deleteEqPreset(preset: EqPresetEntity) = withContext(Dispatchers.IO) {
        musicDao.deleteEqPreset(preset)
    }

    // ── Letras online (LRCLib) ───────────────────────────────────────────────────

    suspend fun fetchLyrics(song: Song): String? = withContext(Dispatchers.IO) {
        val realPath = getFilePathFromId(song.id)
        if (realPath != null) {
            val lrcFile = File(realPath.replaceAfterLast(".", "lrc", "$realPath.lrc"))
            if (lrcFile.exists()) {
                Timber.d("Lyrics: found local .lrc for '${song.title}'")
                return@withContext lrcFile.readText()
            }
        }

        Timber.d("Lyrics: fetching online for '${song.title}' by '${song.artist}'")
        LrcLibService.fetchLyrics(title = song.title, artist = song.artist)
    }
}
