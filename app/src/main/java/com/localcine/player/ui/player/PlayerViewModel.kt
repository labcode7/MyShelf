package com.localcine.player.ui.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import com.localcine.player.domain.model.AiSyncState
import com.localcine.player.domain.model.LocalSubtitleTrack
import com.localcine.player.domain.model.LocalVideoItem
import com.localcine.player.domain.model.MediaType
import com.localcine.player.domain.model.SkipSegment
import com.localcine.player.domain.model.SkipSegmentType
import com.localcine.player.domain.model.SubtitleCandidate
import com.localcine.player.domain.model.SubtitleStyleConfig
import com.localcine.player.domain.model.TraktPlaybackStatus
import com.localcine.player.domain.model.TraktScrobbleAction
import com.localcine.player.domain.repository.MediaLibraryRepository
import com.localcine.player.domain.repository.SettingsRepository
import com.localcine.player.domain.repository.SkipSegmentRepository
import com.localcine.player.domain.repository.SubtitleRepository
import com.localcine.player.domain.repository.TraktRepository
import com.localcine.player.domain.skip.SkipSegmentMatcher
import com.localcine.player.domain.subtitle.SrtParser
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

enum class VideoAspectMode(val label: String, val resizeMode: Int) {
    FIT("Fit", AspectRatioFrameLayout.RESIZE_MODE_FIT),
    FILL("Fill", AspectRatioFrameLayout.RESIZE_MODE_FILL),
    ZOOM("Zoom", AspectRatioFrameLayout.RESIZE_MODE_ZOOM)
}

data class PlayerUiState(
    val video: LocalVideoItem? = null,
    val displayTitle: String = "",
    val subtitleLine: String = "",
    val storageLocation: String = LocalVideoItem.STORAGE_DEVICE,
    val pauseBackdropUrl: String? = null,
    val pausePosterUrl: String? = null,
    val pauseOverview: String = "",
    val videoAspectRatio: Float = 16f / 9f,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val aspectMode: VideoAspectMode = VideoAspectMode.FIT,
    val localSubtitles: List<LocalSubtitleTrack> = emptyList(),
    val onlineCandidates: List<SubtitleCandidate> = emptyList(),
    val isSearchingOnlineSubtitles: Boolean = false,
    val subtitleSearchError: String? = null,
    val aiSyncState: AiSyncState = AiSyncState.Idle,
    val autoSyncIfOutOfSync: Boolean = false,
    val subtitleStyle: SubtitleStyleConfig = SubtitleStyleConfig(),
    val traktStatus: TraktPlaybackStatus = TraktPlaybackStatus(),
    val activeSkipSegment: SkipSegment? = null,
    val autoSkipRemainingSec: Int? = null,
    val nextEpisode: LocalVideoItem? = null,
    val autoPlayNextEpisodeAfterCredits: Boolean = true
)

@OptIn(UnstableApi::class)
@HiltViewModel
class PlayerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    savedStateHandle: SavedStateHandle,
    private val mediaLibraryRepository: MediaLibraryRepository,
    private val subtitleRepository: SubtitleRepository,
    private val skipSegmentRepository: SkipSegmentRepository,
    private val traktRepository: TraktRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val videoId: Long = checkNotNull(savedStateHandle["videoId"])

    val exoPlayer: ExoPlayer = ExoPlayer.Builder(context).build()

    private val isPlayingFlow = MutableStateFlow(false)
    private val positionMsFlow = MutableStateFlow(0L)
    private val durationMsFlow = MutableStateFlow(0L)
    private val playbackSpeedFlow = MutableStateFlow(1.0f)
    private val aspectModeFlow = MutableStateFlow(VideoAspectMode.FIT)
    private val videoAspectRatioFlow = MutableStateFlow(16f / 9f)
    private val onlineCandidatesFlow = MutableStateFlow<List<SubtitleCandidate>>(emptyList())
    private val searchingSubsFlow = MutableStateFlow(false)
    private val subtitleErrorFlow = MutableStateFlow<String?>(null)
    private val aiSyncStateFlow = MutableStateFlow<AiSyncState>(AiSyncState.Idle)
    private val traktStatusFlow = MutableStateFlow(TraktPlaybackStatus())
    private val dismissedSegmentIdsFlow = MutableStateFlow<Set<Long>>(emptySet())
    private val autoSkipRemainingFlow = MutableStateFlow<Int?>(null)
    private val nextEpisodeFlow = MutableStateFlow<LocalVideoItem?>(null)
    private val pauseArtworkFlow = MutableStateFlow<Triple<String?, String?, String>>(Triple(null, null, ""))
    private val _nextEpisodeNavigationEvent = MutableSharedFlow<Long>(extraBufferCapacity = 1)
    val nextEpisodeNavigationEvent: SharedFlow<Long> = _nextEpisodeNavigationEvent.asSharedFlow()

    private var loadedMediaOnce = false
    private var lastLoadedSubtitleSignature: String? = null
    private var completionScrobbledThisSession = false
    private var lastAutoSyncAttemptedSubId: Long? = null
    private var progressTickerJob: Job? = null
    private var autoSkipJob: Job? = null
    private var autoSkipTargetSegmentId: Long? = null
    private var canceledAutoSkipSegmentIds = mutableSetOf<Long>()

    private val baseState = combine(
        mediaLibraryRepository.observeVideoById(videoId),
        subtitleRepository.observeSubtitlesForVideo(videoId),
        settingsRepository.observeSettings(),
        isPlayingFlow,
        positionMsFlow
    ) { video, subs, settings, playing, pos ->
        Tuple5(video, subs, settings, playing, pos)
    }

    private val controlState = combine(
        durationMsFlow,
        playbackSpeedFlow,
        aspectModeFlow,
        onlineCandidatesFlow,
        searchingSubsFlow
    ) { dur, speed, aspect, candidates, searching ->
        Tuple5(dur, speed, aspect, candidates, searching)
    }

    private val auxState = combine(
        subtitleErrorFlow,
        aiSyncStateFlow,
        traktStatusFlow,
        skipSegmentRepository.observeSegmentsForVideo(videoId),
        dismissedSegmentIdsFlow
    ) { subErr, aiSync, trakt, segments, dismissed ->
        Tuple5(subErr, aiSync, trakt, segments, dismissed)
    }

    private val skipUiFlow = combine(
        autoSkipRemainingFlow,
        nextEpisodeFlow,
        videoAspectRatioFlow,
        pauseArtworkFlow
    ) { rem, nextEp, aspect, art -> Quad4(rem, nextEp, aspect, art) }

    val uiState: StateFlow<PlayerUiState> = combine(
        baseState,
        controlState,
        auxState,
        skipUiFlow
    ) { base, ctrl, aux, skipUi ->
        val video = base.a
        val settings = base.c
        val positionMs = base.e
        val title = video?.parsed?.title.orEmpty()
        val subLine = if (video != null) {
            if (video.mediaType == MediaType.EPISODE && video.seasonNumber != null && video.episodeNumber != null) {
                "S%02d • E%02d".format(video.seasonNumber, video.episodeNumber)
            } else {
                listOfNotNull(video.parsed.year?.toString(), video.parsed.quality).joinToString(" • ")
            }
        } else ""

        val activeSkip = if (settings.skipButtonsEnabled) {
            SkipSegmentMatcher.findActiveSegment(aux.d, positionMs, aux.e)
        } else {
            null
        }

        PlayerUiState(
            video = video,
            displayTitle = title,
            subtitleLine = subLine,
            storageLocation = video?.storageLocation ?: LocalVideoItem.STORAGE_DEVICE,
            pauseBackdropUrl = skipUi.d.first ?: video?.localFrameUrl,
            pausePosterUrl = skipUi.d.second,
            pauseOverview = skipUi.d.third,
            videoAspectRatio = skipUi.c,
            isPlaying = base.d,
            positionMs = positionMs,
            durationMs = ctrl.a,
            playbackSpeed = ctrl.b,
            aspectMode = ctrl.c,
            localSubtitles = base.b,
            onlineCandidates = ctrl.d,
            isSearchingOnlineSubtitles = ctrl.e,
            subtitleSearchError = aux.a,
            aiSyncState = aux.b,
            autoSyncIfOutOfSync = settings.autoSyncIfOutOfSync,
            subtitleStyle = SubtitleStyleConfig(
                fontSizeSp = settings.subtitleFontSizeSp,
                bottomPaddingFraction = settings.subtitleBottomPaddingFraction,
                backgroundOpacity = settings.subtitleBackgroundOpacity,
                showBackgroundBox = settings.subtitleShowBackgroundBox,
                textColorHex = settings.subtitleTextColorHex
            ),
            traktStatus = aux.c,
            activeSkipSegment = activeSkip,
            autoSkipRemainingSec = skipUi.a,
            nextEpisode = skipUi.b,
            autoPlayNextEpisodeAfterCredits = settings.autoPlayNextEpisodeAfterCredits
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = PlayerUiState()
    )

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            isPlayingFlow.value = isPlaying
            val action = if (isPlaying) TraktScrobbleAction.START else TraktScrobbleAction.PAUSE
            sendTraktScrobble(action)
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                val ratio = (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) / videoSize.height.toFloat()
                if (ratio in 1.0f..2.6f) {
                    videoAspectRatioFlow.value = ratio
                }
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val dur = exoPlayer.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
            if (dur > 0L) durationMsFlow.value = dur

            if (playbackState == Player.STATE_ENDED) {
                sendTraktScrobble(TraktScrobbleAction.STOP, forcedProgress = 100f)
            }
        }
    }

    init {
        exoPlayer.addListener(playerListener)
        initializePlayback()
        startProgressTicker()
    }

    private fun initializePlayback() {
        viewModelScope.launch {
            val video = mediaLibraryRepository.getVideoById(videoId) ?: return@launch
            val settings = settingsRepository.getCurrentSettings()

            var subs = subtitleRepository.observeSubtitlesForVideo(videoId).first()
            if (subs.isEmpty() && settings.autoDownloadSubtitlesOnPlay) {
                subtitleRepository.autoDownloadBestSubtitleIfMissing(videoId)
                subs = subtitleRepository.observeSubtitlesForVideo(videoId).first()
            }

            val activeSub = subs.firstOrNull { it.isActive }
            applyMediaItem(video, activeSub, seekPositionMs = video.lastPositionMs)
            loadedMediaOnce = true

            // Resolve skip segments (local cache first, then configured providers) & next local episode
            launch { nextEpisodeFlow.value = mediaLibraryRepository.getNextEpisodeVideo(video) }
            launch { skipSegmentRepository.resolveAndCacheSegments(video) }
            launch {
                val movieId = video.tmdbMovieId
                val showId = video.tmdbTvShowId
                when {
                    movieId != null -> {
                        val m = mediaLibraryRepository.observeMovieDetails(movieId).first()
                        if (m != null) {
                            pauseArtworkFlow.value = Triple(m.backdropUrl ?: video.localFrameUrl, m.posterUrl, m.overview)
                        }
                    }
                    showId != null -> {
                        val s = mediaLibraryRepository.observeTvShowDetails(showId).first()
                        if (s != null) {
                            pauseArtworkFlow.value = Triple(s.backdropUrl ?: video.localFrameUrl, s.posterUrl, s.overview)
                        }
                    }
                    else -> {
                        pauseArtworkFlow.value = Triple(video.localFrameUrl, null, "")
                    }
                }
            }

            // Optional automated AI Sync if toggled in Settings and subtitle hasn't been synced yet
            if (settings.autoSyncIfOutOfSync &&
                activeSub != null &&
                !activeSub.isAiSynced &&
                settings.geminiApiKey.isNotBlank() &&
                lastAutoSyncAttemptedSubId != activeSub.id
            ) {
                lastAutoSyncAttemptedSubId = activeSub.id
                runAiAutoSync(activeSub.id)
            }

            // React to future active subtitle changes or offset adjustments
            subtitleRepository.observeSubtitlesForVideo(videoId).collect { latestSubs ->
                if (!loadedMediaOnce) return@collect
                val latestActive = latestSubs.firstOrNull { it.isActive }
                val sig = latestActive?.let { "${it.id}:${it.filePath}:${it.offsetMs}:${it.isAiSynced}" } ?: "none"
                if (sig != lastLoadedSubtitleSignature) {
                    val resumeAt = exoPlayer.currentPosition.coerceAtLeast(0L)
                    val latestVideo = mediaLibraryRepository.getVideoById(videoId) ?: video
                    applyMediaItem(latestVideo, latestActive, seekPositionMs = resumeAt)
                }
            }
        }
    }

    private suspend fun applyMediaItem(
        video: LocalVideoItem,
        activeSub: LocalSubtitleTrack?,
        seekPositionMs: Long
    ) {
        val signature = activeSub?.let { "${it.id}:${it.filePath}:${it.offsetMs}:${it.isAiSynced}" } ?: "none"
        lastLoadedSubtitleSignature = signature

        val subtitleConfig = activeSub?.let { buildSubtitleConfig(it) }
        val mediaItemBuilder = MediaItem.Builder()
            .setUri(Uri.parse(video.uri))
        if (subtitleConfig != null) {
            mediaItemBuilder.setSubtitleConfigurations(listOf(subtitleConfig))
        }

        val wasPlaying = if (loadedMediaOnce) exoPlayer.playWhenReady else true
        exoPlayer.setMediaItem(mediaItemBuilder.build(), seekPositionMs)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = wasPlaying
    }

    private suspend fun buildSubtitleConfig(track: LocalSubtitleTrack): MediaItem.SubtitleConfiguration? =
        withContext(Dispatchers.IO) {
            val mimeType = when (track.format.lowercase()) {
                "vtt" -> MimeTypes.TEXT_VTT
                "ass", "ssa" -> MimeTypes.TEXT_SSA
                else -> MimeTypes.APPLICATION_SUBRIP
            }

            val uri: Uri = if (track.offsetMs != 0L && (track.format.equals("srt", true) || track.format.equals("vtt", true))) {
                val shiftedFile = createOffsetAdjustedSrt(track)
                if (shiftedFile != null) Uri.fromFile(shiftedFile) else Uri.parse(track.filePath)
            } else {
                if (track.filePath.startsWith("content://")) {
                    Uri.parse(track.filePath)
                } else {
                    Uri.fromFile(File(track.filePath))
                }
            }

            MediaItem.SubtitleConfiguration.Builder(uri)
                .setMimeType(mimeType)
                .setLanguage(track.languageCode)
                .setLabel(track.label)
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
        }

    private fun createOffsetAdjustedSrt(track: LocalSubtitleTrack): File? {
        return runCatching {
            val rawBytes = if (track.filePath.startsWith("content://")) {
                context.contentResolver.openInputStream(Uri.parse(track.filePath))?.use { it.readBytes() }
            } else {
                File(track.filePath).takeIf { it.exists() }?.readBytes()
            } ?: return null

            val cues = SrtParser.parse(SrtParser.decodeTextWithArabicSupport(rawBytes))
            if (cues.isEmpty()) return null
            val shifted = SrtParser.shiftByOffset(cues, track.offsetMs)
            val cacheDir = File(context.cacheDir, "sub_shifted").apply { mkdirs() }
            val outFile = File(cacheDir, "sub_${track.id}_${track.offsetMs}.srt")
            outFile.writeText(SrtParser.format(shifted), Charsets.UTF_8)
            outFile
        }.getOrNull()
    }

    private fun startProgressTicker() {
        progressTickerJob?.cancel()
        progressTickerJob = viewModelScope.launch {
            var ticks = 0
            while (isActive) {
                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                val dur = exoPlayer.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
                positionMsFlow.value = pos
                if (dur > 0L) durationMsFlow.value = dur

                if (exoPlayer.isPlaying && dur > 0L) {
                    val settings = settingsRepository.getCurrentSettings()
                    val progressPct = (pos.toFloat() / dur.toFloat()) * 100f
                    val threshold = settings.traktCompletionThresholdPercent
                    if (progressPct >= threshold && !completionScrobbledThisSession) {
                        completionScrobbledThisSession = true
                        sendTraktScrobble(TraktScrobbleAction.STOP, forcedProgress = progressPct)
                    }
                    if (ticks % 5 == 0) {
                        mediaLibraryRepository.updatePlaybackProgress(videoId, pos, dur)
                    }
                    evaluateAutoSkip(pos, settings.autoSkipEnabled, settings.autoSkipCountdownSec)
                } else {
                    cancelAutoSkipTimerOnly()
                }
                ticks++
                delay(1_000L)
            }
        }
    }

    private fun evaluateAutoSkip(positionMs: Long, autoSkipEnabled: Boolean, countdownSec: Int) {
        val currentActive = uiState.value.activeSkipSegment
        if (!autoSkipEnabled || currentActive == null || currentActive.id in canceledAutoSkipSegmentIds) {
            if (autoSkipTargetSegmentId != null && currentActive?.id != autoSkipTargetSegmentId) {
                cancelAutoSkipTimerOnly()
            }
            return
        }
        if (autoSkipTargetSegmentId == currentActive.id && autoSkipJob?.isActive == true) return

        autoSkipJob?.cancel()
        autoSkipTargetSegmentId = currentActive.id
        autoSkipJob = viewModelScope.launch {
            for (remaining in countdownSec downTo 1) {
                autoSkipRemainingFlow.value = remaining
                delay(1_000L)
                val latest = uiState.value.activeSkipSegment
                if (latest == null || latest.id != currentActive.id || latest.id in canceledAutoSkipSegmentIds) {
                    autoSkipRemainingFlow.value = null
                    autoSkipTargetSegmentId = null
                    return@launch
                }
            }
            autoSkipRemainingFlow.value = null
            autoSkipTargetSegmentId = null
            skipActiveSegment()
        }
    }

    private fun cancelAutoSkipTimerOnly() {
        autoSkipJob?.cancel()
        autoSkipJob = null
        autoSkipTargetSegmentId = null
        autoSkipRemainingFlow.value = null
    }

    fun cancelAutoSkip() {
        uiState.value.activeSkipSegment?.let { canceledAutoSkipSegmentIds.add(it.id) }
        cancelAutoSkipTimerOnly()
    }

    fun dismissActiveSegment() {
        val segment = uiState.value.activeSkipSegment ?: return
        dismissedSegmentIdsFlow.value = dismissedSegmentIdsFlow.value + segment.id
        cancelAutoSkipTimerOnly()
    }

    fun skipActiveSegment() {
        val segment = uiState.value.activeSkipSegment ?: return
        dismissedSegmentIdsFlow.value = dismissedSegmentIdsFlow.value + segment.id
        cancelAutoSkipTimerOnly()

        val nextEp = uiState.value.nextEpisode
        if (segment.type == SkipSegmentType.CREDITS &&
            nextEp != null &&
            uiState.value.autoPlayNextEpisodeAfterCredits
        ) {
            _nextEpisodeNavigationEvent.tryEmit(nextEp.id)
        } else {
            seekTo(segment.endMs)
        }
    }

    private fun sendTraktScrobble(action: TraktScrobbleAction, forcedProgress: Float? = null) {
        viewModelScope.launch {
            val video = mediaLibraryRepository.getVideoById(videoId) ?: return@launch
            val dur = exoPlayer.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: video.durationMs
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            val pct = forcedProgress ?: if (dur > 0L) (pos.toFloat() / dur.toFloat()) * 100f else 0f
            val status = traktRepository.scrobble(video, action, pct)
            traktStatusFlow.value = status
        }
    }

    fun togglePlayPause() {
        if (exoPlayer.isPlaying) {
            exoPlayer.pause()
        } else {
            exoPlayer.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val dur = exoPlayer.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: Long.MAX_VALUE
        val clamped = positionMs.coerceIn(0L, dur)
        exoPlayer.seekTo(clamped)
        positionMsFlow.value = clamped
    }

    fun seekRelative(deltaMs: Long) {
        seekTo(exoPlayer.currentPosition + deltaMs)
    }

    fun setPlaybackSpeed(speed: Float) {
        val safe = speed.coerceIn(0.5f, 2.5f)
        exoPlayer.setPlaybackSpeed(safe)
        playbackSpeedFlow.value = safe
    }

    fun cycleAspectMode() {
        val all = VideoAspectMode.entries
        val next = all[(aspectModeFlow.value.ordinal + 1) % all.size]
        aspectModeFlow.value = next
    }

    fun selectLocalSubtitle(subtitleId: Long?) {
        viewModelScope.launch {
            subtitleRepository.setActiveSubtitle(videoId, subtitleId)
        }
    }

    fun adjustSubtitleOffset(subtitleId: Long, deltaMs: Long, reset: Boolean = false) {
        viewModelScope.launch {
            val current = uiState.value.localSubtitles.firstOrNull { it.id == subtitleId } ?: return@launch
            val newOffset = if (reset) 0L else current.offsetMs + deltaMs
            subtitleRepository.updateSubtitleOffset(subtitleId, newOffset)
        }
    }

    fun searchOnlineSubtitles() {
        if (searchingSubsFlow.value) return
        viewModelScope.launch {
            searchingSubsFlow.value = true
            subtitleErrorFlow.value = null
            runCatching {
                subtitleRepository.searchOnlineSubtitles(videoId)
            }.onSuccess { candidates ->
                onlineCandidatesFlow.value = candidates
                if (candidates.isEmpty()) {
                    subtitleErrorFlow.value = "No matching subtitles found across enabled providers."
                }
            }.onFailure { ex ->
                subtitleErrorFlow.value = ex.message ?: "Subtitle search failed."
            }
            searchingSubsFlow.value = false
        }
    }

    fun downloadAndApplyCandidate(candidate: SubtitleCandidate) {
        viewModelScope.launch {
            searchingSubsFlow.value = true
            subtitleErrorFlow.value = null
            runCatching {
                subtitleRepository.downloadAndAttachSubtitle(videoId, candidate)
            }.onFailure { ex ->
                subtitleErrorFlow.value = ex.message ?: "Subtitle download failed."
            }
            searchingSubsFlow.value = false
        }
    }

    fun runAiAutoSync(subtitleId: Long) {
        if (aiSyncStateFlow.value is AiSyncState.Running) return
        viewModelScope.launch {
            aiSyncStateFlow.value = AiSyncState.Running("Extracting dialogue audio segments & aligning with Gemini...")
            runCatching {
                subtitleRepository.runAiAutoSync(videoId, subtitleId)
            }.onSuccess { result ->
                aiSyncStateFlow.value = AiSyncState.Success(result)
            }.onFailure { ex ->
                aiSyncStateFlow.value = AiSyncState.Error(ex.message ?: "Gemini AI Auto-Sync failed.")
            }
        }
    }

    fun revertToOriginalSubtitle(subtitleId: Long) {
        viewModelScope.launch {
            runCatching {
                subtitleRepository.revertAiSyncedSubtitle(subtitleId)
            }.onSuccess {
                aiSyncStateFlow.value = AiSyncState.Idle
            }.onFailure { ex ->
                aiSyncStateFlow.value = AiSyncState.Error(ex.message ?: "Could not revert subtitle.")
            }
        }
    }

    fun setAutoSyncIfOutOfSync(enabled: Boolean) {
        viewModelScope.launch {
            val s = settingsRepository.getCurrentSettings()
            settingsRepository.updateGeminiConfig(s.geminiApiKey, s.geminiModel, enabled)
        }
    }

    fun updateSubtitleStyle(fontSizeSp: Float, backgroundOpacity: Float) {
        viewModelScope.launch {
            settingsRepository.updateSubtitleStyle(fontSizeSp, backgroundOpacity)
        }
    }

    fun updateSubtitleEditOptions(
        bottomPaddingFraction: Float,
        showBackgroundBox: Boolean,
        textColorHex: Long
    ) {
        viewModelScope.launch {
            settingsRepository.updateSubtitleEditOptions(
                bottomPaddingFraction = bottomPaddingFraction,
                showBackgroundBox = showBackgroundBox,
                textColorHex = textColorHex
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        progressTickerJob?.cancel()
        val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
        val dur = exoPlayer.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
        // Persist final position and send STOP scrobble synchronously-safe via non-blocking cleanup
        val currentVideo = uiState.value.video
        exoPlayer.removeListener(playerListener)
        exoPlayer.release()
        if (currentVideo != null && dur > 0L) {
            kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                mediaLibraryRepository.updatePlaybackProgress(videoId, pos, dur)
                val pct = (pos.toFloat() / dur.toFloat()) * 100f
                traktRepository.scrobble(currentVideo, TraktScrobbleAction.STOP, pct)
            }
        }
    }
}

private data class Tuple5<A, B, C, D, E>(val a: A, val b: B, val c: C, val d: D, val e: E)
private data class Quad4<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
