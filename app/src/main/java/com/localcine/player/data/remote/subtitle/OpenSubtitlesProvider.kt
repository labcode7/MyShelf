package com.localcine.player.data.remote.subtitle

import com.localcine.player.data.local.preferences.ApiAlertMonitor
import com.localcine.player.data.local.preferences.SecureTokenStore
import com.localcine.player.domain.model.ApiServiceId
import com.localcine.player.domain.model.MediaType
import com.localcine.player.domain.model.SubtitleCandidate
import com.localcine.player.domain.model.SubtitleSearchQuery
import com.localcine.player.domain.model.SubtitleSource
import com.localcine.player.domain.subtitle.SubtitleProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Query
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class OsSearchResponse(
    val data: List<OsSubtitleItemDto> = emptyList()
)

@Serializable
data class OsSubtitleItemDto(
    val id: String = "",
    val attributes: OsSubtitleAttributesDto = OsSubtitleAttributesDto()
)

@Serializable
data class OsSubtitleAttributesDto(
    val language: String = "en",
    @SerialName("download_count") val downloadCount: Int = 0,
    val ratings: Double = 0.0,
    @SerialName("hearing_impaired") val hearingImpaired: Boolean = false,
    @SerialName("moviehash_match") val moviehashMatch: Boolean = false,
    val release: String = "",
    val url: String? = null,
    val files: List<OsSubtitleFileDto> = emptyList()
)

@Serializable
data class OsSubtitleFileDto(
    @SerialName("file_id") val fileId: Long = 0L,
    @SerialName("file_name") val fileName: String = ""
)

@Serializable
data class OsDownloadRequest(
    @SerialName("file_id") val fileId: Long
)

@Serializable
data class OsDownloadResponse(
    val link: String = "",
    @SerialName("file_name") val fileName: String? = null
)

@Serializable
data class OsLoginRequest(
    val username: String,
    val password: String
)

@Serializable
data class OsLoginResponse(
    val token: String = ""
)

interface OpenSubtitlesApi {
    @GET("subtitles")
    suspend fun search(
        @Header("Api-Key") apiKey: String,
        @Header("User-Agent") userAgent: String = USER_AGENT,
        @Query("query") query: String? = null,
        @Query("tmdb_id") tmdbId: Long? = null,
        @Query("imdb_id") imdbId: String? = null,
        @Query("moviehash") movieHash: String? = null,
        @Query("season_number") seasonNumber: Int? = null,
        @Query("episode_number") episodeNumber: Int? = null,
        @Query("languages") languages: String? = null,
        @Query("type") type: String? = null
    ): OsSearchResponse

    @POST("login")
    suspend fun login(
        @Header("Api-Key") apiKey: String,
        @Header("User-Agent") userAgent: String = USER_AGENT,
        @Body body: OsLoginRequest
    ): OsLoginResponse

    @POST("download")
    suspend fun requestDownload(
        @Header("Api-Key") apiKey: String,
        @Header("User-Agent") userAgent: String = USER_AGENT,
        @Header("Authorization") authorization: String? = null,
        @Body body: OsDownloadRequest
    ): OsDownloadResponse

    companion object {
        const val BASE_URL = "https://api.opensubtitles.com/api/v1/"
        const val USER_AGENT = "LocalCine v1.0.0"
    }
}

@Singleton
class OpenSubtitlesProvider @Inject constructor(
    private val api: OpenSubtitlesApi,
    private val okHttpClient: OkHttpClient,
    private val secureTokenStore: SecureTokenStore,
    private val apiAlertMonitor: ApiAlertMonitor
) : SubtitleProvider {

    override val source: SubtitleSource = SubtitleSource.OPENSUBTITLES
    override val displayName: String = SubtitleSource.OPENSUBTITLES.displayName
    override val requiresApiKey: Boolean = true

    override suspend fun isConfigured(): Boolean {
        return secureTokenStore.openSubtitlesApiKey.isNotBlank()
    }

    override suspend fun search(query: SubtitleSearchQuery): List<SubtitleCandidate> {
        val apiKey = secureTokenStore.openSubtitlesApiKey
        if (apiKey.isBlank()) return emptyList()

        val langs = query.languages.joinToString(",") { it.lowercase() }.ifBlank { null }
        val cleanImdb = query.imdbId?.removePrefix("tt")
        val typeParam = if (query.mediaType == MediaType.EPISODE) "episode" else "movie"

        val response = runCatching {
            api.search(
                apiKey = apiKey,
                query = query.title,
                tmdbId = query.tmdbId,
                imdbId = cleanImdb,
                movieHash = query.movieHash,
                seasonNumber = if (query.mediaType == MediaType.EPISODE) query.season else null,
                episodeNumber = if (query.mediaType == MediaType.EPISODE) query.episode else null,
                languages = langs,
                type = typeParam
            )
        }.onSuccess {
            apiAlertMonitor.clearAlert(ApiServiceId.OPENSUBTITLES)
        }.onFailure { ex ->
            apiAlertMonitor.reportFailure(ApiServiceId.OPENSUBTITLES, ex)
        }.getOrNull() ?: return emptyList()

        return response.data.mapNotNull { item ->
            val attrs = item.attributes
            val firstFile = attrs.files.firstOrNull() ?: return@mapNotNull null
            val release = attrs.release.ifBlank { firstFile.fileName }.ifBlank { query.title }
            val ext = firstFile.fileName.substringAfterLast('.', "srt").lowercase()
            SubtitleCandidate(
                id = "os_${firstFile.fileId}",
                source = SubtitleSource.OPENSUBTITLES,
                releaseName = release,
                languageCode = attrs.language.lowercase(),
                languageLabel = attrs.language.uppercase(),
                format = ext,
                downloadCount = attrs.downloadCount,
                rating = attrs.ratings,
                isHashMatched = attrs.moviehashMatch,
                isHearingImpaired = attrs.hearingImpaired,
                downloadKey = firstFile.fileId.toString(),
                pageUrl = attrs.url
            )
        }
    }

    override suspend fun download(
        candidate: SubtitleCandidate,
        destinationDir: File,
        baseFileName: String
    ): File = withContext(Dispatchers.IO) {
        val apiKey = secureTokenStore.openSubtitlesApiKey
        require(apiKey.isNotBlank()) { "OpenSubtitles API key is required." }

        val fileId = candidate.downloadKey.toLongOrNull()
            ?: error("Invalid OpenSubtitles file ID: ${candidate.downloadKey}")

        var token = secureTokenStore.openSubtitlesToken
        if (token.isBlank() &&
            secureTokenStore.openSubtitlesUsername.isNotBlank() &&
            secureTokenStore.openSubtitlesPassword.isNotBlank()
        ) {
            runCatching {
                val loginResp = api.login(
                    apiKey = apiKey,
                    body = OsLoginRequest(
                        username = secureTokenStore.openSubtitlesUsername,
                        password = secureTokenStore.openSubtitlesPassword
                    )
                )
                if (loginResp.token.isNotBlank()) {
                    token = loginResp.token
                    secureTokenStore.openSubtitlesToken = token
                }
            }
        }

        val authHeader = token.takeIf { it.isNotBlank() }?.let { "Bearer $it" }
        val dlInfo = api.requestDownload(
            apiKey = apiKey,
            authorization = authHeader,
            body = OsDownloadRequest(fileId = fileId)
        )
        require(dlInfo.link.isNotBlank()) { "OpenSubtitles returned an empty download link." }

        val request = Request.Builder().url(dlInfo.link).get().build()
        val payload = okHttpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) error("OpenSubtitles download failed with HTTP ${resp.code}")
            resp.body?.bytes() ?: error("OpenSubtitles returned empty subtitle payload.")
        }

        ZipSubtitleExtractor.savePayloadToFile(
            payload = payload,
            destinationDir = destinationDir,
            baseFileName = "${baseFileName}.${candidate.languageCode}.opensubtitles",
            preferredExtension = candidate.format
        )
    }
}
