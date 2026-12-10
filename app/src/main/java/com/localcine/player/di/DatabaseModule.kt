package com.localcine.player.di

import android.content.Context
import androidx.room.Room
import com.localcine.player.data.local.db.LocalCineDatabase
import com.localcine.player.data.local.db.LocalSubtitleDao
import com.localcine.player.data.local.db.LocalVideoDao
import com.localcine.player.data.local.db.SkipSegmentDao
import com.localcine.player.data.local.db.TmdbCacheDao
import com.localcine.player.data.local.db.TraktQueueDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): LocalCineDatabase {
        return Room.databaseBuilder(
            context,
            LocalCineDatabase::class.java,
            "localcine.db"
        )
            .addMigrations(LocalCineDatabase.MIGRATION_2_3, LocalCineDatabase.MIGRATION_3_4)
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()
    }

    @Provides
    fun provideLocalVideoDao(db: LocalCineDatabase): LocalVideoDao = db.localVideoDao()

    @Provides
    fun provideTmdbCacheDao(db: LocalCineDatabase): TmdbCacheDao = db.tmdbCacheDao()

    @Provides
    fun provideLocalSubtitleDao(db: LocalCineDatabase): LocalSubtitleDao = db.localSubtitleDao()

    @Provides
    fun provideTraktQueueDao(db: LocalCineDatabase): TraktQueueDao = db.traktQueueDao()

    @Provides
    fun provideSkipSegmentDao(db: LocalCineDatabase): SkipSegmentDao = db.skipSegmentDao()
}
