package com.localcine.player.di

import com.localcine.player.data.repository.MediaLibraryRepositoryImpl
import com.localcine.player.data.repository.SettingsRepositoryImpl
import com.localcine.player.data.repository.SkipSegmentRepositoryImpl
import com.localcine.player.data.repository.SubtitleRepositoryImpl
import com.localcine.player.data.repository.TraktRepositoryImpl
import com.localcine.player.domain.repository.MediaLibraryRepository
import com.localcine.player.domain.repository.SettingsRepository
import com.localcine.player.domain.repository.SkipSegmentRepository
import com.localcine.player.domain.repository.SubtitleRepository
import com.localcine.player.domain.repository.TraktRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindMediaLibraryRepository(impl: MediaLibraryRepositoryImpl): MediaLibraryRepository

    @Binds
    @Singleton
    abstract fun bindSubtitleRepository(impl: SubtitleRepositoryImpl): SubtitleRepository

    @Binds
    @Singleton
    abstract fun bindTraktRepository(impl: TraktRepositoryImpl): TraktRepository

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: SettingsRepositoryImpl): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindSkipSegmentRepository(impl: SkipSegmentRepositoryImpl): SkipSegmentRepository
}
