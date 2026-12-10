package com.localcine.player.data.remote.subtitle

import com.localcine.player.domain.model.MediaType
import com.localcine.player.domain.model.SubtitleCandidate
import com.localcine.player.domain.model.SubtitleSearchQuery
import com.localcine.player.domain.model.SubtitleSource
import com.localcine.player.domain.subtitle.SubtitleProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Modular YIFY Subtitles provider adapter for movies (via IMDb ID or title search).
 */
@Singleton
class YifySubtitlesProvider @Inject constructor(
    private val okHttpClient: OkHttpClient
) : SubtitleProvider {

    override val source: SubtitleSource = SubtitleSource.YIFY
    override val displayName: String = SubtitleSource.YIFY.displayName
    override val requiresApiKey: Boolean = false

    override suspend fun isConfigured(): Boolean = true

    override suspend fun search(query: SubtitleSearchQuery): List<SubtitleCandidate> = withContext(Dispatchers.IO) {
        // YIFY Subtitles indexes movies only
        if (query.mediaType == MediaType.EPISODE) return@withContext emptyList()

        val imdbPath = query.imdbId?.takeIf { it.startsWith("tt") }
        val pageUrl = if (imdbPath != null) {
            "https://yifysubtitles.ch/movie-imdb/$imdbPath"
        } else {
            val encoded = URLEncoder.encode(query.title, "UTF-8")
            val searchHtml = fetchHtml("https://yifysubtitles.ch/search?q=$encoded") ?: return@withContext emptyList()
            val movieSlug = Regex("""href="(/movie-imdb/tt\d+)"""").find(searchHtml)?.groupValues?.get(1)
                ?: return@withContext emptyList()
            "https://yifysubtitles.ch$movieSlug"
        }

        val html = fetchHtml(pageUrl) ?: return@withContext emptyList()
        val wantedLangs = query.languages.map { it.lowercase() }.toSet()

        val rowRegex = Regex(
            """<tr[^>]*data-id="(\d+)"[^>]*>.*?<span class="sub-lang">([^<]+)</span>.*?href="(/subtitles/[^"]+)"[^>]*>.*?<span class="text-muted">[^<]*</span>([^<]+)</a>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )

        val candidates = mutableListOf<SubtitleCandidate>()
        for (match in rowRegex.findAll(html)) {
            val subId = match.groupValues[1]
            val langName = match.groupValues[2].trim()
            val subPagePath = match.groupValues[3].trim()
            val releaseName = match.groupValues[4].trim()
            val langCode = mapLanguageNameToCode(langName)
            if (wantedLangs.isNotEmpty() && langCode !in wantedLangs) continue

            val downloadSlug = subPagePath.removePrefix("/subtitles/").trim('/')
            val zipUrl = "https://yifysubtitles.ch/subtitle/$downloadSlug.zip"
            candidates.add(
                SubtitleCandidate(
                    id = "yify_$subId",
                    source = SubtitleSource.YIFY,
                    releaseName = releaseName.ifBlank { query.title },
                    languageCode = langCode,
                    languageLabel = langName,
                    format = "srt",
                    downloadKey = zipUrl,
                    pageUrl = "https://yifysubtitles.ch$subPagePath"
                )
            )
        }
        candidates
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
            if (!resp.isSuccessful) error("YIFY download failed with HTTP ${resp.code}")
            resp.body?.bytes() ?: error("YIFY returned empty subtitle archive.")
        }
        ZipSubtitleExtractor.savePayloadToFile(
            payload = payload,
            destinationDir = destinationDir,
            baseFileName = "${baseFileName}.${candidate.languageCode}.yify",
            preferredExtension = "srt"
        )
    }

    private fun fetchHtml(url: String): String? {
        val req = Request.Builder().url(url).header("User-Agent", "LocalCine/1.0").get().build()
        return runCatching {
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()
            }
        }.getOrNull()
    }

    private fun mapLanguageNameToCode(name: String): String {
        return when (name.lowercase()) {
            "arabic" -> "ar"
            "english" -> "en"
            "french" -> "fr"
            "spanish" -> "es"
            "german" -> "de"
            "portuguese" -> "pt"
            "italian" -> "it"
            "turkish" -> "tr"
            else -> name.take(2).lowercase()
        }
    }
}
