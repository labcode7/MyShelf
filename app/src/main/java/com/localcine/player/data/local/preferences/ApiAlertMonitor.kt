package com.localcine.player.data.local.preferences

import android.content.Context
import android.content.SharedPreferences
import com.localcine.player.domain.model.ApiRenewalAlert
import com.localcine.player.domain.model.ApiServiceId
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pure failure classification policy: distinguishes genuine API key/quota/auth failures
 * from transient offline network errors (offline playback must never trigger false key alerts).
 */
object ApiFailureClassifier {
    fun classifyHttpCode(code: Int): String? {
        return when (code) {
            401 -> "Unauthorized (HTTP 401): API key is missing, invalid, or revoked."
            402 -> "Quota exhausted (HTTP 402): API subscription or credit limit reached."
            403 -> "Access denied (HTTP 403): API key was rejected or lacks permission."
            429 -> "Rate limit / quota reached (HTTP 429): Please renew or wait before retrying."
            else -> null
        }
    }

    fun extractHttpStatus(throwable: Throwable?): Int? {
        var cursor: Throwable? = throwable
        while (cursor != null) {
            if (cursor is HttpException) {
                return cursor.code()
            }
            cursor = cursor.cause
        }
        return null
    }

    fun isAuthOrQuotaError(throwable: Throwable?): Boolean {
        if (throwable == null || throwable is IOException) return false
        val code = extractHttpStatus(throwable)
        if (code != null && classifyHttpCode(code) != null) return true
        val msg = throwable.message.orEmpty()
        return msg.contains("API_KEY_INVALID", ignoreCase = true) ||
            msg.contains("invalid api key", ignoreCase = true) ||
            msg.contains("quota", ignoreCase = true) ||
            msg.contains("expired", ignoreCase = true) ||
            msg.contains("unauthorized", ignoreCase = true)
    }
}

/**
 * Tracks active API service renewal alerts and persists them locally.
 * Settings only displays the amber "API Renewal Alert" card when an actual service failure occurs.
 */
@Singleton
class ApiAlertMonitor @Inject constructor(
    @ApplicationContext context: Context
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("myshelf_api_alerts", Context.MODE_PRIVATE)

    private val _alerts = MutableStateFlow(loadAlerts())
    val alerts: Flow<List<ApiRenewalAlert>> = _alerts.asStateFlow()
    val primaryAlert: Flow<ApiRenewalAlert?> = _alerts.map { it.firstOrNull() }

    fun reportFailure(
        service: ApiServiceId,
        throwable: Throwable? = null,
        fallbackMessage: String? = null,
        forceAlert: Boolean = false
    ) {
        val code = ApiFailureClassifier.extractHttpStatus(throwable)
        val shouldRecord = forceAlert || ApiFailureClassifier.isAuthOrQuotaError(throwable)
        if (!shouldRecord) return

        val reason = when {
            code != null && ApiFailureClassifier.classifyHttpCode(code) != null ->
                "${service.displayName}: ${ApiFailureClassifier.classifyHttpCode(code)}"
            !fallbackMessage.isNullOrBlank() -> fallbackMessage
            else -> "${service.displayName} reported an authentication or quota error. Local playback continues uninterrupted."
        }
        recordAlert(
            ApiRenewalAlert(
                service = service,
                message = reason,
                httpCode = code,
                occurredAtMs = System.currentTimeMillis()
            )
        )
    }

    fun reportHttpCode(service: ApiServiceId, code: Int, customMessage: String? = null) {
        val baseMsg = ApiFailureClassifier.classifyHttpCode(code) ?: return
        val reason = customMessage ?: "${service.displayName}: $baseMsg"
        recordAlert(
            ApiRenewalAlert(
                service = service,
                message = reason,
                httpCode = code,
                occurredAtMs = System.currentTimeMillis()
            )
        )
    }

    fun clearAlert(service: ApiServiceId) {
        if (_alerts.value.none { it.service == service }) return
        prefs.edit()
            .remove("msg_${service.id}")
            .remove("code_${service.id}")
            .remove("ts_${service.id}")
            .apply()
        _alerts.value = loadAlerts()
    }

    private fun recordAlert(alert: ApiRenewalAlert) {
        prefs.edit()
            .putString("msg_${alert.service.id}", alert.message)
            .putInt("code_${alert.service.id}", alert.httpCode ?: -1)
            .putLong("ts_${alert.service.id}", alert.occurredAtMs)
            .apply()
        _alerts.value = loadAlerts()
    }

    private fun loadAlerts(): List<ApiRenewalAlert> {
        return ApiServiceId.entries.mapNotNull { service ->
            val msg = prefs.getString("msg_${service.id}", null) ?: return@mapNotNull null
            val rawCode = prefs.getInt("code_${service.id}", -1)
            val ts = prefs.getLong("ts_${service.id}", 0L)
            ApiRenewalAlert(
                service = service,
                message = msg,
                httpCode = rawCode.takeIf { it > 0 },
                occurredAtMs = ts
            )
        }.sortedByDescending { it.occurredAtMs }
    }
}
