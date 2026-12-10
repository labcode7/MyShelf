package com.localcine.player.data.repository

import com.localcine.player.data.local.db.SkipSegmentDao
import com.localcine.player.data.remote.skip.SkipSegmentManager
import com.localcine.player.data.remote.skip.SkipSegmentManager.Companion.toDomain
import com.localcine.player.domain.model.LocalVideoItem
import com.localcine.player.domain.model.SkipSegment
import com.localcine.player.domain.repository.SkipSegmentRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SkipSegmentRepositoryImpl @Inject constructor(
    private val skipSegmentDao: SkipSegmentDao,
    private val skipSegmentManager: SkipSegmentManager
) : SkipSegmentRepository {

    override fun observeSegmentsForVideo(videoId: Long): Flow<List<SkipSegment>> {
        return skipSegmentDao.observeForVideo(videoId).map { list ->
            list.map { it.toDomain() }
        }
    }

    override suspend fun resolveAndCacheSegments(
        video: LocalVideoItem,
        forceRefresh: Boolean
    ): List<SkipSegment> {
        return skipSegmentManager.resolveAndCache(video, forceRefresh)
    }

    override suspend fun clearCachedSegments(videoId: Long) {
        skipSegmentDao.deleteForVideo(videoId)
    }
}
