package com.thingsplayer.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.thingsplayer.app.data.dao.LyricsDao
import com.thingsplayer.app.data.dao.PlaylistDao
import com.thingsplayer.app.data.dao.SearchHistoryDao
import com.thingsplayer.app.data.dao.SongDao
import com.thingsplayer.app.data.model.LyricsEntity
import com.thingsplayer.app.data.model.PlayHistory
import com.thingsplayer.app.data.model.Playlist
import com.thingsplayer.app.data.model.PlaylistEntry
import com.thingsplayer.app.data.model.SearchHistory
import com.thingsplayer.app.data.model.Song

@Database(
    entities = [
        Song::class,
        PlayHistory::class,
        LyricsEntity::class,
        Playlist::class,
        PlaylistEntry::class,
        SearchHistory::class
    ],
    version = 5,
    exportSchema = false
)
abstract class PrismDatabase : RoomDatabase() {
    abstract fun statsDao(): SongDao
    abstract fun lyricsDao(): LyricsDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun searchHistoryDao(): SearchHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: PrismDatabase? = null

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `play_history_new` (`historyId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `songId` INTEGER NOT NULL, `artistName` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `playDuration` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "INSERT INTO `play_history_new` (`historyId`, `songId`, `artistName`, `timestamp`, `playDuration`) SELECT `historyId`, `songId`, `artistName`, `timestamp`, `playDuration` FROM `play_history`"
                )
                db.execSQL("DROP TABLE `play_history`")
                db.execSQL("ALTER TABLE `play_history_new` RENAME TO `play_history`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_play_history_songId` ON `play_history` (`songId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_play_history_timestamp` ON `play_history` (`timestamp`)")
            }
        }

        fun getDatabase(context: Context): PrismDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    PrismDatabase::class.java,
                    "prism_music_db"
                )
                    .addMigrations(MIGRATION_4_5)
                    .fallbackToDestructiveMigration(dropAllTables = false)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}