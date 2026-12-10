package com.localcine.player.data.remote.trakt

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST

@Serializable
data class TraktTokenRequest(
    val code: String? = null,
    @SerialName("refresh_token") val refreshToken: String? = null,
    @SerialName("client_id") val clientId: String,
    @SerialName("client_secret") val clientSecret: String? = null,
    @SerialName("code_verifier") val codeVerifier: String? = null,
    @SerialName("redirect_uri") val redirectUri: String,
    @SerialName("grant_type") val grantType: String
)

@Serializable
data class TraktTokenResponse(
    @SerialName("access_token") val accessToken: String,
    @SerialName("token_type") val tokenType: String = "Bearer",
    @SerialName("expires_in") val expiresIn: Long = 7_776_000L,
    @SerialName("refresh_token") val refreshToken: String,
    val scope: String = "public",
    @SerialName("created_at") val createdAt: Long = System.currentTimeMillis() / 1000L
)

@Serializable
data class TraktRevokeRequest(
    val token: String,
    @SerialName("client_id") val clientId: String,
    @SerialName("client_secret") val clientSecret: String? = null
)

@Serializable
data class TraktUserSettingsResponse(
    val user: TraktUserDto = TraktUserDto()
)

@Serializable
data class TraktUserDto(
    val username: String = ""
)

@Serializable
data class TraktIdsDto(
    val tmdb: Long? = null,
    val imdb: String? = null
)

@Serializable
data class TraktMovieDto(
    val title: String? = null,
    val year: Int? = null,
    val ids: TraktIdsDto
)

@Serializable
data class TraktShowDto(
    val title: String? = null,
    val year: Int? = null,
    val ids: TraktIdsDto
)

@Serializable
data class TraktEpisodeDto(
    val season: Int,
    val number: Int
)

@Serializable
data class TraktScrobbleRequest(
    val movie: TraktMovieDto? = null,
    val show: TraktShowDto? = null,
    val episode: TraktEpisodeDto? = null,
    val progress: Float,
    @SerialName("app_version") val appVersion: String = "1.0.0"
)

@Serializable
data class TraktScrobbleResponse(
    val id: Long = 0L,
    val action: String = "",
    val progress: Float = 0f
)

@Serializable
data class TraktHistorySyncRequest(
    val movies: List<TraktHistoryMovieDto> = emptyList(),
    val shows: List<TraktHistoryShowDto> = emptyList()
)

@Serializable
data class TraktHistoryMovieDto(
    @SerialName("watched_at") val watchedAt: String,
    val ids: TraktIdsDto
)

@Serializable
data class TraktHistoryShowDto(
    val ids: TraktIdsDto,
    val seasons: List<TraktHistorySeasonDto>
)

@Serializable
data class TraktHistorySeasonDto(
    val number: Int,
    val episodes: List<TraktHistoryEpisodeDto>
)

@Serializable
data class TraktHistoryEpisodeDto(
    val number: Int,
    @SerialName("watched_at") val watchedAt: String
)

@Serializable
data class TraktWatchedMovieItem(
    val plays: Int = 0,
    val movie: TraktMovieDto
)

@Serializable
data class TraktWatchedShowItem(
    val show: TraktShowDto,
    val seasons: List<TraktWatchedSeasonDto> = emptyList()
)

@Serializable
data class TraktWatchedSeasonDto(
    val number: Int,
    val episodes: List<TraktWatchedEpisodeDto> = emptyList()
)

@Serializable
data class TraktWatchedEpisodeDto(
    val number: Int,
    val plays: Int = 0
)

interface TraktApi {

    @POST("oauth/token")
    suspend fun exchangeToken(@Body body: TraktTokenRequest): TraktTokenResponse

    @POST("oauth/revoke")
    suspend fun revokeToken(@Body body: TraktRevokeRequest): Response<Unit>

    @GET("users/settings")
    suspend fun getUserSettings(
        @Header("Authorization") authorization: String,
        @Header("trakt-api-key") clientId: String,
        @Header("trakt-api-version") apiVersion: String = "2"
    ): TraktUserSettingsResponse

    @POST("scrobble/start")
    suspend fun scrobbleStart(
        @Header("Authorization") authorization: String,
        @Header("trakt-api-key") clientId: String,
        @Header("trakt-api-version") apiVersion: String = "2",
        @Body body: TraktScrobbleRequest
    ): Response<TraktScrobbleResponse>

    @POST("scrobble/pause")
    suspend fun scrobblePause(
        @Header("Authorization") authorization: String,
        @Header("trakt-api-key") clientId: String,
        @Header("trakt-api-version") apiVersion: String = "2",
        @Body body: TraktScrobbleRequest
    ): Response<TraktScrobbleResponse>

    @POST("scrobble/stop")
    suspend fun scrobbleStop(
        @Header("Authorization") authorization: String,
        @Header("trakt-api-key") clientId: String,
        @Header("trakt-api-version") apiVersion: String = "2",
        @Body body: TraktScrobbleRequest
    ): Response<TraktScrobbleResponse>

    @POST("sync/history")
    suspend fun addToHistory(
        @Header("Authorization") authorization: String,
        @Header("trakt-api-key") clientId: String,
        @Header("trakt-api-version") apiVersion: String = "2",
        @Body body: TraktHistorySyncRequest
    ): Response<Unit>

    @POST("sync/history/remove")
    suspend fun removeFromHistory(
        @Header("Authorization") authorization: String,
        @Header("trakt-api-key") clientId: String,
        @Header("trakt-api-version") apiVersion: String = "2",
        @Body body: TraktHistorySyncRequest
    ): Response<Unit>

    @GET("sync/watched/movies")
    suspend fun getWatchedMovies(
        @Header("Authorization") authorization: String,
        @Header("trakt-api-key") clientId: String,
        @Header("trakt-api-version") apiVersion: String = "2"
    ): List<TraktWatchedMovieItem>

    @GET("sync/watched/shows")
    suspend fun getWatchedShows(
        @Header("Authorization") authorization: String,
        @Header("trakt-api-key") clientId: String,
        @Header("trakt-api-version") apiVersion: String = "2"
    ): List<TraktWatchedShowItem>

    companion object {
        const val BASE_URL = "https://api.trakt.tv/"
        const val REDIRECT_URI = "localcine://trakt-callback"
    }
}
