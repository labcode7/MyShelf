package com.localcine.player.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localcine.player.data.local.scanner.LocalMediaScanner
import com.localcine.player.domain.model.HomeFeed
import com.localcine.player.domain.model.ScanState
import com.localcine.player.domain.repository.MediaLibraryRepository
import com.localcine.player.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val feed: HomeFeed = HomeFeed(null, emptyList(), emptyList(), emptyList(), emptyList()),
    val totalLocalCount: Int = 0,
    val hasMediaPermission: Boolean = false,
    val scanState: ScanState = ScanState()
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val mediaLibraryRepository: MediaLibraryRepository,
    private val settingsRepository: SettingsRepository,
    private val localScanner: LocalMediaScanner
) : ViewModel() {

    private val permissionVersion = MutableStateFlow(0)
    private var autoScanTriggered = false

    val uiState: StateFlow<HomeUiState> = combine(
        mediaLibraryRepository.observeHomeFeed(),
        mediaLibraryRepository.observeAllLocalVideos(),
        mediaLibraryRepository.observeScanState(),
        permissionVersion
    ) { feed, allVideos, scanState, _ ->
        HomeUiState(
            feed = feed,
            totalLocalCount = allVideos.size,
            hasMediaPermission = localScanner.hasMediaPermission(),
            scanState = scanState
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = HomeUiState(hasMediaPermission = localScanner.hasMediaPermission())
    )

    init {
        viewModelScope.launch {
            val settings = settingsRepository.getCurrentSettings()
            if (settings.autoScanOnLaunch &&
                !autoScanTriggered &&
                (localScanner.hasMediaPermission() || settings.localFolderUris.isNotEmpty())
            ) {
                autoScanTriggered = true
                runCatching { mediaLibraryRepository.scanLocalLibrary() }
            }
        }
    }

    fun onResumeCheckPermission() {
        val hadPerm = uiState.value.hasMediaPermission
        val nowHasPerm = localScanner.hasMediaPermission()
        permissionVersion.value += 1
        if (!hadPerm && nowHasPerm) {
            scanNow()
        }
    }

    fun addLocalFolderAndScan(uri: String) {
        viewModelScope.launch {
            settingsRepository.addLocalFolderUri(uri)
            scanNow()
        }
    }

    fun scanNow() {
        viewModelScope.launch {
            runCatching { mediaLibraryRepository.scanLocalLibrary() }
        }
    }

    fun removeFromContinueWatching(videoId: Long) {
        viewModelScope.launch {
            mediaLibraryRepository.removeFromContinueWatching(videoId)
        }
    }
}
