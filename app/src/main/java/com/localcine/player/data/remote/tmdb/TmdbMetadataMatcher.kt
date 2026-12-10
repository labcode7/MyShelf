package com.localcine.player.data.remote.tmdb

import com.localcine.player.data.local.preferences.ApiAlertMonitor
import com.localcine.player.domain.model.ApiServiceId
import com.localcine.player.domain.model.MediaType
import com.localcine.player.domain.model.ParsedFilename
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.min

sealed interface TmdbMatchOutcome {
    data class MovieMatch(val details: TmdbMovieDetailsDto) : TmdbMatchOutcome
    data class EpisodeMatch(
        val show: TmdbTvDetailsDto,
        val seasonNumber: Int,
        val episodeNumber: Int,
        val episode: TmdbEpisodeDetailsDto?
    ) : TmdbMatchOutcome
    data object Unmatched : TmdbMatchOutcome
}

/**
 * Matches parsed local video filenames against TMDb with year-relaxed fallback,
 * candidate similarity scoring, and cross-type fallback when ambiguous.
 */
@Singleton
class TmdbMetadataMatcher @Inject constructor(
    private val tmdbApi: TmdbApi,
    private val apiAlertMonitor: ApiAlertMonitor
) {

    private suspend inline fun <T> callTmdb(block: () -> T): T? {
        return runCatching { block() }
            .onSuccess { apiAlertMonitor.clearAlert(ApiServiceId.TMDB) }
            .onFailure { ex ->
                apiAlertMonitor.reportFailure(
                    service = ApiServiceId.TMDB,
                    throwable = ex,
                    fallbackMessage = "TMDb API key expired or rate-limited."
                )
            }
            .getOrNull()
    }

    suspend fun match(parsed: ParsedFilename, apiKey: String): TmdbMatchOutcome {
        if (apiKey.isBlank() || parsed.title.isBlank()) return TmdbMatchOutcome.Unmatched

        return if (parsed.mediaType == MediaType.EPISODE && parsed.season != null && parsed.episode != null) {
            matchEpisode(parsed, apiKey)
        } else {
            matchMovieWithTvFallback(parsed, apiKey)
        }
    }

    private suspend fun matchEpisode(parsed: ParsedFilename, apiKey: String): TmdbMatchOutcome {
        val season = parsed.season ?: 1
        val episode = parsed.episode ?: 1

        val candidates = mutableListOf<TmdbTvSummaryDto>()
        if (parsed.year != null) {
            callTmdb {
                tmdbApi.searchTvShows(apiKey, parsed.title, firstAirDateYear = parsed.year).results
            }?.let { candidates.addAll(it) }
        }
        if (candidates.isEmpty()) {
            callTmdb {
                tmdbApi.searchTvShows(apiKey, parsed.title, firstAirDateYear = null).results
            }?.let { candidates.addAll(it) }
        }

        val best = selectBestTvCandidate(parsed.title, parsed.year, candidates)
            ?: return TmdbMatchOutcome.Unmatched

        val showDetails = callTmdb {
            tmdbApi.getTvDetails(best.id, apiKey)
        } ?: return TmdbMatchOutcome.Unmatched

        val episodeDetails = callTmdb {
            tmdbApi.getEpisodeDetails(best.id, season, episode, apiKey)
        }

        return TmdbMatchOutcome.EpisodeMatch(
            show = showDetails,
            seasonNumber = season,
            episodeNumber = episode,
            episode = episodeDetails
        )
    }

    private suspend fun matchMovieWithTvFallback(parsed: ParsedFilename, apiKey: String): TmdbMatchOutcome {
        val movieCandidates = mutableListOf<TmdbMovieSummaryDto>()
        if (parsed.year != null) {
            callTmdb {
                tmdbApi.searchMovies(apiKey, parsed.title, year = parsed.year).results
            }?.let { movieCandidates.addAll(it) }
        }
        if (movieCandidates.isEmpty()) {
            callTmdb {
                tmdbApi.searchMovies(apiKey, parsed.title, year = null).results
            }?.let { movieCandidates.addAll(it) }
        }

        val bestMovie = selectBestMovieCandidate(parsed.title, parsed.year, movieCandidates)
        if (bestMovie != null) {
            val details = callTmdb { tmdbApi.getMovieDetails(bestMovie.id, apiKey) }
            if (details != null) return TmdbMatchOutcome.MovieMatch(details)
        }

        // Cross-type fallback if movie search yielded nothing (e.g., pilot episode without S01E01 tag)
        val tvCandidates = callTmdb {
            tmdbApi.searchTvShows(apiKey, parsed.title, firstAirDateYear = parsed.year).results
        }.orEmpty()
        val bestTv = selectBestTvCandidate(parsed.title, parsed.year, tvCandidates)
        if (bestTv != null) {
            val showDetails = callTmdb { tmdbApi.getTvDetails(bestTv.id, apiKey) }
            if (showDetails != null) {
                return TmdbMatchOutcome.EpisodeMatch(
                    show = showDetails,
                    seasonNumber = 1,
                    episodeNumber = 1,
                    episode = callTmdb { tmdbApi.getEpisodeDetails(bestTv.id, 1, 1, apiKey) }
                )
            }
        }
        return TmdbMatchOutcome.Unmatched
    }

    companion object {
        fun selectBestMovieCandidate(
            queryTitle: String,
            queryYear: Int?,
            candidates: List<TmdbMovieSummaryDto>
        ): TmdbMovieSummaryDto? {
            if (candidates.isEmpty()) return null
            return candidates.maxByOrNull { c ->
                val titleScore = maxOf(
                    similarity(queryTitle, c.title),
                    similarity(queryTitle, c.originalTitle)
                )
                val releaseYear = c.releaseDate?.take(4)?.toIntOrNull()
                val yearBonus = yearMatchBonus(queryYear, releaseYear)
                val popularityBonus = min(c.popularity / 200.0, 0.15)
                titleScore + yearBonus + popularityBonus
            }
        }

        fun selectBestTvCandidate(
            queryTitle: String,
            queryYear: Int?,
            candidates: List<TmdbTvSummaryDto>
        ): TmdbTvSummaryDto? {
            if (candidates.isEmpty()) return null
            return candidates.maxByOrNull { c ->
                val titleScore = maxOf(
                    similarity(queryTitle, c.name),
                    similarity(queryTitle, c.originalName)
                )
                val airYear = c.firstAirDate?.take(4)?.toIntOrNull()
                val yearBonus = yearMatchBonus(queryYear, airYear)
                val popularityBonus = min(c.popularity / 200.0, 0.15)
                titleScore + yearBonus + popularityBonus
            }
        }

        private fun yearMatchBonus(queryYear: Int?, candidateYear: Int?): Double {
            if (queryYear == null || candidateYear == null) return 0.0
            val diff = abs(queryYear - candidateYear)
            return when {
                diff == 0 -> 0.45
                diff == 1 -> 0.20
                diff <= 2 -> 0.05
                else -> -0.30
            }
        }

        internal fun similarity(a: String, b: String): Double {
            val normA = normalize(a)
            val normB = normalize(b)
            if (normA.isEmpty() || normB.isEmpty()) return 0.0
            if (normA == normB) return 1.0
            val dist = levenshtein(normA, normB)
            val maxLen = maxOf(normA.length, normB.length)
            return 1.0 - (dist.toDouble() / maxLen.toDouble())
        }

        private fun normalize(input: String): String {
            return input.lowercase()
                .replace(Regex("""[^a-z0-9\u0600-\u06FF\s]"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
        }

        private fun levenshtein(a: String, b: String): Int {
            val dp = IntArray(b.length + 1) { it }
            for (i in 1..a.length) {
                var prev = dp[0]
                dp[0] = i
                for (j in 1..b.length) {
                    val temp = dp[j]
                    val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                    dp[j] = minOf(dp[j] + 1, dp[j - 1] + 1, prev + cost)
                    prev = temp
                }
            }
            return dp[b.length]
        }
    }
}
