package com.localcine.player.data.remote.skip

import com.localcine.player.data.local.db.SkipSegmentDao
import com.localcine.player.data.local.db.SkipSegmentEntity
import com.localcine.player.data.local.preferences.SettingsDataStore
import com.localcine.player.domain.model.LocalVideoItem
import com.localcine.player.domain.model.MediaType
import com.localcine.player.domain.model.SkipProviderSource
import com.localcine.player.domain.model.SkipSegment
import com.localcine.player.domain.model.SkipSegmentQuery
import com.localcine.player.domain.model.SkipSegmentType
import com.localcine.player.domain.skip.SkipSegmentMatcher
import com.localcine.player.domain.skip.SkipSegmentProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Local-first segment coordinator:
 * 1) Checks Room cache by `videoId`, then by TMDb ID + season/episode (instant offline replay).
 * 2) On miss, queries enabled non-AI providers (preferred provider first).
 * 3) Falls back to enabled AI provider (e.g. Gemini) only when community/custom providers return nothing.
 */
@Singleton
class SkipSegmentManager @Inject constructor(
    private val providers: Set<@JvmSuppressWildcards SkipSegmentProvider>,
    private val skipSegmentDao: SkipSegmentDao,
    private val settingsDataStore: SettingsDataStore
) {

    suspend fun resolveAndCache(
        video: LocalVideoItem,
        forceRefresh: Boolean = false
    ): List<SkipSegment> = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            val cachedByVideo = skipSegmentDao.getForVideo(video.id)
            if (cachedByVideo.isNotEmpty()) {
                return@withContext cachedByVideo.map { it.toDomain() }
            }

            val tmdbKey = if (video.mediaType == MediaType.EPISODE) video.tmdbTvShowId else video.tmdbMovieId
            if (tmdbKey != null) {
                val cachedByTmdb = skipSegmentDao.getByTmdbKey(
                    tmdbId = tmdbKey,
                    seasonNumber = if (video.mediaType == MediaType.EPISODE) video.seasonNumber else null,
                    episodeNumber = if (video.mediaType == MediaType.EPISODE) video.episodeNumber else null
                )
                if (cachedByTmdb.isNotEmpty()) {
                    val rebound = cachedByTmdb.map { it.copy(id = 0L, videoId = video.id) }
                    skipSegmentDao.insertAll(rebound)
                    return@withContext skipSegmentDao.getForVideo(video.id).map { it.toDomain() }
                }
            }
        }

        val settings = settingsDataStore.getCurrentSettings()
        val enabled = providers
            .filter { it.source in settings.enabledSkipProviders && it.isConfigured() }
            .sortedBy { if (it.source == settings.preferredSkipProvider) 0 else 1 }

        if (enabled.isEmpty()) return@withContext emptyList()

        val tmdbId = if (video.mediaType == MediaType.EPISODE) video.tmdbTvShowId else video.tmdbMovieId
        val query = SkipSegmentQuery(
            videoId = video.id,
            videoUri = video.uri,
            mediaType = video.mediaType,
            title = video.parsed.title,
            tmdbId = tmdbId,
            imdbId = video.imdbId,
            seasonNumber = video.seasonNumber,
            episodeNumber = video.episodeNumber,
            durationMs = video.durationMs
        )

        val nonAiProviders = enabled.filterNot { it.isAiFallback }
        val aiProviders = enabled.filter { it.isAiFallback }

        var fetched: List<SkipSegment> = emptyList()
        for (provider in nonAiProviders) {
            val res = runCatching { provider.fetchSegments(query) }.getOrDefault(emptyList())
            val normalized = SkipSegmentMatcher.validateAndNormalizeSegments(res, video.durationMs)
            if (normalized.isNotEmpty()) {
                fetched = normalized
                break
            }
        }

        if (fetched.isEmpty()) {
            for (provider in aiProviders) {
                val res = runCatching { provider.fetchSegments(query) }.getOrDefault(emptyList())
                val normalized = SkipSegmentMatcher.validateAndNormalizeSegments(res, video.durationMs)
                if (normalized.isNotEmpty()) {
                    fetched = normalized
                    break
                }
            }
        }

        if (fetched.isNotEmpty()) {
            skipSegmentDao.deleteForVideo(video.id)
            skipSegmentDao.insertAll(fetched.map { it.toEntity(video) })
            return@withContext skipSegmentDao.getForVideo(video.id).map { it.toDomain() }
        }
        emptyList()
    }

    private fun SkipSegment.toEntity(video: LocalVideoItem): SkipSegmentEntity {
        val tmdbKey = if (video.mediaType == MediaType.EPISODE) video.tmdbTvShowId else video.tmdbMovieId
        return SkipSegmentEntity(
            videoId = video.id,
            tmdbId = tmdbId ?: tmdbKey,
            seasonNumber = seasonNumber ?: if (video.mediaType == MediaType.EPISODE) video.seasonNumber else null,
            episodeNumber = episodeNumber ?: if (video.mediaType == MediaType.EPISODE) video.episodeNumber else null,
            type = type.name,
            startMs = startMs,
            endMs = endMs,
            source = source.id,
            confidence = confidence
        )
    }

    companion object {
        fun SkipSegmentEntity.toDomain(): SkipSegment {
            val segType = SkipSegmentType.entries.firstOrNull { it.name == type } ?: SkipSegmentType.INTRO
            val src = SkipProviderSource.entries.firstOrNull { it.id == source } ?: SkipProviderSource.INTRODB
            return SkipSegment(
                id = id,
                videoId = videoId,
                tmdbId = tmdbId,
                seasonNumber = seasonNumber,
                episodeNumber = episodeNumber,
                type = segType,
                startMs = startMs,
                endMs = endMs,
                source = src,
                confidence = confidence
            )
        }
    }
}
