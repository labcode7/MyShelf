package com.localcine.player.data.remote.trakt

import android.net.Uri
import android.util.Base64
import com.localcine.player.data.local.preferences.ApiAlertMonitor
import com.localcine.player.data.local.preferences.SecureTokenStore
import com.localcine.player.domain.model.ApiServiceId
import com.localcine.player.domain.model.TraktAuthState
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TraktOAuthManager @Inject constructor(
    private val traktApi: TraktApi,
    private val secureTokenStore: SecureTokenStore,
    private val apiAlertMonitor: ApiAlertMonitor
) {

    fun buildAuthorizeUrl(): String {
        val clientId = secureTokenStore.traktClientId
        if (clientId.isBlank()) {
            apiAlertMonitor.reportFailure(
                service = ApiServiceId.TRAKT,
                fallbackMessage = "Trakt Client ID is missing or expired. Update key to connect Trakt.",
                forceAlert = true
            )
            error("Trakt Client ID required. Update the API key in Settings.")
        }

        val state = UUID.randomUUID().toString()
        val verifier = generatePkceVerifier()
        val challenge = generatePkceChallenge(verifier)
        secureTokenStore.traktPendingOAuthState = state
        secureTokenStore.traktPendingPkceVerifier = verifier

        val encodedRedirect = URLEncoder.encode(TraktApi.REDIRECT_URI, "UTF-8")
        return "https://trakt.tv/oauth/authorize" +
            "?response_type=code" +
            "&client_id=$clientId" +
            "&redirect_uri=$encodedRedirect" +
            "&state=$state" +
            "&code_challenge=$challenge" +
            "&code_challenge_method=S256"
    }

    suspend fun handleOAuthCallback(callbackUri: Uri): Result<TraktAuthState> = runCatching {
        val error = callbackUri.getQueryParameter("error")
        if (!error.isNullOrBlank()) {
            error("Trakt authorization declined: $error")
        }

        val state = callbackUri.getQueryParameter("state")
        val expectedState = secureTokenStore.traktPendingOAuthState
        if (!expectedState.isNullOrBlank() && state != expectedState) {
            error("Trakt OAuth state mismatch.")
        }

        val code = callbackUri.getQueryParameter("code")
            ?: error("Missing Trakt authorization code.")

        val clientId = secureTokenStore.traktClientId
        val clientSecret = secureTokenStore.traktClientSecret.takeIf { it.isNotBlank() }
        val codeVerifier = secureTokenStore.traktPendingPkceVerifier?.takeIf { it.isNotBlank() }
        require(clientId.isNotBlank()) { "Trakt Client ID is required." }

        val tokenResp = traktApi.exchangeToken(
            TraktTokenRequest(
                code = code,
                clientId = clientId,
                clientSecret = clientSecret,
                codeVerifier = codeVerifier,
                redirectUri = TraktApi.REDIRECT_URI,
                grantType = "authorization_code"
            )
        )

        val username = runCatching {
            traktApi.getUserSettings("Bearer ${tokenResp.accessToken}", clientId).user.username
        }.getOrNull()

        secureTokenStore.saveTraktTokens(
            accessToken = tokenResp.accessToken,
            refreshToken = tokenResp.refreshToken,
            expiresInSec = tokenResp.expiresIn,
            createdAtEpochSec = tokenResp.createdAt,
            username = username
        )
        secureTokenStore.traktPendingOAuthState = null
        secureTokenStore.traktPendingPkceVerifier = null
        apiAlertMonitor.clearAlert(ApiServiceId.TRAKT)

        TraktAuthState(
            isConnected = true,
            username = username,
            expiresAtEpochSec = tokenResp.createdAt + tokenResp.expiresIn
        )
    }

    /**
     * Returns a valid Bearer token, refreshing automatically when within 24 hours of expiry.
     */
    suspend fun getValidAccessToken(): String? {
        val currentToken = secureTokenStore.getTraktAccessToken() ?: return null
        val nowEpoch = System.currentTimeMillis() / 1000L
        val expiresAt = secureTokenStore.getTraktExpiresAtEpochSec()
        if (expiresAt > nowEpoch + 86_400L) {
            return currentToken
        }

        val refreshToken = secureTokenStore.getTraktRefreshToken() ?: return currentToken
        val clientId = secureTokenStore.traktClientId
        val clientSecret = secureTokenStore.traktClientSecret.takeIf { it.isNotBlank() }
        if (clientId.isBlank()) return currentToken

        return runCatching {
            val refreshed = traktApi.exchangeToken(
                TraktTokenRequest(
                    refreshToken = refreshToken,
                    clientId = clientId,
                    clientSecret = clientSecret,
                    redirectUri = TraktApi.REDIRECT_URI,
                    grantType = "refresh_token"
                )
            )
            secureTokenStore.saveTraktTokens(
                accessToken = refreshed.accessToken,
                refreshToken = refreshed.refreshToken,
                expiresInSec = refreshed.expiresIn,
                createdAtEpochSec = refreshed.createdAt,
                username = null
            )
            refreshed.accessToken
        }.getOrDefault(currentToken)
    }

    suspend fun disconnect() {
        val token = secureTokenStore.getTraktAccessToken()
        val clientId = secureTokenStore.traktClientId
        val clientSecret = secureTokenStore.traktClientSecret.takeIf { it.isNotBlank() }
        if (!token.isNullOrBlank() && clientId.isNotBlank()) {
            runCatching {
                traktApi.revokeToken(
                    TraktRevokeRequest(
                        token = token,
                        clientId = clientId,
                        clientSecret = clientSecret
                    )
                )
            }
        }
        secureTokenStore.clearTraktTokens()
    }

    private fun generatePkceVerifier(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private fun generatePkceChallenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }
}
