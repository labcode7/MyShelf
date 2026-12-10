package com.localcine.player.ui.details

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localcine.player.domain.model.EpisodeItem
import com.localcine.player.domain.model.LocalVideoItem
import com.localcine.player.domain.model.MovieItem
import com.localcine.player.domain.model.TmdbManualSearchCandidate
import com.localcine.player.domain.model.TvShowItem
import com.localcine.player.domain.repository.MediaLibraryRepository
import com.localcine.player.domain.repository.TraktRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MovieDetailsUiState(
    val movie: MovieItem? = null,
    val fixMatchResults: List<TmdbManualSearchCandidate> = emptyList(),
    val isSearchingFixMatch: Boolean = false
)

data class ShowDetailsUiState(
    val show: TvShowItem? = null,
    val selectedSeason: Int = 1,
    val seasons: List<Int> = emptyList(),
    val episodesInSelectedSeason: List<EpisodeItem> = emptyList(),
    val nextPlayableEpisode: EpisodeItem? = null,
    val fixMatchResults: List<TmdbManualSearchCandidate> = emptyList(),
    val isSearchingFixMatch: Boolean = false
)

data class LocalVideoDetailsUiState(
    val video: LocalVideoItem? = null,
    val manualSearchResults: List<TmdbManualSearchCandidate> = emptyList(),
    val isSearchingManual: Boolean = false
)

@HiltViewModel
class MovieDetailsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val mediaLibraryRepository: MediaLibraryRepository,
    private val traktRepository: TraktRepository
) : ViewModel() {

    private val tmdbId: Long = checkNotNull(savedStateHandle["tmdbId"])
    private val fixMatchResults = MutableStateFlow<List<TmdbManualSearchCandidate>>(emptyList())
    private val searchingFixMatch = MutableStateFlow(false)

    val uiState: StateFlow<MovieDetailsUiState> = combine(
        mediaLibraryRepository.observeMovieDetails(tmdbId),
        fixMatchResults,
        searchingFixMatch
    ) { movie, results, searching ->
        MovieDetailsUiState(
            movie = movie,
            fixMatchResults = results,
            isSearchingFixMatch = searching
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = MovieDetailsUiState()
    )

    fun toggleWatched() {
        val video = uiState.value.movie?.localVideo ?: return
        viewModelScope.launch {
            traktRepository.toggleWatchedAndSync(video.id, !video.isWatchedTrakt)
        }
    }

    fun searchFixMatch(query: String) {
        viewModelScope.launch {
            searchingFixMatch.value = true
            fixMatchResults.value = mediaLibraryRepository.searchTmdbForManualMatch(query)
            searchingFixMatch.value = false
        }
    }

    fun applyFixMatch(candidate: TmdbManualSearchCandidate, onDone: () -> Unit) {
        val video = uiState.value.movie?.localVideo ?: return
        viewModelScope.launch {
            mediaLibraryRepository.applyManualTmdbMatch(video.id, candidate)
            fixMatchResults.value = emptyList()
            onDone()
        }
    }

    fun unmatchCurrentMovie(onDone: () -> Unit) {
        val video = uiState.value.movie?.localVideo ?: return
        viewModelScope.launch {
            mediaLibraryRepository.unmatchVideo(video.id)
            onDone()
        }
    }
}

@HiltViewModel
class ShowDetailsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val mediaLibraryRepository: MediaLibraryRepository,
    private val traktRepository: TraktRepository
) : ViewModel() {

    private val tmdbId: Long = checkNotNull(savedStateHandle["tmdbId"])
    private val selectedSeasonOverride = MutableStateFlow<Int?>(null)
    private val fixMatchResults = MutableStateFlow<List<TmdbManualSearchCandidate>>(emptyList())
    private val searchingFixMatch = MutableStateFlow(false)

    val uiState: StateFlow<ShowDetailsUiState> = combine(
        mediaLibraryRepository.observeTvShowDetails(tmdbId),
        mediaLibraryRepository.observeShowEpisodes(tmdbId),
        selectedSeasonOverride,
        fixMatchResults,
        searchingFixMatch
    ) { show, allEpisodes, overrideSeason, results, searching ->
        val seasons = allEpisodes.map { it.seasonNumber }.distinct().sorted()
        val activeSeason = overrideSeason?.takeIf { it in seasons }
            ?: seasons.firstOrNull()
            ?: 1
        val seasonEpisodes = allEpisodes.filter { it.seasonNumber == activeSeason }
        val nextUp = allEpisodes.firstOrNull { ep ->
            ep.localVideo != null && !ep.localVideo.isWatchedTrakt
        } ?: allEpisodes.firstOrNull { it.localVideo != null }

        ShowDetailsUiState(
            show = show,
            selectedSeason = activeSeason,
            seasons = seasons,
            episodesInSelectedSeason = seasonEpisodes,
            nextPlayableEpisode = nextUp,
            fixMatchResults = results,
            isSearchingFixMatch = searching
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ShowDetailsUiState()
    )

    fun selectSeason(season: Int) {
        selectedSeasonOverride.value = season
    }

    fun toggleEpisodeWatched(videoId: Long, currentlyWatched: Boolean) {
        viewModelScope.launch {
            traktRepository.toggleWatchedAndSync(videoId, !currentlyWatched)
        }
    }

    fun searchFixMatch(query: String) {
        viewModelScope.launch {
            searchingFixMatch.value = true
            fixMatchResults.value = mediaLibraryRepository.searchTmdbForManualMatch(query)
            searchingFixMatch.value = false
        }
    }

    fun applyFixMatch(candidate: TmdbManualSearchCandidate, onDone: () -> Unit) {
        val localVideos = uiState.value.episodesInSelectedSeason.mapNotNull { it.localVideo }
        viewModelScope.launch {
            localVideos.forEach { mediaLibraryRepository.applyManualTmdbMatch(it.id, candidate) }
            fixMatchResults.value = emptyList()
            onDone()
        }
    }

    fun unmatchCurrentShow(onDone: () -> Unit) {
        val localVideos = uiState.value.episodesInSelectedSeason.mapNotNull { it.localVideo }
        viewModelScope.launch {
            localVideos.forEach { mediaLibraryRepository.unmatchVideo(it.id) }
            onDone()
        }
    }
}

@HiltViewModel
class LocalVideoDetailsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val mediaLibraryRepository: MediaLibraryRepository,
    private val traktRepository: TraktRepository
) : ViewModel() {

    private val videoId: Long = checkNotNull(savedStateHandle["videoId"])
    private val searchResults = MutableStateFlow<List<TmdbManualSearchCandidate>>(emptyList())
    private val searching = MutableStateFlow(false)

    val uiState: StateFlow<LocalVideoDetailsUiState> = combine(
        mediaLibraryRepository.observeVideoById(videoId),
        searchResults,
        searching
    ) { video, results, isBusy ->
        LocalVideoDetailsUiState(
            video = video,
            manualSearchResults = results,
            isSearchingManual = isBusy
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = LocalVideoDetailsUiState()
    )

    fun toggleWatched() {
        val video = uiState.value.video ?: return
        viewModelScope.launch {
            traktRepository.toggleWatchedAndSync(video.id, !video.isWatchedTrakt)
        }
    }

    fun searchManualMatch(query: String) {
        viewModelScope.launch {
            searching.value = true
            searchResults.value = mediaLibraryRepository.searchTmdbForManualMatch(query)
            searching.value = false
        }
    }

    fun applyManualMatch(candidate: TmdbManualSearchCandidate) {
        viewModelScope.launch {
            mediaLibraryRepository.applyManualTmdbMatch(videoId, candidate)
            searchResults.value = emptyList()
        }
    }

    fun markAsNotMedia(onDone: () -> Unit) {
        viewModelScope.launch {
            mediaLibraryRepository.markVideoAsNotMedia(videoId, hidden = true)
            onDone()
        }
    }
}
