package com.localcine.player.domain.model

enum class ThemeMode(val id: String, val label: String) {
    LIGHT("light", "Light"),
    DARK("dark", "Dark"),
    SYSTEM("system", "System")
}

enum class GlassIntensity(val id: String, val label: String) {
    FROSTED("frosted", "Frosted"),
    CLEAR("clear", "Clear")
}

enum class ApiServiceId(
    val id: String,
    val displayName: String,
    val keyLabel: String,
    val secondaryLabel: String? = null
) {
    TMDB("tmdb", "TMDb Metadata", "TMDb API Key (v3)"),
    GEMINI("gemini", "Gemini AI Sync", "Gemini API Key"),
    OPENSUBTITLES("opensubtitles", "OpenSubtitles", "OpenSubtitles API Key"),
    SUBDL("subdl", "SubDL Subtitles", "SubDL API Key"),
    TRAKT("trakt", "Trakt.tv", "Trakt Client ID", "Trakt Client Secret")
}

data class ApiRenewalAlert(
    val service: ApiServiceId,
    val message: String,
    val httpCode: Int? = null,
    val occurredAtMs: Long = System.currentTimeMillis()
)

data class AppSettings(
    val tmdbApiKey: String = "",
    val geminiApiKey: String = "",
    val geminiModel: String = DEFAULT_GEMINI_MODEL,
    val enabledSubtitleProviders: Set<SubtitleSource> = setOf(
        SubtitleSource.OPENSUBTITLES,
        SubtitleSource.SUBDL,
        SubtitleSource.PODNAPISI,
        SubtitleSource.YIFY
    ),
    val openSubtitlesApiKey: String = "",
    val openSubtitlesUsername: String = "",
    val openSubtitlesPassword: String = "",
    val subDlApiKey: String = "",
    val subtitleLanguagePriority: List<String> = listOf("ar", "en"),
    val autoDownloadSubtitlesOnScan: Boolean = false,
    val autoDownloadSubtitlesOnPlay: Boolean = true,
    val autoSyncIfOutOfSync: Boolean = false,
    val traktClientId: String = "",
    val traktClientSecret: String = "",
    val traktCompletionThresholdPercent: Int = 85,
    val amoledDarkMode: Boolean = true,
    val dynamicColorEnabled: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val glassIntensity: GlassIntensity = GlassIntensity.FROSTED,
    val autoScanOnLaunch: Boolean = true,
    val scanSelectedFoldersOnly: Boolean = false,
    val localFolderUris: List<String> = emptyList(),
    val subtitleFontSizeSp: Float = 20f,
    val subtitleBackgroundOpacity: Float = 0.55f,
    val subtitleBottomPaddingFraction: Float = 0.08f,
    val subtitleShowBackgroundBox: Boolean = true,
    val subtitleTextColorHex: Long = 0xFFFFFFFFL,
    val skipButtonsEnabled: Boolean = true,
    val autoSkipEnabled: Boolean = false,
    val autoSkipCountdownSec: Int = 3,
    val autoPlayNextEpisodeAfterCredits: Boolean = true,
    val enabledSkipProviders: Set<SkipProviderSource> = setOf(
        SkipProviderSource.INTRODB,
        SkipProviderSource.GEMINI_AI
    ),
    val preferredSkipProvider: SkipProviderSource = SkipProviderSource.INTRODB,
    val introDbBaseUrl: String = DEFAULT_INTRODB_BASE_URL,
    val customSkipApiUrl: String = "",
    val skipProviderApiKey: String = ""
) {
    companion object {
        const val DEFAULT_INTRODB_BASE_URL = "https://api.introdb.app/"
        const val DEFAULT_GEMINI_MODEL = "gemini-4-hydrogen"
        val SUPPORTED_GEMINI_MODELS = listOf(
            "gemini-4-hydrogen",
            "gemini-4-neon",
            "gemini-3.5-flash-lite"
        )
    }
}
