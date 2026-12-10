package com.localcine.player.data.local.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.localcine.player.domain.model.AppSettings
import com.localcine.player.domain.model.GlassIntensity
import com.localcine.player.domain.model.SkipProviderSource
import com.localcine.player.domain.model.SubtitleSource
import com.localcine.player.domain.model.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "localcine_settings")

@Singleton
class SettingsDataStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val secureTokenStore: SecureTokenStore
) {
    private val secretRevision = MutableStateFlow(0L)

    fun notifySecretsChanged() {
        secretRevision.value += 1L
    }

    fun observeSettings(): Flow<AppSettings> = combine(
        context.settingsDataStore.data,
        secretRevision
    ) { prefs, _ ->
        mapPreferences(prefs)
    }

    suspend fun getCurrentSettings(): AppSettings {
        val prefs = context.settingsDataStore.data.first()
        return mapPreferences(prefs)
    }

    private fun mapPreferences(prefs: Preferences): AppSettings {
        val providerSet = prefs[KEY_ENABLED_PROVIDERS]?.mapNotNull { id ->
            SubtitleSource.entries.firstOrNull { it.id == id }
        }?.toSet() ?: setOf(
            SubtitleSource.OPENSUBTITLES,
            SubtitleSource.SUBDL,
            SubtitleSource.PODNAPISI,
            SubtitleSource.YIFY
        )

        val langPriority = prefs[KEY_LANG_PRIORITY]
            ?.split(",")
            ?.map { it.trim().lowercase() }
            ?.filter { it.isNotBlank() }
            ?.takeIf { it.isNotEmpty() }
            ?: listOf("ar", "en")

        val geminiModel = prefs[KEY_GEMINI_MODEL]
            ?.takeIf { it in AppSettings.SUPPORTED_GEMINI_MODELS }
            ?: AppSettings.DEFAULT_GEMINI_MODEL

        val skipProviders = prefs[KEY_ENABLED_SKIP_PROVIDERS]?.mapNotNull { id ->
            SkipProviderSource.entries.firstOrNull { it.id == id }
        }?.toSet() ?: setOf(SkipProviderSource.INTRODB, SkipProviderSource.GEMINI_AI)

        val preferredSkip = prefs[KEY_PREFERRED_SKIP_PROVIDER]?.let { id ->
            SkipProviderSource.entries.firstOrNull { it.id == id }
        } ?: SkipProviderSource.INTRODB

        val themeMode = prefs[KEY_THEME_MODE]?.let { id ->
            ThemeMode.entries.firstOrNull { it.id == id }
        } ?: ThemeMode.DARK

        val glassIntensity = prefs[KEY_GLASS_INTENSITY]?.let { id ->
            GlassIntensity.entries.firstOrNull { it.id == id }
        } ?: GlassIntensity.FROSTED

        return AppSettings(
            tmdbApiKey = secureTokenStore.tmdbApiKey,
            geminiApiKey = secureTokenStore.geminiApiKey,
            geminiModel = geminiModel,
            enabledSubtitleProviders = providerSet,
            openSubtitlesApiKey = secureTokenStore.openSubtitlesApiKey,
            openSubtitlesUsername = secureTokenStore.openSubtitlesUsername,
            openSubtitlesPassword = secureTokenStore.openSubtitlesPassword,
            subDlApiKey = secureTokenStore.subDlApiKey,
            subtitleLanguagePriority = langPriority,
            autoDownloadSubtitlesOnScan = prefs[KEY_AUTO_DOWNLOAD_ON_SCAN] ?: false,
            autoDownloadSubtitlesOnPlay = prefs[KEY_AUTO_DOWNLOAD_ON_PLAY] ?: true,
            autoSyncIfOutOfSync = prefs[KEY_AUTO_SYNC_OUT_OF_SYNC] ?: false,
            traktClientId = secureTokenStore.traktClientId,
            traktClientSecret = secureTokenStore.traktClientSecret,
            traktCompletionThresholdPercent = (prefs[KEY_TRAKT_THRESHOLD] ?: 85).coerceIn(50, 99),
            amoledDarkMode = prefs[KEY_AMOLED_DARK] ?: true,
            dynamicColorEnabled = prefs[KEY_DYNAMIC_COLOR] ?: false,
            themeMode = themeMode,
            glassIntensity = glassIntensity,
            autoScanOnLaunch = prefs[KEY_AUTO_SCAN_ON_LAUNCH] ?: true,
            scanSelectedFoldersOnly = prefs[KEY_SCAN_FOLDERS_ONLY] ?: false,
            localFolderUris = prefs[KEY_LOCAL_FOLDERS]?.toList()?.sorted() ?: emptyList(),
            subtitleFontSizeSp = prefs[KEY_SUBTITLE_FONT_SIZE] ?: 20f,
            subtitleBackgroundOpacity = prefs[KEY_SUBTITLE_BG_OPACITY] ?: 0.55f,
            subtitleBottomPaddingFraction = prefs[KEY_SUBTITLE_BOTTOM_PADDING] ?: 0.08f,
            subtitleShowBackgroundBox = prefs[KEY_SUBTITLE_SHOW_BOX] ?: true,
            subtitleTextColorHex = prefs[KEY_SUBTITLE_TEXT_COLOR]?.toLongOrNull() ?: 0xFFFFFFFFL,
            skipButtonsEnabled = prefs[KEY_SKIP_BUTTONS_ENABLED] ?: true,
            autoSkipEnabled = prefs[KEY_AUTO_SKIP_ENABLED] ?: false,
            autoSkipCountdownSec = 3,
            autoPlayNextEpisodeAfterCredits = prefs[KEY_AUTO_PLAY_NEXT_AFTER_CREDITS] ?: true,
            enabledSkipProviders = skipProviders,
            preferredSkipProvider = preferredSkip,
            introDbBaseUrl = prefs[KEY_INTRODB_BASE_URL]?.ifBlank { AppSettings.DEFAULT_INTRODB_BASE_URL }
                ?: AppSettings.DEFAULT_INTRODB_BASE_URL,
            customSkipApiUrl = prefs[KEY_CUSTOM_SKIP_API_URL] ?: "",
            skipProviderApiKey = secureTokenStore.skipProviderApiKey
        )
    }

    suspend fun setGeminiConfig(model: String, autoSyncIfOutOfSync: Boolean) {
        val safeModel = if (model in AppSettings.SUPPORTED_GEMINI_MODELS) model else AppSettings.DEFAULT_GEMINI_MODEL
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_GEMINI_MODEL] = safeModel
            prefs[KEY_AUTO_SYNC_OUT_OF_SYNC] = autoSyncIfOutOfSync
        }
    }

    suspend fun setSubtitleProviderEnabled(source: SubtitleSource, enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[KEY_ENABLED_PROVIDERS]?.toMutableSet() ?: mutableSetOf(
                SubtitleSource.OPENSUBTITLES.id,
                SubtitleSource.SUBDL.id,
                SubtitleSource.PODNAPISI.id,
                SubtitleSource.YIFY.id
            )
            if (enabled) current.add(source.id) else current.remove(source.id)
            prefs[KEY_ENABLED_PROVIDERS] = current
        }
    }

    suspend fun setSubtitleLanguagePriority(languages: List<String>) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_LANG_PRIORITY] = languages.joinToString(",") { it.trim().lowercase() }
        }
    }

    suspend fun setSubtitleAutomation(autoDownloadOnScan: Boolean, autoDownloadOnPlay: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_AUTO_DOWNLOAD_ON_SCAN] = autoDownloadOnScan
            prefs[KEY_AUTO_DOWNLOAD_ON_PLAY] = autoDownloadOnPlay
        }
    }

    suspend fun setSubtitleStyle(fontSizeSp: Float, backgroundOpacity: Float) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_SUBTITLE_FONT_SIZE] = fontSizeSp.coerceIn(12f, 36f)
            prefs[KEY_SUBTITLE_BG_OPACITY] = backgroundOpacity.coerceIn(0f, 1f)
        }
    }

    suspend fun setSubtitleEditOptions(
        bottomPaddingFraction: Float,
        showBackgroundBox: Boolean,
        textColorHex: Long
    ) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_SUBTITLE_BOTTOM_PADDING] = bottomPaddingFraction.coerceIn(0.02f, 0.30f)
            prefs[KEY_SUBTITLE_SHOW_BOX] = showBackgroundBox
            prefs[KEY_SUBTITLE_TEXT_COLOR] = textColorHex.toString()
        }
    }

    suspend fun setScanSelectedFoldersOnly(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_SCAN_FOLDERS_ONLY] = enabled
        }
    }

    suspend fun setTraktThreshold(percent: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_TRAKT_THRESHOLD] = percent.coerceIn(50, 99)
        }
    }

    suspend fun setAppearance(amoledDarkMode: Boolean, dynamicColorEnabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_AMOLED_DARK] = amoledDarkMode
            prefs[KEY_DYNAMIC_COLOR] = dynamicColorEnabled
        }
    }

    suspend fun setThemeAndGlass(themeMode: ThemeMode, glassIntensity: GlassIntensity) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_THEME_MODE] = themeMode.id
            prefs[KEY_GLASS_INTENSITY] = glassIntensity.id
        }
    }

    suspend fun setAutoScanOnLaunch(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_AUTO_SCAN_ON_LAUNCH] = enabled
        }
    }

    suspend fun addLocalFolderUri(uri: String) {
        context.settingsDataStore.edit { prefs ->
            val set = prefs[KEY_LOCAL_FOLDERS]?.toMutableSet() ?: mutableSetOf()
            set.add(uri)
            prefs[KEY_LOCAL_FOLDERS] = set
        }
    }

    suspend fun removeLocalFolderUri(uri: String) {
        context.settingsDataStore.edit { prefs ->
            val set = prefs[KEY_LOCAL_FOLDERS]?.toMutableSet() ?: mutableSetOf()
            set.remove(uri)
            prefs[KEY_LOCAL_FOLDERS] = set
        }
    }

    suspend fun setSkipBehavior(
        buttonsEnabled: Boolean,
        autoSkipEnabled: Boolean,
        autoPlayNextEpisode: Boolean
    ) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_SKIP_BUTTONS_ENABLED] = buttonsEnabled
            prefs[KEY_AUTO_SKIP_ENABLED] = autoSkipEnabled
            prefs[KEY_AUTO_PLAY_NEXT_AFTER_CREDITS] = autoPlayNextEpisode
        }
    }

    suspend fun setSkipProviderEnabled(source: SkipProviderSource, enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[KEY_ENABLED_SKIP_PROVIDERS]?.toMutableSet()
                ?: mutableSetOf(SkipProviderSource.INTRODB.id, SkipProviderSource.GEMINI_AI.id)
            if (enabled) current.add(source.id) else current.remove(source.id)
            prefs[KEY_ENABLED_SKIP_PROVIDERS] = current
        }
    }

    suspend fun setSkipProviderConfig(
        preferred: SkipProviderSource,
        introDbBaseUrl: String,
        customApiUrl: String
    ) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_PREFERRED_SKIP_PROVIDER] = preferred.id
            prefs[KEY_INTRODB_BASE_URL] = introDbBaseUrl.trim().ifBlank { AppSettings.DEFAULT_INTRODB_BASE_URL }
            prefs[KEY_CUSTOM_SKIP_API_URL] = customApiUrl.trim()
        }
    }

    private companion object {
        val KEY_GEMINI_MODEL = stringPreferencesKey("gemini_model")
        val KEY_ENABLED_PROVIDERS = stringSetPreferencesKey("enabled_subtitle_providers")
        val KEY_LANG_PRIORITY = stringPreferencesKey("subtitle_language_priority")
        val KEY_AUTO_DOWNLOAD_ON_SCAN = booleanPreferencesKey("auto_download_subtitles_scan")
        val KEY_AUTO_DOWNLOAD_ON_PLAY = booleanPreferencesKey("auto_download_subtitles_play")
        val KEY_AUTO_SYNC_OUT_OF_SYNC = booleanPreferencesKey("auto_sync_out_of_sync")
        val KEY_TRAKT_THRESHOLD = intPreferencesKey("trakt_completion_threshold")
        val KEY_AMOLED_DARK = booleanPreferencesKey("amoled_dark_mode")
        val KEY_DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color_enabled")
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_GLASS_INTENSITY = stringPreferencesKey("glass_intensity")
        val KEY_AUTO_SCAN_ON_LAUNCH = booleanPreferencesKey("auto_scan_on_launch")
        val KEY_SCAN_FOLDERS_ONLY = booleanPreferencesKey("scan_selected_folders_only")
        val KEY_LOCAL_FOLDERS = stringSetPreferencesKey("local_folder_uris")
        val KEY_SUBTITLE_FONT_SIZE = floatPreferencesKey("subtitle_font_size_sp")
        val KEY_SUBTITLE_BG_OPACITY = floatPreferencesKey("subtitle_bg_opacity")
        val KEY_SUBTITLE_BOTTOM_PADDING = floatPreferencesKey("subtitle_bottom_padding")
        val KEY_SUBTITLE_SHOW_BOX = booleanPreferencesKey("subtitle_show_bg_box")
        val KEY_SUBTITLE_TEXT_COLOR = stringPreferencesKey("subtitle_text_color_hex")
        val KEY_SKIP_BUTTONS_ENABLED = booleanPreferencesKey("skip_buttons_enabled")
        val KEY_AUTO_SKIP_ENABLED = booleanPreferencesKey("auto_skip_enabled")
        val KEY_AUTO_PLAY_NEXT_AFTER_CREDITS = booleanPreferencesKey("auto_play_next_after_credits")
        val KEY_ENABLED_SKIP_PROVIDERS = stringSetPreferencesKey("enabled_skip_providers")
        val KEY_PREFERRED_SKIP_PROVIDER = stringPreferencesKey("preferred_skip_provider")
        val KEY_INTRODB_BASE_URL = stringPreferencesKey("introdb_base_url")
        val KEY_CUSTOM_SKIP_API_URL = stringPreferencesKey("custom_skip_api_url")
    }
}
