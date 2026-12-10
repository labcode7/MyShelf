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
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.http.GET
import retrofit2.http.Query
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class SubDlSearchResponse(
    val status: Boolean = false,
    val subtitles: List<SubDlSubtitleDto> = emptyList()
)

@Serializable
data class SubDlSubtitleDto(
    @SerialName("release_name") val releaseName: String = "",
    val name: String = "",
    val lang: String = "",
    val author: String = "",
    val url: String = "",
    val hi: Boolean = false
)

interface SubDlApi {
    @GET("subtitles")
    suspend fun search(
        @Query("api_key") apiKey: String,
        @Query("film_name") filmName: String? = null,
        @Query("tmdb_id") tmdbId: Long? = null,
        @Query("imdb_id") imdbId: String? = null,
        @Query("year") year: Int? = null,
        @Query("season_number") seasonNumber: Int? = null,
        @Query("episode_number") episodeNumber: Int? = null,
        @Query("languages") languages: String? = null,
        @Query("type") type: String? = null,
        @Query("subs_per_page") subsPerPage: Int = 20
    ): SubDlSearchResponse

    companion object {
        const val BASE_URL = "https://api.subdl.com/api/v1/"
        const val DOWNLOAD_BASE_URL = "https://dl.subdl.com"
    }
}

@Singleton
class SubDlProvider @Inject constructor(
    private val api: SubDlApi,
    private val okHttpClient: OkHttpClient,
    private val secureTokenStore: SecureTokenStore,
    private val apiAlertMonitor: ApiAlertMonitor
) : SubtitleProvider {

    override val source: SubtitleSource = SubtitleSource.SUBDL
    override val displayName: String = SubtitleSource.SUBDL.displayName
    override val requiresApiKey: Boolean = true

    override suspend fun isConfigured(): Boolean {
        return secureTokenStore.subDlApiKey.isNotBlank()
    }

    override suspend fun search(query: SubtitleSearchQuery): List<SubtitleCandidate> {
        val apiKey = secureTokenStore.subDlApiKey
        if (apiKey.isBlank()) return emptyList()

        val langs = query.languages.joinToString(",") { it.uppercase() }.ifBlank { null }
        val type = if (query.mediaType == MediaType.EPISODE) "tv" else "movie"

        val response = runCatching {
            api.search(
                apiKey = apiKey,
                filmName = query.title,
                tmdbId = query.tmdbId,
                imdbId = query.imdbId,
                year = query.year,
                seasonNumber = if (query.mediaType == MediaType.EPISODE) query.season else null,
                episodeNumber = if (query.mediaType == MediaType.EPISODE) query.episode else null,
                languages = langs,
                type = type
            )
        }.onSuccess {
            apiAlertMonitor.clearAlert(ApiServiceId.SUBDL)
        }.onFailure { ex ->
            apiAlertMonitor.reportFailure(ApiServiceId.SUBDL, ex)
        }.getOrNull() ?: return emptyList()

        return response.subtitles.mapIndexedNotNull { idx, sub ->
            if (sub.url.isBlank()) return@mapIndexedNotNull null
            val downloadUrl = if (sub.url.startsWith("http")) sub.url else "${SubDlApi.DOWNLOAD_BASE_URL}${sub.url}"
            val langCode = normalizeSubDlLang(sub.lang)
            val label = sub.releaseName.ifBlank { sub.name }.ifBlank { query.title }
            SubtitleCandidate(
                id = "subdl_${idx}_${sub.url.hashCode()}",
                source = SubtitleSource.SUBDL,
                releaseName = label,
                languageCode = langCode,
                languageLabel = langCode.uppercase(),
                format = "srt",
                isHearingImpaired = sub.hi,
                downloadKey = downloadUrl,
                pageUrl = downloadUrl
            )
        }
    }

    override suspend fun download(
        candidate: SubtitleCandidate,
        destinationDir: File,
        baseFileName: String
    ): File = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(candidate.downloadKey)
            .header("User-Agent", "LocalCine/1.0")
            .get()
            .build()
        val payload = okHttpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) error("SubDL download failed with HTTP ${resp.code}")
            resp.body?.bytes() ?: error("SubDL returned empty subtitle archive.")
        }
        ZipSubtitleExtractor.savePayloadToFile(
            payload = payload,
            destinationDir = destinationDir,
            baseFileName = "${baseFileName}.${candidate.languageCode}.subdl",
            preferredExtension = "srt"
        )
    }

    private fun normalizeSubDlLang(raw: String): String {
        return when (raw.lowercase()) {
            "arabic", "ar" -> "ar"
            "english", "en" -> "en"
            "french", "fr" -> "fr"
            "spanish", "es" -> "es"
            else -> raw.take(2).lowercase().ifBlank { "en" }
        }
    }
}
