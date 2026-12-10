package com.localcine.player.domain.repository

import android.net.Uri
import com.localcine.player.domain.model.ApiRenewalAlert
import com.localcine.player.domain.model.ApiServiceId
import com.localcine.player.domain.model.AppSettings
import com.localcine.player.domain.model.EpisodeItem
import com.localcine.player.domain.model.GlassIntensity
import com.localcine.player.domain.model.HomeFeed
import com.localcine.player.domain.model.LibraryCatalog
import com.localcine.player.domain.model.LocalSubtitleTrack
import com.localcine.player.domain.model.LocalVideoItem
import com.localcine.player.domain.model.MovieItem
import com.localcine.player.domain.model.ScanState
import com.localcine.player.domain.model.SkipProviderSource
import com.localcine.player.domain.model.SkipSegment
import com.localcine.player.domain.model.SubtitleCandidate
import com.localcine.player.domain.model.SubtitleSource
import com.localcine.player.domain.model.SubtitleSyncResult
import com.localcine.player.domain.model.ThemeMode
import com.localcine.player.domain.model.TmdbManualSearchCandidate
import com.localcine.player.domain.model.TraktAuthState
import com.localcine.player.domain.model.TraktPlaybackStatus
import com.localcine.player.domain.model.TraktScrobbleAction
import com.localcine.player.domain.model.TvShowItem
import kotlinx.coroutines.flow.Flow

interface MediaLibraryRepository {
    fun observeHomeFeed(): Flow<HomeFeed>
    fun observeMovies(): Flow<List<MovieItem>>
    fun observeTvShows(): Flow<List<TvShowItem>>
    fun observeAllLocalVideos(): Flow<List<LocalVideoItem>>
    fun observeLibraryCatalog(): Flow<LibraryCatalog>
    fun observeScanState(): Flow<ScanState>
    fun observeMovieDetails(tmdbId: Long): Flow<MovieItem?>
    fun observeTvShowDetails(tmdbId: Long): Flow<TvShowItem?>
    fun observeShowEpisodes(showTmdbId: Long): Flow<List<EpisodeItem>>
    fun observeVideoById(videoId: Long): Flow<LocalVideoItem?>
    suspend fun getVideoById(videoId: Long): LocalVideoItem?
    suspend fun getNextEpisodeVideo(video: LocalVideoItem): LocalVideoItem?
    suspend fun scanLocalLibrary(): ScanSummary
    suspend fun updatePlaybackProgress(videoId: Long, positionMs: Long, durationMs: Long)
    suspend fun removeFromContinueWatching(videoId: Long)
    suspend fun setWatchedStatus(videoId: Long, watched: Boolean)
    suspend fun markVideoAsNotMedia(videoId: Long, hidden: Boolean = true)
    suspend fun unmatchVideo(videoId: Long)
    suspend fun searchTmdbForManualMatch(query: String): List<TmdbManualSearchCandidate>
    suspend fun applyManualTmdbMatch(videoId: Long, candidate: TmdbManualSearchCandidate)
    suspend fun clearTmdbCacheAndRescan()
}

data class ScanSummary(
    val totalVideosFound: Int,
    val newlyAdded: Int,
    val tmdbMatched: Int,
    val sidecarSubtitlesLinked: Int,
    val autoDownloadedSubtitles: Int
)

interface SubtitleRepository {
    fun observeSubtitlesForVideo(videoId: Long): Flow<List<LocalSubtitleTrack>>
    suspend fun searchOnlineSubtitles(videoId: Long): List<SubtitleCandidate>
    suspend fun downloadAndAttachSubtitle(videoId: Long, candidate: SubtitleCandidate): LocalSubtitleTrack
    suspend fun autoDownloadBestSubtitleIfMissing(videoId: Long): LocalSubtitleTrack?
    suspend fun setActiveSubtitle(videoId: Long, subtitleId: Long?)
    suspend fun updateSubtitleOffset(subtitleId: Long, offsetMs: Long)
    suspend fun runAiAutoSync(videoId: Long, subtitleId: Long): SubtitleSyncResult
    suspend fun revertAiSyncedSubtitle(subtitleId: Long): LocalSubtitleTrack
}

interface TraktRepository {
    fun observeAuthState(): Flow<TraktAuthState>
    fun observePendingQueueCount(): Flow<Int>
    suspend fun buildAuthorizeUrl(): String
    suspend fun handleOAuthCallback(uri: Uri): Result<TraktAuthState>
    suspend fun disconnect()
    suspend fun scrobble(
        video: LocalVideoItem,
        action: TraktScrobbleAction,
        progressPercent: Float
    ): TraktPlaybackStatus
    suspend fun toggleWatchedAndSync(videoId: Long, watched: Boolean)
    suspend fun drainPendingQueueAndRefreshWatched(): Int
}

interface SettingsRepository {
    fun observeSettings(): Flow<AppSettings>
    fun observeApiAlerts(): Flow<List<ApiRenewalAlert>>
    suspend fun getCurrentSettings(): AppSettings
    suspend fun updateTmdbApiKey(apiKey: String)
    suspend fun updateGeminiConfig(apiKey: String, model: String, autoSyncIfOutOfSync: Boolean)
    suspend fun updateSubtitleProviderEnabled(source: SubtitleSource, enabled: Boolean)
    suspend fun updateOpenSubtitlesCredentials(apiKey: String, username: String, password: String)
    suspend fun updateSubDlApiKey(apiKey: String)
    suspend fun updateSubtitleLanguagePriority(languages: List<String>)
    suspend fun updateSubtitleAutomation(autoDownloadOnScan: Boolean, autoDownloadOnPlay: Boolean)
    suspend fun updateSubtitleStyle(fontSizeSp: Float, backgroundOpacity: Float)
    suspend fun updateSubtitleEditOptions(bottomPaddingFraction: Float, showBackgroundBox: Boolean, textColorHex: Long)
    suspend fun updateScanSelectedFoldersOnly(enabled: Boolean)
    suspend fun updateTraktConfig(clientId: String, clientSecret: String, completionThresholdPercent: Int)
    suspend fun updateAppearance(amoledDarkMode: Boolean, dynamicColorEnabled: Boolean)
    suspend fun updateThemeAndGlass(themeMode: ThemeMode, glassIntensity: GlassIntensity)
    suspend fun updateAutoScanOnLaunch(enabled: Boolean)
    suspend fun addLocalFolderUri(uri: String)
    suspend fun removeLocalFolderUri(uri: String)
    suspend fun updateSkipBehavior(buttonsEnabled: Boolean, autoSkipEnabled: Boolean, autoPlayNextEpisode: Boolean)
    suspend fun updateSkipProviderEnabled(source: SkipProviderSource, enabled: Boolean)
    suspend fun updateSkipProviderConfig(
        preferred: SkipProviderSource,
        introDbBaseUrl: String,
        customApiUrl: String,
        apiKey: String
    )
    suspend fun renewServiceApiKey(service: ApiServiceId, primaryKey: String, secondarySecret: String = "")
    suspend fun dismissApiAlert(service: ApiServiceId)
}

interface SkipSegmentRepository {
    fun observeSegmentsForVideo(videoId: Long): Flow<List<SkipSegment>>
    suspend fun resolveAndCacheSegments(video: LocalVideoItem, forceRefresh: Boolean = false): List<SkipSegment>
    suspend fun clearCachedSegments(videoId: Long)
}
