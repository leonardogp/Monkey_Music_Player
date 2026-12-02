package com.lg.monkeymusicplayer.data.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "songs",
    indices = [Index(value = ["volumeName", "mediaStoreId"], unique = true)]
)
data class SongEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val albumId: Long,
    val title: String,
    val artist: String,
    val album: String,
    val genre: String,
    val folder: String,
    val path: String,
    val albumArtUri: String,
    val duration: Long = 0L,
    /**
     * ReplayGain track gain en dB, leído del tag ID3 TXXX:REPLAYGAIN_TRACK_GAIN.
     * Null si el archivo no tiene el tag. Se aplica como ajuste de volumen en ExoPlayer.
     * Rango típico: -15.0 a +15.0 dB.
     */
    val replayGain: Float? = null,
    val volumeName: String? = null,
    val mediaStoreId: Long? = null,
    val isAvailable: Boolean = true
)
