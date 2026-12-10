package com.localcine.player.data.remote.subtitle

import android.util.Xml
import com.localcine.player.domain.model.MediaType
import com.localcine.player.domain.model.SubtitleCandidate
import com.localcine.player.domain.model.SubtitleSearchQuery
import com.localcine.player.domain.model.SubtitleSource
import com.localcine.player.domain.subtitle.SubtitleProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.StringReader
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Modular Podnapisi.net subtitle provider using the public XML search feed (`sXML=1`)
 * and archive download endpoint.
 */
@Singleton
class PodnapisiProvider @Inject constructor(
    private val okHttpClient: OkHttpClient
) : SubtitleProvider {

    override val source: SubtitleSource = SubtitleSource.PODNAPISI
    override val displayName: String = SubtitleSource.PODNAPISI.displayName
    override val requiresApiKey: Boolean = false

    override suspend fun isConfigured(): Boolean = true

    override suspend fun search(query: SubtitleSearchQuery): List<SubtitleCandidate> = withContext(Dispatchers.IO) {
        val results = mutableListOf<SubtitleCandidate>()
        val targetLangs = query.languages.ifEmpty { listOf("en") }.take(3)

        for (lang in targetLangs) {
            val urlBuilder = "https://www.podnapisi.net/subtitles/search/old".toHttpUrl().newBuilder()
                .addQueryParameter("sXML", "1")
                .addQueryParameter("sK", query.title)
                .addQueryParameter("sL", lang.lowercase())
            if (query.year != null) {
                urlBuilder.addQueryParameter("sY", query.year.toString())
            }
            if (query.mediaType == MediaType.EPISODE) {
                query.season?.let { urlBuilder.addQueryParameter("sTS", it.toString()) }
                query.episode?.let { urlBuilder.addQueryParameter("sTE", it.toString()) }
            }

            val request = Request.Builder()
                .url(urlBuilder.build())
                .header("User-Agent", "LocalCine/1.0")
                .get()
                .build()

            val xmlBody = runCatching {
                okHttpClient.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    resp.body?.string()
                }
            }.getOrNull() ?: continue

            results.addAll(parsePodnapisiXml(xmlBody, fallbackLang = lang.lowercase(), fallbackTitle = query.title))
        }
        results.distinctBy { it.id }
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
            if (!resp.isSuccessful) error("Podnapisi download failed with HTTP ${resp.code}")
            resp.body?.bytes() ?: error("Podnapisi returned empty subtitle payload.")
        }
        ZipSubtitleExtractor.savePayloadToFile(
            payload = payload,
            destinationDir = destinationDir,
            baseFileName = "${baseFileName}.${candidate.languageCode}.podnapisi",
            preferredExtension = "srt"
        )
    }

    private fun parsePodnapisiXml(
        xml: String,
        fallbackLang: String,
        fallbackTitle: String
    ): List<SubtitleCandidate> {
        val list = mutableListOf<SubtitleCandidate>()
        runCatching {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(StringReader(xml))

            var inSubtitle = false
            var pid = ""
            var title = ""
            var release = ""
            var lang = fallbackLang
            var downloads = 0
            var rating = 0.0
            var flags = ""
            var currentTag = ""

            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        currentTag = parser.name.orEmpty()
                        if (currentTag == "subtitle") {
                            inSubtitle = true
                            pid = ""
                            title = ""
                            release = ""
                            lang = fallbackLang
                            downloads = 0
                            rating = 0.0
                            flags = ""
                        }
                    }
                    XmlPullParser.TEXT -> if (inSubtitle) {
                        val text = parser.text.orEmpty().trim()
                        when (currentTag) {
                            "pid" -> pid = text
                            "title" -> title = text
                            "release" -> release = text
                            "language" -> if (text.isNotBlank()) lang = text.lowercase()
                            "downloads" -> downloads = text.toIntOrNull() ?: 0
                            "rating" -> rating = text.toDoubleOrNull() ?: 0.0
                            "flags" -> flags = text
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name == "subtitle" && inSubtitle) {
                            inSubtitle = false
                            if (pid.isNotBlank()) {
                                val downloadUrl = "https://www.podnapisi.net/subtitles/$pid/download"
                                list.add(
                                    SubtitleCandidate(
                                        id = "podnapisi_$pid",
                                        source = SubtitleSource.PODNAPISI,
                                        releaseName = release.ifBlank { title }.ifBlank { fallbackTitle },
                                        languageCode = lang,
                                        languageLabel = lang.uppercase(),
                                        format = "srt",
                                        downloadCount = downloads,
                                        rating = rating,
                                        isHearingImpaired = flags.contains("n", ignoreCase = true),
                                        downloadKey = downloadUrl,
                                        pageUrl = "https://www.podnapisi.net/subtitles/$pid"
                                    )
                                )
                            }
                        }
                        currentTag = ""
                    }
                }
                eventType = parser.next()
            }
        }
        return list
    }
}
