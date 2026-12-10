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
 * Community intro/recap/credits timestamp provider keyed by TMDb ID / IMDb ID / Season / Episode.
 */
@Singleton
class IntroDbSkipProvider @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val settingsDataStore: SettingsDataStore,
    private val json: Json
) : SkipSegmentProvider {

    override val source: SkipProviderSource = SkipProviderSource.INTRODB
    override val displayName: String = SkipProviderSource.INTRODB.displayName
    override val isAiFallback: Boolean = false

    override suspend fun isConfigured(): Boolean {
        return settingsDataStore.getCurrentSettings().introDbBaseUrl.isNotBlank()
    }

    override suspend fun fetchSegments(query: SkipSegmentQuery): List<SkipSegment> = withContext(Dispatchers.IO) {
        if (query.tmdbId == null && query.imdbId.isNullOrBlank()) return@withContext emptyList()
        val settings = settingsDataStore.getCurrentSettings()
        val base = settings.introDbBaseUrl.trimEnd('/') + "/segments"
        val httpBuilder = base.toHttpUrlOrNull()?.newBuilder() ?: return@withContext emptyList()

        query.tmdbId?.let { httpBuilder.addQueryParameter("tmdb_id", it.toString()) }
        query.imdbId?.takeIf { it.isNotBlank() }?.let { httpBuilder.addQueryParameter("imdb_id", it) }
        httpBuilder.addQueryParameter(
            "type",
            if (query.mediaType == MediaType.EPISODE) "episode" else "movie"
        )
        if (query.mediaType == MediaType.EPISODE) {
            query.seasonNumber?.let { httpBuilder.addQueryParameter("season", it.toString()) }
            query.episodeNumber?.let { httpBuilder.addQueryParameter("episode", it.toString()) }
        }

        val reqBuilder = Request.Builder()
            .url(httpBuilder.build())
            .header("User-Agent", "LocalCine/1.0")
            .get()
        if (settings.skipProviderApiKey.isNotBlank()) {
            reqBuilder.header("X-API-Key", settings.skipProviderApiKey)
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
