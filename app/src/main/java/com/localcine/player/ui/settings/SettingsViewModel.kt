package com.localcine.player.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localcine.player.domain.model.ApiRenewalAlert
import com.localcine.player.domain.model.ApiServiceId
import com.localcine.player.domain.model.AppSettings
import com.localcine.player.domain.model.GlassIntensity
import com.localcine.player.domain.model.SubtitleSource
import com.localcine.player.domain.model.ThemeMode
import com.localcine.player.domain.model.TraktAuthState
import com.localcine.player.domain.repository.MediaLibraryRepository
import com.localcine.player.domain.repository.SettingsRepository
import com.localcine.player.domain.repository.TraktRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val traktAuth: TraktAuthState = TraktAuthState(),
    val pendingTraktQueueCount: Int = 0,
    val apiAlerts: List<ApiRenewalAlert> = emptyList(),
    val statusMessage: String? = null,
    val isBusy: Boolean = false
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val mediaLibraryRepository: MediaLibraryRepository,
    private val traktRepository: TraktRepository
) : ViewModel() {

    private val statusMessage = MutableStateFlow<String?>(null)
    private val isBusy = MutableStateFlow(false)

    private val coreFlow = combine(
        settingsRepository.observeSettings(),
        traktRepository.observeAuthState(),
        traktRepository.observePendingQueueCount()
    ) { settings, auth, pending ->
        Triple(settings, auth, pending)
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        coreFlow,
        settingsRepository.observeApiAlerts(),
        statusMessage,
        isBusy
    ) { core, alerts, msg, busy ->
        SettingsUiState(
            settings = core.first,
            traktAuth = core.second,
            pendingTraktQueueCount = core.third,
            apiAlerts = alerts,
            statusMessage = msg,
            isBusy = busy
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SettingsUiState()
    )

    fun scanNow() = viewModelScope.launch {
        isBusy.value = true
        runCatching { mediaLibraryRepository.scanLocalLibrary() }
            .onSuccess { summary ->
                statusMessage.value = "Indexed ${summary.totalVideosFound} local videos."
            }
            .onFailure { statusMessage.value = it.message ?: "Scan failed" }
        isBusy.value = false
    }

    fun addLocalFolder(uri: Uri) = viewModelScope.launch {
        settingsRepository.addLocalFolderUri(uri.toString())
        statusMessage.value = "Local folder added."
    }

    fun removeLocalFolder(uri: String) = viewModelScope.launch {
        settingsRepository.removeLocalFolderUri(uri)
    }

    fun setAutoScanOnLaunch(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.updateAutoScanOnLaunch(enabled)
    }

    fun setScanSelectedFoldersOnly(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.updateScanSelectedFoldersOnly(enabled)
    }

    fun toggleSubtitleProvider(source: SubtitleSource, enabled: Boolean) = viewModelScope.launch {
        settingsRepository.updateSubtitleProviderEnabled(source, enabled)
    }

    fun updateSubtitleLanguagePriority(languages: List<String>) = viewModelScope.launch {
        if (languages.isNotEmpty()) {
            settingsRepository.updateSubtitleLanguagePriority(languages)
        }
    }

    fun setAutoSyncOnPlay(enabled: Boolean) = viewModelScope.launch {
        val s = settingsRepository.getCurrentSettings()
        settingsRepository.updateGeminiConfig(s.geminiApiKey, s.geminiModel, enabled)
    }

    fun updateSkipBehavior(buttonsEnabled: Boolean, autoSkipEnabled: Boolean, autoPlayNextEpisode: Boolean) =
        viewModelScope.launch {
            settingsRepository.updateSkipBehavior(buttonsEnabled, autoSkipEnabled, autoPlayNextEpisode)
        }

    fun updateThemeAndGlass(themeMode: ThemeMode, glassIntensity: GlassIntensity) = viewModelScope.launch {
        settingsRepository.updateThemeAndGlass(themeMode, glassIntensity)
    }

    suspend fun buildTraktAuthorizeUrl(): Result<String> = runCatching {
        traktRepository.buildAuthorizeUrl()
    }.onFailure {
        statusMessage.value = it.message ?: "Trakt configuration required"
    }

    fun disconnectTrakt() = viewModelScope.launch {
        traktRepository.disconnect()
        statusMessage.value = "Disconnected from Trakt."
    }

    fun syncPendingTraktQueue() = viewModelScope.launch {
        isBusy.value = true
        runCatching { traktRepository.drainPendingQueueAndRefreshWatched() }
            .onSuccess { synced -> statusMessage.value = "Synced $synced queued Trakt entries." }
            .onFailure { statusMessage.value = it.message ?: "Trakt sync failed" }
        isBusy.value = false
    }

    fun renewApiKey(service: ApiServiceId, primaryKey: String, secondarySecret: String = "") = viewModelScope.launch {
        settingsRepository.renewServiceApiKey(service, primaryKey, secondarySecret)
        statusMessage.value = "${service.displayName} key updated."
    }

    fun dismissApiAlert(service: ApiServiceId) = viewModelScope.launch {
        settingsRepository.dismissApiAlert(service)
    }
}
