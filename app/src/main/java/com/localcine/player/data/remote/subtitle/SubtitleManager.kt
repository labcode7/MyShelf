package com.localcine.player.data.remote.subtitle

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.localcine.player.data.local.db.LocalSubtitleDao
import com.localcine.player.data.local.db.LocalSubtitleEntity
import com.localcine.player.data.local.db.LocalVideoEntity
import com.localcine.player.data.local.preferences.SettingsDataStore
import com.localcine.player.domain.model.MediaType
import com.localcine.player.domain.model.SubtitleCandidate
import com.localcine.player.domain.model.SubtitleSearchQuery
import com.localcine.player.domain.subtitle.SubtitleProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates parallel multi-source subtitle searches, language-priority ranking,
 * and saving subtitles locally (alongside the video file when writable, or app-local storage).
 */
@Singleton
class SubtitleManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val providers: Set<@JvmSuppressWildcards SubtitleProvider>,
    private val settingsDataStore: SettingsDataStore,
    private val subtitleDao: LocalSubtitleDao
) {

    suspend fun searchAllEnabled(video: LocalVideoEntity): List<SubtitleCandidate> {
        val settings = settingsDataStore.getCurrentSettings()
        val query = SubtitleSearchQuery(
            title = video.parsedTitle,
            year = video.parsedYear,
            mediaType = if (video.mediaType == MediaType.EPISODE.name) MediaType.EPISODE else MediaType.MOVIE,
            season = video.seasonNumber,
            episode = video.episodeNumber,
            tmdbId = if (video.mediaType == MediaType.EPISODE.name) video.tmdbTvShowId else video.tmdbMovieId,
            imdbId = video.imdbId,
            fileName = video.fileName,
            movieHash = video.openSubtitlesHash,
            fileSizeBytes = video.fileSizeBytes,
            languages = settings.subtitleLanguagePriority
        )

        val enabledProviders = providers.filter { provider ->
            provider.source in settings.enabledSubtitleProviders && provider.isConfigured()
        }
        if (enabledProviders.isEmpty()) return emptyList()

        val allCandidates = coroutineScope {
            enabledProviders.map { provider ->
                async(Dispatchers.IO) {
                    runCatching { provider.search(query) }.getOrDefault(emptyList())
                }
            }.awaitAll().flatten()
        }

        val langOrder = settings.subtitleLanguagePriority.withIndex().associate { it.value.lowercase() to it.index }
        return allCandidates.sortedWith(
            compareByDescending<SubtitleCandidate> { it.isHashMatched }
                .thenBy { langOrder[it.languageCode.lowercase()] ?: Int.MAX_VALUE }
                .thenByDescending { it.rating }
                .thenByDescending { it.downloadCount }
        )
    }

    suspend fun downloadAndAttach(
        video: LocalVideoEntity,
        candidate: SubtitleCandidate
    ): LocalSubtitleEntity = withContext(Dispatchers.IO) {
        val provider = providers.firstOrNull { it.source == candidate.source }
            ?: error("Subtitle provider ${candidate.source.displayName} is not registered.")

        val appSubDir = File(context.filesDir, "subtitles/${video.id}").apply { mkdirs() }
        val baseName = video.fileName.substringBeforeLast('.')
        val localFile = provider.download(candidate, appSubDir, baseName)

        // Also try copying sidecar beside the local video if its parent directory is directly writable
        val finalPath = tryMirrorBesideVideo(video, localFile) ?: localFile.absolutePath

        val entity = LocalSubtitleEntity(
            videoId = video.id,
            filePath = finalPath,
            languageCode = candidate.languageCode,
            label = "${candidate.languageLabel} • ${candidate.source.displayName} (${candidate.releaseName.take(28)})",
            source = candidate.source.id,
            format = localFile.extension.ifBlank { candidate.format },
            offsetMs = 0L,
            isAiSynced = false,
            isActive = true
        )
        val insertedId = subtitleDao.upsert(entity)
        subtitleDao.setActiveSubtitle(video.id, insertedId)
        subtitleDao.getById(insertedId) ?: entity.copy(id = insertedId)
    }

    private fun tryMirrorBesideVideo(video: LocalVideoEntity, downloadedFile: File): String? {
        // 1. Direct File parent if app has write access
        val filePath = video.filePath
        if (!filePath.isNullOrBlank()) {
            val parent = File(filePath).parentFile
            if (parent != null && parent.canWrite()) {
                val sidecar = File(parent, downloadedFile.name)
                if (runCatching { downloadedFile.copyTo(sidecar, overwrite = true) }.isSuccess) {
                    return sidecar.absolutePath
                }
            }
        }
        // 2. SAF tree parent if video URI belongs to a persisted SAF folder
        if (video.uri.startsWith("content://")) {
            val videoUri = Uri.parse(video.uri)
            val doc = DocumentFile.fromSingleUri(context, videoUri)
            val parentDoc = doc?.parentFile
            if (parentDoc != null && parentDoc.canWrite()) {
                val created = parentDoc.createFile("application/x-subrip", downloadedFile.name)
                if (created != null) {
                    val copied = runCatching {
                        context.contentResolver.openOutputStream(created.uri)?.use { out ->
                            downloadedFile.inputStream().use { it.copyTo(out) }
                        }
                    }.isSuccess
                    if (copied) return downloadedFile.absolutePath
                }
            }
        }
        return null
    }
}
