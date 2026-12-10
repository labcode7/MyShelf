package com.localcine.player.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        LocalVideoEntity::class,
        TmdbMovieEntity::class,
        TmdbTvShowEntity::class,
        TmdbEpisodeEntity::class,
        LocalSubtitleEntity::class,
        TraktPendingScrobbleEntity::class,
        SkipSegmentEntity::class
    ],
    version = 4,
    exportSchema = true
)
abstract class LocalCineDatabase : RoomDatabase() {
    abstract fun localVideoDao(): LocalVideoDao
    abstract fun tmdbCacheDao(): TmdbCacheDao
    abstract fun localSubtitleDao(): LocalSubtitleDao
    abstract fun traktQueueDao(): TraktQueueDao
    abstract fun skipSegmentDao(): SkipSegmentDao

    companion object {
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE local_videos ADD COLUMN folderName TEXT")
                db.execSQL("ALTER TABLE local_videos ADD COLUMN storageLocation TEXT NOT NULL DEFAULT 'On Device'")
                db.execSQL("ALTER TABLE local_videos ADD COLUMN localFramePath TEXT")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE local_videos ADD COLUMN isHiddenFromLibrary INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE local_videos ADD COLUMN manualMatchLocked INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tmdb_movies ADD COLUMN trailerYoutubeKey TEXT")
                db.execSQL("ALTER TABLE tmdb_movies ADD COLUMN trailerTitle TEXT")
                db.execSQL("ALTER TABLE tmdb_movies ADD COLUMN imdbRating TEXT")
                db.execSQL("ALTER TABLE tmdb_movies ADD COLUMN rottenTomatoesScore TEXT")
                db.execSQL("ALTER TABLE tmdb_tv_shows ADD COLUMN trailerYoutubeKey TEXT")
                db.execSQL("ALTER TABLE tmdb_tv_shows ADD COLUMN trailerTitle TEXT")
                db.execSQL("ALTER TABLE tmdb_tv_shows ADD COLUMN imdbRating TEXT")
                db.execSQL("ALTER TABLE tmdb_tv_shows ADD COLUMN rottenTomatoesScore TEXT")
            }
        }
    }
}
