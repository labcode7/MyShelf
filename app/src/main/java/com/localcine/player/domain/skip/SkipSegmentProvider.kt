package com.localcine.player.domain.skip

import com.localcine.player.domain.model.SkipProviderSource
import com.localcine.player.domain.model.SkipSegment
import com.localcine.player.domain.model.SkipSegmentQuery

/**
 * Pluggable segment/chapter provider interface.
 * Supports community timestamp APIs (keyed by TMDb/IMDb/season/episode), custom endpoints,
 * or AI/model-backed audio detectors via Hilt @IntoSet.
 */
interface SkipSegmentProvider {
    val source: SkipProviderSource
    val displayName: String
    val isAiFallback: Boolean

    suspend fun isConfigured(): Boolean

    suspend fun fetchSegments(query: SkipSegmentQuery): List<SkipSegment>
}
