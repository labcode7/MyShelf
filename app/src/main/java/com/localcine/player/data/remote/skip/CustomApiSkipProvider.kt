package com.localcine.player.data.remote.skip

import com.localcine.player.data.local.preferences.SettingsDataStore
import com.localcine.player.domain.model.MediaType
import com.localcine.player.domain.model.SkipProviderSource
import com.localcine.player.domain.model.SkipSegment
import com.localcine.player.domain.model.SkipSegmentQuery
import com.localcine.player.domain.skip.SkipSegmentProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

/**
 * User-configurable custom segment API adapter.
 * Supports URL templates containing `{tmdbId}`, `{imdbId}`, `{season}`, `{episode}`, `{mediaType}`,
 * or appends them as standard query parameters when no placeholders are present.
 */
@Singleton
class CustomApiSkipProvider @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val settingsDataStore: SettingsDataStore,
    private val json: Json
) : SkipSegmentProvider {

    override val source: SkipProviderSource = SkipProviderSource.CUSTOM_API
    override val displayName: String = SkipProviderSource.CUSTOM_API.displayName
    override val isAiFallback: Boolean = false

    override suspend fun isConfigured(): Boolean {
        return settingsDataStore.getCurrentSettings().customSkipApiUrl.isNotBlank()
    }

    override suspend fun fetchSegments(query: SkipSegmentQuery): List<SkipSegment> = withContext(Dispatchers.IO) {
        val settings = settingsDataStore.getCurrentSettings()
        val template = settings.customSkipApiUrl.trim()
        if (template.isBlank()) return@withContext emptyList()

        val hasPlaceholders = template.contains("{tmdbId}") || template.contains("{imdbId}")
        val resolvedUrl = if (hasPlaceholders) {
            template
                .replace("{tmdbId}", query.tmdbId?.toString().orEmpty())
                .replace("{imdbId}", query.imdbId.orEmpty())
                .replace("{season}", (query.seasonNumber ?: 0).toString())
                .replace("{episode}", (query.episodeNumber ?: 0).toString())
                .replace("{mediaType}", if (query.mediaType == MediaType.EPISODE) "episode" else "movie")
                .toHttpUrlOrNull()
        } else {
            template.toHttpUrlOrNull()?.newBuilder()?.apply {
                query.tmdbId?.let { addQueryParameter("tmdb_id", it.toString()) }
                query.imdbId?.takeIf { it.isNotBlank() }?.let { addQueryParameter("imdb_id", it) }
                addQueryParameter("type", if (query.mediaType == MediaType.EPISODE) "episode" else "movie")
                if (query.mediaType == MediaType.EPISODE) {
                    query.seasonNumber?.let { addQueryParameter("season", it.toString()) }
                    query.episodeNumber?.let { addQueryParameter("episode", it.toString()) }
                }
            }?.build()
        } ?: return@withContext emptyList()

        val reqBuilder = Request.Builder()
            .url(resolvedUrl)
            .header("User-Agent", "LocalCine/1.0")
            .get()
        if (settings.skipProviderApiKey.isNotBlank()) {
            reqBuilder.header("X-API-Key", settings.skipProviderApiKey)
            reqBuilder.header("Authorization", "Bearer ${settings.skipProviderApiKey}")
        }

        val body = runCatching {
            okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                resp.body?.string()
            }
        }.getOrNull() ?: return@withContext emptyList()

        SkipJsonParser.parseSegments(body, query, source, json)
    }
}
