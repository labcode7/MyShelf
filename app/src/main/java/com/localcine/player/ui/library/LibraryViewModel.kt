package com.localcine.player.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localcine.player.data.local.scanner.LocalMediaScanner
import com.localcine.player.domain.model.LibraryCatalog
import com.localcine.player.domain.model.LibraryGridItem
import com.localcine.player.domain.model.LibraryItemKind
import com.localcine.player.domain.model.LocalFolderGroup
import com.localcine.player.domain.model.ScanState
import com.localcine.player.domain.repository.MediaLibraryRepository
import com.localcine.player.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class LibrarySegment(val label: String) {
    ALL("All"),
    MOVIES("Movies"),
    TV_SHOWS("TV Shows"),
    FOLDERS("Folders")
}

enum class LibrarySort(val label: String) {
    RECENT("Recently Added"),
    TOP_RATED("Top Rated"),
    TITLE_AZ("A–Z")
}

data class LibraryUiState(
    val query: String = "",
    val segment: LibrarySegment = LibrarySegment.ALL,
    val sort: LibrarySort = LibrarySort.RECENT,
    val filter4kHdr: Boolean = false,
    val filterUnwatched: Boolean = false,
    val selectedGenre: String? = null,
    val availableGenres: List<String> = emptyList(),
    val selectedFolderKey: String? = null,
    val items: List<LibraryGridItem> = emptyList(),
    val folders: List<LocalFolderGroup> = emptyList(),
    val totalVideos: Int = 0,
    val totalBytes: Long = 0L,
    val scanState: ScanState = ScanState(),
    val hasMediaPermission: Boolean = false
)

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val mediaLibraryRepository: MediaLibraryRepository,
    private val settingsRepository: SettingsRepository,
    private val localScanner: LocalMediaScanner
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val segmentFlow = MutableStateFlow(LibrarySegment.ALL)
    private val sortFlow = MutableStateFlow(LibrarySort.RECENT)
    private val filter4kFlow = MutableStateFlow(false)
    private val filterUnwatchedFlow = MutableStateFlow(false)
    private val selectedGenreFlow = MutableStateFlow<String?>(null)
    private val selectedFolderKeyFlow = MutableStateFlow<String?>(null)
    private val permVersion = MutableStateFlow(0)

    private val filterState = combine(
        searchQuery,
        segmentFlow,
        sortFlow,
        filter4kFlow,
        filterUnwatchedFlow
    ) { q, seg, sort, f4k, unwatched ->
        FilterBundle(q, seg, sort, f4k, unwatched)
    }

    private val selectionState = combine(
        selectedFolderKeyFlow,
        selectedGenreFlow,
        permVersion
    ) { folderKey, genre, permVer ->
        Triple(folderKey, genre, permVer)
    }

    val uiState: StateFlow<LibraryUiState> = combine(
        mediaLibraryRepository.observeLibraryCatalog(),
        mediaLibraryRepository.observeScanState(),
        filterState,
        selectionState
    ) { catalog: LibraryCatalog, scanState: ScanState, filters: FilterBundle, selection: Triple<String?, String?, Int> ->
        val folderKey = selection.first
        val requestedGenre = selection.second
        val folderVideoIds = folderKey?.let { key ->
            catalog.folders.firstOrNull { it.key == key }?.videoIds?.toSet()
        }

        val segmentItems = catalog.items
            .filter { item ->
                when (filters.segment) {
                    LibrarySegment.ALL -> true
                    LibrarySegment.MOVIES -> item.kind == LibraryItemKind.MOVIE
                    LibrarySegment.TV_SHOWS -> item.kind == LibraryItemKind.SHOW
                    LibrarySegment.FOLDERS -> true
                }
            }
            .filter { item ->
                folderVideoIds == null || item.videoIds.any { it in folderVideoIds }
            }

        // Dynamically compute only non-empty genres present in the user's matched library
        val availableGenres = segmentItems
            .flatMap { it.genres }
            .groupingBy { it }
            .eachCount()
            .entries
            .filter { it.value > 0 }
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key }

        val activeGenre = requestedGenre?.takeIf { it in availableGenres }

        val filtered = segmentItems
            .filter { item ->
                activeGenre == null || item.genres.any { it.equals(activeGenre, ignoreCase = true) }
            }
            .filter { item ->
                filters.query.isBlank() || item.title.contains(filters.query, ignoreCase = true)
            }
            .filter { item -> !filters.filter4kHdr || item.is4kHdr }
            .filter { item -> !filters.filterUnwatched || !item.isWatched }
            .let { list ->
                when (filters.sort) {
                    LibrarySort.RECENT -> list.sortedByDescending { it.dateAddedSec }
                    LibrarySort.TOP_RATED -> list.sortedByDescending { it.rating ?: 0.0 }
                    LibrarySort.TITLE_AZ -> list.sortedBy { it.title.lowercase() }
                }
            }

        LibraryUiState(
            query = filters.query,
            segment = filters.segment,
            sort = filters.sort,
            filter4kHdr = filters.filter4kHdr,
            filterUnwatched = filters.filterUnwatched,
            selectedGenre = activeGenre,
            availableGenres = availableGenres,
            selectedFolderKey = folderKey,
            items = filtered,
            folders = catalog.folders,
            totalVideos = catalog.totalVideos,
            totalBytes = catalog.totalBytes,
            scanState = scanState,
            hasMediaPermission = localScanner.hasMediaPermission()
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = LibraryUiState(hasMediaPermission = localScanner.hasMediaPermission())
    )

    fun setQuery(value: String) {
        searchQuery.value = value
    }

    fun setSegment(segment: LibrarySegment) {
        segmentFlow.value = segment
        if (segment != LibrarySegment.FOLDERS) {
            selectedFolderKeyFlow.value = null
        }
    }

    fun cycleSort() {
        val entries = LibrarySort.entries
        sortFlow.value = entries[(sortFlow.value.ordinal + 1) % entries.size]
    }

    fun toggle4kHdr() {
        filter4kFlow.value = !filter4kFlow.value
    }

    fun toggleUnwatched() {
        filterUnwatchedFlow.value = !filterUnwatchedFlow.value
    }

    fun toggleGenre(genre: String) {
        selectedGenreFlow.value = if (selectedGenreFlow.value.equals(genre, ignoreCase = true)) {
            null
        } else {
            genre
        }
    }

    fun clearGenre() {
        selectedGenreFlow.value = null
    }

    fun selectFolder(folderKey: String?) {
        selectedFolderKeyFlow.value = folderKey
    }

    fun refreshPermissionState() {
        permVersion.value += 1
    }

    fun addLocalFolderAndScan(uri: String) {
        viewModelScope.launch {
            settingsRepository.addLocalFolderUri(uri)
            scanLibrary()
        }
    }

    fun scanLibrary() {
        viewModelScope.launch {
            runCatching { mediaLibraryRepository.scanLocalLibrary() }
        }
    }
}

private data class FilterBundle(
    val query: String,
    val segment: LibrarySegment,
    val sort: LibrarySort,
    val filter4kHdr: Boolean,
    val filterUnwatched: Boolean
)
