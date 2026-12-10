package com.localcine.player.data.local.preferences

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.localcine.player.BuildConfig
import com.localcine.player.domain.model.TraktAuthState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Hardware-backed EncryptedSharedPreferences store for OAuth tokens and API secrets.
 * Falls back transparently to pre-bundled build-time BuildConfig keys when no runtime
 * override has been saved by the user via the failure-triggered renewal prompt.
 */
@Singleton
class SecureTokenStore @Inject constructor(
    @ApplicationContext context: Context
) {
    private val prefs: SharedPreferences = runCatching {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "localcine_secure_store",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }.getOrElse {
        context.getSharedPreferences("localcine_secure_fallback", Context.MODE_PRIVATE)
    }

    private val _traktAuthState = MutableStateFlow(readTraktAuthState())
    val traktAuthState: Flow<TraktAuthState> = _traktAuthState.asStateFlow()

    var tmdbApiKey: String
        get() = resolveSecret(KEY_TMDB_API_KEY, BuildConfig.BUNDLED_TMDB_API_KEY)
        set(value) { prefs.edit().putString(KEY_TMDB_API_KEY, value.trim()).apply() }

    var geminiApiKey: String
        get() = resolveSecret(KEY_GEMINI_API_KEY, BuildConfig.BUNDLED_GEMINI_API_KEY)
        set(value) { prefs.edit().putString(KEY_GEMINI_API_KEY, value.trim()).apply() }

    var openSubtitlesApiKey: String
        get() = resolveSecret(KEY_OS_API_KEY, BuildConfig.BUNDLED_OPENSUBTITLES_API_KEY)
        set(value) { prefs.edit().putString(KEY_OS_API_KEY, value.trim()).apply() }

    var openSubtitlesUsername: String
        get() = resolveSecret(KEY_OS_USERNAME, BuildConfig.BUNDLED_OPENSUBTITLES_USERNAME)
        set(value) { prefs.edit().putString(KEY_OS_USERNAME, value.trim()).apply() }

    var openSubtitlesPassword: String
        get() = prefs.getString(KEY_OS_PASSWORD, null)
            ?.takeIf { it.isNotEmpty() }
            ?: BuildConfig.BUNDLED_OPENSUBTITLES_PASSWORD
        set(value) { prefs.edit().putString(KEY_OS_PASSWORD, value).apply() }

    var openSubtitlesToken: String
        get() = prefs.getString(KEY_OS_JWT, "") ?: ""
        set(value) { prefs.edit().putString(KEY_OS_JWT, value).apply() }

    var subDlApiKey: String
        get() = resolveSecret(KEY_SUBDL_API_KEY, BuildConfig.BUNDLED_SUBDL_API_KEY)
        set(value) { prefs.edit().putString(KEY_SUBDL_API_KEY, value.trim()).apply() }

    var traktClientId: String
        get() = resolveSecret(KEY_TRAKT_CLIENT_ID, BuildConfig.BUNDLED_TRAKT_CLIENT_ID)
        set(value) { prefs.edit().putString(KEY_TRAKT_CLIENT_ID, value.trim()).apply() }

    var traktClientSecret: String
        get() = resolveSecret(KEY_TRAKT_CLIENT_SECRET, BuildConfig.BUNDLED_TRAKT_CLIENT_SECRET)
        set(value) { prefs.edit().putString(KEY_TRAKT_CLIENT_SECRET, value.trim()).apply() }

    var skipProviderApiKey: String
        get() = resolveSecret(KEY_SKIP_PROVIDER_API_KEY, BuildConfig.BUNDLED_SKIP_PROVIDER_API_KEY)
        set(value) { prefs.edit().putString(KEY_SKIP_PROVIDER_API_KEY, value.trim()).apply() }

    var traktPendingOAuthState: String?
        get() = prefs.getString(KEY_TRAKT_OAUTH_STATE, null)
        set(value) { prefs.edit().putString(KEY_TRAKT_OAUTH_STATE, value).apply() }

    var traktPendingPkceVerifier: String?
        get() = prefs.getString(KEY_TRAKT_PKCE_VERIFIER, null)
        set(value) { prefs.edit().putString(KEY_TRAKT_PKCE_VERIFIER, value).apply() }

    private fun resolveSecret(prefKey: String, bundledFallback: String): String {
        val override = prefs.getString(prefKey, null)?.trim().orEmpty()
        return override.ifBlank { bundledFallback.trim() }
    }

    fun getTraktAccessToken(): String? = prefs.getString(KEY_TRAKT_ACCESS_TOKEN, null)?.takeIf { it.isNotBlank() }

    fun getTraktRefreshToken(): String? = prefs.getString(KEY_TRAKT_REFRESH_TOKEN, null)?.takeIf { it.isNotBlank() }

    fun getTraktExpiresAtEpochSec(): Long = prefs.getLong(KEY_TRAKT_EXPIRES_AT, 0L)

    fun saveTraktTokens(
        accessToken: String,
        refreshToken: String,
        expiresInSec: Long,
        createdAtEpochSec: Long,
        username: String?
    ) {
        val expiresAt = createdAtEpochSec + expiresInSec
        prefs.edit()
            .putString(KEY_TRAKT_ACCESS_TOKEN, accessToken)
            .putString(KEY_TRAKT_REFRESH_TOKEN, refreshToken)
            .putLong(KEY_TRAKT_EXPIRES_AT, expiresAt)
            .apply {
                if (!username.isNullOrBlank()) {
                    putString(KEY_TRAKT_USERNAME, username)
                }
            }
            .apply()
        _traktAuthState.value = readTraktAuthState()
    }

    fun updateTraktUsername(username: String) {
        prefs.edit().putString(KEY_TRAKT_USERNAME, username).apply()
        _traktAuthState.value = readTraktAuthState()
    }

    fun clearTraktTokens() {
        prefs.edit()
            .remove(KEY_TRAKT_ACCESS_TOKEN)
            .remove(KEY_TRAKT_REFRESH_TOKEN)
            .remove(KEY_TRAKT_EXPIRES_AT)
            .remove(KEY_TRAKT_USERNAME)
            .remove(KEY_TRAKT_OAUTH_STATE)
            .apply()
        _traktAuthState.value = TraktAuthState()
    }

    private fun readTraktAuthState(): TraktAuthState {
        val token = prefs.getString(KEY_TRAKT_ACCESS_TOKEN, null)
        return TraktAuthState(
            isConnected = !token.isNullOrBlank(),
            username = prefs.getString(KEY_TRAKT_USERNAME, null),
            expiresAtEpochSec = prefs.getLong(KEY_TRAKT_EXPIRES_AT, 0L)
        )
    }

    private companion object {
        const val KEY_TMDB_API_KEY = "tmdb_api_key"
        const val KEY_GEMINI_API_KEY = "gemini_api_key"
        const val KEY_OS_API_KEY = "os_api_key"
        const val KEY_OS_USERNAME = "os_username"
        const val KEY_OS_PASSWORD = "os_password"
        const val KEY_OS_JWT = "os_jwt"
        const val KEY_SUBDL_API_KEY = "subdl_api_key"
        const val KEY_TRAKT_CLIENT_ID = "trakt_client_id"
        const val KEY_TRAKT_CLIENT_SECRET = "trakt_client_secret"
        const val KEY_TRAKT_ACCESS_TOKEN = "trakt_access_token"
        const val KEY_TRAKT_REFRESH_TOKEN = "trakt_refresh_token"
        const val KEY_TRAKT_EXPIRES_AT = "trakt_expires_at"
        const val KEY_TRAKT_USERNAME = "trakt_username"
        const val KEY_TRAKT_OAUTH_STATE = "trakt_oauth_state"
        const val KEY_TRAKT_PKCE_VERIFIER = "trakt_pkce_verifier"
        const val KEY_SKIP_PROVIDER_API_KEY = "skip_provider_api_key"
    }
}
