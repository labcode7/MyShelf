package com.localcine.player.di

import com.localcine.player.data.remote.skip.CustomApiSkipProvider
import com.localcine.player.data.remote.skip.GeminiAiSkipProvider
import com.localcine.player.data.remote.skip.IntroDbSkipProvider
import com.localcine.player.domain.skip.SkipSegmentProvider
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
abstract class SkipSegmentModule {

    @Binds
    @IntoSet
    abstract fun bindIntroDbSkipProvider(impl: IntroDbSkipProvider): SkipSegmentProvider

    @Binds
    @IntoSet
    abstract fun bindCustomApiSkipProvider(impl: CustomApiSkipProvider): SkipSegmentProvider

    @Binds
    @IntoSet
    abstract fun bindGeminiAiSkipProvider(impl: GeminiAiSkipProvider): SkipSegmentProvider
}
