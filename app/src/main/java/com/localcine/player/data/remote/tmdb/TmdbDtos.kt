package com.localcine.player.data.remote.tmdb

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class TmdbSearchMovieResponse(
    val results: List<TmdbMovieSummaryDto> = emptyList()
)

@Serializable
data class TmdbMovieSummaryDto(
    val id: Long,
    val title: String = "",
    @SerialName("original_title") val originalTitle: String = "",
    val overview: String = "",
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    @SerialName("vote_average") val voteAverage: Double = 0.0,
    val popularity: Double = 0.0
)

@Serializable
data class TmdbMovieDetailsDto(
    val id: Long,
    val title: String = "",
    val overview: String = "",
    @SerialName("release_date") val releaseDate: String? = null,
    val runtime: Int? = null,
    @SerialName("vote_average") val voteAverage: Double = 0.0,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    val genres: List<TmdbGenreDto> = emptyList(),
    val credits: TmdbCreditsDto? = null,
    @SerialName("external_ids") val externalIds: TmdbExternalIdsDto? = null,
    val videos: TmdbVideosResponseDto? = null
)

@Serializable
data class TmdbSearchTvResponse(
    val results: List<TmdbTvSummaryDto> = emptyList()
)

@Serializable
data class TmdbTvSummaryDto(
    val id: Long,
    val name: String = "",
    @SerialName("original_name") val originalName: String = "",
    val overview: String = "",
    @SerialName("first_air_date") val firstAirDate: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    @SerialName("vote_average") val voteAverage: Double = 0.0,
    val popularity: Double = 0.0
)

@Serializable
data class TmdbTvDetailsDto(
    val id: Long,
    val name: String = "",
    val overview: String = "",
    @SerialName("first_air_date") val firstAirDate: String? = null,
    @SerialName("vote_average") val voteAverage: Double = 0.0,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    val genres: List<TmdbGenreDto> = emptyList(),
    val credits: TmdbCreditsDto? = null,
    @SerialName("external_ids") val externalIds: TmdbExternalIdsDto? = null,
    val videos: TmdbVideosResponseDto? = null
)

@Serializable
data class TmdbEpisodeDetailsDto(
    val id: Long? = null,
    val name: String = "",
    val overview: String = "",
    @SerialName("air_date") val airDate: String? = null,
    val runtime: Int? = null,
    @SerialName("still_path") val stillPath: String? = null,
    @SerialName("vote_average") val voteAverage: Double = 0.0,
    @SerialName("season_number") val seasonNumber: Int = 0,
    @SerialName("episode_number") val episodeNumber: Int = 0
)

@Serializable
data class TmdbGenreDto(
    val id: Int,
    val name: String
)

@Serializable
data class TmdbCreditsDto(
    val cast: List<TmdbCastDto> = emptyList()
)

@Serializable
data class TmdbCastDto(
    val id: Long,
    val name: String,
    val character: String = "",
    @SerialName("profile_path") val profilePath: String? = null
)

@Serializable
data class TmdbExternalIdsDto(
    @SerialName("imdb_id") val imdbId: String? = null
)

@Serializable
data class TmdbVideosResponseDto(
    val results: List<TmdbVideoDto> = emptyList()
) {
    fun bestYoutubeTrailer(): TmdbVideoDto? {
        val youtube = results.filter { it.site.equals("YouTube", ignoreCase = true) && it.key.isNotBlank() }
        return youtube.firstOrNull { it.type.equals("Trailer", true) && it.official }
            ?: youtube.firstOrNull { it.type.equals("Trailer", true) }
            ?: youtube.firstOrNull { it.type.equals("Teaser", true) }
            ?: youtube.firstOrNull()
    }
}

@Serializable
data class TmdbVideoDto(
    val key: String = "",
    val name: String = "",
    val site: String = "",
    val type: String = "",
    val official: Boolean = false
)

@Serializable
data class TmdbFindResponseDto(
    @SerialName("movie_results") val movieResults: List<TmdbMovieSummaryDto> = emptyList(),
    @SerialName("tv_results") val tvResults: List<TmdbTvSummaryDto> = emptyList()
)
