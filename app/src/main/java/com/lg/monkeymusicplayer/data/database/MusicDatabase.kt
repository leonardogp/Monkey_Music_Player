package com.lg.monkeymusicplayer.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        SongEntity::class,
        FavoriteEntity::class,
        PlaylistEntity::class,
        PlaylistSongCrossRef::class,
        HistoryEntity::class,
        EqPresetEntity::class,
        SongStatEntity::class
    ],
    version = 8,
    exportSchema = true
)
abstract class MusicDatabase : RoomDatabase() {
    abstract fun musicDao(): MusicDao
    abstract fun songStatDao(): SongStatDao

    companion object {
        @Volatile
        private var INSTANCE: MusicDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE songs ADD COLUMN genre TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS history (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        songId INTEGER NOT NULL,
                        timestamp INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS playlist_songs (
                        playlistId INTEGER NOT NULL,
                        songId INTEGER NOT NULL,
                        PRIMARY KEY(playlistId, songId)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS eq_presets (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        bandLevels TEXT NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS song_stats (
                        songId INTEGER PRIMARY KEY NOT NULL,
                        playCount INTEGER NOT NULL DEFAULT 0,
                        skipCount INTEGER NOT NULL DEFAULT 0,
                        completeCount INTEGER NOT NULL DEFAULT 0,
                        totalPlayTimeMs INTEGER NOT NULL DEFAULT 0,
                        lastPlayedAt INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE songs ADD COLUMN replayGain REAL")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE songs ADD COLUMN duration INTEGER NOT NULL DEFAULT 0")
            }
        }

        // v6 → v7: columnas volumeName y mediaStoreId + índice único compuesto
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE songs ADD COLUMN volumeName TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE songs ADD COLUMN mediaStoreId INTEGER DEFAULT NULL")

                // Parsear URIs/rutas existentes para poblar volumeName y mediaStoreId
                db.execSQL(
                    """
                    UPDATE songs 
                    SET volumeName = CASE 
                            WHEN path LIKE 'content://media/%/audio/media/%' THEN 
                                SUBSTR(path, 17, INSTR(SUBSTR(path, 17), '/audio/media/') - 1)
                            WHEN path LIKE '/storage/emulated/%' THEN 'external_primary'
                            ELSE NULL 
                        END,
                        mediaStoreId = CASE 
                            WHEN path LIKE 'content://media/%/audio/media/%' THEN 
                                CAST(SUBSTR(path, INSTR(path, '/audio/media/') + 13) AS INTEGER)
                            ELSE NULL 
                        END
                    """.trimIndent()
                )

                // Crear índice único compuesto sobre (volumeName, mediaStoreId)
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_songs_volumeName_mediaStoreId` ON `songs` (`volumeName`, `mediaStoreId`)")
            }
        }

        // v7 → v8: columna isAvailable para borrado lógico
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE songs ADD COLUMN isAvailable INTEGER NOT NULL DEFAULT 1")
            }
        }

        fun getDatabase(context: Context): MusicDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    MusicDatabase::class.java,
                    "music_database"
                )
                    .addMigrations(
                        MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4,
                        MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7,
                        MIGRATION_7_8
                    )
                    .apply {
                        if (com.lg.monkeymusicplayer.BuildConfig.DEBUG) {
                            fallbackToDestructiveMigration()
                        }
                    }
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
