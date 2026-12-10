package com.localcine.player.data.remote.trakt

import com.localcine.player.data.local.db.LocalVideoDao
import com.localcine.player.data.local.db.TraktPendingScrobbleEntity
import com.localcine.player.data.local.db.TraktQueueDao
import com.localcine.player.data.local.preferences.ApiAlertMonitor
import com.localcine.player.data.local.preferences.SecureTokenStore
import com.localcine.player.data.local.preferences.SettingsDataStore
import com.localcine.player.domain.model.ApiServiceId
import com.localcine.player.domain.model.LocalVideoItem
import com.localcine.player.domain.model.MediaType
import com.localcine.player.domain.model.TraktPlaybackStatus
import com.localcine.player.domain.model.TraktScrobbleAction
import java.time.Instant
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pure policy helper evaluated during playback and tested in unit tests.
 */
object TraktScrobblePolicy {
    fun shouldMarkWatched(progressPercent: Float, thresholdPercent: Int): Boolean {
        val safeThreshold = thresholdPercent.coerceIn(50, 99).toFloat()
        return progressPercent >= safeThreshold
    }

    fun effectiveStopProgress(progressPercent: Float, thresholdPercent: Int): Float {
        return if (shouldMarkWatched(progressPercent, thresholdPercent)) {
            progressPercent.coerceAtLeast(thresholdPercent.toFloat()).coerceIn(0f, 100f)
        } else {
            progressPercent.coerceIn(0f, 100f)
        }
    }
}

/**
 * Real-time Trakt scrobbler (`start`, `pause`, `stop`) with immediate watched-threshold
 * completion logging and offline Room queue persistence.
 */
@Singleton
class TraktScrobbleManager @Inject constructor(
    private val traktApi: TraktApi,
    private val oAuthManager: TraktOAuthManager,
    private val secureTokenStore: SecureTokenStore,
    private val settingsDataStore: SettingsDataStore,
    private val traktQueueDao: TraktQueueDao,
    private val videoDao: LocalVideoDao,
    private val apiAlertMonitor: ApiAlertMonitor
) {

    suspend fun scrobble(
        video: LocalVideoItem,
        action: TraktScrobbleAction,
        rawProgressPercent: Float,
        onOfflineQueued: () -> Unit
    ): TraktPlaybackStatus {
        val settings = settingsDataStore.getCurrentSettings()
        val threshold = settings.traktCompletionThresholdPercent
        val clampedProgress = rawProgressPercent.coerceIn(0f, 100f)
        val reachedThreshold = TraktScrobblePolicy.shouldMarkWatched(clampedProgress, threshold)

        if (reachedThreshold && !video.isWatchedTrakt) {
            videoDao.setWatchedTrakt(video.id, true)
        }

        val accessToken = oAuthManager.getValidAccessToken()
        val clientId = secureTokenStore.traktClientId
        if (accessToken.isNullOrBlank() || clientId.isBlank()) {
            return TraktPlaybackStatus(
                isConnected = false,
                lastAction = action,
                markedWatched = reachedThreshold || video.isWatchedTrakt,
                queuedOffline = false,
                statusMessage = if (reachedThreshold) "Watched locally (Trakt not connected)" else "Trakt not connected"
            )
        }

        // Trakt requires either a TMDb ID or IMDb ID to scrobble cleanly
        val targetTmdbId = if (video.mediaType == MediaType.EPISODE) video.tmdbTvShowId else video.tmdbMovieId
        if (targetTmdbId == null && video.imdbId.isNullOrBlank()) {
            return TraktPlaybackStatus(
                isConnected = true,
                lastAction = action,
                markedWatched = reachedThreshold || video.isWatchedTrakt,
                queuedOffline = false,
                statusMessage = "Unmatched title (cannot scrobble to Trakt)"
            )
        }

        // If STOP or completion threshold reached, ensure STOP scrobble logs watched immediately on Trakt
        val effectiveAction = if (reachedThreshold && !video.isWatchedTrakt) {
            TraktScrobbleAction.STOP
        } else {
            action
        }
        val effectiveProgress = if (effectiveAction == TraktScrobbleAction.STOP) {
            TraktScrobblePolicy.effectiveStopProgress(clampedProgress, threshold)
        } else {
            clampedProgress
        }

        val request = buildScrobbleRequest(video, effectiveProgress)
        val authHeader = "Bearer $accessToken"

        val response = runCatching {
            when (effectiveAction) {
                TraktScrobbleAction.START -> traktApi.scrobbleStart(authHeader, clientId, body = request)
                TraktScrobbleAction.PAUSE -> traktApi.scrobblePause(authHeader, clientId, body = request)
                TraktScrobbleAction.STOP -> traktApi.scrobbleStop(authHeader, clientId, body = request)
            }
        }.getOrNull()

        if (response != null && response.isSuccessful) {
            apiAlertMonitor.clearAlert(ApiServiceId.TRAKT)
            val watchedNow = reachedThreshold && effectiveAction == TraktScrobbleAction.STOP
            return TraktPlaybackStatus(
                isConnected = true,
                lastAction = effectiveAction,
                markedWatched = watchedNow || video.isWatchedTrakt,
                queuedOffline = false,
                statusMessage = when {
                    watchedNow -> "Watched logged on Trakt (${effectiveProgress.toInt()}%)"
                    effectiveAction == TraktScrobbleAction.START -> "Scrobbling on Trakt"
                    effectiveAction == TraktScrobbleAction.PAUSE -> "Paused on Trakt"
                    else -> "Stopped on Trakt"
                }
            )
        }

        if (response != null && !response.isSuccessful) {
            apiAlertMonitor.reportHttpCode(ApiServiceId.TRAKT, response.code())
        }

        // Queue completed watches (and stops above threshold) offline in Room for replay when online
        if (reachedThreshold || effectiveAction == TraktScrobbleAction.STOP) {
            traktQueueDao.enqueue(
                TraktPendingScrobbleEntity(
                    videoId = video.id,
                    mediaType = video.mediaType.name,
                    tmdbId = targetTmdbId,
                    imdbId = video.imdbId,
                    title = video.parsed.title,
                    year = video.parsed.year,
                    seasonNumber = video.seasonNumber,
                    episodeNumber = video.episodeNumber,
                    progressPercent = effectiveProgress,
                    action = effectiveAction.wireName,
                    markWatched = reachedThreshold,
                    watchedAtIso = DateTimeFormatter.ISO_INSTANT.format(Instant.now())
                )
            )
            onOfflineQueued()
            return TraktPlaybackStatus(
                isConnected = true,
                lastAction = effectiveAction,
                markedWatched = reachedThreshold || video.isWatchedTrakt,
                queuedOffline = true,
                statusMessage = "Offline: queued Trakt sync"
            )
        }

        return TraktPlaybackStatus(
            isConnected = true,
            lastAction = effectiveAction,
            markedWatched = video.isWatchedTrakt,
            queuedOffline = false,
            statusMessage = "Trakt unreachable (playback continues locally)"
        )
    }

    suspend fun toggleWatched(video: LocalVideoItem, watched: Boolean, onOfflineQueued: () -> Unit) {
        videoDao.setWatchedTrakt(video.id, watched)
        val accessToken = oAuthManager.getValidAccessToken() ?: return
        val clientId = secureTokenStore.traktClientId.takeIf { it.isNotBlank() } ?: return
        val targetTmdbId = if (video.mediaType == MediaType.EPISODE) video.tmdbTvShowId else video.tmdbMovieId
        if (targetTmdbId == null && video.imdbId.isNullOrBlank()) return

        val nowIso = DateTimeFormatter.ISO_INSTANT.format(Instant.now())
        val syncReq = buildHistoryRequest(
            mediaType = video.mediaType,
            tmdbId = targetTmdbId,
            imdbId = video.imdbId,
            seasonNumber = video.seasonNumber,
            episodeNumber = video.episodeNumber,
            watchedAtIso = nowIso
        )

        val ok = runCatching {
            if (watched) {
                traktApi.addToHistory("Bearer $accessToken", clientId, body = syncReq).isSuccessful
            } else {
                traktApi.removeFromHistory("Bearer $accessToken", clientId, body = syncReq).isSuccessful
            }
        }.getOrDefault(false)

        if (!ok && watched) {
            traktQueueDao.enqueue(
                TraktPendingScrobbleEntity(
                    videoId = video.id,
                    mediaType = video.mediaType.name,
                    tmdbId = targetTmdbId,
                    imdbId = video.imdbId,
                    title = video.parsed.title,
                    year = video.parsed.year,
                    seasonNumber = video.seasonNumber,
                    episodeNumber = video.episodeNumber,
                    progressPercent = 100f,
                    action = TraktScrobbleAction.STOP.wireName,
                    markWatched = true,
                    watchedAtIso = nowIso
                )
            )
            onOfflineQueued()
        }
    }

    suspend fun drainPendingQueueAndRefreshWatched(): Int {
        val accessToken = oAuthManager.getValidAccessToken() ?: return 0
        val clientId = secureTokenStore.traktClientId.takeIf { it.isNotBlank() } ?: return 0
        val authHeader = "Bearer $accessToken"

        var syncedCount = 0
        val pending = traktQueueDao.getPendingItems()
        for (item in pending) {
            val type = if (item.mediaType == MediaType.EPISODE.name) MediaType.EPISODE else MediaType.MOVIE
            val success = runCatching {
                if (item.markWatched) {
                    val req = buildHistoryRequest(
                        mediaType = type,
                        tmdbId = item.tmdbId,
                        imdbId = item.imdbId,
                        seasonNumber = item.seasonNumber,
                        episodeNumber = item.episodeNumber,
                        watchedAtIso = item.watchedAtIso
                    )
                    traktApi.addToHistory(authHeader, clientId, body = req).isSuccessful
                } else {
                    val req = TraktScrobbleRequest(
                        movie = if (type == MediaType.MOVIE) TraktMovieDto(
                            title = item.title,
                            year = item.year,
                            ids = TraktIdsDto(tmdb = item.tmdbId, imdb = item.imdbId)
                        ) else null,
                        show = if (type == MediaType.EPISODE) TraktShowDto(
                            title = item.title,
                            year = item.year,
                            ids = TraktIdsDto(tmdb = item.tmdbId, imdb = item.imdbId)
                        ) else null,
                        episode = if (type == MediaType.EPISODE) TraktEpisodeDto(
                            season = item.seasonNumber ?: 1,
                            number = item.episodeNumber ?: 1
                        ) else null,
                        progress = item.progressPercent
                    )
                    traktApi.scrobbleStop(authHeader, clientId, body = req).isSuccessful
                }
            }.getOrElse { ex ->
                traktQueueDao.markFailed(item.id, ex.message ?: "Sync failed")
                false
            }

            if (success) {
                traktQueueDao.markSynced(item.id)
                syncedCount++
            }
        }

        // Also pull watched movies & episodes from Trakt to keep local library badges fresh
        runCatching {
            val watchedMovies = traktApi.getWatchedMovies(authHeader, clientId)
            watchedMovies.forEach { entry ->
                entry.movie.ids.tmdb?.let { tmdbId ->
                    videoDao.markMovieWatchedByTmdbId(tmdbId)
                }
            }
            val watchedShows = traktApi.getWatchedShows(authHeader, clientId)
            watchedShows.forEach { entry ->
                val showTmdbId = entry.show.ids.tmdb ?: return@forEach
                entry.seasons.forEach { season ->
                    season.episodes.forEach { ep ->
                        videoDao.markEpisodeWatchedByTmdb(showTmdbId, season.number, ep.number)
                    }
                }
            }
        }

        traktQueueDao.pruneSynced(System.currentTimeMillis() - 7L * 24L * 3600L * 1000L)
        return syncedCount
    }

    private fun buildScrobbleRequest(video: LocalVideoItem, progressPercent: Float): TraktScrobbleRequest {
        return if (video.mediaType == MediaType.EPISODE) {
            TraktScrobbleRequest(
                show = TraktShowDto(
                    title = video.parsed.title,
                    year = video.parsed.year,
                    ids = TraktIdsDto(tmdb = video.tmdbTvShowId, imdb = video.imdbId)
                ),
                episode = TraktEpisodeDto(
                    season = video.seasonNumber ?: 1,
                    number = video.episodeNumber ?: 1
                ),
                progress = progressPercent
            )
        } else {
            TraktScrobbleRequest(
                movie = TraktMovieDto(
                    title = video.parsed.title,
                    year = video.parsed.year,
                    ids = TraktIdsDto(tmdb = video.tmdbMovieId, imdb = video.imdbId)
                ),
                progress = progressPercent
            )
        }
    }

    private fun buildHistoryRequest(
        mediaType: MediaType,
        tmdbId: Long?,
        imdbId: String?,
        seasonNumber: Int?,
        episodeNumber: Int?,
        watchedAtIso: String
    ): TraktHistorySyncRequest {
        val ids = TraktIdsDto(tmdb = tmdbId, imdb = imdbId)
        return if (mediaType == MediaType.EPISODE) {
            TraktHistorySyncRequest(
                shows = listOf(
                    TraktHistoryShowDto(
                        ids = ids,
                        seasons = listOf(
                            TraktHistorySeasonDto(
                                number = seasonNumber ?: 1,
                                episodes = listOf(
                                    TraktHistoryEpisodeDto(
                                        number = episodeNumber ?: 1,
                                        watchedAt = watchedAtIso
                                    )
                                )
                            )
                        )
                    )
                )
            )
        } else {
            TraktHistorySyncRequest(
                movies = listOf(
                    TraktHistoryMovieDto(
                        watchedAt = watchedAtIso,
                        ids = ids
                    )
                )
            )
        }
    }
}
