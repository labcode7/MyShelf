package com.localcine.player.data.repository

import com.localcine.player.data.local.preferences.ApiAlertMonitor
import com.localcine.player.data.local.preferences.SecureTokenStore
import com.localcine.player.data.local.preferences.SettingsDataStore
import com.localcine.player.domain.model.ApiRenewalAlert
import com.localcine.player.domain.model.ApiServiceId
import com.localcine.player.domain.model.AppSettings
import com.localcine.player.domain.model.GlassIntensity
import com.localcine.player.domain.model.SkipProviderSource
import com.localcine.player.domain.model.SubtitleSource
import com.localcine.player.domain.model.ThemeMode
import com.localcine.player.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    private val settingsDataStore: SettingsDataStore,
    private val secureTokenStore: SecureTokenStore,
    private val apiAlertMonitor: ApiAlertMonitor
) : SettingsRepository {

    override fun observeSettings(): Flow<AppSettings> = settingsDataStore.observeSettings()

    override fun observeApiAlerts(): Flow<List<ApiRenewalAlert>> = apiAlertMonitor.alerts

    override suspend fun getCurrentSettings(): AppSettings = settingsDataStore.getCurrentSettings()

    override suspend fun updateTmdbApiKey(apiKey: String) {
        secureTokenStore.tmdbApiKey = apiKey
        apiAlertMonitor.clearAlert(ApiServiceId.TMDB)
        settingsDataStore.notifySecretsChanged()
    }

    override suspend fun updateGeminiConfig(apiKey: String, model: String, autoSyncIfOutOfSync: Boolean) {
        secureTokenStore.geminiApiKey = apiKey
        if (apiKey.isNotBlank()) apiAlertMonitor.clearAlert(ApiServiceId.GEMINI)
        settingsDataStore.setGeminiConfig(model, autoSyncIfOutOfSync)
        settingsDataStore.notifySecretsChanged()
    }

    override suspend fun updateSubtitleProviderEnabled(source: SubtitleSource, enabled: Boolean) {
        settingsDataStore.setSubtitleProviderEnabled(source, enabled)
    }

    override suspend fun updateOpenSubtitlesCredentials(apiKey: String, username: String, password: String) {
        secureTokenStore.openSubtitlesApiKey = apiKey
        secureTokenStore.openSubtitlesUsername = username
        secureTokenStore.openSubtitlesPassword = password
        secureTokenStore.openSubtitlesToken = ""
        apiAlertMonitor.clearAlert(ApiServiceId.OPENSUBTITLES)
        settingsDataStore.notifySecretsChanged()
    }

    override suspend fun updateSubDlApiKey(apiKey: String) {
        secureTokenStore.subDlApiKey = apiKey
        apiAlertMonitor.clearAlert(ApiServiceId.SUBDL)
        settingsDataStore.notifySecretsChanged()
    }

    override suspend fun updateSubtitleLanguagePriority(languages: List<String>) {
        settingsDataStore.setSubtitleLanguagePriority(languages)
    }

    override suspend fun updateSubtitleAutomation(autoDownloadOnScan: Boolean, autoDownloadOnPlay: Boolean) {
        settingsDataStore.setSubtitleAutomation(autoDownloadOnScan, autoDownloadOnPlay)
    }

    override suspend fun updateSubtitleStyle(fontSizeSp: Float, backgroundOpacity: Float) {
        settingsDataStore.setSubtitleStyle(fontSizeSp, backgroundOpacity)
    }

    override suspend fun updateSubtitleEditOptions(
        bottomPaddingFraction: Float,
        showBackgroundBox: Boolean,
        textColorHex: Long
    ) {
        settingsDataStore.setSubtitleEditOptions(bottomPaddingFraction, showBackgroundBox, textColorHex)
    }

    override suspend fun updateScanSelectedFoldersOnly(enabled: Boolean) {
        settingsDataStore.setScanSelectedFoldersOnly(enabled)
    }

    override suspend fun updateTraktConfig(
        clientId: String,
        clientSecret: String,
        completionThresholdPercent: Int
    ) {
        secureTokenStore.traktClientId = clientId
        secureTokenStore.traktClientSecret = clientSecret
        apiAlertMonitor.clearAlert(ApiServiceId.TRAKT)
        settingsDataStore.setTraktThreshold(completionThresholdPercent)
        settingsDataStore.notifySecretsChanged()
    }

    override suspend fun updateAppearance(amoledDarkMode: Boolean, dynamicColorEnabled: Boolean) {
        settingsDataStore.setAppearance(amoledDarkMode, dynamicColorEnabled)
    }

    override suspend fun updateThemeAndGlass(themeMode: ThemeMode, glassIntensity: GlassIntensity) {
        settingsDataStore.setThemeAndGlass(themeMode, glassIntensity)
    }

    override suspend fun updateAutoScanOnLaunch(enabled: Boolean) {
        settingsDataStore.setAutoScanOnLaunch(enabled)
    }

    override suspend fun addLocalFolderUri(uri: String) {
        settingsDataStore.addLocalFolderUri(uri)
    }

    override suspend fun removeLocalFolderUri(uri: String) {
        settingsDataStore.removeLocalFolderUri(uri)
    }

    override suspend fun updateSkipBehavior(
        buttonsEnabled: Boolean,
        autoSkipEnabled: Boolean,
        autoPlayNextEpisode: Boolean
    ) {
        settingsDataStore.setSkipBehavior(buttonsEnabled, autoSkipEnabled, autoPlayNextEpisode)
    }

    override suspend fun updateSkipProviderEnabled(source: SkipProviderSource, enabled: Boolean) {
        settingsDataStore.setSkipProviderEnabled(source, enabled)
    }

    override suspend fun updateSkipProviderConfig(
        preferred: SkipProviderSource,
        introDbBaseUrl: String,
        customApiUrl: String,
        apiKey: String
    ) {
        secureTokenStore.skipProviderApiKey = apiKey
        settingsDataStore.setSkipProviderConfig(preferred, introDbBaseUrl, customApiUrl)
        settingsDataStore.notifySecretsChanged()
    }

    override suspend fun renewServiceApiKey(
        service: ApiServiceId,
        primaryKey: String,
        secondarySecret: String
    ) {
        val cleanPrimary = primaryKey.trim()
        val cleanSecondary = secondarySecret.trim()
        when (service) {
            ApiServiceId.TMDB -> secureTokenStore.tmdbApiKey = cleanPrimary
            ApiServiceId.GEMINI -> secureTokenStore.geminiApiKey = cleanPrimary
            ApiServiceId.OPENSUBTITLES -> {
                secureTokenStore.openSubtitlesApiKey = cleanPrimary
                secureTokenStore.openSubtitlesToken = ""
            }
            ApiServiceId.SUBDL -> secureTokenStore.subDlApiKey = cleanPrimary
            ApiServiceId.TRAKT -> {
                secureTokenStore.traktClientId = cleanPrimary
                if (cleanSecondary.isNotBlank()) {
                    secureTokenStore.traktClientSecret = cleanSecondary
                }
            }
        }
        apiAlertMonitor.clearAlert(service)
        settingsDataStore.notifySecretsChanged()
    }

    override suspend fun dismissApiAlert(service: ApiServiceId) {
        apiAlertMonitor.clearAlert(service)
    }
}
