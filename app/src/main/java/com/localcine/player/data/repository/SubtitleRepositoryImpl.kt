package com.localcine.player.data.repository

import com.localcine.player.data.local.db.LocalSubtitleDao
import com.localcine.player.data.local.db.LocalSubtitleEntity
import com.localcine.player.data.local.db.LocalVideoDao
import com.localcine.player.data.remote.gemini.GeminiSubtitleSyncService
import com.localcine.player.data.remote.subtitle.SubtitleManager
import com.localcine.player.domain.model.LocalSubtitleTrack
import com.localcine.player.domain.model.SubtitleCandidate
import com.localcine.player.domain.model.SubtitleSource
import com.localcine.player.domain.model.SubtitleSyncResult
import com.localcine.player.domain.repository.SubtitleRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SubtitleRepositoryImpl @Inject constructor(
    private val subtitleDao: LocalSubtitleDao,
    private val videoDao: LocalVideoDao,
    private val subtitleManager: SubtitleManager,
    private val geminiSyncService: GeminiSubtitleSyncService
) : SubtitleRepository {

    override fun observeSubtitlesForVideo(videoId: Long): Flow<List<LocalSubtitleTrack>> {
        return subtitleDao.observeForVideo(videoId).map { list ->
            list.map { it.toDomain() }
        }
    }

    override suspend fun searchOnlineSubtitles(videoId: Long): List<SubtitleCandidate> {
        val video = videoDao.getVideoById(videoId) ?: return emptyList()
        return subtitleManager.searchAllEnabled(video)
    }

    override suspend fun downloadAndAttachSubtitle(
        videoId: Long,
        candidate: SubtitleCandidate
    ): LocalSubtitleTrack {
        val video = videoDao.getVideoById(videoId) ?: error("Video not found.")
        return subtitleManager.downloadAndAttach(video, candidate).toDomain()
    }

    override suspend fun autoDownloadBestSubtitleIfMissing(videoId: Long): LocalSubtitleTrack? {
        val existing = subtitleDao.getForVideo(videoId)
        if (existing.isNotEmpty()) return existing.firstOrNull { it.isActive }?.toDomain() ?: existing.first().toDomain()

        val candidates = searchOnlineSubtitles(videoId)
        val best = candidates.firstOrNull() ?: return null
        return runCatching { downloadAndAttachSubtitle(videoId, best) }.getOrNull()
    }

    override suspend fun setActiveSubtitle(videoId: Long, subtitleId: Long?) {
        if (subtitleId == null) {
            subtitleDao.clearActiveSubtitle(videoId)
        } else {
            subtitleDao.setActiveSubtitle(videoId, subtitleId)
        }
    }

    override suspend fun updateSubtitleOffset(subtitleId: Long, offsetMs: Long) {
        subtitleDao.updateOffset(subtitleId, offsetMs)
    }

    override suspend fun runAiAutoSync(videoId: Long, subtitleId: Long): SubtitleSyncResult {
        return geminiSyncService.autoSyncSubtitle(videoId, subtitleId)
    }

    override suspend fun revertAiSyncedSubtitle(subtitleId: Long): LocalSubtitleTrack {
        return geminiSyncService.revertSubtitle(subtitleId)
    }

    private fun LocalSubtitleEntity.toDomain(): LocalSubtitleTrack {
        val src = SubtitleSource.entries.firstOrNull { it.id == source } ?: SubtitleSource.LOCAL_SIDECAR
        return LocalSubtitleTrack(
            id = id,
            videoId = videoId,
            filePath = filePath,
            originalBackupPath = originalBackupPath,
            languageCode = languageCode,
            label = label,
            source = src,
            format = format,
            offsetMs = offsetMs,
            isAiSynced = isAiSynced,
            isActive = isActive
        )
    }
}
