package com.localcine.player.di

import com.localcine.player.data.remote.subtitle.OpenSubtitlesProvider
import com.localcine.player.data.remote.subtitle.PodnapisiProvider
import com.localcine.player.data.remote.subtitle.SubDlProvider
import com.localcine.player.data.remote.subtitle.YifySubtitlesProvider
import com.localcine.player.domain.subtitle.SubtitleProvider
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
abstract class SubtitleModule {

    @Binds
    @IntoSet
    abstract fun bindOpenSubtitlesProvider(impl: OpenSubtitlesProvider): SubtitleProvider

    @Binds
    @IntoSet
    abstract fun bindSubDlProvider(impl: SubDlProvider): SubtitleProvider

    @Binds
    @IntoSet
    abstract fun bindPodnapisiProvider(impl: PodnapisiProvider): SubtitleProvider

    @Binds
    @IntoSet
    abstract fun bindYifyProvider(impl: YifySubtitlesProvider): SubtitleProvider
}
